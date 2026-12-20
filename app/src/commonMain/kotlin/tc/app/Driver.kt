package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import tc.engine.play.ActionTiming
import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.net.RemoteSession
import tc.engine.sim.Pos

/*
 * APP-118: what the match screen needs of a [GameDriver] beyond the interface. A game on this device ([InteractiveSession]) answers a question at once,
 * so the screen behaves exactly as when it called the session directly; a game in a Web Worker ([RemoteSession]) answers later, and the screen shows the
 * answer when it comes.
 */

/** The pace a [RemoteSession] was last given (it keeps none it can be asked for). */
private val remotePaces = HashMap<GameDriver, Double>()

/** Animation length multiplier of this match: 1 normal, 0.5 fast, 0 none. */
internal var GameDriver.pace: Double
    get() = if (this is InteractiveSession) this.pace else remotePaces[this] ?: Settings.pace
    set(v) {
        when (this) {
            is InteractiveSession -> this.pace = v
            is RemoteSession -> { remotePaces[this] = v; setPace(v, Settings.endPauseMs, Settings.diceAnimation) }
        }
    }

/** Sets the wait after an Activation ends ([Settings.endPauseMs]). */
internal fun GameDriver.setEndPause(ms: Int) {
    when (this) {
        is InteractiveSession -> endPauseMs = ms
        is RemoteSession -> setPace(pace, ms, Settings.diceAnimation)
    }
}

/** The timings of the actions so far (APP-39); none for a game played elsewhere. */
internal fun GameDriver.timingsNow(): List<ActionTiming> = (this as? InteractiveSession)?.timings?.toList().orEmpty()

/** Takes the point attack or spell [id] at [at] when it is legal, as [InteractiveSession.shootPoint]. */
internal fun GameDriver.shootPoint(id: String, at: Pos, sin: Int) {
    if (this is InteractiveSession) { shootPoint(id, at, sin); return }
    query(Ask.pointAim(id, at, sin)) { pv -> pv.action?.let { act(it) } }
}

/** [ask]'s answer when the game gives it at once, else null (a game played elsewhere: the screen does without it). Errors give null too. */
internal fun <R> GameDriver.now(ask: Ask<R>): R? {
    var out: R? = null
    runCatching { query(ask) { out = it } }
    return out
}

/** Asks the game and calls [done] with the answer, at once or when it comes; an error in the question is dropped, as the screen did before. */
internal fun <R> GameDriver.ask(ask: Ask<R>, done: (R) -> Unit) { runCatching { query(ask, done) } }

/**
 * The answer to the question [ask] builds, kept while [keys] stay the same: [initial] until it comes (at once for a game on this device). [ask] null:
 * nothing to ask, [initial].
 */
@Composable
internal fun <R, T : R> rememberAsk(s: GameDriver, vararg keys: Any?, initial: R, ask: () -> Ask<T>?): R {
    val box: MutableState<R> = remember(s, *keys) {
        mutableStateOf(initial).also { b -> runCatching { ask() }.getOrNull()?.let { a -> s.ask(a) { b.value = it } } }
    }
    return box.value
}
