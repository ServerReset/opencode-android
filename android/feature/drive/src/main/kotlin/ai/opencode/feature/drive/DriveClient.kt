package ai.opencode.feature.drive

import ai.opencode.core.dependencies.dependency
import ai.opencode.server.OpenCodeClient
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodeDelivery
import ai.opencode.server.model.OpenCodePendingRequests
import ai.opencode.server.model.OpenCodePermissionReply
import ai.opencode.server.model.OpenCodePermissionRequest
import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.OpenCodeSessionPageRequest
import ai.opencode.server.sendPromptConfirming
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** How long a session screen waits for the permission read before showing the chat without it. */
private const val PERMISSION_WAIT_MS = 3_000L

/**
 * The few server calls the driving surfaces need, over the same [OpenCodeClient] the phone
 * app uses. Everything is a suspend function that throws [OpenCodeClientError], so a screen
 * owns its retry and its error copy.
 */
class DriveClient(
    private val client: OpenCodeClient = dependency(OpenCodeClient),
) {
    /** The first page of root sessions, with the running set for the Working marks. */
    suspend fun sessions(server: OpenCodeServer, limit: Int = 50): DriveSessions {
        val snapshot = client.homeSnapshot(server)
        val projects = snapshot.projects.associateBy { it.id }
        val busy = busyRootIDs(snapshot.activeSessionIDs, snapshot.activeSessionParents)
        return DriveSessions(
            sessions = snapshot.sessions.map { it.toDriveSession(busy, projects[it.projectID]?.name) },
            nextCursor = snapshot.nextCursor,
            busyRootIDs = busy,
            projectDirectories = snapshot.projects.map { it.directory },
        )
    }

    /** The page after [cursor], for the list's Load More row. */
    suspend fun moreSessions(server: OpenCodeServer, cursor: String, busyRootIDs: Set<String>, limit: Int = 50): DriveSessions {
        val page = client.sessionPage(server, OpenCodeSessionPageRequest.After(cursor), limit)
        return DriveSessions(
            sessions = page.sessions.map { it.toDriveSession(busyRootIDs, project = null) },
            nextCursor = page.next,
            busyRootIDs = busyRootIDs,
        )
    }

    /** Starts a session in [directory]. */
    suspend fun newSession(server: OpenCodeServer, directory: String): OpenCodeSession =
        client.createSession(server, directory, null)

    /** Sessions whose title matches [query], newest first. */
    suspend fun search(server: OpenCodeServer, query: String, limit: Int = 20): List<DriveSession> =
        client.searchSessions(server, query, limit).map { it.toDriveSession(busyRoots = emptySet(), project = null) }

    /** A session's newest rows, plus anything the agent is blocked on. The three reads run together. */
    suspend fun sessionDetail(server: OpenCodeServer, session: OpenCodeSession, messageLimit: Int = 10): DriveSessionDetail =
        coroutineScope {
            val items = async { client.transcript(server, session.id, messageLimit * 8) }
            // The permission endpoint can long-poll for a minute; the chat shouldn't wait for it.
            val pending = async {
                withTimeoutOrNull(PERMISSION_WAIT_MS) { pendingRequests(server, session) }
                    ?: OpenCodePendingRequests(emptyList())
            }
            val active = async { isActive(server, session.id) }
            val requests = pending.await()
            DriveSessionDetail(
                session = session.toDriveSession(busyRoots = emptySet(), project = null),
                messages = recentAssistantMessages(items.await(), messageLimit),
                isActive = active.await(),
                permission = requests.permissions.firstOrNull()?.toDrivePermission(),
                hasPendingForm = requests.forms.isNotEmpty(),
            )
        }

    /** The session fresh from the server: its title and updated time move while a run goes. */
    suspend fun session(server: OpenCodeServer, sessionID: String): OpenCodeSession = client.getSession(server, sessionID)

    /** Whether a run is going in this session or one of its children. */
    suspend fun isActive(server: OpenCodeServer, sessionID: String): Boolean = client.isSessionActive(server, sessionID)

    /**
     * Sends [text] into the session. Steering delivers it to the run that's going (or starts
     * one); the returned ID is the prompt's.
     */
    suspend fun send(server: OpenCodeServer, sessionID: String, text: String): String =
        client.sendPromptConfirming(server, sessionID, text, OpenCodeDelivery.Steer)

    /** Stops the run. True when one was going. */
    suspend fun stop(server: OpenCodeServer, sessionID: String): Boolean = client.interrupt(server, sessionID)

    /** Answers a permission the agent is blocked on. */
    suspend fun answerPermission(
        server: OpenCodeServer,
        sessionID: String,
        permissionID: String,
        reply: OpenCodePermissionReply,
        message: String? = null,
    ) = client.replyPermission(server, sessionID, permissionID, reply, message)

    /** The session's pending permissions and forms; an unreadable location simply has none. */
    suspend fun pendingRequests(server: OpenCodeServer, session: OpenCodeSession): OpenCodePendingRequests =
        try {
            client.familyPendingRequests(server, listOf(session.id), session.directory)
        } catch (_: OpenCodeClientError) {
            OpenCodePendingRequests(emptyList())
        }
}

private fun OpenCodePermissionRequest.toDrivePermission() = DrivePermission(
    id = id,
    action = action,
    detail = resources.firstOrNull()?.substringAfterLast('/'),
)
