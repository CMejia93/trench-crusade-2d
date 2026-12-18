package tc.engine.sim

import tc.engine.i18n.Tr

/**
 * APP-113 (`docs/plans/2026-12-18-app-110-menus-and-lobby.md`): what a scenario plays like, in a few short lines for the match setup. Built only from
 * the [Scenario]'s own fields (what the engine plays), never quoted from the book: length, Morale, objectives, Glorious Deeds, VP for enemies taken
 * Out of Action, or the old "ducats taken" count of the prototype skirmish. Deed names stay in English, as in the game log.
 */
object ScenarioBrief {
    fun lines(s: Scenario): List<String> = buildList {
        add(Tr.t("scenario.brief.turns", "n" to s.turns))
        add(Tr.t(if (s.morale) "scenario.brief.morale" else "scenario.brief.noMorale"))
        if (!s.usesVp) add(Tr.t("scenario.brief.ducatsTaken"))
        if (s.objectives.isNotEmpty() && s.vpPerObjectiveEachTurn > 0) add(Tr.t("scenario.brief.objectives", "n" to s.objectives.size, "vp" to s.vpPerObjectiveEachTurn))
        if (s.vpPerTenDucatsTaken) add(Tr.t("scenario.brief.vpPerTen"))
        if (s.deedVp.isNotEmpty()) add(Tr.t("scenario.brief.deeds", "list" to s.deedVp.entries.joinToString(", ") { (d, vp) -> Tr.t("scenario.brief.deed", "name" to d, "vp" to vp) }))
    }
}
