package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeploymentTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun fresh(a: List<String>, b: List<String>, sc: Scenario = Scenario.SKIRMISH, aLeft: Boolean = true) =
        Simulator.newGameUndeployed(data, cache, Warband("a", a), Warband("b", b), aLeft, sc, ArrayList())

    private class Cap { val bytes = ByteArrayOutputStream(); val ps = PrintStream(bytes, true, "UTF-8"); override fun toString() = bytes.toString("UTF-8") }

    @Test
    fun `zones are the six outer columns on each side and exclude hazards`() {
        // SCENARIOS-5 (Rulebook p.79, p.93, p.98): 6" zones on the 36" table; terrain may stand in them, so not every cell is free
        for (sc in listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII)) {
            val g = fresh(listOf("janissary"), listOf("azeb-skirmisher"), sc)
            val left = Deployment.zoneCells(g, 0); val right = Deployment.zoneCells(g, 1)
            // SCENARIOS-11: inside the rim, 2" wide (SCENARIOS-14)
            assertTrue(left.all { it.x in 2..7 } && right.all { it.x in g.board.fieldRight - 5..g.board.fieldRight }, sc.id)
            assertTrue(left.size * 2 >= 6 * g.board.height, "${sc.id}: ${left.size} free cells")
            assertTrue(left.none { g.board.at(it) == Terrain.WALL || g.board.at(it) == Terrain.DANGEROUS })
        }
        val g = fresh(listOf("janissary"), listOf("azeb-skirmisher"), aLeft = false)
        assertTrue(Deployment.zoneCells(g, 0).all { it.x in g.board.fieldRight - 5..g.board.fieldRight })
    }

    @Test
    fun `the side with more models deploys first and a tie is rolled`() {
        assertEquals(0, Deployment.firstSide(fresh(listOf("janissary", "janissary"), listOf("azeb-skirmisher")), SeededRng(1)))
        assertEquals(1, Deployment.firstSide(fresh(listOf("janissary"), listOf("azeb-skirmisher", "azeb-flamer")), SeededRng(1)))
        val tie = fresh(listOf("janissary"), listOf("azeb-skirmisher"))
        assertEquals(0, Deployment.firstSide(tie, ScriptedRng(listOf(6, 1))))
        assertEquals(1, Deployment.firstSide(tie, ScriptedRng(listOf(1, 6))))
        assertEquals(1, Deployment.firstSide(tie, ScriptedRng(listOf(3, 3, 2, 5))), "equal rolls are re-rolled")
    }

    @Test
    fun `placements alternate, stay in the zone and never overlap`() {
        val g = fresh(listOf("yuzbasi", "janissary", "janissary"), listOf("brazen-bull", "azeb-skirmisher"))
        val order = Deployment.run(g, SeededRng(5), humanSide = null) { error("no human") }
        assertTrue(order[0].startsWith("Side A deploys first"))
        assertTrue(g.models.all { it.pos.x in 2..7 || it.pos.x in g.board.fieldRight - 5..g.board.fieldRight }, "${g.models.map { it.pos }}")   // SCENARIOS-11: inside the rim
        assertEquals(g.models.size, g.models.map { it.pos }.toSet().size)
        assertEquals(emptyList(), g.invariantViolations())
        // A B A B A: the side with fewer models runs out and the other finishes
        val sides = order.drop(1).map { line -> g.models.first { line.startsWith(g.name(it)) }.side }
        assertEquals(listOf(0, 1, 0, 1, 0), sides)
    }

    @Test
    fun `the AI puts shooters at the back and fighters at the front`() {
        val shooter = data.models.values.first { (it.ranged ?: -9) > (it.melee ?: -9) }.id
        val fighter = data.models.values.first { (it.melee ?: -9) > (it.ranged ?: -9) }.id
        var backS = 0.0; var backF = 0.0
        repeat(40) { i ->
            val g = fresh(listOf(shooter, fighter), listOf("azeb-skirmisher"))
            val rng = SeededRng(i.toLong())
            backS += Deployment.aiChoose(g, g.models[0], rng).x
            backF += Deployment.aiChoose(g, g.models[1], rng).x
        }
        assertTrue(backF / 40 > backS / 40 + 0.5, "fighters ${backF / 40} shooters ${backS / 40}")
    }

    private fun humanGame(script: List<String>, cap: Cap): Pair<GameState, List<String>> {
        val g = fresh(listOf("janissary", "azeb-skirmisher", "azeb-flamer"), listOf("yuzbasi"))
        val q = ArrayDeque(script)
        val t = TerminalPlayer(0, LineSource { if (q.isEmpty()) "auto" else q.removeFirst() }, cap.ps)
        val order = Deployment.run(g, SeededRng(2), humanSide = 0) { t.pickDeployment(g, it) }
        return g to order
    }

    @Test
    fun `a human places models by number and the engine enforces the zone`() {
        val cap = Cap()
        val (g, _) = humanGame(listOf("", "zzz", "help", "map", "d 9 1 1", "d 1 x y", "d 1 10 5", "d 1 3 1", "d 2 3 1", "d 2 4 2", "d 3 2 0"), cap)
        val text = cap.toString()
        assertTrue(text.contains("Unknown command") && text.contains("not free") && text.contains("Pick one of the models") && text.contains("Give a column"))
        assertEquals(Pos(3, 1), g.models[0].pos)    // the refused second placement on 3,1 did not move anyone
        assertEquals(Pos(4, 2), g.models[1].pos)
        assertEquals(Pos(2, 0), g.models[2].pos)   // SCENARIOS-11: the battlefield's corner, inside the rim
        assertTrue(g.models.all { it.pos.x >= 0 })
    }

    @Test
    fun `auto lets the AI place the rest of your warband`() {
        val cap = Cap()
        val (g, order) = humanGame(listOf("d 1 3 1", "auto"), cap)
        assertEquals(Pos(3, 1), g.models[0].pos)
        assertTrue(g.models.filter { it.side == 0 }.all { it.pos.x in 2..7 }, "${g.models.map { it.pos }}")   // SCENARIOS-11: inside the rim
        assertEquals(4, order.size - 1)
    }

    @Test
    fun `quitting during deployment leaves the game`() {
        val out = Cap()
        val g = PlayCli.play(Warband("You", listOf("janissary", "azeb-skirmisher")), Warband("AI", listOf("yuzbasi")), Scenario.I, 4, 0, Personality.BALANCED,
            LineSource { "quit" }, out.ps, data)
        assertTrue(out.toString().contains("Game abandoned.") && !g.over)
    }

    @Test
    fun `random deployment option still plays a whole game`() {
        val out = Cap()
        val g = PlayCli.play(Warband("You", listOf("janissary")), Warband("AI", listOf("azeb-skirmisher")), Scenario.XII, 4, 0, Personality.BALANCED,
            LineSource { "e" }.let { src -> var d = 0; LineSource { if (out.toString().takeLast(20).endsWith("model> ")) { d = d % 9 + 1; d.toString() } else src.read() } },
            out.ps, data, manualDeploy = false)
        assertTrue(g.over)
    }
}
