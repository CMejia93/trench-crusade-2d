@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorInfo
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import org.khronos.webgl.ArrayBufferView
import org.khronos.webgl.Float32Array
import org.khronos.webgl.Float64Array
import org.khronos.webgl.Int32Array
import org.khronos.webgl.toDoubleArray
import org.khronos.webgl.toFloat32Array
import org.khronos.webgl.toInt32Array
import org.khronos.webgl.toInt8Array
import org.khronos.webgl.Uint32Array
import kotlin.js.Promise

/** APP-120: the table of `src/wasmJsMain/table3d/gpu.mjs`, which calls Filament's JavaScript API. What it makes is handed back as it came. */
internal external interface PageTable : JsAny {
    fun instance(material: Int): JsAny
    fun set1(mi: JsAny, name: String, x: Float)
    fun set3(mi: JsAny, name: String, x: Float, y: Float, z: Float)
    fun set4(mi: JsAny, name: String, x: Float, y: Float, z: Float, w: Float)
    fun setMatrix(mi: JsAny, name: String, m: Float32Array)
    fun setTexture(mi: JsAny, name: String, texture: JsAny, sampler: Int)
    fun onlyBehind(mi: JsAny)
    fun normals(a: Float32Array): ArrayBufferView
    fun vertices(count: Int, layout: Int): JsAny
    fun fill(vb: JsAny, buffer: Int, data: ArrayBufferView)
    fun indices(count: Int, data: ArrayBufferView): JsAny
    fun node(vb: JsAny, ib: JsAny, mi: JsAny, x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, priority: Int, casts: Boolean, receives: Boolean): JsAny
    fun show(e: JsAny)
    fun hide(e: JsAny)
    fun place(e: JsAny, m: Float32Array)
    fun picture(data: ArrayBufferView, w: Int, h: Int, layers: Int, mipmaps: Boolean): JsAny
    fun tiles(): JsAny
    fun sheet(picture: JsAny, frameW: Int, frameH: Int, rows: Int32Array, w: Int): JsAny
    fun light(r: Float, g: Float, b: Float, lumens: Float, falloff: Float, x: Float, y: Float, z: Float): JsAny
    fun lightColour(e: JsAny, r: Float, g: Float, b: Float)
    fun lightAt(e: JsAny, x: Float, y: Float, z: Float)
    fun lightStrength(e: JsAny, lumens: Float)
    fun dropEntity(e: JsAny)
    fun dropInstance(o: JsAny)
    fun dropVertices(o: JsAny)
    fun dropIndices(o: JsAny)
    fun dropTexture(o: JsAny)
    fun sky(r: Float, g: Float, b: Float)
    fun ambient(r: Float, g: Float, b: Float)
    fun sun(r: Float, g: Float, b: Float, lux: Float, x: Float, y: Float, z: Float, radius: Float, mapSize: Int, constantBias: Float, normalBias: Float)
    fun exposure(aperture: Float, shutter: Float, iso: Float)
    fun grading(contrast: Float, saturation: Float, vibrance: Float)
    fun bloom(on: Boolean, strength: Float, levels: Int)
    fun vignette(midPoint: Float, feather: Float, roundness: Float, r: Float, g: Float, b: Float)
    fun fog(density: Float, maxOpacity: Float, r: Float, g: Float, b: Float, height: Float, heightFalloff: Float, distance: Float)
    fun occlusion(on: Boolean, radius: Float, intensity: Float, power: Float)
    fun resolution(scale: Float)
    fun lens(fov: Double, aspect: Double, near: Double, far: Double)
    fun look(ex: Double, ey: Double, ez: Double, tx: Double, ty: Double, tz: Double)
    fun at(x: Double, y: Double, w: Double, h: Double, pw: Int, ph: Int): Boolean
    fun nextFrame(then: (Double) -> Unit)
    fun card(): String
    fun sunShadow(on: Boolean)
    fun layer(on: Boolean)
    fun skipping(on: Boolean)
    fun watch()
    fun seen(): Float64Array
    fun draw(force: Boolean): Boolean
    fun opened()
    fun caughtUp(): Boolean
    fun soon(job: () -> Unit)
    fun stop()
    fun close()
}

/** Downloads what the 3D table needs, the first time, and starts it; [lost] is told when the browser takes the graphics card back (index.html). */
internal fun openPageTable(lost: () -> Unit): Promise<PageTable> = openPageTable(lost) { part, ms -> uptimeMillis().let { OpenClock.part(part, ms.toLong(), it); if (OpenClock.running) markPart(part, it - ms.toLong()) } }
/** [timed]: told the ms each part of the work took (APP-240). */
private fun openPageTable(lost: () -> Unit, timed: (String, Double) -> Unit): Promise<PageTable> = js("window.openTable3d(lost, timed)")

/** APP-120: the 3D table's [Gpu3d] in the browser: Filament on a canvas of the page's own, under Compose's ([GpuSurface]). */
internal class WebGpu(private val page: PageTable) : Gpu3d {
    private class Data(val a: ArrayBufferView) : GpuData
    private inner class Vertices(val o: JsAny) : GpuVertices { override fun set(buffer: Int, data: GpuData) = page.fill(o, buffer, (data as Data).a) }
    private class Indices(val o: JsAny) : GpuIndices
    private class Tex(val o: JsAny) : GpuTexture
    private inner class Instance(val o: JsAny) : GpuInstance {
        override fun set(name: String, x: Float) = page.set1(o, name, x)
        override fun set(name: String, x: Float, y: Float, z: Float) = page.set3(o, name, x, y, z)
        override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = page.set4(o, name, x, y, z, w)
        override fun setMatrix(name: String, m: FloatArray) = page.setMatrix(o, name, m.toFloat32Array())
        override fun set(name: String, texture: GpuTexture, sampler: GpuSampler) = page.setTexture(o, name, (texture as Tex).o, sampler.ordinal)
        override fun onlyBehind() = page.onlyBehind(o)
    }
    private inner class Node(val o: JsAny) : GpuNode {
        override fun show() = page.show(o)
        override fun hide() = page.hide(o)
        override fun place(matrix: FloatArray) = page.place(o, matrix.toFloat32Array())
    }
    private inner class Light(val o: JsAny) : GpuLight {
        override fun colour(r: Float, g: Float, b: Float) = page.lightColour(o, r, g, b)
        override fun move(x: Float, y: Float, z: Float) = page.lightAt(o, x, y, z)
        override fun strength(lumens: Float) = page.lightStrength(o, lumens)
    }

    override fun instance(material: GpuMaterial): GpuInstance = Instance(page.instance(material.ordinal))
    override fun pack(a: FloatArray): GpuData = timedPart(OpenClock.PACK) { Data(a.toFloat32Array()) }
    override fun pack(a: IntArray): GpuData = timedPart(OpenClock.PACK) { Data(a.toInt32Array().let { Uint32Array(it.buffer, it.byteOffset, it.length) }) }
    override fun packNormals(normals: FloatArray): GpuData = normals.let { n -> val a = timedPart(OpenClock.PACK) { n.toFloat32Array() }; Data(timedPart("normals") { page.normals(a) }) }
    override fun vertices(count: Int, layout: VertexLayout): GpuVertices = Vertices(page.vertices(count, layout.ordinal))
    override fun indices(count: Int, data: GpuData): GpuIndices = Indices(page.indices(count, (data as Data).a))
    override fun node(v: GpuVertices, i: GpuIndices, inst: GpuInstance, box: GpuBox, priority: Int, casts: Boolean, receives: Boolean): GpuNode =
        Node(page.node((v as Vertices).o, (i as Indices).o, (inst as Instance).o, box.x, box.y, box.z, box.hx, box.hy, box.hz, priority, casts, receives))
    override fun texture(image: ImageBitmap, mipmaps: Boolean): GpuTexture = timedPart("picture") {
        val info = ImageInfo(ColorInfo(ColorType.RGBA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB), image.width, image.height)
        val px = checkNotNull(image.asSkiaBitmap().readPixels(info, image.width * 4, 0, 0))
        Tex(page.picture(px.toInt8Array(), image.width, image.height, 0, mipmaps))
    }
    /** The rows of a sheet the browser unpacked ([picture]) at [rows], each a row of frames, one under another and [w] wide. Its pixels never come to Kotlin: that took 25 ms a MB. */
    fun sheet(picture: JsAny, frameW: Int, frameH: Int, rows: IntArray, w: Int): GpuTexture = Tex(page.sheet(picture, frameW, frameH, rows.toInt32Array(), w))
    override fun tiles(): GpuTexture = timedPart("tiles") { Tex(page.tiles()) }
    override fun light(r: Float, g: Float, b: Float, lumens: Float, falloff: Float, x: Float, y: Float, z: Float): GpuLight = Light(page.light(r, g, b, lumens, falloff, x, y, z))
    override fun destroy(h: GpuHandle) = when (h) {
        is Node -> page.dropEntity(h.o)
        is Light -> page.dropEntity(h.o)
        is Instance -> page.dropInstance(h.o)
        is Vertices -> page.dropVertices(h.o)
        is Indices -> page.dropIndices(h.o)
        is Tex -> page.dropTexture(h.o)
        else -> error("not made here: $h")
    }

    override fun sky(r: Float, g: Float, b: Float) = page.sky(r, g, b)
    override fun ambient(r: Float, g: Float, b: Float) = page.ambient(r, g, b)
    override fun sun(r: Float, g: Float, b: Float, lux: Float, dx: Float, dy: Float, dz: Float, angularRadius: Float, shadowMap: Int, constantBias: Float, normalBias: Float) =
        page.sun(r, g, b, lux, dx, dy, dz, angularRadius, shadowMap, constantBias, normalBias)
    override fun exposure(aperture: Float, shutter: Float, iso: Float) = page.exposure(aperture, shutter, iso)
    override fun grading(contrast: Float, saturation: Float, vibrance: Float) = page.grading(contrast, saturation, vibrance)
    override fun bloom(on: Boolean, strength: Float, levels: Int) = page.bloom(on, strength, levels)
    override fun vignette(midPoint: Float, feather: Float, roundness: Float, r: Float, g: Float, b: Float) = page.vignette(midPoint, feather, roundness, r, g, b)
    override fun fog(density: Float, maxOpacity: Float, r: Float, g: Float, b: Float, height: Float, heightFalloff: Float, distance: Float) =
        page.fog(density, maxOpacity, r, g, b, height, heightFalloff, distance)
    override fun occlusion(on: Boolean, radius: Float, intensity: Float, power: Float) = page.occlusion(on, radius, intensity, power)
    override fun resolution(scale: Float) = page.resolution(scale)

    override val card: String by lazy { page.card() }

    override val trial = object : GpuTrial {
        override val density: Double get() = place?.let { it.pw / it.w } ?: 1.0
        override fun sharpness(most: Double) { this@WebGpu.most = most; put() }
        override fun sunShadow(on: Boolean) = page.sunShadow(on)
        override fun layer(on: Boolean) = page.layer(on)
        override fun skipping(on: Boolean) = page.skipping(on)
        override fun watch() = page.watch()
        /** The page's numbers: late frames, its own ms, then when each frame was drawn. */
        override fun seen(): TableTimes = page.seen().toDoubleArray().let { TableTimes(it.drop(2), it[0].toInt(), it[1]) }
    }

    override fun lens(fovDeg: Double, aspect: Double, near: Double, far: Double) = page.lens(fovDeg, aspect, near, far)
    override fun look(ex: Double, ey: Double, ez: Double, tx: Double, ty: Double, tz: Double) = page.look(ex, ey, ez, tx, ty, tz)

    override var onSurface: () -> Unit = {}
    override var onResize: (Int, Int) -> Unit = { _, _ -> }
    override var hasSurface = false; private set
    override val canDraw: Boolean get() = hasSurface
    private var stopped = false

    private class Place(val x: Double, val y: Double, val w: Double, val h: Double, val pw: Int, val ph: Int)
    private var place: Place? = null
    private var most = TABLE_SHARPNESS

    /** The table's place on the page: [x], [y] and the size in the page's pixels (points), [pw] x [ph] in the screen's. */
    fun at(x: Double, y: Double, w: Double, h: Double, pw: Int, ph: Int) {
        if (pw < 1 || ph < 1) return
        place = Place(x, y, w, h, pw, ph)
        put()
    }
    /** APP-239: drawn at no more than [most] pixels to the point; the browser stretches it over its place. */
    private fun put() {
        val p = place ?: return
        if (stopped) return
        val k = p.pw / p.w; val pw = tablePixels(p.pw, k, most); val ph = tablePixels(p.ph, k, most)
        if (page.at(p.x, p.y, p.w, p.h, pw, ph)) onResize(pw, ph)
        if (!hasSurface) { hasSurface = true; onSurface() }
    }

    override fun nextFrame(then: (Long) -> Unit) = page.nextFrame { ms -> then((ms * 1e6).toLong()) }
    override fun draw(now: Long): Boolean = timedPart(OpenClock.FRAME) { page.draw(false) }
    override val pieces: Boolean get() = true
    override fun opened() = page.opened()
    override val caughtUp: Boolean get() = page.caughtUp()
    /** The page has one thread: a job a frame, so that it still answers between them (APP-240). */
    override fun <T> work(make: () -> T, done: (Result<T>) -> Unit) = page.soon { done(runCatching(make)) }
    override fun stop() { stopped = true; hasSurface = false; page.stop() }
    override fun close() = page.close()
}
