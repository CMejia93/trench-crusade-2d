package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.i18n.Tr
import tc.engine.play.Option
import tc.engine.play.TargetWay
import tc.engine.sim.Action

/**
 * The names on the target row's chips (APP-182) and the Eye view's zoom label. The row's own steps are in [TargetRowTest] and the engine's `TargetingTest`.
 */
class TargetPickTest {
    private fun shot(target: Int, weapon: String) = Option(Action.Shoot(target, weapon), weapon, null, target, weapon)
    private fun blow(target: Int, weapon: String) = Option(Action.Fight(target, weapon), weapon, null, target, weapon)
    private fun charge(target: Int) = Option(Action.Charge(target), "charge", null, target, "Bayonet")

    private val shoots = listOf(shot(7, "Rifle"), shot(7, "Pistol"), shot(8, "Rifle"))
    private val fights = listOf(blow(7, "Bayonet"))
    private val charges = listOf(charge(8), charge(9))

    @Test fun theZoomLabelShowsOneDecimal() {
        assertEquals("×2.3", eyeZoomLabel(1.5 * 1.5))
        assertEquals("×5", eyeZoomLabel(5.0))
        assertEquals("×1.5", eyeZoomLabel(1.5))
    }

    // APP-182: a chip per way to take the target
    @Test fun aChipNamesItsKindAndWeapon() {
        val ways = (shoots.take(2) + fights + charges.take(1)).map { TargetWay(option = it) }
        assertEquals(listOf("${ActCat.Shoot.icon} Rifle", "${ActCat.Shoot.icon} Pistol", "${ActCat.Fight.icon} Bayonet", "${ActCat.Charge.icon} Bayonet"), wayLabels(ways))
        // MOVE-28: a Charge over obstacles beside the clear one
        val both = listOf(charge(2), charge(2).copy(action = Action.Charge(2, rough = true)))
        assertEquals(listOf("${ActCat.Charge.icon} Bayonet", "${ActCat.Charge.icon} Bayonet · ${Tr.t("ui.game.overObstacles")}"), wayLabels(both.map { TargetWay(option = it) }))
        assertEquals(listOf(ActCat.Shoot.verb, ActCat.Shoot.verb, ActCat.Fight.verb, ActCat.Charge.verb), ways.map { wayVerb(it) })
        // two that would read the same (two places for one spell) tell their whole labels
        val places = listOf("4,5", "9,9").map { TargetWay(cast = tc.engine.play.CastView(Action.Cast("undo-creation", -1, 3, it), "Undo Creation: at $it", 3)) }
        assertTrue(wayLabels(places).let { l -> "at 4,5" in l[0] && "at 9,9" in l[1] })
    }
}
