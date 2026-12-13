package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * RULES-4 (decided 2026-12-13: Equipment everywhere). Rulebook p.73: "A Rocket-Propelled Grenade is a piece of Equipment that can be
 * used once during a campaign as a Ranged Weapon"; p.39: a model can have any number of pieces of Equipment. So no "cannot have Ranged
 * Weapons" rule refuses it, and the Takwin carries it with the Seal of Solomon (Equipment), not Human Hands (Weapons).
 */
class RocketPropelledGrenadeTest {
    private val data = TestShared.data
    private fun errs(vararg m: Pair<String, Int>) = errsIn(null, *m)
    private fun errsIn(variant: String?, vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("t", mapOf(*m), 3000, variant, 10)).filter { it.severity == Severity.ERROR }.map { it.text }

    @Test fun `a Court Sorcerer may carry a Rocket-Propelled Grenade`() {
        assertTrue(errs("sorcerer+rocket-propelled-grenade" to 1).none { "Sorcerer cannot have Ranged" in it }, errs("sorcerer+rocket-propelled-grenade" to 1).toString())
        assertTrue(Rosters.kitBan(data, data.model("sorcerer"), "rocket-propelled-grenade") == null)
        // a real Ranged Weapon is still refused (Court p.11)
        assertTrue(errs("sorcerer+pistol" to 1).any { "Sorcerer cannot have Ranged" in it })
        // the Court's Limit 1 still holds
        assertTrue(errs("sorcerer+rocket-propelled-grenade" to 1, "praetor+rocket-propelled-grenade" to 1).any { "limit 1" in it })
    }

    @Test fun `a Takwin carries it with the Seal of Solomon`() {
        val y = "yuzbasi" to 1; val a = "jabirean-alchemist" to 1
        assertTrue(errsIn("wisdom", y, a, "takwin-homunculus+rocket-propelled-grenade" to 1).any { "Seal of Solomon" in it }, errsIn("wisdom", y, a, "takwin-homunculus+rocket-propelled-grenade" to 1).toString())
        assertTrue(errsIn("wisdom", y, a, "takwin-homunculus+formula-seal-of-solomon+rocket-propelled-grenade" to 1).none { "Rocket" in it || "Human Hands" in it },
            errsIn("wisdom", y, a, "takwin-homunculus+formula-seal-of-solomon+rocket-propelled-grenade" to 1).toString())
    }

    @Test fun `the helper treats only the special item as Equipment`() {
        assertTrue(!Rosters.isRangedWeaponForKit(data.weapons.getValue("rocket-propelled-grenade")))
        assertTrue(Rosters.isRangedWeaponForKit(data.weapons.getValue("pistol")))
    }
}
