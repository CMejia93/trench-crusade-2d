package tc.engine.sim

import tc.engine.dice.ScriptedRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-16: a weapon loaded with Incendiary Ammunition has the FIRE Keyword for every rule (Rulebook p.24, AMMUNITION; p.40, Incendiary Ammunition). */
class IncendiaryFireTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, tc.engine.data.ModelDef, Pos>): GameState {
        val board = Board(30, 9, List(30 * 9) { Terrain.OPEN })
        val slots = IntArray(2)
        val g = GameState(data, board, ms.mapIndexed { i, (s, def, pos) -> ModelState(i, s, slots[s]++, def, pos) }, 5, TestShared.cache, ArrayList())
        g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }
        return g
    }
    private fun g2(shooter: tc.engine.data.ModelDef, target: String) = game(Triple(0, shooter, p(2, 4)), Triple(1, data.model(target), p(8, 4)))
    private val loaded get() = data.model("wretched-arquebus+incendiary-ammunition")
    private val plain get() = data.model("wretched-arquebus")
    private fun GameState.shoot() = apply(legalActions().filterIsInstance<Action.Shoot>().first(), ScriptedRng(List(40) { 4 }))   // a hit and an Injury Roll of 8
    private fun GameState.undead() = attackContext(models[0], data.weapon("arquebus"), models[1]).injParts.filter { "Undead Fortitude" in it.first }.sumOf { it.second }

    @Test fun `Undead Fortitude gives no -1 INJURY DICE against Incendiary Ammunition, in the attack and in the preview (Black Grail p 12, p 13, Rulebook p 24)`() {
        assertEquals(-1, g2(plain, "grail-thrall").undead(), "an ordinary arquebus: Undead Fortitude applies")
        assertEquals(0, g2(loaded, "grail-thrall").undead(), "the ammunition gives the weapon FIRE until the end of the game")
        assertEquals(0, g2(loaded, "corpse-guard").undead())
        val g = g2(loaded, "grail-thrall"); g.shoot()
        assertTrue(g.log!!.none { "Undead Fortitude" in it }, "${g.log}")
    }

    @Test fun `a Fire Shield takes away an INJURY DICE against Incendiary Ammunition (Rulebook p 24)`() {
        val ordinary = g2(plain, "janissary+fire-shield"); ordinary.shoot()
        assertTrue(ordinary.log!!.none { "Flame Repellent" in it }, "${ordinary.log}")
        val g = g2(loaded, "janissary+fire-shield"); g.shoot()
        assertTrue(g.log!!.any { "Flame Repellent" in it }, "${g.log}")
    }

    @Test fun `Exterminans Omnium gives a DEMONIC shooter a Sin Marker for an Incendiary shot (Court p 37, Rulebook p 24)`() {
        fun demonic(d: tc.engine.data.ModelDef) = d.copy(keywords = d.keywords + "DEMONIC", abilities = d.abilities + "exterminans-omnium")
        val g = g2(demonic(loaded), "azeb-skirmisher"); g.shoot()
        assertEquals(1, g.models[0].sin, "${g.log}")
        val o = g2(demonic(plain), "azeb-skirmisher"); o.shoot()
        assertEquals(0, o.models[0].sin, "an ordinary arquebus has no FIRE")
    }
}
