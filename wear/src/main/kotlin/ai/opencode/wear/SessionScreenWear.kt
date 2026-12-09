package ai.opencode.wear

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveSessionDetail
import ai.opencode.server.model.OpenCodePermissionReply
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One session on the wrist: what it last said, what it is blocked on, and reply/stop. */
@Composable
fun SessionScreen(navController: NavHostController, sessionID: String) {
    val drive = remember { DriveClient() }
    val scope = rememberCoroutineScope()
    val server = rememberWearServer()
    var detail by remember { mutableStateOf<DriveSessionDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmStop by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(sessionID, refresh, server) {
        if (server == null) return@LaunchedEffect
        while (true) {
            try {
                val session = drive.session(server, sessionID)
                detail = drive.sessionDetail(server, session)
                error = null
            } catch (failure: Exception) {
                error = failure.message
            }
            delay(if (detail?.isActive == true) 8_000 else 20_000)
        }
    }

    fun answer(reply: OpenCodePermissionReply) {
        server ?: return
        val permission = detail?.permission ?: return
        scope.launch {
            try {
                drive.answerPermission(server, sessionID, permission.id, reply)
                notice = if (reply == OpenCodePermissionReply.Reject) "Rejected." else "Approved."
            } catch (failure: Exception) {
                notice = "Couldn’t answer: ${failure.message}"
            }
            refresh += 1
        }
    }

    fun stop() {
        server ?: return
        scope.launch {
            try {
                drive.stop(server, sessionID)
                notice = "Stopped."
            } catch (failure: Exception) {
                notice = "Couldn’t stop: ${failure.message}"
            }
            confirmStop = false
            refresh += 1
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
                    Text(
                        text = detail?.session?.title ?: "Session",
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item {
                Text(text = if (detail?.isActive == true) "Working…" else "Idle", textAlign = TextAlign.Center)
            }
            if (server == null) {
                item { Text(text = "Set up your OpenCode server to begin.", textAlign = TextAlign.Center) }
                item {
                    Button(
                        onClick = { navController.navigate(WearRoutes.SETTINGS) },
                        label = { Text("Set up server") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            notice?.let { text ->
                item { Text(text = text, textAlign = TextAlign.Center) }
            }
            error?.let { text ->
                item {
                    Text(
                        text = "Couldn’t load: $text",
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            detail?.permission?.let { permission ->
                item {
                    Text(text = permission.title, textAlign = TextAlign.Center)
                }
                item {
                    Button(
                        onClick = { answer(OpenCodePermissionReply.Once) },
                        label = { Text("Approve once") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Button(
                        onClick = { answer(OpenCodePermissionReply.Reject) },
                        label = { Text("Reject") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (detail?.hasPendingForm == true) {
                item { Text(text = "The agent asked a question. Answer it in the OpenCode app.", textAlign = TextAlign.Center) }
            }
            item {
                Button(
                    onClick = { navController.navigate(WearRoutes.reply(sessionID)) },
                    label = { Text("Reply") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = { if (confirmStop) stop() else confirmStop = true },
                    label = { Text(if (confirmStop) "Tap again to stop" else "Stop run") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (detail?.messages.isNullOrEmpty()) {
                item { Text(text = "No messages yet.", textAlign = TextAlign.Center) }
            }
            items(detail?.messages.orEmpty(), key = { it.id }) { message ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(text = message.speaker.label, style = MaterialTheme.typography.labelMedium)
                        Text(text = message.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
