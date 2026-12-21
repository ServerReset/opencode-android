package ai.opencode.feature.drive

import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeTranscriptItem
import ai.opencode.server.model.OpenCodeModelRef
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DriveModelsTest {
    private val now = Instant.parse("2026-12-08T12:00:00Z")

    @Test
    fun relativeTimeReadsLikeAClock() {
        assertEquals("now", relativeTime(now.minusSeconds(5), now))
        assertEquals("5m", relativeTime(now.minusSeconds(5 * 60), now))
        assertEquals("3h", relativeTime(now.minusSeconds(3 * 3_600), now))
        assertEquals("2d", relativeTime(now.minusSeconds(2 * 86_400), now))
        assertEquals("Nov 30", relativeTime(Instant.parse("2026-11-30T12:00:00Z"), now, java.time.ZoneOffset.UTC))
    }

    @Test
    fun sessionSubtitleNamesWorkThenProjectThenAge() {
        val session = DriveSession(
            id = "ses_1",
            title = "Fix the build",
            project = "backend",
            directory = "/work/backend",
            isActive = true,
            updatedAt = now.minusSeconds(180),
        )
        assertEquals("Working · backend · 3m", session.subtitle(now))
    }

    @Test
    fun busyRootsIncludeTheParentOfARunningSubagent() {
        val busy = busyRootIDs(setOf("child"), mapOf("child" to "root"))
        assertEquals(setOf("child", "root"), busy)
    }

    @Test
    fun newestRepliesComeFirstAndOnlyTheAgentSpeaks() {
        val items = listOf(
            OpenCodeTranscriptItem.UserText("u1", "Run the tests"),
            OpenCodeTranscriptItem.AssistantMarkdown("a1", "Running them now."),
            OpenCodeTranscriptItem.Reasoning("r1", "hidden thought"),
            OpenCodeTranscriptItem.Tool(
                "t1",
                ai.opencode.server.model.OpenCodeToolCall(
                    callID = "t1",
                    name = "shell",
                    status = ai.opencode.server.model.OpenCodeToolCall.Status.Completed,
                    input = ai.opencode.server.model.OpenCodeJSONValue.Null,
                    output = listOf("ok"),
                    metadata = emptyMap(),
                ),
            ),
        )
        assertEquals(
            listOf(DriveMessage("a1", DriveSpeaker.Assistant, "Running them now.")),
            recentAssistantMessages(items),
        )
    }

    @Test
    fun longMessagesAreCutToTheRowLimit() {
        val message = recentAssistantMessages(listOf(OpenCodeTranscriptItem.AssistantMarkdown("a1", "x".repeat(500)))).single()
        assertEquals(DRIVE_MESSAGE_LIMIT, message.text.length)
        assertEquals("…", message.text.last().toString())
    }

    @Test
    fun emptyRowsAreDropped() {
        assertNull(recentAssistantMessages(listOf(OpenCodeTranscriptItem.AssistantMarkdown("a1", "   "))).firstOrNull())
    }

    @Test
    fun sessionRowKeepsTheServerTitleAndDirectory() {
        val session = OpenCodeSession(
            id = "ses_1",
            serverTitle = "Ship it",
            projectID = "prj_1",
            directory = "/work/app",
            updatedAt = now,
            model = OpenCodeModelRef("model-1", "provider"),
        )
        val row = session.toDriveSession(busyRoots = setOf("ses_1"), project = "app")
        assertEquals("Ship it", row.title)
        assertEquals("/work/app", row.directory)
        assertEquals(true, row.isActive)
        assertEquals("model-1", row.modelName)
    }
}
