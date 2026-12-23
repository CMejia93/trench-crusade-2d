package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.Pt

/**
 * MOVE-14 M3 (docs/plans/2026-12-18-move-14-free-tabletop-movement.md): the path the player is laying, one Move or one Dash, shared by the 2D map and the
 * 3D table. [ghosts]: where each ghost stands, in order; the first [good] of them are in reach and measured in [view]. Nothing moves until [action] is sent.
 * [held]: the ghost under the finger; the ones after it wait where they are ([waiting]) until it is let go. [ring]: the true range left round the last
 * ghost, empty while one is held (the screen then draws a plain circle of what is left).
 */
class GhostPath internal constructor(val ghosts: List<Pt>, val dash: Boolean, val good: Int, val view: PathView?, val held: Int?, val ring: List<List<Pt>>) {
    /** The ghosts that can no longer be reached: drawn red, and the path cannot be confirmed until they are moved or removed. */
    val lost: List<Pt> get() = if (held == null) ghosts.drop(good) else emptyList()
    val waiting: List<Pt> get() = if (held != null) ghosts.drop(good) else emptyList()
    /** What confirms the path; null while a ghost is lost or held. */
    val action: Action? get() = view?.action?.takeIf { held == null && good == ghosts.size }
}

/** Lays and changes a [GhostPath]: [preview] and [ring] are [InteractiveSession.pathPreview] and [InteractiveSession.remainingField]. */
class GhostPaths(private val preview: (List<Pt>, Boolean) -> PathView?, private val ring: (List<Pt>, Boolean) -> List<List<Pt>>) {
    constructor(s: InteractiveSession) : this({ p, d -> s.pathPreview(p, d) }, { p, d -> s.remainingField(p, d) })

    /** Measures `ghosts`; the held one goes to the legal point nearest the finger, however far, any other is lost when it is out of reach. */
    private fun measure(ghosts: List<Pt>, dash: Boolean, held: Int? = null): GhostPath? {
        if (ghosts.isEmpty()) return null
        val n = if (held != null) held + 1 else ghosts.size
        val pv = preview(ghosts.take(n), dash) ?: return null
        val good = (0 until n).firstOrNull { it >= pv.points.size || (it != held && pv.far[it]) } ?: n
        val ok = when (good) { n -> pv; 0 -> null; else -> preview(ghosts.take(good), dash) }
        val at = (ok?.points ?: emptyList()) + ghosts.drop(good)
        return GhostPath(at, dash, good, ok, held, if (held == null && good == ghosts.size) ring(at, dash) else emptyList())
    }

    /** The active model itself is dragged: a new path with its first ghost under the finger. Null when there is no point to end on. */
    fun dragModel(to: Pt, dash: Boolean): GhostPath? = measure(listOf(to), dash, held = 0)?.takeIf { it.good > 0 }

    /** Ghost `i` is dragged to `to`. */
    fun drag(path: GhostPath, i: Int, to: Pt): GhostPath =
        measure(path.ghosts.mapIndexed { k, g -> if (k == i) to else g }, path.dash, held = i)?.takeIf { it.good > i } ?: path

    /** The finger is lifted: every ghost is measured again and the range left is drawn true. */
    fun settle(path: GhostPath): GhostPath? = measure(path.ghosts, path.dash)

    /**
     * A tap at `to`: the first ghost, or one more after the last (a bound Dash and Call of the Flesh take one ghost only, which the tap moves). A point
     * the range left cannot reach takes the last ghost's place, and earlier ones go too while it still cannot (MOVE-20). Null when the model cannot
     * reach the point from where it stands.
     */
    fun tap(path: GhostPath?, to: Pt, dash: Boolean): GhostPath? {
        var before = path?.ghosts?.takeIf { path.view?.chain != false } ?: emptyList()
        while (true) {
            measure(before + to, dash)?.takeIf { it.good == it.ghosts.size }?.let { return it }
            if (before.isEmpty()) return null
            before = before.dropLast(1)
        }
    }

    /** The last ghost is taken away; null when it was the only one. */
    fun removeLast(path: GhostPath): GhostPath? = measure(path.ghosts.dropLast(1), path.dash)

    /** The ⚡ toggle with a path laid: the same ghosts as a Dash (or a Move). */
    fun switchTo(path: GhostPath, dash: Boolean): GhostPath? = measure(path.ghosts, dash)
}
