package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * SIM-23, Time Slip (Sultanate of the Iron Wall p.13): "If the failed attack has the SCATTER Keyword, redeploy the Sultanate Assassin after the attack
 * scatters, but before determining who is hit by the blast." SCATTER moves a missed BLAST 7 minus the roll in inches (Rulebook p.27).
 */
class TimeSlipScatterTest {
    private val data = TestShared.data
    private val start = Pos(16, 8)

    private class Played(val g: GameState, val log: List<String>, val motions: List<Motion>, val flights: List<ShotFlight>)

    /** Side 0's model 0 shoots the Assassin (model 1) and every die shows [die]. */
    private fun shoot(shooter: ModelDef, weapon: String, die: Int = 1, cells: List<Terrain> = List(40 * 17) { Terrain.OPEN }, at: Pos = Pos(2, 8)): Played {
        val log = ArrayList<String>(); val motions = ArrayList<Motion>(); val flights = ArrayList<ShotFlight>()
        val models = listOf(ModelState(0, 0, 0, shooter, at), ModelState(1, 1, 0, data.model("sultanate-assassin"), start))
        val g = GameState(data, Board(40, 17, cells, null), models, 5, TestShared.cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.motion = { motions += it }; g.flightListener = { flights += it }
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        g.apply(Action.Shoot(1, weapon), ScriptedRng(List(60) { die }))
        return Played(g, log, motions, flights)
    }

    private val bombard get() = data.model("brazen-bull+murad-bombard")

    @Test
    fun `the blast scatters from where the Assassin stood, then it slips - Sultanate p13`() {
        val p = shoot(bombard, "murad-bombard")
        val text = p.log.joinToString("\n")
        val scatter = p.log.indexOfFirst { "scatters" in it }; val slip = p.log.indexOfFirst { "Time Slip" in it }
        assertTrue(scatter in 0 until slip, text)
        val (inches, x, y) = Regex("scatters (\\d+)\" to (\\d+),(\\d+)").find(p.log[scatter])!!.destructured
        val landing = Pos(x.toInt(), y.toInt())
        assertEquals(inches.toInt(), cheb(start, landing), text)
        assertEquals(start, p.flights.single().aimed)
        assertEquals(landing, p.flights.single().landing)
        // the picture: the shell comes down on the real landing point, then the portal
        val miss = p.motions.indexOfFirst { it is Motion.Strike && it.result == "MISS" }
        assertEquals(landing, (p.motions[miss] as Motion.Strike).landedAt)
        assertTrue(p.motions.indexOfFirst { it is Motion.Special && it.label == "Time Slip" } > miss)
        assertEquals(-1, p.g.pendingSlip)
    }

    @Test
    fun `the Assassin slips out of the blast when it can and is not hit - Sultanate p13`() {
        val p = shoot(bombard, "murad-bombard")
        val m = p.g.models[1]; val landing = assertNotNull(p.flights.single().landing)
        assertTrue(m.pos != start && cheb(m.pos, start) <= 6, "${m.pos}")
        assertTrue(p.g.toPoint(m, landing) > 3.0, "${m.pos} is inside the blast at $landing")
        assertTrue(p.flights.single().caught.isEmpty())
        assertEquals(Status.ACTIVE, m.status)
    }

    @Test
    fun `an Assassin whose only free cells are in the blast is hit where it now stands - Sultanate p13`() {
        // the Assassin stands on the only safe ground, 3" x 3"; all 3s move the shot 7 - 6 = 1", so every cell it can slip to is in the 3" blast
        val cells = List(40 * 17) { i -> if (cheb(Pos(i % 40, i / 40), start) <= 1) Terrain.OPEN else Terrain.DANGEROUS }
        val p = shoot(bombard, "murad-bombard", die = 3, cells = cells)
        val text = p.log.joinToString("\n"); val m = p.g.models[1]
        assertTrue("scatters 1\"" in text, text)
        assertTrue(m.pos != start && cheb(m.pos, start) == 1, "${m.pos}\n$text")
        assertEquals(listOf(1), p.flights.single().caught, text)
        assertTrue(m.status != Status.ACTIVE, text)
    }

    private fun landingsOn(cells: List<Terrain>): List<ScatterLanding> {
        val models = listOf(ModelState(0, 0, 0, bombard, Pos(2, 8)), ModelState(1, 1, 0, data.model("sultanate-assassin"), start))
        val g = GameState(data, Board(40, 17, cells, null), models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        val w = data.weapon("murad-bombard")
        return g.scatterLandings(models[0], w, assertNotNull(g.weaponArea(models[0], w, models[1])))
    }

    @Test
    fun `the preview leaves out an Assassin that will slip clear of the blast - Sultanate p13`() {
        val landings = landingsOn(List(40 * 17) { Terrain.OPEN })
        assertTrue(landings.isNotEmpty())
        assertTrue(landings.none { l -> l.hit.any { it.id == 1 } }, "$landings")
    }

    @Test
    fun `the preview keeps an Assassin with no free cell outside the blast - Sultanate p13`() {
        // safe ground 3" x 3": every cell it can slip to is within 3" of a shot that moves 1" to 2"
        val cells = List(40 * 17) { i -> if (cheb(Pos(i % 40, i / 40), start) <= 1) Terrain.OPEN else Terrain.DANGEROUS }
        val near = landingsOn(cells).filter { it.dist == 1 && it.at != null }
        assertTrue(near.isNotEmpty() && near.all { l -> l.hit.any { it.id == 1 } }, "$near")
    }

    @Test
    fun `a miss without SCATTER still slips at once - Sultanate p13`() {
        val p = shoot(data.model("feldkaplan+grenade-launcher"), "grenade-launcher")
        assertTrue(p.log.any { "Time Slip" in it }, p.log.joinToString("\n"))
        assertTrue(p.log.none { "scatters" in it })
        assertNull(p.motions.filterIsInstance<Motion.Strike>().single().landedAt)
        assertTrue(p.g.models[1].pos != start)
    }

    @Test
    fun `a missed free strike still ends the Assassin's retreat - Sultanate p13`() {
        val log = ArrayList<String>()
        val models = listOf(ModelState(0, 0, 0, data.model("sultanate-assassin"), start), ModelState(1, 1, 0, data.model("janissary"), Pos(17, 8)))
        val g = GameState(data, Board(40, 17, List(40 * 17) { Terrain.OPEN }, null), models, 5, TestShared.cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        g.apply(g.legalActions().first { it is Action.Retreat }, ScriptedRng(List(40) { 1 }))
        val text = log.joinToString("\n")
        assertTrue("Time Slip" in text && "the retreat ends after the Time Slip" in text, text)
    }
}
