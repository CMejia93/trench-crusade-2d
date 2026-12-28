package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import tc.engine.i18n.NameKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.HashSet
import tc.engine.platform.Math
import tc.engine.platform.concurrentMap

// SCENARIOS-23: the markers of III (Reliquaries, Rulebook p.81) and VII (Supply Caches, p.89): where they stand, the ACTIONS taken with them, the Victory
// Points and the Glorious Deeds they give. A scenario ACTION is an [Action.Cast] whose `cmd` starts with the marker's place in [SceneState.markers].

private val DETAIL = tc.engine.play.LogText.DETAIL
private fun side(s: Int) = 'A' + s

/** The Claim Reliquary ACTION (Rulebook p.81): `cmd` is the marker. */
const val CLAIM_RELIC = "claim-reliquary"
/** An attack on a Supply Cache (Rulebook p.89): `cmd` is the marker and the weapon's id. */
const val DESTROY_CACHE = "destroy-cache"
/** SCENARIOS-28 (X, Rulebook p.94): the same with a Gas Cloud Marker as the target of a weapon with BLAST or FIRE. */
const val EXPLODE_CLOUD = "explode-cloud"
/** The attacks on a marker: part of a Shoot or a Fight ACTION. */
internal val MARKER_ATTACKS = setOf(DESTROY_CACHE, EXPLODE_CLOUD)
/** The label of an attack on a cache for [fixedTestParts]. */
internal const val CACHE_ATTACK = "SUPPLY CACHE"

/** The size of a marker, for what is measured to its edge: the book prints none, so a round token of 25mm. */
const val MARKER_MM = 25

@Serializable enum class SceneMarkerKind {
    RELIC, CACHE,
    /** SCENARIOS-24: a Mine Marker ([MineMarker]), for the views only: the game keeps them with the mines ([GameState.mines]). */
    MINE,
    /** SCENARIOS-25 (V, Rulebook p.84): a wagon's door, numbered by its wagon; a Supply Crate; and, for the views only, the Gun Battery on the middle wagon. */
    DOOR, CRATE, GUN,
    /** SCENARIOS-27 (VIII, Rulebook p.91): an Ichor Pit, and Ichor Samples outside one: a pile on the ground or what a model carries. */
    PIT, SAMPLE,
    /** SCENARIOS-28 (X, Rulebook p.94-95): a Gas Cloud Marker, a Bunker Marker, and a Demo Charge placed on the Bunker of its number. */
    CLOUD, BUNKER, CHARGE,
}

/**
 * A marker of the scenario on the table, its middle on [at]. [number]: the one printed on it, from 1. [lasts]: the Turn at whose end it is removed (0: none).
 * [height]: the inches it stands at ([sceneMarker]).
 */
class SceneMarker(val kind: SceneMarkerKind, val number: Int, at: Pt, val lasts: Int, height: Double) {
    var at: Pt = at; private set
    var height: Double = height; private set
    /** The cells its middle touches: four on a corner (the Reliquaries), two on an edge, one inside a cell; so it is as near and as high from either side of the table (SIM-63). */
    var cells: List<Pos> = touched(at); private set
    /** SCENARIOS-25: it is put down at [to], [h]" up. */
    internal fun place(to: Pt, h: Double) { at = to; height = h; cells = touched(to) }
    /** King's moves from cell [p] to the nearest of [cells]. */
    fun steps(p: Pos): Int = cells.minOf { cheb(p, it) }
    /** Removed from the battlefield: a Reliquary whose Turns are over, a cache that is destroyed. */
    var gone = false
    /** The side that has claimed it this Turn; -1 for none. */
    var claimedBy = -1
    /** SCENARIOS-25: the id of the model that carries it; -1: it lies on the table. */
    var carrier = -1
    /** V: the wagon a door is on, or a crate still stands beside; 0 for none. */
    var wagon = 0
    /** V: a door that is unlocked. */
    var open = false
    /** VIII: how many Ichor Sample Markers are in a pit, in a pile or on a model. */
    var count = 0
    /** X: the id of the model that placed a Demo Charge; -1 for every other marker. */
    var setter = -1
}

internal fun touched(at: Pt): List<Pos> {
    fun along(v: Int, c: Int) = if (Math.floorMod(v, Geometry.UNIT) == 0) listOf(c - 1, c) else listOf(c)
    return along(at.y, at.cell.y).flatMap { y -> along(at.x, at.cell.x).map { x -> Pos(x, y, at.up) } }
}

/** A marker put on the table of this game, at the height of the lowest cell its middle touches: beside a wall, not on top of it, so a model can walk up to it (SIM-63). */
internal fun GameState.sceneMarker(kind: SceneMarkerKind, number: Int, at: Pt, lasts: Int = 0) = SceneMarker(kind, number, at, lasts, touched(at).minOf { standing(it) })

/** The marker an [Action.Cast] of this file is about. */
fun GameState.markerOf(a: Action.Cast): SceneMarker? = scene.markers.getOrNull(a.cmd.substringBefore(':').toIntOrNull() ?: -1)

/** The weapon of an attack on a cache or a Gas Cloud; null for every other ACTION. */
internal fun GameState.cacheWeapon(m: ModelState, a: Action): WeaponDef? =
    if (a !is Action.Cast || a.spell !in MARKER_ATTACKS) null else a.cmd.substringAfter(':').let { id -> data.weaponsOf(m.def).firstOrNull { it.id == id } ?: data.weapon(id) }

/** Inches from the base of [m] to the edge of marker [k], height included. */
fun GameState.markerGap(m: ModelState, k: SceneMarker): Double =
    Geometry.edgeDistance(m.at, rad(m), standing(m.pos, m), k.at, Geometry.radius(MARKER_MM), k.height)
private fun GameState.byMarker(m: ModelState, k: SceneMarker) = markerGap(m, k) <= 1 + Geometry.EPS

// ---------- setting them up ----------

/** Where [r] stands on [b]: the book's map is the battlefield without the rim and the parapets ([Maps.toBoard]). */
internal fun relicPoint(b: Board, r: Relic) = Pt((b.fieldLeft + r.x + (if (r.x >= b.zoneDepth) b.parapet else 0)) * Geometry.UNIT, r.y * Geometry.UNIT)

internal fun GameState.placeRelics() {
    scenario.rules.relics.forEachIndexed { i, r -> scene.markers += sceneMarker(SceneMarkerKind.RELIC, i + 1, relicPoint(board, r), r.lasts) }
}

/** Why the Reliquaries of [r] cannot stand on [l]: the text's key, "" when they can. Kept for each table: the lists of tables ask again and again. */
private val relicChecks = concurrentMap<MapLayout, String>()

/** Why the Reliquaries of [r] cannot stand on [l]: a model must be able to walk up to each and claim it, on any base up to 40mm (SCENARIOS-31); null when it can. */
internal fun relicMisfit(l: MapLayout, r: ScenarioRules): String? {
    if (relicChecks.size > 60) relicChecks.clear()   // the map builder makes a new layout at every change
    val why = relicChecks.getOrPut(l) {
        val b = Maps.board(l)
        fun blocked(x: Relic) = touched(relicPoint(b, x)).any { !b.inBounds(it) || !b.passable(it) || b.dangerous(it) }
        if (r.relics.any(::blocked)) "scenario.relic_blocked" else if (relicsOutOfReach(b, r, 40).isNotEmpty()) "scenario.relic_out_of_reach" else ""
    }
    return if (why.isEmpty()) null else Tr.t(why)
}

/**
 * SCENARIOS-31, Rulebook p.81: the Reliquaries of [r], by number, that a base of [mm] cannot claim: it has no room to stand within 1" of one, or cannot walk there from both
 * Deployment Zones, over nothing higher than 1" or by a ladder, and round what is Dangerous.
 */
internal fun relicsOutOfReach(b: Board, r: ScenarioRules, mm: Int): Set<Int> {
    val map = b.clearanceFor(mm); val rad = Geometry.radius(mm)
    val spots = r.relics.map { x ->
        val at = relicPoint(b, x); val h = touched(at).minOf { b.heightAt(it) }.toDouble()
        (at.cell.y - 4..at.cell.y + 3).flatMap { y -> (at.cell.x - 4..at.cell.x + 3).map { Pos(it, y) } }.filter { b.inBounds(it) }.flatMap { b.levels(it.x, it.y) }
            .filter { p -> map.stopsIn(p) && map.spots(p).any { map.canStop(it) && Geometry.edgeDistance(it, rad, map.height(p).toDouble(), at, Geometry.radius(MARKER_MM), h) <= 1 + Geometry.EPS } }.toSet()
    }
    if (spots.any { it.isEmpty() }) return spots.indices.filter { spots[it].isEmpty() }.map { it + 1 }.toSet()
    fun walks(p: Pos) = b.onBattlefield(p) && b.passable(p) && !b.dangerous(p) && b.obstacleAt(p) <= 1 && map.passesIn(p)
    val out = HashSet<Int>()
    for (zone in listOf(b.fieldLeft until b.fieldLeft + b.zoneDepth, b.fieldRight + 1 - b.zoneRight..b.fieldRight)) {
        val seen = HashSet<Pos>(); val todo = ArrayDeque<Pos>()
        for (x in zone) for (y in 0 until b.height) Pos(x, y).let { if (walks(it)) { seen += it; todo += it } }
        while (todo.isNotEmpty()) {
            val c = todo.removeFirst()
            for (n in b.neighbors(c)) if (n !in seen && walks(n) && (Math.abs(map.height(n) - map.height(c)) <= 1 || c in b.ladders || n in b.ladders) && map.passesBetween(c, n)) { seen += n; todo += n }
        }
        spots.forEachIndexed { i, s -> if (s.none { it in seen }) out += i + 1 }
    }
    return out
}

private fun apart(a: Pt, b: Pt): Double = Math.hypot((a.x - b.x) / 100.0, (a.y - b.y) / 100.0)

/**
 * The cells a Supply Cache may stand on, whatever caches are there already (Rulebook p.89): more than 6" from the edge of the battlefield, more than 1" from Impassable
 * terrain, not within 12" of the attacker's Deployment Zone. Measured to the middle of the marker, which stands on ground a model can walk up to.
 */
private fun GameState.cacheGround(): List<Pos> {
    val b = board
    val blocked = (0 until b.width).flatMap { x -> (0 until b.height).map { Pos(x, it) } }.filter { !b.passable(it) }
    val left = Deployment.isLeft(this, scene.attacker)
    val line = if (left) b.fieldLeft + b.zoneDepth else b.fieldRight + 1 - b.zoneRight
    return (0 until b.height).flatMap { y -> (b.fieldLeft..b.fieldRight).map { Pos(it, y) } }.filter { c ->
        val x = c.x + 0.5; val y = c.y + 0.5
        minOf(minOf(x - b.fieldLeft, b.fieldRight + 1 - x), minOf(y, b.height - y)) > 6 && (if (left) x - line else line - x) > 12 &&
            b.passable(c) && !b.dangerous(c) && b.heightAt(c) <= 1 && b.deckOver(c) == null &&
            blocked.none { q -> Geometry.baseToCell(Pt.centreOf(c), 0.0, q) <= 1 + Geometry.EPS }
    }
}

/** The cells of [ground] the next cache may go on: more than 6" from every marker [placed], and no second one in the defender's Deployment Zone. */
private fun GameState.cacheCells(ground: List<Pos>, placed: List<Pt>): List<Pos> {
    val d = 1 - scene.attacker
    val full = placed.any { Deployment.inZone(this, d, it.cell) }
    return ground.filter { c -> placed.none { apart(it, Pt.centreOf(c)) <= 6 + Geometry.EPS } && !(full && Deployment.inZone(this, d, c)) }
}

/** How many more caches fit after [placed], put down row by row. */
private fun GameState.cacheRoom(ground: List<Pos>, placed: List<Pt>, want: Int): Int {
    val all = ArrayList(placed); var n = 0
    while (n < want) { val c = cacheCells(ground, all).firstOrNull() ?: break; all += Pt.centreOf(c); n++ }
    return n
}

/** The players set up the Supply Caches one at a time, the defender first (Rulebook p.89). Only cells that leave room for the rest are offered, while there are any. */
internal fun GameState.placeCaches(rng: Rng, chooser: (side: Int) -> ((CellCard) -> Pos)?) {
    val ground = cacheGround(); val total = scenario.rules.caches
    for (k in 1..total) {
        val placed = scene.markers.map { it.at }
        val open = cacheCells(ground, placed)
        if (open.isEmpty()) { note(DETAIL + Tr.t("log.scene.no_cache_room")); return }
        val cells = open.filter { cacheRoom(ground, placed + Pt.centreOf(it), total - k) == total - k }.ifEmpty { open }
        val s = if (k % 2 == 1) 1 - scene.attacker else scene.attacker
        val best = aiCacheCell(s, cells, rng)
        val card = CellCard(models.first { it.side == s }, Tr.t("scene.cache_title", "k" to k, "n" to total), Tr.t("scene.cache_ask"), cells, best)
        val at = chooser(s)?.invoke(card)?.takeIf { it in cells } ?: best
        scene.markers += sceneMarker(SceneMarkerKind.CACHE, k, Pt.centreOf(at))
        note(DETAIL + Tr.t("log.scene.cache_placed", "side" to side(s), "k" to k, "x" to at.x, "y" to at.y))
    }
}

/** The AI's place for a cache: the defender's far from the attacker and behind cover from it, the attacker's near its own side and in the open. */
private fun GameState.aiCacheCell(s: Int, cells: List<Pos>, rng: Rng): Pos {
    val toward = if (Deployment.isLeft(this, scene.attacker)) -1 else 1
    val mine = if (s == scene.attacker) 1.0 else -1.0
    return cells.maxBy { c ->
        val sheltered = (1..2).any { k -> Pos(c.x + toward * k, c.y).let { p -> board.inBounds(p) && board.at(p).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL } } }
        mine * (toward * c.x * 0.5 - (if (sheltered) 3.0 else 0.0)) + rng.nextInt(1000) / 500.0
    }
}

// ---------- the ACTIONS ----------

/** The Reliquaries [m] can claim now: within 1" and not claimed this Turn (Rulebook p.81). */
internal fun GameState.claimable(m: ModelState): List<Int> =
    if (scenario.rules.relics.isEmpty()) emptyList() else scene.markers.indices.filter { i -> scene.markers[i].let { it.kind == SceneMarkerKind.RELIC && !it.gone && it.claimedBy < 0 && byMarker(m, it) } }

/** The Success Roll of a scenario ACTION, which is not Risky: a Failure only wastes the ACTION. [what], [step] and [done]: its title, its line and its result in the roll's words. */
internal fun GameState.taskRoll(m: ModelState, a: Action.Cast, what: String, step: String, done: String, rng: Rng): Boolean {
    val dice = testDice(m, blessRoll(m, actionRoll(m, a)!!.net, false, what), false, what)
    val swapped = taediumSwap(m, what, dice)
    val rolled = successDice(m.side, dice, rng)
    val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
    taediumOutcome(m, swapped, ok)
    emit("$what - ${markerOf(a)!!.number}", m, null, listOf(successStep(step, dice, rolled)), if (ok) done else "NOTHING HAPPENS", if (ok) Tone.GOOD else Tone.BAD, success = true)
    if (!ok) lanxFail(m)
    return ok
}

/** The Claim Reliquary ACTION: a Success Roll that is not Risky; on a Success the Reliquary is claimed for the rest of the Turn (Rulebook p.81). */
internal fun GameState.claimRelic(m: ModelState, a: Action.Cast, rng: Rng) {
    val k = markerOf(a)!!
    if (!taskRoll(m, a, "CLAIM RELIQUARY", "CLAIM", "CLAIMED", rng)) { note(DETAIL + Tr.t("log.scene.claim_fails", "m" to name(m), "n" to k.number)); return }
    k.claimedBy = m.side
    note(Tr.t("log.scene.claimed", "m" to name(m), "n" to k.number, "side" to side(m.side)))
    if (scene.claims.getOrPut(m.id) { HashSet() }.let { it.add(k.number); it.size } == 2) deed(m.side, "Relic Hunter")
}

/**
 * The attacks [m] can make on a Supply Cache now (Rulebook p.89): a Ranged Attack with a HEAVY weapon, as part of a Shoot ACTION, or a Melee Attack with any weapon
 * within 1", as part of a Fight ACTION; the ACTIONS are open by the same rules as against an enemy, which a Fight here does not need within 1". SCENARIOS-28: on a Gas
 * Cloud (p.94) the same with a weapon that has BLAST or FIRE, whatever it is.
 */
internal fun GameState.cacheAttacks(m: ModelState): List<Action.Cast> {
    if (scene.markers.none { !it.gone && (it.kind == SceneMarkerKind.CACHE || it.kind == SceneMarkerKind.CLOUD) }) return emptyList()
    val gas = scenario.rules.caches == 0; val spell = if (gas) EXPLODE_CLOUD else DESTROY_CACHE; val target = if (gas) SceneMarkerKind.CLOUD else SceneMarkerKind.CACHE
    val out = ArrayList<Action.Cast>()
    val guns = if (enemiesOf(m).any { near(it, m) }) emptyList() else openGuns(m, false).filter { if (gas) explodesClouds(m, it) else "HEAVY" in it.tags }
    val blades = if (act.fought || act.shotNonAssault || act.harrowFoes.isNotEmpty()) emptyList() else
        fightWeapons(m).filter { it.kind == WeaponKind.MELEE && it.id != "trample" && it.id != "de-coronate" && copiesLeft(m, it) > 0 && (!gas || explodesClouds(m, it)) }.distinctBy { it.id }
    if (guns.isEmpty() && blades.isEmpty()) return out
    scene.markers.forEachIndexed { i, k ->
        if (k.kind != target || k.gone) return@forEachIndexed
        val gap = markerGap(m, k)
        if (gap <= 1 + Geometry.EPS) for (w in blades) out += Action.Cast(spell, cmd = "$i:${w.id}")
        for (w in guns) if (w.range != null && gap <= w.range + Geometry.EPS && gap >= minRange(w) && seesPoint(m, k.at.cell)) out += Action.Cast(spell, cmd = "$i:${w.id}")
    }
    return out
}

/** The attack of [m] with [w] on cache [k]: a small target that Cover protects from a Ranged Attack, and nothing else of its own. */
internal fun GameState.cacheContext(m: ModelState, w: WeaponDef, k: SceneMarker): tc.engine.rules.AttackContext {
    val c = k.at.cell; val ranged = w.kind == WeaponKind.RANGED
    val cover = ranged && (board.onCover(m.pos, c, MARKER_MM) || Sight.coverCached(board, m.at, standing(m.pos, m), baseMm(m), k.at, standing(c), MARKER_MM, heightMm(m), 0))
    return pointContext(m, w, c).copy(targetInCover = cover, offHand = !ranged && fightOffHand(m, w), attackerDown = m.status == Status.DOWN)
}

/** Greek Fire and other attacks without a Success Roll cannot miss a cache in their reach. */
private fun GameState.neverMisses(w: WeaponDef, spec: tc.engine.dice.AttackSpec) = spec.autoHit || w.id == "flame-cannon"

/** The dice of an attack on a cache, for its button; null when it needs no roll. */
internal fun GameState.cacheRoll(m: ModelState, a: Action.Cast): ActionRoll? {
    val k = markerOf(a) ?: return null; val w = cacheWeapon(m, a)!!
    val r = cache.get(cacheContext(m, w, k)).first
    if (neverMisses(w, r.spec)) return null
    val parts = r.lines.filter { it.phase == tc.engine.rules.Phase.HIT }.mapNotNull { l -> l.line.amount?.let { l.line.label to it } }
    val rest = r.spec.hitNet - parts.sumOf { it.second }
    val risky = "RISKY" in w.tags
    val gas = a.spell == EXPLODE_CLOUD
    return ActionRoll(castLabel(a), parts + (if (rest != 0) listOf(Tr.t("scene.other_dice") to rest) else emptyList()), risky, Tr.t(if (gas) "scene.explode_pass" else "scene.destroy_pass", "n" to k.number),
        if (risky) Tr.t("preview.nothing_happens_and_the_activation") else Tr.t(if (gas) "scene.explode_fail" else "scene.destroy_fail"), Tr.t("deed.source.page", "page" to if (gas) 94 else 89), CACHE_ATTACK)
}

/** How many attacks one use of [w] makes: AUTOMATIC and CLEAVE count as against a model, all at the same cache. */
internal fun GameState.cacheShots(m: ModelState, w: WeaponDef): Int = if (extraArm(m)) 1 else if (w.kind == WeaponKind.RANGED) autoCount(w) else cleaveCount(w, m)

internal fun GameState.attackCache(m: ModelState, a: Action.Cast, rng: Rng) {
    val k = markerOf(a)!!; val w = cacheWeapon(m, a)!!; val shown = Names.show(NameKind.WEAPON, w.id, w.name)
    val ctx = cacheContext(m, w, k)      // before the ACTION is counted: the Off-Hand attack is known by what came before it
    if (w.kind == WeaponKind.RANGED) countShot(m, w) else { countFight(m, w); m.divingBonus = false }
    val gas = k.kind == SceneMarkerKind.CLOUD
    note(Tr.t(if (gas) "log.scene.attacks_cloud" else "log.scene.attacks_cache", "m" to name(m), "weapon" to shown, "n" to k.number))
    val sure = neverMisses(w, cache.get(ctx).first.spec)
    for (i in 1..cacheShots(m, w)) {
        if (over || k.gone || !m.alive || act.ended) break
        if (sure) emitMotion(Motion.Strike(m.id, Motion.Strike.POINT, w.name, w.kind == WeaponKind.RANGED, "HIT", Status.ACTIVE, FxStyle.of(w), w.id, landedAt = k.at.cell))
        if (sure || attackPoint(m, k.at.cell, w, ctx, Tr.t(if (gas) "card.scene.cloud_title" else "card.scene.cache_title", "weapon" to shown, "n" to k.number), rng)) { if (gas) explodeCloud(k, m, rng) else destroyCache(m, k) }
        else if (!k.gone) note(DETAIL + Tr.t(if (gas) "log.scene.cloud_stands" else "log.scene.cache_stands", "n" to k.number))
    }
    if ("RELOAD" in w.tags && !act.ended) { endAct(EndReason.RELOAD, w.name); note(DETAIL + Tr.t("log.attacks.must_reload_activation_ends", "m" to name(m))) }
}

private fun GameState.destroyCache(m: ModelState, k: SceneMarker) {
    k.gone = true
    note(Tr.t("log.scene.cache_destroyed", "m" to name(m), "n" to k.number))
    if (m.side != scene.attacker) return
    if (enemiesOf(m).any { near(it, m) }) deed(m.side, "Daring Raid")
    if (scene.claims.getOrPut(m.id) { HashSet() }.let { it.add(k.number); it.size } == 2) deed(m.side, "Rampage")
}

// ---------- Victory Points and Glorious Deeds ----------

/** III (Rulebook p.81), the end of a Turn: VP for the Reliquaries claimed; then they can be claimed again, and those whose time is up are removed. */
internal fun GameState.scoreClaims() {
    val r = scenario.rules
    if (r.relics.isEmpty()) return
    val here = scene.markers.filter { !it.gone }
    for (s in 0..1) {
        val n = here.count { it.claimedBy == s }
        val gain = if (turn >= maxTurns) n * r.lastClaimVp else minOf(n * r.claimVp, r.claimMax)
        if (gain > 0) { vp[s] += gain; note(Tr.t("log.scene.claims_vp", "side" to side(s), "n" to n, "vp" to gain)) }
    }
    for (k in here) {
        k.claimedBy = -1
        if (k.lasts in 1..turn) { k.gone = true; note(DETAIL + Tr.t("log.scene.relic_removed", "n" to k.number)) }
    }
}

/** VII (Rulebook p.90), the end of the game: the attacker's VP for the caches destroyed, the defender's for those left, and each side's for the enemies Out of Action. */
internal fun GameState.scoreRaid() {
    val r = scenario.rules
    fun score(s: Int, n: Int, each: Int, key: String) { if (n * each > 0) { vp[s] += n * each; note(Tr.t(key, "side" to side(s), "n" to n, "vp" to n * each)) } }
    if (r.caches > 0) {
        val left = scene.markers.count { !it.gone }
        score(scene.attacker, scene.markers.size - left, r.cacheVp, "log.scene.caches_vp")
        score(1 - scene.attacker, left, r.cacheKeptVp, "log.scene.caches_kept_vp")
        if (left >= 3) deed(1 - scene.attacker, "Save the Supplies!")
    }
    if (r.outVp > 0) for (s in 0..1) score(s, models.count { it.side != s && it.status == Status.OUT && !it.freed }, r.outVp, "log.scene.out_vp")
}

/** The deeds of III and VII for an enemy [t] that [a] has caused to be taken Out of Action; it still stands where it fell. */
internal fun GameState.markerKill(a: ModelState, t: ModelState) {
    if (!scenario.rules.hasMarkers || t.side == a.side) return
    if (a.enemyKills >= 3) deed(a.side, "Blood Sacrifice")
    if (scene.markers.any { it.kind == SceneMarkerKind.RELIC && !it.gone && byMarker(t, it) }) deed(a.side, "Protect the Relic")
    if (scene.attacker == t.side && Geometry.overlapped(t.at, rad(t)).any { Deployment.inZone(this, a.side, it) }) deed(a.side, "Stop Them!")
}

/** Implacable Control (III, Rulebook p.81): [m] ends its Activation within 1" of Reliquary 5 or 6 in three Turns running. */
internal fun GameState.guardRelic(m: ModelState) {
    if ("Implacable Control" !in scenario.deedVp || !m.onTable || scene.markers.none { !it.gone && it.number in 5..6 && byMarker(m, it) }) return
    val (last, run) = scene.guarding[m.id] ?: (0 to 0)
    if (last == turn) return
    val now = if (last == turn - 1) run + 1 else 1
    scene.guarding[m.id] = turn to now
    if (now == 3) deed(m.side, "Implacable Control")
}

/** SIM-61: whether [side] can still complete [deed]. */
private fun GameState.openDeed(side: Int, deed: String) = deed in scenario.deedVp && deed !in deeds[side]
private fun GameState.deedWorth(deed: String) = 12.0 * scenario.deedVp.getValue(deed)

/** SIM-61, Relic Hunter (III, Rulebook p.81): what it adds that [m], which has claimed one Reliquary, claims [k] too. */
private fun GameState.secondRelic(m: ModelState, k: SceneMarker): Double =
    if (openDeed(m.side, "Relic Hunter") && scene.claims[m.id].let { it != null && it.isNotEmpty() && k.number !in it }) deedWorth("Relic Hunter") else 0.0

/** SIM-61, Implacable Control (III, Rulebook p.81): what it adds that [m], by Reliquary 5 or 6 for one or two Turns running, stays there, while enough Turns are left for three. */
private fun GameState.keptWatch(m: ModelState, k: SceneMarker): Double {
    val (last, run) = scene.guarding[m.id] ?: return 0.0
    return if (k.number in 5..6 && openDeed(m.side, "Implacable Control") && last >= turn - 1 && run < 3 && run + maxTurns - last >= 3) deedWorth("Implacable Control") else 0.0
}

/**
 * SIM-61: the caches of VII and who of the defenders on the table looks after each: the nearest pairs first, one model to a cache and one cache to a model.
 */
private fun GameState.guards(): Map<SceneMarker, ModelState> {
    val mine = models.filter { it.side != scene.attacker && it.onTable && it.alive }
    val out = LinkedHashMap<SceneMarker, ModelState>()
    val pairs = scene.markers.filter { !it.gone }.flatMap { k -> mine.map { k to it } }.sortedWith(compareBy({ (k, d) -> k.steps(d.pos) }, { (_, d) -> d.id }, { (k, _) -> k.number }))
    for ((k, d) in pairs) if (k !in out && out.values.none { it === d }) out[k] = d
    return out
}

/** SIM-61: an attacker may be at cache [k] by the end of the next Turn: a Move and a Charge away. */
private fun GameState.inDanger(k: SceneMarker) = models.any { it.side == scene.attacker && it.onTable && it.alive && k.steps(it.pos) <= 2 * moveStat(it) }

/**
 * What the AI wants of the markers ([goals]): a Reliquary for the Turns it can still be claimed in, less when it is claimed; a cache to destroy, or to stand by.
 * [deeds] (SIM-61): only the Reliquaries it can claim, from the cells it can claim them on ([claimSpots]), what their deeds are worth, a HEAVY gun's cache from wherever it can fire at it, and one defender for each cache.
 */
internal fun GameState.markerGoals(m: ModelState, deeds: Boolean = true): List<Goal> {
    if (scenario.rules.crates != null) return trainGoals(m)
    if (scenario.rules.pits != null) return sampleGoals(m)
    if (scenario.rules.bunkers != null) return bunkerGoals(m)
    val r = scenario.rules; val here = scene.markers.filter { !it.gone }
    val more = deeds && m.onTable
    val guards = if (more && r.caches > 0 && m.side != scene.attacker) guards() else emptyMap()
    val guns = if (more && r.caches > 0 && m.side == scene.attacker) rangedWeapons(m).filter { "HEAVY" in it.tags && it.range != null } else emptyList()
    // on it: within 1", with the base in the middle of its cell
    val reach = 1 + rad(m) + Geometry.radius(MARKER_MM)
    return here.mapNotNull { k ->
        val spots = if (more && k.kind == SceneMarkerKind.RELIC) claimSpots(m, k).ifEmpty { return@mapNotNull null } else null
        val worth = if (k.kind == SceneMarkerKind.RELIC) {
            val turns = minOf((if (k.lasts > 0) k.lasts else maxTurns) - turn + 1, 2)
            // one model is enough for each: with a friend there already the others look for another
            val kept = models.any { it !== m && it.side == m.side && it.onTable && byMarker(it, k) }
            12.0 * r.claimVp * turns * (if (turn >= maxTurns) 2.0 else 1.0) * (if (k.claimedBy >= 0 || kept) 0.5 else 1.0) + (if (more) secondRelic(m, k) + keptWatch(m, k) else 0.0)
        } else if (m.side == scene.attacker) 12.0 * (r.cacheVp + r.cacheKeptVp)
        else if (guards[k] === m) 12.0 * (r.cacheVp + r.cacheKeptVp) + (if (inDanger(k)) 12.0 else 0.0) + (if (here.size == 3 && "Save the Supplies!" in scenario.deedVp) deedWorth("Save the Supplies!") else 0.0)
        else 12.0
        Goal(worth) { p -> if (if (spots != null) p in spots else apart(Pt.centreOf(p), k.at) <= reach || guns.any { firesAt(m, it, k, p) }) 0 else maxOf(1, k.steps(p) - 1) }
    }
}

/** SIM-61: the cells [m] has room on within 1" of Reliquary [k], height included: not the floor 3" above it, and none in a gap too narrow for its base. */
private fun GameState.claimSpots(m: ModelState, k: SceneMarker): Set<Pos> {
    val map = board.clearanceFor(baseMm(m), heightMm(m)); val out = HashSet<Pos>()
    for (y in k.at.cell.y - 4..k.at.cell.y + 3) for (x in k.at.cell.x - 4..k.at.cell.x + 3) if (board.inBounds(Pos(x, y))) for (p in board.levels(x, y))
        if (map.stopsIn(p) && Geometry.edgeDistance(map.spot(p), rad(m), standing(p, m), k.at, Geometry.radius(MARKER_MM), k.height) <= 1 + Geometry.EPS) out += p
    return out
}

/** SIM-61: [m] standing on [p] can fire the HEAVY gun [w] at cache [k], this Turn or the next: a gun it cannot fire after a Move is of no use where it moves to in the last one. */
private fun GameState.firesAt(m: ModelState, w: WeaponDef, k: SceneMarker, p: Pos): Boolean {
    if (turn >= maxTurns && p != m.pos && isHeavy(m, w)) return false
    val gap = Geometry.edgeDistance(if (p == m.pos) m.at else Pt.centreOf(p), rad(m), standing(p, m), k.at, Geometry.radius(MARKER_MM), k.height)
    return gap <= w.range!! + Geometry.EPS && gap >= minRange(w) && seesPoint(m, k.at.cell, p)
}

/** What claiming the Reliquary or destroying the cache of [a] is worth to the AI, before the chance of it; 0: not worth an ACTION. [deeds]: as in [markerGoals]. */
internal fun GameState.markerWorth(m: ModelState, a: Action.Cast, deeds: Boolean = true): Double {
    val r = scenario.rules
    if (a.spell == CLAIM_RELIC) {
        // SIM-61: past the most a side can score for them in a Turn a claim only keeps the other side from it
        val full = deeds && turn < maxTurns && scene.markers.count { !it.gone && it.claimedBy == m.side } * r.claimVp >= r.claimMax
        return (if (full) 0.0 else 12.0 * (if (turn >= maxTurns) r.lastClaimVp else r.claimVp)) + 6.0 + (if (deeds) secondRelic(m, markerOf(a)!!) else 0.0)
    }
    if (m.side != scene.attacker) return 0.0
    val p = cacheRoll(m, a)?.let { actionChance(m, it) } ?: 1.0
    var miss = 1.0
    repeat(cacheShots(m, cacheWeapon(m, a)!!)) { miss *= 1 - p }
    return 12.0 * (r.cacheVp + r.cacheKeptVp) * (1 - miss)
}

/** SIM-61: the VP of III and VII for an enemy [t] on [tPos] that [a] takes Out of Action, as [markerKill] and [scoreRaid] give them. */
internal fun GameState.markerKillVp(a: ModelState, t: ModelState, tPos: Pos): Int {
    val s = a.side; var n = scenario.rules.outVp
    if (a.enemyKills >= 2 && openDeed(s, "Blood Sacrifice")) n += scenario.deedVp.getValue("Blood Sacrifice")
    if (openDeed(s, "Protect the Relic") && tPos == t.pos && scene.markers.any { it.kind == SceneMarkerKind.RELIC && !it.gone && byMarker(t, it) }) n += scenario.deedVp.getValue("Protect the Relic")
    if (openDeed(s, "Stop Them!") && scene.attacker == t.side && Geometry.overlapped(if (tPos == t.pos) t.at else Pt.centreOf(tPos), rad(t)).any { Deployment.inZone(this, s, it) }) n += scenario.deedVp.getValue("Stop Them!")
    return n
}
