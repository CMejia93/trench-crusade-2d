package tc.engine.sim

import tc.engine.data.BATTERY_SHOT
import tc.engine.data.TRAIN_GUN
import tc.engine.data.WeaponDef
import tc.engine.i18n.Tr
import tc.engine.platform.Math

// GameState, part: SIM-25, the Grand Cannon gun battery of the Defenders of the Iron Wall (Sultanate p.21).

/** The base a gun battery is mounted on, in mm (Sultanate p.21: "at least 1/2" high and which is mounted on a 50mm base"). */
const val BATTERY_MM = 50
/** How high the cannon stands, in mm: the height the table gives a piece set up during the game ([Sight.PIECE_HEIGHT]); range and sight are taken from it. */
const val BATTERY_HEIGHT_MM = 25

// ---------- deploying ----------
/** [side]'s batteries still to be deployed. */
fun GameState.batteriesToDeploy(side: Int): List<GameState.Battery> = batteries.filter { it.owner == side && !it.placed }

/** The top-left cells where a battery (2 x 2 cells) can stand: wholly inside [side]'s Deployment Zone, on open, empty ground, under no model's base. */
fun GameState.batteryAnchors(side: Int): Set<Pos> = altarAnchors(side)

/** Sets [b] on the table: its cells become Impassable. */
fun GameState.placeBattery(b: GameState.Battery, anchor: Pos) {
    b.cells = altarCells(anchor); board = board.withPieces(b.cells, gun = true)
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
    val crew = batteryCrew(side)
    fun score(a: Pos): Double {
        val at = Pt((a.x + 1) * Geometry.UNIT, (a.y + 1) * Geometry.UNIT)
        val eye = board.heightAt(a) + Geometry.eyeHeight(BATTERY_MM, BATTERY_HEIGHT_MM)
        val lanes = ground.count { Sight.seesPoint(board, at, eye, Pt.centreOf(it), board.heightAt(it) + 1.0) }.toDouble() / ground.size.coerceAtLeast(1)
        val walk = crew.minOfOrNull { m -> altarCells(a).minOf { toCell(m, it) } } ?: 0.0
        return lanes - 0.03 * (walk - 1).coerceAtLeast(0.0)
    }
    return spots.maxWith(compareBy({ score(it) }, { -it.y }, { -it.x }))
}

/** The models of [side] that would man a gun: its shooters, or anyone when it has none. */
internal fun GameState.batteryCrew(side: Int): List<ModelState> {
    val mine = models.filter { it.side == side && it.onTable && it.pos.x >= 0 }
    return mine.filter { (it.def.ranged ?: -9) >= (it.def.melee ?: -9) }.ifEmpty { mine }
}

/** Batteries that no player is asked about (a game that is not deployed by hand). */
internal fun GameState.autoBatteries() {
    for (b in batteries.filter { !it.placed }) aiBatteryAnchor(b.owner)?.let { placeBattery(b, it) }
}

// ---------- firing (Sultanate p.21) ----------
/** The battery that fires when [w] is the weapon of an attack; null for a weapon a model carries. */
fun GameState.batteryOf(w: WeaponDef): GameState.Battery? = if (w.id == TRAIN_GUN) batteries.firstOrNull { it.anyones } else if (!w.id.startsWith(BATTERY_SHOT)) null else batteries.getOrNull(w.id.removePrefix(BATTERY_SHOT).toInt())

private fun GameState.groundOf(b: GameState.Battery) = b.cells.maxOf { board.groundAt(it) }.toDouble()
/** Inches from the base of [m] to the nearest part of the battery (a terrain piece is measured to its nearest part, Rulebook p.15), height included. */
fun GameState.gapToBattery(m: ModelState, b: GameState.Battery, at: Pos = m.pos): Double = Math.hypot(b.cells.minOf { toCell(m, it, at) }, standing(at, m) - groundOf(b))
private fun GameState.besideBattery(m: ModelState, b: GameState.Battery) = gapToBattery(m, b) <= 1 + Geometry.EPS

/** "Measure the range ... using the Grand Cannon instead of the attacking model": from the battery's 50mm base to the base of [t]. */
internal fun GameState.batteryGap(b: GameState.Battery, t: ModelState, tPos: Pos = t.pos, from: Pt = b.centre): Double =
    Geometry.edgeDistance(from, Geometry.radius(BATTERY_MM), groundOf(b), ptOf(t, tPos, from), rad(t), standing(tPos, t))
private fun GameState.batterySees(b: GameState.Battery, t: ModelState, tPos: Pos = t.pos, from: Pt = b.centre): Boolean =
    Sight.viewCached(b.bare(board), from, groundOf(b), BATTERY_MM, ptOf(t, tPos), standing(tPos, t), baseMm(t), BATTERY_HEIGHT_MM, heightMm(t)) != Sight.View.NONE
/** Whether [b] could shoot [t] standing at [tPos]: in range and in sight, from where the gun stands or, for a push, from [from] on the same ground. */
internal fun GameState.batteryCovers(b: GameState.Battery, t: ModelState, tPos: Pos = t.pos, from: Pt = b.centre): Boolean =
    batteryGap(b, t, tPos, from) <= (shotOf(b).range ?: 0) + Geometry.EPS && batterySees(b, t, tPos, from)
/** The enemies of its owner, or of the side [by] that fires it, [b] could shoot from [from]. */
internal fun GameState.batteryTargets(b: GameState.Battery, from: Pt = b.centre, by: Int = b.owner): List<ModelState> =
    models.filter { it.side != by && it.onTable && it.alive && it.pos.x >= 0 && batteryCovers(b, it, from = from) }
internal fun GameState.batteryCover(b: GameState.Battery, t: ModelState, tPos: Pos = t.pos): Boolean {
    val bare = b.bare(board); val q = if (tPos == t.pos) t.at else ptOf(t, tPos)
    return bare.onCover(b.centre.cell, tPos, baseMm(t)) || Sight.coverCached(bare, b.centre, groundOf(b), BATTERY_MM, q, standing(q.cell, t), baseMm(t), BATTERY_HEIGHT_MM, heightMm(t))
}

/** Inches from where a shot of [m] with [w] is measured to [t]: the model's base, or the gun battery's. */
fun GameState.shotGap(m: ModelState, w: WeaponDef, t: ModelState): Double = batteryOf(w)?.let { batteryGap(it, t) } ?: apart(m, t)
/** Line of Sight of a shot of [m] with [w] to [t]: the model's, or the gun battery's. */
fun GameState.shotSees(m: ModelState, w: WeaponDef, t: ModelState): Boolean = batteryOf(w)?.let { batterySees(it, t) } ?: sees(m, t)

/**
 * The gun batteries [m] could fire from where it stands: "a friendly model that is within 1" of it", "both the friendly model and the Grand Cannon are not
 * within 1" of an enemy model", each once per Turn. The gun of V (Rulebook p.84) asks only for a model within 1" of it. A model without a Ranged Characteristic cannot take the Shoot ACTION.
 */
fun GameState.batteriesInReach(m: ModelState): List<WeaponDef> {
    if (batteries.isEmpty() || m.def.ranged == null) return emptyList()
    val foes = enemiesOf(m).filter { it.pos.x >= 0 }
    if (foes.any { near(it, m) }) return emptyList()
    return batteries.indices.filter { i -> batteries[i].let { b -> b.mannedBy(m.side) && b.placed && besideBattery(m, b) && (b.anyones || (b.firedTurn != turn && foes.none { besideBattery(it, b) })) } }.map { shotOf(batteries[it]) }
}
/** [batteriesInReach] for the active model now: it has not shot, fought or moved in this Activation ("as long as the friendly model does not move as part of the same Activation"). */
internal fun GameState.batteryGuns(m: ModelState): List<WeaponDef> =
    if (act.shot || act.movedOrCharged || act.charged || act.dashed || act.fought) emptyList() else batteriesInReach(m)

// ---------- Reposition! (Sultanate p.21) ----------
/**
 * Whether [m] can take the Reposition! ACTION with [b] now: a friendly Brazen Bull in contact with it, "instead of a Move, Dash or Charge ACTION" (read as
 * Othismos reads the same words), so not within 1" of an enemy, where it could take none of the three; and the gun has somewhere to go.
 */
fun GameState.canReposition(m: ModelState, b: GameState.Battery): Boolean =
    m.def.id == "brazen-bull" && b.placed && b.owner == m.side && m.status == Status.ACTIVE && !act.movedOrCharged && !act.dashed && !act.heavyShot &&
        b.cells.any { toCell(m, it) <= Geometry.CONTACT + Geometry.EPS } && enemiesOf(m).none { near(it, m) } && repositionSteps(m, b).isNotEmpty()

/**
 * The places along the push, in order, as how far the Bull and the gun have both moved: a straight line from the Bull to the gun, up to the Bull's
 * Movement. The last one is where they must stop: the gun has come within 2" of another model or of terrain more than 1/2" high, the Movement is spent, or
 * the next step is no place to stand (the table edge, other ground, Dangerous terrain, another base, or within 1" of an enemy for the Bull).
 */
fun GameState.repositionSteps(m: ModelState, b: GameState.Battery): List<Pos> {
    val bare = b.bare(board); val c = b.centre; val ground = b.cells.maxOf { board.groundAt(it) }
    val dx = (c.x - m.at.x).toDouble(); val dy = (c.y - m.at.y).toDouble(); val len = Math.hypot(dx, dy)
    if (len < 1) return emptyList()
    val move = Geometry.toInches(moveAllowanceH(m, act.standingUp))
    val others = models.filter { it !== m && it.onTable && it.pos.x >= 0 }
    val out = ArrayList<Pos>()
    for (d in 1..move.toInt()) {
        val by = Pos(Math.round(d * dx / len).toInt(), Math.round(d * dy / len).toInt())
        if (by == out.lastOrNull()) continue
        if (Math.hypot(by.x.toDouble(), by.y.toDouble()) > move + Geometry.EPS) break
        val gun = b.cells.map { Pos(it.x + by.x, it.y + by.y) }
        if (gun.any { p -> !bare.passable(p) || bare.heightAt(p) != ground || others.any { Geometry.baseToCell(it.at, rad(it), p) <= 0.0 } }) break
        val at = Pt(m.at.x + by.x * Geometry.UNIT, m.at.y + by.y * Geometry.UNIT); val last = out.lastOrNull() ?: Pos(0, 0)
        val before = Pos(m.pos.x + last.x, m.pos.y + last.y)
        if (!Geometry.place(bare, at, rad(m)).ok || Math.abs(bare.standHeight(at.cell, baseMm(m)) - bare.standHeight(before, baseMm(m))) > 1 || bare.dangerous(at.cell) || dangerousTo(at.cell, m)) break
        if (others.any { o -> Geometry.gap(at, rad(m), o.at, rad(o)) < (if (o.side != m.side) 1 + Geometry.EPS else -Geometry.EPS) }) break
        out += by
        if (gun.any { p -> others.any { Geometry.baseToCell(it.at, rad(it), p) <= 2 + Geometry.EPS } } || highTerrainNear(bare, gun, ground)) break
    }
    return out
}
/** A terrain cell more than 1/2" higher than [ground] (or a wall) within 2" of the gun's cells. */
private fun highTerrainNear(bare: Board, gun: List<Pos>, ground: Int): Boolean =
    (gun.minOf { it.x } - 3..gun.maxOf { it.x } + 3).any { x -> (gun.minOf { it.y } - 3..gun.maxOf { it.y } + 3).any { y ->
        val q = Pos(x, y)
        bare.inBounds(q) && (bare.at(q) == Terrain.WALL || Sight.top(bare, q) > ground) && gun.any { p ->
            Math.hypot(maxOf(0, Math.abs(p.x - x) - 1).toDouble(), maxOf(0, Math.abs(p.y - y) - 1).toDouble()) <= 2 + Geometry.EPS }
    } }

/** Of [steps] ([repositionSteps]), the one that leaves the gun with the most enemies to shoot, the farthest on a tie. */
internal fun GameState.bestReposition(b: GameState.Battery, steps: List<Pos>): Pos {
    val c = b.centre
    return steps.reversed().maxBy { batteryTargets(b, Pt(c.x + it.x * Geometry.UNIT, c.y + it.y * Geometry.UNIT)).size }
}

/** The Bull pushes the gun ahead of it, as far along [repositionSteps] as its player says (to [bestReposition] when nobody is asked). */
internal fun GameState.reposition(m: ModelState, b: GameState.Battery) {
    val steps = repositionSteps(m, b); val start = m.at; val from = m.pos
    val ends = steps.map { Pos(from.x + it.x, from.y + it.y) }
    val card = CellCard(m, Tr.t("card.sultanate.reposition"), Tr.t("card.sultanate.reposition_text", "v" to m.def.name), ends, ends[steps.indexOf(bestReposition(b, steps))])
    val to = choosers[m.side]?.chooseCell(this, card)?.takeIf { it in ends } ?: card.suggested
    val by = Pos(to.x - from.x, to.y - from.y)
    act.movedOrCharged = true; m.fortified = false
    board = b.bare(board).withPieces(b.cells.map { Pos(it.x + by.x, it.y + by.y) }.toSet().also { b.cells = it }, gun = true)
    m.at = Pt(start.x + by.x * Geometry.UNIT, start.y + by.y * Geometry.UNIT)
    emitMotion(Motion.Travel(m.id, listOf(from) + ends.take(ends.indexOf(to) + 1), "move"))
    note(Tr.t("log.sultanate.repositions", "m" to name(m), "x" to from.x, "y" to from.y, "x2" to to.x, "y2" to to.y))
}
