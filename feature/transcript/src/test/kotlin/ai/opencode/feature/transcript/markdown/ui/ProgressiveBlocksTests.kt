package ai.opencode.feature.transcript.markdown.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressiveBlocksTests {
    @Test
    fun shortRepliesComposeWhole() {
        assertEquals(0, initialBlockCount(0))
        assertEquals(5, initialBlockCount(5))
        assertEquals(40, initialBlockCount(40))
    }

    @Test
    fun longRepliesStartBounded() {
        assertEquals(20, initialBlockCount(41))
        assertEquals(20, initialBlockCount(10_000))
    }
}
