@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ai.opencode.feature.drawer.container

import ai.opencode.core.motion.rememberFrameDurationSeconds
import ai.opencode.core.ui.LocalDrawerKeyboardSignals
import ai.opencode.core.ui.LocalDrawerPanExclusion
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.feature.drawer.R
import ai.opencode.feature.drawer.catchup.CatchUpMetrics
import ai.opencode.feature.drawer.catchup.CatchUpStack
import ai.opencode.feature.drawer.catchup.CatchUpStage
import ai.opencode.feature.drawer.catchup.CatchUpStageProxy
import ai.opencode.feature.drawer.catchup.rememberCatchUpStackController
import ai.opencode.feature.drawer.list.LocalDrawerHidden
import ai.opencode.feature.drawer.motion.DrawerCorner
import ai.opencode.feature.drawer.motion.DrawerDepth
import ai.opencode.feature.drawer.motion.DrawerKeyboardHold
import ai.opencode.feature.drawer.motion.DrawerMotionTunables
import ai.opencode.feature.drawer.motion.DrawerPanRegions
import ai.opencode.feature.drawer.motion.rememberDisplayCornerRadius
import ai.opencode.feature.drawer.motion.rememberDrawerMotionState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.delay

/**
 * The frame-locked drawer and Catch Up container. The session card recedes over the drawer under
 * the finger and settles on the anchored drag's expressive spring when released
 * ([SessionDrawerController.motion]); every
 * per-frame value is snapshot state read in layout/draw blocks, so dragging never recomposes
 * [content] (the session and its pushed subagents) or [drawer]. Home hears only [onArrived] and the
 * commit haptic.
 *
 * During Catch Up the same card, with the same composed session ([content] is movable content),
 * insets into [CatchUpStack] above [chrome], and morphs back out onto the session or the open
 * drawer (`SessionDrawerController.updateCatchUp`). A window large enough for [SidebarMetrics]
 * shows [drawer] as a sidebar beside the card instead ([sidebarShown] non-null), and only Catch Up's card swipes remain.
 *
 * @param isPresented whether the phone's drawer is open (Home's `isSessionDrawerPresented`);
 *   [onPresentationChanged] writes a drag's or tap's decision back.
 * @param width the drawer's (or sidebar's) width.
 * @param sidebarShown beside a sidebar, whether it shows; `null` slides the phone's drawer.
 * @param catchUp the Catch Up stage, or `null` outside Catch Up.
 * @param onArrived the drawer visually arrived open (`true`) or shut, away from where it last rested.
 * @param onCommitted a release or tap commits to the other side: play `Haptic.snap` now.
 * @param onTouchDown a touch that may move the drawer began: prepare its haptic.
 * @param contentSessionID the session the card shows or is about to show (`null` for a draft): a
 *   drawer that closes on another session than it opened on leaves the keyboard down.
 * @param isContentPushed a subagent or a web page is pushed over the session (its back gesture has the drag).
 * @param isSheetPresented something is presented over Home (Settings): closing never restores
 *   focus, and Back is left to it (the drawer's and Catch Up's back handlers stand down).
 * @param preview the inert card behind the open one in Catch Up.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SessionDrawerContainer(
    controller: SessionDrawerController,
    isPresented: Boolean,
    onPresentationChanged: (Boolean) -> Unit,
    width: Dp,
    sidebarShown: Boolean?,
    reducedMotion: Boolean,
    catchUp: CatchUpStage?,
    catchUpProxy: CatchUpStageProxy,
    keyboardHold: DrawerKeyboardHold,
    panRegions: DrawerPanRegions,
    content: @Composable () -> Unit,
    drawer: @Composable () -> Unit,
    chrome: @Composable () -> Unit,
    preview: @Composable (sessionID: String, revision: Int) -> Unit,
    modifier: Modifier = Modifier,
    previewRevision: Int = 0,
    onArrived: (Boolean) -> Unit = {},
    onCommitted: () -> Unit = {},
    onTouchDown: () -> Unit = {},
    contentSessionID: String? = null,
    isContentPushed: Boolean = false,
    isSheetPresented: Boolean = false,
    /** A divider drag on the large sidebar, reporting the new width in dp; `null` fixes it. */
    onSidebarResize: ((Float) -> Unit)? = null,
) {
    val motion = controller.motion
    val density = LocalDensity.current
    val colors = OpenCodeTheme.colors
    val isDark = colors.isDark
    val focusManager = LocalFocusManager.current
    val displayRadius = rememberDisplayCornerRadius()
    val frameDuration = rememberFrameDurationSeconds()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val currentContent by rememberUpdatedState(content)
    val pushed by rememberUpdatedState(isContentPushed)
    val sheet by rememberUpdatedState(isSheetPresented)
    val currentCatchUp by rememberUpdatedState(catchUp)

    // Android only: Back on the shut card opens the session list, as the drawer button does,
    // instead of leaving the app; Back on a list Back opened leaves it. Registered before the card
    // composes, so the session's own handlers (menus, sheets, selection, a pushed subagent) still
    // take Back first. Predictive back pulls the card part of the way open; a button or TalkBack
    // back opens it at once.
    var openedByBack by remember { mutableStateOf(false) }
    LaunchedEffect(motion.isPresented) { if (!motion.isPresented) openedByBack = false }
    PredictiveBackHandler(
        enabled = !isSheetPresented && catchUp == null && sidebarShown == null && !isContentPushed && !motion.isPresented,
    ) { progress ->
        openedByBack = true
        var began = false
        try {
            progress.collect { event ->
                if (!began) {
                    controller.panBegan()
                    motion.beginDrag()
                    began = true
                }
                motion.drag(event.progress * motion.width * DrawerMotionTunables.BACK_PREVIEW_TRAVEL)
            }
            if (began) motion.endBackOpen() else onPresentationChanged(true)
        } catch (cancelled: CancellationException) {
            openedByBack = false
            if (began) motion.cancelDrag()
            throw cancelled
        }
    }

    val cardLayer = rememberGraphicsLayer()
    // Recording the card for its exit picture only happens outside Catch Up: nested inside
    // the stack's own recording layer the inner record drops the content (blank cards).
    val cardRecording = remember { mutableStateOf(true) }
    // One composed session moves between the full-screen card and Catch Up's stack, so entering and
    // leaving Catch Up never rebuilds it.
    val cardContent = remember(cardLayer, keyboardHold, panRegions) {
        movableContentOf {
            val recordCard = cardRecording.value
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (recordCard) {
                            Modifier.drawWithContent {
                                cardLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(cardLayer)
                            }
                        } else {
                            Modifier
                        },
                    )
                    // A card the keyboard is leaving, or drawer search owning it, lays out as if
                    // there were no keyboard (the session's `imePadding` sees it consumed).
                    .then(if (keyboardHold.excludesKeyboard) Modifier.consumeWindowInsets(WindowInsets.ime) else Modifier),
            ) {
                CompositionLocalProvider(
                    LocalDrawerKeyboardSignals provides keyboardHold,
                    LocalDrawerPanExclusion provides panRegions,
                ) {
                    currentContent()
                }
            }
        }
    }

    val morph = controller.morph
    val exitMorph = morph == CatchUpModeMorph.ExitIntoSession || morph == CatchUpModeMorph.ReturnToDrawer
    // Catch Up just ended and the fade hasn't started yet (it starts in this pass's effects):
    // the stage stays mounted so it can fade.
    val exiting = catchUp == null && controller.catchUp != null
    val stackStage = catchUp ?: if (exiting || exitMorph) controller.lastStage else null
    val cardInStack = catchUp != null
    cardRecording.value = !cardInStack
    val chromeMounted = catchUp != null || exiting || exitMorph
    // Catch Up began this pass; its fade starts in this pass's effects.
    val entering = catchUp != null && controller.catchUp == null
    // The open drawer stays under the stage while the stage fades in over it.
    val drawerHeldOpen = (entering && motion.progress > 0f) || (morph == CatchUpModeMorph.EnterCatchUp && controller.entersOverDrawer)
    val drawerShows = drawerHeldOpen || morph == CatchUpModeMorph.ReturnToDrawer || entering ||
        (catchUp == null && (motion.isDrawerAvailable || controller.isSidebarComposed))
    // Once shown, the drawer stays composed (hidden while it can't show), so its list keeps its
    // place across visits.
    val drawerEverShown = remember { booleanArrayOf(false) }
    if (drawerShows) drawerEverShown[0] = true
    // Android: composed hidden once the app has settled after launch, so the first open doesn't
    // build every visible row in the frames the drawer starts moving in.
    var drawerPrewarmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(DRAWER_PREWARM_DELAY_MS)
        drawerPrewarmed = true
    }
    val drawerComposed = drawerShows || drawerEverShown[0] || drawerPrewarmed
    // While it can't show, the composed drawer builds nothing and nothing in it ticks: shut, or a
    // sidebar that's slid away.
    val drawerHidden = rememberUpdatedState(!drawerShows || (sidebarShown != null && !controller.isSidebarVisible))
    // Android: the phone's drawer is a Material modal drawer. It slides in over the session, which
    // stays put under a scrim.
    val modal = sidebarShown == null
    val scrimColor = if (modal) MaterialTheme.colorScheme.scrim.copy(alpha = MODAL_SCRIM_ALPHA) else DrawerScrim.color(isDark, colors.highContrast)
    val closeDrawerDescription = stringResource(R.string.drawer_close_description)
    val chromeBackground = if (isDark) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    val borderWidthPx = if (isDark) with(density) { 1.dp.toPx() } else 1f
    // Where the card's or drawer's input focus goes when the container takes it away.
    // `clearFocus` also drops the view's own focus; out of touch mode (after any key, TalkBack's
    // Back included) the window gives it straight back, and TalkBack follows that input-focus
    // event to the screen's first element (Catch Up's "N Left", the drawer's scrim) after its own
    // focus had landed. Moving the focus to this target instead leaves the view's focus alone.
    val focusSink = remember { FocusRequester() }
    val dragInteractions = remember { MutableInteractionSource() }
    LaunchedEffect(dragInteractions) {
        dragInteractions.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    controller.panBegan()
                    motion.touchDown()
                    motion.beginDrag()
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> motion.onModifierDragStopped()
            }
        }
    }
    var holdsFocus by remember { mutableStateOf(false) }

    Box(
        modifier
            .fillMaxSize()
            .background(colors.canvas)
            .onFocusChanged { holdsFocus = it.hasFocus }
            // The standard anchored drag: horizontal drags anywhere on the shut/open card (or
            // the exposed sliver beside the open board) move the anchored state; it settles on
            // the expressive spring. Beside a sidebar, or in Catch Up, it stands down.
            .anchoredDraggable(
                state = motion.draggableState,
                // A programmatic close in flight lands uninterrupted: touches during it
                // belong to the card coming back, not to a fresh drawer drag.
                enabled = sidebarShown == null && catchUp == null && !pushed &&
                    !(motion.isProgrammaticSettling && !motion.isPresented),
                orientation = Orientation.Horizontal,
                interactionSource = dragInteractions,
                flingBehavior = AnchoredDraggableDefaults.flingBehavior(
                    motion.draggableState,
                    positionalThreshold = { it * 0.5f },
                    animationSpec = motion.settleAnimationSpec,
                ),
            ),
    ) {
        Box(Modifier.focusRequester(focusSink).focusTarget())
        // The modal drawer, over the card; or the sidebar, beside it.
        if (drawerComposed) {
            // Closing: the view's flag flips at the row tap, before the settle even
            // starts (and the board slides away at its layout position meanwhile), so
            // from that frame its rows must not take the next touch (which belongs to
            // the card coming back) or TalkBack's attention.
            val drawerClosing = modal && !isPresented && motion.progress > 0f
            val hiddenFromAccessibility = !drawerShows || drawerClosing || catchUp != null ||
                if (sidebarShown != null) !controller.isSidebarVisible else motion.isDrawerHiddenFromAccessibility.value
            Box(
                Modifier
                    .width(width)
                    .fillMaxHeight()
                    .align(Alignment.CenterStart)
                    .zIndex(if (modal && drawerShows && (entering || drawerHeldOpen || motion.isPresented || motion.progress > 0f)) 1f else 0f)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val placed = drawerShows && (!modal || entering || drawerHeldOpen || motion.isPresented || motion.progress > 0f)
                        if (placed) {
                            layout(constraints.maxWidth, constraints.maxHeight) { placeable.placeRelative(0, 0) }
                        } else {
                            layout(0, 0) {}
                        }
                    }
                    .containerPoseLayer { _, densityPx ->
                        if (modal) {
                            // The drawer's trailing edge rides the finger, as the card's leading edge did.
                            val shown = if (drawerHeldOpen) width.value else min(motion.offset, width.value)
                            translationX = (shown - width.value) * densityPx * if (rtl) -1 else 1
                            // Expressive settle: the board blooms from 96% as it lands.
                            val settleScale = if (motion.reducedMotion) 1f else 0.96f + 0.04f * motion.progress
                            scaleX = settleScale
                            scaleY = settleScale
                        } else {
                            val scale = DrawerDepth.scale(motion.progress, motion.reducedMotion || !motion.recedes)
                            scaleX = scale
                            scaleY = scale
                        }
                        alpha = if (drawerShows) 1f else 0f
                    }
                    .then(if (drawerClosing) Modifier.swallowTouches() else Modifier)
                    .then(if (hiddenFromAccessibility) Modifier.clearAndMergeSemantics() else Modifier),
            ) {
                // The floating panel: inset on every side, fully rounded, elevated — distinct
                // from the pushed content by the canvas gap around it, in both modes.
                Surface(
                    modifier = Modifier.fillMaxSize().padding(FloatingPanelMargin),
                    shape = RoundedCornerShape(FloatingPanelCorner),
                    // The board carries the app's own background color; elevation and the
                    // canvas gap around it set it apart, in both modes.
                    color = colors.canvas,
                    shadowElevation = FloatingPanelElevation,
                    tonalElevation = 2.dp,
                ) {
                    CompositionLocalProvider(LocalDrawerHidden provides drawerHidden) { drawer() }
                }
                if (sidebarShown != null && onSidebarResize != null && controller.isSidebarVisible) {
                    SidebarResizeDivider(widthDp = width.value, rtl = rtl, onResize = onSidebarResize)
                }
            }
        }

        // Catch Up's stage: the drift field, progress, Undo and the dispositions.
        if (chromeMounted) {
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(2f)
                    .containerPoseLayer { _, _ -> alpha = controller.stageAlpha.floatValue }
                    .background(chromeBackground)
                    .then(if (catchUp == null) Modifier.clearAndMergeSemantics() else Modifier),
            ) {
                chrome()
            }
        }

        if (stackStage != null) {
            val leavingSnapshot = if (cardInStack) {
                null
            } else {
                controller.leavingCard ?: if (exiting) controller.pendingCardSnapshot else null
            }
            val stackCornerPx = with(density) { CatchUpMetrics.cornerRadius.toPx() }
            CatchUpStack(
                stage = stackStage,
                controller = controller.catchUpStack,
                proxy = catchUpProxy,
                dismissCard = controller::dismissCard,
                undoCard = controller::undoCard,
                previewRevision = previewRevision,
                revealsPreviewOnBegin = false,
                isExiting = !cardInStack,
                panRegions = panRegions,
                modifier = Modifier
                    .zIndex(3f)
                    .containerPoseLayer { _, _ -> alpha = controller.stageAlpha.floatValue },
                leavingCard = if (leavingSnapshot != null) {
                    {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clearAndMergeSemantics()
                                .containerPoseLayer { size, density ->
                                    val pose = controller.catchUpStack.livePose()
                                    translationX = pose.tx * density
                                    translationY = pose.ty * density
                                    rotationZ = Math.toDegrees(pose.rotation.toDouble()).toFloat()
                                    setRoundRectOutline(Offset.Zero, size, stackCornerPx)
                                    clip = true
                                },
                        ) {
                            Image(
                                leavingSnapshot,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .drawBehind {
                                        drawRoundRect(
                                            color = borderColor,
                                            cornerRadius = CornerRadius(stackCornerPx),
                                            style = Stroke(borderWidthPx),
                                        )
                                    },
                            )
                        }
                    }
                } else {
                    null
                },
                card = {
                    if (cardInStack) cardContent()
                },
                preview = preview,
            )
        }

        // The session card: slides over the drawer, or sits beside the sidebar.
        if (!cardInStack) {
            val scrimInteractive = motion.isScrimInteractive.value
            val contentHidden = motion.isContentHiddenFromAccessibility.value
            val returningOnModal = modal && ((exiting && isPresented) || morph == CatchUpModeMorph.ReturnToDrawer)
            Box(
                Modifier
                    .fillMaxSize()
                    .sidebarLeading(controller)
                    .containerPoseLayer { size, densityPx ->
                        // Beside a sidebar the card is pushed (sidebarLeading layout resizes it);
                        // on a phone the board pops up above a stationary card under its scrim.
                        if (!modal) {
                            val offset = motion.offset
                            translationX = offset * densityPx * if (rtl) -1 else 1
                            val radius = DrawerCorner.radius(motion.isCardMoving, offset, displayRadius.value)
                            if (radius > 0f) {
                                setRoundRectOutline(Offset.Zero, size, radius * densityPx)
                                clip = true
                            }
                        }
                    }
                    .background(colors.canvas),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (contentHidden) Modifier.clearAndMergeSemantics() else Modifier)
                        // Consumes nothing; it's here to be inserted with this slot. Catch Up's
                        // stack consumes the system bars around the moved session, and a session
                        // moved back here kept reading those consumed insets (its header under the
                        // status bar, its composer on the gesture bar) because nothing on its new
                        // path changed. A consumed-insets provider arriving above it makes its
                        // inset paddings read again.
                        .consumeWindowInsets(PaddingValues()),
                ) {
                    cardContent()
                }
                // Mutes the card while the drawer is open; a tap on it closes the drawer.
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val progress = if (returningOnModal) 1f else motion.progress
                            if (progress > 0f) drawRect(scrimColor, alpha = scrimColor.alpha * progress)
                        }
                        .then(
                            if (scrimInteractive) {
                                Modifier.pointerInput(controller) { detectTapGestures { controller.closeDrawer() } }
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (scrimInteractive && contentHidden) {
                                Modifier.semantics {
                                    contentDescription = closeDrawerDescription
                                    role = Role.Button
                                    onClick { controller.closeDrawer() }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }

        // Back: Catch Up exits; an open drawer closes (a pushed subagent's own back sits beneath),
        // unless Back opened it (above): then Back leaves the app.
        // Under Settings neither does: Back closes Settings, not what waits beneath it.
        BackHandler(enabled = !sheet && catchUp != null) { currentCatchUp?.onExit?.invoke() }
        // Android only: predictive back pulls the card part of the way shut with the gesture
        // (DrawerMotionTunables.BACK_PREVIEW_TRAVEL); the commit closes it from there, a cancel
        // springs it open again. A button or TalkBack back closes it at once, as before.
        PredictiveBackHandler(enabled = !sheet && catchUp == null && motion.isPresented && !openedByBack) { progress ->
            var began = false
            try {
                progress.collect { event ->
                    if (!began) {
                        controller.panBegan()
                        motion.beginDrag()
                        began = true
                    }
                    motion.drag(-event.progress * motion.width * DrawerMotionTunables.BACK_PREVIEW_TRAVEL)
                }
                if (began) motion.endBackDrag() else controller.closeDrawer()
            } catch (cancelled: CancellationException) {
                if (began) motion.cancelDrag()
                throw cancelled
            }
        }
    }

    DisposableEffect(controller) { onDispose { controller.dispose() } }

    SideEffect {
        controller.reducedMotion = reducedMotion
        motion.reducedMotion = reducedMotion
        motion.frameDurationSeconds = frameDuration
        controller.keyboardHold = keyboardHold
        motion.keyboardHold = keyboardHold
        controller.isSheetPresented = { sheet }
        controller.isContentPushed = { pushed }
        // Nothing focused, nothing to take: a clear would only drop and regain the view's focus.
        controller.clearFocus = { if (holdsFocus && !focusSink.requestFocus()) focusManager.clearFocus(force = true) }
        keyboardHold.focusRelease = { focusSink.requestFocus() }
        controller.cardLayer = cardLayer
        controller.onArrived = onArrived
        controller.onCommitted = onCommitted
        controller.onTouchDown = onTouchDown
        controller.onPresentationChanged = onPresentationChanged
        if (controller.drawerWidth != width.value) {
            controller.finishModeTransition()
            controller.drawerWidth = width.value
            motion.updateWidth(width.value, catchingUp = controller.catchUp != null)
            controller.sidebarWidthChanged()
        }
        controller.contentSessionID = contentSessionID
        // Before `setPresented`: leaving Catch Up for the open drawer is the stack's own exit,
        // not an opening to feel.
        controller.updateCatchUp(catchUp, returnsToDrawer = isPresented, animated = true)
        controller.updatePushed(isContentPushed)
        controller.setSidebar(sidebarShown, animated = !reducedMotion)
        controller.setPresented(isPresented, animated = true)
    }
}

/** A [SessionDrawerController] on this composition's frame clock. */
@Composable
fun rememberSessionDrawerController(initiallyPresented: Boolean = false): SessionDrawerController {
    val scope = rememberCoroutineScope()
    val motion = rememberDrawerMotionState(initiallyPresented)
    val stack = rememberCatchUpStackController()
    return remember(scope, motion, stack) { SessionDrawerController(scope, motion, stack) }
}

/** The grabbable seam between the floating sidebar and the pushed session (large windows). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.SidebarResizeDivider(widthDp: Float, rtl: Boolean, onResize: (Float) -> Unit) {
    val density = LocalDensity.current
    val currentOnResize by rememberUpdatedState(onResize)
    val currentWidth by rememberUpdatedState(widthDp)
    val dragState = rememberDraggableState { deltaPx ->
        val deltaDp = deltaPx / density.density * if (rtl) -1f else 1f
        currentOnResize(currentWidth + deltaDp)
    }
    Box(
        Modifier
            .align(Alignment.CenterEnd)
            .width(28.dp)
            .fillMaxHeight()
            .draggable(dragState, Orientation.Horizontal)
            .semantics { contentDescription = "Resize sidebar" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/** The card's leading edge at the sidebar's (read in layout only, so the toggle never recomposes the card). */
private fun Modifier.sidebarLeading(controller: SessionDrawerController): Modifier = layout { measurable, constraints ->
    val lead = controller.sidebarLeading.value.dp.roundToPx().coerceIn(0, constraints.maxWidth)
    val width = (constraints.maxWidth - lead).coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.placeRelative(lead, 0) }
}

/** Places this element at [rect] (px) in its parent, at that size. */
/**
 * Applies Catch Up enter/exit/return poses in a pure [DrawModifierNode] backed by a
 * [GraphicsContext] [GraphicsLayer] rather than `Modifier.graphicsLayer`, so per-frame
 * `scaleX/Y`, `translationX/Y` and frame-mask changes neither emit `SemanticsProperties.Shape`
 * invalidations nor re-fire descendant `onGloballyPositioned` observers inside hosted screens.
 */
private fun Modifier.containerPoseLayer(block: GraphicsLayer.(size: Size, density: Float) -> Unit): Modifier =
    this then ContainerPoseLayerElement(block)

private data class ContainerPoseLayerElement(
    val block: GraphicsLayer.(size: Size, density: Float) -> Unit,
) : ModifierNodeElement<ContainerPoseLayerNode>() {
    override fun create() = ContainerPoseLayerNode(block)
    override fun update(node: ContainerPoseLayerNode) {
        node.block = block
    }
}

private class ContainerPoseLayerNode(
    var block: GraphicsLayer.(size: Size, density: Float) -> Unit,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var layer: GraphicsLayer? = null
    private var layerOwner: GraphicsContext? = null

    override fun ContentDrawScope.draw() {
        if (size.width <= 0f || size.height <= 0f) {
            dropLayer()
            return
        }
        val graphics = currentValueOf(LocalGraphicsContext)
        if (layerOwner !== graphics) dropLayer()
        val activeLayer = layer ?: graphics.createGraphicsLayer().also {
            layer = it
            layerOwner = graphics
        }
        activeLayer.alpha = 1f
        activeLayer.scaleX = 1f
        activeLayer.scaleY = 1f
        activeLayer.translationX = 0f
        activeLayer.translationY = 0f
        activeLayer.clip = false
        activeLayer.block(size, density)
        if (activeLayer.alpha <= 0.001f) {
            return
        }
        val identity = activeLayer.alpha >= 0.999f &&
            activeLayer.scaleX == 1f &&
            activeLayer.scaleY == 1f &&
            activeLayer.translationX == 0f &&
            activeLayer.translationY == 0f &&
            !activeLayer.clip
        if (identity) {
            dropLayer()
            drawContent()
            return
        }
        activeLayer.record { this@draw.drawContent() }
        drawLayer(activeLayer)
    }

    override fun onReset() = dropLayer()

    override fun onDetach() = dropLayer()

    private fun dropLayer() {
        val existing = layer ?: return
        layer = null
        layerOwner?.releaseGraphicsLayer(existing)
        layerOwner = null
    }
}

/**
 * Clears descendant semantics like `clearAndSetSemantics {}` while also setting
 * `shouldMergeDescendantSemantics = true`, so `sendSubtreeChangeAccessibilityEvents` stops at this
 * hidden container instead of dispatching per-descendant null-node `TYPE_WINDOW_CONTENT_CHANGED`
 * events whenever a hidden drawer, stage, preview card or background session card lays out.
 */
internal fun Modifier.clearAndMergeSemantics(): Modifier = this then ClearAndMergeDrawerSemanticsElement

private object ClearAndMergeDrawerSemanticsElement : ModifierNodeElement<ClearAndMergeDrawerSemanticsNode>() {
    override fun create() = ClearAndMergeDrawerSemanticsNode()
    override fun update(node: ClearAndMergeDrawerSemanticsNode) = Unit
    override fun hashCode(): Int = System.identityHashCode(this)
    override fun equals(other: Any?): Boolean = other === this
}

private class ClearAndMergeDrawerSemanticsNode : Modifier.Node(), SemanticsModifierNode {
    override val shouldClearDescendantSemantics: Boolean get() = true
    override val shouldMergeDescendantSemantics: Boolean get() = true
    override fun SemanticsPropertyReceiver.applySemantics() {
        hideFromAccessibility()
    }
}

/** Material's modal drawer scrim (the `scrim` role at 32%). */
private const val MODAL_SCRIM_ALPHA = 0.32f

/** How long after the container first composes the hidden drawer is built (ms). */
private const val DRAWER_PREWARM_DELAY_MS = 1500L

/** The floating drawer's inset from the screen edges and its pushed neighbor. */
private val FloatingPanelMargin = 12.dp

/** The floating drawer's corner (the expressive extra-large shape) and elevation. */
private val FloatingPanelCorner = 28.dp
private val FloatingPanelElevation = 8.dp

/** Swallows every touch aimed at this element. */
private fun Modifier.swallowTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}
