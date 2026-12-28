package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.FxPose
import tc.engine.play.TableSprites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MOVE-6 (docs/plans/2026-12-15-move-6-60mm-standing-height.md). Rulebook V1.1 p.15, Model Placement: a model may stand where "more than half of the
 * model's base is on the battlefield or in terrain". A 60mm base over half on a level stands on that level even where its centre is over a lower cell:
 * the notch of an L of three cells, which is too narrow for it at the lower height.
 */
class LargeBaseLevelTest {
    private val data = TestShared.data
    private val w = 16; private val h = 10
    private val floor = setOf(Pos(1, 1), Pos(2, 1), Pos(1, 2))
    private val notch = Pos(2, 2)

    /** The 3" floor of a Corner ruin between two walls, with a 3" stone wall down column 5 when `wall`. */
    private fun ruin(wall: Boolean = false): Board {
        val edge = { i: Int -> i % w == 0 || i / w == 0 }; val line = { i: Int -> wall && i % w == 5 && !edge(i) }
        return Board(w, h, List(w * h) { i -> if (edge(i)) Terrain.WALL else if (line(i)) Terrain.BLOCKER else Terrain.OPEN },
            List(w * h) { i -> if (Pos(i % w, i / w) in floor) 3 else 0 },
            obstacles = List(w * h) { i -> if (line(i)) 3 else 0 },
            looks = List(w * h) { i -> if (line(i)) Look.STONE_WALL else Look.NONE })
    }

    /** The same L as a 3" crate stack or wreck on open ground. */
    private fun piece(look: Look): Board {
        val on = { i: Int -> Pos(i % w, i / w) in floor }
        return Board(w, h, List(w * h) { i -> if (on(i)) Terrain.BLOCKER else Terrain.OPEN },
            obstacles = List(w * h) { i -> if (on(i)) 3 else 0 }, looks = List(w * h) { i -> if (on(i)) look else Look.NONE })
    }

    private fun game(b: Board, id: String, at: Pos, enemy: Pos? = null): GameState {
        val ms = listOfNotNull(ModelState(0, 0, 0, data.model(id), at), enemy?.let { ModelState(1, 1, 1, data.model("yeoman"), it) })
        val g = GameState(data, b, ms, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        return g
    }

    @Test fun `p15 a 60mm base stands on the Corner ruin floor with its centre over the notch`() {
        val b = ruin(); val g = game(b, "brazen-bull", Pos(8, 5)); val m = g.models[0]
        assertTrue(g.fits(notch, m))
        val spot = assertNotNull(g.standAt(notch, m))
        assertEquals(notch, spot.cell)
        assertTrue(Geometry.fractionIn(spot, g.rad(m)) { b.inBounds(it) && b.heightAt(it) == 3 } > 0.5, "more than half of it on the floor: $spot")
        assertEquals(3.0, g.standing(notch, m), "it stands on the floor")
        assertEquals(0.0, g.standing(notch), "the cell itself is still the ground")
        assertEquals(0, g.standHeight(Pos(8, 5), m), "elsewhere it stands at its cell's height")
    }

    @Test fun `p15 a smaller base stands at the height of the cell under its centre`() {
        for (id in listOf("yeoman", "shock-trooper", "sorcerer")) {
            val g = game(ruin(), id, Pos(8, 5))
            assertEquals(0, g.standHeight(notch, g.models[0]), id)
            assertEquals(3, g.standHeight(Pos(1, 1), g.models[0]), id)
        }
    }

    @Test fun `p15 a level that holds half of the base or less does not carry it`() {
        // two cells of floor only: under half of a 60mm base
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { i -> if (Pos(i % w, i / w) in setOf(Pos(1, 1), Pos(2, 1))) 3 else 0 })
        for (y in 0 until h) for (x in 0 until w) { val c = Pos(x, y); assertEquals(b.heightAt(c), b.standHeight(c, 60), "$c") }
    }

    @Test fun `p15 a 60mm model on the floor sees and is seen from 3 inches up`() {
        val e = Pos(12, 2); val g = game(ruin(wall = true), "brazen-bull", notch, e)
        val m = g.models[0]; val t = g.models[1]
        assertTrue(g.sees(m, t), "over the 3\" wall from the floor")
        assertTrue(g.sees(t, m), "and it is seen")
        val low = game(ruin(wall = true), "brazen-bull", Pos(2, 6), Pos(12, 6))
        assertFalse(low.sees(low.models[0], low.models[1]), "from the ground the same wall hides the target")
        val flame = data.weapon("flame-cannon")
        fun elevated(c: tc.engine.rules.AttackContext) = c.elevatedIgnored || c.hitParts.any { "levated" in it.first }
        assertTrue(elevated(g.attackContext(m, flame, t)), "Elevated Position (p.21): 3\" above the target")
        assertFalse(elevated(low.attackContext(low.models[0], flame, low.models[1])))
    }

    @Test fun `p20 a 60mm model pushed off the floor falls 3 inches`() {
        val g = game(ruin(), "brazen-bull", notch); val m = g.models[0]
        val ground = Pos(4, 4)
        assertEquals(3, g.drop(notch, ground, m)); assertTrue(g.falls(notch, ground, m))
        assertFalse(g.falls(notch, ground), "the cells alone are level")
        val log = g.log!!; val before = log.size
        g.forcedPath(m, listOf(ground), by = 1, SeededRng(3))
        assertEquals(ground, m.pos)
        assertTrue(log.drop(before).any { "fall" in it.lowercase() }, "it took a Falling Injury Roll: ${log.drop(before)}")
    }

    @Test fun `p19 a 60mm base climbs onto the floor where its centre stays over the notch`() {
        val g = game(ruin(), "brazen-bull", Pos(5, 5)); val m = g.models[0]
        assertTrue(notch in g.moveCellsH(m, 900), "more than half its base ends on the floor (MOVE-13)")
        val plan = assertNotNull(g.movePlanH(m, notch, budget = 900))
        assertEquals(listOf("RISKY CLIMB"), g.routeTests(m, plan, dash = false).map { it.first })
        assertNull(g.blockedClimbsH(m, 900)[notch])
        // the 3" up counts as movement (p.19)
        assertFalse(notch in g.moveCellsH(m, plan.len - 1)); assertTrue(notch in g.moveCellsH(m, plan.len))
        assertTrue(plan.len >= 300, "${plan.len}")
    }

    @Test fun `p15 p19 a 60mm base stands over half on a crate stack or wreck, never on barrels`() {
        for (look in listOf(Look.CRATE_STACK, Look.WRECK)) {
            val g = game(piece(look), "brazen-bull", Pos(8, 5)); val m = g.models[0]
            assertTrue(g.fits(notch, m), "$look"); assertEquals(3, g.standHeight(notch, m), "$look")
        }
        val g = game(piece(Look.BARREL), "brazen-bull", Pos(8, 5)); val m = g.models[0]
        assertFalse(g.fits(notch, m)); assertEquals(0, g.standHeight(notch, m))
    }

    @Test fun `the 3D table draws it at the height it stands at`() {
        val b = ruin(); val g = game(b, "brazen-bull", notch); val m = g.models[0]
        assertEquals(3.0, TableSprites.standee(0, b, Geometry.toInches(m.at.x), Geometry.toInches(m.at.y), 60).foot.y)
        assertEquals(0.0, TableSprites.standee(0, b, notch, 32).foot.y)
        assertEquals(3f, FxPose.travelHeight(b, Motion.Travel(0, listOf(Pos(3, 3), notch), "move"), 1f, mm = 60))
        assertEquals(0f, FxPose.travelHeight(b, Motion.Travel(0, listOf(Pos(3, 3), notch), "move"), 1f, mm = 32))
    }

    @Test fun `every cell of every table has one height for a 60mm base, and it stands there`() {
        var raised = 0
        for (l in Maps.all) {
            val b = Maps.board(l); val map = b.clearanceFor(60)
            for (y in 0 until b.height) for (x in 0 until b.width) {
                val c = Pos(x, y); if (b.standHeight(c, 60) == b.heightAt(c)) continue
                raised++
                assertTrue(b.standHeight(c, 60) > b.heightAt(c) && map.stopsIn(c), "${l.id} $c")
                for (s in map.spots(c).filter { map.canStop(it) }) assertEquals(b.standHeight(c, 60), Geometry.place(b, s, Geometry.radius(60)).height, "${l.id} $s")
            }
        }
        assertTrue(raised > 0, "some tables have such cells (Corner ruins, tower tops)")
    }

    @Test fun `Ropes and Pitons - a Mountaineer Kit adds 1 DICE to the Risky Climb (Rulebook p41)`() {
        fun arrives(key: String): Boolean {
            val g = game(ruin(), key, Pos(5, 5))
            g.apply(Action.Move(notch), tc.engine.dice.ScriptedRng(listOf(1, 1, 6) + List(20) { 1 }))   // 2 without the third die, 7 with it
            return g.models[0].pos == notch
        }
        assertTrue(arrives("brazen-bull+mountaineer-kit"))
        assertFalse(arrives("brazen-bull"))
    }
}
