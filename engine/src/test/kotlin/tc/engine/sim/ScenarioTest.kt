package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScenarioTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val a = Warband("A", listOf("yuzbasi", "janissary", "janissary"))
    private val b = Warband("B", listOf("brazen-bull", "azeb-skirmisher", "azeb-flamer"))

    private fun play(sc: Scenario, i: Int): GameState {
        val rng = SeededRng(77L * 1_000_003 + i)
        val g = Simulator.newGame(data, cache, a, b, i % 2 == 0, rng, scenario = sc)
        Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
        return g
    }

    private fun gameWith(sc: Scenario, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, sc.board(), models, sc.turns, cache, scenario = sc)
    }

    @Test
    fun `scenario I objectives sit on passable cells and are symmetric on a table made of twins`() {
        for (l in listOf(Places.crossroads, Places.villa)) Scenario.I.withMap(l).let { sc -> assertEquals(5, sc.objectives.size); for (o in sc.objectives) assertTrue(sc.board().passable(o), "${l.id}: objective $o") }
        val sc = Scenario.I.withMap(Maps.generated.first()); val b = sc.board()
        for (o in sc.objectives) {
            assertTrue(b.passable(o), "objective $o")
            val mirror = Pos(b.width - 1 - o.x, b.height - 1 - o.y)
            // SCENARIOS-5: the Midpoint of the even 36" table is a cell corner, so its marker stands on the cell just past it, a diagonal step from its mirror
            val midpoint = o == Pos(b.width / 2, b.height / 2)
            assertTrue(mirror in sc.objectives || (midpoint && mirror == Pos(o.x - 1, o.y - 1)), "no mirror for $o")
        }
        assertEquals(5, Scenario.I.objectives.size)
    }

    @Test
    fun `on a table with bare objective points control is by strict majority of models in the 3x3 cells round the marker`() {
        val legacy = Scenario.I.withMap(MapLayout("bare", "Bare", 36, 36, emptyList()))   // SCENARIOS-7 P3: a table loaded from a file, bare points
        val o = legacy.objectives[0]
        val g = gameWith(
            legacy,
            Triple(0, "janissary", Pos(o.x, o.y)), Triple(0, "janissary", Pos(o.x + 1, o.y)),
            Triple(1, "azeb-skirmisher", Pos(o.x - 1, o.y)), Triple(1, "azeb-skirmisher", Pos(o.x + 5, o.y)),
        )
        assertEquals(0, g.objectiveController(o))            // 2 vs 1 inside the piece
        g.models[3].pos = Pos(o.x, o.y + 1)                  // 2 vs 2: tie
        assertEquals(-1, g.objectiveController(o))
        g.models[0].pos = Pos(o.x + 4, o.y)                  // 1 vs 2
        assertEquals(1, g.objectiveController(o))
        g.models[1].pos = Pos(o.x + 2, o.y)                  // just outside the footprint: 0 vs 2
        assertEquals(1, g.objectiveController(o))
        g.models[2].pos = Pos(o.x + 5, o.y); g.models[3].pos = Pos(o.x + 6, o.y)
        assertEquals(-1, g.objectiveController(o))           // empty piece
    }

    @Test
    fun `scenario I scores 2 VP per held objective at the end of each turn`() {
        val os = Scenario.I.objectives
        val g = gameWith(
            Scenario.I,
            Triple(0, "janissary", os[0]), Triple(0, "janissary", os[1]),
            Triple(1, "azeb-skirmisher", os[2]), Triple(1, "azeb-skirmisher", Pos(1, 1)),
        )
        g.startTurn(SeededRng(1))
        g.endTurn(SeededRng(1))
        assertEquals(4, g.vp[0]); assertEquals(2, g.vp[1])
        g.startTurn(SeededRng(1)); g.endTurn(SeededRng(1))
        assertEquals(8, g.vp[0]); assertEquals(4, g.vp[1])
    }

    @Test
    fun `APP-242 the leader of an objective in I is the side that would score it, and a tie or an empty piece has none (p79)`() {
        val os = Scenario.I.objectives
        val area = Scenario.I.board().objectiveArea(os[1]).filter { Scenario.I.board().passable(it) }
        val g = gameWith(
            Scenario.I,
            Triple(0, "janissary", os[0]), Triple(0, "janissary", area.first()),
            Triple(1, "azeb-skirmisher", area.last()), Triple(1, "azeb-skirmisher", os[2]),
        )
        assertEquals(listOf(0, -1, 1, -1, -1), os.map { g.objectiveLeader(it) })
        assertEquals(listOf(2, 0), g.objectivePoints(os[0]).toList()); assertEquals(listOf(0, 0), g.objectivePoints(os[1]).toList())
        g.models[3].status = Status.OUT
        assertEquals(-1, g.objectiveLeader(os[2]), "its only model is Out of Action")
    }

    @Test
    fun `APP-242 the forecast in I is what the end of the Turn scores (p79)`() {
        val os = Scenario.I.objectives
        val g = gameWith(
            Scenario.I,
            Triple(0, "janissary", os[0]), Triple(0, "janissary", os[1]),
            Triple(1, "azeb-skirmisher", os[2]), Triple(1, "azeb-skirmisher", Pos(1, 1)),
        )
        g.startTurn(SeededRng(1))
        val forecast = (0..1).map { s -> os.sumOf { g.objectivePoints(it)[s] } }; val before = g.vp.toList()
        g.endTurn(SeededRng(1))
        assertEquals(listOf(4, 2), forecast); assertEquals(forecast, (0..1).map { g.vp[it] - before[it] })
    }

    @Test
    fun `scenario lengths and morale rules match the rulebook`() {
        assertEquals(4, Scenario.I.turns); assertEquals(4, Scenario.IX.turns); assertEquals(5, Scenario.XII.turns)
        assertEquals(5, Scenario.II.turns); assertEquals(5, Scenario.XI.turns)   // SCENARIOS-22, p.80 and p.97
        assertTrue(Scenario.II.morale && Scenario.XI.morale)
        assertTrue(Scenario.I.morale && Scenario.IX.morale); assertFalse(Scenario.XII.morale)
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `scenario XII never ends by fleeing, scores per enemy taken and the side with more VP wins`() {
        repeat(150) { i ->
            val g = play(Scenario.XII, i)
            assertFalse(g.endReason.contains("flees"), g.endReason)
            assertTrue(g.turn <= 5)
            for (s in 0..1) {
                val expected = g.models.filter { it.side != s && !it.alive }.sumOf { (g.cost(it) + 9) / 10 }
                assertEquals(expected, g.vp[s], "side $s game $i")
            }
            assertEquals(emptyList(), g.invariantViolations())
            if (!g.endReason.contains("eliminated")) {
                val expected = if (g.vp[0] > g.vp[1]) 0 else if (g.vp[1] > g.vp[0]) 1 else -1
                assertEquals(expected, g.winner, "game $i ${g.endReason}")
            }
        }
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `scenario IX scores only its deeds, at the end of the game`() {
        var sawDeed = false
        repeat(200) { i ->
            val g = play(Scenario.IX, i)
            assertTrue(g.turn <= 4)
            for (s in 0..1) {
                assertTrue(g.deeds[s].keys.all { it in Scenario.IX.deedVp })
                if (g.endReason.startsWith("turn limit")) assertEquals(g.deeds[s].keys.sumOf { Scenario.IX.deedVp.getValue(it) }, g.vp[s])
                else assertEquals(0, g.vp[s])     // an immediate win does not score
                if (g.deeds[s].isNotEmpty()) sawDeed = true
            }
        }
        assertTrue(sawDeed, "no Glorious Deed was ever completed in 200 games")
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `scenario I games respect length and objective VP accounting, and a deed is only awarded once per warband`() {
        repeat(150) { i ->
            val g = play(Scenario.I, i)
            assertTrue(g.turn <= 4)
            for (s in 0..1) assertTrue(g.vp[s] >= 0)
            assertEquals(emptyList(), g.invariantViolations())
            assertTrue(g.deeds.all { m -> m.keys.all { it in Scenario.I.deedVp } })
            for (s in 0..1) assertEquals(g.deeds[s].keys.size, g.deeds[s].keys.toSet().size)
        }
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `whole games of II, III, IV, VI, VII and XI keep to their length, score their objectives and deeds, and stay fair in a mirror match`() {
        for (sc in listOf(Scenario.II, Scenario.III, Scenario.IV, Scenario.VI, Scenario.VII, Scenario.XI)) {
            var held = 0; val seen = HashSet<String>()
            repeat(60) { i ->
                val g = play(sc, i)
                assertTrue(g.turn <= (if (sc == Scenario.IV) 6 else 5)); assertEquals(emptyList(), g.invariantViolations())
                for (s in 0..1) { assertTrue(g.deeds[s].keys.all { it in sc.deedVp }); seen += g.deeds[s].keys }
                held += g.vp.sum()
            }
            println("SCENARIOS-22 ${sc.id}: ${held / 60.0} VP a game, deeds $seen")
            assertTrue(held > 60, "${sc.id}: $held VP in 60 games"); assertTrue(seen.isNotEmpty(), sc.id)
            val r = Simulator.runBatch(data, a, a, 200, seed = 4, cache = cache, scenario = sc)
            println("SCENARIOS-22 ${sc.id} mirror: ${r.winRate(0)} to ${r.winRate(1)}, VP ${r.avgVp.toList()}")
            assertTrue(kotlin.math.abs(r.winRate(0) - r.winRate(1)) < 0.18, "${sc.id}: ${r.winRate(0)} vs ${r.winRate(1)}")
        }
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `objective AI takes objectives in scenario I`() {
        val r = Simulator.runBatch(data, a, a, 300, seed = 4, cache = cache, scenario = Scenario.I)
        // a mirror match must stay fair under objective play
        assertTrue(kotlin.math.abs(r.winRate(0) - r.winRate(1)) < 0.15, "${r.winRate(0)} vs ${r.winRate(1)}")
        assertTrue(r.avgVp[0] + r.avgVp[1] > 2.0, "objectives never scored: ${r.avgVp.toList()}")
    }

    @Test
    fun `batch format names the scenario`() {
        val r = Simulator.runBatch(data, a, b, 20, seed = 2, cache = cache, scenario = Scenario.IX)
        assertTrue(r.format().contains("Fields of Glory"))
    }

    @Test
    fun `every scenario table takes its cover from terrain pieces and lines face the deployment zones`() {
        // Rulebook p.19: cover is a terrain piece at least 1/2" high that the model touches; no scenario table has a cover marker on bare ground,
        // and its lines of sandbags, hedges and walls run north-south, towards the deployment zones at the left and right edges
        for (sc in Scenario.all) {
            val l = Maps.byId(sc.mapId!!)!!
            val r = MapValidator.validate(l)
            assertTrue(r.checks.first { it.id == "cover-from-pieces" }.passed, "${sc.id}: ${r.summary()}")
            assertTrue(r.checks.first { it.id == "lines-face-zones" }.passed, "${sc.id}: ${r.summary()}")
        }
    }
}
