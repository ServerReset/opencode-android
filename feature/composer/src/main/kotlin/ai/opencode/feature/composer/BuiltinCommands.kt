package ai.opencode.feature.composer

import ai.opencode.server.model.OpenCodeAutocompleteCommand

/**
 * Commands the app runs itself, beside the ones a server lists on `/api/command`. The web UI
 * has the same split: the server knows the configured commands, the client knows what it can
 * do with a session.
 */
object BuiltinCommands {
    const val Compact = "compact"

    /** Everything this app can run client-side, for the autocomplete list. */
    val all: List<OpenCodeAutocompleteCommand> = listOf(
        OpenCodeAutocompleteCommand(Compact, "Summarize earlier turns in this session"),
    )

    /** [commands] with [all] filled in where the server doesn't already list the name. */
    fun merge(commands: List<OpenCodeAutocompleteCommand>): List<OpenCodeAutocompleteCommand> {
        val known = commands.mapTo(HashSet()) { it.name.removePrefix("/") }
        return commands + all.filterNot { it.name in known }
    }
}
