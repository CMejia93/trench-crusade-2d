package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * MOVE-11, Rulebook p.19, Climbing & Jumping: a model climbing a sheer surface "must have enough movement to clear the entire surface"; placing it on the
 * top is free. Terrain up to 1" high and Trench Walls up to 3" are Open terrain. Wherever on the top the base is put down, the climb costs its height.
 */
class ClimbCostTest {
    private val data = TestShared.data

    /** Ground on columns 0-4, a platform [high]" up from column 5; with [trench] a trench's floor and its bank. */
    private fun board(high: Int, ladders: Set<Pos> = emptySet(), trench: Boolean = false): Board {
        val w = 12; val h = 7
        val bank = (0 until w * h).filter { it % w >= 5 }.map { Pos(it % w, it / w) }.toSet()
        return Board(w, h, List(w * h) { i -> if (trench && i % w < 5) Terrain.TRENCH else Terrain.OPEN }, List(w * h) { i -> if (i % w >= 5) high else 0 }, ladders = ladders,
            features = if (trench) listOf(TerrainFeature(Maps.ZONE_PARAPET_ID + "1-a", FeatureKind.RAISED_GROUND, "Parapet", bank)) else emptyList())
    }

    private fun game(b: Board, id: String = "janissary", at: Pos = Pos(4, 3)): GameState {
        val m = ModelState(0, 0, 0, data.model(id), at)
        return GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(m) }
    }

    /** What a drag onto each legal point of the first cell of the top costs. */
    private fun dragCosts(g: GameState, to: Pos = Pos(5, 3)): List<Int> {
        val m = g.models[0]
        return g.board.clearanceFor(g.baseMm(m)).lattice(to).mapNotNull { g.reachAt(m, it, 600) }.also { assertTrue(it.isNotEmpty(), "somewhere to stand") }
    }

    @Test fun `p19 a tap on the top of a sheer surface costs its height`() {
        for (high in 2..6) assertEquals(high * 100, game(board(high)).let { it.movePlanH(it.models[0], Pos(5, 3), budget = 600) }!!.len, "$high\"")
    }

    @Test fun `p19 a drag onto the top never costs less than its height`() {
        for (high in 2..4) for (c in dragCosts(game(board(high)))) assertTrue(c >= high * 100, "$high\" climbed for $c hundredths")
    }

    @Test fun `p19 a drag up a ladder costs its height too`() {
        for (c in dragCosts(game(board(3, ladders = setOf(Pos(5, 3)))))) assertTrue(c >= 300, "3\" ladder for $c hundredths")
    }

    @Test fun `p19 a low step is Open terrain and costs only its length`() {
        val g = game(board(1))
        assertEquals(100, g.movePlanH(g.models[0], Pos(5, 3), budget = 600)!!.len)
        assertTrue(dragCosts(g).all { it < 200 })
    }

    /** MOVE-23 (Christian, 2026-12-26): a trench wall is Open terrain (p.19), so no roll, but going up it uses its height in movement, as a ladder does (MOVE-5). */
    @Test fun `p19 a trench wall costs its height going up and its length going down, with no roll`() {
        for (high in 2..3) {
            val g = game(board(high, trench = true)); val m = g.models[0]
            for (dash in listOf(false, true)) {
                val plan = assertNotNull(g.movePlanH(m, Pos(5, 3), budget = 600, dash = dash))
                assertEquals(high * 100, plan.len, "$high\" up, dash $dash")
                assertTrue(g.planHazards(m, plan).isEmpty())
                assertEquals(if (dash) listOf("RISKY DASH") else emptyList(), g.routeTests(m, plan, dash).map { it.first })
            }
            for (c in dragCosts(g)) assertTrue(c in high * 100..high * 100 + 100, "$high\" dragged for $c")
            assertFalse(Pos(5, 3) in g.moveCellsH(m, high * 100 - 1)); assertTrue(Pos(5, 3) in g.moveCellsH(m, high * 100))
            val down = game(board(high, trench = true), at = Pos(5, 3)); val d = down.models[0]
            assertEquals(100, down.movePlanH(d, Pos(4, 3), budget = 600)!!.len, "$high\" down is free (p.20)")
            assertTrue(dragCosts(down, Pos(4, 3)).all { it < 200 })
        }
    }

    @Test fun `p19 a Move or a Dash up a trench wall leaves the rest of the movement`() {
        for (dash in listOf(false, true)) {
            val g = game(board(3, trench = true)); val m = g.models[0]; g.multiStepSide = 0
            g.applyAction(if (dash) Action.Dash(Pos(5, 3)) else Action.Move(Pos(5, 3)), ScriptedRng(List(6) { 6 }))
            assertEquals(Pos(5, 3), m.pos)
            if (!dash) assertEquals(300, g.moveBudgetH(), "3\" of the 6\" are left")
            assertTrue(g.log!!.none { "RISKY CLIMB" in it }, "${g.log}")
        }
    }

    @Test fun `p19 a flying model is measured in a straight line`() {
        val g = game(board(4), "pit-locust")
        // MOVE-14 M0: from where its base stands (its cell's best spot, not always the centre) to the centre of the cell
        val m = g.models[0]
        assertEquals(Math.round(m.at.distTo(Pt.centreOf(Pos(5, 3))) * 100).toInt(), g.movePlanH(m, Pos(5, 3), budget = 600)!!.len)
    }

    @Test fun `p19 a climb without the movement for all of it is not offered, in a Move or a Dash`() {
        val g = game(board(4)); val m = g.models[0]
        assertFalse(Pos(5, 3) in g.moveCellsH(m, 399)); assertTrue(Pos(5, 3) in g.moveCellsH(m, 400))
        val legal = g.legalActions()
        for (a in listOf(Action.Move(Pos(8, 3)), Action.Dash(Pos(8, 3)))) assertFalse(a in legal, "4\" up and 3\" on is 7\" of a 6\" $a")
        assertTrue(Action.Move(Pos(7, 3)) in legal && Action.Dash(Pos(7, 3)) in legal, "4\" up and 2\" on")
    }

    @Test fun `p19 a dragged climb leaves only the rest of the Move`() {
        for (high in 2..4) {
            val g = game(board(high)); val m = g.models[0]; g.multiStepSide = 0
            val at = assertNotNull(g.board.clearanceFor(g.baseMm(m)).lattice(Pos(5, 3)).filter { g.reachAt(m, it, 600) != null }.minByOrNull { it.x })
            g.applyAction(Action.Move(Pos(5, 3), at), ScriptedRng(listOf(6, 6, 6, 6)))
            assertEquals(Pos(5, 3), m.pos, "the climb succeeds")
            assertTrue(g.moveBudgetH() <= 600 - high * 100, "$high\" climbed, ${g.moveBudgetH()} hundredths left of 600")
        }
    }

    // ---- MOVE-21 (Christian, 2026-12-23; stricter than Rulebook p.30): only ladders, ramps, ropes, stairs, trench walls up to 3" and terrain up to 1" are Open (p.19) ----
    /**
     * Ground on columns 0-4, a piece [high]" up from column 5 of the [kind] and [id] given; [wall] puts a 2" blocker on the cell (5,3), [ladders] are its ladders.
     */
    private fun raised(high: Int, wall: Boolean = false, kind: FeatureKind = FeatureKind.RAISED_GROUND, id: String = "rg", ladders: Set<Pos> = emptySet()): Board {
        val w = 12; val h = 7
        val cells = List(w * h) { i -> if (wall && i == 3 * w + 5) Terrain.BLOCKER else Terrain.OPEN }
        val obst = List(w * h) { i -> if (wall && i == 3 * w + 5) 2 else 0 }
        val top = (0 until w * h).filter { it % w >= 5 }.map { Pos(it % w, it / w) }.toSet()
        return Board(w, h, cells, List(w * h) { i -> if (i % w >= 5) high else 0 }, obstacles = obst, features = listOf(TerrainFeature(id, kind, "Raised ground", top)), ladders = ladders)
    }

    /** A flight of stairs along row 3, up from the west: 1", 2" and 3" on columns 5, 6 and 7, then a 3" landing to column 9; ground all round. */
    private fun stairs(): Board {
        val w = 12; val h = 7
        val up = mapOf(5 to 1, 6 to 2, 7 to 3, 8 to 3, 9 to 3)
        return Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> if (i / w == 3) up[i % w] ?: 0 else 0 },
            features = listOf(TerrainFeature("st", FeatureKind.RAISED_GROUND, "Stairs", up.keys.map { Pos(it, 3) }.toSet())))
    }

    @Test fun `p19 the side of stairs is a climb where it is over 1 inch and its front is Open`() {
        val g = game(stairs())
        for ((a, b) in listOf(Pos(4, 3), Pos(5, 3), Pos(6, 3), Pos(7, 3), Pos(8, 3)).zipWithNext()) {
            assertFalse(g.climbs(a, b), "up the front $a -> $b"); assertFalse(g.falls(b, a), "down the front $b -> $a")
        }
        assertFalse(g.climbs(Pos(5, 2), Pos(5, 3)), "1\" up from the side")
        assertTrue(g.climbs(Pos(6, 2), Pos(6, 3)), "2\" up from the side"); assertTrue(g.climbs(Pos(7, 4), Pos(7, 3)), "3\" up from the side")
        assertFalse(g.falls(Pos(6, 3), Pos(6, 2)), "2\" down is no Fall"); assertTrue(g.falls(Pos(7, 3), Pos(7, 4)), "3\" down is a Fall")
    }

    @Test fun `p19 a platform 2 or 3 inches high is a climb without a ladder and costs its height`() {
        for (high in 2..3) {
            val g = game(raised(high)); val m = g.models[0]
            assertTrue(g.climbs(Pos(4, 3), Pos(5, 3)), "$high\" up")
            assertEquals(high * 100, g.movePlanH(m, Pos(5, 3), budget = 600)!!.len)
            assertEquals(high >= 3, g.falls(Pos(5, 3), Pos(4, 3)), "$high\" down")
        }
    }

    @Test fun `p19 a platform 3 inches high is Open by its ladder`() {
        val g = game(raised(3, ladders = setOf(Pos(5, 3))))
        assertFalse(g.climbs(Pos(4, 3), Pos(5, 3))); assertFalse(g.falls(Pos(5, 3), Pos(4, 3)))
        assertTrue(g.climbs(Pos(4, 5), Pos(5, 5)), "beside the ladder it is a Climb")
    }

    @Test fun `p19 a side 1 inch high is Open`() {
        val g = game(raised(1))
        assertFalse(g.climbs(Pos(4, 3), Pos(5, 3))); assertFalse(g.falls(Pos(5, 3), Pos(4, 3)))
        assertTrue(dragCosts(g).all { it < 200 })
    }

    @Test fun `p19 the banks of a trench are Open up to 3 inches and a climb above`() {
        for ((kind, id) in listOf(FeatureKind.RAISED_GROUND to Maps.ZONE_PARAPET_ID + "1-a", FeatureKind.TRENCH_CORRIDOR to "trench")) {
            for (high in 2..3) game(raised(high, kind = kind, id = id)).let { g ->
                assertFalse(g.climbs(Pos(4, 3), Pos(5, 3)), "$id $high\" up"); assertFalse(g.falls(Pos(5, 3), Pos(4, 3)), "$id $high\" down")
                assertEquals(high * 100, g.movePlanH(g.models[0], Pos(5, 3), budget = 600)!!.len, "its height (MOVE-23, Christian 2026-12-26)")
            }
            game(raised(4, kind = kind, id = id)).let { g -> assertTrue(g.climbs(Pos(4, 3), Pos(5, 3))); assertTrue(g.falls(Pos(5, 3), Pos(4, 3))) }
        }
    }

    @Test fun `p19 both sides of a zone parapet on a real table are Open`() {
        val b = Maps.board(Maps.places.first { Maps.board(it).features.any(Maps::isParapet) })
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(b.fieldLeft + 1, b.height / 2))), 5, TestShared.cache, ArrayList())
        var sides = 0
        for (f in b.features.filter(Maps::isParapet)) for (c in f.cells) for (n in b.neighbors(c)) if (b.standableAt(n) && b.obstacleAt(c) == 0 && b.heightAt(c) - b.heightAt(n) in 2..3 && b.obstacleAt(n) == 0) {
            sides++
            assertFalse(g.climbs(n, c), "$n -> $c"); assertFalse(g.falls(c, n), "$c -> $n")
        }
        assertTrue(sides > 0)
    }

    // ---- MOVE-23 (Rulebook p.19, "Trench Walls up to 3” high"): only a trench's own walls are Open, not whatever stands beside it ----
    /** A trench's floor at height [floor] on columns 0-4; from column 5 ground [ground]" high with an obstacle [obst]" high on it (on column 5 alone when nobody can stand on it). */
    private fun beside(floor: Int, ground: Int, obst: Int = 0, look: Look = Look.NONE, features: Boolean = true): Board {
        val w = 12; val h = 7; val right = { i: Int -> if (look.standable) i % w >= 5 else i % w == 5 }
        val top = (0 until w * h).filter(right).map { Pos(it % w, it / w) }.toSet()
        return Board(w, h, List(w * h) { i -> if (!right(i)) Terrain.TRENCH else if (obst > 0) Terrain.BLOCKER else Terrain.OPEN }, List(w * h) { i -> if (right(i)) ground else floor },
            obstacles = List(w * h) { i -> if (right(i)) obst else 0 }, looks = List(w * h) { i -> if (right(i)) look else Look.NONE },
            features = if (features) listOf(TerrainFeature("x", if (obst > 0) FeatureKind.OTHER else FeatureKind.RAISED_GROUND, "Piece", top)) else emptyList())
    }

    @Test fun `p19 crates, walls and platforms beside a trench are climbed with a roll and their height`() {
        for ((what, b) in listOf("a 2\" crate stack" to beside(0, 0, 2, Look.CRATE_STACK), "2\" of crates" to beside(0, 0, 2, Look.CRATES), "a 3\" wall" to beside(0, 0, 3, Look.STONE_WALL),
            "a 3\" platform" to beside(0, 3), "a 2\" platform at the lip of a dug trench" to beside(-1, 2))) {
            val g = game(b); val m = g.models[0]; val up = b.heightAt(Pos(5, 3)) - b.heightAt(Pos(4, 3))
            assertTrue(g.climbs(Pos(4, 3), Pos(5, 3), m), what); assertEquals(up >= 3, g.falls(Pos(5, 3), Pos(4, 3), m), "$what, down")
            // a piece nobody can stand on is climbed over, to the ground beyond it
            val over = !b.standableAt(Pos(5, 3))
            val plan = assertNotNull(g.movePlanH(m, Pos(if (over) 6 else 5, 3), budget = 600), what)
            if (over) assertTrue(plan.len >= up * 100, "$what for ${plan.len}") else assertEquals(up * 100, plan.len, what)
            assertEquals(listOf("RISKY CLIMB"), g.routeTests(m, plan, dash = false).map { it.first }, what)
        }
    }

    @Test fun `p19 a dug trench 3 inches deep is Open up to the table`() {
        for (b in listOf(beside(-3, 0, features = false), beside(-3, 0))) {
            val g = game(b); val m = g.models[0]
            assertFalse(g.climbs(Pos(4, 3), Pos(5, 3), m)); assertFalse(g.falls(Pos(5, 3), Pos(4, 3), m))
            assertEquals(300, g.movePlanH(m, Pos(5, 3), budget = 600)!!.len, "its height")
        }
    }

    @Test fun `p19 a wall standing on a trench's bank is not its side and is still a climb`() {
        val g = game(raised(1, wall = true, kind = FeatureKind.TRENCH_CORRIDOR))     // a 1" bank and a 2" blocker: 3" in all
        assertEquals(3, g.board.heightAt(Pos(5, 3)))
        assertTrue(g.climbs(Pos(4, 3), Pos(5, 3)), "up onto the blocker")
        assertFalse(g.climbs(Pos(4, 3), Pos(5, 2)), "the 1\" side beside it is a low step")
    }

    // ---- MOVE-29 (Rulebook p.19, p.30): every way over more than 1" is a Climb with its roll ----
    /**
     * A table drawn in rows: `.` ground, `1` to `4` masonry of that height and `s` sandbags (1"), none of them stood on; `C` a crate stack of 2", stood on; `a` and `b` raised
     * ground of 1" and 2", `c` and `d` of 3" and 4"; `k` a crate stack of 1", stood on. Seven equal rows when only one is given.
     */
    private fun drawn(vararg rows: String): Board {
        val r = if (rows.size == 1) List(7) { rows[0] } else rows.toList()
        val all = r.joinToString("")
        return Board(r[0].length, r.size, all.map { if (it in "1234sCk") Terrain.BLOCKER else Terrain.OPEN }, all.map { when (it) { 'a' -> 1; 'b' -> 2; 'c' -> 3; 'd' -> 4; else -> 0 } },
            obstacles = all.map { when (it) { in '1'..'4' -> it - '0'; 's', 'k' -> 1; 'C' -> 2; else -> 0 } },
            looks = all.map { when (it) { in '1'..'4' -> Look.MASONRY; 's' -> Look.SANDBAGS; 'C', 'k' -> Look.CRATE_STACK; else -> Look.NONE } })
    }
    private fun GameState.rolls(plan: GameState.Plan) = routeTests(models[0], plan, dash = false).map { it.first }
    /** The mover at [at] of a Yeoman and an enemy at [foe]. */
    private fun duel(b: Board, foe: Pos, at: Pos = Pos(3, 3)): GameState =
        GameState(data, b, listOf(ModelState(0, 0, 0, data.model("yeoman"), at), ModelState(1, 1, 1, data.model("anointed-heretic-raider"), foe)), 5, TestShared.cache, ArrayList())
            .also { it.startTurn(SeededRng(1)); it.beginActivation(it.models[0]) }

    @Test fun `p19 p30 a 1 inch sill is no step up a 2 inch wall, in a Move, a Dash or a Charge`() {
        for (row in listOf("......12........", "......s2........")) {
            val g = game(drawn(row)); val m = g.models[0]
            for (dash in listOf(false, true)) {
                val plan = assertNotNull(g.movePlanH(m, Pos(8, 3), budget = 900, dash = dash), row)
                assertEquals(listOf("RISKY CLIMB"), g.rolls(plan), "$row: one roll")
                assertEquals(500, plan.len, "$row: 1\" to the sill, 1\" onto it, 2\" up from the ground, 1\" across")
                assertTrue(g.moveCellsH(m, 499, dash).none { it.x > 6 }, row)
            }
            val c = duel(drawn(row), Pos(10, 3))
            assertEquals(null, c.chargePlan(c.models[0], c.models[1]), "$row: no Charge without the climb")
            assertEquals(1, c.planHazards(c.models[0], assertNotNull(c.chargePlan(c.models[0], c.models[1], rough = true))).size, row)
        }
        val low = game(drawn("......1.........")); val m = low.models[0]
        val plan = assertNotNull(low.movePlanH(m, Pos(8, 3), budget = 400), "the sill itself is crossed freely")
        assertEquals(400, plan.len); assertTrue(low.planHazards(m, plan).isEmpty())
    }

    @Test fun `p19 a 1 inch sill is no step up a 2 inch crate stack`() {
        val g = game(drawn("......1CC.......")); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(7, 3), budget = 900))
        assertEquals(listOf("RISKY CLIMB"), g.rolls(plan))
        assertEquals(400, plan.len, "2\" to the sill and 2\" up")
        assertFalse(Pos(7, 3) in g.moveCellsH(m, 399))
        for (c in dragCosts(g, Pos(7, 3))) assertTrue(c >= 300, "dragged up for $c hundredths")
    }

    @Test fun `p30 a straight run goes round the end of a 4 inch wall and not through its corner`() {
        val b = drawn(*Array(12) { y -> if (y < 6) "......4........." else "................" })
        var past = 0
        for (y in 1..9) for (x in 2..4) {
            val g = game(b, at = Pos(x, y)); val m = g.models[0]
            for (c in g.moveCellsH(m, 900)) {
                val plan = g.movePlanH(m, c, budget = 900)!!
                if (g.planHazards(m, plan).isNotEmpty()) continue
                for ((p, q) in plan.pts.zipWithNext()) for (i in 0..400) {
                    val px = p.x + (q.x - p.x) * i / 400.0; val py = p.y + (q.y - p.y) * i / 400.0
                    assertFalse(px > 610 && px < 690 && py < 590, "from $x,$y to $c: through the wall at $px,$py")
                }
                if (c.x > 6 && c.y < 6) past++
            }
        }
        assertTrue(past > 50, "$past routes round its end")
    }

    @Test fun `p19 a failed climb over a wall behind its sill or sandbags leaves the model where its base fits`() {
        for (row in listOf("......12........", "......s2........")) {
            val g = game(drawn(row)); val m = g.models[0]
            g.apply(Action.Move(Pos(8, 3)), ScriptedRng(listOf(1, 1)))
            assertEquals(Pos(5, 3), m.pos, row); assertTrue(g.fits(m.pos, m))
            val won = game(drawn(row)); won.multiStepSide = 0
            won.apply(Action.Move(Pos(8, 3)), ScriptedRng(listOf(6, 6)))
            assertEquals(Pos(8, 3), won.models[0].pos, "$row: one roll and it is over")
        }
    }

    @Test fun `p19 p30 no diagonal step between two obstacles that touch at a corner, one alone lets it by`() {
        // the only way through without a climb would be the corner between (6,3) and (7,4)
        val b = drawn("......2.........", "......2.........", "......2.........", "......2.........", ".......2........", ".......2........", ".......2........")
        val g = game(b, at = Pos(4, 4)); val m = g.models[0]
        for (dash in listOf(false, true)) for (c in g.moveCellsH(m, 1200, dash)) if (c.x > 7 || (c.x == 7 && c.y < 4))
            assertTrue(g.planHazards(m, g.movePlanH(m, c, budget = 1200, dash = dash)!!).isNotEmpty(), "to $c with no roll")
        val t = game(b, at = Pos(6, 4))
        assertFalse(Pos(7, 3) in t.puppetLines(t.models[0], 3).keys, "nor moved by force")
        val c = duel(b, Pos(10, 2), at = Pos(3, 4))
        assertEquals(null, c.chargePlan(c.models[0], c.models[1]))
        val one = game(drawn("......2.........", "......2.........", "......2.........", "......2.........", "................", "................", "................"), at = Pos(6, 4))
        val plan = assertNotNull(one.movePlanH(one.models[0], Pos(7, 3), budget = 300))
        assertEquals(listOf(Pos(7, 3)), plan.cells); assertTrue(one.planHazards(one.models[0], plan).isEmpty())
    }

    @Test fun `p19 what the model stands on is still a step, a firing step, a hill and a crate stack`() {
        for (row in listOf("......a2........", "......ab........", "......Cab.......".replace("Cab", "abb"))) {
            val g = game(drawn(row)); val m = g.models[0]
            val plan = assertNotNull(g.movePlanH(m, Pos(9, 3), budget = 900), row)
            assertTrue(g.planHazards(m, plan).isEmpty(), "$row: each step is 1\""); assertEquals(500, plan.len, row)
        }
    }

    // ---- MOVE-30 (Rulebook p.20): "if a model Jumps Down 3\" or more, it counts as Falling": stepping on a low piece at the foot changes nothing ----
    private fun GameState.injuries() = log!!.count { "INJURY" in it }
    private val lowPieces = listOf("cccccs..........", "ccccc2..........", "cccccss.........")

    @Test fun `p20 down 3 inches over sandbags or a barrel is one Fall, in a Move, a Dash and a Retreat`() {
        for (row in lowPieces) {
            val g = game(drawn(row), at = Pos(3, 3)); val m = g.models[0]
            for (dash in listOf(false, true)) {
                val plan = assertNotNull(g.movePlanH(m, Pos(8, 3), budget = 600, dash = dash), row)
                assertEquals(listOf(Pos(4, 3) to Pos(5, 3)), g.planHazards(m, plan), "$row: the fall, once"); assertEquals(3, g.fallOf(Pos(4, 3), Pos(5, 3), m))
            }
            g.apply(Action.Move(Pos(8, 3)), ScriptedRng(listOf(1, 1, 1)))   // 2D6 and the +1 INJURY DICE: three dice, and a light wound at most
            assertEquals(Pos(8, 3), m.pos, "$row ${g.log}"); assertEquals(1, g.injuries(), "$row ${g.log}")
            val d = game(drawn(row), at = Pos(3, 3))
            d.apply(Action.Dash(Pos(8, 3)), ScriptedRng(listOf(6, 6, 1, 1, 1)))
            assertEquals(Pos(8, 3), d.models[0].pos, "$row ${d.log}"); assertEquals(1, d.injuries(), "$row ${d.log}")
            val r = duel(drawn(row), Pos(2, 3), at = Pos(4, 3)); val x = r.models[0]
            val out = assertNotNull(r.retreatCells(x, 6).filter { it.x >= 7 && it.y == 3 }.minByOrNull { it.x }, row)
            assertEquals(1, r.planHazards(x, assertNotNull(r.movePlan(x, out, retreat = true))).count { (a, b) -> r.falls(a, b, x) }, row)
        }
    }

    @Test fun `p20 a Fall from 4 inches onto a 3 inch piece is one Fall, not two`() {
        val g = game(drawn("ddddd3.........."), at = Pos(4, 3)); val m = g.models[0]
        g.walk(m, listOf(Pos(5, 3), Pos(6, 3)), ScriptedRng(listOf(1, 1, 1)))
        assertEquals(Pos(6, 3), m.pos); assertEquals(1, g.injuries(), "${g.log}")
    }

    @Test fun `p20 by a crate stack a model can stand on there is no Fall, nor from 2 inches over sandbags`() {
        for (row in listOf("ccccck..........", "bbbbbs..........")) {
            val g = game(drawn(row), at = Pos(3, 3)); val m = g.models[0]
            assertTrue(g.planHazards(m, assertNotNull(g.movePlanH(m, Pos(8, 3), budget = 600))).isEmpty(), row)
            g.apply(Action.Move(Pos(8, 3)), ScriptedRng(emptyList()))
            assertEquals(Pos(8, 3), m.pos, row); assertEquals(0, g.injuries())
        }
    }

    @Test fun `p18 a clear charge does not go down 3 inches over sandbags, one over obstacles takes the Injury Roll`() {
        for (row in lowPieces) {
            val c = duel(drawn(row), Pos(11, 3)); val m = c.models[0]; val t = c.models[1]
            assertEquals(null, c.chargePlan(m, t), row)
            val rough = assertNotNull(c.chargePlan(m, t, rough = true), row)
            assertEquals(1, c.planHazards(m, rough).count { (a, b) -> c.falls(a, b, m) }, row)
        }
    }

    @Test fun `p20 a model taken Down by the Fall lies at the foot of the edge, not back on it`() {
        for (row in lowPieces) {
            val g = game(drawn(row), at = Pos(3, 3)); val m = g.models[0]
            g.apply(Action.Move(Pos(8, 3)), ScriptedRng(listOf(6, 4, 1) + List(6) { 6 }))
            assertEquals(Status.DOWN, m.status, "$row ${g.log}")
            assertEquals(0, g.standHeight(m.pos, m), "$row: on the ground at ${m.pos}"); assertTrue(m.pos.x in 6..7 && g.standsClear(m), "$row ${m.pos}")
            assertEquals(1, g.injuries(), "$row ${g.log}"); assertTrue(g.invariantViolations().isEmpty())
        }
    }

    @Test fun `p20 a model moved by force over the edge and the sandbags Falls to the foot of it`() {
        for (row in lowPieces) {
            val g = game(drawn(row), at = Pos(4, 3)); val m = g.models[0]
            val lines = g.puppetLines(m, 4)
            val to = lines.keys.filter { it.x > 5 && it.y == 3 }
            assertEquals(1, to.size, "$row: the fall ends the line, at the first cell it can occupy: $to")
            g.forcedPath(m, lines.getValue(to.single()), 1, ScriptedRng(listOf(1, 1, 1)))
            assertEquals(to.single(), m.pos, row); assertEquals(1, g.injuries(), "$row ${g.log}")
        }
    }

    @Test fun `p19 down a 3 inch trench wall the log says once why there is no Injury Roll`() {
        val g = game(board(3, trench = true), at = Pos(6, 3)); val m = g.models[0]
        g.apply(Action.Move(Pos(3, 3)), ScriptedRng(emptyList()))
        assertEquals(Pos(3, 3), m.pos); assertEquals(1, g.log!!.count { "no Injury Roll" in it }, "${g.log}")
        val low = game(board(2, trench = true), at = Pos(6, 3))
        low.apply(Action.Move(Pos(3, 3)), ScriptedRng(emptyList()))
        assertEquals(0, low.log!!.count { "no Injury Roll" in it }, "2\" down is no Fall anywhere")
    }
}
