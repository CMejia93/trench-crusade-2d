package tc.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import tc.engine.play.ActionTiming
import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.SeatDriver
import tc.engine.play.net.RemoteSession
import tc.engine.sim.Pos

/*
 * APP-118: what the match screen needs of a [GameDriver] beyond the interface. A game on this device ([InteractiveSession]) answers a question at once,
 * so the screen behaves exactly as when it called the session directly; a game in a Web Worker ([RemoteSession]) answers later, and the screen shows the
 * answer when it comes.
 */

/** The game itself when it runs on this device, its screen showing one seat of two people (APP-161) or not; null: it runs elsewhere. */
internal val GameDriver.local: InteractiveSession? get() = this as? InteractiveSession ?: (this as? SeatDriver)?.session

/** The pace a [RemoteSession] was last given (it keeps none it can be asked for). */
private val remotePaces = HashMap<GameDriver, Double>()

/** Animation length multiplier of this match: 1 normal, 0.5 fast, 0 none. */
internal var GameDriver.pace: Double
    get() = local?.pace ?: remotePaces[this] ?: Settings.pace
    set(v) {
        when (this) {
            is InteractiveSession -> this.pace = v
            is SeatDriver -> session.pace = v
            is RemoteSession -> { remotePaces[this] = v; setPace(v, Settings.endPauseMs, Settings.diceAnimation, Settings.leadMs) }
        }
    }

/** Sets the wait after an Activation ends ([Settings.endPauseMs]). */
internal fun GameDriver.setEndPause(ms: Int) {
    when (this) {
        is InteractiveSession -> endPauseMs = ms
        is SeatDriver -> session.endPauseMs = ms
        is RemoteSession -> setPace(pace, ms, Settings.diceAnimation, Settings.leadMs)
    }
}

/** APP-253: sets how long the dice wait for the camera ([Settings.leadMs]). */
internal fun GameDriver.setLead(ms: Int) {
    when (this) {
        is InteractiveSession -> leadMs = ms
        is SeatDriver -> session.leadMs = ms
        is RemoteSession -> setPace(pace, Settings.endPauseMs, Settings.diceAnimation, ms)
    }
}

/** The timings of the actions so far (APP-39); none for a game played elsewhere. */
internal fun GameDriver.timingsNow(): List<ActionTiming> = local?.timings?.toList().orEmpty()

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

/** APP-281: sets the developer dice on every seat played on this device; a match whose game is elsewhere (the web's Worker) has its own seat only. */
internal fun GameDriver.devDice(auto: Boolean = autoSuccess, pick: Boolean = pickDice) {
    val here = local
    if (here == null) { autoSuccess = auto; pickDice = pick } else for (side in here.seats) here.options(side).let { it.autoSuccess = auto; it.pickDice = pick }
}
