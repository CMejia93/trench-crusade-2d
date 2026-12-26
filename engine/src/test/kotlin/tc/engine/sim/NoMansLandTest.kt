package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NoMansLandTest {
    private val b = Scenario.I.boardFactory()

    @Test fun hasMoreTerrainThanTheDefaultTable() {
        fun busy(x: Board) = (0 until x.width).sumOf { cx -> (0 until x.height).count { cy -> x.at(Pos(cx, cy)) != Terrain.OPEN || x.heightAt(Pos(cx, cy)) > 0 } }
        assertTrue(busy(b) > busy(Board.fields(25, 15)) + 20)
    }

    /** The random No Man's Land tables; the Crossroads' buildings stand once (SCENARIOS-21). */
    @Test fun mirrorSymmetric() { for (l in Maps.generated) Maps.board(l).let { b ->
        for (x in 0 until b.width) for (y in 0 until b.height) {
            assertEquals(b.at(Pos(x, y)), b.at(Pos(b.width - 1 - x, b.height - 1 - y)))
            assertEquals(b.heightAt(Pos(x, y)), b.heightAt(Pos(b.width - 1 - x, b.height - 1 - y)))
        }
    } }

    @Test fun objectivesAreStandable() {
        for (o in Scenario.I.objectives) {
            // the marker stands on bare floor of its objective piece (SCENARIOS-7: on a redoubt that floor is raised)
            assertEquals(Terrain.OPEN, b.at(o)); assertEquals(0, b.obstacleAt(o), "an obstacle on the objective at $o"); assertEquals(b.groundAt(o), b.heightAt(o))
            assertTrue(b.objectiveFeatures.any { it.objectiveMarker == o }, "$o is not the marker of an objective piece")
        }
        // a table with bare objective points (one loaded from a file) takes the book's markers (Rulebook p.79) and keeps their 3x3 clear area
        val legacy = Scenario.I.withMap(MapLayout("bare", "Bare", 36, 36, emptyList())); val lb = legacy.board()
        assertEquals(Maps.noMansLandObjectives, legacy.objectives)
        for (o in legacy.objectives) for (dx in -1..1) for (dy in -1..1) {
            val c = Pos(o.x + dx, o.y + dy)
            assertNotEquals(Terrain.WALL, lb.at(c)); assertEquals(0, lb.obstacleAt(c), "an obstacle on the objective at $c"); assertEquals(0, lb.heightAt(c))
        }
    }

    @Test fun everyOpenCellIsConnected() {
        val start = Pos(b.fieldLeft, 0)   // SCENARIOS-11: inside the rim
        val seen = HashSet<Pos>(); val q = ArrayDeque<Pos>(); q += start; seen += start
        while (q.isNotEmpty()) for (n in b.neighbors(q.removeFirst())) if (b.passable(n) && seen.add(n)) q += n
        val open = (0 until b.width).sumOf { x -> (0 until b.height).count { y -> b.passable(Pos(x, y)) } } + b.decks.keys.count { b.passable(it) }   // MOVE-17: the decks too
        assertEquals(open, seen.size)
    }
}
