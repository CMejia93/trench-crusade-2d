package tc.app

import tc.engine.roster.Format

/** APP-113: the opponent's name in the match setup when it is drawn at random at Start; never a saved warband's name (it is wrapped in invisible separators nobody types). */
internal const val RANDOM = "\u2063random\u2063"

/** APP-113: the edge you deploy on in the match setup: left, right, or rolled at Start. Stored as its index. */
internal enum class Edge { LEFT, RIGHT, RANDOM }

/**
 * APP-113 (`docs/plans/2026-12-18-app-110-menus-and-lobby.md`, step 1): the match setup as it is remembered across restarts. Plain values only
 * (ids and names), so a scenario, style or warband that no longer exists simply falls back when [toHolder] puts it back.
 */
internal data class SetupPick(
    val scenario: String, val mapId: String?, val ducats: Int, val style: String, val manual: Boolean, val edge: Int,
    val mine: String?, val theirs: String?, val theirFaction: String?, val two: Boolean = false,
) {
    /** The preference values, by key; null values are left out. */
    fun toPrefs(): Map<String, Any> = listOfNotNull(
        "setup.scenario" to scenario, mapId?.let { "setup.map" to it }, "setup.ducats" to ducats, "setup.style" to style, "setup.manual" to manual,
        "setup.edge" to edge, mine?.let { "setup.mine" to it }, theirs?.let { "setup.theirs" to it }, theirFaction?.let { "setup.theirFaction" to it }, "setup.two" to two,
    ).toMap()

    /** Puts the pick into the process's match setup ([Holder]); unknown ids keep what is there, an edge out of range is the left. */
    fun toHolder() {
        Holder.setupScenario = SCENARIOS.firstOrNull { it.id == scenario } ?: Holder.setupScenario
        Holder.setupMapId = mapId
        if (Format.byKey(ducats) != null) Holder.setupDucats = ducats
        Holder.setupStyle = STYLES.firstOrNull { it.name == style } ?: Holder.setupStyle
        Holder.setupManual = manual
        Holder.setupEdge = Edge.entries.getOrElse(edge) { Edge.LEFT }
        Holder.setupMine = mine; Holder.setupTheirs = theirs; Holder.setupTheirFaction = theirFaction
        Holder.setupTwo = two
    }

    companion object {
        /** The match setup kept in [Holder] now. */
        fun ofHolder() = SetupPick(
            Holder.setupScenario.id, Holder.setupMapId, Holder.setupDucats, Holder.setupStyle.name, Holder.setupManual, Holder.setupEdge.ordinal,
            Holder.setupMine, Holder.setupTheirs, Holder.setupTheirFaction, Holder.setupTwo,
        )

        /** Reads a pick back from the preferences ([all] as `SharedPreferences.getAll` gives it); null when none was stored. */
        fun fromPrefs(all: Map<String, *>): SetupPick? {
            val sc = all["setup.scenario"] as? String ?: return null
            return SetupPick(
                sc, all["setup.map"] as? String, all["setup.ducats"] as? Int ?: tc.engine.roster.Rosters.MIN_BUDGET, all["setup.style"] as? String ?: "",
                all["setup.manual"] as? Boolean ?: true, all["setup.edge"] as? Int ?: 0,
                all["setup.mine"] as? String, all["setup.theirs"] as? String, all["setup.theirFaction"] as? String, all["setup.two"] as? Boolean ?: false,
            )
        }

        val KEYS = listOf("setup.scenario", "setup.map", "setup.ducats", "setup.style", "setup.manual", "setup.edge", "setup.mine", "setup.theirs", "setup.theirFaction", "setup.two")
    }
}
