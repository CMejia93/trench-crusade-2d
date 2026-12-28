package tc.engine.sim

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.play.answerSuggested
import tc.engine.play.noPause
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.net.ScenarioDto

/** SCENARIOS-27: VIII From Below (Rulebook p.91-92): the pits, the samples, the Victory Points and the deeds; SCENARIOS-32: both sides halve their Force. */
class FromBelowTest {
    private val data = TestShared.data
    private val viii = Scenario.VIII
    private val b = viii.board()
    private fun at(x: Int, y: Int) = Maps.toBoard(Maps.weepingQuarry, Pos(x, y))
    private val y = "yeoman"
    private val far = at(38, 2)
    /** Beside the top pit on its left, and inside it. */
    private val beside = at(17, 7); private val inside = at(19, 6)
    private val sixes get() = ScriptedRng(List(300) { 6 })
    private val ones get() = ScriptedRng(List(300) { 1 })
    private val log = ArrayList<String>()
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        log.clear()
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, p) -> ModelState(i, s, i, data.model(id), p) }, 5, TestShared.cache, log, scenario = viii)
        g.setUpPits(); g.startTurn(SeededRng(1)); for (m in g.models) m.toughUsed = true
        g.beginActivation(g.models[0]); return g
    }
    private fun GameState.casts(id: String) = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == id }
    private fun GameState.next(m: Int) { endActivation(); models[m].activated = false; beginActivation(models[m]) }
    private val GameState.pits get() = scene.markers.filter { it.kind == SceneMarkerKind.PIT }
    private fun GameState.give(m: Int, n: Int) { (scene.markers.firstOrNull { it.kind == SceneMarkerKind.SAMPLE && it.carrier == m } ?: sceneMarker(SceneMarkerKind.SAMPLE, 1, models[m].at).also { it.carrier = m; scene.markers += it }).let { it.count = n; it.gone = false } }

    @Test fun `a 40 inch table with three pits of six samples and no terrain within an inch of them (p91)`() {
        assertEquals(40 to 40, b.layoutWidth to b.height); assertEquals(6, b.zoneDepth); assertEquals(28, b.stripRight + 1 - b.stripLeft); assertEquals(5, viii.turns); assertTrue(viii.morale)
        assertNull(viii.misfit(Maps.weepingQuarry)); assertNotNull(viii.misfit(Maps.scorchedFields)); assertNotNull(viii.misfit(Maps.trenchLine))
        assertEquals(emptyList(), MapValidator.playable(Maps.weepingQuarry).blocking.map { it.message })
        assertEquals(emptyList(), MapValidator.openLanes(b.layoutView(), 6).filter { it.first >= 24 }.map { it.second.y to it.first }, "no line of fire from zone to zone")
        val g = game(Triple(0, y, beside), Triple(1, y, far))
        assertEquals(listOf(6, 6, 6), g.pits.map { it.count })
        for (c in b.ichorPits.flatten()) assertEquals(Terrain.DIFFICULT, b.at(c))
    }

    @Test fun `a model in contact takes one sample with no roll, once an Activation, and gains a Blood Marker (p91)`() {
        val g = game(Triple(0, y, beside), Triple(1, y, far), Triple(0, y, at(16, 7)))
        val a = g.casts(TAKE_SAMPLE).single(); assertNull(g.actionRoll(g.models[0], a))
        g.apply(a, ScriptedRng(emptyList()))
        assertEquals(1, g.samplesOf(g.models[0])); assertEquals(5, g.pits[0].count); assertEquals(1, g.models[0].blood); assertFalse(g.act.ended)
        assertTrue(g.casts(TAKE_SAMPLE).isEmpty(), "once an Activation"); assertTrue(g.legalActions().any { it is Action.Move }, "samples do not hold a model back")
        g.next(2); assertTrue(g.casts(TAKE_SAMPLE).isEmpty(), "an inch and more away")
    }

    @Test fun `Volatile Reaction is for a model in contact when it takes the ACTION (p91)`() {
        val g = game(Triple(0, y, at(14, 9)), Triple(1, y, far))
        g.apply(Action.Move(beside), sixes); assertEquals(beside, g.models[0].pos); assertEquals(0, g.models[0].blood, "it was not in contact yet")
        val h = game(Triple(0, y, beside), Triple(1, y, far))
        h.apply(Action.Move(at(14, 9)), sixes); assertEquals(1, h.models[0].blood, "moving away is an ACTION too")
        val e = game(Triple(0, y, beside), Triple(1, y, far)); e.pits[0].let { it.count = 0; it.gone = true }
        e.apply(Action.Move(at(14, 9)), sixes); assertEquals(0, e.models[0].blood, "an empty pit does nothing")
    }

    @Test fun `ending an Activation in contact with a pit is an Injury Roll (p91)`() {
        val g = game(Triple(0, y, beside), Triple(1, y, far)); g.endActivation(sixes); assertFalse(g.models[0].alive, log.toString())
        val h = game(Triple(0, y, at(16, 7)), Triple(1, y, far)); h.endActivation(ScriptedRng(emptyList())); assertTrue(h.models[0].alive)
        val e = game(Triple(0, y, inside), Triple(1, y, far)); e.pits[0].let { it.count = 0; it.gone = true }
        e.endActivation(ScriptedRng(emptyList())); assertTrue(e.models[0].alive)
    }

    @Test fun `a forced move into a pit is an Injury Roll and a deed for the side that forced it (p91)`() {
        val g = game(Triple(0, y, at(10, 9)), Triple(1, y, at(16, 6)), Triple(1, y, far))
        g.forcedPath(g.models[1], listOf(at(17, 6), at(18, 6), at(19, 6)), 0, sixes)
        assertFalse(g.models[1].alive, log.toString()); assertTrue("Sadistic Wretch" in g.deeds[0])
        assertEquals(at(18, 6), g.models[1].pos, "in the first cell of it")
        val own = game(Triple(0, y, at(10, 9)), Triple(1, y, at(16, 6)), Triple(1, y, far))
        own.forcedPath(own.models[1], listOf(at(17, 6), at(18, 6)), 1, sixes)
        assertFalse(own.models[1].alive); assertTrue(own.deeds.all { "Sadistic Wretch" !in it })
        val by = game(Triple(0, y, at(10, 9)), Triple(1, y, at(16, 6)), Triple(1, y, far))
        by.forcedPath(by.models[1], listOf(at(17, 6)), 0, ScriptedRng(emptyList())); assertTrue(by.models[1].alive, "beside it is not into it")
    }

    @Test fun `samples are dropped by a model that goes Out of Action and any number are picked up at once (p91)`() {
        val g = game(Triple(0, y, at(10, 9)), Triple(1, y, at(11, 9)), Triple(1, y, far)); g.give(1, 3)
        g.models[1].status = Status.DOWN; g.settleCrates(); assertEquals(3, g.samplesOf(g.models[1]), "Down it keeps them")
        g.models[1].status = Status.OUT; g.settleCrates(); assertEquals(0, g.samplesOf(g.models[1]))
        val pile = g.scene.markers.last(); assertEquals(3, pile.count); assertEquals(at(11, 9), pile.at.cell)
        g.apply(g.casts(TAKE_SAMPLE).single(), ScriptedRng(emptyList())); assertEquals(3, g.samplesOf(g.models[0])); assertTrue(pile.gone); assertEquals(0, g.models[0].blood)
    }

    @Test fun `friends in contact swap any number and a Down enemy is robbed of all it carries (p91)`() {
        val g = game(Triple(0, y, at(10, 9)), Triple(0, y, at(11, 9)), Triple(1, y, at(10, 10)), Triple(1, y, far)); g.give(0, 1); g.give(1, 3); g.give(2, 2)
        assertTrue(g.casts(STEAL_SAMPLES).isEmpty(), "it stands")
        g.models[2].status = Status.DOWN
        val t = g.casts(TRADE_SAMPLES).single(); assertEquals(1, t.targetId)
        g.apply(t, ScriptedRng(emptyList())); assertEquals(4, g.samplesOf(g.models[0]) + g.samplesOf(g.models[1]))
        val before = g.samplesOf(g.models[0]); g.apply(g.casts(STEAL_SAMPLES).single(), ScriptedRng(emptyList()))
        assertEquals(before + 2, g.samplesOf(g.models[0])); assertEquals(0, g.samplesOf(g.models[2]))
    }

    @Test fun `samples are secured at the long edge of a Deployment Zone and score at the end (p91)`() {
        val mine = Pos(b.fieldLeft, at(2, 20).y); val theirs = Pos(b.fieldRight, at(2, 20).y)
        val g = game(Triple(0, y, mine), Triple(1, y, far), Triple(0, y, theirs), Triple(0, y, Pos(b.fieldLeft + 2, 0))); g.leftSide = 0
        g.give(0, 2); g.give(2, 1); g.give(3, 1)
        g.apply(g.casts(SECURE_SAMPLES).single(), ScriptedRng(emptyList())); assertEquals(2, g.scene.secured[0]); assertFalse("For Science" in g.deeds[0]); assertFalse("Ichor Frenzy" in g.deeds[0])
        g.give(0, 1); assertTrue(g.casts(SECURE_SAMPLES).isEmpty(), "once an Activation")
        g.next(0); g.apply(g.casts(SECURE_SAMPLES).single(), ScriptedRng(emptyList())); assertTrue("For Science" in g.deeds[0], "three by one model over the game"); assertFalse("Vial Thief" in g.deeds[0])
        g.next(2); g.apply(g.casts(SECURE_SAMPLES).single(), ScriptedRng(emptyList())); assertTrue("Ichor Frenzy" in g.deeds[0])
        g.next(3); assertTrue(g.casts(SECURE_SAMPLES).isEmpty(), "the short edge does not count")
        val was = g.vp[0]; g.scoreSamples(); assertEquals(was + 4, g.vp[0]); assertEquals(0, g.vp[1])
    }

    @Test fun `Vial Thief and Splash Back (p92)`() {
        val edge = Pos(b.fieldLeft, at(2, 20).y)
        val g = game(Triple(0, y, edge), Triple(1, y, Pos(edge.x + 1, edge.y)), Triple(1, y, far)); g.give(1, 1); g.models[1].status = Status.DOWN
        g.apply(g.casts(STEAL_SAMPLES).single(), ScriptedRng(emptyList())); g.apply(g.casts(SECURE_SAMPLES).single(), ScriptedRng(emptyList())); assertTrue("Vial Thief" in g.deeds[0])
        fun splash(from: Pos): Boolean {
            val s = game(Triple(0, "shock-trooper", from), Triple(1, y, Pos(from.x - 1, from.y)), Triple(1, y, far))
            s.sceneKill(s.models[0], s.meleeWeapons(s.models[0]).first(), s.models[1], dive = false, fell = false)
            return "Splash Back" in s.deeds[0]
        }
        assertTrue(splash(at(19, 6))); assertFalse(splash(at(15, 7)))
    }

    @Test fun `infiltrators keep 6 inches from the pits unless they deploy in their zone (p91)`() {
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("yeoman"), Pos(-1, -1)).also { it.def }, ModelState(1, 1, 0, data.model(y), Pos(-1, -1))), 5, TestShared.cache, ArrayList(), scenario = viii)
        g.setUpPits()
        assertTrue(g.pitGap(g.models[0], Pt.centreOf(at(11, 7))) < 6.1); assertTrue(g.pitGap(g.models[0], Pt.centreOf(at(10, 7))) > 6)
    }

    // ---------- SCENARIOS-32: both sides halve the Force ----------

    private fun warbands(a: Int, c: Int) = Warband("A", List(a) { "shock-trooper" }) to Warband("B", List(c) { "shock-trooper" })
    private fun fresh(a: Int, c: Int, sc: Scenario = viii): GameState { val (x, z) = warbands(a, c); log.clear(); return Simulator.newGameUndeployed(data, TestShared.cache, x, z, aOnLeft = true, log = log, scenario = sc) }

    @Test fun `each player halves the ducats or the models of its own Force (p91)`() {
        val g = fresh(6, 5); val asked = ArrayList<Int>()
        g.settleForce(sixes, { null }) { s -> { card ->
            asked += card.side; assertEquals(s, card.side); assertTrue(g.models.none { it.benched }, "nothing is left out before both have answered"); assertTrue(log.none { "half" in it || "halves" in it })
            val h = card.halves.indexOfFirst { it.byModels == (s == 0) }; card.answer(h, card.halves[h].suggested)
        } }
        assertEquals(listOf(0, 1), asked)
        assertEquals(3, g.models.count { it.side == 0 && !it.benched }); assertEquals(2, g.models.count { it.side == 1 && !it.benched }, "half the ducats of five alike buys two")
        val auto = fresh(6, 5); auto.settleForce(sixes, { null }) { null }; assertTrue((0..1).all { s -> auto.models.any { it.side == s && it.benched } && auto.models.any { it.side == s && !it.benched } })
    }

    @Test fun `a campaign that has halved both Forces is not asked again, and IV halves the defender only`() {
        val g = fresh(6, 5, viii.attackedBy(0)); g.settleForce(sixes, { null }) { error("not asked") }; assertTrue(g.models.none { it.benched })
        assertEquals(0, ScenarioDto(viii.attackedBy(0)).scenario(viii.board()).rules.force.attacker)
        assertTrue(HalvedForce.BOTH.halves(true) && HalvedForce.BOTH.halves(false)); assertTrue(HalvedForce.DEFENDER.halves(false) && !HalvedForce.DEFENDER.halves(true) && !HalvedForce.NONE.halves(true))
        val iv = fresh(6, 5, Scenario.IV); val sides = ArrayList<Int>(); iv.settleForce(sixes, { null }) { s -> { c -> sides += s; assertEquals(-1, c.side); c.auto } }; assertEquals(listOf(1), sides)
    }

    private fun session(seats: Set<Int>, onForce: (InteractiveSession, Prompt.PickForce, Int) -> Unit): InteractiveSession {
        val (a, c) = warbands(6, 5); val done = CountDownLatch(1)
        val s = InteractiveSession(data, a, c, viii, 3L, 0, manualDeploy = false, blessingPrompts = true, seats = seats).noPause()
        s.listener = { p -> when (p) {
            is Prompt.PickForce -> onForce(s, p, s.promptSeat!!)
            is Prompt.PickModel, is Prompt.GoFirst, is Prompt.GameOver, is Prompt.Failed -> done.countDown()
            else -> s.promptSeat?.let { s.answerSuggested(p, it) }
        } }
        s.pace = 0.0; s.start(); assertTrue(done.await(60, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}"); return s
    }

    @Test fun `two people answer one after the other and the second sees nothing of the first choice`() {
        val asked = ArrayList<Int>()
        val s = session(setOf(0, 1)) { s, p, seat ->
            asked += seat; assertEquals(seat, p.card.side)
            for (v in listOf(s.viewFor(0), s.viewFor(1))) { assertEquals(emptyList(), v.leftOut); assertTrue(v.log.none { "halves" in it }, v.log.toString()) }
            val h = p.card.halves.indexOfFirst { it.byModels }; s.pickForce(h, p.card.rows.takeLast(p.card.halves[h].models).map { it.id }, seat)
        }
        assertEquals(listOf(0, 1), asked); assertEquals(6, s.viewFor(0).leftOut.size + s.viewFor(0).models.count { it.mine } + s.viewFor(0).models.count { !it.mine } - 5)
        assertEquals(3, s.viewFor(0).markers.count { it.kind == SceneMarkerKind.PIT && it.count == 6 }); s.stop()
    }

    @Test fun `one person is asked and the AI halves its own`() {
        val asked = ArrayList<Int>(); val s = session(setOf(0)) { s, p, seat -> asked += seat; s.pickForce(p.card.suggested, p.card.auto.drop(1), seat) }
        assertEquals(listOf(0), asked); assertTrue(s.viewFor(0).leftOut.size >= 4); s.stop()
    }

    @Test fun `a whole game between two AIs is the same for the same seed (p91)`() {
        val (a, c) = warbands(8, 8)
        fun play(): List<String> { val l = ArrayList<String>(); val r = Simulator.playOne(data, TestShared.cache, a, c, 7, log = l, scenario = viii); assertTrue(r.turns in 1..5); return l }
        val l = play(); assertEquals(l, play()); assertTrue(l.any { "Ichor Sample from pit" in it }, l.takeLast(40).toString())
    }
}
