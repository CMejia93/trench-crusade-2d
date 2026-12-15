package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * SIM-10. Court of the Seven-Headed Serpent, Wrath, p.38, Spear of Apollyon: "measure a straight line 1mm wide and up to 12" long from the model taking
 * the Rend the World ACTION to a point on the battlefield, on a terrain piece or a model's base that is also in its Line of Sight". Before, only enemy
 * positions were offered; now any point in Line of Sight within 12" is (a point is a cell centre).
 */
class RendAtPointTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(sin: Int, vararg others: Triple<Int, ModelDef, Pos>, walls: Set<Pos> = emptySet()): GameState {
        val spear = data.model("hell-knight+~hellblade+spear-of-apollyon").let { it.copy(abilities = it.abilities + "exterminans-omnium") }
        val b = Board(30, 8, List(240) { if (Pos(it % 30, it / 30) in walls) Terrain.WALL else Terrain.OPEN })
        val models = (listOf(Triple(0, spear, p(5, 3))) + others).mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        g.models[0].sin = sin
        return g
    }

    @Test fun `p38 a line to an empty point touches every model on it`() {
        // the line from (5,3) to the empty point (12,3) passes a Wretched at 8 and a Hell Knight at 10
        val g = game(3, Triple(1, data.model("wretched"), p(8, 3)), Triple(1, data.model("hell-knight"), p(10, 3)), Triple(1, data.model("wretched"), p(20, 6)))
        val m = g.models[0]
        assertNull(g.rendReason(m, p(12, 3)))
        val a = g.rendAction(m, p(12, 3), 3)
        assertEquals(-1, a.targetId, "no model at the point")
        assertTrue(a !in g.legalActions(), "an empty point is not listed: it is checked like a point shot")
        g.apply(a, ScriptedRng(listOf(2, 6, 4)))
        assertEquals(0, g.models[0].sin)
        assertEquals(2, g.models[0].blood, "the lowest die on the attacker")
        assertEquals(6, g.models[2].blood, "the highest on the Hell Knight")
        assertEquals(4, g.models[1].blood)
    }

    @Test fun `p38 the point must be within 12 inches and in Line of Sight`() {
        val g = game(2, Triple(1, data.model("hell-knight"), p(10, 3)), walls = setOf(p(6, 6), p(7, 6)))
        val m = g.models[0]
        assertNotNull(g.rendReason(m, p(19, 3)), "13.5\" from the base")
        assertEquals("no Line of Sight", g.rendReason(m, p(8, 7)))
        assertNotNull(g.rendReason(m, p(5, 3)), "its own position")
        assertNull(g.rendReason(m, p(10, 3)), "an enemy's base is a point too")
        assertEquals(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "rend-the-world" && it.cmd == "10,3:1" }, g.rendAction(m, p(10, 3), 1),
            "at an enemy it is the listed action")
    }

    @Test fun `p38 the point is on a model's base wherever that base reaches`() {
        // the Brazen Bull's 60mm base at (10,3) lies over the centre of (11,3); the Wretched at the corner of (14,6) leaves the centre of its cell free (SIM-27)
        val g = game(2, Triple(1, data.model("brazen-bull"), p(10, 3)), Triple(0, data.model("wretched"), p(14, 6)))
        g.models[2].at = Pt(1499, 699)
        assertNull(g.rendReason(g.models[0], p(11, 3)))
        assertEquals(1, g.rendAction(g.models[0], p(11, 3), 1).targetId)
        assertEquals(p(14, 6), g.models[2].pos)
        assertNull(g.rendReason(g.models[0], p(14, 6)))
        assertEquals(-1, g.rendAction(g.models[0], p(14, 6), 1).targetId)
        assertNull(g.baseAt(Pt.centreOf(p(14, 6))))
    }

    @Test fun `p38 no more dice than models on the line, and not without Sin`() {
        val g = game(4, Triple(1, data.model("hell-knight"), p(20, 6)))
        val m = g.models[0]
        assertTrue(g.canRendAt(m, p(12, 3), 1), "the attacker alone is on the line")
        assertTrue(!g.canRendAt(m, p(12, 3), 2))
        assertFailsWith<IllegalArgumentException> { g.apply(g.rendAction(m, p(12, 3), 2), SeededRng(1)) }
        val none = game(0, Triple(1, data.model("hell-knight"), p(10, 3)))
        assertNotNull(none.rendReason(none.models[0], p(12, 3)), "no Sin Markers")
    }
}
