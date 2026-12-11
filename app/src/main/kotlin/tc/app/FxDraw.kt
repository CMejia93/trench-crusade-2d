package tc.app

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import tc.engine.play.ModelView
import tc.engine.play.ViewState
import tc.engine.sim.AttackFx
import tc.engine.sim.Motion
import tc.engine.sim.SpecialFx
import tc.engine.sim.StrikeFx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Animations of the match screen. Every kind of motion has its own picture, so a glance tells what happened:
 *   - Travel: a Move leaves footprints, a Dash leaves afterimages and speed lines, a Charge kicks up red dust and ends in a burst,
 *     a Retreat backs off along a dotted trail.
 *   - Strike: each weapon type has its own shot or swing (pistol, rifle, sniper, automatic burst, shotgun spread, flame, lobbed grenade,
 *     artillery shell, arrow, spell bolt, lash; knife stabs, sword slashes, cleaves, spear thrusts, bludgeons, heavy smashes, claws).
 *   - Special: each spell or special ACTION has its own effect (blessing, healing, aiming, curses, blood, gaze, portals, light, ...).
 * Everything takes the animation progress t (0..1) and draws from it alone, so it can be replayed at any speed.
 */

// ---------------------------------------------------------------- small helpers

private fun lerpO(a: Offset, b: Offset, k: Float) = Offset(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k)
private fun seg(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun bump(t: Float, from: Float, to: Float): Float = sin(PI * seg(t, from, to)).toFloat()
private fun unit(a: Offset, b: Offset): Offset {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len = max(0.001f, sqrt(dx * dx + dy * dy))
    return Offset(dx / len, dy / len)
}
private fun perp(u: Offset) = Offset(-u.y, u.x)
private fun Offset.plus2(o: Offset, k: Float) = Offset(x + o.x * k, y + o.y * k)
private fun dist(a: Offset, b: Offset): Float { val dx = b.x - a.x; val dy = b.y - a.y; return sqrt(dx * dx + dy * dy) }
/** A repeatable pseudo-random number in 0..1 for the i-th detail of an effect. */
private fun rnd(seed: Int, i: Int): Float { var h = seed * 73856093 xor (i * 19349663 + 83492791); h = h xor (h ushr 13); h *= 1274126177; return ((h ushr 8) and 0xFFFF) / 65535f }
private fun smooth(k: Float) = k * k * (3f - 2f * k)

private val FLASH = Color(0xFFFFE08A)
private val STEEL = Color(0xFFDCE3EC)
private val BLOOD = Color(0xFF9B1C1C)
private val FIRE = Color(0xFFFF8A2B)
private val EMBER = Color(0xFFFFD35C)
private val GAS = Color(0xFF9CCB5A)
private val VIOLET = Color(0xFFB57CFF)
private val HOLY = Color(0xFFFFE9A0)

private fun cellCentre(p: tc.engine.sim.Pos, c: Float) = Offset((p.x + 0.5f) * c, (p.y + 0.5f) * c)

// ---------------------------------------------------------------- where tokens are drawn while a motion plays

/** The point `t` of the way along a path of cells (cell coordinates of the cell's top-left corner). */
private fun alongPath(path: List<tc.engine.sim.Pos>, t: Float): Offset {
    if (path.size < 2) return Offset(path[0].x.toFloat(), path[0].y.toFloat())
    val segs = path.size - 1
    val f = t.coerceIn(0f, 1f) * segs
    val i = min(f.toInt(), segs - 1)
    val k = f - i
    val a = path[i]; val b = path[i + 1]
    return Offset(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k)
}

/** How a kind of travel eases: a Dash bursts away, a Charge builds up speed, a Retreat is wary, a Move is steady. */
private fun travelEase(kind: String, t: Float): Float = when (kind) {
    "dash" -> 1f - (1f - t) * (1f - t) * (1f - t)
    "charge" -> t * t * (1.6f - 0.6f * t)
    "retreat" -> smooth(t)
    else -> smooth(t) * 0.35f + t * 0.65f
}

/** How far the striker has swung forward (cells, along the line to its target) and sideways, at time t. */
private fun swing(fx: StrikeFx, t: Float): Pair<Float, Float> = when (fx.kind) {
    AttackFx.STAB -> bump(t, 0.05f, 0.25f) * 0.5f + bump(t, 0.25f, 0.45f) * 0.5f to 0f
    AttackFx.SLASH -> bump(t, 0.05f, 0.5f) * 0.5f to (bump(t, 0.1f, 0.5f) * 0.18f)
    AttackFx.CLEAVE, AttackFx.SMASH -> (-0.35f * bump(t, 0f, 0.5f) * (if (t < 0.4f) 1f else 0f) + bump(t, 0.38f, 0.8f) * 0.65f) to 0f
    AttackFx.BLUDGEON -> (-0.2f * bump(t, 0f, 0.42f) * (if (t < 0.35f) 1f else 0f) + bump(t, 0.3f, 0.7f) * 0.55f) to 0f
    AttackFx.THRUST -> (-0.18f * bump(t, 0f, 0.3f) * (if (t < 0.2f) 1f else 0f) + bump(t, 0.2f, 0.65f) * 0.8f) to 0f
    AttackFx.CLAWS -> max(bump(t, 0.05f, 0.2f), max(bump(t, 0.21f, 0.36f), bump(t, 0.37f, 0.52f))) * 0.32f to 0f
    AttackFx.WHIP, AttackFx.LASH -> bump(t, 0.05f, 0.5f) * 0.15f to 0f
    // a ranged attacker kicks back as it fires
    AttackFx.PISTOL -> -bump(t, 0.05f, 0.2f) * 0.08f to 0f
    AttackFx.RIFLE, AttackFx.ARROW -> -bump(t, 0.05f, 0.3f) * (if (fx.heavy) 0.18f else 0.12f) to 0f
    AttackFx.SNIPER -> -bump(t, 0.38f, 0.6f) * 0.2f to 0f
    AttackFx.SHOTGUN -> -bump(t, 0.05f, 0.3f) * 0.2f to 0f
    AttackFx.SHELL -> -bump(t, 0.05f, 0.4f) * 0.25f to 0f
    AttackFx.BURST -> -(sin(t * 90f) * 0.04f).coerceAtLeast(0f) * (if (t < 0.55f) 1f else 0f) to 0f
    AttackFx.GRENADE -> (-0.12f * bump(t, 0f, 0.15f) + 0.1f * bump(t, 0.15f, 0.3f)) to 0f
    AttackFx.FLAME, AttackFx.SPELL -> 0f to 0f
}

/** When the blow or shot lands, as a part of the animation. */
internal fun impactAt(fx: StrikeFx): Float = when (fx.kind) {
    AttackFx.PISTOL -> 0.35f; AttackFx.RIFLE -> 0.4f; AttackFx.SNIPER -> 0.55f; AttackFx.BURST -> 0.55f; AttackFx.SHOTGUN -> 0.35f
    AttackFx.FLAME -> 0.55f; AttackFx.GRENADE -> 0.55f; AttackFx.SHELL -> 0.65f; AttackFx.ARROW -> 0.5f; AttackFx.SPELL -> 0.6f; AttackFx.LASH -> 0.3f
    AttackFx.STAB -> 0.32f; AttackFx.SLASH -> 0.3f; AttackFx.CLEAVE, AttackFx.SMASH -> 0.55f; AttackFx.THRUST -> 0.42f; AttackFx.BLUDGEON -> 0.5f
    AttackFx.CLAWS -> 0.3f; AttackFx.WHIP -> 0.3f
}

/**
 * Where model `m` is drawn (cell coordinates of the middle of its cell) while `anim` plays: a mover is part-way along its path, a striker
 * swings or recoils in the manner of its weapon, and a target that is hit is shoved back.
 */
internal fun fxCentre(m: ModelView, view: ViewState, anim: Motion?, t: Float): Offset {
    val home = Offset(m.pos.x + 0.5f, m.pos.y + 0.5f)
    return when (anim) {
        is Motion.Travel -> if (m.id == anim.actor) { val o = alongPath(anim.path, travelEase(anim.kind, t)); Offset(o.x + 0.5f, o.y + 0.5f) } else home
        is Motion.Strike -> {
            val other = view.models.firstOrNull { it.id == (if (m.id == anim.actor) anim.target else anim.actor) } ?: return home
            val u = unit(home, Offset(other.pos.x + 0.5f, other.pos.y + 0.5f))
            if (m.id == anim.actor) {
                val (fwd, side) = swing(anim.fx, t)
                Offset(home.x + u.x * fwd + perp(u).x * side, home.y + u.y * fwd + perp(u).y * side)
            } else if (m.id == anim.target) {
                val ti = impactAt(anim.fx)
                val away = Offset(-u.x, -u.y)   // u points from the target to the striker
                when {
                    anim.result == "MISS" -> if (anim.fx.kind.ranged) home else Offset(home.x + perp(u).x * 0.25f * bump(t, ti - 0.12f, ti + 0.25f), home.y + perp(u).y * 0.25f * bump(t, ti - 0.12f, ti + 0.25f))
                    else -> {
                        val big = if (anim.result == "DOWN" || anim.result == "OUT OF ACTION") 1.6f else 1f
                        val push = bump(t, ti, ti + 0.25f) * (if (anim.fx.heavy) 0.34f else 0.16f) * big
                        val shake = if (t in ti..(ti + 0.3f)) sin(t * 140f) * 0.05f * (if (anim.fx.heavy) 2f else 1f) else 0f
                        Offset(home.x + away.x * push + perp(u).x * shake, home.y + away.y * push + perp(u).y * shake)
                    }
                }
            } else home
        }
        else -> home
    }
}

// ---------------------------------------------------------------- travel

private fun travelLabel(kind: String, cells: Int) = when (kind) {
    "dash" -> "DASH ${cells}\""
    "charge" -> "CHARGE ${cells}\""
    "retreat" -> "RETREAT ${cells}\""
    else -> "MOVE ${cells}\""
}

internal fun DrawScope.drawTravelFx(anim: Motion.Travel, view: ViewState, c: Float, t: Float, paint: Paint) {
    val a = view.models.firstOrNull { it.id == anim.actor } ?: return
    val te = travelEase(anim.kind, t)
    val side = if (a.mine) P.blue else P.crimson
    val here = alongPath(anim.path, te).let { Offset((it.x + 0.5f) * c, (it.y + 0.5f) * c) }
    val back = unit(here, if (anim.path.size >= 2) cellCentre(anim.path[0], c) else here).let { if (dist(here, cellCentre(anim.path[0], c)) < 1f) Offset(0f, 0f) else it }
    val total = anim.path.size - 1
    val r = c * 0.38f * (a.baseMm.coerceAtLeast(25) / 25f)
    val passed = te * total
    when (anim.kind) {
        "dash" -> {
            // afterimages of the token and long speed lines behind it
            for (g in 1..3) {
                val gp = alongPath(anim.path, (te - g * 0.07f).coerceAtLeast(0f)).let { Offset((it.x + 0.5f) * c, (it.y + 0.5f) * c) }
                drawCircle(side.copy(alpha = 0.32f / g), r, gp)
            }
            val pv = perp(back)
            for (i in -1..1) {
                val o = Offset(here.x + pv.x * i * r * 0.55f, here.y + pv.y * i * r * 0.55f)
                drawLine(P.amber.copy(alpha = 0.75f * (1f - t * 0.4f)), o.plus2(back, r * 0.9f), o.plus2(back, r * (1.9f + (if (i == 0) 0.8f else 0f))), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        "charge" -> {
            // dust kicked up behind the runner, a war-cry ring where it started and a burst where it lands
            for (i in 0 until total * 2) {
                val at = i / 2f
                if (at > passed) break
                val age = ((passed - at) / 3f).coerceIn(0f, 1f)
                val dp = alongPath(anim.path, at / total).let { Offset((it.x + 0.5f) * c + (rnd(7, i) - 0.5f) * c * 0.5f, (it.y + 0.5f) * c + (rnd(8, i) - 0.5f) * c * 0.5f) }
                drawCircle(Color(0xFFB0856A).copy(alpha = 0.5f * (1f - age)), c * (0.12f + 0.3f * age), dp)
            }
            val s0 = cellCentre(anim.path[0], c)
            if (t < 0.3f) drawCircle(P.crimson.copy(alpha = 1f - t / 0.3f), r + c * 1.1f * t / 0.3f, s0, style = Stroke(3.dp.toPx()))
            val f = seg(t, 0.82f, 1f)
            if (f > 0f) {
                val e = cellCentre(anim.path.last(), c)
                drawCircle(P.crimson.copy(alpha = 0.7f * (1f - f)), r + c * 1.0f * f, e, style = Stroke(3.5f.dp.toPx()))
                for (i in 0 until 8) { val ang = i * PI.toFloat() / 4f; val d = Offset(cos(ang), sin(ang)); drawLine(P.amber.copy(alpha = 1f - f), e.plus2(d, r + c * 0.3f * f), e.plus2(d, r + c * (0.3f + 0.5f * f)), 2.dp.toPx()) }
            }
            // chevrons ahead of the runner, pointing where it goes
            val fwd = Offset(-back.x, -back.y); val pv = perp(fwd)
            for (i in 1..2) {
                val tip = here.plus2(fwd, r + c * 0.35f * i)
                drawLine(P.crimson.copy(alpha = 0.85f), tip, tip.plus2(fwd, -c * 0.22f).plus2(pv, c * 0.2f), 2.5f.dp.toPx(), StrokeCap.Round)
                drawLine(P.crimson.copy(alpha = 0.85f), tip, tip.plus2(fwd, -c * 0.22f).plus2(pv, -c * 0.2f), 2.5f.dp.toPx(), StrokeCap.Round)
            }
        }
        "retreat" -> {
            // a dotted trail the model backs along, with small chevrons for the direction it goes
            val dots = (passed * 3).toInt()
            for (i in 0..dots) {
                val dp = alongPath(anim.path, (i / 3f / total).coerceAtMost(1f)).let { Offset((it.x + 0.5f) * c, (it.y + 0.5f) * c) }
                drawCircle(P.ash.copy(alpha = 0.55f), c * 0.06f, dp)
            }
            drawCircle(P.ash.copy(alpha = 0.5f), r + 3.dp.toPx(), here, style = Stroke(1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
            val fwd = Offset(-back.x, -back.y); val pv = perp(fwd)
            val tip = here.plus2(fwd, r + c * 0.4f)
            drawLine(P.ash, tip, tip.plus2(fwd, -c * 0.2f).plus2(pv, c * 0.18f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(P.ash, tip, tip.plus2(fwd, -c * 0.2f).plus2(pv, -c * 0.18f), 2.dp.toPx(), StrokeCap.Round)
        }
        else -> {
            // a Move: footprints, alternating left and right of the path
            val pv = perp(back)
            val steps = (passed * 2).toInt()
            for (i in 0..steps) {
                val dp = alongPath(anim.path, (i / 2f / total).coerceAtMost(1f)).let { Offset((it.x + 0.5f) * c, (it.y + 0.5f) * c) }
                val sgn = if (i % 2 == 0) 1f else -1f
                val age = ((passed - i / 2f) / 4f).coerceIn(0f, 1f)
                drawCircle(P.ash.copy(alpha = 0.6f * (1f - age)), c * 0.07f, Offset(dp.x + pv.x * sgn * c * 0.12f, dp.y + pv.y * sgn * c * 0.12f))
            }
        }
    }
    // a tag over the mover says what it is doing
    val tag = travelLabel(anim.kind, total)
    val col = when (anim.kind) { "dash" -> P.amber; "charge" -> P.crimson; "retreat" -> P.ash; else -> P.bone }
    val w = c * 0.2f * tag.length * 0.55f + c * 0.3f
    drawRect(Color(0xB0000000), Offset(here.x - w / 2, here.y - r - c * 0.62f), Size(w, c * 0.42f))
    text(paint, tag, here.x, here.y - r - c * 0.3f, c * 0.3f, col)
}

// ---------------------------------------------------------------- strikes

private fun DrawScope.sparks(at: Offset, c: Float, k: Float, n: Int, len: Float, col: Color, seed: Int, w: Float = 2f) {
    if (k <= 0f || k >= 1f) return
    for (i in 0 until n) {
        val ang = (i.toFloat() / n) * 2f * PI.toFloat() + rnd(seed, i) * 0.8f
        val d = Offset(cos(ang), sin(ang))
        val l = len * (0.6f + rnd(seed + 1, i) * 0.6f)
        drawLine(col.copy(alpha = 1f - k), at.plus2(d, l * k * 0.35f), at.plus2(d, l * k), w.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.flash(at: Offset, r: Float, k: Float, col: Color = FLASH) {
    if (k <= 0f || k >= 1f) return
    drawCircle(col.copy(alpha = 0.9f * (1f - k)), r * (0.5f + 0.7f * k), at)
    drawCircle(Color.White.copy(alpha = 0.9f * (1f - k)), r * 0.35f * (1f - k * 0.5f), at)
}

private fun DrawScope.tracer(from: Offset, to: Offset, k: Float, tail: Float, col: Color, w: Float) {
    val head = lerpO(from, to, k.coerceIn(0f, 1f))
    val tl = lerpO(from, to, (k - tail).coerceIn(0f, 1f))
    drawLine(col, tl, head, w.dp.toPx(), StrokeCap.Round)
    drawCircle(Color.White, (w * 0.9f).dp.toPx(), head)
}

private fun DrawScope.explosion(at: Offset, rad: Float, k: Float, fire: Boolean, gas: Boolean, seed: Int) {
    if (k <= 0f) return
    val core = if (gas) GAS else if (fire) FIRE else FLASH
    if (k < 1f) {
        drawCircle(core.copy(alpha = 0.55f * (1f - k)), rad * (0.35f + 0.65f * k), at)
        drawCircle(Color.White.copy(alpha = 0.8f * (1f - k)), rad * 0.3f * (1f - k), at)
        drawCircle(core.copy(alpha = 0.9f * (1f - k)), rad * (0.4f + 0.8f * k), at, style = Stroke(3.dp.toPx()))
        sparks(at, rad, k, 12, rad * 1.2f, if (gas) GAS else EMBER, seed)
    }
    if (gas) for (i in 0 until 6) {   // a green cloud that drifts and lingers
        val ang = i * 1.05f + k * 0.8f
        drawCircle(GAS.copy(alpha = 0.3f * (1f - k * 0.5f)), rad * (0.45f + 0.15f * rnd(seed, i)), Offset(at.x + cos(ang) * rad * 0.4f, at.y + sin(ang) * rad * 0.4f))
    }
}

private fun DrawScope.arcStroke(centre: Offset, radius: Float, startDeg: Float, sweepDeg: Float, col: Color, w: Float) {
    drawArc(col, startDeg, sweepDeg, false, Offset(centre.x - radius, centre.y - radius), Size(radius * 2, radius * 2), style = Stroke(w.dp.toPx(), cap = StrokeCap.Round))
}

private fun deg(u: Offset) = (kotlin.math.atan2(u.y, u.x) * 180f / PI.toFloat())

private fun DrawScope.crack(at: Offset, c: Float, k: Float, n: Int, seed: Int, col: Color) {
    if (k <= 0f) return
    for (i in 0 until n) {
        val ang = i * 2f * PI.toFloat() / n + rnd(seed, i) * 0.4f
        val d = Offset(cos(ang), sin(ang)); val pv = perp(d)
        val p = Path().apply {
            moveTo(at.x + d.x * c * 0.3f, at.y + d.y * c * 0.3f)
            for (s in 1..3) { val len = c * (0.3f + 0.4f * s * k); lineTo(at.x + d.x * len + pv.x * (rnd(seed + s, i) - 0.5f) * c * 0.3f, at.y + d.y * len + pv.y * (rnd(seed + s, i) - 0.5f) * c * 0.3f) }
        }
        drawPath(p, col.copy(alpha = 1f - 0.6f * k), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

internal fun DrawScope.drawStrikeFx(anim: Motion.Strike, view: ViewState, c: Float, t: Float, paint: Paint) {
    val am = view.models.firstOrNull { it.id == anim.actor } ?: return
    val bm = view.models.firstOrNull { it.id == anim.target } ?: return
    val fx = anim.fx
    val miss = anim.result == "MISS"
    val seed = anim.actor * 31 + anim.target
    // the two ends, as the tokens are drawn right now (the striker may be mid-swing)
    val a = fxCentre(am, view, anim, t).let { Offset(it.x * c, it.y * c) }
    val a0 = Offset((am.pos.x + 0.5f) * c, (am.pos.y + 0.5f) * c)
    val b0 = Offset((bm.pos.x + 0.5f) * c, (bm.pos.y + 0.5f) * c)
    val b = fxCentre(bm, view, anim, t).let { Offset(it.x * c, it.y * c) }
    val u = unit(a0, b0); val pv = perp(u)
    val ra = c * 0.38f * (am.baseMm.coerceAtLeast(25) / 25f); val rb = c * 0.38f * (bm.baseMm.coerceAtLeast(25) / 25f)
    val muzzle = a0.plus2(u, ra * 0.9f)
    val ti = impactAt(fx)
    val hit = t - ti          // time since the blow landed (negative before)
    val k = seg(t, ti, 1f)    // 0..1 over the aftermath
    // where a missed shot ends up: past the target and a little to one side
    val land = if (miss && fx.kind.ranged) b0.plus2(pv, rb * 1.1f).plus2(u, c * 1.3f) else b0.plus2(u, -rb * 0.6f)
    val col = if (fx.gas) GAS else if (fx.fire) FIRE else FLASH
    val heavyW = if (fx.heavy) 1.5f else 1f

    when (fx.kind) {
        AttackFx.PISTOL, AttackFx.RIFLE, AttackFx.SNIPER -> {
            val sniper = fx.kind == AttackFx.SNIPER
            val t0 = if (sniper) 0.38f else 0.05f
            if (sniper && t < t0) {   // the scope settles on the target
                val s = 1f - seg(t, 0f, t0)
                val rr = rb * (0.6f + 1.2f * s)
                drawCircle(P.crimson.copy(alpha = 0.9f), rr, b0, style = Stroke(1.5f.dp.toPx()))
                drawLine(P.crimson, Offset(b0.x - rr * 1.4f, b0.y), Offset(b0.x + rr * 1.4f, b0.y), 1.dp.toPx())
                drawLine(P.crimson, Offset(b0.x, b0.y - rr * 1.4f), Offset(b0.x, b0.y + rr * 1.4f), 1.dp.toPx())
            }
            val k1 = seg(t, t0, ti)
            if (t >= t0 && t < ti) tracer(muzzle, land, k1, if (sniper) 0.6f else 0.3f, if (fx.fire) FIRE else FLASH, (if (sniper) 1.5f else 2.5f) * heavyW)
            flash(muzzle, ra * (if (sniper) 1.4f else if (fx.kind == AttackFx.PISTOL) 0.7f else 1f) * heavyW, seg(t, t0, t0 + 0.12f))
            // powder smoke lingers at the muzzle
            val sm = seg(t, t0, t0 + 0.5f)
            if (sm in 0.01f..0.99f) drawCircle(Color(0xFFBBBBBB).copy(alpha = 0.35f * (1f - sm)), ra * (0.5f + sm), muzzle.plus2(u, ra * 0.4f * sm))
        }
        AttackFx.BURST -> {
            val n = fx.shots
            for (i in 0 until n) {
                val s0 = 0.04f + i * (0.45f / n); val s1 = s0 + 0.12f
                val spread = (rnd(seed, i) - 0.5f) * (if (miss) rb * 2.2f else rb * 0.9f)
                val end = (if (miss) land else b0).plus2(pv, spread)
                val kk = seg(t, s0, s1)
                if (kk > 0f && kk < 1f) tracer(muzzle, end, kk, 0.35f, if (fx.fire) FIRE else FLASH, 2f * heavyW)
                flash(muzzle, ra * 0.6f * heavyW, seg(t, s0, s0 + 0.05f))
                if (!miss) sparks(end, c, seg(t, s1, s1 + 0.1f), 4, c * 0.3f, EMBER, seed + i, 1.5f)
            }
        }
        AttackFx.SHOTGUN -> {
            val pellets = 9 * fx.shots
            val kk = seg(t, 0.05f, ti)
            for (i in 0 until pellets) {
                val sp = (rnd(seed, i) - 0.5f) * 2f
                val end = (if (miss) land else b0).plus2(pv, sp * rb * 1.3f)
                val p = lerpO(muzzle, end, kk)
                if (kk in 0.01f..0.99f) drawCircle(FLASH, 2.dp.toPx(), p)
            }
            if (kk > 0f) flash(muzzle, ra * 1.5f * heavyW, seg(t, 0.05f, 0.2f))
            if (!miss) sparks(b0, c, k * 2f, 10, c * 0.5f, EMBER, seed)
        }
        AttackFx.FLAME -> {
            val reach = seg(t, 0f, ti)
            val len = dist(muzzle, b0) * (if (miss) 1.15f else 1f)
            val n = 16
            for (i in 0 until n) {
                val f = i.toFloat() / n
                if (f > reach) break
                val wob = sin(t * 30f + i * 1.7f) * 0.18f * c
                val p = muzzle.plus2(u, len * f).plus2(pv, wob + (if (miss) f * rb * 0.9f else 0f))
                val rr = c * (0.08f + 0.35f * f)
                val fade = if (t > 0.8f) 1f - seg(t, 0.8f, 1f) else 1f
                drawCircle((if (fx.gas) GAS else FIRE).copy(alpha = 0.55f * fade), rr, p)
                drawCircle((if (fx.gas) Color(0xFFD6F0A0) else EMBER).copy(alpha = 0.6f * fade), rr * 0.5f, p)
            }
            if (!miss && hit > 0f) for (i in 0 until 5) {   // the target is left burning
                val p = b0.plus2(pv, (rnd(seed, i) - 0.5f) * rb * 1.4f).plus2(u, -(rnd(seed + 3, i)) * rb * 0.6f - sin(t * 24f + i) * 2f)
                drawCircle(FIRE.copy(alpha = 0.6f * (1f - k * 0.6f)), c * 0.14f, Offset(p.x, p.y - k * c * 0.35f * rnd(seed, i + 9)))
            }
        }
        AttackFx.GRENADE, AttackFx.SHELL -> {
            val shell = fx.kind == AttackFx.SHELL
            val kk = seg(t, if (shell) 0.08f else 0.05f, ti)
            val spot = if (miss) land.plus2(u, -c * 0.8f) else b0
            if (kk in 0.001f..0.999f) {
                val d = dist(muzzle, spot)
                val h = (if (shell) 0.9f else 0.55f) * c + d * (if (shell) 0.18f else 0.1f)
                val ground = lerpO(muzzle, spot, kk)
                val air = Offset(ground.x, ground.y - sin(PI * kk).toFloat() * h)
                drawCircle(Color.Black.copy(alpha = 0.25f), c * 0.12f, ground)   // its shadow on the ground
                if (shell) {
                    for (i in 1..6) { val kt = (kk - i * 0.025f).coerceAtLeast(0f); val gp = lerpO(muzzle, spot, kt); drawCircle(Color(0xFFAAAAAA).copy(alpha = 0.35f - i * 0.04f), c * (0.08f + 0.02f * i), Offset(gp.x, gp.y - sin(PI * kt).toFloat() * h)) }
                    drawCircle(Color(0xFF3A3A3A), c * 0.13f, air)
                } else {
                    drawCircle(Color(0xFF2F3A2A), c * 0.1f, air)
                    val ang = kk * 30f
                    drawLine(Color(0xFFCCCCCC), air, Offset(air.x + cos(ang) * c * 0.12f, air.y + sin(ang) * c * 0.12f), 2.dp.toPx())
                }
            }
            if (t < 0.2f) flash(muzzle, ra * (if (shell) 2.2f else 0.8f), seg(t, 0.08f, 0.2f))
            val rad = c * max(fx.blast, if (shell) 2 else 1).toFloat() * (if (miss) 0.55f else 1f)
            explosion(spot, rad, if (hit > 0f) seg(t, ti, 1f) else 0f, fx.fire, fx.gas, seed)
            if (shell && hit > 0f && hit < 0.25f) drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.1f * (1f - hit / 0.25f)), c * 40f, spot)   // the flash lights up the whole table for a moment
        }
        AttackFx.ARROW -> {
            val kk = seg(t, 0.05f, ti)
            val spot = if (miss) land else b0.plus2(u, -rb * 0.5f)
            if (kk in 0.001f..0.999f) {
                val d = dist(muzzle, spot)
                val h = c * 0.3f + d * 0.06f
                fun pt(q: Float): Offset { val g = lerpO(muzzle, spot, q); return Offset(g.x, g.y - sin(PI * q).toFloat() * h) }
                val head = pt(kk); val tail = pt((kk - 0.06f).coerceAtLeast(0f))
                val dir = unit(tail, head)
                drawLine(Color(0xFFBFA77A), tail.plus2(dir, -c * 0.2f), head, 2.dp.toPx(), StrokeCap.Round)
                drawLine(STEEL, head, head.plus2(dir, c * 0.12f), 3.dp.toPx(), StrokeCap.Round)
                val pvd = perp(dir)
                drawLine(P.bone, tail.plus2(dir, -c * 0.2f), tail.plus2(dir, -c * 0.32f).plus2(pvd, c * 0.08f), 1.5f.dp.toPx())
                drawLine(P.bone, tail.plus2(dir, -c * 0.2f), tail.plus2(dir, -c * 0.32f).plus2(pvd, -c * 0.08f), 1.5f.dp.toPx())
                if (fx.fire) drawCircle(FIRE.copy(alpha = 0.8f), c * 0.1f, head)
            }
            if (!miss) sparks(b0, c, k * 2f, 6, c * 0.35f, STEEL, seed)
            else if (hit > 0f) drawCircle(Color(0xFFB0856A).copy(alpha = 0.5f * (1f - k)), c * 0.25f * (1f + k), spot)
        }
        AttackFx.SPELL -> {
            val kk = seg(t, 0.05f, ti)
            val inferno = fx.fire
            val body = if (inferno) FIRE else HOLY
            if (kk in 0.001f..0.999f) {
                val p = lerpO(muzzle, if (miss) land else b0, kk)
                val rr = c * (0.15f + (if (inferno) 0.25f else 0.08f) * kk)
                for (i in 1..6) { val q = lerpO(muzzle, p, 1f - i * 0.12f); drawCircle(body.copy(alpha = 0.4f - i * 0.05f), rr * (1f - i * 0.1f), Offset(q.x + (rnd(seed, i) - 0.5f) * c * 0.2f, q.y + (rnd(seed + 1, i) - 0.5f) * c * 0.2f)) }
                drawCircle(body, rr, p)
                drawCircle(Color.White.copy(alpha = 0.9f), rr * 0.45f, p)
            }
            if (inferno) explosion(if (miss) land else b0, c * max(fx.blast, 2).toFloat(), if (hit > 0f) k else 0f, true, false, seed)
            else if (hit > 0f && !miss) {   // a holy burst in the shape of a cross
                val e = 1f - k
                drawLine(HOLY.copy(alpha = e), Offset(b0.x - c * (0.2f + 0.7f * k), b0.y), Offset(b0.x + c * (0.2f + 0.7f * k), b0.y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(HOLY.copy(alpha = e), Offset(b0.x, b0.y - c * (0.2f + 0.7f * k)), Offset(b0.x, b0.y + c * (0.2f + 0.7f * k)), 3.dp.toPx(), StrokeCap.Round)
            }
        }
        AttackFx.LASH, AttackFx.WHIP -> {
            val reach = seg(t, 0.04f, 0.3f)
            val end = lerpO(muzzle, if (miss) land else b0, reach)
            val d = dist(muzzle, end)
            val path = Path()
            val steps = 14
            for (i in 0..steps) {
                val f = i.toFloat() / steps
                val amp = sin(PI * f).toFloat() * c * 0.35f * (1f - reach * 0.7f) * (if (fx.kind == AttackFx.WHIP) 1.4f else 1f)
                val p = lerpO(muzzle, end, f).plus2(pv, sin(f * 9f + t * 20f) * amp * (if (d < 1f) 0f else 1f))
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, Color(0xFFCDB89A).copy(alpha = 1f - seg(t, 0.5f, 0.8f)), style = Stroke(2.5f.dp.toPx(), cap = StrokeCap.Round))
            flash(end, c * 0.5f, seg(t, 0.28f, 0.45f), Color.White)
        }
        // ---------------- melee
        AttackFx.STAB -> {
            for (s in 0..1) {
                val s0 = 0.1f + 0.2f * s; val kk = seg(t, s0, s0 + 0.16f)
                if (kk in 0.01f..0.99f) drawLine(STEEL.copy(alpha = 1f - kk * 0.4f), a.plus2(u, ra * 0.4f), lerpO(a.plus2(u, ra * 0.4f), b0.plus2(u, -rb * 0.5f), kk), 3.dp.toPx(), StrokeCap.Round)
                if (!miss) sparks(b0.plus2(u, -rb * 0.4f), c, seg(t, s0 + 0.12f, s0 + 0.32f), 5, c * 0.4f, BLOOD, seed + s, 2f)
            }
        }
        AttackFx.SLASH -> {
            val sweep = seg(t, 0.1f, 0.38f)
            val base = deg(Offset(-u.x, -u.y))
            val rad = if (miss) rb * 1.9f else rb * 1.35f
            if (sweep > 0f) arcStroke(b0, rad, base - 75f, 150f * sweep, (if (fx.fire) FIRE else STEEL).copy(alpha = (if (miss) 0.45f else 0.95f) * (1f - seg(t, 0.55f, 0.9f))), 4f)
            if (sweep > 0.4f) arcStroke(b0, rad * 0.88f, base - 60f, 120f * sweep, Color.White.copy(alpha = 0.5f * (1f - seg(t, 0.5f, 0.8f))), 2f)
            if (!miss && hit > 0f) { val e = 1f - seg(t, ti + 0.1f, 0.95f); drawLine(BLOOD.copy(alpha = e), b0.plus2(pv, -rb).plus2(u, rb * 0.6f), b0.plus2(pv, rb).plus2(u, -rb * 0.6f), 3.dp.toPx(), StrokeCap.Round) }
        }
        AttackFx.CLEAVE -> {
            if (t < 0.4f) drawCircle((if (fx.fire) FIRE else P.gold).copy(alpha = 0.35f * bump(t, 0f, 0.45f)), ra * 1.4f, a, style = Stroke(3.dp.toPx()))   // the wind-up
            val sweep = seg(t, 0.38f, 0.55f)
            val base = deg(Offset(-u.x, -u.y))
            val rad = if (miss) rb * 2.1f else rb * 1.4f
            if (sweep > 0f) {
                arcStroke(b0, rad, base - 80f, 160f * sweep, (if (fx.fire) FIRE else STEEL).copy(alpha = (if (miss) 0.5f else 1f) * (1f - seg(t, 0.7f, 1f))), 6.5f)
                arcStroke(b0, rad * 0.85f, base - 65f, 130f * sweep, Color.White.copy(alpha = 0.55f * (1f - seg(t, 0.65f, 0.95f))), 2.5f)
            }
            if (!miss && hit > 0f) {
                drawCircle(Color(0xFFB0856A).copy(alpha = 0.6f * (1f - k)), rb * (0.8f + 1.4f * k), b0, style = Stroke(4.dp.toPx()))
                for (i in -1..1) drawLine(BLOOD.copy(alpha = 1f - seg(t, 0.8f, 1f)), b0.plus2(pv, -rb + i * rb * 0.35f).plus2(u, rb * 0.7f), b0.plus2(pv, rb + i * rb * 0.35f).plus2(u, -rb * 0.7f), 3.dp.toPx(), StrokeCap.Round)
            }
        }
        AttackFx.THRUST -> {
            val kk = seg(t, 0.15f, 0.42f)
            if (kk > 0f) {
                val tip = lerpO(a.plus2(u, ra), b0.plus2(u, -rb * 0.6f), kk)
                val tail = a.plus2(u, ra * 0.3f)
                val fade = 1f - seg(t, 0.62f, 0.9f)
                drawLine(Color(0xFF9A7B4F).copy(alpha = fade), tail, tip, 3.5f.dp.toPx(), StrokeCap.Round)   // the shaft
                drawLine(STEEL.copy(alpha = fade), tip, tip.plus2(u, c * 0.22f), 4.5f.dp.toPx(), StrokeCap.Round)   // the point
            }
            if (!miss) { sparks(b0.plus2(u, -rb * 0.5f), c, seg(t, ti, ti + 0.25f), 6, c * 0.45f, BLOOD, seed, 2f); flash(b0.plus2(u, -rb * 0.5f), c * 0.3f, seg(t, ti, ti + 0.12f), Color.White) }
        }
        AttackFx.BLUDGEON -> {
            val sweep = seg(t, 0.3f, 0.5f)
            val base = deg(Offset(-u.x, -u.y)) - 90f
            if (sweep > 0f) arcStroke(b0, rb * 1.25f, base - 55f, 110f * sweep, Color(0xFFCDB89A).copy(alpha = (if (miss) 0.45f else 0.95f) * (1f - seg(t, 0.62f, 0.95f))), 5f)
            if (!miss && hit > 0f) { drawCircle(P.bone.copy(alpha = 0.7f * (1f - k)), rb * (0.5f + 0.9f * k), b0, style = Stroke(3.dp.toPx())); sparks(b0, c, k, 7, c * 0.5f, P.bone, seed, 2.5f) }
        }
        AttackFx.SMASH -> {
            if (t < 0.4f) {   // gathering strength
                val g = bump(t, 0f, 0.45f)
                drawCircle(P.gold.copy(alpha = 0.5f * g), ra * (1.6f - 0.5f * g), a, style = Stroke(3.dp.toPx()))
                drawCircle(P.gold.copy(alpha = 0.18f * g), ra * 1.3f, a)
            }
            val impact = if (miss) b0.plus2(u, -rb * 0.9f).plus2(pv, rb * 0.8f) else b0.plus2(u, -rb * 0.4f)
            if (hit > 0f) {
                drawCircle(Color(0xFFB0856A).copy(alpha = 0.7f * (1f - k)), c * (0.4f + 2.1f * k), impact, style = Stroke(5.dp.toPx()))   // the shockwave
                drawCircle(Color(0xFFB0856A).copy(alpha = 0.4f * (1f - k)), c * (0.2f + 1.2f * k), impact, style = Stroke(3.dp.toPx()))
                crack(impact, c, k, 7, seed, Color(0xFF2B2118))
                for (i in 0 until 6) drawCircle(Color(0xFF9C7B5C).copy(alpha = 0.55f * (1f - k)), c * (0.1f + 0.22f * k), Offset(impact.x + (rnd(seed, i) - 0.5f) * c * 2f * k, impact.y + (rnd(seed + 5, i) - 0.5f) * c * 2f * k))
            }
        }
        AttackFx.CLAWS -> {
            for (s in 0..2) {
                val s0 = 0.08f + 0.16f * s; val kk = seg(t, s0, s0 + 0.14f)
                if (kk <= 0f) continue
                val off = (s - 1) * 0.35f
                val p0 = b0.plus2(pv, -rb * 0.9f).plus2(u, rb * 0.8f - off * c * 0.3f)
                val p1 = b0.plus2(pv, rb * 0.9f).plus2(u, -rb * 0.8f - off * c * 0.3f)
                drawLine((if (miss) P.ash else BLOOD).copy(alpha = (1f - seg(t, 0.6f, 0.95f)) * 0.95f), p0, lerpO(p0, p1, kk), 3.dp.toPx(), StrokeCap.Round)
                if (!miss && kk >= 1f) sparks(b0, c, seg(t, s0 + 0.14f, s0 + 0.34f), 4, c * 0.3f, BLOOD, seed + s, 1.5f)
            }
        }
    }

    // the result: a ring where the blow landed, then its name rising from the target
    if (hit > 0f) {
        val e = k
        val ring = when (anim.result) { "MISS" -> P.ash; "NO EFFECT", "MINOR HIT" -> P.amber; else -> Color(0xFFFF4B3E) }
        if (!miss) drawCircle(ring.copy(alpha = (1f - e) * 0.5f), rb * (0.5f + e * 1.1f * (if (fx.heavy) 1.4f else 1f)), b)
        if (anim.result == "DOWN" || anim.result == "OUT OF ACTION") drawCircle(ring.copy(alpha = (1f - e) * 0.8f), rb * (0.9f + e * 1.8f), b, style = Stroke(3.dp.toPx()))
        text(paint, anim.result, b.x, b.y - c * (0.7f + e * 0.7f), c * 0.42f, ring.copy(alpha = 1f - e * 0.7f))
    }
}

// ---------------------------------------------------------------- spells and special actions

internal fun DrawScope.drawSpecialFx(anim: Motion.Special, view: ViewState, c: Float, t: Float, paint: Paint) {
    val am = view.models.firstOrNull { it.id == anim.actor } ?: return
    val bm = if (anim.target >= 0) view.models.firstOrNull { it.id == anim.target } else null
    val a = cellCentre(am.pos, c)
    val b = bm?.let { cellCentre(it.pos, c) }
    val at = b ?: a                     // where the effect lands: the target, or the caster itself
    val r = c * 0.38f * (am.baseMm.coerceAtLeast(25) / 25f)
    val rt = c * 0.38f * ((bm ?: am).baseMm.coerceAtLeast(25) / 25f)
    val seed = anim.actor * 17 + anim.target
    val fade = 1f - seg(t, 0.7f, 1f)
    val toward = if (b != null && b != a) unit(a, b) else Offset(0f, -1f)
    val beam = if (b != null && b != a) seg(t, 0.05f, 0.45f) else 0f

    when (anim.fx) {
        SpecialFx.GENERIC -> {
            drawCircle(P.blue.copy(alpha = (1f - t) * 0.9f), r + c * 0.9f * t, a, style = Stroke(3.dp.toPx()))
            drawCircle(P.blue.copy(alpha = (1f - t) * 0.5f), r + c * 0.45f * t, a, style = Stroke(2.dp.toPx()))
            if (b != null) drawLine(P.blue.copy(alpha = fade * 0.7f), a, lerpO(a, b, beam), 2.dp.toPx(), StrokeCap.Round)
        }
        SpecialFx.CURSE -> {
            // dark tendrils crawl to the target and squeeze it
            for (i in 0 until 4) {
                val path = Path(); val steps = 12
                for (s in 0..steps) {
                    val f = s.toFloat() / steps
                    val p = lerpO(a, at, f * (if (b != null) beam else 0f)).plus2(perp(toward), sin(f * 7f + t * 12f + i * 1.7f) * c * 0.3f * sin(PI * f).toFloat())
                    if (s == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                if (b != null) drawPath(path, VIOLET.copy(alpha = 0.8f * fade), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
            val sq = seg(t, 0.4f, 0.85f)
            drawCircle(VIOLET.copy(alpha = 0.8f * (1f - sq) * (if (b != null) 1f else 0f) + 0.0f), rt * (2.2f - 1.4f * sq), at, style = Stroke(3.dp.toPx()))
            if (b == null) { drawCircle(VIOLET.copy(alpha = (1f - t) * 0.9f), r + c * 1.0f * t, a, style = Stroke(3.dp.toPx())); arcStroke(a, r + c * 0.5f * t, t * 360f, 100f, VIOLET.copy(alpha = fade), 3f) }
            sparks(at, c, seg(t, 0.5f, 1f), 8, c * 0.8f, VIOLET, seed)
        }
        SpecialFx.BLESS -> {
            if (b != null) drawLine(HOLY.copy(alpha = 0.5f * fade), a, lerpO(a, b, beam), 6.dp.toPx(), StrokeCap.Round)
            val up = seg(t, 0.15f, 0.9f)
            drawOval(HOLY.copy(alpha = 0.9f * fade), Offset(at.x - rt * 0.8f, at.y - rt - c * 0.55f * up - c * 0.15f), Size(rt * 1.6f, rt * 0.5f), style = Stroke(3.dp.toPx()))   // a halo rising
            for (i in 0 until 8) {
                val x = at.x + (rnd(seed, i) - 0.5f) * rt * 2.2f
                val y = at.y + rt - ((t * 1.2f + rnd(seed + 1, i)) % 1f) * c * 1.8f
                drawCircle(HOLY.copy(alpha = 0.85f * fade), c * 0.05f, Offset(x, y))
                drawLine(HOLY.copy(alpha = 0.5f * fade), Offset(x, y), Offset(x, y + c * 0.25f), 1.5f.dp.toPx())
            }
            drawCircle(HOLY.copy(alpha = 0.18f * fade), rt * 1.5f, at)
        }
        SpecialFx.HEAL -> {
            val g = Color(0xFF6FCF7A)
            drawCircle(g.copy(alpha = (1f - t) * 0.7f), rt + c * 0.8f * t, at, style = Stroke(3.dp.toPx()))
            for (i in 0 until 4) {
                val x = at.x + (rnd(seed, i) - 0.5f) * rt * 1.8f
                val y = at.y + rt * 0.3f - ((t + rnd(seed + 1, i)) % 1f) * c * 1.4f
                val s = c * 0.12f
                drawLine(g.copy(alpha = fade), Offset(x - s, y), Offset(x + s, y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(g.copy(alpha = fade), Offset(x, y - s), Offset(x, y + s), 3.dp.toPx(), StrokeCap.Round)
            }
            if (b != null) drawLine(g.copy(alpha = 0.5f * fade), a, lerpO(a, b, beam), 2.dp.toPx(), StrokeCap.Round)
        }
        SpecialFx.AIM -> {
            val s = 1f - smooth(seg(t, 0f, 0.7f))
            val rr = r * (0.9f + 1.5f * s)
            val ang = s * 90f
            drawCircle(P.crimson.copy(alpha = fade), rr, a, style = Stroke(2.dp.toPx()))
            for (i in 0 until 4) {
                val d = Offset(cos((ang + i * 90f) * PI.toFloat() / 180f), sin((ang + i * 90f) * PI.toFloat() / 180f))
                drawLine(P.crimson.copy(alpha = fade), a.plus2(d, rr * 0.55f), a.plus2(d, rr * 1.3f), 2.dp.toPx(), StrokeCap.Round)
            }
            drawCircle(P.crimson.copy(alpha = fade), 2.5f.dp.toPx(), a)
        }
        SpecialFx.COMMAND -> {
            // sound waves roll out from the caster, towards the target when there is one
            val base = if (b != null) deg(toward) else 0f
            for (i in 0 until 3) {
                val f = seg(t, i * 0.15f, i * 0.15f + 0.5f)
                if (f <= 0f || f >= 1f) continue
                val rr = r + c * (0.4f + 0.9f * f)
                if (b != null) arcStroke(a, rr, base - 40f, 80f, P.amber.copy(alpha = 1f - f), 3f)
                else arcStroke(a, rr, 0f, 360f, P.amber.copy(alpha = 1f - f), 3f)
            }
            if (b != null) { drawCircle(P.amber.copy(alpha = 0.6f * fade * beam), rt + 4.dp.toPx(), at, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f)))); text(paint, "!", at.x, at.y - rt - c * 0.4f * (1f + 0.3f * t), c * 0.6f, P.amber.copy(alpha = fade)) }
        }
        SpecialFx.BLOOD -> {
            drawCircle(BLOOD.copy(alpha = (1f - t) * 0.6f), r + c * 0.9f * t, a, style = Stroke(3.dp.toPx()))
            for (i in 0 until 9) {
                val x = at.x + (rnd(seed, i) - 0.5f) * (if (b != null) rt * 2f else c * 2.6f)
                val f = ((t * 1.3f + rnd(seed + 1, i)) % 1f)
                val y = at.y - c * 1.3f + f * c * 1.6f
                drawLine(BLOOD.copy(alpha = fade), Offset(x, y - c * 0.2f), Offset(x, y), 2.dp.toPx(), StrokeCap.Round)
                drawCircle(BLOOD.copy(alpha = fade), c * 0.06f, Offset(x, y))
            }
            if (b != null) drawLine(BLOOD.copy(alpha = 0.5f * fade), a, lerpO(a, b, beam), 2.dp.toPx(), StrokeCap.Round)
        }
        SpecialFx.GAZE -> {
            // an eye opens over the caster and a beam of dread reaches the target
            val open = smooth(seg(t, 0f, 0.3f)) * (1f - seg(t, 0.8f, 1f))
            val eye = Offset(a.x, a.y - r - c * 0.5f)
            drawOval(VIOLET.copy(alpha = open), Offset(eye.x - c * 0.35f, eye.y - c * 0.16f * open), Size(c * 0.7f, c * 0.32f * open), style = Stroke(2.5f.dp.toPx()))
            drawCircle(P.crimson.copy(alpha = open), c * 0.09f * open, eye)
            if (b != null) {
                val w = 3f + sin(t * 40f) * 1.5f
                drawLine(VIOLET.copy(alpha = 0.85f * fade), eye, lerpO(eye, at, beam), w.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.7f * fade), eye, lerpO(eye, at, beam), 1.2f.dp.toPx(), StrokeCap.Round)
                if (beam >= 1f) drawCircle(VIOLET.copy(alpha = 0.7f * fade), rt * (1.8f - seg(t, 0.45f, 0.9f)), at, style = Stroke(3.dp.toPx()))
            }
        }
        SpecialFx.PORTAL -> {
            // a whirl closes where the model was and, when it is taken somewhere, opens where it arrives
            val close = seg(t, 0f, 0.5f); val open = seg(t, 0.4f, 1f)
            val violetCyan = Color(0xFF7CD6FF)
            for (i in 0 until 3) {
                arcStroke(a, r * (1.8f - 1.5f * close) * (1f - i * 0.18f), t * 540f + i * 120f, 220f, VIOLET.copy(alpha = 1f - close * 0.8f), 3f)
            }
            if (b != null) for (i in 0 until 3) arcStroke(b, rt * (0.3f + 1.6f * open) * (1f - i * 0.18f), -t * 540f + i * 120f, 220f, violetCyan.copy(alpha = (1f - open) * 0.9f + 0.1f), 3f)
            else drawCircle(violetCyan.copy(alpha = (1f - t) * 0.6f), r * (1f + t), a, style = Stroke(2.dp.toPx()))
        }
        SpecialFx.LIGHT -> {
            val flashK = bump(t, 0f, 0.5f)
            for (i in 0 until 10) {
                val ang = i * 2f * PI.toFloat() / 10f + t
                val d = Offset(cos(ang), sin(ang))
                drawLine(HOLY.copy(alpha = 0.6f * flashK), a.plus2(d, r), a.plus2(d, r + c * 0.9f * flashK), 2.dp.toPx(), StrokeCap.Round)
            }
            if (b != null) {
                drawLine(HOLY.copy(alpha = 0.55f * fade), a, lerpO(a, b, beam), 9.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.9f * fade), a, lerpO(a, b, beam), 3.dp.toPx(), StrokeCap.Round)
                if (beam >= 1f) { drawCircle(Color.White.copy(alpha = 0.55f * fade), rt * (1f + 1.2f * seg(t, 0.4f, 0.8f)), at); drawCircle(HOLY.copy(alpha = fade), rt * (1f + 1.8f * seg(t, 0.4f, 0.9f)), at, style = Stroke(3.dp.toPx())) }
            } else drawCircle(Color.White.copy(alpha = 0.4f * flashK), r * 2f, a)
        }
        SpecialFx.DEVOUR -> {
            // jaws close over the target
            val close = smooth(seg(t, 0.1f, 0.6f))
            val gap = rt * (1.6f - 1.25f * close)
            val dark = Color(0xFF3A0D12)
            for (side in listOf(-1f, 1f)) {
                val y = at.y + side * gap
                drawLine(dark.copy(alpha = fade), Offset(at.x - rt * 1.3f, y), Offset(at.x + rt * 1.3f, y), 4.dp.toPx(), StrokeCap.Round)
                for (i in -2..2) {
                    val x = at.x + i * rt * 0.5f
                    drawLine(P.bone.copy(alpha = fade), Offset(x, y), Offset(x, y - side * c * 0.22f), 2.5f.dp.toPx(), StrokeCap.Round)
                }
            }
            if (close >= 1f) sparks(at, c, seg(t, 0.6f, 1f), 8, c * 0.7f, BLOOD, seed)
        }
        SpecialFx.DIG -> {
            // earth is thrown up round the caster
            for (i in 0 until 10) {
                val ang = i * 2f * PI.toFloat() / 10f
                val f = seg(t, 0f, 0.8f)
                val d = Offset(cos(ang), sin(ang))
                val p = a.plus2(d, r * 0.8f + c * 0.5f * f)
                drawCircle(Color(0xFF8B6B4A).copy(alpha = (1f - f) * 0.8f), c * 0.09f, Offset(p.x, p.y - sin(PI * f).toFloat() * c * 0.4f))
            }
            drawOval(Color(0xFF6B5238).copy(alpha = fade * 0.7f), Offset(a.x - r * 0.9f, a.y + r * 0.3f), Size(r * 1.8f, r * 0.7f))
        }
        SpecialFx.TORTURE -> {
            for (i in 0 until 3) {
                val s0 = 0.1f + i * 0.2f; val kk = seg(t, s0, s0 + 0.12f)
                if (kk <= 0f) continue
                val off = (i - 1) * rt * 0.5f
                drawLine(BLOOD.copy(alpha = fade), at.plus2(perp(toward), off - rt).plus2(toward, -rt), lerpO(at.plus2(perp(toward), off - rt).plus2(toward, -rt), at.plus2(perp(toward), off + rt).plus2(toward, rt), kk), 3.dp.toPx(), StrokeCap.Round)
            }
            sparks(at, c, seg(t, 0.3f, 1f), 8, c * 0.6f, BLOOD, seed)
            if (b != null) drawLine(P.ash.copy(alpha = 0.6f * fade), a, lerpO(a, b, beam), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        SpecialFx.RAM -> {
            // a wedge of force shoves ahead of the caster
            val f = seg(t, 0f, 0.6f)
            val tip = a.plus2(toward, r + c * 1.4f * f)
            val pv = perp(toward)
            drawLine(P.amber.copy(alpha = fade), tip, tip.plus2(toward, -c * 0.7f).plus2(pv, c * 0.45f), 4.dp.toPx(), StrokeCap.Round)
            drawLine(P.amber.copy(alpha = fade), tip, tip.plus2(toward, -c * 0.7f).plus2(pv, -c * 0.45f), 4.dp.toPx(), StrokeCap.Round)
            drawCircle(P.amber.copy(alpha = (1f - f) * 0.8f), r + c * 1.2f * f, a, style = Stroke(3.dp.toPx()))
            crack(a.plus2(toward, r + c * 1.2f), c, seg(t, 0.5f, 1f), 5, seed, Color(0xFF2B2118))
        }
        SpecialFx.ELEMENT -> {
            val cols = listOf(Color(0xFF7CD6FF), P.amber, Color(0xFF9CCB5A))
            for (i in 0 until 3) arcStroke(a, r + c * (0.25f + 0.2f * i) * (0.6f + t), t * 400f + i * 120f, 100f, cols[i].copy(alpha = fade), 3.5f)
            drawCircle(Color.White.copy(alpha = 0.25f * bump(t, 0f, 0.6f)), r * 1.4f, a)
        }
    }
}
