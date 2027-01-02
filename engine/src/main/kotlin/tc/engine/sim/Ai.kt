package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.dice.AttackOdds
import tc.engine.dice.Injury
import tc.engine.dice.SuccessRoll
import tc.engine.rules.RangeBand
import tc.engine.rules.ResolvedAttack
import tc.engine.dice.Rng
import tc.engine.platform.HashMap
import tc.engine.platform.Math

/** Tunable behaviour. Higher aggression values attacks more; higher caution avoids exposed positions. */
data class Personality(val name: String, val aggression: Double, val caution: Double) {
    companion object {
        val BALANCED = Personality("balanced", 1.0, 0.5)
        val AGGRESSIVE = Personality("aggressive", 1.3, 0.15)
        val DEFENSIVE = Personality("defensive", 0.9, 1.0)
        fun byName(n: String) = listOf(BALANCED, AGGRESSIVE, DEFENSIVE).firstOrNull { it.name == n.lowercase() } ?: error("unknown personality '$n'")
    }
}

/** SIM-30: what the AI counts a Glory Point as, in ducats (Christian, 2026-12-16, after measuring 30), where a scenario does not score one ([gloryDucats]). Only its own choices use it, never a score or a rule that names ducats. */
const val GLORY_DUCATS = 10
/** RULES-12: what a Sin Marker on an Altar of Torment is worth (the score of a Wrack with Pain, for each die), and the Cover an Anqa Guard gives one model. */
private const val ALTAR_SIN = 2.2
private const val GUARD_COVER = 2.0

/** RULES-31: a Glory Point to the AI, in ducats: [GLORY_VALUE] where the scenario scores it so (3 VP beside 1 per 10 ducats in the Great War, the value of Elimination), else [GLORY_DUCATS]. */
fun GameState.gloryDucats(): Int = if (scenario.vpPerTenDucatsTaken || scenario.valueWins) GLORY_VALUE else GLORY_DUCATS

/** SIM-30: what a model is worth to the AI: its ducats plus [gloryDucats] for each Glory Point it and its kit cost at the warband's own prices ([GameState.cost] alone leaves a Goetic Warlock at 0). */
fun GameState.aiWorth(m: ModelState): Int = cost(m) + gloryDucats() * gloryOf(m)

/** SIM-31: how much of the [HeuristicAi.forfeit] a Risky option pays, times its chance to fail. */
private const val FORFEIT_WEIGHT = 1.0
/** SIM-45: what the Wind Amulet has to gain, in expected ducats, to be used up: before the last two Turns, and in them. */
private const val WIND_KEEP = 3.0
private const val WIND_LATE = 0.5
/** SIM-51: the least a Dash must be worth, the same as a sure ACTION's: a failed Risky roll ends the Activation (Rulebook p.17), so one that gains nothing is not taken. */
private const val DASH_KEEP = 0.1
/**
 * SIM-46: what the Unholy Hymns take off an enemy's attack: about a third of its expected damage (-1 DICE: a roll at +1 DICE passes 28% less often, one at +0 45%),
 * and the weight of the danger that is spared a friend, the 0.6 of [HeuristicAi.exposureAt].
 */
private const val HYMNS_SHARE = 0.35
private const val HYMNS_WEIGHT = 0.6
/** ACTIONS that end the Activation (or the model) themselves: never counted as something to do first. */
private val ENDS_ACTIVATION = setOf("submit", "entropys-arrow", "call-of-the-flesh", "hold-your-fire", "cloud-of-gas", "burst", "detonate", "trigger-mine", "voice-of-god", FAITHFUL_SWITCH)

/**
 * Utility-based opponent: scores every legal action by expected ducats of enemy damage (using the exact odds
 * from the calculator), minus a penalty for ending in positions where enemies can hurt it. It only ever picks
 * from [GameState.legalActions], the same list a human would see.
 */
class HeuristicAi(val p: Personality, /** SCENARIOS-7 P5: how strongly platforms draw its shooters (0 only for the comparison tests). */ private val heightPull: Double = HEIGHT_PULL, /** SIM-44: what a gun that cannot fire yet counts for (0 only for the comparison tests). */ private val gunPull: Double = GUN_PULL,
    /** SIM-60: whether it plays for what a kill and a place score in its scenario (off only for the comparison tests). */ private val sceneDeeds: Boolean = true) : Player {
    /** SIM-51: told the score of the Dash [pickAction] settles on, for MechanicsProbe to count the ones that gain nothing; it changes no choice. */
    internal var onDash: ((Double) -> Unit)? = null

    private fun value(g: GameState, target: ModelState, odds: AttackOdds, tough: Boolean): Double =
        value(g, target, odds.pWound.toDouble(), odds.pDownOrWorse.toDouble(), odds.pOutOfAction.toDouble(), tough)

    private fun value(g: GameState, target: ModelState, pWound: Double, pDown: Double, pOoa: Double, tough: Boolean): Double {
        val c = g.aiWorth(target).toDouble()
        val fresh = tough && !target.toughUsed
        // TOUGH turns the first Out of Action into Down, so a fresh TOUGH target cannot be taken out outright.
        val ooa = if (fresh) 0.0 else pOoa
        var v = c * (ooa + (pDown - ooa) * 0.35 + (pWound - pDown) * 0.08)
        if (g.isLeader(target)) v *= 1.25
        return v
    }

    /** The chance of a special ACTION's Success Roll, from the same dice the resolver rolls (GameState.actionRoll). */
    private fun chance(g: GameState, m: ModelState, a: Action.Cast): Double = g.specialTest(m, a)?.second ?: 1.0

    private fun attackValue(g: GameState, a: ModelState, w: WeaponDef, t: ModelState, aPos: Pos = a.pos, tPos: Pos = t.pos, charged: Boolean = a.chargedThisTurn, dive: Boolean = a.divingBonus && w.kind == tc.engine.data.WeaponKind.MELEE, blastAt: Pt? = null, near: Boolean = false): Double {
        val ctx = g.attackContext(a, w, t, aPos, tPos, charged, dive, blastAt = blastAt)
        val (resolved, odds) = g.cache.get(if (near) ctx.copy(range = RangeBand.SHORT) else ctx)
        // Power of the Black Grail: the shield's Success Roll takes 2 DICE off the attack (or fails it) before it is rolled
        val k = resolved.spec.hitNet; val s = SuccessRoll.passChance(0).toDouble()
        val grail = if (w.kind == tc.engine.data.WeaponKind.RANGED && "black-grail-shield" in t.def.gear && !resolved.spec.autoHit) 1 - s + s * SuccessRoll.passChance(k - 2).toDouble() / SuccessRoll.passChance(k).toDouble() else 1.0
        // SIM-60: and what the kill scores; only the side that is playing knows its own Marks and Asset, so never for an enemy's attack
        val scored = if (sceneDeeds && a.side == g.active?.side && !(resolved.targetHasTough && !t.toughUsed)) g.sceneKillWorth(a, w, t, ctx, aPos, tPos) * odds.pOutOfAction.toDouble() else 0.0
        return ((if (t === g.dragon) g.dragonAttackWorth(a, w, resolved.spec, odds) else value(g, t, odds, resolved.targetHasTough)) + scored) * g.cleaveCount(w) * grail
    }

    private fun bestMelee(g: GameState, a: ModelState, t: ModelState, aPos: Pos = a.pos, tPos: Pos = t.pos, charged: Boolean = false, dive: Boolean = false): Double =
        g.meleeWeapons(a).filter { it.id != "trample" || t.status == Status.DOWN }
            .maxOfOrNull { attackValue(g, a, it, t, aPos, tPos, charged, dive || a.divingBonus) } ?: 0.0

    /**
     * Chance that move + charge bonus covers `steps` cells: the rough estimate of [potentialAt] and [threat], which have no route to ask [chargeOdds] about.
     * SIM-52: with the game's own Movement and Charge Bonus here too, one measured list lost more games than the limit, so it keeps the printed Movement and one D6.
     */
    internal fun reachProb(g: GameState, m: ModelState, steps: Int, standing: Boolean = false): Double {
        if (steps <= 0) return 1.0
        var ok = 0
        val bonuses = if (g.noChargeBonus(m)) listOf(0) else (1..6).toList()
        for (b in bonuses) {
            var total = minOf(12, m.def.move + (if (m.windActive) 3 else 0) + b)
            if (standing) total /= 2
            if (total >= steps) ok++
        }
        return ok.toDouble() / bonuses.size
    }

    /**
     * Cells between `m` on [pos] and [e]. MOVE-17: on the two levels of a deck they are not beside each other, whatever the plan shows: the way up or down counts
     * too, as many cells as the deck is high, and never less than out of reach of a Melee Attack.
     */
    private fun gridDist(g: GameState, m: ModelState, pos: Pos, e: ModelState): Int {
        val d = cheb(pos, e.pos)
        return if (!g.apartByDeck(pos, m, e)) d else maxOf(d, g.clearance(m, e)) + Math.abs(g.standHeight(pos, m) - g.standHeight(e.pos, e))
    }

    /** SIM-44: whether [m]'s best shot, were every enemy in sight and at Short Range, is worth more than its best fight: only then does a gun that cannot fire yet pull it. */
    internal fun shootsBest(g: GameState, m: ModelState): Boolean {
        val foes = g.enemiesOf(m); val guns = g.rangedWeapons(m).filter { it.range != null }
        if (gunPull == 0.0 || guns.isEmpty() || foes.isEmpty()) return false
        return foes.maxOf { e -> guns.maxOf { attackValue(g, m, it, e, near = true) * g.autoCount(it) } } > foes.maxOf { bestMelee(g, m, it, charged = true) }
    }

    /**
     * SIM-44: what a gun of [m] at [pos] that cannot fire at [e] yet counts for: a small share of its shot, less with every inch it is short of its range, and
     * twice as much where only a HEAVY weapon's Move stops it (Rulebook p.26), since it can fire from there next Turn.
     */
    private fun gunPullAt(g: GameState, m: ModelState, w: WeaponDef, pos: Pos, e: ModelState, clear: Boolean): Double {
        val short = maxOf(0, gridDist(g, m, pos, e) - w.range!!)
        return attackValue(g, m, w, e, pos, e.pos) * gunPull * (if (clear) 2 else 1) * (1.0 - short / 30.0).coerceAtLeast(0.0)
    }

    /** Best attack value the model could make from `pos` this activation (shooting, fighting or charging); for a [gunner] ([shootsBest]) also a little for the shots to come. */
    private fun potentialAt(g: GameState, m: ModelState, pos: Pos, canShoot: Boolean, moved: Boolean, gunner: Boolean = false): Double {
        if (g.carriedBy(m) != null) return 0.0   // SCENARIOS-25: it cannot attack with a crate in its arms
        var best = 0.0
        // SIM-25: a gun battery beside it, which it may fire only if it does not move (Sultanate p.21)
        if (canShoot && !moved && pos == m.pos && g.batteries.isNotEmpty())
            for (w in if (m.id == g.active?.id) g.batteryGuns(m) else g.batteriesInReach(m)) best = maxOf(best, gunValue(g, m, g.batteryOf(w)!!))
        for (e in g.enemiesOf(m)) {
            val d = gridDist(g, m, pos, e)
            val dc = d - (g.clearance(m, e) - 1)    // grid distance as if both bases were one cell: contact is 1
            if (canShoot && dc > 1) for (w in g.rangedWeapons(m)) {
                val heavy = moved && g.isHeavy(m, w)
                if (w.range == null || (heavy && !gunner)) continue
                val clear = g.withinAt(m, pos, e, e.pos, w.range) && g.seesAt(m, pos, e, e.pos)
                if (clear && !heavy) best = maxOf(best, attackValue(g, m, w, e, pos, e.pos))
                else if (gunner) best = maxOf(best, gunPullAt(g, m, w, pos, e, clear))
            }
            val melee = bestMelee(g, m, e, pos, e.pos, charged = dc > 1)
            if (dc <= 1) best = maxOf(best, melee)
            else {
                val approach = (1.0 - d / 30.0).coerceAtLeast(0.0)
                best = maxOf(best, melee * (reachProb(g, m, dc - 1) * 0.9 + approach * 0.25))
            }
        }
        return best
    }

    /** SIM-25: the best shot of battery [b] with [m] firing it, in expected ducats, from where the gun stands or from [from] after a push. */
    private fun gunValue(g: GameState, m: ModelState, b: GameState.Battery, from: Pt = b.centre): Double {
        val w = g.shotOf(b)
        return g.batteryTargets(b, from, m.side).maxOfOrNull { attackValue(g, m, w, it) } ?: 0.0
    }

    /**
     * SIM-25: the pull of an own gun battery on the model that would man it, the nearest of its crew: each gun it is nearest to with half of the gun's best
     * shot. [crewWorth] of a place is all of that within 1" of the gun, where it can be fired next Turn, and less with every inch away.
     */
    private fun crewPull(g: GameState, m: ModelState): List<Pair<GameState.Battery, Double>> {
        if (m.def.ranged == null || g.batteries.none { it.mannedBy(m.side) && it.placed }) return emptyList()
        val crew = g.batteryCrew(m.side).filter { it.def.ranged != null && it.alive }
        return g.batteries.filter { it.mannedBy(m.side) && it.placed }.filter { b -> crew.minByOrNull { g.gapToBattery(it, b) } === m }.map { it to gunValue(g, m, it) * 0.5 }
    }
    private fun crewWorth(g: GameState, m: ModelState, pull: List<Pair<GameState.Battery, Double>>, pos: Pos): Double =
        pull.sumOf { (b, v) -> (g.gapToBattery(m, b, pos) - 1).let { d -> if (d <= Geometry.EPS) v else v * 0.7 * (1.0 - d / 24.0).coerceAtLeast(0.0) } }

    /** The best shot [m] would have standing at [pos], in expected ducats, Elevated Position (Rulebook p.21) and all. */
    private fun shotFrom(g: GameState, m: ModelState, pos: Pos): Double {
        var best = 0.0
        for (e in g.enemiesOf(m)) for (w in g.rangedWeapons(m))
            if (w.range != null && g.withinAt(m, pos, e, e.pos, w.range) && g.seesAt(m, pos, e, e.pos)) best = maxOf(best, attackValue(g, m, w, e, pos, e.pos))
        return best
    }

    /**
     * SCENARIOS-7 P5: the platforms worth climbing to for a shooter, with how much better its best shot would be from each than from where it stands. A Move's
     * own score only sees the shot from where it ends, so without this a platform more than one Move away counts for nothing. Empty for fighters (the
     * objectives are theirs) and in the last Turn, when the climb is never paid back.
     */
    private fun perches(g: GameState, m: ModelState): List<Pair<Pos, Double>> {
        if (heightPull == 0.0 || g.turn >= g.maxTurns || (m.def.ranged ?: -9) <= (m.def.melee ?: -9) || g.rangedWeapons(m).isEmpty()) return emptyList()
        val here = shotFrom(g, m, m.pos)
        return g.board.platformSpots.filter { c -> g.standHeight(c, m) >= 3 && g.models.none { it !== m && it.alive && it.pos == c } }
            .map { it to (shotFrom(g, m, it) - here) * minOf(1.0, (g.maxTurns - g.turn) / 2.0) }.filter { it.second > 0.5 }
    }
    /** The pull of [spots] at [pos]: all of a platform's gain on it, less with every inch away, up as well as across. */
    private fun perchWorth(g: GameState, m: ModelState, spots: List<Pair<Pos, Double>>, pos: Pos): Double {
        val h = g.standHeight(pos, m)
        return spots.maxOf { (c, gain) -> maxOf(0, cheb(pos, c) - 1).let { d -> gain * (1.0 - (d + Math.abs(g.standHeight(c, m) - h)) / 24.0).coerceAtLeast(0.0) } } * heightPull
    }

    /** Rough expected ducats of damage enemies could do to `m` if it stood at `pos`. */
    private fun exposureAt(g: GameState, m: ModelState, pos: Pos): Double {
        // SIM-45: a model that moves away gives up the cover it dug this Activation (Fortify ACTION, Sultanate p.14)
        val leaves = m.fortified && pos != m.pos && g.act.dugCover && g.active?.id == m.id
        if (leaves) m.fortified = false
        try {
            var total = 0.0
            for (e in g.enemiesOf(m)) total += threat(g, m, pos, e)
            return total * 0.6
        } finally { if (leaves) m.fortified = true }
    }

    /**
     * SIM-46: the enemies an aura of [m] that weakens attacks should reach, each with the expected ducats the aura saves [m]'s friends; what it saves [m] itself is
     * left out, so it never walks into danger for its own sake. Only the Unholy Hymns so far (Heretic Legions p.9, Naval Raiders p.25): they do not add up, so an
     * enemy that another Chorister reaches already counts for nothing. An enemy that has been Activated attacks only next Turn: half, and nothing in the last Turn.
     */
    internal fun hymnsPull(g: GameState, m: ModelState): List<Pair<ModelState, Double>> {
        if ("unholy-hymns" !in m.def.abilities) return emptyList()
        val friends = g.models.filter { it.side == m.side && it.id != m.id && it.onTable && it.alive }
        val others = friends.filter { "unholy-hymns" in it.def.abilities }
        return g.enemiesOf(m).mapNotNull { e ->
            val turns = if (!e.activated) 1.0 else if (g.turn < g.maxTurns) 0.5 else 0.0
            if (turns == 0.0 || others.any { g.withinAt(it, it.pos, e, e.pos, g.hymnsRadius(it)) }) return@mapNotNull null
            // the odds count the Hymns where [m] stands now, so an enemy in reach already looks weaker than it is without them
            val open = if (g.withinAt(m, m.pos, e, e.pos, g.hymnsRadius(m))) 1 - HYMNS_SHARE else 1.0
            val worst = friends.maxOfOrNull { threat(g, it, it.pos, e) } ?: 0.0
            if (worst > 0.0) e to worst / open * HYMNS_SHARE * turns else null
        }
    }
    /** What the aura of [m] saves standing at [pos]: [pull] over the enemies it reaches from there. */
    private fun hymnsWorth(g: GameState, m: ModelState, pull: List<Pair<ModelState, Double>>, pos: Pos): Double {
        val r = g.hymnsRadius(m, pos)
        return pull.sumOf { (e, v) -> if (g.withinAt(m, pos, e, e.pos, r)) v else 0.0 } * HYMNS_WEIGHT
    }

    /** SIM-45, Fortify ACTION (Sultanate p.14, Prussia p.29): what the COVER Keyword (Rulebook p.25) saves [m] where it stands, before the chance of the roll. */
    private fun fortifySaves(g: GameState, m: ModelState): Double {
        if (m.fortified) return 0.0
        val open = exposureAt(g, m, m.pos)
        if (open <= 0.0) return 0.0
        m.fortified = true
        try { return p.caution * (open - exposureAt(g, m, m.pos)) } finally { m.fortified = false }
    }

    /**
     * SIM-45, Set Mine ACTION (Sultanate p.14, Prussia p.29): what mining the terrain piece [m] is in contact with is worth, before the chance of the roll. Each enemy the
     * mine would hurt (Rulebook p.26) counts with its chance to come into contact with the piece next Turn, up to the dearest of them, since the mine goes off once;
     * friends in contact with it count against it. Nothing for a piece its own side has to cross.
     */
    internal fun mineWorth(g: GameState, m: ModelState): Double {
        val piece = g.terrainPiece(m.pos) ?: return 0.0
        fun near(pos: Pos) = piece.minOf { cheb(it, pos) }
        fun hurts(o: ModelState) = o.onTable && o.alive && "NEGATE MINED" !in o.def.keywords
        fun hurt(o: ModelState) = selfInjuryValue(g, o, 0) + markerWorth(g, o)
        // Where a model is heading: the nearest enemy of its own, or the nearest objective its side does not control
        fun crosses(o: ModelState): Double {
            val d = near(o.pos) - 1; val move = g.moveStat(o)
            if (d <= 0 || d > 2 * move) return 0.0
            fun onTheWay(fromModel: Int, fromPiece: Int) = near(o.pos) + fromPiece <= fromModel + 1
            // MOVE-22: an objective is measured to its area, as everywhere else ([Board.objectiveSteps])
            val foe = g.enemiesOf(o).filter { it.onTable }.minByOrNull { cheb(o.pos, it.pos) }?.pos
            val goal = g.scenario.objectives.filter { g.objectiveController(it) != o.side }.minByOrNull { g.board.objectiveSteps(it, o.pos) }
            if ((foe == null || !onTheWay(cheb(o.pos, foe), near(foe))) &&
                (goal == null || !onTheWay(g.board.objectiveSteps(goal, o.pos), piece.minOf { g.board.objectiveSteps(goal, it) }))) return 0.0
            // a FLYING model sets a mine off only where its move ends (Rulebook p.26)
            return (if (d <= move) 0.5 else 0.25) * (if (g.isFlying(o)) 0.3 else 1.0)
        }
        val friends = g.alliesOf(m).filter { it.id != m.id && hurts(it) }
        if (friends.any { crosses(it) > 0.0 }) return 0.0
        val foes = g.enemiesOf(m).filter { hurts(it) }.map { crosses(it) to hurt(it) }.filter { it.first > 0.0 }
        if (foes.isEmpty()) return 0.0
        return minOf(foes.sumOf { (c, v) -> c * v }, foes.maxOf { it.second }) - friends.filter { near(it.pos) <= 1 }.sumOf { hurt(it) * 0.5 }
    }

    /** The best single attack [e] could make on [m] standing at [pos], in expected ducats. */
    private fun threat(g: GameState, m: ModelState, pos: Pos, e: ModelState): Double {
        val d = gridDist(g, m, pos, e)
        val dc = d - (g.clearance(m, e) - 1)    // grid distance as if both bases were one cell: contact is 1
        val standing = e.status == Status.DOWN
        var worst = 0.0
        for (w in g.rangedWeapons(e)) {
            if (w.range != null && g.withinAt(e, e.pos, m, pos, w.range) && dc > 1 && g.seesAt(e, e.pos, m, pos))
                worst = maxOf(worst, valueVs(g, e, w, m, e.pos, pos))
        }
        // SIM-25: the gun battery it could fire without moving
        if (g.batteries.isNotEmpty() && !standing) for (w in g.batteriesInReach(e))
            if (g.batteryCovers(g.batteryOf(w)!!, m, pos)) worst = maxOf(worst, valueVs(g, e, w, m, e.pos, pos))
        for (w in g.meleeWeapons(e)) {
            if (w.id == "trample" && m.status != Status.DOWN) continue
            val reach = if (dc <= 1) 1.0 else reachProb(g, e, dc - 1, standing)
            worst = maxOf(worst, valueVs(g, e, w, m, e.pos, pos, charged = dc > 1) * reach)
        }
        return worst * (if (standing) 0.5 else 1.0)
    }

    private fun valueVs(g: GameState, a: ModelState, w: WeaponDef, t: ModelState, aPos: Pos, tPos: Pos, charged: Boolean = false): Double =
        attackValue(g, a, w, t, aPos, tPos, charged)

    // ---------- Blood Marker spending ----------

    /** Value of keeping one Blood Marker on a model for later: roughly one extra injury die on a future hit. */
    /** Devouring Swarm: what the models after the target add, friends counted against it. */
    private fun swarmWorth(g: GameState, m: ModelState, w: WeaponDef, t: ModelState) = g.swarmPath(m, w, t).sumOf { v -> attackValue(g, m, w, v) * (if (v.side == m.side) -1.5 else 1.0) }
    private fun markerWorth(g: GameState, m: ModelState) = 0.07 * g.aiWorth(m)

    internal fun injuryValue(g: GameState, t: ModelState, dice: Int, mod: Int, bloodbath: Boolean, tough: Boolean, deadly: Boolean = false, agonising: Boolean = false, melt: Boolean = false, slayer: Boolean = false): Double {
        // The exact pool stops at 14 dice (base up to 4 + 10); more extra dice change the odds by almost nothing, so the estimate caps them.
        val d = Injury.distribution(dice.coerceIn(-10, 10), mod, bloodbath, deadly, agonising, melt, slayer)
        val pWound = 1.0 - d.probWhere { it <= 1 }.toDouble()
        val pDown = d.probWhere { it >= 7 }.toDouble()
        val pOoa = d.probWhere { it >= 9 }.toDouble()
        return value(g, t, pWound, pDown, pOoa, tough)
    }

    /** Expected cost to `m` of an Injury Roll with `dice` extra dice (a fall of dice x 3"), armour included. */
    private fun selfInjuryValue(g: GameState, m: ModelState, dice: Int): Double =
        injuryValue(g, m, dice, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, m.def.key)), false, tc.engine.rules.Resolver.hasTough(g.data, m.def.key))

    /** SIM-42: expected loss from the mines [m] sets off along [cells]: an Injury Roll and the SHRAPNEL Blood Marker each (Rulebook p.26). */
    private fun mineCost(g: GameState, m: ModelState, cells: List<Pos>): Double =
        if (g.mines.isEmpty()) 0.0 else g.mineRisks(m, cells).sumOf { it.second } * (selfInjuryValue(g, m, 0) + markerWorth(g, m) * (if (g.scenario.rules.mines?.gas == true && !g.negates(m, "GAS")) 2 else 1))

    /** SCENARIOS-28: what it costs [m] to stand on [p] in a Gas Cloud: the Blood Marker of its next Activation (Rulebook p.94), and the risk that an enemy with BLAST or FIRE explodes it. */
    private fun gasStay(g: GameState, m: ModelState, p: Pos): Double {
        if (!g.inGas(m, p)) return 0.0
        val burn = if (g.byCloud(m, p) && g.enemiesOf(m).any { e -> e.onTable && g.rangedWeapons(e).any { explodesClouds(e, it) } }) 0.25 * selfInjuryValue(g, m, 2) else 0.0
        return (if (g.negates(m, "GAS") || g.turn >= g.maxTurns) 0.0 else markerWorth(g, m)) + burn
    }

    /** SIM-42: the chance that the mines on the route of a charge at [t] do not stop it: none goes off, none takes [m] Down, and it does not halt out of reach to defuse one. */
    private fun pastMines(g: GameState, m: ModelState, t: ModelState, plan: GameState.Plan): Double {
        if (g.mines.isEmpty()) return 1.0
        val halt = g.haltStep(m, plan.cells)
        if (halt >= 0) return if (g.reaches(plan.cells[halt], m, t)) g.riskyChance(m) else 0.0
        val stands = 1.0 - Injury.distribution(0, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, m.def.key)), false).probWhere { it >= 7 }.toDouble()
        return g.mineRisks(m, plan.cells).fold(1.0) { p, (_, live) -> p * (1.0 - live * (1.0 - stands)) }
    }

    /** SIM-52: the chance that a Charge at [t] along [plan] arrives: the odds the resolver plays out (Movement as it stands, Charge Bonus, SKIRMISHER), past the mines. */
    internal fun chargeReach(g: GameState, m: ModelState, t: ModelState, plan: GameState.Plan, past: Double = pastMines(g, m, t, plan)): Double = g.chargeOdds(m, t, plan) * past

    /** SCENARIOS-27: what it costs [m] to stand on [p] beside an Ichor Pit: the Injury Roll if it ends its Activation there (Rulebook p.91), less while it can still get away. */
    private fun pitStay(g: GameState, m: ModelState, p: Pos): Double {
        if (!g.volatileAt(m, p)) return 0.0
        val ways = (if (g.act.movedOrCharged) 0 else 1) + (if (g.act.dashed) 0 else 1) - (if (p == m.pos) 0 else 1)
        return selfInjuryValue(g, m, 0) * (if (ways > 0 && TAKE_SAMPLE !in m.spellsCast) 0.35 else 1.0)
    }

    /** MOVE-28: the chance that the falls of 3" or more on the route of a charge leave [m] on its feet (Rulebook p.20). */
    private fun pastFalls(g: GameState, m: ModelState, plan: GameState.Plan): Double = if (g.levitates(m)) 1.0 else g.planHazards(m, plan).filter { (a, b) -> g.falls(a, b, m) && !g.climbsOver(a, b, m) }
        .fold(1.0) { p, (a, b) -> p * (1.0 - Injury.distribution(g.fallOf(a, b, m) / 3, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, m.def.key)), false).probWhere { it >= 7 }.toDouble()) }

    /** Expected loss from the Risky rolls, climbs and falls along a route. */
    private fun hazardCost(g: GameState, m: ModelState, hazards: List<Pair<Pos, Pos>>): Double {
        val pFail = 1.0 - SuccessRoll.passChance(0).toDouble()
        var total = 0.0
        for ((from, to) in hazards) {
            if (g.climbsOver(from, to, m) || g.climbsAcross(from, to, m)) total += pFail * g.aiWorth(m) * 0.05   // MOVE-13, MOVE-23, a climb over a thin piece or across a narrow gap: a failure ends the activation where it started
            else if (cheb(from, to) > 1) {                                      // a jump over a gap (p.20): a failure ends the activation in the gap
                val gap = g.board.lineFrom(from, to).dropLast(1)
                val wide = gap.size * (if (from.x != to.x && from.y != to.y) 1.41 else 1.0) >= g.baseMm(m) / 25.4
                val depth = g.fallOf(from, gap.first(), m)
                if (wide) total += pFail * (g.aiWorth(m) * 0.05 + (if (depth >= 3) selfInjuryValue(g, m, depth / 3) else 0.0))
            } else if (g.climbs(from, to, m)) total += pFail * g.aiWorth(m) * 0.05   // the rest of the activation is wasted
            if (g.dangerousTo(to, m) && !g.dangerousTo(from, m)) total += pFail * selfInjuryValue(g, m, 0)
            if (g.falls(from, to, m) && !g.climbsOver(from, to, m)) total += selfInjuryValue(g, m, g.fallOf(from, to, m) / 3)
        }
        return total
    }

    /** Black Heart costs a Sin Marker the side could use on a spell: cast it only when the extra die really helps the roll. */
    override fun castBlackHeart(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String): Boolean =
        SuccessRoll.passChance(dice + 1).toDouble() - SuccessRoll.passChance(dice).toDouble() >= 0.1

    /**
     * Perversion of God's Laws: removing a Sin Marker instead of placing a Blood Marker is worth it when the Court side could still cast a spell
     * able to put one of our objective-holding models Down or Out of Action; otherwise the Blood Marker (a weakness to exploit) is placed.
     */
    override fun perversion(g: GameState, target: ModelState, by: ModelState?): Boolean = g.sinThreatensObjectiveHolders(target.side)

    /** Blood Markers of Raining Blood stay on the enemies: taking Sin Markers instead (Mortal Suffering, Court p.6) would only give back what the spell cost. */
    override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String): Boolean = g.bloodSpell != "raining-blood"

    /** Sin Markers to leave for the dearest other Goetic Spell the active model or a friend still to Activate could cast, or for an Oracle Beast Cloak (Cost 3, at any time) or a Black Heart (Cost 1): a Blood Marker is the least of their uses. */
    private fun sinReserve(g: GameState, m: ModelState): Int =
        g.models.filter { it.side == m.side && it.onTable && it.alive }.maxOfOrNull { o ->
            o.def.abilities.filter { it != "raining-blood" && it !in o.spellsCast && !(it == "oracle-beast-cloak" && "bestial-skin-cloak" in o.def.gear) }.maxOfOrNull {
                when {
                    it == "oracle-beast-cloak" -> 3
                    o !== m && o.activated -> 0
                    it == "black-heart" -> 1
                    else -> castCosts[it]?.max() ?: 0
                }
            } ?: 0
        } ?: 0

    /** What a spell paid with Blood Markers costs ([paysInBlood]): the markers taken off enemies are lost to our later rolls, those off our own Wretched are lost to theirs. */
    private fun bloodPrice(g: GameState, m: ModelState, cost: Int): Double = if (!paysInBlood(m) || g.act.freeSpell) 0.0 else
        g.spellBill(cost, m.side, m).sumOf { (t, n) -> n * markerWorth(g, t) * (if (t.side == m.side) -1 else 1) }

    /** How good the model's place is for it, in the same terms as a Move's score: what it could do from there, what could be done to it, and the objectives. */
    private fun placeValue(g: GameState, m: ModelState): Double =
        potentialAt(g, m, m.pos, canShoot = !g.act.shot, moved = g.act.movedOrCharged || g.act.dashed) * p.aggression * 0.8 -
            p.caution * exposureAt(g, m, m.pos) + objectiveValue(g, m, m.pos)

    /**
     * What [m] gains by a spell that puts models elsewhere: [place] moves them (false when they cannot stand there), the board is valued, and every
     * model in [moved] goes back to its exact point. Null when the places do not work.
     */
    private fun placeGain(g: GameState, m: ModelState, moved: List<ModelState>, worth: () -> Double, place: () -> Boolean): Double? {
        val was = moved.map { it.at }
        val before = worth()
        try { return if (place()) worth() - before else null } finally { moved.forEachIndexed { i, o -> o.at = was[i] } }
    }

    /** Charm of Acedia: what an attack gains when its Success Roll is certain (the attack's value grows by 1 / its chance to hit). */
    private fun sureGain(g: GameState, m: ModelState, w: WeaponDef, t: ModelState): Double {
        val spec = g.cache.get(g.attackContext(m, w, t)).first.spec
        if (spec.autoHit) return 0.0
        return attackValue(g, m, w, t) * (1.0 / SuccessRoll.passChance(spec.hitNet.coerceIn(-6, 6)).toDouble() - 1.0) / g.cleaveCount(w)
    }

    /**
     * Call of the Flesh (Court p.25): what is gained when [e] is the next enemy to Activate. It must come toward the caster, so a HEAVY weapon does not fire,
     * and it cannot attack the caster for the rest of the Turn.
     */
    private fun lureWorth(g: GameState, m: ModelState, e: ModelState): Double {
        val heavy = if (e.status != Status.ACTIVE) 0.0 else g.rangedWeapons(e).filter { g.isHeavy(e, it) }.maxOfOrNull { w ->
            g.enemiesOf(e).filter { w.range != null && g.within(e, it, w.range) && g.sees(e, it) }.maxOfOrNull { attackValue(g, e, w, it) } ?: 0.0 } ?: 0.0
        return maxOf(threat(g, m, m.pos, e), heavy) * 0.6
    }

    /**
     * What a piece that is set up gives its side, and loses when it is chewed (RULES-12). An Altar of Torment: [ALTAR_SIN] for each Sin Marker on it and,
     * while a model is Tortured there, for the 3 dice of one more Wrack with Pain. An Anqa Guard: [GUARD_COVER] for each model within 1" of it.
     * A piece still carried is worth nothing to chew.
     */
    private fun pieceWorth(g: GameState, t: ModelState, id: String): Double {
        val cells = g.setUpCells(t, id) ?: return 0.0
        if (id.startsWith("altar-of-torment")) return g.altarOf(t)!!.let { ALTAR_SIN * (it.sin + if (it.tortured) 3 else 0) }
        return GUARD_COVER * g.models.count { o -> o.side == t.side && o.onTable && o.alive && cells.any { g.toCell(o, it) <= 1 + Geometry.EPS } }
    }

    /** Uncaring Gluttony: the price of the Equipment (a Glory Point counts as [gloryDucats]) and any protection the enemy loses with it; a DEPLOYABLE: [pieceWorth]. */
    private fun gearWorth(g: GameState, t: ModelState, id: String): Double {
        val rule = g.data.rule(id)
        if ("DEPLOYABLE" in rule.tags) return pieceWorth(g, t, id)
        fun hurt(key: String) = injuryValue(g, t, 0, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, key)), false, tc.engine.rules.Resolver.hasTough(g.data, key))
        return (rule.cost + rule.glory * g.gloryDucats()) * 0.1 + (hurt(t.def.key + "+~" + id) - hurt(t.def.key)).coerceAtLeast(0.0) * 0.5
    }

    /** After a charge reaches its target with movement left: circle round to a cell in reach of more enemies when its melee prospects beat the exposure it adds. */
    override fun chargeWrap(g: GameState, m: ModelState, target: ModelState, from: Pos, options: List<WrapOption>, spare: Int): WrapOption? {
        fun score(pos: Pos, others: List<Int>): Double {
            val best = (listOf(target) + others.map { g.model(it) }).maxOf { bestMelee(g, m, it, pos, it.pos, charged = true) }
            return best * p.aggression * 0.8 - p.caution * exposureAt(g, m, pos)
        }
        // Suicidal Bravery (Rulebook p.79): a charge that ends within 1" of a second enemy scores a Glorious Deed, so the AI leans toward such a cell while the deed is open
        val bravery = if (g.scenario.deedVp.containsKey("Suicidal Bravery") && "Suicidal Bravery" !in g.deeds[m.side]) 0.5 * p.aggression else 0.0
        val stayBonus = if (bravery > 0.0 && g.models.any { it.side != m.side && it.id != target.id && it.onTable && it.alive && g.touch(from, m, it) }) bravery else 0.0
        val stay = score(from, emptyList()) + stayBonus
        return options.map { it to score(it.to, it.touching) + (if (it.touching.isNotEmpty()) bravery else 0.0) }.filter { it.second > stay + 1e-9 }.maxByOrNull { it.second }?.first
    }

    override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int {
        var best = 0; var bestScore = 0.0
        val spec = resolved.spec
        val baseline = value(g, target, g.cache.odds(spec), resolved.targetHasTough)
        val max = minOf(6, attacker.markers)
        for (j in (if (g.spendsAllOrNone(target.side)) max else 1)..max) {
            val v = value(g, target, g.cache.odds(spec.copy(hitNet = spec.hitNet - j)), resolved.targetHasTough)
            val score = (baseline - v) - j * markerWorth(g, attacker)
            if (score > bestScore) { bestScore = score; best = j }
        }
        return best
    }

    /** Spending a rival's Blood Markers on its Success Roll: worth it when the lost chance is big against what the markers would do later (extra injury dice). */
    override fun spendOnTest(g: GameState, m: ModelState, dice: Int, what: String): Int {
        var best = 0; var bestScore = 0.0
        val stake = 0.3 * g.aiWorth(m)           // a failed roll wastes the activation
        val base = SuccessRoll.passChance(dice).toDouble()
        val max = minOf(6, m.markers)
        for (j in (if (g.spendsAllOrNone(1 - m.side)) max else 1)..max) {
            val score = (base - SuccessRoll.passChance(dice - j).toDouble()) * stake - j * markerWorth(g, m)
            if (score > bestScore) { bestScore = score; best = j }
        }
        return best
    }

    override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend {
        val spec = resolved.spec
        val dice = spec.injDice + if (critical) spec.critBonus else 0
        if (target === g.dragon) return g.dragonSpend(attacker, weapon, spec, dice)
        val hold = markerWorth(g, target)
        var best = InjurySpend.NONE
        var bestScore = injuryValue(g, target, dice, spec.injMod, false, resolved.targetHasTough, spec.deadly, spec.agonising, spec.melt, spec.slayer)
        val bbCost = g.bloodbathCost(target, attacker, weapon)
        for (s in g.injurySpends(attacker, target, weapon)) {
            if (s == InjurySpend.NONE) continue
            val spent = s.extraDice + if (s.bloodbath) bbCost else 0
            val v = injuryValue(g, target, dice + s.extraDice, spec.injMod, s.bloodbath, resolved.targetHasTough, spec.deadly, spec.agonising, spec.melt, spec.slayer) - spent * hold
            if (v > bestScore) { bestScore = v; best = s }
        }
        return best
    }

    private fun objectiveValue(g: GameState, m: ModelState, pos: Pos, goals: List<Goal> = g.goals(m, sceneDeeds)): Double = maxOf(aiObjectiveValue(g, m, pos, goals), if (sceneDeeds && m.side == g.active?.side) breakThrough(g, m, pos) else 0.0)

    /**
     * SIM-60, Linebreaker (II, Rulebook p.80): in the last two Turns the Asset wants to end an Activation in the enemy Deployment Zone, less what its side loses if it
     * goes Out of Action there, as far as that is likelier than where it stands. 0 when it cannot get there in the Turns left. In the last Turn only an enemy still
     * to be Activated can harm it.
     */
    private fun breakThrough(g: GameState, m: ModelState, pos: Pos): Double {
        if (!g.linebreaker(m) || g.turn < g.maxTurns - 1) return 0.0
        val b = g.board; val foe = 1 - m.side
        fun steps(p: Pos) = if (Deployment.isLeft(g, foe)) maxOf(0, p.x - (b.fieldLeft + b.zoneDepth - 1)) else maxOf(0, b.fieldRight + 1 - b.zoneRight - p.x)
        // a Move and a Dash each Turn, this one's only as far as it is still to come
        if (steps(m.pos) > g.moveStat(m) * 2 * (g.maxTurns - g.turn + 1)) return 0.0
        val deed = 12.0 * g.scenario.deedVp.getValue("Linebreaker"); val d = steps(pos)
        if (d > 0) return deed * (1.0 - d / 26.0).coerceAtLeast(0.0) * 0.5
        fun lost(p: Pos) = minOf(1.0, g.enemiesOf(m).filter { g.turn < g.maxTurns || !it.activated }.sumOf { threat(g, m, p, it) } * 0.6 / maxOf(1, g.aiWorth(m)))
        return (deed - 12.0 * g.scenario.rules.assetVp * (lost(pos) - lost(m.pos)).coerceAtLeast(0.0)).coerceAtLeast(0.0)
    }

    override fun pickModel(g: GameState, cands: List<ModelState>, rng: Rng): ModelState =
        cands.maxByOrNull { m ->
            val standing = m.status == Status.DOWN
            potentialAt(g, m, m.pos, canShoot = !standing, moved = false) * (if (standing) 0.5 else 1.0) + g.crateHaste(m) + rng.nextInt(1000) / 1_000_000.0
        }!!

    /**
     * Value of Dashing to each candidate cell and then Charging from it, for enemies that cannot be charged from where
     * the model stands. Only the few cells nearest the ideal distance (Movement + an average charge roll) are tried,
     * so this stays cheap.
     */
    internal fun dashChargeSetups(g: GameState, m: ModelState, cells: List<Pos>): Map<Pos, Double> {
        val flags = g.act
        if (cells.isEmpty() || flags.movedOrCharged || flags.shotNonAssault || g.meleeWeapons(m).isEmpty()) return emptyMap()
        val out = HashMap<Pos, Double>()
        val ideal = if ("charge-of-hatred" in m.def.abilities) 12 else g.moveStat(m) + 3
        val start = m.pos; val startAt = m.at
        for (t in g.enemiesOf(m)) {
            if (g.seesAt(m, start, t, t.pos) && g.withinAt(m, start, t, t.pos, 12)) continue    // already chargeable: no need to Dash first
            val picks = cells.filter { g.gapIn(m, it, t, t.pos).let { d -> d > 1 + Geometry.EPS && d <= 12 + Geometry.EPS } && g.seesAt(m, it, t, t.pos) }
                .sortedBy { Math.abs(g.gapIn(m, it, t, t.pos) - ideal) }.take(4)
            for (c in picks) {
                m.pos = c
                try {
                    val plan = g.chargePlan(m, t) ?: continue
                    val reach = chargeReach(g, m, t, plan)
                    val fight = bestMelee(g, m, t, charged = true)
                    val retaliation = g.meleeWeapons(t).maxOfOrNull { valueVs(g, t, it, m, t.pos, plan.cells.last()) } ?: 0.0
                    val v = reach * fight * p.aggression * 0.9 - p.caution * retaliation * 0.5 * reach - mineCost(g, m, plan.cells)
                    if (v > (out[c] ?: 0.0)) out[c] = v
                } finally { m.at = startAt }
            }
        }
        return out
    }

    override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action {
        val m = g.active!!
        // RULES-39: a Charge that always falls short is weighed only when a rule leaves nothing else (Wrathful, Call of the Flesh)
        if (legal.all { it is Action.Charge && !it.dive && !it.rough && g.chargePlan(m, g.model(it.targetId)) == null }) return legal.first()
        val flags = g.act
        val gunner by lazy { shootsBest(g, m) }
        val baseline by lazy { potentialAt(g, m, m.pos, canShoot = !flags.shot, moved = false, gunner = gunner) }
        val baseExposure by lazy { exposureAt(g, m, m.pos) }
        val plans by lazy { g.allMovePlans(m) }
        val pull by lazy { crewPull(g, m) }
        val perches by lazy { perches(g, m) }
        val hymns by lazy { hymnsPull(g, m) }
        val goals by lazy { g.goals(m, sceneDeeds) }
        val moveScores = HashMap<Pos, Double>()
        val moveHazards = HashMap<Pos, List<Pair<Pos, Pos>>>()
        val scored = ArrayList<Pair<Action, Double>>()
        val dashNet = g.dashDice(m) + (if (g.beastReady(m)) 1 else 0)
        // SIM-48: the cells to go to in the order they lie from the model's own table edge, not as the search found them, so the random term and equal [dashChargeSetups] treat both sides alike
        val edge = Deployment.fromOwnEdge(g, m.side)
        val moves = legal.filterIsInstance<Action.Move>().sortedWith { x, y -> edge.compare(x.to, y.to) }
        val dashes = legal.filterIsInstance<Action.Dash>().sortedWith { x, y -> edge.compare(x.to, y.to) }
        val chargeSetups by lazy { dashChargeSetups(g, m, dashes.map { it.to }) }
        val inPit = g.volatilePit(m) != null
        var best: Action = Action.End
        var bestScore = 0.0
        // A spell that ends the Activation is weighed only once nothing else is worth doing.
        var last: Action? = null
        var lastScore = 1.0
        // Charm of Acedia: the attack that gains most from a certain Success Roll.
        val sureBest by lazy {
            legal.maxOf { a -> when (a) {
                is Action.Shoot -> if (a.at == null) sureGain(g, m, g.data.weaponOf(m.def, a.weaponId), g.model(a.targetId)) else 0.0
                is Action.Fight -> if (g.model(a.targetId).side != m.side) sureGain(g, m, g.data.weaponOf(m.def, a.weaponId), g.model(a.targetId)) else 0.0
                else -> 0.0
            } } * p.aggression
        }
        // Shots at a point (a BLAST weapon that is not a Grenade, Rulebook p.24) are not in `legal`: weigh the few worth taking.
        val pointShots = if (g.rangedWeapons(m).any { g.pointBlast(it) }) g.pointShots() else emptyList()
        // RULES-15: Burning Inferno may be cast at a point too (Court p.11, Rulebook p.24), valued below like a cast at a model
        val infernoPoints = if (g.infernoCosts(m).isNotEmpty()) g.infernoPointCasts() else emptyList()
        fun moveScore(to: Pos, plan: GameState.Plan): Double {
            val hazards = g.planHazards(m, plan).also { moveHazards[to] = it }
            val moved = potentialAt(g, m, to, canShoot = !flags.shot, moved = true, gunner = gunner)
            var v = (moved - baseline) * p.aggression * 0.8
            v -= p.caution * (exposureAt(g, m, to) - baseExposure)
            v += objectiveValue(g, m, to, goals) - objectiveValue(g, m, m.pos, goals)
            if (pull.isNotEmpty()) v += (crewWorth(g, m, pull, to) - crewWorth(g, m, pull, m.pos)) * p.aggression
            if (perches.isNotEmpty()) v += (perchWorth(g, m, perches, to) - perchWorth(g, m, perches, m.pos)) * p.aggression
            if (hymns.isNotEmpty()) v += (hymnsWorth(g, m, hymns, to) - hymnsWorth(g, m, hymns, m.pos)) * p.caution
            if (hazards.isNotEmpty()) v -= hazardCost(g, m, hazards) + mineCost(g, m, plan.cells)
            if (g.scenario.rules.pits != null) v -= pitStay(g, m, to) - pitStay(g, m, m.pos)
            if (g.scenario.rules.bunkers != null) v -= gasStay(g, m, to) - gasStay(g, m, m.pos)
            return v
        }
        for (a in moves + dashes + legal.filter { it !is Action.Move && it !is Action.Dash } + pointShots + infernoPoints) {
            var s = when (a) {
                is Action.End, is Action.Retreat -> continue
                is Action.Cast -> {
                    val t = if (a.targetId >= 0) g.model(a.targetId) else null
                    when (a.spell) {
                        "light-of-samael" -> injuryValue(g, t!!, 0, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, t.def.key)), false, tc.engine.rules.Resolver.hasTough(g.data, t.def.key)) * p.aggression
                        "exquisite-pain" -> if (t!!.side == m.side) continue else markerWorth(g, t) * a.cost * 1.2
                        "raining-blood" -> if (g.spellBlood(m.side, m) - a.cost < sinReserve(g, m)) continue else a.cmd.split(',').map { g.model(it.toInt()) }
                            .filter { it.blood < 6 && "berserker" !in it.def.abilities && "wrath-of-god" !in it.def.abilities }.sumOf { markerWorth(g, it) } * p.aggression
                        // RULES-8 (Court p.21, p.29): the worth of the markers the AI would take (the same pick it answers with); What is Yours is Mine
                        // is cast only at a Cost it fills.
                        "greedy-hearts", "what-is-yours-is-mine" -> {
                            val limit = theftLimit(a.spell, a.cost)
                            val (takes, v) = g.suggestTakes(m, g.theftCandidates(m, a.spell, a.targetId), theftKinds(a.spell), limit)
                            if (v < 1.0 || (a.spell == "what-is-yours-is-mine" && takes.sumOf { it.n } < limit)) continue else v
                        }
                        CLAIM_RELIC -> g.markerWorth(m, a, sceneDeeds) * chance(g, m, a)
                        in SAMPLE_ACTIONS -> (g.sampleWorth(m, a) - (if (g.volatilePit(m) != null) markerWorth(g, m) else 0.0)).also { if (it <= 0) continue }
                        in TRAIN_ACTIONS -> (g.trainWorth(m, a) * chance(g, m, a)).also { if (it <= 0) continue }
                        in CHARGE_ACTIONS -> g.chargeWorth(m, a) { injuryValue(g, it, 0, 0, false, tc.engine.rules.Resolver.hasTough(g.data, it.def.key)) }.also { if (it <= 0) continue }
                        EXPLODE_CLOUD -> {
                            val once = g.cacheRoll(m, a)?.let { chance(g, m, a) } ?: 1.0; var miss = 1.0
                            repeat(g.cacheShots(m, g.cacheWeapon(m, a)!!)) { miss *= 1 - once }
                            (g.cloudWorth(m, a) { selfInjuryValue(g, it, 2) + (if (g.negatesFire(it)) 0.0 else markerWorth(g, it)) } * (1 - miss) * p.aggression).also { if (it <= 0) continue }
                        }
                        DESTROY_CACHE -> g.markerWorth(m, a, sceneDeeds).also { if (it <= 0) continue }
                        "charm-of-acedia" -> if (sureBest < 1.0) continue else {
                            // Before the attack it is for: it has to beat that attack's own score to be cast first.
                            val next = legal.maxOf { x -> when (x) {
                                is Action.Shoot -> if (x.at == null) attackValue(g, m, g.data.weaponOf(m.def, x.weaponId), g.model(x.targetId)) * g.autoCount(g.data.weaponOf(m.def, x.weaponId)) else 0.0
                                is Action.Fight -> if (g.model(x.targetId).side != m.side) attackValue(g, m, g.data.weaponOf(m.def, x.weaponId), g.model(x.targetId)) else 0.0
                                else -> 0.0
                            } } * p.aggression
                            next + sureBest
                        }
                        "uncaring-gluttony" -> gearWorth(g, t!!, a.cmd).let { if (it < 1.0) continue else it * p.aggression }
                        "call-of-the-flesh" -> {
                            // The opponent picks who Activates next, so the spell is worth the average of those still to go.
                            val foes = g.candidates(1 - m.side).filter { it.onTable }
                            if (foes.isEmpty()) continue
                            val v = foes.sumOf { lureWorth(g, m, it) } / foes.size
                            if (v > lastScore) { lastScore = v; last = a }
                            continue
                        }
                        "coveted-position" -> {
                            // a redeploy, not a move (Court p.29, Rulebook p.15): a model that cannot be forced to move changes places too (SIM-34)
                            val mine = m.at; val other = t!!.at
                            // A friend's place counts as the caster's does; an enemy only loses the objective it stands by.
                            val worth = { placeValue(g, m) + (if (t.side != m.side) -objectiveValue(g, t, t.pos) else
                                objectiveValue(g, t, t.pos) - p.caution * exposureAt(g, t, t.pos) + (if (t.activated) 0.0 else potentialAt(g, t, t.pos, canShoot = true, moved = false) * p.aggression * 0.8)) }
                            val v = placeGain(g, m, listOf(m, t), worth) { m.at = other; t.at = mine; g.walkable(m.pos, m) && g.walkable(t.pos, t) } ?: continue
                            if (v < 1.0) continue else v
                        }
                        "left-hand-path" -> {
                            val to = spellMoveTo(g, m, a) ?: continue
                            val v = placeGain(g, m, listOf(m), { placeValue(g, m) }) { m.pos = to; true } ?: continue
                            if (v < 1.0) continue else v
                        }
                        "goetic-portal" -> {
                            val to = spellMoveTo(g, m, a) ?: continue; val from = m.pos
                            val worth = { placeValue(g, m) - (if (t != null) objectiveValue(g, t, t.pos) else 0.0) }
                            val v = placeGain(g, m, listOfNotNull(m, t), worth) {
                                m.pos = to
                                // taking an enemy along that stays behind is the plain cast
                                if (t == null) true else if (g.immovable(t)) false else g.portalSpot(m, t, from)?.let { t.pos = it; true } ?: false
                            } ?: continue
                            if (v < 1.0) continue else v
                        }
                        "tempt-fate" -> g.aiWorth(t!!) * 0.17 * p.aggression
                        "wrack" -> { val d = g.autoWrack(g.altars[a.cmd.toInt()]); if (d == 0) continue else 2.2 * d * p.aggression }
                        // Gruesome Weight and Omnia Devoranda (tortureSin), from a friend that lies Down anyway; another friend already Down costs nothing either
                        "torture" -> if (g.gruesome(t!!) || t.status == Status.DOWN) g.tortureSin(m, t).let { (hit, miss) -> ALTAR_SIN * (miss + chance(g, m, a) * (hit - miss)) } else continue
                        "infanticide" -> { val gain = g.freeSpellGain(m); if (gain == 0) continue else gain * 1.6 - g.aiWorth(t!!) * 0.05 }
                        "mocking-reflection" -> 0.3
                        "dispassionate-gaze" -> markerWorth(g, t!!) * (if (t.activated) 2 else 1) * 1.2 * p.aggression
                        "entropys-arrow" ->
                            // Worth it for a caster with nothing to hit yet while friends are still to Activate: it acts last, with the board settled.
                            if (g.candidates(m.side).any { it.id != m.id } && g.enemiesOf(m).none { g.within(m, it, 12) && g.sees(m, it) }) 1.0 else continue
                        "lotus-eater" -> {
                            if (g.moveStat(t!!) + 3 < g.apart(m, t)) continue   // Court p.42: its Movement as it stands, plus the Charge Bonus
                            bestMelee(g, m, t, charged = true) * p.aggression * 0.9
                        }
                        "undo-creation" -> {
                            // A burning piece costs whoever stands on or crosses it: worth it when more enemies than friends are near it.
                            val cell = a.cmdCell()
                            val piece = g.undoPieces().firstOrNull { cell in it } ?: continue
                            val near = { o: ModelState -> piece.any { cheb(it, o.pos) <= 2 } }
                            val v = g.enemiesOf(m).filter(near).sumOf { markerWorth(g, it) * 2 } - g.alliesOf(m).filter(near).sumOf { markerWorth(g, it) * 2.5 }
                            if (v <= 0.0) continue else v * p.aggression
                        }
                        "rend-the-world" -> {
                            // The dearest enemies on the line take the high dice; the attacker takes the lowest and the Sin Markers spent are lost.
                            val n = a.cmd.substringAfter(':').toInt()
                            val line = g.lineTouches(m, a.cmdCell())
                            val foes = line.filter { it.side != m.side }.sortedByDescending { g.aiWorth(it) }.take(n - 1)
                            val gain = foes.sumOf { markerWorth(g, it) * 4.0 }
                            val loss = markerWorth(g, m) * 1.2 + line.count { it.side == m.side && it.id != m.id }.coerceAtMost(maxOf(0, n - 1 - foes.size)) * 3.0 + n * 1.0
                            if (gain - loss <= 0.0) continue else (gain - loss) * p.aggression
                        }
                        "submit" -> if (g.models.any { it.side == m.side && it.alive && "DEMONIC" in it.def.keywords }) 3.0 else continue
                        "hellfire-spit" -> attackValue(g, m, HELLFIRE_SPIT, t!!) * p.aggression
                        "ammunition-sacrament" -> if (t!!.activated || g.data.weaponsOf(t.def).none { it.kind == tc.engine.data.WeaponKind.RANGED }) continue else chance(g, m, a) * (if (a.cmd == "echo") 1.2 else 0.8) * p.aggression
                        "divine-judgement" -> attackValue(g, m, DIVINE_JUDGEMENT, t!!) * p.aggression * 0.8
                        "fools-reward" -> attackValue(g, m, g.data.weapon("fools-reward-attack"), t!!) * p.aggression * 0.9
                        "burning-inferno" -> {
                            // The resolver's blast list and odds (cover, range, armour, AP by Sin paid), the same numbers the player is shown.
                            val area = g.castArea(m, a) ?: continue
                            g.areaOdds(m, g.data.weapon(INFERNO_ATTACK), area, a.cost, a).sumOf { r ->
                                val v = value(g, r.model, r.pWound, r.pDown, r.pOut, r.tough)
                                if (r.model.side == m.side) -v * 1.2 else v
                            } * p.aggression
                        }
                        "slavemaster" -> {
                            val parts = a.cmd.split(':')
                            if (parts.size < 3) continue   // a Sacrifice or a Move
                            val fiend = g.model(a.targetId); val v = g.model(parts[1].toInt())
                            attackValue(g, fiend, g.data.weapon(parts[2]), v) * p.aggression * 0.9
                        }
                        "aim" -> {
                            val best = legal.filterIsInstance<Action.Shoot>().maxOfOrNull { attackValue(g, m, g.data.weaponOf(m.def, it.weaponId), g.model(it.targetId)) } ?: continue
                            SuccessRoll.passChance(2).toDouble() * best * 1.4 * p.aggression
                        }
                        "necrotic-gaze" -> if (t!!.side == m.side) continue else chance(g, m, a) * markerWorth(g, t) * maxOf(1, t.blood) * 1.2
                        "devour-the-guilty" -> if (t!!.side == m.side) continue else chance(g, m, a) * g.aiWorth(t) * 0.45 * p.aggression
                        "god-is-with-us" -> chance(g, m, a) * g.aiWorth(t!!) * 0.06
                        "arise-and-be-healed" -> chance(g, m, a) * ((if (t!!.status == Status.DOWN) g.aiWorth(t) * 0.3 else 0.0) + markerWorth(g, t) * minOf(2, maxOf(1, t.markers)))
                        "away-serpents" -> chance(g, m, a) * g.aiWorth(t!!) * 0.45 * p.aggression
                        "treat" -> chance(g, m, a) *
                            (if (a.cmd == "stand") g.aiWorth(t!!) * 0.3 else markerWorth(g, t!!))
                        "laying-on-of-hands" -> chance(g, m, a) * markerWorth(g, t!!) * minOf(t.blood.toDouble(), 1.2)
                        // SIM-19: Gift of the Sacrament also takes Infection Markers (Procession p.20)
                        "gift-of-the-sacrament" -> chance(g, m, a) * markerWorth(g, t!!) * minOf(t.markers.toDouble(), 1.2)
                        "day-of-his-wrath" -> chance(g, m, a) * injuryValue(g, t!!, 0, 0, false, tc.engine.rules.Resolver.hasTough(g.data, t.def.key)) * p.aggression
                        "purifying-rite" -> if (t!!.blessing >= 2 || ("ELITE" in m.def.keywords && "ELITE" !in t.def.keywords)) continue else 0.5
                        "loudspeakers" -> chance(g, m, a) * g.loudspeakerTargets(m).sumOf { (f, e) -> if (g.apart(f, e) <= 4.0) g.aiWorth(f) * 0.15 else g.aiWorth(f) * 0.03 } * p.aggression
                        "enforced-orthodoxy" -> chance(g, m, a) * g.orthodoxyTargets(m).sumOf { g.aiWorth(it) * 0.3 }
                        "cloud-of-gas" -> {
                            val w = censerCloud(g.data.weaponsOf(m.def).first { it.id == "gas-censer" })
                            val gain = g.cloudVictims(m).sumOf { v -> if (v.side == m.side) -attackValue(g, m, w, v) * 1.2 else attackValue(g, m, w, v) }
                            if (gain <= 0.0) continue
                            gain * p.aggression
                        }
                        SUCKED_DRY -> SuccessRoll.passChance(g.cache.get(g.attackContext(m, SUCKED_DRY_ATTACK, t!!)).first.spec.hitNet).toDouble() * markerWorth(g, t) * p.aggression
                        "grind-to-dust" -> attackValue(g, m, GRIND_TO_DUST, t!!) * p.aggression
                        "river-of-woe" -> chance(g, m, a) * injuryValue(g, t!!, 0, 0, false, tc.engine.rules.Resolver.hasTough(g.data, t.def.key)) * p.aggression
                        "fire-and-brimstone" -> { val v = g.burned(m, t!!).sumOf { b -> (if (b.side == m.side) -1.3 else 1.0) * injuryValue(g, b, 0, -minOf(3, tc.engine.rules.Resolver.armourOf(g.data, b.def.key)), false, tc.engine.rules.Resolver.hasTough(g.data, b.def.key)) }; if (v <= 0.0) continue else chance(g, m, a) * v * p.aggression }
                        "sympathetic-exchange" -> if (t!!.side == m.side) continue else chance(g, m, a) * (markerWorth(g, t) + markerWorth(g, m))
                        "ruinous-gospel" -> chance(g, m, a) * attackValue(g, t!!, g.data.weaponOf(t.def, a.cmd), t) * p.aggression
                        "overwhelming-gaze" -> chance(g, m, a) * g.aiWorth(t!!) * 0.04
                        "corrupt-the-earth" -> continue
                        "divine-protection" -> chance(g, m, a) * g.aiWorth(m) * ((if (m.blood > 0) 0.05 else 0.0) + (if (g.enemiesOf(m).any { it.onTable && g.within(it, m, 12) }) 0.06 else 0.0))
                        "hide", "fade" -> if (m.hidden) continue else chance(g, m, a) * g.aiWorth(m) * 0.1 * p.aggression
                        // the best cell within an average D6 (3"): worth it for a ledge, Dangerous ground or a free strike, a little to bring a fighter up
                        "puppet-master" -> {
                            val best = g.puppetLines(t!!, 3).keys.maxOfOrNull { g.puppetWorth(m, t, it) } ?: continue
                            if (best <= 0.0) continue
                            chance(g, m, a) * g.aiWorth(t) * 0.04 * best * p.aggression
                        }
                        "price-of-greed" -> {
                            val mods = minOf(3, tc.engine.rules.Resolver.armourOf(g.data, t!!.def.key)).coerceAtLeast(0)
                            chance(g, m, a) * injuryValue(g, t, mods, -mods, false, tc.engine.rules.Resolver.hasTough(g.data, t.def.key)) * p.aggression
                        }
                        "hegemons-will" -> {
                            val parts = a.cmd.split(':'); val f = t!!
                            when (parts[0]) {
                                "fight", "shoot" -> { val w = g.data.weapon(parts[2]); attackValue(g, f, w, g.model(parts[1].toInt())) * g.autoCount(w) * p.aggression * 0.9 }
                                "charge" -> bestMelee(g, f, g.model(parts[1].toInt()), charged = true) * 0.3 * p.aggression
                                else -> if (g.engaged(f)) continue else 0.3   // RULES-32: a step round the enemy it fights is not worth an Infection Marker
                            }
                        }
                        // Voice of God: worth a little when a friend near the enemy can go before the enemy does
                        "voice-of-god" -> if (t!!.side != m.side || g.act.taken == 0 || g.enemiesOf(t).none { g.within(t, it, 12) }) continue else chance(g, m, a) * 0.8
                        // out of reach of an enemy that could finish the friend off: worth less than standing it up
                        "drag" -> { val gain = g.dragCells(m, t!!).maxOfOrNull { g.dragGain(t, it) } ?: continue; if (gain < 1.0) continue else g.aiWorth(t) * 0.05 * minOf(gain, 4.0) }
                        "othismos" -> {
                            // over a ledge, or against terrain close behind the enemy (the same walk as the action itself, SIM-39)
                            val v = if (g.othismosEnd(m, t!!) in setOf(OthismosEnd.FALL, OthismosEnd.CRUSHED)) g.aiWorth(t) * 0.1 else 0.0
                            if (v == 0.0) continue else v * p.aggression
                        }
                        "reposition" -> {
                            // SIM-25: only for a gun with nothing to shoot where it stands, and one of its crew to fire it after the push
                            val b = g.batteries[a.cmd.toInt()]
                            if (g.batteryTargets(b).isNotEmpty()) continue
                            val by = g.bestReposition(b, g.repositionSteps(m, b)); val to = Pt(b.centre.x + by.x * Geometry.UNIT, b.centre.y + by.y * Geometry.UNIT)
                            val crew = g.batteryCrew(m.side).filter { it.id != m.id && it.def.ranged != null && it.alive }.minByOrNull { g.gapToBattery(it, b) } ?: m.takeIf { it.def.ranged != null } ?: continue
                            val v = gunValue(g, crew, b, to)
                            if (v <= 0.0) continue else v * 0.45 * p.aggression
                        }
                        "detonate-charges" -> {
                            val v = g.chargeVictims(g.hiddenCharges[a.cmd.toInt()].cells).sumOf { (if (it.side == m.side) -1.3 else 1.0) * (g.aiWorth(it) * 0.15 + markerWorth(g, it)) }
                            if (v < 3.0) continue else v * p.aggression
                        }
                        HORN_OF_JOSHUA -> {
                            val piece = g.hornPieces(m)[a.cmdCell()] ?: continue
                            val v = g.chargeVictims(piece).sumOf { o ->
                                val fall = g.standHeight(o.pos, o) >= 3 && !g.levitates(o)
                                (if (o.side == m.side) -1.3 else 1.0) * (g.aiWorth(o) * (if (fall) 0.3 else 0.15) + markerWorth(g, o))
                            }
                            if (v < 3.0) continue else chance(g, m, a) * v * p.aggression
                        }
                        WRIT -> {
                            val gain = g.detonateVictims(t!!).sumOf { (v, n) -> val w = MARTYRDOM_BLAST[n]; if (v.side == m.side) -attackValue(g, t, w, v) * 1.2 else attackValue(g, t, w, v) }
                            val own = if (!t.alive) 0.0 else g.aiWorth(t) * 0.9 * (if (t.side == m.side) 1 else -1)
                            if (gain - own <= 0.0) continue else chance(g, m, a) * (gain - own) * p.aggression
                        }
                        "burst" -> {
                            val gain = g.detonateVictims(m).sumOf { (v, _) -> if (v.side == m.side) -attackValue(g, m, g.gutBurst(m), v) * 1.2 else attackValue(g, m, g.gutBurst(m), v) + markerWorth(g, v) } - g.aiWorth(m) * 0.9
                            if (gain <= 0.0) continue
                            gain * p.aggression
                        }
                        "detonate-infernal" -> {
                            val w = g.data.weapon("infernal-bomb"); val at = g.infernalMarks.firstOrNull { it.owner == m.id }?.pos ?: continue
                            val gain = g.blastHits(at, 3, m).sumOf { (v, _) -> attackValue(g, m, w, v, blastAt = Pt.centreOf(at)) * (if (v.side == m.side) -1.2 else 1.0) }
                            if (gain <= 0.0) continue
                            gain * p.aggression
                        }
                        "trigger-mine" -> {
                            val gain = g.detonateVictims(m).sumOf { (v, n) -> val w = MARTYRDOM_BLAST[n]; if (v.side == m.side) -attackValue(g, m, w, v) * 1.2 else attackValue(g, m, w, v) }
                            val own = g.aiWorth(m) * 0.9
                            if (gain - own <= 0.0) continue
                            (gain - own) * p.aggression
                        }
                        "detonate" -> {
                            // worth it when the blast is expected to cost the enemy more than the friends caught and the Prisoner itself
                            val gain = g.detonateVictims(m).sumOf { (v, n) -> val w = MARTYRDOM_BLAST[n]; if (v.side == m.side) -attackValue(g, m, w, v) * 1.2 else attackValue(g, m, w, v) }
                            val own = g.aiWorth(m) * (if ("minenhelm" in m.def.gear) 1.0 else 0.9)
                            if (gain - own <= 0.0) continue
                            (gain - own) * p.aggression
                        }
                        "school-of-medicine" -> chance(g, m, a) * (if (a.cmd == "stand") g.aiWorth(t!!) * 0.3 else markerWorth(g, t!!) * (if (t.infection > 0) 1.5 else minOf(2, t.blood).toDouble()))
                        "ilm-al-mizan" -> chance(g, m, a) * ((if (t!!.status == Status.DOWN) g.aiWorth(t) * 0.3 else 0.0) + markerWorth(g, t) * minOf(2, maxOf(1, t.markers)))
                        // SIM-45: Fortify and Set Mine; the Wind Amulet is weighed below, against what the model can do without it
                        "fortify" -> { val v = if (legal.any { it is Action.Move } && !g.engaged(m)) 0.0 else fortifySaves(g, m); if (v < 0.5) continue else chance(g, m, a) * v }
                        "set-mine" -> { val v = mineWorth(g, m); if (v < 0.5) continue else chance(g, m, a) * v }
                        else -> continue
                    }
                }
                is Action.Shoot -> if (a.at != null) {
                    // A shot at a point: every model the blast would catch, each with the chance the shot hits times its own Injury Roll.
                    val w = g.data.weaponOf(m.def, a.weaponId)
                    val area = g.pointArea(m, w, a.at)
                    if (area.affected.any { it.model.side == m.side }) continue
                    g.areaOdds(m, w, area).sumOf { r -> value(g, r.model, r.pWound, r.pDown, r.pOut, r.tough) } * p.aggression
                } else {
                    val t = g.model(a.targetId)
                    val oc = a.mode == "overcharge" || a.mode == "fullauto"   // both end the Activation (Full Auto by RELOAD, and it is RISKY)
                    val w = g.data.weaponOf(m.def, a.weaponId).let { if (a.mode == "overcharge") overcharged(it) else if (a.mode == "fullauto") fullAuto(it) else it }
                    val r = g.blastRadius(w)
                    if (w.id == "flame-cannon") {
                        // Greek Fire: weigh everything the stream touches; friends in the flames count against it.
                        val hit = g.greekFireVictims(m, t)
                        val gain = hit.sumOf { v -> if (v.side == m.side) -attackValue(g, m, w, v) * 1.5 else attackValue(g, m, w, v) }
                        if (gain <= 0.0) continue
                        gain * p.aggression
                    } else {
                    // A blast that would catch the shooter or its friends is not worth it; one that catches several enemies is. Who it catches comes from
                    // the resolver's own blast list (GameState.weaponArea): Line of Sight to the target, and friends within 1" of an enemy hit.
                    val area = if (r > 0) g.weaponArea(m, w, t) else null
                    if (area != null && area.affected.any { it.model.side == m.side }) continue
                    val extra = if (area != null) area.affected.count { it.model.side != m.side && it.role != AreaRole.TARGET } * 0.5 else 0.0
                    val friendly = g.meleeRisk(m, w, t).isNotEmpty()
                    // Excruciate (Fiendbound Gatling Gun): two attacks, then the Activation ends. Taken whenever it is allowed, unless the model is locked in melee
                    // (it could not retreat after reloading) and a single attack has little chance to put the target Down.
                    val ex = a.mode == "excruciate"
                    if (ex && g.enemiesOf(m).any { g.near(it, m) } && g.cache.get(g.attackContext(m, w, t)).second.pDownOrWorse.toDouble() < 0.25) continue
                    attackValue(g, m, w, t) * (1 + extra) * (if (ex) 2 else g.autoCount(w)) * p.aggression * (if (friendly) 0.4 else 1.0) + (if (w.id == LOCUST_SPITTER) swarmWorth(g, m, w, t) * p.aggression else 0.0) - (if (a.mode == "overcharge") markerWorth(g, m) + 2.0 else if (oc) 2.0 else 0.0) +
                        (if (m.acedia) sureGain(g, m, w, t) * p.aggression else 0.0)
                    }
                }
                is Action.Fight -> if (g.model(a.targetId).side == m.side) continue else attackValue(g, m, g.data.weaponOf(m.def, a.weaponId), g.model(a.targetId)) * p.aggression +
                    (if (m.acedia) sureGain(g, m, g.data.weaponOf(m.def, a.weaponId), g.model(a.targetId)) * p.aggression else 0.0)
                is Action.Charge -> {
                    val t = g.model(a.targetId)
                    val plan = g.chargePlan(m, t, a.dive, rough = a.rough) ?: continue   // RULES-39: one that always falls short is not worth it
                    val past = pastMines(g, m, t, plan)
                    if (past == 0.0) continue   // it would halt to defuse a mine out of reach of its target
                    val reach = chargeReach(g, m, t, plan, past)
                    val retaliation = g.meleeWeapons(t).maxOfOrNull { valueVs(g, t, it, m, t.pos, plan.cells.last()) } ?: 0.0
                    val risk = mineCost(g, m, plan.cells)
                    if (!a.dive) {
                        val fight = bestMelee(g, m, t, charged = true)
                        val split = if (a.second >= 0) bestMelee(g, m, g.model(a.second), charged = true) else 0.0     // Temporal Assassin: a second strike
                        val clear = reach * (fight + split) * p.aggression * 0.9 - p.caution * retaliation * 0.5 * reach - risk
                        // MOVE-28: over obstacles the same, if every roll of the route is passed, less what failing one costs
                        if (!a.rough) clear else clear * g.roughChance(m, plan) * pastFalls(g, m, plan) - hazardCost(g, m, g.planHazards(m, plan))
                    } else {
                        // Diving Charge: a Risky roll. Success gives +1 die on the next melee attack; failure means
                        // Down plus a Falling Injury Roll and no attack.
                        val pOk = SuccessRoll.passChance(0).toDouble()
                        val before = plan.cells.getOrNull(plan.cells.size - 2) ?: m.pos
                        val fell = g.drop(before, plan.cells.last(), m)
                        val fight = bestMelee(g, m, t, charged = true, dive = true)
                        val fallCost = selfInjuryValue(g, m, maxOf(1, fell / 3))
                        reach * (pOk * fight * p.aggression * 0.9 - (1 - pOk) * fallCost) - p.caution * retaliation * 0.5 * reach - risk
                    }
                }
                is Action.Move, is Action.Dash -> {
                    val to = if (a is Action.Move) a.to else (a as Action.Dash).to
                    var s = moveScores.getOrPut(to) { moveScore(to, plans[to] ?: g.movePlanH(m, to, budget = g.dashBudgetH(), dash = true)!!) }   // a Dash may jump where a Move does not
                    if (a is Action.Dash) {
                        // A Risky roll: success is worth the follow-up, failure forfeits the rest of the activation.
                        val pOk = if (m.acedia) 1.0 else SuccessRoll.passChance(dashNet).toDouble()
                        // A Dash can also set up a Charge from an enemy that is out of charge range right now. Success lands
                        // that Charge this turn (worth much more than a charge that is merely possible next turn) on top of
                        // the ground gained; a failure scores nothing because it ends the activation.
                        s = pOk * (s + (chargeSetups[a.to] ?: 0.0) * 2.5) * 0.85
                    }
                    s
                }
            }
            if (inPit && (a !is Action.Cast || a.spell !in SAMPLE_ACTIONS)) s -= markerWorth(g, m)   // every ACTION beside a pit is a Blood Marker (Rulebook p.91)
            val noisy = s - (if (a is Action.Cast && a.cost > 0) bloodPrice(g, m, a.cost) else 0.0) + rng.nextInt(1000) / 1_000_000.0
            if (a is Action.Dash && s < DASH_KEEP) continue   // SIM-51: its number is drawn all the same, so the dice of the rest of the game stay
            scored += a to noisy
        }
        // SIM-45: Fortify is for a model that means to stay (the cover ends when it moves away), so not while a Dash is worth taking
        if (scored.any { it.first is Action.Dash && it.second > 0.1 }) scored.removeAll { (a, _) -> a is Action.Cast && a.spell == "fortify" }
        legal.firstOrNull { it is Action.Cast && it.spell == "wind-amulet" }?.let { amulet ->
            val heavyShot = scored.maxByOrNull { it.second }?.first.let { it is Action.Shoot && g.isHeavy(m, g.data.weaponOf(m.def, it.weaponId)) }
            if (!heavyShot && windGain(g, m, legal, scored, plans, ::moveScore) >= (if (g.turn >= g.maxTurns - 1) WIND_LATE else WIND_KEEP)) return amulet
        }
        // SIM-31: a Risky option pays for what its failure throws away, so a sure ACTION that loses nothing by going first does go first.
        // A Dash that sets up a Charge needs the Move unspent, so it does not throw the Move away.
        val forCharge = { x: Action -> x is Action.Dash && (chargeSetups[x.to] ?: 0.0) > 0.0 }
        val sure = scored.filter { (a, s) -> s > 0.1 && isSure(g, m, a, moveHazards) }.sortedByDescending { it.second }
        val paying = sure.isNotEmpty() && !failureCostsNothing(g, m)
        for ((a, s) in scored) {
            if (s <= bestScore) continue                      // the forfeit only lowers a score
            val net = if (paying) s - FORFEIT_WEIGHT * failChance(g, m, a, moveHazards, dashNet).let { if (it <= 0.0) 0.0 else it * forfeit(g, m, a, sure, forCharge(a)) } else s
            if (net > bestScore) { bestScore = net; best = a }
        }
        // A spell that cannot fail leaves the Risky option open, so it goes first however much better that one scores; after a Move, a Shot or a Charge it may not be the same option.
        if (paying && failChance(g, m, best, moveHazards, dashNet) > 0.0) best = sure.firstOrNull { (s, _) -> s is Action.Cast && staysOpen(g, m, best, s, forCharge(best)) }?.first ?: best
        onDash?.let { tell -> if (best is Action.Dash) tell(scored.first { it.first === best }.second) }
        return if (best is Action.End) last ?: best else best
    }

    /**
     * SIM-45, Wind Amulet (Sultanate p.10; +3" Movement for the Activation, once per game, before any ACTION): how much better the best Charge or Move gets with it. A Move
     * counts only when the 3" bring what no Move reaches without them: contact with an objective its side does not control, or a shot.
     */
    private fun windGain(g: GameState, m: ModelState, legal: List<Action>, scored: List<Pair<Action, Double>>, plans: Map<Pos, GameState.Plan>, moveScore: (Pos, GameState.Plan) -> Double): Double {
        val without = maxOf(0.0, scored.filter { it.first is Action.Charge || it.first is Action.Move }.maxOfOrNull { it.second } ?: 0.0)
        val canMove = legal.any { it is Action.Move }
        val charges = legal.filterIsInstance<Action.Charge>().filter { !it.dive && !it.rough && it.second < 0 }
        fun takes(pos: Pos) = g.scenario.vpPerObjectiveEachTurn > 0 && g.scenario.objectives.any { g.board.objectiveSteps(it, pos) == 0 && g.objectiveController(it) != m.side }
        val taken = plans.keys.any { takes(it) }
        val shoots = g.rangedWeapons(m).any { !g.isHeavy(m, it) } && !(plans.keys + m.pos).any { shotFrom(g, m, it) > 0.0 }
        var best = 0.0
        var far = emptyMap<Pos, GameState.Plan>()
        m.windActive = true
        try {
            for (c in charges) {
                val t = g.model(c.targetId); val plan = g.chargePlan(m, t) ?: continue
                val reach = chargeReach(g, m, t, plan)
                val retaliation = g.meleeWeapons(t).maxOfOrNull { valueVs(g, t, it, m, t.pos, plan.cells.last()) } ?: 0.0
                best = maxOf(best, reach * bestMelee(g, m, t, charged = true) * p.aggression * 0.9 - p.caution * retaliation * 0.5 * reach - mineCost(g, m, plan.cells))
            }
            if (canMove) far = g.allMovePlans(m).filterKeys { it !in plans }
        } finally { m.windActive = false }
        for ((to, plan) in far) if ((!taken && takes(to)) || (shoots && shotFrom(g, m, to) > 0.0)) best = maxOf(best, moveScore(to, plan))
        return best - without
    }

    /** SIM-31: nothing is lost when a Risky roll fails: this is the last ACTION anyway (Slothful, Sloth p.39), or an Inspiring Relic or an unused Talisman keeps the Activation going. */
    private fun failureCostsNothing(g: GameState, m: ModelState): Boolean = ("slothful" in m.def.abilities && g.act.taken >= 1) ||
        g.data.gearOf(m.def).any { "INSPIRING RELIC" in it.tags } || g.talisman(m) != null

    private fun weaponTags(g: GameState, m: ModelState, id: String) = (g.data.weaponsOf(m.def).firstOrNull { it.id == id } ?: g.data.weapon(id)).tags

    /** SIM-31: the chance that [a]'s Risky roll fails and ends the Activation; 0 for an ACTION without one, and for one that ends the Activation when it works too. */
    internal fun failChance(g: GameState, m: ModelState, a: Action, moveHazards: Map<Pos, List<Pair<Pos, Pos>>>, dashNet: Int): Double = when (a) {
        is Action.Dash -> if (g.act.dashed) 0.0 else 1 - g.riskyChance(m, dashNet)
        is Action.Move -> {
            // MOVE-24: a step can take two rolls, the jump's or climb's and then the Dangerous ground's where it lands (p.25)
            val rolls = moveHazards[a.to].orEmpty().sumOf { (from, to) ->
                val across = if (cheb(from, to) > 1) g.climbsOver(from, to, m) || g.climbsAcross(from, to, m) || g.jumpsOver(from, to, m) else g.climbs(from, to, m)
                (if (across && !g.levitates(m)) 1 else 0) + (if (g.dangerousTo(to, m) && !g.dangerousTo(from, m)) 1 else 0)
            }
            1 - Math.pow(SuccessRoll.passChance(0).toDouble(), rolls.toDouble())
        }
        is Action.Charge -> if (a.dive) 1 - g.riskyChance(m) else if (a.rough) g.chargePlan(m, g.model(a.targetId), rough = true)?.let { 1 - g.roughChance(m, it) } ?: 0.0 else 0.0
        is Action.Cast -> g.actionRoll(m, a)?.let { if (it.risky) 1 - g.actionChance(m, it) else 0.0 } ?: 0.0
        is Action.Shoot -> if (a.mode.isEmpty() && a.at == null && weaponTags(g, m, a.weaponId).let { "RISKY" in it && "RELOAD" !in it })
            1 - g.cache.get(g.attackContext(m, g.data.weaponOf(m.def, a.weaponId), g.model(a.targetId))).second.pHit.toDouble() else 0.0
        is Action.Fight -> if ("RISKY" in weaponTags(g, m, a.weaponId)) 1 - g.cache.get(g.attackContext(m, g.data.weaponOf(m.def, a.weaponId), g.model(a.targetId))).second.pHit.toDouble() else 0.0
        else -> 0.0
    }

    /** SIM-31: an ACTION that neither rolls a Risky Success Roll nor ends the Activation. */
    private fun isSure(g: GameState, m: ModelState, a: Action, moveHazards: Map<Pos, List<Pair<Pos, Pos>>>): Boolean = when (a) {
        is Action.Move -> moveHazards[a.to].isNullOrEmpty()
        is Action.Charge -> !a.dive && !a.rough
        is Action.Cast -> a.spell !in ENDS_ACTIVATION && g.actionRoll(m, a)?.risky != true
        is Action.Shoot -> a.mode.isEmpty() && weaponTags(g, m, a.weaponId).none { it == "RISKY" || it == "RELOAD" }
        is Action.Fight -> "RISKY" !in weaponTags(g, m, a.weaponId)
        else -> false
    }

    /** SIM-31: the best sure score a failed [risky] would throw away: of the ACTIONS in [sure] (best first) that could still be taken after it succeeds. */
    private fun forfeit(g: GameState, m: ModelState, risky: Action, sure: List<Pair<Action, Double>>, forCharge: Boolean): Double = sure.firstOrNull { (s, _) -> staysOpen(g, m, risky, s, forCharge) }?.second ?: 0.0

    /** SIM-31: [s] could still be taken after [risky] succeeds, so only a failure loses it. After a Dash [forCharge] the model Charges instead of Moving. */
    private fun staysOpen(g: GameState, m: ModelState, risky: Action, s: Action, forCharge: Boolean): Boolean {
        fun heavy(x: Action.Shoot) = g.isHeavy(m, g.data.weaponOf(m.def, x.weaponId))
        return when (risky) {
            is Action.Dash -> (s is Action.Move && !forCharge) || s is Action.Charge || s is Action.Cast || (s is Action.Shoot && !heavy(s))
            is Action.Move -> s is Action.Cast || (s is Action.Shoot && !heavy(s))
            is Action.Cast -> s !is Action.Cast || s.spell != risky.spell
            is Action.Shoot -> s is Action.Cast || (s is Action.Move && !heavy(risky)) || (s is Action.Charge && g.isAssault(g.data.weaponOf(m.def, risky.weaponId)))
            else -> s is Action.Cast
        }
    }
}

/**
 * SCENARIOS-7 P5: the weight of a platform's better shot in a shooter's Move; see [HeuristicAi]. Chosen from 720 games a weight against an AI without it
 * (five tables, 2026-12-22): 0.6 won 346 to 327 with 38% of shooters up against 28%; 0.3 won 350 to 323 with 34%; 1.5 won no more and climbed more.
 */
internal const val HEIGHT_PULL = 0.6
/** SIM-44: an eighth of the shot (a quarter, for every model, cost the Black Grail lists too many games: SIM-24). */
internal const val GUN_PULL = 0.125

/**
 * Pull toward objective pieces the side does not already hold: worth more the more turns are left to score it.
 * Standing on a piece the side already holds keeps a smaller value so holders do not wander off. Shared by the AI's moves and its INFILTRATOR
 * placement (SIM-17).
 */
internal fun aiObjectiveValue(g: GameState, m: ModelState, pos: Pos, goals: List<Goal> = g.goals(m)): Double {
    var best = 0.0
    // SCENARIOS-22: each scenario lists its own goals ([goals])
    for (goal in goals) {
        val d = goal.steps(pos)
        best = maxOf(best, if (d == 0) goal.on else goal.on * (1.0 - d / 26.0).coerceAtLeast(0.0) * 0.5, if (d <= 1) goal.near else 0.0)
    }
    return best
}

/** MOVE-12: where a spell move lands: its cell, or for one cast without a cell (the human seat's) the first legal cell, which its default choice takes. */
private fun spellMoveTo(g: GameState, m: ModelState, a: Action.Cast): Pos? =
    if (a.cmd.isEmpty()) g.spellMoveCells(m, a).firstOrNull() else a.cmdCell()
