package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.dice.Rng
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.Math

/** Choice made at a deployment prompt. */
sealed interface DeployChoice {
    /** [pt]: MOVE-2, an exact ¼" point inside cell [at] to put the base on (null: the cell's best spot). */
    data class Place(val model: ModelState, val at: Pos, val pt: Pt? = null) : DeployChoice
    /** SIM-25: deploy one of this side's gun batteries, its top-left cell on [at] (Sultanate p.21: "in the same way as a unit"). */
    data class PlaceBattery(val at: Pos) : DeployChoice
    /** Let the AI place all of this side's remaining models. */
    data object Auto : DeployChoice
}

/** What a player is asked while an Altar of Torment is set up (Glory Item Cartulary). Null hooks leave both choices to the AI. */
interface AltarHooks {
    /** Pain Engine: torture a friendly Wretched on the carrier's Altar before deployment? */
    fun torture(carrier: ModelState): Boolean
    /** Where to set the Altar (a top-left cell of `anchors`), or null to let the AI choose. */
    fun place(carrier: ModelState, anchors: Set<Pos>): Pos?
    /** SIM-8, Rapid Redeployment for a human side: redeploy now that the enemy is on the table? */
    fun rapidRedeploy(side: Int): Boolean = false
    /** SIM-8: re-place one of [remaining] (each already on the table), or [DeployChoice.Auto] to keep the rest where they are. */
    fun redeploy(remaining: List<ModelState>): DeployChoice = DeployChoice.Auto
    /** SIM-2: Broken on the Wheel for a human side: which of [options] to break on [shrine]'s wheel, or null for none. The default is the AI's value rule. */
    fun breakOnWheel(g: GameState, shrine: ModelState, options: List<ModelState>): ModelState? = g.aiWheelVictim(options)
    /** SIM-12: a choice made before or just after deployment (Secret Paths, Cartography & Geometry). The default is the AI's. */
    fun choose(card: ChoiceCard): Int = card.suggested
    /** SCENARIOS-24: the halved Force of this side ([ForceCard.answer]). The default is the AI's. */
    fun force(card: ForceCard): List<Int> = card.auto
    /** SIM-12: a place picked just after deployment (Anqa Guard, Explosive Charges). The default is the AI's. */
    fun chooseCell(card: CellCard): Pos = card.suggested
}

/**
 * Deployment: the player with more models places first (a die roll breaks a tie), then players alternate placing one
 * model at a time wholly inside their own Deployment Zone: the [Board.zoneDepth] outer columns on their edge (6" on a scenario's
 * 36" table, SCENARIOS-5). When one side runs out the other places the rest.
 */
object Deployment {
    /** The zone depth of a bare board built by a test; a scenario's table carries its own ([Board.zoneDepth], [Scenario.zoneDepth]). */
    const val ZONE_DEPTH = 3

    /** How deep [g]'s Deployment Zones are (Rulebook p.77: the scenario's map shows them). */
    fun depth(g: GameState, side: Int) = g.board.zoneOn(isLeft(g, side))

    fun isLeft(g: GameState, side: Int) = g.leftSide == side

    /** The free cells of [side]'s Deployment Zone; [except] (a model being re-placed) does not count as standing on its own cell (SIM-17). */
    fun zoneCells(g: GameState, side: Int, except: ModelState? = null): List<Pos> {
        val b = g.board
        val d = depth(g, side)
        val xs = if (isLeft(g, side)) b.fieldLeft until b.fieldLeft + d else (b.fieldRight + 1 - d)..b.fieldRight   // SCENARIOS-11: inside the rim
        // MOVE-17: and the decks over the zone (Rulebook p.77: on the battlefield or in terrain that isn't Impassable)
        return xs.flatMap { x -> (0 until b.height).flatMap { y -> b.levels(x, y) } }
            .filter { b.passable(it) && !b.dangerous(it) && (it.up != 0 || g.standHeight(it, except) == 0 || onZoneTrench(b, it)) && !taken(g, it, except) }
    }

    /**
     * SCENARIOS-11 P2: a cell of a zone trench, whose corridor (SCENARIOS-12: the whole zone) a model may be set up on at its own height (Rulebook p.77: on the battlefield
     * or in terrain that isn't Impassable; p.31: a trench's raised ground has flat tops of Open terrain, the battlefield's ground level). Other pieces
     * standing in a zone keep the ground-level set-up.
     */
    fun onZoneTrench(b: Board, p: Pos) = Maps.isZoneTrench(b.featureAt(p))

    /** SCENARIOS-12: the cell in front of [p] (toward No Man's Land) is the parapet, standing on this row. */
    private fun behindParapet(b: Board, p: Pos, left: Boolean): Boolean {
        val q = Pos(p.x + if (left) 1 else -1, p.y)
        return b.isParapet(q) && b.heightAt(q) >= Maps.PARAPET_HEIGHT
    }

    /** Another model on the table stands on cell [p] ([except] left out: a model is never in its own way). Deployment keeps one model per cell: stricter than the book, always legal (SIM-27). */
    private fun taken(g: GameState, p: Pos, except: ModelState?) = g.models.any { it !== except && it.onTable && it.pos == p }

    /** True when [p] lies in [side]'s Deployment Zone: the [Board.zoneDepth] battlefield columns along its edge (SCENARIOS-11: inside the [Board.rim]). */
    fun inZone(g: GameState, side: Int, p: Pos) = g.board.onBattlefield(p) &&
        if (isLeft(g, side)) p.x < g.board.fieldLeft + g.board.zoneDepth else p.x > g.board.fieldRight - g.board.zoneRight

    fun firstSide(g: GameState, rng: Rng): Int {
        val n = IntArray(2) { s -> g.models.count { it.side == s && it.alive } }
        if (n[0] != n[1]) return if (n[0] > n[1]) 0 else 1
        var a: Int; var b: Int
        do { a = rng.d6(); b = rng.d6() } while (a == b)
        return if (a > b) 0 else 1
    }

    /**
     * SIM-48: cells in the order they lie from [side]'s own table edge (then from its left hand), so what the AI takes first among equals, and which dice go to which cell, is the
     * same for both sides: never the top left of the table.
     */
    internal fun fromOwnEdge(g: GameState, side: Int): Comparator<Pos> {
        val d = if (isLeft(g, side)) 1 else -1
        return Comparator { p, q -> if (p.x != q.x) (p.x - q.x) * d else if (p.y != q.y) (p.y - q.y) * d else p.up - q.up }
    }

    internal fun backRanks(m: ModelState) = (m.def.ranged ?: -9) > (m.def.melee ?: -9)

    /** A sensible AI placement: shooters at the back (in cover if they can), fighters at the front, a little noise. */
    fun aiChoose(g: GameState, m: ModelState, rng: Rng, noise: Boolean = true): Pos {
        val free = allowedCells(g, m).toList().ifEmpty { zoneCells(g, m.side, m) }.sortedWith(fromOwnEdge(g, m.side))
        val left = isLeft(g, m.side)
        val mid = (g.board.height - 1) / 2.0; val deep = depth(g, m.side)
        val back = maxOf(0, deep - Maps.ZONE)      // SCENARIOS-28: a shooter in a deeper zone stands no further back than in a 6" one, in reach of the enemy
        return free.maxByOrNull { p ->
            val depth = if (left) p.x - g.board.fieldLeft else g.board.fieldRight - p.x          // 0 = back edge (the battlefield's), zone depth - 1 = frontmost column
            var s = if (backRanks(m)) -Math.abs(depth - back) * 1.0 else depth * 1.0
            if (backRanks(m) && p.up != 0) s += 1.5                                            // MOVE-17: a deck to shoot from
            // SIM-71: beside a piece that rises on the enemy's side, not on it
            if (backRanks(m)) { val q = Pos(p.x + if (left) 1 else -1, p.y); if (g.board.inBounds(q) && Sight.rises(g.board, q, g.standHeight(p, m).toDouble())) s += 1.5 }
            // SCENARIOS-5 P3: the zone trench's corridor, behind its bank, before the open gaps; SCENARIOS-12 P1: no bank in the zone now, so a shooter
            // takes the corridor's front column, right behind the parapet
            if (backRanks(m)) { if (onZoneTrench(g.board, p) && depth == deep - 1 && behindParapet(g.board, p, left)) s += 6.0 }
            else if (g.board.at(p) == Terrain.TRENCH) s += 2.5
            s -= Math.abs(p.y - mid) * 0.12
            s + (if (noise) rng.nextInt(1000) / 400.0 else 0.0)
        }!!
    }

    /**
     * Rapid Redeployment (Defenders of the Iron Wall, the Silahdar): after both Warbands have deployed, before any Infiltrators, the side re-places its
     * models by the Scenario's Deployment rules, now that it has seen the enemy. The AI re-places every friendly model, best cell first (its own cell counts,
     * SIM-17); a human side is asked through [AltarHooks.rapidRedeploy].
     */
    fun rapidRedeploy(g: GameState, side: Int, rng: Rng, order: MutableList<String>) {
        val lead = g.models.firstOrNull { it.side == side && it.alive && "rapid-redeployment" in it.def.abilities } ?: return
        val deployed = g.deployedModels
        val mine = g.models.filter { it.side == side && it.alive && !isInfiltrator(it) && !isFlanker(it) && !isDestrier(it) && it in deployed }
        for (m in mine) {
            val before = m.pos
            deployed -= m
            val at = aiChoose(g, m, rng, noise = false)
            require(at in allowedCells(g, m)) { Tr.t("deploy.is_not_a_legal_cell", "at" to at, "v" to m.def.name) }
            m.pos = at; deployed += m
            if (at != before) order += Tr.t("deploy.redeployed_from_to", "v" to g.name(m), "beforeX" to before.x, "beforeY" to before.y, "atX" to at.x, "atY" to at.y)
        }
        order += Tr.t("deploy.side_redeploys_its_models", "v" to g.name(lead), "v2" to ('A' + side), "rule" to Names.rule("Rapid Redeployment"))
    }

    /** SIM-8: a human side with Rapid Redeployment re-places its models one by one, as at deployment; Auto keeps the rest where they are. */
    private fun humanRedeploy(g: GameState, side: Int, hooks: AltarHooks, order: MutableList<String>) {
        val lead = g.models.firstOrNull { it.side == side && it.alive && "rapid-redeployment" in it.def.abilities } ?: return
        if (!hooks.rapidRedeploy(side)) return
        val deployed = g.deployedModels
        val remaining = g.models.filter { it.side == side && it.alive && !isInfiltrator(it) && !isFlanker(it) && !isDestrier(it) && it in deployed }.toMutableList()
        while (remaining.isNotEmpty()) {
            val c = hooks.redeploy(remaining.toList())
            if (c !is DeployChoice.Place) break
            require(c.model in remaining) { Tr.t("deploy.model_already_redeployed") }
            val before = c.model.pos
            require(c.at in redeployCells(g, c.model)) { Tr.t("deploy.is_not_a_legal_cell_2", "cAt" to c.at, "v" to c.model.def.name) }
            deployed -= c.model; c.model.pos = c.at; deployed += c.model; remaining.remove(c.model)
            if (c.pt != null && c.pt.cell == c.at && pointOk(g, c.model, c.pt)) c.model.at = c.pt
            if (c.at != before) order += Tr.t("deploy.redeployed_from_to_2", "v" to g.name(c.model), "beforeX" to before.x, "beforeY" to before.y, "v2" to c.at.x, "v3" to c.at.y)
        }
        order += Tr.t("deploy.side_redeploys_its_models", "v" to g.name(lead), "v2" to ('A' + side), "rule" to Names.rule("Rapid Redeployment"))
    }
    /**
     * The cells a deployed model may be moved to by Rapid Redeployment: its deployment cells with itself taken off the table, and always its own cell
     * (SIM-17: "you can redeploy any friendly model", Sultanate p.19, so a model may stay where it stands even when a friend placed later now stands
     * close enough that the cell would not be offered as a fresh placement).
     */
    fun redeployCells(g: GameState, m: ModelState): Set<Pos> {
        val deployed = g.deployedModels
        val was = m in deployed
        deployed -= m
        try { return allowedCells(g, m) + m.pos } finally { if (was) deployed += m }
    }

    fun isInfiltrator(m: ModelState) = "INFILTRATOR" in m.def.keywords
    /** Flanking (Expeditionary Forces of Abyssinia, Vanguard Forces): deployed after every other model but before the Infiltrators. */
    fun isFlanker(m: ModelState) = "flanking" in m.def.abilities && !isInfiltrator(m)
    /** Automaton Destrier (Mamluk Faris, Mercenaries p.7): after any Infiltrators, within 1" of any battlefield edge and more than 8" from every enemy. */
    fun isDestrier(m: ModelState) = m.def.id.startsWith("mamluk-faris") && !isInfiltrator(m) && !isFlanker(m)
    /** Insomniac (campaign, Rulebook p.54): always the first model its side deploys. */
    private fun isInsomniac(m: ModelState) = "injury-insomniac" in m.def.abilities
    /** Paranoid (campaign, Rulebook p.54): not within 8" of a friendly model. Where every place is, it stands as far from them as it can. */
    private fun apartFromFriends(g: GameState, m: ModelState, cells: Set<Pos>): Set<Pos> {
        val friends = g.deployedModels.filter { it.side == m.side && it !== m }
        if ("injury-paranoid" !in m.def.abilities || friends.isEmpty() || cells.isEmpty()) return cells
        fun gap(p: Pos) = friends.minOf { f -> g.gapIn(m, p, f, f.pos) }
        val free = cells.filter { gap(it) > 8 + Geometry.EPS }
        if (free.isNotEmpty()) return free.toSet()
        val far = cells.maxOf { gap(it) }
        return cells.filter { gap(it) >= far - Geometry.EPS }.toSet()
    }
    private fun GameState.phaseOf(m: ModelState): Int = ownerOf(m)?.takeIf { it.alive && !it.reserve && it !== m }?.let { phaseOf(it) } ?: if (isInsomniac(m)) 0 else if (isDestrier(m)) 3 else if (isInfiltrator(m)) 2 else if (isFlanker(m)) 1 else 0

    /**
     * INFILTRATOR (1.1): anywhere on the battlefield out of the Line of Sight of every enemy already deployed and at least 8" from the
     * closest one. Enemy Binoculars (Survey the Land) forbid it within 16" unless the cell is in the model's own deployment zone.
     * If no such cell exists the model deploys normally. Returns the cells a model may be placed on.
     */
    /** Cells the model may be placed on: the rules' cells, minus those where its base would overlap a model already deployed. */
    fun allowedCells(g: GameState, m: ModelState): Set<Pos> {
        val free = rulesCells(g, m).filter { !g.crowded(it, m) && g.fits(it, m) && (g.nearEnough(m, it) || inZone(g, m.side, it)) }
        // Rulebook p.77: set up wholly within the Deployment Zone (a cell outside the zone was allowed by a rule that places the model elsewhere)
        val zone = zoneCells(g, m.side, m).toSet()
        val whole = free.filter { it !in zone || g.whollyIn(it, m, zone) }
        return apartFromFriends(g, m, (whole.ifEmpty { free }).toSet())
    }

    /**
     * APP-57: whether [m] may be put down on the exact point [pt] of a cell it is offered: the base fits there ([canStandAt]) and, in the Deployment Zone,
     * lies wholly inside it (Rulebook p.77), which a ¼" point near the zone's inner edge may not even when its cell does. Outside the zone (Infiltrators,
     * Flanking, ...) the cell's own rule decides; it measures from the spots within ¼" of the cell's centre, so only those points are taken there.
     */
    fun pointOk(g: GameState, m: ModelState, pt: Pt): Boolean {
        if (!g.canStandAt(m, pt)) return false
        val b = g.board
        fun ground(p: Pos) = b.inBounds(p) && inZone(g, m.side, p) && b.passable(p) && !b.dangerous(p) && (p.up != 0 || b.heightAt(p) == 0 || onZoneTrench(b, p))
        // a base on a deck may hang over its edge, inside the zone
        if (ground(pt.cell)) return Geometry.overlapped(pt, g.rad(m)).all { ground(it.flat) || (pt.up != 0 && (ground(it.copy(up = 1)) || inZone(g, m.side, it))) }
        val c = Pt.centreOf(pt.cell)
        return Math.abs(pt.x - c.x) <= Geometry.LATTICE && Math.abs(pt.y - c.y) <= Geometry.LATTICE
    }

    private fun rulesCells(g: GameState, m: ModelState): Set<Pos> {
        val deployed = g.deployedModels
        val zone = zoneCells(g, m.side, m)
        if ("forward-positions" in m.def.abilities && !isInfiltrator(m)) {
            // Forward Positions: up to 6" outside the deployment zone, in contact with a terrain piece at least 1/2" high.
            val b = g.board
            fun tall(p: Pos) = b.at(p).let { it == Terrain.COVER || it == Terrain.BLOCKER || it == Terrain.WALL || it == Terrain.DIFFICULT } || b.heightAt(p) > 0
            val extra = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }.filter { p ->
                p !in zone && b.passable(p) && !b.dangerous(p) && g.standHeight(p, m) == 0 && !taken(g, p, m) &&
                    zone.any { z -> cheb(p, z) <= 6 } && b.neighbors(p).any { tall(it) }
            }
            return zone.toSet() + extra
        }
        if (isDestrier(m)) {
            // Automaton Destrier: its own Deployment Zone, or within 1" of an edge and more than 8" from every enemy model
            val b = g.board
            val edge = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }.filter { p ->
                b.edgeGap(p) in 0..1 && b.passable(p) && !b.dangerous(p) && g.standHeight(p, m) == 0 && !taken(g, p, m) &&
                    deployed.none { f -> f.side != m.side && g.gapIn(m, p, f, f.pos) <= 8 + Geometry.EPS }
            }
            return zone.toSet() + edge
        }
        if (isFlanker(m)) {
            // Flanking: in the model's own Deployment Zone, or in contact with any edge of the battlefield and at least 8" from every enemy model.
            val b = g.board
            val edge = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }.filter { p ->
                b.atEdge(p) && b.passable(p) && !b.dangerous(p) && g.standHeight(p, m) == 0 && !taken(g, p, m) &&
                    deployed.none { f -> f.side != m.side && g.gapIn(m, p, f, f.pos) < 8 - Geometry.EPS }
            }
            return zone.toSet() + edge
        }
        if (!isInfiltrator(m)) return zone.toSet()
        val b0 = g.board
        // Rulebook p.77 (Scenario I, p.79): Infiltrators that must deploy normally go in or up to 6" outside their side's Deployment Zone
        fun nearZone(own: Set<Pos>) = (0 until b0.width).flatMap { x -> (0 until b0.height).map { y -> Pos(x, y) } }.filter { p ->
            p !in own && b0.passable(p) && !b0.dangerous(p) && g.standHeight(p, m) == 0 && !taken(g, p, m) && own.any { z -> cheb(p, z) <= 6 }
        }
        // Guardian (Trench Companion, Rulebook p.74): no INFILTRATOR of the other side within 12" of it
        val guards = deployed.filter { it.side != m.side && g.hasKit(it, "companion-guardian") && isCompanion(it) }
        fun unguarded(p: Pos) = guards.none { f -> g.gapIn(m, p, f, f.pos) <= 12 + Geometry.EPS }
        if (g.scenario.infiltratorsNormal) return zone.toSet() + nearZone(zone.toSet()).filter(::unguarded)
        val foes = deployed.filter { it.side != m.side }
        val scouts = foes.filter { f -> g.data.gearOf(f.def).any { "BINOCULARS" in it.tags } }
        val own = zone.toSet()
        val b = g.board
        // Hallucinogen Disguise (Alamut, Art of Assassination): at least 8" from every enemy, but every other INFILTRATOR restriction is ignored.
        if (g.hasKit(m, "hallucinogen-disguise")) {
            val free = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }.filter { p ->
                b.passable(p) && !b.dangerous(p) && g.standHeight(p, m) == 0 && !taken(g, p, m) && foes.all { f -> g.gapIn(m, p, f, f.pos) >= 8 - Geometry.EPS }
            }
            if (free.isNotEmpty()) return free.toSet() + own
        }
        // SCENARIOS-22: some scenarios keep special deployment away from their objectives (II, Rulebook p.80: 8"; XI, p.97: 3")
        val keepOff = g.scenario.rules.infiltratorGap
        fun clearOf(p: Pos) = keepOff == 0 || p in own || g.scenario.objectives.none { g.objectiveGap(it, m, Pt.centreOf(p)) <= keepOff + Geometry.EPS }
        val pits = g.scenario.rules.pits      // SCENARIOS-27: VIII keeps it from the Ichor Pits (p.91: 6")
        fun offPits(p: Pos) = pits == null || p in own || g.pitGap(m, Pt.centreOf(p)) > pits.infiltratorGap + Geometry.EPS
        val bunkers = g.scenario.rules.bunkers?.takeIf { m.side == g.scene.attacker }      // SCENARIOS-28: X keeps the attacker's from the Bunkers (p.95: 8")
        fun offBunkers(p: Pos) = bunkers == null || p in own || g.bunkersGap(m, Pt.centreOf(p)) > bunkers.infiltratorGap + Geometry.EPS
        val cells = (0 until b.width).flatMap { x -> (0 until b.height).map { y -> Pos(x, y) } }.filter { p ->
            b.passable(p) && !b.dangerous(p) && g.standHeight(p, m) == 0 && !taken(g, p, m) && clearOf(p) && offPits(p) && offBunkers(p) &&
                foes.all { f -> g.gapIn(m, p, f, f.pos) >= 8 - Geometry.EPS && !g.seesAt(f, f.pos, m, p) } && unguarded(p) &&
                (p in own || scouts.none { f -> g.gapIn(m, p, f, f.pos) < 16 - Geometry.EPS })
        }
        if (cells.isNotEmpty()) return cells.toSet() + own
        // No legal infiltrator cell: up to 6" outside the Deployment Zone (1.1).
        return own + nearZone(own).filter(::unguarded)
    }

    private fun cheb(a: Pos, b: Pos) = maxOf(Math.abs(a.x - b.x), Math.abs(a.y - b.y))

    /**
     * SIM-8, AI placement for an INFILTRATOR or a Flanker: each allowed cell is scored by the threat it poses next Turn (the value of the enemies within its
     * Move plus an average Charge Bonus, ELITE and LEADER models counting half again) against its safety (the enemy shooters that would see it there,
     * Cover helping), with a little noise. Fighters weigh threat more, shooters safety. SIM-17: nearness to the Scenario's objectives counts too
     * ([objectiveTerm] false only for the comparison test).
     */
    fun aiInfiltrate(g: GameState, m: ModelState, rng: Rng, objectiveTerm: Boolean = true): Pos {
        val deployed = g.deployedModels
        val cells = allowedCells(g, m).sortedWith(fromOwnEdge(g, m.side))
        val foes = deployed.filter { it.side != m.side }
        if (foes.isEmpty() || cells.isEmpty()) return aiChoose(g, m, rng)
        val reach = g.moveStat(m) + 4.0
        val top = foes.maxOf { g.aiWorth(it) }.coerceAtLeast(1).toDouble()
        val shooters = foes.filter { f -> g.data.weaponsOf(f.def).any { it.kind == tc.engine.data.WeaponKind.RANGED } }
        val fighter = !backRanks(m)
        val (wThreat, wSafe) = if (fighter) 1.0 to 0.6 else 0.5 to 1.0
        // SIM-17: the objectives the Scenario scores, as the AI values them when it moves (`aiObjectiveValue`, which scales with the VP per objective
        // each Turn); 1/24 makes standing on an unheld objective worth about as much as threatening the whole enemy Warband.
        val wObj = if (objectiveTerm) 1.0 / 24 else 0.0
        return cells.maxByOrNull { p ->
            var threat = 0.0
            for (f in foes) if (g.gapIn(m, p, f, f.pos) <= reach) threat += g.aiWorth(f) / top * (if ("ELITE" in f.def.keywords || "LEADER" in f.def.keywords) 1.5 else 1.0)
            val seen = shooters.count { f -> g.seesAt(f, f.pos, m, p) }
            val cover = g.board.neighbors(p).any { g.board.at(it) == Terrain.COVER || g.board.at(it) == Terrain.BLOCKER || g.board.at(it) == Terrain.WALL }
            val near = foes.minOf { g.gapIn(m, p, it, it.pos) }
            wThreat * threat - wSafe * 0.5 * seen + (if (cover) 0.4 else 0.0) - 0.02 * near + wObj * aiObjectiveValue(g, m, p) + rng.nextInt(1000) / 4000.0
        } ?: aiChoose(g, m, rng)
    }

    /** Shell-shocked (campaign, Rulebook p.54): a D6 as the model is deployed; on a 1-2 its rolls have -1 DICE for the rest of the game. */
    private fun shellShock(g: GameState, m: ModelState, rng: Rng) {
        if ("injury-shell-shocked" !in m.def.abilities) return
        val roll = g.d6(m.side, rng)
        m.shocked = roll <= 2
        g.note(tc.engine.play.LogText.DETAIL + Tr.t(if (m.shocked) "log.deploy.shell_shocked" else "log.deploy.not_shell_shocked", "m" to g.name(m), "roll" to roll, "rule" to Names.rule("Shell-shocked")))
    }

    /**
     * Runs the whole deployment. `human` is asked for each of its side's placements (null = the AI places everything).
     * Models with Flanking are deployed after all the others, and models with INFILTRATOR after those. Returns the order of placements for the log.
     * [choiceSide] is asked the warband choices made before anything is placed (the wheel and the Pain Engine), also when the AI places its models (SIM-22).
     */
    fun run(g: GameState, rng: Rng, humanSide: Int?, altarHooks: AltarHooks? = null, choiceSide: Int? = humanSide, ask: (remaining: List<ModelState>) -> DeployChoice): List<String> =
        run(g, rng, setOfNotNull(humanSide), { altarHooks }, setOfNotNull(choiceSide)) { _, remaining -> ask(remaining) }

    /** APP-105: the same with any number of human sides: [manual] place their own models, [choosers] make their own choices, each through its own [hooks] and [ask]. */
    fun run(g: GameState, rng: Rng, manual: Set<Int>, hooks: (side: Int) -> AltarHooks?, choosers: Set<Int>, ask: (side: Int, remaining: List<ModelState>) -> DeployChoice): List<String> {
        fun chooser(m: ModelState): AltarHooks? = if (m.side in choosers) hooks(m.side) else null
        val order = ArrayList<String>()
        val deployed = g.deployedModels
        // SCENARIOS-24: who attacks, on which side of the table, and the halved Force, before anything a warband's own models do (IV, Rulebook p.82)
        g.settleForce(rng, { s -> if (s in choosers) hooks(s)?.let { h -> h::choose } else null }, { s -> if (s in choosers) hooks(s)?.let { h -> h::force } else null })
        // Broken on the Wheel (Trench Pilgrims p.12, Procession p.26): at the start of the game, before deployment
        for (s in g.models.filter { g.wheelVictims(it).isNotEmpty() }) {
            val options = g.wheelVictims(s)
            val pick = chooser(s).let { h -> if (h != null) h.breakOnWheel(g, s, options) else g.aiWheelVictim(options) }?.takeIf { it in options } ?: continue
            g.breakOnWheel(s, pick)
            order += Tr.t("deploy.is_broken_on_s_wheel", "v" to g.name(pick), "v2" to g.name(s))
        }
        // Pain Engine: before deployment each Altar of Torment may have a friendly Wretched tortured on it.
        val altarOf = HashMap<Int, GameState.Altar>()
        for (c in g.models.filter { g.carriesAltar(it) && !it.benched }) {
            val yes = chooser(c)?.torture(c) ?: true
            altarOf[c.id] = g.setUpPainEngine(c, yes)
            order += Tr.t("deploy.s", "v" to g.name(c), "v2" to (if (altarOf[c.id]!!.tortured) " " + Tr.t("deploy.holds_a_tortured", "model" to Names.modelNamed("Wretched")) else " " + Tr.t("deploy.is_empty")), "rule" to Names.rule("Altar of Torment"))
        }
        // Blessings of Beelzebub and the Cup of Filth (Rulebook pp.68-69): at the start of the game, before either side deploys
        g.beelzebubsGifts { m, card -> chooser(m)?.choose(card) ?: card.suggested }
        // Secret Paths (Fida'i of Alamut p.17): the Assassin may stay off the table until it is Activated, from the second Turn on
        for (m in g.models.filter { it.alive && g.hasKit(it, "secret-paths") }) {
            val card = ChoiceCard(Tr.t("deploy.text", "rule" to Names.rule("Secret Paths")), Tr.t("deploy.keep_off_the_table_it", "v" to m.def.name), listOf(Tr.t("deploy.use_the", "rule" to Names.rule("Secret Paths")), Tr.t("deploy.deploy_normally")), 0)
            if ((chooser(m)?.choose(card) ?: card.suggested) == 0) { m.reserve = true; order += Tr.t("deploy.uses_the", "v" to g.name(m), "rule" to Names.rule("Secret Paths")) }
        }
        // Cartography & Geometry (House of Wisdom p.22): up to 2 models on bases of 32mm or less are INFILTRATORS for this game
        for (c in g.models.filter { it.alive && g.hasKit(it, "secret-cartography") }) for (k in 1..2) {
            val can = g.models.filter { it.side == c.side && it.onTable && it.def.baseMm <= 32 && !isInfiltrator(it) && !isFlanker(it) }
            if (can.isEmpty()) break
            // the AI sends its best fighters ahead, not the LEADER
            val auto = can.indices.filter { !backRanks(can[it]) && !g.isLeader(can[it]) }.maxByOrNull { g.aiWorth(can[it]) * 100 - it } ?: can.size
            val card = ChoiceCard(Tr.t("deploy.text", "rule" to Names.rule("Cartography & Geometry")), Tr.t("deploy.give_a_model_the_infiltrator", "k" to k), can.map { g.name(it) } + Tr.t("deploy.nobody"), auto)
            val i = chooser(c)?.choose(card) ?: auto
            val m = can.getOrNull(i) ?: break
            m.def = m.def.copy(keywords = m.def.keywords + "INFILTRATOR")
            order += Tr.t("deploy.becomes_an_infiltrator", "v" to g.name(m), "rule" to Names.rule("Cartography & Geometry"))
        }
        // SCENARIOS-23: who attacks, the scenario's own markers, and how many models each side may deploy (III, Rulebook p.81; VII, p.89-90)
        g.setUpScene(rng, { s -> if (s in choosers) hooks(s)?.let { h -> h::choose } else null }, { s -> if (s in choosers) hooks(s)?.let { h -> h::chooseCell } else null })
        val capped = g.scenario.rules.deployCap > 0
        // the places a side keeps for its models that deploy after the others (Infiltrators, Flanking), when it cannot deploy everybody
        val keep = IntArray(2) { s ->
            val mine = g.models.filter { it.side == s && it.alive && !it.reserve }
            val later = mine.filter { g.phaseOf(it) > 0 }.sumOf { g.deployWeight(it) }
            val most = minOf(later, g.scene.cap[s])
            if (!capped || most == 0 || later == mine.sumOf { g.deployWeight(it) } || mine.sumOf { g.deployWeight(it) } <= g.scene.cap[s]) 0
            else (if (s in manual) hooks(s) else null)?.choose(ChoiceCard(Tr.t("scene.keep_title"), Tr.t("scene.keep_ask", "n" to g.scene.cap[s]), (0..most).map { "$it" }, most)) ?: most
        }
        var turn = firstSide(g, rng)
        val auto = HashSet<Int>()   // the sides that let the AI place the rest
        fun byHand(side: Int) = side in manual && side !in auto
        order += Tr.t("deploy.side_deploys_first", "v" to ('A' + turn), "v2" to (if (g.models.count { it.side == 0 } == g.models.count { it.side == 1 }) Tr.t("deploy.die_roll") else Tr.t("deploy.more_models")))
        val noRoom = ArrayList<GameState.Battery>()
        for (phase in 0..3) {
            val remaining = Array(2) { s -> g.models.filter { it.side == s && it.alive && !it.reserve && g.phaseOf(it) == phase }.toMutableList() }
            // SIM-25: a gun battery takes its side's place in the order like a unit (Sultanate p.21); the AI deploys its own after its models, next to its crew
            // Trench Companion (Rulebook p.74): it can be deployed immediately after its owner, so it waits for it and its side then goes on with it
            val next = arrayOfNulls<ModelState>(2)
            fun turnOf(s: Int): List<ModelState> = next[s]?.let { listOf(it) } ?: remaining[s].filter { c -> g.ownerOf(c).let { o -> o == null || o in deployed || !o.alive || o.reserve || o.awaiting } }.ifEmpty { remaining[s] }.let { all -> all.filter { isInsomniac(it) }.ifEmpty { all } }.toList()
            fun guns(s: Int) = if (phase == 0) g.batteriesToDeploy(s).filter { it !in noRoom } else emptyList()
            // SCENARIOS-23: the models there is no place left for wait as reinforcements; the AI picks whom it deploys, a player by deploying the others
            fun holdBack(s: Int) {
                if (!capped) return
                val room = g.placesLeft(s)!! - (if (phase == 0) keep[s] else 0)
                val first = if (byHand(s)) remaining[s].filter { g.deployWeight(it) <= room } else g.firstWave(remaining[s], room)
                for (m in remaining[s].filter { it !in first }) { remaining[s].remove(m); m.holdBack(); order += Tr.t("deploy.waits", "v" to g.name(m)) }
            }
            for (s in 0..1) holdBack(s)
            while ((0..1).any { remaining[it].isNotEmpty() || guns(it).isNotEmpty() }) {
                if (remaining[turn].isEmpty() && guns(turn).isEmpty()) turn = 1 - turn
                val m: ModelState; val at: Pos; var pt: Pt? = null
                val asked = byHand(turn) && (remaining[turn].isNotEmpty() || g.batteryAnchors(turn).isNotEmpty())
                val choice = if (asked) ask(turn, turnOf(turn)) else null   // APP-121: a copy, the screen lists it while Deploy rest empties the live list
                if (choice == DeployChoice.Auto) { auto += turn; holdBack(turn) }
                if (choice is DeployChoice.PlaceBattery || (choice !is DeployChoice.Place && remaining[turn].isEmpty())) {
                    val gun = guns(turn).first()
                    val spot = if (choice is DeployChoice.PlaceBattery) choice.at else g.aiBatteryAnchor(turn)
                    if (spot == null) { noRoom += gun; order += Tr.t("deploy.battery_no_room", "side" to ('A' + turn)); continue }
                    require(spot in g.batteryAnchors(turn)) { "$spot is not a legal place for a gun battery" }
                    g.placeBattery(gun, spot)
                    order += Tr.t("deploy.battery_deployed", "side" to ('A' + turn), "x" to spot.x, "y" to spot.y)
                    turn = 1 - turn
                    continue
                }
                if (choice != null) {
                    when (choice) {
                        is DeployChoice.Place -> { m = choice.model; at = choice.at; pt = choice.pt }
                        else -> { m = turnOf(turn).first(); at = if (phase >= 1) aiInfiltrate(g, m, rng) else aiChoose(g, m, rng) }
                    }
                } else {
                    m = turnOf(turn).first(); at = if (phase >= 1) aiInfiltrate(g, m, rng) else aiChoose(g, m, rng)
                }
                require(m in turnOf(turn)) { Tr.t("deploy.model_already_deployed") }
                require(at in allowedCells(g, m)) { Tr.t("deploy.is_not_a_legal_cell", "at" to at, "v" to m.def.name) }
                m.pos = at
                if (pt != null && pt.cell == at && pointOk(g, m, pt)) m.at = pt
                remaining[turn].remove(m)
                deployed += m
                shellShock(g, m, rng)
                if (phase == 2 && !inZone(g, m.side, at)) g.scene.infiltrated += m.id
                holdBack(turn)
                next[turn] = g.companionOf(m)?.takeIf { it in remaining[turn] }
                order += Tr.t("deploy.deployed_at", "v" to g.name(m), "atX" to at.x, "atY" to at.y, "v2" to (if (phase == 2) " " + Tr.t("deploy.infiltrating") else if (phase == 3 && !inZone(g, m.side, at)) " " + Tr.t("deploy.automaton_destrier") else if (phase == 1 && !inZone(g, m.side, at)) " " + Tr.t("deploy.flanking") else ""))
                // After the carrier is deployed its Altar of Torment may be set up anywhere wholly inside its Deployment Zone (the carrier no longer carries it).
                altarOf[m.id]?.let { al ->
                    val anchors = g.altarAnchors(m.side)
                    if (anchors.isNotEmpty()) {
                        val pick = (if (byHand(m.side)) hooks(m.side)?.place(m, anchors) else null)?.takeIf { it in anchors } ?: g.aiAltarAnchor(al)!!
                        g.placeAltar(al, pick)
                        order += Tr.t("deploy.s_set_up_at", "v" to g.name(m), "pickX" to pick.x, "pickY" to pick.y, "rule" to Names.rule("Altar of Torment"))
                    } else order += Tr.t("deploy.s_finds_no_room_in", "v" to g.name(m), "rule" to Names.rule("Altar of Torment"))
                }
                // Anqa Guard, Pre-battle Deployment (Sultanate p.20): anywhere wholly within the Deployment Zone
                if (g.hasKit(m, "anqa-guard")) g.deployGuard(m, g.altarAnchors(m.side).toList()) { card -> (if (byHand(m.side)) hooks(m.side)?.chooseCell(card) else null) ?: card.suggested }
                // Armoured Sanctum, Place of Worship (Rulebook p.67)
                g.deploySanctum(m) { card -> (if (byHand(m.side)) hooks(m.side)?.chooseCell(card) else null) ?: card.suggested }
                if (next[turn] == null) turn = 1 - turn
            }
            if (phase == 0) for (s in 0..1) if (s !in manual) rapidRedeploy(g, s, rng, order) else if (byHand(s)) hooks(s)?.let { humanRedeploy(g, s, it, order) }
        }
        // Trickery & Illusion (campaign, Rulebook p.46): D3 friendly models are placed again
        for (s in 0..1) if (g.models.any { it.side == s && it.onTable && it.alive && "trickery-and-illusion" in it.def.abilities }) {
            val rule = Names.rule("Trickery & Illusion"); val n = (rng.d6() + 1) / 2; val left = g.models.filter { it.side == s && it.onTable && it.alive && it in g.deployedModels }.toMutableList()
            val h = (if (s in choosers) hooks(s) else null) ?: continue
            for (k in 1..n) {
                val m = left.getOrNull(h.choose(ChoiceCard(rule, Tr.t("card.deploy.trick", "rule" to rule, "k" to k, "n" to n), left.map { g.name(it) } + Tr.t("card.deploy.nobody"), left.size))) ?: break
                left -= m
                val before = m.pos
                val to = h.chooseCell(CellCard(m, rule, Tr.t("card.deploy.trick_cell", "rule" to rule, "m" to g.name(m)), redeployCells(g, m).toList(), before))
                g.deployedModels -= m; m.pos = to; g.deployedModels += m
                if (to != before) order += Tr.t("deploy.redeployed_from_to", "v" to g.name(m), "beforeX" to before.x, "beforeY" to before.y, "atX" to to.x, "atY" to to.y)
            }
        }
        // Lordship of This World (Rulebook p.72): after both sides have deployed
        order += g.lordship(rng) { s -> if (s in choosers) hooks(s) else null }
        // Explosive Charges (Sultanate p.20): planted in secret after deployment
        for (m in g.models.filter { it.onTable && g.hasKit(it, "explosive-charges") }) g.plantCharges(m) { card -> chooser(m)?.chooseCell(card) ?: card.suggested }
        // Swathed in Smoke (Smokescreen, Rulebook p.73): after deployment
        order += g.useSmokescreens { m -> chooser(m)?.let { h -> h::choose } }
        // SCENARIOS-22: Marks and Assets (Rulebook p.80), the top priority objective (p.97): in secret, so nothing of them goes in the order of placements
        g.secretPicks { s -> if (s in choosers) hooks(s)?.let { h -> h::choose } else null }
        g.visitAll()
        return order
    }
}
