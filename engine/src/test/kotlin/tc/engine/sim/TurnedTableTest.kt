package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * SIM-48: every table of the collection that is made of twins (SCENARIOS-20: not one set piece by piece) is the same turned half way round (the validator's half-turn-symmetry), so the AI must play its left and its right
 * side alike. Each test plays a position and the same one turned, with the same dice, and compares what the AI does.
 */
class TurnedTableTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val a = Warband("a", listOf("lieutenant", "shock-trooper", "shock-trooper", "sniper-priest", "yeoman", "yeoman"))
    private val b = Warband("b", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher", "azeb-skirmisher"))
    private val tables = listOf(Maps.cinderShelf, Maps.gallowsRedoubt, Maps.barracksRow)

    private fun turned(w: Int, h: Int, p: Pos) = Pos(w - 1 - p.x, h - 1 - p.y, p.up)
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
        for (l in Maps.all.filter { it.mirror }) { val bd = Maps.board(l); assertEquals(bd.platformSpots.toSet(), bd.platformSpots.map { turned(bd, it) }.toSet(), l.name) }
    }

    /** MOVE-22, Rulebook p.15 (Model Placement) and p.19 (Moving through Openings): what a base can do in a cell it can do in the cell's twin, on the same point turned. */
    @Test fun `a base stands and passes in the same places turned, on every table`() {
        for (l in Maps.all.filter { it.mirror }) {
            val bd = Maps.board(l)
            val cells = (0 until bd.width).flatMap { x -> (0 until bd.height).flatMap { y -> bd.levels(x, y) } }
            for (mm in listOf(25, 32, 40, 50, 60)) {
                val map = bd.clearanceFor(mm); val what = "${l.name} ${mm}mm"
                for (c in cells) {
                    val d = turned(bd, c)
                    assertEquals(map.stopsIn(c), map.stopsIn(d), "$what stands in $c"); assertEquals(map.passesIn(c), map.passesIn(d), "$what passes in $c")
                    assertEquals(map.height(c), map.height(d), "$what height in $c")
                    val s = map.spot(c)
                    assertEquals(Pt(bd.width * Geometry.UNIT - s.x, bd.height * Geometry.UNIT - s.y, s.up), map.spot(d), "$what spot in $c")
                    for (n in bd.neighbors(c)) assertEquals(map.passesBetween(c, n), map.passesBetween(d, turned(bd, n)), "$what from $c to $n")
                }
            }
        }
    }

    /** MOVE-22: leaning toward another model or keeping clear of one, equal spots are settled from the cell's own half of the table. */
    @Test fun `a model takes the same spot of a cell turned, whatever it leans to and stands beside`() {
        for (l in tables) {
            val left = game(l, true); val right = game(l, false); val bd = left.board
            fun turned(p: Pt) = Pt(bd.width * Geometry.UNIT - p.x, bd.height * Geometry.UNIT - p.y, p.up)
            for (id in listOf(1, 6)) {
                val m = left.model(id); val n = right.model(id)
                for (y in 1 until bd.height - 1) for (x in 1 until bd.width - 1) {
                    val c = Pos(x, y); val d = turned(bd, c); val o = Pos(x + 1, y)
                    left.model(2).pos = o; right.model(2).pos = turned(bd, o)
                    right.model(2).at = turned(left.model(2).at)
                    for (to in listOf(null, Pt.centreOf(Pos(x, 0)), Pt.centreOf(Pos(0, y)), Pt.centreOf(Pos(x + 1, y + 1)))) {
                        assertEquals(left.ptOf(m, c, to)?.let(::turned), right.ptOf(n, d, to?.let(::turned)), "${l.name} model $id $c measured to $to")
                        assertEquals(left.standAt(c, m, to)?.let(::turned), right.standAt(d, n, to?.let(::turned)), "${l.name} model $id $c toward $to")
                    }
                }
            }
        }
    }

    /** MOVE-22: the middle objective is measured to its area, so setting a mine (Sultanate p.14) is worth the same from both sides. */
    @Test fun `a mine is worth the same turned`() {
        val w = 24; val h = 24; val middle = Pos(w / 2, h / 2)
        fun rect(x: Int, y: Int) = setOf(Pos(x, y), Pos(x + 1, y), Pos(x, y + 1), Pos(x + 1, y + 1))
        val sc = Scenario("t", "t", 5, morale = false, objectives = listOf(middle))
        var worth = 0
        for (px in 5..9 step 2) for (py in 3..19 step 4) for (ex in 1..10 step 3) for (ey in 0 until h) {
            val area = rect(w / 2 - 1, h / 2 - 1); val near = rect(px, py)
            val bd = Board(w, h, List(w * h) { i -> if (Pos(i % w, i / w).let { it in near || turned(w, h, it) in near }) Terrain.COVER else Terrain.OPEN },
                features = listOf(TerrainFeature("middle", FeatureKind.LANDMARK, "Middle", area, objectiveMarker = middle)))
            if (Pos(ex, ey) == Pos(px - 1, py) || Pos(ex, ey) in near) continue
            // the engineer stands on the enemy's side of the piece, so only the objective takes the enemy across it
            fun worthOf(turn: Boolean): Double {
                fun at(p: Pos) = if (turn) turned(bd, p) else p
                val g = GameState(data, bd, listOf(ModelState(0, 0, 0, data.model("combat-engineer"), at(Pos(px - 1, py))), ModelState(1, 1, 1, data.model("azeb-skirmisher"), at(Pos(ex, ey)))), 5, cache, scenario = sc)
                return HeuristicAi(Personality.BALANCED).mineWorth(g, g.models[0])
            }
            assertEquals(worthOf(false), worthOf(true), 1e-9, "piece at $px,$py, enemy at $ex,$ey"); if (worthOf(false) > 0) worth++
        }
        assertTrue(worth > 0)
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
