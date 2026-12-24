package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a tile shows: the table and its heights are always drawn, what the ground does only while a move is planned. */
class TileLookTest {
    private fun marks(t: Terrain, props: Boolean, icons: Boolean = true, rough: Boolean = t == Terrain.DIFFICULT, h: Int = 0, ob: Int = 0, standable: Boolean = false) =
        TileLook.marks(t, rough, h, ob, standable, props, icons)

    private val groundTerrains = Terrain.values().toList()

    @Test fun withoutPropsNoTileShowsAnyPropertyMark() {
        for (t in groundTerrains) for (icons in listOf(true, false)) for (rough in listOf(true, false)) for (h in listOf(-3, 0, 3, 12)) for (ob in listOf(0, 2)) {
            val m = marks(t, props = false, icons = icons, rough = rough, h = h, ob = ob)
            assertTrue(m.none { it.isProperty }, "$t icons=$icons rough=$rough h=$h ob=$ob shows ${m.filter { it.isProperty }}")
        }
    }

    @Test fun theTableItselfIsDrawnWithOrWithoutProps() {
        for (props in listOf(true, false)) {
            assertTrue(TileMark.WALL_BLOCK in marks(Terrain.WALL, props))
            assertTrue(TileMark.TRENCH_PLANKS in marks(Terrain.TRENCH, props))
            assertTrue(TileMark.OBSTACLE_ART in marks(Terrain.COVER, props), "a barrel is a barrel")
            assertTrue(TileMark.OBSTACLE_ART in marks(Terrain.BLOCKER, props))
        }
    }

    @Test fun openGroundNeverShowsAnything() {
        for (props in listOf(true, false)) for (icons in listOf(true, false)) assertEquals(emptySet(), marks(Terrain.OPEN, props, icons))
    }

    @Test fun withPropsDifficultAndDangerousGroundCarryTheirMarks() {
        assertEquals(setOf(TileMark.DIFFICULT_TINT, TileMark.DIFFICULT_BADGE), marks(Terrain.DIFFICULT, true))
        assertEquals(setOf(TileMark.DIFFICULT_TINT, TileMark.DIFFICULT_STROKES), marks(Terrain.DIFFICULT, true, icons = false))
        assertEquals(setOf(TileMark.DANGEROUS_TINT, TileMark.DANGER_BADGE), marks(Terrain.DANGEROUS, true))
        assertEquals(setOf(TileMark.DANGEROUS_TINT, TileMark.DANGER_CROSS), marks(Terrain.DANGEROUS, true, icons = false))
    }

    @Test fun swampAndRiverWaterShowBothDangerAndRoughGround() {
        assertTrue(TileMark.WATER_STROKES in marks(Terrain.DANGEROUS, true, rough = true))
        assertTrue(TileMark.WATER_STROKES in marks(Terrain.DANGEROUS, true, icons = false, rough = true))
        assertFalse(TileMark.WATER_STROKES in marks(Terrain.DANGEROUS, true, rough = false), "wire is not difficult")
        assertFalse(TileMark.WATER_STROKES in marks(Terrain.DANGEROUS, false, rough = true), "hidden with the other properties")
    }

    @Test fun coverIsThePieceItselfAndSightBlockersGetTheirTintAndOutlineOnlyWithProps() {
        // cover is a property of the piece (Rulebook p.19): its picture is all there is, no tint or marker on the ground round it
        assertEquals(setOf(TileMark.OBSTACLE_ART), marks(Terrain.COVER, true))
        assertEquals(setOf(TileMark.OBSTACLE_ART), marks(Terrain.COVER, false))
        assertEquals(setOf(TileMark.OBSTACLE_ART, TileMark.BLOCKER_TINT, TileMark.BLOCKER_OUTLINE), marks(Terrain.BLOCKER, true))
        assertEquals(setOf(TileMark.OBSTACLE_ART), marks(Terrain.BLOCKER, false))
    }

    /** APP-205: the tint tells how far a level reaches, so it always shows, above the table and below it. */
    @Test fun heightsAreTintedWithOrWithoutProps() {
        for (h in listOf(-3, 1, 3, 12)) for (props in listOf(true, false)) for (icons in listOf(true, false)) assertEquals(setOf(TileMark.HEIGHT_TINT), marks(Terrain.OPEN, props, icons, h = h))
        assertEquals(setOf(TileMark.TRENCH_PLANKS, TileMark.HEIGHT_TINT), marks(Terrain.TRENCH, false, h = -3))
        assertEquals(setOf(TileMark.TRENCH_PLANKS), marks(Terrain.TRENCH, false, h = 0))
    }

    @Test fun onlyAnObstacleNobodyStandsOnHasALabelOfItsOwnWithProps() {
        assertFalse(TileMark.OBSTACLE_HEIGHT_LABEL in marks(Terrain.BLOCKER, true, ob = 3, standable = true), "its height is in the level's number")
        assertTrue(TileMark.OBSTACLE_HEIGHT_LABEL in marks(Terrain.COVER, true, ob = 2))
        assertFalse(TileMark.OBSTACLE_HEIGHT_LABEL in marks(Terrain.COVER, false, ob = 2))
        assertFalse(TileMark.HEIGHT_TINT in marks(Terrain.WALL, true, h = 3), "a wall is not tinted by height")
    }

    @Test fun everyPropertyMarkIsReachableSoNoneIsDeadCode() {
        val seen = HashSet<TileMark>()
        for (t in groundTerrains) for (icons in listOf(true, false)) for (rough in listOf(true, false)) for (h in listOf(0, 3)) for (ob in listOf(0, 2)) for (props in listOf(true, false))
            seen += marks(t, props, icons, rough, h, ob)
        assertEquals(TileMark.values().toSet(), seen)
    }

    @Test fun theTabulatedAnswerEqualsTheRuleForEveryInput() {
        for (t in groundTerrains) for (rough in listOf(true, false)) for (h in listOf(-3, 0, 1, 3, 12)) for (ob in listOf(0, 1, 3)) for (stand in listOf(true, false)) for (props in listOf(true, false)) for (icons in listOf(true, false))
            assertEquals(TileLook.compute(t, rough, h, ob, stand, props, icons), TileLook.marks(t, rough, h, ob, stand, props, icons), "$t rough=$rough h=$h ob=$ob props=$props icons=$icons")
    }

    @Test fun redrawingAllocatesNothingAndTheSharedSetsCannotBeChanged() {
        val a = TileLook.marks(Terrain.DIFFICULT, true, 0, 0, true, true, true)
        assertTrue(a === TileLook.marks(Terrain.DIFFICULT, true, 0, 0, true, true, true), "the same set comes back")
        @Suppress("UNCHECKED_CAST")
        val m = a as MutableSet<TileMark>
        var failed = false
        try { m.add(TileMark.WALL_BLOCK) } catch (e: UnsupportedOperationException) { failed = true }
        assertTrue(failed, "a caller cannot corrupt the shared set")
    }
}
