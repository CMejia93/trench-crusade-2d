package tc.engine.sim

import kotlinx.serialization.json.Json
import tc.engine.dice.SeededRng
import tc.engine.play.Surface
import tc.engine.play.TableMeshes
import tc.engine.play.net.BoardDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-20 P2: roads, tracks and paved ground are drawn and change nothing in play. */
class PavingTest {
    private val data = TestShared.data
    private val json = Json { allowStructuredMapKeys = true }
    /** Every surface once, a road from side to side through both zones, and a crossing. */
    private val roads = listOf(
        Paving(Pavement.LAWN, 0, 0, 36, 36), Paving(Pavement.COBBLES, 12, 12, 12, 12), Paving(Pavement.ROAD, 0, 17, 36, 3), Paving(Pavement.RAILS, 24, 0, 3, 36, turned = true),
        Paving(Pavement.FLAGSTONES, 10, 28, 6, 4), Paving(Pavement.FLOORBOARDS, 28, 4, 40, 40),
    )
    private fun plain(l: MapLayout) = Maps.board(l.with(paving = emptyList()))
    private fun paved(l: MapLayout) = Maps.board(l.with(paving = roads))

    @Test fun aPavedTablePlaysAsTheSameTableWithout() {
        for (l in listOf(Places.crossroads, Places.canalDocks)) {
            val a = plain(l); val b = paved(l)
            assertTrue(a.paving.isEmpty() && b.paving.isNotEmpty())
            assertEquals(BoardDto.of(a), BoardDto.of(b).copy(paving = ""), l.id)
            fun game(on: Board, at: Pos) = GameState(data, on, listOf(ModelState(0, 0, 0, data.model("janissary"), at)), 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)) }
            for (at in listOf(Pos(4, 18), Pos(20, 4))) assertEquals(game(a, at).let { it.probeReach(it.models[0], 30) }, game(b, at).let { it.probeReach(it.models[0], 30) }, "${l.id} $at")
            val spots = (0 until a.width * a.height step 7).map { Pos(it % a.width, it / a.width) }.filter { a.passable(it) }
            for (p in spots.filterIndexed { i, _ -> i % 5 == 0 }) for (q in spots) {
                assertEquals(a.hasLos(p, q), b.hasLos(p, q), "${l.id} $p $q"); assertEquals(a.targetInCover(p, q), b.targetInCover(p, q), "${l.id} $p $q")
            }
        }
    }

    @Test fun theLaterRectangleWinsAndARoadCrossesAZoneOnlyAtItsGaps() {
        val b = paved(Places.crossroads)
        fun at(x: Int, y: Int) = b.paving[Maps.toBoard(Places.crossroads, Pos(x, y))]
        assertEquals(Paved(Pavement.COBBLES), at(13, 13)); assertEquals(Paved(Pavement.ROAD), at(13, 18)); assertEquals(Paved(Pavement.RAILS, true), at(25, 18)); assertEquals(Paved(Pavement.LAWN), at(9, 9))
        // never on a zone's trench, its parapet or the rim; on every other cell
        val dug = b.features.filter { Maps.isZoneTrench(it) || Maps.isParapet(it) }.flatMap { it.cells }.toSet()
        assertTrue(dug.isNotEmpty())
        for (y in 0 until b.height) for (x in 0 until b.width) assertEquals(Pos(x, y) !in dug && !b.isRim(Pos(x, y)), Pos(x, y) in b.paving, "$x,$y")
        assertTrue((0 until b.height).any { y -> b.isParapet(Pos(b.rim + Maps.ZONE, y)) && Pos(b.rim + Maps.ZONE, y) in b.paving }, "a zone's level gap is paved across")
    }

    @Test fun pavingIsKeptByTheFileTheMessageAndEveryCopyOfTheTable() {
        val l = Places.crossroads.with(paving = roads); val b = Maps.board(l)
        assertEquals(roads, MapIo.fromJson(MapIo.toJson(l)).paving); assertEquals(b.paving, Maps.board(MapIo.fromJson(MapIo.toJson(l))).paving)
        val dto = json.decodeFromString(BoardDto.serializer(), json.encodeToString(BoardDto.serializer(), BoardDto.of(b)))
        assertEquals(BoardDto.of(b), dto); assertEquals(b.paving, dto.board().paving)
        val p = setOf(Pos(20, 20))
        for ((what, c) in listOf("pieces" to b.withPieces(p), "no pieces" to b.withPieces(p).withoutPieces(p), "fire" to b.withFire(p), "an element" to b.withElement(p, "GAS"), "a piece gone" to b.without(p)))
            assertEquals(b.paving, c.paving, what)
        assertEquals(b.paving.filterKeys { b.onBattlefield(it) }.size, b.battlefield().paving.size)
        assertEquals(Paved(Pavement.ROAD), b.layoutView().paving[Pos(0, 18)].let { it ?: b.layoutView().paving[Pos(10, 18)] })
        assertEquals(36, b.layoutView().paving.keys.maxOf { it.x } + 1)
        assertEquals(b.paving, Scenario.I.withMap(l).board().paving)
    }

    @Test fun `p72 a building moved by Lordship of This World takes its floor along and leaves the road`() {
        val shed = TerrainPieces.building("Shed", listOf("44.44", "4...4", "4...4", "44.44"), floor = Pavement.FLOORBOARDS)
        val b = Maps.board(MapLayout("t", "T", 24, 24, listOf(Placement(shed, 4, 4, single = true)), zone = 0, paving = listOf(Paving(Pavement.COBBLES, 0, 0, 24, 24))))
        assertEquals(Surface.FLOORBOARDS to false, TableMeshes.fromAbove(b, Pos(5, 5))); assertEquals(Surface.COBBLES to false, TableMeshes.fromAbove(b, Pos(12, 12)))
        val c = assertNotNull(b.moved(b.features.single(), 6, 6))
        assertEquals(b.paving, c.paving)
        assertEquals(Surface.COBBLES to false, TableMeshes.fromAbove(c, Pos(5, 5))); assertEquals(Surface.FLOORBOARDS to false, TableMeshes.fromAbove(c, Pos(11, 11)))
        assertEquals(Surface.COBBLES, TableMeshes.fromAbove(b.without(b.features.single().cells), Pos(5, 5)).first, "a building blown up leaves no floor")
        assertEquals(Pavement.FLOORBOARDS, shed.turned(1).floor); assertEquals(Pavement.FLOORBOARDS, shed.rotated180().with(name = "Hut").floor)
        val back = MapIo.fromJson(MapIo.toJson(MapLayout("t", "T", 24, 24, listOf(Placement(shed, 4, 4, single = true)), zone = 0)))
        assertEquals(Pavement.FLOORBOARDS, back.placements.single().piece.floor)
    }

    @Test fun aMapAndATableFromBeforeOpenWithNone() {
        val text = MapIo.toJson(TestTables.brokenManors); assertFalse("paving" in text)
        assertTrue(MapIo.fromJson(text).paving.isEmpty())
        val board = json.encodeToString(BoardDto.serializer(), BoardDto.of(plain(TestTables.brokenManors))); assertFalse("paving" in board)
        assertTrue(json.decodeFromString(BoardDto.serializer(), board).board().paving.isEmpty())
    }

    @Test fun mudAndTrenchesAreDrawnOverARoadAndRutsRunDownItsMiddle() {
        val pieces = listOf(Placement(TerrainPieces.craterField(4, 4), 2, 2, single = true), Placement(TerrainPieces.dugTrenchV(8), 10, 2, single = true))
        val b = Maps.board(MapLayout("t", "T", 30, 30, pieces, zone = 0, paving = listOf(Paving(Pavement.FLAGSTONES, 0, 0, 30, 12), Paving(Pavement.ROAD, 0, 20, 30, 3), Paving(Pavement.RAILS, 24, 0, 6, 12, turned = true))))
        for (f in b.features) for (c in f.cells) if (b.at(c) != Terrain.OPEN) assertNotEquals(Surface.FLAGSTONES, TableMeshes.fromAbove(b, c).first, "$c")
        assertEquals(listOf(21.5, 21.5, 21.5), (20..22).map { TableMeshes.lane(b, Pos(5, it)) })
        assertEquals(listOf(25.5, 25.5, 25.5, 28.5, 28.5, 28.5), (24..29).map { TableMeshes.lane(b, Pos(it, 5)) }, "two tracks side by side")
        assertNull(TableMeshes.lane(b, Pos(0, 0))); assertEquals(Surface.RAILS to true, TableMeshes.fromAbove(b, Pos(25, 5)))
    }
}
