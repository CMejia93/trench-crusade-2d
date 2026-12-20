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

/** RULES-18 (Court p.12): Blood Magic is asked about before the Injury Rolls and cast only when a human says yes. */
class BloodMagicPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("praetor", "hell-knight", "hell-knight", "yoke-fiend"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun run(seed: Long, cast: Boolean): Pair<InteractiveSession, List<Prompt>> {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.listener = { p ->
            seen += p
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { "blood-magic" in it.def.abilities } ?: p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null) s.act(a)
                    else if (p.dashCells.isNotEmpty()) s.act(Action.Dash(p.dashCells.maxBy { it.x }))
                    else if (p.moveCells.isNotEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.CastBlackHeart -> s.castBlackHeart(false)
                is Prompt.CastBloodMagic -> s.castBloodMagic(cast)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.MortalSuffering -> s.mortalSuffering(true)
                is Prompt.Perversion -> s.perversion(true)
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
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

    @Test fun `Blood Magic is asked about before the Injury Rolls and only cast when the player says yes`() {
        var asked = false
        for (seed in 1L..25L) {
            val (no, seenNo) = run(seed, false)
            val p = seenNo.filterIsInstance<Prompt.CastBloodMagic>().firstOrNull() ?: continue
            asked = true
            assertTrue(no.log.none { "casts Blood Magic" in it }, "declined: not cast")
            assertEquals(4, p.chances.size); assertTrue(p.chances[2] >= p.chances[0]); assertTrue(p.sin > 0)
            val (yes, _) = run(seed, true)
            assertTrue(yes.log.any { "casts Blood Magic" in it }, "accepted: cast")
            break
        }
        assertTrue(asked, "a Blood Magic prompt appeared in some game")
    }
}
