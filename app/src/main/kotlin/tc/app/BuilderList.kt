package tc.app

import tc.engine.roster.Roster

/** APP-115: how the Builder home orders its saved warbands. */
internal enum class WbSort { FACTION, NAME, COST }

/** One block of the Builder home: a faction's warbands under its header ([faction] is null when the list is not grouped, or the faction is unknown). */
internal class WbGroup(val faction: String?, val items: List<Roster>)

/**
 * APP-115: the saved warbands as the Builder home shows them. FACTION groups by faction (the headers in the order of [factionName], the unknown
 * faction last), NAME and COST give one ungrouped block (NAME A to Z, COST cheapest first); inside a block warbands go by name, ties of cost too.
 * Pure: the faction and cost of a warband come in as functions.
 */
internal fun groupWarbands(
    saved: List<Roster>, sort: WbSort, factionOf: (Roster) -> String?, costOf: (Roster) -> Int, factionName: (String) -> String = { it },
): List<WbGroup> {
    val byName = compareBy<Roster, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    return when (sort) {
        WbSort.NAME -> listOf(WbGroup(null, saved.sortedWith(byName)))
        WbSort.COST -> listOf(WbGroup(null, saved.sortedWith(compareBy<Roster> { costOf(it) }.then(byName))))
        WbSort.FACTION -> {
            val groups = saved.groupBy { factionOf(it) }
            groups.keys.sortedWith(compareBy<String?> { it == null }.thenBy(String.CASE_INSENSITIVE_ORDER) { it?.let(factionName) ?: "" })
                .map { f -> WbGroup(f, groups.getValue(f).sortedWith(byName)) }
        }
    }
}

/** APP-115: the home's cards in rows of [columns] (one on a phone held upright, two on a wide screen). */
internal fun <T> rowsOf(items: List<T>, columns: Int): List<List<T>> = items.chunked(columns.coerceAtLeast(1))
