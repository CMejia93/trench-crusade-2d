package tc.app

import androidx.compose.ui.graphics.ImageBitmap

/** APP-120: a [Gpu3d] that draws nothing and keeps count: what is alive, what was made, and that nothing is used after it was given back. */
internal class FakeGpu(override val pieces: Boolean = false) : Gpu3d {
    val alive = LinkedHashSet<GpuHandle>()
    /** Everything ever made. */
    var made = 0; private set
    /** What this fake says when a frame is drawn: false, a refused frame. */
    var takes = true
    var asked = 0; private set
    var closed = false; private set
    /** How often the renderer said the table shows for the first time. */
    var openings = 0; private set
    private var due: ((Long) -> Unit)? = null
    /** Work waiting for [finishWork]. */
    val waiting = ArrayDeque<() -> Unit>()
    var surface = false
    val sets = HashMap<String, List<Float>>()

    class Data(val size: Int) : GpuData
    private fun <T : GpuHandle> made(h: T): T { check(!closed); made++; alive += h; return h }
    private fun used(h: GpuHandle) = check(h in alive) { "$h was given back" }

    inner class Vertices(val count: Int, val layout: VertexLayout) : GpuVertices {
        override fun set(buffer: Int, data: GpuData) {
            used(this)
            val wide = when (layout) { VertexLayout.COLOURED -> listOf(3, 4); VertexLayout.PICTURE -> listOf(3, 2); VertexLayout.TERRAIN -> listOf(3, 4, 4, 3) }[buffer]
            check((data as Data).size == count * wide) { "$layout buffer $buffer: ${data.size} numbers for $count corners" }
        }
    }
    class Indices(val count: Int) : GpuIndices
    class Tex(val image: ImageBitmap?) : GpuTexture
    inner class Instance(val material: GpuMaterial) : GpuInstance {
        val textures = HashMap<String, Tex>()
        private fun put(name: String, vararg v: Float) { used(this); sets["${material.file}.$name"] = v.toList() }
        override fun set(name: String, x: Float) = put(name, x)
        override fun set(name: String, x: Float, y: Float, z: Float) = put(name, x, y, z)
        override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = put(name, x, y, z, w)
        override fun setMatrix(name: String, m: FloatArray) { check(m.size == 16); put(name, *m) }
        override fun set(name: String, texture: GpuTexture, sampler: GpuSampler) { used(this); used(texture); textures[name] = texture as Tex }
        override fun onlyBehind() = used(this)
    }
    inner class Node(val v: GpuVertices, val i: GpuIndices, val inst: Instance, val priority: Int) : GpuNode {
        var shown = false; var at: FloatArray? = null
        override fun show() { used(this); shown = true }
        override fun hide() { used(this); shown = false }
        override fun place(matrix: FloatArray) { used(this); check(matrix.size == 16); at = matrix.copyOf() }
    }
    inner class Light : GpuLight {
        var lumens = 0f
        override fun colour(r: Float, g: Float, b: Float) = used(this)
        override fun move(x: Float, y: Float, z: Float) = used(this)
        override fun strength(lumens: Float) { used(this); this.lumens = lumens }
    }
    val nodes get() = alive.filterIsInstance<Node>()

    override fun instance(material: GpuMaterial): GpuInstance = made(Instance(material))
    override fun pack(a: FloatArray): GpuData = Data(a.size)
    override fun pack(a: IntArray): GpuData = Data(a.size)
    override fun packNormals(normals: FloatArray): GpuData = Data(normals.size / 3 * 4)
    override fun vertices(count: Int, layout: VertexLayout): GpuVertices = made(Vertices(count, layout))
    override fun indices(count: Int, data: GpuData): GpuIndices { check((data as Data).size == count); return made(Indices(count)) }
    override fun node(v: GpuVertices, i: GpuIndices, inst: GpuInstance, box: GpuBox, priority: Int, casts: Boolean, receives: Boolean): GpuNode {
        used(v); used(i); used(inst); check(priority in 0..7)
        return made(Node(v, i, inst as Instance, priority))
    }
    override fun texture(image: ImageBitmap, mipmaps: Boolean): GpuTexture = made(Tex(image))
    override fun tiles(): GpuTexture = made(Tex(null))
    override fun light(r: Float, g: Float, b: Float, lumens: Float, falloff: Float, x: Float, y: Float, z: Float): GpuLight = made(Light().also { it.lumens = lumens })
    override fun destroy(h: GpuHandle) {
        // what a thing in the scene is made of goes after the thing itself
        check(nodes.none { it !== h && (it.v === h || it.i === h || it.inst === h) }) { "$h is still in the scene" }
        check(alive.remove(h)) { "$h was given back twice" }
    }

    override fun sky(r: Float, g: Float, b: Float) {}
    override fun ambient(r: Float, g: Float, b: Float) {}
    override fun sun(r: Float, g: Float, b: Float, lux: Float, dx: Float, dy: Float, dz: Float, angularRadius: Float, shadowMap: Int, constantBias: Float, normalBias: Float) {}
    override fun exposure(aperture: Float, shutter: Float, iso: Float) {}
    override fun grading(contrast: Float, saturation: Float, vibrance: Float) {}
    override fun bloom(on: Boolean, strength: Float, levels: Int) {}
    override fun vignette(midPoint: Float, feather: Float, roundness: Float, r: Float, g: Float, b: Float) {}
    override fun fog(density: Float, maxOpacity: Float, r: Float, g: Float, b: Float, height: Float, heightFalloff: Float, distance: Float) {}
    override fun occlusion(on: Boolean, radius: Float, intensity: Float, power: Float) {}
    override fun resolution(scale: Float) {}
    override var card: String? = null
    override fun lens(fovDeg: Double, aspect: Double, near: Double, far: Double) {}
    override fun look(ex: Double, ey: Double, ez: Double, tx: Double, ty: Double, tz: Double) {}

    override var onSurface: () -> Unit = {}
    override var onResize: (Int, Int) -> Unit = { _, _ -> }
    override val hasSurface: Boolean get() = surface
    override val canDraw: Boolean get() = surface
    override fun nextFrame(then: (Long) -> Unit) { check(due == null) { "a frame is asked for already" }; due = then }
    override fun draw(now: Long): Boolean { asked++; return takes }
    override fun <T> work(make: () -> T, done: (Result<T>) -> Unit) { waiting += { done(runCatching(make)) } }
    /** APP-262: what this fake says when asked whether the picture is done. */
    var done = true
    override fun pictured() = done
    override fun opened() { openings++ }
    override fun stop() { due = null; surface = false; waiting.clear() }
    override fun close() { closed = true }

    private var clock = 0L
    /** Runs [n] refreshes of a 60 Hz screen; how many frames were asked for. */
    fun refresh(n: Int = 1): Int { val was = asked; repeat(n) { clock += 16_666_667L; due?.let { due = null; it(clock) } }; return asked - was }
    /** The web's turn: one frame, then one job. */
    fun turn() { refresh(); waiting.removeFirstOrNull()?.invoke() }
    fun finishWork() { while (waiting.isNotEmpty()) waiting.removeFirst()() }
    /** The app left the screen, or came back: its surface goes, or a new one comes. */
    fun loseSurface() { surface = false }
    fun open(w: Int = 800, h: Int = 400) { surface = true; onSurface(); onResize(w, h) }
}
