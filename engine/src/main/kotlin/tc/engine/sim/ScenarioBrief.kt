package tc.engine.sim

import tc.engine.i18n.Names
import tc.engine.i18n.Tr

/**
 * APP-113 (`docs/plans/2026-12-18-app-110-menus-and-lobby.md`): what a scenario plays like, in a few short lines for the match setup. Built only from
 * the [Scenario]'s own fields (what the engine plays), never quoted from the book: length, Morale, objectives, Glorious Deeds, VP for enemies taken
 * Out of Action. A deed's key in the game stays English ([Scenario.deedVp], the protocol); only the text shown goes through [Names.shown] (APP-173).
 *
 * SCENARIOS-4 (`docs/plans/2026-12-18-scenarios-4-glorious-deeds-for-every-scenario.md`): [deeds] gives one row per Glorious Deed (how to complete
 * it in the app's own words, its VP and the book page it comes from), for the app's deeds table (APP-126) and the terminal game.
 */
object ScenarioBrief {
    fun lines(s: Scenario): List<String> = buildList {
        add(Tr.t("scenario.brief.turns", "n" to s.turns))
        add(Tr.t(if (s.morale) "scenario.brief.morale" else "scenario.brief.noMorale"))
        if (s.objectives.isNotEmpty() && s.vpPerObjectiveEachTurn > 0) add(Tr.t("scenario.brief.objectives", "n" to s.objectives.size, "vp" to s.vpPerObjectiveEachTurn))
        val r = s.rules
        if (r.relics.isNotEmpty()) {
            add(Tr.t("scenario.brief.relics", "n" to r.relics.size, "vp" to r.claimVp, "max" to r.claimMax, "last" to r.lastClaimVp))
            add(Tr.t("scenario.brief.relics_leave", "a" to numbers(r, 1), "b" to numbers(r, 2)))
        }
        if (r.force.roles) add(Tr.t("scenario.brief.roles"))
        if (r.force.halved != HalvedForce.NONE) add(Tr.t(when (r.force.halved) { HalvedForce.DEFENDER -> "scenario.brief.halved_defender"; HalvedForce.BOTH -> "scenario.brief.halved_both"; else -> "scenario.brief.halved_attacker" }))
        r.mines?.let {
            add(if (it.gas) Tr.t("scenario.brief.gas_mines", "n" to it.markers, "live" to it.live, "reach" to it.reach, "zone" to it.inZone) else Tr.t("scenario.brief.mines", "n" to it.markers, "live" to it.live, "reach" to it.reach))
            if (it.gas) { add(Tr.t("scenario.brief.clouds", "n" to GAS_REACH)); add(Tr.t("scenario.brief.clouds_explode", "n" to GAS_BURST)) }
        }
        r.sections?.let { add(Tr.t("scenario.brief.sections_a", "n" to it.count, "vp" to it.takenVp, "alone" to it.clearedVp)); add(Tr.t("scenario.brief.sections_d", "vp" to it.heldVp, "alone" to it.aloneVp)) }
        r.dragon?.let {
            add(Tr.t("scenario.brief.dragon"))
            add(Tr.t("scenario.brief.dragon_vp", "mark" to it.markerVp, "slain" to it.slainVp))
            add(Tr.t("scenario.brief.kill_vp", "vp" to it.killVp, "max" to it.killMax))
        }
        if (r.endRoll > 0) add(Tr.t(if (r.force.roles) "scenario.brief.end_roll" else "scenario.brief.end_roll_initiative", "n" to s.turns, "on" to r.endRoll))
        if (r.attackerNear > 0) add(Tr.t("scenario.brief.attacker_near", "n" to r.attackerNear))
        if (r.caches > 0) { add(Tr.t("scenario.brief.caches", "n" to r.caches)); add(Tr.t("scenario.brief.caches_vp", "a" to r.cacheVp, "d" to r.cacheKeptVp)) }
        r.crates?.let {
            add(Tr.t("scenario.brief.crates")); add(Tr.t("scenario.brief.crates_carry")); add(Tr.t("scenario.brief.crates_gun"))
            add(Tr.t("scenario.brief.crates_vp", "drawn" to it.drawnVp, "destroyed" to it.destroyedVp, "escaped" to it.escapedVp))
        }
        r.pits?.let {
            add(Tr.t("scenario.brief.pits", "n" to it.samples)); add(Tr.t("scenario.brief.pits_volatile")); add(Tr.t("scenario.brief.samples"))
            add(Tr.t("scenario.brief.samples_vp", "vp" to it.vp)); add(Tr.t("scenario.brief.infiltrators_pits", "n" to it.infiltratorGap))
        }
        r.bunkers?.let {
            add(Tr.t("scenario.brief.bunkers", "n" to it.count, "reach" to GAS_BURST)); add(Tr.t("scenario.brief.bunkers_vp", "vp" to it.destroyedVp, "held" to it.heldVp))
            add(Tr.t("scenario.brief.infiltrators_bunkers", "n" to it.infiltratorGap))
        }
        if (r.outVp > 0) add(Tr.t("scenario.brief.out", "vp" to r.outVp))
        if (r.deployCap > 0) add(Tr.t(if (r.attackerCapD3) "scenario.brief.cap_roles" else if (r.bigBasesCountTwo) "scenario.brief.cap_big" else "scenario.brief.cap", "n" to r.deployCap))
        if (r.nearVp > 0) add(Tr.t("scenario.brief.near", "vp" to r.nearVp))
        if (r.controlByHeight) add(Tr.t("scenario.brief.height"))
        if (r.openSides) add(Tr.t("scenario.brief.openSides"))
        if (r.diveVp > 0) add(Tr.t("scenario.brief.dive", "vp" to r.diveVp))
        if (r.secretPicks == SecretPicks.MARKS) add(Tr.t("scenario.brief.marks", "mark" to r.markVp, "asset" to r.assetVp))
        if (r.secretPicks == SecretPicks.PRIORITY) add(Tr.t("scenario.brief.priority", "vp" to r.priorityVp))
        if (r.infiltratorGap > 0) add(Tr.t("scenario.brief.infiltrators", "n" to r.infiltratorGap))
        if (s.vpPerTenDucatsTaken) add(Tr.t("scenario.brief.vpPerTen"))
        if (s.deedVp.isNotEmpty()) add(Tr.t("scenario.brief.deeds", "list" to s.deedVp.entries.joinToString(", ") { (d, vp) -> Tr.t("scenario.brief.deed", "name" to Names.shown(d), "vp" to vp) }))
        if (s.valueWins) add(Tr.t("scenario.brief.value", "n" to GLORY_VALUE))
    }

    /** The numbers of the Reliquaries removed at the end of Turn [turn]. */
    private fun numbers(r: ScenarioRules, turn: Int) = r.relics.indices.filter { r.relics[it].lasts == turn }.joinToString(", ") { "${it + 1}" }

    /** One Glorious Deed as the deeds table shows it. `scored = false`: the book has it, the app cannot score it (shown greyed, worth nothing here). */
    data class DeedRow(val name: String, val how: String, val vp: Int, val source: String, val scored: Boolean)

    /** Where each deed is printed: the Rulebook V1.1 PDF page; warband deeds by their book and page. */
    private val origin = mapOf(
        "Bloodletting" to 79, "Hold Your Ground" to 79, "Lord of War" to 79, "Resist and Bite" to 79, "Suicidal Bravery" to 79,
        "High Risk, High Reward" to 80, "Kill their Leaders" to 80, "Linebreaker" to 80, "Sharpshooter" to 80,
        "Dragon Slayer" to 88, "Fire with Fire" to 88, "Off My Back" to 88, "Skewed Priorities" to 88, "The Other Dragon" to 88,
        "Blood Sacrifice" to 81, "Implacable Control" to 81, "Protect the Relic" to 81, "Relic Hunter" to 81,
        "Good Hunting" to 83, "Headshot" to 83, "Into the Trenches!" to 83, "Survive to Tell the Tale" to 83,
        "Daring Raid" to 90, "Rampage" to 90, "Save the Supplies!" to 90, "Stop Them!" to 90,
        "Death From Above" to 93, "Elite Hunter" to 93, "No Escape" to 93, "Personal Revenge" to 93,
        "Reaper" to 93, "Risk It All" to 93, "The Real Killer" to 93, "Trench Raider" to 93,
        "Meat-Grinder" to 85, "No Stone Left Unturned" to 85, "Over the Enemy Line" to 85, "Supply Run" to 85,
        "For Science" to 91, "Ichor Frenzy" to 91, "Sadistic Wretch" to 91, "Splash Back" to 92, "Vial Thief" to 92,
        "Burning Sight" to 95, "Combustive" to 95, "Deep Breaths" to 95, "Iron Lungs" to 95, "Poisonous Rage" to 95,
        "Back to the Mud" to 97, "Castle Raider" to 97, "Down with You" to 97, "King of the Hill" to 97,
    )
    /** Death From Above is printed in II, IX and XI: the table names the page of the scenario played. */
    private val diveDeedPage = mapOf("II" to 80, "XI" to 97)
    /** SCENARIOS-25: V has a King of the Hill of its own (p.85), beside XI's: the same name, another page and another text. */
    private fun trainHill(s: Scenario, name: String) = name == "King of the Hill" && s.rules.crates != null

    /** Deeds that a match saved before SCENARIOS-19 still scores (its Elimination had them): they keep their Spanish names. */
    val savedMatchDeeds = listOf("Sharpshooter", "The Other Dragon")

    /** Glorious Deeds that a warband's own rules add (Petty Noble, Envy: Court p.28; Gather Knowledge, Combat Biologist: Mercenaries p.9), worth 1 VP in a scenario that has deeds. */
    val warbandDeedVp = mapOf("Petty Noble" to 1, "Gather Knowledge" to 1)

    /** APP-126: the VP a completed deed is worth in `s`: its own, or a warband deed's ([warbandDeedVp]); 0 for a name that scores nothing. */
    fun vpOf(s: Scenario, deed: String): Int = s.deedVp[deed] ?: warbandDeedVp[deed] ?: 0

    /** The catalog slug of a deed name: "Hold Your Ground" -> "hold-your-ground". */
    fun slug(name: String) = name.lowercase().replace(",", "").replace("!", "").replace(' ', '-')

    /**
     * The rows of the deeds table for `s`, in the book's order, then the book deeds it cannot score, then the
     * warband deeds in `extra` (names from [warbandDeedVp]). Empty for a scenario without deeds (XII, Rulebook p.98, and Elimination): show [noDeedsLine] instead.
     */
    fun deeds(s: Scenario, extra: Collection<String> = emptyList()): List<DeedRow> {
        if (s.deedVp.isEmpty()) return emptyList()
        fun source(name: String): String {
            val page = (if (trainHill(s, name)) 85 else null) ?: (if (name == "Death From Above") diveDeedPage[s.id] else null) ?: origin[name] ?: return Tr.t(if (name == "Gather Knowledge") "deed.source.biologist" else "deed.source.court")
            return Tr.t("deed.source.page", "page" to page)
        }
        fun row(name: String, vp: Int, scored: Boolean) = DeedRow(name, Tr.t("deed.${slug(name)}${if (trainHill(s, name)) "-v" else ""}.how", "model" to Names.modelNamed("Hell Knight")), vp, source(name), scored)
        return s.deedVp.map { (d, vp) -> row(d, vp, true) } + s.unscoredDeeds.map { row(it, 0, false) } +
            extra.filter { it in warbandDeedVp && it !in s.deedVp }.distinct().map { row(it, warbandDeedVp.getValue(it), true) }
    }

    /** The warband deeds side `side` of `g` can complete: Petty Noble with 2 or more Hell Knights (Court p.28), Gather Knowledge with a Combat Biologist (Mercenaries p.9). */
    fun warbandDeeds(g: GameState, side: Int): List<String> =
        listOfNotNull("Petty Noble".takeIf { g.models.count { it.side == side && "petty-noble" in it.def.abilities } >= 2 },
            "Gather Knowledge".takeIf { g.models.any { it.side == side && "battlefield-vivisection" in it.def.abilities } })

    /** The line shown instead of a table when `s` has no Glorious Deeds (XII Great War, Rulebook p.98), or null when it has some. */
    fun noDeedsLine(s: Scenario): String? = if (s.deedVp.isEmpty()) Tr.t(if (s.valueWins) "deed.noneValue" else "deed.none") else null
}
