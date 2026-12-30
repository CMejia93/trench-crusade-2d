package tc.app

import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tc.engine.i18n.Tr
import tc.engine.play.Cue
import tc.engine.play.Fx
import tc.engine.play.SoundCues
import tc.engine.play.ViewState
import tc.engine.sim.Board
import kotlin.random.Random

/*
 * APP-244 (docs/plans/2026-12-26-app-244-sound-effects.md): the sound effects. The files are in app/src/main/assets/sounds, made by tools/sounds/prepare.py;
 * the engine says what an action sounds like and when (SoundCues), each platform plays a file (SoundOut).
 */

/** What plays a sound file on this device. */
interface SoundOut {
    /** Plays [name] (a file without its extension) at [volume] (0 to 1), [rate] times as fast; a file that is not loaded yet is skipped, never played late. */
    fun play(name: String, volume: Float, rate: Float)
    /** Stops everything that sounds now. */
    fun quiet()
}

/** The sounds of the interface. */
internal enum class UiSound(val file: String) { TAP("tap"), CONFIRM("confirm"), BACK("back"), REFUSE("refuse"), YOUR_TURN("your-turn"), VICTORY("victory"), DEFEAT("defeat") }

object Sounds {
    /** What plays them; null: this device makes no sound (tests, or one that cannot). */
    var out: SoundOut? = null

    /** The cues with more than one file, `<cue>-1.ogg` up to this number; the others have one, `<cue>-1.ogg`. */
    internal val VARIANTS: Map<String, Int> = mapOf(
        "dice-roll" to 2, "dice-land" to 3, "step" to 3, "step-heavy" to 3, "pistol" to 3, "rifle" to 3, "burst" to 3, "stab" to 3, "slash" to 3, "blunt" to 3,
        "explosion" to 2, "miss" to 3, "armour" to 3, "wound" to 3, "death" to 3,
    )
    internal val CUES: Set<String> get() = SoundCues.NAMES + UiSound.entries.map { it.file }
    /** Every file, without its extension. */
    internal val FILES: List<String> get() = CUES.flatMap { c -> (1..(VARIANTS[c] ?: 1)).map { "$c-$it" } }.sorted()

    /** At most this many at once; past it [first] ones take the place of the oldest other one. */
    const val AT_ONCE = 8
    private val FIRST = setOf("death", "explosion", "cannon")
    /** Whether [file] goes before the rest. */
    fun first(file: String): Boolean = file.substringBeforeLast('-') in FIRST

    /** The steps of the two volume options: Off, Low, Medium, High. */
    private val LEVELS = floatArrayOf(0f, 0.3f, 0.6f, 1f)
    private val last = HashMap<String, Int>()

    private fun play(cue: String, level: Int, volume: Float = 1f) {
        val v = LEVELS[level.coerceIn(LEVELS.indices)] * volume
        if (v <= 0f) return
        val o = out ?: return
        // another one than last time, a little higher or lower, so a row of steps or shots does not sound like a machine
        val n = VARIANTS[cue] ?: 1
        val i = if (n == 1) 1 else (1..n).filter { it != last[cue] }.random()
        last[cue] = i
        o.play("$cue-$i", v, 0.94f + Random.nextFloat() * 0.12f)
    }

    /** A sound of the units or the dice. */
    fun unit(cue: String, volume: Float = 1f) = play(cue, Settings.unitSound, volume)

    // One press makes one sound: a button's tap gives way to what the press did (confirm, refuse...), whichever of the two is told first.
    private var lastUi = Long.MIN_VALUE / 2
    internal const val ONE_PRESS_MS = 150L
    internal fun ui(s: UiSound) {
        val now = uptimeMillis()
        if (s == UiSound.TAP && now - lastUi < ONE_PRESS_MS) return
        lastUi = now
        play(s.file, Settings.uiSound)
    }
    /** A press on a button: told after what the button does, so its own sound, if it has one, is the one heard. */
    fun tapped() = postToUi { ui(UiSound.TAP) }
    /** For a test: forgets the last press. */
    internal fun fresh() { lastUi = Long.MIN_VALUE / 2; last.clear() }

    /** The sound of a match that ended as [summary] says ([tc.engine.play.Prompt.GameOver]); a draw has none. */
    internal fun ending(summary: String): UiSound? = when {
        summary.startsWith(Tr.t("prompt.draw")) -> null
        summary.startsWith(Tr.t("prompt.the_ai_wins")) || summary.startsWith(Tr.t("prompt.your_opponent_wins")) -> UiSound.DEFEAT
        else -> UiSound.VICTORY
    }
}

/** [inner] (the theme's ripple) with a tap's sound as the press is let go; a press that turns into a scroll is cancelled, and silent. */
internal data class TapSound(val inner: IndicationNodeFactory) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, inner.create(interactionSource))
    private class Node(private val source: InteractionSource, inner: DelegatableNode) : DelegatingNode() {
        init { delegate(inner); delegate(Ring(source)) }
        override fun onAttach() { coroutineScope.launch { source.interactions.collect { if (it is PressInteraction.Release) Sounds.tapped() } } }
    }
}

/** APP-274: [FocusRing] on what has the focus; a node of its own, so the ripple still draws. */
private class Ring(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private var focused = false
    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                if (it is FocusInteraction.Focus) { focused = true; invalidateDraw() } else if (it is FocusInteraction.Unfocus) { focused = false; invalidateDraw() }
            }
        }
    }
    override fun ContentDrawScope.draw() { drawContent(); if (focused && FocusRing.shown) focusOutline() }
}

/**
 * Plays the sounds of the animations of one match ([SoundCues]), each once, at its moment. An animation the screen drops early (your own move in 3D, cut short
 * while the figure walks on) sounds to its end; the next one, or [stop], ends it. [now] and [sleep]: the clock (a test has its own).
 */
internal class SoundRun(private val scope: CoroutineScope, private val now: () -> Long = ::uptimeMillis, private val sleep: suspend (Long) -> Unit = { delay(it) }) {
    private var job: Job? = null
    private var id = 0
    private var slow = 0
    private var left: List<Cue> = emptyList()

    /** The animation [fx], which began at [startedAt] (uptime ms). The same one with an earlier start (a tap landed its dice) goes on from there; APP-285: so does the same one at another speed. */
    fun play(fx: Fx, startedAt: Long, view: ViewState, board: Board) {
        if (fx.id != id || fx.slowMs != slow) {
            val on = fx.id == id
            id = fx.id; slow = fx.slowMs
            left = runCatching { SoundCues.of(fx, view, board) }.getOrDefault(emptyList()).let { l -> if (on) l.filter { startedAt + it.atMs > now() } else l }
        }
        job?.cancel()
        job = scope.launch {
            while (left.isNotEmpty()) {
                val c = left.first(); val wait = startedAt + c.atMs - now()
                if (wait > 0) sleep(wait)
                left = left.drop(1)
                if (now() - startedAt - c.atMs <= LATE_MS) Sounds.unit(c.name, c.volume)
            }
        }
    }

    private val clocks = ArrayList<DiceClock>()
    /** Dice with no animation (a failed Dash, a roll before a question): [clock]'s own steps. A clock already told of is left alone. */
    fun dice(clock: DiceClock) {
        if (clocks.any { it === clock }) return
        clocks += clock
        if (!clock.rolling(now())) return
        scope.launch {
            for (s in clock.beat.steps) if (s.land > s.start) for ((name, at) in listOf("dice-roll" to s.start, "dice-land" to s.land)) {
                // a tap may bring the moment forward: looked at again every [LOOK_MS]
                while (true) { val wait = clock.start + at - now(); if (wait <= 0) break; sleep(minOf(wait, LOOK_MS)) }
                if (now() - clock.start - at <= LATE_MS) Sounds.unit(name)
            }
        }
    }
    /** [clock] goes with an animation, whose sounds have its dice. */
    fun known(clock: DiceClock) { if (clocks.none { it === clock }) clocks += clock }

    fun stop() { job?.cancel(); left = emptyList() }

    companion object {
        /** A sound later than this (a pause, a hidden tab) is dropped, so nothing bursts out all at once. */
        const val LATE_MS = 100L
        private const val LOOK_MS = 40L
    }
}
