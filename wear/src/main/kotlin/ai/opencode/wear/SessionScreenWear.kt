package ai.opencode.wear

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveSessionDetail
import ai.opencode.feature.drive.DriveSpeaker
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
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
    val resources = LocalResources.current
    val drive = remember { DriveClient() }
    val scope = rememberCoroutineScope()
    val server = rememberWearServer()
    var detail by remember { mutableStateOf<DriveSessionDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var confirmStop by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val title = detail?.session?.title ?: stringResource(R.string.wear_session_title)
    val status = stringResource(if (detail?.isActive == true) R.string.wear_working else R.string.wear_idle)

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
                notice = resources.getString(
                    if (reply == OpenCodePermissionReply.Reject) R.string.wear_rejected else R.string.wear_approved,
                )
            } catch (failure: Exception) {
                notice = resources.getString(R.string.wear_answer_failed, failure.message)
            }
            refresh += 1
        }
    }

    fun stop() {
        server ?: return
        scope.launch {
            try {
                drive.stop(server, sessionID)
                notice = resources.getString(R.string.wear_stopped)
            } catch (failure: Exception) {
                notice = resources.getString(R.string.wear_stop_failed, failure.message)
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
                    Text(text = title, textAlign = TextAlign.Center)
                }
            }
            item {
                Text(text = status, textAlign = TextAlign.Center)
            }
            if (server == null) {
                item { Text(text = stringResource(R.string.wear_no_server), textAlign = TextAlign.Center) }
                item {
                    Button(
                        onClick = { navController.navigate(WearRoutes.SETTINGS) },
                        label = { Text(stringResource(R.string.wear_set_up_server)) },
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
                        text = stringResource(R.string.wear_error, text),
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
                        label = { Text(stringResource(R.string.wear_approve)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Button(
                        onClick = { answer(OpenCodePermissionReply.Reject) },
                        label = { Text(stringResource(R.string.wear_reject)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (detail?.hasPendingForm == true) {
                item { Text(text = stringResource(R.string.wear_pending_form), textAlign = TextAlign.Center) }
            }
            item {
                Button(
                    onClick = { navController.navigate(WearRoutes.reply(sessionID)) },
                    label = { Text(stringResource(R.string.wear_reply)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(
                    onClick = { if (confirmStop) stop() else confirmStop = true },
                    label = {
                        Text(
                            stringResource(if (confirmStop) R.string.wear_stop_confirm else R.string.wear_stop),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (detail?.messages.isNullOrEmpty()) {
                item { Text(text = stringResource(R.string.wear_no_messages), textAlign = TextAlign.Center) }
            }
            items(detail?.messages.orEmpty(), key = { it.id }) { message ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(text = speakerLabel(message.speaker), style = MaterialTheme.typography.labelMedium)
                        Text(text = message.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun speakerLabel(speaker: DriveSpeaker): String = stringResource(
    when (speaker) {
        DriveSpeaker.You -> R.string.wear_message_you
        DriveSpeaker.Assistant -> R.string.wear_message_assistant
        DriveSpeaker.Tool -> R.string.wear_message_tool
        DriveSpeaker.System -> R.string.wear_message_system
    },
)
