package ai.opencode.app

import ai.opencode.core.ui.OpenCodeAppTheme
import ai.opencode.feature.auto.CarHomeScreen
import ai.opencode.feature.auto.CarVoiceInput
import ai.opencode.feature.drive.DriveClient
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodeHomeSnapshot
import ai.opencode.server.model.OpenCodePendingRequests
import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CarHomeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sent = CopyOnWriteArrayList<String>()
    private val session = OpenCodeSession(
        id = "ses_1",
        serverTitle = "Fix the build",
        projectID = "prj_1",
        directory = "/work/app",
        updatedAt = Instant.parse("2026-12-08T12:00:00Z"),
    )

    private fun drive(): DriveClient = DriveClient(
        OpenCodeClient.testValue.copy(
            homeSnapshot = {
                OpenCodeHomeSnapshot(
                    projects = emptyList(),
                    sessions = listOf(session),
                    activeSessionIDs = emptySet(),
                )
            },
            getSession = { _, _ -> session },
            transcript = { _, _, _ -> listOf(OpenCodeTranscriptItem.AssistantMarkdown("m1", "Running the tests")) },
            isSessionActive = { _, _ -> false },
            familyPendingRequests = { _, _, _ -> OpenCodePendingRequests(emptyList()) },
            sendDeliveredPrompt = { _, _, text, _ ->
                sent += text
                "msg_1"
            },
        ),
    )

    private fun setContent(voice: CarVoiceInput = CarVoiceInput { onResult ->
        onResult("run the tests")
        true
    }) {
        compose.setContent {
            OpenCodeAppTheme {
                CarHomeScreen(
                    drive = drive(),
                    initialServer = OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = ""),
                    voice = voice,
                )
            }
        }
    }

    /** The rail is a pane on a wide window and an overlay below the breakpoint. */
    private fun openFirstSession() {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("car-sessions").click()
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").click()
    }

    @Test
    fun selectingASessionShowsItsReplies() {
        setContent()
        openFirstSession()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Running the tests").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun keyboardComposerOnlyWhileParked() {
        setContent()
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithTag("car-composer").assertCountEquals(0)
        compose.onNodeWithText("Driving").click()
        compose.onNodeWithText("Keyboard").click()
        compose.onNodeWithTag("car-composer").assertIsDisplayed()
        compose.onNodeWithTag("car-composer").performTextInput("hello")
        compose.onNodeWithText("Send").assertIsDisplayed()
    }

    @Test
    fun voiceResultSendsAPrompt() {
        setContent()
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-speak").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-speak").click()
        compose.waitUntil(10_000) { sent.isNotEmpty() }
        assertEquals("run the tests", sent.first())
    }

    /** Injects no touch events (some test devices refuse that); runs the click action itself. */
    private fun SemanticsNodeInteraction.click(): SemanticsNodeInteraction =
        performSemanticsAction(SemanticsActions.OnClick)
}
