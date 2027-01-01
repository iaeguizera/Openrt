package app.openrt.nativeapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

internal data class LocalReminder(
    val id: Long,
    val text: String,
    val triggerAtMs: Long,
    val done: Boolean = false
)

internal data class ParsedReminderCommand(
    val triggerAtMs: Long,
    val text: String
)

/**
 * Parses `/remind` syntax:
 * - Relative durations: `/remind 15m Beber água`, `/remind 2h Revisar PR`, `/remind 1d Pagar conta`, `/remind 30s Teste`
 * - Combined: `/remind 1h30m Reunião`
 * - Clock time: `/remind 18:30 Ligar para casa` (schedules today or tomorrow if already past)
 */
internal fun parseReminderCommand(rawArgs: String, nowMs: Long = System.currentTimeMillis()): ParsedReminderCommand? {
    val trimmed = rawArgs.trim()
    if (trimmed.isBlank()) return null
    val firstToken = trimmed.substringBefore(' ')
    val rest = trimmed.substringAfter(' ', "").trim()
    if (rest.isBlank()) return null

    // Clock format HH:mm
    val clockMatch = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(firstToken)
    if (clockMatch != null) {
        val hour = clockMatch.groupValues[1].toIntOrNull() ?: return null
        val minute = clockMatch.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs + 1_000L) add(Calendar.DAY_OF_YEAR, 1)
        }
        return ParsedReminderCommand(cal.timeInMillis, rest.take(240))
    }

    // Relative duration: 10s, 15m, 2h, 1d, 1h30m
    val durationMatch = Regex("""^(?:(\d+)d)?(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s)?$""", RegexOption.IGNORE_CASE)
        .matchEntire(firstToken) ?: return null
    val days = durationMatch.groupValues[1].toLongOrNull() ?: 0L
    val hours = durationMatch.groupValues[2].toLongOrNull() ?: 0L
    val minutes = durationMatch.groupValues[3].toLongOrNull() ?: 0L
    val seconds = durationMatch.groupValues[4].toLongOrNull() ?: 0L
    val deltaMs = (days * 86_400L + hours * 3_600L + minutes * 60L + seconds) * 1_000L
    if (deltaMs < 5_000L || deltaMs > 365L * 86_400_000L) return null
    return ParsedReminderCommand(nowMs + deltaMs, rest.take(240))
}

internal fun formatRelativeTime(triggerAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffSec = ((triggerAtMs - nowMs) / 1000L)
    if (diffSec <= 0L) return "vencido"
    val d = diffSec / 86_400L
    val h = (diffSec % 86_400L) / 3_600L
    val m = (diffSec % 3_600L) / 60L
    val s = diffSec % 60L
    return when {
        d > 0 -> "em ${d}d ${h}h"
        h > 0 && m > 0 -> "em ${h}h ${m}m"
        h > 0 -> "em ${h}h"
        m > 0 -> "em ${m}m"
        else -> "em ${s}s"
    }
}

internal fun serializeReminders(items: List<LocalReminder>): String {
    val arr = JSONArray()
    items.forEach { r ->
        arr.put(
            JSONObject()
                .put("id", r.id)
                .put("text", r.text)
                .put("triggerAtMs", r.triggerAtMs)
                .put("done", r.done)
        )
    }
    return arr.toString()
}

internal fun deserializeReminders(json: String): List<LocalReminder> {
    val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optLong("id", 0L)
            val text = obj.optString("text", "").trim()
            val at = obj.optLong("triggerAtMs", 0L)
            if (id > 0L && text.isNotBlank() && at > 0L) {
                add(LocalReminder(id, text, at, obj.optBoolean("done", false)))
            }
        }
    }.sortedWith(compareBy<LocalReminder> { it.done }.thenBy { it.triggerAtMs })
}

/** Persistent local reminder store backed by SharedPreferences + AlarmManager. */
internal object ReminderStore {
    private const val PREFS = "openrt_reminders"
    private const val MAX_ITEMS = 60

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun list(context: Context): List<LocalReminder> =
        deserializeReminders(prefs(context).getString("items", "[]").orEmpty())

    @Synchronized
    fun schedule(context: Context, text: String, triggerAtMs: Long): LocalReminder {
        val app = context.applicationContext
        val clean = text.trim().take(240)
        require(clean.isNotBlank()) { "Descreva o lembrete." }
        val now = System.currentTimeMillis()
        require(triggerAtMs > now + 1_000L) { "Escolha um horário futuro." }
        val id = now and 0x7FFF_FFFFL
        val item = LocalReminder(id = if (id == 0L) 1L else id, text = clean, triggerAtMs = triggerAtMs, done = false)
        val current = list(app)
            .filterNot { it.id == item.id }
            .sortedWith(compareBy<LocalReminder> { it.done }.thenByDescending { it.triggerAtMs })
            .take(MAX_ITEMS - 1)
        prefs(app).edit().putString("items", serializeReminders(current + item)).apply()
        setAlarm(app, item)
        AppLog.i("Lembrete", "Agendado para ${formatRelativeTime(triggerAtMs, now)}")
        return item
    }

    @Synchronized
    fun markDone(context: Context, id: Long) {
        val app = context.applicationContext
        val updated = list(app).map { if (it.id == id) it.copy(done = true) else it }
        prefs(app).edit().putString("items", serializeReminders(updated)).apply()
    }

    @Synchronized
    fun remove(context: Context, id: Long) {
        val app = context.applicationContext
        cancelAlarm(app, id)
        val updated = list(app).filterNot { it.id == id }
        prefs(app).edit().putString("items", serializeReminders(updated)).apply()
    }

    @Synchronized
    fun clearCompleted(context: Context) {
        val app = context.applicationContext
        val updated = list(app).filterNot { it.done }
        prefs(app).edit().putString("items", serializeReminders(updated)).apply()
    }

    fun reschedulePending(context: Context) {
        val app = context.applicationContext
        list(app).filter { !it.done }.forEach { setAlarm(app, it) }
    }

    private fun pendingIntent(context: Context, id: Long, text: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra("reminder_id", id)
            .putExtra("reminder_text", text)
        return PendingIntent.getBroadcast(
            context,
            (id.toInt() and 0x3FFF_FFFF) + 20_000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAlarm(context: Context, item: LocalReminder) {
        val mgr = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            mgr.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                item.triggerAtMs,
                pendingIntent(context, item.id, item.text)
            )
        }
    }

    private fun cancelAlarm(context: Context, id: Long) {
        val mgr = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            (id.toInt() and 0x3FFF_FFFF) + 20_000,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        runCatching { mgr.cancel(pi); pi.cancel() }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("reminder_id", 0L)
        val text = intent.getStringExtra("reminder_text")?.trim().orEmpty()
        if (id <= 0L || text.isBlank()) return
        ReminderStore.markDone(context, id)
        NotificationHelper.notifyReminder(context, id, text)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            NotificationHelper.ensureChannels(context)
            ReminderStore.reschedulePending(context)
        }
    }
}

internal fun formatReminderTimestamp(triggerAtMs: Long): String {
    val sdf = java.text.SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"))
    return sdf.format(java.util.Date(triggerAtMs))
}
