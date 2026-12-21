package ai.opencode.core.sharing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionActivityLimitTests {
    @Test
    fun capacities() {
        assertEquals(0, SessionActivityLimit.Off.capacity)
        assertEquals(1, SessionActivityLimit.One.capacity)
        assertEquals(2, SessionActivityLimit.Two.capacity)
        assertEquals(3, SessionActivityLimit.Three.capacity)
        assertEquals(4, SessionActivityLimit.Four.capacity)
        assertEquals(Int.MAX_VALUE, SessionActivityLimit.Maximum.capacity)
    }

    @Test
    fun onlyOffIsDisabled() {
        assertFalse(SessionActivityLimit.Off.isEnabled)
        assertTrue(SessionActivityLimit.entries.filter { it != SessionActivityLimit.Off }.all { it.isEnabled })
        assertEquals(SessionActivityLimit.One, SessionActivityLimit.default)
    }
}
