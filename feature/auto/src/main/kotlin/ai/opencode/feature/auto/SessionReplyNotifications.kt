package ai.opencode.feature.auto

import ai.opencode.feature.system.notifications.SystemNotificationChannels
import ai.opencode.feature.drive.DriveSpeaker
import ai.opencode.feature.drive.DriveMessage
import ai.opencode.server.model.OpenCodeSession
import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat

/**
 * One message-style notification per opened session. Android Auto shows it with the car's
 * reply UI - voice while driving, the keyboard while parked - and a Stop action, which a
 * media-only car surface otherwise has no way to offer.
 */
object SessionReplyNotifications {
    const val CHANNEL_ID = "session_reply"
    const val KEY_REPLY = "reply_text"
    const val EXTRA_SESSION_ID = "session_id"
    const val ACTION_REPLY = "ai.opencode.feature.auto.REPLY"
    const val ACTION_STOP = "ai.opencode.feature.auto.STOP"

    private val notifiedBySession = mutableMapOf<String, MutableSet<String>>()
    private val seededSessions = mutableSetOf<String>()

    /**
     * Posts [messages]' new assistant replies for [session]. The first sighting of a session
     * only seeds the seen set (history is not re-notified); later refreshes post just the fresh
     * replies, on the session's server channel.
     */
    fun postNew(context: Context, session: OpenCodeSession, messages: List<DriveMessage>) {
        val seen = notifiedBySession.getOrPut(session.id) { mutableSetOf() }
        val fresh = messages.filter { it.speaker == DriveSpeaker.Assistant && it.id !in seen }
        seen.addAll(messages.map { it.id })
        if (!seededSessions.add(session.id)) return
        if (fresh.isNotEmpty()) notify(context, session, fresh)
    }

    // The entry checkSelfPermission guard holds for the whole function.
    @SuppressLint("MissingPermission")
    fun notify(context: Context, session: OpenCodeSession, messages: List<DriveMessage>) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val channelId = AutoServers.saved()?.let { server ->
            SystemNotificationChannels.serverChannel(
                context, CHANNEL_ID, server.persistenceID, server.displayName,
                context.getString(R.string.auto_reply_channel), NotificationManager.IMPORTANCE_HIGH,
            )
        } ?: run {
            createChannel(context)
            CHANNEL_ID
        }
        val agent = Person.Builder().setName(context.getString(R.string.auto_message_assistant)).build()
        val style = NotificationCompat.MessagingStyle(agent).setConversationTitle(session.title)
        val shown = messages.take(MAX_MESSAGES)
        if (shown.isEmpty()) style.addMessage(context.getString(R.string.auto_session_empty), 0, agent)
        for (message in shown) style.addMessage(message.text, 0, agent)

        val replyIntent = Intent(context, SessionReplyReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_SESSION_ID, session.id)
        }
        val replyPending = PendingIntent.getBroadcast(
            context,
            notificationID(session.id),
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val reply = NotificationCompat.Action.Builder(
            R.drawable.auto_reply,
            context.getString(R.string.auto_respond),
            replyPending,
        )
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel(context.getString(R.string.auto_reply_hint)).build())
            .setAllowGeneratedReplies(true)
            .build()

        val stopIntent = Intent(context, SessionReplyReceiver::class.java).apply {
            action = ACTION_STOP
            putExtra(EXTRA_SESSION_ID, session.id)
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            notificationID(session.id) + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = NotificationCompat.Action.Builder(0, context.getString(R.string.auto_stop), stopPending).build()

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.auto_reply)
            .setContentTitle(session.title)
            .setContentText(shown.firstOrNull()?.text ?: "")
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(false)
            .addAction(reply)
            .addAction(stop)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationID(session.id), notification) }
    }

    fun cancel(context: Context, sessionID: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationID(sessionID)) }
    }

    private fun notificationID(sessionID: String): Int = sessionID.hashCode()

    private fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.auto_reply_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.auto_reply_channel_description)
                setShowBadge(false)
            },
        )
    }

    private const val MAX_MESSAGES = 5
}
