@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package ai.opencode.feature.auto

import ai.opencode.core.ui.AppSkin
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeIconSize
import ai.opencode.core.ui.OpenCodeNotice
import ai.opencode.core.ui.OpenCodeNoticeTone
import ai.opencode.core.ui.OpenCodePrimaryButton
import ai.opencode.core.ui.OpenCodeSecondaryButton
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeSpacing
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTextField
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.rememberAppSkin
import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DrivePermission
import ai.opencode.feature.drive.DriveSession
import ai.opencode.feature.transcript.markdown.rememberMarkdownBlocks
import ai.opencode.feature.transcript.markdown.ui.MarkdownBlocksView
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodePermissionReply
import ai.opencode.server.model.OpenCodeSession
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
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
fun CarHomeScreen(
    drive: DriveClient = remember { DriveClient() },
    initialServer: OpenCodeServer? = remember { AutoServers.saved() },
    voice: CarVoiceInput = rememberCarVoiceInput(),
    speaker: CarSpeaker = rememberCarSpeaker(),
    restrictions: CarRestrictions = rememberCarRestrictions(),
    /** QA preview: render this car state instead of the device's. */
    previewRestriction: CarRestriction? = null,
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var server by remember { mutableStateOf(initialServer) }

    var sessions by remember { mutableStateOf<List<DriveSession>>(emptyList()) }
    var projectDirectories by remember { mutableStateOf<List<String>>(emptyList()) }
    var selected by remember { mutableStateOf<OpenCodeSession?>(null) }
    var messages by remember { mutableStateOf<List<DriveMessage>>(emptyList()) }
    var permission by remember { mutableStateOf<DrivePermission?>(null) }
    var running by remember { mutableStateOf(false) }
    var loadingSessions by remember { mutableStateOf(true) }
    var connecting by remember { mutableStateOf(server == null) }
    var openingSession by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val carRestrictions = if (previewRestriction != null) remember(previewRestriction) { CarRestrictions.preview(previewRestriction) } else restrictions
    var autoParked by remember { mutableStateOf<Boolean?>(null) }
    var manualParked by remember { mutableStateOf<Boolean?>(null) }
    val isParked = carParked(autoParked, manualParked)
    var wantsKeyboard by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    var isMuted by remember { mutableStateOf(false) }
    var spokenID by remember { mutableStateOf<String?>(null) }
    val keyboardFocus = remember { FocusRequester() }

    fun fail(failure: Throwable) {
        error = failure.message ?: resources.getString(R.string.car_error_generic)
    }

    fun loadSessions() {
        val srv = server ?: AutoServers.saved().also { server = it }
        if (srv == null) {
            loadingSessions = false
            error = resources.getString(R.string.car_no_server)
            return
        }
        scope.launch {
            loadingSessions = true
            try {
                val page = drive.sessions(srv)
                sessions = page.sessions
                projectDirectories = page.projectDirectories
                error = null
            } catch (failure: Exception) {
                fail(failure)
            } finally {
                loadingSessions = false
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

    fun newSession() {
        val srv = server ?: return
        val directory = selected?.directory
            ?: sessions.firstOrNull()?.directory
            ?: projectDirectories.firstOrNull()
        if (directory == null) {
            notice = resources.getString(R.string.car_new_session_no_folder)
            return
        }
        scope.launch {
            openingSession = true
            try {
                val created = drive.newSession(srv, directory)
                selected = created
                messages = emptyList()
                permission = null
                running = false
                filter = ""
                val page = drive.sessions(srv)
                sessions = page.sessions
                projectDirectories = page.projectDirectories
                notice = null
            } catch (failure: Exception) {
                notice = resources.getString(R.string.car_new_session_failed, failure.message)
            } finally {
                openingSession = false
            }
        }
    }

    fun open(session: DriveSession) {
        val srv = server ?: return
        scope.launch {
            openingSession = true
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
                openingSession = false
            }
        }
    }

    fun send(text: String) {
        val srv = server ?: return
        val current = selected ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val previous = draft
        draft = ""
        notice = resources.getString(R.string.car_sending)
        scope.launch {
            try {
                drive.send(srv, current.id, trimmed)
                notice = resources.getString(R.string.car_sent)
                running = true
                val detail = drive.sessionDetail(srv, current)
                messages = detail.messages
                permission = detail.permission
                running = detail.isActive
            } catch (failure: Exception) {
                draft = previous
                notice = resources.getString(R.string.car_send_failed, failure.message)
            }
        }
    }

    fun stop() {
        val srv = server ?: return
        val current = selected ?: return
        scope.launch {
            try {
                drive.stop(srv, current.id)
                notice = resources.getString(R.string.car_stopped)
                running = false
                refreshSession()
            } catch (failure: Exception) {
                notice = resources.getString(R.string.car_stop_failed, failure.message)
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
                notice = resources.getString(
                    if (reply == OpenCodePermissionReply.Reject) R.string.car_rejected else R.string.car_approved,
                )
                refreshSession()
            } catch (failure: Exception) {
                notice = resources.getString(R.string.car_answer_failed, failure.message)
            }
        }
    }

    fun speak() {
        // A car with no recognizer (or a broken one) falls back to the parked keyboard.
        if (!runCatching { voice.speak(::send) }.getOrDefault(false)) {
            manualParked = true
            wantsKeyboard = true
            notice = resources.getString(R.string.car_no_voice)
        }
    }

    LaunchedEffect(messages, isParked, isMuted, running) {
        val newest = messages.firstOrNull() ?: return@LaunchedEffect
        if (isParked || isMuted || running || newest.id == spokenID) return@LaunchedEffect
        spokenID = newest.id
        runCatching { speaker.speak(carPlainText(newest.text)) }
    }
    LaunchedEffect(isParked, isMuted) {
        if (isParked || isMuted) runCatching { speaker.stop() }
    }

    // While the car drives and the agent works, keep the open session fresh: the newest reply
    // is what gets read aloud, and the driver shouldn't have to tap Refresh. Bounded so a
    // stalled run can't poll forever.
    LaunchedEffect(selected?.id, running, isParked) {
        if (selected == null || !running || isParked) return@LaunchedEffect
        repeat(40) {
            delay(3_000)
            refreshSession()
            if (!running) return@LaunchedEffect
        }
    }

    // The car's restrictions, when this is an Automotive OS device; otherwise this stays Unknown
    // and the manual toggle is the only source.
    LaunchedEffect(carRestrictions) {
        if (!carRestrictions.isAvailable) return@LaunchedEffect
        while (true) {
            autoParked = when (carRestrictions.restriction()) {
                CarRestriction.Parked -> true
                CarRestriction.Driving -> false
                CarRestriction.Unknown -> null
            }
            delay(2_000)
        }
    }

    LaunchedEffect(Unit) {
        // The shared store fills its keys from disk after the first read, so on a cold
        // head unit a paired server can be missing for a moment: wait before saying so.
        var attempts = 0
        while (server == null && attempts < 40) {
            delay(250)
            server = AutoServers.saved()
            attempts++
        }
        connecting = false
        loadSessions()
    }

    // Pairing happens in the phone app ("then come back"), and a run can finish while the car
    // UI is behind another app: re-read the server and the open session on every return.
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumedOnce by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            if (!resumedOnce) {
                resumedOnce = true
                return@LifecycleEventObserver
            }
            server = server ?: AutoServers.saved()
            loadSessions()
            if (selected != null) refreshSession()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(isParked, wantsKeyboard) {
        if (isParked && wantsKeyboard) {
            delay(150)
            runCatching { keyboardFocus.requestFocus() }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(OpenCodeTheme.colors.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val scale = CarHomeLayout.scale(maxWidth.value, maxHeight.value)
        val twoPanes = CarHomeLayout.panes(maxWidth.value) == 2
        val input = CarHomeLayout.input(isParked, wantsKeyboard)
        var showRail by remember { mutableStateOf(false) }

        Row(Modifier.fillMaxSize()) {
            if (twoPanes) {
                SessionRail(
                    sessions = sessions,
                    selectedID = selected?.id,
                    loading = loadingSessions,
                    filter = filter,
                    onFilterChange = { filter = it },
                    canFilter = isParked,
                    serverName = server?.displayName,
                    onRefresh = ::loadSessions,
                    onNewSession = ::newSession,
                    onOpen = ::open,
                    isParked = isParked,
                    onParkedChange = {
                        manualParked = it
                        if (!it) wantsKeyboard = false
                    },
                    input = input,
                    onKeyboardToggle = { wantsKeyboard = !wantsKeyboard },
                    onRefreshSession = ::refreshSession,
                    hasSession = selected != null,
                    modifier = Modifier.width(CarHomeLayout.railWidthDp(scale).dp).fillMaxHeight(),
                )
                Box(Modifier.width(1.dp).fillMaxHeight().background(OpenCodeTheme.colors.border))
            }
            Chat(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                scale = scale,
                title = selected?.title ?: stringResource(R.string.car_app_name),
                subtitle = when {
                    selected != null && running -> stringResource(R.string.car_working)
                    selected != null -> stringResource(R.string.car_idle)
                    loadingSessions -> stringResource(R.string.car_loading_sessions)
                    server != null -> stringResource(R.string.car_server_pick, server!!.displayName)
                    else -> stringResource(R.string.car_no_server)
                },
                running = running,
                opening = openingSession,
                hasSession = selected != null,
                messages = messages,
                permission = permission,
                error = error,
                hasServer = server != null,
                connecting = connecting,
                notice = notice,
                isParked = isParked,
                isMuted = isMuted,
                onMuteToggle = { isMuted = !isMuted },
                input = input,
                draft = draft,
                focus = keyboardFocus,
                onDraftChange = { draft = it },
                onParkedChange = {
                    manualParked = it
                    if (!it) wantsKeyboard = false
                },
                onKeyboardToggle = { wantsKeyboard = !wantsKeyboard },
                onSpeak = ::speak,
                onSend = ::send,
                onStop = ::stop,
                onRefresh = ::refreshSession,
                onRetry = ::loadSessions,
                onApprove = { answer(OpenCodePermissionReply.Once) },
                onReject = { answer(OpenCodePermissionReply.Reject) },
                onShowSessions = if (twoPanes) null else ({ showRail = true }),
            )
        }

        if (!twoPanes && showRail) {
            SessionRail(
                sessions = sessions,
                selectedID = selected?.id,
                loading = loadingSessions,
                filter = filter,
                onFilterChange = { filter = it },
                canFilter = isParked,
                serverName = server?.displayName,
                onRefresh = ::loadSessions,
                onNewSession = ::newSession,
                onOpen = {
                    open(it)
                    showRail = false
                },
                onClose = { showRail = false },
                isParked = isParked,
                onParkedChange = {
                    manualParked = it
                    if (!it) wantsKeyboard = false
                },
                input = input,
                onKeyboardToggle = { wantsKeyboard = !wantsKeyboard },
                onRefreshSession = ::refreshSession,
                hasSession = selected != null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Speaks the agent's newest reply; the UI test supplies a fake. */
fun interface CarSpeaker {
    fun speak(text: String)
    fun stop() {}
}

@Composable
private fun rememberCarSpeaker(): CarSpeaker {
    val context = LocalContext.current
    var engine by remember { mutableStateOf<android.speech.tts.TextToSpeech?>(null) }
    DisposableEffect(context) {
        var created: android.speech.tts.TextToSpeech? = null
        created = android.speech.tts.TextToSpeech(context) { status ->
            if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                created?.language = java.util.Locale.getDefault()
            }
        }
        engine = created
        onDispose {
            created?.stop()
            created?.shutdown()
        }
    }
    return remember(engine) {
        object : CarSpeaker {
            override fun speak(text: String) {
                if (text.isBlank()) return
                engine?.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "car-reply")
            }

            override fun stop() {
                engine?.stop()
            }
        }
    }
}

@Composable
private fun rememberCarRestrictions(): CarRestrictions {
    val context = LocalContext.current
    val restrictions = remember(context) { CarRestrictions.from(context) }
    DisposableEffect(restrictions) {
        onDispose { restrictions.close() }
    }
    return restrictions
}

/** How the car UI starts voice input; the UI test supplies a fake. */
fun interface CarVoiceInput {
    /** Starts listening and delivers the spoken text, or returns false when there is no recognizer. */
    fun speak(onResult: (String) -> Unit): Boolean
}

@Composable
private fun rememberCarVoiceInput(): CarVoiceInput {
    val context = LocalContext.current
    val prompt = stringResource(R.string.car_talk_prompt)
    var pending by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = pending
        pending = null
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) callback?.invoke(spoken)
    }
    return remember(context, launcher, prompt) {
        CarVoiceInput { onResult ->
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            }
            if (intent.resolveActivity(context.packageManager) == null) {
                false
            } else {
                pending = onResult
                launcher.launch(intent)
                true
            }
        }
    }
}

@Composable
private fun SessionRail(
    sessions: List<DriveSession>,
    selectedID: String?,
    loading: Boolean,
    filter: String,
    onFilterChange: (String) -> Unit,
    canFilter: Boolean,
    serverName: String?,
    onRefresh: () -> Unit,
    onNewSession: () -> Unit,
    onOpen: (DriveSession) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    isParked: Boolean = true,
    onParkedChange: (Boolean) -> Unit = {},
    input: CarInput = CarInput.Voice,
    onKeyboardToggle: () -> Unit = {},
    onRefreshSession: () -> Unit = {},
    hasSession: Boolean = false,
) {
    val colors = OpenCodeTheme.colors
    val shown = if (filter.isBlank()) sessions else sessions.filter { it.title.contains(filter, ignoreCase = true) }
    Column(modifier.background(colors.groupedCanvas).padding(OpenCodeSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.car_sessions), style = OpenCodeTextStyles.title2, color = colors.text)
                if (serverName != null) {
                    Text(serverName, style = OpenCodeTextStyles.footnote, color = colors.secondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            RailIcon(
                SFSymbol.Plus,
                stringResource(R.string.car_new_session),
                onNewSession,
                Modifier.testTag("car-new-session"),
            )
            RailIcon(SFSymbol.ArrowClockwise, stringResource(R.string.car_refresh_sessions), onRefresh)
            if (onClose != null) RailIcon(SFSymbol.Xmark, stringResource(R.string.car_close_sessions), onClose)
        }
        Spacer(Modifier.height(OpenCodeSpacing.s8))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s6),
        ) {
            CarChip(
                selected = isParked,
                label = stringResource(if (isParked) R.string.car_parked else R.string.car_driving),
                onClick = { onParkedChange(!isParked) },
            )
            if (isParked) {
                CarChip(
                    selected = input == CarInput.Keyboard,
                    label = stringResource(if (input == CarInput.Keyboard) R.string.car_voice else R.string.car_keyboard),
                    onClick = onKeyboardToggle,
                )
            }
            CarChip(
                selected = false,
                label = stringResource(R.string.car_refresh),
                onClick = onRefreshSession,
                enabled = hasSession,
            )
        }
        if (canFilter) {
            Spacer(Modifier.height(OpenCodeSpacing.s8))
            OpenCodeTextField(
                value = filter,
                onValueChange = onFilterChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = stringResource(R.string.car_filter_sessions),
                singleLine = true,
            )
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = OpenCodeSpacing.s8))
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s6),
            contentPadding = PaddingValues(vertical = OpenCodeSpacing.s12),
        ) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        stringResource(if (sessions.isEmpty()) R.string.car_no_sessions else R.string.car_no_matches),
                        style = OpenCodeTextStyles.body,
                        color = colors.tertiaryText,
                        modifier = Modifier.fillMaxWidth().padding(OpenCodeSpacing.s16),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            items(shown, key = { it.id }) { session ->
                SessionRow(session, selected = session.id == selectedID, onClick = { onOpen(session) })
            }
        }
    }
}

@Composable
private fun CarChip(selected: Boolean, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val scheme = OpenCodeTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp),
        label = { Text(label, style = OpenCodeTextStyles.footnote) },
        shape = OpenCodeShape.capsule,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = scheme.onSurfaceVariant,
            selectedContainerColor = scheme.secondaryContainer,
            selectedLabelColor = scheme.onSecondaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = scheme.outlineVariant,
            selectedBorderColor = scheme.secondary,
        ),
    )
}

@Composable
private fun RailIcon(symbol: SFSymbol, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
        OpenCodeIcon(symbol, contentDescription = description, size = OpenCodeIconSize.medium)
    }
}

@Composable
private fun SessionRow(session: DriveSession, selected: Boolean, onClick: () -> Unit) {
    val colors = OpenCodeTheme.colors
    if (rememberAppSkin() == AppSkin.Material) {
        ListItem(
            headlineContent = { Text(session.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(session.subtitle(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (session.isActive) colors.signal else colors.tertiaryText),
                )
            },
            modifier = Modifier
                .clickable(onClick = onClick)
                .testTag("car-session-${session.id}"),
            colors = ListItemDefaults.colors(
                containerColor = if (selected) OpenCodeTheme.colorScheme.secondaryContainer else Color.Transparent,
            ),
        )
        return
    }
    val shape = OpenCodeShape.card
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.selection else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag("car-session-${session.id}")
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
    opening: Boolean,
    hasSession: Boolean,
    messages: List<DriveMessage>,
    permission: DrivePermission?,
    error: String?,
    hasServer: Boolean,
    connecting: Boolean,
    notice: String?,
    isParked: Boolean,
    isMuted: Boolean,
    onMuteToggle: () -> Unit,
    input: CarInput,
    draft: String,
    focus: FocusRequester,
    onDraftChange: (String) -> Unit,
    onParkedChange: (Boolean) -> Unit,
    onKeyboardToggle: () -> Unit,
    onSpeak: () -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onShowSessions: (() -> Unit)?,
) {
    val colors = OpenCodeTheme.colors
    var confirmStop by remember { mutableStateOf(false) }
    LaunchedEffect(confirmStop) {
        if (confirmStop) {
            delay(3_000)
            confirmStop = false
        }
    }
    Column(modifier.padding(horizontal = OpenCodeSpacing.s24, vertical = OpenCodeSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onShowSessions != null) {
                RailIcon(
                    SFSymbol.ChevronLeft,
                    stringResource(R.string.car_sessions),
                    onShowSessions,
                    Modifier.testTag("car-sessions"),
                )
            }
            OpenCodeMark(size = 28.dp, tint = colors.text)
            Spacer(Modifier.width(OpenCodeSpacing.s10))
            Column(Modifier.weight(1f)) {
                Text(title, style = OpenCodeTextStyles.title2, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s6),
                ) {
                    if (running) {
                        LoadingIndicator(
                            modifier = Modifier.size(12.dp).testTag("car-working-spinner"),
                            color = colors.secondaryText,
                        )
                    }
                    Text(subtitle, style = OpenCodeTextStyles.footnote, color = colors.secondaryText)
                }
            }
        }
        Spacer(Modifier.height(OpenCodeSpacing.s8))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isParked) {
                OpenCodeSecondaryButton(
                    text = stringResource(if (isMuted) R.string.car_unmute else R.string.car_mute),
                    onClick = onMuteToggle,
                )
            }
            if (running) {
                OpenCodeSecondaryButton(
                    text = stringResource(if (confirmStop) R.string.car_stop_confirm else R.string.car_stop),
                    onClick = {
                        if (confirmStop) {
                            confirmStop = false
                            onStop()
                        } else {
                            confirmStop = true
                        }
                    },
                    role = ai.opencode.core.ui.OpenCodeButtonRole.Destructive,
                )
            }
        }
        Spacer(Modifier.height(OpenCodeSpacing.s12))

        if (!hasSession) {
            EmptyChat(Modifier.weight(1f), connected = hasServer, connecting = connecting, onRetry = onRetry)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s10),
                contentPadding = PaddingValues(vertical = OpenCodeSpacing.s8),
            ) {
                if (opening) {
                    item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                }
                if (messages.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.car_no_recent_replies),
                            style = OpenCodeTextStyles.body,
                            color = colors.tertiaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = OpenCodeSpacing.s24),
                        )
                    }
                }
                itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                    MessageCard(message, isNewest = index == 0)
                }
            }
        }

        permission?.let { pending ->
            Spacer(Modifier.height(OpenCodeSpacing.s8))
            PermissionCard(pending, onApprove, onReject)
        }
        if (error != null && hasSession) {
            Spacer(Modifier.height(OpenCodeSpacing.s8))
            OpenCodeNotice(
                title = stringResource(R.string.car_error_generic),
                detail = error,
                tone = OpenCodeNoticeTone.failure,
                action = stringResource(R.string.car_retry),
                onClick = onRetry,
            )
        }
        if (notice != null) {
            Spacer(Modifier.height(OpenCodeSpacing.s8))
            Text(notice, style = OpenCodeTextStyles.footnote, color = colors.secondaryText)
        }
        if (hasSession) {
            Spacer(Modifier.height(OpenCodeSpacing.s12))
            Composer(
                scale = scale,
                input = input,
                draft = draft,
                focus = focus,
                onDraftChange = onDraftChange,
                onSpeak = onSpeak,
                onSend = onSend,
            )
        }
    }
}

/** The OpenCode mark, from the app's own brand asset. */
@Composable
private fun OpenCodeMark(size: Dp, tint: Color) {
    Icon(
        painter = painterResource(R.drawable.opencode_mark),
        contentDescription = null,
        modifier = Modifier.size(size),
        tint = tint,
    )
}

@Composable
private fun EmptyChat(modifier: Modifier, connected: Boolean, connecting: Boolean, onRetry: () -> Unit) {
    val colors = OpenCodeTheme.colors
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        OpenCodeMark(size = OpenCodeIconSize.hero, tint = colors.tertiaryText)
        Spacer(Modifier.height(OpenCodeSpacing.s12))
        Text(
            stringResource(
                when {
                    connected -> R.string.car_pick_session
                    connecting -> R.string.car_connecting_title
                    else -> R.string.car_no_server_title
                },
            ),
            style = OpenCodeTextStyles.title3,
            color = colors.text,
        )
        Spacer(Modifier.height(OpenCodeSpacing.s4))
        Text(
            stringResource(
                when {
                    connected -> R.string.car_pick_from_list
                    connecting -> R.string.car_connecting_detail
                    else -> R.string.car_no_server_detail
                },
            ),
            style = OpenCodeTextStyles.body,
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        if (!connected && !connecting) {
            Spacer(Modifier.height(OpenCodeSpacing.s12))
            OpenCodeSecondaryButton(text = stringResource(R.string.car_retry), onClick = onRetry)
        }
    }
}

@Composable
private fun MessageCard(message: DriveMessage, isNewest: Boolean) {
    val colors = OpenCodeTheme.colors
    val shape = OpenCodeShape.card
    // The mobile app's own Markdown renderer, not a car-only copy of it.
    val blocks = rememberMarkdownBlocks(message.id, message.text, isStreaming = false)
    // A renderer that yields nothing must not hide the reply: show its text.
    val fallsBackToText = blocks.isEmpty() && message.text.isNotBlank()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.groupedCard)
            .border(1.dp, colors.border, shape)
            .padding(OpenCodeSpacing.s16)
            .testTag("car-message-${message.id}")
            // The newest reply announces itself to TalkBack as it arrives.
            .semantics(mergeDescendants = true) {
                if (isNewest) liveRegion = LiveRegionMode.Polite
            },
    ) {
        Text(stringResource(R.string.car_assistant), style = OpenCodeTextStyles.caption1, color = colors.tertiaryText)
        Spacer(Modifier.height(OpenCodeSpacing.s4))
        if (fallsBackToText) {
            Text(carPlainText(message.text), style = OpenCodeTextStyles.body, color = colors.text)
        } else {
            MarkdownBlocksView(
                blocks,
                Modifier.fillMaxWidth(),
                rowID = message.id,
                isGrowing = false,
                selectionItemID = message.id,
            )
        }
    }
}

@Composable
private fun PermissionCard(pending: DrivePermission, onApprove: () -> Unit, onReject: () -> Unit) {
    val colors = OpenCodeTheme.colors
    if (rememberAppSkin() == AppSkin.Material) {
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(OpenCodeSpacing.s16)) {
                Text(stringResource(R.string.car_approval_needed), style = OpenCodeTextStyles.headline, color = colors.warning)
                Text(pending.title, style = OpenCodeTextStyles.body, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(OpenCodeSpacing.s12))
                Row(horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8)) {
                    OpenCodePrimaryButton(text = stringResource(R.string.car_approve), onClick = onApprove)
                    OpenCodeSecondaryButton(
                        text = stringResource(R.string.car_reject),
                        onClick = onReject,
                        role = ai.opencode.core.ui.OpenCodeButtonRole.Destructive,
                    )
                }
            }
        }
        return
    }
    val shape = OpenCodeShape.card
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.groupedCard)
            .border(1.dp, colors.warning, shape)
            .padding(OpenCodeSpacing.s16),
    ) {
        Text(stringResource(R.string.car_approval_needed), style = OpenCodeTextStyles.headline, color = colors.warning)
        Text(pending.title, style = OpenCodeTextStyles.body, color = colors.text)
        Spacer(Modifier.height(OpenCodeSpacing.s12))
        Row(horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8)) {
            OpenCodePrimaryButton(text = stringResource(R.string.car_approve), onClick = onApprove)
            OpenCodeSecondaryButton(
                text = stringResource(R.string.car_reject),
                onClick = onReject,
                role = ai.opencode.core.ui.OpenCodeButtonRole.Destructive,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Composer(
    scale: Float,
    input: CarInput,
    draft: String,
    focus: FocusRequester,
    onDraftChange: (String) -> Unit,
    onSpeak: () -> Unit,
    onSend: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (input == CarInput.Keyboard) {
            OpenCodeTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("car-composer"),
                placeholder = stringResource(R.string.car_message_hint),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (draft.isNotBlank()) onSend(draft) }),
            )
            Spacer(Modifier.height(OpenCodeSpacing.s8))
        }
        val promptContinue = stringResource(R.string.car_prompt_continue)
        val promptStatus = stringResource(R.string.car_prompt_status)
        val promptFix = stringResource(R.string.car_prompt_fix)
        if (input == CarInput.Voice) {
            // The prompts wrap on a narrow window; the mic keeps its own row.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
                verticalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
            ) {
                QuickAction(stringResource(R.string.car_quick_continue)) { onSend(promptContinue) }
                QuickAction(stringResource(R.string.car_quick_status)) { onSend(promptStatus) }
                QuickAction(stringResource(R.string.car_quick_fix)) { onSend(promptFix) }
            }
            Spacer(Modifier.height(OpenCodeSpacing.s8))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (input == CarInput.Keyboard) {
                OpenCodePrimaryButton(
                    text = stringResource(R.string.car_send),
                    onClick = { onSend(draft) },
                    enabled = draft.isNotBlank(),
                )
            }
            Spacer(Modifier.weight(1f))
            SpeakButton(size = (72f * scale).dp, onClick = onSpeak)
        }
    }
}

@Composable
private fun QuickAction(text: String, onClick: () -> Unit) {
    OpenCodeSecondaryButton(text = text, onClick = onClick)
}

@Composable
private fun SpeakButton(size: Dp, onClick: () -> Unit) {
    val colors = OpenCodeTheme.colors
    Row(
        Modifier
            .height(size)
            .clip(CircleShape)
            .background(colors.sendButtonBackground)
            .clickable(onClick = onClick)
            .testTag("car-speak")
            .padding(horizontal = size * 0.32f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OpenCodeSpacing.s8),
    ) {
        OpenCodeIcon(SFSymbol.MicFill, contentDescription = null, size = size * 0.36f, tint = colors.sendButtonForeground)
        Text(stringResource(R.string.car_speak), style = OpenCodeTextStyles.headline, color = colors.sendButtonForeground)
    }
}
