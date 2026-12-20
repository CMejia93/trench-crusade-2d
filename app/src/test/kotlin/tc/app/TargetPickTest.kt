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

    @Test fun aChipNamesItsKindAndWeapon() {
        assertEquals("${ActCat.Shoot.icon} Pistol", choiceLabel(shoots[1], shoots, fights))
        assertEquals("${ActCat.Fight.icon} Bayonet", choiceLabel(fights[0], shoots, fights))
        assertEquals("${ActCat.Charge.icon} Bayonet", choiceLabel(charges[0], shoots, fights))
    }
}
