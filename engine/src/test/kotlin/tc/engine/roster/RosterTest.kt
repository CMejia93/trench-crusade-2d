package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RosterTest {
    private val data = GameData.loadBundled()
    private fun errors(m: Map<String, Int>, budget: Int = 700, variant: String? = null) =
        Rosters.validate(data, Roster("t", m, budget, variant)).filter { it.severity == Severity.ERROR }.map { it.text }

    @Test
    fun `rosters survive a json round trip and list input`() {
        val r = Roster("Serpent", mapOf("praetor+blind-rage" to 1, "wretched" to 2), 750)
        assertEquals(listOf(r), Rosters.fromJson(Rosters.toJson(r)))
        assertEquals(listOf(r, r), Rosters.fromJson(Rosters.toJson(listOf(r, r))))
        assertTrue(Rosters.fromJson("not json").isEmpty())
        assertEquals(700, Rosters.fromJson("""{"name":"x","models":{"wretched":1}}""").single().budget)
    }

    @Test
    fun `a legal court warband has no errors`() {
        val m = mapOf("sorcerer+black-heart" to 1, "hell-knight" to 1, "yoke-fiend" to 2, "wretched" to 3)
        assertEquals(emptyList(), errors(m))
    }

    @Test
    fun `court rules are checked`() {
        assertTrue(errors(mapOf("hell-knight" to 1)).any { it.contains("Praetor or a Sorcerer") })
        assertTrue(errors(mapOf("praetor" to 2)).any { it.contains("at most 1") })
        assertTrue(errors(mapOf("praetor" to 1, "wretched" to 2)).any { it.contains("outnumbered") })
        // a Sin's powers belong to that Sin's warband only
        assertTrue(errors(mapOf("praetor+blind-rage" to 1)).any { it.contains("belongs to the") && it.contains("Wrath") })
        assertTrue(errors(mapOf("praetor+blind-rage" to 1), variant = "pride").any { it.contains("another variant") })
        assertEquals(emptyList(), errors(mapOf("praetor+light-of-samael+troop-flag-pride+~pistol" to 1), variant = "pride"))
    }

    @Test
    fun `slots limits and budget are enforced`() {
        assertTrue(errors(mapOf("praetor+black-heart+raining-blood+blessing-serpent-moon" to 1)).any { it.contains("allowed") })
        assertTrue(errors(mapOf("sorcerer+body-of-gold" to 1, "praetor+body-of-gold" to 1)).any { it.contains("limit 1") })
        assertTrue(errors(mapOf("sorcerer" to 1, "praetor+musical-instrument" to 1, "hell-knight+musical-instrument" to 1)).any { it.contains("Musical Instrument") })
        assertTrue(errors(mapOf("sorcerer" to 1, "hell-knight" to 3, "desecrated-saint" to 1), 700).any { it.contains("Hellblade") })
        assertTrue(errors(mapOf("praetor" to 1), 100).any { it.contains("Over budget") })
        assertEquals(emptyList(), errors(mapOf("yuzbasi" to 1, "janissary" to 2, "azeb-flamer" to 3)))
        // Sultanate Armoury: Flamethrower is Limit 3.
        assertTrue(errors(mapOf("yuzbasi" to 1, "janissary" to 2, "azeb-flamer" to 4)).any { it.contains("Flamethrower") })
    }

    @Test
    fun `describe lists models with their extras and ids come out in entry order`() {
        val r = Roster("x", mapOf("wretched" to 2, "praetor+blind-rage" to 1))
        assertEquals(listOf("praetor+blind-rage", "wretched", "wretched"), r.modelIds(data))
        assertTrue(Rosters.describe(data, r).contains("1 x Praetor (Blind Rage)"))
    }
}

class RosterWarningsTest {
    private val data = GameData.loadBundled()
    private fun warnings(m: Map<String, Int>) = Rosters.validate(data, Roster("t", m)).filter { it.severity == Severity.WARNING }.map { it.text }

    @Test
    fun `warnings cover leaders, unmodelled model rules and unmodelled weapon rules`() {
        val w = warnings(mapOf("hell-knight" to 1, "wretched-arquebus" to 1, "pit-locust" to 1))
        assertTrue(w.any { it.startsWith("No LEADER") })
        assertTrue(w.none { it.contains("Batter") }, "the Arquebus melee profile is simulated now")
        assertTrue(w.any { it.contains("Arquebus") && it.contains("CUMBERSOME") }, "CUMBERSOME is still a general gap")
        assertTrue(warnings(mapOf("combat-biologist-sultanate" to 1)).none { it.contains("Vivisection") && it.contains("not simulated") }, "Battlefield Vivisection is simulated since RULES-34")
        assertTrue(warnings(mapOf("observer" to 1)).none { it.contains("Voice of God") && it.contains("not simulated") }, "the Observer is simulated since SIM-12")
        assertTrue(w.none { it.contains("Flying movement") })   // flying is simulated now
    }

    @Test
    fun `a leader removes the leader warning and plain kits stay quiet`() {
        val w = warnings(mapOf("yuzbasi" to 1))
        assertTrue(w.none { it.startsWith("No LEADER") })
        assertTrue(warnings(mapOf("janissary" to 1)).any { it.startsWith("No LEADER") })
    }
}
