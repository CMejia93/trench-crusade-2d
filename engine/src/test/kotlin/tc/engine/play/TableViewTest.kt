package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Look
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Piece
import tc.engine.sim.PieceCatalog
import tc.engine.sim.Placement
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The HD-2D table view's math: the mesh built from a board, the camera's projection, and turning taps into cells and models. */
class TableViewTest {
    private fun flat(w: Int, h: Int, heights: List<Int>? = null) = Board(w, h, List(w * h) { Terrain.OPEN }, heights)

    @Test
    fun flatBoardHasOneTopPerCellAndTheSlabEdge() {
        val m = TableMeshes.build(flat(3, 2))
        // 6 tops + 10 edge faces down to the slab, two triangles each
        assertEquals((6 + 10) * 2, m.triangleCount)
        assertEquals(m.vertexCount * 4, m.colors.size)
        assertEquals(m.vertexCount * 3, m.normals.size)
    }

    @Test
    fun `APP-160 a gun battery that has fired is darker and nothing else changes`() {
        val gun = setOf(Pos(1, 1), Pos(2, 1), Pos(1, 2), Pos(2, 2))
        val board = Board(6, 4, List(24) { Terrain.OPEN }, List(24) { 0 }, guns = gun)
        val cold = TableMeshes.build(board); val hot = TableMeshes.build(board, fired = gun)
        assertContentEquals(cold.positions, hot.positions)
        val changed = cold.colors.indices.filter { cold.colors[it] != hot.colors[it] }
        assertTrue(changed.isNotEmpty())
        for (i in changed) assertTrue(hot.colors[i] < cold.colors[i], "colour $i")
        // every changed vertex is one of the cannon's: over the battery's cells and above the ground
        for (i in changed.map { it / 4 }.toSet()) {
            assertTrue(cold.positions[i * 3] in 0.6f..3.4f && cold.positions[i * 3 + 2] in 0.9f..3.1f, "vertex $i is away from the gun")
        }
    }

    @Test
    fun raisedCellGetsCliffFacesAndItsHeight() {
        val heights = List(9) { if (it == 4) 3 else 0 }
        val m = TableMeshes.build(flat(3, 3, heights))
        val ys = (0 until m.vertexCount).map { m.positions[it * 3 + 1] }
        assertEquals(3f, ys.max())
        assertEquals(TableMeshes.BASE.toFloat(), ys.min())
        // 9 tops + 12 edge faces + 4 cliff faces round the raised cell
        assertEquals((9 + 12 + 4) * 2, m.triangleCount)
    }

    /** SCENARIOS-10: a 2" trench dug 3" into a 6 x 5 table, rows 2-3, columns 1-4, reaching the west edge at row 2. */
    @Test
    fun aDugTrenchHasItsFloorAt3InchesDownAndRevettedWalls() {
        val dug = { p: Pos -> p.y in 2..3 && p.x in 0..4 }
        val cells = List(30) { if (dug(Pos(it % 6, it / 6))) Terrain.TRENCH else Terrain.OPEN }
        val board = Board(6, 5, cells, List(30) { if (dug(Pos(it % 6, it / 6))) -3 else 0 })
        val m = TableMeshes.build(board)
        fun v(i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
        val tris = (0 until m.triangleCount).map { t -> (0 until 3).map { v(m.indices[t * 3 + it]) } }
        // the duckboards lie on the floor
        val floor = tris.filter { t -> t.all { abs(it.y + 3) < 1e-6 } && t.all { it.z in 2.0..4.0 && it.x in 0.0..5.0 } }
        assertTrue(floor.isNotEmpty(), "floor quads at -3")
        // the north wall of the trench, under the lip at z = 2, reaches from the floor to the table
        val wall = tris.filter { t -> t.all { abs(it.z - 2.0) < 1e-6 && it.x in 1.0..4.0 } && t.maxOf { it.y } - t.minOf { it.y } > 1e-6 }
        assertEquals(-3.0, wall.minOf { t -> t.minOf { it.y } }, 1e-6)
        assertEquals(0.0, wall.maxOf { t -> t.maxOf { it.y } }, 1e-6)
        // the slab goes below the floor, so the cut at the table edge has a bottom, and no face falls below it
        val ys = (0 until m.vertexCount).map { m.positions[it * 3 + 1].toDouble() }
        assertEquals(-3.0 + TableMeshes.BASE, TableMeshes.slabBottom(board), 1e-9)
        assertEquals(TableMeshes.slabBottom(board), ys.min(), 1e-6)
        val edge = tris.filter { t -> t.all { abs(it.x) < 1e-6 && it.z in 2.0..4.0 } }
        assertEquals(TableMeshes.slabBottom(board), edge.minOf { t -> t.minOf { it.y } }, 1e-6)
        assertEquals(-3.0, edge.maxOf { t -> t.maxOf { it.y } }, 1e-6, "the trench's cut at the edge stops at its floor")
    }

    /** SCENARIOS-11 P3: the rim beyond each side edge is an earth bank 3" high, no stone column, revetted toward the zone trench's corridor. */
    @Test
    fun theRimIsA3InchBankAlongBothSideEdges() {
        val board = Maps.board(MapLayout("bare-36", "Bare 36", 36, 36, emptyList()))
        val m = TableMeshes.build(board)
        fun v(i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
        val tris = (0 until m.triangleCount).map { t -> (0 until 3).map { v(m.indices[t * 3 + it]) } }
        for (x0 in listOf(0.0, 1.0, 42.0, 43.0)) {   // SCENARIOS-14: a 2" rim, a 44" board
            val col = tris.filter { t -> t.all { it.x >= x0 - 1e-6 && it.x <= x0 + 1 + 1e-6 } }
            val tops = col.filter { t -> t.all { abs(it.y - 3.0) < 1e-6 } }
            // the rim's top covers its whole length, at 3"
            assertEquals(36.0 * 2, tops.size.toDouble(), "two triangles a cell along x = $x0")
            assertTrue(col.none { t -> t.any { it.y > 3.0 + 1e-6 } }, "nothing stands on the rim")
        }
        // its face toward the corridor (x = 2, a trench row) goes down to the corridor's floor
        val face = tris.filter { t -> t.all { abs(it.x - 2.0) < 1e-6 && it.z in 18.0..19.0 } }
        assertEquals(0.0, face.minOf { t -> t.minOf { it.y } }, 1e-6)
        assertEquals(3.0, face.maxOf { t -> t.maxOf { it.y } }, 1e-6)
        assertTrue((0 until m.vertexCount).filter { abs(at(m, it).x - 2.0) < 1e-6 && at(m, it).z in 18.0..19.0 && m.normals[it * 3] > 0.5f }.all { surface(m, it) == Surface.REVETMENT }, "revetted")
    }

    /** SCENARIOS-12 P2: the parapet between each zone and No Man's Land is drawn as the rim is: an earth bank, revetted toward the corridor, a plain slope toward No Man's Land. */
    @Test
    fun theParapetIsA3InchBankBeforeNoMansLand() {
        val board = Maps.board(MapLayout("bare-36", "Bare 36", 36, 36, emptyList()))
        val m = TableMeshes.build(board)
        fun v(i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
        val tris = (0 until m.triangleCount).map { t -> (0 until 3).map { v(m.indices[t * 3 + it]) } }
        val gaps = Maps.zoneTrenchGaps(36)
        for (x0 in listOf(8.0, 9.0, 34.0, 35.0)) {
            fun topAt(row: Int) = tris.filter { t -> t.all { it.x >= x0 - 1e-6 && it.x <= x0 + 1 + 1e-6 && it.z >= row - 1e-6 && it.z <= row + 1 + 1e-6 } && t.all { p -> abs(p.y - t[0].y) < 1e-6 } }
                .maxOf { t -> t[0].y }
            assertEquals(3.0, topAt(18), 1e-6, "the parapet's top at x = $x0, a trench row")
            for (row in gaps) assertEquals(0.0, topAt(row), 1e-6, "level at the gap row $row, x = $x0")
        }
        // toward the left corridor (x = 8) revetted; toward No Man's Land one plain earth face, straight whatever the section's thickness (SCENARIOS-14)
        val wall = board.features.first { Maps.isParapet(it) && it.x == 8 && 18 in it.cells.map { c -> c.y } }; val front = 8.0 + wall.w
        val corridor = tris.filter { t -> t.all { abs(it.x - 8.0) < 1e-6 && it.z in 18.0..19.0 && it.y <= 3.0 + 1e-6 } }
        assertEquals(0.0 to 3.0, corridor.minOf { t -> t.minOf { it.y } } to corridor.maxOf { t -> t.maxOf { it.y } })
        fun faces(x: Double) = (0 until m.vertexCount).filter { abs(at(m, it).x - x) < 1e-6 && at(m, it).z in 18.0..19.0 && abs(m.normals[it * 3]) > 0.5f }.map { surface(m, it) }.toSet()
        assertEquals(setOf(Surface.REVETMENT), faces(8.0), "revetted"); assertEquals(setOf(Surface.EARTH_SIDE), faces(front), "plain earth")
        val strip = tris.filter { t -> t.all { abs(it.x - front) < 1e-6 && it.z in 18.0..19.0 } }
        assertEquals(2, strip.size, "a plain face toward No Man's Land")
    }

    @Test
    fun everyTriangleFacesItsNormal() {
        val cells = List(16) { if (it == 5) Terrain.WALL else if (it == 10) Terrain.COVER else Terrain.OPEN }
        val obst = List(16) { if (it == 10) 1 else 0 }
        val looks = List(16) { if (it == 10) Look.BARREL else Look.NONE }
        val m = TableMeshes.build(Board(4, 4, cells, List(16) { if (it < 4) 2 else 0 }, obstacles = obst, looks = looks))
        fun v(i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
        for (t in 0 until m.triangleCount) {
            val a = m.indices[t * 3]; val b = m.indices[t * 3 + 1]; val c = m.indices[t * 3 + 2]
            val face = (v(b) - v(a)) cross (v(c) - v(a))
            if (face.length < 1e-9) continue
            val n = V3(m.normals[a * 3].toDouble(), m.normals[a * 3 + 1].toDouble(), m.normals[a * 3 + 2].toDouble())
            assertTrue((face.unit() dot n) > 0.5, "triangle $t winds away from its normal")
        }
    }

    // ---------- APP-171: the surfaces

    private fun corners(m: TableMesh, t: Int) = (0..2).map { m.indices[t * 3 + it] }
    private fun at(m: TableMesh, i: Int) = V3(m.positions[i * 3].toDouble(), m.positions[i * 3 + 1].toDouble(), m.positions[i * 3 + 2].toDouble())
    private fun surface(m: TableMesh, i: Int) = Surface.entries[m.surfaces[i * 3 + 2].toInt()]
    /** The surfaces of the triangles that face up ([up]) or sideways. */
    private fun surfaces(m: TableMesh, up: Boolean) = (0 until m.triangleCount).map { corners(m, it)[0] }.filter { (m.normals[it * 3 + 1] > 0.5f) == up }.map { surface(m, it) }.toSet()

    @Test
    fun everyVertexHasASurfaceAndAFaceHasOne() {
        for (look in Look.entries) {
            val m = TableMeshes.build(obstacles(look, 2, listOf(Pos(2, 1), Pos(2, 2))))
            assertEquals(m.vertexCount * 3, m.surfaces.size)
            for (t in 0 until m.triangleCount) assertEquals(1, corners(m, t).map { surface(m, it) }.toSet().size, "$look")
        }
    }

    @Test
    fun aPiecesTopAndSideMayDiffer() {
        val bags = TableMeshes.build(obstacles(Look.SANDBAGS, 1, listOf(Pos(2, 1), Pos(2, 2))))
        assertTrue(Surface.SANDBAGS_TOP in surfaces(bags, true) && Surface.SANDBAGS in surfaces(bags, false))
        val plain = TableMeshes.build(flat(3, 2))
        assertEquals(setOf(Surface.EARTH), surfaces(plain, true)); assertEquals(setOf(Surface.EARTH_SIDE), surfaces(plain, false))
    }

    /** 44 texels an inch on every face, whatever the piece's size: a tile covers [Surface.TILE_INCHES]. A top that slopes is measured from above. */
    @Test
    fun theTexelsAreAsDenseOnEveryPiece() {
        val dug = Board(6, 5, List(30) { if (it / 6 in 2..3) Terrain.TRENCH else Terrain.OPEN }, List(30) { if (it / 6 in 2..3) -3 else 0 })
        val boards = Look.entries.map { obstacles(it, if (it == Look.MASONRY) 4 else 1, listOf(Pos(2, 1), Pos(2, 2))) } + dug + flat(3, 3, List(9) { if (it == 4) 3 else 0 })
        for (b in boards) {
            val m = TableMeshes.build(b)
            for (t in 0 until m.triangleCount) {
                val c = corners(m, t); val up = abs(m.normals[c[0] * 3 + 1]) > 0.7f
                for ((i, j) in listOf(c[0] to c[1], c[1] to c[2])) {
                    val d = (at(m, j) - at(m, i)).let { if (up) V3(it.x, 0.0, it.z) else it }
                    val u = (m.surfaces[j * 3] - m.surfaces[i * 3]).toDouble(); val v = (m.surfaces[j * 3 + 1] - m.surfaces[i * 3 + 1]).toDouble()
                    assertEquals(d.length, kotlin.math.hypot(u, v) * Surface.TILE_INCHES, 1e-3, "${surface(m, c[0])} at ${at(m, i)}")
                }
            }
        }
    }

    /** SCENARIOS-10: the duckboards lie across the trench whichever way it runs, and its wall goes on below the table with no jump in the boards. */
    @Test
    fun aDugTrenchIsRevettedDownToDuckboards() {
        fun trench(ns: Boolean) = Board(6, 6, List(36) { if ((if (ns) it % 6 else it / 6) in 2..3) Terrain.TRENCH else Terrain.OPEN }, List(36) { if ((if (ns) it % 6 else it / 6) in 2..3) -3 else 0 })
        for (ns in listOf(true, false)) {
            val m = TableMeshes.build(trench(ns))
            assertTrue(Surface.DUCKBOARDS in surfaces(m, true) && Surface.REVETMENT in surfaces(m, false))
            // the slats run along the tile's u: x in a trench that runs north-south, z in one that runs east-west
            val t = (0 until m.triangleCount).map { corners(m, it) }.first { surface(m, it[0]) == Surface.DUCKBOARDS }
            val far = t.maxBy { m.surfaces[it * 3] }; val near = t.minBy { m.surfaces[it * 3] }
            val d = at(m, far) - at(m, near)
            assertTrue(if (ns) abs(d.x) > 0.9 else abs(d.z) > 0.9, "north-south $ns")
            for (c in (0 until m.vertexCount)) if (surface(m, c) == Surface.REVETMENT) assertEquals(-at(m, c).y / Surface.TILE_INCHES, m.surfaces[c * 3 + 1].toDouble(), 1e-5)
        }
    }

    /** SCENARIOS-15: every picture of a thing in a trench lies on its corridor's floor or stands at its wall, off neither, as dense as the surfaces and facing out. */
    @Test
    fun theThingsInTheTrenchesLieOnTheirFloorOrWall() {
        val decor = setOf(Surface.DECOR_FACE, Surface.DECOR_TOP)
        for (l in Maps.all) {
            val board = Maps.board(l); val m = TableMeshes.build(board); val things = TrenchDecor.of(board)
            val tris = (0 until m.triangleCount).map { corners(m, it) }.filter { surface(m, it[0]) in decor }
            assertEquals(things.sumOf { (when (it.kind.form) { TrenchDecor.Form.BOX -> 4; TrenchDecor.Form.DRUM -> 9; else -> 1 }).toInt() } * 2, tris.size, l.id)
            for (t in tris) {
                val ps = t.map { at(m, it) }; val mid = (ps[0] + ps[1] + ps[2]) * (1 / 3.0)
                val i = things.minBy { kotlin.math.hypot(it.x - mid.x, it.y - mid.z) }; val why = "${l.id}: $i at $ps"
                for (p in ps) {
                    val out = -(p.x - i.x) * i.wx - (p.z - i.y) * i.wy; val along = abs((p.x - i.x) * i.wy) + abs((p.z - i.y) * i.wx)
                    assertTrue(out > 0.0 && out < 1.0 && along <= i.cells.size / 2.0, why)
                    assertTrue(p.y >= i.floor - 1e-6 && p.y <= i.floor + i.kind.height + TrenchDecor.PROUD + 1e-6, why)
                    assertTrue(board.at(Pos(p.x.toInt(), p.z.toInt())) == Terrain.TRENCH, "$why: off the corridor")
                }
                val n = V3(m.normals[t[0] * 3].toDouble(), m.normals[t[0] * 3 + 1].toDouble(), m.normals[t[0] * 3 + 2].toDouble())
                assertTrue((((ps[1] - ps[0]) cross (ps[2] - ps[0])).unit() dot n) > 0.99, "$why faces away")
                if (i.kind == TrenchDecor.Kind.SIGN) {      // its arrow points right in the picture: toward the table's middle on the wall
                    val far = t.maxBy { m.surfaces[it * 3] }; val near = t.minBy { m.surfaces[it * 3] }
                    assertTrue(((at(m, far) - at(m, near)) dot V3((board.width / 2.0 - i.x) * abs(i.wy), 0.0, (board.height / 2.0 - i.y) * abs(i.wx))) >= 0, "$why points off the table")
                }
                for ((a, b) in listOf(0 to 1, 1 to 2)) assertEquals((ps[b] - ps[a]).length,
                    kotlin.math.hypot((m.surfaces[t[b] * 3] - m.surfaces[t[a] * 3]).toDouble(), (m.surfaces[t[b] * 3 + 1] - m.surfaces[t[a] * 3 + 1]).toDouble()) * Surface.TILE_INCHES, 1e-3, why)
            }
        }
    }

    /** The app reads the atlas by layer: its order is this enum's. */
    @Test
    fun theAtlasHasTheSameLayersInTheSameOrder() {
        val j = java.io.File("../app/src/main/assets/terrain/terrain.json").readText()
        val names = Regex("\"([a-z0-9-]+)\"").findAll(j.substringAfter("\"layers\"")).map { it.groupValues[1] }.toList()
        assertEquals(Surface.entries.map { it.id }, names)
        assertTrue("\"inches\": ${Surface.TILE_INCHES}" in j)
    }

    /** A 5 x 5 table with one obstacle of `look` on each of `at`, `ob` inches high. */
    private fun obstacles(look: Look, ob: Int, at: List<Pos>): Board {
        fun <T> each(yes: T, no: T) = List(25) { if (Pos(it % 5, it / 5) in at) yes else no }
        return Board(5, 5, each(if (ob > 2) Terrain.BLOCKER else Terrain.COVER, Terrain.OPEN), obstacles = each(ob, 0), looks = each(look, Look.NONE))
    }

    /** The corners of each triangle that rises above the ground, with its normal. */
    private fun raised(m: TableMesh): List<Pair<List<V3>, V3>> = (0 until m.triangleCount).map { t ->
        val i = (0..2).map { m.indices[t * 3 + it] }
        fun v(a: FloatArray, k: Int) = V3(a[k * 3].toDouble(), a[k * 3 + 1].toDouble(), a[k * 3 + 2].toDouble())
        i.map { v(m.positions, it) } to v(m.normals, i[0])
    }.filter { (c, _) -> c.any { it.y > 0.01 } }

    private val ns = listOf(Pos(2, 1), Pos(2, 2), Pos(2, 3)); private val ew = listOf(Pos(1, 2), Pos(2, 2), Pos(3, 2)); private val corner = listOf(Pos(2, 1), Pos(2, 2), Pos(1, 2))

    private val squared = setOf(Look.MASONRY, Look.STONE_WALL, Look.SANDBAGS, /* APP-299: level lids (Christian, 2027-01-02) */ Look.CRATES, Look.AMMO)

    @Test
    fun piecesNobodyStandsOnHaveNoFlatTopAndStayInTheirCells() {
        // SCENARIOS-3: an obstacle that is not standable must not read as a floor; one that is keeps a flat top
        for (look in Look.entries.filter { it != Look.NONE }) for (ob in 1..3) for (at in listOf(ns, ew, corner, listOf(Pos(2, 2)))) {
            val tris = raised(TableMeshes.build(obstacles(look, ob, at)))
            val flat = tris.count { (c, n) -> n.y > 0.995 && (look != Look.PILLAR || c.all { it.y > ob - 0.05 }) }          // APP-299: a column has level ledges, a plinth and a cap, but no level top
            // APP-234: walls and sandbags are squared; being thinner than their cell tells them from a floor
            if (look.standable || look in squared) assertTrue(flat > 0, "$look ${ob}\" has no flat top") else if (look != Look.SHELLS) assertEquals(0, flat, "$look ${ob}\" at $at has a flat top")
            assertEquals(ob.toDouble(), tris.maxOf { (c, _) -> c.maxOf { it.y } }, if (look == Look.ROCKS) 0.35 * ob else 0.01, "$look ${ob}\" is drawn at its height")
            for ((c, n) in tris) {
                val mid = (c[0] + c[1] + c[2]) * (1 / 3.0)
                assertTrue(at.any { mid.x in it.x - 0.01..it.x + 1.01 && mid.z in it.y - 0.01..it.y + 1.01 }, "$look leaves its cell at $mid")
                val face = (c[1] - c[0]) cross (c[2] - c[0])
                if (face.length > 1e-7) assertTrue((face.unit() dot n) > 0.5, "$look: a triangle winds away from its normal")
            }
        }
    }

    @Test
    fun linePiecesAreSlabsThinnerThanTheirCell() {
        for (look in listOf(Look.STONE_WALL, Look.HEDGE, Look.SANDBAGS, Look.PLANKS, Look.FENCE)) {
            val across = raised(TableMeshes.build(obstacles(look, 1, ns))).flatMap { it.first }.map { it.x }
            assertTrue(across.max() - across.min() <= TableMeshes.THIN + 0.01, "$look running north-south is ${across.max() - across.min()}\" thick")
            val up = raised(TableMeshes.build(obstacles(look, 1, ew))).flatMap { it.first }.map { it.z }
            assertTrue(up.max() - up.min() <= TableMeshes.THIN + 0.01, "$look running east-west is ${up.max() - up.min()}\" thick")
        }
        for ((at, axis) in listOf<Pair<List<Pos>, (V3) -> Double>>(ns to { it.x }, ew to { it.z })) {
            // the wall itself: the buttress and the fallen stones at its foot stand beside it, below its top
            val c = raised(TableMeshes.build(obstacles(Look.MASONRY, 4, at))).flatMap { it.first }.filter { it.y > 3.05 }.map(axis)
            assertTrue(c.max() - c.min() <= TableMeshes.MASONRY_THICK + 0.01, "masonry is ${c.max() - c.min()}\" thick")
        }
        // where a wall turns, both arms reach the corner: it is drawn right up to the edges it shares with its neighbours
        val turn = raised(TableMeshes.build(obstacles(Look.STONE_WALL, 3, corner))).filter { (c, _) -> c.all { it.x in 1.99..3.01 && it.z in 1.99..3.01 } }.flatMap { it.first }
        assertEquals(2.0, turn.minOf { it.x }, 0.01); assertEquals(2.0, turn.minOf { it.z }, 0.01)
    }

    /** A row of obstacles of [look] from (1, 1) on a table one inch wider all round, as high as the digits of [tops]. */
    private fun row(look: Look, tops: String): Board {
        val w = tops.length + 2; fun h(i: Int) = if (i / w == 1) tops.getOrNull(i % w - 1)?.digitToInt() ?: 0 else 0
        return Board(w, 3, List(w * 3) { if (h(it) == 0) Terrain.OPEN else if (h(it) > 2) Terrain.BLOCKER else Terrain.COVER }, obstacles = List(w * 3) { h(it) }, looks = List(w * 3) { if (h(it) == 0) Look.NONE else look })
    }

    /** The lowest and highest place of the drawn top over [x] in the middle of a [row]. */
    private fun topAt(m: TableMesh, x: Double): Double = raised(m).filter { (c, n) -> n.y > 0.01 && over(c, x, 1.5) }.maxOf { (c, _) ->
        val (a, b, d) = c; val k = (b - a) cross (d - a); a.y - (k.x * (x - a.x) + k.z * (1.5 - a.z)) / k.y }

    /** APP-234 (Christian, 2026-12-24): whole cells of one height make one straight line, broken ones dip at most half as deep as they did. */
    @Test
    fun aWallsTopIsLevelButForItsBrokenCellsAndItsEnds() {
        for ((look, most) in listOf(Look.MASONRY to 0.12, Look.STONE_WALL to 0.10, Look.SANDBAGS to 0.0)) for (h in 1..4) {
            val b = row(look, "$h".repeat(24)); val m = TableMeshes.build(b); var broken = 0
            for (x in 2..23) {
                val tops = (0..19).map { topAt(m, x + 0.025 + it * 0.05) }
                if (b.obstacleShapes.brokenTop(Pos(x, 1))) { broken++; assertTrue(tops.min() < h - 0.01 && tops.min() >= h * (1 - most) - 1e-3, "$look $h\" at $x: ${tops.min()}") }
                else for (t in tops) assertEquals(h.toDouble(), t, 1e-3, "$look $h\" at $x")
            }
            assertEquals(look != Look.SANDBAGS, broken > 0, "$look")
            // a loose end comes down by a step, not to a point
            for (x in listOf(1.05, 24.95)) assertTrue(topAt(m, x) in h * 0.65..h - 0.05, "$look $h\" ends at ${topAt(m, x)}")
        }
    }

    @Test
    fun aWindowHasALevelSillBetweenUprightSides() {
        val b = row(Look.MASONRY, "44114"); val m = TableMeshes.build(b)
        for (k in 0..19) assertEquals(1.0, topAt(m, 3.05 + k * 0.1), 1e-3)
        for (x in listOf(2.99, 5.01)) assertEquals(4.0, topAt(m, x), 1e-3)
        assertTrue(raised(m).none { (c, n) -> n.x != 0.0 && abs(n.x) < 0.99 && c.any { it.y > 1.01 } && c.all { it.x in 2.9..5.1 } && c.all { it.z in 1.2..1.8 } }, "a side of the window slopes")
    }

    /** APP-234: of the cells that can break (no corner, no sill) enough are for a ruin to look like one, in stretches of at most three cells, never at a sill. */
    @Test
    fun aQuarterToAHalfOfTheMasonryIsBroken() {
        var all = 0; var broken = 0
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (y in 0 until b.height) for (x in 0 until b.width) Pos(x, y).let { p -> if (b.lookAt(p) == Look.MASONRY && b.obstacleShapes.mayBreak(p)) { all++; if (b.obstacleShapes.brokenTop(p)) broken++ } }
            assertTrue(TableMeshes.build(b).positions.contentEquals(TableMeshes.build(Maps.board(l)).positions), "${l.id} looks different the second time")
        }
        println("broken $broken of $all"); assertTrue(broken * 4 >= all && broken * 2 <= all, "$broken of $all")
        val long = row(Look.MASONRY, "4".repeat(60)); var run = 0
        for (x in 1..60) { run = if (long.obstacleShapes.brokenTop(Pos(x, 1))) run + 1 else 0; assertTrue(run <= 3, "$run broken cells in a row") }
    }

    @Test
    fun aBarrelIsAsHighAsItsCellAndNoWiderThanItIs() {
        for (h in 1..2) for (x in 0..4) for (y in 0..4) {
            val c = raised(TableMeshes.build(obstacles(Look.BARREL, h, listOf(Pos(x, y))))).flatMap { it.first }
            assertEquals(h.toDouble(), c.maxOf { it.y }, 1e-3)
            for (a in listOf(c.map { it.x - x }, c.map { it.z - y })) assertTrue(a.max() - a.min() <= 0.95 && a.min() >= 0 && a.max() <= 1, "$x, $y: ${a.min()} to ${a.max()}")
        }
    }

    /** SIM-25: a gun battery (Sultanate p.21) is drawn as a cannon on its 50mm base, an altar as a dark block; the tops other code reads agree with it. */
    @Test
    fun aGunBatteryIsACannonAndNoBlock() {
        val cells = setOf(Pos(3, 3), Pos(4, 3), Pos(3, 4), Pos(4, 4))
        val b = flat(10, 8).withPieces(cells, gun = true)
        assertEquals(cells, b.guns); assertEquals(cells, b.pieces)
        for (p in cells) { assertEquals(TableMeshes.GUN_TOP, TableMeshes.drawnTop(b, p)); assertEquals(TableMeshes.GUN_TOP, TableMeshes.solidTop(b, p)) }
        val pts = raised(TableMeshes.build(b)).flatMap { it.first }
        assertEquals(TableMeshes.GUN_TOP, pts.maxOf { it.y }, 1e-6)
        assertTrue(pts.all { it.z in 3.0..5.0 && it.x in 2.8..5.4 && (it.y > 0.6 || it.x in 3.0..5.0) }, "inside its base, but for the barrel over it (APP-299)")
        fun brass(m: TableMesh) = (0 until m.vertexCount).filter { m.positions[it * 3 + 1] > 1.55f }.map { m.positions[it * 3] }
        assertTrue(brass(TableMeshes.build(b)).any { it > 5.1f } && brass(TableMeshes.build(b)).none { it < 3.5f }, "on the left half it points right")
        assertTrue(brass(TableMeshes.build(flat(6, 8).withPieces(cells, gun = true))).any { it < 2.9f }, "and on the right half left")
        // two guns side by side are two cannons, a push or a burnt cell keeps them, and an altar stays a block
        val two = flat(10, 8).withPieces(cells, gun = true).withPieces(cells.map { Pos(it.x + 2, it.y - 1) }.toSet(), gun = true)
        assertEquals(2 * TableMeshes.build(b).triangleCount - TableMeshes.build(flat(10, 8)).triangleCount, TableMeshes.build(two).triangleCount)
        assertEquals(cells, b.withFire(setOf(Pos(0, 0))).guns); assertTrue(b.withoutPieces(cells).guns.isEmpty())
        assertEquals(2.0, TableMeshes.drawnTop(flat(10, 8).withPieces(cells), Pos(3, 3)))
    }

    @Test
    fun wallStandsAboveTheGroundAndIsWhatATapHits() {
        val cells = List(25) { if (it == 12) Terrain.WALL else Terrain.OPEN }
        val b = Board(5, 5, cells)
        assertTrue(TableMeshes.solidTop(b, Pos(2, 2)) >= 3.0)
        assertEquals(0.0, TableMeshes.solidTop(b, Pos(1, 1)))
    }

    @Test
    fun targetProjectsToTheMiddleOfTheScreen() {
        for (turn in 0 until TableCamera.STEPS) {
            val cam = TableCamera(10, 8, turn = turn)
            val p = assertNotNull(cam.project(cam.target, 1600.0, 1000.0))
            assertTrue(abs(p.x - 800) < 1e-6 && abs(p.y - 500) < 1e-6)
        }
    }

    @Test
    fun rayThroughAProjectedPointGoesBackToIt() {
        val cam = TableCamera(20, 20, targetX = 7.0, targetZ = 12.0, turn = 1, zoom = 2.0)
        val pt = V3(9.3, 1.5, 10.2)
        val s = assertNotNull(cam.project(pt, 1200.0, 800.0))
        val d = cam.ray(s.x, s.y, 1200.0, 800.0)
        val toPt = (pt - cam.eye).unit()
        assertTrue((d dot toPt) > 0.999999)
    }

    @Test
    fun tapInTheMiddlePicksTheCellUnderTheTarget() {
        val b = flat(5, 5)
        for (turn in 0 until TableCamera.STEPS) {
            val cam = TableCamera(5, 5, targetX = 2.5, targetZ = 2.5, turn = turn)
            assertEquals(Pos(2, 2), cam.pick(500.0, 400.0, 1000.0, 800.0, b))
        }
    }

    @Test
    fun aTallColumnInFrontHidesTheCellBehindIt() {
        // turn 0 looks from the +x +z corner: cell (2,2) stands between the eye and cell (1,1)
        val heights = List(25) { if (it == 12) 6 else 0 }
        val b = flat(5, 5, heights)
        val cam = TableCamera(5, 5, targetX = 1.5, targetZ = 1.5, turn = 0, zoom = 3.0)
        assertEquals(Pos(2, 2), cam.pick(500.0, 400.0, 1000.0, 800.0, b))
        // seen from the opposite corner, (1,1) is in plain view
        val back = TableCamera(5, 5, targetX = 1.5, targetZ = 1.5, turn = 4, zoom = 3.0)
        assertEquals(Pos(1, 1), back.pick(500.0, 400.0, 1000.0, 800.0, b))
    }

    /** SCENARIOS-10: a tap reaches the floor of a trench dug 3" into the table, and the model standing on it. */
    @Test
    fun aTapReachesTheFloorOfADugTrenchAndTheModelOnIt() {
        val b = Board(6, 6, List(36) { Terrain.TRENCH }, List(36) { -3 })
        val cam = TableCamera(6, 6, targetX = 3.5, targetZ = 3.5, zoom = 3.0)
        val cell = assertNotNull(cam.pick(500.0, 400.0, 1000.0, 800.0, b), "the ray goes on below the table")
        assertEquals(-3, b.groundAt(cell))
        assertNotNull(cam.pickPoint(500.0, 400.0, 1000.0, 800.0, b))
        val s = TableSprites.standee(7, b, Pos(3, 3), 25)
        assertEquals(-3.0, s.foot.y, 1e-9, "it stands on the floor")
        val mid = assertNotNull(cam.project(s.foot + TableCamera.UP * (s.height / 2), 1000.0, 800.0))
        assertEquals(7, TableSprites.pick(cam, mid.x, mid.y, 1000.0, 800.0, listOf(s))?.id)
    }

    @Test
    fun panningFollowsTheFingerAndStaysOnTheTable() {
        val cam = TableCamera(30, 30, turn = 0, zoom = 2.0)
        val before = assertNotNull(cam.project(V3(15.0, 0.0, 15.0), 1000.0, 800.0))
        val moved = cam.panned(100.0, 0.0, 800.0)
        val after = assertNotNull(moved.project(V3(15.0, 0.0, 15.0), 1000.0, 800.0))
        assertTrue(abs(after.x - before.x - 100) < 2.0, "dragged 100 px right, the table moved ${after.x - before.x}")
        val far = cam.panned(1e6, 1e6, 800.0)
        assertTrue(far.targetX in 0.0..30.0 && far.targetZ in 0.0..30.0)
    }

    @Test
    fun tapOnAModelsPicturePicksIt() {
        val b = flat(6, 6)
        val cam = TableCamera(6, 6, targetX = 3.5, targetZ = 3.5, zoom = 3.0)
        val s = TableSprites.standee(7, b, Pos(3, 3), 25)
        val mid = assertNotNull(cam.project(s.foot + TableCamera.UP * (s.height / 2), 1000.0, 800.0))
        assertEquals(7, TableSprites.pick(cam, mid.x, mid.y, 1000.0, 800.0, listOf(s))?.id)
        assertEquals(null, TableSprites.pick(cam, 10.0, 10.0, 1000.0, 800.0, listOf(s)))
    }

    @Test
    fun aFingerOnTheTablePicksThePointUnderIt() {
        val b = flat(6, 6)
        val cam = TableCamera(6, 6, targetX = 3.0, targetZ = 3.0, zoom = 2.0)
        val sp = assertNotNull(cam.project(V3(2.3, 0.0, 3.7), 1000.0, 800.0))
        val (x, z) = assertNotNull(cam.pickPoint(sp.x, sp.y, 1000.0, 800.0, b))
        assertEquals(2.3, x, 0.02); assertEquals(3.7, z, 0.02)
    }

    @Test
    fun aPictureStandsWhereTheEngineStandsTheModelNotOnTheCellCentre() {
        // P5 of docs/tabletop-movement-v1.1.md: a 50mm base flush against a wall stands off its cell centre; the picture follows it
        val b = flat(6, 6)
        val s = TableSprites.standee(7, b, 3.98, 2.25, 50)
        assertEquals(3.98, s.foot.x, 1e-9); assertEquals(2.25, s.foot.z, 1e-9)
        assertEquals(TableSprites.standee(7, b, Pos(3, 2), 50).foot.y, s.foot.y, 1e-9)
    }

    @Test
    fun aStepStartsWhereTheViewWasAndEndsASixteenthRound() {
        val cam = TableCamera(10, 10)
        val turning = cam.turned(1)
        assertTrue(abs(turning.yaw - cam.yaw) < 1e-9)
        assertTrue(abs(turning.copy(spinDeg = 0.0).yaw - cam.yaw - Math.PI / 8) < 1e-9)
        assertEquals(0, cam.turned(-1).copy(spinDeg = 0.0).turned(1).turn)
    }

    @Test
    fun aWholeRoundOfStepsComesBackToTheStart() {
        var cam = TableCamera(10, 10)
        repeat(TableCamera.STEPS) { cam = cam.turned(1).copy(spinDeg = 0.0) }
        assertEquals(0, cam.turn)
        assertTrue(abs(cam.yaw - TableCamera(10, 10).yaw) < 1e-9)
    }

    @Test
    fun everyFourthStepLooksStraightAlongATableAxis() {
        for (turn in 2 until TableCamera.STEPS step 4) {
            val cam = TableCamera(10, 10, turn = turn)
            val e = cam.eye; val t = cam.target
            assertTrue(abs(e.x - t.x) < 1e-9 || abs(e.z - t.z) < 1e-9, "turn $turn: eye $e target $t")
        }
    }

    @Test
    fun homeTurnsBackTheShorterWay() {
        assertEquals(0, TableCamera(10, 10, turn = 6).home().turn)
        assertEquals(135.0, TableCamera(10, 10, turn = 6).home().spinDeg, 1e-9)
        assertEquals(-135.0, TableCamera(10, 10, turn = 10).home().spinDeg, 1e-9)
    }

    /** APP-101: centring on a tapped model keeps the zoom and the turn, and puts it in the middle of what the HUD leaves free. */
    @Test
    fun centringOnAPointKeepsTheZoomAndTheTurn() {
        val insets = ViewInsets.of(800.0, 360.0, 0.0, 110.0, 0.0, 70.0); val free = insets.free(800.0, 360.0)
        for (turn in 0 until TableCamera.STEPS) {
            val cam = TableCamera(30, 30, targetX = 5.0, targetZ = 25.0, turn = turn, zoom = 3.0)
            val c = cam.centring(14.0, 16.0, 800.0, 360.0, insets)
            assertEquals(3.0, c.zoom); assertEquals(turn, c.turn)
            val p = assertNotNull(c.project(V3(14.0, 0.0, 16.0), 800.0, 360.0))
            assertTrue(abs(p.x - (free.left + free.right) / 2) < 8 && abs(p.y - (free.top + free.bottom) / 2) < 8, "turn $turn: $p")
        }
    }

    /** APP-237: locked on a model the view may leave the table: a model in a corner stands exactly in the middle of the free screen, and stays there on every step and frame of a turn. */
    @Test
    fun aLockedModelStaysPutWhileTheViewTurns() {
        val w = 800.0; val h = 360.0
        for (insets in listOf(ViewInsets.NONE, ViewInsets.of(w, h, 200.0, 40.0, 0.0, 70.0))) for ((x, z) in listOf(0.5 to 0.5, 29.5 to 0.5, 14.0 to 29.0)) {
            val free = insets.free(w, h)
            for (step in 0 until TableCamera.STEPS) for (spin in listOf(0.0, -22.5, -7.0)) {
                val c = TableCamera(30, 30, targetX = 15.0, targetZ = 9.0, turn = step, zoom = 3.0, spinDeg = spin).standing(x, z, w, h, insets)
                assertEquals(3.0, c.zoom); assertEquals(step, c.turn); assertEquals(spin, c.spinDeg)
                val p = assertNotNull(c.project(V3(x, 0.0, z), w, h))
                assertEquals((free.left + free.right) / 2, p.x, 1e-6, "across, turn $step $spin"); assertEquals((free.top + free.bottom) / 2, p.y, 1e-6, "down, turn $step $spin")
            }
        }
    }

    /** APP-237: what a locked camera has to show fits a box round its model. */
    @Test
    fun aShotRoundALockedModelHoldsAllOfIt() {
        val s = Shot(10.0, 12.0, 3.0, 4.0, 400).around(6.0, 13.0)
        assertEquals(listOf(6.0, 13.0, 7.0, 5.0), listOf(s.cx, s.cz, s.halfW, s.halfH))
        val p = Shot(0.0, 0.0, 1.0, 1.0, 400, points = listOf(FramePoint(5.0, 5.0, 0.5, 1.0), FramePoint(9.0, 5.0, 0.5, 1.0))).around(5.0, 5.0)
        assertEquals(listOf(5.0, 5.0, 4.5, 0.5), listOf(p.cx, p.cz, p.halfW, p.halfH)); assertTrue(p.points.isEmpty())
    }

    /** APP-97: a tap on the middle of a side edge turns the view one step that way; the corners and the rest of the screen do not. */
    @Test
    fun aTapOnTheMiddleOfASideEdgeTurnsTheView() {
        val w = 800.0; val h = 360.0
        assertEquals(-1, TableCamera.edgeTurn(10.0, 180.0, w, h)); assertEquals(1, TableCamera.edgeTurn(790.0, 180.0, w, h))
        for (x in listOf(10.0, 790.0)) for (y in listOf(10.0, 110.0, 250.0, 350.0)) assertEquals(0, TableCamera.edgeTurn(x, y, w, h), "corner $x,$y")
        for (x in listOf(100.0, 400.0, 700.0)) assertEquals(0, TableCamera.edgeTurn(x, 180.0, w, h), "inside at $x")
        // APP-284: the edges are those of the table the side panels leave free
        fun free(x: Double, left: Double, right: Double) = TableCamera.edgeTurn(x, 180.0, w, h, left, right)
        assertEquals(listOf(-1, 0, 1), listOf(free(190.0, 180.0, 710.0), free(445.0, 180.0, 710.0), free(700.0, 180.0, 710.0)))
        assertEquals(1, free(790.0, 180.0, 800.0)); assertEquals(0, free(10.0, 400.0, 400.0), "no table left")
        assertEquals(22.5, TableCamera.STEP_DEG)
    }

    @Test
    fun anEdgeOnViewSeesATallColumnHideTheCellBehindIt() {
        // turn 1: yaw 90°, the eye is straight out along +x: cell (2,1) stands between the eye and cell (1,1)
        val heights = List(25) { if (it == 1 * 5 + 2) 6 else 0 }
        val b = flat(5, 5, heights)
        val cam = TableCamera(5, 5, targetX = 1.5, targetZ = 1.5, turn = 1, zoom = 3.0)
        assertEquals(Pos(2, 1), cam.pick(500.0, 400.0, 1000.0, 800.0, b))
        // from the other edge (turn 5) the same cell is in plain view
        assertEquals(Pos(1, 1), cam.copy(turn = 5).pick(500.0, 400.0, 1000.0, 800.0, b))
    }

    // ---- APP-201: pieces drawn whole, with a front

    private val wholes = listOf("wrecked-tank", "wrecked-transport", "wrecked-gun", "wrecked-cart", "wreck", "fallen-beams", "statue-saint", "statue-angel", "statue-horseman", "gun-deck", "wagon-on-side", "boiler")

    /** The piece [id] turned [t], alone on a table with 2" round it. */
    private fun alone(id: String, t: Int = 0): Board = PieceCatalog.entry(id)!!.piece(turn = t)!!.let { p -> Maps.board(MapLayout("p", "P", p.w + 4, p.h + 4, listOf(Placement(p, 2, 2, single = true)), zone = 0)) }

    /** The outline of a part on the table: the corners of a box or a slab, the rim of a drum. */
    private fun outline(p: WholePiece.Part): List<Pair<Double, Double>> = when (p) {
        is WholePiece.Box -> listOf(p.x0 to p.z0, p.x1 to p.z0, p.x1 to p.z1, p.x0 to p.z1)
        is WholePiece.Slab -> { val l = kotlin.math.hypot(p.x1 - p.x0, p.z1 - p.z0); val ox = (p.z1 - p.z0) / l * p.thick / 2; val oz = (p.x0 - p.x1) / l * p.thick / 2
            listOf(p.x0 + ox to p.z0 + oz, p.x0 - ox to p.z0 - oz, p.x1 + ox to p.z1 + oz, p.x1 - ox to p.z1 - oz) }
        is WholePiece.Drum -> listOf(p.x - p.r to p.z, p.x + p.r to p.z, p.x to p.z - p.r, p.x to p.z + p.r)
        is WholePiece.Prism -> (p.near + p.far).map { it.x to it.z }
        is WholePiece.Wheel -> (p.hull.near + p.hull.far).map { it.x to it.z }
    }

    @Test
    fun aWholePieceStaysInItsCellsAndUnderTheirHeight() {
        for (id in wholes) for (t in 0..3) {
            val b = alone(id, t); val w = WholePiece.of(b).single()
            val high = w.cells.maxOf { b.heightAt(it) }.toDouble()
            for (p in w.parts) {
                if (!w.onPlinth) assertTrue(p.top <= high + 1e-9, "$id turned $t: a part reaches ${p.top}, over $high")
                // what came off it lies beside the piece, low, and is drawn only (its solid parts: PieceShapeTest)
                val out = if (p.top < b.groundAt(w.cells.first()) + 0.8) 1.6 else if (id == "gun-deck") 0.9 else 0.15
                for ((x, z) in outline(p)) assertTrue(w.cells.any { x in it.x - out - 1e-6..it.x + 1 + out + 1e-6 && z in it.y - out - 1e-6..it.y + 1 + out + 1e-6 }, "$id turned $t: a part reaches $x, $z")
            }
            if (!w.onPlinth) assertEquals(high, w.parts.maxOf { it.top }, 0.01, "$id turned $t is drawn at its height")
        }
    }

    @Test
    fun aPieceTurnedHalfWayRoundIsItsOwnMirrorImage() {
        for (id in wholes) for (t in 0..1) {
            val a = alone(id, t); val c = alone(id, t + 2)
            fun shape(b: Board, turned: Boolean) = WholePiece.of(b).single().parts.map { p -> outline(p).map { (x, z) -> (if (turned) b.width - x to b.height - z else x to z).let { (u, v) -> Math.round(u * 1000 + 0.01) to Math.round(v * 1000 + 0.01) } }.toSet() to Math.round(p.top * 1000) }
            assertEquals(shape(a, true), shape(c, false), "$id turned $t"); assertTrue(shape(a, false) != shape(c, false), "$id turned $t looks the same from both sides")
        }
        assertTrue(!TableMeshes.build(alone("wrecked-tank", 0)).positions.contentEquals(TableMeshes.build(alone("wrecked-tank", 2)).positions))
    }

    @Test
    fun aWreckIsFlatOnTopOverEachOfItsCells() {
        for (t in 0..3) {
            val b = alone("wreck", t); val cells = WholePiece.of(b).single().cells
            assertEquals(6, cells.size)
            val tops = raised(TableMeshes.build(b)).filter { (c, n) -> n.y > 0.995 && c.all { abs(it.y - 3.0) < 1e-6 } }.map { it.first }
            for (p in cells) for ((dx, dz) in listOf(0.2 to 0.3, 0.5 to 0.5, 0.8 to 0.6)) assertTrue(tops.any { over(it, p.x + dx, p.y + dz) }, "turned $t: a hole at $p")
        }
    }

    /** Whether the point is inside the triangle seen from above. */
    private fun over(t: List<V3>, x: Double, z: Double): Boolean {
        val s = (0..2).map { i -> val a = t[i]; val b = t[(i + 1) % 3]; (b.x - a.x) * (z - a.z) - (b.z - a.z) * (x - a.x) }
        return s.all { it >= -1e-9 } || s.all { it <= 1e-9 }
    }

    /** APP-217: with one cell looked over, that one shows its ground and each other still something as high as its obstacle. */
    @Test
    fun aPieceWithACellLookedOverFallsBackToFragments() {
        for (id in wholes.filter { !it.startsWith("statue") }) for (t in 0..3) {
            val b = alone(id, t); val cells = WholePiece.of(b).single().cells; val gone = cells.first()
            val tris = raised(TableMeshes.build(b, over = setOf(gone))).map { it.first }
            fun highest(p: Pos) = tris.filter { c -> (c.sumOf { it.x } / 3).let { it > p.x && it < p.x + 1 } && (c.sumOf { it.z } / 3).let { it > p.y && it < p.y + 1 } }.maxOfOrNull { c -> c.maxOf { it.y } } ?: 0.0
            assertTrue(highest(gone) <= b.groundAt(gone) + 1e-6, "$id turned $t: something stands on $gone")
            for (p in cells.drop(1)) assertTrue(highest(p) > b.groundAt(p) + 0.65 * b.obstacleAt(p), "$id turned $t: ${highest(p)} at $p")
        }
        val statue = alone("statue-saint"); val plinth = WholePiece.of(statue).single().cells
        assertTrue(raised(TableMeshes.build(statue, over = setOf(plinth.first()))).all { (c, _) -> c.all { it.y <= TableMeshes.PLINTH + 1e-6 } }, "no figure over a plinth looked over")
    }

    @Test
    fun aBareCellAndALoneBeamKeepTheirFragment() {
        for (look in listOf(Look.TANK, Look.TRUCK, Look.GUN, Look.CART, Look.WRECK, Look.BEAMS, Look.WAGON, Look.BOILER)) obstacles(look, 2, ew).let { b ->
            assertEquals(0, WholePiece.of(b).size); assertTrue(raised(TableMeshes.build(b)).isNotEmpty(), "$look") }
        for (l in Maps.all) { val b = Maps.board(l); for (w in WholePiece.of(b)) assertTrue(w.cells.size > 1 || b.lookAt(w.cells.single()) == Look.GUN, "${l.id}: ${w.cells}") }
    }

    /** A tank whose turn is not known (a table saved before APP-201) still lies along its cells. */
    @Test
    fun aPieceWithoutATurnLiesAlongItsCells() {
        val ns = TerrainPieces.wreckedTank().turned(1).let { p -> Piece(p.name, p.w, p.h, p.cells, kind = p.kind) }
        val b = Maps.board(MapLayout("p", "P", 8, 8, listOf(Placement(ns, 2, 2, single = true)), zone = 0))
        assertEquals(0, b.features.single().turn)
        val hull = WholePiece.of(b).single().parts.first() as WholePiece.Prism
        assertTrue(hull.maxZ - hull.minZ > 3 && hull.maxX - hull.minX < 1, "its tracks run down the table")
    }

    @Test
    fun wireAndWaterRunAlongTheirPiece() {
        fun turned(p: Piece) = Maps.board(MapLayout("p", "P", 20, 20, listOf(Placement(p, 2, 2, single = true)), zone = 0)).let { b -> b.features.single().cells.map { TableMeshes.fromAbove(b, it) }.filter { it.first in setOf(Surface.WIRE, Surface.WATER) }.map { it.second }.toSet() }
        for (p in listOf(TerrainPieces.wireField(7, 2), TerrainPieces.stream(14, 3, 9).rotated90())) { assertEquals(setOf(false), turned(p), p.name); assertEquals(setOf(true), turned(p.rotated90()), p.name) }
    }

    @Test
    fun aCurveOfSandbagsHasNoGaps() {
        for (t in 0..3) {
            val b = alone("sandbag-curve", t); val cells = b.features.single().cells
            assertEquals(listOf(1, 1, 2, 2, 2), cells.map { b.cornersJoined(it).size }.sorted())
            val tris = raised(TableMeshes.build(b)).map { it.first }.filter { c -> c.minOf { it.y } > 0.5 }
            for (p in cells) for ((dx, dz) in b.cornersJoined(p)) for (k in listOf(0.0, 0.2, 0.35, 0.499))
                assertTrue(tris.any { over(it, p.x + 0.5 + dx * k, p.y + 0.5 + dz * k) }, "turned $t: a gap on $p toward its corner $dx, $dz")
        }
        for (l in Maps.all) { val b = Maps.board(l); for (f in b.features) if (f.name != "Curved sandbags") for (p in f.cells) assertEquals(emptyList(), b.cornersJoined(p), "${l.id}: ${f.name}") }
    }
}
