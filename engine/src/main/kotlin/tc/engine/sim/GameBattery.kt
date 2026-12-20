package tc.engine.sim

import tc.engine.i18n.Tr

// GameState, part: SIM-25, the Grand Cannon gun battery of the Defenders of the Iron Wall (Sultanate p.21).

/** The base a gun battery is mounted on, in mm (Sultanate p.21: "at least 1/2" high and which is mounted on a 50mm base"). */
const val BATTERY_MM = 50
/** How high the cannon stands, in mm: the height the table gives a piece set up during the game ([Sight.PIECE_HEIGHT]); range and sight are taken from it. */
const val BATTERY_HEIGHT_MM = 25

// ---------- deploying ----------
/** [side]'s batteries still to be deployed. */
fun GameState.batteriesToDeploy(side: Int): List<GameState.Battery> = batteries.filter { it.owner == side && !it.placed }

/** The top-left cells where a battery (2 x 2 cells) can stand: wholly inside [side]'s Deployment Zone, on open, empty ground, under no model's base. */
fun GameState.batteryAnchors(side: Int): Set<Pos> {
    val near = models.filter { it.onTable && it.pos.x >= 0 }
    return altarAnchors(side).filter { a -> altarCells(a).all { c -> near.none { m -> Geometry.baseToCell(m.at, rad(m), c) <= 0.0 } } }.toSet()
}

/** Sets [b] on the table: its cells become Impassable. */
fun GameState.placeBattery(b: GameState.Battery, anchor: Pos) {
    b.cells = altarCells(anchor); board = board.withPieces(b.cells)
    note(Tr.t("log.sultanate.battery_deployed", "side" to ('A' + b.owner), "x" to anchor.x, "y" to anchor.y))
}

/**
 * Where the AI deploys a battery: the place that sees the most of the ground from the middle of the table to the enemy's Deployment Zone (every second
 * cell, at the height of a model's chest), near one of its own models, which has to stand within 1" to fire it: a shooter if there is one.
 */
fun GameState.aiBatteryAnchor(side: Int): Pos? {
    val spots = batteryAnchors(side).ifEmpty { return null }
    val left = Deployment.isLeft(this, side)
    val far = if (left) board.width / 2 until board.width else 0 until board.width / 2
    val ground = far.step(2).flatMap { x -> (0 until board.height step 2).map { y -> Pos(x, y) } }.filter { board.passable(it) }
    val mine = models.filter { it.side == side && it.onTable && it.pos.x >= 0 }
    val crew = mine.filter { (it.def.ranged ?: -9) >= (it.def.melee ?: -9) }.ifEmpty { mine }
    fun score(a: Pos): Double {
        val at = Pt((a.x + 1) * Geometry.UNIT, (a.y + 1) * Geometry.UNIT)
        val eye = board.heightAt(a) + Geometry.eyeHeight(BATTERY_MM, BATTERY_HEIGHT_MM)
        val lanes = ground.count { Sight.seesPoint(board, at, eye, Pt.centreOf(it), board.heightAt(it) + 1.0) }.toDouble() / ground.size.coerceAtLeast(1)
        val walk = crew.minOfOrNull { m -> altarCells(a).minOf { toCell(m, it) } } ?: 0.0
        return lanes - 0.03 * (walk - 1).coerceAtLeast(0.0)
    }
    return spots.maxWith(compareBy({ score(it) }, { -it.y }, { -it.x }))
}

/** Batteries that no player is asked about (a game that is not deployed by hand). */
internal fun GameState.autoBatteries() {
    for (b in batteries.filter { !it.placed }) aiBatteryAnchor(b.owner)?.let { placeBattery(b, it) }
}
