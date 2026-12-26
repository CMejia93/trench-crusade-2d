package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionTest {
    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    private fun session(seed: Long, scenario: Scenario = Scenario.I, side: Int = 0, manual: Boolean = true) =
        InteractiveSession(data, mine, theirs, scenario, seed, side, manualDeploy = manual).noPause()

    /** A stand-in for a touch UI that answers every prompt on the game thread, like a very fast player. */
    private fun bot(s: InteractiveSession, seen: MutableList<Prompt>, done: CountDownLatch, attack: Boolean = true) {
        s.listener = { p ->
            seen += p
            when (p) {
                is Prompt.Deploy -> if (p.remaining.size > 1) s.deploy(p.remaining[0], p.zoneOf(p.remaining[0]).minWith(compareBy({ it.y }, { it.x }))) else s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (if (attack) p.fights.firstOrNull() ?: p.charges.firstOrNull() ?: p.shoots.firstOrNull() else null)?.action
                    if (a != null && a !is Action.End) s.act(a)
                    else if (attack && p.moveCells.isNotEmpty() && p.active.pos.x < 15 && p.fights.isEmpty()) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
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
                is Prompt.BloodFrenzy -> s.bloodFrenzy(true)
                is Prompt.FaithfulFollowers -> s.faithfulFollowers(true)
                is Prompt.PuppetMove -> s.puppetMove(p.suggested)
                is Prompt.SarcophagusMine -> s.triggerMine(p.suggested)
                is Prompt.SelfSacrifice -> s.selfSacrifice(p.suggested)
                is Prompt.LeaveMine -> s.leaveMine(p.suggested)
                is Prompt.DefuseMine -> s.defuseMine(p.suggested)
                is Prompt.Choose -> s.choose(p.card.suggested)
                is Prompt.ChooseCell -> s.chooseCell(p.card.suggested)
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
    }

    @Test
    fun `a fast bot plays a whole manual-deployment game to the end`() {
        for ((i, sc) in listOf(Scenario.I, Scenario.IX, Scenario.XII, Scenario.SKIRMISH).withIndex()) {
            val s = session(100L + i, sc)
            val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
            bot(s, seen, done)
            s.start()
            assertTrue(done.await(60, TimeUnit.SECONDS), "game ${sc.id} did not finish; last prompt ${s.prompt::class.simpleName}")
            assertTrue(s.state.over)
            assertTrue(seen.any { it is Prompt.Deploy } && seen.any { it is Prompt.PickModel || it is Prompt.PickAction })
            assertTrue((s.prompt as Prompt.GameOver).summary.isNotEmpty())
            assertEquals(emptyList(), s.state.invariantViolations())
        }
    }

    @Test
    fun `the view snapshot is immutable and matches the state at each prompt`() {
        val s = session(21, Scenario.I)
        val views = CopyOnWriteArrayList<ViewState>(); val done = CountDownLatch(1)
        bot(s, CopyOnWriteArrayList(), done)
        val inner = s.listener!!
        s.listener = { p -> views += s.view; inner(p) }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        assertTrue(views.size > 10)
        assertTrue(views.any { it.rolls.isNotEmpty() })
        assertTrue(views.all { v -> v.rolls.map { it.id } == v.rolls.map { it.id }.sorted() })
        assertEquals(Scenario.I.objectives.size, views.last().objectiveOwners.size)
        assertTrue(views.flatMap { it.models }.any { it.weapons.isNotEmpty() })
        val first = views.first { it.models.isNotEmpty() }
        assertEquals(6, first.models.size)
        assertEquals(3, first.models.count { it.mine })
        assertEquals(Scenario.I.objectives, first.objectives)
        assertTrue(views.map { it.log.size }.zipWithNext().all { (a, b) -> b >= a || b == 60 })
        assertTrue(first.models.all { (it.glyph.isLetterOrDigit() || it.glyph in '\u2460'..'\u2473') })
    }

    @Test
    fun `playing from the right edge works`() {
        val s = session(7, Scenario.XII, side = 1)
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        bot(s, seen, done); s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        val dep = seen.filterIsInstance<Prompt.Deploy>().first()
        assertTrue(dep.zones.values.flatten().all { it.x > s.state.board.fieldRight - s.state.board.zoneDepth && it.x <= s.state.board.fieldRight })
    }

    @Test
    fun `automatic deployment skips the deploy prompt`() {
        val s = session(3, Scenario.XII, manual = false)
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        bot(s, seen, done); s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        assertTrue(seen.none { it is Prompt.Deploy })
    }

    @Test
    fun `invalid answers are ignored and the right one is still accepted`() {
        val s = session(11, Scenario.XII)
        val latch = CountDownLatch(1); var checked = false
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> {
                    // outside the zone, a model that is not left to place, then a legal choice
                    s.deploy(p.remaining[0], Pos(10, 5))
                    s.deploy(s.state.models.first { it.side != s.humanSide }, p.zoneOf(p.remaining[0]).first())
                    s.deployRest()
                }
                is Prompt.PickModel -> { s.act(Action.Move(Pos(0, 0))); s.chooseModel(s.state.models.first { it.side != s.humanSide }); s.chooseModel(p.candidates.first()) }
                is Prompt.PickAction -> { checked = true; s.act(Action.Charge(999)); s.act(Action.Shoot(999, "x")); s.endActivation() }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(99).also { s.spendOnAttack(0) }
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend(99)).also { s.spendOnInjury(InjurySpend.NONE) }
                is Prompt.GameOver -> latch.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(latch.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        assertTrue(checked)
    }

    @Test
    fun `stopping ends the game thread`() {
        val s = session(5, Scenario.I)
        val opened = CountDownLatch(1)
        s.listener = { if (it is Prompt.Deploy) opened.countDown() }
        s.start()
        assertTrue(opened.await(10, TimeUnit.SECONDS))
        s.stop()
        repeat(50) { if (s.running) Thread.sleep(50) }
        assertTrue(!s.running, "game thread still alive after stop()")
    }

    @Test
    fun `route notes describe hazards`() {
        val s = session(2, Scenario.I, manual = false)
        val got = CountDownLatch(1); var notes: List<String>? = null
        s.listener = { p ->
            if (p is Prompt.PickAction && notes == null) {
                val wire = p.moveCells.firstOrNull { c -> s.state.board.at(c) == tc.engine.sim.Terrain.DANGEROUS }
                if (wire != null) { notes = s.routeNotes(wire); got.countDown() }
                s.endActivation()
            } else if (p is Prompt.PickModel) s.chooseModel(p.candidates.first())
            else if (p is Prompt.PickAction) s.endActivation()
            else if (p is Prompt.SpendOnAttack) s.spendOnAttack(0)
            else if (p is Prompt.SpendOnInjury) s.spendOnInjury(InjurySpend.NONE)
        }
        s.start()
        if (got.await(20, TimeUnit.SECONDS)) assertTrue(notes!!.any { it.contains("wire") }, notes.toString())
        s.stop()
    }

    @Test
    fun `every move and attack lands in the per-unit action history with its turn`() {
        val s = session(100L)
        val seen = CopyOnWriteArrayList<Prompt>(); val done = CountDownLatch(1)
        bot(s, seen, done)
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS))
        val h = s.view.history
        assertTrue(h.isNotEmpty() && h.all { it.turn >= 1 && it.text.isNotBlank() })
        assertTrue(h.map { it.actor }.distinct().size >= 2, "both sides are recorded")
        assertEquals(h.map { it.turn }, h.map { it.turn }.sorted(), "oldest first")
    }

    @Test
    fun `the player picks where a Slavemaster's Yoke Fiend moves (Court p9) - RULES-36`() {
        val court = Warband("me", listOf("sorcerer+slavemaster", "yoke-fiend"))
        val s = InteractiveSession(data, court, theirs, Scenario.I, 5L, 0, manualDeploy = false, blessingPrompts = true).noPause()
        val done = CountDownLatch(1); var card: Prompt.PuppetMove? = null; var goal: Pos? = null; var end: Pos? = null; var free = false
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { it.def.id.startsWith("sorcerer") }?.also { it.sin = 3 } ?: p.candidates.first())
                is Prompt.PickAction -> {
                    val fiend = s.state.models.first { it.def.id.startsWith("yoke-fiend") }
                    val cast = p.casts.firstOrNull { it.action.spell == "slavemaster" && it.action.cmd == "move" }
                    if (card != null) { end = fiend.pos; free = !fiend.activated; done.countDown(); s.stop() }
                    else if (cast != null) s.act(cast.action) else s.endActivation()
                }
                is Prompt.PuppetMove -> { card = p; goal = p.options.first { it != p.suggested }; s.puppetMove(goal!!) }
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        assertEquals(SLAVEMASTER, card?.what)
        assertTrue(card!!.target.def.id.startsWith("yoke-fiend") && card!!.options.size > 1)
        assertEquals(goal, end); assertTrue(free, "it can still be Activated this Turn")
    }
}
