package tc.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SurfaceOrientation
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.TextureHelper
import com.google.android.filament.android.UiHelper
import tc.engine.play.Focus
import tc.engine.play.FocusPoint
import tc.engine.play.FocusSet
import tc.engine.play.FramePacer
import tc.engine.play.ModelView
import tc.engine.play.SpriteRows
import tc.engine.play.Standee
import tc.engine.play.TableCamera
import tc.engine.play.TableMeshes
import tc.engine.sim.Board
import tc.engine.sim.Pos
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/**
 * The HD-2D table (spike): Filament draws the table in 3D (lit, with shadows, bloom, fog and a vignette) and the models
 * as flat pictures standing on their cells, facing the camera. The Compose layer on top draws the highlights and takes the touches (HdBoard.kt).
 * Table units are inches; the whole scene is scaled to real size (an inch is 2.54 cm), so lights and shadows fall as on a miniature table.
 * All calls run on the main thread.
 */
class TableRenderer(private val context: Context) {
    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: View
    private val camera: Camera
    private val cameraEntity: Int
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null
    private var surfaceView: SurfaceView? = null
    private val terrainMat: Material
    private val spriteMat: Material
    private val ghostMat: Material
    private val highlightMat: Material
    private val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)
    /** APP-36: pixel-art sheets are sampled nearest, with no mipmaps, so the pixels stay sharp. */
    private val pixelSampler = TextureSampler(TextureSampler.MinFilter.NEAREST, TextureSampler.MagFilter.NEAREST, TextureSampler.WrapMode.CLAMP_TO_EDGE)
    private val skybox: Skybox
    private val indirect: IndirectLight
    private val grading: ColorGrading
    /** APP-219: kept here because a ToneMapper frees its native part when garbage collected, and ColorGrading.Builder holds only its address. */
    private val toneMapper = ToneMapper.Filmic()
    private val sun: Int

    // the table
    private var board: Board? = null
    private var terrain: Int = 0
    private var terrainVb: VertexBuffer? = null
    private var terrainIb: IndexBuffer? = null
    private var terrainMi: MaterialInstance? = null
    private val glowLights = ArrayList<Int>()
    private val embers = ArrayList<Int>()

    // the models: one quad shared by every picture, a texture per kind of picture, an entity and material instance per model
    private val quadVb: VertexBuffer
    private val quadIb: IndexBuffer
    private val textures = HashMap<String, Texture>()
    private val emberTex: Texture
    /** APP-171: the table's pixel-art surfaces, one layer each ([tc.engine.play.Surface]). */
    private val tilesTex: Texture
    private val tileSampler = TextureSampler(TextureSampler.MinFilter.NEAREST_MIPMAP_LINEAR, TextureSampler.MagFilter.NEAREST, TextureSampler.WrapMode.REPEAT)
    /** A model's picture, and its silhouette drawn where something hides it; [sheet] when the model has baked sprite art (APP-36). */
    private class Sprite(val entity: Int, val mi: MaterialInstance, val ghost: Int, val ghostMi: MaterialInstance, var key: String, val sheet: SheetSprite? = null)

    // APP-36: baked unit sheets. A model with one gets its own quad (the frame is chosen by its UVs, so the material is unchanged and the
    // silhouette shares the frame) and a texture cut from its sheet, shared by models with the same sheet and kit. Others keep the placeholder.
    private val sheets by lazy { SheetSprites(context) }
    /** [w] x [h]: the frame's size in inches, so the figure in it stands as tall as the model (RULES-14, [SheetSprites.Cut.frameInches]). */
    private class SheetSprite(val cut: SheetSprites.Cut, val vb: VertexBuffer, val w: Float, val h: Float) { var uvKey = -1L }
    private val cutTex = HashMap<String, Pair<SheetSprites.Cut, Texture>>()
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
    private class Play(val id: Int, val motion: tc.engine.sim.Motion, var startMs: Long, val ms: Int, val board: tc.engine.sim.Board)
    private var play: Play? = null
    private var playView: tc.engine.play.ViewState = tc.engine.play.ViewState.EMPTY
    // APP-30 A3: the tint a standee rests at (dimmed when Down or acted), so a hit flash can return to it; one pooled flash light
    private val restDim = HashMap<Int, Float>()
    private val flashed = HashSet<Int>()
    private var flashLight = 0
    private var lightOn = false
    // APP-30: how far each standee taken Out of Action has faded, as last sent to its material
    private val faded = HashMap<Int, Float>()

    private fun Play.involves(id: Int) = when (val m = motion) {
        is tc.engine.sim.Motion.Travel -> m.actor == id
        is tc.engine.sim.Motion.Strike -> m.actor == id || m.target == id
        else -> false
    }
    private fun Play.t(): Float = ((android.os.SystemClock.uptimeMillis() - startMs).toFloat() / maxOf(1, ms)).coerceIn(0f, 1f)

    /**
     * The action now playing ([fx] started at [startMs], SystemClock.uptimeMillis) and the view it plays in; null when nothing plays.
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
        // APP-73: the standees play the action itself, which starts once its Success Roll has landed; until then they hold their first pose
        val from = startMs + fx.waitMs
        if (p?.id == fx.id) { p.startMs = from; return }   // a tap that lands the dice moves the start
        if (p != null) endPlay(p)
        touch()
        play = Play(fx.id, fx.motion, from, fx.ms - fx.waitMs, b)
        playFx = fx
    }

    private fun endPlay(p: Play) {
        play = null; touch()
        if (p.t() >= 1f) return
        val now = System.nanoTime()
        for (st in standees) if (p.involves(st.id)) posed(st, p)?.let { (at, _) -> glides[st.id] = Glide(at, st.foot, now) }
    }

    /** Where a standee the play touches is drawn now, and how far it has fallen; null when the play does not touch it. */
    private fun posed(st: Standee, p: Play): Pair<tc.engine.play.V3, tc.engine.play.Pose>? {
        if (!p.involves(st.id)) return null
        val m = playView.models.firstOrNull { it.id == st.id } ?: return null
        val pose = tc.engine.play.FxPose.pose(m, playView, p.motion, p.t())
        val f = tc.engine.play.TableSprites.standee(st.id, p.board, pose.x.toDouble(), pose.z.toDouble(), m.baseMm, up = m.pos.up).foot
        // APP-45: a mover's feet follow the ground along its path (ramps, climbs at the wall face, drops), and a FLYING model arcs over what it crosses
        val mv = p.motion as? tc.engine.sim.Motion.Travel
        val y = if (mv != null && mv.actor == st.id && mv.path.size > 1)
            tc.engine.play.FxPose.travelHeight(p.board, mv, tc.engine.play.FxPose.travelEase(mv.kind, p.t()), m.flying, m.baseMm).toDouble() else f.y
        return tc.engine.play.V3(f.x, y + pose.lift, f.z) to pose
    }

    /** APP-30: thins a standee (and its see-through silhouette) as it leaves the table; sends nothing while nothing changes. */
    private fun fade(id: Int, gone: Float) {
        if ((faded[id] ?: 0f) == gone) return
        val s = sprites[id] ?: return
        if (s.sheet?.cut?.atlas?.animations?.containsKey("death") == true) return   // pixel art plays its own end
        s.mi.setParameter("fade", gone); touch()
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
        view.setAmbientOcclusionOptions(View.AmbientOcclusionOptions().apply { enabled = on; radius = 0.025f; intensity = 1.2f; power = 1.2f })

    private var saver = false
    /** APP-206, the battery saver: fewer pixels ([Dials.SAVER_SCALE] each way) and no ambient occlusion. */
    fun setSaver(on: Boolean) {
        if (on == saver) return
        saver = on; touch()
        // equal scales fix the resolution (nothing is measured, so every phone can do it)
        view.setDynamicResolutionOptions(View.DynamicResolutionOptions().apply { enabled = on; homogeneousScaling = true; minScale = Dials.SAVER_SCALE; maxScale = Dials.SAVER_SCALE })
        setOcclusion(!on)
    }

    private fun ghostColour(mi: MaterialInstance, mine: Boolean, part: Float) =
        if (mine) mi.setParameter("color", 0.35f, 0.62f, 1f, 0.55f * part) else mi.setParameter("color", 1f, 0.36f, 0.3f, 0.55f * part)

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
    private var frames = 0
    private var fpsSince = 0L
    private var running = false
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
        if (posted || !running || !shown || swapChain == null) return
        posted = true
        Choreographer.getInstance().postFrameCallback(frame)
    }
    /** Starts drawing again after a pause; the counter starts over, so the pause does not count. */
    private fun wake() { frames = 0; fpsSince = 0L; touch(); schedule() }
    fun setShown(on: Boolean) { if (on != shown) { shown = on; if (on) wake() } }

    init {
        step("engine")
        engine = Engine.create()
        renderer = engine.createRenderer()
        // APP-218: Filament pads the picture to a multiple of 16 and draws only inside the real size. Uncleared, the padding held leftover
        // graphics memory, and bloom, which reads the padding too, spread one bad value there into a black or coloured strip at the edge
        renderer.setClearOptions(Renderer.ClearOptions().apply { clear = true; clearColor = doubleArrayOf(0.0, 0.0, 0.0, 1.0) })
        scene = engine.createScene()
        view = engine.createView()
        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)
        view.setScene(scene)
        view.setCamera(camera)

        step("materials")
        terrainMat = loadMaterial("materials/terrain.filamat")
        tilesTex = loadTiles()
        spriteMat = loadMaterial("materials/sprite.filamat")
        ghostMat = loadMaterial("materials/ghost.filamat")
        highlightMat = loadMaterial("materials/highlight.filamat")

        step("sky and lights")
        skybox = Skybox.Builder().color(0.018f, 0.015f, 0.013f, 1f).build(engine)
        scene.setSkybox(skybox)
        // a cool sky fill, so the shade is blue-grey and the sun warm
        indirect = IndirectLight.Builder().irradiance(1, floatArrayOf(Dials.AMBIENT_R, Dials.AMBIENT_G, Dials.AMBIENT_B)).intensity(1f).build(engine)
        scene.setIndirectLight(indirect)

        sun = EntityManager.get().create()
        val so = LightManager.ShadowOptions().apply {
            mapSize = 2048; shadowCascades = 1; constantBias = 0.0005f; normalBias = 1f; stable = false
        }
        LightManager.Builder(LightManager.Type.SUN)
            .color(1.0f, 0.84f, 0.64f).intensity(Dials.SUN_LUX)
            .direction(-0.55f, -0.62f, -0.35f).sunAngularRadius(1.9f)
            .castShadows(true).shadowOptions(so)
            .build(engine, sun)
        scene.addEntity(sun)

        // exposure 1 (aperture f/8, 1 s, ISO 7680): light values are plain multipliers
        camera.setExposure(Dials.APERTURE, 1f, 1.2f * Dials.APERTURE * Dials.APERTURE * 100f)

        step("post-processing")
        grading = ColorGrading.Builder().toneMapper(toneMapper).contrast(1.1f).saturation(1.08f).vibrance(1.1f).build(engine)
        view.setColorGrading(grading)
        view.setAntiAliasing(View.AntiAliasing.FXAA)
        view.setShadowType(View.ShadowType.DPCF)
        view.setBloomOptions(View.BloomOptions().apply { enabled = true; strength = 0.22f; threshold = true; levels = 6 })
        // APP-213: no depth of field. Focused on the ground, it blurred the models standing on platforms
        view.setVignetteOptions(View.VignetteOptions().apply { enabled = true; midPoint = 0.6f; feather = 0.65f; roundness = 0.6f; color = floatArrayOf(0.03f, 0.02f, 0.015f, 1f) })
        view.setFogOptions(View.FogOptions().apply { enabled = true; density = 0.09f; maximumOpacity = 0.35f; color = floatArrayOf(0.55f, 0.46f, 0.36f); height = -0.05f; heightFalloff = 2f; distance = 0.6f })
        setOcclusion(true)

        // the picture quad: 1 x 1, standing on its bottom edge, centred across; uv v = 1 at the top (v = 0 at the top showed the pictures upside down)
        val quadPos = floatArrayOf(-0.5f, 0f, 0f, 0.5f, 0f, 0f, 0.5f, 1f, 0f, -0.5f, 1f, 0f)
        val quadUv = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        step("picture quad")
        quadVb = VertexBuffer.Builder().vertexCount(4).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.UV0, 1, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        quadVb.setBufferAt(engine, 0, floats(quadPos))
        quadVb.setBufferAt(engine, 1, floats(quadUv))
        quadIb = IndexBuffer.Builder().indexCount(6).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine)
        quadIb.setBuffer(engine, ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder()).apply { asShortBuffer().put(shortArrayOf(0, 1, 2, 0, 2, 3)) })
        step("textures")
        emberTex = texture(emberBitmap())

        uiHelper.setRenderCallback(object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                step("swap chain")
                swapChain = engine.createSwapChain(surface)
                // APP-206: a 120 Hz screen need not refresh the table twice as often as it is drawn
                if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) }
                wake()
                surfaceView?.display?.let { displayHelper.attach(renderer, it) }
            }
            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                swapChain = null
            }
            override fun onResized(w: Int, h: Int) {
                width = maxOf(1, w); height = maxOf(1, h); touch()
                view.setViewport(Viewport(0, 0, width, height))
                tableCam?.let { applyCamera(it) }
                onResize?.invoke(width, height)
            }
        })
    }

    fun attach(sv: SurfaceView) {
        step("attach")
        surfaceView = sv
        uiHelper.attachTo(sv)
        running = true
        schedule()
    }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            posted = false
            schedule()
            if (!posted) return
            val sc = swapChain ?: return
            if (!uiHelper.isReadyToRender || pacer.tooSoon(now)) return
            if (!started) { started = true; step("first frame") }
            onPlay?.let { tell -> val p = play; tell(p?.id, p?.t() ?: 1f) }
            play?.let { if (it.t() >= 1f) play = null }
            if (follow != null) tableCam?.let { applyCamera(it) }
            if (play == null) playFx = null
            // at rest the pictures are looked at again only when an idle changes frame, all on the same tick (SpriteRows.atRest)
            val clock = SpriteRows.idleClock(android.os.SystemClock.uptimeMillis())
            val idle = sprites.values.sumOf { s -> s.sheet?.let { SpriteRows.idleTick(it.cut.atlas, clock) } ?: 0 }
            if (moving() || wasMoving || faceDue || idle != idleShown) { idleShown = idle; faceDue = false; tableCam?.let { faceCamera(it) } }
            wasMoving = moving()
            val cutWas = cut
            updateCut(now / 1_000_000L)
            if (wasMoving || cut != cutWas) touch()
            if (pacer.shouldDraw(now) && renderer.beginFrame(sc, now)) { renderer.render(view); renderer.endFrame(); pacer.drawn(now); frames++ }
            if (fpsSince == 0L) fpsSince = now
            if (now - fpsSince >= 1_000_000_000L) { fps = frames * 1e9f / (now - fpsSince); frames = 0; fpsSince = now }
        }
    }

    private fun moving() = follow != null || play != null || glides.isNotEmpty() || flashed.isNotEmpty() || lightOn || shotShown.isNotEmpty() || landingShown

    // ------------------------------------------------------------------ the table

    private var decksShown = true
    private var batteriesFired = emptySet<Pos>()
    /** APP-204: the cells drawn without their obstacle while the Eye view is open ([tc.engine.play.EyeCamera.leftOut]). */
    private var leftOut = emptySet<Pos>()
    private val meshes = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    /** Which table was asked for last: a mesh that comes back for an older one is dropped. */
    private var asked = 0

    /** A table's mesh, ready to hand to the GPU. */
    private class Ready(val m: tc.engine.play.TableMesh, val quats: ByteBuffer, val pos: ByteBuffer, val col: ByteBuffer, val srf: ByteBuffer, val idx: ByteBuffer)

    private fun ready(b: Board, decks: Boolean, fired: Set<Pos>, over: Set<Pos>): Ready {
        val t0 = System.nanoTime()
        val m = TableMeshes.build(b, decks, fired, over)
        val n = m.vertexCount; val t1 = System.nanoTime()
        val quats = ByteBuffer.allocateDirect(n * 16).order(ByteOrder.nativeOrder())
        val so = SurfaceOrientation.Builder().vertexCount(n).normals(floats(m.normals).asFloatBuffer()).build()
        so.getQuatsAsFloat(quats.asFloatBuffer())
        so.destroy()
        val idx = ByteBuffer.allocateDirect(m.indices.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(m.indices) }
        return Ready(m, quats, floats(m.positions), floats(m.colors), floats(m.surfaces), idx)
            .also { step("table mesh: $n vertices, ${over.size} cells looked over, built in ${(t1 - t0) / 1_000_000} ms, packed in ${(System.nanoTime() - t1) / 1_000_000} ms") }
    }

    /**
     * Builds the table's mesh; a new board (fire, an altar) rebuilds it, and so do showing or hiding its decks (MOVE-17) and a gun battery firing (APP-160).
     * APP-204: opening the Eye view, closing it or moving its eye changes [over]; that mesh is built off the frame loop, the old one showing until it is ready.
     */
    fun setBoard(b: Board, decks: Boolean = true, fired: Set<Pos> = emptySet(), over: Set<Pos> = emptySet()) {
        val same = b === board && (decks == decksShown || b.decks.isEmpty()) && fired == batteriesFired
        if (same && over == leftOut) return
        // what lies on the table follows its drawn tops
        if (over != leftOut) { marksKey = Any(); rangesKey = Any(); discsKey = null }
        board = b; decksShown = decks; batteriesFired = fired; leftOut = over
        val turn = ++asked
        if (!same || terrain == 0) { clearTerrain(); step("table mesh"); putTerrain(b, ready(b, decks, fired, over)); return }
        meshes.execute {
            val r = runCatching { ready(b, decks, fired, over) }.onFailure { android.util.Log.e("TC3D", "table mesh failed", it) }.getOrNull() ?: return@execute
            main.post { if (turn == asked) { clearTerrain(); putTerrain(b, r) } }
        }
    }

    /** Puts a built mesh on the screen, with its fires and lava. */
    private fun putTerrain(b: Board, r: Ready) {
        touch()
        val m = r.m; val n = m.vertexCount
        val vb = VertexBuffer.Builder().vertexCount(n).bufferCount(4)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 2, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.UV0, 3, VertexBuffer.AttributeType.FLOAT2, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.UV1, 3, VertexBuffer.AttributeType.FLOAT, 8, 12)
            .build(engine)
        vb.setBufferAt(engine, 0, r.pos)
        vb.setBufferAt(engine, 1, r.quats)
        vb.setBufferAt(engine, 2, r.col)
        vb.setBufferAt(engine, 3, r.srf)
        val ib = IndexBuffer.Builder().indexCount(m.indices.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, r.idx)
        val mi = terrainMat.createInstance().apply {
            setParameter("tiles", tilesTex, tileSampler)
            setParameter("roughness", 0.85f); setParameter("cut", 0f); setParameter("camPos", 0f, 0f, 0f)
            setParameter("focus", MaterialInstance.FloatElement.FLOAT4, FloatArray(16), 0, FocusSet.MAX)
        }
        sentCut = 0f; sentFocus = null
        val e = EntityManager.get().create()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        RenderableManager.Builder(1)
            .boundingBox(Box(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib)
            .material(0, mi)
            .castShadows(true).receiveShadows(true)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        step("table on screen; ${m.glows.size} glows")
        terrain = e; terrainVb = vb; terrainIb = ib; terrainMi = mi

        setSmoke(b)

        // fire and lava: a warm light and a glowing ember on each (a few lights at most: they are the dearest thing on a phone)
        for ((i, p) in m.glows.withIndex()) {
            if (i < MAX_GLOW_LIGHTS && i % 2 == 0) {
                val l = EntityManager.get().create()
                LightManager.Builder(LightManager.Type.POINT)
                    .color(1f, 0.55f, 0.2f).intensity(Dials.FIRE_LUMENS).falloff(0.16f)
                    .position(((p.x + 0.5) * INCH).toFloat(), ((b.groundAt(p) + 0.6) * INCH).toFloat(), ((p.y + 0.5) * INCH).toFloat())
                    .build(engine, l)
                scene.addEntity(l); glowLights += l
            }
            val ember = EntityManager.get().create()
            val emi = spriteMat.createInstance().apply { setParameter("tex", emberTex, sampler); setParameter("tint", 6f, 2.6f, 0.9f, 1f) }
            RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, quadVb, quadIb).material(0, emi)
                .castShadows(false).receiveShadows(false).build(engine, ember)
            scene.addEntity(ember); embers += ember; emberMi[ember] = emi
            emberAt[ember] = Triple(p.x + 0.5, b.groundAt(p).toDouble(), p.y + 0.5)
        }
        tableCam?.let { faceCamera(it) }
    }

    private val emberAt = HashMap<Int, Triple<Double, Double, Double>>()

    private fun clearTerrain() {
        if (terrain != 0) { scene.removeEntity(terrain); engine.destroyEntity(terrain); EntityManager.get().destroy(terrain); terrain = 0 }
        terrainMi?.let { engine.destroyMaterialInstance(it) }; terrainMi = null
        terrainVb?.let { engine.destroyVertexBuffer(it) }; terrainVb = null
        terrainIb?.let { engine.destroyIndexBuffer(it) }; terrainIb = null
        clearSmoke()
        for (l in glowLights) { scene.removeEntity(l); engine.destroyEntity(l); EntityManager.get().destroy(l) }
        glowLights.clear()
        for (e in embers) { scene.removeEntity(e); engine.destroyEntity(e); EntityManager.get().destroy(e) }
        for (mi in emberMi.values) engine.destroyMaterialInstance(mi)
        embers.clear(); emberAt.clear(); emberMi.clear(); emberAlpha.clear()
    }

    // ------------------------------------------------------------------ smoke (APP-228)

    private var smoke: tc.engine.play.SmokeMesh? = null
    private var smokeKey: Any? = null
    private var smEntity = 0
    private var smVb: VertexBuffer? = null
    private var smIb: IndexBuffer? = null
    private var smMi: MaterialInstance? = null

    /** The table's smoke clouds as a grey haze that veils what stands behind them; it goes with the terrain ([clearTerrain]). */
    private fun setSmoke(b: Board) {
        val m = tc.engine.play.SmokeMesh.of(b)
        if (m.faces.isEmpty()) return
        val vb = VertexBuffer.Builder().vertexCount(m.vertexCount).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        val order = m.indices()
        val ib = IndexBuffer.Builder().indexCount(order.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(order.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(order) })
        smoke = m; smVb = vb; smIb = ib; smokeKey = null
        shadeSmoke()
        val mi = highlightMat.createInstance()
        val e = EntityManager.get().create()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        // see-through, so drawn after the figures; before the rings (5) and the marks (6, 7), which stay above it
        RenderableManager.Builder(1)
            .boundingBox(Box(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(4).castShadows(false).receiveShadows(false)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        smEntity = e; smMi = mi
    }

    /** Fills in the smoke's corners: a haze over the table, a wall in the Eye view. Done again only when that view opens, closes or its eye moves. */
    private fun shadeSmoke() {
        val m = smoke ?: return; val vb = smVb ?: return
        val eye = eyeCam?.eye; val key = eye ?: Unit
        if (key == smokeKey) return
        smokeKey = key
        val a = m.alphas(eye); val col = FloatArray(a.size * 4)
        for (i in a.indices) {
            val light = if (m.faces[i / 4].isTop) Dials.SMOKE_TOP else 1f
            for (k in 0..2) col[i * 4 + k] = SMOKE[k] * Dials.SMOKE_LIGHT * light * a[i]   // premultiplied, as transparent materials want
            col[i * 4 + 3] = a[i]
        }
        vb.setBufferAt(engine, 0, floats(m.positions(eye != null)))
        vb.setBufferAt(engine, 1, floats(col))
    }

    private fun clearSmoke() {
        if (smEntity != 0) { scene.removeEntity(smEntity); engine.destroyEntity(smEntity); EntityManager.get().destroy(smEntity); smEntity = 0 }
        smMi?.let { engine.destroyMaterialInstance(it) }; smMi = null
        smVb?.let { engine.destroyVertexBuffer(it) }; smVb = null
        smIb?.let { engine.destroyIndexBuffer(it) }; smIb = null
        smoke = null; smokeKey = null
    }

    // ------------------------------------------------------------------ the quarters of a Smokescreen (RULES-22)

    private var hazeKey: List<tc.engine.sim.SmokeQuarter> = emptyList()
    private var hazeBoard: Board? = null
    private var hzEntity = 0
    private var hzVb: VertexBuffer? = null
    private var hzIb: IndexBuffer? = null
    private var hzMi: MaterialInstance? = null

    /** Lays the haze of [quarters] over the table, knee high and faint: it is seen through, in the Eye view too. Built again only when the quarters or the table change. */
    fun setHaze(quarters: List<tc.engine.sim.SmokeQuarter>, b: Board) {
        if (quarters == hazeKey && (b === hazeBoard || quarters.isEmpty())) return
        hazeKey = quarters; hazeBoard = b
        clearHaze(); touch()
        val m = tc.engine.play.SmokeHaze.of(b, quarters)
        if (m.vertexCount == 0) return
        val col = FloatArray(m.vertexCount * 4)
        for (i in 0 until m.vertexCount) {
            val a = m.alphas[i]
            for (k in 0..2) col[i * 4 + k] = SMOKE[k] * Dials.SMOKE_LIGHT * a   // premultiplied, as transparent materials want
            col[i * 4 + 3] = a
        }
        val vb = VertexBuffer.Builder().vertexCount(m.vertexCount).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(m.positions))
        vb.setBufferAt(engine, 1, floats(col))
        val order = m.indices()
        val ib = IndexBuffer.Builder().indexCount(order.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(order.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(order) })
        val mi = highlightMat.createInstance()
        val e = EntityManager.get().create()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        RenderableManager.Builder(1)
            .boundingBox(Box(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(4).castShadows(false).receiveShadows(false)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        hzEntity = e; hzVb = vb; hzIb = ib; hzMi = mi
    }

    private fun clearHaze() {
        if (hzEntity != 0) { scene.removeEntity(hzEntity); engine.destroyEntity(hzEntity); EntityManager.get().destroy(hzEntity); hzEntity = 0 }
        hzMi?.let { engine.destroyMaterialInstance(it) }; hzMi = null
        hzVb?.let { engine.destroyVertexBuffer(it) }; hzVb = null
        hzIb?.let { engine.destroyIndexBuffer(it) }; hzIb = null
    }

    // ------------------------------------------------------------------ highlights

    /**
     * A highlighted cell: its colour (sRGB, 0..1) and how strongly it is filled. `edges` says which sides get an outline (1 north, 2 south, 4 west,
     * 8 east): a reach region outlines only its border, so it reads as one shape rather than a grid of tiles. `strike`: a diagonal bar across the cell
     * (MOVE-13, a climb not allowed).
     */
    class Mark(val pos: Pos, val r: Float, val g: Float, val b: Float, val fill: Float, val outlineOnly: Boolean = false, val edges: Int = 15, val strike: Boolean = false)

    private var marksKey: Any? = null
    private var hlEntity = 0
    private var hlVb: VertexBuffer? = null
    private var hlIb: IndexBuffer? = null
    private var hlMi: MaterialInstance? = null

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
        fun lin(v: Float) = Math.pow(v.toDouble(), 2.2).toFloat()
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
            val y = TableMeshes.shownTop(b, m.pos, leftOut) + 0.04
            val x0 = m.pos.x.toDouble(); val z0 = m.pos.y.toDouble(); val x1 = x0 + 1; val z1 = z0 + 1
            if (!m.outlineOnly) quad(x0, z0, x1, z1, y, m, m.fill)
            // the outline: strips along the sides in `edges` (a region's border; all four for an objective)
            val a = if (m.outlineOnly) 0.95f else 0.75f; val t = 0.07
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
        val n = pos.size / 3
        val vb = VertexBuffer.Builder().vertexCount(n).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(pos.toFloatArray()))
        vb.setBufferAt(engine, 1, floats(col.toFloatArray()))
        val ib = IndexBuffer.Builder().indexCount(idx.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(idx.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(idx.toIntArray()) })
        val mi = highlightMat.createInstance()
        val e = EntityManager.get().create()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        RenderableManager.Builder(1)
            .boundingBox(Box(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(6).castShadows(false).receiveShadows(false)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        hlEntity = e; hlVb = vb; hlIb = ib; hlMi = mi
    }

    private fun clearHighlights() {
        if (hlEntity != 0) { scene.removeEntity(hlEntity); engine.destroyEntity(hlEntity); EntityManager.get().destroy(hlEntity); hlEntity = 0 }
        hlMi?.let { engine.destroyMaterialInstance(it) }; hlMi = null
        hlVb?.let { engine.destroyVertexBuffer(it) }; hlVb = null
        hlIb?.let { engine.destroyIndexBuffer(it) }; hlIb = null
    }

    // ------------------------------------------------------------------ ranges (MOVE-14)

    /** A range laid on the table: its border loops, its colour (sRGB, 0..1), how strongly it is filled, and whether the border is dashed. */
    class Range(val loops: List<List<tc.engine.sim.Pt>>, val r: Float, val g: Float, val b: Float, val fill: Float, val dashed: Boolean)

    private var rangesKey: Any? = null
    private var rangeBoard: Board? = null
    private var rgEntity = 0
    private var rgVb: VertexBuffer? = null
    private var rgIb: IndexBuffer? = null
    private var rgMi: MaterialInstance? = null

    /** MOVE-14: lays the ranges on the table in the 3D scene, so walls hide them ([setHighlights]); one mesh, rebuilt only when `key` changes. */
    fun setRanges(key: Any?, ranges: List<Range>, b: Board) {
        if (key == rangesKey && b === rangeBoard) return
        rangesKey = key; rangeBoard = b; touch()
        clearRanges()
        // a border that runs on the table's edge takes the height of the cell inside it
        val top = { p: Pos -> TableMeshes.shownTop(b, Pos(p.x.coerceIn(0, b.width - 1), p.y.coerceIn(0, b.height - 1), p.up).let { if (b.inBounds(it)) it else it.flat }, leftOut) }
        val fills = ranges.map { tc.engine.play.RangeShape.fill(it.loops, top) }
        val edges = ranges.map { tc.engine.play.RangeShape.border(it.loops, 0.07, it.dashed, top) }
        val quads = fills.sumOf { it.size / 5 } + edges.sumOf { it.size / 9 }
        if (quads == 0) return
        val pos = FloatArray(quads * 12); val col = FloatArray(quads * 16); val idx = IntArray(quads * 6)
        var pv = 0; var cv = 0; var iv = 0
        fun lin(v: Float) = Math.pow(v.toDouble(), 2.2).toFloat()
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
        val n = quads * 4
        val vb = VertexBuffer.Builder().vertexCount(n).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(pos))
        vb.setBufferAt(engine, 1, floats(col))
        val ib = IndexBuffer.Builder().indexCount(idx.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(idx.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(idx) })
        val mi = highlightMat.createInstance()
        val e = EntityManager.get().create()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        RenderableManager.Builder(1)
            .boundingBox(Box(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(6).castShadows(false).receiveShadows(false)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        rgEntity = e; rgVb = vb; rgIb = ib; rgMi = mi
    }

    private fun clearRanges() {
        if (rgEntity != 0) { scene.removeEntity(rgEntity); engine.destroyEntity(rgEntity); EntityManager.get().destroy(rgEntity); rgEntity = 0 }
        rgMi?.let { engine.destroyMaterialInstance(it) }; rgMi = null
        rgVb?.let { engine.destroyVertexBuffer(it) }; rgVb = null
        rgIb?.let { engine.destroyIndexBuffer(it) }; rgIb = null
    }

    // ------------------------------------------------------------------ the ball of an aimed BLAST (APP-168)

    private var blastShown: tc.engine.sim.BlastShape? = null
    private var blastRgb: List<Float> = emptyList()
    private var blEntity = 0
    private var blVb: VertexBuffer? = null
    private var blIb: IndexBuffer? = null
    private var blMi: MaterialInstance? = null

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
            for (k in 0..2) col[i * 4 + k] = Math.pow(rgb[k].toDouble(), 2.2).toFloat() * a   // premultiplied, as transparent materials want
            col[i * 4 + 3] = a
        }
        val idx = shape.triangles()
        val vb = VertexBuffer.Builder().vertexCount(n).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(pos))
        vb.setBufferAt(engine, 1, floats(col))
        val ib = IndexBuffer.Builder().indexCount(idx.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(idx.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(idx) })
        val mi = highlightMat.createInstance()
        val e = EntityManager.get().create()
        val r = shape.radius.toFloat() + 0.1f
        RenderableManager.Builder(1)
            .boundingBox(Box(shape.x.toFloat(), shape.y.toFloat(), shape.z.toFloat(), r, r, r))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(7).castShadows(false).receiveShadows(false)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        blEntity = e; blVb = vb; blIb = ib; blMi = mi
    }

    private fun clearBlast() {
        if (blEntity != 0) { scene.removeEntity(blEntity); engine.destroyEntity(blEntity); EntityManager.get().destroy(blEntity); blEntity = 0 }
        blMi?.let { engine.destroyMaterialInstance(it) }; blMi = null
        blVb?.let { engine.destroyVertexBuffer(it) }; blVb = null
        blIb?.let { engine.destroyIndexBuffer(it) }; blIb = null
    }

    // ------------------------------------------------------------------ ghosts of the moving model (MOVE-14)

    private class Ghost(val entity: Int, val mi: MaterialInstance)
    private val ghosts = ArrayList<Ghost>()
    private var ghostOf: Int? = null
    private var ghostStands: List<Standee> = emptyList()
    private var ghostsKey: List<Any?>? = null

    /**
     * MOVE-14: half-faded copies of model `id` at `stands`, those from `lostFrom` on in red. They share the model's picture and quad, so a ghost always
     * shows the frame its model shows, and they go before the model's own sprite does ([dropSprite]). Call it after [setModels].
     */
    fun setGhosts(id: Int?, stands: List<Standee>, lostFrom: Int) {
        val s = id?.let { sprites[it] }
        val key = listOf(id, s, stands, lostFrom)
        if (key == ghostsKey) return
        touch()
        if (s == null || ghostOf != id) clearGhosts()
        ghostsKey = key
        ghostStands = if (s == null) emptyList() else stands
        if (s == null) return
        ghostOf = id
        while (ghosts.size > stands.size) dropGhost(ghosts.removeAt(ghosts.lastIndex))
        while (ghosts.size < stands.size) {
            val e = EntityManager.get().create(); val mi = spriteMat.createInstance()
            mi.setParameter("fade", 0.5f)
            if (s.sheet != null) mi.setParameter("tex", cutTex.getValue(s.sheet.cut.key).second, pixelSampler) else mi.setParameter("tex", textures.getValue(s.key), sampler)
            RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, s.sheet?.vb ?: quadVb, quadIb).material(0, mi)
                .castShadows(false).receiveShadows(false).build(engine, e)
            scene.addEntity(e)
            ghosts += Ghost(e, mi)
        }
        ghosts.forEachIndexed { i, g -> if (i >= lostFrom) g.mi.setParameter("tint", 1.3f, 0.3f, 0.25f, 1f) else g.mi.setParameter("tint", 1f, 1f, 1f, 1f) }
        tableCam?.let { faceCamera(it) }
    }

    private fun dropGhost(g: Ghost) {
        scene.removeEntity(g.entity); engine.destroyEntity(g.entity); EntityManager.get().destroy(g.entity); engine.destroyMaterialInstance(g.mi)
    }
    private fun clearGhosts() { ghosts.forEach { dropGhost(it) }; ghosts.clear(); ghostStands = emptyList(); ghostOf = null; ghostsKey = null }

    // ------------------------------------------------------------------ filled bases (APP-127)

    /**
     * A filled base disc: the model's cell [pos] (where its ground height is read), its centre ([x], [z], table inches), [radius], its colour
     * (sRGB, 0..1) and [alpha].
     */
    data class BaseDisc(val pos: Pos, val x: Double, val z: Double, val radius: Double, val r: Float, val g: Float, val b: Float, val alpha: Float)

    private var discsKey: List<BaseDisc>? = null
    private var discBoard: Board? = null
    private var discEntity = 0
    private var discVb: VertexBuffer? = null
    private var discIb: IndexBuffer? = null
    private var discMi: MaterialInstance? = null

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
        fun lin(v: Float) = Math.pow(v.toDouble(), 2.2).toFloat()
        var pv = 0; var cv = 0; var iv = 0
        for ((k, d) in discs.withIndex()) {
            val y = (if (b.inBounds(d.pos)) TableMeshes.shownTop(b, d.pos, leftOut) else 0.0) + 0.03
            val r = lin(d.r) * d.alpha; val g = lin(d.g) * d.alpha; val bl = lin(d.b) * d.alpha   // premultiplied, as transparent materials want
            val first = k * (seg + 1)
            for (i in 0..seg) {
                val (x, z) = if (i == 0) d.x to d.z else { val a = 2 * Math.PI * (i - 1) / seg; (d.x + d.radius * cos(a)) to (d.z + d.radius * sin(a)) }
                pos[pv++] = x.toFloat(); pos[pv++] = y.toFloat(); pos[pv++] = z.toFloat()
                col[cv++] = r; col[cv++] = g; col[cv++] = bl; col[cv++] = d.alpha
            }
            for (i in 1..seg) { idx[iv++] = first; idx[iv++] = first + i; idx[iv++] = first + (i % seg) + 1 }
        }
        val n = pos.size / 3
        val vb = VertexBuffer.Builder().vertexCount(n).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(pos))
        vb.setBufferAt(engine, 1, floats(col))
        val ib = IndexBuffer.Builder().indexCount(idx.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(idx.size * 4).order(ByteOrder.nativeOrder()).apply { asIntBuffer().put(idx) })
        val mi = highlightMat.createInstance()
        val e = EntityManager.get().create()
        val w = b.width.toFloat(); val h = b.height.toFloat()
        RenderableManager.Builder(1)
            .boundingBox(Box(w / 2, 5f, h / 2, w / 2 + 1, 10f, h / 2 + 1))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, mi)
            .priority(5).castShadows(false).receiveShadows(false)
            .build(engine, e)
        setTransform(e, scaleOnly())
        scene.addEntity(e)
        discEntity = e; discVb = vb; discIb = ib; discMi = mi
    }

    private fun clearBaseDiscs() {
        if (discEntity != 0) { scene.removeEntity(discEntity); engine.destroyEntity(discEntity); EntityManager.get().destroy(discEntity); discEntity = 0 }
        discMi?.let { engine.destroyMaterialInstance(it) }; discMi = null
        discVb?.let { engine.destroyVertexBuffer(it) }; discVb = null
        discIb?.let { engine.destroyIndexBuffer(it) }; discIb = null
    }

    // ------------------------------------------------------------------ the models

    /** Puts every model that is on the table where it stands; models that left (or are out of action) are taken away. */
    fun setModels(models: List<ModelView>, activeId: Int?, b: Board): List<Standee> {
        // the target of a shot that takes it Out of Action stays on the table until the shot has played (APP-30)
        val keep = (play?.motion as? tc.engine.sim.Motion.Strike)?.target
        // called after every composition: with nothing changed there is nothing to do, and no frame to draw (APP-206)
        val key = listOf(models, activeId, keep)
        if (key == modelsKey && b === modelsBoard) return standees
        if (sprites.isEmpty()) step("models")
        touch()
        val live = models.filter { (it.alive || it.id == keep) && it.pos.x >= 0 && b.inBounds(it.pos) }
        val ids = live.map { it.id }.toSet()
        for (id in sprites.keys.toList()) if (id !in ids) {
            if (id == ghostOf) clearGhosts()
            dropSprite(sprites.remove(id)!!); faded.remove(id)
        }
        val newStandees = live.map { m -> tc.engine.play.TableSprites.standee(b, m) }
        val now = System.nanoTime()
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
            val key = "${m.glyph}|${m.mine}|${if (m.baseMm >= 50) 2 else if (m.baseMm >= 40) 1 else 0}"
            val s = sprites[m.id] ?: run {
                val e = EntityManager.get().create()
                val mi = spriteMat.createInstance()
                val sheet = sheetFor(m)
                val vb = sheet?.vb ?: quadVb
                RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                    .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, quadIb).material(0, mi)
                    .castShadows(true).receiveShadows(false).build(engine, e)
                scene.addEntity(e)
                // the silhouette: same picture and place, drawn last, only where it fails the depth test (something is in front)
                val g = EntityManager.get().create()
                val gmi = ghostMat.createInstance()
                gmi.setDepthFunc(TextureSampler.CompareFunction.LESS)
                ghostColour(gmi, m.mine, 1f)
                RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                    .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, quadIb).material(0, gmi)
                    .priority(7).castShadows(false).receiveShadows(false).build(engine, g)
                scene.addEntity(g)
                if (sheet != null) {
                    val tex = cutTex.getValue(sheet.cut.key).second
                    mi.setParameter("tex", tex, pixelSampler); gmi.setParameter("tex", tex, pixelSampler)
                    // at deployment a model faces the middle of the table
                    heading.getOrPut(m.id) { (b.width / 2f - m.atX) to (b.height / 2f - m.atY) }
                }
                Sprite(e, mi, g, gmi, if (sheet != null) "sheet" else "", sheet).also { sprites[m.id] = it }
            }
            shownModels[m.id] = m
            if (s.sheet == null && s.key != key) {
                val tex = textures.getOrPut(key) { texture(figureBitmap(m.glyph, m.mine, m.baseMm)) }
                s.mi.setParameter("tex", tex, sampler); s.ghostMi.setParameter("tex", tex, sampler); s.key = key
            }
            val dim = when { m.down -> 0.45f; m.activated && m.id != activeId -> 0.7f; else -> 1f }
            s.mi.setParameter("tint", dim, dim, dim, 1f)
            restDim[m.id] = dim; flashed.remove(m.id)
        }
        modelsKey = key; modelsBoard = b
        tableCam?.let { faceCamera(it) }
        return standees
    }
    private var modelsKey: List<Any?>? = null
    private var modelsBoard: Board? = null

    private fun dropSprite(s: Sprite) {
        for (e in intArrayOf(s.entity, s.ghost)) { scene.removeEntity(e); engine.destroyEntity(e); EntityManager.get().destroy(e) }
        engine.destroyMaterialInstance(s.mi); engine.destroyMaterialInstance(s.ghostMi)
        s.sheet?.let { engine.destroyVertexBuffer(it.vb) }
    }

    /**
     * APP-36: the sheet art of model [m], or null (no sheet for its model: the placeholder). Its quad stands the frame's anchor (the centre of the
     * base in the art) on the foot; the frame is picked each frame by [showFrame].
     */
    private fun sheetFor(m: ModelView): SheetSprite? {
        val name = runCatching { tc.engine.play.SpriteRows.sheetFor(m.modelId, m.look, sheets.atlases.keys) }.getOrNull() ?: return null
        val weapons = m.weaponRefs.map { it.id }
        val key = sheets.key(name, weapons)
        val (cut, _) = cutTex.getOrPut(key) {
            val c = runCatching { sheets.cut(name, weapons) }.getOrElse { step("sprite sheet $name: ${it.message}"); return null }
            val t = Texture.Builder().width(c.bitmap.width).height(c.bitmap.height).levels(1)
                .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8).build(engine)
            TextureHelper.setBitmap(engine, t, 0, c.bitmap)
            step("sprite sheet $key: ${c.bitmap.width}x${c.bitmap.height}, ${cutTex.size + 1} cuts, ${(cutTex.values.sumOf { it.first.bitmap.byteCount.toLong() } + c.bitmap.byteCount) / 1_048_576} MB")
            c to t
        }
        val a = cut.atlas
        val x0 = -a.anchor.x.toFloat() / a.frameWidth; val x1 = 1f + x0
        val y1 = a.anchor.y.toFloat() / a.frameHeight; val y0 = y1 - 1f
        val vb = VertexBuffer.Builder().vertexCount(4).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.UV0, 1, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(floatArrayOf(x0, y0, 0f, x1, y0, 0f, x1, y1, 0f, x0, y1, 0f)))
        // RULES-14: the figure stands as tall as the model's body (its own height; Line of Sight uses the same, decision 4)
        val (fw, fh) = cut.frameInches(tc.engine.sim.Geometry.bodyHeight(m.baseMm, m.heightMm))
        return SheetSprite(cut, vb, fw, fh).also { showFrame(it, 0, 0) }
    }

    /**
     * Points [s]'s quad at frame [frame] of packed row [row]; uploads only on a change. A model facing left is mirrored by its transform
     * ([upright]), about the anchor, not here (APP-143).
     */
    private fun showFrame(s: SheetSprite, row: Int, frame: Int) {
        val k = (row.toLong() shl 20) or frame.toLong()
        if (k == s.uvKey) return
        s.uvKey = k; pacer.touch(1)   // an idle's step needs one frame; whatever else changes asks for its own
        val bmp = s.cut.bitmap; val a = s.cut.atlas
        val inset = 0.25f   // a quarter texel inside the frame, so a neighbour's edge never bleeds in
        val u0 = (frame * a.frameWidth + inset) / bmp.width; val u1 = ((frame + 1) * a.frameWidth - inset) / bmp.width
        // v = 1 is the top of the picture (as the placeholder quad), so bitmap row y sits at v = 1 - y / height
        val vTop = 1f - (row * a.frameHeight + inset) / bmp.height; val vBot = 1f - ((row + 1) * a.frameHeight - inset) / bmp.height
        // a buffer of its own: Filament reads it later, and APP-206 changes every idle in the same frame, so a shared one gave them all the last one's picture
        s.vb.setBufferAt(engine, 1, floats(floatArrayOf(u0, vBot, u1, vBot, u1, vTop, u0, vTop)))
    }

    /**
     * APP-36: the row and frame each sheet model shows now: its part in the action playing, else its idle (or Down) row on the clock.
     * Returns whether the model faces right on screen (APP-143: with a dead zone, SpriteRows.facesRight).
     */
    private fun animateSheet(id: Int, s: SheetSprite, rx: Float, rz: Float): Boolean {
        val m = shownModels[id] ?: return facing[id] ?: true
        val now = android.os.SystemClock.uptimeMillis()
        val p = play
        val a = s.cut.atlas
        var playing: tc.engine.play.SpritePlay? = null; var at = now.toFloat()
        if (p != null) {
            playing = tc.engine.play.SpriteRows.during(a, p.motion, id, p.ms, m.flying)
            at = (now - p.startMs).toFloat()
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
    private var sentCut = -1f
    private var sentFocus: Any? = null
    private val focusBuf = FloatArray(4 * FocusSet.MAX)
    private val drawnFoot = HashMap<Int, tc.engine.play.V3>()
    private var camEye = tc.engine.play.V3(0.0, 0.0, 0.0)
    private val emberAlpha = HashMap<Int, Float>()
    private val emberMi = HashMap<Int, MaterialInstance>()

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
        val mi = terrainMi ?: return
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
        val hk = Triple(live, camEye, b)
        if (hk != hiddenKey) { hiddenKey = hk; hidden = live.filter { FocusSet.isHidden(it, b, camEye) } }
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
            mi.setParameter("focus", MaterialInstance.FloatElement.FLOAT4, focusBuf, 0, FocusSet.MAX)
            mi.setParameter("camPos", (camEye.x * INCH).toFloat(), (camEye.y * INCH).toFloat(), (camEye.z * INCH).toFloat())
        }
        // APP-100: the shader keeps 1 - 0.7 x its `cut` of the terrain: past 1 it opens further, down to nothing in the middle
        if (cut != sentCut) { sentCut = cut; mi.setParameter("cut", cut * OPEN / 0.7f) }
        thinGhosts()
        fadeEmbers()
    }

    /** Embers inside a capsule fade with the walls (their tint's alpha), the same amount as the terrain round them. */
    private fun fadeEmbers() {
        if (embers.isEmpty() || (cut == 0f && emberAlpha.isEmpty())) return
        for (e in embers) {
            val (x, y, z) = emberAt[e] ?: continue
            val p = tc.engine.play.V3(x, y + 0.4, z)
            var k = 0.0
            for (f in cutPoints) k = maxOf(k, capsule(p, f))
            val a = (1.0 - OPEN * cut * k).toFloat()
            val was = emberAlpha[e] ?: 1f
            if (Math.abs(a - was) < 0.01f) continue
            if (a >= 1f) emberAlpha.remove(e) else emberAlpha[e] = a
            emberMi[e]?.setParameter("tint", 6f, 2.6f, 0.9f, a); touch()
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
    private class Follow(val path: List<tc.engine.play.V3>, val startMs: Long, val ms: Int)
    private var follow: Follow? = null
    private var shell = 0
    private var shellMi: MaterialInstance? = null
    /** Called on the frame thread when a followed shot has finished (or was skipped). */
    var onFollowEnd: (() -> Unit)? = null
    /** Where the followed projectile is (inches). */
    private var followAt: tc.engine.play.V3? = null
    val following: Boolean get() = follow != null
    fun followShot(path: List<tc.engine.play.V3>, ms: Int) {
        if (path.size < 2) return
        follow = Follow(path, android.os.SystemClock.uptimeMillis(), ms); touch()
        if (shell == 0) {
            shell = EntityManager.get().create()
            val mi = spriteMat.createInstance().apply { setParameter("tex", emberTex, sampler); setParameter("tint", 5f, 3.2f, 1.6f, 1f) }
            RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, quadVb, quadIb).material(0, mi)
                .castShadows(false).receiveShadows(false).build(engine, shell)
            shellMi = mi
        }
        scene.addEntity(shell)
    }
    fun stopFollow() {
        if (follow == null) return
        follow = null; touch()
        if (shell != 0) scene.removeEntity(shell)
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
            val el = android.os.SystemClock.uptimeMillis() - fo.startMs
            if (el > fo.ms + HOLD_MS) { follow = null; if (shell != 0) scene.removeEntity(shell); onFollowEnd?.invoke() }
            else {
                val s = progress((el.toFloat() / fo.ms).coerceIn(0f, 1f))
                val p = along(fo.path, s); followAt = p; val back = along(fo.path, (s - 0.06f).coerceAtLeast(0f))
                var d = p - back; if (d.length < 1e-6) d = fo.path.last() - fo.path.first()
                val flat = tc.engine.play.V3(d.x, 0.0, d.z).let { v -> if (v.length < 1e-6) tc.engine.play.V3(0.0, 0.0, 1.0) else v * (1.0 / v.length) }
                val eye = p - flat * 3.0 + tc.engine.play.V3(0.0, 1.4, 0.0)
                val look = p + flat * 1.5
                camera.setProjection(60.0, width.toDouble() / height, 0.05 * INCH, c.far * INCH * 2, Camera.Fov.VERTICAL)
                camera.lookAt(eye.x * INCH, eye.y * INCH, eye.z * INCH, look.x * INCH, look.y * INCH, look.z * INCH, 0.0, 1.0, 0.0)
                camEye = eye
                // the shell faces the camera (it looks along the flight): towards the camera is -flat, its right (-flat.z, flat.x)
                val sz = if (el <= fo.ms) 0.5f else 1.6f
                setTransform(shell, upright((-flat.z).toFloat(), flat.x.toFloat(), (-flat.x).toFloat(), (-flat.z).toFloat(), sz, sz, p.x.toFloat(), (p.y - sz / 2).toFloat(), p.z.toFloat()))
                return
            }
        }
        eyeCam?.let { ec ->
            val e = ec.eye; val f = ec.forward
            camera.setProjection(ec.fovDeg, width.toDouble() / height, tc.engine.play.EyeCamera.NEAR * INCH, c.far * INCH * 2, Camera.Fov.VERTICAL)
            camera.lookAt(e.x * INCH, e.y * INCH, e.z * INCH, (e.x + f.x) * INCH, (e.y + f.y) * INCH, (e.z + f.z) * INCH, 0.0, 1.0, 0.0)
            camEye = e
            return
        }
        val e = c.eye; val t = c.target
        camera.setProjection(TableCamera.FOV_DEG, width.toDouble() / height, c.near * INCH, c.far * INCH, Camera.Fov.VERTICAL)
        camera.lookAt(e.x * INCH, e.y * INCH, e.z * INCH, t.x * INCH, t.y * INCH, t.z * INCH, 0.0, 1.0, 0.0)
        camEye = e
    }

    /** Turns every picture and ember to face the camera (upright: they only turn about the vertical). */
    private fun faceCamera(c: TableCamera) {
        // in the Eye view the pictures face the eye: its forward is (sin yaw, cos yaw), the table camera's is (-sin yaw, -cos yaw)
        val yaw = eyeCam?.let { it.yaw + Math.PI } ?: c.yaw
        val rx = cos(yaw).toFloat(); val rz = (-sin(yaw)).toFloat()      // the camera's right, on the table
        val nx = sin(yaw).toFloat(); val nz = cos(yaw).toFloat()         // towards the camera
        val now = System.nanoTime()
        for (st in standees) {
            val s = sprites[st.id] ?: continue
            if (st.id == eyeHide) { val z = FloatArray(16); setTransform(s.entity, z); setTransform(s.ghost, z); continue }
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
            setTransform(s.entity, t); setTransform(s.ghost, t)
            drawnFoot[st.id] = f
        }
        for ((g, st) in ghosts.zip(ghostStands)) {
            val ss = ghostOf?.let { sprites[it] }?.sheet; val sheet = ss != null; val f = st.foot
            val w = ss?.w ?: st.width.toFloat(); val h = ss?.h ?: st.height.toFloat()
            setTransform(g.entity, upright(rx, rz, nx, nz, w, h, f.x.toFloat(), f.y.toFloat(), f.z.toFloat(), mirror = sheet && facing[ghostOf] == false))
        }
        strikeTouches()
        flyShots(rx, rz, nx, nz)
        showLanding(rx, rz, nx, nz)
        for (e in embers) {
            val (x, y, z) = emberAt[e] ?: continue
            setTransform(e, upright(rx, rz, nx, nz, 0.7f, 0.7f, x.toFloat(), y.toFloat() + 0.05f, z.toFloat()))
        }
    }

    // APP-42 P1: what flies for the play now running (tc.engine.play.Projectiles), drawn as glowing pictures from a pool, so walls hide them
    private val shotPool = ArrayList<Pair<Int, MaterialInstance>>()
    private val shotShown = HashSet<Int>()
    private var shotPlanFor = -1
    private var shotPlan: List<tc.engine.play.Projectiles.Shot> = emptyList()
    private val roundTex by lazy { texture(roundBitmap()) }
    private fun shotEntity(i: Int): Pair<Int, MaterialInstance> {
        while (shotPool.size <= i) {
            val e = EntityManager.get().create()
            val mi = spriteMat.createInstance().apply { setParameter("tex", roundTex, sampler); setParameter("tint", 1f, 1f, 1f, 1f) }
            RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, quadVb, quadIb).material(0, mi)
                .castShadows(false).receiveShadows(false).build(engine, e)
            shotPool += e to mi
        }
        return shotPool[i]
    }
    private fun flyShots(rx: Float, rz: Float, nx: Float, nz: Float) {
        val p = play
        if (p == null) { for (i in shotShown) scene.removeEntity(shotPool[i].first); shotShown.clear(); return }
        if (shotPlanFor != p.id) {
            shotPlanFor = p.id
            shotPlan = runCatching { tc.engine.play.Projectiles.plan(p.motion, playView, p.board, p.ms, p.id) }.getOrDefault(emptyList()).take(MAX_SHOTS)
        }
        val ms = (android.os.SystemClock.uptimeMillis() - p.startMs).toInt()
        val now = HashSet<Int>()
        for ((i, s) in shotPlan.withIndex()) {
            // in flight, or the 120 ms flash where a hit lands
            val pos = tc.engine.play.Projectiles.at(s, ms) ?: if (s.hit && ms in s.landMs..s.landMs + 120) s.to else null
            if (pos == null) continue
            val (e, mi) = shotEntity(i)
            val flash = ms > s.landMs
            val glow = when (s.kind) { tc.engine.play.Projectiles.Kind.FLAME -> 6f; tc.engine.play.Projectiles.Kind.ORB -> 4f; tc.engine.play.Projectiles.Kind.GRENADE, tc.engine.play.Projectiles.Kind.SHELL -> 1f; else -> 3f } * (if (flash) 1.6f else 1f)
            mi.setParameter("tint", ((s.colour shr 16) and 255) / 255f * glow, ((s.colour shr 8) and 255) / 255f * glow, (s.colour and 255) / 255f * glow, 1f)
            // flame puffs grow as they go; streaks (tracer, lash, arrow) lie along their flight (APP-61), longer than wide
            val k = ((ms - s.launchMs).toFloat() / (s.landMs - s.launchMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            val sz = (s.size * (if (s.kind == tc.engine.play.Projectiles.Kind.FLAME) 0.5 + k else 1.0) * (if (flash) 2.5 else 1.0)).toFloat()
            val wide = when (s.kind) { tc.engine.play.Projectiles.Kind.TRACER -> 3f; tc.engine.play.Projectiles.Kind.LASH, tc.engine.play.Projectiles.Kind.ARROW -> 2f; else -> 1f }
            if (!flash && tc.engine.play.Projectiles.isStreak(s.kind)) setTransform(e, ribbon(s, ms, pos, sz * wide, sz))
            else setTransform(e, upright(rx, rz, nx, nz, sz, sz, pos.x.toFloat(), (pos.y - sz / 2).toFloat(), pos.z.toFloat()))
            if (i !in shotShown) scene.addEntity(e)
            now += i
        }
        for (i in shotShown) if (i !in now) scene.removeEntity(shotPool[i].first)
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
    private val landingPool = ArrayList<Pair<Int, MaterialInstance>>()   // the ring, then the motes
    private var ringTex: Texture? = null
    private var landingFor = -1
    private var landing: tc.engine.play.Projectiles.Landing? = null
    private var landingShown = false
    private fun landingEntities(): List<Pair<Int, MaterialInstance>> {
        if (landingPool.isEmpty()) {
            val ring = texture(ringBitmap()).also { ringTex = it }
            for (i in 0..tc.engine.play.Projectiles.MOTES) {
                val e = EntityManager.get().create()
                val mi = spriteMat.createInstance().apply { setParameter("tex", if (i == 0) ring else roundTex, sampler); setParameter("tint", 1f, 1f, 1f, 1f) }
                RenderableManager.Builder(1).boundingBox(Box(0f, 0.5f, 0f, 0.6f, 0.6f, 0.6f))
                    .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, quadVb, quadIb).material(0, mi)
                    .castShadows(false).receiveShadows(false).build(engine, e)
                landingPool += e to mi
            }
        }
        return landingPool
    }
    private fun hideLanding() {
        if (!landingShown) return
        for (p in landingPool) scene.removeEntity(p.first)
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
        val ms = (android.os.SystemClock.uptimeMillis() - p.startMs).toInt()
        val ring = l.ring; val puff = l.puff
        val r = ring?.radiusAt(ms); val k = puff?.part(ms)
        if (r == null && k == null) { hideLanding(); return }
        val pool = landingEntities()
        if (ring != null && r != null) {
            val (e, mi) = pool[0]
            if (!landingShown) {
                val fx = (p.motion as? tc.engine.sim.Motion.Strike)?.fx
                if (fx?.gas == true) mi.setParameter("tint", 1.2f, 2.6f, 0.8f, 1f) else if (fx?.fire == true) mi.setParameter("tint", 3f, 1.2f, 0.35f, 1f) else mi.setParameter("tint", 3f, 2.3f, 1.3f, 1f)
            }
            mi.setParameter("fade", ring.gone(ms))
            val c = ring.at
            setTransform(e, flat(RIGHT, 2 * r, DOWN_TABLE, 2 * r, tc.engine.play.TableCamera.UP, tc.engine.play.V3(c.x, c.y + 0.08, c.z - r)))
            if (!landingShown) scene.addEntity(e)
        } else if (puff != null && k != null) for (i in 0 until tc.engine.play.Projectiles.MOTES) {
            val (e, mi) = pool[i + 1]
            if (!landingShown) {
                fun lin(v: Int) = Math.pow((v and 255) / 255.0, 2.2).toFloat()
                mi.setParameter("tint", lin(puff.colour shr 16), lin(puff.colour shr 8), lin(puff.colour), 1f)
            }
            mi.setParameter("fade", k * k)
            val at = puff.mote(i, k); val sz = puff.size(i, k).toFloat()
            setTransform(e, upright(rx, rz, nx, nz, sz, sz, at.x.toFloat(), (at.y - sz / 2).toFloat(), at.z.toFloat()))
            if (!landingShown) scene.addEntity(e)
        }
        landingShown = true
    }
    /** A ring that fills its picture; its band is wide enough to stay whole when the picture is drawn small. */
    private fun ringBitmap(): Bitmap {
        val s = 256; val band = s * 0.06f
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = band; color = 0xFFFFFFFF.toInt() }
        Canvas(bmp).drawCircle(s / 2f, s / 2f, (s - band) / 2f - 1f, paint)
        return bmp
    }
    private fun roundBitmap(): Bitmap {
        val s = 32
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(s / 2f, s / 2f, s / 2f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        android.graphics.Canvas(bmp).drawCircle(s / 2f, s / 2f, s / 2f, paint)
        return bmp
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
                if (hit && t >= ti && t < ti + frac) { tgt.mi.setParameter("tint", 1.9f, 0.45f, 0.4f, 1f); flashed += mv.target }
                else if (mv.target in flashed) { val d = restDim[mv.target] ?: 1f; tgt.mi.setParameter("tint", d, d, d, 1f); flashed -= mv.target }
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
                        else standees.firstOrNull { it.id == who }?.let { st -> val f = footAt(st, System.nanoTime()); tc.engine.play.V3(f.x, f.y + st.height * 0.6, f.z) }
                    spot?.let { f ->
                        if (flashLight == 0) {
                            flashLight = EntityManager.get().create()
                            LightManager.Builder(LightManager.Type.POINT).color(1f, 0.8f, 0.5f).intensity(0f).falloff(0.3f).build(engine, flashLight)
                            scene.addEntity(flashLight)
                        }
                        val lm = engine.lightManager; val li = lm.getInstance(flashLight)
                        val c = when { mv.fx.gas -> floatArrayOf(0.5f, 1f, 0.4f); mv.fx.fire -> floatArrayOf(1f, 0.55f, 0.2f); else -> floatArrayOf(1f, 0.82f, 0.55f) }
                        lm.setColor(li, c[0], c[1], c[2])
                        lm.setPosition(li, (f.x * INCH).toFloat(), (f.y * INCH).toFloat(), (f.z * INCH).toFloat())
                        lit = k * Dials.FIRE_LUMENS * (if (mv.fx.blast > 0 || mv.fx.heavy) 4f else 2.5f)
                    }
                }
            }
        } else if (flashed.isNotEmpty()) {
            for (id in flashed) sprites[id]?.let { s -> val d = restDim[id] ?: 1f; s.mi.setParameter("tint", d, d, d, 1f) }
            flashed.clear()
        }
        if (flashLight != 0 && (lit > 0f || lightOn)) engine.lightManager.let { lm -> lm.setIntensity(lm.getInstance(flashLight), lit) }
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

    private fun setTransform(e: Int, m: FloatArray) {
        val tm = engine.transformManager
        var i = tm.getInstance(e)
        if (i == 0) i = tm.create(e)
        tm.setTransform(i, m)
    }

    // ------------------------------------------------------------------ helpers

    private fun loadMaterial(path: String): Material {
        val bytes = context.assets.open(path).use { it.readBytes() }
        val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes)
        buf.flip()
        return Material.Builder().payload(buf, bytes.size).build(engine)
    }

    private fun floats(a: FloatArray): ByteBuffer =
        ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).also { it.asFloatBuffer().put(a) }

    /** APP-171: `assets/terrain/terrain.png`, square layers one under another (`tools/terrain/bake.py`), as a texture array: about 1.8 MB with its mipmaps. */
    private fun loadTiles(): Texture {
        val bmp = context.assets.open("terrain/terrain.png").use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inScaled = false }) }!!
        val px = bmp.width; val layers = bmp.height / px
        val buf = ByteBuffer.allocateDirect(bmp.byteCount).order(ByteOrder.nativeOrder()).also { bmp.copyPixelsToBuffer(it); it.flip() }
        bmp.recycle()
        val t = Texture.Builder().width(px).height(px).depth(layers).levels(1 + (31 - Integer.numberOfLeadingZeros(px)))
            .sampler(Texture.Sampler.SAMPLER_2D_ARRAY).format(Texture.InternalFormat.SRGB8_A8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)
        t.setImage(engine, 0, 0, 0, 0, px, px, layers, Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.UBYTE))
        t.generateMipmaps(engine)
        return t
    }

    private fun texture(bmp: Bitmap): Texture {
        val levels = 1 + (31 - Integer.numberOfLeadingZeros(maxOf(bmp.width, bmp.height)))
        val t = Texture.Builder().width(bmp.width).height(bmp.height).levels(levels)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)
        TextureHelper.setBitmap(engine, t, 0, bmp)
        t.generateMipmaps(engine)
        return t
    }

    /** Placeholder art until real sprites exist: a hooded figure in the side's colours, the model's letter on its chest. */
    private fun figureBitmap(glyph: Char, mine: Boolean, baseMm: Int): Bitmap {
        val w = 128; val h = if (baseMm >= 50) 160 else 205
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val cloak = if (mine) 0xFF3E5470.toInt() else 0xFF6E1F22.toInt()
        val trim = if (mine) 0xFFD8B65A.toInt() else 0xFFE0C08A.toInt()
        val dark = 0xFF14100C.toInt()
        val big = baseMm >= 50
        // cloak: a wide bell from the shoulders to the ground, outlined dark like a pixel-art sprite
        val body = Path().apply {
            moveTo(w * 0.5f, h * 0.2f)
            cubicTo(w * 0.86f, h * 0.24f, w * (if (big) 0.98f else 0.9f), h * 0.7f, w * (if (big) 0.96f else 0.86f), h * 0.97f)
            lineTo(w * (if (big) 0.04f else 0.14f), h * 0.97f)
            cubicTo(w * (if (big) 0.02f else 0.1f), h * 0.7f, w * 0.14f, h * 0.24f, w * 0.5f, h * 0.2f)
            close()
        }
        p.style = Paint.Style.FILL; p.color = cloak; c.drawPath(body, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; p.color = dark; c.drawPath(body, p)
        // a weapon held across the body
        p.strokeWidth = 7f; p.color = 0xFF2A2420.toInt(); c.drawLine(w * 0.12f, h * 0.88f, w * 0.92f, h * 0.18f, p)
        p.strokeWidth = 3f; p.color = 0xFF8C8478.toInt(); c.drawLine(w * 0.12f, h * 0.88f, w * 0.92f, h * 0.18f, p)
        // head: helmet or hood, a lit rim on the right (the sun's side)
        val head = RectF(w * 0.32f, h * 0.02f, w * 0.68f, h * 0.02f + w * 0.36f)
        p.style = Paint.Style.FILL; p.color = if (mine) 0xFF7C848C.toInt() else 0xFF3A1416.toInt(); c.drawOval(head, p)
        p.color = 0xFF0C0A08.toInt(); c.drawRect(w * 0.38f, h * 0.02f + w * 0.15f, w * 0.62f, h * 0.02f + w * 0.21f, p)   // eye slit
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = dark; c.drawOval(head, p)
        // the letter on a trim-coloured badge
        p.style = Paint.Style.FILL; p.color = trim; c.drawCircle(w * 0.5f, h * 0.56f, w * 0.17f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f; p.color = dark; c.drawCircle(w * 0.5f, h * 0.56f, w * 0.17f, p)
        p.style = Paint.Style.FILL; p.color = dark; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = w * 0.26f
        c.drawText(glyph.toString(), w * 0.5f, h * 0.56f + w * 0.09f, p)
        return bmp
    }

    private fun emberBitmap(): Bitmap {
        val s = 64
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // a flame: a teardrop, hot at the bottom (masked material: the edge is the cut-out)
        p.shader = RadialGradient(s / 2f, s * 0.7f, s * 0.45f, intArrayOf(0xFFFFF2B0.toInt(), 0xFFFF9A2A.toInt(), 0xFFB8300A.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        val flame = Path().apply {
            moveTo(s / 2f, s * 0.05f)
            cubicTo(s * 0.7f, s * 0.35f, s * 0.9f, s * 0.6f, s * 0.75f, s * 0.85f)
            cubicTo(s * 0.62f, s * 0.98f, s * 0.38f, s * 0.98f, s * 0.25f, s * 0.85f)
            cubicTo(s * 0.1f, s * 0.6f, s * 0.3f, s * 0.35f, s / 2f, s * 0.05f)
            close()
        }
        Canvas(bmp).drawPath(flame, p)
        return bmp
    }

    fun destroy() {
        running = false
        asked++; meshes.shutdown()
        Choreographer.getInstance().removeFrameCallback(frame)
        uiHelper.detach()
        clearTerrain()
        clearHighlights()
        clearBaseDiscs()
        clearRanges()
        clearBlast()
        clearHaze()
        clearGhosts()
        for (s in sprites.values) dropSprite(s)
        sprites.clear()
        for (t in textures.values) engine.destroyTexture(t)
        for ((c, t) in cutTex.values) { engine.destroyTexture(t); c.bitmap.recycle() }
        cutTex.clear()
        engine.destroyTexture(emberTex); engine.destroyTexture(tilesTex)
        engine.destroyVertexBuffer(quadVb); engine.destroyIndexBuffer(quadIb)
        engine.destroyEntity(sun); EntityManager.get().destroy(sun)
        for ((e, mi) in shotPool) { scene.removeEntity(e); engine.destroyEntity(e); EntityManager.get().destroy(e); engine.destroyMaterialInstance(mi) }
        shotPool.clear()
        for ((e, mi) in landingPool) { scene.removeEntity(e); engine.destroyEntity(e); EntityManager.get().destroy(e); engine.destroyMaterialInstance(mi) }
        landingPool.clear(); ringTex?.let { engine.destroyTexture(it) }; ringTex = null
        if (shell != 0) { scene.removeEntity(shell); engine.destroyEntity(shell); EntityManager.get().destroy(shell); shell = 0 }
        shellMi?.let { engine.destroyMaterialInstance(it) }; shellMi = null
        if (flashLight != 0) { scene.removeEntity(flashLight); engine.destroyEntity(flashLight); EntityManager.get().destroy(flashLight); flashLight = 0 }
        engine.destroyMaterial(terrainMat); engine.destroyMaterial(spriteMat); engine.destroyMaterial(ghostMat); engine.destroyMaterial(highlightMat)
        engine.destroySkybox(skybox); engine.destroyIndirectLight(indirect); engine.destroyColorGrading(grading)
        engine.destroyRenderer(renderer); engine.destroyView(view); engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity); EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    /** How far start-up got, in the log (Logcat tag TC3D): when the app closes, the last line says which step it died in. */
    private fun step(what: String) { android.util.Log.i("TC3D", what) }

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
        // load Filament's native library when the class loads, before any field (the texture sampler) touches it
        init { Filament.init() }

        /** Metres per table inch. */
        const val INCH = 0.0254
        /** APP-168: how strongly the ball of a BLAST is filled (twice over, its near and far side; the unlit colour reads stronger than its alpha on the dark ground), and the line where terrain cuts it. */
        const val BLAST_FILL = 0.08f
        const val BLAST_RIM = 0.35f
        /** APP-228: the 2D map's haze (0xB9B4AA), linear. */
        private val SMOKE = floatArrayOf(0xB9 / 255f, 0xB4 / 255f, 0xAA / 255f).map { Math.pow(it.toDouble(), 2.2).toFloat() }.toFloatArray()
        /** How long a followed shot holds on its landing before the camera goes back (ms). */
        const val HOLD_MS = 700
        /** APP-42: at most this many projectiles at once (a pooled entity each). */
        const val MAX_SHOTS = 24
        /** APP-61: the two sides of a picture laid flat on the table. */
        private val RIGHT = tc.engine.play.V3(1.0, 0.0, 0.0)
        private val DOWN_TABLE = tc.engine.play.V3(0.0, 0.0, 1.0)
        /** How long a standee glides to its new spot (ns). */
        const val GLIDE_NS = 300_000_000L
        const val MAX_GLOW_LIGHTS = 8
        /** APP-50: how long the see-through cut takes to open and to close (ms). */
        /** APP-100: how much of the terrain in the middle of an open cut goes (1: all of it). */
        private const val OPEN = 1f
        const val CUT_IN_MS = 200f
        const val CUT_OUT_MS = 300f
    }
}
