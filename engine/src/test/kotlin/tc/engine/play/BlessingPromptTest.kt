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

/** The player decides when Blessing Markers are spent: prompts before a roll and on an incoming Injury Roll, and markers set aside in advance. */
class BlessingPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi+holy-relic", "janissary+holy-relic", "azeb-skirmisher+holy-relic", "azeb-flamer+holy-relic"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun run(seed: Long, ask: Boolean, setAside: Int = 0, answer: (Prompt) -> Int): Pair<InteractiveSession, List<Prompt>> {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = ask
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        s.listener = { p ->
            seen += p
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> { s.chooseModel(p.candidates.maxBy { it.blessing }); if (setAside > 0) s.blessNext = setAside }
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
                is Prompt.SpendBlessingOnRoll -> s.spendBlessing(answer(p))
                is Prompt.SpendBlessingOnInjury -> s.spendBlessing(answer(p))
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.CastBlackHeart -> s.castBlackHeart(false)
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
                is Prompt.MortalSuffering -> s.mortalSuffering(true)
                is Prompt.Perversion -> s.perversion(true)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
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

    @Test fun `the player is asked before a Success Roll and before an Injury Roll and can spend any number`() {
        var rolls = 0; var injuries = 0
        for (seed in 1L..16L) {
            val (_, seen) = run(seed, true) { p ->
                when (p) {
                    is Prompt.SpendBlessingOnRoll -> { rolls++; assertEquals(p.markers + 1, p.chances.size); assertTrue(p.chances.zipWithNext().all { (a, b) -> b >= a }); if (rolls == 1) p.markers else 0 }
                    is Prompt.SpendBlessingOnInjury -> { injuries++; 1.coerceAtMost(p.markers) }
                    else -> 0
                }
            }
            if (rolls > 0 && injuries > 0) break
            assertTrue(seen.isNotEmpty())
        }
        assertTrue(rolls > 0, "a roll prompt appeared"); assertTrue(injuries > 0, "an injury prompt appeared")
    }

    @Test fun `with asking off no roll prompt appears and markers set aside are spent on the next roll`() {
        var rollPrompts = 0
        val (s, seen) = run(3, false, setAside = 1) { p -> if (p is Prompt.SpendBlessingOnRoll) rollPrompts++; 0 }
        assertEquals(0, seen.count { it is Prompt.SpendBlessingOnRoll }, "asking is off")
        assertTrue(s.log.any { "spends 1 Blessing Marker(s): +1 DICE" in it }, "the marker set aside was spent")
        assertEquals(0, rollPrompts)
    }

    @Test fun `refusing everything keeps the markers`() {
        val (s, _) = run(5, true) { 0 }
        assertTrue(s.log.none { "+1 DICE" in it && "Blessing" in it })
    }
}
