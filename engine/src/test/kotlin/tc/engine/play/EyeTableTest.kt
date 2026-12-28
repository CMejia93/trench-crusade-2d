package tc.engine.play

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Sight
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.beginActivation
import tc.engine.sim.startTurn
import tc.engine.dice.SeededRng

/** APP-204: the Eye view draws the table without the low cover the model looks over (SIM-50; Rulebook p.15, "Line of Sight"). */
class EyeTableTest {
    private val data = TestShared.data
    private fun same(a: TableMesh, b: TableMesh, what: String) {
        assertContentEquals(a.positions, b.positions, what); assertContentEquals(a.normals, b.normals, what); assertContentEquals(a.colors, b.colors, what)
        assertContentEquals(a.surfaces, b.surfaces, what); assertContentEquals(a.indices, b.indices, what); assertEquals(a.glows, b.glows, what)
    }

    /** The triangles of a mesh, three corners each. */
    private fun triangles(m: TableMesh): List<List<V3>> = m.indices.toList().chunked(3).map { t ->
        t.map { V3(m.positions[3 * it].toDouble(), m.positions[3 * it + 1].toDouble(), m.positions[3 * it + 2].toDouble()) } }

    /** The triangles with their middle over cell [p] and a corner above [h]. */
    private fun above(m: TableMesh, p: Pos, h: Double) = triangles(m).filter { t ->
        val x = t.sumOf { it.x } / 3; val z = t.sumOf { it.z } / 3
        x > p.x + 1e-3 && x < p.x + 1 - 1e-3 && z > p.y + 1e-3 && z < p.y + 1 - 1e-3 && t.any { it.y > h + 1e-6 }
    }

    /** A 30x11 table with a 3" parapet over x 0-5 (a gun deck with [deck]) and sandbags 1" high along its lip, x = 5; a janissary's base touches them. */
    private fun nest(deck: Boolean, d: Double = 6.0): GameState {
        val w = 30; val h = 11
        fun lip(i: Int) = !deck && i % w == 5
        val b = Board(w, h, List(w * h) { if (lip(it)) Terrain.COVER else Terrain.OPEN }, List(w * h) { if (!deck && it % w <= 5) 3 else 0 },
            obstacles = List(w * h) { if (lip(it)) 1 else 0 }, looks = List(w * h) { if (lip(it)) Look.SANDBAGS else Look.NONE },
            decks = if (!deck) emptyMap() else (0..5).flatMap { x -> (0 until h).map { y -> Pos(x, y, 1) to if (x == 5) Deck(3, Terrain.COVER, 1, Look.SANDBAGS) else Deck(3) } }.toMap())
        val up = if (deck) 1 else 0
        val g = game(b, Triple(0, "janissary", Pos(3, 5, up)), Triple(1, "azeb-skirmisher", Pos(10, 5)))
        g.models[0].at = Pt(((5 - Geometry.radius(data.model("janissary").baseMm)) * 100).toInt(), 550, up)
        g.models[1].at = Pt(((6 + d) * 100).toInt() + 50, 550)
        return g
    }

    private fun game(b: Board, vararg at: Triple<Int, String, Pos>): GameState {
        val models = at.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private fun out(g: GameState): Set<Pos> = EyeCamera.lookingAt(g, g.models[0], g.models[1]).leftOut(g.board, emptyList())

    @Test fun `the cells looked over are those of the rule on both levels`() {
        for (deck in listOf(false, true)) {
            val g = nest(deck); val b = g.board; val e = EyeCamera.lookingAt(g, g.models[0], g.models[1])
            val rule = (0 until b.height).flatMap { y -> (0 until b.width).flatMap { x -> listOf(Pos(x, y), Pos(x, y, 1)) } }
                .filter { (it.up == 0 || b.deckOver(it) != null) && Sight.looksOver(b, it, e.eye.x, e.eye.z, e.eye.y, e.base, e.feet) }.toSet()
            val got = Sight.lookedOver(b, e.eye.x, e.eye.z, e.eye.y, e.base, e.feet)
            assertEquals(rule, got); assertTrue(Pos(5, 5, if (deck) 1 else 0) in got)
            assertEquals(emptySet(), Sight.lookedOver(b, e.eye.x, e.eye.z, e.eye.y, -1.0, e.feet), "a point looks over nothing")
        }
    }

    @Test fun `without the set the mesh is the same as before`() {
        for (l in Maps.all) {
            val b = Maps.board(l); val m = TableMeshes.build(b)
            // a set over bare ground takes nothing away
            val bare = (0 until b.height).flatMap { y -> (0 until b.width).map { x -> Pos(x, y) } }.filter { b.obstacleAt(it) == 0 && b.at(it) == Terrain.OPEN && b.featureAt(it)?.let { f -> f.kind == tc.engine.sim.FeatureKind.RUINED_BUILDING || f.dress != null } != true }.take(40).toSet()
            same(m, TableMeshes.build(b, over = emptySet()), l.name); same(m, TableMeshes.build(b, over = bare), "${l.name}, bare cells")
        }
    }

    @Test fun `with it nothing stands on those cells and all else stays`() {
        for (deck in listOf(false, true)) {
            val g = nest(deck); val b = g.board; val over = out(g); val m = TableMeshes.build(b, over = over); val all = TableMeshes.build(b)
            for (p in over) { assertTrue(above(all, p, 3.0).isNotEmpty(), "bags on $p"); assertEquals(emptyList(), above(m, p, 3.0), "none on $p") }
            for (y in 0 until b.height) Pos(5, y, if (deck) 1 else 0).let { p -> if (p !in over) assertEquals(above(all, p, 3.0), above(m, p, 3.0), "$p as it was") }
        }
    }

    private fun set(m: TableMesh, f: Named) = (3 * f.from until 3 * f.to).map { m.indices[it] }
    private fun corners(m: TableMesh, ids: List<Int>) = ids.map { listOf(m.positions[3 * it], m.positions[3 * it + 1], m.positions[3 * it + 2]) }

    /** APP-257: what is drawn only goes by its name, and nothing else changes. */
    @Test fun `with drawn-only things aside all else is drawn as it was`() {
        for (l in Maps.all) {
            val b = Maps.board(l); val m = TableMeshes.build(b); val go = m.named.filter { it.above.isInfinite() }
            assertTrue(m.named.zipWithNext().all { (p, q) -> p.to <= q.from }, "${l.id}: one after another")
            val some = go.filterIndexed { i, _ -> i % 7 == 0 }.map { it.trim }.toSet(); val less = TableMeshes.build(b, aside = some)
            assertTrue(less.named.none { it.trim in some }, l.id)
            val off = go.filter { it.trim in some }.flatMapTo(HashSet()) { (it.from until it.to) }
            val stay = m.indices.indices.filter { it / 3 !in off }.map { m.indices[it] }
            assertEquals(corners(m, stay), corners(less, less.indices.toList()), l.id)
        }
    }

    /** APP-257: a wall's top or a heap in the way is drawn no higher than the rules say, and still stands. */
    @Test fun `terrain drawn over its height is lowered to it, not left out`() {
        var found = 0
        for (l in Maps.all) {
            val b = Maps.board(l); val m = TableMeshes.build(b); val high = m.named.filter { it.above.isFinite() }.associateBy { it.trim }; if (high.isEmpty()) continue
            val less = TableMeshes.build(b, aside = high.keys); assertTrue(less.triangleCount > m.triangleCount - m.triangleCount / 10, l.id)
            // drawn again one by one: the highest corner of each is at its height or under it
            for ((trim, n) in high.entries.take(12)) {
                found++; val one = TableMeshes.build(b, aside = setOf(trim)); val gone = corners(m, set(m, n)).map { it[1] }.max()
                val from = n.from * 3; val count = one.indices.size - m.indices.size + (n.to - n.from) * 3; val now = corners(one, one.indices.toList().subList(from, from + count))
                assertTrue(now.isNotEmpty() && now.maxOf { it[1] } <= n.above + 1e-4, "${l.id}: $trim from $gone to ${now.maxOf { it[1] }}, ${n.above} high")
            }
        }
        assertTrue(found > 50, "$found")
    }

    /** APP-257: upright triangles 1" wide and high, each across x at its own distance, round [z]. */
    private fun wall(vararg at: Pair<Double, Trim?>, z: Double = 0.0): Faces {
        val p = ArrayList<Float>(); val n = ArrayList<Named>()
        for ((i, w) in at.withIndex()) { for ((y, o) in listOf(0.5 to -0.5, 1.5 to -0.5, 1.5 to 0.5)) { p += w.first.toFloat(); p += y.toFloat(); p += (z + o).toFloat() }; w.second?.let { n += Named(it, i, i + 1) } }
        return Faces(p.toFloatArray(), IntArray(at.size * 3) { it }, n)
    }

    @Test fun `only what hides the target goes and as little as will do`() {
        val post = Trim(Trim.Kind.POST, Pos(2, 0)); val bags = Trim(Trim.Kind.BAGS, Pos(3, 0)); val eye = V3(0.0, 1.2, 0.0)
        // two points of a body: one behind the triangles, one that passes under them all
        val hid = V3(10.0, 1.2, 0.0); val low = V3(10.0, -6.0, 0.0); val lines = EyeLines(eye, listOf(hid), setOf(0))
        assertEquals(emptySet(), lines.aside(listOf(wall())), "in plain sight"); assertEquals(emptySet(), lines.aside(listOf(wall(12.0 to post))), "it is behind the target")
        assertEquals(setOf(post), lines.aside(listOf(wall(2.0 to post)))); assertEquals(setOf(post, bags), lines.aside(listOf(wall(2.0 to post), wall(3.0 to bags))), "of both meshes")
        assertEquals(emptySet(), lines.aside(listOf(wall(2.0 to post, 4.0 to null))), "something that stays is in the way too")
        assertEquals(emptySet(), EyeLines(eye, listOf(hid, low), setOf(0)).aside(listOf(wall(2.0 to post))), "another part of it shows")
        assertEquals(emptySet(), EyeLines(eye, listOf(hid), emptySet()).aside(listOf(wall(2.0 to post))), "the rules do not see it")
        // two parts hidden, the first by two things and the second by one: only that one goes
        val side = V3(10.0, 1.2, -4.0); val lump = Trim(Trim.Kind.LUMP, Pos(1, 0))
        assertEquals(setOf(post), EyeLines(eye, listOf(side, hid), setOf(0, 1)).aside(listOf(wall(5.0 to lump, 5.5 to bags, z = -2.1), wall(5.0 to post))))
    }

    @Test fun `a block that fills its cell goes and its neighbours close their sides`() {
        val w = 5; val at = List(25) { if (it in setOf(11, 12)) 1 else 0 }
        val b = Board(w, 5, at.map { if (it > 0) Terrain.BLOCKER else Terrain.OPEN }, List(25) { 0 }, obstacles = at)
        val gone = Pos(1, 2); val m = TableMeshes.build(b, over = setOf(gone))
        assertEquals(emptyList(), above(m, gone, 0.0))
        // the side of (2, 2) toward it, hidden between the two blocks until now, goes down to the ground
        fun side(m: TableMesh) = triangles(m).filter { t -> t.all { abs(it.x - 2.0) < 1e-6 && it.z in 1.999..3.001 } && t.any { it.y > 0.5 } }
        assertEquals(0, side(TableMeshes.build(b)).size); assertEquals(2, side(m).size); assertTrue(side(m).any { t -> t.any { it.y < 1e-6 } })
    }

    @Test fun `a wreck is not drawn whole and its other cells still show what hides`() {
        var found = 0
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (f in b.features) {
                val cells = f.cells.filter { it.up == 0 && b.obstacleAt(it) > 0 && b.lookAt(it) in setOf(Look.TANK, Look.TRUCK, Look.GUN, Look.CART, Look.WRECK) }
                if (cells.size < 2) continue
                found++
                val gone = cells.first(); val m = TableMeshes.build(b, over = setOf(gone))
                assertEquals(emptyList(), above(m, gone, b.groundAt(gone).toDouble()), "${l.name}: ${f.name}")
                for (p in cells.drop(1)) assertTrue(above(m, p, b.groundAt(p) + 0.5).isNotEmpty(), "${l.name}: ${f.name} at $p")
            }
        }
        assertTrue(found > 0, "a wreck on some table")
    }

    @Test fun `what another model stands on stays`() {
        val at = List(63) { if (it == 31) 1 else 0 }       // a crate stack at (4, 3), beside the model at (3, 3)
        val b = Board(9, 7, at.map { if (it > 0) Terrain.COVER else Terrain.OPEN }, List(63) { 0 }, obstacles = at, looks = at.map { if (it > 0) Look.CRATE_STACK else Look.NONE })
        val g = game(b, Triple(0, "azeb-skirmisher", Pos(3, 3)), Triple(1, "azeb-skirmisher", Pos(7, 3)))
        val e = EyeCamera.lookingAt(g, g.models[0], g.models[1]); val crate = Pos(4, 3); val mm = g.baseMm(g.models[1])
        assertEquals(setOf(crate), e.leftOut(b, emptyList()))
        assertEquals(emptySet(), e.leftOut(b, listOf(TableSprites.standee(1, b, crate, mm))), "it stands on the crates")
        assertEquals(setOf(crate), e.leftOut(b, listOf(TableSprites.standee(1, b, Pos(5, 3), mm))), "it stands behind them")
        assertEquals(1.0, TableMeshes.shownTop(b, crate, emptySet())); assertEquals(0.0, TableMeshes.shownTop(b, crate, setOf(crate)), "what lies on the table lies on the ground there")
    }

    @Test fun `p15 a target seen over the sandbags is not hidden by the drawn table`() {
        for (deck in listOf(false, true)) for (d in listOf(2.0, 6.0)) {
            val g = nest(deck, d); val (m, t) = g.models; val what = "deck $deck at $d"
            assertTrue(g.sees(m, t), what)
            val eye = EyeCamera.eyeOf(g, m); val points = body(g, m, t)
            fun shows(mesh: TableMesh) = triangles(mesh).let { tris -> points.any { p -> tris.none { crosses(eye, p, it) } } }
            assertTrue(shows(TableMeshes.build(g.board, over = out(g))), "$what: some part of it shows")
            if (d == 2.0) assertFalse(shows(TableMeshes.build(g.board)), "$what: the bags hid it")
        }
    }

    /** The points of [t]'s body that [m]'s Line of Sight asks for, read from [Sight] itself: how far up it and across it, as seen from [m]. */
    private fun body(g: GameState, m: ModelState, t: ModelState): List<V3> {
        val x = Geometry.toInches(t.at.x); val z = Geometry.toInches(t.at.y); val dx = x - Geometry.toInches(m.at.x); val dz = z - Geometry.toInches(m.at.y)
        val len = hypot(dx, dz); val r = g.rad(t); val tall = Geometry.bodyHeight(g.baseMm(t), g.heightMm(t)); val foot = g.standing(t.pos, t)
        return Sight.BODY.map { V3(x - dz / len * it.across * r, foot + tall * it.up, z + dx / len * it.across * r) }
    }

    /** Whether the segment from [a] to [b] passes through the triangle [t]. */
    private fun crosses(a: V3, b: V3, t: List<V3>): Boolean {
        val d = b - a; val e1 = t[1] - t[0]; val e2 = t[2] - t[0]
        val h = d cross e2; val k = e1 dot h
        if (abs(k) < 1e-12) return false
        val s = a - t[0]; val u = (s dot h) / k; val q = s cross e1; val v = (d dot q) / k
        return u >= 0 && v >= 0 && u + v <= 1 && ((e2 dot q) / k) in 1e-9..1.0 - 1e-9
    }
}
