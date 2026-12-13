package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-13 batch 1: INFECTION MARKERS (Rulebook p.26 keyword; Black Grail compendium p.6) and the small Black Grail rules built on them. */
class InfectionMarkersTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, activate: Int = 0): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); if (activate >= 0) g.beginActivation(models[activate])
        return g
    }

    @Test fun `an INFECTION MARKERS attack places Infection Markers, not Blood Markers (Rulebook p26)`() {
        var placed = false
        for (seed in 1L..60L) {
            val g = game(Triple(0, m("plague-knight+plague-blade"), p(3, 3)), Triple(1, m("heretic-trooper"), p(4, 3)))
            val t = g.models[1]
            g.resolveAttack(g.models[0], data.weapons.getValue("plague-blade"), t, SeededRng(seed))
            assertEquals(0, t.blood, "seed $seed")
            if (t.infection > 0) { placed = true; break }
        }
        assertTrue(placed)
    }

    @Test fun `the infection spreads when the model Activates, up to 6 beside 6 Blood Markers (Black Grail p6)`() {
        val g = game(Triple(1, m("heretic-trooper"), p(4, 3)), Triple(0, m("plague-knight"), p(20, 3)), activate = -1)
        val t = g.models[0]; t.infection = 2; t.blood = 6
        g.beginActivation(t)
        assertEquals(3, t.infection); assertEquals(6, t.blood)
        val h = game(Triple(1, m("heretic-trooper"), p(4, 3)), Triple(0, m("plague-knight"), p(20, 3)), activate = -1)
        h.models[0].infection = 6; h.beginActivation(h.models[0]); assertEquals(6, h.models[0].infection)
        val clean = game(Triple(1, m("heretic-trooper"), p(4, 3)), Triple(0, m("plague-knight"), p(20, 3)), activate = -1)
        clean.beginActivation(clean.models[0]); assertEquals(0, clean.models[0].infection)
    }

    @Test fun `Infection Markers are spent like Blood Markers and combine with them, Blood first (Black Grail p6)`() {
        val g = game(Triple(0, m("heretic-trooper"), p(3, 3)), Triple(1, m("plague-knight"), p(20, 3)))
        val t = g.models[0]; t.blood = 1; t.infection = 2
        assertEquals(3, t.markers)
        t.spendMarkers(2); assertEquals(0, t.blood); assertEquals(1, t.infection)
    }

    @Test fun `Disease Carrier - an enemy Activated next to a Grail Hound gains an Infection Marker (Black Grail p15)`() {
        val g = game(Triple(1, m("heretic-trooper"), p(4, 3)), Triple(0, m("grail-hound"), p(5, 3)), Triple(1, m("heretic-trooper"), p(20, 3)), activate = -1)
        g.beginActivation(g.models[0]); assertEquals(1, g.models[0].infection)
        val far = game(Triple(1, m("heretic-trooper"), p(4, 3)), Triple(0, m("grail-hound"), p(12, 3)), activate = -1)
        far.beginActivation(far.models[0]); assertEquals(0, far.models[0].infection)
    }

    @Test fun `Terrifying - -1 DICE to the opponent's Morale unless it is Court or Black Grail (Black Grail p6)`() {
        val g = game(Triple(0, m("heretic-trooper"), p(3, 3)), Triple(1, m("plague-knight"), p(20, 3)))
        val plain = game(Triple(0, m("heretic-trooper"), p(3, 3)), Triple(1, m("heretic-trooper"), p(20, 3)))
        assertEquals(plain.moraleDice(0) - 1, g.moraleDice(0))
        assertEquals(plain.moraleDice(1), g.moraleDice(1), "the Black Grail side itself is not terrified")
    }

    @Test fun `Maddening Buzzing - enemy Success Rolls within 8 inches become Risky (Black Grail p14)`() {
        val g = game(Triple(0, m("heretic-trooper"), p(3, 3)), Triple(1, m("herald-of-beelzebub").let { it.copy(abilities = it.abilities + "maddening-buzzing") }, p(9, 3)), Triple(0, m("heretic-trooper"), p(25, 3)))
        assertTrue(g.lanxRisky(g.models[0])); assertFalse(g.lanxRisky(g.models[2]))
        assertFalse(g.lanxRisky(g.models[1]), "not its own side")
    }
}
