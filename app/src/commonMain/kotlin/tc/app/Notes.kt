package tc.app

import tc.engine.i18n.Tr
import tc.engine.play.EndNote
import tc.engine.play.Fx
import tc.engine.sim.EndReason
import tc.engine.sim.Motion
import tc.engine.sim.SpecialFx

/**
 * APP-89, APP-90 (docs/plans/2026-12-17-app-85-action-bar-and-notifications.md): the notifications at the bottom of the map (APP-293: in portrait in the action bar's place, while no menu stands there). Only two kinds
 * show there: every action of the opponent (and its reactions during your turn), as its caption, and the end of any Activation with its
 * reason. Your own actions show on the map and in the log only. APP-185: both are one [Note], an icon for its kind and a message, drawn by [HudNote].
 */
internal object Notes {
    /** APP-185: what a notification shows: [mine]: the side it is about; [actor]: the model that acts, for an action (null: the end of an Activation). */
    data class Note(val icon: String, val message: String, val mine: Boolean, val actor: Int? = null)

    /** APP-89: the note a playing action shows, or null: the opponent's actions while you watch, reactions during your turn. */
    fun of(fx: Fx?, watching: Boolean, begun: Boolean): Note? {
        if (fx == null || !begun) return null
        val shown = if (watching) fx.byAi else fx.reaction
        return if (shown) Note(icon(fx.motion), fx.text, mine = !fx.byAi, actor = fx.motion.actor) else null
    }

    /** APP-90, APP-185: the note of an Activation's end: the Turn and the engine's sentence for why. */
    fun of(end: EndNote): Note = Note(icon(end.end.reason), Tr.t("ui.info.actEnds", "turn" to end.end.turn, "text" to end.text), end.mine)

    /**
     * APP-88, APP-185: whether the action bar and the target card may show: not while an action or its dice play, nor while the end of an
     * Activation is told and the opponent goes on. Once the choice is yours the bar takes the place back and the note goes.
     */
    fun quiet(acting: Boolean, diceRolling: Boolean, endShown: Boolean, watching: Boolean): Boolean = !acting && !diceRolling && !(endShown && watching)

    /** APP-90: the icon of an action: 🎯 shoot, ⚔ fight, ✨ spell or ACTION, ✚ healed, ▲ buffed, ▼ debuffed, ➜ move, ▶ an Activation starts. */
    fun icon(m: Motion): String = when (m) {
        is Motion.Strike -> if (m.ranged) "🎯" else "⚔"
        is Motion.Special -> when (m.fx) {
            SpecialFx.HEAL -> "✚"
            SpecialFx.BLESS, SpecialFx.COMMAND -> "▲"
            SpecialFx.CURSE, SpecialFx.TORTURE, SpecialFx.BLOOD -> "▼"
            else -> "✨"
        }
        is Motion.Travel -> "➜"
        is Motion.Activate -> "▶"
    }

    /** APP-90: the icon of an Activation's end: ☠ Out of Action, ⬇ Down, ⚡✕ a failed Risky roll, ⌛ no ACTIONS left, ✔ chosen, ↻ RELOAD, 📜 a rule's own end. */
    fun icon(r: EndReason): String = when (r) {
        EndReason.OUT_OF_ACTION, EndReason.GAME_OVER -> "☠"
        EndReason.TAKEN_DOWN, EndReason.STAYS_DOWN -> "⬇"
        EndReason.RISKY_FAILED -> "⚡✕"
        EndReason.NO_ACTIONS_LEFT, EndReason.ACTION_LIMIT -> "⌛"
        EndReason.CHOSEN -> "✔"
        EndReason.RELOAD -> "↻"
        EndReason.RULE -> "📜"
    }
}
