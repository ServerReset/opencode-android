package ai.opencode.feature.settings

import ai.opencode.core.sharing.SessionActivityLimit
import ai.opencode.core.ui.OpenCodeIcon
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.core.ui.SFSymbol
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Settings › Sessions › Live Activities: how many sessions may show one at once. */
@Composable
internal fun LiveActivityLimitRow(
    limit: SessionActivityLimit,
    onLimitChange: (SessionActivityLimit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCodeTheme.colors
    Column(modifier.fillMaxWidth()) {
        SettingsValueRow(stringResource(R.string.settings_sessions_live_activity_count), limit.title)
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OpenCodeIcon(SFSymbol.BoltSlashFill, contentDescription = null, tint = colors.secondaryText)
            Slider(
                value = limit.ordinal.toFloat(),
                onValueChange = { value ->
                    val next = SessionActivityLimit.sliderValues[value.roundToInt()]
                    if (next != limit) onLimitChange(next)
                },
                valueRange = 0f..(SessionActivityLimit.sliderValues.size - 1).toFloat(),
                steps = SessionActivityLimit.sliderValues.size - 2,
                colors = SliderDefaults.colors(
                    thumbColor = colors.selection,
                    activeTrackColor = colors.selection,
                    activeTickColor = colors.onSelection.copy(alpha = 0.6f),
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    inactiveTickColor = colors.secondaryText.copy(alpha = 0.6f),
                ),
                modifier = Modifier.weight(1f).testTag("live-activity-limit"),
            )
            OpenCodeIcon(SFSymbol.BoltFill, contentDescription = null, tint = colors.secondaryText)
        }
    }
}
