package tc.engine.play

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tc.engine.sim.Board
import tc.engine.sim.Corner
import tc.engine.sim.LandmarkShape
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.ObstaclePart
import tc.engine.sim.Piece
import tc.engine.sim.PieceCatalog
import tc.engine.sim.Placement

/** APP-299: how the parts of the terrain pieces of the catalogue fit together. */
class PieceShapeTest {
    /** A part as a solid with flat faces: [round] when it is a wheel, a drum or a bar, which something may well go through. */
    private class Body(val faces: List<List<V3>>, val rgb: Int, val round: Boolean) {
        val all = faces.flatten(); val mid = all.reduce { a, b -> a + b } * (1.0 / all.size)
        /** The way each face looks, out of the solid, and how far along that it lies; null for one with no width. */
        val planes: List<Pair<V3, Double>?> = faces.map { f ->
            var n = V3(0.0, 0.0, 0.0); for (i in 1 until f.size - 1) n += (f[i] - f[0]) cross (f[i + 1] - f[0])
            if (n.length < 1e-7) null else n.unit().let { if (((f[0] - mid) dot it) < 0) it * -1.0 else it }.let { it to (f[0] dot it) }
        }
        val lo = V3(all.minOf { it.x }, all.minOf { it.y }, all.minOf { it.z }); val hi = V3(all.maxOf { it.x }, all.maxOf { it.y }, all.maxOf { it.z })
        fun near(o: Body) = lo.x < o.hi.x + 0.02 && o.lo.x < hi.x + 0.02 && lo.y < o.hi.y + 0.02 && o.lo.y < hi.y + 0.02 && lo.z < o.hi.z + 0.02 && o.lo.z < hi.z + 0.02
        fun holds(p: V3) = planes.all { it == null || (p dot it.first) < it.second - 1e-4 }
    }

    /** What of the face [f] lies where [n] * p is less than [d]. */
    private fun cut(f: List<V3>, n: V3, d: Double): List<V3> {
        val out = ArrayList<V3>()
        for (i in f.indices) { val p = f[i]; val q = f[(i + 1) % f.size]; val u = (p dot n) - d; val v = (q dot n) - d
            if (u <= 0) out += p
            if (u < 0 && v > 0 || u > 0 && v < 0) out += p + (q - p) * (u / (u - v)) }
        return out
    }
    private fun area(f: List<V3>): Double { var n = V3(0.0, 0.0, 0.0); for (i in 1 until f.size - 1) n += (f[i] - f[0]) cross (f[i + 1] - f[0]); return n.length / 2 }

    private fun body(near: List<V3>, far: List<V3>, rgb: Int, round: Boolean = false) = Body(listOf(near, far) + near.indices.map { i -> val j = (i + 1) % near.size; listOf(near[i], near[j], far[j], far[i]) }, rgb, round)
    private fun List<Corner>.v() = map { V3(it.x, it.y, it.z) }
    private fun box(x0: Double, x1: Double, y0: Double, y1: Double, z0: Double, z1: Double, rgb: Int) = body(listOf(V3(x0, y0, z0), V3(x1, y0, z0), V3(x1, y0, z1), V3(x0, y0, z1)), listOf(V3(x0, y1, z0), V3(x1, y1, z0), V3(x1, y1, z1), V3(x0, y1, z1)), rgb)
    private fun bodies(p: WholePiece.Part): List<Body> = when (p) {
        is WholePiece.Box -> listOf(box(p.x0, p.x1, p.y0, p.y1, p.z0, p.z1, p.rgb))
        is WholePiece.Slab -> (0 until p.tops.size - 1).map { i ->
            val n = p.tops.size - 1; val u = V3(p.x1 - p.x0, 0.0, p.z1 - p.z0); val o = V3(u.z, 0.0, -u.x).unit() * (p.thick / 2)
            fun end(k: Int): List<V3> { val at = V3(p.x0, 0.0, p.z0) + u * (k.toDouble() / n); val top = p.tops[k]; val foot = p.deep?.let { maxOf(p.y0, top - it) } ?: p.y0
                return listOf(V3(at.x - o.x, foot, at.z - o.z), V3(at.x + o.x, foot, at.z + o.z), V3(at.x + o.x, top, at.z + o.z), V3(at.x - o.x, top, at.z - o.z)) }
            body(end(i), end(i + 1), p.rgb)
        }
        is WholePiece.Drum -> Corner(0.0, 1.0, 0.0).let { u -> listOf(body(ObstaclePart.Wheel.ring(Corner(p.x, p.y0, p.z), u, p.r, 8).v(), ObstaclePart.Wheel.ring(Corner(p.x, p.y1, p.z), u, p.r, 8).v(), p.rgb, round = true)) }
        is WholePiece.Prism -> listOf(body(p.near.v(), p.far.v(), p.rgb, round = p.near.size >= 8))
        is WholePiece.Wheel -> listOf(body(p.hull.near.v(), p.hull.far.v(), p.rgb, round = true))
    }

    /** Whether [q] comes out on both faces of the thin plate [p]. */
    private fun through(p: Body, q: Body): Boolean {
        val thin = p.planes.filterNotNull().firstOrNull { (n, d) -> d - p.all.minOf { it dot n } < 0.15 } ?: return false
        val (n, d) = thin; val low = p.all.minOf { it dot n }; val e = 0.012
        // the column that stands on the plate, a little narrower than it is: what only touches its edge is beside it
        val rim = p.planes.filterNotNull().filter { abs(it.first dot n) < 0.9 }
        if (rim.any { (m, k) -> k - p.all.minOf { it dot m } < 0.25 }) return false          // a bar, not a plate
        fun beyond(way: V3, at: Double) = q.faces.any { f -> var g = cut(f, way * -1.0, -at - e); for ((m, k) in rim) { if (g.size < 3) break; g = cut(g, m, k - e) }; g.size > 2 && area(g) > 1e-5 }
        return beyond(n, d) && beyond(n * -1.0, -low)
    }
    /** Whether two faces of different colours lie in one plane, one over the other, where nothing hides them. */
    private fun flickers(p: Body, q: Body, others: List<Body>): Boolean {
        if (p.rgb == q.rgb) return false
        for ((i, a) in p.planes.withIndex()) for ((j, b) in q.planes.withIndex()) {
            if (a == null || b == null || a.first.y < -0.9 || (a.first dot b.first) < 0.9999) continue
            var f = p.faces[i]; val g = q.faces[j]; val m = g.reduce { u, v -> u + v } * (1.0 / g.size)
            for (k in g.indices) { val u = g[k]; val w = g[(k + 1) % g.size] - u; if (w.length < 1e-6 || f.size < 3) continue
                var out = (w cross b.first).unit(); if (((m - u) dot out) > 0) out *= -1.0; f = cut(f, out, u dot out) }
            if (f.size < 3 || area(f) < 0.002) continue
            val middle = f.reduce { u, v -> u + v } * (1.0 / f.size); val at = middle + a.first * 0.02; if (abs((middle dot b.first) - b.second) >= 0.01) continue
            if (others.none { it !== p && it !== q && it.holds(at) }) return true
        }
        return false
    }

    private fun alone(p: Piece): Board? = runCatching { Maps.board(MapLayout("p", "P", p.w + 2, p.h + 2, listOf(Placement(p, 1, 1, single = true)), zone = 0)) }.getOrNull()
    /** The pieces as they are laid down, every size of each, those of one shape once. */
    private val pieces = PieceCatalog.entries.flatMap { e -> e.sizes.map { e.id to it.piece } }

    @Test fun nothingGoesThroughAPanelAndNoTwoColoursShareAFace() {
        val wrong = java.util.TreeMap<String, java.util.TreeSet<String>>()
        for ((id, piece) in pieces) {
            val b = alone(piece) ?: continue
            val all = WholePiece.of(b).flatMap { it.parts }.flatMap(::bodies); val said = wrong.getOrPut(id) { java.util.TreeSet() }
            fun name(k: Body) = "%06X at %.2f..%.2f, %.2f..%.2f, %.2f..%.2f".format(java.util.Locale.ROOT, k.rgb, k.lo.x, k.hi.x, k.lo.y, k.hi.y, k.lo.z, k.hi.z)
            for (p in all) for (q in all) if (p !== q && p.near(q)) {
                if (!p.round && through(p, q)) said += "${name(q)} goes through ${name(p)}"
                if (System.identityHashCode(p) < System.identityHashCode(q) && flickers(p, q, all)) said += "${name(p)} and ${name(q)} share a face"
            }
        }
        wrong.values.removeIf { it.isEmpty() }
        System.getenv("PIECE_WRONG")?.let { f -> java.io.File(f).writeText(wrong.entries.joinToString("\n") { (k, v) -> "$k: ${v.size}\n" + v.take(12).joinToString("\n") { "   $it" } }) }
        assertEquals(emptyMap(), wrong.filterKeys { it !in LATER }.mapValues { (_, v) -> v.take(5) })
        assertEquals(emptySet(), LATER - wrong.keys, "these are right now: take them off the list")
    }

    @Test fun theSolidPartsOfAPieceStayInItsCellsAndUnderItsHeight() {
        var seen = 0
        for ((id, piece) in pieces) for (turn in 0..3) {
            val b = alone(piece.turned(turn)) ?: continue
            for (w in b.obstacleShapes.wholes) { val high = w.cells.maxOf { b.heightAt(it) }; seen++
                for (k in w.parts) { val at = when (k) {
                    is ObstaclePart.Prism -> k.near + k.far
                    is ObstaclePart.Wheel -> k.near + k.far
                    is ObstaclePart.Drum -> listOf(Corner(k.x - k.r, k.y1 + k.r * LandmarkShape.Round.DOME, k.z - k.r), Corner(k.x + k.r, k.y0, k.z + k.r))
                    is ObstaclePart.Slab -> listOf(Corner(k.x0, k.tops.max(), k.z0), Corner(k.x1, k.y0, k.z1))
                    else -> error("no part of a piece on several cells") }
                    for (c in at) assertTrue(c.y <= high + 1e-6 && c.y >= b.groundAt(w.cells.first()) - 1e-6 && w.cells.any { c.x in it.x - 1e-6..it.x + 1 + 1e-6 && c.z in it.y - 1e-6..it.y + 1 + 1e-6 }, "$id turned $turn: a part of ${w.look} reaches ${c.x}, ${c.y}, ${c.z}")
                    // what blocks sight is worked out from the planes of its faces: they must be flat
                    if (k is ObstaclePart.Prism) for (f in k.faces) { val n = tc.engine.sim.ObstacleShapes.Hull.plane(f, k.near + k.far) ?: continue
                        for (c in k.near + k.far) assertTrue(c.x * n[0] + c.y * n[1] + c.z * n[2] <= n[3] + 1e-6, "$id turned $turn: a part that is not convex") }
                }
            }
        }
        assertTrue(seen > 40, "$seen pieces seen")
    }

    /** The table is drawn on phones. */
    @Test fun aVehicleCostsNoMoreThanItMay() {
        val said = ArrayList<String>()
        for (id in listOf("wrecked-tank", "wrecked-transport", "wrecked-gun", "wrecked-cart", "wagon-on-side", "boiler", "wreck", "light-tank", "heavy-tank", "tank-hunter", "wrecked-lorry", "wrecked-machine-gun", "wrecked-mortar", "wrecked-siege-gun",
            "wagon-of-stores", "wagon-of-tools", "furnace", "steam-engine", "pipes", "silo", "blast-furnace")) {
            val p = PieceCatalog.entry(id)!!.piece()!!; val bare = Board(p.w + 2, p.h + 2, List((p.w + 2) * (p.h + 2)) { tc.engine.sim.Terrain.OPEN })
            val n = TableMeshes.build(alone(p)!!).triangleCount - TableMeshes.build(bare).triangleCount
            assertTrue(n <= 3000, "$id: $n triangles"); said += "$id $n"
        }
        System.getenv("PIECE_WRONG")?.let { f -> java.io.File(f + ".count").writeText(said.joinToString("\n")) }
    }

    private companion object {
        /** What the second part of APP-299 redraws. */
        val LATER = setOf("armoured-train", "battlefield-piece", "felled-tree", "landship", "quay-crane", "railway-wagon", "statue-angel")
    }
}
