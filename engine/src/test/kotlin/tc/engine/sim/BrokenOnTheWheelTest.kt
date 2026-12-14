package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SIM-2 batch 6: Broken on the Wheel (Anchorite Shrine; Trench Pilgrims compendium V1.1 p.12, Procession of the Sacred Affliction p.26). */
class BrokenOnTheWheelTest {
    private val data = TestShared.data
    private fun game(vararg ms: Pair<Int, String>): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, key) -> ModelState(i, side, i, data.model(key), Pos(3 + 2 * i, 3)) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        return g
    }

    @Test fun `the broken model leaves the warband and the Shrine has Armour 0 and no TOUGH or NEGATE SHRAPNEL`() {
        val g = game(0 to "anchorite-shrine", 0 to "ecclesiastic-prisoner", 0 to "trench-pilgrim", 1 to "azeb-skirmisher")
        val shrine = g.models[0]
        assertEquals(listOf(1, 2), g.wheelVictims(shrine).map { it.id })
        assertEquals(1, g.aiWheelVictim(g.wheelVictims(shrine))?.id, "the AI breaks the Prisoner")
        g.breakOnWheel(shrine, g.models[1])
        assertEquals(Status.OUT, g.models[1].status)
        assertEquals(0, Resolver.armourOf(data, shrine.def.key))
        assertFalse(Resolver.hasTough(data, shrine.def.key))
        assertFalse("NEGATE SHRAPNEL" in shrine.def.keywords)
        assertTrue(g.wheelVictims(shrine).isEmpty(), "only one model per game")
    }

    @Test fun `Down is a Minor Hit, the first Out of Action is No Effect and gives back Armour -3 and TOUGH`() {
        val g = game(0 to "anchorite-shrine", 0 to "ecclesiastic-prisoner", 1 to "azeb-skirmisher")
        val shrine = g.models[0]
        g.breakOnWheel(shrine, g.models[1])
        g.applyHazardInjury(shrine, 0, ScriptedRng(listOf(4, 4)), "falls", armour = false)   // 8: Down
        assertEquals(Status.ACTIVE, shrine.status, "Down is treated as a Minor Hit")
        shrine.blood = 2
        g.applyHazardInjury(shrine, 0, ScriptedRng(listOf(6, 6)), "falls", armour = false)   // 12: Out of Action
        assertEquals(Status.ACTIVE, shrine.status, "the first Out of Action is No Effect")
        assertEquals(0, shrine.blood, "its Blood Markers are removed")
        assertEquals(3, Resolver.armourOf(data, shrine.def.key))
        assertTrue(Resolver.hasTough(data, shrine.def.key) && !shrine.toughUsed)
        assertTrue("NEGATE SHRAPNEL" in shrine.def.keywords)
        g.applyHazardInjury(shrine, 0, ScriptedRng(listOf(6, 6)), "falls", armour = false)
        assertEquals(Status.DOWN, shrine.status, "now TOUGH turns the next Out of Action into Down")
    }

    @Test fun `never a Wrath of God model, never a War Pilgrimage of Saint Methodius, and the Procession breaks Leper-Pilgrims`() {
        val p = game(0 to "procession-anchorite-shrine", 0 to "leper-pilgrim", 1 to "azeb-skirmisher")
        assertEquals(listOf(1), p.wheelVictims(p.models[0]).map { it.id })
        assertNull(p.aiWheelVictim(p.wheelVictims(p.models[0])), "the AI keeps its Pilgrims")
        val w = game(0 to "procession-anchorite-shrine", 0 to "leper-pilgrim+wrath-of-god", 1 to "azeb-skirmisher")
        assertTrue(w.wheelVictims(w.models[0]).isEmpty())
        val m = game(0 to "anchorite-shrine+mortal-sin", 0 to "ecclesiastic-prisoner", 1 to "azeb-skirmisher")
        assertTrue(m.wheelVictims(m.models[0]).isEmpty())
    }

    @Test fun `deployment breaks the Prisoner before any model is placed`() {
        val g = game(0 to "anchorite-shrine", 0 to "ecclesiastic-prisoner", 1 to "azeb-skirmisher")
        g.models.forEach { it.pos = Pos(0, 0) }
        val order = Deployment.run(g, SeededRng(3), null) { DeployChoice.Auto }
        assertTrue(order.first().contains("broken on"), order.first())
        assertEquals(Status.OUT, g.models[1].status)
        assertTrue("on-the-wheel" in g.models[0].usedUp)
    }
}
