package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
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

/**
 * APP-96: in the tactical HUD, the models still to deploy as a row along the bottom instead of the prompt sheet's list. Each token shows the
 * model's picture, name and base size, with ⓘ under it for its status panel ([onInfo], APP-83). A tap on a token picks it (its own zone turns
 * green, and a tap on a green cell places it, as before); a long press picks it up and a drag carries it onto the table ([drag]). The line above
 * the tokens says what to do, or why the last placement was refused ([note]). "Deploy the rest" ends the row ([onRest]).
 * [dragging]: the token being carried, drawn faded in the row.
 */
@Composable
internal fun HudDeployRow(
    prompt: Prompt.Deploy, view: ViewState, picked: ModelState?, note: String, dragging: Int?,
    onPick: (ModelState) -> Unit, onInfo: (Int) -> Unit, onRest: () -> Unit, drag: RowDrag, modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(6.dp)
    val rowAt = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Column(
        modifier.height(HudLayout.DEPLOY_ROW_H).clip(shape).background(P.iron.copy(alpha = 0.95f), shape).border(1.dp, P.gold, shape)
            .onGloballyPositioned { rowAt[0] = it }.padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val title = if (prompt.redeploy) Tr.t("ui.game.deploy.redeploy", "rule" to ruleName("Rapid Redeployment").uppercase()) else Tr.t("ui.game.deploy.drag")
        Text(note.ifEmpty { title }, color = if (note.isNotEmpty()) P.crimson else P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().testTag("hud-deploy-note"))
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(prompt.remaining, key = { it.id }) { m ->
                    view.model(m.id)?.let { mv ->
                        DeployToken(mv, m, m == picked, dragging == m.id, { onPick(m) }, { onInfo(m.id) }, drag) { w ->
                            // over the row itself the finger offers no cell
                            val r = rowAt[0]?.takeIf { it.isAttached }
                            val local = r?.windowToLocal(w)
                            if (r != null && local != null && local.x in 0f..r.size.width.toFloat() && local.y in 0f..r.size.height.toFloat()) null else w
                        }
                    }
                }
            }
            TacticalButton(if (prompt.redeploy) Tr.t("ui.game.keepRest") else Tr.t("ui.game.deployRest"), onRest, Modifier.width(HudLayout.DEPLOY_REST_W).testTag("hud-deploy-rest"), filled = false)
        }
    }
}

/** APP-96: one model of the row: picture (its token when it has no sprite sheet), name, base size, and ⓘ under it. */
@Composable
private fun DeployToken(
    mv: tc.engine.play.ModelView, m: ModelState, picked: Boolean, carried: Boolean, onTap: () -> Unit, onInfo: () -> Unit, drag: RowDrag,
    offRow: (Offset) -> Offset?,
) {
    val shape = RoundedCornerShape(4.dp)
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestDrag by rememberUpdatedState(drag)
    val latestOff by rememberUpdatedState(offRow)
    Column(Modifier.width(HudLayout.DEPLOY_TOKEN_W).alpha(if (carried) 0.35f else 1f).testTag("hud-deploy-token"), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(if (picked) P.moss.copy(alpha = 0.25f) else P.bg.copy(alpha = 0.5f), shape)
                .border(1.dp, if (picked) P.moss else P.hair, shape)
                .onGloballyPositioned { at[0] = it }
                .pointerInputDrag(m, { at[0] }, { latestDrag }, { latestOff })
                .clickable(onClick = onTap).padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(HudLayout.DEPLOY_FIGURE), contentAlignment = Alignment.Center) {
                TokenBadge(mv.glyph.toString(), mv.mine, 26.dp)
                UnitFigure(mv.modelId, HudLayout.DEPLOY_FIGURE, look = mv.look)
            }
            Text(mv.name, color = P.bone, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
            Text("${mv.baseMm} mm", color = P.ash, fontSize = 9.sp, maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(20.dp).clip(shape).background(P.iron, shape).border(1.dp, P.hair, shape).clickable(onClick = onInfo).testTag("hud-deploy-info"),
            contentAlignment = Alignment.Center) { Text("ⓘ", color = P.brass, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

/**
 * APP-96: a long press on a token picks the model up; the drag that follows reports the finger's window point (null over the row), and the
 * lift puts it down. The row's own scroll is a plain drag, so it still works.
 */
private fun Modifier.pointerInputDrag(m: ModelState, coords: () -> LayoutCoordinates?, drag: () -> RowDrag, offRow: () -> (Offset) -> Offset?): Modifier =
    pointerInput(m.id) {
        fun report(o: Offset) { coords()?.takeIf { it.isAttached }?.let { drag().onMove(m, offRow()(it.localToWindow(o))) } }
        detectDragGesturesAfterLongPress(
            onDragStart = { o -> drag().onStart(m); report(o) },
            onDrag = { change, _ -> change.consume(); report(change.position) },
            onDragEnd = { drag().onEnd(m) },
            onDragCancel = { drag().onCancel(m) },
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
