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

/** A human Court player is asked whether to take a Sin Marker instead of placing a Blood Marker, unless the mode already says. */
class MortalSufferingPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("sorcerer", "hell-knight", "yoke-fiend", "praetor"))
    private val theirs = Warband("ai", listOf("lieutenant", "yeoman", "shock-trooper"))

    private fun run(seed: Long, mode: SufferingMode, sin: Boolean): Pair<InteractiveSession, List<Prompt>> {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false; s.sufferingMode = mode
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.listener = { p ->
            seen += p
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null) s.act(a)
                    else if (p.moveCells.isNotEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.CastBlackHeart -> s.castBlackHeart(false)
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
                is Prompt.MortalSuffering -> s.mortalSuffering(sin)
                is Prompt.Perversion -> s.perversion(true)
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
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
        return s to seen
    }

    @Test fun `asking mode puts the choice to the player and honours it`() {
        var checked = false
        for (seed in 1L..10L) {
            val (blood, seenBlood) = run(seed, SufferingMode.ASK, false)
            val q = seenBlood.filterIsInstance<Prompt.MortalSuffering>().firstOrNull() ?: continue
            assertTrue(q.by.def.keywords.contains("DEMONIC") && q.rule == "Mortal Suffering")
            assertTrue(blood.log.none { "Mortal Suffering" in it }, "declined every time: no Sin Marker was taken instead")
            val (sinned, _) = run(seed, SufferingMode.ASK, true)
            assertTrue(sinned.log.any { "Mortal Suffering" in it }, "accepted: the Sin Marker was taken")
            checked = true; break
        }
        assertTrue(checked, "a Mortal Suffering prompt appeared in some game")
    }

    @Test fun `the saved modes never ask`() {
        for (mode in listOf(SufferingMode.SIN, SufferingMode.BLOOD)) {
            val (s, seen) = run(1L, mode, true)   // seed 1: a Mortal Suffering comes up (re-chosen for the bridges of MOVE-17; seed 3 before)
            assertEquals(0, seen.count { it is Prompt.MortalSuffering }, "$mode must not prompt")
            assertEquals(mode == SufferingMode.SIN, s.log.any { "Mortal Suffering" in it }, "$mode")
        }
    }
}
