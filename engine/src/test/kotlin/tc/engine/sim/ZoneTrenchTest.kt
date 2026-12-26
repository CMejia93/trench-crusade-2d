package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SCENARIOS-5 P3: each 6" Deployment Zone is dug as a trench along its front (Rulebook p.31 Trench Lines, p.77 every model can leave its zone).
 * Christian (2026-12-21): the trench is dug only where the zone is free of pieces, so on today's tables it runs in stretches; SCENARIOS-7's tables
 * leave the zones free for it. SCENARIOS-12 (Christian, 2026-12-21): the whole 6" zone is the corridor, a parapet stands between it and No Man's
 * Land, and small scatter (crates, barrels, a sandbag stub) may stand in the corridor without breaking it. SCENARIOS-14 (Christian, 2026-12-22): the walls
 * are straight and 2"-4" thick, a sandbag nest stands on a section of 3" or more, and 2" of ground stays clear between a trench and other terrain.
 */
class ZoneTrenchTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val bare = MapLayout("bare-36", "Bare 36", 36, 36, emptyList())

    @Test fun `p31 the piece is a corridor as deep as the zone and the parapet a 3 inch bank that slopes at each end`() {
        // SCENARIOS-12 P1 (Christian, 2026-12-21): the whole 6" zone is the corridor, at table level; the parapet is a bank of its own
        val p = TerrainPieces.zoneTrench(10)
        assertEquals(6 to 10, p.w to p.h)
        for (y in 0 until 10) for (x in 0 until 6) assertEquals(Cell(Terrain.TRENCH), p.cells[Pos(x, y)], "$x,$y")
        assertEquals(FeatureKind.TRENCH_CORRIDOR, p.featureKind)
        val bank = TerrainPieces.zoneParapet(10)
        assertEquals(2 to 10, bank.w to bank.h)
        // SCENARIOS-14: a plain rectangle at every thickness, so both long faces are straight
        for (thick in 2..4) for (len in listOf(9, 12)) TerrainPieces.zoneParapet(len, thick).let { w -> assertEquals(thick * len, w.cells.size)
            for (y in 0 until len) assertEquals(1, (0 until thick).map { w.cells[Pos(it, y)]!!.h }.toSet().size, "one height across the wall at $y") }
        assertEquals(listOf(1, 2, 3, 3, 3, 3, 3, 3, 2, 1), (0 until 10).map { bank.cells[Pos(0, it)]!!.h })
        assertEquals(FeatureKind.RAISED_GROUND, bank.featureKind)
    }

    @Test fun `p77 a free zone holds the trench its whole length with two level gaps to walk out`() {
        val b = Maps.board(bare)
        assertEquals(44, b.width)
        val runs = b.features.filter { Maps.isZoneTrench(it) && it.id.endsWith("-a") }.map { f -> f.cells.minOf { it.y }..f.cells.maxOf { it.y } }
        assertEquals(listOf(0..8, 12..23, 27..35), runs.sortedBy { it.first })
        val gaps = Maps.zoneTrenchGaps(36)
        for (y in gaps) for (x in 2..11) assertTrue(b.at(Pos(x, y)) == Terrain.OPEN && b.heightAt(Pos(x, y)) == 0, "gap $x,$y")
        // SCENARIOS-11: the rim runs through the gaps too
        for (y in 0 until 36) assertTrue(listOf(0, 1, 42, 43).all { b.isRim(Pos(it, y)) })
        for (f in b.features.filter { Maps.isZoneTrench(it) }) {
            assertTrue(f.cells.all { it.x in 2..7 || it.x in 36..41 }, "${f.id} leaves its zone")
            // SCENARIOS-12: every cell of the zone on a trench row is the corridor's floor, at table level
            assertTrue(f.cells.all { b.at(it) == Terrain.TRENCH && b.heightAt(it) == 0 }, f.id)
            assertEquals(6 * f.cells.map { it.y }.toSet().size, f.cells.size, f.id)
            assertTrue(f.fixed, "${f.id} is dug in, not placed")
        }
        // the parapet: columns 8-9 and 34-35, 3" on trench rows, sloping 2" and 1" toward each gap and table end, level ground on the gap rows
        for (y in 0 until 36) {
            val run = runs.firstOrNull { y in it }
            val h = if (run == null) 0 else minOf(3, y - run.first + 1, run.last - y + 1)
            for (x in 8..9) {
                assertEquals(h, b.groundAt(Pos(x, y)), "parapet $x,$y")
                assertEquals(h, b.groundAt(Pos(43 - x, 35 - y)), "parapet ${43 - x},${35 - y}")
                assertTrue(b.isParapet(Pos(x, y)) && b.isParapet(Pos(43 - x, y)))
                assertEquals(run != null, Maps.isParapet(b.featureAt(Pos(x, y))), "$x,$y")
            }
            assertTrue(!b.isParapet(Pos(7, y)) && !b.isParapet(Pos(12, y)))
        }
        assertEquals(10 to 33, b.stripLeft to b.stripRight)
        val r = MapValidator.validate(bare)
        val failed = r.checks.filter { it.hard && !it.passed }
        assertTrue(failed.isEmpty(), failed.toString())
        assertTrue(r.checks.any { it.id == "zone-exit" && it.passed })
    }

    @Test fun `p77 a 120mm base fits anywhere across a free stretch of the corridor`() {
        val b = Maps.board(bare)
        val map = b.clearanceFor(120)
        assertTrue((4..5).all { x -> (15..20).all { y -> map.canStop(Pt.centreOf(Pos(x, y))) } }, "a 120mm base stands in the left corridor")
        assertTrue((38..39).all { x -> (15..20).all { y -> map.canStop(Pt.centreOf(Pos(x, y))) } }, "and in the right one")
    }

    @Test fun `crates and sandbags may stand in the corridor without breaking the trench, larger pieces still break it`() {
        for (piece in listOf(TerrainPieces.barrels(), TerrainPieces.crates(2), TerrainPieces.sandbagsV(2))) {
            assertTrue(Maps.isCorridorScatter(piece), piece.name)
            val l = MapLayout("crate", "Crate", 36, 36, listOf(Placement(piece, 2, 15, id = "box")))
            val b = Maps.board(l)
            val runs = b.features.filter { Maps.isZoneTrench(it) && it.id.endsWith("-a") }.map { f -> f.cells.minOf { it.y }..f.cells.maxOf { it.y } }
            assertEquals(listOf(0..8, 12..23, 27..35), runs.sortedBy { it.first }, piece.name)
            val box = b.feature("box-a")!!.cells
            assertTrue(box.all { b.featureAt(it)?.id == "box-a" }, "the scatter keeps its cells")
            val trench = b.features.first { Maps.isZoneTrench(it) && it.id.endsWith("-a") && 15 in it.cells.map { c -> c.y } }
            assertEquals(6 * 12 - box.size, trench.cells.size, piece.name)
            assertTrue(b.trenchSections.none { s -> s.any { it in box } })
            val failed = MapValidator.validate(l).checks.filter { it.hard && !it.passed }
            assertTrue(failed.isEmpty(), "${piece.name}: $failed")
        }
        for (piece in listOf(TerrainPieces.crateStack(), TerrainPieces.sandbags(4), TerrainPieces.wreck())) {
            assertTrue(!Maps.isCorridorScatter(piece), piece.name)
            val b = Maps.board(MapLayout("big", "Big", 36, 36, listOf(Placement(piece, 2, 15, id = "big"))))
            assertTrue(b.features.none { Maps.isZoneTrench(it) && it.id.endsWith("-a") && 15 in it.cells.map { c -> c.y } }, piece.name)
            assertTrue((8..11).all { b.featureAt(Pos(it, 15)).let { f -> !Maps.isParapet(f) } }, "no parapet on a broken row")
        }
    }

    @Test fun `p93 the enemy zone trench counts for Trench Raider`() {
        val b = Maps.board(bare)
        assertEquals(6, b.trenchSections.size)
        assertTrue(b.raidSections(enemyLeft = true).isNotEmpty() && b.raidSections(enemyLeft = false).isNotEmpty())
        assertEquals(null, Scenario.IX.advice(bare))
    }

    @Test fun `the trench breaks where a piece stands in the zone and keeps clear of it`() {
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (f in b.features.filter { Maps.isZoneTrench(it) }) {
                val rows = f.cells.map { it.y }.toSet()
                assertTrue(rows.size >= 6, "${l.id} ${f.id}")
                val left = f.cells.first().x < b.width / 2
                val band = Maps.rearOf(l)   // SCENARIOS-25: the ground behind a 12" zone's trench has pieces of its own
                fun scatter(o: TerrainFeature) = o.w <= 2 && o.h <= 2 && o.kind in Maps.CORRIDOR_SCATTER && o.maxHeight <= 2
                assertTrue(b.features.none { o -> !Maps.isZoneTrench(o) && !Maps.isZoneBank(o) && !scatter(o) && o.cells.any { it.y in rows && (if (left) it.x in band until b.stripLeft else it.x in b.stripRight + 1 until b.width - band) } }, "${l.id} ${f.id} shares rows with a piece")
            }
            val failed = MapValidator.validate(l).checks.filter { it.hard && !it.passed }
            assertTrue(failed.isEmpty(), "${l.id}: $failed")
        }
        // SCENARIOS-7: the tables keep their zones free, so the trench runs along every one
        assertTrue(Maps.all.all { l -> Maps.board(l).features.any { Maps.isZoneTrench(it) } })
    }

    /** SCENARIOS-25, Rulebook p.31, p.84: a 12" zone has a corridor 4" wide along its front between two banks 3" high and at most 12" long, and bare level ground behind it. */
    @Test fun `a 12 inch zone has the trench along its front and level ground behind`() {
        val made = (1L..3L).map { (MapGenerator.generate(MapProfile.SQUARE_48, it) as MapGenSuccess).layout }
        for (l in made + Maps.armouredTrain) {
            val b = Maps.board(l)
            assertEquals(listOf(12, 0, 2), listOf(b.zoneDepth, b.rim, b.parapet), l.id)
            val trenches = b.features.filter { Maps.isZoneTrench(it) }; val banks = b.features.filter { it.id.startsWith(Maps.ZONE_BANK_ID) }; val fronts = b.features.filter { Maps.isParapet(it) }
            assertEquals(listOf(8, 8, 8), listOf(trenches.size, banks.size, fronts.size), l.id)
            for (t in trenches) {
                val rows = t.cells.map { it.y }.toSet(); val left = t.cells.first().x < b.width / 2
                assertTrue(rows.size in 6..12, "${l.id} ${t.id}: ${rows.size}")
                assertEquals(if (left) (8..11).toSet() else (40..43).toSet(), t.cells.map { it.x }.toSet(), l.id)
                val bank = banks.single { it.cells.first().x < b.width / 2 == left && it.cells.map { c -> c.y }.toSet() == rows }
                assertEquals(if (left) setOf(6, 7) else setOf(44, 45), bank.cells.map { it.x }.toSet(), l.id); assertEquals(3, bank.maxHeight)
                assertTrue(fronts.any { it.cells.first().x < b.width / 2 == left && it.cells.map { c -> c.y }.toSet() == rows }, l.id)
            }
            for (y in Maps.zoneTrenchGaps(48)) for (x in 6 until 14) for (p in listOf(Pos(x, y), Pos(51 - x, 47 - y))) assertTrue(b.heightAt(p) == 0 && b.passable(p), "${l.id} $p is a way out")
            for (y in 0 until 48) for (x in (0 until 6) + (46 until 52)) assertTrue(b.featureAt(Pos(x, y)) == null && b.heightAt(Pos(x, y)) == 0, "${l.id}: nothing stands behind a trench (Christian, 2026-12-26), ($x, $y)")
            assertEquals(b.features.map { it.id }.toSet(), Maps.board(MapIo.fromJson(MapIo.toJson(l))).features.map { it.id }.toSet())
        }
        assertEquals(setOf(9, 10, 11, 24, 25, 26), Maps.zoneTrenchGaps(36), "a 36\" table keeps its two")
    }

    @Test fun `a map file from before the book zones gets no trench`() {
        val old = MapLayout("old-43", "Old", 43, 37, emptyList(), zone = 3)
        assertTrue(Maps.board(old).features.none { Maps.isZoneTrench(it) })
    }

    @Test fun `the AI sets fighters up in the trench and shooters behind the parapet`() {
        // SCENARIOS-12 P1: no bank in the zone now; a shooter takes the corridor's front column, right behind the parapet, a fighter keeps the corridor
        // SCENARIOS-25: in a 12" zone too, whose trench has bare ground behind it
        for ((sc, fronts) in listOf(Scenario.SKIRMISH.withMap(bare) to (7 to 36), Scenario.V to (11 to 40))) {
        val ids = listOf("janissary", "azeb-skirmisher", "yuzbasi", "sultanate-assassin")
        val kinds = HashSet<Boolean>()
        for (id in ids) {
            if (sc.id == "V" && id == "sultanate-assassin") continue       // p.77: an Infiltrator that deploys normally may stand up to 6" outside the zone
            var right = 0; var last: Pos? = null
            repeat(20) { i ->
                val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf(id)), Warband("b", listOf("azeb-skirmisher")), true, sc, ArrayList())
                val m = g.models[0]
                val shooter = (m.def.ranged ?: -9) > (m.def.melee ?: -9)
                kinds += shooter
                val p = Deployment.aiChoose(g, m, SeededRng(i.toLong())); last = p
                val front = if (Deployment.isLeft(g, m.side)) fronts.first else fronts.second
                if (if (shooter) Deployment.onZoneTrench(g.board, p) && p.x == front else g.board.at(p) == Terrain.TRENCH) right++
            }
            assertTrue(right >= 15, "${sc.id} $id: $right of 20, last $last")
        }
        assertEquals(setOf(true, false), kinds, "both kinds tried")
        }
    }

    /** SCENARIOS-25: a wide base does not fit the trench's front column; its shooter stands farther back in the trench or a gap, not on the bare ground behind. */
    @Test fun `the AI's wide shooters stay off the bare ground behind a deep zone's trench`() {
        for (id in listOf("mech-infantry", "scripture-guardian", "scripture-guardian-sultanate")) repeat(10) { i ->
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf(id)), Warband("b", listOf("azeb-skirmisher")), true, Scenario.V, ArrayList())
            val p = Deployment.aiChoose(g, g.models[0], SeededRng(i.toLong()))
            assertTrue(p.x in 8..11 || p.x in 40..43, "$id at $p")
        }
    }

    @Test fun `p77 p31 every cell of a free zone takes a model, and nobody is set up on the parapet`() {
        val sc = Scenario.SKIRMISH.withMap(bare)
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("janissary")), true, sc, ArrayList())
        val left = if (Deployment.isLeft(g, 0)) 0 else 1
        val zone = Deployment.zoneCells(g, left).toSet()
        assertEquals(6 * 36, zone.size)
        assertTrue(zone.all { g.board.heightAt(it) == 0 })
        val allowed = Deployment.allowedCells(g, g.models.first { it.side == left })
        assertTrue(allowed.none { g.board.isParapet(it) || g.board.isRim(it) })
    }

    // ---- SCENARIOS-14

    /** The parapets of the left side, top to bottom, on table [l]. */
    private fun walls(l: MapLayout) = Maps.board(l).features.filter { Maps.isParapet(it) && it.id.endsWith("-a") }.sortedBy { it.y }

    @Test fun `p31 a table's walls are straight rectangles 2 to 4 inches thick, not all the same, their twins alike`() {
        assertEquals(setOf(2, 3, 4), walls(bare).map { it.w }.toSet(), "a bare table has room for all three")
        for (l in Maps.all + bare) {
            val b = Maps.board(l)
            for (w in b.features.filter { Maps.isParapet(it) }) {
                assertEquals(w.w * w.h, w.cells.size, "${l.id} ${w.id} is a rectangle"); assertTrue(w.w in 2..4, "${l.id} ${w.id}: ${w.w}\" thick")
                assertTrue(if (w.id.endsWith("-a")) w.x == b.fieldLeft + b.zoneDepth else w.x + w.w - 1 == b.fieldRight - b.zoneDepth, "${l.id} ${w.id} stands along its zone")
                assertTrue(w.cells.all { b.isParapet(it) }, "${l.id} ${w.id}")
                val twin = b.feature(w.pairId + if (w.id.endsWith("-a")) "-b" else "-a")!!
                assertEquals(w.cells.map { Pos(b.width - 1 - it.x, b.height - 1 - it.y) }.toSet(), twin.cells, "${l.id} ${w.id}")
            }
            // the same every time, and through a map file, which keeps the layout as it was drawn
            assertEquals(b.features.filter { Maps.isParapet(it) }.map { it.cells }, Maps.board(MapIo.fromJson(MapIo.toJson(l))).features.filter { Maps.isParapet(it) }.map { it.cells }, l.id)
            assertTrue(MapIo.toDto(l).features.none { it.id.startsWith(Maps.ZONE_PARAPET_ID) }, l.id)
            val v = b.layoutView()
            for (x in 6..7) for (y in 0 until 36) if (Maps.isParapet(b.featureAt(b.fromLayout(Pos(x, y))))) assertTrue(v.at(Pos(x, y)) == Terrain.OPEN && v.heightAt(Pos(x, y)) == 0 && v.featureAt(Pos(x, y)) == null, "${l.id}: the layout's own ground at $x,$y")
        }
        // a trench that runs 2" in front of the walls keeps them 2" thick
        val sap = MapLayout("sap", "Sap", 36, 36, (0..2).map { Placement(TerrainPieces.dugTrenchV(12, stepNorth = it == 0, stepSouth = it == 2), 8, it * 12) })
        assertEquals(setOf(2), walls(sap).map { it.w }.toSet())
        assertEquals(listOf(2, 3, 4), Maps.wallThickness("bare-36", listOf(4, 4, 4)).sorted())
        assertEquals(listOf(2, 2, 3), Maps.wallThickness("x", listOf(2, 2, 3)))
    }

    @Test fun `p31 a thick section carries a sandbag nest open toward the trench, and a base stands in it`() {
        val b = Maps.board(bare)
        for (w in walls(bare)) {
            val bags = w.cells.filter { b.lookAt(it) == Look.SANDBAGS }
            if (w.w == 2) { assertTrue(bags.isEmpty(), w.id); continue }
            val front = w.x + w.w - 1; val rows = bags.map { it.y }.toSet().sorted()
            assertTrue(rows.size in 5..7 && rows == (rows.first()..rows.last()).toList(), "${w.id}: $rows")
            assertEquals(rows.first() - w.y, w.y + w.h - 1 - rows.last(), "${w.id}: in the middle")
            assertTrue(bags.all { b.obstacleAt(it) == 1 && b.groundAt(it) == 3 }, w.id)
            assertTrue(rows.all { Pos(front, it) in bags }, "${w.id}: the front is whole")
            assertTrue(bags.none { it.x == w.x }, "${w.id}: open toward the trench")
            val mid = (rows.first() + rows.last()) / 2
            assertTrue(b.clearanceFor(if (w.w == 3) 40 else 60).let { m -> (w.x until front).any { x -> m.stopsIn(Pos(x, mid)) } }, "${w.id}: room for a base")
        }
    }

    @Test fun `p19 p21 a model steps up into the nest without a Climb, has Cover from the front and Elevated Position over open ground`() {
        val b = Maps.board(bare); val w = walls(bare).first { it.w == 4 }
        val front = w.x + w.w - 1; val y = w.y + w.h / 2; val post = Pos(front - 1, y)
        val m = ModelState(0, 0, 0, data.model("hell-knight"), Pos(w.x - 1, y)); val foe = ModelState(1, 1, 1, data.model("yeoman"), Pos(front + 14, y))
        val g = GameState(data, b, listOf(m, foe), 5, cache, ArrayList()); g.startTurn(SeededRng(1)); g.beginActivation(m)
        val plan = g.movePlanH(m, post, budget = 600)!!
        assertTrue(g.routeTests(m, plan, dash = false).isEmpty(), "no Risky roll on the way up")
        assertTrue((listOf(m.pos) + plan.cells).zipWithNext().none { (p, q) -> g.climbs(p, q, m) })
        m.pos = post
        assertTrue(g.sees(m, foe) && g.sees(foe, m))
        val gun = data.weapon("flame-cannon")
        assertTrue(g.attackContext(foe, gun, m).targetInCover, "in Cover behind the sandbags")
        fun elevated(c: tc.engine.rules.AttackContext) = c.elevatedIgnored || c.hitParts.any { "levated" in it.first }
        assertTrue(elevated(g.attackContext(m, gun, foe)), "Elevated Position (p.21): 3\" above open ground")
        assertFalse(elevated(g.attackContext(foe, gun, m)), "none from the ground up")
        assertFalse(b.platformSpots.any { b.isParapet(it) })
    }

    @Test fun `two inches of ground stay clear between a trench and any other terrain`() {
        fun crowds(vararg p: Placement) = MapValidator.trenchCrowders(Maps.board(MapLayout("near", "Near", 36, 36, p.toList()))).map { it.first }.toSet()
        // a piece in front of the zone's wall: 2" away, then 1"
        assertEquals(emptySet(), crowds(Placement(TerrainPieces.crateStack(), 8, 15, id = "box")))
        assertEquals(setOf("box-a", "box-b"), crowds(Placement(TerrainPieces.crateStack(), 7, 15, id = "box")))
        val near = MapValidator.validate(MapLayout("near", "Near", 36, 36, listOf(Placement(TerrainPieces.crateStack(), 7, 15, id = "box"))))
        assertTrue(near.hardFailures.any { it.id == "trench-clear" }, near.summary())
        // beside a dug trench the same; duckboards over it, craters, smoke and boxes in the zone's corridor are left out
        val sap = Placement(TerrainPieces.dugTrenchV(10), 12, 12, id = "sap")
        assertEquals(emptySet(), crowds(sap, Placement(TerrainPieces.crateStack(), 16, 5, id = "box"), Placement(TerrainPieces.bridge(2, 2, 0), 12, 16, id = "boards"),
            Placement(TerrainPieces.craterField(3, 3), 14, 14, id = "holes"), Placement(TerrainPieces.smokeCloud(), 8, 20, id = "smoke"), Placement(TerrainPieces.barrels(), 2, 15, id = "corridor")))
        assertEquals(setOf("box-a", "box-b"), crowds(sap, Placement(TerrainPieces.crateStack(), 15, 13, id = "box")))
        for (l in Maps.all) assertEquals(emptyList(), MapValidator.trenchCrowders(Maps.board(l)), l.id)
    }
}
