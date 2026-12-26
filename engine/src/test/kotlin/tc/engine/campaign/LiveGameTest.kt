package tc.engine.campaign

import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.net.LoopbackTransport
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.SoloHost
import tc.engine.play.net.SoloSetup
import tc.engine.roster.Templates
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.*

/** BUILD-1 C7: a person's game of a campaign, from the camp to the table and back, played here or by a Web Worker's host. */
class LiveGameTest {
    private val data = TestShared.data
    private fun ready(seed: Long): Campaign {
        var c = Rounds.create(data, "c1", seed, Templates.all(data).first { it.category == 700 && it.faction == "New Antioch" }.roster(), "warrior-saint")
        if (Rounds.stage(c).first == Stage.CHOOSE_SCENARIO) c = Rounds.choose(c, Rounds.stage(c).second, "I")
        val game = Rounds.stage(c).second
        return LiveGames.start(data, c, game, 0, Rounds.force(data, c, game, 0).auto())
    }

    @Test fun `the match of a campaign reports back wherever it is played`() {
        for (seed in 1L..2L) {
            val c = ready(seed); val l = c.live!!; val side = LiveGames.side(c, 0); val bands = LiveGames.bands(data, c); val pair = c.fixtures[l.game].pair
            assertEquals(l.forces[pair.indexOf(0)].size, bands[side].modelIds.size)
            val s = InteractiveSession(data, bands[side], bands[1 - side], Scenario.byId(c.fixtures[l.game].scenario!!), l.seed, side, manualDeploy = false)
            val fresh = MatchRecord.Fresh(s)
            val (h, line) = LoopbackTransport.pair(local = true)
            val host = SoloHost(data, h, SoloSetup.decode(SoloSetup.of(fresh.record).encode()), {}) { it.pace = 0.0; it.endPauseMs = 0; it.start() }
            val asked = LinkedBlockingQueue<Prompt>(); lateinit var d: RemoteSession
            RemoteSession.rejoin(data, line, fresh.ticket, onError = { throw AssertionError(it) }) { d = it; it.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) asked.put(p) } }
            assertNotNull(asked.poll(60, TimeUnit.SECONDS)); assertEquals(l.seed, host.session!!.seed); assertEquals(side, d.humanSide)
            d.concede()
            var p: Prompt; do p = assertNotNull(asked.poll(60, TimeUnit.SECONDS)) while (p !is Prompt.GameOver)
            val got = LinkedBlockingQueue<List<MatchReport>>()
            d.query(LiveGames.question(c)) { got.put(it) }
            val remote = assertNotNull(got.poll(30, TimeUnit.SECONDS), "the host answers after the end")
            host.session!!.query(LiveGames.question(c)) { assertEquals(it, remote) }
            val over = LiveGames.ended(c, remote); assertEquals(over, Campaigns.fromJson(Campaigns.toJson(over)))
            assertNull(LiveGames.ended(over, null).live!!.reports)
            val after = LiveGames.finish(over); val mine = after.phase!!.reports[pair.indexOf(0)]
            assertEquals(Outcome.LOSS, mine.outcome); assertEquals(l.forces[pair.indexOf(0)], mine.force); assertEquals(c.players[pair.first { it != 0 }].warband.name, mine.opponent)
            assertNull(after.live); assertEquals(Stage.AFTER_BATTLE, Rounds.stage(after).first)
            host.session!!.stopAndWait(); d.stop()
        }
    }

    @Test fun `another try at the same game is another match`() {
        val a = ready(3); val b = LiveGames.start(data, a, a.live!!.game, 0, a.live!!.forces[a.fixtures[a.live!!.game].pair.indexOf(0)])
        assertEquals("c1", LiveGames.campaignOf(LiveGames.tag(a))); assertTrue(LiveGames.isLive(a, LiveGames.tag(a))); assertFalse(LiveGames.isLive(b, LiveGames.tag(a)))
    }

    @Test fun `a missed game is a loss with nobody hurt - Rulebook p50`() {
        val c = ready(4); val game = c.live!!.game; val pair = c.fixtures[game].pair
        val m = LiveGames.miss(data, c, game, 0).phase!!.reports
        assertEquals(Outcome.LOSS, m[pair.indexOf(0)].outcome); assertEquals(Outcome.WIN, m[1 - pair.indexOf(0)].outcome); assertTrue(m.all { it.out.isEmpty() && it.deeds.isEmpty() })
    }

    @Test fun `a game of rivals is the same as text`() {
        val c = ready(5); val (_, g) = RivalGame.of(data, c, c.fixtures.indices.first { it != c.live!!.game && c.fixtures[it].scenario != null })
        assertEquals(g, RivalGame.decode(g!!.encode()))
        val r = listOf(MatchReport(Outcome.DRAW, "x", listOf(1), used = mapOf(1 to listOf("a")))); assertEquals(r, RivalGame.reports(RivalGame.encode(r)))
    }
}
