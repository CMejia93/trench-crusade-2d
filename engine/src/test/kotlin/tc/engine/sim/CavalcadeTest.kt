package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Variants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-4: Cavalcade of the Tenth Plague (Trench Pilgrims compendium V1.1, p.14). */
class CavalcadeTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun cav(key: String) = data.model(Variants.granted(Variants.byId("cavalcade"), key))
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, start: Boolean = true): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }

    @Test fun `Day of His Wrath - replaces Laying on of Hands, a Success makes an IGNORE ARMOUR Injury Roll on an enemy within 3 inches`() {
        val g = game(Triple(0, cav("war-prophet"), p(3, 3)), Triple(0, m("stigmatic-nun"), p(3, 5)), Triple(1, m("azeb-skirmisher"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(12, 3)))
        g.models[1].blood = 2
        val casts = g.legalActions().filterIsInstance<Action.Cast>()
        assertTrue(casts.none { it.spell == "laying-on-of-hands" })
        assertEquals(listOf(2), casts.filter { it.spell == "day-of-his-wrath" }.map { it.targetId }, "only the enemy within 3 inches")
        assertTrue(g.actionRoll(g.models[0], Action.Cast("day-of-his-wrath", 2))!!.risky)
        g.apply(Action.Cast("day-of-his-wrath", 2), ScriptedRng(List(10) { 6 }))
        assertEquals(Status.OUT, g.models[2].status, "sixes: Out of Action")
        val miss = game(Triple(0, cav("war-prophet"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(5, 3)))
        miss.apply(Action.Cast("day-of-his-wrath", 1), ScriptedRng(List(10) { 1 }))
        assertTrue(miss.act.ended, "Risky: a Failure ends the Activation")
        assertEquals(Status.ACTIVE, miss.models[1].status)
    }

    @Test fun `Favour of the Lord - one Blessing Marker at the start of each Turn, ELITE first`() {
        val g = game(Triple(0, cav("war-prophet"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(3, 5)), Triple(1, m("azeb-skirmisher"), p(20, 3)), start = false)
        g.startTurn(SeededRng(1))
        assertEquals(1, g.models[0].blessing); assertEquals(0, g.models[1].blessing)
        g.startTurn(SeededRng(1))
        assertEquals(2, g.models.sumOf { it.blessing })
        val plain = game(Triple(0, m("war-prophet"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(20, 3)), start = false)
        plain.startTurn(SeededRng(1))
        assertEquals(0, plain.models[0].blessing, "not a Cavalcade")
    }

    @Test fun `Purifying Rite - moves one Blessing Marker to a friendly PILGRIM within 6 inches in sight`() {
        val g = game(Triple(0, m("stigmatic-nun+hyssop-weave"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        g.models[0].blessing = 2
        g.apply(Action.Cast("purifying-rite", 1), ScriptedRng(emptyList()))
        assertEquals(1, g.models[0].blessing); assertEquals(1, g.models[1].blessing)
    }

    @Test fun `Warded by Blood - the first Blood Marker on a model with a Sacrificial Lamb is ignored`() {
        val g = game(Triple(0, m("trench-pilgrim+sacrificial-lamb"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        g.addBlood(g.models[0], 1)
        assertEquals(0, g.models[0].blood)
        g.addBlood(g.models[0], 2)
        assertEquals(2, g.models[0].blood, "only the first")
    }

    @Test fun `only the campaign rule is left as not simulated`() {
        assertEquals(listOf("Blood of the Lamb: the Castigators' extra Battle Scar (campaign)"), Variants.byId("cavalcade")!!.notSimulated)
        for (id in listOf("day-of-his-wrath", "hyssop-weave", "sacrificial-lamb")) assertFalse("UNMODELED" in data.rule(id).tags, id)
    }
}
