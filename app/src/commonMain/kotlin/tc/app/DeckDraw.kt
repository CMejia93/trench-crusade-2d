package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.dp
import tc.engine.play.HeightCut
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Pos

// MOVE-17 P6: the two levels of a deck (a catwalk, a bridge, an upper floor) on the 2D map, and which of them a tap means: the deck where
// the ceiling (APP-246, HeightCut) shows it, else the ground under it. What stands above the ceiling is veiled.

/** The cell at the table point ([x], [y]), inches, on the level showing: the deck there when it shows, else the ground. */
internal fun shownCell(board: Board, x: Float, y: Float, cut: HeightCut): Pos {
    val p = Pos(kotlin.math.floor(x).toInt(), kotlin.math.floor(y).toInt())
    return if (cut.deckShown(board, p)) p.copy(up = 1) else p
}

/** The model whose base is under ([x], [y]): the nearest on the level showing; where only the other level has one, that one. */
internal fun modelUnder(board: Board, models: List<ModelView>, x: Float, y: Float, cut: HeightCut): ModelView? {
    fun d(m: ModelView) = (m.atX - x) * (m.atX - x) + (m.atY - y) * (m.atY - y)
    val on = models.filter { it.alive && it.pos.x >= 0 && d(it) <= (it.baseMm / 50.8f) * (it.baseMm / 50.8f) }
    return on.filter { otherLevel(board, it, cut).not() }.minByOrNull { d(it) } ?: on.minByOrNull { d(it) }
}

/** Whether [m] stands on the level that is not showing: under a deck that shows, or on one that does not. */
internal fun otherLevel(board: Board, m: ModelView, cut: HeightCut): Boolean = m.pos.x >= 0 && board.deckOver(m.pos) != null && (m.pos.up == 1) != cut.deckShown(board, m.pos)

/** The models on a deck that does not show, right over one that does: only their mark ([otherLevelMark]) is drawn, or they would hide it. */
internal fun overAnother(board: Board, models: List<ModelView>, cut: HeightCut, activeId: Int?): Set<Int> {
    val on = models.filter { it.alive && it.pos.x >= 0 }
    fun meet(a: ModelView, b: ModelView) = kotlin.math.hypot(a.atX - b.atX, a.atY - b.atY) < (a.baseMm + b.baseMm) / 50.8f
    return on.filter { m -> m.pos.up == 1 && m.id != activeId && otherLevel(board, m, cut) && on.any { it.pos.up == 0 && meet(m, it) } }.mapTo(HashSet()) { it.id }
}

/** APP-246: the cells above the ceiling as shapes in map pixels, [ground] with what stands on it and the [decks] that show (their props). */
internal class CutShape(board: Board, cut: HeightCut, c: Float) {
    val ground: Path? = shape(board, c) { p -> cut.ceiling != null && cut.isCut(board, p) }
    val decks: Path? = if (board.decks.isEmpty()) null else shape(board, c) { p -> p.copy(up = 1).let { cut.deckShown(board, it) && cut.isCut(board, it) } }

    private fun shape(board: Board, c: Float, on: (Pos) -> Boolean): Path? {
        val out = Path(); var any = false
        for (y in 0 until board.height) {
            var x = 0
            while (x < board.width) {
                if (!on(Pos(x, y))) { x++; continue }
                val from = x
                while (x < board.width && on(Pos(x, y))) x++
                out.addRect(androidx.compose.ui.geometry.Rect(from * c, y * c, x * c, (y + 1) * c)); any = true
            }
        }
        return out.takeIf { any }
    }
}

private val VEIL = Color(0xB8201D1A)
private val HATCH = Color(0x40E8DCC0)

/** The dark veil with a hatch over what is above the ceiling, [w] by [h] map pixels. */
internal fun DrawScope.drawVeil(shape: Path, w: Float, h: Float, c: Float) {
    drawPath(shape, VEIL)
    val gap = c * 0.4f; val line = maxOf(1f, c * 0.045f)
    clipPath(shape) {
        var x = -h
        while (x < w) { drawLine(HATCH, Offset(x, h), Offset(x + h, 0f), line); x += gap }
    }
}

private val PLANK = Color(0xFF8A6E4A)
private val DECK_EDGE = Color(0xFFFFD27A)

/** The decks over the tiles: planks the ground shows through, a gold edge and posts (their height is drawn with the other levels', [LevelTags]); one that [cut] leaves out is only a dashed outline. */
internal fun DrawScope.drawDecks(board: Board, overlays: Map<Pos, Overlay>, c: Float, paint: TextPen, icons: Boolean, props: Boolean, cut: HeightCut, xs: IntRange, ys: IntRange,
    /** APP-50: how strongly the props on them show. */
    fade: Float = 1f) {
    val ew = maxOf(1.5f, c * 0.07f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(c * 0.22f, c * 0.16f))
    for ((p, d) in board.decks) {
        if (p.x !in xs || p.y !in ys) continue
        val x = p.x * c; val y = p.y * c
        val shows = cut.deckShown(board, p)
        fun joins(dx: Int, dy: Int) = board.decks[p.step(dx, dy)]?.h == d.h
        if (shows) {
            if (d.ob > 0) {
                if (fade < 1f) {
                    drawTile(d.t, d.h + d.ob, x, y, c, false, paint, false, d.ob, d.look, false)
                    drawIntoCanvas { it.saveLayer(androidx.compose.ui.geometry.Rect(x - c, y - c, x + 2 * c, y + 2 * c), androidx.compose.ui.graphics.Paint().apply { alpha = fade }) }
                }
                drawTile(d.t, d.h + d.ob, x, y, c, false, paint, icons, d.ob, d.look, props)
                if (fade < 1f) drawIntoCanvas { it.restore() }
            }
            else {
                val across = joins(0, -1) || joins(0, 1)
                val tiles = TerrainTiles.now
                if (tiles != null) tiles.fill(this, tc.engine.play.TableMeshes.deckSurface(board, p), x, y, c, c, c, turned = !(across && !(joins(-1, 0) || joins(1, 0))), alpha = 0.8f)
                else drawRect(PLANK.copy(alpha = 0.65f), Offset(x, y), Size(c, c))
                if (tiles == null) for (k in 1..2) {
                    val s = c * k / 3
                    if (across && !(joins(-1, 0) || joins(1, 0))) drawLine(Color.Black.copy(alpha = 0.3f), Offset(x, y + s), Offset(x + c, y + s), maxOf(1f, c * 0.03f))
                    else drawLine(Color.Black.copy(alpha = 0.3f), Offset(x + s, y), Offset(x + s, y + c), maxOf(1f, c * 0.03f))
                }
            }
            if (d.post && props) drawRect(Color(0xFF3A2A18).copy(alpha = fade), Offset(x + c * 0.42f, y + c * 0.42f), Size(c * 0.16f, c * 0.16f))
        }
        overlays[p]?.let { o -> if (shows) { if (o in REGIONS) { regionFill(o, x, y, c); regionBorder(o, regionEdges(overlays, p, o), x, y, c) } else overlayCell(o, x, y, c) }
            else drawRect(P.gold.copy(alpha = 0.5f), Offset(x, y), Size(c, c), style = Stroke(ew / 2, pathEffect = dash)) }
        val col = if (shows) DECK_EDGE else DECK_EDGE.copy(alpha = 0.6f); val e = if (shows) null else dash
        if (!joins(-1, 0)) drawLine(col, Offset(x, y), Offset(x, y + c), ew, pathEffect = e)
        if (!joins(1, 0)) drawLine(col, Offset(x + c, y), Offset(x + c, y + c), ew, pathEffect = e)
        if (!joins(0, -1)) drawLine(col, Offset(x, y), Offset(x + c, y), ew, pathEffect = e)
        if (!joins(0, 1)) drawLine(col, Offset(x, y + c), Offset(x + c, y + c), ew, pathEffect = e)
    }
}

/** The decks that show as one shape, map pixels; null when none does. */
internal fun deckShape(board: Board, c: Float, cut: HeightCut): Path? = board.decks.keys.filter { cut.deckShown(board, it) }.takeIf { it.isNotEmpty() }?.let { on -> Path().apply { for (p in on) addRect(androidx.compose.ui.geometry.Rect(p.x * c, p.y * c, (p.x + 1) * c, (p.y + 1) * c)) } }

/**
 * A range on the levels of the table: filled on the one showing, outlined on the other, its edge dashed on ground that is cut. [ground] and [deck] are its
 * shapes on the two levels, [shown] the [deckShape]: under a deck that shows the ground's range is only outlined. [cut]: [CutShape.ground].
 */
internal fun DrawScope.drawRangeOnLevels(a: RangeArea, ground: Path, deck: Path?, shown: Path?, cut: Path?, c: Float) {
    fun DrawScope.onGround() {
        if (cut == null) { drawRange(a, ground, c); return }
        clipPath(cut, ClipOp.Difference) { drawRange(a, ground, c) }
        clipPath(cut) { drawRange(a, ground, c, dashed = true) }
    }
    if (shown == null) { onGround(); if (deck != null) drawRangeEdge(a, deck, c); return }
    clipPath(shown, ClipOp.Difference) { onGround(); if (deck != null) drawRangeEdge(a, deck, c) }
    clipPath(shown) { drawRangeEdge(a, ground, c); if (deck != null) drawRange(a, deck, c) }
}

private fun DrawScope.drawRangeEdge(a: RangeArea, shape: Path, c: Float) =
    drawPath(shape, a.color.copy(alpha = 0.45f), style = Stroke(maxOf(1f, c * 0.04f), pathEffect = PathEffect.dashPathEffect(floatArrayOf(c * 0.16f, c * 0.16f))))

/** The mark of a model on the level not showing: a dashed ring and an arrow, down for one under a deck, up for one on it. */
internal fun DrawScope.otherLevelMark(m: ModelView, c: Float) {
    val at = Offset(m.atX * c, m.atY * c); val r = m.baseMm / 50.8f * c + 2.dp.toPx(); val down = m.pos.up == 0
    drawCircle(DECK_EDGE.copy(alpha = if (down) 0.95f else 0.6f), r, at, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(c * 0.16f, c * 0.12f))))
    val k = maxOf(c * 0.16f, 5.dp.toPx()); val o = at + Offset(r * 0.8f, if (down) r * 0.8f else -r * 0.8f); val s = if (down) 1f else -1f
    drawCircle(Color(0xE61C1A17), k * 1.25f, o)
    drawPath(Path().apply { moveTo(o.x, o.y + s * k * 0.8f); lineTo(o.x - k * 0.7f, o.y - s * k * 0.5f); lineTo(o.x + k * 0.7f, o.y - s * k * 0.5f); close() }, DECK_EDGE)
}
