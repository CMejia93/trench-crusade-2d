package tc.engine.sim

/**
 * Why a model's Activation ended. The engine records it where the Activation ends ([endAct]) and settles the final reason in
 * [endActivation]; a UI only shows it. Wording follows Rulebook V1.1 p.11 ("Once you have taken any and all ACTIONS you wish, or have
 * failed a Risky Success Roll, your model's Activation ends"; "If a model is taken Down during its Activation, its Activation ends
 * immediately"), p.13 (Risky Success Rolls) and p.27 (RELOAD).
 */
enum class EndReason {
    /** No ACTION is left to take (`legalActions` offers only End); [ActivationEnd.detail] names a cap such as Slothful. */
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
data class ActivationEnd(val modelId: Int, val side: Int, val turn: Int, val reason: EndReason, val detail: String? = null) {
    /** The sentence to show, from the side of `mine` (the human player's side) for [EndReason.CHOSEN]. */
    fun message(name: String, byHuman: Boolean): String = when (reason) {
        EndReason.NO_ACTIONS_LEFT -> if (detail != null) "$name is $detail." else "$name has taken all its ACTIONS."
        EndReason.CHOSEN -> if (byHuman) "You end $name's Activation." else "The opponent ends $name's Activation."
        EndReason.RISKY_FAILED -> "$name failed a Risky Success Roll${detail?.let { " ($it)" } ?: ""}."
        EndReason.TAKEN_DOWN -> "$name is taken Down: its Activation ends immediately."
        EndReason.OUT_OF_ACTION -> "$name is taken Out of Action."
        EndReason.STAYS_DOWN -> "$name stays Down${detail?.let { " ($it)" } ?: ""}."
        EndReason.RELOAD -> "$name must reload${detail?.let { " ($it)" } ?: ""}."
        EndReason.RULE -> "$name: ${detail ?: "a rule"} ends its Activation." + (if (detail == ENTROPYS_ARROW) " It will Activate again later." else "")
        EndReason.GAME_OVER -> "The game ends."
        EndReason.ACTION_LIMIT -> "$name reached the simulator's limit of $ACTION_LIMIT ACTIONS."
    }

    companion object {
        const val ACTION_LIMIT = 12
        const val ENTROPYS_ARROW = "Entropy's Arrow"
        const val SLOTHFUL = "Slothful: no more than 2 ACTIONS"
    }
}

/**
 * Ends the active model's Activation for `reason` (the same as setting `act.ended`). The first reason recorded is kept; [endActivation]
 * may still replace it when the model is Down or Out of Action by then (Rulebook p.11: being taken Down ends the Activation).
 */
internal fun GameState.endAct(reason: EndReason, detail: String? = null) {
    act.ended = true
    if (act.endReason == null) { act.endReason = reason; act.endDetail = detail }
}

/** The final reason for the Activation of `m` that is ending now. */
internal fun GameState.settleEnd(m: ModelState): ActivationEnd {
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
        EndReason.NO_ACTIONS_LEFT -> if ("slothful" in m.def.abilities && act.taken >= 2) ActivationEnd.SLOTHFUL else null
        else -> null
    }
    return ActivationEnd(m.id, m.side, turn, reason, detail)
}

