package tc.engine.play

import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.sim.Board
import tc.engine.sim.Geometry
import tc.engine.sim.Look
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared

/**
 * APP-272: which parts of each drawn figure Line of Sight may be drawn to (Rulebook V1.1 p.15: any part of the model, but not its base, hands, feet or what it
 * carries), as `tools/sprites/body_parts.py` wrote them to `sprites/body-parts.json`.
 */
class BodyPartsTest {
    private val root = listOf(File("../app/src/main/assets/sprites"), File("app/src/main/assets/sprites")).first { it.isDirectory }
    private val files = root.listFiles { f -> f.isDirectory }!!.flatMap { it.listFiles { f -> f.name.endsWith(".json") }!!.toList() }.associateBy { it.nameWithoutExtension }
    private val shapes = PartShapes.parse(File(root, "body-parts.json").readText())
    private fun atlas(sheet: String) = SpriteAtlas.parse(files.getValue(sheet).readText())
    private fun figure(sheet: String): FigureMap {
        val a = atlas(sheet); val img = ImageIO.read(File(files.getValue(sheet).parentFile, a.image)); val top = a.animations.getValue("idle").row * a.frameHeight
        return FigureMap(a.frameWidth, a.frameHeight, a.anchor.x, a.anchor.y, shapes.getValue(sheet)) { x, y -> img.getRGB(x, top + y) ushr 24 > 96 }
    }

    @Test fun `every sheet says where its head, torso and legs are, inside the frame and above the base`() {
        assertEquals(files.keys.sorted(), shapes.keys.sorted(), "run tools/sprites/body_parts.py for a new sheet")
        for ((name, s) in shapes) {
            assertTrue(s.polygons.keys.containsAll(listOf(FigurePart.HEAD, FigurePart.TORSO, FigurePart.LEGS)), "$name: ${s.polygons.keys}")
            val m = figure(name)
            for (q in s.polygons.values.flatten()) for (i in q.indices step 2) assertTrue(q[i] in 0..m.width && q[i + 1] in 0..m.height, "$name: a corner at ${q[i]}, ${q[i + 1]}")
            for (p in s.polygons.keys) {
                val on = (0 until m.width * m.height).filter { m.part(it % m.width, it / m.width) == p }
                assertTrue(on.size >= 12, "$name: ${p.key} covers ${on.size} pixels")
                assertTrue(on.all { it / m.width <= m.anchorY }, "$name: ${p.key} reaches down to ${on.max() / m.width}, below the anchor ${m.anchorY}")
            }
        }
    }

    @Test fun `p15 the points the rules look at are on a part that counts of most figures`() {
        val on = DoubleArray(Sight.BODY.size)
        for (name in shapes.keys) {
            val a = atlas(name); val def = TestShared.data.model(a.modelId); val m = figure(name)
            val tall = if (a.figurePx > 0) a.figurePx else a.anchor.y - (0 until a.anchor.y).first { y -> (0 until a.frameWidth).any { m.solid(it, y) } }
            val radius = Geometry.radius(def.baseMm) * tall / Geometry.bodyHeight(def)
            Sight.BODY.forEachIndexed { i, p -> for (side in listOf(1, -1)) if (m.part(floor(a.anchor.x + side * p.across * radius).toInt(), floor(a.anchor.y - p.up * tall).toInt()) != null) on[i] += 0.5 }
        }
        val share = Sight.BODY.mapIndexed { i, p -> "${p.up} up, ${p.across} across: ${(100 * on[i] / shapes.size).toInt()}%" }
        assertTrue(on.all { it / shapes.size >= 0.75 }, share.joinToString("; "))
    }

    @Test fun `p15 what a figure carries does not count, and a wing does`() {
        for ((name, x, y) in listOf(Triple("hell-knight-a", 45, 30), Triple("scripture-guardian", 50, 20), Triple("scripture-guardian", 88, 66), Triple("hunter-left-hand-path", 87, 55))) {
            val m = figure(name); assertTrue(m.solid(x, y), "$name: nothing is drawn at $x, $y"); assertNull(m.part(x, y), "$name at $x, $y")
        }
        assertEquals(FigurePart.WINGS, figure("praetor").part(30, 35))
    }

    // ---- on the table ----
    private val w = 30; private val h = 12
    private fun board(low: Int? = null, wall: Int? = null) = Board(w, h, List(w * h) { if (it % w == wall) Terrain.WALL else if (it % w == low) Terrain.COVER else Terrain.OPEN }, List(w * h) { 0 },
        obstacles = List(w * h) { if (it % w == low) 1 else 0 }, looks = List(w * h) { if (it % w == low) Look.SANDBAGS else Look.NONE })
    /** The eyes of a model in cell 3, 5, looking along the row. */
    private val eye = EyeCamera(V3(3.5, 1.1, 5.5), PI / 2, 0.0, base = 0.5)
    /** A yeoman's picture 1.3 inches tall at [x], [z]. */
    private fun at(x: Double, z: Double = 5.5, mirrored: Boolean = false) = figure("yeoman").let { m -> FigureAt(m, 1.3 / (m.anchorY - (0 until m.anchorY).first { y -> (0 until m.width).any { m.solid(it, y) } }), V3(x, 0.0, z), mirrored) }
    private val body = setOf(FigurePart.HEAD, FigurePart.TORSO, FigurePart.LEGS)

    @Test fun `p15 in the open every part is seen, behind sandbags only the upper ones, and without Line of Sight none`() {
        val open = at(18.5); val all = open.map.cells.indices.filterTo(HashSet()) { open.map.cells[it] != null }
        assertEquals(all, open.seen(board(), eye, Sight.View.FULL, emptySet())); assertEquals(body, SeenParts(open, all).parts)
        val near = at(18.9); val seen = near.seen(board(low = 17), eye, Sight.View.PARTIAL, emptySet())
        assertTrue(seen.isNotEmpty() && seen.size < all.size, "${seen.size} of ${all.size}")
        assertTrue(FigurePart.HEAD in SeenParts(near, seen).parts)
        assertTrue(seen.maxOf { near.map.cells[it]!!.y } < (all - seen).maxOf { near.map.cells[it]!!.y }, "the feet end is hidden")
        assertEquals(emptySet(), at(18.5).seen(board(wall = 12), eye, Sight.View.PARTIAL, emptySet()))
        assertEquals(emptySet(), open.seen(board(), eye, Sight.View.NONE, emptySet()), "the rules decide")
    }

    @Test fun `the crosshair is on the pixel it is drawn over, also of a model facing left`() {
        for (mirrored in listOf(false, true)) {
            val f = at(8.5, mirrored = mirrored)
            for ((x, y) in listOf(f.map.anchorX + 5 to f.map.anchorY - 20, f.map.anchorX - 7 to f.map.anchorY - 40)) {
                // turn the view onto the middle of that pixel, the picture turning with it
                var cam = eye
                repeat(20) { val p = f.point(x + 0.5, y + 0.5, cam.right) - cam.eye; cam = cam.copy(yaw = kotlin.math.atan2(p.x, p.z), pitch = kotlin.math.atan2(p.y, kotlin.math.hypot(p.x, p.z))) }
                assertEquals(x to y, f.middle(cam), "mirrored: $mirrored")
            }
        }
        assertEquals(at(8.5).point(60.0, 40.0, eye.right).z, 11.0 - at(8.5, mirrored = true).point(60.0, 40.0, eye.right).z, 1e-9)
        assertNull(at(1.5).middle(eye), "behind the eye")
    }

    @Test fun `the outlines go round what is seen, pixel for pixel`() {
        val f = at(18.5); val s = SeenParts(f, f.map.cells.indices.filterTo(HashSet()) { f.map.cells[it] != null })
        val again = PartShapes(s.outlines)
        for (y in 0 until f.map.height) for (x in 0 until f.map.width) assertEquals(f.map.part(x, y), again.at(x, y), "$x, $y")
        assertEquals(emptyMap(), SeenParts(f, emptySet()).outlines)
        assertNotNull(s.outlines[FigurePart.HEAD])
    }

    @Test fun `a model is worked out in under 5 ms`() {
        val f = at(18.5); val b = board(low = 17); repeat(300) { SeenParts(f, f.seen(b, eye, Sight.View.PARTIAL, emptySet())).outlines }
        val ms = (1..20).minOf { val t = System.nanoTime(); SeenParts(f, f.seen(b, eye, Sight.View.PARTIAL, emptySet())).outlines; (System.nanoTime() - t) / 1e6 }
        println("one model: $ms ms"); assertTrue(ms < 5.0, "$ms ms")
    }
}
