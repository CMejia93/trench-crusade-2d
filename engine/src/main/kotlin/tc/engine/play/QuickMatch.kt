package tc.engine.play

import tc.engine.data.GameData
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Places
import tc.engine.sim.Scenario
import kotlin.random.Random
import tc.engine.platform.HashSet

/** A rolled quick match (APP-14): everything a session needs but the AI style, which comes from the options. */
data class QuickMatchSetup(val scenario: Scenario, val map: MapLayout, val mine: Roster, val theirs: Roster, val humanSide: Int, val seed: Long) {
    /** The scenario played on [map]: the scenario itself when [map] is its own table. */
    val play: Scenario get() = if (map.id == scenario.mapId) scenario else scenario.withMap(map)
}

/**
 * Quick match (APP-14, `docs/plans/2026-12-12-quick-match.md`): the player picks only the match format; the scenario, a table built for it, both
 * warbands and the edges are rolled. Only warbands that fit the format and are legal in it count, one per distinct contents, and a format needs two.
 */
object QuickMatch {
    /** The warbands of [pool] that fit [format] and are legal in it ([Format.legal]), one per distinct models, Armoury and variant (the first by pool order). */
    fun eligible(data: GameData, pool: List<Roster>, format: Format): List<Roster> {
        val seen = HashSet<Any>()
        return pool.filter { r -> contents(r) !in seen && format.legal(data, r) && seen.add(contents(r)) }
    }

    /** What makes two warbands the same list: the models, the Armoury pieces and the variant. */
    private fun contents(r: Roster) = Triple(r.models, r.armoury, r.variant)

    /** The formats with at least two eligible warbands. */
    fun formats(data: GameData, pool: List<Roster>): List<Format> = Format.entries.filter { eligible(data, pool, it).size >= 2 }

    /** The tables a quick match of [s] may use: its own, and the tables built for it whose terrain keeps clear of its objectives. */
    fun tables(s: Scenario): List<MapLayout> {
        val own = Maps.byId(s.mapId ?: "") ?: Places.townSquare
        return listOf(own) + Maps.madeFor(s.id).filter { it.id != own.id && s.misfit(it) == null }
    }

    private fun factionOf(data: GameData, r: Roster): String? = r.models.keys.firstOrNull()?.let { runCatching { data.model(it).faction }.getOrNull() }

    /**
     * APP-113: the warbands a random opponent in the match setup is drawn from: [eligible] in [format], of [faction] when one is picked; a different
     * list from [mine] when there is one, and with no faction picked one from another faction than [mine]'s when there is one (Quick match's rule).
     * Empty when no warband fits, so the setup cannot start yet.
     */
    fun opponents(data: GameData, pool: List<Roster>, format: Format, faction: String?, mine: Roster?): List<Roster> {
        val el = eligible(data, pool, format).filter { faction == null || factionOf(data, it) == faction }
        val other = el.filter { mine == null || contents(it) != contents(mine) }.ifEmpty { el }
        if (faction != null || mine == null) return other
        val f = factionOf(data, mine)
        return other.filter { factionOf(data, it) != f }.ifEmpty { other }
    }

    /** APP-113: a random opponent drawn from [opponents], or null when none fits. */
    fun drawOpponent(data: GameData, pool: List<Roster>, format: Format, faction: String?, mine: Roster?, rng: Random): Roster? =
        opponents(data, pool, format, faction, mine).let { if (it.isEmpty()) null else it[rng.nextInt(it.size)] }

    /**
     * Rolls a match in [format], or null when fewer than two warbands are eligible. Two different warbands, from two factions when the pool has
     * more than one (a mirror of one faction only when nothing else is eligible); which side gets which is a coin flip, so neither is favoured.
     * APP-114: with [keepMine] the player's warband is that one on every roll and only the opponent is drawn ([opponents]'s rule); a [keepMine] that is
     * not eligible in [format] is ignored.
     */
    fun roll(data: GameData, pool: List<Roster>, format: Format, rng: Random, keepMine: Roster? = null): QuickMatchSetup? {
        val el = eligible(data, pool, format)
        if (el.size < 2) return null
        if (keepMine != null && el.any { contents(it) == contents(keepMine) }) {
            val sc = Scenario.all[rng.nextInt(Scenario.all.size)]
            val tabs = tables(sc)
            val map = tabs[rng.nextInt(tabs.size)]
            val opp = drawOpponent(data, pool, format, null, keepMine, rng) ?: return null
            val side = rng.nextInt(2)
            return QuickMatchSetup(sc, map, keepMine, opp, side, rng.nextLong())
        }
        val sc = Scenario.all[rng.nextInt(Scenario.all.size)]
        val tabs = tables(sc)
        val map = tabs[rng.nextInt(tabs.size)]
        val first = el[rng.nextInt(el.size)]
        val others = el.filter { it !== first }
        val f = factionOf(data, first)
        val pick = others.filter { factionOf(data, it) != f }.ifEmpty { others }
        val second = pick[rng.nextInt(pick.size)]
        val swap = rng.nextBoolean()
        val side = rng.nextInt(2)
        return QuickMatchSetup(sc, map, if (swap) second else first, if (swap) first else second, side, rng.nextLong())
    }
}
