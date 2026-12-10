package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DriveSession
import ai.opencode.feature.drive.DriveSpeaker
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveMediaItemsTest {
    private val session = DriveSession(
        id = "ses_1",
        title = "Fix the build",
        project = "backend",
        directory = "/work/backend",
        isActive = true,
        updatedAt = Instant.parse("2026-12-08T12:00:00Z"),
    )

    @Test
    fun rootIsABrowsableFolder() {
        val root = DriveMediaItems.root()
        assertEquals(DriveMediaItems.ROOT_ID, root.mediaId)
        assertEquals(true, root.mediaMetadata.isBrowsable)
    }

    @Test
    fun sessionItemRoundTripsItsID() {
        val item = DriveMediaItems.session(session)
        assertEquals("Fix the build", item.mediaMetadata.title)
        assertEquals("ses_1", DriveMediaItems.sessionID(item.mediaId))
        assertEquals(true, item.mediaMetadata.isBrowsable)
        assertNull(DriveMediaItems.sessionID(DriveMediaItems.ROOT_ID))
        assertNull(DriveMediaItems.sessionID("message/ses_1/m1"))
    }

    @Test
    fun messageItemNamesTheSpeaker() {
        val item = DriveMediaItems.message("ses_1", DriveMessage("m1", DriveSpeaker.Assistant, "Running the tests"))
        assertTrue(item.mediaId.startsWith(DriveMediaItems.MESSAGE_PREFIX))
        assertEquals("Assistant", item.mediaMetadata.title)
        assertEquals("Running the tests", item.mediaMetadata.artist)
    }

    @Test
    fun replyItemCarriesTheSpokenText() {
        val item = DriveMediaItems.reply("run the tests")
        assertEquals("run the tests", DriveMediaItems.replyText(item.mediaId))
        assertEquals(true, item.mediaMetadata.isPlayable)
        assertNull(DriveMediaItems.replyText(DriveMediaItems.ROOT_ID))
    }

    @Test
    fun stopItemNamesItsSession() {
        val item = DriveMediaItems.stop("ses_1")
        assertEquals("ses_1", DriveMediaItems.stopSessionID(item.mediaId))
        assertNull(DriveMediaItems.stopSessionID(DriveMediaItems.ROOT_ID))
    }
}
