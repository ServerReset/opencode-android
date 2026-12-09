package ai.opencode.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.navigation.NavHostController
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController

/** The watch's screens: sessions, one session, the reply box, and the server settings. */
@Composable
fun WearApp() {
    val navController = rememberSwipeDismissableNavController()
    SwipeDismissableNavHost(navController = navController, startDestination = "sessions") {
        composable("sessions") { SessionsScreen(navController) }
        composable("session/{id}") { entry ->
            SessionScreen(navController, entry.arguments?.getString("id").orEmpty())
        }
        composable("reply/{id}") { entry ->
            ReplyScreen(navController, entry.arguments?.getString("id").orEmpty())
        }
        composable("settings") { SettingsScreen(navController) }
    }
}

/** The saved server as Compose state: saving it in settings updates every screen. */
@Composable
fun rememberWearServer(): ai.opencode.server.OpenCodeServer? {
    val flow = remember { ai.opencode.core.sharing.shared(ai.opencode.server.ServerSharedKeys.savedServer).flow }
    return flow.collectAsState().value
}

/** The route helpers, one place for the strings the graph and the screens share. */
object WearRoutes {
    const val SESSIONS = "sessions"
    const val SETTINGS = "settings"
    fun session(id: String) = "session/$id"
    fun reply(id: String) = "reply/$id"

    fun sessionID(entry: androidx.navigation.NavBackStackEntry?): String = entry?.arguments?.getString("id").orEmpty()
}
