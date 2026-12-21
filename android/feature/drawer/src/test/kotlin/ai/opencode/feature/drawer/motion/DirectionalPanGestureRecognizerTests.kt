package ai.opencode.feature.drawer.motion

import androidx.compose.ui.layout.LayoutCoordinates
import java.lang.reflect.Proxy
import ai.opencode.core.testing.TestIsolationRule
import ai.opencode.core.ui.BackSwipeRules
import ai.opencode.feature.drawer.catchup.CatchUpDisposition
import ai.opencode.feature.drawer.catchup.CatchUpStackController
import ai.opencode.feature.drawer.catchup.CatchUpStage
import ai.opencode.feature.drawer.container.CatchUpModeMorph
import ai.opencode.feature.drawer.container.DrawerScrim
import ai.opencode.feature.drawer.container.SessionDrawerController
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs

/**
 * Port of iOS `DirectionalPanGestureRecognizerTests.swift` (the hold rule, `DrawerTimestamp`, Catch Up's stack, and the drawer container's settle). iOS's
 * `SessionDrawerViewController` maps to [SessionDrawerController] (+ [DrawerMotionState] and
 * [CatchUpStackController]); its display link runs here on a virtual frame clock.
 *
 * Deleted (UIKit-only):
 * - `DrawerSpringTests.displayCornersByDevice`'s `DrawerCorner.displayRadius(screen:…)` rows:
 *   iOS looks the radius up in an iPhone screen-size table; Android reads the display's own
 *   `RoundedCorner` from the window insets. The `radius(isMoving:offset:display:)` rows are ported.
 * - `DrawerTimeRevealTests.revealedTimeStaysLeftOfTheRow`: lays out a UIKit
 *   `DrawerListSessionCell` and measures its `UILabel` frame.
 * - `CatchUpTransitionTests.cardRotationDoesNotChangeHeaderOrComposerLayout` and
 *   `realSessionCardLocksHeaderTranscriptAndComposerAcrossSwipeAndPromotion`: UIView frame,
 *   safe-area and `adjustedContentInset` probes of a hosted SessionView in a UIWindow.
 * - `catchingCardMidSettle…`'s step 4 (a weak display-link target lets the view controller
 *   deallocate): UIKit/ARC lifetime; Android's loops are coroutines cancelled with their scope.
 *
 * Dropped: `ComposerSendTransitionTests.interruptedSendRestoresTheBubbleAndRemovesBothSnapshots`.
 *   Android sends without a flight (deliberate divergence, docs/parity/session.md).
 *
 * UIKit-only assertions dropped inside ported tests: subview/snapshot counts, `CALayer` masks
 * and animation keys, `safeAreaRegions`, first responders and `UIAccessibility` screen changes
 * (their Android counterparts — the fade's state, TalkBack state, focus — are asserted).
 */
class DrawerHoldTests {
    @get:Rule val isolation = TestIsolationRule()

    @Test
    fun aHoldKeepsItsTouch() {
        assertFalse("a quick drag is the drawer's", DirectionalPan.yieldsToHold(heldForSeconds = 0.05, holdBegan = false))
        assertTrue("a rested finger keeps its hold", DirectionalPan.yieldsToHold(heldForSeconds = 0.6, holdBegan = false))
        assertTrue("a begun long press keeps its touch", DirectionalPan.yieldsToHold(heldForSeconds = 0.1, holdBegan = true))
    }
}

private class VirtualFrameClock(private val scheduler: TestCoroutineScheduler, private val frameMillis: Long = 16) : MonotonicFrameClock {
    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        delay(frameMillis)
        return onFrame(scheduler.currentTime * 1_000_000)
    }
}

private fun TestScope.motionScope(): CoroutineScope = backgroundScope + VirtualFrameClock(testScheduler)

class CatchUpTransitionTests {
    @get:Rule val isolation = TestIsolationRule()

    private fun TestScope.controller(isPresented: Boolean): SessionDrawerController {
        val scope = motionScope()
        val stack = CatchUpStackController().also {
            it.scope = scope
            it.containerWidth = 440f
            it.cardHeight = 800f
        }
        return SessionDrawerController(scope, DrawerMotionState(scope, isPresented, 330f), stack).also {
            it.drawerWidth = 330f
        }
    }

    @Test
    fun immediateDismissUndoAndExitLeaveNoTransitionSnapshots() = runTest {
        val controller = controller(isPresented = true)
        var dismissed = 0
        var undone = 0
        val stage = CatchUpStage(
            queue = listOf("first", "second"),
            undoDirection = CatchUpDisposition.markRead,
            onDismiss = { _, _ -> dismissed += 1 },
            onUndo = { undone += 1 },
        )

        controller.updateCatchUp(stage, returnsToDrawer = false, animated = true)
        controller.catchUpStack.begin(stage)
        assertEquals("The entrance owns the card", CatchUpModeMorph.EnterCatchUp, controller.morph)
        controller.dismissCard(CatchUpDisposition.markRead)
        assertEquals("The store hears a dismissal once the card is off screen", 0, dismissed)
        assertNull("The entrance must finish before a flight takes ownership", controller.morph)
        controller.undoCard()
        assertEquals("Undo lands the flight, and the dismissal reaches the store before the undo", 1, dismissed)
        assertEquals(1, undone)
        controller.updateCatchUp(null, returnsToDrawer = false, animated = true)
        // Re-enter and leave before the exit morph completes, too.
        controller.updateCatchUp(stage, returnsToDrawer = false, animated = false)
        controller.updateCatchUp(null, returnsToDrawer = false, animated = false)
        controller.catchUpStack.end()
        assertNull(controller.morph)
        assertNull("Fades must release the card's picture", controller.leavingCard)
        assertEquals(0f, controller.stageAlpha.floatValue)
    }

    @Test
    fun catchingCardMidSettleTakesOverFromDrawnPositionAndFlickCommits() = runTest {
        val controller = controller(isPresented = false)
        val stack = controller.catchUpStack
        val dismissed = mutableListOf<CatchUpDisposition>()
        val stage = CatchUpStage(queue = listOf("first", "second"), onDismiss = { _, disposition -> dismissed += disposition })
        controller.updateCatchUp(stage, returnsToDrawer = false, animated = false)
        stack.begin(stage)

        // 1. Short slow drag (68 dp < 105.6 dp) snaps back.
        stack.panBegan(Offset.Zero)
        stack.panChanged(Offset(68f, 6f))
        stack.panEnded(Offset(68f, 6f), velocity = Offset.Zero)
        assertTrue("Short slow drag snaps back instead of committing", dismissed.isEmpty())

        // 2. Let the snap-back spring run ~60 ms, then catch the card mid-flight.
        advanceTimeBy(60)
        val midSettleX = stack.dragOffset.x
        assertTrue("Card is mid-flight toward zero: $midSettleX", midSettleX > 5f && midSettleX < 68f)

        stack.panBegan(Offset.Zero)
        assertTrue("Catching mid-flight starts from the exact drawn position", abs(stack.dragOffset.x - midSettleX) < 0.01f)

        // 3. Flick from the caught position (short additional drag + 680 dp/s velocity) commits.
        stack.panChanged(Offset(24f, 0f))
        assertTrue(abs(stack.dragOffset.x - (midSettleX + 24f)) < 0.01f)
        stack.panEnded(Offset(24f, 0f), velocity = Offset(680f, 0f))
        assertTrue("The store hears the dismissal once the card is off screen", dismissed.isEmpty())
        advanceTimeBy(1_000)
        assertEquals("Fast flick commits via projected landing", listOf(CatchUpDisposition.markRead), dismissed)
    }
}

class SessionDrawerSettleTests {
    @get:Rule val isolation = TestIsolationRule()

    private class Harness(val test: TestScope, reducedMotion: Boolean = false, isPresented: Boolean = false) {
        val scope = test.motionScope()
        val motion = DrawerMotionState(scope, isPresented, 330f)
        val stack = CatchUpStackController().also {
            it.scope = scope
            it.containerWidth = 440f
            it.cardHeight = 800f
            it.reducedMotion = reducedMotion
        }
        val controller = SessionDrawerController(scope, motion, stack)
        val settled = mutableListOf<Boolean>()
        var commits = 0
        val presentations = mutableListOf<Boolean>()
        var focusCleared = 0

        init {
            controller.drawerWidth = 330f
            setReducedMotion(reducedMotion)
            controller.onArrived = { settled += it }
            controller.onCommitted = { commits += 1 }
            controller.onPresentationChanged = { presentations += it }
            controller.clearFocus = { focusCleared += 1 }
        }

        fun setReducedMotion(reduced: Boolean) {
            controller.reducedMotion = reduced
            motion.reducedMotion = reduced
        }

        /** The container's pan wiring for the card (`SessionDrawerContainer`'s `drawerDirectionalPan`). */
        fun beginDrag() {
            controller.panBegan()
            motion.beginDrag()
        }

        fun drag(translation: Float) = motion.drag(translation)
        fun endDrag(velocity: Float) = motion.endDrag(velocity)
        fun cancelDrag() = motion.cancelDrag()

        /** Longer than the 0.3 s settle. */
        fun waitForSettle() {
            test.advanceTimeBy(2_500)
            test.runCurrent()
        }

        fun sleep(millis: Long) {
            test.advanceTimeBy(millis)
            test.runCurrent()
        }
    }

    private fun stage(queue: List<String> = listOf("a", "b")) = CatchUpStage(queue = queue)

    @Test
    fun eachOpenAndCloseArrivesOnceAndACancelNever() = runTest {
        val harness = Harness(this)
        harness.controller.setPresented(true, animated = true)
        harness.waitForSettle()
        assertEquals("one arrival as it lands open, none as the spring settles", listOf(true), harness.settled)
        harness.beginDrag()
        harness.drag(-60f)
        harness.endDrag(0f)
        harness.waitForSettle()
        assertEquals("a drag that falls back open never arrives again", listOf(true), harness.settled)
        harness.beginDrag()
        harness.drag(-250f)
        harness.endDrag(-900f)
        harness.waitForSettle()
        assertEquals(listOf(true, false), harness.settled)
    }

    @Test
    fun hapticPlaysAtReleaseBeforeTheSpringAndNeverAgainAtArrival() = runTest {
        val harness = Harness(this)
        harness.beginDrag()
        harness.drag(45f)
        assertEquals(0, harness.commits)
        harness.endDrag(900f)
        assertEquals("The release, not a later display frame, plays the tick", 1, harness.commits)
        assertTrue(harness.settled.isEmpty())
        harness.waitForSettle()
        assertEquals(1, harness.commits)
        harness.beginDrag()
        harness.drag(-220f)
        harness.endDrag(0f)
        assertEquals(2, harness.commits)
        harness.waitForSettle()
        assertEquals(2, harness.commits)
    }

    @Test
    fun cancelledAndReturningDragsStaySilentButACommittedReversalTicks() = runTest {
        val harness = Harness(this)
        harness.beginDrag()
        harness.drag(80f)
        harness.endDrag(0f)
        assertEquals(0, harness.commits)
        harness.waitForSettle()
        harness.beginDrag()
        harness.drag(250f)
        harness.cancelDrag()
        assertEquals(0, harness.commits)
        harness.waitForSettle()
        harness.controller.setPresented(true, animated = true)
        assertEquals(1, harness.commits)
        harness.sleep(80)
        harness.beginDrag()
        harness.endDrag(-900f)
        assertEquals("Catching and reversing a committed opening is a new decision", 2, harness.commits)
        harness.waitForSettle()
        assertEquals(2, harness.commits)
    }

    @Test
    fun drawerDepthFollowsTheFingerAndResetsForReducedMotionAndSidebar() = runTest {
        for (reducesMotion in listOf(false, true)) {
            val harness = Harness(this, reducedMotion = reducesMotion)
            val motion = harness.motion
            fun scale() = DrawerDepth.scale(motion.progress, motion.reducedMotion || !motion.recedes)
            harness.beginDrag()
            for (fraction in listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 0.5f)) {
                harness.drag(330f * fraction)
                assertEquals(if (reducesMotion) 1f else 0.96f + 0.04f * fraction, scale(), 0.0001f)
            }
            harness.setReducedMotion(!reducesMotion)
            assertEquals("A live Reduce Motion change applies without resizing", if (reducesMotion) 0.98f else 1f, scale(), 0.0001f)
            if (!reducesMotion) continue
            assertTrue("Recedes mid-drag before the sidebar takes over", scale() < 1f)
            harness.controller.setSidebar(true, animated = false)
            assertEquals("A wide window's sidebar never recedes", 1f, scale())
        }
    }

    @Test
    fun cardKeepsTheDisplayCornersFromTheFirstFrameUntilItRestsShut() = runTest {
        val harness = Harness(this)
        val display = 62f
        fun radius() = DrawerCorner.radius(harness.motion.isCardMoving, harness.motion.offset, display)
        assertEquals("square at rest shut", 0f, radius())
        harness.beginDrag()
        harness.drag(0f)
        assertEquals("rounded as soon as the drag starts", display, radius())
        for (translation in listOf(20f, 165f, 330f, 4f)) {
            harness.drag(translation)
            assertEquals("constant through the slide", display, radius())
        }
        harness.endDrag(0f)
        assertEquals("still rounded while it settles", display, radius())
        harness.waitForSettle()
        assertEquals("square again once it rests shut", 0f, radius())

        harness.controller.setPresented(true, animated = true)
        assertEquals("an opening rounds from its first frame", display, radius())
        harness.waitForSettle()
        assertEquals(display, radius())
    }

    @Test
    fun reducedMotionStillRoundsTheDraggedCard() = runTest {
        val harness = Harness(this, reducedMotion = true)
        fun radius() = DrawerCorner.radius(harness.motion.isCardMoving, harness.motion.offset, 62f)
        harness.beginDrag()
        harness.drag(40f)
        assertTrue(radius() > 0f)
        harness.endDrag(0f)
        assertEquals("settles shut at once, square", 0f, radius())
    }

    @Test
    fun sidebarDimFollowsTheCard() = runTest {
        val harness = Harness(this)
        val maximum = DrawerDim.maximum(isDark = false)
        harness.beginDrag()
        for (fraction in listOf(0f, 0.3f, 0.6f, 1f)) {
            harness.drag(330f * fraction)
            assertEquals(DrawerDim.alpha(fraction, maximum), DrawerDim.alpha(harness.motion.progress, maximum), 0.001f)
        }
        harness.cancelDrag()

        // Caught mid-settle, it picks up from where the card is, with no jump.
        harness.controller.setPresented(true, animated = true)
        harness.sleep(80)
        val drawn = harness.motion.offset
        harness.beginDrag()
        harness.drag(0f)
        assertEquals(DrawerDim.alpha(drawn / 330f, maximum), DrawerDim.alpha(harness.motion.progress, maximum), 0.001f)
        harness.drag(-20f)
        assertEquals(DrawerDim.alpha((drawn - 20f) / 330f, maximum), DrawerDim.alpha(harness.motion.progress, maximum), 0.001f)
        harness.cancelDrag()
    }

    @Test
    fun buttonOpenAndCloseEachSettleOnce() = runTest {
        val harness = Harness(this)
        harness.controller.setPresented(true, animated = true)
        assertTrue("State acknowledgement waits for the drawer to arrive", harness.settled.isEmpty())
        assertEquals("The tap gets its feedback immediately", 1, harness.commits)
        harness.waitForSettle()
        assertEquals(listOf(true), harness.settled)
        harness.controller.setPresented(false, animated = true)
        assertEquals("Choosing a session or New Session closes it quietly: that tap is navigation", 1, harness.commits)
        harness.waitForSettle()
        assertEquals(listOf(true, false), harness.settled)
        harness.controller.setPresented(true, animated = true)
        assertEquals(2, harness.commits)
        assertTrue(harness.controller.closeDrawer())
        assertEquals("Closing it by hand (back, a tap on the card) plays the snap", 3, harness.commits)
    }

    @Test
    fun dragsThatFallBackNeverSettle() = runTest {
        val harness = Harness(this)
        harness.beginDrag()
        harness.drag(60f)
        harness.endDrag(0f)
        harness.waitForSettle()
        assertTrue(harness.settled.isEmpty())

        harness.controller.setPresented(true, animated = false)
        assertEquals(listOf(true), harness.settled)
        harness.beginDrag()
        harness.drag(-60f)
        harness.cancelDrag()
        harness.waitForSettle()
        assertEquals(listOf(true), harness.settled)
    }

    @Test
    fun dragsAndFlicksSettleOnceEachWay() = runTest {
        val harness = Harness(this)
        harness.beginDrag()
        harness.drag(30f)
        harness.endDrag(900f)
        harness.waitForSettle()
        assertEquals(listOf(true), harness.settled)
        harness.beginDrag()
        harness.drag(-250f)
        harness.endDrag(0f)
        harness.waitForSettle()
        assertEquals(listOf(true, false), harness.settled)
    }

    /** Android only: predictive back on the shut card pulls it part way open; the commit opens it from there. */
    @Test
    fun aBackGestureOpensTheShutDrawerFromWhereItLeftTheCard() = runTest {
        val harness = Harness(this)
        harness.beginDrag()
        harness.drag(330f * DrawerMotionTunables.BACK_PREVIEW_TRAVEL)
        assertEquals(0, harness.commits)
        harness.motion.endBackOpen()
        assertEquals("The commit plays the snap once, short of halfway or not", 1, harness.commits)
        assertEquals(listOf(true), harness.presentations)
        harness.waitForSettle()
        assertTrue(harness.motion.isPresented)
        assertEquals(330f, harness.motion.offset)
        assertEquals(listOf(true), harness.settled)
    }

    @Test
    fun rapidReversalsNeverDoubleFire() = runTest {
        val harness = Harness(this)
        // Opened, then caught and flung shut before it arrived.
        harness.controller.setPresented(true, animated = true)
        harness.sleep(80)
        harness.beginDrag()
        harness.endDrag(-1200f)
        harness.waitForSettle()
        assertTrue(harness.settled.isEmpty())

        // Opened and closed again by taps faster than the settle.
        harness.controller.setPresented(true, animated = true)
        harness.controller.setPresented(false, animated = true)
        harness.waitForSettle()
        assertTrue(harness.settled.isEmpty())

        // Reversed twice, ending open: one arrival.
        harness.controller.setPresented(true, animated = true)
        harness.controller.setPresented(false, animated = true)
        harness.controller.setPresented(true, animated = true)
        harness.waitForSettle()
        assertEquals(listOf(true), harness.settled)
    }

    @Test
    fun reducedMotionSettlesImmediately() = runTest {
        val harness = Harness(this, reducedMotion = true)
        harness.controller.setPresented(true, animated = true)
        assertEquals(listOf(true), harness.settled)
        harness.beginDrag()
        harness.drag(-40f)
        harness.endDrag(0f)
        assertEquals(listOf(true), harness.settled)
        harness.beginDrag()
        harness.drag(-300f)
        harness.endDrag(0f)
        assertEquals(listOf(true, false), harness.settled)
    }

    @Test
    fun catchUpTakingOverAnOpenDrawerIsNotAClose() = runTest {
        val harness = Harness(this, isPresented = true)
        harness.controller.updateCatchUp(stage(listOf("a")), returnsToDrawer = false, animated = false)
        harness.controller.updateCatchUp(null, returnsToDrawer = false, animated = false)
        assertTrue(harness.settled.isEmpty())
        harness.controller.setPresented(true, animated = false)
        assertEquals(listOf(true), harness.settled)
    }

    @Test
    fun theReturnToTheDrawerTakesTheOpenDrawersPoseFromItsFirstFrame() = runTest {
        val harness = Harness(this, isPresented = true)
        val motion = harness.motion
        harness.controller.updateCatchUp(stage(), returnsToDrawer = false, animated = false)
        harness.sleep(100)
        val clearedBefore = harness.focusCleared

        harness.controller.updateCatchUp(null, returnsToDrawer = true, animated = true)
        // Mid-flight, before the 0.45 s motion lands: the open drawer's pose for touches and TalkBack at once.
        assertEquals(CatchUpModeMorph.ReturnToDrawer, harness.controller.morph)
        assertTrue(motion.isPresented)
        assertTrue("the list takes touches at once; only its picture fades", motion.isDrawerAvailable)
        assertFalse(motion.isDrawerHiddenFromAccessibility.value)
        assertTrue("the session waits under the drawer", motion.isContentSuspended)
        assertTrue(motion.isContentHiddenFromAccessibility.value)
        assertTrue("a tap on the card closes the drawer", motion.isScrimInteractive.value)
        assertTrue(motion.isModal.value)
        assertTrue("the keyboard goes as the drawer returns", harness.focusCleared > clearedBefore)
        harness.sleep(30)
        assertEquals("still returning", CatchUpModeMorph.ReturnToDrawer, harness.controller.morph)
    }

    @Test
    fun catchUpOpeningAgainMidReturnNeverArrivesOpen() = runTest {
        val harness = Harness(this, isPresented = true)
        harness.controller.updateCatchUp(stage(), returnsToDrawer = false, animated = false)
        harness.controller.updateCatchUp(null, returnsToDrawer = true, animated = true)
        harness.presentations.clear()
        harness.controller.updateCatchUp(stage(), returnsToDrawer = false, animated = false)
        assertTrue("the drawer never arrived, so Home never reads it as open", harness.settled.isEmpty())
        assertEquals(listOf(false), harness.presentations)
        assertEquals("the stage shows again", 1f, harness.controller.stageAlpha.floatValue)
        assertEquals(0, harness.commits)
    }

    @Test
    fun becomingASidebarMidReturnNeverArrivesOpen() = runTest {
        val harness = Harness(this, isPresented = true)
        harness.controller.updateCatchUp(stage(), returnsToDrawer = false, animated = false)
        harness.controller.updateCatchUp(null, returnsToDrawer = true, animated = true)
        harness.controller.setSidebar(true, animated = false)
        assertTrue(harness.settled.isEmpty())
        assertNull(harness.controller.morph)
    }

    /**
     * On Android Catch Up's stack runs its own swipe ([CatchUpStackController]); the drawer's pan is
     * off while catching up. A card drag cut short by leaving neither moves nor settles the drawer,
     * and the next drag is the drawer's again.
     */
    @Test
    fun leavingMidCardDragShowsTheCardAndDropsTheRestOfTheDrag() = runTest {
        val harness = Harness(this, isPresented = true)
        val controller = harness.controller
        val stack = harness.stack
        val dismissed = mutableListOf<CatchUpDisposition>()
        val stage = CatchUpStage(queue = listOf("a", "b"), onDismiss = { _, disposition -> dismissed += disposition })
        controller.updateCatchUp(stage, returnsToDrawer = false, animated = false)
        stack.begin(stage)
        harness.sleep(100)
        assertTrue(stack.panBegan(Offset.Zero))

        stack.panChanged(Offset(20f, 0f))
        assertEquals(20f, stack.dragOffset.x)

        controller.updateCatchUp(null, returnsToDrawer = true, animated = true)
        assertEquals("the card stays where the drag left it while the stage fades", Offset(20f, 0f), stack.dragOffset)
        stack.panChanged(Offset(400f, 0f))
        stack.panEnded(Offset(400f, 0f), velocity = Offset(2_000f, 0f))
        harness.sleep(100)
        assertTrue("the rest of the drag dismisses nothing", dismissed.isEmpty())
        assertEquals("the old drag neither moved nor settled the drawer", CatchUpModeMorph.ReturnToDrawer, controller.morph)
        assertEquals("the rest of the drag doesn't move the card", Offset(20f, 0f), stack.dragOffset)
        assertTrue(harness.settled.isEmpty())

        // The next drag is the drawer's again (the anchored drag re-enables outside Catch Up).
        harness.beginDrag()
        assertNull("a new drag takes over from the return", controller.morph)
    }

    @Test
    fun leavingCatchUpReturnsToTheOpenDrawerWithoutAHaptic() = runTest {
        val harness = Harness(this, isPresented = true)
        harness.controller.updateCatchUp(stage(listOf("a")), returnsToDrawer = false, animated = false)
        harness.controller.updateCatchUp(null, returnsToDrawer = true, animated = false)
        // Home asks for the open drawer in the same update: already there.
        harness.controller.setPresented(true, animated = true)
        assertEquals("arrives open once", listOf(true), harness.settled)
        assertEquals("navigation stays quiet", 0, harness.commits)
        assertEquals(330f, harness.motion.offset)
        assertEquals(1f, harness.motion.progress)
        assertTrue("a tap on the card closes the drawer", harness.motion.isScrimInteractive.value)
    }

    @Test
    fun theAnimatedReturnToTheDrawerReleasesItsMaskAndSnapshots() = runTest {
        val harness = Harness(this, isPresented = true)
        val controller = harness.controller
        harness.controller.updateCatchUp(stage(), returnsToDrawer = false, animated = false)
        harness.controller.updateCatchUp(null, returnsToDrawer = true, animated = true)
        assertEquals("the stage fades over the open drawer", CatchUpModeMorph.ReturnToDrawer, controller.morph)
        harness.sleep(800)
        assertNull(controller.morph)
        assertNull(controller.leavingCard)
        assertEquals(0f, controller.stageAlpha.floatValue)
        assertEquals(330f, harness.motion.offset)
        assertEquals(listOf(true), harness.settled)
        assertEquals(0, harness.commits)
    }

    @Test
    fun aDragDuringTheReturnToTheDrawerTakesOverFromIt() = runTest {
        val harness = Harness(this, isPresented = true)
        harness.controller.updateCatchUp(stage(listOf("a")), returnsToDrawer = false, animated = false)
        harness.controller.updateCatchUp(null, returnsToDrawer = true, animated = true)
        harness.beginDrag()
        assertNull("the return lands before the finger takes the card", harness.controller.morph)
        harness.drag(-100f)
        assertEquals(230f, harness.motion.offset)
    }

    @Test
    fun scrimFollowsTheDragAndHidesTheCardFromAccessibility() = runTest {
        val harness = Harness(this)
        val motion = harness.motion
        // The scrim draws at alpha = progress (`DrawerScrim`).
        assertEquals(0f, motion.progress)
        assertFalse(motion.isScrimInteractive.value)
        assertFalse(motion.isContentHiddenFromAccessibility.value)

        harness.beginDrag()
        harness.drag(165f)
        assertEquals(0.5f, motion.progress, 0.001f)
        harness.drag(330f)
        assertEquals(1f, motion.progress)
        assertTrue("A tap on the open card closes the drawer", motion.isScrimInteractive.value)
        assertTrue(motion.isContentHiddenFromAccessibility.value)
        harness.drag(0f)
        assertEquals(0f, motion.progress)
        assertFalse(motion.isContentHiddenFromAccessibility.value)
    }

    @Test
    fun scrimMutesTheCardInBothAppearances() {
        fun resolved(isDark: Boolean, highContrast: Boolean = false): Pair<Float, Float> {
            val color = DrawerScrim.color(isDark, highContrast)
            return color.red to color.alpha
        }
        // Over a white card the background darkens; over a black card it lifts, so it always
        // separates from the drawer, and white text always recedes.
        val (lightWhite, lightAlpha) = resolved(isDark = false)
        val (darkWhite, darkAlpha) = resolved(isDark = true)
        assertTrue(1 - lightAlpha + lightWhite * lightAlpha < 0.75f)
        assertTrue(darkWhite * darkAlpha > 0.1f)
        assertTrue(1 - darkAlpha + darkWhite * darkAlpha < 0.6f)
        assertTrue(resolved(isDark = false, highContrast = true).second > lightAlpha)
        assertTrue(resolved(isDark = true, highContrast = true).second > darkAlpha)
    }

    @Test
    fun scrollerDragOwnershipFollowsOwnDirection() {
        val coords = Proxy.newProxyInstance(
            LayoutCoordinates::class.java.classLoader,
            arrayOf(LayoutCoordinates::class.java),
        ) { _, _, _ -> throw UnsupportedOperationException() } as LayoutCoordinates
        val ltr = DrawerPanRegions.Scroller(
            coordinates = coords,
            canScrollBackward = { true },
            canScrollForward = { false },
            isRtl = false,
        )
        assertTrue(ltr.ownsRightwardDrag())
        assertFalse(ltr.ownsLeftwardDrag())

        val rtl = DrawerPanRegions.Scroller(
            coordinates = coords,
            canScrollBackward = { true },
            canScrollForward = { false },
            isRtl = true,
        )
        assertFalse(rtl.ownsRightwardDrag())
        assertTrue(rtl.ownsLeftwardDrag())
    }
}
