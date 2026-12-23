package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind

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
    /** Glorious Deeds that can score, with the VP each is worth at the end of the game, in the order the book (or [ScenarioBrief]) lists them. */
    val deedVp: Map<String, Int> = emptyMap(),
    /** Scenario XII and Elimination: ceil(cost / 10) VP for every enemy model taken Out of Action. */
    val vpPerTenDucatsTaken: Boolean = false,
    val boardFactory: () -> Board = { Board.skirmish() },
    /** The id of the [MapLayout] the table is built from, if it comes from one. */
    val mapId: String? = null,
    /** Where the objectives go on a table that has no objective pieces of its own (the tables of the first generation): bare points. */
    val pointObjectives: List<Pos> = objectives,
    /** The book's deeds of this scenario that the app cannot score (none now: Suicidal Bravery is scored since SIM-37): listed in the deeds table, greyed, never scored. */
    val unscoredDeeds: List<String> = emptyList(),
    /** SCENARIOS-5: how deep each Deployment Zone is, in inches (Rulebook p.79, p.93, p.98: 6" on a 36" square table; P1 of the plan). */
    val zoneDepth: Int = Maps.ZONE,
    /** Rulebook p.77: "Infiltrators must deploy normally": an INFILTRATOR deploys in or up to 6" outside its side's Deployment Zone (Scenario I, p.79). */
    val infiltratorsNormal: Boolean = false,
) {
    fun board(): Board = boardFactory()

    /**
     * APP-177: the same scenario with its table built once, for games played one after another: where bases fit on it ([ClearanceMap]) is worked out only for the
     * first. What models saw is let go between games: the next game's stand elsewhere, and it would only pile up.
     */
    fun onOneTable(): Scenario {
        val b = board()
        return Scenario(id, name, turns, morale, objectives, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, { b.sightCache.clear(); b }, mapId, pointObjectives, unscoredDeeds, zoneDepth, infiltratorsNormal)
    }

    /** The same scenario played on another table of the collection. */
    fun withMap(l: MapLayout) = Scenario(id, name, turns, morale, if (objectives.isEmpty()) objectives else Maps.objectivesOf(l).ifEmpty { pointObjectives }, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, { Maps.board(l) }, l.id, pointObjectives, unscoredDeeds, zoneDepth, infiltratorsNormal)

    /**
     * Why this scenario cannot be played on `l`, or null when it can: every objective (the 3x3 cells round its centre) needs plain flat ground,
     * with no obstacle, water, wire, rubble, wall or step on it.
     */
    fun misfit(l: MapLayout): String? {
        if (objectives.isEmpty()) return null
        val b = Maps.board(l)
        // a table with objective pieces carries its own objectives: it fits when it has as many as the scenario needs
        if (b.objectiveFeatures.isNotEmpty()) return if (b.objectiveFeatures.size >= objectives.size) null else Tr.t("scenario.the_table_has_fewer_objective")
        for (o in Maps.objectivesOf(l).ifEmpty { pointObjectives }) for (dx in -1..1) for (dy in -1..1) {
            val c = Pos(o.x + dx, o.y + dy)
            if (!b.inBounds(c)) return Tr.t("scenario.the_objectives_do_not_fit")
            if (b.at(c) != Terrain.OPEN || b.heightAt(c) != 0) return Tr.t("scenario.terrain_lies_on_an_objective")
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
        return if (b.raidSections(enemyLeft = true).isEmpty() || b.raidSections(enemyLeft = false).isEmpty()) Tr.t("scenario.no_trench_section") else null
    }

    companion object {
        // SCENARIOS-7 P3: each scenario's own table is one of the new tables (Elimination: Shattered Abbey, I: Gallows Redoubt, IX: Forward Saps,
        // XII: Barracks Row); the others can still be picked
        /**
         * Elimination (SCENARIOS-4): not a book scenario, the app's own game. Kill points as in XII (ceil(cost / 10) VP per enemy taken Out of Action)
         * and eight book deeds that need no markers, each worth a house value of 5 VP (the book's 1 VP would vanish against 30 to 80 kill points).
         */
        val SKIRMISH = Scenario(
            "skirmish", "Elimination", 5, true,
            deedVp = mapOf("Bloodletting" to 5, "Hold Your Ground" to 5, "Lord of War" to 5, "Resist and Bite" to 5, "Reaper" to 5, "Elite Hunter" to 5, "Sharpshooter" to 5, "The Other Dragon" to 5),
            vpPerTenDucatsTaken = true,
            boardFactory = { Maps.board(Maps.shatteredAbbey) }, mapId = Maps.shatteredAbbey.id,
        )

        val I = Scenario(
            "I", "I - Claim No Man's Land", 4, true,
            objectives = Maps.objectivesOf(Maps.defaultNoMansLand),
            vpPerObjectiveEachTurn = 2,
            // Rulebook p.79, 1 VP each; Victory or Death is campaign only
            deedVp = mapOf("Bloodletting" to 1, "Hold Your Ground" to 1, "Lord of War" to 1, "Resist and Bite" to 1, "Suicidal Bravery" to 1),
            boardFactory = { Maps.board(Maps.defaultNoMansLand) }, mapId = Maps.defaultNoMansLand.id, pointObjectives = Maps.noMansLandObjectives,
            infiltratorsNormal = true,
        )

        val IX = Scenario(
            "IX", "IX - Fields of Glory", 4, true,
            // Rulebook p.93: 1 VP each, +1 for Elite Hunter, Personal Revenge and Risk It All, +2 for Trench Raider; Victory or Death is campaign only
            deedVp = mapOf("Death From Above" to 1, "Elite Hunter" to 2, "No Escape" to 1, "Personal Revenge" to 2, "Reaper" to 1, "Risk It All" to 2, "The Real Killer" to 1, "Trench Raider" to 3),
            boardFactory = { Maps.board(Maps.forwardSaps) }, mapId = Maps.forwardSaps.id,
        )

        val XII = Scenario("XII", "XII - Great War", 5, false, vpPerTenDucatsTaken = true, boardFactory = { Maps.board(Maps.barracksRow) }, mapId = Maps.barracksRow.id)

        val all = listOf(SKIRMISH, I, IX, XII)
        fun byId(s: String) = all.firstOrNull { it.id.equals(s, true) || it.name.equals(s, true) } ?: error("unknown scenario '$s' (use ${all.joinToString { it.id }})")
    }
}
