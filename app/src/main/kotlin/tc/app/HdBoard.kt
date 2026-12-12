package tc.app

import android.view.SurfaceView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import tc.engine.play.TableCamera
import tc.engine.play.TableSprites
import tc.engine.play.V3
import tc.engine.play.ViewState
import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The HD-2D map (spike): the Filament table (TableRenderer) with a thin Compose layer on top that draws the highlights at their projected places
 * and turns touches into cells. Drag pans, pinch zooms, the map buttons zoom, fit, focus and turn the view a quarter at a time.
 * Not yet here (later phases): animations, blast areas, the legend and the pips of markers on the models.
 */
@Composable
internal fun HdBoardPane(
    board: Board, view: ViewState, overlays: Map<Pos, Overlay>, attackable: Set<Int>, armedTarget: Int?, cam: CameraCtl,
    modifier: Modifier, onTap: (Pos) -> Unit, route: RouteDraw? = null,
) {
    val ctx = LocalContext.current
    // a failure in the 3D view shows its message on the map instead of closing the app (a crash inside Filament's native code still closes it)
    var failure by remember { mutableStateOf<String?>(null) }
    val made = remember { runCatching { TableRenderer(ctx) } }
    val renderer = made.getOrNull()
    if (renderer == null || failure != null) {
        val e = made.exceptionOrNull()
        Box(modifier.background(P.bg).padding(16.dp)) {
            Text("The 3D view could not start: " + (failure ?: "${e?.javaClass?.simpleName}: ${e?.message}") + "\nTap 2D to go back.", color = P.bone, fontSize = 13.sp)
        }
        if (e != null) android.util.Log.e("TC3D", "start-up failed", e)
        return
    }
    DisposableEffect(renderer) { onDispose { runCatching { renderer.destroy() } } }
    var tc by remember(board.width, board.height) { mutableStateOf(TableCamera(board.width, board.height)) }
    var fps by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(renderer) { while (true) { delay(500); fps = renderer.fps } }
    val standees = remember(board, view.models) {
        view.models.filter { it.alive && it.pos.x >= 0 && board.inBounds(it.pos) }.map { TableSprites.standee(it.id, board, it.pos, it.baseMm) }
    }
    // push what is shown to the 3D scene after every composition (each call is cheap when nothing changed)
    SideEffect {
        try {
            renderer.setBoard(board)
            renderer.setModels(view.models, view.activeId, board)
        } catch (e: Exception) {
            android.util.Log.e("TC3D", "update failed", e)
            failure = "${e.javaClass.simpleName}: ${e.message}"
        }
    }

    LaunchedEffect(cam.n) {
        tc = when (cam.cmd) {
            "in" -> tc.zoomedBy(1.35)
            "out" -> tc.zoomedBy(1 / 1.35)
            "fit" -> TableCamera(board.width, board.height, turn = tc.turn)
            "left", "right" -> tc.turned(if (cam.cmd == "left") -1 else 1)
            "focus" -> view.models.firstOrNull { it.id == view.activeId }?.let { a -> tc.centredOn(a.pos.x + 0.5, a.pos.y + 0.5).copy(zoom = 2.6) } ?: tc
            else -> tc
        }
        // swing round to the new quarter instead of jumping
        if (tc.spinDeg != 0.0) {
            val spin = Animatable(tc.spinDeg.toFloat())
            spin.animateTo(0f, tween(450, easing = FastOutSlowInEasing)) { tc = tc.copy(spinDeg = value.toDouble()) }
        }
    }

    Box(modifier.background(P.bg).clipToBounds()) {
        AndroidView(factory = { c -> SurfaceView(c).also { renderer.attach(it) } }, modifier = Modifier.fillMaxSize())
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(board) {
                    detectTapGestures { o ->
                        val w = size.width.toDouble(); val h = size.height.toDouble()
                        val hit = TableSprites.pick(tc, o.x.toDouble(), o.y.toDouble(), w, h, standees)
                        val cell = hit?.let { s -> Pos(Math.floor(s.foot.x).toInt(), Math.floor(s.foot.z).toInt()) } ?: tc.pick(o.x.toDouble(), o.y.toDouble(), w, h, board)
                        if (cell != null && board.inBounds(cell)) onTap(cell)
                    }
                }
                .pointerInput(board) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        tc = tc.panned(pan.x.toDouble(), pan.y.toDouble(), size.height.toDouble()).zoomedBy(zoom.toDouble())
                    }
                },
        ) {
            // the camera is read here, in the draw phase, so the 3D view and the highlights always use the same one: a drag or pinch changes it
            // without recomposing, so pushing it from composition left the table behind while the highlights moved
            val cam3 = tc
            runCatching { renderer.setCamera(cam3) }
            drawHdOverlay(cam3, board, view, overlays, attackable, armedTarget, route)
        }
        Text(
            "${fps.toInt()} fps", color = P.bone.copy(alpha = 0.7f), fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color(0x88000000)).padding(horizontal = 4.dp),
        )
    }
}

/** Highlights over the 3D table, drawn flat at their projected places: cells to move or deploy to, objectives, rings round models, route, sight line. */
private fun DrawScope.drawHdOverlay(
    tc: TableCamera, board: Board, view: ViewState, overlays: Map<Pos, Overlay>, attackable: Set<Int>, armedTarget: Int?, route: RouteDraw?,
) {
    val w = size.width.toDouble(); val h = size.height.toDouble()
    fun pt(x: Double, y: Double, z: Double): Offset? = tc.project(V3(x, y, z), w, h)?.let { Offset(it.x.toFloat(), it.y.toFloat()) }
    fun stand(p: Pos) = board.heightAt(p).toDouble()
    fun cell(p: Pos, lift: Double = 0.03, inset: Double = 0.06): Path? {
        val y = stand(p) + lift
        val a = pt(p.x + inset, y, p.y + inset) ?: return null; val b = pt(p.x + 1 - inset, y, p.y + inset) ?: return null
        val c = pt(p.x + 1 - inset, y, p.y + 1 - inset) ?: return null; val d = pt(p.x + inset, y, p.y + 1 - inset) ?: return null
        return Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
    }
    fun ring(p: Pos, r: Double, color: Color, width: Float, dash: PathEffect? = null) {
        val y = stand(p) + 0.03; val cx = p.x + 0.5; val cz = p.y + 0.5
        val path = Path()
        for (i in 0..32) {
            val a = 2 * PI * i / 32
            val q = pt(cx + r * cos(a), y, cz + r * sin(a)) ?: return
            if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
        }
        drawPath(path, color, style = Stroke(width, pathEffect = dash))
    }

    for ((p, o) in overlays) {
        val col = when (o) {
            Overlay.MOVE -> P.blue; Overlay.DASH -> P.amber; Overlay.RETREAT -> P.crimson
            Overlay.DEPLOY -> P.moss; Overlay.CANDIDATE -> P.gold; Overlay.PICKED -> P.gold
        }
        val path = cell(p) ?: continue
        drawPath(path, col.copy(alpha = if (o == Overlay.PICKED) 0.5f else 0.28f))
        drawPath(path, col.copy(alpha = 0.55f), style = Stroke(1.dp.toPx()))
    }
    for (o in view.objectives) cell(o, inset = 0.0)?.let { drawPath(it, P.gold, style = Stroke(2.5f.dp.toPx())) }

    for (m in view.models) {
        if (!m.alive || m.pos.x < 0) continue
        if (!m.mine && m.id in attackable) ring(m.pos, 0.5, Color(0xFFFF6B5E).copy(alpha = 0.8f), 1.5f.dp.toPx())
        if (m.id == view.activeId) ring(m.pos, 0.56, P.gold, 2.5f.dp.toPx())
        if (m.id == armedTarget) ring(m.pos, 0.62, Color(0xFFFF6B5E), 2.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(9f, 7f)))
    }

    // the line of sight at eye height, from the active model to the target
    val a = view.models.firstOrNull { it.id == view.activeId }; val t = view.models.firstOrNull { it.id == armedTarget }
    if (a != null && t != null && t.pos.x >= 0) {
        val eye = Board.EYE
        val p0 = pt(a.pos.x + 0.5, stand(a.pos) + eye, a.pos.y + 0.5); val p1 = pt(t.pos.x + 0.5, stand(t.pos) + eye, t.pos.y + 0.5)
        if (p0 != null && p1 != null) drawLine(P.gold.copy(alpha = 0.85f), p0, p1, 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }

    // a planned route, along the ground
    if (route != null) {
        val pts = (listOf(route.start) + route.cells).mapNotNull { p -> pt(p.x + 0.5, stand(p) + 0.08, p.y + 0.5) }
        for (i in 1 until pts.size) {
            val dice = i > route.split
            drawLine(if (dice) P.amber else P.gold, pts[i - 1], pts[i], 3.dp.toPx(), pathEffect = if (dice) PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null)
        }
    }
}
