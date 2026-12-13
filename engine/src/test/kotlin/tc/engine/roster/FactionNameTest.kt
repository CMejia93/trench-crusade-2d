package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-12: every faction shows under its full name (the book covers); the short key stays the id. */
class FactionNameTest {
    @Test fun everyFactionOfTheDataHasAFullName() {
        val factions = TestShared.data.models.values.map { it.faction }.toSet()
        for (f in factions) assertTrue(WarbandRules.faction(f)?.name?.isNotBlank() == true, "$f has no full name in faction-rules.json")
        assertEquals(factions, WarbandRules.factionKeys.filter { it in factions }.toSet())
    }

    @Test fun theNamesAreTheBookTitles() {
        val expected = mapOf(
            "New Antioch" to "The Principality of New Antioch", "Sultanate" to "The Sultanate of the Iron Wall",
            "Court" to "The Court of the Seven-Headed Serpent", "Trench Pilgrims" to "Trench Pilgrims",
            "Procession" to "Procession of the Sacred Affliction", "Heretic Legions" to "Heretic Legions",
            "Heretic Naval Raiders" to "Heretic Naval Raiders", "Black Grail" to "The Cult of the Black Grail",
        )
        for ((k, v) in expected) assertEquals(v, WarbandRules.displayName(k))
    }

    @Test fun anUnknownKeyShowsAsItself() = assertEquals("Somewhere", WarbandRules.displayName("Somewhere"))
}
