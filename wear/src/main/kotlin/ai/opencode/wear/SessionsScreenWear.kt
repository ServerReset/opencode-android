package ai.opencode.wear

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveSession
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text

/** The full-round black canvas every screen sits on. */
@Composable
fun WearScreen(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Every root session on the paired computer, newest first. */
@Composable
fun SessionsScreen(navController: NavHostController) {
    val drive = remember { DriveClient() }
    var sessions by remember { mutableStateOf<List<DriveSession>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableIntStateOf(0) }
    val server = rememberWearServer()

    LaunchedEffect(refresh, server) {
        loading = true
        error = null
        if (server == null) {
            sessions = emptyList()
            loading = false
            return@LaunchedEffect
        }
        try {
            sessions = drive.sessions(server).sessions
        } catch (failure: Exception) {
            error = failure.message
        } finally {
            loading = false
        }
    }

    WearScreen {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberScalingLazyListState(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ListHeader {
                    Text(text = stringResource(R.string.wear_app_name), textAlign = TextAlign.Center)
                }
            }
            item {
                Button(
                    onClick = { navController.navigate(WearRoutes.SETTINGS) },
                    label = {
                        Text(
                            if (server == null) stringResource(R.string.wear_set_up_server)
                            else stringResource(R.string.wear_settings),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = { refresh += 1 },
                    label = { Text(stringResource(R.string.wear_refresh)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (loading) item { Text(stringResource(R.string.wear_loading)) }
            error?.let { message ->
                item {
                    Text(
                        text = stringResource(R.string.wear_error, message),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
                item {
                    Button(
                        onClick = { refresh += 1 },
                        label = { Text(stringResource(R.string.wear_retry)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (!loading && error == null && sessions.isEmpty()) {
                item {
                    Text(
                        text = stringResource(if (server == null) R.string.wear_no_server else R.string.wear_sessions_empty),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            items(sessions, key = { it.id }) { session ->
                Button(
                    onClick = { navController.navigate(WearRoutes.session(session.id)) },
                    label = { Text(session.title) },
                    secondaryLabel = { Text(session.subtitle()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
