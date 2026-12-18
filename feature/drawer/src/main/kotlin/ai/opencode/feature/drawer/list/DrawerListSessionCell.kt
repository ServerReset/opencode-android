package ai.opencode.feature.drawer.list

import ai.opencode.core.R as CoreR
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.haptics.Haptic
import ai.opencode.core.haptics.HapticsClient
import ai.opencode.core.motion.MotionRole
import ai.opencode.core.motion.MotionPhase
import ai.opencode.core.ui.AccessibilityFocusRequest
import ai.opencode.core.ui.AppSkin
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import ai.opencode.core.ui.accessibilityFocusRequest
import ai.opencode.core.ui.rememberAppSkin
import ai.opencode.feature.drawer.HomeFeature.State.Indicator
import ai.opencode.feature.drawer.R
import ai.opencode.feature.drawer.motion.DrawerTimeReveal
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
    if (rememberAppSkin() == AppSkin.Material) {
        MaterialDrawerListSessionCell(row, actions, reveal, pinDrag, listCoordinates, modifier, returnFocus)
        return
    }
    val colors = OpenCodeTheme.colors
    val density = LocalDensity.current
    val hold = remember(row.session.id) { DrawerRowHoldState() }
    val currentActions by rememberUpdatedState(actions)
    val key = remember(row.session.id) { DrawerPinDrag.ItemKey.Row(row.session.id) }
    val rowCoordinates = remember(row.session.id) { arrayOfNulls<LayoutCoordinates>(1) }
    val selectedText = stringResource(R.string.drawer_row_selected)
    val notSelectedText = stringResource(R.string.drawer_row_not_selected)
    val selectLabel = stringResource(R.string.drawer_row_select_action)
    val pinLabel = if (row.isPinnedSection) stringResource(R.string.drawer_unpin) else stringResource(R.string.drawer_pin)
    val readLabel = if (row.unread) stringResource(R.string.drawer_mark_as_read) else stringResource(R.string.drawer_mark_as_unread)
    val muteLabel = if (row.muted) stringResource(R.string.drawer_unmute) else stringResource(R.string.drawer_mute)
    val hideLabel = if (row.hidden) stringResource(R.string.drawer_unhide) else stringResource(R.string.drawer_hide)
    val deleteLabel = stringResource(CoreR.string.common_delete)
    val moveUpLabel = stringResource(R.string.drawer_move_up)
    val moveDownLabel = stringResource(R.string.drawer_move_down)
    val closeLabel = stringResource(CoreR.string.common_close)
    val closes = row.closable && row.checked == null
    val closeInset = if (closes) 25.dp else 0.dp
    val rail = if (row.grouped) projectGroupTint(row.project, colors.isDark).copy(alpha = 0.8f) else null

    // A row leaving the list mid-drag or mid-landing ends it.
    DisposableEffect(row.session.id) {
        onDispose { currentActions.dismantled() }
    }

    val failed = row.unsent == DrawerListRow.Unsent.Failed
    val hasStatus = row.indicator != Indicator.none || failed
    val emphasis = DrawerRowEmphasis.of(selected = row.selected, muted = row.muted, hasIndicator = hasStatus)
    val weight = emphasis.weight(DrawerTunables.unreadWeight, DrawerTunables.readWeight)
    // While the drawer selects, the chosen rows' tint stands in for the open session's mark.
    val selection = if (row.selected && row.checked == null) DrawerTunables.selection else null
    val checkedTint = checkedRowTint()
    val checkedTintAlpha = rememberCheckedTintAlpha(row.checked == true)
    val onTint = selection == DrawerSelectionStyle.Tint
    val titleColor = when {
        onTint -> Color.White
        row.muted -> colors.secondaryText
        emphasis == DrawerRowEmphasis.Active && DrawerTunables.unreadTone != DrawerTone.Primary -> DrawerTunables.unreadTone.color
        else -> colors.text.copy(alpha = colors.text.alpha * emphasis.opacity(row.increasedContrast, DrawerTunables.readOpacity))
    }
    val titleStyle = DrawerListFonts.font(DrawerTunables.rowFont.font, weight)

    // The dot and the ring arrive on `MotionRole.MicroIn` and leave on its exit, cross-fading under
    // Reduce Motion, for the same session; another row's arrives in place.
    val previousID = remember { arrayOf(row.session.id) }
    val animateStatus = previousID[0] == row.session.id
    previousID[0] = row.session.id
    val statusPhase = if (hasStatus) MotionPhase.Enter else MotionPhase.Exit
    val statusSpec = if (animateStatus) MotionRole.MicroIn.animation<Float>(statusPhase, row.reducedMotion) else snap()
    val ringAlpha by animateFloatAsState(if (row.indicator == Indicator.running) 1f else 0f, statusSpec, label = "ring")
    val dotAlpha by animateFloatAsState(
        if (row.indicator == Indicator.attention || row.indicator == Indicator.unread) 1f else 0f,
        statusSpec,
        label = "dot",
    )
    val failedAlpha by animateFloatAsState(if (failed) 1f else 0f, statusSpec, label = "failed")
    // The title makes room for the status on the indicator's own spring.
    val statusInset by animateDpAsState(
        if (!hasStatus && row.serverLabel == null) 0.dp else DrawerListSessionCell.indicatorSize + DrawerTunables.statusGap,
        if (animateStatus && !row.reducedMotion) MotionRole.MicroIn.animation() else snap(),
        label = "status-inset",
    )

    // The card-edge fade: on with the first dp of slide, reaching full strength on `MotionRole.Swap`.
    val masking by remember(row.reducedMotion) { derivedStateOf { DrawerRevealFade.masks(row.reducedMotion, reveal.offset) } }
    val veil = remember { Animatable(1f) }
    LaunchedEffect(masking) {
        if (masking) {
            veil.snapTo(1f)
            veil.animateTo(0f, MotionRole.Swap.animation())
        } else {
            veil.snapTo(0f)
        }
    }

    val held = hold.isDragActive || row.isLifted
    val raisedSurface = if (colors.isDark) MaterialTheme.colorScheme.surfaceContainerHigh else colors.canvas
    // The raised surface leaves on swap's exit once a hold lets go, and a dropped row puts its
    // surface down the same way, shadowless.
    val surface = remember { Animatable(0f) }
    val wasLifted = remember { booleanArrayOf(false) }
    var landingSurface by remember { mutableStateOf(false) }
    if (row.isLifted) wasLifted[0] = true
    LaunchedEffect(held) {
        if (held) {
            landingSurface = false
            surface.snapTo(1f)
            return@LaunchedEffect
        }
        val landed = wasLifted[0]
        wasLifted[0] = false
        landingSurface = landed
        surface.animateTo(0f, MotionRole.Swap.animation(MotionPhase.Exit))
        landingSurface = false
    }
    val cornerRadius = DrawerMetrics.rowCornerRadius
    val rowEdge = DrawerMetrics.rowEdge
    val rowGap = DrawerTunables.rowGap

    Box(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = pinDrag.translation(key) * density.density
                alpha = pinDrag.alpha(key)
                // The dragged row grows as it lifts.
                val grow = if (row.isLifted) DrawerLiftedRowView.apply(pinDrag.liftProgress).scale else 1f
                scaleX = grow
                scaleY = grow
                compositingStrategy = if (masking) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                drawContent()
                if (!masking) return@drawWithContent
                val (solidEnd, rampEnd) = DrawerRevealFade.stops(
                    rowMaxX = size.width - rowEdge.toPx(),
                    offset = reveal.offset * density.density,
                    fade = max(DrawerTunables.titleFade.toPx(), 0.5.dp.toPx()),
                    ramp = DrawerTunables.revealFadeRamp.toPx(),
                )
                val strength = veil.value.coerceIn(0f, 1f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black,
                        (solidEnd / rampEnd).coerceIn(0f, 1f) to Color.Black,
                        1f to Color.Black.copy(alpha = strength),
                        startX = 0f,
                        endX = rampEnd,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            .drawBehind {
                if (rail == null) return@drawBehind
                drawRect(
                    rail,
                    topLeft = Offset(DrawerListSessionCell.railStart.toPx(), 0f),
                    size = Size(DrawerListSessionCell.railWidth.toPx(), size.height),
                )
            }
            .padding(
                start = if (row.grouped) DrawerListSessionCell.groupedRowEdge else rowEdge,
                end = rowEdge,
                top = rowGap / 2,
                bottom = rowGap / 2,
            ),
    ) {
        // The row's frame: the touch surface and what TalkBack reads, over the slide.
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = DrawerMetrics.rowHeight)
                // The held row's shadow, always in the chain (only its elevation changes), so the
                // hold that raises it mid-gesture never changes the modifiers around the touch handler.
                // A lifted row casts its own tunable shadow instead (`drawLiftedRowSurface`).
                .graphicsLayer {
                    shadowElevation = if (row.isLifted || landingSurface) 0f else 8.dp.toPx() * surface.value
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
                    clip = false
                }
                .onGloballyPositioned { rowCoordinates[0] = it }
                .drawBehind {
                    val tintAlpha = checkedTintAlpha()
                    if (tintAlpha > 0f) drawRoundRect(checkedTint.copy(alpha = checkedTint.alpha * tintAlpha), cornerRadius = CornerRadius(cornerRadius.toPx()))
                    when {
                        row.isLifted -> drawLiftedRowSurface(raisedSurface, cornerRadius.toPx(), DrawerLiftedRowView.apply(pinDrag.liftProgress))
                        surface.value > 0f -> drawRoundRect(
                            raisedSurface.copy(alpha = raisedSurface.alpha * surface.value.coerceIn(0f, 1f)),
                            cornerRadius = CornerRadius(cornerRadius.toPx()),
                        )
                    }
                }
                .drawerRowInteraction(
                    interaction = DrawerRowInteraction(
                        sessionID = row.session.id,
                        reorderable = row.unsent == null && row.draggable,
                        holdable = row.unsent == null && !row.remote,
                        isPinnedSection = row.isPinnedSection,
                        select = { currentActions.select() },
                        pressed = { currentActions.pressed() },
                        held = { currentActions.held() },
                        isListMoving = { currentActions.isListMoving() },
                        beginDrag = { currentActions.beginDrag(it.y) },
                        moveDrag = { point, time -> currentActions.moveDrag(point.y, time) },
                        endDrag = { point, cancelled -> currentActions.endDrag(point.x, point.y, cancelled) },
                        lifted = { currentActions.lifted(it) },
                    ),
                    hold = hold,
                    list = listCoordinates,
                    row = { rowCoordinates[0] },
                )
                // Ahead of the clearing below, which would drop its marker.
                .accessibilityFocusRequest(returnFocus)
                .clearAndSetSemantics {
                    testTag = "drawer-session-row-${row.session.id}"
                    contentDescription = row.session.title
                    // `selected` would make the row checkable, and TalkBack would offer "double-tap
                    // to toggle" on a row that opens. While the drawer selects, the words say
                    // whether the row is chosen.
                    val chosen = when (row.checked) {
                        true -> selectedText
                        false -> notSelectedText
                        null -> if (row.selected) selectedText else null
                    }
                    stateDescription = listOfNotNull(chosen, row.accessibilityValue.ifEmpty { null }).joinToString(", ")
                    role = Role.Button
                    onClick { currentActions.select(); true }
                    if (row.checked == null && row.unsent == null && !row.remote) onLongClick(selectLabel) { currentActions.held(); true }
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
        ) {
            // The slide: everything the time reveal moves (by layer translation only).
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = if (row.reducedMotion) 0f else reveal.offset * density.density
                    },
            ) {
                SelectionMark(selection, cornerRadius)
                RevealedTime(row.time, reducedMotion = row.reducedMotion, progress = { reveal.progress })
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = DrawerMetrics.rowHeight)
                    .graphicsLayer {
                        translationX = if (row.reducedMotion) 0f else reveal.offset * density.density
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = DrawerMetrics.textInset, end = DrawerMetrics.trailingInset + closeInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The check takes the project tile's place while the drawer selects.
                    val side = DrawerListProjectTile.side(DrawerTunables.projectIconSize, density.fontScale)
                    SelectionLead(
                        checked = row.checked,
                        restWidth = if (row.project != null) side + DrawerTunables.projectIconGap else 0.dp,
                        selectWidth = side + DrawerTunables.projectIconGap,
                        checkSize = 20.dp,
                    ) {
                        if (row.project != null) {
                            DrawerListProjectTile(
                                project = row.project,
                                server = row.server,
                                muted = row.muted,
                                side = side,
                                increasedContrast = row.increasedContrast,
                                reducedMotion = row.reducedMotion,
                            )
                        }
                    }
                    DrawerListTitleView(
                        text = row.session.title,
                        style = titleStyle,
                        color = titleColor,
                        fade = DrawerTunables.titleFade,
                        time = row.time,
                        reducedMotion = row.reducedMotion,
                        modifier = Modifier.weight(1f).padding(end = if (row.serverLabel == null) statusInset.coerceAtLeast(0.dp) else 8.dp),
                        revealProgress = { reveal.progress },
                    )
                    row.serverLabel?.let { DrawerListServerLabel(it, Modifier.padding(end = statusInset.coerceAtLeast(0.dp))) }
                }
                // The status, at the trailing end of the title's line.
                Box(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = DrawerMetrics.trailingInset + closeInset)
                        .size(DrawerListSessionCell.indicatorSize),
                    contentAlignment = Alignment.Center,
                ) {
                    DrawerListActivityRing(
                        isSpinning = row.indicator == Indicator.running && !row.reducedMotion,
                        opaqueTail = row.increasedContrast,
                        modifier = Modifier.size(14.dp).graphicsLayer { alpha = ringAlpha },
                    )
                    OpenCodeIcon(
                        SFSymbol.CircleFill,
                        contentDescription = null,
                        size = (11 * density.fontScale).dp,
                        tint = if (row.indicator == Indicator.attention) colors.warning else colors.signal,
                        modifier = Modifier.graphicsLayer { alpha = dotAlpha },
                    )
                    OpenCodeIcon(
                        "exclamationmark.circle.fill",
                        contentDescription = null,
                        size = (15 * density.fontScale).dp,
                        tint = colors.danger,
                        modifier = Modifier.graphicsLayer { alpha = failedAlpha },
                    )
                }
                if (closes) {
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .size(DrawerMetrics.rowHeight)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius))
                            .clickable { currentActions.close() }
                            .padding(end = 9.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        OpenCodeIcon(SFSymbol.Xmark, contentDescription = null, size = 16.dp, tint = colors.tertiaryText)
                    }
                }
            }
        }
    }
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
    val hideLabel = if (row.hidden) stringResource(R.string.drawer_unhide) else stringResource(R.string.drawer_hide)
    val deleteLabel = stringResource(CoreR.string.common_delete)
    val moveUpLabel = stringResource(R.string.drawer_move_up)
    val moveDownLabel = stringResource(R.string.drawer_move_down)
    val closeLabel = stringResource(CoreR.string.common_close)
    val closes = row.closable && row.checked == null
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
        else -> colors.drawerCanvas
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
                    // The drawer's pan slides the row to uncover the time, as the custom cell does;
                    // the touch surface keeps its place.
                    .graphicsLayer {
                        translationX = if (row.reducedMotion) 0f else reveal.offset * density.density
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
    when {
        failed -> OpenCodeIcon("exclamationmark.circle.fill", contentDescription = null, size = 18.dp, tint = colors.danger)
        indicator == Indicator.running -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        indicator == Indicator.attention -> Box(Modifier.size(10.dp).background(colors.warning, CircleShape))
        indicator == Indicator.unread -> Box(Modifier.size(10.dp).background(colors.signal, CircleShape))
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
 * [DrawerTimeReveal.SPACING] before the row (mirrored in RTL). Under reduce motion the title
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
                    val spacing = DrawerTimeReveal.SPACING.dp.roundToPx()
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
