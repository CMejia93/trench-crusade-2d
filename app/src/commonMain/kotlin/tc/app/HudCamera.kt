package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import tc.engine.i18n.Tr
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color

/**
 * APP-48 (docs/plans/2026-12-13-app-48-hud-camera-controls.md): where the tactical HUD puts its pieces, so the camera controls, the force
 * counter and the target row never meet. The ☰ / turn row sits at the top left (6 dp in, 28 dp high); the camera bar at the top right corner in both
 * orientations (APP-138), the ☰ row ending before it; the scoreboard (APP-134) is at the top centre in portrait, under both (APP-159), and at the bottom right in
 * landscape. APP-182: the row a target is chosen in takes the action bar's place at the bottom ([TARGET_ROOM]). APP-184 (docs/plans/2026-12-22-app-184-185-hud-by-orientation.md): which edge every panel comes
 * from is [edgeOf]'s table: from above or below in portrait, the big ones from the sides in landscape.
 */
internal object HudLayout {
    /** APP-184: the edge [panel] slides in from, in landscape ([wide]) and in portrait: one table for all of them. */
    fun edgeOf(panel: HudPanel, wide: Boolean): SlideEdge = when (panel) {
        HudPanel.PROMPT -> if (wide) SlideEdge.LEFT else SlideEdge.BOTTOM
        HudPanel.MODEL -> if (wide) SlideEdge.RIGHT else SlideEdge.BOTTOM
        HudPanel.STATS -> if (wide) SlideEdge.TOP else SlideEdge.BOTTOM
        HudPanel.ROLLS -> SlideEdge.TOP
        HudPanel.DEPLOY, HudPanel.BAR, HudPanel.TARGETS, HudPanel.MOVE, HudPanel.PLACE, HudPanel.NOTE -> SlideEdge.BOTTOM
    }

    /**
     * APP-184: whether the open model sheet takes [panel]'s place: both come from the same side, and a panel never lies over another. APP-254: the row of
     * units gives way in landscape too: over it and the scoreboard the sheet would have no height left on a phone.
     */
    fun sheetCovers(panel: HudPanel, wide: Boolean): Boolean = panel == HudPanel.DEPLOY || edgeOf(HudPanel.MODEL, wide) == edgeOf(panel, wide)

    /**
     * APP-186: the side the stat panel of the selected model stands at, so it never lies over the model: top or bottom in portrait (in landscape it is
     * always at the top centre, APP-254). [unit]: the model on screen, in dp ([place]: the room the panel takes at a side). It keeps its side [now] while the model stays clear of
     * it; else it goes to the side away from the model, or to the other one when only that is clear. With no place known for the model: [now], or
     * [edgeOf]'s side.
     */
    fun panelSide(unit: tc.engine.play.ScreenRect?, wide: Boolean, screenW: Dp, screenH: Dp, now: SlideEdge?, place: (SlideEdge) -> tc.engine.play.ScreenRect): SlideEdge {
        val sides = statSides(wide)
        val kept = now?.takeIf { it in sides }
        if (unit == null) return kept ?: edgeOf(HudPanel.STATS, wide)
        if (kept != null && !place(kept).overlaps(unit)) return kept
        val first = (unit.top + unit.bottom) / 2 >= screenH.value / 2
        return (if (first) sides else sides.reversed()).minByOrNull { place(it).overlap(unit) }!!
    }

    /**
     * APP-216: where 🎯 Fire stands by [unit], the point aimed at: under it, or over it when there is no room below, on the map and off
     * [panels]. Null when the point is off the map.
     */
    fun underMark(unit: tc.engine.play.ScreenRect, screenW: Dp, screenH: Dp, panels: List<tc.engine.play.ScreenRect>): tc.engine.play.ScreenRect? {
        val w = screenW.value.toDouble(); val h = screenH.value.toDouble()
        val cx = (unit.left + unit.right) / 2; val cy = (unit.top + unit.bottom) / 2
        if (cx < 0 || cx > w || cy < 0 || cy > h) return null
        val touch = MARK_TOUCH.value.toDouble(); val wide = MARK_W.value.toDouble()
        fun box(x: Double, y: Double) = tc.engine.play.ScreenRect(x, y, x + wide, y + touch)
        /** The spot nearest ([x], [y]) on the map where the box meets no panel. */
        fun free(x: Double, y: Double): tc.engine.play.ScreenRect {
            val mx = (w - wide).coerceAtLeast(0.0); val my = (h - touch).coerceAtLeast(0.0)
            val x0 = x.coerceIn(0.0, mx); val y0 = y.coerceIn(0.0, my)
            val xs = listOf(x0, 0.0, mx) + panels.flatMap { listOf(it.right, it.left - wide) }
            val ys = listOf(y0, 0.0, my) + panels.flatMap { listOf(it.bottom, it.top - touch) }
            var best: tc.engine.play.ScreenRect? = null; var far = Double.MAX_VALUE
            for (px in xs) for (py in ys) {
                if (px < 0.0 || px > mx || py < 0.0 || py > my) continue
                val d = (px - x0) * (px - x0) + (py - y0) * (py - y0)
                if (d >= far) continue
                val r = box(px, py)
                if (panels.none { it.overlaps(r) }) { best = r; far = d }
            }
            return best ?: box(x0, y0)
        }
        val ax = (cx - wide / 2).coerceIn(0.0, (w - wide).coerceAtLeast(0.0))
        val under = maxOf(unit.bottom, cy + touch / 2); val over = minOf(unit.top, cy - touch / 2) - touch
        return listOf(box(ax, under), box(ax, over)).firstOrNull { r -> r.top >= 0.0 && r.bottom <= h && panels.none { it.overlaps(r) } } ?: free(ax, under)
    }

    /** APP-216: the size of the mark that takes a touch. */
    val MARK_TOUCH: Dp = 48.dp
    val MARK_W: Dp = 112.dp

    /** APP-186, APP-254: the sides the stat panel can stand at. */
    fun statSides(wide: Boolean): List<SlideEdge> = if (wide) listOf(SlideEdge.TOP) else listOf(SlideEdge.TOP, SlideEdge.BOTTOM)

    /**
     * APP-186: the stat panel's width in landscape ([wide]; clear of the camera block, whose ▲ and ▼ reach lower than the row of buttons, APP-254) and in
     * portrait, where it takes the screen's, and its tallest size: low in landscape, so there is table between it and the row of units.
     */
    fun statWidth(screenW: Dp, wide: Boolean = true): Dp =
        if (wide) (screenW - (CAMERA_WIDTH + CAMERA_TOP + SHEET_GAP) * 2).coerceIn(200.dp, 440.dp) else screenW - 12.dp
    fun statHeight(screenH: Dp, wide: Boolean = false): Dp = if (wide) (screenH * 0.3f).coerceIn(108.dp, 160.dp) else (screenH * 0.22f).coerceIn(120.dp, 160.dp)
    /** APP-254: the stat panel's top in landscape: just under the row of buttons ([topBottom]: the ☰ row's measured bottom), and under the roll history's handle where that stands below them ([handleTop]). */
    fun statTopWide(topBottom: Dp?, handleTop: Dp?): Dp {
        val rows = maxOf(measured(topBottom) ?: 0.dp, CAMERA_TOP + CAMERA_HEIGHT)
        return maxOf(rows, handleTop?.takeIf { it >= rows }?.let { it + HistoryDrawer.HANDLE_HEIGHT } ?: 0.dp) + SHEET_GAP
    }
    /**
     * APP-254: whether the dice and the odds have room under the stat panel in landscape, which gives way when not. [under]: the panel's bottom,
     * [rolls] and [bars]: the heights of the roll strip and the calculation bars that show (null: none), [floor]: the top of what stands at the bottom.
     */
    fun statLeavesRoom(under: Dp, rolls: Dp?, bars: Dp?, floor: Dp): Boolean =
        under + (rolls?.let { it + 4.dp + 2.dp + HistoryDrawer.HANDLE_HEIGHT } ?: 0.dp) + (bars?.let { it + 4.dp } ?: 0.dp) <= floor
    /** APP-236: the margin under the stat panel in portrait while no bar shows. */
    val STAT_BOTTOM: Dp = 6.dp
    /** APP-197: that room during your Activation too ([acting]), when the bar may take two rows ([INSET_BOTTOM_PORTRAIT]). */
    fun statBottom(acting: Boolean): Dp = if (acting) INSET_BOTTOM_PORTRAIT.dp else STAT_BOTTOM
    /** APP-188: the room the bar of a placement takes at the bottom, its three lines of text included. */
    val PLACE_ROOM: Dp = 74.dp

    /** APP-186: the room the stat panel takes at [side], in dp from the screen's top left: [height] high at [top], or over [bottom] (from the bottom edge); centred in landscape ([wide]). */
    fun statRect(side: SlideEdge, screenW: Dp, screenH: Dp, top: Dp, bottom: Dp, wide: Boolean = screenW > screenH, height: Dp = statHeight(screenH, wide)): tc.engine.play.ScreenRect {
        fun rect(l: Dp, t: Dp, r: Dp, b: Dp) = tc.engine.play.ScreenRect(l.value.toDouble(), t.value.toDouble(), r.value.toDouble(), b.value.toDouble())
        val w = statWidth(screenW, wide); val left = (screenW - w) / 2
        return if (side == SlideEdge.BOTTOM) rect(left, screenH - bottom - height, left + w, screenH - bottom) else rect(left, top, left + w, top + height)
    }

    /** APP-87: the camera row's buttons are this much larger than the map buttons. */
    const val CAMERA_SCALE = 1.15f
    /** Top of the camera row (APP-87): in the top right corner, at the top inset (both orientations, APP-138). */
    val CAMERA_TOP: Dp = 6.dp
    /** Under the Menu row (6 dp padding + 28 dp buttons + 6 dp gap): where the calculation bars go under both rows on a narrow screen. */
    val ROW_BELOW: Dp = 40.dp
    /** Room the camera row takes from the right edge (three 30 dp buttons × [CAMERA_SCALE], 6 dp apart, plus its 6 dp margin, with a little air). */
    val CAMERA_WIDTH: Dp = 126.dp
    /** The camera row's height: one row of 28 dp buttons × [CAMERA_SCALE]. */
    val CAMERA_HEIGHT: Dp = 33.dp
    /** APP-246: the touch area of ▲ and ▼, drawn as high as the camera row. */
    val LEVEL_TOUCH: Dp = 48.dp
    /**
     * Where the camera block ends for a side panel under it, which starts [SHEET_GAP] lower: with ▲ and ▼ there ([ceiling]) the empty edge of their touch
     * areas is that gap already, and a small phone on its side has no height to spare (APP-246).
     */
    fun cameraEnd(cameraBottom: Dp?, ceiling: Boolean): Dp? = if (ceiling) cameraBottom?.minus(SHEET_GAP) else cameraBottom
    /** Under the ☰ row: where the roll strip's top spots start. */
    val TOP_CLEAR: Dp = 46.dp
    /** APP-133: the widest the top-centre column (odds, charge and tests bars, the cover note) gets in portrait. */
    val CALC_MAX: Dp = 340.dp
    /** APP-150: the widest the column gets in landscape, and the room its bars need to lay out as one row there. */
    val CALC_MAX_WIDE: Dp = 600.dp
    val CALC_ONE_ROW_MIN: Dp = 420.dp
    /** APP-133: the narrowest the column may get beside the ☰ row and the camera bar before it moves under them. */
    val CALC_MIN: Dp = 200.dp
    /** APP-133: the column's gap from the pieces beside and above it. */
    val CALC_GAP: Dp = 6.dp

    /** APP-133: the top-centre column's room: the same [start] and [end] inset, so its centre is the screen's centre, its [top], and how its bars are [shape]d (APP-150). */
    data class CalcPlacement(val start: Dp, val end: Dp, val top: Dp, val shape: CalcShape = CalcShape())

    /**
     * APP-133: the column is centred on the screen with the same inset on both sides, the larger of the ☰ row's right edge and the camera
     * bar's width, so it never runs under either. When that leaves under [CALC_MIN] (a portrait phone) it goes under the ☰ row and the camera
     * bar instead, with a small margin on both sides. The measured edges are null before the first layout.
     * APP-149: a measured edge that is negative or not finite (a frame measured mid-rotation) counts as unmeasured, and no inset is ever
     * negative: Compose throws "Padding must be non-negative".
     * APP-150: in landscape ([wide]) the bars take the whole room between the insets, up to [CALC_MAX_WIDE], as one row from
     * [CALC_ONE_ROW_MIN] up. [counterBottom] is the scoreboard's bottom in portrait, where it sits under the ☰ row (APP-159): the column starts under it.
     */
    fun calcPlacement(screenW: Dp, topRight: Dp?, topBottom: Dp?, cameraBottom: Dp?, wide: Boolean = false, counterBottom: Dp? = null): CalcPlacement {
        val side = maxOf(measured(topRight) ?: 0.dp, CAMERA_WIDTH) + CALC_GAP
        val at = if (screenW - side * 2 >= CALC_MIN) CalcPlacement(side, side, 4.dp) else {
            val below = maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT))
            CalcPlacement(CALC_GAP, CALC_GAP, below + 4.dp)
        }
        val room = (screenW - at.start - at.end).coerceIn(0.dp, CALC_MAX_WIDE)
        val top = maxOf(at.top, measured(counterBottom)?.let { it + 4.dp } ?: 0.dp)
        return CalcPlacement(at.start.coerceAtLeast(0.dp), at.end.coerceAtLeast(0.dp), top.coerceAtLeast(0.dp),
            if (wide) CalcShape(room, fill = true, oneRow = room >= CALC_ONE_ROW_MIN) else CalcShape())
    }

    /** APP-159: the portrait scoreboard's height as drawn (the Turn over two rows), until it has been measured. */
    val COUNTER_HEIGHT: Dp = 76.dp

    /**
     * APP-159 (docs/plans/2026-12-21-app-159-portrait-scoreboard.md): the scoreboard's top in portrait, always centred on the screen under the
     * ☰ row and the camera bar. Null in landscape (it stays at the bottom right). A measured edge that is missing, negative or not finite
     * counts as unmeasured (APP-149).
     */
    fun counterTop(wide: Boolean, topBottom: Dp?, cameraBottom: Dp?): Dp? =
        if (wide) null else maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT)) + 4.dp

    /** APP-149: a measured edge, or null when it is missing, negative or not finite. */
    private fun measured(v: Dp?): Dp? = v?.takeIf { it.value.isFinite() && it.value >= 0f }

    /** In portrait the calculation bars start this far from the left edge (the room the old roster rail kept, APP-48). */
    val RAIL_WIDTH: Dp = 56.dp
    /** APP-80, APP-134: the scoreboard's widest size in landscape; the action bar ends left of it. */
    val COUNTER_WIDTH: Dp = 160.dp
    /** APP-159: its widest size in portrait, where nothing stands beside it. */
    val COUNTER_WIDTH_PORTRAIT: Dp = 220.dp
    /** APP-83: the room the force counter takes at the bottom right in landscape (6 dp margin, its height, a little air). */
    val COUNTER_BOTTOM_ROOM: Dp = 76.dp
    /** APP-134: the room the Turn panel takes at the bottom left in landscape (6 dp margin, its height, a little air); the point-ACTION aim buttons sit above it. */
    val TURN_ROOM: Dp = 44.dp
    /** APP-53: the share of the screen height the model sheet's bottom sheet may take in portrait (APP-196: 0.55 before the sheet was made compact). */
    const val SHEET_PORTRAIT = 0.42f
    /** APP-83: the model sheet's share of the screen width in landscape, its narrowest size, and the gap it keeps from the edges and the HUD pieces. */
    const val SHEET_SHARE = 0.30f
    val SHEET_MIN: Dp = 220.dp
    val SHEET_GAP: Dp = 8.dp
    /** APP-182: the target row's height, the same at every step, and the room it takes from the screen's bottom with its margin. */
    val TARGET_ROW_H: Dp = 68.dp
    val TARGET_ROOM: Dp = TARGET_ROW_H + 8.dp
    /** APP-216: the Eye view's 🎯 Fire button, across, and how far over the bottom edge it stands: clear of the target row and, in landscape, of the scoreboard ([rowTop], [scoreTop]: their top edges). */
    val FIRE_SIZE: Dp = 64.dp
    fun fireBottom(screenH: Dp, wide: Boolean, rowTop: Dp?, scoreTop: Dp?): Dp =
        listOfNotNull(TARGET_ROOM, rowTop?.let { screenH - it }, scoreTop?.takeIf { wide }?.let { screenH - it }).maxOf { it } + 8.dp
    /** APP-182: what the row leaves free at each side: in landscape it stands between the Turn panel and the scoreboard. */
    fun targetSides(wide: Boolean): Pair<Dp, Dp> = if (wide) TURN_WIDTH + 4.dp to COUNTER_WIDTH + 12.dp else 6.dp to 6.dp
    /** Screens narrower than this (portrait phones) push the calculation bars right of the camera bar. */
    val NARROW: Dp = 600.dp
    /**
     * APP-49: the bands the HUD covers, kept out of the camera's framing: the top (☰ row, camera bar, calculation bars) and the bottom
     * (action bar), in dp. The force counter only takes a corner (APP-80), so no side band.
     */
    const val INSET_TOP = 110.0
    /** APP-159: in portrait the scoreboard under the ☰ row ends lower than that. */
    const val INSET_TOP_PORTRAIT = 124.0
    /** APP-128, APP-184: the landscape bar, [BAR_TOUCH_H] high with its touch area, and its margin, with a little air. */
    const val INSET_BOTTOM = 46.0
    /** APP-28 H6, APP-128: in portrait the action bar may take two rows of [BAR_BTN_H] buttons (111 dp) and its 6 dp margin: the room it takes. */
    const val INSET_BOTTOM_PORTRAIT = 122.0
    /** APP-141: the roll strip's height until it has been measured. */
    val STRIP_GUESS: Dp = 76.dp
    /** APP-185: a notification's widest size, the gap it keeps from the screen's edges (both sides together) and its height (two lines). */
    val NOTE_MAX: Dp = 340.dp
    val NOTE_EDGES: Dp = 24.dp
    val NOTE_H: Dp = 48.dp
    val NOTE_BOTTOM: Dp = 6.dp
    /** APP-185: about how wide the Turn panel is at the bottom left in landscape, with its margin. */
    val TURN_WIDTH: Dp = 96.dp

    /**
     * APP-185: where the one notification goes: in the action bar's place at the bottom centre, which is free whenever it shows (Christian,
     * 2026-12-22), always one width. In landscape it moves aside to stand between the Turn panel and the scoreboard, and clear of the side
     * panels ([left], [right]: what they take of the width). When they leave too little room it goes above the Turn panel or the scoreboard it
     * would reach, under the right panel, which then ends above it ([NotePlace.end]). In portrait it stands above a panel that is up at the
     * bottom ([rooms]: the heights those take, from the screen's bottom); in landscape too (APP-254), where the row of units lifts the Turn panel and the
     * scoreboard as well.
     */
    fun notePlace(screenW: Dp, wide: Boolean, left: Dp, right: Dp, rooms: List<Dp?>): NotePlace {
        val room = rooms.mapNotNull { measured(it) }.maxOrNull() ?: 0.dp
        val centred = minOf(NOTE_MAX, screenW - NOTE_EDGES)
        val rest = if (room > 0.dp) room + 4.dp else NOTE_BOTTOM
        if (!wide) return NotePlace((screenW - centred) / 2, centred, rest)
        val from = left + TURN_WIDTH
        val to = screenW - maxOf(right, COUNTER_WIDTH + 12.dp)
        if (to - from >= centred) return NotePlace(((screenW - centred) / 2).coerceIn(from, to - centred), centred, rest)
        val between = screenW - left - right
        val band = if (between >= NOTE_MAX + NOTE_EDGES) between else screenW - left
        val width = minOf(NOTE_MAX, band - NOTE_EDGES)
        val start = left + (band - width) / 2
        var bottom = rest
        if (start < from) bottom = maxOf(bottom, counterBottom(room.takeIf { it > 0.dp }) + TURN_ROOM - 2.dp)
        if (start + width > screenW - COUNTER_WIDTH - 12.dp) bottom = maxOf(bottom, counterBottom(room.takeIf { it > 0.dp }) + COUNTER_BOTTOM_ROOM - 2.dp)
        return NotePlace(start, width, bottom)
    }
    /** The most of the screen's height one of [momentInsets]' bands takes. */
    private const val MOMENT_MAX = 0.55

    /**
     * APP-141: the bands left by the HUD pieces that show at the moment, for the framing of an action or an aim (the resting bands above stay for
     * previews): [tops] are the bottom edges of the pieces along the top, [bottoms] the top edges of those along the bottom, both from the
     * screen's top; null or unmeasured ones do not count. [left] and [right]: what the side panels take of the width in landscape (APP-180, APP-184).
     */
    fun momentInsets(screenW: Dp, screenH: Dp, tops: List<Dp?>, bottoms: List<Dp?>, left: Dp = 0.dp, right: Dp = 0.dp): tc.engine.play.ViewInsets {
        val top = tops.mapNotNull { measured(it) }.maxOrNull() ?: 0.dp
        val bottom = bottoms.mapNotNull { measured(it) }.minOrNull()?.let { screenH - it } ?: 0.dp
        return tc.engine.play.ViewInsets.of(screenW.value.toDouble(), screenH.value.toDouble(), left.value.toDouble(), top.value.toDouble(), right.value.toDouble(), bottom.value.toDouble(),
            if (top + bottom > screenH * 0.8f) 0.4 else MOMENT_MAX)
    }
    /** APP-141: whether a corner piece from [left] to [right] reaches into the middle third of the screen (else it stands clear of what is framed). */
    fun inMiddle(screenW: Dp, left: Dp, right: Dp): Boolean = right > screenW / 3 && left < screenW * 2 / 3
    /** APP-28 H4: the share of the screen height the prompt sheet takes in portrait; in landscape it is a side panel ([leftBounds]). */
    const val PROMPT_PORTRAIT = 0.4f
    fun promptHeight(screenHeight: Dp): Dp = screenHeight * PROMPT_PORTRAIT
    /**
     * APP-180: in landscape the prompt sheet slides in from the left, under the ☰ row, to be in reach of the thumb. Its width: 40% of the screen,
     * but ending about where the centred roll strip begins, and never under [PROMPT_SIDE_MIN].
     */
    val PROMPT_SIDE_MIN: Dp = 260.dp
    fun promptSideWidth(screenW: Dp): Dp = minOf(screenW * 0.4f, (screenW - STRIP_WIDTH) / 2 - 6.dp).coerceAtLeast(PROMPT_SIDE_MIN).coerceAtMost(screenW - 12.dp)
    /** APP-184: a panel at the left in landscape, [width] wide: from under the ☰ row ([topRow], its measured bottom) to the bottom edge (the action bar never shows beside one). */
    fun leftBounds(screenH: Dp, width: Dp, topRow: Dp?): SheetBounds {
        val top = (measured(topRow)?.takeIf { it > 0.dp } ?: ROW_BELOW) + 4.dp
        return SheetBounds(width, top, 6.dp, (screenH - top - 6.dp).coerceAtLeast(0.dp))
    }
    /**
     * APP-96: the deployment row along the bottom (it replaces the prompt sheet while you deploy in the HUD): its height (the note line, a
     * token's picture, name and last line, and the frame), a token's width, picture and last line (its number and base size, APP-251), and the width
     * of "Activate" at the end of the picking row.
     * APP-254: the same in landscape.
     */
    val DEPLOY_ROW_H: Dp = 114.dp
    val DEPLOY_TOKEN_W: Dp = 72.dp
    val DEPLOY_FIGURE: Dp = 44.dp
    val DEPLOY_REST_W: Dp = 120.dp
    val DEPLOY_LAST_LINE: Dp = 18.dp
    /** APP-96: the band the row and its 6 dp margin take at the bottom, kept out of the camera's framing. */
    fun deployRoom(): Dp = DEPLOY_ROW_H + 6.dp
    /** The roll strip's width as drawn (APP-94), and the full roll card's when the strip is tapped (APP-49): never narrower than the strip. */
    val STRIP_WIDTH: Dp = 220.dp * ROLL_SCALE
    val CARD_WIDTH: Dp = maxOf(260.dp, STRIP_WIDTH)
    /**
     * APP-131: the roll strip's top, always centred on the screen: 4 dp from the top when the room between the ☰ row's right edge ([topRight]) and the
     * camera bar's left edge ([cameraLeft]) holds a strip [width] wide with [CALC_GAP] on each side, else under both ([topBottom], [cameraBottom]).
     * A missing or unmeasured edge counts as the ☰ row and camera bar's own sizes.
     * APP-164: in [portrait] it is never beside them: always under the ☰ row, the camera bar and the scoreboard ([counterBottom], when measured).
     */
    fun rollTop(screenW: Dp, width: Dp, topRight: Dp?, topBottom: Dp?, cameraLeft: Dp?, cameraBottom: Dp?, portrait: Boolean = false, counterBottom: Dp? = null): Dp {
        if (portrait) return maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT), measured(counterBottom) ?: 0.dp) + 4.dp
        val left = (measured(topRight) ?: menuRowMaxWidth(screenW)) + CALC_GAP
        val right = (measured(cameraLeft) ?: (screenW - CAMERA_WIDTH)) - CALC_GAP
        if ((screenW - width) / 2 >= left && (screenW + width) / 2 <= right) return 4.dp
        return maxOf(measured(topBottom) ?: ROW_BELOW, measured(cameraBottom) ?: (CAMERA_TOP + CAMERA_HEIGHT)) + 4.dp
    }

    /** APP-164: the roll strip's (or pinned card's) width: the screen's width less 6 dp each side in portrait, else as drawn. */
    fun rollWidth(screenW: Dp, portrait: Boolean, pinned: Boolean): Dp =
        if (portrait) screenW - 12.dp else (if (pinned) CARD_WIDTH else STRIP_WIDTH).coerceAtMost(screenW - 12.dp)

    /**
     * APP-80: the force counter's distance from the bottom edge in landscape (in portrait it is at the top, [counterTop]): above the action
     * bar ([bar], its room) when the bar would reach it (APP-128: [BarLayout.counterAbove]); 6 dp otherwise (APP-184: no panel comes from the bottom there).
     */
    fun counterBottom(bar: Dp?): Dp = if (bar != null) bar + 6.dp else 6.dp

    /** APP-128: the action bar's buttons: all one size, from [BAR_BTN_MAX] wide down to [BAR_BTN_MIN] as more show, [BAR_BTN_H] high. */
    val BAR_BTN_MAX: Dp = 88.dp
    val BAR_BTN_MIN: Dp = 56.dp
    val BAR_BTN_H: Dp = 48.dp
    /**
     * APP-184: in landscape the buttons are drawn half as high, icon and label on one line, but take touches over [BAR_TOUCH_H]. Narrower than
     * [BAR_LABEL_MIN] they show the icon and count only.
     */
    val BAR_BTN_H_WIDE: Dp = 24.dp
    val BAR_TOUCH_H: Dp = 40.dp
    val BAR_LABEL_MIN: Dp = 72.dp
    /** APP-128: the gap between two buttons, and the bar frame's padding round them. */
    val BAR_GAP: Dp = 5.dp
    val BAR_PAD: Dp = 5.dp

    /**
     * APP-128 (docs/plans/2026-12-18-app-127-base-fill-and-centred-bar.md): the action bar centred on a [screenW] wide screen with [n] buttons
     * of one width. The width is the room shared out by the buttons, at most [BAR_BTN_MAX]; it only shrinks as [n] grows. Landscape ([wide]):
     * one row in the room the force counter leaves on both sides, so the bar never meets it; when that room would make the buttons narrower than
     * [BAR_BTN_MIN], the buttons stay at the narrowest size on the whole width and the counter goes above the bar. Portrait: one row while [n]
     * buttons fit at the narrowest size, else two rows of `ceil(n / 2)` at the narrowest size; the scoreboard is at the top of the screen (APP-159), so nothing sits above the bar.
     */
    fun barLayout(screenW: Dp, n: Int, wide: Boolean): BarLayout {
        val count = n.coerceAtLeast(1)
        // a whole number of dp: a fraction rounds up on every button and leaves the last one a pixel short
        fun fit(room: Dp, k: Int): Dp = kotlin.math.floor(((room - BAR_PAD * 2 - BAR_GAP * (k - 1)) / k).value).dp
        val full = screenW - 12.dp
        if (wide) {
            val clear = fit(screenW - (COUNTER_WIDTH + 12.dp) * 2, count)
            return if (clear >= BAR_BTN_MIN) BarLayout(clear.coerceAtMost(BAR_BTN_MAX), 1, count, counterAbove = false, slim = true)
            else BarLayout(minOf(BAR_BTN_MIN, fit(full, count)), 1, count, counterAbove = true, slim = true)
        }
        val one = fit(full, count)
        if (one >= BAR_BTN_MIN) return BarLayout(one.coerceAtMost(BAR_BTN_MAX), 1, count, counterAbove = false)
        val perRow = (count + 1) / 2
        return BarLayout(minOf(BAR_BTN_MIN, fit(full, perRow)), 2, perRow, counterAbove = false)
    }

    /**
     * APP-83: where the model sheet goes in landscape: [SHEET_SHARE] of the width at the right edge ([SHEET_GAP] in), its top [SHEET_GAP]
     * under the camera row, its bottom [SHEET_GAP] above the highest piece along the bottom ([bottomTops]: the tops of the action bar, the
     * message area and the force counter, measured from the top), and never the full height. [cameraBottom]: the camera row's measured bottom,
     * lower where ▲ and ▼ are under it (APP-246).
     */
    fun sheetBounds(screenW: Dp, screenH: Dp, bottomTops: List<Dp>, cameraBottom: Dp? = null): SheetBounds {
        val top = maxOf(CAMERA_TOP + CAMERA_HEIGHT, measured(cameraBottom) ?: 0.dp) + SHEET_GAP
        val lowest = (bottomTops + (screenH - INSET_BOTTOM.dp)).minOrNull()!!
        val bottom = (screenH - lowest + SHEET_GAP).coerceAtLeast(SHEET_GAP)
        return SheetBounds(sheetWidth(screenW), top, bottom, (screenH - top - bottom).coerceAtLeast(80.dp))
    }

    fun sheetWidth(screenW: Dp): Dp = (screenW * SHEET_SHARE).coerceAtLeast(SHEET_MIN).coerceAtMost(screenW - SHEET_GAP * 2)

    /**
     * The camera row's offset from the top right corner: always in the corner, [CAMERA_TOP] down and 6 dp in, in both orientations
     * (APP-87, APP-138). The Menu row ends before it ([menuRowMaxWidth]), so the two never meet.
     */
    fun cameraOffset(): Pair<Dp, Dp> = 6.dp to CAMERA_TOP

    /** APP-138: the widest the ☰ row (its 6 dp padding aside) may be on a [screenW] wide screen: it ends [CAMERA_WIDTH] + 12 dp before the right edge. */
    fun menuRowMaxWidth(screenW: Dp): Dp = (screenW - CAMERA_WIDTH - 12.dp - 6.dp).coerceAtLeast(0.dp)

    /** APP-138: under this room the ☰ row's text chips (the 🎲 turn chip, "Your choice") show their icon only. */
    val MENU_ROW_COMPACT: Dp = 300.dp
    fun menuRowCompact(screenW: Dp): Boolean = menuRowMaxWidth(screenW) < MENU_ROW_COMPACT
}

/**
 * APP-49: the board panes tell the HUD where models stand on screen, in the pane's pixels, for the views's resting framing (where a camera
 * glide is heading, not where it is now). Read once per roll; setting it never recomposes the board (fps rule from APP-8 / APP-28).
 */
internal class FocusCtl {
    var project: ((List<Int>) -> List<Pair<Float, Float>>)? = null
    /** APP-216: where the middle of a cell stands on screen, as [project] tells a model's place; null when it is behind the camera. */
    var spot: ((tc.engine.sim.Pos) -> Pair<Float, Float>?)? = null
    /** APP-214: whether the camera is on its way somewhere. */
    var moving: (() -> Boolean)? = null
    /** APP-214: counts the board's layouts, so what follows [project] looks again after one. */
    var laid by mutableStateOf(0)
    /** APP-98: the table point the camera looks at, in inches. */
    var centre: (() -> androidx.compose.ui.geometry.Offset)? = null
    /** APP-96: the table point in inches under a point in the window (null off the table), for a model dragged in from the deployment row. */
    var toTable: ((androidx.compose.ui.geometry.Offset) -> androidx.compose.ui.geometry.Offset?)? = null
}

/**
 * APP-87: the tactical HUD's camera controls, one row in the top right corner, [HudLayout.CAMERA_SCALE] larger than the map buttons: ⟲ back
 * to the match's starting angle and framing, ⤢ the whole field, and the 2D/3D switch. Turning, zoom and the ground legend went (pinch,
 * a tap on a side edge (APP-97) and the map itself do them). In the Eye view (APP-13) ⤢ goes back to the table camera, and (APP-165) − and +
 * zoom out and in, with a "×2.5" label while zoomed ([eyeZoom]).
 * [switch] is the button `GameScreen` already draws (lock ring).
 */
@Composable
internal fun HudCameraBar(eye: Boolean, switch: @Composable () -> Unit, onCam: (String) -> Unit, onEyeBack: () -> Unit, modifier: Modifier = Modifier,
    eyeZoom: Double = 1.0, onEyeZoom: (Double) -> Unit = {},
    /** APP-246: the [CeilingButtons], under the row; null on a table with nothing to cut. */
    level: (@Composable () -> Unit)? = null) = Column(modifier, horizontalAlignment = Alignment.End) {
    Row( horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (eye) {
            // APP-165: zoom in and out by EYE_ZOOM_STEP, with how far it is zoomed while it is
            if (eyeZoom > 1.005) Text(eyeZoomLabel(eyeZoom), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            MapButton("−", enabled = eyeZoom > 1.005, scale = HudLayout.CAMERA_SCALE) { onEyeZoom(1 / EYE_ZOOM_STEP) }
            MapButton("+", enabled = eyeZoom < tc.engine.play.EyeCamera.FOV_DEG / tc.engine.play.EyeCamera.MIN_FOV_DEG - 0.005, scale = HudLayout.CAMERA_SCALE) { onEyeZoom(EYE_ZOOM_STEP) }
            MapButton("⤢", scale = HudLayout.CAMERA_SCALE, onClick = onEyeBack)
            return@Row
        }
        MapButton("⟲", scale = HudLayout.CAMERA_SCALE) { onCam("reset") }
        MapButton("⤢", scale = HudLayout.CAMERA_SCALE) { onCam("fit") }
        switch()
    }
    if (!eye) level?.invoke()
}

/**
 * APP-246: ▲ and ▼ take the ceiling a step up or down ([onStep]; null: there is none further), with where it is between them: [ceiling] in inches, null for
 * all of the terrain. [more]: ▲ has a dot, as the unit can reach or aim at something above. Each takes touches over [HudLayout.LEVEL_TOUCH].
 */
@Composable
internal fun CeilingButtons(ceiling: Int?, up: (() -> Unit)?, down: (() -> Unit)?, more: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    @Composable fun step(sign: String, tag: String, says: String, dot: Boolean, go: (() -> Unit)?) = Box(
        Modifier.size(HudLayout.LEVEL_TOUCH).testTag(tag).semantics { contentDescription = says }.clickable(enabled = go != null) { go?.invoke() }, contentAlignment = Alignment.Center,
    ) {
        val shape = RoundedCornerShape(4.dp)
        Box(Modifier.size(HudLayout.CAMERA_HEIGHT).background(P.iron.copy(alpha = 0.9f), shape).border(1.dp, P.hair, shape), contentAlignment = Alignment.Center) {
            Text(sign, color = if (go == null) P.muted else P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (dot) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(7.dp).background(P.amber, CircleShape).testTag("level.more"))
        }
    }
    step("▼", "level.down", Tr.t("ui.map.level.lower"), false, down)
    Text(ceiling?.let { "$it\"" } ?: Tr.t("ui.map.level.all"), Modifier.widthIn(min = 30.dp).background(P.iron.copy(alpha = 0.9f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 3.dp).testTag("level.now"),
        color = if (ceiling == null) P.bone else P.brass, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1)
    step("▲", "level.up", Tr.t("ui.map.level.higher"), more, up)
}

/**
 * APP-150: how the top-centre bars are drawn: at most [max] wide, [fill]ing that width (landscape) or only as wide as their text (portrait),
 * as one row ([oneRow]) or two lines.
 */
internal data class CalcShape(val max: Dp = HudLayout.CALC_MAX, val fill: Boolean = false, val oneRow: Boolean = false)
internal val LocalCalcShape = androidx.compose.runtime.compositionLocalOf { CalcShape() }

/** APP-184: the tactical HUD's panels, for [HudLayout.edgeOf]: [MODEL] is the model sheet, [TARGETS] the row a target is chosen in (APP-182), [ROLLS] the roll strip and history, [MOVE] the move bar, [PLACE] the bar of a placement (APP-188), [STATS] the selected model's stat panel (APP-186), whose side [HudLayout.panelSide] picks. */
internal enum class HudPanel { PROMPT, MODEL, STATS, DEPLOY, ROLLS, BAR, TARGETS, MOVE, PLACE, NOTE }

/** APP-185: the notification's place: its left edge, its width and its distance from the bottom. */
internal data class NotePlace(val start: Dp, val width: Dp, val bottom: Dp) {
    val end: Dp get() = start + width
    /** The height it takes from the screen's bottom, itself included. */
    val room: Dp get() = bottom + HudLayout.NOTE_H
}

/** APP-128: the action bar's shape: every button [buttonW] wide, in [rows] rows of at most [perRow]; [counterAbove]: the force counter sits above it (landscape only, APP-150). APP-184: [slim]: the landscape bar, half as high. */
internal data class BarLayout(val buttonW: Dp, val rows: Int, val perRow: Int, val counterAbove: Boolean, val slim: Boolean = false) {
    /** The bar's size with its frame: as wide as its widest row, as high as its rows. */
    val width: Dp get() = buttonW * perRow + HudLayout.BAR_GAP * (perRow - 1) + HudLayout.BAR_PAD * 2
    val height: Dp get() = if (slim) HudLayout.BAR_TOUCH_H else HudLayout.BAR_BTN_H * rows + HudLayout.BAR_GAP * (rows - 1) + HudLayout.BAR_PAD * 2
    /** APP-184: whether the buttons have room for their labels. */
    val labels: Boolean get() = !slim || buttonW >= HudLayout.BAR_LABEL_MIN
}
/** APP-83: a side panel's place in landscape: its width, its distance from the top and from the bottom, and its tallest size. */
internal data class SheetBounds(val width: Dp, val top: Dp, val bottom: Dp, val maxHeight: Dp)

/** APP-165: one press of the Eye view's + or − zooms by this much. */
internal const val EYE_ZOOM_STEP = 1.5

/** APP-165: how far the Eye view is zoomed, as "×2.5" (one decimal, none for a whole number). */
internal fun eyeZoomLabel(zoom: Double): String {
    val tenths = kotlin.math.floor(zoom * 10 + 0.5).toInt()
    return "×" + if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}
