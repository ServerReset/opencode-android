package ai.opencode.core.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** The two UI skins Settings → Appearance offers. */
enum class AppSkin {
    /** OpenCode's own design system (the default). */
    OpenCode,

    /** Material 3 Expressive restyled after the Claude app's warm palette. */
    Material,
}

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
}
