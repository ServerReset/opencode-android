package ai.opencode.feature.auto

import ai.opencode.core.ui.OpenCodeAppTheme
import ai.opencode.feature.drive.DriveClient
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodeHomeSnapshot
import ai.opencode.server.model.OpenCodePendingRequests
import ai.opencode.server.model.OpenCodePermissionRequest
import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeTranscriptItem
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import java.io.File
import java.time.Instant
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rendered-UI assertions: CarHomeScreen is drawn at 1920x720 and compared with the golden
 * PNGs. A missing golden (or a run with `-Dcar.golden.record=true`) is written and fails;
 * later runs compare with a 0.5% mean tolerance.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1920dp-h720dp-mdpi")
class CarHomeGoldenTest {
    @get:Rule
    val compose = createComposeRule()

    private val chatSession = OpenCodeSession(
        id = "ses_1",
        serverTitle = "Fix the build",
        projectID = "prj_1",
        directory = "/work/app",
        updatedAt = Instant.parse("2026-12-08T12:00:00Z"),
    )

    private fun chatDrive(
        pending: OpenCodePendingRequests = OpenCodePendingRequests(emptyList()),
        active: Boolean = false,
        transcript: List<OpenCodeTranscriptItem> = listOf(
            OpenCodeTranscriptItem.AssistantMarkdown("m1", "Running **the** tests.\n\n```kotlin\nval x = 1\n```"),
        ),
    ): DriveClient = DriveClient(
        OpenCodeClient.testValue.copy(
            homeSnapshot = {
                OpenCodeHomeSnapshot(projects = emptyList(), sessions = listOf(chatSession), activeSessionIDs = emptySet())
            },
            getSession = { _, _ -> chatSession },
            transcript = { _, _, _ -> transcript },
            isSessionActive = { _, _ -> active },
            familyPendingRequests = { _, _, _ -> pending },
        ),
    )

    @Test
    fun carHomeMatchesItsGolden() = capture("car-home-golden.png") {
        CarHomeScreen(
            drive = DriveClient(OpenCodeClient.testValue),
            initialServer = null,
            voice = CarVoiceInput { true },
            speaker = CarSpeaker {},
            restrictions = CarRestrictions.unavailable(),
        )
    }

    @Test
    fun carDrivenDrivingMatchesItsGolden() = capture("car-home-driving-golden.png") {
        CarHomeScreen(
            drive = DriveClient(OpenCodeClient.testValue),
            initialServer = null,
            voice = CarVoiceInput { true },
            speaker = CarSpeaker {},
            previewRestriction = CarRestriction.Driving,
        )
    }

    @Test
    fun carDrivenParkedMatchesItsGolden() = capture("car-home-parked-golden.png") {
        CarHomeScreen(
            drive = DriveClient(OpenCodeClient.testValue),
            initialServer = null,
            voice = CarVoiceInput { true },
            speaker = CarSpeaker {},
            previewRestriction = CarRestriction.Parked,
        )
    }

    /** The chat itself: a session picked and its reply drawn by the mobile Markdown renderer. */
    @Test
    fun carChatMatchesItsGolden() = capture(
        name = "car-home-chat-golden.png",
        content = chatScreen(),
        beforeCapture = { openChat() },
    )

    /** Opens the one fake session and waits for its reply. */
    private fun openChat() {
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-message-m1").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun chatScreen(
        pending: OpenCodePendingRequests = OpenCodePendingRequests(emptyList()),
        active: Boolean = false,
        voice: CarVoiceInput = CarVoiceInput { true },
        speaker: CarSpeaker = CarSpeaker {},
    ): @Composable () -> Unit = {
        CarHomeScreen(
            drive = chatDrive(pending, active),
            initialServer = OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = ""),
            voice = voice,
            speaker = speaker,
            restrictions = CarRestrictions.unavailable(),
        )
    }

    @Test
    fun carKeyboardComposerMatchesItsGolden() = capture(
        name = "car-home-keyboard-golden.png",
        beforeCapture = {
            openChat()
            compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        },
        content = chatScreen(),
    )

    @Test
    @Config(qualifiers = "w480dp-h320dp-mdpi")
    fun theCarUiComposesOnATinyHeadUnit() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-speak").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w950dp-h800dp-mdpi")
    fun theCarUiComposesInAnRtlLocale() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-night-mdpi")
    fun theCarUiComposesInNightMode() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theSessionFilterIsOnlyOfferedWhileParked() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(
            "the filter is hidden while driving",
            compose.onAllNodesWithText("Filter sessions", useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(
            "the filter is offered while parked",
            compose.onAllNodesWithText("Filter sessions", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun aFilterWithNoMatchesShowsTheEmptyRailHint() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("zzz")
        compose.waitForIdle()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("No matching sessions.").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theFilterMatchesTitlesIgnoringCase() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("fix")
        compose.waitForIdle()
        compose.onNodeWithTag("car-session-ses_1").assertExists()
        assertTrue(
            "no empty hint while a session matches",
            compose.onAllNodesWithText("No matching sessions.").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theParkedChipOffersTheKeyboard() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("the keyboard is offered while parked", compose.onAllNodesWithText("Keyboard").fetchSemanticsNodes().isNotEmpty())
        assertTrue("Mute is not offered while parked", compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theInputChipFollowsTheMode() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("the chip now reads Parked", compose.onAllNodesWithText("Parked").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("the chip now offers Voice", compose.onAllNodesWithText("Voice").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun mutingFlipsTheChipToUnmute() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Mute").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("the chip now offers Read aloud", compose.onAllNodesWithText("Read aloud").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w700dp-h800dp-mdpi")
    fun theDrivingChipsFitTheOnePaneWidth() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Parked").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithText("Parked").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Parked").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }
        assertTrue("the Mute control is offered while driving", compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty())
        assertTrue("the keyboard is not offered while driving", compose.onAllNodesWithText("Keyboard").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w700dp-h800dp-mdpi")
    fun thePermissionCardFitsTheOnePaneWidth() {
        val pending = OpenCodePendingRequests(
            listOf(OpenCodePermissionRequest(id = "perm_1", sessionID = "ses_1", action = "bash", resources = listOf("rm -rf /tmp/x"))),
        )
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(pending)()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Approval needed").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun thePermissionCardFitsTheTwoPaneBoundary() {
        val pending = OpenCodePendingRequests(
            listOf(OpenCodePermissionRequest(id = "perm_1", sessionID = "ses_1", action = "bash", resources = listOf("rm -rf /tmp/x"))),
        )
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(pending)()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Approval needed").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Approve").assertExists()
        compose.onNodeWithText("Reject").assertExists()
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-night-mdpi")
    fun thePermissionCardComposesAtNight() {
        val pending = OpenCodePendingRequests(
            listOf(OpenCodePermissionRequest(id = "perm_1", sessionID = "ses_1", action = "bash", resources = listOf("rm -rf /tmp/x"))),
        )
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(pending)()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Approve bash?").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Approve").assertExists()
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theEmptyPaneInvitesASession() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Pick a session to start").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun anEmptyServerInvitesTheFirstSession() {
        compose.setContent {
            OpenCodeAppTheme {
                CarHomeScreen(
                    drive = DriveClient(
                        OpenCodeClient.testValue.copy(
                            homeSnapshot = {
                                OpenCodeHomeSnapshot(projects = emptyList(), sessions = emptyList(), activeSessionIDs = emptySet())
                            },
                        ),
                    ),
                    initialServer = OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = ""),
                    voice = CarVoiceInput { true },
                    speaker = CarSpeaker {},
                    restrictions = CarRestrictions.unavailable(),
                )
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("No sessions yet.").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun anEmptySessionSaysThereAreNoRecentReplies() {
        compose.setContent {
            OpenCodeAppTheme {
                CarHomeScreen(
                    drive = chatDrive(transcript = emptyList()),
                    initialServer = OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = ""),
                    voice = CarVoiceInput { true },
                    speaker = CarSpeaker {},
                    restrictions = CarRestrictions.unavailable(),
                )
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("No recent replies yet.").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theNoServerStateOffersRetry() {
        compose.setContent {
            OpenCodeAppTheme {
                CarHomeScreen(
                    drive = DriveClient(OpenCodeClient.testValue),
                    initialServer = null,
                    voice = CarVoiceInput { true },
                    speaker = CarSpeaker {},
                    restrictions = CarRestrictions.unavailable(),
                )
            }
        }
        compose.waitForIdle()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("No server connected").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Retry").assertExists()
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theRailListsTheSessionTitle() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Fix the build").assertExists()
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theWideLayoutHasNoSessionsOverlayControl() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("car-session-ses_1").assertExists()
        assertTrue(
            "the rail is a pane on wide layouts",
            compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun mutingStopsTheReadAloud() {
        var stopped = false
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(
                    speaker = object : CarSpeaker {
                        override fun speak(text: String) {}
                        override fun stop() {
                            stopped = true
                        }
                    },
                )()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Mute").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("muting stops the spoken reply", stopped)
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun stopAsksForASecondTap() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(active = true)()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Stop").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Stop").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("the button now asks for confirmation", compose.onAllNodesWithText("Tap again").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theRunningHeaderShowsTheWorkingSpinner() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(active = true)()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-working-spinner").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(
            "the header says the agent is working",
            compose.onAllNodesWithText("Working…").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theRailRefreshWaitsForASession() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Refresh").assertIsNotEnabled()
        openChat()
        compose.onNodeWithText("Refresh").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun speakWithoutARecognizerFallsBackToTheKeyboard() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(voice = CarVoiceInput { false })()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-speak").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-speak").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-composer").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-mdpi")
    fun theSpeakTargetIsTheBaseSizeOnTheReferenceHeadUnit() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.onNodeWithTag("car-speak").assertHeightIsEqualTo(72.dp)
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theNewestReplyIsReadAloudWhileDriving() {
        val spoken = mutableListOf<String>()
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(
                    speaker = object : CarSpeaker {
                        override fun speak(text: String) {
                            spoken += text
                        }
                    },
                )()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { spoken.isNotEmpty() }
        assertTrue(
            "the newest reply is read aloud, flattened for speech",
            spoken.single().let { it.startsWith("Running the tests.") && it.contains("val x = 1") },
        )
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun repliesAreNotReadAloudWhileParked() {
        val spoken = mutableListOf<String>()
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(
                    speaker = object : CarSpeaker {
                        override fun speak(text: String) {
                            spoken += text
                        }
                    },
                )()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        openChat()
        compose.waitForIdle()
        assertTrue("a parked driver gets no read-aloud", spoken.isEmpty())
        compose.onNodeWithText("Parked").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { spoken.isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theNewestReplyIsALiveRegion() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        openChat()
        val node = compose.onNodeWithTag("car-message-m1").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, node.config[SemanticsProperties.LiveRegion])
    }

    @Test
    @Config(qualifiers = "w480dp-h320dp-mdpi")
    fun theStopControlFitsTheTinyHeadUnit() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(active = true)()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Stop").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w480dp-h960dp-mdpi")
    fun theCarUiComposesInATallNarrowWindow() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-speak").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = "w480dp-h320dp-mdpi")
    fun theSessionsOverlayCloses() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Close sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(
            "the sessions overlay is gone",
            compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    @Config(qualifiers = "w480dp-h320dp-mdpi")
    fun theDrivingChipsFitTheTinyHeadUnit() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Parked").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty()
        }
        if (compose.onAllNodesWithText("Parked").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("Parked").performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }
        assertTrue("the Mute control is offered while driving", compose.onAllNodesWithText("Mute").fetchSemanticsNodes().isNotEmpty())
        assertTrue("the keyboard is not offered while driving", compose.onAllNodesWithText("Keyboard").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @Config(qualifiers = "w480dp-h320dp-mdpi")
    fun thePermissionCardFitsATinyHeadUnit() {
        val pending = OpenCodePendingRequests(
            listOf(OpenCodePermissionRequest(id = "perm_1", sessionID = "ses_1", action = "bash", resources = listOf("rm -rf /tmp/x"))),
        )
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(pending)()
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Approval needed").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theKeyboardComposerSurvivesTheAccessibilityFontScale() {
        compose.setContent {
            OpenCodeAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    chatScreen()()
                }
            }
        }
        compose.waitForIdle()
        openChat()
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("car-composer").assertExists()
    }

    @Test
    @Config(qualifiers = "w480dp-h320dp-mdpi")
    fun theKeyboardComposerSurvivesTheFontScaleOnATinyHeadUnit() {
        compose.setContent {
            OpenCodeAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    chatScreen()()
                }
            }
        }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-sessions").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-sessions").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Driving").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("car-session-ses_1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("car-composer").assertExists()
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-mdpi")
    fun theEmptyKeyboardDraftCannotBeSent() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Send").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-mdpi")
    fun aDraftEnablesTheSendButton() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("car-composer").performTextInput("Run the tests")
        compose.waitForIdle()
        compose.onNodeWithText("Send").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w1280dp-h720dp-mdpi")
    fun theComposerHintDisappearsWithADraft() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(
            "the empty composer shows its hint",
            compose.onAllNodesWithText("Message OpenCode", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        compose.onNodeWithTag("car-composer").performTextInput("Hi")
        compose.waitForIdle()
        assertTrue(
            "the hint goes away once there is a draft",
            compose.onAllNodesWithText("Message OpenCode", useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    @Config(qualifiers = "w950dp-h800dp-mdpi")
    fun theQuickPromptsAreVoiceOnly() {
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen()()
            }
        }
        compose.waitForIdle()
        openChat()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Continue").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(
            "voice mode offers the quick prompts",
            listOf("Status", "Fix it").all { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() },
        )
        compose.onNodeWithText("Driving").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Keyboard").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(
            "the keyboard hides the quick prompts",
            compose.onAllNodesWithText("Continue").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun carPermissionMatchesItsGolden() {
        val pending = OpenCodePendingRequests(
            listOf(OpenCodePermissionRequest(id = "perm_1", sessionID = "ses_1", action = "bash", resources = listOf("rm -rf /tmp/x"))),
        )
        capture(
            name = "car-home-permission-golden.png",
            beforeCapture = {
                openChat()
                compose.waitUntil(5_000) { compose.onAllNodesWithText("Approval needed").fetchSemanticsNodes().isNotEmpty() }
            },
            content = chatScreen(pending),
        )
    }

    /**
     * The running header with its indeterminate spinner: the clock is frozen and advanced a
     * fixed number of frames, so the spinner's phase is the same on every run.
     */
    @Test
    fun carRunningMatchesItsGolden() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            OpenCodeAppTheme {
                chatScreen(active = true)()
            }
        }
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithTag("car-session-ses_1").performSemanticsAction(SemanticsActions.OnClick)
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        compare("car-home-running-golden.png", compose.onRoot().captureToImage().asAndroidBitmap())
    }

    private fun capture(name: String, beforeCapture: () -> Unit = {}, content: @Composable () -> Unit) {
        compose.setContent {
            OpenCodeAppTheme {
                content()
            }
        }
        compose.waitForIdle()
        beforeCapture()
        compose.waitForIdle()
        compare(name, compose.onRoot().captureToImage().asAndroidBitmap())
    }

    private fun compare(name: String, actual: Bitmap) {
        val goldenFile = File("src/test/resources/$name")
        val record = System.getProperty("car.golden.record") == "true" || !goldenFile.exists()
        if (record) {
            goldenFile.parentFile?.mkdirs()
            actual.compress(Bitmap.CompressFormat.PNG, 100, goldenFile.outputStream())
            throw AssertionError("Recorded $goldenFile (${actual.width}x${actual.height}); re-run to compare.")
        }
        val golden = BitmapFactory.decodeFile(goldenFile.absolutePath)
        assertEquals("golden width", golden.width, actual.width)
        assertEquals("golden height", golden.height, actual.height)
        val difference = difference(actual, golden)
        assertTrue("mean difference ${"%.2f".format(difference)}% is over 0.5%", difference <= 0.5)
    }

    /** Mean per-channel difference in percent, sampled every second pixel. */
    private fun difference(actual: Bitmap, golden: Bitmap): Double {
        var difference = 0L
        var channels = 0L
        for (y in 0 until golden.height step 2) {
            for (x in 0 until golden.width step 2) {
                val a = actual.getPixel(x, y)
                val g = golden.getPixel(x, y)
                difference += abs(Color.red(a) - Color.red(g)) +
                    abs(Color.green(a) - Color.green(g)) +
                    abs(Color.blue(a) - Color.blue(g))
                channels += 3 * 255
            }
        }
        return difference.toDouble() / channels * 100
    }
}
