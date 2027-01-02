package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.TableMeshes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * SCENARIOS-6 P2 (docs/plans/2026-12-20-scenarios-6-terrain-pieces.md): masonry walls, the ruined barracks, statues, more sandbags and debris, the redoubt.
 * Rulebook p.30 (Landmarks, Linear Terrain, Raised Ground, Ruined Buildings), p.19 (Climbing), p.20 (Moving Through Openings).
 */
class NewTerrainPiecesTest {
    private val data = TestShared.data

    /** A table with [piece] at (6, 6) and no twin, its zones 3" deep so no zone trench is dug. */
    private fun board(piece: Piece, w: Int = 30, h: Int = 24) = Maps.board(MapLayout("t", "t", w, h, listOf(Placement(piece, 6, 6, single = true)), zone = 3))

    private fun game(b: Board, vararg ms: Triple<Int, String, Pos>): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(models[0]) }
    }

    @Test fun `every new piece fits the 24in strip between the zones of a 36in table, and draws`() {
        for (p in TerrainPieces.scenarios6) {
            assertTrue(maxOf(p.w, p.h) <= 12, "${p.name} is ${p.w} x ${p.h}: at most 12\" across (p.30)")
            val b = board(p)
            assertTrue(TableMeshes.build(b).triangleCount > 0, p.name)
            for ((pos, c) in p.cells) if (c.t == Terrain.BLOCKER) assertTrue(c.look in setOf(Look.MASONRY, Look.TANK, Look.TRUCK), "${p.name} $pos: only masonry and wrecks block sight here")
        }
        val barracks = TerrainPieces.barracks()
        assertEquals(10 to 6, barracks.w to barracks.h)
        assertEquals(FeatureKind.RUINED_BUILDING, barracks.featureKind)
    }

    @Test fun `p30 p20 a window's 1in sill is seen over and crossed, the wall beside it is climbed`() {
        val p = TerrainPieces.windowWall(6)
        val b = board(p)                                     // the wall runs down column 6, rows 6-11; the window is rows 8-9
        assertEquals(1, b.obstacleAt(Pos(6, 8))); assertEquals(4, b.obstacleAt(Pos(6, 6)))
        assertTrue(b.hasLos(Pos(2, 8), Pos(10, 8)), "through the window")
        assertFalse(b.hasLos(Pos(2, 6), Pos(10, 6)), "not through the wall")
        val g = game(b, Triple(0, "janissary", Pos(4, 8))); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(8, 8), budget = 600))
        assertTrue(g.routeTests(m, plan, dash = false).isEmpty(), "a 1\" sill is crossed as Open terrain")
    }

    @Test fun `a firing step lets a model on it see over its 3in wall, and one on the ground not`() {
        val b = board(TerrainPieces.firingStepWall(6))       // wall in column 6, the 2" step in column 7
        assertEquals(2, b.heightAt(Pos(7, 8)))
        assertTrue(b.hasLos(Pos(7, 8), Pos(1, 8)), "from the step over the wall")
        assertFalse(b.hasLos(Pos(8, 8), Pos(1, 8)), "from the ground behind it, the wall hides the far side")
    }

    @Test fun `a rampart's walk is stood on at 3in and reached by its stairs`() {
        val p = TerrainPieces.rampart(6)
        val b = board(p)
        assertEquals(3, b.heightAt(Pos(6, 7))); assertTrue(b.standableAt(Pos(6, 7)))
        val g = game(b, Triple(0, "janissary", Pos(6, 15))); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(6, 10), budget = 600), "up the stairs at the south end")
        assertTrue(g.routeTests(m, plan, dash = false).isEmpty(), "stairs are Open terrain (p.19)")
    }

    @Test fun `the barracks' upper floor is at 3in, reached by stairs from inside`() {
        val b = board(TerrainPieces.barracks())               // the barracks covers columns 6-15, rows 6-11
        assertEquals(3, b.heightAt(Pos(7, 7)))
        val g = game(b, Triple(0, "janissary", Pos(12, 4))); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(8, 8), budget = 1200), "in at the north door and up the stairs")
        assertTrue(g.routeTests(m, plan, dash = false).isEmpty(), "no climb on the way")
    }

    @Test fun `p30 a statue is a Landmark, Impassable and sight-blocking, whatever its figure`() {
        for (fig in TerrainPieces.StatueFigure.entries) {
            val p = TerrainPieces.statue(fig, 2, 3, rubble = true)
            assertEquals(FeatureKind.LANDMARK, p.featureKind, fig.name)
            val b = board(p)
            assertFalse(b.passable(Pos(7, 7)), fig.name)
            assertFalse(b.hasLos(Pos(7, 3), Pos(7, 12)), "${fig.name} blocks sight")
        }
    }

    @Test fun `a sandbag ring has its gaps and its middle free for a marker, point-symmetric with two gaps`() {
        val ring = TerrainPieces.sandbagRing(7, 2)
        assertTrue(ring.isPointSymmetric)
        assertEquals(Terrain.OPEN, ring.cells.getValue(Pos(3, 3)).t)
        assertEquals(24 - 4, ring.cells.values.count { it.look == Look.SANDBAGS }, "two gaps of 2\"")
        assertEquals(24 - 6, TerrainPieces.sandbagRing(7, 3).cells.values.count { it.look == Look.SANDBAGS })
    }

    @Test fun `p30 a redoubt is 3in raised ground, its parapet climbed over and its gaps walked through`() {
        val p = TerrainPieces.redoubt(7)
        assertTrue(p.isPointSymmetric)
        val b = board(p)                                      // columns and rows 6-12, the marker cell (9, 9)
        assertEquals(3, b.heightAt(Pos(9, 9)))
        val g = game(b, Triple(0, "janissary", Pos(4, 8))); val m = g.models[0]
        val plan = assertNotNull(g.movePlanH(m, Pos(8, 8), budget = 900), "in through the west gap")
        assertTrue(g.routeTests(m, plan, dash = false).isEmpty(), "a 3\" side of raised ground is Open (p.30)")
        val g2 = game(b, Triple(0, "janissary", Pos(9, 4))); val m2 = g2.models[0]
        val over = assertNotNull(g2.movePlanH(m2, Pos(9, 8), budget = 900), "over the north parapet")
        assertEquals(listOf("RISKY CLIMB"), g2.routeTests(m2, over, dash = false).map { it.first }, "sandbags on the rim: a 4\" climb")
    }

    @Test fun `rubble is stood on and Difficult round it, beams and the cart are crossed, not stood on`() {
        for (shape in 0..2) {
            val p = TerrainPieces.rubbleHeap(shape)
            assertTrue(p.cells.values.any { it.look == Look.DEBRIS } && p.cells.values.any { it.t == Terrain.DIFFICULT }, "shape $shape")
        }
        assertTrue(Look.DEBRIS.standable)
        for (look in listOf(Look.BEAMS, Look.CART, Look.BUNKS, Look.AMMO, Look.SHELLS, Look.TANK, Look.TRUCK, Look.GUN)) assertFalse(look.standable, "$look")
    }

    @Test fun `p19 p30 a wrecked tank blocks sight and is climbed over, a wrecked gun and a supply dump are Cover only`() {
        val b = board(TerrainPieces.wreckedTank())             // columns 6-9, rows 6-8
        assertFalse(b.hasLos(Pos(7, 3), Pos(7, 12)), "3\" of wreck hides a man behind it")
        assertTrue(b.targetInCover(Pos(7, 2), Pos(7, 9)) || b.targetInCover(Pos(7, 15), Pos(7, 5)), "Cover in contact with it")
        val gun = board(TerrainPieces.wreckedGun())
        assertTrue(gun.hasLos(Pos(7, 3), Pos(7, 12)), "a field gun's 2\" shield is cover, not a sight blocker")
        assertTrue(TerrainPieces.supplyDump().cells.values.all { it.t == Terrain.COVER })
    }

    private fun alone(p: Piece): Board = Maps.board(MapLayout("p", "P", p.w + 6, p.h + 6, listOf(Placement(p, 3, 3, single = true)), zone = 0))

    /** APP-299: what came off a wreck is drawn beside it and is no terrain: its cells are open ground. A broken cart is 1" high. */
    @Test fun whatLiesBesideAWreckIsDrawnOnly() {
        for (p in listOf(TerrainPieces.wreckedCart(), TerrainPieces.wreckedTank(), TerrainPieces.lightTank(), TerrainPieces.wagonOfStores(), TerrainPieces.wreckedGreatGun())) {
            val b = alone(p); val w = b.obstacleShapes.wholes.single()
            val beside = w.trim.filterIsInstance<ObstaclePart.Prism>().flatMap { it.near }.map { Pos(kotlin.math.floor(it.x).toInt(), kotlin.math.floor(it.z).toInt()) }.filter { it !in w.cells }.toSet()
            assertTrue(beside.isNotEmpty(), p.name)
            for (c in beside) { assertEquals(0, b.obstacleAt(c), "${p.name} at $c"); assertEquals(Terrain.OPEN, b.at(c)); assertEquals(null, b.obstacleShapes.at(c)) }
        }
        assertEquals(1, TerrainPieces.wreckedCart().let { p -> alone(p).let { b -> b.obstacleShapes.wholes.single().cells.maxOf { b.obstacleAt(it) } } })
    }

    /** APP-299: the gun of a gun deck stands in the middle of its front between sandbags, and a 6" deck keeps 3" x 3" clear behind it for a 60mm base. */
    @Test fun aGunDeckHasItsGunInTheMiddleOfItsFront() {
        for (w in 5..8) for (d in 3..6) {
            val b = alone(TerrainPieces.gunDeck(w, d)); val at = b.features.single().cells
            val gun = at.filter { b.lookAt(it) == Look.GUN }; val front = at.maxOf { it.x }
            assertTrue(gun.all { it.x == front }, "$w x $d"); assertEquals(at.minOf { it.y } + at.maxOf { it.y }, gun.minOf { it.y } + gun.maxOf { it.y }, "$w x $d")
            for (c in at.filter { it.x == front && it !in gun }) assertEquals(Look.SANDBAGS, b.lookAt(c), "$w x $d")
            if (w >= 6) assertTrue(at.any { c -> (0..2).all { i -> (0..2).all { j -> Pos(c.x + i, c.y + j).let { it in at && b.groundAt(it) == 3 && b.obstacleAt(it) == 0 } } } }, "$w x $d")
        }
    }

    /** APP-299: a machine gun in its pit has open ground before its barrel, out of the pit. */
    @Test fun aMachineGunFiresOutOfItsPit() {
        val b = alone(BattlefieldPieces.machineGunPit()); val gun = b.features.single().cells.filter { b.lookAt(it) == Look.GUN }.maxByOrNull { it.x }!!
        for (i in 1..3) assertEquals(0, b.obstacleAt(Pos(gun.x + i, gun.y)), "$i before it"); for (dy in listOf(-1, 1)) assertEquals(Look.SANDBAGS, b.lookAt(Pos(gun.x + 1, gun.y + dy)))
    }

    /** APP-299: an empty corner among the cells of a siege gun blocks no sight (Rulebook p.15). */
    @Test fun anEmptyCornerOfALargePieceBlocksNoSight() {
        val b = alone(TerrainPieces.wreckedGreatGun()); val w = b.obstacleShapes.wholes.single()
        val empty = w.cells.filter { b.obstacleShapes.at(it)!!.blocks.isEmpty() }
        assertTrue(empty.isNotEmpty()); for (c in empty) assertTrue(Sight.blocker(b, c.x + 0.1, c.y + 0.1, 0.5, c.x + 0.9, c.y + 0.9, 0.5) < 0, "$c")
    }
}
