package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max

/**
 * APP-13 phase 5 (docs/plans/2026-12-12-fps-targeting-view.md): the flight a shot at a point takes, for the camera that follows it. Pure maths
 * on the board, so it is tested: no path passes through a wall or a terrain top as the 3D table draws them ([TableMeshes.drawnTop]).
 * - A direct shot flies straight from the muzzle to the landing point (the sight line is clear by definition; the check still lifts it if not).
 * - An arcing shot (a BLAST weapon lobs its shell) flies a parabola, raised until no part of it is blocked.
 * - A scattered shot flies towards the aimed point and bends over its last third to where it came down.
 */
object ShotPath {
    /** Samples along a path (enough for a smooth camera at 60 fps over 2-3 s). */
    const val SAMPLES = 48
    /** How far over a top the shell must clear (inches). */
    const val CLEAR = 0.25

    fun path(board: Board, from: V3, to: V3, arcing: Boolean, aimed: V3? = null): List<V3> {
        val dist = hypot(to.x - from.x, to.z - from.z)
        var apex = if (arcing) max(1.0, dist * 0.25) else 0.0
        repeat(40) {
            val pts = curve(from, to, apex, aimed)
            if (clear(board, pts)) return pts
            apex = max(apex * 1.4, apex + 1.0)
        }
        return curve(from, to, apex, aimed)
    }

    private fun curve(from: V3, to: V3, apex: Double, aimed: V3?): List<V3> = (0..SAMPLES).map { i ->
        val t = i.toDouble() / SAMPLES
        // the straight line, bent towards the aimed point over the first two thirds when the shot scattered
        val base = if (aimed == null) from + (to - from) * t else {
            val k = 2.0 / 3.0
            if (t <= k) from + (aimed - from) * t else {
                val atK = from + (aimed - from) * k
                val u = (t - k) / (1 - k)
                val s = u * u * (3 - 2 * u)
                atK + (to - atK) * s
            }
        }
        base + V3(0.0, 4 * apex * t * (1 - t), 0.0)
    }

    /** Whether every sample of [pts] is above what stands under it, on the table, and every step between two samples too. */
    fun clear(board: Board, pts: List<V3>): Boolean {
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val n = max(1, (hypot(b.x - a.x, b.z - a.z) * 4).toInt())
            for (j in 0..n) {
                // the first and last quarter-inch are the muzzle and the landing: they sit on the ground by definition
                val p = a + (b - a) * (j.toDouble() / n)
                if (p.distTo(pts.first()) < 0.6 || p.distTo(pts.last()) < 0.6) continue
                val c = Pos(floor(p.x).toInt(), floor(p.z).toInt())
                if (!board.inBounds(c)) continue
                if (p.y < TableMeshes.drawnTop(board, c) + CLEAR) return false
                if (board.deckOver(c)?.let { p.y < it.h + it.ob + CLEAR && p.y > it.h - tc.engine.sim.Deck.THICKNESS - CLEAR } == true) return false   // MOVE-17
            }
        }
        return true
    }

    private fun V3.distTo(o: V3) = (this - o).length
}
