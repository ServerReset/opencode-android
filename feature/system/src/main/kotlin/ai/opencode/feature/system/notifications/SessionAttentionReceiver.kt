package ai.opencode.feature.system.notifications

import ai.opencode.core.dependencies.dependency
import ai.opencode.core.sharing.shared
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.ServerSharedKeys
import ai.opencode.server.model.OpenCodeDelivery
import ai.opencode.server.sendPromptConfirming
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Sends the reply typed or spoken into an attention notification, or stops the run. */
class SessionAttentionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionID = intent.getStringExtra(SessionAttentionNotifications.EXTRA_SESSION_ID) ?: return
        val serverKey = intent.getStringExtra(SessionAttentionNotifications.EXTRA_SERVER_KEY)
        val text = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(SessionAttentionNotifications.KEY_REPLY)
            ?.toString()
            ?.trim()
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val saved = shared(ServerSharedKeys.savedServers).value
                val server = saved.firstOrNull { it.persistenceID == serverKey }
                    ?: shared(ServerSharedKeys.savedServer).value
                    ?: return@launch
                val client = dependency(OpenCodeClient)
                when (intent.action) {
                    SessionAttentionNotifications.ACTION_REPLY ->
                        if (!text.isNullOrEmpty()) {
                            client.sendPromptConfirming(server, sessionID, text, OpenCodeDelivery.Steer)
                        }
                    SessionAttentionNotifications.ACTION_STOP -> client.interrupt(server, sessionID)
                    SessionAttentionNotifications.ACTION_CONTINUE ->
                        client.sendPromptConfirming(server, sessionID, "Continue", OpenCodeDelivery.Steer)
                }
            } catch (_: Exception) {
                // The notification is gone either way; the session screen shows the failure.
            } finally {
                SessionAttentionNotifications.cancel(context, sessionID)
                pending.finish()
            }
        }
    }
}
