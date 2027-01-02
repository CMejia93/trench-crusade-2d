package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.Surface
import tc.engine.play.TableMeshes
import tc.engine.play.WholePiece
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SCENARIOS-29 P0: the pieces of a battlefield (Rulebook p.28-32) and the ground torn open below the table that is no trench. */
class BattlefieldPiecesTest {
    private val data = TestShared.data
    private val at = 8                                                    // where the piece stands on its table
    private fun layout(p: Piece, vararg more: Placement) = MapLayout("p", "P", p.w + 2 * at, p.h + 2 * at, listOf(Placement(p, at, at, single = true, id = "p")) + more, zone = 0, mirror = false)
    private fun alone(p: Piece) = Maps.board(layout(p))
    private fun Board.all() = (0 until width).flatMap { x -> (0 until height).map { Pos(x, it) } }
    private fun game(b: Board, id: String, from: Pos): GameState =
        GameState(data, b, listOf(ModelState(0, 0, 0, data.model(id), from)), 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)) }
    /** The model [id]'s way from [from] to [to], and the names of the rolls it takes. */
    private fun way(b: Board, id: String, from: Pos, to: Pos): List<String>? {
        val g = game(b, id, from); val m = g.models[0]
        return g.movePlanH(m, to, false, 9900)?.let { g.routeTests(m, it, dash = false).map { (l, _) -> "$l" } }
    }
    private val big = data.models.values.first { it.baseMm == 60 && "FLY" !in it.keywords }.id
    private val man = data.models.values.first { it.baseMm == 32 && "FLY" !in it.keywords }.id

    private val tops = listOf(BattlefieldPieces.tallLandship(), BattlefieldPieces.spoilHeap(), BattlefieldPieces.strongpoint())

    /** Rulebook p.29 (a second level at 5" or more) and p.15 (Model Placement): the biggest bases stand on top of each, whichever way it is turned. */
    @Test fun aSixtyMillimetreBaseStandsOnEveryRoofAndTop() {
        for (flat in tops) for (t in 0..3) {
            val b = alone(flat.turned(t)); val map = b.clearanceFor(60)
            assertEquals(5, b.all().maxOf { b.groundAt(it) }, flat.name)
            assertTrue(b.all().any { b.groundAt(it) == 5 && b.obstacleAt(it) == 0 && map.stopsIn(it) && map.height(it).toDouble() == 5.0 }, "${flat.name} turned $t")
        }
        for (w in 5..6) for (t in 0..3) {
            val b = alone(BattlefieldPieces.pillbox(w).turned(t)); val map = b.clearanceFor(60)
            assertTrue(b.decks.values.all { it.h == 3 }); assertTrue(b.decks.keys.any { map.stopsIn(it) }, "pillbox $w turned $t")
        }
    }

    /** APP-299: a landship no higher than a tank: 2" hides a man on the ground (p.19), nobody stands on it, and its guns' sponsons are 1" of it on each side. */
    @Test fun aLandshipIsAsLowAsATank() {
        val p = BattlefieldPieces.landship(); val b = alone(p)
        assertEquals(8 to 6, p.w to p.h); assertTrue(p.cells.values.all { it.t == Terrain.BLOCKER && it.ob == 2 && it.h == 0 && !it.look.standable }); assertEquals(40, p.cells.size); assertTrue(b.ladders.isEmpty())
        assertFalse(b.hasLos(Pos(at + 4, 2), Pos(at + 4, at + 8))); assertTrue(b.targetInCover(Pos(at + 4, 2), Pos(at + 4, at + 6), 25))
    }

    /** Rulebook p.19: ladders, rungs and rugged faces are climbed as Open terrain; a slope of 1" steps is walked. Nobody rolls to get up. */
    @Test fun everyTopIsReachedWithoutARoll() {
        for (flat in tops) for (t in 0..3) for (id in listOf(man, big)) {
            val b = alone(flat.turned(t)); val map = b.clearanceFor(data.model(id).baseMm)
            // the shortest way to a spot by a sheer side may be a Risky Climb: there is one, to the top by the ladder, the track or the slope, that is not
            val up = b.all().filter { b.groundAt(it) == 5 && b.obstacleAt(it) == 0 && map.stopsIn(it) }.associateWith { to -> listOf(Pos(2, 2), Pos(b.width - 3, 2), Pos(2, b.height - 3), Pos(b.width - 3, b.height - 3)).map { way(b, id, it, to) } }
            assertTrue(up.isNotEmpty() && up.values.any { ways -> ways.any { it != null && it.isEmpty() } }, "${flat.name} turned $t, $id: $up")
        }
        for (w in 5..6) for (t in 0..3) {
            val b = alone(BattlefieldPieces.pillbox(w).turned(t))
            val from = listOf(Pos(2, 2), Pos(b.width - 3, 2), Pos(2, b.height - 3), Pos(b.width - 3, b.height - 3))
            assertTrue(b.decks.keys.filter { b.clearanceFor(32).stopsIn(it) }.any { roof -> from.any { way(b, man, it, roof)?.isEmpty() == true } }, "pillbox $w turned $t")
        }
    }

    /** Rulebook p.30: a pillbox is a ruined building with two ways in, 3" walls, and slits a shot goes out through; the wall beside one stops it. */
    @Test fun aShotGoesOutThroughALoophole() {
        for (w in 5..6) {
            val p = BattlefieldPieces.pillbox(w); val b = alone(p)
            assertEquals(FeatureKind.RUINED_BUILDING, p.featureKind)
            assertEquals(setOf(1, 3), p.cells.values.filter { it.look == Look.MASONRY }.map { it.ob }.toSet())
            val slits = p.cells.filterValues { it.look == Look.MASONRY && it.ob == 1 }.keys
            assertTrue(slits.any { it.y == 0 }, "a slit looks to the front")
            for (s in slits.filter { it.y == 0 }) {
                assertTrue(b.hasLos(Pos(at + s.x, at + 1), Pos(at + s.x, 2)) && b.hasLos(Pos(at + s.x, 2), Pos(at + s.x, at + 1)), "$w: through the slit at $s")
                assertTrue(b.targetInCover(Pos(at + s.x, 2), Pos(at + s.x, at + 1)), "$w: the man at the slit is in Cover")
            }
            assertFalse(b.hasLos(Pos(at + 1, at + 3), Pos(at + 1, at + 11)) && b.hasLos(Pos(at + w - 2, at + 1), Pos(at + w + 5, at + 1)), "$w: walls stop it")
        }
    }

    /** A field gun 2" high in sandbags 1" high (p.19: Cover, no sight blocked), open at the back, bare floor for a marker with sandbags on its four sides. */
    @Test fun aGunPitIsOpenAtTheBack() {
        for (w in 5..6) {
            val p = BattlefieldPieces.fieldGunPit(w); val b = alone(p)
            assertEquals(2, p.cells.values.filter { it.look == Look.GUN }.maxOf { it.ob }); assertTrue(p.cells.values.all { it.t == Terrain.OPEN || it.t == Terrain.COVER })
            assertTrue((1..3).all { p.cells.getValue(Pos(0, it)).ob == 0 }, "the back is open")
            assertEquals(emptyList(), way(b, man, Pos(2, at + 2), Pos(at + p.w - 3, at + 3)))
            assertTrue(b.hasLos(Pos(at + 1, at + 3), Pos(at + p.w + 5, at + 3)), "over the sandbags")
        }
    }

    /** Rulebook p.19: 3" trunks block sight and give Cover; p.29: a felled tree is Difficult and hides nobody. */
    @Test fun treesStandingAndFelled() {
        val b = alone(BattlefieldPieces.shatteredTrunk(true))
        assertFalse(b.hasLos(Pos(at + 1, 2), Pos(at + 1, at + 8))); assertFalse(Look.TRUNK.standable)
        assertTrue(BattlefieldPieces.shatteredTrunk(true).cells.values.all { it.t == Terrain.BLOCKER && it.ob == 3 })
        for (n in listOf(5, 7)) assertTrue(BattlefieldPieces.felledTree(n).cells.let { c -> c.size == 2 * n && c.values.all { it.t == Terrain.DIFFICULT && it.ob == 0 } })
    }

    /** Rulebook p.30 (linear terrain up to 1"): a row of tank traps is crossed as Open, and gives Cover. */
    @Test fun tankTrapsAreCrossedAsOpen() {
        for (n in listOf(3, 5, 7)) {
            val p = BattlefieldPieces.tankTraps(n); val b = alone(p)
            assertEquals((0 until n step 2).map { Pos(0, it) }.toSet(), p.cells.keys); assertTrue(p.cells.values.all { it.ob == 1 })
            for (y in 0 until n) for (id in listOf(man, big)) {
                val g = game(b, id, Pos(at - 3, at + y)); val plan = assertNotNull(g.movePlanH(g.models[0], Pos(at + 3, at + y), false, 9900))
                assertEquals(6, plan.cost, "row $y of $n, $id: 6\" straight over"); assertEquals(emptyList(), g.routeTests(g.models[0], plan, dash = false).toList())
            }
            assertTrue(b.targetInCover(Pos(2, at), Pos(at + 1, at), 25)); assertTrue(b.hasLos(Pos(2, at), Pos(at + 1, at)))
        }
        assertFalse(Look.TANK_TRAP.standable)
    }

    /** Rulebook p.20 (a step of up to 1" is Open) and p.31: down into the crater and out of it on every side, whatever the base, with no Climb and no roll. */
    @Test fun aModelWalksOutOfTheCraterOnEverySide() {
        for (n in listOf(12, 9)) for (t in 0..3) {
            val p = BattlefieldPieces.greatCrater(n).turned(t); val b = alone(p); val mid = Pos(at + n / 2, at + n / 2)
            assertEquals(-3, b.groundAt(mid)); assertTrue(p.cells.values.none { it.t == Terrain.TRENCH })
            for (id in listOf(man, big)) for (out in listOf(Pos(mid.x, at - 3), Pos(mid.x, at + n + 2), Pos(at - 3, mid.y), Pos(at + n + 2, mid.y))) {
                assertEquals(emptyList(), way(b, id, mid, out), "$n turned $t, $id out to $out"); assertEquals(emptyList(), way(b, id, out, mid), "$n turned $t, $id in from $out")
            }
            // no two cells that touch, corners too, are more than 1" apart below the lip
            for ((q, c) in p.cells) if (c.h < 0) for (dx in -1..1) for (dy in -1..1) assertTrue(abs((p.cells[Pos(q.x + dx, q.y + dy)]?.h ?: 0) - c.h) <= 1, "$q")
            assertTrue(p.cells.values.count { it.h == -3 } >= (if (n == 12) 24 else 5))
        }
    }

    /** Rulebook p.19: the crater's floor is out of sight of the table round it, its lip gives Cover. */
    @Test fun theCratersFloorIsHiddenFromTheTable() {
        val b = alone(BattlefieldPieces.greatCrater()); val floor = b.all().filter { b.groundAt(it) == -3 }
        fun sees(q: Pos, f: Pos) = GameState(data, b, listOf(ModelState(0, 0, 0, data.model(man), q), ModelState(1, 1, 0, data.model(man), f)), 5, TestShared.cache, ArrayList()).let { it.sees(it.models[0], it.models[1]) }
        // 8" from the edge, on every side: the near side of the floor and its middle cannot be seen; from the very lip they can
        for (f in floor) for (i in 0 until b.width step 3) {
            if (f.x - at <= 6) assertFalse(sees(Pos(0, i), f), "row $i sees $f"); if (f.y - at <= 6) assertFalse(sees(Pos(i, 0), f), "column $i sees $f")
            if (at + 11 - f.x <= 6) assertFalse(sees(Pos(b.width - 1, i), f), "row $i sees $f"); if (at + 11 - f.y <= 6) assertFalse(sees(Pos(i, b.height - 1), f), "column $i sees $f")
        }
        assertTrue(sees(Pos(at + 6, at), Pos(at + 6, at + 6)), "from the gap in the lip")
        assertTrue(floor.all { b.hasLos(floor.first(), it) })
        assertTrue(b.features.single().cells.count { b.obstacleAt(it) == 1 } >= 12, "a lip to shelter behind")
    }

    /** The validator's checks with ground below the table that is no trench: its steps are no flat ground, all of it is reached, it needs no clear ground and is no trench. */
    @Test fun theValidatorKnowsGroundBelowTheTable() {
        fun table(vararg pl: Placement) = MapValidator.validate(MapLayout("c", "C", 36, 36, pl.toList(), mirror = false))
        fun failed(r: MapQualityReport) = r.checks.filter { !it.passed }.map { it.id }.toSet()
        val crater = Placement(BattlefieldPieces.greatCrater(), 12, 12, single = true, id = "c")
        val clean = failed(table(crater)); val asked = setOf("second-level", "trench-clear", "no-unreachable-cells", "no-overlap", "trench-dug", "deck-room", "zones-connected")
        assertEquals(emptySet(), clean intersect asked); assertTrue(clean.none { it.startsWith("trench-") || it.startsWith("legacy") }, "$clean")
        // a trench dug up to its lip, as the mine cut it, and a piece standing in it
        assertEquals(emptySet(), failed(table(crater, Placement(TerrainPieces.dugTrenchV(8, 2), 17, 4, single = true, id = "t"))) intersect asked)
        assertTrue(MapEdit.place(MapLayout("c", "C", 36, 36, listOf(crater), mirror = false), TerrainPieces.crates(), 17, 17) is EditResult.Refused)
        // flat ground 1" or 2" down is refused; 3" down is a floor
        fun pit(deep: Int) = Placement(Canvas(4, 4).also { it.rect(0, 0, 4, 4, Terrain.OPEN, -deep) }.build("Pit", kind = FeatureKind.CRATER_FIELD), 16, 16, single = true, id = "pit")
        for (d in 1..2) assertTrue("second-level" in failed(table(pit(d))), "$d\" down"); assertFalse("second-level" in failed(table(pit(3))))
    }

    /** What a piece is drawn as goes with it: turned, saved in a file, on the board; and the two surfaces are the ones the pieces and paving ask for. */
    @Test fun thePiecesKeepWhatTheyAreDrawnAs() {
        val drawn = setOf(Dress.PILLBOX, Dress.FELLED_TREE, Dress.LANDSHIP_WRECK, Dress.SPOIL, Dress.STRONGPOINT, Dress.GUN_PIT)
        for (p in BattlefieldPieces.all) for (t in 0..3) {
            val l = layout(p.turned(t)); val back = MapIo.fromJson(MapIo.toJson(l)).placements.single().piece
            assertEquals(p.dress to p.floor, back.dress to back.floor, p.name); assertEquals(p.turned(t).cells, back.cells)
            val b = Maps.board(l); TableMeshes.build(b)
            if (p.dress in drawn) assertTrue(WholePiece.of(b).isNotEmpty(), "${p.name} has parts of its own")
        }
        val c = alone(BattlefieldPieces.greatCrater()); assertEquals(Surface.CHURNED, TableMeshes.fromAbove(c, Pos(at + 6, at + 6)).first)
        val b = alone(BattlefieldPieces.pillbox()); assertEquals(Surface.CONCRETE, TableMeshes.fromAbove(b, Pos(at + 2, at + 2)).first); assertEquals(Surface.CONCRETE, TableMeshes.deckSurface(b, Pos(at + 2, at + 2, 1)))
        val paved = Maps.board(MapLayout("s", "S", 36, 36, emptyList(), paving = listOf(Paving(Pavement.CONCRETE, 10, 10, 3, 3), Paving(Pavement.CHURNED, 20, 10, 3, 3)))).layoutView()
        assertEquals(Surface.CONCRETE to Surface.CHURNED, TableMeshes.fromAbove(paved, Pos(11, 11)).first to TableMeshes.fromAbove(paved, Pos(21, 11)).first)
    }
}
