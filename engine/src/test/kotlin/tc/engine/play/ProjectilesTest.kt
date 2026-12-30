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

    /** APP-99: the camera follows a shot at a target more than 12" away, to the target or to where a miss stops. */
    @Test fun `a shot over 12 inches is followed to where it lands`() {
        val near = view(mv(0, 2, 5, true), mv(1, 14, 5, false)); val far = view(mv(0, 2, 5, true), mv(1, 16, 5, false))
        val hit = strike(AttackFx.RIFLE)
        assertTrue(!Projectiles.isLong(hit, near), "12 inches from centre to centre is under 12 from base to base")
        assertEquals(null, Projectiles.longFlight(hit, near, open, 1000, 1))
        assertTrue(Projectiles.isLong(hit, far))
        val (path, land) = Projectiles.longFlight(hit, far, open, 1000, 1)!!
        val shot = Projectiles.plan(hit, far, open, 1000, 1).single()
        assertTrue((path.first() - shot.from).length < 1e-9 && (path.last() - shot.to).length < 1e-9); assertEquals(shot.landMs, land)
        val miss = strike(AttackFx.RIFLE, "MISS")
        assertTrue(Projectiles.longFlight(miss, far, open, 1000, 1)!!.first.last().x > far.models[1].atX, "a miss flies on past the target")
        val lob = Projectiles.longFlight(strike(AttackFx.GRENADE), far, open, 1000, 1)!!.first
        assertTrue(lob.maxOf { it.y } > path.maxOf { it.y } + 0.5, "a grenade is lobbed")
        assertTrue(!Projectiles.isLong(hit.copy(target = Motion.Strike.POINT, landedAt = Pos(20, 5)), far), "a shot at a point has its own follow")
        assertTrue(!Projectiles.isLong(hit.copy(fx = StrikeFx(AttackFx.RIFLE, reactOnly = true)), far) && !Projectiles.isLong(hit.copy(ranged = false), far))
    }

    /** APP-285: when the followed projectile lands: a long shot, a shot at a point; nothing for a model that only reacts, or an attack of no followed shot. */
    @Test fun `the landing of a followed shot is known`() {
        val v = view(mv(0, 2, 5, true), mv(1, 20, 5, false)); val at = Pos(20, 5)
        val hit = strike(AttackFx.RIFLE)
        assertEquals(Projectiles.longFlight(hit, v, open, 1000, 1)!!.second, Projectiles.followLand(hit, null, v, open, 1000, 1))
        assertEquals(null, Projectiles.followLand(hit, null, view(mv(0, 2, 5, true), mv(1, 9, 5, false)), open, 1000, 1), "a short shot")
        val shell = strike(AttackFx.SHELL).copy(landedAt = at)
        val f = tc.engine.sim.ShotFlight(1, 0, at, at, false, listOf(1), true, 1)
        assertEquals(Projectiles.plan(shell, v, open, 4000, 7).single().landMs, Projectiles.followLand(shell, f, v, open, 4000, 7))
        assertEquals(null, Projectiles.followLand(shell.copy(fx = shell.fx.copy(reactOnly = true)), f, v, open, 4000, 7), "its shell has landed")
        assertEquals(null, Projectiles.followLand(shell, f.copy(shooter = 5), v, open, 4000, 7), "another model's")
    }

    /** SIM-25: a gun battery's shot leaves the gun's muzzle, is measured from the gun, and its crew neither kicks nor shoots. */
    @Test fun `a gun battery fires from its own muzzle`() {
        val gun = tc.engine.sim.Pt(400, 500); val v = view(mv(0, 2, 2, true), mv(1, 20, 5, false))
        val s = strike(AttackFx.SHELL).copy(origin = gun)
        val shot = Projectiles.plan(s, v, open, 1000).single()
        assertTrue(shot.from.x > 4.9 && shot.from.x < 5.2 && abs(shot.from.z - 5.0) < 0.1, "${shot.from}")
        assertEquals(TableMeshes.GUN_MUZZLE, shot.from.y, 1e-9)
        assertTrue(Projectiles.isLong(s, v)); assertTrue(!Projectiles.isLong(s.copy(origin = tc.engine.sim.Pt(1000, 500)), v), "the range from the gun")
        for (t in listOf(0.1f, 0.3f, 0.5f)) assertEquals(v.models[0].atX to v.models[0].atY, FxPose.centre(v.models[0], v, s, t))
    }

    @Test fun `a burst fires its shots, a shotgun five pellets, and none is launched before 0`() {
        val v = view(mv(0, 2, 5, true), mv(1, 25, 5, false))
        assertEquals(4, Projectiles.plan(strike(AttackFx.BURST, shots = 4), v, open, 400).size)
        assertEquals(5, Projectiles.plan(strike(AttackFx.SHOTGUN), v, open, 400).size)
        for (k in AttackFx.values().filter { it.ranged }) for (s in Projectiles.plan(strike(k), v, open, 300)) assertTrue(s.launchMs >= 0, "$k")
    }

    @Test fun `the follow camera lands with the shell of the shot it follows`() {
        val v = view(mv(0, 2, 5, true), mv(1, 14, 5, false))
        val at = Pos(14, 5)
        val s = Motion.Strike(0, 1, "w", true, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.SHELL, hitAt = 0.5f), landedAt = at)
        val f = tc.engine.sim.ShotFlight(1, 0, at, at, false, listOf(1), true, 1)
        val land = Projectiles.plan(s, v, open, 4000, 7).single().landMs
        assertEquals(2000, land, "the shell lands with the hit dice")
        assertEquals(land - 150, Projectiles.followMs(f, s, v, open, 4000, 7, 150))
        assertEquals(Projectiles.FOLLOW_MIN_MS, Projectiles.followMs(f, s, v, open, 4000, 7, 1900), "never too short to read")
        // nobody caught, another model's attack, or an attack already over: the fixed times
        assertEquals(2200, Projectiles.followMs(f, null, v, open, 0, 0, 0))
        assertEquals(1400, Projectiles.followMs(f.copy(shooter = 5, arcing = false), s, v, open, 4000, 7, 150))
        assertEquals(2200, Projectiles.followMs(f, s, v, open, 4000, 7, 2500))
        assertEquals(2200, Projectiles.followMs(f.copy(landing = null), s.copy(landedAt = null), v, open, 4000, 7, 150))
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

    @Test fun `a scattered BLAST comes down on the reported landing cell, not on the target - Rulebook p27`() {
        val v = view(mv(0, 2, 5, true), mv(1, 14, 5, false))
        val m = strike(AttackFx.SHELL, "MISS").copy(landedAt = Pos(17, 2))
        val s = Projectiles.plan(m, v, open, 1000).single()
        assertEquals(V3(17.5, 0.0, 2.5), s.to)
        assertEquals(s.to, Projectiles.at(s, s.landMs))
        assertTrue(s.hit, "it goes off where it lands")
        // a model caught by it is struck from the same landing point, and the 2D map ends the shot there too
        assertEquals(s.to, Projectiles.plan(m.copy(result = "DOWN"), v, open, 1000).single().to)
        assertEquals(s.to, Projectiles.offTarget(m, v, open, 1000))
    }

    @Test fun `the 2D map ends a miss where the 3D table does and a hit on its target`() {
        val v = view(mv(0, 2, 5, true), mv(1, 12, 5, false))
        for (k in listOf(AttackFx.RIFLE, AttackFx.SNIPER, AttackFx.GRENADE, AttackFx.ARROW)) {
            assertEquals(Projectiles.plan(strike(k, "MISS"), v, open, 1000, 3).first().to, Projectiles.offTarget(strike(k, "MISS"), v, open, 1000, 3), "$k")
            assertEquals(null, Projectiles.offTarget(strike(k), v, open, 1000, 3), "$k")
        }
    }

    @Test fun `the shooter's own timeline fires when the first shot is launched and lands when it lands`() {
        val v = view(mv(0, 2, 5, true), mv(1, 12, 5, false))
        for (k in AttackFx.values().filter { it.ranged }) {
            val m = strike(k).let { it.copy(fx = it.fx.copy(hitAt = 0.5f)) }
            val launch = Projectiles.launchAt(m, v, open, 2600)!!
            assertEquals(Projectiles.plan(m, v, open, 2600).minOf { it.launchMs } / 2600f, launch, 1e-6f, "$k")
            val fx = m.fx.copy(launchAt = launch)
            assertTrue(launch < 0.5f, "$k")
            assertEquals(FxPose.nativeLaunch(fx), FxPose.warp(fx, launch), 1e-4f, "$k launch")
            assertEquals(FxPose.nativeImpact(fx), FxPose.warp(fx, 0.5f), 1e-4f, "$k impact")
            assertEquals(1f, FxPose.warp(fx, 1f), 1e-4f, "$k end")
            var last = -1f
            for (i in 0..100) { val w = FxPose.warp(fx, i / 100f); assertTrue(w >= last, "$k never runs back"); last = w }
        }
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

    /** APP-61: a tracer, an arrow and a lash lie along their flight and face the camera. */
    @Test fun `a streak lies along its flight and is turned to the camera`() {
        val v = view(mv(0, 2, 5, true), mv(1, 20, 5, false))
        val eye = TableCamera(30, 10).eye
        for (k in listOf(AttackFx.SNIPER, AttackFx.ARROW, AttackFx.LASH)) {
            val s = Projectiles.plan(strike(k), v, open, 2000).single()
            assertTrue(Projectiles.isStreak(s.kind), "$k")
            for (part in listOf(0.2, 0.5, 0.8)) {
                val ms = s.launchMs + ((s.landMs - s.launchMs) * part).toInt()
                val pos = Projectiles.at(s, ms)!!
                val (along, across) = Projectiles.ribbon(s, ms, pos, eye)
                val flown = (Projectiles.at(s, ms + 2)!! - Projectiles.at(s, ms - 2)!!).unit()
                assertTrue(Math.toDegrees(kotlin.math.acos((along dot flown).coerceIn(-1.0, 1.0))) < 5.0, "$k at $part: $along, flying $flown")
                assertEquals(1.0, across.length, 1e-9); assertEquals(0.0, across dot along, 1e-9); assertEquals(0.0, across dot (eye - pos).unit(), 1e-9)
            }
            val ahead = Projectiles.at(s, s.launchMs)!! + Projectiles.heading(s, s.launchMs) * 5.0
            assertEquals(1.0, Projectiles.ribbon(s, s.launchMs, s.from, ahead).second.length, 1e-9, "seen straight from the front")
        }
        for (k in listOf(AttackFx.RIFLE, AttackFx.SHELL, AttackFx.GRENADE, AttackFx.SPELL)) assertTrue(!Projectiles.isStreak(Projectiles.plan(strike(k), v, open, 1000).first().kind), "$k")
    }

    private fun blast(result: String, burstOnly: Boolean = false, landedAt: Pos? = Pos(17, 2)) =
        strike(AttackFx.SHELL, result).let { it.copy(fx = it.fx.copy(blast = 3, area = 3, burstOnly = burstOnly), landedAt = landedAt) }

    /** APP-61: the ring of a BLAST (Rulebook p.24) opens to its true radius in 350 ms and fades in 250. */
    @Test fun `the ring of a BLAST opens to its radius where it lands and fades`() {
        val v = view(mv(0, 2, 5, true), mv(1, 14, 5, false))
        val m = blast("MISS")
        val ring = Projectiles.landing(m, v, open, 3000)!!.ring!!
        val at = Projectiles.plan(m, v, open, 3000).single().landMs
        assertEquals(V3(17.5, 0.0, 2.5), ring.at)
        assertEquals(listOf(0.0, 1.5, 3.0), listOf(0, 175, 350).map { ring.radiusAt(at + it)!! })
        assertEquals(listOf(0f, 0f, 0.5f), listOf(0, 350, 475).map { ring.gone(at + it) })
        assertEquals(null, ring.radiusAt(at - 1)); assertEquals(null, ring.radiusAt(at + 600))
        // a short animation ends with the ring gone
        val fast = Projectiles.landing(m, v, open, 800)!!.ring!!
        assertTrue(fast.startMs + fast.growMs + fast.fadeMs <= 800 && fast.growMs > fast.fadeMs, "$fast")
        // a hit on a model goes off at its feet; a cannon without BLAST, and a model that only reacts, have no ring
        assertEquals(0.0, Projectiles.landing(blast("DOWN", landedAt = null), v, open, 3000)!!.ring!!.at.y)
        assertEquals(null, Projectiles.landing(strike(AttackFx.SHELL), v, open, 3000))
        assertEquals(null, Projectiles.landing(m.copy(fx = m.fx.copy(reactOnly = true)), v, open, 3000))
    }

    /** APP-61 with APP-70: an Infernal Mine (Naval Raiders p.34) that goes off has a ring, a bomb left as a mine neither ring nor dust. */
    @Test fun `a mine that goes off has a ring and a bomb left as a mine has nothing`() {
        val v = view(mv(0, 2, 5, true), mv(1, 14, 5, false))
        val burst = blast("HIT", burstOnly = true).copy(target = Motion.Strike.POINT)
        val ring = Projectiles.landing(burst, v, open, 3000)!!.ring!!
        assertEquals(V3(17.5, 0.0, 2.5), ring.at); assertEquals(3.0, ring.radius)
        assertEquals((FxPose.impactAt(burst.fx) * 3000).toInt(), ring.startMs)
        for (target in listOf(Motion.Strike.POINT, 1)) assertEquals(null, Projectiles.landing(blast("MINE").copy(target = target), v, open, 3000))
    }

    /** APP-61: dust only where a miss hits a wall or the ground. */
    @Test fun `only a miss that hits something raises dust`() {
        val cells = MutableList(300) { Terrain.OPEN }
        for (y in 0 until 10) cells[y * 30 + 18] = Terrain.WALL
        val walled = Board(30, 10, cells, List(300) { 0 })
        val v = view(mv(0, 2, 5, true), mv(1, 12, 5, false))
        fun puff(m: Motion.Strike, b: Board) = Projectiles.landing(m, v, b, 2000, 3)?.puff
        for (k in listOf(AttackFx.RIFLE, AttackFx.SNIPER, AttackFx.BURST, AttackFx.SHOTGUN, AttackFx.ARROW)) {
            val m = strike(k, "MISS")
            val p = puff(m, walled)!!
            assertEquals(Projectiles.offTarget(m, v, walled, 2000, 3), p.at, "$k"); assertEquals(TableMeshes.STONE_DUST, p.colour, "$k")
            assertEquals(null, puff(m, open), "$k over the table edge"); assertEquals(null, puff(strike(k), walled), "$k hits")
        }
        for (k in listOf(AttackFx.GRENADE, AttackFx.SHELL)) assertEquals(TableMeshes.EARTH_DUST, puff(strike(k, "MISS"), open)!!.colour, "$k")
        for (k in listOf(AttackFx.FLAME, AttackFx.LASH, AttackFx.SLASH)) assertEquals(null, puff(strike(k, "MISS"), walled), "$k")
        val p = puff(strike(AttackFx.GRENADE, "MISS"), open)!!
        assertEquals(listOf(0f, 0.5f, null), listOf(0, 200, 400).map { p.part(p.startMs + it) })
        for (i in 0 until Projectiles.MOTES) assertTrue(p.mote(i, 1f).y > p.mote(i, 0f).y, "mote $i rises")
    }
}
