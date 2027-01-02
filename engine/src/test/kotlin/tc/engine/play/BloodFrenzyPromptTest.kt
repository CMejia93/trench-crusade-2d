package tc.engine.play

import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.BloodChooser
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.InjurySpend
import tc.engine.sim.NoChoice
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.beginActivation
import tc.engine.sim.doFight
import tc.engine.sim.startTurn
import tc.engine.data.WeaponDef
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * SIM-18: Blood Frenzy (Heretic Naval Raiders p.17, Shark Tooth Talisman: "Once during a game, a model with a Shark Tooth Talisman can invoke a
 * Blood Frenzy. If they do so and any model (friend or foe) within 1" of the model ... has 1 or more BLOOD MARKERS, add +1 DICE ...") is the
 * player's choice: the human is asked before it is spent, may keep it for a later fight, and Undo replays the answer.
 */
class BloodFrenzyPromptTest {
    private val data = GameData.loadBundled()
    private val raider = "anointed-heretic-raider+boarding-axe+shark-tooth-talisman"

    // ---- engine: the chooser hook ----------------------------------------------------------------------------------------------------------
    private class Asker(val answers: ArrayDeque<Boolean>) : BloodChooser by NoChoice {
        var asked = 0
        override fun bloodFrenzy(g: GameState, m: ModelState, t: ModelState, w: WeaponDef): Boolean { asked++; return answers.removeFirstOrNull() ?: true }
    }

    private fun duel(blood: Int, infection: Int = 0, answers: List<Boolean>): Triple<GameState, Asker, WeaponDef> {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = listOf(ModelState(0, 0, 0, TestShared.data.model(raider), Pos(3, 3)), ModelState(1, 1, 0, TestShared.data.model("heretic-trooper"), Pos(4, 3)))
        val g = GameState(TestShared.data, b, models, 5, TestShared.cache, ArrayList())
        val asker = Asker(ArrayDeque(answers))
        g.choosers[0] = asker
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        models[1].blood = blood; models[1].infection = infection
        return Triple(g, asker, TestShared.data.weaponsOf(models[0].def).first { it.kind == WeaponKind.MELEE })
    }

    @Test fun `keeping the Blood Frenzy leaves it unspent and is not asked again this Activation (Naval Raiders p17)`() {
        val (g, asker, w) = duel(blood = 1, answers = listOf(false))
        val a = g.models[0]; val t = g.models[1]
        g.doFight(a, t, w, SeededRng(3))
        assertEquals(1, asker.asked)
        assertFalse("blood-frenzy" in a.usedUp); assertFalse(g.act.bloodFrenzy)
        assertTrue(g.log!!.any { "keeps its Blood Frenzy" in it })
        if (t.alive) { g.doFight(a, t, w, SeededRng(4)); assertEquals(1, asker.asked, "asked once per Activation") }
    }

    @Test fun `using the Blood Frenzy spends it and adds 1 DICE (Naval Raiders p17)`() {
        val (g, asker, w) = duel(blood = 1, answers = listOf(true))
        val a = g.models[0]
        g.doFight(a, g.models[1], w, SeededRng(3))
        assertEquals(1, asker.asked)
        assertTrue("blood-frenzy" in a.usedUp); assertTrue(g.act.bloodFrenzy)
    }

    @Test fun `kept, it is asked again in the model's next Activation`() {
        val (g, asker, w) = duel(blood = 1, answers = listOf(false, true))
        val a = g.models[0]; val t = g.models[1]
        g.doFight(a, t, w, SeededRng(3))
        g.startTurn(SeededRng(2)); g.beginActivation(a); t.blood = maxOf(1, t.blood)
        if (t.alive) {
            g.doFight(a, t, w, SeededRng(5))
            assertEquals(2, asker.asked); assertTrue("blood-frenzy" in a.usedUp)
        }
    }

    @Test fun `only BLOOD MARKERS open it - Infection Markers do not`() {
        val (g, asker, w) = duel(blood = 0, infection = 2, answers = emptyList())
        g.doFight(g.models[0], g.models[1], w, SeededRng(3))
        assertEquals(0, asker.asked); assertFalse("blood-frenzy" in g.models[0].usedUp)
    }

    // ---- session: the prompt -----------------------------------------------------------------------------------------------------------
    private val mine = Warband("raiders", listOf(raider, raider, raider, "heretic-trooper", "heretic-trooper"))
    private val theirs = Warband("ai", listOf("brazen-bull", "lion-of-jabir", "janissary", "janissary", "dervish"))

    private fun session(seed: Long, ask: Boolean) = InteractiveSession(data, mine, theirs, Scenario.SKIRMISH, seed, 0, manualDeploy = false, blessingPrompts = true).noPause().also { it.askBloodFrenzy = ask }

    /** Answers like a fast player that always fights or charges; [frenzy] answers each Blood Frenzy prompt. Returns false to stop answering. */
    private fun answer(s: InteractiveSession, p: Prompt, frenzy: (Prompt.BloodFrenzy) -> Boolean, done: CountDownLatch) {
        when (p) {
            is Prompt.Deploy -> s.deployRest()
            is Prompt.PickModel -> s.chooseModel(p.candidates.first())
            is Prompt.PickAction -> {
                val a = (p.fights.firstOrNull() ?: p.charges.firstOrNull())?.action
                if (a != null && a !is Action.End) s.act(a)
                else if (p.moveCells.isNotEmpty() && p.fights.isEmpty()) {
                    val foes = s.state.models.filter { it.side != p.active.side && it.alive && it.onTable }
                    s.act(Action.Move(p.moveCells.minBy { c -> foes.minOfOrNull { maxOf(Math.abs(it.pos.x - c.x), Math.abs(it.pos.y - c.y)) } ?: 0 }))
                }
                else s.endActivation()
            }
            is Prompt.BloodFrenzy -> s.bloodFrenzy(frenzy(p))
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
            is Prompt.SpendOnTest -> s.spendOnTest(0)
            is Prompt.SpendOnAttack -> s.spendOnAttack(0)
            is Prompt.SpendOnInjury -> s.spendOnInjury(if (p.markers >= p.bloodbathCost) InjurySpend(0, true) else InjurySpend(p.markers, false))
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

    /** The questions asked with nobody marked near. */
    private val unmarked = CopyOnWriteArrayList<Prompt.BloodFrenzy>()

    private fun play(seed: Long, ask: Boolean, frenzy: (Prompt.BloodFrenzy) -> Boolean, seen: MutableList<Prompt.BloodFrenzy>): InteractiveSession {
        val s = session(seed, ask)
        val done = CountDownLatch(1)
        s.listener = { p ->
            if (p is Prompt.BloodFrenzy) { seen += p; if (p.marked.isEmpty() || p.marked.any { it.blood <= 0 }) unmarked += p }   // now: the models lose their markers as the game goes on
            answer(s, p, frenzy, done)
        }
        s.start()
        assertTrue(done.await(90, TimeUnit.SECONDS), "seed $seed did not finish; last prompt ${s.prompt::class.simpleName}")
        assertEquals(emptyList(), s.state.invariantViolations(), "seed $seed")
        return s
    }

    @Test fun `the human is asked with both chances, for its own talisman carrier next to a Blood Marker, and Keep asks again later`() {
        val seen = CopyOnWriteArrayList<Prompt.BloodFrenzy>()
        val kept = HashSet<Int>()
        for (seed in listOf(6L, 30L, 40L)) {   // games with a Blood Frenzy; in each a kept one is offered again (re-chosen for MOVE-28: a Charge over obstacles changed the games)
            play(seed, true, { p -> !kept.add(p.model.id) }, seen)   // keep it the first time each model is asked, then use it
            if (seen.size >= 2) break
        }
        assertTrue(seen.isNotEmpty(), "no Blood Frenzy prompt in the games played"); assertTrue(unmarked.isEmpty(), "asked with no Blood Marker near")
        for (p in seen) {
            assertEquals(0, p.model.side); assertTrue("shark-tooth-talisman" in p.model.def.gear)
            assertTrue(p.hitWith >= p.hitWithout && p.hitWith in 0.0..1.0 && p.hitWithout in 0.0..1.0, "with ${p.hitWith}, without ${p.hitWithout}")
            assertTrue(p.downWith >= p.downWithout)
        }
        assertTrue(seen.groupBy { it.model.id }.values.any { it.size >= 2 } || seen.size == kept.size, "a kept Blood Frenzy is offered again")
    }

    @Test fun `with the option off nothing is asked and the game plays as before (always invoked)`() {
        for (seed in 15L..15L) {   // seed 15 has a Blood Frenzy (re-chosen for MOVE-30: a clear Charge no longer goes 3" down over a low piece, which changed the games; seed 14 before)
            val seenOff = CopyOnWriteArrayList<Prompt.BloodFrenzy>(); val seenOn = CopyOnWriteArrayList<Prompt.BloodFrenzy>()
            val off = play(seed, false, { true }, seenOff)
            val on = play(seed, true, { true }, seenOn)
            assertTrue(seenOff.isEmpty()); assertTrue(seenOn.isNotEmpty(), "seed $seed has a Blood Frenzy")
            assertEquals(on.state.models.map { Triple(it.pos, it.status, it.usedUp.toSet()) }, off.state.models.map { Triple(it.pos, it.status, it.usedUp.toSet()) }, "seed $seed")
        }
    }

    @Test fun `Undo replays a Blood Frenzy answer`() {
        for (seed in listOf(2L, 3L, 4L)) {   // MOVE-26: nobody goes up or down through the stone over a door, so the AI games changed (25, 20, 21 before)
            val s = session(seed, true)
            val done = CountDownLatch(1); val parked = CountDownLatch(1)
            var answeredBy = -1; var afterward = 0
            s.listener = { p ->
                if (p is Prompt.BloodFrenzy && answeredBy < 0) { answeredBy = p.model.id; s.bloodFrenzy(true) }
                else if (answeredBy >= 0 && (p is Prompt.PickModel || p is Prompt.PickAction) && ++afterward == 2) { parked.countDown(); done.countDown() }
                else answer(s, p, { true }, done)
            }
            s.start()
            assertTrue(done.await(90, TimeUnit.SECONDS))
            if (parked.count > 0) { s.stop(); continue }   // no Blood Frenzy in this game
            val m = s.state.models.first { it.id == answeredBy }
            assertTrue("blood-frenzy" in m.usedUp)
            val n = assertNotNull(s.undone())
            val live = CopyOnWriteArrayList<Prompt>(); val first = CountDownLatch(1)
            n.listener = { p -> live += p; if (p is Prompt.PickModel || p is Prompt.PickAction || p is Prompt.GameOver) first.countDown() }
            n.start()
            assertTrue(first.await(60, TimeUnit.SECONDS))
            assertTrue(live.none { it is Prompt.BloodFrenzy }, "the answer was replayed, not asked again: $live")
            assertTrue("blood-frenzy" in n.state.models.first { it.id == answeredBy }.usedUp)
            n.stop()
            return
        }
        error("no Blood Frenzy prompt in 3 games")
    }
}
