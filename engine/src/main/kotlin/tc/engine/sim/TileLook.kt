package tc.engine.sim

import tc.engine.platform.HashSet
import tc.engine.platform.readOnly

/** One thing the map draws on a terrain tile. */
enum class TileMark {
    // physically on the table, its levels included (APP-205): drawn all the time
    WALL_BLOCK, OBSTACLE_ART, TRENCH_PLANKS, HEIGHT_TINT,
    // what the ground does to a model: drawn only while a move is being planned (`props`)
    BLOCKER_TINT, BLOCKER_OUTLINE, DIFFICULT_TINT, DANGEROUS_TINT,
    DIFFICULT_STROKES, DIFFICULT_BADGE, DANGER_CROSS, DANGER_BADGE, WATER_STROKES,
    OBSTACLE_HEIGHT_LABEL;

    /** True for the marks that tell what the ground does (as opposed to what stands on it). */
    val isProperty: Boolean get() = this !in setOf(WALL_BLOCK, OBSTACLE_ART, TRENCH_PLANKS, HEIGHT_TINT)
}

/**
 * What a terrain tile shows, as data. The app paints exactly these marks, so the rule "the table and its heights are always drawn, what the ground does to a
 * model only while a move is planned" can be tested without a screen. The number of each level is not a tile's: it is drawn once per level
 * ([tc.engine.play.LevelLabels]).
 *
 * @param rough the ground costs double ([Board.isDifficult]): Difficult ground, and swamp water
 * @param height ground height in inches (below 0 for a dug trench), [obstacle] the height of the obstacle on it, [standable] whether a model may stand on
 *   that obstacle: its height is then part of the level's number, so it has no label of its own
 * @param props whether the properties are shown
 * @param icons whether the tile is big enough for badges and labels (otherwise simple strokes stand in for the badges)
 */
object TileLook {
    /**
     * The marks of a tile. The answer depends only on the terrain, `rough`, whether there is any height or obstacle to label, `props` and `icons`, so all
     * of them are worked out once and handed out as shared read-only sets: the map asks for every tile on every redraw and this allocates nothing.
     */
    fun marks(t: Terrain, rough: Boolean, height: Int, obstacle: Int, standable: Boolean, props: Boolean, icons: Boolean): Set<TileMark> =
        table[index(t, rough, height != 0, obstacle > 0 && !standable, props, icons)]

    private fun index(t: Terrain, rough: Boolean, uneven: Boolean, obstructed: Boolean, props: Boolean, icons: Boolean): Int =
        t.ordinal * 32 + (if (rough) 1 else 0) + (if (uneven) 2 else 0) + (if (obstructed) 4 else 0) + (if (props) 8 else 0) + (if (icons) 16 else 0)

    private val table: Array<Set<TileMark>> = Array(Terrain.values().size * 32) { i ->
        val t = Terrain.values()[i / 32]; val b = i % 32
        readOnly(compute(t, b and 1 != 0, if (b and 2 != 0) 1 else 0, if (b and 4 != 0) 1 else 0, false, b and 8 != 0, b and 16 != 0))
    }

    /** The rule itself, written out; [marks] is this, tabulated. */
    internal fun compute(t: Terrain, rough: Boolean, height: Int, obstacle: Int, standable: Boolean, props: Boolean, icons: Boolean): Set<TileMark> {
        val out = HashSet<TileMark>()
        when (t) {
            Terrain.WALL -> out.add(TileMark.WALL_BLOCK)
            // cover is the piece itself (its picture and, while a move is planned, its height): no tint or marker on the ground
            Terrain.COVER -> if (icons) out.add(TileMark.OBSTACLE_ART)
            Terrain.BLOCKER -> {
                if (icons) out.add(TileMark.OBSTACLE_ART)
                if (props) { out.add(TileMark.BLOCKER_TINT); out.add(TileMark.BLOCKER_OUTLINE) }
            }
            Terrain.DANGEROUS -> if (props) {
                out.add(TileMark.DANGEROUS_TINT)
                out.add(if (icons) TileMark.DANGER_BADGE else TileMark.DANGER_CROSS)
                if (rough) out.add(TileMark.WATER_STROKES)
            }
            Terrain.DIFFICULT -> if (props) {
                out.add(TileMark.DIFFICULT_TINT)
                out.add(if (icons) TileMark.DIFFICULT_BADGE else TileMark.DIFFICULT_STROKES)
            }
            Terrain.TRENCH -> out.add(TileMark.TRENCH_PLANKS)
            Terrain.OPEN -> {}
        }
        if (height != 0 && t != Terrain.WALL) out.add(TileMark.HEIGHT_TINT)
        if (props && icons && obstacle > 0 && !standable) out.add(TileMark.OBSTACLE_HEIGHT_LABEL)
        return out.sortedBy { it.ordinal }.toSet()   // always walked in the order they are listed in
    }
}
