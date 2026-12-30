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

/** SIM-16: the AI's SKIRMISHER evading your charge is shown as a reaction during your Activation, not as the AI's turn (Rulebook, SKIRMISHER). */
class ReactionFxTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("janissary", "janissary", "janissary", "janissary", "yuzbasi"))
    private val theirs = Warband("ai", listOf("azeb-skirmisher+light-skirmishers", "azeb-skirmisher+light-skirmishers", "azeb-skirmisher+light-skirmishers", "azeb-skirmisher+light-skirmishers", "yuzbasi"))

    private val logs = CopyOnWriteArrayList<String>()
    private fun run(seed: Long, seen: MutableList<Pair<Fx, Prompt>>) {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, blessingPrompts = true).noPause()
        s.fxListener = { fx, p, _ -> if (fx.motion is tc.engine.sim.Motion.Travel && (fx.motion as tc.engine.sim.Motion.Travel).kind == "evade") seen += fx to p; s.skipFx(fx.id) }
        val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> if (p.remaining.size > 1) s.deploy(p.remaining[0], p.zoneOf(p.remaining[0]).minWith(compareBy({ it.y }, { -it.x }))) else s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.charges.firstOrNull() ?: p.fights.firstOrNull())?.action
                    if (a != null && a !is Action.End) s.act(a) else if (p.moveCells.isNotEmpty() && p.fights.isEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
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
        logs += s.log.filter { "SKIRMISHER" in it || "charges" in it }.take(6)
    }

    @Test fun `an evade by the AI during your charge is a reaction and the prompt stays yours`() {
        val seen = CopyOnWriteArrayList<Pair<Fx, Prompt>>()
        for (seed in 1L..40L) { run(seed, seen); if (seen.size >= 2) break }
        assertTrue(seen.isNotEmpty(), "no AI Skirmisher evaded in 40 games: $logs")
        for ((fx, p) in seen) { assertTrue(fx.reaction && fx.byAi, fx.text); assertTrue(p !is Prompt.Watching, fx.text); assertTrue(fx.text.startsWith("Reaction: SKIRMISHER evade"), fx.text) }
    }
}
