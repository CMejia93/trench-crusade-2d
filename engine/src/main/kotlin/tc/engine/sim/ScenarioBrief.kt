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
        if (s.vpPerTenDucatsTaken) add(Tr.t("scenario.brief.vpPerTen"))
        if (s.deedVp.isNotEmpty()) add(Tr.t("scenario.brief.deeds", "list" to s.deedVp.entries.joinToString(", ") { (d, vp) -> Tr.t("scenario.brief.deed", "name" to Names.shown(d), "vp" to vp) }))
        if (s.id == Scenario.SKIRMISH.id) add(Tr.t("scenario.brief.houseDeeds"))
    }

    /** One Glorious Deed as the deeds table shows it. `scored = false`: the book has it, the app cannot score it (shown greyed, worth nothing here). */
    data class DeedRow(val name: String, val how: String, val vp: Int, val source: String, val scored: Boolean)

    /** Where each deed is printed: the book scenario (its numeral) and the Rulebook V1.1 PDF page; warband deeds by their book and page. */
    private val origin = mapOf(
        "Bloodletting" to ("I" to 79), "Hold Your Ground" to ("I" to 79), "Lord of War" to ("I" to 79), "Resist and Bite" to ("I" to 79), "Suicidal Bravery" to ("I" to 79),
        "Sharpshooter" to ("II" to 80), "The Other Dragon" to ("VI" to 88),
        "Death From Above" to ("IX" to 93), "Elite Hunter" to ("IX" to 93), "No Escape" to ("IX" to 93), "Personal Revenge" to ("IX" to 93),
        "Reaper" to ("IX" to 93), "Risk It All" to ("IX" to 93), "The Real Killer" to ("IX" to 93), "Trench Raider" to ("IX" to 93),
    )

    /** Glorious Deeds that a warband's own rules add (Petty Noble, Envy: Court p.28), worth 1 VP in a scenario that has deeds. */
    val warbandDeedVp = mapOf("Petty Noble" to 1)

    /** APP-126: the VP a completed deed is worth in `s`: its own, or a warband deed's ([warbandDeedVp]); 0 for a name that scores nothing. */
    fun vpOf(s: Scenario, deed: String): Int = s.deedVp[deed] ?: warbandDeedVp[deed] ?: 0

    /** The catalog slug of a deed name: "Hold Your Ground" -> "hold-your-ground". */
    fun slug(name: String) = name.lowercase().replace(' ', '-')

    /**
     * The rows of the deeds table for `s`, in the book's order (Elimination: the order of its plan), then the book deeds it cannot score, then the
     * warband deeds in `extra` (names from [warbandDeedVp]). Empty for a scenario without deeds (XII, Rulebook p.98): show [noDeedsLine] instead.
     */
    fun deeds(s: Scenario, extra: Collection<String> = emptyList()): List<DeedRow> {
        if (s.deedVp.isEmpty()) return emptyList()
        val own = s.id != Scenario.SKIRMISH.id
        fun source(name: String): String {
            val (sc, page) = origin[name] ?: return Tr.t("deed.source.court")
            return if (own) Tr.t("deed.source.page", "page" to page) else Tr.t("deed.source.from", "scenario" to sc, "page" to page)
        }
        fun row(name: String, vp: Int, scored: Boolean) = DeedRow(name, Tr.t("deed.${slug(name)}.how", "model" to Names.modelNamed("Hell Knight")), vp, source(name), scored)
        return s.deedVp.map { (d, vp) -> row(d, vp, true) } + s.unscoredDeeds.map { row(it, 0, false) } +
            extra.filter { it in warbandDeedVp && it !in s.deedVp }.distinct().map { row(it, warbandDeedVp.getValue(it), true) }
    }

    /** The warband deeds side `side` of `g` can complete: Petty Noble with 2 or more Hell Knights (Court p.28). */
    fun warbandDeeds(g: GameState, side: Int): List<String> =
        if (g.models.count { it.side == side && "petty-noble" in it.def.abilities } >= 2) listOf("Petty Noble") else emptyList()

    /** The line shown instead of a table when `s` has no Glorious Deeds (XII Great War, Rulebook p.98), or null when it has some. */
    fun noDeedsLine(s: Scenario): String? = if (s.deedVp.isEmpty()) Tr.t("deed.none") else null
}
