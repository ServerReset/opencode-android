package ai.opencode.core.ui

import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Not a pass/fail test: it prints the per-frame cost of [RollingNumberModel.frame] (time and
 * allocated bytes) to `build/rolling-number-benchmark.txt`, so an optimization can be compared
 * against the number before it.
 */
class RollingNumberBenchmarkTests {
    private object Metrics : RollingNumberMetrics {
        override val lineHeight = 40f
        override val ascender = 30f
        override fun advance(glyph: String): Float = if (glyph.length == 1 && glyph[0] in '0'..'9') 20f else 10f
    }

    private val style = RollingNumberStyle()
    private val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    /** 240 frames: about four seconds of a roll, past its settle. */
    private fun roll(frames: Int = 240) {
        val model = RollingNumberModel()
        model.sync("1,234,567", Locale.US, animated = false, style, 0.0)
        model.sync("1,234,568", Locale.US, animated = true, style, 0.0)
        var at = 0.0
        repeat(frames) {
            at += 1.0 / 60.0
            model.frame(at, Metrics, style, targetWidth = 200f, alignment = RollingNumberAlignment.Center)
        }
    }

    @Test
    fun frameCost() {
        repeat(20) { roll() }
        val thread = Thread.currentThread().id
        val bytesBefore = bean.getThreadAllocatedBytes(thread)
        val started = System.nanoTime()
        repeat(200) { roll() }
        val nanos = System.nanoTime() - started
        val bytes = bean.getThreadAllocatedBytes(thread) - bytesBefore
        val frames = 200 * 240
        val bytesPerFrame = bytes.toDouble() / frames
        // Guards the win from 2390.8 B; a frame that allocates more than this is a regression.
        assertTrue("bytesPerFrame=$bytesPerFrame", bytesPerFrame <= 1_800.0)
        val line = "frames=$frames nsPerFrame=${"%.1f".format(Locale.US, nanos.toDouble() / frames)} " +
            "bytesPerFrame=${"%.1f".format(Locale.US, bytesPerFrame)}"
        File("build/rolling-number-benchmark.txt").apply { parentFile?.mkdirs() }.writeText(line + "\n")
        println(line)
    }
}
