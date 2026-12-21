package ai.opencode.feature.auto

import org.junit.Assert.assertEquals
import org.junit.Test

class CarHomeLayoutTests {
    @Test
    fun twoPanesFromTheBreakpoint() {
        assertEquals(1, CarHomeLayout.panes(899f))
        assertEquals(2, CarHomeLayout.panes(900f))
        assertEquals(2, CarHomeLayout.panes(1920f))
    }

    @Test
    fun scaleFollowsTheReferenceHeadUnit() {
        assertEquals(1f, CarHomeLayout.scale(1280f, 720f), 0.001f)
        assertEquals(1f, CarHomeLayout.scale(1920f, 720f), 0.001f)
        assertEquals(0.85f, CarHomeLayout.scale(800f, 480f), 0.001f)
        assertEquals(1.5f, CarHomeLayout.scale(2560f, 1440f), 0.001f)
    }

    @Test
    fun keyboardOnlyWhileParked() {
        assertEquals(CarInput.Keyboard, CarHomeLayout.input(isParked = true, wantsKeyboard = true))
        assertEquals(CarInput.Voice, CarHomeLayout.input(isParked = false, wantsKeyboard = true))
        assertEquals(CarInput.Voice, CarHomeLayout.input(isParked = true, wantsKeyboard = false))
    }

    @Test
    fun railScalesWithTheDisplay() {
        assertEquals(340f, CarHomeLayout.railWidthDp(1f), 0.001f)
        assertEquals(510f, CarHomeLayout.railWidthDp(1.5f), 0.001f)
    }

    @Test
    fun typeNeverShrinksAndGrowsCapped() {
        assertEquals(20f, CarHomeLayout.typeSp(20f, 0.85f), 0.001f)
        assertEquals(20f, CarHomeLayout.typeSp(20f, 1f), 0.001f)
        assertEquals(30f, CarHomeLayout.typeSp(20f, 1.5f), 0.001f)
        assertEquals(32f, CarHomeLayout.typeSp(20f, 3f), 0.001f)
    }
}
