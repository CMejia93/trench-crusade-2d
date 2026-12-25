package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.Rng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>, w: Int = 30, h: Int = 5): GameState {
        val b = Board(w, h, List(w * h) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private fun GameState.dashes() = legalActions().filterIsInstance<Action.Dash>()

    @Test
    fun `dash is offered alongside move`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(28, 0)))
        assertTrue(g.dashes().isNotEmpty())
        assertTrue(g.legalActions().any { it is Action.Move })
    }

    @Test
    fun `a successful dash moves the model and allows a move afterwards but not a second dash`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(28, 0)))
        val m = g.models[0]
        val first = g.dashes().maxByOrNull { it.to.x }!!
        g.apply(first, ScriptedRng(listOf(4, 4)))                 // Risky roll passes
        assertEquals(first.to, m.pos)
        assertFalse(g.act.ended)
        assertTrue(g.dashes().isEmpty())
        val mv = g.legalActions().filterIsInstance<Action.Move>().maxByOrNull { it.to.x }!!
        g.apply(mv, SeededRng(2))
        assertTrue(m.pos.x >= 2 + 2 * m.def.move - 1)          // two full moves' worth of ground
    }

    @Test
    fun `a failed dash ends the activation without moving`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(28, 0)))
        g.apply(g.dashes().first(), ScriptedRng(listOf(1, 1)))
        assertEquals(p(2, 2), g.models[0].pos)
        assertTrue(g.act.ended)
    }

    @Test
    fun `dash is allowed after a move`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(28, 0)))
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first(), SeededRng(3))
        assertTrue(g.dashes().isNotEmpty())
        assertTrue(g.legalActions().none { it is Action.Move })
    }

    @Test
    fun `dash then charge is possible when the enemy starts out of charge range`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(18, 2)))
        assertTrue(g.legalActions().none { it is Action.Charge })
        g.apply(g.dashes().maxByOrNull { it.to.x }!!, ScriptedRng(listOf(4, 4)))
        assertTrue(g.legalActions().any { it is Action.Charge })
    }

    @Test
    fun `a dash while engaged stays beside the enemy (Rulebook p17)`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(3, 2)))
        assertTrue(g.dashes().isNotEmpty() && g.dashes().all { g.touch(it.to, g.models[0], g.models[1]) })
    }

    @Test
    fun `a heavy ranged weapon cannot shoot in an activation with a dash`() {
        // the pilot models with HEAVY guns are all STRONG (which negates HEAVY), so strip the keyword
        val weak = data.model("janissary").copy(keywords = listOf("SULTANATE"))
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, weak, p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(12, 2)))
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "siege-jezzail" })
        g.apply(g.dashes().first { it.to.x <= 4 }, ScriptedRng(listOf(4, 4)))
        assertTrue(g.legalActions().none { it is Action.Shoot && it.weaponId == "siege-jezzail" })
    }

    @Test
    fun `shoot first then dash is allowed for a non heavy weapon`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
        val shot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull() ?: return
        g.apply(shot, SeededRng(5))
        if (!g.act.ended && g.models[1].status == Status.ACTIVE) assertTrue(g.dashes().isNotEmpty())
    }

    // ---------- Dash modifiers ----------
    private class Counting(private val inner: Rng) : Rng { var n = 0; override fun nextInt(bound: Int): Int { n++; return inner.nextInt(bound) } }

    private fun dashDiceRolled(vararg ms: Triple<Int, String, Pos>): Int {
        val g = game(*ms)
        val rng = Counting(SeededRng(9))
        g.apply(g.dashes().first { it.to.x <= 4 }, rng)
        return rng.n
    }

    @Test
    fun `an instrument variant costs 15 more and keeps its base id`() {
        val base = data.model("azeb-skirmisher"); val v = data.model("azeb-skirmisher+musical-instrument")
        assertEquals(base.id, v.id)
        assertEquals(data.totalCost(base) + 15, data.totalCost(v))
    }

    @Test
    fun `fanfare adds a die to a dash near an instrument and mehteran adds another`() {
        val far = p(2, 2)
        // plain Risky roll is 2 dice
        assertEquals(2, dashDiceRolled(Triple(0, "azeb-skirmisher", far), Triple(1, "azeb-skirmisher", p(28, 0))))
        // an instrument carrier within 4" (the dasher itself counts): +1 die
        assertEquals(3, dashDiceRolled(Triple(0, "azeb-skirmisher+musical-instrument", far), Triple(1, "azeb-skirmisher", p(28, 0))))
        // a Janissary near the instrument: Fanfare +1 and Mehterân +1
        assertEquals(4, dashDiceRolled(Triple(0, "janissary", far), Triple(1, "azeb-skirmisher", p(28, 0)), Triple(0, "azeb-skirmisher+musical-instrument", p(4, 3))).let { it })
        // the instrument is too far away: no bonus
        assertEquals(2, dashDiceRolled(Triple(0, "janissary", far), Triple(1, "azeb-skirmisher", p(28, 0)), Triple(0, "azeb-skirmisher+musical-instrument", p(12, 2))).let { it })
    }

    @Test
    fun `a pilgrim must end its dash as close as it can to a visible enemy`() {
        val pilgrim = data.model("azeb-skirmisher").copy(keywords = listOf("PILGRIM"))
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 0, 0, pilgrim, p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(20, 2)))
        val g = GameState(data, b, ms, 5, cache); g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        val cells = g.dashes().map { it.to }
        assertTrue(cells.isNotEmpty())
        assertEquals(1, cells.map { cheb(it, p(20, 2)) }.toSet().size)
        assertTrue(g.legalActions().filterIsInstance<Action.Move>().map { it.to }.toSet().size > cells.size)   // Move stays free
    }

    @Test
    fun `an elite pilgrim or one with no visible enemy dashes freely`() {
        val elite = data.model("azeb-skirmisher").copy(keywords = listOf("PILGRIM", "ELITE"))
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 0, 0, elite, p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(20, 2)))
        val g = GameState(data, b, ms, 5, cache); g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        assertTrue(g.dashes().map { cheb(it.to, p(20, 2)) }.toSet().size > 1)

        val walled = Board(30, 5, List(150) { if (it % 30 == 10) Terrain.WALL else Terrain.OPEN })
        val pil = data.model("azeb-skirmisher").copy(keywords = listOf("PILGRIM"))
        val ms2 = listOf(ModelState(0, 0, 0, pil, p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(20, 2)))
        val g2 = GameState(data, walled, ms2, 5, cache); g2.startTurn(SeededRng(1)); g2.beginActivation(ms2[0])
        assertTrue(g2.dashes().map { cheb(it.to, p(20, 2)) }.toSet().size > 1)
    }

    @Test
    fun `the ai dashes to set up a charge on an enemy that is out of range`() {
        val b = Board(40, 5, List(200) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 0, 0, data.model("lion-of-jabir"), p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(19, 2)))
        val g = GameState(data, b, ms, 5, cache); g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        assertTrue(g.legalActions().none { it is Action.Charge })
        val pick = HeuristicAi(Personality.AGGRESSIVE).pickAction(g, g.legalActions(), SeededRng(4))
        assertTrue(pick is Action.Dash, "expected a Dash, got $pick")
    }
}
