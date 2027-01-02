package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.dice.SuccessRoll
import tc.engine.sim.GameState.Plan
import tc.engine.platform.PriorityQueue
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.copyOfMap
import tc.engine.platform.putIfAbsent
import tc.engine.platform.Math

// GameState, part: movement and charges (dash dice and budgets, pathfinding, move/retreat/charge plans, SKIRMISHER evade, walking with its hazards and falls, forced moves, mines). See docs/agent-reference.md, "sim/ file layout".

/** Extra DICE on a Dash's Risky roll: Fanfare (+1) near an instrument, and the Janissaries' Mehterân (+1 more). */
fun GameState.dashDice(m: ModelState): Int = dashDiceParts(m).sumOf { it.second }
/** What the Dash dice are made of: (label, DICE). */
fun GameState.dashDiceParts(m: ModelState): List<Pair<String, Int>> = buildList {
    if (nearInstrument(m)) add(Tr.t("mod.friendly_item_within", "rule" to Names.heading("Fanfare"), "item" to Names.rule("Musical Instrument"), "r" to AuraRadius.INSTRUMENT) to 1)
    // Regimental Kaşik (Rulebook p.73): an instrument for the Mehterân alone
    if ((nearInstrument(m) || nearKasik(m)) && ("mehteran" in m.def.abilities || "janissary-veteran" in m.def.abilities)) add(Tr.t("mod.rule_of", "rule" to Names.rule("Mehteran"), "of" to Names.modelNamed("Janissary")) to 1)
    if ("blind-rage" in m.def.abilities) add(Names.rule("Blind Rage") to 1)
    if (hasKit(m, "thunderbolt-of-alamut")) add(Names.rule("Thunderbolt of Alamut") to 1)
    if (hasKit(m, "formula-startling-speed")) add(Tr.t("mod.formula", "rule" to Names.rule("Startling Speed")) to 1)
    if ("rapid-assault" in m.def.abilities) add(Names.rule("Rapid Assault") to 1)
    if (wrathAura(m) != 0) add(Tr.t("mod.model_within", "rule" to Names.rule("Seething Heat"), "model" to Names.modelNamed("Desecrated Saint"), "r" to AuraRadius.WRATH) to wrathAura(m))
    if (sideHas(m.side, "starving-masses") && "ELITE" !in m.def.keywords && "MERCENARY" !in m.def.keywords) add(Tr.t("mod.not_elite", "rule" to Names.rule("Starving Masses")) to 1)
    if (goadedForth(m) != 0) add(Tr.t("mod.friendly_model_in_sight", "rule" to Names.rule("Goaded Forth"), "model" to Names.modelNamed("Yoke Fiend"), "r" to 8) to goadedForth(m))
    if ("mad-dash" in m.def.abilities) add(Tr.t("mod.rule_of", "rule" to Names.rule("Mad Dash"), "of" to Names.modelNamed("Ecclesiastic Prisoner")) to 1)
    if ("sprinter" in m.def.abilities) add(Names.rule("Sprinter") to 1)
    if ("injury-leg-wound" in m.def.abilities) add(Names.rule("Leg Wound") to -1)
    if (m.id in drankFilth) add(Names.rule("Cup of Filth") to 1)   // Rulebook p.69
    if (hasKit(m, "armour-of-cobar")) add(Names.heading("Weight of Sins") to -1)   // Rulebook p.67
    if (rhadamanthine(m)) add(Tr.t("mod.model_within", "rule" to Names.heading("Rhadamanthine Presence"), "model" to Names.rule("Writ of Absolution"), "r" to WRIT_REACH) to 1)   // Rulebook p.75
}

/**
 * Spirit of the Beast (Bestial Skin Cloak, Rulebook p.70) on a Dash whose roll has [dice] so far: 1 when its player uses it now, 0 when it is spent or kept for a Melee
 * Attack. Suggested, and what the AI does: use it, because a failed Dash ends the Activation and there is no attack left to keep it for.
 */
internal fun GameState.beastDash(m: ModelState, dice: Int): Int {
    if (!beastReady(m)) return 0
    val rule = Names.heading("Spirit of the Beast")
    fun chance(n: Int) = Tr.pct(SuccessRoll.passChance(n + fixedTestParts(m, "RISKY DASH").sumOf { it.second }).toDouble(), 0)
    val card = ChoiceCard(rule, Tr.t("card.movement.beast_dash", "m" to m.def.name), listOf(Tr.t("card.movement.beast_use", "p" to chance(dice + 1)), Tr.t("card.movement.beast_keep", "p" to chance(dice))), 0)
    if ((choosers[m.side]?.choose(this, card) ?: 0) != 0) return 0
    m.beastTurn = turn
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.beast_hit", "rule" to rule, "m" to name(m)))
    return 1
}

/** PILGRIM models without ELITE (and Envious Yoke Fiends) must end a Dash as close as possible to an enemy that was visible when it began. */
fun GameState.pilgrimBound(m: ModelState) = "PILGRIM" in m.def.keywords && "ELITE" !in m.def.keywords
/** Path of Righteousness (Castigator, Trench Pilgrims p.10): [m] is a PILGRIM within 6" of a friendly Castigator other than itself, so its Dash is not bound. */
internal fun GameState.righteousPath(m: ModelState) = "PILGRIM" in m.def.keywords &&
    models.any { it !== m && it.side == m.side && it.onTable && it.alive && "path-of-righteousness" in it.def.abilities && within(it, m, AuraRadius.RIGHTEOUSNESS) }
/** The visible enemies a bound Dash must head for ([dashCells]); empty when the model may Dash freely. */
internal fun GameState.dashPrey(m: ModelState): List<ModelState> {
    // Envious (Envy, p.28): a Yoke Fiend without a Restraining Muzzle is bound in the same way.
    if (!pilgrimBound(m) && "envious" !in m.def.abilities) return emptyList()
    if (righteousPath(m)) return emptyList()
    // Listen Here, Children (campaign, Rulebook p.48)
    if ("PILGRIM" in m.def.keywords && models.any { it.side == m.side && it.onTable && it.alive && "listen-here-children" in it.def.abilities && within(it, m, 3) }) return emptyList()
    return enemiesOf(m).filter { sees(m, it) }
}
/** Cells a Dash of `allowance` hundredths of an inch may end on. */
fun GameState.dashCells(m: ModelState, allowance: Int, cells: Set<Pos> = moveCellsH(m, allowance, dash = true)): Set<Pos> {
    val seen = dashPrey(m)
    if (seen.isEmpty() || cells.isEmpty()) return cells
    return nearestEnds(seen, cells) { c, e -> gapIn(m, c, e, e.pos) }
}
/**
 * MOVE-10: the ends that are as close as possible to any one of `prey` (Rulebook p.26, PILGRIM: "an enemy model", the player's choice): for each enemy the
 * ends nearest it, in inches between the bases (`gap`), all of them together.
 */
internal fun <T> nearestEnds(prey: List<ModelState>, ends: Collection<T>, gap: (T, ModelState) -> Double): Set<T> {
    val out = HashSet<T>()
    for (e in prey) {
        val d = ends.map { it to gap(it, e) }
        val best = d.minOfOrNull { it.second } ?: return out
        for ((end, g) in d) if (g <= best + Geometry.EPS) out += end
    }
    return out
}
/** Slow (Scripture Guardian, Mercenaries p.11) and Slow and Creeping (Trench Ghosts, Heretic Legions p.14): the model counts as Movement 3" when it takes a Dash ACTION. */
private const val SLOW_DASH = 300
private fun slowDash(m: ModelState) = "slow" in m.def.abilities || "slow-and-creeping" in m.def.abilities
/** Why the Dash area of [m] is smaller than its Move area, in words for the map (MOVE-9); null when no rule narrows it. */
fun GameState.dashLimit(m: ModelState, standing: Boolean = false): String? = listOfNotNull(
    if (slowDash(m) && moveAllowanceH(m, standing) > SLOW_DASH) Tr.t("prompt.dash_slow", "rule" to Names.rule(if ("slow" in m.def.abilities) "Slow" else "Slow and Creeping")) else null,
    if (dashPrey(m).isNotEmpty()) Tr.t("prompt.dash_bound", "rule" to if (pilgrimBound(m)) "PILGRIM" else Names.rule("Envious")) else null,
).joinToString(" · ").ifEmpty { null }
/** Machine Armour halves the Charge Bonus (D3); Celtic Machine Armour (Kingdom of Alba) keeps the full D6. */
internal fun GameState.bulkyCharge(m: ModelState) = data.gearOf(m.def).any { "BULKY" in it.tags } && "celtic-machine-armour" !in m.def.abilities
/** Hundredths of an inch a Move (or a Dash) could still cover right now. */
fun GameState.moveBudgetH(): Int { val m = active ?: return 0; return if (multiStep && act.moveOpen) act.moveLeft else if (!act.movedOrCharged) moveAllowanceH(m, act.standingUp) else 0 }
fun GameState.dashBudgetH(): Int { val m = active ?: return 0; if (data.gearOf(m.def).any { it.id == "book-of-battle-prayers" }) return 0; return if (multiStep && act.dashOpen) act.dashLeft else if (!act.dashed) moveAllowanceH(m, act.standingUp).let { a -> if (slowDash(m)) minOf(SLOW_DASH, a) else a } else 0 }
/** Whole inches a Move (or a Dash) could still cover right now (for the screen; [moveBudgetH] has the fractions). */
fun GameState.moveBudget(): Int = moveBudgetH() / Geometry.UNIT
fun GameState.dashBudget(): Int = dashBudgetH() / Geometry.UNIT

private val NO_BONUS = listOf(0)
private val D6 = (1..6).toList()
private val D3 = D6.map { (it + 1) / 2 }   // a D6 halved, rounded up
private fun highestOfTwo(die: List<Int>) = die.flatMap { a -> die.map { b -> maxOf(a, b) } }
private val TWO_D6 = highestOfTwo(D6)
private val TWO_D3 = highestOfTwo(D3)
/** Incoming (campaign, Rulebook p.57): one more die, of the kind the model rolls, and the highest counts. */
private fun oneMore(bonuses: List<Int>, die: List<Int>) = bonuses.flatMap { a -> die.map { b -> maxOf(a, b) } }

/** Every equally likely Charge Bonus the model can roll, in inches. */
internal fun GameState.chargeBonuses(m: ModelState, t: ModelState? = null): List<Int> = baseBonuses(m, t).let { if (it !== NO_BONUS && "incoming" in m.def.abilities) oneMore(it, if (bulkyCharge(m) || indolent(m)) D3 else D6) else it }
private fun GameState.baseBonuses(m: ModelState, t: ModelState?): List<Int> = when {
    "charge-of-hatred" in m.def.abilities || noChargeBonus(m, t) -> NO_BONUS
    bulkyCharge(m) -> D3
    "shock-charge" in m.def.abilities -> if (indolent(m)) TWO_D3 else TWO_D6
    indolent(m) -> D3
    else -> D6
}
/** The Movement Characteristic a Charge starts from, before the Charge Bonus: 12" with Charge of Hatred (Court p.37), otherwise [GameState.moveStat]. */
fun GameState.chargeMove(m: ModelState): Int = if ("charge-of-hatred" in m.def.abilities) 12 else moveStat(m)
/**
 * Hundredths of an inch a Charge covers with this Charge Bonus: at most 12" (Rulebook p.18), halved for a model that stood up in this Activation (p.11, p.23),
 * keeping its half inch (p.15), but not with Relentless (Desecrated Saint, Court p.15) or Frightening Speed (Black Grail p.15).
 */
internal fun GameState.chargeReachH(m: ModelState, bonus: Int, standing: Boolean): Int = standUpHalf(m, hundredths(minOf(12, chargeMove(m) + bonus)), standing)
/** How many cells of a Charge's route the Movement alone covers; the rest needs the Charge Bonus (Rulebook p.18), for the route picture. */
fun GameState.chargeSplit(m: ModelState, plan: Plan): Int = chargeReachH(m, 0, active?.id == m.id && act.standingUp).let { h -> plan.cum.count { it <= h } }
/** Chance that a charge along `plan` reaches its target: the Charge Bonus distribution of the model against the distance needed. */
fun GameState.chargeChance(m: ModelState, plan: Plan, target: ModelState? = null): Double {
    val bonuses = chargeBonuses(m, target)
    val standing = active?.id == m.id && act.standingUp
    val ok = bonuses.count { b -> chargeReachH(m, b, standing) >= plan.needH }
    return ok.toDouble() / bonuses.size
}

/** Weltschmerz Weave (Shroud of Balak): no Dash ACTIONS. */
fun GameState.noDash(m: ModelState) = data.gearOf(m.def).any { it.id == "shroud-of-balak" } || "dignified-conduct" in m.def.abilities
private class Node(val pos: Pos, val cost: Int, val risk: Int, val len: Int = 0)
/** The order cells are looked at in: cheapest, least risk, shortest, then by place, from the top left or ([d] = -1) from the bottom right. */
private class NodeOrder(private val d: Int) : Comparator<Node> {
    override fun compare(a: Node, b: Node): Int =
        if (a.cost != b.cost) a.cost.compareTo(b.cost) else if (a.risk != b.risk) a.risk.compareTo(b.risk) else if (a.len != b.len) a.len.compareTo(b.len)
        else if (a.pos.y != b.pos.y) (a.pos.y - b.pos.y) * d else (a.pos.x - b.pos.x) * d
}
/**
 * SIM-48: equal routes are settled from the mover's own table edge, so both sides find the same ways over a table that is the same turned half way round (which cell
 * comes first decides where a straight run starts, and so what is in reach).
 */
private val FROM_LEFT = NodeOrder(1)
private val FROM_RIGHT = NodeOrder(-1)
private fun GameState.fromRight(m: ModelState?) = m != null && m.side != leftSide
/** The same for the cells a model might end on ([FROM_LEFT]): the row, then the column. */
internal fun GameState.placeOrder(m: ModelState): Comparator<Pos> { val d = if (fromRight(m)) -1 else 1; return Comparator { a, b -> if (a.y != b.y) (a.y - b.y) * d else (a.x - b.x) * d } }
/** `transit` are cells the route may pass through but not stop on (a friendly model stands there). */
/**
 * `jumps`: cells entered by Jumping Over a Gap from their parent (Rulebook p.20). `alt`: a second search (with jumps) whose routes serve the cells in `viaAlt`.
 */
/**
 * MOVE-13: `overs`: cells entered by Climbing Over a thin piece from their parent (Rulebook p.19, [climbOversFrom]). `blocked`: cells the search could not
 * enter only because a climb onto them was refused ([ClimbBlock]); cells it reached another way are left out.
 */
internal class Search(val cost: Map<Pos, Int>, val risk: Map<Pos, Int>, val parent: Map<Pos, Pos>, val flyFrom: Pos? = null, val transit: Set<Pos> = emptySet(),
                      val jumps: Set<Pos> = emptySet(), val alt: Search? = null, val viaAlt: Set<Pos> = emptySet(), pathCost: Map<Pos, Int>? = null,
                      val overs: Set<Pos> = emptySet(), val blocked: Map<Pos, ClimbBlock> = emptyMap(), val origin: Pt? = null,
                      /** MOVE-26: for a flight that has to go round a roof or a floor, the cells it turns at ([Flights]). */
                      val ways: Map<Pos, List<Pos>> = emptyMap(),
                      /** MOVE-29: the steps the search could take, for [thinBlocks]; null where nobody climbs. */
                      val step: ((Pos, Pos) -> Boolean)? = null) {
    /** The costs along this search's own routes (`cost` may hold `alt`'s for the cells in `viaAlt`). */
    val pathCost: Map<Pos, Int> = pathCost ?: cost
    /** Cells a model can end its move on, with what it costs to get there. */
    val dest: Map<Pos, Int> get() = if (transit.isEmpty()) cost else cost.filterKeys { it !in transit }
}

/**
 * Trench walls up to 3" high are treated as Open terrain (rulebook p.19): a step between a TRENCH cell and the ground beside it that rises or
 * drops no more than 3" is an ordinary move, with no climb, no Falling roll and no extra movement. MOVE-23: only the trench's own walls are: the higher cell
 * is trench floor, a trench's bank ([trenchBank]) or the table beside a dug trench, with no obstacle on it. Crates, walls and platforms beside a trench are climbed.
 */
fun GameState.trenchWall(from: Pos, to: Pos, m: ModelState? = null): Boolean {
    if ((board.at(from) != Terrain.TRENCH && board.at(to) != Terrain.TRENCH) || Math.abs(standHeight(to, m) - standHeight(from, m)) > 3) return false
    val top = higher(from, to, m)
    return trenchBank(top) || (board.obstacleAt(top) == 0 && (board.at(top) == Terrain.TRENCH || board.groundAt(top) <= 0))
}
/** The higher of two cells for `m` (the second when they are level). */
private fun GameState.higher(from: Pos, to: Pos, m: ModelState?): Pos = if (standHeight(to, m) >= standHeight(from, m)) to else from
/** MOVE-21: a trench's bank: a zone parapet, or a trench piece's own ground, with no obstacle on it. */
private fun GameState.trenchBank(top: Pos): Boolean =
    board.obstacleAt(top) == 0 && board.featureAt(top).let { Maps.isParapet(it) || it?.kind == FeatureKind.TRENCH_CORRIDOR }
/**
 * MOVE-16, MOVE-21: a side of a trench's bank (a zone parapet, or a trench piece's own raised ground) that rises or drops no more than 3" is Open terrain: a
 * trench wall (Rulebook p.19, Terrain), on its outer side too. Any other side of more than 1" (stairs from the side, platforms, bastions, gun decks) is a Climb
 * unless it has a ladder. That is stricter than p.30, which leaves steep sides of raised ground up to 3" Open: Christian's rule (2026-12-23), since only
 * ladders, ramps, ropes and stairs are climbed with no Risky roll. The higher of the two cells carries no obstacle: a wall or blocker on the bank is not its side.
 */
fun GameState.raisedSide(from: Pos, to: Pos, m: ModelState? = null): Boolean =
    Math.abs(standHeight(to, m) - standHeight(from, m)) <= 3 && trenchBank(higher(from, to, m))
/** A step that is Open terrain whatever its height, up to 3": a trench wall ([trenchWall], p.19) or a side of a trench's bank ([raisedSide]). */
fun GameState.openStep(from: Pos, to: Pos, m: ModelState? = null) =
    // MOVE-17: the edge of a deck is neither a trench wall nor a side of a trench's bank
    if ((from.up != 0 || to.up != 0) && (if (standHeight(from, m) > standHeight(to, m)) from else to).up != 0) false else trenchWall(from, to, m) || raisedSide(from, to, m)
/**
 * MOVE-17: a step a deck does not allow. Up onto one by more than 1" only by a ladder or stairs, or as a Climb where a post or a wall holds it up, never at an
 * open edge (Rulebook p.19: a Climb needs a surface to climb); and no step of more than 1" up or down through a deck overhead: the model steps out from under
 * it first (a deck's top is a surface like any other, p.20: a Fall lands on the first one below). MOVE-26: nor through the stone over a door or a window
 * ([Board.underLintel]), and half the base needs room all the way ([risesClear]).
 */
internal fun GameState.deckBars(from: Pos, to: Pos, m: ModelState?): Boolean {
    if (!board.roofed) return false
    val a = standHeight(from, m); val b = standHeight(to, m)
    if (Math.abs(a - b) <= 1) return false
    if (to.up != 0 && b > a && !board.decks.getValue(to).climbed && !board.ladderBetween(from, to) && !handholds(from, to, m)) return true
    return !risesClear(from, to, m)
}
/**
 * MOVE-26: nothing lies between the lower and the higher of two cells for the body of `m` going up or down there: no deck over either, no stone over a door the lower one
 * stands in, and over the lower one an opening at least half the base wide (Rulebook p.19, Moving through Openings).
 */
internal fun GameState.risesClear(from: Pos, to: Pos, m: ModelState?): Boolean {
    val a = standHeight(from, m); val b = standHeight(to, m); val top = maxOf(a, b)
    if (!overhead(from, top, m) || !overhead(to, top, m)) return false
    val low = if (a <= b) from else to
    if (board.underLintel(low)) return false
    return m == null || openAbove(low, minOf(a, b), top + Geometry.bodyHeight(baseMm(m), heightMm(m)), if (a <= b) to else from, m)
}
/**
 * MOVE-26: over the cell `c`, from height `low` to height `top`, no deck but the one of `onto` (the cell climbed onto) lies within half the base of `m`, wherever
 * in the cell it stands: beside one edge it stands clear of it, in a slot between two it may not.
 */
internal fun GameState.openAbove(c: Pos, low: Int, top: Double, onto: Pos?, m: ModelState): Boolean {
    val r = rad(m) / 2
    if (board.decks.isEmpty() || r <= 0.5) return true
    return board.clearanceFor(baseMm(m), heightMm(m)).spots(c).any { p -> Geometry.overlapped(p, r).none { q ->
        !(q.x == c.x && q.y == c.y) && !(onto != null && onto.up != 0 && q.x == onto.x && q.y == onto.y) && board.deckOver(q).let { d -> d != null && d.h > low && d.low < top } } }
}
/** MOVE-17: the body of `m` with its feet at height `h` clears the underside of the deck over the ground cell `c` (true with none there, or on the deck itself). */
private fun GameState.overhead(c: Pos, h: Int, m: ModelState?): Boolean {
    if (c.up != 0) return true
    val d = board.deckOver(c) ?: return true
    return d.low - h + 1e-9 >= (if (m == null) 0.0 else Geometry.bodyHeight(baseMm(m), heightMm(m)))
}
/** The steps of `m` (its own standing heights, MOVE-6; with no model the cells' heights). A step up of more than 1" is a sheer surface to Climb (a trench wall or a side of a trench's bank of up to 3" is not one, nor a face with a ladder, MOVE-5). */
fun GameState.climbs(from: Pos, to: Pos, m: ModelState? = null): Boolean {
    val up = riseOf(from, to, m)
    return up > 1 && !(up <= 3 && openStep(from, to, m)) && !(cheb(from, to) == 1 && (from in board.ladders || to in board.ladders)) && !handholds(from, to, m)
}
/**
 * MOVE-29 (Rulebook p.19, p.30): how far up `to` is for `m` stepping from `from` (below 0: down). Up from an obstacle nobody stands on (a sill, sandbags) it counts from the
 * ground under that: only what a model can stand on is a step, so a low part of a wall is no way up its high part.
 */
internal fun GameState.riseOf(from: Pos, to: Pos, m: ModelState?): Int {
    val h = standHeight(to, m); val a = standHeight(from, m)
    return if (h <= a || board.standableAt(from) || a != board.heightAt(from)) h - a else h - board.groundAt(from)
}
/**
 * MOVE-29 (Rulebook p.19, Moving through Openings; p.30): a diagonal step between two cells that are both Impassable or more than 1" above its higher end: the
 * pieces touch at a corner and leave no gap. Beside one of them alone it goes by; trench walls ([openStep]) shut nothing.
 */
internal fun GameState.pinched(from: Pos, to: Pos, m: ModelState?): Boolean {
    if (from.x == to.x || from.y == to.y || cheb(from, to) != 1 || (!raisedBase(m) && !board.besideRise(from))) return false
    val hi = higher(from, to, m); val h = standHeight(hi, m)
    fun shut(x: Int, y: Int): Boolean { val c = board.surface(x, y, h); return !board.passable(c) || (riseOf(hi, c, m) > 1 && !openStep(hi, c, m)) }
    return shut(to.x, from.y) && shut(from.x, to.y)
}
/** A step no model takes, climbing or not: through a deck ([deckBars]) or between two pieces that touch at a corner ([pinched]). */
internal fun GameState.barred(from: Pos, to: Pos, m: ModelState?): Boolean = deckBars(from, to, m) || pinched(from, to, m)
/** A base that may stand above the height of its own cell (MOVE-6), so [Board.besideRise] does not speak for it. */
private fun GameState.raisedBase(m: ModelState?) = m != null && baseMm(m) >= Geometry.RAISED_MM
fun GameState.drop(from: Pos, to: Pos, m: ModelState? = null) = standHeight(from, m) - standHeight(to, m)
/**
 * MOVE-13 (Christian, 2026-12-17; Rulebook p.15 and p.19): why a climb was refused. [ROOM]: more than half the base would not end on the surface (Model
 * Placement, p.15), and the model may not stop partway up (p.19). [MOVEMENT]: the climb needs more movement than is left, so it cannot clear the surface (p.19).
 * MOVE-29 (Christian, 2026-12-30): [NO_LANDING]: a piece nobody stands on that the move cannot end beyond either.
 */
enum class ClimbBlock { ROOM, MOVEMENT, NO_LANDING }

/**
 * MOVE-13: a step from `from` to `to`, two or more cells apart, that Climbs Over a thin piece ([climbOversFrom]): the first cell after `from` is a sheer surface
 * up. A Jump Over a Gap (the other step of more than one cell) starts down instead.
 */
fun GameState.climbsOver(from: Pos, to: Pos, m: ModelState? = null): Boolean = cheb(from, to) > 1 && climbs(from, board.lineFrom(from, to).first(), m)

/**
 * MOVE-23: a step from `from` to `to`, two or more cells apart, across a gap narrower than the base (stepped across, not Jumped: Rulebook p.20) onto a far
 * side more than 1" higher: a Climb of that height, with its Risky roll (p.19).
 */
fun GameState.climbsAcross(from: Pos, to: Pos, m: ModelState): Boolean =
    cheb(from, to) > 1 && riseOf(from, to, m) > 1 && !climbsOver(from, to, m) && !wideGap(m, gapWidth(from, to))
/** A step from `from` to `to` that Jumps Over a gap as wide as the base (Rulebook p.20): a Risky roll. */
fun GameState.jumpsOver(from: Pos, to: Pos, m: ModelState): Boolean = cheb(from, to) > 1 && !climbsOver(from, to, m) && wideGap(m, gapWidth(from, to))

/**
 * MOVE-30 (Rulebook p.20): how far down `to` is for `m` stepping from `from` (below 0: up). Down onto an obstacle nobody stands on (sandbags, a barrel) it counts to
 * the ground under that, the first surface it can occupy: the mirror of [riseOf]. `sunk`: the way down was already counted to the ground under `from` ([sinks]).
 */
fun GameState.fallOf(from: Pos, to: Pos, m: ModelState? = null, sunk: Boolean = false): Int {
    val h = standHeight(to, m); val a = if (sunk) board.groundAt(from) else standHeight(from, m)
    return if (h >= a || board.standableAt(to) || h != board.heightAt(to)) a - h else a - board.groundAt(to)
}
/** MOVE-30: after the step from `from` to `to` a Fall has been counted down to the ground under `to`, a piece nobody stands on: stepping off it is no second Fall. */
internal fun GameState.sinks(from: Pos, to: Pos, m: ModelState?, sunk: Boolean): Boolean =
    !board.standableAt(to) && ((sunk && standHeight(to, m) <= standHeight(from, m)) || falls(from, to, m, sunk))

/** A step down of 3" or more counts as Falling (a trench wall or a side of a trench's bank of 3" does not, nor climbing down a ladder, MOVE-5). */
fun GameState.falls(from: Pos, to: Pos, m: ModelState? = null, sunk: Boolean = false) = ledge(from, to, m, sunk) && !handholds(from, to, m)
/** SCENARIOS-22: an edge a model Falls over when it is thrown or knocked down there: as [falls], and also the side of a piece with handholds, which it does not climb down then. */
internal fun GameState.ledge(from: Pos, to: Pos, m: ModelState? = null, sunk: Boolean = false) =
    fallOf(from, to, m, sunk).let { it >= 3 && !(it == 3 && openStep(from, to, m)) } && !board.ladderBetween(from, to)
/** MOVE-30: a step 3" down that takes no Injury Roll because it is a trench wall, Open terrain ([openStep], Rulebook p.19): the preview and the log say so. */
internal fun GameState.wallDown(from: Pos, to: Pos, m: ModelState): Boolean = cheb(from, to) == 1 && !isFlying(m) && !levitates(m) &&
    fallOf(from, to, m) == 3 && openStep(from, to, m) && !board.ladderBetween(from, to) && !handholds(from, to, m)

/** NEGATE DIFFICULT TERRAIN: the Desecrated Saint, and the unmuzzled Yoke Fiends of the Wrath variant (Wrathful). */
fun GameState.negatesDifficult(m: ModelState) = "NEGATE DIFFICULT TERRAIN" in m.def.keywords || "wrathful" in m.def.abilities

/** Water a model can stand in: a swamp, pond or lake, a stream or a river. */
fun GameState.water(p: Pos) = board.featureAt(p)?.kind.let { it == FeatureKind.SWAMP || it == FeatureKind.STREAM } && board.at(p).let { it == Terrain.DIFFICULT || it == Terrain.DANGEROUS }
/** Abyssal Armour (Abyssal Commando, Naval Raiders p.22): water counts as Open terrain. */
private fun abyssal(m: ModelState) = "abyssal-armour" in m.def.abilities
/** Is [p] Dangerous terrain for [m]? Water is not for Abyssal Armour (unless it burns). */
fun GameState.dangerousTo(p: Pos, m: ModelState?) = board.dangerous(p) && !onBack(p, m) && !(m != null && abyssal(m) && p !in board.fire && water(p))
/** Abyssal Armour: touching water whose area is larger than a 32mm base (two cells or more here), the model counts as in Cover. */
internal fun GameState.inWaterCover(m: ModelState) = abyssal(m) && m.onTable && (board.neighbors(m.pos) + m.pos).any { water(it) && (board.featureAt(it)?.cells?.size ?: 0) >= 2 }
/** Illusions (Golden Calf Altar, Heretic Legions p.16): within 3" of an enemy that carries one, all ground is Difficult terrain, even for FLYING models. */
private fun GameState.illusions(pm: ModelState, to: Pos) = calfBearers.isNotEmpty() && !negatesDifficult(pm) && calfBearers.any { it.side != pm.side && it.alive && it.onTable && withinAt(it, it.pos, pm, to, 3) }

/**
 * Movement spent entering `to`, in hundredths of an inch (Rulebook p.17: moves are measured in inches, in any direction): 1" across a cell side, 1.41" across
 * a corner; difficult ground costs double (also swamp water, which is Dangerous too), a climb costs its height, and so does going up a trench wall (MOVE-23).
 */
fun GameState.stepCost(from: Pos, to: Pos): Int = maxOf(levelCost(from, to), heightCost(from, to))

/**
 * The part of [stepCost] that is height, whatever the step's length (Rulebook p.19): every step up of more than 1", be it a climb, a ladder (MOVE-5) or a
 * trench wall ([trenchRise]), and a ladder going down; 0 for any other step.
 */
private fun GameState.heightCost(from: Pos, to: Pos): Int {
    val up = riseOf(from, to, pathMover)
    return if (up > 1) up * Geometry.UNIT else if (board.ladderBetween(from, to) || handholds(from, to, pathMover)) Math.abs(up) * Geometry.UNIT else 0
}

/**
 * MOVE-23 (Christian, 2026-12-26): the inches a step goes up a trench wall ([openStep]) of more than 1": it takes no roll (Rulebook p.19) but uses its height in
 * movement, as a ladder does. 0 for any other step, and going down, which is free (p.20).
 */
private fun GameState.trenchRise(from: Pos, to: Pos, m: ModelState?): Int = riseOf(from, to, m).let { if (it > 1 && openStep(from, to, m)) it else 0 }

/** The part of [stepCost] that is length over the ground. */
private fun GameState.levelCost(from: Pos, to: Pos): Int {
    val len = if (from.x != to.x && from.y != to.y) DIAGONAL else Geometry.UNIT
    val t = board.at(to)
    val pm = pathMover
    var base = if (difficultAt(to, pm) && !(pm != null && (negatesDifficult(pm) || (abyssal(pm) && water(to))))) 2 else 1
    if (pm != null && base == 1 && illusions(pm, to)) base = 2
    if (pm != null && (t == Terrain.OPEN || t == Terrain.DANGEROUS) && base == 1 && meridianumAt(pm, to)) base = 2
    // Part a Path (Gluttony, p.35): a piece the Ostentatious Ornamentation touches is Difficult for enemies and Open for friends of the bearer.
    if (pm != null) for ((bearer, cells) in partedPaths()) if (to in cells) base = if (bearer.side != pm.side) 2 else 1
    return base * len
}
/** Length of a diagonal step between cell centres, in hundredths of an inch (the square root of 2). */
const val DIAGONAL = 141
/** Inches as the hundredths movement is counted in. */
fun hundredths(inches: Int) = inches * Geometry.UNIT

/** How many Risky Success Rolls or Falls the step is likely to cost (used to break ties and by the AI). */
private fun GameState.stepRisk(from: Pos, to: Pos): Int =
    (if (climbs(from, to, pathMover)) 1 else 0) + (if (dangerousTo(to, pathMover) && !dangerousTo(from, pathMover)) 1 else 0) + (if (falls(from, to, pathMover)) 1 else 0)

/** Cheapest routes by movement spent, `budget` and costs in hundredths of an inch (ties: fewest risks, then position from the mover's own edge, so results are deterministic). */
/**
 * With a `climber` (a Move, Dash or Retreat), MOVE-13: a climb is only taken onto a cell where the climber's base fits (more than half of it on the surface,
 * Rulebook p.15) and with the movement to clear all of it (p.19); a thin piece it cannot stand on is Climbed Over in one step ([climbOversFrom]). The climbs
 * refused are kept in [Search.blocked].
 */
/**
 * MOVE-14 M0 (Rulebook p.17, a Move is measured from where the base stands): with an `origin` (a point in `start`), the first straight run of each route
 * is measured from that point, not from the cell's centre, so a route starts where the base is; [Search.origin] keeps it for [planTo].
 * With [enough] (RULES-39) the search ends [CONTACT_STEP] past the first such cell it comes to, which is as far as a charge goes on.
 */
internal fun GameState.dijkstra(start: Pos, budget: Int, canStep: (Pos, Pos) -> Boolean, stopAt: (Pos) -> Boolean = { false }, jumper: ModelState? = null,
                                climber: ModelState? = null, origin: Pt? = null, enough: ((Pos) -> Boolean)? = null): Search {
    val open = canStep
    @Suppress("NAME_SHADOWING")
    val canStep: (Pos, Pos) -> Boolean = { a, b -> !barred(a, b, pathMover) && open(a, b) }
    val org = origin?.takeIf { it.cell == start && it != Pt.centreOf(start) }
    if (!board.inBounds(start)) return Search(HashMap<Pos, Int>().also { it[start] = 0 }, HashMap<Pos, Int>().also { it[start] = 0 }, emptyMap(), origin = org)   // off the table: no step leads on
    val steps = Steps(this, canStep)
    val clear = pathMover?.let { board.clearanceFor(baseMm(it), heightMm(it)) }
    // the straight run from the origin to the centre of `q`, when it is level ground of one kind ([lineRate]) and half the base is clear along it
    fun fromOrigin(q: Pos): Int? {
        if (org == null || (clear != null && !clear.lineClear(org, Pt.centreOf(q)))) return null
        val rate = lineRate(start, q, steps, centres = false)
        return if (rate == 0 || cutsCorner(start, org, steps, pathMover)) null else Math.round(org.distTo(Pt.centreOf(q)) * Geometry.UNIT * rate).toInt()
    }
    val jumps = HashSet<Pos>(); val overs = HashSet<Pos>(); val blocked = HashMap<Pos, ClimbBlock>()
    val pq = PriorityQueue<Node>(if (fromRight(pathMover)) FROM_RIGHT else FROM_LEFT)
    // APP-177: what is known of each cell, by its number: hashing a cell for every look was the slowest part of a search
    val found = Reached(board)
    fun reach(q: Pos, nc: Int, nr: Int, nl: Int, from: Pos): Boolean {
        val i = found.index(q)
        val oc = found.cost[i]
        if (oc >= 0 && !(nc < oc || (nc == oc && (nr < found.risk[i] || (nr == found.risk[i] && nl < found.len[i]))))) return false
        found.put(i, q, nc, nr, nl, from); pq.add(Node(q, nc, nr, nl))
        return true
    }
    found.put(found.index(start), start, 0, 0, 0, null); pq.add(Node(start, 0, 0, 0))
    var last = Int.MAX_VALUE
    while (true) {
        val n = pq.poll() ?: break
        if (n.cost > last) break
        val at = found.index(n.pos)
        if (found.done[at]) continue
        found.done[at] = true
        if (enough != null && last == Int.MAX_VALUE && n.pos != start && enough(n.pos)) last = n.cost + CONTACT_STEP
        if (n.pos != start && stopAt(n.pos)) continue
        val gp = found.parent[at]; val gi = if (gp == null) -1 else found.index(gp)
        for (q in board.neighbors(n.pos)) {
            if (found.done[found.index(q)] || !steps.can(n.pos, q)) continue
            val climb = climber != null && climbs(n.pos, q, climber)
            // MOVE-13: no climb onto a surface the base will not stand on; a piece nobody stands on (a wall, a barrel) is Climbed Over instead, and is not
            // marked as refused
            if (climb && !fits(q, climber!!)) { if (board.standableAt(q)) blocked.putIfAbsent(q, ClimbBlock.ROOM); continue }
            var nc = n.cost + stepCost(n.pos, q)
            var nr = n.risk + stepRisk(n.pos, q)
            var nl = n.len + (if (q.x != n.pos.x && q.y != n.pos.y) 1414 else 1000)   // straight-line length: among equally cheap routes the most direct wins
            var from = n.pos
            // MOVE-14 M0: a first step on plain ground is measured from the base's own point
            if (org != null && n.pos == start) {
                val o = if (nr == n.risk) fromOrigin(q) else null
                // any other first step (rough ground, a climb): its ground part scaled to the length from the base's point, never below its height
                nc = o ?: maxOf(heightCost(start, q), Math.round(levelCost(start, q) * org.distTo(Pt.centreOf(q)) / Pt.centreOf(start).distTo(Pt.centreOf(q))).toInt())
                nl = nc * 10
            }
            // any angle (Rulebook p.17, moves are measured in a straight line): over plain level ground the route may run straight from the cell before,
            // as a tape measure would, instead of zig-zagging along the grid
            if (gp != null && nr == n.risk) {
                if (gp == start && org != null) {
                    val sc = fromOrigin(q)
                    if (sc != null && sc < nc) { nc = sc; nl = sc * 10; from = gp; nr = found.risk[gi] }
                } else {
                    // a straight run, over Open ground or (counted double) over Difficult ground all the way
                    val run = straight(gp, q)
                    if (found.cost[gi] + run < nc) {
                        // MOVE-29: a run that could not better what is known of the cell is not worth looking at (it is the same one again, from another cell beside it, or longer)
                        val i = found.index(q); val oc = found.cost[i]; val least = found.cost[gi] + run
                        if (oc in 0 until least || (oc == least && found.risk[i] <= found.risk[gi] && found.len[i] <= found.len[gi] + run * 10)) continue
                        val rate = lineRate(gp, q, steps)
                        val sc = found.cost[gi] + run * rate
                        if (rate != 0 && sc < nc && !cutsCorner(gp, Pt.centreOf(gp), steps, pathMover)) { nc = sc; nl = found.len[gi] + run * 10; from = gp; nr = found.risk[gi] }
                    }
                }
            }
            if (nc > budget) { if (climb) blocked[q] = ClimbBlock.MOVEMENT; continue }
            if (reach(q, nc, nr, nl, from)) { if (jumps.isNotEmpty()) jumps.remove(q); if (overs.isNotEmpty()) overs.remove(q) }
        }
        if (climber != null) for (j in climbOversFrom(climber, n.pos, n.cost, budget, canStep)) {
            if (found.done[found.index(j.to)]) continue
            if (reach(j.to, n.cost + j.cost, n.risk + j.risk, n.len + j.cost * 10, n.pos)) { jumps.remove(j.to); overs += j.to }
        }
        if (jumper != null) for (j in jumpsFrom(jumper, n.pos, n.cost, budget, if (org != null && n.pos == start) org else Pt.centreOf(n.pos), open)) {
            if (found.done[found.index(j.to)]) continue
            if (reach(j.to, n.cost + j.cost, n.risk + j.risk, n.len + j.cost * 10, n.pos)) { jumps += j.to; overs.remove(j.to) }
        }
    }
    // the maps, filled in the order the cells were first reached: games walk them
    val cost = HashMap<Pos, Int>(); val risk = HashMap<Pos, Int>(); val parent = HashMap<Pos, Pos>()
    for (q in found.order) { val i = found.index(q); cost[q] = found.cost[i]; risk[q] = found.risk[i]; found.parent[i]?.let { parent[q] = it } }
    return Search(cost, risk, parent, jumps = jumps, overs = overs, blocked = blocked.filterKeys { it !in cost }, origin = org, step = canStep.takeIf { climber != null })
}

/**
 * MOVE-13 (Christian, 2026-12-17; Rulebook p.19, Climbing): from `from`, in each of the 8 directions, a sheer surface up onto a thin piece the base cannot
 * stand on (a wall, a barrel, a ledge too narrow for it), one or two cells thick, climbed and crossed in one go to where the base can stand beyond it.
 * One Risky Success Roll (the climb); the way down is part of the climb, so no Fall and no height is counted for it. Cost: the height up and the
 * thickness, that is each step's [stepCost] with the step down counted as its length only. A base too big for the first cell past the piece may take up
 * to two more cells of lower ground to find room. Each step must pass `canStep`, and the whole must fit in `budget`.
 */
internal fun GameState.climbOversFrom(m: ModelState, from: Pos, spent: Int, budget: Int, canStep: (Pos, Pos) -> Boolean): List<Jump> {
    if (isFlying(m)) return emptyList()
    var out: ArrayList<Jump>? = null
    for (dx in -1..1) for (dy in -1..1) {
        val first = thinPiece(m, from, dx, dy) ?: continue
        climbOver(m, from, first, dx, dy, budget - spent, canStep)?.let { j -> (out ?: ArrayList<Jump>(2).also { out = it }).add(j) }
    }
    return out ?: emptyList()
}
/** The cell beside `from` that way when it is a sheer surface up onto a piece the base of `m` cannot stand on. */
private fun GameState.thinPiece(m: ModelState, from: Pos, dx: Int, dy: Int): Pos? = if (dx == 0 && dy == 0) null else
    met(from.x + dx, from.y + dy, standHeight(from, m)).takeIf { board.inBounds(it) && climbs(from, it, m) && !fits(it, m) }
/** One way of [climbOversFrom]: over the piece at `first` ([thinPiece]) with `left` movement, or null when it does not come down where the base fits. */
private fun GameState.climbOver(m: ModelState, from: Pos, first: Pos, dx: Int, dy: Int, left: Int, canStep: (Pos, Pos) -> Boolean): Jump? {
    if (!canStep(from, first)) return null
    var topH = board.heightAt(first)
    var cost = stepCost(from, first); var prev = first; var top = 1; var beyond = 0; var k = 2
    while (cost <= left) {
        val c = met(from.x + dx * k, from.y + dy * k, topH)
        if (!board.inBounds(c) || !board.passable(c) || (drop(c, prev, m) > 1 && climbs(prev, c, m)) || !canStep(prev, c)) return null
        cost += levelCost(prev, c)
        // MOVE-29: the whole height is paid for where the piece, or what lies beyond it, is higher still
        val h = standHeight(c, m)
        if (h > topH) { cost += (h - topH) * Geometry.UNIT; topH = h }
        if (cost > left) return null
        if (fits(c, m)) return Jump(c, cost, 1 + (if (dangerousTo(c, pathMover) && !dangerousTo(from, pathMover)) 1 else 0), 0, 0)
        if (beyond == 0 && board.heightAt(c) >= topH - 1) { if (++top > 2) return null }   // still on the piece: at most two cells thick
        else if (++beyond > 2) return null                                                  // past it, looking for room for the base
        prev = c; k++
    }
    return null
}

/**
 * MOVE-29 (Christian, 2026-12-30; Rulebook p.19): the cells of the pieces nobody stands on that the Move `sr` of `m` comes up to and cannot climb over, and why: not the
 * movement for it, or nowhere beyond where it could end, or go on from to where it can.
 */
private fun GameState.thinBlocks(m: ModelState, sr: Search, allowance: Int): Map<Pos, ClimbBlock> {
    val step = sr.step ?: return emptyMap()
    pathMover = m
    // the cells on the way to one the Move can end on, along the routes of each search
    val on = HashSet<Pos>(); val onAlt = HashSet<Pos>()
    for (d in sr.dest.keys) {
        val alt = sr.alt?.takeIf { d in sr.viaAlt }; val seen = if (alt != null) onAlt else on; val parent = (alt ?: sr).parent
        var c: Pos? = d; while (c != null && seen.add(c)) c = parent[c]
    }
    val crossed = HashSet<Pos>(); val out = HashMap<Pos, ClimbBlock>()
    for ((from, spent) in sr.cost) for (dx in -1..1) for (dy in -1..1) {
        val first = thinPiece(m, from, dx, dy) ?: continue
        if (board.standableAt(first)) continue
        val over = climbOver(m, from, first, dx, dy, Int.MAX_VALUE / 2, step)
        val why = if (over == null) ClimbBlock.NO_LANDING else if (spent + over.cost > allowance) ClimbBlock.MOVEMENT else if (over.to !in on && over.to !in onAlt) ClimbBlock.NO_LANDING else null
        val second = met(first.x + dx, first.y + dy, board.heightAt(first)).takeIf { board.inBounds(it) && !board.standableAt(it) && board.obstacleAt(it) > 1 }
        for (c in listOfNotNull(first, second)) if (why == null) crossed += c else if (why == ClimbBlock.MOVEMENT || c !in out) out[c] = why
    }
    return out.filterKeys { it !in crossed && it !in sr.cost }
}

/** A jump from a cell over a gap: where it lands, the movement it costs (hundredths), its risk (the Risky roll, a fall on landing, Dangerous ground there) and the gap's width. */
internal class Jump(val to: Pos, val cost: Int, val risk: Int, val gap: Int, val depth: Int)

/**
 * Rulebook p.20, Jumping Over Gaps: from `from`, in each of the 8 directions, a run of cells at least 1" lower than both sides, as wide as the base
 * (a narrower gap the base just steps across, as a gap is crossed on the table) and no wider than half the Movement Characteristic (itself halved after
 * standing up, SIM-58), with the far side reachable in what is left of `budget`. A far side higher than the takeoff adds its height to the jump, and across a
 * narrow gap one more than 1" higher is a Climb with its roll ([climbsAcross], MOVE-23). `at`: where in `from` the base stands; the cost
 * is measured from there to the centre of the landing cell ([gapCost]). Its risk counts the Risky roll, a fall on landing and landing on
 * Dangerous ground from ground that is not (p.25, MOVE-24).
 */
internal fun GameState.jumpsFrom(m: ModelState, from: Pos, spent: Int, budget: Int, at: Pt = Pt.centreOf(from), canStep: (Pos, Pos) -> Boolean): List<Jump> {
    if (isFlying(m)) return emptyList()
    val hT = standHeight(from, m)
    val move = moveAllowanceH(m, standsUp(m))
    var out: ArrayList<Jump>? = null
    for (dx in -1..1) for (dy in -1..1) {
        if (dx == 0 && dy == 0) continue
        val step = if (dx != 0 && dy != 0) DIAGONAL else Geometry.UNIT
        val first = met(from.x + dx, from.y + dy, hT)
        if (!board.inBounds(first) || standHeight(first, m) > hT - 1 || !overhead(first, hT, m) || pinched(from, first, m)) continue   // not a gap: level ground or higher
        var deepest = standHeight(first, m); var k = 1; var last = first
        while (true) {
            val c = met(from.x + dx * (k + 1), from.y + dy * (k + 1), hT)
            if (!board.inBounds(c) || !overhead(c, maxOf(hT, standHeight(c, m)), m)) break
            val gap = k * step
            if (gap > Geometry.halve(move)) break
            val h = standHeight(c, m)
            if (h >= deepest + 1) {
                // the far side: at least 1" above the bottom of the gap on both sides
                // MOVE-26: up to a higher far side it rises over the take-off and the gap: no floor over either
                val clear = h <= hT || (overhead(from, h, m) && (1..k).all { overhead(met(from.x + dx * it, from.y + dy * it, hT), h, m) })
                if (clear && board.passable(c) && canStep(last, c)) {
                    val climb = maxOf(0, riseOf(from, c, m)) * Geometry.UNIT
                    val wide = wideGap(m, gap)
                    val cost = gapCost(m, at, Pt.centreOf(c), gap, climb)
                    val ok = spent + cost <= budget && (!wide || Geometry.canJump(gap, move, spent, climb, baseMm(m), budget))
                    if (ok) {
                        val fallRisk = if (fallOf(from, c, m) >= 3) 1 else 0
                        (out ?: ArrayList<Jump>(2).also { out = it }).add(Jump(c, cost, (if (wide || climb > Geometry.UNIT) 1 else 0) + fallRisk + (if (dangerousTo(c, m) && !dangerousTo(from, m)) 1 else 0), gap, minOf(hT, h) - deepest))
                    }
                }
                break
            }
            if (h > hT - 1) break
            deepest = maxOf(deepest, h); k++; last = c
        }
    }
    return out ?: emptyList()
}

/** Whether a gap of `gap` hundredths is as wide as the base of `m`: a Jump (Rulebook p.20); a narrower one is stepped across. */
private fun GameState.wideGap(m: ModelState, gap: Int): Boolean = gap >= Math.round(baseMm(m) / 25.4 * Geometry.UNIT)

/**
 * MOVE-19 (Rulebook p.20): what crossing a gap costs from the point `a` to the point `b` on its far side. A Jump: the distance between the near edges of
 * the base at `a` and at `b` (putting the model down on the far side is free), never less than the gap. A gap narrower than the base is ordinary
 * movement: the whole distance. The height of the far side is added to either. A base counts as at least one cell wide, so that a 25mm one (0.98") pays
 * for a straight 3" gap 3" and not 3.02".
 */
private fun GameState.gapCost(m: ModelState, a: Pt, b: Pt, gap: Int, climb: Int): Int {
    val d = Math.round(a.distTo(b) * Geometry.UNIT).toInt()
    if (!wideGap(m, gap)) return d + climb
    return maxOf(gap, d - maxOf(Geometry.UNIT, Math.round(baseMm(m) / 25.4 * Geometry.UNIT).toInt())) + climb
}

/** The width of the gap between the cells `from` and `to` of a jump ([jumpsFrom]), in hundredths of an inch. */
private fun gapWidth(from: Pos, to: Pos): Int = (cheb(from, to) - 1) * (if (from.x != to.x && from.y != to.y) DIAGONAL else Geometry.UNIT)

/** MOVE-17: the cell at a spot on the level something at height `h` meets there ([Board.surface]). */
private fun GameState.met(x: Int, y: Int, h: Int): Pos = board.surface(x, y, h)

/**
 * A straight run from `a` to `b` over level ground of one kind: every step allowed, none climbing, falling or risky, and half the mover's base clear
 * along it. Returns what each inch of it costs: 1 over Open ground, 2 over Difficult ground all the way (MOVE-14: Difficult ground counts double, Rulebook
 * p.19, and is measured along a straight run like any other); 0 when it is no such run (mixed ground, a climb, a hazard).
 * Whether it cuts the corner of a piece beside it is [cutsCorner]'s question, asked of the run last found here ([Steps.line]).
 */
private fun GameState.lineRate(a: Pos, b: Pos, steps: Steps, centres: Boolean = true): Int {
    val pm = pathMover
    if (centres && pm != null && !board.clearanceFor(baseMm(pm), heightMm(pm)).lineClear(Pt.centreOf(a), Pt.centreOf(b))) return 0
    var prev = a; var rate = 0
    val line = board.lineFrom(a, b)
    var tall = raisedBase(pm) || board.besideRise(a)
    for (i in line.indices) {
        val c = line[i]
        val r = steps.rate(prev, c)
        if (r == 0 || (rate != 0 && r != rate)) return 0
        rate = r; prev = c
        if (!tall) tall = board.besideRise(c)
    }
    steps.line = if (tall) line else null
    return rate
}

/**
 * MOVE-29 (Rulebook p.30): whether the straight run [lineRate] has just found in `steps`, from the point `a` in `from`, goes, however briefly, over a cell beside its own cells ([Board.lineFrom])
 * that is a Climb from the one it runs over there: it would cut through the corner of a tall piece. Only touching a cell's corner is no crossing.
 */
private fun GameState.cutsCorner(from: Pos, a: Pt, steps: Steps, m: ModelState?): Boolean {
    val line = steps.line ?: return false
    if (line.size == 1 && a == Pt.centreOf(from)) return false   // one step, straight or through a corner ([pinched])
    val b = Pt.centreOf(line.last()); var on = from; var k = 0   // the run's own cells up to here
    val dx = (b.x - a.x).toDouble(); val dy = (b.y - a.y).toDouble(); val u = Geometry.UNIT
    val sx = if (dx > 0) 1 else -1; val sy = if (dy > 0) 1 else -1
    var at = a.cell; val end = b.cell; val roofed = board.decks.isNotEmpty()
    // how far along the line (0 to 1) it meets the next edge of a cell each way
    var tx = if (dx == 0.0) 2.0 else ((if (sx > 0) at.x + 1 else at.x) * u - a.x) / dx
    var ty = if (dy == 0.0) 2.0 else ((if (sy > 0) at.y + 1 else at.y) * u - a.y) / dy
    while (true) {
        val t = minOf(tx, ty)
        if (t >= 1 - 1e-9) return false
        var x = at.x; var y = at.y
        val both = Math.abs(tx - ty) < 1e-9   // through the corner of four cells
        if (both || tx < ty) { x += sx; tx += u / Math.abs(dx) }
        if (both || ty <= t) { y += sy; ty += u / Math.abs(dy) }
        val c = if (x == end.x && y == end.y) end else if (roofed) board.surface(x, y, board.heightAt(at)) else Pos(x, y)
        at = c
        var j = k; while (j < line.size && line[j] != c) j++
        if (j < line.size) { on = c; k = j + 1 } else if (!board.inBounds(c) || climbs(on, c, m)) return true
    }
}

/** APP-177: the cells a [dijkstra] has reached, by number ([index]): cost (-1: not reached), risk, length and parent, and the order they were first reached in. */
private class Reached(board: Board) {
    private val w = board.width; private val area = w * board.height
    private val n = area * if (board.decks.isEmpty()) 1 else 2
    val cost = IntArray(n) { -1 }; val risk = IntArray(n); val len = IntArray(n); val parent = arrayOfNulls<Pos>(n); val done = BooleanArray(n)
    val order = ArrayList<Pos>()
    fun index(p: Pos): Int = p.up * area + p.y * w + p.x
    fun put(i: Int, p: Pos, c: Int, r: Int, l: Int, from: Pos?) { if (cost[i] < 0) order += p; cost[i] = c; risk[i] = r; len[i] = l; parent[i] = from }
}

/**
 * APP-177: the steps of one [dijkstra], each worked out once: whether [canStep] allows it, and what an inch of it costs in a straight run ([GameState.lineRate]:
 * 0 when it may not be taken or is risky). The runs tried from cell to cell go over the same steps again and again.
 */
private class Steps(private val g: GameState, private val canStep: (Pos, Pos) -> Boolean) {
    private val w = g.board.width; private val h = g.board.height; private val levels = if (g.board.decks.isEmpty()) 1 else 2
    private val known = ByteArray(w * h * levels * 9 * levels)
    /** MOVE-29: the cells of the run [GameState.lineRate] found last, when something tall is beside one of them; null when nothing is. */
    var line: List<Pos>? = null
    private fun key(a: Pos, b: Pos): Int {
        val dx = b.x - a.x; val dy = b.y - a.y
        if (dx !in -1..1 || dy !in -1..1 || !g.board.inBounds(a) || !g.board.inBounds(b)) return -1
        return (((a.up * h + a.y) * w + a.x) * 9 + (dy + 1) * 3 + dx + 1) * levels + b.up
    }
    fun can(a: Pos, b: Pos): Boolean {
        val k = key(a, b); if (k < 0) return canStep(a, b)
        val v = known[k].toInt()
        if (v and CAN_KNOWN != 0) return v and CAN != 0
        return canStep(a, b).also { known[k] = (known[k].toInt() or CAN_KNOWN or (if (it) CAN else 0)).toByte() }
    }
    fun rate(a: Pos, b: Pos): Int {
        val k = key(a, b); if (k < 0) return if (!canStep(a, b)) 0 else g.plainRate(a, b)
        val v = known[k].toInt()
        if (v and RATE_KNOWN != 0) return v shr RATE_AT
        val r = if (!can(a, b)) 0 else g.plainRate(a, b)
        known[k] = (known[k].toInt() or RATE_KNOWN or (r shl RATE_AT)).toByte()
        return r
    }
    private companion object { const val CAN_KNOWN = 1; const val CAN = 2; const val RATE_KNOWN = 4; const val RATE_AT = 3 }
}
private fun GameState.plainRate(from: Pos, to: Pos): Int = if (stepRisk(from, to) != 0) 0 else stepRate(from, to)

/** APP-177: a question about a cell whose answer holds for a whole search, asked once per cell. */
private fun GameState.once(ask: (Pos) -> Boolean): (Pos) -> Boolean {
    val area = board.width * board.height; val known = ByteArray(area * if (board.decks.isEmpty()) 1 else 2)
    return { p ->
        if (!board.inBounds(p)) ask(p) else {
            val i = p.up * area + p.y * board.width + p.x
            when (known[i].toInt()) { 0 -> ask(p).also { known[i] = if (it) 1 else 2 }; 1 -> true; else -> false }
        }
    }
}

/** MOVE-14: 1 for a level step over Open ground, 2 over Difficult ground (its length counted double, Rulebook p.19), 0 for anything else (a climb, a ladder). */
private fun GameState.stepRate(from: Pos, to: Pos): Int {
    if (heightCost(from, to) != 0) return 0
    val plain = if (to.x != from.x && to.y != from.y) DIAGONAL else Geometry.UNIT
    return when (levelCost(from, to)) { plain -> 1; 2 * plain -> 2; else -> 0 }
}

internal fun GameState.planTo(start: Pos, goal: Pos, sr: Search): Plan {
    if (sr.alt != null && goal in sr.viaAlt) return planTo(start, goal, sr.alt)
    if (sr.flyFrom != null) {
        // FLYING: the path is measured through the air, a straight line; MOVE-26: from corner to corner round a roof or a floor
        return flightPlan(start, sr.origin ?: Pt.centreOf(start), sr.ways[goal].orEmpty(), goal)
    }
    // the search keeps, for each cell, the cell its straight run starts from: the route walks every cell of each run
    val corners = ArrayList<Pos>(); var c = goal
    while (c != start) { corners += c; c = sr.parent.getValue(c) }
    corners += start; corners.reverse()
    val cells = ArrayList<Pos>(); val cum = ArrayList<Int>()
    // MOVE-14 M0: the corners as points (the first is where the base stands, [Search.origin]), for the line drawn and the walk
    val o = sr.origin?.takeIf { it.cell == start }
    val pts = corners.mapIndexed { i, c -> if (i == 0 && o != null) o else Pt.centreOf(c) }
    for (i in 1 until corners.size) {
        val a = corners[i - 1]; val b = corners[i]; val base = sr.pathCost.getValue(a)
        val run = board.lineFrom(a, b)
        if (run.size == 1 || b in sr.jumps || b in sr.overs) { cells += b; cum += sr.pathCost.getValue(b); continue }   // a jump or a climb over goes straight to the far side
        // along a straight run the movement grows with the distance covered (Open or Difficult ground all the way, [lineRate])
        val pa = pts[i - 1]; val whole = pa.distTo(Pt.centreOf(b)); val runCost = sr.pathCost.getValue(b) - base
        for (x in run) { cells += x; cum += if (x == b || whole < 1e-9) sr.pathCost.getValue(b) else base + Math.round(runCost * pa.distTo(Pt.centreOf(x)) / whole).toInt() }
    }
    return Plan(cells, cum, pts = pts, ptsCum = corners.map { sr.pathCost.getValue(it) })
}

internal fun GameState.walkable(p: Pos, m: ModelState? = null) = board.passable(p) && (if (m == null) !occupied(p) else !crowded(p, m) && fits(p, m))

/** FLYING models measure moves through the air: every free battlefield cell within the allowance is reachable at its straight-line distance. */
fun GameState.isFlying(m: ModelState) = "FLYING" in m.def.keywords

/** Straight-line distance between the centres of two cells, in hundredths of an inch. */
internal fun straight(a: Pos, b: Pos): Int { val dx = (a.x - b.x).toDouble(); val dy = (a.y - b.y).toDouble(); return Math.round(Math.sqrt(dx * dx + dy * dy) * Geometry.UNIT).toInt() }

/**
 * RULES-32: the enemies within 1" of [m] where it stands. It may Move or Dash as long as it stays within 1" of every one of them for the whole move
 * (Rulebook p.17); leaving any of them is a Retreat. Down enemies are enemies too.
 */
internal fun GameState.engagers(m: ModelState): List<ModelState> = rides(m).let { on -> enemiesOf(m).filter { near(it, m) && !(on && it === dragon) } }   // the Dragon does not hold a model on its back (it is terrain to it, p.87)

/** Whether the enemies within 1" of [m] hold it: it may not simply walk away from them, nor Charge. [by]: those enemies ([engagers]). */
internal fun GameState.held(m: ModelState, by: List<ModelState> = engagers(m)): Boolean = when {
    // Elitist (Witchburner): it may Move or Charge while no enemy within 1" of it is ELITE
    "elitist" in m.def.abilities -> by.any { "ELITE" in it.def.keywords }
    // Grand Anchorite, Impossible to Stop (Saint Methodius, p.17): it may Move or Charge even when it starts within 1" of enemies
    hasKit(m, "grand-anchorite") -> false
    "amalgam-rules" in m.def.abilities -> by.any { !unstoppable(m, it) }   // Unstoppable (Black Grail p.16)
    else -> by.isNotEmpty()
}

/** Inches between the base of [m] put down at the point [p] and [e]. */
private fun GameState.gapAt(m: ModelState, p: Pt, e: ModelState): Double = if (e === dragon && onBack(p.cell, m)) 0.0 else Geometry.edgeDistance(p, rad(m), standing(p.cell, m), e.at, rad(e), standing(e.pos, e))

/** RULES-32: whether the point [p] keeps [m] within 1" of all of [by]. Two such points have a straight line between them that does so all the way. */
internal fun GameState.staysBy(m: ModelState, p: Pt, by: List<ModelState>): Boolean = by.all { gapAt(m, p, it) <= 1 + Geometry.EPS }

/** [stay]: the enemies a flight may not leave (RULES-32); it flies past no other one within 1" then. */
private fun GameState.flightSearch(m: ModelState, allowance: Int, keepOffEnemies: Boolean, stay: List<ModelState> = emptyList()): Search {
    val enemies = if (keepOffEnemies) enemiesOf(m) - stay.toSet() else emptyList()
    val cost = HashMap<Pos, Int>()
    cost[m.pos] = 0
    val round = flights(m, allowance); val ways = HashMap<Pos, List<Pos>>()   // MOVE-26: under roofs and out from under them
    val k = allowance / Geometry.UNIT + 1
    for (dx in -k..k) for (dy in -k..k) {
      for (c in board.levels(m.pos.x + dx, m.pos.y + dy)) {
        if (c == m.pos || !walkable(c, m)) continue
        val way = if (round == null) null else round.to(c) ?: continue
        val turns = way?.corners.orEmpty()
        // Illusions (Golden Calf Altar): the inches flown within 3" of an enemy's Altar count twice
        val d = (way?.len ?: Math.round(m.at.distTo(Pt.centreOf(c)) * Geometry.UNIT).toInt()) + (if (calfBearers.isEmpty()) 0 else flownOver(m.pos, turns, c).count { p -> illusions(m, p) } * Geometry.UNIT)
        if (d > allowance || enemies.any { e -> meets(c, m, e) }) continue
        if (stay.isNotEmpty() && (!stay.all { e -> touch(c, m, e) } || flownOver(m.pos, turns, c).any { q -> enemies.any { e -> touch(q, m, e) } })) continue
        cost[c] = d
        if (turns.isNotEmpty()) ways[c] = turns
      }
    }
    return Search(cost, emptyMap(), emptyMap(), flyFrom = m.pos, origin = m.at, ways = ways)
}

/**
 * The cells a Move of [m] may end on, with their routes; for a Dash with [dash]. A model that starts within 1" of enemies stays with them ([engagedSearch]); one they
 * do not hold ([held]) may also walk away as if they were not there, but not with a Dash: its rule speaks of a Move or a Charge.
 */
internal fun GameState.moveSearch(m: ModelState, allowance: Int, dash: Boolean = false): Search {
    val by = engagers(m)
    if (by.isEmpty()) return freeSearch(m, allowance)
    if (dash || held(m, by)) return engagedSearch(m, allowance, by)
    // the two never share a cell or a way: one keeps more than 1" from every enemy, the other within 1" of these
    val away = freeSearch(m, allowance); val stay = engagedSearch(m, allowance, by, jumps = false)
    val cost = copyOfMap(away.cost).also { it.putAll(stay.cost) }
    return Search(cost, copyOfMap(away.risk).also { it.putAll(stay.risk) }, copyOfMap(away.parent).also { it.putAll(stay.parent) }, away.flyFrom, away.transit + stay.transit,
        away.jumps, away.alt, away.viaAlt, copyOfMap(away.pathCost).also { it.putAll(stay.pathCost) }, away.overs + stay.overs,
        (stay.blocked + away.blocked).filterKeys { it !in cost }, away.origin, away.ways + stay.ways,
        away.step?.let { a -> stay.step?.let { s -> { f: Pos, t: Pos -> a(f, t) || s(f, t) } } })
}

/** A cell of its route where [m] cannot stop: another base is there, its own does not fit, or it is within 1" of the Dragon on the ground, which it only passes or climbs (unless it is one of [by]). */
private fun GameState.noEnd(c: Pos, m: ModelState, by: List<ModelState> = emptyList()): Boolean =
    crowded(c, m) || !fits(c, m) || dragon.let { d -> d != null && d !in by && d.onTable && meets(c, m, d) }

/**
 * RULES-32 (Rulebook p.17): where [m] can Move or Dash while it stays within 1" of every enemy of [by] all the way, and of no other enemy. A jump or a climb over
 * leaves nobody either: both its ends are within 1" of them, so all of it is.
 */
private fun GameState.engagedSearch(m: ModelState, allowance: Int, by: List<ModelState>, jumps: Boolean = true): Search {
    if (isFlying(m)) return flightSearch(m, allowance, keepOffEnemies = true, stay = by)
    val others = enemiesOf(m) - by.toSet() - setOfNotNull(dragon)
    pathMover = m
    val free = once { to -> by.all { e -> touch(to, m, e) } && !crowded(to, m) { walls(m, it) } && others.none { e -> touch(to, m, e) } }
    val canStep = { from: Pos, to: Pos -> squeezes(from, to, m) && free(to) }
    val sr = if (jumps) walkOrJump(m, allowance, canStep) else dijkstra(m.pos, allowance, canStep, climber = m, origin = m.at)
    return Search(sr.cost, sr.risk, sr.parent, null, sr.cost.keys.filter { it != m.pos && noEnd(it, m, by) }.toSet(), sr.jumps, sr.alt, sr.viaAlt, sr.pathCost, sr.overs, sr.blocked, sr.origin, step = sr.step)
}

private fun GameState.freeSearch(m: ModelState, allowance: Int): Search {
    if (isFlying(m)) return flightSearch(m, allowance, keepOffEnemies = true)
    val enemies = enemiesOf(m) - setOfNotNull(dragon)
    pathMover = m
    // models move through friendly models (they just cannot stop on one); enemies stay in the way, but the Dragon is terrain (p.87): passed and climbed, not stopped beside
    val free = once { to -> !crowded(to, m) { walls(m, it) } && enemies.none { e -> touch(to, m, e) } }
    val sr = walkOrJump(m, allowance) { from, to -> squeezes(from, to, m) && free(to) }
    return Search(sr.cost, sr.risk, sr.parent, null, sr.cost.keys.filter { it != m.pos && noEnd(it, m) }.toSet(), sr.jumps, sr.alt, sr.viaAlt, sr.pathCost, sr.overs, sr.blocked, sr.origin, step = sr.step)
}

internal fun GameState.retreatSearch(m: ModelState, allowance: Int): Search { if (isFlying(m)) return flightSearch(m, allowance, keepOffEnemies = false); pathMover = m
    val free = once { to -> !crowded(to, m) { walls(m, it) } }
    val sr = walkOrJump(m, allowance) { from, to -> squeezes(from, to, m) && free(to) }
    return Search(sr.cost, sr.risk, sr.parent, null, sr.cost.keys.filter { it != m.pos && noEnd(it, m, listOfNotNull(dragon)) }.toSet(), sr.jumps, sr.alt, sr.viaAlt, sr.pathCost, sr.overs, sr.blocked, sr.origin) }

/**
 * A Move, Dash or Retreat search that may Jump Over Gaps (Rulebook p.20). The cheapest route may jump where walking round is safe but longer, so a cell
 * takes the walking route unless the jumping one has fewer Risky rolls and falls (or walking cannot get there): no roll is taken for nothing. Without any
 * jump on the way, one search.
 */
private fun GameState.walkOrJump(m: ModelState, allowance: Int, canStep: (Pos, Pos) -> Boolean): Search {
    val withJumps = dijkstra(m.pos, allowance, canStep, jumper = m, climber = m, origin = m.at)
    if (withJumps.jumps.isEmpty()) return withJumps
    val walking = dijkstra(m.pos, allowance, canStep, climber = m, origin = m.at)
    val cost = copyOfMap(walking.cost); val risk = copyOfMap(walking.risk); val viaAlt = HashSet<Pos>()
    // MOVE-23: with as many risks the cheaper route is taken when what it crosses is a narrow gap (a Climb across, rather than down into the gap and up all of
    // the far side); a Jump is not, since failing it is worse than failing a Climb
    fun jumped(c: Pos): Boolean { var at = c; while (true) { val from = withJumps.parent[at] ?: return false; if (at in withJumps.jumps && jumpsOver(from, at, m)) return true; at = from } }
    for ((c, v) in withJumps.cost) {
        val r = withJumps.risk.getValue(c)
        if (c !in cost || r < risk.getValue(c) || (r == risk.getValue(c) && r > 0 && v < cost.getValue(c) && !jumped(c))) { cost[c] = v; risk[c] = r; viaAlt += c }
    }
    return Search(cost, risk, walking.parent, alt = withJumps, viaAlt = viaAlt, pathCost = walking.cost, overs = walking.overs,
        blocked = (withJumps.blocked + walking.blocked).filterKeys { it !in cost }, origin = walking.origin, step = walking.step)
}

/** Cells the model can Move to with `allowance` inches (cannot enter within 1" of an enemy, nor leave one it started within 1" of). */
fun GameState.moveCells(m: ModelState, allowance: Int): Set<Pos> = moveCellsH(m, hundredths(allowance))
/** [moveCells] with the allowance in hundredths of an inch (what is left of a split move). */
fun GameState.moveCellsH(m: ModelState, allowance: Int, dash: Boolean = false): Set<Pos> = moveSearch(m, allowance, dash).dest.keys - m.pos
/**
 * MOVE-13: cells a Move with `allowance` hundredths could not reach only because the climb onto them is refused, with the reason (Rulebook p.15, p.19):
 * the legal-move overlay shows them as not allowed. Cells the model reaches another way are not in it. MOVE-29: with them the pieces nobody stands on that it cannot
 * climb over ([thinBlocks]), which only a tap asks about: they are not marked on the map.
 */
fun GameState.blockedClimbsH(m: ModelState, allowance: Int): Map<Pos, ClimbBlock> =
    if (isFlying(m)) emptyMap() else moveSearch(m, allowance).let { sr -> thinBlocks(m, sr, allowance) + sr.blocked.filterKeys { it !in sr.dest && it != m.pos } }

fun GameState.retreatCells(m: ModelState, allowance: Int): Set<Pos> = retreatCellsH(m, hundredths(allowance))
fun GameState.retreatCellsH(m: ModelState, allowance: Int): Set<Pos> {
    val enemies = enemiesOf(m)
    if (enemies.any { e -> near(e, m) && (data.weaponsOf(e.def).any { it.id == "tormentor-chain" } || "barbed-embrace" in e.def.abilities) }) return emptySet()   // Deadly Embrace / Barbed Embrace
    return retreatSearch(m, allowance).dest.keys.filter { it != m.pos && enemies.none { e -> if (e === dragon && !rides(m)) touch(it, m, e) else meets(it, m, e) } }.toSet()
}

/**
 * MOVE-2: the movement (hundredths of an inch) a Move or Dash spends to put the base of `m` down at the lattice point `p`, or null when it cannot: the
 * base must fit there (Rulebook p.15, Model Placement) without touching another base, and the route to the cell of `p` has its last step re-aimed at `p`
 * (the step's cost scaled by its new length, half the base clear along it as in MOVE-3), all within `budget` (the model's move by default).
 */
/** MOVE-2: whether [m]'s base can be put down at lattice point [p] as it stands now: on the ¼" lattice, where the base fits, and over no other base. */
fun GameState.canStandAt(m: ModelState, p: Pt): Boolean =
    p.x % Geometry.LATTICE == 0 && p.y % Geometry.LATTICE == 0 && board.inBounds(p.cell) && board.clearanceFor(baseMm(m), heightMm(m)).canStop(p) &&
        models.none { o -> o !== m && o.onTable && o.pos.x >= 0 && laps(p, m, o) }

/** MOVE-2: a Retreat's end point: where the base fits and more than 1" from every enemy (a Retreat leaves the combat, Rulebook p.18). */
fun GameState.retreatPointOk(m: ModelState, p: Pt): Boolean =
    canStandAt(m, p) && enemiesOf(m).none { e -> if (e === dragon && onBack(p.cell, m)) !rides(m) else Geometry.edgeDistance(p, rad(m), standing(p.cell, m), e.at, rad(e), standing(e.pos, e)) <= 1 + Geometry.EPS }

fun GameState.reachAt(m: ModelState, p: Pt, budget: Int? = null): Int? {
    val allowance = budget ?: moveAllowanceH(m, act.standingUp)
    // MOVE-14 M0: a point up to 0.71" past its cell's centre may be in reach when the centre is not, so the cell's route is searched a little further ([ROUTE_MARGIN])
    return reachAt(m, p, allowance, if (p.cell == m.pos) null else movePlanH(m, p.cell, budget = allowance + ROUTE_MARGIN))
}

/** MOVE-14: how far (hundredths) a lattice point of a cell can lie from the cell's centre, rounded up: a route is searched this much further. */
const val SPOT_MARGIN = 75

/**
 * How much further than the budget a route to a cell is searched when a point of the cell is asked for: [SPOT_MARGIN] over Difficult ground, which
 * costs double (Rulebook p.19). The same margin as [reachField]'s, so a point the field offers is one a Move may end on.
 */
const val ROUTE_MARGIN = 2 * SPOT_MARGIN

/**
 * MOVE-14 M0: the cells the straight segment from `a` to `b` crosses, in order, `a`'s own cell left out (sampled every quarter inch, so a segment that
 * clips the corner of a cell counts it).
 */
/** MOVE-17: with decks on the table, each cell on the level met from the one before ([Board.surface]); the last on `b`'s own. */
internal fun GameState.cellsAlong(a: Pt, b: Pt): List<Pos> {
    val dx = b.x - a.x; val dy = b.y - a.y
    val n = maxOf(1, Math.ceil(Math.hypot(dx.toDouble(), dy.toDouble()) / Geometry.LATTICE).toInt() * 2)
    val out = ArrayList<Pos>(); var last = a.cell; val decks = board.decks.isNotEmpty(); val end = b.cell
    for (i in 1..n) { var c = Pt(a.x + dx * i / n, a.y + dy * i / n).cell
        if (decks) c = if (c.x == end.x && c.y == end.y) end else if (c.x == last.x && c.y == last.y) last else board.surface(c.x, c.y, if (board.inBounds(last)) board.heightAt(last) else 0)
        if (c != last) { out += c; last = c } }
    return out
}

/**
 * MOVE-14 M0: a straight run from point `a` to point `b` over level ground of one kind, as a tape measure lays it (Rulebook p.17): half the base clear
 * along it (p.19, openings), every cell it crosses passable, with no climb, drop, fall or Dangerous ground, no enemy base in the way, and (for a Move or
 * Dash, `keepOff`) never within 1" of an enemy, but for those it stays with (RULES-32, [staysBy]). Returns what each inch costs: 1 over Open ground, 2 over Difficult ground all the way (p.19); 0 when
 * it is no such run.
 */
internal fun GameState.ptLineRate(m: ModelState, a: Pt, b: Pt, keepOff: Boolean = true): Int {
    if (!board.clearanceFor(baseMm(m), heightMm(m)).lineClear(a, b)) return 0
    pathMover = m
    val by = if (keepOff) engagers(m) else emptyList()
    val enemies = if (!keepOff) emptyList() else if (by.isNotEmpty() && staysBy(m, a, by) && staysBy(m, b, by)) enemiesOf(m) - by.toSet() else enemiesOf(m)
    var prev = a.cell; var rate = 0
    for (c in cellsAlong(a, b)) {
        if (!board.inBounds(c) || !board.passable(c) || stepRisk(prev, c) != 0 || barred(prev, c, m)) return 0
        val r = stepRate(prev, c)
        if (r == 0 || (rate != 0 && r != rate)) return 0
        if (enemies.any { e -> e !== dragon && touch(c, m, e) } || crowded(c, m) { walls(m, it) }) return 0
        rate = r; prev = c
    }
    // a point in the model's own cell: the ground it stands on
    if (rate == 0) { pathMover = m; rate = if (difficultAt(a.cell, m) && !negatesDifficult(m)) 2 else 1 }
    return rate
}

/**
 * [reachAt] with the route to the cell of `p` already planned (null when `p` is in the model's own cell, or no route reaches its cell): the drag ghost
 * tries 16 points per cell. MOVE-14 M0: the cheapest of a straight run from where the base stands, a straight run from the route's last corner
 * ([GameState.Plan.pts]), and the route's last step re-aimed at `p`, so on open ground a point costs its straight distance.
 */
fun GameState.reachAt(m: ModelState, p: Pt, allowance: Int, plan: Plan?): Int? {
    if (p.x % Geometry.LATTICE != 0 || p.y % Geometry.LATTICE != 0) return null
    val map = board.clearanceFor(baseMm(m), heightMm(m))
    if (!board.inBounds(p.cell) || !map.canStop(p)) return null
    if (models.any { o -> o !== m && o.onTable && o.pos.x >= 0 && laps(p, m, o) }) return null
    val c = p.cell
    // as for whole cells (touch): a Move never ends within 1" of an enemy, only a Charge does; a model that starts there stays with all of them (RULES-32)
    val by = engagers(m); val stays = by.isNotEmpty() && staysBy(m, p, by)
    if ((if (stays) enemiesOf(m) - by.toSet() else enemiesOf(m)).any { e -> !(e === dragon && onBack(c, m)) && gapAt(m, p, e) <= 1 + Geometry.EPS }) return null
    if (if (stays) c != m.pos && !by.all { touch(c, m, it) } else held(m, by)) return null
    fun dist(a: Pt) = Math.round(a.distTo(p) * Geometry.UNIT).toInt()
    var best = Int.MAX_VALUE
    if (isFlying(m)) {
        // a flight is measured through the air from the base's point (the route's own length keeps any Illusions surcharge)
        if (c == m.pos) best = dist(m.at)
        else if (plan != null && plan.pts.size > 2) {
            // MOVE-26: round a roof the last stretch goes to the spot from its own corner, or by the middle of the cell where a wall is in the way
            val a = plan.pts[plan.pts.size - 2]
            best = if (flightEndsStraight(m, a, p)) plan.ptsCum[plan.pts.size - 2] + dist(a) else plan.len + dist(Pt.centreOf(c))
        } else if (plan != null) best = plan.len - Math.round(m.at.distTo(Pt.centreOf(c)) * Geometry.UNIT).toInt() + dist(m.at)
        return best.takeIf { it <= allowance }
    }
    ptLineRate(m, m.at, p).let { r -> if (r != 0) best = dist(m.at) * r }
    if (c == m.pos) {
        if (best == Int.MAX_VALUE && map.lineClear(m.at, p)) best = dist(m.at)
    } else if (plan != null && plan.cells.isNotEmpty()) {
        val n = plan.cells.size
        val prev = if (n >= 2) plan.cells[n - 2] else m.pos
        val before = if (n >= 2) plan.cum[n - 2] else 0
        // a climb over lands in the cell; the spot inside it does not change the distance. A jump is measured to the spot itself (MOVE-19)
        if (cheb(prev, c) > 1) best = minOf(best, if (climbsOver(prev, c, m)) plan.len
            else before + gapCost(m, if (n >= 2) Pt.centreOf(prev) else m.at, p, gapWidth(prev, c), maxOf(0, riseOf(prev, c, m)) * Geometry.UNIT))
        else {
            val from = if (n >= 2) Pt.centreOf(prev) else m.at
            if (map.lineClear(from, p)) {
                // MOVE-11: a nearer spot shortens the ground covered, never the surface climbed (Rulebook p.19)
                val height = heightCost(prev, c)
                pathMover = m
                // the last step's own cost over the ground (Difficult counts double), scaled to the new length: a straight run's share of it
                // (plan.len - before) is shorter than the step itself when the run comes in at an angle
                val step = levelCost(prev, c)
                // the step's cost per inch, centre to centre (1" across a side, 1.41" across a corner, double on Difficult ground)
                val geo = Pt.centreOf(prev).distTo(Pt.centreOf(c))
                best = minOf(best, before + maxOf(height, Math.round(step * from.distTo(p) / geo).toInt()))
            }
            // the last straight run re-aimed from its own corner
            val k = plan.pts.size - 2
            if (k >= 0 && k < plan.ptsCum.size) {
                val corner = plan.pts[k]; val cc = plan.ptsCum[k]
                val r = ptLineRate(m, corner, p)
                if (r != 0 && Math.abs(cc + Math.round(corner.distTo(Pt.centreOf(c)) * Geometry.UNIT * r).toInt() - plan.len) <= 2) best = minOf(best, cc + dist(corner) * r)
            }
            // else the route to the cell's centre, then on to the point inside it (a corner the base only squeezes past on the way in)
            if (best == Int.MAX_VALUE && map.lineClear(Pt.centreOf(c), p)) {
                pathMover = m
                val rate = if (difficultAt(c, m) && !negatesDifficult(m)) 2 else 1
                best = plan.len + Math.round(Pt.centreOf(c).distTo(p) * Geometry.UNIT * rate).toInt()
            }
        }
    }
    return best.takeIf { it <= allowance }
}

/**
 * MOVE-14 M2: the movement spent by the end of each leg of a path through the ghosts `via` to `at` (hundredths, running totals), each leg measured from
 * the exact point where the one before ended ([reachAt] from there, so it bends round walls and keeps 1" from enemies by itself), or null when a leg
 * cannot be walked within what is left of `budget`. The model is set down at each ghost while its next leg is measured, then put back.
 */
fun GameState.pathLegs(m: ModelState, via: List<Pt>, at: Pt, budget: Int, dash: Boolean = false): List<Int>? {
    val home = m.at
    if (dash) { val by = engagers(m); if ((via + at).any { !staysBy(m, it, by) }) return null }   // RULES-32: a Dash leaves no enemy, whoever may walk away
    try {
        var spent = 0; val out = ArrayList<Int>(via.size + 1)
        for (p in via + at) {
            val leg = reachAt(m, p, budget - spent) ?: return null
            spent += leg; out += spent
            m.at = p
        }
        return out
    } finally { m.at = home }
}

/**
 * MOVE-2, MOVE-14: whether a Move, Dash or Retreat put down on an exact point (a Move or Dash also through its ghosts) is legal. A Move or Dash must be
 * open to the model and the whole path must fit its budget ([pathLegs]); the point's cell need not be reachable as a whole, since a point near the
 * edge of the range may be in reach when its cell's centre is not. Call of the Flesh and a Retreat keep their lists of cells, a bound Dash (PILGRIM,
 * Envious) ends on a point of its own field (MOVE-10, [reachField]); none of them takes ghosts.
 */
fun GameState.pointMoveLegal(m: ModelState, a: Action): Boolean {
    val legal = legalActions()
    return when (a) {
        is Action.Move -> {
            val at = a.at ?: return false
            val lured = m.lured != null && !act.movedOrCharged
            at.cell == a.to && (if (lured) a.via.isEmpty() && Action.Move(a.to) in legal else legal.any { it is Action.Move }) && pathLegs(m, a.via, at, moveBudgetH()) != null
        }
        is Action.Dash -> {
            val at = a.at ?: return false
            val bound = dashPrey(m).isNotEmpty()
            at.cell == a.to && legal.any { it is Action.Dash } && pathLegs(m, a.via, at, dashBudgetH(), dash = true) != null &&
                (!bound || a.via.isEmpty() && reachField(m, m.at, dashBudgetH(), MoveMode.DASH).costAt(at) != null)
        }
        is Action.Retreat -> { val at = a.at ?: return false; at.cell == a.to && Action.Retreat(a.to) in legal && retreatPointOk(m, at) }
        else -> false
    }
}

/**
 * MOVE-14 M2: walks the active model along a path through `via` to `at` (each leg the route from the end of the one before), so mines, Dangerous ground,
 * climbs, jumps and falls happen in order; stops where a leg leaves the model short of its point (a fall, a mine) or no longer Active.
 */
internal fun GameState.walkPath(m: ModelState, via: List<Pt>, at: Pt, budget: Int, rng: Rng, kind: String) = holdLedges(rng) { walkLegs(m, via, at, budget, rng, kind) }
private fun GameState.walkLegs(m: ModelState, via: List<Pt>, at: Pt, budget: Int, rng: Rng, kind: String) {
    var left = budget; val wasEnded = act.ended || over
    // M5: the whole path is one motion, along the line the ghosts showed ([legLine]); APP-183: in parts where it takes a Success Roll
    val walk = Walk(this, m, kind)
    try {
        for (p in via + at) {
            val leg = reachAt(m, p, left) ?: return
            if (p.cell != m.pos) {
                val plan = legPlan(m, p, movePlanH(m, p.cell, budget = left + ROUTE_MARGIN)) ?: return
                val after = maxOf(0, pathLeft(p, via, at))
                walk.leg(legLine(m, p, plan))
                try { walkTrail(m, plan.cells, rng, walk, after) } finally { walk.endLeg(p) }
            } else walk.to(p)
            if (m.pos != p.cell || m.status != Status.ACTIVE) return
            m.at = p
            left -= leg
            if (act.halted) return   // Defuse Mine on the leg's last cell (SIM-40)
            if ((act.ended || over) && !wasEnded) return   // a failed Risky roll on the leg's last cell ends the move there
        }
    } finally { walk.end() }
}

/**
 * APP-183: what the screen is sent of one move of [m]. A Success Roll is made where the model has got to (a Climb "when it reaches the sheer surface",
 * Rulebook p.19; a jump at the gap, p.20; DANGEROUS TERRAIN as it moves into it, p.25), so the way there is sent first, as a motion of its own ([part]).
 * A move with no such roll is one motion. [trail]: every cell walked so far, from the start.
 */
internal class Walk(private val g: GameState, private val m: ModelState, private val kind: String, /** The model a Charge goes at. */ private val target: Int = -1) {
    val trail = arrayListOf(m.pos)
    /** The line walked since the last part sent. */
    private val pts = arrayListOf(m.at)
    /** The line the current leg still has to walk; null when it is walked from cell to cell. */
    private var line: List<Pt>? = null
    /** Where in [trail] the current leg began, and where the last part sent ended (0: none was). */
    private var legAt = 0
    private var sent = 0
    /** [trail] as it was when the last part was sent: a stopped model may step back into it ([walkTrail]). */
    private var shown: List<Pos> = emptyList()
    /** MOVE-30: where in [trail] the last Fall of the move landed, and the cell it Fell from ([walkTrail]). */
    var fell = -1; private set
    var fellFrom: Pos? = null; private set
    /** MOVE-30: the log has said why a trench wall takes no Injury Roll: once in a move. */
    var wallTold = false

    /** The step just added to [trail], from [from], was a Fall. */
    fun fall(from: Pos) { fell = trail.lastIndex; fellFrom = from }

    fun to(p: Pt) { if (pts.last() != p) pts += p }
    fun leg(l: List<Pt>) { line = l; legAt = trail.lastIndex }

    /** Sends the way walked so far, before a Success Roll taken where [m] stands; nothing when it has not moved since the last one. */
    fun part() {
        if (g.motion == null || trail.lastIndex == sent) return
        val l = line
        if (l == null) stop() else {
            val (before, after) = cut(l, m.at)
            before.forEach { to(it) }; to(m.at)
            line = listOf(m.at) + after
        }
        val path = trail.drop(sent); val way = pts.toList()
        shown = trail.toList(); sent = trail.lastIndex
        pts.clear(); pts += m.at
        g.emitMotion(Motion.Travel(m.id, path, kind, way, part = true, target = target))
    }

    /** The current leg is over, at its point [p] or short of it. */
    fun endLeg(p: Pt) {
        val l = line ?: return
        line = null
        // a model that fell where it took the roll stays there: it does not go on to its point
        if (trail.last() == p.cell && (trail.lastIndex > sent || trail.lastIndex == sent && m.status == Status.ACTIVE)) l.drop(1).forEach { to(it) } else stop()
    }

    /** The line of a leg walked from cell to cell, or stopped part way: by the middles of its cells to where the base stands. */
    fun stop() {
        val from = maxOf(legAt, sent)
        if (trail.lastIndex <= from) return
        for (c in trail.subList(from + 1, trail.lastIndex)) to(Pt.centreOf(c))
        to(if (m.pos == trail.last()) m.at else Pt.centreOf(trail.last()))
    }

    /** Sends the rest of the move. After a part there is always one more motion, even with no way left, so that the move is known to be over. */
    fun end() {
        if (sent == 0) { if (trail.size > 1) g.emitMotion(Motion.Travel(m.id, trail, kind, pts, target = target)); return }
        if (trail.lastIndex < sent) {
            val path = shown.subList(trail.lastIndex, sent + 1).reversed()
            g.emitMotion(Motion.Travel(m.id, path, kind, listOf(pts.first()) + path.drop(1).dropLast(1).map { Pt.centreOf(it) } + m.at, back = true, target = target))
        } else g.emitMotion(Motion.Travel(m.id, trail.drop(sent), kind, if (pts.size > 1) pts else pts + pts, target = target))
    }

    /** The corners of the line [l] before and after the place on it nearest to [at]. */
    private fun cut(l: List<Pt>, at: Pt): Pair<List<Pt>, List<Pt>> {
        var best = Double.MAX_VALUE; var i = 0; var k = 0.0
        for (j in 0 until l.size - 1) {
            val a = l[j]; val b = l[j + 1]
            if (a.up != at.up && b.up != at.up) continue   // MOVE-17: over or under it, on another level
            val dx = (b.x - a.x).toDouble(); val dy = (b.y - a.y).toDouble(); val len = dx * dx + dy * dy
            val u = if (len == 0.0) 0.0 else (((at.x - a.x) * dx + (at.y - a.y) * dy) / len).coerceIn(0.0, 1.0)
            val d = Math.hypot(a.x + u * dx - at.x, a.y + u * dy - at.y)
            if (d < best) { best = d; i = j; k = u }
        }
        // a corner that is that place itself belongs to neither side, but the end of the line always stays
        return l.subList(1, maxOf(1, if (k == 0.0) i else i + 1)) to l.subList(if (k == 1.0 && i + 2 < l.size) i + 2 else i + 1, l.size)
    }
}

/** What is left of the path through [via] to [at] once its point [p] is reached: the straight lines between the points, in hundredths of an inch. */
private fun pathLeft(p: Pt, via: List<Pt>, at: Pt): Int = (via + at).dropWhile { it != p }.zipWithNext().sumOf { (a, b) -> Math.round(a.distTo(b) * Geometry.UNIT).toInt() }

/**
 * MOVE-18: the route `m` takes from where it stands to the point `p`, given the `plan` to the cell of `p`: the straight run to it when [reachAt] prices the
 * point as one ([ptLineRate]), else `plan`. The straight run may cross a low step the route to the middle of the cell leaves out, so it need not Climb where
 * that route does (Rulebook p.19): the ruler, the preview's rolls, the line drawn and the walk all use this one.
 */
internal fun GameState.legPlan(m: ModelState, p: Pt, plan: Plan?): Plan? {
    if (plan == null || isFlying(m)) return plan
    val rate = ptLineRate(m, m.at, p)
    if (rate == 0) return plan
    val whole = m.at.distTo(p); val len = Math.round(whole * Geometry.UNIT).toInt() * rate
    // a way round may be cheaper than straight over Difficult ground
    val priced = reachAt(m, p, Int.MAX_VALUE, plan)
    if (priced == null || priced < len) return plan
    val cells = cellsAlong(m.at, p)
    if (cells.isEmpty()) return plan
    val cum = cells.mapIndexed { i, c -> if (i == cells.lastIndex || whole < 1e-9) len else Math.round(len * minOf(1.0, m.at.distTo(Pt.centreOf(c)) / whole)).toInt() }
    return Plan(cells, cum, pts = listOf(m.at, p), ptsCum = listOf(0, len))
}

/**
 * MOVE-14: the line the base of `m` walks from where it stands to `p` along `leg` ([legPlan]; null: `p` is in its own cell): straight when the leg is one
 * straight run or a flight in the open, else through the route's corners. The ghosts' movement line and the walk both use it.
 */
internal fun GameState.legLine(m: ModelState, p: Pt, leg: Plan?): List<Pt> {
    if (leg == null) return listOf(m.at, p)
    val corners = leg.pts.drop(1).dropLast(1)
    val clear = if (isFlying(m)) corners.isEmpty() || flightEndsStraight(m, corners.last(), p) else board.clearanceFor(baseMm(m), heightMm(m)).lineClear(corners.lastOrNull() ?: m.at, p)
    return listOf(m.at) + corners + (if (clear) emptyList() else listOf(Pt.centreOf(p.cell))) + p
}

/** The route a Move or Retreat to `to` would take with `budget` inches (the model's move by default). */
fun GameState.movePlan(m: ModelState, to: Pos, retreat: Boolean = false, budget: Int? = null): Plan? = movePlanH(m, to, retreat, budget?.let { hundredths(it) })
/** [movePlan] with the budget in hundredths of an inch; [dash]: the route of a Dash, which may jump beside enemies that do not hold it ([moveSearch]). */
fun GameState.movePlanH(m: ModelState, to: Pos, retreat: Boolean = false, budget: Int? = null, dash: Boolean = false): Plan? {
    val allowance = budget ?: moveAllowanceH(m, act.standingUp)
    val sr = if (retreat) retreatSearch(m, allowance) else moveSearch(m, allowance, dash)
    return if (to in sr.dest && to != m.pos) planTo(m.pos, to, sr) else null
}

/**
 * Movement spent to reach every cell a model standing at `from` could reach, by the engine's own movement search (difficult ground, climbs,
 * impassable cells), for the map validator. `safeOnly` also forbids Dangerous ground, climbs of more than 1" and falls; `allowed` limits the
 * cells that may be entered (used to test the width of openings for big bases).
 */
fun GameState.probeReach(m: ModelState, budget: Int = 999, safeOnly: Boolean = false, allowed: (Pos) -> Boolean = { true }): Map<Pos, Int> {
    pathMover = m
    return dijkstra(m.pos, hundredths(budget), { f, to -> board.passable(to) && allowed(to) && (!safeOnly || (!climbs(f, to, m) && !falls(f, to, m) && !board.dangerous(to))) }).cost
        .mapValues { (it.value + Geometry.UNIT - 1) / Geometry.UNIT }
}

/** Move destinations (with routes) for any model, not just the active one. */
fun GameState.allMovePlansFor(m: ModelState): Map<Pos, Plan> {
    val sr = moveSearch(m, hundredths(moveStat(m)))
    return (sr.dest.keys - m.pos).associateWith { planTo(m.pos, it, sr) }
}

/** Every reachable Move destination with its route (one search, for the AI). */
fun GameState.allMovePlans(m: ModelState): Map<Pos, Plan> {
    val sr = moveSearch(m, moveAllowanceH(m, act.standingUp))
    return (sr.dest.keys - m.pos).associateWith { planTo(m.pos, it, sr) }
}

/** The steps along a plan that ask for a Risky roll, are a fall or set off a mine ([minesOnRoute]), for the AI's estimate and the route notes. */
fun GameState.planHazards(m: ModelState, plan: Plan): List<Pair<Pos, Pos>> {
    val mined = minesOnRoute(m, plan.cells)
    if (isFlying(m)) return if (plan.cells.isNotEmpty() && (mined.isNotEmpty() || board.dangerous(plan.cells.last()) && !dangerousTo(m.pos, m))) listOf((plan.cells.getOrNull(plan.cells.size - 2) ?: m.pos) to plan.cells.last()) else emptyList()
    val out = ArrayList<Pair<Pos, Pos>>(); var from = m.pos; var danger = dangerousTo(from, m); var sunk = false
    for (c in plan.cells) {
        val falls = falls(from, c, m, sunk)
        sunk = cheb(from, c) == 1 && sinks(from, c, m, sunk)
        if (cheb(from, c) > 1 || climbs(from, c, m) || falls || (dangerousTo(c, m) && !danger) || c in mined) out += from to c
        if (dangerousTo(c, m)) danger = true
        from = c
    }
    return out
}

/**
 * Shortest charge route (cells after the start, ending in contact with the target, or within 1" of it where its base cannot be touched), or null. It neither climbs
 * nor jumps, and avoids Dangerous ground, which a charge may do (Rulebook p.18); with `rough` it is the route over them ([roughPlan]). With `dive` the last step must
 * be a drop of 3" or more (a Diving Charge).
 */
fun GameState.chargePlan(m: ModelState, t: ModelState, dive: Boolean = false, maxSteps: Int = 12, rough: Boolean = false): Plan? =
    if (rough) roughPlan(m, t, chargePlan(m, t, false, maxSteps), maxSteps) else chargePlan0(m, t, dive, maxSteps)?.let { toReach(it, m, t) }

/**
 * RULES-39: the clear route of a Charge at a target that no route of 12" or less reaches, for when [chargePlan] finds none. It may still be declared (Rulebook p.18: the target
 * has to be visible and within 12", nothing is said of the way): the model moves Movement + Charge Bonus along it and always falls short. Null when there is no way at all.
 */
internal fun GameState.shortCharge(m: ModelState, t: ModelState): Plan? {
    // the long search is the slowest of a Charge's, and the same one is asked for when the ACTIONs are listed, shown and taken: its answer is kept while nothing moves
    val now = ArrayList<Any?>(2 + models.size * 5).apply { add(board); add(m.id); for (o in models) { add(o.at); add(o.def); add(o.status); add(o.onTable); add(o.inside) } }
    val kept = shortCharges.takeIf { it.first == now }?.second.orEmpty()
    if (t.id in kept) return kept[t.id]
    val found = if (isFlying(m) || near(m, t)) chargePlan0(m, t, false, EVADE_SEARCH) else pastEnemies(m, t, false, EVADE_SEARCH, rough = false, first = true)
    return found?.let { toReach(it, m, t) }?.takeIf { fallsShort(it) }.also { shortCharges = now to kept + (t.id to it) }
}
/** RULES-39: whether [m] may declare a Charge at [t] that is sure to fall short, and no other: nobody stands in the way and no route of 12" or less goes there, as [legalActions] tests it. */
internal fun GameState.onlyFallsShort(m: ModelState, t: ModelState): Boolean = chargePlan(m, t) == null && chargePlan(m, t, rough = true) == null &&
    interposers(m, t).isEmpty() && interposers(m, t, rough = true).isEmpty() && shortCharge(m, t) != null
/** RULES-39: whether the charge route [p] is longer than any Charge goes, 12" (Rulebook p.18). */
internal fun fallsShort(p: GameState.Plan): Boolean = p.needH > hundredths(12)
/** The cells of a charge route that a Charge can come to: all of them, unless it always falls short ([shortCharge]). */
internal fun chargeCells(p: GameState.Plan): List<Pos> = if (fallsShort(p)) p.cells.take(p.cum.count { it <= hundredths(12) }) else p.cells

/** The charge succeeds at the first step that ends within 1" of the target (Rulebook p.18); the route [p] goes on into base contact. */
private fun GameState.toReach(p: Plan, m: ModelState, t: ModelState): Plan {
    val i = p.cells.indexOfFirst { reaches(it, m, t) }
    return if (p.dive || i < 0) p else Plan(p.cells, p.cum, p.dive, i, p.pts, p.ptsCum, p.rough)
}

/**
 * MOVE-28 (Rulebook p.18: "Jumping, Climbing or moving through Dangerous Terrain is optional during a charge"): the shortest charge route to `t` that may climb, jump,
 * jump down and cross Dangerous ground; null when it is not shorter than [clear], the one that avoids them all. A last step that drops 3" or more beside the target is
 * a Diving Charge and no part of it. FLYING models meet no obstacles.
 */
internal fun GameState.roughPlan(m: ModelState, t: ModelState, clear: Plan?, maxSteps: Int = 12): Plan? {
    if (!mayBeShorter(m, t, clear)) return null
    val p = toReach(pastEnemies(m, t, false, maxSteps, rough = true) ?: return null, m, t)
    return p.takeIf { (clear == null || it.needH < clear.needH) && planHazards(m, it).isNotEmpty() }
}

/** Whether a route over obstacles could be shorter than [clear]: not when that one runs straight to the nearest spot within 1" of `t`, which saves the search on open ground. */
internal fun GameState.mayBeShorter(m: ModelState, t: ModelState, clear: Plan?): Boolean {
    if (isFlying(m) || near(m, t)) return false
    return clear == null || ring(t.pos, clearance(m, t) + 2).any { straight(m.pos, it) + 1 < clear.needH && reaches(it, m, t) }
}

/** The charge route the model that is charging has declared ([Action.Charge]), for the choices made on the way: over obstacles, along the clear route, or down on the target. */
fun GameState.declaredCharge(m: ModelState, t: ModelState): Plan? =
    (if (overObstacles(m)) chargePlan(m, t, rough = true) else null) ?: chargePlan(m, t) ?: chargePlan(m, t, dive = true) ?: chargePlan(m, t, rough = true) ?: shortCharge(m, t)
private fun GameState.overObstacles(m: ModelState) = active?.id == m.id && act.roughCharge

private fun GameState.chargePlan0(m: ModelState, t: ModelState, dive: Boolean, maxSteps: Int): Plan? {
    if (near(m, t)) return null
    if (isFlying(m)) {
        // A flying charge goes through the air to the nearest free cell touching the target, and cannot pass within 1" of another enemy.
        if (dive) return null
        val others = enemiesOf(m).filter { it.id != t.id && !envyBlocks(m, it) && !(it === dragon && rides(m)) }   // Maw of Comparison: enemies with a friend within 1" are not interposing
        val round = flights(m, hundredths(maxSteps), at = Pt.centreOf(m.pos)); val ways = HashMap<Pos, Flights.Way>()   // MOVE-26: round a roof, not through it
        fun flies(c: Pos): Boolean = (if (round == null) Flights.Way(straight(m.pos, c), emptyList()) else round.to(c))?.takeIf { it.len <= hundredths(maxSteps) }?.also { ways[c] = it } != null
        val free = ring(t.pos, clearance(m, t) + 2).filter { it != m.pos && reaches(it, m, t) && walkable(it, m) && !dangerousTo(it, m) && others.none { e -> touch(it, m, e) } && flies(it) }
        // SIM-36: with no free cell in base contact, one within 1" of the target completes the charge too (p.18)
        val goals = free.filter { contact(it, m, t) }.ifEmpty { free }
        for (g in goals.sortedWith(compareBy<Pos> { ways.getValue(it).len }.then(placeOrder(m)))) {
            val turns = ways.getValue(g).corners
            if (flownOver(m.pos, turns, g).dropLast(1).any { c -> others.any { e -> touch(c, m, e) } }) continue
            return flightPlan(m.pos, Pt.centreOf(m.pos), turns, g)
        }
        return null
    }
    return pastEnemies(m, t, dive, maxSteps, rough = false)
}

/** The charge route of a model that walks ([chargeSearch]), kept off the enemies it is not charging. */
private fun GameState.pastEnemies(m: ModelState, t: ModelState, dive: Boolean, maxSteps: Int, rough: Boolean, first: Boolean = false): Plan? {
    // Interposing Enemy Models (rulebook p.18): a charge may not take a route that passes within 1" of a different enemy. The nearest enemy can be charged
    // by going round the others; any other target must be reachable by a shortest route that stays clear of them, otherwise the enemy in the way is the one to charge.
    val around = chargeSearch(m, t, dive, maxSteps, avoid = true, rough = rough, first = first)
    val nearest = enemiesOf(m).all { e -> e.id == t.id || envyBlocks(m, e) || (e === dragon && rides(m)) || apart(m, t) <= apart(m, e) }
    if (nearest) return around
    val straight = chargeSearch(m, t, dive, maxSteps, avoid = false, rough = rough, first = first) ?: return null
    return if (around != null && around.len <= straight.len) around else null
}

/** The other enemies within 1" of the shortest route to `t`, ignoring them: the ones that stand in the way and must be charged instead (empty if `t` is out of reach). `rough`: on the route over obstacles. */
fun GameState.interposers(m: ModelState, t: ModelState, maxSteps: Int = 12, rough: Boolean = false): List<ModelState> {
    if (isFlying(m)) return emptyList()
    val plan = chargeSearch(m, t, false, maxSteps, avoid = false, rough = rough) ?: return emptyList()
    return enemiesOf(m).filter { e -> e.id != t.id && !envyBlocks(m, e) && !(e === dragon && rides(m)) && plan.cells.any { c -> touch(c, m, e) } }
}

/** SIM-36: how much further than its first spot within 1" of the target a charge goes on to touch its base (hundredths of an inch): the last 1" and one cell of rounding. */
private const val CONTACT_STEP = 2 * Geometry.UNIT

/** The charge route to `t` (see [chargePlan]); with `avoid` the route may not come within 1" of any other enemy; with `rough` it may climb, jump and cross Dangerous ground ([roughPlan]); with `first` it looks no farther than it must ([dijkstra]). */
private fun GameState.chargeSearch(m: ModelState, t: ModelState, dive: Boolean, maxSteps: Int, avoid: Boolean, rough: Boolean = false, first: Boolean = false): Plan? {
    pathMover = m
    val others = enemiesOf(m).filter { it.id != t.id && !envyBlocks(m, it) && !(it === dragon && rides(m)) }   // a model on the Dragon's back starts within 1" of it whatever it does
    if (rough) return roughSearch(m, t, hundredths(maxSteps), if (avoid) others else emptyList())
    val ok = once { to -> squeezes(to, m) && !crowded(to, m) { it.side != m.side } && (!avoid || others.none { e -> touch(to, m, e) }) && !dangerousTo(to, m) }
    fun ends(c: Pos) = c != m.pos && !crowded(c, m) && fits(c, m) && (!avoid || others.none { e -> touch(c, m, e) })
    val sr = dijkstra(m.pos, hundredths(maxSteps), { from, to -> ok(to) && squeezes(from, to, m) && !climbs(from, to, m) && !falls(from, to, m) }, stopAt = { contact(it, m, t) },
        enough = if (first) { c -> reaches(c, m, t) && ends(c) } else null)
    if (!dive) {
        fun best(at: (Pos) -> Boolean) = sr.cost.filterKeys { at(it) && ends(it) }.minWithOrNull(compareBy<Map.Entry<Pos, Int>> { it.value }.thenBy(placeOrder(m)) { it.key })?.key
        // SIM-36: a target whose base no reachable stand spot touches (it stands on a 1" crate, or beside a wall with the touching spots out of reach)
        // can still be charged: ending within 1" of it completes the charge (Rulebook p.18)
        // and when base contact means walking on round it, the charge stops at the near side: it goes by the shortest route directly towards the target (p.18)
        val near = best { reaches(it, m, t) } ?: return null
        val goal = best { contact(it, m, t) }?.takeIf { sr.cost.getValue(it) <= sr.cost.getValue(near) + CONTACT_STEP } ?: near
        return planTo(m.pos, goal, sr)
    }
    var best: Triple<Pos, Pos, Int>? = null
    for ((n, c) in sr.cost) {
        if (reaches(n, m, t)) continue
        for (g in board.neighbors(n)) {
            if (!reaches(g, m, t) || !ok(g) || !squeezes(n, g, m) || crowded(g, m) || !fits(g, m) || drop(n, g, m) < 3 || barred(n, g, m)) continue
            val total = c + stepCost(n, g)
            if (total > hundredths(maxSteps)) continue
            if (best == null || total < best.third || (total == best.third && placeOrder(m).compare(g, best.second) < 0)) best = Triple(n, g, total)
        }
    }
    val (n, g, _) = best ?: return null
    val head = if (n == m.pos) Plan(emptyList(), emptyList()) else planTo(m.pos, n, sr)
    return Plan(head.cells + g, head.cum + (head.len + stepCost(n, g)), dive = true)
}

/** [chargeSearch] over obstacles, with the steps a Move may take ([freeSearch]): the shortest route, and of those as long the one with the fewest Risky rolls and falls. */
private fun GameState.roughSearch(m: ModelState, t: ModelState, budget: Int, keepOff: List<ModelState>): Plan? {
    val ok = once { to -> !crowded(to, m) { it.side != m.side } && keepOff.none { e -> touch(to, m, e) } }
    // Jumping Down 3" or more beside the target is a Diving Charge (p.22); onto sandbags, where it cannot end, it is only a Fall on the way (MOVE-30)
    fun dives(from: Pos, to: Pos) = falls(from, to, m) && reaches(to, m, t) && fits(to, m)
    val sr = dijkstra(m.pos, budget, { from, to -> ok(to) && squeezes(from, to, m) && !dives(from, to) }, stopAt = { contact(it, m, t) }, jumper = m, climber = m)
    fun best(at: (Pos) -> Boolean) = sr.cost.keys.filter { it != m.pos && at(it) && !crowded(it, m) && fits(it, m) }
        .minWithOrNull(compareBy<Pos>({ sr.cost.getValue(it) }, { sr.risk.getValue(it) }).then(placeOrder(m)))
    val near = best { reaches(it, m, t) } ?: return null
    // on into base contact as a clear charge goes, but not for one more roll
    val goal = best { contact(it, m, t) }?.takeIf { sr.cost.getValue(it) <= sr.cost.getValue(near) + CONTACT_STEP && sr.risk.getValue(it) <= sr.risk.getValue(near) } ?: near
    val p = planTo(m.pos, goal, sr)
    if ((listOf(m.pos) + p.cells).zipWithNext().any { (a, b) -> dives(a, b) }) return null   // a jump over a gap down beside the target
    return Plan(p.cells, p.cum, pts = p.pts, ptsCum = p.ptsCum, rough = true)
}

/**
 * The Charge rule lets a model that has reached its target carry on, as long as it stays in contact with the target
 * and finishes within 1" of another enemy. These are the cells it can finish on with `spare` inches of movement left
 * after the first contact at `from`. Passing near other enemies on the way is allowed (the interposing-enemy limit
 * applies only before contact); climbs, drops of 3" or more and Dangerous ground stay out, as for the rest of a charge.
 */
fun GameState.chargeWraps(m: ModelState, t: ModelState, from: Pos, spare: Int): List<WrapOption> = chargeWrapsH(m, t, from, hundredths(spare))
/** [chargeWraps] with `spare` in hundredths of an inch. */
fun GameState.chargeWrapsH(m: ModelState, t: ModelState, from: Pos, spare: Int): List<WrapOption> {
    if (spare <= 0 || isFlying(m)) return emptyList()
    val others = enemiesOf(m).filter { it.id != t.id }
    if (others.isEmpty()) return emptyList()
    pathMover = m
    val ok = once { to -> squeezes(to, m) && !crowded(to, m) { it.side != m.side } && contact(to, m, t) && !dangerousTo(to, m) }
    val sr = dijkstra(from, spare, { f, to -> ok(to) && squeezes(f, to, m) && !climbs(f, to, m) && !falls(f, to, m) })
    val out = ArrayList<WrapOption>()
    for ((c, cost) in sr.cost) {
        if (c == from || cost > spare || crowded(c, m) || !fits(c, m)) continue
        val near = others.filter { touch(c, m, it) }
        if (near.isEmpty()) continue
        out += WrapOption(c, planTo(from, c, sr).cells, (cost + Geometry.UNIT - 1) / Geometry.UNIT, near.map { it.id })
    }
    return out.sortedWith(compareBy({ it.cost }, { it.to.y }, { it.to.x }))
}

// ---------- SKIRMISHER (Rulebook V1.1, Keywords Glossary) ----------
// "If an enemy model selects a friendly model with this Keyword as the target of a charge, you can choose to evade with your model before the charge
// move is made, as long as your model is not within 1" of an enemy model. When a model evades, roll a D3 and move the model that many inches. It must
// finish this move more than 1" away from all enemy models. If the move results in there being an interposing model between the evading model and the
// model that is making the charge, then the charging model must choose the interposing model as the target for its charge."
// "That many inches" is read as a move of up to that length. A Down model cannot be moved for any reason, so it cannot evade.

fun GameState.canEvade(t: ModelState): Boolean = "SKIRMISHER" in t.def.keywords && t.onTable && t.alive && !t.inside && t.status == Status.ACTIVE &&
    enemiesOf(t).none { it.onTable && near(it, t) }

/** The cells an evading model can finish on with a move of up to `inches`, its own cell included. The route stays more than 1" from enemies and never climbs, falls, or meets Dangerous ground or a mine. */
fun GameState.evadeCells(t: ModelState, inches: Int): List<Pos> {
    pathMover = t
    val foes = enemiesOf(t).filter { it.onTable }
    val ok = { to: Pos -> squeezes(to, t) && !crowded(to, t) { it.side != t.side } && foes.none { touch(to, t, it) } && !dangerousTo(to, t) && mines.none { mine -> if (mine.marker != null) minedAt(mine, t, to) else mine.cells.any { cheb(it, to) <= 1 } } }
    val sr = dijkstra(t.pos, hundredths(inches), { from, to -> ok(to) && squeezes(from, to, t) && !climbs(from, to, t) && !falls(from, to, t) })
    return (listOf(t.pos) + sr.cost.filter { (c, cost) -> c != t.pos && cost <= hundredths(inches) && !crowded(c, t) && fits(c, t) }.keys).sortedWith(compareBy({ it.y }, { it.x }))
}

/**
 * Whom a charge selected on `t` has to go for now that `t` may have moved, and by which route (null if there is no route at all). A charge declared over obstacles
 * (`rough`) stays one while that is the shorter way; one that was not never becomes one.
 */
private fun GameState.chargeAfterEvade(m: ModelState, t: ModelState, rough: Boolean): Pair<ModelState, Plan?> {
    if (rough) chargePlan(m, t, maxSteps = EVADE_SEARCH, rough = true)?.let { return t to it }
    chargePlan(m, t, maxSteps = EVADE_SEARCH)?.let { return t to it }
    fun inTheWay(over: Boolean) = interposers(m, t, EVADE_SEARCH, over).filter { !envyBlocks(m, it) }.sortedWith(compareBy({ apart(m, it) }, { it.id }))
    if (rough) for (x in inTheWay(true)) (chargePlan(m, x, rough = true) ?: chargePlan(m, x))?.let { return x to it }
    for (x in inTheWay(false)) chargePlan(m, x)?.let { return x to it }
    // nobody to switch to: the charge still heads for its target and falls short
    if (rough) (chargeSearch(m, t, false, EVADE_SEARCH, avoid = true, rough = true) ?: chargeSearch(m, t, false, EVADE_SEARCH, avoid = false, rough = true))?.let { return t to it }
    return t to (chargeSearch(m, t, false, EVADE_SEARCH, avoid = true) ?: chargeSearch(m, t, false, EVADE_SEARCH, avoid = false))
}

/** Chance that `m`'s charge still reaches `t` if `t` finishes its evade on `cell` (none if somebody else ends up in the way). */
private fun GameState.reachIfEvadingTo(m: ModelState, t: ModelState, cell: Pos, rough: Boolean): Double {
    val home = t.at
    t.pos = cell
    try {
        val (target, plan) = chargeAfterEvade(m, t, rough)
        return if (target !== t || plan == null) 0.0 else chargeChance(m, plan, t)
    } finally { t.at = home }
}

/**
 * The default destination: where the charger is least likely to arrive, then the farthest from it. Only a handful of cells are tried (the farthest ones, and
 * the farthest of those beside a friend, which may end up in the way): the AI asks this for every charge it considers.
 */
fun GameState.autoEvadeCell(m: ModelState, t: ModelState, options: List<Pos>, rough: Boolean = overObstacles(m)): Pos {
    val far = options.sortedWith(compareBy({ -cheb(m.pos, it) }, { it.y }, { it.x }))
    val friends = alliesOf(t).filter { it.onTable }
    val tried = (far.take(EVADE_FAR_CELLS) + far.filter { c -> friends.any { cheb(c, it.pos) <= 3 } }.take(EVADE_SCREEN_CELLS)).distinct()
    val chance = tried.associateWith { reachIfEvadingTo(m, t, it, rough) }
    return tried.minWith(compareBy<Pos>({ chance.getValue(it) }, { -cheb(m.pos, it) }, { it.y }, { it.x }))
}

/** Chance that `m`'s charge reaches `t` given that `t` evades by the default choice: averaged over the D3. */
fun GameState.chanceAfterEvade(m: ModelState, t: ModelState, rough: Boolean = overObstacles(m)): Double = (1..3).sumOf { d -> reachIfEvadingTo(m, t, autoEvadeCell(m, t, evadeCells(t, d), rough), rough) } / 3.0

/**
 * The chance that `m`'s charge reaches `t` if `t` is expected to evade it, or null if it is expected to stand. The default choice: evade a charger that is the
 * stronger fighter, when that really lowers its chance of arriving. A model holding a scoring objective stays.
 */
fun GameState.evadeOdds(m: ModelState, t: ModelState, rough: Boolean = overObstacles(m)): Double? {
    if (!canEvade(t)) return null
    if (scenario.vpPerObjectiveEachTurn > 0 && scenario.objectives.any { t.pos in board.objectiveArea(it) }) return null
    fun threat(a: ModelState, d: ModelState, charged: Boolean) = meleeWeapons(a).maxOfOrNull { cache.get(attackContext(a, it, d, charged = charged)).second.pDownOrWorse.toDouble() } ?: 0.0
    if (threat(m, t, true) <= threat(t, m, false)) return null
    val plan = (if (rough) chargePlan(m, t, rough = true) else null) ?: chargePlan(m, t) ?: chargePlan(m, t, dive = true) ?: return null
    val after = chanceAfterEvade(m, t, rough)
    return if (chargeChance(m, plan, t) - after >= 0.15) after else null
}

fun GameState.autoEvade(m: ModelState, t: ModelState): Boolean = evadeOdds(m, t) != null

/** Whether `t` is expected to evade a charge by `m` (over obstacles with `rough`). */
fun GameState.willEvade(m: ModelState, t: ModelState, rough: Boolean = false): Boolean = evadeOdds(m, t, rough) != null

/** The chance that a charge declared on `t` along `plan` reaches it, an expected evade included. */
fun GameState.chargeOdds(m: ModelState, t: ModelState, plan: Plan): Double = evadeOdds(m, t, plan.rough) ?: chargeChance(m, plan, t)

/**
 * APP-45: the cells an animation walks from `a` to `b` for a move the rules give only as start and end (an evade): the straight line when every
 * cell on it can be entered (FLYING models go over, and round roofs: [Flights]), else the shortest way round through cells that can be entered
 * (8 neighbours, up to 6" of detour); the straight line if there is none.
 */
internal fun GameState.travelPath(m: ModelState, a: Pos, b: Pos): List<Pos> {
    if (a == b) return listOf(a)
    if (isFlying(m)) return listOf(a) + flights(m, hundredths(cheb(a, b) + 12), a, Pt.centreOf(a))?.to(b)?.corners.orEmpty() + b
    if (board.lineFrom(a, b).let { l -> l.all { board.passable(it) } && (listOf(a) + l).zipWithNext().none { (p, q) -> deckBars(p, q, m) } }) return listOf(a, b)
    val reach = cheb(a, b) + 6
    val prev = HashMap<Pos, Pos>(); val queue = ArrayDeque<Pos>(); queue.add(a); prev[a] = a
    while (queue.isNotEmpty()) {
        val c = queue.removeFirst()
        if (c == b) break
        for (n in board.neighbors(c)) if (n !in prev && board.passable(n) && !deckBars(c, n, m) && cheb(n, a) <= reach && cheb(n, b) <= reach) { prev[n] = c; queue.add(n) }
    }
    if (b !in prev) return listOf(a, b)
    val out = ArrayList<Pos>(); var c = b
    while (c != a) { out += c; c = prev.getValue(c) }
    out += a
    return out.reversed()
}

/** Lets `t` evade if it can and wants to; returns whether it did. */
private fun GameState.tryEvade(m: ModelState, t: ModelState, rng: Rng): Boolean {
    if (!canEvade(t) || !(choosers[t.side]?.evade(this, t, m) ?: autoEvade(m, t))) return false
    val inches = (d6(t.side, rng) + 1) / 2
    val options = evadeCells(t, inches)
    val to = (choosers[t.side]?.evadeTo(this, t, m, options) ?: autoEvadeCell(m, t, options)).takeIf { it in options } ?: t.pos
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.skirmisher_evades_d", "t" to name(t), "inches" to inches, "v" to t.pos.x, "v2" to t.pos.y, "toX" to to.x, "toY" to to.y))
    if (to != t.pos) {
        val from = t.pos
        t.pos = to; t.fortified = false
        offTurn(OffTurn.EVADE) { emitMotion(Motion.Travel(t.id, travelPath(t, from, to), "evade")) }
    }
    return true
}

/** Back-compatible: the ordinary (non-diving) charge route. */
fun GameState.chargePath(m: ModelState, t: ModelState, maxSteps: Int = 12): List<Pos>? = chargePlan(m, t, false, maxSteps)?.cells

/** The Charge Bonus a model rolls (none for Charge of Hatred or NO CHARGE BONUS; D3 for Machine Armour and Indolent Elites; the best of two dice with Shock Charge). */
internal fun GameState.rollChargeBonus(m: ModelState, rng: Rng, t: ModelState? = null): Int = if ("charge-of-hatred" in m.def.abilities || noChargeBonus(m, t)) 0 else maxOf(when {
    bulkyCharge(m) -> (d6(m.side, rng) + 1) / 2          // Machine Armour: D3 instead of D6
    "shock-charge" in m.def.abilities -> if (indolent(m)) maxOf((d6(m.side, rng) + 1) / 2, (rng.d6() + 1) / 2) else maxOf(d6(m.side, rng), rng.d6())   // Shock Charge: 2 dice, keep the highest
    indolent(m) -> (d6(m.side, rng) + 1) / 2             // Indolent Elites (Gluttony): D3 instead of D6
    else -> d6(m.side, rng)
}, if ("incoming" !in m.def.abilities) 0 else rng.d6().let { if (bulkyCharge(m) || indolent(m)) (it + 1) / 2 else it })   // Incoming (campaign, Rulebook p.57): 1 extra die, keep the highest

internal fun GameState.doCharge(m: ModelState, declared: ModelState, declaredDive: Boolean, rng: Rng, second: Int = -1, rough: Boolean = false) {
    var t = declared
    var dive = declaredDive
    var plan: Plan? = chargePlan(m, t, dive, rough = rough) ?: shortCharge(m, t)!!
    act.roughCharge = rough
    val start = m.pos
    val hatred = "charge-of-hatred" in m.def.abilities
    val closest = enemiesOf(m).filter { sees(m, it) }.minOfOrNull { apart(m, it) }
    if (hatred && closest != null && apart(m, t) > closest) {
        // Charge of Hatred: charging anything but the closest visible enemy needs a Risky roll first.
        if (!riskySuccess(m, rng, 0, "CHARGE OF HATRED")) { act.movedOrCharged = true; endAct(EndReason.RISKY_FAILED, "CHARGE OF HATRED"); return }
    }
    act.movedOrCharged = true; if (act.taken == 0) act.chargedFirst = true; act.charged = true; m.chargedThisTurn = true
    // SKIRMISHER: the target may move away before the charge move; a model left in the way is then selected in its place (and may evade in turn).
    val evaded = HashSet<Int>()
    while (evaded.add(t.id) && tryEvade(m, t, rng)) {
        val diving = if (dive) chargePlan(m, t, dive = true) else null
        if (diving != null) { plan = diving; continue }
        dive = false
        val (next, route) = chargeAfterEvade(m, t, act.roughCharge)
        plan = route; act.roughCharge = route?.rough == true
        if (next !== t) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.is_in_the_way_must", "next" to name(next), "m" to name(m))); t = next }
    }
    val hadLos = sees(m, t)
    val bonus = rollChargeBonus(m, rng, t)
    val total = chargeReachH(m, bonus, act.standingUp)
    val cells = plan?.cells.orEmpty()
    val startAt = m.at
    var steps = plan?.cum?.count { it <= total } ?: 0
    while (steps > 0 && (!board.passable(cells[steps - 1]) || crowded(cells[steps - 1], m) || !fits(cells[steps - 1], m))) steps--   // a charge that falls short cannot stop on a wall or a model
    // within 1" of the target at the end of the move: the charge succeeds (Rulebook p.18); base contact is the end of the route
    var reached = plan != null && steps > 0 && (steps == cells.size || reaches(cells[steps - 1], m, t))
    var route = cells.take(steps)
    var wrapNote = ""
    if (reached && !dive && plan?.rough != true && steps == cells.size && contact(cells.last(), m, t)) {
        // Contact made with movement to spare: the model may carry on around the target to finish near other enemies too.
        val spare = total - plan!!.len
        val at = cells.last()
        val options = chargeWrapsH(m, t, at, spare)
        if (options.isNotEmpty()) {
            // whole inches rounded up, like the options' costs: 1.5" left and a 1.41" way round read "2 of 2", not "2 of 1"
            val pick = choosers[m.side]?.chargeWrap(this, m, t, at, options, (spare + Geometry.UNIT - 1) / Geometry.UNIT)?.takeIf { p -> options.any { it === p } }
            if (pick != null) {
                route = route + pick.path
                wrapNote = Tr.t("card.movement.then_circles_to_within_reach", "v" to pick.to.x, "v2" to pick.to.y, "v3" to (pick.touching.joinToString { name(model(it)) }))
            }
        }
    }
    var whole = true   // it went as far as the Charge Bonus let it
    if (route.isNotEmpty() && plan?.rough == true) {
        // MOVE-28 (Rulebook p.18): over obstacles it goes as a Move does, with its Risky rolls (Climb p.19, Jump p.20, Dangerous p.25), falls and mines
        val walk = Walk(this, m, "charge", t.id)
        holdLedges(rng) {
            try {
                walkTrail(m, route, rng, walk)
                if (m.onTable && m.status == Status.ACTIVE && reaches(m.pos, m, t)) standAt(m.pos, m, t.at)?.let { m.at = it }
            } finally { walk.stop(); walk.end() }
        }
        reached = m.onTable && m.status == Status.ACTIVE && reaches(m.pos, m, t)
    } else if (route.isNotEmpty()) holdLedges(rng) {
        // SIM-42, MINED (Rulebook p.26): a charge is a move, so a mine on the way goes off; taken Down or Out, or halted to defuse it, the model stops there
        val walked = walkCharge(m, route, startAt, rng)
        whole = walked.size == route.size
        val touches = if (whole) reached else walked.isNotEmpty() && reaches(m.pos, m, t)
        if (touches && m.onTable) standAt(m.pos, m, t.at)?.let { m.at = it }
        reached = touches && m.status == Status.ACTIVE
        if (!whole) wrapNote = ""
        if (walked.isNotEmpty()) emitMotion(Motion.Travel(m.id, listOf(start) + walked, "charge", target = t.id))
    }
    note(Tr.t("log.movement.move", "m" to name(m), "v" to (if (dive) Tr.t("log.movement.dives_at") else Tr.t("log.movement.charges")), "t" to name(t), "v2" to moveStat(m), "bonus" to bonus, "v3" to (if (reached) Tr.t("log.movement.reaches") else Tr.t("log.movement.falls_short")), "wrapNote" to wrapNote))
    if (reached && !hadLos) deed(m.side, "No Escape", m)
    if (reached) trenchCharge(m, t)
    // Suicidal Bravery (Rulebook p.79, Scenario I): a charge that succeeds and ends within 1" of another enemy model, Standing or Down, charged two models with one move (p.18)
    if (reached && models.any { it.side != m.side && it.id != t.id && it.onTable && it.alive && near(m, it) }) deed(m.side, "Suicidal Bravery", m)
    if (reached && second >= 0 && second != t.id && !over && !act.ended) temporalStrike(m, t, model(second), rng)
    if (reached && dive && whole) {
        val before = if (cells.size >= 2) cells[cells.size - 2] else start
        val fell = drop(before, cells.last(), m)
        if (riskySuccess(m, rng, agile(m) + athletic(m), "DIVING CHARGE")) {
            m.divingBonus = true
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.diving_charge_succeeds_die_on"))
        } else {
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.diving_charge_fails_is_taken", "m" to name(m)))
            m.status = Status.DOWN; addBlood(m, 1)
            fallInjury(m, fell, rng)
            ledgeCheck(m, rng)   // where it landed there may be another ledge
            endAct(EndReason.RISKY_FAILED, "DIVING CHARGE")
        }
    }
    // Kneel Before Me (Standard of Mammon, Heretic Legions p.16): a Success Roll for a model that finishes a charge within 1" of the bearer; on a Failure it is Down
    if (m.onTable && m.status == Status.ACTIVE && !over && kneelBefore(m)) {
        val dice = blessRoll(m, testDice(m, 0, false, "KNEEL BEFORE ME"), false, "KNEEL BEFORE ME")
        val rolled = successDice(m.side, dice, rng)
        val ok = tc.engine.dice.SuccessRoll.classify(rolled.sum) != tc.engine.dice.RollResult.FAILURE
        emit("KNEEL BEFORE ME - ${m.def.name}", m, null, listOf(successStep("KNEEL", dice, rolled)), if (ok) "STAYS ON ITS FEET" else "DOWN", if (ok) Tone.GOOD else Tone.BAD)
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.kneel_before_me", "m" to name(m), "v" to (if (ok) Tr.t("log.movement.stays_on_its_feet") else Tr.t("log.movement.falls_down")), "rule" to Names.rule("Standard of Mammon")))
        if (!ok) { takeDown(m, rng); endAct(EndReason.TAKEN_DOWN) }
    }
}

/** SIM-42: walks a charge along [cells], setting off mines, and gives the cells it walked: all of them unless a mine stopped it part way. [startAt]: where its base stood. */
private fun GameState.walkCharge(m: ModelState, cells: List<Pos>, startAt: Pt, rng: Rng): List<Pos> {
    val start = m.pos
    if (mines.isEmpty() || isFlying(m)) {   // FLYING (p.26): only a mine it finishes the move in contact with goes off
        m.pos = cells.last()
        if (mines.isNotEmpty()) checkMines(m, rng, start)
        return cells
    }
    val walked = ArrayList<Pos>()
    for ((i, c) in cells.withIndex()) {
        val from = m.pos
        m.pos = c; walked += c
        if (!checkMines(m, rng, from, { routeLeft(c, cells.drop(i + 1)) }) || over) break
    }
    // stopped over a friend the route passes through, or in a gap its base only squeezes through: back to the last cell where it can stand (as [walkTrail])
    if (walked.size < cells.size) while (walked.isNotEmpty() && m.onTable && (overlapsModel(m) || !standsClear(m))) {
        walked.removeAt(walked.size - 1)
        if (walked.isEmpty()) m.at = startAt else m.pos = walked.last()
    }
    return walked
}

/** Falling 3" or more: an Injury Roll with +1 INJURY DICE for every 3" (none for FLYING models, which never fall). */
/** [from]: where it stood before it Fell; [by]: the side that made it Fall, the active model's unless another is named (SCENARIOS-22, [sceneFall]). */
internal fun GameState.fallInjury(m: ModelState, inches: Int, rng: Rng, from: Pos? = null, by: Int? = active?.side) {
    if (inches < 3) return
    if (levitates(m)) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.takes_no_injury_roll_for", "v" to levitateName(m), "m" to name(m))); return }
    if (m.status == Status.ACTIVE) fellTo[m.id] = m.pos
    applyHazardInjury(m, inches / 3 - athletic(m), rng, Tr.t("card.movement.falls", "inches" to inches))
    sceneFall(m, from, by, active?.takeIf { it.side == by })
    if (m !in ledgeDue) fellTo.remove(m.id)
}

/** Walks a model along a route, taking the Risky rolls and Falling Injury Rolls the terrain demands. */
internal fun GameState.walk(m: ModelState, cells: List<Pos>, rng: Rng, kind: String = "move") {
    val walk = Walk(this, m, kind)
    // MOVE-14 M5: drawn from the point the base stood on to the one it ends on
    holdLedges(rng) { try { walkTrail(m, cells, rng, walk) } finally { walk.stop(); walk.end() } }
}

/** [walk] without its last motion: the cells walked are added to `walk`. `after`: what the move still goes on past them (later legs), in hundredths of an inch. */
private fun GameState.walkTrail(m: ModelState, cells: List<Pos>, rng: Rng, walk: Walk, after: Int = 0) {
    val trail = walk.trail; val first = trail.size
    try { walkSteps(m, cells, rng, walk, after) } finally {
        // a move that stops part way (a failed Risky roll, a fall, a mine) may stop over a friend the route passed through, or in a gap its base only
        // squeezes through (Rulebook p.19): it ends on the last cell where its base can stand instead
        fun stuck() = m.onTable && (overlapsModel(m) || !standsClear(m))
        val fell = walk.fell
        if (fell >= first) {
            // MOVE-30 (p.20): but one that Fell does not go back up: it lies at the foot of the edge
            while (trail.lastIndex > fell && stuck()) { trail.removeAt(trail.size - 1); m.pos = trail.last() }
            if (trail.lastIndex == fell && stuck()) landAtFoot(m, walk.fellFrom!!, cells.drop(cells.indexOf(trail[fell]) + 1))?.let { trail += it }
        }
        while (trail.size > first && stuck()) { trail.removeAt(trail.size - 1); m.pos = trail.last() }
    }
}

/**
 * MOVE-30 (Rulebook p.20, "the first flat surface that it can occupy directly beneath"): `m` has Fallen from `from` onto a cell where its base cannot stand, a low piece
 * or one with a model in it. It is put on the nearest cell below where it can, the next ones `ahead` on its route first. Returns that cell; null, and nothing moves, with none.
 */
private fun GameState.landAtFoot(m: ModelState, from: Pos, ahead: List<Pos>): Pos? {
    val at = m.pos
    fun lies(c: Pos) = board.inBounds(c) && walkable(c, m) && fallOf(from, c, m) >= 3 && !deckBars(from, c, m) && board.lineFrom(at, c).all { board.passable(it) }
    val spot = ahead.take(2).filter { cheb(at, it) <= 2 }.firstOrNull { lies(it) }
        ?: ring(at, Math.ceil(rad(m)).toInt() + 2).filter { lies(it) }.minWithOrNull(compareBy({ straight(at, it) }, { straight(from, it) }, { it.y }, { it.x })) ?: return null
    m.pos = spot
    if (fellTo[m.id] == at) fellTo[m.id] = spot   // where it lies now there may be another ledge ([settleLedges])
    return spot
}

/** Whether the base of `m`, where it stands, fits the terrain (Rulebook p.15, Model Placement). */
internal fun GameState.standsClear(m: ModelState): Boolean = board.clearanceFor(baseMm(m), heightMm(m)).canStop(m.at)

/** Whether `m`'s base, where it stands, overlaps another model's. */
internal fun GameState.overlapsModel(m: ModelState): Boolean = models.any { o -> o !== m && o.onTable && o.pos.x >= 0 && laps(m.at, m, o) }

private fun GameState.walkSteps(m: ModelState, cells: List<Pos>, rng: Rng, walk: Walk, after: Int) {
    val trail = walk.trail
    if (isFlying(m)) {
        // FLYING: no climbing, no falling injury; a Risky roll only for ending the move on Dangerous terrain.
        val wasDanger = dangerousTo(m.pos, m); val start = m.pos
        m.pos = cells.last(); trail += cells
        if (dangerousTo(m.pos, m) && !wasDanger && !wireRoll(m, rng, walk)) {
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_a_risky_roll_in", "m" to name(m)))
            terrainInjury(m, m.pos, rng)
            endAct(EndReason.RISKY_FAILED, "RISKY WIRE"); return
        }
        if (mines.isNotEmpty()) checkMines(m, rng, start, { after }, walk = walk)
        return
    }
    var rolledDanger = dangerousTo(m.pos, m)
    var sunk = false
    for ((i, c) in cells.withIndex()) {
        val from = m.pos
        val left = { routeLeft(c, cells.drop(i + 1)) + after }
        if (cheb(m.pos, c) > 1) {
            sunk = false
            val climbOver = climbsOver(m.pos, c, m)
            if (!(if (climbOver) climbOver(m, c, rng, walk) else jumpGap(m, c, rng, walk))) return
            trail += c
            visit(m)
            if (dangerousTo(c, m) && !rolledDanger) {
                rolledDanger = true
                if (!wireRoll(m, rng, walk)) {
                    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_a_risky_roll_in", "m" to name(m)))
                    terrainInjury(m, m.pos, rng)
                    endAct(EndReason.RISKY_FAILED, "RISKY WIRE"); return
                }
            }
            if (mines.isNotEmpty() && !checkMines(m, rng, from, left, walk = walk)) return
            if (over) return
            continue
        }
        if (climbs(m.pos, c, m) && !climbRoll(m, rng, walk)) {
            endAct(EndReason.RISKY_FAILED, "RISKY CLIMB"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_a_risky_roll_climbing", "m" to name(m), "cX" to c.x, "cY" to c.y)); return
        }
        m.pos = c
        trail += c
        visit(m)
        if (dangerousTo(c, m) && !rolledDanger) {
            rolledDanger = true
            if (!wireRoll(m, rng, walk)) {
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_a_risky_roll_in", "m" to name(m)))
                terrainInjury(m, m.pos, rng)
                endAct(EndReason.RISKY_FAILED, "RISKY WIRE"); return
            }
        }
        if (falls(from, c, m, sunk)) {
            if (!levitates(m)) walk.fall(from)
            fallInjury(m, fallOf(from, c, m, sunk), rng, from); if (m.status != Status.ACTIVE) return
        } else if (!walk.wallTold && wallDown(from, c, m)) {
            walk.wallTold = true
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.trench_wall_no_injury_roll", "m" to name(m), "v" to fallOf(from, c, m)))
        }
        sunk = sinks(from, c, m, sunk)
        if (mines.isNotEmpty() && !checkMines(m, rng, from, left, walk = walk)) return
        if (over) return
    }
}

/** The Risky Success Roll to Climb (Rulebook p.19). Levitate / Leviathan Bell: no roll. Boarding (Boarding Axe, Naval Raiders): +1 DICE to it. */
private fun GameState.climbRoll(m: ModelState, rng: Rng, walk: Walk): Boolean {
    if (levitates(m)) return true
    walk.part()
    return riskySuccess(m, rng, climbDice(m), "RISKY CLIMB")
}
/** The Risky Success Roll of a model that has just moved into DANGEROUS TERRAIN (Rulebook p.25). */
private fun GameState.wireRoll(m: ModelState, rng: Rng, walk: Walk): Boolean { walk.part(); return riskySuccess(m, rng, 0, "RISKY WIRE") }
/** What [m] adds to its Risky Success Roll to Climb, whether it walks or is moved by force. */
private fun GameState.climbDice(m: ModelState): Int = climbDiceParts(m).sumOf { it.second }
/** What the Climb dice are made of: (label, DICE). The roll and the odds shown (APP-235) both read it. */
fun GameState.climbDiceParts(m: ModelState): List<Pair<String, Int>> = buildList {
    addAll(agileParts(m))
    if (athletic(m) != 0) add(Names.rule("Athletic") to 1)
    data.gearOf(m.def).firstOrNull { "MOUNTAINEER" in it.tags }?.let { add(Names.rule(it.name) to 1) }
    if ("sappers-corps" in m.def.abilities) add(Names.rule("Sappers Corps") to 1)
    if (data.weaponsOf(m.def).any { it.id == "boarding-axe" }) add(Names.weaponNamed("Boarding Axe") to 1)
}
/** [GameState.agile] as (label, DICE): the Agile ability and Leap of Faith. */
fun GameState.agileParts(m: ModelState): List<Pair<String, Int>> = buildList {
    if ("agile" in m.def.abilities) add(Names.rule("Agile") to 1)
    if (leapOfFaith(m) != 0) add(Names.rule("Leap of Faith") to leapOfFaith(m))
}
/**
 * SIM-38: the Risky Success Roll to Climb (Rulebook p.19) of a model moved by force. A Failure only stops the move: the model is not activating, so no
 * Activation ends and it counts for no Deed ([riskySuccess] does both). [by]: the side that moves it ([forcedPath]).
 */
private fun GameState.forcedClimb(t: ModelState, to: Pos, by: Int, rng: Rng): Boolean {
    if (levitates(t) || isFlying(t)) return true
    val dice = blessRoll(t, testDice(t, climbDice(t), true, "RISKY CLIMB", forced = by != t.side), true, "RISKY CLIMB")
    val rolled = successDice(t.side, dice, rng)
    val ok = tc.engine.dice.SuccessRoll.classify(rolled.sum) != tc.engine.dice.RollResult.FAILURE
    emit("RISKY CLIMB - ${t.def.name}", t, null, listOf(successStep("RISKY", dice, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD, base = { explainTest(t, "RISKY CLIMB") })
    if (!ok) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.forced_climb_fails", "m" to name(t), "cX" to to.x, "cY" to to.y))
    return ok
}

/**
 * MOVE-13, Climbing Over a thin piece ([climbOversFrom]; Rulebook p.19): one Risky Success Roll for the climb; on a Failure the model stays where it started
 * the climb and its Activation ends. Otherwise it goes over and is placed beyond, with no Fall on the way down (the climb places it). Returns false when the move stops.
 */
private fun GameState.climbOver(m: ModelState, to: Pos, rng: Rng, walk: Walk): Boolean {
    val over = board.lineFrom(m.pos, to).dropLast(1)
    if (!climbRoll(m, rng, walk)) {
        endAct(EndReason.RISKY_FAILED, "RISKY CLIMB"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_a_risky_roll_climbing", "m" to name(m), "cX" to over.first().x, "cY" to over.first().y)); return false
    }
    walk.trail += over
    m.pos = to
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.climbs_over_to", "m" to name(m), "toX" to to.x, "toY" to to.y))
    return true
}

/**
 * Rulebook p.20, Jumping Over Gaps: a gap as wide as the base takes a Risky Success Roll (a narrower one the base just crosses). On a Failure the model Falls
 * into the gap on the side it jumped from (the opponent's choice; this side keeps the model nearer its own lines) and its Activation ends. On landing lower
 * by 3" or more it Jumps Down and Falls. MOVE-23: across a narrow gap onto a far side more than 1" higher it Climbs ([climbsAcross]); on a Failure it stays
 * where it was and its Activation ends (p.19). Returns false when the move stops.
 */
private fun GameState.jumpGap(m: ModelState, to: Pos, rng: Rng, walk: Walk): Boolean {
    val trail = walk.trail
    val from = m.pos
    val gapCells = board.lineFrom(from, to).dropLast(1)
    if (climbsAcross(from, to, m) && !climbRoll(m, rng, walk)) {
        endAct(EndReason.RISKY_FAILED, "RISKY CLIMB"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_a_risky_roll_climbing", "m" to name(m), "cX" to to.x, "cY" to to.y)); return false
    }
    val wide = wideGap(m, gapWidth(from, to))
    val rolls = wide && !levitates(m)
    if (rolls) walk.part()
    if (rolls && !riskySuccess(m, rng, agile(m) + athletic(m), "RISKY JUMP")) {
        val into = gapCells.first()
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.fails_the_risky_roll_to", "m" to name(m), "intoX" to into.x, "intoY" to into.y))
        val depth = fallOf(from, into, m)
        m.pos = into; trail += into
        if (depth >= 3) walk.fall(from)
        endAct(EndReason.RISKY_FAILED, "RISKY JUMP")
        fallInjury(m, depth, rng)
        return false
    }
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.the_gap_to", "m" to name(m), "v" to (if (wide) Tr.t("log.movement.jumps") else Tr.t("log.movement.steps_across")), "toX" to to.x, "toY" to to.y))
    m.pos = to
    // a jump that ends the move is on the trail too, so a model taken Down on a piece it cannot stand on is put at its foot ([walkTrail])
    if (falls(from, to, m)) { fallInjury(m, fallOf(from, to, m), rng); if (m.status != Status.ACTIVE) { trail += to; if (!levitates(m)) walk.fall(from); return false } }
    return true
}

/** Unstoppable (Amalgam, Black Grail p.16): enemies on bases of 32mm or smaller make no free strikes at it and do not hold it in place. */
internal fun unstoppable(m: ModelState, e: ModelState) = "amalgam-rules" in m.def.abilities && e.def.baseMm <= 32

internal fun GameState.doRetreat(m: ModelState, to: Pos, rng: Rng) {
    retreatingId = m.id
    if (m.id == active?.id) act.retreatedFrom += enemiesOf(m).filter { it.alive && near(it, m) }.map { it.id }
    try { retreat(m, to, rng) } finally { retreatingId = -1 }
}
/**
 * One step of a forced move (rulebook p.18): every enemy within 1" of `t` that the step takes it away from makes a free strike at it first. Returns
 * false, leaving `t` where it was, when the strikes put it Down or Out of Action or the game ended; otherwise `t` moves to `next`.
 */
internal fun GameState.forcedStep(t: ModelState, next: Pos, rng: Rng): Boolean {
    if (cannotBeMoved(t)) return false
    val standing = t.status
    scene.choking = scenario.rules.bunkers != null && inGas(t)
    for (e in enemiesOf(t).filter { it.onTable && it.status == Status.ACTIVE && near(it, t) && !(it === dragon && rides(t)) && !touch(next, t, it) && !unstoppable(t, it) && !disengages(t) }) {
        val weapons = fightWeapons(e).filter { (it.id != "trample" || t.status == Status.DOWN) && it.id != "de-coronate" }
        val w = weapons.maxByOrNull { cache.get(attackContext(e, it, t)).second.pDownOrWorse } ?: continue
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.free_strike_by_as_is", "e" to name(e), "t" to name(t)))
        offTurn(OffTurn.FREE_STRIKE_FORCED) { cleave(e, w) { if (!over && t.alive && t.status == Status.ACTIVE) resolveAttack(e, w, t, rng) } }
        if (over || !t.alive || t.status != standing) return false
    }
    t.pos = next
    return true
}

/**
 * Puppet Master: the cells [t] can be moved to in a straight line of up to [inches]", each with the cells on the way. It may end next to an enemy, retreat,
 * Climb and Jump Down. SIM-38: a Climb on the way takes its height from the [inches] and needs room for the base on top (Rulebook p.19); a trench wall takes its
 * height too (MOVE-23). A fall ends the line.
 */
internal fun GameState.puppetLines(t: ModelState, inches: Int): Map<Pos, List<Pos>> {
    val out = LinkedHashMap<Pos, List<Pos>>()
    for (dy in -inches..inches) for (dx in -inches..inches) {
      for (p in board.levels(t.pos.x + dx, t.pos.y + dy)) {
        if (p == t.pos || Math.hypot(dx.toDouble(), dy.toDouble()) > inches + Geometry.EPS || !walkable(p, t)) continue
        val line = board.lineFrom(t.pos, p)
        var from = t.pos; var ok = true; var rise = 0
        for ((i, c) in line.withIndex()) {
            if (!board.passable(c) || crowded(c, t) || !squeezes(from, c, t) || barred(from, c, t) ||
                // a fall ends the line, at the foot of the edge: past the low pieces there that it cannot stand on (MOVE-30)
                (falls(from, c, t) && (i until line.lastIndex).any { fits(line[it], t) })) { ok = false; break }
            val climb = climbs(from, c, t); val up = if (climb) riseOf(from, c, t) else trenchRise(from, c, t)
            if (up > 0) {
                rise += up
                if (Math.hypot(dx.toDouble(), dy.toDouble()) + rise > inches + Geometry.EPS || (climb && !fits(c, t))) { ok = false; break }
            }
            from = c
        }
        if (ok) out[p] = line
      }
    }
    return out
}

/** What a Puppet Master gets out of moving [t] to [p], in rough points: falls, Dangerous terrain and free strikes for an enemy, a step toward the fight for a friend
 * (SIM-38: as likely as the Climbs on the way). */
internal fun GameState.puppetWorth(by: ModelState, t: ModelState, p: Pos): Double {
    val foe = t.side != by.side
    val harm = (if (falls(t.pos, p, t) || drop(t.pos, p, t) >= 3) 6.0 else 0.0) + (if (dangerousTo(p, t) && !dangerousTo(t.pos, t)) 3.0 else 0.0) +
        enemiesOf(t).count { it.onTable && it.status == Status.ACTIVE && near(it, t) && !touch(p, t, it) } * 3.0
    if (foe) return harm
    val near = enemiesOf(t).filter { it.onTable && it.alive }.minOfOrNull { cheb(it.pos, p) } ?: return -harm
    var from = t.pos; var chance = 1.0
    if (!levitates(t) && !isFlying(t)) for (c in board.lineFrom(t.pos, p)) { if (climbs(from, c, t)) chance *= tc.engine.dice.SuccessRoll.passChance(climbDice(t)).toDouble(); from = c }
    return (if ((t.def.melee ?: -9) >= (t.def.ranged ?: -9) && t.status == Status.ACTIVE) chance * (enemiesOf(t).filter { it.onTable && it.alive }.minOf { cheb(it.pos, t.pos) } - near) * 0.3 else 0.0) - harm
}
/** The default choice of a Puppet Master: the most useful of [options], or [t]'s own cell when none helps. */
fun GameState.autoPuppet(by: ModelState, t: ModelState, options: List<Pos>): Pos =
    options.maxWithOrNull(compareBy<Pos>({ puppetWorth(by, t, it) }, { -cheb(it, t.pos) }, { -it.y }, { -it.x }))?.takeIf { puppetWorth(by, t, it) > 0 } ?: t.pos

/**
 * Puppet Master ACTION after its Success Roll (D6"), and Terrifying Hallucinations (Parasite Grenades, Black Grail p.8, 3"): a forced move of [t] in a
 * straight line of up to [d]" that [m]'s player chooses (free strikes, Dangerous terrain and falls as they come).
 */
internal fun GameState.forcedLine(m: ModelState, t: ModelState, d: Int, what: String, rng: Rng) {
    if (cannotBeMoved(t) || staysDown(t)) return   // SIM-33: a Down model cannot be moved (Rulebook p.11)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.can_be_moved_up_to", "what" to what, "t" to name(t), "d" to d))
    val lines = puppetLines(t, d)
    if (lines.isEmpty()) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.there_is_nowhere_to_move")); return }
    val to = choosers[m.side]?.puppetMove(this, m, t, d, lines.keys.toList(), what) ?: autoPuppet(m, t, lines.keys.toList())
    val line = lines[to] ?: run { note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.is_left_where_it_is", "t" to name(t))); return }
    forcedPath(t, line, m.side, rng)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.is_moved_to", "t" to name(t), "v" to t.pos.x, "v2" to t.pos.y))
}

/**
 * SIM-29: [t] makes a forced move along [cells], each next to the one before and free to stand on. Free strikes as it leaves an enemy (Rulebook p.18), one Risky
 * roll for the first Dangerous terrain it enters (p.25; a FLYING model only where the move ends), and a Fall of 3" or more takes its Injury Roll and ends the
 * move (p.20; a FLYING model does not Fall). SIM-38: a step up a sheer surface takes a Risky roll to Climb, and a Failure stops the move at its foot (p.19); the
 * caller lets such a step through only where the rule that moves the model allows a Climb. Ends Fortify when it moved, and sends the move to the screen
 * (APP-183: the way to a Success Roll before the roll, as [Walk] does). [by] is the side whose ability moves it: against an enemy it makes roll, no Blood
 * Markers may be spent (RULES-33, Rulebook p.15); a model its own side moves is not "an enemy".
 */
internal fun GameState.forcedPath(t: ModelState, cells: List<Pos>, by: Int, rng: Rng) = holdLedges(rng) { forcedSteps(t, cells, by, rng) }
private fun GameState.forcedSteps(t: ModelState, cells: List<Pos>, by: Int, rng: Rng) {
    val start = t.pos; val trail = arrayListOf(start)
    val wasDown = t.status == Status.DOWN   // APP-78: how the move is drawn depends on how it began
    val flies = isFlying(t)
    var danger = dangerousTo(start, t)
    var sent = 0
    fun send(part: Boolean) {
        if (if (part) motion == null || trail.lastIndex == sent else trail.size == 1) return
        val path = trail.drop(sent); sent = trail.lastIndex
        offTurn(OffTurn.FORCED_MOVE) { emitMotion(Motion.Travel(t.id, path, forcedKind(wasDown), part = part)) }
    }
    for ((i, c) in cells.withIndex()) {
        val from = t.pos
        if (over) break
        if (climbs(from, c, t)) {
            if (cannotBeMoved(t)) break
            if (!levitates(t) && !flies) send(part = true)
            if (!forcedClimb(t, c, by, rng)) break
        }
        val pit = insidePit(t)
        if (!forcedStep(t, c, rng)) break
        trail += c
        if (!flies) visit(t)
        if ((!flies || i == cells.lastIndex) && forcedIntoPit(t, pit, by, rng)) break      // SCENARIOS-27
        if (dangerousTo(c, t) && !danger && (!flies || i == cells.lastIndex)) {
            danger = true
            send(part = true)
            val dice = testDice(t, 0, true, "DANGEROUS TERRAIN", forced = by != t.side)
            val rolled = successDice(t.side, dice, rng)
            val ok = tc.engine.dice.SuccessRoll.classify(rolled.sum) != tc.engine.dice.RollResult.FAILURE
            emit("DANGEROUS TERRAIN - ${t.def.name}", t, null, listOf(successStep("RISKY", dice, rolled)), if (ok) "SUCCESS" else "INJURED", if (ok) Tone.GOOD else Tone.BAD)
            if (!ok) { terrainInjury(t, c, rng); break }
        }
        if (!flies && ledge(from, c, t)) {
            fallInjury(t, fallOf(from, c, t), rng, from, by)
            if (t.onTable && !levitates(t) && !standsClear(t)) landAtFoot(t, from, cells.drop(i + 1))?.let { trail += it }
            break
        }
        // SIM-32, Rulebook p.26: a forced move is a move, so moving into contact with a mine sets it off; a model still standing goes on
        if (!flies && mines.isNotEmpty() && !checkMines(t, rng, forced = true)) break
    }
    // FLYING (p.26): only a mine it finishes the move in contact with goes off
    if (flies && t.pos != start && !over && t.alive && t.status == Status.ACTIVE && mines.isNotEmpty()) checkMines(t, rng, forced = true)
    t.fortified = t.fortified && t.pos == start
    send(part = false)
}

/** APP-78: the kind of the motion of a forced move: "forced" (thrown, not walked), "forced-down" for a model that was Down when it began (held still on its idle frame). */
internal fun forcedKind(wasDown: Boolean): String = if (wasDown) "forced-down" else "forced"

/**
 * Where [t] lands when it goes over the nearest ledge (a drop of 3" or more, [ledge]) within [reach]" of its base: the nearest flat surface beneath that it can
 * occupy (Rulebook p.20), at the foot of the ledge or a step or two further out for a large base. Null: no such ledge.
 */
internal fun GameState.ledgeSpot(t: ModelState, reach: Int): Pos? {
    val k = reach + Math.ceil(rad(t)).toInt() + 2
    fun away(c: Pos) = Geometry.baseToCell(t.at, rad(t), c)
    val low = ring(t.pos, k).filter { board.inBounds(it) && board.passable(it) && ledge(t.pos, it, t) && !deckBars(t.pos, it, t) }
    val edge = low.filter { away(it) <= reach + Geometry.EPS }
    if (edge.isEmpty()) return null
    return low.filter { c -> edge.any { cheb(it, c) <= 2 } && walkable(c, t) }.minWithOrNull(compareBy({ away(it) }, { cheb(it, t.pos) }, { it.y }, { it.x }))
}

/** Lightbringer Rifle: [t] falls over the nearest ledge within 2" ([ledgeSpot]) and takes the Falling Injury Roll. */
internal fun GameState.pushOverLedge(t: ModelState, by: Int, rng: Rng) {
    val spot = ledgeSpot(t, 2) ?: return
    if (cannotBeMoved(t)) return
    val d = drop(t.pos, spot, t)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.pride_comes_before_the_fall", "t" to name(t), "d" to d))
    val from = t.pos
    t.pos = spot
    fallInjury(t, d, rng, from, by)
}

/**
 * RULES-30, Down Results (Rulebook p.23): a model that would be taken Down within 1" of a ledge takes a Success Roll first, so without the -1 DICE of a Down
 * model. Success: it is Down where it is. Failure: it Falls from the nearest ledge (p.20) and is then taken Down. The caller has set [m] Down already and asks
 * this once, when it was standing. A FLYING or levitating model does not Fall. [killed] runs when the Fall takes it Out of Action.
 */
internal fun GameState.ledgeCheck(m: ModelState, rng: Rng, killed: () -> Unit = {}) {
    if (over || !m.alive || !m.onTable || m === dragon || levitates(m) || isFlying(m)) return
    // Living Battlefield (p.87): on the Dragon's back it is asked wherever it stands
    val spot = ledgeSpot(m, if (rides(m)) OFF_BACK else 1) ?: return
    if (holdsOn(m, rng)) return
    val from = m.pos
    fallOff(m, spot, rng)
    if (!m.alive) { fellFrom = from; try { killed() } finally { fellFrom = null } }
}
/** From anywhere on the Dragon's back its edge is this many inches away at most. */
internal const val OFF_BACK = 4

/** The Success Roll of a model that may Fall from where it stands (Rulebook p.23, p.87); false: it Falls. */
internal fun GameState.holdsOn(m: ModelState, rng: Rng): Boolean {
    val held = rollNotes.toList(); rollNotes.clear()   // those of the attack this may come in the middle of
    val dice = blessRoll(m, testDice(m, 0, false, "LEDGE"), false, "LEDGE")
    val rolled = successDice(m.side, dice, rng)
    val ok = tc.engine.dice.SuccessRoll.classify(rolled.sum) != tc.engine.dice.RollResult.FAILURE
    emit("LEDGE - ${m.def.name}", m, null, listOf(successStep("LEDGE", dice, rolled)), if (ok) "HOLDS ON" else "FALLS", if (ok) Tone.GOOD else Tone.BAD, base = { explainTest(m, "LEDGE") })
    rollNotes += held
    if (ok) note(tc.engine.play.LogText.DETAIL + Tr.t(if (rides(m)) "log.dragon.holds_on" else "log.movement.down_beside_a_ledge_holds", "m" to name(m)))
    return ok
}

/** [m] Falls to [spot] with the Injury Roll of a Fall of 3" or more, and is then Down (Rulebook p.20, p.23). [by]: the side that made it Fall. */
internal fun GameState.fallOff(m: ModelState, spot: Pos, rng: Rng, by: Int? = active?.side) {
    val d = drop(m.pos, spot, m)
    if (rides(m)) note(tc.engine.play.LogText.DETAIL + Tr.t("log.dragon.falls_off", "m" to name(m), "d" to d)) else note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.down_beside_a_ledge_falls", "m" to name(m), "d" to d))
    val from = m.pos
    m.pos = spot; m.fortified = false
    offTurn(OffTurn.FORCED_MOVE) { emitMotion(Motion.Travel(m.id, listOf(from, spot), forcedKind(false))) }
    // it is not Down yet while it Falls: a Down result of the Fall places one Blood Marker, and it is not asked again
    ledgeHold++
    m.status = Status.ACTIVE
    try { fallInjury(m, d, rng, from, by) } finally { ledgeHold--; ledgeDue.remove(m); fellTo.remove(m.id) }
    if (m.alive) m.status = Status.DOWN
}

/** RULES-30: runs a move; a model it takes Down is asked whether it Falls ([ledgeCheck]) once the move is over and drawn. */
internal inline fun GameState.holdLedges(rng: Rng, block: () -> Unit) {
    ledgeHold++
    try { block() } finally { ledgeHold-- }
    settleLedges(rng)
}
/** Asks [ledgeCheck] of every model in [GameState.ledgeDue] that still lies Down, unless a move is under way. */
internal fun GameState.settleLedges(rng: Rng) {
    while (ledgeHold == 0 && ledgeDue.isNotEmpty()) { val m = ledgeDue.removeAt(0); val fell = fellTo.remove(m.id); if (m.status == Status.DOWN && (fell == null || fell == m.pos)) ledgeCheck(m, rng) }
}

/** [cannotBeMoved] without its log line, for the AI's estimates. */
internal fun GameState.immovable(t: ModelState): Boolean = t === dragon || "cloak-of-the-morningstar" in t.def.gear || "dignified-conduct" in t.def.abilities

/** Cloak of the Morningstar, Defiant Rebellion: the model cannot be made to make a forced move (the rest of whatever would have moved it still applies). */
fun GameState.cannotBeMoved(t: ModelState): Boolean = t === dragon ||
    ("cloak-of-the-morningstar" in t.def.gear).also { if (it) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.defiant_rebellion_cannot_be_made", "t" to name(t))) } ||
        ("dignified-conduct" in t.def.abilities).also { if (it) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.never_makes_a_forced_move", "t" to name(t), "rule" to Names.rule("Dignified Conduct"))) }

/** Rulebook p.11: a Down model cannot be moved for any reason unless it falls. Every blow-back but those that say "even if it is Down" asks this. */
internal fun GameState.staysDown(t: ModelState): Boolean =
    (t.status == Status.DOWN).also { if (it) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.is_down_and_cannot_be_moved", "t" to name(t))) }

/**
 * A model that survives a hit is blown up to [dist]" in a straight line away from the attacker ([forcedPath]), stopping at the table edge, a model, Impassable
 * terrain or a climb. [inflictPain] adds the limits of the Vivisector's rule (Mercenaries p.9): no Jump Down, and not within 1" of an enemy it was clear of.
 */
internal fun GameState.blowBack(t: ModelState, from: ModelState, dist: Int, rng: Rng, inflictPain: Boolean = false) =
    blowBack(t, (t.pos.x - from.pos.x).toDouble(), (t.pos.y - from.pos.y).toDouble(), dist, from.side, rng, inflictPain)
/** RULES-6: the same, straight away from a point on the battlefield, by an attack of the side [by]. */
internal fun GameState.blowBack(t: ModelState, from: Pt, dist: Int, by: Int, rng: Rng) =
    blowBack(t, (t.at.x - from.x).toDouble(), (t.at.y - from.y).toDouble(), dist, by, rng, false)
private fun GameState.blowBack(t: ModelState, dx: Double, dy: Double, dist: Int, by: Int, rng: Rng, inflictPain: Boolean) {
    val origin = t.pos
    forcedPath(t, awayCells(t, dx, dy, dist, inflictPain), by, rng)
    if (t.pos != origin) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.is_blown_back_by_the", "t" to name(t), "v" to (cheb(t.pos, origin))))
}
/** The cells of a blow-back of up to [dist]" from [t] along (dx, dy), stopping before the table edge, a model, Impassable terrain or a climb (see [blowBack]). */
private fun GameState.awayCells(t: ModelState, dx: Double, dy: Double, dist: Int, inflictPain: Boolean): List<Pos> {
    val len = Math.hypot(dx, dy).coerceAtLeast(1.0)
    val origin = t.pos
    val clearOf = if (inflictPain) enemiesOf(t).filter { !near(it, t) } else emptyList()
    val cells = ArrayList<Pos>()
    fun along(i: Int) = board.surface(Math.round(origin.x + dx / len * i).toInt(), Math.round(origin.y + dy / len * i).toInt(), standHeight(cells.lastOrNull() ?: origin, t))
    for (i in 1..dist) {
        val here = cells.lastOrNull() ?: origin
        val next = along(i)
        if (next == here) continue
        if (board.inBounds(next) && barred(here, next, t)) break
        if (!inflictPain && board.inBounds(next) && ledge(here, next, t) && board.passable(next) && !fits(next, t)) {
            // too close under the ledge for its base: it lands on the first flat surface it can occupy beneath (p.20), a step or two further out
            (1..2).map { along(i + it) }.takeWhile { board.inBounds(it) && board.passable(it) }.firstOrNull { standHeight(it, t) <= standHeight(next, t) && walkable(it, t) }?.let { cells += it }
            break
        }
        if (!board.inBounds(next) || !walkable(next, t) || !squeezes(here, next, t) || climbs(here, next, t) || (drop(next, here, t) > 1 && handholds(here, next, t))) break
        // a step down that would be a Climb the other way is a Jump Down
        if (inflictPain && (climbs(next, here, t) || clearOf.any { touch(next, t, it) })) break
        cells += next
    }
    return cells
}

/**
 * SIM-33, Light of Samael (Court p.17): [t] makes a forced move of [dist]" in a straight line directly away from the caster [from], even if it is Down (no
 * [staysDown]), as a blow-back does ([forcedPath]: free strikes, Dangerous terrain, a Fall).
 */
internal fun GameState.driveBack(t: ModelState, from: ModelState, dist: Int, rng: Rng) {
    val origin = t.pos
    forcedPath(t, awayCells(t, (t.pos.x - from.pos.x).toDouble(), (t.pos.y - from.pos.y).toDouble(), dist, false), from.side, rng)
    if (t.pos != origin) note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_driven_back", "t" to name(t)))
}

/**
 * SIM-33, Dragged Forwards (Tormentor Chain, Rulebook p.36) and Yours to Take (Lance of Asmoday, Court p.27): [t] makes a forced move of up to [dist]" in a
 * straight line toward [to], ending as close to it as it can get (in base contact) through [forcedPath]: free strikes as it leaves an enemy, Dangerous terrain,
 * a Fall when it Jumps Down. SIM-38: it Climbs when the inches left cover the height and its base has room on top (Rulebook p.19), both being told to get as
 * close as possible; a trench wall takes its height too (MOVE-23). The line stops at the table edge, a model, Impassable terrain or a Climb that does not fit. The caller checks
 * [staysDown] (Rulebook p.11). Returns the inches moved.
 */
internal fun GameState.pullToward(t: ModelState, to: ModelState, dist: Int, rng: Rng): Int {
    val origin = t.pos
    val dx = (to.pos.x - origin.x).toDouble(); val dy = (to.pos.y - origin.y).toDouble()
    val len = Math.hypot(dx, dy).coerceAtLeast(1.0)
    val cells = ArrayList<Pos>(); var rise = 0
    for (i in 1..dist) {
        val here = cells.lastOrNull() ?: origin
        if (i + rise > dist || contact(here, t, to)) break
        val x = Math.round(origin.x + dx / len * i).toInt(); val y = Math.round(origin.y + dy / len * i).toInt()
        // MOVE-17: toward a model on a deck, up onto it where it can be climbed
        val next = Pos(x, y, 1).takeIf { to.pos.up != 0 && board.inBounds(it) && board.inBounds(here) && !deckBars(here, it, t) } ?: board.surface(x, y, standHeight(here, t))
        if (next == here) continue
        if (board.inBounds(next) && barred(here, next, t)) break
        if (!board.inBounds(next) || !walkable(next, t) || !squeezes(here, next, t)) break
        val up = if (climbs(here, next, t)) riseOf(here, next, t) else trenchRise(here, next, t)
        if (up > 0) { rise += up; if (i + rise > dist) break }
        cells += next
    }
    forcedPath(t, cells, to.side, rng)
    return Math.round(Math.hypot((t.pos.x - origin.x).toDouble(), (t.pos.y - origin.y).toDouble())).toInt()
}
/** Disengage (campaign, Rulebook p.57): enemies cannot make free strikes against the model. */
internal fun GameState.disengages(m: ModelState) = "disengage" in m.def.abilities

private fun GameState.retreat(m: ModelState, to: Pos, rng: Rng) {
    act.movedOrCharged = true
    if (sideHas(m.side, "burning-shame")) models.filter { it.side != m.side && it.alive && it.blessing < 6 }.maxByOrNull { data.totalCost(it.def) }?.let { addBlessing(it); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.gains_a_blessing_marker", "it" to name(it), "rule" to Names.rule("Burning Shame"))) }
    if (enemiesOf(m).any { near(it, m) && data.gearOf(it.def).any { g -> "TAKWIN BIRD" in g.tags } } && !riskySuccess(m, rng, 0, "CAUSE CONFUSION")) {
        endAct(EndReason.RISKY_FAILED, "CAUSE CONFUSION"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.cannot_retreat_and_its_activation", "m" to name(m), "rule" to Names.rule("Takwin Anqa Bird"))); return
    }
    note(Tr.t("log.movement.retreats", "m" to name(m), "v" to m.pos.x, "v2" to m.pos.y, "toX" to to.x, "toY" to to.y))
    val slashing = act.slashed && m.id == active?.id
    val shadow = slashing || ("shadow-walker" in m.def.abilities && payBlood(2, m.side, m, choose = false))
    if (slashing) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.slashing_attack_drew_blood_this", "m" to name(m)))
    else if (shadow) note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.casts_no_free_strikes", "m" to name(m), "rule" to Names.rule("Shadow-walker")))
    // Leech Grip (Grail Strain, Black Grail p.13): a Retreat ACTION within 1" of the Thrall places 1 Blood Marker on the model retreating
    for (e in enemiesOf(m).filter { it.onTable && it.alive && "leech-grip" in it.def.abilities && near(it, m) }) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.leech_grip_a_blood_marker", "m" to name(m))); addBlood(m, if (favoured(e, "leech-grip")) leechGrip(m, e, rng) else 1, e) }
    // Elitist (Witchburner): enemies without ELITE make no free strikes when it retreats
    for (e in enemiesOf(m).filter { !shadow && !disengages(m) && !unstoppable(m, it) && near(it, m) && !(it === dragon && rides(m)) && it.status == Status.ACTIVE && ("elitist" !in m.def.abilities || "ELITE" in it.def.keywords) }) {
        // A free strike is a single Melee Attack with one weapon (CLEAVE X gives X attacks); a PISTOL may make a single Ranged Attack instead.
        // Grand Anchorite, Impossible to Stop (Saint Methodius, p.17): no Melee Attack at it as it retreats (a PISTOL shot is still allowed)
        val weapons = fightWeapons(e).filter { (it.id != "trample" || m.status == Status.DOWN) && it.id != "de-coronate" && !(hasKit(m, "grand-anchorite") && it.kind == WeaponKind.MELEE) }
        val w = weapons.maxByOrNull { cache.get(attackContext(e, it, m)).second.pDownOrWorse } ?: continue
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.free_strike_by", "e" to name(e)))
        m.slipped = false
        offTurn(OffTurn.FREE_STRIKE_RETREAT) { cleave(e, w) { if (!over && m.alive && m.status == Status.ACTIVE && !m.slipped) resolveAttack(e, w, m, rng) } }
        if (over) return
        if (m.slipped) { m.slipped = false; note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.the_retreat_ends_after_the", "rule" to Names.rule("Time Slip"))); return }
        if (m.status != Status.ACTIVE) { endAct(EndReason.TAKEN_DOWN); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.retreat_fails")); return }
    }
    walk(m, movePlan(m, to, retreat = true)?.cells ?: listOf(to), rng, "retreat")
}

/**
 * MINED terrain: a model that moves into contact with it sets it off (NEGATE MINED ignores it). False if the move must stop.
 * Defuse Mine (Prussia p.29, SIM-40): as it moves from [from] into contact, the player may halt it to defuse the mine with a Risky Success Roll; the move
 * ends there either way, the Activation only on a Failure. [left]: what is left of the move. [forced]: a forced move ([forcedPath], SIM-32) is not
 * "when you move" it, so nothing is asked. [walk]: the walk in progress, sent up to here before the question.
 */
internal fun GameState.besideMine(mine: Pos, p: Pos): Boolean = cheb(mine, p) <= 1 && (mine.up == p.up || Math.abs(board.heightAt(mine) - board.heightAt(p)) <= 1)   // MOVE-17: a mine lies on one level
internal fun GameState.checkMines(m: ModelState, rng: Rng, from: Pos = m.pos, left: () -> Int = { 0 }, forced: Boolean = false, walk: Walk? = null): Boolean {
    val gas = scenario.rules.mines?.gas == true; var stopped = false
    for (mine in mines.filter { minedAt(it, m, m.pos) }.let { if (gas && it.size > 1) blastOrder(m, it) else it }) {
        val k = mine.marker; val hidden = k != null && !k.known
        if (hidden) {   // Slaughter Mines (IV, Rulebook p.83): the move halts while the marker is revealed
            walk?.part()
            k!!.known = true
            note(Tr.t(if (k.live) "log.scene.mine_live" else "log.scene.mine_dud", "m" to name(m), "n" to k.number))
            if (!k.live) { mines.remove(mine); continue }
        }
        if (!forced && !stopped && "defuse-mine" in m.def.abilities && (hidden || !minedAt(mine, m, from))) {
            val own = mine.setter == m.id; val rest = left()
            walk?.part()   // APP-192: the way to the mine is shown before the question and its roll, as with a Climb (APP-183)
            if (choosers[m.side]?.defuseMine(this, m, mine.cells, own, rest) ?: autoDefuse(m, mine.cells, own, rest)) {
                act.halted = true
                if (riskySuccess(m, rng, 0, "DEFUSE MINE")) { mines.remove(mine); note(Tr.t("log.movement.defuses_the_mine", "m" to name(m))) }
                else { note(Tr.t("log.movement.fails_to_defuse_the_mine", "m" to name(m))); endAct(EndReason.RISKY_FAILED, "DEFUSE MINE") }
                return false
            }
        }
        if ("NEGATE MINED" in m.def.keywords) continue
        mines.remove(mine)
        note(Tr.t("log.movement.sets_off_a_mine", "m" to name(m)))
        if (gas && k != null) {   // SCENARIOS-28 (X, Rulebook p.94): GAS in place of SHRAPNEL, a Gas Cloud Marker in place of the mine; each explosion is resolved, also when an earlier one of the same step took the model Down
            applyHazardInjury(m, 0, rng, Tr.t("card.movement.is_hit_by_a_mine"), gas = true)
            if (m.alive && !negates(m, "GAS")) { addBlood(m, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.gas_blood_marker_on", "m" to name(m))) }
            setUpCloud(k.number, k.at)
            if (over || !m.alive) return false
            if (m.status != Status.ACTIVE) stopped = true
            continue
        }
        galeroBlessing(m)
        applyHazardInjury(m, 0, rng, Tr.t("card.movement.is_hit_by_a_mine"))
        minedOnce(m)
        if (m.alive && !negates(m, "SHRAPNEL")) { addBlood(m, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.movement.shrapnel_blood_marker_on", "m" to name(m))) }
        if (m.status != Status.ACTIVE) return false
    }
    return !stopped
}

/**
 * SIM-42, MINED (Rulebook p.26): the cells of the route [cells] where [m] would set off a mine, one for each mine; a FLYING model only sets one off where the
 * route ends, a model with NEGATE MINED none. [later]: a further leg of a path, so a mine beside its start has already gone off.
 */
fun GameState.minesOnRoute(m: ModelState, cells: List<Pos>, later: Boolean = false): List<Pos> = mineRisks(m, cells, later).map { it.first }

/** SCENARIOS-24: [minesOnRoute] with the chance that each is a mine at all, as the side of [m] knows it ([mineChance]): below 1 only for a Mine Marker not revealed yet. */
fun GameState.mineRisks(m: ModelState, cells: List<Pos>, later: Boolean = false): List<Pair<Pos, Double>> {
    if (mines.isEmpty() || "NEGATE MINED" in m.def.keywords) return emptyList()
    val touched = if (isFlying(m)) cells.takeLast(1) else cells
    return mines.mapNotNull { mine ->
        if (later && minedAt(mine, m, m.pos)) return@mapNotNull null
        val at = touched.firstOrNull { c -> minedAt(mine, m, c) } ?: return@mapNotNull null
        mineChance(mine, m.side).takeIf { it > 0 }?.let { at to it }
    }
}

/** The index in the route [cells] where [m] is expected to halt and defuse a mine ([BloodChooser.expectsDefuse]), or -1: it walks on, or a player will be asked. */
fun GameState.haltStep(m: ModelState, cells: List<Pos>): Int {
    if (mines.isEmpty() || "defuse-mine" !in m.def.abilities) return -1
    var from = m.pos
    for ((i, c) in cells.withIndex()) {
        for (mine in mines) if (mine.marker?.known != false && minedAt(mine, m, c) && !minedAt(mine, m, from)) {   // nobody plans for a marker not revealed yet
            val own = mine.setter == m.id; val left = routeLeft(c, cells.drop(i + 1))
            if (choosers[m.side]?.expectsDefuse(this, m, mine.cells, own, left) ?: autoDefuse(m, mine.cells, own, left)) return i
        }
        from = c
    }
    return -1
}

/** How near (inches) a friend without NEGATE MINED has to be for the automatic choice to defuse a mine. */
private const val DEFUSE_FRIEND = 6

/**
 * The default choice of Defuse Mine (SIM-40): never at a mine its own side set (SIM-43; [ownMine]: it set it itself); otherwise when a friend the mine would hurt is within 6" of it, or 1" or less of
 * the move is left ([left], hundredths of an inch), so that halting costs nothing.
 */
fun GameState.autoDefuse(m: ModelState, mineCells: Set<Pos>, ownMine: Boolean, left: Int): Boolean = !ownMine && !friendlyMine(m, mineCells) && (left <= Geometry.UNIT ||
    models.any { f -> f.side == m.side && f !== m && f.onTable && f.alive && "NEGATE MINED" !in f.def.keywords && mineCells.any { Geometry.gap(f.at, rad(f), Pt.centreOf(it), 0.0) <= DEFUSE_FRIEND + Geometry.EPS } })

/** SIM-43: whether a model of [m]'s side set the mine on [mineCells]. */
private fun GameState.friendlyMine(m: ModelState, mineCells: Set<Pos>): Boolean =
    mines.any { mine -> mine.cells == mineCells && (mine.marker?.side == m.side || models.any { it.id == mine.setter && it.side == m.side }) }

/** The length of the route [cells] from [from], in hundredths of an inch (a jump or a climb over counts as its length over the ground). */
internal fun GameState.routeLeft(from: Pos, cells: List<Pos>): Int {
    var at = from; var sum = 0
    for (c in cells) { sum += if (cheb(at, c) > 1) hundredths(cheb(at, c)) else stepCost(at, c); at = c }
    return sum
}

/** How far to look for a route to a charge target that evaded: longer than any charge, so a charge that now falls short still heads the right way. */
private const val EVADE_SEARCH = 24

/** How many destinations the default evade choice compares: the farthest cells, and the farthest beside a friend. */
private const val EVADE_FAR_CELLS = 5
private const val EVADE_SCREEN_CELLS = 3
