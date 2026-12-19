package ai.opencode.feature.system.notifications

import ai.opencode.feature.system.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/**
 * Android notification channels for Live Updates and notifications. Created on first use
 * (idempotent). One per kind, so each can be silenced on its own.
 */
object SystemNotificationChannels {
    /** A voice call's Live Update. */
    const val VOICE_CALL = "voice-call"
    /** A hands-free recording's Live Update. */
    const val DICTATION = "dictation"
    /** A run sent from this phone, while the app is away. */
    const val SESSION_RUN = "session-run"
    /** A push of a kind this app doesn't know. */
    const val SESSIONS = "sessions"
    /** A session waits on a permission or a question. */
    const val PUSH_ATTENTION = "push-attention"
    /** A session finished. */
    const val PUSH_FINISHED = "push-finished"
    /** A session failed. */
    const val PUSH_FAILED = "push-failed"
    /** A session's run was stopped. */
    const val PUSH_STOPPED = "push-stopped"
    /** The share sheet's “sent” and “continue” notices. */
    const val SHARE = "share"

    /** The per-server channel id for [base]: one channel per server per kind, keyed by persistence ID. */
    fun serverChannelID(base: String, serverID: String): String =
        base + ":" + serverID.replace(Regex("[^A-Za-z0-9_-]"), "_")

    /**
     * The channel for [base] notifications from one server, created on first use named
     * "<server> • <kind>". Falls back to [base] when no manager is available.
     */
    fun serverChannel(context: Context, base: String, serverID: String, serverName: String, kindLabel: String, importance: Int): String {
        ensure(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return base
        val id = serverChannelID(base, serverID)
        manager.createNotificationChannel(NotificationChannel(id, "$serverName • $kindLabel", importance))
        return id
    }

    /** Creates one base kind channel on demand (the per-server fallback). */
    fun ensureBase(context: Context, base: String, labelRes: Int, importance: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(base, context.getString(labelRes), importance))
    }

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // One-time migration: push kinds now post to per-server channels, so
        // the pre-created base channels are deleted once instead of lingering
        // as duplicates in Settings. Fallbacks recreate a base lazily.
        val prefs = context.applicationContext.getSharedPreferences("notification_channels", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("per_server_channels", false)) {
            listOf(PUSH_ATTENTION, PUSH_FINISHED, PUSH_FAILED, PUSH_STOPPED, SESSIONS).forEach { manager.deleteNotificationChannel(it) }
            prefs.edit().putBoolean("per_server_channels", true).apply()
        }
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(VOICE_CALL, context.getString(R.string.system_channel_voice_calls), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
                NotificationChannel(DICTATION, context.getString(R.string.system_channel_recording), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
                NotificationChannel(SESSION_RUN, context.getString(R.string.system_channel_session_runs), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
                NotificationChannel(SHARE, context.getString(R.string.system_channel_shared_items), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setShowBadge(false)
                },
            ),
        )
    }
}
