package tc.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.Prompt
import tc.engine.play.ViewState
import tc.engine.sim.ModelState

/**
 * APP-96 (docs/plans/2026-12-17-app-95-deployment-row.md): what dragging a token out of the deployment row reports. [onStart] when a long press
 * picks the token up; [onMove] with the finger's point in the window, or null while it is still over the row; [onEnd] when it lifts (it puts the
 * model down where the ghost is, if there is one); [onCancel] when the system takes the touch away.
 */
internal class RowDrag(val onStart: (ModelState) -> Unit, val onMove: (ModelState, Offset?) -> Unit, val onEnd: (ModelState) -> Unit, val onCancel: (ModelState) -> Unit)

/** SIM-25: [RowDrag] for the one piece that is no model, the gun battery. */
internal class PieceDrag(val onStart: () -> Unit, val onMove: (Offset?) -> Unit, val onEnd: () -> Unit, val onCancel: () -> Unit)
/** The id of the gun battery's token while it is carried (models count from 0). */
internal const val GUN_TOKEN = -2

/**
 * APP-284: the menus' panel of cards (units to deploy or to activate, targets), one to a [Card]: in landscape two across down the whole panel, then it scrolls, with
 * [foot] at its bottom; in portrait one row [HudGrid.CARDS_H] high with [foot] at its end. The card [at] is brought into it when it does not show.
 */
@Composable
internal fun HudCards(grid: HudGrid, cards: List<Card>, at: Int, modifier: Modifier = Modifier, foot: @Composable (Modifier) -> Unit) {
    if (grid.wide) {
        val state = rememberLazyGridState()
        LaunchedEffect(at) {
            val seen = state.layoutInfo
            if (at in cards.indices && seen.visibleItemsInfo.none { it.index == at && it.offset.y >= 0 && it.offset.y + it.size.height <= seen.viewportEndOffset }) state.animateScrollToItem(at)
        }
        Column(modifier.size(grid.side, grid.panelH).hudFrame(P.gold).keepTaps().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f), state, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(cards, key = { it.key }) { it.draw(Modifier.fillMaxWidth(), CARD_FIGURE_WIDE) }
            }
            foot(Modifier.fillMaxWidth().height(40.dp))
        }
        return
    }
    val state = rememberLazyListState()
    LaunchedEffect(at) { if (at in cards.indices && !state.shows(at)) state.animateScrollToItem(at) }
    Row(modifier.size(grid.side, HudGrid.CARDS_H).hudFrame(P.gold).keepTaps().padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(Modifier.weight(1f).wheelAcross(state), state = state, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(cards, key = { it.key }) { it.draw(Modifier.width(CARD_W).fillMaxHeight(), CARD_FIGURE) }
        }
        foot(Modifier.fillMaxHeight())
    }
}

/** One card of [HudCards]: [draw] takes its place and the size of its picture. */
internal class Card(val key: Any, val draw: @Composable (Modifier, Dp) -> Unit)
/** A card in portrait, as wide as a button of the action bar, and the picture on it; the picture in landscape. */
private val CARD_W = 56.dp
private val CARD_FIGURE = 38.dp
private val CARD_FIGURE_WIDE = 46.dp
/** The button at the end of a row of units, in portrait. */
private val FOOT_W = 78.dp

/** Whether all of the item [at] shows. */
private fun LazyListState.shows(at: Int): Boolean = layoutInfo.let { i -> i.visibleItemsInfo.any { it.index == at && it.offset >= 0 && it.offset + it.size <= i.viewportEndOffset } }

/** What a card shows: [picture] (with [badge] at its lower left) over [name], and [line] under it. */
@Composable
internal fun CardFace(name: String, line: String, line2: Boolean, modifier: Modifier, badge: (@Composable () -> Unit)? = null, picture: @Composable () -> Unit) =
    Column(modifier.padding(vertical = 1.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            picture()
            if (badge != null) Box(Modifier.align(Alignment.BottomStart).padding(start = 1.dp).testTag("hud-deploy-number")) { badge() }
        }
        Text(name, color = P.bone, fontSize = 9.sp, lineHeight = 11.sp, style = TIGHT, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        if (line2) Text(line, color = P.ash, fontSize = 9.sp, lineHeight = 11.sp, style = TIGHT, maxLines = 1)
    }

/**
 * APP-96, APP-284: the models still to deploy, in the menus' panel. Each card shows the model's picture, name and number. A tap on one picks it (its own zone turns
 * green, and a tap on a green cell places it); a long press picks it up and a drag carries it onto the table ([drag]). "Auto" ends the panel ([onRest]) and stands
 * outside the scrolling list, so it always shows. [dragging]: the one being carried, drawn faded. SIM-25: your gun batteries have one card at the end, with how many
 * are left ([onPickGun], [gunDrag]). What to do, or why the last placement was refused, is in the top row ([deployTitle]).
 */
@Composable
internal fun HudDeployRow(
    grid: HudGrid, prompt: Prompt.Deploy, view: ViewState, picked: ModelState?, dragging: Int?,
    onPick: (ModelState) -> Unit, onRest: () -> Unit, drag: RowDrag, modifier: Modifier = Modifier,
    onPickGun: () -> Unit = {}, gunDrag: PieceDrag? = null,
) {
    val rowAt = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // over the panel itself the finger offers no cell
    val offRow: (Offset) -> Offset? = { w ->
        val r = rowAt[0]?.takeIf { it.isAttached }
        val local = r?.windowToLocal(w)
        if (r != null && local != null && local.x in 0f..r.size.width.toFloat() && local.y in 0f..r.size.height.toFloat()) null else w
    }
    val cards = prompt.remaining.mapNotNull { m -> view.model(m.id)?.let { mv -> Card(m.id) { at, figure -> DeployToken(mv, m, m == picked, dragging == m.id, { onPick(m) }, drag, offRow, at, figure) } } } +
        listOfNotNull(if (prompt.batteries > 0) Card("gun") { at, figure -> GunToken(prompt.batteries, picked == null, dragging == GUN_TOKEN, onPickGun, gunDrag, offRow, at, figure) } else null)
    HudCards(grid, cards, if (picked == null) cards.lastIndex else prompt.remaining.indexOf(picked), modifier.onGloballyPositioned { rowAt[0] = it }) { at ->
        SmallButton(if (prompt.redeploy) "✓ " + Tr.t("ui.hud.deploy.keep") else "⚡ " + Tr.t("ui.hud.deploy.auto"), "hud-deploy-rest", if (grid.wide) at else at.width(FOOT_W), ink = P.brass, size = 12.sp, lines = 2, onClick = onRest)
    }
}

/** What the top row says while you deploy. */
internal fun deployTitle(prompt: Prompt.Deploy): String =
    if (prompt.redeploy) Tr.t("ui.game.deploy.redeploy", "rule" to ruleName("Rapid Redeployment").uppercase()) else deployLimit(prompt)?.let { "$it · " + Tr.t("ui.game.deploy.dragShort") } ?: Tr.t("ui.game.deploy.drag")

/**
 * APP-236, APP-284: the same panel while you pick the model to activate: [models] are those that still can, [picked] the one previewed (a tap on a card previews it,
 * [onPick]) and "Activate" ends it.
 */
@Composable
internal fun HudPickRow(
    grid: HudGrid, models: List<tc.engine.play.ModelView>, picked: Int?, onPick: (Int) -> Unit, onActivate: () -> Unit,
    modifier: Modifier = Modifier,
) = HudCards(grid, models.map { mv -> Card(mv.id) { at, figure -> RowToken(mv, mv.id == picked, false, Modifier, { onPick(mv.id) }, at, figure, Modifier.testTag(if (mv.id == picked) "pick.unit.${mv.id}" else "pick.other.${mv.id}")) } },
    models.indexOfFirst { it.id == picked }, modifier) { at ->
    SmallButton(Tr.t("ui.hud.activate").uppercase().let { if (grid.wide) it else it.replace("▶ ", "▶\n") }, "pick.activate", if (grid.wide) at else at.width(FOOT_W), active = true, size = 12.sp, lines = 2, onClick = onActivate)
}

/** APP-96: one model to deploy. */
@Composable
private fun DeployToken(
    mv: tc.engine.play.ModelView, m: ModelState, picked: Boolean, carried: Boolean, onTap: () -> Unit, drag: RowDrag,
    offRow: (Offset) -> Offset?, place: Modifier, figure: Dp,
) {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestDrag by rememberUpdatedState(drag)
    val latestOff by rememberUpdatedState(offRow)
    RowToken(mv, picked, carried, Modifier.onGloballyPositioned { at[0] = it }
        .pointerInputDrag(m.id, { at[0] }, { PieceDrag({ latestDrag.onStart(m) }, { latestDrag.onMove(m, it) }, { latestDrag.onEnd(m) }, { latestDrag.onCancel(m) }) }, { latestOff }), onTap, place, figure)
}

private val CARD_SHAPE = RoundedCornerShape(4.dp)
private fun Modifier.card(picked: Boolean): Modifier = clip(CARD_SHAPE).background(if (picked) P.moss.copy(alpha = 0.25f) else P.bg.copy(alpha = 0.5f), CARD_SHAPE).border(1.dp, if (picked) P.moss else P.hair, CARD_SHAPE)

/** One model of the panel: picture, name and its number. */
@Composable
private fun RowToken(mv: tc.engine.play.ModelView, picked: Boolean, carried: Boolean, dragging: Modifier, onTap: () -> Unit, place: Modifier, figure: Dp, tag: Modifier = Modifier) {
    Box(place.alpha(if (carried) 0.35f else 1f).testTag("hud-deploy-token").semantics { selected = picked }, propagateMinConstraints = true) {
        CardFace(mv.name, "", false, Modifier.card(picked).then(tag).then(dragging).hand().clickable(onClick = onTap), badge = { TokenBadge(mv.glyph.toString(), mv.mine, 17.dp) }) { UnitFigure(mv.modelId, figure, look = mv.look) }
    }
}

/** SIM-25: the gun batteries still to deploy: a cannon and, in the corner, how many. */
@Composable
private fun GunToken(left: Int, picked: Boolean, carried: Boolean, onTap: () -> Unit, drag: PieceDrag?, offRow: (Offset) -> Offset?, place: Modifier, figure: Dp) {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestDrag by rememberUpdatedState(drag)
    val latestOff by rememberUpdatedState(offRow)
    CardFace(Tr.t("ui.builder.battery"), "", false, place.alpha(if (carried) 0.35f else 1f).card(picked).onGloballyPositioned { at[0] = it }
        .pointerInputDrag(GUN_TOKEN, { at[0] }, { latestDrag }, { latestOff }).hand().clickable(onClick = onTap).testTag("hud-deploy-gun"), badge = { TokenBadge("$left", true, 17.dp) }) {
        Canvas(Modifier.size(figure)) { gunBattery(Offset(size.width / 2, size.height / 2), size.width * 0.46f, true, false) }
    }
}

/**
 * SIM-25: a Grand Cannon gun battery seen from above, its base of radius [r] round [at]: a stone plinth with a bronze barrel pointing right ([right]: at
 * the enemy's edge) or left. [fired]: it was used this Turn, drawn darker.
 */
internal fun DrawScope.gunBattery(at: Offset, r: Float, right: Boolean, fired: Boolean) {
    val dim = if (fired) 0.55f else 1f
    fun col(c: Long) = Color(c).let { Color(it.red * dim, it.green * dim, it.blue * dim) }
    val d = if (right) 1f else -1f
    drawCircle(col(0xFF4A4238), r, at)
    drawCircle(col(0xFFC9A24B), r, at, style = Stroke(maxOf(1.5f, r * 0.07f)))
    for (w in listOf(-1f, 1f)) drawLine(col(0xFF2A1D14), Offset(at.x - r * 0.45f, at.y + w * r * 0.38f), Offset(at.x + r * 0.35f, at.y + w * r * 0.38f), r * 0.2f, StrokeCap.Round)
    drawLine(col(0xFF8A5A2B), Offset(at.x - d * r * 0.6f, at.y), Offset(at.x + d * r * 0.85f, at.y), r * 0.42f, StrokeCap.Butt)
    drawLine(col(0xFFD9A55A), Offset(at.x - d * r * 0.55f, at.y - r * 0.08f), Offset(at.x + d * r * 0.8f, at.y - r * 0.08f), r * 0.1f, StrokeCap.Butt)
    drawLine(col(0xFFC9A24B), Offset(at.x + d * r * 0.78f, at.y), Offset(at.x + d * r * 0.95f, at.y), r * 0.54f, StrokeCap.Butt)
    drawCircle(col(0xFF8A5A2B), r * 0.16f, Offset(at.x - d * r * 0.72f, at.y))
}

/**
 * APP-96: a long press on a token picks the model up; the drag that follows reports the finger's window point (null over the row), and the
 * lift puts it down. The row's own scroll is a plain drag, so it still works.
 */
private fun Modifier.pointerInputDrag(key: Int, coords: () -> LayoutCoordinates?, drag: () -> PieceDrag?, offRow: () -> (Offset) -> Offset?): Modifier =
    pointerInput(key) {
        fun report(o: Offset) { coords()?.takeIf { it.isAttached }?.let { drag()?.onMove?.invoke(offRow()(it.localToWindow(o))) } }
        detectDragGesturesAfterLongPress(
            onDragStart = { o -> drag()?.onStart?.invoke(); report(o) },
            onDrag = { change, _ -> change.consume(); report(change.position) },
            onDragEnd = { drag()?.onEnd?.invoke() },
            onDragCancel = { drag()?.onCancel?.invoke() },
        )
    }

/** APP-96: the ✔ over a model placed during this deployment, a moss disc of radius [r] at [at]. Both table views draw it. */
internal fun DrawScope.placedMark(at: Offset, r: Float) {
    drawCircle(P.moss, r, at)
    drawCircle(P.bone, r, at, style = Stroke(r * 0.16f))
    val tick = Path().apply {
        moveTo(at.x - r * 0.45f, at.y + r * 0.02f)
        lineTo(at.x - r * 0.12f, at.y + r * 0.35f)
        lineTo(at.x + r * 0.48f, at.y - r * 0.32f)
    }
    drawPath(tick, P.bone, style = Stroke(r * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
