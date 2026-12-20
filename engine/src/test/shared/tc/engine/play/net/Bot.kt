package tc.engine.play.net

import tc.engine.dice.SeededRng
import tc.engine.play.GameDriver
import tc.engine.play.Prompt
import tc.engine.play.answerSuggested
import tc.engine.sim.Action
import tc.engine.sim.Pos

/** A player that looks only at its prompt, so it plays the same from a local session and over the wire. */
class Bot(private val seed: Long) {
    private var rng = SeededRng(seed)
    private fun <T> pick(l: Collection<T>): T = l.elementAt(rng.nextInt(l.size))
    /** The cell nearest to an enemy, so the two warbands meet and there is something to roll for. */
    private fun toEnemy(d: GameDriver, cells: List<Pos>, seat: Int): Pos {
        val foes = d.state.models.filter { it.side != seat && it.alive && it.onTable }.map { it.pos }
        return cells.minBy { c -> foes.minOfOrNull { (it.x - c.x) * (it.x - c.x) + (it.y - c.y) * (it.y - c.y) } ?: 0 }
    }
    fun play(d: GameDriver, p: Prompt, seat: Int) {
        // the same prompt at the same point of the match gets the same answer, also when it is asked again after a line broke
        rng = SeededRng(seed + 31L * d.view.history.size + 100_003L * (d.view.rolls.lastOrNull()?.id ?: 0) + p::class.simpleName.hashCode() * 7L + (if (p is Prompt.Deploy) 7919L * p.remaining.size else 0L))
        when (p) {
            is Prompt.Deploy -> p.remaining.firstOrNull()?.takeIf { p.zoneOf(it).isNotEmpty() && !p.redeploy }?.let { d.deploy(it, pick(p.zoneOf(it).sortedWith(compareBy({ c -> c.y }, { c -> c.x }))), seat = seat) } ?: d.deployRest(seat)
            is Prompt.PickModel -> d.chooseModel(pick(p.candidates), seat)
            is Prompt.PickAction -> {
                val hits = (p.charges + p.fights + p.shoots).map { it.action }
                val moves = p.moveCells.sortedWith(compareBy({ it.y }, { it.x }))
                d.act(if (d.view.history.size > 600) Action.End else if (hits.isNotEmpty() && rng.nextInt(4) > 0) pick(hits) else if (moves.isNotEmpty() && rng.nextInt(5) > 0) Action.Move(if (rng.nextInt(4) > 0) toEnemy(d, moves, seat) else pick(moves)) else Action.End, seat)
            }
            else -> d.answerSuggested(p, seat)
        }
    }
}
