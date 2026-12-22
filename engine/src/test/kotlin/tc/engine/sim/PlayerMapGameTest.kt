package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** SCENARIOS-16 part 6: whole games between AIs on tables like those a player builds: every state legal, and each game ends. */
@Tag("slow")
class PlayerMapGameTest {
    private val data = TestShared.data
    private val a = Warband("a", listOf("yuzbasi", "janissary", "azeb-skirmisher", "brazen-bull")); private val b = Warband("b", listOf("yeoman", "yeoman", "lieutenant", "sniper-priest").filter { it in data.models })

    private fun games(l: MapLayout) {
        assertTrue(MapValidator.playable(l).playable, l.id)
        // the table as it is after a trip through its file; odd seeds with the book's objectives (Rulebook p.79), even ones without
        val table = MapIo.fromJson(MapIo.toJson(l)); val bad = LinkedHashSet<String>()
        for (seed in 1L..24L) {
            val sc = (if (seed % 2 == 1L) Scenario.I else Scenario.SKIRMISH).withMap(table)
            val r = Simulator.playOne(data, TestShared.cache, a, b, seed, scenario = sc, afterAction = { g -> bad += g.invariantViolations().map { "${l.id} seed $seed: $it" } })
            assertTrue(r.turns in 1..sc.turns, "${l.id} seed $seed: ${r.turns} turns")
        }
        assertEquals(emptyList(), bad.take(5).toList())
    }

    @Test fun gamesOnAnEmptyTable() = games(PlayerMaps.empty)
    @Test fun gamesOnACrowdedUnevenTable() = games(PlayerMaps.crowded)
    @Test fun gamesOnATableOfFiveObjectives() = games(PlayerMaps.fiveObjectives)
}
