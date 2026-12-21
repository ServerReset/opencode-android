package ai.opencode.feature.transcript.user

import ai.opencode.core.motion.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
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
 * arriving: on the standard effects spring its fill fades in, then its text. Messages typed or
 * dictated on this phone never reveal.
 */
object AgentMessageReveal {
    @Immutable
    data class Frame(
        /** The bubble's fill, its labels, and the Voice badge. */
        val body: Float = 1f,
        val text: Float = 1f,
    ) {
        companion object {
            val rest = Frame()
        }
    }

    /** How long after arrival a reveal still plays; older arrivals are already at rest. */
    const val windowSeconds = 1.0
    /** The text lags the fill by this much (ms). */
    const val textDelayMillis = 60L

    /**
     * The clock arrivals are recorded on: seconds on the monotonic clock
     * Compose's frame times use (`System.nanoTime`).
     */
    fun now(): Double = System.nanoTime() / 1e9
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
 * Plays the arrival reveal once on the scheme's effects spring (fill, then text lagging it),
 * then rests: a finished or absent reveal draws [AgentMessageReveal.Frame.rest], the plain bubble.
 * An arrival already older than the reveal window starts at rest, so recycled rows don't replay.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AgentMessageRevealClock(arrival: Double?, content: @Composable (AgentMessageReveal.Frame) -> Unit) {
    if (arrival == null) {
        content(AgentMessageReveal.Frame.rest)
        return
    }
    val reduceMotion = rememberReduceMotion()
    val effects = androidx.compose.material3.MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val startAtRest = remember(arrival) { AgentMessageReveal.now() - arrival > AgentMessageReveal.windowSeconds }
    val body = remember(arrival) { Animatable(if (startAtRest) 1f else 0f) }
    val text = remember(arrival) { Animatable(if (startAtRest) 1f else 0f) }
    LaunchedEffect(arrival, reduceMotion) {
        if (startAtRest) return@LaunchedEffect
        if (reduceMotion) {
            body.snapTo(1f)
            text.snapTo(1f)
        } else {
            launch { body.animateTo(1f, effects) }
            launch {
                delay(AgentMessageReveal.textDelayMillis)
                text.animateTo(1f, effects)
            }
        }
    }
    content(AgentMessageReveal.Frame(body = body.value, text = text.value))
}
