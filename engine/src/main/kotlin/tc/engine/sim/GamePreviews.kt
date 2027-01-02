package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.WeaponDef
import tc.engine.dice.AttackOdds
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import tc.engine.sim.GameState.Mine
import tc.engine.sim.GameState.Plan
import tc.engine.platform.HashSet
import tc.engine.platform.Math

// GameState, part: odds and explanations for the UI (route and charge tests, ACTION Success Rolls, attack and blast areas, the "How is this calculated?" explanations). Read-only previews. See docs/agent-reference.md, "sim/ file layout".

private fun GameState.holyWater(m: ModelState) = data.gearOf(m.def).any { "HOLY WATER" in it.tags }
/** The Risky Success Rolls a Move or Dash along `plan` will need, as (name, chance). Falls are injury rolls, not tests, so they are not listed. */
fun GameState.routeTests(m: ModelState, plan: Plan, dash: Boolean, heart: Boolean = false, silverNext: Boolean = false): List<Pair<String, Double>> {
    val out = ArrayList<Pair<String, Double>>()
    // Black Heart (cast ahead): its +1 DICE goes to the first Success Roll of the route, the one that is taken first
    var extra = if (heart && blackHeartSin(m) > 0) 1 else 0
    var six = silverNext && silver[m.side] > 0   // Luck of the Devil (Piece of Silver), armed: the same roll
    // APP-235: Lustful, Leeching Presence and Unholy Hymns are read where the model starts
    val fixed = fixedTestParts(m).sumOf { it.second }
    var move = !dash && "expertise-move" in m.def.abilities && !(m.id == active?.id && act.expertDone)   // Skill & Expertise (Rulebook p.57): the first roll of a Move
    fun add(label: String, dice0: Int = 0, always: Int = fixed) { val dice = dice0 + (if (move) 1 else 0); move = false; out += label to (if (six && !m.acedia) SuccessRoll.passWithSix(dice + always + extra).toDouble() else riskyChance(m, dice + always + extra)); extra = 0; six = false }
    if (dash && !act.dashed) add("RISKY DASH", dashDice(m) + agile(m) + lopingDash(m), fixedTestParts(m, "RISKY DASH").sumOf { it.second })
    if (isFlying(m)) { if (planHazards(m, plan).isNotEmpty()) add("RISKY WIRE"); return out }
    groundTests(m, plan.cells) { label, dice -> add(label, dice) }
    return out
}

/** Gives [add] each Risky Success Roll that walking [cells] takes, in order, with the DICE of the roll itself: Climb, Jump, Dangerous ground, Defuse Mine. */
private fun GameState.groundTests(m: ModelState, cells: List<Pos>, add: (String, Int) -> Unit) {
    var from = m.pos; var danger = dangerousTo(from, m)
    val halt = haltStep(m, cells)
    for ((i, c) in cells.withIndex()) {
        if (!levitates(m)) {
            if (if (cheb(from, c) > 1) climbsOver(from, c, m) || climbsAcross(from, c, m) else climbs(from, c, m)) add("RISKY CLIMB", climbDiceParts(m).sumOf { it.second })
            else if (jumpsOver(from, c, m)) add("RISKY JUMP", agile(m) + athletic(m))
        }
        if (dangerousTo(c, m) && !danger) add("RISKY WIRE", 0)
        if (dangerousTo(c, m)) danger = true
        // Defuse Mine (Prussia p.29): listed only when the model will halt for the mine (as `checkMines` does), which ends the route; a player is asked on the way
        if (i == halt) { add("DEFUSE MINE", 0); return }
        from = c
    }
}

/** MOVE-28: the chance that a charge along [plan], over obstacles, passes every Risky Success Roll of its route; 1 for a clear one. */
fun GameState.roughChance(m: ModelState, plan: Plan): Double = if (!plan.rough) 1.0 else roughTests(m, plan, fixedTestParts(m).sumOf { it.second }, first = true).fold(1.0) { p, (_, c) -> p * c }
/** The rolls of a charge's route over obstacles; [first]: the first of them is the first roll of the Charge, which Skill & Expertise adds its die to (Rulebook p.57). */
private fun GameState.roughTests(m: ModelState, plan: Plan, fixed: Int, first: Boolean): List<Pair<String, Double>> = buildList {
    groundTests(m, plan.cells) { label, dice -> add(label to riskyChance(m, fixed + dice + (if (first && isEmpty() && expert(m, "DIVING CHARGE")) 1 else 0))) }
}

/** Tests a Charge asks for besides the Charge Bonus: Charge of Hatred against a farther target, the rolls of a route over obstacles (`rough`), Defuse Mine where it is expected to halt, and the Diving Charge landing. */
fun GameState.chargeTests(m: ModelState, t: ModelState, dive: Boolean, rough: Boolean = false): List<Pair<String, Double>> {
    val out = ArrayList<Pair<String, Double>>()
    val fixed = fixedTestParts(m).sumOf { it.second }
    if ("charge-of-hatred" in m.def.abilities) {
        val closest = enemiesOf(m).filter { sees(m, it) }.minOfOrNull { apart(m, it) }
        if (closest != null && apart(m, t) > closest) out += "CHARGE OF HATRED" to riskyChance(m, fixed + (if (expert(m, "CHARGE OF HATRED")) 1 else 0))
    }
    if (rough) chargePlan(m, t, rough = true)?.let { out += roughTests(m, it, fixed, out.isEmpty()) }
    else if (mines.isNotEmpty() && (chargePlan(m, t, dive) ?: shortCharge(m, t))?.let { haltStep(m, chargeCells(it)) >= 0 } == true) out += "DEFUSE MINE" to riskyChance(m, fixed)
    if (dive) out += "DIVING CHARGE" to riskyChance(m, fixed + agile(m) + athletic(m) + (if (out.isEmpty() && expert(m, "DIVING CHARGE")) 1 else 0))
    return out
}

/** Tend to the Flock (campaign, Rulebook p.48): +2 DICE to an ACTION that removes Blood or Infection Markers from a friend. */
private fun GameState.tending(m: ModelState, a: Action.Cast, t: ModelState?): List<Pair<String, Int>> =
    if ("tend-to-the-flock" in m.def.abilities && a.cmd != "stand" && a.spell in TENDING && t?.side == m.side && t.markers > 0) listOf(Names.rule("Tend to the Flock") to 2) else emptyList()
private val TENDING = setOf("treat", "arise-and-be-healed", "gift-of-the-sacrament", "laying-on-of-hands", "school-of-medicine", "ilm-al-mizan", "purifying-rite")

/**
 * The Success Roll a special ACTION or spell asks for: its printed dice, whether it is Risky, and what success and failure do; null if it needs no roll.
 * `vs` is the model rolled against when the ACTION rolls once per model (Living Battering Ram). `doSpecial` and `doCast` roll exactly these dice.
 */
fun GameState.actionRoll(m: ModelState, a: Action.Cast, vs: ModelState? = null): ActionRoll? {
    val t = vs ?: a.targetId.takeIf { it >= 0 }?.let { model(it) }
    val tn = t?.def?.name ?: Tr.t("preview.the_model")
    val self = t?.id == m.id
    fun r(title: String, risky: Boolean, pass: String, fail: String, src: String, vararg parts: Pair<String, Int>) =
        ActionRoll(title, (parts.toList() + tending(m, a, t)).filter { it.second != 0 }, risky, pass, fail, src, when (a.spell) { "torture" -> "TORTURE"; "necrotic-gaze" -> "NECROTIC GAZE"; else -> "" })
    val ends = Tr.t("preview.nothing_happens_and_the_activation")
    return when (a.spell) {
        CLAIM_RELIC -> r(Tr.t("scene.claim_action"), false, Tr.t("scene.claim_pass", "n" to (markerOf(a)?.number ?: 0)), Tr.t("scene.claim_fail"), Tr.t("deed.source.page", "page" to 81))
        in MARKER_ATTACKS -> cacheRoll(m, a)
        in TRAIN_ACTIONS -> trainRoll(a)
        "aim" -> r(Tr.t("preview.text", "rule" to Names.rule("Aim ACTION")), true, Tr.t("preview.dice_to_this_model_s"), ends, Tr.t("preview.new_antioch_p"), Tr.t("preview.text", "rule" to Names.rule("Aim ACTION")) to 2)
        "god-is-with-us" -> r(Tr.t("preview.text", "rule" to Names.rule("God is With Us! ACTION")), true, Tr.t("preview.blessing_marker_next_to", "v" to (if (self) Tr.t("preview.this_model") else tn)), ends, Tr.t("preview.new_antioch_prussia", "model" to Names.modelNamed("Trench Cleric"), "model2" to Names.modelNamed("Feldkaplan")))
        "treat" -> r(Tr.t("preview.treat_action"), true, if (a.cmd == "stand") Tr.t("preview.stands_up", "tn" to tn) else Tr.t("preview.blood_marker_removed_from", "v" to (if (self) Tr.t("preview.this_model") else tn)), ends, Tr.t("preview.rulebook_p", "rule" to Names.rule("Medi-kit")),
            Tr.t("preview.text", "rule" to Names.rule("Expert Medic")) to (if ("expert-medic" in m.def.abilities) 2 else 0), Tr.t("preview.text", "rule" to Names.rule("Holy Water of Lalibela")) to (if (holyWater(m)) 1 else 0))
        "arise-and-be-healed" -> r(Tr.t("preview.text", "rule" to Names.rule("Arise and be Healed! ACTION")), true, Tr.t("preview.stands_up_and_loses_up", "v" to (if (self) Tr.t("preview.this_model") else tn)), ends, Tr.t("preview.new_antioch_papal_states_ire"),
            Tr.t("preview.text", "rule" to Names.rule("Holy Water of Lalibela")) to (if (holyWater(m)) 1 else 0))
        "away-serpents" -> r(Tr.t("preview.text", "rule" to Names.rule("Away Serpents! ACTION")), true, Tr.t("preview.is_taken_down", "tn" to tn), ends, Tr.t("preview.new_antioch_variant", "variant" to Names.variantNamed("Éire Rangers")),
            Tr.t("preview.target_on_a_mm_base") to (if ((t?.def?.baseMm ?: 0) >= 40) -1 else 0))
        "overwhelming-gaze" -> r(Names.rule("Eye of Beelzebub"), false, Tr.t("preview.gaze_pass", "t" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.patron", "p" to 45))
        "ruinous-gospel" -> r(Names.rule("Silvered Tongue"), false, Tr.t("preview.gospel_pass", "t" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.patron", "p" to 45))
        "sympathetic-exchange" -> r(Names.rule("Blood Sacrifice"), false, Tr.t("preview.exchange_pass", "t" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.patron", "p" to 47))
        "fire-and-brimstone" -> r(Names.rule("Hellfire"), false, Tr.t("preview.brimstone_pass", "t" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.patron", "p" to 47))
        "river-of-woe" -> r(Names.rule("Lash of Acheron"), false, Tr.t("preview.woe_pass", "t" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.patron", "p" to 47))
        "corrupt-the-earth" -> r(Names.rule("Deceit of Beelzebub"), true, Tr.t("preview.corrupt_pass", "t" to tn), ends, Tr.t("preview.patron", "p" to 48))
        "divine-protection" -> r(Names.rule("Warrior's Prayer"), true, Tr.t("preview.prayer_pass"), ends, Tr.t("preview.patron", "p" to 50))
        "hide", "fade" -> r(if (a.spell == "hide") Tr.t("preview.text", "rule" to Names.rule("Hide ACTION")) else Tr.t("preview.text", "rule" to Names.rule("Fade ACTION")), true, Tr.t("preview.enemies_cannot_choose_this_model"), ends,
            if (a.spell == "hide") Tr.t("preview.heretic_legions_p", "model" to Names.modelNamed("Death Commando")) else Tr.t("preview.heretic_naval_raiders_p", "model" to Names.modelNamed("Abyssal Commando")), (if (a.spell == "hide") Tr.t("preview.text", "rule" to Names.rule("Hide ACTION")) else Tr.t("preview.text", "rule" to Names.rule("Fade ACTION"))) to 1)
        "voice-of-god" -> r(Tr.t("preview.action", "rule" to Names.rule("Voice of God")), true, Tr.t("preview.this_activation_ends_and_is", "tn" to tn), ends, Tr.t("preview.mercenaries_p"))
        "combat-deployment" -> r(Tr.t("preview.combat_deployment_action"), true, Tr.t("preview.the_is_set_up_within", "rule" to Names.rule("Anqa Guard")), ends, Tr.t("preview.sultanate_p", "rule" to Names.rule("Anqa Guard")), Tr.t("preview.combat_deployment_action") to 2)
        HORN_OF_JOSHUA -> r(Names.heading("Blow Thy Horn ACTION"), true, Tr.t("preview.glory_horn"), ends, Tr.t("preview.patron", "p" to 70), Names.rule("Horn of Joshua") to 1)
        WRIT -> r(Names.heading("Words of Absolution ACTION"), false, Tr.t("preview.glory_writ", "t" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.patron", "p" to 75))
        "puppet-master" -> r(Tr.t("preview.text", "rule" to Names.rule("Puppet Master ACTION")), true, Tr.t("preview.you_may_move_up_to", "tn" to tn), ends, Tr.t("preview.heretic_legions_p_heretic_naval"))
        "price-of-greed" -> r(Tr.t("preview.text", "rule" to Names.rule("Price of Greed ACTION")), true, Tr.t("preview.an_injury_roll_for_injury", "tn" to tn), ends, Tr.t("preview.heretic_legions_variant", "variant" to Names.variantNamed("Knights of Avarice")))
        "fortify" -> r(Tr.t("preview.text", "rule" to Names.rule("Fortify ACTION")), true, Tr.t("preview.this_model_has_cover_until"), ends, Tr.t("preview.sultanate_p_prussia_p"))
        "set-mine" -> r(Tr.t("preview.text", "rule" to Names.rule("Set Mine ACTION")), false, Tr.t("preview.the_terrain_piece_gains_mined"), Tr.t("preview.nothing_happens"), Tr.t("preview.sultanate_p_prussia_p_2"), Tr.t("preview.text", "rule" to Names.rule("Set Mine ACTION")) to 2)
        "speak-a-blessing" -> r(Tr.t("preview.speak_a_blessing_action"), false, Tr.t("preview.blessing_marker_next_to_2", "tn" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.rulebook_p_2", "rule" to Names.rule("Book of Battle Prayers")))
        "devour-the-guilty" ->
            if (t != null && t.side != m.side) r(Tr.t("preview.text", "rule" to Names.rule("Devour the Guilty ACTION")), true, Tr.t("preview.is_devoured", "tn" to tn), ends, Tr.t("preview.mercenaries_p_2"))
            else r(Tr.t("preview.text", "rule" to Names.rule("Devour the Guilty ACTION")), false, Tr.t("preview.is_devoured", "tn" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.mercenaries_p_2"), Tr.t("preview.devouring_a_friendly_model") to 1)
        "day-of-his-wrath" -> r(Tr.t("preview.text", "rule" to Names.rule("Day of His Wrath ACTION")), true, Tr.t("preview.an_ignore_armour_injury_roll", "tn" to tn), ends, Tr.t("preview.trench_pilgrims_cavalcade"))
        "loudspeakers" -> r(Tr.t("preview.text", "rule" to Names.rule("Loudspeakers ACTION")), true, Tr.t("preview.friends_within_make_a_forced"), ends, Tr.t("preview.trench_pilgrims", "model" to Names.modelNamed("War Prophet")), Tr.t("preview.loudspeakers") to 2)
        "ammunition-sacrament" -> r(Tr.t("preview.text", "rule" to Names.rule("Ammunition Sacrament ACTION")), true, Tr.t("preview.for_until_the_end_of", "v" to SACRAMENTS[a.cmd], "tn" to tn), ends, Tr.t("preview.mercenaries"))
        "gift-of-the-sacrament" -> r(Tr.t("preview.text", "rule" to Names.rule("Gift of the Sacrament ACTION")), false, Tr.t("preview.marker_removed_from_on_a", "v" to (if ((t?.infection ?: 0) > 0) Tr.t("preview.infection") else Tr.t("preview.blood")), "v2" to (if (self) Tr.t("preview.this_model") else tn)), Tr.t("preview.nothing_happens"), Tr.t("preview.procession"))
        "laying-on-of-hands" -> r(Tr.t("preview.text", "rule" to Names.rule("Laying on of Hands ACTION")), false, Tr.t("preview.blood_marker_removed_from_on", "v" to (if (self) Tr.t("preview.this_model") else tn)), Tr.t("preview.nothing_happens"), Tr.t("preview.trench_pilgrims", "model" to Names.modelNamed("War Prophet")))
        "enforced-orthodoxy" -> r(Tr.t("preview.text", "rule" to Names.rule("Enforced Orthodoxy ACTION")), true, Tr.t("preview.every_friendly_down_model_within"), ends, Tr.t("preview.trench_pilgrims", "model" to Names.modelNamed("Castigator")), Tr.t("preview.enforced_orthodoxy") to 1)
        "school-of-medicine" -> r(Tr.t("preview.school_of_action", "rule" to Names.rule("Medicine")), false, if (a.cmd == "stand") Tr.t("preview.stands_up", "tn" to tn) else Tr.t("preview.removed_from", "v" to (if ((t?.infection ?: 0) > 0) Tr.t("preview.infection_marker") else Tr.t("preview.blood_markers")), "v2" to (if (self) Tr.t("preview.this_model") else tn)), Tr.t("preview.nothing_happens"), Tr.t("preview.sultanate_p_2"),
            Tr.t("preview.school_of", "rule" to Names.rule("Medicine")) to 1)
        "elemental-change" -> r(Tr.t("preview.text", "rule" to Names.rule("Elemental Change ACTION")), true, Tr.t("preview.the_weapons_element_becomes", "cmd" to a.cmd), ends, Tr.t("preview.sultanate_p_3"))
        "ilm-al-mizan" -> r(Tr.t("preview.ilm_al_mizan_action"), true, Tr.t("preview.stands_up_and_loses_up_2", "tn" to tn), ends, Tr.t("preview.sultanate_p_4"))
        "torture" -> {
            val (sin, missSin) = t?.let { tortureSin(m, it) } ?: (1 to 0)
            val down = t?.status == Status.DOWN
            val pass = if (down && gruesome(t!!)) "preview.torture_gruesome" else if (down) "preview.torture_down" else "preview.is_taken_down_no_injury"
            r(Tr.t("preview.torture_action_melee_attack"), false, Tr.n(pass, sin, "tn" to tn), if (missSin == 0) Tr.t("preview.nothing_happens") else Tr.n("preview.torture_gruesome_miss", missSin), Tr.t("preview.court_p"),
                Tr.t("preview.melee_stat") to (m.def.melee ?: 0), Tr.t("preview.text", "rule" to Names.rule("Mutual Satisfaction")) to (if ("mutual-satisfaction" in m.def.abilities) 2 else 0))
        }
        "battering-ram" -> if (t == null) null else r(Tr.t("preview.against", "tn" to tn, "rule" to Names.rule("Living Battering Ram")), false, Tr.t("preview.is_taken_down", "tn" to tn), Tr.t("preview.stays_standing", "tn" to tn), Tr.t("preview.sultanate_p_5"),
            Tr.t("preview.target_on_a_mm_base") to (if (t.def.baseMm >= 40) -1 else 0))
        "necrotic-gaze" -> if (t == null) null else r(Tr.t("preview.ranged_attack", "rule" to Names.rule("Necrotic Gaze")), false, Tr.t("preview.no_injury_roll_s_blood", "tn" to tn), Tr.t("preview.nothing_happens"), Tr.t("preview.mercenaries_p_3"),
            Tr.t("preview.ranged_stat") to (m.def.ranged ?: 0), *gazeParts(m, t).toTypedArray())
        else -> null
    }
}

/** Chance that [actionRoll] succeeds, before any choice (Blood Markers the opponent spends, Blessing Markers or Black Heart you spend). */
fun GameState.actionChance(m: ModelState, r: ActionRoll): Double {
    val net = r.net + fixedTestParts(m, r.what).sumOf { it.second }
    return if (r.risky) riskyChance(m, net) else SuccessRoll.passChance(net).toDouble()
}

/**
 * Rules of `m` that need or change a Success Roll but are not simulated (their rule text says so): the panel shows "not simulated" for them instead of numbers.
 * No rule is listed today (DOCS-16); kept for one added later.
 */
fun GameState.notSimulatedRolls(m: ModelState): List<Pair<String, String>> = m.def.abilities.mapNotNull { id ->
    val text = tc.engine.data.RuleInfo.text(id) ?: return@mapNotNull null
    val book = tc.engine.data.RuleInfo.bookText(id).orEmpty()
    if (namesUnplayedRoll(book)) (tc.engine.data.RuleInfo.name(id) ?: data.rules[id]?.name ?: id) to text else null
}

/** Whether a rule's book text says it needs a Success Roll that the game does not play. */
fun namesUnplayedRoll(book: String): Boolean = "Not simulated" in book && "Success Roll" in book

/** The success test a special ACTION asks for, as (name, chance), or null if it needs none. */
fun GameState.specialTest(m: ModelState, a: Action.Cast): Pair<String, Double>? = actionRoll(m, a)?.let { it.title to actionChance(m, it) }

/** How the chance of an ACTION's Success Roll comes about, for the calculations panel. */
fun GameState.explainAction(m: ModelState, a: Action.Cast, r: ActionRoll): tc.engine.rules.Explanation {
    val lines = ArrayList<tc.engine.rules.ExplainLine>()
    r.parts.forEach { (l, n) -> lines += diceLine(l, n, Names.model(m.def)) }
    fixedTestParts(m, r.what).forEach { (l, n) -> lines += diceLine(l, n, Names.model(m.def)) }
    val net = (r.parts + fixedTestParts(m, r.what)).sumOf { it.second }
    fun info(s: String) = tc.engine.rules.ExplainLine(s, Names.model(m.def), null, tc.engine.rules.Kind.INFO)
    if (m.markers > 0) lines += info(Tr.t("preview.your_opponent_may_spend_this", "markers" to m.markers))
    if (m.blessing > 0) lines += info(Tr.t("preview.you_may_spend_blessing_markers"))
    if (m.id == active?.id && blackHeartSin(m) > 0) lines += info(Tr.t("preview.you_may_pay_sin_marker", "rule" to Names.rule("Black Heart")))
    if (silver[m.side] > 0) lines += info(Tr.t("preview.you_may_use_silver", "rule" to Names.heading("Luck of the Devil"), "v" to tc.engine.rules.Explain.pct(SuccessRoll.passWithSix(net).toDouble())))
    val lanx = !r.risky && lanxRisky(m)
    val kind = when { r.risky -> Tr.t("preview.a_risky_success_roll"); lanx -> Tr.t("preview.a_success_roll_made_risky", "rule" to Names.rule("Lanx Ciborum Exquisitorum")); else -> Tr.t("preview.a_success_roll") }
    val fail = if (lanx) Tr.t("preview.nothing_happens_and_the_activation") else r.onFail
    val what = Tr.t("preview.takes_success_failure", "title" to r.title, "source" to r.source, "kind" to kind, "onPass" to r.onPass, "fail" to fail)
    val auto = if (r.risky && m.acedia) Tr.t("preview.the_next_risky_success_roll", "rule" to Names.rule("Charm of Acedia")) else null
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
 * Shoot with it is in [legalActions] with its points, so every rule that limits the ACTION applies, and no enemy needs to be in range or sight, APP-216);
 * the point is within range and Line of Sight, not a wall, and free (a model there is targeted as a model). A caller that asks about many points passes
 * [legal], that list worked out once.
 */
fun GameState.canShootPoint(m: ModelState, w: WeaponDef, at: Pos, legal: () -> List<Action> = { legalActions(points = true) }): Boolean =
    m.id == active?.id && pointBlast(w) && at.x in 0 until board.width && at.y in 0 until board.height && board.at(at) != Terrain.WALL &&
        baseAt(Pt.centreOf(at)) == null && (w.range == null || toPoint(m, at) <= w.range + Geometry.EPS) && toPoint(m, at) > minRange(w) && seesPoint(m, at) &&
        legal().any { it is Action.Shoot && it.weaponId == w.id && it.mode == "" }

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
        val cells = enemiesOf(m).flatMap { e -> (-r..r).flatMap { dx -> (-r..r).flatMap { dy -> board.levels(e.pos.x + dx, e.pos.y + dy) } } }.distinct()
            .filter { at -> at.x in 0 until board.width && at.y in 0 until board.height && board.at(at) != Terrain.WALL && baseAt(Pt.centreOf(at)) == null &&
                (w.range == null || toPoint(m, at) <= w.range + Geometry.EPS) && toPoint(m, at) > minRange(w) && seesPoint(m, at) }
        cells.mapNotNull { at ->
            val hit = blastHits(at, r, m, w = w).map { it.first }
            if (hit.isEmpty() || hit.any { it.side == m.side }) null else hit.map { it.id }.toSet().takeIf { seen.add(it) }?.let { at to it.size }
        }.sortedByDescending { it.second }.take(3).forEach { out += Action.Shoot(-1, wid, at = it.first) }
    }
    return out
}

/**
 * RULES-15: the Burning Inferno casts at a point worth weighing for the active model (the AI reads these next to [legalActions], as [pointShots]): for
 * each payable cost, the free cells around enemies whose blast catches no friend, one per distinct set of models caught, the 3 that catch the most enemies.
 */
fun GameState.infernoPointCasts(): List<Action.Cast> {
    val m = active ?: return emptyList()
    val out = ArrayList<Action.Cast>()
    for (c in infernoPointCosts(m)) {
        val seen = HashSet<Set<Int>>()
        val cells = enemiesOf(m).filter { within(m, it, 36 + c) }.flatMap { e -> (-c..c).flatMap { dx -> (-c..c).flatMap { dy -> board.levels(e.pos.x + dx, e.pos.y + dy) } } }.distinct()
            .filter { at -> infernoReason(m, at) == null }
        cells.mapNotNull { at ->
            val hit = blastHits(at, c, m).map { it.first }
            if (hit.isEmpty() || hit.any { it.side == m.side }) null else hit.map { it.id }.toSet().takeIf { seen.add(it) }?.let { at to it.size }
        }.sortedByDescending { it.second }.take(3).forEach { out += infernoAction(it.first, c) }
    }
    return out
}

/** The attack context of a shot at a point (Rulebook p.24): the shooter's own rules, range and height to the point; no Cover and no target's rules. */
fun GameState.pointContext(a: ModelState, w: WeaponDef, at: Pos): tc.engine.rules.AttackContext {
    val long = w.range != null && toPoint(a, at) * 2 > w.range
    val elevated = standing(a.pos, a) + elevBonus(a) - standing(at) >= 3
    val parts = buildList<Pair<String, Int>> {
        if (lustfulPenalty(a) != 0) add(Tr.t("preview.a_and_its_friends_outnumber", "model" to Names.modelNamed("Yoke Fiend"), "rule2" to Names.rule("Lustful")) to -1)
        if (leechPenalty(a) != 0) add(Tr.t("preview.a_touches_the_same_terrain", "rule" to Names.rule("Leeching Presence"), "model2" to Names.modelNamed("Desecrated Saint")) to -1)
        hymnsPenalty(a).let { if (it != 0) add(Tr.t("mod.enemy_model_within", "rule" to Names.rule("Unholy Hymns"), "model" to Names.modelNamed("Chorister"), "r" to AuraRadius.HYMNS) to it) }
        if ("petty-noble" in a.def.abilities && a.sin >= 3) add(Tr.t("preview.or_more_sin_markers", "rule" to Names.rule("Petty Noble")) to 1)
        if ("greedy" in a.def.abilities && models.any { it.side == a.side && it.id != a.id && it.onTable && it.alive && within(it, a, 3) }) add(Tr.t("preview.a_friendly_model_within", "rule" to Names.rule("Greedy")) to -1)
        if (a.id == active?.id && act.aimed) add(Tr.t("preview.text", "rule" to Names.rule("Aim ACTION")) to 2)
        smokePenalty(a.at, Pt.centreOf(at)).let { if (it != 0) add(Names.rule("Smokescreen") to it) }
        if (elevated && !ignoresElevated(w))
            if ("marksmanship-iron-wall" in a.def.abilities) add(Tr.t("preview.elevated_position_or_more_above", "rule" to Names.rule("Marksmanship of the Iron Wall")) to 2)
            else add(Tr.t("preview.elevated_position_or_more_above_2") to 1)
    }
    return tc.engine.rules.AttackContext(
        attackerId = a.def.key, weaponId = w.id, defenderId = a.def.key, pointTarget = true,
        range = if (long) tc.engine.rules.RangeBand.LONG else tc.engine.rules.RangeBand.SHORT,
        targetActivated = true, targetLiving = false, hitAdjust = parts.sumOf { it.second }, hitParts = parts, elevatedIgnored = elevated && ignoresElevated(w),
        critParts = if (proudStandard(a.side)) listOf(Tr.t("preview.text", "rule" to Names.rule("Proud Standard")) to 1) else emptyList(),
        profile = w.takeIf { it.id !in data.weapons },
        enforceLoadout = w.id != INFERNO_ATTACK,   // RULES-15: the spell's attack is not carried Battlekit
    )
}

/** The ground a blast of `r` inches centred on `c` (in cell `at`, at height `h`) covers: the cells within it, half a cell over, that see the cell `at` (APP-168: round, not square). */
private fun GameState.blastCells(at: Pos, c: Pt, h: Double, r: Int): Set<Pos> {
    val out = HashSet<Pos>()
    for (dx in -r - 1..r + 1) for (dy in -r - 1..r + 1) for (p in board.levels(at.x + dx, at.y + dy))
        if (BlastShape.toCell(board, c, h, p) <= r + 0.5 && pointSeesPoint(at, p)) out += p
    return out
}

/** APP-168: where the ball of the blast of `area` is, from the points its rules measure and look from (Rulebook p.24); null when it is no blast. */
fun GameState.blastAt(area: Area): BlastAt? {
    val at = area.center?.takeIf { area.radius > 0 && board.inBounds(it) } ?: return null
    val t = area.affected.firstOrNull { it.role == AreaRole.TARGET }?.model
    val c = t?.at ?: Pt.centreOf(at)
    return BlastAt(Geometry.toInches(c.x), standing(t?.pos ?: at, t), Geometry.toInches(c.y), area.radius.toDouble(),
        if (t == null) Sight.POINT else Geometry.bodyHeight(baseMm(t), heightMm(t)) * 0.55)
}

/** Who a shot at the point `at` affects if it hits (the resolver's own [blastHits]); on a Bombard everyone is only taken Down (Sultanate p.9). `r`: the blast's inches (the Sin paid for a Burning Inferno, RULES-15). */
fun GameState.pointArea(a: ModelState, w: WeaponDef, at: Pos, r: Int = blastRadius(w)): Area {
    val bombard = w.id == "murad-bombard"
    val hits = blastHits(at, r, a, w = w)
    val cells = blastCells(at, Pt.centreOf(at), standing(at), r)
    return Area(Tr.t("preview.blast_at_a_point", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "r" to r), cells, hits.map { (v, role) -> Affected(v, if (bombard) AreaRole.DOWN_ONLY else role) }, center = at, radius = r, scatter = "SCATTER" in w.tags)
}

/** A BLAST attack aimed at `t` (Rulebook p.24): the target, then every model the blast reaches if it hits. On a Bombard the others are only taken Down (Sultanate p.9). */
fun GameState.blastArea(a: ModelState, w: WeaponDef, t: ModelState, radius: Int): Area {
    val bombard = w.id == "murad-bombard"
    val others = blastHits(t.pos, radius, a, target = t, w = w).filter { it.first.id != t.id }.map { (v, role) -> Affected(v, if (bombard) AreaRole.DOWN_ONLY else role) }
    val cells = blastCells(t.pos, t.at, standing(t.pos, t), radius)
    return Area(Tr.t("preview.blast", "radius" to radius), cells, listOf(Affected(t, AreaRole.TARGET)) + others, t.pos, radius, "SCATTER" in w.tags)
}

/** The models a Shoot or Fight with `w` at `t` would affect when it reaches more than one model; null for a single-target attack. `cost`: Sin paid for a Burning Inferno. */
fun GameState.weaponArea(a: ModelState, w: WeaponDef, t: ModelState, cost: Int = 0): Area? = when {
    w.id == "flame-cannon" -> {
        val line = flameLine(a, t).toSet()
        Area(Tr.t("preview.greek_fire_a_line"), line, greekFireVictims(a, t).map { Affected(it, if (it.pos in line) AreaRole.LINE else AreaRole.NEAR_FRIEND) })
    }
    w.id == INFERNO_ATTACK -> if (cost > 0) blastArea(a, w, t, cost) else null
    blastRadius(w) > 0 -> blastArea(a, w, t, blastRadius(w))
    w.id == LOCUST_SPITTER -> swarmPath(a, w, t).takeIf { it.isNotEmpty() }?.let { v ->
        Area(Tr.t("preview.glory_swarm", "rule" to Names.heading("Devouring Swarm")), (v + t).map { it.pos }.toSet(), listOf(Affected(t, AreaRole.TARGET)) + v.map { Affected(it, AreaRole.PASS_THROUGH) })
    }
    w.id == MASTERWORK_JEZZAIL -> (8..12).mapNotNull { enhancedBulletsVictim(a, t, it) }.distinctBy { it.id }.takeIf { it.isNotEmpty() }?.let { v ->
        Area(Tr.t("preview.enhanced_bullets_the_closest_enemy"), (v + t).map { it.pos }.toSet(), listOf(Affected(t, AreaRole.TARGET)) + v.map { Affected(it, AreaRole.PASS_THROUGH) })
    }
    // Lance of Asmoday, New Sensations (Lust p.27): on a Critical every enemy within 2" of the target is taken Down (as the resolver picks them)
    w.id == "lance-of-asmoday" -> models.filter { it.onTable && it.alive && it.side != a.side && it.id != t.id && within(it, t, 2) }.takeIf { it.isNotEmpty() }?.let { v ->
        Area(Tr.t("preview.new_sensations_enemies_within_of"), (v + t).map { it.pos }.toSet(), listOf(Affected(t, AreaRole.TARGET)) + v.map { Affected(it, AreaRole.ON_CRITICAL) })
    }
    w.id == "tenderiser-maul" -> swingTargets(a, t).let { v ->
        Area(Tr.t("preview.swinging_blow_each_enemy_within"), v.map { it.pos }.toSet(), v.map { Affected(it, if (it.id == t.id) AreaRole.TARGET else AreaRole.EACH) })
    }
    else -> null
}

/** The models a spell or special ACTION would affect when it can reach more than one; null otherwise. */
fun GameState.castArea(m: ModelState, a: Action.Cast): Area? {
    val t = a.targetId.takeIf { it >= 0 }?.let { model(it) }
    return when (a.spell) {
        "burning-inferno" -> if (t != null) blastArea(m, data.weapon(INFERNO_ATTACK), t, a.cost)
            else infernoPoint(a)?.let { at -> pointArea(m, data.weapon(INFERNO_ATTACK), at, a.cost) }   // RULES-15: cast at a point
        "battering-ram" -> ramTargets(m).let { v -> Area(Tr.t("preview.each_enemy_model_within", "rule" to Names.rule("Living Battering Ram")), v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.EACH) }) }
        "raining-blood" -> a.cmd.split(',').filter { it.isNotBlank() }.map { model(it.toInt()) }.let { v ->
            Area(Tr.t("preview.enemies_within", "size" to v.size, "rule" to Names.rule("Raining Blood")), v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.MARKERS) })
        }
        "rend-the-world" -> {
            val end = a.cmdCell()
            Area(Tr.t("preview.rend_the_world_a_line", "endX" to end.x, "endY" to end.y), board.line(m.pos, end).toSet(), lineTouches(m, end).map { Affected(it, AreaRole.LINE) })
        }
        // A Slavemaster command to shoot or fight: the Yoke Fiend's own weapon area from where the Fiend stands
        "slavemaster" -> castAttack(m, a)?.let { ca -> weaponArea(ca.attacker, ca.weapon, ca.target) }
        "greedy-hearts" -> theftCandidates(m, "greedy-hearts", -1).let { v ->
            Area(Tr.t("preview.models_within_above_the_weregild", "rule" to Names.rule("Greedy Hearts")), v.map { it.pos }.toSet(), v.map { Affected(it, AreaRole.MARKERS) })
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
        "slavemaster" -> a.cmd.split(':').takeIf { it.size == 3 }?.let { p -> CastAttack(t, data.weapon(p[2]), model(p[1].toInt()), 0) }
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
        else if (w != null && area.center != null && (pointBlast(w) || w.id == INFERNO_ATTACK)) cache.get(pointContext(a, w, area.center)).second.pHit.toDouble()   // a shot (or Burning Inferno, RULES-15) at a point
        else 1.0
    return area.affected.map { (v, role) ->
        val tough = Resolver.hasTough(data, v.def.key) && !v.toughUsed
        when (role) {
            AreaRole.TARGET, AreaRole.EACH ->
                if (w != null) cache.get(attackContext(a, w, v, infernoPaid = cost, infernoDirectHit = role == AreaRole.TARGET)).second.let { o -> AffectedOdds(v, role, o.pHit.toDouble(), o.pDownOrWorse.toDouble(), o.pOutOfAction.toDouble(), "", tough, o.pWound.toDouble()) }
                else { val p = cast?.let { c -> actionRoll(a, c, v) }?.let { actionChance(a, it) } ?: 0.0; AffectedOdds(v, role, p, p, 0.0, Tr.t("preview.taken_down_on_a_success")) }
            AreaRole.BLAST, AreaRole.NEAR_FRIEND, AreaRole.LINE ->
                if (w != null) {
                    val o = cache.odds(cache.get(attackContext(a, w, v, infernoPaid = cost, blastAt = target?.at ?: area.center?.let { Pt.centreOf(it) })).first.spec.copy(autoHit = true))
                    AffectedOdds(v, role, pMain, pMain * o.pDownOrWorse.toDouble(), pMain * o.pOutOfAction.toDouble(), "", tough, pMain * o.pWound.toDouble())
                } else AffectedOdds(v, role, 1.0, 0.0, 0.0, if (cast?.spell == "rend-the-world") Tr.t("preview.blood_markers_equal_to_the") else "")
            AreaRole.PASS_THROUGH -> {
                // the chance the Success Roll is a total that carries the shot to this model, times its Injury Roll
                val net = cache.get(attackContext(a, w!!, target!!)).first.spec.hitNet
                val p = if (w.id == LOCUST_SPITTER) pMain else SuccessRoll.sumDistribution(net).probWhere { s -> enhancedBulletsVictim(a, target, s)?.id == v.id }.toDouble()
                val o = cache.odds(cache.get(attackContext(a, w, v)).first.spec.copy(autoHit = true))
                AffectedOdds(v, role, p, p * o.pDownOrWorse.toDouble(), p * o.pOutOfAction.toDouble(), "", tough, p * o.pWound.toDouble())
            }
            AreaRole.DOWN_ONLY -> AffectedOdds(v, role, pMain, pMain, 0.0, Tr.t("preview.taken_down_no_injury_roll"))
            AreaRole.ON_CRITICAL -> {
                val spec = cache.get(attackContext(a, w!!, target!!)).first.spec
                val p = if (spec.autoHit) 0.0 else SuccessRoll.probabilities(spec.hitNet, spec.critAt).getValue(tc.engine.dice.RollResult.CRITICAL).toDouble()
                AffectedOdds(v, role, p, if (v.status == Status.DOWN) 0.0 else p, 0.0, Tr.t("preview.taken_down_on_a_critical"))
            }
            AreaRole.MARKERS -> AffectedOdds(v, role, 1.0, 0.0, 0.0, when (cast?.spell) { "raining-blood" -> Tr.t("preview.blood_marker"); "greedy-hearts" -> Tr.t("preview.its_markers_can_be_taken"); else -> "" })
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
        rules += info(Tr.t("preview.rulebook_p_one_success_roll", "radius" to area.radius))
        rules += info(Tr.t("preview.each_other_model_s_chance"))
    }
    if (weapon?.id == INFERNO_ATTACK) rules += info(Tr.t("preview.court_p_the_sin_markers", "rule" to Names.rule("Burning Inferno")))
    if (weapon?.id == MASTERWORK_JEZZAIL) rules += info(Tr.t("preview.enhanced_bullets_sultanate_p_no", "weapon" to Names.weaponNamed("Masterwork Jezzail")))
    if (area.scatter) rules += info(Tr.t("preview.scatter_rulebook_p_on_a"))
    val people = rows.map { r ->
        val who = "${Names.model(r.model.def)}${if (r.model.side == a.side) " " + Tr.t("preview.yours") else ""}: ${r.role.text}"
        val odds = if (r.role == AreaRole.MARKERS || (r.role == AreaRole.LINE && weapon == null)) "" else
            if (r.role == AreaRole.DOWN_ONLY || (weapon == null && r.role == AreaRole.EACH)) " " + Tr.t("preview.down", "v" to pct(r.pDown)) else " " + Tr.t("preview.hit_down_or_worse_out", "v" to pct(r.pHit), "v2" to pct(r.pDown), "v3" to pct(r.pOut))
        info(who + odds + (if (r.note.isNotEmpty()) " · ${r.note}" else "") + (if (r.tough) " " + Tr.t("preview.tough_first_out_of_action") else ""))
    }
    val friends = rows.count { it.model.side == a.side }
    return tc.engine.rules.Explanation(Tr.t("preview.who_is_affected"), Tr.n("preview.model", rows.size, "v2" to (if (friends > 0) Tr.t("preview.of_yours", "friends" to friends) else "")),
        listOf(tc.engine.rules.ExplainSection(Tr.t("preview.area"), rules), tc.engine.rules.ExplainSection(Tr.t("preview.models", "size" to rows.size), people)))
}


// ---------- explanations of the odds (for the UI) ----------
private fun GameState.diceLine(label: String, n: Int, source: String = "") = tc.engine.rules.ExplainLine(label, source, n, tc.engine.rules.Kind.DICE)

/** How a test's chance comes about: the dice it starts with, where the extra ones come from, and the roll. `label` is the name `routeTests`, `chargeTests` or `specialTest` gave it. */
fun GameState.explainTest(m: ModelState, label: String): tc.engine.rules.Explanation {
    val dice = ArrayList<tc.engine.rules.ExplainLine>()
    val what = when (label) {
        "RISKY DASH" -> {
            (dashDiceParts(m) + agileParts(m)).forEach { (l, n) -> dice += diceLine(l, n, Names.model(m.def)) }
            if (lopingDash(m) != 0) dice += diceLine(Names.rule(data.rule(listOf("loping-dash", "fast-as-lightning", "frightening-speed").first { it in m.def.abilities }).name), lopingDash(m), Names.model(m.def))
            Tr.t("preview.dash_before_the_extra_movement")
        }
        "RISKY AIM" -> { dice += diceLine(Tr.t("preview.text", "rule" to Names.rule("Aim ACTION")), 2, m.def.name); Tr.t("preview.aim_a_risky_success_roll") }
        "RISKY TREAT" -> { if ("expert-medic" in m.def.abilities) dice += diceLine(Tr.t("preview.text", "rule" to Names.rule("Expert Medic")), 2, m.def.name); if (holyWater(m)) dice += diceLine(Tr.t("preview.text", "rule" to Names.rule("Holy Water of Lalibela")), 1, m.def.name); Tr.t("preview.treat_a_risky_success_roll") }
        "RISKY ARISE" -> { if (holyWater(m)) dice += diceLine(Tr.t("preview.text", "rule" to Names.rule("Holy Water of Lalibela")), 1, m.def.name); Tr.t("preview.arise_and_be_healed_a") }
        "RISKY SERPENTS" -> Tr.t("preview.away_serpents_a_risky_success")
        "SET MINE" -> { dice += diceLine(Tr.t("preview.set_mine"), 2, m.def.name); Tr.t("preview.set_mine_a_success_roll") }
        "RISKY CLIMB" -> { climbDiceParts(m).forEach { (l, n) -> dice += diceLine(l, n, Names.model(m.def)) }; Tr.t("preview.climbing_a_sheer_surface_a") }
        "RISKY JUMP" -> { agileParts(m).forEach { (l, n) -> dice += diceLine(l, n, Names.model(m.def)) }; if (athletic(m) != 0) dice += diceLine(Names.rule("Athletic"), 1, Names.model(m.def)); Tr.t("preview.jumping_a_gap_a_risky") }
        "RISKY WIRE" -> Tr.t("preview.entering_dangerous_ground_barbed_wire")
        "CHARGE OF HATRED" -> Tr.t("preview.charging_a_target_that_is", "rule" to Names.rule("Charge of Hatred"))
        "DIVING CHARGE" -> { agileParts(m).forEach { (l, n) -> dice += diceLine(l, n, Names.model(m.def)) }; if (athletic(m) != 0) dice += diceLine(Names.rule("Athletic"), 1, Names.model(m.def)); Tr.t("preview.diving_charge_a_risky_success") }
        "RISKY PRAYER" -> Tr.t("preview.god_is_with_us_a")
        "LEDGE" -> Tr.t("preview.taken_down_beside_a_ledge")
        "RISKY FORTIFY" -> Tr.t("preview.fortify_a_risky_success_roll")
        "DEFUSE MINE" -> Tr.t("preview.prussia_p_the_halts_at", "model" to Names.modelNamed("Combat Engineer"), "rule2" to Names.rule("Defuse Mine"))
        else -> Tr.t("preview.a_risky_success_roll_a")
    }
    fixedTestParts(m, label).forEach { (l, n) -> dice += diceLine(l, n, Names.model(m.def)) }
    if (m.id == active?.id && "black-heart" in m.def.abilities && "black-heart" !in m.spellsCast && spellBlood(m.side, m) > 0)
        dice += tc.engine.rules.ExplainLine(Tr.t("preview.may_pay_sin_marker_for", "rule" to Names.rule("Black Heart")), m.def.name, null, tc.engine.rules.Kind.INFO)
    val net = dice.filter { it.kind == tc.engine.rules.Kind.DICE }.sumOf { it.amount ?: 0 }
    val title = Tr.each { RollText.title(label).lowercase().replaceFirstChar { it.uppercase() } }
    return tc.engine.rules.Explain.test(title, what, dice, net, if (m.acedia) 1.0 else SuccessRoll.passChance(net).toDouble(),
        if (m.acedia) Tr.t("preview.the_next_risky_success_roll", "rule" to Names.rule("Charm of Acedia")) else null)
}

/** How the chance of reaching a target with a charge is worked out. */
fun GameState.explainCharge(m: ModelState, plan: Plan, target: ModelState? = null): tc.engine.rules.Explanation {
    val hatred = "charge-of-hatred" in m.def.abilities
    val bulky = bulkyCharge(m)
    val shock = "shock-charge" in m.def.abilities
    val incoming = "incoming" in m.def.abilities && !hatred && !noChargeBonus(m, target)
    val none = noChargeBonus(m, target)
    val standing = active?.id == m.id && act.standingUp && "relentless" !in m.def.abilities   // Court p.15
    val rule = when {
        hatred -> Tr.t("preview.the_model_always_charges_no", "rule" to Names.rule("Charge of Hatred"))
        none -> Tr.t("preview.heavy_weapon_no_charge_bonus")
        bulky -> Tr.t("preview.charge_bonus_roll_d_and")
        shock && indolent(m) -> Tr.t("preview.charge_bonus_roll_d_and_2", "rule" to Names.rule("Shock Charge"))
        shock -> Tr.t("preview.charge_bonus_roll_d_and_3", "rule" to Names.rule("Shock Charge"))
        indolent(m) -> Tr.t("preview.charge_bonus_roll_d_and_4")
        else -> Tr.t("preview.charge_bonus_roll_d_and_5")
    }
    val bonuses = chargeBonuses(m, target)
    val ok = bonuses.count { b -> chargeReachH(m, b, standing) >= plan.needH }
    val notes = ArrayList<String>()
    if (incoming) notes += Tr.t("preview.incoming", "rule" to Names.rule("Incoming"))
    if (plan.dive) notes += Tr.t("preview.diving_charge_the_landing_is")
    if (fallsShort(plan)) notes += Tr.t("preview.charge_falls_short", "v" to plan.need)   // RULES-39
    for ((c, live) in mineRisks(m, chargeCells(plan))) notes += Tr.t(if (live < 1) "preview.charge_meets_a_marker" else "preview.charge_sets_off_a_mine", "x" to c.x, "y" to c.y)
    val evading = target?.let { evadeOdds(m, it, plan.rough) }
    if (target != null && evading != null) notes += Tr.t("preview.skirmisher_is_expected_to_evade", "v" to target.def.name, "v2" to Tr.pct(evading, 0))
    return tc.engine.rules.Explain.charge(Tr.t("preview.charge_reach"), plan.need, moveStat(m), rule, 12, standing, bonuses.size, ok, notes)
}

// ---------- Blood Markers on an incoming attack: what the defending side sees before it spends the attacker's markers ----------
/** The attacker's to-hit roll after [spent] of its Blood Markers are spent (-1 DICE each): [hitNet] net dice and the chances of the whole attack. */
@Serializable data class BloodSpendRow(
    val spent: Int, val hitNet: Int,
    val pHit: Double, val pCrit: Double, val pWound: Double, val pDown: Double, val pOut: Double,
)

/**
 * An attack on one of the defending side's models, as the Blood Marker prompt shows it: [attack] says how it is made (Shoot, Fight, a spell, an ability),
 * [weapon] with what, [keywords] the Keywords that change the roll or the injury. The markers change the attacker's Success Roll to hit; [rows] gives
 * the chances with 0, 1, 2... markers spent, from the same dice and resolver as the attacker's preview. [notes] lists what the attacker can still add
 * after the markers are spent (not counted in the chances). [explain] is the full "How is this calculated?" view.
 */
@Serializable data class IncomingAttack(
    val attack: String, val weapon: String, val keywords: List<String>,
    val hitNet: Int, val critAt: Int, val autoHit: Boolean,
    val rows: List<BloodSpendRow>, val notes: List<String>, val targetTough: Boolean,
    val explain: tc.engine.rules.Explanation,
)

/** Weapon tags that are bookkeeping (armoury, hands, requirements), not Keywords that change an attack. */
private val QUIET_TAGS = setOf("INNATE", "ABILITY-ATTACK", "CONSUMABLE", "UNMODELED", "CAMPAIGN-ONLY", "DEPLOYABLE", "GLORY", "SPECIAL", "HELD", "TWO-HANDED", "SHOVEL",
    "BAYONET LUG", "SHIELD COMBO", "PISTOL", "RELOAD", "HEAVY", "CUMBERSOME", "BLOCK", "GRENADE")

/** How the attack is made, for the prompt: Shoot or Fight with a carried weapon; otherwise the spell or ability that makes it. */
fun GameState.attackKind(a: ModelState, w: WeaponDef): String {
    val carried = batteryOf(w) != null || data.weaponsOf(a.def).any { it.id == w.id }
    return when {
        w.id == INFERNO_ATTACK -> Tr.t("preview.goetic_spell")
        w.id == "fools-reward-attack" -> Tr.t("preview.spell")
        w.id == HELLFIRE_SPIT.id || w.id == DIVINE_JUDGEMENT.id -> Tr.t("preview.action_ability")
        !carried -> Tr.t("preview.spell_or_ability")
        a.id != active?.id -> if (w.kind == tc.engine.data.WeaponKind.RANGED) Tr.t("preview.ranged_attack_outside_its_activation") else Tr.t("preview.melee_attack_outside_its_activation")
        w.kind == tc.engine.data.WeaponKind.RANGED -> Tr.t("preview.shoot")
        a.chargedThisTurn -> Tr.t("preview.fight_after_a_charge")
        else -> Tr.t("preview.fight")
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

/** The chances of the attack with 0..[max] of the attacker's Blood Markers spent by [side] (none or [max] with Overindulgence), from the resolver's spec and the shared odds cache. */
fun GameState.bloodSpendRows(a: ModelState, r: tc.engine.rules.ResolvedAttack, max: Int, side: Int): List<BloodSpendRow> {
    val base = hitNetBeforeBlood(a, r)
    return (if (spendsAllOrNone(side)) listOf(0, max).distinct() else (0..max).toList()).map { j ->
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
    lines += tc.engine.rules.ExplainLine(Tr.n("preview.holds_blood_marker_can_spend", rows.last().spent, "holder" to holder, "who" to who), holder, null, tc.engine.rules.Kind.INFO)
    for (r in rows) lines += tc.engine.rules.ExplainLine(
        Tr.t("preview.hit_critical_wound_down_or", "v" to (if (r.spent == 0) Tr.t("preview.none_spent") else Tr.t("preview.spent", "spent" to r.spent)), "v2" to tc.engine.rules.Explain.rollText(r.hitNet), "v3" to pct(r.pHit), "v4" to pct(r.pCrit), "v5" to pct(r.pWound), "v6" to pct(r.pDown), "v7" to pct(r.pOut)),
        "", null, tc.engine.rules.Kind.INFO)
    if (note != null) lines += tc.engine.rules.ExplainLine(note, "", null, tc.engine.rules.Kind.INFO)
    return tc.engine.rules.ExplainSection(Tr.t("preview.blood_markers_2"), lines,
        Tr.t("preview.hit_with_none_spent_with", "v" to pct(rows.first().pHit), "v2" to pct(rows.last().pHit), "v3" to rows.last().spent))
}

/** What the attacker may still add to the roll after the markers are spent: its own choices, which the chances above do not count. */
fun GameState.attackerLaterChoices(a: ModelState): List<String> = buildList {
    if (a.id == active?.id && blackHeartSin(a) > 0) add(Tr.t("preview.may_still_cast_sin_marker", "v" to a.def.name, "rule" to Names.rule("Black Heart")))
    if (a.blessing > 0) add(Tr.n("preview.may_still_spend_its_blessing", a.blessing, "v" to a.def.name))
    if (a.id == active?.id && acediaActive) add(Tr.t("preview.s_roll_is_an_automatic", "v" to a.def.name, "rule" to Names.rule("Charm of Acedia")))
    if (taediumOffered(a)) add(Tr.t("preview.s_side_may_make_the", "v" to a.def.name, "rule" to Names.rule("Taedium Operandi")))
}

/** The incoming attack for the Blood Marker prompt: [r] is the resolved attack the resolver hands to [BloodChooser.spendOnAttackRoll]. */
fun GameState.incomingAttack(a: ModelState, w: WeaponDef, t: ModelState, r: tc.engine.rules.ResolvedAttack): IncomingAttack {
    val max = bloodSpendCap(a, w, t, r.spec)
    val rows = bloodSpendRows(a, r, max, t.side)
    val notes = attackerLaterChoices(a) + listOfNotNull(
        Tr.t("preview.tough_s_first_out_of", "v" to t.def.name).takeIf { r.targetHasTough && !t.toughUsed },
        Tr.t("preview.blast_the_hit_roll_decides").takeIf { w.tags.any { it.startsWith("BLAST") } },
    )
    val hitParts = if (a.inside) r.lines + tc.engine.rules.CalcLine(tc.engine.rules.Phase.HIT, tc.engine.rules.ExplainLine(Tr.t("preview.devoured_attacking_its_captor"), a.def.name, DEVOURED_DICE, tc.engine.rules.Kind.DICE)) else r.lines
    val shown = r.copy(spec = r.spec.copy(hitNet = rows.first().hitNet), lines = hitParts)
    val dist = shotGap(a, w, t)
    val situation = buildList {
        add(Tr.t("preview.attacks_with", "v" to a.def.name, "v2" to t.def.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v3" to (attackKind(a, w))))
        if (w.kind == tc.engine.data.WeaponKind.RANGED) add(Tr.t("preview.distance", "dist" to dist, "v" to (w.range?.let { " " + Tr.t("preview.of_the_weapon_s", "it" to it) } ?: "")))
        if (t.status == Status.DOWN) add(Tr.t("preview.the_target_is_down"))
    }
    val ex = tc.engine.rules.Explain.attack("${Names.shown(w.name)}: ${Names.model(a.def)} → ${Names.model(t.def)}", situation, shown, cache.odds(shown.spec))
    val explain = ex.copy(sections = ex.sections + bloodSection(rows, a.def.name, Tr.t("preview.your_side"), notes.takeIf { it.isNotEmpty() }?.joinToString("; ", postfix = " " + Tr.t("preview.not_counted"))))
    return IncomingAttack(attackKind(a, w), w.name, attackKeywords(w, r), rows.first().hitNet, r.spec.critAt, r.spec.autoHit, rows, notes, r.targetHasTough && !t.toughUsed, explain)
}

/**
 * The attacker's preview with the Blood Marker case counted: when the opponent may spend the attacker's markers on this attack, a section gives the chances
 * with 0, 1, 2... spent, and says how many will be spent when the engine knows it (the AI opponent's choice is worked out now); with Overindulgence it is none or all.
 */
fun tc.engine.rules.Explanation.withBlood(g: GameState, a: ModelState, w: WeaponDef, t: ModelState, r: tc.engine.rules.ResolvedAttack): tc.engine.rules.Explanation {
    val cap = g.bloodSpendCap(a, w, t, r.spec)
    if (cap == 0) return this
    val rows = g.bloodSpendRows(a, r, cap, t.side)
    val ai = (g.choosers[t.side] as? HeuristicAi)?.spendOnAttackRoll(g, a, w, t, r)?.let { n -> g.bloodSpent(t.side, n, cap) }?.let { n -> rows.first { it.spent == n } }
    val pct = { d: Double -> tc.engine.rules.Explain.pct(d) }
    val rule = if (g.spendsAllOrNone(t.side)) Tr.t("preview.your_opponent_spends_none_or", "n" to cap, "rule" to Names.rule("Overindulgence")) else null
    val will = if (ai != null) Tr.t("preview.your_ai_opponent_would_spend", "ai" to ai.spent, "v" to pct(ai.pHit), "v2" to pct(ai.pDown)) else if (rule == null) Tr.t("preview.your_opponent_decides_how_many") else null
    val note = listOfNotNull(rule, will).joinToString(". ")
    return copy(sections = sections + bloodSection(rows, a.def.name, Tr.t("preview.your_opponent"), note))
}

/** APP-7 G6: one choice made at the table and the attack chances if it is taken: [dice] is its net DICE on the hit roll. */
data class TableChoice(val label: String, val dice: Int, val pHit: Double, val pDown: Double,
    /** What else the choice does (Taedium Operandi: the dice stay as they are, but a miss ends the Activation). */
    val note: String? = null)

/**
 * APP-7 G6: the chances of the attack of [m] with [w] on [t] (context [ctx], resolved [r]) if a choice is taken at the table: 1 to 3 Blessing
 * Markers of [m] spent on the hit roll (+1 DICE each), or 1 to 3 of its Blood Markers spent by the opponent (-1 DICE each, capped as the game
 * caps it: [bloodSpendCap]; only all of them with Overindulgence); Black Heart cast on it (+1 DICE for 1 Sin Marker); or the roll made Risky by Taedium Operandi. Empty for an attack that hits automatically. The headline chance assumes none.
 */
fun GameState.tableChoices(m: ModelState, w: tc.engine.data.WeaponDef, t: ModelState, ctx: tc.engine.rules.AttackContext, r: tc.engine.rules.ResolvedAttack): List<TableChoice> {
    if (r.spec.autoHit) return emptyList()
    fun choice(label: String, n: Int, part: String): TableChoice {
        val o = cache.get(ctx.copy(hitAdjust = ctx.hitAdjust + n, hitParts = ctx.hitParts + (part to n))).second
        return TableChoice(label, n, o.pHit.toDouble(), o.pDownOrWorse.toDouble())
    }
    val bless = (1..minOf(m.blessing, 3)).map { n -> choice(Tr.n("preview.with_blessing_marker", n), n, Tr.t("preview.blessing_markers")) }
    val cap = bloodSpendCap(m, w, t, r.spec)
    val blood = (if (cap > 0 && spendsAllOrNone(t.side)) listOf(cap) else (1..minOf(cap, 3)).toList()).map { n -> choice(Tr.n("preview.if_the_opponent_spends_blood", n), -n, Tr.t("preview.blood_markers_spent_by_the")) }
    // Black Heart (Court) and Taedium Operandi (Sloth p.39) are only for the active model's own rolls, as resolveAttack offers them
    val heart = if (m.id == active?.id && blackHeartSin(m) > 0) listOf(choice(Tr.t("preview.with_sin_marker", "rule" to Names.rule("Black Heart")), 1, Tr.t("preview.text", "rule" to Names.rule("Black Heart")))) else emptyList()
    val sin = minOf(if ("ELITE" in m.def.keywords) 2 else 1, 6 - m.sin)
    val risky = "RISKY" in w.tags || lanxRisky(m)
    val taedium = if (!risky && taediumOffered(m)) listOf(choice(Tr.n("preview.with_sin_marker_2", sin, "rule" to Names.rule("Taedium Operandi")), 0, Tr.t("preview.text", "rule" to Names.rule("Taedium Operandi"))).copy(note = Tr.t("preview.a_miss_ends_the_activation"))) else emptyList()
    val six = if (silver[m.side] > 0) cache.odds(r.spec.copy(hitSix = true)).let { o -> listOf(TableChoice(Tr.t("preview.with_silver_die", "rule" to Names.heading("Luck of the Devil")), 0, o.pHit.toDouble(), o.pDownOrWorse.toDouble(), Tr.t("preview.silver_die"))) } else emptyList()
    return heart + six + taedium + bless + blood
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
    return automaticTargets(m, w, listOf(original)).filter { it.id != original.id }.minByOrNull { apart(m, it) }
}

/**
 * SIM-41, AUTOMATIC (Rulebook p.24): the enemies the next attack of [m] with [w] can target after attacks at [chosen]: "all within 6" of each other", in
 * range and in sight. With FOCUSED FIRE only the same model.
 */
fun GameState.automaticTargets(m: ModelState, w: WeaponDef, chosen: List<ModelState>): List<ModelState> = enemiesOf(m).filter { e ->
    e.alive && !e.hidden && w.range != null && within(m, e, w.range) && apart(m, e) > minRange(w) - Geometry.EPS && sees(m, e) &&
        (if ("FOCUSED FIRE" in w.tags) chosen.all { it === e } else chosen.all { it === e || within(e, it, 6) })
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
    // Time Slip (Sultanate p.13): a missed Assassin moves after the blast scatters and before who is hit is worked out, to a free cell outside it
    val slipper = target?.takeIf { "time-slip" in it.def.abilities && it.side != a.side }
    val free = slipper?.let { slipCells(it) }.orEmpty()
    return (2..6).mapNotNull { s ->
        val p = sums[s]?.toDouble() ?: 0.0
        if (p <= 0.0) null else {
            val at = scatterLanding(a, from, area.radius, 7 - s, w)
            val hit = at?.let { blastHits(it, area.radius, a, w = w).map { h -> h.first } }.orEmpty()
            val slips = slipper != null && at != null && free.any { !slipCaught(slipper, it, at, area.radius) }
            ScatterLanding(7 - s, p, at, if (slips) hit.filter { it !== slipper } else hit)
        }
    }
}
