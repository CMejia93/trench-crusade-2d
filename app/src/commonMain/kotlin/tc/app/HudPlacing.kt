package tc.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.CoverMark
import tc.engine.play.DragSnap
import tc.engine.sim.Board
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Terrain

/** APP-188: what is being put down: a model (Rapid Redeployment too), a gun battery or the Altar of Torment. */
internal enum class PlaceKind { MODEL, BATTERY, ALTAR }

/**
 * APP-188 (docs/plans/2026-12-22-app-186-188-selection-and-deployment.md): a placement that waits for ✔: [model] (null for a gun battery or the Altar)
 * would stand at [snap]. It lives on the screen only: the game hears nothing until ✔.
 */
internal data class Placing(val kind: PlaceKind, val model: ModelState?, val snap: DragSnap) {
    /** Whether a drag that starts at table point [o] takes the ghost: on its base, or half an inch round it for the finger. */
    fun grabs(o: Offset): Boolean = (o - Offset(snap.x, snap.y)).getDistance() <= snap.radius + 0.5f
}

/** The Altar of Torment's size (Court: "a 60mm impassable terrain piece"). */
private const val ALTAR_MM = 60

/** APP-188: a piece 2 x 2 cells large (a gun battery, the Altar) with its top-left cell on [at]. */
internal fun pieceSnap(at: Pos, radius: Float): DragSnap = DragSnap(at, at.x + 1f, at.y + 1f, 0f, 0f, radius)

/** APP-188: the Altar's place nearest the table point ([x], [y]) of the [anchors] it may take; null when there is none. */
internal fun altarSnap(anchors: Set<Pos>, x: Float, y: Float): DragSnap? =
    anchors.minWithOrNull(compareBy({ (it.x + 1 - x) * (it.x + 1 - x) + (it.y + 1 - y) * (it.y + 1 - y) }, { it.y }, { it.x }))?.let { pieceSnap(it, tc.engine.sim.Geometry.radius(ALTAR_MM).toFloat()) }

/**
 * APP-188: inches from the base at [snap] to the front of the Deployment Zone on the [left] or right edge; null when it stands past the front
 * (Infiltrators and other models with a zone of their own).
 */
internal fun zoneFront(board: Board, left: Boolean, snap: DragSnap): Double? {
    val gap = if (left) board.fieldLeft + board.zoneDepth - (snap.x + snap.radius) else snap.x - snap.radius - (board.fieldRight + 1 - board.zoneRight)
    return if (gap < -0.05f) null else gap.toDouble().coerceAtLeast(0.0)
}

/** APP-188: what the spot is, in words: trench floor, the height a base of [mm] stands at there (APP-205), how far the zone's front is, and cover from the enemies on the table ([cover]; none there: nothing about it). */
internal fun placeText(board: Board, left: Boolean, snap: DragSnap, cover: List<CoverMark>, mm: Int = 0, heightMm: Int = 0): String = buildList {
    if (snap.to.up == 0 && board.inBounds(snap.to) && board.at(snap.to) == Terrain.TRENCH) add(Tr.t("ui.map.place.trench"))
    heightText(board, snap.to, mm, heightMm)?.let { add(it) }
    zoneFront(board, left, snap)?.let { add(Tr.t("ui.map.place.front", "n" to Tr.num(it))) }
    if (cover.isNotEmpty()) cover.filter { it.sees }.let { seen ->
        add(if (seen.isEmpty()) Tr.t("ui.map.cover.none") else Tr.n("ui.map.cover.some", seen.size, "covered" to seen.count { it.inCover }))
    }
}.joinToString(" · ")

/**
 * APP-188, APP-284: the menus' panel while a placement waits: the piece's [name] and what the spot is ([spot]), then ⓘ (the model's panel; none for a battery or the Altar),
 * ✕ (back to the row) and ✔.
 */
@Composable
internal fun HudPlaceBar(grid: HudGrid, name: String, spot: String, onInfo: (() -> Unit)?, onCancel: () -> Unit, onOk: () -> Unit, modifier: Modifier = Modifier) =
    HudConfirm(grid, modifier, buttons = { at ->
        if (onInfo != null) SmallButton("ⓘ", "place.info", at, Tr.t("ui.sheet.full"), ink = P.brass, size = 16.sp, up = 8.dp, down = 4.dp, onClick = onInfo)
        SmallButton("✕", "place.cancel", at, Tr.t("ui.cancel"), ink = P.crimson, size = 16.sp, up = 8.dp, down = 4.dp, onClick = onCancel)
        SmallButton("✔", "place.ok", at, active = true, ink = P.moss, size = 18.sp, up = 8.dp, down = 4.dp, onClick = onOk)
    }) {
        Text(name, color = P.bone, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 12.sp, style = TIGHT, maxLines = if (grid.wide) 3 else 1, overflow = TextOverflow.Ellipsis)
        FitText(spot, Modifier.testTag("place.spot"), maxSp = 10.sp, minSp = 9.sp, maxLines = if (grid.wide) 8 else 1, color = P.ash, style = TIGHT, ellipsis = true)
    }

/**
 * APP-284: the menus' panel while something waits for ✔: [text] over a row of [buttons] equally wide. In landscape as high as the panel, the buttons at its bottom; in
 * portrait as high as the row of units.
 */
@Composable
internal fun HudConfirm(grid: HudGrid, modifier: Modifier = Modifier, buttons: @Composable RowScope.(Modifier) -> Unit, text: @Composable ColumnScope.() -> Unit) {
    if (grid.wide) Column(modifier.size(grid.side, grid.panelH).hudFrame(P.gold).keepTaps().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp), content = text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { buttons(Modifier.weight(1f).height(40.dp)) }
    } else Column(modifier.size(grid.side, HudGrid.CARDS_H).hudFrame(P.gold).keepTaps().padding(horizontal = 6.dp, vertical = 3.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, content = text)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { buttons(Modifier.weight(1f).height(28.dp)) }
    }
}
