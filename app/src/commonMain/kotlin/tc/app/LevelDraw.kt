package tc.app

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.BaseSpot
import tc.engine.play.DragSnap
import tc.engine.play.Level
import tc.engine.play.LevelLabels
import tc.engine.play.LevelTag
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.Pos

// APP-205: the 2D map always shows the height a model stands at on each level of the table (LevelLabels, engine), at one size on screen whatever the zoom.

/** The numbers of the levels of a table, and where they were last put: they are placed again only when the levels, the size of a cell or the bases change. */
internal class LevelTags(val levels: List<Level>) {
    private val pen = TextPen()
    private var cell = 0f
    private var textPx = 0f
    private var bases: List<BaseSpot>? = null
    private var tags: List<LevelTag> = emptyList()

    /** The numbers for cells of [c] pixels, clear of the bases [on] the table. */
    fun DrawScope.placed(c: Float, on: List<BaseSpot>): List<LevelTag> {
        val px = levelPen(pen).textSize
        if (c != cell || px != textPx || on != bases) {
            tags = LevelLabels.place(levels, c, { tagWidth(it, pen) }, tagHeight(pen), 48.dp.toPx(), on)
            cell = c; textPx = px; bases = on
        }
        return tags
    }

    /** Draws them on the screen: [corner] is where the table's corner is, a cell is [c] pixels. */
    fun draw(scope: DrawScope, corner: Offset, c: Float, on: List<BaseSpot>) = with(scope) {
        for (t in placed(c, on)) {
            val at = corner + Offset((t.cell.x + 0.5f) * c, (t.cell.y + 0.5f) * c)
            val out = 40.dp.toPx()
            if (at.x > -out && at.y > -out && at.x < this.size.width + out && at.y < this.size.height + out) levelTag(t.h, at, pen)
        }
    }
}

/** The bases of the models on the table: the numbers keep clear of them. */
internal fun baseSpots(models: List<ModelView>): List<BaseSpot> = models.filter { it.alive && it.pos.x >= 0 }.map { BaseSpot(it.atX, it.atY, it.baseMm / 50.8f) }

private fun levelText(h: Int) = "$h\""
private fun DrawScope.levelPen(pen: TextPen) = pen.apply { textSize = 11.sp.toPx(); color = P.bone.toArgb(); fakeBold = true }
private fun DrawScope.tagWidth(h: Int, pen: TextPen) = pen.measureText(levelText(h)) + 6.dp.toPx()
private fun DrawScope.tagHeight(pen: TextPen) = pen.textSize + 3.dp.toPx()

/** The number of a level [h] inches high on a dark tag, its middle on [at] (screen pixels). */
internal fun DrawScope.levelTag(h: Int, at: Offset, pen: TextPen = TextPen()) {
    levelPen(pen)
    val w = tagWidth(h, pen); val high = tagHeight(pen)
    drawRoundRect(Color(0x1C, 0x1A, 0x17, 220), Offset(at.x - w / 2, at.y - high / 2), Size(w, high), CornerRadius(3.dp.toPx()))
    drawPen(pen, levelText(h), at.x, at.y + pen.textSize * 0.36f)
}

/** "height 3"": what a base of [mm] would stand at on [cell]. */
internal fun heightText(board: Board, cell: Pos, mm: Int, heightMm: Int): String? =
    if (board.inBounds(cell)) Tr.t("ui.map.ruler.height", "h" to board.standHeight(cell, mm, heightMm)) else null

/** The ruler of a base being dragged, with the height it would stand at: "5.6 of 8 · height 3"". */
internal fun dragRuler(board: Board, g: DragSnap, m: ModelView?): String = listOfNotNull(g.ruler, heightText(board, g.to, m?.baseMm ?: 0, m?.heightMm ?: 0)).joinToString(" · ")
