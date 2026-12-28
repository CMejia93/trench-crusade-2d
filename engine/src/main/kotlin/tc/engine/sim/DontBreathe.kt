package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.i18n.NameKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr

// SCENARIOS-28, X Don't Breathe (Rulebook p.94-95): the Gas Cloud Markers that the defender's mines leave and what makes them explode, the four Bunkers, the attackers' Demo
// Charges, the Victory Points and the Glorious Deeds. A cloud, a Bunker and a placed charge are [SceneMarker]s; the mines are IV's ([MineRules.gas]).

private val DETAIL = tc.engine.play.LogText.DETAIL
private fun side(s: Int) = 'A' + s

/** `cmd`: the Bunker the model is in contact with. */
const val PLACE_CHARGE = "place-demo-charge"
/** `cmd`: the charge the model has placed. */
const val DETONATE_CHARGE = "detonate-demo-charge"
/** The ACTIONS of X (p.95, "no Success Rolls are necessary"). */
val CHARGE_ACTIONS = setOf(PLACE_CHARGE, DETONATE_CHARGE)

// ---------- the Gas Clouds ----------

/** Models within this of a cloud's centre gain a Blood Marker (p.94). */
const val GAS_REACH = 6
/** Models within this of the marker are caught when it explodes (p.94). */
const val GAS_BURST = 3

private fun GameState.clouds(): List<SceneMarker> = if (scenario.rules.mines?.gas != true) emptyList() else scene.markers.filter { it.kind == SceneMarkerKind.CLOUD && (!it.gone || it === scene.bursting) }
/** Inches from the base of [m], on [p], to the centre of cloud [k], height included. */
internal fun GameState.cloudGap(m: ModelState, k: SceneMarker, p: Pos = m.pos): Double =
    Geometry.edgeDistance(if (p == m.pos) m.at else ptOf(m, p), rad(m), standing(p, m), k.at, 0.0, k.height)
/** [m], on [p], is within 6" of the centre of a Gas Cloud. */
internal fun GameState.inGas(m: ModelState, p: Pos = m.pos): Boolean = p.x >= 0 && clouds().any { cloudGap(m, it, p) <= GAS_REACH + Geometry.EPS }
/** [m], on [p], would be caught if a cloud near it exploded. */
internal fun GameState.byCloud(m: ModelState, p: Pos): Boolean = clouds().any { caughtBy(m, it, p) }
private fun GameState.caughtBy(m: ModelState, k: SceneMarker, p: Pos = m.pos) = cloudGap(m, k, p) - Geometry.radius(MARKER_MM) <= GAS_BURST + Geometry.EPS

/** The Blood Marker of a cloud: a GAS effect, so NEGATE GAS spares it (p.26). */
private fun GameState.breathes(m: ModelState) {
    if (negates(m, "GAS")) return
    val before = m.blood; addBlood(m, 1)
    if (m.blood > before) note(DETAIL + Tr.t("log.scene.gas_blood", "m" to name(m), "blood" to m.blood))
}

/** The Mine Marker [n] on [at] has gone off: a Gas Cloud Marker takes its place, and each model within 6" gains a Blood Marker (p.94). */
internal fun GameState.setUpCloud(n: Int, at: Pt) {
    val k = sceneMarker(SceneMarkerKind.CLOUD, n, at); scene.markers += k
    note(Tr.t("log.scene.cloud", "n" to n))
    for (m in models) if (m.onTable && cloudGap(m, k) <= GAS_REACH + Geometry.EPS) breathes(m)
}

/** [m] is Activated within 6" of the centre of a cloud: 1 Blood Marker, however many clouds there are (p.94). */
internal fun GameState.gasActivation(m: ModelState) { if (m.onTable && inGas(m)) breathes(m) }

/** The mines [here] that one step of [m] sets off, in the order the defender chooses for the live ones (p.94); the duds first, they do nothing. */
internal fun GameState.blastOrder(m: ModelState, here: List<GameState.Mine>): List<GameState.Mine> {
    val (live, duds) = here.partition { it.marker?.live != false }
    if (live.size < 2 || "NEGATE MINED" in m.def.keywords) return duds + live
    val out = ArrayList(duds); val left = live.toMutableList()
    while (left.size > 1) {
        val card = ChoiceCard(Tr.t("scene.order_title"), Tr.t("scene.order_ask", "m" to name(m)), left.map { Tr.t("scene.order_mine", "n" to (it.marker?.number ?: 0)) }, 0)
        val i = choosers[1 - scene.attacker]?.choose(this, card) ?: 0
        out += left.removeAt(i.coerceIn(left.indices))
    }
    return out + left
}

/** An attack with [w] by [m] can choose a cloud as its target: its weapon has the BLAST or the FIRE Keyword (p.94). */
internal fun explodesClouds(m: ModelState, w: WeaponDef): Boolean = m.element == "FIRE" || w.tags.any { it == "FIRE" || it == "LIQUID FIRE" || it.startsWith("FIRE ") || it.startsWith("BLAST") }

/**
 * A cloud explodes, set off by [by] (p.94): an Injury Roll with +2 INJURY DICE and FIRE for each model within 3" of the marker, and one that is not taken Out of Action is
 * blown D3" straight away from its centre. The nearest are rolled for first.
 */
internal fun GameState.explodeCloud(k: SceneMarker, by: ModelState, rng: Rng) {
    if (k.gone || over) return
    val far = cloudGap(by, k) > 14 + Geometry.EPS
    k.gone = true; scene.bursting = k
    note(Tr.t("log.scene.cloud_explodes", "n" to k.number, "m" to name(by)))
    emitMotion(Motion.Strike(by.id, Motion.Strike.POINT, Tr.t("scene.cloud"), true, "HIT", Status.ACTIVE, StrikeFx(AttackFx.GRENADE, fire = true, gas = true, blast = GAS_BURST, burstOnly = true, area = GAS_BURST), landedAt = k.at.cell))
    var out = 0
    for (v in models.filter { it.onTable && caughtBy(it, k) }.sortedWith(compareBy({ cloudGap(it, k) }, { it.id }))) {
        if (over || !v.alive || !v.onTable) continue
        applyHazardInjury(v, 2, rng, Tr.t("scene.cloud"), fire = true)
        if (!v.alive) { if (v.side != by.side) out++ }
        else if (!over && v.onTable && !cannotBeMoved(v) && !staysDown(v)) blowBack(v, k.at, (d6(by.side, rng) + 1) / 2, by.side, rng)
    }
    scene.bursting = null
    if (out >= 1 && far) deed(by.side, "Burning Sight", by)
    if (out >= 2) deed(by.side, "Combustive", by)
}

/** An attack of [by] with the BLAST Keyword went off at [at]: each cloud caught in its [radius] explodes too (p.94). */
internal fun GameState.blastClouds(by: ModelState, at: Pt?, radius: Int, rng: Rng) {
    if (at == null || radius <= 0 || scenario.rules.mines?.gas != true) return
    val h = standing(at.cell)
    for (k in clouds()) if (Geometry.edgeDistance(at, 0.0, h, k.at, Geometry.radius(MARKER_MM), k.height) <= radius + Geometry.EPS && (at.cell == k.at.cell || pointSeesPoint(at.cell, k.at.cell))) explodeCloud(k, by, rng)
}

/** Deep Breaths (p.95): a rule of side [by] has just moved [t] a step; it is now within 6" of a cloud and was not before ([SceneState.choking]). */
internal fun GameState.pushedIntoGas(t: ModelState, by: Int) { if (by != t.side && !scene.choking && inGas(t)) scene.gassedBy[t.id] = by }
/** [m] is Out of Action: what it means for X. It still stands where it fell. */
internal fun GameState.gasOut(m: ModelState) {
    if (scenario.rules.bunkers == null) return
    scene.gassedBy.remove(m.id)?.let { by -> if (inGas(m)) deed(by, "Deep Breaths") }
    for (k in scene.markers) if (k.kind == SceneMarkerKind.CHARGE && k.setter == m.id && !k.gone) { k.gone = true; note(DETAIL + Tr.t("log.scene.charge_lost", "m" to name(m), "n" to k.number)) }
}

// ---------- the Bunkers and the Demo Charges ----------

/** The cells of each Bunker of a table (its pillboxes, whole, seen from above) from the top down, then from the left. */
internal val Board.bunkerPieces: List<Set<Pos>> get() = features.filter { it.dress == Dress.PILLBOX && it.cells.all { p -> p.x > fieldRight - zoneRight } }
    .map { f -> f.cells.mapTo(LinkedHashSet<Pos>()) { it.flat } as Set<Pos> }.sortedWith(compareBy({ c -> c.minOf { it.y } }, { c -> c.minOf { it.x } }))

internal fun GameState.setUpBunkers() {
    if (scenario.rules.bunkers == null) return
    scene.bunkerCells = board.bunkerPieces
    scene.bunkerCells.forEachIndexed { i, c ->
        val at = Pt((c.minOf { it.x } + c.maxOf { it.x } + 1) * Geometry.UNIT / 2, (c.minOf { it.y } + c.maxOf { it.y } + 1) * Geometry.UNIT / 2)
        scene.markers += SceneMarker(SceneMarkerKind.BUNKER, i + 1, at, 0, c.maxOf { board.heightAt(it) }.toDouble())
    }
}

private fun GameState.cellsOf(k: SceneMarker): Set<Pos> = scene.bunkerCells[k.number - 1]
/** Inches across the table from the base of [m], with its middle on [at], to the building of Bunker [k]: 0 in it, on its roof and against its walls. */
private fun GameState.bunkerGap(m: ModelState, k: SceneMarker, at: Pt = m.at): Double = cellsOf(k).minOf { Geometry.baseToCell(at, rad(m), it) }
private fun GameState.bunkers(): List<SceneMarker> = scene.markers.filter { it.kind == SceneMarkerKind.BUNKER && !it.gone }
/** Inches from the base of [m] with its middle on [at] to the nearest Bunker; for the attacker's Infiltrators (p.95: 8"). */
internal fun GameState.bunkersGap(m: ModelState, at: Pt): Double = bunkers().minOfOrNull { bunkerGap(m, it, at) } ?: Double.MAX_VALUE

/** How many models of each side are within 1" of Bunker [k], [but] left out. */
private fun GameState.byBunker(k: SceneMarker, but: ModelState? = null): IntArray =
    IntArray(2).also { n -> for (m in models) if (m !== but && m.alive && m.onTable && m.side != NEUTRAL && bunkerGap(m, k) <= 1 + Geometry.EPS) n[m.side]++ }
private fun leader(n: IntArray) = if (n[0] > n[1]) 0 else if (n[1] > n[0]) 1 else -1
/** The side that controls Bunker [k]: more models within 1" than the other (p.95); -1: nobody. */
fun GameState.bunkerHolder(k: SceneMarker): Int = leader(byBunker(k))

private fun GameState.hasCharge(m: ModelState) = scenario.rules.bunkers != null && m.side == scene.attacker && "ELITE" in m.def.keywords && m.id !in scene.chargesPlaced
private fun GameState.chargeOf(m: ModelState): SceneMarker? = scene.markers.firstOrNull { it.kind == SceneMarkerKind.CHARGE && it.setter == m.id && !it.gone }

/** What [m] can do with a Demo Charge now (p.95). */
internal fun GameState.chargeActions(m: ModelState): List<Action.Cast> {
    if (scenario.rules.bunkers == null || !m.onTable || m.side != scene.attacker) return emptyList()
    val ks = scene.markers
    if (hasCharge(m)) return bunkers().filter { bunkerGap(m, it) <= Geometry.CONTACT + Geometry.EPS }.map { Action.Cast(PLACE_CHARGE, -1, 0, "${ks.indexOf(it)}") }
    return listOfNotNull(chargeOf(m)?.let { Action.Cast(DETONATE_CHARGE, -1, 0, "${ks.indexOf(it)}") })
}

internal fun GameState.chargeLabel(a: Action.Cast): String = Tr.t(if (a.spell == PLACE_CHARGE) "scene.place_charge" else "scene.detonate_charge", "n" to (markerOf(a)?.number ?: 0))

/** The models an explosion of Bunker [k] catches: every one within 3" of it (p.95). */
private fun GameState.chargeCatches(k: SceneMarker): List<ModelState> = models.filter { it.onTable && bunkerGap(it, k) <= GAS_BURST + Geometry.EPS }

internal fun GameState.chargeAction(m: ModelState, a: Action.Cast, rng: Rng) {
    val k = markerOf(a)!!
    if (a.spell == PLACE_CHARGE) {
        scene.chargesPlaced += m.id
        val wall = cellsOf(k).minWith(compareBy({ Geometry.baseToCell(m.at, rad(m), it) }, { Pt.centreOf(it).distTo(m.at) }, { it.y }, { it.x }))
        scene.markers += sceneMarker(SceneMarkerKind.CHARGE, k.number, Pt.centreOf(wall)).also { it.setter = m.id }
        note(Tr.t("log.scene.charge_placed", "m" to name(m), "n" to k.number))
        return
    }
    val bunker = bunkers().first { it.number == k.number }
    note(Tr.t("log.scene.charge_detonated", "m" to name(m), "n" to k.number))
    emitMotion(Motion.Strike(m.id, Motion.Strike.POINT, Tr.t("scene.charge"), true, "HIT", Status.ACTIVE, StrikeFx(AttackFx.GRENADE, heavy = true, blast = GAS_BURST, burstOnly = true, area = GAS_BURST), landedAt = bunker.at.cell))
    val caught = chargeCatches(bunker)
    // the Bunker Marker is gone, and every charge on that building with it: there is no Bunker left to destroy
    bunker.gone = true
    for (c in scene.markers) if (c.kind == SceneMarkerKind.CHARGE && c.number == k.number) c.gone = true
    scene.blown++
    for (v in caught) if (!over && v.alive) applyHazardInjury(v, 0, rng, Tr.t("scene.charge"), armour = false)
}

// ---------- Victory Points and Glorious Deeds (p.95) ----------

/** The end of a Turn: the attacker's VP for each Bunker destroyed in it; Iron Lungs. */
internal fun GameState.scoreBunkers() {
    val r = scenario.rules.bunkers ?: return
    if (scene.blown > 0) { vp[scene.attacker] += scene.blown * r.destroyedVp; note(Tr.t("log.scene.bunkers_vp", "side" to side(scene.attacker), "n" to scene.blown, "vp" to scene.blown * r.destroyedVp)) }
    scene.blown = 0
    val held = bunkers().filter { k -> clouds().any { c -> cellsOf(k).minOf { Geometry.baseToCell(c.at, 0.0, it) } <= GAS_REACH + Geometry.EPS } }.groupBy { bunkerHolder(it) }
    for (s in 0..1) {
        val now = held[s].orEmpty().map { it.number }.toSet()
        if (now.any { it in scene.lungs[s] }) deed(s, "Iron Lungs")
        scene.lungs[s] = now
    }
}

/** The end of the game: VP for each Bunker a side controls. */
internal fun GameState.scoreHeldBunkers() {
    val r = scenario.rules.bunkers ?: return
    for (s in 0..1) bunkers().count { bunkerHolder(it) == s }.let { n -> if (n > 0) { vp[s] += n * r.heldVp; note(Tr.t("log.scene.bunkers_held_vp", "side" to side(s), "n" to n, "vp" to n * r.heldVp)) } }
}

/** Poisonous Rage (p.95): the Melee Attack itself took the enemy Out of Action, by a model within 6" of a cloud's centre. */
internal fun GameState.gasKill(a: ModelState, w: WeaponDef, t: ModelState) { if (scenario.rules.bunkers != null && t.side != a.side && w.kind == WeaponKind.MELEE && inGas(a)) deed(a.side, "Poisonous Rage", a) }

// ---------- the AI ----------

/** What a Bunker's Victory Points are worth to the AI as a place to go to, beside the 60 of a Trench section's. */
private const val BUNKER_VP = 60.0
private fun GameState.open(s: Int, d: String) = d in scenario.deedVp && d !in deeds[s]

/** What the AI wants in X ([goals]): the Trench sections as in IV; for an attacker with a Demo Charge a Bunker, and once it is placed the ground out of its reach; in the last Turns the Bunkers it can win control of. */
internal fun GameState.bunkerGoals(m: ModelState): List<Goal> {
    val r = scenario.rules.bunkers ?: return emptyList()
    val out = ArrayList(sectionGoals(m)); val ks = bunkers()
    fun steps(k: SceneMarker, p: Pos) = cellsOf(k).minOf { cheb(it, p.flat) }
    if (hasCharge(m)) {
        val taken = scene.markers.filter { it.kind == SceneMarkerKind.CHARGE && !it.gone }.map { it.number }.toSet()
        for (k in ks) if (k.number !in taken) {
            // one model for each is enough: a friend that is nearer and has a charge too goes to this one
            val nearer = models.any { it !== m && it.onTable && it.alive && hasCharge(it) && m.onTable && steps(k, it.pos) < steps(k, m.pos) }
            out += Goal(BUNKER_VP * (r.destroyedVp + r.heldVp) * (if (nearer) 0.6 else 1.0)) { p -> maxOf(0, steps(k, p) - 1) }
        }
    }
    chargeOf(m)?.let { c -> ks.firstOrNull { it.number == c.number }?.let { k -> val clear = GAS_BURST + 1 + rad(m).toInt(); out += Goal(BUNKER_VP * (r.destroyedVp + r.heldVp)) { p -> maxOf(0, clear - steps(k, p)) * 3 } } }
    if (turn >= maxTurns - 1) for (k in ks) {
        val n = byBunker(k, but = m); fun lead() = leader(n).let { if (it < 0) 0 else if (it == m.side) 1 else -1 }
        val before = lead(); n[m.side]++; val gain = lead() - before
        if (gain > 0) out += Goal(BUNKER_VP * r.heldVp * gain) { p -> maxOf(0, steps(k, p) - 1) }
    }
    return out
}

/** What one of the Demo Charge ACTIONS is worth to the AI; 0: not worth taking. [hurt]: what an Injury Roll that ignores armour costs a model. */
internal fun GameState.chargeWorth(m: ModelState, a: Action.Cast, hurt: (ModelState) -> Double): Double {
    val r = scenario.rules.bunkers!!; val c = markerOf(a)!!; val k = if (a.spell == PLACE_CHARGE) c else bunkers().first { it.number == c.number }
    val last = turn >= maxTurns
    val holder = bunkerHolder(k)
    val vp = 12.0 * (r.destroyedVp + (if (!last) r.heldVp / 2.0 else if (holder == m.side) -r.heldVp.toDouble() else if (holder >= 0) r.heldVp.toDouble() else 0.0))
    val caught = chargeCatches(k)
    val foes = caught.filter { it.side != m.side }.sumOf(hurt); val friends = caught.filter { it.side == m.side }.sumOf { 1.3 * hurt(it) }
    if (a.spell == PLACE_CHARGE) return when {
        scene.markers.any { it.kind == SceneMarkerKind.CHARGE && !it.gone && it.number == k.number } -> 0.0
        last -> maxOf(0.0, 0.9 * (vp + foes - friends))
        else -> vp
    }
    // it gets clear first, unless the enemies caught are worth more than the friends, or there is no later
    if (m in caught && !(last && act.movedOrCharged) && foes <= friends) return 0.0
    return maxOf(0.0, vp + foes - friends)
}

/** What exploding cloud `k` of [a] is worth to the AI, before the chance of it. [hurt]: what an Injury Roll with +2 INJURY DICE and FIRE costs a model. */
internal fun GameState.cloudWorth(m: ModelState, a: Action.Cast, hurt: (ModelState) -> Double): Double {
    val k = markerOf(a)!!; val caught = models.filter { it.onTable && caughtBy(it, k) }
    val foes = caught.filter { it.side != m.side }
    if (foes.isEmpty()) return 0.0
    val deeds = (if (open(m.side, "Burning Sight") && cloudGap(m, k) > 14) 6.0 else 0.0) + (if (foes.size > 1 && open(m.side, "Combustive")) 3.0 else 0.0)
    return maxOf(0.0, foes.sumOf(hurt) - caught.filter { it.side == m.side }.sumOf { 1.3 * hurt(it) } + deeds)
}

/** What taking [t] Out of Action with [w] from [aPos] is worth beside the model itself: the Demo Charge it has, or has placed, and Poisonous Rage. */
internal fun GameState.bunkerKillWorth(a: ModelState, w: WeaponDef, t: ModelState, aPos: Pos): Double =
    (if (chargeOf(t) != null) 36.0 else if (hasCharge(t) && bunkers().isNotEmpty()) 12.0 else 0.0) +
        (if (w.kind == WeaponKind.MELEE && open(a.side, "Poisonous Rage") && inGas(a, aPos)) 12.0 * scenario.deedVp.getValue("Poisonous Rage") else 0.0)

/** The name of the attack of [w] on cloud [k], for its button. */
internal fun cloudAttackLabel(k: SceneMarker?, w: WeaponDef): String = Tr.t("scene.explode", "n" to (k?.number ?: 0), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name))
