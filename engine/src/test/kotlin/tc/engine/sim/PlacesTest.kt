package tc.engine.sim

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Flat tops at 3" or more where a 60mm base and two more models stand (a 3" x 3" clear block and 16 cells or more), and how each is reached. */
internal fun platforms(b: Board): List<Set<Pos>> {
    val seen = HashSet<Pos>(); val out = ArrayList<Set<Pos>>()
    fun ok(p: Pos) = b.inBounds(p) && b.groundAt(p) >= 3 && b.passable(p) && b.at(p) != Terrain.TRENCH && !b.isParapet(p)
    for (x in 0 until b.width) for (y in 0 until b.height) {
        val s = Pos(x, y); if (s in seen || !ok(s)) continue
        val h = b.groundAt(s); val comp = HashSet<Pos>(); val q = ArrayDeque(listOf(s)); seen += s
        while (q.isNotEmpty()) { val c = q.removeFirst(); comp += c
            for (n in listOf(Pos(c.x + 1, c.y), Pos(c.x - 1, c.y), Pos(c.x, c.y + 1), Pos(c.x, c.y - 1))) if (n !in seen && ok(n) && b.groundAt(n) == h) { seen += n; q += n } }
        val block = comp.any { c -> (0..2).all { i -> (0..2).all { j -> Pos(c.x + i, c.y + j).let { it in comp && b.obstacleAt(it) == 0 } } } }
        if (block && comp.size >= 16) out += comp
    }
    return out
}

/** How many pieces of a kind the book counts (p.32: a piece over 8" counts as two). */
private fun count(b: Board, pred: (TerrainFeature) -> Boolean) = b.features.filter { !Maps.isParapet(it) && pred(it) }.sumOf { if (maxOf(it.w, it.h) > 8) 2 else 1 }.toInt()

/** Rulebook p.32, No Man's Land: how many pieces of each kind of terrain it asks two of stand on the table. */
internal fun noMansLandCounts(b: Board): Map<String, Int> {
    fun has(t: Terrain) = { f: TerrainFeature -> f.cells.any { b.at(it) == t } }
    return mapOf(
        "dangerous" to count(b, has(Terrain.DANGEROUS)), "difficult" to count(b, has(Terrain.DIFFICULT)),
        "landmarks" to count(b) { it.kind == FeatureKind.LANDMARK }, "raised ground" to count(b) { it.kind == FeatureKind.RAISED_GROUND },
        "ruined buildings" to count(b) { it.kind == FeatureKind.RUINED_BUILDING || it.kind == FeatureKind.RUINED_CORNER },
        "smoke" to count(b) { it.kind == FeatureKind.SMOKE }, "trenches" to count(b) { it.kind == FeatureKind.TRENCH_CORRIDOR },
    )
}

/** What a No Man's Land table is short of: two of each kind (p.32) but smoke, of which it has none (SCENARIOS-17: only a Smokescreen makes it; Christian, 2026-12-23). */
internal fun noMansLandMisses(b: Board): Map<String, Int> = noMansLandCounts(b).filter { (kind, n) -> if (kind == "smoke") n != 0 else n < 2 }

/** The table with a smoke cloud and its twin added (a cell of the left one at ([x], [y])): no table has smoke of its own, but the rule stays (Rulebook p.31). */
internal fun MapLayout.withSmoke(x: Int, y: Int): MapLayout = with(placements = placements + Placement(TerrainPieces.smokeCloud(4, 3), x, y, id = "smoke"))

internal fun smokeCells(b: Board): Set<Pos> = (0 until b.width * b.height).map { Pos(it % b.width, it / b.width) }.filter { b.isSmoke(it) }.toSet()

/** SCENARIOS-21 and SCENARIOS-29: the six places and the six battlefields (Rulebook p.29-32, p.77-98): the scenarios they are built for, the book's piece counts, two levels, ways over for every base, and objective pieces for I, II and XI alone. */
class PlacesTest {
    /** The places and battlefields, and III's shrine (SCENARIOS-31), which keeps the same rules. */
    private val withShrine = Maps.places + Battlefields.pilgrimShrine

    private val archetype = mapOf(
        "crossroads" to "No Man's Land", "villa" to "No Man's Land",
        "town-square" to "Decimated Ruins", "factory" to "Decimated Ruins", "train-station" to "Decimated Ruins",
        "canal-docks" to "Trench Lines",
        "gun-line" to "No Man's Land", "command-post" to "No Man's Land", "old-front-line" to "Trench Lines", "tank-graveyard" to "No Man's Land",
        "broken-fort" to "Decimated Ruins", "mine-crater" to "No Man's Land",
    )

    @Test fun `the Old Front Line's own trenches are Trench sections for both sides p93`() {
        val b = Maps.board(Battlefields.oldFrontLine)
        for (enemyLeft in listOf(true, false)) {
            val outside = b.raidSections(enemyLeft).filter { s -> s.all { it.x in b.fieldLeft + b.zoneDepth..b.fieldRight - b.zoneRight } }
            assertTrue(outside.isNotEmpty(), "enemy on the left: $enemyLeft")
            for (s in outside) {
                assertTrue(s.size >= 6 && s.all { b.at(it) == Terrain.TRENCH && b.groundAt(it) < 0 }, "$s")
                assertTrue(s.zipWithNext().all { (p, q) -> cheb(p, q) == 1 && (p.x == q.x || p.y == q.y) }, "$s")
                assertTrue(s.all { it.x == s[0].x } || s.all { it.y == s[0].y }, "$s")
            }
        }
        // a run goes on where the two pieces of the trenches meet, between rows 16 and 17
        for (enemyLeft in listOf(true, false)) assertTrue(b.raidSections(enemyLeft).any { s -> s.size == 8 && s.any { it.y == 16 } && s.any { it.y == 17 } && s.all { it.x == s[0].x } }, "enemy on the left: $enemyLeft")
        // 5" of trench is no section, 6" is
        assertEquals(emptyList(), Maps.straightRuns((0..4).map { Pos(3, it) }.toSet()))
        assertEquals(listOf((0..5).map { Pos(3, it) }), Maps.straightRuns((0..5).map { Pos(3, it) }.toSet()))
    }

    @Test fun `there are six places and six battlefields, and each scenario's own table is a place built for it`() {
        assertEquals(archetype.keys.toList(), Maps.places.map { it.id })
        for (l in Maps.places) assertTrue(l in Maps.all && Maps.byId(l.id) === l, l.id)
        assertEquals(mapOf("skirmish" to "town-square", "I" to "crossroads", "II" to "command-post", "VII" to "train-station", "IX" to "canal-docks", "XI" to "broken-fort", "XII" to "factory"),
            Scenario.all.filter { Maps.byId(it.mapId!!) in Maps.places }.associate { it.id to it.mapId })
        // the scenario a place is the home of comes first, its other scenarios after; XII allows every archetype (p.98)
        for (sc in Scenario.all - Scenario.VII) assertTrue(Maps.madeFor(sc.id).first().madeFor.first() == sc.id, sc.id)
        // III has a table of its own (SCENARIOS-31); VII (either archetype, p.89) has no place of its own yet
        assertEquals(listOf("pilgrim-shrine"), Maps.madeFor("III").map { it.id }); assertEquals(listOf("town-square", "train-station"), Maps.madeFor("VII").map { it.id })
        for (sc in Scenario.all) for (l in Maps.madeFor(sc.id)) assertEquals(null, sc.misfit(l), "${sc.id} on ${l.id}")
        assertEquals(listOf("town-square", "train-station", "mine-crater", "factory", "tank-graveyard"), Maps.madeFor("skirmish").map { it.id })
        for (l in Maps.places) assertTrue("XII" in l.madeFor, l.id)
        for (gone in listOf("gallows-redoubt", "cinder-shelf", "barracks-row", "shattered-abbey", "forward-saps", "crossing-saps", "broken-manors", "five-summits")) assertEquals(null, Maps.byId(gone), gone)
    }

    /** SCENARIOS-17 (Christian, 2026-12-23): smoke comes from a Smokescreen alone, though Rulebook p.32 suggests it for No Man's Land. */
    @Test fun `no table of the collection has smoke`() {
        for (l in Maps.all) assertEquals(emptySet(), smokeCells(Maps.board(l)), l.id)
    }

    @Test fun `each place passes the validator for every base size p77`() {
        for (l in withShrine) {
            val r = MapValidator.validate(l)
            assertTrue(r.hardPass, "${l.id}: ${r.hardFailures.map { it.id + ": " + it.message }}")
            assertEquals(emptyList(), r.checks.filter { it.id.startsWith("route-") && !it.passed }.map { it.id }, l.id)
            for (id in listOf("zone-exit", "no-unreachable-cells", "deck-room", "trench-clear", "two-levels")) assertTrue(r.checks.first { it.id == id }.passed, "${l.id}: $id")
        }
    }

    /** The validator's routes count a wall as passable: these are walked with a base's true room, on flat, stair or deck, over nothing higher than 1". */
    @Test fun `two ways or more lead over each place for a 60 mm base and three for a 32 mm one p29`() {
        for (l in withShrine) {
            val b = Maps.board(l)
            for ((mm, least) in listOf(60 to 2, 32 to 3)) {
                val map = b.clearanceFor(mm, if (mm == 60) TestShared.data.models.values.filter { it.baseMm == 60 }.maxOf { it.heightMm } else 0)
                fun free(p: Pos) = b.onBattlefield(p) && b.passable(p) && b.at(p) != Terrain.DANGEROUS && b.obstacleAt(p) <= 1 && map.passesIn(p)
                val ways = listOf(0..14, 9..26, 21..35).count { band ->
                    val q = ArrayDeque(band.map { Pos(b.fieldLeft + 2, it) }.filter(::free)); val seen = q.toHashSet(); var over = false
                    while (q.isNotEmpty() && !over) {
                        val c = q.removeFirst(); over = c.x >= b.fieldRight - 3
                        for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) for (up in 0..1) {
                            val n = Pos(c.x + dx, c.y + dy, up)
                            if (n.y in band && n !in seen && (up == 0 || n in b.decks) && free(n) && Math.abs(map.height(n) - map.height(c)) <= 1 && map.passesBetween(c, n)) { seen += n; q += n }
                        }
                    }
                    over
                }
                assertTrue(ways >= least, "${l.id}: $ways ways for $mm mm")
            }
        }
    }

    @Test fun `neither zone sees into the other from its floor`() {
        for (l in withShrine) {
            val b = Maps.board(l)
            fun column(x: Int) = (0 until b.height).map { Pos(x, it) }.filter { b.passable(it) }
            val left = b.fieldLeft + b.zoneDepth - 1; val right = b.fieldRight - b.zoneDepth + 1
            for (p in column(left)) for (q in column(right)) assertTrue(!b.hasLos(p, q), "${l.id}: $p sees $q")
        }
    }

    @Test fun `each place has a 3 inch level and a 5 inch one, and every raised floor is reached without a climb p29`() {
        val data = TestShared.data
        for (l in withShrine) {
            val b = Maps.board(l)
            val tops = platforms(b)
            val heights = tops.map { b.groundAt(it.first()) }.toSet()
            // the Mine Crater and (since APP-299) the Tank Graveyard have no floor so wide: the spoil heap is a ridge 2" x 4" at 5", its dugout roof has a parapet, so their tops are looked at one by one
            assertTrue((5 in heights || l.id in setOf("mine-crater", "tank-graveyard")) && MapValidator.raisedLevels(b).containsAll(listOf(3, 5)), "${l.id}: platforms at $heights, levels ${MapValidator.raisedLevels(b)}")
            val probe = ModelState(0, 0, 0, data.model("janissary"), Pos(b.fieldLeft + 1, b.height / 2))
            val reach = GameState(data, b, listOf(probe), 4, TestShared.cache).probeReach(probe, 999, true) { b.passable(it) }
            for (t in tops) assertTrue(t.any { it in reach }, "${l.id}: the platform at ${t.first()}")
            for ((id, h) in when (l.id) { "mine-crater" -> listOf("heap" to 5, "dugout" to 3); "tank-graveyard" -> listOf("heap" to 5); else -> emptyList() }) {
                val top = b.features.single { it.id == id }.cells.filter { b.groundAt(it) == h && b.obstacleAt(it) == 0 }
                assertTrue(top.size >= 8 && top.all { it in reach }, "$id: ${top.count { it in reach }} of ${top.size} reached")
            }
            for (f in b.features) f.cells.filter { it.up == 1 }.let { deck -> assertTrue(deck.isEmpty() || deck.any { it in reach }, "${l.id}: the upper floor of ${f.id}") }
            // a trench's corridors are of any length (p.31)
            assertTrue(l.placements.all { it.piece.featureKind == FeatureKind.TRENCH_CORRIDOR || maxOf(it.piece.w, it.piece.h) <= 12 }, "${l.id}: a piece over 12\"")
        }
    }

    @Test fun `only the tables of I and II and XI have objective pieces, on the book's spots and protected in two ways or more p79 p80 p97`() {
        for (l in Maps.places) {
            val b = Maps.board(l)
            if ("II" in l.madeFor) {
                val pieces = b.objectiveFeatures; val spots = listOf(Pos(18, 8), Pos(18, 28), Pos(11, 18), Pos(25, 18))
                assertEquals(spots.map { b.fromLayout(it) }.toSet(), pieces.map { it.objectiveMarker }.toSet(), l.id)
                val how = pieces.map { MapValidator.protectionOf(b.layoutView(), b.layoutView().features.first { f -> f.id == it.id }) }
                assertTrue(how.all { it != null } && how.toSet().size >= 2, "${l.id}: $how")
                assertEquals(3, pieces.count { it.kind == FeatureKind.RUINED_BUILDING }, "${l.id}: ruined buildings, and the signal post's sandbags")
                assertEquals(null, Scenario.II.misfit(l)); assertTrue(Scenario.I.misfit(l) != null, "${l.id} is not for I"); continue
            }
            if ("XI" in l.madeFor) {
                // p.97: the pieces cover the book's spots, 5" or more tall and the middle one tallest; a marker stands anywhere on its piece
                val spots = listOf(Pos(18, 18), Pos(10, 10), Pos(26, 10), Pos(10, 26), Pos(26, 26)).map { b.fromLayout(it) }
                assertEquals(5, b.objectiveFeatures.size, l.id)
                val over = spots.map { s -> b.objectiveFeatures.single { s in it.cells } }
                assertEquals(5, over.toSet().size, l.id); for (f in over) assertTrue(f.objectiveMarker in f.cells, "${l.id}: ${f.id}")
                val tall = over.map { f -> f.cells.maxOf { b.groundAt(it) } }
                assertTrue(tall.all { it >= 5 } && tall.drop(1).all { it < tall[0] }, "${l.id}: $tall")
                assertEquals(null, Scenario.XI.misfit(l)); continue
            }
            if ("I" !in l.madeFor) { assertEquals(0, b.objectiveFeatures.size, l.id); assertTrue(Scenario.I.misfit(l) != null, "${l.id} is not for I"); continue }
            assertEquals(5, b.objectiveFeatures.size, l.id)
            val kinds = b.objectiveFeatures.map { MapValidator.protectionOf(b.layoutView(), b.layoutView().features.first { f -> f.id == it.id }) }
            assertTrue(kinds.all { it != null } && kinds.toSet().size >= 2, "${l.id}: $kinds")
            assertTrue(b.objectiveFeatures.any { it.objectiveMarker == b.fromLayout(Pos(18, 18)) }, "${l.id}: the middle objective")
            for (spot in Maps.BOOK_OBJECTIVES) assertTrue(b.objectiveFeatures.any { cheb(it.objectiveMarker!!, b.fromLayout(spot)) <= 2 }, "${l.id}: no marker near $spot")
        }
        // the Villa too has a piece on each of its four spots (p.80)
        val villa = Maps.board(Places.villa)
        for (spot in listOf(Pos(18, 8), Pos(18, 28), Pos(11, 18), Pos(25, 18))) assertTrue(villa.featureAt(villa.fromLayout(spot)) != null, "$spot")
    }

    @Test fun `each place meets its archetype's piece counts p32`() {
        assertEquals(emptyMap(), noMansLandMisses(Maps.board(Battlefields.pilgrimShrine)))   // III is played on No Man's Land (p.81)
        for (l in Maps.places) {
            val b = Maps.board(l)
            val ruins = count(b) { it.kind == FeatureKind.RUINED_BUILDING || it.kind == FeatureKind.RUINED_CORNER }
            when (archetype.getValue(l.id)) {
                "No Man's Land" -> assertEquals(emptyMap(), noMansLandMisses(b) - "trenches", "${l.id}: ${noMansLandCounts(b)}")
                "Decimated Ruins" -> assertTrue(ruins >= 6, "${l.id}: $ruins ruined buildings")
                else -> {
                    assertEquals(0, ruins, "${l.id}: p.32 lists no ruined buildings")
                    // a trench runs from one edge to the opposite edge (the top and the bottom), dug in the strip
                    val trench = b.features.filter { it.kind == FeatureKind.TRENCH_CORRIDOR && !Maps.isZoneTrench(it) }.flatMap { b.trenchCells(it) }.toSet()
                    val start = trench.filter { it.y == 0 }
                    val seen = start.toHashSet(); val q = ArrayDeque(start)
                    while (q.isNotEmpty()) { val c = q.removeFirst(); for (n in b.neighbors(c)) if (n in trench && seen.add(n)) q += n }
                    assertTrue(seen.any { it.y == b.height - 1 }, "${l.id}: no trench from the top edge to the bottom edge")
                    assertTrue(trench.all { b.groundAt(it) < 0 }, "${l.id}: the trench is dug (SCENARIOS-10)")
                }
            }
        }
    }

    /**
     * A deck of a table (MOVE-17 P7), in layout coordinates: the ground it is entered from, its first and last cell, the ground it leads to, and a spot under it
     * where a 32mm model stands (null where the gap under it is too narrow or a wall).
     */
    private class Crossing(val table: String, val id: String, val from: Pos, val first: Pos, val last: Pos, val to: Pos, val under: Pos?)
    private fun d(x: Int, y: Int) = Pos(x, y, 1)
    private val crossings = listOf(
        Crossing("villa", "doors", Pos(17, 11), d(17, 12), d(18, 12), d(18, 13), null),                     // from the terrace through the wall to the upper floor
        Crossing("factory", "gantry", d(18, 12), d(18, 13), d(18, 18), d(18, 19), Pos(18, 15)),               // from hall to hall, over the lane
        Crossing("train-station", "footbridge", Pos(15, 16), d(16, 16), d(22, 16), Pos(23, 16), Pos(18, 16)),
        Crossing("canal-docks", "gates-1", Pos(15, 21), d(16, 21), d(18, 21), Pos(19, 21), Pos(17, 21)),
        Crossing("canal-docks", "gates-2", Pos(15, 3), d(16, 3), d(18, 3), Pos(19, 3), Pos(17, 3)),
        Crossing("canal-docks", "barge-1", Pos(15, 16), d(16, 16), d(18, 16), Pos(19, 16), Pos(17, 14)),
        Crossing("canal-docks", "barge-2", Pos(15, 29), d(16, 29), d(18, 29), Pos(19, 29), Pos(17, 30)),
        Crossing("old-front-line", "boards-1", Pos(10, 16), d(11, 16), d(12, 16), Pos(13, 16), Pos(11, 16)),
        Crossing("old-front-line", "boards-2", Pos(8, 21), d(9, 21), d(10, 21), Pos(11, 21), Pos(9, 21)),
        Crossing("old-front-line", "boards-3", Pos(19, 3), d(20, 3), d(21, 3), Pos(22, 3), Pos(20, 3)),
        Crossing("old-front-line", "boards-4", Pos(21, 10), d(22, 10), d(23, 10), Pos(24, 10), Pos(22, 10)),
        Crossing("old-front-line", "boards-5", Pos(19, 23), d(20, 23), d(21, 23), Pos(22, 23), Pos(20, 23)),
        Crossing("old-front-line", "boards-6", Pos(16, 26), d(16, 27), d(16, 28), Pos(16, 29), Pos(16, 27)),
        Crossing("old-front-line", "boards-7", Pos(10, 7), d(11, 7), d(12, 7), Pos(13, 7), Pos(11, 7)),
    )

    @Test fun `every bridge, barge and lock gate is walked from end to end with no Climb and no Fall, and stood under p15 p20 p29`() {
        val data = TestShared.data; val bad = ArrayList<String>()
        for (l in Maps.places) {
            val b = Maps.board(l); val mine = crossings.filter { it.table == l.id }
            assertEquals(mine.map { it.id }.toSet(), b.features.filter { f -> f.kind != FeatureKind.RUINED_BUILDING && f.cells.any { it.up == 1 } }.map { it.id }.toSet(), "${l.id}: its decks")
            val m = ModelState(0, 0, 0, data.model("janissary"), Pos(b.fieldLeft + 1, b.height / 2))
            val g = GameState(data, b, listOf(m, ModelState(1, 1, 0, data.model("janissary"), Pos(b.fieldRight - 1, 0))), 5, TestShared.cache, ArrayList())
            g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(m)
            for (c in mine) {
                val stops = listOf(c.from, c.first, c.last, c.to).map(b::fromLayout)
                for ((p, q) in stops.zipWithNext()) if (p != q) {
                    m.pos = p
                    val plan = g.movePlanH(m, q, budget = 1200)
                    val tests = plan?.let { g.routeTests(m, it, dash = false) }
                    val falls = plan?.let { r -> (listOf(p) + r.cells).zipWithNext().filter { (x, y) -> g.falls(x, y, m) } }
                    if (plan == null || tests!!.isNotEmpty() || falls!!.isNotEmpty()) bad += "${l.id} ${c.id}: $p -> $q: route ${plan?.cells}, tests $tests, falls $falls"
                }
                if (c.under != null && !b.clearanceFor(32, m.def.heightMm).stopsIn(b.fromLayout(c.under))) bad += "${l.id} ${c.id}: no room under it at ${c.under}"
            }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    /** SCENARIOS-21: a canal and its basin are one trench, 3" wide along the canal and along the basin. */
    @Test fun `a canal with a basin is measured across its own run at every turn`() {
        for (turn in 0..3) {
            val b = Maps.board(MapLayout("t", "T", 36, 36, listOf(Placement(TerrainPieces.canalSideBasin().turned(turn), 12, 12, single = true)), zone = 0))
            assertEquals(setOf(3), MapValidator.trenchWidths(b, b.features.single()).toSet(), "turned $turn")
        }
    }

    // ---------- SCENARIOS-33: each place in its own look; scatter is decoration and ignored by the rules (Rulebook p.31) ----------
    private val restyled = Maps.places.filter { it.id in setOf("crossroads", "villa", "town-square", "factory", "train-station", "canal-docks") }

    @Test fun `each real place has a setting and a ground of its own, and every building a dress`() {
        assertEquals(6, restyled.map { it.setting }.toSet().size); assertTrue(restyled.none { it.setting == Setting.PLAIN })
        val looks = (restyled + Battlefields.all).map { it.setting }.distinct().map { s -> tc.engine.play.TableLook.of(Maps.board(Maps.places.first().with(setting = s)))!! }
        assertEquals(looks.size, looks.map { it.a.surface }.toSet().size, "no two share a ground")
        for (l in restyled) for (f in Maps.board(l).features) if (f.kind == FeatureKind.RUINED_BUILDING) assertTrue(f.dress != null, "${l.id}: ${f.name} at ${f.x},${f.y}")
    }

    @Test fun `a real place plays the same with its look and without`() {
        for (l in restyled) {
            val b = Maps.board(l); val bare = Maps.board(l.with(setting = Setting.PLAIN))
            for (y in 0 until b.height) for (x in 0 until b.width) for (up in if (Pos(x, y, 1) in bare.decks || Pos(x, y, 1) in b.decks) 0..1 else 0..0) {
                val p = Pos(x, y, up); val why = "${l.id} $p"
                assertEquals(bare.at(p), b.at(p), why); assertEquals(bare.groundAt(p), b.groundAt(p), why); assertEquals(bare.obstacleAt(p), b.obstacleAt(p), why); assertEquals(bare.lookAt(p), b.lookAt(p), why)
            }
            assertEquals(bare.ladders, b.ladders, l.id); assertEquals(bare.features.map { it.objectiveMarker }, b.features.map { it.objectiveMarker }, l.id)
            assertEquals(bare.features.map { it.cells }, b.features.map { it.cells }, "${l.id}: pieces and decks")
            assertTrue(b.features.none { it.kind == FeatureKind.SMOKE }, l.id)
        }
    }

    @Test fun `at least eight kinds of things lie about each real place, clear of markers, ladders and rough ground`() {
        for (l in restyled) {
            val b = Maps.board(l); val s = tc.engine.play.TableScatter.of(b); val marks = b.features.mapNotNull { it.objectiveMarker?.flat }
            assertTrue(s.placed.map { it.first }.toSet().size >= 8, "${l.id}: ${s.placed.map { it.first }.toSet()}")
            for ((n, p) in s.placed) {
                val why = "${l.id}: $n at $p"
                assertTrue(p !in marks && p !in b.ladders && b.obstacleAt(p) == 0, why)
                assertTrue(b.at(p) != Terrain.DIFFICULT && b.at(p) != Terrain.DANGEROUS, why)
            }
        }
    }
}
