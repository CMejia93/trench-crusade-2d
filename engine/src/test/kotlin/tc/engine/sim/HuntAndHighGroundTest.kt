package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.answerSuggested
import tc.engine.play.net.ScenarioDto
import tc.engine.play.noPause
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-22: the rules of II Hunt for Heroes (Rulebook V1.1 p.80) and XI The High Ground (p.96-97), one test for each. */
class HuntAndHighGroundTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val soldier = "azeb-skirmisher"
    private val elite = "jabirean-alchemist"

    private fun game(sc: Scenario, vararg ms: Triple<Int, String, Pos>, turns: Int = sc.turns, board: Board = sc.board()): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, turns, cache, scenario = sc)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        for (m in models) m.toughUsed = true
        return g
    }
    /** II on the plain table it had before the Command Post: the squares below are that one's. */
    private val hunting = Scenario.II.withMap(TestTables.brokenManors)
    private val sixes get() = ScriptedRng(List(80) { 6 })
    private fun GameState.strike(a: Int = 0, t: Int = 1, dive: Boolean = false) { val m = models[a]; resolveAttack(m, meleeWeapons(m).first(), models[t], sixes, dive = dive) }
    private fun GameState.shoot(a: Int = 0, t: Int = 1) { val m = models[a]; resolveAttack(m, rangedWeapons(m).first(), models[t], sixes) }

    // the towers of Five Summits on the board: 5" at x 12-16 and 27-31, y 7-11 and 24-28; the middle one 6" at x 19-24, y 15-20
    /** XI on the plain table it had before the Broken Fort: the squares below are that one's. */
    private val heights = Scenario.XI.withMap(TestTables.fiveSummits)
    private val towers = heights.objectives

    // ---------- both ----------

    @Test fun `each table has its scenario's objectives where the book's map shows them (p80, p96)`() {
        fun layout(sc: Scenario) = sc.objectives.map { Pos(it.x - 4, it.y) }.toSet()
        assertEquals(setOf(Pos(18, 8), Pos(18, 28), Pos(11, 18), Pos(25, 18)), layout(Scenario.II))
        assertEquals(setOf(Pos(18, 18), Pos(10, 9), Pos(26, 10), Pos(10, 26), Pos(26, 27)), layout(Scenario.XI))
        val b = Scenario.II.board()
        assertEquals(3, b.objectiveFeatures.count { it.kind == FeatureKind.RUINED_BUILDING }, "ruined buildings where the place allows it (p.80): the fourth is a signal post")
        val c = Scenario.XI.board()
        val tall = Scenario.XI.objectives.associate { Pos(it.x - 4, it.y) to c.objectiveHeight(it) }
        assertTrue(tall.values.all { it >= 5 } && tall.all { (at, h) -> at == Pos(18, 18) || h < tall.getValue(Pos(18, 18)) }, "at least 5 inches, the middle one tallest (p.97): $tall")
        val pieces = Scenario.XI.objectives.map { c.objectiveArea(it) }
        for (i in pieces.indices) for (j in 0 until i) assertTrue(pieces[i].minOf { p -> pieces[j].minOf { q ->
            Math.hypot(maxOf(0, Math.abs(p.x - q.x) - 1).toDouble(), maxOf(0, Math.abs(p.y - q.y) - 1).toDouble()) } } >= 3.0, "3 inches apart (p.97)")
    }

    @Test fun `a table of another size, or without the pieces the scenario asks for, is refused`() {
        val small = MapLayout("old", "Old", 43, 37, emptyList(), zone = 3)
        for (sc in Scenario.all) assertEquals(sc != Scenario.SKIRMISH, sc.misfit(small) != null, sc.id)
        assertNotNull(Scenario.II.misfit(Places.crossroads)); assertNotNull(Scenario.XI.misfit(Places.crossroads)); assertNotNull(Scenario.XI.misfit(TestTables.brokenManors))
        assertNull(Scenario.II.misfit(TestTables.brokenManors)); assertNull(Scenario.XI.misfit(TestTables.fiveSummits))
    }

    @Test fun `the rules travel with the scenario to another table and another device`() {
        for (sc in Scenario.all) {
            assertEquals(sc.rules, sc.withMap(TestTables.fiveSummits).rules); assertEquals(sc.rules, sc.onOneTable().rules)
            assertEquals(sc.rules, ScenarioDto(sc).scenario(sc.board()).rules)
        }
    }

    @Test fun `Infiltrators keep away from the objectives when they use their special deployment (p80 8 inches, p97 3 inches)`() {
        for ((sc, gap) in listOf(Scenario.II to 8, Scenario.XI to 3)) {
            val a = Warband("a", listOf(INFILTRATOR, soldier)); val b = Warband("b", listOf(soldier))
            val g = Simulator.newGameUndeployed(data, cache, a, b, aOnLeft = true, scenario = sc)
            val m = g.models[0]; val foe = g.models[2]
            foe.pos = Pos(g.board.fieldRight, 1); g.deployedModels += foe
            val cells = Deployment.allowedCells(g, m); val out = cells.filter { !Deployment.inZone(g, 0, it) }
            assertTrue(out.isNotEmpty(), sc.id)
            for (p in out) for (o in sc.objectives) assertTrue(g.objectiveGap(o, m, Pt.centreOf(p)) > gap, "${sc.id}: $p is within $gap inches of $o")
        }
    }

    // ---------- II Hunt for Heroes ----------

    @Test fun `II scores 1 VP for an objective within 1 inch and 1 more for controlling it, each Turn (p80)`() {
        val o = hunting.objectives[0]
        val beside = Pos(o.x - 5, o.y)   // against the west wall of the manor, outside
        assertFalse(beside in hunting.board().objectiveArea(o))
        val g = game(hunting, Triple(0, soldier, o), Triple(1, soldier, beside))
        g.endTurn(SeededRng(1))
        assertEquals(listOf(2, 1), g.vp.toList())
        val far = game(hunting, Triple(0, soldier, o), Triple(1, soldier, Pos(beside.x - 2, o.y)))
        far.endTurn(SeededRng(1))
        assertEquals(listOf(2, 0), far.vp.toList())
    }

    @Test fun `APP-242 II leads with the 1 VP of a model within 1 inch, and controlling beats being near (p80)`() {
        val o = hunting.objectives[0]
        val beside = Pos(o.x - 5, o.y); val beside2 = Pos(o.x - 5, o.y + 1); val far = Pos(38, 1)
        fun check(leader: Int, points: List<Int>, mine: Pos, theirs: Pos) {
            val g = game(hunting, Triple(0, soldier, mine), Triple(1, soldier, theirs))
            assertEquals(points, g.objectivePoints(o).toList(), "$mine, $theirs"); assertEquals(leader, g.objectiveLeader(o), "$mine, $theirs")
            // the forecast is the score
            val forecast = (0..1).map { s -> hunting.objectives.sumOf { g.objectivePoints(it)[s] } }; val before = g.vp.toList()
            g.endTurn(SeededRng(1))
            assertEquals(forecast, (0..1).map { g.vp[it] - before[it] })
        }
        check(0, listOf(1, 0), beside, far)
        check(1, listOf(1, 2), beside, o)
        check(-1, listOf(1, 1), beside, beside2)
        check(-1, listOf(0, 0), Pos(5, 1), far)
    }

    private fun hunt(vararg ms: Triple<Int, String, Pos>, turns: Int = 5): GameState = game(hunting, *ms, turns = turns)

    @Test fun `II scores 2 VP for each Mark Out of Action and 3 for an Asset that is not, at the end (p80)`() {
        val g = hunt(Triple(0, elite, Pos(5, 1)), Triple(0, soldier, Pos(5, 3)), Triple(1, elite, Pos(38, 1)), Triple(1, elite, Pos(38, 3)), Triple(1, soldier, Pos(38, 5)), turns = 1)
        g.scene.marks[0] += listOf(2, 3); g.scene.asset[0] = 0; g.scene.marks[1] += 0; g.scene.asset[1] = 2
        g.models[2].status = Status.OUT
        g.endTurn(ScriptedRng(List(20) { 6 }))
        assertTrue(g.over)
        val deeds = (0..1).map { g.deeds[it].size }
        assertEquals(listOf(2 + 3 + deeds[0], 0 + deeds[1]), g.vp.toList(), "${g.deeds.toList()}")
    }

    @Test fun `High Risk High Reward - the Asset takes a Mark Out of Action, and both are revealed (p80)`() {
        for ((asset, mark, scored) in listOf(Triple(0, 1, true), Triple(-1, 1, false), Triple(0, 2, false))) {
            val g = hunt(Triple(0, elite, Pos(20, 13)), Triple(1, elite, Pos(21, 13)), Triple(1, elite, Pos(38, 3)))
            g.scene.asset[0] = asset; g.scene.marks[0] += mark; if (mark == 1) g.scene.marks[0] += 2   // two Marks: Kill their Leaders is not done
            g.strike()
            assertFalse(g.models[1].alive)
            assertEquals(scored, "High Risk, High Reward" in g.deeds[0], "asset $asset, mark $mark")
            assertEquals(if (scored) ScenePicks(listOf(1), 0) else ScenePicks(), g.picksOf(0, own = false))
        }
    }

    @Test fun `Kill their Leaders - every Mark Out of Action (p80)`() {
        val g = hunt(Triple(0, soldier, Pos(20, 13)), Triple(1, elite, Pos(21, 13)), Triple(1, elite, Pos(20, 12)), Triple(1, soldier, Pos(38, 3)))
        g.scene.marks[0] += listOf(1, 2)
        g.strike(t = 1); assertFalse("Kill their Leaders" in g.deeds[0])
        g.strike(t = 2); assertFalse(g.models[2].alive)
        assertEquals(0, g.deedBy[0]["Kill their Leaders"]); assertTrue("Kill their Leaders" in g.deeds[0]); assertEquals(setOf(1, 2), g.picksOf(0, own = false).marks.toSet())
    }

    @Test fun `Linebreaker - the Asset ends its Activation in the enemy zone, unless it infiltrated (p80)`() {
        for ((asset, x, infiltrated) in listOf(Triple(0, 38, false), Triple(0, 20, false), Triple(1, 38, false), Triple(0, 38, true))) {
            val g = hunt(Triple(0, elite, Pos(x, 13)), Triple(0, elite, Pos(5, 1)), Triple(1, soldier, Pos(38, 1)))
            g.scene.asset[0] = asset; if (infiltrated) g.scene.infiltrated += 0
            g.endActivation()
            assertEquals(asset == 0 && x == 38 && !infiltrated, "Linebreaker" in g.deeds[0], "asset $asset at $x, infiltrated $infiltrated")
        }
    }

    @Test fun `the AI picks the three enemy ELITE models worth most and one of its own (p80)`() {
        val g = hunt(Triple(0, elite, Pos(5, 1)), Triple(0, soldier, Pos(5, 3)), Triple(1, elite, Pos(38, 1)), Triple(1, "lieutenant", Pos(38, 3)), Triple(1, elite, Pos(38, 5)),
            Triple(1, elite, Pos(38, 7)), Triple(1, soldier, Pos(38, 9)))
        g.secretPicks { null }
        assertEquals(3, g.scene.marks[0].size); assertTrue(g.scene.marks[0].all { "ELITE" in g.models[it].def.keywords && g.models[it].side == 1 })
        val worst = g.models.filter { it.side == 1 && "ELITE" in it.def.keywords && it.id !in g.scene.marks[0] }.single()
        assertTrue(g.scene.marks[0].all { g.aiWorth(g.models[it]) >= g.aiWorth(worst) })
        assertEquals(listOf(0), g.scene.marks[1]); assertEquals(0, g.scene.asset[0]); assertEquals(1, g.models[g.scene.asset[1]].side)
    }

    @Test fun `a player picks in secret, and the opponent's screen shows nothing until it is revealed (p80)`() {
        val a = Warband("a", listOf("yuzbasi", elite, soldier)); val b = Warband("b", listOf("lieutenant", elite, soldier))
        val s = InteractiveSession(data, a, b, Scenario.II, 3L, 0, manualDeploy = false, blessingPrompts = true, seats = setOf(0, 1)).noPause()
        val asked = ArrayList<Pair<Int?, Int>>(); val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                // side 0 takes one Mark and stops, the other the first of each card
                is Prompt.Choose -> { asked += s.promptSeat to p.card.options.size; val seat = s.promptSeat!!; s.choose(if (seat == 0 && asked.size == 2) p.card.options.lastIndex else 0, seat) }
                is Prompt.PickModel, is Prompt.GoFirst, is Prompt.GameOver, is Prompt.Failed -> done.countDown()
                else -> s.promptSeat?.let { s.answerSuggested(p, it) }
            }
        }
        s.pace = 0.0; s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}")
        assertEquals(listOf<Int?>(0, 0, 0, 1, 1, 1), asked.map { it.first })
        val own = s.viewFor(0); val theirs = s.viewFor(1)
        assertEquals(1, own.picks.marks.size); assertEquals(0, s.state.models[own.picks.asset].side); assertEquals(2, theirs.picks.marks.size)
        assertTrue(own.picksTheirs.empty && theirs.picksTheirs.empty)
        fun badges(v: tc.engine.play.ViewState) = v.models.flatMap { m -> m.effects.map { m.id to it.id } }.filter { it.second in setOf("mark", "asset") }.toSet()
        assertEquals(own.picks.marks.map { it to "mark" }.toSet() + (own.picks.asset to "asset"), badges(own))
        assertEquals(theirs.picks.marks.map { it to "mark" }.toSet() + (theirs.picks.asset to "asset"), badges(theirs))
        assertTrue(s.log.any { "in secret" in it }); assertTrue(s.log.none { "reveals" in it })
        s.stop()
    }

    // ---------- XI The High Ground ----------

    @Test fun `XI - the higher model controls an objective, whatever the numbers, and at equal height the greater number (p97)`() {
        val l = MapLayout("tiers", "Tiers", 36, 36, listOf(Placement(TerrainPieces.ziggurat12x10(), 12, 13, central = true, id = "z", objective = Pos(18, 18))))
        val sc = Scenario.XI.withMap(l); val o = sc.objectives.single(); val b = sc.board()
        fun at(h: Int) = b.objectiveArea(o).filter { b.groundAt(it) == h && b.at(it) == Terrain.OPEN }
        val low = at(3); val high = at(6)
        val g = game(sc, Triple(0, soldier, low.first()), Triple(0, soldier, low.last()), Triple(1, soldier, high.first()), board = b)
        assertEquals(1, g.objectiveController(o))
        assertEquals(1, g.objectiveLeader(o)); assertEquals(listOf(0, 2), g.objectivePoints(o).toList())
        g.scene.priority[0] = 0; g.scene.priority[1] = 0
        assertEquals(listOf(0, 2), g.objectivePoints(o).toList(), "APP-242: a secret priority objective is not given away")
        g.models[2].pos = low[low.size / 2]
        assertEquals(0, g.objectiveController(o)); assertEquals(0, g.objectiveLeader(o))
        // the same models in a scenario without the rule: numbers only
        val plain = game(Scenario.I.withMap(l), Triple(0, soldier, low.first()), Triple(0, soldier, low.last()), Triple(1, soldier, high.first()), board = b)
        assertEquals(0, plain.objectiveController(o))
    }

    @Test fun `XI - the sides of the objective pieces are crossed as Open terrain, only there and only in this scenario (p97)`() {
        val foot = Pos(17, 9); val top = Pos(16, 9)
        val g = game(heights, Triple(0, soldier, foot), Triple(1, soldier, Pos(38, 1))); val m = g.models[0]
        assertEquals(5, g.standHeight(top, m) - g.standHeight(foot, m))
        assertFalse(g.climbs(foot, top, m)); assertFalse(g.falls(top, foot, m)); assertTrue(g.ledge(top, foot, m), "it is still an edge to be thrown over")
        assertEquals(5 * Geometry.UNIT, g.stepCost(foot, top), "the movement of its height, as up a ladder (MOVE-5)")
        val other = game(Scenario.IX.withMap(TestTables.fiveSummits), Triple(0, soldier, foot), Triple(1, soldier, Pos(38, 1)))
        assertTrue(other.climbs(foot, top, other.models[0])); assertTrue(other.falls(top, foot, other.models[0]))
    }

    @Test fun `XI - 1 VP each time an enemy is taken Out of Action by a Diving Charge, and Death From Above once besides (p97)`() {
        val g = game(heights, Triple(0, soldier, Pos(20, 13)), Triple(1, soldier, Pos(21, 13)), Triple(1, soldier, Pos(20, 12)), Triple(1, soldier, Pos(19, 13)), Triple(1, soldier, Pos(38, 1)))
        g.strike(t = 1, dive = true); g.strike(t = 2, dive = true); assertEquals(2, g.vp[0])
        g.strike(t = 3); assertFalse(g.models[3].alive); assertEquals(2, g.vp[0], "not without the Diving Charge")
        assertEquals(setOf("Death From Above"), g.deeds[0].keys.toSet())
    }

    @Test fun `XI - 3 VP for one's own top priority objective and 3 for the opponent's, at the end (p97)`() {
        val g = game(heights, Triple(0, soldier, towers[1]), Triple(0, soldier, towers[2]), Triple(1, soldier, Pos(38, 1)), turns = 1)
        g.scene.priority[0] = 1; g.scene.priority[1] = 2
        assertEquals(-1, g.picksOf(1, own = false).priority)
        g.endTurn(ScriptedRng(List(20) { 6 }))
        assertEquals(2 * 2 + 3 + 3, g.vp[0] - g.deeds[0].size); assertEquals(2, g.picksOf(1, own = false).priority, "revealed at the end")
    }

    @Test fun `Back to the Mud - an enemy made to Fall off an objective dies of the Fall (p97)`() {
        val edge = Pos(16, 9); val foot = Pos(17, 9)
        for (by in 0..1) {
            val g = game(heights, Triple(0, soldier, Pos(38, 20)), Triple(1, soldier, edge), Triple(1, soldier, Pos(38, 1)))
            g.forcedPath(g.models[1], listOf(foot), by, sixes)
            assertFalse(g.models[1].alive)
            assertEquals(by == 0, "Back to the Mud" in g.deeds[0], "thrown by side $by"); assertTrue(g.deeds[1].isEmpty())
        }
        // knocked Down at the edge by the active side: it fails to hold on (1s) and the Fall takes it (6s)
        val g = game(heights, Triple(0, soldier, Pos(38, 20)), Triple(1, soldier, edge), Triple(1, soldier, Pos(38, 1)))
        g.placeDown(g.models[1], ScriptedRng(listOf(1, 1) + List(20) { 6 }))
        assertFalse(g.models[1].alive); assertEquals(0, g.deedBy[0]["Back to the Mud"]); assertTrue("Back to the Mud" in g.deeds[0])
    }

    @Test fun `Castle Raider - an enemy on an objective taken out in melee over a Defended Obstacle (p97)`() {
        for ((on, defended) in listOf(true to true, true to false, false to true)) {
            val x = if (on) 14 else 20; val y = if (on) 9 else 13
            val g = game(heights, Triple(0, soldier, Pos(x, y)), Triple(1, soldier, Pos(x + 1, y)), Triple(1, soldier, Pos(38, 1)))
            g.models[1].fortified = defended
            g.strike(); assertFalse(g.models[1].alive)
            assertEquals(on && defended, "Castle Raider" in g.deeds[0], "on an objective $on, defended $defended")
        }
    }

    @Test fun `Down with You - a shot from an objective takes out an enemy on a taller one (p97)`() {
        val low = Pos(16, 11); val high = Pos(20, 15)
        for ((from, to, scored) in listOf(Triple(low, high, true), Triple(high, low, false), Triple(Pos(17, 13), high, false))) {
            val g = game(heights, Triple(0, soldier, from), Triple(1, soldier, to), Triple(1, soldier, Pos(38, 1)))
            g.shoot(); assertFalse(g.models[1].alive)
            assertEquals(scored, "Down with You" in g.deeds[0], "from $from at $to")
        }
    }

    @Test fun `King of the Hill - one model has been on all five objectives (p97)`() {
        val g = game(heights, Triple(0, soldier, Pos(5, 1)), Triple(0, soldier, towers[0]), Triple(1, soldier, Pos(38, 1)))
        for (o in towers.drop(1)) { g.models[0].pos = o; g.visitAll() }
        assertFalse("King of the Hill" in g.deeds[0], "two models between them do not count")
        g.models[1].pos = Pos(5, 3); g.models[0].pos = towers[0]; g.visitAll()
        assertEquals(0, g.deedBy[0]["King of the Hill"]); assertTrue("King of the Hill" in g.deeds[0])
    }

    @Test fun `the deeds of both scenarios are the book's, with its pages (p80, p97)`() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
        assertEquals(listOf("Death From Above", "High Risk, High Reward", "Kill their Leaders", "Linebreaker", "Sharpshooter"), ScenarioBrief.deeds(Scenario.II).map { it.name })
        assertTrue(ScenarioBrief.deeds(Scenario.II).all { it.vp == 1 && it.source == "Rulebook p.80" })
        assertEquals(listOf("Back to the Mud", "Castle Raider", "Death From Above", "Down with You", "King of the Hill"), ScenarioBrief.deeds(Scenario.XI).map { it.name })
        assertTrue(ScenarioBrief.deeds(Scenario.XI).all { it.vp == 1 && it.source == "Rulebook p.97" })
        assertEquals("Rulebook p.93", ScenarioBrief.deeds(Scenario.IX).first { it.name == "Death From Above" }.source)
    }

    private companion object { const val INFILTRATOR = "master-assassin" }
}
