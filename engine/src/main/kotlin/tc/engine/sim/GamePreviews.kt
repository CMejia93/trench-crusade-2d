package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.dice.AttackOdds
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import tc.engine.sim.GameState.Mine
import tc.engine.sim.GameState.Plan

// GameState, part: odds and explanations for the UI (route and charge tests, ACTION Success Rolls, attack and blast areas, the "How is this calculated?" explanations). Read-only previews. See docs/agent-reference.md, "sim/ file layout".

private fun GameState.holyWater(m: ModelState) = data.gearOf(m.def).any { "HOLY WATER" in it.tags }
/** The Risky Success Rolls a Move or Dash along `plan` will need, as (name, chance). Falls are injury rolls, not tests, so they are not listed. */
fun GameState.routeTests(m: ModelState, plan: Plan, dash: Boolean, heart: Boolean = false): List<Pair<String, Double>> {
    val out = ArrayList<Pair<String, Double>>()
    // Black Heart (cast ahead): its +1 DICE goes to the first Success Roll of the route, the one that is taken first
    var extra = if (heart && blackHeartSin(m) > 0) 1 else 0
    fun add(label: String, dice: Int = 0) { out += label to riskyChance(m, dice + extra); extra = 0 }
    if (dash && !act.dashed) add("RISKY DASH", dashDice(m) + agile(m) + lopingDash(m))
    if (isFlying(m)) { if (planHazards(m, plan).isNotEmpty()) add("RISKY WIRE"); return out }
    var from = m.pos; var danger = dangerousTo(from, m)
    val defused = HashSet<Mine>()
    for (c in plan.cells) {
        if (climbs(from, c) && !levitates(m)) add("RISKY CLIMB", if (data.weaponsOf(m.def).any { it.id == "boarding-axe" }) 1 else 0)
        if (dangerousTo(c, m) && !danger) add("RISKY WIRE")
        if (dangerousTo(c, m)) danger = true
        // Defuse Mine (Prussia p.29): a Combat Engineer moving into contact with a mine that is not its own halts and takes a Risky Success Roll (as `checkMines` does).
        if ("defuse-mine" in m.def.abilities) for (mine in mines) if (mine !in defused && mine.setter != m.id && mine.cells.any { cheb(it, c) <= 1 }) { defused += mine; add("DEFUSE MINE") }
        from = c
    }
    return out
}

/** Tests a Charge asks for besides the Charge Bonus: Charge of Hatred against a farther target, and the Diving Charge landing. */
fun GameState.chargeTests(m: ModelState, t: ModelState, dive: Boolean): List<Pair<String, Double>> {
    val out = ArrayList<Pair<String, Double>>()
    if ("charge-of-hatred" in m.def.abilities) {
        val closest = enemiesOf(m).filter { sees(m, it) }.minOfOrNull { apart(m, it) }
        if (closest != null && apart(m, t) > closest) out += "CHARGE OF HATRED" to riskyChance(m)
    }
    if (dive) out += "DIVING CHARGE" to riskyChance(m)
    return out
}

/**
 * The Success Roll a special ACTION or spell asks for: its printed dice, whether it is Risky, and what success and failure do; null if it needs no roll.
 * `vs` is the model rolled against when the ACTION rolls once per model (Living Battering Ram). `doSpecial` and `doCast` roll exactly these dice.
 */
fun GameState.actionRoll(m: ModelState, a: Action.Cast, vs: ModelState? = null): ActionRoll? {
    val t = vs ?: a.targetId.takeIf { it >= 0 }?.let { model(it) }
    val tn = t?.def?.name ?: "the model"
    val self = t?.id == m.id
    fun r(title: String, risky: Boolean, pass: String, fail: String, src: String, vararg parts: Pair<String, Int>) =
        ActionRoll(title, parts.filter { it.second != 0 }, risky, pass, fail, src)
    val ends = "nothing happens and the Activation ends"
    return when (a.spell) {
        "aim" -> r("Aim ACTION", true, "+2 DICE to this model's Ranged Attacks for the rest of the Activation", ends, "New Antioch p.10", "Aim ACTION" to 2)
        "god-is-with-us" -> r("God is With Us! ACTION", true, "1 Blessing Marker next to ${if (self) "this model" else tn}", ends, "New Antioch (Trench Cleric), Prussia (Feldkaplan)")
        "treat" -> r("Treat ACTION", true, if (a.cmd == "stand") "$tn stands up" else "1 Blood Marker removed from ${if (self) "this model" else tn}", ends, "Rulebook p.41 (Medi-kit)",
            "Expert Medic" to (if ("expert-medic" in m.def.abilities) 2 else 0), "Holy Water of Lalibela" to (if (holyWater(m)) 1 else 0))
        "arise-and-be-healed" -> r("Arise and be Healed! ACTION", true, "${if (self) "this model" else tn} stands up and loses up to D3 Blood and/or Infection Markers", ends, "New Antioch (Papal States, Éire, Abyssinia)",
            "Holy Water of Lalibela" to (if (holyWater(m)) 1 else 0))
        "away-serpents" -> r("Away Serpents! ACTION", true, "$tn is taken Down", ends, "New Antioch (Éire Rangers)",
            "Target on a 40mm base or larger" to (if ((t?.def?.baseMm ?: 0) >= 40) -1 else 0))
        "hide", "fade" -> r(if (a.spell == "hide") "Hide ACTION" else "Fade ACTION", true, "enemies cannot choose this model as the target of a Ranged Attack or Charge until it moves, charges, retreats or shoots, or an enemy moves within 1.5\"", ends,
            if (a.spell == "hide") "Heretic Legions p.9 (Death Commando)" else "Heretic Naval Raiders p.23 (Abyssal Commando)", (if (a.spell == "hide") "Hide ACTION" else "Fade ACTION") to 1)
        "voice-of-god" -> r("Voice of God ACTION", true, "this Activation ends and $tn is Activated next", ends, "Mercenaries p.10")
        "combat-deployment" -> r("Combat Deployment ACTION", true, "the Anqa Guard is set up within 1\"", ends, "Sultanate p.20 (Anqa Guard)", "Combat Deployment ACTION" to 2)
        "puppet-master" -> r("Puppet Master ACTION", true, "you may move $tn up to D6\" in a straight line (enemies it leaves make free strikes)", ends, "Heretic Legions p.8, Heretic Naval Raiders p.22")
        "price-of-greed" -> r("Price of Greed ACTION", true, "an Injury Roll for $tn (+1 INJURY DICE on a Critical Success, and +1 per -1 INJURY MODIFIER it has)", ends, "Heretic Legions (Knights of Avarice)")
        "fortify" -> r("Fortify ACTION", true, "this model has COVER until it moves", ends, "Sultanate p.14, Prussia p.29")
        "set-mine" -> r("Set Mine ACTION", false, "the terrain piece gains MINED", "nothing happens", "Sultanate p.14, Prussia p.30", "Set Mine ACTION" to 2)
        "speak-a-blessing" -> r("Speak a Blessing ACTION", false, "1 Blessing Marker next to $tn", "nothing happens", "Rulebook p.65 (Book of Battle Prayers)")
        "devour-the-guilty" ->
            if (t != null && t.side != m.side) r("Devour the Guilty ACTION", true, "$tn is devoured", ends, "Mercenaries p.14")
            else r("Devour the Guilty ACTION", false, "$tn is devoured", "nothing happens", "Mercenaries p.14", "Devouring a friendly model" to 1)
        "day-of-his-wrath" -> r("Day of His Wrath ACTION", true, "an IGNORE ARMOUR Injury Roll for $tn (+1 INJURY DICE on a Critical Success)", ends, "Trench Pilgrims (Cavalcade)")
        "loudspeakers" -> r("Loudspeakers ACTION", true, "friends within 8\" make a forced move of up to 3\" toward the nearest enemy they see", ends, "Trench Pilgrims (War Prophet)", "Loudspeakers" to 2)
        "ammunition-sacrament" -> r("Ammunition Sacrament ACTION", true, "${SACRAMENTS[a.cmd]} for $tn until the end of its next Activation", ends, "Mercenaries")
        "gift-of-the-sacrament" -> r("Gift of the Sacrament ACTION", false, "1 ${if ((t?.infection ?: 0) > 0) "Infection" else "Blood"} Marker removed from ${if (self) "this model" else tn} (3 on a Critical Success)", "nothing happens", "Procession")
        "laying-on-of-hands" -> r("Laying on of Hands ACTION", false, "1 Blood Marker removed from ${if (self) "this model" else tn} (3 on a Critical Success)", "nothing happens", "Trench Pilgrims (War Prophet)")
        "enforced-orthodoxy" -> r("Enforced Orthodoxy ACTION", true, "every friendly Down model within 8\" stands up", ends, "Trench Pilgrims (Castigator)", "Enforced Orthodoxy" to 1)
        "school-of-medicine" -> r("School of Medicine ACTION", false, if (a.cmd == "stand") "$tn stands up" else "${if ((t?.infection ?: 0) > 0) "1 Infection Marker" else "2 Blood Markers"} removed from ${if (self) "this model" else tn}", "nothing happens", "Sultanate p.22",
            "School of Medicine" to 1)
        "elemental-change" -> r("Elemental Change ACTION", true, "the weapons' element becomes ${a.cmd}", ends, "Sultanate p.12")
        "ilm-al-mizan" -> r("'Ilm al-Mizan ACTION", true, "$tn stands up and loses up to D3 Blood and/or Infection Markers", ends, "Sultanate p.8")
        "torture" -> r("Torture ACTION (Melee Attack)", false, "$tn is taken Down (no Injury Roll) and this model gains 1 Sin Marker", "nothing happens", "Court p.9",
            "Melee stat" to (m.def.melee ?: 0), "Mutual Satisfaction" to (if ("mutual-satisfaction" in m.def.abilities) 2 else 0))
        "battering-ram" -> if (t == null) null else r("Living Battering Ram against $tn", false, "$tn is taken Down", "$tn stays standing", "Sultanate p.16",
            "Target on a 40mm base or larger" to (if (t.def.baseMm >= 40) -1 else 0))
        "necrotic-gaze" -> if (t == null) null else r("Necrotic Gaze (Ranged Attack, 24\")", false, "no Injury Roll: $tn's Blood Markers are doubled (1 if it has none)", "nothing happens", "Mercenaries p.13",
            "Ranged stat" to (m.def.ranged ?: 0), *gazeParts(m, t).toTypedArray())
        else -> null
    }
}

/** Chance that [actionRoll] succeeds, before any choice (Blood Markers the opponent spends, Blessing Markers or Black Heart you spend). */
fun GameState.actionChance(m: ModelState, r: ActionRoll): Double {
    val net = r.net + fixedTestParts(m).sumOf { it.second }
    return if (r.risky) riskyChance(m, net) else SuccessRoll.passChance(net).toDouble()
}

/**
 * Rules of `m` that need or change a Success Roll but are not simulated (their rule text says so): the panel shows "not simulated" for them instead of numbers.
 * Today: the Observer's Voice of God ACTION and Eye of God re-rolls (Mercenaries).
 */
fun GameState.notSimulatedRolls(m: ModelState): List<Pair<String, String>> = m.def.abilities.mapNotNull { id ->
    val text = tc.engine.data.RuleInfo.text(id) ?: return@mapNotNull null
    val book = tc.engine.data.RuleInfo.bookText(id).orEmpty()
    if ("Not simulated" in book && "Success Roll" in book) (tc.engine.data.RuleInfo.name(id) ?: data.rules[id]?.name ?: id) to text else null
}

/** The success test a special ACTION asks for, as (name, chance), or null if it needs none. */
fun GameState.specialTest(m: ModelState, a: Action.Cast): Pair<String, Double>? = actionRoll(m, a)?.let { it.title to actionChance(m, it) }

/** How the chance of an ACTION's Success Roll comes about, for the calculations panel. */
fun GameState.explainAction(m: ModelState, a: Action.Cast, r: ActionRoll): tc.engine.rules.Explanation {
    val lines = ArrayList<tc.engine.rules.ExplainLine>()
    r.parts.forEach { (l, n) -> lines += diceLine(l, n, m.def.name) }
    fixedTestParts(m).forEach { (l, n) -> lines += diceLine(l, n, m.def.name) }
    val net = (r.parts + fixedTestParts(m)).sumOf { it.second }
    fun info(s: String) = tc.engine.rules.ExplainLine(s, m.def.name, null, tc.engine.rules.Kind.INFO)
    if (m.markers > 0) lines += info("Your opponent may spend this model's ${m.markers} Blood/Infection Marker(s) for -1 DICE each (not counted in the chance)")
    if (m.blessing > 0) lines += info("You may spend Blessing Markers for +1 DICE each (not counted in the chance)")
    if (m.id == active?.id && blackHeartSin(m) > 0) lines += info("Black Heart: you may pay 1 Sin Marker for +1 DICE (not counted in the chance)")
    val lanx = !r.risky && lanxRisky(m)
    val kind = when { r.risky -> "a Risky Success Roll"; lanx -> "a Success Roll made Risky by Irresistible Delights (Lanx Ciborum Exquisitorum, Court p.35)"; else -> "a Success Roll" }
    val fail = if (lanx) "nothing happens and the Activation ends" else r.onFail
    val what = "${r.title} (${r.source}) takes $kind. Success: ${r.onPass}. Failure: $fail."
    val auto = if (r.risky && m.acedia) "Charm of Acedia: the next Risky Success Roll is an automatic success" else null
    return tc.engine.rules.Explain.test(r.title, what, lines, net, actionChance(m, r), auto)
}

// ---------- who an attack or ACTION affects: the resolver reads these, and so does the preview ----------
/** Swinging Blow (Tenderiser Maul, Mercenaries p.14): one Melee Attack against each enemy within 1", the chosen target first. */
fun GameState.swingTargets(m: ModelState, t: ModelState): List<ModelState> = listOf(t) + enemiesOf(m).filter { it.id != t.id && near(m, it) }

/** Living Battering Ram (Sultanate p.16): the models the Brazen Bull rolls against, each enemy model within 1" (friends are never rolled against). */
fun GameState.ramTargets(m: ModelState): List<ModelState> = enemiesOf(m).filter { near(it, m) }

const val MASTERWORK_JEZZAIL = "masterwork-jezzail"

/** Masterwork Jezzail, Enhanced Bullets (Sultanate p.7): the enemy a Success Roll of `sum` carries the shot on to, the closest within (sum - 7)" of `t` with Line of Sight to it. */
fun GameState.enhancedBulletsVictim(a: ModelState, t: ModelState, sum: Int): ModelState? = if (sum <= 7) null else
    enemiesOf(a).filter { it.id != t.id && it.alive && within(it, t, sum - 7) && sees(t, it) }
        .minWithOrNull(compareBy<ModelState>({ apart(it, t) }, { it.id }))

/** Rulebook p.24 and p.38: a BLAST weapon that is not a Grenade can target a visible point on the battlefield as well as an enemy model. */
fun GameState.pointBlast(w: WeaponDef) = w.kind == tc.engine.data.WeaponKind.RANGED && blastRadius(w) > 0 && "GRENADE" !in w.tags && w.id != INFERNO_ATTACK

/**
 * Whether the active model `m` can shoot `w` at the point `at` now: the weapon targets points ([pointBlast]); shooting with it is legal now (some
 * Shoot with it is in [legalActions], so every rule that limits the ACTION applies); the point is within range and Line of Sight, not a wall, and
 * free (a model there is targeted as a model).
 */
fun GameState.canShootPoint(m: ModelState, w: WeaponDef, at: Pos): Boolean =
    m.id == active?.id && pointBlast(w) && at.x in 0 until board.width && at.y in 0 until board.height && board.at(at) != Terrain.WALL &&
        baseAt(Pt.centreOf(at)) == null && (w.range == null || toPoint(m, at) <= w.range + Geometry.EPS) && toPoint(m, at) > minRange(w) && seesPoint(m, at) &&
        legalActions().any { it is Action.Shoot && it.weaponId == w.id && it.mode == "" }

/**
 * The point shots worth weighing for the active model (the AI reads these next to [legalActions]): for each weapon that can target a point, the free
 * cells around enemies whose blast catches no friend, one per distinct set of models caught, the 3 that catch the most enemies.
 */
fun GameState.pointShots(): List<Action.Shoot> {
    val m = active ?: return emptyList()
    val legal = legalActions().filterIsInstance<Action.Shoot>()
    val out = ArrayList<Action.Shoot>()
    for (wid in legal.filter { it.mode == "" }.map { it.weaponId }.distinct()) {
        val w = data.weaponsOf(m.def).firstOrNull { it.id == wid } ?: data.weapon(wid)
        if (!pointBlast(w)) continue
        val r = blastRadius(w)
        val seen = HashSet<Set<Int>>()
        val cells = enemiesOf(m).flatMap { e -> (-r..r).flatMap { dx -> (-r..r).map { dy -> Pos(e.pos.x + dx, e.pos.y + dy) } } }.distinct()
            .filter { at -> at.x in 0 until board.width && at.y in 0 until board.height && board.at(at) != Terrain.WALL && baseAt(Pt.centreOf(at)) == null &&
                (w.range == null || toPoint(m, at) <= w.range + Geometry.EPS) && toPoint(m, at) > minRange(w) && seesPoint(m, at) }
        cells.mapNotNull { at ->
            val hit = blastHits(at, r, m).map { it.first }
            if (hit.isEmpty() || hit.any { it.side == m.side }) null else hit.map { it.id }.toSet().takeIf { seen.add(it) }?.let { at to it.size }
        }.sortedByDescending { it.second }.take(3).forEach { out += Action.Shoot(-1, wid, at = it.first) }
    }
    return out
}

/** The attack context of a shot at a point (Rulebook p.24): the shooter's own rules, range and height to the point; no Cover and no target's rules. */
fun GameState.pointContext(a: ModelState, w: WeaponDef, at: Pos): tc.engine.rules.AttackContext {
    val long = w.range != null && toPoint(a, at) * 2 > w.range
    val parts = buildList<Pair<String, Int>> {
        if (lustfulPenalty(a) != 0) add("Lustful (a Yoke Fiend and its friends outnumber the attacker's side nearby)" to -1)
        if (leechPenalty(a) != 0) add("Leeching Presence (a Desecrated Saint touches the same terrain piece)" to -1)
        if ("petty-noble" in a.def.abilities && a.sin >= 3) add("Petty Noble: 3 or more Sin Markers" to 1)
        if ("greedy" in a.def.abilities && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && within(it, a, 3) }) add("Greedy (a friendly model within 3\")" to -1)
        if (a.id == active?.id && act.aimed) add("Aim ACTION" to 2)
        if (standing(a.pos) + elevBonus(a) - standing(at) >= 3)
            if ("marksmanship-iron-wall" in a.def.abilities) add("Elevated position (3\" or more above the point), Marksmanship of the Iron Wall (+2 instead of +1)" to 2)
            else add("Elevated position (3\" or more above the point)" to 1)
    }
    return tc.engine.rules.AttackContext(
        attackerId = a.def.key, weaponId = w.id, defenderId = a.def.key, pointTarget = true,
        range = if (long) tc.engine.rules.RangeBand.LONG else tc.engine.rules.RangeBand.SHORT,
        targetActivated = true, targetLiving = false, hitAdjust = parts.sumOf { it.second }, hitParts = parts,
        critParts = if (proudStandard(a.side)) listOf("Proud Standard" to 1) else emptyList(),
        profile = w.takeIf { it.id !in data.weapons },
    )
}

/** Who a shot at the point `at` affects if it hits (the resolver's own [blastHits]); on a Bombard everyone is only taken Down (Sultanate p.9). */
fun GameState.pointArea(a: ModelState, w: WeaponDef, at: Pos): Area {
    val r = blastRadius(w)
    val bombard = w.id == "murad-bombard"
    val hits = blastHits(at, r, a)
    val cells = (-r..r).flatMap { dx -> (-r..r).map { dy -> Pos(at.x + dx, at.y + dy) } }
        .filter { it.x in 0 until board.width && it.y in 0 until board.height && pointSeesPoint(at, it) }.toSet()
    return Area("${w.name}: BLAST ${r}\" at a point", cells, hits.map { (v, role) -> Affected(v, if (bombard) AreaRole.DOWN_ONLY else role) }, center = at, radius = r, scatter = "SCATTER" in w.tags)
}

/** A BLAST attack aimed at `t` (Rulebook p.24): the target, then every model the blast reaches if it hits. On a Bombard the others are only taken Down (Sultanate p.9). */
fun GameState.blastArea(a: ModelState, w: WeaponDef, t: ModelState, radius: Int): Area {
    val bombard = w.id == "murad-bombard"
    val others = blastHits(t.pos, radius, a, target = t).filter { it.first.id != t.id }.map { (v, role) -> Affected(v, if (bombard) AreaRole.DOWN_ONLY else role) }
    val cells = HashSet<Pos>()
    for (dx in -radius..radius) for (dy in -radius..radius) {
        val c = Pos(t.pos.x + dx, t.pos.y + dy)
        if (board.inBounds(c) && pointSeesPoint(t.pos, c)) cells += c
    }
    return Area("BLAST $radius\"", cells, listOf(Affected(t, AreaRole.TARGET)) + others, t.pos, radius, "SCATTER" in w.tags)
}

/** The models a Shoot or Fight with `w` at `t` would affect when it reaches more than one model; null for a single-target attack. `cost`: Sin paid for a Burning Inferno. */
fun GameState.weaponArea(a: ModelState, w: WeaponDef, t: ModelState, cost: Int = 0): Area? = when {
    w.id == "flame-cannon" -> {
        val line = flameLine(a, t).toSet()
        Area("Greek Fire: a 12\" line", line, greekFireVictims(a, t).map { Affected(it, if (it.pos in line) AreaRole.LINE else AreaRole.NEAR_FRIEND) })
    }
    w.id == INFERNO_ATTACK -> if (cost > 0) blastArea(a, w, t, cost) else null
    blastRadius(w) > 0 -> blastArea(a, w, t, blastRadius(w))
    w.id == MASTERWORK_JEZZAIL -> (8..12).mapNotNull { enhancedBulletsVictim(a, t, it) }.distinctBy { it.id }.takeIf { it.isNotEmpty() }?.let { v ->
        Area("Enhanced Bullets: the closest enemy within (roll - 7)\" of the target", (v + t).map { it.pos }.toSet(), listOf(Affected(t, AreaRole.TARGET)) + v.map { Affected(it, AreaRole.PASS_THROUGH) })
    }
    // Lance of Asmoday, New Sensations (Lust p.27): on a Critical every enemy within 2" of the target is taken Down (as the resolver picks them)
    w.id == "lance-of-asmoday" -> models.filter { it.onTable && it.alive && it.side != a.side && it.id != t.id && within(it, t, 2) }.takeIf { it.isNotEmpty() }?.let { v ->
        Area("New Sensations: enemies within 2\" of the target, Down on a Critical", (v + t).map { it.pos }.toSet(), listOf(Affected(t, AreaRole.TARGET)) + v.map { Affected(it, AreaRole.ON_CRITICAL) })
    }
    w.id == "tenderiser-maul" -> swingTargets(a, t).let { v ->
        Area("Swinging Blow: each enemy within 1\"", v.map { it.pos }.toSet(), v.map { Affected(it, if (it.id == t.id) AreaRole.TARGET else AreaRole.EACH) })
    }
    else -> null
}

/** The models a spell or special ACTION would affect when it can reach more than one; null otherwise. */
fun GameState.castArea(m: ModelState, a: Action.Cast): Area? {
    val t = a.targetId.takeIf { it >= 0 }?.let { model(it) }
    return when (a.spell) {
        "burning-inferno" -> if (t == null) null else blastArea(m, data.weapon(INFERNO_ATTACK), t, a.cost)
        "battering-ram" -> ramTargets(m).let { v -> Area("Living Battering Ram: each enemy model within 1\"", v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.EACH) }) }
        "raining-blood" -> a.cmd.split(',').filter { it.isNotBlank() }.map { model(it.toInt()) }.let { v ->
            Area("Raining Blood: ${v.size} enemies within 18\"", v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.MARKERS) })
        }
        "rend-the-world" -> {
            val end = a.cmd.substringBefore(':').split(',').let { Pos(it[0].toInt(), it[1].toInt()) }
            Area("Rend the World: a line to ${end.x},${end.y}", board.line(m.pos, end).toSet(), lineTouches(m, end).map { Affected(it, AreaRole.LINE) })
        }
        // A Slavemaster command to shoot or fight: the Yoke Fiend's own weapon area from where the Fiend stands
        "slavemaster" -> castAttack(m, a)?.let { ca -> weaponArea(ca.attacker, ca.weapon, ca.target) }
        "greedy-hearts" -> greedyTakes(m).map { it.first }.distinctBy { it.id }.let { v ->
            Area("Greedy Hearts: models within 3\" above the Weregild Threshold", v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.MARKERS) })
        }
        else -> null
    }
}

/** The attack a spell or ACTION makes (Burning Inferno, Fool's Reward, Hellfire Spit, a Slavemaster command), or null. */
fun GameState.castAttack(m: ModelState, a: Action.Cast): CastAttack? {
    val t = a.targetId.takeIf { it >= 0 }?.let { model(it) } ?: return null
    return when (a.spell) {
        "burning-inferno" -> CastAttack(m, data.weapon(INFERNO_ATTACK), t, a.cost)
        "fools-reward" -> CastAttack(m, data.weapon("fools-reward-attack"), t, 0)
        "hellfire-spit" -> CastAttack(m, HELLFIRE_SPIT, t, 0)
        "divine-judgement" -> CastAttack(m, DIVINE_JUDGEMENT, t, 0)
        "slavemaster" -> a.cmd.split(':').takeIf { it[0] == "fight" || it[0] == "shoot" }?.let { p -> CastAttack(t, data.weapon(p[2]), model(p[1].toInt()), 0) }
        else -> null
    }
}

/** Light of Samael (Court, Pride): an Injury Roll for the target with its armour, no Success Roll (as `doCast` makes it). */
fun GameState.samaelOdds(t: ModelState): tc.engine.dice.AttackOdds =
    cache.odds(tc.engine.dice.AttackSpec(0, 0, -minOf(3, Resolver.armourOf(data, t.def.key)), autoHit = true))

/**
 * The chances for each model in `area`, worked out with the resolver's own dice: the target's attack; for every other model hit by the blast or the
 * line, the chance the attack hits times its own Injury Roll (no Critical dice, as the resolver rolls it). `w` is null for an ACTION with no weapon.
 */
fun GameState.areaOdds(a: ModelState, w: WeaponDef?, area: Area, cost: Int = 0, cast: Action.Cast? = null): List<AffectedOdds> {
    val target = area.affected.firstOrNull { it.role == AreaRole.TARGET }?.model
    val pMain = if (w != null && target != null) cache.get(attackContext(a, w, target, infernoPaid = cost, infernoDirectHit = true)).second.pHit.toDouble()
        else if (w != null && area.center != null && pointBlast(w)) cache.get(pointContext(a, w, area.center)).second.pHit.toDouble()   // a shot at a point
        else 1.0
    return area.affected.map { (v, role) ->
        val tough = Resolver.hasTough(data, v.def.key) && !v.toughUsed
        when (role) {
            AreaRole.TARGET, AreaRole.EACH ->
                if (w != null) cache.get(attackContext(a, w, v, infernoPaid = cost, infernoDirectHit = role == AreaRole.TARGET)).second.let { o -> AffectedOdds(v, role, o.pHit.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble(), "", tough, o.pWound.toDouble()) }
                else { val p = cast?.let { c -> actionRoll(a, c, v) }?.let { actionChance(a, it) } ?: 0.0; AffectedOdds(v, role, p, p, 0.0, "taken Down on a success") }
            AreaRole.BLAST, AreaRole.NEAR_FRIEND, AreaRole.LINE ->
                if (w != null) {
                    val o = cache.odds(cache.get(attackContext(a, w, v, infernoPaid = cost, blastAt = target?.at ?: area.center?.let { Pt.centreOf(it) })).first.spec.copy(autoHit = true))
                    AffectedOdds(v, role, pMain, pMain * o.pDownOrWorse.toDouble(), pMain * o.pOutOfAction.toDouble(), "", tough, pMain * o.pWound.toDouble())
                } else AffectedOdds(v, role, 1.0, 0.0, 0.0, if (cast?.spell == "rend-the-world") "Blood Markers equal to the D6 paired with it" else "")
            AreaRole.PASS_THROUGH -> {
                // the chance the Success Roll is a total that carries the shot to this model, times its Injury Roll
                val net = cache.get(attackContext(a, w!!, target!!)).first.spec.hitNet
                val p = SuccessRoll.sumDistribution(net).probWhere { s -> enhancedBulletsVictim(a, target, s)?.id == v.id }.toDouble()
                val o = cache.odds(cache.get(attackContext(a, w, v)).first.spec.copy(autoHit = true))
                AffectedOdds(v, role, p, p * o.pDownOrWorse.toDouble(), p * o.pOutOfAction.toDouble(), "", tough, p * o.pWound.toDouble())
            }
            AreaRole.DOWN_ONLY -> AffectedOdds(v, role, pMain, pMain, 0.0, "taken Down, no Injury Roll")
            AreaRole.ON_CRITICAL -> {
                val spec = cache.get(attackContext(a, w!!, target!!)).first.spec
                val p = if (spec.autoHit) 0.0 else SuccessRoll.probabilities(spec.hitNet, spec.critAt).getValue(tc.engine.dice.RollResult.CRITICAL).toDouble()
                AffectedOdds(v, role, p, if (v.status == Status.DOWN) 0.0 else p, 0.0, "taken Down on a Critical")
            }
            AreaRole.MARKERS -> AffectedOdds(v, role, 1.0, 0.0, 0.0, when (cast?.spell) { "raining-blood" -> "+1 Blood Marker"; "greedy-hearts" -> "its markers can be taken"; else -> "" })
        }
    }
}

/** Who an attack or ACTION affects and each one's chances, for the calculations panel. */
fun GameState.explainArea(a: ModelState, area: Area, rows: List<AffectedOdds>, weapon: WeaponDef? = null): tc.engine.rules.Explanation {
    fun pct(d: Double) = tc.engine.rules.Explain.pct(d)
    val rules = ArrayList<tc.engine.rules.ExplainLine>()
    fun info(s: String) = tc.engine.rules.ExplainLine(s, "", null, tc.engine.rules.Kind.INFO)
    rules += info(area.label)
    if (area.radius > 0) {
        rules += info("Rulebook p.24: one Success Roll for the attack. If it hits, every model within ${area.radius}\" of the target with Line of Sight to it is hit, and so is every friend of the attacker within 1\" of an enemy that was hit. Only the target gets the Critical dice.")
        rules += info("Each other model's chance below is the chance the attack hits times its own Injury Roll.")
    }
    if (weapon?.id == INFERNO_ATTACK) rules += info("Burning Inferno (Court p.11): the Sin Markers paid set the radius; 2 or more give ARMOUR PIERCING; with 3, the model hit directly (the target, or the model a scattered attack lands on) is injured with IGNORE ARMOUR, the others in the blast are not. FIRE places 1 extra Blood Marker on each model hit.")
    if (weapon?.id == MASTERWORK_JEZZAIL) rules += info("Masterwork Jezzail, Enhanced Bullets (Sultanate p.7): no roll to see if a friendly model is hit. A Success Roll over 7 makes an Injury Roll for the closest enemy within (roll - 7)\" of the target with Line of Sight to it, without the Critical dice; each chance below is the chance of a roll that reaches that model, times its Injury Roll.")
    if (area.scatter) rules += info("SCATTER (Rulebook p.27): on a miss the attack moves 7 minus the roll in inches, in a direction your opponent picks. Who a scattered attack hits is not in these numbers.")
    val people = rows.map { r ->
        val who = "${r.model.def.name}${if (r.model.side == a.side) " (yours)" else ""}: ${r.role.text}"
        val odds = if (r.role == AreaRole.MARKERS || (r.role == AreaRole.LINE && weapon == null)) "" else
            if (r.role == AreaRole.DOWN_ONLY || (weapon == null && r.role == AreaRole.EACH)) " · Down ${pct(r.pDown)}" else " · hit ${pct(r.pHit)} · Down or worse ${pct(r.pDown)} · Out of Action ${pct(r.pOut)}"
        info(who + odds + (if (r.note.isNotEmpty()) " · ${r.note}" else "") + (if (r.tough) " · TOUGH (first Out of Action becomes Down, not counted)" else ""))
    }
    val friends = rows.count { it.model.side == a.side }
    return tc.engine.rules.Explanation("Who is affected", "${rows.size} model${if (rows.size == 1) "" else "s"}${if (friends > 0) ", $friends of yours" else ""}",
        listOf(tc.engine.rules.ExplainSection("Area", rules), tc.engine.rules.ExplainSection("Models (${rows.size})", people)))
}


// ---------- explanations of the odds (for the UI) ----------
private fun GameState.diceLine(label: String, n: Int, source: String = "") = tc.engine.rules.ExplainLine(label, source, n, tc.engine.rules.Kind.DICE)

/** How a test's chance comes about: the dice it starts with, where the extra ones come from, and the roll. `label` is the name `routeTests`, `chargeTests` or `specialTest` gave it. */
fun GameState.explainTest(m: ModelState, label: String): tc.engine.rules.Explanation {
    val dice = ArrayList<tc.engine.rules.ExplainLine>()
    val what = when (label) {
        "RISKY DASH" -> { dashDiceParts(m).forEach { (l, n) -> dice += diceLine(l, n, m.def.name) }; "Dash: before the extra Movement the model must pass a Risky Success Roll. If it fails, the activation ends." }
        "RISKY AIM" -> { dice += diceLine("Aim ACTION", 2, m.def.name); "Aim: a Risky Success Roll. On success the next Ranged Attack this activation gets +2 DICE to hit." }
        "RISKY TREAT" -> { if ("expert-medic" in m.def.abilities) dice += diceLine("Expert Medic", 2, m.def.name); if (holyWater(m)) dice += diceLine("Holy Water of Lalibela", 1, m.def.name); "Treat: a Risky Success Roll to remove Blood Markers from a friendly model." }
        "RISKY ARISE" -> { if (holyWater(m)) dice += diceLine("Holy Water of Lalibela", 1, m.def.name); "Arise and be Healed!: a Risky Success Roll. On success a friendly model within 3\" (or the caster) stands up and loses up to D3 Blood Markers." }
        "RISKY SERPENTS" -> "Away Serpents!: a Risky Success Roll, -1 DICE against a model on a base of 40mm or more. On success the enemy model within 12\" is taken Down."
        "SET MINE" -> { dice += diceLine("Set Mine", 2, m.def.name); "Set Mine: a Success Roll to place the mine." }
        "RISKY CLIMB" -> "Climbing a sheer surface (a step of more than 1\"): a Risky Success Roll. A failure ends the activation and the model may fall."
        "RISKY WIRE" -> "Entering Dangerous ground (barbed wire): a Risky Success Roll. A failure ends the activation."
        "CHARGE OF HATRED" -> "Charge of Hatred: charging a target that is not the closest enemy in sight needs a Risky Success Roll."
        "DIVING CHARGE" -> "Diving Charge: a Risky Success Roll for the landing. A failure ends the activation. A success gives +1 DICE to hit."
        "RISKY PRAYER" -> "God Is With Us: a Risky Success Roll."
        "RISKY FORTIFY" -> "Fortify: a Risky Success Roll."
        "DEFUSE MINE" -> "Defuse Mine (Prussia p.29): the Combat Engineer halts at the mine and takes a Risky Success Roll. A success removes the mine; a failure ends the move and the Activation."
        else -> "A Risky Success Roll: a failure ends the activation."
    }
    if (m.id == active?.id && "black-heart" in m.def.abilities && "black-heart" !in m.spellsCast && spellBlood(m.side) > 0)
        dice += tc.engine.rules.ExplainLine("Black Heart: may pay 1 Sin Marker for +1 DICE (not counted in the chance shown)", m.def.name, null, tc.engine.rules.Kind.INFO)
    val net = dice.filter { it.kind == tc.engine.rules.Kind.DICE }.sumOf { it.amount ?: 0 }
    val title = label.lowercase().replaceFirstChar { it.uppercase() }
    return tc.engine.rules.Explain.test(title, what, dice, net, if (m.acedia) 1.0 else SuccessRoll.passChance(net).toDouble(),
        if (m.acedia) "Charm of Acedia: the next Risky Success Roll is an automatic success" else null)
}

/** How the chance of reaching a target with a charge is worked out. */
fun GameState.explainCharge(m: ModelState, plan: Plan, target: ModelState? = null): tc.engine.rules.Explanation {
    val hatred = "charge-of-hatred" in m.def.abilities
    val bulky = bulkyCharge(m)
    val shock = "shock-charge" in m.def.abilities
    val none = noChargeBonus(m)
    val standing = active?.id == m.id && act.standingUp
    val rule = when {
        hatred -> "Charge of Hatred: the model always charges 12\" (no Charge Bonus roll)"
        none -> "HEAVY weapon: no Charge Bonus"
        bulky -> "Charge Bonus: roll 1D6 and halve it, rounded up (BULKY)"
        shock && indolent(m) -> "Charge Bonus: roll 2D3 and keep the highest (Shock Charge; Indolent Elites of the Hungering Throne roll D3)"
        shock -> "Charge Bonus: roll 2D6 and keep the highest (Shock Charge)"
        indolent(m) -> "Charge Bonus: roll 1D3 and add it, in inches, to the Movement (Indolent Elites of the Hungering Throne)"
        else -> "Charge Bonus: roll 1D6 and add it, in inches, to the Movement"
    }
    val bonuses = chargeBonuses(m)
    val ok = bonuses.count { b -> var total = minOf(12, if (hatred) 12 else moveStat(m) + b); if (standing) total /= 2; hundredths(total) >= plan.needH }
    val notes = ArrayList<String>()
    if (plan.dive) notes += "Diving Charge: the landing is a separate Risky roll (shown below)"
    val evading = target?.let { evadeOdds(m, it) }
    if (target != null && evading != null) notes += "SKIRMISHER: ${target.def.name} is expected to evade D3\" first, leaving about ${Math.round(evading * 100)}% to reach it. The figures below are without the evade"
    return tc.engine.rules.Explain.charge("Charge reach", plan.need, moveStat(m), rule, 12, standing, bonuses.size, ok, notes)
}

// ---------- Blood Markers on an incoming attack: what the defending side sees before it spends the attacker's markers ----------
/** The attacker's to-hit roll after [spent] of its Blood Markers are spent (-1 DICE each): [hitNet] net dice and the chances of the whole attack. */
data class BloodSpendRow(
    val spent: Int, val hitNet: Int,
    val pHit: Double, val pCrit: Double, val pWound: Double, val pDown: Double, val pOut: Double,
)

/**
 * An attack on one of the defending side's models, as the Blood Marker prompt shows it: [attack] says how it is made (Shoot, Fight, a spell, an ability),
 * [weapon] with what, [keywords] the Keywords that change the roll or the injury. The markers change the attacker's Success Roll to hit; [rows] gives
 * the chances with 0, 1, 2... markers spent, from the same dice and resolver as the attacker's preview. [notes] lists what the attacker can still add
 * after the markers are spent (not counted in the chances). [explain] is the full "How is this calculated?" view.
 */
data class IncomingAttack(
    val attack: String, val weapon: String, val keywords: List<String>,
    val hitNet: Int, val critAt: Int, val autoHit: Boolean,
    val rows: List<BloodSpendRow>, val notes: List<String>, val targetTough: Boolean,
    val explain: tc.engine.rules.Explanation,
)

/** Weapon tags that are bookkeeping (armoury, hands, requirements), not Keywords that change an attack. */
private val QUIET_TAGS = setOf("INNATE", "ABILITY-ATTACK", "CONSUMABLE", "UNMODELED", "DEPLOYABLE", "GLORY", "SPECIAL", "HELD", "TWO-HANDED", "SHOVEL",
    "BAYONET LUG", "SHIELD COMBO", "PISTOL", "RELOAD", "HEAVY", "CUMBERSOME", "BLOCK", "GRENADE")

/** How the attack is made, for the prompt: Shoot or Fight with a carried weapon; otherwise the spell or ability that makes it. */
fun GameState.attackKind(a: ModelState, w: WeaponDef): String {
    val carried = data.weaponsOf(a.def).any { it.id == w.id }
    return when {
        w.id == INFERNO_ATTACK -> "Goetic Spell"
        w.id == "fools-reward-attack" -> "Spell"
        w.id == HELLFIRE_SPIT.id || w.id == DIVINE_JUDGEMENT.id -> "ACTION (ability)"
        !carried -> "Spell or ability"
        a.id != active?.id -> if (w.kind == tc.engine.data.WeaponKind.RANGED) "Ranged Attack (outside its Activation)" else "Melee Attack (outside its Activation)"
        w.kind == tc.engine.data.WeaponKind.RANGED -> "Shoot"
        a.chargedThisTurn -> "Fight (after a Charge)"
        else -> "Fight"
    }
}

/** The Keywords of the attack that matter to the roll or the injury: the weapon's own, plus ARMOUR PIERCING / IGNORE ARMOUR when the resolver applied them. */
fun attackKeywords(w: WeaponDef, r: tc.engine.rules.ResolvedAttack): List<String> {
    val own = w.tags.filter { ':' !in it && it !in QUIET_TAGS }
    val armour = r.lines.mapNotNull { it.line.mark }
    return (own + listOfNotNull(
        "IGNORE ARMOUR".takeIf { tc.engine.rules.LineMark.IGNORE_ARMOUR in armour },
        "ARMOUR PIERCING".takeIf { tc.engine.rules.LineMark.ARMOUR_PIERCING in armour },
        "CRITICAL".takeIf { r.spec.critBonus > 1 && "CRITICAL" !in own },
    )).distinct()
}

/** The to-hit dice as they stand when the defending side decides on Blood Markers: the resolved attack, plus -3 for a devoured attacker (as the resolver adds it). */
fun GameState.hitNetBeforeBlood(a: ModelState, r: tc.engine.rules.ResolvedAttack): Int = r.spec.hitNet + if (a.inside) DEVOURED_DICE else 0

/** The chances of the attack with 0..[max] of the attacker's Blood Markers spent, from the resolver's spec and the shared odds cache. */
fun GameState.bloodSpendRows(a: ModelState, r: tc.engine.rules.ResolvedAttack, max: Int): List<BloodSpendRow> {
    val base = hitNetBeforeBlood(a, r)
    return (0..max).map { j ->
        val spec = r.spec.copy(hitNet = base - j)
        val o = cache.odds(spec)
        val crit = if (spec.autoHit) 0.0 else SuccessRoll.probabilities(spec.hitNet, spec.critAt).getValue(tc.engine.dice.RollResult.CRITICAL).toDouble()
        BloodSpendRow(j, spec.hitNet, o.pHit.toDouble(), crit, o.pWound.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble())
    }
}

/** The "Blood Markers" section of a calculation: one line per number of markers spent. [who] is the side that spends them, for the wording. */
fun bloodSection(rows: List<BloodSpendRow>, holder: String, who: String, note: String? = null): tc.engine.rules.ExplainSection {
    fun pct(d: Double) = tc.engine.rules.Explain.pct(d)
    val lines = ArrayList<tc.engine.rules.ExplainLine>()
    lines += tc.engine.rules.ExplainLine("$holder holds ${rows.size - 1} Blood Marker${if (rows.size == 2) "" else "s"} $who can spend: -1 DICE each on the Success Roll to hit (rulebook, Spending Blood Markers)", holder, null, tc.engine.rules.Kind.INFO)
    for (r in rows) lines += tc.engine.rules.ExplainLine(
        "${if (r.spent == 0) "None spent" else "${r.spent} spent"}: ${tc.engine.rules.Explain.rollText(r.hitNet)} → hit ${pct(r.pHit)} (critical ${pct(r.pCrit)}), wound ${pct(r.pWound)}, down or worse ${pct(r.pDown)}, out of action ${pct(r.pOut)}",
        "", null, tc.engine.rules.Kind.INFO)
    if (note != null) lines += tc.engine.rules.ExplainLine(note, "", null, tc.engine.rules.Kind.INFO)
    return tc.engine.rules.ExplainSection("Blood Markers", lines,
        "Hit ${pct(rows.first().pHit)} with none spent, ${pct(rows.last().pHit)} with all ${rows.size - 1}")
}

/** What the attacker may still add to the roll after the markers are spent: its own choices, which the chances above do not count. */
fun GameState.attackerLaterChoices(a: ModelState): List<String> = buildList {
    if (a.id == active?.id && blackHeartSin(a) > 0) add("${a.def.name} may still cast Black Heart (1 Sin Marker for +1 DICE)")
    if (a.blessing > 0) add("${a.def.name} may still spend its ${a.blessing} Blessing Marker${if (a.blessing == 1) "" else "s"} for +1 DICE each")
    if (a.id == active?.id && acediaActive) add("Charm of Acedia: ${a.def.name}'s roll is an automatic success, so Blood Markers change nothing")
    if (taediumOffered(a)) add("Taedium Operandi: ${a.def.name}'s side may make the roll Risky (a miss would then end its Activation)")
}

/** The incoming attack for the Blood Marker prompt: [r] is the resolved attack the resolver hands to [BloodChooser.spendOnAttackRoll]. */
fun GameState.incomingAttack(a: ModelState, w: WeaponDef, t: ModelState, r: tc.engine.rules.ResolvedAttack): IncomingAttack {
    val max = bloodSpendCap(a, w, t, r.spec)
    val rows = bloodSpendRows(a, r, max)
    val notes = attackerLaterChoices(a) + listOfNotNull(
        "TOUGH: ${t.def.name}'s first Out of Action becomes Down (not counted)".takeIf { r.targetHasTough && !t.toughUsed },
        "BLAST: the hit roll decides where the blast lands; models around the target are hit only if it does".takeIf { w.tags.any { it.startsWith("BLAST") } },
    )
    val hitParts = if (a.inside) r.lines + tc.engine.rules.CalcLine(tc.engine.rules.Phase.HIT, tc.engine.rules.ExplainLine("Devoured: attacking its captor", a.def.name, DEVOURED_DICE, tc.engine.rules.Kind.DICE)) else r.lines
    val shown = r.copy(spec = r.spec.copy(hitNet = rows.first().hitNet), lines = hitParts)
    val dist = apart(a, t)
    val situation = buildList {
        add("${a.def.name} attacks ${t.def.name} with ${w.name} (${attackKind(a, w)})")
        if (w.kind == tc.engine.data.WeaponKind.RANGED) add("Distance $dist\"${w.range?.let { " of the weapon's $it\"" } ?: ""}")
        if (t.status == Status.DOWN) add("The target is Down")
    }
    val ex = tc.engine.rules.Explain.attack("${w.name}: ${a.def.name} → ${t.def.name}", situation, shown, cache.odds(shown.spec))
    val explain = ex.copy(sections = ex.sections + bloodSection(rows, a.def.name, "your side", notes.takeIf { it.isNotEmpty() }?.joinToString("; ", postfix = " (not counted).")))
    return IncomingAttack(attackKind(a, w), w.name, attackKeywords(w, r), rows.first().hitNet, r.spec.critAt, r.spec.autoHit, rows, notes, r.targetHasTough && !t.toughUsed, explain)
}

/**
 * The attacker's preview with the Blood Marker case counted: when the opponent may spend the attacker's markers on this attack, a section gives the chances
 * with 0, 1, 2... spent, and says how many will be spent when the engine knows it (Overindulgence forces all; the AI opponent's choice is worked out now).
 */
fun tc.engine.rules.Explanation.withBlood(g: GameState, a: ModelState, w: WeaponDef, t: ModelState, r: tc.engine.rules.ResolvedAttack): tc.engine.rules.Explanation {
    val cap = g.bloodSpendCap(a, w, t, r.spec)
    if (cap == 0) return this
    val rows = g.bloodSpendRows(a, r, cap)
    val forced = g.forcedBloodSpend(a, t, cap)
    val ai = if (forced == null) (g.choosers[t.side] as? HeuristicAi)?.spendOnAttackRoll(g, a, w, t, r)?.coerceIn(0, cap) else null
    val pct = { d: Double -> tc.engine.rules.Explain.pct(d) }
    val note = when {
        forced != null -> "Overindulgence: your opponent must spend all $forced, so the attack hits ${pct(rows[forced].pHit)} (down or worse ${pct(rows[forced].pDown)})"
        ai != null -> "Your AI opponent would spend $ai now, so the attack hits ${pct(rows[ai].pHit)} (down or worse ${pct(rows[ai].pDown)})"
        else -> "Your opponent decides how many to spend when the attack is made"
    }
    return copy(sections = sections + bloodSection(rows, a.def.name, "your opponent", note))
}

/** APP-7 G6: one choice made at the table and the attack chances if it is taken: [dice] is its net DICE on the hit roll. */
data class TableChoice(val label: String, val dice: Int, val pHit: Double, val pDown: Double,
    /** What else the choice does (Taedium Operandi: the dice stay as they are, but a miss ends the Activation). */
    val note: String? = null)

/**
 * APP-7 G6: the chances of the attack of [m] with [w] on [t] (context [ctx], resolved [r]) if a choice is taken at the table: 1 to 3 Blessing
 * Markers of [m] spent on the hit roll (+1 DICE each), or 1 to 3 of its Blood Markers spent by the opponent (-1 DICE each, capped as the game
 * caps it: [bloodSpendCap]); Black Heart cast on it (+1 DICE for 1 Sin Marker); or the roll made Risky by Taedium Operandi. Empty for an attack that hits automatically. The headline chance assumes none.
 */
fun GameState.tableChoices(m: ModelState, w: tc.engine.data.WeaponDef, t: ModelState, ctx: tc.engine.rules.AttackContext, r: tc.engine.rules.ResolvedAttack): List<TableChoice> {
    if (r.spec.autoHit) return emptyList()
    fun choice(label: String, n: Int, part: String): TableChoice {
        val o = cache.get(ctx.copy(hitAdjust = ctx.hitAdjust + n, hitParts = ctx.hitParts + (part to n))).second
        return TableChoice(label, n, o.pHit.toDouble(), o.pDownOrWorse.toDouble())
    }
    val bless = (1..minOf(m.blessing, 3)).map { n -> choice("With $n Blessing Marker${if (n > 1) "s" else ""}", n, "Blessing Markers") }
    val blood = (1..minOf(bloodSpendCap(m, w, t, r.spec), 3)).map { n -> choice("If the opponent spends $n Blood Marker${if (n > 1) "s" else ""}", -n, "Blood Markers spent by the opponent") }
    // Black Heart (Court) and Taedium Operandi (Sloth p.39) are only for the active model's own rolls, as resolveAttack offers them
    val heart = if (m.id == active?.id && blackHeartSin(m) > 0) listOf(choice("With Black Heart (1 Sin Marker)", 1, "Black Heart")) else emptyList()
    val sin = minOf(if ("ELITE" in m.def.keywords) 2 else 1, 6 - m.sin)
    val risky = "RISKY" in w.tags || lanxRisky(m)
    val taedium = if (!risky && taediumOffered(m)) listOf(choice("With Taedium Operandi (+$sin Sin Marker${if (sin > 1) "s" else ""})", 0, "Taedium Operandi").copy(note = "a miss ends the Activation")) else emptyList()
    return heart + taedium + bless + blood
}

/**
 * APP-7 G2: one later shot of an AUTOMATIC attack. It goes at the first target with chance [pOnTarget] (the earlier shots left it in play), else
 * at [then], the model the game switches to ([automaticNext]); each with its chances to hit and to put the model Down or worse.
 */
data class AutoShot(val shot: Int, val pOnTarget: Double, val pHit: Double, val pDown: Double, val then: ModelState?, val thenHit: Double = 0.0, val thenDown: Double = 0.0)

/**
 * The model the later attacks of an AUTOMATIC weapon switch to once [original] is Out of Action (Rulebook, AUTOMATIC: a model within 6" of the
 * first target; not with FOCUSED FIRE), the same pick as the game makes: the nearest to the attacker, in range and in sight.
 */
fun GameState.automaticNext(m: ModelState, w: WeaponDef, original: ModelState): ModelState? {
    if ("FOCUSED FIRE" in w.tags) return null
    return enemiesOf(m).filter { it.id != original.id && it.alive && within(it, original, 6) && w.range != null && within(m, it, w.range) && sees(m, it) }
        .minByOrNull { apart(m, it) }
}

/**
 * APP-7 G2: the shots after the first of an AUTOMATIC attack of [m] with [w] on [t] ([ctx]): shot k stays on [t] while the shots before it have
 * not taken it Out of Action (TOUGH is not counted), else goes to [automaticNext]. Empty for a weapon with one attack.
 */
fun GameState.automaticPlan(m: ModelState, w: WeaponDef, t: ModelState, ctx: tc.engine.rules.AttackContext): List<AutoShot> {
    val n = autoCount(w)
    if (n <= 1 || w.kind != tc.engine.data.WeaponKind.RANGED) return emptyList()
    val o = cache.get(ctx).second
    val stand = 1.0 - o.pOutOfAction.toDouble()
    val next = automaticNext(m, w, t)
    val no = next?.let { cache.get(attackContext(m, w, it)).second }
    return (2..n).map { k ->
        AutoShot(k, Math.pow(stand, (k - 1).toDouble()), o.pHit.toDouble(), o.pDownOrWorse.toDouble(), next, no?.pHit?.toDouble() ?: 0.0, no?.pDownOrWorse?.toDouble() ?: 0.0)
    }
}

/** APP-7 G1: one way a SCATTER attack can miss: the roll leaves it [dist]" off, with chance [p]; the opponent drops it [at] (null: nowhere, it misses) catching [hit]. */
data class ScatterLanding(val dist: Int, val p: Double, val at: Pos?, val hit: List<ModelState>)

/**
 * APP-7 G1, SCATTER (Rulebook p.27): where a missed blast of [a] in [area] can land. For each missing roll (2-6, from the resolver's own sum
 * distribution) the blast moves 7 minus the roll in inches and the opponent picks the point, as the game picks it ([scatterLanding]: the point
 * that hurts [a]'s side most). Empty when the area does not scatter.
 */
fun GameState.scatterLandings(a: ModelState, w: WeaponDef?, area: Area, cost: Int = 0): List<ScatterLanding> {
    if (!area.scatter || w == null) return emptyList()
    val target = area.affected.firstOrNull { it.role == AreaRole.TARGET }?.model
    val from = target?.pos ?: area.center ?: return emptyList()
    val net = if (target != null) cache.get(attackContext(a, w, target, infernoPaid = cost, infernoDirectHit = true)).first.spec.hitNet
        else cache.get(pointContext(a, w, from)).first.spec.hitNet
    val sums = SuccessRoll.sumDistribution(net).probs
    return (2..6).mapNotNull { s ->
        val p = sums[s]?.toDouble() ?: 0.0
        if (p <= 0.0) null else {
            val at = scatterLanding(a, from, area.radius, 7 - s)
            ScatterLanding(7 - s, p, at, at?.let { blastHits(it, area.radius, a).map { h -> h.first } }.orEmpty())
        }
    }
}
