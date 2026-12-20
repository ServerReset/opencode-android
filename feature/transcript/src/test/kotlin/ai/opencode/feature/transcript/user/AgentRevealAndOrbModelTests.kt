package ai.opencode.feature.transcript.user

import ai.opencode.feature.transcript.TranscriptEntry
import ai.opencode.server.model.OpenCodePromptSource
import ai.opencode.server.model.OpenCodeTranscriptItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The inner glow half (`AgentMessageReveal`, `TranscriptAgentMessageReveal`,
 * `TranscriptUserMessage.isFromAgent`).
 */
class AgentRevealAndOrbModelTests {
    // MARK: Inner glow

    @Test fun onlyAgentsMessagesReveal() {
        fun message(text: String, source: OpenCodePromptSource? = null) =
            TranscriptUserMessage(id = "msg", text = text, images = emptyList(), files = emptyList(), pending = null, source = source)
        // The header line, then the JSON body.
        val voice = "Voice delegation. The user is on a voice call with a voice agent, which hands their requests to you.\n" +
            """{"instruction":"check the build","transcript_delta":["user: check the build"]}"""
        assertTrue(message(voice).isFromAgent)
        assertTrue(message("Rerun the tests", source = OpenCodePromptSource.Session("ses_other")).isFromAgent)
        assertTrue(message("Audit the spacing", source = OpenCodePromptSource.ParentAgent).isFromAgent)
        assertFalse(message("Typed or dictated on this phone").isFromAgent)

        val entry = TranscriptEntry.UserGroup(
            groupID = "msg_forwarded",
            items = listOf(OpenCodeTranscriptItem.UserText(id = "msg_forwarded", text = "Rerun the tests", source = OpenCodePromptSource.Session("ses_other"))),
            startsTurn = true,
        )
        assertEquals(true, TranscriptUserMessage.from(entry)?.isFromAgent)
    }



    @Test fun arrivalsAreRecordedOnce() {
        val reveal = TranscriptAgentMessageReveal()
        assertTrue(reveal.arrive("msg", 10.0))
        assertFalse(reveal.arrive("msg", 20.0))
        assertEquals(10.0, reveal.arrival("msg")!!, 0.0)
        assertNull(reveal.arrival("other"))
    }

    // analyticalInnerGlowShaderMatchesExponentialFalloffAndCorners: dropped. It samples the Metal
    // `agentMessageRevealGlow` shader through a CPU reference; Android's port is an AGSL
    // `RuntimeShader`, which only a device's GPU can evaluate (not a JVM unit test).
}
