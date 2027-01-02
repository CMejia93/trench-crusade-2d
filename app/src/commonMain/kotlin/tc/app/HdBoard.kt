package tc.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import tc.engine.i18n.Tr
import tc.engine.play.TableCamera
import tc.engine.play.CameraDirector
import tc.engine.play.Projectiles
import tc.engine.play.SeenParts
import tc.engine.play.FxPose
import tc.engine.play.FxTiming
import tc.engine.sim.BlastShape
import tc.engine.sim.Status
import tc.engine.play.Shot
import tc.engine.play.Fx
import tc.engine.play.HeightCut
import tc.engine.sim.Motion
import tc.engine.play.EffectPops
import tc.engine.play.TableSprites
import tc.engine.play.V3
import tc.engine.play.ViewState
import tc.engine.play.ViewInsets
import tc.engine.play.ModelView
import tc.engine.sim.Board
import tc.engine.sim.GAS_REACH
import tc.engine.sim.Geometry
import tc.engine.sim.MARKER_MM
import tc.engine.sim.Pos
import tc.engine.sim.SceneMarkerKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** APP-194: the 3D camera going along with the unit of [fx]; [start]: the view standing on it as it sets off; [done]: true once it has arrived, false when something else took the camera. */
private class Ride(val fx: Fx, val start: TableCamera, var zoom: Double) { /** APP-288: the camera has eased onto it. */ var there = false; val done = kotlinx.coroutines.CompletableDeferred<Boolean>() }

/**
 * APP-237: the 3D camera locked on the model [id], which stands at ([x], [z]) inches, inside the HUD's [bands]: it gets there from [from] as [k] goes to 1,
 * at [zoom], which the fingers change meanwhile.
 */
private class HdHold(val id: Int, val x: Double, val z: Double, val bands: ViewInsets, var from: TableCamera, var zoom: Double) { var k = 0.0 }

/**
 * The HD-2D map (spike): the Filament table (TableRenderer) with a thin Compose layer on top that draws the highlights at their projected places
 * and turns touches into cells. Drag pans, pinch zooms, the map buttons zoom, fit, focus and turn the view; a tap on the middle of a side edge turns it 22.5° (APP-97). The camera glides to follow
 * actions, frame an aim, a previewed unit and the active model's reach, with the 2D map's rules ([CameraDirector], APP-32); a drag or
 * pinch stops a glide. Not yet here (later phases): animations, blast areas, the legend and the pips of markers on the models.
 */
@Composable
internal fun HdBoardPane(
    board: Board, view: ViewState, overlays: Map<Pos, Overlay>, attackable: Set<Int>, armedTarget: Int?, cam: CameraCtl,
    modifier: Modifier, onTap: (Pos, Int?, Offset) -> Unit, route: RouteDraw? = null,
    /** APP-119: the mouse rests over a cell (and maybe a model); all null when it leaves the table. */
    onHover: (Pos?, Int?, Offset) -> Unit = { _, _, _ -> },
    /** Dragging the active model's ghost base (null: no drag). */
    drag: DragCtl? = null,
    /** Cover markers by model id (APP-23): true 🛡 in cover from the threat, false 👁 seen in the open. */
    cover: Map<Int, Boolean> = emptyMap(),
    /** The action playing and when it started (APP-18): the camera follows it (APP-32). */
    fx: Fx? = null, fxStart: Long? = null,
    /** The unit being previewed and what to frame with it (APP-32). */
    previewId: Int? = null, previewFocus: List<Pos>? = null,
    /** APP-13 phase 4: the Eye view from the active model's eyes (null: the table camera), turned by a drag; a tap aims at the cell under it. */
    eye: tc.engine.play.EyeCamera? = null, onEyeTurn: (tc.engine.play.EyeCamera) -> Unit = {}, onEyeAim: (Pos) -> Unit = {}, eyeAimed: Pos? = null, eyeRange: Int? = null,
    /** APP-102: choosing a Shoot ACTION's target in the Eye view: the models it can take (null: none to pick), and a tap on an enemy's picture.
     *  APP-166: with [eyeGround] (a point is aimed), a tap that picks no picture aims at the ground instead. */
    eyeTargets: Set<Int>? = null, onEyeTarget: (Int) -> Unit = {}, eyeGround: Boolean = false,
    /** APP-203: what is under the Eye view's crosshair (null: a wall, smoke or the sky). */
    eyeSight: tc.engine.play.EyeCamera.Aim? = null,
    /** APP-271: whose eyes [eye] are; [eyeLook]: it only looks, so a tap centres the view and picks nothing. [eyePlate]: what the plate says, [eyePoints] the body points to mark on the model under
     *  the crosshair, [eyeFloor] how low the plate may reach, in dp. */
    eyeOf: Int? = view.activeId, eyeLook: Boolean = false, eyePlate: (tc.engine.play.SeenParts?, tc.engine.play.FigureAt.Under?) -> List<PlateLine> = { _, _ -> emptyList() }, eyeOn: tc.engine.play.Reading.Model? = null, eyeFloor: () -> Float? = { null },
    /** APP-95: you are placing your models: the first time, the view starts from behind your Deployment Zone, which is on the table's left when [ownLeft]. */
    deploying: Boolean = false, ownLeft: () -> Boolean = { true },
    /** APP-13 phase 5: a shot at a point to follow with the camera (null: none); [onFlightDone] when it has landed or was skipped. */
    flight: tc.engine.sim.ShotFlight? = null, onFlightDone: () -> Unit = {},
    /** APP-285: the player ended the follow with a tap: what is left of the action plays at normal speed. */
    onFollowSkip: () -> Unit = {},
    /** APP-99: the [fx] is a long shot the camera follows: first close on the shooter, then along with the projectile. */
    followFx: Boolean = false,
    /** APP-49: the bands the HUD covers; framings keep the models in the rest of the view. */
    insets: tc.engine.play.ViewInsets = tc.engine.play.ViewInsets.NONE,
    /** APP-141: the bands of the HUD pieces that show now, read when an action starts or a target is picked. */
    insetsNow: () -> tc.engine.play.ViewInsets = { insets },
    /** APP-284: what the panels cover of its edges now: a tap on the edge of the table between them turns it. [corner]: the upper left of what they leave free. */
    over: tc.engine.play.ViewInsets = tc.engine.play.ViewInsets.NONE, corner: Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> = 6.dp to 46.dp,
    /** APP-49: where models stand on screen, for the roll strip's placement. */
    focus: FocusCtl? = null,
    /** APP-53: a long press on a model or cell opens a model sheet. */
    onLong: (Pos, Int?) -> Unit = { _, _ -> },
    /** APP-50: the cell a point ACTION aims at (null: none); with the action playing, the aim and the preview it says what terrain turns see-through. */
    aimedCell: Pos? = null,
    /** APP-43: the status effect pops to play over the models. */
    pops: EffectPops? = null,
    /** APP-127: the models whose base disc is filled in their side's colour (they can still activate), drawn in the 3D scene. */
    filled: Set<Int> = emptySet(),
    /** MOVE-14: the range of the active model, and the path of ghosts being laid. */
    range: RangeDraw? = null, path: PathDraw? = null,
    /** APP-252: the ghost of the model a place is being chosen for. */
    place: PlaceDraw? = null,
    /** APP-292: where the dragged ghost base of a Retreat touches a base or terrain. */
    touching: List<tc.engine.sim.Pt> = emptyList(),
    /** APP-96: the models that show a ✔ over them (placed in this deployment). */
    marks: Set<Int> = emptySet(),
    /** APP-169: the aura rings to draw on the ground (empty: none). */
    auras: List<AuraRing> = emptyList(),
    /** APP-246: how much of the terrain shows ([HeightCut]); [onSlice]: a tap where it is cut, true when that is all the tap does. */
    cut: HeightCut = HeightCut.NONE, onSlice: (Pos) -> Boolean = { false },
    /** APP-168: the BLAST being aimed (null: none): its ball, cut by terrain, and the marks on the models it would hit. */
    blast: AreaDraw? = null,
    /** APP-182: a target is being chosen (null: no): what to frame, who is seen, and whose status is hidden. */
    targets: TargetMarks? = null,
    /** APP-237: the model the camera stays on (null: none); a drag does not pan then, and a zoom or a turn keeps the model in the middle. */
    lock: Int? = null,
    /** APP-240: told when the table shows, or its message that it cannot. */
    onReady: () -> Unit = {},
    /** APP-262: told when the table that showed is gone (Android, back from another app); [onReady] comes again once it is back. */
    onLost: () -> Unit = {},
) {
    val latestOver by androidx.compose.runtime.rememberUpdatedState(over)
    val latestPath by androidx.compose.runtime.rememberUpdatedState(path)
    val popNow = rememberPopClock(pops)
    val latestDrag by androidx.compose.runtime.rememberUpdatedState(drag)
    val latestView by androidx.compose.runtime.rememberUpdatedState(view)
    val latestLong by androidx.compose.runtime.rememberUpdatedState(onLong)
    val openedAt = remember { uptimeMillis() }
    val gpu = rememberGpu()
    if (gpu == null) { Box(modifier.background(P.bg)); return }
    val sheets = rememberSheets()
    // a failure in the 3D view shows its message on the map instead of closing the app (a crash inside Filament's native code still closes it)
    var failure by remember { mutableStateOf<String?>(null) }
    val made = remember(gpu) { gpu.mapCatching { g -> try { timedPart("setup") { TableRenderer(g, sheets) } } catch (e: Throwable) { runCatching { g.stop(); g.close() }; throw e } } }
    val renderer = made.getOrNull()
    val ready by androidx.compose.runtime.rememberUpdatedState(onReady)
    val gone by androidx.compose.runtime.rememberUpdatedState(onLost)
    if (renderer == null || failure != null) {
        LaunchedEffect(Unit) { ready() }
        val e = made.exceptionOrNull()
        Box(modifier.background(P.bg).padding(16.dp)) {
            Text(Tr.t("ui.map.no3d", "why" to (failure ?: "${e?.let { it::class.simpleName }}: ${e?.message}")), color = P.bone, fontSize = 13.sp)
        }
        if (e != null) log3d("start-up failed", e)
        return
    }
    DisposableEffect(renderer) {
        var first = !gpu.getOrThrow().pieces
        renderer.onOpen = {
            if (first) { first = false; log3d("first picture after ${uptimeMillis() - openedAt} ms") }   // APP-262
            OpenClock.shown(uptimeMillis()); ready()
        }
        renderer.onLost = { gone() }
        renderer.onFail = { failure = "${it::class.simpleName}: ${it.message}" }
        onDispose { runCatching { renderer.destroy() } }
    }
    // APP-240: on a page with one thread the pane comes some frames after its renderer, once the graphics card has caught up
    var laid by remember(renderer) { mutableStateOf(!gpu.getOrThrow().pieces) }
    if (!laid) { LaunchedEffect(renderer) { do androidx.compose.runtime.withFrameNanos {} while (!gpu.getOrThrow().caughtUp); laid = true }; return }
    // APP-206: nothing is drawn while the app is not on screen
    WhileShown(renderer::setShown)
    val heat = rememberHeat()
    // a very hot phone draws this match's table cheaper from here on
    val device = rememberDevice()
    LaunchedEffect(heat.value) { if (HeatGuard.report(heat.value)) device.toast(Tr.t("ui.map.hot"), long = true) }
    val saver = HeatGuard.saving
    val slow = Holder.slowMatch   // APP-120: on the web, a slow graphics card
    DisposableEffect(renderer) { renderer.onSlow = { Holder.slowMatch = SpeedGuard.next(Holder.slowMatch) }; onDispose { renderer.onSlow = {} } }
    // APP-30 A2: how far the action playing has got (0..1), driving the 2D effects drawn onto the table in 3D
    val clock = remember { FxClock() }
    LaunchedEffect(fx?.id, fx?.slowMs, fxStart) { fx?.let { clock.play(it, fxStart) } }   // APP-73: a tap that lands the dice moves the start
    // APP-13 phase 5: follow the shot from the shooter's eyes to where it came down (or towards the aimed point on a plain miss)
    var following by remember { mutableStateOf(false) }
    val latestDone by androidx.compose.runtime.rememberUpdatedState(onFlightDone)
    val latestStart by androidx.compose.runtime.rememberUpdatedState(fxStart)
    LaunchedEffect(flight?.id) {
        val f = flight ?: return@LaunchedEffect
        // APP-93: the shot is fired once its dice are done (a tap can bring that forward)
        val wait = fx?.waitMs ?: 0
        if (wait > 0) waitUntil { (latestStart ?: 0L) + wait }
        val sh = view.models.firstOrNull { it.id == f.shooter } ?: run { latestDone(); return@LaunchedEffect }
        fun ground(p: Pos) = V3(p.x + 0.5, tc.engine.play.TableMeshes.drawnTop(board, p), p.y + 0.5)
        val from = V3(sh.atX.toDouble(), board.standHeight(sh.pos, sh.baseMm, sh.heightMm) + sh.lift + Geometry.eyeHeight(sh.baseMm, sh.heightMm), sh.atY.toDouble())
        val to = ground(f.landing ?: f.aimed)
        val path = tc.engine.play.ShotPath.path(board, from, to, f.arcing, if (f.scattered) ground(f.aimed) else null)
        renderer.onFollowEnd = { postToUi { following = false; latestDone() } }
        // timed to land with the shell of the attack now playing
        val el = fxStart?.let { (uptimeMillis() - (latestStart ?: it)).toInt() - wait } ?: 0
        // APP-285: slowed, that is when its slow part is over
        val land = fx?.takeIf { it.slowMs > 0 }?.let { it.realAt(wait + it.slowMs) - wait }
        renderer.followShot(path, if (land != null) maxOf(Projectiles.FOLLOW_MIN_MS, land - el) else Projectiles.followMs(f, fx?.motion, view, board, fx?.actMs ?: 0, fx?.id ?: 0, el), board)
        following = true
    }
    var tc by remember(board.width, board.height) { mutableStateOf(TableCamera(board.width, board.height)) }
    val standees = remember(board, view.models) {
        view.models.filter { it.alive && it.pos.x >= 0 && board.inBounds(it.pos) }.map { TableSprites.standee(board, it) }
    }
    val latestInsets by androidx.compose.runtime.rememberUpdatedState(insetsNow)
    val latestStandees by androidx.compose.runtime.rememberUpdatedState(standees)
    val latestCut by androidx.compose.runtime.rememberUpdatedState(cut)
    val latestSlice by androidx.compose.runtime.rememberUpdatedState(onSlice)
    val latestTap by androidx.compose.runtime.rememberUpdatedState(onTap)
    val latestHover by androidx.compose.runtime.rememberUpdatedState(onHover)
    val hovered = remember(board) { arrayOfNulls<Pair<Pos, Int?>>(1) }   // APP-119: told only when it changes
    val blastShape = remember(board, blast?.blast) { blast?.blast?.let { BlastShape.of(board, it) } }   // APP-168
    // APP-204: the low cover the model looks over is not drawn while its Eye view is open, nor (APP-250) the target's that would hide it; turning and zooming change nothing here
    val leftOut = remember(board, eye?.eye, eye?.base, eye?.feet, eye?.over, standees, eyeOf) { eye?.leftOut(board, standees.filter { it.id != eyeOf }).orEmpty() }
    // APP-242: read here, not in the effect, so that a colour picked in Options shows at once
    val ringKey = listOf(view.objectives, view.objectiveOwners, view.sectionOwners, SideColors.mine, SideColors.theirs)
    val rings = remember(board, ringKey) {
        scoreAreas(board, view.objectives, view.objectiveOwners, view.sectionOwners).map { a -> ownerColour(a.owner).let { TableRenderer.ObjectiveRing(a.area, it.red, it.green, it.blue, a.owner >= 0) } }
    }
    // APP-292: the see-through figure where a Charge would end
    val routeGhost = remember(route?.ghost, route?.model, board) {
        route?.ghost?.let { g -> route.model?.let { m -> TableSprites.standee(PathDraw.GHOST_ID, board, g.x / 100.0, g.y / 100.0, m.baseMm, m.heightMm, g.up) } }
    }
    // push what is shown to the 3D scene after every composition (each call is cheap when nothing changed)
    sheets.arrived   // APP-120: read here, so that art that comes later is put up
    SideEffect {
        try {
            renderer.setSaver(saver || slow > 0); renderer.setBloom(slow < 2)
            renderer.setCut(cut)
            renderer.setBoard(board, view.batteries.filter { it.fired }.flatMapTo(HashSet()) { it.cells }, leftOut, eye?.lines)
            renderer.setHaze(view.smoke, board)
            renderer.setGas(gasClouds(view).map { it.x.toDouble() to it.y.toDouble() }, board)   // SCENARIOS-28
            renderer.setHighlights(overlays, hdMarks(overlays), board)
            renderer.setObjectives(ringKey, rings, board)
            renderer.setBaseDiscs(baseDiscs(view, filled), board)
            renderer.setMotion(fx, fxStart, view, board)
            renderer.setModels(view.models, view.activeId, board)
            if (place != null) renderer.setGhosts(place.model.id, listOf(place.standee), if (place.lost) 0 else Int.MAX_VALUE, place.model)
            else if (path == null && routeGhost != null) renderer.setGhosts(route?.model?.id, listOf(routeGhost), Int.MAX_VALUE)
            else renderer.setGhosts(path?.model?.id, path?.standees.orEmpty(), if (path == null || path.path.held != null) Int.MAX_VALUE else path.path.good)
            renderer.setRanges(range?.areas to path?.path?.ring, hdRanges(range, path), board)
            renderer.setBlast(blastShape, SideColors.side(view.models.firstOrNull { it.id == view.activeId }?.mine ?: true).let { floatArrayOf(it.red, it.green, it.blue) }, board)
            renderer.setFocus(armedTarget, aimedCell, previewId, Settings.seeThrough != 0)
        } catch (e: Throwable) {
            log3d("update failed", e)
            failure = "${e::class.simpleName}: ${e.message}"
        }
    }

    // The camera glides (APP-32): centre and zoom move together from where they are (zoom in log space, so it feels even); a new glide replaces
    // the old one, a drag or pinch stops it, and the turn animation runs alongside untouched.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var glideJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // the view swings round to its new step instead of jumping (22.5° steps, APP-97); a later turn carries on from where the view is
    var swingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // APP-237: the model the camera is locked on
    val hold = remember { arrayOfNulls<HdHold>(1) }
    val opening = remember { booleanArrayOf(lock != null) }   // a pane that appears with a lock (the 2D/3D switch) starts on the model
    var paneW by remember { mutableFloatStateOf(0f) }; var paneH by remember { mutableFloatStateOf(0f) }
    // APP-194: the unit the camera goes along with (null: none), and the action during which the player took the camera
    val ride = remember { arrayOfNulls<Ride>(1) }
    val taken = remember { arrayOfNulls<Fx>(1) }
    /** [c] moved so that the model the camera is locked on stays where it is on the screen, whatever [c]'s turn (APP-237); a ride moves the camera itself. */
    fun stay(c: TableCamera): TableCamera {
        val h = hold[0]?.takeIf { ride[0] == null && paneW > 0f && paneH > 0f } ?: return c
        val to = h.from.copy(turn = c.turn, spinDeg = c.spinDeg).following(h.x, h.z, h.zoom, h.k, paneW.toDouble(), paneH.toDouble(), h.bands)
        return c.copy(targetX = to.targetX, targetZ = to.targetZ, zoom = to.zoom)
    }
    fun swing(ms: Int) {
        swingJob?.cancel()
        if (tc.spinDeg == 0.0) return
        swingJob = scope.launch {
            val spin = Animatable(tc.spinDeg.toFloat())
            spin.animateTo(0f, tween(ms, easing = FastOutSlowInEasing)) { tc = stay(tc.copy(spinDeg = value.toDouble())) }
        }
    }
    // APP-49: where the running glide is heading (null when none), so the HUD places the roll strip against the resting framing
    val glideTo = remember { androidx.compose.runtime.mutableStateListOf<TableCamera?>(null) }
    fun endRide(arrived: Boolean) {
        val r = ride[0] ?: return
        ride[0] = null; renderer.onPlay = null
        if (glideTo[0] === r.start) glideTo[0] = null
        hold[0]?.let { it.from = tc; it.zoom = r.zoom; it.k = if (arrived) 1.0 else 0.0 }   // APP-237: locked where it is
        r.done.complete(arrived)
    }
    /** The player's hand on the camera wins over a glide (APP-32) and over following a unit, for the rest of its action (APP-194). */
    fun take() {
        focus?.hand()
        glideJob?.cancel()
        ride[0]?.let { taken[0] = it.fx }
        endRide(false)
    }
    /** APP-288: whether the two views show the same place as close: nothing to glide for. */
    fun near(a: TableCamera, b: TableCamera) = kotlin.math.abs(a.targetX - b.targetX) < 0.05 && kotlin.math.abs(a.targetZ - b.targetZ) < 0.05 && kotlin.math.abs(a.zoom / b.zoom - 1) < 0.01
    /**
     * APP-194: from now on the camera stands on the unit of [f], at this zoom unless that is too close to see the ground round it. It is moved from the
     * renderer's own frames, by the clock its figures play on, which also goes on when the screen has already dropped [f] for your next choice (APP-39).
     */
    fun follow(f: Fx, late: Boolean, bands: ViewInsets) {
        glideJob?.cancel(); glideTo[0] = null
        val w = paneW.toDouble(); val h = paneH.toDouble()
        val v = latestView; val from = tc
        // APP-237: a camera that shows the whole field comes closer
        val near = hold[0]?.zoom ?: if (from.zoom >= CameraDirector.LOCK_ZOOM) from.zoom else TableCamera.MAX_ZOOM
        val zoom = from.copy(zoom = near).followZoom(w, h, bands)
        val way = (f.motion as Motion.Travel).path
        val began = uptimeMillis()
        fun stand(t: Float, k: Double, turned: TableCamera, at: Double): TableCamera? = CameraDirector.followed(f, v, t, board)?.let { (x, z) ->
            val c = from.copy(turn = turned.turn, spinDeg = turned.spinDeg).following(x.toDouble(), z.toDouble(), at, k, w, h, bands)
            turned.copy(targetX = c.targetX, targetZ = c.targetZ, zoom = c.zoom)
        }
        val r = Ride(f, stand(0f, 1.0, from, zoom) ?: return, zoom)
        glideTo[0] = r.start; ride[0] = r
        r.there = near(from, r.start)
        renderer.onPlay = step@{ id, t ->
            if (id != null && id != f.id) return@step      // a newer action, whose own framing is about to start
            // stopped short and taken back (an Undo): the camera stays where it is
            if (id == null && latestView.models.firstOrNull { it.id == f.motion.actor }?.pos != way.last()) { endRide(true); return@step }
            val k = if (late) 1.0 else CameraDirector.followEase(uptimeMillis() - began)
            stand(t, k, tc, r.zoom)?.let { tc = it; renderer.aim(it) }
            if (k >= 1.0) r.there = true
            if (t >= 1f && k >= 1.0) endRide(true)
        }
    }
    /** APP-237: the camera goes to the model of [h] in [ms] and stays locked on it; it keeps the turn, which may change on the way. */
    fun settle(h: HdHold, ms: Int) {
        endRide(false)
        glideJob?.cancel()
        hold[0] = h; h.k = 0.0
        if (ms <= 0) { h.k = 1.0; tc = stay(tc); glideTo[0] = null; return }
        val dest = tc.copy(zoom = h.zoom).standing(h.x, h.z, paneW.toDouble(), paneH.toDouble(), h.bands)
        glideTo[0] = dest
        glideJob = scope.launch {
            try { Animatable(0f).animateTo(1f, tween(ms, easing = FastOutSlowInEasing)) { h.k = value.toDouble(); tc = stay(tc) } }
            finally { if (glideTo[0] === dest) glideTo[0] = null }
        }
    }
    fun glide(toX: Double, toZ: Double, toZoom: Double, ms: Int) {
        hold[0]?.let { settle(HdHold(it.id, it.x, it.z, it.bands, tc, toZoom), ms); return }   // APP-237: a locked camera only zooms
        endRide(false)
        glideJob?.cancel()
        val from = tc
        if (ms <= 0) { tc = tc.copy(targetX = toX, targetZ = toZ, zoom = toZoom); glideTo[0] = null; return }
        val dest = tc.copy(targetX = toX, targetZ = toZ, zoom = toZoom)
        if (near(tc, dest)) { tc = dest; glideTo[0] = null; return }   // APP-288: it is there already
        glideTo[0] = dest
        glideJob = scope.launch {
            try {
                val a = Animatable(0f)
                val lz0 = ln(from.zoom); val lz1 = ln(toZoom)
                a.animateTo(1f, tween(ms, easing = FastOutSlowInEasing)) {
                    val k = value.toDouble()
                    tc = tc.copy(targetX = from.targetX + (toX - from.targetX) * k, targetZ = from.targetZ + (toZ - from.targetZ) * k, zoom = exp(lz0 + (lz1 - lz0) * k))
                }
            } finally { if (glideTo[0] === dest) glideTo[0] = null }
        }
    }
    /** APP-237: a pinch or the wheel under a lock: closer to the model or farther from it, also on its way there and while it walks. */
    fun zoomLocked(by: Double) {
        val h = hold[0] ?: return
        focus?.hand()
        h.zoom = (h.zoom * by).coerceIn(TableCamera.MIN_ZOOM, TableCamera.MAX_ZOOM)
        ride[0]?.zoom = h.zoom
        tc = stay(tc)
    }
    LaunchedEffect(focus, board.width, board.height) { focus?.running = { tc.spinDeg != 0.0 || (ride[0]?.let { !it.there } ?: (glideTo[0] != null)) } }
    SideEffect {
        focus?.centre = { Offset(tc.targetX.toFloat(), tc.targetZ.toFloat()) }
        focus?.moving = { glideTo[0] != null }
        focus?.let { it.laid++ }
        fun heading() = (glideTo[0] ?: tc).let { g -> g.copy(turn = tc.turn, spinDeg = tc.spinDeg) }
        focus?.spot = { p ->
            if (paneW <= 0f || paneH <= 0f || !board.inBounds(p)) null
            else heading().project(V3(p.x + 0.5, board.heightAt(p).toDouble(), p.y + 0.5), paneW.toDouble(), paneH.toDouble())?.let { it.x.toFloat() to it.y.toFloat() }
        }
        focus?.project = { ids ->
            val c = heading()
            val w = paneW.toDouble(); val h = paneH.toDouble()
            if (w <= 0 || h <= 0) emptyList()
            else ids.flatMap { id ->
                val m = latestView.models.firstOrNull { it.id == id && it.pos.x >= 0 } ?: return@flatMap emptyList<Pair<Float, Float>>()
                listOf(0.0, TableCamera.FRAME_HEIGHT).mapNotNull { y -> c.project(V3(m.atX.toDouble(), y, m.atY.toDouble()), w, h)?.let { it.x.toFloat() to it.y.toFloat() } }
            }
        }
    }
    // APP-96: the table point under a window point, for a model dragged in from the deployment row
    val paneAt = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    SideEffect {
        focus?.toTable = { w ->
            paneAt[0]?.takeIf { it.isAttached }?.let { c ->
                val o = c.windowToLocal(w)
                tc.pickSpot(o.x.toDouble(), o.y.toDouble(), c.size.width.toDouble(), c.size.height.toDouble(), board, latestCut)?.let { Offset(it.x.toFloat(), it.z.toFloat()) }
            }
        }
    }
    fun frame(shot: Shot?, ms: Int = shot?.ms ?: 0, bands: tc.engine.play.ViewInsets = insets) {
        if (shot == null || paneW <= 0f || paneH <= 0f) return
        hold[0]?.let { h -> glide(h.x, h.z, tc.framing(shot.around(h.x, h.z), paneW.toDouble(), paneH.toDouble(), h.bands).zoom, ms); return }   // APP-237: far enough out for it all
        val c = tc.framing(shot.on(board), paneW.toDouble(), paneH.toDouble(), bands)
        glide(c.targetX, c.targetZ, c.zoom, ms)
    }
    // APP-237: the camera locked on a model; before every other framing, which then only zooms, or takes a camera just let go
    val on = lock?.let { id -> view.models.firstOrNull { it.id == id && it.pos.x >= 0 } }
    LaunchedEffect(on?.id, on?.atX, on?.atY, if (on == null) null else insets, paneW, paneH) {
        if (paneW <= 0f || paneH <= 0f) return@LaunchedEffect
        if (on == null) {
            if (hold[0] == null) return@LaunchedEffect
            hold[0] = null; glideJob?.cancel(); glideTo[0] = null
            if (cam.freed) endRide(false)
            ride[0]?.done?.await()
            val back = tc.centredOn(tc.targetX, tc.targetZ)
            if (glideTo[0] == null && (back.targetX != tc.targetX || back.targetZ != tc.targetZ)) glide(back.targetX, back.targetZ, back.zoom, CameraDirector.LOCK_MS)
            return@LaunchedEffect
        }
        val was = hold[0]?.takeIf { it.id == on.id }
        val zoom = was?.zoom ?: if (tc.zoom >= CameraDirector.LOCK_ZOOM) tc.zoom else tc.framing(CameraDirector.forPrompt(on), paneW.toDouble(), paneH.toDouble(), insets).zoom
        val h = HdHold(on.id, on.atX.toDouble(), on.atY.toDouble(), insets, tc, zoom)
        // the figure may still walk when its next choice is already there (APP-39)
        while (true) {
            val r = ride[0]?.takeIf { it.fx.motion.actor == on.id } ?: break
            h.zoom = r.zoom; hold[0] = h; r.done.await(); h.from = tc
        }
        settle(h, if (opening[0]) 0 else CameraDirector.LOCK_MS)
        opening[0] = false
    }
    // the view turned so that what is aimed at shows (past a wall, APP-182) and as large as it can; APP-288: [ms] when it does not turn, [turnMs] when it does
    fun turnTo(shot: Shot, bands: tc.engine.play.ViewInsets, ms: Int = shot.ms, turnMs: Int = shot.ms) {
        val by = if (hold[0] != null) 0 else CameraDirector.aimTurn(shot.on(board), tc, paneW.toDouble(), paneH.toDouble(), bands, board, latestCut)
        if (by != 0) tc = tc.turned(by)
        frame(shot, if (by != 0) turnMs else ms, bands)
        if (by != 0) swing(turnMs)
    }
    /** APP-288: whether all of [shot] shows in the part of the screen [bands] leave free, from where the camera is. */
    fun inView(shot: Shot, bands: ViewInsets): Boolean {
        val w = paneW.toDouble(); val h = paneH.toDouble(); val free = bands.free(w, h)
        return shot.points.isNotEmpty() && shot.on(board).points.all { p ->
            listOf(0.0, p.h).all { up -> tc.project(V3(p.x, p.y + up, p.z), w, h)?.let { it.x in free.left..free.right && it.y in free.top..free.bottom } == true }
        }
    }
    // follow the action (the Options switch can turn it off); a pane that appears late (the view switch) jumps to the end framing (APP-18)
    LaunchedEffect(fx?.id) {
        val f = fx ?: return@LaunchedEffect
        if (!Settings.cameraFollow) return@LaunchedEffect
        val el = fxStart?.let { uptimeMillis() - it } ?: 0L
        val f0 = FxTiming.resume(f.ms, el) ?: return@LaunchedEffect
        fun leave() { focus?.sent(f.id, Int.MAX_VALUE) }   // APP-288: the camera goes nowhere else for this action
        if (taken[0]?.let { CameraDirector.goesOn(it, f) } == true) { taken[0] = f; leave(); return@LaunchedEffect }   // the player has the camera for the whole move
        taken[0] = null
        endRide(false)
        // APP-194: a unit that moves on its own: the camera goes along with it
        if (CameraDirector.follows(f) && paneW > 0f && paneH > 0f) { if (!cam.freed) follow(f, f0 >= FxTiming.FOLLOW_UNTIL, hold[0]?.bands ?: latestInsets()); leave(); return@LaunchedEffect }
        if (lock != null || cam.freed) { leave(); return@LaunchedEffect }   // APP-237: the camera is on its model already, or stays where ⤢ or ⟲ put it
        // APP-288: to the models taking part, turned when a wall hides one, then to each one that takes an injury as its dice are about to roll, and back
        val began = uptimeMillis()
        val stops = CameraDirector.stops(f, latestView.rolls)
        for ((i, stop) in stops.withIndex()) {
            if (i > 0) waitUntil { (latestStart ?: began) + stop.from }
            val now = uptimeMillis() - (latestStart ?: began)
            if (i > 0 && now >= f.ms || stops.getOrNull(i + 1)?.let { it.from <= now } == true) continue
            val shot = CameraDirector.forStop(stop, f, latestView); val bands = latestInsets()
            if (shot != null) {
                if (i == 0 && f0 >= FxTiming.FOLLOW_UNTIL) frame(shot, 0, bands)
                else if (i == 0 && stop.injured == null && CameraDirector.turns(f)) turnTo(shot, bands, turnMs = FxTiming.TURN_MS)
                // a followed shot has its own camera from here
                else if (i == 0 || !cam.freed && focus?.taken != true && (stop.injured != null || !followFx && !inView(shot, bands))) frame(shot, bands = bands)
            }
            focus?.sent(f.id, i)
        }
    }
    // APP-99: a long shot that is followed: once the dice are done (a tap can bring that forward) the camera flies with the projectile and lands with it.
    // The table view behind it goes to both models, which it shows when the follow ends.
    LaunchedEffect(fx?.id) {
        val f = fx?.takeIf { followFx } ?: return@LaunchedEffect
        val (path, lands) = Projectiles.longFlight(f.motion, view, board, f.actMs, f.id) ?: return@LaunchedEffect
        val land = f.realAt(f.waitMs + lands) - f.waitMs   // APP-285: in real time, as `el` below
        val began = uptimeMillis()
        waitUntil { (latestStart ?: began) + f.waitMs }
        val el = (uptimeMillis() - (latestStart ?: began)).toInt() - f.waitMs
        if (el >= land) return@LaunchedEffect      // the pane appeared late: the shot has landed
        renderer.onFollowEnd = { postToUi { following = false; latestDone() } }
        renderer.followShot(path, maxOf(Projectiles.FOLLOW_MIN_MS, land - el), board)
        following = true
        if (Settings.cameraFollow) frame(CameraDirector.forFx(f, latestView), 0, latestInsets())
    }
    // aiming: the attacker and the target as large as they fit, the view turned so they lie across the screen when that helps (APP-141); it stays turned
    LaunchedEffect(armedTarget) {
        if (armedTarget == null || !Settings.cameraFollow) return@LaunchedEffect
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // the odds bar and the target card have been laid out
        val v = latestView
        val t = v.models.firstOrNull { it.id == armedTarget } ?: return@LaunchedEffect
        val a = v.models.firstOrNull { it.id == v.activeId } ?: return@LaunchedEffect
        if (paneW <= 0f || paneH <= 0f) return@LaunchedEffect
        val shot = CameraDirector.forAim(a, t); val bands = latestInsets()
        turnTo(shot, bands)
    }
    // APP-182: choosing a target: the active model and all of them, from where most of them show; APP-268: the active one alone once it is picked, the view not turned
    LaunchedEffect(targets?.frame, targets?.own) {
        val ids = targets?.frame?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        if (!Settings.cameraFollow) return@LaunchedEffect
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // the row has been laid out
        val v = latestView
        val a = v.models.firstOrNull { it.id == v.activeId } ?: return@LaunchedEffect
        if (paneW <= 0f || paneH <= 0f) return@LaunchedEffect
        if (ids == listOf(a.id)) frame(CameraDirector.forPrompt(a), bands = latestInsets())
        else turnTo(CameraDirector.forTargets(a, v.models.filter { it.id in ids && it.pos.x >= 0 }), latestInsets())
    }
    // APP-95: placing your models starts from behind your zone, facing the opponent's, once; later the view is the player's
    var deployShown by remember { mutableStateOf(false) }
    fun deployView() = tc.deployment(ownLeft(), board.zoneOn(ownLeft()) + board.rim + board.parapet, paneW.toDouble(), paneH.toDouble(), latestInsets())
    LaunchedEffect(deploying, paneW > 0f && paneH > 0f) {
        if (!deploying || deployShown || paneW <= 0f || paneH <= 0f) return@LaunchedEffect
        repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // the row of models has been laid out
        endRide(false); glideJob?.cancel(); swingJob?.cancel(); glideTo[0] = null
        tc = deployView(); deployShown = true
    }
    // previewing a unit: it and every enemy it could target
    LaunchedEffect(previewId) {
        if (previewId == null) return@LaunchedEffect
        frame(CameraDirector.forPreview(previewFocus ?: return@LaunchedEffect))
    }
    /** Turned by hand, a step at a time: the view swings round. */
    fun turnBy(by: Int) { focus?.hand(); if (hold[0] == null) take(); tc = tc.turned(by); swing(300) }
    // APP-275: W A S D, as a drag; under a lock they let the camera go first. In the Eye view they turn the eyes (EyeOverlay)
    val eyeOpen by androidx.compose.runtime.rememberUpdatedState(eye != null)
    LaunchedEffect(board.width, board.height) {
        cam.held.eachFrame { by ->
            if (following) { renderer.turnFollow(-by.x * PI, -by.y * PI); return@eachFrame }   // APP-285: they go round the shot, not over the table
            if (eyeOpen || paneW <= 0f || paneH <= 0f) return@eachFrame
            if (hold[0] != null) { cam.freed = true; return@eachFrame }
            take(); tc = tc.panned(-by.x * paneW.toDouble(), -by.y * paneW.toDouble(), paneH.toDouble())
        }
    }
    val since = remember { cam.n }
    LaunchedEffect(cam.n) {
        if (cam.n == since && cam.cmd in HAND_CAMERA) return@LaunchedEffect   // meant for the table that showed before this one
        if (cam.cmd !in GAME_CAMERA && lock == null) take()
        when (cam.cmd) {
            "in" -> { val z = (tc.zoom * 1.35).coerceIn(TableCamera.MIN_ZOOM, TableCamera.MAX_ZOOM); glide(tc.targetX, tc.targetZ, z, 200) }
            "out" -> { val z = (tc.zoom / 1.35).coerceIn(TableCamera.MIN_ZOOM, TableCamera.MAX_ZOOM); glide(tc.targetX, tc.targetZ, z, 200) }
            "fit" -> glide(board.width / 2.0, board.height / 2.0, 1.0, 300)
            "left", "right" -> tc = tc.turned(if (cam.cmd == "left") -2 else 2)   // the map builder's buttons: 45°
            "turn-left", "turn-right" -> tc = tc.turned(if (cam.cmd == "turn-left") -1 else 1)   // APP-275: Q and E, as a tap on the table's edge
            // APP-87, APP-95: back to the match's starting shot, the deployment view
            "reset" -> if (paneW > 0f && paneH > 0f) { val start = deployView(); tc = tc.turned(tc.stepsTo(start.turn)); glide(start.targetX, start.targetZ, start.zoom, 300) }
            // APP-194: a question that comes while your unit still walks is shown once it has arrived, as in 2D; not when the camera was taken meanwhile
            "show" -> if (ride[0]?.done?.await() != false) frame(cam.shot, bands = latestInsets())
            // APP-288: before a roll with no animation
            "look" -> {
                if (ride[0]?.done?.await() != false) cam.shot?.let { if (cam.turn && paneW > 0f && paneH > 0f) turnTo(it, latestInsets(), turnMs = FxTiming.TURN_MS) else frame(it, bands = latestInsets()) }
                focus?.sent(cam.looking)
                return@LaunchedEffect
            }
            // APP-101: the zoom and the turn stay
            "centre" -> if (lock == null && paneW > 0f && paneH > 0f) tc.centring(cam.at.x.toDouble(), cam.at.y.toDouble(), paneW.toDouble(), paneH.toDouble(), insets).let { glide(it.targetX, it.targetZ, it.zoom, 300) }
            // APP-279: once, to the unit you selected, at your zoom unless the whole field shows; the turn stays
            "pick" -> cam.picked?.let { m ->
                if (ride[0]?.done?.await() == false) return@let
                repeat(2) { androidx.compose.runtime.withFrameNanos { } }   // the unit's stats and the row have been laid out
                if (paneW <= 0f || paneH <= 0f) return@let
                val w = paneW.toDouble(); val h = paneH.toDouble(); val bands = latestInsets()
                val z = if (tc.zoom >= CameraDirector.LOCK_ZOOM) tc.zoom else tc.framing(CameraDirector.forPrompt(m), w, h, bands).zoom
                val c = tc.copy(zoom = z).centring(m.atX.toDouble(), m.atY.toDouble(), w, h, bands)
                glide(c.targetX, c.targetZ, c.zoom, CameraDirector.LOCK_MS)
            }
            "focus" -> view.models.firstOrNull { it.id == view.activeId }?.let { a -> frame(CameraDirector.forFocus(a, cam.radius)) }
            else -> {}
        }
        swing(300)
    }

    // APP-239: "Time the 3D table": the view turns by itself in one look after another, then everything is put back
    var timing by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    suspend fun timeTable(trial: GpuTrial) {
        take(); swingJob?.cancel()
        val from = tc; val looks = TrialLook.on(trial.density); val lines = ArrayList<String>()
        fun at(began: Long) = from.copy(spinDeg = from.spinDeg + TableTrial.spin(uptimeMillis() - began))
        TableTrial.lines = emptyList(); TableTrial.copied = false
        lines += Tr.t("ui.timings.trial", "card" to renderer.card.orEmpty(), "density" to trial.density, "step" to Holder.slowMatch)
        try {
            for ((i, l) in looks.withIndex()) {
                timing = i + 1 to looks.size
                renderer.look = l
                trial.sharpness(l.sharpness); trial.sunShadow(l.shadow); trial.layer(l.layer); trial.skipping(l.skips)
                val began = uptimeMillis()
                val stop = if (l.redrawn) null else eachRefresh { renderer.aim(at(began)) }
                try {
                    var watching = false
                    while (true) {
                        val el = uptimeMillis() - began
                        if (!watching && el >= TableTrial.WARM_MS) { watching = true; trial.watch() }
                        if (el >= TableTrial.WARM_MS + TableTrial.COUNT_MS) break
                        if (l.redrawn) androidx.compose.runtime.withFrameNanos { tc = at(began) }
                        else delay(if (watching) TableTrial.COUNT_MS + TableTrial.WARM_MS - el else TableTrial.WARM_MS - el)
                    }
                } finally { stop?.invoke() }
                lines += trial.seen().line(Tr.t("ui.timings.look." + l.text), renderer.width, renderer.height)
            }
            TableTrial.lines = lines
        } finally {
            renderer.look = null
            trial.sharpness(TABLE_SHARPNESS); trial.sunShadow(true); trial.layer(true); trial.skipping(false)
            tc = from; renderer.aim(from)
            timing = null
        }
    }

    Box(modifier.background(P.bg).clipToBounds().onSizeChanged { paneW = it.width.toFloat(); paneH = it.height.toFloat() }) {
        GpuSurface(gpu.getOrThrow(), Modifier.fillMaxSize())
        Canvas(
            Modifier.fillMaxSize()
                .onGloballyPositioned { paneAt[0] = it }
                .mouseCamera(
                    board,
                    onZoom = { f, o -> if (hold[0] != null) zoomLocked(f.toDouble()) else { take(); tc = tc.zoomedAt(f.toDouble(), o.x.toDouble(), o.y.toDouble(), paneW.toDouble(), paneH.toDouble()) } },
                    onPan = { d -> if (hold[0] != null) { focus?.hand(); cam.freed = true } else { take(); tc = tc.panned(d.x.toDouble(), d.y.toDouble(), paneH.toDouble()) } },
                    onTurn = { by -> turnBy(-by) },   // the near side of the table goes with the hand
                    onHover = { o ->
                        val hit = o?.let { p ->
                            val w = paneW.toDouble(); val hh = paneH.toDouble()
                            val m = TableSprites.pick(tc, p.x.toDouble(), p.y.toDouble(), w, hh, latestStandees)
                            val spot = if (m != null) null else tc.pickSpot(p.x.toDouble(), p.y.toDouble(), w, hh, board, latestCut)
                            val at = m?.let { it.foot.x to it.foot.z } ?: spot?.let { it.x to it.z }
                            at?.let { val cell = Pos(floor(it.first).toInt(), floor(it.second).toInt(), spot?.up ?: latestView.models.firstOrNull { v -> v.id == m?.id }?.pos?.up ?: 0); if (board.inBounds(cell)) Triple(cell, m?.id?.takeIf { id -> id > PathDraw.GHOST_ID }, Offset(it.first.toFloat(), it.second.toFloat())) else null }
                        }
                        val now = hit?.let { it.first to it.second }
                        if (now != hovered[0]) { hovered[0] = now; latestHover(hit?.first, hit?.second, hit?.third ?: Offset.Zero) }
                    },
                )
                .pointerInput(board) {
                    // the cell tapped and the model whose picture is under the finger, if any
                    fun cellAt(o: Offset): Triple<Pos, Int?, Offset>? {
                        val w = size.width.toDouble(); val h = size.height.toDouble()
                        val hit = TableSprites.pick(tc, o.x.toDouble(), o.y.toDouble(), w, h, latestStandees + latestPath?.standees.orEmpty())
                        // a figure stands for the point under its base; a ghost has no model id (MOVE-14)
                        val spot = if (hit != null) null else tc.pickSpot(o.x.toDouble(), o.y.toDouble(), w, h, board, latestCut)
                        val at = hit?.let { it.foot.x to it.foot.z } ?: spot?.let { it.x to it.z } ?: return null
                        val up = spot?.up ?: latestView.models.firstOrNull { it.id == hit?.id }?.pos?.up ?: latestPath?.path?.ghosts?.getOrNull(PathDraw.GHOST_ID - (hit?.id ?: 0))?.up ?: 0
                        val cell = Pos(floor(at.first).toInt(), floor(at.second).toInt(), up)
                        return cell.takeIf { board.inBounds(it) }?.let { Triple(it, hit?.id?.takeIf { id -> id > PathDraw.GHOST_ID }, Offset(at.first.toFloat(), at.second.toFloat())) }
                    }
                    detectTapGestures(
                        onLongPress = { o -> cellAt(o)?.let { (p, id) -> latestLong(p, id) } },
                        onTap = { o ->
                            // APP-97: the middle of the left or right edge turns the table, unless a model (or a ghost) is under the finger
                            val w = size.width.toDouble(); val h = size.height.toDouble()
                            val by = latestOver.let { TableCamera.edgeTurn(o.x.toDouble(), o.y.toDouble(), w, h, it.left * w, w - it.right * w) }
                            if (by != 0 && TableSprites.pick(tc, o.x.toDouble(), o.y.toDouble(), w, h, latestStandees + latestPath?.standees.orEmpty()) == null) turnBy(by)
                            else cellAt(o)?.let { (p, id, at) ->
                                val slice = id == null && !latestCut.none && TableSprites.pick(tc, o.x.toDouble(), o.y.toDouble(), w, h, latestPath?.standees.orEmpty()) == null &&
                                    tc.pickSpot(o.x.toDouble(), o.y.toDouble(), w, h, board, latestCut)?.slice == true
                                if (!slice || !latestSlice(p)) latestTap(p, id, at)
                            }
                        },
                    )
                }
                .pointerInput(board) {
                    // pan and pinch, with detectTransformGestures' own steps; a tap on a side edge turns the table (APP-97), two fingers never do
                    awaitEachGesture {
                        var zoom = 1f; var pan = Offset.Zero; var pastSlop = false
                        val slop = viewConfiguration.touchSlop
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val ev = awaitPointerEvent()
                            val canceled = ev.changes.any { it.isConsumed }
                            if (!canceled) {
                                val zc = ev.calculateZoom(); val pc = ev.calculatePan()
                                if (!pastSlop) {
                                    zoom *= zc; pan += pc
                                    val cs = ev.calculateCentroidSize(useCurrent = false)
                                    if (kotlin.math.abs(1 - zoom) * cs > slop || pan.getDistance() > slop) pastSlop = true
                                }
                                if (pastSlop) {
                                    if (hold[0] != null) { if (zc != 1f) zoomLocked(zc.toDouble()) }   // APP-237: a drag does not pan
                                    else if (zc != 1f || pc != Offset.Zero) {
                                        take()      // the player's hand wins (APP-32, APP-194)
                                        tc = tc.panned(pc.x.toDouble(), pc.y.toDouble(), size.height.toDouble()).zoomedBy(zc.toDouble())
                                    }
                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (!canceled && ev.changes.any { it.pressed })
                    }
                }
                .pointerInput(board) {
                    dragGhost({ latestDrag }, { o ->
                        tc.pickSpot(o.x.toDouble(), o.y.toDouble(), size.width.toDouble(), size.height.toDouble(), board, latestCut)?.let { Offset(it.x.toFloat(), it.z.toFloat()) }
                    }, { o ->
                        val d = latestPath
                        if (d == null) null
                        else TableSprites.pick(tc, o.x.toDouble(), o.y.toDouble(), size.width.toDouble(), size.height.toDouble(), d.standees + latestStandees)?.id
                            ?.let { PathDraw.GHOST_ID - it }?.takeIf { it in d.path.ghosts.indices }?.let { i -> i to d.path.ghosts[i].inches() }
                    }, { o -> TableSprites.pick(tc, o.x.toDouble(), o.y.toDouble(), size.width.toDouble(), size.height.toDouble(), latestStandees)?.id }) { id, q -> latestView.models.firstOrNull { it.id == id }?.let { m -> onBase(m, q.x, q.y) } == true }
                },
        ) {
            // the camera is read here, in the draw phase, so the 3D view and the highlights always use the same one: a drag or pinch changes it
            // without recomposing, so pushing it from composition left the table behind while the highlights moved
            val cam3 = tc
            runCatching { renderer.setEye(eye, eyeOf); renderer.setCamera(cam3) }
            // APP-285: nor while a shot is followed: that picture is taken from the shot, and these places are the table camera's
            val flat = eye == null && !following
            if (flat) drawHdOverlay(cam3, board, view, overlays, attackable, armedTarget, route, drag, cover, fx, FxTiming.actionT(clock.at(fx, fxStart), fx?.startAt ?: 0f), pops, popNow, range, path, marks, auras, blast?.hits.orEmpty(), targets, insets, cut, place, touching, routeGhost)
            // APP-73, APP-93: nothing is drawn for an action until its dice are done
            val t = clock.at(fx, fxStart)
            if (flat && fx != null && t < 1f && t >= fx.startAt) drawTableFx(cam3, board, view, fx, FxTiming.actionT(t, fx.startAt))
        }
        if (eye != null) {
            // a friend in the way does not catch the tap: only enemies are targets, and the friends a spell can take (APP-182)
            val foes = eyeTargets?.let { can -> val mine = view.models.filter { it.mine }.mapTo(HashSet()) { it.id }; standees.filter { it.id !in mine || it.id in can } }
            // APP-272: the parts of the model under the crosshair that are seen; worked out again only when it, the eye or the table changes, not as the view turns
            val figure = eyeOn?.let { sheets.arrived; renderer.figure(it.id, eye) }
            val seenParts = remember(figure, eye.eye, eye.base, eye.feet, eyeOn?.view, eyeOn?.over, board) { figure?.let { SeenParts(it, it.seen(board, eye, eyeOn!!.view, eyeOn.over)) } }
            val on = figure?.under(eye)
            EyeOverlay(eye, board, eyeAimed, eyeRange, onEyeTurn, onEyeAim, foes, eyeTargets.orEmpty(), armedTarget, onEyeTarget, auras, eyeGround, blast?.hits.orEmpty(), view, targets, eyeSight, leftOut, eyeOf, eyeLook, eyePlate(seenParts, on), eyeOn?.points, seenParts, on?.part, eyeFloor, cam.held) { fx != null && clock.at(fx, fxStart) < 1f }
            EyeInset(eye, board, view, eyeAimed, eyeRange, if (paneH > 0f) (paneW / paneH).toDouble() else 1.0, Modifier.align(Alignment.TopStart).padding(start = corner.first, top = corner.second + if (Settings.showTimings) 30.dp else 0.dp))
        }
        // a tap skips the followed shot at once; APP-285: a drag goes round it, a pinch or the wheel comes closer
        if (following) FollowLayer(cam, onTurn = renderer::turnFollow, onZoom = { renderer.zoomFollow(it.toDouble()) }, onSkip = { onFollowSkip(); renderer.stopFollow() })
        // APP-79: the frame rate only with Options > Show timings, at the top left of what the panels leave free ([corner])
        // APP-239: on the web in the middle, with the button
        val trial = renderer.trial
        if (Settings.showTimings) Column(Modifier.align(if (trial == null) Alignment.TopStart else Alignment.TopCenter).padding(start = if (trial == null) corner.first else 0.dp, top = corner.second), horizontalAlignment = if (trial == null) Alignment.Start else Alignment.CenterHorizontally) {
            FrameRate(renderer, heat, Modifier)
            // not in the Eye view, whose camera is another
            if (trial != null && eye == null) Text(
                timing?.let { (n, of) -> Tr.t("ui.timings.timing", "n" to n, "of" to of) } ?: Tr.t("ui.timings.time3d"), color = P.gold, fontSize = 12.sp,
                modifier = Modifier.testTag("hud-time-3d").padding(top = 4.dp).background(Color(0xCC000000)).clickable(enabled = timing == null) { scope.launch { timeTable(trial) } }.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

/**
 * APP-285: the hand on the camera that follows a shot, over the whole table while it does: a drag (one finger, or the mouse's right button) tells [onTurn] in
 * radians, half a turn across the pane's shorter side; a pinch or the wheel tells [onZoom]; a tap, never a gesture past the touch slop, tells [onSkip].
 */
@Composable
internal fun FollowLayer(cam: CameraCtl, onTurn: (Double, Double) -> Unit, onZoom: (Float) -> Unit, onSkip: () -> Unit) {
    val turn by androidx.compose.runtime.rememberUpdatedState(onTurn)
    val zoom by androidx.compose.runtime.rememberUpdatedState(onZoom)
    val skip by androidx.compose.runtime.rememberUpdatedState(onSkip)
    DisposableEffect(cam) { val hand = FollowHand({ zoom(it) }, { skip() }); cam.follow = hand; onDispose { if (cam.follow === hand) cam.follow = null } }
    var side by remember { mutableFloatStateOf(1f) }
    fun drag(d: Offset) = turn(d.x / side * PI, d.y / side * PI)
    Box(Modifier.fillMaxSize().testTag("follow-layer").onSizeChanged { side = minOf(it.width, it.height).coerceAtLeast(1).toFloat() }
        .mouseCamera(Unit, onZoom = { f, _ -> zoom(f) }, onPan = { drag(it) })
        .pointerInput(Unit) {
            awaitEachGesture {
                var z = 1f; var pan = Offset.Zero; var past = false; var canceled = false
                awaitFirstDown(requireUnconsumed = false)
                if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) return@awaitEachGesture   // [mouseCamera] has it
                do {
                    val ev = awaitPointerEvent()
                    canceled = ev.changes.any { it.isConsumed }
                    if (!canceled) {
                        val zc = ev.calculateZoom(); val pc = ev.calculatePan()
                        if (!past) {
                            z *= zc; pan += pc
                            past = kotlin.math.abs(1 - z) * ev.calculateCentroidSize(useCurrent = false) > viewConfiguration.touchSlop || pan.getDistance() > viewConfiguration.touchSlop
                        }
                        if (past) {
                            if (zc != 1f) zoom(zc)
                            if (pc != Offset.Zero && ev.changes.count { it.pressed } == 1) drag(pc)
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    }
                } while (!canceled && ev.changes.any { it.pressed })
                if (!past && !canceled) skip()
            }
        })
}

/** APP-79, APP-206: how many frames a second the table draws, how hot the phone says it is and, on the web, which graphics card draws (APP-120). On its own, so a new number composes nothing else. */
@Composable
private fun FrameRate(renderer: TableRenderer, heat: State<Int?>, modifier: Modifier) {
    var fps by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(renderer) { while (true) { delay(500); if (renderer.look == null) fps = renderer.fps } }
    Text(
        "${kotlin.math.round(fps).toInt()} fps" + (heat.value?.let { " · " + Tr.t("ui.map.heat", "n" to it) } ?: "") + (renderer.card?.let { " · ${renderer.width}x${renderer.height} · $it" } ?: ""), color = P.bone.copy(alpha = 0.7f), fontSize = 11.sp,
        modifier = modifier.testTag("hud-fps").background(Color(0x88000000)).padding(horizontal = 4.dp),
    )
}

/** Highlights over the 3D table, drawn flat at their projected places: cells to move or deploy to, objectives, rings round models, route, sight line. */
private fun DrawScope.drawHdOverlay(
    tc: TableCamera, board: Board, view: ViewState, overlays: Map<Pos, Overlay>, attackable: Set<Int>, armedTarget: Int?, route: RouteDraw?, drag: DragCtl?,
    cover: Map<Int, Boolean> = emptyMap(),
    /** APP-43: the action playing and how far it has got (a model walking keeps no icons until it stands), the pops and their clock. */
    fx: Fx? = null, fxT: Float = 1f, pops: EffectPops? = null, popNow: Long = 0L,
    range: RangeDraw? = null, path: PathDraw? = null, marks: Set<Int> = emptySet(), auras: List<AuraRing> = emptyList(),
    /** APP-168: the models an aimed BLAST would hit. */
    hits: List<BlastMark> = emptyList(),
    /** APP-182: who is seen and whose status is hidden while a target is chosen. */
    targets: TargetMarks? = null,
    /** APP-189: the bands the HUD covers; the labels of the reach rings stay clear of them. */
    insets: ViewInsets = ViewInsets.NONE,
    /** APP-246: how much of the terrain shows. */
    cut: HeightCut = HeightCut.NONE,
    /** APP-252: the ghost of the model a place is being chosen for. */
    place: PlaceDraw? = null,
    /** APP-292: the Retreat ghost's marks, and the standing figure of a Charge's ghost. */
    touching: List<tc.engine.sim.Pt> = emptyList(), routeGhost: tc.engine.play.Standee? = null,
) {
    val w = size.width.toDouble(); val h = size.height.toDouble()
    val hidden = targets?.hide.orEmpty()
    fun pt(x: Double, y: Double, z: Double): Offset? = tc.project(V3(x, y, z), w, h)?.let { Offset(it.x.toFloat(), it.y.toFloat()) }
    fun stand(p: Pos) = board.heightAt(p).toDouble()
    fun stand(m: ModelView) = board.standHeight(m.pos, m.baseMm, m.heightMm).toDouble() + m.lift   // MOVE-6: where its base stands
    // rings round a base, at its real spot; `r` is how far out from the base's edge
    fun ring(m: ModelView, out: Double, color: Color, width: Float, dash: PathEffect? = null) {
        val y = stand(m) + 0.03; val cx = m.atX.toDouble(); val cz = m.atY.toDouble(); val r = Geometry.radius(m.baseMm) + out
        val path = Path()
        for (i in 0..32) {
            val a = 2 * PI * i / 32
            val q = pt(cx + r * cos(a), y, cz + r * sin(a)) ?: return
            if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
        }
        drawPath(path, color, style = Stroke(width, pathEffect = dash))
    }

    // APP-81: a thin ring the size of the base under every model, in its side's colour, drawn first so the selection rings stay on top
    // (a model on the move has none until it stands: its ring would wait at the end of the path)
    val moving = (fx?.motion as? Motion.Travel)?.takeIf { fxT < 1f }?.actor
    for (m in view.models) {
        if (!m.alive || m.pos.x < 0 || m.id == moving) continue
        ring(m, 0.0, SideColors.of(m).copy(alpha = 0.8f), 1.2f.dp.toPx())
    }
    // APP-246: a model whose ground is cut away stands at its true height, with a thin line down to what shows under it and that height beside it
    if (!cut.none) {
        val pen = TextPen(bold = true, centred = false).also { it.textSize = 11.sp.toPx() }
        fun held(x: Float, z: Float, at: Pos, up: Double, c: Color) {
            val foot = if (board.inBounds(at)) cut.top(board, at) else return
            if (up - foot < 0.1) return
            val a = pt(x.toDouble(), up, z.toDouble()) ?: return; val b = pt(x.toDouble(), foot + 0.03, z.toDouble()) ?: return
            drawLine(Color.Black.copy(alpha = 0.6f), a, b, 3.dp.toPx()); drawLine(c, a, b, 1.2f.dp.toPx()); drawCircle(c, 2.5f.dp.toPx(), b)
            val label = "${kotlin.math.round(up).toInt()}\""; val wide = pen.measureText(label); val tall = pen.textSize
            val at0 = Offset(a.x + 7.dp.toPx(), (a.y + b.y) / 2)
            drawRoundRect(Color(0xCC14110E), Offset(at0.x - 3.dp.toPx(), at0.y - tall * 0.65f), Size(wide + 6.dp.toPx(), tall * 1.3f), CornerRadius(3.dp.toPx()))
            pen.color = c.toArgb(); drawPen(pen, label, at0.x, at0.y + tall * 0.36f)
        }
        for (m in view.models) if (m.alive && m.pos.x >= 0 && m.id != moving) held(m.atX, m.atY, m.pos, stand(m), SideColors.of(m))
        path?.let { d -> d.path.ghosts.forEachIndexed { i, g -> d.standees.getOrNull(i)?.let { st -> g.inches().let { held(it.x, it.y, Pos(floor(it.x).toInt(), floor(it.y).toInt(), g.up), st.foot.y, P.gold) } } } }
        place?.let { held(it.at.x, it.at.y, it.at.to, it.standee.foot.y, if (it.lost) P.crimson else P.gold) }
        routeGhost?.let { st -> route?.ghost?.inches()?.let { held(it.x, it.y, Pos(floor(it.x).toInt(), floor(it.y).toInt(), route.ghost.up), st.foot.y, P.gold) } }
    }
    // APP-169: aura rings on the ground round their sources (hidden while an action plays, as the cover marks are); the glyph sits where the ring is lowest on the screen, nearest the camera
    if ((fx == null || fxT >= 1f) && auras.isNotEmpty()) {
        for (a in auras) {
            val src = view.models.firstOrNull { it.id == a.sourceId } ?: continue
            val y = stand(src) + 0.04; val cs = a.colors
            val rim = (0..48).mapNotNull { i -> val q = 2 * PI * i / 48; pt(a.cx + a.r * cos(q), y, a.cy + a.r * kotlin.math.sin(q)) }
            if (rim.size < 49) continue   // part of the ring is behind the camera
            val path = Path(); rim.forEachIndexed { i, q -> if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }
            drawPath(path, cs.first().copy(alpha = 0.08f))
            cs.forEachIndexed { i, c -> drawPath(path, c.copy(alpha = 0.85f), style = Stroke(2.dp.toPx(), pathEffect = auraDash(i, cs.size))) }
            auraBadge(a, rim.maxBy { it.y }, 9.dp.toPx())
        }
    }
    for (m in view.models) {
        if (!m.alive || m.pos.x < 0) continue
        if (!m.mine && m.id in attackable) ring(m, 0.03, Color(0xFFFF6B5E).copy(alpha = 0.8f), 1.5f.dp.toPx())
        if (m.id == view.activeId) ring(m, 0.09, P.gold, 2.5f.dp.toPx())
        if (m.id == view.pairId) ring(m, 0.09, P.gold.copy(alpha = 0.6f), 1.2f.dp.toPx())   // SIM-3: the waiting half of a paired Activation
        if (m.id == armedTarget) ring(m, 0.15, Color(0xFFFF6B5E), 2.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(9f, 7f)))
    }

    // APP-189: how far the weapons, spells or Charge reach, level with the ground their source stands on
    val rings = range?.rings.orEmpty()
    val levels = rings.associateWith { r -> (view.models.firstOrNull { it.id == r.sourceId }?.let { stand(it) } ?: stand(r.cell)) + 0.04 }
    val onScreen = { r: ReachRing, x: Float, y: Float -> pt(x.toDouble(), levels.getValue(r), y.toDouble()) }
    if (rings.isNotEmpty()) drawReachRings(rings, onScreen)

    // SIM-15: an Infernal Mine left on the ground, a small ring with a dot
    for ((p, mine) in view.mineMarks) {
        val c = if (mine) P.gold else Color(0xFFFF6B5E); val y = stand(p) + 0.03
        val rim = (0..20).mapNotNull { i -> val q = 2 * PI * i / 20; pt(p.x + 0.5 + 0.4 * cos(q), y, p.y + 0.5 + 0.4 * sin(q)) }
        for (i in 1 until rim.size) drawLine(c, rim[i - 1], rim[i], 2.dp.toPx())
        pt(p.x + 0.5, y, p.y + 0.5)?.let { drawCircle(c, 3.dp.toPx(), it) }
    }

    // SCENARIOS-23: a Reliquary or a supply cache, standing on its spot with a ring on the ground the size of its base
    for (k in view.markers) {
        val y = k.height + 0.03; val r = Geometry.radius(MARKER_MM)
        val c = if (k.owner < 0) P.gold else SideColors.side(k.owner == 0)
        val rim = (0..20).mapNotNull { i -> val q = 2 * PI * i / 20; pt(k.x + r * cos(q), y, k.y + r * sin(q)) }
        for (i in 1 until rim.size) drawLine(c, rim[i - 1], rim[i], 2.dp.toPx())
        if (k.kind == SceneMarkerKind.CLOUD) {      // SCENARIOS-28: how far its gas reaches
            val far = (0..40).mapNotNull { i -> val q = 2 * PI * i / 40; pt(k.x + GAS_REACH * cos(q), y, k.y + GAS_REACH * sin(q)) }
            for (i in 1 until far.size) drawLine(GAS_EDGE, far[i - 1], far[i], 1.dp.toPx())
        }
        pt(k.x.toDouble(), y + 0.5, k.y.toDouble())?.let { sceneMarker(k, it, 10.dp.toPx(), TextPen()) }
    }

    // cover markers above the heads (APP-23)
    for (m in view.models) {
        val c = cover[m.id] ?: continue
        if (!m.alive || m.pos.x < 0) continue
        // APP-144: a Down model's badge takes the spot over the head, so the cover badge moves left of it
        // (APP-203: and so does the mark of a target, which the two then stand left of)
        val left = (if (FxPose.shownStatus(m, fx?.motion, fxT) == Status.DOWN) 1 else 0) + (if (m.id in targets?.sees.orEmpty()) 1 else 0)
        pt(m.atX.toDouble(), stand(m) + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.7, m.atY.toDouble())?.let { coverBadge(c, it.copy(x = it.x - left * 24.dp.toPx()), 10.dp.toPx()) }
    }
    // APP-144: a Down model stands upright, so the amber ⬇ badge of the 2D board hangs over its head (the 3D art no longer lies down)
    for (m in view.models) {
        if (!m.alive || m.pos.x < 0) continue
        if (m.id in hidden || FxPose.shownStatus(m, fx?.motion, fxT) != Status.DOWN) continue
        pt(m.atX.toDouble(), stand(m) + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.7, m.atY.toDouble())?.let { proneBadge(if (m.id in targets?.sees.orEmpty()) it.copy(x = it.x - 24.dp.toPx()) else it, 8.dp.toPx()) }
    }

    // APP-182, APP-203: the target icon or a 👁 over each enemy that can be taken or is seen, while a target is chosen; above the row of effect icons when it shows
    for ((id, open) in targets?.sees.orEmpty()) {
        val m = view.models.firstOrNull { it.id == id && it.alive && it.pos.x >= 0 } ?: continue
        pt(m.atX.toDouble(), stand(m) + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.7, m.atY.toDouble())?.let { o ->
            val row = if (id !in hidden && effectIconsFor(m) && m.effects.isNotEmpty()) pt(m.atX.toDouble(), stand(m) + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.3, m.atY.toDouble()) else null
            sightBadge(open, if (row == null) o else o.copy(y = minOf(o.y, row.y - 23.dp.toPx())), 11.dp.toPx())
        }
    }
    targets?.point?.let { (p, open) -> pt(p.x + 0.5, stand(p) + 0.05, p.y + 0.5)?.let { sightBadge(open, it, 11.dp.toPx()) } }

    // APP-168: a burst and its chance over each model an aimed BLAST would hit, lifted clear of the effect icons, right of a cover or Down badge
    for (h in hits) {
        val m = view.models.firstOrNull { it.id == h.id && it.alive && it.pos.x >= 0 } ?: continue
        val beside = m.id in cover || m.id in targets?.sees.orEmpty() || FxPose.shownStatus(m, fx?.motion, fxT) == Status.DOWN
        pt(m.atX.toDouble(), stand(m) + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.7, m.atY.toDouble())
            ?.let { blastBadge(h, Offset(it.x + if (beside) 26.dp.toPx() else 0f, it.y - 20.dp.toPx()), 9.dp.toPx()) }
    }

    // APP-43 E1/E2: the effect icons just above each head and the pops over them, projected from the table; a model hidden behind a wall
    // (its silhouette shows) keeps its icons hidden too, and a model on the move gets them back when it stands
    val walking = (fx?.motion as? Motion.Travel)?.takeIf { fxT < 1f }?.actor
    val heads = HashMap<Int, Offset>()
    for (m in view.models) {
        if (!m.alive || m.pos.x < 0 || m.id == walking) continue
        val head = V3(m.atX.toDouble(), stand(m) + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.3, m.atY.toDouble())
        if (!tc.sees(head, board, cut = cut)) continue
        val p = pt(head.x, head.y, head.z) ?: continue
        heads[m.id] = p
        if (m.id !in hidden && effectIconsFor(m)) drawEffectRow(pops?.row(m, fx, fxT) ?: m.effects, p, 11.dp.toPx())
    }
    if (pops != null) for ((pop, k) in pops.live(popNow)) {
        val at = heads[pop.modelId] ?: continue
        drawPop(pop, k, at - Offset(0f, 11.dp.toPx()), 13.dp.toPx())
    }

    // the line of sight at eye height, from the active model to the target
    val a = view.models.firstOrNull { it.id == view.activeId }; val t = view.models.firstOrNull { it.id == armedTarget }
    if (a != null && t != null && t.pos.x >= 0) {
        val p0 = pt(a.atX.toDouble(), stand(a) + Geometry.eyeHeight(a.baseMm, a.heightMm), a.atY.toDouble())
        val p1 = pt(t.atX.toDouble(), stand(t) + Geometry.eyeHeight(t.baseMm, t.heightMm) * 0.6, t.atY.toDouble())   // to the middle of the body
        if (p0 != null && p1 != null && range?.aim == null) drawLine(P.gold.copy(alpha = 0.85f), p0, p1, 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
    // APP-167: the aim line of a ranged attack, gold up to the Long Range mark and amber beyond it, a tick at the mark and the distance on a tag in the middle
    range?.aim?.let { l ->
        if (a == null) return@let
        val eyeY = stand(a) + Geometry.eyeHeight(a.baseMm, a.heightMm)
        val endY = if (t != null && t.pos.x >= 0) stand(t) + Geometry.eyeHeight(t.baseMm, t.heightMm) * 0.6 else stand(Pos(l.bx.toInt(), l.by.toInt())) + 0.05
        fun at(k: Double): Offset? = pt(l.ax + (l.bx - l.ax) * k, eyeY + (endY - eyeY) * k, l.ay + (l.by - l.ay) * k)
        val len = kotlin.math.hypot(l.bx - l.ax, l.by - l.ay).coerceAtLeast(1e-6)
        val km = l.mark?.let { kotlin.math.hypot(it.first - l.ax, it.second - l.ay) / len }
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        val p0 = at(0.0); val pm = km?.let { at(it) }; val p1 = at(1.0)
        if (p0 != null && p1 != null) {
            drawLine((if (pm == null && l.long) P.amber else P.gold).copy(alpha = 0.9f), p0, pm ?: p1, 2.dp.toPx(), pathEffect = dash)
            if (pm != null) {
                drawLine(P.amber.copy(alpha = 0.9f), pm, p1, 2.dp.toPx(), pathEffect = dash)
                drawLine(P.amber, pm + Offset(0f, -7.dp.toPx()), pm + Offset(0f, 7.dp.toPx()), 3.dp.toPx())
            }
            at(0.5)?.let { rulerLabel(l.label, it, TextPen(bold = false, centred = false), if (l.long) P.amber else Color(0xE8, 0xDF, 0xC8)) }
        }
    }

    // MOVE-5: a ladder on the route, half way up the face
    fun ladderAt(a: Pos, b: Pos) {
        pt((a.x + b.x + 1) / 2.0, (stand(a) + stand(b)) / 2, (a.y + b.y + 1) / 2.0)?.let { ladderMark(it, 10.dp.toPx()) }
    }
    // a planned route, along the ground; APP-312: a FLYING mover's through the air, and it takes no ladder
    if (route != null) {
        val flies = route.flight.isNotEmpty()
        val pts = if (flies) route.flight.mapNotNull { pt(it.x, it.y + 0.08, it.z) }
            else (listOf(route.start) + route.cells).mapNotNull { p -> pt(p.x + 0.5, stand(p) + 0.08, p.y + 0.5) }
        val k = if (route.faded) 0.35f else 1f
        // the last point plain movement reaches, and whether the route goes beyond it
        val reach = if (flies) flightSplit(route) else route.split
        val over = route.cells.size > route.split
        fun piece(from: Int, to: Int, dice: Boolean) {
            if (to <= from) return
            val line = Path().apply { moveTo(pts[from].x, pts[from].y); for (i in from + 1..to) lineTo(pts[i].x, pts[i].y) }
            drawPath(line, (if (dice) P.amber else P.gold).copy(alpha = k), style = Stroke(3.dp.toPx(), pathEffect = if (dice) PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null))
        }
        piece(0, minOf(reach, pts.lastIndex), false)
        piece(minOf(reach, pts.lastIndex), pts.lastIndex, true)
        if (!flies) for ((a, b) in route.ladders) ladderAt(a, b)
        if (route.arrow && pts.size >= 2) {
            // APP-40: an arrowhead on the last leg, in screen space, pointing at the charged model
            val a = pts[pts.size - 2]; val b = pts.last(); val dx = b.x - a.x; val dy = b.y - a.y
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f); val ux = dx / len; val uy = dy / len
            val back = 14.dp.toPx(); val half = 7.dp.toPx()
            val head = Path().apply {
                moveTo(b.x, b.y)
                lineTo(b.x - ux * back - uy * half, b.y - uy * back + ux * half)
                lineTo(b.x - ux * back + uy * half, b.y - uy * back - ux * half)
                close()
            }
            drawPath(head, (if (over) P.amber else P.gold).copy(alpha = k))
        }
    }

    // MOVE-14: the end points of a bound Dash, the refused climbs, and the path being laid, along the ground
    fun onGround(o: Offset, up: Double = 0.05): Offset? {
        val c = Pos(floor(o.x.toDouble()).toInt(), floor(o.y.toDouble()).toInt())
        return pt(o.x.toDouble(), (if (board.inBounds(c)) stand(c) else 0.0) + up, o.y.toDouble())
    }
    fun round(at: Offset, r: Double): Path? {
        val p = Path()
        for (i in 0..48) {
            val q = onGround(at + Offset((r * cos(2 * PI * i / 48)).toFloat(), (r * sin(2 * PI * i / 48)).toFloat())) ?: return null
            if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y)
        }
        return p
    }
    if (range != null) {
        for (p in range.points) onGround(p.inches())?.let { drawCircle(P.amber.copy(alpha = 0.8f), 2.dp.toPx(), it) }
        for (p in range.climbs) onGround(p.inches())?.let { climbMark(it, 5.dp.toPx()) }
    }
    // APP-292: the X marks on a ghost's rim, at the height its feet stand at
    fun marksAt(at: List<tc.engine.sim.Pt>, feet: Double) {
        for (p in at) {
            val x = p.x / 100.0; val z = p.y / 100.0; val y = feet + 0.05
            val o = pt(x, y, z) ?: continue
            val wide = maxOf(pt(x + 0.12, y, z)?.let { (it - o).getDistance() } ?: 0f, pt(x, y, z + 0.12)?.let { (it - o).getDistance() } ?: 0f)
            contactMark(o, maxOf(wide, 4.dp.toPx()))
        }
    }
    fun feetOf(g: tc.engine.sim.Pt) = if (board.inBounds(g.cell)) stand(g.cell) else 0.0
    if (route?.ghost != null && route.model != null) {
        round(route.ghost.inches(), Geometry.radius(route.model.baseMm))?.let { drawPath(it, P.gold, style = Stroke(1.5.dp.toPx())) }
        marksAt(route.contacts, feetOf(route.ghost))
    }
    if (path != null) {
        path.circle?.let { (at, r) -> round(at, r.toDouble())?.let { drawPath(it, P.gold.copy(alpha = 0.8f), style = Stroke(1.5.dp.toPx())) } }
        val line = path.ground.mapNotNull { pt(it.x, it.y + 0.08, it.z) }
        if (line.size > 1) drawPath(Path().apply { line.forEachIndexed { i, q -> if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }, P.gold.copy(alpha = 0.95f),
            style = Stroke(3.dp.toPx(), pathEffect = if (path.path.dash) PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null))
        val lost = path.path.lost.isNotEmpty()
        var from = path.path.ghosts.getOrNull(path.path.good - 1)?.inches() ?: Offset(path.model.atX, path.model.atY)
        for (g in path.path.ghosts.drop(path.path.good)) {
            val p0 = onGround(from); val p1 = onGround(g.inches()); from = g.inches()
            if (p0 != null && p1 != null) drawLine((if (lost) P.crimson else P.gold).copy(alpha = 0.5f), p0, p1, 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 6f)))
        }
        path.path.ghosts.forEachIndexed { i, g ->
            round(g.inches(), Geometry.radius(path.model.baseMm))?.let { drawPath(it, if (lost && i >= path.path.good) P.crimson else P.gold, style = Stroke(1.5.dp.toPx())) }
        }
        path.path.ghosts.getOrNull(path.path.held ?: path.path.ghosts.lastIndex)?.let { marksAt(path.contacts, feetOf(it)) }
        if (!path.model.flying) for ((a, b) in path.ladders) ladderAt(a, b)
        drawPathLabels(path, TextPen(bold = false, centred = false), { onGround(it) }) { onGround(it, Geometry.eyeHeight(path.model.baseMm, path.model.heightMm) + 0.7) }
    }

    // a model picked up with a tap (lift-to-move): a dashed gold ring round its base until it is put down
    val held = if (drag?.held == true && drag.ghost == null) view.models.firstOrNull { it.id == drag.from } else null
    if (held != null) {
        val r = held.baseMm / 50.8 + 0.15; val hy = stand(held) + 0.06
        val path = Path(); var ok = true
        for (i in 0..32) {
            val ang = 2 * PI * i / 32
            val q = pt(held.atX + r * cos(ang), hy, held.atY + r * sin(ang))
            if (q == null) { ok = false; break }
            if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
        }
        if (ok) drawPath(path, P.gold, style = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))))
    }

    // the ghost base being dragged, on the ground where it would stand, with a tape from the model and the ruler above it
    val g = drag?.ghost
    if (g != null) {
        val gy = stand(g.to) + 0.04
        val path = Path(); var ok = true
        for (i in 0..32) {
            val ang = 2 * PI * i / 32
            val q = pt(g.x + g.radius * cos(ang), gy, g.y + g.radius * sin(ang))
            if (q == null) { ok = false; break }
            if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
        }
        // APP-252: a ring only under the ghost of a model: a filled disc would paint over its legs
        val ink = if (place?.lost == true) P.crimson else P.gold
        if (ok) { if (place == null) drawPath(path, ink.copy(alpha = 0.3f)); drawPath(path, ink, style = Stroke(2.dp.toPx())) }
        val from = if (drag.startOk != null) null else view.models.firstOrNull { it.id == drag.from }   // no tape or ruler while deploying (APP-57)
        val p0 = from?.let { pt(it.atX.toDouble(), stand(it) + 0.04, it.atY.toDouble()) }; val p1 = pt(g.x.toDouble(), gy, g.y.toDouble())
        if (p0 != null && p1 != null) drawLine(P.gold.copy(alpha = 0.8f), p0, p1, 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        for ((a, b) in g.ladders) ladderAt(a, b)
        if (drag.startOk == null) marksAt(touching, stand(g.to))
        if (drag.startOk == null) pt(g.x.toDouble(), gy + 1.9, g.y.toDouble())?.let { rulerLabel(dragRuler(board, g, from), it, TextPen(bold = false, centred = false)) }
    }

    // APP-96: a ✔ over the head of each model placed in this deployment
    for (m in view.models) if (m.id in marks && m.pos.x >= 0) {
        pt(m.atX.toDouble(), stand(m) + Geometry.bodyHeight(m.baseMm, m.heightMm) + 0.35, m.atY.toDouble())?.let { placedMark(it, 9.dp.toPx()) }
    }

    if (rings.isNotEmpty()) drawReachLabels(rings, insets.free(w, h).toRect(), TextPen(bold = false, centred = false), onScreen)
    // APP-190: the measuring tape, over everything
    range?.tape?.let { t ->
        val p0 = pt(t.from.x.toDouble(), t.a.height + 0.1, t.from.y.toDouble()); val p1 = pt(t.to.x.toDouble(), t.b.height + 0.1, t.to.y.toDouble())
        if (p0 != null && p1 != null) { drawTape(p0, p1); drawTapeLabel(t, p0, p1, TextPen(bold = false, centred = false)) }
    }
}

/**
 * APP-127: the filled base discs for the 3D scene, one per model in [filled] standing on the table, in its side's colour, where it stands
 * (the model walking is the active one, which is never filled).
 */
private fun baseDiscs(view: ViewState, filled: Set<Int>): List<TableRenderer.BaseDisc> =
    view.models.filter { it.id in filled && it.alive && it.pos.x >= 0 }.map { m ->
        val c = SideColors.of(m)
        TableRenderer.BaseDisc(m.pos, m.atX.toDouble(), m.atY.toDouble(), Geometry.radius(m.baseMm), c.red, c.green, c.blue, BASE_FILL_ALPHA)
    }

/** MOVE-14: the ranges for the 3D scene: the active model's, and the gold one left round the last ghost. */
private fun hdRanges(range: RangeDraw?, path: PathDraw?): List<TableRenderer.Range> =
    (range?.areas.orEmpty() + listOfNotNull(path?.path?.ring?.takeIf { it.isNotEmpty() }?.let { RangeArea(Overlay.PICKED, it) }))
        .map { a -> TableRenderer.Range(a.loops, a.color.red, a.color.green, a.color.blue, if (a.dashed) 0.16f else 0.22f, a.dashed) }

/** The highlighted cells as marks the 3D scene lays on the table. */
private fun hdMarks(overlays: Map<Pos, Overlay>): List<TableRenderer.Mark> {
    val out = ArrayList<TableRenderer.Mark>()
    for ((p, o) in overlays) {
        val c = when (o) {
            Overlay.MOVE -> P.blue; Overlay.DASH -> P.amber; Overlay.RETREAT -> P.crimson
            Overlay.DEPLOY -> P.moss; Overlay.CANDIDATE -> P.gold; Overlay.PICKED -> P.gold; Overlay.BLOCKED -> P.crimson; Overlay.SPELL_MOVE -> P.grape
        }
        // MOVE-13: a refused climb is struck through, with no outline
        if (o == Overlay.BLOCKED) { out += TableRenderer.Mark(p, c.red, c.green, c.blue, 0.14f, edges = 0, strike = true); continue }
        out += TableRenderer.Mark(p, c.red, c.green, c.blue, if (o == Overlay.PICKED) 0.5f else 0.25f, edges = if (o in REGIONS) regionEdges(overlays, p, o) else 15)
    }
    return out
}

/**
 * APP-13 phase 4: the Eye view's controls over the 3D picture. A drag looks around (yaw and pitch, pitch kept to the camera's limits), a tap aims at
 * the cell under the finger (the same ray picking as the crosshair: a wall, smoke or the sky aims at nothing), and the crosshair marks the middle.
 * The aimed cell is ringed where it lies. APP-102: with [foes] a tap picks the target of a Shoot ACTION instead of a cell ([EyeCamera.pick]); the
 * models it can take ([targets]) are ringed at their feet, the [armed] one in gold. APP-165: two fingers pinch to zoom ([tc.engine.play.EyeCamera.zoomed]), a drag
 * turns less the more it is zoomed, and a tap that aims or picks turns the view so the tapped point is under the crosshair.
 */
@Composable
private fun EyeOverlay(eye: tc.engine.play.EyeCamera, board: Board, aimed: Pos?, range: Int?, onTurn: (tc.engine.play.EyeCamera) -> Unit, onAim: (Pos) -> Unit,
    foes: List<tc.engine.play.Standee>? = null, targets: Set<Int> = emptySet(), armed: Int? = null, onTarget: (Int) -> Unit = {},
    /** APP-169: the aura rings on the ground, unless [hidden] (an action is playing). */
    auras: List<AuraRing> = emptyList(), ground: Boolean = false,
    /** APP-168: the models an aimed BLAST would hit, marked over their heads in [view]. */
    hits: List<BlastMark> = emptyList(), view: ViewState = ViewState.EMPTY,
    /** APP-182: the enemies and the point to mark ([TargetMarks.sees], [TargetMarks.point]). APP-203: what is under the crosshair. */
    marks: TargetMarks? = null, sight: tc.engine.play.EyeCamera.Aim? = null,
    /** APP-204: the cells drawn without their obstacle: the rings lie on their ground. */
    leftOut: Set<Pos> = emptySet(),
    /** APP-271: whose eyes they are, whether it only looks, and the rangefinder's plate and points. */
    of: Int? = null, look: Boolean = false, plate: List<PlateLine> = emptyList(), points: tc.engine.play.EyeLines? = null,
    /** APP-272: the parts of its picture, marked in place of the points. */
    parts: tc.engine.play.SeenParts? = null, onPart: tc.engine.play.FigurePart? = null, floor: () -> Float? = { null }, held: HeldKeys? = null, hidden: () -> Boolean = { false }) {
    fun lies(c: Pos): Double = (if (!board.inBounds(c)) 0 else if (c in leftOut) board.groundAt(c) else board.heightAt(c)) + 0.05
    val latest by androidx.compose.runtime.rememberUpdatedState(eye)
    val latestFoes by androidx.compose.runtime.rememberUpdatedState(foes)
    val latestTarget by androidx.compose.runtime.rememberUpdatedState(onTarget)
    val latestAim by androidx.compose.runtime.rememberUpdatedState(onAim)
    val latestTurn by androidx.compose.runtime.rememberUpdatedState(onTurn)
    val latestGround by androidx.compose.runtime.rememberUpdatedState(ground)
    val latestLook by androidx.compose.runtime.rememberUpdatedState(look)
    // APP-165: a tap turns the view to centre the tapped point, in a few steps over about 150 ms; a drag or a pinch stops it
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var centring by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun centre(to: tc.engine.play.EyeCamera) {
        centring?.cancel()
        val from = latest
        centring = scope.launch {
            for (i in 1..EYE_CENTRE_STEPS) {
                delay(EYE_CENTRE_MS / EYE_CENTRE_STEPS)
                val t = i.toDouble() / EYE_CENTRE_STEPS; val k = 1 - (1 - t) * (1 - t)   // ease out
                latestTurn(latest.copy(yaw = from.yaw + (to.yaw - from.yaw) * k, pitch = from.pitch + (to.pitch - from.pitch) * k))
            }
        }
    }
    var wide by remember { mutableFloatStateOf(0f) }
    /** APP-275: the mouse and the keys look around as a finger does. */
    fun look(d: Offset) { centring?.cancel(); if (wide > 0f) latestTurn(latest.dragged(d.x.toDouble(), d.y.toDouble(), wide.toDouble())) }
    LaunchedEffect(held) { held?.eachFrame { by -> look(by * wide) } }
    Canvas(
        Modifier.fillMaxSize().testTag("eye.view").onSizeChanged { wide = it.width.toFloat() }
            .mouseCamera(board, onZoom = { f, _ -> centring?.cancel(); latestTurn(latest.zoomed(f.toDouble())) }, onPan = { look(it) })
            .pointerInput(board) {
                // APP-165: one finger looks around, two pinch to zoom (never turning); the turn is scaled by the zoom, so the view keeps pace with the finger
                awaitEachGesture {
                    var zoom = 1f; var pan = Offset.Zero; var pastSlop = false
                    val slop = viewConfiguration.touchSlop
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        val canceled = ev.changes.any { it.isConsumed }
                        if (!canceled) {
                            val two = ev.changes.count { it.pressed } >= 2
                            val zc = if (two) ev.calculateZoom() else 1f; val pc = if (two) Offset.Zero else ev.calculatePan()
                            if (!pastSlop) {
                                zoom *= zc; pan += pc
                                val cs = ev.calculateCentroidSize(useCurrent = false)
                                if (kotlin.math.abs(1 - zoom) * cs > slop || pan.getDistance() > slop) pastSlop = true
                            }
                            if (pastSlop) {
                                if (zc != 1f) { centring?.cancel(); latestTurn(latest.zoomed(zc.toDouble())) }
                                if (pc != Offset.Zero) {
                                    centring?.cancel()
                                    latestTurn(latest.dragged(pc.x.toDouble(), pc.y.toDouble(), size.width.toDouble()))
                                }
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (!canceled && ev.changes.any { it.pressed })
                }
            }
            .pointerInput(board) {
                detectTapGestures { o ->
                    val e = latest
                    val sx = o.x.toDouble(); val sy = o.y.toDouble(); val sw = size.width.toDouble(); val sh = size.height.toDouble()
                    if (latestLook) { centre(e.centredOn(sx, sy, sw, sh)); return@detectTapGestures }
                    latestFoes?.let { f ->
                        val picked = e.pick(board, sx, sy, sw, sh, f, pad = EYE_TOUCH.toPx().toDouble())
                        if (picked != null) { latestTarget(picked.id); centre(e.centredOn(sx, sy, sw, sh)) }
                        // APP-166: while a point is aimed, a tap on no picture falls through to the ground
                        if (picked != null || !latestGround) return@detectTapGestures
                    }
                    val ray = e.ray(sx, sy, sw, sh)
                    // APP-165: the tapped point comes under the crosshair; a tap on nothing (sky, a wall) neither aims nor turns
                    (e.hit(board, ray) as? tc.engine.play.EyeCamera.Hit.Point)?.let { latestAim(it.cell); centre(e.centredOn(sx, sy, sw, sh)) }
                }
            },
    ) {
        val w = size.width; val h = size.height
        val c = Offset(w / 2, h / 2)
        // the weapon's range as a ring on the ground round the model (dashed; the parts behind the eye are skipped); APP-167: and the half of it, where Long Range begins
        if (range != null) {
            val ex = eye.eye.x; val ez = eye.eye.z
            for (ringR in listOf(range / 2.0, range.toDouble())) {
            val inner = ringR < range
            var prev: Offset? = null
            for (i in 0..96) {
                val a = 2 * PI * i / 96
                val x = ex + ringR * cos(a); val z = ez + ringR * kotlin.math.sin(a)
                val c = Pos(kotlin.math.floor(x).toInt(), kotlin.math.floor(z).toInt())
                val gy = lies(c)
                val q = eye.project(V3(x, gy, z), w.toDouble(), h.toDouble())?.let { Offset(it.x.toFloat(), it.y.toFloat()) }
                if (q != null && prev != null && i % 2 == 0) drawLine((if (inner) P.gold else P.amber).copy(alpha = 0.8f), prev, q, 2.dp.toPx())
                prev = q
            }
            }
        }
        // APP-169: the aura rings on the ground (dashed like the weapon's range, the parts behind the eye skipped), the glyph on the point nearest the eye
        if (auras.isNotEmpty() && !hidden()) for (a in auras) {
            val cs = a.colors
            var prev: Offset? = null; var near: Offset? = null; var nearD = Double.MAX_VALUE
            for (i in 0..96) {
                val ang = 2 * PI * i / 96
                val x = a.cx + a.r * cos(ang); val z = a.cy + a.r * kotlin.math.sin(ang)
                val cell = Pos(kotlin.math.floor(x).toInt(), kotlin.math.floor(z).toInt())
                val gy = lies(cell)
                val q = eye.project(V3(x, gy, z), w.toDouble(), h.toDouble())?.let { Offset(it.x.toFloat(), it.y.toFloat()) }
                if (q != null && prev != null && i % 2 == 0) drawLine(cs[(i / 2) % cs.size].copy(alpha = 0.85f), prev, q, 2.dp.toPx())
                if (q != null) { val d = (x - eye.eye.x) * (x - eye.eye.x) + (z - eye.eye.z) * (z - eye.eye.z); if (d < nearD) { nearD = d; near = q } }
                prev = q
            }
            near?.let { auraBadge(a, it, 9.dp.toPx()) }
        }
        fun ring(x: Double, y: Double, z: Double, r: Double, c: Color) {
            val path = Path()
            for (i in 0..24) {
                val a = 2 * PI * i / 24
                val q = eye.project(V3(x + r * cos(a), y, z + r * kotlin.math.sin(a)), w.toDouble(), h.toDouble()) ?: return
                if (i == 0) path.moveTo(q.x.toFloat(), q.y.toFloat()) else path.lineTo(q.x.toFloat(), q.y.toFloat())
            }
            drawPath(path, c, style = Stroke(2.5.dp.toPx()))
        }
        if (aimed != null) ring(aimed.x + 0.5, tc.engine.sim.Sight.top(board, aimed).toDouble() + 0.03, aimed.y + 0.5, 0.45, P.gold)
        for (b in hits) {
            val m = view.models.firstOrNull { it.id == b.id && it.id != of && it.alive && it.pos.x >= 0 } ?: continue   // not the eyes looking
            val y = board.standHeight(m.pos, m.baseMm, m.heightMm) + m.lift + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.4
            eye.project(V3(m.atX.toDouble(), y, m.atY.toDouble()), w.toDouble(), h.toDouble())?.let { blastBadge(b, Offset(it.x.toFloat(), it.y.toFloat() - 20.dp.toPx()), 9.dp.toPx()) }
        }
        // APP-182: the marks over the enemies, as on the table
        if (!hidden()) for ((id, open) in marks?.sees.orEmpty()) {
            val m = view.models.firstOrNull { it.id == id && it.alive && it.pos.x >= 0 } ?: continue
            val y = board.standHeight(m.pos, m.baseMm, m.heightMm) + m.lift + Geometry.eyeHeight(m.baseMm, m.heightMm) + 0.4
            eye.project(V3(m.atX.toDouble(), y, m.atY.toDouble()), w.toDouble(), h.toDouble())?.let { sightBadge(open, Offset(it.x.toFloat() - if (hits.any { b -> b.id == id }) 26.dp.toPx() else 0f, it.y.toFloat() - 16.dp.toPx()), 11.dp.toPx()) }
        }
        if (!hidden()) marks?.point?.let { (p, open) -> eye.project(V3(p.x + 0.5, lies(p), p.y + 0.5), w.toDouble(), h.toDouble())?.let { sightBadge(open, Offset(it.x.toFloat(), it.y.toFloat()), 11.dp.toPx()) } }
        for (f in foes.orEmpty()) if (f.id in targets) ring(f.foot.x, f.foot.y + 0.03, f.foot.z, f.width / 2 + 0.1, if (f.id == armed) P.gold else P.crimson)
        // APP-271, APP-278: the part under the crosshair, outlined where it is seen
        if (parts != null) { if (!hidden()) { val r = eye.right; drawSeenParts(parts, onPart) { x, y -> eye.project(parts.at.point(x.toDouble(), y.toDouble(), r), w.toDouble(), h.toDouble())?.let { Offset(it.x.toFloat(), it.y.toFloat()) } } } }
        else if (points != null) drawBodyPoints(points) { p -> eye.project(p, w.toDouble(), h.toDouble())?.let { Offset(it.x.toFloat(), it.y.toFloat()) } }
        // APP-203: the crosshair over all of it, coloured by what is under it, and below it (APP-271) what that is and how far
        drawAimAt(sight.takeIf { !hidden() }, plate, c, floor()?.dp?.toPx() ?: h)
    }
}

/** APP-102: how far from a small, far picture a tap in the Eye view still picks it. */
private val EYE_TOUCH = 20.dp

/** APP-165: how long, and in how many steps, a tap in the Eye view turns the view to centre the tapped point. */
private const val EYE_CENTRE_MS = 150L
private const val EYE_CENTRE_STEPS = 6

/**
 * APP-13 phase 4: a small 2D map in the Eye view: where the model stands, which way it looks and how wide, the models on the table and the aimed
 * cell. The ground is one bitmap pixel per cell, built once per board, so turning redraws only the wedge and the dots. It takes no touches.
 */
@Composable
private fun EyeInset(eye: tc.engine.play.EyeCamera, board: Board, view: ViewState, aimed: Pos?, range: Int?, ratio: Double, modifier: Modifier) {
    val ground = remember(board) {
        ImageBitmap(board.width, board.height).also { img ->
            val c = androidx.compose.ui.graphics.Canvas(img); val paint = Paint().apply { isAntiAlias = false }
            for (y in 0 until board.height) for (x in 0 until board.width) {
                val p = Pos(x, y)
                paint.color = if (board.at(p) == tc.engine.sim.Terrain.WALL) Color(0xFFC9CDD3)
                    else { val v = (44 + 18 * board.heightAt(p)).coerceIn(24, 150); Color(v, v, v + 8) }
                c.drawRect(Rect(x.toFloat(), y.toFloat(), x + 1f, y + 1f), paint)
            }
        }
    }
    val longest = 110.dp; val k = maxOf(board.width, board.height)
    Canvas(modifier.size(longest * (board.width.toFloat() / k), longest * (board.height.toFloat() / k)).border(1.dp, P.hair).clipToBounds()) {
        val cell = size.width / board.width
        drawImage(ground, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = 225 / 255f, filterQuality = FilterQuality.None)
        val o = Offset(eye.eye.x.toFloat() * cell, eye.eye.z.toFloat() * cell)
        // the field of view as wide as the screen shows it; as deep as the weapon reaches. Table yaw 0 looks down the map (+y), a canvas angle of 90 degrees.
        val half = degrees(kotlin.math.atan(kotlin.math.tan(JMath.toRadians(eye.fovDeg / 2)) * ratio)).toFloat()
        val r = (range ?: 24) * cell
        val mid = 90f - degrees(eye.yaw).toFloat()
        drawArc(P.gold.copy(alpha = 0.28f), mid - half, 2 * half, true, Offset(o.x - r, o.y - r), androidx.compose.ui.geometry.Size(2 * r, 2 * r))
        for (m in view.models) if (m.alive && m.pos.x >= 0) drawCircle(SideColors.of(m), 2.2.dp.toPx(), Offset(m.atX * cell, m.atY * cell))
        aimed?.let { drawCircle(P.gold, 3.5.dp.toPx(), Offset((it.x + 0.5f) * cell, (it.y + 0.5f) * cell), style = Stroke(1.5.dp.toPx())) }
        drawCircle(P.bone, 2.8.dp.toPx(), o)
    }
}

/**
 * APP-30 A2 (docs/plans/2026-12-12-3d-animations.md): the 2D map's effects for moves (footprints, dust, labels) and melee strikes (slashes, sparks,
 * cracks) drawn on the 3D table. The same drawing code as the 2D map (FxDraw.kt) runs in board space (FX_PX pixels per inch) through a
 * perspective transform that lays that space on a level plane of the table: the ground under the mover for a move, chest height of the striker
 * for a melee blow. The plane is exact for marks on the ground and close enough at chest height; ranged attacks and spells are APP-42 / APP-43.
 */
private fun DrawScope.drawTableFx(tc: TableCamera, board: Board, view: ViewState, fx: Fx, t: Float) {
    val m = fx.motion
    val (actorId, chest) = when (m) {
        is tc.engine.sim.Motion.Travel -> m.actor to false
        is tc.engine.sim.Motion.Strike -> if (m.fx.kind.ranged) return else m.actor to true
        else -> return
    }
    val a = view.models.firstOrNull { it.id == actorId } ?: return
    // APP-261: a mover at the height it is at by now, not at the one it is climbing to
    val feet = (m as? tc.engine.sim.Motion.Travel)?.let { FxPose.pose(a, view, it, t, board).y?.toDouble() } ?: (board.standHeight(a.pos, a.baseMm, a.heightMm) + a.lift).toDouble()
    val h = feet + if (chest) 0.6 * Geometry.bodyHeight(a.baseMm, a.heightMm) else 0.02
    // a 16" square round the actor, on the plane: its four corners on screen give the transform
    val cx = a.atX.toDouble(); val cz = a.atY.toDouble(); val r = 8.0
    val corners = listOf(cx - r to cz - r, cx + r to cz - r, cx + r to cz + r, cx - r to cz + r)
    val w = size.width.toDouble(); val hh = size.height.toDouble()
    val dst = FloatArray(8); val src = FloatArray(8)
    for ((i, c) in corners.withIndex()) {
        val q = tc.project(V3(c.first, h, c.second), w, hh) ?: return
        if (q.depth <= 0) return
        dst[2 * i] = q.x.toFloat(); dst[2 * i + 1] = q.y.toFloat()
        src[2 * i] = (c.first * FX_PX).toFloat(); src[2 * i + 1] = (c.second * FX_PX).toFloat()
    }
    val mat = fourPoints(src, dst) ?: return
    val paint = TextPen(bold = false, centred = false)
    drawIntoCanvas { cv ->
        cv.save(); cv.concat(mat)
        try {
            when (m) {
                is tc.engine.sim.Motion.Travel -> drawTravelFx(m, view, FX_PX, t, paint, board)
                is tc.engine.sim.Motion.Strike -> drawStrikeFx(m, view, FX_PX, t, paint)
                else -> {}
            }
        } finally { cv.restore() }
    }
}

/** Board-space pixels per inch for [drawTableFx]: the 2D effects are drawn at this cell size, then laid on the table. */
private const val FX_PX = 40f

private fun degrees(rad: Double) = rad / PI * 180.0

/**
 * The perspective transform that takes the four points [src] (x, y after one another) to [dst], for [androidx.compose.ui.graphics.Canvas.concat]; null when
 * there is none (three of the points in a line). Found by elimination from the eight equations the corners give.
 */
internal fun fourPoints(src: FloatArray, dst: FloatArray): Matrix? {
    // x' = (a x + b y + c) / (g x + h y + 1) and y' = (d x + e y + f) / (the same), a..h unknown
    val m = Array(8) { DoubleArray(9) }
    for (i in 0..3) {
        val x = src[2 * i].toDouble(); val y = src[2 * i + 1].toDouble()
        for (k in 0..1) {
            val to = dst[2 * i + k].toDouble(); val row = m[2 * i + k]
            row[3 * k] = x; row[3 * k + 1] = y; row[3 * k + 2] = 1.0
            row[6] = -x * to; row[7] = -y * to; row[8] = to
        }
    }
    for (c in 0..7) {
        val best = (c..7).maxBy { kotlin.math.abs(m[it][c]) }
        if (kotlin.math.abs(m[best][c]) < 1e-9) return null
        val row = m[best]; m[best] = m[c]; m[c] = row
        for (r in 0..7) if (r != c) { val k = m[r][c] / row[c]; if (k != 0.0) for (j in c..8) m[r][j] -= k * row[j] }
    }
    val d = DoubleArray(8) { m[it][8] / m[it][it] }
    // corners in a line press the square flat
    if (kotlin.math.abs(d[0] * (d[4] - d[5] * d[7]) - d[1] * (d[3] - d[5] * d[6]) + d[2] * (d[3] * d[7] - d[4] * d[6])) < 1e-9) return null
    val v = FloatArray(8) { d[it].toFloat() }
    // column by column, z left alone
    return Matrix(floatArrayOf(v[0], v[3], 0f, v[6], v[1], v[4], 0f, v[7], 0f, 0f, 1f, 0f, v[2], v[5], 0f, 1f))
}

/** APP-262: over the 3D table until its first picture is there (Android): the background with a word, in place of black. It takes every touch meant for the table. */
@Composable
internal fun HdCover() = Box(
    Modifier.fillMaxSize().background(P.bg).testTag("hd-cover").pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    contentAlignment = Alignment.Center,
) { Text(Tr.t("ui.game.settingUpTable"), color = P.bone, fontSize = 16.sp) }
