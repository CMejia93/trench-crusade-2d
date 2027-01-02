package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** APP-299 (Christian, 2027-01-02): crates and ammunition boxes have level tops and come in several kinds; the heaps of defective shells differ. */
class StoreShapesTest {
    private fun alone(p: Piece): Board = Maps.board(MapLayout("p", "P", p.w + 6, p.h + 6, listOf(Placement(p, 3, 3, single = true)), zone = 0))
    /** The shape of what stands on [p], from the corner of its cell. */
    private fun shape(b: Board, p: Pos): String = (b.obstacleShapes.of(p) + b.obstacleShapes.trimOf(p)).joinToString { k -> when (k) {
        is ObstaclePart.Slab -> "%.2f %.2f %.2f %.2f %.2f".format(java.util.Locale.ROOT, k.x0 - p.x, k.z0 - p.y, k.x1 - p.x, k.y0, k.tops.max()) + k.n
        is ObstaclePart.Prism -> (k.near + k.far).joinToString { "%.2f %.2f %.2f".format(java.util.Locale.ROOT, it.x - p.x, it.y, it.z - p.y) } + k.n
        else -> error("$k") } }
    private fun made(id: String, size: String? = null) = PieceCatalog.entry(id)!!.let { it.piece(size ?: it.first.key)!! }

    @Test fun theTopsOfBoxesAreLevelAndAsHighAsTheirCover() {
        for (p in listOf(made("crates"), made("crate-corner"), made("crate-pile"), made("ammo-boxes", "3"), made("supply-dump"))) { val b = alone(p)
            for (c in b.features.single().cells) if (b.lookAt(c) in setOf(Look.CRATES, Look.AMMO)) { val parts = b.obstacleShapes.of(c)
                for (k in parts) if (k is ObstaclePart.Slab) assertEquals(k.tops.min(), k.tops.max(), "${p.name} at $c")
                assertEquals(b.obstacleAt(c).toDouble(), parts.maxOf { k -> if (k is ObstaclePart.Slab) k.tops.max() else if (k is ObstaclePart.Prism) (k.near + k.far).maxOf { it.y } else 0.0 }, 0.01) } }
    }

    @Test fun everyKindIsOfferedAndLooksLikeNoOther() {
        val kinds = listOf("crate", "crate-slatted", "crate-chest", "crate-open", "crate-banded").map { made(it) } + listOf("cartridge-boxes", "grenade-boxes", "shell-boxes").flatMap { listOf(made(it, "2"), made(it, "2-open")) }
        assertEquals(11, kinds.map { p -> alone(p).let { shape(it, Pos(3, 3)) } }.toSet().size)
        for (p in kinds) assertFalse(p.cells.values.any { it.look.standable || it.t != Terrain.COVER || it.ob != 1 }, "${p.name} is Cover 1\" high (Rulebook p.19)")
    }

    private fun height(k: ObstaclePart) = if (k is ObstaclePart.Slab) k.tops.max() else if (k is ObstaclePart.Prism) (k.near + k.far).maxOf { it.y } else 0.0

    @Test fun theFiveColumnsAreAsHighAsTheyBlockAndOneKindInARow() {
        val ids = listOf("column-plain", "column-fluted", "column-square", "column-clustered", "column-drums")
        assertEquals(5, ids.map { id -> alone(made(id)).let { shape(it, Pos(3, 3)) } }.toSet().size)
        for (id in ids) { val b = alone(made(id, "3"))
            for (c in b.features.single().cells) { val parts = b.obstacleShapes.of(c); if (b.obstacleAt(c) > 0) assertEquals(b.obstacleAt(c).toDouble(), parts.maxOf(::height), 0.01, "$id at $c") }
            assertFalse(b.hasLos(Pos(3, 1), Pos(3, 9)), "$id hides what is straight behind it (Rulebook p.15)") }
        val b = alone(TerrainPieces.columnRowV(3)); assertEquals(1, listOf(Pos(3, 3), Pos(3, 5)).map { c -> b.obstacleShapes.of(c).map { it.n to "%.2f".format(java.util.Locale.ROOT, height(it)) } }.toSet().size)
    }

    @Test fun debrisIsDrawnInFourKindsAndStoodOnAsBefore() {
        val b = Board(8, 1, List(8) { Terrain.COVER }, List(8) { 0 }, obstacles = List(8) { 1 }, looks = List(8) { Look.DEBRIS })          // its other half is the twin of this one
        for (x in 0..3) { val of = b.obstacleShapes.debrisOn(Pos(x, 0)); assertEquals(1.0, of.maxOf(::height), 1e-9, "at $x"); assertTrue(b.obstacleShapes.of(Pos(x, 0)).isEmpty()) }
        assertEquals(4, (0..3).map { x -> b.obstacleShapes.debrisOn(Pos(x, 0)).size to b.obstacleShapes.debrisOn(Pos(x, 0)).map { it.n } }.toSet().size)
    }

    @Test fun cellsSideBySideDiffer() {
        for (p in listOf(made("crates", "3"), made("ammo-boxes", "3"), made("spent-shells", "2x2"), made("spent-shells", "3x1"))) { val b = alone(p); val cells = b.features.single().cells
            for (c in cells) for (d in cells) if (c != d && (c.x - d.x) * (c.x - d.x) + (c.y - d.y) * (c.y - d.y) == 1) assertNotEquals(shape(b, c), shape(b, d), "${p.name} at $c and $d") }
        val b = alone(made("spent-shells", "2x2")); assertTrue(b.features.single().cells.map { shape(b, it) }.toSet().size >= 3)
    }
}
