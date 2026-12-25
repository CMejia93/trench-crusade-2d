package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.net.ScenarioDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-19 (`docs/plans/2026-12-25-scenarios-19-elimination-by-value.md`): Elimination, the app's own game (no book page; Christian, 2026-12-25),
 * is won by the value taken Out of Action, each Glory Point counting as 30 ducats, with no other points.
 */
class EliminationValueTest {
    private val data = TestShared.data
    private val cache = TestShared.cache

    /** The scoring before SCENARIOS-19 (SCENARIOS-4): 1 VP per 10 ducats, rounded up, and 5 VP for each of eight deeds. */
    private val old = Scenario(
        "skirmish", "Elimination", 5, true,
        deedVp = listOf("Bloodletting", "Hold Your Ground", "Lord of War", "Resist and Bite", "Reaper", "Elite Hunter", "Sharpshooter", "The Other Dragon").associateWith { 5 },
        vpPerTenDucatsTaken = true, boardFactory = Scenario.SKIRMISH.boardFactory, mapId = Scenario.SKIRMISH.mapId,
    )

    private val sixes get() = ScriptedRng(List(60) { 6 })

    /** Side A's models are 0 to 2, side B's 3 to 5; `costs` and `glory` by that number. */
    private fun game(costs: List<Int>, glory: List<Int> = List(6) { 0 }, sc: Scenario = Scenario.SKIRMISH): GameState {
        val models = (0 until 6).map { i -> ModelState(i, i / 3, i, data.model("azeb-skirmisher"), Pos(if (i < 3) 3 else 20, 3 + 3 * (i % 3))) }
        val g = GameState(data, sc.board(), models, sc.turns, cache, scenario = sc)
        g.warbandCosts = arrayOf(costs, costs); g.warbandGlory = arrayOf(glory, glory)
        g.startTurn(SeededRng(1))
        return g
    }

    private fun GameState.atTheLimit(vararg out: Int): GameState {
        for (i in out) models[i].status = Status.OUT
        turn = maxTurns; endTurn(sixes)
        assertTrue(over)
        return this
    }

    @Test fun `more value wins although the other side took more models`() {
        val g = game(listOf(30, 30, 100, 100, 30, 30)).atTheLimit(3, 1, 2)     // A took 100, B took 30 and 100
        assertEquals(100, g.vp[0]); assertEquals(130, g.vp[1]); assertEquals(1, g.winner)
        val h = game(listOf(30, 30, 100, 200, 30, 30)).atTheLimit(3, 1, 2)     // one model of 200 beats two of 130
        assertEquals(0, h.winner, h.endReason)
    }

    @Test fun `a Glory Point counts as 30 ducats`() {
        val g = game(listOf(170, 0, 30, 0, 30, 30), listOf(0, 0, 0, 6, 0, 0)).atTheLimit(3, 0)     // 6 Glory = 180 against 170 ducats
        assertEquals(180, g.vp[0]); assertEquals(170, g.vp[1]); assertEquals(0, g.winner)
    }

    @Test fun `no rounding, and equal value is a draw`() {
        val g = game(listOf(94, 30, 30, 95, 30, 30)).atTheLimit(3, 0)
        assertEquals(0, g.winner, g.endReason)
        val h = game(listOf(95, 30, 30, 95, 30, 30)).atTheLimit(3, 0)
        assertEquals(-1, h.winner, h.endReason)
        Tr.with(Lang.EN) { assertTrue("value A=95" in Tr.read(h.endReason), h.endReason) }
    }

    @Test fun `a warband with no models left loses whatever it took`() {
        val g = game(listOf(500, 30, 30, 30, 30, 30))
        for (i in listOf(0, 3, 4, 5)) g.models[i].status = Status.OUT
        g.checkElimination()
        assertTrue(g.over); assertEquals(0, g.winner)
        assertEquals(90, g.vp[0]); assertEquals(500, g.vp[1], "the value stays on screen")
    }

    @Test fun `a warband that flees loses`() {
        val g = game(listOf(30, 30, 30, 500, 30, 30))
        g.models[0].status = Status.OUT; g.models[1].status = Status.OUT; g.models[3].status = Status.OUT
        g.shaken[0] = true
        g.endTurn(ScriptedRng(List(60) { 1 }))
        assertTrue(g.over); assertEquals(1, g.winner, g.endReason)
    }

    @Test fun `a kill scores its value at once and no deed is logged`() {
        val log = ArrayList<String>()
        val models = listOf(ModelState(0, 0, 0, data.model("azeb-skirmisher"), Pos(5, 5)), ModelState(1, 1, 1, data.model("lieutenant"), Pos(6, 5)), ModelState(2, 1, 2, data.model("azeb-skirmisher"), Pos(15, 5)))
        val g = GameState(data, Board(20, 11, List(220) { Terrain.OPEN }), models, 5, cache, log, Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0]); models[1].toughUsed = true
        g.resolveAttack(models[0], g.meleeWeapons(models[0]).first(), models[1], sixes)
        assertFalse(models[1].alive)
        assertEquals(g.worth(models[1]), g.vp[0])
        assertTrue(g.deeds.all { it.isEmpty() }, "${g.deeds[0]}")
    }

    @Test fun `a match saved with the old scoring ends by it`() {
        val saved = ScenarioDto(old).scenario(old.board())
        assertFalse(saved.valueWins)
        assertTrue(ScenarioDto(Scenario.SKIRMISH).scenario(old.board()).valueWins)
        val g = game(listOf(95, 30, 30, 95, 30, 30), sc = saved)
        g.atTheLimit(3, 0)
        assertEquals(0, g.vp[0], "the old kill points are counted as models go, not from the table")
    }

    /** The scoring decides only who wins: the same seed plays the same game under the old and the new rule. */
    @Test fun `the new scoring plays the same games as the old one`() {
        val a = Warband("A", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher"))
        val b = Warband("B", listOf("lieutenant", "shock-trooper", "yeoman", "yeoman"))
        fun play(sc: Scenario, i: Int): List<Any?> {
            val rng = SeededRng(19L * 1_000_003 + i)
            val g = Simulator.newGame(data, cache, a, b, i % 2 == 0, rng, scenario = sc)
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
            return listOf(g.turn, g.fledSide, rng.nextInt(1_000_000), g.models.map { listOf(it.pos, it.status, it.blood) })
        }
        for (i in 0 until 4) assertEquals(play(old, i), play(Scenario.SKIRMISH, i), "game $i")
    }
}
