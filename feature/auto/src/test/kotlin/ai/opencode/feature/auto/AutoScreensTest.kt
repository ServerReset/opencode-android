package ai.opencode.feature.auto

import android.content.Context
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.testing.ScreenController
import androidx.car.app.testing.TestCarContext
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AutoScreensTest {
    private fun carContext(): TestCarContext =
        TestCarContext.createCarContext(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun sessionsWithoutAServerAskToConnect() {
        val screen = SessionsScreen(carContext())
        val templates = ScreenController(screen).moveToState(Lifecycle.State.RESUMED).templatesReturned
        assertTrue(templates.last() is MessageTemplate)
    }

    @Test
    fun replyScreenIsAVoiceSearch() {
        val screen = ReplyScreen(carContext(), onReply = {})
        val templates = ScreenController(screen).moveToState(Lifecycle.State.RESUMED).templatesReturned
        assertTrue(templates.last() is SearchTemplate)
    }
}
