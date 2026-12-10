package ai.opencode.wear

import ai.opencode.feature.drive.DriveClient
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.launch

/** Speech first, with typed text and one-tap suggestions when the watch has no recognizer. */
@Composable
fun ReplyScreen(navController: NavHostController, sessionID: String) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val drive = remember { DriveClient() }
    val scope = rememberCoroutineScope()
    val server = rememberWearServer()
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var noVoice by remember { mutableStateOf(false) }
    val suggestions = listOf(
        stringResource(R.string.wear_quick_continue),
        stringResource(R.string.wear_quick_fix),
        stringResource(R.string.wear_quick_status),
        stringResource(R.string.wear_quick_tests),
    )

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || sending) return
        if (server == null) {
            error = resources.getString(R.string.wear_no_server)
            return
        }
        sending = true
        error = null
        scope.launch {
            try {
                drive.send(server, sessionID, trimmed)
                navController.popBackStack()
            } catch (failure: Exception) {
                error = resources.getString(R.string.wear_send_failed, failure.message)
                sending = false
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) draft = spoken
        }
    }

    fun speak() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, resources.getString(R.string.wear_reply_hint))
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            noVoice = true
            return
        }
        voiceLauncher.launch(intent)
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
                ListHeader { Text(text = stringResource(R.string.wear_reply_title), textAlign = TextAlign.Center) }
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
            item {
                Button(
                    onClick = ::speak,
                    label = { Text(stringResource(R.string.wear_speak)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (noVoice) {
                item {
                    Text(
                        text = stringResource(R.string.wear_no_voice),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(text = stringResource(R.string.wear_your_reply), style = MaterialTheme.typography.labelMedium)
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { field ->
                                Box {
                                    if (draft.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.wear_reply_hint),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    field()
                                }
                            },
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = { send(draft) },
                    label = { Text(stringResource(if (sending) R.string.wear_sending else R.string.wear_send)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            error?.let { message ->
                item {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            for (suggestion in suggestions) {
                item(key = suggestion) {
                    CompactButton(
                        onClick = { send(suggestion) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = suggestion, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
