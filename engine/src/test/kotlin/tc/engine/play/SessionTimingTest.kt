package tc.engine.play

import org.junit.jupiter.api.Tag
import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * APP-39 L1: where the time goes after a human answers with an action, on the JVM (a phone is about 5-10 times slower). Prints each action's
 * [ActionTiming] and writes them to build/session-timings.txt. Animation waits are cut short here (as a skip), so they measure the engine only.
 */
@Tag("slow")
class SessionTimingTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("janissary", "janissary", "janissary", "azeb-skirmisher", "azeb-skirmisher", "yuzbasi"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir", "janissary", "janissary", "janissary"))

    @Test fun `timings of a human's Dash, Move and attacks`() {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, 7, 0, blessingPrompts = true).noPause()
        s.fxListener = { fx, _, _ -> s.skipFx(fx.id) }
        val done = CountDownLatch(1)
        var n = 0
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    n++
                    val a = (p.fights.firstOrNull() ?: p.shoots.firstOrNull() ?: p.charges.firstOrNull())?.action
                    when {
                        a != null && a !is Action.End -> s.act(a)
                        p.dashCells.isNotEmpty() && n % 2 == 0 -> s.act(Action.Dash(p.dashCells.maxBy { it.x }))
                        p.moveCells.isNotEmpty() -> s.act(Action.Move(p.moveCells.maxBy { it.x }))
                        else -> s.endActivation()
                    }
                }
                is Prompt.GameOver -> done.countDown()
                Prompt.Starting, Prompt.Watching -> {}
                else -> autoAnswer(s, p)
            }
        }
        s.start()
        assertTrue(done.await(300, TimeUnit.SECONDS))
        val lines = s.timings.map { it.text() }
        lines.forEach { println(it) }
        java.io.File("build/session-timings.txt").writeText(lines.joinToString("\n") + "\n")
        assertTrue(lines.isNotEmpty())
    }

    private fun autoAnswer(s: InteractiveSession, p: Prompt) {
        when (p) {
        is Prompt.SpendOnTest -> s.spendOnTest(0)
        is Prompt.SpendOnAttack -> s.spendOnAttack(0)
        is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
        is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
        is Prompt.CastBlackHeart -> s.castBlackHeart(false)
        is Prompt.MortalSuffering -> s.mortalSuffering(true)
        is Prompt.Perversion -> s.perversion(true)
        is Prompt.FillPockets -> s.fillPockets(false)
        is Prompt.ScourgeChoice -> s.scourge(false)
        is Prompt.TemptFate -> s.temptFate(1)
        is Prompt.PainEngine -> s.painEngine(true)
        is Prompt.BreakOnWheel -> s.breakOnWheel(null)
        is Prompt.EvadeChoice -> s.evade(p.suggested)
        is Prompt.EvadeWhere -> s.evadeTo(p.suggested)
        is Prompt.RainingBloodTargets -> s.chooseIds(p.suggested)
        is Prompt.RendDice -> s.chooseIds(p.suggested)
        is Prompt.RapidRedeploy -> s.rapidRedeploy(false)
        is Prompt.BloodFrenzy -> s.bloodFrenzy(true)
        is Prompt.FaithfulFollowers -> s.faithfulFollowers(true)
        is Prompt.PuppetMove -> s.puppetMove(p.suggested)
        is Prompt.SarcophagusMine -> s.triggerMine(p.suggested)
        is Prompt.SelfSacrifice -> s.selfSacrifice(p.suggested)
        is Prompt.LeaveMine -> s.leaveMine(p.suggested)
        is Prompt.Choose -> s.choose(p.card.suggested)
        is Prompt.ChooseCell -> s.chooseCell(p.card.suggested)
        is Prompt.PettyNoble -> s.pettyNoble(p.tied.first())
        is Prompt.FavourOfTheLord -> s.favourOfTheLord(p.options.first())
        is Prompt.MeatShield -> s.meatShield(true)
        is Prompt.BlessedIcon -> s.blessedIcon(true)
        is Prompt.MercurialBlade -> s.mercurialBlade(0)
        is Prompt.TaediumOperandi -> s.taediumOperandi(false)
        is Prompt.MorpheanMind -> s.morpheanMind(-1)
        is Prompt.Unsummon -> s.unsummon(false)
        is Prompt.DeployAltar -> s.deployAltar(p.anchors.first())
        is Prompt.WrackWithPain -> s.wrack(0, 0)
        is Prompt.GoFirst -> s.goFirst(true)
        is Prompt.StrayShot -> s.strayShot(p.options.first())
        is Prompt.SoundRetreat -> s.soundRetreat(false)
        is Prompt.PaySin -> s.paySinAuto()
        is Prompt.ChargeWrap -> s.stayPut()
            else -> {}
        }
    }
}
