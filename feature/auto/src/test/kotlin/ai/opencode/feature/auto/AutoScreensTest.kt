package ai.opencode.feature.auto

import android.content.Context
import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyValues
import ai.opencode.core.sharing.shared
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.ServerSharedKeys
import ai.opencode.server.model.OpenCodeHomeSnapshot
import ai.opencode.server.model.OpenCodeSession
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.testing.ScreenController
import androidx.car.app.testing.TestCarContext
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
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
        ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
        assertTrue(screen.onGetTemplate() is MessageTemplate)
    }

    @Test
    fun replyScreenOffersQuickReplies() {
        val screen = ReplyScreen(carContext(), onReply = {})
        ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
        assertTrue(screen.onGetTemplate() is ListTemplate)
    }

    @Test
    fun voiceReplyIsAVoiceSearch() {
        val screen = VoiceReplyScreen(carContext())
        ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
        assertTrue(screen.onGetTemplate() is SearchTemplate)
    }

    @Test
    fun sessionSearchIsAVoiceSearch() {
        val screen = SearchSessionsScreen(carContext())
        ScreenController(screen).moveToState(Lifecycle.State.RESUMED)
        assertTrue(screen.onGetTemplate() is SearchTemplate)
    }

    @Test
    fun sessionsListShowsTheServersSessions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = "")
        val session = OpenCodeSession(
            id = "ses_1",
            serverTitle = "Fix the build",
            projectID = "prj_1",
            directory = "/work/app",
            updatedAt = Instant.parse("2026-12-08T12:00:00Z"),
        )
        val client = OpenCodeClient.testValue.copy(
            homeSnapshot = {
                OpenCodeHomeSnapshot(
                    projects = emptyList(),
                    sessions = listOf(session),
                    activeSessionIDs = setOf(session.id),
                )
            },
        )
        val values = DependencyValues.testing().update {
            this[AppContext] = context
            this[OpenCodeClient] = client
        }
        DependencyValues.withValues(values) {
            shared(ServerSharedKeys.savedServer).set(server)
            val template = SessionsScreen(carContext()).onGetTemplate()
            assertTrue(template is ListTemplate)
        }
    }
}
