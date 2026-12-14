package ai.opencode.feature.auto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CarRestrictionsTests {
    @Test
    fun distractionOptimizationMapsToDriving() {
        assertEquals(CarRestriction.Driving, carRestriction(true))
        assertEquals(CarRestriction.Parked, carRestriction(false))
        assertEquals(CarRestriction.Unknown, carRestriction(null))
    }

    @Test
    fun aManualChoiceWinsThenTheCarThenDriving() {
        assertEquals(true, carParked(auto = false, manual = true))
        assertEquals(false, carParked(auto = true, manual = false))
        assertEquals(true, carParked(auto = true, manual = null))
        assertEquals(false, carParked(auto = null, manual = null))
    }

    @Test
    fun withoutACarTheProbeIsUnknownAndReleasesSafely() {
        val probe = CarRestrictions.unavailable()
        assertEquals(CarRestriction.Unknown, probe.restriction())
        assertFalse(probe.isAvailable)
        probe.close()
    }
}
