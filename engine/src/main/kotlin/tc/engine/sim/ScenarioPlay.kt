package tc.engine.sim

import tc.engine.data.WeaponKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.Math

/**
 * SCENARIOS-22: what the scenario being played keeps track of in one game ([GameState.scene]). A scenario that needs more state adds it here, not to [GameState].
 * What a side picked in secret stays its own until it is [revealed]: a screen gets it only through [tc.engine.play.ViewState.picks].
 */
class SceneState {
    /** II (Rulebook p.80), by side: the ids of the enemy models it picked as Marks, and of its Asset (-1: none). */
    val marks: List<MutableList<Int>> = listOf(ArrayList(), ArrayList())
    val asset = intArrayOf(-1, -1)
    /** XI (Rulebook p.97), by side: the number of its top priority objective in [Scenario.objectives] (-1: none). */
    val priority = intArrayOf(-1, -1)
    /** By side: the ids of its Marks and Asset that it has revealed. */
    val revealed: List<MutableSet<Int>> = listOf(LinkedHashSet(), LinkedHashSet())
    /** The models that used Infiltrator special rules to deploy: set up outside their own Deployment Zone. */
    val infiltrated = HashSet<Int>()
    /** King of the Hill: the objectives each model has been on, by its id. */
    internal val climbed = HashMap<Int, HashSet<Int>>()
    /** VII (Rulebook p.89): the side that attacks; -1 in a scenario without an attacker. */
    var attacker = -1
    /** SCENARIOS-23, by side: how many models it may deploy ([ScenarioRules.deployCap]), the attacker's D3 included. */
    val cap = IntArray(2)
    /** III and VII: the Reliquaries or Supply Caches, in the order of their numbers. One that is [SceneMarker.gone] keeps its place in the list. */
    val markers = ArrayList<SceneMarker>()
    /** Relic Hunter: the Reliquaries each model has claimed; Rampage: the caches each has destroyed; No Stone Left Unturned: the wagons each has unlocked. By model id. */
    internal val claims = HashMap<Int, HashSet<Int>>()
    /** Implacable Control: for each model id the last Turn it ended its Activation by Reliquary 5 or 6, and how many Turns running. */
    internal val guarding = HashMap<Int, Pair<Int, Int>>()
    /** Into the Trenches! (IV, Rulebook p.83): by model id, the enemies it has charged while they stood in a Trench section. */
    internal val trenchCharges = HashMap<Int, HashSet<Int>>()
    /** IV: the Trench sections of the board [sectionsOf] ([sectionAreas]), so that they are looked for once. */
    internal var sectionsOf: Board? = null
    internal var sections: List<Set<Pos>> = emptyList()
    /** V (Rulebook p.85), by side: the crates its models drew supplies from, destroyed and escaped with. */
    val drawn = IntArray(2); val destroyed = IntArray(2); val escaped = IntArray(2)
    /** V, King of the Hill: how many Activations running each model has ended by the train, by its id; and the ground that counts, looked for once. */
    internal val onHill = HashMap<Int, Int>()
    internal var trackBed: Set<Pos>? = null
    /** SIM-66: for each side, the movement from every cell of V's table to a way out for a crate ([wayField]). */
    internal val wayFields = arrayOfNulls<IntArray>(2)
    /** VIII (Rulebook p.91-92): the samples each side has secured; those each model has, by its id; the models that carry samples they stole; the one whose Activation began inside a pit (-1: none). */
    val secured = IntArray(2)
    internal val securedBy = HashMap<Int, Int>()
    internal val thieves = HashSet<Int>()
    internal var rising = -1
    /** VIII: the cells of each pit, looked for once. */
    internal var pitCells: List<Set<Pos>>? = null
    /** X (Rulebook p.94-95): the cells of each Bunker, by its number; the models that have placed their Demo Charge; the Bunkers destroyed this Turn; by side, those by a cloud it controlled when the last Turn ended. */
    internal var bunkerCells: List<Set<Pos>> = emptyList()
    internal val chargesPlaced = HashSet<Int>()
    internal var blown = 0
    internal val lungs: Array<Set<Int>> = arrayOf(emptySet(), emptySet())
    /** X: the cloud that is exploding; where the last BLAST went off; whether the model that is moved by force stood in the gas before this step; the models so moved into it, with the side that did it, until their next Activation is over. */
    internal var bursting: SceneMarker? = null
    internal var blastAt: Pt? = null
    internal var choking = false
    internal val gassedBy = HashMap<Int, Int>()
    /** VI: the Dragon Hunt ([DragonPlay]). */
    val hunt = DragonPlay()
}

/** The marker picks of a side as a screen shows them ([tc.engine.play.ViewState.picks]): model ids, and the number of an objective; -1 for none (or not revealed). */
@kotlinx.serialization.Serializable data class ScenePicks(val marks: List<Int> = emptyList(), val asset: Int = -1, val priority: Int = -1) {
    val empty: Boolean get() = marks.isEmpty() && asset < 0 && priority < 0
}

/** What [side] picked, whole ([own]) or only what it has revealed: all of it once the game is over (Rulebook p.80). */
fun GameState.picksOf(side: Int, own: Boolean): ScenePicks {
    if (scenario.rules.secretPicks == SecretPicks.NONE) return ScenePicks()
    val all = own || over; val seen = scene.revealed[side]
    return ScenePicks(scene.marks[side].filter { all || it in seen }, scene.asset[side].let { if (all || it in seen) it else -1 }, if (all) scene.priority[side] else -1)
}

/** The lines of a screen that tells a player its own picks and what the opponent has revealed of [theirs]. */
fun GameState.picksLines(mine: ScenePicks, theirs: ScenePicks): List<String> = buildList {
    fun shown(id: Int) = model(id).let { if (it.alive) name(it) else Tr.t("scene.out", "m" to name(it)) }
    for ((p, own) in listOf(mine to true, theirs to false)) {
        if (p.marks.isNotEmpty()) add(Tr.t(if (own) "scene.your_marks" else "scene.their_marks", "list" to p.marks.joinToString { shown(it) }))
        if (p.asset >= 0) add(Tr.t(if (own) "scene.your_asset" else "scene.their_asset", "m" to shown(p.asset)))
        if (p.priority in scenario.objectives.indices) add(Tr.t(if (own) "scene.your_priority" else "scene.their_priority", "o" to objectiveName(p.priority)))
    }
}

private val DETAIL = tc.engine.play.LogText.DETAIL
private fun side(s: Int) = 'A' + s

// ---------- after deployment ----------

private fun isElite(m: ModelState) = "ELITE" in m.def.keywords

/** The AI's Asset: its ELITE model that is safest: far from the enemy, one that fights from the back, well armoured. */
private fun GameState.safestElite(options: List<ModelState>): Int = options.indices.maxByOrNull { i ->
    val m = options[i]
    val foe = if (!m.onTable) 24.0 else enemiesOf(m).filter { it.onTable }.minOfOrNull { gapIn(m, m.pos, it, it.pos) } ?: 24.0
    foe + (if (Deployment.backRanks(m)) 8.0 else 0.0) + 2.0 * tc.engine.rules.Resolver.armourOf(data, m.def.key) + (if (tc.engine.rules.Resolver.hasTough(data, m.def.key)) 4.0 else 0.0) - i / 100.0
} ?: 0

/** The AI's top priority objective: the one nearest its own models. */
private fun GameState.nearestObjective(s: Int): Int = scenario.objectives.indices.minByOrNull { i ->
    models.filter { it.side == s && it.onTable }.sumOf { board.objectiveSteps(scenario.objectives[i], it.pos) } * 10 + i
} ?: 0

/**
 * After deployment each side picks in secret what its scenario asks for (II, Rulebook p.80; XI, p.97). [chooser]: who answers for a side, null for the AI: the
 * three enemy ELITE models worth most and its safest ELITE model; the objective nearest its models. The log says only that it is done.
 */
internal fun GameState.secretPicks(chooser: (side: Int) -> ((ChoiceCard) -> Int)?) {
    val kind = scenario.rules.secretPicks
    if (kind == SecretPicks.NONE) return
    for (s in 0..1) {
        fun ask(card: ChoiceCard) = chooser(s)?.invoke(card) ?: card.suggested
        if (kind == SecretPicks.PRIORITY) {
            val os = scenario.objectives
            if (os.isNotEmpty()) scene.priority[s] = ask(ChoiceCard(Tr.t("scene.priority_title"), Tr.t("scene.priority_ask"), os.indices.map { objectiveName(it) }, nearestObjective(s)))
            continue
        }
        val left = models.filter { it.side != s && it.alive && isElite(it) }.sortedByDescending { aiWorth(it) }.toMutableList()
        for (k in 1..3) {
            if (left.isEmpty()) break
            val m = left.getOrNull(ask(ChoiceCard(Tr.t("scene.mark_title", "k" to k), Tr.t("scene.mark_ask"), left.map { name(it) } + Tr.t("scene.no_more_marks"), 0))) ?: break
            left -= m; scene.marks[s] += m.id
        }
        val mine = models.filter { it.side == s && it.alive && isElite(it) }
        if (mine.isNotEmpty()) scene.asset[s] = mine[ask(ChoiceCard(Tr.t("scene.asset_title"), Tr.t("scene.asset_ask"), mine.map { name(it) }, safestElite(mine)))].id
    }
    note(Tr.t(if (kind == SecretPicks.MARKS) "log.scene.marks_picked" else "log.scene.priority_picked"))
}

/** Objective number [i] as the picks name it: its number, and the place of its marker. */
fun GameState.objectiveName(i: Int): String = scenario.objectives[i].let { o -> Tr.t("scene.objective", "n" to i + 1, "x" to o.x, "y" to o.y) }

/** [s] shows that [m] is its Mark or its Asset (Rulebook p.80: when a Glorious Deed asks for it, and at the end of the game). */
private fun GameState.reveal(s: Int, m: ModelState) {
    if (!scene.revealed[s].add(m.id)) return
    note(DETAIL + Tr.t(if (m.id == scene.asset[s]) "log.scene.asset_revealed" else "log.scene.mark_revealed", "side" to side(s), "m" to name(m)))
}

// ---------- objectives ----------

/** [m] stands on objective [o]. */
internal fun GameState.onObjective(o: Pos, p: Pos): Boolean = p in board.objectiveArea(o)
private fun GameState.objectiveAt(p: Pos): Int = scenario.objectives.indexOfFirst { onObjective(it, p) }

/** Inches from [m]'s base, with its centre at [at], to the piece of objective [o]: 0 on it. */
internal fun GameState.objectiveGap(o: Pos, m: ModelState, at: Pt = m.at): Double = board.objectiveArea(o).minOf { Geometry.baseToCell(at, rad(m), it.flat) }

/** How tall the piece of objective [o] is: its highest point, walls and decks included. */
fun Board.objectiveHeight(o: Pos): Int = objectiveArea(o).maxOf { heightAt(it) }

/** XI (Rulebook p.97): with models of both sides on the piece the side with the higher one controls it; null when that settles nothing. */
internal fun GameState.higherOn(area: Set<Pos>): Int? {
    if (!scenario.rules.controlByHeight) return null
    val top = arrayOfNulls<Int>(2)
    for (m in models) if (m.onTable && m.side != NEUTRAL && m.pos in area) standHeight(m.pos, m).let { h -> if (h > (top[m.side] ?: Int.MIN_VALUE)) top[m.side] = h }
    val a = top[0]; val b = top[1]
    return if (a == null || b == null || a == b) null else if (a > b) 0 else 1
}

/**
 * XI (Rulebook p.97): "The side of these terrain pieces have steps and handholds and can be crossed as if they are Open terrain": a step of more than 1" up or down
 * an objective piece. Walked like a ladder (MOVE-5): no Risky roll, no Fall, and the movement of its height. It is still an edge for a model that is thrown
 * or knocked over it ([ledge]). SCENARIOS-25: the same for the sides of V's embankments (p.84, [Board.openSides]).
 */
internal fun GameState.handholds(from: Pos, to: Pos, m: ModelState?): Boolean {
    val faces = openFaces ?: return false
    if (cheb(from, to) != 1) return false
    val a = standHeight(from, m); val b = standHeight(to, m)
    return (Math.abs(a - b) > 1 || riseOf(from, to, m) > 1) && (if (a > b) from else to) in faces
}

/** What the AI wants to stand on: an objective, by how many cells [steps] a cell is from it, and what being on it ([on]) or beside it ([near]) is worth. */
internal class Goal(val on: Double, val near: Double = 0.0, val steps: (Pos) -> Int)

/** SCENARIOS-22: the goals of [m]'s side in its scenario, for `aiObjectiveValue`: worth more the more Turns are left to score them, and less when the side holds them already. [forDeeds]: the `deeds` of [markerGoals]. */
internal fun GameState.goals(m: ModelState, forDeeds: Boolean = true): List<Goal> {
    if (scenario.rules.hasMarkers) return markerGoals(m, forDeeds)
    if (scenario.rules.sections != null) return sectionGoals(m)
    if ("Trench Raider" in scenario.deedVp && "Trench Raider" !in deeds[m.side]) {
        val v = scenario.deedVp.getValue("Trench Raider") * 12.0 * 2
        return raidSections(m.side).map { sec -> Goal(v) { p -> sec.minOf { cheb(p, it) } } }
    }
    val r = scenario.rules
    if (scenario.vpPerObjectiveEachTurn == 0) return emptyList()
    val turns = minOf((maxTurns - turn + 1).coerceAtLeast(1), 3)
    return scenario.objectives.mapIndexed { i, o ->
        // SIM-60: a side knows only its own top priority, not that of an enemy it weighs
        val last = if (i == scene.priority[m.side] && active.let { it == null || it.side == m.side }) 12.0 * r.priorityVp else 0.0
        val near = r.nearVp * 12.0 * turns
        Goal((scenario.vpPerObjectiveEachTurn * 12.0 * turns + near + last) * (if (objectiveController(o) == m.side) 0.6 else 1.0), near) { board.objectiveSteps(o, it) }
    }
}

// ---------- during the game ----------

/** King of the Hill (XI, Rulebook p.97): [m] is at [p]; a model that has been on all the objectives completes it. A model that crosses a piece has been on it. */
internal fun GameState.visit(m: ModelState, p: Pos = m.pos) {
    if ("King of the Hill" !in scenario.deedVp || !m.onTable) return
    val i = objectiveAt(p)
    if (i < 0) return
    val been = scene.climbed.getOrPut(m.id) { HashSet() }
    if (been.add(i) && been.size == scenario.objectives.size) deed(m.side, "King of the Hill", m)
}
internal fun GameState.visitAll() { if ("King of the Hill" in scenario.deedVp) for (m in models) visit(m) }

/** The deeds and VP of the scenario for an enemy [t] that [a] took Out of Action with [w]. [fell]: the Fall did it, not the attack itself (Rulebook p.78). */
internal fun GameState.sceneKill(a: ModelState, w: tc.engine.data.WeaponDef, t: ModelState, dive: Boolean, fell: Boolean) {
    val s = a.side; val melee = w.kind == WeaponKind.MELEE
    markerKill(a, t)
    if (scenario.rules.diveVp > 0 && dive && melee && !fell) {
        vp[s] += scenario.rules.diveVp
        note(DETAIL + Tr.t("log.scene.dive_vp", "side" to side(s), "vp" to scenario.rules.diveVp, "m" to name(a)))
    }
    if (a.id == scene.asset[s] && t.id in scene.marks[s]) { reveal(s, a); reveal(s, t); deed(s, "High Risk, High Reward", a) }
    if (fell) return
    trainKill(a, w, t)
    pitKill(a, w, t)
    gasKill(a, w, t)
    if (scenario.rules.sections != null) for (d in trenchDeeds(a, w, t, attackContext(a, w, t, dive = dive).range)) deed(s, d, a)
    if ("Castle Raider" in scenario.deedVp && melee && objectiveAt(t.pos) >= 0 && attackContext(a, w, t, dive = dive).targetInCover) deed(s, "Castle Raider", a)
    if ("Down with You" in scenario.deedVp && w.kind == WeaponKind.RANGED) {
        val from = objectiveAt(a.pos); val on = objectiveAt(t.pos)
        if (from >= 0 && on >= 0 && from != on && board.objectiveHeight(scenario.objectives[on]) > board.objectiveHeight(scenario.objectives[from])) deed(s, "Down with You", a)
    }
}

/**
 * SIM-60: what it scores the side of [a] to take [t] Out of Action with [w], to the AI: 12 for each Victory Point, as [sceneKill], [marksDown] and [scoreRaid] would give them; a deed
 * the side has already counts nothing. [ctx]: the attack, from [aPos] at [tPos]. It reads only what the side of [a] picked itself, never the other's picks.
 */
internal fun GameState.sceneKillWorth(a: ModelState, w: tc.engine.data.WeaponDef, t: ModelState, ctx: tc.engine.rules.AttackContext, aPos: Pos, tPos: Pos): Double {
    val r = scenario.rules; val s = a.side
    if (s == NEUTRAL) return 0.0
    if (r.dragon != null) return 12.0 * dragonKillVp(a, w, t, aPos, tPos)
    if ((r.secretPicks == SecretPicks.NONE && !r.hasMarkers && r.sections == null) || t.side == s) return 0.0
    if (r.crates != null) return trainKillWorth(a, w, t)
    if (r.pits != null) return sampleKillWorth(a, w, t)
    if (r.bunkers != null) return bunkerKillWorth(a, w, t, aPos)
    if (r.hasMarkers) return 12.0 * markerKillVp(a, t, tPos)
    if (r.sections != null) return 12.0 * trenchDeeds(a, w, t, ctx.range).sumOf { scenario.deedVp.getValue(it) }
    val melee = w.kind == WeaponKind.MELEE; val dive = ctx.divingCharge; var n = 0
    fun open(deed: String) = deed in scenario.deedVp && deed !in deeds[s]
    fun worth(deed: String) = scenario.deedVp.getValue(deed)
    if (t.id in scene.marks[s]) {
        n += r.markVp
        if (a.id == scene.asset[s] && open("High Risk, High Reward")) n += worth("High Risk, High Reward")
        if (open("Kill their Leaders") && scene.marks[s].none { it != t.id && model(it).alive }) n += worth("Kill their Leaders")
    }
    if (dive && melee) { n += r.diveVp; if (open("Death From Above")) n += worth("Death From Above") }
    if (open("Castle Raider") && melee && ctx.targetInCover && objectiveAt(tPos) >= 0) n += worth("Castle Raider")
    if (!melee) {
        if (open("Down with You")) {
            val from = objectiveAt(aPos); val on = if (from < 0) -1 else objectiveAt(tPos)
            if (on >= 0 && from != on && board.objectiveHeight(scenario.objectives[on]) > board.objectiveHeight(scenario.objectives[from])) n += worth("Down with You")
        }
        if (open("Sharpshooter") && "ELITE" in t.def.keywords && ctx.range == tc.engine.rules.RangeBand.LONG && (coverKeyword(a) || inCover(t, a, tPos, aPos))) n += worth("Sharpshooter")
    }
    return 12.0 * n
}

/** Back to the Mud (XI, Rulebook p.97): [m] stood at [from], Fell and is Out of Action. [by]: the side that made it Fall; it counts only against the other side. */
internal fun GameState.sceneFall(m: ModelState, from: Pos?, by: Int?, who: ModelState? = null) {
    if (from != null && by != null && by != m.side && !m.alive && "Back to the Mud" in scenario.deedVp && objectiveAt(from) >= 0) deed(by, "Back to the Mud", who)
}

/** Kill their Leaders (II, Rulebook p.80): every Mark of a side is Out of Action, whatever took them. */
internal fun GameState.marksDown() {
    if (scenario.rules.secretPicks != SecretPicks.MARKS) return
    for (s in 0..1) {
        val marks = scene.marks[s].map { model(it) }
        if (marks.isEmpty() || marks.any { it.alive } || "Kill their Leaders" in deeds[s]) continue
        marks.forEach { reveal(s, it) }
        deed(s, "Kill their Leaders", active?.takeIf { it.side == s })   // the model that took the last one Out of Action (p.80)
    }
}

/** Whether [m] can still score Linebreaker (II, Rulebook p.80): its side's Asset, which did not infiltrate. */
internal fun GameState.linebreaker(m: ModelState): Boolean =
    "Linebreaker" in scenario.deedVp && m.id == scene.asset[m.side] && m.alive && m.onTable && m.id !in scene.infiltrated && "Linebreaker" !in deeds[m.side]

/** Linebreaker (II, Rulebook p.80): [m]'s Activation has ended; the Asset that did not infiltrate ends it in the enemy Deployment Zone. */
internal fun GameState.sceneActivationEnd(m: ModelState) {
    guardRelic(m)
    trainActivationEnd(m)
    scene.gassedBy.remove(m.id)
    if (linebreaker(m) && Deployment.inZone(this, 1 - m.side, m.pos)) { reveal(m.side, m); deed(m.side, "Linebreaker", m) }
}

/** II (Rulebook p.80): one of side [s]'s models is within 1" of the objective whose marker is at [o]. */
internal fun GameState.nearObjective(o: Pos, s: Int): Boolean = models.any { it.side == s && it.onTable && objectiveGap(o, it) <= 1 + Geometry.EPS }

/** The end of a Turn, before the VP for objectives held: II's 1 VP for each objective within 1" of one of a side's models (Rulebook p.80). */
internal fun GameState.sceneTurnEnd() {
    scoreClaims()
    scoreSections()
    scoreBunkers()
    val near = scenario.rules.nearVp
    if (near > 0) for (o in scenario.objectives) for (s in 0..1) if (nearObjective(o, s)) {
        vp[s] += near
        note(Tr.t("log.scene.near_vp", "side" to side(s), "x" to o.x, "y" to o.y, "vp" to near))
    }
}

/** The VP scored only at the end of the game, after the last Turn's (Rulebook p.78): II's Marks and Asset (p.80), XI's top priority objectives (p.97). */
internal fun GameState.sceneGameEnd() {
    val r = scenario.rules
    marksDown()
    scoreRaid()
    scoreCrates()
    scoreSamples()
    scoreHeldBunkers()
    fun score(s: Int, n: Int, key: String, vararg args: Pair<String, Any?>) { vp[s] += n; note(Tr.t(key, "side" to side(s), "vp" to n, *args)) }
    if (r.secretPicks == SecretPicks.MARKS) for (s in 0..1) {
        scene.marks[s].forEach { reveal(s, model(it)) }
        val out = scene.marks[s].count { !model(it).alive }
        if (out > 0) score(s, out * r.markVp, "log.scene.marks_vp", "n" to out)
        val asset = scene.asset[s].takeIf { it >= 0 }?.let { model(it) } ?: continue
        reveal(s, asset)
        if (asset.alive) score(s, r.assetVp, "log.scene.asset_vp", "m" to name(asset))
    }
    if (r.secretPicks == SecretPicks.PRIORITY) for (s in 0..1) for (of in listOf(s, 1 - s)) {
        val i = scene.priority[of]
        if (i in scenario.objectives.indices && objectiveController(scenario.objectives[i]) == s) score(s, r.priorityVp, if (of == s) "log.scene.own_priority_vp" else "log.scene.their_priority_vp", "o" to objectiveName(i))
    }
}
