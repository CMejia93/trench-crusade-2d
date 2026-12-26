package tc.engine.sim

import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.Math

// RULES-34: Mark of the Pit (Lordship of This World, Rulebook p.72). After both sides have deployed, a side with the bearer on the battlefield may move 1 terrain piece
// up to 8" by 8" with none of its own models on it 6" in any direction. House readings where the page is silent: the player may stop short; the piece is not turned; an
// objective, a piece another one stands on and the trenches of the Deployment Zones stay; it never ends on an objective or on another piece.

private const val MOVE = 6
private const val SIZE = 8

/** A way to move a piece: the table after it, the enemies carried along (with where they stand then) and those it lands on, who are deployed again. */
internal class PieceMove(val piece: TerrainFeature, val dx: Int, val dy: Int, val board: Board, val carried: List<ModelState>, val under: List<ModelState>)

private fun GameState.cellsOf(f: TerrainFeature) = f.cells.mapTo(HashSet()) { it.flat }
private fun GameState.basesOn(cells: Set<Pos>): List<ModelState> = models.filter { it.onTable && it.alive && Geometry.overlapped(it.at, rad(it)).any { c -> c.flat in cells } }

/** The terrain pieces [side] may pick. */
internal fun GameState.lordshipPieces(side: Int): List<TerrainFeature> = board.features.filter { f ->
    f.kind != FeatureKind.SMOKE && f.w <= SIZE && f.h <= SIZE && !f.fixed && !f.isObjective && f.placedOnId == null && !Maps.isZoneBank(f) && !Maps.isZoneTrench(f) &&
        cellsOf(f).let { cs ->
            cs.all { board.onBattlefield(it) && !board.hasPiece(it) } && scenario.objectives.none { o -> board.objectiveArea(o).any { it.flat in cs } } && mines.none { mi -> mi.cells.any { it.flat in cs } } &&
                board.features.none { it.placedOnId == f.id } && basesOn(cs).none { it.side == side }
        }
}

/** The move of [f] by [dx], [dy] for [side], or null when it is not allowed. */
internal fun GameState.pieceMove(side: Int, f: TerrainFeature, dx: Int, dy: Int): PieceMove? {
    if (dx == 0 && dy == 0 || dx * dx + dy * dy > MOVE * MOVE) return null
    val from = cellsOf(f); val to = from.mapTo(HashSet()) { Pos(it.x + dx, it.y + dy) }
    if (scenario.objectives.any { o -> board.objectiveArea(o).any { it.flat in to } }) return null
    val on = basesOn(from)
    val hit = basesOn(to).filter { it !in on }
    if (hit.any { it.side == side }) return null
    val next = board.moved(f, dx, dy) ?: return null
    // a carried model keeps its place on the piece: its base must fit there, on nobody's else
    for (m in on) {
        val at = m.at.shifted(dx, dy)
        if (!next.clearanceFor(baseMm(m), heightMm(m)).canStop(at)) return null
        if (models.any { o -> o !in on && o !in hit && o.onTable && o.pos.x >= 0 && Geometry.gap(at, rad(m), o.at, rad(o)) < -Geometry.EPS }) return null
    }
    return PieceMove(f, dx, dy, next, on, hit)
}

private fun Pt.shifted(dx: Int, dy: Int) = Pt(x + dx * Geometry.UNIT, y + dy * Geometry.UNIT, up)

internal fun GameState.lordshipMoves(side: Int, f: TerrainFeature): List<PieceMove> =
    (-MOVE..MOVE).flatMap { dy -> (-MOVE..MOVE).mapNotNull { dx -> pieceMove(side, f, dx, dy) } }

/** Puts the table of [p] in place, or takes it back: the carried models go with the piece. */
private fun GameState.lay(p: PieceMove, back: Board? = null) {
    val s = if (back == null) 1 else -1
    val spots = p.carried.map { it.at.shifted(s * p.dx, s * p.dy) }
    board = back ?: p.board
    p.carried.zip(spots).forEach { (m, at) -> m.pos = at.cell; m.at = at }
}

/** Where [m] may stand once it has gone [inches] straight across the table, for the AI's guess at the first two Turns; null when nothing can stand there. */
private fun GameState.ahead(m: ModelState, inches: Int): Pos? {
    val p = Pos(m.pos.x + (if (m.side == leftSide) inches else -inches), m.pos.y)
    return p.takeIf { board.onBattlefield(it) && board.passable(it) && board.obstacleAt(it) == 0 }
}

/**
 * How good the table is for [side], as the AI guesses it (nobody sees much from the trenches of the Deployment Zones): the lines of sight of each shooter, one Move
 * ahead, to every model of the other side one and two Moves ahead, by the worth of the model shot at; those of its own shooters less those of the enemy's.
 */
private fun GameState.sightWorth(side: Int, without: List<ModelState> = emptyList()): Double {
    val up = models.filter { it.onTable && it.alive && it !in without }
    val spots = up.associateWith { m -> listOfNotNull(ahead(m, 6), ahead(m, 12)) }
    return up.filter { m -> data.weaponsOf(m.def).any { it.kind == WeaponKind.RANGED && (it.range ?: 0) >= 18 } }.sumOf { a ->
        val from = ahead(a, 6) ?: return@sumOf 0.0
        spots.entries.filter { it.key.side != a.side }.sumOf { (t, at) -> at.count { seesAt(a, from, t, it) } * aiWorth(t) }.toDouble() * (if (a.side == side) 0.5 else -0.5)
    }
}

/** The AI's move: of the nearest pieces, moved 3" or 6" one of eight ways, the one that hides its models best and opens the enemy to its shooters; null when none is clearly better. */
internal fun GameState.aiLordship(side: Int): PieceMove? {
    val mine = models.filter { it.side == side && it.onTable }
    if (mine.isEmpty()) return null
    val pieces = lordshipPieces(side).sortedBy { f -> mine.minOf { m -> cellsOf(f).minOf { cheb(it, m.pos) } } }.take(4)
    val now = sightWorth(side)
    val steps = listOf(6 to 0, 3 to 0, 4 to 4, 2 to 2).flatMap { (a, b) -> listOf(a to b, -b to a, -a to -b, b to -a) }
    var best: PieceMove? = null; var top = now + 20.0
    for (f in pieces) for ((dx, dy) in steps) {
        val p = pieceMove(side, f, dx, dy) ?: continue
        val was = board
        lay(p)
        val v = sightWorth(side, p.under) + p.under.sumOf { aiWorth(it) } * 0.1
        lay(p, was)
        if (v > top) { top = v; best = p }
    }
    return best
}

/**
 * Mark of the Pit for each side with its bearer on the battlefield. [ask] is what a player answers with; null for the AI. A player picks the piece, then where it goes
 * (the cell that the middle of the piece is moved to), sees the table so and keeps it or not. The models it lands on are then deployed again by their own player.
 */
internal fun GameState.lordship(rng: Rng, hooks: (Int) -> AltarHooks?): List<String> {
    val out = ArrayList<String>()
    for (m in models.filter { it.onTable && it.alive && "lordship-of-this-world" in it.def.gear }) {
        val h = hooks(m.side)
        val p = (if (h == null) aiLordship(m.side) else askLordship(m, h)) ?: continue
        if (h == null) lay(p)
        val rule = Names.heading("Mark of the Pit")
        out += Tr.t("deploy.lordship", "rule" to rule, "m" to name(m), "piece" to Names.shown(p.piece.name), "x" to p.dx, "y" to p.dy)
        for (e in p.carried) out += Tr.t("deploy.lordship_carried", "m" to name(e), "x" to e.pos.x, "y" to e.pos.y)
        for (e in p.under) { deployedModels -= e; e.pos = Pos(-1, -1) }
        for (e in p.under) {
            val zone = Deployment.zoneCells(this, e.side, e).toSet()
            val cells = zone.filter { !crowded(it, e) && fits(it, e) && whollyIn(it, e, zone) }.ifEmpty { zone.filter { !crowded(it, e) } }.sortedWith(Deployment.fromOwnEdge(this, e.side))
            val auto = Deployment.aiChoose(this, e, rng).let { a -> if (a in cells) a else cells.first() }
            val card = CellCard(e, rule, Tr.t("deploy.lordship_redeploy", "m" to e.def.name), cells, auto)
            e.pos = hooks(e.side)?.chooseCell(card)?.takeIf { it in cells } ?: auto
            deployedModels += e
            out += Tr.t("deploy.lordship_redeployed", "m" to name(e), "x" to e.pos.x, "y" to e.pos.y)
        }
    }
    out.forEach { note(it) }   // the one part of the deployment that changes the table: both players find it in the game log
    return out
}

private fun GameState.askLordship(m: ModelState, h: AltarHooks): PieceMove? {
    val rule = Names.heading("Mark of the Pit")
    while (true) {
        val pieces = lordshipPieces(m.side).filter { f -> lordshipMoves(m.side, f).isNotEmpty() }
        if (pieces.isEmpty()) return null
        val cells = pieces.flatMap { f -> f.cells.filter { it.up == 0 } }.sortedWith(compareBy({ it.y }, { it.x }))
        val leave = m.pos.flat
        val auto = aiLordship(m.side)
        val at = h.chooseCell(CellCard(m, rule, Tr.t("deploy.lordship_piece"), cells, auto?.piece?.cells?.first { it.up == 0 } ?: leave, leave, Tr.t("deploy.lordship_none")))
        val f = pieces.firstOrNull { at in it.cells } ?: return null
        val mid = f.cells.filter { it.up == 0 }.minWith(compareBy({ c -> Math.abs(2 * c.x - (2 * f.x + f.w - 1)) + Math.abs(2 * c.y - (2 * f.y + f.h - 1)) }, { it.y }, { it.x }))
        val moves = lordshipMoves(m.side, f).associateBy { Pos(mid.x + it.dx, mid.y + it.dy) }
        val best = auto?.takeIf { it.piece === f }?.let { Pos(mid.x + it.dx, mid.y + it.dy) } ?: mid
        val to = h.chooseCell(CellCard(m, rule, Tr.t("deploy.lordship_where", "piece" to Names.shown(f.name)), moves.keys.toList(), best, mid, Tr.t("deploy.lordship_other")))
        val p = moves[to] ?: continue
        val was = board
        lay(p)
        val text = if (p.under.isEmpty()) Tr.t("deploy.lordship_keep") else Tr.t("deploy.lordship_keep_under", "names" to p.under.joinToString(", ") { it.def.name })
        when (h.choose(ChoiceCard(rule, text, listOf(Tr.t("deploy.lordship_yes"), Tr.t("deploy.lordship_again"), Tr.t("deploy.lordship_none")), 0))) {
            0 -> return p
            1 -> lay(p, was)
            else -> { lay(p, was); return null }
        }
    }
}
