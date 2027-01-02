package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SIM-7: a human player decides whether (and where) its SKIRMISHER models evade a charge (Rulebook, Keywords Glossary: SKIRMISHER). */
class SkirmisherPromptTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("azeb-skirmisher+light-skirmishers", "azeb-skirmisher+light-skirmishers", "azeb-skirmisher+light-skirmishers", "azeb-skirmisher+light-skirmishers", "yuzbasi"))
    private val theirs = Warband("ai", listOf("brazen-bull", "lion-of-jabir", "janissary", "janissary", "dervish"))

    /** APP-40: what each evade card's charge route got wrong, checked while the card is up (the game waits for the answer). */
    private val pathErrors = CopyOnWriteArrayList<String>()
    private val pathsSeen = CopyOnWriteArrayList<Int>()

    private fun checkPath(s: InteractiveSession, p: Prompt.EvadeChoice) {
        val g = s.state; val path = p.chargePath
        if (path.isEmpty()) return
        pathsSeen += path.size
        if (path.first() != p.charger.pos) pathErrors += "starts at ${path.first()}, not at the charger's ${p.charger.pos}"
        if (!g.withinAt(p.charger, path.last(), p.target, p.target.pos, 1)) pathErrors += "ends at ${path.last()}, not within 1\" of ${p.target.pos}"
        path.filter { g.board.at(it) == tc.engine.sim.Terrain.WALL }.forEach { pathErrors += "crosses the wall at $it" }
        if (p.chargeSplit !in 0..path.size - 1) pathErrors += "split ${p.chargeSplit} outside the route"
    }

    private fun run(seed: Long, ask: Boolean, choices: MutableList<Prompt.EvadeChoice>, wheres: MutableList<Prompt.EvadeWhere>) {
        val s = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, blessingPrompts = true).noPause()
        s.askEvade = ask
        val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> if (p.remaining.size > 1) s.deploy(p.remaining[0], p.zoneOf(p.remaining[0]).minWith(compareBy({ it.y }, { -it.x }))) else s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull())?.action
                    if (a != null && a !is Action.End) s.act(a)
                    else if (p.moveCells.isNotEmpty() && p.fights.isEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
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
                is Prompt.EvadeChoice -> { choices += p; checkPath(s, p); s.evade(true) }
                is Prompt.EvadeWhere -> { wheres += p; if (p.chargePath.isNotEmpty() && p.chargePath.first() != p.charger.pos) pathErrors += "the faded route starts away from the charger"; s.evadeTo(p.options.first()) }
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
    }

    private fun evadeAsked(seeds: LongRange) {
        val choices = CopyOnWriteArrayList<Prompt.EvadeChoice>(); val wheres = CopyOnWriteArrayList<Prompt.EvadeWhere>()
        for (seed in seeds) run(seed, true, choices, wheres)
        assertTrue(choices.isNotEmpty(), "no Skirmisher was charged in seeds $seeds")
        for (c in choices) { assertEquals(0, c.target.side); assertTrue(c.stay in 0.0..1.0 && c.evade in 0.0..1.0) }
        for (w in wheres) { assertTrue(w.suggested in w.options); assertTrue(w.rolled in 1..3) }
        // APP-40: each card's charge route starts at the charger, ends within 1" of the target and crosses no wall (checked while the card was up)
        assertTrue(pathsSeen.isNotEmpty(), "no evade card carried a route")
        assertEquals(emptyList(), pathErrors.toList())
    }

    /** TEST-6: quick sample = seeds 14 and 15 (both see a charge, since APP-299; 16 and 17 since SIM-69); 8 seeds are the slow test (13 to 20 since MOVE-22, four of them see a charge; 1 to 8 before). */
    @Test fun `an evade is asked quick sample`() = evadeAsked(14L..15L)

    @Test @Tag("slow") fun `an evade is asked with both chances and the charger's route, then where to, from legal cells only`() = evadeAsked(13L..20L)

    private fun optionOff(seeds: LongRange) {
        val choices = CopyOnWriteArrayList<Prompt.EvadeChoice>(); val wheres = CopyOnWriteArrayList<Prompt.EvadeWhere>()
        for (seed in seeds) run(seed, false, choices, wheres)
        assertTrue(choices.isEmpty() && wheres.isEmpty())
    }

    @Test fun `with the option off no evade prompt is shown quick sample`() = optionOff(1L..1L)

    @Test @Tag("slow") fun `with the option off no evade prompt is shown`() = optionOff(1L..3L)
}
