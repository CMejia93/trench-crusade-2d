package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.Rng
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.Math

// RULES-34: the Trench Companion (Rulebook p.74), a second model that hangs on a piece of Battlekit of its owner.

private const val ITEM = "trench-companion"

/**
 * The warband with its Trench Companion as a model of its own, after the others (their slots stay). The Glory Points paid for the animal and its options move from
 * the owner to it, so what a side loses with each of the two is counted once. A warband without one, or that has it already, is returned as it is.
 */
fun Warband.withCompanion(data: GameData): Warband {
    if (modelIds.any { it.startsWith(GameData.COMPANION) }) return this
    val owner = modelIds.indexOfFirst { ITEM in it && ITEM in data.model(it).gear }
    if (owner < 0) return this
    val def = data.model(modelIds[owner])
    val bought = def.gear.filter { it.startsWith("companion-") }
    val price = (bought + ITEM).sumOf { data.itemGlory(def.faction, it) }
    val ducats = costs?.takeIf { it.size == modelIds.size } ?: modelIds.map { data.totalCost(data.model(it)) }
    val points = glory?.takeIf { it.size == modelIds.size } ?: modelIds.map { data.gloryCost(data.model(it)) }
    val key = (listOf(GameData.COMPANION, "of:" + def.id) + bought.sorted()).joinToString("+")
    return copy(modelIds = modelIds + key, costs = ducats + 0, glory = points.mapIndexed { i, n -> if (i == owner) n - price else n } + price, names = names?.let { it + data.model(key).name })
}

/** A Trench Companion: a model for the Initiative and the Field Strength, not for Morale Checks. */
fun isCompanion(m: ModelState): Boolean = m.def.id == GameData.COMPANION

/** The owner of the Trench Companion [m] (one per warband). */
fun GameState.ownerOf(m: ModelState): ModelState? = if (!isCompanion(m)) null else models.firstOrNull { it.side == m.side && ITEM in it.def.gear }

/** The Trench Companion of [m], or null. */
fun GameState.companionOf(m: ModelState): ModelState? = if (ITEM !in m.def.gear) null else models.firstOrNull { it.side == m.side && isCompanion(it) }

/** Half of the Movement of [m] now, in hundredths of an inch: what a Mercy Companion has while it drags a friend. */
private fun GameState.dragBudgetH(m: ModelState): Int = moveAllowanceH(m, m.id == active?.id && act.standingUp) / 2

/** Mercy Companion: the Down friends [m] can drag along with a Move now: in contact with it and more than 1" from every enemy. */
internal fun GameState.draggable(m: ModelState): List<ModelState> =
    if (!hasKit(m, "companion-mercy") || act.movedOrCharged || m.status != Status.ACTIVE || engagers(m).isNotEmpty()) emptyList()
    else alliesOf(m).filter { f -> f.onTable && f.status == Status.DOWN && !cannotBeMoved(f) && apart(m, f) <= CONTACT && enemiesOf(f).none { it.onTable && near(it, f) } && dragCells(m, f).isNotEmpty() }

/** Models stand on 1" cells unless placed on an exact point, so two bases next to each other can have a small gap between them. */
private const val CONTACT = 0.5

/** Where [m] can go with [f]: a Move of half its Movement that leaves room for the friend beside it. */
internal fun GameState.dragCells(m: ModelState, f: ModelState): List<Pos> =
    moveCellsH(m, dragBudgetH(m)).filter { c -> !board.dangerous(c) && besideCell(m, c, f) != null }.sortedWith(compareBy({ it.y }, { it.x }, { it.up }))

/** The free cell next to [c], where [m] will stand, that [f] is dragged to: the one nearest to where it lies. */
private fun GameState.besideCell(m: ModelState, c: Pos, f: ModelState): Pos? = ring(c, clearance(m, f)).filter { p ->
    board.passable(p) && !board.dangerous(p) && fits(p, f) && !crowded(p, f) { it !== m } && Math.abs(standHeight(p, f) - standHeight(c, m)) <= 1 && gapIn(f, p, m, c) >= -Geometry.EPS &&
        enemiesOf(f).none { it.onTable && touch(p, f, it) }
}.minWithOrNull(compareBy({ cheb(it, f.pos) }, { it.y }, { it.x }))

/** How much safer [c] is than where [f] lies: the inches gained from the nearest enemy that can still reach it. */
internal fun GameState.dragGain(f: ModelState, c: Pos): Double {
    val foes = enemiesOf(f).filter { it.onTable && it.status == Status.ACTIVE && meleeWeapons(it).isNotEmpty() && within(it, f, 14) }
    return if (foes.isEmpty()) 0.0 else foes.minOf { gapIn(f, c, it, it.pos) } - foes.minOf { apart(f, it) }
}

/** Mercy Companion (Rulebook p.74): the Move ACTION of [m] at half its Movement, with the Down friend [f] dragged to its side. */
internal fun GameState.drag(m: ModelState, f: ModelState, rng: Rng) {
    val cells = dragCells(m, f)
    val best = cells.maxWithOrNull(compareBy({ dragGain(f, it) }, { -it.y }, { -it.x })) ?: return
    val card = CellCard(m, Names.rule("Mercy Companion"), Tr.t("card.specials.drag_where", "m" to m.def.name, "f" to f.def.name), cells, best)
    val to = choosers[m.side]?.chooseCell(this, card)?.takeIf { it in cells } ?: best
    val plan = movePlanH(m, to, budget = dragBudgetH(m)) ?: return
    act.movedOrCharged = true
    m.fortified = false
    note(Tr.t("log.specials.drags", "m" to name(m), "f" to name(f), "x" to to.x, "y" to to.y, "rule" to Names.rule("Mercy Companion")))
    walk(m, plan.cells, rng)
    if (!m.onTable || !m.alive || m.pos != to) return
    besideCell(m, to, f)?.let { f.pos = it; f.fortified = false }
}
