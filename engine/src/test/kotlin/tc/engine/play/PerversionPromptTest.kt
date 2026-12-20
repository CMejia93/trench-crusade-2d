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

/** The human opponent of a Court warband is asked whether a Blood Marker on a DEMONIC model with Sin Markers becomes the loss of a Sin Marker, unless the mode already says. */
class PerversionPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("lieutenant", "yeoman", "shock-trooper", "yeoman"))
    private val theirs = Warband("ai", listOf("sorcerer", "hell-knight", "yoke-fiend", "praetor", "yoke-fiend"))

    private fun run(seed: Long, mode: SufferingMode, remove: Boolean): Pair<InteractiveSession, List<Prompt>> {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false; s.perversionMode = mode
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
                is Prompt.MortalSuffering -> s.mortalSuffering(true)
                is Prompt.Perversion -> s.perversion(remove)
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
        for (seed in 1L..15L) {
            val (kept, seen) = run(seed, SufferingMode.ASK, false)
            val q = seen.filterIsInstance<Prompt.Perversion>().firstOrNull() ?: continue
            assertTrue("DEMONIC" in q.target.def.keywords && q.sin > 0)
            assertTrue(kept.log.none { "Perversion of God's Laws" in it }, "declined every time: the Blood Marker was placed")
            val (removed, _) = run(seed, SufferingMode.ASK, true)
            assertTrue(removed.log.any { "Perversion of God's Laws" in it }, "accepted: a Sin Marker was removed")
            checked = true; break
        }
        assertTrue(checked, "a Perversion prompt appeared in some game")
    }

    @Test fun `the saved modes never ask`() {
        for (mode in listOf(SufferingMode.SIN, SufferingMode.BLOOD)) {
            val (s, seen) = run(3L, mode, true)
            assertEquals(0, seen.count { it is Prompt.Perversion }, "$mode must not prompt")
            if (mode == SufferingMode.BLOOD) assertTrue(s.log.none { "Perversion of God's Laws" in it })
        }
    }
}
