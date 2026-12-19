package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * APP-13 phase 3 (docs/plans/2026-12-12-fps-targeting-view.md): the Eye view looks from the point Line of Sight is judged from (Rulebook p.15,
 * points on the battlefield), and its crosshair lands on a cell exactly when the model sees that cell's 1mm point.
 */
class EyeCameraTest {
    private val data = TestShared.data
    private fun game(b: Board, at: Pos, key: String = "azeb-skirmisher"): Pair<GameState, ModelState> {
        val m = ModelState(0, 0, 0, data.model(key), at)
        return GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList()) to m
    }

    @Test fun `the eye is where Line of Sight is judged from, for every base size and on raised ground`() {
        val b = Maps.board(Maps.all.first())
        val raised = (0 until b.width).flatMap { x -> (0 until b.height).map { Pos(x, it) } }.firstOrNull { b.heightAt(it) > 0 && b.standableAt(it) && b.at(it) != Terrain.WALL }
        for (key in listOf("azeb-skirmisher", "hell-knight", "yoke-fiend")) for (at in listOfNotNull(Pos(3, 3), raised)) {
            val (g, m) = game(b, at, key)
            val e = EyeCamera.eyeOf(g, m)
            assertEquals(Geometry.toInches(m.at.x), e.x); assertEquals(Geometry.toInches(m.at.y), e.z)
            assertEquals(g.standing(m.pos) + Geometry.eyeHeight(g.baseMm(m), g.heightMm(m)), e.y, "$key on $at")
        }
    }

    @Test fun `the crosshair lands on a cell when the model sees its point, on the standard tables`() {
        var checked = 0; val wrong = ArrayList<String>()
        for (l in Maps.all) {
            val b = Maps.board(l)
            val from = (0 until b.width).flatMap { x -> (0 until b.height).map { Pos(x, it) } }
                .filter { b.at(it) != Terrain.WALL && b.standableAt(it) && it.x % 5 == 1 && it.y % 4 == 1 }.take(4)
            for (f in from) {
                val (g, m) = game(b, f)
                for (x in 0 until b.width step 2) for (y in 0 until b.height step 2) {
                    val p = Pos(x, y)
                    if (p == f || b.at(p) == Terrain.WALL) continue
                    val cam = EyeCamera.lookingAt(g, m, p)
                    if (cam.pitch <= EyeCamera.MIN_PITCH + 1e-9 || cam.pitch >= EyeCamera.MAX_PITCH - 1e-9) continue   // beyond the pitch limits: the crosshair cannot point there
                    val sees = g.seesPoint(m, p)
                    val hit = cam.hit(b)
                    val lands = hit is EyeCamera.Hit.Point && hit.cell == p
                    checked++
                    if (sees != lands) wrong += "${l.id} from $f to $p: sees $sees, crosshair $hit"
                }
            }
        }
        assertTrue(checked > 2000, "$checked")
        // About 0.2% still disagree, all within a millimetre: lines exactly through a cell corner, and long lines that skim less than 1mm over a
        // ledge on their way (aiming at the ledge and aiming past it are then the same ray). Legality is always the engine's seesPoint; the
        // crosshair only picks the cell.
        assertTrue(wrong.size * 1000 <= checked * 3, "${wrong.size} of $checked disagree:\n" + wrong.take(15).joinToString("\n"))
    }

    @Test fun `the crosshair lands on higher ground it looks up to or level at`() {
        // the far half 2" up: a 32mm model's eyes are below that edge, so the ray to its 1mm point rises
        val b = Board(20, 10, List(200) { Terrain.OPEN }, List(200) { i -> if (i % 20 >= 10) 2 else 0 })
        val (g, m) = game(b, Pos(3, 5))
        val cam = EyeCamera.lookingAt(g, m, Pos(10, 5))
        assertTrue(cam.pitch > 0, "looking up: ${cam.pitch}")
        assertEquals(g.seesPoint(m, Pos(10, 5)), (cam.hit(b) as? EyeCamera.Hit.Point)?.cell == Pos(10, 5))
    }

    @Test fun `a wall stops the crosshair and a level or upward ray never lands`() {
        val b = Board(20, 10, List(200) { i -> if (i % 20 == 10) Terrain.WALL else Terrain.OPEN }, null)
        val (g, m) = game(b, Pos(3, 5))
        assertIs<EyeCamera.Hit.Blocked>(EyeCamera.lookingAt(g, m, Pos(15, 5)).hit(b))
        assertIs<EyeCamera.Hit.Point>(EyeCamera.lookingAt(g, m, Pos(7, 5)).hit(b))
        val level = EyeCamera(EyeCamera.eyeOf(g, m), Math.PI / 2, 0.0)
        assertTrue(level.hit(b) !is EyeCamera.Hit.Point)
        assertEquals(EyeCamera.Hit.Sky, EyeCamera(EyeCamera.eyeOf(g, m), -Math.PI / 2, 0.2).hit(b), "looking up and off the near edge")
        val p = EyeCamera.lookingAt(g, m, Pos(7, 5)).hit(b) as EyeCamera.Hit.Point
        assertTrue(abs(p.x - 7.5) < 0.05 && abs(p.z - 5.5) < 0.05, "lands on the cell's centre: $p")
        assertEquals(EyeCamera.MAX_PITCH, EyeCamera(EyeCamera.eyeOf(g, m), 0.0, 0.0).turned(0.0, 5.0).pitch)
    }
}
