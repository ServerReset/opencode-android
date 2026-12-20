package ai.opencode.feature.transcript.user

import ai.opencode.core.motion.rememberReduceMotion
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.feature.media.TranscriptMetrics
import ai.opencode.feature.transcript.TranscriptTunables
import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * A message an agent sent (Voice, the delegator, another session, a parent spawning a subagent)
 * arriving and settling: the bubble fades in on the standard reveal, to exactly the plain bubble. Under Reduce Motion it only fades in. Messages typed or dictated on this phone
 * never reveal.
 */
object AgentMessageReveal {
    @Immutable
    data class Frame(
        /** The light envelope, 0...1. */
        val light: Double = 0.0,
        /** The bubble's fill, its labels, and the Voice badge. */
        val body: Double = 1.0,
        val text: Double = 1.0,
    ) {
        companion object {
            val rest = Frame()
        }
    }

    val rise: Double get() = TranscriptTunables.agentGlowRise
    const val halfLife = 0.18
    const val slowHalfLife = 0.32
    const val slowShare = 0.22
    const val fadeIn = 0.14
    const val textStart = 0.06
    const val textDuration = 0.2
    /** About 1.39 s: the light below 2% of its peak, then a final ease to zero. */
    val duration: Double get() = TranscriptTunables.agentGlowDuration

    /**
     * The clock arrivals are recorded on and the reveal samples: seconds on the monotonic clock
     * Compose's frame times use (`System.nanoTime`), so a frame's `withFrameNanos` time compares
     * directly with an arrival.
     */
    fun now(): Double = System.nanoTime() / 1e9

    /** 0 → 1 at [rise], then the two-half-life decay. */
    fun envelope(t: Double): Double {
        val rise = this.rise
        if (t <= 0) return 0.0
        if (t < rise) return cubic(t / max(0.001, rise))
        val x = t - rise
        return (1 - slowShare) * 2.0.pow(-x / halfLife) + slowShare * 2.0.pow(-x / slowHalfLife)
    }

    /** Android has no lab argument, so real time. */
    const val timeScale = 1.0

    /** Under Reduce Motion the light stays off: the bubble only fades in. */
    fun frame(t: Double, reduceMotion: Boolean = false): Frame {
        if (t >= duration) return Frame.rest
        val light = if (reduceMotion) 0.0 else envelope(t) * (1 - smootherstep(duration - 0.22, duration, t))
        return Frame(light = light, body = cubic(t / fadeIn), text = cubic((t - textStart) / textDuration))
    }

    private fun cubic(x: Double): Double = 1 - (1 - min(1.0, max(0.0, x))).pow(3)

    private fun smootherstep(a: Double, b: Double, x: Double): Double {
        val t = min(1.0, max(0.0, (x - a) / (b - a)))
        return t * t * t * (t * (6 * t - 15) + 10)
    }
}

/**
 * When each agent's message arrived, so its reveal plays once, on arrival. The list owns it and
 * hands each row its arrival as a value: a recycled or recomposed row reads the same clock, and a
 * message it never saw arrive (opening a session, a page of history) has no reveal. Times are
 * [AgentMessageReveal.now] seconds. Main thread only.
 */
class TranscriptAgentMessageReveal {
    private val arrivals = mutableMapOf<String, Double>()

    /** Records [messageID] arriving at [time]; false if it was already seen. */
    fun arrive(messageID: String, time: Double = AgentMessageReveal.now()): Boolean {
        if (arrivals.containsKey(messageID)) return false
        arrivals[messageID] = time
        return true
    }

    fun arrival(of: String): Double? = arrivals[of]

    /** The lab's Replay Reveal. */
    fun replay(messageID: String, time: Double = AgentMessageReveal.now()) {
        arrivals[messageID] = time
    }
}

/**
 * Samples the reveal each frame while it runs, then rests: a finished or absent reveal draws
 * [AgentMessageReveal.Frame.rest], which is the plain bubble.
 */
@Composable
fun AgentMessageRevealClock(arrival: Double?, content: @Composable (AgentMessageReveal.Frame) -> Unit) {
    val reduceMotion = rememberReduceMotion()
    val scale = AgentMessageReveal.timeScale
    fun sample(now: Double): AgentMessageReveal.Frame {
        val start = arrival ?: return AgentMessageReveal.Frame.rest
        if (now >= start + AgentMessageReveal.duration * scale) return AgentMessageReveal.Frame.rest
        return AgentMessageReveal.frame((now - start) / scale, reduceMotion)
    }
    var frame by remember(arrival, reduceMotion) { mutableStateOf(sample(AgentMessageReveal.now())) }
    LaunchedEffect(arrival, reduceMotion) {
        val start = arrival ?: return@LaunchedEffect
        val ends = start + AgentMessageReveal.duration * scale
        while (true) {
            val now = withFrameNanos { it / 1e9 }
            frame = sample(now)
            if (now >= ends) break
        }
    }
    content(frame)
}
