package tc.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tc.engine.play.Fx
import tc.engine.play.FxTiming

/**
 * APP-258: how far the action playing has got, for both views. The running value counts only for the action and start it was started for:
 * the first frame of a new action is drawn before the effect that starts it, and must not show where the last one ended.
 */
internal class FxClock {
    private val progress = Animatable(1f)
    /** The action and start [progress] runs for. */
    private var owner by mutableStateOf<Triple<Int, Long?, Int>?>(null)
    private fun run(fx: Fx, start: Long?) = Triple(fx.id, start, fx.slowMs)

    private fun elapsed(start: Long?) = start?.let { uptimeMillis() - it } ?: 0L

    /** 0..1 of [fx], started at [start], in its normal time (APP-285: [progress] itself runs in real time); 1 with none. */
    fun at(fx: Fx?, start: Long?): Float = when {
        fx == null -> 1f
        owner == run(fx, start) -> fx.part(progress.value)
        else -> fx.part(FxTiming.resume(fx.ms, elapsed(start)) ?: 1f)
    }

    /** Runs [fx] from where it is to its end (APP-18: a pane that appears late resumes it). */
    suspend fun play(fx: Fx, start: Long?) {
        val el = elapsed(start)
        val from = FxTiming.resume(fx.ms, el)
        progress.snapTo(from ?: 1f)
        owner = run(fx, start)
        if (from != null) progress.animateTo(1f, tween(maxOf(1, (fx.ms - el).toInt()), easing = LinearEasing))
    }
}
