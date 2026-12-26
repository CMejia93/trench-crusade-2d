package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.platform.Math

// GameState, part: SIM-12, rules of the Sultanate's warband variants and the Observer: Secret Paths, the Secrets of the House of Wisdom, the Temporal Slipstream,
// Othismos, the Anqa Guard and Explosive Charges.

// ---------- Secret Paths (Fida'i of Alamut, Sultanate p.17) ----------
/** "in contact with any edge of the battlefield and more than 8" away from all enemy models". */
fun GameState.pathCells(m: ModelState): List<Pos> {
    val foes = enemiesOf(m).filter { it.pos.x >= 0 }
    val out = ArrayList<Pos>()
    for (y in 0 until board.height) for (x in 0 until board.width) {
        val p = Pos(x, y)
        if (!board.atEdge(p)) continue          // SCENARIOS-11: the battlefield's edge, inside the rim
        if (board.passable(p) && !board.dangerous(p) && standHeight(p, m) == 0 && walkable(p, m) && foes.none { gapIn(m, p, it, it.pos) <= 8 + Geometry.EPS } && nearEnough(m, p)) out += p
    }
    return out
}
internal fun GameState.enterByPath(m: ModelState) {
    val cells = pathCells(m)
    val foes = enemiesOf(m)
    val best = cells.minWith(compareBy({ c -> foes.minOfOrNull { cheb(c, it.pos) } ?: 0 }, { it.y }, { it.x }))
    val card = CellCard(m, Names.rule("Secret Paths"), Tr.t("card.sultanate.enters_from_any_edge_of", "v" to m.def.name), cells, best)
    val at = choosers[m.side]?.chooseCell(this, card)?.takeIf { it in cells } ?: best
    m.reserve = false; m.pos = at; deployedModels += m
    note(Tr.t("log.sultanate.enters_the_battlefield_at", "m" to name(m), "atX" to at.x, "atY" to at.y, "rule" to Names.rule("Secret Paths")))
}

// ---------- Temporal Slipstream (Bow of Alamut, Sultanate p.18) ----------
/** "you can immediately redeploy the attacking model within 1" of the target model, regardless of the distance or any intervening obstacles". */
internal fun GameState.slipstream(m: ModelState, t: ModelState) {
    if (cannotBeMoved(m)) return
    val cells = ring(t.pos, clearance(m, t) + 1).filter { walkable(it, m) && !board.dangerous(it) && touch(it, m, t) }
    if (cells.isEmpty()) return
    val others = { c: Pos -> enemiesOf(m).count { it.id != t.id && touch(c, m, it) } }
    val best = cells.minWith(compareBy({ others(it) }, { cheb(it, m.pos) }, { it.y }, { it.x }))
    val go = !act.fought && others(best) == 0 && data.weaponsOf(m.def).any { it.kind == WeaponKind.MELEE } && (m.def.melee ?: 0) >= 1
    val card = CellCard(m, Tr.t("card.sultanate.temporal_slipstream"), Tr.t("card.sultanate.the_arrow_drew_blood_may", "v" to m.def.name, "v2" to t.def.name), cells, if (go) best else m.pos, m.pos, Tr.t("card.sultanate.stay_here"))
    val at = choosers[m.side]?.chooseCell(this, card)?.takeIf { it in cells } ?: (if (choosers[m.side] == null) card.suggested else m.pos)
    if (at == m.pos) return
    val from = m.pos
    m.pos = at; m.fortified = false; act.moveOpen = false; act.dashOpen = false
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.sultanate.temporal_slipstream_steps_from_to", "m" to name(m), "fromX" to from.x, "fromY" to from.y, "atX" to at.x, "atY" to at.y, "t" to name(t)))
}

// ---------- Chemistry & Alchemy (House of Wisdom, Sultanate p.22) ----------
private fun GameState.obstacle(a: Pos) = (0..1).flatMap { dx -> (0..5).map { dy -> Pos(a.x + dx, a.y + dy) } }.toSet()
/**
 * Where an Elemental Obstacle 2" wide and 6" long can stand (its top-left cell): "more than 1" away from any other terrain pieces and more than 6" from any
 * models". It is always set across the table, facing the deployment edges.
 */
fun GameState.obstacleAnchors(): List<Pos> {
    val b = board
    fun bare(p: Pos) = !b.inBounds(p) || (b.at(p) == Terrain.OPEN && b.obstacleAt(p) == 0 && b.heightAt(p) == 0 && b.featureAt(p) == null && p !in b.pieces && !b.dangerous(p))
    val all = models.filter { it.onTable && it.pos.x >= 0 }
    return (0..b.width - 2).flatMap { x -> (0..b.height - 6).map { y -> Pos(x, y) } }.filter { a ->
        val c = obstacle(a)
        c.all { p -> bare(p) && b.neighbors(p).all(::bare) } && all.none { m -> c.any { toCell(m, it) <= 6 + Geometry.EPS } }
    }
}
/**
 * At the start of the first Turn each Alchemist with Chemistry & Alchemy may set up its Elemental Obstacle. An obstacle stands more than 1" from other terrain,
 * so the first one set up limits the next: when both sides have one, the holder of the Initiative chooses who goes first (RULES-35, Rulebook p.16).
 */
internal fun GameState.elementalObstacles() {
    val builders = models.filter { it.onTable && hasKit(it, "secret-chemistry") }
    if (builders.isEmpty()) return
    val card = ChoiceCard(Names.rule("Chemistry & Alchemy"), Tr.t("card.sultanate.you_hold_the_initiative_who"), listOf(Tr.t("card.sultanate.my_side_first"), Tr.t("card.sultanate.the_opponent_first")), 0)
    val first = if (builders.map { it.side }.distinct().size == 2 && choosers[initiative]?.choose(this, card) == 1) 1 - initiative else initiative
    for (m in builders.sortedBy { if (it.side == first) 0 else 1 }) {
        val cells = obstacleAnchors()
        if (cells.isEmpty()) { note(Tr.t("log.sultanate.there_is_no_room_for", "m" to name(m), "rule" to Names.rule("Chemistry & Alchemy"))); continue }
        val mid = Pos(board.width / 2 - 1, board.height / 2 - 3)
        val best = cells.minWith(compareBy({ cheb(it, mid) }, { it.y }, { it.x }))
        val none = Pos(-1, -1)
        val at = choosers[m.side]?.chooseCell(this, CellCard(m, Names.rule("Chemistry & Alchemy"), Tr.t("card.sultanate.set_up_an_elemental_obstacle"), cells, best, none, Tr.t("card.sultanate.no_obstacle"))) ?: best
        if (at !in cells) continue
        val kinds = listOf("FIRE", "GAS", "SHRAPNEL")
        val foes = enemiesOf(m)
        // the Keyword the fewest enemies shrug off (FIRE also does nothing more to DEMONIC models)
        val auto = kinds.indices.minBy { k -> foes.count { negates(it, kinds[k]) || (kinds[k] == "FIRE" && "DEMONIC" in it.def.keywords) } }
        val k = (choosers[m.side]?.choose(this, ChoiceCard(Names.rule("Chemistry & Alchemy"), Tr.t("card.sultanate.which_keyword_does_the_elemental"), kinds, auto)) ?: auto).coerceIn(0, 2)
        board = board.withElement(obstacle(at), kinds[k])
        note(Tr.t("log.sultanate.sets_up_an_elemental_obstacle", "m" to name(m), "v" to kinds[k], "atX" to at.x, "atY" to at.y, "rule" to Names.rule("Chemistry & Alchemy")))
    }
}

// ---------- Othismos (Iron Wall Kalkan, Sultanate p.20) ----------
/**
 * The one enemy on a base of 40mm or smaller that [m], with an Iron Wall Kalkan, is in contact with, while it can still take a Move ACTION; else null.
 * A Down enemy only counts when the push takes it over a ledge where it Falls (Rulebook p.11: a Down model cannot be moved unless it falls; SIM-39).
 */
fun GameState.othismosTarget(m: ModelState): ModelState? {
    if (!hasKit(m, "iron-wall-kalkan") || m.status != Status.ACTIVE || act.movedOrCharged || act.dashed || act.heavyShot) return null
    val t = enemiesOf(m).filter { it.onTable && contact(m.pos, m, it) }.singleOrNull()?.takeIf { it.def.baseMm <= 40 && !cannotBeMoved(it) } ?: return null
    if (t.status == Status.DOWN && othismosEnd(m, t) != OthismosEnd.FALL) return null
    return t
}

/** How an Othismos push ends: the enemy goes over a ledge and Falls, is crushed against terrain, is stopped by a model, the table edge or the Bull's own path, or the Bull's Movement is spent. */
enum class OthismosEnd { FALL, CRUSHED, BLOCKED, SPENT }

/** One step of the push from the enemy's cell [tp] and the Bull's [mp]; no side effects. */
private fun GameState.othismosStep(m: ModelState, t: ModelState, tp: Pos, mp: Pos, sx: Int, sy: Int): OthismosEnd? {
    val n = Pos(tp.x + sx, tp.y + sy); val b = Pos(mp.x + sx, mp.y + sy)
    if (!board.inBounds(n)) return OthismosEnd.BLOCKED
    if (!board.passable(n) || drop(n, tp, t) > 0 || !fits(n, t)) return OthismosEnd.CRUSHED
    // the Bull is moving up behind it, so only other models are in the way
    if (crowded(n, t) { it !== m } || crowded(b, m) { it !== t } || !board.passable(b) || !fits(b, m) || Math.abs(drop(b, mp, m)) > 1 || board.dangerous(b)) return OthismosEnd.BLOCKED
    return if (ledge(tp, n, t)) OthismosEnd.FALL else null
}

/** The straight push's direction, one cell per step. */
private fun GameState.othismosDir(m: ModelState, t: ModelState): Triple<Int, Int, Double> {
    val dx = t.at.x - m.at.x; val dy = t.at.y - m.at.y; val big = maxOf(Math.abs(dx), Math.abs(dy)).toDouble()
    val sx = Math.round(dx / big).toInt(); val sy = Math.round(dy / big).toInt()
    return Triple(sx, sy, Math.hypot(sx.toDouble(), sy.toDouble()))
}

/** Where the push of [t] by [m] would end, walked without moving anything: the same steps [othismos] takes, shared with the AI. */
internal fun GameState.othismosEnd(m: ModelState, t: ModelState): OthismosEnd {
    val (sx, sy, step) = othismosDir(m, t)
    var tp = t.pos; var mp = m.pos; var left = Geometry.toInches(moveAllowanceH(m, standsUp(m)))
    while (left + Geometry.EPS >= step) {
        othismosStep(m, t, tp, mp, sx, sy)?.let { return it }
        tp = Pos(tp.x + sx, tp.y + sy); mp = Pos(mp.x + sx, mp.y + sy); left -= step
    }
    return OthismosEnd.SPENT
}
/**
 * The Bull moves up to its Movement (halved if it stood up, SIM-58) straight at the enemy, which is pushed ahead of it. Another model in the way
 * stops both; so does terrain more than 1/2" high, with an Injury Roll for the enemy; over a ledge the enemy Falls and the Bull stops. The push is not a retreat: nobody makes free strikes.
 */
internal fun GameState.othismos(m: ModelState, t: ModelState, rng: Rng) = holdLedges(rng) { othismosPush(m, t, rng) }
private fun GameState.othismosPush(m: ModelState, t: ModelState, rng: Rng) {
    act.movedOrCharged = true; m.fortified = false; t.fortified = false
    val (sx, sy, step) = othismosDir(m, t)
    val from = t.pos; val start = m.pos
    val trail = arrayListOf(from); val mine = arrayListOf(start)
    val wasDown = t.status == Status.DOWN   // APP-78: how the target's trail is drawn depends on how it began
    var left = Geometry.toInches(moveAllowanceH(m, standsUp(m)))
    while (left + Geometry.EPS >= step && !over) {
        val n = Pos(t.pos.x + sx, t.pos.y + sy); val b = Pos(m.pos.x + sx, m.pos.y + sy)
        val end = othismosStep(m, t, t.pos, m.pos, sx, sy)
        if (end == OthismosEnd.CRUSHED) {
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.sultanate.is_crushed_against_the_terrain", "t" to name(t)))
            applyHazardInjury(t, 0, rng, Tr.t("card.sultanate.is_crushed")); break
        }
        if (end == OthismosEnd.BLOCKED) break
        val down = drop(t.pos, n, t); val edge = t.pos
        t.pos = n; trail += n; left -= step
        if (end == OthismosEnd.FALL) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.sultanate.is_pushed_over_the_edge", "t" to name(t))); fallInjury(t, down, rng, edge, m.side); break }
        m.pos = b; mine += b
        if (dangerousTo(n, t)) { terrainInjury(t, n, rng); if (!t.alive) break }
    }
    if (mine.size > 1) emitMotion(Motion.Travel(m.id, mine, "move"))
    offTurn(OffTurn.FORCED_MOVE) { if (trail.size > 1) emitMotion(Motion.Travel(t.id, trail, forcedKind(wasDown))) }
    note(Tr.t("log.sultanate.pushes_from_to_othismos", "m" to name(m), "t" to name(t), "fromX" to from.x, "fromY" to from.y, "v" to t.pos.x, "v2" to t.pos.y))
    checkElimination()
}

// ---------- Anqa Guard (Sultanate p.20) ----------
/** Where an Anqa Guard (a 40mm base, here 2 x 2 cells) can be set up within 1" of [m]: its top-left cells. */
fun GameState.guardSpots(m: ModelState): List<Pos> {
    val k = Sizes.clearance(m.def.baseMm, 25)
    return ring(m.pos, k + 2).filter { a ->
        val c = altarCells(a)
        c.all { p -> board.inBounds(p) && board.at(p) == Terrain.OPEN && board.obstacleAt(p) == 0 && board.passable(p) && !board.dangerous(p) && board.heightAt(p) == board.heightAt(m.pos) } &&
            models.none { o -> o.onTable && c.any { cheb(it, o.pos) < Sizes.clearance(o.def.baseMm, 25) } } && c.minOf { cheb(it, m.pos) } == k
    }
}
/** Sets [m]'s Anqa Guard up at one of [cells]: Impassable, and Cover for whoever stands behind it. */
internal fun GameState.deployGuard(m: ModelState, cells: List<Pos>, ask: ((CellCard) -> Pos)? = null) {
    if (cells.isEmpty()) return
    val foeX = if (Deployment.isLeft(this, m.side)) board.width else -1
    val best = cells.minWith(compareBy({ cheb(it, m.pos) }, { Math.abs(it.x - foeX) }, { Math.abs(it.y - m.pos.y) }, { it.y }))
    val card = CellCard(m, Names.rule("Anqa Guard"), Tr.t("card.sultanate.set_up_the_a_mm", "rule" to Names.rule("Anqa Guard")), cells, best, m.pos, Tr.t("card.sultanate.keep_carrying_it"))
    val at = (if (ask != null) ask(card) else choosers[m.side]?.chooseCell(this, card)) ?: best
    if (at !in cells) return
    board = board.withPieces(altarCells(at)); m.usedUp += "anqa-guard"; anqaGuards[m.id] = altarCells(at)
    note(Tr.t("log.sultanate.sets_up_its_at", "m" to name(m), "atX" to at.x, "atY" to at.y, "rule" to Names.rule("Anqa Guard")))
}

// ---------- Explosive Charges (Sultanate p.20) ----------
/**
 * The terrain pieces [m] can mine after deployment: up to 8" by 8", no part of them in the enemy Deployment Zone or within 1" of a model, and removable (not
 * an objective, scenario terrain or a piece with another on top).
 */
fun GameState.minablePieces(m: ModelState): List<Set<Pos>> = undoPieces().filter { pc ->
    pc.none { Deployment.inZone(this, 1 - m.side, it) } && models.none { o -> o.onTable && o.pos.x >= 0 && pc.any { toCell(o, it) <= 1 + Geometry.EPS } } &&
        pc.none { c -> board.featureAt(c)?.let { it.isObjective || it.fixed } == true }
}
internal fun GameState.plantCharges(m: ModelState, ask: ((CellCard) -> Pos)? = null) {
    val pieces = minablePieces(m)
    if (pieces.isEmpty()) return
    val spot = pieces.associateBy { pc -> val cx = pc.map { it.x }.average(); val cy = pc.map { it.y }.average(); pc.minBy { Math.hypot(it.x - cx, it.y - cy) } }
    // the piece nearest the middle of the table, a little on the enemy's side: where its models pass or take Cover
    val goal = Pos(board.width / 2 + (if (Deployment.isLeft(this, m.side)) 2 else -2), board.height / 2)
    val best = spot.keys.minWith(compareBy({ cheb(it, goal) }, { it.y }, { it.x }))
    val none = Pos(-1, -1)
    val at = ask?.invoke(CellCard(m, Names.rule("Explosive Charges"), Tr.t("card.sultanate.hide_the_charges_on_a"), spot.keys.toList(), best, none, Tr.t("card.sultanate.do_not_plant_them"))) ?: best
    val pc = spot[at] ?: return
    m.usedUp += "explosive-charges"; hiddenCharges += GameState.HiddenCharges(m.side, pc)
}
/** Who the charges on [pc] hit: every model on the piece or touching it. */
fun GameState.chargeVictims(pc: Set<Pos>): List<ModelState> = models.filter { o -> o.onTable && (o.pos in pc || pc.any { toCell(o, it) <= Geometry.CONTACT + Geometry.EPS }) }
internal fun GameState.blowCharges(i: Int, rng: Rng) {
    val c = hiddenCharges.getOrNull(i) ?: return
    hiddenCharges.removeAt(i)
    val victims = chargeVictims(c.cells)
    val at = c.cells.minWith(compareBy({ it.y }, { it.x }))
    note(Tr.t("log.sultanate.side_detonates_its_hidden_at", "v" to ('A' + c.side), "atX" to at.x, "atY" to at.y, "size" to victims.size, "rule" to Names.rule("Explosive Charges")))
    val high = (victims + models.filter { it.onTable && it.level != 0 }).distinct().associateWith { standHeight(it.pos, it) }
    for (v in victims) if (!over && v.alive) {
        galeroBlessing(v)
        applyHazardInjury(v, 0, rng, Tr.t("card.sultanate.is_caught_by_the", "rule" to Names.rule("Explosive Charges")))
        if (v.alive && !negates(v, "SHRAPNEL")) { addBlood(v, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.sultanate.shrapnel_blood_marker_on", "v" to name(v))) }
    }
    destroyPieces(c.cells, rng, high)
    checkElimination()
}

/**
 * The terrain pieces on [cells] are gone ([Board.without]), a piece's decks with it (MOVE-17). Each model of [high] (the height it stood at) that is now lower
 * drops to the first surface it can occupy beneath it, a Fall when that is 3" or more (Rulebook p.20).
 */
internal fun GameState.destroyPieces(cells: Set<Pos>, rng: Rng, high: Map<ModelState, Int> = models.filter { it.onTable }.associateWith { standHeight(it.pos, it) }) {
    board = board.without(cells)
    for ((v, h) in high) if (v.onTable) {
        // the planks it stood on are gone: straight down, or beside the model that stood under it
        if (!board.inBounds(v.pos)) {
            val under = v.pos.flat
            v.pos = (listOf(under) + (1..3).flatMap { k -> ring(under, k).filter { it.up == 0 } }).firstOrNull { fits(it, v) && board.passable(it) && !crowded(it, v) } ?: under
        }
        if (!over && v.alive) { val d = h - standHeight(v.pos, v); if (d >= 3) fallInjury(v, d, rng) }
    }
}

// ---------- Slashing Attack (Assassin's Dagger, Sultanate p.8) ----------
/** The Assassin has moved and drawn blood with its dagger: its Dash ACTION may now take it out of the fight. */
internal fun GameState.slashDash(m: ModelState): Boolean = m.id == active?.id && act.slashed && act.movedOrCharged && !act.dashed
