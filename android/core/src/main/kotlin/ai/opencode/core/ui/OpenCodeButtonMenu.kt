package ai.opencode.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuPopupPositionProvider
import androidx.compose.ui.window.Popup
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.window.PopupProperties

/**
 * A Material menu that opens just above the button it's placed in (call it inside a box the
 * button's size), lined up with the button's leading edge. Its popup doesn't take focus, so the
 * keyboard stays up. [initialScroll] gets the height its rows scroll in, in px, and answers where
 * they start scrolled.
 */
@Composable
fun OpenCodeButtonMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    initialScroll: (viewportPx: Int) -> Int = { 0 },
    content: @Composable ColumnScope.() -> Unit,
) {
    var anchor by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density)
    val room = (with(density) { (anchor.top - top).toDp() } - OpenCodeSpacing.s6 * 2).coerceAtLeast(OpenCodeMinTapTarget)
    val padding = 12.dp
    val viewport = with(density) { (room - padding * 2).roundToPx() }
    val gap = with(density) { OpenCodeSpacing.s6.roundToPx() }
    val position = remember(gap, top, anchor) { ButtonMenuPosition(anchor.roundToIntRect(), gap, top) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { anchor = it.boundsInWindow() }) {
        if (expanded) Popup(
            onDismissRequest = onDismissRequest,
            popupPositionProvider = position,
            properties = PopupProperties(focusable = false),
        ) {
            // The menu pops out of its button's corner on the expressive spring.
            val reduceMotion = ai.opencode.core.motion.rememberReduceMotion()
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(androidx.compose.material3.MaterialTheme.motionScheme.defaultEffectsSpec<Float>()) +
                    scaleIn(
                        animationSpec = androidx.compose.material3.MaterialTheme.motionScheme.fastSpatialSpec<Float>(),
                        initialScale = if (reduceMotion) 1f else 0.92f,
                        transformOrigin = position.transformOrigin,
                    ),
            ) {
                // No container surface: each row is its own element ([OpenCodeMenuRow]).
                Column(
                    modifier
                        .heightIn(max = room)
                        .padding(padding)
                        .width(IntrinsicSize.Max)
                        .verticalScroll(rememberScrollState(initialScroll(viewport))),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    content = content,
                )
            }
        }
    }
}

/**
 * One menu element: its own rounded tonal card, as Pixel's popups stack individual elements
 * rather than rows on one surface. [selected] fills secondaryContainer with check semantics.
 */
@Composable
fun OpenCodeMenuRow(
    label: String,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    indent: Boolean = false,
    stateDescription: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics {
                    this.selected = selected
                    if (stateDescription != null) this.stateDescription = stateDescription
                }
                .heightIn(min = 52.dp)
                .padding(start = if (indent) 40.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
            }
            Text(
                label,
                modifier = Modifier.weight(1f),
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            trailing?.invoke()
        }
    }
}

/** Puts the menu's bottom a small gap above the button, and keeps its top clear of the status bar. */
private class ButtonMenuPosition(private val anchor: IntRect, private val gap: Int, private val top: Int) : DropdownMenuPopupPositionProvider {
    override var transformOrigin = TransformOrigin(0f, 1f)
        private set

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        var x = anchor.left
        transformOrigin = TransformOrigin(0f, 1f)
        if (layoutDirection == LayoutDirection.Rtl) {
            x = anchor.right - popupContentSize.width
            transformOrigin = TransformOrigin(1f, 1f)
        }
        x = x.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val y = maxOf(top + gap, anchor.top - gap - popupContentSize.height)
        return IntOffset(x, y)
    }
}
