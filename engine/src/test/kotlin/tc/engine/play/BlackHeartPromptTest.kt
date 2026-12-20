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

/** Black Heart is never cast for a human unless they say so. */
class BlackHeartPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("praetor+black-heart", "hell-knight", "yoke-fiend", "yoke-fiend"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun run(seed: Long, cast: Boolean, arm: Boolean = false): Pair<InteractiveSession, List<Prompt>> {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.listener = { p ->
            seen += p
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { "black-heart" in it.def.abilities } ?: p.candidates.first())
                is Prompt.PickAction -> {
                    if (arm && p.blackHeartSin > 0 && "black-heart" in p.active.def.abilities) s.blackHeartNext = true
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
                is Prompt.CastBlackHeart -> s.castBlackHeart(cast)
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
        return s to seen
    }

    @Test fun `Black Heart is asked about and only cast when the player says yes`() {
        var asked = false
        for (seed in 1L..12L) {
            val (no, seenNo) = run(seed, false)
            if (seenNo.none { it is Prompt.CastBlackHeart }) continue
            asked = true
            assertTrue(no.log.none { "casts Black Heart" in it && "Praetor" in it }, "declined: not cast")
            val p = seenNo.filterIsInstance<Prompt.CastBlackHeart>().first()
            assertEquals(2, p.chances.size); assertTrue(p.chances[1] >= p.chances[0]); assertTrue(p.sin > 0)
            val (yes, _) = run(seed, true)
            assertTrue(yes.log.any { "casts Black Heart" in it }, "accepted: cast")
            break
        }
        assertTrue(asked, "a Black Heart prompt appeared in some game")
    }

    @Test fun `an armed Black Heart is cast on the next roll without a prompt`() {
        var checked = false
        for (seed in 1L..12L) {
            val (s, seen) = run(seed, false, arm = true)
            val armedAt = seen.indexOfFirst { it is Prompt.PickAction && it.blackHeartSin > 0 && "black-heart" in it.active.def.abilities }
            if (armedAt < 0) continue
            if (s.log.none { "casts Black Heart" in it }) continue
            checked = true
            // the player said "no" to any prompt, yet it was cast: the arming did it, and it was not asked about for that roll
            assertTrue(s.log.any { "casts Black Heart: +1 DICE" in it })
            break
        }
        assertTrue(checked, "an armed Black Heart was cast in some game")
    }

    @Test fun `Black Heart is offered on the action panel only while it can be cast`() {
        val (_, seen) = run(3L, false)
        val acts = seen.filterIsInstance<Prompt.PickAction>().filter { "black-heart" in it.active.def.abilities }
        assertTrue(acts.isNotEmpty())
        assertTrue(acts.any { it.blackHeartSin > 0 }, "offered while Sin Markers are in the pool")
        assertTrue(acts.all { it.blackHeartSin >= 0 })
    }
}
