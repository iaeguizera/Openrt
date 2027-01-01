package app.openrt.nativeapp

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import okhttp3.Headers
import java.time.ZoneId
import java.util.Locale
import java.time.ZonedDateTime

internal enum class ThinkMode(val label: String) { AUTO("Automático"), FAST("Rápido"), THINK("Pensamento") }

internal data class ProviderHealth(
    val provider: String,
    val remainingCooldownMs: Long,
    val lastLatencyMs: Long?,
    val lastError: String?
)

private val HARD = Regex("analis|expli|c[oó]digo|calcul|compar|por ?qu[eê]|bug|erro|planej|resolv", RegexOption.IGNORE_CASE)

internal object Extras {
    @Volatile private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("openrt_extras", Context.MODE_PRIVATE)

    fun init(context: Context) { app = context.applicationContext }

    var mode: ThinkMode
        get() = ThinkMode.values().firstOrNull { it.name == prefs.getString("mode", null) } ?: ThinkMode.AUTO
        set(value) { prefs.edit().putString("mode", value.name).apply() }

    /** null = padrão do modelo. */
    fun effortFor(text: String): String? = when (mode) {
        ThinkMode.FAST -> "low"
        ThinkMode.THINK -> "high"
        ThinkMode.AUTO -> when {
            text.length > 400 || HARD.containsMatchIn(text) -> "high"
            text.length < 80 -> "low"
            else -> null
        }
    }

    fun remainingCooldownMs(provider: String): Long =
        (prefs.getLong("until_$provider", 0) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun isCooling(provider: String) = remainingCooldownMs(provider) > 0L

    fun clearLimit(provider: String) {
        prefs.edit()
            .remove("until_$provider")
            .remove("err_$provider")
            .apply()
        cancelLimitAlarm(provider)
    }

    fun clearAllLimits(providers: List<String>) {
        val editor = prefs.edit()
        providers.forEach { provider ->
            editor.remove("until_$provider").remove("err_$provider")
            cancelLimitAlarm(provider)
        }
        editor.apply()
        ProviderCompat.circuitBreaker.resetAll()
    }

    private fun cancelLimitAlarm(provider: String) {
        if (!::app.isInitialized) return
        val intent = Intent(app, LimitResetReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            app, provider.hashCode(), intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching {
            app.getSystemService(AlarmManager::class.java)?.cancel(pending)
            pending.cancel()
        }
    }

    fun recordLatency(provider: String, latencyMs: Long) {
        if (latencyMs >= 0L) {
            prefs.edit().putLong("lat_$provider", latencyMs).apply()
        }
    }

    /** The routing metric measures time-to-first-token, not total answer duration. */
    fun recordFirstTokenLatency(provider: String, latencyMs: Long) {
        if (latencyMs < 0L) return
        val sample = latencyMs.coerceAtMost(5 * 60_000L)
        val key = "first_token_avg_$provider"
        val previous = prefs.getLong(key, -1L)
        val average = if (previous < 0L) sample
            else (previous * 0.75 + sample * 0.25).toLong().coerceAtLeast(0L)
        prefs.edit()
            .putLong("first_token_last_$provider", sample)
            .putLong(key, average)
            .apply()
    }

    fun averageFirstTokenLatencyMs(provider: String): Long? =
        prefs.getLong("first_token_avg_$provider", -1L).takeIf { it >= 0L }

    fun lastLatencyMs(provider: String): Long? {
        val value = prefs.getLong("lat_$provider", -1L)
        return value.takeIf { it >= 0L }
    }

    fun recordError(provider: String, reason: String?) {
        val editor = prefs.edit()
        if (reason.isNullOrBlank()) {
            editor.remove("err_$provider")
        } else {
            editor.putString("err_$provider", reason.trim().take(240))
        }
        editor.apply()
    }

    fun lastErrorReason(provider: String): String? =
        prefs.getString("err_$provider", null)?.takeIf { it.isNotBlank() }

    fun healthFor(providers: List<String>): List<ProviderHealth> =
        providers.map { p ->
            ProviderHealth(
                provider = p,
                remainingCooldownMs = remainingCooldownMs(p),
                lastLatencyMs = lastLatencyMs(p),
                lastError = lastErrorReason(p)
            )
        }

    fun onLimit(provider: String, waitMs: Long?) {
        val at = System.currentTimeMillis() + (waitMs ?: 15 * 60_000L).coerceAtLeast(5_000L)
        prefs.edit().putLong("until_$provider", at).apply()
        val intent = Intent(app, LimitResetReceiver::class.java)
            .putExtra("provider", provider).putExtra("estimate", waitMs == null)
        val pending = PendingIntent.getBroadcast(
            app, provider.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { app.getSystemService(AlarmManager::class.java)?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending) }
    }
}

/** Tempo até o limite voltar, conforme o que o provedor informar. */
internal fun retryAfterMs(headers: Headers, body: String, provider: String = ""): Long? {
    val now = System.currentTimeMillis()
    if ((provider.isBlank() || provider == "Gemini") && "PerDay" in body) { // cota diária do Gemini zera à meia-noite do Pacífico
        val zone = ZoneId.of("America/Los_Angeles")
        return ZonedDateTime.now(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - now
    }
    headers["retry-after"]?.toDoubleOrNull()?.let { return (it * 1000).toLong() }
    val epochRaw = headers["x-ratelimit-reset"]?.toLongOrNull()
        ?: Regex("X-RateLimit-Reset\"\\s*:\\s*\"?(\\d{10,13})").find(body)?.groupValues?.get(1)?.toLong()
    if (epochRaw != null) {
        val epochMs = when (epochRaw) {
            in 1_000_000_000L..9_999_999_999L -> epochRaw * 1000L
            in 1_000_000_000_000L..Long.MAX_VALUE -> epochRaw
            else -> null
        }
        if (epochMs != null) return (epochMs - now).coerceAtLeast(0L)
    }
    val text = Regex("(?:retry in|try again in|retryDelay\"\\s*:\\s*\")\\s*((?:[\\d.]+(?:ms|h|m|s))+)", RegexOption.IGNORE_CASE)
        .find(body)?.groupValues?.get(1) ?: return null
    return Regex("([\\d.]+)(ms|h|m|s)", RegexOption.IGNORE_CASE).findAll(text).sumOf {
        val unit = when (it.groupValues[2].lowercase(Locale.ROOT)) { "h" -> 3_600_000.0; "m" -> 60_000.0; "s" -> 1000.0; else -> 1.0 }
        ((it.groupValues[1].toDoubleOrNull() ?: 0.0) * unit).toLong()
    }
}

class LimitResetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val provider = intent.getStringExtra("provider") ?: return
        NotificationHelper.notifyLimitReset(context, provider, intent.getBooleanExtra("estimate", false))
    }
}
