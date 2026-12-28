package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.AttackOdds
import tc.engine.dice.AttackSpec
import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.Math
import tc.engine.play.LogText.DETAIL

// SCENARIOS-26: VI, Dragon Hunt (Rulebook p.86-88): the neutral Dragon arrives, is Activated by whoever rolls a 6, hunts its prey and is worth Victory Points.
// What a model on its back is, is in GameState (onBack, rides); the table it leaves behind and its searches are here.

internal const val TAIL_SWIPE = "dragon-tail-swipe"
private const val TEETH = "dragon-teeth-and-claws"
private const val FIRE_BREATH = "dragon-fire-breath"
/** It gains this many Undying Markers before it loses Undying (Rulebook p.87). */
const val UNDYING_MARKERS = 3
/** The Turn it arrives in (Rulebook p.86). */
private const val ARRIVAL = 2
/** The side of the biggest terrain piece it moves over and removes, in inches (Siege Weapon, Rulebook p.87). */
private const val SIEGE = 4

/** What VI keeps track of ([SceneState.hunt]). */
class DragonPlay {
    /** The Undying Markers next to the Dragon. */
    var undying = 0
        internal set
    /** Defiant: from the third Undying Marker to the sixth BLOOD MARKER. */
    var defiant = false
        internal set
    /** By model id: the last Turn it attacked the Dragon. */
    internal val attackers = HashMap<Int, Int>()
    /** The last Turn the Dragon was Activated in. */
    internal var activatedIn = 0
    /** The VP for enemies taken Out of Action, by side, in Turn [killTurn]. */
    internal val killVp = IntArray(2)
    internal var killTurn = 0
    /** The attack being resolved comes from a model on the Dragon's back; and it gave the Dragon an Undying Marker, which took its BLOOD MARKERS away. */
    internal var fromBack = false
    internal var wiped = false
    /** The table the Dragon moves on, without the pieces it crushes ([bareBoard]), and the board that was made from. */
    internal var bareOf: Board? = null
    internal var bare: Board? = null
}

/** The Dragon of a scenario that has one, not on the table yet: the last model of the game, on nobody's side. */
internal fun Scenario.dragonOf(data: GameData, id: Int): ModelState? =
    if (rules.dragon == null) null else ModelState(id, NEUTRAL, 0, data.model(GameData.DRAGON), Pos(-1, -1)).also { it.awaiting = true }

// ---------- its attacks and the attacks on it ----------

/** An attack of [a] on [t], one of them the Dragon, is about to be resolved: who answers for its other side, and what the Dragon remembers of it. */
internal fun GameState.dragonFight(a: ModelState, t: ModelState) {
    val d = dragon ?: return
    if (a !== d && t !== d) return
    opponentIs(if (a === d) t else a)
    scene.hunt.wiped = false
    if (t === d && a !== d) { scene.hunt.fromBack = rides(a); scene.hunt.attackers[a.id] = turn }
}

/** The opponent of [m]'s side answers for the Dragon in an attack between the two ([GameState.opponentOf]). */
internal fun GameState.opponentIs(m: ModelState) { if (m.side != NEUTRAL) choosers[NEUTRAL] = choosers[1 - m.side] }

/**
 * Undying and Defiant (Rulebook p.87-88): what an Injury Roll result for the Dragon comes to. An Out of Action result that no Bloodbath Roll caused is Down; one
 * that a Bloodbath caused gives it an Undying Marker instead and is ignored; once it is Defiant every one is Down. [a]: the attacker, null where there was no attack.
 */
internal fun GameState.dragonOut(t: ModelState, outcome: InjuryOutcome, bloodbath: Boolean, a: ModelState?): InjuryOutcome {
    if (t !== dragon || outcome != InjuryOutcome.OUT_OF_ACTION) return outcome
    val h = scene.hunt
    if (h.undying >= UNDYING_MARKERS && !h.defiant) return outcome
    if (h.defiant || !bloodbath) {
        note(DETAIL + Tr.t("log.dragon.stays_down", "rule" to Names.rule(if (h.defiant) "Defiant" else "Undying"), "m" to name(t)))
        return InjuryOutcome.DOWN
    }
    h.undying++; t.blood = 0; h.wiped = true
    note(Tr.t("log.dragon.undying", "rule" to Names.rule("Undying"), "m" to name(t), "n" to h.undying))
    if (h.undying == UNDYING_MARKERS) { h.defiant = true; note(DETAIL + Tr.t("log.dragon.defiant", "m" to name(t), "rule" to Names.rule("Defiant"))) }
    val r = scenario.rules.dragon
    if (r != null && a != null && a.side != NEUTRAL) { vp[a.side] += r.markerVp; note(DETAIL + Tr.t("log.dragon.marker_vp", "side" to 'A' + a.side, "vp" to r.markerVp)) }
    return InjuryOutcome.NO_EFFECT
}

/** The sixth BLOOD MARKER is next to the Dragon: it is no longer Defiant (Rulebook p.88). */
internal fun GameState.defiantLost() {
    val d = dragon ?: return
    if (!scene.hunt.defiant) return
    scene.hunt.defiant = false
    note(Tr.t("log.dragon.defiant_lost", "m" to name(d), "rule" to Names.rule("Defiant")))
}

/** Fire with Fire (Rulebook p.88): an attack of [a] with FIRE, GAS or SHRAPNEL has placed [placed] BLOOD MARKERS next to the Dragon. */
internal fun GameState.fireWithFire(a: ModelState, w: WeaponDef, placed: Int) {
    if (placed < 2) return
    if (FIERY.any { kw -> a.element == kw || w.tags.any { it == kw || it.startsWith("$kw ") } }) deed(a.side, "Fire with Fire", a)
}
private val FIERY = listOf("FIRE", "GAS", "SHRAPNEL")

/** VI: an attack of [a], a warband's model, has taken [t] of another side Out of Action (Rulebook p.88). [fell]: by the Fall after it. */
internal fun GameState.dragonKill(a: ModelState, w: WeaponDef, t: ModelState, fell: Boolean) {
    val r = scenario.rules.dragon ?: return; val d = dragon ?: return; val h = scene.hunt; val s = a.side
    if (t === d) {
        vp[s] += r.slainVp
        note(Tr.t("log.dragon.slain_vp", "side" to 'A' + s, "vp" to r.slainVp))
        if (h.fromBack && w.kind == WeaponKind.MELEE) deed(s, "Dragon Slayer", a)
        settleRiders(d)
        return
    }
    if (h.killTurn != turn) { h.killTurn = turn; h.killVp.fill(0) }
    val got = minOf(r.killVp, r.killMax - h.killVp[s])
    if (got > 0) {
        vp[s] += got; h.killVp[s] += got
        note(DETAIL + Tr.t("log.dragon.kill_vp", "side" to 'A' + s, "vp" to got, "m" to name(t), "n" to h.killVp[s], "max" to r.killMax))
    }
    // where they stood: [t] is Out of Action by now
    if (!fell && w.kind == WeaponKind.MELEE && d.onTable && near(a, d) && near(t, d) && near(a, t)) deed(s, "Skewed Priorities", a)
}

/** The Dragon is gone: whoever stood on it stands on the ground there, or on the nearest cell where its base fits. */
private fun GameState.settleRiders(d: ModelState) {
    for (m in models) if (m !== d && m.onTable && m.pos.up == d.pos.up && m.at.distTo(d.at) <= rad(d) && !walkable(m.pos, m))
        roomFor(m, d)?.let { m.at = it }
}

/** The chance of an Out of Action result on the Injury Table for the Dragon with these markers spent. */
private fun outOdds(spec: AttackSpec, dice: Int, s: InjurySpend): Double =
    Injury.distribution((dice + s.extraDice).coerceIn(-10, 10), spec.injMod, s.bloodbath, spec.deadly, spec.agonising, spec.melt, spec.slayer).probWhere { it >= 9 }.toDouble()

/**
 * SIM-65: the BLOOD MARKERS [a] spends on its Injury Roll for the Dragon. While it is Undying only a Bloodbath Roll brings a marker (p.87), so they are kept until one
 * can be paid, and then all go into it; while it is Defiant they are kept, for the sixth ends that (p.88); after that, whatever takes it Out of Action most often.
 */
internal fun GameState.dragonSpend(a: ModelState, w: WeaponDef, spec: AttackSpec, dice: Int): InjurySpend {
    val d = dragon!!; val h = scene.hunt; val have = d.markers; val cost = bloodbathCost(d, a, w)
    val bath = if (have >= cost && !bathOnly(d)) InjurySpend(have - cost, true) else if (have >= cost) InjurySpend(0, true) else null
    if (h.undying < UNDYING_MARKERS) return bath ?: InjurySpend.NONE
    if (h.defiant) return InjurySpend.NONE
    return listOfNotNull(InjurySpend.NONE, InjurySpend(if (bathOnly(d)) 0 else have, false), bath).maxBy { outOdds(spec, dice, it) }
}

/**
 * What an attack of [a] on the Dragon with [w] is worth to the AI, 12 for each Victory Point: the marker or the slain Dragon that the roll it can pay for now would bring
 * ([dragonSpend]), and the share of one that each BLOOD MARKER is. Less a part, for whoever attacks it is hunted next.
 * SIM-65 also counted the friends who could attack after it: that brought no more Undying Markers in 1,000 games, so it is not here.
 */
internal fun GameState.dragonAttackWorth(a: ModelState, w: WeaponDef, spec: AttackSpec, odds: AttackOdds): Double {
    val r = scenario.rules.dragon ?: return 0.0; val h = scene.hunt; val last = h.undying >= UNDYING_MARKERS
    val goal = 12.0 * (if (last) r.slainVp else r.markerVp); val spend = dragonSpend(a, w, spec, spec.injDice)
    val now = if (if (last) h.defiant else !spend.bloodbath) 0.0 else odds.pHit.toDouble() * outOdds(spec, spec.injDice, spend)
    val later = 0.12 * odds.pWound.toDouble() + 0.06 * odds.pDownOrWorse.toDouble()
    return 0.7 * goal * (now + later * (if (now > 0) 0.4 else 1.0))
}

/** The VP [a] would score by taking [t], not the Dragon, Out of Action with [w] from [aPos] ([dragonKill]); for the Dragon, its deed only ([dragonAttackWorth] has the rest). */
internal fun GameState.dragonKillVp(a: ModelState, w: WeaponDef, t: ModelState, aPos: Pos, tPos: Pos): Int {
    val r = scenario.rules.dragon ?: return 0; val d = dragon ?: return 0; val h = scene.hunt; val s = a.side; val melee = w.kind == WeaponKind.MELEE
    fun open(deed: String) = if (deed in deeds[s]) 0 else scenario.deedVp[deed] ?: 0
    if (t === d) return if (melee && onBack(aPos, a) && h.undying >= UNDYING_MARKERS && !h.defiant) open("Dragon Slayer") else 0
    if (t.side == s) return 0
    val left = r.killMax - (if (h.killTurn == turn) h.killVp[s] else 0)
    return minOf(r.killVp, left) + (if (melee && d.onTable && withinAt(a, aPos, d, d.pos, 1) && withinAt(t, tPos, d, d.pos, 1)) open("Skewed Priorities") else 0) +
        (if ("ELITE" in t.def.keywords && "LEADER" in t.def.keywords) open("The Other Dragon") else 0)
}

// ---------- its arrival ----------

/** The start of Turn 2 (Rulebook p.86): a roll-off, and the winner sets the Dragon up in contact with the middle of an edge outside the Deployment Zones, or as near to it as it fits. */
internal fun GameState.dragonArrives(rng: Rng) {
    val d = dragon ?: return
    if (over || turn != ARRIVAL || !d.awaiting) return
    val s = rollOff(this, rng)
    val spots = listOf(0, board.height * Geometry.UNIT).map { y -> arrivalSpot(d, Pt(board.width * Geometry.UNIT / 2, y)) }
    if (spots.all { it == null }) return
    // the AI's: the edge where the nearest enemy is nearer than its own nearest model
    fun to(side: Int, at: Pt) = models.filter { it.side == side && it.onTable }.minOfOrNull { it.at.distTo(at) } ?: 0.0
    fun lead(at: Pt?) = if (at == null) -1000.0 else to(s, at) - to(1 - s, at)
    val best = if (lead(spots[1]) > lead(spots[0])) 1 else 0
    val card = ChoiceCard(Names.model(d.def), Tr.t("card.dragon.edge"), listOf(Tr.t("card.dragon.edge_far"), Tr.t("card.dragon.edge_near")), best)
    val at = spots[choosers[s]?.choose(this, card)?.takeIf { it in 0..1 && spots[it] != null } ?: best]!!
    val high = heights(d)
    d.awaiting = false; d.at = at
    deployedModels += d
    note(Tr.t("log.dragon.arrives", "side" to 'A' + s, "m" to name(d), "x" to d.pos.x, "y" to d.pos.y))
    smash(d, d.at, high, rng)   // the small pieces it stands on (Siege Weapon)
}

/** Where the Dragon stands when it comes on at [edge], a point of the table's border; null: nowhere. */
private fun GameState.arrivalSpot(d: ModelState, edge: Pt): Pt? = onBare { b ->
    val r = Math.ceil(rad(d) * Geometry.UNIT).toInt()
    val exact = Pt(edge.x, if (edge.y == 0) r else edge.y - r)
    if (b.clearanceFor(baseMm(d), heightMm(d)).canStop(exact) && models.none { it.onTable && Geometry.gap(exact, rad(d), it.at, rad(it)) < -Geometry.EPS }) return@onBare exact
    (0 until b.height).flatMap { y -> (0 until b.width).map { x -> Pos(x, y) } }.filter { fits(it, d) }
        .mapNotNull { standAt(it, d, edge) }.minWithOrNull(compareBy({ it.distTo(edge) }, { it.y }, { it.x }))
}

// ---------- who Activates it ----------

/** After an Activation of side [side] from Turn 2 on (Rulebook p.86): a D6, and on a 6 that side must Activate the Dragon, though it may have been Activated this Turn. */
internal fun GameState.dragonRoll(side: Int, rng: Rng) {
    val d = dragon ?: return
    if (over || turn < ARRIVAL || !d.onTable) return
    val roll = d6(side, rng)
    note(DETAIL + Tr.t("log.dragon.roll", "side" to 'A' + side, "roll" to roll))
    if (roll == 6) activateDragon(side, rng)
}

/** The opponent of [side] has nobody left to Activate while [side] has, and the Dragon has not been Activated this Turn: it still rolls on its own turns (Rulebook p.86). */
internal fun GameState.dragonRollOfTheOther(side: Int, rng: Rng) {
    if (dragon == null || over || scene.hunt.activatedIn == turn) return
    if (candidates(1 - side).isEmpty() && candidates(side).isNotEmpty()) dragonRoll(1 - side, rng)
}

/** Both sides are done and the Dragon has not been Activated this Turn: a roll-off, and the winner Activates it (Rulebook p.86). */
internal fun GameState.dragonLeftOver(rng: Rng) {
    val d = dragon ?: return
    if (over || turn < ARRIVAL || !d.onTable || scene.hunt.activatedIn == turn) return
    val s = rollOff(this, rng)
    note(DETAIL + Tr.t("log.dragon.leftover", "side" to 'A' + s))
    activateDragon(s, rng)
}

/** One Activation of the Dragon by side [side]: its prey, then a Move and an attack, or the attack first when the prey is within 1" already (Rulebook p.86). */
internal fun GameState.activateDragon(side: Int, rng: Rng) {
    val d = dragon ?: return
    if (over || !d.onTable) return
    scene.hunt.activatedIn = turn
    active = d; act = ActivationFlags()
    d.killsThisActivation = 0
    d.startedActivationDown = d.status == Status.DOWN
    note(Tr.t("log.dragon.activates", "side" to 'A' + side, "m" to name(d)))
    if (d.blood > 0 && !presenceBlocks(d)) { d.blood--; note(DETAIL + Tr.t("log.turns.regenerate_removes_blood_marker_s", "m" to name(d), "n" to 1)) }
    if (d.status == Status.DOWN) { d.status = Status.ACTIVE; act.standingUp = true; note(Tr.t("log.turns.stands_up", "m" to name(d))) }
    emitMotion(Motion.Activate(d.id))
    try {
        val prey = preyOf(d, side)
        if (prey != null) {
            note(DETAIL + Tr.t("log.dragon.prey", "m" to name(d), "t" to name(prey)))
            if (near(d, prey)) {
                dragonAttacks(d, prey, side, rng)
                val next = if (prey.alive && prey.onTable) prey else if (over) null else preyOf(d, side)
                if (next != null && fit(d)) moveDragon(d, next, rng)
            } else {
                moveDragon(d, prey, rng)
                if (fit(d)) dragonAttacks(d, prey, side, rng)
            }
        }
    } finally { active = null }
}
private fun GameState.fit(d: ModelState) = !over && d.onTable && d.status == Status.ACTIVE

/** One of [options], the nearest to the Dragon; the player of [side] picks among those that are equally near. */
private fun GameState.nearest(d: ModelState, options: List<ModelState>, side: Int, ask: String): ModelState? {
    val least = options.minOfOrNull { apart(d, it) } ?: return null
    return pick(d, options.filter { apart(d, it) <= least + Geometry.EPS }, side, ask)
}
/** The AI takes an enemy before a model of its own, and the dearest enemy. */
private fun GameState.pick(d: ModelState, options: List<ModelState>, side: Int, ask: String): ModelState {
    if (options.size == 1) return options[0]
    val best = options.indices.maxBy { i -> aiWorth(options[i]) * (if (options[i].side == side) -1 else 1) }
    return options.getOrNull(choosers[side]?.choose(this, ChoiceCard(Names.model(d.def), Tr.t(ask), options.map { name(it) }, best)) ?: best) ?: options[best]
}

/** Its prey (Rulebook p.86): the nearest model that attacked it this Turn or the one before, or else the nearest model. */
internal fun GameState.preyOf(d: ModelState, side: Int): ModelState? {
    val all = enemiesOf(d).filter { it.alive }
    val angry = all.filter { (scene.hunt.attackers[it.id] ?: -1) >= turn - 1 }
    return nearest(d, angry.ifEmpty { all }, side, "card.dragon.prey")
}

/** Its attack (Rulebook p.86-88): the prey if it can attack it, else the nearest model it can; teeth, claws and tail within 1", else Fire Breath within 10", else none. */
private fun GameState.dragonAttacks(d: ModelState, prey: ModelState, side: Int, rng: Rng) {
    val breath = data.weapon(FIRE_BREATH)
    fun targets() = enemiesOf(d).filter { it.alive && !rides(it) }   // it cannot attack a model on its back (Living Battlefield)
    fun burns(t: ModelState) = within(d, t, breath.range!!) && sees(d, t)
    val can = targets().filter { near(d, it) || burns(it) }
    val t = if (prey in can) prey else nearest(d, can, side, "card.dragon.target") ?: return
    if (near(d, t)) {
        resolveAttack(d, data.weapon(TEETH), t, rng)
        val tail = data.weapon(TAIL_SWIPE); val hit = HashSet<Int>()
        while (fit(d)) {
            val left = targets().filter { near(d, it) && it.id !in hit }
            if (left.isEmpty()) break
            val next = pick(d, left, side, "card.dragon.tail")
            hit += next.id
            resolveAttack(d, tail, next, rng)
        }
    } else {
        resolveAttack(d, breath, t, rng)
        // Clear the Field: the second attack goes at another model, if there is one
        val others = targets().filter { it !== t && !near(d, it) && burns(it) }
        val second = nearest(d, others, side, "card.dragon.target") ?: t.takeIf { it.alive && it.onTable }
        if (second != null && fit(d)) resolveAttack(d, breath, second, rng)
    }
}

// ---------- its move ----------

/** Runs [block] on the table as the Dragon meets it: without the pieces of up to 4" x 4", which it crosses as Open terrain (Siege Weapon, Rulebook p.87). */
private inline fun <T> GameState.onBare(block: (Board) -> T): T {
    val real = board; val b = bareBoard()
    board = b
    try { return block(b) } finally { board = real }
}
private fun GameState.bareBoard(): Board {
    val h = scene.hunt
    if (h.bareOf !== board) { var b = board; for (f in board.features) if (siegeable(f)) b = b.without(f.cells); h.bareOf = board; h.bare = b }
    return h.bare!!
}
/** A terrain piece the Dragon goes through: no more than 4" either way, and no trench or smoke. */
private fun siegeable(f: TerrainFeature): Boolean {
    if (f.kind == FeatureKind.SMOKE || f.kind == FeatureKind.TRENCH_CORRIDOR || f.fixed || f.cells.isEmpty()) return false
    return f.cells.maxOf { it.x } - f.cells.minOf { it.x } < SIEGE && f.cells.maxOf { it.y } - f.cells.minOf { it.y } < SIEGE
}
/** How high every model but the Dragon and those on it stands. */
private fun GameState.heights(d: ModelState) = models.filter { it.onTable && it !== d && !rides(it) }.associateWith { standHeight(it.pos, it) }

/** The small pieces under the Dragon's base at [at] are gone; what stood on them Falls straight down (Siege Weapon, Rulebook p.87). */
private fun GameState.smash(d: ModelState, at: Pt, high: Map<ModelState, Int>, rng: Rng) {
    for (f in board.features.filter { siegeable(it) && it.cells.any { c -> Geometry.overlaps(at, rad(d), c) } }) {
        note(DETAIL + Tr.t("log.dragon.smashes", "m" to name(d), "piece" to Names.shown(f.name)))
        val bare = scene.hunt.bare.takeIf { scene.hunt.bareOf === board }
        destroyPieces(f.cells, rng, high)
        if (bare != null) scene.hunt.bareOf = board   // the bare table is the same without it
        if (over) return
    }
}

/**
 * The route to the point nearest to [prey] that the Dragon can reach, as points of its base's centre: at any angle over level ground, no climb and no Dangerous
 * ground, over every model but the prey. Among places as near as each other, the one where it ends on the fewest models, then the shortest way.
 */
private fun GameState.dragonRoute(d: ModelState, prey: ModelState): List<Pt> = onBare { b ->
    val budget = hundredths(d.def.move) / (if (act.standingUp) 2 else 1)
    val map = b.clearanceFor(baseMm(d), heightMm(d))
    pathMover = d
    val free = HashMap<Pos, Boolean>()
    val sr = dijkstra(d.pos, budget, { from, to ->
        map.passesIn(to) && !b.dangerous(to) && Math.abs(standHeight(to, d) - standHeight(from, d)).let { it <= 1 || openStep(from, to, d) } &&
            free.getOrPut(to) { fits(to, d) && !crowded(to, d) { it === prey } }
    }, origin = d.at)
    class End(val cell: Pos, val at: Pt, val gap: Int, val on: Int, val cost: Int)
    fun gap(at: Pt) = maxOf(0, Math.round(Geometry.gap(at, rad(d), prey.at, rad(prey)) * Geometry.UNIT).toInt())
    val best = sr.cost.filterKeys { it != d.pos }.mapNotNull { (c, cost) ->
        val at = standAt(c, d, prey.at, only = { it === prey }) ?: return@mapNotNull null
        End(c, at, gap(at), models.count { it !== d && it !== prey && it.onTable && !rides(it) && Geometry.gap(at, rad(d), it.at, rad(it)) < -Geometry.EPS }, cost)
    }.minWithOrNull(compareBy({ it.gap }, { it.on }, { it.cost }, { it.cell.y }, { it.cell.x }))
    if (best == null || best.gap >= gap(d.at)) emptyList() else planTo(d.pos, best.cell, sr).pts.drop(1).dropLast(1).let { listOf(d.at) + it + best.at }
}

/** Its Move ACTION toward [prey] (Rulebook p.86-87): what is in its way is smashed or run over, what stands on it goes with it, and rolls to stay on. */
private fun GameState.moveDragon(d: ModelState, prey: ModelState, rng: Rng) {
    if (contact(d.pos, d, prey)) return
    val route = dragonRoute(d, prey)
    if (route.size < 2) return
    val riders = models.filter { it !== d && rides(it) }
    val shown = arrayListOf(d.at); val crushed = HashSet<Int>()
    fun show(part: Boolean) {
        if (shown.size < 2) return
        emitMotion(Motion.Travel(d.id, shown.map { it.cell }.fold(ArrayList()) { l, c -> if (l.lastOrNull() != c) l += c; l }, "move", shown.toList(), part = part))
        val here = shown.last(); shown.clear(); shown += here
    }
    holdLedges(rng) {
        walk@ for (i in 1 until route.size) {
            val a = route[i - 1]; val b = route[i]; val steps = maxOf(1, Math.ceil(a.distTo(b) * 4).toInt())
            for (k in 1..steps) {
                val at = if (k == steps) b else Pt(a.x + (b.x - a.x) * k / steps, a.y + (b.y - a.y) * k / steps, d.at.up)
                val was = d.pos; val high = heights(d)
                val hit = models.filter { o -> o !== d && o !== prey && o !in riders && o.onTable && o.alive && o.id !in crushed && Geometry.gap(at, rad(d), o.at, rad(o)) < -Geometry.EPS }
                val dx = at.x - d.at.x; val dy = at.y - d.at.y
                for (r in riders) if (r.onTable) r.at = Pt(r.at.x + dx, r.at.y + dy, r.at.up)
                d.at = at
                if (k == steps || hit.isNotEmpty()) shown += at
                smash(d, at, high, rng)
                if (over) break@walk
                for (o in hit) if (o.alive && !over) {   // Crushed
                    show(part = true)
                    crushed += o.id
                    note(Tr.t("log.dragon.crushes", "m" to name(d), "t" to name(o)))
                    applyHazardInjury(o, 0, rng, Tr.t("card.dragon.crushed"), armour = false, mod = 1)
                }
                if (over) break@walk
                if (d.pos != was && !checkMines(d, rng, was, walk = null)) break@walk
            }
        }
        if (shown.last() != d.at) shown += d.at
        show(part = false)
    }
    note(DETAIL + Tr.t("log.dragon.moves", "m" to name(d), "x" to d.pos.x, "y" to d.pos.y))
    for (o in models) if (!over && o !== d && o !in riders && o.onTable && Geometry.gap(d.at, rad(d), o.at, rad(o)) < -Geometry.EPS) {
        val to = roomFor(o, d)
        if (to == null) { note(Tr.t("log.dragon.no_room", "t" to name(o))); o.status = Status.OUT; onOut(o); checkElimination() }
        else {
            val from = o.pos
            o.at = to
            note(DETAIL + Tr.t("log.dragon.pushed_out", "t" to name(o)))
            offTurn(OffTurn.FORCED_MOVE) { emitMotion(Motion.Travel(o.id, listOf(from, o.pos), forcedKind(o.status == Status.DOWN))) }
        }
    }
    for (r in riders) if (!over && r.onTable && r.alive && !levitates(r) && !isFlying(r) && !holdsOn(r, rng)) (ledgeSpot(r, OFF_BACK) ?: roomFor(r, d)?.cell)?.let { fallOff(r, it, rng) }
}

/** The nearest point to where [m] stands that is not under or on the Dragon and where its base fits, on ground as high to within 1"; null: there is none near. */
private fun GameState.roomFor(m: ModelState, d: ModelState): Pt? {
    val here = m.at; val low = board.heightAt(m.pos.flat)
    return ring(m.pos, Math.ceil(2 * rad(d) + 2 * rad(m)).toInt() + 2).filter { c -> board.passable(c) && Math.abs(board.heightAt(c) - low) <= 1 && !onBack(c, m) && fits(c, m) }
        .mapNotNull { c -> standAt(c, m, here) }
        .filter { at -> !d.onTable || Geometry.gap(at, rad(m), d.at, rad(d)) >= -Geometry.EPS }   // a base that overlaps already may stay so to [standAt]
        .minWithOrNull(compareBy({ it.distTo(here) }, { it.y }, { it.x }))
}
