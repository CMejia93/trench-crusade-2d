package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.Effect
import tc.engine.dice.InjuryOutcome
import tc.engine.data.Stat
import tc.engine.data.WeaponDef
import tc.engine.dice.Rng
import tc.engine.dice.SuccessRoll
import tc.engine.sim.GameState.Altar
import tc.engine.sim.GameState.Mercurial
import tc.engine.platform.HashSet
import tc.engine.platform.Math
import tc.engine.roster.PowerClass

// GameState, part: sins, blessings and faction mechanics (Saint auras, Blessing Markers, Weregild thresholds, Lanx, Parted Paths, Totemic Sin, Taedium Operandi, unsummoning, Petty Noble, Mercurial Blade, Altars of Torment, Blood and Sin Marker pools). See docs/agent-reference.md, "sim/ file layout".

// ---------- Desecrated Saint auras (the Sin is carried by the aura ability) ----------
internal fun GameState.saintsWith(aura: String): List<ModelState> = if (!anyoneHas(aura)) emptyList() else models.filter { it.alive && aura in abilitySet(it) }
/** Seething Heat (Wrath): +1 DICE on Melee Attacks and Dash rolls within 8" of a friendly Desecrated Saint, the Saint included. */
fun GameState.wrathAura(m: ModelState) = if (saintsWith("seething-heat").any { it.side == m.side && within(it, m, AuraRadius.WRATH) }) 1 else 0
/** Penetrating Gaze (Lust): enemies within 4" of the Saint add no -INJURY MODIFIER from armour (IMPERVIOUS armour still counts). */
fun GameState.lustNegates(t: ModelState) = saintsWith("penetrating-gaze").any { it.side != t.side && within(it, t, AuraRadius.LUST) }
/** Soporific Smog (Sloth): enemies within 8" of the Saint treat Minor Hit as Down. */
fun GameState.slothAura(t: ModelState) = saintsWith("soporific-smog").any { it.side != t.side && within(it, t, AuraRadius.SLOTH) }
/** Barbed Wire Banshee (Trench Ghosts p.14): [t], standing at [at], has an enemy Banshee within 8" (+1 INJURY DICE to its Injury Rolls). */
fun GameState.bansheeAura(t: ModelState, at: Pos = t.pos) = anyoneHas("barbed-wire-banshee-aura") &&
    models.any { it.side != t.side && it.onTable && it.alive && "barbed-wire-banshee-aura" in it.def.abilities && withinAt(it, it.pos, t, at, AuraRadius.BANSHEE) }
/** Sinister Whispers (Urn of the Bitter Ashes, Dirge of the Lost Hegemon p.18): [t], standing at [at], is the bearer or within 3" of one (-1 DICE to Ranged Attacks against it). */
fun GameState.urnWhispers(t: ModelState, at: Pos = t.pos) =
    models.any { it.side == t.side && it.onTable && it.alive && "urn-of-bitter-ashes" in it.def.gear && withinAt(it, it.pos, t, at, AuraRadius.WHISPERS) }
/** Daemonium Meridianum (Sloth, Court p.40): Open and Dangerous ground is Difficult for [t] at [at], within 6" of an enemy with the Goetic Ability. */
fun GameState.meridianumAt(t: ModelState, at: Pos = t.pos) = saintsWith("daemonium-meridianum").any { it.side != t.side && withinAt(it, it.pos, t, at, AuraRadius.MERIDIANUM) }
/** Amass Wealth (Greed, Court p.20): [t] is within 8" of an enemy Saint that has it, and counts the Weregild Threshold as half its value. */
fun GameState.amassWealthHalves(t: ModelState) = saintsWith("amass-wealth").any { it.side != t.side && within(it, t, AuraRadius.AMASS_WEALTH) }
/** Amass Wealth (Greed, Court p.20): [m] is within 8" of a friendly Saint that has it (the Saint included): a Blessing Marker when it Activates with 3 or more markers. */
fun GameState.amassWealthBlesses(m: ModelState) = saintsWith("amass-wealth").any { it.side == m.side && within(it, m, AuraRadius.AMASS_WEALTH) }
/** Maw of Comparison (Envy p.29), the part that rests on [m] alone: an enemy of a Desecrated Saint within 6" of it (see [envyBlocks]). */
fun GameState.mawAura(m: ModelState) = saintsWith("maw-of-comparison").any { it.side != m.side && within(it, m, AuraRadius.MAW) }
/**
 * Maw of Comparison (Envy, p.29): an enemy within 6" of the Saint cannot charge a model that has another friendly model within 1", does not treat such a model as an
 * interposing enemy, and draws no free strike from it on a charge move (a charge never provokes one in this engine, so that part has nothing to remove).
 */
internal fun GameState.envyBlocks(m: ModelState, t: ModelState) = mawAura(m) &&
    models.any { it.side == t.side && it.id != t.id && it.onTable && near(it, t) }
/** Places Blessing Markers (a model never holds more than 6) and returns how many were placed. */
/** Tabot, Virtuous Rewards (Abyssinia, New Antioch p.15): each time a friendly ACTION removes Blood and/or Infection Markers from friends, every friendly model with a Tabot gets a Blessing Marker. */
internal fun GameState.virtuousRewards(by: ModelState) {
    for (c in models.filter { it.side == by.side && it.onTable && it.alive && data.gearOf(it.def).any { g -> "TABOT" in g.tags } }) {
        addBlessing(c, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.virtuous_rewards_gains_a_blessing", "c" to name(c), "rule" to Names.rule("Tabot")))
    }
}
fun GameState.addBlessing(m: ModelState, n: Int = 1): Int { val before = m.blessing; m.blessing += n; return m.blessing - before }
/** Default policy for spending Blessing Markers on a Success Roll: spend while one more DICE is worth it (more readily on Risky rolls, which end the activation when they fail). */
fun GameState.autoBlessingRoll(m: ModelState, dice: Int, risky: Boolean): Int {
    val need = if (risky) 0.10 else 0.18
    var j = 0
    while (j < m.blessing && SuccessRoll.passChance(dice + j + 1).toDouble() - SuccessRoll.passChance(dice + j).toDouble() >= need) j++
    return j
}
/** Default policy for spending Blessing Markers on an Injury Roll: up to 3, while the dice pool is not already hopeless for the attacker. */
fun GameState.autoBlessingInjury(t: ModelState, injuryDice: Int): Int = minOf(t.blessing, 3, (injuryDice + 3).coerceAtLeast(0))
/** Spends Blessing Markers on a Success Roll for [m] (the side's chooser decides) and returns the new dice. */
internal fun GameState.blessRoll(m: ModelState, dice: Int, risky: Boolean, what: String): Int {
    if (m.blessing <= 0) return dice
    val j = (choosers[m.side]?.spendBlessingOnRoll(this, m, dice, risky, what) ?: autoBlessingRoll(m, dice, risky)).coerceIn(0, m.blessing)
    if (j > 0) { m.blessing -= j; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.spends_blessing_marker_s_dice", "m" to name(m), "j" to j, "j" to j)); rollNote(Tr.t("log.factions.blessing_markers_spent"), m.def.name, j) }
    return dice + j
}
/** The Weregild Threshold (Golden Seat of Greed) of the current Turn, in ducats. */
fun GameState.weregildThreshold() = when { turn <= 1 -> 100; turn == 2 -> 80; turn == 3 -> 60; else -> 40 }
/** A model's worth in ducats; null for Mercenaries paid in Glory (neither above nor below the Threshold). */
/** Amass Wealth (Greed): enemy models within 8" of the Saint count the Threshold as half its value. */
fun GameState.thresholdFor(t: ModelState): Int =
    if (amassWealthHalves(t)) weregildThreshold() / 2 else weregildThreshold()
/**
 * Lustful (Lust, p.25): an enemy gets -1 DICE on every Success Roll while an unmuzzled Lustful Yoke Fiend is within 1" of it and the friendly Yoke Fiends within 1"
 * of the enemy (that Fiend included) outnumber the enemy's other models within 1" of it.
 */
fun GameState.lustfulPenalty(e: ModelState): Int = if (anyoneHas("lustful") && models.any { f ->
    f.onTable && f.alive && f.side != e.side && "lustful" in f.def.abilities && near(f, e) &&
        models.count { it.onTable && it.alive && it.side == f.side && it.def.id.startsWith("yoke-fiend") && near(it, e) } >
        models.count { it.onTable && it.alive && it.side == e.side && it.id != e.id && near(it, e) }
}) -1 else 0
/** Every terrain piece (solid cells of one kind joined edge to edge, up to 8" x 8") that a model standing at `p` is in contact with. */
private fun GameState.piecesAt(p: Pos): List<Set<Pos>> {
    val out = ArrayList<Set<Pos>>()
    for (c in board.neighbors(p) + p) {
        if (out.any { c in it }) continue
        val kind = board.at(c)
        if (kind != Terrain.COVER && kind != Terrain.BLOCKER && kind != Terrain.WALL) continue
        val seen = HashSet<Pos>(); val todo = ArrayDeque<Pos>(); todo += c; seen += c
        while (todo.isNotEmpty()) { val q = todo.removeFirst(); for (n in board.neighbors(q)) if (n !in seen && board.at(n) == kind) { seen += n; todo += n } }
        if (seen.maxOf { it.x } - seen.minOf { it.x } + 1 <= 8 && seen.maxOf { it.y } - seen.minOf { it.y } + 1 <= 8) out += seen
    }
    return out
}
/**
 * Leeching Presence (Gluttony, p.32): an enemy model in contact with the same terrain piece (up to 8" x 8") as a Desecrated Saint that is in contact with it
 * gets -1 DICE on its Success Rolls.
 */
fun GameState.leechPenalty(e: ModelState): Int {
    if (!sideHas(1 - e.side, "leeching-presence")) return 0
    val mine = piecesAt(e.pos).ifEmpty { return 0 }
    return if (models.any { s -> s.onTable && s.alive && s.side != e.side && "leeching-presence" in s.def.abilities && piecesAt(s.pos).any { it in mine } }) -1 else 0
}
/** Lanx Ciborum Exquisitorum: a model without BLACK GRAIL or DEMONIC within 8" of an enemy's bearer makes its Success Rolls Risky. */
private fun GameState.lanxCarriers(side: Int) = models.filter { it.side == side && it.onTable && it.alive && data.gearOf(it.def).any { g -> g.id == "lanx-ciborum-exquisitorum" } }
internal fun GameState.lanxAffects(m: ModelState) = "DEMONIC" !in m.def.keywords && "BLACK GRAIL" !in m.def.keywords
fun GameState.lanxRisky(m: ModelState) = (lanxAffects(m) && lanxCarriers(1 - m.side).any { within(it, m, AuraRadius.LANX) }) || guidanceRisky(m) || buzzingRisky(m) || dreadHarmony(m) || nerveDamage(m) || rides(m)   // the Dragon's back (Rulebook p.87)
/** Severe Nerve Damage (campaign, Rulebook p.54): all the Success Rolls of the model are Risky. */
fun GameState.nerveDamage(m: ModelState) = "injury-severe-nerve-damage" in m.def.abilities
/** Dread Harmony (Leviathal Chorus, Heretic Naval Raiders p.37): enemy Success Rolls within 8" of the Drowned Chorister become Risky. */
fun GameState.dreadHarmony(m: ModelState) = models.any { it.side != m.side && it.alive && it.onTable && "leviathal-chorus" in it.def.abilities && within(it, m, AuraRadius.HARMONY) }
/** Maddening Buzzing (Herald of Beelzebub, Black Grail p.14): enemy Success Rolls within 8" of the Herald become Risky. */
fun GameState.buzzingRisky(m: ModelState) = models.any { it.side != m.side && it.alive && it.onTable && "maddening-buzzing" in it.def.abilities && within(it, m, AuraRadius.BUZZING) }
/** Guidance (Procession of the Blessed Flock, p.44): a Lazarist Communicant that Activated more than 6" from every friendly Lazarist Castigator makes its Success Rolls Risky in that Activation. */
fun GameState.guidanceRisky(m: ModelState) = guidanceId == m.id && m.id == active?.id
/** A Success Roll the Lanx made Risky has failed: the activation ends. */
internal fun GameState.lanxFail(m: ModelState) { if (m.id == active?.id && lanxRisky(m)) { val why = if (rides(m)) "Living Battlefield" else if (nerveDamage(m)) "Severe Nerve Damage" else if (guidanceRisky(m)) "Guidance" else if (dreadHarmony(m) && !(lanxAffects(m) && lanxCarriers(1 - m.side).any { within(it, m, 8) })) "Dread Harmony" else if (buzzingRisky(m) && !(lanxAffects(m) && lanxCarriers(1 - m.side).any { within(it, m, 8) })) "Maddening Buzzing" else "Irresistible Delights"; endAct(EndReason.RISKY_FAILED, why); note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.the_failed_success_roll_was", "why" to why, "m" to name(m))) } }
/**
 * Irresistible Delights: when a bearer activates, every other model within 8" without BLACK GRAIL or DEMONIC makes a forced move of 3" straight toward it, nearest first
 * (free strikes as for any forced move). Climbs of more than 1" and drops stop the move; Dangerous ground and Diving Charges are not simulated.
 */
internal fun GameState.lanxPull(m: ModelState, rng: Rng) {
    for (t in models.filter { it.onTable && it.alive && it.id != m.id && lanxAffects(it) && within(it, m, AuraRadius.LANX) }.sortedBy { apart(it, m) }) {
        var moved = 0
        while (moved < 3 && !over && t.alive && !near(t, m) && t.status != Status.OUT) {
            val here = cheb(t.pos, m.pos)   // the pull steps cell by cell towards the carrier
            val next = board.neighbors(t.pos).filter { n -> board.passable(n) && !crowded(n, t) && fits(n, t) && !board.dangerous(n) && !climbs(t.pos, n, t) && !falls(t.pos, n, t) && !barred(t.pos, n, t) && cheb(n, m.pos) < here }
                .minWithOrNull(compareBy({ cheb(it, m.pos) }, { Math.abs(it.x - m.pos.x) + Math.abs(it.y - m.pos.y) })) ?: break
            val pit = insidePit(t)
            if (!forcedStep(t, next, rng)) break
            moved++
            if (forcedIntoPit(t, pit, m.side, rng)) break
        }
        if (moved > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.irresistible_delights_is_drawn_toward", "t" to name(t), "moved" to moved, "m" to name(m)))
    }
}
internal fun GameState.partedPaths(): List<Pair<ModelState, Set<Pos>>> {
    if (pathCarriers.isEmpty()) return emptyList()
    val live = pathCarriers.filter { it.onTable && it.alive && data.gearOf(it.def).any { g -> g.id == "ostentatious-ornamentation" } }
    val key = live.fold(17) { h, c -> h * 31 + c.id * 1009 + c.pos.x * 53 + c.pos.y }
    if (key != pathKey) { pathKey = key; pathCells = live.map { c -> c to piecesAt(c.pos).filter { piece -> piece.none { board.at(it) == Terrain.WALL } }.flatten().toSet() } }
    return pathCells
}
/** Worth the Weregild Threshold (as Amass Wealth may have halved it) or more in ducats; Mercenaries paid in Glory are neither above nor below it. */
fun GameState.aboveThreshold(t: ModelState): Boolean = ducatValue(t)?.let { it >= thresholdFor(t) } == true
internal fun GameState.ducatValue(t: ModelState): Int? = if (t.def.baseCost == 0 && t.def.glory > 0) null else data.totalCost(t.def)
/**
 * Non Pavebo (Pride, Court p.17): more than half the base on Open terrain (trench floors included, Rulebook p.19), and no terrain piece that would give it
 * COVER ([Sight.sheltered]). The COVER Keyword from Battlekit or Fortify is no terrain piece and does not count.
 */
internal fun GameState.exposed(m: ModelState): Boolean {
    val mm = baseMm(m)
    val open = Geometry.fractionIn(m.at, Geometry.radius(mm)) { c ->
        val p = if (m.level == 0) c else Pos(c.x, c.y, m.level)
        board.inBounds(p) && (board.at(p) == Terrain.OPEN || board.at(p) == Terrain.TRENCH) && !board.isDifficult(p) && !board.dangerous(p)
    }
    return open > 0.5 + 1e-3 && !Sight.sheltered(board, m.at, standing(m.pos, m), mm)
}
/** Aura of Sin: an enemy model within 6" of a Desecrated Saint does not count as friendly for abilities of its own side. */
fun GameState.underAuraOfSin(x: ModelState) = saintsWith("aura-of-sin").any { it.side != x.side && within(it, x, AuraRadius.SIN) }
/** Totemic: a friendly DEMONIC model activating within 1" of another friendly Desecrated Saint gains a Sin Marker. */
internal fun GameState.totemicSin(m: ModelState) {
    if ("DEMONIC" !in m.def.keywords) return
    if (m.sin < 6 && saintsWith("totemic").any { it.side == m.side && it.id != m.id && near(it, m) }) { m.sin++; note(Tr.t("log.factions.gains_a_sin_marker", "m" to name(m), "sin" to m.sin, "rule" to Names.rule("Totemic"))) }
}
/** Taedium Operandi: this attacker may still make its once-per-Activation swap (a Sloth warband's active DEMONIC model with room for the Sin Markers). */
internal fun GameState.taediumOffered(a: ModelState) = a.id == active?.id && !act.taediumDone && "DEMONIC" in a.def.keywords && a.sin < 6 && sideHas(a.side, "taedium-operandi")
/** The default answer to Taedium Operandi: take the Sin Markers only when the roll is very likely to pass (a failure ends the Activation). */
fun GameState.autoTaedium(m: ModelState, sin: Int, chance: Double): Boolean = chance >= (if (sin >= 2) 0.72 else 0.8)
/**
 * Taedium Operandi (Sloth, compendium p.39): once per Activation, when a friendly DEMONIC model would make a Success Roll, the roll can become a Risky Success Roll
 * and 1 Sin Marker (2 if the model is ELITE) is placed next to it. Declining keeps the offer for the next roll. A roll that is already Risky is not offered.
 * Returns true when the roll has become Risky; the caller rolls it and reports the outcome to [taediumOutcome].
 */
internal fun GameState.taediumSwap(m: ModelState, what: String, dice: Int, alreadyRisky: Boolean = false): Boolean {
    if (alreadyRisky || lanxRisky(m) || !taediumOffered(m)) return false
    val gain = minOf(if ("ELITE" in m.def.keywords) 2 else 1, 6 - m.sin)
    if (gain <= 0 || choosers[m.side]?.taediumOperandi(this, m, what, gain, SuccessRoll.passChance(dice).toDouble()) != true) return false
    act.taediumDone = true; m.sin += gain
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.s_success_roll_for_is", "m" to name(m), "what" to RollText.title(what), "gain" to gain, "sin" to m.sin, "rule" to Names.rule("Taedium Operandi")))
    return true
}
/** The outcome of a roll that Taedium Operandi made Risky: a failure ends the Activation, a success counts toward Risk It All. */
internal fun GameState.taediumOutcome(m: ModelState, swapped: Boolean, ok: Boolean) {
    if (!swapped || m.id != active?.id) return
    if (ok) { if (++m.riskySuccesses >= 2) deed(m.side, "Risk It All", m) }
    else { riskyFailed = true; endAct(EndReason.RISKY_FAILED, Names.rule("Taedium Operandi")); note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.the_failed_risky_roll_ends", "m" to name(m), "rule" to Names.rule("Taedium Operandi"))) }
}
/**
 * SIM-2 batch 6: Broken on the Wheel (Anchorite Shrine, Trench Pilgrims p.12; Procession p.26): "At the start of each game, before deployment, you can say
 * that one Trench Pilgrim or Ecclesiastic Prisoner (Procession: Leper-Pilgrim or Ecclesiastic Prisoner) will be broken on the wheel ... The model you choose
 * is permanently removed from your Warband." Never a Wrath of God model (Procession p.6), never in a War Pilgrimage of Saint Methodius (Mortal Sin).
 */
fun GameState.wheelVictims(shrine: ModelState): List<ModelState> {
    if ("broken-on-the-wheel" !in shrine.def.abilities || "mortal-sin" in shrine.def.abilities || "mortal-sin" in shrine.def.gear || !shrine.alive) return emptyList()
    if (models.any { it.side == shrine.side && "on-the-wheel" in it.usedUp }) return emptyList()
    return models.filter { it.side == shrine.side && it.alive && !it.inside && it.def.id in WHEEL_VICTIMS && "wrath-of-god" !in it.def.abilities }
}
private val WHEEL_VICTIMS = setOf("trench-pilgrim", "ecclesiastic-prisoner", "leper-pilgrim", "procession-ecclesiastic-prisoner")
/** The AI's value rule: break the cheapest Ecclesiastic Prisoner, never a Pilgrim (a Prisoner is what the rule expects; a Pilgrim is worth more on the table). */
fun GameState.aiWheelVictim(options: List<ModelState>): ModelState? = options.filter { it.def.id.endsWith("ecclesiastic-prisoner") }.minByOrNull { aiWorth(it) }
/** Breaks [victim] on [shrine]'s wheel: the victim leaves the warband (not a casualty) and the Shrine takes the rule's profile ("on-the-wheel"). */
fun GameState.breakOnWheel(shrine: ModelState, victim: ModelState) {
    require(victim in wheelVictims(shrine)) { Tr.t("card.factions.cannot_be_broken_on_the", "v" to victim.def.name) }
    victim.status = Status.OUT; victim.freed = true
    shrine.def = data.model(shrine.def.key + "+on-the-wheel"); shrine.usedUp += "on-the-wheel"
    note(Tr.t("log.factions.is_broken_on_s_wheel", "victim" to name(victim), "shrine" to name(shrine), "rule" to Names.rule("Broken on the Wheel")))
}
/** While the victim lives the Shrine treats Down as a Minor Hit; its first Out of Action is No Effect and ends the rule (Armour -3, NEGATE SHRAPNEL, TOUGH again). */
internal fun GameState.onTheWheel(t: ModelState, outcome: InjuryOutcome): InjuryOutcome {
    if ("on-the-wheel" !in t.usedUp) return outcome
    return when (outcome) {
        InjuryOutcome.OUT_OF_ACTION -> {
            t.usedUp -= "on-the-wheel"; t.blood = 0
            t.def = data.model(t.def.key.split('+').filter { it != "on-the-wheel" }.joinToString("+"))
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.the_victim_dies_instead_of", "t" to name(t), "rule" to Names.rule("Broken on the Wheel")))
            InjuryOutcome.NO_EFFECT
        }
        InjuryOutcome.DOWN -> { note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.treats_down_as_a_minor", "t" to name(t), "rule" to Names.rule("Broken on the Wheel"))); InjuryOutcome.MINOR_HIT }
        else -> outcome
    }
}

/**
 * SIM-2: Memento Mori (War Prophet, Trench Pilgrims): "The first time the War Prophet suffers an Out of Action result on the Injury Table, it is treated
 * as a No Effect result instead." True (and used up) when it turns this Out of Action into No Effect.
 */
internal fun GameState.mementoMori(t: ModelState): Boolean {
    if ("memento-mori" !in t.def.abilities || "memento-mori" in t.usedUp) return false
    t.usedUp += "memento-mori"; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.s_first_out_of_action", "t" to name(t), "rule" to Names.rule("Memento Mori")))
    return true
}
/** Iscariot's Rope, Unsummon: the model takes itself Out of Action (as with any non-attack Out of Action, a scenario that scores them gives the opponent the points). The Trauma Step is a campaign matter. */
internal fun GameState.unsummon(m: ModelState) {
    m.usedUp += "iscariots-rope"
    m.status = Status.OUT
    note(Tr.t("log.factions.unsummons_itself_with_out_of", "m" to name(m), "rule" to Names.rule("Iscariot's Rope")))
    onOut(m)
    if (m.id == active?.id) endAct(EndReason.OUT_OF_ACTION)
    checkElimination()
}

/** The default answer to Iscariot's Rope: a costly model on its last legs (Down, or heavy with Blood Markers) with an enemy close by. */
fun GameState.autoUnsummon(m: ModelState): Boolean = aiWorth(m) >= 50 && (m.status == Status.DOWN || m.blood >= 4) && enemiesOf(m).any { within(it, m, 8) }
/** Iscariot's Rope is worth asking about: the bearer is Down or carries 3 or more Blood Markers. */
fun GameState.inPeril(m: ModelState) = m.status == Status.DOWN || m.blood >= 3
/** After each ACTION, the other side's rope bearers in peril may unsummon (between ACTIONS, including during another model's Activation). */
internal fun GameState.unsummonWindow() {
    val a = active ?: return
    for (o in ropeBearers) {
        if (o.side == a.side || !o.onTable || !o.alive || "iscariots-rope" in o.usedUp || !inPeril(o)) continue
        if (choosers[o.side]?.unsummon(this, o) == true) unsummon(o)
    }
}

// ---------- The Black Klismos of Envy (Court compendium, pp.28-31) ----------
/**
 * RULES-34: [m] has just gone Out of Action, whatever did it, and still stands where it fell. Its opponent's Victory Points ([GameState.scoreTaken]);
 * Fiery Exodus (Hellbound Soul Contract, Rulebook p.40): 1 Blood Marker on each enemy within 1" of its bearer without NEGATE FIRE;
 * Gather Knowledge (Combat Biologist, Mercenaries p.9): the third enemy to go Out of Action within 1" of a friendly Combat Biologist completes the deed.
 */
internal fun GameState.onOut(m: ModelState) {
    scoreTaken(m)
    marksDown()
    gasOut(m)
    leadToDeath(m)
    if (silver[m.side] > 0 && "piece-of-silver" in m.def.gear) { silver[m.side] = 0; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.silver_lost", "rule" to Names.heading("Luck of the Devil"), "m" to name(m))) }
    if (m.inside || m.reserve || m.awaiting) return
    leaveDevice(m)
    if ("hellbound-soul-contract" in m.def.gear) for (e in enemiesOf(m).filter { near(it, m) && !negatesFire(it) }) {
        val before = e.blood; addBlood(e, 1, m)
        if (e.blood > before) note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.fiery_exodus", "rule" to Names.heading("Fiery Exodus"), "m" to name(m), "e" to name(e)))
    }
    val by = 1 - m.side
    if (anyoneHas("battlefield-vivisection")) models.firstOrNull { it.side == by && it.onTable && "battlefield-vivisection" in it.def.abilities && near(it, m) }?.let { if (++studied[by] >= 3) deed(by, "Gather Knowledge", it) }
}

// ---------- Harrowing Assault (Tartarus Claws, Heretic Legions p.7) ----------
private const val HARROW_MOVE = 300   // 3", in hundredths of an inch
/**
 * Once per Turn, when an attack with the claws took a model Down or Out of Action: up to 3" at once without free strikes, also to within 1" of another enemy,
 * and then a second Fight ACTION may be taken against one it was not engaged with before ([ActivationFlags.harrowFoes]). It is offered once the ACTION's attacks
 * are over (CLEAVE 2), and only in the model's own Activation. The suggested cell, the AI's: beside the new enemy worth attacking most, else it stays.
 */
internal fun GameState.harrowingAssault(m: ModelState, rng: Rng) {
    val search = retreatSearch(m, HARROW_MOVE)
    val cells = search.dest.keys.filter { it != m.pos }.sortedWith(compareBy({ it.y }, { it.x }, { it.up }))
    if (cells.isEmpty()) return
    val before = engagers(m).map { it.id }.toSet()
    val fresh = enemiesOf(m).filter { it.id !in before && within(m, it, HARROW_MOVE / 100 + 2) }
    val claws = data.weapon("tartarus-claws")
    val worth = fresh.associateWith { cache.get(attackContext(m, claws, it)).second.pDownOrWorse.toDouble() * aiWorth(it) }
    val best = cells.filter { (search.risk[it] ?: 0) == 0 && !board.dangerous(it) }.mapNotNull { c ->
        val by = fresh.filter { touch(c, m, it) }
        by.maxOfOrNull { worth.getValue(it) }?.let { v -> Triple(c, v - 0.01 * search.cost.getValue(c) / 100, by.size) }
    }.minWithOrNull(compareBy({ -it.second }, { it.third }))?.first
    val card = CellCard(m, Names.heading("Harrowing Assault"), Tr.t("card.factions.harrowing", "m" to m.def.name), cells, best ?: m.pos, m.pos, Tr.t("card.sultanate.stay_here"))
    val to = choosers[m.side]?.chooseCell(this, card)?.takeIf { it in cells } ?: (if (choosers[m.side] == null) card.suggested else m.pos)
    m.harrowTurn = turn
    if (to == m.pos) return
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.harrowing", "rule" to Names.heading("Harrowing Assault"), "m" to name(m), "x" to to.x, "y" to to.y))
    m.fortified = false
    walk(m, movePlanH(m, to, retreat = true, budget = HARROW_MOVE)!!.cells, rng)
    act.fought = true
    if (over || act.ended || m.status != Status.ACTIVE) return
    act.harrowFoes = engagers(m).map { it.id }.toSet() - before
    if (act.harrowFoes.isNotEmpty()) act.fightWeapons.clear()
}

/** Petty Noble: the Hell Knights of a side with 2 or more of them in the warband can complete the Petty Noble deed (a 6th Sin Marker next to one of them). */
internal fun GameState.pettyNobleCheck() {
    for (side in 0..1) {
        val ks = models.filter { it.side == side && "petty-noble" in it.def.abilities }
        if (ks.size >= 2) ks.firstOrNull { it.sin >= 6 }?.let { deed(side, "Petty Noble", it) }
    }
}
/** At the start of each Turn, before anyone Activates, the friendly Hell Knight with the fewest Sin Markers gains one (the player chooses among ties). */
/** A Blessed Millstone that has not been cast off (Weighted with Sin, Procession p.16): -1" Movement, +2 INJURY DICE from Punishing Millstones. */
fun GameState.crushing(m: ModelState) = "blessed-millstone" in m.def.gear && "millstone-freed" !in m.usedUp

/**
 * SIM-14, after a Procession model takes an enemy Out of Action with a Melee Attack. Weighted with Sin (Blessed Millstone, p.16): the model is always freed of the
 * millstone (its full Movement plus 1", Punishing Millstones as normal). Knightly Code (Leper-Knight, Lazarus p.44): an ELITE victim gives the Knight a Blessing
 * Marker; otherwise 1 Blood Marker comes off the Knight or the friend within 3" with the most.
 */
/** Dark Blessing (Heretic Legions, Naval Raiders): a Wretched taken Out of Action gives 1 Blessing Marker to the nearest friendly ELITE HERETIC model. */
internal fun GameState.darkBlessing(t: ModelState) {
    if ("dark-blessing" !in t.def.abilities) return
    val to = models.filter { it.side == t.side && it.alive && it.onTable && "ELITE" in it.def.keywords && "HERETIC" in it.def.keywords }.minByOrNull { apart(it, t) } ?: return
    addBlessing(to); note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.gains_a_blessing_marker", "to" to name(to), "blessing" to to.blessing, "rule" to Names.rule("Dark Blessing")))
}

internal fun GameState.procesionKill(a: ModelState, t: ModelState) {
    if (crushing(a)) { a.usedUp += "millstone-freed"; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.weighted_with_sin_casts_off", "a" to name(a), "rule" to Names.rule("Blessed Millstone"))) }
    if ("knightly-code" !in a.def.abilities || !a.alive) return
    if ("ELITE" in t.def.keywords) { addBlessing(a); note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.an_elite_foe_falls_gains", "a" to name(a), "blessing" to a.blessing, "rule" to Names.rule("Knightly Code"))); return }
    val f = (models.filter { it.side == a.side && it.alive && it.onTable && it.blood > 0 && (it.id == a.id || within(it, a, 3)) && !presenceBlocks(it) }).maxByOrNull { it.blood } ?: return
    // Procession p.41 says "1 BLOOD MARKER": never an Infection Marker (Black Grail p.6, SIM-19)
    f.blood--; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.blood_marker_comes_off", "f" to name(f), "blood" to f.blood, "rule" to Names.rule("Knightly Code")))
}

/**
 * SIM-4, Favour of the Lord (Cavalcade of the Tenth Plague): at the start of each Turn the warband may place 1 Blessing Marker next to one of its models
 * (the Cavalcade is known by its War Prophet's Day of His Wrath). The default picks an ELITE model before others, the one nearest an enemy.
 */
internal fun GameState.favourOfTheLord() {
    for (side in taskOrder) {
        if (!sideHas(side, "day-of-his-wrath")) continue
        val options = models.filter { it.side == side && it.onTable && it.alive }
        if (options.isEmpty()) continue
        val pick = choosers[side]?.favourOfTheLord(this, side, options) ?: autoFavour(options)
        if (pick == null || pick !in options) continue
        addBlessing(pick); note(Tr.t("log.factions.favour_of_the_lord_a", "pick" to name(pick), "blessing" to pick.blessing))
    }
}
fun GameState.autoFavour(options: List<ModelState>): ModelState? =
    options.minWithOrNull(compareBy<ModelState>({ if ("ELITE" in it.def.keywords) 0 else 1 }, { m -> enemiesOf(m).filter { it.onTable }.minOfOrNull { apart(m, it) } ?: 99.0 }))
internal fun GameState.pettyNobleSin() {
    for (side in taskOrder) {
        val ks = models.filter { it.side == side && it.alive && "petty-noble" in it.def.abilities }
        if (ks.isEmpty()) continue
        val fewest = ks.minOf { it.sin }
        val tied = ks.filter { it.sin == fewest }
        val pick = (if (tied.size == 1) tied[0] else choosers[side]?.pettyNoble(this, side, tied))?.takeIf { it in tied } ?: tied.first()
        if (pick.sin < 6) { pick.sin++; note(Tr.t("log.factions.gains_a_sin_marker_2", "pick" to name(pick), "sin" to pick.sin, "rule" to Names.rule("Petty Noble"))) }
    }
    pettyNobleCheck()
}
/** What the target's Melee Weapons offer: Critical, Fire, Shrapnel and the effect keywords (+INJURY MODIFIER, +INJURY DICE, IGNORE ARMOUR, DEADLY, AGONISING, +DICE). */
fun GameState.mercurialOptions(t: ModelState): List<Mercurial> {
    val out = ArrayList<Mercurial>()
    for (tw in borrowableWeapons(t).distinctBy { it.id }) {
        fun add(kw: String, tags: List<String>, effects: List<tc.engine.data.Effect>) {
            if (out.none { it.label == "${tw.name}: $kw" }) out += Mercurial("${tw.name}: $kw", tags, effects)
        }
        for (tag in tw.tags) when (tag) {
            "CRITICAL" -> add(Tr.t("card.factions.critical"), listOf("CRITICAL"), tw.effects.filter { it.stat == tc.engine.data.Stat.CRIT_BONUS })
            "FIRE", "SHRAPNEL" -> add(tag.lowercase().replaceFirstChar { it.uppercase() }, listOf(tag), emptyList())
        }
        for (e in tw.effects.filter { it.conditions.isEmpty() && it.scope != tc.engine.data.Scope.DEFENDING }) when (e.stat) {
            tc.engine.data.Stat.INJ_MOD -> add(Tr.t("card.factions.injury_modifier", "amount" to e.amount), emptyList(), listOf(e))
            tc.engine.data.Stat.INJ_DICE -> add(Tr.t("card.factions.injury_dice", "amount" to e.amount), emptyList(), listOf(e))
            tc.engine.data.Stat.IGNORE_ARMOUR -> add(Tr.t("card.factions.ignore_armour"), emptyList(), listOf(e))
            tc.engine.data.Stat.DEADLY -> add(Tr.t("card.factions.deadly"), emptyList(), listOf(e))
            tc.engine.data.Stat.AGONISING -> add(Tr.t("card.factions.agonising_injuries"), emptyList(), listOf(e))
            tc.engine.data.Stat.HIT_DICE -> if (e.amount > 0) add(Tr.t("card.factions.dice", "amount" to e.amount), emptyList(), listOf(e))
            else -> {}
        }
    }
    return out
}
/**
 * The Melee Weapons a Mercurial Blade can pick on [t] (Envy, p.31). An ability's attack is not a Melee Weapon (Insectile Stingers, p.14: "even though
 * it does not have a Melee Weapon"), nor is the Usurper's Saw-Wire's De-Coronate, an attack made with a piece of Equipment (p.31).
 */
fun GameState.borrowableWeapons(t: ModelState): List<WeaponDef> = meleeWeapons(t).filter { "ABILITY-ATTACK" !in it.tags && it.id != "de-coronate" }
/** The AI's pick for the Mercurial Blade: the keyword that does most (Ignore Armour, Deadly, injury dice, injury modifier...). */
fun GameState.autoMercurial(options: List<GameState.Mercurial>): Int {
    fun score(o: GameState.Mercurial): Int = o.effects.firstOrNull { it.stat != tc.engine.data.Stat.CRIT_BONUS }.let { e ->
        when (e?.stat) {
            tc.engine.data.Stat.IGNORE_ARMOUR -> 100
            tc.engine.data.Stat.DEADLY -> 90
            tc.engine.data.Stat.INJ_DICE -> 30 * maxOf(1, e.amount)
            tc.engine.data.Stat.INJ_MOD -> 18 * maxOf(1, e.amount)
            tc.engine.data.Stat.HIT_DICE -> 14
            else -> if ("FIRE" in o.tags) 12 else if ("SHRAPNEL" in o.tags) 10 else if ("CRITICAL" in o.tags) 8 else 1
        }
    }
    return options.indices.maxByOrNull { score(options[it]) } ?: -1
}
// ---------- Altar of Torment (Glory Item Cartulary) ----------
/** A model with an Altar of Torment among its gear (the Glory item, or the 60-ducat one of a Flesh Divan warband). */
fun GameState.carriesAltar(m: ModelState) = data.gearOf(m.def).any { it.id.startsWith("altar-of-torment") }
internal fun GameState.altarCells(anchor: Pos) = setOf(anchor, Pos(anchor.x + 1, anchor.y), Pos(anchor.x, anchor.y + 1), Pos(anchor.x + 1, anchor.y + 1))
/** The altar of `side`'s warband a model stands within 1" of (own Altars only: its Sin Markers are the warband's). */
fun GameState.nearAltar(m: ModelState, al: Altar) = al.placed && al.cells.any { cheb(it, m.pos) <= Sizes.clearance(m.def.baseMm, 25) }
/**
 * Pain Engine (before deployment): the carrier's player may torture one friendly Wretched on the Altar; it leaves the warband (it is not a casualty). The cheapest
 * Wretched is the one taken. Returns the Altar, which has no place on the table until [placeAltar] sets it up.
 */
fun GameState.setUpPainEngine(carrier: ModelState, torture: Boolean): Altar {
    val al = Altar(carrier.side, carrier); altars += al
    val victim = if (torture) models.filter { it.side == carrier.side && it.alive && it.def.id.startsWith("wretched") && !it.inside }.minByOrNull { aiWorth(it) } else null
    if (victim != null) {
        victim.status = Status.OUT; victim.freed = true; al.victim = victim
        note(Tr.t("log.factions.pain_engine_s_player_tortures", "carrier" to name(carrier), "victim" to name(victim), "rule" to Names.rule("Altar of Torment")))
    }
    return al
}
/** The top-left cells where a 2 x 2 piece (an Altar, a gun battery, an Anqa Guard) can stand wholly inside the side's Deployment Zone: open, empty ground, under no model's base (SIM-49). */
fun GameState.altarAnchors(side: Int): Set<Pos> {
    val zone = Deployment.zoneCells(this, side).filter { it.up == 0 && board.deckOver(it) == null && board.at(it) == Terrain.OPEN && board.obstacleAt(it) == 0 }.toSet()
    val near = models.filter { it.onTable && it.pos.x >= 0 }
    return zone.filter { a -> altarCells(a).all { c -> c in zone && near.none { m -> Geometry.baseToCell(m.at, rad(m), c) <= 0.0 } } }.toSet()
}
/** Where the AI sets the Altar: as close to its carrier as the zone allows. */
fun GameState.aiAltarAnchor(al: Altar): Pos? = altarAnchors(al.owner).minByOrNull { cheb(it, al.carrier.pos) * 100 + it.x + it.y }
/** Sets the Altar on the table: its cells become impassable. */
fun GameState.placeAltar(al: Altar, anchor: Pos) {
    require(anchor in altarAnchors(al.owner)) { Tr.t("card.factions.is_not_a_legal_place", "anchor" to anchor, "rule" to Names.rule("Altar of Torment")) }
    al.cells = altarCells(anchor); board = board.withPieces(al.cells)
    note(Tr.t("log.factions.side_sets_up_its_at", "v" to ('A' + al.owner), "anchorX" to anchor.x, "anchorY" to anchor.y, "rule" to Names.rule("Altar of Torment")))
}
/** The AI's use of a set-up that no player is asked about (a game that is not deployed by hand): Pain Engine on every Altar, each set near its carrier. */
fun GameState.autoAltars() {
    for (c in models.filter { carriesAltar(it) && altars.none { al -> al.carrier === it } }) {
        val al = setUpPainEngine(c, true)
        if (!c.awaiting) aiAltarAnchor(al)?.let { placeAltar(al, it) }   // SCENARIOS-23: a reinforcement brings it along
    }
}
/** The INJURY DICE the AI adds to a Wrack with Pain: all 3, since the Sin Markers are what the Altar is for and another Wretched can Submit (0 when there is nobody on it). */
fun GameState.autoWrack(al: Altar): Int = if (al.victim == null) 0 else 3

/** Markers needed to turn an Injury Roll into a Bloodbath Roll. */
/** Sin Markers (1.1): a Goetic Spell removes Sin Markers from friendly DEMONIC models on the battlefield. */
/**
 * Goetic Magick of a Goetic Warlock hired by Heretic Legions (Mercenaries p.13): its spells are paid with the BLOOD MARKERS next to enemy models or friendly
 * Wretched, not with Sin Markers. The page is silent on the Naval Raiders, whose Warlock could pay nothing otherwise: the same rule (a reading, RULES-34).
 */
fun paysInBlood(caster: ModelState) = caster.def.id == "goetic-warlock-legions" || caster.def.id == "goetic-warlock-naval"
private fun GameState.spellPool(side: Int, caster: ModelState?): List<ModelState> = models.filter { spellUnits(it, side, caster) > 0 }
/** The markers `side` can pay with for a Goetic Spell of `caster` (see [spellUnits]). */
fun GameState.spellBlood(side: Int, caster: ModelState? = null) = models.sumOf { spellUnits(it, side, caster) } + if (caster != null && paysInBlood(caster)) 0 else altars.filter { it.owner == side }.sumOf { it.sin }

/**
 * Markers `m` offers to pay for `side`'s Goetic Spells: the Sin Markers of a friendly DEMONIC model on the battlefield, or - for a model devoured by one of the
 * side's Sin Eaters (Mercenaries Compendium p.14) - its Blood Markers and Sin Markers alike.
 * Non Pavebo (Pride, Court p.17): `caster` cannot spend the markers next to another friendly model that has any Goetic Power (RULES-21: one it
 * always has, such as Blood Magic, counts too).
 * A caster that [paysInBlood] is offered Blood Markers instead: those of enemy models and of friendly Wretched.
 */
fun GameState.spellUnits(m: ModelState, side: Int, caster: ModelState? = null): Int = when {
    !m.alive -> 0
    caster != null && paysInBlood(caster) -> if (m.side != side && (m.onTable || m.inside) || m.side == side && m.onTable && "wretched" in m.def.id) m.blood else 0
    caster != null && m !== caster && m.side == side && sideHas(side, "non-pavebo") && m.def.abilities.any { PowerClass.has(data.rules[it]?.tags, PowerClass.GOETIC) } -> 0
    m.inside -> if (models.any { it.devoured === m && it.side == side }) m.sin + m.blood else 0
    m.side == side && ("DEMONIC" in m.def.keywords || sideHas(side, "vetiti-voluptas")) -> m.sin
    else -> 0
}

/** Takes `n` markers off `m` for a spell of `caster`: Sin Markers first, then (a devoured model) Blood Markers; only Blood Markers when the caster [paysInBlood]. */
private fun takeUnits(m: ModelState, n: Int, caster: ModelState) { val s = if (paysInBlood(caster)) 0 else minOf(m.sin, n); m.sin -= s; m.blood -= (n - s) }

/**
 * Who pays `cost` markers for a spell of `caster` when nobody chooses: the models holding most first. A caster that [paysInBlood] takes them from its own
 * Wretched first, who are better off without them, then from the enemies worth least.
 */
internal fun GameState.spellBill(cost: Int, side: Int, caster: ModelState): List<Pair<ModelState, Int>> {
    val pool = spellPool(side, caster).let { p ->
        if (paysInBlood(caster)) p.sortedWith(compareBy({ it.side != side }, { aiWorth(it) }, { it.id })) else p.sortedByDescending { spellUnits(it, side, caster) }
    }
    var left = cost
    return buildList { for (p in pool) { if (left <= 0) break; val take = minOf(spellUnits(p, side, caster), left); add(p to take); left -= take } }
}

/**
 * Removes `cost` markers from the models that pay for `caster`'s spells ([spellUnits]): the ones the side's chooser names when `choose` is set and the choice
 * matters, otherwise as [spellBill] says. False (nothing removed) if the side does not have enough.
 */
internal fun GameState.payBlood(cost0: Int, side: Int, caster: ModelState, what: String = "", choose: Boolean = true): Boolean {
    val pool = spellPool(side, caster)
    val altarSin = if (paysInBlood(caster)) 0 else altars.filter { it.owner == side }.sumOf { it.sin }
    val total = pool.sumOf { spellUnits(it, side, caster) }
    if (total + altarSin < cost0) return false
    if (cost0 <= 0) return true
    // Sin Markers next to an Altar of Torment count as if next to a friendly DEMONIC model. They are spent first: no model holds them, so none is lost with a model that falls.
    var cost = cost0
    if (altarSin > 0) for (al in altars.filter { it.owner == side && it.sin > 0 }) {
        val take = minOf(al.sin, cost); al.sin -= take; al.spent += take; cost -= take
        note(tc.engine.play.LogText.DETAIL + Tr.n("log.factions.sin_marker_from_the", take, "what" to what, "rule" to Names.rule("Altar of Torment")))
        if (cost == 0) return true
    }
    fun paid(list: List<Pair<ModelState, Int>>) = note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.sin_paid", "what" to what,
        "list" to list.joinToString { (m, n) -> Tr.n(if (paysInBlood(caster)) "log.factions.blood_paid_from" else "log.factions.sin_paid_from", n, "m" to name(m)) }))
    if (choose && pool.size > 1 && total > cost) {
        val pick = choosers[side]?.paySin(this, caster, what, cost, pool)
        if (pick != null && pick.values.all { it > 0 } && pick.values.sum() == cost && pick.all { (id, n) -> pool.any { it.id == id && spellUnits(it, side, caster) >= n } }) {
            for ((id, n) in pick) takeUnits(model(id), n, caster)
            paid(pick.entries.map { model(it.key) to it.value })
            return true
        }
    }
    val bill = spellBill(cost, side, caster)
    for ((p, n) in bill) takeUnits(p, n, caster)
    if (paysInBlood(caster)) paid(bill)
    return true
}

internal fun GameState.courtSide(side: Int) = models.any { it.side == side && it.def.faction == "Court" }

/**
 * Places `n` Blood Markers on `t`. Court warband rules (1.1): Mortal Suffering - a DEMONIC attacker that would deal a Blood Marker
 * to an enemy takes a Sin Marker instead; Perversion of God's Law - a DEMONIC model with Sin Markers may lose one instead of a Blood Marker.
 */
/** An Injury Roll's markers: Infection Markers for an attack with the INFECTION MARKERS keyword, otherwise Blood Markers. */
fun GameState.placeMarkers(t: ModelState, n: Int, by: ModelState?, infection: Boolean) = if (infection) addInfection(t, n) else addBlood(t, n, by)

/** INFECTION MARKERS (Black Grail compendium p.6): placed like Blood Markers, up to 6. Rules that stop Blood Markers do not stop them. */
fun GameState.addInfection(t: ModelState, n: Int) {
    if (n <= 0) return
    t.infection = minOf(6, t.infection + n); note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.gains_infection_marker_s", "t" to name(t), "n" to n, "infection" to t.infection))
}

/** Which markers a removal rule may take (SIM-19). */
enum class MarkerKinds {
    /** Blood Markers only: "Rules that allow a BLOOD MARKER to be removed ... cannot be used to remove an INFECTION MARKER unless specifically noted" (Black Grail p.6). */
    BLOOD,
    /** "up to N BLOOD MARKERS and/or INFECTION MARKERS" (Arise and be Healed!, 'Ilm al-Mizan): any mix, Infection Markers first. */
    MIX,
    /** "N BLOOD or N INFECTION MARKERS" (Gift of the Sacrament, School of Medicine): one kind only, Infection when the model has any. */
    ONE_KIND,
}

/** What a removal took off; `locked` says a marker lock kept Blood Markers on the model. */
data class MarkersRemoved(val blood: Int, val infection: Int, val locked: Boolean = false) {
    val total get() = blood + infection
    /** "-2 Blood Markers, -1 Infection Marker", or "no markers". */
    fun describe(): String = listOfNotNull(
        blood.takeIf { it > 0 }?.let { Tr.n("card.factions.blood_marker", it) },
        infection.takeIf { it > 0 }?.let { Tr.n("card.factions.infection_marker", it) },
    ).joinToString(", ").ifEmpty { Tr.t("card.factions.no_markers") }
}

/** True when a removal of `kinds` could take at least one marker off `t` (offers; a lock is reported when the ACTION resolves). */
fun canLoseMarkers(t: ModelState, kinds: MarkerKinds) = t.blood > 0 || (kinds != MarkerKinds.BLOOD && t.infection > 0)

/**
 * Removes up to `n` markers of `kinds` from `t` (SIM-19) and returns what it removed. `infectionN` is the count for the Infection kind of a
 * [MarkerKinds.ONE_KIND] rule that prints different numbers ("2 BLOOD MARKERS or 1 INFECTION MARKER", School of Medicine).
 * A marker lock (`markerLock`: GOLEM, Disturbing Presence) stops Blood Markers only: both texts say "cannot remove BLOOD MARKERS".
 * Infection Markers go first when the rule allows either kind: they grow every Activation (The Infection Spreads, Black Grail p.6).
 */
fun GameState.removeMarkers(t: ModelState, n: Int, kinds: MarkerKinds, infectionN: Int = n): MarkersRemoved {
    val locked = markerLock(t) != null
    val inf = when (kinds) {
        MarkerKinds.BLOOD -> 0
        MarkerKinds.MIX -> minOf(n, t.infection)
        MarkerKinds.ONE_KIND -> minOf(infectionN, t.infection)
    }
    // Blood Markers the rule would take if no lock stood in the way
    val wanted = when (kinds) {
        MarkerKinds.BLOOD -> minOf(n, t.blood)
        MarkerKinds.MIX -> minOf(n - inf, t.blood)
        MarkerKinds.ONE_KIND -> if (inf > 0) 0 else minOf(n, t.blood)
    }
    val blood = if (locked) 0 else wanted
    t.infection -= inf; t.blood -= blood
    return MarkersRemoved(blood, inf, locked && wanted > 0)
}

fun GameState.addBlood(t: ModelState, n0: Int, by: ModelState? = null) {
    // Berserker (Éire Rangers): Blood Markers are never placed on the model under any circumstances.
    if ("berserker" in t.def.abilities) { if (n0 > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.no_blood_markers_are_placed", "t" to name(t), "rule" to Names.rule("Berserker"))); return }
    // Wrath of God (Procession p.11): BLOOD MARKERS are never placed next to the model
    if ("wrath-of-god" in t.def.abilities) { if (n0 > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.no_blood_markers_are_placed", "t" to name(t), "rule" to Names.rule("Wrath of God"))); return }
    var n = n0
    // Sacrificial Lamb, Warded by Blood (Cavalcade; always used, decided 2026-12-13): the first Blood Marker placed on the model is ignored
    if (n > 0 && hasKit(t, "sacrificial-lamb") && "warded-by-blood" !in t.usedUp) { t.usedUp += "warded-by-blood"; n--; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.warded_by_blood_the_first", "t" to name(t))) }
    // Vetiti Voluptas (Lust, p.25): an ACTION that would put 2 or more Blood Markers on another friendly model puts 1 there and a Sin Marker on the model taking it.
    if (n >= 2 && by != null && by.side == t.side && by.id != t.id && by.id == active?.id && sideHas(by.side, "vetiti-voluptas")) {
        n = 1; by.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.only_blood_marker_on_gains", "t" to name(t), "by" to name(by), "sin" to by.sin, "rule" to Names.rule("Vetiti Voluptas")))
    }
    repeat(n) {
        val demonicHit = by != null && by.side != t.side && "DEMONIC" in by.def.keywords && courtSide(by.side)
        if (demonicHit && !mortalSufferingOff[by!!.side] && choosers[by.side]?.mortalSuffering(this, by, t, "Mortal Suffering") != false) {
            by.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.mortal_suffering_gains_a_sin", "by" to name(by), "sin" to by.sin, "t" to name(t)))
        } else if (demonicHit && sideHas(by!!.side, "avaritian-audit") && by.id == active?.id && (ducatValue(t) ?: 0) >= thresholdFor(t) && ducatValue(t) != null &&
            choosers[by.side]?.mortalSuffering(this, by, t, "Avaritian Audit") != false) {
            by.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.is_worth_threshold_gains_a", "t" to name(t), "v" to ducatValue(t), "v2" to thresholdFor(t), "by" to name(by), "sin" to by.sin, "rule" to Names.rule("Avaritian Audit")))
        } else if ("DEMONIC" in t.def.keywords && t.sin > 0 && courtSide(t.side) && choosers[1 - t.side]?.perversion(this, t, by) != false) {
            t.sin--; note(tc.engine.play.LogText.DETAIL + Tr.t("log.factions.perversion_of_god_s_laws", "t" to name(t), "sin" to t.sin))
        } else {
            if (t.blood < 6 && "aureate-skin" in t.def.abilities) pocketed[t.side] += 5   // campaign, Rulebook p.46
            if (t.blood < 6) markOfCain(t)
            t.blood = minOf(6, t.blood + 1)
            if (t === dragon && t.blood == 6) defiantLost()
        }
    }
}
