package tc.app

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tc.engine.i18n.Tr
import tc.engine.sim.Board
import tc.engine.sim.EditRefusal
import tc.engine.sim.EditResult
import tc.engine.sim.MapEdit
import tc.engine.sim.MapGenSuccess
import tc.engine.sim.MapGenerator
import tc.engine.sim.MapLayout
import tc.engine.sim.MapProfile
import tc.engine.sim.MapValidator
import tc.engine.sim.Maps
import tc.engine.sim.Piece
import tc.engine.sim.PieceCatalog
import tc.engine.sim.PieceEntry
import tc.engine.sim.Placement
import tc.engine.sim.PlacementFailure
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import kotlin.math.floor

/** A piece as it stands on the table, or its half-turn [twin]; [x], [y] its top left corner in layout cells. */
internal class Stand(val placement: Placement, val twin: Boolean, val piece: Piece, val x: Int, val y: Int) {
    val id: String get() = placement.id!!
    /** The ground it covers, its decks laid flat. */
    val cells: Set<Pos> by lazy { cellsOf(piece, x, y) }
}

internal fun cellsOf(p: Piece, x: Int, y: Int): Set<Pos> = p.cells.keys.mapTo(LinkedHashSet()) { Pos(x + it.x, y + it.y) }

internal fun standsOf(l: MapLayout): List<Stand> = l.placements.flatMap { p ->
    val own = Stand(p, false, p.piece, p.x, p.y)
    if (p.single || p.central) listOf(own) else listOf(own, Stand(p, true, p.piece.rotated180(), l.w - p.piece.w - p.x, l.h - p.piece.h - p.y))
}

/** What the player has selected: a piece, by its id, and which of a pair. */
internal data class Picked(val id: String, val twin: Boolean = false)

/** Where the piece in hand would stand: its [cells], its twin's, and what goes with it; when it does not fit, the [reason] and the [bad] cells. */
internal class Ghost(val cells: Set<Pos>, val twin: Set<Pos>, val bad: Set<Pos> = emptySet(), val reason: EditRefusal? = null) { val fits get() = reason == null }

/** One line of the check panel: [key] names its text (`ui.maps.check.<key>`); [cells] of the board to mark. */
internal class CheckLine(val key: String, val blocks: Boolean, val cells: Set<Pos>)

/** The whole check of [layout]: what blocks it, what it warns about, and which scenarios it suits. */
internal class Checked(val layout: MapLayout, val lines: List<CheckLine>, val fits: List<Scenario>, val misfits: List<Misfit>) {
    class Misfit(val scenario: Scenario, val why: String, val need: Int, val have: Int)
    val state: MapState get() = if (lines.any { it.blocks }) MapState.BLOCKED else if (lines.isNotEmpty()) MapState.WARNINGS else MapState.READY

    companion object {
        /** About how a table is set up in turns, which a finished map is not. */
        private val NOT_SHOWN = setOf("objectives-placed-first")
        /** Checks whose id ends in a piece's own id, or in a part of the table. */
        private val PER_PIECE = listOf("trench-width", "legacy-trench", "route")

        fun keyOf(id: String): String = if (id.startsWith("route-") && id.endsWith("mm")) "route-large" else PER_PIECE.firstOrNull { id.startsWith("$it-") } ?: id

        /** Takes 0.1 to 0.7 s: away from the UI thread where there is another. */
        fun of(l: MapLayout): Checked {
            val lines = MapValidator.playable(l).findings.filter { it.check.id !in NOT_SHOWN }.groupBy { keyOf(it.check.id) to it.blocks }
                .map { (k, all) -> CheckLine(k.first, k.second, all.flatMapTo(LinkedHashSet()) { it.check.cells }) }.sortedByDescending { it.blocks }
            val fits = ArrayList<Scenario>(); val not = ArrayList<Misfit>()
            val have = Maps.board(l).objectiveFeatures.size
            for (s in SCENARIOS) s.misfit(l)?.let { not += Misfit(s, it, s.objectives.size, have) } ?: run { fits += s }
            return Checked(l, lines, fits, not)
        }
    }
}

/**
 * APP-199: the map builder's editor without its screen: the map being edited, the piece selected or in hand, undo and redo, and the last check. Every change goes through
 * [MapEdit], so the map is always one the game can build; each is handed to [onSave] at once. Places are layout cells (`Maps.toBoard` gives the board's).
 */
internal class MapBuilderState(start: MapLayout, private val onSave: (MapLayout) -> Unit = {}) {
    // the same map with every piece named, which selecting needs
    var layout: MapLayout by mutableStateOf((MapEdit.setMirror(start, start.mirror && start.placements.none { it.single }) as EditResult.Done).layout)
        private set
    val board: Board by derivedStateOf { Maps.board(layout) }
    val stands: List<Stand> by derivedStateOf { standsOf(layout) }

    var selected by mutableStateOf<Picked?>(null)
        private set
    val stand: Stand? get() = selected?.let { s -> stands.firstOrNull { it.id == s.id && it.twin == s.twin } }

    /** A piece from the palette, waiting for its place. */
    var held by mutableStateOf<Piece?>(null)
        private set
    var ghost by mutableStateOf<Ghost?>(null)
        private set
    /** The selected piece is being dragged. */
    var moving by mutableStateOf(false)
        private set
    /** Why the last thing asked for was not done, until the next one. */
    var refusal by mutableStateOf<EditRefusal?>(null)
        private set
    /** How many pieces found no room when the mirror went on. */
    var dropped by mutableIntStateOf(0)
        private set
    var checked by mutableStateOf<Checked?>(null)
    /** The line of the check whose cells are marked on the map. */
    var marked by mutableStateOf<CheckLine?>(null)
    /** The check is of the map as it is now. */
    val fresh: Boolean get() = checked?.layout === layout

    private val past = ArrayDeque<MapLayout>()
    private val next = ArrayDeque<MapLayout>()
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    // ------------------------------------------------------------ choosing

    fun select(p: Picked?) { selected = p; if (p != null) held = null; ghost = null; clearNotes() }

    /**
     * A tap at ([x], [y]): selects the piece there, or the nearest within [reach] cells, or none. Where pieces lie over each other (a bridge, a piece on a hill, smoke)
     * the upper one comes first and each further tap takes the next.
     */
    fun pickAt(x: Float, y: Float, reach: Float = 0f) {
        val p = Pos(floor(x).toInt(), floor(y).toInt())
        var here = stands.filter { p in it.cells }
        if (here.isEmpty()) here = listOfNotNull(stands.map { it to gap(it.cells, x, y) }.filter { it.second <= reach }.minByOrNull { it.second }?.first)
        fun rank(s: Stand) = when { s.piece.cells.keys.any { it.up == 1 } -> 0; s.placement.onTopOf != null -> 1; s.piece.cells.values.all { it.smoke } -> 3; else -> 2 }
        val order = here.sortedBy(::rank)
        val at = order.indexOfFirst { it.id == selected?.id && it.twin == selected?.twin }
        select(order.getOrNull(if (order.isEmpty()) 0 else (at + 1) % order.size)?.let { Picked(it.id, it.twin) })
    }

    /** Whether ([x], [y]) is on the selected piece, or within [reach] cells of it. */
    fun onSelected(x: Float, y: Float, reach: Float): Boolean = stand?.let { gap(it.cells, x, y) <= reach } == true

    private fun gap(cells: Set<Pos>, x: Float, y: Float): Float =
        cells.minOf { c -> maxOf(c.x - x, x - c.x - 1, c.y - y, y - c.y - 1, 0f) }

    // ------------------------------------------------------------ a piece from the palette

    /** Takes [p] in hand (null: puts it away). */
    fun hold(p: Piece?) { selected = null; held = p; ghost = null; last = null; clearNotes() }

    /** The piece in hand is over ([x], [y]), its middle there; null when it is not over the table. */
    fun hover(at: Pair<Float, Float>?) {
        val p = held ?: return
        val c = at?.let { corner(p, it.first - p.w / 2f, it.second - p.h / 2f) }
        if (c == null) { ghost = null; last = null } else show(c) { ghostOf(MapEdit.place(layout, p, c.x, c.y), p, c, null) }
    }

    /** Sets the piece in hand down with its middle at ([x], [y]). Refused, it stays in hand and the refusal says why. */
    fun placeAt(x: Float, y: Float): Boolean {
        val p = held ?: return false
        val c = corner(p, x - p.w / 2f, y - p.h / 2f)
        val r = MapEdit.place(layout, p, c.x, c.y)
        if (!done(r)) { ghost = ghostOf(r, p, c, null); return false }
        held = null
        selectNear((r as EditResult.Done).id!!, c)
        return true
    }

    /** Lets the piece in hand go where it does not fit; what was refused stays told. */
    fun putAway() { held = null; ghost = null; last = null }

    /** The corner for a piece whose corner would be at ([x], [y]): the nearest cell where it lies wholly on the table. */
    private fun corner(p: Piece, x: Float, y: Float) =
        Pos(floor(x + 0.5f).toInt().coerceIn(0, maxOf(0, layout.w - p.w)), floor(y + 0.5f).toInt().coerceIn(0, maxOf(0, layout.h - p.h)))

    private var last: Pos? = null
    /** Works a ghost out only when it comes to another cell. */
    private fun show(at: Pos, make: () -> Ghost) { if (at != last) { last = at; ghost = make() } }

    private fun ghostOf(r: EditResult, p: Piece, at: Pos, id: String?): Ghost = when (r) {
        is EditResult.Done -> {
            // where it would really stand: across the middle a piece goes exactly there
            val all = standsOf(r.layout)
            val main = nearest(all.filter { it.id == r.id }, at)
            val with = r.layout.placements.filter { it.onTopOf == r.id }.map { it.id }.toSet()
            val riders = all.filter { it.id in with }
            Ghost(main.cells + riders.filter { it.twin == main.twin }.flatMap { it.cells }, all.filter { it.id == r.id && it !== main }.flatMapTo(LinkedHashSet()) { it.cells } + riders.filter { it.twin != main.twin }.flatMap { it.cells })
        }
        is EditResult.Refused -> {
            val cells = cellsOf(p, at.x, at.y)
            val alone = !layout.mirror || id != null && layout.placements.any { it.id == id && it.single }
            Ghost(cells, if (alone) emptySet() else cells.mapTo(LinkedHashSet()) { Pos(layout.w - 1 - it.x, layout.h - 1 - it.y) }, r.cells.mapTo(LinkedHashSet()) { Pos(it.x, it.y) }, r.reason)
        }
    }

    private fun nearest(of: List<Stand>, at: Pos): Stand = of.minBy { kotlin.math.abs(it.x - at.x) + kotlin.math.abs(it.y - at.y) }
    private fun selectNear(id: String, at: Pos) { val s = nearest(stands.filter { it.id == id }, at); selected = Picked(s.id, s.twin) }

    // ------------------------------------------------------------ dragging the selected piece

    private var grab = 0f to 0f
    fun startMove(x: Float, y: Float) { val s = stand ?: return; clearNotes(); grab = x - s.x to y - s.y; last = null; moving = true; moveTo(x, y) }

    fun moveTo(x: Float, y: Float) {
        val s = stand?.takeIf { moving } ?: return
        val c = corner(s.piece, x - grab.first, y - grab.second)
        show(c) { ghostOf(MapEdit.move(layout, s.id, c.x, c.y, s.twin), s.piece, c, s.id) }
    }

    /** Lets the dragged piece go: it stands there, or goes back where it was when it does not fit. */
    fun drop() {
        val s = stand; val at = last
        cancelMove()
        if (s == null || at == null || at == Pos(s.x, s.y)) return
        if (done(MapEdit.move(layout, s.id, at.x, at.y, s.twin))) selectNear(s.id, at)
    }

    fun cancelMove() { moving = false; ghost = null; last = null }

    // ------------------------------------------------------------ the selected piece

    val entry: PieceEntry? get() = stand?.let { entryOf(it.piece) }

    fun turn() { val s = stand ?: return; if (done(MapEdit.turn(layout, s.id))) selectNear(s.id, Pos(s.x, s.y)) }

    /** The sizes the selected piece can have: those the palette offers, and the one it has. */
    val sizes: List<Piece> get() {
        val ref = stand?.let { PieceCatalog.known(it.piece).ref } ?: return emptyList()
        val e = PieceCatalog.entry(ref.id) ?: return emptyList()
        return e.sizes.filter { it.offered || it.key == ref.size }.mapNotNull { e.piece(it.key) }
    }
    val size: String? get() = stand?.let { PieceCatalog.known(it.piece).ref?.size }
    fun resize(size: String) { val s = stand ?: return; if (size != this.size && done(MapEdit.resize(layout, s.id, size))) selectNear(s.id, Pos(s.x, s.y)) }

    val canMark: Boolean get() = stand?.let { it.placement.onTopOf == null && entry?.holdsObjective == true } == true
    val isMarked: Boolean get() = stand?.placement?.objective != null
    fun mark(on: Boolean) { val s = stand ?: return; done(MapEdit.setMarker(layout, s.id, on)) }

    fun remove() { val s = stand ?: return; if (done(MapEdit.remove(layout, s.id))) selected = null }

    /** Another piece like the selected one, at the nearest place where it fits. */
    fun copy() {
        val s = stand ?: return
        val spots = (0..layout.w - s.piece.w).flatMap { x -> (0..layout.h - s.piece.h).map { Pos(x, it) } }.sortedBy { maxOf(kotlin.math.abs(it.x - s.x), kotlin.math.abs(it.y - s.y)) * 100 + kotlin.math.abs(it.y - s.y) }
        val taken = stands.filter { it.placement.onTopOf == null && !it.piece.cells.values.all { c -> c.smoke } }.flatMapTo(HashSet()) { it.cells }
        for (at in spots) {
            if (cellsOf(s.piece, at.x, at.y).any { it in taken }) continue
            val r = MapEdit.place(layout, s.piece, at.x, at.y)
            if (r is EditResult.Done) { done(r); selectNear(r.id!!, at); return }
        }
        clearNotes(); refusal = EditRefusal.OVERLAP
    }

    /** Mirror on: the left half is copied to the right (the screen asks first). */
    fun setMirror(on: Boolean) { val r = MapEdit.setMirror(layout, on); if (on != layout.mirror && done(r)) { select(null); dropped = (r as EditResult.Done).dropped.size } }

    // ------------------------------------------------------------ undo

    private fun done(r: EditResult): Boolean {
        clearNotes()
        if (r is EditResult.Refused) { refusal = r.reason; return false }
        past.addLast(layout)
        if (past.size > STEPS) past.removeFirst()
        next.clear()
        put((r as EditResult.Done).layout)
        return true
    }

    private fun put(l: MapLayout) {
        layout = l
        canUndo = past.isNotEmpty(); canRedo = next.isNotEmpty()
        ghost = null; last = null; moving = false; marked = null
        if (stand == null) selected = null
        onSave(l)
    }

    fun undo() { if (past.isNotEmpty() && !moving) { clearNotes(); next.addLast(layout); put(past.removeLast()) } }
    fun redo() { if (next.isNotEmpty() && !moving) { clearNotes(); past.addLast(layout); put(next.removeLast()) } }

    fun clearNotes() { refusal = null; dropped = 0 }

    companion object { const val STEPS = 50 }
}

// ---------------------------------------------------------------- names

internal fun entryOf(p: Piece): PieceEntry? = PieceCatalog.known(p).ref?.let { PieceCatalog.entry(it.id) }

/** A piece as the player reads it; one no entry knows (from a file) goes by its own name. */
internal fun pieceName(p: Piece): String = entryOf(p)?.let { Tr.t(it.nameKey) } ?: shownName(p.name)

/** A piece's size: 6" x 4", with its height, and what else tells it from the entry's other sizes. */
internal fun sizeText(p: Piece): String {
    val key = PieceCatalog.known(p).ref?.size.orEmpty()
    val top = p.cells.values.maxOf { it.h + it.ob }
    val more = listOfNotNull(
        if (top > 0) Tr.t("ui.maps.size.high", "h" to top) else null,
        key.substringAfter("-gaps", "").toIntOrNull()?.let { Tr.t("ui.maps.size.gaps", "n" to it) },
        if ("-rubble" in key) Tr.t("ui.maps.size.rubble") else null,
    )
    return (listOf("${p.w}\" x ${p.h}\"") + more).joinToString(", ")
}

/**
 * A table made at random, to be changed by hand. [checked]: one the generator accepts, looked for in up to 12 tries (about 0.2 s each on a PC); else, and when none is
 * found, the first it can build.
 */
internal fun randomTable(seed: Long, checked: Boolean): MapLayout {
    val profile = MapProfile.SQUARE_36.copy(maxAttempts = 12)
    if (checked) (MapGenerator.generate(profile, seed) as? MapGenSuccess)?.let { return it.layout }
    for (attempt in 0..200) try { MapGenerator.build(profile, seed, attempt)?.let { return it } } catch (e: PlacementFailure) { continue }
    return MapEdit.empty("random", "random")
}
