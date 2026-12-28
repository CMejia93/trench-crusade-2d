package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.dice.Rng
import tc.engine.i18n.Tr
import tc.engine.platform.HashSet
import tc.engine.platform.Math

// SCENARIOS-25, V Armoured Train (Rulebook p.84-85): the locked wagons, the Supply Crates a model carries off, the Gun Battery on the middle wagon, the Victory
// Points and the Glorious Deeds. The doors and the crates are [SceneMarker]s; the ACTIONS are [Action.Cast]s whose `cmd` is the marker's place in the list.

private val DETAIL = tc.engine.play.LogText.DETAIL
private fun side(s: Int) = 'A' + s

const val UNLOCK_WAGON = "unlock-wagon"
const val CARRY_CRATE = "carry-crate"
const val DESTROY_CRATE = "destroy-crate"
const val DRAW_SUPPLIES = "draw-supplies"
/** `targetId`: the friendly model that takes the crate over; -1: it is put down. */
const val DROP_CRATE = "drop-crate"
const val ESCAPE_CRATE = "escape-with-crate"
/** The ACTIONS of V ("All models in this scenario can take the following ACTIONS", p.84). */
val TRAIN_ACTIONS = setOf(UNLOCK_WAGON, CARRY_CRATE, DESTROY_CRATE, DRAW_SUPPLIES, DROP_CRATE, ESCAPE_CRATE)
/** What a model with a crate may still do beside a Move or a Retreat (p.84-85). */
private val CARRIER_ACTIONS = setOf(DROP_CRATE, ESCAPE_CRATE, FAITHFUL_SWITCH)

// ---------- the train ----------

/** The wagons of a table, in the order it lists them; a wagon thrown on its side is only terrain. */
internal val Board.wagons: List<TerrainFeature> get() = features.filter { it.dress == Dress.WAGON }

/** The two doors of [w], in the middle of its long sides (p.84), a hair outside its wall: on the ground or the deck a model stands on to open them. */
internal fun wagonDoors(w: TerrainFeature): List<Pt> {
    val x0 = w.cells.minOf { it.x }; val x1 = w.cells.maxOf { it.x } + 1; val y0 = w.cells.minOf { it.y }; val y1 = w.cells.maxOf { it.y } + 1
    val u = Geometry.UNIT; val out = u / 10; val up = w.cells.first().up
    return if (y1 - y0 > x1 - x0) listOf(Pt(x0 * u - out, (y0 + y1) * u / 2, up), Pt(x1 * u + out, (y0 + y1) * u / 2, up))
    else listOf(Pt((x0 + x1) * u / 2, y0 * u - out, up), Pt((x0 + x1) * u / 2, y1 * u + out, up))
}

/** The four cells in the middle of [w]'s roof, where the Gun Battery stands. */
private fun roofMiddle(w: TerrainFeature): Set<Pos> {
    val x = (w.cells.minOf { it.x } + w.cells.maxOf { it.x }) / 2; val y = (w.cells.minOf { it.y } + w.cells.maxOf { it.y }) / 2; val up = w.cells.first().up
    return setOf(Pos(x, y, up), Pos(x + 1, y, up), Pos(x, y + 1, up), Pos(x + 1, y + 1, up))
}

/** Why V cannot be played on [b]: it needs wagons with room for a model at both doors of each; null when it can. */
internal fun trainMisfit(b: Board): String? {
    val ws = b.wagons
    val ok = ws.isNotEmpty() && ws.all { w -> roofMiddle(w).all { it in w.cells } && wagonDoors(w).all { d -> touched(d).all { b.inBounds(it) && it in b.levels(it.x, it.y) && b.passable(it) && !b.dangerous(it) } } }
    return if (ok) null else Tr.t("scenario.needs_train")
}

/** Locks the doors and puts the Gun Battery on the wagon nearest the middle of the table (p.84). */
internal fun GameState.setUpTrain() {
    if (scenario.rules.crates == null) return
    val ws = board.wagons
    ws.forEachIndexed { i, w -> for (d in wagonDoors(w)) scene.markers += sceneMarker(SceneMarkerKind.DOOR, i + 1, d).also { it.wagon = i + 1 } }
    val middle = ws.minByOrNull { w -> roofMiddle(w).sumOf { Math.abs(2 * it.x + 1 - board.width) + Math.abs(2 * it.y + 1 - board.height) } } ?: return
    batteries += GameState.Battery(NEUTRAL).also { it.cells = roofMiddle(middle) }
}

// ---------- carrying a marker ----------

/** The marker [m] carries, or null. */
fun GameState.carriedBy(m: ModelState): SceneMarker? = if (scenario.rules.crates == null) null else scene.markers.firstOrNull { it.carrier == m.id }

/** The legal ACTIONS [all] of [m] with a crate in its arms: "The only ACTIONS a model can take while carrying a Supply Crate Marker are Move or Retreat ACTIONS" (p.84). */
internal fun GameState.whileCarrying(m: ModelState, all: List<Action>): List<Action> =
    if (carriedBy(m) == null) all else all.filter { it is Action.Move || it is Action.Retreat || it is Action.End || (it is Action.Cast && it.spell in CARRIER_ACTIONS) }.ifEmpty { listOf(Action.End) }

/**
 * Where a crate is put down by [m]: within 1" of its base, on ground it can be picked up from, in contact with no other model; of those the place farthest from
 * [m]'s enemies (ours: the book leaves it open), and where [m] stands when there is none.
 */
private fun GameState.crateSpot(m: ModelState): Pt {
    val r = Geometry.radius(MARKER_MM); val others = models.filter { it !== m && it.onTable }; val foes = enemiesOf(m)
    val c = m.pos; val spots = ArrayList<Pos>()
    for (y in c.y - 3..c.y + 3) for (x in c.x - 3..c.x + 3) if (board.onBattlefield(Pos(x, y))) spots += board.levels(x, y)
    fun gap(o: ModelState, p: Pos) = Geometry.edgeDistance(o.at, rad(o), standing(o.pos, o), Pt.centreOf(p), r, standing(p))
    return spots.filter { p -> board.passable(p) && board.standableAt(p) && !board.dangerous(p) && gap(m, p) <= 1 + Geometry.EPS && others.none { gap(it, p) <= Geometry.CONTACT + Geometry.EPS } }
        .maxWithOrNull(compareBy({ p -> foes.minOfOrNull { gap(it, p) } ?: 0.0 }, { p -> -gap(m, p) }, { -it.y }, { -it.x }))?.let { Pt.centreOf(it) } ?: m.at
}

private fun GameState.putDown(m: ModelState, k: SceneMarker) {
    val at = crateSpot(m)
    k.carrier = -1; k.wagon = 0
    k.place(at, touched(at).minOf { standing(it) })
    note(DETAIL + Tr.t("log.scene.crate_down", "m" to name(m), "n" to k.number, "x" to at.cell.x, "y" to at.cell.y))
}

/** [m] has been chosen as the target of a Melee Attack: its crate is put down first (p.84). */
internal fun GameState.crateStruck(m: ModelState) { carriedBy(m)?.let { putDown(m, it) } }

/** A crate whose carrier has gone Down or Out of Action, or has left the table some other way, is put down where it was (p.84). */
internal fun GameState.settleCrates() {
    settleSamples()      // SCENARIOS-27: VIII's samples are dropped in the same places
    if (scenario.rules.crates == null) return
    for (k in scene.markers) if (k.carrier >= 0 && !k.gone) model(k.carrier).let { if (it.status != Status.ACTIVE || !it.onTable) putDown(it, k) }
}

// ---------- the ACTIONS ----------

private fun GameState.within1(m: ModelState, k: SceneMarker) = markerGap(m, k) <= 1 + Geometry.EPS

/** [m] can take crate [k]: it is within 1" of it, or of an unlocked door of the wagon it still stands beside (p.84). */
private fun GameState.reaches(m: ModelState, k: SceneMarker): Boolean =
    within1(m, k) || (k.wagon > 0 && scene.markers.any { it.kind == SceneMarkerKind.DOOR && it.open && it.wagon == k.wagon && within1(m, it) })

private val SceneMarker.loose get() = kind == SceneMarkerKind.CRATE && !gone && carrier < 0

/** Whether [m] is in contact with an edge of the battlefield in a Deployment Zone, either side's (p.85); half an inch short of it counts, as cells are 1" wide. */
internal fun GameState.atZoneEdge(m: ModelState): Boolean {
    if (!m.onTable || !(Deployment.inZone(this, 0, m.pos) || Deployment.inZone(this, 1, m.pos))) return false
    val u = Geometry.UNIT.toDouble(); val x = m.at.x / u; val y = m.at.y / u
    return minOf(minOf(x - board.fieldLeft, board.fieldRight + 1 - x), minOf(y, board.height - y)) - rad(m) <= 0.5 + Geometry.EPS
}

/** What [m] can do with the train now. The crates beside a wagon are all alike, so only the first of each is listed. */
internal fun GameState.trainActions(m: ModelState): List<Action.Cast> {
    if (scenario.rules.crates == null || !m.onTable) return emptyList()
    val out = ArrayList<Action.Cast>(); val ks = scene.markers
    val held = carriedBy(m)
    if (held != null) {
        val i = ks.indexOf(held).toString()
        out += Action.Cast(DROP_CRATE, -1, 0, i)
        for (f in alliesOf(m)) if (f.status == Status.ACTIVE && near(f, m) && carriedBy(f) == null) out += Action.Cast(DROP_CRATE, f.id, 0, i)
        if (atZoneEdge(m)) out += Action.Cast(ESCAPE_CRATE, -1, 0, i)
    } else {
        ks.forEachIndexed { i, k -> if (k.kind == SceneMarkerKind.DOOR && !k.open && within1(m, k)) out += Action.Cast(UNLOCK_WAGON, -1, 0, "$i") }
        val piles = HashSet<Int>()
        ks.forEachIndexed { i, k -> if (k.loose && reaches(m, k) && (k.wagon == 0 || piles.add(k.wagon))) for (id in listOf(CARRY_CRATE, DESTROY_CRATE, DRAW_SUPPLIES)) out += Action.Cast(id, -1, 0, "$i") }
    }
    return out.filter { it.spell !in m.spellsCast }
}

/** The Success Roll of one of these ACTIONS, for its button; null for those without one. None is Risky (p.84-85). */
internal fun GameState.trainRoll(a: Action.Cast): ActionRoll? {
    val n = markerOf(a)?.number ?: 0; val book = { p: Int -> Tr.t("deed.source.page", "page" to p) }
    return when (a.spell) {
        UNLOCK_WAGON -> ActionRoll(Tr.t("scene.unlock_action"), emptyList(), false, Tr.t("scene.unlock_pass", "n" to n), Tr.t("scene.train_fail"), book(84), "")
        DESTROY_CRATE -> ActionRoll(Tr.t("scene.destroy_crate_action"), emptyList(), false, Tr.t("scene.destroy_crate_pass", "n" to n), Tr.t("scene.train_fail"), book(84), "")
        DRAW_SUPPLIES -> ActionRoll(Tr.t("scene.draw_action"), emptyList(), false, Tr.t("scene.draw_pass", "n" to n), Tr.t("scene.train_fail"), book(85), "")
        else -> null
    }
}

/** The words of one of these ACTIONS on its button. */
internal fun GameState.trainLabel(a: Action.Cast): String {
    val n = markerOf(a)?.number ?: 0
    return when (a.spell) {
        UNLOCK_WAGON -> Tr.t("scene.unlock", "n" to n)
        CARRY_CRATE -> Tr.t("scene.carry", "n" to n)
        DESTROY_CRATE -> Tr.t("scene.destroy_crate", "n" to n)
        DRAW_SUPPLIES -> Tr.t("scene.draw", "n" to n)
        DROP_CRATE -> if (a.targetId >= 0) Tr.t("scene.hand_over", "n" to n, "t" to model(a.targetId).def.name) else Tr.t("scene.drop", "n" to n)
        else -> Tr.t("scene.escape", "n" to n)
    }
}

internal fun GameState.trainAction(m: ModelState, a: Action.Cast, rng: Rng) {
    val k = markerOf(a)!!; val s = m.side
    fun fails() = note(DETAIL + Tr.t("log.scene.train_fails", "m" to name(m), "what" to trainLabel(a)))
    when (a.spell) {
        UNLOCK_WAGON -> if (taskRoll(m, a, "UNLOCK WAGON", "UNLOCK", "UNLOCKED", rng)) unlock(m, k, rng) else fails()
        CARRY_CRATE -> { k.carrier = m.id; k.wagon = 0; note(Tr.t("log.scene.crate_taken", "m" to name(m), "n" to k.number)) }
        DESTROY_CRATE -> if (taskRoll(m, a, "DESTROY CRATE", "DESTROY", "DESTROYED", rng)) {
            k.gone = true; scene.destroyed[s]++
            note(Tr.t("log.scene.crate_destroyed", "m" to name(m), "n" to k.number))
        } else fails()
        DRAW_SUPPLIES -> if (taskRoll(m, a, "DRAW SUPPLIES", "DRAW", "SUPPLIES DRAWN", rng)) {
            k.gone = true; scene.drawn[s]++; addBlessing(m)
            note(Tr.t("log.scene.crate_drawn", "m" to name(m), "n" to k.number, "blessing" to m.blessing))
        } else fails()
        DROP_CRATE -> {
            if (a.targetId >= 0) { k.carrier = a.targetId; note(Tr.t("log.scene.crate_handed", "m" to name(m), "n" to k.number, "t" to name(model(a.targetId)))) } else putDown(m, k)
            endAct(EndReason.RULE, Tr.t("scene.drop_action"))
        }
        ESCAPE_CRATE -> escape(m, k)
    }
}

/** The first door unlocked on a wagon puts D3 crates beside it, by that door (p.84). */
private fun GameState.unlock(m: ModelState, door: SceneMarker, rng: Rng) {
    door.open = true
    note(Tr.t("log.scene.unlocked", "m" to name(m), "n" to door.wagon))
    val other = scene.markers.any { it !== door && it.kind == SceneMarkerKind.DOOR && it.wagon == door.wagon && it.open }
    if (!other) {
        val n = (d6(m.side, rng) + 1) / 2
        val from = scene.markers.count { it.kind == SceneMarkerKind.CRATE }
        crateRow(door, n).forEachIndexed { i, p -> scene.markers += sceneMarker(SceneMarkerKind.CRATE, from + i + 1, Pt.centreOf(p)).also { it.wagon = door.wagon } }
        note(DETAIL + Tr.t("log.scene.crates_out", "n" to n, "w" to door.wagon))
    }
    if (scene.claims.getOrPut(m.id) { HashSet() }.let { it.add(door.wagon); it.size } == 2) deed(m.side, "No Stone Left Unturned", m)
}

/** Where the [n] crates of the wagon behind [door] stand: along its side, the nearest places to the door first, clear of the models there if it can be. */
private fun GameState.crateRow(door: SceneMarker, n: Int): List<Pos> {
    val w = board.wagons[door.wagon - 1]; val by = door.cells
    val along = by.map { it.y }.distinct().size > 1      // the wall runs up and down the table
    val row = if (along) (w.cells.minOf { it.y }..w.cells.maxOf { it.y }).map { Pos(by[0].x, it, by[0].up) } else (w.cells.minOf { it.x }..w.cells.maxOf { it.x }).map { Pos(it, by[0].y, by[0].up) }
    fun taken(p: Pos) = models.any { it.onTable && it.pos.up == p.up && Geometry.edgeDistance(it.at, rad(it), 0.0, Pt.centreOf(p), Geometry.radius(MARKER_MM), 0.0) <= 0.0 }
    val open = row.filter { it in board.levels(it.x, it.y) && board.passable(it) && board.standableAt(it) && standing(it) == door.height }
        .sortedWith(compareBy({ taken(it) }, { door.at.distTo(Pt.centreOf(it)) }, { it.y }, { it.x })).ifEmpty { by }
    return (0 until n).map { open[it % open.size] }
}

/** Escape With The Crate (p.85): the model and the crate leave; it stays part of its Warband for Morale, so it is neither Out of Action nor a loss. */
private fun GameState.escape(m: ModelState, k: SceneMarker) {
    val s = m.side; val behind = Geometry.overlapped(m.at, rad(m)).all { Deployment.inZone(this, 1 - s, it) }
    k.gone = true; k.carrier = -1; scene.escaped[s]++
    m.escaped = true
    note(Tr.t("log.scene.escaped", "m" to name(m), "n" to k.number))
    if (behind) deed(s, "Over the Enemy Line", m)
    if (scene.escaped[s] == 2) deed(s, "Supply Run", m)
    endAct(EndReason.RULE, Tr.t("scene.escape_action"))
    m.pos = Pos(-1, -1)
    checkElimination()
}

// ---------- the Gun Battery (p.84) ----------

/** The gun on the train: no side's, so any model within 1" that has not moved fires it, as often as there are models to. */
val GameState.Battery.anyones: Boolean get() = owner == NEUTRAL
internal fun GameState.Battery.mannedBy(s: Int) = anyones || owner == s

/** The weapon of a shot with [b]. */
internal fun GameState.shotOf(b: GameState.Battery): WeaponDef = data.weapon(if (b.anyones) tc.engine.data.TRAIN_GUN else tc.engine.data.BATTERY_SHOT + batteries.indexOf(b))

// ---------- Victory Points and Glorious Deeds (p.85) ----------

/** The top of the embankments and of the bridge between them: not the wagons' roofs, which are the wagons. */
private fun GameState.trackBed(): Set<Pos> = scene.trackBed ?: run {
    val b = board; val ws = b.wagons.flatMapTo(HashSet()) { it.cells }
    val bank = b.features.filter { it.dress == Dress.EMBANKMENT }.flatMap { it.cells }
    val bridge = b.features.filter { f -> f.dress != Dress.WAGON && f.cells.any { c -> c.up == 1 && ws.any { it.up == 1 && cheb(it, c) == 1 } } }.flatMap { f -> f.cells.filter { it.up == 1 } }
    (bank + bridge).filterTo(HashSet()) { it !in ws }.also { scene.trackBed = it }
}
private fun GameState.holdsHill(m: ModelState): Boolean =
    m.onTable && m.pos in trackBed() && board.wagons.any { w -> w.cells.any { Geometry.baseToCell(m.at, rad(m), it) <= 3 + Geometry.EPS } }

/** King of the Hill (V, p.85): [m] ends its Activation on an embankment or the bridge, within 3" of a wagon, three Activations running. */
internal fun GameState.trainActivationEnd(m: ModelState) {
    if (scenario.rules.crates == null) return
    settleCrates()
    val run = if (holdsHill(m)) (scene.onHill[m.id] ?: 0) + 1 else 0
    scene.onHill[m.id] = run
    if (run == 3) deed(m.side, "King of the Hill", m)
}

/** Meat-Grinder (p.85): the shot itself took the enemy Out of Action, not a Fall after it. */
internal fun GameState.trainKill(a: ModelState, w: WeaponDef, t: ModelState) { if (t.side != a.side && batteryOf(w)?.anyones == true) deed(a.side, "Meat-Grinder", a) }

/** The end of the game (p.85): VP for the crates each side drew from, destroyed and escaped with. */
internal fun GameState.scoreCrates() {
    val r = scenario.rules.crates ?: return
    for (s in 0..1) for ((n, each, key) in listOf(Triple(scene.drawn[s], r.drawnVp, "log.scene.drawn_vp"), Triple(scene.destroyed[s], r.destroyedVp, "log.scene.destroyed_vp"), Triple(scene.escaped[s], r.escapedVp, "log.scene.escaped_vp")))
        if (n > 0) { vp[s] += n * each; note(Tr.t(key, "side" to side(s), "n" to n, "vp" to n * each)) }
}

// ---------- the AI ----------

private const val VP = 12.0
private fun GameState.canScore(s: Int, d: String) = d in scenario.deedVp && d !in deeds[s]

/** King's moves from [p] to the nearest edge of the zone on the left or the right of the table. */
private fun Board.zoneEdgeSteps(p: Pos, left: Boolean): Int {
    val inner = if (left) fieldLeft + zoneDepth - 1 else fieldRight - zoneDepth + 1
    val back = Math.abs(if (left) p.x - fieldLeft else fieldRight - p.x); val side = maxOf(0, if (left) p.x - inner else inner - p.x)
    return minOf(back, maxOf(side, minOf(p.y, height - 1 - p.y)))
}
/** The way out for a carrier of side [s] at [p]: its own zone, or the enemy's when that is well nearer. */
private fun GameState.wayOut(s: Int, p: Pos): Int = minOf(board.zoneEdgeSteps(p, leftSide == s), board.zoneEdgeSteps(p, leftSide != s) + 4)

/** How many more Activations [m] needs to escape from where it stands; the rest of this one counts if it has not moved. */
private fun GameState.turnsOut(m: ModelState): Int {
    val move = moveStat(m).coerceAtLeast(1); val far = wayOut(m.side, m.pos)
    val now = if (m.id == active?.id && !act.movedOrCharged && !act.dashed) move else 0
    return maxOf(0, far - now + move - 1) / move
}
private fun GameState.escapeVp(m: ModelState): Double = (scenario.rules.crates!!.escapedVp + (if (canScore(m.side, "Supply Run") && scene.escaped[m.side] == 1) scenario.deedVp.getValue("Supply Run") else 0)) * VP

/** What the AI wants of the train ([goals]): a carrier the way out; the others a wagon still locked or a loose crate, one model for each. */
internal fun GameState.trainGoals(m: ModelState): List<Goal> {
    if (!m.onTable) return emptyList()
    if (carriedBy(m) != null) return listOf(Goal(3 * escapeVp(m)) { p -> wayOut(m.side, p) })
    val left = maxTurns - turn; val friends = models.filter { it !== m && it.side == m.side && it.onTable && it.status == Status.ACTIVE && carriedBy(it) == null }
    val opened = scene.markers.filter { it.kind == SceneMarkerKind.DOOR && it.open }.map { it.wagon }.toSet()
    val reach = 1 + rad(m) + Geometry.radius(MARKER_MM)
    return scene.markers.mapNotNull { k ->
        val worth = if (k.kind == SceneMarkerKind.DOOR && k.wagon !in opened) (if (left > 0) 2.5 * VP else VP) else if (k.loose) (if (left > 0) 2.5 * VP else 1.5 * VP) else return@mapNotNull null
        val mine = k.steps(m.pos); val nearer = friends.count { k.steps(it.pos) < mine }
        Goal(worth * (if (nearer == 0) 1.0 else 0.4)) { p -> if (k.at.distTo(Pt.centreOf(p)) <= reach && Math.abs(board.heightAt(p) - k.height) <= 1) 0 else maxOf(1, k.steps(p) - 1) }
    }
}

/** What one of the train's ACTIONS is worth to the AI, before the chance of it; 0: not worth an ACTION. */
internal fun GameState.trainWorth(m: ModelState, a: Action.Cast): Double {
    val r = scenario.rules.crates!!; val k = markerOf(a)!!; val s = m.side; val left = maxTurns - turn
    return when (a.spell) {
        UNLOCK_WAGON -> {
            val fresh = scene.markers.none { it.kind == SceneMarkerKind.DOOR && it.wagon == k.wagon && it.open }
            val second = canScore(s, "No Stone Left Unturned") && scene.claims[m.id].let { it != null && it.isNotEmpty() && k.wagon !in it }
            (if (fresh) (if (left > 0) 2 * VP else VP) else 0.0) + (if (second) VP * scenario.deedVp.getValue("No Stone Left Unturned") else 0.0)
        }
        // worth less with every Turn on the way, in which it cannot fight and may be caught
        CARRY_CRATE -> turnsOut(m).let { n -> if (n > left) 0.0 else (1..n).fold(escapeVp(m)) { v, _ -> v * 0.8 } }
        DESTROY_CRATE -> r.destroyedVp * VP
        DRAW_SUPPLIES -> r.drawnVp * VP + 4.0
        DROP_CRATE -> if (a.targetId < 0 && turnsOut(m) > left && left > 0) 3.0 else 0.0
        // the last model on the table stays: with none left the enemy wins at once (p.85)
        ESCAPE_CRATE -> if (models.any { it !== m && it.side == s && it.onTable }) escapeVp(m) + VP else 0.0
        else -> 0.0
    }
}

/** What taking [t] Out of Action with [w] is worth beside the model itself: the crate it carries, and Meat-Grinder. */
internal fun GameState.trainKillWorth(a: ModelState, w: WeaponDef, t: ModelState): Double =
    (if (carriedBy(t) != null) 1.5 * VP else 0.0) + (if (batteryOf(w)?.anyones == true && canScore(a.side, "Meat-Grinder")) VP * scenario.deedVp.getValue("Meat-Grinder") else 0.0)
