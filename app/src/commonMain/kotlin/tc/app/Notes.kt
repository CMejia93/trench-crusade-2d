package tc.app

import tc.engine.play.Fx
import tc.engine.sim.EndReason
import tc.engine.sim.Motion
import tc.engine.sim.SpecialFx

/**
 * APP-89, APP-90 (docs/plans/2026-12-17-app-85-action-bar-and-notifications.md): the notifications at the bottom of the map. Only two kinds
 * show there: every action of the opponent (and its reactions during your turn), as its caption, and the end of any Activation with its
 * reason. Your own actions show on the map and in the log only. Each notification starts with an icon for its kind.
 */
internal object Notes {
    /** APP-89: the caption a playing action shows at the bottom, or null: the opponent's actions while you watch, reactions during your turn. */
    fun caption(fx: Fx?, watching: Boolean, begun: Boolean): String? {
        if (fx == null || !begun) return null
        val shown = if (watching) fx.byAi else fx.reaction
        return if (shown) "${icon(fx.motion)} ${fx.text}" else null
    }

    /** APP-90: the icon of an action: 🎯 shoot, ⚔ fight, ✨ spell or ACTION, ✚ healed, ▲ buffed, ▼ debuffed, ➜ move; anything else a neutral dot. */
    fun icon(m: Motion?): String = when (m) {
        is Motion.Strike -> if (m.ranged) "🎯" else "⚔"
        is Motion.Special -> when (m.fx) {
            SpecialFx.HEAL -> "✚"
            SpecialFx.BLESS, SpecialFx.COMMAND -> "▲"
            SpecialFx.CURSE, SpecialFx.TORTURE, SpecialFx.BLOOD -> "▼"
            else -> "✨"
        }
        is Motion.Travel -> "➜"
        else -> "•"
    }

    /** APP-90: the icon of an Activation's end: ☠ Out of Action, ⬇ Down, ⚡✕ a failed Risky roll, ⌛ no ACTIONS left, ✔ chosen, ↻ RELOAD. */
    fun icon(r: EndReason): String = when (r) {
        EndReason.OUT_OF_ACTION, EndReason.GAME_OVER -> "☠"
        EndReason.TAKEN_DOWN, EndReason.STAYS_DOWN -> "⬇"
        EndReason.RISKY_FAILED -> "⚡✕"
        EndReason.NO_ACTIONS_LEFT, EndReason.ACTION_LIMIT -> "⌛"
        EndReason.CHOSEN -> "✔"
        EndReason.RELOAD -> "↻"
        EndReason.RULE -> "•"
    }
}
