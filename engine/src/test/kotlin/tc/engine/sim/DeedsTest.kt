package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-4 (`docs/plans/2026-12-18-scenarios-4-glorious-deeds-for-every-scenario.md`): the Glorious Deeds added or corrected against the V1.1
 * Rulebook, and Elimination's scoring (kill points as in XII plus 5 VP per deed, this app's own values).
 */
class DeedsTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** A 20x11 table; `pieces` maps cells to (kind, obstacle height), as in SightTest. */
    private fun board(pieces: Map<Pos, Pair<Terrain, Int>> = emptyMap()): Board {
        val w = 20; val h = 11
        fun at(i: Int) = Pos(i % w, i / w)
        return Board(w, h, List(w * h) { pieces[at(it)]?.first ?: Terrain.OPEN }, List(w * h) { 0 }, obstacles = List(w * h) { pieces[at(it)]?.second ?: 0 })
    }

    private fun game(sc: Scenario, b: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, sc.turns, cache, scenario = sc)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        for (m in models) m.toughUsed = true   // the Lieutenant (ELITE, LEADER) is TOUGH: one Injury Roll takes it Out of Action
        return g
    }

    /** Every die a 6: the attack hits and the Injury Roll takes the target Out of Action. */
    private val sixes get() = ScriptedRng(List(60) { 6 })

    private fun GameState.shoot(a: Int = 0, t: Int = 1) { val m = models[a]; resolveAttack(m, rangedWeapons(m).first(), models[t], sixes) }
    private fun GameState.strike(a: Int = 0, t: Int = 1) { val m = models[a]; resolveAttack(m, meleeWeapons(m).first(), models[t], sixes) }

    /** A 1" barricade in column `x`, rows 4-6. */
    private fun barricade(x: Int) = (4..6).associate { Pos(x, it) to (Terrain.COVER to 1) }

    @Test fun `p80 Sharpshooter scores when the shooter is in cover at Long Range on an ELITE`() {
        val g = game(Scenario.SKIRMISH, board(barricade(3)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "jabirean-alchemist", p(14, 5)))
        assertTrue(g.inCover(g.models[1], g.models[0]), "the shooter touches the barricade between it and the target")
        assertEquals(tc.engine.rules.RangeBand.LONG, g.attackContext(g.models[0], g.rangedWeapons(g.models[0]).first(), g.models[1]).range)
        g.shoot()
        assertFalse(g.models[1].alive)
        assertTrue("Sharpshooter" in g.deeds[0], "${g.deeds[0]}")
    }

    @Test fun `p80 Sharpshooter does not score when only the target is in cover`() {
        val g = game(Scenario.SKIRMISH, board(barricade(13)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "jabirean-alchemist", p(14, 5)))
        g.shoot()
        assertFalse(g.models[1].alive)
        assertFalse("Sharpshooter" in g.deeds[0])
    }

    @Test fun `p80 Sharpshooter needs an ELITE target`() {
        val g = game(Scenario.SKIRMISH, board(barricade(3)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(14, 5)))
        g.shoot()
        assertFalse(g.models[1].alive)
        assertFalse("Sharpshooter" in g.deeds[0])
    }

    @Test fun `scenario I no longer scores the Sniper deed of earlier rules`() {
        assertFalse("Sniper" in Scenario.I.deedVp)
        val g = game(Scenario.I, board(barricade(13)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "jabirean-alchemist", p(14, 5)))
        g.shoot()
        assertTrue(g.deeds[0].isEmpty(), "${g.deeds[0]}")
    }

    @Test fun `p88 The Other Dragon is an enemy with ELITE and LEADER taken Out of Action`() {
        val g = game(Scenario.SKIRMISH, board(), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "lieutenant", p(6, 5)))
        g.strike()
        assertFalse(g.models[1].alive)
        assertTrue("The Other Dragon" in g.deeds[0])
        val h = game(Scenario.SKIRMISH, board(), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "jabirean-alchemist", p(6, 5)))
        h.strike()
        assertFalse(h.models[1].alive)
        assertFalse("The Other Dragon" in h.deeds[0], "ELITE without LEADER")
    }

    @Test fun `p93 The Real Killer takes Out of Action an enemy on Difficult or Dangerous ground`() {
        for (ground in listOf(Terrain.DIFFICULT, Terrain.DANGEROUS)) {
            val g = game(Scenario.IX, board(mapOf(p(6, 5) to (ground to 0))), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "azeb-skirmisher", p(6, 5)))
            g.strike()
            assertFalse(g.models[1].alive)
            assertTrue("The Real Killer" in g.deeds[0], "$ground")
        }
        val open = game(Scenario.IX, board(), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "azeb-skirmisher", p(6, 5)))
        open.strike()
        assertFalse(open.models[1].alive)
        assertFalse("The Real Killer" in open.deeds[0])
    }

    @Test fun `p98 no Glorious Deed scores in XII, only the kill points`() {
        val g = game(Scenario.XII, board(), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "lieutenant", p(6, 5)))
        g.strike()
        assertFalse(g.models[1].alive)
        assertTrue(g.deeds[0].isEmpty())
        assertEquals((g.cost(g.models[1]) + 9) / 10, g.vp[0])
    }

    @Test fun `Elimination scores kill points and 5 VP per deed, and the total decides the winner`() {
        // side B has taken more ducats (as if it had killed models); side A kills the Lieutenant and completes The Other Dragon
        val g = game(Scenario.SKIRMISH, board(), Triple(0, "azeb-skirmisher", p(5, 5)), Triple(1, "lieutenant", p(6, 5)),
            Triple(1, "azeb-skirmisher", p(15, 2)), Triple(1, "azeb-skirmisher", p(15, 8)), Triple(1, "azeb-skirmisher", p(15, 5)))
        val kill = (g.cost(g.models[1]) + 9) / 10
        g.vp[1] = kill + 2
        g.strike()
        assertFalse(g.models[1].alive)
        assertEquals(kill, g.vp[0], "ceil(cost / 10) for the enemy taken Out of Action")
        g.turn = g.maxTurns
        g.endTurn(sixes)
        assertTrue(g.over)
        assertEquals(kill + 5, g.vp[0], "The Other Dragon is worth 5 VP in Elimination")
        assertEquals(0, g.winner, g.endReason)
    }
}
