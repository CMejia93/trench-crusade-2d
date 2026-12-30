package tc.app

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import kotlin.math.floor

/**
 * APP-283 (docs/plans/2026-12-30-app-282-284-match-screen.md, "One grid"): where the match's pieces stand, from the screen's size alone. Three columns that the top row
 * (score, information, camera) and the bottom row (Turn, notification, ☰ ↶; in portrait the notification stands over it, APP-293) share, the two side ones equally wide; between the rows the panels: in landscape
 * ([wide]) one down each edge of the screen, in portrait the whole width, information under the top row and menus over the bottom one. [tools]: the dice tools
 * of APP-281 stand under the camera column, and the panels start under them.
 */
internal data class HudGrid(val screenW: Dp, val screenH: Dp, val wide: Boolean, val tools: Boolean = false) {
    /** The gap from the screen's edges: none in landscape, where everything stands against the edge itself. */
    val edge: Dp get() = if (wide) 0.dp else GAP
    /** A side column's width. */
    val col: Dp get() = floor((if (wide) (screenW * 0.275f).coerceIn(176.dp, 240.dp) else (screenW - (edge + GAP) * 2) / 3).value).dp
    val centreLeft: Dp get() = edge + col + GAP
    val centreW: Dp get() = (screenW - centreLeft * 2).coerceAtLeast(0.dp)
    val rightLeft: Dp get() = screenW - edge - col
    val topH: Dp get() = if (wide) 30.dp else 52.dp
    val bottomH: Dp get() = if (wide) 28.dp else 30.dp
    /** The dice tools' top, and where the panels start and (from the screen's bottom) end. */
    val toolsTop: Dp get() = edge + topH + GAP
    val panelTop: Dp get() = toolsTop + if (tools) TOOLS_H + GAP else 0.dp
    val panelBottom: Dp get() = edge + bottomH + GAP
    /** The height between the rows: a side panel's, in landscape. */
    val panelH: Dp get() = (screenH - panelTop - panelBottom).coerceAtLeast(0.dp)
    /** The width of a side panel in landscape, of either panel in portrait. */
    val side: Dp get() = if (wide) floor((screenW * 0.225f).coerceIn(144.dp, 220.dp).value).dp else screenW - edge * 2

    /** The action bar's place and its buttons' size, for [n] buttons. */
    fun bar(n: Int): BarLayout {
        val count = n.coerceAtLeast(1)
        if (!wide) {
            val perRow = if (count <= 8) count else 6
            val rows = (count + perRow - 1) / perRow
            return BarLayout((side - GAP * (perRow - 1)) / perRow, if (rows == 1) BAR_ROW else BAR_ROWS, rows, perRow, labels = count != 7 && count != 8)
        }
        val perRow = if (count <= BAR_ONE) 1 else 2
        val rows = (count + perRow - 1) / perRow
        val width = if (perRow == 1) floor((side / 2).value).dp else side
        val share = (panelH - GAP * (rows - 1)) / rows
        return BarLayout((width - GAP * (perRow - 1)) / perRow, if (screenH > TALL) min(share, BAR_TALLEST) else share, rows, perRow)
    }

    /** The most a question may take of the height in portrait, beside [dice] high dice: 28% of the screen, and what the limit of 45% leaves. */
    fun questionMax(dice: Dp): Dp {
        val rows = (col * topH * 2 + col * bottomH * 2).value
        val left = (screenW.value * screenH.value * 0.45f - rows) / side.value - dice.value
        return max(QUESTION_MIN, min(screenH * 0.28f, left.dp))
    }
    private operator fun Dp.times(o: Dp): Dp = (value * o.value).dp

    companion object {
        val GAP: Dp = 4.dp
        /** The row of dice tools. */
        val TOOLS_H: Dp = 26.dp
        /** A button of the camera piece, as drawn, and the least any button takes touches over. */
        val BUTTON_H: Dp = 26.dp
        val TOUCH: Dp = 40.dp
        /** In portrait: a button of the action bar in one row, and in two. */
        val BAR_ROW: Dp = 44.dp
        val BAR_ROWS: Dp = 40.dp
        /** In landscape: the most buttons in one column; over [TALL] a button is at most [BAR_TALLEST] high. */
        const val BAR_ONE = 6
        val TALL: Dp = 480.dp
        val BAR_TALLEST: Dp = 72.dp
        /** In portrait: the row of units and targets, and the tallest a summary gets. */
        val CARDS_H: Dp = 60.dp
        val SUMMARY_H: Dp = 72.dp
        val QUESTION_MIN: Dp = 96.dp
        /** In landscape: what a section of the information panel leaves each one after it. */
        val SECTION_MIN: Dp = 80.dp

        fun of(screenW: Dp, screenH: Dp, wide: Boolean = screenW > screenH, tools: Boolean = false) = HudGrid(screenW, screenH, wide, tools)
    }
}

/** APP-128, APP-284: the action bar's shape: buttons [buttonW] x [buttonH] in [rows] rows of at most [perRow], 4 dp apart; [labels]: they have room for their names. */
internal data class BarLayout(val buttonW: Dp, val buttonH: Dp, val rows: Int, val perRow: Int, val labels: Boolean = true) {
    val width: Dp get() = buttonW * perRow + HudGrid.GAP * (perRow - 1)
    val height: Dp get() = buttonH * rows + HudGrid.GAP * (rows - 1)
}
