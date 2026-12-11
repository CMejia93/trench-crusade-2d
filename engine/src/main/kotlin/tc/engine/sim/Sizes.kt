package tc.engine.sim

import kotlin.math.floor
import kotlin.math.hypot

/**
 * Base sizes on the one-inch grid. A model stands on the centre of its cell; its base is a disc of radius mm/50.8 inches around that centre.
 * Two models need `clearance` cells between their centres (never less than 1): that is the distance at which the bases touch, rounded to
 * the grid (a base may overlap its neighbour by up to about a third of an inch). Contact, engagement and the cells a charger may land on are
 * measured with the same number, so a 50mm model is reached from 2 cells away and keeps small models 2 cells off its centre.
 * Everything up to 32mm stays at 1, which is the plain one-cell-per-model grid.
 */
object Sizes {
    fun radiusIn(mm: Int): Double = mm / 50.8

    /** Centre-to-centre distance in cells at which bases of `a` and `b` mm touch. */
    fun clearance(a: Int, b: Int): Int = maxOf(1, floor(radiusIn(a) + radiusIn(b) + 0.65).toInt())

    /** Whether the base of a `mm` model centred on a cell also lies over the cell `dx`, `dy` cells away (for drawing and tapping). */
    fun covers(mm: Int, dx: Int, dy: Int): Boolean = hypot(dx.toDouble(), dy.toDouble()) <= radiusIn(mm) + 0.1
}
