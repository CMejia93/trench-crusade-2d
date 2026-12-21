package tc.app

import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.GhostPaths
import tc.engine.play.InteractiveSession
import tc.engine.play.PathView
import tc.engine.sim.Pt

/**
 * APP-118 part 3: lays and changes the path of ghosts ([GhostPaths]) in a game that may answer later. A game on this device answers each question at once and
 * [lay] is done before it returns, as before. A game in a Web Worker does not: a step whose answer is missing is dropped, the question is asked, and the step
 * is made again when the answer is here. The steps follow one another, each on the path the one before it left; of several drags waiting only the last is made.
 */
internal class PathLayer(private val s: GameDriver) {
    private class Key(val points: List<Pt>, val dash: Boolean, val ring: Boolean) {
        override fun equals(other: Any?) = other is Key && points == other.points && dash == other.dash && ring == other.ring
        override fun hashCode() = (points.hashCode() * 31 + dash.hashCode()) * 31 + ring.hashCode()
    }
    private class Missing(val key: Key) : Exception()
    private class Answer(val path: PathView?, val ring: List<List<Pt>>)
    private class Step(val drag: Boolean, val run: () -> Unit)

    private val here = s is InteractiveSession
    private val known = HashMap<Key, Answer>()      // the answers of the step under way
    private val steps = ArrayDeque<Step>()
    private var round = 0                           // a reset, or the next step, makes a late answer worthless
    private var askedAt = 0L
    private val ghosts = GhostPaths({ p, d -> find(p, d, false).path }, { p, d -> find(p, d, true).ring })

    /** A step is not finished: the path on screen is about to change. */
    val busy: Boolean get() = steps.isNotEmpty()

    /** Another prompt: what was being laid is over. */
    fun reset() { steps.clear(); known.clear(); round++ }

    private fun find(points: List<Pt>, dash: Boolean, ring: Boolean): Answer {
        val k = Key(points, dash, ring)
        known[k]?.let { return it }
        if (!here) throw Missing(k)
        var a = Answer(null, emptyList())
        s.ask(Ask.path(points, dash, remaining = ring)) { a = Answer(it.path, it.remaining.orEmpty()) }
        return a
    }

    /** [make] works out a new path (it may be run more than once: it only reads); [done] gets it. */
    fun <R> lay(make: GhostPaths.() -> R, drag: Boolean = false, done: (R) -> Unit) {
        if (here) { done(ghosts.make()); return }
        if (busy && uptimeMillis() - askedAt > STUCK_MS) reset()   // the game never answered (it refused the question)
        if (drag && steps.size > 1 && steps.last().drag) steps.removeLast()
        steps.addLast(Step(drag) { done(ghosts.make()) })
        if (steps.size == 1) go()
    }

    private fun go() {
        while (true) {
            val step = steps.firstOrNull() ?: return
            try { step.run() } catch (m: Missing) { ask(m.key); return }
            if (steps.firstOrNull() === step) steps.removeFirst()
            known.clear(); round++
        }
    }
    private fun ask(k: Key) {
        val mine = round
        askedAt = uptimeMillis()
        s.ask(Ask.path(k.points, k.dash, remaining = k.ring)) {
            if (mine == round) { known[k] = Answer(it.path, it.remaining.orEmpty()); go() }
        }
    }

    private companion object { const val STUCK_MS = 3000L }
}
