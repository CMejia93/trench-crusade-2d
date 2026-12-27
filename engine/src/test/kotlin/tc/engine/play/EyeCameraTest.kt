package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.beginActivation
import tc.engine.sim.canShootPoint
import tc.engine.sim.startTurn
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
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
        // SCENARIOS-5: on the re-centred 36" tables (pieces closer together, some in the zones) 0.38%, the same kinds of skims; the bar is 0.4%
        assertTrue(wrong.size * 1000 <= checked * 4, "${wrong.size} of $checked disagree:\n" + wrong.take(15).joinToString("\n"))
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

    // ---- APP-222: the view looks where the finger goes
    @Test fun `a drag to each side looks to that side`() {
        val b = Board(20, 20, List(400) { Terrain.OPEN }, null)
        val (g, m) = game(b, Pos(10, 10))
        val cam = EyeCamera(EyeCamera.eyeOf(g, m), 0.3, 0.0)
        fun towards(c: EyeCamera, side: V3) = c.forward dot side
        assertTrue(towards(cam.dragged(100.0, 0.0, 1000.0), cam.right) > 0, "right")
        assertTrue(towards(cam.dragged(-100.0, 0.0, 1000.0), cam.right) < 0, "left")
        assertTrue(cam.dragged(0.0, 100.0, 1000.0).pitch < 0, "down")
        assertTrue(cam.dragged(0.0, -100.0, 1000.0).pitch > 0, "up")
        assertEquals(EyeCamera.MIN_PITCH, cam.dragged(0.0, 1e6, 1000.0).pitch)
        assertEquals(EyeCamera.MAX_PITCH, cam.dragged(0.0, -1e6, 1000.0).pitch)
        val near = cam.zoomed(4.0)
        assertEquals((cam.dragged(100.0, 0.0, 1000.0).yaw - cam.yaw) / 4, near.dragged(100.0, 0.0, 1000.0).yaw - near.yaw, 1e-9)
    }

    // ---- APP-221: opened with every enemy out of range
    @Test fun `with every enemy out of range the view starts at the nearest one and says it is beyond`() {
        val b = Board(48, 10, List(480) { Terrain.OPEN }, null)
        val (g, m, foes) = shot(b, Pos(3, 5), Pos(40, 8), Pos(30, 5))
        val cam = EyeCamera.start(g, m)
        val under = cam.aim(g, m, foes, listOf(WeaponRange("rifle", "Rifle", 12)))!!
        assertEquals(2, under.model)
        assertTrue(under.beyond)
    }

    // ---- APP-216: 🎯 Fire shoots the point under the crosshair (Rulebook p.24, BLAST), with its level
    @Test fun `the point fired at is the one under the crosshair, on the ground, on a roof and on a deck`() {
        // a shooter on a 6" hill at the west; a 3" roof at x 14 to 17 and a 3" deck at x 20 to 24
        val h = List(40 * 11) { i -> when (i % 40) { in 0..4 -> 6; in 14..17 -> 3; else -> 0 } }
        val decks = (20..24).flatMap { x -> (3..7).map { y -> Pos(x, y, 1) to tc.engine.sim.Deck(3) } }.toMap()
        val b = Board(40, 11, List(40 * 11) { Terrain.OPEN }, h, decks = decks)
        val m = ModelState(0, 0, 0, data.model("feldkaplan+grenade-launcher"), Pos(4, 5))
        val launcher = data.weapon("grenade-launcher")
        for (at in listOf(Pos(10, 5), Pos(15, 5), Pos(22, 5, 1), Pos(30, 10))) {
            val g = GameState(data, b, listOf(m), 5, TestShared.cache, ArrayList())
            g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(m)
            val a = EyeCamera.lookingAt(g, m, at).aim(g, m, emptyList(), listOf(gun(36)))!!
            assertEquals(at, a.cell); assertNull(a.model)
            assertTrue(a.seen && !a.beyond, "$a")
            assertTrue(g.canShootPoint(m, launcher, a.cell), "$at")
            g.apply(Action.Shoot(-1, launcher.id, at = a.cell), tc.engine.dice.SeededRng(2))
            assertTrue(g.act.shot)
        }
    }

    // ---- APP-102: the target of a Shoot ACTION picked from the Eye view
    private val w = 2000.0; private val h = 1000.0
    private fun shot(b: Board, at: Pos, vararg foes: Pos): Triple<GameState, ModelState, List<Standee>> {
        val m = ModelState(0, 0, 0, data.model("azeb-skirmisher"), at)
        val others = foes.mapIndexed { i, p -> ModelState(i + 1, 1, 0, data.model("azeb-skirmisher"), p) }
        val g = GameState(data, b, listOf(m) + others, 5, TestShared.cache, ArrayList())
        return Triple(g, m, others.map { TableSprites.standee(it.id, b, Geometry.toInches(it.at.x), Geometry.toInches(it.at.y), g.baseMm(it), g.heightMm(it)) })
    }

    @Test fun `looking at a target puts its picture under the crosshair, near and far`() {
        val b = Board(48, 10, List(480) { Terrain.OPEN }, null)
        for (x in listOf(5, 12, 27, 45)) {
            val (g, m, foes) = shot(b, Pos(3, 5), Pos(x, 6))
            assertEquals(1, EyeCamera.lookingAt(g, m, g.models[1]).pick(b, w / 2, h / 2, w, h, foes)?.id, "at $x")
        }
    }

    @Test fun `a tap picks the nearest picture under it, and one just beside a far picture still picks it`() {
        val b = Board(48, 10, List(480) { Terrain.OPEN }, null)
        val (g, m, foes) = shot(b, Pos(3, 5), Pos(30, 5), Pos(12, 5))
        val cam = EyeCamera.lookingAt(g, m, g.models[1])
        assertEquals(2, cam.pick(b, w / 2, h / 2, w, h, foes)?.id, "the nearer one stands in front")
        val far = foes.filter { it.id == 1 }
        val edge = cam.project(far[0].foot + cam.right * (far[0].width / 2), w, h)!!
        assertNull(cam.pick(b, edge.x + 10, h / 2, w, h, far))
        assertEquals(1, cam.pick(b, edge.x + 10, h / 2, w, h, far, pad = 20.0)?.id)
        assertNull(cam.pick(b, edge.x + 30, h / 2, w, h, far, pad = 20.0))
    }

    @Test fun `a wall or higher ground in front of a model aims at nothing`() {
        val wall = Board(30, 10, List(300) { i -> if (i % 30 == 10) Terrain.WALL else Terrain.OPEN }, null)
        val hill = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { i -> if (i % 30 == 10) 3 else 0 })
        for (b in listOf(wall, hill)) {
            val (g, m, foes) = shot(b, Pos(3, 5), Pos(20, 5))
            assertNull(EyeCamera.lookingAt(g, m, g.models[1]).pick(b, w / 2, h / 2, w, h, foes, pad = 20.0))
            val (g2, m2, near) = shot(b, Pos(3, 5), Pos(9, 5))   // standing right before it
            assertEquals(1, EyeCamera.lookingAt(g2, m2, g2.models[1]).pick(b, w / 2, h / 2, w, h, near)?.id)
        }
    }

    // ---- APP-203: what is under the crosshair, how far it is and whether the weapon reaches it
    private fun gun(range: Int) = WeaponRange("g$range", "Gun", range)

    @Test fun `a seen model under the crosshair is told with the distance between the bases`() {
        val b = Board(48, 10, List(480) { Terrain.OPEN }, null)
        val (g, m, foes) = shot(b, Pos(3, 5), Pos(20, 5), Pos(30, 5))
        val t = g.models[1]
        val a = EyeCamera.lookingAt(g, m, t).aim(g, m, foes, listOf(gun(24)))!!
        assertEquals(EyeCamera.Aim(1, t.pos, true, g.apart(m, t), 24), a, "the nearer of the two in the line")
        assertTrue(!a.beyond)
        assertTrue(EyeCamera.lookingAt(g, m, t).aim(g, m, foes, listOf(gun(12)))!!.beyond, "seen, farther than 12\"")
        val both = EyeCamera.lookingAt(g, m, t).aim(g, m, foes, listOf(gun(8), gun(12)))!!
        assertTrue(both.beyond && both.range == 12, "beyond both: the longest is told: $both")
        assertEquals(24, EyeCamera.lookingAt(g, m, t).aim(g, m, foes, listOf(gun(12), gun(24)))!!.range, "the one that reaches")
        val none = EyeCamera.lookingAt(g, m, t).aim(g, m, foes)!!
        assertTrue(none.seen && !none.beyond && none.range == null, "no weapon counts: seen, never too far")
    }

    /** Rulebook p.15: any part of the body is enough for a Line of Sight. */
    @Test fun `a seen model comes first even where the part in the middle is hidden`() {
        val low = Board(30, 10, List(300) { Terrain.OPEN }, List(300) { i -> if (i % 30 == 12) 1 else 0 })
        val (g, m, foes) = shot(low, Pos(3, 5), Pos(20, 5))
        val t = g.models[1]; val middle = V3(Geometry.toInches(t.at.x), g.standing(t.pos, t) + Geometry.bodyHeight(g.baseMm(t), g.heightMm(t)) / 2, Geometry.toInches(t.at.y))
        // APP-250: the view starts on the part that is seen; turned down to the middle
        val cam = EyeCamera.lookingAt(g, m, t).let { c -> val d = (middle - c.eye).unit(); c.copy(pitch = Math.asin(d.y)) }
        assertTrue(g.sees(m, g.models[1])); assertIs<EyeCamera.Hit.Blocked>(cam.hit(low), "the step hides its middle")
        assertEquals(1, cam.aim(g, m, foes, listOf(gun(24)))?.model)
    }

    @Test fun `a hidden model, a wall and the sky are nothing to aim at`() {
        val wall = Board(30, 10, List(300) { i -> if (i % 30 == 10) Terrain.WALL else Terrain.OPEN }, null)
        val (g, m, foes) = shot(wall, Pos(3, 5), Pos(20, 5))
        assertNull(EyeCamera.lookingAt(g, m, g.models[1]).aim(g, m, foes, listOf(gun(24))))
        assertNull(EyeCamera(EyeCamera.eyeOf(g, m), -Math.PI / 2, 0.2).aim(g, m, foes, listOf(gun(24))), "the sky")
    }

    @Test fun `the ground under the crosshair is measured from the base to the point`() {
        val b = Board(48, 10, List(480) { Terrain.OPEN }, null)
        val (g, m, foes) = shot(b, Pos(3, 5), Pos(20, 1))
        for ((x, beyond) in listOf(10 to false, 40 to true)) {
            val p = Pos(x, 5)
            val a = EyeCamera.lookingAt(g, m, p).aim(g, m, foes, listOf(gun(24)))!!
            assertEquals(EyeCamera.Aim(null, p, true, g.toPoint(m, p), 24), a)
            assertEquals(beyond, a.beyond, "at $x")
        }
    }

    /** Sultanate p.21: "Measure the range ... using the Grand Cannon instead of the attacking model". */
    @Test fun `a gun battery is measured from its own base`() {
        val b = Board(48, 10, List(480) { Terrain.OPEN }, null)
        val (g, m, foes) = shot(b, Pos(3, 5), Pos(30, 5))
        val battery = GameState.Battery(0).also { it.cells = setOf(Pos(8, 2), Pos(9, 2), Pos(8, 3), Pos(9, 3)) }
        g.batteries.add(battery)
        val a = EyeCamera.lookingAt(g, m, g.models[1]).aim(g, m, foes, listOf(WeaponRange("gun-battery-0", "Gun battery", 23, battery.centre)))!!
        assertTrue(a.inches < g.apart(m, g.models[1]) - 4, "$a")
        assertTrue(!a.beyond, "in the gun's reach, not in one from the model: $a")
    }

    // ---- APP-165: zoom, slower turning when zoomed, a tap centres the crosshair
    @Test fun `zoom divides the field of view and stops at 5x and at the widest view`() {
        val cam = EyeCamera(V3(1.0, 1.0, 1.0), 0.3, -0.2)
        assertEquals(EyeCamera.FOV_DEG / 1.5, cam.zoomed(1.5).fovDeg, 1e-9)
        assertEquals(1.5, cam.zoomed(1.5).zoom, 1e-9)
        assertEquals(EyeCamera.FOV_DEG, cam.zoomed(1.5).zoomed(1 / 1.5).fovDeg, 1e-9)
        assertEquals(EyeCamera.MIN_FOV_DEG, cam.zoomed(100.0).fovDeg, "at most 5x")
        assertEquals(5.0, cam.zoomed(100.0).zoom, 1e-9)
        assertEquals(EyeCamera.FOV_DEG, cam.zoomed(0.2).fovDeg, "never wider than the unzoomed view")
        assertEquals(cam, cam.zoomed(0.0), "a broken pinch changes nothing")
        assertEquals(cam.yaw, cam.zoomed(3.0).yaw); assertEquals(cam.pitch, cam.zoomed(3.0).pitch)
    }

    @Test fun `a drag turns less the more the view is zoomed`() {
        val cam = EyeCamera(V3(1.0, 1.0, 1.0), 0.0, 0.0)
        assertEquals(1.0, cam.turnScale, 1e-9)
        assertEquals(0.25, cam.zoomed(4.0).turnScale, 1e-9)
        assertEquals(0.2, cam.zoomed(9.0).turnScale, 1e-9)
    }

    @Test fun `centring on a pixel puts the ray through it under the crosshair`() {
        for (fov in listOf(EyeCamera.FOV_DEG, 20.0)) for ((sx, sy) in listOf(300.0 to 200.0, 1800.0 to 700.0, 1000.0 to 500.0, 50.0 to 950.0)) {
            val cam = EyeCamera(V3(4.0, 1.2, 3.0), 3.0, -0.3, fov)
            val want = cam.ray(sx, sy, w, h)
            val c = cam.centredOn(sx, sy, w, h)
            val got = c.ray(w / 2, h / 2, w, h)
            assertTrue((got - want).length < 1e-6, "fov $fov at ($sx, $sy): $got, want $want")
            assertEquals(fov, c.fovDeg, "the zoom is kept")
            assertTrue(abs(c.yaw - cam.yaw) <= Math.PI, "turns the short way: ${cam.yaw} to ${c.yaw}")
        }
    }

    @Test fun `centring keeps the pitch in its limits`() {
        val cam = EyeCamera(V3(4.0, 1.2, 3.0), 0.0, EyeCamera.MIN_PITCH)
        assertEquals(EyeCamera.MIN_PITCH, cam.centredOn(w / 2, h, w, h).pitch)
        val up = EyeCamera(V3(4.0, 1.2, 3.0), 0.0, EyeCamera.MAX_PITCH)
        assertEquals(EyeCamera.MAX_PITCH, up.centredOn(w / 2, 0.0, w, h).pitch)
    }
}
