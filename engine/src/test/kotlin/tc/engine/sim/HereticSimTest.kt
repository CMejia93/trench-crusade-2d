package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-15 batch 1: small Heretic Legions and Naval Raiders rules (Heretic Legions and Heretic Naval Raiders compendia V1.1). */
class HereticSimTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun ModelDef.with(ability: String = "", gear: String = "") =
        copy(abilities = if (ability.isEmpty()) abilities else abilities + ability, gear = if (gear.isEmpty()) this.gear else this.gear + gear)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `Levitate and the Leviathan Bell - no Risky roll to Climb or Jump, no Injury Roll for a Fall`() {
        val g = game(Triple(0, m("artillery-witch"), p(3, 3)), Triple(0, m("sea-hag"), p(5, 3)), Triple(0, m("chorister").with("leviathan-bell"), p(7, 3)), Triple(1, m("heretic-trooper"), p(25, 3)))
        assertTrue(g.levitates(g.models[0])); assertTrue(g.levitates(g.models[1])); assertTrue(g.levitates(g.models[2]))
        assertEquals("Leviathan Bell", g.levitateName(g.models[2]))
        assertFalse(g.levitates(g.models[3]))
    }

    @Test fun `Dark Blessing - a Wretched taken Out gives the nearest ELITE HERETIC a Blessing Marker (Legions p8)`() {
        val g = game(Triple(0, m("heretic-trooper"), p(3, 3)), Triple(0, m("legion-wretched"), p(10, 3)), Triple(0, m("chorister"), p(12, 3)), Triple(0, m("heretic-priest"), p(20, 3)), Triple(1, m("heretic-trooper"), p(25, 3)))
        g.darkBlessing(g.models[1])
        assertEquals(1, g.models[2].blessing); assertEquals(0, g.models[3].blessing)
        g.darkBlessing(g.models[0]); assertEquals(1, g.models[2].blessing, "only a Wretched")
    }

    @Test fun `Abiotic Life - -1 INJURY DICE against GAS attacks (Legions p10)`() {
        val gas = data.weapons.getValue("gas-bombs")
        val g = game(Triple(1, m("artillery-witch"), p(3, 3)), Triple(0, m("artillery-witch"), p(8, 3)), Triple(0, m("heretic-trooper"), p(10, 3)))
        val c = g.attackContext(g.models[0], gas, g.models[1])
        assertTrue(c.injParts.any { it.first.startsWith("Abiotic Life") && it.second == -1 })
        assertTrue(g.attackContext(g.models[0], gas, g.models[2]).injParts.none { it.first.startsWith("Abiotic Life") })
    }

    @Test fun `Chosen Sons - the first melee kill gives TOUGH (Naval Raiders, Leviathan Shoal)`() {
        var gained = false
        for (seed in 1L..60L) {
            val g = game(Triple(0, m("anointed-heretic-raider+boarding-axe").with("chosen-sons"), p(3, 3)), Triple(1, m("naval-wretched"), p(4, 3)))
            val a = g.models[0]
            g.resolveAttack(a, data.weaponsOf(a.def).first { it.kind == tc.engine.data.WeaponKind.MELEE }, g.models[1], SeededRng(seed))
            if (!g.models[1].alive) { assertTrue(tc.engine.rules.Resolver.hasTough(data, a.def.key)); gained = true; break } else assertFalse(tc.engine.rules.Resolver.hasTough(data, a.def.key))
        }
        assertTrue(gained)
    }

    @Test fun `Blood Frenzy - once a game, +1 DICE to Melee Attacks when a model within 1 inch is bloodied (Naval Raiders)`() {
        val g = game(Triple(0, m("anointed-heretic-raider+boarding-axe").with(gear = "shark-tooth-talisman"), p(3, 3)), Triple(1, m("heretic-trooper"), p(4, 3)))
        val a = g.models[0]; val t = g.models[1]
        val w = data.weaponsOf(a.def).first { it.kind == tc.engine.data.WeaponKind.MELEE }
        g.doFight(a, t, w, SeededRng(3))
        assertFalse("blood-frenzy" in a.usedUp, "no Blood Markers nearby")
        val g2 = game(Triple(0, m("anointed-heretic-raider+boarding-axe").with(gear = "shark-tooth-talisman"), p(3, 3)), Triple(1, m("heretic-trooper"), p(4, 3)))
        g2.models[1].blood = 1
        g2.doFight(g2.models[0], g2.models[1], w, SeededRng(3))
        assertTrue("blood-frenzy" in g2.models[0].usedUp)
    }
}
