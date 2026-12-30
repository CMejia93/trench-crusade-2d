package tc.engine.play

import tc.engine.data.GameData
import tc.engine.dice.RollKind
import tc.engine.dice.ScriptedRng
import tc.engine.play.net.MatchPapers
import tc.engine.play.net.MatchRecord
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Simulator
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.successDice
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** APP-281 (docs/plans/archive/2026-12-29-app-281-developer-dice.md): a developer's dice in a match, automatic successes and chosen results. */
class DeveloperDiceTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun session(seed: Long = 5) = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause().also { it.pace = 0.0 }

    /** Answers like a fast player that attacks whenever it can; [dice] answers the dice tools. Stops at the [stopAt]-th action choice. */
    private fun drive(s: InteractiveSession, stopAt: Int = 6, dice: (Prompt.PickDice) -> Unit): List<Prompt> {
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1); var actions = 0
        s.listener = { p ->
            seen += p
            if (p is Prompt.PickAction && ++actions >= stopAt) done.countDown() else when (p) {
                is Prompt.PickDice -> dice(p)
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.charges.firstOrNull() ?: p.shoots.firstOrNull() ?: p.fights.firstOrNull())?.action
                    if (a != null && a !is Action.End) s.act(a)
                    else if (p.moveCells.isNotEmpty() && p.active.pos.x < 15) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver, is Prompt.Failed -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(90, TimeUnit.SECONDS), "stopped at ${s.prompt::class.simpleName}")
        assertEquals(null, s.failure)
        return seen
    }

    @Test fun `an automatic success turns a failed roll of yours into a 7 and nothing else`() {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, mine, theirs, aOnLeft = true, scenario = Scenario.I)
        g.autoSuccess = { it == 0 }
        fun roll(side: Int, net: Int, vararg d: Int) = g.successDice(side, net, ScriptedRng(d.toList())).let { Triple(it.dice, it.kept, it.sum) }
        assertEquals(Triple(listOf(3, 4), listOf(true, true), 7), roll(0, 0, 1, 2))
        assertEquals(Triple(listOf(1, 3, 4), listOf(false, true, true), 7), roll(0, 1, 1, 2, 3))
        assertEquals(Triple(listOf(3, 4, 6), listOf(true, true, false), 7), roll(0, -1, 1, 2, 6))
        assertEquals(Triple(listOf(6, 6), listOf(true, true), 12), roll(0, 0, 6, 6), "a Critical stays")
        assertEquals(Triple(listOf(1, 2), listOf(true, true), 3), roll(1, 0, 1, 2), "the other side")
    }

    @Test fun `automatic successes are in the match and its log`() {
        var lifted = false
        for (seed in 1L..8L) {
            val s = session(seed); s.autoSuccess = true
            drive(s, stopAt = 30) {}
            if (s.log.any { "Developer: automatic success" in it }) lifted = true
            s.stopAndWait()
            if (lifted) break
        }
        assertTrue(lifted)
    }

    @Test fun `every roll of both sides is offered, and dice left alone give the same match`() {
        val plain = session(); drive(plain) {}
        val s = session(); s.pickDice = true
        val asked = CopyOnWriteArrayList<Pair<RollKind, Int?>>()
        drive(s) { p -> asked += p.kind to s.state.active?.side; s.pickDice(p.rolled) }
        assertEquals(plain.log, s.log, "the same dice")
        assertTrue(asked.map { it.first }.toSet().containsAll(listOf(RollKind.SUCCESS, RollKind.D6)), "$asked")
        assertTrue(asked.any { it.second == 1 }, "on the AI's turn too")
        plain.stopAndWait(); s.stopAndWait()
    }

    @Test fun `chosen dice are the roll, a wrong answer is not taken, and Undo and a saved match ask and play them again`() {
        val papers = MatchPapers("here", "secret", emptyMap(), emptyMap(), listOf("Reds", "Blues"))
        val s = session(papers.seed); s.pickDice = true; s.autoSuccess = true
        var refused = false
        drive(s) { p ->
            if (p.kind == RollKind.SUCCESS) {
                if (!refused) { refused = true; s.pickDice(p.rolled + 1); s.pickDice(p.rolled.map { 7 }) }
                s.pickDice(p.rolled.map { 1 })
            } else s.pickDice(p.rolled)
        }
        assertTrue(refused)
        assertTrue(s.log.none { "Developer: automatic success" in it }, "choosing wins: a chosen failure stays one")
        assertTrue(s.log.any { "Developer: dice chosen" in it })
        assertTrue(s.rollHistory().any { e -> e.steps.any { st -> st.dice.size >= 2 && st.dice.all { it == 1 } } }, "in the history")
        val rolls = s.rollHistory().map { e -> e.id to e.steps.map { it.dice } }
        val record = assertNotNull(MatchRecord.decode(MatchRecord(s, papers).encode(), data))
        val again = record.session(data).noPause().also { it.pace = 0.0 }
        drive(again, stopAt = 1) { p -> again.pickDice(p.rolled) }
        assertTrue(again.agrees); assertTrue(again.pickDice && again.autoSuccess, "as saved"); assertEquals(rolls, again.rollHistory().map { e -> e.id to e.steps.map { it.dice } })
        again.stopAndWait()
        val back = assertNotNull(s.undone()).noPause().also { it.pace = 0.0 }
        val asked = CopyOnWriteArrayList<RollKind>()
        drive(back, stopAt = 3) { p -> asked += p.kind; back.pickDice(p.rolled) }
        assertTrue(asked.isNotEmpty(), "asked again")
        back.stopAndWait()
    }
}
