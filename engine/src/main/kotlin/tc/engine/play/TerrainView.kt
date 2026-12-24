package tc.engine.play

import tc.engine.sim.Action

/**
 * When the map shows what the ground does to a model (Difficult and Dangerous ground, cover). The table itself (walls, barrels, crates,
 * rubble, trench boards), the height of each of its levels (APP-205, [LevelLabels]), its sheer edges and its ladders (APP-229) are always drawn; these properties only matter while the player plans a Move, Dash, Charge or Retreat, so the screen shows them then
 * and keeps the map clean the rest of the time. The `?` key always shows them.
 */
object TerrainView {
    /**
     * @param prompt what the player is being asked
     * @param armed the Charge, attack or spell that is locked in, if any
     * @param routePending a route is drawn and waits for confirmation
     * @param moveIntent the Move or Dash button was pressed for this prompt (or a Dash in progress carries on)
     * @param legend the `?` key is on
     * @param previewing a unit's reach is previewed before it is activated
     */
    fun propsVisible(prompt: Prompt, armed: Action?, routePending: Boolean, moveIntent: Boolean, legend: Boolean, previewing: Boolean): Boolean {
        if (legend) return true
        return when (prompt) {
            is Prompt.PickAction -> routePending || moveIntent || armed is Action.Charge
            is Prompt.PickModel -> previewing
            is Prompt.ChargeWrap -> true
            else -> false
        }
    }
}
