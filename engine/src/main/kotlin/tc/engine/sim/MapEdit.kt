package tc.engine.sim

import tc.engine.platform.HashMap

/** SCENARIOS-16: why a change to a table cannot be done. */
enum class EditRefusal {
    /** Part of the piece would lie off the table. */
    OFF_TABLE,
    /** Another piece stands there. */
    OVERLAP,
    /** The piece fits, but its half-turn twin does not: it lies on another piece or, near the middle, on the piece itself. */
    NO_ROOM_FOR_TWIN,
    DECK_OVER_DECK,
    /** A deck would not be above what stands under it: a bridge at 3" over a 4" wall, duckboards with no trench under them. */
    DECK_TOO_LOW,
    /** A small piece must stand wholly on one flat top 3" or higher, or wholly beside it. */
    NOT_ON_PIECE,
    /** The piece looks the same whichever way it is turned. */
    SAME_TURNED,
    /** The catalogue does not know this piece in that size. */
    NO_SUCH_SIZE,
    /** No objective marker can stand on this piece, or something covers its place. */
    NO_MARKER,
    /** No piece of the layout has this id. */
    NO_SUCH_PIECE,
    /** Two pieces share an id (a damaged file). */
    SAME_ID,
    /** A piece with cells no table can have, such as cover taller than 2" (a damaged file). */
    BAD_PIECE,
}

sealed interface EditResult {
    /** The changed layout. [id]: the piece the change was about (its [Placement.id]); [dropped]: the ids of pieces taken off with it. */
    class Done(val layout: MapLayout, val id: String? = null, val dropped: List<String> = emptyList()) : EditResult
    /** Nothing was changed. [cells]: where it goes wrong, in layout cells ([Maps.toBoard]); [featureId]: the piece in the way or off the table, as the board names it. */
    class Refused(val reason: EditRefusal, val cells: Set<Pos> = emptySet(), val featureId: String? = null) : EditResult
}

/**
 * SCENARIOS-16: the changes of the map builder, each a pure function from a layout to the changed one or to the reason it cannot be done. Nothing here throws, and
 * [Maps.board] builds every layout an edit gives back.
 *
 * With [MapLayout.mirror] on, a piece brings its twin, turned half way round; one dropped over the middle of the table is put exactly there (`central`) when it is the
 * same turned half way round. With it off every piece is `single`. A small piece on flat raised ground, or on the clear floor of a building, stands on it (`onTopOf`, Rulebook p.30): it goes where that
 * piece goes, as duckboards go with their trench. Coordinates are layout cells, a piece's top left corner; for the twin of a pair pass `twin = true`.
 */
object MapEdit {
    /** The largest piece, in inches a side, that stands on top of another. */
    const val SMALL = 4

    /** An empty table of the book's size (Rulebook p.79). */
    fun empty(id: String, name: String): MapLayout = MapLayout(id, name, Maps.W, Maps.H, emptyList(), mirror = true)

    /** SCENARIOS-35: the kind of place the table is, which is looks only: nothing on it changes. */
    fun setGround(l: MapLayout, s: Setting): EditResult = EditResult.Done(ready(l).with(setting = s))

    /** Sets a new piece (one of [PieceCatalog]'s, or a copy of one on the table) down at ([x], [y]). */
    fun place(l: MapLayout, piece: Piece, x: Int, y: Int): EditResult {
        val r = ready(l)
        return put(r, r.placements, newId(r), piece, x, y, null, emptyList())
    }

    /** Moves the piece [id], and what stands on it, so that its corner (its twin's, with [twin]) is at ([x], [y]). */
    fun move(l: MapLayout, id: String, x: Int, y: Int, twin: Boolean = false): EditResult {
        val r = ready(l)
        val pl = r.find(id) ?: return gone
        val mirrored = twin && !pl.single && !pl.central
        return change(r, pl, pl.piece, if (mirrored) r.w - pl.piece.w - x else x, if (mirrored) r.h - pl.piece.h - y else y, pl.localMarker())
    }

    /** Turns the piece [id], and what stands on it, clockwise round its middle to its next different turn; a piece turned over the table's edge is moved in. */
    fun turn(l: MapLayout, id: String): EditResult {
        val r = ready(l)
        val pl = r.find(id) ?: return gone
        val ref = PieceCatalog.known(pl.piece).ref
        val turns = ref?.let { PieceCatalog.entry(it.id)?.turns(it.size) } ?: PieceEntry.turnsOf(pl.piece)
        if (turns.size < 2) return EditResult.Refused(EditRefusal.SAME_TURNED)
        // a piece that comes in two turns is the same after a half turn
        val now = (ref?.turn ?: 0).let { if (it in turns) it else it % 2 }
        val quarters = (1..3).first { (now + it) % 4 in turns || turns.size == 2 && (now + it) % 2 in turns }
        val p = pl.piece.turned(quarters)
        var x = pl.x; var y = pl.y; var w = pl.piece.w; var h = pl.piece.h
        repeat(quarters) { x += (w - h) / 2; y += (h - w) / 2; val d = w; w = h; h = d }
        var marker = pl.localMarker()
        var deep = pl.piece.h; var wide = pl.piece.w
        repeat(quarters) { marker = marker?.turned(deep); val d = deep; deep = wide; wide = d }
        return change(r, pl, p, x.coerceIn(0, maxOf(0, r.w - p.w)), y.coerceIn(0, maxOf(0, r.h - p.h)), marker, quarters)
    }

    /** Gives the piece [id] another of its catalogue sizes ([PieceEntry.sizes]); its corner stays, or it is moved in from the table's edge. */
    fun resize(l: MapLayout, id: String, size: String): EditResult {
        val r = ready(l)
        val pl = r.find(id) ?: return gone
        val old = PieceCatalog.known(pl.piece)
        val ref = old.ref ?: return EditResult.Refused(EditRefusal.NO_SUCH_SIZE)
        val e = PieceCatalog.entry(ref.id) ?: return EditResult.Refused(EditRefusal.NO_SUCH_SIZE)
        val made = e.piece(size, ref.turn) ?: return EditResult.Refused(EditRefusal.NO_SUCH_SIZE)
        // a name the table gave its piece ("Chapter house") is kept
        val p = if (old.name == e.piece(ref.size)?.name) made else made.with(name = old.name)
        return change(r, pl, p, pl.x.coerceIn(0, maxOf(0, r.w - p.w)), pl.y.coerceIn(0, maxOf(0, r.h - p.h)), if (pl.objective == null) null else e.markerOn(p))
    }

    /** Takes the piece [id] off the table, with what stands on it and the decks that would be left with nothing under them (duckboards). */
    fun remove(l: MapLayout, id: String): EditResult {
        val r = ready(l)
        val pl = r.find(id) ?: return gone
        val off = LinkedHashSet<String>(); off += id
        off += riders(r, pl).map { it.id!! }
        var next = r.with(placements = r.placements.filter { it.id !in off })
        while (true) {
            val bad = Table(next).problem?.takeIf { it.first.reason == EditRefusal.DECK_TOO_LOW } ?: break
            off += bad.second.id!!
            next = next.with(placements = next.placements.filter { it.id !in off })
        }
        return finish(next, id, (off - id).toList())
    }

    /** Puts an objective marker on the piece [id] (its twin gets one too), where [PieceEntry.markerOn] says, or takes it off. */
    fun setMarker(l: MapLayout, id: String, on: Boolean): EditResult {
        val r = ready(l)
        val pl = r.find(id) ?: return gone
        fun marked(at: Pos?) = finish(r.with(placements = r.placements.map { if (it === pl) it.with(objective = at) else it }), id)
        if (!on) return marked(null)
        val p = PieceCatalog.known(pl.piece)
        val m = p.ref?.let { PieceCatalog.entry(it.id) }?.markerOn(p)?.takeIf { pl.onTopOf == null } ?: return EditResult.Refused(EditRefusal.NO_MARKER)
        val at = Pos(pl.x + m.x, pl.y + m.y, m.up)
        val twinAt = Pos(r.w - 1 - at.x, r.h - 1 - at.y, m.up)
        val covered = riders(r, pl).flatMap { q -> Maps.stands(r).filter { it.of === q }.flatMap { s -> s.cells.map { it.first } } }.filter { it == at || it == twinAt }
        return if (covered.isEmpty()) marked(at) else EditResult.Refused(EditRefusal.NO_MARKER, covered.toSet())
    }

    /**
     * Turns the mirror on or off. Off: the table stays as it is, each pair two pieces of their own. On: the pieces of the left half are kept and copied to the right;
     * [EditResult.Done.dropped] names those of the left half that found no room for their twin.
     */
    fun setMirror(l: MapLayout, on: Boolean): EditResult {
        val r = ready(l)
        if (r.mirror == on) return EditResult.Done(r)
        if (!on) return EditResult.Done(unpaired(r))
        var next = r.with(placements = emptyList(), mirror = true)
        val names = HashMap<String, String>()          // a kept piece's id before and after
        val dropped = ArrayList<String>()
        val twins = HashSet<String>()                  // SCENARIOS-25: pieces across the middle column whose twin was kept: what stands on them goes with them
        for (pl in r.placements) {
            val was = pl.id!!; val base = pl.onTopOf
            if (!leftHalf(r, base?.let { r.find(it) } ?: pl) || base in twins) continue
            val t = Table(next)
            val own = pl.piece.cells.keys.map { Pos(pl.x + it.x, pl.y + it.y, it.up) }.toSet()
            if (2 * pl.x + pl.piece.w == r.w && t.stands.any { s -> s.twin && s.cells.map { it.first }.toSet() == own }) { twins += was; continue }       // across the middle column: its twin was kept
            if (base != null && base !in names) { dropped += was; continue }
            val short = was.removeSuffix("-a").removeSuffix("-b")
            val free = next.placements.none { it.id == short } && r.placements.none { it !== pl && it.id == short }
            val id = if (free) short else newId(r.with(placements = r.placements + next.placements))
            val done = put(next, next.placements, id, pl.piece, pl.x, pl.y, pl.localMarker(), emptyList()) as? EditResult.Done
            if (done == null || base != null && done.layout.find(id)?.onTopOf != names[base]) dropped += was
            else { next = done.layout; names[was] = id }
        }
        return EditResult.Done(next.withLevels(), dropped = dropped)
    }

    /** What is wrong with a layout as it stands (a file from elsewhere), so that [Maps.board] would not build it; null when nothing is. */
    fun problem(l: MapLayout): EditResult.Refused? = Table(l).problem?.first

    // ------------------------------------------------------------ how it is done

    private val gone = EditResult.Refused(EditRefusal.NO_SUCH_PIECE)

    private fun MapLayout.find(id: String) = placements.firstOrNull { it.id == id }
    private fun Placement.localMarker() = objective?.let { Pos(it.x - x, it.y - y, it.up) }

    /** The layout with every piece named as its features are, and, with the mirror off, with no pairs left. */
    private fun ready(l: MapLayout): MapLayout {
        val named = if (l.placements.all { it.id != null }) l else l.with(placements = l.placements.mapIndexed { k, p -> if (p.id != null) p else p.with(id = "f${k + 1}") })
        val mirror = named.mirror && named.placements.none { it.single }
        return if (mirror || named.placements.all { it.single }) named.with(mirror = mirror) else unpaired(named)
    }

    private fun unpaired(l: MapLayout): MapLayout =
        l.with(placements = Maps.stands(l).map { s -> Placement(s.piece, s.x, s.y, id = s.id, objective = s.marker, single = true, onTopOf = s.onTopOf) }, mirror = false)

    /** An id no piece has: "p" and the next number, so an id is never used again while a later one stands. */
    private fun newId(l: MapLayout): String = "p" + (1 + (l.placements.mapNotNull { p -> p.id?.takeIf { it.startsWith("p") }?.drop(1)?.substringBefore('-')?.toIntOrNull() }.maxOrNull() ?: 0))

    /** The middle of the piece lies in the left half of the table, or on its middle column. */
    private fun leftHalf(l: MapLayout, p: Placement) = 2 * p.x + p.piece.w <= l.w

    /** A piece that stands on another when it is dropped on one: small (SCENARIOS-25: or a railway wagon, on its embankment), on the ground of its cells, and no trench, smoke or deck. */
    private fun small(p: Piece) = (p.w <= SMALL && p.h <= SMALL || p.dress == Dress.WAGON) && p.featureKind != FeatureKind.SMOKE && p.cells.all { (q, c) -> q.up == 0 && c.h >= 0 && c.t != Terrain.TRENCH }

    /** Duckboards: a deck at the table's own level, which lies over a trench. */
    private fun boards(p: Piece) = p.cells.all { (q, c) -> q.up == 1 && c.h <= 0 }

    /** What goes with a piece: the pieces standing on it, and the duckboards that lie wholly over it. */
    private fun riders(l: MapLayout, pl: Placement): List<Placement> {
        val over = if (pl.piece.cells.values.none { it.t == Terrain.TRENCH }) emptyList() else Maps.stands(l).filter { it.of === pl }.map { s -> s.cells.map { it.first }.toSet() }
        return l.placements.filter { p -> p.onTopOf == pl.id || boards(p.piece) && over.any { cs -> p.piece.cells.keys.all { Pos(p.x + it.x, p.y + it.y) in cs } } }
    }

    /** A cell [Board] takes: an obstacle only on cover or a sight blocker, and no taller than it may be. */
    private fun sound(p: Pos, c: Cell): Boolean = when (c.t) {
        Terrain.COVER -> c.ob in 0..MAX_COVER_HEIGHT
        Terrain.BLOCKER -> p.up == 0 && c.ob in 1..MAX_BLOCKER_HEIGHT
        else -> c.ob == 0 && (p.up == 0 || c.t == Terrain.OPEN || c.t == Terrain.DIFFICULT)
    }

    /** The table a layout makes: whose each cell is, how high it stands, its decks; and the first thing wrong with it, with the placement it comes from. */
    private class Table(val l: MapLayout) {
        val stands = Maps.stands(l)
        /** The stand on each cell (its place in [stands]; of two on top of each other the upper), or -1. */
        val owner = IntArray(l.w * l.h) { -1 }
        val ground = IntArray(l.w * l.h)
        val cell = arrayOfNulls<Cell>(l.w * l.h)
        /** The first problem of the table. */
        val problem: Pair<EditResult.Refused, Placement>?

        fun index(p: Pos) = p.y * l.w + p.x
        fun on(p: Pos) = p.x in 0 until l.w && p.y in 0 until l.h

        init {
            val decks = LinkedHashMap<Pos, Pair<Int, Int>>()          // how high the underside of a deck is ([Deck.solid], as [Board] asks) and its stand
            val ids = HashMap<String, Int>()
            var bad: Pair<EditResult.Refused, Placement>? = null
            fun fail(why: EditRefusal, cells: Collection<Pos>, s: Maps.Stand) { if (bad == null) bad = EditResult.Refused(why, cells.toSet(), s.id) to s.of }
            for ((k, s) in stands.withIndex()) {
                if (ids.containsKey(s.id)) fail(EditRefusal.SAME_ID, emptyList(), s)
                val base = s.onTopOf?.let { ids[it] ?: -1 }
                if (base == -1) fail(EditRefusal.NOT_ON_PIECE, s.cells.map { it.first }, s)
                ids[s.id] = k
                if (s.of.central && !s.piece.isPointSymmetric) fail(EditRefusal.NO_ROOM_FOR_TWIN, s.cells.map { it.first }, s)
                val off = s.cells.map { it.first }.filter { !on(it) }
                if (off.isNotEmpty()) { fail(EditRefusal.OFF_TABLE, off, s); continue }
                s.cells.filter { (p, c) -> !sound(p, c) }.let { if (it.isNotEmpty()) fail(EditRefusal.BAD_PIECE, it.map { q -> q.first }, s) }
                val (up, low) = s.cells.partition { it.first.up != 0 }
                val twice = up.map { it.first }.filter { it in decks }
                if (twice.isNotEmpty()) fail(EditRefusal.DECK_OVER_DECK, twice, s)
                for ((p, c) in up) decks[p] = c.h - c.solid to k
                val solid = if (s.piece.featureKind == FeatureKind.SMOKE) emptyList() else low
                val taken = solid.map { it.first }.filter { owner[index(it)] >= 0 && owner[index(it)] != base }
                if (taken.isNotEmpty()) fail(EditRefusal.OVERLAP, taken, s)
                val mine = HashMap<Pos, Cell>()
                for ((p, c) in s.cells) mine[p] = c
                for ((p, c) in solid) {
                    if (base != null && c == Cell(Terrain.OPEN)) { mine.remove(p); continue }          // a plain filler cell leaves the piece underneath as it is
                    val i = index(p)
                    ground[i] = (if (base != null) ground[i] else 0) + c.h; cell[i] = c; owner[i] = k
                }
                s.marker?.let { m -> if (mine[m].let { it == null || it.t == Terrain.WALL }) fail(EditRefusal.NO_MARKER, listOf(m), s) }
            }
            val sunk = decks.entries.filter { (p, d) -> val i = p.y * l.w + p.x; d.first <= ground[i] + (cell[i]?.ob ?: 0) }
            if (sunk.isNotEmpty()) sunk.first().value.second.let { k -> fail(EditRefusal.DECK_TOO_LOW, sunk.filter { it.value.second == k }.map { it.key }, stands[k]) }
            problem = bad
        }

        private fun indoors(s: Maps.Stand, p: Pos) = s.piece.featureKind == FeatureKind.RUINED_BUILDING && s.cells.none { (q, _) -> q.up != 0 && q.x == p.x && q.y == p.y }
        /** The piece these cells stand wholly on, on one flat clear top 3" or higher or on a building's clear ground floor (SCENARIOS-21); null on bare ground. [partly]: some of them lie on another piece, but not so. */
        fun under(cells: List<Pos>): Pair<Maps.Stand?, Boolean> {
            val owners = cells.map { owner[index(it)] }.toSet()
            if (owners.all { it < 0 }) return null to false
            val s = owners.singleOrNull()?.let { stands[it] } ?: return null to true
            val flat = cells.all { p -> val c = cell[index(p)]!!; c.t == Terrain.OPEN && c.ob == 0 && (ground[index(p)] >= 3 || indoors(s, p)) } && cells.map { ground[index(it)] }.toSet().size == 1
            return if (flat && s.onTopOf == null && (s.marker == null || s.marker.up != 0 || s.marker !in cells)) s to false else null to true
        }
    }

    private fun change(r: MapLayout, pl: Placement, piece: Piece, x: Int, y: Int, marker: Pos?, quarters: Int = 0): EditResult {
        val with = riders(r, pl)
        // a rider is turned with its piece, about that piece's corner
        val moved = with.map { q ->
            var p = q.piece; var rx = q.x - pl.x; var ry = q.y - pl.y
            var w = pl.piece.w; var h = pl.piece.h
            // duckboards over the twin of their trench: seen from the other side they lie over the trench itself
            if (rx !in 0 until w || ry !in 0 until h) if (!q.single && !pl.central) { p = p.rotated180(); rx = r.w - q.piece.w - q.x - pl.x; ry = r.h - q.piece.h - q.y - pl.y }
            repeat(quarters) { val nx = h - (ry + p.h); ry = rx; rx = nx; p = p.rotated90(); val d = w; w = h; h = d }
            q.with(piece = p, x = rx, y = ry)
        }
        return put(r, r.placements.filter { q -> q !== pl && with.none { it === q } }, pl.id!!, piece, x, y, marker, moved)
    }

    /** Puts [piece] on the table made of [rest], then its [riders] (their coordinates counted from its corner), and checks the whole. */
    private fun put(l: MapLayout, rest: List<Placement>, id: String, piece: Piece, x: Int, y: Int, marker: Pos?, riders: List<Placement>): EditResult {
        val p = when (val s = settle(l.with(placements = rest), id, piece, x, y, marker)) { is Placed.No -> return s.why; is Placed.At -> s.p }
        if (p.onTopOf != null && (riders.isNotEmpty() || marker != null)) return EditResult.Refused(EditRefusal.OVERLAP, cellsAt(piece, x, y).toSet())
        var all = rest + p
        for (q in riders) {
            val s = when (val a = settle(l.with(placements = all), q.id!!, q.piece, p.x + q.x, p.y + q.y, null)) { is Placed.No -> return a.why; is Placed.At -> a.p }
            if (q.onTopOf != null && s.onTopOf != id) return EditResult.Refused(EditRefusal.NOT_ON_PIECE, cellsAt(s.piece, s.x, s.y).toSet())
            all = all + s
        }
        return finish(l.with(placements = all), id)
    }

    private fun finish(l: MapLayout, id: String, dropped: List<String> = emptyList()): EditResult {
        val (why, of) = Table(l).problem ?: return EditResult.Done(l.withLevels(), id, dropped)
        // the piece itself fits (it is checked before its twin)
        val twin = !of.single && !of.central && why.featureId == "${of.id}-b" && why.reason in setOf(EditRefusal.OVERLAP, EditRefusal.DECK_OVER_DECK, EditRefusal.DECK_TOO_LOW)
        return if (twin) EditResult.Refused(EditRefusal.NO_ROOM_FOR_TWIN, why.cells, why.featureId) else why
    }

    private fun cellsAt(p: Piece, x: Int, y: Int) = p.cells.keys.map { Pos(x + it.x, y + it.y, it.up) }

    private sealed interface Placed { class At(val p: Placement) : Placed; class No(val why: EditResult.Refused) : Placed }

    /** How [piece] stands at ([x], [y]) on the table [l] makes without it: single, one of a pair or across the middle, on the ground or on another piece. */
    private fun settle(l: MapLayout, id: String, piece: Piece, x: Int, y: Int, marker: Pos?): Placed {
        fun no(why: EditRefusal, cells: Collection<Pos>) = Placed.No(EditResult.Refused(why, cells.toSet()))
        val own = cellsAt(piece, x, y)
        own.filter { it.x !in 0 until l.w || it.y !in 0 until l.h }.let { if (it.isNotEmpty()) return no(EditRefusal.OFF_TABLE, it) }
        val t = Table(l)
        var px = x; var py = y
        val across = l.mirror && own.toSet().let { s -> own.any { Pos(l.w - 1 - it.x, l.h - 1 - it.y, it.up) in s } }
        if (across) {
            if (!piece.isPointSymmetric || (l.w - piece.w) % 2 != 0 || (l.h - piece.h) % 2 != 0) return no(EditRefusal.NO_ROOM_FOR_TWIN, own.filter { c -> Pos(l.w - 1 - c.x, l.h - 1 - c.y, c.up) in own })
            px = (l.w - piece.w) / 2; py = (l.h - piece.h) / 2
        }
        val cells = cellsAt(piece, px, py)
        var on: Maps.Stand? = null
        if (small(piece)) {
            val (s, partly) = t.under(cells)
            if (partly) return no(if (cells.any { t.owner[t.index(it)] >= 0 && t.ground[t.index(it)] >= 3 }) EditRefusal.NOT_ON_PIECE else EditRefusal.OVERLAP, cells.filter { t.owner[t.index(it)] >= 0 })
            on = s
        }
        if (on != null && across && on.pairId != null) return no(EditRefusal.OVERLAP, cells)
        val at = marker?.let { Pos(px + it.x, py + it.y, it.up) }
        // on the twin of a pair: the same as its own twin on the piece itself
        if (on != null && on.twin) return Placed.At(Placement(piece.rotated180(), l.w - piece.w - px, l.h - piece.h - py, id = id, onTopOf = on.of.id))
        return Placed.At(Placement(piece, px, py, central = across, id = id, objective = at, single = !l.mirror, onTopOf = on?.of?.id))
    }
}
