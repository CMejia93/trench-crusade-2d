package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.i18n.label
import tc.engine.data.Effect
import tc.engine.data.Stat
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.AttackResult
import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.Resolver
import tc.engine.platform.Math

// GameState, part: attacks and the resolver glue (weapons a model may fight with, off-hand and extra arms, attackContext, shooting, flame lines and blasts, fighting, resolveAttack and resolveAttackCore, Bloodbath cost). See docs/agent-reference.md, "sim/ file layout".

/** Onward Christian Soldiers: friendly NEW ANTIOCH models within 8" of a Trench Cleric have NEGATE FEAR. */
internal fun GameState.onwardAura(m: ModelState) = "NEW ANTIOCH" in m.def.keywords &&
    models.any { it.side == m.side && it.status != Status.OUT && "onward-christian-soldiers" in it.def.abilities && within(it, m, AuraRadius.ONWARD) }
/** Bagpipes: friendly models within 8" of a model carrying them have NEGATE FEAR. */
internal fun GameState.bagpipesAura(m: ModelState) =
    models.any { it.side == m.side && it.status != Status.OUT && it.onTable && data.gearOf(it.def).any { g -> "BAGPIPES" in g.tags } && within(it, m, AuraRadius.BAGPIPES) }
/** Unholy Hymns (Chorister, Heretic Legions p.9): the reach in inches of [c] standing at [at]. Mounting Madness (Drowned Choir, Naval Raiders p.36) adds 4" while another friendly Chorister or the Leviathal Chorus is within 8". */
internal fun GameState.hymnsRadius(c: ModelState, at: Pos = c.pos): Int = AuraRadius.HYMNS +
    (if ("mounting-madness" in c.def.abilities && models.any { o -> o.id != c.id && o.side == c.side && o.onTable && o.alive && ("drowned-chorister" == o.def.id || "leviathal-chorus" in o.def.abilities) && withinAt(o, o.pos, c, at, AuraRadius.HYMNS) }) AuraRadius.HYMNS_MADNESS else 0)
/** Unholy Hymns (Heretic Legions p.9): -1 DICE to a Success Roll of [m], standing at [at], when an enemy Chorister reaches it; one -1 however many do. */
internal fun GameState.hymnsPenalty(m: ModelState, at: Pos = m.pos): Int =
    if (models.any { it.side != m.side && it.onTable && it.alive && "unholy-hymns" in it.def.abilities && withinAt(it, it.pos, m, at, hymnsRadius(it)) }) -1 else 0
/** A Wretched Chorus (Drowned Choir, Naval Raiders p.36): [m], a Wretched standing at [at], is within 8" of a friendly Drowned Chorister (or the Leviathal Chorus): Melee +1 DICE instead of +0. */
internal fun GameState.wretchedChorus(m: ModelState, at: Pos = m.pos) = "wretched-chorus" in m.def.abilities &&
    models.any { it.side == m.side && it.onTable && it.alive && it.def.id == "drowned-chorister" && withinAt(it, it.pos, m, at, AuraRadius.WRETCHED) }
/** The weapons a Fight ACTION can use: Melee Weapons, and PISTOLs (a single Ranged Attack within 1" in place of a Melee Attack). */
fun GameState.fightWeapons(m: ModelState): List<WeaponDef> {
    val all = meleeWeapons(m) + (if (m.def.ranged == null) emptyList() else data.weaponsOf(m.def).filter { it.kind == WeaponKind.RANGED && "PISTOL" in it.tags && it.id !in m.usedUp })
    if (m.id != active?.id) return all
    // Alternative modes of one weapon (Tenderiser Maul) cannot both be used in the same Fight ACTION.
    val used = act.fightWeapons.flatMap { id -> data.weapon(id).tags.filter { it.startsWith("ALT-GROUP:") } }
    return all.filter { w -> w.tags.none { it in used } }
}
/** Would an attack with `w` now be the Off-Hand (second) attack of the Fight ACTION in progress? */
/** Copies of this weapon the model carries that have not yet been used in the Fight ACTION in progress. */
internal fun GameState.copiesLeft(m: ModelState, w: WeaponDef) = (if (w.id == "de-coronate") 1 else data.weaponsOf(m.def).count { it.id == w.id }) - act.fightWeapons.count { it == w.id }
fun GameState.fightOffHand(a: ModelState, w: WeaponDef): Boolean =
    a.id == active?.id && act.fightWeapons.isNotEmpty() && !act.fought && copiesLeft(a, w) > 0 && (w.kind == WeaponKind.MELEE || "PISTOL" in w.tags) &&
        "IGNORE OFF-HAND" !in a.def.keywords && "IGNORE OFF-HAND" !in w.tags && "annihilator" !in a.def.abilities &&
        // an Additional Arm: only the last of its Melee Attacks is the Off-Hand one
        (!armMelee(a) || act.fightWeapons.size >= meleeWeapons(a).size - 1)

/**
 * Human Hands with an Additional Arm (House of Wisdom, Sultanate p.25): a Takwin Homunculus with more than one Melee Weapon makes 1 Melee Attack with each
 * (even a CLEAVE one), the Off-Hand modifier on the last; with more than one Ranged Weapon its Shoot ACTION makes 1 Ranged Attack with each of up to two
 * of them (even an AUTOMATIC one), one after the other.
 */
internal fun GameState.extraArm(m: ModelState) = "formula-human-hands" in m.def.gear && "formula-additional-arm" in m.def.gear
internal fun GameState.armMelee(m: ModelState) = extraArm(m) && meleeWeapons(m).size > 1
private fun GameState.armRanged(m: ModelState) = extraArm(m) && rangedWeapons(m).count { "GRENADE" !in it.tags } > 1
/** May `w` be fired as the second weapon of the Shoot ACTION just taken? */
internal fun GameState.secondGun(m: ModelState, w: WeaponDef) = act.shootOpen && act.shots == 1 && (armRanged(m) && w.id != act.lastShot && "GRENADE" !in w.tags || twinPistols(m, w))
/** Gunslinger (campaign, Rulebook p.56): with two PISTOL weapons, a Shoot ACTION with one and then at once with the other. */
private fun GameState.twinPistols(m: ModelState, w: WeaponDef): Boolean {
    if ("gunslinger" !in m.def.abilities || "PISTOL" !in w.tags) return false
    val pistols = data.weaponsOf(m.def).filter { it.kind == WeaponKind.RANGED && "PISTOL" in it.tags }
    return pistols.any { it.id == act.lastShot } && (w.id != act.lastShot || pistols.count { it.id == w.id } > 1)
}

/** Proud Standard: a friendly Troop Flag bearer who is neither Down nor Out of Action lowers every friendly Critical Success roll by 1 (Pride, compendium p.18). */
fun GameState.proudStandard(side: Int): Boolean = sideHas(side, "proud-standard") &&
    models.any { it.side == side && it.onTable && it.alive && it.status != Status.DOWN && it.def.gear.any { g -> g == "troop-flag-pride" || g == "troop-flag" } }

/** The reasons a Critical Success is easier for this attack: Proud Standard, and the Vivisector's Pain Amplifier (1 per Blood Marker next to the target). */
private fun GameState.critParts(a: ModelState, w: WeaponDef, t: ModelState): List<Pair<String, Int>> = buildList {
    if (proudStandard(a.side)) add(Names.rule("Proud Standard") to 1)
    if (w.id == "vivisector" && t.blood > 0) add(Tr.n("mod.pain_amplifier", t.blood, "rule" to Names.heading("Pain Amplifier")) to t.blood)
}

const val INFERNAL_BOMB = "infernal-bomb"
/**
 * Infernal Strike (Heretic Legions p.12, Naval Raiders p.34): DEADLY on the Injury Roll of the model an Infernal Bomb hits directly: its target, or the
 * model whose base a failed shot scatters onto. The Artillery Witch's text asks for an enemy target (a shot that strays onto a friend gets nothing); the
 * Sea Hag's does not. [directHit]: [t] is that model.
 */
private fun GameState.infernalStrike(a: ModelState, w: WeaponDef, t: ModelState, directHit: Boolean) =
    w.id == INFERNAL_BOMB && directHit && (t.side != a.side || blastLanding != null || a.def.id == "sea-hag")

/**
 * Duck (Heretic Legions p.12, Naval Raiders p.34): the base of [t] touches a terrain piece that rises at least 1/2" above its feet and lies on the straight
 * line from its centre to the point [p] the bomb went off at. Terrain under that point or under the model itself does not lie between the two.
 */
internal fun GameState.ducks(t: ModelState, p: Pt): Boolean {
    val r = rad(t); val feet = standing(t.at.cell, t); val own = t.at.cell; val reach = r + Geometry.CONTACT + Geometry.EPS
    val cx = Geometry.toInches(t.at.x); val cy = Geometry.toInches(t.at.y)
    val dx = Geometry.toInches(p.x) - cx; val dy = Geometry.toInches(p.y) - cy
    // the part of the line inside a cell, on one axis, as fractions of the line
    fun span(from: Double, d: Double, lo: Int): ClosedFloatingPointRange<Double>? = when {
        Math.abs(d) < 1e-9 -> if (from > lo + 1e-6 && from < lo + 1 - 1e-6) 0.0..1.0 else null
        else -> ((lo - from) / d).let { u -> ((lo + 1 - from) / d).let { v -> minOf(u, v)..maxOf(u, v) } }
    }
    for (gx in Math.floor(cx - reach).toInt()..Math.floor(cx + reach).toInt()) for (gy in Math.floor(cy - reach).toInt()..Math.floor(cy + reach).toInt()) {
      for (c in board.levels(gx, gy)) {
        // MOVE-17: a deck overhead does not lie between the model and the point; what stands on its own level, or rises from the ground past it, may
        if (c == own || c == p.cell || (c.up != 0 && own.up == 0)) continue
        if (!Sight.rises(board, c, feet)) continue
        if (Geometry.baseToCell(t.at, r, c) > Geometry.CONTACT + Geometry.EPS) continue
        val x = span(cx, dx, gx) ?: continue; val y = span(cy, dy, gy) ?: continue
        if (minOf(1.0, x.endInclusive, y.endInclusive) - maxOf(0.0, x.start, y.start) > 1e-6) return true
      }
    }
    return false
}

/** IGNORE ELEVATED POSITION (Infernal Bomb, Gas Bombs; Heretic Legions p.12, p.16, Naval Raiders p.34): the attack does not get the Elevated Position modifier. */
internal fun ignoresElevated(w: WeaponDef) = w.effects.any { it.stat == Stat.IGNORE_ELEVATED }

/**
 * The weapon as model [a] carries it. Undying Fire (Apollyon's Ember, Wrath p.38): all the wearer's Melee Attacks have FIRE.
 * AMMUNITION (Rulebook p.24): a Ranged Weapon loaded with Incendiary Ammunition (p.40, AMMUNITION (FIRE)) has FIRE until the end of the game, for every rule
 * (Undead Fortitude, elemental guards, Exterminans Omnium, the extra Blood Marker). A weapon that already has FIRE is returned unchanged.
 */
internal fun GameState.carried(a: ModelState, w: WeaponDef): WeaponDef {
    if ("FIRE" in w.tags) return w
    val fire = when (w.kind) {
        WeaponKind.MELEE -> data.gearOf(a.def).any { it.id == "apollyons-ember" }
        WeaponKind.RANGED -> data.gearOf(a.def).any { "INCENDIARY" in it.tags && a.def.ammoOn[it.id] == w.id }
    }
    return if (fire) w.copy(tags = w.tags + "FIRE") else w
}

/** `infernoPaid`: the Sin Markers paid for a Burning Inferno (its AP and IGNORE ARMOUR depend on them); the cast being resolved by default, any number for a preview. `infernoDirectHit`: `t` is the model the Burning Inferno hits directly (Court p.11: only that model gets IGNORE ARMOUR at 3 markers); the Infernal Bomb's direct hit is told the same way. `blastAt`: the point the blast goes off at, when `t` may be a model caught in it; null (no blast being resolved) means `t` is the target. */
fun GameState.attackContext(a: ModelState, weapon: WeaponDef, t: ModelState, aPos: Pos = a.pos, tPos: Pos = t.pos, charged: Boolean = a.chargedThisTurn, dive: Boolean = a.divingBonus && weapon.kind == WeaponKind.MELEE, infernoPaid: Int = infernoCost, infernoDirectHit: Boolean = t.id == infernoDirect, blastAt: Pt? = blastPoint): AttackContext {
    val w = carried(a, weapon)
    val ranged = w.kind == WeaponKind.RANGED
    val battery = batteryOf(w)   // SIM-25: range, Line of Sight and Cover are taken from the gun, not from the model firing it
    val long = ranged && w.range != null && (if (battery != null) batteryGap(battery, t, tPos) else gapIn(a, aPos, t, tPos)) * 2 > w.range
    val elevated = ranged && standing(aPos, a) + elevBonus(a) - standing(tPos, t) >= 3
    val parts = buildList<Pair<String, Int>> {
        if (!ranged && a.id == active?.id && act.bloodFrenzy) add(Tr.t("mod.rule_of", "rule" to Names.heading("Blood Frenzy"), "of" to Names.rule("Shark Tooth Talisman")) to 1)
        if (lustfulPenalty(a) != 0) add(Tr.t("preview.a_and_its_friends_outnumber", "model" to Names.modelNamed("Yoke Fiend"), "rule2" to Names.rule("Lustful")) to -1)
        if (leechPenalty(a) != 0) add(Tr.t("preview.a_touches_the_same_terrain", "rule" to Names.rule("Leeching Presence"), "model2" to Names.modelNamed("Desecrated Saint")) to -1)
        // Slothful (Sloth, p.39): +1 DICE on Melee and Ranged Attacks against a target that has Activated this Turn.
        if ("slothful" in a.def.abilities && t.activated) add(Tr.t("mod.target_activated", "rule" to Names.rule("Slothful")) to 1)
        // Tawdry Finery, Most Conspicuous (Gluttony, p.35): -1 DICE on Ranged Attacks against a friend of the wearer within 3" of it (the wearer itself is not counted, as with Queen's Bones).
        if (ranged && models.any { it.side == t.side && it.id != t.id && it.onTable && it.alive && withinAt(it, it.pos, t, tPos, 3) && data.gearOf(it.def).any { g -> g.id == "tawdry-finery" } }) add(Tr.t("mod.target_near_one", "rule" to Names.rule("Tawdry Finery"), "r" to 3) to -1)
        // Petty Noble (Envy, p.28): +1 DICE on attacks by a Hell Knight holding 3 or more Sin Markers.
        if ("petty-noble" in a.def.abilities && a.sin >= 3) add(Tr.t("preview.or_more_sin_markers", "rule" to Names.rule("Petty Noble")) to 1)
        // Greedy (Greed, p.20): -1 DICE on every attack while another friendly model is within 3".
        if ("greedy" in a.def.abilities && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && withinAt(it, it.pos, a, aPos, 3) }) add(Tr.t("mod.friend_within", "rule" to Names.rule("Greedy"), "r" to 3) to -1)
        // Queen's Bones (Greed, p.23): +1 DICE against a model worth the Weregild Threshold or more, from a model within 1" of a carrier.
        if (aboveThreshold(t) && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && "queens-bones" in it.def.gear && near(it, a) }) add(Tr.t("mod.target_worth", "item" to Names.rule("Queen's Bones"), "rule" to Names.heading("Indentured Computation"), "n" to thresholdFor(t)) to 1)
        if (!ranged) {
            if (wrathAura(a) != 0) add(Tr.t("mod.model_within", "rule" to Names.rule("Seething Heat"), "model" to Names.modelNamed("Desecrated Saint"), "r" to AuraRadius.WRATH) to wrathAura(a))
            if (gloryLost(a) != 0) add(Tr.t("mod.glory_lost", "rule" to Names.rule("Glory Lost"), "model" to Names.modelNamed("Yoke Fiend"), "n" to 3) to gloryLost(a))
            if (a.id == active?.id && act.snapTarget == t.id) add(Tr.t("mod.snap_shut", "weapon" to Names.weaponNamed("Jaws of Iron")) to 1)
        }
        if (!ranged && "chewa" in a.def.abilities) {
            val friends = models.count { it.side == a.side && it.id != a.id && it.onTable && withinAt(it, it.pos, t, tPos, 1) }
            if (friends > 0) add(Tr.n("mod.chewa", minOf(2, friends), "rule" to Names.rule("Chewa"), "r" to 1) to minOf(2, friends))
        }
        if (!ranged && t.id == retreatingId && "hit-and-run" in t.def.abilities) add(Tr.t("mod.target_retreats", "rule" to Names.rule("Hit & Run Tactics")) to -1)
        campaignParts(a, w, t, aPos).forEach { add(it) }
        if (t === dragon && onBack(aPos, a)) add(Tr.t("mod.dragon_back", "rule" to Names.rule("Living Battlefield")) to 1)   // Rulebook p.87
        if (ranged && a.id == active?.id && act.aimed) add(Names.rule("Aim ACTION") to 2)
        // Swathed in Smoke (Smokescreen, Rulebook p.73): -1 DICE when the Line of Sight crosses the quarter in smoke
        if (ranged) smokePenalty(a, aPos, t, tPos, battery).let { if (it != 0) add(Names.rule("Smokescreen") to it) }
        // Silent (Silenced Pistol, Rulebook p.35): +1 DICE when the attacker touches a terrain piece at least 1/2" tall that lies between it and the target: the test for its own cover
        if (w.id == "silenced-pistol" && inCover(t, a, tPos, aPos)) add(Tr.t("mod.behind_terrain", "rule" to Names.heading("Silent"), "weapon" to Names.weaponNamed("Silenced Pistol")) to 1)
        // Stealth Generator (Death Commando, Heretic Legions p.9): -1 DICE to Ranged Attacks that target it
        if (ranged && "stealth-generator" in t.def.abilities) add(Tr.t("mod.rule_of", "rule" to Names.rule("Stealth Generator"), "of" to Names.modelNamed("Death Commando")) to -1)
        // Sinister Whispers (Urn of the Bitter Ashes, Dirge of the Lost Hegemon p.18): -1 DICE to Ranged Attacks against the bearer or a model within 3" of it
        if (ranged && urnWhispers(t, tPos)) add(Tr.t("mod.rule_of", "rule" to Names.heading("Sinister Whispers"), "of" to Names.rule("Urn of the Bitter Ashes")) to -1)
        // Tapeworm Throng (Grail Strain, Black Grail p.13): -1 DICE to Ranged Attacks from within Short Range, unless the shooter has NEGATE FEAR
        if (ranged && !long && "tapeworm-throng" in t.def.abilities && !negates(a, "FEAR")) add(Tr.t("mod.short_range", "rule" to Names.rule("Tapeworm Throng")) to -1)
        // Tapeworm Throng Favoured (Blessings of Beelzebub, Rulebook p.68): another -1 DICE at Long Range, unless the attack ignores it
        if (ranged && long && a.sacrament != "guided" && !negates(a, "FEAR") && favoured(t, "tapeworm-throng") && w.effects.none { it.stat == tc.engine.data.Stat.IGNORE_LONG_RANGE || it.stat == tc.engine.data.Stat.SHOTGUN })
            add(Names.heading("Tapeworm Throng Favoured") to -1)
        // Mist-Shrouded (Abyssal Commando, Naval Raiders p.23): the same -1 DICE
        if (ranged && "mist-shrouded" in t.def.abilities) add(Tr.t("mod.rule_of", "rule" to Names.rule("Mist-Shrouded"), "of" to Names.modelNamed("Abyssal Commando")) to -1)
        // Unholy Hymns (Chorister, Heretic Legions p.9): -1 DICE, as on every other Success Roll
        // Mounting Madness (Drowned Choir, Naval Raiders p.36): +4" while another friendly Chorister or the Leviathal Chorus is within 8"
        hymnsPenalty(a, aPos).let { if (it != 0) add(Tr.t("mod.enemy_model_within", "rule" to Names.rule("Unholy Hymns"), "model" to Names.modelNamed("Chorister"), "r" to AuraRadius.HYMNS) to it) }
        // A Wretched Chorus (Drowned Choir, p.36): Melee +1 DICE instead of +0 within 8" of a friendly Drowned Chorister or the Leviathal Chorus
        if (!ranged && wretchedChorus(a, aPos))
            add(Tr.t("mod.a_model_within", "rule" to Names.rule("A Wretched Chorus"), "model" to Names.modelNamed("Drowned Chorister"), "r" to AuraRadius.WRETCHED) to 1)
        // Feeding Frenzy (Leviathan Shoal, p.38): +1 DICE per model with BLOOD MARKERS within 1" of the attacker, up to +3
        if (!ranged && "feeding-frenzy" in a.def.abilities) {
            val n = models.count { it.id != a.id && it.onTable && it.status != Status.OUT && it.blood > 0 && near(it, a) }
            if (n > 0) add(Tr.n("mod.feeding_frenzy", n, "rule" to Names.rule("Feeding Frenzy"), "r" to 1) to minOf(3, n))
        }
        // Overwhelming Horde (Grail Thrall, Black Grail p.13): +1 DICE in melee per other friendly model within 3"
        if (!ranged && "overwhelming-horde" in a.def.abilities) {
            val n = models.count { it.id != a.id && it.side == a.side && it.onTable && it.alive && withinAt(it, it.pos, a, aPos, 3) }
            if (n > 0) add(Tr.n("mod.horde", n, "rule" to Names.rule("Overwhelming Horde"), "r" to 3) to n)
        }
        // Slow and Creeping (Trench Ghosts, Heretic Legions p.14): -1 DICE to attacks against an enemy that is making a Retreat
        if (t.id == retreatingId && "slow-and-creeping" in a.def.abilities) add(Tr.t("mod.target_retreats", "rule" to Names.rule("Slow and Creeping")) to -1)
        // Lightbringer Rifle, Pride Comes Before the Fall (Pride, p.18): +3 DICE against a target standing at least 2" higher than the shooter.
        if (w.id == "lightbringer-rifle" && standing(tPos, t) - standing(aPos, a) >= 2) add(Tr.t("mod.target_higher", "rule" to Names.heading("Pride Comes Before the Fall"), "r" to 2) to 3)
        // Elevated position (rulebook p.21): +1 DICE when the shooter's base is at least 3" higher than the target's.
        if (elevated && !ignoresElevated(w))
            if ("snipers-nest" in a.def.abilities) add(Tr.t("mod.elevated_iron_wall", "rule" to Names.rule("Sniper's Nest"), "r" to 3) to 2)
            else if ("marksmanship-iron-wall" in a.def.abilities) add(Tr.t("mod.elevated_iron_wall", "rule" to Names.rule("Marksmanship of the Iron Wall"), "r" to 3) to 2)
            else add(Tr.t("mod.elevated", "r" to 3) to 1)
        // Siege Jezzail Teams (Defenders of the Iron Wall): +1 DICE with a Siege Jezzail while a friendly model stands within 1" of the shooter.
        if (ranged && w.id == "siege-jezzail" && "siege-jezzail-teams" in a.def.abilities && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && near(it, a) }) add(Tr.t("mod.friend_within", "rule" to Names.rule("Siege Jezzail Teams"), "r" to 1) to 1)
    }
    val strike = infernalStrike(a, w, t, infernoDirectHit || blastAt == null)
    val regicide = !ranged && "regicidal" in a.def.abilities && "LEADER" in t.def.keywords
    val scoped = ranged && data.scopedRifle(a.def)?.id == w.id
    return AttackContext(
        attackerId = a.def.key, weaponId = if (battery != null) "grand-cannon" else w.id, defenderId = t.def.key,
        range = if (long && !(ranged && a.sacrament == "guided")) RangeBand.LONG else RangeBand.SHORT,
        // Cover (ranged) / Defended Obstacle (melee); Rampant Charge (Alba): IGNORE DEFENDED OBSTACLE
        targetInCover = ((if (battery != null) batteryCover(battery, t, tPos) else inCover(a, t, aPos, tPos)) || coverKeyword(t)) && !lightOfTheWorld(a, t, tPos) && "saintly-relic" !in t.def.gear && !(ranged && a.sacrament == "guided") && !(!ranged && ("rampant-charge" in a.def.abilities || "IGNORE DEFENDED OBSTACLE" in a.def.keywords)),
        targetDown = t.status == Status.DOWN, targetActivated = t.activated, attackerCharged = charged, divingCharge = dive,
        hitAdjust = parts.sumOf { it.second }, hitParts = parts, elevatedIgnored = elevated && ignoresElevated(w), critParts = critParts(a, w, t), armourNegated = lustNegates(t),
        targetLiving = "DEMONIC" !in t.def.keywords && "BLACK GRAIL" !in t.def.keywords, negateFearAura = !ranged && (onwardAura(a) || bagpipesAura(a)),
        profile = w.takeIf { battery == null && it.id !in data.weapons },
        enforceLoadout = battery == null && w.id != INFERNO_ATTACK && w.id != "fools-reward-attack" && w.id != TAIL_SWIPE && w.id != "de-coronate" && w.id != "hellfire-spit" && w.id != "divine-judgement" && w.id != GRIND_TO_DUST.id && w.id != GUT_BURST.id && w.id != SUCKED_DRY && !w.id.startsWith("martyrdom-blast"),
        offHand = a.id == active?.id && (if (resolvingFight) offHandNow else (offHandNow || fightOffHand(a, w))),
        forceArmourPiercing = (w.id == INFERNO_ATTACK && infernoPaid >= 2) || crushedPlate(a, w, t) || (!ranged && "greedy" in a.def.abilities && aboveThreshold(t)),
        fromItsBack = t === dragon && onBack(aPos, a), attackerFear = a.fearTurn == turn, defenderFear = t.fearTurn == turn,
        injParts = buildList {
            if (!ranged && "regicidal" in a.def.abilities && "ELITE" in t.def.keywords) add(Tr.t("mod.elite_target", "rule" to Names.rule("Regicidal")) to 1)   // campaign, Rulebook p.48
            if (!ranged && "close-quarters-combat" in a.def.abilities && touchesTerrain(aPos)) add(Tr.t("mod.touches_terrain", "rule" to Names.rule("Close Quarters Combat")) to 1)
            if ("abiotic-life" in t.def.abilities && (a.element == "GAS" || w.tags.any { it == "GAS" || it.startsWith("GAS ") })) add(Tr.t("mod.gas_attack", "rule" to Names.rule("Abiotic Life")) to -1)
            if (ranged && a.sacrament == "echo") add(Tr.t("mod.echo_sacrament") to 1)
            if (!ranged && t.side == a.side && "whip-of-god" in a.def.abilities) add(Tr.t("mod.friendly_target", "rule" to Names.rule("Whip of God")) to -1)
            if (!ranged && "gluttonous" in a.def.abilities && (t.status == Status.DOWN || t.def.baseMm < a.def.baseMm)) add(Tr.t("mod.target_down_or_smaller", "rule" to Names.rule("Gluttonous")) to 1)
            // Punishing Millstones (Procession p.11): +1 INJURY DICE in melee against a Down target, +2 with a Blessed Millstone (p.16)
            if (!ranged && t.status == Status.DOWN && "punishing-millstones" in a.def.abilities) add((if (crushing(a)) Tr.t("card.attacks.the_target_is_down", "rule" to Names.rule("Punishing Millstones"), "rule2" to Names.rule("Blessed Millstone")) else Tr.t("card.attacks.the_target_is_down_2", "rule" to Names.rule("Punishing Millstones"))) to (if (crushing(a)) 2 else 1))
            // Barbed Wire Banshee (Trench Ghosts, p.14): +1 INJURY DICE for enemy models within 8" of it; Semi-corporeal: -1 INJURY DICE from Ranged Attacks
            if (bansheeAura(t, tPos)) add(Tr.t("mod.banshee", "rule" to Names.rule("Barbed Wire Banshee"), "r" to AuraRadius.BANSHEE) to 1)
            // Undead Fortitude (Black Grail pp.10-15): -1 INJURY DICE unless FIRE; Corpulent (Amalgam, p.16): -2 INJURY DICE
            if (("undead-fortitude" in t.def.abilities || favoured(t, "hellfly-host")) && "FIRE" !in w.tags) add(Tr.t("mod.no_fire", "rule" to Names.rule("Undead Fortitude")) to -1)
            if ("corpulent" in t.def.abilities) add(Tr.t("mod.rule_of", "rule" to Names.rule("Corpulent"), "of" to Names.modelNamed("Amalgam")) to -2)
            if (hasKit(t, "trenchant-galero") && w.tags.any { it.startsWith("BLAST ") }) add(Tr.t("mod.rule_of", "rule" to Names.heading("Trenchant Defense"), "of" to Names.rule("Trenchant Galero")) to -1)   // Rulebook p.75
            if (ranged && "semi-corporeal" in t.def.abilities) add(Tr.t("mod.ranged_attack", "rule" to Names.rule("Semi-corporeal")) to -1)
            if (w.id == INFERNAL_BOMB && blastAt != null && ducks(t, blastAt)) add(Tr.t("card.attacks.duck_terrain") to -1)
            if (w.id == "herodic-hammer" && (ducatValue(t) ?: Int.MAX_VALUE) < (ducatValue(a) ?: 0)) add(Tr.t("mod.target_worth_less", "weapon" to Names.weaponNamed("Herodic Hammer"), "rule" to Names.heading("Beneath Me")) to 1)
            if (w.id == "de-coronate" && ("ELITE" in t.def.keywords || t.def.baseMm >= a.def.baseMm)) add(Tr.t("mod.target_elite_or_larger", "weapon" to Names.weaponNamed("De-Coronate")) to 2)
        },
        extraEffects = (if (strike) listOf(tc.engine.data.Effect(tc.engine.data.Stat.DEADLY)) else emptyList()) +
            (if (w.id == "lying-knife") mercurial?.effects ?: emptyList() else emptyList()) +
            (if (t.activated && (w.id == "desidian-matchlock" || w.id == "desidian-matchlock-melee")) listOf(tc.engine.data.Effect(tc.engine.data.Stat.INJ_MOD, 1)) else emptyList()) +
            (if (scoped) listOf(tc.engine.data.Effect(tc.engine.data.Stat.IGNORE_LONG_RANGE)) else emptyList()) +
            (if (regicide) listOf(tc.engine.data.Effect(tc.engine.data.Stat.INJ_MOD, 1)) else emptyList()),
        extraEffectsLabel = if (regicide) Tr.t("mod.leader_target", "rule" to Names.rule("Regicidal")) else if (strike) Names.heading("Infernal Strike") else if (scoped) Names.rule("Sniper Scope") else if (w.id.startsWith("desidian-matchlock")) Tr.t("mod.half_cocked", "rule" to Names.heading("Half-Cocked"), "weapon" to Names.weaponNamed("Desidian Matchlock")) else if (w.id == "lying-knife") Names.heading("Mercurial Blade") else "",
        forceIgnoreArmour = (w.id == INFERNO_ATTACK && infernoPaid >= 3 && infernoDirectHit) || (w.id == "iron-maiden-flail" && a.crushed),
    )
}

/** Light of the World (campaign, Rulebook p.48): the attacks of its warband on enemies within 6" of it have IGNORE COVER. */
private fun GameState.lightOfTheWorld(a: ModelState, t: ModelState, tPos: Pos) = t.side != a.side && models.any { it.side == a.side && it.onTable && it.alive && "light-of-the-world" in it.def.abilities && withinAt(t, tPos, it, it.pos, 6) }

/** Campaign: DICE an attack of [a] gets from its Injuries and Skills that depend on the battlefield or the hand (Rulebook pp.54, 56); the rest are effects of their rules. */
private fun GameState.campaignParts(a: ModelState, w: WeaponDef, t: ModelState, aPos: Pos): List<Pair<String, Int>> = buildList {
    if (a.shocked) add(Names.rule("Shell-shocked") to -1)
    if (w.kind != WeaponKind.MELEE) return@buildList
    // BLOCK as a Keyword of the model (Necromantic Ward, Rulebook p.46; Gluttony's Indolent Elites, Court p.33)
    if (a.chargedThisTurn && ("necromantic-ward" in t.def.abilities || indolent(t)) && data.weaponsOf(t.def).none { x -> x.effects.any { it.scope == tc.engine.data.Scope.DEFENDING && tc.engine.data.Cond.CHARGED in it.conditions } }) add(Tr.t("mod.block", "rule" to "BLOCK") to -1)
    // Patron Skills (Rulebook pp.49-50)
    if ("david-and-goliath" in a.def.abilities && t.def.baseMm >= 40) add(Tr.t("mod.large_base", "rule" to Names.rule("David and Goliath")) to 1)
    if ("janissary-training" in a.def.abilities && a.id == active?.id && act.chargedFirst) add(Tr.t("mod.first_charge", "rule" to Names.rule("Janissary Training")) to 1)
    if (championSecond) add(Tr.t("mod.second_attack", "rule" to Names.rule("Champion")) to -1)
    if ("close-quarters-combat" in a.def.abilities && touchesTerrain(aPos)) add(Tr.t("mod.touches_terrain", "rule" to Names.rule("Close Quarters Combat")) to 1)
    for (id in listOf("injury-hand-wound-main", "injury-hand-wound-off"))
        if (id in a.def.abilities && tc.engine.roster.Loadout.held(data, a.def, w.id, off = id.endsWith("off"))) add(Names.rule(data.rule(id).name) to -1)
}

/** Crushed Plate (Wrath, p.38): once the first Melee Attack of the Activation used the Ruinous Pernach, later ones at the same target have ARMOUR PIERCING. */
private fun GameState.crushedPlate(a: ModelState, w: WeaponDef, t: ModelState) =
    w.kind == WeaponKind.MELEE && a.id == active?.id && act.meleeAttacks > 0 && act.firstMelee == "ruinous-pernach" && act.firstMeleeTarget == t.id

/** Punt Gun, Overcharge (Trench Pilgrims): STRONG or in contact with a friendly model. */
fun GameState.canOvercharge(m: ModelState, w: WeaponDef) = (w.id == "punt-gun" || w.id == "anchorite-punt-gun") && (isStrong(m) || alliesOf(m).any { it.onTable && near(it, m) })
/** The Overcharged Punt Gun: BLAST 3" and RELOAD added (the resolver keeps reading the Punt Gun itself). */
fun overcharged(w: WeaponDef) = w.copy(tags = w.tags + listOf("BLAST 3", "RELOAD"))
/** Autocannon, Full Auto (Saint Methodius, Trench Pilgrims p.16): AUTOMATIC 3 becomes AUTOMATIC 5, with RISKY and RELOAD. */
fun fullAuto(w: WeaponDef) = w.copy(tags = w.tags.map { if (it.startsWith("AUTOMATIC")) "AUTOMATIC 5" else it } + listOf("RISKY", "RELOAD"))
/** Trench Mortar, High Trajectory (p.16): the target (model or point) cannot be within this many inches of the attacker (tag MIN-RANGE:n). */
fun minRange(w: WeaponDef): Double = w.tags.firstOrNull { it.startsWith("MIN-RANGE:") }?.substringAfter(':')?.toDoubleOrNull() ?: 0.0
/** Fiendbound Gatling Gun, Excruciate: the model must be STRONG or in contact with a friendly model. */
fun GameState.canExcruciate(m: ModelState, w: WeaponDef) = w.id == "fiendbound-gatling-gun" && (isStrong(m) || alliesOf(m).any { near(it, m) })

/** Cartridge of his Wrath Sacrament: BLAST 2" and SHRAPNEL on a Ranged Weapon without AUTOMATIC, BLAST, HEAVY or FLAMETHROWER. */
internal fun GameState.sacramentWeapon(m: ModelState, w: WeaponDef): WeaponDef =
    if (m.sacrament != "wrath" || w.kind != WeaponKind.RANGED || w.tags.any { it.startsWith("AUTOMATIC") || it.startsWith("BLAST") || it == "HEAVY" || it == "FLAMETHROWER" }) w
    else w.copy(tags = w.tags + listOf("BLAST 2", "SHRAPNEL"))

/**
 * APP-273: the friends of [m] that make a shot of [w] at [aimed] roll for Shooting into Melee (Rulebook p.20). None, so no D6, for the Dragon (Living
 * Battlefield, p.87), the Masterwork Jezzail (Enhanced Bullets, Sultanate p.7) and a target within 1" of the shooter (Vengeful Scripture, Mercenaries p.11).
 */
internal fun GameState.meleeRisk(m: ModelState, w: WeaponDef, aimed: ModelState): List<ModelState> =
    if (aimed === dragon || w.id == MASTERWORK_JEZZAIL || near(m, aimed)) emptyList() else alliesOf(m).filter { near(it, aimed) }

/** Those of [friends] that a shot of [w] straying on a 1-3 could go at: seen and in range (Rulebook p.20). */
internal fun GameState.strayOptions(m: ModelState, w: WeaponDef, friends: List<ModelState>): List<ModelState> =
    friends.filter { f -> shotSees(m, w, f) && (w.range == null || shotGap(m, w, f) <= w.range + Geometry.EPS) }

/**
 * Shooting into Melee (Rulebook p.20): who a Ranged Attack of [m] aimed at [aimed] goes at. Next to a friend of the shooter it rolls a D6: on a 1-3 the
 * SHOOTER picks another of its own models within 1" of the enemy that it can see and reach with this weapon; null when there is none (the attack is a
 * Failure). Every shot of an AUTOMATIC weapon rolls its own (p.24: steps 2 to 6 for each attack). The die is a roll of its own (APP-273).
 */
internal fun GameState.intoMelee(m: ModelState, w: WeaponDef, aimed: ModelState, rng: Rng): ModelState? {
    val friends = meleeRisk(m, w, aimed)
    if (friends.isEmpty()) {
        // Masterwork Jezzail, Enhanced Bullets (Sultanate p.7): no D6 to see if a friendly model is hit.
        if (w.id == MASTERWORK_JEZZAIL && aimed !== dragon && alliesOf(m).any { near(it, aimed) }) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.enhanced_bullets_no_roll_to"))
        return aimed
    }
    val die = d6(m.side, rng)
    val options = if (die > 3) emptyList() else strayOptions(m, w, friends)
    val (outcome, tone) = when {
        die > 3 -> "AT THE ENEMY" to Tone.GOOD
        options.isNotEmpty() -> "AT A FRIEND" to Tone.WARN
        else -> "NO TARGET: FAILS" to Tone.BAD
    }
    // `success`: the die lands on its own before the question of who takes the shot, and before the hit dice
    emit("SHOOTING INTO MELEE - ${aimed.def.name}", m, aimed, listOf(DiceStep("D6", listOf(die), listOf(true), 0, 0, die, outcome, tone)), outcome, tone, success = true, failed = die <= 3 && options.isEmpty())
    if (die > 3) return aimed
    if (options.isEmpty()) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.shot_into_melee_no_friendly")); return null }
    val pick = choosers[m.side]?.strayShot(this, m, w, aimed, options)?.takeIf { p -> options.any { it.id == p.id } }
        ?: options.minByOrNull { aiWorth(it) }!!
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.shot_into_melee_strays_must", "m" to name(m), "target" to name(pick)))
    return pick
}

/**
 * SIM-41 (Rulebook p.24): the enemy shot [shot] of an AUTOMATIC weapon goes at, after shots at [chosen], the last of them at [last]. The player chooses
 * when there is more than one; without an answer it stays on [last] while it stands, else goes to the nearest. Null: nobody is left to shoot.
 */
private fun GameState.laterTarget(m: ModelState, w: WeaponDef, last: ModelState, chosen: List<ModelState>, shot: Int, shots: Int): ModelState? {
    val legal = automaticTargets(m, w, chosen)
    val options = if (last.alive && last !in legal) listOf(last) + legal else legal
    val suggested = (if (last.alive) last else options.minByOrNull { apart(m, it) }) ?: return null
    if (options.size < 2) return suggested
    return choosers[m.side]?.automaticTarget(this, m, w, shot, shots, options, suggested)?.takeIf { it in options } ?: suggested
}

/** The Shoot ACTION with [w], whatever it is aimed at: what it leaves open for the rest of the Activation. */
internal fun GameState.countShot(m: ModelState, w: WeaponDef) {
    act.shot = true
    act.shootOpen = !act.shootOpen || !secondGun(m, w)   // the second weapon of an Additional Arm completes the Shoot ACTION
    act.shots++; act.lastShot = w.id
    if (!isAssault(w)) act.shotNonAssault = true
    if (isHeavy(m, w)) act.heavyShot = true
    if ("CONSUMABLE" in w.tags) m.usedUp += w.id
}

internal fun GameState.doShoot(m: ModelState, original: ModelState, w0: WeaponDef, rng: Rng, excruciate: Boolean = false) {
    val w = sacramentWeapon(m, w0)
    if (w !== w0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.cartridge_of_his_wrath_the", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
    countShot(m, w)
    // SIM-25: once per Turn, and the model "does not move as part of the same Activation", a STRONG one included (Sultanate p.21)
    val battery = batteryOf(w)
    if (battery != null && !battery.anyones) { battery.firedTurn = turn; act.heavyShot = true }
    if (w.id == "flame-cannon") { greekFire(m, original, w, rng); return }
    note(Tr.t(if (battery != null) "log.attacks.fires_the_battery" else "log.attacks.shoots_with", "m" to name(m), "original" to name(original), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v" to (inch(shotGap(m, w, original))), "v2" to (if (w.range != null) " " + Tr.t("log.attacks.of", "range" to w.range) else "")))
    val radius = blastRadius(w)
    // Fiendbound Gatling Gun - Excruciate, when the player said so: the attack gains AUTOMATIC 2 and RELOAD.
    if (excruciate) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.excruciates_the_gun_automatic_and", "m" to name(m)))
    val shots = if (excruciate) 2 else if (armRanged(m)) 1 else autoCount(w)
    var aimed = original
    val chosen = arrayListOf(original)   // every enemy targeted so far: the next must be within 6" of them all
    for (i in 0 until shots) {
        if (over || !m.alive) break
        if (i > 0) {
            val next = laterTarget(m, w, aimed, chosen, i + 1, shots) ?: break
            if (next !== aimed) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.automatic_next_target", "shot" to i + 1, "shots" to shots, "t" to name(next)))
            aimed = next
            if (next !in chosen) chosen += next
        }
        val tgt = intoMelee(m, w, aimed, rng)
        val hit = if (tgt == null) false else if (radius > 0) { blast(m, w, tgt, radius, rng); null } else resolveAttack(m, w, tgt, rng)
        if (hit == true && w.id == LOCUST_SPITTER) devouringSwarm(m, w, tgt!!, rng)
        if (hit == true && w.id == MASTERWORK_JEZZAIL) enhancedBullets(m, w, tgt!!, lastHitSum, rng)
        if (w.id == "ring-gun-40") coinSong.add(hit == true)
    }
    // Coin Song: both Ranged Attacks of a 40-Bore Ring Gun were a Success or Critical Success.
    if (w.id == "ring-gun-40") { if (coinSong.size >= 2 && coinSong.all { it }) { addBlessing(m); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.coin_song_gains_a_blessing", "m" to name(m), "blessing" to m.blessing)) }; coinSong.clear() }
    if (("RELOAD" in w.tags || excruciate) && !act.ended) { endAct(EndReason.RELOAD, if (excruciate && "RELOAD" !in w.tags) Tr.t("card.attacks.excruciate", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)) else w.name); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.must_reload_activation_ends", "m" to name(m))) }
}

/**
 * Masterwork Jezzail, Enhanced Bullets (Sultanate p.7): after the target's Injury Roll, a Success Roll over 7 makes an Injury Roll (no Success Roll,
 * no Critical dice) for the closest enemy within (roll - 7)" of the target with Line of Sight to it ([enhancedBulletsVictim], which the preview reads too).
 */
private fun GameState.enhancedBullets(a: ModelState, w: WeaponDef, t: ModelState, sum: Int, rng: Rng) {
    val v = enhancedBulletsVictim(a, t, sum) ?: return
    if (over || !v.alive) return
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.enhanced_bullets_the_roll_of", "sum" to sum, "v" to (sum - 7), "v2" to name(v)))
    resolveAttack(a, w, v, rng, skipHit = true)
}

/** The cells a Flame Cannon's stream crosses: a straight line from the attacker through the target, up to 12", stopped by a wall or a taller piece. */
fun GameState.flameLine(a: ModelState, t: ModelState): List<Pos> {
    val d = maxOf(1, cheb(a.pos, t.pos))   // a direction on the grid, not a measurement
    val reach = 12
    val end = Pos((a.pos.x + Math.round((t.pos.x - a.pos.x).toDouble() * reach / d)).toInt().coerceIn(0, board.width - 1),
                  (a.pos.y + Math.round((t.pos.y - a.pos.y).toDouble() * reach / d)).toInt().coerceIn(0, board.height - 1)).let { board.surface(it.x, it.y, standHeight(a.pos, a)) }
    val out = ArrayList<Pos>()
    for (c in board.line(a.pos, end).drop(1)) {
        if (board.at(c) == Terrain.WALL || board.heightAt(c) > standHeight(a.pos, a)) break
        out += c
    }
    return out
}

/** Models a Flame Cannon stream would hit: everything on the line (friend or foe), plus the attacker's friends within 1" of an enemy hit (1.1). */
fun GameState.greekFireVictims(a: ModelState, t: ModelState): List<ModelState> {
    val line = flameLine(a, t).toSet()
    val inLine = models.filter { it.onTable && it.id != a.id && it.pos in line }
    val enemiesHit = inLine.filter { it.side != a.side }
    val extra = models.filter { it.onTable && it.id != a.id && it.side == a.side && it !in inLine && enemiesHit.any { e -> near(e, it) } }
    return inLine + extra
}

/** Greek Fire: no Success Roll; every model the stream touches takes an Injury Roll. */
private fun GameState.greekFire(m: ModelState, t: ModelState, w: WeaponDef, rng: Rng) {
    note(Tr.t("log.attacks.shoots_with_of", "m" to name(m), "t" to name(t), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v" to (inch(apart(m, t))), "range" to w.range))
    val victims = greekFireVictims(m, t)
    if (victims.isEmpty()) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.the_stream_finds_nothing"))
    for (v in victims) if (!over && v.alive) { if (v.side == m.side) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.greek_fire_friendly_is_caught", "v" to name(v))); resolveAttack(m, w, v, rng, skipHit = true) }
}

/** Where the opponent drops a blast of [a] that scatters [dist]" from [from]: the visible point on that ring that hurts [a]'s side most (APP-7 G1 previews it). */
internal fun GameState.scatterLanding(a: ModelState, from: Pos, radius: Int, dist: Int, w: WeaponDef? = null): Pos? {
    return pointsAt(from, dist).maxByOrNull { p -> blastVictims(p, radius, a, w).sumOf { v -> if (v.side == a.side) aiWorth(v) else -aiWorth(v) } }
}

/** The points `dist` inches from the point `from` with a Line of Sight between the two. */
private fun GameState.pointsAt(from: Pos, dist: Int): List<Pos> =
    (-dist..dist).flatMap { dx -> (-dist..dist).map { dy -> board.surface(from.x + dx, from.y + dy, if (board.inBounds(from)) board.heightAt(from) else 0) } }
        .filter { cheb(it, from) == dist && board.inBounds(it) && board.at(it) != Terrain.WALL && pointSeesPoint(from, it) }

/**
 * Glorious Advance (Petals of Blood Roses, Court p.19): a Ranged Attack with BLAST that would hit a friendly DEMONIC model within 3" of a model with the Petals gets a new
 * target point 1D6" from the old one ([from]), chosen by the bearer's player; who is hit is then worked out from there. Without a point the attack is a miss. Once per
 * attack, before any Injury Roll; the defender's Petals come first. Null: no Petals, the BLAST lands where it was aimed.
 */
private fun GameState.gloriousAdvance(a: ModelState, w: WeaponDef, from: Pos, radius: Int, caught: List<ModelState>, rng: Rng): GameState.Petals? {
    if (w.kind != WeaponKind.RANGED) return null
    val saved = caught.filter { "DEMONIC" in it.def.keywords }.sortedBy { it.side == a.side }
    val (bearer, _) = saved.firstNotNullOfOrNull { d -> models.firstOrNull { it.side == d.side && it.onTable && "petals-of-blood-roses" in it.def.gear && within(it, d, 3) }?.let { it to d } } ?: return null
    val dist = d6(bearer.side, rng)
    val rule = Names.heading("Glorious Advance")
    val points = pointsAt(from, dist)
    if (points.isEmpty()) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.glorious_advance_miss", "rule" to rule, "m" to name(bearer), "n" to dist)); return GameState.Petals(null) }
    val best = points.maxBy { p -> blastVictims(p, radius, a).sumOf { v -> if (v.side == bearer.side) -aiWorth(v) else aiWorth(v) } }
    val card = CellCard(bearer, rule, Tr.t("card.attacks.glorious_advance", "n" to dist), points, best)
    val to = choosers[bearer.side]?.chooseCell(this, card)?.takeIf { it in points } ?: best
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.glorious_advance", "rule" to rule, "m" to name(bearer), "n" to dist, "x" to to.x, "y" to to.y))
    return GameState.Petals(to)
}

/** Models hit by a blast centred on `c`: everything within `radius` that sees it, plus the attacker's friends within 1" of an enemy hit. */
private fun GameState.blastVictims(c: Pos, radius: Int, a: ModelState, w: WeaponDef? = null): List<ModelState> = blastHits(c, radius, a, w = w).map { it.first }

/** [blastVictims] with the reason each model is hit: inside the radius (BLAST) or a friend of the attacker within 1" of an enemy hit (NEAR_FRIEND). */
internal fun GameState.blastHits(c: Pos, radius: Int, a: ModelState, target: ModelState? = null, w: WeaponDef? = null): List<Pair<ModelState, AreaRole>> {
    val through = w?.id == DEMONIC_AURA   // Deadly Light (Rulebook p.69): terrain in the way saves nobody
    // p.24: every model with a Line of Sight to the target (a model's body, or the 1mm point) within the radius, measured from the target's centre
    val inside = models.filter {
        it.onTable && blastReach(c, it, target) <= radius + Geometry.EPS && (through || if (target != null) it === target || sees(it, target) else pointSees(c, it))
    }
    val enemiesHit = inside.filter { it.side != a.side }
    val extra = models.filter { it.onTable && it.side == a.side && it !in inside && enemiesHit.any { e -> near(e, it) } }
    return inside.map { it to AreaRole.BLAST } + extra.map { it to AreaRole.NEAR_FRIEND }
}

/** How far a missed SCATTER attack moves: 7 minus the roll in inches (Rulebook p.27). */
private fun GameState.scatterInches() = (7 - lastHitSum).coerceAtLeast(1)

/** SCATTER (Rulebook p.27): a missed BLAST attack moves 7 minus the roll in inches from `from`; the opponent picks the direction (the visible point that hurts the attacker's side most). Null: no point, the attack misses. */
private fun GameState.scatterPoint(a: ModelState, w: WeaponDef, from: Pos, radius: Int): Pos? {
    val dist = scatterInches()
    val best = scatterLanding(a, from, radius, dist, w)
    if (best == null) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.scatter_finds_no_point_the")); return null }
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.scatters_to", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "dist" to dist, "bestX" to best.x, "bestY" to best.y))
    return best
}

/**
 * A BLAST weapon that is not a Grenade aimed at a point on the battlefield (Rulebook p.24, p.38). One Success Roll with no target's rules (no Cover,
 * no defender's Keywords); on a hit every model in the blast radius with Line of Sight to the point, and every friend of the shooter within 1" of an
 * enemy hit, takes an Injury Roll, none of them with the Critical dice (no model was the target). A miss with SCATTER moves the point. The M.U.R.A.D.
 * Bombard's Echoing Blast takes them all Down, unless a scattered point lands on a model's base (that model takes the DEADLY Injury Roll).
 */
internal fun GameState.doShootPoint(m: ModelState, at: Pos, w: WeaponDef, rng: Rng) {
    countShot(m, w)
    note(Tr.t("log.attacks.shoots_at_a_point_on", "m" to name(m), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "atX" to at.x, "atY" to at.y, "v" to (inch(toPoint(m, at))), "v2" to (if (w.range != null) " " + Tr.t("log.attacks.of", "range" to w.range) else "")))
    if (!blastAtPoint(m, at, w, blastRadius(w), rng)) return
    if ("RELOAD" in w.tags && !act.ended) { endAct(EndReason.RELOAD, w.name); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.must_reload_activation_ends", "m" to name(m))) }
}

/**
 * The attack of a BLAST aimed at a point, shared by a Shoot at a point ([doShootPoint]) and Burning Inferno cast at a point (RULES-15, Court p.11):
 * from the Success Roll to the Injury Rolls of the models caught, with `radius` the blast's inches. False when a FUMBLE ended it.
 */
internal fun GameState.blastAtPoint(m: ModelState, at: Pos, w: WeaponDef, radius: Int, rng: Rng): Boolean {
    scene.blastAt = null
    return oneAttack { blastAtPoint0(m, at, w, radius, pointContext(m, w, at), null, rng) }.also { blastClouds(m, scene.blastAt, radius, rng) }
}

/** SCENARIOS-23: an attack with any weapon on a marker at [at], which [ctx] describes and [title] names: true when it is a Success. With a BLAST weapon the models around are hit too. */
internal fun GameState.attackPoint(m: ModelState, at: Pos, w: WeaponDef, ctx: tc.engine.rules.AttackContext, title: String, rng: Rng): Boolean {
    pointHit = false; scene.blastAt = null
    val radius = if (w.kind == WeaponKind.RANGED) blastRadius(w) else 0
    oneAttack { blastAtPoint0(m, at, w, radius, ctx, title, rng) }
    val hit = pointHit
    blastClouds(m, scene.blastAt, radius, rng)
    return hit
}

private fun GameState.blastAtPoint0(m: ModelState, at: Pos, w: WeaponDef, radius: Int, ctx: tc.engine.rules.AttackContext, named: String?, rng: Rng): Boolean {
    val (resolved, _) = cache.get(ctx)
    val spec = resolved.spec
    val title = named ?: Tr.t("card.attacks.point", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "atX" to at.x, "atY" to at.y)
    var net = spec.hitNet
    rollNotes.clear()
    // The opponent may still spend the shooter's Blood Markers on the Success Roll; its prompt names the enemy closest to the point.
    val rep = enemiesOf(m).minByOrNull { toPoint(it, at) }
    val cap = if (rep == null) 0 else bloodSpendCap(m, w, rep, spec)
    if (rep != null && cap > 0) {
        val j = bloodSpent(rep.side, choosers[rep.side]?.spendOnAttackRoll(this, m, w, rep, resolved) ?: 0, cap)
        if (j > 0) { m.spendMarkers(j); net -= j; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.the_opposing_side_spends_of", "j" to j, "m" to name(m), "j" to j)); rollNote(Tr.t("log.attacks.blood_markers_spent_by_the"), m.def.name, -j) }
    }
    net = blackHeart(m, net, false, title)
    val acediaHit = acediaActive && m.id == active?.id
    if (acediaHit) { acediaActive = false; rollNote(Tr.t("log.attacks.the_hit_roll_is_an", "rule" to Names.rule("Charm of Acedia")), m.def.name, null) }
    if (!acediaHit) net = blessRoll(m, net, false, title)
    val taediumRisky = !acediaHit && taediumSwap(m, title, net, alreadyRisky = "RISKY" in w.tags)
    val rolled = if (acediaHit) null else successDice(m.side, net, rng)
    lastHitSum = rolled?.sum ?: 0
    val ok = rolled == null || SuccessRoll.classify(rolled.sum, spec.critAt) != RollResult.FAILURE
    pointHit = ok
    taediumOutcome(m, taediumRisky, ok)
    val steps = listOfNotNull(rolled?.let { successStep("HIT", net, it) })
    if ("FUMBLE" in w.tags && rolled != null && rolled.sum == 2) {
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.fumble_drops_the_at_its", "m" to name(m), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        emit(title, m, null, steps, "FUMBLE", Tone.BAD)
        applyHazardInjury(m, 0, rng, Tr.t("card.attacks.is_caught_by_its_own", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        checkElimination()
        return false
    }
    var direct: Pos? = null
    var victims: List<ModelState>
    if (ok) {
        emit(title, m, null, steps, "HIT", Tone.GOOD)
        victims = if (radius == 0) emptyList() else blastHits(at, radius, m, w = w).map { it.first }
        petals = gloriousAdvance(m, w, at, radius, victims, rng)
    } else {
        emit(title, m, null, steps, if ("SCATTER" in w.tags) "SCATTER" else "MISS", Tone.BAD)
        if ("RISKY" in w.tags && m.id == active?.id) { endAct(EndReason.RISKY_FAILED, "RISKY ${w.name}"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.risky_weapon_the_failed_success")) }
        else if (m.id == active?.id && lanxRisky(m)) lanxFail(m)
        val best = if ("SCATTER" in w.tags) scatterPoint(m, w, at, radius) else null
        if (radius == 0) victims = emptyList()
        else if (best == null) { if ("SCATTER" !in w.tags) note(Tr.t("log.attacks.s_misses_the_point", "m" to name(m), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name))); victims = emptyList() }
        else { victims = blastVictims(best, radius, m, w); direct = best }
    }
    val moved = petals.also { petals = null }
    if (moved != null) { direct = moved.to; victims = moved.to?.let { blastVictims(it, radius, m, w) }.orEmpty() }
    val landing = if (ok && moved == null) at else direct
    val mine = landing != null && leftAsMine(m, w, landing, victims)
    if (mine) victims = emptyList() else scene.blastAt = landing?.let { Pt.centreOf(it) }
    flight(m, at, landing, direct != null, victims, radius > 0)
    // APP-62: the shot is drawn once, here; the models it catches only react
    emitMotion(Motion.Strike(m.id, Motion.Strike.POINT, w.name, w.kind == WeaponKind.RANGED, if (mine) "MINE" else if (ok && moved == null) "HIT" else if (landing != null) "SCATTER" else "MISS", Status.ACTIVE, strikeFx(w), w.id, landedAt = landing ?: at))
    blastLanding = landing
    blastPoint = landing?.let { Pt.centreOf(it) }
    val directHit = direct?.let { d -> baseAt(Pt.centreOf(d)) { it in victims } }
    infernoDirect = directHit?.id ?: -1
    try {
        for (v in victims) if (!over && v.alive) {
            if (w.id == "murad-bombard" && v === directHit) resolveAttack(m, w, v, rng, skipHit = true, reactOnly = true)
            else if (w.id == "murad-bombard") { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.echoing_blast_is_thrown_down", "v" to name(v))); placeDown(v, rng) { creditKill(m, w, v, fell = true) } }
            else resolveAttack(m, w, v, rng, skipHit = true, reactOnly = true)
        }
    } finally { blastLanding = null; blastPoint = null; infernoDirect = -1 }
    return true
}

/** A BLAST attack: the Success Roll is made once; on a hit every model in the blast radius takes an Injury Roll. SCATTER turns a miss into a nearby blast. */
internal fun GameState.blast(a: ModelState, w: WeaponDef, t: ModelState, radius: Int, rng: Rng) {
    infernoDirect = t.id
    blastPoint = t.at
    scene.blastAt = null
    try { oneAttack { blastResolve(a, w, t, radius, rng) } } finally { infernoDirect = -1; blastPoint = null }
    blastClouds(a, scene.blastAt, radius, rng)      // SCENARIOS-28
}

private fun GameState.blastResolve(a: ModelState, w: WeaponDef, t: ModelState, radius: Int, rng: Rng) {
    if ("SCATTER" in w.tags) scatterRadius = radius
    val aimedAt = t.at
    val aimed = t.pos   // the scatter is measured from here, also when the target then slips away
    pendingSlip = -1; mineAnswer = null
    // who else a hit catches, worked out before the target's own roll: the hit may blow the target away (Mighty Explosion) or take it off the table
    val caught = blastHits(aimed, radius, a, target = t, w = w).map { it.first }.filter { it.id != t.id }
    blastCaught = caught + t; blastRadiusNow = radius
    val hit = try { resolveAttack(a, w, t, rng) } finally { scatterRadius = 0; blastCaught = emptyList() }
    val moved = petals.also { petals = null }
    val slips = pendingSlip == t.id
    pendingSlip = -1
    infernoDirect = -1
    var direct: Pos? = null
    var victims: List<ModelState>
    if (hit) { victims = caught; scene.blastAt = aimedAt }
    else if (moved != null || "SCATTER" in w.tags) {
        val best = if (moved != null) moved.to else scatterPoint(a, w, aimed, radius)
        if (slips) timeSlip(t, best, radius)
        if (best == null) return
        victims = blastVictims(best, radius, a, w)
        direct = best
        blastPoint = Pt.centreOf(best)
        if (leftAsMine(a, w, best, victims)) { mineAnswer = null; flight(a, aimed, best, true, emptyList(), true); return }
        mineAnswer = null; scene.blastAt = blastPoint
        flight(a, aimed, best, true, victims, true)
        // Court p.11: a scattered Burning Inferno counts as a direct hit on the model whose base the point lands on
        infernoDirect = baseAt(Pt.centreOf(best)) { it in victims }?.id ?: -1
    } else return
    blastLanding = direct
    val directHit = direct?.let { d -> baseAt(Pt.centreOf(d)) { it in victims } }
    try {
        for (v in victims) if (!over && v.alive) {
            if (w.id == "murad-bombard" && v === directHit) resolveAttack(a, w, v, rng, skipHit = true, reactOnly = true)
            else if (w.id == "murad-bombard") { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.echoing_blast_is_thrown_down", "v" to name(v))); placeDown(v, rng) { creditKill(a, w, v, fell = true) } }
            else resolveAttack(a, w, v, rng, skipHit = true, reactOnly = true)
        }
    } finally { blastLanding = null }
}

/** SIM-18: the active model `m` carries a Shark Tooth Talisman whose Blood Frenzy is unspent, not invoked yet and not kept this Activation. */
internal fun GameState.bloodFrenzyOpen(m: ModelState) =
    !act.bloodFrenzy && !act.frenzyDeclined && m.id == active?.id && "shark-tooth-talisman" in m.def.gear && "blood-frenzy" !in m.usedUp

/** One attack of a Fight ACTION made with [w], whatever it is aimed at. */
internal fun GameState.countFight(m: ModelState, w: WeaponDef) {
    act.fightWeapons += w.id
    // Annihilator: a Desecrated Saint takes one Fight ACTION per Melee Weapon it carries. Anyone else with a second weapon may use it in the
    // same Fight ACTION (the Off-Hand attack, -1 DICE): the ACTION is complete once two weapons have been used or none are left.
    act.fought = if ("annihilator" in m.def.abilities || armMelee(m)) meleeWeapons(m).size <= act.fightWeapons.size
        else act.fightWeapons.size >= 2 || fightWeapons(m).none { it.id != "trample" && copiesLeft(m, it) > 0 }
}

internal fun GameState.doFight(m: ModelState, t: ModelState, w: WeaponDef, rng: Rng) {
    if (w.id == "trample") {
        // an ACTION of its own: it ends an open Fight ACTION and takes no place in one
        act.trampled = true
        if (act.fightWeapons.isNotEmpty()) act.fought = true
        note(Tr.t("log.attacks.tramples", "m" to name(m), "t" to name(t)))
        resolvingFight = true
        try { doFightAttacks(m, t, w, rng) } finally { resolvingFight = false }
        return
    }
    // Blood Frenzy (Shark Tooth Talisman, Naval Raiders p.17): once per game, when a model within 1" has BLOOD MARKERS (Infection Markers do not count).
    // The AI invokes it at the first chance; a human player is asked (SIM-18), and keeping it is not asked again this Activation.
    if (bloodFrenzyOpen(m) && models.any { it.alive && it.onTable && it.blood > 0 && it.id != m.id && near(it, m) }) {
        if (choosers[m.side]?.bloodFrenzy(this, m, t, w) ?: true) {
            act.bloodFrenzy = true; m.usedUp += "blood-frenzy"; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.invokes_a_blood_frenzy_dice", "m" to name(m)))
        } else { act.frenzyDeclined = true; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.keeps_its_blood_frenzy_for", "m" to name(m))) }
    }
    val off = fightOffHand(m, w)
    if (w.id == "de-coronate") m.usedUp += "usurpers-saw-wire"
    countFight(m, w)
    if (act.fought) act.harrowFoes = emptySet()       // and so is the second one of a Harrowing Assault
    if (w.id == "de-coronate") act.fought = true      // it takes the place of every Melee Weapon: the Fight ACTION is complete
    note(Tr.t("log.attacks.fights_with", "m" to name(m), "t" to name(t), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v" to (if (off) " " + Tr.t("log.attacks.off_hand_dice") else "")))
    offHandNow = off
    resolvingFight = true
    try { doFightAttacks(m, t, w, rng) } finally { offHandNow = false; resolvingFight = false }
    act.suckOpen = hasKit(m, "armour-of-the-fly")
}

/** Makes the Melee Attacks of one weapon: [once], or X of them with CLEAVE X; the second has -1 DICE when the CLEAVE is a Champion's (campaign, Rulebook p.56). */
internal inline fun GameState.cleave(m: ModelState, w: WeaponDef, once: Boolean = false, attack: () -> Unit) {
    embraced = -1; embraceHits = 0
    repeat(if (once || w.kind == WeaponKind.RANGED) 1 else cleaveCount(w, m)) { i ->
        championSecond = i > 0 && tc.engine.data.CHAMPION_CLEAVE in w.tags
        try { attack() } finally { championSecond = false }
    }
}

private fun GameState.doFightAttacks(m: ModelState, t: ModelState, w: WeaponDef, rng: Rng) {
    val dive = m.divingBonus          // only the next melee attack gets the Diving Charge die
    m.divingBonus = false
    var first = true
    if (w.id == "tenderiser-maul") {
        // Swinging Blow: one Melee Attack against each enemy within 1", the chosen target first.
        val targets = swingTargets(m, t)
        for (v in targets) if (!over && v.alive && m.alive && near(m, v)) resolveAttack(m, w, v, rng)
        return
    }
    cleave(m, w, armMelee(m)) {
        if (!over && t.alive && (m.inside || near(m, t))) resolveAttack(m, w, t, rng, dive && first)
        first = false
    }
}

/**
 * Power of the Black Grail (Black Grail Shield, p.8): a Success Roll for the model a Ranged Attack targets, before the attack's own. A Success gives the
 * attack -2 DICE; a Critical Success makes it a Failure.
 */
private fun GameState.grailPower(t: ModelState, rng: Rng): RollResult {
    rollNotes.clear()
    val what = "POWER OF THE BLACK GRAIL"
    val dice = blessRoll(t, testDice(t, 0, false, what), false, what)
    val rolled = successDice(t.side, dice, rng)
    val r = SuccessRoll.classify(rolled.sum)
    emit("$what - ${t.def.name}", t, null, listOf(successStep("SHIELD", dice, rolled)),
        when (r) { RollResult.CRITICAL -> "THE ATTACK FAILS"; RollResult.SUCCESS -> "-2 DICE TO THE ATTACK"; else -> "NO EFFECT" }, if (r == RollResult.FAILURE) Tone.BAD else Tone.GOOD)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.power_of_the_black_grail", "v" to (when (r) { RollResult.CRITICAL -> Tr.t("log.attacks.the_attack_on_fails", "t" to name(t)); RollResult.SUCCESS -> Tr.t("log.attacks.dice_to_the_attack_on", "t" to name(t)); else -> Tr.t("log.attacks.no_effect") })))
    return r
}

/** Self Sacrifice by default: up to the target's Bloodbath when that is in reach, and otherwise while the shooter keeps 3 markers or fewer and the target is worth as much as it is. */
fun GameState.autoSacrifice(a: ModelState, t: ModelState, max: Int): Int {
    val brink = bloodbathCost(t, a, null) - t.markers
    val safe = if (aiWorth(t) >= aiWorth(a)) (3 - a.markers).coerceIn(0, max) else 0
    return if (brink in 1..max && a.markers + brink <= 4) maxOf(brink, safe) else safe
}

/** Meat Shield: the AI lets a Wretched take the hit when the shielded model is worth more. */
fun GameState.autoMeatShield(target: ModelState, wretched: ModelState) = aiWorth(target) > aiWorth(wretched)
/** Attacks that hit several models at once cannot be passed to a Wretched (BLAST, Flame Cannon). */
private fun GameState.hitsMany(w: WeaponDef) = blastRadius(w) > 0 || w.id == "flame-cannon" || w.id == GUT_BURST.id || w.id.startsWith("martyrdom-blast")

/** Usurper's Saw-Wire, De-Coronate: the Melee Attack the carrier may make once per game in place of a Melee Weapon. */
internal fun GameState.deCoronate(m: ModelState): List<WeaponDef> =
    if (m.def.melee != null && data.gearOf(m.def).any { it.id == "usurpers-saw-wire" } && "usurpers-saw-wire" !in m.usedUp && (m.id != active?.id || act.fightWeapons.isEmpty())) listOf(data.weapon("de-coronate")) else emptyList()

fun GameState.bloodbathCost(t: ModelState, attacker: ModelState? = null, w: WeaponDef? = null): Int {
    val base = if (t.status == Status.DOWN || (attacker != null && concentrated(attacker, t))) 3 else 6
    val pills = if (t.def.baseMm <= 32 && data.gearOf(t.def).any { it.id == "martyrdom-pills" }) 1 else 0   // Martyrdom Pills: 1 less Blood Marker needed
    val almoner = if (attacker != null && "plague-almoner" in attacker.def.abilities) 1 else 0               // Plague Almoner (Plague Knight Rank, Black Grail p.11)
    // Sniper School, Special Assault Training (campaign, Rulebook p.49)
    // Feast on Disease (campaign, Rulebook p.45)
    val feast = if (attacker != null && w?.kind == WeaponKind.MELEE && t.infection > 0 && "feast-on-disease" in attacker.def.abilities) 1 else 0
    val trained = if (attacker != null && w != null && (if (w.kind == WeaponKind.RANGED) "sniper-school" else "special-assault-training") in attacker.def.abilities) 1 else 0
    return maxOf(2, base - pills - almoner - trained - feast)                                                                            // never below 2
}

/** Mendelist Chemicals (campaign, Rulebook p.49): the markers on [t] pay for a Bloodbath Roll only, never for INJURY DICE. */
fun GameState.bathOnly(t: ModelState) = "mendelist-chemicals" in t.def.abilities || "cockroach-vitality" in t.def.abilities

/** One attack. A Lying Knife first borrows a keyword (Mercurial Blade) from one Melee Weapon of its target. */
/** A devoured model attacking its captor: -3 DICE on its to-hit roll. */
internal const val DEVOURED_DICE = -3

/** Envious (Envy, p.28): Blood Markers cannot be spent for -DICE on a Yoke Fiend's Melee Attack while another friendly Yoke Fiend is within 1". */
internal fun GameState.envious(a: ModelState, w: WeaponDef) =
    w.kind == WeaponKind.MELEE && "envious" in a.def.abilities && models.any { it.id != a.id && it.side == a.side && it.onTable && it.alive && it.def.id.startsWith("yoke-fiend") && near(it, a) }

/**
 * How many of the attacker's Blood Markers the target's side may spend for -1 DICE each on this attack's to-hit roll (Spending Blood Markers, rulebook):
 * 0 when there is no roll, the target is a friend, the attacker holds none, Envious or Absolute Faith forbids it; at most 6. The resolver and the prompt both use it.
 */
fun GameState.bloodSpendCap(a: ModelState, w: WeaponDef, t: ModelState, spec: tc.engine.dice.AttackSpec): Int =
    if (a === dragon || spec.autoHit || t.side == a.side || a.markers <= 0 || envious(a, w) || ("absolute-faith" in a.def.abilities && w.kind == WeaponKind.RANGED)) 0 else minOf(6, a.markers)

/** Overindulgence (Gluttony, Court p.33): when [side] would spend Blood Markers next to enemy models it must spend as many as it can. It may still spend none (RULES-42). */
fun GameState.spendsAllOrNone(side: Int): Boolean = sideHas(side, "overindulgence")

/** The Blood Markers spent when [side] answers [asked] with up to [cap] allowed: with Overindulgence any answer above 0 is all of them. */
internal fun GameState.bloodSpent(side: Int, asked: Int, cap: Int): Int = if (asked > 0 && spendsAllOrNone(side)) cap else asked.coerceIn(0, cap)

/**
 * The ways [a]'s side may spend the markers on [t] for the Injury Roll of an attack with [w], none first: INJURY DICE, a Bloodbath Roll, or a Bloodbath Roll with INJURY DICE.
 * With Overindulgence (Court p.33) only none, all as INJURY DICE, or a Bloodbath Roll with all the rest as INJURY DICE.
 */
fun GameState.injurySpends(a: ModelState, t: ModelState, w: WeaponDef?): List<InjurySpend> = buildList {
    add(InjurySpend.NONE)
    val all = spendsAllOrNone(a.side)
    for (bath in listOf(false, true)) {
        val need = if (bath) bloodbathCost(t, a, w) else 0
        if (need > t.markers) continue
        val most = if (bathOnly(t)) 0 else t.markers - need
        for (k in (if (all) most else 0)..most) if (bath || k > 0) add(InjurySpend(k, bath))
    }
}

private fun GameState.devours(a: ModelState) = "DEMONIC" in a.def.keywords && sideHas(a.side, "omnia-devoranda")

private fun GameState.devourDownPays(a: ModelState, wasDown: Boolean) = wasDown && a.id == active?.id && !act.devoured && devours(a)

/** Omnia Devoranda (Gluttony, Court p.33): the first Melee Attack of an Activation at a model already Down places a Sin Marker, hit or miss. */
internal fun GameState.devourDown(a: ModelState, t: ModelState, wasDown: Boolean) {
    if (devourDownPays(a, wasDown)) {
        act.devoured = true; a.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.attacks_a_down_model_and", "a" to name(a), "sin" to a.sin, "rule" to Names.rule("Omnia Devoranda")))
    }
}

/** Omnia Devoranda: taking a model Down places a Sin Marker. */
internal fun GameState.devourTakenDown(a: ModelState, t: ModelState) {
    if (devours(a)) { a.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.took_down_and_gains_a", "a" to name(a), "t" to name(t), "sin" to a.sin, "rule" to Names.rule("Omnia Devoranda"))) }
}

/** The Sin Markers a Torture of [t] gives [m], on a success and on a miss (RULES-44): Gruesome Weight (Court p.9) and Omnia Devoranda (p.33), as `doSpecial` places them. */
internal fun GameState.tortureSin(m: ModelState, t: ModelState): Pair<Int, Int> {
    val down = t.status == Status.DOWN
    val miss = (if (gruesome(t)) 1 else 0) + (if (devourDownPays(m, down)) 1 else 0)
    return miss + 1 + (if (!down && devours(m)) 1 else 0) to miss
}

/** RULES-18: runs one attack (a BLAST resolves many Injury Rolls inside it); Blood Magic is decided once per attack, before its first Injury Roll (Court p.12). */
internal fun <T> GameState.oneAttack(block: () -> T): T {
    if (bloodMagicScope) return block()
    bloodMagicScope = true; bloodMagicCast = null
    try { return block() } finally { bloodMagicScope = false; bloodMagicCast = null }
}

internal fun GameState.resolveAttack(a: ModelState, w: WeaponDef, t: ModelState, rng: Rng, dive: Boolean = a.divingBonus && w.kind == WeaponKind.MELEE, skipHit: Boolean = false, forceCrit: Boolean = false, reactOnly: Boolean = false): Boolean =
    oneAttack { resolveAttackMercurial(a, w, t, rng, dive, skipHit, forceCrit, reactOnly) }

private fun GameState.resolveAttackMercurial(a: ModelState, w: WeaponDef, t: ModelState, rng: Rng, dive: Boolean, skipHit: Boolean, forceCrit: Boolean, reactOnly: Boolean): Boolean {
    if (w.id != "lying-knife" || shielding || mercurial != null || t.side == a.side) return resolveAttackCore(a, w, t, rng, dive, skipHit, forceCrit, reactOnly)
    val opts = mercurialOptions(t)
    val i = if (opts.isEmpty()) -1 else (choosers[a.side]?.mercurialBlade(this, a, t, opts.map { it.label }) ?: autoMercurial(opts)).coerceIn(-1, opts.size - 1)
    if (i < 0) return resolveAttackCore(a, w, t, rng, dive, skipHit, forceCrit, reactOnly)
    val pick = opts[i]
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.mercurial_blade_s_borrows_from", "a" to name(a), "label" to pick.label, "t" to name(t), "weapon" to Names.weaponNamed("Lying Knife")))
    mercurial = pick
    try { return resolveAttackCore(a, w.copy(tags = w.tags + pick.tags), t, rng, dive, skipHit, forceCrit, reactOnly) } finally { mercurial = null }
}

private fun GameState.resolveAttackCore(a: ModelState, w0: WeaponDef, t: ModelState, rng: Rng, dive: Boolean, skipHit: Boolean, forceCrit: Boolean, reactOnly: Boolean): Boolean {
    val outer = rollsSoFar.size
    if (dragon != null) dragonFight(a, t)
    if (w0.kind == WeaponKind.MELEE) crateStruck(t)
    try { return attackCore(a, w0, t, rng, dive, skipHit, forceCrit, reactOnly) } finally { while (rollsSoFar.size > outer) rollsSoFar.removeAt(rollsSoFar.lastIndex) }
}

/**
 * [a] took [t] Out of Action with [w]: its count of kills, what its rules give it for one, and the Glorious Deeds. [fell]: the attack took [t] Down beside a ledge
 * and the Fall killed it, which counts as the attacker's (RULES-30, Rulebook p.78), but not for Sharpshooter, as that page says.
 */
/** Spirit of the Beast (Bestial Skin Cloak, Rulebook p.70) is still unused this Turn. */
internal fun GameState.beastReady(m: ModelState) = "bestial-skin-cloak" in m.def.gear && m.beastTurn != turn

/**
 * Spirit of the Beast, on a Melee Attack: +1 DICE or +1 INJURY DICE, asked before the roll with what each does to the chances. The suggestion, the AI's:
 * whichever makes Down or worse likelier.
 */
private fun GameState.beastSpirit(a: ModelState, w: WeaponDef, t: ModelState, ctx: AttackContext): AttackContext {
    if (w.kind != WeaponKind.MELEE || t.side == a.side || !beastReady(a)) return ctx
    val rule = Names.heading("Spirit of the Beast")
    val hit = ctx.copy(hitAdjust = ctx.hitAdjust + 1, hitParts = ctx.hitParts + (rule to 1))
    val injury = ctx.copy(injParts = ctx.injParts + (rule to 1))
    fun odds(c: AttackContext) = cache.get(c).second
    fun line(key: String, c: AttackContext) = odds(c).let { Tr.t(key, "hit" to Tr.pct(it.pHit.toDouble(), 0), "down" to Tr.pct(it.pDownOrWorse.toDouble(), 0), "out" to Tr.pct(it.pOutOfAction.toDouble(), 0)) }
    val best = if (odds(injury).pDownOrWorse.toDouble() > odds(hit).pDownOrWorse.toDouble()) 1 else 0
    val card = ChoiceCard(rule, Tr.t("card.attacks.beast_ask", "m" to a.def.name, "t" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)),
        listOf(line("card.attacks.beast_hit", hit), line("card.attacks.beast_injury", injury), line("card.attacks.beast_keep", ctx)), best)
    val pick = choosers[a.side]?.choose(this, card) ?: best
    if (pick !in 0..1) return ctx
    a.beastTurn = turn
    note(tc.engine.play.LogText.DETAIL + Tr.t(if (pick == 0) "log.attacks.beast_hit" else "log.attacks.beast_injury", "rule" to rule, "m" to name(a)))
    return if (pick == 0) hit else injury
}

private fun GameState.creditKill(a: ModelState, w: WeaponDef, t: ModelState, bloodbath: Boolean = false, dive: Boolean = false, fell: Boolean = false) {
    a.kills++; a.valueTaken += cost(t)
    if (w.kind == WeaponKind.MELEE && t.side != a.side && a.alive && "blessed-murder" in a.def.abilities) addBlessing(a)   // campaign, Rulebook p.47
    a.killsThisActivation++
    if (t.side != a.side) a.enemyKills++
    if ("ELITE" in t.def.keywords) a.eliteKills++
    if (w.kind == WeaponKind.MELEE) a.meleeKillsThisTurn++
    if (w.kind == WeaponKind.MELEE && t.side != a.side) procesionKill(a, t)
    if (!fell) darkBlessing(t)
    // Chosen Sons (Leviathan Shoal): the first enemy an Anointed Heretic Raider takes Out of Action in melee gives it TOUGH for the rest of the game
    if (w.kind == WeaponKind.MELEE && t.side != a.side && "chosen-sons" in a.def.abilities && a.alive && "chosen-sons-used" !in a.usedUp) {
        a.usedUp += "chosen-sons-used"; a.def = data.model(a.def.key + "+tough").copy(name = a.def.name); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.gains_tough_for_the_rest", "a" to name(a), "rule" to Names.rule("Chosen Sons")))
    }
    if (w.kind == WeaponKind.MELEE && t.side == a.side && "whip-of-god" in a.def.abilities) { whipDice[a.side]++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.a_d_is_set_aside", "v" to whipDice[a.side], "rule" to Names.rule("Whip of God"))) }
    if (t.side == a.side || a.side == NEUTRAL) return
    if (dragon != null) dragonKill(a, w, t, fell)
    if (bloodbath && t.enemyKills > 0) deed(a.side, "Personal Revenge", a)
    if (a.startedActivationDown && a.id == active?.id) deed(a.side, "Resist and Bite", a)
    if (a.meleeKillsThisTurn >= 2) deed(a.side, "Lord of War", a)
    if (a.eliteKills >= 2) deed(a.side, "Elite Hunter", a)
    if (a.enemyKills >= 3) deed(a.side, "Reaper", a)
    if (dive && w.kind == WeaponKind.MELEE && !fell) deed(a.side, "Death From Above", a)   // p.78: when the Fall did it, the Melee Attack did not
    sceneKill(a, w, t, dive, fell)
    if (fell) sceneFall(t, fellFrom, a.side, a)
    // Sharpshooter (II, Rulebook p.80): the shooter, not the target, is in cover; Long Range on an ELITE target (scored where listed)
    if (w.kind == WeaponKind.RANGED && "ELITE" in t.def.keywords && !fell && attackContext(a, w, t, dive = dive).range == RangeBand.LONG && (inCover(t, a) || coverKeyword(a))) deed(a.side, "Sharpshooter", a)
    // The Other Dragon (VI, Rulebook p.88): an enemy with both ELITE and LEADER
    if ("ELITE" in t.def.keywords && isLeader(t)) deed(a.side, "The Other Dragon", a)
    // The Real Killer (IX, Rulebook p.93): the enemy stood on Dangerous or Difficult terrain (wire, rubble, water, fire)
    if (board.dangerous(t.pos) || board.isDifficult(t.pos)) deed(a.side, "The Real Killer", a)
}

/** How much a silver die (Luck of the Devil) on the to-hit roll of [spec] adds to the chance of taking the target Down or worse. */
private fun GameState.silverGain(spec: tc.engine.dice.AttackSpec): Double = cache.odds(spec.copy(hitSix = true)).pDownOrWorse.toDouble() - cache.odds(spec).pDownOrWorse.toDouble()

private fun GameState.attackCore(a: ModelState, w0: WeaponDef, t: ModelState, rng: Rng, dive: Boolean, skipHit: Boolean, forceCrit: Boolean, reactOnly: Boolean): Boolean {
    val taken = hitTaken; hitTaken = null
    val w = carried(a, w0)
    val attackCtx = attackContext(a, w, t, dive = dive).let { if (skipHit) it else beastSpirit(a, w, t, it) }
    if (w.kind == WeaponKind.MELEE && a.id == active?.id) {
        if (act.meleeAttacks == 0) { act.firstMelee = w.id; act.firstMeleeTarget = t.id }
        act.meleeAttacks++
    }
    val (resolved, odds0) = cache.get(attackCtx)
    val spec = resolved.spec
    val ownBase: () -> tc.engine.rules.Explanation = {
        val dist = inch(shotGap(a, w, t))
        val situation = buildList {
            add(Tr.t("card.attacks.attacks_with", "v" to a.def.name, "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
            if (w.kind == WeaponKind.RANGED) add(Tr.t("card.attacks.distance_of_the_weapon_s", "dist" to dist, "range" to w.range, "v" to (if (attackCtx.range == tc.engine.rules.RangeBand.LONG) Tr.t("card.attacks.long_range_beyond_half") else Tr.t("card.attacks.short_range"))))
            if (attackCtx.targetDown) add(Tr.t("card.attacks.the_target_was_down"))
            if (attackCtx.attackerCharged && w.kind == WeaponKind.MELEE) add(Tr.t("card.attacks.the_attacker_charged_this_activation"))
        }
        tc.engine.rules.Explain.attack("${Names.shown(w.name)}: ${Names.model(a.def)} → ${Names.model(t.def)}", situation, resolved, odds0)
    }
    // APP-209: a hit taken for another model was rolled against that one: its calculation goes with it
    val attackBase = if (taken?.stages?.isNotEmpty() != true) ownBase else { ->
        fun hit(s: tc.engine.rules.ExplainSection) = s.kind == tc.engine.rules.SectionKind.HIT || s.kind == tc.engine.rules.SectionKind.ROLL
        val e = ownBase(); val at = e.sections.indexOfFirst { hit(it) }.coerceAtLeast(0)
        e.copy(sections = e.sections.take(at) + taken.base().sections.filter { hit(it) } + e.sections.drop(at).filterNot { hit(it) })
    }
    val friendly = t.side == a.side
    val wasDown = t.status == Status.DOWN
    if (w.kind == WeaponKind.MELEE) devourDown(a, t, wasDown)
    val verb = if (w.kind == WeaponKind.RANGED) Tr.t("log.attacks.verb_shoots") else Tr.t("log.attacks.verb_strikes")
    val before = t.status

    // The defending side may spend the attacker's Blood Markers for -1 DICE on its to-hit roll.
    val grail = if (w.kind == WeaponKind.RANGED && !skipHit && t.alive && "black-grail-shield" in t.def.gear) grailPower(t, rng) else RollResult.FAILURE
    var hitNet = spec.hitNet
    rollNotes.clear()
    if (grail == RollResult.SUCCESS) { hitNet -= 2; rollNote(Tr.t("log.attacks.power_of_the_black_grail_2"), a.def.name, -2) }
    if (a.inside) { hitNet += DEVOURED_DICE; rollNote(Tr.t("log.attacks.devoured_attacking_its_captor"), a.def.name, DEVOURED_DICE) }
    if (envious(a, w) && a.blood > 0 && !spec.autoHit && !skipHit && !friendly) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.s_side_cannot_spend_s", "t" to name(t), "a" to name(a), "model" to Names.modelNamed("Yoke Fiend"), "rule2" to Names.rule("Envious")))
    val bloodCap = if (skipHit || grail == RollResult.CRITICAL) 0 else bloodSpendCap(a, w, t, spec)
    if (bloodCap > 0) {
        val j = bloodSpent(t.side, choosers[t.side]?.spendOnAttackRoll(this, a, w, t, resolved) ?: 0, bloodCap)
        if (j > 0) { a.spendMarkers(j); hitNet -= j; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.s_side_spends_of_s", "t" to name(t), "j" to j, "a" to name(a), "j" to j)); rollNote(Tr.t("log.attacks.blood_markers_spent_by_the"), a.def.name, -j) }
    }
    if (!spec.autoHit && !skipHit) hitNet = blackHeart(a, hitNet, false, "${w.name} -> ${t.def.name}")
    val acediaHit = !spec.autoHit && !skipHit && acediaActive && a.id == active?.id
    if (acediaHit) { acediaActive = false; rollNote(Tr.t("log.attacks.the_hit_roll_is_an", "rule" to Names.rule("Charm of Acedia")), a.def.name, null) }
    if (!spec.autoHit && !skipHit && !acediaHit) hitNet = blessRoll(a, hitNet, false, "${w.name} -> ${t.def.name}")
    // Taedium Operandi (Sloth, p.39): once per Activation a friendly DEMONIC model's Success Roll can become a Risky Success Roll for Sin Markers.
    val taediumRisky = !spec.autoHit && !skipHit && !acediaHit &&
        taediumSwap(a, "${w.name} -> ${t.def.name}", hitNet, alreadyRisky = "RISKY" in w.tags || (w.kind == WeaponKind.MELEE && data.gearOf(t.def).any { "TAKWIN BIRD" in it.tags }))
    val hitRolled = if (grail == RollResult.CRITICAL || spec.autoHit || acediaHit || skipHit) null else eyeOfGod(a, Tr.t("card.attacks.the_attack_on", "v" to t.def.name), hitNet, successDice(a.side, hitNet, rng) { silverGain(spec.copy(hitNet = hitNet)) }, "RISKY" in w.tags, rng)
    val roll = if (grail == RollResult.CRITICAL) RollResult.FAILURE else if (hitRolled == null) (if (forceCrit) RollResult.CRITICAL else RollResult.SUCCESS) else SuccessRoll.classify(hitRolled.sum, spec.critAt)
    taediumOutcome(a, taediumRisky, roll != RollResult.FAILURE)
    val title = "${w.name} -> ${t.def.name}"
    val hitStep = hitRolled?.let { successStep("HIT", hitNet, it) } ?: taken?.stages?.firstOrNull()?.step
    lastHitSum = hitRolled?.sum ?: 0
    if ("FUMBLE" in w.tags && hitRolled != null && hitRolled.sum == 2) {
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.fumble_drops_the_at_its_2", "a" to name(a), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        emit(title, a, t, listOfNotNull(hitStep), "FUMBLE", Tone.BAD, attackBase)
        applyHazardInjury(a, 0, rng, Tr.t("card.attacks.is_caught_by_its_own", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        checkElimination()
        return false
    }
    if (roll == RollResult.FAILURE) {
        note(Tr.t("log.attacks.with_miss", "a" to name(a), "verb" to verb, "t" to name(t), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        if (w.kind == WeaponKind.MELEE && a.id == active?.id && data.gearOf(t.def).any { "TAKWIN BIRD" in it.tags }) { endAct(EndReason.RISKY_FAILED, Names.rule("Takwin Anqa Bird")); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.the_failed_attack_was_a", "a" to name(a), "rule" to Names.rule("Takwin Anqa Bird"))) }
        if ("RISKY" in w.tags && a.id == active?.id) { endAct(EndReason.RISKY_FAILED, "RISKY ${w.name}"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.risky_weapon_the_failed_success")) }
        else if (a.id == active?.id && lanxRisky(a)) lanxFail(a)
        emit(title, a, t, listOfNotNull(hitStep), "MISS", Tone.BAD, attackBase)
        val slips = "time-slip" in t.def.abilities && !friendly
        val scatters = scatterRadius > 0 && "SCATTER" in w.tags
        // APP-42: the picture plays before [blastResolve] scatters the shot, so it asks for the same point here; APP-70: and whether the bomb stays there as a mine
        val landing = if (scatters) scatterLanding(a, t.pos, scatterRadius, scatterInches(), w) else null
        if (landing != null && w.id == INFERNAL_BOMB) mineAnswer = wouldLeaveMine(a, w, landing, blastVictims(landing, scatterRadius, a).filter { !slips || it !== t })
        emitMotion(Motion.Strike(a.id, t.id, w.name, w.kind == WeaponKind.RANGED, if (landing != null && mineAnswer == true) "MINE" else "MISS", before, strikeFx(w), w.id,
            landedAt = landing, origin = batteryOf(w)?.centre))
        // Sultanate p.13: against SCATTER the Assassin slips after the attack scatters and before who is hit is worked out ([blastResolve])
        if (slips) { if (scatters) pendingSlip = t.id else timeSlip(t) }
        return false
    }
    val critical = roll == RollResult.CRITICAL
    // APP-209: whatever is asked from here on comes after the hit has been seen
    val soFar = if (rollListener == null) null else RollSoFar(title, a, t, attackBase).also { r ->
        if (hitStep != null) r.stages += RollSoFar.Stage(hitStep, if (critical) "CRIT HIT" else "HIT", Tone.GOOD)
        r.shown = taken?.shown ?: 0; r.rolled = taken?.rolled ?: 0
        rollsSoFar += r
    }
    if (blastCaught.isNotEmpty() && !skipHit) gloriousAdvance(a, w, t.pos, blastRadiusNow, blastCaught, rng)?.let { p ->
        petals = p
        rollsSoFar.remove(soFar)
        note(Tr.t("log.attacks.with_hit_moved", "a" to name(a), "t" to name(t), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        emit(title, a, t, listOfNotNull(hitStep), "HIT", Tone.GOOD, attackBase, soFar = soFar)
        emitMotion(Motion.Strike(a.id, t.id, w.name, true, "MISS", before, strikeFx(w), w.id, landedAt = p.to, origin = batteryOf(w)?.centre))
        return false
    }
    // Meat Shield (Envy, p.29): a model within 1" of a friendly Wretched of the Court may say the Wretched takes the hit and make the Injury Roll for it instead (not against attacks that hit several models).
    if (!friendly && "meat-shield" in t.def.abilities && !shielding && !hitsMany(w)) {
        val wr = models.filter { it.side == t.side && it.id != t.id && it.onTable && it.alive && it.def.id.startsWith("wretched") && near(it, t) }.minByOrNull { aiWorth(it) }
        if (wr != null && (choosers[t.side]?.meatShield(this, t, wr, a) ?: autoMeatShield(t, wr))) {
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.takes_the_hit_meant_for", "wr" to name(wr), "t" to name(t), "rule" to Names.rule("Meat Shield")))
            shielding = true; hitTaken = soFar; rollsSoFar.remove(soFar)
            val sum = lastHitSum   // the Wretched's Injury Roll takes no Success Roll; keep this one for Enhanced Bullets
            try { return resolveAttackCore(a, w, wr, rng, dive, true, critical, reactOnly) } finally { shielding = false; lastHitSum = sum }
        }
    }
    // Bodyguard (Communicant, Trench Pilgrims): a friendly PILGRIM within 1" of the Communicant that is hit (not by an attack that hits several models) may have the
    // Communicant take the hit and make the Injury Roll in its place.
    // Corpse Guard (Black Grail p.12): the same for a friendly BLACK GRAIL model.
    // Secrets of Takwin (House of Wisdom p.22): the same for an Alchemist beside its Takwin Homunculus.
    val guard = if ("PILGRIM" in t.def.keywords) "bodyguard" else if ("BLACK GRAIL" in t.def.keywords) "bodyguard-grail" else if (hasKit(t, "secret-takwin")) "takwin" else null
    if (!friendly && guard != null && !shielding && !hitsMany(w)) {
        val bg = models.filter { it.side == t.side && it.id != t.id && it.onTable && it.alive && (guard in it.def.abilities || (guard == "takwin" && it.def.id == "takwin-homunculus")) && near(it, t) }.minByOrNull { aiWorth(it) }
        if (bg != null && (choosers[t.side]?.bodyguard(this, t, bg, a) ?: autoMeatShield(t, bg))) {
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.takes_the_hit_meant_for_2", "v" to (if (guard == "takwin") Tr.t("log.attacks.text", "rule" to Names.rule("Secrets of Takwin")) else Tr.t("log.attacks.text", "rule" to Names.rule("Bodyguard"))), "bg" to name(bg), "t" to name(t)))
            shielding = true; hitTaken = soFar; rollsSoFar.remove(soFar)
            val sum = lastHitSum
            try { return resolveAttackCore(a, w, bg, rng, dive, true, critical, reactOnly) } finally { shielding = false; lastHitSum = sum }
        }
    }
    if (a.id == active?.id && w.id == "jaws-of-iron") { act.snapTarget = t.id; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.snap_shut_dice_on_s", "a" to name(a), "t" to name(t))) }
    if (w.id == "iron-maiden-flail" && a.crushed) { a.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.crushed_inside_gains_a_sin", "a" to name(a), "sin" to a.sin)) }
    if (w.id == SUCKED_DRY) {   // no Injury Roll: 1 Blood Marker (Rulebook p.67)
        addBlood(t, 1, a)
        emit(title, a, t, listOfNotNull(hitStep), "HIT", Tone.GOOD, attackBase, soFar = soFar)
        return true
    }
    if (w.id == EMBRACE_ATTACK) {
        if (embraced == t.id) embraceHits++ else { embraced = t.id; embraceHits = 1 }
        if (embraceHits >= 4 && t.def.baseMm <= 32) {
            // Many-Legged Form (Rulebook p.68): the fourth hit takes it Out of Action; no Injury Roll, and nothing changes the result
            t.status = Status.OUT
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.glory.embraced", "rule" to Names.heading("Many-Legged Form"), "t" to name(t)))
            onOut(t); creditKill(a, w, t)
            emit(title, a, t, listOfNotNull(hitStep), "OUT_OF_ACTION", Tone.GOOD, attackBase, soFar = soFar)
            checkElimination()
            return true
        }
    }
    if (w.id == "tormentor-chain" && !friendly) {
        // Dragged Forwards (Rulebook p.36): no Injury Roll; 1 Blood Marker (+1 for SHRAPNEL), then a target on a 40mm base or smaller is dragged up to 12" in a
        // straight line, as close to the attacker as it gets (SIM-33: a forced move, so free strikes, Dangerous terrain and Falls; a Down model stays put, p.11).
        addBlood(t, 1, a); addBlood(t, 1, a)
        if (t.alive && t.onTable && !over && t.def.baseMm <= 40 && !staysDown(t)) {
            val moved = pullToward(t, a, 12, rng)
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.dragged_forwards_is_dragged_toward", "t" to name(t), "moved" to moved, "a" to name(a)))
        }
        emit(title, a, t, listOfNotNull(hitStep), "DRAGGED", Tone.GOOD, attackBase, soFar = soFar)
        return true
    }

    // Lance of Asmoday (Lust, p.27): Yours to Take drags the target up to D6" straight toward the attacker before the Injury Roll; New Sensations puts every enemy within 2" of the target Down on a Critical.
    if (w.id == "lance-of-asmoday" && !friendly && t.alive) {
        // SIM-33: a forced move through forcedPath; a Down target stays where it is (Rulebook p.11)
        if (t.onTable && !over && !staysDown(t)) {
            val moved = pullToward(t, a, d6(a.side, rng), rng)
            if (moved > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.yours_to_take_is_pulled", "t" to name(t), "moved" to moved, "a" to name(a)))
        }
        if (critical) for (v in models.filter { it.onTable && it.alive && it.side != a.side && within(it, t, 2) }) if (v.status != Status.DOWN) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.new_sensations_is_taken_down", "v" to name(v))); takeDown(v, rng) { creditKill(a, w, v, fell = true) } }
        if (!t.alive || over) return true
    }
    val bloodAtHit = t.blood
    // The attacking side may spend the target's Blood Markers for +INJURY DICE or a Bloodbath Roll.
    var spend = InjurySpend.NONE
    if (!friendly && t.markers > 0) {
        val q = choosers[a.side]?.spendOnInjury(this, a, w, t, resolved, critical) ?: InjurySpend.NONE
        val ways = injurySpends(a, t, w)
        // Overindulgence (Court p.33): an answer that would spend some of them spends all it can, the same way
        spend = ways.firstOrNull { it == q } ?: ways.firstOrNull { spendsAllOrNone(a.side) && q != InjurySpend.NONE && it != InjurySpend.NONE && it.bloodbath == q.bloodbath } ?: InjurySpend.NONE
    }
    val bloodbath = spend.bloodbath
    if (bloodbath || spend.extraDice > 0) {
        t.spendMarkers((if (bloodbath) bloodbathCost(t, a, w) else 0) + spend.extraDice)
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.spends_target_s_blood_markers", "v" to (if (bloodbath) Tr.t("log.attacks.bloodbath_roll") else ""), "v2" to (if (spend.extraDice > 0) " " + Tr.t("log.attacks.injury_dice", "extraDice" to spend.extraDice) else "")))
    }
    var dice = spec.injDice + (if (critical) spec.critBonus else 0) + spend.extraDice
    dice += elementalGuard(t, "FIRE" in w.tags || a.element == "FIRE", "GAS" in w.tags || a.element == "GAS").sumOf { (label, d) -> note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.s_injury_dice", "t" to name(t), "label" to label, "d" to d)); d }
    if ("SHRAPNEL" in w.tags && data.gearOf(t.def).any { "BALLISTIC BOX" in it.tags }) { dice -= 1; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.s_ballistic_box_armour_injury", "t" to name(t))) }
    var injMod = spec.injMod
    val headshot = w.kind == WeaponKind.RANGED && "headshot" in a.def.abilities   // campaign, Rulebook p.56
    if (critical && (headshot || "BULLS EYE" in w.tags || "LIQUID FIRE" in w.tags || w.id == "vengeful-scripture")) {
        // Bull's Eye (Sniper Rifle) and Liquid Fire (Incendiary Grenade): a Critical Success ignores armour.
        injMod = cache.get(attackContext(a, w, t, dive = dive).copy(forceIgnoreArmour = true)).first.spec.injMod
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.critical_hit_ignore_armour"))
    }
    // Surgical Strike (campaign, Rulebook p.56): once per Activation, used on the first Melee Attack whose Injury Roll it helps
    if (w.kind == WeaponKind.MELEE && !friendly && "surgical-strike" in a.def.abilities && a.id !in act.surgical) {
        val bare = cache.get(attackCtx.copy(forceIgnoreArmour = true)).first.spec.injMod
        if (bare > injMod) { injMod = bare; act.surgical += a.id; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.surgical_strike", "a" to name(a), "rule" to Names.rule("Surgical Strike"))) }
    }
    if (w.id == "vengeful-scripture") {
        // Unmaking: +1 INJURY MODIFIER per Blood Marker next to the target (counted before any are spent); a Critical Success adds +1 INJURY DICE and the same again.
        injMod += bloodAtHit * (if (critical) 2 else 1)
        if (critical) dice += 1
        if (bloodAtHit > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.unmaking_injury_modifier_from_blood", "v" to (bloodAtHit * (if (critical) 2 else 1)), "bloodAtHit" to bloodAtHit))
    }
    if (!friendly) {
        // Goetic Spells, paid in Sin Markers: Blood Magic (+1 INJURY DICE) and Blessing of the Serpent Moon (-1 modifier per 2 Sin Markers).
        // Blood Magic (Court p.12): cast before the attack's first Injury Roll (1 Sin Marker); +1 INJURY DICE on every Injury Roll of the attack, each model of a BLAST included.
        if ("blood-magic" in a.def.abilities && bloodMagicCast == null && "blood-magic" !in a.spellsCast) {
            // decided once, at the attack's first Injury Roll: with no Sin Marker then, it cannot be cast later in the same attack
            bloodMagicCast = spellBlood(a.side, a) >= 1 && (choosers[a.side]?.castBloodMagic(this, a, t, dice, injMod) ?: true) && payBlood(1, a.side, a, "Blood Magic")
            if (bloodMagicCast == true) {
                a.spellsCast += "blood-magic"
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.casts_injury_dice", "a" to name(a), "rule" to Names.rule("Blood Magic")))
            }
        }
        if (bloodMagicCast == true) dice += 1
        if ("blessing-serpent-moon" in t.def.abilities) {
            val room = maxOf(0, 3 + injMod)
            val pairs = minOf(3, room, spellBlood(t.side, t) / 2)
            if (pairs > 0 && payBlood(pairs * 2, t.side, t, choose = false)) {
                injMod -= pairs
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.casts_injury_modifier", "t" to name(t), "pairs" to pairs, "rule" to Names.rule("Blessing of the Serpent Moon")))
            }
        }
    }
    if (a.element == "SHRAPNEL" || w.tags.any { it == "SHRAPNEL" || it.startsWith("SHRAPNEL ") }) galeroBlessing(t)
    if (!friendly && t.blessing > 0) {
        val bl = (choosers[t.side]?.spendBlessingOnInjury(this, t, a, dice) ?: autoBlessingInjury(t, dice)).coerceIn(0, t.blessing)
        if (bl > 0) { t.blessing -= bl; dice -= bl; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.spends_blessing_marker_s_injury", "t" to name(t), "bl" to bl, "bl" to bl)) }
    }
    // Naamahrite Scourge, As the Tyrant Made Us (Lust, p.27): the target's player may add IGNORE ARMOUR to the Injury Roll (a Minor Hit then counts as No Effect); if not, the attacker gains a Sin Marker.
    var scourgeMinor = false
    if (w.id == "naamahrite-scourge" && !friendly) {
        val arm = Resolver.armourOf(data, t.def.key)
        if (choosers[t.side]?.scourgeIgnoreArmour(this, t, a, arm) ?: (arm <= 0)) {
            injMod = cache.get(attackCtx.copy(forceIgnoreArmour = true)).first.spec.injMod; scourgeMinor = true
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.as_the_tyrant_made_us", "t" to name(t)))
        } else { a.sin = minOf(6, a.sin + 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.as_the_tyrant_made_us_2", "a" to name(a), "sin" to a.sin)) }
    }
    fun injure() = Injury.rollDetailed(dice, bloodbath, rng, spec.deadly, spec.agonising, spec.melt, spec.slayer)
    val injRolled = injure().let { first -> if (crooked(a, Tr.t("card.rolls.injury_of"), first, Injury.classify(first.sum + injMod) <= InjuryOutcome.MINOR_HIT)) injure().also { crookedNote(a, it) } else first }
    val total = injRolled.sum + injMod
    val r = AttackResult(true, critical, total, Injury.classify(total))
    var outcome = r.outcome
    if (scourgeMinor && outcome == InjuryOutcome.MINOR_HIT) { outcome = InjuryOutcome.NO_EFFECT; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.the_minor_hit_counts_as")) }
    val injStep = injuryStep(dice, injMod, bloodbath, injRolled)
    if (soFar != null) { soFar.stages += RollSoFar.Stage(injStep, (if (critical) "CRIT HIT" else "HIT") + " - " + injStep.verdict, injStep.tone); injuryRolled?.invoke(soFar) }
    val bloodBefore = t.blood
    val infectionBefore = t.infection
    // INFECTION MARKERS (Rulebook p.26, keyword): the Injury Roll places Infection Markers instead of Blood Markers
    val infects = "INFECTION MARKERS" in w.tags || (w.id == "infested-rifle" && critical) || (w.kind == WeaponKind.MELEE && "infested-carcasses" in a.def.abilities)
    if (infects && "INFECTION MARKERS" !in w.tags) note(if (w.id == "infested-rifle") tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.semi_sentient_bullets_the_critical") else tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.infection_markers", "rule" to Names.rule("Infested Carcasses")))
    var spellLabel: String? = null
    if (!friendly && (outcome == InjuryOutcome.DOWN || outcome == InjuryOutcome.OUT_OF_ACTION) && "oracle-beast-cloak" in t.def.abilities &&
        t.oracleTurn != turn && "bestial-skin-cloak" !in t.def.gear && payBlood(3, t.side, t, choose = false)) {
        t.oracleTurn = turn; outcome = InjuryOutcome.NO_EFFECT; spellLabel = "ORACLE BEAST CLOAK: NO EFFECT"
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.casts_the_injury_is_negated", "t" to name(t), "rule" to Names.rule("Oracle Beast Cloak")))
    }
    if (outcome == InjuryOutcome.OUT_OF_ACTION && "GOLEM" in t.def.keywords && !bloodbath) {
        outcome = InjuryOutcome.DOWN; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.is_a_golem_out_of", "t" to name(t)))
    }
    if (r.outcome == InjuryOutcome.OUT_OF_ACTION && t.devoured != null) release(t, Tr.t("card.attacks.the_was_taken_out_of", "model" to Names.modelNamed("Sin Eater")))
    if (outcome == InjuryOutcome.OUT_OF_ACTION && w.id == DIVINE_JUDGEMENT.id) { outcome = InjuryOutcome.DOWN; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.divine_judgement_out_of_action")) }
    outcome = onTheWheel(t, outcome)
    if (outcome == InjuryOutcome.OUT_OF_ACTION && mementoMori(t)) { outcome = InjuryOutcome.NO_EFFECT; spellLabel = "MEMENTO MORI: NO EFFECT" }
    if (outcome == InjuryOutcome.OUT_OF_ACTION && resolved.targetHasTough && !t.toughUsed) {
        t.toughUsed = true; outcome = InjuryOutcome.DOWN
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.s_tough_turns_out_of", "t" to name(t)))
        outcome = toughSense(t, outcome)
    }
    if (t === dragon && outcome == InjuryOutcome.OUT_OF_ACTION) {
        val markers = scene.hunt.undying
        outcome = dragonOut(t, outcome, bloodbath, a)
        if (outcome != InjuryOutcome.OUT_OF_ACTION) spellLabel = if (scene.hunt.undying > markers) "UNDYING MARKER" else "UNDYING: OUT -> DOWN"
    }
    outcome = standfast(t, outcome)
    if (outcome == InjuryOutcome.MINOR_HIT && slothAura(t)) { outcome = InjuryOutcome.DOWN; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.aura_of_sloth_minor_hit")) }
    var stayUp = false
    if (outcome == InjuryOutcome.DOWN && "too-proud-to-fall" in t.def.abilities && t.alive && payBlood(2, t.side, t, choose = false)) {
        stayUp = true; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.casts_stays_standing", "t" to name(t), "rule" to Names.rule("Too Proud to Fall")))
    }
    if (!friendly && "DEMONIC" in a.def.keywords && sideHas(a.side, "exterminans-omnium") && (a.element == "FIRE" || w.tags.any { it == "FIRE" || it.startsWith("FIRE ") })) {
        a.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.a_fire_attack_makes_gain", "a" to name(a), "sin" to a.sin, "rule" to Names.rule("Exterminans Omnium")))
    }
    // Anti-Tank Hammer, Dangerous (Rulebook Battlekit): a Melee Attack whose Success Roll succeeds places 1 BLOOD MARKER on its wielder
    if (w.id == "anti-tank-hammer" && a.alive) { addBlood(a, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.dangerous_the_places_a_blood", "a" to name(a), "blood" to a.blood, "weapon" to Names.weaponNamed("Anti-Tank Hammer"))) }
    val doubled = spec.agonising || w.id == DEMONIC_AURA
    if (w.id == "assassins-dagger" && (outcome == InjuryOutcome.MINOR_HIT || outcome == InjuryOutcome.DOWN) && a.id == active?.id) act.slashed = true
    when (outcome) {
        InjuryOutcome.NO_EFFECT -> {}
        // Agonising Injuries (Torture Instrument) double the Blood Markers the roll causes; so does Deadly Light (Rulebook p.69)
        InjuryOutcome.MINOR_HIT -> placeMarkers(t, if (doubled) 2 else 1, a, infects)
        InjuryOutcome.DOWN -> { placeMarkers(t, (if (t.status == Status.DOWN) 2 else 1) * (if (doubled) 2 else 1), a, infects); if (!stayUp) t.status = Status.DOWN }
        InjuryOutcome.OUT_OF_ACTION -> {
            t.status = Status.OUT
            // Usurper's Saw-Wire, Bitterly Unsatisfying: taking an enemy Out of Action with De-Coronate places 2 Sin Markers next to the attacker.
            if (w.id == "de-coronate" && t.side != a.side) { a.sin = minOf(6, a.sin + 2); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.bitterly_unsatisfying_gains_sin_markers", "a" to name(a), "sin" to a.sin)) }
            onOut(t)   // friendly-fire losses also score for the opponent
            creditKill(a, w, t, bloodbath, dive)
        }
    }
    settleCrates()
    val markersPlaced = (t.blood - bloodBefore) + (t.infection - infectionBefore) > 0
    // Temporal Slipstream (Bow of Alamut, Sultanate p.18): after a shot that places Blood Markers the attacker may redeploy beside the target
    if (w.id == "bow-of-alamut" && a.id == active?.id && t.alive && t.blood > bloodBefore) act.slipTo = t.id
    // Beelzebub's Touch (Lord of Tumours, Black Grail p.10): a Melee Attack that places markers places 1 extra Infection Marker
    if (w.kind == WeaponKind.MELEE && markersPlaced && t.alive && "beelzebubs-touch" in a.def.abilities) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.text", "rule" to Names.rule("Beelzebub's Touch"))); addInfection(t, 1) }
    // Parasite Host (Corpse Guard, Black Grail p.12): its Melee Attack placing markers lets it remove 1 of its own (an Infection Marker first: it spreads)
    if (w.kind == WeaponKind.MELEE && markersPlaced && a.alive && "parasite-host" in a.def.abilities && a.markers > 0) {
        if (a.infection > 0) a.infection-- else a.blood--; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.removes_one_of_its_own", "a" to name(a), "rule" to Names.rule("Parasite Host")))
    }
    // Rune of Mammon (Coin Hammer, Avarice): an Injury Roll that placed Blood Markers gives the wielder a Blessing Marker
    if (w.id == "coin-hammer" && t.blood > bloodBefore && a.alive) { addBlessing(a); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.rune_of_mammon_gains_a", "a" to name(a), "blessing" to a.blessing)) }
    val newlyDown = outcome == InjuryOutcome.DOWN && !stayUp && !wasDown
    val stood = t.pos
    if (w.id == "tartarus-claws" && a.id == active?.id && a.harrowTurn != turn && (newlyDown || outcome == InjuryOutcome.OUT_OF_ACTION)) act.harrow = true
    if (newlyDown) devourTakenDown(a, t)
    if (!friendly && (newlyDown || outcome == InjuryOutcome.OUT_OF_ACTION) && sideHas(a.side, "potestas-negata"))
        models.filter { it.side == a.side && it.id != a.id && it.alive && "DEMONIC" in it.def.keywords && within(it, a, 6) }.forEach { it.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.gains_a_sin_marker", "it" to name(it), "sin" to it.sin, "rule" to Names.rule("Potestas Negata"))) }
    // Concentrated Attack (New Antioch p.6): only "earlier in the same joint Activation"
    fireteamOf(a)?.let { if (it == jointTeam) t.teamHits[it] = a.id }
    if (t.alive) for (kw in listOf("FIRE", "SHRAPNEL", "GAS")) {
        // FIRE / SHRAPNEL / GAS: one extra Blood Marker even when the Injury Roll has no effect. AMMUNITION (FIRE) lasts until the end of the game (p.24): `carried` has put FIRE on the weapon.
        if (a.element != kw && kw !in w.tags && w.tags.none { it == kw || it.startsWith("$kw ") }) continue
        if (kw == "FIRE" && "DEMONIC" in t.def.keywords) continue
        if (negates(t, kw) && !(kw == "FIRE" && "alchemical-fire" in a.def.gear)) continue
        if (infects) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.the_extra_marker_is_an", "kw" to kw)); addInfection(t, 1); continue }   // Rulebook p.26: INFECTION MARKERS instead of BLOOD MARKERS
        val before = t.blood; addBlood(t, 1, a)
        if (t.blood > before) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.blood_marker_on", "kw" to kw, "t" to name(t)))
    }
    if (t === dragon && t.alive) fireWithFire(a, w, t.blood - (if (scene.hunt.wiped) 0 else bloodBefore))
    // Found Guilty (Witchburner, Mercenaries p.10): after a Gavel of Justice or Divine Judgement Injury Roll, 1 extra Blood Marker on a model of a Fallen Warband
    if (t.alive && (w.id == "gavel-of-justice" || w.id == DIVINE_JUDGEMENT.id) && "found-guilty" in a.def.abilities && t.def.faction in FALLEN) {
        val before = t.blood; addBlood(t, 1, a)
        if (t.blood > before) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.blood_marker_on_2", "t" to name(t), "rule" to Names.rule("Found Guilty")))
    }
    // Repudiation of Sin (Penitent's Phylactery, Procession p.17): a Melee Attack against a HERETIC, THE COURT or BLACK GRAIL model places 1 extra Blood Marker after the Injury Roll
    if (t.alive && w.kind == WeaponKind.MELEE && "penitents-phylactery" in a.def.gear && t.def.keywords.any { it == "HERETIC" || it == "THE COURT" || it == "BLACK GRAIL" }) {
        val before = t.blood; addBlood(t, 1, a)
        if (t.blood > before) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.repudiation_of_sin_blood_marker", "t" to name(t)))
    }
    // Wounded Pride (Pride, p.19): Blood Markers an attack by a non-ELITE model places next to this model are placed next to the attacker too.
    if (!friendly && a.alive && t.blood > bloodBefore && "wounded-pride" in t.def.abilities && "ELITE" !in a.def.keywords) {
        val placed = t.blood - bloodBefore
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.lashes_back_and_places_blood", "t" to name(t), "placed" to placed, "a" to name(a), "rule" to Names.rule("Wounded Pride")))
        addBlood(a, placed, t)
    }
    // Lightbringer Rifle, Pride Comes Before the Fall (Pride, p.18): a Success or Critical Success makes a target within 2" of a ledge fall over the nearest one.
    if (w.id == "lightbringer-rifle" && roll != RollResult.FAILURE && t.alive && "FLYING" !in t.def.keywords) pushOverLedge(t, a.side, rng)
    if (w.kind == WeaponKind.MELEE && t.alive && t.blood > bloodBefore) {
        val placed = t.blood - bloodBefore
        if ("belly-of-the-beast" in t.def.abilities) { addBlood(a, 1, t); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.blood_marker_on_3", "a" to name(a), "rule" to Names.rule("Belly of the Beast"))) }
        if ("eater-of-the-flesh" in a.def.abilities && "DEMONIC" !in t.def.keywords && "BLACK GRAIL" !in t.def.keywords) {
            val eaten = if (presenceBlocks(a)) 0 else minOf(placed, a.blood); a.blood -= eaten
            if (eaten > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.removes_blood_marker_s", "a" to name(a), "eaten" to eaten, "rule" to Names.rule("Eater of the Flesh")))
        }
    }
    // Eater of the Flesh (Court p.33): "If the target model is taken Out of Action, remove up to 3 BLOOD MARKERS from the attacking model instead"
    if (outcome == InjuryOutcome.OUT_OF_ACTION && w.kind == WeaponKind.MELEE && "eater-of-the-flesh" in a.def.abilities && "DEMONIC" !in t.def.keywords && "BLACK GRAIL" !in t.def.keywords) {
        val eaten = if (presenceBlocks(a)) 0 else minOf(3, a.blood); a.blood -= eaten
        if (eaten > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.removes_blood_marker_s", "a" to name(a), "eaten" to eaten, "rule" to Names.rule("Eater of the Flesh")))
    }
    if (outcome == InjuryOutcome.OUT_OF_ACTION && w.kind == WeaponKind.MELEE && !friendly && "prize-specimens" in a.def.abilities && ("DEMONIC" in t.def.keywords || "BLACK GRAIL" in t.def.keywords)) {
        addBlessing(a); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.takes_out_of_action_in", "a" to name(a), "t" to name(t), "blessing" to a.blessing, "rule" to Names.rule("Prize Specimens")))
    }
    if (outcome == InjuryOutcome.OUT_OF_ACTION && "law-of-hell" in a.def.abilities && "ELITE" in t.def.keywords && t.side != a.side && a.alive) {
        a.status = Status.OUT; a.freed = true
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.has_won_its_freedom_and", "a" to name(a), "rule" to Names.rule("Law of Hell")))
    }
    // Self Sacrifice (Viscera Cannon, Black Grail p.9): up to 3 Blood Markers on the shooter, and as many Infection Markers on the target
    if (w.id == "viscera-cannon" && !friendly && t.alive && a.alive && !over) {
        val max = minOf(3, 6 - a.blood, 6 - t.infection)
        val n = if (max <= 0) 0 else (choosers[a.side]?.selfSacrifice(this, a, t, max) ?: autoSacrifice(a, t, max)).coerceIn(0, max)
        if (n > 0) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.self_sacrifice_takes_blood_marker", "a" to name(a), "n" to n)); val b = a.blood; addBlood(a, n); if (a.blood > b) addInfection(t, a.blood - b) }
    }
    if (t.alive && t.side != a.side && ((bloodBefore < 6 && t.blood >= 6) || (infectionBefore < 6 && t.infection >= 6))) deed(a.side, "Bloodletting", a)
    run {
        val toughNote = if (r.outcome == InjuryOutcome.OUT_OF_ACTION && outcome == InjuryOutcome.DOWN) "TOUGH: OUT -> DOWN" else null
        val label = spellLabel ?: toughNote ?: injStep.verdict
        val tone = when (outcome) { InjuryOutcome.DOWN -> Tone.WARN; InjuryOutcome.OUT_OF_ACTION -> Tone.BAD; else -> Tone.GOOD }
        emit(title, a, t, listOfNotNull(hitStep, injStep.copy(verdict = label, tone = tone)), (if (critical) "CRIT HIT" else "HIT") + " - " + label, tone, attackBase, soFar = soFar)
    }
    note(Tr.t("log.attacks.with_hit", "a" to name(a), "v" to (if (w.kind == WeaponKind.RANGED) Tr.t("log.attacks.verb_shoots") else Tr.t("log.attacks.verb_strikes")), "t" to name(t), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v2" to (if (r.critical) Tr.t("log.attacks.critical") + " " else ""), "v3" to (if (bloodbath) " " + Tr.t("log.attacks.bloodbath") else ""), "v4" to outcome.label()))
    if (t.id == active?.id && !t.alive) endAct(EndReason.OUT_OF_ACTION)
    if (outcome == InjuryOutcome.OUT_OF_ACTION) checkElimination()
    emitMotion(Motion.Strike(a.id, t.id, w.name, w.kind == WeaponKind.RANGED, when (outcome) {
        InjuryOutcome.NO_EFFECT -> "NO EFFECT"; InjuryOutcome.MINOR_HIT -> "MINOR HIT"; InjuryOutcome.DOWN -> "DOWN"; InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION"
    }, before, strikeFx(w).copy(reactOnly = reactOnly), w.id, landedAt = if (w.kind == WeaponKind.RANGED) blastLanding else null, origin = batteryOf(w)?.centre))
    // RULES-30: and so does the Fall of a model this attack takes Down beside a ledge (Rulebook p.23), unless the Lightbringer has already pushed it over one
    val rode = newlyDown && rides(t)
    if (newlyDown && t.status == Status.DOWN && t.pos == stood) ledgeCheck(t, rng) { creditKill(a, w, t, dive = dive, fell = true) }
    if (rode && !rides(t)) deed(a.side, "Off My Back", a)   // VI, Rulebook p.88
    // SIM-29: the blow-backs come after the blow has been shown, so the model is seen hit where it stood and then flying
    // Mighty Explosion (Infernal Bomb, Heretic Legions p.12, Naval Raiders p.34) and Choking Gas (Gas Bombs, Heretic Legions p.16): a model hit and not
    // taken Out of Action moves D3" in a straight line, even if Down: the model hit directly goes away from the attacker, one caught in the BLAST away
    // from the point (from the attacker when it stands right on that point). No Climb.
    if ((w.id == INFERNAL_BOMB || w.id == "gas-bombs") && t.alive && outcome != InjuryOutcome.OUT_OF_ACTION && !cannotBeMoved(t)) {
        val d = (d6(a.side, rng) + 1) / 2
        note(tc.engine.play.LogText.DETAIL + Tr.t(if (w.id == INFERNAL_BOMB) "log.attacks.mighty_explosion_is_blown_away" else "log.attacks.choking_gas_staggers", "t" to name(t), "d" to d))
        val p = blastPoint?.takeIf { t.id != infernoDirect && it != t.at }
        if (p == null) blowBack(t, a, d, rng) else blowBack(t, p, d, a.side, rng)
    }
    // Unstoppable Object (Sultanate Grand Cannon, Sultanate p.21 and the Glory Item): a model hit and not taken Out of Action makes a forced move D6" straight away
    if ((w.id == "grand-cannon" || w.id == "mobile-grand-cannon" || batteryOf(w) != null) && roll != RollResult.FAILURE && t.alive && outcome != InjuryOutcome.OUT_OF_ACTION && !cannotBeMoved(t) && !staysDown(t)) {
        val d = d6(a.side, rng); note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.unstoppable_object_is_thrown_back", "t" to name(t), "d" to d)); blowBack(t, a, d, rng)
    }
    // Disposable Rocket (Rulebook p.73): the same, blown D6"
    if (w.id == "rocket-propelled-grenade" && t.alive && outcome != InjuryOutcome.OUT_OF_ACTION && !cannotBeMoved(t) && !staysDown(t)) blowBack(t, a, d6(a.side, rng), rng)
    // Vivisector, Inflict Pain: a Critical Success that leaves a small (40mm or less), non-ARTIFICIAL target standing moves it D3" straight away as a retreat.
    if (w.id == "vivisector" && roll == RollResult.CRITICAL && t.alive && outcome != InjuryOutcome.OUT_OF_ACTION && t.def.baseMm <= 40 && "ARTIFICIAL" !in t.def.keywords && !cannotBeMoved(t) && !staysDown(t)) {
        val d = (d6(a.side, rng) + 1) / 2
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.inflict_pain_is_driven_back", "t" to name(t), "d" to d))
        blowBack(t, a, d, rng, inflictPain = true)
    }
    // Terrifying Hallucinations (Parasite Grenades, Black Grail p.8): after the Injury Roll the target can be moved up to 3" in a straight line
    if (w.id == "parasite-grenades" && t.alive && t.onTable && !over) forcedLine(a, t, 3, Names.heading("Terrifying Hallucinations"), rng)
    // Herodic Hammer, Press Down (Greed, p.23): a hit that leaves a small non-ELITE enemy (32mm or less) in the fight earns one more Melee Attack against it,
    // RULES-36: once all of the first is done (its log line, Strike and Fall); a target that fell out of reach is not struck again.
    if (w.id == "herodic-hammer" && !pressingDown && !friendly && roll != RollResult.FAILURE && a.alive && t.alive && "ELITE" !in t.def.keywords && t.def.baseMm <= 32 && !over && a.onTable && t.onTable && near(a, t)) {
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.press_down_swings_the_again", "a" to name(a), "t" to name(t), "weapon" to Names.weaponNamed("Herodic Hammer")))
        pressingDown = true
        try { resolveAttack(a, w, t, rng) } finally { pressingDown = false }
    }
    return true
}

/** The picture of an attack with [w]; APP-61: Burning Inferno's BLAST is as wide as the Sin Markers paid for it. */
private fun GameState.strikeFx(w: WeaponDef): StrikeFx = FxStyle.of(w).let { if (w.id == INFERNO_ATTACK) it.copy(area = infernoCost) else it }
