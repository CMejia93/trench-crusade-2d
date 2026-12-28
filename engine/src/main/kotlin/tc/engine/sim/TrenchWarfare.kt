package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.Math
import tc.engine.roster.ForcePick
import tc.engine.roster.Rosters
import tc.engine.rules.RangeBand

// SCENARIOS-24: what IV Trench Warfare (Rulebook p.82-83) adds: the defender's halved Force, its Trench sections, its Mine Markers, a last Turn that is rolled
// for, and the Glorious Deeds. All of it hangs on [ScenarioRules], so that V, VIII and X can ask for the same rules with numbers of their own.

private val DETAIL = tc.engine.play.LogText.DETAIL
private fun side(s: Int) = 'A' + s

// ---------- the roles and the Force ----------

/** One model a side may leave out of its halved Force. [cost]: what it counts for, its Trench Companion included. */
@Serializable data class ForceRow(val id: Int, val name: String, val cost: Int, val elite: Boolean = false, val leader: Boolean = false)
/** One way to halve a Force: at most [ducats] of Cost and [models] models; [suggested]: the best Force it allows, by model id. */
@Serializable data class ForceHalf(val byModels: Boolean, val ducats: Int, val models: Int, val suggested: List<Int>)

/**
 * SCENARIOS-24: a side halves its ducats or its models (Rulebook p.82) and says which models play. [suggested]: the place in [halves] of the better one.
 * The answer ([ForceCard.answer]) is a list of numbers: the place in [halves], then the ids of the models that play. [side]: whose Force it is where both
 * players halve theirs (SCENARIOS-32); -1 where only one does.
 */
@Serializable data class ForceCard(val rows: List<ForceRow>, val halves: List<ForceHalf>, val suggested: Int, val side: Int = -1) {
    fun rules(half: Int): ForcePick = halves[half].let { h -> ForcePick(rows.map { ForcePick.Candidate(it.id, it.cost, 0, it.elite, it.leader) }, h.ducats, h.models) }
    /** Why the models [ids] cannot be the Force under [half]; empty when they can. */
    fun problems(half: Int, ids: Collection<Int>): List<String> = rules(half).problems(ids)
    fun answer(half: Int, ids: Collection<Int>): List<Int> = listOf(half) + ids
    val auto: List<Int> get() = answer(suggested, halves[suggested].suggested)
    fun fits(answer: List<Int>): Boolean = answer.isNotEmpty() && answer[0] in halves.indices && answer.drop(1).let { ids -> ids.size == ids.toSet().size && ids.all { i -> rows.any { it.id == i } } && problems(answer[0], ids).isEmpty() }
}

/** Who attacks: as a campaign settled it, else the side with more models, on a tie as the winner of a roll-off picks (Rulebook p.82, p.89). */
internal fun GameState.settleRoles(rng: Rng, choose: (side: Int) -> ((ChoiceCard) -> Int)?) {
    if (!scenario.rules.force.roles || scene.attacker >= 0) return
    val n = IntArray(2) { s -> models.count { it.side == s } }
    scene.attacker = if (scenario.rules.force.attacker >= 0) scenario.rules.force.attacker else if (n[0] != n[1]) (if (n[0] > n[1]) 0 else 1) else {
        val w = rollOff(this, rng)
        val card = ChoiceCard(Tr.t("scene.roles_title"), Tr.t("scene.roles_ask"), listOf(Tr.t("scene.attacker"), Tr.t("scene.defender")), 1)
        if ((choose(w)?.invoke(card) ?: card.suggested) == 0) w else 1 - w
    }
    note(Tr.t("log.scene.roles", "a" to 'A' + scene.attacker, "d" to 'A' + (1 - scene.attacker)))
}

/** The choice of [s], which halves its Force. The ducats a side can spend in a one-off game are those of its own warband, gun batteries included (they stay). */
internal fun GameState.forceCard(s: Int): ForceCard {
    val mine = models.filter { it.side == s && it.alive && !isCompanion(it) }
    val rows = mine.map { m -> ForceRow(m.id, name(m), cost(m) + (companionOf(m)?.let { cost(it) } ?: 0), "ELITE" in m.def.keywords, isLeader(m)) }
    val guns = batteries.count { it.owner == s } * (data.weapons[Rosters.GUN_BATTERY]?.cost ?: 0)
    val total = rows.sumOf { it.cost } + guns
    val all = mine.zip(rows) { m, r -> ForcePick.Candidate(m.id, r.cost, aiWorth(m), r.elite, r.leader) }
    fun half(byModels: Boolean, p: ForcePick) = ForceHalf(byModels, p.ducats, p.models, p.auto())
    val halves = listOf(half(false, ForcePick(all, maxOf(0, ForcePick.halvedDucats(all, total, rows.size).ducats - guns), rows.size)), half(true, ForcePick.halvedModels(all, total - guns, rows.size)))
        .filter { it.suggested.isNotEmpty() }
    return ForceCard(rows, halves, halves.indices.maxBy { i -> halves[i].suggested.sumOf { id -> aiWorth(model(id)) } }, if (scenario.rules.force.halved == HalvedForce.BOTH) s else -1)
}

/**
 * Before anything else of the game: the roles, the sides of the table and the halved Force of a scenario that has one (IV, Rulebook p.82). A campaign has halved it
 * already ([ForceRules.attacker]). [force]: who picks the Force of a side; null for the AI. SCENARIOS-32: where both halve theirs (VIII, p.91) side A picks first, and
 * nothing of it is shown, in the log or on the table, until side B has picked too.
 */
internal fun GameState.settleForce(rng: Rng, choose: (side: Int) -> ((ChoiceCard) -> Int)?, force: (side: Int) -> ((ForceCard) -> List<Int>)?) {
    val r = scenario.rules
    if (r.force.halved == HalvedForce.NONE && !r.attackerLeft) return
    settleRoles(rng, choose)
    if (r.attackerLeft) leftSide = scene.attacker
    if (r.force.halved == HalvedForce.NONE || r.force.attacker >= 0) return
    val sides = when (r.force.halved) { HalvedForce.BOTH -> listOf(0, 1); HalvedForce.ATTACKER -> listOf(scene.attacker); else -> listOf(1 - scene.attacker) }
    val picks = sides.map { s -> val card = forceCard(s); Triple(s, card, force(s)?.invoke(card)?.takeIf { card.fits(it) } ?: card.auto) }
    for ((s, card, pick) in picks) halveForce(s, card, pick)
}

private fun GameState.halveForce(s: Int, card: ForceCard, pick: List<Int>) {
    val plays = pick.drop(1).toSet()
    for (m in models.filter { it.side == s && (ownerOf(it) ?: it).id !in plays }) leaveOut(m)
    if (models.none { it.side == s && !it.benched && "piece-of-silver" in it.def.gear }) silver[s] = 0
    note(Tr.t(if (card.halves[pick[0]].byModels) "log.scene.force_models" else "log.scene.force_ducats", "side" to side(s), "n" to plays.size, "of" to card.rows.size,
        "cost" to card.rows.filter { it.id in plays }.sumOf { it.cost }))
}

/** [m] is not in the halved Force: it takes no part in the match, and is no casualty of it. */
internal fun leaveOut(m: ModelState) { m.status = Status.OUT; m.freed = true; m.benched = true; m.pos = Pos(-1, -1) }

// ---------- the Trench sections ----------

/** The cells inside each Trench section dug in the right Deployment Zone, from the top of the table down (IV, Rulebook p.82), those at least 6" long only (p.83). */
fun Board.sectionAreas(): List<Set<Pos>> = features.filter { Maps.isZoneTrench(it) }
    .map { f -> f.cells.filterTo(LinkedHashSet<Pos>()) { it.up == 0 && at(it) == Terrain.TRENCH && it.x > fieldRight - zoneRight } }
    .filter { a -> a.isNotEmpty() && a.maxOf { it.y } - a.minOf { it.y } + 1 >= 6 }.sortedWith(compareBy({ a -> a.minOf { it.y } }, { a -> a.minOf { it.x } }))

/** The Trench section [p] lies in, of a scenario that scores them; -1 for none. */
internal fun GameState.sectionAt(p: Pos): Int = if (scenario.rules.sections == null) -1 else sections().indexOfFirst { p in it }
private fun GameState.sections(): List<Set<Pos>> { if (scene.sectionsOf !== board) { scene.sectionsOf = board; scene.sections = board.sectionAreas() }; return scene.sections }

/** What a Trench section scores each side (attacker, defender) with [a] attackers and [d] defenders in it (Rulebook p.83). */
internal fun SectionRules.score(a: Int, d: Int): Pair<Int, Int> =
    (if (a == 0) 0 else if (d == 0) clearedVp else takenVp) to (if (d == 0) 0 else if (a == 0) aloneVp else heldVp)

/** How many models of each side are in [area], [but] left out; a model Down in it counts, as on an objective. */
private fun GameState.countIn(area: Set<Pos>, but: ModelState? = null): IntArray = IntArray(2).also { n -> for (m in models) if (m !== but && m.alive && m.onTable && m.side != NEUTRAL && m.pos in area) n[m.side]++ }

/** APP-242: the VP each Trench section would score each side, by side, if the Turn ended now (IV, Rulebook p.83); none before the attacker is settled. */
fun GameState.sectionPoints(): List<IntArray> {
    val r = scenario.rules.sections ?: return emptyList()
    return sections().map { area ->
        val out = IntArray(2)
        if (scene.attacker >= 0) { val n = countIn(area); val (a, d) = r.score(n[scene.attacker], n[1 - scene.attacker]); out[scene.attacker] = a; out[1 - scene.attacker] = d }
        out
    }
}

/** The side that would score more from each Trench section if the Turn ended now ([sectionPoints]); -1: nobody. */
fun GameState.sectionLeaders(): List<Int> = sectionPoints().map(::leaderOf)

/** The end of a Turn in IV (Rulebook p.83): the VP of each Trench section. */
internal fun GameState.scoreSections() {
    sectionPoints().forEachIndexed { i, points ->
        for ((s, gain) in listOf(scene.attacker, 1 - scene.attacker).map { it to points.getOrElse(it) { 0 } }) if (gain > 0) { vp[s] += gain; note(Tr.t("log.scene.section_vp", "side" to side(s), "n" to i + 1, "vp" to gain)) }
    }
}

/** What the AI wants of the Trench sections: to be in the one where [m] changes the VP of the Turns to come most, for its own side and against the other. */
internal fun GameState.sectionGoals(m: ModelState): List<Goal> {
    val r = scenario.rules.sections ?: return emptyList()
    val turns = minOf((maxTurns - turn + 1).coerceAtLeast(1), 3)
    val attacks = m.side == scene.attacker
    fun lead(a: Int, d: Int) = r.score(a, d).let { (x, y) -> if (attacks) x - y else y - x }
    return sections().map { area ->
        val n = countIn(area, but = m); val a = n[scene.attacker]; val d = n[1 - scene.attacker]
        val gain = (if (attacks) lead(a + 1, d) else lead(a, d + 1)) - lead(a, d)
        Goal(SECTION_VP * turns * maxOf(gain.toDouble(), SECTION_SPARE)) { p -> area.minOf { cheb(p, it) } }
    }
}
/** What a VP of a section is worth to the AI (measured: at 12, as for an objective, the attacker stood off and won 20% of 816 games; at 60 it goes in), and the least it makes of a section where one model more changes nothing: friends there may fall. */
private const val SECTION_VP = 60.0
private const val SECTION_SPARE = 0.4

// ---------- the last Turn ----------

/** The end of the scenario's last Turn (IV, Rulebook p.83; VI, p.88): the attacker, or the side with the Initiative where nobody attacks, rolls a D6 and on [ScenarioRules.endRoll] or more one more Turn is played. */
internal fun GameState.rollForLastTurn(rng: Rng) {
    val on = scenario.rules.endRoll
    if (on == 0 || turn != scenario.turns || maxTurns != scenario.turns) return
    val s = if (scene.attacker >= 0) scene.attacker else initiative; val roll = d6(s, rng)
    if (roll >= on) maxTurns++
    note(Tr.t(if (roll >= on) "log.scene.one_more_turn" else "log.scene.no_more_turns", "side" to side(s), "roll" to roll, "n" to maxTurns))
}

// ---------- the Mine Markers ----------

/** SCENARIOS-24: a Mine Marker of the scenario (Slaughter Mines, Rulebook p.83), its middle on [at]; [side] set it up. A model that moves within [reach]" has it revealed. */
class MineMarker(val number: Int, val at: Pt, val side: Int, val reach: Int, val height: Double) {
    /** Live or a dud: only [side] knows, until it is [known]: revealed, but not set off by a model with NEGATE MINED. */
    var live = false
    var known = false
}

/** The Mine Markers still on the table. */
fun GameState.mineMarkers(): List<MineMarker> = mines.mapNotNull { it.marker }

/** Whether [mine] goes off for [m] with its base on [p]: in contact with a MINED piece (Rulebook p.26), within reach of a Mine Marker (p.83); a FLYING model only in contact with it. */
internal fun GameState.minedAt(mine: GameState.Mine, m: ModelState, p: Pos): Boolean {
    val k = mine.marker ?: return if (m === dragon) mine.cells.any { it.up == p.up && Geometry.baseToCell(Pt.centreOf(p), rad(m), it) <= Geometry.CONTACT + Geometry.EPS } else mine.cells.any { besideMine(it, p) }
    if (cheb(k.at.cell, p) > k.reach + 3) return false
    return Geometry.edgeDistance(ptOf(m, p), rad(m), standing(p, m), k.at, Geometry.radius(MARKER_MM), k.height) <= (if (isFlying(m)) Geometry.CONTACT else k.reach.toDouble()) + Geometry.EPS
}

/** The chance that [mine] is one, as [side] knows it: a Mine Marker of its own is live or a dud, one of the other side's is live as often as those not revealed yet are. */
fun GameState.mineChance(mine: GameState.Mine, side: Int): Double {
    val k = mine.marker ?: return 1.0
    if (k.known) return 1.0
    if (k.side == side) return if (k.live) 1.0 else 0.0
    val hidden = mineMarkers().filter { it.side == k.side && !it.known }
    return hidden.count { it.live }.toDouble() / hidden.size
}

/** The cells of the Mine Placement Area (Rulebook p.82): the 12" before the defender's Deployment Zone, where a marker can lie on the ground. */
internal fun GameState.mineGround(r: MineRules): List<Pos> {
    val b = board; val d = 1 - scene.attacker
    val xs = if (Deployment.isLeft(this, d)) (b.fieldLeft + b.zoneDepth) until (b.fieldLeft + b.zoneDepth + r.depth) else (b.fieldRight + 1 - b.zoneRight - r.depth)..(b.fieldRight - b.zoneRight)
    return (0 until b.height).flatMap { y -> xs.map { Pos(it, y) } }.filter { b.inBounds(it) && b.passable(it) && !b.dangerous(it) }
}

/** SCENARIOS-28: the cells of the defender's own Deployment Zone where some of the markers may lie too (X, Rulebook p.94); none in IV. */
private fun GameState.mineZone(r: MineRules): List<Pos> = if (r.inZone == 0) emptyList() else
    Deployment.zoneCells(this, 1 - scene.attacker).filter { it.up == 0 && board.passable(it) && !board.dangerous(it) }

/** Where the AI puts [n] markers on [ground]: in two staggered rows across the table, more than their reach (that of the gas they leave, in X) before its own zone so that its own models can come out. */
private fun GameState.aiMinefield(ground: List<Pos>, n: Int, r: MineRules): List<Pos> {
    val left = Deployment.isLeft(this, 1 - scene.attacker)
    val from = if (left) ground.minOf { it.x } else ground.maxOf { it.x }
    val out = ArrayList<Pos>(); val row = (n + 1) / 2
    for (k in 0 until n) {
        val back = k % 2 == 0; val i = k / 2
        val y = ((i + (if (back) 0.25 else 0.75)) * board.height / row).toInt()
        val x = (if (left) 1 else -1) * (if (r.gas) (if (back) GAS_REACH + 2 else GAS_REACH + r.reach + 4) else if (back) r.reach + 2 else minOf(r.depth - 1, 2 * r.reach + 4)) + from
        out += ground.filter { it !in out }.minWith(compareBy({ (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) }, { it.y }, { it.x }))
    }
    return out
}

/**
 * The defender sets up its Mine Markers and picks the live ones in secret (IV, Rulebook p.82). [chooser]: who answers for it; null for the AI, which lays them across
 * the table and draws the live ones. A player may leave the rest to it at any point.
 */
internal fun GameState.setUpMines(rng: Rng, chooser: (side: Int) -> ((CellCard) -> Pos)?) {
    val r = scenario.rules.mines ?: return
    val d = 1 - scene.attacker; val ask = chooser(d); val who = models.first { it.side == d && it.alive }
    val ground = mineGround(r); val zone = mineZone(r); val placed = ArrayList<Pos>(); val auto = Pos(-1, -1)
    val n = minOf(r.markers, ground.size)
    fun put(at: Pos) { placed += at; val pt = Pt.centreOf(at); mines += GameState.Mine(setOf(at), -1, MineMarker(placed.size, pt, d, r.reach, standing(at))) }
    var rest = ask == null
    val plan = aiMinefield(ground, n, r)
    while (placed.size < n) {
        val open = (if (placed.count { it in zone } < r.inZone) ground + zone else ground).filter { it !in placed }
        val best = plan.firstOrNull { it !in placed } ?: open.first()
        val at = if (rest) best else ask!!(CellCard(who, Tr.t("scene.mine_title", "k" to placed.size + 1, "n" to n), if (r.gas) Tr.t("scene.gas_mine_ask", "reach" to r.reach, "zone" to r.inZone) else Tr.t("scene.mine_ask", "reach" to r.reach), open, best, auto, Tr.t("scene.mine_rest")))
        if (at == auto) rest = true else put(if (at in open) at else best)
    }
    // the draw is made whoever picks, so the dice after it are the same
    val drawn = placed.indices.toMutableList().also { l -> for (i in l.lastIndex downTo 1) { val j = rng.nextInt(i + 1); val x = l[i]; l[i] = l[j]; l[j] = x } }
    val live = LinkedHashSet<Int>(); val want = minOf(r.live, n)
    rest = ask == null
    while (live.size < want) {
        val best = drawn.first { it !in live }
        val at = if (rest) placed[best] else ask!!(CellCard(who, Tr.t("scene.live_title", "k" to live.size + 1, "n" to want), Tr.t("scene.live_ask"), placed.filterIndexed { i, _ -> i !in live }, placed[best], auto, Tr.t("scene.live_rest")))
        if (at == auto) rest = true else live += placed.indexOf(at).takeIf { it >= 0 && it !in live } ?: best
    }
    mineMarkers().forEachIndexed { i, k -> k.live = i in live }
    note(Tr.t("log.scene.mines_laid", "side" to side(d), "n" to n, "live" to want))
}

// ---------- special deployment ----------

/** Whether [m] may be set up on [p] outside its own zone: the attacker's special deployment stays near its Deployment Zone (IV, Rulebook p.83: 12"). */
internal fun GameState.nearEnough(m: ModelState, p: Pos): Boolean {
    val most = scenario.rules.attackerNear
    if (most == 0 || m.side != scene.attacker) return true
    val x = ptOf(m, p).x / 100.0; val b = board
    val out = if (Deployment.isLeft(this, m.side)) x - (b.fieldLeft + b.zoneDepth) else b.fieldRight + 1 - b.zoneRight - x
    return out - rad(m) <= most + Geometry.EPS
}

// ---------- the Glorious Deeds ----------

/** Into the Trenches! (IV, Rulebook p.83): [m] has charged [t], and t stands in a Trench section. */
internal fun GameState.trenchCharge(m: ModelState, t: ModelState) { if ("Into the Trenches!" in scenario.deedVp && sectionAt(t.pos) >= 0) scene.trenchCharges.getOrPut(m.id) { tc.engine.platform.HashSet() }.add(t.id) }

/** The deeds of IV (Rulebook p.83) that [a] completes by taking [t] Out of Action with [w] at [range]; the same for the AI, which weighs them ([sceneKillWorth]). */
internal fun GameState.trenchDeeds(a: ModelState, w: WeaponDef, t: ModelState, range: RangeBand): List<String> = buildList {
    if (w.kind == WeaponKind.RANGED && range == RangeBand.LONG) add("Good Hunting")
    if (a.id == active?.id && t.id in act.retreatedFrom) add("Headshot")
    if (w.kind == WeaponKind.MELEE && t.id in scene.trenchCharges[a.id].orEmpty()) add("Into the Trenches!")
}.filter { it in scenario.deedVp && it !in deeds[a.side] }

/** Survive to Tell the Tale (IV, Rulebook p.83): a mine has just had an Injury Roll made for [m]. */
internal fun GameState.minedOnce(m: ModelState) { m.mineRolls++; if (m.mineRolls == 2 && m.alive) deed(m.side, "Survive to Tell the Tale", m) }
