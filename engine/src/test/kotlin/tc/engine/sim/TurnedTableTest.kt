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
    private val tables = Maps.generated.take(3)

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

    /** SIM-70: what blocks sight over the cells, such as a rafter or a chimney, is the same for both sides. */
    @Test fun `the solid parts of terrain are the same turned`() {
        for (l in Maps.all.filter { it.mirror }) {
            val bd = Maps.board(l); val w = bd.width; val h = bd.height; fun r(v: Double) = Math.round(v * 1e6)
            fun ends(p: SolidPart, turn: Boolean) = listOf(listOf(p.x0, p.z0, p.foot0, p.top0), listOf(p.x1, p.z1, p.foot1, p.top1)).map { (x, z, f, t) -> listOf(r(if (turn) w - x else x), r(if (turn) h - z else z), r(f), r(t)) }.toSet()
            val parts = bd.solidParts?.all.orEmpty()
            assertEquals(emptySet(), parts.map { Triple(it.kind, r(it.thick), ends(it, false)) }.toSet() - parts.map { Triple(it.kind, r(it.thick), ends(it, true)) }.toSet(), l.name)
        }
    }

    /** SIM-69: and so are its obstacles: a line one of them stops is stopped the same turned. */
    @Test fun `the obstacles block the same lines turned`() {
        for (l in Maps.all.filter { it.mirror }) {
            val bd = Maps.board(l); val w = bd.width.toDouble(); val h = bd.height.toDouble(); val rnd = kotlin.random.Random(5)
            val cells = (0 until bd.height).flatMap { y -> (0 until bd.width).flatMap { x -> bd.levels(x, y).filter { bd.obstacleAt(it) > 0 } } }; var stopped = 0
            repeat(4000) { k ->
                val p = cells[k % cells.size]; val x = p.x + rnd.nextDouble(); val z = p.y + rnd.nextDouble(); val y = bd.groundAt(p) + bd.obstacleAt(p) * rnd.nextDouble(0.1, 1.1); val way = rnd.nextDouble() * 6.28; val dx = kotlin.math.cos(way); val dz = kotlin.math.sin(way)
                val one = Sight.blocker(bd, x - dx, z - dz, y, x + dx, z + dz, y) >= 0; if (one) stopped++
                assertEquals(one, Sight.blocker(bd, w - x + dx, h - z + dz, y, w - x - dx, h - z - dz, y) >= 0, "${l.name}: ${bd.lookAt(p)} at $p, turned ${turned(bd, p)}")
            }
            assertTrue(stopped in 400..3990, "${l.name}: $stopped")
        }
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

    // ---------- SIM-63: III Relic Hunt (Rulebook p.81). Its Reliquaries are twins two by two: 1 and 2, 3 and 4, 5 and 6 ----------

    private val relicTables = tables + Battlefields.pilgrimShrine
    private fun turned(b: Board, p: Pt) = Pt(b.width * Geometry.UNIT - p.x, b.height * Geometry.UNIT - p.y, p.up)
    private fun hunt(l: MapLayout, aOnLeft: Boolean, one: Warband = a, two: Warband = b) =
        Simulator.newGameUndeployed(data, cache, one, two, aOnLeft, Scenario.III.withMap(l)).also { it.placeRelics() }
    private fun twin(i: Int) = i xor 1
    private fun cells(b: Board) = (0 until b.width).flatMap { x -> (0 until b.height).flatMap { y -> b.levels(x, y) } }

    @Test fun `a Reliquary is as high as its twin`() {
        for (l in relicTables) { val g = hunt(l, true); for (i in g.scene.markers.indices) assertEquals(g.scene.markers[i].height, g.scene.markers[twin(i)].height, "${l.name} Reliquary ${i + 1}") }
    }

    @Test fun `a Reliquary is as near a base of any size as its twin is turned`() {
        val sizes = Warband("sizes", listOf("azeb-skirmisher", "mech-infantry", "anchorite-shrine"))
        for (l in relicTables) {
            val left = hunt(l, true, sizes, sizes); val right = hunt(l, false, sizes, sizes); val bd = left.board; var stood = 0
            assertEquals(listOf(25, 40, 60), left.models.take(3).map { it.def.baseMm })
            for (id in 0..2) {
                val m = left.model(id); val n = right.model(id); val map = bd.clearanceFor(m.def.baseMm)
                for (c in cells(bd)) {
                    if (!map.stopsIn(c)) continue
                    m.pos = c; n.pos = turned(bd, c); stood++
                    for (i in left.scene.markers.indices) assertEquals(left.markerGap(m, left.scene.markers[i]), right.markerGap(n, right.scene.markers[twin(i)]), 1e-9, "${l.name} ${m.def.baseMm}mm in $c, Reliquary ${i + 1}")
                }
            }
            assertTrue(stood > 1000)
        }
    }

    @Test fun `the AI wants a Reliquary as much as its twin turned, with a friend by it or not`() {
        val list = Warband("c", listOf("lieutenant", "anchorite-shrine", "mech-infantry"))
        for (l in relicTables) for (friend in listOf(-1, 1, 2)) {
            val left = hunt(l, true, list, b); val right = hunt(l, false, list, b); val bd = left.board
            val spots = if (friend < 0) listOf(null) else left.scene.markers.flatMap { k -> bd.clearanceFor(left.model(friend).def.baseMm).let { map -> cells(bd).filter { cheb(it, k.at.cell) <= 3 && map.stopsIn(it) } } }
            for (s in spots) {
                if (s != null) { left.model(friend).pos = s; right.model(friend).pos = turned(bd, s) }
                val one = left.goals(left.model(0)); val two = right.goals(right.model(0))
                for (i in one.indices) {
                    assertEquals(one[i].on, two[twin(i)].on, 1e-9, "${l.name} Reliquary ${i + 1}, model $friend in $s")
                    if (s == null) for (c in cells(bd)) assertEquals(one[i].steps(c), two[twin(i)].steps(turned(bd, c)), "${l.name} Reliquary ${i + 1} from $c")
                }
            }
        }
    }

    @Test fun `the AI makes the same first choice in Relic Hunt from the same place turned`() {
        for (l in relicTables) for (turn in listOf(1, 2, 4)) for (id in 0..10) {
            val picks = listOf(true, false).map { aOnLeft ->
                val g = Simulator.newGameUndeployed(data, cache, a, b, aOnLeft, Scenario.III.withMap(l))
                Deployment.run(g, SeededRng(2), humanSide = null) { error("no human") }
                // in the middle Turns the two sides stand further up the table
                for (m in g.models) if (m.onTable && turn > 1) { val d = (if (Deployment.isLeft(g, m.side)) 1 else -1) * 3 * turn; Pos(m.pos.x + d, m.pos.y).let { p -> if (g.walkable(p, m)) m.pos = p } }
                for (t in 1 until turn) { g.startTurn(SeededRng(3L + t)); g.endTurn(SeededRng(30L + t)) }
                g.startTurn(SeededRng(3)); if (!g.model(id).onTable) return@map g.board to null
                g.beginActivation(g.model(id), SeededRng(4))
                g.board to HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(5))
            }
            val (bd, one) = picks[0]; val two = picks[1].second
            val want = when (one) {
                is Action.Move -> Action.Move(turned(bd, one.to)); is Action.Dash -> Action.Dash(turned(bd, one.to))
                is Action.Cast -> if (one.spell == CLAIM_RELIC) one.copy(cmd = "${twin(one.cmd.toInt())}") else one
                else -> one
            }
            assertEquals(want, two, "${l.name} Turn $turn model $id")
        }
    }

    @Test fun `reinforcements may come on, and the AI brings them on, at the same points turned (p81)`() {
        val list = Warband("d", listOf("lieutenant", "yeoman", "mech-infantry", "anchorite-shrine"))
        for (l in relicTables) {
            val left = hunt(l, true, list, list); val right = hunt(l, false, list, list); val bd = left.board
            for (g in listOf(left, right)) for (m in g.models) m.holdBack()
            for (id in 0..3) {
                val one = left.reinforcementSpots(left.model(id)); val two = right.reinforcementSpots(right.model(id)); val what = "${l.name} ${left.model(id).def.baseMm}mm"
                assertTrue(one.isNotEmpty() && two.isNotEmpty(), what)
                assertEquals(turned(bd, left.aiReinforcement(mapOf(left.model(id) to one)).pt!!), right.aiReinforcement(mapOf(right.model(id) to two)).pt, what)
            }
        }
    }

    @Test fun `the points reinforcements may come on at are the same turned (p81)`() {
        val list = Warband("d", listOf("lieutenant", "yeoman", "mech-infantry", "anchorite-shrine"))
        for (l in relicTables) {
            val left = hunt(l, true, list, list); val right = hunt(l, false, list, list); val bd = left.board
            for (g in listOf(left, right)) for (m in g.models) m.holdBack()
            for (id in 0..3) {
                val one = left.reinforcementSpots(left.model(id)).values.flatten().map { turned(bd, it) }.toSet(); val two = right.reinforcementSpots(right.model(id)).values.flatten().toSet()
                assertEquals(emptyList(), ((one - two) + (two - one)).take(6), "${l.name} ${left.model(id).def.baseMm}mm, ${one.size} and ${two.size}")
            }
        }
    }
}
