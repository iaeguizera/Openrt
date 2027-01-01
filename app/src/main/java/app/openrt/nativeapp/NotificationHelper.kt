package app.openrt.nativeapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

internal const val CHANNEL_RESPONSES = "openrt_responses"
internal const val CHANNEL_LIMITS = "openrt_limits"
internal const val CHANNEL_REMINDERS = "openrt_reminders"
internal const val EXTRA_CONVERSATION_ID = "openrt_conversation_id"
internal const val EXTRA_OPEN_REMINDERS = "openrt_open_reminders"

internal data class NotificationPrefs(
    val enabled: Boolean = true,
    val notifyResponses: Boolean = true,
    val notifyLimits: Boolean = true,
    val notifyReminders: Boolean = true,
    val showPreview: Boolean = true
)

/** Tracks foreground visibility so background notifications never interrupt active reading. */
internal object OpenrtLifecycleState {
    @Volatile
    var isAppInForeground: Boolean = false
}

/**
 * Centralized notification manager for Prismind:
 * - Creates dedicated channels upfront (Responses, Provider Limits, Reminders).
 * - Respects Android 13+ POST_NOTIFICATIONS runtime permission and user preferences.
 * - Supports deep-linking straight to a conversation or reminders sheet on tap.
 */
internal object NotificationHelper {
    private const val PREFS_NAME = "openrt_notifications"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readPrefs(context: Context): NotificationPrefs {
        val p = prefs(context)
        return NotificationPrefs(
            enabled = p.getBoolean("enabled", true),
            notifyResponses = p.getBoolean("notify_responses", true),
            notifyLimits = p.getBoolean("notify_limits", true),
            notifyReminders = p.getBoolean("notify_reminders", true),
            showPreview = p.getBoolean("show_preview", true)
        )
    }

    fun writePrefs(context: Context, value: NotificationPrefs) {
        prefs(context).edit()
            .putBoolean("enabled", value.enabled)
            .putBoolean("notify_responses", value.notifyResponses)
            .putBoolean("notify_limits", value.notifyLimits)
            .putBoolean("notify_reminders", value.notifyReminders)
            .putBoolean("show_preview", value.showPreview)
            .apply()
    }

    fun hasPermission(context: Context): Boolean {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!mgr.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val responses = NotificationChannel(
            CHANNEL_RESPONSES,
            "Respostas prontas",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisa quando uma resposta termina em segundo plano."
        }
        val limits = NotificationChannel(
            CHANNEL_LIMITS,
            "Limites de provedores",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Avisa quando um provedor volta a ficar disponível."
        }
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            "Lembretes",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Lembretes agendados no Prismind."
            enableVibration(true)
        }
        mgr.createNotificationChannels(listOf(responses, limits, reminders))
    }

    fun openSystemNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun mainPendingIntent(
        context: Context,
        requestCode: Int,
        conversationId: String? = null,
        openReminders: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (!conversationId.isNullOrBlank()) putExtra(EXTRA_CONVERSATION_ID, conversationId)
            if (openReminders) putExtra(EXTRA_OPEN_REMINDERS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun notifyResponseReady(
        context: Context,
        conversationId: String,
        provider: String,
        responseText: String,
        force: Boolean = false
    ) {
        if (!force && OpenrtLifecycleState.isAppInForeground) return
        val p = readPrefs(context)
        if (!p.enabled || !p.notifyResponses || !hasPermission(context)) return
        ensureChannels(context)
        val body = if (p.showPreview) {
            stripMarkdownForSpeech(responseText).take(220).ifBlank { "Toque para abrir a conversa." }
        } else {
            "Nova resposta disponível. Toque para abrir."
        }
        val title = if (provider.isNotBlank()) "Resposta pronta · $provider" else "Resposta pronta"
        val notification = Notification.Builder(context, CHANNEL_RESPONSES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(mainPendingIntent(context, conversationId.hashCode(), conversationId = conversationId))
            .setAutoCancel(true)
            .setVisibility(if (p.showPreview) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_SECRET)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(conversationId.hashCode(), notification)
        }
    }

    fun notifyBackgroundError(
        context: Context,
        conversationId: String,
        error: MinimalError
    ) {
        if (OpenrtLifecycleState.isAppInForeground || error.severity == ErrorSeverity.INFO) return
        val p = readPrefs(context)
        if (!p.enabled || !p.notifyResponses || !hasPermission(context)) return
        ensureChannels(context)
        val notification = Notification.Builder(context, CHANNEL_RESPONSES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(error.title)
            .setContentText(error.hint.ifBlank { "Toque para revisar." })
            .setContentIntent(mainPendingIntent(context, conversationId.hashCode() + 17, conversationId = conversationId))
            .setAutoCancel(true)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(conversationId.hashCode() + 17, notification)
        }
    }

    fun notifyLimitReset(context: Context, provider: String, estimated: Boolean) {
        val p = readPrefs(context)
        if (!p.enabled || !p.notifyLimits || !hasPermission(context)) return
        ensureChannels(context)
        val message = if (estimated) "Já pode tentar de novo (estimado)."
        else "Limite encerrado. Pode voltar a usar."
        val notification = Notification.Builder(context, CHANNEL_LIMITS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("$provider liberado")
            .setContentText(message)
            .setContentIntent(mainPendingIntent(context, provider.hashCode() + 31))
            .setAutoCancel(true)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(provider.hashCode() + 31, notification)
        }
    }

    fun notifyReminder(context: Context, reminderId: Long, text: String) {
        val p = readPrefs(context)
        if (!p.enabled || !p.notifyReminders || !hasPermission(context)) return
        ensureChannels(context)
        val preview = if (p.showPreview) text.take(240) else "Você tem um lembrete agendado."
        val notification = Notification.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Lembrete · Prismind")
            .setContentText(preview)
            .setStyle(Notification.BigTextStyle().bigText(preview))
            .setContentIntent(mainPendingIntent(context, reminderId.toInt() + 10_000, openReminders = true))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(reminderId.toInt() + 10_000, notification)
        }
    }

    fun sendTestNotification(context: Context): Boolean {
        if (!hasPermission(context)) return false
        ensureChannels(context)
        val notification = Notification.Builder(context, CHANNEL_RESPONSES)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Notificações ativas")
            .setContentText("Você será avisado sobre respostas, limites e lembretes.")
            .setContentIntent(mainPendingIntent(context, 7_777))
            .setAutoCancel(true)
            .build()
        return runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(7_777, notification)
        }.isSuccess
    }
}
