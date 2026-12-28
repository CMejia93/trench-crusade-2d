package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.platform.Math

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
    /** Scenario XII: ceil(ducats / 10) VP and 3 VP per Glory Point for every enemy model taken Out of Action ([GameState.takenVp], Rulebook p.98). */
    val vpPerTenDucatsTaken: Boolean = false,
    /** Elimination (SCENARIOS-19): the score is the value of the enemy models Out of Action ([GameState.worth]), with no other points. */
    val valueWins: Boolean = false,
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
    /** SCENARIOS-22: the rules only some scenarios have. */
    val rules: ScenarioRules = ScenarioRules(),
    /** SCENARIOS-28: how deep the right Deployment Zone is where the two differ (X, Rulebook p.94); [zoneDepth] is then the left one's. */
    val zoneRight: Int = zoneDepth,
) {
    fun board(): Board = boardFactory()

    /**
     * APP-177: the same scenario with its table built once, for games played one after another: where bases fit on it ([ClearanceMap]) is worked out only for the
     * first. What models saw is let go between games: the next game's stand elsewhere, and it would only pile up.
     */
    fun onOneTable(): Scenario {
        val b = board()
        return Scenario(id, name, turns, morale, objectives, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, valueWins, { b.sightCache.clear(); b }, mapId, pointObjectives, unscoredDeeds, zoneDepth, infiltratorsNormal, rules, zoneRight)
    }

    /** SCENARIOS-24: the same scenario with side [side] attacking and each side playing with its Force as it is: a campaign has settled both (Rulebook p.51, p.82). */
    fun attackedBy(side: Int) = if (!rules.force.roles && rules.force.halved != HalvedForce.BOTH) this else
        Scenario(id, name, turns, morale, objectives, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, valueWins, boardFactory, mapId, pointObjectives, unscoredDeeds, zoneDepth, infiltratorsNormal, rules.copy(force = rules.force.copy(attacker = side)), zoneRight)

    /** The same scenario played on another table of the collection. */
    fun withMap(l: MapLayout) = Scenario(id, name, turns, morale, if (objectives.isEmpty()) objectives else Maps.objectivesOf(l).ifEmpty { pointObjectives }, vpPerObjectiveEachTurn, deedVp, vpPerTenDucatsTaken, valueWins, { Maps.board(l) }, l.id, pointObjectives, unscoredDeeds, zoneDepth, infiltratorsNormal, rules, zoneRight)

    /**
     * Why this scenario cannot be played on `l`, or null when it can. The table is as big as the scenario says, with zones as deep (SCENARIOS-22), and has the
     * objective pieces it asks for; on a table with none, every objective (the 3x3 cells round its centre) needs plain flat ground, with no obstacle, water,
     * wire, rubble, wall or step on it.
     */
    fun misfit(l: MapLayout): String? {
        if (l.id in LEANING[id].orEmpty()) return Tr.t("scenario.table_leans")
        if (rules.size > 0 && (l.w != rules.size || l.h != rules.size || l.zone != zoneDepth || l.zoneRight != zoneRight)) return Tr.t("scenario.other_table_size", "size" to rules.size, "zone" to if (zoneRight == zoneDepth) "$zoneDepth" else "$zoneDepth/$zoneRight")
        rules.sections?.let { s -> if (l.digs || Maps.board(l).sectionAreas().size != s.count) return Tr.t("scenario.needs_trench_sections", "n" to s.count) }
        rules.bunkers?.let { r -> if (Maps.board(l).bunkerPieces.size != r.count) return Tr.t("scenario.needs_bunkers", "n" to r.count) }
        if (rules.relics.isNotEmpty()) relicMisfit(l, rules)?.let { return it }
        if (rules.crates != null) trainMisfit(Maps.board(l))?.let { return it }
        if (rules.dragon != null && Maps.board(l).ichorPits.isNotEmpty()) return Tr.t("scenario.pits_table")
        if (rules.pits != null) pitMisfit(Maps.board(l))?.let { return it }
        if (objectives.isEmpty()) return null
        val b = Maps.board(l)
        if (rules.exactObjectives && b.objectiveFeatures.size != objectives.size) return Tr.t("scenario.needs_objective_pieces", "n" to objectives.size)
        if (rules.pieceHeight > 0) {
            val tall = Maps.objectivesOf(l).associateWith { b.objectiveHeight(it) }
            val middle = tall.keys.minBy { Math.abs(2 * it.x + 1 - b.width) + Math.abs(2 * it.y + 1 - b.height) }
            if (tall.any { (o, h) -> h < rules.pieceHeight || (o != middle && h >= tall.getValue(middle)) }) return Tr.t("scenario.needs_tall_pieces", "h" to rules.pieceHeight)
        }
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
        /** SCENARIOS-31: good tables that one scenario leaves out, since one side wins it far too often there. Relic Hunt on the Crossroads: left by 19.3% of 1,200 games. */
        private val LEANING = mapOf("III" to setOf("crossroads"))

        // SCENARIOS-21: each scenario's own table is the place built for it (Elimination: the Town Square, I: the Crossroads, IX: the Canal Docks,
        // XII: the Factory; until its own is built, VII plays on the Train Station; III has the Pilgrims' Shrine, SCENARIOS-31); the others can still be picked. SCENARIOS-22: II and XI have the plain table that holds their mandatory pieces
        /**
         * Elimination (SCENARIOS-4): not a book scenario, the app's own game. No objectives, deeds or Victory Points: the side that takes more value
         * Out of Action wins (SCENARIOS-19, [valueWins]).
         */
        val SKIRMISH = Scenario(
            "skirmish", "Elimination", 5, true, valueWins = true,
            boardFactory = { Maps.board(Places.townSquare) }, mapId = Places.townSquare.id, rules = ScenarioRules(size = 0),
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

        /** SCENARIOS-22, Rulebook p.80. Four objectives, as the map shows, not the text's three (Christian, 2026-12-25); Victory or Death is campaign only. */
        val II = Scenario(
            "II", "II - Hunt for Heroes", 5, true,
            objectives = Maps.objectivesOf(Battlefields.commandPost),
            vpPerObjectiveEachTurn = 1,
            deedVp = mapOf("Death From Above" to 1, "High Risk, High Reward" to 1, "Kill their Leaders" to 1, "Linebreaker" to 1, "Sharpshooter" to 1),
            boardFactory = { Maps.board(Battlefields.commandPost) }, mapId = Battlefields.commandPost.id,
            rules = ScenarioRules(force = ForceRules(eliteFirst = true), exactObjectives = true, infiltratorGap = 8, nearVp = 1, secretPicks = SecretPicks.MARKS, markVp = 2, assetVp = 3),
        )

        /** SCENARIOS-23, Rulebook p.81. The Reliquaries stand where the map shows them, in inches from its top left corner; Victory or Death is campaign only. */
        val III = Scenario(
            "III", "III - Relic Hunt", 4, false,
            deedVp = mapOf("Blood Sacrifice" to 1, "Implacable Control" to 1, "Protect the Relic" to 1, "Relic Hunter" to 1, "Resist and Bite" to 1),
            boardFactory = { Maps.board(Battlefields.pilgrimShrine) }, mapId = Battlefields.pilgrimShrine.id, infiltratorsNormal = true,
            rules = ScenarioRules(
                deployCap = 6, bigBasesCountTwo = true, claimVp = 1, claimMax = 4, lastClaimVp = 2,
                relics = listOf(Relic(12, 6, 1), Relic(24, 30, 1), Relic(24, 6, 2), Relic(12, 30, 2), Relic(18, 15), Relic(18, 21)),
            ),
        )

        /** SCENARIOS-24, Rulebook p.82-83. Its table has the defender's three Trench sections and nothing else in the Deployment Zones; Victory or Death is campaign only. */
        val IV = Scenario(
            "IV", "IV - Trench Warfare", 5, true,
            deedVp = mapOf("Good Hunting" to 1, "Headshot" to 1, "Hold Your Ground" to 1, "Into the Trenches!" to 1, "Survive to Tell the Tale" to 1),
            boardFactory = { Maps.board(Maps.trenchLine) }, mapId = Maps.trenchLine.id,
            rules = ScenarioRules(
                force = ForceRules(roles = true, halved = HalvedForce.DEFENDER), attackerLeft = true, sections = SectionRules(), mines = MineRules(), endRoll = 3, attackerNear = 12,
            ),
        )

        /** SCENARIOS-25, Rulebook p.84-85: a 48" square with 6" zones (Christian, 2026-12-26). Victory or Death is campaign only. */
        val V = Scenario(
            "V", "V - Armoured Train", 5, true,
            boardFactory = { Maps.board(Maps.armouredTrain) }, mapId = Maps.armouredTrain.id, zoneDepth = Maps.armouredTrain.zone, infiltratorsNormal = true,
            deedVp = mapOf("King of the Hill" to 1, "Meat-Grinder" to 1, "No Stone Left Unturned" to 1, "Over the Enemy Line" to 1, "Supply Run" to 1),
            rules = ScenarioRules(size = Maps.armouredTrain.w, crates = CrateRules()),
        )

        /** SCENARIOS-26, Rulebook p.86-88: a 40" table with 28" between the zones, and no objectives. Victory or Death is campaign only. */
        val VI = Scenario(
            "VI", "VI - Dragon Hunt", 4, true,
            deedVp = mapOf("Dragon Slayer" to 1, "Fire with Fire" to 1, "Off My Back" to 1, "Skewed Priorities" to 1, "The Other Dragon" to 1),
            boardFactory = { Maps.board(Maps.scorchedFields) }, mapId = Maps.scorchedFields.id,
            rules = ScenarioRules(size = Maps.scorchedFields.w, endRoll = 3, dragon = DragonRules()),
        )

        /** SCENARIOS-23, Rulebook p.89-90. Victory or Death is campaign only. */
        val VII = Scenario(
            "VII", "VII - Supply Raid", 4, true,
            deedVp = mapOf("Daring Raid" to 1, "Hold Your Ground" to 1, "Rampage" to 1, "Save the Supplies!" to 1, "Stop Them!" to 1),
            boardFactory = { Maps.board(Places.trainStation) }, mapId = Places.trainStation.id,
            rules = ScenarioRules(force = ForceRules(roles = true), deployCap = 6, attackerCapD3 = true, caches = 6, cacheVp = 1, cacheKeptVp = 2, outVp = 1),
        )

        /** SCENARIOS-27, Rulebook p.91-92: a 40" table, as the map shows it (28" between the zones), with the three Ichor Pits on it. Victory or Death is campaign only. */
        val VIII = Scenario(
            "VIII", "VIII - From Below", 5, true,
            deedVp = mapOf("For Science" to 1, "Ichor Frenzy" to 1, "Sadistic Wretch" to 1, "Splash Back" to 1, "Vial Thief" to 1),
            boardFactory = { Maps.board(Maps.weepingQuarry) }, mapId = Maps.weepingQuarry.id,
            rules = ScenarioRules(force = ForceRules(halved = HalvedForce.BOTH), size = Maps.weepingQuarry.w, pits = PitRules()),
        )

        val IX = Scenario(
            "IX", "IX - Fields of Glory", 4, true,
            // Rulebook p.93: 1 VP each, +1 for Elite Hunter, Personal Revenge and Risk It All, +2 for Trench Raider; Victory or Death is campaign only
            deedVp = mapOf("Death From Above" to 1, "Elite Hunter" to 2, "No Escape" to 1, "Personal Revenge" to 2, "Reaper" to 1, "Risk It All" to 2, "The Real Killer" to 1, "Trench Raider" to 3),
            boardFactory = { Maps.board(Places.canalDocks) }, mapId = Places.canalDocks.id,
        )

        /** SCENARIOS-28, Rulebook p.94-95: the one scenario that keeps the book's zone depths (Christian, 2026-12-26). Victory or Death is campaign only. */
        val X = Scenario(
            "X", "X - Don't Breathe", 5, true,
            deedVp = mapOf("Burning Sight" to 1, "Combustive" to 1, "Deep Breaths" to 1, "Iron Lungs" to 1, "Poisonous Rage" to 1),
            boardFactory = { Maps.board(Maps.gasLine) }, mapId = Maps.gasLine.id, zoneDepth = Maps.gasLine.zone, zoneRight = Maps.gasLine.zoneRight,
            rules = ScenarioRules(force = ForceRules(roles = true), size = Maps.gasLine.w, deployCap = 6, attackerCapD3 = true, attackerLeft = true, sections = SectionRules(count = 6),
                mines = MineRules(live = 8, depth = 20, gas = true, inZone = 4), endRoll = 3, bunkers = BunkerRules()),
        )

        /** SCENARIOS-22, Rulebook p.96-97. Its table has the five pieces its rules ask for; Victory or Death is campaign only. */
        val XI = Scenario(
            "XI", "XI - The High Ground", 5, true,
            objectives = Maps.objectivesOf(Battlefields.brokenFort),
            vpPerObjectiveEachTurn = 2,
            deedVp = mapOf("Back to the Mud" to 1, "Castle Raider" to 1, "Death From Above" to 1, "Down with You" to 1, "King of the Hill" to 1),
            boardFactory = { Maps.board(Battlefields.brokenFort) }, mapId = Battlefields.brokenFort.id,
            rules = ScenarioRules(exactObjectives = true, pieceHeight = 5, infiltratorGap = 3, diveVp = 1, controlByHeight = true, openSides = true, secretPicks = SecretPicks.PRIORITY, priorityVp = 3),
        )

        val XII = Scenario("XII", "XII - Great War", 5, false, vpPerTenDucatsTaken = true, boardFactory = { Maps.board(Places.factory) }, mapId = Places.factory.id)

        /** In the book's order, after the app's own. */
        val all = listOf(SKIRMISH, I, II, III, IV, V, VI, VII, VIII, IX, X, XI, XII)
        fun byId(s: String) = all.firstOrNull { it.id.equals(s, true) || it.name.equals(s, true) } ?: error("unknown scenario '$s' (use ${all.joinToString { it.id }})")
    }
}
