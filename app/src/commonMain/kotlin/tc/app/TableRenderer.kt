package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import tc.engine.play.EyeLines
import tc.engine.play.Faces
import tc.engine.play.Focus
import tc.engine.play.FocusPoint
import tc.engine.play.FocusSet
import tc.engine.play.FramePacer
import tc.engine.play.HeightCut
import tc.engine.play.ModelView
import tc.engine.play.Solids
import tc.engine.play.SpriteRows
import tc.engine.play.Standee
import tc.engine.play.TableCamera
import tc.engine.play.TableMeshes
import tc.engine.play.Trim
import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.time.TimeSource

/**
 * The HD-2D table (spike): Filament draws the table in 3D (lit, with shadows, bloom, fog and a vignette) and the models
 * as flat pictures standing on their cells, facing the camera. The Compose layer on top draws the highlights and takes the touches (HdBoard.kt).
 * Table units are inches; the whole scene is scaled to real size (an inch is 2.54 cm), so lights and shadows fall as on a miniature table.
 * All calls run on the main thread.
 * APP-120: the same code draws the table on Android and in the browser: [gpu] is Filament there (Gpu3d.kt), [sheets] the figures' art.
 */
internal class TableRenderer(private val gpu: Gpu3d, private val sheets: SheetSource) {
    // the table
    private var board: Board? = null
    private var terrain: Mesh? = null
    private val glowLights = ArrayList<GpuLight>()
    /** A fire's flame, standing at ([x], [ground], [z]) table inches; [alpha]: how much of it a see-through cut leaves (APP-50). */
    private class Ember(val node: GpuNode, val inst: GpuInstance, val x: Double, val ground: Double, val z: Double) { var alpha = 1f }
    private val embers = ArrayList<Ember>()

    // the models: one quad shared by every picture, a texture per kind of picture, an entity and material instance per model
    private val quad: GpuVertices
    private val quadOrder: GpuIndices
    private val textures = HashMap<String, GpuTexture>()
    private val emberTex: GpuTexture
    /** APP-171: the table's pixel-art surfaces, one layer each ([tc.engine.play.Surface]). */
    private val tilesTex: GpuTexture
    /** A model's picture, and its silhouette drawn where something hides it; [sheet] when the model has baked sprite art (APP-36). */
    private class Sprite(val node: GpuNode, val mi: GpuInstance, val ghost: GpuNode, val ghostMi: GpuInstance, var key: String, val sheet: SheetSprite? = null)

    // APP-36: baked unit sheets. A model with one gets its own quad (the frame is chosen by its UVs, so the material is unchanged and the
    // silhouette shares the frame) and a texture cut from its sheet, shared by models with the same sheet and kit. Others keep the placeholder.
    /** [w] x [h]: the frame's size in inches, so the figure in it stands as tall as the model (RULES-14, [SheetCut.frameInches]). */
    private class SheetSprite(val cut: SheetCut, val quad: GpuVertices, val w: Float, val h: Float) { var uvKey = -1L }
    private val cutTex = HashMap<String, Pair<SheetCut, GpuTexture>>()
    private val heading = HashMap<Int, Pair<Float, Float>>()
    // APP-143: the way each sheet model faces now, kept so it turns round only past the dead zone (SpriteRows.facesRight)
    private val facing = HashMap<Int, Boolean>()
    private val shownModels = HashMap<Int, ModelView>()
    private val sprites = HashMap<Int, Sprite>()
    private var standees: List<Standee> = emptyList()
    // A standee that changed spot glides there in a straight line over GLIDE_NS instead of jumping (APP-25, until the 3D animations, APP-30).
    private class Glide(val from: tc.engine.play.V3, val to: tc.engine.play.V3, val startNs: Long)
    private val glides = HashMap<Int, Glide>()
    private val shownFoot = HashMap<Int, tc.engine.play.V3>()

    // APP-30 A1: the action playing. The standees it touches (the mover, the striker, the target) take their pose from the same maths as the 2D
    // map (tc.engine.play.FxPose): they walk the path, lunge or kick back, are shoved, and fall when knocked Down. Everyone else stays put.
    private class Play(var fx: tc.engine.play.Fx, var startMs: Long, val board: tc.engine.sim.Board) {
        val id = fx.id; val motion = fx.motion
        /** How long the action itself takes at normal speed. */
        val ms = fx.actMs
        /**
         * How far into the action it is, in its normal time (APP-285); negative while its dice roll (APP-73: the standees play the action itself,
         * which starts once its Success Roll has landed; until then they hold their first pose).
         */
        fun now(): Long = fx.played(uptimeMillis() - startMs) - fx.waitMs
    }
    private var play: Play? = null
    private var playView: tc.engine.play.ViewState = tc.engine.play.ViewState.EMPTY
    // APP-30 A3: the tint a standee rests at (dimmed when Down or acted), so a hit flash can return to it; one pooled flash light
    private val restDim = HashMap<Int, Float>()
    private val flashed = HashSet<Int>()
    private var flashLight: GpuLight? = null
    private var lightOn = false
    // APP-30: how far each standee taken Out of Action has faded, as last sent to its material
    private val faded = HashMap<Int, Float>()

    private fun Play.involves(id: Int) = when (val m = motion) {
        is tc.engine.sim.Motion.Travel -> m.actor == id
        is tc.engine.sim.Motion.Strike -> m.actor == id || m.target == id
        else -> false
    }
    private fun Play.t(): Float = (now().toFloat() / maxOf(1, ms)).coerceIn(0f, 1f)

    /**
     * The action now playing ([fx] started at [startMs], [uptimeMillis]) and the view it plays in; null when nothing plays.
     * APP-45: a move whose wait the screen cut short (your own Move, Dash, Retreat or Charge after a 250 ms beat) keeps walking its path to the
     * end; before, the rest was a straight 300 ms glide that cut through walls. A play replaced by a newer one glides from where its standees are.
     */
    fun setMotion(fx: tc.engine.play.Fx?, startMs: Long?, view: tc.engine.play.ViewState, b: tc.engine.sim.Board) {
        playView = view
        val p = play
        if (fx == null || startMs == null) {
            // the cut move keeps walking only while its mover still ends where the path ends (an Undo moved it back: stop at once)
            val walking = (p?.motion as? tc.engine.sim.Motion.Travel)?.let { mv -> view.models.firstOrNull { it.id == mv.actor }?.pos == mv.path.last() } == true
            if (p != null && !walking) endPlay(p)
            return
        }
        if (p?.id == fx.id) { p.startMs = startMs; p.fx = fx; return }   // a tap that lands the dice moves the start, one that skips a followed shot the speed too
        if (p != null) endPlay(p)
        touch()
        play = Play(fx, startMs, b)
        playFx = fx
    }

    private fun endPlay(p: Play) {
        play = null; touch()
        if (p.t() >= 1f) return
        val now = nanoTime()
        for (st in standees) if (p.involves(st.id)) posed(st, p)?.let { (at, _) -> glides[st.id] = Glide(at, st.foot, now) }
    }

    /** Where a standee the play touches is drawn now, and how far it has fallen; null when the play does not touch it. */
    private fun posed(st: Standee, p: Play): Pair<tc.engine.play.V3, tc.engine.play.Pose>? {
        if (!p.involves(st.id)) return null
        val m = playView.models.firstOrNull { it.id == st.id } ?: return null
        val pose = tc.engine.play.FxPose.pose(m, playView, p.motion, p.t(), p.board)
        val f = tc.engine.play.TableSprites.standee(st.id, p.board, pose.x.toDouble(), pose.z.toDouble(), m.baseMm, up = m.pos.up).foot
        // APP-45: a mover's feet follow the ground along its path (ramps, climbs at the wall face, drops), and a FLYING model arcs over what it crosses
        // (APP-261: at walking pace, beside the wall)
        val y = pose.y?.toDouble() ?: f.y
        return tc.engine.play.V3(f.x, y + pose.lift, f.z) to pose
    }

    /** APP-30: thins a standee (and its see-through silhouette) as it leaves the table; sends nothing while nothing changes. */
    private fun fade(id: Int, gone: Float) {
        if ((faded[id] ?: 0f) == gone) return
        val s = sprites[id] ?: return
        if (s.sheet?.cut?.atlas?.animations?.containsKey("death") == true) return   // pixel art plays its own end
        s.mi.set("fade", gone); touch()
        playView.models.firstOrNull { it.id == id }?.let { ghostColour(s.ghostMi, it.mine, (1f - gone) * (thinned[id]?.second ?: 1f)) }
        if (gone == 0f) faded.remove(id) else faded[id] = gone
    }

    /** APP-100: the silhouettes thinned because the terrain in front is cut open instead (the sprite they were set on, and how much is left). */
    private val thinned = HashMap<Int, Pair<Sprite, Float>>()
    /** A model the cut opens for shows itself through the opening: its silhouette goes as the cut opens, and comes back as it closes. */
    private fun thinGhosts() {
        val open = cutPoints.mapNotNull { p -> p.id.takeIf { it >= 0 } }
        if (open.isEmpty() && thinned.isEmpty()) return
        for (id in (open + thinned.keys).distinct()) {
            val s = sprites[id]; val m = playView.models.firstOrNull { it.id == id }
            if (s == null || m == null) { thinned.remove(id); continue }
            val part = if (id in open) 1f - cut else 1f
            val was = thinned[id]
            if (if (was == null) part == 1f else was.first === s && was.second == part) continue
            ghostColour(s.ghostMi, m.mine, part * (1f - (faded[id] ?: 0f))); touch()
            if (part == 1f) thinned.remove(id) else thinned[id] = s to part
        }
    }

    private fun setOcclusion(on: Boolean) =
        gpu.occlusion(on, radius = 0.025f, intensity = 1.2f, power = 1.2f)

    /** The graphics card's name, on the web. */
    val card: String? get() = gpu.card
    /** APP-120: told when the table draws too slowly ([SpeedGuard]), where it must adapt ([Gpu3d.card]). */
    var onSlow: () -> Unit = {}
    private var speed = SpeedGuard()
    private var camShown: TableCamera? = null
    private var bloom = true
    private fun putBloom() = gpu.bloom(look?.bloom ?: bloom, strength = 0.22f, levels = look?.glowSteps ?: GLOW_STEPS)
    fun setBloom(on: Boolean) { if (on != bloom) { bloom = on; putBloom(); touch() } }

    val trial: GpuTrial? get() = gpu.trial
    /** APP-239: the look being timed, in place of the match's own (null: none); [SpeedGuard] rests meanwhile. */
    var look: TrialLook? = null
        set(v) { field = v; speed = SpeedGuard(); putSaver(); putBloom(); touch() }

    private var saver = false
    /** APP-206, the battery saver: fewer pixels ([Dials.SAVER_SCALE] each way) and no ambient occlusion. */
    fun setSaver(on: Boolean) {
        if (on == saver) return
        saver = on; touch()
        putSaver()
    }
    private fun putSaver() {
        gpu.resolution(if (saver && look == null) Dials.SAVER_SCALE else 1f)
        setOcclusion(look?.occlusion ?: !saver)
    }

    private fun ghostColour(mi: GpuInstance, mine: Boolean, part: Float) =
        if (mine) mi.set("color", 0.35f, 0.62f, 1f, 0.55f * part) else mi.set("color", 1f, 0.36f, 0.3f, 0.55f * part)

    /** Where standee [st] is drawn at [now]: on its way while it glides, else at its foot. */
    private fun footAt(st: Standee, now: Long): tc.engine.play.V3 {
        play?.let { p -> posed(st, p)?.let { (at, pose) -> fade(st.id, pose.gone); return at } }
        fade(st.id, 0f)
        val g = glides[st.id] ?: return st.foot
        val t = (now - g.startNs).toDouble() / GLIDE_NS
        if (t >= 1.0 || g.to != st.foot) { glides.remove(st.id); return st.foot }
        return g.from + (g.to - g.from) * t
    }
    private var tableCam: TableCamera? = null

    var width = 1; private set
    var height = 1; private set
    /** Frames drawn per second over the last second, for the on-screen counter: about 5 with nothing moving but the idles (APP-206). */
    var fps = 0f; private set
    var onResize: ((Int, Int) -> Unit)? = null
    /** APP-240: told once, when the first whole frame with the table in it, the figures that have art showing it, is done; once more after each [onLost]. */
    var onOpen: () -> Unit = {}
    /** APP-262: told when the table that showed is gone with its surface, or the app left the screen; not on the web, whose canvas keeps it. */
    var onLost: () -> Unit = {}
    private var opened = false
    /** APP-262: when the first whole frame was handed over, and since when one is waited for (0: not yet). */
    private var wholeAt = 0L
    private var openingAt = 0L
    private fun lost() {
        if (gpu.pieces) return
        wholeAt = 0L; openingAt = 0L
        if (opened) { opened = false; onLost() }
    }
    private fun open() { opened = true; gpu.opened(); onOpen(); if (gpu.pieces) newArt() }
    /** APP-240: told when the table could not be built in [Gpu3d.pieces]. */
    var onFail: (Throwable) -> Unit = {}
    private var frames = 0
    private var fpsSince = 0L
    private var running = true
    // APP-206: a frame is drawn only when the picture changed (before, only the Eye view rested, APP-13): whatever changes it calls touch()
    private val pacer = FramePacer()
    private fun touch() = pacer.touch()
    /** The activity is on screen; while it is not, or the surface is gone, no frame callback is posted. */
    private var shown = true
    private var posted = false
    private var started = false
    /** Something moved in the frame before: the pictures are placed once more, where they came to rest. */
    private var wasMoving = false
    /** The camera moved without turning the pictures to it yet ([aim]). */
    private var faceDue = false
    private var idleShown = 0

    private fun schedule() {
        if (posted || !running || !shown || !gpu.hasSurface) return
        posted = true
        gpu.nextFrame(::frame)
    }
    /** Starts drawing again after a pause; the counter starts over, so the pause does not count. */
    private fun wake() { frames = 0; fpsSince = 0L; touch(); schedule() }
    fun setShown(on: Boolean) { if (on != shown) { shown = on; if (on) wake() else lost() } }

    init {
        step("table's surfaces")
        tilesTex = gpu.tiles()

        step("sky and lights")
        gpu.sky(0.018f, 0.015f, 0.013f)
        // a cool sky fill, so the shade is blue-grey and the sun warm
        gpu.ambient(Dials.AMBIENT_R, Dials.AMBIENT_G, Dials.AMBIENT_B)
        gpu.sun(1.0f, 0.84f, 0.64f, Dials.SUN_LUX, -0.55f, -0.62f, -0.35f, angularRadius = 1.9f, shadowMap = 2048, constantBias = 0.0005f, normalBias = 1f)

        // exposure 1 (aperture f/8, 1 s, ISO 7680): light values are plain multipliers
        gpu.exposure(Dials.APERTURE, 1f, 1.2f * Dials.APERTURE * Dials.APERTURE * 100f)

        step("post-processing")
        gpu.grading(contrast = 1.1f, saturation = 1.08f, vibrance = 1.1f)
        putBloom()
        // APP-213: no depth of field. Focused on the ground, it blurred the models standing on platforms
        gpu.vignette(midPoint = 0.6f, feather = 0.65f, roundness = 0.6f, 0.03f, 0.02f, 0.015f)
        gpu.fog(density = 0.09f, maxOpacity = 0.35f, 0.55f, 0.46f, 0.36f, height = -0.05f, heightFalloff = 2f, distance = 0.6f)
        setOcclusion(true)

        // the picture quad: 1 x 1, standing on its bottom edge, centred across; uv v = 1 at the top (v = 0 at the top showed the pictures upside down)
        step("picture quad")
        quad = gpu.vertices(4, VertexLayout.PICTURE)
        quad.set(0, gpu.pack(floatArrayOf(-0.5f, 0f, 0f, 0.5f, 0f, 0f, 0.5f, 1f, 0f, -0.5f, 1f, 0f)))
        quad.set(1, gpu.pack(floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)))
        quadOrder = gpu.indices(6, gpu.pack(intArrayOf(0, 1, 2, 0, 2, 3)))
        step("textures")
        emberTex = gpu.texture(emberPicture(), mipmaps = true)

        gpu.onSurface = { lost(); wake() }
        gpu.onResize = { w, h ->
            width = maxOf(1, w); height = maxOf(1, h); touch()
            tableCam?.let { applyCamera(it) }
            onResize?.invoke(width, height)
        }
    }

    private fun frame(now: Long) {
        posted = false
        schedule()
        if (!posted) return
        // APP-262: open once the first whole picture is done, and after OPEN_LIMIT_NS whatever it says; until then it goes on drawing
        if (!opened && !gpu.pieces) {
            if (openingAt == 0L) openingAt = now
            if (wholeAt != 0L && gpu.pictured() || now - openingAt >= OPEN_LIMIT_NS) open() else if (wholeAt != 0L) touch()
        }
        if (!gpu.canDraw || pacer.tooSoon(now)) return
        if (!started) { started = true; step("first frame") }
        onPlay?.let { tell -> val p = play; tell(p?.id, p?.t() ?: 1f) }
        play?.let { if (it.t() >= 1f) play = null }
        if (follow != null) tableCam?.let { applyCamera(it) }
        if (play == null) playFx = null
        // at rest the pictures are looked at again only when an idle changes frame, all on the same tick (SpriteRows.atRest)
        val clock = SpriteRows.idleClock(uptimeMillis())
        val idle = sprites.values.sumOf { s -> s.sheet?.let { SpriteRows.idleTick(it.cut.atlas, clock) } ?: 0 } + (ghostSheet?.let { SpriteRows.idleTick(it.cut.atlas, clock) } ?: 0)
        if (moving() || wasMoving || faceDue || idle != idleShown) { idleShown = idle; faceDue = false; tableCam?.let { faceCamera(it) } }
        wasMoving = moving()
        val cutWas = cut
        moveCeiling(now / 1_000_000L)
        updateCut(now / 1_000_000L)
        if (wasMoving || cut != cutWas) touch()
        // APP-240: not before the table is there: that frame sets the graphics card compiling, and by then the page has drawn its own layer, whose shaders would wait behind
        if ((terrain != null || !gpu.pieces) && pacer.shouldDraw(now) && gpu.draw(now)) {
            pacer.drawn(now); frames++
            if (!opened && terrain != null && firstArt.isEmpty() && standees.all { it.id in sprites }) {
                if (wholeAt == 0L) wholeAt = now
                if (gpu.pictured()) open()
            }
            if (opened && gpu.card != null && look == null && speed.drawn(now, wasMoving || tableCam != camShown)) onSlow()
            camShown = tableCam
        }
        if (fpsSince == 0L) fpsSince = now
        if (now - fpsSince >= 1_000_000_000L) { fps = frames * 1e9f / (now - fpsSince); frames = 0; fpsSince = now }
    }

    private fun moving() = follow != null || play != null || glides.isNotEmpty() || flashed.isNotEmpty() || lightOn || shotShown.isNotEmpty() || landingShown

    // ------------------------------------------------------------------ meshes

    /** A mesh of its own in the scene, with all it is made of. */
    private class Mesh(val vertices: GpuVertices, val order: GpuIndices, val inst: GpuInstance, val node: GpuNode)

    /** Puts a mesh in table inches in the scene: its buffers as [layout] has them, [order] its triangles. */
    private fun mesh(layout: VertexLayout, count: Int, buffers: List<GpuData>, corners: Int, order: GpuData, inst: GpuInstance, box: GpuBox, priority: Int = 4, shadows: Boolean = false): Mesh {
        val v = gpu.vertices(count, layout)
        buffers.forEachIndexed { i, d -> v.set(i, d) }
        val o = gpu.indices(corners, order)
        val n = gpu.node(v, o, inst, box, priority, casts = shadows, receives = shadows)
        n.place(scaleOnly()); n.show()
        return Mesh(v, o, inst, n)
    }
    /** A see-through mesh with a colour ([col], premultiplied, as transparent materials want) at each corner; the higher its [priority] the later it is drawn, so above the others. */
    private fun veil(pos: FloatArray, col: FloatArray, order: IntArray, box: GpuBox, priority: Int): Mesh =
        mesh(VertexLayout.COLOURED, pos.size / 3, listOf(gpu.pack(pos), gpu.pack(col)), order.size, gpu.pack(order), gpu.instance(GpuMaterial.HIGHLIGHT), box, priority)
    /** Everything on the table of [b] is inside this. */
    private fun box(b: Board): GpuBox { val w = b.width.toFloat(); val h = b.height.toFloat(); return GpuBox(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1) }
    private fun drop(m: Mesh?) { if (m != null) { gpu.destroy(m.node); gpu.destroy(m.inst); gpu.destroy(m.vertices); gpu.destroy(m.order) } }
    /** A picture standing on the table (made hidden), its corners in [corners]. */
    private fun picture(inst: GpuInstance, corners: GpuVertices = quad, priority: Int = 4, casts: Boolean = false): GpuNode = gpu.node(corners, quadOrder, inst, PICTURE_BOX, priority, casts)

    // ------------------------------------------------------------------ the table

    private var batteriesFired = emptySet<Pos>()
    /** APP-204: the cells drawn without their obstacle while the Eye view is open ([tc.engine.play.EyeCamera.leftOut]). */
    private var leftOut = emptySet<Pos>()
    /** APP-257: the lines to the target aimed at in the Eye view, and the scatter out of the picture on the screen because they were in the way of all of them. */
    private var aimed: EyeLines? = null
    private var aside = emptySet<Trim>()
    /** APP-257: the corners and triangles of the table asked for last with nothing aside, to choose from when only the target changes; null until it is built. */
    private var whole: Faces? = null
    /** Which table was asked for last: a mesh that comes back for an older one is dropped. */
    private var asked = 0

    /** A table's mesh, ready to hand to the GPU. */
    private class Ready(val m: tc.engine.play.TableMesh, val buffers: List<GpuData>, val order: GpuData, /** APP-257 */ val whole: Faces? = null, val aside: Set<Trim> = emptySet())
    private fun pack(m: tc.engine.play.TableMesh, whole: Faces? = null, aside: Set<Trim> = emptySet()) = Ready(m, listOf(gpu.pack(m.positions), gpu.packNormals(m.normals), gpu.pack(m.colors), gpu.pack(m.surfaces)), gpu.pack(m.indices), whole, aside)
    /** APP-257: what goes so that the target shows; the decks are a mesh of their own, so they are looked at too. */
    private fun inTheWay(b: Board, over: Set<Pos>, lines: EyeLines?, whole: Faces, cut: HeightCut): Set<Trim> =
        lines?.aside(listOfNotNull(whole, if (b.decks.isEmpty()) null else TableMeshes.decks(b, over) { cut.deckShown(b, it) }.faces)) ?: emptySet()

    private fun ready(b: Board, fired: Set<Pos>, over: Set<Pos>, lines: EyeLines?, cut: HeightCut): Ready {
        val t0 = nanoTime()
        val m = timedPart("mesh") { TableMeshes.build(b, decks = false, fired, over) }; val whole = m.faces
        val aside = inTheWay(b, over, lines, whole, cut)
        return packed(if (aside.isEmpty()) m else TableMeshes.build(b, decks = false, fired, over, aside), over, t0, whole, aside)
    }
    private fun packed(m: tc.engine.play.TableMesh, over: Set<Pos>, t0: Long, whole: Faces, aside: Set<Trim>): Ready {
        val n = m.vertexCount; val t1 = nanoTime()
        return pack(m, whole, aside).also { step("table mesh: $n vertices, ${over.size} cells looked over, ${aside.size} things aside, built in ${(t1 - t0) / 1_000_000} ms, packed in ${(nanoTime() - t1) / 1_000_000} ms") }
    }

    /**
     * Builds the table's mesh; a new board (fire, an altar) rebuilds it, and so does a gun battery firing (APP-160). Its decks are
     * a mesh of their own, which shows as far as [setCut] says.
     * APP-204: opening the Eye view, closing it or moving its eye changes [over]; that mesh is built off the frame loop, the old one showing until it is ready.
     * APP-257: so is one without what hides the target [lines] go to, when there is such a thing; another target alone builds nothing unless that set changes.
     */
    fun setBoard(b: Board, fired: Set<Pos> = emptySet(), over: Set<Pos> = emptySet(), lines: EyeLines? = null) {
        val same = b === board && fired == batteriesFired
        if (same && over == leftOut) {
            if (lines == aimed) return
            aimed = lines
            whole?.let { aimAt(b, fired, over, lines, it); return }       // else the table asked for is not there yet: ask again, with this target
        }
        // what lies on the table follows its drawn tops
        if (over != leftOut) { marksKey = Any(); rangesKey = Any(); discsKey = null }
        board = b; batteriesFired = fired; leftOut = over; aimed = lines; whole = null
        val turn = ++asked; val cut = heightCut
        if (gpu.pieces) { step("table mesh"); inSteps(b, fired, over, turn, lines, cut); return }
        if (!same || terrain == null) { clearTerrain(); step("table mesh"); putTerrain(b, ready(b, fired, over, lines, cut)); return }
        gpu.work({ ready(b, fired, over, lines, cut) }) { r ->
            r.onFailure { log3d("table mesh failed", it) }
            if (turn == asked) r.onSuccess { clearTerrain(); putTerrain(b, it) }
        }
    }

    /** APP-257: another target over the same table [whole]: it is built again only when other things than now are in the way. */
    private fun aimAt(b: Board, fired: Set<Pos>, over: Set<Pos>, lines: EyeLines?, whole: Faces) {
        val turn = ++asked; val cut = heightCut
        if (lines == null && aside.isEmpty()) return
        gpu.work({ if (turn == asked) inTheWay(b, over, lines, whole, cut) else null }) { r ->
            r.onFailure { log3d("what hides the target failed", it) }
            val to = r.getOrNull()
            if (turn != asked || to == null || to == aside) return@work
            if (gpu.pieces) { inSteps(b, fired, over, turn, lines, cut, whole, to); return@work }
            gpu.work({ val t0 = nanoTime(); if (turn == asked) packed(timedPart("mesh") { TableMeshes.build(b, decks = false, fired, over, to) }, over, t0, whole, to) else null }) { r2 ->
                r2.onFailure { log3d("table mesh failed", it) }
                if (turn == asked) r2.getOrNull()?.let { clearTerrain(); putTerrain(b, it) }
            }
        }
    }

    /** APP-240: the mesh of [b] a step at a time, then on the screen in place of the one there; dropped when another table is asked for meanwhile. APP-257: without [gone], chosen from [from], or, with none given, once more without what turns out to be in the way. */
    private fun inSteps(b: Board, fired: Set<Pos>, over: Set<Pos>, turn: Int, lines: EyeLines?, cut: HeightCut, from: Faces? = null, gone: Set<Trim> = emptySet()) {
        val steps = TableMeshes.parts(b, decks = false, fired, over, gone).iterator(); val t0 = nanoTime()
        var m: tc.engine.play.TableMesh? = null
        fun <T> piece(make: () -> T?, done: (T) -> Unit) = gpu.work({ if (turn == asked) make() else null }) { r ->
            r.onFailure { log3d("table mesh failed", it); if (terrain == null && turn == asked) onFail(it) }
            if (turn == asked) r.getOrNull()?.let(done)
        }
        repeat(TableMeshes.steps(b)) { piece({ timedPart("mesh") { steps.next() } }) { m = it } }
        fun put(whole: Faces?) = piece({ m?.let { packed(it, over, t0, whole ?: it.faces, gone) } }) { clearTerrain(); putTerrain(b, it); newArt() }
        if (from != null || lines == null) { put(from); return }
        piece({ m?.faces?.let { it to inTheWay(b, over, lines, it, cut) } }) { (all, to) -> if (to.isEmpty()) put(all) else inSteps(b, fired, over, turn, lines, cut, all, to) }
    }

    /** Puts a built mesh on the screen, with its fires and lava. */
    private fun putTerrain(b: Board, r: Ready) {
        touch()
        val m = r.m; whole = r.whole; aside = r.aside
        terrain = timedPart("terrain") { lay(b, r) }
        groundSolids = m.solids
        settle(b)
        step("table on screen; ${m.glows.size} glows")

        setSmoke(b)

        // fire and lava: a warm light and a glowing ember on each (a few lights at most: they are the dearest thing on a phone)
        for ((i, p) in m.glows.withIndex()) {
            if (i < MAX_GLOW_LIGHTS && i % 2 == 0) {
                glowLights += gpu.light(1f, 0.55f, 0.2f, Dials.FIRE_LUMENS, falloff = 0.16f,
                    ((p.x + 0.5) * INCH).toFloat(), ((b.groundAt(p) + 0.6) * INCH).toFloat(), ((p.y + 0.5) * INCH).toFloat())
            }
            val inst = gpu.instance(GpuMaterial.SPRITE).apply { set("tex", emberTex, GpuSampler.SMOOTH); set("tint", 6f, 2.6f, 0.9f, 1f) }
            embers += Ember(picture(inst).also { it.show() }, inst, p.x + 0.5, b.groundAt(p).toDouble(), p.y + 0.5)
        }
        tableCam?.let { faceCamera(it) }
    }

    /** A piece of the terrain in the scene; [slice]: the faces where it is cut (APP-246). */
    private fun lay(b: Board, r: Ready, slice: Boolean = false): Mesh {
        val mi = gpu.instance(GpuMaterial.TERRAIN).apply {
            set("tiles", tilesTex, GpuSampler.TILES)
            set("roughness", 0.85f); set("cut", 0f); set("camPos", 0f, 0f, 0f); set("slice", if (slice) 1f else 0f)
            setMatrix("focus", FloatArray(16))
        }
        sentCut = null; sentFocus = null; sentCeiling = null   // the new piece is told with the next frame
        return mesh(VertexLayout.TERRAIN, r.m.vertexCount, r.buffers, r.m.indices.size, r.order, mi, box(b), shadows = true)
    }
    /** Tells every piece of the terrain. */
    private inline fun onTerrain(tell: (GpuInstance) -> Unit) { terrain?.let { tell(it.inst) }; decksMesh?.let { tell(it.inst) }; slices?.let { tell(it.inst) } }

    private fun clearTerrain() {
        drop(terrain); terrain = null; groundSolids = null
        drop(decksMesh); decksMesh = null; drop(slices); slices = null; coming = null; cutTurn++
        clearSmoke()
        for (l in glowLights) gpu.destroy(l)
        glowLights.clear()
        for (e in embers) { gpu.destroy(e.node); gpu.destroy(e.inst) }
        embers.clear()
    }

    // ------------------------------------------------------------------ the terrain above the selected unit (APP-246)

    /** What shows, and what goes with it: the decks still there and the faces where the rest is cut. */
    private class CutParts(val cut: HeightCut, val decks: Ready?, val slices: Ready?)
    private var heightCut = HeightCut.NONE
    private var groundSolids: Solids? = null
    private var decksMesh: Mesh? = null
    private var slices: Mesh? = null
    /** Which cut was asked for last. */
    private var cutTurn = 0
    /** The cut the table is on its way to; its [slices], and where the ceiling goes down its decks, show once it is there. */
    private var coming: CutParts? = null
    private var ceilLow = OPEN_SKY
    private var ceilHigh = OPEN_SKY
    /** How much of the terrain between the two ceilings shows, and whether it is on its way out. */
    private var ceilFade = 1f
    private var goingDown = false
    private var ceilAtMs = 0L
    private var sentCeiling: Any? = null

    private fun parts(b: Board, ground: Solids, cut: HeightCut, over: Set<Pos>): CutParts {
        val decks = if (b.decks.isEmpty()) null else TableMeshes.decks(b, over) { cut.deckShown(b, it) }.takeIf { it.vertexCount > 0 }
        val faces = cut.ceiling?.let { TableMeshes.caps(b, listOfNotNull(ground, decks?.solids), it, over) }?.takeIf { it.vertexCount > 0 }
        return CutParts(cut, decks?.let(::pack), faces?.let(::pack))
    }

    /**
     * APP-246: slices the terrain off at the ceiling of [cut], for the eye only. What goes dissolves over [CEILING_MS] and then its flat faces show; what comes back
     * takes their place at once and fills in. The decks and the faces are built off the frame loop, and the change starts when they are there.
     */
    fun setCut(cut: HeightCut) {
        if (cut == heightCut) return
        heightCut = cut; touch()
        // what lies on the table follows the tops that show
        marksKey = Any(); rangesKey = Any(); objectivesKey = Any(); discsKey = null; faceDue = true
        val b = board ?: return; val ground = groundSolids ?: return; val over = leftOut; val turn = ++cutTurn
        gpu.work({ if (turn == cutTurn) timedPart("cut") { parts(b, ground, cut, over) } else null }) { r ->
            r.onFailure { log3d("the cut table failed", it) }
            if (turn == cutTurn) r.getOrNull()?.let { change(b, it) }
        }
    }

    private fun change(b: Board, to: CutParts) {
        val from = if (coming != null && !goingDown) ceilHigh else ceilLow; val dest = to.cut.metres()
        drop(slices); slices = null
        goingDown = dest < from; coming = to; ceilAtMs = 0L; touch()
        ceilLow = minOf(from, dest); ceilHigh = maxOf(from, dest); ceilFade = if (goingDown) 1f else 0f
        if (from == dest) { arrive(b, to); return }
        if (!goingDown) putDecks(b, to)
    }
    private fun putDecks(b: Board, p: CutParts) { drop(decksMesh); decksMesh = p.decks?.let { lay(b, it) } }
    private fun arrive(b: Board, p: CutParts) {
        if (goingDown || ceilLow == ceilHigh) putDecks(b, p)
        slices = p.slices?.let { lay(b, it, slice = true) }
        coming = null; ceilLow = p.cut.metres(); ceilHigh = ceilLow; ceilFade = 1f; touch()
    }
    /** A table that has just been put up is cut from the start. */
    private fun settle(b: Board) {
        cutTurn++
        ceilLow = heightCut.metres(); ceilHigh = ceilLow
        arrive(b, parts(b, groundSolids ?: return, heightCut, leftOut))
    }
    private fun moveCeiling(nowMs: Long) {
        val to = coming ?: return; val b = board ?: return
        val dt = if (ceilAtMs == 0L) 0L else (nowMs - ceilAtMs).coerceIn(0L, 100L)
        ceilAtMs = nowMs; touch()
        ceilFade = (ceilFade + (if (goingDown) -dt else dt) / CEILING_MS).coerceIn(0f, 1f)
        if (ceilFade == (if (goingDown) 0f else 1f)) arrive(b, to)
    }
    /** The ceiling in metres, a hair over the slice, so that ground exactly as high stays whole. */
    private fun HeightCut.metres(): Float = ceiling?.let { ((it + 0.02) * INCH).toFloat() } ?: OPEN_SKY
    private fun emberFoot(e: Ember): Double = heightCut.ceiling?.let { minOf(e.ground, it.toDouble()) } ?: e.ground

    // ------------------------------------------------------------------ smoke (APP-228)

    private var smoke: tc.engine.play.SmokeMesh? = null
    private var smokeKey: Any? = null
    private var smokeMesh: Mesh? = null

    /** The table's smoke clouds as a grey haze that veils what stands behind them; it goes with the terrain ([clearTerrain]). */
    private fun setSmoke(b: Board) {
        val m = tc.engine.play.SmokeMesh.of(b)
        if (m.faces.isEmpty()) return
        smoke = m; smokeKey = eyeCam?.eye ?: Unit
        // see-through, so drawn after the figures; before the rings (5) and the marks (6, 7), which stay above it
        smokeMesh = veil(m.positions(eyeCam != null), smokeColours(m), m.indices(), box(b), priority = 4)
    }

    /** Fills in the smoke's corners: a haze over the table, a wall in the Eye view. Done again only when that view opens, closes or its eye moves. */
    private fun shadeSmoke() {
        val m = smoke ?: return; val mesh = smokeMesh ?: return
        val eye = eyeCam?.eye; val key = eye ?: Unit
        if (key == smokeKey) return
        smokeKey = key
        mesh.vertices.set(0, gpu.pack(m.positions(eye != null)))
        mesh.vertices.set(1, gpu.pack(smokeColours(m)))
    }

    private fun smokeColours(m: tc.engine.play.SmokeMesh): FloatArray {
        val a = m.alphas(eyeCam?.eye); val col = FloatArray(a.size * 4)
        for (i in a.indices) {
            val light = if (m.faces[i / 4].isTop) Dials.SMOKE_TOP else 1f
            for (k in 0..2) col[i * 4 + k] = SMOKE[k] * Dials.SMOKE_LIGHT * light * a[i]   // premultiplied, as transparent materials want
            col[i * 4 + 3] = a[i]
        }
        return col
    }

    private fun clearSmoke() { drop(smokeMesh); smokeMesh = null; smoke = null; smokeKey = null }

    // ------------------------------------------------------------------ the quarters of a Smokescreen (RULES-22)

    private var hazeKey: List<tc.engine.sim.SmokeQuarter> = emptyList()
    private var hazeBoard: Board? = null
    private var haze: Mesh? = null

    /** Lays the haze of [quarters] over the table, knee high and faint: it is seen through, in the Eye view too. Built again only when the quarters or the table change. */
    fun setHaze(quarters: List<tc.engine.sim.SmokeQuarter>, b: Board) {
        if (quarters == hazeKey && (b === hazeBoard || quarters.isEmpty())) return
        hazeKey = quarters; hazeBoard = b
        clearHaze(); touch()
        haze = hazeMesh(tc.engine.play.SmokeHaze.of(b, quarters), SMOKE, b)
    }

    private fun hazeMesh(m: tc.engine.play.SmokeHaze, colour: FloatArray, b: Board): Mesh? {
        if (m.vertexCount == 0) return null
        val col = FloatArray(m.vertexCount * 4)
        for (i in 0 until m.vertexCount) {
            val a = m.alphas[i]
            for (k in 0..2) col[i * 4 + k] = colour[k] * Dials.SMOKE_LIGHT * a   // premultiplied, as transparent materials want
            col[i * 4 + 3] = a
        }
        return veil(m.positions, col, m.indices(), box(b), priority = 4)
    }

    private fun clearHaze() { drop(haze); haze = null }

    // ------------------------------------------------------------------ the Gas Clouds (SCENARIOS-28)

    private var gasKey: List<Pair<Double, Double>> = emptyList()
    private var gasBoard: Board? = null
    private var gas: Mesh? = null

    /** Lays the gas of the Gas Clouds round [centres] (inches) over the table: the haze of a Smokescreen in a sickly green, thicker towards the middle. */
    fun setGas(centres: List<Pair<Double, Double>>, b: Board) {
        if (centres == gasKey && (b === gasBoard || centres.isEmpty())) return
        gasKey = centres; gasBoard = b
        drop(gas); gas = null; touch()
        if (centres.isNotEmpty()) gas = hazeMesh(tc.engine.play.SmokeHaze.gas(b, centres, tc.engine.sim.GAS_REACH), GAS, b)
    }

    // ------------------------------------------------------------------ highlights

    /**
     * A highlighted cell: its colour (sRGB, 0..1) and how strongly it is filled. `edges` says which sides get an outline (1 north, 2 south, 4 west,
     * 8 east): a reach region outlines only its border, so it reads as one shape rather than a grid of tiles. `strike`: a diagonal bar across the cell
     * (MOVE-13, a climb not allowed).
     */
    class Mark(val pos: Pos, val r: Float, val g: Float, val b: Float, val fill: Float, val edges: Int = 15, val strike: Boolean = false)

    private var marksKey: Any? = null
    private var highlights: Mesh? = null

    /**
     * Lays the highlighted cells on the table as part of the 3D scene, so walls and raised ground in front of them hide them (drawn flat over the
     * picture they showed through everything). `key` says when the marks changed; the mesh is rebuilt only then.
     */
    fun setHighlights(key: Any, marks: List<Mark>, b: Board) {
        if (key == marksKey && b === board) return
        marksKey = key; touch()
        clearHighlights()
        if (marks.isEmpty()) return
        val pos = ArrayList<Float>(); val col = ArrayList<Float>(); val idx = ArrayList<Int>()
        fun lin(v: Float) = v.toDouble().pow(2.2).toFloat()
        fun quad(x0: Double, z0: Double, x1: Double, z1: Double, y: Double, m: Mark, a: Float) {
            val base = pos.size / 3
            for ((x, z) in listOf(x0 to z0, x1 to z0, x1 to z1, x0 to z1)) {
                pos += x.toFloat(); pos += y.toFloat(); pos += z.toFloat()
                col += lin(m.r) * a; col += lin(m.g) * a; col += lin(m.b) * a; col += a     // premultiplied, as transparent materials want
            }
            idx += base; idx += base + 1; idx += base + 2; idx += base; idx += base + 2; idx += base + 3
        }
        for (m in marks) {
            if (!b.inBounds(m.pos)) continue
            val y = heightCut.top(b, m.pos, leftOut) + 0.04
            val x0 = m.pos.x.toDouble(); val z0 = m.pos.y.toDouble(); val x1 = x0 + 1; val z1 = z0 + 1
            quad(x0, z0, x1, z1, y, m, m.fill)
            // the outline: strips along the sides in `edges` (a region's border)
            val a = 0.75f; val t = 0.07
            val n = m.edges and 1 != 0; val so = m.edges and 2 != 0; val w = m.edges and 4 != 0; val ea = m.edges and 8 != 0
            if (n) quad(x0, z0, x1, z0 + t, y + 0.005, m, a)
            if (so) quad(x0, z1 - t, x1, z1, y + 0.005, m, a)
            if (w) quad(x0, z0 + (if (n) t else 0.0), x0 + t, z1 - (if (so) t else 0.0), y + 0.005, m, a)
            if (ea) quad(x1 - t, z0 + (if (n) t else 0.0), x1, z1 - (if (so) t else 0.0), y + 0.005, m, a)
            if (m.strike) {
                // a bar from the south-west corner to the north-east one, wound as `quad` is
                val e = 0.18; val hw = 0.05
                val ax = x0 + e; val az = z1 - e; val bx = x1 - e; val bz = z0 + e
                val base = pos.size / 3
                for ((x, z) in listOf(ax - hw to az - hw, bx - hw to bz - hw, bx + hw to bz + hw, ax + hw to az + hw)) {
                    pos += x.toFloat(); pos += (y + 0.006).toFloat(); pos += z.toFloat()
                    col += lin(m.r) * 0.85f; col += lin(m.g) * 0.85f; col += lin(m.b) * 0.85f; col += 0.85f
                }
                idx += base; idx += base + 1; idx += base + 2; idx += base; idx += base + 2; idx += base + 3
            }
        }
        highlights = veil(pos.toFloatArray(), col.toFloatArray(), idx.toIntArray(), box(b), priority = 6)
    }

    private fun clearHighlights() { drop(highlights); highlights = null }

    // ------------------------------------------------------------------ ranges (MOVE-14)

    /** A range laid on the table: its border loops, its colour (sRGB, 0..1), how strongly it is filled, and whether the border is dashed. */
    class Range(val loops: List<List<tc.engine.sim.Pt>>, val r: Float, val g: Float, val b: Float, val fill: Float, val dashed: Boolean)

    private var rangesKey: Any? = null
    private var rangeBoard: Board? = null
    private var rangeMesh: Mesh? = null

    /** MOVE-14: lays the ranges on the table in the 3D scene, so walls hide them ([setHighlights]); one mesh, rebuilt only when `key` changes. */
    fun setRanges(key: Any?, ranges: List<Range>, b: Board) {
        if (key == rangesKey && b === rangeBoard) return
        rangesKey = key; rangeBoard = b; touch()
        clearRanges()
        // a border that runs on the table's edge takes the height of the cell inside it
        val inside = { p: Pos -> Pos(p.x.coerceIn(0, b.width - 1), p.y.coerceIn(0, b.height - 1), p.up).let { if (b.inBounds(it)) it else it.flat } }
        val top = { p: Pos -> heightCut.top(b, inside(p), leftOut) }
        val fills = ranges.map { tc.engine.play.RangeShape.fill(it.loops, top) }
        val edges = ranges.map { tc.engine.play.RangeShape.border(it.loops, 0.07, it.dashed, { p -> heightCut.isCut(b, inside(p)) }, top) }
        val quads = fills.sumOf { it.size / 5 } + edges.sumOf { it.size / 9 }
        if (quads == 0) return
        val pos = FloatArray(quads * 12); val col = FloatArray(quads * 16); val idx = IntArray(quads * 6)
        var pv = 0; var cv = 0; var iv = 0
        fun lin(v: Float) = v.toDouble().pow(2.2).toFloat()
        fun at(x: Double, y: Double, z: Double) { pos[pv++] = x.toFloat(); pos[pv++] = y.toFloat(); pos[pv++] = z.toFloat() }
        fun close(m: Range, a: Float) {
            val first = pv / 3 - 4
            repeat(4) { col[cv++] = lin(m.r) * a; col[cv++] = lin(m.g) * a; col[cv++] = lin(m.b) * a; col[cv++] = a }   // premultiplied, as transparent materials want
            for (k in intArrayOf(0, 1, 2, 0, 2, 3)) idx[iv++] = first + k
        }
        for ((i, m) in ranges.withIndex()) {
            val f = fills[i]; val e = edges[i]
            for (q in f.indices step 5) {
                val y = f[q + 4] + 0.04
                at(f[q], y, f[q + 1]); at(f[q + 2], y, f[q + 1]); at(f[q + 2], y, f[q + 3]); at(f[q], y, f[q + 3]); close(m, m.fill)
            }
            for (q in e.indices step 9) { for (k in 0 until 8 step 2) at(e[q + k], e[q + 8] + 0.046, e[q + k + 1]); close(m, 0.85f) }
        }
        rangeMesh = veil(pos, col, idx, box(b), priority = 6)
    }

    private fun clearRanges() { drop(rangeMesh); rangeMesh = null }

    // ------------------------------------------------------------------ the border of what scores (APP-242)

    /** The border round an area that scores at the end of the Turn, in a colour (sRGB, 0..1). [held]: a side would score more from it now: solid and wide, else dashed. */
    class ObjectiveRing(val area: Set<Pos>, val r: Float, val g: Float, val b: Float, val held: Boolean)

    private var objectivesKey: Any? = null
    private var objectivesBoard: Board? = null
    private var objectivesMesh: Mesh? = null

    /** APP-242: lays the rings on the ground in the 3D scene, so walls hide them ([setHighlights]); one mesh, rebuilt only when `key` changes. */
    fun setObjectives(key: Any?, rings: List<ObjectiveRing>, board: Board) {
        if (key == objectivesKey && board === objectivesBoard) return
        objectivesKey = key; objectivesBoard = board; touch()
        clearObjectives()
        val strips = rings.map { m -> tc.engine.play.RangeShape.around(m.area, if (m.held) 0.16 else 0.09, !m.held) { p -> if (board.inBounds(p)) heightCut.top(board, p, leftOut) else null } }
        val quads = strips.sumOf { it.size / 9 }
        if (quads == 0) return
        val pos = FloatArray(quads * 12); val col = FloatArray(quads * 16); val idx = IntArray(quads * 6)
        var n = 0
        for ((i, m) in rings.withIndex()) {
            val e = strips[i]; val a = 0.95f
            val rgb = floatArrayOf(m.r, m.g, m.b).map { it.toDouble().pow(2.2).toFloat() * a }   // premultiplied, as transparent materials want
            for (q in e.indices step 9) {
                for (k in 0..3) {
                    val v = n * 4 + k
                    pos[v * 3] = e[q + 2 * k].toFloat(); pos[v * 3 + 1] = (e[q + 8] + 0.05).toFloat(); pos[v * 3 + 2] = e[q + 2 * k + 1].toFloat()
                    for (j in 0..2) col[v * 4 + j] = rgb[j]
                    col[v * 4 + 3] = a
                }
                intArrayOf(0, 1, 2, 0, 2, 3).forEachIndexed { j, k -> idx[n * 6 + j] = n * 4 + k }
                n++
            }
        }
        objectivesMesh = veil(pos, col, idx, box(board), priority = 6)
    }

    private fun clearObjectives() { drop(objectivesMesh); objectivesMesh = null }

    // ------------------------------------------------------------------ the ball of an aimed BLAST (APP-168)

    private var blastShown: tc.engine.sim.BlastShape? = null
    private var blastRgb: List<Float> = emptyList()
    private var ball: Mesh? = null

    /**
     * APP-168: the ball of a BLAST as terrain cuts it, see-through in the colour `rgb` (sRGB, 0..1), brighter along the line where it is cut; null takes it
     * away. Terrain and models in front hide it (the highlights' material). Built again only when it gets another shape.
     */
    fun setBlast(shape: tc.engine.sim.BlastShape?, rgb: FloatArray, b: Board) {
        if (shape === blastShown && (shape == null || rgb.toList() == blastRgb)) return
        blastShown = shape; blastRgb = rgb.toList()
        clearBlast(); touch()
        if (shape == null) return
        val n = shape.size; val pos = FloatArray(n * 3); val col = FloatArray(n * 4)
        for (i in 0 until n) {
            // a hair short of what cut it, so the cut face does not flicker with the wall or the ground behind it
            val (x, y, z) = shape.end(i, if (shape.cut[i]) 0.05 else 0.0)
            pos[i * 3] = x.toFloat(); pos[i * 3 + 1] = y.toFloat(); pos[i * 3 + 2] = z.toFloat()
            val a = if (shape.onRim(i)) BLAST_RIM else BLAST_FILL
            for (k in 0..2) col[i * 4 + k] = rgb[k].toDouble().pow(2.2).toFloat() * a   // premultiplied, as transparent materials want
            col[i * 4 + 3] = a
        }
        val r = shape.radius.toFloat() + 0.1f
        ball = veil(pos, col, shape.triangles(), GpuBox(shape.x.toFloat(), shape.y.toFloat(), shape.z.toFloat(), r, r, r), priority = 7)
    }

    private fun clearBlast() { drop(ball); ball = null }

    // ------------------------------------------------------------------ ghosts of the moving model (MOVE-14)

    private class Ghost(val node: GpuNode, val mi: GpuInstance)
    private val ghosts = ArrayList<Ghost>()
    private var ghostOf: Int? = null
    private var ghostStands: List<Standee> = emptyList()
    /** APP-252: the ghost's model when it is still to be placed, its own sheet art (null: the stand-in figure) and whether it faces right. */
    private var ghostNew: ModelView? = null
    private var ghostSheet: SheetSprite? = null
    private var ghostRight = true
    /** APP-252: less faded than a Move's ghosts: there is no model beside it to compare, and the view is far off while deploying. */
    private val PLACING_FADE = 0.3f
    private var ghostsKey: List<Any?>? = null
    /** APP-240: puts up the ghosts asked for last, once their model is there. */
    private var askGhosts: () -> Unit = {}

    /**
     * MOVE-14: half-faded copies of model `id` at `stands`, those from `lostFrom` on in red. They share the model's picture and quad, so a ghost always
     * shows the frame its model shows, and they go before the model's own sprite does ([dropSprite]). Call it after [setModels].
     * APP-252: `placing` is that model while a place is chosen for it: its ghost has a picture of its own, the stand-in figure until its sheet comes.
     */
    fun setGhosts(id: Int?, stands: List<Standee>, lostFrom: Int, placing: ModelView? = null) {
        val s = if (placing == null) id?.let { sprites[it] } else null
        val art = placing?.let { cutKey(it) ?: figureKey(it) }
        val key = listOf(id, s, stands, lostFrom, placing, art)
        if (key == ghostsKey) return
        touch()
        val there = if (placing == null) s != null else !(gpu.pieces && comesLater(placing, figureKey(placing)))
        if (!there || ghostOf != id || ghostNew != placing || ghostsKey?.last() != art) clearGhosts()
        ghostsKey = key.takeIf { there || placing == null }; askGhosts = { setGhosts(id, stands, lostFrom, placing) }
        ghostStands = if (there) stands else emptyList()
        if (!there) return
        if (placing != null && ghostNew == null) { ghostNew = placing; ghostSheet = sheetFor(placing); ghostRight = true }
        ghostOf = id
        val sheet = if (s != null) s.sheet else ghostSheet
        while (ghosts.size > stands.size) dropGhost(ghosts.removeAt(ghosts.lastIndex))
        while (ghosts.size < stands.size) {
            val mi = gpu.instance(GpuMaterial.SPRITE)
            mi.set("fade", if (placing != null) PLACING_FADE else 0.5f)
            if (sheet != null) mi.set("tex", cutTex.getValue(sheet.cut.key).second, GpuSampler.PIXEL)
            else mi.set("tex", if (s != null) textures.getValue(s.key) else figureTex(placing!!), GpuSampler.SMOOTH)
            ghosts += Ghost(picture(mi, sheet?.quad ?: quad).also { it.show() }, mi)
        }
        ghosts.forEachIndexed { i, g -> if (i >= lostFrom) g.mi.set("tint", if (placing != null) 2.6f else 1.3f, 0.3f, 0.25f, 1f) else g.mi.set("tint", 1f, 1f, 1f, 1f) }
        tableCam?.let { faceCamera(it) }
    }

    private fun dropGhost(g: Ghost) { gpu.destroy(g.node); gpu.destroy(g.mi) }
    private fun clearGhosts() {
        ghosts.forEach { dropGhost(it) }; ghosts.clear(); ghostStands = emptyList(); ghostOf = null; ghostsKey = null
        ghostSheet?.let { gpu.destroy(it.quad) }; ghostSheet = null; ghostNew = null
    }

    /** APP-252: the ghost of a model being placed stands as the model will: on its idle, facing the middle of the table. */
    private fun poseNewGhost(rx: Float, rz: Float) {
        val m = ghostNew ?: return; val sh = ghostSheet ?: return; val f = ghostStands.firstOrNull()?.foot ?: return; val b = modelsBoard ?: return
        SpriteRows.atRest(sh.cut.atlas, m.id, m.status)?.let { showFrame(sh, it.anim.row, it.frameAt(SpriteRows.idleClock(uptimeMillis()))) }
        ghostRight = SpriteRows.facesRight(b.width / 2f - f.x.toFloat(), b.height / 2f - f.z.toFloat(), rx, rz, ghostRight)
    }

    // ------------------------------------------------------------------ filled bases (APP-127)

    /**
     * A filled base disc: the model's cell [pos] (where its ground height is read), its centre ([x], [z], table inches), [radius], its colour
     * (sRGB, 0..1) and [alpha].
     */
    data class BaseDisc(val pos: Pos, val x: Double, val z: Double, val radius: Double, val r: Float, val g: Float, val b: Float, val alpha: Float)

    private var discsKey: List<BaseDisc>? = null
    private var discBoard: Board? = null
    private var discMesh: Mesh? = null

    /**
     * APP-127: lays the filled base discs on the table as part of the 3D scene (an overlay disc would paint over the figures' feet), just under
     * the cell highlights so those stay readable. One mesh of triangle fans, rebuilt only when the discs change.
     */
    fun setBaseDiscs(discs: List<BaseDisc>, b: Board) {
        if (discs == discsKey && b === discBoard) return
        discsKey = discs; discBoard = b; touch()
        clearBaseDiscs()
        if (discs.isEmpty()) return
        val seg = 24
        val pos = FloatArray(discs.size * (seg + 1) * 3); val col = FloatArray(discs.size * (seg + 1) * 4); val idx = IntArray(discs.size * seg * 3)
        fun lin(v: Float) = v.toDouble().pow(2.2).toFloat()
        var pv = 0; var cv = 0; var iv = 0
        for ((k, d) in discs.withIndex()) {
            val y = (if (b.inBounds(d.pos)) heightCut.top(b, d.pos, leftOut) else 0.0) + 0.03
            val r = lin(d.r) * d.alpha; val g = lin(d.g) * d.alpha; val bl = lin(d.b) * d.alpha   // premultiplied, as transparent materials want
            val first = k * (seg + 1)
            for (i in 0..seg) {
                val (x, z) = if (i == 0) d.x to d.z else { val a = 2 * PI * (i - 1) / seg; (d.x + d.radius * cos(a)) to (d.z + d.radius * sin(a)) }
                pos[pv++] = x.toFloat(); pos[pv++] = y.toFloat(); pos[pv++] = z.toFloat()
                col[cv++] = r; col[cv++] = g; col[cv++] = bl; col[cv++] = d.alpha
            }
            for (i in 1..seg) { idx[iv++] = first; idx[iv++] = first + i; idx[iv++] = first + (i % seg) + 1 }
        }
        discMesh = veil(pos, col, idx, box(b), priority = 5)
    }

    private fun clearBaseDiscs() { drop(discMesh); discMesh = null }

    // ------------------------------------------------------------------ the models

    /** Puts every model that is on the table where it stands; models that left (or are out of action) are taken away. */
    fun setModels(models: List<ModelView>, activeId: Int?, b: Board): List<Standee> {
        // the target of a shot that takes it Out of Action stays on the table until the shot has played (APP-30)
        val keep = (play?.motion as? tc.engine.sim.Motion.Strike)?.target
        // called after every composition: with nothing changed there is nothing to do, and no frame to draw (APP-206)
        val art = sheets.arrived + cutsMade
        val key = listOf(models, activeId, keep, art)
        if (key == modelsKey && b === modelsBoard) return standees
        if (sprites.isEmpty()) step("models")
        touch()
        val live = models.filter { (it.alive || it.id == keep) && it.pos.x >= 0 && b.inBounds(it.pos) }
        val ids = live.map { it.id }.toSet()
        for (id in sprites.keys.toList()) if (id !in ids) {
            if (id == ghostOf) clearGhosts()
            dropSprite(sprites.remove(id)!!); faded.remove(id)
        }
        if (art != arrivedShown) {
            // APP-120: art that has come since a figure was put up takes its place
            arrivedShown = art
            for (m in live) {
                val s = sprites[m.id] ?: continue
                if (cutKey(m) == s.sheet?.cut?.key) continue
                if (m.id == ghostOf) clearGhosts()
                dropSprite(sprites.remove(m.id)!!); faded.remove(m.id)
            }
        }
        val newStandees = live.map { m -> tc.engine.play.TableSprites.standee(b, m) }
        val now = nanoTime()
        for (st in newStandees) {
            val was = shownFoot[st.id]
            if (was != null && was != st.foot && play?.involves(st.id) != true) {
                // start from where it is drawn now (a glide in progress carries on from its current point)
                val from = standees.firstOrNull { it.id == st.id }?.let { footAt(it, now) } ?: was
                glides[st.id] = Glide(from, st.foot, now)
            }
            shownFoot[st.id] = st.foot
        }
        shownFoot.keys.retainAll(ids); drawnFoot.keys.retainAll(ids); glides.keys.retainAll(ids); heading.keys.retainAll(ids); facing.keys.retainAll(ids); shownModels.keys.retainAll(ids)
        standees = newStandees
        for ((m, st) in live.zip(standees)) {
            val key = figureKey(m)
            if (gpu.pieces && m.id !in sprites && comesLater(m, key)) continue
            val s = sprites[m.id] ?: run {
                val mi = gpu.instance(GpuMaterial.SPRITE)
                val sheet = sheetFor(m)
                val corners = sheet?.quad ?: quad
                val n = picture(mi, corners, casts = true).also { it.show() }
                // the silhouette: same picture and place, drawn last, only where it fails the depth test (something is in front)
                val gmi = gpu.instance(GpuMaterial.GHOST)
                gmi.onlyBehind()
                ghostColour(gmi, m.mine, 1f)
                val g = picture(gmi, corners, priority = 7).also { it.show() }
                if (sheet != null) {
                    val tex = cutTex.getValue(sheet.cut.key).second
                    mi.set("tex", tex, GpuSampler.PIXEL); gmi.set("tex", tex, GpuSampler.PIXEL)
                    // at deployment a model faces the middle of the table
                    heading.getOrPut(m.id) { (b.width / 2f - m.atX) to (b.height / 2f - m.atY) }
                    if (ghostNew?.id == m.id) facing[m.id] = ghostRight   // APP-252: as its ghost stood
                }
                Sprite(n, mi, g, gmi, if (sheet != null) "sheet" else "", sheet).also { sprites[m.id] = it }
            }
            shownModels[m.id] = m
            if (s.sheet == null && s.key != key) {
                val tex = figureTex(m)
                s.mi.set("tex", tex, GpuSampler.SMOOTH); s.ghostMi.set("tex", tex, GpuSampler.SMOOTH); s.key = key
            }
            val dim = when { m.down -> 0.45f; m.activated && m.id != activeId -> 0.7f; else -> 1f }
            s.mi.set("tint", dim, dim, dim, 1f)
            restDim[m.id] = dim; flashed.remove(m.id)
        }
        modelsKey = key; modelsBoard = b; modelsNow = models; activeNow = activeId
        tableCam?.let { faceCamera(it) }
        return standees
    }
    private var modelsKey: List<Any?>? = null
    private var arrivedShown = sheets.arrived
    private var modelsBoard: Board? = null
    private var modelsNow: List<ModelView> = emptyList()
    private var activeNow: Int? = null

    private fun dropSprite(s: Sprite) {
        gpu.destroy(s.node); gpu.destroy(s.ghost)
        gpu.destroy(s.mi); gpu.destroy(s.ghostMi)
        s.sheet?.let { gpu.destroy(it.quad) }
    }

    /** The stand-in figure of [m], shared by the models that look the same. */
    private fun figureKey(m: ModelView) = "${m.glyph}|${m.mine}|${if (m.baseMm >= 50) 2 else if (m.baseMm >= 40) 1 else 0}"
    private fun figureTex(m: ModelView) = textures.getOrPut(figureKey(m)) { gpu.texture(figurePicture(m.glyph, m.mine, m.baseMm), mipmaps = true) }

    private fun sheetName(m: ModelView): String? = runCatching { SpriteRows.sheetFor(m.modelId, m.look, sheets.names) }.getOrNull()
    private fun weapons(m: ModelView): List<String> = m.weaponRefs.map { it.id }

    // APP-240, with [Gpu3d.pieces]: the cuts being made, one a frame; the newest there is of each sheet, which its figures show meanwhile; the sheets whose first is awaited
    private val cutsAsked = HashSet<String>()
    private val newestCut = HashMap<String, String>()
    private val firstArt = HashSet<String>()
    private var cutsMade = 0

    /** The cut [m] shows now: its own; where that is still to be made, the newest of its sheet; null: the stand-in figure. */
    private fun cutKey(m: ModelView): String? {
        val name = sheetName(m) ?: return null
        val weapons = weapons(m)
        val key = sheets.key(name, weapons) ?: return null
        if (!gpu.pieces || key in cutTex) return key
        // the table opens with a picture of every figure; the cuts of their kits come after it
        if ((opened || name !in newestCut) && cutsAsked.add(key)) {
            if (name !in newestCut) firstArt += name
            gpu.work({ if (key in cutTex) null else sheets.cut(name, weapons).let { if (it.key in cutTex) null else it to it.texture(gpu) } }) { r ->
                firstArt -= name
                r.onFailure { step("sprite sheet $name: ${it.message}"); newArt() }   // the stand-in, then
                r.getOrNull()?.let { (c, t) ->
                    cutTex[c.key] = c to t; newestCut[name] = c.key
                    newArt()
                }
            }
        }
        return newestCut[name]
    }
    /**
     * APP-240: [m] has nothing to show yet, so it is not put up: its art is on its way, or its stand-in ([key], [figurePicture]) is still to be drawn, which is
     * asked for only once the table is there: by then most figures have their art.
     */
    private fun comesLater(m: ModelView, key: String): Boolean {
        if (cutKey(m) != null || key in textures) return false
        if (terrain != null && sheetName(m) !in firstArt && cutsAsked.add(key)) gpu.work({ figurePicture(m.glyph, m.mine, m.baseMm).let { gpu.texture(it, mipmaps = true) } }) { r ->
            r.onFailure { log3d("stand-in figure failed", it); onFail(it) }
            r.onSuccess { textures[key] = it; newArt() }
        }
        return true
    }
    /** Looks again at what every figure shows. */
    private fun newArt() {
        val b = modelsBoard ?: return
        cutsMade++; setModels(modelsNow, activeNow, b); askGhosts()
    }

    /**
     * APP-36: the sheet art of model [m], or null (no sheet for its model: the placeholder). Its quad stands the frame's anchor (the centre of the
     * base in the art) on the foot; the frame is picked each frame by [showFrame].
     */
    private fun sheetFor(m: ModelView): SheetSprite? {
        val key = cutKey(m) ?: return null
        val (cut, _) = cutTex.getOrPut(key) {
            val name = sheetName(m) ?: return null; val weapons = weapons(m)
            val c = runCatching { sheets.cut(name, weapons) }.getOrElse { step("sprite sheet $name: ${it.message}"); return null }
            val t = c.texture(gpu)
            step("sprite sheet $key: ${c.width}x${c.height}, ${cutTex.size + 1} cuts, ${(cutTex.values.sumOf { it.first.bytes } + c.bytes) / 1_048_576} MB")
            c to t
        }
        val a = cut.atlas
        val x0 = -a.anchor.x.toFloat() / a.frameWidth; val x1 = 1f + x0
        val y1 = a.anchor.y.toFloat() / a.frameHeight; val y0 = y1 - 1f
        val corners = gpu.vertices(4, VertexLayout.PICTURE)
        corners.set(0, gpu.pack(floatArrayOf(x0, y0, 0f, x1, y0, 0f, x1, y1, 0f, x0, y1, 0f)))
        // RULES-14: the figure stands as tall as the model's body (its own height; Line of Sight uses the same, decision 4)
        val (fw, fh) = cut.frameInches(tc.engine.sim.Geometry.bodyHeight(m.baseMm, m.heightMm))
        return SheetSprite(cut, corners, fw, fh).also { showFrame(it, 0, 0) }
    }

    private val figureMaps = HashMap<String, tc.engine.play.FigureMap>()
    /** APP-272: the picture of model [id] as [eye] sees it, with the parts that count for Line of Sight; null for a stand-in figure and for a sheet without them. */
    fun figure(id: Int, eye: tc.engine.play.EyeCamera): tc.engine.play.FigureAt? {
        val s = sprites[id]?.sheet ?: return null; val name = s.cut.key.substringBefore('|'); val st = standees.firstOrNull { it.id == id } ?: return null
        val map = figureMaps[name] ?: s.cut.figure(sheets.parts[name] ?: return null).also { figureMaps[name] = it }
        val r = eye.right; val h = heading[id] ?: (0f to 0f)
        return tc.engine.play.FigureAt(map, (s.w / s.cut.atlas.frameWidth).toDouble(), st.foot, !tc.engine.play.SpriteRows.facesRight(h.first, h.second, r.x.toFloat(), r.z.toFloat(), facing[id] ?: true))
    }

    /**
     * Points [s]'s quad at frame [frame] of packed row [row]; uploads only on a change. A model facing left is mirrored by its transform
     * ([upright]), about the anchor, not here (APP-143).
     */
    private fun showFrame(s: SheetSprite, row: Int, frame: Int) {
        val k = (row.toLong() shl 20) or frame.toLong()
        if (k == s.uvKey) return
        s.uvKey = k; pacer.touch(1)   // an idle's step needs one frame; whatever else changes asks for its own
        val bmp = s.cut; val a = s.cut.atlas
        val inset = 0.25f   // a quarter texel inside the frame, so a neighbour's edge never bleeds in
        val u0 = (frame * a.frameWidth + inset) / bmp.width; val u1 = ((frame + 1) * a.frameWidth - inset) / bmp.width
        // v = 1 is the top of the picture (as the placeholder quad), so bitmap row y sits at v = 1 - y / height
        val vTop = 1f - (row * a.frameHeight + inset) / bmp.height; val vBot = 1f - ((row + 1) * a.frameHeight - inset) / bmp.height
        // a buffer of its own: Filament reads it later, and APP-206 changes every idle in the same frame, so a shared one gave them all the last one's picture
        s.quad.set(1, gpu.pack(floatArrayOf(u0, vBot, u1, vBot, u1, vTop, u0, vTop)))
    }

    /**
     * APP-36: the row and frame each sheet model shows now: its part in the action playing, else its idle (or Down) row on the clock.
     * Returns whether the model faces right on screen (APP-143: with a dead zone, SpriteRows.facesRight).
     */
    private fun animateSheet(id: Int, s: SheetSprite, rx: Float, rz: Float): Boolean {
        val m = shownModels[id] ?: return facing[id] ?: true
        val now = uptimeMillis()
        val p = play
        val a = s.cut.atlas
        var playing: tc.engine.play.SpritePlay? = null; var at = now.toFloat()
        if (p != null) {
            playing = tc.engine.play.SpriteRows.during(a, p.motion, id, p.ms, m.flying)
            at = p.now().toFloat()
            tc.engine.play.SpriteRows.heading(p.motion, id) { o -> playView.models.firstOrNull { it.id == o }?.let { it.atX to it.atY } }?.let { heading[id] = it }
        }
        // before its row starts (a target waiting for the blow, an attacker winding up late) a model idles
        if (playing != null && at < playing.startMs) playing = null
        if (playing == null) { playing = tc.engine.play.SpriteRows.atRest(a, id, (p?.motion as? tc.engine.sim.Motion.Strike)?.takeIf { it.target == id }?.before ?: m.status); at = SpriteRows.idleClock(now) }
        val h = heading[id] ?: (0f to 0f)
        val right = tc.engine.play.SpriteRows.facesRight(h.first, h.second, rx, rz, facing[id] ?: true)
        facing[id] = right
        if (playing != null) showFrame(s, playing.anim.row, playing.frameAt(at))
        return right
    }

    // ------------------------------------------------------------------ APP-50: see-through terrain

    // The terrain material cuts a see-through capsule from the camera to each focus model (tc.engine.play.FocusSet) that terrain hides, so the
    // action behind a wall shows. The cut eases in over CUT_IN_MS and out over CUT_OUT_MS; the points follow the models as they are drawn.
    private var playFx: tc.engine.play.Fx? = null
    private var armedFocus: Int? = null
    private var aimedFocus: Pos? = null
    private var previewFocus: Int? = null
    private var seeThrough = true
    private var focusKey: List<Any?>? = null
    private var focusView: tc.engine.play.ViewState? = null
    private var focusBoard: Board? = null
    private var focus: Focus = Focus.NONE
    private var hiddenKey: Any? = null
    private var hidden: List<FocusPoint> = emptyList()
    /** The points the material cuts round now: kept while the cut eases out after the focus has gone. */
    private var cutPoints: List<FocusPoint> = emptyList()
    private var cut = 0f
    private var cutAtMs = 0L
    private var sentCut: Float? = null
    private var sentFocus: Any? = null
    private val focusBuf = FloatArray(4 * FocusSet.MAX)
    private val drawnFoot = HashMap<Int, tc.engine.play.V3>()
    private var camEye = tc.engine.play.V3(0.0, 0.0, 0.0)

    /**
     * What the screen aims at besides the action playing: [armedTarget] the model an armed attack, charge or spell aims at, [aimedCell] the cell a
     * point ACTION aims at, [previewId] the previewed unit; [on] is the Options switch (Off: nothing is cut).
     */
    fun setFocus(armedTarget: Int?, aimedCell: Pos?, previewId: Int?, on: Boolean) {
        if (armedTarget == armedFocus && aimedCell == aimedFocus && previewId == previewFocus && on == seeThrough) return
        armedFocus = armedTarget; aimedFocus = aimedCell; previewFocus = previewId; seeThrough = on; touch()
    }

    private fun updateCut(nowMs: Long) {
        val b = board ?: return
        if (terrain == null) return
        val dt = if (cutAtMs == 0L) 0L else (nowMs - cutAtMs).coerceIn(0L, 100L)
        cutAtMs = nowMs
        // which models: worked out again only when what decides it changes
        val fxNow = if (play != null) playFx else null
        val key = listOf(fxNow?.id, armedFocus, aimedFocus, previewFocus, seeThrough, eyeCam != null)
        if (key != focusKey || focusView !== playView || focusBoard !== b) {
            focusKey = key; focusView = playView; focusBoard = b
            focus = if (!seeThrough) Focus.NONE else FocusSet.of(playView, b, fxNow, armedFocus, aimedFocus, previewFocus, eye = eyeCam != null)
        }
        // where they are drawn now, and which of them terrain hides from the camera
        val live = focus.points.map { p -> drawnFoot[p.id]?.let { f -> p.copy(x = f.x, y = f.y, z = f.z) } ?: p } +
            listOfNotNull(followAt?.takeIf { seeThrough && follow != null }?.let { FocusSet.flying(it) })   // APP-100: and the projectile it flies with
        val hk = listOf(live, camEye, b, heightCut)
        if (hk != hiddenKey) { hiddenKey = hk; hidden = live.filter { FocusSet.isHidden(it, b, camEye, cut = heightCut) } }
        if (hidden.isNotEmpty()) { cutPoints = hidden; cut = minOf(1f, cut + dt.toFloat() / CUT_IN_MS) }
        else { cut = maxOf(0f, cut - dt.toFloat() / CUT_OUT_MS); if (cut == 0f) cutPoints = emptyList() }
        val fk = Pair(cutPoints, camEye)
        if (fk != sentFocus) {
            sentFocus = fk; touch()
            focusBuf.fill(0f)
            for ((i, p) in cutPoints.take(FocusSet.MAX).withIndex()) {
                focusBuf[i * 4] = (p.x * INCH).toFloat(); focusBuf[i * 4 + 1] = (p.y * INCH).toFloat()
                focusBuf[i * 4 + 2] = (p.z * INCH).toFloat(); focusBuf[i * 4 + 3] = (p.r * INCH).toFloat()
            }
            onTerrain { it.setMatrix("focus", focusBuf); it.set("camPos", (camEye.x * INCH).toFloat(), (camEye.y * INCH).toFloat(), (camEye.z * INCH).toFloat()) }
        }
        // APP-100: the shader keeps 1 - 0.7 x its `cut` of the terrain: past 1 it opens further, down to nothing in the middle
        if (cut != sentCut) { sentCut = cut; onTerrain { it.set("cut", cut * OPEN / 0.7f) } }
        val ck = Triple(ceilLow, ceilHigh, ceilFade)
        if (ck != sentCeiling) { sentCeiling = ck; onTerrain { it.set("ceilLow", ceilLow); it.set("ceilHigh", ceilHigh); it.set("ceilFade", ceilFade) } }
        thinGhosts()
        fadeEmbers()
    }

    /** Embers inside a capsule fade with the walls (their tint's alpha), the same amount as the terrain round them. */
    private fun fadeEmbers() {
        if (embers.isEmpty() || (cut == 0f && embers.all { it.alpha == 1f })) return
        for (e in embers) {
            val p = tc.engine.play.V3(e.x, emberFoot(e) + 0.4, e.z)
            var k = 0.0
            for (f in cutPoints) k = maxOf(k, capsule(p, f))
            val a = (1.0 - OPEN * cut * k).toFloat()
            if (abs(a - e.alpha) < 0.01f) continue
            e.alpha = minOf(1f, a)
            e.inst.set("tint", 6f, 2.6f, 0.9f, a); touch()
        }
    }

    /** How far inside the see-through capsule to focus point [f] table point [p] is: 1 well inside, 0 outside (the shader's rule, in inches). */
    private fun capsule(p: tc.engine.play.V3, f: FocusPoint): Double {
        if (p.y < f.y + 0.1) return 0.0
        val seg = f.aim - camEye
        val len2 = maxOf(seg dot seg, 1e-9)
        val h = ((p - camEye) dot seg) / len2
        if (h <= 0.0 || h >= 1.0) return 0.0
        val d = (p - camEye - seg * h).length
        val e0 = 0.8 * f.r; val e1 = f.r
        val t = ((d - e0) / (e1 - e0)).coerceIn(0.0, 1.0)
        return 1.0 - t * t * (3 - 2 * t)
    }

    // ------------------------------------------------------------------ the camera

    /**
     * APP-194: told before every frame while set: the id of the action now playing (null: none) and how far its figures have got, 0 while its dice
     * roll. The camera that goes along with a unit answers with [aim], so the frame shows both at the same moment.
     */
    var onPlay: ((Int?, Float) -> Unit)? = null
    /** [setCamera] from inside a frame, which then turns the pictures to it itself. */
    fun aim(c: TableCamera) { if (c != tableCam) { tableCam = c; faceDue = true; touch(); applyCamera(c) } }

    /** Called at every draw of the layer on top, which also redraws for things that are not in the 3D scene. */
    fun setCamera(c: TableCamera) {
        if (c == tableCam) return
        tableCam = c; touch()
        applyCamera(c)
        faceCamera(c)
    }

    // APP-13 phase 4: the Eye view. While set, the scene is seen from the model's eyes ([tc.engine.play.EyeCamera]) instead of the table
    // camera; the model's own picture is hidden.
    private var eyeCam: tc.engine.play.EyeCamera? = null
    private var eyeHide: Int? = null
    fun setEye(e: tc.engine.play.EyeCamera?, hide: Int?) {
        val hid = if (e != null) hide else null
        if (e == eyeCam && hid == eyeHide) return
        eyeCam = e; eyeHide = hid; touch()
        shadeSmoke()
        tableCam?.let { applyCamera(it); faceCamera(it) }
    }

    // APP-13 phase 5: following a shot. A chase camera rides a little behind and above the shell along its flight (tc.engine.play.ShotPath), at
    // full speed at first and slowing over the last fifth, holds on the landing for a moment, then hands back to the view the player came from.
    // APP-285: the player can turn it and bring it closer ([cam]); every picture faces it ([followYaw]) while it follows.
    private class Follow(val path: List<tc.engine.play.V3>, val startMs: Long, val ms: Int, val board: tc.engine.sim.Board, var cam: tc.engine.play.FollowCamera = tc.engine.play.FollowCamera())
    private var follow: Follow? = null
    private var followYaw: Double? = null
    /** APP-285: turns the camera that follows a shot, in radians (a drag to the right and down). */
    fun turnFollow(dx: Double, dy: Double) { follow?.let { it.cam = it.cam.turned(dx, dy); touch() } }
    /** APP-285: brings it [f] times nearer. */
    fun zoomFollow(f: Double) { follow?.let { it.cam = it.cam.zoomed(f); touch() } }
    private var shell: Pair<GpuNode, GpuInstance>? = null
    /** Called on the frame thread when a followed shot has finished (or was skipped). */
    var onFollowEnd: (() -> Unit)? = null
    /** Where the followed projectile is (inches). */
    private var followAt: tc.engine.play.V3? = null
    val following: Boolean get() = follow != null
    fun followShot(path: List<tc.engine.play.V3>, ms: Int, board: tc.engine.sim.Board) {
        if (path.size < 2) return
        follow = Follow(path, uptimeMillis(), ms, board); touch()
        val s = shell ?: gpu.instance(GpuMaterial.SPRITE).apply { set("tex", emberTex, GpuSampler.SMOOTH); set("tint", 5f, 3.2f, 1.6f, 1f) }.let { picture(it) to it }.also { shell = it }
        s.first.show()
    }
    fun stopFollow() {
        if (follow == null) return
        follow = null; followYaw = null; touch()
        shell?.first?.hide()
        tableCam?.let { applyCamera(it); faceCamera(it) }
        onFollowEnd?.invoke()
    }
    /** Where along the path at time fraction [u]: 80% of the way in the first 70% of the time, then easing out over the rest. */
    private fun progress(u: Float): Float = if (u < 0.7f) u / 0.7f * 0.8f else 0.8f + 0.2f * (1f - (1f - (u - 0.7f) / 0.3f).let { it * it })
    private fun along(path: List<tc.engine.play.V3>, s: Float): tc.engine.play.V3 {
        val x = s.coerceIn(0f, 1f) * (path.size - 1); val i = x.toInt().coerceAtMost(path.size - 2); val k = (x - i).toDouble()
        return path[i] + (path[i + 1] - path[i]) * k
    }

    private fun applyCamera(c: TableCamera) {
        follow?.let { fo ->
            val el = uptimeMillis() - fo.startMs
            if (el > fo.ms + HOLD_MS) { follow = null; followYaw = null; faceDue = true; shell?.first?.hide(); onFollowEnd?.invoke() }
            else {
                val s = progress((el.toFloat() / fo.ms).coerceIn(0f, 1f))
                val p = along(fo.path, s); followAt = p; val back = along(fo.path, (s - 0.06f).coerceAtLeast(0f))
                var d = p - back; if (d.length < 1e-6) d = fo.path.last() - fo.path.first()
                val flat = tc.engine.play.V3(d.x, 0.0, d.z).let { v -> if (v.length < 1e-6) tc.engine.play.V3(0.0, 0.0, 1.0) else v * (1.0 / v.length) }
                val (eye, look) = fo.cam.place(fo.board, p, flat)
                gpu.lens(60.0, width.toDouble() / height, 0.05 * INCH, c.far * INCH * 2)
                gpu.look(eye.x * INCH, eye.y * INCH, eye.z * INCH, look.x * INCH, look.y * INCH, look.z * INCH)
                camEye = eye
                val yaw = atan2(eye.x - look.x, eye.z - look.z); followYaw = yaw
                val nx = sin(yaw).toFloat(); val nz = cos(yaw).toFloat()   // towards the camera; its right is (nz, -nx), as in [faceCamera]
                val sz = if (el <= fo.ms) 0.5f else 1.6f
                shell?.first?.place(upright(nz, -nx, nx, nz, sz, sz, p.x.toFloat(), (p.y - sz / 2).toFloat(), p.z.toFloat()))
                return
            }
        }
        eyeCam?.let { ec ->
            val e = ec.eye; val f = ec.forward
            gpu.lens(ec.fovDeg, width.toDouble() / height, tc.engine.play.EyeCamera.NEAR * INCH, c.far * INCH * 2)
            gpu.look(e.x * INCH, e.y * INCH, e.z * INCH, (e.x + f.x) * INCH, (e.y + f.y) * INCH, (e.z + f.z) * INCH)
            camEye = e
            return
        }
        val e = c.eye; val t = c.target
        gpu.lens(TableCamera.FOV_DEG, width.toDouble() / height, c.near * INCH, c.far * INCH)
        gpu.look(e.x * INCH, e.y * INCH, e.z * INCH, t.x * INCH, t.y * INCH, t.z * INCH)
        camEye = e
    }

    /** Turns every picture and ember to face the camera (upright: they only turn about the vertical). */
    private fun faceCamera(c: TableCamera) {
        // following a shot they face the camera that does (APP-285); in the Eye view the pictures face the eye: its forward is (sin yaw, cos yaw), the table camera's is (-sin yaw, -cos yaw)
        val yaw = followYaw ?: eyeCam?.let { it.yaw + PI } ?: c.yaw
        val rx = cos(yaw).toFloat(); val rz = (-sin(yaw)).toFloat()      // the camera's right, on the table
        val nx = sin(yaw).toFloat(); val nz = cos(yaw).toFloat()         // towards the camera
        val now = nanoTime()
        for (st in standees) {
            val s = sprites[st.id] ?: continue
            if (st.id == eyeHide) { val z = FloatArray(16); s.node.place(z); s.ghost.place(z); continue }
            val f = footAt(st, now)
            val sh = s.sheet
            val t = if (sh != null) {
                // APP-144: a Down model stands upright and still (the idle's first frame); RULES-14: the frame is sized so the figure is the model's height.
                // APP-143: a model facing left is mirrored about its anchor (the quad's x = 0), so it stays on its base when it turns round
                val right = animateSheet(st.id, sh, rx, rz)
                upright(rx, rz, nx, nz, sh.w, sh.h, f.x.toFloat(), f.y.toFloat(), f.z.toFloat(), mirror = !right)
            } else {
                upright(rx, rz, nx, nz, st.width.toFloat(), st.height.toFloat(), f.x.toFloat(), f.y.toFloat(), f.z.toFloat())
            }
            s.node.place(t); s.ghost.place(t)
            drawnFoot[st.id] = f
        }
        poseNewGhost(rx, rz)
        for ((g, st) in ghosts.zip(ghostStands)) {
            val ss = if (ghostNew != null) ghostSheet else ghostOf?.let { sprites[it] }?.sheet; val right = if (ghostNew != null) ghostRight else facing[ghostOf] != false; val sheet = ss != null; val f = st.foot
            val w = ss?.w ?: st.width.toFloat(); val h = ss?.h ?: st.height.toFloat()
            g.node.place(upright(rx, rz, nx, nz, w, h, f.x.toFloat(), f.y.toFloat(), f.z.toFloat(), mirror = sheet && !right))
        }
        strikeTouches()
        flyShots(rx, rz, nx, nz)
        showLanding(rx, rz, nx, nz)
        for (e in embers) e.node.place(upright(rx, rz, nx, nz, 0.7f, 0.7f, e.x.toFloat(), emberFoot(e).toFloat() + 0.05f, e.z.toFloat()))
    }

    // APP-42 P1: what flies for the play now running (tc.engine.play.Projectiles), drawn as glowing pictures from a pool, so walls hide them
    private val shotPool = ArrayList<Pair<GpuNode, GpuInstance>>()
    private val shotShown = HashSet<Int>()
    private var shotPlanFor = -1
    private var shotPlan: List<tc.engine.play.Projectiles.Shot> = emptyList()
    private var roundMade: GpuTexture? = null
    private val roundTex: GpuTexture get() = roundMade ?: gpu.texture(roundPicture(), mipmaps = true).also { roundMade = it }
    private fun shotEntity(i: Int): Pair<GpuNode, GpuInstance> {
        while (shotPool.size <= i) {
            val mi = gpu.instance(GpuMaterial.SPRITE).apply { set("tex", roundTex, GpuSampler.SMOOTH); set("tint", 1f, 1f, 1f, 1f) }
            shotPool += picture(mi) to mi
        }
        return shotPool[i]
    }
    private fun flyShots(rx: Float, rz: Float, nx: Float, nz: Float) {
        val p = play
        if (p == null) { for (i in shotShown) shotPool[i].first.hide(); shotShown.clear(); return }
        if (shotPlanFor != p.id) {
            shotPlanFor = p.id
            shotPlan = runCatching { tc.engine.play.Projectiles.plan(p.motion, playView, p.board, p.ms, p.id) }.getOrDefault(emptyList()).take(MAX_SHOTS)
        }
        val ms = p.now().toInt()
        val now = HashSet<Int>()
        for ((i, s) in shotPlan.withIndex()) {
            // in flight, or the 120 ms flash where a hit lands
            val pos = tc.engine.play.Projectiles.at(s, ms) ?: if (s.hit && ms in s.landMs..s.landMs + 120) s.to else null
            if (pos == null) continue
            val (e, mi) = shotEntity(i)
            val flash = ms > s.landMs
            val glow = when (s.kind) { tc.engine.play.Projectiles.Kind.FLAME -> 6f; tc.engine.play.Projectiles.Kind.ORB -> 4f; tc.engine.play.Projectiles.Kind.GRENADE, tc.engine.play.Projectiles.Kind.SHELL -> 1f; else -> 3f } * (if (flash) 1.6f else 1f)
            mi.set("tint", ((s.colour shr 16) and 255) / 255f * glow, ((s.colour shr 8) and 255) / 255f * glow, (s.colour and 255) / 255f * glow, 1f)
            // flame puffs grow as they go; streaks (tracer, lash, arrow) lie along their flight (APP-61), longer than wide
            val k = ((ms - s.launchMs).toFloat() / (s.landMs - s.launchMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            val sz = (s.size * (if (s.kind == tc.engine.play.Projectiles.Kind.FLAME) 0.5 + k else 1.0) * (if (flash) 2.5 else 1.0)).toFloat()
            val wide = when (s.kind) { tc.engine.play.Projectiles.Kind.TRACER -> 3f; tc.engine.play.Projectiles.Kind.LASH, tc.engine.play.Projectiles.Kind.ARROW -> 2f; else -> 1f }
            if (!flash && tc.engine.play.Projectiles.isStreak(s.kind)) e.place(ribbon(s, ms, pos, sz * wide, sz))
            else e.place(upright(rx, rz, nx, nz, sz, sz, pos.x.toFloat(), (pos.y - sz / 2).toFloat(), pos.z.toFloat()))
            if (i !in shotShown) e.show()
            now += i
        }
        for (i in shotShown) if (i !in now) shotPool[i].first.hide()
        shotShown.clear(); shotShown += now
    }
    private val scratch = FloatArray(16)
    /** APP-61: the picture quad as a ribbon [long] x [wide] inches centred on [pos], its long side along the flight of [s], turned to the camera. */
    private fun ribbon(s: tc.engine.play.Projectiles.Shot, ms: Int, pos: tc.engine.play.V3, long: Float, wide: Float): FloatArray {
        val (u, w) = tc.engine.play.Projectiles.ribbon(s, ms, pos, camEye)
        val n = u cross w; val at = pos - w * (wide / 2.0)   // the quad stands on its bottom edge
        return flat(u, long.toDouble(), w, wide.toDouble(), n, at)
    }
    /** A quad whose x side is [u] (length [lu]) and y side [v] (length [lv]), in inches, facing [n], its bottom middle at [at]. Reuses one array. */
    private fun flat(u: tc.engine.play.V3, lu: Double, v: tc.engine.play.V3, lv: Double, n: tc.engine.play.V3, at: tc.engine.play.V3): FloatArray = scratch.also { m ->
        val a = lu * INCH; val b = lv * INCH
        m[0] = (u.x * a).toFloat(); m[1] = (u.y * a).toFloat(); m[2] = (u.z * a).toFloat(); m[3] = 0f
        m[4] = (v.x * b).toFloat(); m[5] = (v.y * b).toFloat(); m[6] = (v.z * b).toFloat(); m[7] = 0f
        m[8] = (n.x * INCH).toFloat(); m[9] = (n.y * INCH).toFloat(); m[10] = (n.z * INCH).toFloat(); m[11] = 0f
        m[12] = (at.x * INCH).toFloat(); m[13] = (at.y * INCH).toFloat(); m[14] = (at.z * INCH).toFloat(); m[15] = 1f
    }

    // APP-61: the ring of a BLAST and the dust of a miss (tc.engine.play.Projectiles.landing): one ring and a few motes, made once and reused
    private val landingPool = ArrayList<Pair<GpuNode, GpuInstance>>()   // the ring, then the motes
    private var ringTex: GpuTexture? = null
    private var landingFor = -1
    private var landing: tc.engine.play.Projectiles.Landing? = null
    private var landingShown = false
    private fun landingEntities(): List<Pair<GpuNode, GpuInstance>> {
        if (landingPool.isEmpty()) {
            val ring = gpu.texture(ringPicture(), mipmaps = true).also { ringTex = it }
            for (i in 0..tc.engine.play.Projectiles.MOTES) {
                val mi = gpu.instance(GpuMaterial.SPRITE).apply { set("tex", if (i == 0) ring else roundTex, GpuSampler.SMOOTH); set("tint", 1f, 1f, 1f, 1f) }
                landingPool += picture(mi) to mi
            }
        }
        return landingPool
    }
    private fun hideLanding() {
        if (!landingShown) return
        for (p in landingPool) p.first.hide()
        landingShown = false
    }
    private fun showLanding(rx: Float, rz: Float, nx: Float, nz: Float) {
        val p = play
        if (p == null) { hideLanding(); return }
        if (landingFor != p.id) {
            hideLanding(); landingFor = p.id
            landing = runCatching { tc.engine.play.Projectiles.landing(p.motion, playView, p.board, p.ms, p.id) }.getOrNull()
        }
        val l = landing ?: return
        val ms = p.now().toInt()
        val ring = l.ring; val puff = l.puff
        val r = ring?.radiusAt(ms); val k = puff?.part(ms)
        if (r == null && k == null) { hideLanding(); return }
        val pool = landingEntities()
        if (ring != null && r != null) {
            val (e, mi) = pool[0]
            if (!landingShown) {
                val fx = (p.motion as? tc.engine.sim.Motion.Strike)?.fx
                if (fx?.gas == true) mi.set("tint", 1.2f, 2.6f, 0.8f, 1f) else if (fx?.fire == true) mi.set("tint", 3f, 1.2f, 0.35f, 1f) else mi.set("tint", 3f, 2.3f, 1.3f, 1f)
            }
            mi.set("fade", ring.gone(ms))
            val c = ring.at
            e.place(flat(RIGHT, 2 * r, DOWN_TABLE, 2 * r, tc.engine.play.TableCamera.UP, tc.engine.play.V3(c.x, c.y + 0.08, c.z - r)))
            if (!landingShown) e.show()
        } else if (puff != null && k != null) for (i in 0 until tc.engine.play.Projectiles.MOTES) {
            val (e, mi) = pool[i + 1]
            if (!landingShown) {
                fun lin(v: Int) = ((v and 255) / 255.0).pow(2.2).toFloat()
                mi.set("tint", lin(puff.colour shr 16), lin(puff.colour shr 8), lin(puff.colour), 1f)
            }
            mi.set("fade", k * k)
            val at = puff.mote(i, k); val sz = puff.size(i, k).toFloat()
            e.place(upright(rx, rz, nx, nz, sz, sz, at.x.toFloat(), (at.y - sz / 2).toFloat(), at.z.toFloat()))
            if (!landingShown) e.show()
        }
        landingShown = true
    }
    /** A picture [w] x [h] pixels, drawn once. */
    private fun drawn(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap =
        ImageBitmap(w, h).also { CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(w.toFloat(), h.toFloat()), draw) }

    /** A ring that fills its picture; its band is wide enough to stay whole when the picture is drawn small. */
    private fun ringPicture(): ImageBitmap = drawn(256, 256) {
        val s = size.width; val band = s * 0.06f
        drawCircle(Color.White, (s - band) / 2f - 1f, style = Stroke(band))
    }
    private fun roundPicture(): ImageBitmap = drawn(32, 32) {
        val r = size.width / 2f
        drawCircle(Brush.radialGradient(0f to Color.White, 0.55f to Color.White, 1f to Color(0x00FFFFFF), center = center, radius = r), r)
    }

    /**
     * APP-30 A3: an attack's light and the hit. A ranged attack lights a short flash at the shooter's muzzle just before the impact (at the
     * target for a BLAST), coloured by the attack (fire orange, gas green, else warm white); a hit tints the target red for about 120 ms; a
     * miss shows nothing on it. One light, created once and moved, since lights are the dearest thing on a low-end phone.
     */
    private fun strikeTouches() {
        val p = play
        val mv = p?.motion as? tc.engine.sim.Motion.Strike
        var lit = 0f
        if (p != null && mv != null) {
            val t = p.t()
            val ti = tc.engine.play.FxPose.impactAt(mv.fx)
            val frac = 120f / maxOf(1, p.ms)
            // the hit flash on the target
            val hit = !mv.missed
            val tgt = sprites[mv.target]
            if (tgt != null) {
                if (hit && t >= ti && t < ti + frac) { tgt.mi.set("tint", 1.9f, 0.45f, 0.4f, 1f); flashed += mv.target }
                else if (mv.target in flashed) { val d = restDim[mv.target] ?: 1f; tgt.mi.set("tint", d, d, d, 1f); flashed -= mv.target }
            }
            // the muzzle or blast light
            if (!mv.fx.reactOnly && (mv.fx.kind.ranged || mv.fx.fire || mv.fx.blast > 0)) {   // APP-62: a shot already drawn lights nothing again
                // SIM-25: a gun battery lights up at its muzzle when it fires, and then where the shell lands
                // what does not go off (a miss, a bomb left as a mine, APP-70) lights only the muzzle
                val burst = mv.fx.blast > 0 && mv.goesOff
                val gun = mv.origin?.takeIf { val l = mv.fx.launchAt; l != null && kotlin.math.abs(t - l) < kotlin.math.abs(t - ti) }
                val at = if (burst && gun == null) ti else mv.fx.launchAt ?: (ti - 0.1f)
                val k = 1f - kotlin.math.abs(t - at) / (2f * frac)
                if (k > 0f) {
                    val who = if (burst) mv.target else mv.actor
                    val blown = if (burst) mv.landedAt else null   // APP-42: a scattered BLAST lights the ground where it came down
                    val spot = if (gun != null) tc.engine.play.V3(gun.x / 100.0, p.board.groundAt(gun.cell) + tc.engine.play.TableMeshes.GUN_MUZZLE + 0.3, gun.y / 100.0)
                        else if (blown != null) tc.engine.play.V3(blown.x + 0.5, p.board.heightAt(blown) + 0.5, blown.y + 0.5)
                        else standees.firstOrNull { it.id == who }?.let { st -> val f = footAt(st, nanoTime()); tc.engine.play.V3(f.x, f.y + st.height * 0.6, f.z) }
                    spot?.let { f ->
                        val light = flashLight ?: gpu.light(1f, 0.8f, 0.5f, 0f, falloff = 0.3f, 0f, 0f, 0f).also { flashLight = it }
                        val c = when { mv.fx.gas -> floatArrayOf(0.5f, 1f, 0.4f); mv.fx.fire -> floatArrayOf(1f, 0.55f, 0.2f); else -> floatArrayOf(1f, 0.82f, 0.55f) }
                        light.colour(c[0], c[1], c[2])
                        light.move((f.x * INCH).toFloat(), (f.y * INCH).toFloat(), (f.z * INCH).toFloat())
                        lit = k * Dials.FIRE_LUMENS * (if (mv.fx.blast > 0 || mv.fx.heavy) 4f else 2.5f)
                    }
                }
            }
        } else if (flashed.isNotEmpty()) {
            for (id in flashed) sprites[id]?.let { s -> val d = restDim[id] ?: 1f; s.mi.set("tint", d, d, d, 1f) }
            flashed.clear()
        }
        if (lit > 0f || lightOn) flashLight?.strength(lit)
        lightOn = lit > 0f
    }

    /**
     * A column-major transform: picture x along the camera's right, y up, z towards the camera; scaled to `w` x `h` inches, then to metres.
     * It always stands up: a Down model is shown by its dimmed tint and a badge, never tilted (APP-144).
     */
    private fun upright(rx: Float, rz: Float, nx: Float, nz: Float, w: Float, h: Float, x: Float, y: Float, z: Float, mirror: Boolean = false): FloatArray {
        val k = INCH.toFloat()
        val m = if (mirror) -1f else 1f   // APP-143: the quad's x axis turned round about its x = 0 (a sheet's anchor); the materials are double-sided
        return floatArrayOf(
            m * rx * w * k, 0f, m * rz * w * k, 0f,
            0f, h * k, 0f, 0f,
            nx * k, 0f, nz * k, 0f,
            x * k, y * k, z * k, 1f,
        )
    }

    private fun scaleOnly(): FloatArray { val k = INCH.toFloat(); return floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, 1f) }

    /** Placeholder art until real sprites exist: a hooded figure in the side's colours, the model's letter on its chest. */
    private fun figurePicture(glyph: Char, mine: Boolean, baseMm: Int): ImageBitmap = drawn(128, if (baseMm >= 50) 160 else 205) {
        val w = size.width; val h = size.height
        val cloak = if (mine) Color(0xFF3E5470) else Color(0xFF6E1F22)
        val trim = if (mine) Color(0xFFD8B65A) else Color(0xFFE0C08A)
        val dark = Color(0xFF14100C)
        val big = baseMm >= 50
        // cloak: a wide bell from the shoulders to the ground, outlined dark like a pixel-art sprite
        val body = Path().apply {
            moveTo(w * 0.5f, h * 0.2f)
            cubicTo(w * 0.86f, h * 0.24f, w * (if (big) 0.98f else 0.9f), h * 0.7f, w * (if (big) 0.96f else 0.86f), h * 0.97f)
            lineTo(w * (if (big) 0.04f else 0.14f), h * 0.97f)
            cubicTo(w * (if (big) 0.02f else 0.1f), h * 0.7f, w * 0.14f, h * 0.24f, w * 0.5f, h * 0.2f)
            close()
        }
        drawPath(body, cloak); drawPath(body, dark, style = Stroke(6f))
        // a weapon held across the body
        val butt = Offset(w * 0.12f, h * 0.88f); val tip = Offset(w * 0.92f, h * 0.18f)
        drawLine(Color(0xFF2A2420), butt, tip, 7f); drawLine(Color(0xFF8C8478), butt, tip, 3f)
        // head: helmet or hood, a lit rim on the right (the sun's side)
        val head = Rect(w * 0.32f, h * 0.02f, w * 0.68f, h * 0.02f + w * 0.36f)
        drawOval(if (mine) Color(0xFF7C848C) else Color(0xFF3A1416), head.topLeft, head.size)
        drawRect(Color(0xFF0C0A08), Offset(w * 0.38f, h * 0.02f + w * 0.15f), Size(w * 0.24f, w * 0.06f))   // eye slit
        drawOval(dark, head.topLeft, head.size, style = Stroke(5f))
        // the letter on a trim-coloured badge
        val badge = Offset(w * 0.5f, h * 0.56f)
        drawCircle(trim, w * 0.17f, badge); drawCircle(dark, w * 0.17f, badge, style = Stroke(4f))
        drawPen(TextPen().apply { textSize = w * 0.26f; color = 0xFF14100C.toInt() }, glyph.toString(), badge.x, badge.y + w * 0.09f)
    }

    private fun emberPicture(): ImageBitmap = drawn(64, 64) {
        val s = size.width
        // a flame: a teardrop, hot at the bottom (masked material: the edge is the cut-out)
        val flame = Path().apply {
            moveTo(s / 2f, s * 0.05f)
            cubicTo(s * 0.7f, s * 0.35f, s * 0.9f, s * 0.6f, s * 0.75f, s * 0.85f)
            cubicTo(s * 0.62f, s * 0.98f, s * 0.38f, s * 0.98f, s * 0.25f, s * 0.85f)
            cubicTo(s * 0.1f, s * 0.6f, s * 0.3f, s * 0.35f, s / 2f, s * 0.05f)
            close()
        }
        drawPath(flame, Brush.radialGradient(0f to Color(0xFFFFF2B0), 0.5f to Color(0xFFFF9A2A), 1f to Color(0xFFB8300A), center = Offset(s / 2f, s * 0.7f), radius = s * 0.45f))
    }

    fun destroy() {
        running = false
        asked++
        gpu.stop()
        clearTerrain()
        clearHighlights()
        clearBaseDiscs()
        clearRanges()
        clearObjectives()
        clearBlast()
        clearHaze(); drop(gas); gas = null
        clearGhosts()
        for (s in sprites.values) dropSprite(s)
        sprites.clear()
        for (t in textures.values) gpu.destroy(t)
        textures.clear()
        for ((c, t) in cutTex.values) { gpu.destroy(t); c.release() }
        cutTex.clear()
        for ((n, mi) in shotPool + landingPool + listOfNotNull(shell)) { gpu.destroy(n); gpu.destroy(mi) }
        shotPool.clear(); landingPool.clear(); shell = null
        flashLight?.let { gpu.destroy(it) }; flashLight = null
        for (t in listOfNotNull(emberTex, tilesTex, ringTex, roundMade)) gpu.destroy(t)
        ringTex = null; roundMade = null
        gpu.destroy(quad); gpu.destroy(quadOrder)
        gpu.close()
    }

    /** How far start-up got, in the log ([log3d]): when the app closes, the last line says which step it died in. */
    private fun step(what: String) { log3d(what) }

    /** The look's dials in one place, for tuning on the device. */
    object Dials {
        /** Sunlight in lux at exposure 1: about pi gives a lit surface its own colour.
         *  APP-227: down from 3.6 as the sky light went up 25% (shade 25% lighter), so flat sunlit ground stays as bright. */
        const val SUN_LUX = 3.2f
        const val AMBIENT_R = 0.325f
        const val AMBIENT_G = 0.3625f
        const val AMBIENT_B = 0.475f
        const val FIRE_LUMENS = 0.12f
        /** The lens's f-number, for the exposure only. */
        const val APERTURE = 8f
        /** APP-228: the light on smoke: the tone curve brightens it, so this much of the 2D map's haze comes out in that colour. */
        const val SMOKE_LIGHT = 0.6f
        /** APP-228: how much lighter the top of a smoke cloud is than its sides. */
        const val SMOKE_TOP = 1.15f
        /** The battery saver's share of the full resolution, each way. */
        const val SAVER_SCALE = 0.75f
    }

    companion object {
        private val start = TimeSource.Monotonic.markNow()
        private fun nanoTime(): Long = start.elapsedNow().inWholeNanoseconds
        /** The box a picture lies in, however it is turned: 1 x 1, standing on its bottom edge. */
        private val PICTURE_BOX = GpuBox(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f)

        /** Metres per table inch. */
        const val INCH = 0.0254
        /** APP-168: how strongly the ball of a BLAST is filled (twice over, its near and far side; the unlit colour reads stronger than its alpha on the dark ground), and the line where terrain cuts it. */
        const val BLAST_FILL = 0.08f
        const val BLAST_RIM = 0.35f
        /** APP-228: the 2D map's haze (0xB9B4AA), linear. */
        private val SMOKE = floatArrayOf(0xB9 / 255f, 0xB4 / 255f, 0xAA / 255f).map { it.toDouble().pow(2.2).toFloat() }.toFloatArray()
        private val GAS = floatArrayOf(0x9D / 255f, 0xB3 / 255f, 0x3C / 255f).map { it.toDouble().pow(2.2).toFloat() }.toFloatArray()
        /** How long a followed shot holds on its landing before the camera goes back (ms). */
        const val HOLD_MS = 700
        /** APP-42: at most this many projectiles at once (a pooled entity each). */
        const val MAX_SHOTS = 24
        /** APP-61: the two sides of a picture laid flat on the table. */
        private val RIGHT = tc.engine.play.V3(1.0, 0.0, 0.0)
        private val DOWN_TABLE = tc.engine.play.V3(0.0, 0.0, 1.0)
        /** How long a standee glides to its new spot (ns). */
        /** APP-262: the longest the table stays covered. */
        const val OPEN_LIMIT_NS = 15_000_000_000L
        const val GLIDE_NS = 300_000_000L
        const val MAX_GLOW_LIGHTS = 8
        /** APP-50: how long the see-through cut takes to open and to close (ms). */
        /** APP-100: how much of the terrain in the middle of an open cut goes (1: all of it). */
        private const val OPEN = 1f
        /** APP-246: how long terrain takes to go from above the ceiling or to come back (ms), and a ceiling (metres) with nothing above it. */
        const val CEILING_MS = 200f
        private const val OPEN_SKY = 1000f
        const val CUT_IN_MS = 200f
        const val CUT_OUT_MS = 300f
    }
}
