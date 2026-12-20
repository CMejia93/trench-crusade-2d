package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.Keep
import tc.engine.dice.Pool
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RollEventTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `detailed rolls use the rng exactly like plain rolls and mark the dropped dice`() {
        for (mode in Keep.entries) {
            val a = Pool.roll(4, 2, mode, SeededRng(7))
            val d = Pool.rollDetailed(4, 2, mode, SeededRng(7))
            assertEquals(a, d.sum)
            assertEquals(4, d.dice.size)
            assertEquals(if (mode == Keep.ALL) 4 else 2, d.kept.count { it })
            assertEquals(a, d.dice.filterIndexed { i, _ -> d.kept[i] }.sum())
        }
    }

    @Test
    fun `a failed dash emits one risky event that says the activation ends`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(28, 0)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(listOf(1, 1)))
        assertEquals(1, ev.size)
        assertTrue(ev[0].title.startsWith("RISKY DASH"))
        assertEquals(listOf(1, 1), ev[0].steps[0].dice)
        assertEquals(2, ev[0].steps[0].total)
        assertEquals(Tone.BAD, ev[0].tone)
        assertTrue(ev[0].outcome.contains("ACTIVATION ENDS"))
    }

    @Test
    fun `a dash near an instrument shows the extra dice`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(28, 0)), Triple(0, "azeb-skirmisher+musical-instrument", p(4, 3)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().first { it.to.x <= 4 }, SeededRng(3))
        assertEquals(2, ev[0].steps[0].netDice)
        assertEquals(4, ev[0].steps[0].dice.size)
        assertEquals(2, ev[0].steps[0].kept.count { it })
    }

    @Test
    fun `an attack emits a hit step and an injury step with consistent totals`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first(), ScriptedRng(listOf(6, 6, 6, 6, 6, 6, 6, 6, 6, 6)))
        val e = ev.last()
        assertEquals("HIT", e.steps[0].label)
        assertEquals(12, e.steps[0].total)
        assertEquals(2, e.steps.size)
        assertEquals("INJURY", e.steps[1].label)
        // APP-131: only the Injury step is marked, so the app draws its dice red
        assertEquals(listOf(false, true), e.steps.map { it.injury })
        assertEquals(e.steps[1].dice.filterIndexed { i, _ -> e.steps[1].kept[i] }.sum() + e.steps[1].flatMod, e.steps[1].total)
        assertTrue(e.outcome.startsWith("CRIT HIT") || e.outcome.startsWith("HIT"))
    }

    @Test
    fun `a miss emits a single hit step`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first(), ScriptedRng(listOf(1, 1, 1, 1, 1, 1)))
        assertEquals("MISS", ev.last().outcome)
        assertEquals(1, ev.last().steps.size)
    }

    @Test
    fun `event ids only grow`() {
        val g = game(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first(), SeededRng(11))
        assertEquals(ev.map { it.id }, ev.map { it.id }.sorted())
    }
}
