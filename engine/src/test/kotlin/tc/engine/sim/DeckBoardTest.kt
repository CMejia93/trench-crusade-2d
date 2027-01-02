package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import tc.engine.play.net.BoardDto

/** MOVE-17 P2: decks on the board and a level for each model (Rulebook p.15 Model Placement, p.29 two levels, p.30 floors of a ruined building). */
class DeckBoardTest {
    private val catwalk = MapLayout("deck-test", "Deck test", 20, 12, listOf(Placement(TerrainPieces.catwalk(8, 1, 3), 6, 5, single = true, id = "walk")), zone = 3)
    private val b = Maps.board(catwalk)
    private val under = Pos(9, 5); private val on = Pos(9, 5, 1)

    @Test fun aDeckCellHasTwoStandingHeights() {
        assertEquals(0, b.heightAt(under)); assertEquals(3, b.heightAt(on))
        assertTrue(b.inBounds(on)); assertFalse(b.inBounds(Pos(9, 6, 1)))
        assertEquals("walk", b.featureAt(on)?.id); assertNull(b.featureAt(under))
        assertTrue(b.neighbors(Pos(9, 6)).containsAll(listOf(under, on)))
        assertTrue(b.hasDrops)
        assertEquals(8, b.feature("walk")!!.area)
    }

    /** p.15: more than half the base on the surface, so even a 60mm base stands on a 1" deck when centred; it fits under when it is shorter than the room. */
    @Test fun basesStandOnAndUnder() {
        for (mm in listOf(25, 32, 40, 50, 60)) assertTrue(b.clearanceFor(mm, 38).canStop(Pt.centreOf(on)), "$mm mm on the deck")
        assertTrue(b.clearanceFor(32, 38).stopsIn(under))
        assertTrue(b.clearanceFor(50, 68).stopsIn(under), "a Sorcerer (68mm) fits under 2.75\"")
        assertFalse(b.clearanceFor(50, 72).stopsIn(under), "a Praetor (72mm) does not")
        assertFalse(b.clearanceFor(60, 82).canStop(Pt(950, 650)), "a big base beside the deck may not reach under it")
        val high = Maps.board(MapLayout("deck-4", "Deck 4", 20, 12, listOf(Placement(TerrainPieces.catwalk(8, 2, 4), 6, 5, single = true)), zone = 3))
        assertTrue(high.clearanceFor(60, 82).stopsIn(Pos(9, 5)), "everyone fits under 4\"")
    }

    /** A deck at table level over a trench dug 3" deep: the room is measured from the trench floor. */
    @Test fun aCrossingOverADugTrench() {
        val h = List(20 * 12) { if (it % 20 in 8..9) -3 else 0 }
        val t = List(20 * 12) { if (it % 20 in 8..9) Terrain.TRENCH else Terrain.OPEN }
        val x = Board(20, 12, t, h, decks = mapOf(Pos(8, 5, 1) to Deck(0), Pos(9, 5, 1) to Deck(0)))
        assertTrue(x.clearanceFor(32, 38).stopsIn(Pos(8, 5))); assertTrue(x.clearanceFor(32, 38).stopsIn(Pos(8, 5, 1)))
        assertFalse(x.clearanceFor(60, 82).stopsIn(Pos(8, 5)))
        assertEquals(listOf(Pos(7, 5), Pos(8, 5, 1), Pos(9, 5, 1), Pos(10, 5)), x.line(Pos(7, 5), Pos(10, 5)))
    }

    @Test fun mapFilesKeepDecksAndOldFilesLoad() {
        val text = MapIo.toJson(catwalk); val back = Maps.board(MapIo.fromJson(text))
        assertEquals(b.decks, back.decks); assertEquals(b.ladders, back.ladders); assertEquals(b.features, back.features)
        val old = MapLayout("old", "Old", 20, 12, listOf(Placement(TerrainPieces.gunDeck(), 6, 5, single = true)), zone = 3)
        val v2 = Json { encodeDefaults = true }.encodeToString(MapDto.serializer(), MapIo.toDto(old).copy(schemaVersion = 2))
        assertTrue("\"schemaVersion\":2" in v2)
        assertEquals(Maps.board(old).features.map { it.copy(dress = null) }, Maps.board(MapIo.fromJson(v2)).features)
    }

    @Test fun decksCrossTheWireAndEveryCopy() {
        val j = Json { allowStructuredMapKeys = true }
        val dto = j.decodeFromString(BoardDto.serializer(), j.encodeToString(BoardDto.serializer(), BoardDto.of(b)))
        assertEquals(b.decks, dto.board().decks)
        assertEquals(on, Pos.read(on.text)); assertEquals("9,5", under.text); assertNull(Pos.read("9,5,2"))
        for (c in listOf(b.withFire(setOf(under)), b.withPieces(setOf(Pos(1, 1))), b.withElement(setOf(Pos(2, 2)), "GAS"), b.layoutView())) assertEquals(b.decks, c.decks)
        assertTrue(b.withFire(setOf(under)).dangerous(under)); assertFalse(b.withFire(setOf(under)).dangerous(on))
        assertTrue(b.without(setOf(Pos(6, 5, 1))).decks.isEmpty(), "a destroyed catwalk is gone whole")
    }

    @Test fun aBookTableShiftsItsDecks() {
        val l = MapLayout("wide", "Wide", 36, 36, listOf(Placement(TerrainPieces.catwalk(8, 1, 3), 14, 10, id = "w")), zone = 6)
        val w = Maps.board(l)
        assertEquals(16, w.decks.size)
        assertEquals(3, w.heightAt(w.fromLayout(Pos(14, 10, 1))))
        assertEquals(w.decks, Maps.board(MapIo.fromJson(MapIo.toJson(l))).decks)
        assertEquals(w.decks.mapKeys { (p, _) -> Pos(w.width - 1 - p.x, w.height - 1 - p.y, 1) }.keys, w.decks.keys, "the twin is turned half round")
    }

    /** Two models on the two levels of one spot: each keeps its height, they are 3" apart (p.15, Within) and neither crowds the other. */
    @Test fun aModelKeepsItsLevel() {
        val d = TestShared.data.model("yeoman")
        val g = GameState(TestShared.data, b, listOf(ModelState(0, 0, 0, d, Pos(1, 1)), ModelState(1, 1, 0, d, Pos(18, 1))), 5, TestShared.cache, ArrayList())
        val (m, e) = g.models
        m.pos = on; e.pos = under
        assertEquals(1, m.level); assertEquals(on, m.pos); assertEquals(0, e.level)
        assertEquals(3.0, g.apart(m, e), 1e-9)
        assertFalse(g.crowded(on, m)); assertFalse(g.crowded(under, e)); assertFalse(g.near(m, e))
        val p = m.at; m.at = e.at; e.at = p
        assertEquals(under, m.pos); assertEquals(on, e.pos)
    }

    @Test fun everyDeckPieceBuilds() {
        for (p in TerrainPieces.move17) {
            val x = Maps.board(MapLayout("p", "P", 24, 14, listOf(Placement(p, 6, 4, single = true)), zone = 3))
            assertTrue(x.decks.isNotEmpty(), p.name)
            for (d in x.decks.keys) if (x.obstacleAt(d) == 0) assertTrue(x.clearanceFor(25, 34).stopsIn(d) || p.name == "Gantry" || "barracks" in p.name, "${p.name} $d")
        }
    }
}
