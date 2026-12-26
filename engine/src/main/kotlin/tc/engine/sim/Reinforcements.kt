package tc.engine.sim

import tc.engine.dice.Rng
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.platform.Math

// SCENARIOS-23: scenarios in which only part of a warband deploys and the rest arrives later (III, Rulebook p.81; VII, p.89-90): the attacker and the
// defender, how many models each side may deploy, who waits, and the reinforcements at the start of each Turn.

private val DETAIL = tc.engine.play.LogText.DETAIL

private fun rollOff(g: GameState, rng: Rng): Int { var a: Int; var b: Int; do { a = g.d6(0, rng); b = g.d6(1, rng) } while (a == b); return if (a > b) 0 else 1 }

/**
 * Before anything is deployed: the markers on the table, who attacks (VII, Rulebook p.89: the side with more models; on a tie the winner of a roll-off picks), and
 * how many models each side may deploy. [choose] and [chooseCell]: who answers for a side; null for the AI.
 */
internal fun GameState.setUpScene(rng: Rng, choose: (side: Int) -> ((ChoiceCard) -> Int)?, chooseCell: (side: Int) -> ((CellCard) -> Pos)?) {
    val r = scenario.rules
    if (r.force.roles) {
        val n = IntArray(2) { s -> models.count { it.side == s } }
        scene.attacker = if (n[0] != n[1]) (if (n[0] > n[1]) 0 else 1) else {
            val w = rollOff(this, rng)
            val card = ChoiceCard(Tr.t("scene.roles_title"), Tr.t("scene.roles_ask"), listOf(Tr.t("scene.attacker"), Tr.t("scene.defender")), 1)
            if ((choose(w)?.invoke(card) ?: card.suggested) == 0) w else 1 - w
        }
        note(Tr.t("log.scene.roles", "a" to 'A' + scene.attacker, "d" to 'A' + (1 - scene.attacker)))
    }
    placeRelics()
    if (r.caches > 0) placeCaches(rng, chooseCell)
    if (r.deployCap > 0) for (s in 0..1) {
        scene.cap[s] = r.deployCap + if (r.attackerCapD3 && s == scene.attacker) d3(s, rng) else 0
        note(DETAIL + Tr.t(if (r.bigBasesCountTwo) "log.scene.cap_big" else "log.scene.cap", "side" to 'A' + s, "n" to scene.cap[s]))
    }
}

private fun GameState.d3(side: Int, rng: Rng): Int = (d6(side, rng) + 1) / 2

/** How many places [m] takes of those its side may deploy: 2 on a base of 40mm or larger in III (Rulebook p.81). */
fun GameState.deployWeight(m: ModelState): Int = if (scenario.rules.bigBasesCountTwo && m.def.baseMm >= 40) 2 else 1

/** How many places [side] has left to deploy in; null in a scenario without a limit. */
fun GameState.placesLeft(side: Int): Int? = if (scenario.rules.deployCap == 0) null else scene.cap[side] - deployedModels.filter { it.side == side }.sumOf { deployWeight(it) }

/** The reinforcements of [side] still to come. */
fun GameState.awaitingOf(side: Int): List<ModelState> = models.filter { it.side == side && it.alive && it.awaiting }

/** Whom the AI deploys of [ms] when there is [room] for only some: its LEADER, then its shooters, then its fighters; the slowest are left for later. */
internal fun GameState.firstWave(ms: List<ModelState>, room: Int): List<ModelState> {
    var left = room
    return ms.sortedWith(compareBy({ if (isLeader(it)) 0 else if (Deployment.backRanks(it)) 1 else 2 }, { -moveStat(it) }, { -aiWorth(it) }, { it.id }))
        .filter { m -> deployWeight(m).let { w -> (w <= left).also { if (it) left -= w } } }
}

/** [m] waits: it is one of its side's reinforcements. */
internal fun ModelState.holdBack() { awaiting = true; pos = Pos(-1, -1) }

/** The scene of a game in which nobody deploys by hand ([Simulator.newGame]): the same steps, and the models over the limit taken off the table again. */
internal fun GameState.autoScene(rng: Rng) {
    if (scenario.rules.deployCap == 0 && !scenario.rules.hasMarkers) return
    setUpScene(rng, { null }, { null })
    if (scenario.rules.deployCap > 0) for (s in 0..1) {
        val mine = models.filter { it.side == s && it.alive }
        val first = firstWave(mine, scene.cap[s])
        for (m in mine) if (m !in first) m.holdBack()
    }
}

/**
 * Where a reinforcement may be set up (Rulebook p.81, p.90): touching an edge of the battlefield, wholly within its side's Deployment Zone and more than 8" from
 * every enemy. By cell, the points its base may stand on, the one nearest the middle of the cell first.
 */
fun GameState.reinforcementSpots(m: ModelState): Map<Pos, List<Pt>> {
    val r = rad(m); val foes = enemiesOf(m).filter { it.pos.x >= 0 }
    fun edge(p: Pt) = minOf(p.x / 100.0 - board.fieldLeft, board.fieldRight + 1 - p.x / 100.0, minOf(p.y / 100.0, board.height - p.y / 100.0))
    val out = LinkedHashMap<Pos, List<Pt>>()
    val map = board.clearanceFor(baseMm(m), heightMm(m))
    for (c in Deployment.zoneCells(this, m.side, m)) {
        if (board.edgeGap(c) > r + 1) continue
        val mid = Pt.centreOf(c)
        val pts = map.lattice(c).filter { p ->
            p.cell == c && edge(p) - r <= Geometry.CONTACT + Geometry.EPS && Deployment.pointOk(this, m, p) &&
                foes.none { f -> Geometry.edgeDistance(p, r, standing(c, m), f.at, rad(f), standing(f.pos, f)) <= 8 + Geometry.EPS }
        }.sortedBy { p -> (p.x - mid.x) * (p.x - mid.x) + (p.y - mid.y) * (p.y - mid.y) }
        if (pts.isNotEmpty()) out[c] = pts
    }
    return out
}

/** The AI's next reinforcement: the model worth most, set up where its scenario's goals pull it, else nearest the middle of the table. */
internal fun GameState.aiReinforcement(spots: Map<ModelState, Map<Pos, List<Pt>>>): DeployChoice.Place {
    val m = spots.keys.maxWith(compareBy({ aiWorth(it) }, { -it.id }))
    val at = spots.getValue(m).keys.sortedWith(Deployment.fromOwnEdge(this, m.side))
        .maxBy { p -> aiObjectiveValue(this, m, p) - 0.1 * (Math.abs(2 * p.x + 1 - board.width) + Math.abs(2 * p.y + 1 - board.height)) }
    return DeployChoice.Place(m, at, spots.getValue(m).getValue(at).first())
}

/**
 * The start of a Turn (Rulebook p.81, p.90): a roll-off, whose winner rolls a D3 for how many reinforcements each side may bring; they arrive one at a time in turn, the
 * winner's first. A side must bring one while it has one that fits. Then a side with no models on the battlefield has lost.
 */
internal fun GameState.reinforcements(rng: Rng) {
    if (scenario.rules.deployCap == 0) return
    if ((0..1).any { awaitingOf(it).isNotEmpty() }) {
        val winner = rollOff(this, rng)
        val n = d3(winner, rng)
        note(Tr.t("log.scene.reinforcements", "side" to 'A' + winner, "n" to n))
        val left = intArrayOf(n, n)
        fun options(s: Int) = if (left[s] == 0) emptyMap() else awaitingOf(s).associateWith { reinforcementSpots(it) }.filterValues { it.isNotEmpty() }
        var s = winner
        while (true) {
            var spots = options(s)
            if (spots.isEmpty()) { s = 1 - s; spots = options(s) }
            if (spots.isEmpty()) break
            val pick = choosers[s]?.reinforce(this, s, spots, left[s])?.takeIf { c -> spots[c.model]?.get(c.at)?.let { c.pt == null || c.pt in it } == true } ?: aiReinforcement(spots)
            arrive(pick.model, pick.pt ?: spots.getValue(pick.model).getValue(pick.at).first())
            left[s]--
            s = 1 - s
        }
        for (side in 0..1) if (left[side] > 0 && awaitingOf(side).isNotEmpty()) note(DETAIL + Tr.t("log.scene.no_room", "side" to 'A' + side))
    }
    val gone = (0..1).filter { s -> models.none { it.side == s && (it.onTable || (it.alive && it.inside)) } }
    if (gone.size == 2) finish(-1, Tr.t("card.scene.both_gone"))
    else if (gone.size == 1) finish(1 - gone[0], Tr.t("card.scene.side_gone", "side" to 'A' + gone[0]))
}

private fun GameState.arrive(m: ModelState, at: Pt) {
    m.awaiting = false
    m.pos = at.cell; m.at = at
    deployedModels += m
    note(Tr.t("log.scene.arrives", "m" to name(m), "x" to m.pos.x, "y" to m.pos.y))
    // Gruesome Weight (Cruel Helmet, Rulebook p.70): its bearer is deployed Down
    if (m.status == Status.ACTIVE && "cruel-helmet" in m.def.gear) { m.status = Status.DOWN; note(Tr.t("log.turns.cruel_helmet", "rule" to Names.heading("Gruesome Weight"), "m" to name(m))) }
    // what a model sets up in its Deployment Zone when it is deployed: its Altar of Torment, its Anqa Guard
    altars.firstOrNull { it.carrier === m && !it.placed }?.let { al ->
        val best = aiAltarAnchor(al) ?: return@let
        val anchors = altarAnchors(m.side)
        val card = CellCard(m, Names.rule("Altar of Torment"), Tr.t("scene.altar_ask", "m" to name(m), "rule" to Names.rule("Altar of Torment")), anchors.toList(), best)
        placeAltar(al, choosers[m.side]?.chooseCell(this, card)?.takeIf { it in anchors } ?: best)
    }
    if (hasKit(m, "anqa-guard") && "anqa-guard" !in m.usedUp) deployGuard(m, altarAnchors(m.side).toList())
    deploySanctum(m)
    visit(m)
}
