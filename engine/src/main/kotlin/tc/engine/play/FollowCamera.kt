package tc.engine.play

import tc.engine.sim.Board
import tc.engine.sim.Pos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * APP-285: the camera that follows a shot, as the player holds it: [yaw] from straight behind the projectile (radians, more is to its right), [pitch] over the
 * horizon and [dist] inches from it. As it starts it is the chase camera of APP-13: 3" behind, 1.4" above, looking 1.5" ahead. Pure maths on the board.
 */
data class FollowCamera(val yaw: Double = 0.0, val pitch: Double = PITCH, val dist: Double = DIST) {
    /** Turned by a drag of [dx], [dy] (radians, right and down the screen): the scene goes with the hand. */
    fun turned(dx: Double, dy: Double): FollowCamera =
        copy(yaw = (yaw - dx).let { it - 2 * PI * floor((it + PI) / (2 * PI)) }, pitch = (pitch + dy).coerceIn(MIN_PITCH, MAX_PITCH))
    /** [f] times nearer. */
    fun zoomed(f: Double): FollowCamera = if (f <= 0) this else copy(dist = (dist / f).coerceIn(MIN_DIST, MAX_DIST))

    /**
     * Where the eye is and what it looks at, for a projectile at [at] that flies towards [flight] (level, unit length). Once the player has moved it, the eye
     * comes nearer when something solid stands between it and the projectile, climbs where even that leaves no room, and is never inside the ground or a deck.
     */
    fun place(board: Board, at: V3, flight: V3): Pair<V3, V3> {
        if (this == FollowCamera()) return (at - flight * BEHIND + V3(0.0, ABOVE, 0.0)) to (at + flight * AHEAD)
        // the look runs ahead only from behind, so that from the side and the front the projectile is in the middle
        val back = max(0.0, cos(yaw))
        val look = at + flight * (AHEAD * dist / DIST * back * back)
        val right = V3(-flight.z, 0.0, flight.x)
        val level = flight * -cos(yaw) + right * sin(yaw)
        var best = V3(0.0, 1.0, 0.0); var room = -1.0; var p = pitch
        while (true) {
            val way = level * cos(p) + V3(0.0, sin(p), 0.0)
            val r = room(board, at, way)
            if (r > room + 1e-6) { room = r; best = way }
            if (room >= min(dist, ROOM) || p >= MAX_PITCH) break
            p = min(MAX_PITCH, p + CLIMB)
        }
        return raised(board, at + best * max(room, NEAREST), at.y) to look
    }

    /** How far from [at] towards [way] the eye can go, up to [dist]. */
    private fun room(board: Board, at: V3, way: V3): Double {
        var s = 0.0
        while (s < dist) {
            val next = min(dist, s + STEP)
            if (solid(board, at + way * next)) return max(0.0, s - STEP)
            s = next
        }
        return dist
    }

    companion object {
        private const val BEHIND = 3.0
        private const val ABOVE = 1.4
        private const val AHEAD = 1.5
        val DIST = hypot(BEHIND, ABOVE)
        val PITCH = kotlin.math.atan2(ABOVE, BEHIND)
        val MIN_PITCH = 5 * PI / 180
        val MAX_PITCH = 80 * PI / 180
        const val MIN_DIST = 1.5
        const val MAX_DIST = 15.0
        /** With less room than this the eye climbs instead of coming nearer, by [CLIMB] at a time. */
        private const val ROOM = 1.0
        private val CLIMB = 3 * PI / 180
        private const val STEP = 0.05
        /** The eye is never nearer to the projectile than this. */
        private const val NEAREST = 0.4

        private fun cell(p: V3) = Pos(floor(p.x).toInt(), floor(p.z).toInt())
        /** Whether [p] is inside what stands on the table, as it is drawn, or inside a deck (MOVE-17). */
        fun solid(board: Board, p: V3): Boolean {
            val c = cell(p)
            if (!board.inBounds(c)) return p.y < 0
            return p.y < TableMeshes.drawnTop(board, c) || board.deckOver(c)?.let { p.y > it.low && p.y < it.h + it.ob } == true
        }
        /** [eye] clear of the ground and of a deck by [ShotPath.CLEAR]; under a deck it stays there with a projectile at the height [y] that is too. */
        private fun raised(board: Board, eye: V3, y: Double): V3 {
            val c = cell(eye)
            if (!board.inBounds(c)) return eye.copy(y = max(eye.y, ShotPath.CLEAR))
            val low = TableMeshes.drawnTop(board, c) + ShotPath.CLEAR
            val up = max(eye.y, low)
            val d = board.deckOver(c) ?: return eye.copy(y = up)
            if (up <= d.low - ShotPath.CLEAR || up >= d.h + d.ob + ShotPath.CLEAR) return eye.copy(y = up)
            val under = d.low - ShotPath.CLEAR
            return eye.copy(y = if (y < d.low && under >= low) under else d.h + d.ob + ShotPath.CLEAR)
        }
    }
}
