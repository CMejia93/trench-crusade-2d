package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.INFERNO_ATTACK
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.SpecialFx
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-36 S1: the sheet row each motion plays ([SpriteRows]), the blow's frame on the impact, and the facing against the camera. */
class SpriteRowsTest {
    private val dir = listOf(File("../app/src/main/assets/sprites/court"), File("app/src/main/assets/sprites/court")).first { it.isDirectory }
    private fun atlas(n: String) = SpriteAtlas.parse(File(dir, "$n.json").readText())
    private val praetor = atlas("praetor")
    private val hunter = atlas("hunter-left-hand-path")
    private fun strike(result: String, weaponId: String = "trench-club", ranged: Boolean = false, kind: AttackFx = AttackFx.BLUDGEON) =
        Motion.Strike(1, 2, "Trench Club", ranged, result, Status.ACTIVE, StrikeFx(kind), weaponId)

    @Test fun `travel plays move, a dash faster, a charge its own row, a flyer flies`() {
        val path = listOf(Pos(0, 0), Pos(3, 0))
        assertEquals("move", SpriteRows.during(praetor, Motion.Travel(1, path, "move"), 1, 1000)?.name)
        assertEquals("move", SpriteRows.during(praetor, Motion.Travel(1, path, "retreat"), 1, 1000)?.name)
        val dash = SpriteRows.during(praetor, Motion.Travel(1, path, "dash"), 1, 1000)!!
        assertEquals("move" to 1.5f, dash.name to dash.speed)
        assertEquals("charge", SpriteRows.during(praetor, Motion.Travel(1, path, "charge"), 1, 1000)?.name)
        assertEquals("fly", SpriteRows.during(praetor, Motion.Travel(1, path, "move"), 1, 1000, flying = true)?.name)
        assertNull(SpriteRows.during(praetor, Motion.Travel(1, path, "move"), 7, 1000), "a model the motion does not move rests")
    }

    @Test fun `a forced move plays the hit row, a Down model held still on idle, never the walking row (APP-78)`() {
        val path = listOf(Pos(0, 0), Pos(3, 0))
        assertEquals("hit", SpriteRows.during(praetor, Motion.Travel(1, path, "forced"), 1, 1000)?.name)
        val down = SpriteRows.during(praetor, Motion.Travel(1, path, "forced-down"), 1, 1000)!!
        assertEquals("idle" to 0f, down.name to down.speed)
        assertTrue((0..5000 step 50).all { down.frameAt(it.toFloat()) == 0 }, "held on the idle row's first frame")
        assertEquals("hit", SpriteRows.during(praetor, Motion.Travel(1, path, "forced"), 1, 1000, flying = true)?.name, "a flyer thrown does not fly")
        assertNull(SpriteRows.during(praetor, Motion.Travel(1, path, "forced"), 7, 1000), "a model the motion does not move rests")
    }

    @Test fun `the attacker plays its weapon's row and the blow lands on the impact`() {
        val ms = 1200
        val p = SpriteRows.during(praetor, strike("MINOR HIT"), 1, ms)!!
        assertEquals("fight:trench-club", p.name)
        val impact = FxPose.impactAt(StrikeFx(AttackFx.BLUDGEON)) * ms
        assertEquals(p.anim.events.getValue("hit"), p.frameAt(impact + 1f), "the hit frame shows at the impact")
        assertTrue(p.frameAt(impact - 1000f / p.anim.fps) < p.anim.events.getValue("hit"))
        // a weapon with no row of its own plays its family's row
        assertEquals("shoot_long:arquebus", SpriteRows.during(praetor, strike("MISS", "no-such-gun", ranged = true, kind = AttackFx.RIFLE), 1, ms)?.name)
        assertTrue(SpriteRows.during(praetor, strike("MISS", "no-such-blade"), 1, ms)!!.name.startsWith("fight"))
    }

    @Test fun `the target rests on a miss, recoils on a hit, recoils then stands when Down and burns when Out`() {
        assertNull(SpriteRows.during(praetor, strike("MISS"), 2, 1000))
        assertEquals("hit", SpriteRows.during(praetor, strike("NO EFFECT"), 2, 1000)?.name)
        assertEquals("hit", SpriteRows.during(praetor, strike("MINOR HIT"), 2, 1000)?.name)
        val down = SpriteRows.during(praetor, strike("DOWN"), 2, 1000)!!
        assertEquals("hit", down.name, "APP-144 (Christian, 2026-12-18): a Down model recoils, it never plays the down row")
        val out = SpriteRows.during(praetor, strike("OUT OF ACTION"), 2, 1000)!!
        assertEquals("death", out.name)
        assertFalse(out.reached("gone", out.startMs)); assertTrue(out.reached("gone", 100_000f))
    }

    @Test fun `APP-289 a caster with no row to shoot casts its attack spell, the cast frame where the shot leaves`() {
        val sorcerer = atlas("sorcerer")
        val ms = 1200
        val shot = strike("MINOR HIT", INFERNO_ATTACK, ranged = true, kind = AttackFx.SPELL)
        val p = SpriteRows.during(sorcerer, shot, 1, ms)!!
        assertEquals("cast", p.name)
        val at = (shot.fx.launchAt ?: FxPose.impactAt(shot.fx)) * ms
        assertEquals(p.anim.events.getValue("cast"), p.frameAt(at + 1f))
        assertEquals("cast", SpriteRows.during(sorcerer, strike("MISS", "fools-reward-attack", ranged = true, kind = AttackFx.SPELL), 1, ms)?.name)
        assertEquals("idle", SpriteRows.during(sorcerer, strike("MISS", "no-such-gun", ranged = true, kind = AttackFx.RIFLE), 1, ms)?.name)
        val pistol = SpriteRows.during(praetor, strike("MISS", "pistol", ranged = true, kind = AttackFx.PISTOL), 1, ms)?.name
        assertEquals(SpriteRows.attackRow(praetor, "pistol", true), pistol, "a figure with a row to shoot plays it")
    }

    @Test fun `specials play teleport, cast or idle`() {
        assertEquals("teleport", SpriteRows.during(hunter, Motion.Special(1, "Shadow Walker", fx = SpecialFx.PORTAL), 1, 1000)?.name)
        assertEquals("cast", SpriteRows.during(praetor, Motion.Special(1, "A spell", fx = SpecialFx.CURSE), 1, 1000)?.name)
        assertEquals("idle", SpriteRows.during(atlas("pit-locust"), Motion.Special(1, "A spell", fx = SpecialFx.CURSE), 1, 1000)?.name)
    }

    @Test fun `at rest models breathe out of step, Down stands still on idle frame 0, Out is hidden`() {
        val a = SpriteRows.atRest(praetor, 1, Status.ACTIVE)!!; val b = SpriteRows.atRest(praetor, 2, Status.ACTIVE)!!
        assertEquals("idle", a.name)
        assertTrue((0..2000 step 50).any { a.frameAt(it.toFloat()) != b.frameAt(it.toFloat()) })
        val d = SpriteRows.atRest(praetor, 1, Status.DOWN)!!
        assertEquals("idle", d.name)
        assertTrue((0..5000 step 50).all { d.frameAt(it.toFloat()) == 0 }, "APP-144: Down holds the idle's first frame at any time")
        assertNull(SpriteRows.atRest(praetor, 1, Status.OUT))
    }

    @Test fun `idles of different models change frame on the same tick and do not all show the same frame (APP-206)`() {
        val rows = (1..16).map { SpriteRows.atRest(praetor, it, Status.ACTIVE)!! }
        var changes = 0
        for (ms in 1..3000) {
            val changed = rows.count { it.frameAt(ms.toFloat()) != it.frameAt(ms - 1f) }
            assertTrue(changed == 0 || changed == rows.size, "$changed of ${rows.size} changed at $ms ms")
            assertEquals(changed > 0, SpriteRows.idleTick(praetor, ms.toFloat()) != SpriteRows.idleTick(praetor, ms - 1f), "the tick at $ms ms")
            if (changed > 0) changes++
        }
        assertEquals(3 * praetor.animations.getValue("idle").fps, changes)
        assertTrue(rows.map { it.frameAt(0f) }.toSet().size > 4)
    }

    @Test fun `facing follows the heading and flips when the camera turns 180 degrees`() {
        val h = SpriteRows.heading(Motion.Travel(1, listOf(Pos(0, 0), Pos(4, 1)), "move"), 1) { null }!!
        assertTrue(SpriteRows.facesRight(h.first, h.second, 1f, 0f))
        assertFalse(SpriteRows.facesRight(h.first, h.second, -1f, 0f))
        assertFalse(SpriteRows.facesRight(0f, 0f, 1f, 0f, current = false), "no heading keeps the facing")
        val at = mapOf(1 to (5f to 5f), 2 to (2f to 5f))
        val toward = SpriteRows.heading(strike("MISS"), 1) { at[it] }!!
        assertFalse(SpriteRows.facesRight(toward.first, toward.second, 1f, 0f), "the attacker faces its target on its left")
        val back = SpriteRows.heading(strike("MISS"), 2) { at[it] }!!
        assertTrue(SpriteRows.facesRight(back.first, back.second, 1f, 0f), "the target faces its attacker")
    }

    /** APP-143 (Christian, 2026-12-18: models "moving out of their position"): a model turns round only 15 degrees past the side line. */
    @Test fun `a model turns round only once its heading is 15 degrees past the side line`() {
        fun at(deg: Double) = Math.toRadians(deg).let { kotlin.math.sin(it).toFloat() to kotlin.math.cos(it).toFloat() }   // deg from the side line
        for (current in listOf(true, false)) for (deg in listOf(-10.0, -5.0, 0.0, 5.0, 10.0)) {
            val (hx, hy) = at(deg)
            assertEquals(current, SpriteRows.facesRight(hx, hy, 1f, 0f, current), "$deg degrees keeps the facing ($current)")
        }
        for (current in listOf(true, false)) {
            assertTrue(SpriteRows.facesRight(at(20.0).first, at(20.0).second, 1f, 0f, current), "20 degrees to the right turns right")
            assertFalse(SpriteRows.facesRight(at(-20.0).first, at(-20.0).second, 1f, 0f, current), "20 degrees to the left turns left")
        }
        assertTrue(SpriteRows.facesRight(4f, 1f, 2f, 0f, false), "the camera's right need not be a unit vector")
    }
}
