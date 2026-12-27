package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/** SCENARIOS-16 part 1: a saved table holds its placements (schema 4), so its pairs and its Trench sections come back; older files still open. */
class MapIoTest {
    /** Everything a board is, cell by cell. */
    private fun assertSameBoard(a: Board, c: Board, id: String) {
        assertEquals(a.width to a.height, c.width to c.height, id)
        for (y in 0 until a.height) for (x in 0 until a.width) {
            val p = Pos(x, y)
            assertEquals(listOf(a.at(p), a.groundAt(p), a.obstacleAt(p), a.lookAt(p), a.isSmoke(p)), listOf(c.at(p), c.groundAt(p), c.obstacleAt(p), c.lookAt(p), c.isSmoke(p)), "$id $p")
        }
        assertEquals(a.decks, c.decks, id); assertEquals(a.ladders, c.ladders, id); assertEquals(a.features, c.features, id); assertEquals(a.trenchSections, c.trenchSections, id)
    }

    @Test fun everyTableComesBackAsItWas() {
        for (l in Maps.all) {
            val text = MapIo.toJson(l); val back = MapIo.fromJson(text)
            assertSameBoard(Maps.board(l), Maps.board(back), l.id)
            assertEquals(l.placements.map { listOf(it.id, it.x, it.y, it.central, it.single, it.objective, it.onTopOf) }, back.placements.map { listOf(it.id, it.x, it.y, it.central, it.single, it.objective, it.onTopOf) }, l.id)
            assertEquals(listOf(l.name, l.blurb, l.scene, l.logic, l.levels, l.madeFor, l.mirror, l.zone, l.profileId, l.seed), listOf(back.name, back.blurb, back.scene, back.logic, back.levels, back.madeFor, back.mirror, back.zone, back.profileId, back.seed), l.id)
            assertEquals(text, MapIo.toJson(back), "${l.id}: saving it again changes nothing")
        }
    }

    @Test fun aPlayersTableComesBackWithItsCatalogueEntries() {
        for (l in listOf(PlayerMaps.empty, PlayerMaps.fiveObjectives)) {
            val back = MapIo.fromJson(MapIo.toJson(l))
            assertSameBoard(Maps.board(l), Maps.board(back), l.id); assertEquals(l.mirror, back.mirror)
            assertEquals(l.placements.map { it.piece.ref }, back.placements.map { it.piece.ref })
        }
    }

    @Test fun aFileIsShortAndSaysOnlyWhatIsNotUsual() {
        val text = MapIo.toJson(PlayerMaps.done(MapEdit.place(PlayerMaps.empty, PlayerMaps.piece("pillar"), 10, 10)).layout)
        assertTrue("\"schemaVersion\":4" in text); assertFalse("\n" in text)
        for (usual in listOf("central", "single", "mirror", "marker", "ladder", "smoke", "blurb")) assertFalse("\"$usual\"" in text, "$usual in $text")
    }

    @Test fun aSchemaThreeFileStillOpens() {
        val l = Maps.all.first { t -> t.placements.any { it.piece.cells.keys.any { p -> p.up == 1 } } }
        val v3 = Json { encodeDefaults = true }.encodeToString(MapDto.serializer(), MapIo.toDto(l))
        assertTrue("\"schemaVersion\":3" in v3)
        val back = MapIo.fromJson(v3); val a = Maps.board(l); val c = Maps.board(back)
        assertEquals(a.features.associate { it.id to it.cells }, c.features.associate { it.id to it.cells }); assertEquals(a.decks, c.decks)
        assertFalse(back.mirror, "its pieces are single ones")
    }

    /** SCENARIOS-17: a table saved with smoke opens without it, in both forms a file can have, and everything else is as it was. */
    @Test fun aTableSavedWithSmokeOpensWithoutIt() {
        val l = PlayerMaps.fiveObjectives; val old = l.withSmoke(16, 8)
        assertEquals(16, smokeCells(Maps.board(old)).size)
        val text = MapIo.toJson(old); assertTrue("\"smoke\":true" in text)
        val back = MapIo.fromJson(text)
        assertSameBoard(Maps.board(l), Maps.board(back), l.id); assertEquals(l.mirror, back.mirror)
        val v3 = MapIo.fromJson(Json { encodeDefaults = true }.encodeToString(MapDto.serializer(), MapIo.toDto(old)))
        assertEquals(emptySet(), smokeCells(Maps.board(v3)))
        assertEquals(Maps.board(l).features.associate { it.id to it.cells }, Maps.board(v3).features.associate { it.id to it.cells })
    }

    @Test fun aFileThisBuildCannotReadIsRefusedInWords() {
        assertTrue("map schema 9" in assertFailsWith<IllegalArgumentException> { MapIo.fromJson("{\"schemaVersion\":9}") }.message!!)
        val text = MapIo.toJson(PlayerMaps.empty)
        assertFailsWith<IllegalArgumentException> { MapIo.fromJson(text.replace("\"width\":36", "\"width\":36000")) }
        assertFailsWith<IllegalArgumentException> { MapIo.fromJson("not a map") }
    }

    /** APP-201: which way a piece faces survives a map file and a board on the wire; a file from before it reads as not turned. */
    @Test fun theTurnOfAPieceIsKept() {
        fun turns(l: MapLayout) = Maps.board(l).features.associate { it.id to it.turn }
        val known = PlayerMaps.done(MapEdit.place(PlayerMaps.empty, PlayerMaps.piece("wrecked-tank", turn = 3), 12, 8)).layout
        val made = PlayerMaps.empty.with(placements = listOf(Placement(TerrainPieces.wreckedTank().turned(2), 12, 8, id = "p1")))     // no catalogue entry
        for ((l, t) in listOf(known to 3, made to 2)) {
            val text = MapIo.toJson(l)
            assertEquals(t, turns(l)["p1-a"]); assertEquals(turns(l), turns(MapIo.fromJson(text)))
            val b = Maps.board(l); val dto = wire.decodeFromString(tc.engine.play.net.BoardDto.serializer(), wire.encodeToString(tc.engine.play.net.BoardDto.serializer(), tc.engine.play.net.BoardDto.of(b)))
            assertEquals(b.features, dto.board().features)
            assertEquals(0, turns(MapIo.fromJson(text.replace(Regex(",\"turn\":\\d"), "")))["p1-a"], "a file without turns")
        }
        assertFalse("\"turn\"" in MapIo.toJson(PlayerMaps.empty.with(placements = listOf(Placement(TerrainPieces.wreckedTank(), 12, 8, id = "p1")))))
        val old = wire.encodeToString(TerrainFeature.serializer(), Maps.board(made).features.first()).replace(",\"turn\":2", "")
        assertEquals(0, Json.decodeFromString(TerrainFeature.serializer(), old).turn)
    }
    private val wire = Json { allowStructuredMapKeys = true }

    /** SCENARIOS-35: a ground added by a later version does not make the map unreadable. */
    @Test fun anUnknownGroundOpensPlain() {
        val l = Places.crossroads.with(setting = Setting.FOREST)
        val text = MapIo.toJson(l)
        assertTrue("\"FOREST\"" in text)
        val back = MapIo.fromJson(text.replace("\"FOREST\"", "\"MOONSCAPE\""))
        assertEquals(Setting.PLAIN, back.setting)
        assertEquals(MapIo.toJson(l.with(setting = Setting.PLAIN)), MapIo.toJson(back))
    }
}
