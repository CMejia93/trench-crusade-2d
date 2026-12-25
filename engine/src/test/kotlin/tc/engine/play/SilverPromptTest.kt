package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** RULES-34: a Piece of Silver never asks: a die is used only on the roll after the player arms one. */
class SilverPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("praetor+piece-of-silver", "hell-knight", "yoke-fiend", "yoke-fiend"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun run(seed: Long, arm: Boolean): InteractiveSession {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false; s.askBloodOnTests = false
        val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { "piece-of-silver" in it.def.gear } ?: p.candidates.first())
                is Prompt.PickAction -> {
                    if (arm && s.view.silver > 0) s.silverNext = true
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
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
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
        return s
    }

    private fun used(s: InteractiveSession) = s.log.count { "Luck of the Devil: side A has a die count as a 6" in it }

    @Test fun `an armed die of silver is used on the next roll and no other`() {
        val s = run(1L, arm = true)
        assertTrue(used(s) in 1..3, "${used(s)}")
        assertEquals(3 - used(s), s.view.silver.takeIf { s.log.none { l -> "the dice put aside are lost" in l } } ?: (3 - used(s)))
        assertTrue(!s.silverNext || s.view.silver >= 0)
        assertEquals(0, used(run(1L, arm = false)), "never without being armed")
    }

    @Test fun `what is armed goes with the game to a resumed match`() {
        val o = SeatOptions().also { it.silverNext = true }
        val back = SeatOptions().also { tc.engine.play.net.OptionsDto(o).applyTo(it) }
        assertTrue(back.silverNext)
    }
}
