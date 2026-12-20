package ai.opencode.feature.drawer.motion

import ai.opencode.core.ui.BackSwipeRules
import ai.opencode.core.ui.DrawerPanExclusion
import ai.opencode.core.ui.LocalDrawerPanExclusion
import ai.opencode.core.ui.excludedFromDrawerPan
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs

/**
 * Swipe decisions the card stack still makes by hand (Catch Up's card drag): whether a
 * horizontal travel begins a swipe or stays with a scroller under the finger, and whether a
 * rested touch keeps the hold it began. The drawer's own drag is Foundation's
 * `anchoredDraggable` now.
 */
object DirectionalPan {
    enum class Decision {
        Begin,
        Reveal,
        Fail,
        Wait,
    }

    data class CardSwipeOrigin(
        val onCard: Boolean,
        val scrollerOwnsRightwardDrag: Boolean = false,
        val scrollerOwnsLeftwardDrag: Boolean = false,
    )

    /** A card swipes either way, except while a horizontal scroller under the finger can still move that way. */
    fun cardSwipeDecision(origin: CardSwipeOrigin, dx: Float, dy: Float, decisionDistance: Float): Decision {
        if (dx * dx + dy * dy < decisionDistance * decisionDistance) return Decision.Wait
        if (!origin.onCard || abs(dx) <= abs(dy)) return Decision.Fail
        val scrollerOwnsDrag = if (dx > 0) origin.scrollerOwnsRightwardDrag else origin.scrollerOwnsLeftwardDrag
        return if (scrollerOwnsDrag) Decision.Fail else Decision.Begin
    }


    /**
     * A touch that rested before moving (a text selection, a pin's lift, a context menu) keeps
     * doing what the hold began.
     */
    fun yieldsToHold(heldForSeconds: Double, holdBegan: Boolean): Boolean =
        BackSwipeRules.yieldsToHold(heldForSeconds, holdBegan)
}


/**
 * Horizontal scrollers (and, for the core exclusion registry, controls and selection handles)
 * registered by layout position, so a card drag can ask what sits under the finger.
 */
@Stable
class DrawerPanRegions : DrawerPanExclusion {
    internal class Scroller(val coordinates: LayoutCoordinates, val canScrollBackward: () -> Boolean, val canScrollForward: () -> Boolean)
    internal class SelectionHandles(val coordinates: LayoutCoordinates, val handleClaims: (Offset) -> Boolean)

    internal var drawer: LayoutCoordinates? = null
    internal var card: LayoutCoordinates? = null
    internal val lists = HashMap<Any, LayoutCoordinates>()
    internal val scrollers = HashMap<Any, Scroller>()
    internal val exclusions = HashMap<Any, LayoutCoordinates>()
    internal val selectionHandles = HashMap<Any, SelectionHandles>()

    override fun updateExclusion(id: Any, coordinates: LayoutCoordinates?) {
        if (coordinates == null) exclusions.remove(id) else exclusions[id] = coordinates
    }

    override fun updateSelectionHandles(id: Any, coordinates: LayoutCoordinates?, handleClaims: (Offset) -> Boolean) {
        if (coordinates == null) selectionHandles.remove(id) else selectionHandles[id] = SelectionHandles(coordinates, handleClaims)
    }

    override fun updateHorizontalScroller(
        id: Any,
        coordinates: LayoutCoordinates?,
        canScrollBackward: () -> Boolean,
        canScrollForward: () -> Boolean,
    ) {
        if (coordinates == null) scrollers.remove(id) else scrollers[id] = Scroller(coordinates, canScrollBackward, canScrollForward)
    }

    /** The horizontal scrollers under [point] (px in [pan]). */
    internal fun scrollersAt(pan: LayoutCoordinates, point: Offset): List<Scroller> =
        scrollers.values.filter { contains(it.coordinates, pan, point) }

    internal fun isExcluded(pan: LayoutCoordinates, point: Offset): Boolean =
        exclusions.values.any { contains(it, pan, point) }

    /** Whether [point] (px in [pan]) lands on a text selection's handle. */
    internal fun selectionHandleClaims(pan: LayoutCoordinates, point: Offset): Boolean {
        for (handles in selectionHandles.values) {
            if (!contains(handles.coordinates, pan, point)) continue
            if (handles.handleClaims(handles.coordinates.localPositionOf(pan, point))) return true
        }
        return false
    }

    internal fun contains(region: LayoutCoordinates?, pan: LayoutCoordinates, point: Offset): Boolean {
        if (region == null || !region.isAttached || !pan.isAttached) return false
        val local = region.localPositionOf(pan, point)
        return local.x >= 0 && local.y >= 0 && local.x < region.size.width && local.y < region.size.height
    }
}
