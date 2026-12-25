package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-13 (docs/plans/2026-12-17-move-13-climb-room-for-the-base.md; Christian, 2026-12-17). Rulebook p.15, Model Placement: a model may stand with part
 * of its base in the air only if more than half of it is on the battlefield or terrain. Rulebook p.19, Climbing: the model must have enough movement to
 * clear the entire surface (it cannot finish halfway up), takes a Risky Success Roll on reaching it, and the movement to place it on top is free.
 * Decided: a climb is only allowed where the base will end with more than half on the new surface; thin walls and obstacles are climbed over (one
 * Risky roll, the height up plus the thickness, the way down never counted, no Fall) when the move ends on a legal surface beyond; refused climbs are
 * shown with the reason.
 */
class ClimbRoomTest {
    private val data = TestShared.data
    private val w = 16; private val h = 9
    private val start = Pos(4, 4)

    /** Ground on columns 0-5, a ledge `high`" up and `width` cells wide from column 6, then a 12" wall. */
    private fun ledge(width: Int, high: Int = 3) =
        Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> val x = i % w; if (x < 6) 0 else if (x < 6 + width) high else 12 })

    /** A stone wall (not stood on, MOVE-3) `thick` cells thick from column 6 and `high`" high, ground beyond it; `beyond` raises the ground past it. */
    private fun wall(thick: Int, high: Int, beyond: Int = 0): Board {
        val piece = { i: Int -> i % w in 6 until 6 + thick }
        return Board(w, h, List(w * h) { i -> if (piece(i)) Terrain.BLOCKER else Terrain.OPEN },
            List(w * h) { i -> if (i % w >= 6 + thick) beyond else 0 },
            obstacles = List(w * h) { i -> if (piece(i)) high else 0 },
            looks = List(w * h) { i -> if (piece(i)) Look.STONE_WALL else Look.NONE })
    }

    private fun game(b: Board, id: String = "janissary", at: Pos = start): GameState {
        val m = ModelState(0, 0, 0, data.model(id), at)
        return GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(m) }
    }

    /**
     * MOVE-22: a 40mm base centred just inside the ledge's edge has a little more than half of itself on it (Rulebook p.15). It was taken there on a ledge
     * facing right and refused on one facing left; now both sides of the table are played alike.
     */
    @Test fun `p15 p19 bases up to 40mm climb onto a 1in ledge from either side, a 60mm base is refused for want of room`() {
        for (turned in listOf(false, true)) {
            fun at(p: Pos) = if (turned) Pos(w - 1 - p.x, h - 1 - p.y) else p
            val b = ledge(1).let { l -> if (turned) Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> l.heightAt(at(Pos(i % w, i / w))) }) else l }
            for (id in listOf("azeb-skirmisher", "janissary", "hell-knight")) {
                val g = game(b, id, at(start)); val m = g.models[0]
                assertTrue(at(Pos(6, 4)) in g.moveCellsH(m, 600), "$id (${m.def.baseMm}mm, turned $turned): more than half its base on a 1\" ledge")
                val spot = g.ptOf(m, at(Pos(6, 4)))
                assertTrue(Geometry.fractionIn(spot, g.rad(m)) { b.heightAt(it) == 3 } > 0.5, "$id at $spot")
            }
            val g = game(b, "brazen-bull", at(start)); val m = g.models[0]
            assertFalse(at(Pos(6, 4)) in g.moveCellsH(m, 600), "${m.def.baseMm}mm, turned $turned: a 1\" ledge is too narrow")
            assertNull(g.movePlanH(m, at(Pos(6, 4)), budget = 600), "no route stops partway up")
            assertEquals(ClimbBlock.ROOM, g.blockedClimbsH(m, 600)[at(Pos(6, 4))], "shown as refused, no room for the base")
        }
    }

    @Test fun `p15 a ledge wide enough takes the bigger bases`() {
        for (id in listOf("hell-knight", "brazen-bull")) {
            val g = game(ledge(2), id); val m = g.models[0]
            assertTrue(Pos(6, 4) in g.moveCellsH(m, 600), id)
            assertNull(g.blockedClimbsH(m, 600)[Pos(6, 4)], id)
        }
    }

    @Test fun `p19 a climb without the movement to finish it is refused and says so`() {
        val g = game(ledge(2, high = 4)); val m = g.models[0]
        // 1" to the foot of the ledge, then 4" up: 5" in all
        assertFalse(Pos(6, 4) in g.moveCellsH(m, 499))
        assertEquals(ClimbBlock.MOVEMENT, g.blockedClimbsH(m, 499)[Pos(6, 4)])
        assertTrue(Pos(6, 4) in g.moveCellsH(m, 500))
        assertNull(g.blockedClimbsH(m, 500)[Pos(6, 4)], "a reachable cell is not marked")
        assertTrue(g.blockedClimbsH(m, 600).keys.none { it.x < 6 }, "only climbs are marked, never level ground out of reach")
    }

    @Test fun `p19 a thin wall is climbed over in one step, height up plus thickness`() {
        for (thick in 1..2) for (high in 2..3) {
            val g = game(wall(thick, high)); val m = g.models[0]
            val beyond = Pos(6 + thick, 4)
            val plan = assertNotNull(g.movePlanH(m, beyond, budget = 900), "$thick thick, $high\" high")
            assertEquals(listOf(Pos(5, 4), beyond), plan.cells, "over the top in one step")
            // 1" to the wall, then its height up and its thickness; the way down is not counted
            assertEquals(100 + high * 100 + thick * 100, plan.len, "$thick thick, $high\" high")
            assertEquals(1, g.planHazards(m, plan).size, "one Risky roll, no Fall")
            assertEquals(listOf("RISKY CLIMB"), g.routeTests(m, plan, dash = false).map { it.first })
            assertFalse(Pos(6, 4) in g.moveCellsH(m, 900), "no stopping on top of the wall")
            assertTrue(g.blockedClimbsH(m, 900).isEmpty(), "a wall is not a surface to stand on: nothing to mark")
        }
    }

    @Test fun `p19 climbing over takes one Risky roll and no Fall on the far side`() {
        val g = game(wall(1, 3)); val m = g.models[0]; g.multiStepSide = 0
        g.applyAction(Action.Move(Pos(7, 4)), ScriptedRng(listOf(6, 6)))   // the climb's roll only: a Fall would need more dice
        assertEquals(Pos(7, 4), m.pos)
        assertEquals(Status.ACTIVE, m.status)
    }

    @Test fun `p19 a failed climb over ends the Activation where the climb started`() {
        val g = game(wall(1, 3)); val m = g.models[0]
        g.applyAction(Action.Move(Pos(7, 4)), ScriptedRng(listOf(1, 1)))
        assertEquals(Pos(5, 4), m.pos, "at the foot of the wall")
        assertTrue(g.active == null || g.active !== m || !g.act.moveOpen, "the Activation is over")
    }

    @Test fun `p19 only thin pieces are climbed over, and only to a surface the base can stand on`() {
        val g3 = game(wall(3, 2)); val m3 = g3.models[0]
        assertTrue((6..8).none { Pos(it, 4) in g3.moveCellsH(m3, 900) } && Pos(9, 4) !in g3.moveCellsH(m3, 900), "three cells thick is not thin")
        // a wall against a 12" face: nowhere to come down
        val gb = game(wall(1, 2, beyond = 12)); val mb = gb.models[0]
        assertTrue(gb.moveCellsH(mb, 900).none { it.x >= 6 }, "no legal surface beyond")
    }

    @Test fun `p19 a 60mm base climbs over a thin wall to where it fits beyond`() {
        val g = game(wall(1, 3), "brazen-bull"); val m = g.models[0]
        val cells = g.moveCellsH(m, 900)
        val landing = assertNotNull(cells.filter { it.x > 6 && it.y == 4 }.minByOrNull { it.x }, "it gets over")
        assertTrue(g.fits(landing, m))
        assertEquals(1, g.planHazards(m, g.movePlanH(m, landing, budget = 900)!!).size, "one Risky roll")
    }
}
