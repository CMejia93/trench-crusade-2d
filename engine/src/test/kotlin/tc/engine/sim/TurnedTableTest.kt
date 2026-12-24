package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-48: every table of the collection is the same turned half way round (the validator's half-turn-symmetry), so the AI must play its left and its right
 * side alike. Each test plays a position and the same one turned, with the same dice, and compares what the AI does.
 */
class TurnedTableTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val a = Warband("a", listOf("lieutenant", "shock-trooper", "shock-trooper", "sniper-priest", "yeoman", "yeoman"))
    private val b = Warband("b", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher", "azeb-skirmisher"))
    private val tables = listOf(Maps.cinderShelf, Maps.gallowsRedoubt, Maps.barracksRow)

    private fun turned(b: Board, p: Pos) = Pos(b.width - 1 - p.x, b.height - 1 - p.y, p.up)
    private fun game(l: MapLayout, aOnLeft: Boolean, sc: Scenario = Scenario.I) = Simulator.newGameUndeployed(data, cache, a, b, aOnLeft, sc.withMap(l))

    @Test fun `an objective is as far from a cell as from the same cell turned`() {
        for (l in tables) {
            val g = game(l, true); val bd = g.board
            fun nearest(p: Pos) = g.scenario.objectives.minOf { bd.objectiveSteps(it, p) }
            for (y in 0 until bd.height) for (x in 0 until bd.width) assertEquals(nearest(Pos(x, y)), nearest(turned(bd, Pos(x, y))), "${l.name} $x,$y")
            for (o in g.scenario.objectives) assertTrue(bd.objectiveArea(o).all { bd.objectiveSteps(o, it) == 0 })
        }
    }

    @Test fun `the platform spots are the same turned`() {
        for (l in Maps.all) { val bd = Maps.board(l); assertEquals(bd.platformSpots.toSet(), bd.platformSpots.map { turned(bd, it) }.toSet(), l.name) }
    }

    @Test fun `a model finds the same ways from the same place turned`() {
        for (l in tables) {
            val left = game(l, true); val right = game(l, false); val bd = left.board
            val walker = 1; var ways = 0
            for (y in 1 until bd.height step 5) for (x in 2 until bd.width - 2 step 3) {
                val p = Pos(x, y)
                if (!left.walkable(p, left.model(walker)) || !right.walkable(turned(bd, p), right.model(walker))) continue
                val (one, two) = listOf(left to p, right to turned(bd, p)).map { (g, at) -> g.model(walker).pos = at; g.allMovePlansFor(g.model(walker)) }
                fun routes(m: Map<Pos, GameState.Plan>, turn: Boolean) = m.map { (to, plan) -> (if (turn) turned(bd, to) else to) to (plan.cells.map { if (turn) turned(bd, it) else it } to plan.cum) }.toMap()
                assertEquals(routes(one, true), routes(two, false), "${l.name} from $p"); ways += one.size
            }
            assertTrue(ways > 1000, "${l.name}: $ways")
        }
    }

    @Test fun `the AI sets up the same warband on the same cells turned`() {
        for (l in tables) for (seed in 1L..4L) {
            val left = game(l, true); val right = game(l, false)
            for (g in listOf(left, right)) Deployment.run(g, SeededRng(seed), humanSide = null) { error("no human") }
            assertEquals(left.models.map { turned(left.board, it.pos) }, right.models.map { it.pos }, "${l.name} seed $seed")
        }
    }

    @Test fun `the AI makes the same first choice from the same place turned`() {
        for (l in tables) for (id in 0..10) {
            val picks = listOf(true, false).map { aOnLeft ->
                val g = game(l, aOnLeft); Deployment.run(g, SeededRng(2), humanSide = null) { error("no human") }
                g.startTurn(SeededRng(3)); g.beginActivation(g.model(id), SeededRng(4))
                g.board to HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(5))
            }
            val (bd, one) = picks[0]; val two = picks[1].second
            val want = when (one) { is Action.Move -> Action.Move(turned(bd, one.to)); is Action.Dash -> Action.Dash(turned(bd, one.to)); else -> one }
            assertEquals(want, two, "${l.name} model $id")
        }
    }
}
