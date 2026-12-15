package ai.opencode.feature.system.liveactivity

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionActivityOrderTests {
    @Test
    fun theOldestGoesPastTheLimit() {
        val runs = LinkedHashMap<String, String>()
        assertEquals(emptyList<String>(), runs.touchAndTrim("a", "A", 2))
        assertEquals(emptyList<String>(), runs.touchAndTrim("b", "B", 2))
        assertEquals(listOf("A"), runs.touchAndTrim("c", "C", 2))
        assertEquals(listOf("b", "c"), runs.keys.toList())
    }

    @Test
    fun touchingAModelMakesItNewest() {
        val runs = LinkedHashMap<String, String>()
        runs.touchAndTrim("a", "A", 2)
        runs.touchAndTrim("b", "B", 2)
        assertEquals(emptyList<String>(), runs.touchAndTrim("a", "A2", 2))
        assertEquals(listOf("b", "a"), runs.keys.toList())
        assertEquals(listOf("B", "A2"), runs.values.toList())
        assertEquals(listOf("B", "A2", "C"), runs.touchAndTrim("c", "C", 0))
    }

    @Test
    fun zeroDropsEverything() {
        val runs = LinkedHashMap<String, String>()
        runs.touchAndTrim("a", "A", 1)
        assertEquals(listOf("A", "B"), runs.touchAndTrim("b", "B", 0))
        assertEquals(emptyList<String>(), runs.keys.toList())
    }
}
