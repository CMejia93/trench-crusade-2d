package tc.engine.play

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import tc.engine.sim.Board
import tc.engine.sim.Deck
import tc.engine.sim.Look
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Terrain

/** APP-205: the levels the 2D map numbers, and where the numbers go. */
class LevelLabelsTest {
    /** A 16 x 8 table: a 3" platform (2..5, 1..4), a 1" step beside it (6, 1..4), a trench dug to -3" (9..10, 0..7) and, apart from the first, another 3" platform (13..14, 2..3). */
    private val w = 16
    private val high = 8
    private fun ground(x: Int, y: Int) = when { x in 2..5 && y in 1..4 -> 3; x == 6 && y in 1..4 -> 1; x in 9..10 -> -3; x in 13..14 && y in 2..3 -> 3; else -> 0 }
    private fun board(
        obstacles: Map<Pos, Triple<Terrain, Int, Look>> = emptyMap(), walls: Set<Pos> = emptySet(), decks: Map<Pos, Deck> = emptyMap(), rim: Int = 0,
        heights: (Int, Int) -> Int = ::ground,
    ): Board {
        val cells = (0 until w * high).map { Pos(it % w, it / w) }
        return Board(w, high, cells.map { if (it in walls) Terrain.WALL else obstacles[it]?.first ?: if (heights(it.x, it.y) < 0) Terrain.TRENCH else Terrain.OPEN }, cells.map { heights(it.x, it.y) },
            obstacles = cells.map { obstacles[it]?.second ?: 0 }, looks = cells.map { obstacles[it]?.third ?: Look.NONE }, decks = decks, rim = rim)
    }
    private fun List<Level>.at(p: Pos) = single { p in it.cells }

    @Test fun eachGroupOfCellsAtOneHeightIsALevel() {
        val l = LevelLabels.levels(board(), 1)
        assertEquals(listOf(-3, 1, 3, 3), l.map { it.h }.sorted(), "two platforms that do not touch are two; the table itself is none")
        assertEquals(16, l.at(Pos(3, 2)).cells.size); assertEquals(4, l.at(Pos(6, 2)).cells.size); assertEquals(4, l.at(Pos(13, 2)).cells.size)
        assertEquals(-3, l.at(Pos(9, 0)).h)
        assertTrue(l.at(Pos(3, 2)).anchors.first().let { it.x in 3..4 && it.y in 2..3 }, "in the middle of the platform")
    }

    @Test fun corneredCellsAreNotJoined() {
        val l = LevelLabels.levels(board { x, y -> if ((x == 2 && y == 2) || (x == 3 && y == 3)) 3 else 0 }, 1)
        assertEquals(listOf(1, 1), l.map { it.cells.size })
    }

    /** A crate stack is stood on: the number is the ground and the stack together. Sandbags, a barrel and a wall are not, so they have none. */
    @Test fun whatIsStoodOnCountsAndWhatIsNotHasNoNumber() {
        val l = LevelLabels.levels(board(mapOf(
            Pos(3, 2) to Triple(Terrain.BLOCKER, 3, Look.CRATE_STACK), Pos(2, 1) to Triple(Terrain.COVER, 1, Look.SANDBAGS),
            Pos(0, 0) to Triple(Terrain.COVER, 2, Look.BARREL), Pos(1, 6) to Triple(Terrain.COVER, 1, Look.ROCKS)), walls = setOf(Pos(4, 2))), 1)
        assertEquals(6, l.at(Pos(3, 2)).h)
        assertEquals(1, l.at(Pos(1, 6)).h)
        for (p in listOf(Pos(2, 1), Pos(4, 2), Pos(0, 0), Pos(7, 7))) assertTrue(l.none { p in it.cells }, "$p")
    }

    @Test fun aDeckAndTheGroundUnderItEachOnTheirOwnLevel() {
        val decks = (8..11).flatMap { x -> (3..4).map { Pos(x, it, 1) to Deck(4) } }.toMap()
        val up = LevelLabels.levels(board(decks = decks), 1); val low = LevelLabels.levels(board(decks = decks), 0)
        assertEquals(4, up.at(Pos(9, 3, 1)).h); assertEquals(8, up.at(Pos(9, 3, 1)).cells.size)
        assertEquals(2, up.count { it.h == -3 }, "the deck covers the middle of the trench")
        assertEquals(1, low.count { it.h == -3 }); assertTrue(low.none { it.h == 4 })
        assertEquals(-3, low.at(Pos(9, 3)).h)
    }

    @Test fun theRimIsNoLevel() = assertTrue(LevelLabels.levels(board(rim = 1) { x, _ -> if (x == 0 || x == w - 1) 2 else 0 }, 1).isEmpty())

    private val tagW = { h: Int -> 14f + 14f * "$h\"".length }   // about 11 sp at 2.6 pixels to a dp
    private val tagH = 37f
    private fun place(l: List<Level>, cell: Float, taken: List<BaseSpot> = emptyList()) = LevelLabels.place(l, cell, tagW, tagH, 48 * 2.6f, taken)

    @Test fun aNumberMovesFromUnderABase() {
        val l = LevelLabels.levels(board(), 1).filter { it.h == 3 && it.cells.size == 16 }
        val was = place(l, 60f).single().cell
        val now = place(l, 60f, listOf(BaseSpot(was.x + 0.5f, was.y + 0.5f, 0.5f))).single().cell
        assertTrue(now != was && now in l.single().cells, "$was to $now")
        assertTrue(place(l, 60f, listOf(BaseSpot(4f, 3f, 5f))).isEmpty(), "no free cell")
    }

    /** One long level repeats its number, never twice within the gap. */
    @Test fun aLongTrenchRepeatsItsNumberWhenZoomedIn() {
        val l = LevelLabels.levels(board { _, y -> if (y == 3) -3 else 0 }, 1)
        assertEquals(3, l.single().anchors.size)
        assertEquals(3, place(l, 60f).size)
        val x = place(l, 24f).map { (it.cell.x + 0.5f) * 24f }.sorted()
        assertTrue(x.zipWithNext().all { (a, b) -> b - a >= 48 * 2.6f }, "$x")
    }

    @Test fun everyTableHasItsLevelsNumbered() {
        val missed = ArrayList<String>()
        for (m in Maps.all) {
            val b = Maps.board(m)
            for (level in if (b.decks.isEmpty()) listOf(1) else listOf(0, 1)) {
                val levels = LevelLabels.levels(b, level)
                assertTrue(levels.isNotEmpty(), m.id)
                for (l in levels) {
                    assertTrue(l.anchors.all { it in l.cells } && l.anchors.distinct().size == l.anchors.size, "${m.id}: ${l.anchors}")
                    assertTrue(l.cells.all { b.heightAt(it) == l.h && l.h != 0 }, m.id)
                }
                for (cell in listOf(24f, 60f)) {
                    val tags = place(levels, cell)
                    for ((i, t) in tags.withIndex()) for (u in tags.drop(i + 1)) assertTrue(
                        abs(t.cell.x - u.cell.x) * cell >= (tagW(t.h) + tagW(u.h)) / 2 || abs(t.cell.y - u.cell.y) * cell >= tagH, "${m.id} at $cell: $t meets $u")
                    for (l in levels) if ((cell == 60f || l.cells.size >= 6) && tags.none { it.cell in l.cells }) missed += "${m.id} level $level at $cell: ${l.h}\" of ${l.cells.size} cells at ${l.anchors.first()}"
                }
            }
        }
        assertEquals(emptyList(), missed)
    }
}
