package tc.engine.play

import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.HeuristicAi
import tc.engine.sim.Personality
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.legalActions
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-105: one session played by two people: each side has its own prompts, answers, view and options. */
class TwoSeatSessionTest {
    private val data = TestShared.data
    private val mine = Warband("a", listOf("yuzbasi", "janissary", "sultanate-sapper+explosive-charges"))
    private val theirs = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "silahdar+explosive-charges"))
    private fun session(seats: Set<Int> = setOf(0, 1), manual: Boolean = true, human: Int = 0, seed: Long = 11) =
        InteractiveSession(data, mine, theirs, Scenario.I, seed, human, manualDeploy = manual, blessingPrompts = true, seats = seats).noPause().also { it.pace = 0.0 }

    /** Answers the open prompt for the seat it asks, as the AI would. */
    private fun InteractiveSession.play(p: Prompt, ai: HeuristicAi, rng: SeededRng, acts: IntArray) {
        val seat = promptSeat ?: return
        when (p) {
            is Prompt.Deploy -> p.remaining.firstOrNull()?.takeIf { p.zoneOf(it).isNotEmpty() && !p.redeploy }?.let { deploy(it, p.zoneOf(it).first(), seat = seat) } ?: deployRest(seat)
            is Prompt.PickModel -> chooseModel(ai.pickModel(state, p.candidates, rng), seat)
            is Prompt.PickAction -> { acts[seat]++; act(if (acts[seat] > 400) Action.End else ai.pickAction(state, state.legalActions(), rng), seat) }
            else -> answerSuggested(p, seat)
        }
    }

    @Test fun `two people play a whole game, each asked only for their own side`() {
        val s = session()
        val over = CountDownLatch(1); val wrong = CopyOnWriteArrayList<String>(); val seen = HashSet<Pair<String, Int>>(); val acts = IntArray(2)
        val ai = HeuristicAi(Personality.BALANCED); val rng = SeededRng(5)   // a game with a winner: a draw reads the same from both sides
        s.listener = { p ->
            val seat = s.promptSeat
            if (p is Prompt.GameOver || p is Prompt.Failed) over.countDown()
            else if (seat != null) {
                seen += (p::class.simpleName ?: "") to seat
                val side = when (p) { is Prompt.Deploy -> p.remaining.firstOrNull()?.side; is Prompt.PickModel -> p.candidates.first().side; is Prompt.PickAction -> p.active.side; is Prompt.SpendOnAttack -> p.target.side; else -> seat }
                if (side != null && side != seat) wrong += "$p asked of $seat"
                if (s.promptFor(seat) !== p || s.promptFor(1 - seat) !== Prompt.Watching) wrong += "$p is not shown to $seat alone"
                for (v in 0..1) {
                    val view = s.viewFor(v)
                    if (view.models.any { it.mine != (s.state.model(it.id).side == v) }) wrong += "whose models, for $v"
                    if (view.vpMine != s.state.vp[v] || view.vpTheirs != s.state.vp[1 - v]) wrong += "whose points, for $v"
                }
                s.play(p, ai, rng, acts)
            }
        }
        s.start()
        assertTrue(over.await(90, TimeUnit.SECONDS), "the game finishes"); assertNull(s.failure); assertEquals(emptyList(), wrong.toList())
        for (name in listOf("Deploy", "PickModel", "PickAction")) assertEquals(setOf(0, 1), seen.filter { it.first == name }.map { it.second }.toSet(), name)
        assertTrue(s.prompt is Prompt.GameOver); assertFalse(s.canUndo); assertNull(s.undone())
        // each is told the end from their own side, and nobody is called the AI
        val ends = (0..1).map { (s.promptFor(it) as Prompt.GameOver).summary }
        assertNotEquals(ends[0], ends[1]); assertTrue(ends.none { "AI" in it }, "$ends")
        assertTrue(s.log.none { "You end" in it || "The opponent ends" in it })
    }

    /** Runs [s] on suggested answers until [stop] accepts a prompt, and returns it with the game waiting there. */
    private fun until(s: InteractiveSession, stop: (Prompt) -> Boolean): Prompt {
        val at = CountDownLatch(1); var found: Prompt? = null
        s.listener = { p ->
            val seat = s.promptSeat
            if (found == null && (p is Prompt.GameOver || p is Prompt.Failed || stop(p))) { found = p; at.countDown() }
            else if (found == null && seat != null) when (p) {
                is Prompt.Deploy -> s.deployRest(seat); is Prompt.PickModel -> s.chooseModel(p.candidates.first(), seat)
                is Prompt.PickAction -> s.endActivation(seat); else -> s.answerSuggested(p, seat)
            }
        }
        s.start(); assertTrue(at.await(60, TimeUnit.SECONDS)); return found!!
    }

    @Test fun `an answer from the seat that is not asked is ignored`() {
        val s = session(manual = false)
        val p = until(s) { it is Prompt.PickModel } as Prompt.PickModel
        val seat = s.promptSeat!!
        val next = CountDownLatch(1); s.listener = { next.countDown() }
        s.chooseModel(p.candidates.first(), 1 - seat)
        assertFalse(next.await(300, TimeUnit.MILLISECONDS)); assertTrue(s.prompt === p)
        s.chooseModel(p.candidates.last(), seat)
        assertTrue(next.await(20, TimeUnit.SECONDS)); assertEquals(p.candidates.last().id, s.state.active?.id)
        s.stopAndWait()
    }

    /** SIM-12, Explosive Charges (Sultanate p.20): planted in secret. */
    @Test fun `a view holds only its own side's hidden charges - Sultanate p20`() {
        val s = session(manual = false)
        until(s) { it is Prompt.PickModel }
        assertEquals(setOf(0, 1), s.state.hiddenCharges.map { it.side }.toSet(), "both sides planted some")
        for (side in 0..1) {
            val own = s.state.hiddenCharges.filter { it.side == side }.map { h -> h.cells.minWith(compareBy({ it.y }, { it.x })) to true }
            assertEquals(own, s.viewFor(side).mineMarks, "side $side")
        }
        s.stopAndWait()
    }

    @Test fun `each seat has its own options and they go with a rematch`() {
        val s = session(human = 1)
        s.askBlessing = false; s.options(0).chargeWrapMode = WrapMode.NEVER; s.options(0).blessNext = 2
        assertFalse(s.options(1).askBlessing); assertTrue(s.options(0).askBlessing); assertEquals(WrapMode.ASK, s.chargeWrapMode); assertEquals(0, s.blessNext)
        val again = s.restarted()
        assertEquals(setOf(0, 1), again.seats); assertFalse(again.askBlessing); assertEquals(WrapMode.NEVER, again.options(0).chargeWrapMode); assertEquals(0, again.options(0).blessNext)
    }

    @Test fun `with one seat the other side is the AI's as before`() {
        val s = session(seats = setOf(1), manual = false, human = 1)
        val p = until(s) { it is Prompt.PickModel } as Prompt.PickModel
        assertEquals(1, s.promptSeat); assertTrue(p.candidates.all { it.side == 1 }); assertTrue(s.promptFor(1) === p); assertTrue(s.view === s.viewFor(1))
        s.stopAndWait()
    }
}
