package ai.opencode.feature.settings

import ai.opencode.core.sharing.SessionActivityLimit
import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.ui.OpenCodeAppTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Sessions slider driven as a person would, with the value read back from the shared store. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w800dp-h600dp-mdpi")
class LiveActivityLimitRowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theSliderWritesOffOneAndMaximum() {
        val shared = SettingsTestShared()
        var limit by mutableStateOf(SessionActivityLimit.Two)
        compose.setContent {
            OpenCodeAppTheme {
                LiveActivityLimitRow(limit = limit, onLimitChange = { next ->
                    limit = next
                    shared.set(SharedKeys.sessionActivityLimit, next)
                })
            }
        }

        fun choose(index: Int) {
            compose.onNodeWithTag("live-activity-limit")
                .performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(index.toFloat()) }
        }

        choose(0)
        assertEquals(SessionActivityLimit.Off, shared.get(SharedKeys.sessionActivityLimit))
        choose(1)
        assertEquals(SessionActivityLimit.One, shared.get(SharedKeys.sessionActivityLimit))
        choose(5)
        assertEquals(SessionActivityLimit.Maximum, shared.get(SharedKeys.sessionActivityLimit))
    }
}
