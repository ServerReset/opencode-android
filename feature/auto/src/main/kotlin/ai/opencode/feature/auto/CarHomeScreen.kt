package ai.opencode.feature.auto

import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeIconSize
import ai.opencode.core.ui.OpenCodePrimaryButton
import ai.opencode.core.ui.OpenCodeSecondaryButton
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeSpacing
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTextField
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DrivePermission
import ai.opencode.feature.drive.DriveSession
import ai.opencode.server.model.OpenCodePermissionReply
import ai.opencode.server.model.OpenCodeSession
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The custom car UI: OpenCode's own components in a wide, glanceable layout, not the
 * Car App Library templates.
 *
 * - Two panes on a wide head unit (session rail + chat), one pane on a narrow window.
 * - Voice first: the mic is the primary control and the only input while driving.
 * - The keyboard composer appears only in Parked mode.
 */
@Composable
fun CarHomeScreen() {
    val drive = remember { DriveClient() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val server = remember { AutoServers.saved() }

    var sessions by remember { mutableStateOf<List<DriveSession>>(emptyList()) }
    var selected by remember { mutableStateOf<OpenCodeSession?>(null) }
    var messages by remember { mutableStateOf<List<DriveMessage>>(emptyList()) }
    var permission by remember { mutableStateOf<DrivePermission?>(null) }
    var running by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var isParked by remember { mutableStateOf(false) }
    var wantsKeyboard by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    fun fail(failure: Throwable) {
        error = failure.message ?: "Something went wrong"
    }

    fun loadSessions() {
        val srv = server ?: run {
            loading = false
            error = "Connect to a computer in the OpenCode app first."
            return
        }
        scope.launch {
            loading = true
            try {
                sessions = drive.sessions(srv).sessions
                error = null
            } catch (failure: Exception) {
                fail(failure)
            } finally {
                loading = false
            }
        }
    }

    fun refreshSession() {
        val srv = server ?: return
        val current = selected ?: return
        scope.launch {
            try {
                val detail = drive.sessionDetail(srv, current)
                messages = detail.messages
                permission = detail.permission
                running = detail.isActive
                error = null
            } catch (failure: Exception) {
                fail(failure)
            }
        }
    }

    fun open(session: DriveSession) {
        val srv = server ?: return
        scope.launch {
            loading = true
            error = null
            try {
                val fresh = drive.session(srv, session.id)
                selected = fresh
                val detail = drive.sessionDetail(srv, fresh)
                messages = detail.messages
                permission = detail.permission
                running = detail.isActive
            } catch (failure: Exception) {
                fail(failure)
            } finally {
                loading = false
            }
        }
    }

    fun send(text: String) {
        val srv = server ?: return
        val current = selected ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        draft = ""
        notice = "Sending…"
        scope.launch {
            try {
                drive.send(srv, current.id, trimmed)
                notice = "Sent."
                running = true
                val detail = drive.sessionDetail(srv, current)
                messages = detail.messages
                permission = detail.permission
                running = detail.isActive
            } catch (failure: Exception) {
                notice = "Couldn’t send: ${failure.message}"
            }
        }
    }

    fun stop() {
        val srv = server ?: return
        val current = selected ?: return
        scope.launch {
            try {
                drive.stop(srv, current.id)
                notice = "Stopped."
                running = false
                refreshSession()
            } catch (failure: Exception) {
                notice = "Couldn’t stop: ${failure.message}"
            }
        }
    }

    fun answer(reply: OpenCodePermissionReply) {
        val srv = server ?: return
        val pending = permission ?: return
        val current = selected ?: return
        scope.launch {
            try {
                drive.answerPermission(srv, current.id, pending.id, reply)
                notice = if (reply == OpenCodePermissionReply.Reject) "Rejected." else "Approved."
                refreshSession()
            } catch (failure: Exception) {
                notice = "Couldn’t answer: ${failure.message}"
            }
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) send(spoken)
    }

    fun speak() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to OpenCode")
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            isParked = true
            wantsKeyboard = true
            notice = "No voice input here - type instead."
            return
        }
        voice.launch(intent)
    }

    LaunchedEffect(Unit) { loadSessions() }

    BoxWithConstraints(Modifier.fillMaxSize().background(OpenCodeTheme.colors.canvas)) {
        val scale = CarHomeLayout.scale(maxWidth.value, maxHeight.value)
        val twoPanes = CarHomeLayout.panes(maxWidth.value) == 2
        val input = CarHomeLayout.input(isParked, wantsKeyboard)
        var showRail by remember { mutableStateOf(false) }

        Row(Modifier.fillMaxSize()) {
            if (twoPanes) {
                SessionRail(
                    sessions = sessions,
                    selectedID = selected?.id,
                    loading = loading,
                    onRefresh = ::loadSessions,
                    onOpen = ::open,
                    modifier = Modifier.width(CarHomeLayout.railWidthDp(scale).dp).fillMaxHeight(),
                )
                Box(Modifier.width(1.dp).fillMaxHeight().background(OpenCodeTheme.colors.border))
            }
            Chat(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                scale = scale,
                title = selected?.title ?: "OpenCode",
                subtitle = when {
                    selected == null -> if (loading) "Loading sessions…" else "Pick a session to start"
                    running -> "Working…"
                    else -> "Idle"
                },
                running = running,
                messages = messages,
                permission = permission,
                error = error,
                notice = notice,
                isParked = isParked,
                input = input,
                draft = draft,
                onDraftChange = { draft = it },
                onParkedChange = {
                    isParked = it
                    if (!it) wantsKeyboard = false
                },
                onKeyboardToggle = { wantsKeyboard = !wantsKeyboard },
                onSpeak = ::speak,
                onSend = ::send,
                onStop = ::stop,
                onRefresh = ::refreshSession,
                onApprove = { answer(OpenCodePermissionReply.Once) },
                onReject = { answer(OpenCodePermissionReply.Reject) },
                onShowSessions = if (twoPanes) null else ({ showRail = true }),
                hasSession = selected != null,
            )
        }

        if (!twoPanes && showRail) {
            SessionRail(
                sessions = sessions,
                selectedID = selected?.id,
                loading = loading,
                onRefresh = ::loadSessions,
                onOpen = {
                    open(it)
                    showRail = false
                },
                onClose = { showRail = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SessionRail(
    sessions: List<DriveSession>,
    selectedID: String?,
    loading: Boolean,
    onRefresh: () -> Unit,
    onOpen: (DriveSession) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    val colors = OpenCodeTheme.colors
    Column(modifier.background(colors.groupedCanvas).padding(OpenCodeSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sessions", style = OpenCodeTextStyles.title2, color = colors.text)
            Spacer(Modifier.weight(1f))
            RailIcon(SFSymbol.ArrowClockwise, "Refresh sessions", onRefresh)
            if (onClose != null) RailIcon(SFSymbol.Xmark, "Close sessions", onClose)
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = OpenCodeSpacing.s8))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s6),
            contentPadding = PaddingValues(vertical = OpenCodeSpacing.s12),
        ) {
            items(sessions, key = { it.id }) { session ->
                SessionRow(session, selected = session.id == selectedID, onClick = { onOpen(session) })
            }
        }
    }
}

@Composable
private fun RailIcon(symbol: SFSymbol, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        OpenCodeIcon(symbol, contentDescription = description, size = OpenCodeIconSize.medium)
    }
}

@Composable
private fun SessionRow(session: DriveSession, selected: Boolean, onClick: () -> Unit) {
    val colors = OpenCodeTheme.colors
    val shape = OpenCodeShape.card
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.selection else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = OpenCodeSpacing.s12, vertical = OpenCodeSpacing.s10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (session.isActive) colors.signal else colors.tertiaryText),
        )
        Spacer(Modifier.width(OpenCodeSpacing.s12))
        Column(Modifier.weight(1f)) {
            Text(
                session.title,
                style = OpenCodeTextStyles.headline,
                color = if (selected) colors.onSelection else colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                session.subtitle(),
                style = OpenCodeTextStyles.footnote,
                color = if (selected) colors.onSelection.copy(alpha = 0.75f) else colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chat(
    modifier: Modifier,
    scale: Float,
    title: String,
    subtitle: String,
    running: Boolean,
    messages: List<DriveMessage>,
    permission: DrivePermission?,
    error: String?,
    notice: String?,
    isParked: Boolean,
    input: CarInput,
    draft: String,
    onDraftChange: (String) -> Unit,
    onParkedChange: (Boolean) -> Unit,
    onKeyboardToggle: () -> Unit,
    onSpeak: () -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRefresh: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onShowSessions: (() -> Unit)?,
    hasSession: Boolean,
) {
    val colors = OpenCodeTheme.colors
    Column(modifier.padding(horizontal = OpenCodeSpacing.s24, vertical = OpenCodeSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onShowSessions != null) RailIcon(SFSymbol.ChevronLeft, "Sessions", onShowSessions)
            Column(Modifier.weight(1f)) {
                Text(title, style = OpenCodeTextStyles.title2, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = OpenCodeTextStyles.footnote, color = colors.secondaryText)
            }
        }
        Spacer(Modifier.height(OpenCodeSpacing.s8))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            OpenCodeSecondaryButton(
                text = if (isParked) "Parked" else "Driving",
                onClick = { onParkedChange(!isParked) },
            )
            if (isParked) {
                OpenCodeSecondaryButton(
                    text = if (input == CarInput.Keyboard) "Voice" else "Keyboard",
                    onClick = onKeyboardToggle,
                )
            }
            if (running) {
                OpenCodeSecondaryButton(text = "Stop", onClick = onStop, role = ai.opencode.core.ui.OpenCodeButtonRole.Destructive)
            } else {
                OpenCodeSecondaryButton(text = "Refresh", onClick = onRefresh)
            }
        }
        Spacer(Modifier.height(OpenCodeSpacing.s12))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s10),
            contentPadding = PaddingValues(vertical = OpenCodeSpacing.s8),
        ) {
            if (messages.isEmpty()) {
                item {
                    Text(
                        text = if (hasSession) "No recent replies yet." else "Pick a session to start.",
                        style = OpenCodeTextStyles.body,
                        color = colors.tertiaryText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = OpenCodeSpacing.s24),
                    )
                }
            }
            items(messages, key = { it.id }) { message -> MessageCard(message, scale) }
        }

        permission?.let { pending ->
            Spacer(Modifier.height(OpenCodeSpacing.s8))
            PermissionCard(pending, onApprove, onReject)
        }
        if (error != null || notice != null) {
            Spacer(Modifier.height(OpenCodeSpacing.s8))
            Text(
                text = error ?: notice.orEmpty(),
                style = OpenCodeTextStyles.footnote,
                color = if (error != null) colors.danger else colors.secondaryText,
            )
        }
        Spacer(Modifier.height(OpenCodeSpacing.s12))
        Composer(
            scale = scale,
            input = input,
            draft = draft,
            onDraftChange = onDraftChange,
            onSpeak = onSpeak,
            onSend = onSend,
            enabled = hasSession,
        )
    }
}

@Composable
private fun MessageCard(message: DriveMessage, scale: Float) {
    val colors = OpenCodeTheme.colors
    val shape = OpenCodeShape.card
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.groupedCard)
            .border(1.dp, colors.border, shape)
            .padding(OpenCodeSpacing.s16),
    ) {
        Text("Assistant", style = OpenCodeTextStyles.caption1, color = colors.tertiaryText)
        Spacer(Modifier.height(OpenCodeSpacing.s4))
        Text(message.text, style = OpenCodeTextStyles.body, color = colors.text)
    }
}

@Composable
private fun PermissionCard(pending: DrivePermission, onApprove: () -> Unit, onReject: () -> Unit) {
    val colors = OpenCodeTheme.colors
    val shape = OpenCodeShape.card
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.groupedCard)
            .border(1.dp, colors.warning, shape)
            .padding(OpenCodeSpacing.s16),
    ) {
        Text("Approval needed", style = OpenCodeTextStyles.headline, color = colors.warning)
        Text(pending.title, style = OpenCodeTextStyles.body, color = colors.text)
        Spacer(Modifier.height(OpenCodeSpacing.s12))
        Row(horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8)) {
            OpenCodePrimaryButton(text = "Approve", onClick = onApprove)
            OpenCodeSecondaryButton(text = "Reject", onClick = onReject, role = ai.opencode.core.ui.OpenCodeButtonRole.Destructive)
        }
    }
}

@Composable
private fun Composer(
    scale: Float,
    input: CarInput,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSpeak: () -> Unit,
    onSend: (String) -> Unit,
    enabled: Boolean,
) {
    val colors = OpenCodeTheme.colors
    Column(Modifier.fillMaxWidth()) {
        if (input == CarInput.Keyboard) {
            OpenCodeTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = "Message OpenCode",
                maxLines = 3,
            )
            Spacer(Modifier.height(OpenCodeSpacing.s8))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s10)) {
            if (enabled) {
                QuickAction("Continue") { onSend("Continue") }
                QuickAction("Status") { onSend("What’s the status?") }
                QuickAction("Fix it") { onSend("Fix what failed and continue") }
            }
            Spacer(Modifier.weight(1f))
            if (input == CarInput.Keyboard) {
                OpenCodePrimaryButton(
                    text = "Send",
                    onClick = { onSend(draft) },
                    enabled = draft.isNotBlank(),
                )
                Spacer(Modifier.width(OpenCodeSpacing.s8))
            }
            MicButton(size = (72f * scale).dp, enabled = enabled, onClick = onSpeak)
        }
    }
}

@Composable
private fun QuickAction(text: String, onClick: () -> Unit) {
    OpenCodeSecondaryButton(text = text, onClick = onClick)
}

@Composable
private fun MicButton(size: Dp, enabled: Boolean, onClick: () -> Unit) {
    val colors = OpenCodeTheme.colors
    val foreground = if (enabled) colors.sendButtonForeground else colors.tertiaryText
    Row(
        Modifier
            .height(size)
            .clip(CircleShape)
            .background(if (enabled) colors.sendButtonBackground else colors.groupedCard)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = size * 0.32f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
    ) {
        OpenCodeIcon(SFSymbol.MicFill, contentDescription = null, size = size * 0.36f, tint = foreground)
        Text("Speak", style = OpenCodeTextStyles.headline, color = foreground)
    }
}
