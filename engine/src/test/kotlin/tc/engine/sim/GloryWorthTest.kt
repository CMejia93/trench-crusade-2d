package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SIM-30: the AI counts [GLORY_DUCATS] ducats per Glory Point, and 30 where the scenario scores one so (RULES-31); the game's Cost does not (Goetic Warlock, Mercenaries p.13: 4 Glory, no ducats). Elimination's value counts each as 30 (SCENARIOS-19). */
class GloryWorthTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun game(vararg ms: Triple<Int, String, Pos>, sc: Scenario = Scenario.I): GameState {
        val slots = IntArray(2)
        val g = GameState(data, Board(30, 12, List(30 * 12) { Terrain.OPEN }), ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }, 5, cache, ArrayList(), sc)
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    @Test fun `a Goetic Warlock is worth 40 to the AI and a 1 Glory item 10, where the scenario scores no Glory`() {
        val g = game(Triple(0, "goetic-warlock", Pos(2, 5)), Triple(1, "yeoman", Pos(25, 5)))
        assertEquals(40, g.aiWorth(g.models[0])); assertEquals(0, g.cost(g.models[0]))
        assertEquals(g.cost(g.models[1]), g.aiWorth(g.models[1]), "a model without Glory is worth its ducats")
        val item = data.rules.values.first { it.glory == 1 && it.cost == 0 && "EQUIPMENT" in it.tags }.id
        val g2 = game(Triple(0, "yeoman+$item", Pos(2, 5)), Triple(1, "yeoman", Pos(25, 5)))
        assertEquals(g2.cost(g2.models[1]) + GLORY_DUCATS, g2.aiWorth(g2.models[0]), item)
    }

    @Test fun `in the Great War and Elimination a Glory Point is worth 30 to the AI, as it scores (Rulebook p98, SCENARIOS-19)`() {
        for (sc in listOf(Scenario.XII, Scenario.SKIRMISH)) {
            val g = game(Triple(0, "goetic-warlock", Pos(2, 5)), Triple(1, "yeoman", Pos(25, 5)), sc = sc)
            assertEquals(120, g.aiWorth(g.models[0]), sc.id); assertEquals(g.cost(g.models[1]), g.aiWorth(g.models[1]), sc.id)
        }
    }

    @Test fun `Glory is counted at the warband's own prices (the Greed warband pays ducats for its Warlock)`() {
        for (t in Templates.all(data)) assertEquals(Rosters.gloryCost(data, t.roster()), Rosters.modelGlory(data, t.roster()).sum(), t.id)
        val w = Rosters.warband(data, Roster("g", mapOf("goetic-warlock" to 1), 700, "greed"), "A")
        val g = Simulator.newGameUndeployed(data, cache, w, w, true)
        assertEquals(100, g.cost(g.models[0])); assertEquals(100, g.aiWorth(g.models[0]))
    }

    @Test fun `an AI with one shot takes the near Goetic Warlock before a cheaper model at long range`() {
        val g = game(Triple(0, "yeoman+bolt-action-rifle", Pos(2, 5)), Triple(1, "goetic-warlock", Pos(8, 3)), Triple(1, "wretched", Pos(22, 7)))
        val shots = g.legalActions().filterIsInstance<Action.Shoot>()
        assertEquals(setOf(1, 2), shots.map { it.targetId }.toSet())
        val a = HeuristicAi(Personality.BALANCED).pickAction(g, shots + Action.End, SeededRng(3))
        assertTrue(a is Action.Shoot && a.targetId == 1, "$a")
    }

    @Test fun `the value taken counts a Glory Point as 30 ducats`() {
        val g = game(Triple(0, "yeoman", Pos(2, 5)), Triple(1, "goetic-warlock", Pos(12, 3)), Triple(1, "wretched", Pos(12, 7)))
        g.models[1].status = Status.OUT
        assertEquals(4 * GLORY_VALUE, g.score(0), "a Goetic Warlock costs 4 Glory and no ducats")
        g.models[2].status = Status.OUT
        assertEquals(4 * GLORY_VALUE + data.totalCost(g.models[2].def), g.score(0))
    }
}
