package tc.engine.sim

import tc.engine.play.TableSprites
import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tabletop geometry (P1 of docs/tabletop-movement-v1.1.md): positions in hundredths of an inch, bases as discs, distances measured base to base.
 * Every case is built from a rule or an example printed in the V1.1 Digital Rulebook.
 */
class GeometryTest {
    private fun open(w: Int = 12, h: Int = 12) = Board(w, h, List(w * h) { Terrain.OPEN })
    private fun r(mm: Int) = Geometry.radius(mm)

    /** A board with the given cells set: `walls` impassable, `raised` ground heights, `trench` cells. */
    private fun board(w: Int = 12, h: Int = 12, walls: Set<Pos> = emptySet(), raised: Map<Pos, Int> = emptyMap(), trench: Set<Pos> = emptySet()): Board {
        val cells = List(w * h) { i -> val p = Pos(i % w, i / w); when (p) { in walls -> Terrain.WALL; in trench -> Terrain.TRENCH; else -> Terrain.OPEN } }
        val heights = List(w * h) { i -> raised[Pos(i % w, i / w)] ?: 0 }
        return Board(w, h, cells, heights)
    }

    // ---------- positions ----------

    @Test fun cellCentreRoundTrip() {
        val c = Pt.centreOf(Pos(3, 7))
        assertEquals(Pt(350, 750), c)
        assertEquals(Pos(3, 7), c.cell)
        assertEquals(Pos(3, 7), Pt(300, 799).cell)
        assertEquals(Pos(-1, -1), Pt(-1, -50).cell)
    }

    @Test fun distanceIsEuclideanNotChebyshev() {
        // a diagonal step of one cell is 1.41", not 1" as on the old grid
        assertEquals(Math.sqrt(2.0), Pt.centreOf(Pos(0, 0)).distTo(Pt.centreOf(Pos(1, 1))), 1e-9)
        assertEquals(6.0, Pt(0, 0).distTo(Pt(600, 0)), 1e-9)
    }

    /** Rulebook p.15, Fractions: a 9" Movement halved is 4.5" (distances keep their fractions). */
    @Test fun fractionsP15NineInchesHalvedIsFourAndAHalf() {
        assertEquals(450, Geometry.halve(Geometry.inches(9)))
        assertEquals(4.5, Geometry.toInches(Geometry.halve(Geometry.inches(9))), 1e-9)
    }

    // ---------- measuring between bases ----------

    /** Rulebook p.15, Measuring Distances and "In Contact": measure from the base; touching bases are in contact. */
    @Test fun contactP15BasesTouching() {
        val a = Pt(500, 500)
        val gap = r(25) + r(25)
        assertTrue(Geometry.inContact(a, r(25), Pt(500 + Math.round(gap * 100).toInt(), 500), r(25)))
        assertFalse(Geometry.inContact(a, r(25), Pt(500 + Math.round(gap * 100).toInt() + 5, 500), r(25)))
        assertEquals(0.0, Geometry.edgeDistance(a, r(50), Pt(600, 500), r(50)), 1e-9)   // overlapping bases measure 0
    }

    /** Rulebook p.15 "Within" and p.17-18: within 1" is measured between the nearest points of the bases. */
    @Test fun withinOneInchP15P18BaseToBase() {
        val a = Pt(500, 500)
        // two 25mm models with their centres 1.98" apart: the bases are 1.00" apart, so they are within 1"
        assertTrue(Geometry.engaged(a, r(25), Pt(698, 500), r(25)))
        assertFalse(Geometry.engaged(a, r(25), Pt(702, 500), r(25)))
        // two 32mm models two cells apart in a straight line: 2 - 1.26 = 0.74" apart, within 1" (the old grid said no)
        assertTrue(Geometry.engaged(Pt.centreOf(Pos(2, 2)), r(32), Pt.centreOf(Pos(4, 2)), r(32)))
    }

    /** Rulebook p.20, Measuring the Range: from the closest point of the attacker's base to the closest point of the target's base. */
    @Test fun rangeP20FromBaseEdges() {
        val pistol = 12.0
        val gap = r(25) + r(25)
        val shooter = Pt(100, 500)
        val inRange = Pt(100 + Math.round((12.0 + gap) * 100).toInt(), 500)
        val outOfRange = Pt(inRange.x + 2, 500)
        assertTrue(Geometry.within(shooter, r(25), inRange, r(25), pistol))
        assertFalse(Geometry.within(shooter, r(25), outOfRange, r(25), pistol))
        // Short and Long Range (p.21): half the range, also base to base
        assertTrue(Geometry.edgeDistance(shooter, r(25), inRange, r(25)) * 2 > pistol)
    }

    /** Rulebook p.24, BLAST X": the radius includes height, from the centre of the target's base to the closest point of the other base. */
    @Test fun blastP24IncludesHeight() {
        val centre = Pt(500, 500)
        val other = Pt(500 + 200 + Math.round(r(25) * 100).toInt(), 500)   // 2" from the centre to the edge of the other base
        assertTrue(Geometry.blastDistance(centre, 0.0, other, r(25), 2.0) <= 3.0)    // 2" across, 2" down: 2.83"
        assertFalse(Geometry.blastDistance(centre, 0.0, other, r(25), 3.0) <= 3.0)   // 2" across, 3" down: 3.61"
        assertEquals(2.0, Geometry.blastDistance(centre, 0.0, other, r(25), 0.0), 0.01)
    }

    // ---------- bases over terrain ----------

    @Test fun discCoverageAddsUpToTheBaseArea() {
        val cov = Geometry.coverage(Pt(550, 550), r(60))
        assertEquals(PI * r(60) * r(60), cov.values.sum(), 1e-3)
        // a 25mm base on a cell centre lies wholly inside its cell
        val small = Geometry.coverage(Pt.centreOf(Pos(4, 4)), r(25))
        assertEquals(setOf(Pos(4, 4)), small.keys)
    }

    /** SIM-57: the areas kept for one cell give every other cell the same share, on the points that are kept and on the others. */
    @Test fun shareOfTheBaseIsTheSameInEveryCell() {
        for (mm in listOf(25, 32, 40, 50, 60, 80, 100, 120)) for (at in listOf(Pos(0, 0), Pos(7, 3), Pos(46, 30), Pos(-2, 5))) for (fx in listOf(0, 25, 50, 75, 99, 13)) for (fy in listOf(0, 25, 50, 75, 99, 61)) {
            val c = Pt(at.x * 100 + fx, at.y * 100 + fy); val cov = Geometry.coverage(c, r(mm))
            val tests = listOf<(Pos) -> Boolean>({ it.x < at.x }, { it.y <= at.y }, { (it.x + it.y) % 2 == 0 }, { true }, { false })
            for (t in tests) assertEquals(cov.filterKeys(t).values.sum() / cov.values.sum(), Geometry.fractionIn(c, r(mm), t), 1e-9, "$mm mm at $c")
        }
    }

    /**
     * Rulebook p.15, Model Placement: a base cannot overlap Impassable terrain. This is the clipping seen in the HD-2D view: a 50mm base on the cell
     * next to a wall reaches 0.48" into the wall; a 25mm base fits.
     */
    @Test fun placementP15NoOverlapWithImpassable() {
        val b = board(walls = setOf(Pos(5, 5)))
        assertFalse(Geometry.place(b, Pt.centreOf(Pos(4, 5)), r(50)).ok)
        assertTrue(Geometry.place(b, Pt.centreOf(Pos(3, 5)), r(50)).ok)
        assertTrue(Geometry.place(b, Pt.centreOf(Pos(4, 5)), r(25)).ok)
        // off-centre: a 50mm base whose edge just touches the wall face is fine
        assertTrue(Geometry.place(b, Pt(500 - Math.round(r(50) * 100).toInt() - 1, 550), r(50)).ok)
    }

    /** Standing height (decision 2): a base may not reach into a sheer surface more than 1" above where it stands. */
    @Test fun placementSheerSurfaceAboveBlocks() {
        val b = board(raised = (0 until 12).associate { Pos(6, it) to 3 })
        assertFalse(Geometry.place(b, Pt.centreOf(Pos(5, 5)), r(40)).ok)   // 40mm reaches 0.29" into the 3" cliff
        assertTrue(Geometry.place(b, Pt.centreOf(Pos(5, 5)), r(25)).ok)
        // a 1" step is Open terrain (p.19): bases may overlap it
        val step = board(raised = (0 until 12).associate { Pos(6, it) to 1 })
        assertTrue(Geometry.place(step, Pt.centreOf(Pos(5, 5)), r(50)).ok)
        assertEquals(0, Geometry.place(step, Pt.centreOf(Pos(5, 5)), r(50)).height)
    }

    /** Rulebook p.19: trench walls up to 3" are Open terrain, so a base may reach over one. */
    @Test fun placementP19TrenchWallUpToThreeInches() {
        val trench = (0 until 12).map { Pos(5, it) }.toSet()
        val bank = (0 until 12).associate { Pos(6, it) to 3 }
        val b = board(raised = bank, trench = trench)
        assertTrue(Geometry.place(b, Pt.centreOf(Pos(5, 5)), r(50)).ok)
    }

    /** Rulebook p.15: part of a base may be "in the air" as long as more than half of it is on the battlefield or on terrain. */
    @Test fun placementP15MoreThanHalfSupported() {
        val platform = (0 until 12).flatMap { y -> (0..5).map { x -> Pos(x, y) } }.associateWith { 3 }
        val b = board(raised = platform)
        val edge = Geometry.place(b, Pt.centreOf(Pos(5, 5)), r(60))   // overhangs the 3" drop by 0.68"
        assertTrue(edge.ok)
        assertEquals(3, edge.height)
        // on the corner of a 3" block, three quarters of the base would be in the air
        val block = board(raised = (0..5).flatMap { y -> (0..5).map { x -> Pos(x, y) } }.associateWith { 3 })
        assertFalse(Geometry.place(block, Pt(590, 590), r(60)).ok)
        assertTrue(Geometry.place(block, Pt(450, 450), r(60)).ok)
    }

    @Test fun placementWhollyOnTheTable() {
        assertFalse(Geometry.place(open(), Pt.centreOf(Pos(0, 5)), r(50)).ok)
        assertTrue(Geometry.place(open(), Pt.centreOf(Pos(0, 5)), r(25)).ok)
    }

    /** Rulebook p.19, Moving into Terrain: "in" a piece means more than half the base inside its boundary (decision 8: Dangerous terrain uses it). */
    @Test fun inTerrainP19MoreThanHalfTheBase() {
        val wire = (0 until 12).flatMap { y -> (6 until 12).map { x -> Pos(x, y) } }.toSet()
        assertFalse(Geometry.inCells(Pt(600, 500), r(32), wire))          // exactly half
        assertTrue(Geometry.inCells(Pt(610, 500), r(32), wire))
        assertFalse(Geometry.inCells(Pt(590, 500), r(32), wire))
    }

    // ---------- openings and clearance maps ----------

    /** Rulebook p.19, Moving through Openings: a model on a 60mm base can move through an opening of 30mm or more, but cannot finish in one narrower than its base. */
    @Test fun openingsP19HalfTheBaseToPassWholeBaseToStop() {
        assertTrue(Geometry.canPass(30.0 / 25.4, 60))
        assertFalse(Geometry.canPass(29.0 / 25.4, 60))
        assertFalse(Geometry.canStop(59.0 / 25.4, 60))
        assertTrue(Geometry.canStop(60.0 / 25.4, 60))
    }

    /** A corridor one cell (1") wide between two walls: a 50mm model (half its base is 0.98") can pass but not stop; a 60mm (1.18") cannot pass; a 25mm can stop. */
    @Test fun clearanceMapCorridor() {
        val walls = (0 until 12).flatMap { y -> listOf(Pos(4, y), Pos(6, y)) }.toSet()
        val b = board(walls = walls)
        val mid = Pt.centreOf(Pos(5, 5))
        assertTrue(ClearanceMap(b, 50).canPass(mid))
        assertFalse(ClearanceMap(b, 50).canStop(mid))
        assertFalse(ClearanceMap(b, 60).canPass(mid))
        assertTrue(ClearanceMap(b, 25).canStop(mid))
        // the maps sit on a 1/4" lattice that includes every cell centre
        assertEquals(mid, ClearanceMap(b, 25).snap(Pt(553, 541)))
    }

    // ---------- jumping (p.20, used in P3) ----------

    /** Rulebook p.20, Jumping Over Gaps: "a model with a Movement Characteristic of 6" could move 3" and then try to Jump over a gap up to 3" wide". */
    @Test fun jumpP20SixInchMoverThreeInchGap() {
        val move = Geometry.inches(6)
        assertTrue(Geometry.canJump(gap = Geometry.inches(3), move = move, movedSoFar = Geometry.inches(3), climb = 0, baseMm = 25))
        assertFalse(Geometry.canJump(gap = 350, move = move, movedSoFar = 0, climb = 0, baseMm = 25))                     // wider than half the Movement
        assertFalse(Geometry.canJump(gap = Geometry.inches(3), move = move, movedSoFar = Geometry.inches(4), climb = 0, baseMm = 25))  // not enough movement left
        assertTrue(Geometry.canJump(gap = 250, move = move, movedSoFar = 0, climb = 100, baseMm = 25))                     // 1" higher on the far side: 3.5" of the 6" it can move
        assertFalse(Geometry.canJump(gap = 250, move = move, movedSoFar = 300, climb = 100, baseMm = 25))                  // after 3": 6.5"
        assertFalse(Geometry.canJump(gap = 50, move = move, movedSoFar = 0, climb = 0, baseMm = 25))                       // narrower than the base: not a gap to Jump
    }

    // ---------- body heights (decision 4) ----------

    @Test fun bodyHeightMatchesTheHd2dPicture() {
        for (mm in listOf(25, 30, 32, 40, 50, 60)) assertEquals(TableSprites.size(mm).second, Geometry.bodyHeight(mm), 1e-9, "$mm mm")
        assertTrue(Geometry.eyeHeight(25) in 1.2..1.4)
    }
}
