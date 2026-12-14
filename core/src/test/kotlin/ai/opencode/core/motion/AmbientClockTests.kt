package ai.opencode.core.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class AmbientClockTests {
    @Test
    fun oneFrameComputesTheClockOnce() {
        val first = AmbientClock.sampleForFrame(1_000_000_000L)
        assertSame("the same frame reuses the sample", first, AmbientClock.sampleForFrame(1_000_000_000L))
        assertEquals(AmbientClock.sample(1.0), first)
        assertNotSame("a new frame samples again", first, AmbientClock.sampleForFrame(1_016_666_667L))
    }
}
