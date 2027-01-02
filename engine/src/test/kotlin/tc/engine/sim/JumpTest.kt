package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Rulebook p.20, Jumping Over Gaps (P3c of docs/tabletop-movement-v1.1.md). */
class JumpTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** Ground `side` inches high, with a gap of `gapDepth` below it over columns `gap`; the far side `far` inches higher than the near one. */
    private fun board(gap: IntRange, side: Int = 4, gapDepth: Int = 4, far: Int = 0, w: Int = 20, h: Int = 7, danger: (Pos) -> Boolean = { false }): Board =
        Board(w, h, List(w * h) { i -> if (danger(p(i % w, i / w))) Terrain.DANGEROUS else Terrain.OPEN }, List(w * h) { i -> val x = i % w; if (x in gap) side - gapDepth else if (x > gap.last) side + far else side })

    private fun game(b: Board, id: String = "janissary", at: Pos = p(3, 3), ability: String? = null): GameState {
        val def = data.model(id).let { if (ability == null) it else it.copy(abilities = it.abilities + ability) }
        val models = listOf(ModelState(0, 0, 0, def, at), ModelState(1, 1, 0, data.model("azeb-skirmisher"), p(b.width - 1, 0)))
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `p20 a model with Movement 6 moves up to a 2 inch gap and jumps it`() {
        val g = game(board(5..6))
        val m = g.models[0]
        assertTrue(p(7, 3) in g.moveCells(m, 6), "the far side of a 2\" gap, 4\" deep")
        val plan = assertNotNull(g.movePlan(m, p(7, 3)))
        assertEquals(listOf(p(4, 3), p(7, 3)), plan.cells, "up to the gap, then over it")
        assertEquals(300, plan.len, "1\" to the edge plus the 2\" jump (placing it on the far side is free)")
        assertEquals(listOf(p(4, 3) to p(7, 3)), g.planHazards(m, plan), "the jump takes a Risky roll")
    }

    @Test fun `p20 no wider than half the Movement`() {
        val g = game(board(5..8))   // 4" wide: more than half of 6"
        assertFalse(p(9, 3) in g.moveCells(g.models[0], 6), "too wide to jump, and climbing out of the 4\" gap costs too much")
    }

    @Test fun `p20 the move up to the gap and the jump fit in the Movement`() {
        val g = game(board(5..7), at = p(1, 3))   // a 3" gap 3" from the model: 3" + 3" is 6"
        assertTrue(p(8, 3) in g.moveCells(g.models[0], 6))
        val h = game(board(5..7), at = p(0, 3))   // 4" away: 4" + 3" is more than 6"
        assertFalse(p(8, 3) in h.moveCells(h.models[0], 6))
    }

    @Test fun `p20 a far side higher than the takeoff adds its height to the jump`() {
        val g = game(board(5..6, far = 1))
        val plan = assertNotNull(g.movePlan(g.models[0], p(7, 3)))
        assertEquals(400, plan.len, "1\" + a 2\" jump + 1\" higher")
        assertTrue(Geometry.canJump(gap = 250, move = 600, movedSoFar = 0, climb = 100, baseMm = 25), "3.5\" in all: within the 6\" the model can move")
        assertFalse(Geometry.canJump(gap = 250, move = 600, movedSoFar = 300, climb = 100, baseMm = 25), "3\" moved first: 6.5\" in all")
    }

    @Test fun `p20 walking is used where it gets there, a jump only where it does not`() {
        // a ditch 1" deep: stepping down and up again is Open ground, so no Risky roll is taken for nothing
        val g = game(board(5..6, gapDepth = 1))
        val plan = assertNotNull(g.movePlan(g.models[0], p(7, 3)))
        assertTrue(plan.cells.zipWithNext().all { (a, b) -> cheb(a, b) == 1 } && cheb(p(3, 3), plan.cells.first()) == 1, "${plan.cells}")
        assertTrue(g.planHazards(g.models[0], plan).isEmpty())
    }

    @Test fun `p20 a gap narrower than the base is stepped across without a roll`() {
        // a 50mm Lion of Jabir (1.97") over a 1" gap: its base spans it
        val g = game(board(5..5), id = "lion-of-jabir")
        val m = g.models[0]
        val plan = assertNotNull(g.movePlan(m, p(6, 3)))
        assertTrue(cheb(plan.cells[plan.cells.size - 2], p(6, 3)) == 2, "${plan.cells}")
        var rolled = 0
        for (seed in 1L..20L) {
            val s = game(board(5..5), id = "lion-of-jabir"); val log = s.log!!
            s.apply(Action.Move(p(6, 3)), SeededRng(seed))
            assertEquals(p(6, 3), s.models[0].pos)
            if (log.any { "RISKY JUMP" in it }) rolled++
            assertTrue(log.any { "steps across the gap" in it }, "$log")
        }
        assertEquals(0, rolled)
    }

    // ---- MOVE-23 (Rulebook p.19: a climb takes a Risky roll and its height, whatever is stepped across on the way) ----
    /** A 2" top cut by a 1" gap down to the ground, the far side [far]" higher than the near one; the mover, on a 32mm base or as [id] says, stands at [x]. */
    private fun narrow(far: Int, x: Int = 3, id: String = "janissary", ability: String? = null, danger: (Pos) -> Boolean = { false }): GameState {
        val b = board(5..5, side = 2, gapDepth = 2, far = far, danger = danger)
        val def = data.model(id).let { if (ability == null) it else it.copy(abilities = it.abilities + ability) }
        val models = listOf(ModelState(0, 0, 0, def, p(x, 3)), ModelState(1, 1, 0, data.model("azeb-skirmisher"), p(b.width - 1, 0)))
        return GameState(data, b, models, 5, cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(models[0]) }
    }

    @Test fun `p19 the far side of a narrow gap more than 1 inch higher is a climb with its roll`() {
        for (x in 3..4) {
            val g = narrow(3, x); val m = g.models[0]
            val plan = assertNotNull(g.movePlan(m, p(6, 3)))
            assertEquals(p(4, 3) to p(6, 3), (listOf(m.pos) + plan.cells).zipWithNext().last(), "from $x: across the gap")
            assertEquals((4 - x) * 100 + 500, plan.len, "the distance and the 3\" climbed")
            assertEquals(listOf("RISKY CLIMB"), g.routeTests(m, plan, dash = false).map { it.first })
        }
    }

    @Test fun `p19 a failed climb across a narrow gap stays where it was and ends the Activation`() {
        val g = narrow(3); val m = g.models[0]
        g.apply(Action.Move(p(6, 3)), ScriptedRng(List(20) { 1 }))
        assertEquals(p(4, 3), m.pos, "${g.log}"); assertTrue(g.act.ended); assertEquals(Status.ACTIVE, m.status, "no Fall")
        assertTrue(g.log!!.any { "RISKY CLIMB" in it } && g.log!!.none { "RISKY JUMP" in it }, "${g.log}")
        val h = narrow(3)
        h.apply(Action.Move(p(6, 3)), ScriptedRng(List(20) { 6 }))
        assertEquals(p(6, 3), h.models[0].pos); assertEquals(1, h.log!!.count { "RISKY CLIMB" in it }, "${h.log}")
    }

    @Test fun `p20 a narrow gap to a level, lower or 1 inch higher side takes no roll, nor any climb across for a model that levitates`() {
        for ((far, ability) in listOf(0 to null, -1 to null, 1 to null, 3 to "levitate")) {
            val g = narrow(far, ability = ability); val m = g.models[0]
            val plan = assertNotNull(g.movePlan(m, p(6, 3)), "$far")
            assertTrue(g.routeTests(m, plan, dash = false).isEmpty(), "$far $ability")
            g.apply(Action.Move(p(6, 3)), ScriptedRng(List(20) { 1 }))
            assertEquals(p(6, 3), m.pos, "$far $ability"); assertTrue(g.log!!.none { "RISKY" in it }, "$far $ability: ${g.log}")
        }
    }

    @Test fun `p20 a wide gap to a higher side is a Jump and no Climb`() {
        val g = game(board(5..6, far = 2)); val m = g.models[0]
        val plan = assertNotNull(g.movePlan(m, p(7, 3)))
        assertEquals(p(4, 3) to p(7, 3), plan.cells.zipWithNext().last())
        assertEquals(listOf("RISKY JUMP"), g.routeTests(m, plan, dash = false).map { it.first })
    }

    /** Every point a Move of 6" is offered from `at`, with its cost, on ground 4" high cut by a gap running corner to corner: the cells with x + y in `gap`. */
    private fun offered(gap: IntRange, id: String, at: Pt): Pair<GameState, Map<Pt, Int>> {
        val w = 16; val h = 16
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> if (i % w + i / w in gap) 0 else 4 })
        val g = game(b, id, at.cell); val m = g.models[0]
        m.at = at
        return g to g.reachField(m, at, 600, MoveMode.MOVE).points().filter { it.value <= 600 }
    }

    @Test fun `p20 a diagonal jump costs the distance it covers (MOVE-19)`() {
        // 32mm base (1.26"); from (4,4) the cell (5,5) is the gap: 1.41" wide, 2.83" from centre to centre
        val (g, pts) = offered(9..11, "janissary", Pt(450, 450)); val m = g.models[0]
        val plan = assertNotNull(g.movePlan(m, p(6, 6)))
        assertEquals(listOf(p(6, 6)), plan.cells)
        assertEquals(283 - 126, plan.len, "2.83\" less the base, more than the 1.41\" gap")
        val over = pts.filterKeys { it.cell.x + it.cell.y > 11 }
        assertTrue(over.isNotEmpty(), "the far side is offered")
        for ((q, c) in over) {
            assertTrue(m.at.distTo(q) <= 6.0 + 1.26 + 0.02, "$q is ${m.at.distTo(q)}\" away for $c")
            assertEquals(c, g.reachAt(m, q, 600), "$q")
        }
    }

    @Test fun `p20 a jump is measured from where the base stands (MOVE-19)`() {
        val g = game(board(4..5)); val m = g.models[0]
        m.at = Pt(300, 350)
        assertEquals(350 - 126, assertNotNull(g.movePlan(m, p(6, 3))).len, "half an inch back from the middle of its cell")
        m.at = Pt(375, 350)
        assertEquals(200, assertNotNull(g.movePlan(m, p(6, 3))).len, "never less than the gap")
    }

    @Test fun `p20 a 25mm base jumps a 3 inch gap after 3 inches`() {
        val g = game(board(5..7), id = "azeb-skirmisher", at = p(1, 3))
        assertTrue(p(8, 3) in g.moveCells(g.models[0], 6))
    }

    @Test fun `p20 stepping across a narrow gap is ordinary movement (MOVE-19)`() {
        val g = game(board(5..5), id = "lion-of-jabir", at = p(4, 3)); val m = g.models[0]
        assertEquals(200, assertNotNull(g.movePlan(m, p(6, 3))).len, "2\" from centre to centre")
        val move = m.def.move
        for ((q, c) in g.reachField(m, m.at, move * 100, MoveMode.MOVE).points().filter { it.value <= move * 100 })
            assertTrue(m.at.distTo(q) <= move + 0.02, "$q is ${m.at.distTo(q)}\" away for $c")
    }

    @Test fun `p20 a failed jump falls into the gap and ends the Activation, a success lands on the far side`() {
        var landed = 0; var fell = 0
        for (seed in 1L..60L) {
            val g = game(board(5..6))
            val m = g.models[0]
            g.apply(Action.Move(p(7, 3)), SeededRng(seed))
            assertTrue(g.invariantViolations().isEmpty(), "seed $seed: ${g.invariantViolations()}")
            when (m.pos) {
                p(7, 3) -> landed++
                p(5, 3) -> { fell++; assertTrue(g.act.ended, "seed $seed: the Activation ends"); assertTrue(g.log!!.any { "falls" in it }) }
                else -> error("seed $seed: ended at ${m.pos}: ${g.log}")
            }
        }
        assertTrue(landed > 10 && fell > 3, "landed $landed, fell $fell")
    }

    // ---- MOVE-24 (Rulebook p.25: a model moved into Dangerous terrain takes a Risky Success Roll, also when it gets there by a jump) ----
    /** The 2" gap of [board] (columns 5 and 6), with Dangerous ground where [danger] says. */
    private fun wire(far: Int = 0, ability: String? = null, danger: (Pos) -> Boolean = { it.x >= 7 }) = game(board(5..6, far = far, danger = danger), ability = ability)
    private fun rolls(g: GameState) = g.log!!.mapNotNull { l -> listOf("RISKY CLIMB", "RISKY JUMP", "RISKY WIRE").firstOrNull { it in l } }

    @Test fun `p25 a jump onto Dangerous ground takes the jump's roll and then the ground's`() {
        val g = wire(); val m = g.models[0]
        val told = g.routeTests(m, assertNotNull(g.movePlan(m, p(7, 3))), dash = false).map { it.first }
        assertEquals(listOf("RISKY JUMP", "RISKY WIRE"), told)
        g.apply(Action.Move(p(7, 3)), ScriptedRng(listOf(6, 6, 6, 6)))
        assertEquals(p(7, 3), m.pos, "${g.log}"); assertEquals(told, rolls(g), "${g.log}")
    }

    @Test fun `p25 failing the Dangerous ground's roll after a jump takes an Injury Roll and ends the Activation`() {
        val g = wire(); val m = g.models[0]
        g.apply(Action.Move(p(7, 3)), ScriptedRng(listOf(6, 6, 1, 1, 1, 1)))
        assertEquals(p(7, 3), m.pos, "${g.log}"); assertTrue(g.act.ended, "${g.log}")
        assertEquals(listOf("RISKY JUMP", "RISKY WIRE"), rolls(g))
        assertTrue(g.log!!.any { "INJURY" in it }, "${g.log}")
    }

    @Test fun `p25 a failed jump takes no roll for the far side`() {
        val g = wire(); val m = g.models[0]
        g.apply(Action.Move(p(7, 3)), ScriptedRng(List(20) { 1 }))
        assertEquals(p(5, 3), m.pos, "${g.log}"); assertTrue(g.log!!.none { "RISKY WIRE" in it }, "${g.log}")
    }

    @Test fun `p25 stepping or climbing across a narrow gap onto Dangerous ground takes its roll`() {
        for ((far, expected) in listOf(0 to listOf("RISKY WIRE"), 3 to listOf("RISKY CLIMB", "RISKY WIRE"))) {
            val g = narrow(far, danger = { it.x >= 6 }); val m = g.models[0]
            g.apply(Action.Move(p(6, 3)), ScriptedRng(List(4) { 6 }))
            assertEquals(p(6, 3), m.pos, "$far"); assertEquals(expected, rolls(g), "$far ${g.log}")
            assertTrue(g.log!!.none { "RISKY JUMP" in it }, "$far ${g.log}")
        }
    }

    @Test fun `p25 a model that levitates over a gap still rolls for the Dangerous ground`() {
        val g = wire(ability = "levitate"); val m = g.models[0]
        g.apply(Action.Move(p(7, 3)), ScriptedRng(List(2) { 6 }))
        assertEquals(p(7, 3), m.pos, "${g.log}"); assertEquals(listOf("RISKY WIRE"), rolls(g), "${g.log}")
    }

    @Test fun `p25 one roll for Dangerous ground in a move that was already in it`() {
        val standing = wire(danger = { it.x <= 3 || it.x >= 7 })
        standing.apply(Action.Move(p(7, 3)), ScriptedRng(List(2) { 6 }))
        assertEquals(p(7, 3), standing.models[0].pos); assertEquals(listOf("RISKY JUMP"), rolls(standing), "${standing.log}")
        val before = wire(danger = { it.x == 4 || it.x >= 7 })
        before.apply(Action.Move(p(7, 3)), ScriptedRng(List(4) { 6 }))
        assertEquals(p(7, 3), before.models[0].pos); assertEquals(listOf("RISKY WIRE", "RISKY JUMP"), rolls(before), "${before.log}")
    }

    @Test fun `p20 a jump 3 inches down onto Dangerous ground takes the Fall first, and no roll if it takes the model Down`() {
        // a far side 3" lower, and deep enough a gap that walking down into it is no way across
        fun ledge() = game(board(5..6, side = 10, gapDepth = 10, far = -3, danger = { it.x >= 7 }))
        val up = ledge(); val m = up.models[0]
        up.apply(Action.Move(p(7, 3)), ScriptedRng(listOf(6, 6, 1, 1, 1, 6, 6)))
        assertEquals(p(7, 3), m.pos, "${up.log}"); assertEquals(Status.ACTIVE, m.status)
        val order = up.log!!.indexOfFirst { "INJURY" in it } to up.log!!.indexOfFirst { "RISKY WIRE" in it }
        assertTrue(order.first >= 0 && order.first < order.second, "${up.log}")
        val down = ledge(); val d = down.models[0]
        down.apply(Action.Move(p(7, 3)), ScriptedRng(listOf(6, 6, 6, 4, 1, 6, 6)))   // Down beside the drop, the last two dice keep it from going over (p.21)
        assertEquals(Status.DOWN, d.status, "${down.log}"); assertTrue(down.log!!.none { "RISKY WIRE" in it }, "${down.log}")
    }

    @Test fun `p20 a jump or a failed jump down 3 inches onto sandbags is a Fall to the ground, and it lies at their foot (MOVE-30)`() {
        // a gap 10" deep, and a far side 3" lower behind its sandbags, or one of 3" deep with sandbags along this side of it
        fun land(sandbags: Int, far: Int, deep: Int): GameState {
            val w = 20; val at = { i: Int -> i % w == sandbags }
            return game(Board(w, 7, List(w * 7) { if (at(it)) Terrain.BLOCKER else Terrain.OPEN }, List(w * 7) { i -> (i % w).let { x -> if (x < 5) 10 else if (x < 8) 10 - deep else 10 + far } },
                obstacles = List(w * 7) { if (at(it)) 1 else 0 }, looks = List(w * 7) { if (at(it)) Look.SANDBAGS else Look.NONE }))
        }
        val failed = land(5, 0, 3); val f = failed.models[0]
        failed.walk(f, listOf(p(4, 3), p(8, 3)), ScriptedRng(listOf(1, 1, 1, 1, 1)))
        assertEquals(1, failed.log!!.count { "INJURY" in it }, "${failed.log}"); assertEquals(p(6, 3), f.pos, "${failed.log}"); assertTrue(failed.act.ended)
        val g = land(8, -3, 10); val m = g.models[0]
        assertEquals(3, g.fallOf(p(4, 3), p(8, 3), m))
        g.walk(m, listOf(p(4, 3), p(8, 3), p(9, 3)), ScriptedRng(listOf(6, 6, 6, 4, 1) + List(6) { 6 }))
        assertEquals(Status.DOWN, m.status, "${g.log}"); assertEquals(p(9, 3), m.pos, "${g.log}")
    }

    @Test fun `p25 the risk of a jump counts Dangerous ground at the landing`() {
        fun risk(g: GameState, from: Pos, to: Pos) = g.jumpsFrom(g.models[0], from, 0, 600) { _, _ -> true }.single { it.to == to }.risk
        assertEquals(2, risk(wire(), p(4, 3), p(7, 3)))
        assertEquals(1, risk(narrow(0, danger = { it.x >= 6 }), p(4, 3), p(6, 3)))
        assertEquals(1, risk(wire(danger = { it.x <= 4 || it.x >= 7 }), p(4, 3), p(7, 3)))
        assertEquals(0, risk(narrow(0, danger = { it.x <= 4 || it.x >= 6 }), p(4, 3), p(6, 3)))
    }

    @Test fun `p25 walking round a gap is taken over jumping it onto Dangerous ground`() {
        val w = 20; val hole = setOf(p(5, 3), p(6, 3))
        val b = Board(w, 7, List(w * 7) { i -> if (i == 3 * w + 7) Terrain.DANGEROUS else Terrain.OPEN }, List(w * 7) { i -> if (p(i % w, i / w) in hole) 0 else 4 })
        val g = game(b); val m = g.models[0]
        val plan = assertNotNull(g.movePlan(m, p(7, 3)))
        assertTrue((listOf(m.pos) + plan.cells).zipWithNext().all { (a, c) -> cheb(a, c) == 1 }, "${plan.cells}")
        assertEquals(listOf("RISKY WIRE"), g.routeTests(m, plan, dash = false).map { it.first })
    }

    @Test fun `p25 the AI counts both rolls of a jump onto Dangerous ground`() {
        val pass = tc.engine.dice.SuccessRoll.passChance(0).toDouble()
        fun chance(g: GameState, to: Pos): Double {
            val m = g.models[0]; val hazards = g.planHazards(m, assertNotNull(g.movePlan(m, to)))
            return HeuristicAi(Personality.BALANCED).failChance(g, m, Action.Move(to), mapOf(to to hazards), 0)
        }
        assertEquals(1 - pass * pass, chance(wire(), p(7, 3)), 1e-9)
        assertEquals(1 - pass, chance(narrow(0, danger = { it.x >= 6 }), p(6, 3)), 1e-9, "a step across takes only the ground's roll")
    }
}
