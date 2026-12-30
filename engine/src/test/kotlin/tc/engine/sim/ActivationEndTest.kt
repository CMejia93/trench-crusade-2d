package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Why an Activation ends, as the engine records it ([ActivationEnd], [EndReason]). Rulebook V1.1 p.11: "Once you have taken any and all
 * ACTIONS you wish, or have failed a Risky Success Roll, your model's Activation ends"; p.11 and p.23: "If a model is taken Down during its
 * Activation, its Activation ends immediately"; p.13: a failed Risky Success Roll ends the Activation; p.27: RELOAD.
 */
class ActivationEndTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun def(id: String, abilities: List<String> = emptyList()): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + abilities) }

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, terrain: Map<Pos, Terrain> = emptyMap(), begin: Rng? = null, startDown: Boolean = false): GameState {
        val cells = MutableList(30 * 8) { Terrain.OPEN }
        for ((c, t) in terrain) cells[c.y * 30 + c.x] = t
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, Board(30, 8, cells), models, 5, cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1))
        if (startDown) models[0].status = Status.DOWN
        g.beginActivation(models[0], begin)
        return g
    }
    private fun twoAzebs() = game(Triple(0, data.model("azeb-skirmisher"), p(3, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 5)))
    /** Ends the Activation and returns what the engine reported to its listener (and kept in [GameState.lastEnd]). */
    private fun GameState.finish(): ActivationEnd {
        val heard = ArrayList<ActivationEnd>()
        activationEnded = { heard += it }
        endActivation()
        assertEquals(1, heard.size, "one report per Activation")
        assertEquals(heard[0], lastEnd)
        return heard[0]
    }

    @Test fun `p11 - the player ends the Activation while ACTIONS remain`() {
        val g = twoAzebs()
        assertTrue(g.legalActions().size > 1)
        g.apply(Action.End, SeededRng(2))
        val e = g.finish()
        assertEquals(EndReason.CHOSEN, e.reason); assertEquals(0, e.modelId); assertEquals(0, e.side)
        assertEquals("You end Azeb's Activation.", e.message("Azeb", byHuman = true))
        assertEquals("The opponent ends Azeb's Activation.", e.message("Azeb", byHuman = false))
    }

    @Test fun `p11 - every ACTION taken ends the Activation`() {
        val g = twoAzebs()
        g.apply(g.legalActions().filterIsInstance<Action.Move>().maxBy { it.to.x }, SeededRng(2))
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().maxBy { it.to.x }, ScriptedRng(listOf(6, 6)))
        g.apply(g.legalActions().first { it is Action.Shoot }, SeededRng(3))
        assertEquals(listOf<Action>(Action.End), g.legalActions(), "nothing left but End")
        val e = g.finish()
        assertEquals(EndReason.NO_ACTIONS_LEFT, e.reason); assertEquals(null, e.detail)
    }

    @Test fun `Sloth p39 - Slothful caps the Activation at 2 ACTIONS`() {
        val g = game(Triple(0, def("yoke-fiend+pistol", listOf("slothful")), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)), Triple(1, data.model("wretched"), p(10, 5)))
        g.apply(g.legalActions().first { it is Action.Shoot }, SeededRng(2))
        g.apply(g.legalActions().first { it is Action.Move }, SeededRng(2))
        val e = g.finish()
        assertEquals(EndReason.NO_ACTIONS_LEFT, e.reason); assertEquals(ActivationEnd.SLOTHFUL, e.detail)
    }

    /** A Yoke Fiend with an Arquebus fights, the enemy it fought goes Out of Action, it moves and dashes (APP-287). */
    private fun foughtThenDone(other: Pos): ActivationEnd {
        val g = game(Triple(0, data.model("yoke-fiend+arquebus"), p(5, 3)), Triple(1, data.model("azeb-skirmisher"), p(6, 3)), Triple(1, data.model("azeb-skirmisher"), other))
        g.apply(g.legalActions().first { it is Action.Fight }, ScriptedRng(List(60) { 1 }))
        g.models[1].status = Status.OUT
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first { it.to == p(5, 0) }, SeededRng(2))
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().first { it.to == p(7, 0) }, ScriptedRng(listOf(6, 6)))
        assertEquals(listOf<Action>(Action.End), g.legalActions())
        return g.finish()
    }

    @Test fun `p17 - the end names the weapon a Fight closed, with an enemy in its reach`() {
        val e = foughtThenDone(p(16, 3))
        assertEquals(EndReason.NO_ACTIONS_LEFT, e.reason); assertEquals(ActivationEnd.NO_SHOT + "Arquebus", e.detail)
        assertEquals("Yoke Fiend has no ACTIONS left: after a Charge or a Fight it cannot Shoot its Arquebus, which has no ASSAULT", e.message("Yoke Fiend", true))
    }

    @Test fun `p17 - no weapon is named with no enemy in its reach`() {
        val e = foughtThenDone(p(29, 7))
        assertEquals(EndReason.NO_ACTIONS_LEFT, e.reason); assertEquals(null, e.detail)
    }

    @Test fun `p13 - a failed Risky Dash ends the Activation`() {
        val g = twoAzebs()
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().maxBy { it.to.x }, ScriptedRng(listOf(1, 1)))
        val e = g.finish()
        assertEquals(EndReason.RISKY_FAILED, e.reason); assertEquals("RISKY DASH", e.detail)
        assertEquals("Azeb failed a Risky Success Roll (RISKY DASH).", e.message("Azeb", true))
    }

    @Test fun `p25 - a failed Risky roll in Dangerous terrain on activating, the injury leaves it standing`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(3, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 5)),
            terrain = mapOf(p(3, 3) to Terrain.DANGEROUS), begin = ScriptedRng(listOf(1, 1, 1, 1)))
        val e = g.finish()
        assertEquals(EndReason.RISKY_FAILED, e.reason); assertEquals("RISKY TERRAIN", e.detail)
    }

    @Test fun `p11 - taken Down outranks the failed Risky roll that caused it`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(3, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 5)),
            terrain = mapOf(p(3, 3) to Terrain.DANGEROUS), begin = ScriptedRng(listOf(1, 1, 4, 4, 4, 4)))
        assertEquals(Status.DOWN, g.models[0].status)
        assertEquals(EndReason.TAKEN_DOWN, g.finish().reason)
    }

    @Test fun `p23 - a model taken Down during its Activation`() {
        val g = twoAzebs()
        g.applyHazardInjury(g.models[0], 0, ScriptedRng(listOf(4, 4)), "falls", armour = false)
        assertEquals(Status.DOWN, g.models[0].status)
        val e = g.finish()
        assertEquals(EndReason.TAKEN_DOWN, e.reason)
        assertEquals("Azeb is taken Down: its Activation ends immediately.", e.message("Azeb", true))
    }

    @Test fun `a model taken Out of Action during its Activation`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(3, 3)), Triple(0, data.model("azeb-skirmisher"), p(3, 5)), Triple(1, data.model("azeb-skirmisher"), p(25, 3)))
        g.applyHazardInjury(g.models[0], 0, ScriptedRng(listOf(6, 6)), "falls", armour = false)
        assertEquals(Status.OUT, g.models[0].status)
        assertEquals(EndReason.OUT_OF_ACTION, g.finish().reason)
    }

    @Test fun `Sultanate - Pin keeps a Down model Down and ends its Activation`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(10, 3)), Triple(1, data.model("lion-of-jabir"), p(12, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 5)), startDown = true)
        assertEquals(Status.DOWN, g.models[0].status, "pinned")
        val e = g.finish()
        assertEquals(EndReason.STAYS_DOWN, e.reason); assertEquals("Pin, Lion of Jabir", e.detail)
    }

    @Test fun `Sultanate p15 - Pin holds a model on a 40mm base and not one on a 50mm base`() {
        fun down(id: String) = game(Triple(0, data.model(id), p(10, 3)), Triple(1, data.model("lion-of-jabir"), p(12, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 5)), startDown = true)
        assertEquals(40, data.model("hell-knight").baseMm); assertEquals(50, data.model("praetor").baseMm)
        val knight = down("hell-knight")
        assertTrue(knight.near(knight.models[1], knight.models[0]), "within 1 inch of the Lion")
        assertEquals(Status.DOWN, knight.models[0].status, "pinned")
        val praetor = down("praetor")
        assertTrue(praetor.near(praetor.models[1], praetor.models[0]), "within 1 inch of the Lion")
        assertEquals(Status.ACTIVE, praetor.models[0].status, "too big to pin")
    }

    @Test fun `p27 - RELOAD ends the Activation after the attack`() {
        val g = game(Triple(0, data.model("lieutenant+machine-gun"), p(3, 3)), Triple(1, data.model("azeb-skirmisher"), p(14, 3)), Triple(1, data.model("azeb-skirmisher"), p(14, 6)),
            Triple(1, data.model("azeb-skirmisher"), p(29, 0)))
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "machine-gun" }, SeededRng(4))
        val e = g.finish()
        assertTrue(!g.over, "a third enemy out of reach: the game goes on")
        assertEquals(EndReason.RELOAD, e.reason); assertEquals("Machine Gun", e.detail)
    }

    @Test fun `Hold Your Fire! ends the Lieutenant's Activation`() {
        val g = game(Triple(0, data.model("lieutenant"), p(3, 3)), Triple(1, data.model("azeb-skirmisher"), p(14, 3)), Triple(1, data.model("azeb-skirmisher"), p(14, 6)))
        val hold = g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "hold-your-fire" }
        assertNotNull(hold, "the Lieutenant may order Hold Your Fire!")
        g.apply(hold, SeededRng(2))
        val e = g.finish()
        assertEquals(EndReason.RULE, e.reason); assertEquals("Hold Your Fire!", e.detail)
        assertEquals("Lieutenant: Hold Your Fire! ends its Activation.", e.message("Lieutenant", true))
    }

    @Test fun `the game ending during the Activation`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(3, 3)), Triple(1, data.model("azeb-skirmisher"), p(25, 3)))
        g.models[1].status = Status.OUT; g.checkElimination()
        assertTrue(g.over)
        assertEquals(EndReason.GAME_OVER, g.finish().reason)
    }

    @Test fun `the simulator's ACTION limit`() {
        val g = twoAzebs()
        g.act.hitLimit = true
        assertEquals(EndReason.ACTION_LIMIT, g.finish().reason)
    }

    /** A side that ends every Activation at once, through [Game.play]. */
    private class Ender : Player, BloodChooser by NoChoice {
        override fun pickModel(g: GameState, cands: List<ModelState>, rng: Rng) = cands[0]
        override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action = Action.End
    }

    @Test fun `Game play - End chosen with ACTIONS left is CHOSEN, every Activation is reported once`() {
        val g = Simulator.newGame(data, cache, Warband("a", listOf("azeb-skirmisher", "azeb-skirmisher")), Warband("b", listOf("azeb-skirmisher")), true, SeededRng(3), maxTurns = 1)
        val ends = ArrayList<ActivationEnd>()
        g.activationEnded = { ends += it }
        Game(g, arrayOf(Ender(), Ender())).play(SeededRng(4))
        assertEquals(3, ends.size, "three models, three Activations")
        assertTrue(ends.all { it.reason == EndReason.CHOSEN }, ends.toString())
        assertEquals(setOf(0, 1, 2), ends.map { it.modelId }.toSet())
    }

    @Test fun `a listener changes nothing in a whole game`() {
        fun play(listen: Boolean): Pair<List<String>, Int> {
            val log = ArrayList<String>()
            val g = Simulator.newGame(data, cache, Warband("a", listOf("yuzbasi", "janissary", "azeb-skirmisher")), Warband("b", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir")), true, SeededRng(11), log = log)
            var n = 0
            if (listen) g.activationEnded = { n++ }
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(SeededRng(12))
            return log to n
        }
        val (quiet, _) = play(false)
        val (heard, n) = play(true)
        assertEquals(quiet, heard, "same game, move for move")
        assertTrue(n > 0)
    }
}
