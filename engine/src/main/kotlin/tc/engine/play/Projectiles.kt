package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.BATTERY_MM
import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.ShotFlight
import tc.engine.sim.SpecialFx
import tc.engine.sim.Terrain
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * APP-42 P0 (docs/plans/2026-12-13-3d-projectiles-and-status-effects.md): what flies across the table for an attack or a spell, as pure maths
 * the 3D table draws. One [Shot] per thing that flies, from the attacker's muzzle (chest height, a little towards the target) to the target's
 * chest, landing exactly when the blow lands ([FxPose.impactAt]); a miss flies past and stops at the first wall or the table edge, and a BLAST that
 * scattered or was aimed at a point comes down on the cell the game gave ([Motion.Strike.landedAt]). A model caught by a shot already drawn
 * ([tc.engine.sim.StrikeFx.reactOnly], APP-62) has nothing flying at it, nor has a mine that goes off ([tc.engine.sim.StrikeFx.burstOnly], APP-70).
 */
object Projectiles {
    enum class Kind { BULLET, TRACER, PELLET, FLAME, GRENADE, SHELL, ARROW, ORB, LASH }

    /** One projectile: [from]/[to] in inches (x, height, z), launched at [launchMs] and landing at [landMs] of the animation, [arc] its peak above the line; [hit]: it goes off where it lands (a hit, or a BLAST that came down somewhere). */
    data class Shot(val kind: Kind, val from: V3, val to: V3, val launchMs: Int, val landMs: Int, val arc: Double, val size: Double, val colour: Int, val hit: Boolean)

    /** Flight speed in inches per second. */
    private fun speed(k: Kind) = when (k) { Kind.BULLET, Kind.TRACER, Kind.PELLET -> 25.0; Kind.ARROW -> 16.0; Kind.ORB -> 10.0; Kind.FLAME -> 9.0; Kind.GRENADE -> 9.0; Kind.SHELL -> 8.0; Kind.LASH -> 30.0 }

    private const val UNIT = Geometry.UNIT.toDouble()
    private fun chest(board: Board, m: ModelView): V3 = V3(m.atX.toDouble(), board.heightAt(m.pos) + 0.6 * Geometry.bodyHeight(m.baseMm, m.heightMm), m.atY.toDouble())

    fun plan(motion: Motion, view: ViewState, board: Board, fxMs: Int, fxId: Int = 0): List<Shot> {
        return when (motion) {
            is Motion.Strike -> strike(motion, view, board, fxMs, fxId)
            is Motion.Special -> special(motion, view, board, fxMs)
            else -> emptyList()
        }
    }

    private fun strike(s: Motion.Strike, view: ViewState, board: Board, fxMs: Int, fxId: Int): List<Shot> {
        if (!s.fx.kind.ranged || s.fx.reactOnly || s.fx.burstOnly) return emptyList()
        val a = view.models.firstOrNull { it.id == s.actor } ?: return emptyList()
        val t = view.models.firstOrNull { it.id == s.target }
        val landed = s.landedAt
        val hit = s.goesOff
        val onSpot = hit || landed != null   // a miss at a point still comes down there (APP-62)
        val gun = s.origin   // SIM-25: a gun battery's shot leaves its own muzzle
        val ac = if (gun != null) V3(gun.x / UNIT, board.groundAt(gun.cell) + TableMeshes.GUN_MUZZLE, gun.y / UNIT) else chest(board, a); val tc = if (landed != null) cellTop(board, landed) else chest(board, t ?: return emptyList())
        val dir = (tc - ac).let { d -> val l = hypot(d.x, d.z); if (l < 1e-9) V3(1.0, 0.0, 0.0) else V3(d.x / l, 0.0, d.z / l) }
        val muzzle = ac + dir * (Geometry.radius(if (gun != null) BATTERY_MM else a.baseMm) + 0.1)
        val land = (FxPose.impactAt(s.fx) * fxMs).toInt()
        // a miss: off the target sideways by a fixed amount chosen from the fx id, then on to the first wall or the table edge
        val side = V3(-dir.z, 0.0, dir.x) * (if (fxId % 2 == 0) 1.0 else -1.0)
        val missTo = { k: Kind -> if (k == Kind.GRENADE || k == Kind.SHELL) groundAt(board, tc + side * 1.2 + dir * 0.8) else past(board, muzzle, tc + side * 0.7 + V3(0.0, 0.15, 0.0)) }
        fun one(k: Kind, to: V3, arc: Double, size: Double, colour: Int, delay: Int = 0, hitIt: Boolean = hit): Shot {
            val flight = (1000.0 * (to - muzzle).length / speed(k)).toInt().coerceAtLeast(40)
            val l = (land + delay).coerceAtMost(fxMs)
            val launch = (l - flight).coerceAtLeast(0)
            return Shot(k, muzzle, to, launch, max(launch + 30, l), arc, size, colour, hitIt)
        }
        val fire = s.fx.fire; val gas = s.fx.gas
        val warm = if (gas) 0x9CFF6A else if (fire) 0xFF8C2A else 0xFFE2A0
        val dest = if (onSpot) tc else missTo(Kind.BULLET)
        return when (s.fx.kind) {
            AttackFx.PISTOL, AttackFx.RIFLE -> listOf(one(Kind.BULLET, dest, 0.0, 0.18, warm))
            AttackFx.SNIPER -> listOf(one(Kind.TRACER, dest, 0.0, 0.22, 0xFFF3C8))
            AttackFx.BURST -> (0 until s.fx.shots.coerceIn(1, 8)).map { i -> one(Kind.BULLET, if (onSpot && i == 0) tc else missTo(Kind.BULLET).let { it + side * (0.15 * i) }, 0.0, 0.16, warm, delay = i * 60, hitIt = hit && i == 0) }
            AttackFx.SHOTGUN -> (0 until 5).map { i ->
                val ang = Math.toRadians(-6.0 + 3.0 * i)
                val d = V3(dir.x * cos(ang) - dir.z * sin(ang), 0.0, dir.x * sin(ang) + dir.z * cos(ang))
                val reach = (dest - muzzle).length
                one(Kind.PELLET, if (i == 2) dest else muzzle + d * reach + V3(0.0, dest.y - muzzle.y, 0.0), 0.0, 0.1, warm, hitIt = hit && i == 2)
            }
            AttackFx.FLAME -> (0 until 12).map { i -> one(Kind.FLAME, dest, 0.15, 0.35 + 0.05 * i, if (gas) 0x9CFF6A else 0xFF7A1E, delay = -(11 - i) * 30) }
            AttackFx.GRENADE -> listOf(one(Kind.GRENADE, if (onSpot) groundAt(board, tc) else missTo(Kind.GRENADE), 1.5, 0.22, 0x6B6B6B))
            AttackFx.SHELL -> listOf(one(Kind.SHELL, if (onSpot) groundAt(board, tc) else missTo(Kind.SHELL), 4.0, 0.3, 0x4A4A4A))
            AttackFx.ARROW -> listOf(one(Kind.ARROW, dest, 0.25 + 0.03 * (dest - muzzle).length, 0.4, 0xC9A36B))
            AttackFx.SPELL -> listOf(one(Kind.ORB, dest, 0.0, 0.35, 0xB46CFF))
            AttackFx.LASH -> listOf(one(Kind.LASH, dest, 0.0, 0.2, 0xFF5050))
            else -> emptyList()
        }
    }

    /** Where the 2D map ends an attack's shot when that is not on its target: the landing cell, or where a miss stops. Null: on the target, or not a shot. */
    fun offTarget(s: Motion.Strike, view: ViewState, board: Board, fxMs: Int, fxId: Int = 0): V3? {
        if (!s.missed && s.landedAt == null) return null
        val shots = strike(s, view, board, fxMs, fxId)
        return (if (s.fx.kind == AttackFx.SHOTGUN) shots.getOrNull(2) else shots.firstOrNull())?.to
    }

    /** The part of the animation at which the first shot of [s] leaves the muzzle; null when nothing flies. */
    fun launchAt(s: Motion.Strike, view: ViewState, board: Board, fxMs: Int, fxId: Int = 0): Float? =
        if (fxMs <= 0) null else strike(s, view, board, fxMs, fxId).minOfOrNull { it.launchMs }?.let { it.toFloat() / fxMs }

    /**
     * APP-13 (Amendment 2026-12-14): how long the camera that follows [flight] takes to reach the landing: the time left, [elapsedMs] into the
     * animation, until the shell of the attack now playing lands, so the camera, the shell and the hit dice arrive together. At least
     * [FOLLOW_MIN_MS], so a very short animation still reads. While a model it caught reacts (APP-62: its shell has landed), until that reaction;
     * with no attack of that shot playing, a fixed time. [fxMs] and [elapsedMs] count from the moment the shot itself starts, after its dice (APP-93).
     */
    fun followMs(flight: ShotFlight, motion: Motion?, view: ViewState, board: Board, fxMs: Int, fxId: Int, elapsedMs: Int): Int {
        val s = (motion as? Motion.Strike)?.takeIf { it.actor == flight.shooter && it.landedAt != null && it.landedAt == (flight.landing ?: flight.aimed.takeIf { _ -> it.atPoint }) }
        val land = s?.let { if (it.fx.stillShooter) (FxPose.impactAt(it.fx) * fxMs).toInt() else strike(it, view, board, fxMs, fxId).maxOfOrNull { f -> f.landMs } }
        if (land == null || land <= elapsedMs) return if (flight.arcing) 2200 else 1400
        return max(FOLLOW_MIN_MS, land - elapsedMs)
    }
    const val FOLLOW_MIN_MS = 600

    /** APP-99 (Christian, 2026-12-17): the camera follows a shot at a target more than this many inches away. */
    const val LONG_RANGE = 12.0

    /** APP-99: whether [motion] is a shot that flies at a target more than [LONG_RANGE]" away, base to base. A shot at a point has its own follow ([ShotFlight]). */
    fun isLong(motion: Motion, view: ViewState): Boolean {
        val s = (motion as? Motion.Strike)?.takeIf { it.ranged && it.fx.kind.ranged && !it.fx.reactOnly && !it.atPoint } ?: return false
        val a = view.models.firstOrNull { it.id == s.actor } ?: return false
        val t = view.models.firstOrNull { it.id == s.target } ?: return false
        val x = s.origin?.let { it.x / UNIT } ?: a.atX.toDouble(); val y = s.origin?.let { it.y / UNIT } ?: a.atY.toDouble()
        return hypot(x - t.atX, y - t.atY) - Geometry.radius(if (s.origin != null) BATTERY_MM else a.baseMm) - Geometry.radius(t.baseMm) > LONG_RANGE
    }

    /**
     * APP-99: the flight the camera follows for a long shot ([isLong]): from the muzzle to the target, to where a miss stops or a scattered BLAST comes
     * down, clear of walls ([ShotPath]), and when it lands (ms from when the shot itself starts, after its dice). Null when nothing flies.
     */
    fun longFlight(motion: Motion, view: ViewState, board: Board, fxMs: Int, fxId: Int): Pair<List<V3>, Int>? {
        if (!isLong(motion, view)) return null
        val shots = strike(motion as Motion.Strike, view, board, fxMs, fxId)
        val lead = (if (motion.fx.kind == AttackFx.SHOTGUN) shots.getOrNull(2) else shots.firstOrNull()) ?: return null
        return ShotPath.path(board, lead.from, lead.to, lead.kind == Kind.GRENADE || lead.kind == Kind.SHELL) to lead.landMs
    }

    private fun special(s: Motion.Special, view: ViewState, board: Board, fxMs: Int): List<Shot> {
        if (s.target < 0 || s.target == s.actor) return emptyList()
        val colour = when (s.fx) {
            SpecialFx.CURSE -> 0xA05CFF; SpecialFx.BLOOD -> 0xE0202A; SpecialFx.LIGHT, SpecialFx.BLESS, SpecialFx.HEAL -> 0xFFE89A
            SpecialFx.ELEMENT -> 0x6AD0FF; SpecialFx.GAZE -> 0x7CFF6A; else -> return emptyList()
        }
        val a = view.models.firstOrNull { it.id == s.actor } ?: return emptyList()
        val t = view.models.firstOrNull { it.id == s.target } ?: return emptyList()
        val from = chest(board, a); val to = chest(board, t)
        val land = (0.6 * fxMs).toInt()
        val flight = (1000.0 * (to - from).length / speed(Kind.ORB)).toInt().coerceAtLeast(40)
        val launch = (land - flight).coerceAtLeast(0)
        return listOf(Shot(Kind.ORB, from, to, launch, max(launch + 30, land), 0.4, 0.4, colour, true))
    }

    /** Where [shot] is at [ms] of the animation (null before it is launched and after it lands). */
    fun at(shot: Shot, ms: Int): V3? {
        if (ms < shot.launchMs || ms > shot.landMs) return null
        val k = (ms - shot.launchMs).toDouble() / (shot.landMs - shot.launchMs).coerceAtLeast(1)
        return shot.from + (shot.to - shot.from) * k + V3(0.0, 4 * shot.arc * k * (1 - k), 0.0)
    }

    /** The direction [shot] flies at [ms] (unit length; along the line for straight kinds, along the curve for arcs). */
    fun heading(shot: Shot, ms: Int): V3 {
        val span = (shot.landMs - shot.launchMs).coerceAtLeast(1)
        val k = ((ms - shot.launchMs).toDouble() / span).coerceIn(0.0, 1.0)
        val d = (shot.to - shot.from) + V3(0.0, 4 * shot.arc * (1 - 2 * k), 0.0)
        val l = d.length
        return if (l < 1e-9) V3(1.0, 0.0, 0.0) else d * (1.0 / l)
    }

    private fun cellTop(board: Board, c: Pos): V3 = V3(c.x + 0.5, board.heightAt(c).toDouble(), c.y + 0.5)

    private fun groundAt(board: Board, p: V3): V3 {
        val c = Pos(floor(p.x).toInt().coerceIn(0, board.width - 1), floor(p.z).toInt().coerceIn(0, board.height - 1))
        return V3(p.x, board.heightAt(c).toDouble(), p.z)
    }

    /** Carries the line from [from] through [through] on until just before the first wall or cell top in the way, or the table edge. */
    fun past(board: Board, from: V3, through: V3): V3 {
        val d = through - from
        val flat = hypot(d.x, d.z); if (flat < 1e-9) return through
        val step = 0.1 / flat
        var k = 0.0; var last = from
        while (k < 60.0 / flat) {
            k += step
            val p = from + d * k
            val c = Pos(floor(p.x).toInt(), floor(p.z).toInt())
            if (!board.inBounds(c)) return last
            if (k * flat > 0.6 && (board.at(c) == Terrain.WALL || TableMeshes.drawnTop(board, c) > p.y)) return last
            last = p
        }
        return last
    }
}
