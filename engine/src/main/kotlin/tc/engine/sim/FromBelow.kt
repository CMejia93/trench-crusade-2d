package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.i18n.Tr

// SCENARIOS-27, VIII From Below (Rulebook p.91-92): the Ichor Pits, the Ichor Sample Markers in them, carried and dropped, the four ACTIONS that move them, the Victory
// Points and the Glorious Deeds. A pit and a pile of samples are [SceneMarker]s with a [SceneMarker.count]; what a model carries is one marker with its id as [SceneMarker.carrier].

private val DETAIL = tc.engine.play.LogText.DETAIL
private fun side(s: Int) = 'A' + s

/** `cmd`: the pit, or the first pile of loose samples, the model is in contact with. */
const val TAKE_SAMPLE = "take-sample"
/** `targetId`: the friendly model the samples are swapped with. */
const val TRADE_SAMPLES = "trade-samples"
/** `targetId`: the enemy that is Down. */
const val STEAL_SAMPLES = "steal-samples"
const val SECURE_SAMPLES = "secure-samples"
/** The ACTIONS of VIII ("All models in this scenario can take the following ACTIONS (no Success Rolls are necessary)", p.91). */
val SAMPLE_ACTIONS = setOf(TAKE_SAMPLE, TRADE_SAMPLES, STEAL_SAMPLES, SECURE_SAMPLES)

// ---------- the pits ----------

/** Where the middles of the three pits lie on the book's map, in inches from its top left corner (p.91: 9" from the edges and the Midpoint, on a 40" square). */
private val PIT_SPOTS = listOf(20 to 7, 20 to 20, 20 to 33)

/** The cells of each Ichor Pit of a table, from the top down. */
internal val Board.ichorPits: List<Set<Pos>> get() = features.filter { it.dress == Dress.ICHOR_PIT }.map { it.cells }.sortedBy { c -> c.minOf { it.y } }

private fun middle(cells: Set<Pos>) = Pt((cells.minOf { it.x } + cells.maxOf { it.x } + 1) * Geometry.UNIT / 2, (cells.minOf { it.y } + cells.maxOf { it.y } + 1) * Geometry.UNIT / 2)

/** Why VIII cannot be played on [b]: it needs the three pits where the map shows them, with no terrain within 1" of one (p.91); null when it can. */
internal fun pitMisfit(b: Board): String? {
    val pits = b.ichorPits
    val placed = pits.map(::middle) == PIT_SPOTS.map { (x, y) -> relicPoint(b, Relic(x, y)) }
    val clear = placed && pits.all { pit ->
        val near = pit.flatMap { p -> (-1..1).flatMap { dy -> (-1..1).map { Pos(p.x + it, p.y + dy) } } }.toSet() - pit
        near.all { b.inBounds(it) && b.at(it) == Terrain.OPEN && b.heightAt(it) == 0 && b.deckOver(it) == null }
    }
    return if (clear) null else Tr.t("scenario.needs_pits")
}

internal fun GameState.setUpPits() {
    val r = scenario.rules.pits ?: return
    board.ichorPits.forEachIndexed { i, cells -> scene.markers += sceneMarker(SceneMarkerKind.PIT, i + 1, middle(cells)).also { it.count = r.samples } }
}

private fun GameState.pitCells(k: SceneMarker): Set<Pos> = (scene.pitCells ?: board.ichorPits.also { scene.pitCells = it })[k.number - 1]
private val SceneMarker.livePit get() = kind == SceneMarkerKind.PIT && !gone

/** The pit with samples left that a base of [r]" at [at] is in contact with ([Geometry.CONTACT]) or, [inside], reaches into by more than that; null for none. */
private fun GameState.pitAt(at: Pt, r: Double, inside: Boolean = false, empty: Boolean = false): SceneMarker? = scene.markers.firstOrNull { k ->
    k.kind == SceneMarkerKind.PIT && (empty || !k.gone) &&
        pitCells(k).any { Geometry.baseToCell(at, if (inside) maxOf(0.0, r - Geometry.CONTACT) else r, it) <= (if (inside) 0.0 else Geometry.CONTACT) + Geometry.EPS }
}
/** The Volatile pit (one with samples left) that [m] is in contact with; null for none, and in every other scenario. */
internal fun GameState.volatilePit(m: ModelState): SceneMarker? = if (scenario.rules.pits == null || !m.onTable) null else pitAt(m.at, rad(m))
/** The same for [m] standing on cell [p]. */
internal fun GameState.volatileAt(m: ModelState, p: Pos): Boolean = scenario.rules.pits != null && pitAt(if (p == m.pos) m.at else ptOf(m, p), rad(m)) != null
/** The pit with samples left that [m] stands in, not just beside. */
internal fun GameState.insidePit(m: ModelState): SceneMarker? = if (scenario.rules.pits == null || !m.onTable) null else pitAt(m.at, rad(m), inside = true)

/** Inches from the base of [m] with its middle on [at] to the nearest pit, full or empty; for the Infiltrators' 6" (p.91). */
internal fun GameState.pitGap(m: ModelState, at: Pt): Double =
    scene.markers.filter { it.kind == SceneMarkerKind.PIT }.minOfOrNull { k -> pitCells(k).minOf { Geometry.baseToCell(at, rad(m), it) } } ?: Double.MAX_VALUE

/** Volatile Reaction (p.91): [m] was in contact with [pit] when it took an ACTION, which is now resolved: 1 Blood Marker, unless that ACTION took the last sample. */
internal fun GameState.volatileAction(m: ModelState, pit: SceneMarker) {
    if (pit.gone || over || !m.onTable) return
    addBlood(m, 1)
    note(DETAIL + Tr.t("log.scene.pit_blood", "m" to name(m), "n" to pit.number, "blood" to m.blood))
}

/** Volatile Reaction (p.91): [m] ends its Activation in contact with a pit: an Injury Roll. */
internal fun GameState.volatileEnd(m: ModelState, rng: Rng) {
    val pit = volatilePit(m) ?: return
    note(Tr.t("log.scene.pit_end", "m" to name(m), "n" to pit.number))
    applyHazardInjury(m, 0, rng, Tr.t("scene.pit"))
}

/**
 * Volatile Reaction (p.91): a step of a forced move that side [by] makes [t] take has put it into a pit it was not in before ([was], [insidePit]): an Injury Roll, and
 * Sadistic Wretch for the side that made an enemy move there if it goes Out of Action. True when the move ends here.
 */
internal fun GameState.forcedIntoPit(t: ModelState, was: SceneMarker?, by: Int, rng: Rng): Boolean {
    if (scenario.rules.bunkers != null) pushedIntoGas(t, by)      // SCENARIOS-28: X's gas
    val pit = insidePit(t) ?: return false
    if (pit === was) return false
    val stood = t.status
    note(Tr.t("log.scene.pit_forced", "m" to name(t), "n" to pit.number))
    applyHazardInjury(t, 0, rng, Tr.t("scene.pit"))
    if (!t.alive && by != t.side) deed(by, "Sadistic Wretch")
    return over || t.status != stood
}

// ---------- the samples ----------

private fun GameState.heldBy(m: ModelState): SceneMarker? = scene.markers.firstOrNull { it.kind == SceneMarkerKind.SAMPLE && it.carrier == m.id }
/** How many Ichor Sample Markers [m] carries. */
fun GameState.samplesOf(m: ModelState): Int = if (scenario.rules.pits == null) 0 else heldBy(m)?.takeIf { !it.gone }?.count ?: 0

private fun GameState.setSamples(m: ModelState, n: Int) {
    val k = heldBy(m) ?: if (n == 0) return else sceneMarker(SceneMarkerKind.SAMPLE, 1, m.at).also { it.carrier = m.id; scene.markers += it }
    k.count = n; k.gone = n == 0
    if (n == 0) scene.thieves -= m.id
}

/** A model that is Out of Action, or has left the table some other way, drops its samples where it was (p.91). */
internal fun GameState.settleSamples() {
    if (scenario.rules.pits == null) return
    for (k in scene.markers.filter { it.kind == SceneMarkerKind.SAMPLE && it.carrier >= 0 && !it.gone }) {
        val m = model(k.carrier); val n = k.count
        if (m.onTable) continue
        setSamples(m, 0)
        // one swallowed by another model has no place of its own any more: the samples lie where the other stands
        val at = if (m.pos.x >= 0) m.at else models.firstOrNull { it.devoured === m && it.pos.x >= 0 }?.at ?: k.at
        scene.markers += sceneMarker(SceneMarkerKind.SAMPLE, 1, at).also { it.count = n }
        note(Tr.t("log.scene.samples_dropped", "m" to name(m), "n" to n))
    }
}

private val SceneMarker.pile get() = kind == SceneMarkerKind.SAMPLE && carrier < 0 && !gone
private fun GameState.piles(m: ModelState) = scene.markers.filter { it.pile && markerGap(m, it) <= Geometry.CONTACT + Geometry.EPS }

/** [m] is in contact with the outer long edge of either Deployment Zone (p.91); half an inch short of it counts, as in V ([atZoneEdge]). */
private fun GameState.atLongEdge(m: ModelState): Boolean {
    if (!(Deployment.inZone(this, 0, m.pos) || Deployment.inZone(this, 1, m.pos))) return false
    val x = m.at.x / Geometry.UNIT.toDouble()
    return minOf(x - board.fieldLeft, board.fieldRight + 1 - x) - rad(m) <= 0.5 + Geometry.EPS
}

/** What [m] can do with the samples now; each ACTION once in an Activation. */
internal fun GameState.sampleActions(m: ModelState): List<Action.Cast> {
    if (scenario.rules.pits == null || !m.onTable) return emptyList()
    val out = ArrayList<Action.Cast>(); val ks = scene.markers; val held = samplesOf(m)
    volatilePit(m)?.let { out += Action.Cast(TAKE_SAMPLE, -1, 0, "${ks.indexOf(it)}") }
    piles(m).firstOrNull()?.let { out += Action.Cast(TAKE_SAMPLE, -1, 0, "${ks.indexOf(it)}") }
    for (f in models) if (f !== m && f.side == m.side && f.onTable && held + samplesOf(f) > 0 && contact(m.pos, m, f)) out += Action.Cast(TRADE_SAMPLES, f.id, 0)
    for (e in enemiesOf(m)) if (e.status == Status.DOWN && samplesOf(e) > 0 && contact(m.pos, m, e)) out += Action.Cast(STEAL_SAMPLES, e.id, 0)
    if (held > 0 && atLongEdge(m)) out += Action.Cast(SECURE_SAMPLES, -1, 0)
    return out.filter { it.spell !in m.spellsCast }
}

/** The words of one of these ACTIONS on its button. */
internal fun GameState.sampleLabel(a: Action.Cast): String {
    val m = active; val t = if (a.targetId >= 0) model(a.targetId) else null
    return when (a.spell) {
        TAKE_SAMPLE -> markerOf(a).let { k -> if (k == null || k.kind == SceneMarkerKind.PIT) Tr.t("scene.take_pit", "n" to (k?.number ?: 1)) else Tr.t("scene.take_loose", "n" to (m?.let { w -> piles(w).sumOf { it.count } } ?: k.count)) }
        TRADE_SAMPLES -> Tr.t("scene.trade", "t" to t!!.def.name)
        STEAL_SAMPLES -> Tr.t("scene.steal", "n" to samplesOf(t!!), "t" to t.def.name)
        else -> Tr.t("scene.secure", "n" to (m?.let { samplesOf(it) } ?: 0))
    }
}

internal fun GameState.sampleAction(m: ModelState, a: Action.Cast) {
    val held = samplesOf(m)
    when (a.spell) {
        TAKE_SAMPLE -> {
            val k = markerOf(a)!!
            if (k.kind == SceneMarkerKind.PIT) {
                k.count--; if (k.count == 0) k.gone = true
                setSamples(m, held + 1)
                note(Tr.t("log.scene.sample_taken", "m" to name(m), "n" to k.number, "left" to k.count))
            } else {
                val all = piles(m); val n = all.sumOf { it.count }
                for (p in all) p.gone = true
                setSamples(m, held + n)
                note(Tr.t("log.scene.samples_picked", "m" to name(m), "n" to n))
            }
        }
        TRADE_SAMPLES -> {
            val f = model(a.targetId); val all = held + samplesOf(f)
            val best = if (homeSteps(f, f.pos) < homeSteps(m, m.pos) && f.status == Status.ACTIVE) 0 else all
            val card = ChoiceCard(Tr.t("scene.trade_action"), Tr.t("scene.trade_ask", "t" to name(f)), (0..all).map { Tr.t("scene.trade_split", "n" to it, "k" to all - it, "t" to name(f)) }, best)
            val keep = (choosers[m.side]?.choose(this, card) ?: best).coerceIn(0, all)
            setSamples(m, keep); setSamples(f, all - keep)
            note(Tr.t("log.scene.samples_traded", "m" to name(m), "n" to keep, "t" to name(f), "k" to all - keep))
        }
        STEAL_SAMPLES -> {
            val e = model(a.targetId); val n = samplesOf(e)
            setSamples(e, 0); setSamples(m, held + n); scene.thieves += m.id
            note(Tr.t("log.scene.samples_stolen", "m" to name(m), "n" to n, "t" to name(e)))
        }
        SECURE_SAMPLES -> {
            val s = m.side; val all = (scene.securedBy[m.id] ?: 0) + held
            val thief = m.id in scene.thieves
            setSamples(m, 0); scene.secured[s] += held; scene.securedBy[m.id] = all
            note(Tr.t("log.scene.samples_secured", "m" to name(m), "n" to held, "side" to side(s), "all" to scene.secured[s]))
            if (all >= 3) deed(s, "For Science", m)
            if (Geometry.overlapped(m.at, rad(m)).all { Deployment.inZone(this, 1 - s, it) }) deed(s, "Ichor Frenzy", m)
            if (thief) deed(s, "Vial Thief", m)
        }
    }
}

// ---------- Victory Points and Glorious Deeds (p.91-92) ----------

/** The end of the game (p.91): VP for each sample a side secured. */
internal fun GameState.scoreSamples() {
    val r = scenario.rules.pits ?: return
    for (s in 0..1) scene.secured[s].let { n -> if (n > 0) { vp[s] += n * r.vp; note(Tr.t("log.scene.samples_vp", "side" to side(s), "n" to n, "vp" to n * r.vp)) } }
}

/** [m] begins its Activation: Splash Back asks whether it did so inside a pit, full or empty (p.92). */
internal fun GameState.pitActivation(m: ModelState) { if (scenario.rules.pits != null) scene.rising = if (m.onTable && pitAt(m.at, rad(m), inside = true, empty = true) != null) m.id else -1 }

private fun GameState.splashes(a: ModelState, w: WeaponDef) = w.kind == WeaponKind.MELEE && a.id == scene.rising && a.id == active?.id
/** Splash Back (p.92): the Melee Attack itself took the enemy Out of Action, in the Activation that began inside a pit. */
internal fun GameState.pitKill(a: ModelState, w: WeaponDef, t: ModelState) { if (scenario.rules.pits != null && t.side != a.side && splashes(a, w)) deed(a.side, "Splash Back", a) }

// ---------- the AI ----------

/**
 * What a sample is worth to the AI beside the 12.0 of a Victory Point elsewhere: here nothing scores before the end, and few samples get home. Chosen from 320 games a pair,
 * sides swapped (2026-12-28): 45 beat 20 by 148 to 83, 70 beat 45 by 144 to 113, and 110 and 160 were no clear gain on 70 (136 to 129, 133 to 138).
 */
private const val ICHOR_VP = 70.0
private const val HOME = 4.0
private fun GameState.canScore(s: Int, d: String) = d in scenario.deedVp && d !in deeds[s]

/** How far cell [p] is from where [m] secures its samples: its own long edge, or the enemy's when that is well nearer, less so while Ichor Frenzy is still to be had. */
private fun GameState.homeSteps(m: ModelState, p: Pos): Int {
    val r = rad(m).toInt()
    fun to(left: Boolean) = maxOf(0, (if (left) p.x - board.fieldLeft else board.fieldRight - p.x) - r)
    return minOf(to(leftSide == m.side), to(leftSide != m.side) + (if (canScore(m.side, "Ichor Frenzy")) 3 else 6))
}
/** How many more Activations [m] needs from cell [p] to the edge: a Move, and a Dash that comes off half the time. */
private fun GameState.trip(m: ModelState, p: Pos): Int { val move = maxOf(1, moveStat(m) * 3 / 2); return (homeSteps(m, p) + move - 1) / move }

/** A pit is worth going to for [m]: there is time left to get a sample home from it, and its Blood Markers do not make it an easy kill. */
private fun GameState.fetches(m: ModelState, from: Pos): Boolean {
    val n = samplesOf(m); val left = maxTurns - turn
    return n < 3 && m.blood <= 3 && brought(m, from, 1) > pitPrice(m) && left >= trip(m, from) + (if (n > 0) 1 else 0)
}

/** What the AI wants of the samples ([goals]): a carrier the way home; the others a pit, a dropped pile or a Down enemy that carries some. */
internal fun GameState.sampleGoals(m: ModelState): List<Goal> {
    val out = ArrayList<Goal>(); val held = samplesOf(m)
    // half of it is spread over 26 cells ([aiObjectiveValue]), so this is about what a step home is worth beside a shot or a Charge
    if (held > 0) out += Goal(HOME * ICHOR_VP * held) { p -> homeSteps(m, p) }
    if (TAKE_SAMPLE !in m.spellsCast) {
        val friends = models.filter { it !== m && it.side == m.side && it.onTable && it.status == Status.ACTIVE }
        for (k in scene.markers) if (k.livePit && fetches(m, k.at.cell)) {
            val cells = pitCells(k); fun steps(p: Pos) = cells.minOf { cheb(it, p) }
            val mine = if (m.onTable) steps(m.pos) else Int.MAX_VALUE
            // two at a pit are enough: the Blood Markers and the Injury Rolls are the price of each
            val nearer = friends.count { samplesOf(it) == 0 && steps(it.pos) < mine }
            out += Goal(2.5 * ICHOR_VP * (if (nearer < 2) 1.0 else 0.4)) { p -> maxOf(0, steps(p) - 1) }
        }
        for (k in scene.markers) if (k.pile && maxTurns - turn >= trip(m, k.at.cell)) out += Goal(2.5 * ICHOR_VP * k.count) { p -> maxOf(0, k.steps(p) - 1) }
    }
    if (m.onTable && STEAL_SAMPLES !in m.spellsCast) for (e in enemiesOf(m)) if (e.status == Status.DOWN && samplesOf(e) > 0) out += Goal(2.5 * ICHOR_VP * samplesOf(e)) { p -> maxOf(0, cheb(p, e.pos) - 1) }
    return out
}

/** What [n] more samples are worth to [m] when it takes them on cell [p]: less with every Turn on the way, in which it may be caught. */
private fun GameState.brought(m: ModelState, p: Pos, n: Int): Double {
    val far = trip(m, p); if (far > maxTurns - turn) return 0.0
    return (1..far).fold(ICHOR_VP * n) { v, _ -> v * 0.85 } + (if (samplesOf(m) + n + (scene.securedBy[m.id] ?: 0) >= 3 && canScore(m.side, "For Science")) ICHOR_VP * 0.5 else 0.0)
}
/** The Blood Marker a sample costs [m]: the one for the ACTION that takes it. The way out of the pit's reach is weighed when it leaves. */
private fun GameState.pitPrice(m: ModelState) = 0.07 * aiWorth(m)

/** What one of these ACTIONS is worth to the AI; 0: not worth taking. */
internal fun GameState.sampleWorth(m: ModelState, a: Action.Cast): Double {
    val held = samplesOf(m); val left = maxTurns - turn; val far = trip(m, m.pos)
    fun brought(n: Int): Double = brought(m, m.pos, n)
    return when (a.spell) {
        TAKE_SAMPLE -> markerOf(a)!!.let { k -> if (k.kind == SceneMarkerKind.PIT) (if (m.blood <= 4) maxOf(0.0, brought(1) - 0.07 * aiWorth(m)) else 0.0) else brought(piles(m).sumOf { it.count }) }
        // to a friend that is well nearer the edge and still to be Activated, never back again
        TRADE_SAMPLES -> model(a.targetId).let { f -> if (held > 0 && !f.activated && f.status == Status.ACTIVE && trip(f, f.pos) < far) ICHOR_VP * 0.3 * held else 0.0 }
        STEAL_SAMPLES -> samplesOf(model(a.targetId)).let { n -> ICHOR_VP * 0.6 * n + brought(n) + (if (canScore(m.side, "Vial Thief") && far <= left) ICHOR_VP * 0.5 else 0.0) }
        SECURE_SAMPLES -> ICHOR_VP * (held + 1)
        else -> 0.0
    }
}

/** What taking [t] Out of Action with [w] is worth beside the model itself: the samples it drops, and Splash Back. */
internal fun GameState.sampleKillWorth(a: ModelState, w: WeaponDef, t: ModelState): Double =
    0.8 * ICHOR_VP * samplesOf(t) + (if (splashes(a, w) && canScore(a.side, "Splash Back")) ICHOR_VP * scenario.deedVp.getValue("Splash Back") else 0.0)
