package ai.opencode.app

import android.content.ComponentName
import ai.opencode.core.dependencies.DependencyValues
import ai.opencode.core.sharing.SharedStore
import ai.opencode.core.sharing.shared
import ai.opencode.feature.auto.DriveMediaService
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.ServerSharedKeys
import ai.opencode.server.model.OpenCodeHomeSnapshot
import ai.opencode.server.model.OpenCodePendingRequests
import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeTranscriptItem
import androidx.media3.session.MediaBrowser
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Binds the media surface the way Android Auto does and walks it against a fake server:
 * root -> sessions -> a session's children (Stop run + messages) -> search (a reply row).
 */
@RunWith(AndroidJUnit4::class)
class DriveMediaServiceTest {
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
                assertTrue("a session lists its message", children.any { it.mediaMetadata.artist == "Running the tests" })

                browser.search("status", null).await()
                val results = browser.getSearchResult("status", 0, 10, null).await().value!!
                assertTrue("search offers to send the query", results.any { it.mediaMetadata.title == "Send: status" })
            } finally {
                browser.release()
            }
        }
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
