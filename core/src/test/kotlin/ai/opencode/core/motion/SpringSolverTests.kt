package ai.opencode.core.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SpringSolverTests {
    @Test
    fun equalSolversShareAHash() {
        val a = SpringSolver(value = 1.0, velocity = 2.0, target = 3.0, omega = 4.0, zeta = 0.5)
        val b = SpringSolver(value = 1.0, velocity = 2.0, target = 3.0, omega = 4.0, zeta = 0.5)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a.hashCode(), a.copy().apply { value = 9.0 }.hashCode())
    }
}
