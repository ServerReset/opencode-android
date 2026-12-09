package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveSession
import ai.opencode.server.OpenCodeClientError
import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Every root session on the paired computer, newest first, with a way into each one. */
class SessionsScreen(carContext: CarContext) : AutoScreen(carContext) {
    private sealed interface State {
        data object Loading : State
        data object Ready : State
        data object NoServer : State
        data class Failed(val message: String) : State
    }

    private val drive = DriveClient()
    private var state: State = State.Loading
    private var sessions: List<DriveSession> = emptyList()
    private var nextCursor: String? = null
    private var busyRootIDs: Set<String> = emptySet()
    private var loadingMore = false

    init {
        load()
    }

    private fun load() {
        state = State.Loading
        invalidateIfVisible()
        val server = AutoServers.saved()
        if (server == null) {
            state = State.NoServer
            invalidateIfVisible()
            return
        }
        scope.launch {
            state = try {
                val page = drive.sessions(server)
                sessions = page.sessions
                nextCursor = page.nextCursor
                busyRootIDs = page.busyRootIDs
                State.Ready
            } catch (error: CancellationException) {
                throw error
            } catch (error: OpenCodeClientError) {
                State.Failed(error.message)
            } catch (error: Exception) {
                State.Failed(error.message ?: carContext.getString(R.string.auto_sessions_title))
            }
            invalidateIfVisible()
        }
    }

    private fun loadMore() {
        val cursor = nextCursor ?: return
        if (loadingMore) return
        val server = AutoServers.saved() ?: return
        loadingMore = true
        scope.launch {
            try {
                val page = drive.moreSessions(server, cursor, busyRootIDs)
                val known = sessions.mapTo(HashSet()) { it.id }
                sessions = sessions + page.sessions.filterNot { it.id in known }
                nextCursor = page.nextCursor
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The list is still usable; the next refresh tries again.
            } finally {
                loadingMore = false
                invalidateIfVisible()
            }
        }
    }

    override fun onGetTemplate(): Template = when (val current = state) {
        State.Loading -> messageTemplate(carContext.getString(R.string.auto_sessions_loading))
        State.NoServer -> messageTemplate(
            carContext.getString(R.string.auto_no_server),
            action = Action.Builder()
                .setTitle(carContext.getString(R.string.auto_retry))
                .setOnClickListener(::load)
                .build(),
        )
        is State.Failed -> messageTemplate(
            carContext.getString(R.string.auto_sessions_error, current.message),
            action = Action.Builder()
                .setTitle(carContext.getString(R.string.auto_retry))
                .setOnClickListener(::load)
                .build(),
        )
        State.Ready -> sessionsTemplate()
    }

    @Suppress("DEPRECATION")
    private fun sessionsTemplate(): Template {
        val list = ItemList.Builder()
        list.addItem(
            Row.Builder()
                .setTitle(carContext.getString(R.string.auto_sessions_search))
                .setOnClickListener { push(SearchSessionsScreen(carContext)) }
                .build(),
        )
        if (sessions.isEmpty()) list.setNoItemsMessage(carContext.getString(R.string.auto_sessions_empty))
        for (session in sessions) {
            list.addItem(
                Row.Builder()
                    .setTitle(session.title)
                    .addText(session.subtitle())
                    .setOnClickListener { push(SessionScreen(carContext, session.id)) }
                    .build(),
            )
        }
        if (nextCursor != null) {
            list.addItem(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.auto_sessions_load_more))
                    .setOnClickListener(::loadMore)
                    .build(),
            )
        }
        return ListTemplate.Builder()
            .setTitle(carContext.getString(R.string.auto_sessions_title))
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(list.build())
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setIcon(icon(R.drawable.auto_refresh))
                            .setOnClickListener(::load)
                            .build(),
                    )
                    .build(),
            )
            .build()
    }
}
