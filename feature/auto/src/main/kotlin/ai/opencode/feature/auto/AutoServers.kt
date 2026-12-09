package ai.opencode.feature.auto

import ai.opencode.core.sharing.shared
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.ServerSharedKeys

/** The server the phone app is connected to, as the car service sees it in the same process. */
object AutoServers {
    fun saved(): OpenCodeServer? =
        shared(ServerSharedKeys.savedServer).value
            ?: shared(ServerSharedKeys.savedServers).value.firstOrNull()
}
