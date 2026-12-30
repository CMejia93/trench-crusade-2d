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

/** The human gets a window to spend an enemy's Blood Markers before the AI's Success Rolls that do not target a model. */
class BloodWindowPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir", "janissary", "janissary"))

    private fun run(seed: Long, spend: Int, ask: Boolean, seen: MutableList<Prompt.SpendOnTest>) {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, blessingPrompts = true).noPause()
        s.askBloodOnTests = ask; s.pace = 0.0
        val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> if (p.remaining.size > 1) s.deploy(p.remaining[0], p.zoneOf(p.remaining[0]).minWith(compareBy({ it.y }, { -it.x }))) else s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null && a !is Action.End) s.act(a)
                    else if (p.dashCells.isNotEmpty()) s.act(Action.Dash(p.dashCells.maxBy { it.x }))
                    else if (p.moveCells.isNotEmpty() && p.fights.isEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> { seen += p; s.spendOnTest(minOf(spend, p.markers)) }
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.CastBlackHeart -> s.castBlackHeart(false)
                is Prompt.CastBloodMagic -> s.castBloodMagic(false)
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
                is Prompt.MarkerTakes -> s.markerTakes(p.suggested)
                is Prompt.RapidRedeploy -> s.rapidRedeploy(false)
                is Prompt.BloodFrenzy -> s.bloodFrenzy(true)
                is Prompt.FaithfulFollowers -> s.faithfulFollowers(true)
                is Prompt.PuppetMove -> s.puppetMove(p.suggested)
                is Prompt.SarcophagusMine -> s.triggerMine(p.suggested)
                is Prompt.SelfSacrifice -> s.selfSacrifice(p.suggested)
                is Prompt.LeaveMine -> s.leaveMine(p.suggested)
                is Prompt.DefuseMine -> s.defuseMine(p.suggested)
                is Prompt.Choose -> s.choose(p.card.suggested)
                is Prompt.ChooseCell -> s.chooseCell(p.card.suggested)
                is Prompt.PickDice -> s.pickDice(p.rolled)
                is Prompt.PickForce -> s.pickForce(p.card.suggested, p.card.halves[p.card.suggested].suggested)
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
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver -> done.countDown()
                is Prompt.Failed -> {}   // APP-121: the game stopped on an error; the wait for the end reports it
                Prompt.Starting -> {}
                Prompt.Watching -> {}
            }
        }
        s.start()
        assertTrue(done.await(90, TimeUnit.SECONDS), "seed $seed did not finish; last prompt ${s.prompt::class.simpleName}")
        assertEquals(emptyList(), s.state.invariantViolations(), "seed $seed")
        s.stop()
    }

    @Test fun theWindowAppearsAndTheGameCarriesOn() {
        val seen = CopyOnWriteArrayList<Prompt.SpendOnTest>()
        for (seed in 1L..12L) run(seed, spend = if (seed % 2 == 0L) 1 else 0, ask = true, seen = seen)
        for (p in seen) {
            assertTrue(p.markers > 0 && p.chances.size == p.markers + 1)
            assertTrue(p.chances.zipWithNext().all { (a, b) -> b <= a + 1e-12 }, "fewer dice never raise the chance: ${p.chances}")
        }
        println("blood windows seen: ${seen.size}")
        assertTrue(seen.isNotEmpty(), "some game offers the window")
    }

    @Test fun switchedOffThereIsNoWindow() {
        val seen = CopyOnWriteArrayList<Prompt.SpendOnTest>()
        for (seed in 1L..4L) run(seed, spend = 1, ask = false, seen = seen)
        assertTrue(seen.isEmpty())
    }
}
