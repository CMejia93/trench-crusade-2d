package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.RollResult
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** APP-7: attack preview gaps (docs/plans/2026-12-13-app-7-preview-gaps.md). G3: Lance of Asmoday, New Sensations (Court, Lust p.27). */
class AreaPreviewGapsTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `G3 - the Lance shows the enemies within 2 inches of the target, Down on a Critical, with the chance of a Critical`() {
        val g = game(Triple(0, data.model("hell-knight+lance-of-asmoday"), p(2, 2)), Triple(1, data.model("hell-knight"), p(12, 2)),
            Triple(1, data.model("wretched"), p(13, 3)), Triple(1, data.model("wretched"), p(25, 2)))
        val w = data.weapon("lance-of-asmoday")
        val area = assertNotNull(g.weaponArea(g.models[0], w, g.models[1]))
        assertEquals(listOf(2), area.affected.filter { it.role == AreaRole.ON_CRITICAL }.map { it.model.id })
        val spec = g.cache.get(g.attackContext(g.models[0], w, g.models[1])).first.spec
        val crit = SuccessRoll.probabilities(spec.hitNet, spec.critAt).getValue(RollResult.CRITICAL).toDouble()
        val row = g.areaOdds(g.models[0], w, area).first { it.model.id == 2 }
        assertEquals(crit, row.pDown, 1e-12)
        assertTrue(crit > 0)
    }

    @Test fun `G4 - a Slavemaster command to shoot a BLAST weapon shows the blast around the target of the Fiend`() {
        val g = game(Triple(0, data.model("sorcerer+slavemaster"), p(2, 2)), Triple(0, data.model("yoke-fiend+frag-grenade"), p(10, 2)),
            Triple(1, data.model("azeb-skirmisher"), p(15, 2)), Triple(1, data.model("azeb-skirmisher"), p(16, 3)))
        g.models[0].sin = 1
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "slavemaster" && it.cmd == "shoot:2:frag-grenade" }
        val area = assertNotNull(g.castArea(g.models[0], cast))
        assertEquals(2, area.radius)
        assertTrue(area.affected.any { it.model.id == 3 && it.role == AreaRole.BLAST })
        assertEquals(area, g.weaponArea(g.models[1], data.weapon("frag-grenade"), g.models[2]))
    }
}
