package ai.opencode.feature.drawer.motion

import ai.opencode.core.R as CoreR
import ai.opencode.core.ui.OpenCodeSurfaces
import androidx.compose.foundation.shape.RoundedCornerShape
import ai.opencode.core.ui.OpenCodeRadius
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.haptics.Haptic
import ai.opencode.core.haptics.HapticsClient
import ai.opencode.core.motion.Motion
import ai.opencode.core.motion.MotionPhase
import ai.opencode.core.motion.MotionRole
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeMinTapTarget
import ai.opencode.feature.drawer.R
import ai.opencode.feature.drawer.style.DrawerMetrics
import ai.opencode.feature.drawer.style.DrawerTunables
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Whether the drawer's search is open or focused. Read by the header/footer fade modifiers in their own layers, so opening and closing animate there without recomposing Home.
 */
@Stable
class DrawerSearchState {
    var isSearching: Boolean by mutableStateOf(false)
    var isFocused: Boolean by mutableStateOf(false)
}


/** Swallows touches in the `Initial` pass while [block], so nothing beneath reacts. */
private fun Modifier.blockingTouches(block: Boolean): Modifier = if (!block) {
    this
} else {
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/**
 * The drawer's title fades out beneath the opening search (swap's exit, quicker than the capsule
 * grows) and back on its entrance, and stops taking touches and TalkBack focus.
 */
fun Modifier.drawerSearchTitleFade(state: DrawerSearchState): Modifier = composed {
    val searching = state.isSearching
    val alpha by animateFloatAsState(
        if (searching) 0f else 1f,
        MotionRole.Swap.animation(if (searching) MotionPhase.Exit else MotionPhase.Enter),
        label = "drawer-search-title",
    )
    graphicsLayer { this.alpha = alpha }
        .blockingTouches(searching)
        .then(if (searching) Modifier.clearAndSetSemantics {} else Modifier)
}

/** The drawer's floating bottom controls fade out of the way while search owns the keyboard. */
fun Modifier.drawerSearchFocusFade(state: DrawerSearchState, reducedMotion: Boolean): Modifier = composed {
    val focused = state.isFocused
    val alpha by animateFloatAsState(
        if (focused) 0f else 1f,
        // Fades on swap (a cross-fade under Reduce Motion) instead of popping.
        MotionRole.Swap.animation(if (focused) MotionPhase.Exit else MotionPhase.Enter, reducedMotion),
        label = "drawer-search-focus",
    )
    graphicsLayer { this.alpha = alpha }
        .blockingTouches(focused)
        .then(if (focused) Modifier.clearAndSetSemantics {} else Modifier)
}
