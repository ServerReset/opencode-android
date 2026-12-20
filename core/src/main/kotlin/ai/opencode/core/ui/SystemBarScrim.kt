package ai.opencode.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The standard system-bar scrim: a progressive fade behind the status bar and the gesture
 * bar, strongest at the very edges and dissolving inward, so text scrolls behind it and
 * under it without a hard cut. Non-interactive; place it above scrolling content.
 */
@Composable
fun SystemBarScrims(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
) {
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fade = 56.dp
    Box(modifier.fillMaxSize()) {
        if (topInset > 0.dp) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topInset + fade)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                color.copy(alpha = 0.95f),
                                color.copy(alpha = 0.55f),
                                color.copy(alpha = 0f),
                            ),
                        ),
                    ),
            )
        }
        if (bottomInset > 0.dp) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomInset + fade)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                color.copy(alpha = 0f),
                                color.copy(alpha = 0.55f),
                                color.copy(alpha = 0.95f),
                            ),
                        ),
                    ),
            )
        }
    }
}
