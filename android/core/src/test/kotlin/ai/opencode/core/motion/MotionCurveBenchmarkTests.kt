package ai.opencode.core.motion

import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Not a pass/fail test: prints the per-call cost of [MotionRole.curve] (time and allocated
 * bytes) to `build/motion-curve-benchmark.txt`, so the cache can be compared with the
 * uncached number.
 */
class MotionCurveBenchmarkTests {
    private val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private val calls = 1_000_000

    private fun run() {
        for (role in MotionRole.entries) {
            role.curve(MotionPhase.Enter, reduceMotion = false)
            role.curve(MotionPhase.Exit, reduceMotion = false)
            role.curve(MotionPhase.Enter, reduceMotion = true)
        }
    }

    private fun loop() {
        var i = 0
        while (i < calls) {
            val role = MotionRole.entries[i % MotionRole.entries.size]
            role.curve(if (i % 2 == 0) MotionPhase.Enter else MotionPhase.Exit, reduceMotion = i % 7 == 0)
            i += 1
        }
    }

    @Test
    fun curveCost() {
        repeat(30) { run() }
        val thread = Thread.currentThread().id
        val bytesBefore = bean.getThreadAllocatedBytes(thread)
        val started = System.nanoTime()
        loop()
        val nanos = System.nanoTime() - started
        val bytes = bean.getThreadAllocatedBytes(thread) - bytesBefore
        val bytesPerCall = bytes.toDouble() / calls
        // The curve cache: steady state allocates nothing.
        assertTrue("bytesPerCall=$bytesPerCall", bytesPerCall <= 8.0)
        val line = "calls=$calls nsPerCall=${"%.2f".format(Locale.US, nanos.toDouble() / calls)} " +
            "bytesPerCall=${"%.2f".format(Locale.US, bytesPerCall)}"
        File("build/motion-curve-benchmark.txt").apply { parentFile?.mkdirs() }.writeText(line + "\n")
        println(line)
    }
}
