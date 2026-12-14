package ai.opencode.app

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import ai.opencode.core.dependencies.DependencyValues
import ai.opencode.core.sharing.SharedStore
import ai.opencode.core.sharing.shared
import ai.opencode.feature.auto.DriveMediaService
import ai.opencode.feature.auto.SessionReplyNotifications
import ai.opencode.feature.auto.SessionReplyReceiver
import ai.opencode.feature.system.notifications.SessionAttentionNotifications
import ai.opencode.feature.system.notifications.SessionAttentionReceiver
import ai.opencode.feature.system.notifications.SystemNotificationChannels
import ai.opencode.feature.system.liveactivity.SessionActivityAttributes
import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DriveSpeaker
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.ServerSharedKeys
import ai.opencode.server.model.OpenCodeHomeSnapshot
import ai.opencode.server.model.OpenCodePendingRequests
import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.core.app.RemoteInput
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The car surfaces without a car: binds the media service the way Android Auto does and
 * walks it against a fake server, then answers the session notification by RemoteInput.
 */
@RunWith(AndroidJUnit4::class)
class DriveMediaServiceTest {
    @get:Rule
    val notifications: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val sent = CompletableDeferred<String>()
    private val session = OpenCodeSession(
        id = "ses_1",
        serverTitle = "Fix the build",
        projectID = "prj_1",
        directory = "/work/app",
        updatedAt = Instant.parse("2026-12-08T12:00:00Z"),
    )

    @Before
    fun installFakes() {
        val client = OpenCodeClient.testValue.copy(
            homeSnapshot = {
                OpenCodeHomeSnapshot(
                    projects = emptyList(),
                    sessions = listOf(session),
                    activeSessionIDs = emptySet(),
                )
            },
            transcript = { _, _, _ -> listOf(OpenCodeTranscriptItem.AssistantMarkdown("m1", "Running the tests")) },
            getSession = { _, _ -> session },
            isSessionActive = { _, _ -> false },
            familyPendingRequests = { _, _, _ -> OpenCodePendingRequests(emptyList()) },
            sendDeliveredPrompt = { _, _, text, _ ->
                sent.complete(text)
                "msg_1"
            },
        )
        DependencyValues.installRoot {
            this[SharedStore] = SharedStore.inMemory()
            this[OpenCodeClient] = client
        }
        shared(ServerSharedKeys.savedServer).set(OpenCodeServer(url = "http://127.0.0.1:4096", username = "", password = ""))
    }

    @Test
    fun browseSessionsMessagesAndSearch() = runBlocking {
        // MediaController calls must come from the thread (here: main) that built the browser.
        withContext(Dispatchers.Main.immediate) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val token = SessionToken(context, ComponentName(context, DriveMediaService::class.java))
            val browser = MediaBrowser.Builder(context, token).buildAsync().await()
            try {
                val root = browser.getLibraryRoot(null).await().value!!
                val sessions = browser.getChildren(root.mediaId, 0, 20, null).await().value!!
                assertTrue("the root lists the session", sessions.any { it.mediaMetadata.title == "Fix the build" })

                val sessionItem = sessions.first { it.mediaMetadata.title == "Fix the build" }
                val children = browser.getChildren(sessionItem.mediaId, 0, 20, null).await().value!!
                assertTrue("a session offers Stop run", children.any { it.mediaMetadata.title == "Stop run" })
                assertTrue("a session lists its reply", children.any { it.mediaMetadata.artist == "Running the tests" })

                browser.search("status", null).await()
                val results = browser.getSearchResult("status", 0, 10, null).await().value!!
                assertTrue("search offers to send the query", results.any { it.mediaMetadata.title == "Send: status" })
            } finally {
                browser.release()
            }
        }
    }

    @Test
    fun attentionNotificationPostsAndReplies() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val attributes = SessionActivityAttributes(serverKey = "server-key", sessionID = session.id)
        val content = SessionActivityAttributes.ContentState(
            title = "Fix the build",
            phase = SessionActivityAttributes.ContentState.Phase.done,
            preview = "All green",
            startedAt = Instant.now(),
        )
        SessionAttentionNotifications.notify(context, attributes, content)
        val posted = context.getSystemService(NotificationManager::class.java)
            .activeNotifications
            .firstOrNull { it.tag == SessionAttentionNotifications.TAG }
        assertTrue("the attention notification is posted", posted != null)
        assertEquals(SystemNotificationChannels.PUSH_FINISHED, posted!!.notification.channelId)

        val reply = Intent(context, SessionAttentionReceiver::class.java).apply {
            action = SessionAttentionNotifications.ACTION_REPLY
            putExtra(SessionAttentionNotifications.EXTRA_SESSION_ID, session.id)
            putExtra(SessionAttentionNotifications.EXTRA_SERVER_KEY, "server-key")
        }
        val results = Bundle().apply { putCharSequence(SessionAttentionNotifications.KEY_REPLY, "continue") }
        RemoteInput.addResultsToIntent(
            arrayOf(RemoteInput.Builder(SessionAttentionNotifications.KEY_REPLY).build()),
            reply,
            results,
        )
        context.sendBroadcast(reply)
        assertEquals("continue", withTimeout(10_000) { sent.await() })
    }

    @Test
    fun notificationReplyReachesTheSession() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SessionReplyNotifications.notify(
            context,
            session,
            listOf(DriveMessage("m1", DriveSpeaker.Assistant, "Need help?")),
        )
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(
            "the session notification is posted",
            manager.activeNotifications.any { it.notification.channelId == SessionReplyNotifications.CHANNEL_ID },
        )

        val reply = Intent(context, SessionReplyReceiver::class.java).apply {
            action = SessionReplyNotifications.ACTION_REPLY
            putExtra(SessionReplyNotifications.EXTRA_SESSION_ID, session.id)
        }
        val results = Bundle().apply { putCharSequence(SessionReplyNotifications.KEY_REPLY, "continue") }
        RemoteInput.addResultsToIntent(
            arrayOf(RemoteInput.Builder(SessionReplyNotifications.KEY_REPLY).build()),
            reply,
            results,
        )
        context.sendBroadcast(reply)
        assertEquals("continue", withTimeout(10_000) { sent.await() })
    }
}

/** Waits for a Guava future without blocking the thread its listener runs on. */
private suspend fun <T> ListenableFuture<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addListener(
        {
            try {
                continuation.resume(get())
            } catch (failure: Throwable) {
                continuation.resumeWithException(failure)
            }
        },
        MoreExecutors.directExecutor(),
    )
}
