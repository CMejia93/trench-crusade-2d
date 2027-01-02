package tc.app

import androidx.compose.ui.graphics.ImageBitmap

/*
 * APP-120: the little of Filament the 3D table uses, so that TableRenderer.kt draws the same table on Android (Filament's Java API, AndroidGpu.kt) and in the
 * browser (its JavaScript API). Everything here is told in Filament's own terms: metres, linear colours, matrices column by column. All calls are made on the UI
 * thread, but for [Gpu3d.pack] and [Gpu3d.packNormals].
 */

/** Something made on the graphics card, given back with [Gpu3d.destroy]. */
internal interface GpuHandle

/** The vertices of a mesh, in as many buffers as its [VertexLayout] has. */
internal interface GpuVertices : GpuHandle { fun set(buffer: Int, data: GpuData) }
internal interface GpuIndices : GpuHandle
internal interface GpuTexture : GpuHandle
/** Numbers packed for the graphics card. */
internal interface GpuData

/** A compiled material's settings for one thing it is drawn on. */
internal interface GpuInstance : GpuHandle {
    fun set(name: String, x: Float)
    fun set(name: String, x: Float, y: Float, z: Float)
    fun set(name: String, x: Float, y: Float, z: Float, w: Float)
    /** A `mat4`: 16 numbers, column by column. */
    fun setMatrix(name: String, m: FloatArray)
    fun set(name: String, texture: GpuTexture, sampler: GpuSampler)
    /** Draws only where something stands in front (Filament's depth is reversed, so "behind something" is a smaller depth). */
    fun onlyBehind()
}

/** A thing in the scene: a mesh with its material. It is made hidden. */
internal interface GpuNode : GpuHandle {
    fun show()
    fun hide()
    fun place(matrix: FloatArray)
}

/** A point light. It is made shining, at its place. */
internal interface GpuLight : GpuHandle {
    fun colour(r: Float, g: Float, b: Float)
    fun move(x: Float, y: Float, z: Float)
    fun strength(lumens: Float)
}

/** The materials in `assets/materials/` (src/main/materials, tools/build_materials.sh). */
internal enum class GpuMaterial(val file: String) { TERRAIN("terrain"), SPRITE("sprite"), GHOST("ghost"), HIGHLIGHT("highlight") }

/** What the buffers of a mesh hold, a buffer after another. */
internal enum class VertexLayout {
    /** Place (3), colour (4). */
    COLOURED,
    /** Place (3), place in the picture (2). */
    PICTURE,
    /** Place (3), tangent frame (4, [Gpu3d.packNormals]), colour (4), place in the tile and its layer (2 + 1). */
    TERRAIN,
}

internal enum class GpuSampler {
    /** Mipmaps, linear. */
    SMOOTH,
    /** APP-36: pixel art, nearest with no mipmaps, so the pixels stay sharp. */
    PIXEL,
    /** APP-171: the table's repeating pixel-art surfaces. */
    TILES,
}

/** The box a mesh lies in: its middle and half its size each way, in the mesh's own units. */
internal class GpuBox(val x: Float, val y: Float, val z: Float, val hx: Float, val hy: Float, val hz: Float)

internal interface Gpu3d {
    // ---- what is drawn
    fun instance(material: GpuMaterial): GpuInstance
    fun pack(a: FloatArray): GpuData
    fun pack(a: IntArray): GpuData
    /** The tangent frames (a quaternion a vertex) of [normals]. */
    fun packNormals(normals: FloatArray): GpuData
    fun vertices(count: Int, layout: VertexLayout): GpuVertices
    fun indices(count: Int, data: GpuData): GpuIndices
    /** Draws later the higher its [priority] (0 to 7; Filament's own default is 4). */
    fun node(v: GpuVertices, i: GpuIndices, inst: GpuInstance, box: GpuBox, priority: Int = 4, casts: Boolean = false, receives: Boolean = false): GpuNode
    /** [image] as a texture, its colours multiplied by its alpha. */
    fun texture(image: ImageBitmap, mipmaps: Boolean): GpuTexture
    /** APP-171: `terrain/terrain.png`, square layers one under another (`tools/terrain/bake.py`), as a texture array with mipmaps: about 1.8 MB. */
    fun tiles(): GpuTexture
    fun light(r: Float, g: Float, b: Float, lumens: Float, falloff: Float, x: Float, y: Float, z: Float): GpuLight
    /** Takes [h] off the scene, if it is there, and gives it back. */
    fun destroy(h: GpuHandle)

    // ---- the look
    fun sky(r: Float, g: Float, b: Float)
    /** Light from everywhere alike. */
    fun ambient(r: Float, g: Float, b: Float)
    fun sun(r: Float, g: Float, b: Float, lux: Float, dx: Float, dy: Float, dz: Float, angularRadius: Float, shadowMap: Int, constantBias: Float, normalBias: Float)
    fun exposure(aperture: Float, shutter: Float, iso: Float)
    /** Filmic tone curve, then these. */
    fun grading(contrast: Float, saturation: Float, vibrance: Float)
    fun bloom(on: Boolean, strength: Float, levels: Int)
    fun vignette(midPoint: Float, feather: Float, roundness: Float, r: Float, g: Float, b: Float)
    fun fog(density: Float, maxOpacity: Float, r: Float, g: Float, b: Float, height: Float, heightFalloff: Float, distance: Float)
    fun occlusion(on: Boolean, radius: Float, intensity: Float, power: Float)
    /** Draws at this share of the full resolution, each way (1: all of it). */
    fun resolution(scale: Float)

    /** The graphics card's name where the table must adapt to it ([SpeedGuard]): the web, which runs on any; null on Android. */
    val card: String?
    /** APP-239: null where there is nothing to try out (Android). */
    val trial: GpuTrial? get() = null

    // ---- the camera and the frames
    /** [fovDeg] from top to bottom. */
    fun lens(fovDeg: Double, aspect: Double, near: Double, far: Double)
    fun look(ex: Double, ey: Double, ez: Double, tx: Double, ty: Double, tz: Double)
    /** Told when there is a new surface to draw on. */
    var onSurface: () -> Unit
    /** Told the size of the surface in pixels. */
    var onResize: (Int, Int) -> Unit
    /** There is a surface, so frames may be asked for. */
    val hasSurface: Boolean
    /** That surface can be drawn on now. */
    val canDraw: Boolean
    /** Calls [then] once, at the next refresh of the screen, with its time in ns. */
    fun nextFrame(then: (Long) -> Unit)
    /** Draws the scene; false when Filament refused the frame (the graphics card is behind) or it is not whole yet (APP-240): ask again. */
    fun draw(now: Long): Boolean

    /** APP-240: the page has one thread, so whatever takes long goes through [work], a piece at a time. */
    val pieces: Boolean get() = false
    /** APP-240: the graphics card has done what starting up asked of it; until then whatever the page draws waits behind that. */
    val caughtUp: Boolean get() = true
    /**
     * APP-262: whether the picture last drawn when this was first asked is done, not only handed over; asked again every frame until it is.
     * Never waits. True at once where [draw] already says so (the web).
     */
    fun pictured(): Boolean = true
    /** APP-240: the table shows for the first time: told once, after the first whole frame. */
    fun opened() {}
    /** Runs [make] away from the UI thread where there is another, else one a frame, in order; then [done] on it; not after [stop]. */
    fun <T> work(make: () -> T, done: (Result<T>) -> Unit)
    /** No more frames, surfaces or work; what was made can still be destroyed. */
    fun stop()
    fun close()
}

/** A line in the platform's log (Android: Logcat tag TC3D), with [e] when something failed. */
internal expect fun log3d(what: String, e: Throwable? = null)
