package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.Option
import tc.engine.play.TargetWay
import tc.engine.sim.Action

/**
 * The target choices the Classic layout keeps: the Eye view offered for an armed shot or a spell that attacks (APP-102, APP-165) and an enemy tapped while
 * aiming at a point (APP-166); and the names on the target row's chips (APP-182). The row's own steps are in [TargetRowTest] and the engine's `TargetingTest`.
 */
class TargetPickTest {
    private fun shot(target: Int, weapon: String) = Option(Action.Shoot(target, weapon), weapon, null, target, weapon)
    private fun blow(target: Int, weapon: String) = Option(Action.Fight(target, weapon), weapon, null, target, weapon)
    private fun charge(target: Int) = Option(Action.Charge(target), "charge", null, target, "Bayonet")

    private val shoots = listOf(shot(7, "Rifle"), shot(7, "Pistol"), shot(8, "Rifle"))
    private val fights = listOf(blow(7, "Bayonet"))
    private val charges = listOf(charge(8), charge(9))

    // APP-102: the Eye view for every Shoot ACTION
    @Test fun theEyeViewIsOfferedWhileAShotIsAimed() {
        assertTrue(aimsShot(shoots[1].action, shoots))
        assertFalse("no target being chosen", aimsShot(null, shoots))
        assertFalse("a blow is armed", aimsShot(fights[0].action, shoots))
        assertFalse("a charge is armed", aimsShot(charges[0].action, shoots))
        assertFalse("nothing to shoot at", aimsShot(shoots[1].action, emptyList()))
    }

    @Test fun aTargetTappedInTheEyeViewKeepsTheArmedWeaponWhenItCan() {
        assertEquals(shoots[1], eyeOption(7, shoots[1].action, shoots))
        assertEquals(shoots[2], eyeOption(8, shoots[1].action, shoots))   // the pistol does not reach model 8
        assertEquals(shoots[0], eyeOption(7, null, shoots))
        assertNull(eyeOption(9, shoots[0].action, shoots))                // only a charge reaches it
    }

    private fun cast(spell: String, target: Int, cost: Int, odds: Boolean) =
        tc.engine.play.CastView(Action.Cast(spell, target, cost), spell, cost, stats = if (odds) tc.engine.play.OddsView(0.5, 0.4, 0.3, 0.1) else null)
    private val casts = listOf(cast("burning-inferno", 7, 1, true), cast("burning-inferno", 7, 2, true), cast("burning-inferno", 8, 1, true),
        cast("burning-inferno", -1, 1, false), cast("blessing", 3, 0, false), cast("light-of-samael", 8, 0, true))

    @Test fun theEyeViewIsOfferedWhileASpellThatAttacksAModelIsAimed() {
        // chosen in the spell sheet, no target yet: its casts at models
        assertEquals(listOf(casts[0], casts[1], casts[2]), rangedCasts("burning-inferno", null, casts))
        // armed at a target from the map or the sheet
        assertEquals(setOf(7, 8), rangedCasts(null, casts[1].action, casts).map { it.action.targetId }.toSet())
        assertEquals(listOf(casts[5]), rangedCasts("light-of-samael", null, casts))
        assertTrue("a spell with no attack", rangedCasts("blessing", null, casts).isEmpty())
        assertTrue("no spell being cast", rangedCasts(null, shoots[0].action, casts).isEmpty())
    }

    @Test fun aTargetTappedInTheEyeViewArmsTheSpellAtIt() {
        val inferno = rangedCasts("burning-inferno", null, casts)
        assertEquals("the cheapest cast at it", casts[0], eyeCast(7, null, inferno))
        assertEquals("the markers already chosen are kept", casts[1], eyeCast(7, casts[1].action, inferno))
        assertEquals(casts[2], eyeCast(8, casts[1].action, inferno))
        assertNull(eyeCast(9, null, inferno))
    }

    @Test fun theZoomLabelShowsOneDecimal() {
        assertEquals("×2.3", eyeZoomLabel(1.5 * 1.5))
        assertEquals("×5", eyeZoomLabel(5.0))
        assertEquals("×1.5", eyeZoomLabel(1.5))
    }

    // APP-182: a chip per way to take the target
    @Test fun aChipNamesItsKindAndWeapon() {
        val ways = (shoots.take(2) + fights + charges.take(1)).map { TargetWay(option = it) }
        assertEquals(listOf("${ActCat.Shoot.icon} Rifle", "${ActCat.Shoot.icon} Pistol", "${ActCat.Fight.icon} Bayonet", "${ActCat.Charge.icon} Bayonet"), wayLabels(ways))
        assertEquals(listOf(ActCat.Shoot.verb, ActCat.Shoot.verb, ActCat.Fight.verb, ActCat.Charge.verb), ways.map { wayVerb(it) })
        // two that would read the same (two places for one spell) tell their whole labels
        val places = listOf("4,5", "9,9").map { TargetWay(cast = tc.engine.play.CastView(Action.Cast("undo-creation", -1, 3, it), "Undo Creation: at $it", 3)) }
        assertTrue(wayLabels(places).let { l -> "at 4,5" in l[0] && "at 9,9" in l[1] })
    }

    // APP-166 (Rulebook p.24, a BLAST is aimed at a model or at a point): while aiming at a point, a tap on an enemy takes it as the target
    @Test fun aTapOnAnEnemyWhileAimingAtAPointTargetsItWithTheSameWeapon() {
        val rifle = tc.engine.play.PointAction("Rifle", "Rifle", false, 24)
        val enemies = setOf(7, 8, 9)
        assertEquals(shoots[0].action, pointToTarget(7, rifle, 1, enemies, shoots, casts))
        assertEquals(shoots[2].action, pointToTarget(8, rifle, 1, enemies, shoots, casts))
        assertNull("out of range or sight: no Shoot at it", pointToTarget(9, rifle, 1, enemies, shoots, casts))
        assertNull("a friend is never taken", pointToTarget(7, rifle, 1, setOf(8), shoots, casts))
        val pistol = tc.engine.play.PointAction("Pistol", "Pistol", false, 12)
        assertNull("another weapon's shot is not taken instead", pointToTarget(8, pistol, 1, enemies, shoots, casts))
    }

    // Court p.11: Burning Inferno pays 1 to 3 Sin Markers, the blast's inches
    @Test fun burningInfernoAtAnEnemyKeepsTheSinMarkersChosen() {
        val inferno = tc.engine.play.PointAction("burning-inferno", "Burning Inferno", false, 12, 3)
        val enemies = setOf(7, 8, 9)
        assertEquals(casts[1].action, pointToTarget(7, inferno, 2, enemies, shoots, casts))
        assertEquals("the nearest cost offered", casts[2].action, pointToTarget(8, inferno, 3, enemies, shoots, casts))
        assertNull(pointToTarget(9, inferno, 1, enemies, shoots, casts))
    }

    @Test fun rendTheWorldStillAimsAtAPoint() {
        val rend = tc.engine.play.PointAction("rend-the-world", "Rend the World", true, 12, 3)
        assertNull(pointToTarget(7, rend, 1, setOf(7), shoots, casts))
    }
}
