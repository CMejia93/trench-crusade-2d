package tc.engine.sim

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.answerSuggested
import tc.engine.play.net.ScenarioDto
import tc.engine.play.noPause
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-24: the rules of IV Trench Warfare (Rulebook V1.1 p.82-83), one test for each. */
class TrenchWarfareTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val soldier = "azeb-skirmisher"
    private val iv = Scenario.IV
    private val log = ArrayList<String>()

    /** Side 0 attacks from the left. No mines but those of [mine]. */
    private fun game(vararg ms: Triple<Int, String, Pos>, turns: Int = iv.turns): GameState {
        log.clear()
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, iv.board(), models, turns, cache, log, iv)
        g.scene.attacker = 0
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        for (m in models) m.toughUsed = true
        return g
    }
    private fun GameState.mine(at: Pos, live: Boolean) { val k = MineMarker(mines.size + 1, Pt.centreOf(at), 1, 3, 0.0); k.live = live; mines += GameState.Mine(setOf(at), -1, k) }
    private val sixes get() = ScriptedRng(List(400) { 6 })
    private val ones get() = ScriptedRng(List(400) { 1 })
    private val areas get() = iv.board().sectionAreas()
    private fun inside(i: Int, k: Int = 0) = areas[i].sortedWith(compareBy({ it.y }, { it.x })).let { l -> l[l.size / 2 + 2 * k] }
    private val far = Pos(4, 3)
    private fun warbands(a: Int, b: Int) = Warband("A", List(a) { soldier }) to Warband("B", List(b) { soldier })
    private fun fresh(a: Int, b: Int, sc: Scenario = iv) = warbands(a, b).let { (x, y) -> Simulator.newGameUndeployed(data, cache, x, y, aOnLeft = true, scenario = sc, log = log) }

    @Test fun `the table - three Trench sections 8 by 4 inches in the right zone, nothing else in either (p82)`() {
        val b = iv.board()
        assertEquals(3, areas.size)
        for (a in areas) { assertEquals(8, a.maxOf { it.y } - a.minOf { it.y } + 1); assertEquals(4, a.maxOf { it.x } - a.minOf { it.x } + 1); assertTrue(a.all { b.passable(it) && !b.isDifficult(it) && !b.dangerous(it) }) }
        for (x in 0 until b.zoneDepth) for (y in 0 until b.height) assertEquals(null, b.featureAt(Pos(b.fieldLeft + x, y)), "the attacker's zone is bare at $x,$y")
        val right = b.features.filter { f -> f.cells.any { it.x > b.fieldRight - b.zoneDepth } }
        assertTrue(right.all { Maps.isZoneTrench(it) }, right.joinToString { it.name })
        assertNull(iv.misfit(Maps.trenchLine))
        assertEquals(listOf("trench-line"), Maps.all.filter { iv.misfit(it) == null }.map { it.id })
    }

    @Test fun `the side with more models attacks, from the left, whichever side it is (p82)`() {
        for ((a, b, attacker) in listOf(Triple(5, 3, 0), Triple(3, 5, 1))) {
            val g = fresh(a, b); g.settleForce(sixes, { null }, { null })
            assertEquals(attacker, g.scene.attacker); assertEquals(attacker, g.leftSide)
        }
        val g = fresh(4, 4); var asked = -1
        g.settleForce(ScriptedRng(listOf(2, 5)), { s -> { asked = s; 0 } }, { null })
        assertEquals(1, asked, "side B won the roll-off"); assertEquals(1, g.scene.attacker)
    }

    @Test fun `the defender halves its ducats or its models, rounded up, and picks who plays (p82, p15)`() {
        val g = fresh(6, 5); g.scene.attacker = 0
        val card = g.forceCard(1)
        val each = g.cost(g.models.last())
        assertEquals(listOf((5 * each + 1) / 2 to 5, 5 * each to 3), card.halves.map { it.ducats to it.models })
        assertEquals(1, card.suggested, "three models are better than two")
        val ids = card.rows.map { it.id }
        assertFalse(card.fits(card.answer(1, ids.take(4)))); assertFalse(card.fits(card.answer(0, ids.take(3)))); assertFalse(card.fits(card.answer(0, emptyList()))); assertFalse(card.fits(card.answer(1, listOf(0))))
        val h = fresh(6, 5); h.settleForce(sixes, { null }, { s -> assertEquals(1, s); { c -> c.answer(1, ids.takeLast(3)) } })
        assertEquals(ids.takeLast(3), h.models.filter { it.side == 1 && it.alive }.map { it.id }); assertEquals(6, h.livingCount(0))
        assertTrue(h.models.filter { it.benched }.let { l -> l.size == 2 && l.all { it.freed && !it.onTable } })
        assertEquals(0, h.lostForMorale(1), "the models left out are no casualties"); assertEquals(0, h.score(0))
    }

    @Test fun `every template can halve its Force (p82)`() {
        for (t in Templates.all(data)) {
            val w = Rosters.warband(data, t.roster(), t.name)
            val g = Simulator.newGameUndeployed(data, cache, w, w, aOnLeft = true, scenario = iv)
            val card = g.forceCard(1)
            assertTrue(card.fits(card.auto), t.name)
            for ((i, h) in card.halves.withIndex()) assertTrue(card.fits(card.answer(i, h.suggested)), "${t.name} $i")
        }
    }

    @Test fun `a campaign settles the attacker and the Forces, so the game does neither (p51, p82)`() {
        val g = fresh(5, 3, iv.attackedBy(1)); g.settleForce(sixes, { error("not asked") }, { error("not asked") })
        assertEquals(1, g.scene.attacker); assertEquals(1, g.leftSide); assertEquals(3, g.livingCount(1)); assertEquals(5, g.livingCount(0))
        assertEquals(1, ScenarioDto(iv.attackedBy(1)).scenario(iv.board()).rules.force.attacker)
    }

    @Test fun `the defender lays 12 markers within 12 inches of its zone and 6 are live (p82)`() {
        val g = fresh(5, 4); g.scene.attacker = 0
        g.setUpMines(SeededRng(3)) { null }
        val b = g.board; val ks = g.mineMarkers()
        assertEquals(12, ks.size); assertEquals(6, ks.count { it.live }); assertEquals(12, ks.map { it.at }.toSet().size)
        assertTrue(ks.all { it.at.cell.x in b.fieldRight + 1 - b.zoneDepth - 12..b.fieldRight - b.zoneDepth && it.side == 1 })
        assertTrue(log.none { l -> ks.any { it.live && l.contains("mine ${it.number} ") } }, log.toString())
        // a player places two and leaves the rest, then picks one live marker and leaves the rest
        val h = fresh(5, 4); h.scene.attacker = 0; val asked = ArrayList<CellCard>()
        h.setUpMines(SeededRng(3)) { s -> assertEquals(1, s); { c -> asked += c; when (asked.size) { 1, 2 -> c.options[asked.size * 7]; 4 -> c.options[1]; else -> c.stay!! } } }
        assertEquals(5, asked.size); assertEquals(12, h.mineMarkers().size); assertEquals(6, h.mineMarkers().count { it.live }); assertTrue(h.mineMarkers()[1].live)
    }

    // the attacker walks along y 17 from x 12; a marker at 20,17 is within 3" of its base from about x 16 on
    private val start = Pos(16, 17); private val lane = Pos(24, 17)
    private fun GameState.walkOn(rng: Rng) { walk(models[0], movePlan(models[0], Pos(start.x + 5, start.y))!!.cells, rng) }

    @Test fun `a dud is revealed within 3 inches and removed, and the move goes on (p83)`() {
        val g = game(Triple(0, soldier, start), Triple(1, soldier, inside(0))); g.mine(lane, live = false)
        g.walkOn(ones)
        assertEquals(Pos(start.x + 5, start.y), g.models[0].pos, log.toString()); assertTrue(g.mines.isEmpty()); assertEquals(0, g.models[0].blood); assertEquals(0, g.models[0].mineRolls)
    }

    @Test fun `a live mine goes off within 3 inches as a MINED piece does, and the move goes on unless Down or Out (p83, p26)`() {
        val g = game(Triple(0, soldier, start), Triple(1, soldier, inside(0))); g.mine(lane, live = true)
        g.walkOn(ScriptedRng(listOf(1, 1)))
        assertEquals(Pos(start.x + 5, start.y), g.models[0].pos, log.toString()); assertTrue(g.mines.isEmpty()); assertEquals(1, g.models[0].mineRolls); assertTrue(g.models[0].blood >= 1, "SHRAPNEL")
        val h = game(Triple(0, soldier, start), Triple(1, soldier, inside(0))); h.mine(lane, live = true)
        h.walkOn(ScriptedRng(listOf(4, 4)))
        val m = h.models[0]
        assertEquals(Status.DOWN, m.status, log.toString())
        val gap = Geometry.edgeDistance(m.at, h.rad(m), h.mines.isEmpty().let { Pt.centreOf(lane) }, Geometry.radius(MARKER_MM))
        assertTrue(gap <= 3.0 + Geometry.EPS && gap > 1.9, "it stopped as soon as it was within 3 inches: $gap")
    }

    @Test fun `a FLYING model sets one off only where it ends its move in contact, and NEGATE MINED reveals it unharmed (p26, p83)`() {
        val g = game(Triple(0, soldier, start), Triple(1, soldier, inside(0))); g.mine(lane, live = true)
        val m = g.models[0]; m.def = m.def.copy(keywords = m.def.keywords + "FLYING")
        assertTrue(g.minesOnRoute(m, listOf(Pos(22, 17))).isEmpty()); assertEquals(1, g.minesOnRoute(m, listOf(lane)).size)
        val h = game(Triple(0, soldier, start), Triple(1, soldier, inside(0))); h.mine(lane, live = true)
        h.models[0].def = h.models[0].def.let { it.copy(keywords = it.keywords + "NEGATE MINED") }
        h.walkOn(ScriptedRng(emptyList()))
        assertEquals(1, h.mines.size); assertTrue(h.mineMarkers()[0].known); assertEquals(0, h.models[0].mineRolls); assertEquals(Pos(start.x + 5, start.y), h.models[0].pos)
        assertEquals(1, log.count { it.contains("marker") }, "revealed once: $log")
    }

    @Test fun `only the side that laid the mines knows which are live (p82)`() {
        val g = game(Triple(0, soldier, start), Triple(1, soldier, inside(0)))
        g.mine(Pos(24, 5), true); g.mine(Pos(24, 10), false); g.mine(Pos(24, 15), false); g.mine(Pos(24, 25), true)
        assertEquals(listOf(0.5, 0.5, 0.5, 0.5), g.mines.map { g.mineChance(it, 0) }); assertEquals(listOf(1.0, 0.0, 0.0, 1.0), g.mines.map { g.mineChance(it, 1) })
        g.mineMarkers()[0].known = true
        assertEquals(listOf(1.0, 1.0 / 3, 1.0 / 3, 1.0 / 3), g.mines.map { g.mineChance(it, 0) })
        assertTrue(g.minesOnRoute(g.models[1], listOf(Pos(24, 12))).isEmpty(), "the defender walks by its duds")
    }

    @Test fun `the VP of the sections at the end of each Turn (p83)`() {
        for ((who, vp) in listOf(listOf(1) to (0 to 2), listOf(0) to (3 to 0), listOf(0, 1) to (2 to 1))) {
            val ms = who.mapIndexed { k, s -> Triple(s, soldier, inside(1, 2 * k)) } + Triple(0, soldier, far) + Triple(1, soldier, Pos(30, 34))
            val g = game(*ms.toTypedArray()); g.endActivation(); g.endTurn(ones)
            assertEquals(vp, g.vp[0] to g.vp[1], "$who $log")
        }
    }

    @Test fun `APP-242 the forecast of the sections is what the end of the Turn scores, and leads with the side that scores more (p83)`() {
        for (attacker in 0..1) {
            fun side(attacks: Boolean) = if (attacks) attacker else 1 - attacker
            // empty; the attacker alone; the defender alone; both: 2 VP to 1
            for ((who, points, leader) in listOf(Triple(emptyList(), 0 to 0, -1), Triple(listOf(true), 3 to 0, side(true)), Triple(listOf(false), 0 to 2, side(false)), Triple(listOf(true, false), 2 to 1, side(true)))) {
                val ms = listOf(Triple(0, soldier, far), Triple(1, soldier, Pos(30, 34))) + who.mapIndexed { k, a -> Triple(side(a), soldier, inside(1, 2 * k)) }
                val g = game(*ms.toTypedArray()); g.scene.attacker = attacker
                g.models.drop(2).firstOrNull()?.status = Status.DOWN   // a model Down in it counts
                assertEquals(listOf(-1, leader, -1), g.sectionLeaders(), "$who, attacker $attacker")
                assertEquals(points, g.sectionPoints()[1].let { it[attacker] to it[1 - attacker] })
                val forecast = (0..1).map { s -> g.sectionPoints().sumOf { it[s] } }; val before = g.vp.toList()
                g.scoreSections()
                assertEquals(forecast, (0..1).map { g.vp[it] - before[it] })
            }
        }
        val g = game(Triple(0, soldier, inside(0)), Triple(1, soldier, far)); g.scene.attacker = -1
        assertEquals(listOf(-1, -1, -1), g.sectionLeaders(), "before the attacker is settled")
        assertEquals(emptyList<Int>(), GameState(data, Scenario.I.board(), g.models, 4, cache, scenario = Scenario.I).sectionLeaders())
    }

    @Test fun `at the end of Turn 5 the attacker rolls - on 3 or more the game ends after Turn 6 (p83)`() {
        for ((roll, last) in listOf(2 to 5, 3 to 6)) {
            val g = game(Triple(0, soldier, far), Triple(1, soldier, Pos(30, 34)))
            g.endActivation()
            for (t in 1..4) { g.endTurn(ones); g.startTurn(SeededRng(t.toLong())) }
            assertEquals(5, g.turn); assertEquals(5, g.maxTurns)
            g.endTurn(ScriptedRng(listOf(roll) + List(20) { 1 }))
            assertEquals(last, g.maxTurns); assertEquals(last == 5, g.over)
            if (last == 6) { g.startTurn(SeededRng(9)); g.endTurn(sixes); assertTrue(g.over); assertEquals(6, g.maxTurns) }
        }
    }

    @Test fun `the attacker's special deployment stays within 12 inches of its zone (p83)`() {
        val g = fresh(4, 3); g.settleForce(sixes, { null }, { null })
        val m = g.models[0]; m.def = m.def.copy(keywords = m.def.keywords + "INFILTRATOR"); val e = g.models.first { it.side == 1 && it.alive }; e.def = e.def.copy(keywords = e.def.keywords + "INFILTRATOR")
        val b = g.board; val edge = b.fieldLeft + b.zoneDepth
        val xs = Deployment.allowedCells(g, m).map { it.x }
        assertTrue(xs.max() in edge + 10..edge + 12, "${xs.max()} from $edge")
        assertTrue(Deployment.allowedCells(g, e).minOf { it.x } < b.fieldRight - b.zoneDepth - 12, "the defender's is free")
    }

    @Test fun `the Glorious Deeds (p83)`() {
        fun kill(g: GameState, w: tc.engine.data.WeaponDef) { g.resolveAttack(g.models[0], w, g.models[1], sixes) }
        // Good Hunting: Long Range is past half the range
        val gun = "azeb-skirmisher+machine-gun"
        for ((x, done) in listOf(24 to true, 13 to false)) {
            val g = game(Triple(0, gun, Pos(8, 18)), Triple(1, soldier, Pos(x, 18)), Triple(1, soldier, Pos(30, 34)))
            kill(g, g.rangedWeapons(g.models[0]).first()); assertFalse(g.models[1].alive); assertEquals(done, "Good Hunting" in g.deeds[0], "$x $log")
        }
        // Headshot
        val g = game(Triple(0, soldier, start), Triple(1, soldier, Pos(start.x + 1, start.y)), Triple(1, soldier, Pos(30, 34)))
        g.doRetreat(g.models[0], Pos(start.x - 2, start.y), ones); assertEquals(setOf(1), g.act.retreatedFrom)
        g.models[0].status = Status.ACTIVE
        kill(g, g.meleeWeapons(g.models[0]).first()); assertTrue("Headshot" in g.deeds[0], log.toString())
        // Into the Trenches!
        val t = inside(0); val h = game(Triple(0, soldier, Pos(t.x, t.y - 1)), Triple(1, soldier, t), Triple(1, soldier, Pos(30, 34)))
        h.trenchCharge(h.models[0], h.models[1]); kill(h, h.meleeWeapons(h.models[0]).first()); assertTrue("Into the Trenches!" in h.deeds[0], log.toString())
        val h2 = game(Triple(0, soldier, start), Triple(1, soldier, Pos(start.x + 1, start.y)), Triple(1, soldier, Pos(30, 34)))
        h2.trenchCharge(h2.models[0], h2.models[1]); kill(h2, h2.meleeWeapons(h2.models[0]).first()); assertFalse("Into the Trenches!" in h2.deeds[0], "not in a section")
        // Survive to Tell the Tale
        val s = game(Triple(0, soldier, start), Triple(1, soldier, Pos(30, 34))); s.mine(Pos(22, 16), true); s.mine(Pos(22, 18), true)
        s.walkOn(ones); assertEquals(2, s.models[0].mineRolls); assertTrue("Survive to Tell the Tale" in s.deeds[0], log.toString())
    }

    @Test fun `a charge into a section is remembered for Into the Trenches (p83)`() {
        val t = inside(1); val a = t.copy(x = areas[1].minOf { it.x }, y = areas[1].minOf { it.y })
        val g = game(Triple(0, soldier, a), Triple(1, soldier, Pos(t.x, areas[1].maxOf { it.y })), Triple(1, soldier, Pos(30, 34)))
        assertNotNull(g.chargePlan(g.models[0], g.models[1]))
        g.apply(Action.Charge(1), sixes)
        assertEquals(setOf(1), g.scene.trenchCharges[0]?.toSet(), log.toString())
    }

    @Test fun `a whole game between two AIs plays every rule and the same seed gives the same game (p82-83)`() {
        val a = Warband("A", List(8) { soldier }); val b = Warband("B", List(6) { soldier })
        fun play(): List<String> { val l = ArrayList<String>(); val r = Simulator.playOne(data, cache, a, b, 7, log = l, scenario = iv); assertTrue(r.turns in 1..6); return l }
        val l = play(); assertEquals(l, play())
        assertTrue(l.any { "12 mine markers" in it }, l.take(20).toString()); assertTrue(l.any { "Trench section" in it })
    }

    @Test fun `the defender picks its Force and its mines, and the attacker's screen never tells a live one from a dud (p82)`() {
        val (a, b) = warbands(6, 5)
        val s = InteractiveSession(data, a, b, iv, 3L, 0, manualDeploy = false, blessingPrompts = true, seats = setOf(0, 1)).noPause()
        val asked = ArrayList<Pair<String, Int?>>(); val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickForce -> { asked += "force" to s.promptSeat; val h = p.card.halves.indexOfFirst { it.byModels }; s.pickForce(h, p.card.rows.takeLast(3).map { it.id }, s.promptSeat!!) }
                is Prompt.ChooseCell -> { asked += "cell" to s.promptSeat; s.chooseCell(if (asked.size % 2 == 0) p.card.options.last() else p.card.stay!!, s.promptSeat!!) }
                is Prompt.PickModel, is Prompt.GoFirst, is Prompt.GameOver, is Prompt.Failed -> done.countDown()
                else -> s.promptSeat?.let { s.answerSuggested(p, it) }
            }
        }
        s.pace = 0.0; s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "last prompt ${s.prompt::class.simpleName}")
        assertEquals("force", asked.first().first); assertTrue(asked.all { it.second == 1 }, asked.toString())
        val attacker = s.viewFor(0); val defender = s.viewFor(1)
        assertEquals(3, attacker.models.count { !it.mine }); assertEquals(3, defender.models.count { it.mine }); assertEquals(true, attacker.attacking); assertEquals(0, attacker.leftSide)
        assertEquals(12, attacker.markers.size); assertTrue(attacker.markers.all { it.kind == SceneMarkerKind.MINE && it.live == null && it.owner == 1 })
        // APP-242: the sections go to both screens, and a view from before them still reads
        assertEquals(3, attacker.sectionOwners.size); assertEquals(attacker.sectionOwners.map { if (it < 0) it else 1 - it }, defender.sectionOwners)
        val json = kotlinx.serialization.json.Json { allowStructuredMapKeys = true }; val sent = tc.engine.play.ViewState.EMPTY.copy(sectionOwners = listOf(0, 1, -1))
        val text = json.encodeToString(tc.engine.play.ViewState.serializer(), sent)
        assertTrue("sectionOwners" in text); assertEquals(sent, json.decodeFromString(tc.engine.play.ViewState.serializer(), text))
        assertEquals(tc.engine.play.ViewState.EMPTY, json.decodeFromString(tc.engine.play.ViewState.serializer(), json.encodeToString(tc.engine.play.ViewState.serializer(), tc.engine.play.ViewState.EMPTY)))
        assertEquals(6, defender.markers.count { it.live == true }); assertEquals(6, defender.markers.count { it.live == false })
        s.stop()
    }
}
