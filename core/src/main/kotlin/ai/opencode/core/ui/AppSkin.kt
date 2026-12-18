package ai.opencode.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/** The two UI skins Settings → Appearance offers. */
enum class AppSkin {
    /** OpenCode's own design system (the default). */
    OpenCode,

    /** Material 3 Expressive restyled after the Claude app's warm palette. */
    Material,
}

/**
 * The shape shared controls (buttons, fields, chips) draw with: the expressive pill under the
 * Material skin, the desktop's small radius otherwise.
 */
@Composable
fun openCodeControlShape(): Shape =
    if (rememberAppSkin() == AppSkin.Material) CircleShape else OpenCodeShape.control

/** The shape cards and grouped rows draw with, matching the active skin. */
@Composable
fun openCodeCardShape(): Shape =
    if (rememberAppSkin() == AppSkin.Material) MaterialSkin.shapes.large else OpenCodeShape.card

/**
 * The Claude-like Material 3 Expressive palette: warm cream and clay in light, charcoal and clay
 * in dark. Used as the Material color scheme when [AppSkin.Material] is chosen.
 */
object MaterialSkin {
    private val Clay = Color(0xFFD97757)
    private val Cream = Color(0xFFFAF9F5)
    private val Ink = Color(0xFF1F1E1D)

    fun colorScheme(isDark: Boolean): ColorScheme = if (isDark) {        darkColorScheme(
            primary = Clay,
            onPrimary = Ink,
            primaryContainer = Color(0xFF4A2F26),
            onPrimaryContainer = Color(0xFFF5E1D8),
            secondaryContainer = Color(0xFF3A3936),
            onSecondaryContainer = Color(0xFFE8E5DC),
            background = Color(0xFF262624),
            onBackground = Color(0xFFF5F4EF),
            surface = Color(0xFF30302E),
            onSurface = Color(0xFFF5F4EF),
            surfaceVariant = Color(0xFF3A3936),
            onSurfaceVariant = Color(0xFFC9C5BA),
            outline = Color(0xFF8C887D),
            outlineVariant = Color(0xFF4A4844),
        )
    } else {
        lightColorScheme(
            primary = Clay,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF6E3DA),
            onPrimaryContainer = Color(0xFF3B1B10),
            secondaryContainer = Color(0xFFF0EEE6),
            onSecondaryContainer = Color(0xFF3D3C38),
            background = Cream,
            onBackground = Ink,
            surface = Color(0xFFFFFFFF),
            onSurface = Ink,
            surfaceVariant = Color(0xFFF0EEE6),
            onSurfaceVariant = Color(0xFF6B6A64),
            outline = Color(0xFF9A978E),
            outlineVariant = Color(0xFFE5E2DA),
        )
    }

    /** The expressive type scale: Material's own roles, larger and rounder than the desktop's. */
    val typography: Typography = Typography()

    /** The expressive shape scale: soft, large radii rather than the desktop's small ones. */
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(34.dp),
    )

    /** The OpenCode semantic roles re-tinted to the skin's palette. */
    fun colors(base: OpenCodeColors, isDark: Boolean): OpenCodeColors = base.copy(
        canvas = if (isDark) Color(0xFF262624) else Cream,
        groupedCanvas = if (isDark) Color(0xFF2E2D2B) else Color(0xFFF5F3ED),
        groupedCard = if (isDark) Color(0xFF30302E) else Color(0xFFFFFFFF),
        text = if (isDark) Color(0xFFF5F4EF) else Ink,
        strongText = if (isDark) Color(0xFFFFFFFF) else Color(0xFF121211),
        secondaryText = if (isDark) Color(0xFFC9C5BA) else Color(0xFF6B6A64),
        tertiaryText = if (isDark) Color(0xFF8C887D) else Color(0xFF9A978E),
        border = if (isDark) Color(0xFF4A4844) else Color(0xFFE5E2DA),
        accent = Clay,
        sendButtonBackground = Clay,
        sendButtonForeground = Color.White,
    )
}
