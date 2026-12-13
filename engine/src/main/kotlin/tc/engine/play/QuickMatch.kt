package tc.engine.play

import tc.engine.data.GameData
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import kotlin.random.Random

/** A rolled quick match (APP-14): everything a session needs but the AI style, which comes from the options. */
data class QuickMatchSetup(val scenario: Scenario, val map: MapLayout, val mine: Roster, val theirs: Roster, val humanSide: Int, val seed: Long) {
    /** The scenario played on [map]: the scenario itself when [map] is its own table. */
    val play: Scenario get() = if (map.id == scenario.mapId) scenario else scenario.withMap(map)
}

/**
 * Quick match (APP-14, `docs/plans/2026-12-12-quick-match.md`): the player picks only the game size; the scenario, a table built for it, both
 * warbands and the edges are rolled. Only warbands built for that size and legal at it count, one per distinct contents, and a size needs two.
 */
object QuickMatch {
    /** The warbands of [pool] built for [ducats] (`budget == ducats`) and legal at it (no ERROR from `Rosters.validate`), one per distinct models + variant (the first by pool order). */
    fun eligible(data: GameData, pool: List<Roster>, ducats: Int): List<Roster> {
        val seen = HashSet<Pair<Map<String, Int>, String?>>()
        return pool.filter { r ->
            r.budget == ducats && (r.models to r.variant) !in seen &&
                runCatching { Rosters.validate(data, r).none { it.severity == Severity.ERROR } }.getOrDefault(false) &&
                seen.add(r.models to r.variant)
        }
    }

    /** The sizes of `Rosters.BUDGETS` with at least two eligible warbands. */
    fun sizes(data: GameData, pool: List<Roster>): List<Int> = Rosters.BUDGETS.filter { eligible(data, pool, it).size >= 2 }

    /** The tables a quick match of [s] may use: its own, and the tables built for it whose terrain keeps clear of its objectives. */
    fun tables(s: Scenario): List<MapLayout> {
        val own = Maps.byId(s.mapId ?: "") ?: Maps.village
        return listOf(own) + Maps.madeFor(s.id).filter { it.id != own.id && s.misfit(it) == null }
    }

    private fun factionOf(data: GameData, r: Roster): String? = r.models.keys.firstOrNull()?.let { runCatching { data.model(it).faction }.getOrNull() }

    /**
     * Rolls a match at [ducats], or null when fewer than two warbands are eligible. Two different warbands, from two factions when the pool has
     * more than one (a mirror of one faction only when nothing else is eligible); which side gets which is a coin flip, so neither is favoured.
     */
    fun roll(data: GameData, pool: List<Roster>, ducats: Int, rng: Random): QuickMatchSetup? {
        val el = eligible(data, pool, ducats)
        if (el.size < 2) return null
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
