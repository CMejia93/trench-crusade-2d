package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-3: the Mercenaries' rules (Mercenaries compendium V1.1). Batch 1: the Witchburner (p.10). */
class MercenariesSimTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, cells: List<Terrain> = List(240) { Terrain.OPEN }): GameState {
        val b = Board(30, 8, cells, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private val wb = "witchburner-antioch"

    @Test fun `Dignified Conduct - no Dash, no halved Movement when standing up, never a forced move`() {
        val g = game(Triple(0, m(wb), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertTrue(g.legalActions().none { it is Action.Dash })
        assertTrue(g.cannotBeMoved(g.models[0]))
        val down = game(Triple(1, m("azeb-skirmisher"), p(25, 3)), Triple(0, m(wb), p(3, 3)))
        down.models[1].status = Status.DOWN
        down.models[0].activated = true
        down.beginActivation(down.models[1])
        assertFalse(down.act.standingUp, "the Movement is not halved")
    }

    @Test fun `Divine Judgement - an 18 inch FIRE attack without Line of Sight that never takes a model Out of Action`() {
        val wall = List(240) { i -> if (i % 30 == 10) Terrain.WALL else Terrain.OPEN }
        val g = game(Triple(0, m(wb), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(15, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), cells = wall)
        assertFalse(g.sees(g.models[0], g.models[1]))
        val dj = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "divine-judgement" }
        assertEquals(listOf(1), dj.map { it.targetId }, "within 18 inches, out of sight")
        g.apply(dj.single(), ScriptedRng(List(60) { 6 }))
        assertEquals(Status.DOWN, g.models[1].status)
    }

    @Test fun `Found Guilty - a Gavel of Justice Injury Roll places 1 extra Blood Marker on a Fallen model`() {
        val g = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("heretic-trooper"), p(6, 3)))
        g.apply(g.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(3) { 4 } + List(30) { 1 }))
        val o = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        o.apply(o.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(3) { 4 } + List(30) { 1 }))
        assertEquals(o.models[1].blood + 1, g.models[1].blood)
    }

    @Test fun `Elitist - may Move away from non-ELITE enemies, not from ELITE ones`() {
        val g = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        fun GameState.leaves() = legalActions().any { it is Action.Move && !touch(it.to, models[0], models[1]) }
        assertTrue(g.leaves())
        val e = game(Triple(0, m(wb), p(5, 3)), Triple(1, m("yuzbasi"), p(6, 3)))
        assertTrue(!e.leaves(), "it may only Move beside it (RULES-32)")
    }

    @Test fun `Ammunition Sacrament - a Risky roll gives a friend within 1 inch a Sacrament until the end of its next Activation (p7)`() {
        val g = game(Triple(0, m("ammo-monk-antioch"), p(5, 3)), Triple(0, m("trench-pilgrim+bolt-action-rifle"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val acts = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "ammunition-sacrament" }
        assertEquals(setOf("guided", "wrath", "echo"), acts.map { it.cmd }.toSet())
        g.apply(acts.single { it.cmd == "echo" }, ScriptedRng(List(10) { 4 }))
        val f = g.models[1]
        assertEquals("echo", f.sacrament)
        assertEquals(1, g.attackContext(f, g.data.weaponsOf(f.def).first { it.kind == tc.engine.data.WeaponKind.RANGED }, g.models[2]).injParts.sumOf { it.second })
        g.endActivation()
        assertEquals("echo", f.sacrament, "it has not had its next Activation yet")
        g.beginActivation(f); g.endActivation()
        assertEquals(null, f.sacrament)
        val miss = game(Triple(0, m("ammo-monk-antioch"), p(5, 3)), Triple(0, m("trench-pilgrim+bolt-action-rifle"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        miss.apply(Action.Cast("ammunition-sacrament", 1, 0, "guided"), ScriptedRng(List(10) { 1 }))
        assertTrue(miss.act.ended); assertEquals(null, miss.models[1].sacrament)
    }

    @Test fun `Cartridge of his Wrath - BLAST 2 and SHRAPNEL only on plain Ranged Weapons (p7)`() {
        val g = game(Triple(0, m("trench-pilgrim+bolt-action-rifle"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val f = g.models[0]; f.sacrament = "wrath"
        val rifle = g.data.weaponsOf(f.def).first { it.kind == tc.engine.data.WeaponKind.RANGED }
        assertEquals(2, g.blastRadius(g.sacramentWeapon(f, rifle)))
        assertTrue("SHRAPNEL" in g.sacramentWeapon(f, rifle).tags)
    }
}
