package tc.engine.play

import org.junit.jupiter.api.Test
import tc.engine.play.net.BoardDto
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Placement
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Setting
import tc.engine.sim.TerrainPieces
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
    private val settings = Setting.entries - Setting.PLAIN
    private fun board(s: Setting) = Maps.board(layout.with(setting = s))

    @Test
    fun aPlainTableHasNoneOfIt() {
        for (l in Maps.all) {
            val b = Maps.board(l.with(setting = Setting.PLAIN)); assertEquals(Setting.PLAIN, b.setting, l.id); assertNull(TableLook.of(b), l.id)
            val s = TableGround.of(b); assertTrue(s.fringes.isEmpty() && s.flat.isEmpty() && s.things.isEmpty(), l.id)
        }
    }

    /** SCENARIOS-34: every table of the collection is some place, the five generated ones five different ones, and none of it is anything the rules read. */
    @Test
    fun everyTableIsAPlaceOfItsOwn() {
        assertEquals(emptyList(), Maps.all.filter { it.setting == Setting.PLAIN }.map { it.id })
        assertEquals(5, Maps.generated.map { it.setting }.toSet().size)
        for (p in Maps.generatedPresets) assertEquals(p.setting, Maps.byId(p.id)!!.setting, p.id)
        for (l in Maps.all) assertEquals(BoardDto.of(Maps.board(l.with(setting = Setting.PLAIN))), BoardDto.of(Maps.board(l)).copy(setting = Setting.PLAIN), l.id)
    }

    /** SCENARIOS-34 (Christian, 2026-12-26: "the ruined corners look all the same"): a corner ruin nobody dressed is another kind of house than the hall beside it. */
    @Test
    fun aCornerRuinIsNotBuiltLikeTheHall() {
        val l = MapLayout("two-ruins", "Two ruins", 36, 36, listOf(Placement(TerrainPieces.objectiveRuin(8, 6), 8, 4, id = "hall"), Placement(TerrainPieces.cornerRuin(), 9, 14, id = "corner")))
        for (s in listOf(Setting.FOREST, Setting.FARMYARD, Setting.WET_MUD, Setting.STONE_DUST, Setting.CLAY, Setting.CHALK)) {
            val b = Maps.board(l.with(setting = s))
            fun walls(id: String) = b.features.first { it.id == id }.cells.filter { it.up == 0 }.mapNotNull { TableGround.wall(b, it)?.first }.toSet()
            assertEquals(1, walls("hall-a").size, "$s"); assertEquals(1, walls("corner-a").size, "$s")
            assertTrue(walls("hall-a") != walls("corner-a"), "$s: ${walls("hall-a")}")
        }
    }

    /** Rulebook p.82: no terrain in the attacker's zone; so nothing that could be taken for it stands in a zone, or behind one, that has no trench. */
    @Test
    fun nothingStandsInABareZone() {
        for (l in listOf(Maps.trenchLine, Maps.gasLine, Maps.scorchedFields)) {
            val b = Maps.board(l); val s = TableScatter.of(b); val dug = b.features.filter(Maps::isZoneTrench).flatMap { f -> f.cells.map { it.x } }.toSet()
            fun bare(x: Int) = x !in dug && (x < b.fieldLeft + b.zoneOn(true) || x > b.fieldRight - b.zoneOn(false) && (x <= b.fieldRight || dug.isEmpty()))
            assertTrue((0 until b.fieldLeft + b.zoneOn(true)).all(::bare), l.id)
            for (w in s.things) for (p in w.cells) assertTrue(!bare(p.x), "${l.id}: something stands at $p")
            for (i in s.sides) assertTrue(!bare(minOf(i.x0, i.x1).toInt()), "${l.id}: something stands at ${i.x0}, ${i.z0}")
            assertTrue(s.flat.any { bare(it.x.toInt()) }, "${l.id}: its bare zone has its litter"); assertTrue(s.placed.map { it.first }.toSet().size >= 8, l.id)
        }
    }

    /** SCENARIOS-34: by V's line lie sleepers, trunks and levers, and in all no more than a few things over what a 36" table has: with more it was slower to open. */
    @Test
    fun theTrainHasWhatLiesByALine() {
        fun lying(l: MapLayout) = TableScatter.of(Maps.board(l)).placed.size
        assertTrue(lying(Maps.armouredTrain) <= Maps.generated.maxOf { lying(it) } + 8, "${lying(Maps.armouredTrain)} against ${Maps.generated.map { lying(it) }}")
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

    /** SCENARIOS-34: Difficult ground one square wide is not closed by the ground that spills over it from all four sides, and it is darker than what lies round it. */
    @Test fun `a shell hole one square wide stays a hole`() {
        val b = Maps.board(Maps.generated.first { it.id == "four-towers" }); val holes = TableLook.fringes(b).filter { TableMeshes.groundCloth(b, it.on).first == Surface.MUD }
        val lone = holes.filter { TableLook.lone(b, it.on) }
        assertEquals(8, lone.map { it.on }.toSet().size, "two shell holes of four squares that touch at their corners only")
        assertTrue(lone.all { it.deep <= 0.3 }, "a spill from each side leaves more than half an inch of a lone square")
    }
}
