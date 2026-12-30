package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.i18n.label
import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import tc.engine.platform.Math

// GameState, part: Success Rolls and hazards (RISKY rolls, test dice, Blood Markers and Blessings spent on tests, the Black Heart, hazard injuries from fire, gas and falls). See docs/agent-reference.md, "sim/ file layout".

// ---------- odds of the tests an ACTION asks for (for the UI) ----------
/** Chance that a Risky Success Roll with `dice` extra dice passes (certain if the Charm of Acedia is waiting). */
fun GameState.riskyChance(m: ModelState, dice: Int = 0): Double = if (m.acedia) 1.0 else SuccessRoll.passChance(dice).toDouble()

// ---------- Luck of the Devil (Piece of Silver, Rulebook p.74) ----------
/** What the AI spends a silver die for: a clear gain, or any at all in the last Turn. */
internal fun GameState.autoSilver(gain: Double): Boolean = gain >= if (turn >= maxTurns) 0.05 else 0.15

/** Whether [side] puts one of its silver dice in the place of one it is about to roll: it is not rolled and counts as a 6. One per roll, and never an Injury Roll. */
internal fun GameState.silverDie(side: Int, noted: Boolean = false, gain: () -> Double = { 0.0 }): Boolean {
    if (silver[side] <= 0) return false
    val g = gain()
    if (!(choosers[side]?.silver(this, side, g) ?: autoSilver(g))) return false
    silver[side]--
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.silver_die", "rule" to Names.heading("Luck of the Devil"), "v" to ('A' + side), "n" to silver[side]))
    if (noted) rollNote(Tr.t("mod.rule_of", "rule" to Names.heading("Luck of the Devil"), "of" to Names.rule("Piece of Silver")), "", null)
    return true
}
/** The dice of a Success Roll that [side] makes, one of them a silver die if it uses one. */
internal fun GameState.successDice(side: Int, net: Int, rng: Rng, gain: () -> Double = { 0.0 }): tc.engine.dice.Pool.Rolled {
    val rolled = SuccessRoll.rollDetailed(net, rng, if (silverDie(side, noted = true, gain)) 1 else 0)
    if (autoSuccess?.invoke(side) != true || SuccessRoll.classify(rolled.sum) != RollResult.FAILURE) return rolled
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.developer_auto"))
    return automaticSuccess(net, rolled)
}
/** APP-281: a failed Success Roll made a 7: the kept dice a 3 and a 4, the dropped ones low where the highest are kept and high where the lowest are. */
private fun automaticSuccess(net: Int, rolled: tc.engine.dice.Pool.Rolled): tc.engine.dice.Pool.Rolled {
    var next = 3
    val dice = rolled.dice.mapIndexed { i, d ->
        when {
            rolled.kept[i] -> next.also { next++ }
            net > 0 -> minOf(d, 3)
            else -> maxOf(d, 4)
        }
    }
    return tc.engine.dice.Pool.Rolled(dice, rolled.kept, 7)
}
/** A D6 that [side] rolls for anything but an Injury Roll. */
internal fun GameState.d6(side: Int, rng: Rng): Int = if (silverDie(side)) 6 else rng.d6()

// ---------- Success Rolls of special ACTIONs and spells: one source for the roll and for the odds shown ----------
/** The rolls [evilPower] leaves alone, by their labels: Dash ACTIONS, and the ACTIONS that are themselves an attack (Torture a Melee Attack, Necrotic Gaze a Ranged one). */
private val NO_EVIL_POWER = setOf("RISKY DASH", "TORTURE", "NECROTIC GAZE")
/** Evil Power (Blasphemous Staff, Heretic Legions p.7): +1 DICE on the Success Rolls taken for its bearer, apart from Dash ACTIONS and Ranged and Melee Attacks. */
fun GameState.evilPower(m: ModelState, what: String = ""): Int = if (what !in NO_EVIL_POWER && data.weaponsOf(m.def).any { it.id == "blasphemous-staff" }) 1 else 0

/** Modifiers every Success Roll of `m` gets that nobody chooses: Lustful, Leeching Presence, Unholy Hymns and Evil Power, which looks at the roll's label [what] (the resolver adds them in `testDice`). */
fun GameState.fixedTestParts(m: ModelState, what: String = ""): List<Pair<String, Int>> = buildList {
    if (what == CACHE_ATTACK) return@buildList   // an attack: its own context has counted these
    evilPower(m, what).takeIf { it != 0 }?.let { add(Tr.t("mod.rule_of", "rule" to Names.heading("Evil Power"), "of" to Names.weaponNamed("Blasphemous Staff")) to it) }
    lustfulPenalty(m).takeIf { it != 0 }?.let { add(Tr.t("rolls.lustful_outnumber", "rule" to Names.rule("Lustful"), "model" to Names.modelNamed("Yoke Fiend")) to it) }
    leechPenalty(m).takeIf { it != 0 }?.let { add(Tr.t("rolls.leeching_same_piece", "rule" to Names.rule("Leeching Presence"), "model" to Names.modelNamed("Desecrated Saint")) to it) }
    hymnsPenalty(m).takeIf { it != 0 }?.let { add(Tr.t("mod.enemy_model_within", "rule" to Names.rule("Unholy Hymns"), "model" to Names.modelNamed("Chorister"), "r" to AuraRadius.HYMNS) to it) }
    addAll(campaignTest(m, what))
}
/** Campaign: Shell-shocked (Rulebook p.54) on every Success Roll, and Skill & Expertise (p.57) on the first one of the chosen ACTION, when the roll's label [what] tells the ACTION. */
private fun GameState.campaignTest(m: ModelState, what: String, now: Boolean = false): List<Pair<String, Int>> = buildList {
    if (m.shocked) add(Names.rule("Shell-shocked") to -1)
    if (expert(m, what, now)) add(Names.rule("Skill & Expertise") to 1)
}
/** Does Skill & Expertise add its die to a Success Roll labelled [what]? [now]: it is being rolled, so the ACTION under way tells it. */
internal fun GameState.expert(m: ModelState, what: String, now: Boolean = false): Boolean {
    val own = m.def.abilities.firstOrNull { it.startsWith("expertise-") } ?: return false
    if (m.id == active?.id && act.expertDone) return false
    if (now) return m.id == active?.id && act.doing?.name?.lowercase() == own.removePrefix("expertise-")
    return when (own.removePrefix("expertise-")) {
        "dash" -> what == "RISKY DASH"
        "charge" -> what == "DIVING CHARGE" || what == "CHARGE OF HATRED"
        "retreat" -> what == "CAUSE CONFUSION"
        "own" -> what.isNotEmpty() && what !in NO_ENTRY
        else -> false   // a Move: only the first roll of its route, which `routeTests` knows
    }
}
/** Labels of Success Rolls that are not part of an ACTION of the model's Warband Entry. */
private val NO_ENTRY = setOf("RISKY DASH", "DIVING CHARGE", "CHARGE OF HATRED", "CAUSE CONFUSION", "RISKY CLIMB", "RISKY JUMP", "RISKY WIRE", "DEFUSE MINE", "LEDGE", "RISKY TERRAIN", "RISKY PRAYER", "GOD IS WITH US!")

// ---------- Black Heart and Blood Markers on Success Rolls ----------
/** Sin Markers available to pay for Black Heart if `m` has it and has not cast it this activation, else 0. */
fun GameState.blackHeartSin(m: ModelState): Int =
    if ("black-heart" in m.def.abilities && "black-heart" !in m.spellsCast) spellBlood(m.side, m) else 0

/** Whether the owner of a model with Black Heart casts it before this roll (it costs 1 Sin Marker from any friendly DEMONIC model; casting is never automatic for a human). */
private fun GameState.wantsBlackHeart(m: ModelState, dice: Int, risky: Boolean, what: String): Boolean {
    if ("black-heart" !in m.def.abilities || "black-heart" in m.spellsCast || spellBlood(m.side, m) < 1) return false
    return choosers[m.side]?.castBlackHeart(this, m, dice, risky, what) ?: true
}

/** The roll's name for the log: the God is With Us! ACTION by its own (translated) name, other roll labels (RISKY DASH, TORTURE) as printed. */
private fun rollWhat(what: String): String = if (what == "GOD IS WITH US!") Names.rule("God is With Us! ACTION") else RollText.title(what)

/** The opponent's window to spend `m`'s Blood Markers (-1 DICE each) on a Success Roll for `m` that is not an attack on a model (attacks have their own step). Returns the dice left. */
private fun GameState.bloodOnTest(m: ModelState, dice: Int, what: String): Int {
    if (m.markers <= 0 || m === dragon) return dice   // Inexorable (Rulebook p.87)
    if (what == "TORTURE" && "mutual-satisfaction" in m.def.abilities) return dice   // Mutual Satisfaction: its Blood Markers cannot add -DICE to a Torture roll
    val cap = 6
    val j = (if (sideHas(1 - m.side, "overindulgence")) minOf(cap, m.markers) else opponentOf(m)?.spendOnTest(this, m, dice, what) ?: 0).coerceIn(0, minOf(cap, m.markers))
    if (j <= 0) return dice
    m.spendMarkers(j)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.the_opponent_spends_of_s", "j" to j, "m" to name(m), "j" to j, "what" to rollWhat(what)))
    rollNote(Tr.t("log.rolls.blood_markers_spent_by_the"), m.def.name, -j)
    return dice - j
}

/**
 * Dice for a Success Roll of `m` that is not an attack: the opponent's Blood Marker window, then `m`'s own Black Heart. [forced]: an enemy's ability makes
 * `m` do what needs the roll, so no markers may be spent to add -DICE (RULES-33, Rulebook p.15); the fixed penalties are not markers and stay.
 */
internal fun GameState.testDice(m: ModelState, dice0: Int, risky: Boolean, what: String, forced: Boolean = false): Int {
    val pen = lustfulPenalty(m)
    if (pen != 0) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.takes_dice_on", "m" to name(m), "what" to RollText.title(what), "rule" to Names.rule("Lustful"))); rollNote(Tr.t("log.rolls.outnumbering_its_foes", "model" to Names.modelNamed("Yoke Fiend"), "rule2" to Names.rule("Lustful")), m.def.name, pen) }
    val leech = leechPenalty(m)
    if (leech != 0) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.takes_dice_on", "m" to name(m), "what" to RollText.title(what), "rule" to Names.rule("Leeching Presence"))); rollNote(Tr.t("log.rolls.the_saint_touches_the_same", "rule" to Names.rule("Leeching Presence")), m.def.name, leech) }
    val hymns = hymnsPenalty(m)
    if (hymns != 0) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.takes_dice_on", "m" to name(m), "what" to RollText.title(what), "rule" to Names.rule("Unholy Hymns"))); rollNote(Tr.t("mod.enemy_model_within", "rule" to Names.rule("Unholy Hymns"), "model" to Names.modelNamed("Chorister"), "r" to AuraRadius.HYMNS), m.def.name, hymns) }
    val evil = evilPower(m, what)
    if (evil != 0) rollNote(Tr.t("mod.rule_of", "rule" to Names.heading("Evil Power"), "of" to Names.weaponNamed("Blasphemous Staff")), m.def.name, evil)
    var own = 0
    for ((label, n) in campaignTest(m, what, now = true)) { own += n; rollNote(label, m.def.name, n); if (n > 0) act.expertDone = true }
    val dice = dice0 + pen + leech + hymns + evil + own
    val d = if (forced) dice else bloodOnTest(m, dice, what)
    return if (m.id == active?.id) blackHeart(m, d, risky, what) else d
}

/** Casts Black Heart for `m` before a Success Roll if its side wants to and can pay: +1 DICE. Returns the dice to roll. */
internal fun GameState.blackHeart(m: ModelState, dice: Int, risky: Boolean, what: String): Int {
    if (!wantsBlackHeart(m, dice, risky, what) || !payBlood(1, m.side, m, "Black Heart")) return dice
    m.spellsCast += "black-heart"; note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.casts_dice", "m" to name(m), "rule" to Names.rule("Black Heart"))); rollNote(Tr.t("log.rolls.sin_marker_paid", "rule" to Names.rule("Black Heart")), m.def.name, 1)
    emitMotion(Motion.Special(m.id, Names.rule("Black Heart"), -1, FxStyle.spell("black-heart", true), spell = "black-heart"))
    return dice + 1
}

/** A Risky Success Roll for the active model. Two successes in one activation count toward Risk It All. */
internal fun GameState.riskySuccess(m: ModelState, rng: Rng, dice: Int = 0, why: String = "RISKY ROLL"): Boolean {
    val action = why != "RISKY TERRAIN"   // APP-73: rolled as the model activates, before it does anything
    if (acediaActive && m.id == active?.id) {
        acediaActive = false
        emit("$why - ${m.def.name}", m, null, emptyList(), "CHARM OF ACEDIA: AUTOMATIC SUCCESS", Tone.GOOD, success = action)
        if (++m.riskySuccesses >= 2) deed(m.side, "Risk It All", m)
        return true
    }
    var dice = testDice(m, dice, true, why)
    dice = blessRoll(m, dice, true, why)
    val rolled = eyeOfGod(m, why, dice, successDice(m.side, dice, rng), true, rng)
    val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
    if (!ok) riskyFailed = true
    val testLabel = when (why) { "AIM" -> "RISKY AIM"; "TREAT" -> "RISKY TREAT"; "GOD IS WITH US!" -> "RISKY PRAYER"; "FORTIFY" -> "RISKY FORTIFY"; "RISKY DASH", "RISKY CLIMB", "RISKY JUMP", "RISKY WIRE", "CHARGE OF HATRED", "DIVING CHARGE" -> why; else -> null }
    emit("$why - ${m.def.name}", m, null, listOf(successStep("RISKY", dice, rolled)), if (ok) "SUCCESS" else "FAILED - ACTIVATION ENDS", if (ok) Tone.GOOD else Tone.BAD, success = action,
        base = testLabel?.let { l -> { explainTest(m, l) } })
    if (ok && m.id == active?.id && ++m.riskySuccesses >= 2) deed(m.side, "Risk It All", m)
    return ok
}

/** Crooked Dice (campaign, Rulebook p.46): asked once a roll of [m] went badly ([bad]), until it is used. */
internal fun GameState.crooked(m: ModelState, what: String, first: tc.engine.dice.Pool.Rolled, bad: Boolean): Boolean {
    if (!bad || "crooked-dice" !in m.def.abilities || "crooked-dice" in m.usedUp || !m.alive) return false
    val rule = Names.rule("Crooked Dice")
    val card = ChoiceCard(rule, Tr.t("card.rolls.crooked", "rule" to rule, "what" to what, "dice" to first.dice.joinToString(" ")), listOf(Tr.t("card.rolls.re_roll"), Tr.t("campaign.keep")), 0)
    if ((choosers[m.side]?.choose(this, card) ?: 0) != 0) return false
    m.usedUp += "crooked-dice"
    return true
}
internal fun GameState.crookedNote(m: ModelState, again: tc.engine.dice.Pool.Rolled) = note(Tr.t("log.rolls.crooked", "m" to name(m), "rule" to Names.rule("Crooked Dice"), "dice" to again.dice.joinToString(" ")))

/**
 * Eye of God (Observer, Mercenaries p.10): a failed Success Roll may be re-rolled; if any re-rolled die shows a 1 the roll is a Failure, the Observer is
 * taken Down and its Activation ends. Returns the roll that counts.
 */
internal fun GameState.eyeOfGod(m: ModelState, what: String, dice: Int, first: tc.engine.dice.Pool.Rolled, risky: Boolean, rng: Rng): tc.engine.dice.Pool.Rolled {
    if (crooked(m, RollText.title(what), first, SuccessRoll.classify(first.sum) == RollResult.FAILURE)) return SuccessRoll.rollDetailed(dice, rng).also { crookedNote(m, it) }
    if ("eye-of-god" !in m.def.abilities || !m.alive || SuccessRoll.classify(first.sum) != RollResult.FAILURE) return first
    val n = SuccessRoll.BASE + Math.abs(dice)
    val one = ((1 - Math.pow(5.0 / 6, n.toDouble())) * 100).toInt()
    val card = ChoiceCard(Names.rule("Eye of God"), Tr.t("card.rolls.failed_re_roll_all_dice", "what" to RollText.title(what), "v" to (first.dice.joinToString(" ")), "n" to n, "one" to one, "model" to Names.modelNamed("Observer")),
        listOf(Tr.t("card.rolls.re_roll"), Tr.t("card.rolls.keep_the_failure")), if (risky || n == 2 || (n == 3 && dice > 0)) 0 else 1)
    if ((choosers[m.side]?.choose(this, card) ?: card.suggested) != 0) return first
    val again = SuccessRoll.rollDetailed(dice, rng)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.re_rolls_and_gets", "m" to name(m), "v" to (first.dice.joinToString(" ")), "v2" to (again.dice.joinToString(" ")), "rule" to Names.rule("Eye of God")))
    rollNote(Tr.t("log.rolls.re_rolled_a", "sum" to first.sum, "rule" to Names.rule("Eye of God")), m.def.name, null)
    if (again.dice.none { it == 1 }) return again
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.a_the_roll_fails_and", "m" to name(m)))
    if (m.status == Status.ACTIVE) { addBlood(m, 1); m.status = Status.DOWN; if (m !in ledgeDue) ledgeDue += m }   // it may Fall once the ACTION this roll is part of is over
    if (m.id == active?.id) endAct(EndReason.TAKEN_DOWN)
    return tc.engine.dice.Pool.Rolled(again.dice, again.kept, again.sum.coerceIn(3, 6))
}

// ---------- elemental protection and terrain hazards (Injuries that do not come from an attack) ----------
/**
 * INJURY DICE a target's kit takes away from an attack with the FIRE and/or GAS Keyword, even one that ignores armour: Alchemist Armour (Protection From Harm,
 * FIRE or GAS), a Fire Shield (Flame Repellent, FIRE) and a Takwin Homunculus's Elemental Resistance (FIRE or GAS). (label, -1 DICE)
 */
fun GameState.elementalGuard(t: ModelState, fire: Boolean, gas: Boolean): List<Pair<String, Int>> = buildList {
    val gear = data.gearOf(t.def)
    if ((fire || gas) && gear.any { "PROTECTION FROM HARM" in it.tags }) add(Tr.t("mod.rule_of", "rule" to Names.rule("Alchemist Armour"), "of" to Names.heading("Protection From Harm")) to -1)
    if (fire && gear.any { it.id == "fire-shield" }) add(Tr.t("mod.rule_of", "rule" to Names.rule("Fire Shield"), "of" to Names.heading("Flame Repellent")) to -1)
    if ((fire || gas) && gear.any { it.id == "formula-elemental-resistance" }) add(Tr.t("mod.formula", "rule" to Names.rule("Elemental Resistance")) to -1)
}

/** The Injury Roll of DANGEROUS TERRAIN at [c]; on an Elemental Obstacle of GAS or SHRAPNEL (Chemistry & Alchemy) the Keyword adds its Blood Marker, as FIRE does. */
internal fun GameState.terrainInjury(t: ModelState, c: Pos, rng: Rng) {
    val kw = board.elements[c]
    if (kw == "SHRAPNEL") galeroBlessing(t)
    applyHazardInjury(t, 0, rng, Tr.t("card.rolls.is_injured"), fire = board.ablaze(c))
    if (kw != null && kw != "FIRE" && t.alive && !negates(t, kw)) { addBlood(t, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.blood_marker_on", "kw" to kw, "t" to name(t))) }
}

/** Applies an Injury Table result that did not come from an attack (falls, Dangerous terrain). */
/** Standfast (Machine Armour, New Antioch p.13; Ducal Winged Armour, Rulebook p.70): a Down result on the Injury Table, whatever caused the roll, is a Minor Hit instead. */
internal fun GameState.standfast(t: ModelState, outcome: InjuryOutcome): InjuryOutcome {
    if (outcome != InjuryOutcome.DOWN) return outcome
    val armour = data.gearOf(t.def).firstOrNull { "STANDFAST" in it.tags } ?: return skillDown(t)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.attacks.s_standfast_down_is_treated", "t" to name(t), "rule" to Names.rule(armour.name)))
    return InjuryOutcome.MINOR_HIT
}

/** Campaign Skills against a Down result (Rulebook pp.56-57): Sixth Sense with no Blood Markers, then the first time in the game Hard as Nails or Stand Firm. */
private fun GameState.skillDown(t: ModelState): InjuryOutcome {
    fun says(rule: String, to: InjuryOutcome): InjuryOutcome { note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.down_counts_as", "t" to name(t), "rule" to Names.rule(rule), "outcome" to to.label())); return to }
    if ("sixth-sense" in t.def.abilities && t.markers == 0) return says("Sixth Sense", InjuryOutcome.MINOR_HIT)
    if ("first-down" in t.usedUp) return InjuryOutcome.DOWN
    val nails = "hard-as-nails" in t.def.abilities
    if (!nails && "stand-firm" !in t.def.abilities) return InjuryOutcome.DOWN
    t.usedUp += "first-down"
    return if (nails) says("Hard as Nails", InjuryOutcome.NO_EFFECT) else says("Stand Firm", InjuryOutcome.MINOR_HIT)
}
/** Sixth Sense on a TOUGH model (Rulebook p.57): the Down that TOUGH, once per game, makes of an Out of Action becomes No Effect. */
internal fun GameState.toughSense(t: ModelState, outcome: InjuryOutcome): InjuryOutcome {
    if ("sixth-sense" !in t.def.abilities) return outcome
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.down_counts_as", "t" to name(t), "rule" to Names.rule("Sixth Sense"), "outcome" to InjuryOutcome.NO_EFFECT.label()))
    return InjuryOutcome.NO_EFFECT
}

internal fun GameState.applyHazardInjury(t: ModelState, dice0: Int, rng: Rng, why: String, armour: Boolean = true, fire: Boolean = false, sumAll: Int = 0, mod: Int = 0, gas: Boolean = false) {
    val stood = t.status == Status.ACTIVE
    // DANGEROUS TERRAIN (FIRE) (Undo Creation, Wrath): the Injury Roll carries the FIRE Keyword, so an Alchemist's Protection From Harm takes away a die.
    // Chest Wound (campaign, Rulebook p.54)
    val chest = if ("injury-chest-wound" in t.def.abilities) 1.also { note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.s_injury_dice", "t" to name(t), "label" to Names.rule("Chest Wound"), "d" to "+1")) } else 0
    val dice = dice0 + chest + (if (t === dragon) -1 else 0) + elementalGuard(t, fire, gas).sumOf { (label, d) -> note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.s_injury_dice", "t" to name(t), "label" to label, "d" to d)); d }
    val hmod = if (armour) -minOf(3, Resolver.armourOf(data, t.def.key)) + mod else mod
    // Seek Martyrdom (Trench Pilgrims): "rolling 4D6 and adding all 4 dice together"
    val hr = if (sumAll > 0) tc.engine.dice.Pool.rollDetailed(sumAll, sumAll, tc.engine.dice.Keep.ALL, rng, kind = tc.engine.dice.RollKind.INJURY) else Injury.rollDetailed(dice, false, rng)
    val total = hr.sum + hmod
    var outcome = Injury.classify(total)
    val hstep = injuryStep(dice, hmod, false, hr)
    emit("INJURY - ${t.def.name} ($why)", null, t, listOf(hstep), hstep.verdict, hstep.tone)
    outcome = onTheWheel(t, outcome)
    if (outcome == InjuryOutcome.OUT_OF_ACTION && mementoMori(t)) outcome = InjuryOutcome.NO_EFFECT
    if (outcome == InjuryOutcome.OUT_OF_ACTION && Resolver.hasTough(data, t.def.key) && !t.toughUsed) {
        t.toughUsed = true; outcome = InjuryOutcome.DOWN
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.s_tough_turns_out_of", "t" to name(t)))
        outcome = toughSense(t, outcome)
    }
    outcome = standfast(t, dragonOut(t, outcome, false, null))
    when (outcome) {
        InjuryOutcome.NO_EFFECT -> {}
        InjuryOutcome.MINOR_HIT -> addBlood(t, 1)
        InjuryOutcome.DOWN -> { addBlood(t, if (t.status == Status.DOWN) 2 else 1); t.status = Status.DOWN }
        InjuryOutcome.OUT_OF_ACTION -> {
            t.status = Status.OUT
            onOut(t)
        }
    }
    settleCrates()
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.outcome_line", "t" to name(t), "why" to why, "outcome" to outcome.label()))
    // FIRE: one more Blood Marker even on No Effect, but not for DEMONIC models or models with NEGATE FIRE.
    if (fire && outcome != InjuryOutcome.OUT_OF_ACTION && "DEMONIC" !in t.def.keywords && !negatesFire(t)) {
        val before = t.blood; addBlood(t, 1)
        if (t.blood > before) note(tc.engine.play.LogText.DETAIL + Tr.t("log.rolls.fire_blood_marker_on", "t" to name(t)))
    }
    if (t.id == active?.id && t.status != Status.ACTIVE) endAct(if (t.status == Status.OUT) EndReason.OUT_OF_ACTION else EndReason.TAKEN_DOWN)
    if (outcome == InjuryOutcome.OUT_OF_ACTION) checkElimination()
    if (stood && t.status == Status.DOWN) { if (t !in ledgeDue) ledgeDue += t; settleLedges(rng) }
}
