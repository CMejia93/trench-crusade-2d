package tc.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Fence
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors

/** APP-120: the 3D table's [Gpu3d] on Android: Filament's Java API on a [SurfaceView]. All calls run on the main thread, but for [pack] and [packNormals]. */
internal class AndroidGpu(private val context: Context) : Gpu3d {
    private class Data(val bytes: ByteBuffer) : GpuData
    private inner class Vertices(val vb: VertexBuffer) : GpuVertices { override fun set(buffer: Int, data: GpuData) = vb.setBufferAt(engine, buffer, (data as Data).bytes) }
    private class Indices(val ib: IndexBuffer) : GpuIndices
    private class Tex(val texture: Texture) : GpuTexture
    private inner class Instance(val mi: MaterialInstance) : GpuInstance {
        override fun set(name: String, x: Float) = mi.setParameter(name, x)
        override fun set(name: String, x: Float, y: Float, z: Float) = mi.setParameter(name, x, y, z)
        override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = mi.setParameter(name, x, y, z, w)
        override fun setMatrix(name: String, m: FloatArray) = mi.setParameter(name, MaterialInstance.FloatElement.MAT4, m, 0, 1)
        override fun set(name: String, texture: GpuTexture, sampler: GpuSampler) = mi.setParameter(name, (texture as Tex).texture, samplers.getValue(sampler))
        override fun onlyBehind() = mi.setDepthFunc(TextureSampler.CompareFunction.LESS)
    }
    private inner class Node(val entity: Int) : GpuNode {
        override fun show() = scene.addEntity(entity)
        override fun hide() = scene.removeEntity(entity)
        override fun place(matrix: FloatArray) {
            val tm = engine.transformManager
            var i = tm.getInstance(entity)
            if (i == 0) i = tm.create(entity)
            tm.setTransform(i, matrix)
        }
    }
    private inner class Light(val entity: Int) : GpuLight {
        private val lm get() = engine.lightManager
        override fun colour(r: Float, g: Float, b: Float) = lm.setColor(lm.getInstance(entity), r, g, b)
        override fun move(x: Float, y: Float, z: Float) = lm.setPosition(lm.getInstance(entity), x, y, z)
        override fun strength(lumens: Float) = lm.setIntensity(lm.getInstance(entity), lumens)
    }

    private val samplers = mapOf(
        GpuSampler.SMOOTH to TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE),
        GpuSampler.PIXEL to TextureSampler(TextureSampler.MinFilter.NEAREST, TextureSampler.MagFilter.NEAREST, TextureSampler.WrapMode.CLAMP_TO_EDGE),
        GpuSampler.TILES to TextureSampler(TextureSampler.MinFilter.NEAREST_MIPMAP_LINEAR, TextureSampler.MagFilter.NEAREST, TextureSampler.WrapMode.REPEAT),
    )
    private val engine: Engine
    private val renderer: Renderer
    private val scene: Scene
    private val view: View
    private val camera: Camera
    private val cameraEntity: Int
    private val materials: Map<GpuMaterial, Material>
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)
    private var swapChain: SwapChain? = null
    private var surfaceView: SurfaceView? = null
    private var skybox: Skybox? = null
    private var indirect: IndirectLight? = null
    private var sun = 0
    private var colours: ColorGrading? = null
    /** APP-219: kept here because a ToneMapper frees its native part when garbage collected, and ColorGrading.Builder holds only its address. */
    private val toneMapper = ToneMapper.Filmic()

    init {
        log3d("engine")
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
        view.setAntiAliasing(View.AntiAliasing.FXAA)
        view.setShadowType(View.ShadowType.DPCF)
        log3d("materials")
        materials = GpuMaterial.entries.associateWith { m ->
            val bytes = context.assets.open("materials/${m.file}.filamat").use { it.readBytes() }
            Material.Builder().payload(direct(bytes.size).put(bytes).also { it.flip() }, bytes.size).build(engine)
        }
        uiHelper.setRenderCallback(object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                log3d("swap chain")
                swapChain = engine.createSwapChain(surface)
                // APP-206: a 120 Hz screen need not refresh the table twice as often as it is drawn
                if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { surface.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) }
                onSurface()
                surfaceView?.display?.let { displayHelper.attach(renderer, it) }
            }
            override fun onDetachedFromSurface() {
                displayHelper.detach()
                dropFence()
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                swapChain = null
            }
            override fun onResized(w: Int, h: Int) {
                view.setViewport(Viewport(0, 0, maxOf(1, w), maxOf(1, h)))
                onResize(w, h)
            }
        })
    }

    fun attach(sv: SurfaceView) {
        log3d("attach")
        surfaceView = sv
        uiHelper.attachTo(sv)
    }

    // ------------------------------------------------------------------ what is drawn

    private fun direct(bytes: Int): ByteBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())

    override fun instance(material: GpuMaterial): GpuInstance = Instance(materials.getValue(material).createInstance())
    // each time a buffer of its own: Filament reads it later
    override fun pack(a: FloatArray): GpuData = Data(direct(a.size * 4).also { it.asFloatBuffer().put(a) })
    override fun pack(a: IntArray): GpuData = Data(direct(a.size * 4).also { it.asIntBuffer().put(a) })
    override fun packNormals(normals: FloatArray): GpuData {
        val n = normals.size / 3; val quats = direct(n * 16)
        val so = SurfaceOrientation.Builder().vertexCount(n).normals(direct(normals.size * 4).asFloatBuffer().also { it.put(normals); it.flip() }).build()
        so.getQuatsAsFloat(quats.asFloatBuffer())
        so.destroy()
        return Data(quats)
    }

    override fun vertices(count: Int, layout: VertexLayout): GpuVertices {
        val b = VertexBuffer.Builder().vertexCount(count)
        fun has(what: VertexBuffer.VertexAttribute, buffer: Int, type: VertexBuffer.AttributeType, stride: Int, offset: Int = 0) { b.attribute(what, buffer, type, offset, stride) }
        has(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 12)
        when (layout) {
            VertexLayout.COLOURED -> { b.bufferCount(2); has(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 16) }
            VertexLayout.PICTURE -> { b.bufferCount(2); has(VertexBuffer.VertexAttribute.UV0, 1, VertexBuffer.AttributeType.FLOAT2, 8) }
            VertexLayout.TERRAIN -> {
                b.bufferCount(4)
                has(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 16)
                has(VertexBuffer.VertexAttribute.COLOR, 2, VertexBuffer.AttributeType.FLOAT4, 16)
                has(VertexBuffer.VertexAttribute.UV0, 3, VertexBuffer.AttributeType.FLOAT2, 12)
                has(VertexBuffer.VertexAttribute.UV1, 3, VertexBuffer.AttributeType.FLOAT, 12, offset = 8)
            }
        }
        return Vertices(b.build(engine))
    }

    override fun indices(count: Int, data: GpuData): GpuIndices =
        Indices(IndexBuffer.Builder().indexCount(count).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine).also { it.setBuffer(engine, (data as Data).bytes) })

    override fun node(v: GpuVertices, i: GpuIndices, inst: GpuInstance, box: GpuBox, priority: Int, casts: Boolean, receives: Boolean): GpuNode {
        val e = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box(box.x, box.y, box.z, box.hx, box.hy, box.hz))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, (v as Vertices).vb, (i as Indices).ib)
            .material(0, (inst as Instance).mi)
            .priority(priority).castShadows(casts).receiveShadows(receives)
            .build(engine, e)
        return Node(e)
    }

    private fun levels(px: Int) = 1 + (31 - Integer.numberOfLeadingZeros(px))

    override fun texture(image: ImageBitmap, mipmaps: Boolean): GpuTexture {
        val bmp = image.asAndroidBitmap()
        val b = Texture.Builder().width(bmp.width).height(bmp.height).levels(if (mipmaps) levels(maxOf(bmp.width, bmp.height)) else 1)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8)
        if (mipmaps) b.usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
        val t = b.build(engine)
        TextureHelper.setBitmap(engine, t, 0, bmp)
        if (mipmaps) t.generateMipmaps(engine)
        return Tex(t)
    }

    override fun tiles(): GpuTexture {
        val bmp: Bitmap = context.assets.open("terrain/terrain.png").use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false }) }!!
        val px = bmp.width; val layers = bmp.height / px
        val buf = direct(bmp.byteCount).also { bmp.copyPixelsToBuffer(it); it.flip() }
        bmp.recycle()
        val t = Texture.Builder().width(px).height(px).depth(layers).levels(levels(px))
            .sampler(Texture.Sampler.SAMPLER_2D_ARRAY).format(Texture.InternalFormat.SRGB8_A8)
            .usage(Texture.Usage.DEFAULT or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)
        t.setImage(engine, 0, 0, 0, 0, px, px, layers, Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.UBYTE))
        t.generateMipmaps(engine)
        return Tex(t)
    }

    override fun light(r: Float, g: Float, b: Float, lumens: Float, falloff: Float, x: Float, y: Float, z: Float): GpuLight {
        val e = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.POINT).color(r, g, b).intensity(lumens).falloff(falloff).position(x, y, z).build(engine, e)
        scene.addEntity(e)
        return Light(e)
    }

    private fun destroyEntity(e: Int) { scene.removeEntity(e); engine.destroyEntity(e); EntityManager.get().destroy(e) }
    override fun destroy(h: GpuHandle) = when (h) {
        is Node -> destroyEntity(h.entity)
        is Light -> destroyEntity(h.entity)
        is Instance -> engine.destroyMaterialInstance(h.mi)
        is Vertices -> engine.destroyVertexBuffer(h.vb)
        is Indices -> engine.destroyIndexBuffer(h.ib)
        is Tex -> engine.destroyTexture(h.texture)
        else -> error("not made here: $h")
    }

    // ------------------------------------------------------------------ the look

    override fun sky(r: Float, g: Float, b: Float) { skybox = Skybox.Builder().color(r, g, b, 1f).build(engine).also { scene.setSkybox(it) } }
    override fun ambient(r: Float, g: Float, b: Float) {
        indirect = IndirectLight.Builder().irradiance(1, floatArrayOf(r, g, b)).intensity(1f).build(engine).also { scene.setIndirectLight(it) }
    }
    override fun sun(r: Float, g: Float, b: Float, lux: Float, dx: Float, dy: Float, dz: Float, angularRadius: Float, shadowMap: Int, constantBias: Float, normalBias: Float) {
        sun = EntityManager.get().create()
        val so = LightManager.ShadowOptions().apply { mapSize = shadowMap; shadowCascades = 1; this.constantBias = constantBias; this.normalBias = normalBias; stable = false }
        LightManager.Builder(LightManager.Type.SUN)
            .color(r, g, b).intensity(lux).direction(dx, dy, dz).sunAngularRadius(angularRadius)
            .castShadows(true).shadowOptions(so)
            .build(engine, sun)
        scene.addEntity(sun)
    }
    override fun exposure(aperture: Float, shutter: Float, iso: Float) = camera.setExposure(aperture, shutter, iso)
    override fun grading(contrast: Float, saturation: Float, vibrance: Float) {
        colours = ColorGrading.Builder().toneMapper(toneMapper).contrast(contrast).saturation(saturation).vibrance(vibrance).build(engine).also { view.setColorGrading(it) }
    }
    override fun bloom(on: Boolean, strength: Float, levels: Int) = view.setBloomOptions(View.BloomOptions().apply { enabled = on; this.strength = strength; threshold = true; this.levels = levels })
    override fun vignette(midPoint: Float, feather: Float, roundness: Float, r: Float, g: Float, b: Float) =
        view.setVignetteOptions(View.VignetteOptions().apply { enabled = true; this.midPoint = midPoint; this.feather = feather; this.roundness = roundness; color = floatArrayOf(r, g, b, 1f) })
    override fun fog(density: Float, maxOpacity: Float, r: Float, g: Float, b: Float, height: Float, heightFalloff: Float, distance: Float) =
        view.setFogOptions(View.FogOptions().apply { enabled = true; this.density = density; maximumOpacity = maxOpacity; color = floatArrayOf(r, g, b); this.height = height; this.heightFalloff = heightFalloff; this.distance = distance })
    override fun occlusion(on: Boolean, radius: Float, intensity: Float, power: Float) =
        view.setAmbientOcclusionOptions(View.AmbientOcclusionOptions().apply { enabled = on; this.radius = radius; this.intensity = intensity; this.power = power })
    // equal scales fix the resolution (nothing is measured, so every phone can do it)
    override fun resolution(scale: Float) =
        view.setDynamicResolutionOptions(View.DynamicResolutionOptions().apply { enabled = scale != 1f; homogeneousScaling = true; minScale = scale; maxScale = scale })

    override val card: String? get() = null

    // ------------------------------------------------------------------ the camera and the frames

    override fun lens(fovDeg: Double, aspect: Double, near: Double, far: Double) = camera.setProjection(fovDeg, aspect, near, far, Camera.Fov.VERTICAL)
    override fun look(ex: Double, ey: Double, ez: Double, tx: Double, ty: Double, tz: Double) = camera.lookAt(ex, ey, ez, tx, ty, tz, 0.0, 1.0, 0.0)

    override var onSurface: () -> Unit = {}
    override var onResize: (Int, Int) -> Unit = { _, _ -> }
    override val hasSurface: Boolean get() = swapChain != null
    override val canDraw: Boolean get() = swapChain != null && uiHelper.isReadyToRender

    private var due: ((Long) -> Unit)? = null
    private val tick = Choreographer.FrameCallback { now -> due?.let { due = null; it(now) } }
    override fun nextFrame(then: (Long) -> Unit) { due = then; Choreographer.getInstance().postFrameCallback(tick) }

    override fun draw(now: Long): Boolean {
        val sc = swapChain ?: return false
        if (!renderer.beginFrame(sc, now)) return false
        renderer.render(view); renderer.endFrame()
        return true
    }

    /** APP-262: passed once the graphics card is through with everything asked of it before, the shaders of the first frame included. */
    private var fence: Fence? = null
    private fun dropFence() { fence?.let { engine.destroyFence(it) }; fence = null }
    override fun pictured(): Boolean {
        val f = fence ?: engine.createFence().also { fence = it }
        if (f.wait(Fence.Mode.FLUSH, 0L) == Fence.FenceStatus.TIMEOUT_EXPIRED) return false
        dropFence(); return true
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var stopped = false
    override fun <T> work(make: () -> T, done: (Result<T>) -> Unit) {
        worker.execute { val r = runCatching(make); main.post { if (!stopped) done(r) } }
    }

    override fun stop() {
        stopped = true; worker.shutdown()
        due = null; Choreographer.getInstance().removeFrameCallback(tick)
        uiHelper.detach()
    }

    override fun close() {
        dropFence()
        if (sun != 0) { engine.destroyEntity(sun); EntityManager.get().destroy(sun) }
        materials.values.forEach { engine.destroyMaterial(it) }
        skybox?.let { engine.destroySkybox(it) }; indirect?.let { engine.destroyIndirectLight(it) }; colours?.let { engine.destroyColorGrading(it) }
        engine.destroyRenderer(renderer); engine.destroyView(view); engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity); EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    companion object {
        // load Filament's native library when the class loads, before any field (the texture samplers) touches it
        init { Filament.init() }
    }
}

internal actual fun log3d(what: String, e: Throwable?) { if (e == null) android.util.Log.i("TC3D", what) else android.util.Log.e("TC3D", what, e) }
