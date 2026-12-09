package ai.opencode.feature.drive

import ai.opencode.server.model.OpenCodeSession
import ai.opencode.server.model.SessionActivity
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One session as the car and watch list it. */
data class DriveSession(
    val id: String,
    val title: String,
    val project: String?,
    val directory: String,
    val isActive: Boolean,
    val updatedAt: Instant,
    val modelName: String? = null,
) {
    /** "Working · backend · 3m" or "Idle · backend · 2h". */
    fun subtitle(now: Instant = Instant.now()): String {
        val parts = mutableListOf(if (isActive) "Working" else "Idle")
        project?.let(parts::add)
        parts += relativeTime(updatedAt, now)
        return parts.joinToString(" · ")
    }
}

/** A page of sessions plus the cursor for the next, older page. */
data class DriveSessions(
    val sessions: List<DriveSession>,
    val nextCursor: String? = null,
    /** Root sessions with a run going, for the list's "Working" marks. */
    val busyRootIDs: Set<String> = emptySet(),
) {
    val activeCount: Int get() = busyRootIDs.size
}

/** Who a transcript row reads as. */
enum class DriveSpeaker(val label: String) {
    You("You"),
    Assistant("Assistant"),
    Tool("Tool"),
    System("System"),
}

/** One short transcript row, already flattened for a one-glance read. */
data class DriveMessage(
    val id: String,
    val speaker: DriveSpeaker,
    val text: String,
)

/** A permission the agent is blocked on, with what it wants to do. */
data class DrivePermission(
    val id: String,
    val action: String,
    val detail: String?,
) {
    val title: String get() = "Approve $action?"
}

/** What a session screen reads in one pass. */
data class DriveSessionDetail(
    val session: DriveSession,
    val messages: List<DriveMessage>,
    val isActive: Boolean,
    val permission: DrivePermission? = null,
    val hasPendingForm: Boolean = false,
)

/** The most characters one car row keeps; the host shows about two lines. */
const val DRIVE_MESSAGE_LIMIT = 180

/**
 * The newest [limit] meaningful rows, newest first, so the latest reply is the first thing
 * on the car screen. Tool calls keep their name and a one-line detail; reasoning and
 * housekeeping rows are dropped.
 */
fun recentDriveMessages(items: List<ai.opencode.server.model.OpenCodeTranscriptItem>, limit: Int = 24): List<DriveMessage> {
    if (limit <= 0) return emptyList()
    return items.asSequence().mapNotNull(::driveMessage).toList().takeLast(limit).reversed()
}

private fun driveMessage(item: ai.opencode.server.model.OpenCodeTranscriptItem): DriveMessage? = when (item) {
    is ai.opencode.server.model.OpenCodeTranscriptItem.UserText ->
        item.text.driveText()?.let { DriveMessage(item.id, DriveSpeaker.You, it) }

    is ai.opencode.server.model.OpenCodeTranscriptItem.AssistantMarkdown ->
        item.text.driveText()?.let { DriveMessage(item.id, DriveSpeaker.Assistant, it) }

    is ai.opencode.server.model.OpenCodeTranscriptItem.Tool -> {
        val call = item.call
        val detail = call.subtitle ?: call.error?.trimmedDrive() ?: call.output.lastOrNull()?.trimmedDrive()
        val text = listOfNotNull(call.displayName, detail).joinToString(" · ")
        DriveMessage(item.id, DriveSpeaker.Tool, text.driveText() ?: call.displayName)
    }

    is ai.opencode.server.model.OpenCodeTranscriptItem.Notice ->
        item.text.driveText()?.let { DriveMessage(item.id, DriveSpeaker.System, it) }

    is ai.opencode.server.model.OpenCodeTranscriptItem.RunError ->
        item.error.message.driveText()?.let { DriveMessage(item.id, DriveSpeaker.System, "Run failed: $it") }

    is ai.opencode.server.model.OpenCodeTranscriptItem.Compaction ->
        DriveMessage(item.id, DriveSpeaker.System, "Context compacted")

    else -> null
}

private fun String.driveText(): String? {
    val flat = trimmedDrive() ?: return null
    return if (flat.length <= DRIVE_MESSAGE_LIMIT) flat else flat.take(DRIVE_MESSAGE_LIMIT - 1).trimEnd() + "…"
}

private fun String.trimmedDrive(): String? =
    split(Regex("\\s+")).filter(String::isNotEmpty).joinToString(" ").ifEmpty { null }

/** "now", "5m", "3h", "2d", then a date ("Dec 3"). */
fun relativeTime(instant: Instant, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val seconds = Duration.between(instant, now).seconds.coerceAtLeast(0)
    return when {
        seconds < 60 -> "now"
        seconds < 3_600 -> "${seconds / 60}m"
        seconds < 86_400 -> "${seconds / 3_600}h"
        seconds < 7 * 86_400 -> "${seconds / 86_400}d"
        else -> DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()).withZone(zone).format(instant)
    }
}

/** Root sessions a run is going in, including ones whose running child is a subagent. */
fun busyRootIDs(activeIDs: Set<String>, parents: Map<String, String>?): Set<String> =
    SessionActivity.ancestors(activeIDs, parents ?: emptyMap())

/** A root session row, from the server's session and the Home snapshot's running set. */
fun OpenCodeSession.toDriveSession(busyRoots: Set<String>, project: String?): DriveSession = DriveSession(
    id = id,
    title = title,
    project = project,
    directory = directory,
    isActive = id in busyRoots,
    updatedAt = updatedAt,
    modelName = model?.id,
)
