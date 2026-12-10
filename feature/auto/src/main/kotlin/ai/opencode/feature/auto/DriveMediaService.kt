package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveClient
import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DriveSession
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.model.OpenCodeSession
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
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
class DriveMediaService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val drive = DriveClient()
    private lateinit var player: ExoPlayer
    private var librarySession: MediaLibrarySession? = null
    private var lastSessionID: String? = null
    private var lastQuery: String = ""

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
            Futures.immediateFuture(LibraryResult.ofItem(rootItem(), params))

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
                        result.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_INVALID_STATE))
                        return@launch
                    }
                    val items = when {
                        parentId == ROOT_ID -> drive.sessions(server).sessions.map { it.toMediaItem() }
                        parentId.startsWith(SESSION_PREFIX) -> {
                            val id = parentId.removePrefix(SESSION_PREFIX)
                            lastSessionID = id
                            val session = drive.session(server, id)
                            drive.sessionDetail(server, session).messages.map { it.toMediaItem(id) }
                        }
                        else -> emptyList()
                    }
                    result.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                } catch (failure: Exception) {
                    result.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_UNKNOWN))
                }
            }
            return result
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            lastQuery = query
            return Futures.immediateFuture(LibraryResult.ofVoid(params))
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val items = if (lastSessionID != null && query.isNotBlank()) listOf(replyItem(query)) else emptyList()
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            for (item in mediaItems) {
                val id = item.mediaId
                when {
                    id.startsWith(REPLY_PREFIX) -> sendReply(id.removePrefix(REPLY_PREFIX))
                    id.startsWith(SESSION_PREFIX) -> lastSessionID = id.removePrefix(SESSION_PREFIX)
                }
            }
            return Futures.immediateFuture(mutableListOf())
        }
    }

    private fun sendReply(text: String) {
        val sessionID = lastSessionID ?: return
        scope.launch {
            val server: OpenCodeServer = AutoServers.saved() ?: return@launch
            runCatching { drive.send(server, sessionID, text) }
        }
    }

    private fun rootItem(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("OpenCode Drive")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    private fun DriveSession.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId("$SESSION_PREFIX$id")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(subtitle())
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    private fun DriveMessage.toMediaItem(sessionID: String): MediaItem = MediaItem.Builder()
        .setMediaId("$MESSAGE_PREFIX$sessionID/$id")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(speaker.label)
                .setArtist(text)
                .setIsBrowsable(false)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MIXED)
                .build(),
        )
        .build()

    private fun replyItem(query: String): MediaItem = MediaItem.Builder()
        .setMediaId("$REPLY_PREFIX$query")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("Send: $query")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()

    private companion object {
        const val ROOT_ID = "root"
        const val SESSION_PREFIX = "session/"
        const val MESSAGE_PREFIX = "message/"
        const val REPLY_PREFIX = "reply/"
    }
}
