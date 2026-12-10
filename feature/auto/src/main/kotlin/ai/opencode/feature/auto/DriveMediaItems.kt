package ai.opencode.feature.auto

import ai.opencode.feature.drive.DriveMessage
import ai.opencode.feature.drive.DriveSession
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/**
 * The media-browser tree Android Auto draws: sessions, their messages, and the reply row
 * that the car's voice search produces. Pure item builders, so the ids round-trip in tests.
 */
internal object DriveMediaItems {
    const val ROOT_ID = "root"
    const val SESSION_PREFIX = "session/"
    const val MESSAGE_PREFIX = "message/"
    const val REPLY_PREFIX = "reply/"
    const val STOP_PREFIX = "stop/"

    fun root(): MediaItem = MediaItem.Builder()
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

    fun session(session: DriveSession): MediaItem = MediaItem.Builder()
        .setMediaId("$SESSION_PREFIX${session.id}")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(session.title)
                .setArtist(session.subtitle())
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    fun message(sessionID: String, message: DriveMessage): MediaItem = MediaItem.Builder()
        .setMediaId("$MESSAGE_PREFIX$sessionID/${message.id}")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(message.speaker.label)
                .setArtist(message.text)
                .setIsBrowsable(false)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MIXED)
                .build(),
        )
        .build()

    fun reply(query: String): MediaItem = MediaItem.Builder()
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

    /** The spoken text behind a reply row, or null for any other item. */
    fun replyText(mediaId: String): String? =
        mediaId.removePrefix(REPLY_PREFIX).takeIf { mediaId.startsWith(REPLY_PREFIX) && it.isNotBlank() }

    /** The session a stop row would interrupt. */
    fun stopSessionID(mediaId: String): String? =
        mediaId.removePrefix(STOP_PREFIX).takeIf { mediaId.startsWith(STOP_PREFIX) && it.isNotBlank() }

    fun stop(sessionID: String): MediaItem = MediaItem.Builder()
        .setMediaId("$STOP_PREFIX$sessionID")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("Stop run")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()

    /** The session a browse id points at, or null for the root and message ids. */
    fun sessionID(mediaId: String): String? =
        mediaId.removePrefix(SESSION_PREFIX).takeIf { mediaId.startsWith(SESSION_PREFIX) && it.isNotBlank() }
}
