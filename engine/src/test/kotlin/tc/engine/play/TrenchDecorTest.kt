package tc.engine.play

import org.junit.jupiter.api.Test
import tc.engine.play.net.BoardDto
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Placement
import tc.engine.sim.Pos
import tc.engine.sim.Terrain
import tc.engine.sim.TerrainPieces
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SCENARIOS-15: decorations in the trench corridors: scatter terrain, "decorative" and ignored by the rules (Rulebook p.31). */
class TrenchDecorTest {
    private val tables = Maps.all.map { it.id to Maps.board(it) }
    /** The tables whose zone trenches are all the defender's (Rulebook p.82, p.94). */
    private val oneSided = setOf(Maps.trenchLine.id, Maps.gasLine.id)

    /** Against a wall at least as high as it is, on the corridor's floor; none in the gaps, on scatter, at a ladder that is climbed, or off the corridor. */
    @Test
    fun eachThingStandsAtAWallInsideACorridor() {
        for ((id, b) in tables) for (i in TrenchDecor.of(b)) {
            val why = "$id: $i"
            assertTrue(b.groundAt(i.cell) < 0 || Maps.isZoneTrench(b.featureAt(i.cell)), why)
            for (p in i.cells) {
                val wall = Pos(p.x + i.wx, p.y + i.wy)
                assertEquals(Terrain.TRENCH, b.at(p), why); assertEquals(i.floor, b.groundAt(p), why)
                assertTrue(b.at(wall) != Terrain.TRENCH && b.groundAt(wall) - i.floor >= i.kind.height, why)
                assertTrue(p !in b.ladders && wall !in b.ladders && b.obstacleAt(p) == 0, why)
            }
            // SCENARIOS-34: a defender's section is walked into at its ends (Rulebook p.82): nothing in the last inch of its corridor
            if (id in oneSided) for (k in listOf(-1, 1)) assertEquals(Terrain.TRENCH, b.at(Pos(i.cell.x + k * abs(i.wy), i.cell.y + k * abs(i.wx))), "$why: at its end")
            if (i.kind == TrenchDecor.Kind.LADDER) assertTrue(!b.isRim(Pos(i.cell.x + i.wx, i.cell.y + i.wy)), "$why: no ladder over the table's rim")
        }
    }

    @Test
    fun theSameTableHasTheSameThingsTurnedHalfWayRound() {
        for (l in Maps.all) {
            val b = Maps.board(l); val all = TrenchDecor.of(b)
            assertEquals(all, TrenchDecor.of(BoardDto.of(b).board()), "${l.id}: the same table")
            fun key(i: TrenchDecor.Item) = listOf(i.kind, i.x, i.y, i.wx, i.wy)
            if (l.id in oneSided) continue
            assertEquals(all.map(::key).toSet(), all.map { key(it.copy(x = b.width - it.x, y = b.height - it.y, wx = -it.wx, wy = -it.wy)) }.toSet(), l.id)
        }
    }

    /** About one for each 5" of corridor, never two in a heap, and every kind to be seen on the tables. */
    @Test
    fun aboutOneToFiveInchesOfCorridor() {
        for ((id, b) in tables) {
            val all = TrenchDecor.of(b)
            val zone = b.features.filter(Maps::isZoneTrench)
            for (f in zone) {
                val n = all.count { it.cell in f.cells }; val len = f.h
                assertTrue(n >= 1 && n <= len / 4.0 + 1, "$id: $n things on $len\" of corridor")
            }
            for ((k, i) in all.withIndex()) for (j in all.drop(k + 1)) assertTrue(hypot(i.x - j.x, i.y - j.y) >= TrenchDecor.APART - 1e-9, "$id: $i and $j")
        }
        // the zones' trenches are alike on most tables, so a few more with a trench dug across the middle too
        val dug = (10..16).map { x -> "dug" to Maps.board(tc.engine.sim.MapLayout("dug-$x", "Dug", 36, 36, listOf(tc.engine.sim.Placement(tc.engine.sim.TerrainPieces.dugTrenchV(12), x, 4)))) }
        assertEquals(TrenchDecor.Kind.entries.toSet(), (tables + dug).flatMap { (_, b) -> TrenchDecor.of(b).map { it.kind } }.toSet())
    }

    /** A trench dug across the table, not only the zones', has its things too. */
    @Test
    fun aDugTrenchIsDecorated() {
        val b = Maps.board(MapLayout("dug-36", "Dug 36", 36, 36, listOf(Placement(TerrainPieces.dugTrench(16), 10, 17, central = true))))
        assertTrue(TrenchDecor.of(b).any { it.floor < 0 }, "${TrenchDecor.of(b)}")
    }

    /** Decoration only: working it out and drawing it leaves the board, all that is saved of it, as it was; fire or an Altar only takes away what stood there. */
    @Test
    fun theBoardIsTheSameWithAndWithoutThem() {
        for (l in Maps.all) {
            val bare = Maps.board(l); val was = BoardDto.of(bare)
            val all = TrenchDecor.of(bare); TableMeshes.build(bare)
            assertEquals(was, BoardDto.of(bare), l.id); assertEquals(BoardDto.of(Maps.board(l)), BoardDto.of(bare), l.id)
            val i = all.firstOrNull() ?: continue
            for (b in listOf(bare.withFire(setOf(i.cell)), bare.withPieces(setOf(i.cell)))) assertEquals(all.filter { i.cell !in it.cells }, TrenchDecor.of(b), l.id)
        }
    }

    /** The pictures' places here are the ones the atlas was drawn with (`tools/terrain/decor.py`), and none lies over another. */
    @Test
    fun thePicturesAreWhereTheAtlasHasThem() {
        val j = java.io.File("../app/src/main/assets/terrain/terrain.json").readText()
        for ((layer, of) in listOf<Pair<String, (TrenchDecor.Kind) -> TrenchDecor.Rect?>>("face" to { it.face }, "top" to { it.top })) {
            val block = j.substringAfter("\"$layer\": {").substringBefore("}")
            val rects = TrenchDecor.Kind.entries.mapNotNull { k -> of(k)?.let { k to it } }
            assertEquals(rects.associate { (k, r) -> k.name.lowercase() to "${r.x} ${r.y} ${r.w} ${r.h}" }, Regex("\"([a-z]+)\": \"([0-9 ]+)\"").findAll(block).associate { it.groupValues[1] to it.groupValues[2] })
            for ((k, r) in rects) for ((m, q) in rects) if (k < m)
                assertTrue(r.x + r.w < q.x || q.x + q.w < r.x || r.y + r.h < q.y || q.y + q.h < r.y, "$k lies over $m")
        }
        // SCENARIOS-33: and those of what lies about a table and hangs on its walls
        fun rects(layer: String) = Regex("\"([a-z0-9_]+)\": \"([0-9 ]+)\"").findAll(j.substringAfter("\"$layer\": {").substringBefore("}")).map { it.groupValues[2] }.toSet()
        for ((layer, on) in listOf("bits" to Surface.BITS, "bits2" to Surface.BITS2)) for (k in TableScatter.Bit.entries) if (k.layer == on) assertTrue(k.rect.let { "${it.x} ${it.y} ${it.w} ${it.h}" } in rects(layer), "$k in $layer")
        for (h in TableScatter.Hung.entries) assertTrue(h.rect.let { "${it.x} ${it.y} ${it.w} ${it.h}" } in rects("sides"), "$h")
        assertTrue(TrenchDecor.Kind.entries.all { it.form == TrenchDecor.Form.HUNG || it.form == TrenchDecor.Form.LEANING || it.height <= 0.5 }, "a box at most 1/2\" high")
        assertTrue(TrenchDecor.Kind.entries.all { it.along <= 3.0 && it.out < 1.0 && abs(it.height) < 3.0 })
    }
}
