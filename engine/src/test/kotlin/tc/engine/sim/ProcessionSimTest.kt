package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Variants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-14: Procession of the Sacred Affliction rules (Procession compendium V1.1) and its variants (Knights of Saint Lazarus, Blessed Flock, p.44). */
class ProcessionSimTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun variant(v: String, key: String) = data.model(Variants.granted(Variants.byId(v)!!, key))
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, start: Boolean = true): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }

    @Test fun `Gift of the Sacrament - a Success removes 1 Blood Marker from a friend within 6 inches (p20)`() {
        val g = game(Triple(0, m("lazarist-prophet"), p(3, 3)), Triple(0, m("leper-pilgrim"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        g.models[1].blood = 2
        val gift = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "gift-of-the-sacrament" }
        assertEquals(listOf(1), gift.map { it.targetId })
        g.apply(gift.single(), ScriptedRng(List(10) { 4 }))
        assertEquals(1, g.models[1].blood)
    }

    @Test fun `Wrath of God - Blood Markers are never placed next to the model (p11)`() {
        val g = game(Triple(0, m("leper-pilgrim+wrath-of-god"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        g.addBlood(g.models[0], 2)
        assertEquals(0, g.models[0].blood)
    }

    @Test fun `Repudiation of Sin - a Melee Attack on a HERETIC places 1 extra Blood Marker even with No Effect (p17)`() {
        val g = game(Triple(0, m("leper-pilgrim+penitents-phylactery+trench-club"), p(5, 3)), Triple(1, m("heretic-trooper"), p(6, 3)))
        g.apply(g.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(2) { 4 } + List(30) { 1 }))
        val bare = game(Triple(0, m("leper-pilgrim+trench-club"), p(5, 3)), Triple(1, m("heretic-trooper"), p(6, 3)))
        bare.apply(bare.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(2) { 4 } + List(30) { 1 }))
        assertEquals(bare.models[1].blood + 1, g.models[1].blood)
        val other = game(Triple(0, m("leper-pilgrim+penitents-phylactery+trench-club"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        other.apply(other.legalActions().filterIsInstance<Action.Fight>().first { it.targetId == 1 }, ScriptedRng(List(2) { 4 } + List(30) { 1 }))
        assertEquals(bare.models[1].blood, other.models[1].blood, "not a HERETIC, THE COURT or BLACK GRAIL model")
    }

    @Test fun `Leap of Faith and Gathering Call - +1 DICE to Risky Dash rolls (p17)`() {
        val g = game(Triple(0, m("leper-pilgrim+ragged-vestments"), p(3, 3)), Triple(0, m("leper-pilgrim+ragged-vestments+trench-shield"), p(3, 5)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertEquals(1, g.agile(g.models[0])); assertEquals(0, g.agile(g.models[1]), "not with a Shield")
        val b = game(Triple(0, m("leper-pilgrim"), p(3, 3)), Triple(0, m("lazarist-prophet+bells-of-warding"), p(5, 3)), Triple(0, m("leper-pilgrim"), p(12, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertEquals(1, b.dashDice(b.models[0])); assertEquals(0, b.dashDice(b.models[2]), "more than 4 inches from the Bells")
    }

    @Test fun `Blessed Millstone - freed after taking an enemy Out of Action, full Movement plus 1 inch (p16)`() {
        val g = game(Triple(0, m("leper-pilgrim+blessed-millstone"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val lp = g.models[0]
        assertEquals(5, g.moveStat(lp)); assertTrue(g.crushing(lp))
        g.procesionKill(lp, g.models[1])
        assertEquals(7, g.moveStat(lp)); assertFalse(g.crushing(lp))
    }

    @Test fun `Knightly Code - a Blood Marker off the Knight or a friend within 3 inches, a Blessing Marker for an ELITE kill (p44)`() {
        val g = game(Triple(0, m("leper-knight"), p(3, 3)), Triple(0, m("procession-stigmatic-nun"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), Triple(1, m("yuzbasi"), p(25, 5)))
        g.models[1].blood = 2
        g.procesionKill(g.models[0], g.models[2])
        assertEquals(1, g.models[1].blood)
        g.procesionKill(g.models[0], g.models[3])
        assertEquals(1, g.models[0].blessing); assertEquals(1, g.models[1].blood)
    }

    @Test fun `Sacred Code - Knights of Saint Lazarus models never Retreat voluntarily (p44)`() {
        val g = game(Triple(0, m("procession-stigmatic-nun"), p(5, 3)), Triple(0, m("leper-knight"), p(5, 6)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        assertTrue(g.legalActions().none { it is Action.Retreat })
        val plain = game(Triple(0, m("procession-stigmatic-nun"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        assertTrue(plain.legalActions().any { it is Action.Retreat })
    }

    @Test fun `Guidance - a Flock Communicant more than 6 inches from a Castigator rolls Risky (p44)`() {
        val far = game(Triple(0, variant("flock", "lazarist-communicant"), p(3, 3)), Triple(0, m("lazarist-castigator"), p(15, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertTrue(far.guidanceRisky(far.models[0]))
        val near = game(Triple(0, variant("flock", "lazarist-communicant"), p(3, 3)), Triple(0, m("lazarist-castigator"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertFalse(near.guidanceRisky(near.models[0]))
        val plain = game(Triple(0, m("lazarist-communicant"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertFalse(plain.guidanceRisky(plain.models[0]), "only in the Blessed Flock")
    }
}
