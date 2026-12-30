package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.data.WeaponDef
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind

/**
 * Why a model's Activation ended. The engine records it where the Activation ends ([endAct]) and settles the final reason in
 * [endActivation]; a UI only shows it. Wording follows Rulebook V1.1 p.11 ("Once you have taken any and all ACTIONS you wish, or have
 * failed a Risky Success Roll, your model's Activation ends"; "If a model is taken Down during its Activation, its Activation ends
 * immediately"), p.13 (Risky Success Rolls) and p.27 (RELOAD).
 */
enum class EndReason {
    /** No ACTION is left to take (`legalActions` offers only End); [ActivationEnd.detail] names a cap such as Slothful, or a weapon it can no longer Shoot ([ActivationEnd.NO_SHOT]). */
    NO_ACTIONS_LEFT,
    /** The side's player chose to end it while ACTIONS remained. The engine does not know who sits at a side: the session tells human and AI apart. */
    CHOSEN,
    /** A Risky Success Roll failed; [ActivationEnd.detail] is the roll (RISKY DASH, AIM, ...). */
    RISKY_FAILED,
    /** The model was taken Down during its Activation. */
    TAKEN_DOWN,
    /** The model was taken Out of Action. */
    OUT_OF_ACTION,
    /** The model started its Activation Down and could not stand up; [ActivationEnd.detail] is the rule. */
    STAYS_DOWN,
    /** It attacked with a RELOAD weapon (or Excruciate); [ActivationEnd.detail] is the weapon. */
    RELOAD,
    /** An ACTION or spell whose rule ends the Activation; [ActivationEnd.detail] is the rule. */
    RULE,
    /** A warband was wiped out during the Activation: the game is over. */
    GAME_OVER,
    /** The simulator's guard against an endless Activation (12 ACTIONS) stopped it. */
    ACTION_LIMIT,
}

/** The end of one Activation: whose, why, and a short detail (the roll, weapon or rule) when the reason has one. */
@Serializable data class ActivationEnd(val modelId: Int, val side: Int, val turn: Int, val reason: EndReason, val detail: String? = null) {
    /** The sentence to show, from the side of `mine` (the human player's side) for [EndReason.CHOSEN]; null: for both players of a match of two people (APP-105). */
    fun message(name: String, byHuman: Boolean?): String = when (reason) {
        EndReason.NO_ACTIONS_LEFT -> if (detail?.startsWith(NO_SHOT) == true) Tr.t("end.no_shot", "name" to name, "weapon" to detail.removePrefix(NO_SHOT)) else if (detail != null) Tr.t("end.is", "name" to name, "detail" to (if (detail == SLOTHFUL) Tr.t("end.slothful", "rule" to Names.rule("Slothful")) else detail)) else Tr.t("end.has_taken_all_its_actions", "name" to name)
        EndReason.CHOSEN -> if (byHuman == null) Tr.t("end.its_player_ends_s_activation", "name" to name) else if (byHuman) Tr.t("end.you_end_s_activation", "name" to name) else Tr.t("end.the_opponent_ends_s_activation", "name" to name)
        EndReason.RISKY_FAILED -> Tr.t("end.failed_a_risky_success_roll", "name" to name, "v" to (detail?.let { " (${RollText.word(it)})" } ?: ""))
        EndReason.TAKEN_DOWN -> Tr.t("end.is_taken_down_its_activation", "name" to name)
        EndReason.OUT_OF_ACTION -> Tr.t("end.is_taken_out_of_action", "name" to name)
        EndReason.STAYS_DOWN -> Tr.t("end.stays_down", "name" to name, "v" to (detail?.let { " ($it)" } ?: ""))
        EndReason.RELOAD -> Tr.t("end.must_reload", "name" to name, "v" to (detail?.let { " ($it)" } ?: ""))
        EndReason.RULE -> Tr.t("end.ends_its_activation", "name" to name, "v" to (detail ?: Tr.t("end.a_rule"))) + (if (detail == ENTROPYS_ARROW) " " + Tr.t("end.it_will_activate_again_later") else "")
        EndReason.GAME_OVER -> Tr.t("end.the_game_ends")
        EndReason.ACTION_LIMIT -> Tr.t("end.reached_the_simulator_s_limit", "name" to name, "ACTIONLIMIT" to ACTION_LIMIT)
    }

    companion object {
        const val ACTION_LIMIT = 12
        const val ENTROPYS_ARROW = "Entropy's Arrow"
        const val SLOTHFUL = "Slothful: no more than 2 ACTIONS"
        /** APP-287: before the name of the weapon a Charge or a Fight closed. */
        const val NO_SHOT = "no-shot:"
    }
}

/**
 * Ends the active model's Activation for `reason` (the same as setting `act.ended`). The first reason recorded is kept; [endActivation]
 * may still replace it when the model is Down or Out of Action by then (Rulebook p.11: being taken Down ends the Activation).
 */
internal fun GameState.endAct(reason: EndReason, detail: String? = null) {
    // Plutocracy (campaign, Rulebook p.46): in the simultaneous Activation of the pair a Risky Success Roll is a normal one, so a Failure ends nothing
    if (reason == EndReason.RISKY_FAILED && jointTeam == "PLUTOCRACY" && active?.alive == true && active?.status == Status.ACTIVE) return
    act.ended = true
    if (act.endReason == null) { act.endReason = reason; act.endDetail = detail }
}

/** The final reason for the Activation of `m` that is ending now. */
internal fun GameState.settleEnd(m: ModelState, noShot: WeaponDef? = null): ActivationEnd {
    val recorded = act.endReason
    val reason = when {
        recorded == EndReason.RULE && !m.alive -> EndReason.RULE           // Submit: the rule itself takes the model away
        !m.alive -> EndReason.OUT_OF_ACTION
        recorded == EndReason.STAYS_DOWN -> EndReason.STAYS_DOWN
        m.status == Status.DOWN && !(m.inside && m.startedActivationDown) -> EndReason.TAKEN_DOWN   // a model inside its captor starts Down
        over -> EndReason.GAME_OVER
        recorded != null -> recorded
        act.endChosen -> EndReason.CHOSEN
        act.hitLimit -> EndReason.ACTION_LIMIT
        else -> EndReason.NO_ACTIONS_LEFT
    }
    val detail = when (reason) {
        recorded -> act.endDetail
        EndReason.NO_ACTIONS_LEFT -> if ("slothful" in m.def.abilities && act.taken >= 2) ActivationEnd.SLOTHFUL else noShot?.let { ActivationEnd.NO_SHOT + it.name }
        else -> null
    }
    return ActivationEnd(m.id, m.side, turn, reason, detail)
}

