package tc.app

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
 * APP-96: in the tactical HUD, the models still to deploy as a row along the bottom instead of the prompt sheet's list. Each token shows the
 * model's picture, name and base size, its number in the bottom left corner (APP-251). A tap on a token picks it (its own zone turns
 * green, and a tap on a green cell places it, as before); a long press picks it up and a drag carries it onto the table ([drag]). The line above
 * the tokens says what to do, or why the last placement was refused ([note]). The "Auto" card ([AutoCard]) ends the row ([onRest]) and stands
 * outside the scrolling list, so it always shows.
 * APP-184: [column] (landscape): a scrolling column at the left, two tokens side by side, with the "Auto" card under it, at the right.
 * [dragging]: the token being carried, drawn faded in the row. SIM-25: your gun batteries have one token at the end, with how many are left ([onPickGun], [gunDrag]).
 */
@Composable
internal fun HudDeployRow(
    prompt: Prompt.Deploy, view: ViewState, picked: ModelState?, note: String, dragging: Int?,
    onPick: (ModelState) -> Unit, onRest: () -> Unit, drag: RowDrag, modifier: Modifier = Modifier,
    onPickGun: () -> Unit = {}, gunDrag: PieceDrag? = null, column: Boolean = false,
) {
    val rowAt = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val title = if (prompt.redeploy) Tr.t("ui.game.deploy.redeploy", "rule" to ruleName("Rapid Redeployment").uppercase()) else listOfNotNull(deployLimit(prompt), Tr.t("ui.game.deploy.drag")).joinToString(" · ")
    RowFrame(title, note, column, modifier.onGloballyPositioned { rowAt[0] = it }) {
        // over the row itself the finger offers no cell
        val offRow: (Offset) -> Offset? = { w ->
            val r = rowAt[0]?.takeIf { it.isAttached }
            val local = r?.windowToLocal(w)
            if (r != null && local != null && local.x in 0f..r.size.width.toFloat() && local.y in 0f..r.size.height.toFloat()) null else w
        }
        val auto: @Composable () -> Unit = {
            if (prompt.redeploy) AutoCard("✓", Tr.t("ui.hud.deploy.keep"), "hud-deploy-rest", onRest) else AutoCard("⚡", Tr.t("ui.hud.deploy.auto"), "hud-deploy-rest", onRest)
        }
        if (column) {
            // the ids of the tokens, the gun batteries' last
            val tokens = prompt.remaining.filter { view.model(it.id) != null }.map { it.id } + (if (prompt.batteries > 0) listOf(GUN_TOKEN) else emptyList())
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (pair in tokens.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (id in pair) key(id) {
                        if (id == GUN_TOKEN) GunToken(prompt.batteries, picked == null, dragging == GUN_TOKEN, onPickGun, gunDrag, offRow)
                        else {
                            val m = prompt.remaining.first { it.id == id }
                            DeployToken(view.model(id)!!, m, m == picked, dragging == id, { onPick(m) }, drag, offRow)
                        }
                    }
                }
            }
            // in the right cell of the two, at the end
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Spacer(Modifier.width(HudLayout.DEPLOY_TOKEN_W)); auto() }
        } else Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(prompt.remaining, key = { it.id }) { m ->
                    view.model(m.id)?.let { mv ->
                        DeployToken(mv, m, m == picked, dragging == m.id, { onPick(m) }, drag, offRow)
                    }
                }
                if (prompt.batteries > 0) item(key = "gun") { GunToken(prompt.batteries, picked == null, dragging == GUN_TOKEN, onPickGun, gunDrag, offRow) }
            }
            auto()
        }
    }
}

/** The row's panel: [note] (or [title]) over [content]; [column] as in [HudDeployRow]. */
@Composable
private fun RowFrame(title: String, note: String, column: Boolean, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.let { if (column) it else it.height(HudLayout.DEPLOY_ROW_H) }.clip(shape).background(P.iron.copy(alpha = 0.95f), shape).border(1.dp, P.gold, shape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(note.ifEmpty { title }, color = if (note.isNotEmpty()) P.crimson else P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            maxLines = if (column) 3 else 1, lineHeight = 12.sp, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().testTag("hud-deploy-note"))
        content()
    }
}

/**
 * APP-236: the deployment row's panel while you pick the model to activate: [models] are those that still can, [picked] the one previewed
 * (a tap on a token previews it, [onPick]) and "Activate" ends the row. The same [column] in landscape.
 */
@Composable
internal fun HudPickRow(
    models: List<tc.engine.play.ModelView>, picked: Int?, note: String, onPick: (Int) -> Unit, onActivate: () -> Unit,
    modifier: Modifier = Modifier, column: Boolean = false,
) {
    val at = models.indexOfFirst { it.id == picked }
    @Composable fun token(mv: tc.engine.play.ModelView) =
        RowToken(mv, mv.id == picked, false, Modifier, { onPick(mv.id) }, Modifier.testTag(if (mv.id == picked) "pick.unit.${mv.id}" else "pick.other.${mv.id}"))
    val go = Tr.t("ui.hud.activate")
    RowFrame(Tr.t("ui.game.pick.title"), note, column, modifier) {
        if (column) {
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (pair in models.chunked(2)) {
                    val seen = remember { BringIntoViewRequester() }
                    LaunchedEffect(picked) { if (pair.any { it.id == picked }) seen.bringIntoView() }
                    Row(Modifier.bringIntoViewRequester(seen), horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (mv in pair) key(mv.id) { token(mv) } }
                }
            }
            RowButton(go, "pick.activate", onActivate, Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val list = rememberLazyListState()
            // the previewed one is brought into the row, as when it is tapped on the table or stepped to with Tab
            LaunchedEffect(picked) {
                val info = list.layoutInfo
                if (at >= 0 && info.visibleItemsInfo.none { it.index == at && it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset }) list.animateScrollToItem(at)
            }
            LazyRow(Modifier.weight(1f), state = list, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(models, key = { it.id }) { token(it) }
            }
            RowButton(go, "pick.activate", onActivate, Modifier.width(HudLayout.DEPLOY_REST_W))
        }
    }
}

/** APP-251: the deployment panel's last card, of a model card's size and frame: [icon] where the figure is, [text] where the name is. */
@Composable
private fun AutoCard(icon: String, text: String, tag: String, onTap: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        Modifier.width(HudLayout.DEPLOY_TOKEN_W).testTag(tag).clip(shape).background(P.bg.copy(alpha = 0.5f), shape).border(1.dp, P.hair, shape)
            .clickable(onClick = onTap).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(HudLayout.DEPLOY_FIGURE), contentAlignment = Alignment.Center) { Text(icon, color = P.brass, fontSize = 24.sp) }
        Text(text, color = P.brass, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
        Spacer(Modifier.height(HudLayout.DEPLOY_LAST_LINE))
    }
}

/**
 * APP-251: a card's last line: [text] in the middle and the model's number (or how many are left) in the bottom left corner, clear of the
 * picture and of the name.
 */
@Composable
private fun CardFoot(badge: String, mine: Boolean, text: String) {
    Box(Modifier.fillMaxWidth().height(HudLayout.DEPLOY_LAST_LINE).padding(start = 2.dp)) {
        Box(Modifier.align(Alignment.CenterStart).testTag("hud-deploy-number")) { TokenBadge(badge, mine, HudLayout.DEPLOY_LAST_LINE) }
        Text(text, color = P.ash, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, modifier = Modifier.align(Alignment.Center))
    }
}

/** The button that ends the picking row: its words in full, on two lines where one is too short (Spanish, the portrait row). */
@Composable
private fun RowButton(text: String, tag: String, onTap: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(modifier.testTag(tag).height(48.dp).clip(shape).border(1.dp, P.brass, shape).clickable(onClick = onTap).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        FitText(text.uppercase(), maxSp = 13.sp, minSp = 9.sp, maxLines = 2, color = P.brass, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

/** APP-96: one model to deploy. */
@Composable
private fun DeployToken(
    mv: tc.engine.play.ModelView, m: ModelState, picked: Boolean, carried: Boolean, onTap: () -> Unit, drag: RowDrag,
    offRow: (Offset) -> Offset?,
) {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestDrag by rememberUpdatedState(drag)
    val latestOff by rememberUpdatedState(offRow)
    RowToken(mv, picked, carried, Modifier.onGloballyPositioned { at[0] = it }
        .pointerInputDrag(m.id, { at[0] }, { PieceDrag({ latestDrag.onStart(m) }, { latestDrag.onMove(m, it) }, { latestDrag.onEnd(m) }, { latestDrag.onCancel(m) }) }, { latestOff }), onTap)
}

/** One model of a row: picture, name, base size and its number. */
@Composable
private fun RowToken(mv: tc.engine.play.ModelView, picked: Boolean, carried: Boolean, dragging: Modifier, onTap: () -> Unit, tag: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(Modifier.width(HudLayout.DEPLOY_TOKEN_W).alpha(if (carried) 0.35f else 1f).testTag("hud-deploy-token")) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(if (picked) P.moss.copy(alpha = 0.25f) else P.bg.copy(alpha = 0.5f), shape)
                .border(1.dp, if (picked) P.moss else P.hair, shape)
                .then(tag).then(dragging)
                .clickable(onClick = onTap).padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(HudLayout.DEPLOY_FIGURE), contentAlignment = Alignment.Center) { UnitFigure(mv.modelId, HudLayout.DEPLOY_FIGURE, look = mv.look) }
            Text(mv.name, color = P.bone, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
            CardFoot(mv.glyph.toString(), mv.mine, "${mv.baseMm} mm")
        }
    }
}

/** SIM-25: the gun batteries still to deploy: a cannon, the base size and, in the corner, how many. */
@Composable
private fun GunToken(left: Int, picked: Boolean, carried: Boolean, onTap: () -> Unit, drag: PieceDrag?, offRow: (Offset) -> Offset?) {
    val shape = RoundedCornerShape(4.dp)
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestDrag by rememberUpdatedState(drag)
    val latestOff by rememberUpdatedState(offRow)
    Column(
        Modifier.width(HudLayout.DEPLOY_TOKEN_W).alpha(if (carried) 0.35f else 1f).clip(shape).background(if (picked) P.moss.copy(alpha = 0.25f) else P.bg.copy(alpha = 0.5f), shape)
            .border(1.dp, if (picked) P.moss else P.hair, shape).onGloballyPositioned { at[0] = it }
            .pointerInputDrag(GUN_TOKEN, { at[0] }, { latestDrag }, { latestOff }).clickable(onClick = onTap).padding(vertical = 2.dp).testTag("hud-deploy-gun"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(HudLayout.DEPLOY_FIGURE)) { gunBattery(Offset(size.width / 2, size.height / 2), size.width * 0.46f, true, false) }
        Text(Tr.t("ui.builder.battery"), color = P.bone, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
        CardFoot("$left", true, "${tc.engine.sim.BATTERY_MM} mm")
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
