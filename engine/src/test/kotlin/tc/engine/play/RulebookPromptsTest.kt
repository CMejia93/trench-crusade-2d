package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The three choices the V1.1 rulebook gives the player: who activates first (p.16), where a stray shot goes (p.20) and whether to sound the retreat (p.23). */
class RulebookPromptsTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("lieutenant", "yeoman", "shock-trooper", "yeoman"))
    private val theirs = Warband("ai", listOf("sorcerer", "hell-knight", "yoke-fiend", "praetor", "yoke-fiend"))

    private class Run(val s: InteractiveSession, val seen: List<Prompt>)

    /** A human who stands still (so the AI wins fights) and answers the three choices with the given policy. */
    private fun run(seed: Long, goFirst: Boolean, retreat: Boolean): Run {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false; s.sufferingMode = SufferingMode.BLOOD
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.listener = { p ->
            seen += p
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null) s.act(a) else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.CastBlackHeart -> s.castBlackHeart(false)
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
                is Prompt.MortalSuffering -> s.mortalSuffering(false)
                is Prompt.Perversion -> s.perversion(true)
                is Prompt.GoFirst -> s.goFirst(goFirst)
                is Prompt.StrayShot -> s.strayShot(p.options.last())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(retreat)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.pace = 0.0
        s.start()
        assertTrue(done.await(90, TimeUnit.SECONDS), "game did not finish; last prompt ${s.prompt::class.simpleName}")
        s.stop()
        return Run(s, seen)
    }

    @Test fun `the Initiative holder is asked and letting the opponent go first is honoured`() {
        var asked = false
        for (seed in 1L..12L) {
            val first = run(seed, goFirst = true, retreat = false)
            val q = first.seen.filterIsInstance<Prompt.GoFirst>()
            if (q.isEmpty()) continue
            asked = true
            assertTrue(first.s.log.none { "lets side" in it }, "going first changes nothing")
            val second = run(seed, goFirst = false, retreat = false)
            assertTrue(second.s.log.any { "lets side" in it && "make the first Activation" in it }, "the choice is logged")
            // right after that note the opponent (side B) makes the turn's first Activation
            val i = second.s.log.indexOfFirst { "lets side" in it }
            val next = second.s.log.drop(i + 1).first { it.startsWith(">") }
            assertTrue("(B)" in next, "the opponent activates first: $next")
            break
        }
        assertTrue(asked, "a human with the Initiative was asked in some game")
    }

    @Test fun `a failed Morale Check offers the retreat and sounding it loses the game`() {
        var asked = false
        for (seed in 1L..40L) {
            val stay = run(seed, goFirst = true, retreat = false)
            if (stay.seen.none { it is Prompt.SoundRetreat }) continue
            asked = true
            val flee = run(seed, goFirst = true, retreat = true)
            assertTrue(flee.s.log.any { "sounds the retreat" in it }, "the retreat is logged")
            assertEquals(1, flee.s.state.winner, "the opponent wins")
            break
        }
        assertTrue(asked, "a human warband failed a Morale Check in some game")
    }
}
