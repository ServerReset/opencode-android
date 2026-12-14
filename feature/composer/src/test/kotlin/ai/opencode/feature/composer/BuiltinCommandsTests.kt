package ai.opencode.feature.composer

import ai.opencode.server.model.OpenCodeAutocompleteCommand
import org.junit.Assert.assertEquals
import org.junit.Test

class BuiltinCommandsTests {
    @Test
    fun theAppsCommandsFillInWhatTheServerDoesNotList() {
        val server = listOf(OpenCodeAutocompleteCommand("review"), OpenCodeAutocompleteCommand("compact", "the server's words"))
        val merged = BuiltinCommands.merge(server)
        assertEquals(listOf("review", "compact"), merged.map { it.name })
        assertEquals("the server's words", merged.first { it.name == "compact" }.description)
    }

    @Test
    fun anEmptyServerListStillHasTheAppsCommands() {
        assertEquals(listOf(BuiltinCommands.Compact), BuiltinCommands.merge(emptyList()).map { it.name })
    }
}
