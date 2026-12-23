package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.i18n.Names
import tc.engine.i18n.Tr

/** RULES-22: a quarter of the battlefield swathed in smoke by a Smokescreen: its edges on the table, in hundredths of an inch as [Pt]. */
@Serializable data class SmokeQuarter(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** The straight line from [a] to [b], seen from above, crosses or touches the quarter. */
    fun touches(a: Pt, b: Pt): Boolean {
        if (maxOf(a.x, b.x) < left || minOf(a.x, b.x) > right || maxOf(a.y, b.y) < top || minOf(a.y, b.y) > bottom) return false
        // the corners all lie on one side of the line: it passes by
        fun side(x: Int, y: Int): Int = ((b.x - a.x).toLong() * (y - a.y) - (b.y - a.y).toLong() * (x - a.x)).compareTo(0L)
        val s = side(left, top)
        return s == 0 || side(right, top) != s || side(left, bottom) != s || side(right, bottom) != s
    }
}

/** The four equal quarters of the battlefield, inside the rim (Rulebook p.73): top left, top right, bottom left, bottom right as the 2D map shows them. */
fun smokeQuartersOf(b: Board): List<SmokeQuarter> {
    val x0 = b.fieldLeft * Geometry.UNIT; val x1 = (b.fieldRight + 1) * Geometry.UNIT; val y1 = b.height * Geometry.UNIT
    val mx = (x0 + x1) / 2; val my = y1 / 2
    return listOf(SmokeQuarter(x0, 0, mx, my), SmokeQuarter(mx, 0, x1, my), SmokeQuarter(x0, my, mx, y1), SmokeQuarter(mx, my, x1, y1))
}

/**
 * Swathed in Smoke (Smokescreen, Rulebook p.73): the DICE a Ranged Attack from [from] at [to] loses, -1 for each Smokescreen whose quarter its Line of Sight
 * crosses. The book does not say what two of them do to one quarter: each counts (house reading).
 */
fun GameState.smokePenalty(from: Pt, to: Pt): Int = if (smokeQuarters.isEmpty()) 0 else -smokeQuarters.count { it.touches(from, to) }

/** [smokePenalty] of a shot by [a], standing on [aPos], at [t], standing on [tPos]: from the gun itself when it fires a [battery]. */
internal fun GameState.smokePenalty(a: ModelState, aPos: Pos, t: ModelState, tPos: Pos, battery: GameState.Battery? = null): Int {
    if (smokeQuarters.isEmpty()) return 0
    val to = ptOf(t, tPos)
    return smokePenalty(battery?.centre ?: ptOf(a, aPos, to), to)
}

/**
 * The quarter the AI fills for [side], by its place in [smokeQuartersOf]: the one that hinders the enemy's shooters more than its own, or null when none does.
 * Each shooter counts once, by the share of its targets that the smoke would lie before.
 */
internal fun GameState.aiSmokeQuarter(side: Int): Int? {
    val on = models.filter { it.onTable && it.alive }
    val shooters = on.filter { rangedWeapons(it).isNotEmpty() }
    fun gain(q: SmokeQuarter) = shooters.sumOf { s ->
        val targets = on.filter { it.side != s.side }
        if (targets.isEmpty()) 0.0 else targets.count { q.touches(s.at, it.at) }.toDouble() / targets.size * (if (s.side == side) -1 else 1)
    }
    val gains = smokeQuartersOf(board).map(::gain)
    val best = gains.indices.maxByOrNull { gains[it] } ?: return null
    return best.takeIf { gains[it] > 1e-9 }
}

/** Every Smokescreen on the table is used or kept, [ask] telling who picks for its bearer (null: the AI). Returns the lines for the log, which it also writes there. */
internal fun GameState.useSmokescreens(ask: (ModelState) -> ((ChoiceCard) -> Int)? = { null }): List<String> =
    models.filter { it.alive && hasKit(it, "smokescreen") }.mapNotNull { useSmokescreen(it, ask(it)) }.onEach { note(it) }

/** Swathed in Smoke (Rulebook p.73): [m]'s side may use its Smokescreen after deployment and names the quarter, through [ask] (null: the AI). Returns the line for the log, or null when it is kept. */
private fun GameState.useSmokescreen(m: ModelState, ask: ((ChoiceCard) -> Int)?): String? {
    val names = listOf("deploy.smoke_top_left", "deploy.smoke_top_right", "deploy.smoke_bottom_left", "deploy.smoke_bottom_right").map { Tr.t(it) }
    val left = Deployment.isLeft(this, m.side)
    val options = names.mapIndexed { i, n -> Tr.t(if ((i % 2 == 0) == left) "deploy.smoke_your_side" else "deploy.smoke_enemy_side", "quarter" to n) }
    val rule = Names.rule("Smokescreen")
    val card = ChoiceCard(rule, Tr.t("deploy.smoke_pick_a_quarter"), listOf(Tr.t("deploy.smoke_do_not_use")) + options, (aiSmokeQuarter(m.side) ?: -1) + 1)
    val k = (ask?.invoke(card) ?: card.suggested) - 1
    val q = smokeQuartersOf(board).getOrNull(k) ?: return null
    m.usedUp += "smokescreen"; smokeQuarters += q
    return Tr.t("deploy.smoke_used", "v" to name(m), "rule" to rule, "quarter" to names[k])
}
