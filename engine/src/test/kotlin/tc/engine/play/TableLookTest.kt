package tc.engine.play

import org.junit.jupiter.api.Test
import tc.engine.play.net.BoardDto
import tc.engine.sim.Battlefields
import tc.engine.sim.MapIo
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Setting
import tc.engine.sim.relicPoint
import tc.engine.sim.touched
import kotlin.math.abs
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-29: a table's setting changes what it looks like and nothing the rules read; scatter terrain is decorative and ignored by them (Rulebook p.31). */
class TableLookTest {
    private val layout = Maps.places.first()
    /** SCENARIOS-33: the six real places have a look too. */
    private val restyled = Maps.places.filter { it.id in setOf("crossroads", "villa", "town-square", "factory", "train-station", "canal-docks") }
    private val settings = Setting.entries - Setting.PLAIN
    private fun board(s: Setting) = Maps.board(layout.with(setting = s))

    @Test
    fun aPlainTableHasNoneOfIt() {
        for (l in Maps.all - Battlefields.all - restyled - Battlefields.pilgrimShrine) {
            val b = Maps.board(l); assertEquals(Setting.PLAIN, b.setting, l.id); assertNull(TableLook.of(b), l.id)
            val s = TableGround.of(b); assertTrue(s.fringes.isEmpty() && s.flat.isEmpty() && s.things.isEmpty(), l.id)
        }
    }

    @Test
    fun aSettingChangesNoCell() {
        val plain = Maps.board(layout)
        for (s in settings) {
            val b = board(s)
            for (y in 0 until plain.height) for (x in 0 until plain.width) { val p = Pos(x, y); assertEquals(plain.at(p), b.at(p)); assertEquals(plain.groundAt(p), b.groundAt(p)); assertEquals(plain.obstacleAt(p), b.obstacleAt(p)); assertEquals(plain.lookAt(p), b.lookAt(p)) }
            assertEquals(plain.ladders, b.ladders)
        }
    }

    /** Two seats of one match draw the same table, and a saved map keeps its setting. */
    @Test
    fun theSettingTravelsWithTheTable() {
        for (s in settings) {
            val b = board(s); val back = BoardDto.of(b).board(); assertEquals(s, back.setting)
            assertContentEquals(TableMeshes.build(b).positions, TableMeshes.build(back).positions, "$s: the same table is drawn the same")
            assertEquals(s, MapIo.fromJson(MapIo.toJson(layout.with(setting = s))).setting)
        }
    }

    @Test
    fun eachPlaceHasItsOwnGround() {
        val grounds = settings.map { s -> assertNotNull(TableLook.of(board(s))).a.surface }
        assertEquals(settings.size, grounds.toSet().size)
    }

    /** What lies about keeps clear of the objectives, of ladders and of anything that stands on the table. */
    @Test
    fun nothingStandsAtAnObjectiveOrInAnObstacle() {
        for (l in Maps.places) for (s in settings) {
            val b = Maps.board(l.with(setting = s)); val marks = b.features.mapNotNull { it.objectiveMarker?.flat }
            for (w in TableScatter.of(b).things) for (p in w.cells) {
                assertTrue(b.obstacleAt(p) == 0 && p !in b.ladders, "$s: $p")
                for (m in marks) assertTrue(maxOf(abs(m.x - p.x), abs(m.y - p.y)) > 1, "$s: $p stands at the objective on $m")
            }
        }
        // SCENARIOS-31: nor beside a Reliquary of III on its own table
        val b = Scenario.III.board(); val relics = Scenario.III.rules.relics.map { relicPoint(b, it) }
        for (w in TableScatter.of(b).things) for (p in w.cells) {
            assertTrue(b.obstacleAt(p) == 0 && p !in b.ladders, "$p")
            for (r in relics) assertTrue(touched(r).minOf { maxOf(abs(it.x - p.x), abs(it.y - p.y)) } > 1, "$p stands at the Reliquary on $r")
        }
    }
}
