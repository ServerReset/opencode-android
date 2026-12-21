package ai.opencode.feature.system.liveactivity

import ai.opencode.core.sharing.SessionActivityLimit
import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.shared
import ai.opencode.feature.system.notifications.SystemNotificationChannels
import ai.opencode.feature.system.liveactivity.SessionActivityAttributes.ContentState.Phase
import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The pool that keeps one Session Live Activity per session, up to the Settings limit. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionActivityPoolTests {
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        SystemNotificationChannels.ensure(context)
    }

    private fun attributes(id: String) = SessionActivityAttributes(serverKey = "key-$id", sessionID = id, serverID = "server-$id")

    private fun content(title: String, phase: Phase = Phase.working) =
        SessionActivityAttributes.ContentState(title = title, phase = phase, startedAt = Instant.EPOCH)

    private fun titles(): List<String> {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.activeNotifications
            .filter { it.notification.channelId == SystemNotificationChannels.SESSION_RUN }
            .mapNotNull { it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() }
            .sorted()
    }

    @Test
    fun twoSessionsShowAndTheThirdEvictsTheOldest() = runBlocking {
        shared(SharedKeys.sessionActivityLimit).set(SessionActivityLimit.Two)
        val pool = LiveSessionActivity(
            listOf(
                LiveUpdateTracker(context, SessionRunLiveActivity.NOTIFICATION_ID, SystemNotificationChannels.SESSION_RUN),
                LiveUpdateTracker(context, SessionRunLiveActivity.NOTIFICATION_ID + 1, SystemNotificationChannels.SESSION_RUN),
            ),
            context,
        )
        pool.enqueue(LiveSessionActivity.Request.Update(content("A"), attributes("ses_a")))
        pool.enqueue(LiveSessionActivity.Request.Update(content("B"), attributes("ses_b")))
        assertEquals(listOf("A", "B"), titles())

        // A third session over the limit of two ends the oldest (A).
        pool.enqueue(LiveSessionActivity.Request.Update(content("C"), attributes("ses_c")))
        assertEquals(listOf("B", "C"), titles())
    }

    @Test
    fun offEndsEveryActivity() = runBlocking {
        shared(SharedKeys.sessionActivityLimit).set(SessionActivityLimit.Two)
        val pool = LiveSessionActivity(
            listOf(
                LiveUpdateTracker(context, SessionRunLiveActivity.NOTIFICATION_ID, SystemNotificationChannels.SESSION_RUN),
                LiveUpdateTracker(context, SessionRunLiveActivity.NOTIFICATION_ID + 1, SystemNotificationChannels.SESSION_RUN),
            ),
            context,
        )
        pool.enqueue(LiveSessionActivity.Request.Update(content("A"), attributes("ses_a")))
        pool.enqueue(LiveSessionActivity.Request.Update(content("B"), attributes("ses_b")))
        assertEquals(listOf("A", "B"), titles())

        shared(SharedKeys.sessionActivityLimit).set(SessionActivityLimit.Off)
        pool.enqueue(LiveSessionActivity.Request.Update(content("C"), attributes("ses_c")))
        assertTrue("every activity ended", titles().isEmpty())
    }
}
