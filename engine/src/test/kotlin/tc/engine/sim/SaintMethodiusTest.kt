package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-14: the War Pilgrimage of Saint Methodius Anchorite kit (Trench Pilgrims compendium V1.1, pp.16-17). */
class SaintMethodiusTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>, start: Boolean = true): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, key, pos) -> ModelState(i, side, i, data.model(key), pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 3) = Triple(side, key, Pos(x, y))

    @Test fun `Autocannon Full Auto - AUTOMATIC 5 with RISKY and RELOAD, offered next to the plain shot`() {
        val g = game(t(0, "anchorite-shrine+anchorite-armoury+autocannon", 3), t(1, "azeb-skirmisher", 20))
        val shots = g.legalActions().filterIsInstance<Action.Shoot>().filter { it.weaponId == "autocannon" }
        assertEquals(setOf("", "fullauto"), shots.map { it.mode }.toSet())
        val fa = fullAuto(data.weapon("autocannon"))
        assertEquals(5, g.autoCount(fa))
        assertTrue("RISKY" in fa.tags && "RELOAD" in fa.tags && "AUTOMATIC 3" !in fa.tags)
    }

    @Test fun `Trench Mortar High Trajectory - no target within 6 inches`() {
        val near = game(t(0, "anchorite-shrine+anchorite-armoury+trench-mortar", 3), t(1, "azeb-skirmisher", 8))
        assertTrue(near.legalActions().filterIsInstance<Action.Shoot>().none { it.weaponId == "trench-mortar" }, "5 inches away")
        assertFalse(near.canShootPoint(near.models[0], data.weapon("trench-mortar"), Pos(6, 3)))
        val far = game(t(0, "anchorite-shrine+anchorite-armoury+trench-mortar", 3), t(1, "azeb-skirmisher", 14))
        assertTrue(far.legalActions().filterIsInstance<Action.Shoot>().any { it.weaponId == "trench-mortar" })
    }

    @Test fun `Gas Censer Cloud of Gas - every other model within 6 inches is hit, friend or foe, then it reloads`() {
        val g = game(t(0, "anchorite-shrine+anchorite-armoury+gas-censer", 3), t(0, "trench-pilgrim", 3, 6), t(1, "azeb-skirmisher", 7), t(1, "azeb-skirmisher", 20))
        assertEquals(listOf(1, 2), g.cloudVictims(g.models[0]).map { it.id })
        val cloud = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "cloud-of-gas" }
        g.apply(cloud, SeededRng(4))
        assertTrue(g.act.ended && g.act.endReason == EndReason.RELOAD)
        assertTrue(g.log!!.any { "Cloud of Gas" in it })
    }

    @Test fun `Grand Anchorite Impossible to Stop - it may Move while within 1 inch of an enemy`() {
        val grand = game(t(0, "anchorite-shrine+anchorite-armoury+grand-anchorite", 5), t(1, "azeb-skirmisher", 7))
        assertTrue(grand.near(grand.models[0], grand.models[1]))
        fun GameState.leaves() = legalActions().any { it is Action.Move && !touch(it.to, models[0], models[1]) }
        assertTrue(grand.leaves())
        val plain = game(t(0, "anchorite-shrine", 5), t(1, "azeb-skirmisher", 7))
        assertFalse(plain.leaves(), "any other may only Move beside the enemy (RULES-32)")
    }

    @Test fun `Holy Diesel Engine Advanced Design - +2 DICE on the Dash for a Blood Marker`() {
        val g = game(t(0, "anchorite-shrine+anchorite-armoury+holy-diesel-engine", 3), t(1, "azeb-skirmisher", 25))
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(List(8) { 6 }))
        assertEquals(1, g.models[0].blood)
        val plain = game(t(0, "anchorite-shrine", 3), t(1, "azeb-skirmisher", 25))
        plain.apply(plain.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(List(8) { 6 }))
        assertEquals(0, plain.models[0].blood)
    }

    @Test fun `Wrathful Cherub Face - an enemy without FEAR starting next to it must Retreat and may not Dash`() {
        val g = game(t(1, "azeb-skirmisher", 7), t(0, "anchorite-shrine+anchorite-armoury+wrathful-cherub-face", 5))
        assertTrue(g.act.cherub)
        val legal = g.legalActions()
        assertTrue(legal.all { it is Action.Retreat || it == Action.End } && legal.any { it is Action.Retreat }, "$legal")
        val plain = game(t(1, "azeb-skirmisher", 7), t(0, "anchorite-shrine", 5))
        assertFalse(plain.act.cherub)
    }

    @Test fun `Piston Legs Grind to Dust - a Melee Attack at a Down enemy on a base of 32mm or less within 1 inch`() {
        val g = game(t(0, "anchorite-shrine+anchorite-armoury+piston-legs", 5), t(1, "azeb-skirmisher", 7), start = false)
        g.models[1].status = Status.DOWN
        g.startTurn(SeededRng(1)); g.models[1].status = Status.DOWN; g.beginActivation(g.models[0])
        assertTrue(g.legalActions().filterIsInstance<Action.Cast>().any { it.spell == "grind-to-dust" && it.targetId == 1 })
        val up = game(t(0, "anchorite-shrine+anchorite-armoury+piston-legs", 5), t(1, "azeb-skirmisher", 7))
        assertTrue(up.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "grind-to-dust" }, "not while it stands")
    }
}
