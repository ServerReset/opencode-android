package ai.opencode.feature.system.notifications

import ai.opencode.feature.system.NotificationDestination
import ai.opencode.feature.system.R
import ai.opencode.feature.system.liveactivity.SessionActivityAttributes
import ai.opencode.feature.system.liveactivity.SessionActivityAttributes.ContentState.Phase
import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat

/**
 * A run from this phone that settled while the app was away: Done, Failed, Stopped or
 * Needs your input, each on its own channel, with a reply box that sends into the session
 * like the chat's composer would.
 */
object SessionAttentionNotifications {
    const val TAG = "session-attention"
    const val KEY_REPLY = "reply"
    const val EXTRA_SESSION_ID = "session_id"
    const val EXTRA_SERVER_KEY = "server_key"
    const val ACTION_REPLY = "ai.opencode.session.REPLY"
    const val ACTION_STOP = "ai.opencode.session.STOP"
    const val ACTION_CONTINUE = "ai.opencode.session.CONTINUE"

    enum class Kind(val channel: String, val channelLabel: Int, val importance: Int, val title: Int, val message: Int) {
        Done(SystemNotificationChannels.PUSH_FINISHED, R.string.system_channel_push_finished, NotificationManager.IMPORTANCE_DEFAULT, R.string.system_attention_done_title, R.string.system_attention_done_message),
        Failed(SystemNotificationChannels.PUSH_FAILED, R.string.system_channel_push_failed, NotificationManager.IMPORTANCE_HIGH, R.string.system_attention_failed_title, R.string.system_attention_failed_message),
        Stopped(SystemNotificationChannels.PUSH_STOPPED, R.string.system_channel_push_stopped, NotificationManager.IMPORTANCE_DEFAULT, R.string.system_attention_stopped_title, R.string.system_attention_stopped_message),
        NeedsInput(SystemNotificationChannels.PUSH_ATTENTION, R.string.system_channel_push_attention, NotificationManager.IMPORTANCE_HIGH, R.string.system_attention_input_title, R.string.system_attention_input_message),
    }

    fun kind(phase: Phase): Kind? = when (phase) {
        Phase.working -> null
        Phase.needsInput -> Kind.NeedsInput
        Phase.done -> Kind.Done
        Phase.failed -> Kind.Failed
        Phase.stopped -> Kind.Stopped
    }

    fun notify(context: Context, attributes: SessionActivityAttributes, content: SessionActivityAttributes.ContentState) {
        val kind = kind(content.phase) ?: return
        if (SessionNotifications.shared.isOnScreen(attributes.sessionID)) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        SystemNotificationChannels.ensure(context)

        val id = attributes.sessionID.hashCode()
        val agent = Person.Builder().setName(context.getString(R.string.system_attention_agent)).build()
        val body = content.preview?.takeIf { it.isNotBlank() } ?: context.getString(kind.message)
        val style = NotificationCompat.MessagingStyle(agent)
            .setConversationTitle(content.title)
            .addMessage(body, 0, agent)

        val replyIntent = Intent(context, SessionAttentionReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_SESSION_ID, attributes.sessionID)
            putExtra(EXTRA_SERVER_KEY, attributes.serverKey)
        }
        val replyPending = PendingIntent.getBroadcast(
            context,
            id,
            replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val reply = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.system_push_action_reply),
            replyPending,
        )
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel(context.getString(R.string.system_push_hint_reply)).build())
            .setAllowGeneratedReplies(true)
            .build()

        val server = SessionNotifications.shared.serverWithID(attributes.serverID ?: attributes.serverKey)
        val channel = if (server != null) {
            SystemNotificationChannels.serverChannel(context, kind.channel, server.persistenceID, server.displayName, context.getString(kind.channelLabel), kind.importance)
        } else {
            SystemNotificationChannels.ensureBase(context, kind.channel, kind.channelLabel, kind.importance)
            kind.channel
        }
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_opencode_mark)
            .setContentTitle(content.title)
            .setContentText(body)
            .setSubText(context.getString(kind.title))
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .addAction(reply)
        val destination = attributes.serverID?.let { NotificationDestination(it, attributes.sessionID) }
        val open = destination?.intent(context) ?: attributes.url?.let { url ->
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        if (open != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        }
        val continueIntent = Intent(context, SessionAttentionReceiver::class.java).apply {
            action = ACTION_CONTINUE
            putExtra(EXTRA_SESSION_ID, attributes.sessionID)
            putExtra(EXTRA_SERVER_KEY, attributes.serverKey)
        }
        val continuePending = PendingIntent.getBroadcast(
            context,
            id + 2,
            continueIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(
            NotificationCompat.Action.Builder(0, context.getString(R.string.system_attention_continue), continuePending).build(),
        )
        if (content.phase == Phase.needsInput || content.phase == Phase.working) {
            val stopIntent = Intent(context, SessionAttentionReceiver::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_SESSION_ID, attributes.sessionID)
                putExtra(EXTRA_SERVER_KEY, attributes.serverKey)
            }
            val stopPending = PendingIntent.getBroadcast(
                context,
                id + 1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                NotificationCompat.Action.Builder(0, context.getString(R.string.system_attention_stop), stopPending).build(),
            )
        }
        runCatching { NotificationManagerCompat.from(context).notify(TAG, id, builder.build()) }
    }

    fun cancel(context: Context, sessionID: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(TAG, sessionID.hashCode()) }
    }
}
