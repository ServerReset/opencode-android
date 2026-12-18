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

    fun colorScheme(isDark: Boolean): ColorScheme = if (isDark) {
        darkColorScheme(
            primary = Color(0xFFE89475),
            onPrimary = Color(0xFF4A2113),
            primaryContainer = Color(0xFF6B3421),
            onPrimaryContainer = Color(0xFFFFDBCC),
            inversePrimary = Color(0xFFD97757),
            secondary = Color(0xFFC9C5BA),
            onSecondary = Color(0xFF32312D),
            secondaryContainer = Color(0xFF3A3936),
            onSecondaryContainer = Color(0xFFE8E5DC),
            tertiary = Color(0xFFD8C29A),
            onTertiary = Color(0xFF3B2F1A),
            tertiaryContainer = Color(0xFF54452B),
            onTertiaryContainer = Color(0xFFF5E5C8),
            background = Color(0xFF262624),
            onBackground = Color(0xFFF5F4EF),
            surface = Color(0xFF262624),
            onSurface = Color(0xFFF5F4EF),
            surfaceVariant = Color(0xFF3A3936),
            onSurfaceVariant = Color(0xFFC9C5BA),
            surfaceTint = Color(0xFFE89475),
            inverseSurface = Color(0xFFF5F4EF),
            inverseOnSurface = Color(0xFF31302D),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            outline = Color(0xFF8C887D),
            outlineVariant = Color(0xFF4A4844),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFF3E3D3A),
            surfaceDim = Color(0xFF262624),
            surfaceContainerLowest = Color(0xFF1F1E1D),
            surfaceContainerLow = Color(0xFF2E2D2B),
            surfaceContainer = Color(0xFF32312E),
            surfaceContainerHigh = Color(0xFF3A3936),
            surfaceContainerHighest = Color(0xFF45443F),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFD97757),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFF6E3DA),
            onPrimaryContainer = Color(0xFF3B1B10),
            inversePrimary = Color(0xFF8C4B33),
            secondary = Color(0xFF6B6A64),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFF0EEE6),
            onSecondaryContainer = Color(0xFF3D3C38),
            tertiary = Color(0xFF7A6A52),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFF1E6D4),
            onTertiaryContainer = Color(0xFF332A1B),
            background = Color(0xFFFAF9F5),
            onBackground = Color(0xFF1F1E1D),
            surface = Color(0xFFFAF9F5),
            onSurface = Color(0xFF1F1E1D),
            surfaceVariant = Color(0xFFF0EEE6),
            onSurfaceVariant = Color(0xFF6B6A64),
            surfaceTint = Color(0xFFD97757),
            inverseSurface = Color(0xFF31302D),
            inverseOnSurface = Color(0xFFF5F4EF),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            outline = Color(0xFF9A978E),
            outlineVariant = Color(0xFFE5E2DA),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFFFFFFFF),
            surfaceDim = Color(0xFFDDDBD3),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF6F4EE),
            surfaceContainer = Color(0xFFF0EEE6),
            surfaceContainerHigh = Color(0xFFEAE8E0),
            surfaceContainerHighest = Color(0xFFE4E2DA),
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
