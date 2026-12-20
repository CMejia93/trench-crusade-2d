package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.data.Stat
import tc.engine.play.QuickMatch
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity

/** SIM-25: the Grand Cannon gun battery of the Defenders of the Iron Wall (Sultanate p.21; bought p.19). */
class GunBatteryTest {
    private val data = TestShared.data
    private fun wall(batteries: Int, vararg models: Pair<String, Int>, variant: String? = "ironwall") =
        Roster("wall", linkedMapOf("silahdar" to 1) + models, 1000, variant, 0, if (batteries == 0) emptyMap() else mapOf("grand-cannon" to batteries))
    private fun errs(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }

    // ---------- the roster (Sultanate p.19, p.21) ----------
    @Test fun theProfileAddsToTheInjuryRollInsteadOfDice() {
        // p.21: 48", +2 INJURY MODIFIER, HEAVY, IGNORE ARMOUR; the Glory item (Rulebook p.73) has +2 INJURY DICE instead
        val w = data.weapon("grand-cannon")
        assertEquals(48, w.range); assertTrue("HEAVY" in w.tags)
        assertEquals(listOf(Stat.INJ_MOD to 2), w.effects.filter { it.stat == Stat.INJ_MOD || it.stat == Stat.INJ_DICE }.map { it.stat to it.amount })
        assertTrue(w.effects.any { it.stat == Stat.IGNORE_ARMOUR })
        assertEquals(listOf(Stat.INJ_DICE to 2), data.weapon("mobile-grand-cannon").effects.filter { it.stat == Stat.INJ_MOD || it.stat == Stat.INJ_DICE }.map { it.stat to it.amount })
    }

    @Test fun onlyTheIronWallKeepsGunBatteriesUpToTwoWithTheCarriedOne() {
        assertEquals(emptyList(), errs(wall(2)))
        assertEquals(emptyList(), errs(wall(1, "brazen-bull+grand-cannon" to 1)))
        assertTrue(errs(wall(3)).any { "limit 2" in it }, "Limit 2 (p.21)")
        assertTrue(errs(wall(2, "brazen-bull+grand-cannon" to 1)).any { "limit 2" in it }, "\"cannot have more than 2 Grand Cannons in total\" (p.19)")
        assertTrue(errs(wall(0, "brazen-bull+grand-cannon+dup:grand-cannon" to 1)).isNotEmpty(), "\"No more than 1 Grand Cannon can be given to a Brazen Bull\" (p.19)")
        assertTrue(errs(Roster("std", mapOf("yuzbasi" to 1), 1000, null, 0, mapOf("grand-cannon" to 1))).any { "Armoury" in it })
        assertTrue(errs(Roster("odd", mapOf("silahdar" to 1), 1000, "ironwall", 0, mapOf("jezzail" to 1))).any { "Armoury" in it }, "only Grand Cannons")
    }

    @Test fun aBatteryCostsSixtyDucats() {
        assertEquals(Rosters.cost(data, wall(0)) + 120, Rosters.cost(data, wall(2)))
        assertEquals(Rosters.modelCosts(data, wall(0)), Rosters.modelCosts(data, wall(2)), "the models' own costs do not change")
        assertTrue("120" in Rosters.describe(data, wall(2)).lines().single { "gun battery" in it })
        val tight = wall(2).let { it.copy(budget = Rosters.cost(data, it) - 1) }
        assertTrue(Rosters.validate(data, tight).any { it.budget && it.severity == Severity.ERROR })
    }

    @Test fun theBuilderIsOfferedWhatValidateAccepts() {
        assertTrue(Rosters.armouryOptions(data, wall(0)).single().let { it.id == "grand-cannon" && it.allowed && !it.has })
        assertTrue(Rosters.armouryOptions(data, wall(1)).single().let { it.allowed && it.has })
        assertFalse(Rosters.armouryOptions(data, wall(2)).single().allowed)
        assertFalse(Rosters.armouryOptions(data, wall(1, "brazen-bull+grand-cannon" to 1)).single().allowed)
        assertTrue(Rosters.armouryOptions(data, Roster("std", mapOf("yuzbasi" to 1))).isEmpty())
        assertTrue(Rosters.armouryOptions(data, Roster("w", mapOf("jabirean-alchemist" to 1), variant = "wisdom")).isEmpty())
    }

    @Test fun savedWarbandsKeepTheirBatteriesAndOldFilesStillLoad() {
        val r = wall(2)
        assertEquals(listOf(r), Rosters.fromJson(Rosters.toJson(r)))
        val old = """[{"name":"Old","models":{"silahdar":1},"budget":700,"variant":"ironwall"}]"""
        assertEquals(listOf(Roster("Old", mapOf("silahdar" to 1), 700, "ironwall")), Rosters.fromJson(old))
        assertFalse("armoury" in Rosters.toJson(wall(0)), "a warband without batteries is written as before")
        assertEquals(2, Rosters.warband(data, r, "A").batteries)
        assertTrue(QuickMatch.drawOpponent(data, listOf(r, wall(0)), tc.engine.roster.Format.entries.first(), "Nobody", r, kotlin.random.Random(1)) == null)
    }

    @Test fun leavingTheVariantDropsTheBatteries() {
        val rep = Rosters.repairForVariant(data, wall(2), null)
        assertEquals(mapOf("grand-cannon" to 2), rep.armouryDropped); assertTrue(rep.roster.armoury.isEmpty())
        assertNull(Rosters.repairForVariant(data, wall(2), "ironwall").armouryDropped["grand-cannon"])
        assertEquals(2, Rosters.repairForVariant(data, wall(2), "ironwall").roster.armoury["grand-cannon"])
    }
}
