package ai.opencode.feature.session.agentactivity

import ai.opencode.feature.session.AgentActivity
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Not a pass/fail test: prints the per-frame cost of [ActivityGyro.render] and of
 * [ActivityGyro.renderInto] with a kept field (time and allocated bytes) to
 * `build/gyro-render-benchmark.txt`.
 */
class GyroRenderBenchmarkTests {
    private val frames = 20_000
    private val cells = GyroCell.seven

    private fun measure(label: String, bean: com.sun.management.ThreadMXBean, budget: Double, block: () -> Unit): String {
        val thread = Thread.currentThread().id
        val bytesBefore = bean.getThreadAllocatedBytes(thread)
        val started = System.nanoTime()
        repeat(frames) { block() }
        val nanos = System.nanoTime() - started
        val bytes = bean.getThreadAllocatedBytes(thread) - bytesBefore
        val bytesPerFrame = bytes.toDouble() / frames
        assertTrue("$label bytesPerFrame=$bytesPerFrame", bytesPerFrame <= budget)
        return "$label frames=$frames cells=${cells.size} " +
            "nsPerFrame=${"%.1f".format(Locale.US, nanos.toDouble() / frames)} " +
            "bytesPerFrame=${"%.1f".format(Locale.US, bytesPerFrame)}"
    }

    @Test
    fun renderCost() {
        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

        val fresh = ActivityGyro(AgentActivity.tool)
        repeat(500) { fresh.render(cells, 1.0 / 60.0) }
        val render = measure("render", bean, budget = 4_000.0) { fresh.render(cells, 1.0 / 60.0) }

        val into = ActivityGyro(AgentActivity.tool)
        val field = GyroField(mutableListOf(), 0.0, emptyMap())
        repeat(500) { into.renderInto(cells, 1.0 / 60.0, field) }
        val renderInto = measure("renderInto", bean, budget = 1_000.0) { into.renderInto(cells, 1.0 / 60.0, field) }

        val text = render + "\n" + renderInto + "\n"
        File("build/gyro-render-benchmark.txt").apply { parentFile?.mkdirs() }.writeText(text)
        println(text)
    }
}
