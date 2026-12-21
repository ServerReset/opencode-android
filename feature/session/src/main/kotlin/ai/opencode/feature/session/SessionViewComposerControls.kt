package ai.opencode.feature.session

import ai.opencode.core.ui.accessibilityFocusTarget
import ai.opencode.core.R as CoreR
import ai.opencode.core.dependencies.dependency
import ai.opencode.feature.voice.FloatingCallCenter
import ai.opencode.feature.voice.floatingCallButton
import ai.opencode.feature.composer.ComposerKeyboardReveal
import ai.opencode.feature.composer.LocalComposerKeyboardMorph
import ai.opencode.feature.composer.MicPressCallbacks
import ai.opencode.feature.composer.RequestBar
import ai.opencode.core.motion.Motion
import ai.opencode.core.motion.MotionPhase
import ai.opencode.core.motion.MotionSpring
import ai.opencode.core.motion.MotionSwap
import ai.opencode.core.motion.motionPress
import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeShape
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.accessibilityFocusRequest
import ai.opencode.core.ui.excludedFromDrawerPan
import ai.opencode.core.ui.openCodeTapTarget
import ai.opencode.core.ui.rememberAccessibilityFocusRequest
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.composer.AttachmentPickerButton
import ai.opencode.feature.composer.ComposerAgentChip
import ai.opencode.core.store.observe
import ai.opencode.feature.composer.RequestDockMetrics
import ai.opencode.feature.composer.SelectionMark
import ai.opencode.feature.composer.SelectionMarkWidth
import ai.opencode.feature.composer.micPressGesture
import ai.opencode.feature.composer.modelpicker.OnePickerChip
import ai.opencode.feature.composer.modelpicker.OnePickerController
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlinx.coroutines.delay

// Port of iOS `Session/SessionView+ComposerControls.swift`: the composer's leading and trailing
// controls, the request bar's controls, the mic's hold-to-dictate wiring and the dictation row.

/** iOS's 44 pt control slot; Android's targets are 48 dp. */
private const val SLOT = 48f

/**
 * The chat box's leading slot: empty. The chat box is only the text entry and Send;
 * attach and dictation live in the bottom segment ([ComposerFabBar]).
 */
@Composable
internal fun SessionComposerEnv.ComposerLeadingControls(expanded: Boolean, recording: Boolean) {
}

/** A small tonal FAB: the FAB bar's secondary buttons, and the session menu's face. */
@Composable
internal fun TonalFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    content: @Composable () -> Unit,
) {
    SmallFloatingActionButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.size(40.dp),
    ) { content() }
}

/**
 * The bottom segment under the floating chat box: a controls row (attach, mic, the
 * agent icon, Catch Up, the session menu, the new-session FAB) over a second line
 * with the thread's short name and the model chip. It folds away as a Catch Up card
 * or while answering a request; dictation holds the mic here, so it stays mounted
 * while a hold is down.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SessionComposerEnv.ComposerFabBar() {
    val shown = !host.isCatchUpCard && !s.isAnsweringRequest
    val headerModel by store.observe(SessionHeaderModel::from)
    AnimatedVisibility(
        visible = shown,
        enter = expandVertically(
            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntSize>(),
            expandFrom = Alignment.Top,
        ) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec<Float>()),
        exit = shrinkVertically(
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>(),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec<Float>()),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    host.onPushedBack?.let { back ->
                        TonalFab(onClick = back) {
                            OpenCodeIcon(
                                SFSymbol.ChevronBackward,
                                contentDescription = stringResource(CoreR.string.common_back),
                                size = 22.dp,
                                tint = LocalContentColor.current,
                            )
                        }
                    }
                    AttachmentButton()
                    val controls = composerPresentation.controls
                    if (controls.trailing == ComposerTrailingControl.Mic) {
                        TrailingButton(controls.trailing)
                    } else if (controls.secondaryMic != ComposerControls.MicPlacement.none) {
                        SecondaryMicButton()
                    }
                    // The composer survives a server switch; the new detail needs its own chip mount to request agents.
                    if (agentSelection) key(s.taskIdentity) { AgentButton() }
                    TonalFab(onClick = { host.onCatchUpOpen?.invoke() }) {
                        OpenCodeIcon(
                            SFSymbol.ArrowClockwise,
                            contentDescription = stringResource(R.string.session_catch_up_title),
                            size = 22.dp,
                            tint = LocalContentColor.current,
                        )
                    }
                    SessionToolbarActions(store, listContext)
                    Spacer(Modifier.weight(1f))
                    FloatingActionButton(
                        onClick = { host.onNewSessionTapped?.invoke() },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(40.dp),
                    ) {
                        OpenCodeIcon(
                            SFSymbol.Plus,
                            contentDescription = stringResource(R.string.session_new_session_title),
                            size = 22.dp,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val title = headerModel.titleText
                    if (!title.isNullOrBlank()) {
                        Text(
                            title,
                            style = OpenCodeTextStyles.subheadline.copy(fontWeight = FontWeight.SemiBold),
                            color = OpenCodeTheme.colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    ModelButton(enabled = true, modifier = Modifier.widthIn(min = 72.dp, max = 220.dp))
                }
            }
        }
    }
}

/**
 * iOS `ComposerAgentChip` (Agent Selection): the current agent's name, opening a
 * menu of the server's primary agents; mounted as the composer expands, which refreshes the list.
 */
@Composable
private fun SessionComposerEnv.AgentButton(modifier: Modifier = Modifier) {
    // A pick in a session changes only the shared `sessionAgents`, which the store's states don't follow.
    val picks by remember(store) { store.state.agentSelection.sessionAgents.flow }.collectAsState(store.state.sessionAgents)
    val name by key(picks) { store.observe { it.currentAgentName } }
    val currentID by key(picks) { store.observe { it.currentAgentID } }
    val agents by store.observe { it.primaryAgents }
    ComposerHidden(foldsComposerControls, modifier = modifier) {
        ComposerAgentChip(
            isEnabled = true,
            name = name,
            currentID = currentID,
            agents = agents,
            onOpen = { store.send(Action.AgentsRequested) },
            onPick = { store.send(Action.AgentPicked(it)) },
            targetDrop = ComposerLayoutMetrics.pickerTargetDrop.dp,
            iconOnly = true,
        )
    }
}

/**
 * The model control (iOS `modelButton`): One Picker's [OnePickerChip]; a tap grows One Picker
 * out of the composer, or opens it in a sheet when the morph can't present.
 */
@Composable
private fun SessionComposerEnv.ModelButton(enabled: Boolean, modifier: Modifier = Modifier) {
    val picker = rememberModelPickerState(store)
    ComposerHidden(
        foldsComposerControls,
        modifier = modifier.onGloballyPositioned { host.modelChipInRoot = it.boundsInRoot() },
    ) {
        val panels = host.modelPanels
        val unmounted = remember { OnePickerController() }
        OnePickerChip(
            state = picker,
            controller = panels?.onePicker ?: unmounted,
            onEvent = { event -> modelPickerAction(event)?.let(store::send) },
            // iOS `openOnePicker()`: the picker grows out of the composer in the keyboard's place.
            onOpen = {
                if (composerTextTakesDoubleTap()) return@OnePickerChip
                if (panels != null && panels.canPresentOnePickerMorph) {
                    panels.openOnePicker()
                } else {
                    dismissKeyboard()
                    store.send(Action.ModelButtonTapped)
                }
            },
            isEnabled = enabled && panels?.onePicker?.isOpen != true,
            targetDrop = ComposerLayoutMetrics.pickerTargetDrop.dp,
            besideAgent = agentSelection,
        )
    }
}

/**
 * iOS `composerTextTakesDoubleTap`: a chip's or the composer's own tap that's really a double
 * tap's second half on the text ([ai.opencode.feature.composer.ComposerSwipeInput.takesDoubleTap]).
 */
internal fun SessionComposerEnv.composerTextTakesDoubleTap(): Boolean = host.fieldLink.input?.takesDoubleTap() == true

/**
 * iOS `attachmentButton`: :feature:composer's [AttachmentPickerButton]. + opens the attachment
 * menu, which hangs from it; turned 45° it's the menu's close and, on its tinted circle, the
 * recording's × (red while sliding has armed cancel).
 */
@Composable
private fun SessionComposerEnv.AttachmentButton() {
    val hold = s.dictationHold
    val pose = hold?.let { dictationPose(it) }
    val menu = LocalSessionAttachmentMenu.current
    AttachmentPickerButton(
        isLoading = host.isImportingAttachments,
        isOpen = host.isAttachmentMenuOpen,
        onToggle = { host.onPlusTapped?.invoke() },
        dictation = pose?.let { AttachmentPickerButton.Dictation(isCancelArmed = it.cancelArmed, isEnabled = !it.isFinishing) },
        onCancelDictation = { store.send(Action.micPressCancelled) },
        modifier = if (menu != null) Modifier.accessibilityFocusTarget(menu.plusButton) else Modifier,
        menu = host.attachmentDropdown,
    )
}

/**
 * iOS `answerLeadingControls(_:recording:fading:)`: answering a request, your own answer's mark
 * takes +'s place. While dictating, + comes back as the recording's ×.
 */
@Composable
internal fun SessionComposerEnv.AnswerLeadingControls(bar: RequestBar, recording: Boolean, rowAlpha: Float) {
    val xAlpha by animateFloatAsState(
        if (recording) 1f else 0f,
        if (recording) Motion.easeOut(Motion.fadeStandard, if (reducedMotion) 0.0 else Motion.contentDelay, reducedMotion)
        else Motion.easeOut(Motion.fadeFast, reduceMotion = reducedMotion),
        label = "answerX",
    )
    val ownAnswerDescription = stringResource(R.string.session_answer_own_description)
    Box(Modifier.size(SLOT.dp), contentAlignment = Alignment.Center) {
        // Hidden until a recording starts: then it fades in as the ×.
        ComposerHidden(!recording && settledRecording == false, fadesOnReveal = false, modifier = Modifier.alpha(xAlpha)) {
            Box(if (recording) Modifier else Modifier.blockTouches()) { AttachmentButton() }
        }
        if (bar is RequestBar.Answer) {
            val draftEmpty = !s.draftShape.hasText
            ComposerHidden(foldsComposerControls) {
                Box(
                    Modifier
                        .size(SLOT.dp)
                        .alpha(rowAlpha)
                        .then(
                            if (recording) {
                                Modifier.clearAndSetSemantics { }.blockTouches()
                            } else {
                                Modifier
                                    .clickable(
                                        role = Role.Button,
                                        // iOS `accessibilityHint`: TalkBack's click label.
                                        onClickLabel = when {
                                            draftEmpty -> stringResource(R.string.session_answer_own_type_label)
                                            bar.isCustom -> stringResource(R.string.session_answer_own_clear_label)
                                            else -> stringResource(R.string.session_answer_own_choose_label)
                                        },
                                    ) {
                                        if (!s.draftShape.hasText) focus() else store.send(Action.requestCustomMarkTapped)
                                    }
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = ownAnswerDescription
                                        selected = bar.isCustom
                                        testTag = "request-custom"
                                    }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // On the choices' marks, 20 dp in from the surface.
                    Box(Modifier.offset(x = RequestDockMetrics.edge - 6.dp - (SLOT.dp - SelectionMarkWidth) / 2)) {
                        SelectionMark(selected = bar.isCustom, multiple = bar.multiple)
                    }
                }
            }
        }
    }
}

/**
 * iOS `answerTrailingControls(_:)`: answering a request, the composer's mic, then Send (quiet until
 * the page has an answer), Next on an earlier page, or Deny/Dismiss.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SessionComposerEnv.AnswerTrailingControls(bar: RequestBar) {
    val responding = s.dockResponding
    val retryLabel = stringResource(CoreR.string.common_retry)
    val sendLabel = stringResource(CoreR.string.common_send)
    val nextLabel = stringResource(CoreR.string.common_next)
    val answerRequiredState = stringResource(R.string.session_answer_required_description)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showsMic) SecondaryMicButton()
        when (bar) {
            is RequestBar.Decline -> ComposerHidden(foldsComposerControls) {
                val interactions = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .padding(end = 5.dp)
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = interactions,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClickLabel = if (!s.draftShape.isEmpty) stringResource(R.string.session_answer_decline_with_words_label) else null,
                        ) {
                            dismissKeyboard()
                            store.send(Action.SendTapped)
                        }
                        .clearAndSetSemantics {
                            contentDescription = bar.verb.title
                            testTag = if (bar.verb == RequestBar.Verb.Deny) "request-deny" else "request-decline"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .motionPress(interactions)
                            .widthIn(min = 64.dp)
                            .heightIn(min = 40.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MotionSwap(responding) { shown ->
                            if (shown) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(bar.verb.title, style = OpenCodeTextStyles.subheadline.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                }
            }
            is RequestBar.Answer, is RequestBar.Choose -> {
                val ready = bar.isReady
                val control = ComposerTrailingControl.Send(enabled = ready)
                // The last send didn't reach the server: Send becomes Retry.
                val retries = bar.isLast && s.requestRetries
                // Settled on the server already: nothing more can send (× clears it).
                val settled = s.requestSettled
                val enabled = ready && !responding && !settled
                val blend = Motion.swap.animation<Color>(MotionPhase.Enter, rememberReduceMotion())
                val foreground by animateColorAsState(control.foreground(), blend, label = "answerForeground")
                val background by animateColorAsState(
                    if (ready) control.background() else OpenCodeTheme.colors.variant.surfaceStrong.color,
                    blend,
                    label = "answerBackground",
                )
                val interactions = remember { MutableInteractionSource() }
                ComposerHidden(foldsComposerControls) {
                    Box(
                        Modifier
                            .clickable(
                                enabled = enabled,
                                interactionSource = interactions,
                                indication = ripple(bounded = false, radius = 22.dp),
                                role = Role.Button,
                            ) {
                                if (bar.isLast) dismissKeyboard()
                                store.send(Action.SendTapped)
                            }
                            .openCodeTapTarget(accessibility = false)
                            .semantics(mergeDescendants = true) {
                                contentDescription = if (retries) retryLabel else if (bar.isLast) sendLabel else nextLabel
                                // iOS `accessibilityHint` on a disabled control: TalkBack reads no click
                                // label there, so the reason is its state.
                                if (!ready) stateDescription = answerRequiredState
                                testTag = if (bar.isLast) "request-send" else "request-next"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposerControlLabel(
                            systemImage = if (retries) "arrow.clockwise" else if (bar.isLast) "arrow.up" else "chevron.right",
                            showsProgress = responding,
                            foreground = foreground,
                            background = background,
                            glyphSize = 20.dp,
                            modifier = Modifier.motionPress(interactions),
                            shape = MaterialShapes.Cookie9Sided.toShape(),
                        )
                    }
                }
            }
        }
    }
}

/** iOS `secondaryMicButton`: dictation beside the call or Stop. */
@Composable
internal fun SessionComposerEnv.SecondaryMicButton() {
    ComposerHidden(foldsHeldMic) {
        HoldToDictate(label = stringResource(R.string.session_dictate_message_description)) {
            ComposerControlLabel(
                systemImage = ComposerTunables.micSymbol,
                showsProgress = false,
                foreground = MaterialTheme.colorScheme.onSecondaryContainer,
                background = MaterialTheme.colorScheme.secondaryContainer,
                glyphSize = 22.dp,
                glyphRise = ComposerTunables.micInkRise,
                shadowElevation = 4.dp,
            )
        }
    }
}

/**
 * iOS `holdToDictateButton(label:)`: the mic's touch handling. While recording, the composer row is
 * hidden under [DictationScopeBar], but this stays mounted beneath because it owns the finger until
 * it lifts. TalkBack's activation locks a recording (or, dictating, puts the words in).
 */
@Composable
private fun SessionComposerEnv.HoldToDictate(label: String, content: @Composable () -> Unit) {
    val callbacks = MicPressCallbacks(
        onBegan = { beginDictationHold() },
        onDrag = { view.dictationDrag = it },
        onArmed = { store.send(Action.micPressArmed(it)) },
        onReleased = { store.send(Action.micPressReleased) },
        onLocked = { store.send(Action.micPressLocked) },
        onInterrupted = { store.send(Action.micPressInterrupted) },
    )
    val dictateHint = stringResource(R.string.session_dictate_message_hint)
    Box(
        Modifier
            // :feature:composer's press: recording starts at the first touch; tap vs hold is decided at the lift.
            .micPressGesture(isEnabled = s.dictationHold?.isLocked != true, callbacks = callbacks)
            // Sliding left to cancel must not open the drawer. Once a recording is locked hands-free
            // the mic's place is free for swipes again.
            .excludedFromDrawerPan(s.dictationHold?.isLocked != true)
            .onGloballyPositioned { view.dictationMicFrame = it.boundsInRoot() }
            .openCodeTapTarget(accessibility = false)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                // iOS `accessibilityHint` “Tap to dictate into your message, or touch and hold to
                // record and send”: TalkBack voices its own gesture before the click label.
                onClick(label = dictateHint) {
                    if (store.state.isDictating) {
                        store.send(Action.dictationInsertTapped)
                    } else {
                        beginDictationHold()
                        store.send(Action.micPressLocked)
                    }
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * iOS `trailingButton(_:)`: Send (or, mid-run, Steer with a hold for Queue), Stop (held: a call),
 * the mic, or Call. Each control is its own composable, so a press can't change meaning when a
 * run starts or ends under the finger.
 */
@Composable
internal fun SessionComposerEnv.TrailingButton(control: ComposerTrailingControl) {
    // Every enabled Send long-presses into the Steer/Queue choice (DeliveryMenu):
    // a tap sends now, a hold queues behind the current run.
    val steers = control == ComposerTrailingControl.Send(enabled = true)
    val visualOffset = (ComposerTunables.innerHorizontal + (44 - ComposerTunables.buttonDiameter) / 2) - ComposerTunables.trailingGap
    val disabled = (host.isImportingImages && control == ComposerTrailingControl.Send(enabled = true)) ||
        (control is ComposerTrailingControl.Send && !control.enabled)
    val accessibilityLabel = when {
        s.isWaitingForUploads -> stringResource(R.string.session_send_waiting_for_uploads_description)
        steers && s.isRunning -> stringResource(R.string.session_steer_message_description)
        else -> control.accessibilityLabel
    }
    // VoiceOver stays in the trailing slot when the Send just pressed turns into Stop, or
    // the Stop into Send: iOS swaps the control inside one slot whose accessibility element keeps
    // its frame (SessionView+ComposerControls.swift:400-447). Here each control is its own node,
    // so TalkBack lost its focus with the pressed one and fell back to the screen's first element
    // ("Open sessions"); the control that replaces it within a few seconds takes it instead.
    val kind = when (control) {
        ComposerTrailingControl.Stop -> true
        is ComposerTrailingControl.Send -> false
        else -> null
    }
    var follows by remember { mutableIntStateOf(0) }
    var following by remember { mutableStateOf(false) }
    LaunchedEffect(kind) {
        val press = host.trailingPress ?: return@LaunchedEffect
        if (kind == null || press.first == kind) return@LaunchedEffect
        host.trailingPress = null
        if (System.nanoTime() - press.second > TRAILING_FOCUS_FOLLOW_NANOS) return@LaunchedEffect
        follows += 1
        following = true
        delay(1_000)
        following = false
    }
    val followFocus = rememberAccessibilityFocusRequest(follows.takeIf { following })
    val stoppingState = stringResource(R.string.session_stopping_description)
    val startVoiceCallLabel = stringResource(R.string.session_start_voice_call)
    val showsProgress = s.isWaitingForUploads || (control == ComposerTrailingControl.Stop && s.isInterrupting)
    // One face for the slot: it moves with whichever control owns the touch, so its motion carries across.
    val face = remember {
        movableContentOf<ComposerTrailingControl, Boolean, Float> { shown, progress, offset ->
            ComposerTrailingLabel(control = shown, showsProgress = progress, visualOffsetX = offset)
        }
    }
    val label: @Composable () -> Unit = { face(control, showsProgress, visualOffset) }
    val semantics = Modifier.accessibilityFocusRequest(followFocus).semantics(mergeDescendants = true) {
        contentDescription = accessibilityLabel
        testTag = control.accessibilityLabel
        if (control == ComposerTrailingControl.Stop && s.isInterrupting) stateDescription = stoppingState
        if (disabled) disabled()
        if (control == ComposerTrailingControl.Stop && holdingStopStartsCall) {
            customActions = listOf(CustomAccessibilityAction(startVoiceCallLabel) { store.send(Action.StopLongPressed); true })
        }
    }
    val hidden = if (control == ComposerTrailingControl.Mic) foldsHeldMic else foldsComposerControls
    ComposerHidden(hidden) {
        when {
            steers -> DeliveryMenu(
                onSend = { sendMessage(if (it == ai.opencode.server.model.OpenCodeDelivery.Queue) Action.QueueTapped else Action.SendTapped) },
                enabled = !disabled,
                // iOS `accessibilityHint` “Steers at the next step. Touch and hold to queue after this response.”
                clickLabel = stringResource(R.string.session_delivery_steer_label),
                longClickLabel = stringResource(R.string.session_delivery_queue_label),
            ) { menuModifier ->
                Box(menuModifier.openCodeTapTarget(accessibility = false).then(semantics), contentAlignment = Alignment.Center) { label() }
            }
            control == ComposerTrailingControl.Mic -> HoldToDictate(label = stringResource(R.string.session_dictate_message_description)) { label() }
            control == ComposerTrailingControl.Stop -> ComposerStopButton(
                holdStartsCall = holdingStopStartsCall,
                onStop = {
                    host.trailingPress = true to System.nanoTime()
                    store.send(Action.InterruptTapped)
                },
                onHold = { store.send(Action.StopLongPressed) },
                modifier = semantics,
            ) { label() }
            control == ComposerTrailingControl.Call -> ComposerCallButton(
                onCall = {
                    // Only ever starts a call; End is the floating call's.
                    val center = dependency(FloatingCallCenter)
                    center.breakoutFrom = center.callButton
                    if (!hasCall) store.send(Action.CallButtonTapped)
                },
                // Where a floating call breaks out of: the circle, in window space.
                modifier = Modifier.floatingCallButton().then(semantics),
            ) { label() }
            else -> IconButton(
                onClick = {
                    host.trailingPress = false to System.nanoTime()
                    sendMessage()
                },
                enabled = !disabled,
                modifier = semantics,
            ) { label() }
        }
    }
}

/** iOS `dictationTrailingControls(_:)`: dictating into the draft (not held): Stop and Send. */
@Composable
internal fun SessionComposerEnv.DictationTrailingControls(controls: ComposerControls.DictationControls) {
    val finishingDescription = stringResource(R.string.session_dictation_finishing_description)
    val stopDictationDescription = stringResource(R.string.session_dictation_stop_description)
    val sendLabel = stringResource(CoreR.string.common_send)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .clickable(enabled = !controls.isFinishing, role = Role.Button) {
                    focus()
                    store.send(Action.micTapped)
                }
                .openCodeTapTarget(accessibility = false)
                .semantics(mergeDescendants = true) {
                    contentDescription = if (controls.isFinishing) finishingDescription else stopDictationDescription
                },
            contentAlignment = Alignment.Center,
        ) {
            ComposerControlLabel(
                systemImage = "stop.fill",
                showsProgress = controls.isFinishing,
                foreground = OpenCodeTheme.colors.text,
                background = OpenCodeTheme.colors.variant.surfaceStrong.color,
                glyphSize = 24.dp,
            )
        }
        val sendEnabled = !controls.isFinishing && canSend && !host.isImportingImages
        Box(
            Modifier
                .clickable(enabled = sendEnabled, role = Role.Button) {
                    focus()
                    store.send(Action.dictationSendTapped)
                }
                .openCodeTapTarget(accessibility = false)
                .semantics(mergeDescendants = true) { contentDescription = sendLabel },
            contentAlignment = Alignment.Center,
        ) {
            ComposerControlLabel(
                systemImage = "arrow.up",
                showsProgress = false,
                foreground = OpenCodeTheme.colors.sendButtonForeground,
                background = OpenCodeTheme.colors.sendButtonBackground,
                glyphSize = 20.dp,
            )
        }
    }
}

/** How long a pressed Send or Stop waits for the control that replaces it to take TalkBack's focus. */
private const val TRAILING_FOCUS_FOLLOW_NANOS = 10_000_000_000L
