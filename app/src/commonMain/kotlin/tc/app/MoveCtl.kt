package tc.app

import tc.engine.play.Prompt
import tc.engine.sim.Pos

/** APP-260: what a tap or drag of the active model means. OFF at the start of every Activation: the map only pans and shows units. */
internal enum class MoveCtl { OFF, MOVE, DASH, RETREAT }

/** Whether [mode] has somewhere to go now. */
internal fun canCtl(p: Prompt.PickAction, mode: MoveCtl): Boolean = when (mode) {
    MoveCtl.OFF -> true
    MoveCtl.MOVE -> p.moveCells.isNotEmpty()
    MoveCtl.DASH -> p.dashCells.isNotEmpty()
    MoveCtl.RETREAT -> p.retreatCells.isNotEmpty()
}

/** [mode], or OFF when it has nowhere to go. */
internal fun openCtl(p: Prompt.PickAction, mode: MoveCtl): MoveCtl = if (canCtl(p, mode)) mode else MoveCtl.OFF

/** The next press of the one movement button: off, Move, Dash, off, skipping what is not open. From a Retreat it starts over. */
internal fun nextCtl(p: Prompt.PickAction, now: MoveCtl): MoveCtl {
    val cycle = listOf(MoveCtl.OFF, MoveCtl.MOVE, MoveCtl.DASH)
    val at = cycle.indexOf(now).coerceAtLeast(0)
    return (1..cycle.size).map { cycle[(at + it) % cycle.size] }.first { canCtl(p, it) }
}

/** The Classic layout has its own two chips and no off: it starts on the Move, else the Dash, else the Retreat. */
internal fun classicCtl(p: Prompt.PickAction, chosen: MoveCtl): MoveCtl =
    openCtl(p, chosen).takeIf { it != MoveCtl.OFF } ?: listOf(MoveCtl.MOVE, MoveCtl.DASH, MoveCtl.RETREAT).firstOrNull { canCtl(p, it) } ?: MoveCtl.OFF

/**
 * APP-259, APP-260: the text key saying why a tap on [cell], away from the reach of [mode], does nothing, or null when the usual
 * "out of reach" says it. In melee getting away takes a Retreat (Rulebook p.18).
 */
internal fun awayKey(p: Prompt.PickAction, mode: MoveCtl, cell: Pos): String? = when {
    mode == MoveCtl.RETREAT -> null
    cell in p.retreatCells -> "ui.map.note.inMelee"
    mode != MoveCtl.OFF -> null
    canCtl(p, MoveCtl.MOVE) || canCtl(p, MoveCtl.DASH) -> "ui.map.note.pressMove"
    canCtl(p, MoveCtl.RETREAT) -> "ui.map.note.inMelee"
    else -> "ui.map.note.cannotMove"
}
