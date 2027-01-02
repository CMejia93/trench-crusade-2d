package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.play.BaseContacts
import tc.engine.play.BaseSpot
import tc.engine.play.DragSnap
import tc.engine.play.FxPose
import tc.engine.play.GhostPath
import tc.engine.play.ModelView
import tc.engine.play.Preview
import tc.engine.play.Prompt
import tc.engine.play.RangeShape
import tc.engine.play.TableSprites
import tc.engine.play.V3
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.i18n.Tr

// MOVE-14 M3 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): the Move, Dash and Retreat ranges as smooth shapes, the ghosts of the model, the
// movement line between them and its ruler. What both views draw is worked out here; the 3D table draws it in HdBoard.kt and TableRenderer.kt.

/** A range on the map: its border [loops] (hundredths of an inch, even-odd), solid for a Move and a Retreat, dashed for a Dash. */
internal data class RangeArea(val kind: Overlay, val loops: List<List<Pt>>) {
    val color: Color get() = if (kind == Overlay.MOVE) P.blue else if (kind == Overlay.PICKED) P.gold else if (kind == Overlay.RETREAT) P.crimson else P.amber
    val dashed: Boolean get() = kind == Overlay.DASH
}

/** The ranges shown; [points]: the only points a bound Dash may end on; [climbs]: where a refused climb crosses the edge of the range (MOVE-13). */
internal data class RangeDraw(val areas: List<RangeArea>, val points: List<Pt> = emptyList(), val climbs: List<Pt> = emptyList(), val aim: AimLine? = null,
    /** APP-189: how far the weapons, spells or Charge reach while a target is chosen; APP-190: the measuring tape. */
    val rings: List<ReachRing> = emptyList(), val tape: TapeDraw? = null)

/**
 * APP-167: the line of a ranged attack from the active model to its target (or to the point aimed at), in inches on the table: [mark] is where Long Range
 * begins on it (half the weapon's range from the base's edge; null when the line ends before), [label] reads "9.5" / 24"" (with "long range" after it
 * at Long Range) and [halfRange] / [range] are the two rings the Eye view draws round the shooter.
 */
internal data class AimLine(val ax: Double, val ay: Double, val bx: Double, val by: Double, val mark: Pair<Double, Double>?, val label: String, val long: Boolean, val range: Int?) {
    val halfRange: Double? get() = range?.let { it / 2.0 }
}

/** The aim line of [a] to ([bx], [by]); [gap] is the distance the attack is measured by (base to base, or to the point), [long] what the odds use. */
internal fun aimLine(a: ModelView, bx: Double, by: Double, gap: Double, range: Int?, long: Boolean): AimLine {
    val ax = a.atX.toDouble(); val ay = a.atY.toDouble()
    val len = kotlin.math.hypot(bx - ax, by - ay)
    val markAt = range?.let { it / 2.0 + a.baseMm / 50.8 }   // the half range is counted from the edge of the attacker's base (radius = baseMm / 2 mm, in inches)
    val mark = if (markAt != null && len > markAt) Pair(ax + (bx - ax) * markAt / len, ay + (by - ay) * markAt / len) else null
    val g = Tr.num(JMath.round(gap * 10) / 10.0)
    val dist = if (range != null) Tr.t("ui.map.aim.dist", "gap" to g, "range" to range) else "$g\""
    return AimLine(ax, ay, bx, by, mark, if (long) dist + " · " + Tr.t("ui.map.aim.long") else dist, long, range)
}

/** The 2D line: gold up to the Long Range mark, amber beyond it, and a short tick across it at the mark. */
internal fun DrawScope.drawAimLine(l: AimLine, c: Float) {
    val a = Offset(l.ax.toFloat(), l.ay.toFloat()) * c; val b = Offset(l.bx.toFloat(), l.by.toFloat()) * c
    val dash = PathEffect.dashPathEffect(floatArrayOf(c * 0.3f, c * 0.2f))
    val w = maxOf(2f, c * 0.07f)
    val m = l.mark?.let { Offset(it.first.toFloat(), it.second.toFloat()) * c }
    drawLine((if (m == null && l.long) P.amber else P.gold).copy(alpha = 0.9f), a, m ?: b, w, pathEffect = dash)
    if (m != null) {
        drawLine(P.amber.copy(alpha = 0.9f), m, b, w, pathEffect = dash)
        val d = b - a; val n = kotlin.math.hypot(d.x.toDouble(), d.y.toDouble()).toFloat().coerceAtLeast(1e-3f)
        val k = Offset(-d.y / n, d.x / n) * (c * 0.25f)
        drawLine(P.amber, m - k, m + k, w * 1.3f)
    }
}

/**
 * What the active model can reach in the mode that is on, or null with it off (APP-260). One range at a time (APP-259): a Retreat is not
 * drawn beside a Move or Dash. MOVE-29: a refused climb is marked only where a model could stand ([stood]): a tap on a wall says why, or every wall would be striped.
 */
internal fun rangeOf(p: Prompt.PickAction, mode: MoveCtl, stood: (Pos) -> Boolean = { true }): RangeDraw? {
    if (mode == MoveCtl.OFF) return null
    val r = p.reach
    val dash = mode == MoveCtl.DASH
    val retreat = mode == MoveCtl.RETREAT
    val own = when { dash -> RangeArea(Overlay.DASH, r.dash); retreat -> RangeArea(Overlay.RETREAT, r.retreat); else -> RangeArea(Overlay.MOVE, r.move) }
    val areas = listOf(own).filter { it.loops.isNotEmpty() }
    val cells = (if (dash) p.dashCells else if (retreat) p.retreatCells else p.moveCells) + p.active.pos
    return RangeDraw(areas, if (dash) r.dashPoints else emptyList(), RangeShape.climbMarks(blockedClimbs(p, dash).keys.filterTo(HashSet(), stood), cells))
}

/** The Move range of a unit looked at before it is activated. */
internal fun rangeOf(p: Preview): RangeDraw? = if (p.reach.isEmpty()) null else RangeDraw(listOf(RangeArea(Overlay.MOVE, p.reach)))

/** MOVE-13: the refused climbs of the mode on (Dash or Move), each with its reason in words. */
internal fun blockedClimbs(p: Prompt.PickAction, dashOn: Boolean): Map<Pos, String> = if (dashOn) p.reach.dashBlocked else p.reach.moveBlocked

/**
 * APP-312: the line of a FLYING model's [travel] on the 3D table (inches): samples of the very way the figure will be played (TravelWay: an arc over what
 * it crosses, level under a roof or a deck), evenly spaced along the ground, a point about every [FLIGHT_STEP] inches.
 */
internal fun flightLine(board: Board, travel: Motion.Travel, model: ModelView): List<V3> {
    val line = if (travel.pts.size > 1) travel.pts else travel.path.map { Pt.centreOf(it) }
    val n = maxOf(FLIGHT_POINTS, kotlin.math.ceil(line.zipWithNext { a, b -> a.distTo(b) }.sum() / FLIGHT_STEP).toInt())
    val way = FxPose.way(board, travel, model.baseMm, model.heightMm, flying = true)
    return (0..n).map { i -> way.at(i.toFloat() / n).let { V3(it.x.toDouble(), it.y.toDouble(), it.z.toDouble()) } }
}
private const val FLIGHT_POINTS = 24
private const val FLIGHT_STEP = 0.25

/** APP-312: the point of [RouteDraw.flight] where plain movement ends: at the same share of its length as the first [RouteDraw.split] cells are of the route's. */
internal fun flightSplit(r: RouteDraw): Int {
    val legs = (listOf(r.start) + r.cells).zipWithNext { a, b -> Pt.centreOf(a).distTo(Pt.centreOf(b)).toDouble() }
    val all = legs.sum()
    return if (all <= 0.0) r.flight.lastIndex else kotlin.math.round(legs.take(r.split).sum() / all * r.flight.lastIndex).toInt()
}

/** The path being laid, for both views: the model whose ghosts stand on it, the ladders on its line and the ruler's words. */
internal class PathDraw(val model: ModelView, val path: GhostPath, board: Board, models: List<ModelView> = emptyList()) {
    /** APP-292: where the ghost under the finger, else the last one, touches a base or terrain; none when it is out of reach. */
    val contacts: List<Pt> by lazy {
        val i = path.held ?: path.ghosts.lastIndex
        val g = path.ghosts.getOrNull(i)?.takeIf { path.held != null || i < path.good } ?: return@lazy emptyList()
        BaseContacts.of(board, models, model.id, g, model.baseMm, model.heightMm)
    }
    val cells: List<Pos> = path.view?.let { v -> FxPose.stretches(v.line).map { it.first }.fold(ArrayList<Pos>()) { l, p -> if (l.lastOrNull() != p) l += p; l } } ?: emptyList()
    val ladders: List<Pair<Pos, Pos>> = board.laddersOn(cells)
    /** "5.6 of 8 · height 3"" (APP-205: where the last ghost in reach would stand), and for a Dash that still has its roll to make "Dash (Risky 72%) · 5.6 of 6 · height 0"". */
    val ruler: String = path.view?.let { v ->
        val roll = if (path.dash) v.tests.firstOrNull() else null
        if (roll == null) v.ruler else Tr.t("ui.map.ruler.dash", "chance" to Tr.pct(roll.chance, 0), "ruler" to v.ruler)
    }?.let { r -> listOfNotNull(r, path.ghosts.getOrNull(path.good - 1)?.let { heightText(board, it.cell, model.baseMm, model.heightMm) }).joinToString(" · ") } ?: ""
    /** Middle of each leg and its length in words; none for a single leg, whose length the ruler gives. */
    val legLabels: List<Pair<Offset, String>> = path.view?.takeIf { it.legs.size > 1 }?.let { v ->
        v.legLines.mapIndexed { i, l -> midOf(l) to v.legText(i) + "\"" }
    } ?: emptyList()
    /** The line as one motion, and its length inside each cell it crosses. */
    private val walk by lazy { Motion.Travel(model.id, cells, "move", path.view!!.line) }
    private val crossed by lazy { FxPose.stretches(path.view!!.line) }
    private val length by lazy { crossed.sumOf { it.second.toDouble() }.toFloat() }
    private fun onLine(s: Float): Offset = FxPose.along(walk, s / length).let { (x, y) -> Offset(x, y) }
    /** APP-295: a gap the line goes over: the stretches of [crossed] at its two edges, and where (inches along the line) it leaves the one and comes to the other. */
    private class Span(val near: Int, val far: Int, val s0: Float, val s1: Float, val jump: Boolean)
    private val spans: List<Span> by lazy {
        val out = ArrayList<Span>(); var next = 0
        fun at(c: Pos, from: Int) = (from until crossed.size).firstOrNull { crossed[it].first.let { p -> p.x == c.x && p.y == c.y } }
        for (h in path.view!!.hops) {
            val far = at(h.from, next)?.let { at(h.to, it + 1) } ?: continue
            val near = (next until far).last { crossed[it].first.let { p -> p.x == h.from.x && p.y == h.from.y } }
            val s0 = (0..near).sumOf { crossed[it].second.toDouble() }.toFloat()
            out += Span(near, far, s0, s0 + (near + 1 until far).sumOf { crossed[it].second.toDouble() }.toFloat(), h.jump)
            next = far
        }
        out
    }
    /** The movement line on the 2D map (inches). APP-295: a jump is a low curve to one side, a fifth of its length, since the map has no heights to draw it with. */
    val flat: List<Offset> by lazy {
        val line = path.view?.line?.takeIf { it.size > 1 } ?: return@lazy emptyList()
        val out = ArrayList<Offset>(); var s = 0f; var k = 0
        val jumps = spans.filter { it.jump }
        for ((i, p) in line.withIndex()) {
            if (i > 0) s += line[i - 1].distTo(p).toFloat()
            while (k < jumps.size && jumps[k].s0 <= s) {
                val j = jumps[k++]; val a = onLine(j.s0); val b = onLine(j.s1); val side = Offset(a.y - b.y, b.x - a.x) * (4 * JUMP_SIDE)
                for (n in 0..JUMP_POINTS) { val u = n.toFloat() / JUMP_POINTS; out += a + (b - a) * u + side * (u * (1 - u)) }
            }
            if (jumps.none { s > it.s0 && s < it.s1 }) out += p.inches()
        }
        out
    }
    /** The movement line on the ground for the 3D table, level inside each cell and straight up or down at its sides (inches). APP-295: an arc over a gap that is jumped, straight over one stepped across. APP-312: a FLYING model's is its flight ([flightLine]), one arc over all its ghosts. */
    val ground: List<V3> by lazy {
        if ((path.view?.line?.size ?: 0) < 2) return@lazy emptyList()
        if (model.flying) return@lazy flightLine(board, walk, model)
        fun height(i: Int): Double = crossed[i].first.let { cell -> (if (board.inBounds(cell)) cell else cell.flat).let { if (board.inBounds(it)) board.standHeight(it, model.baseMm, model.heightMm).toDouble() else 0.0 } }
        val out = ArrayList<V3>(); var s = 0f
        fun add(at: Float, y: Double) { val p = onLine(at); out += V3(p.x.toDouble(), y, p.y.toDouble()) }
        for ((i, c) in crossed.withIndex()) {
            val over = spans.firstOrNull { i > it.near && i < it.far }
            if (over == null) { add(s, height(i)); add(s + c.second, height(i)) }
            s += c.second
            val j = spans.firstOrNull { it.jump && it.near == i } ?: continue
            // the arc of a throw from one edge to the other, JUMP_TOP over the higher of them
            val y0 = height(j.near); val y1 = height(j.far); val top = maxOf(y0, y1) + JUMP_TOP
            val up = kotlin.math.sqrt(top - y0); val down = kotlin.math.sqrt(top - y1)
            for (n in 1 until JUMP_POINTS) { val u = n.toDouble() / JUMP_POINTS; val d = (up + down) * u - up; add(j.s0 + (j.s1 - j.s0) * u.toFloat(), top - d * d) }
        }
        out
    }
    /** Where the ghosts stand: the numbers of the levels keep clear of them (APP-231). */
    val spots: List<BaseSpot> = path.ghosts.map { g -> g.inches().let { BaseSpot(it.x, it.y, model.baseMm / 50.8f) } }
    /** How far (inches) is left from the held ghost, for the plain circle drawn while it is dragged; null when none is held. */
    val circle: Pair<Offset, Float>? = path.held?.let { h -> path.view?.takeIf { it.chain && it.left > 0 }?.let { v -> path.ghosts[h].inches() to v.left / 100f } }

    /** The ghost under table point `q` (inches), the nearest one; null when none, or when the model itself is nearer. */
    fun ghostAt(q: Offset): Int? {
        val r = model.baseMm / 50.8f + 0.2f
        val i = path.ghosts.indices.minByOrNull { (path.ghosts[it].inches() - q).getDistance() } ?: return null
        val d = (path.ghosts[i].inches() - q).getDistance()
        return i.takeIf { d <= r && d <= (Offset(model.atX, model.atY) - q).getDistance() }
    }
    /** The ghosts as standing pictures, for picking in the 3D view; their ids are [GHOST_ID] downwards. */
    val standees by lazy { path.ghosts.mapIndexed { i, g -> TableSprites.standee(GHOST_ID - i, board, g.x / 100.0, g.y / 100.0, model.baseMm, model.heightMm, g.up) } }

    companion object {
        const val GHOST_ID = -1000
        /** APP-295: the line of a jump: its points, how far its top is over the higher edge (inches), and how far to the side it bends on the map (of its length). */
        const val JUMP_POINTS = 12
        const val JUMP_TOP = 0.75
        const val JUMP_SIDE = 0.2f
    }
}

/** APP-252: the ghost of [model] at the place being chosen for it, [at]; [lost]: it cannot stand there. */
internal class PlaceDraw(val model: ModelView, val at: DragSnap, val lost: Boolean, board: Board) {
    val standee by lazy { TableSprites.standee(PathDraw.GHOST_ID, board, at.x.toDouble(), at.y.toDouble(), model.baseMm, model.heightMm, at.to.up) }
}

internal fun Pt.inches() = Offset(x / 100f, y / 100f)

private fun midOf(l: List<Pt>): Offset {
    var left = l.zipWithNext { a, b -> a.distTo(b) }.sum() / 2
    for ((a, b) in l.zipWithNext()) {
        val d = a.distTo(b)
        if (d > 0 && left <= d) return a.inches() + (b.inches() - a.inches()) * (left / d).toFloat()
        left -= d
    }
    return l.last().inches()
}

/** The shape of a range in map pixels (`c` to the inch). */
internal fun rangePath(loops: List<List<Pt>>, c: Float): Path = Path().apply {
    fillType = PathFillType.EvenOdd
    for (l in loops) {
        l.forEachIndexed { i, p -> if (i == 0) moveTo(p.x / 100f * c, p.y / 100f * c) else lineTo(p.x / 100f * c, p.y / 100f * c) }
        close()
    }
}

internal fun DrawScope.drawRange(a: RangeArea, shape: Path, c: Float, dashed: Boolean = a.dashed) {
    drawPath(shape, a.color.copy(alpha = if (a.dashed) 0.16f else 0.22f))
    drawPath(shape, a.color.copy(alpha = 0.9f), style = Stroke(maxOf(2f, c * 0.07f), pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(c * 0.35f, c * 0.2f)) else null))
}

/** The end points of a bound Dash, and the refused climbs struck through on the edge of the range. */
internal fun DrawScope.drawRangeMarks(r: RangeDraw, c: Float) {
    for (p in r.points) drawCircle(P.amber.copy(alpha = 0.8f), c * 0.07f, p.inches() * c)
    for (p in r.climbs) climbMark(p.inches() * c, c * 0.2f)
}

internal fun DrawScope.climbMark(o: Offset, k: Float) {
    drawLine(Color.Black.copy(alpha = 0.5f), o + Offset(-k, k), o + Offset(k, -k), k * 0.75f)
    drawLine(P.crimson, o + Offset(-k, k), o + Offset(k, -k), k * 0.4f)
}

/** APP-292: the X where a ghost base touches a base or terrain, bone with a dark edge; [k]: half its size in pixels. */
internal fun DrawScope.contactMark(o: Offset, k: Float) {
    for ((ink, w) in listOf(Color.Black.copy(alpha = 0.7f) to k * 0.85f, P.bone to k * 0.45f)) {
        drawLine(ink, o + Offset(-k, -k), o + Offset(k, k), w)
        drawLine(ink, o + Offset(-k, k), o + Offset(k, -k), w)
    }
}

/** The marks of [at] on the 2D map (`c` pixels to the inch), about 0.12" to each side and never under [least] pixels. */
internal fun DrawScope.contactMarks(at: List<Pt>, c: Float, least: Float) {
    for (p in at) contactMark(p.inches() * c, maxOf(c * 0.12f, least))
}

/** The 2D path: the range left round the last ghost, the movement line and the ghosts themselves (the model's token at half strength). */
internal fun DrawScope.drawGhostPath(d: PathDraw, ring: Path?, c: Float, paint: TextPen, leastMark: Float = 0f) {
    if (ring != null) drawRange(RangeArea(Overlay.PICKED, d.path.ring), ring, c)
    d.circle?.let { (at, r) -> drawCircle(P.gold.copy(alpha = 0.8f), r * c, at * c, style = Stroke(c * 0.04f)) }
    val w = c * 0.09f
    if (d.flat.size > 1) {
        val line = Path().apply { d.flat.forEachIndexed { i, p -> val o = p * c; if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(line, P.gold.copy(alpha = 0.95f), style = Stroke(w, pathEffect = if (d.path.dash) PathEffect.dashPathEffect(floatArrayOf(c * 0.3f, c * 0.2f)) else null))
    }
    // the ghosts not measured: waiting for the held one to be let go, or out of reach (red)
    val loose = d.path.lost.ifEmpty { d.path.waiting }
    var from = (d.path.ghosts.getOrNull(d.path.good - 1)?.inches() ?: Offset(d.model.atX, d.model.atY)) * c
    for (g in loose) {
        val to = g.inches() * c
        drawLine((if (d.path.lost.isEmpty()) P.gold else P.crimson).copy(alpha = 0.5f), from, to, w / 2, pathEffect = PathEffect.dashPathEffect(floatArrayOf(c * 0.14f, c * 0.16f)))
        from = to
    }
    for ((a, b) in d.ladders) ladderMark(Offset((a.x + b.x + 1) * c / 2, (a.y + b.y + 1) * c / 2), c * 0.3f)
    d.path.ghosts.forEachIndexed { i, g -> ghostToken(d.model, g.inches() * c, c, paint, d.path.held == null && i >= d.path.good) }
    contactMarks(d.contacts, c, leastMark)
}

/** The model's own token at about half strength where a ghost stands, in red when it cannot be reached. */
internal fun DrawScope.ghostToken(m: ModelView, at: Offset, c: Float, paint: TextPen, lost: Boolean) {
    val r = c * 0.38f * (m.baseMm.coerceAtLeast(25) / 25f); val rim = if (lost) P.crimson else P.gold
    drawCircle((if (lost) P.crimson else SideColors.side(m.mine)).copy(alpha = 0.5f), r, at)
    drawCircle(P.bone.copy(alpha = 0.5f), r, at, style = Stroke(c * 0.05f))
    drawCircle(rim.copy(alpha = 0.9f), m.baseMm / 50.8f * c, at, style = Stroke(c * 0.05f))
    text(paint, m.glyph.toString(), at.x, at.y + c * 0.17f, c * 0.5f, P.bone.copy(alpha = 0.6f))
}

/** The lengths of the legs and the ruler above the last ghost in reach; `at` turns a table point (inches) into a screen point. */
internal fun DrawScope.drawPathLabels(d: PathDraw, paint: TextPen, at: (Offset) -> Offset?, head: (Offset) -> Offset?) {
    for ((s, o) in pathLabels(d, paint.bold, at, head)) rulerLabel(s, o, paint)
}

/** The labels of a path and where each goes, the ruler last. */
internal fun DrawScope.pathLabels(d: PathDraw, bold: Boolean, at: (Offset) -> Offset?, head: (Offset) -> Offset?): List<Pair<String, Offset>> = buildList {
    val ruler = d.path.ghosts.getOrNull(d.path.good - 1)?.let { head(it.inches()) }
    val half = if (ruler == null || d.legLabels.isEmpty()) 0f else rulerBox(d.ruler, ruler, bold).width / 2 + 18.dp.toPx()
    for ((o, s) in d.legLabels) at(o)?.let { p ->
        val q = p + Offset(0f, 12.dp.toPx())
        // the ruler hides the length of a short last leg: that length goes just under it
        val hidden = ruler != null && kotlin.math.abs(q.x - ruler.x) < half && kotlin.math.abs(q.y - ruler.y) < 22.dp.toPx()
        add(s to if (hidden) Offset(q.x, ruler!!.y + 22.dp.toPx()) else q)
    }
    if (ruler != null) add(d.ruler to ruler)
}
