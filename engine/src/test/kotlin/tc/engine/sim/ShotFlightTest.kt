package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * APP-13 phase 5: a shot at a point reports where it came down, so the screen can follow it (docs/plans/2026-12-12-fps-targeting-view.md).
 * BLAST at a point (Rulebook p.24); SCATTER moves a missed BLAST 7 minus the roll in inches (p.27).
 */
class ShotFlightTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, log: MutableList<String>): Pair<GameState, MutableList<ShotFlight>> {
        val b = Board(30, 12, List(360) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        val flights = ArrayList<ShotFlight>()
        g.flightListener = { flights += it }
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g to flights
    }

    @Test fun `a hit at a point lands on the aimed cell - Rulebook p24`() {
        val (g, f) = game(Triple(0, data.model("feldkaplan+grenade-launcher"), Pos(2, 5)), Triple(1, data.model("azeb-skirmisher"), Pos(12, 5)), log = ArrayList())
        g.apply(Action.Shoot(-1, "grenade-launcher", at = Pos(14, 5)), ScriptedRng(List(4) { 6 } + List(40) { 1 }))
        assertEquals(1, f.size)
        assertEquals(Pos(14, 5), f[0].aimed); assertEquals(Pos(14, 5), f[0].landing)
        assertTrue(!f[0].scattered && f[0].arcing && f[0].shooter == 0)
        assertTrue(1 in f[0].caught, "the Azeb 2\" away is in the blast")
    }

    @Test fun `a miss without SCATTER lands nowhere - Rulebook p24`() {
        val (g, f) = game(Triple(0, data.model("feldkaplan+grenade-launcher"), Pos(2, 5)), Triple(1, data.model("azeb-skirmisher"), Pos(12, 5)), log = ArrayList())
        g.apply(Action.Shoot(-1, "grenade-launcher", at = Pos(14, 5)), ScriptedRng(List(4) { 1 }))
        assertEquals(1, f.size); assertNull(f[0].landing); assertTrue(f[0].caught.isEmpty())
    }

    @Test fun `a SCATTER miss lands on the cell the log names - Rulebook p27`() {
        val log = ArrayList<String>()
        val (g, f) = game(Triple(0, data.model("brazen-bull+murad-bombard"), Pos(2, 5)), Triple(1, data.model("janissary"), Pos(14, 5)), Triple(1, data.model("janissary"), Pos(20, 8)), log = log)
        g.apply(Action.Shoot(-1, "murad-bombard", at = Pos(16, 5)), ScriptedRng(List(4) { 1 } + List(40) { 1 }))
        assertEquals(1, f.size, log.joinToString("\n"))
        val line = log.first { "scatters" in it }
        val (x, y) = Regex("to (\\d+),(\\d+)").find(line)!!.destructured
        assertEquals(Pos(x.toInt(), y.toInt()), f[0].landing)
        assertTrue(f[0].scattered); assertEquals(Pos(16, 5), f[0].aimed)
    }

    @Test fun `APP-42 - the attack's picture lands where the scattered BLAST did, at a model or at a point - Rulebook p27`() {
        for (point in listOf(false, true)) {
            val log = ArrayList<String>()
            val (g, f) = game(Triple(0, data.model("brazen-bull+murad-bombard"), Pos(2, 5)), Triple(1, data.model("janissary"), Pos(14, 5)), Triple(1, data.model("janissary"), Pos(20, 8)), log = log)
            val strikes = ArrayList<Motion.Strike>()
            g.motion = { if (it is Motion.Strike) strikes += it }
            g.apply(if (point) Action.Shoot(-1, "murad-bombard", at = Pos(16, 5)) else Action.Shoot(1, "murad-bombard"), ScriptedRng(List(4) { 1 } + List(40) { 1 }))
            assertEquals(1, f.size, log.joinToString("\n"))
            assertTrue(f[0].scattered)
            // a point has no target to miss, so only the models caught play there; at a model the miss itself plays
            if (!point) { assertEquals("MISS", strikes.first().result); assertEquals(1, strikes.first().target) }
            for (s in strikes) assertEquals(f[0].landing, s.landedAt, "${s.result}")
        }
    }

    @Test fun `APP-42 - a plain hit or miss on a model names no landing cell`() {
        for (dice in listOf(6, 1)) {
            val (g, _) = game(Triple(0, data.model("feldkaplan+grenade-launcher"), Pos(2, 5)), Triple(1, data.model("azeb-skirmisher"), Pos(12, 5)), log = ArrayList())
            val strikes = ArrayList<Motion.Strike>()
            g.motion = { if (it is Motion.Strike) strikes += it }
            g.apply(Action.Shoot(1, "grenade-launcher"), ScriptedRng(List(4) { dice } + List(40) { 1 }))
            assertTrue(strikes.isNotEmpty()); assertTrue(strikes.all { it.landedAt == null })
        }
    }
}
