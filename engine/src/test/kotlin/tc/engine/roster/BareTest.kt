package tc.engine.roster

import org.junit.jupiter.api.Tag
import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.sim.*
import kotlin.test.*

class BareTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    @Test fun bareUnitsKeepOnlyInnateKit() {
        val hunter = data.model(Rosters.bareKey(data, "hunter-left-hand-path"))
        assertTrue("bow-of-lethe-bolt" in hunter.weapons)
        val guardian = data.model(Rosters.bareKey(data, "scripture-guardian"))
        assertEquals(data.models.getValue("scripture-guardian").weapons, guardian.weapons)
        assertEquals("scripture-guardian", Rosters.bareKey(data, "scripture-guardian"))
        val jan = data.model(Rosters.bareKey(data, "janissary"))
        assertTrue(jan.weapons.isEmpty() && jan.gear.isEmpty())
        assertTrue(data.totalCost(jan) < data.totalCost(data.models.getValue("janissary")))
        assertTrue(data.model(Rosters.bareKey(data, "jabirean-alchemist")).ammoOn.isEmpty())
    }
    private val factions = listOf("Sultanate", "Court", "New Antioch", "Trench Pilgrims", "Procession", "Heretic Legions", "Heretic Naval Raiders", "Black Grail")

    /** Quick sample (TEST-4): game 0 of every faction. Games 1 and 2 are the slow test below. */
    @Test fun bareGamesRun() = playBare(0..0)

    @Tag("slow")
    @Test fun bareGamesRunMoreSeeds() = playBare(1..2)

    private fun playBare(games: IntRange) {
        for (f in factions) {
            val ids = data.models.values.filter { it.faction == f && "MERCENARY" !in it.keywords }.map { Rosters.bareKey(data, it.id) }
            val w = Warband(f, ids)
            for (i in games) {
                val rng = SeededRng(77L + i)
                val g = Simulator.newGame(data, cache, w, w, i % 2 == 0, rng, scenario = Scenario.IX, log = ArrayList())
                Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
            }
        }
    }
}
