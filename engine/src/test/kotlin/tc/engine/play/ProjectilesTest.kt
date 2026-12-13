package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain
import kotlin.math.abs
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-42 P0: the shots the 3D table draws for ranged attacks and targeted spells. */
class ProjectilesTest {
    private fun mv(id: Int, x: Int, y: Int, mine: Boolean) = ModelView(id, 'x', "m$id", mine, Pos(x, y), Status.ACTIVE, 0, 6, false, 10)
    private fun view(vararg m: ModelView) = ViewState.EMPTY.copy(models = m.toList())
    private val open = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { 0 })
    private fun strike(kind: AttackFx, result: String = "DOWN", shots: Int = 1) = Motion.Strike(0, 1, "w", true, result, Status.ACTIVE, StrikeFx(kind, shots = shots))

    @Test fun `a rifle shot leaves the muzzle at chest height and reaches the target's chest exactly when the blow lands`() {
        val v = view(mv(0, 2, 5, true), mv(1, 14, 5, false))
        val s = Projectiles.plan(strike(AttackFx.RIFLE), v, open, 1000).single()
        val chest = 0.6 * Geometry.bodyHeight(25)
        assertEquals(chest, s.from.y, 1e-9)
        assertEquals(chest, s.to.y, 1e-9)
        assertEquals((FxPose.impactAt(StrikeFx(AttackFx.RIFLE)) * 1000).toInt(), s.landMs)
        assertEquals(v.models[1].atX.toDouble(), s.to.x, 1e-9)
        assertTrue(s.launchMs >= 0 && s.launchMs < s.landMs)
    }

    @Test fun `a burst fires its shots, a shotgun five pellets, and none is launched before 0`() {
        val v = view(mv(0, 2, 5, true), mv(1, 25, 5, false))
        assertEquals(4, Projectiles.plan(strike(AttackFx.BURST, shots = 4), v, open, 400).size)
        assertEquals(5, Projectiles.plan(strike(AttackFx.SHOTGUN), v, open, 400).size)
        for (k in AttackFx.values().filter { it.ranged }) for (s in Projectiles.plan(strike(k), v, open, 300)) assertTrue(s.launchMs >= 0, "$k")
    }

    @Test fun `a grenade's arc peaks halfway and lands on the ground`() {
        val v = view(mv(0, 2, 5, true), mv(1, 10, 5, false))
        val s = Projectiles.plan(strike(AttackFx.GRENADE), v, open, 1000).single()
        val mid = Projectiles.at(s, (s.launchMs + s.landMs) / 2)!!
        val line = (s.from.y + s.to.y) / 2
        assertEquals(1.5, mid.y - line, 0.05)
        assertEquals(0.0, s.to.y, 1e-9)
    }

    @Test fun `a miss stops at the wall behind the target, not inside it`() {
        val cells = MutableList(300) { Terrain.OPEN }
        for (y in 0 until 10) cells[y * 30 + 18] = Terrain.WALL
        val b = Board(30, 10, cells, List(300) { 0 })
        val v = view(mv(0, 2, 5, true), mv(1, 12, 5, false))
        val s = Projectiles.plan(strike(AttackFx.RIFLE, "MISS"), v, b, 1000, fxId = 3).single()
        assertTrue(!s.hit)
        assertTrue(s.to.x > 12.5 && s.to.x < 18.0, "ends before the wall: ${s.to}")
        assertTrue(b.at(Pos(floor(s.to.x).toInt(), floor(s.to.z).toInt())) != Terrain.WALL)
    }

    @Test fun `the same fx gives the same plan twice`() {
        val v = view(mv(0, 2, 5, true), mv(1, 12, 5, false))
        assertEquals(Projectiles.plan(strike(AttackFx.SHOTGUN, "MISS"), v, open, 700, 9), Projectiles.plan(strike(AttackFx.SHOTGUN, "MISS"), v, open, 700, 9))
    }

    @Test fun `a straight shot flies straight and heading follows the arc`() {
        val v = view(mv(0, 2, 5, true), mv(1, 12, 5, false))
        val s = Projectiles.plan(strike(AttackFx.PISTOL), v, open, 1000).single()
        val p = Projectiles.at(s, (s.launchMs + s.landMs) / 2)!!
        assertTrue(abs(p.y - s.from.y) < 1e-9)
        val g = Projectiles.plan(strike(AttackFx.SHELL), v, open, 1000).single()
        assertTrue(Projectiles.heading(g, g.launchMs).y > 0 && Projectiles.heading(g, g.landMs).y < 0)
    }
}
