package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveClient
import ai.opencode.server.OpenCodeServer
import androidx.media3.common.MediaItem
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The Android Auto media surface. A retail head unit refuses Car App Library template apps
 * that aren't on Google's allowlist, but it does show media apps (with Unknown sources), so
 * this exposes the same sessions through the media browser:
 *
 * - root: every session;
 * - a session: its recent messages;
 * - the car's voice search: the spoken text is sent as a steering reply to the last session
 *   opened, and the search result row sends it when tapped.
 *
 * The template UI in [OpenCodeCarAppService] is the full experience on a developer head unit
 * or a Play-installed build; this one works on a retail unit.
 */
@androidx.media3.common.util.UnstableApi
class DriveMediaService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val drive = DriveClient()
    private lateinit var player: ExoPlayer
    private var librarySession: MediaLibrarySession? = null
    private var lastSessionID: String? = null

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this).build()
        librarySession = MediaLibrarySession.Builder(this, player, callback).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = librarySession

    override fun onDestroy() {
        librarySession?.release()
        librarySession = null
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    private val callback = object : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(DriveMediaItems.root(), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val result = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            scope.launch {
                try {
                    val server = AutoServers.saved()
                    if (server == null) {
                        result.set(LibraryResult.ofError(SessionError.ERROR_INVALID_STATE))
                        return@launch
                    }
                    val items = when {
                        parentId == DriveMediaItems.ROOT_ID -> drive.sessions(server).sessions.map(DriveMediaItems::session)
                        DriveMediaItems.sessionID(parentId) != null -> {
                            val id = DriveMediaItems.sessionID(parentId).orEmpty()
                            lastSessionID = id
                            val session = drive.session(server, id)
                            val detail = drive.sessionDetail(server, session)
                            SessionReplyNotifications.notify(this@DriveMediaService, session, detail.messages)
                            listOf(DriveMediaItems.stop(id)) + detail.messages.map { DriveMediaItems.message(id, it) }
                        }
                        else -> emptyList()
                    }
                    result.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                } catch (failure: Exception) {
                    result.set(LibraryResult.ofError(SessionError.ERROR_UNKNOWN))
                }
            }
            return result
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid(params))

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items = if (lastSessionID != null && query.isNotBlank()) listOf(DriveMediaItems.reply(query)) else emptyList()
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val playable = mutableListOf<MediaItem>()
            for (item in mediaItems) {
                val id = item.mediaId
                val reply = DriveMediaItems.replyText(id)
                val stopSession = DriveMediaItems.stopSessionID(id)
                val session = DriveMediaItems.sessionID(id)
                when {
                    reply != null -> sendReply(reply)
                    stopSession != null -> stopRun(stopSession)
                    session != null -> {
                        lastSessionID = session
                        continue
                    }
                    else -> {
                        // The car's assistant hands the spoken words over as a media item.
                        val query = item.mediaMetadata.title?.toString()?.trim().orEmpty().ifEmpty { id.trim() }
                        if (query.isNotEmpty()) sendReply(query)
                    }
                }
                // Silence keeps the media UI from waiting on playback that will never start.
                playable += item.buildUpon().setUri(silenceUri).build()
            }
            return Futures.immediateFuture(playable)
        }
    }

    private val silenceUri by lazy { RawResourceDataSource.buildRawResourceUri(R.raw.silence) }

    private fun sendReply(text: String) {
        val sessionID = lastSessionID ?: return
        scope.launch {
            val server: OpenCodeServer = AutoServers.saved() ?: return@launch
            runCatching { drive.send(server, sessionID, text) }
        }
    }

    private fun stopRun(sessionID: String) {
        scope.launch {
            val server: OpenCodeServer = AutoServers.saved() ?: return@launch
            runCatching { drive.stop(server, sessionID) }
        }
    }
}
