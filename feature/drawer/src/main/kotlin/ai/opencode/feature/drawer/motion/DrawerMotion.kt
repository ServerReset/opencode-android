package ai.opencode.feature.drawer.motion

import ai.opencode.core.diagnostics.PerfTimeline
import ai.opencode.core.log.AppLog
import ai.opencode.core.motion.MotionFrameAction
import ai.opencode.core.motion.MotionRelease
import ai.opencode.core.motion.MotionSpring
import ai.opencode.core.motion.OpenCodeMotionScheme
import ai.opencode.core.motion.SpringSolver
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import ai.opencode.core.motion.motionFrameLoop
import ai.opencode.core.motion.rememberFrameDurationSeconds
import ai.opencode.feature.drawer.list.DrawerListShortcuts
import android.view.RoundedCorner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

/**
 * Port of `OpenCode/Drawer/DrawerMotion.swift`: the card that recedes. Plain state holders own
 * every per-frame value (iOS keeps them in UIKit outside SwiftUI); Compose reads them only in
 * layout/draw lambdas, so a drag never recomposes the session or the drawer list. The reducer hears only settled
 * open/shut ([DrawerMotionState.Callbacks.onArrived]).
 *
 * Units: iOS points map 1:1 to dp. Every distance in this file is in dp, velocities in dp/s.
 */

/**
 * The drawer's motion tunables (iOS `DrawerTunables` in `DrawerMotion.swift`, Developer Mode →
 * Tuning Panel). Baked iOS defaults; the Tuning Panel backing is `:devtools`. Named apart from
 * the `DrawerTunables` of `DrawerStyle.swift` (metrics), which another file owns.
 */
object DrawerMotionTunables {
    /** List recede scale (iOS `drawer.depth.recedeScale`, 0.96). */
    const val RECEDE_SCALE = 0.96f
    /** List dim, dark (iOS `drawer.dim.dark`, 0.7). */
    const val DIM_DARK = 0.7f
    /** List dim, light (iOS `drawer.dim.light`, 0.6). */
    const val DIM_LIGHT = 0.6f
    /** List dim falloff power (iOS `drawer.dim.power`, 1.3). */
    const val DIM_POWER = 1.3f
    /** Shortcut exit scale (iOS `drawer.shortcuts.scale`, 0.96). */
    const val SHORTCUT_SCALE = 0.96f
    /** Shortcut exit delay after a page close (iOS `drawer.shortcuts.closeDelay`, 0.12 s). */
    const val SHORTCUT_CLOSE_DELAY = 0.12
    /**
     * Android only: how much of the drawer's width the card travels back toward shut while a
     * predictive back gesture is held (at full progress). The commit then closes it the rest
     * of the way; a cancel springs it open again.
     */
    const val BACK_PREVIEW_TRAVEL = 0.25f
}

/**
 * What the Catch Up row keeps while it folds away: the count it showed, and when the drawer first
 * showed Catch Up finished.
 */
@Stable
class DrawerShortcutMotion {
    var displayedCatchUpCount: Int = 1
        private set
    var displayedCanMarkAllRead: Boolean = false
        private set

    /**
     * When the drawer first showed Catch Up finished (seconds on the `System.nanoTime()` clock,
     * the frame clock's base): the row's clock, kept until new unread puts the count back.
     */
    var finishStart: Double? by mutableStateOf(null)
        private set

    /** The finish the row has played; search, a hidden drawer or a fold resume its clock, never restart it. */
    private var playedFinish: Int? = null

    fun sync(shortcuts: DrawerListShortcuts, searchIsEmpty: Boolean, isDrawerVisible: Boolean) {
        if (shortcuts.catchUpCount > 0) {
            displayedCatchUpCount = shortcuts.catchUpCount
            displayedCanMarkAllRead = shortcuts.canMarkAllRead
        } else {
            displayedCanMarkAllRead = false
        }
        if (shortcuts.catchUpCount > 0) finishStart = null
        val finish = shortcuts.catchUpFinish ?: return
        if (finish == playedFinish || !searchIsEmpty || !isDrawerVisible) return
        playedFinish = finish
        finishStart = System.nanoTime() / 1e9
    }
}

@Composable
fun rememberDrawerShortcutMotion(): DrawerShortcutMotion = remember { DrawerShortcutMotion() }


/** The drawer list under the card is darker the more shut it is, clearing a little faster than linearly (iOS `DrawerDim`). */
object DrawerDim {
    fun alpha(progress: Float, maximum: Float): Float {
        val closed = 1 - progress.coerceIn(0f, 1f)
        return maximum * closed.toDouble().pow(DrawerMotionTunables.DIM_POWER.toDouble()).toFloat()
    }

    /** Black over the list when the drawer is shut. A black dark-mode list only shows it in its text, so dark goes deeper. */
    val color: Color = Color.Black

    fun maximum(isDark: Boolean): Float = if (isDark) DrawerMotionTunables.DIM_DARK else DrawerMotionTunables.DIM_LIGHT
}

/** The list recedes a little behind the closing card, on the same progress as the finger and spring (iOS `DrawerDepth`). */
object DrawerDepth {
    fun scale(progress: Float, reducedMotion: Boolean): Float {
        if (reducedMotion) return 1f
        val closedScale = DrawerMotionTunables.RECEDE_SCALE
        return closedScale + (1 - closedScale) * progress.coerceIn(0f, 1f)
    }
}

/**
 * The session card's corners while the drawer moves (iOS `DrawerCorner`): the display's own
 * corner radius from the first frame of a drag or an opening until the card settles shut, so the
 * card reads as the screen sliding aside.
 *
 * iOS looks the radius up from a table of iPhone screen sizes; Android reports it
 * ([RoundedCorner], API 31+), so [displayRadius] reads the window's bottom corners.
 */
object DrawerCorner {
    fun radius(isMoving: Boolean, offset: Float, display: Float): Float =
        if (isMoving || offset > 0) display else 0f

    /** The window's bottom corner radius in px (0 on a square display). */
    fun displayRadiusPx(view: android.view.View): Int {
        val insets = view.rootWindowInsets ?: return 0
        val left = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
        val right = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
        return max(left, right)
    }
}

/** The display's corner radius in dp ([DrawerCorner.displayRadiusPx]). */
@Composable
fun rememberDisplayCornerRadius(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    return remember(view, density) { with(density) { DrawerCorner.displayRadiusPx(view).toDp() } }
}

/**
 * The card's offset and the drawer's open state, owned outside composition.
 *
 * The drag itself is Foundation's standard `anchoredDraggable`: the container attaches
 * [draggableState] to the card with the expressive settle spec, and this state derives
 * everything else (offset in dp, progress, presented decision, arrival) from it.
 * - [beginDrag] / [drag] / [endDrag] / [cancelDrag] remain for predictive back and tests,
 *   driving the same anchored state through `dispatchRawDelta` / `animateTo`.
 * - The drawer button calls [setPresented]; a tap on the card or Escape calls [close].
 * - Release (from the modifier or [endDrag]): one commit rule (`MotionRelease.shouldCommit`
 *   for programmatic ends; the anchored thresholds for finger releases), then the card
 *   settles on [settleAnimationSpec] carrying the finger's velocity. Reduce Motion places
 *   it without moving.
 * - [Callbacks.onCommitted] fires when a release or tap commits to the other side (play
 *   `Haptic.snap`); programmatic closes (a row, New Session) stay quiet, as on iOS.
 * - [Callbacks.onArrived] fires when the card settles on the far edge (send the reducer
 *   `sessionDrawerArrived(isOpen:)`).
 *
 * Everything per frame ([offset], [progress], [isCardMoving]) is snapshot state read in
 * layout/draw lambdas, so dragging never recomposes the card's content. Distances in dp.
 */
@Stable
class DrawerMotionState(
    private val scope: CoroutineScope,
    initiallyPresented: Boolean = false,
    drawerWidth: Float = 0f,
    private val density: Float = 1f,
    /** The expressive settle spring the container's `anchoredDraggable` snaps with. */
    val settleAnimationSpec: AnimationSpec<Float> = spring<Float>(dampingRatio = 1f, stiffness = 800f),
) {
    enum class Anchor { Closed, Open }

    /** What the container hears. */
    class Callbacks(
        /** The drawer visually arrived open (`true`) or shut, away from where it last rested. */
        val onArrived: (Boolean) -> Unit = {},
        /** A release or tap commits to the other side: play `Haptic.snap` now. */
        val onCommitted: () -> Unit = {},
        /** A touch that may move the drawer began: `haptics.prepare(.snap)`. */
        val onTouchDown: () -> Unit = {},
        /** The open/shut decision changed (the `isPresented` binding). */
        val onPresentationChanged: (Boolean) -> Unit = {},
        /** How far the drawer is open (0..1), each frame the card moves (the Call Tray follows it). */
        val onProgress: (Float) -> Unit = {},
        /**
         * The card starts moving away from shut or rests open: it stops taking touches (end the
         * drawer's search, drop focus unless held).
         */
        val onSuspendContent: () -> Unit = {},
        /** The card settled shut (`true`: takes touches again, restore or let go of the keyboard). */
        val onContentInteractive: (Boolean) -> Unit = {},
    )

    var callbacks: Callbacks = Callbacks()

    /** Optional keyboard hold driven from the same points iOS drives it. */
    var keyboardHold: DrawerKeyboardHold? = null

    /** Whether a shut card about to move may hold its keyboard (phone, no Catch Up, no pushed subagent). */
    var canHoldKeyboard: () -> Boolean = { true }

    /** Reduce Motion: settles place the card without moving, and the list doesn't recede. */
    var reducedMotion: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value && job != null) settle(if (isPresented) width else 0f, animated = false)
        }

    /** Only a phone's drawer recedes. */
    var recedes: Boolean = true

    var frameDurationSeconds: Double = 1.0 / 60.0

    /** The standard anchored drag driving the card; the container attaches it. */
    val draggableState: AnchoredDraggableState<Anchor> = AnchoredDraggableState(
        initialValue = if (initiallyPresented) Anchor.Open else Anchor.Closed,
        anchors = DraggableAnchors {
            Anchor.Closed at 0f
            Anchor.Open at drawerWidth * density
        },
    )

    private val widthState = mutableFloatStateOf(drawerWidth)
    private val movingState = mutableStateOf(false)
    private val draggingState = mutableStateOf(false)
    private val presentedState = mutableStateOf(initiallyPresented)
    private val drawerAvailableState = mutableStateOf(initiallyPresented)
    private val contentSuspendedState = mutableStateOf(initiallyPresented)

    /** The card's leading offset in dp (0 shut, [width] open). */
    val offset: Float get() = (draggableState.offset / density).coerceIn(0f, width)

    /** The drawer's width in dp. */
    val width: Float get() = widthState.floatValue

    /** How far the drawer is open (0..1). */
    val progress: Float get() = if (width > 0) (offset / width).coerceIn(0f, 1f) else 0f

    /** The card is under the finger or settling (corners rounded). */
    val isCardMoving: Boolean get() = movingState.value || isDragging || draggableState.isAnimationRunning

    /** Where the drawer is headed. */
    val isPresented: Boolean get() = presentedState.value

    /** The drawer is composed and takes touches; compose it lazily while false. */
    val isDrawerAvailable: Boolean get() = drawerAvailableState.value

    /** The card doesn't take touches (moving or resting open). */
    val isContentSuspended: Boolean get() = contentSuspendedState.value

    /** The scrim over the card takes taps. Changes only at the edges. */
    val isScrimInteractive: State<Boolean> = derivedStateOf { progress > 0 }

    /** The card's content is hidden from TalkBack while the drawer is open or being dragged open. */
    val isContentHiddenFromAccessibility: State<Boolean> = derivedStateOf {
        if (draggingState.value) progress > 0f else presentedState.value
    }

    /** The drawer is hidden from TalkBack while shut or closing. */
    val isDrawerHiddenFromAccessibility: State<Boolean> = derivedStateOf {
        if (draggingState.value) progress == 0f else !presentedState.value
    }

    /** The open drawer is modal for TalkBack. */
    val isModal: State<Boolean> = derivedStateOf { progress >= 1f }

    private var restsOpen = initiallyPresented
    private var dragStartOffset = 0f
    private var job: Job? = null
    private var isDragging: Boolean
        get() = draggingState.value
        set(value) {
            draggingState.value = value
        }
    private var ignoresDragUntilItEnds = false
    private var programmaticSettle by mutableStateOf(false)
    private var pendingCommit = false

    /** A programmatic settle is running: a touch must not hijack it (a close that reopens). */
    val isProgrammaticSettling: Boolean get() = programmaticSettle

    init {
        scope.launch {
            snapshotFlow { draggableState.offset }.collect { px -> apply(px / density) }
        }
        scope.launch {
            var previous = draggableState.settledValue
            snapshotFlow { draggableState.settledValue }.collect { settled ->
                if (settled == previous) return@collect
                previous = settled
                // A finger release settles through the modifier: the commit fires here, once,
                // when it lands — on whichever side the anchored fling chose.
                if (pendingCommit) {
                    pendingCommit = false
                    val open = settled == Anchor.Open
                    if (open != presentedState.value) {
                        presentedState.value = open
                        callbacks.onCommitted()
                        callbacks.onPresentationChanged(open)
                    }
                }
                // The anchored state settled: nothing is moving any more, whatever path
                // (a cancelled settle job must not leave the card "moving" for good).
                movingState.value = false
                // A programmatic settle already fired its arrival synchronously (or fires it
                // from its continuation); a late emission must not fire it again.
                if (programmaticSettle) return@collect
                val open = settled == Anchor.Open
                if (open) {
                    setDrawerAvailable(true)
                    keyboardHold?.sendKeysAway()
                } else {
                    setDrawerAvailable(false)
                    if (contentSuspendedState.value) setContentInteractive(true)
                }
                arrive(open)
            }
        }
        scope.launch {
            var wasMoving = false
            snapshotFlow { isDragging || draggableState.isAnimationRunning }.collect { moving ->
                if (moving != wasMoving) {
                    wasMoving = moving
                    PerfTimeline.cardMoving(moving)
                }
            }
        }
    }

    /**
     * The width changed (rotation, window resize): keep the progress.
     * [catchingUp]: Catch Up owns the card's pose, so a card at rest isn't resettled.
     */
    fun updateWidth(newWidth: Float, catchingUp: Boolean = false) {
        if (newWidth == width) return
        val hadWidth = width > 0
        val wasAnimating = job != null
        job?.cancel()
        job = null
        val wasDragging = isDragging
        widthState.floatValue = newWidth
        val wasPresented = isPresented
        draggableState.updateAnchors(
            DraggableAnchors {
                Anchor.Closed at 0f
                Anchor.Open at newWidth * density
            },
            if (wasPresented) Anchor.Open else Anchor.Closed,
        )
        if (wasDragging) {
            // The drawer changes size under the finger: the drag cancels, like a recognizer reset.
            ignoresDragUntilItEnds = true
            isDragging = false
            settle(if (wasPresented) newWidth else 0f, animated = true)
        } else if (wasAnimating) {
            settle(if (wasPresented) newWidth else 0f, animated = true)
        } else if (catchingUp && !hadWidth) {
            // The first width while catching up: the card takes the model's pose.
            job = scope.launch { draggableState.snapTo(if (wasPresented) Anchor.Open else Anchor.Closed) }
        }
        // At rest updateAnchors already placed the card on its model's anchor.
    }

    /** The pan's touch-down (warm the snap haptic). */
    fun touchDown() = callbacks.onTouchDown()

    fun beginDrag() {
        // A programmatic close in flight lands first: the next touch belongs to the card
        // coming back, not to a fresh drawer drag from the still-open offset.
        if (programmaticSettle && !isPresented) return
        ignoresDragUntilItEnds = false
        programmaticSettle = false
        job?.cancel()
        job = null
        isDragging = true
        dragStartOffset = offset
        holdKeyboardIfShut()
        // The card moves again: the keys come back up with it.
        keyboardHold?.bringKeysBack()
        suspendContent()
    }

    /** The card stays under the finger: the same distance, the same frame. [translation] in dp since touch-down. */
    fun drag(translation: Float) {
        if (ignoresDragUntilItEnds || !isDragging) return
        val target = (dragStartOffset + translation).coerceIn(0f, width)
        draggableState.dispatchRawDelta((target - offset) * density)
    }

    /** The finger left the card (the modifier settles from here; the target collector commits). */
    fun onModifierDragStopped() {
        isDragging = false
        pendingCommit = true
    }

    /** Release at [velocity] dp/s (positive toward open). */
    fun endDrag(velocity: Float) {
        if (consumeIgnoredEnd()) return
        isDragging = false
        val presented = MotionRelease.shouldCommit(translation = offset.toDouble(), velocity = velocity.toDouble(), distance = width.toDouble())
        val changed = presented != isPresented
        presentedState.value = presented
        if (changed) callbacks.onCommitted()
        callbacks.onPresentationChanged(presented)
        settle(if (presented) width else 0f, animated = true, velocity = velocity)
    }

    fun cancelDrag() {
        if (consumeIgnoredEnd()) return
        isDragging = false
        settle(if (isPresented) width else 0f, animated = true)
    }

    /**
     * A predictive back gesture committed: the card closes from wherever the gesture left it,
     * however far that was (Android only; a finger pan decides with [endDrag]).
     */
    fun endBackDrag() {
        if (consumeIgnoredEnd()) return
        isDragging = false
        close()
    }

    /**
     * A predictive back gesture on the shut card committed (Android only): the drawer
     * opens from wherever the gesture left the card, as the drawer button opens it.
     */
    fun endBackOpen() {
        if (consumeIgnoredEnd()) return
        isDragging = false
        val changed = !isPresented
        presentedState.value = true
        if (changed) callbacks.onCommitted()
        callbacks.onPresentationChanged(true)
        settle(width, animated = true)
    }

    /**
     * The drawer button opens it (plays [Callbacks.onCommitted]); a programmatic close is a row,
     * New Session, Catch Up or What's New taking the card back, and stays quiet.
     */
    fun setPresented(presented: Boolean, animated: Boolean = true) {
        if (presented == isPresented) return
        presentedState.value = presented
        if (presented) callbacks.onCommitted()
        if (!presented) keyboardHold?.setDrawerSearching(false)
        settle(if (presented) width else 0f, animated)
    }

    /** Closing by hand: a tap on the card, Escape, back. Returns whether it closed anything. */
    fun close(): Boolean {
        if (!isPresented && offset <= 0f) return false
        val changed = isPresented
        presentedState.value = false
        if (changed) callbacks.onCommitted()
        callbacks.onPresentationChanged(false)
        settle(0f, animated = true)
        return true
    }

    /** Hands the card to the anchored state, which snaps or animates to the target anchor. */
    fun settle(target: Float, animated: Boolean, velocity: Float = 0f) {
        job?.cancel()
        job = null
        if (target > 0) holdKeyboardIfShut() else keyboardHold?.bringKeysBack()
        val anchor = if (target > 0) Anchor.Open else Anchor.Closed
        programmaticSettle = true
        movingState.value = animated && !reducedMotion
        if (!animated || reducedMotion) {
            // Place at once (a raw delta to the anchor), then snap the settled value in line;
            // the settled collector's guards keep the arrival from firing twice.
            val anchorPx = if (anchor == Anchor.Open) width * density else 0f
            draggableState.dispatchRawDelta(anchorPx - draggableState.offset)
            setDrawerAvailable(target > 0)
            setContentInteractive(target == 0f)
            arrive(target > 0)
            if (target > 0) keyboardHold?.sendKeysAway()
            job = scope.launch { draggableState.snapTo(anchor); programmaticSettle = false; movingState.value = false }
            return
        }
        if (target > 0) {
            suspendContent()
            setDrawerAvailable(true)
        }
        job = scope.launch {
            draggableState.animateTo(anchor, settleAnimationSpec)
            // This settle landed: fire the arrival here (the settled collector covers
            // modifier-driven settles; its guards keep the two from double-firing).
            if (job !== coroutineContext[kotlinx.coroutines.Job]) return@launch
            programmaticSettle = false
            movingState.value = false
            val open = anchor == Anchor.Open
            if (open) {
                keyboardHold?.sendKeysAway()
            } else if (contentSuspendedState.value) {
                setContentInteractive(true)
            }
            arrive(open)
        }
    }

    private fun consumeIgnoredEnd(): Boolean {
        if (!ignoresDragUntilItEnds) return false
        ignoresDragUntilItEnds = false
        return true
    }

    private fun holdKeyboardIfShut() {
        val hold = keyboardHold ?: return
        if (!recedes || offset != 0f || !canHoldKeyboard() || isContentSuspended) return
        hold.begin()
    }

    private fun suspendContent() {
        // A drag closing the drawer takes the keyboard from its search too.
        keyboardHold?.setDrawerSearching(false)
        contentSuspendedState.value = true
        callbacks.onSuspendContent()
    }

    private fun setContentInteractive(interactive: Boolean) {
        if (!interactive) return suspendContent()
        keyboardHold?.endDrawerSearch()
        contentSuspendedState.value = false
        callbacks.onContentInteractive(true)
    }

    private fun setDrawerAvailable(available: Boolean) {
        if (drawerAvailableState.value != available) drawerAvailableState.value = available
    }

    private fun arrive(open: Boolean) {
        if (open == restsOpen) return
        restsOpen = open
        callbacks.onArrived(open)
    }

    private fun apply(newOffset: Float) {
        val clamped = newOffset.coerceIn(0f, width)
        val progress = if (width > 0) (clamped / width).coerceIn(0f, 1f) else 0f
        if (progress > 0) setDrawerAvailable(true)
        callbacks.onProgress(progress)
        keyboardHold?.follow(progress)
    }
}


/** A [DrawerMotionState] on this composition's frame clock. Set [DrawerMotionState.updateWidth] from layout. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberDrawerMotionState(initiallyPresented: Boolean = false): DrawerMotionState {
    val scope = rememberCoroutineScope()
    val frame = rememberFrameDurationSeconds()
    val density = LocalDensity.current.density
    val settleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    return remember(scope, density, settleSpec) {
        DrawerMotionState(scope, initiallyPresented, density = density, settleAnimationSpec = settleSpec)
    }.also { it.frameDurationSeconds = frame }
}
