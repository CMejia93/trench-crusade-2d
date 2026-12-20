package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.HashMap
import tc.engine.platform.merge

// GameState, part: the two spells that take markers off other models and place them next to the caster (RULES-8):
// What is Yours is Mine (Envy, Court p.29) and Greedy Hearts (Greed, Court p.21). The player picks the mix; the AI's pick is the default.

/** A kind of marker a spell can take. */
enum class MarkerKind { BLOOD, BLESSING, INFECTION, SIN }

/** [n] markers of [kind] taken off the model [modelId]. */
@Serializable data class MarkerTake(val modelId: Int, val kind: MarkerKind, val n: Int)

/** Markers of [kind] next to the model. */
fun ModelState.markers(kind: MarkerKind): Int = when (kind) {
    MarkerKind.BLOOD -> blood; MarkerKind.BLESSING -> blessing; MarkerKind.INFECTION -> infection; MarkerKind.SIN -> sin
}

/** The marker's name for a log line or a prompt ("Blood", "sangre"). */
fun MarkerKind.kindName(): String = when (this) {
    MarkerKind.BLOOD -> Tr.t("card.specials.marker_kind_blood"); MarkerKind.BLESSING -> Tr.t("card.specials.marker_kind_blessing")
    MarkerKind.INFECTION -> Tr.t("card.specials.marker_kind_infection"); MarkerKind.SIN -> Tr.t("card.specials.marker_kind_sin")
}

/**
 * The kinds each spell takes. What is Yours is Mine (p.29): "BLOOD MARKERS, BLESSING MARKERS OR SIN MARKERS (in any combination)";
 * Greedy Hearts (p.21): "BLOOD MARKERS, BLESSING MARKERS, INFECTION MARKERS or SIN MARKERS (in any combination)".
 */
fun theftKinds(spell: String): List<MarkerKind> =
    if (spell == "greedy-hearts") MarkerKind.entries.toList() else listOf(MarkerKind.BLOOD, MarkerKind.BLESSING, MarkerKind.SIN)

/** How many markers the cast takes at most: the Cost paid for What is Yours is Mine ("an equal number"), 6 for Greedy Hearts ("up to 6"). */
fun theftLimit(spell: String, cost: Int): Int = if (spell == "greedy-hearts") 6 else cost

/**
 * How many markers of [kind] the caster [m] may take off [o]: all it has, except Blood Markers its own side cannot remove
 * (GOLEM, Disturbing Presence: [markerLock] speaks of the model's own side).
 */
fun GameState.takeable(m: ModelState, o: ModelState, kind: MarkerKind): Int =
    if (kind == MarkerKind.BLOOD && o.side == m.side && markerLock(o) != null) 0 else o.markers(kind)

/** Whether [m] can hold Sin Markers placed next to it: a DEMONIC model, or any model of a side with Vetiti Voluptas (as [spellUnits] counts them). */
fun GameState.holdsSin(m: ModelState): Boolean = "DEMONIC" in m.def.keywords || sideHas(m.side, "vetiti-voluptas")

/**
 * How many more markers of [kind] can be placed next to the caster: no model has more than 6 of a kind; Sin Markers only on a model that
 * [holdsSin]; Blood Markers never on a model with Berserker or Wrath of God. Markers taken past that are removed and not placed.
 */
fun GameState.theftRoom(m: ModelState, kind: MarkerKind): Int = when {
    kind == MarkerKind.SIN && !holdsSin(m) -> 0
    kind == MarkerKind.BLOOD && ("berserker" in m.def.abilities || "wrath-of-god" in m.def.abilities) -> 0
    else -> maxOf(0, 6 - m.markers(kind))
}

/**
 * The models a cast of [spell] by [m] may take markers from. What is Yours is Mine: its target (a model in Line of Sight, friend or foe).
 * Greedy Hearts: models within 3" (friend or foe) that are strictly **above** the Weregild Threshold (p.21: "that are above the Weregild Threshold";
 * the spell's own word, not Avaritian Audit's "or more"); enemies count Amass Wealth's halved Threshold.
 */
fun GameState.theftCandidates(m: ModelState, spell: String, targetId: Int): List<ModelState> {
    val kinds = theftKinds(spell)
    val pool = if (spell == "greedy-hearts") models.filter { o ->
        o.onTable && o.id != m.id && within(o, m, 3) && (ducatValue(o)?.let { v -> v > (if (o.side != m.side) thresholdFor(o) else weregildThreshold()) } == true)
    } else listOfNotNull(targetId.takeIf { it >= 0 }?.let { model(it) })
    return pool.filter { o -> kinds.any { takeable(m, o, it) > 0 } }.sortedBy { if (it.side != m.side) 0 else 1 }
}

/**
 * True when [takes] is a legal answer: every amount positive, from one of [candidates], of a kind the spell takes, no more of a model's kind than
 * it has, and no more than [limit] in all. Fewer than the limit is legal ("you can remove", "up to 6").
 */
fun GameState.legalTakes(m: ModelState, takes: List<MarkerTake>, candidates: List<ModelState>, kinds: List<MarkerKind>, limit: Int): Boolean {
    if (takes.any { it.n <= 0 || it.kind !in kinds } || takes.sumOf { it.n } > limit) return false
    for ((key, group) in takes.groupBy { it.modelId to it.kind }) {
        val o = candidates.firstOrNull { it.id == key.first } ?: return false
        if (group.sumOf { it.n } > takeable(m, o, key.second)) return false
    }
    return true
}

/**
 * AI worth of taking one marker of [kind] off [from] and placing it next to [to] (the caster), [placed] saying whether there is room for it.
 * Blessing Markers help whoever holds them; Blood and Infection Markers hurt whoever holds them (spent by the opponent), so they are worth taking off a
 * friend that is worth more than the caster and never off an enemy; Sin Markers fuel the side's spells, so an enemy's are worth taking (it loses one)
 * and a friend's only move within the same pool.
 */
fun GameState.markerTakeWorth(kind: MarkerKind, from: ModelState, to: ModelState, placed: Boolean): Double {
    val foe = from.side != to.side
    fun w(x: ModelState) = 0.07 * aiWorth(x)
    return when (kind) {
        MarkerKind.BLESSING -> (if (foe) w(from) else -w(from)) + (if (placed) w(to) else 0.0)
        MarkerKind.BLOOD, MarkerKind.INFECTION -> (if (foe) -w(from) else w(from)) - (if (placed) w(to) else 0.0)
        MarkerKind.SIN -> if (foe) w(from) + (if (placed) 0.5 * w(to) else 0.0) else if (placed) 0.0 else -0.5 * w(to)
    }
}

/** The AI's pick for a cast: up to [limit] markers, one at a time, the best worth first, while a marker is worth taking; with the total worth. */
fun GameState.suggestTakes(m: ModelState, candidates: List<ModelState>, kinds: List<MarkerKind>, limit: Int): Pair<List<MarkerTake>, Double> {
    val taken = HashMap<Pair<Int, MarkerKind>, Int>()
    val placed = HashMap<MarkerKind, Int>()
    var total = 0.0
    repeat(limit) {
        var best: Pair<ModelState, MarkerKind>? = null
        var bestW = 0.0
        for (o in candidates) for (k in kinds) {
            if (takeable(m, o, k) - (taken[o.id to k] ?: 0) <= 0) continue
            val w = markerTakeWorth(k, o, m, theftRoom(m, k) - (placed[k] ?: 0) > 0)
            if (w > bestW + 1e-9) { best = o to k; bestW = w }
        }
        val (o, k) = best ?: return taken.toTakes(candidates, kinds) to total
        taken.merge(o.id to k, 1, Int::plus); placed.merge(k, 1, Int::plus); total += bestW
    }
    return taken.toTakes(candidates, kinds) to total
}

private fun Map<Pair<Int, MarkerKind>, Int>.toTakes(candidates: List<ModelState>, kinds: List<MarkerKind>): List<MarkerTake> =
    candidates.flatMap { o -> kinds.mapNotNull { k -> this[o.id to k]?.let { MarkerTake(o.id, k, it) } } }

/**
 * Resolves the taking part of What is Yours is Mine or Greedy Hearts once the Cost is paid: the caster's side picks the mix (the AI's pick is the
 * default and replaces an illegal answer), then each marker is removed and placed next to the caster as far as [theftRoom] allows.
 */
internal fun GameState.stealMarkers(m: ModelState, spell: String, cost: Int, targetId: Int) {
    val candidates = theftCandidates(m, spell, targetId)
    val kinds = theftKinds(spell); val limit = theftLimit(spell, cost)
    val auto = suggestTakes(m, candidates, kinds, limit).first
    val takes = if (candidates.isEmpty()) emptyList()
        else choosers[m.side]?.markerTakes(this, m, spell, limit, candidates, auto)?.takeIf { legalTakes(m, it, candidates, kinds, limit) } ?: auto
    for (t in takes) {
        val o = model(t.modelId)
        val n = minOf(t.n, takeable(m, o, t.kind))
        if (n <= 0) continue
        val put = minOf(n, theftRoom(m, t.kind))
        when (t.kind) {
            MarkerKind.BLOOD -> { o.blood -= n; m.blood += put }
            MarkerKind.BLESSING -> { o.blessing -= n; m.blessing += put }
            MarkerKind.INFECTION -> { o.infection -= n; m.infection += put }
            MarkerKind.SIN -> { o.sin -= n; m.sin += put }
        }
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.takes_marker_s_from", "m" to name(m), "n" to n, "v" to t.kind.kindName(), "o" to name(o)))
    }
    if (takes.isEmpty()) note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.finds_nothing_to_take", "rule" to Names.rule(if (spell == "greedy-hearts") "Greedy Hearts" else "What is Yours is Mine")))
}
