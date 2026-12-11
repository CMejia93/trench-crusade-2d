package tc.engine.sim

/**
 * Scenario rules from the Trench Crusade rulebook (v1.1 overrides). A scenario decides game length, whether
 * Morale Checks exist, how Victory Points are earned and which objectives sit on the board.
 */
class Scenario(
    val id: String,
    val name: String,
    val turns: Int,
    /** Morale Checks and fleeing exist. Scenario XII removes them. */
    val morale: Boolean,
    /** Objective markers. On a table with objective pieces the whole piece the marker stands on is the objective area; on a table with bare points, the 3x3 cells round the marker. */
    val objectives: List<Pos> = emptyList(),
    /** VP per controlled objective, scored at the end of every Turn. */
    val vpPerObjectiveEachTurn: Int = 0,
    /** Glorious Deeds that can score, with the VP each is worth at the end of the game. */
    val deedVp: Map<String, Int> = emptyMap(),
    /** Scenario XII: ceil(cost / 10) VP for every enemy model taken Out of Action. */
    val vpPerTenDucatsTaken: Boolean = false,
    /** False for the plain prototype skirmish, which uses the old "ducats taken" tiebreak. */
    val usesVp: Boolean = true,
    val boardFactory: () -> Board = { Board.skirmish() },
    /** The id of the [MapLayout] the table is built from, if it comes from one. */
    val mapId: String? = null,
    /** Where the objectives go on a table that has no objective pieces of its own (the tables of the first generation): bare points. */
    val pointObjectives: List<Pos> = objectives,
) {
    fun board(): Board = boardFactory()

    /** The same scenario played on another table of the collection. */
    fun withMap(l: MapLayout) = Scenario(id, name, turns, morale, if (objectives.isEmpty()) objectives else Maps.objectivesOf(l).ifEmpty { pointObjectives }, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, usesVp, { Maps.board(l) }, l.id, pointObjectives)

    /**
     * Why this scenario cannot be played on `l`, or null when it can: every objective (the 3x3 cells round its centre) needs plain flat ground,
     * with no obstacle, water, wire, rubble, wall or step on it.
     */
    fun misfit(l: MapLayout): String? {
        if (objectives.isEmpty()) return null
        val b = Maps.board(l)
        // a table with objective pieces carries its own objectives: it fits when it has as many as the scenario needs
        if (b.objectiveFeatures.isNotEmpty()) return if (b.objectiveFeatures.size >= objectives.size) null else "the table has fewer objective pieces than the scenario needs"
        for (o in Maps.objectivesOf(l).ifEmpty { pointObjectives }) for (dx in -1..1) for (dy in -1..1) {
            val c = Pos(o.x + dx, o.y + dy)
            if (!b.inBounds(c)) return "the objectives do not fit on this table"
            if (b.at(c) != Terrain.OPEN || b.heightAt(c) != 0) return "terrain lies on an objective"
        }
        return null
    }

    /**
     * A caution about playing this scenario on `l` that does not stop it (null when there is none): Fields of Glory on a table with no trench
     * section inside the raiding reach of both deployment edges cannot score the Trench Raider deed.
     */
    fun advice(l: MapLayout): String? {
        if ("Trench Raider" !in deedVp) return null
        val b = Maps.board(l)
        val left = b.trenchSections.count { sec -> sec.size >= 6 && sec.all { it.x - 2 <= 8 } }
        val right = b.trenchSections.count { sec -> sec.size >= 6 && sec.all { (b.width - 3) - it.x <= 8 } }
        return if (left == 0 || right == 0) "no trench section of 6\" or more lies within 8\" of a deployment zone, so the Trench Raider deed cannot be scored here" else null
    }

    companion object {
        val SKIRMISH = Scenario("skirmish", "Skirmish (ducats taken)", 5, true, usesVp = false, boardFactory = { Maps.board(Maps.village) }, mapId = Maps.village.id)

        val I = Scenario(
            "I", "I - Claim No Man's Land", 4, true,
            objectives = Maps.objectivesOf(Maps.defaultNoMansLand),
            vpPerObjectiveEachTurn = 2,
            deedVp = mapOf("Bloodletting" to 1, "Hold Your Ground" to 1, "Lord of War" to 1, "Resist and Bite" to 1, "Sniper" to 1),
            boardFactory = { Maps.board(Maps.defaultNoMansLand) }, mapId = Maps.defaultNoMansLand.id, pointObjectives = Maps.noMansLandObjectives,
        )

        val IX = Scenario(
            "IX", "IX - Fields of Glory", 4, true,
            deedVp = mapOf("Elite Hunter" to 2, "Reaper" to 1, "No Escape" to 1, "Personal Revenge" to 2, "Risk It All" to 2, "Death From Above" to 1, "Trench Raider" to 3),
            boardFactory = { Maps.board(Maps.trenchLine) }, mapId = Maps.trenchLine.id,
        )

        val XII = Scenario("XII", "XII - Great War", 5, false, vpPerTenDucatsTaken = true, boardFactory = { Maps.board(Maps.highlands) }, mapId = Maps.highlands.id)

        val all = listOf(SKIRMISH, I, IX, XII)
        fun byId(s: String) = all.firstOrNull { it.id.equals(s, true) } ?: error("unknown scenario '$s' (use ${all.joinToString { it.id }})")
    }
}
