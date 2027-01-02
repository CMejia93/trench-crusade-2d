package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** MOVE-28 (Rulebook p.18, Charge Moves): "Jumping, Climbing or moving through Dangerous Terrain is optional during a charge". */
class ChargeOverObstaclesTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int = 3) = Pos(x, y)
    private fun m(id: String) = data.model(id)
    private val foe = m("anointed-heretic-raider")
    private val clear = Action.Charge(1)
    private val rough = Action.Charge(1, rough = true)

    /** A strip 24" by 7"; the mover at x 3 and its enemies where [ms] says; [at] gives the ground and the height of a cell. */
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, at: (Int, Int) -> Pair<Terrain, Int> = { _, _ -> Terrain.OPEN to 0 }): GameState {
        val cells = List(24 * 7) { at(it % 24, it / 24) }
        val g = GameState(data, Board(24, 7, cells.map { it.first }, cells.map { it.second }), ms.mapIndexed { i, (s, d, c) -> ModelState(i, s, i, d, c) }, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun duel(mover: ModelDef = m("yeoman"), target: ModelDef = foe, x: Int = 11, at: (Int, Int) -> Pair<Terrain, Int>) = game(Triple(0, mover, p(3)), Triple(1, target, p(x)), at = at)
    /** A sheer wall 2" high from edge to edge, up to the ground the target stands on (from x 6 on), near enough to the edge to be in sight. */
    private val wall = { x: Int, _: Int -> Terrain.OPEN to (if (x >= 6) 2 else 0) }
    /** Wire at x 6 and 7, open along the top edge only. */
    private val wire = { x: Int, y: Int -> (if (x in 6..7 && y > 0) Terrain.DANGEROUS else Terrain.OPEN) to 0 }
    private fun GameState.charges() = legalActions().filterIsInstance<Action.Charge>()
    private fun GameState.plan(rough: Boolean) = chargePlan(models[0], models[1], rough = rough)
    private fun dice(vararg first: Int) = ScriptedRng(first.toList() + List(30) { 1 })

    @Test fun `up a wall from edge to edge the only Charge climbs it, and a failed Climb leaves the model at its foot (Rulebook p18, p19)`() {
        val g = duel(x = 8, at = wall)
        assertNull(g.plan(rough = false)); assertEquals(listOf(rough), g.charges()); assertTrue(g.chargeBlocks().isEmpty())
        assertEquals(listOf("RISKY CLIMB"), g.chargeTests(g.models[0], g.models[1], dive = false, rough = true).map { it.first })
        g.apply(rough, dice(6, 1, 1))
        assertEquals(p(5), g.models[0].pos); assertTrue(g.act.ended); assertEquals(Status.ACTIVE, g.models[0].status)
        val won = duel(x = 8, at = wall)
        won.apply(rough, dice(6, 6, 6))
        assertTrue(won.near(won.models[0], won.models[1])); assertTrue(!won.act.ended, "and it may Fight"); assertTrue(won.models[0].chargedThisTurn)
    }

    @Test fun `APP-292 - the ghost of a Charge stands where the model ends with a full Charge Bonus, plain and over obstacles (Rulebook p18)`() {
        for ((at, action) in listOf<Pair<(Int, Int) -> Pair<Terrain, Int>, Action.Charge>>({ _: Int, _: Int -> Terrain.OPEN to 0 } to clear, wall to rough)) {
            val g = duel(x = 8, at = at); val m = g.models[0]
            val end = assertNotNull(g.standAt(assertNotNull(g.plan(action.rough)).cells.last(), m, g.models[1].at))
            g.apply(action, dice(6, 6, 6))
            assertEquals(end, m.at)
        }
    }

    @Test fun `with a way round the wire both are offered, and a failed roll in it is an Injury Roll (Rulebook p18, p25)`() {
        val g = duel(at = wire)
        assertEquals(setOf(clear, rough), g.charges().toSet())
        val round = assertNotNull(g.plan(rough = false)); val over = assertNotNull(g.plan(rough = true))
        assertTrue(round.needH > over.needH); assertTrue(g.planHazards(g.models[0], round).isEmpty())
        assertTrue(g.chargeChance(g.models[0], over) > g.chargeChance(g.models[0], round))
        g.apply(rough, dice(6, 1, 1, 6, 6))
        assertEquals(p(6), g.models[0].pos); assertTrue(g.act.ended)
        assertTrue(g.models[0].blood > 0 || g.models[0].status != Status.ACTIVE, "${g.log}")
        val safe = duel(at = wire)
        safe.apply(clear, dice(6))
        assertTrue(safe.log!!.none { "RISKY WIRE" in it }, "the way round takes no roll")
    }

    @Test fun `a Charge Bonus too low stops it on the way, with only the rolls it came to (Rulebook p18)`() {
        val g = game(Triple(0, m("yeoman"), p(3)), Triple(1, foe, p(12)), at = { x, _ -> Terrain.OPEN to (if (x >= 10) 2 else 0) })
        g.apply(rough, dice(1))
        assertEquals(p(9), g.models[0].pos); assertTrue(!g.act.ended && g.log!!.none { "RISKY CLIMB" in it }, "${g.log}")
    }

    @Test fun `a gap is jumped (Rulebook p18, p20)`() {
        val g = duel(at = { x, _ -> Terrain.OPEN to (if (x in 6..7) 0 else 2) })
        assertEquals(listOf(rough), g.charges())
        assertEquals(listOf("RISKY JUMP"), g.chargeTests(g.models[0], g.models[1], dive = false, rough = true).map { it.first })
        g.apply(rough, dice(6, 6, 6))
        assertTrue(g.near(g.models[0], g.models[1]))
    }

    @Test fun `open and Difficult ground give one Charge, not over obstacles (Rulebook p18, p19)`() {
        assertEquals(listOf(clear), duel(at = { _, _ -> Terrain.OPEN to 0 }).charges())
        assertEquals(listOf(clear), duel(at = { x, _ -> (if (x in 6..7) Terrain.DIFFICULT else Terrain.OPEN) to 0 }).charges())
    }

    @Test fun `the last step down 3 inches beside the target stays a Diving Charge (Rulebook p22)`() {
        val g = game(Triple(0, m("yeoman"), p(9)), Triple(1, foe, p(11)), at = { x, _ -> Terrain.OPEN to (if (x <= 9) 3 else 0) })
        assertTrue(Action.Charge(1, dive = true) in g.charges())
        // the other way jumps down farther off, with a Falling Injury Roll (p.20), and walks up to it
        val route = listOf(g.models[0].pos) + g.plan(rough = true)!!.cells
        assertTrue(route.zipWithNext().any { (a, b) -> g.falls(a, b, g.models[0]) }); assertTrue(route.zipWithNext().none { (a, b) -> g.falls(a, b, g.models[0]) && g.reaches(b, g.models[0], g.models[1]) })
    }

    @Test fun `an enemy on the way over the wall is the one to Charge (Rulebook p18)`() {
        val g = game(Triple(0, m("yeoman"), p(3)), Triple(1, foe, p(11)), Triple(1, foe, p(9)), at = { x, _ -> Terrain.OPEN to (if (x >= 7) 2 else 0) })
        assertEquals(listOf(Action.Charge(2, rough = true)), g.charges())
        assertEquals(mapOf(1 to ChargeBlock.IN_THE_WAY), g.chargeBlocks())
    }

    @Test fun `Wrathful is satisfied by either way and forces the one over obstacles only when there is no other (Court p36)`() {
        val fiend = m("yoke-fiend").let { it.copy(abilities = it.abilities + "wrathful") }
        assertEquals(setOf<Action>(clear, rough), duel(fiend, at = wire).legalActions().toSet())
        assertEquals(listOf<Action>(rough), duel(fiend, x = 8, at = wall).legalActions())
    }

    @Test fun `Target of Wrath forces no Charge over obstacles (Heretic Legions p15)`() {
        val gilded = foe.copy(gear = foe.gear + "tarnished-armour")
        assertEquals(listOf<Action>(clear), duel(target = gilded, at = wire).legalActions())
        duel(target = gilded, x = 8, at = wall).legalActions().let { assertTrue(rough in it && Action.End in it) }
    }

    @Test fun `a target that evades is still charged over the wall (Rulebook p18, SKIRMISHER)`() {
        val g = duel(target = foe.copy(keywords = foe.keywords + "SKIRMISHER"), x = 8, at = wall)
        g.choosers[1] = object : BloodChooser by HeuristicAi(Personality.BALANCED) {
            override fun evade(g: GameState, target: ModelState, charger: ModelState) = true
            override fun evadeTo(g: GameState, target: ModelState, charger: ModelState, options: List<Pos>) = options.first { it == p(8, 4) }
        }
        g.apply(rough, dice(2, 6, 6, 6))
        assertEquals(p(8, 4), g.models[1].pos); assertTrue(g.near(g.models[0], g.models[1]), "${g.models[0].pos} ${g.log}")
    }

    @Test fun `the AI charges over a wall when the rolls are worth it, and never without a chance to arrive`() {
        val ai = HeuristicAi(Personality.BALANCED)
        val legal = duel(x = 8, at = wall).let { g -> g to g.legalActions() }
        assertEquals(1.0, ai.failChance(legal.first, legal.first.models[0], rough, emptyMap(), 0) + legal.first.roughChance(legal.first.models[0], legal.first.plan(rough = true)!!), 1e-9)
        assertEquals(1.0, duel(at = wire).let { g -> g.roughChance(g.models[0], g.plan(rough = false)!!) })
        assertTrue(ai.pickAction(legal.first, legal.second, SeededRng(1)) in legal.second)
    }

    // ---------- RULES-39: the way may be longer than 12" ----------
    /** Difficult ground, 2" a cell, all the way between a model at x 3 and an enemy at x 12. */
    private val mud = { x: Int, _: Int -> (if (x in 4..11) Terrain.DIFFICULT else Terrain.OPEN) to 0 }

    @Test fun `RULES-39 - an enemy in sight within 12 inches may be Charged when the way is longer, and the Charge falls short (Rulebook p18)`() {
        val g = duel(x = 12, at = mud); val m = g.models[0]; val t = g.models[1]
        assertNull(g.plan(rough = false)); assertEquals(listOf(clear), g.charges()); assertTrue(g.chargeBlocks().isEmpty())
        val way = assertNotNull(g.declaredCharge(m, t))
        assertTrue(way.need > 12); assertEquals(0.0, g.chargeChance(m, way, t)); assertEquals(0.0, g.chargeOdds(m, t, way))
        val told = g.explainCharge(m, way, t).sections.flatMap { s -> s.lines.map { it.label } }
        assertTrue(told.any { "falls short" in it && "${way.need}\"" in it }, "$told")
        g.apply(clear, dice(4))   // Movement 6 + 4 = 10": five cells of Difficult ground
        assertEquals(p(8), m.pos); assertTrue(!g.near(m, t) && m.chargedThisTurn)
        assertTrue(!g.act.ended, "a failed Charge does not end the Activation"); assertTrue(g.charges().isEmpty() && g.legalActions().none { it is Action.Move || it is Action.Fight })
    }

    @Test fun `RULES-39 - not at an enemy over 12 inches away, and an enemy in the way is still the one to Charge (Rulebook p18)`() {
        assertTrue(duel(x = 20, at = mud).charges().isEmpty())
        val g = game(Triple(0, m("yeoman"), p(3)), Triple(1, foe, p(12)), Triple(1, foe, p(7)), at = { x, _ -> (if (x in 8..11) Terrain.DIFFICULT else Terrain.OPEN) to 0 })
        assertEquals(listOf(Action.Charge(2)), g.charges()); assertEquals(mapOf(1 to ChargeBlock.IN_THE_WAY), g.chargeBlocks())
    }

    @Test fun `RULES-39 - the AI takes one only when a rule leaves nothing else (Rulebook p18, Court p36)`() {
        val ai = HeuristicAi(Personality.AGGRESSIVE)
        val g = duel(x = 12, at = mud); val legal = g.legalActions()
        assertTrue(clear in legal)
        for (seed in 1L..10L) { val a = ai.pickAction(g, legal, SeededRng(seed)); assertTrue(a != clear); assertEquals(ai.pickAction(g, legal - clear, SeededRng(seed)), a) }
        // Wrathful ignores Difficult ground: its long way goes round a pit 6" deep and 7" wide, over the far end
        val fiend = m("yoke-fiend").let { it.copy(abilities = it.abilities + "wrathful") }
        val round = game(Triple(0, fiend, p(3, 0)), Triple(1, foe, p(13, 0)), at = { x, y -> Terrain.OPEN to (if (x in 5..11 && y < 6) 0 else 6) })
        assertEquals(listOf<Action>(clear), round.legalActions())
        assertEquals<Action>(clear, ai.pickAction(round, round.legalActions(), SeededRng(1)))
    }
}
