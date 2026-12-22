package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.play.Option
import tc.engine.sim.Action

/**
 * APP-137 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): Attacks and Charge in the action bar mark their targets on the board
 * instead of opening the game panel's list, and the target card offers the other ways to take the same target as chips.
 */
class TargetPickTest {
    private fun shot(target: Int, weapon: String) = Option(Action.Shoot(target, weapon), weapon, null, target, weapon)
    private fun blow(target: Int, weapon: String) = Option(Action.Fight(target, weapon), weapon, null, target, weapon)
    private fun charge(target: Int) = Option(Action.Charge(target), "charge", null, target, "Bayonet")

    private val shoots = listOf(shot(7, "Rifle"), shot(7, "Pistol"), shot(8, "Rifle"))
    private val fights = listOf(blow(7, "Bayonet"))
    private val charges = listOf(charge(8), charge(9))

    @Test fun attacksMarkTheShotsAndBlowsAndChargeTheCharges() {
        assertEquals(setOf(7, 8), targetsFor(TargetMode.Attacks, shoots, fights, charges).mapNotNull { it.targetId }.toSet())
        assertEquals(setOf(8, 9), targetsFor(TargetMode.Charge, shoots, fights, charges).mapNotNull { it.targetId }.toSet())
        // a model that can only shoot: Attacks is its shots alone
        assertEquals(shoots, targetsFor(TargetMode.Attacks, shoots, emptyList(), charges))
        assertTrue(targetsFor(TargetMode.Charge, shoots, fights, emptyList()).isEmpty())
    }

    @Test fun theCardOffersEveryWayToTakeTheSameTarget() {
        // Attacks at model 7: two guns and the bayonet, the armed one among them, nothing aimed at model 8
        val at7 = cardChoices(shoots[0], TargetMode.Attacks, shoots, fights, charges)
        assertEquals(listOf(shoots[0], shoots[1], fights[0]), at7)
        // Charge at model 8: the charge alone (the shot at 8 belongs to Attacks), so no chips
        assertEquals(listOf(charges[0]), cardChoices(charges[0], TargetMode.Charge, shoots, fights, charges))
        // an enemy tapped with no button first: the armed option's own kind
        assertEquals(listOf(shoots[2]), cardChoices(shoots[2], null, shoots, fights, charges))
        assertEquals(listOf(charges[0]), cardChoices(charges[0], null, shoots, fights, charges))
        // an option outside the mode's list (armed before the mode changed) still shows on its own
        assertEquals(listOf(charges[1]), cardChoices(charges[1], TargetMode.Attacks, shoots, fights, charges))
    }

    // APP-102: the Eye view for every Shoot ACTION
    @Test fun theEyeViewIsOfferedWhileAShotIsAimed() {
        assertTrue(aimsShot(null, TargetMode.Attacks, shoots))
        assertTrue(aimsShot(shoots[1].action, null, shoots))
        assertTrue("a shot armed from the list keeps it", aimsShot(shoots[0].action, TargetMode.Attacks, shoots))
        assertFalse("no target being chosen", aimsShot(null, null, shoots))
        assertFalse("Charge is not a ranged attack", aimsShot(null, TargetMode.Charge, shoots))
        assertFalse("a blow is armed", aimsShot(fights[0].action, TargetMode.Attacks, shoots))
        assertFalse("nothing to shoot at", aimsShot(null, TargetMode.Attacks, emptyList()))
    }

    @Test fun aTargetTappedInTheEyeViewKeepsTheArmedWeaponWhenItCan() {
        assertEquals(shoots[1], eyeOption(7, shoots[1].action, shoots))
        assertEquals(shoots[2], eyeOption(8, shoots[1].action, shoots))   // the pistol does not reach model 8
        assertEquals(shoots[0], eyeOption(7, null, shoots))
        assertNull(eyeOption(9, shoots[0].action, shoots))                // only a charge reaches it
    }

    // APP-165: the four ways a shot is armed all leave it armed or Attacks tapped, which offer the Eye view
    @Test fun everyWayOfArmingAShotOffersTheEyeView() {
        assertTrue("an enemy tapped on the map arms its shot", aimsShot(shoots[2].action, null, shoots))
        assertTrue("a chip on the target card arms another gun at it", aimsShot(shoots[1].action, TargetMode.Attacks, shoots))
        assertTrue("the action bar's Attacks, no target yet", aimsShot(null, TargetMode.Attacks, shoots))
        assertTrue("a shot picked in the Classic panel's list", aimsShot(shoots[0].action, null, shoots))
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

    @Test fun aChipNamesItsKindAndWeapon() {
        assertEquals("${ActCat.Shoot.icon} Pistol", choiceLabel(shoots[1], shoots, fights))
        assertEquals("${ActCat.Fight.icon} Bayonet", choiceLabel(fights[0], shoots, fights))
        assertEquals("${ActCat.Charge.icon} Bayonet", choiceLabel(charges[0], shoots, fights))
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
