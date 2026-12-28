package tc.engine.sim

import java.io.File
import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

private fun ascii(b: Board): String = (0 until b.height).joinToString("\n") { y ->
    (0 until b.width).joinToString("") { x ->
        val p = Pos(x, y)
        // MOVE-17: D a deck, whatever is under it
        if (b.deckOver(p) != null) "D" else if (b.isSmoke(p)) "s" else when (b.at(p)) {
            Terrain.OPEN -> if (b.groundAt(p) > 0) (if (b.groundAt(p) < 10) "${b.groundAt(p)}" else "a") else "."
            Terrain.COVER -> "+"; Terrain.BLOCKER -> "B"; Terrain.WALL -> "#"; Terrain.DIFFICULT -> "~"; Terrain.DANGEROUS -> "^"; Terrain.TRENCH -> "="
        }
    }
}

class MapGeneratorTest {
    private val profile = MapProfile.SQUARE_36
    private val convoy by lazy { Maps.byId("burnt-convoy")!! }
    private val smokeHollow by lazy { Maps.byId("smoke-hollow")!! }

    @Test fun sameProfileAndSeedGiveTheSameTableAndReport() {
        val a = MapGenerator.generate(profile, 11) as MapGenSuccess
        val b = MapGenerator.generate(profile, 11) as MapGenSuccess
        assertEquals(ascii(Maps.board(a.layout)), ascii(Maps.board(b.layout)))
        assertEquals(a.report.score, b.report.score)
        assertEquals(a.report.metrics, b.report.metrics)
        assertEquals(MapIo.toJson(a.layout), MapIo.toJson(b.layout))
        val c = MapGenerator.generate(profile, 12) as MapGenSuccess
        assertNotEquals(ascii(Maps.board(a.layout)), ascii(Maps.board(c.layout)), "different seeds should give different tables")
    }

    /**
     * SCENARIOS-7 P4: property test over 60 seeds of the book's 36" table, under the strict checks: every result is a legal table held to what the
     * hand-built ones are held to (Rulebook p.29, p.32, p.77), or a structured failure; never an exception.
     */
    @Test fun sixtySeedsGiveLegalTablesWithHeightAndProtectedObjectives() {
        assertTrue(profile.strictTables)
        var ok = 0; var linked = 0; val protections = HashSet<String>()
        for (seed in 1L..60L) {
            when (val r = MapGenerator.generate(profile, seed)) {
                is MapGenSuccess -> {
                    ok++
                    val b = Maps.board(r.layout)
                    if (r.layout.placements.any { it.id!!.startsWith("deck") }) linked++          // MOVE-17 P7: a bridge pair or a catwalk pair
                    assertTrue(r.report.hardPass, "seed $seed: ${r.report.summary()}")
                    assertTrue(r.report.score >= profile.minScore, "seed $seed scored ${r.report.score}")
                    for (id in listOf("two-levels", "objectives-protected", "objective-protection-kinds")) assertTrue(r.report.checks.first { it.id == id }.let { it.hard && it.passed }, "seed $seed: $id")
                    assertEquals(5, b.objectiveFeatures.size, "seed $seed")
                    assertEquals((1..5).toSet(), b.objectiveFeatures.map { it.setupOrder }.toSet(), "seed $seed: the objective pieces are not the first five placed")
                    val v = b.layoutView()
                    val kinds = v.objectiveFeatures.map { MapValidator.protectionOf(v, it) }
                    assertTrue("ring" in kinds && kinds.toSet().size >= 2, "seed $seed: $kinds"); protections += kinds.filterNotNull()
                    // platforms at 3" and at 5"-6" (p.29), the archetype's pieces (p.32), nothing in a zone (p.77: its trench runs whole)
                    val tops = platforms(b).map { t -> b.groundAt(t.first()) }
                    assertTrue(tops.size >= 3 && 3 in tops && tops.any { it in 5..6 }, "seed $seed: platforms $tops")
                    assertEquals(emptyMap(), noMansLandMisses(b), "seed $seed: the pieces of No Man's Land")
                    assertTrue(r.layout.placements.all { it.x >= r.layout.zone && it.x + it.piece.w <= r.layout.w - r.layout.zone }, "seed $seed: a piece in a zone")
                    // half-turn symmetry down to the feature ids' pairs
                    for (f in b.features.filter { it.pairId != null && it.id.endsWith("-a") }) {
                        val twin = b.feature(f.pairId + "-b")
                        assertNotNull(twin, "seed $seed ${f.id}")
                        assertEquals(f.cells.map { Pos(b.width - 1 - it.x, b.height - 1 - it.y, it.up) }.toSet(), twin.cells, "seed $seed ${f.id}")
                    }
                }
                is MapGenFailure -> assertTrue(r.reasons.isNotEmpty() && r.attempts == profile.maxAttempts, "seed $seed: $r")
            }
        }
        assertTrue(ok >= 50, "only $ok of 60 seeds gave a table")
        assertTrue(linked >= 40, "only $linked of $ok tables have a bridge or a catwalk")
        assertEquals(setOf("ring", "redoubt", "ruin"), protections)
    }

    /** MOVE-17 P7 (Rulebook p.29): every step along a generated bridge is 1" at most, and duckboards cross the dug trenches at table level. */
    @Test fun generatedDecksAreWalkedOn() {
        val trench = profile.copy(trenchCorridors = 1)
        var bridges = 0; var boards = 0
        for (seed in 1L..12L) for (p in listOf(profile, trench)) {
            val r = MapGenerator.generate(p, seed) as? MapGenSuccess ?: continue
            val b = Maps.board(r.layout)
            for (f in b.features.filter { it.name == "Bridge" }) {
                val h = f.cells.map { b.heightAt(it) }.distinct().single()
                if (h == 0) { boards++; assertTrue(f.cells.all { b.at(it.flat) == Terrain.TRENCH && b.groundAt(it.flat) == -3 }, "seed $seed ${f.id}"); continue }
                bridges++
                // the ground beside each end, in line with the bridge: raised ground no more than 1" above or below it
                val ends = f.cells.flatMap { c -> listOf(Pos(c.x - 1, c.y), Pos(c.x + 1, c.y), Pos(c.x, c.y - 1), Pos(c.x, c.y + 1)) }
                    .filter { q -> f.cells.none { it.flat == q } && b.groundAt(q) >= 3 && Math.abs(b.heightAt(q) - h) <= 1 }.mapNotNull { b.featureAt(it)?.id }.toSet()
                assertTrue(ends.size >= 2, "seed $seed ${f.id} joins $ends")
            }
        }
        assertTrue(bridges > 0 && boards > 0, "$bridges bridges, $boards duckboards")
    }

    @Test fun aLowDeckAndADeckWithNoTwinAreRejected() {
        fun report(piece: Piece, single: Boolean) = MapValidator.validate(MapLayout("d", "d", 43, 37, listOf(Placement(piece, 12, 10, single = single, id = "d")), zone = 3, mirror = true), flat)
        assertTrue(report(TerrainPieces.bridge(3, 2, 3), false).checks.filter { it.id == "deck-room" || it.id == "half-turn-symmetry" }.all { it.passed })
        assertTrue(report(TerrainPieces.bridge(3, 2, 1), false).hardFailures.any { it.id == "deck-room" })
        assertTrue(report(TerrainPieces.bridge(3, 2, 3), true).hardFailures.any { it.id == "half-turn-symmetry" })
        val m = report(TerrainPieces.barracks(deck = true), false).metrics
        assertEquals(2 * 60 * 100.0 / (43 * 37), m.footprintPct, 1e-9, "a spot with two levels counts once")
    }

    @Test fun otherTableSizesGenerate() {
        for (p in listOf(MapProfile.LEGACY_43x37, MapProfile.SQUARE_48)) for (seed in 1L..4L) {
            val r = MapGenerator.generate(p, seed)
            assertTrue(r is MapGenSuccess, "${p.id} seed $seed: $r")
            val b = Maps.board((r as MapGenSuccess).layout)
            assertEquals(p.width, b.layoutWidth); assertEquals(p.height, b.height)
            assertEquals(5, b.objectiveFeatures.size)
        }
    }

    @Test fun everyPresetIsLegalAndReproducible() {
        assertEquals(5, Maps.generatedPresets.size)
        for (pr in Maps.generatedPresets) {
            val r = Maps.generate(pr)
            assertTrue(r.report.hardPass, r.report.summary())
            assertEquals(pr.id, r.layout.id)
            // the picker lists the seed's first attempt without validating it, so the validator must accept that one
            assertEquals(1, r.attempts, pr.id)
            assertEquals(ascii(Maps.board(r.layout)), ascii(Maps.board(Maps.byId(pr.id)!!)), pr.id)
            assertEquals(emptyList(), r.report.checks.filter { it.id.startsWith("route-") && !it.passed }.map { it.id }, "${pr.id}: a route closed to 60mm or 80mm bases")
            assertTrue(MapProfile.forLayout(Maps.byId(pr.id)!!).strictTables, pr.id)
            assertEquals(null, Scenario.I.misfit(r.layout), pr.id)
        }
        assertTrue(Maps.board(Maps.byId("buried-sap")!!).features.any { it.kind == FeatureKind.TRENCH_CORRIDOR && !Maps.isZoneTrench(it) })
    }

    /** SCENARIOS-34: a random table's place comes from its seed: the same each time, all six come up, and a swamp lies in soft ground. Looks only (Rulebook p.31). */
    @Test fun aSeedGivesATableItsPlace() {
        val tables = (1L..60L).mapNotNull { s -> firstBuild(profile, s)?.let { s to it } }
        for ((s, l) in tables) {
            assertEquals(l.setting, firstBuild(profile, s)!!.setting, "seed $s")
            if (l.placements.any { it.piece.featureKind == FeatureKind.SWAMP }) assertTrue(l.setting in setOf(Setting.FOREST, Setting.FARMYARD, Setting.WET_MUD), "seed $s: a swamp in ${l.setting}")
        }
        assertEquals(setOf(Setting.FOREST, Setting.FARMYARD, Setting.WET_MUD, Setting.STONE_DUST, Setting.CLAY, Setting.CHALK), tables.map { it.second.setting }.toSet())
        assertTrue(tables.any { (_, l) -> l.placements.any { it.piece.featureKind == FeatureKind.SWAMP } })
    }

    /** SCENARIOS-17 (Christian, 2026-12-23): no generated table has smoke. */
    @Test fun noGeneratedTableHasSmoke() {
        for (seed in 1L..20L) (MapGenerator.generate(profile, seed) as? MapGenSuccess)?.let { assertEquals(emptySet(), smokeCells(Maps.board(it.layout)), "seed $seed") }
        val old = MapProfile.LEGACY_43x37.copy(smokeClouds = 2)
        for (seed in 1L..3L) assertEquals(emptySet(), smokeCells(Maps.board(firstBuild(old, seed)!!)), "legacy seed $seed")
    }

    private fun firstBuild(p: MapProfile, seed: Long): MapLayout? = (0 until p.maxAttempts).firstNotNullOfOrNull { try { MapGenerator.build(p, seed, it) } catch (e: PlacementFailure) { null } }

    /** SCENARIOS-17: taking the smoke out moved no other piece: the file holds each table's pieces as they were with it (7d702afd), the smoke left out. */
    @Test fun leavingTheSmokeOutMovesNoOtherPiece() {
        val old = MapProfile.LEGACY_43x37.copy(smokeClouds = 2)
        val tables = Maps.generated.map { it.id to it } + (1L..3L).map { "legacy-$it" to firstBuild(old, it)!! }
        val got = tables.joinToString("") { (name, l) -> "$name\n" + l.placements.joinToString("") { "  ${it.id} ${it.piece.name} ${it.piece.w}x${it.piece.h} at ${it.x},${it.y}\n" } }
        val f = File("src/test/resources/maps/generated-pieces.txt")
        if (System.getProperty("updateGolden") != null) f.writeText(got)
        assertEquals(f.readText().replace("\r\n", "\n"), got, "the generated tables' pieces changed")
    }

    // TEST-1: line ends normalised, so a CRLF checkout on Windows (core.autocrlf) still matches.
    @Test fun goldenTableForTheFirstPreset() {
        val got = ascii(Maps.board(convoy)).trimEnd() + "\n"
        val f = File("src/test/resources/maps/golden-burnt-convoy.txt")
        if (!f.exists() || System.getProperty("updateGolden") != null) { f.parentFile.mkdirs(); f.writeText(got) }
        assertEquals(f.readText().replace("\r\n", "\n"), got, "the preset's table changed; delete ${f.path} to accept the new one")
    }

    // ---------------- validator

    private fun blank(w: Int = 43, h: Int = 37) = Board(w, h, List(w * h) { Terrain.OPEN })
    private val flat = MapProfile.LEGACY_43x37.copy(objectiveFeatures = 0, footprintPct = 0.0..100.0)

    private fun board(w: Int = 43, h: Int = 37, edit: (MutableList<Terrain>, MutableList<Int>) -> Unit): Board {
        val t = MutableList(w * h) { Terrain.OPEN }; val ht = MutableList(w * h) { 0 }
        edit(t, ht)
        return Board(w, h, t, ht)
    }

    @Test fun anEmptyTableHasNoMovementProblemButIsFlagged() {
        val r = MapValidator.validate(blank(), "empty", flat)
        assertTrue(r.hardPass, r.summary())
    }

    @Test fun aWallSealingTheTableIsRejected() {
        val b = board { t, _ -> for (y in 0 until 37) t[y * 43 + 21] = Terrain.WALL }
        val r = MapValidator.validate(b, "sealed", flat)
        assertFalse(r.hardPass)
        assertTrue(r.hardFailures.any { it.id == "zones-connected" || it.id == "no-unreachable-cells" }, r.summary())
    }

    @Test fun aRouteFamilyBlockedForBigBasesIsReportedPerBase() {
        // a wall across the middle band with one 1" gap: 32mm and 50mm pass, 60mm does not
        val b = board { t, _ ->
            for (y in 0 until 37) if (y != 18) { t[y * 43 + 21] = Terrain.WALL; t[y * 43 + 22] = Terrain.WALL }
        }
        val r = MapValidator.validate(b, "gap", flat)
        assertTrue(r.checks.none { it.hard && !it.passed && it.id == "route-centre" }, "32mm and 50mm bases fit a 1\" opening: ${r.summary()}")
        assertTrue(r.checks.any { it.id == "route-centre-60mm" && !it.passed }, r.summary())
        assertEquals(1, MapValidator.openingCells(50)); assertEquals(2, MapValidator.openingCells(60)); assertEquals(2, MapValidator.openingCells(80))
    }

    // SCENARIOS-5: terrain may stand in a zone (Rulebook p.77 asks only that every model can leave it); a zone mostly filled is rejected
    @Test fun aDeploymentZoneMostlyFilledIsRejected() {
        val one = board { t, _ -> t[5 * 43 + 1] = Terrain.DIFFICULT; t[(36 - 5) * 43 + 41] = Terrain.DIFFICULT }
        assertTrue(MapValidator.validate(one, "zone", flat).checks.none { it.id == "zone-room" && !it.passed })
        val full = board { t, _ -> for (y in 0 until 20) for (x in 0..2) { t[y * 43 + x] = Terrain.DIFFICULT; t[(36 - y) * 43 + 42 - x] = Terrain.DIFFICULT } }
        assertTrue(MapValidator.validate(full, "zone", flat).hardFailures.any { it.id == "zone-room" })
    }

    @Test fun aTableThatIsNotHalfTurnSymmetricIsRejected() {
        val b = board { t, _ -> t[10 * 43 + 10] = Terrain.COVER }
        val r = MapValidator.validate(Board(43, 37, b.let { bb -> (0 until 43 * 37).map { i -> bb.at(Pos(i % 43, i / 43)) } }, null, emptyList(), (0 until 43 * 37).map { if (it == 10 * 43 + 10) 1 else 0 }), "asym", flat)
        assertTrue(r.hardFailures.any { it.id == "half-turn-symmetry" }, r.summary())
    }

    @Test fun trenchesMustBeTwoToFourInchesBetweenRaisedBanks() {
        fun table(corridor: Int): MapLayout = MapLayout("t$corridor", "t$corridor", 43, 37, listOf(Placement(TerrainPieces.trenchCorridor(10, minOf(corridor, 4), 2).let { p ->
            if (corridor <= 4) p else {
                // widen to 5": the same banks with a wider corridor
                val c = Canvas(10, corridor + 4)
                for (x in 0 until 10) { val ht = when { x == 0 || x == 9 -> 1; x == 1 || x == 8 -> 2; else -> 3 }
                    for (r in 0 until 2) { c.put(x, r, Terrain.OPEN, ht); c.put(x, 2 + corridor + r, Terrain.OPEN, ht) }
                    for (r in 0 until corridor) c.put(x, 2 + r, Terrain.TRENCH) }
                c.build("Trench", "wide", 2, FeatureKind.TRENCH_CORRIDOR)
            }
        }, 15, 14, central = true)))
        val p = flat
        val good = MapValidator.validate(Maps.board(table(3)), "good", p)
        assertTrue(good.checks.none { it.id.startsWith("trench-width") && !it.passed }, good.summary())
        assertTrue(good.checks.any { it.id.startsWith("trench-width") && it.passed })
        val wide = MapValidator.validate(Maps.board(table(5)), "wide", p)
        assertTrue(wide.hardFailures.any { it.id.startsWith("trench-width") }, wide.summary())
    }

    @Test fun anObjectiveWithOneDoorIsRejected() {
        // a hall with a single door
        val c = Canvas(8, 6); c.rect(0, 0, 8, 6, Terrain.OPEN); c.ring(0, 0, 8, 6, Terrain.WALL); c.put(0, 3, Terrain.OPEN); c.put(0, 2, Terrain.OPEN)
        val hall = c.build("Ruined hall", kind = FeatureKind.RUINED_BUILDING)
        val l = MapLayout("one-door", "x", 43, 37, listOf(Placement(hall, 17, 15, id = "obj", objective = Pos(21, 18), single = true)))
        val r = MapValidator.validate(l, flat.copy(objectiveFeatures = 1))
        assertTrue(r.hardFailures.any { it.id == "objective-access" }, r.summary())
    }

    // ---------------- cover (contact rule), smoke, objectives

    private fun strip(w: Int = 20, h: Int = 5, edit: (Array<Terrain>, IntArray) -> Unit): Board {
        val t = Array(w * h) { Terrain.OPEN }; val ob = IntArray(w * h)
        edit(t, ob)
        return Board(w, h, t.toList(), null, emptyList(), ob.toList())
    }

    @Test fun coverNeedsContactWithAPieceAsWideAsTheBase() {
        // one barrel cell at x=8, y=2; shooter at x=0
        val one = strip { t, ob -> t[2 * 20 + 8] = Terrain.COVER; ob[2 * 20 + 8] = 2 }
        assertTrue(one.targetInCover(Pos(0, 2), Pos(9, 2), 25), "a 25mm model touching a 1\" barrel is in cover")
        assertFalse(one.targetInCover(Pos(0, 2), Pos(11, 2), 25), "a barrel 3\" in front of the model is not in contact")
        assertFalse(one.targetInCover(Pos(0, 2), Pos(9, 2), 40), "a 40mm model is 1.6\" wide: a 1\" piece is narrower than its base")
        assertFalse(one.targetInCover(Pos(9, 2), Pos(0, 2), 25), "cover behind the shooter is not between the two")
        val two = strip { t, ob -> for (y in 2..3) { t[y * 20 + 8] = Terrain.COVER; ob[y * 20 + 8] = 2 } }
        assertTrue(two.targetInCover(Pos(0, 2), Pos(9, 2), 40), "a piece two cells wide covers a 40mm model")
        val five = strip { t, ob -> for (y in 0..4) { t[y * 20 + 8] = Terrain.COVER; ob[y * 20 + 8] = 2 } }
        assertTrue(five.targetInCover(Pos(0, 2), Pos(9, 2), 80), "a long piece covers an 80mm model")
        assertTrue(five.targetInCover(Pos(0, 2), Pos(8, 2), 80), "a target standing on the piece is in contact with it")
    }

    @Test fun smokeBlocksSightAtAnyHeightAndNothingElse() {
        val w = 20; val h = 5
        val plain = Board(w, h, List(w * h) { Terrain.OPEN })
        val smoky = Board(w, h, List(w * h) { Terrain.OPEN }, null, emptyList(), null, null, emptyList(), setOf(Pos(8, 2), Pos(9, 2)))
        assertTrue(plain.hasLos(Pos(0, 2), Pos(15, 2)))
        assertFalse(smoky.hasLos(Pos(0, 2), Pos(15, 2)), "smoke blocks sight")
        assertTrue(smoky.hasLos(Pos(0, 0), Pos(15, 0)), "only through the smoke")
        // regardless of height: shooter on a 6" platform
        val ground = MutableList(w * h) { 0 }; for (x in 0..3) ground[2 * w + x] = 6
        val high = Board(w, h, List(w * h) { Terrain.OPEN }, ground, emptyList(), null, null, emptyList(), setOf(Pos(8, 2)))
        assertFalse(high.hasLos(Pos(1, 2), Pos(15, 2)), "smoke blocks sight at any height")
        // no cover, no movement effect
        assertFalse(smoky.targetInCover(Pos(0, 2), Pos(10, 2), 25))
        assertTrue(smoky.passable(Pos(8, 2)) && smoky.at(Pos(8, 2)) == Terrain.OPEN)
        val data = GameData.loadBundled(); val cache = OddsCache(data)
        fun reach(b: Board): Map<Pos, Int> { val m = ModelState(0, 0, 0, data.model("janissary"), Pos(0, 2)); return GameState(data, b, listOf(m), 4, cache).probeReach(m) }
        assertEquals(reach(plain), reach(smoky), "smoke changes no movement cost")
    }

    @Test fun smokeIsAFeatureOnTopOfAnyGround() {
        val l = MapLayout("s", "s", 43, 37, listOf(Placement(TerrainPieces.crates(2), 10, 10, id = "c"), Placement(TerrainPieces.smokeCloud(4, 3), 10, 9, single = true, id = "sm")))
        val b = Maps.board(l).layoutView()   // SCENARIOS-11: layout coordinates
        assertTrue(b.isSmoke(Pos(10, 10)) && b.at(Pos(10, 10)) == Terrain.COVER, "smoke may lie over cover; both stay")
        assertEquals(FeatureKind.SMOKE, b.feature("sm")!!.kind)
        assertTrue(b.featureAt(Pos(10, 10))!!.id == "c-a", "the cell belongs to the crates, smoke is an overlay")
    }

    @Test fun objectiveControlCountsModelsOnThePieceNotWithinAnInch() {
        val data = GameData.loadBundled(); val cache = OddsCache(data)
        val b = Maps.board(convoy)
        val f = b.objectiveFeatures.first(); val marker = f.objectiveMarker!!
        val sc = Scenario.I
        fun game(vararg ms: Pair<Int, Pos>): GameState = GameState(data, b, ms.mapIndexed { i, (side, pos) -> ModelState(i, side, i, data.model("janissary"), pos) }, 4, cache, scenario = sc)
        val inside = f.cells.filter { b.passable(it) && cheb(it, marker) >= 2 }.first()
        val outside = b.neighbors(f.cells.first { c -> b.neighbors(c).any { it !in f.cells && b.passable(it) } }).first { it !in f.cells && b.passable(it) }
        assertEquals(0, game(0 to inside, 1 to outside).objectiveController(marker), "a model inside the piece holds it; one just outside does not count")
        assertEquals(-1, game(0 to outside).objectiveController(marker), "within 1\" of the piece is not enough")
        assertEquals(-1, game(0 to inside, 1 to marker).objectiveController(marker), "a tie is uncontrolled (the bundled v1.1 text does not settle ties)")
    }

    @Test fun setupPlanPutsTheObjectivePiecesFirstAndAlternatesPlayers() {
        val b = Maps.board(convoy)
        val plan = Maps.setupPlan(b)
        assertEquals(b.features.size, plan.size)
        assertTrue(plan.take(5).all { b.feature(it.featureId)!!.isObjective })
        assertEquals(plan.indices.map { it % 2 }, plan.map { it.player })
        assertEquals((1..plan.size).toList(), plan.map { it.order })
    }

    @Test fun aPieceCanStandOnAnotherWhichThenCannotBeMoved() {
        val l = MapLayout("on", "on", 43, 37, listOf(
            Placement(TerrainPieces.mesa(6, 4, 6, "Rock shelf"), 12, 8, id = "shelf"),
            Placement(TerrainPieces.crates(2), 14, 9, id = "crates", onTopOf = "shelf"),
        ))
        val b = Maps.board(l).layoutView()
        val shelf = b.feature("shelf-a")!!; val crates = b.feature("crates-a")!!
        assertEquals("shelf-a", crates.placedOnId)
        assertTrue(shelf.fixed, "a piece with another on top of it is fixed")
        assertEquals(Terrain.COVER, b.at(Pos(14, 9)))
        assertEquals(6, b.groundAt(Pos(14, 9)), "the crates stand on the 6\" plateau")
        // a piece that overlaps something else is refused
        val bad = MapLayout("bad", "bad", 43, 37, listOf(Placement(TerrainPieces.crates(2), 14, 9, id = "c"), Placement(TerrainPieces.crates(2), 14, 9, id = "d")))
        try { Maps.board(bad); fail("overlap accepted") } catch (e: IllegalArgumentException) { }
    }

    // ---------------- JSON

    @Test fun jsonRoundTripKeepsTheBoardAndTheFeatures() {
        for (l in listOf(convoy, Places.canalDocks, smokeHollow)) {
            val text = MapIo.toJson(l)
            assertTrue("\"schemaVersion\":${MapIo.SCHEMA}" in text)
            val back = MapIo.fromJson(text)
            val a = Maps.board(l); val c = Maps.board(back)
            assertEquals(ascii(a), ascii(c), l.id)
            for (p in (0 until a.width).flatMap { x -> (0 until a.height).map { y -> Pos(x, y) } }) {
                assertEquals(a.groundAt(p), c.groundAt(p), "${l.id} $p"); assertEquals(a.obstacleAt(p), c.obstacleAt(p)); assertEquals(a.lookAt(p), c.lookAt(p)); assertEquals(a.isSmoke(p), c.isSmoke(p))
            }
            assertEquals(a.features.map { it.id to it.kind to it.objectiveMarker }.toSet(), c.features.map { it.id to it.kind to it.objectiveMarker }.toSet())
            assertEquals(Maps.objectivesOf(l), Maps.objectivesOf(back))
            assertEquals(a.features.associate { it.id to it.setupOrder }, c.features.associate { it.id to it.setupOrder })
        }
    }

    @Test fun theFirstJsonFormatStillLoads() {
        val v1 = File("src/test/resources/maps/no-mans-land-v1.json")
        val l = MapIo.fromJson(v1.readText())
        val b = Maps.board(l)
        // cell for cell what the file says (the hand-built table it was exported from has since turned its lines of cover north-south)
        val cells = com.fasterxml.jackson.databind.ObjectMapper().readTree(v1)["cells"]
        assertTrue(cells.size() > 300)
        for (c in cells) {
            val p = Pos(c["x"].asInt(), c["y"].asInt())
            assertEquals(Terrain.valueOf(c["terrain"].asText()), b.at(p), "$p")
            assertEquals(c["groundHeight"]?.asInt() ?: 0, b.groundAt(p), "$p")
            assertEquals(c["obstacleHeight"]?.asInt() ?: 0, b.obstacleAt(p), "$p")
            c["look"]?.let { assertEquals(Look.valueOf(it.asText()), b.lookAt(p), "$p") }
        }
        // the file's own points, on its 43" x 37" table (SCENARIOS-5 moved the collection's No Man's Land onto the 36" square)
        val filed = listOf(Pos(21, 18), Pos(14, 10), Pos(28, 10), Pos(14, 26), Pos(28, 26))
        assertEquals(filed, l.objectives)
        assertEquals(filed, Maps.objectivesOf(l))
        assertEquals(3, l.zone)
        // SCENARIOS-22: it still loads and Elimination still takes it, but the book's scenarios are for 36" square tables with 6" zones
        assertTrue(Scenario.SKIRMISH.misfit(l) == null); assertTrue(Scenario.I.misfit(l) != null)
    }

    @Test fun aBareCoverCellOfTheFirstFormatBecomesAnInchOfDebris() {
        // Rulebook p.19: cover is a terrain piece at least 1/2" high; a first-format file with cover on bare ground gets a 1" piece, never a flat marker
        val json = """{"id":"t","name":"t","width":43,"height":37,"cells":[{"x":10,"y":10,"terrain":"COVER","groundHeight":0},{"x":32,"y":26,"terrain":"COVER","groundHeight":0}]}"""
        val b = Maps.board(MapIo.fromJson(json))
        assertEquals(1, b.obstacleAt(Pos(10, 10)))
        assertEquals(Look.DEBRIS, b.lookAt(Pos(10, 10)))
        assertTrue(MapValidator.validate(b, "t", flat).checks.first { it.id == "cover-from-pieces" }.passed)
    }

    @Test fun coverOnBareGroundIsRejectedByTheValidator() {
        // a cover cell with no obstacle (the old stand-alone cover marker) is not a terrain piece: hard failure
        val t = MutableList(43 * 37) { Terrain.OPEN }; t[10 * 43 + 10] = Terrain.COVER; t[26 * 43 + 32] = Terrain.COVER
        val r = MapValidator.validate(Board(43, 37, t), "bare", flat)
        assertTrue(r.hardFailures.any { it.id == "cover-from-pieces" }, r.summary())
    }

    @Test fun generatedLinesOfWallsSandbagsAndHedgesRunNorthSouth() {
        // deployment is from the left and right edges, so a line of cover faces the enemy only when it runs north-south
        var lines = 0
        for (seed in 1L..12L) {
            val r = MapGenerator.generate(profile, seed) as? MapGenSuccess ?: continue
            val b = Maps.board(r.layout)
            for (f in b.features.filter { MapValidator.isLine(b, it) }) {
                lines++
                assertEquals(1, f.cells.map { it.x }.toSet().size, "seed $seed: ${f.id} ${f.name} runs east-west")
                for (c in f.cells) assertTrue(b.runsNorthSouth(c), "seed $seed: ${f.id} cell $c is drawn east-west")
            }
            assertTrue(r.report.checks.first { it.id == "lines-face-zones" }.passed, r.report.summary())
            assertTrue(r.report.checks.first { it.id == "cover-from-pieces" }.passed, r.report.summary())
        }
        assertTrue(lines >= 12, "only $lines lines of cover in 12 tables")
    }

    @Test fun unknownSchemaIsRefused() {
        try { MapIo.fromJson("""{"schemaVersion": 99, "id": "x"}"""); fail("accepted") } catch (e: IllegalArgumentException) { assertTrue("schema 99" in e.message!!) }
    }

    // ---------------- whole games

    @Test fun gamesPlayThroughOnGeneratedTables() {
        val data = GameData.loadBundled(); val cache = OddsCache(data)
        val a = Warband("a", listOf("yuzbasi", "janissary", "azeb-skirmisher", "azeb-flamer"))
        val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "lion-of-jabir", "hell-knight"))
        for (l in listOf(convoy, smokeHollow)) {
            val sc = Scenario.I.withMap(l)
            for (seed in 1L..2L) {
                val rng = SeededRng(seed * 977 + l.id.hashCode())
                val g = Simulator.newGame(data, cache, a, b, seed % 2 == 0L, rng, scenario = sc)
                Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
                assertTrue(g.over, "${l.id}: the game did not finish")
            }
        }
    }
}
