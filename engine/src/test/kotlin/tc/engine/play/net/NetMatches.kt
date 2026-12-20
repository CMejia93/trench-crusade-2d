package tc.engine.play.net

import org.junit.jupiter.api.Tag
import tc.engine.dice.SeededRng
import tc.engine.i18n.Lang
import tc.engine.play.Ask
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.play.answerSuggested
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Templates
import tc.engine.sim.Action
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Matches between two players on other devices, each behind a [RemoteSession], over in-memory lines. */
abstract class NetMatches {
    protected val data = TestShared.data
    protected val rosters = Templates.rosters(data).filter { r -> Rosters.validate(data, r).none { it.severity == Severity.ERROR } }

    /** A player that looks only at its prompt, so it plays the same from a local session and over the wire. */
    protected class Bot(private val seed: Long) {
        private var rng = SeededRng(seed)
        private fun <T> pick(l: Collection<T>): T = l.elementAt(rng.nextInt(l.size))
        /** The cell nearest to an enemy, so the two warbands meet and there is something to roll for. */
        private fun toEnemy(d: GameDriver, cells: List<tc.engine.sim.Pos>, seat: Int): tc.engine.sim.Pos {
            val foes = d.state.models.filter { it.side != seat && it.alive && it.onTable }.map { it.pos }
            return cells.minBy { c -> foes.minOfOrNull { (it.x - c.x) * (it.x - c.x) + (it.y - c.y) * (it.y - c.y) } ?: 0 }
        }
        fun play(d: GameDriver, p: Prompt, seat: Int) {
            // the same prompt at the same point of the match gets the same answer, also when it is asked again after a line broke
            rng = SeededRng(seed + 31L * d.view.history.size + 100_003L * (d.view.rolls.lastOrNull()?.id ?: 0) + p::class.simpleName.hashCode() * 7L + (if (p is Prompt.Deploy) 7919L * p.remaining.size else 0L))
            when (p) {
                is Prompt.Deploy -> p.remaining.firstOrNull()?.takeIf { p.zoneOf(it).isNotEmpty() && !p.redeploy }?.let { d.deploy(it, pick(p.zoneOf(it).sortedWith(compareBy({ c -> c.y }, { c -> c.x }))), seat = seat) } ?: d.deployRest(seat)
                is Prompt.PickModel -> d.chooseModel(pick(p.candidates), seat)
                is Prompt.PickAction -> {
                    val hits = (p.charges + p.fights + p.shoots).map { it.action }
                    val moves = p.moveCells.sortedWith(compareBy({ it.y }, { it.x }))
                    d.act(if (d.view.history.size > 600) Action.End else if (hits.isNotEmpty() && rng.nextInt(4) > 0) pick(hits) else if (moves.isNotEmpty() && rng.nextInt(5) > 0) Action.Move(if (rng.nextInt(4) > 0) toEnemy(d, moves, seat) else pick(moves)) else Action.End, seat)
                }
                else -> d.answerSuggested(p, seat)
            }
        }
    }

    protected class Match(val host: InteractiveSession, val seats: List<HostSeat>, val lines: List<LoopbackTransport>, val clients: List<RemoteSession>, val papers: MatchPapers)
    /** The host's papers of the match with this [seed]: the same every time, unlike a real match's. */
    protected fun papers(seed: Long) = MatchPapers("match", "secret $seed", mapOf(0 to "a", 1 to "b"), mapOf(0 to "key 0", 1 to "key 1"), listOf("Player 0", "Player 1"))
    protected var clock: () -> Long = { System.nanoTime() / 1_000_000 }

    /** Both players join; [set] gets each client before the match starts. [real]: the seed comes from what the two clients sent, as in a real match; the host's secret and both halves come from [seed], so it is the same match each time. */
    protected fun match(seed: Long, rosters: List<Roster>, langs: List<Lang> = listOf(Lang.EN, Lang.EN), host: (InteractiveSession) -> Unit = {}, real: Boolean = false, set: (RemoteSession) -> Unit): Match {
        val lines = (0..1).map { LoopbackTransport.pair() }; val secret = if (real) "secret $seed" else FairDice.secret()
        val joins = arrayOfNulls<Pair<ClientFrame.Join, tc.engine.sim.Warband>>(2); val joined = CountDownLatch(2); val started = CountDownLatch(2)
        val clients = arrayOfNulls<RemoteSession>(2)
        lines.forEachIndexed { i, (h, c) ->
            JoinDesk(data, h, FairDice.commitment(secret)) { j, w -> joins[i] = j.copy(lang = langs[i]) to w; joined.countDown() }
            RemoteSession.join(data, c, "Player $i", rosters[i], onError = { throw AssertionError(it) }, clock = { clock() }, half = { if (real) "half $i of $seed" else FairDice.secret() }) { s -> clients[i] = s; set(s); started.countDown() }
        }
        assertTrue(joined.await(20, TimeUnit.SECONDS), "both join")
        val papers = if (real) MatchPapers.of("match", secret, joins.withIndex().associate { it.index to it.value!!.first }) else papers(seed)
        val s = InteractiveSession(data, joins[0]!!.second, joins[1]!!.second, Scenario.I, papers.seed, 0, blessingPrompts = true, seats = setOf(0, 1)).also { it.endPauseMs = 0; it.pace = 0.0; host(it) }
        val seats = lines.mapIndexed { i, (h, _) -> HostSeat(s, i, h, papers, joins[i]!!.first) { clock() } }
        assertTrue(started.await(20, TimeUnit.SECONDS), "both start")
        return Match(s, seats, lines.map { it.first }, clients.map { it!! }, papers)
    }
    /** The same match with both players at one table, played to its end by two [Bot]s. */
    protected fun atOneTable(seed: Long, a: Roster, b: Roster): InteractiveSession {
        val local = InteractiveSession(data, Rosters.warband(data, a, "Player 0"), Rosters.warband(data, b, "Player 1"), Scenario.I, papers(seed).seed, 0, blessingPrompts = true, seats = setOf(0, 1)).also { it.endPauseMs = 0; it.pace = 0.0 }
        val over = CountDownLatch(1); val bots = listOf(Bot(seed), Bot(seed + 1))
        local.listener = { p -> val seat = local.promptSeat; if (p is Prompt.GameOver || p is Prompt.Failed) over.countDown() else if (seat != null) bots[seat].play(local, p, seat) }
        local.start(); assertTrue(over.await(90, TimeUnit.SECONDS), "the local game finishes"); assertNull(local.failure)
        return local
    }
    protected fun end(m: Match) { m.host.stopAndWait(); m.clients.forEach { it.stop() } }

    protected fun differs(a: ViewState, b: ViewState) = ViewState::class.java.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.filter { it.isAccessible = true; it.get(a) != it.get(b) }.map { it.name }

    /** Stops the match at the first prompt of [kind]; every other prompt gets the suggested answer. */
    protected fun until(m: Match, kind: Class<out Prompt>): Pair<RemoteSession, Prompt> {
        val at = CountDownLatch(1); var found: Pair<RemoteSession, Prompt>? = null
        for (c in m.clients) c.listener = { p ->
            if (kind.isInstance(p) && found == null) { found = c to p; at.countDown() }
            else if (found == null) when (p) {
                Prompt.Watching, Prompt.Starting -> {}
                is Prompt.Deploy -> c.deployRest()
                is Prompt.PickModel -> c.chooseModel(p.candidates.first())
                is Prompt.PickAction -> c.endActivation()
                else -> c.answerSuggested(p)
            }
        }
        m.host.start(); assertTrue(at.await(60, TimeUnit.SECONDS), "a ${kind.simpleName}"); return found!!
    }
    protected fun transport(c: RemoteSession): Transport = RemoteSession::class.java.getDeclaredField("line").also { it.isAccessible = true }.get(c) as Transport
}
