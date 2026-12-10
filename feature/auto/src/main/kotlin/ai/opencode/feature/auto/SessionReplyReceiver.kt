package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveClient
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Answers a session notification: sends the spoken/typed reply, or stops the run. */
class SessionReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionID = intent.getStringExtra(SessionReplyNotifications.EXTRA_SESSION_ID) ?: return
        val action = intent.action
        val text = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(SessionReplyNotifications.KEY_REPLY)
            ?.toString()
            ?.trim()
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val server = AutoServers.saved() ?: return@launch
                val drive = DriveClient()
                when (action) {
                    SessionReplyNotifications.ACTION_REPLY -> if (!text.isNullOrEmpty()) drive.send(server, sessionID, text)
                    SessionReplyNotifications.ACTION_STOP -> drive.stop(server, sessionID)
                }
            } catch (_: Exception) {
                // The next browse refreshes the notification.
            } finally {
                SessionReplyNotifications.cancel(context, sessionID)
                pending.finish()
            }
        }
    }
}
