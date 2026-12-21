package ai.opencode.feature.drawer.list

import ai.opencode.core.R as CoreR
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.haptics.Haptic
import ai.opencode.core.haptics.HapticsClient
import ai.opencode.core.motion.MotionRole
import ai.opencode.core.motion.MotionPhase
import ai.opencode.core.ui.AccessibilityFocusRequest
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.accessibilityFocusRequest
import ai.opencode.feature.drawer.HomeFeature.State.Indicator
import ai.opencode.feature.drawer.R
import ai.opencode.feature.drawer.style.DrawerMetrics
import ai.opencode.feature.drawer.style.DrawerRowEmphasis
import ai.opencode.feature.drawer.style.DrawerSelectionStyle
import ai.opencode.feature.drawer.style.DrawerTone
import ai.opencode.feature.drawer.style.DrawerTunables
import ai.opencode.feature.drawer.style.drawerCanvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * A drawer session row. The project tile, the fading title, the status (the Working ring or a dot),
 * the selected highlight and the time the reveal slides in all live in the slide, which the time
 * reveal moves; the touch surface ([drawerRowInteraction]: tap, hold to select, lift to pin or
 * reorder) stays put over the row.
 *
 * Per-frame values (the reveal's offset and progress, the pin drag's translation, the card-edge
 * fade) are read in layer and draw blocks only, so neither a reveal nor a drag recomposes a row.
 * A row recomposes only when its [DrawerListRow] changes; the list keeps unchanged rows'
 * instances so they skip.
 */

/** What a session row does, as closures: the row never holds a store. */
class DrawerListRowActions(
    val select: () -> Unit,
    val pressed: () -> Unit,
    /** The hold: the row joins or leaves the selection ([DrawerSelection]). */
    val held: () -> Unit,
    /** The list is scrolling or flinging: a finger on it isn't a press. */
    val isListMoving: () -> Boolean,
    /** The held finger moved: start the pin drag at this list `y` (dp). */
    val beginDrag: (fingerY: Float) -> Unit,
    val moveDrag: (fingerY: Float, uptimeMillis: Long) -> Unit,
    /** The finger lifted at this list point (dp); [cancelled] when its stream was taken away. */
    val endDrag: (fingerX: Float, fingerY: Float, cancelled: Boolean) -> Unit,
    /** The row left the list mid-drag. */
    val dismantled: () -> Unit,
    val lifted: (String?) -> Unit,
    val togglePin: () -> Unit,
    val toggleRead: () -> Unit,
    val toggleMute: () -> Unit,
    val toggleHidden: () -> Unit,
    val delete: () -> Unit,
    val movePinUp: () -> Unit,
    val movePinDown: () -> Unit,
    /** Session List Options: the row leaves Open. */
    val close: () -> Unit,
)

/** The time reveal as the rows read it: the list springs it back from where it is on release. */
interface DrawerListRevealValues {
    val offset: Float
    val progress: Float
}

object DrawerListSessionCell {
    /** The status slot (ring or dot). */
    val indicatorSize: Dp = 18.dp

    /** Session List Options: where a project's rail starts, from the list's edge, and its width. */
    val railStart: Dp = 27.dp
    val railWidth: Dp = 2.dp

    /** Session List Options: from the list's edge to a row under a project. */
    val groupedRowEdge: Dp = 35.dp
}

@Composable
fun DrawerListSessionCell(
    row: DrawerListRow,
    actions: DrawerListRowActions,
    reveal: DrawerListRevealValues,
    pinDrag: DrawerPinDrag,
    listCoordinates: () -> LayoutCoordinates?,
    modifier: Modifier = Modifier,
    returnFocus: AccessibilityFocusRequest? = null,
) {
    MaterialDrawerListSessionCell(row, actions, reveal, pinDrag, listCoordinates, modifier, returnFocus)
}

/**
 * The Material skin's session row: a Material 3 [ListItem] with the project tile (or the selection
 * check) leading, the title as its headline, the project, server and status as supporting text,
 * and the status trailing. A tap opens the session (or toggles it while the drawer selects), a
 * hold chooses it, and a sideways swipe reveals the session's time - the drawer's own pan drives
 * that reveal, and [SwipeToDismissBox] gives the row the same time for a swipe it owns. The
 * OpenCode semantics (TalkBack actions, state, tag) carry over. A row that can move shows a
 * trailing grip that drives the list's own [DrawerPinDrag], and the row rides the drag's
 * translations like the custom cell.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MaterialDrawerListSessionCell(
    row: DrawerListRow,
    actions: DrawerListRowActions,
    reveal: DrawerListRevealValues,
    pinDrag: DrawerPinDrag,
    listCoordinates: () -> LayoutCoordinates?,
    modifier: Modifier,
    returnFocus: AccessibilityFocusRequest?,
) {
    val colors = OpenCodeTheme.colors
    val density = LocalDensity.current
    val currentActions by rememberUpdatedState(actions)
    val haptics = remember { dependency(HapticsClient) }
    val selectedText = stringResource(R.string.drawer_row_selected)
    val notSelectedText = stringResource(R.string.drawer_row_not_selected)
    val selectLabel = stringResource(R.string.drawer_row_select_action)
    val pinLabel = if (row.isPinnedSection) stringResource(R.string.drawer_unpin) else stringResource(R.string.drawer_pin)
    val readLabel = if (row.unread) stringResource(R.string.drawer_mark_as_read) else stringResource(R.string.drawer_mark_as_unread)
    val muteLabel = if (row.muted) stringResource(R.string.drawer_unmute) else stringResource(R.string.drawer_mute)
    val unhideLabel = stringResource(R.string.drawer_unhide)
    val deleteLabel = stringResource(CoreR.string.common_delete)
    val moveUpLabel = stringResource(R.string.drawer_move_up)
    val moveDownLabel = stringResource(R.string.drawer_move_down)
    val closeLabel = stringResource(CoreR.string.common_close)
    val closes = row.closable && row.checked == null
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dragKey = remember(row.session.id) { DrawerPinDrag.ItemKey.Row(row.session.id) }
    // The same condition the custom cell drags under (DrawerRowInteraction.reorderable).
    val reorderable = row.unsent == null && row.draggable

    // A row leaving the list mid-drag or mid-landing ends it.
    DisposableEffect(row.session.id) {
        onDispose { currentActions.dismantled() }
    }
    val failed = row.unsent == DrawerListRow.Unsent.Failed
    val holdable = row.checked == null && row.unsent == null && !row.remote
    val check = row.checked
    val project = row.project
    val statusText = when {
        failed -> stringResource(R.string.drawer_row_unsent_failed_state)
        row.unsent == DrawerListRow.Unsent.Sending -> stringResource(R.string.drawer_row_unsent_sending_state)
        row.indicator == Indicator.attention -> stringResource(R.string.drawer_row_needs_input_state)
        row.indicator == Indicator.running -> stringResource(R.string.drawer_row_working_state)
        row.indicator == Indicator.unread -> stringResource(R.string.drawer_row_unread_state)
        else -> null
    }
    val supporting = listOfNotNull(
        project?.name?.takeIf { it.isNotBlank() },
        row.serverLabel,
        statusText,
    ).joinToString(" · ")
    val checkedTint = checkedRowTint()
    // Opaque like the drawer behind it, so the revealed time shows only in the opened gutter.
    val container = when {
        check == true -> checkedTint.compositeOver(colors.drawerCanvas)
        check == null && row.selected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val leading: (@Composable () -> Unit)? = when {
        check != null -> ({ SelectionCheck(check, size = 20.dp) })
        project != null -> ({
            DrawerListProjectTile(
                project = project,
                server = row.server,
                muted = row.muted,
                side = DrawerListProjectTile.side(DrawerTunables.projectIconSize, density.fontScale),
                increasedContrast = row.increasedContrast,
                reducedMotion = row.reducedMotion,
            )
        })
        else -> null
    }
    val trailing: (@Composable () -> Unit)? = if (row.indicator == Indicator.none && !failed && !closes && !reorderable) {
        null
    } else {
        {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaterialSessionStatus(indicator = row.indicator, failed = failed)
                if (closes) {
                    IconButton(onClick = { currentActions.close() }) {
                        OpenCodeIcon(SFSymbol.Xmark, contentDescription = null, size = 18.dp, tint = colors.tertiaryText)
                    }
                }
                if (reorderable) {
                    MaterialReorderHandle(row.session.id, currentActions, listCoordinates)
                }
            }
        }
    }
    key(row.session.id) {
        @Suppress("DEPRECATION") // M3 1.5 deprecates the veto callback; this row never settles dismissed.
        val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { false })
        SwipeToDismissBox(
            state = dismissState,
            backgroundContent = {
                Text(
                    row.time,
                    style = DrawerListFonts.monospacedDigits(MaterialTheme.typography.labelMedium),
                    color = colors.secondaryText,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .fillMaxWidth()
                        .graphicsLayer {
                            // The drawer's pan and the row's own swipe light the same time.
                            alpha = max(reveal.progress, swipeRevealFraction(dismissState, size.width)).coerceIn(0f, 1f)
                        }
                        .padding(horizontal = 16.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            enableDismissFromEndToStart = false,
            onDismiss = {},
        ) {
            ListItem(
                headlineContent = {
                    Text(row.session.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = supporting.takeIf { it.isNotEmpty() }?.let { text ->
                    { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                },
                leadingContent = leading,
                trailingContent = trailing,
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(20.dp))
                    // The drawer's pan slides the row to uncover the time, as the custom cell does;
                    // the touch surface keeps its place.
                    .graphicsLayer {
                        translationX = if (row.reducedMotion) 0f else (if (rtl) -1f else 1f) * reveal.offset * density.density
                    }
                    // The pin drag moves this row (and makes the rows around it room) in the list's
                    // own coordinates, read in the layer only like the custom cell.
                    .graphicsLayer {
                        translationY = pinDrag.translation(dragKey) * density.density
                        alpha = pinDrag.alpha(dragKey)
                        val grow = if (row.isLifted) DrawerLiftedRowView.apply(pinDrag.liftProgress).scale else 1f
                        scaleX = grow
                        scaleY = grow
                    }
                    .combinedClickable(
                        onClick = { currentActions.select() },
                        onLongClick = if (holdable) {
                            {
                                haptics.play(Haptic.tap)
                                currentActions.held()
                            }
                        } else {
                            null
                        },
                    )
                    .accessibilityFocusRequest(returnFocus)
                    .clearAndSetSemantics {
                        testTag = "drawer-session-row-${row.session.id}"
                        contentDescription = row.session.title
                        val chosen = when (check) {
                            true -> selectedText
                            false -> notSelectedText
                            null -> if (row.selected) selectedText else null
                        }
                        stateDescription = listOfNotNull(chosen, row.accessibilityValue.ifEmpty { null }).joinToString(", ")
                        role = Role.Button
                        onClick { currentActions.select(); true }
                        if (holdable) onLongClick(selectLabel) { currentActions.held(); true }
                        customActions = buildList {
                            if (row.unsent == null && !row.remote) {
                                add(CustomAccessibilityAction(pinLabel) { currentActions.togglePin(); true })
                                add(CustomAccessibilityAction(readLabel) { currentActions.toggleRead(); true })
                                add(CustomAccessibilityAction(muteLabel) { currentActions.toggleMute(); true })
                                add(CustomAccessibilityAction(hideLabel) { currentActions.toggleHidden(); true })
                            }
                            if (row.closable) add(CustomAccessibilityAction(closeLabel) { currentActions.close(); true })
                            if (!row.remote) add(CustomAccessibilityAction(deleteLabel) { currentActions.delete(); true })
                            if (row.isPinnedSection && !row.remote) {
                                add(CustomAccessibilityAction(moveUpLabel) { currentActions.movePinUp(); true })
                                add(CustomAccessibilityAction(moveDownLabel) { currentActions.movePinDown(); true })
                            }
                        }
                    },
                colors = ListItemDefaults.colors(
                    containerColor = container,
                    headlineColor = if (row.muted) colors.secondaryText else colors.text,
                    supportingColor = colors.secondaryText,
                ),
            )
        }
    }
}

/** The Material skin's row status: unread and attention dots, the running spinner, the failed mark. */
@Composable
private fun MaterialSessionStatus(indicator: Indicator, failed: Boolean) {
    val colors = OpenCodeTheme.colors
    if (!failed && indicator == Indicator.none) {
        return
    }
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        when {
            failed -> OpenCodeIcon("exclamationmark.circle.fill", contentDescription = null, size = 18.dp, tint = colors.danger)
            indicator == Indicator.running -> CircularProgressIndicator(
                Modifier.size(18.dp),
                strokeWidth = 2.5.dp,
                trackColor = MaterialTheme.colorScheme.secondaryContainer,
            )
            indicator == Indicator.attention -> Box(Modifier.size(8.dp).background(colors.warning, CircleShape))
            indicator == Indicator.unread -> Box(Modifier.size(8.dp).background(colors.signal, CircleShape))
        }
    }
}

/**
 * The Material row's grip: it feeds the list's own [DrawerPinDrag] through the row's actions - the
 * same begin, move and end the custom cell's hold calls - with the finger in the list's
 * coordinates, so a drag from it pins, unpins and reorders exactly as the custom drag does. The
 * grip is a touch affordance: the row's semantics (cleared and set by the cell) stay the one
 * TalkBack node, and a tap on it still opens the session through the row's click.
 */
@Composable
private fun MaterialReorderHandle(
    sessionID: String,
    actions: DrawerListRowActions,
    list: () -> LayoutCoordinates?,
) {
    val currentActions by rememberUpdatedState(actions)
    val coordinates = remember(sessionID) { arrayOfNulls<LayoutCoordinates>(1) }
    Box(
        modifier = Modifier
            .size(48.dp)
            .onGloballyPositioned { coordinates[0] = it }
            .pointerInput(sessionID) {
                fun toList(position: Offset): Offset {
                    val listCoordinates = list()
                    val handleCoordinates = coordinates[0]
                    val inList = if (listCoordinates != null && handleCoordinates != null &&
                        listCoordinates.isAttached && handleCoordinates.isAttached
                    ) {
                        listCoordinates.localPositionOf(handleCoordinates, position)
                    } else {
                        position
                    }
                    return Offset(inList.x / density, inList.y / density)
                }
                var last = Offset.Zero
                detectDragGestures(
                    onDragStart = { start ->
                        last = start
                        currentActions.beginDrag(toList(start).y)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        last = change.position
                        currentActions.moveDrag(toList(change.position).y, change.uptimeMillis)
                    },
                    onDragEnd = {
                        val end = toList(last)
                        currentActions.endDrag(end.x, end.y, false)
                    },
                    onDragCancel = {
                        val end = toList(last)
                        currentActions.endDrag(end.x, end.y, true)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        OpenCodeIcon(SFSymbol.Line3Horizontal, contentDescription = null, size = 18.dp, tint = OpenCodeTheme.colors.tertiaryText)
    }
}

/** The selected row's mark: the shipped fill, the accent behind it, an outline, or a bar at its leading edge. */
@Composable
private fun SelectionMark(selection: DrawerSelectionStyle?, cornerRadius: Dp) {
    if (selection == null) return
    val colors = OpenCodeTheme.colors
    val indicator = MaterialTheme.colorScheme.secondaryContainer
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val radius = CornerRadius(cornerRadius.toPx())
                when (selection) {
                    // The desktop sidebar's active row: a faint pressed overlay
                    // (`--v2-overlay-simple-overlay-pressed`) in the row's small radius.
                    DrawerSelectionStyle.Fill -> drawRoundRect(colors.text.copy(alpha = if (colors.isDark) 0.10f else 0.07f), cornerRadius = radius)
                    DrawerSelectionStyle.Tint -> drawRoundRect(colors.accent, cornerRadius = radius)
                    DrawerSelectionStyle.Outline -> {
                        val inset = 0.5.dp.toPx()
                        drawRoundRect(
                            colors.text.copy(alpha = min(DrawerTunables.selectionOpacity * 2.5f, 1f)),
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2, size.height - inset * 2),
                            cornerRadius = CornerRadius(max(cornerRadius.toPx() - inset, 0f)),
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                    DrawerSelectionStyle.Bar -> {
                        val width = 3.dp.toPx()
                        val x = if (rtl) size.width - width else 0f
                        drawRoundRect(
                            colors.accent,
                            topLeft = Offset(x, 10.dp.toPx()),
                            size = Size(width, max(0f, size.height - 20.dp.toPx())),
                            cornerRadius = CornerRadius(1.5.dp.toPx()),
                        )
                    }
                }
            },
    )
}

/**
 * The time the reveal uncovers: right-aligned in the gutter the slide opens,
 * 8 dp before the row (mirrored in RTL). Under reduce motion the title
 * cross-fades into it instead ([DrawerListTitleView]), so this stays hidden.
 */
@Composable
private fun RevealedTime(time: String, reducedMotion: Boolean, progress: () -> Float) {
    if (reducedMotion) return
    Text(
        text = time,
        style = DrawerListFonts.monospacedDigits(DrawerListFonts.font(OpenCodeTextStyles.footnote, FontWeight.Normal)),
        color = OpenCodeTheme.colors.secondaryText,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity, minHeight = 0))
                val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
                layout(constraints.minWidth, height) {
                    val spacing = 8.dp.roundToPx()
                    // `placeRelative` mirrors in RTL: the gutter is on the leading side either way.
                    placeable.placeRelative(-spacing - placeable.width, (height - placeable.height) / 2)
                }
            }
            .graphicsLayer { alpha = progress().coerceIn(0f, 1f) },
    )
}

/**
 * The card-edge fade while the time reveal slides a row under the card: the whole row fades out
 * over the last `titleFade` before its resting trailing edge (the card's edge), the ramp moving
 * onto that edge over the first `revealFadeRamp` of slide so no point of slide steps the row's
 * alpha.
 */
internal object DrawerRevealFade {
    /** A row at rest, or under Reduce Motion (the time cross-fades in place), is unmasked. */
    fun masks(reducedMotion: Boolean, offset: Float): Boolean = !reducedMotion && offset != 0f

    /** Where the mask is solid until and where its ramp to clear ends, in the row's coordinates (one unit throughout). */
    fun stops(rowMaxX: Float, offset: Float, fade: Float, ramp: Float): Pair<Float, Float> {
        val shift = fade * min(max(offset, 0f) / max(ramp, 1f), 1f)
        return (rowMaxX - shift) to max(rowMaxX + fade - shift, 1f)
    }
}

/**
 * The row swipe's reveal, 0..1, or 0 before the row is laid out: Compose calculates this layer's
 * semantics when the node attaches, before the swipe has an offset to read.
 */
internal fun swipeRevealFraction(state: SwipeToDismissBoxState, width: Float): Float =
    try { abs(state.requireOffset()) / width.coerceAtLeast(1f) } catch (_: IllegalStateException) { 0f }
