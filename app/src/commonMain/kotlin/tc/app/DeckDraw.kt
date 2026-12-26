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
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Pos

// MOVE-17 P6: the two levels of a deck (a catwalk, a bridge, an upper floor) on the 2D map, and which of them a tap means. The level showing is 1 (the decks,
// the default) or 0 (the ground under them); the switch is only on tables with decks.

/** The cell at the table point ([x], [y]), inches, on the level showing: the deck there when the decks show, else the ground. */
internal fun shownCell(board: Board, x: Float, y: Float, level: Int): Pos {
    val p = Pos(kotlin.math.floor(x).toInt(), kotlin.math.floor(y).toInt())
    return if (level == 1 && board.deckOver(p) != null) p.copy(up = 1) else p
}

/** The model whose base is under ([x], [y]): the nearest on the level showing; where only the other level has one, that one. */
internal fun modelUnder(board: Board, models: List<ModelView>, x: Float, y: Float, level: Int): ModelView? {
    fun d(m: ModelView) = (m.atX - x) * (m.atX - x) + (m.atY - y) * (m.atY - y)
    val on = models.filter { it.alive && it.pos.x >= 0 && d(it) <= (it.baseMm / 50.8f) * (it.baseMm / 50.8f) }
    return on.filter { otherLevel(board, it, level).not() }.minByOrNull { d(it) } ?: on.minByOrNull { d(it) }
}

/** Whether [m] stands on the level that is not showing: under a deck while the decks show, or on one while the ground does. */
internal fun otherLevel(board: Board, m: ModelView, level: Int): Boolean = m.pos.x >= 0 && m.pos.up != level && board.deckOver(m.pos) != null

/** The level to show for [m] when it is selected or aimed at; null when it stands neither on nor under a deck (the level stays). */
internal fun levelFor(board: Board, m: ModelView?): Int? = m?.takeIf { it.pos.x >= 0 && board.deckOver(it.pos) != null }?.pos?.up

private val PLANK = Color(0xFF8A6E4A)
private val DECK_EDGE = Color(0xFFFFD27A)

/** The decks over the tiles: planks the ground shows through, a gold edge and posts (their height is drawn with the other levels', [LevelTags]); with the ground showing, only a dashed outline. */
internal fun DrawScope.drawDecks(board: Board, overlays: Map<Pos, Overlay>, c: Float, paint: TextPen, icons: Boolean, props: Boolean, level: Int, xs: IntRange, ys: IntRange,
    /** APP-50: how strongly the props on them show. */
    fade: Float = 1f) {
    val ew = maxOf(1.5f, c * 0.07f)
    val dash = PathEffect.dashPathEffect(floatArrayOf(c * 0.22f, c * 0.16f))
    for ((p, d) in board.decks) {
        if (p.x !in xs || p.y !in ys) continue
        val x = p.x * c; val y = p.y * c
        fun joins(dx: Int, dy: Int) = board.decks[p.step(dx, dy)]?.h == d.h
        if (level == 1) {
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
        overlays[p]?.let { o -> if (level == 1) { if (o in REGIONS) { regionFill(o, x, y, c); regionBorder(o, regionEdges(overlays, p, o), x, y, c) } else overlayCell(o, x, y, c) }
            else drawRect(P.gold.copy(alpha = 0.5f), Offset(x, y), Size(c, c), style = Stroke(ew / 2, pathEffect = dash)) }
        val col = if (level == 1) DECK_EDGE else DECK_EDGE.copy(alpha = 0.6f); val e = if (level == 1) null else dash
        if (!joins(-1, 0)) drawLine(col, Offset(x, y), Offset(x, y + c), ew, pathEffect = e)
        if (!joins(1, 0)) drawLine(col, Offset(x + c, y), Offset(x + c, y + c), ew, pathEffect = e)
        if (!joins(0, -1)) drawLine(col, Offset(x, y), Offset(x + c, y), ew, pathEffect = e)
        if (!joins(0, 1)) drawLine(col, Offset(x, y + c), Offset(x + c, y + c), ew, pathEffect = e)
    }
}

/** The cells under the decks as one shape, map pixels. */
internal fun deckShape(board: Board, c: Float): Path = Path().apply { for (p in board.decks.keys) addRect(androidx.compose.ui.geometry.Rect(p.x * c, p.y * c, (p.x + 1) * c, (p.y + 1) * c)) }

/**
 * A range on a table with decks: filled on the level showing, outlined on the other. [ground] and [deck] are its shapes on the two levels, [under] the
 * [deckShape]: with the decks showing the ground's range is only outlined under them.
 */
internal fun DrawScope.drawRangeOnLevels(a: RangeArea, ground: Path, deck: Path?, under: Path, level: Int, c: Float) {
    if (level == 0) { drawRange(a, ground, c); if (deck != null) drawRangeEdge(a, deck, c); return }
    clipPath(under, ClipOp.Difference) { drawRange(a, ground, c) }
    clipPath(under) { drawRangeEdge(a, ground, c) }
    if (deck != null) drawRange(a, deck, c)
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
