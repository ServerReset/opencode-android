package ai.opencode.wear

import ai.opencode.core.sharing.shared
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.ServerSharedKeys
import android.content.Context

/**
 * The watch's own copy of the server connection: the same server the phone app pairs with.
 * It lives in the shared keychain store (Keystore-encrypted), not in plain preferences.
 */
object WearConfig {
    fun server(context: Context): OpenCodeServer? = shared(ServerSharedKeys.savedServer).value

    fun save(context: Context, server: OpenCodeServer) {
        shared(ServerSharedKeys.savedServer).set(server)
        shared(ServerSharedKeys.savedServers).set(listOf(server))
    }

    fun clear(context: Context) {
        shared(ServerSharedKeys.savedServer).set(null)
        shared(ServerSharedKeys.savedServers).set(emptyList())
    }
}
