package tc.engine.sim

import java.io.File
import org.junit.jupiter.api.Tag
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapsTest {
    private fun cells(b: Board) = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }
    private fun ground(b: Board) = cells(b).map { b.groundAt(it) }.toSet()

    /** SCENARIOS-21: all but the places, whose buildings stand once, and Trench Warfare's table, whose sides differ (SCENARIOS-24), as Don't Breathe's do (SCENARIOS-28). */
    @Test fun everyLayoutBuildsAndThoseMadeOfTwinsAreHalfTurnSymmetric() {
        assertEquals((Maps.places + Maps.trenchLine + Maps.gasLine).toSet(), Maps.all.filterNot { it.mirror }.toSet())
        for (l in Maps.all) {
            val b = Maps.board(l)
            if (!l.mirror) continue
            for (p in cells(b)) {
                val q = Pos(b.width - 1 - p.x, b.height - 1 - p.y)
                assertEquals(b.at(p), b.at(q), "${l.id} terrain $p")
                assertEquals(b.groundAt(p), b.groundAt(q), "${l.id} ground $p")
                assertEquals(b.obstacleAt(p), b.obstacleAt(q), "${l.id} obstacle $p")
                assertEquals(b.lookAt(p), b.lookAt(q), "${l.id} look $p")
            }
            assertEquals(b.decks, b.decks.mapKeys { (p, _) -> Pos(b.width - 1 - p.x, b.height - 1 - p.y, 1) }, "${l.id} decks")
        }
    }

    // SCENARIOS-13: the footprint score counts the terrain set on the table, not the zone trenches every book table has
    @Test fun footprintLeavesOutTheZoneTrenches() {
        for (l in Maps.all.filter { l -> Maps.board(l).layoutView().features.any { Maps.isZoneTrench(it) } }) {
            val b = Maps.board(l).layoutView()
            val set = b.features.filterNot { Maps.isZoneTrench(it) }
            val cells = set.filter { it.kind != FeatureKind.SMOKE }.flatMap { it.cells }.map { it.flat }.toSet().size
            val m = MapValidator.validate(l).metrics
            assertEquals(cells * 100.0 / (b.width * b.height), m.footprintPct, 1e-9, l.id)
            assertEquals(set.map { it.kind.name }.toSet(), m.footprintByKind.keys, l.id)
        }
    }

    // SCENARIOS-5, Rulebook p.79, p.93, p.96, p.98: a 36" square with a 6" zone along each side edge and 24" between them
    @Test fun everyMapIsTheBooks36InchSquareWith24InchesBetweenTheZones() {
        // SCENARIOS-26: Dragon Hunt's is 40" with 28" between them (p.86)
        for (l in Maps.all - Maps.scorchedFields - Maps.weepingQuarry - Maps.gasLine) {   // 40": DragonTest, FromBelowTest; 48" with the book's zones: DontBreatheTest
            val b = Maps.board(l)
            // SCENARIOS-14: inside a 2" rim on each side edge, a 2" parapet past each zone (44" board, 36" layout)
            val size = if (l === Maps.armouredTrain) 48 else 36   // SCENARIOS-25, Rulebook p.84: the size is all that differs
            assertEquals(size to size, b.layoutWidth to b.height, l.id)
            assertEquals(Triple(size + 8, 2, 2), Triple(b.width, b.rim, b.parapet), l.id)
            assertEquals(size - 12, b.stripRight - b.stripLeft + 1, l.id)
        }
        for (sc in Scenario.all - Scenario.VI - Scenario.VIII - Scenario.X) { val side = if (sc === Scenario.V) 48 else 36; assertEquals(side to side, sc.board().let { it.layoutWidth to it.height }, "${sc.id} uses another table") }
    }

    // SCENARIOS-5: terrain may stand in a zone (Rulebook p.77), but most of each zone stays clear flat ground for setting up
    @Test fun deploymentZonesKeepRoomToDeploy() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (left in listOf(true, false)) {
                val xs = if (left) b.fieldLeft until b.fieldLeft + b.zoneDepth else (b.fieldRight + 1 - b.zoneDepth)..b.fieldRight
                val zone = xs.flatMap { x -> (0 until b.height).map { Pos(x, it) } }
                // SCENARIOS-11 P2: the zone trench's corridor and bank are set-up ground too
                val clear = zone.count { b.at(it) == Terrain.OPEN && b.heightAt(it) == 0 && b.featureAt(it) == null || Maps.isZoneTrench(b.featureAt(it)) }
                assertTrue(clear * 100 >= zone.size * MapValidator.ZONE_CLEAR_PCT, "${l.id}: $clear of ${zone.size} cells clear in the ${if (left) "left" else "right"} zone")
            }
        }
    }

    /**
     * Every cell a model can stand on without climbing an obstacle can be reached from the edge without a climb (a step of more than 1"). SCENARIOS-7: a
     * ladder (MOVE-5, Rulebook p.19: climbed as Open terrain) is a way up too.
     */
    @Test fun everyWalkableCellIsReachableWithoutClimbing() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            val start = Pos(b.fieldLeft, 0)   // SCENARIOS-11: the battlefield's corner, inside the rim
            val seen = HashSet<Pos>(); val q = ArrayDeque<Pos>(); q += start; seen += start
            while (q.isNotEmpty()) {
                val c = q.removeFirst()
                for (n in b.neighbors(c)) if (b.passable(n) && (Math.abs(b.heightAt(n) - b.heightAt(c)) <= 1 || c in b.ladders || n in b.ladders) && seen.add(n)) q += n
            }
            // SCENARIOS-7: a rock stack is only climbed (Christian, 2026-12-20): a block of raised ground with sheer sides all round and no ladder
            fun climbedOnly(f: TerrainFeature?) = f != null && f.kind == FeatureKind.RAISED_GROUND && f.cells.all { b.groundAt(it) >= 3 && it !in b.ladders }
            val missed = cells(b).filter { b.passable(it) && b.obstacleAt(it) <= 1 && it !in seen && !climbedOnly(b.featureAt(it)) }
            assertTrue(missed.isEmpty(), "${l.id}: unreachable cells without climbing: ${missed.take(8)}")
        }
    }

    /** The second level starts at 3": ground at 1" and 2" only exists as steps (a ramp, a stair, a hill slope, a ladder), never as a flat 2 x 2 area. */
    @Test fun secondLevelStartsAtThreeInches() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (x in 0 until b.width - 1) for (y in 0 until b.height - 1) {
                val h = b.groundAt(Pos(x, y))
                if (h in 1..2) assertTrue(
                    !(b.groundAt(Pos(x + 1, y)) == h && b.groundAt(Pos(x, y + 1)) == h && b.groundAt(Pos(x + 1, y + 1)) == h),
                    "${l.id}: flat ${h}\" ground at $x,$y (levels start at 3\")",
                )
            }
        }
    }

    @Test fun everyMapHasTwoOrThreeRaisedLevelsStartingAtThreeInches() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            assertTrue(l.levels.size in 2..3, "${l.id} declares ${l.levels}")
            assertTrue(l.levels.all { it >= 3 }, "${l.id} has a level below 3\"")
            for (lv in l.levels) assertTrue(cells(b).count { b.groundAt(it) == lv } >= 4, "${l.id}: no ${lv}\" level on the table")
            assertEquals(l.levels.max(), ground(b).max(), "${l.id}: ground rises above its declared levels")
        }
    }

    @Test fun obstaclesHaveTheRightHeights() {
        var cover = 0; var blockers = 0
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (p in cells(b)) when (b.at(p)) {
                Terrain.COVER -> { cover++; assertTrue(b.obstacleAt(p) in 1..2, "${l.id}: cover obstacle at $p is ${b.obstacleAt(p)}\" high") }
                // SCENARIOS-6: only masonry (the walls of ruined buildings) stands 4" high; every other blocker is up to 3"
                Terrain.BLOCKER -> { blockers++; assertTrue(b.obstacleAt(p) in 1..(if (b.lookAt(p) == Look.MASONRY) MAX_BLOCKER_HEIGHT else 3), "${l.id}: sight blocker at $p is ${b.obstacleAt(p)}\" high") }
                else -> assertEquals(0, b.obstacleAt(p), "${l.id}: obstacle on ${b.at(p)} at $p")
            }
        }
        assertTrue(cover > 50 && blockers > 30, "$cover cover cells and $blockers blocker cells")
        // SCENARIOS-7 P3: the collection of pieces keeps every kind of obstacle (the generator draws on it), whichever the tables use
        for (look in listOf(Look.BARREL, Look.CRATES, Look.ROCKS, Look.DEBRIS)) assertTrue(TerrainPieces.all.any { p -> p.cells.values.any { it.look == look && it.t == Terrain.COVER } }, "no $look")
        for (look in listOf(Look.STONE_WALL, Look.PILLAR, Look.CRATE_STACK, Look.WRECK)) assertTrue(TerrainPieces.all.any { p -> p.cells.values.any { it.look == look && it.t == Terrain.BLOCKER } }, "no $look")
    }

    @Test fun coverComesOnlyFromTerrainPieces() {
        // Rulebook p.19: a model is in cover when it touches a terrain piece at least 1/2" high that lies between it and the attacker. On every table
        // the cover cells are the obstacles of a piece (barrels, crates, rocks, debris, hedges, sandbags, walls...): no cover marker on bare ground.
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (p in cells(b)) if (b.at(p) == Terrain.COVER || b.at(p) == Terrain.BLOCKER) {
                assertTrue(b.obstacleAt(p) >= 1, "${l.id}: cover at $p has no height")
                assertTrue(b.lookAt(p) != Look.NONE, "${l.id}: cover at $p is a bare marker")
                val f = b.featureAt(p)
                assertTrue(f != null && p in f.cells, "${l.id}: cover at $p belongs to no piece")
            }
            assertTrue(MapValidator.validate(l).checks.first { it.id == "cover-from-pieces" }.passed, l.id)
        }
        // the old cell-only tables carry 1" crates now
        for (b in listOf(Board.skirmish(), Board.fields(), Board.fields(25, 15, trenches = true, dense = true)))
            for (p in cells(b)) if (b.at(p) == Terrain.COVER) { assertEquals(1, b.obstacleAt(p), "$p"); assertEquals(Look.CRATES, b.lookAt(p)) }
    }

    @Test fun linesOfCoverOnTheTablesFaceTheDeploymentZones() {
        // matches are played from the left and right edges: sandbags, hedges and wall fragments run north-south
        for (l in Maps.all) {
            val b = Maps.board(l)
            val ls = b.features.filter { MapValidator.isLine(b, it) }
            for (f in ls) {
                assertEquals(1, f.cells.map { it.x }.toSet().size, "${l.id}: ${f.name} (${f.id}) runs east-west")
                for (c in f.cells) assertTrue(b.runsNorthSouth(c), "${l.id}: ${f.name} cell $c is drawn east-west")
            }
            assertTrue(MapValidator.validate(l).checks.first { it.id == "lines-face-zones" }.passed, l.id)
        }
        // the gun pit opens west, towards its own zone, and its long wall of sandbags faces east (SCENARIOS-7 P3: on a bare table, the tables that
        // used it are gone)
        val b = Maps.board(MapLayout("pit", "pit", 36, 36, listOf(Placement(TerrainPieces.gunPit(), 10, 10))))
        val pit = b.features.first { it.name == "Gun pit" && it.cells.all { c -> c.x < b.width / 2 } }
        val east = pit.cells.maxOf { it.x }
        assertEquals(5, pit.cells.count { it.x == east })
        val top = pit.cells.minOf { it.y }
        assertTrue(pit.cells.filter { it.x == east && it.y in top + 1..top + 3 }.all { b.runsNorthSouth(it) }, "the east wall is drawn north-south (its corners join the side walls)")
    }

    @Test fun aLineIsDrawnTheWayItsFootprintRuns() {
        // the picture of each cell turns with the line, and the cells that give cover are exactly the piece's cells
        fun board(piece: Piece) = Maps.board(MapLayout("t", "t", 43, 37, listOf(Placement(piece, 10, 10)))).layoutView()
        val ns = board(TerrainPieces.sandbagsV(4))
        assertEquals((10..13).map { Pos(10, it) }.toSet(), ns.features.first { it.name == "Sandbags" }.cells.filter { it.x < 21 }.toSet())
        assertTrue((10..13).all { ns.runsNorthSouth(Pos(10, it)) && ns.at(Pos(10, it)) == Terrain.COVER })
        val ew = board(TerrainPieces.sandbags(4))
        assertTrue((10..13).none { ew.runsNorthSouth(Pos(it, 10)) })
        // a lone cell between two gaps follows its piece
        val gappy = board(TerrainPieces.ruinWallV(5, gaps = setOf(1, 3)))
        assertTrue(gappy.runsNorthSouth(Pos(10, 12)))
        assertFalse(gappy.runsNorthSouth(Pos(11, 12)), "bare ground is not part of a line")
        // a model touching the west face of a north-south line is in cover from a shooter to the east, not from one beside it on the north
        assertTrue(ns.targetInCover(Pos(18, 11), Pos(9, 11)))
        assertFalse(ns.targetInCover(Pos(9, 4), Pos(9, 11)))
    }

    @Test fun thinPiecesComeInVariedShapes() {
        // SCENARIOS-3; Rulebook p.19: the players decide which surfaces can be stood on
        fun board(piece: Piece) = Maps.board(MapLayout("t", "t", 43, 37, listOf(Placement(piece, 10, 10)))).layoutView()
        fun heights(b: Board, n: Int) = (0 until n).map { b.obstacleAt(Pos(10, 10 + it)) }
        assertEquals(listOf(3, 0, 3, 3, 2, 1), heights(board(TerrainPieces.brokenWallV(6)), 6))
        assertEquals(listOf(3, 0, 3, 0, 1), heights(board(TerrainPieces.columnRowV(3)), 5))
        val ledge = board(TerrainPieces.ledgeWallV(5))
        assertEquals(listOf(3, 3, 3, 2, 2), heights(ledge, 5))
        assertEquals(listOf(false, false, false, true, true), (10..14).map { ledge.standableAt(Pos(10, it)) })
        for (mm in listOf(25, 32)) assertTrue(ledge.clearanceFor(mm).stopsIn(Pos(10, 14)), "a ${mm}mm base stands on the ledge")
        assertFalse(ledge.clearanceFor(25).stopsIn(Pos(10, 11)), "nobody stands on the wall")
        val l = board(TerrainPieces.wallL(4, 3))
        assertEquals(setOf(Pos(12, 10), Pos(12, 11), Pos(12, 12), Pos(12, 13), Pos(11, 13), Pos(10, 13)), l.features.first().cells)
        assertTrue(l.runsNorthSouth(Pos(12, 11)) && !l.runsNorthSouth(Pos(10, 13)))
        for (p in listOf(TerrainPieces.barricadeV(), TerrainPieces.fenceV(), TerrainPieces.brokenWallV(6), TerrainPieces.ledgeWallV(5))) {
            val b = board(p); val f = b.features.first()
            assertTrue(MapValidator.isLine(b, f) && f.cells.all { b.runsNorthSouth(it) }, p.name)
        }
    }

    @Test fun impassableGroundAndAllTheTerrainKindsAreInTheCollection() {
        val kinds = HashSet<Terrain>()
        for (l in Maps.all) { val b = Maps.board(l); for (p in cells(b)) kinds += b.at(p) }
        assertEquals(Terrain.values().toSet(), kinds)
        assertTrue(TerrainPieces.all.size >= 25)
        assertTrue(TerrainPieces.all.all { it.cells.isNotEmpty() })
    }

    private fun strip(obstacle: Terrain, ob: Int, shooterGround: Int = 0): Board {
        val n = 15 * 3
        val t = MutableList(n) { Terrain.OPEN }; val o = MutableList(n) { 0 }; val g = MutableList(n) { 0 }
        t[1 * 15 + 7] = obstacle; o[1 * 15 + 7] = ob
        for (x in 0..3) g[1 * 15 + x] = shooterGround
        return Board(15, 3, t, g, emptyList(), o)
    }

    @Test fun coverObstaclesGiveCoverButNeverBlockSight() {
        for (ob in 1..2) {
            val b = strip(Terrain.COVER, ob)
            assertTrue(b.hasLos(Pos(2, 1), Pos(12, 1)), "a ${ob}\" cover obstacle blocks sight")
            assertTrue(b.targetInCover(Pos(2, 1), Pos(8, 1)), "no cover from a ${ob}\" obstacle")
            assertFalse(b.targetInCover(Pos(2, 1), Pos(12, 1)), "an obstacle 5\" in front of the target is not in contact with it")
        }
    }

    @Test fun sightBlockersGiveCoverAndHideModelsOnTheGroundButNotOnesAbove() {
        val b = strip(Terrain.BLOCKER, 3)
        assertTrue(!b.hasLos(Pos(2, 1), Pos(12, 1)), "a 3\" blocker does not block sight")
        assertTrue(b.targetInCover(Pos(2, 1), Pos(8, 1)))
        assertTrue(b.hasLos(Pos(2, 1), Pos(6, 1)) && b.hasLos(Pos(8, 1), Pos(12, 1)), "sight up to the blocker is clear")
        // a model standing 3" up sees over it
        val up = strip(Terrain.BLOCKER, 3, shooterGround = 3)
        assertTrue(up.hasLos(Pos(2, 1), Pos(12, 1)), "from a 3\" platform the shooter should see over a 3\" blocker")
    }

    @Test fun obstaclesAreClimbedLikeAnyOtherStep() {
        val b = strip(Terrain.BLOCKER, 3)
        assertEquals(3, b.heightAt(Pos(7, 1)) - b.heightAt(Pos(6, 1)))
        assertTrue(b.hasDrops, "a 3\" blocker makes Diving Charges possible")
    }

    @Test fun obstacleLimitsAreEnforced() {
        val t = List(4) { Terrain.COVER }
        kotlin.test.assertFailsWith<IllegalArgumentException> { Board(2, 2, t, null, emptyList(), listOf(3, 0, 0, 0)) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { Board(2, 2, List(4) { Terrain.BLOCKER }, null, emptyList(), listOf(MAX_BLOCKER_HEIGHT + 1, 1, 1, 1)) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { Board(2, 2, List(4) { Terrain.OPEN }, null, emptyList(), listOf(1, 0, 0, 0)) }
    }

    @Test fun aTallHillBlocksSightAndAModelOnTopSeesOver() {
        val cells = List(25 * 5) { Terrain.OPEN }
        val ht = MutableList(25 * 5) { 0 }
        for (x in 8..16) for (y in 0 until 5) ht[y * 25 + x] = minOf(5, minOf(x - 7, 17 - x))
        val b = Board(25, 5, cells, ht)
        assertTrue(!b.hasLos(Pos(2, 2), Pos(22, 2)), "a 5 inch hill hides the far side")
        assertTrue(b.hasLos(Pos(12, 2), Pos(22, 2)), "from the crest the plain is visible")
        assertTrue(b.hasLos(Pos(2, 2), Pos(7, 2)), "flat ground in front is visible")
    }

    @Test fun piecesAreWithinTheRulebookLimits() {
        for (p in TerrainPieces.all) {
            for ((pos, c) in p.cells) {
                if (c.t == Terrain.COVER) assertTrue(c.ob <= 2, "${p.name} $pos")
                if (c.t == Terrain.BLOCKER) assertTrue(c.ob in 1..(if (c.look == Look.MASONRY) MAX_BLOCKER_HEIGHT else 3), "${p.name} $pos")
            }
            if (p.name.contains("hill", true)) assertTrue(maxOf(p.w, p.h) <= 12, "hills are 12\" across at most: ${p.name}")
        }
    }

    /** Writes every map as text to /tmp/maps for a look (not an assertion). */
    @Test fun dumpMaps() {
        val dir = File("/tmp/maps"); dir.mkdirs()
        for (l in Maps.all) {
            val b = Maps.board(l)
            File(dir, "${l.id}.txt").writeText((0 until b.height).joinToString("\n") { y ->
                (0 until b.width).joinToString("") { x ->
                    val p = Pos(x, y)
                    when (b.at(p)) {
                        Terrain.OPEN -> if (b.groundAt(p) > 0) (if (b.groundAt(p) < 10) '0' + b.groundAt(p) else 'a' + (b.groundAt(p) - 10)).toString() else "."
                        Terrain.COVER -> "+"; Terrain.BLOCKER -> "B"; Terrain.WALL -> "#"; Terrain.DIFFICULT -> "~"; Terrain.DANGEROUS -> "^"; Terrain.TRENCH -> "="
                    }
                }
            })
        }
    }
}

class MapPickerTest {
    @Test fun everyScenarioHasItsOwnMapAndCanBePlayedOnOthers() {
        for (sc in Scenario.all) {
            val own = Maps.byId(sc.mapId!!)!!
            assertEquals(null, sc.misfit(own), "${sc.id} does not fit its own map")
            for (l in Maps.all) {
                val moved = sc.withMap(l)
                assertEquals(l.id, moved.mapId)
                assertEquals(sc.id, moved.id)
                assertEquals(if (sc.objectives.isEmpty()) sc.objectives else Maps.objectivesOf(l).ifEmpty { sc.pointObjectives }, moved.objectives)
                assertEquals(Maps.board(l).width, moved.board().width)
            }
        }
    }

    @Test fun scenarioIWithObjectivesOnlyFitsTablesWhereTheyAreClear() {
        // the tables built for it carry their five objective pieces, the High Ground's five too; a table with bare points fits only where they are clear
        assertEquals(setOf("town-square", "factory", "train-station", "canal-docks", "command-post", "old-front-line", "tank-graveyard", "mine-crater", "trench-line", "derailed-train", "scorched-fields", "weeping-quarry", "gas-line"), Maps.all.filter { Scenario.I.misfit(it) != null }.map { it.id }.toSet(), "SCENARIOS-21: the places with no markers; SCENARIOS-24: the table of Trench Warfare")
        assertTrue(Scenario.I.misfit(TestTables.brokenManors) != null, "SCENARIOS-22: the table of Hunt for Heroes has four objectives")
        val wire = MapLayout("wired", "Wired", 36, 36, listOf(Placement(TerrainPieces.redoubt(6), 15, 15, central = true)))
        assertTrue(Scenario.I.misfit(wire) != null, "a redoubt stands on the middle objective")
        assertEquals(null, Scenario.I.misfit(MapLayout("bare", "Bare", 36, 36, emptyList())))
        for (sc in listOf(Scenario.IX, Scenario.XII, Scenario.SKIRMISH)) assertTrue((Maps.all - Maps.armouredTrain - Maps.scorchedFields - Maps.weepingQuarry - Maps.gasLine).all { sc.misfit(it) == null })   // SCENARIOS-25: 48", SCENARIOS-26: 40"
    }

    @Test fun everyTableHasASceneAndALogicAndIsBuiltForAMode() {
        for (l in Maps.all) {
            assertTrue(l.scene.length >= 40, "${l.id} has no scene")
            assertTrue(l.logic.length >= 120, "${l.id} does not explain its layout")
            assertTrue(l.madeFor.isNotEmpty() && l.madeFor.all { id -> (Scenario.all + Scenario.V).any { it.id == id } }, "${l.id} is built for ${l.madeFor}")
        }
        assertEquals(Maps.all.size, Maps.all.map { it.id }.toSet().size)
        assertEquals(Maps.all.size, Maps.all.map { it.name }.toSet().size)
    }

    @Test fun everyModeHasSeveralTablesBuiltForIt() {
        for (sc in Scenario.all) {
            val own = Maps.madeFor(sc.id)
            // SCENARIOS-22, SCENARIOS-29: II and XI have one table each with their mandatory pieces, the Command Post and the Broken Fort
            // SCENARIOS-21: the Burnt Convoy is the only table of III (No Man's Land, p.81), whose halves match
            assertTrue(own.size >= if (Maps.byId(sc.mapId!!) in Maps.scenarioTables || sc == Scenario.II || sc == Scenario.III || sc == Scenario.XI) 1 else 2, "${sc.id} has ${own.size} tables built for it")
            assertTrue(own.any { it.id == sc.mapId }, "${sc.id}'s default table is not built for it")
            for (l in own) assertEquals(null, sc.misfit(l), "${sc.id} does not fit ${l.id}, which is built for it")
        }
        assertTrue(Maps.madeFor("I").size >= 2, "Claim No Man's Land needs more than one table")
    }

    @Test fun fieldsOfGloryTablesCanScoreTheTrenchRaid() {
        for (l in Maps.madeFor("IX")) {
            assertEquals(null, Scenario.IX.advice(l), l.id)
            val b = Maps.board(l)
            val left = b.trenchSections.count { s -> s.size >= 6 && s.all { it.x - (b.fieldLeft + b.zoneDepth - 1) <= 8 } }
            val right = b.trenchSections.count { s -> s.size >= 6 && s.all { (b.fieldRight + 1 - b.zoneDepth) - it.x <= 8 } }
            assertTrue(left >= 2 && right >= 2, "${l.id}: $left raidable sections at the left edge, $right at the right")
        }
        // SCENARIOS-12: every book table has its zone trenches, so the deed can be scored on any of them; Trench Warfare's has none on the attacker's side (Rulebook p.82), and the setup says so
        for (l in Maps.all - Maps.trenchLine - Maps.scorchedFields - Maps.gasLine) assertEquals(null, Scenario.IX.advice(l), l.id)
        assertEquals(null, Scenario.XII.advice(Places.factory))
    }

    @Test fun claimNoMansLandTablesKeepTheObjectivesClearAndGiveEachObjectiveCover() {
        val b0 = { l: MapLayout -> Maps.board(l) }
        for (l in Maps.madeFor("I")) {
            val b = b0(l)
            for (o in Scenario.I.objectives) {
                // cover or a sight blocker within 6" of every objective, so the holder is not standing on a billiard table
                var near = 0
                for (dx in -6..6) for (dy in -6..6) { val c = Pos(o.x + dx, o.y + dy); if (b.inBounds(c) && b.at(c).let { it == Terrain.COVER || it == Terrain.BLOCKER || it == Terrain.WALL }) near++ }
                assertTrue(near >= 3, "${l.id}: objective at $o has $near cover cells within 6\"")
            }
        }
    }

    /** Quick sample (TEST-4): every map once, with its first fitting scenario. The full map x scenario set is the slow test below. */
    @Test fun aGameCanBePlayedOnEveryFittingMap() = playOnMaps(firstScenarioOnly = true)

    @Tag("slow")
    @Test fun aGameCanBePlayedOnEveryFittingMapAndScenario() = playOnMaps(firstScenarioOnly = false)

    private fun playOnMaps(firstScenarioOnly: Boolean) {
        val data = tc.engine.data.GameData.loadBundled()
        val cache = tc.engine.sim.OddsCache(data)
        val a = Warband("a", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
        val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "lion-of-jabir"))
        for (l in Maps.all) for (sc in Scenario.all.filter { it.misfit(l) == null }.let { if (firstScenarioOnly) it.take(1) else it }) {
            val rng = SeededRng(l.id.hashCode().toLong() + sc.id.hashCode())
            val g = Simulator.newGame(data, cache, a, b, true, rng, scenario = sc.withMap(l))
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
        }
    }
}
