package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveSession
import ai.opencode.server.OpenCodeClientError
import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long a search may take before the car says so instead of spinning. */
private const val SEARCH_TIMEOUT_MS = 6_000L

/** Find a session by the words in its title, by voice or keyboard, and open it. */
class SearchSessionsScreen(carContext: CarContext) : AutoScreen(carContext) {
    private val drive = DriveClient()
    private var results: List<DriveSession> = emptyList()
    private var error: String? = null
    private var query: String = ""
    private var searching: Boolean = false
    private var searchJob: Job? = null

    private val callback = object : SearchTemplate.SearchCallback {
        override fun onSearchTextChanged(searchText: String) {
            searchJob?.cancel()
            searchJob = scope.launch {
                delay(300)
                search(searchText)
            }
        }

        override fun onSearchSubmitted(searchText: String) {
            searchJob?.cancel()
            searchJob = scope.launch { search(searchText) }
        }
    }

    private suspend fun search(text: String) {
        query = text
        val server = AutoServers.saved()
        if (server == null) {
            error = carContext.getString(R.string.auto_no_server)
            results = emptyList()
            invalidateIfVisible()
            return
        }
        if (text.isBlank()) {
            results = emptyList()
            error = null
            invalidateIfVisible()
            return
        }
        searching = true
        error = null
        invalidateIfVisible()
        try {
            val found = withTimeoutOrNull(SEARCH_TIMEOUT_MS) { drive.search(server, text) }
            if (found == null) {
                results = emptyList()
                error = carContext.getString(R.string.auto_search_timeout)
            } else {
                results = found
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: OpenCodeClientError) {
            results = emptyList()
            error = failure.message
        } catch (failure: Exception) {
            results = emptyList()
            error = failure.message
        } finally {
            searching = false
            invalidateIfVisible()
        }
    }

    override fun onGetTemplate(): Template {
        val template = SearchTemplate.Builder(callback)
            .setSearchHint(carContext.getString(R.string.auto_search_hint))
            .setShowKeyboardByDefault(false)
            .setHeaderAction(Action.BACK)
        if (searching) return template.setLoading(true).build()

        val list = ItemList.Builder()
        if (results.isEmpty()) {
            val empty = error?.let { carContext.getString(R.string.auto_search_error, it) }
                ?: if (query.isBlank()) carContext.getString(R.string.auto_search_prompt)
                else carContext.getString(R.string.auto_search_empty)
            list.setNoItemsMessage(empty)
        }
        for (session in results) {
            list.addItem(
                Row.Builder()
                    .setTitle(session.title)
                    .addText(session.subtitle())
                    .setOnClickListener { push(SessionScreen(carContext, session.id)) }
                    .build(),
            )
        }
        return template.setItemList(list.build()).build()
    }
}
