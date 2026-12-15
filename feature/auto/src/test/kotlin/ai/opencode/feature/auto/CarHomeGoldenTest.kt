package ai.opencode.feature.auto

import ai.opencode.core.ui.OpenCodeAppTheme
import ai.opencode.server.OpenCodeClient
import ai.opencode.feature.drive.DriveClient
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A rendered-UI assertion: CarHomeScreen is drawn at 1920x720 and compared with the golden
 * PNG. The first run (or a run with `-Dcar.golden.record=true`) writes the golden into
 * `src/test/resources` and fails; later runs compare with a small tolerance.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1920dp-h720dp-mdpi")
class CarHomeGoldenTest {
    @get:Rule
    val compose = createComposeRule()

    private class FakeRestrictions(private val value: CarRestriction) : CarRestrictions {
        override val isAvailable = true
        override fun restriction() = value
    }

    @Test
    fun carHomeMatchesItsGolden() = capture(CarRestrictions.unavailable(), "car-home-golden.png")

    @Test
    fun carDrivenDrivingMatchesItsGolden() = capture(FakeRestrictions(CarRestriction.Driving), "car-home-driving-golden.png")

    @Test
    fun carDrivenParkedMatchesItsGolden() = capture(FakeRestrictions(CarRestriction.Parked), "car-home-parked-golden.png")

    private fun capture(restrictions: CarRestrictions, name: String) {
        compose.setContent {
            OpenCodeAppTheme {
                CarHomeScreen(
                    drive = DriveClient(OpenCodeClient.testValue),
                    initialServer = null,
                    voice = CarVoiceInput { true },
                    speaker = CarSpeaker {},
                    restrictions = restrictions,
                )
            }
        }
        compose.waitForIdle()
        val actual = compose.onRoot().captureToImage().asAndroidBitmap()
        val goldenFile = File("src/test/resources/$name")
        val record = System.getProperty("car.golden.record") == "true" || !goldenFile.exists()
        if (record) {
            goldenFile.parentFile?.mkdirs()
            actual.compress(Bitmap.CompressFormat.PNG, 100, goldenFile.outputStream())
            throw AssertionError("Recorded $goldenFile (${actual.width}x${actual.height}); re-run to compare.")
        }
        val golden = BitmapFactory.decodeFile(goldenFile.absolutePath)
        assertEquals("golden width", golden.width, actual.width)
        assertEquals("golden height", golden.height, actual.height)
        val difference = difference(actual, golden)
        assertTrue("mean difference ${"%.2f".format(difference)}% is over 0.5%", difference <= 0.5)
    }

    /** Mean per-channel difference in percent, sampled every second pixel. */
    private fun difference(actual: Bitmap, golden: Bitmap): Double {
        var difference = 0L
        var channels = 0L
        for (y in 0 until golden.height step 2) {
            for (x in 0 until golden.width step 2) {
                val a = actual.getPixel(x, y)
                val g = golden.getPixel(x, y)
                difference += abs(Color.red(a) - Color.red(g)) +
                    abs(Color.green(a) - Color.green(g)) +
                    abs(Color.blue(a) - Color.blue(g))
                channels += 3 * 255
            }
        }
        return difference.toDouble() / channels * 100
    }
}
