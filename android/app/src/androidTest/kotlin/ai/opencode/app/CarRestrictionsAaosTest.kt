package ai.opencode.app

import ai.opencode.feature.auto.CarRestriction
import ai.opencode.feature.auto.CarRestrictions
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reads the car's UX restrictions for 45 s while an operator injects vehicle states.
 * Run on an Automotive OS device with `-e aaosProbe true`; elsewhere it is skipped.
 */
@RunWith(AndroidJUnit4::class)
class CarRestrictionsAaosTest {
    @Test
    fun followsTheCarState() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("pass -e aaosProbe true on an Automotive device", arguments.getString("aaosProbe") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val probe = CarRestrictions.from(context)
        try {
            val seen = mutableListOf<CarRestriction>()
            val end = SystemClock.elapsedRealtime() + 45_000
            while (SystemClock.elapsedRealtime() < end) {
                val now = probe.restriction()
                if (seen.lastOrNull() != now) {
                    seen += now
                    Log.i(TAG, "state=$now")
                }
                Thread.sleep(500)
            }
        } finally {
            probe.close()
        }
    }

    private companion object {
        const val TAG = "CarRestrictionsAaosTest"
    }
}
