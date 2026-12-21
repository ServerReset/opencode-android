package ai.opencode.app

import ai.opencode.core.ui.OpenCodeAppTheme
import ai.opencode.feature.auto.CarHomeScreen
import ai.opencode.feature.auto.CarRestriction
import ai.opencode.feature.auto.CarRestrictions
import ai.opencode.feature.auto.CarSpeaker
import ai.opencode.feature.auto.CarVoiceInput
import ai.opencode.feature.drive.DriveClient
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodeHomeSnapshot
import ai.opencode.server.model.OpenCodePendingRequests
import ai.opencode.server.model.OpenCodePermissionReply
import ai.opencode.server.model.OpenCodePermissionRequest
import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onNodeWithContentDescription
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    private fun drive(
        pending: OpenCodePendingRequests = OpenCodePendingRequests(emptyList()),
        onPermission: (OpenCodePermissionReply) -> Unit = {},
        onNewSession: (String) -> Unit = {},
        active: Boolean = false,
        onStop: () -> Unit = {},
    ): DriveClient = DriveClient(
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
            isSessionActive = { _, _ -> active },
            familyPendingRequests = { _, _, _ -> pending },
            sendDeliveredPrompt = { _, _, text, _ ->
                sent += text
                "msg_1"
            },
            replyPermission = { _, _, _, reply, _ -> onPermission(reply) },
            createSession = { _, directory, _ ->
                onNewSession(directory)
                session
            },
            interrupt = { _, _ ->
                onStop()
                true
            },
        ),
    )

    private fun setContent(
        voice: CarVoiceInput = CarVoiceInput { onResult ->
            onResult("run the tests")
            true
        },
        client: DriveClient = drive(),
        speaker: CarSpeaker = CarSpeaker {},
        restrictions: CarRestrictions = CarRestrictions.unavailable(),
    ) {
        compose.setContent {
            OpenCodeAppTheme {
                CarHomeScreen(
                    drive = client,
                    initialServer = OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = ""),
                    voice = voice,
                    speaker = speaker,
                    restrictions = restrictions,
                )
            }
        }
    }

    /** The rail is a pane on a wide window and an overlay below the breakpoint. */
    private fun openRail() {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("car-sessions").click()
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openFirstSession() {
        openRail()
        compose.onNodeWithTag("car-session-ses_1").click()
    }

    @Test
    fun aNewSessionStartsInTheFoldersDirectory() {
        val created = CopyOnWriteArrayList<String>()
        setContent(client = drive(onNewSession = { created += it }))
        openRail()
        compose.onNodeWithTag("car-new-session").click()
        compose.waitUntil(5_000) { created.isNotEmpty() }
        assertEquals("/work/app", created.first())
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
    fun controlsMeetTouchTargetsAndAreLabelled() {
        setContent()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("car-sessions").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            compose.onNodeWithContentDescription("Sessions").assertExists()
            compose.onNodeWithTag("car-sessions").click()
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").assertHeightIsAtLeast(48.dp).click()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-speak").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-speak").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.onNodeWithText("Driving").assertHeightIsAtLeast(48.dp).click()
        compose.onNodeWithText("Keyboard").assertHeightIsAtLeast(48.dp)
    }

    private class FakeRestrictions(private val value: CarRestriction) : CarRestrictions {
        override val isAvailable = true
        override fun restriction() = value
    }

    @Test
    fun stopNeedsASecondTap() {
        val stops = CopyOnWriteArrayList<String>()
        setContent(client = drive(active = true, onStop = { stops += "stop" }))
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Stop").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Stop").click()
        compose.waitForIdle()
        assertTrue("the first tap only arms it", stops.isEmpty())
        compose.onNodeWithText("Tap again").click()
        compose.waitUntil(5_000) { stops.isNotEmpty() }
    }

    @Test
    fun theWorkingSpinnerShowsOnlyWhileRunning() {
        setContent(client = drive(active = true))
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-working-spinner").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun anIdleSessionHasNoWorkingSpinner() {
        setContent(client = drive(active = false))
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Idle").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithTag("car-working-spinner").assertCountEquals(0)
    }

    @Test
    fun theCarsDrivingStateShowsDrivingAndMute() {
        setContent(restrictions = FakeRestrictions(CarRestriction.Driving))
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Mute").assertExists()
        compose.onAllNodesWithText("Keyboard").assertCountEquals(0)
    }

    @Test
    fun theCarsParkedStateOffersTheKeyboard() {
        setContent(restrictions = FakeRestrictions(CarRestriction.Parked))
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Parked").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Keyboard").assertExists()
    }

    @Test
    fun aNewReplyIsALiveRegionForTalkBack() {
        setContent()
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-message-m1").fetchSemanticsNodes().isNotEmpty() }
        val node = compose.onNodeWithTag("car-message-m1").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
    }

    @Test
    fun theNewestReplyIsReadAloudWhileDriving() {
        val spoken = CopyOnWriteArrayList<String>()
        setContent(speaker = CarSpeaker { spoken += it })
        openFirstSession()
        compose.waitUntil(5_000) { spoken.isNotEmpty() }
        assertEquals("Running the tests", spoken.first())
    }

    @Test
    fun aRunningReplyWaitsForItsFinalTextBeforeBeingReadAloud() {
        val spoken = CopyOnWriteArrayList<String>()
        setContent(client = drive(active = true), speaker = CarSpeaker { spoken += it })
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Running the tests").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("a reply still streaming is not read aloud", spoken.isEmpty())
    }

    @Test
    fun parkedRepliesAreNotReadAloud() {
        val spoken = CopyOnWriteArrayList<String>()
        setContent(speaker = CarSpeaker { spoken += it })
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").click()
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Running the tests").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("parked replies stay silent", spoken.isEmpty())
    }

    @Test
    fun mutingStopsTheReadOut() {
        val spoken = CopyOnWriteArrayList<String>()
        setContent(speaker = CarSpeaker { spoken += it })
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Mute").click()
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Running the tests").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("muted replies stay silent", spoken.isEmpty())
    }

    @Test
    fun noVoiceFallsBackToTheParkedKeyboard() {
        setContent(voice = CarVoiceInput { false })
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-speak").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-speak").click()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-composer").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aPendingPermissionCanBeApproved() {
        val replies = CopyOnWriteArrayList<OpenCodePermissionReply>()
        setContent(
            client = drive(
                pending = OpenCodePendingRequests(
                    listOf(
                        OpenCodePermissionRequest(
                            id = "perm_1",
                            sessionID = "ses_1",
                            action = "bash",
                            resources = listOf("rm -rf /tmp/x"),
                        ),
                    ),
                ),
                onPermission = { replies += it },
            ),
        )
        openFirstSession()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Approval needed").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Approve").click()
        compose.waitUntil(5_000) { replies.isNotEmpty() }
        assertEquals(OpenCodePermissionReply.Once, replies.first())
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
