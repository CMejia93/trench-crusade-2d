package tc.engine.sim

import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals

/** APP-118 part 3: Warband vs warband played by several Web Workers, each its share of the games, reports what one batch does. */
class BatchJobTest {
    @Test fun `the parts of a batch, sent as text, make the report of the whole`() {
        val data = TestShared.data
        val (a, b) = Templates.rosters(data).filter { it.budget == 700 }.let { it.first() to it.last() }
        val wa = Rosters.warband(data, a, "A"); val wb = Rosters.warband(data, b, "B")
        val job = BatchJob(wa, wb, 4, 77L, Personality.AGGRESSIVE, Personality.BALANCED, Scenario.I)
        val games = (0 until 3).reversed().flatMap { w ->
            val out = ArrayList<BatchGame>()
            BatchJob.decode(job.copy(worker = w, workers = 3).encode()).play(data) { out += BatchGame.decode(it.encode()) }
            out
        }
        assertEquals(listOf(0, 1, 2, 3), games.map { it.index }.sorted())
        val whole = Simulator.runBatch(data, wa, wb, 4, 77L, Personality.AGGRESSIVE, Personality.BALANCED, scenario = Scenario.I)
        assertEquals(whole.format(), job.result(data, games).format())
    }
}
