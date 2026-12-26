package tc.engine.campaign

import org.junit.jupiter.api.Tag
import tc.engine.roster.Templates
import tc.engine.sim.TestShared
import java.util.stream.IntStream
import kotlin.test.*

/** BUILD-1 C6: whole campaigns of four AI warbands, to see that they stay legal and that nobody snowballs or dies out. Prints the averages by round. */
@Tag("slow")
class CampaignRunTest {
    private val data = TestShared.data
    private val report = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val playing = java.util.concurrent.atomic.AtomicLong(); private val trading = java.util.concurrent.atomic.AtomicLong()
    private fun <T> timed(into: java.util.concurrent.atomic.AtomicLong, f: () -> T): T { val s = System.nanoTime(); return f().also { into.addAndGet(System.nanoTime() - s) } }
    private class Row(val round: Int, val value: Int, val ducats: Int, val glory: Int, val scars: Int, val models: Int, val elites: Int, val skills: Int)

    @Test fun `campaigns of four AI warbands run to the end`() {
        val starts = Templates.all(data).filter { it.category == 700 }
        val n = (System.getProperty("tc.campaigns") ?: "2").toInt()
        val rows = IntStream.range(0, n).parallel().mapToObj { k -> run(k, starts[(k * 7) % starts.size].roster()) }.toList().flatten()
        report += ("round  value  ducats  glory  scars  models  elites  skills  (smallest warband)")
        for ((r, l) in rows.groupBy { it.round }.toSortedMap()) {
            fun avg(f: (Row) -> Int) = "%.1f".format(l.map(f).average()).padStart(6)
            report += ("${"$r".padStart(5)} ${avg { it.value }} ${avg { it.ducats }} ${avg { it.glory }} ${avg { it.scars }} ${avg { it.models }} ${avg { it.elites }} ${avg { it.skills }}  ${l.minOf { it.models }}")
        }
        report += "games ${playing.get() / 1_000_000_000} s, between games ${trading.get() / 1_000_000_000} s, summed over the threads"
        java.io.File("build/campaigns.txt").writeText(report.joinToString("\n"))   // what the averages are for: read by hand
        val last = rows.maxOf { it.round }; val end = rows.filter { it.round == last }
        assertTrue(end.minOf { it.models } >= 3, "a warband died out"); assertTrue(end.map { it.value }.average() > 700 + 20 * last, "the warbands do not grow")
    }

    private fun run(k: Int, r: tc.engine.roster.Roster): List<Row> {
        var c = Rounds.create(data, "run$k", 1000L + k, r, null, length = (System.getProperty("tc.campaignGames") ?: "6").toInt(), human = false)
        val out = ArrayList<Row>()
        var round = 0
        while (true) {
            if (c.round != round && c.phase == null) { round = c.round
                for (p in c.players) p.warband.let { w -> out += Row(round, w.models.sumOf { it.value }, w.strongbox, w.glory, w.models.sumOf { it.scars }, w.models.size, w.models.count { it.isElite(data, w.variant) }, w.models.sumOf { it.skills.size }) } }
            when (Rounds.stage(c).first) {
                Stage.RIVALS -> c = timed(playing) { Rounds.playRivals(data, TestShared.cache, c, 0) }
                Stage.AFTER_BATTLE -> {
                    val before = c.players.map { p -> p.warband.problems(data, Threshold.value(c.round + 1)).map { it.text } }
                    val v = timed(trading) { CampaignAi.play(data, c) }; assertNull(v.prompt)
                    val fresh = v.campaign
                    for ((i, p) in fresh.players.withIndex()) {
                        assertTrue(p.warband.strongbox >= 0 && p.warband.glory >= 0, "${p.name} owes")
                        // losses and a survivor may leave a warband short of something, a trade may not break a rule: one of a warband with no such gap is legal
                        val bad = p.warband.problems(data, Threshold.value(fresh.round + 1)).map { it.text } - before[i].toSet()
                        if (bad.isNotEmpty()) report += ("campaign $k round ${c.round} ${p.warband.faction} ${p.warband.variant}: $bad")
                    }
                    assertEquals(fresh, Campaigns.fromJson(Campaigns.toJson(fresh)))
                    c = Rounds.afterPhase(fresh)
                }
                Stage.OVER -> break
                else -> fail("nobody is there to answer")
            }
        }
        assertEquals(c.length, c.round); assertEquals(2 * c.length, c.results.size); assertTrue(c.players.all { it.played == c.length })
        assertEquals(4, Rounds.standings(c).size)
        return out
    }
}
