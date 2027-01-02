package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll

// GameState, part: turn and phase flow (start of turn, who acts next, activations, legal ACTIONs and their dispatch, objectives, trench raids, eliminations and deeds, end of turn, Morale, end of game). See docs/agent-reference.md, "sim/ file layout".

// ---------- turn flow ----------
fun GameState.startTurn(rng: Rng) {
    turn++
    lastSide = -1
    // A Shovel on Open ground gives COVER from the start of the game until the model moves. (A model broken on the wheel or tortured on an Altar before deployment never came to the table.)
    if (turn == 1) for (m in models) if (m.onTable && board.at(m.pos) == Terrain.OPEN && data.weaponsOf(m.def).any { it.id == "shovel" || it.id == "shovel-kit" || it.id == "marid-shovel" }) m.fortified = true
    // Gruesome Weight (Cruel Helmet, Rulebook p.70): its bearer is deployed Down; nothing took it Down, so without a Blood Marker
    if (turn == 1) for (m in models) if (m.onTable && m.status == Status.ACTIVE && "cruel-helmet" in m.def.gear) { m.status = Status.DOWN; note(Tr.t("log.turns.cruel_helmet", "rule" to Names.heading("Gruesome Weight"), "m" to name(m))) }
    if (!startEffectsDone) {
        startEffectsDone = true
        for (s in 0..1) study(s)
        for (s in 0..1) { silver(s, rng); infect(s, rng); guide(s) }
        // Iron Maiden Flail - Crushed Inside: a Wretched of the same warband is removed from the game (not a casualty).
        for (r in models) { if (data.gearOf(r.def).any { "FIELD SHRINE" in it.tags }) { shrines[r.side]++; note(Tr.t("log.turns.site_of_worship_side_sets", "v" to ('A' + r.side), "rule" to Names.rule("Field Shrine"))) }
            // BLESSED (X): X Blessing Markers when the model is first deployed (Holy Relic is BLESSED 1).
            val blessed = (data.gearOf(r.def).flatMap { it.tags } + r.def.keywords).sumOf { tg -> if (tg.startsWith("BLESSED ") && tg != "BLESSED PSALM") tg.substringAfter(' ').toIntOrNull() ?: 0 else 0 }
            // Blessings of the Warrior Saint (campaign, Rulebook p.50): BLESSED D3
            if ("blessings-of-the-warrior-saint" in r.def.abilities) addBlessing(r, (d6(r.side, rng) + 1) / 2).let { n -> if (n > 0) note(Tr.t("log.turns.blessed_starts_with_blessing_marker", "blessed" to "D3", "r" to name(r), "n" to n)) }
            if (blessed > 0) { val n = addBlessing(r, blessed); if (n > 0) note(Tr.t("log.turns.blessed_starts_with_blessing_marker", "blessed" to blessed, "r" to name(r), "n" to n)) }
            if ("mastery-of-elements" in r.def.abilities) { r.element = "FIRE"; note(Tr.t("log.turns.s_weapons_are_fire", "r" to name(r), "rule" to Names.rule("Mastery of the Elements"))) } }
        for (k in models.filter { m -> data.weaponsOf(m.def).any { it.id == "iron-maiden-flail" } }) {
            val victim = models.firstOrNull { it.alive && it.side == k.side && "law-of-hell" in it.def.abilities } ?: continue
            victim.status = Status.OUT; victim.freed = true; k.crushed = true
            note(Tr.t("log.turns.crushed_inside_a_is_fed", "k" to name(k), "weapon" to Names.weaponNamed("Iron Maiden Flail"), "model2" to Names.modelNamed("Wretched")))
        }
        for (m in models.filter { it.alive && "forbidden-pleasures" in it.def.abilities }) {
            val slave = models.filter { it.side == m.side && it.alive && "DEMONIC" !in it.def.keywords }.maxByOrNull { cost(it) } ?: continue
            slave.blood = minOf(6, slave.blood + 3)
            note(Tr.t("log.turns.blood_markers_on", "slave" to name(slave), "rule" to Names.rule("Forbidden Pleasures")))
        }
    }
    morpheanBar = -1; morpheanBarSide = -1
    models.forEach { it.activated = false; it.deferred = false; it.chargedThisTurn = false; it.meleeKillsThisTurn = 0; it.avoidId = -1; it.lured = null; it.teamHits.clear() }
    jointTeam = null; voiceNext = -1
    forcedNext = -1
    lureCaller = null
    val n = IntArray(2) { s -> models.count { it.side == s && it.status == Status.ACTIVE && !it.awaiting && !it.escaped && "not-of-this-earth" !in it.def.abilities } }
    initiative = when {
        n[0] < n[1] -> 0
        n[1] < n[0] -> 1
        else -> { var a: Int; var b: Int; do { a = d6(0, rng); b = d6(1, rng) } while (a == b); if (a > b) 0 else 1 }
    }
    // Morphean Mind (Sloth, p.39): the side that would hold the Initiative may give it to the opponent and bar one of its models from Activating first.
    if (sideHas(initiative, "morphean-mind")) {
        val foes = models.filter { it.side == 1 - initiative && it.onTable && it.alive }
        val pick = if (foes.isEmpty()) -1 else choosers[initiative]?.morpheanMind(this, initiative, foes) ?: -1
        if (foes.any { it.id == pick }) {
            note(Tr.t("log.turns.side_gives_the_initiative_to", "v" to ('A' + initiative), "v2" to ('A' + (1 - initiative)), "v3" to name(model(pick)), "rule" to Names.rule("Morphean Mind")))
            morpheanBar = pick; morpheanBarSide = 1 - initiative; initiative = 1 - initiative
        }
    }
    note(Tr.t("log.turns.turn_side_holds_initiative", "v" to tc.engine.play.LogText.TURN, "turn" to turn, "v2" to ('A' + initiative)))
    startOfTurnTasks()
    reinforcements(rng)
    dragonArrives(rng)
    if (over) return
    goSecond = choosers[initiative]?.goFirst(this, initiative) == false
    if (goSecond) note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.side_lets_side_make_the", "v" to ('A' + initiative), "v2" to ('A' + firstSide)))
}
/** Esoteric Library (campaign, Rulebook p.62), after deployment: 1 INFECTION MARKER, or 1 BLOOD MARKER (a SIN MARKER on a DEMONIC friend), next to a model the player picks. */
private fun GameState.study(s: Int) {
    val foes = models.filter { it.side != s && it.onTable && it.alive }.sortedByDescending { cost(it) }
    for (id in listOf("unleashed-plague", "goetic-study")) if (sideHas(s, id)) {
        val rule = Names.rule(data.rule(id).name)
        val picks = foes.map { it to if (id == "unleashed-plague") "INFECTION MARKER" else "BLOOD MARKER" } +
            (if (id == "goetic-study") models.filter { it.side == s && it.onTable && it.alive && "DEMONIC" in it.def.keywords && it.sin < 6 }.map { it to "SIN MARKER" } else emptyList())
        if (picks.isEmpty()) continue
        val card = ChoiceCard(rule, Tr.t("card.deploy.study", "rule" to rule, "marker" to picks.map { it.second }.distinct().joinToString(" / ")), picks.map { "${name(it.first)}: ${it.second}" } + Tr.t("card.deploy.nobody"), 0)
        val (m, marker) = picks.getOrNull(choosers[s]?.choose(this, card) ?: 0) ?: continue
        when (marker) { "INFECTION MARKER" -> addInfection(m, 1); "SIN MARKER" -> m.sin++; else -> addBlood(m, 1) }
        note(Tr.t("log.deploy.study", "rule" to rule, "marker" to marker, "m" to name(m)))
    }
}

/** 30 Pieces of Silver (campaign, Rulebook p.47): the warband plays with the Skill only while its Strongbox can pay ([tc.engine.campaign.toWarband]). */
private fun GameState.silver(s: Int, rng: Rng) {
    if (!sideHas(s, "30-pieces-of-silver")) return
    val foes = models.filter { it.side != s && it.alive && "ELITE" in it.def.keywords }.sortedByDescending { cost(it) }
    if (foes.isEmpty()) return
    val rule = Names.rule("30 Pieces of Silver")
    val m = foes.getOrNull(choosers[s]?.choose(this, ChoiceCard(rule, Tr.t("card.deploy.silver", "rule" to rule), foes.map { name(it) } + Tr.t("card.deploy.nobody"), foes.size)) ?: foes.size) ?: return
    val n = (d6(s, rng) + 1) / 2
    pocketed[s] -= 30; pocketed[1 - s] += 30
    addBlood(m, n); note(Tr.t("log.deploy.silver", "rule" to rule, "n" to n, "m" to name(m)))
}
/** After deployment, once for each model on the battlefield with it: Grail Plague (campaign, Rulebook p.48) and Infect the Mind (p.45). */
private fun GameState.infect(s: Int, rng: Rng) {
    for (m in models.filter { it.side == s && it.onTable && it.alive }) {
        val foes = models.filter { it.side != s && it.onTable && it.alive }.sortedByDescending { cost(it) }
        if ("grail-plague" in m.def.abilities) {
            val rule = Names.rule("Grail Plague"); val at = foes.filter { "BLACK GRAIL" !in it.def.keywords }
            at.getOrNull(if (at.isEmpty()) 0 else choosers[s]?.choose(this, ChoiceCard(rule, Tr.t("card.deploy.study", "rule" to rule, "marker" to "INFECTION MARKER"), at.map { name(it) } + Tr.t("card.deploy.nobody"), 0)) ?: 0)
                ?.let { addInfection(it, 1); note(Tr.t("log.deploy.study", "rule" to rule, "marker" to "INFECTION MARKER", "m" to name(it))) }
        }
        if ("infect-the-mind" in m.def.abilities && foes.isNotEmpty()) {
            val rule = Names.rule("Infect the Mind"); val best = foes.indices.maxBy { i -> foes[i].let { f -> puppetLines(f, 6).keys.maxOfOrNull { puppetWorth(m, f, it) } ?: 0.0 } }
            foes.getOrNull(choosers[s]?.choose(this, ChoiceCard(rule, Tr.t("card.deploy.infect", "rule" to rule), foes.map { name(it) } + Tr.t("card.deploy.nobody"), best)) ?: best)?.let { forcedLine(m, it, 6, rule, rng) }
        }
    }
}

/** Rightly Guided (campaign, Rulebook p.49), after deployment: one ACTION of the enemy's models that targets a model cannot be used on [ModelState.guidedFrom]'s holder. */
private fun GameState.guide(s: Int) {
    for (m in models.filter { it.side == s && it.alive && "rightly-guided" in it.def.abilities }) {
        val against = models.filter { it.side != s && it.alive }.flatMap { data.abilitiesOf(it.def) + data.gearOf(it.def) }.filter { it.id in AIMED_ACTIONS }.distinctBy { it.id }
        if (against.isEmpty()) continue
        val rule = Names.rule("Rightly Guided")
        val card = ChoiceCard(rule, Tr.t("card.deploy.guided", "rule" to rule, "m" to name(m)), against.map { Names.rule(it.name) }, 0)
        val pick = against.getOrNull(choosers[s]?.choose(this, card) ?: 0) ?: against[0]
        m.guidedFrom = AIMED_ACTIONS[pick.id]
        note(Tr.t("log.deploy.guided", "m" to name(m), "action" to Names.rule(pick.name), "rule" to rule))
    }
}

/** RULES-35, Rulebook p.16: tasks and activities that happen at once are carried out in the order the holder of the Initiative chooses: its own first, then the opponent's. */
internal val GameState.taskOrder: List<Int> get() = listOf(initiative, 1 - initiative)

/** RULES-35, Rulebook p.16: the tasks of the start of the Turn come after the Initiative is determined and before the first Activation, side by side in [taskOrder]. */
private fun GameState.startOfTurnTasks() {
    if (turn == 1) { conspicuousConsumption(); elementalObstacles() }
    pettyNobleSin()
    favourOfTheLord()
}

/** Conspicuous Consumption (Gluttony, p.33), at the start of the first Turn: 2 Sin Markers go to the model worth most (Tawdry Finery counts as the highest; ties to the first model listed). */
private fun GameState.conspicuousConsumption() {
    for (side in taskOrder) if (sideHas(side, "conspicuous-consumption")) {
        val pool = models.filter { it.side == side && it.onTable && it.alive }
        val top = pool.firstOrNull { data.gearOf(it.def).any { g -> g.id == "tawdry-finery" } } ?: pool.maxWithOrNull(compareBy({ cost(it) }, { -it.id }))
        if (top != null) { top.sin = minOf(6, top.sin + 2); note(Tr.t("log.turns.gains_sin_markers", "top" to name(top), "sin" to top.sin, "rule" to Names.rule("Conspicuous Consumption"))) }
    }
}
fun GameState.candidates(side: Int): List<ModelState> {
    // Voice of God: the model it picked is Activated now
    if (voiceNext >= 0) models[voiceNext].let { v -> if (v.side == side && v.alive && !v.activated) return listOf(v) }
    var all = models.filter { it.side == side && it.alive && !it.awaiting && !it.escaped && !it.activated && (!it.reserve || (turn > 1 && pathCells(it).isNotEmpty())) }
    // Entropy's Arrow: once every other friendly model has Activated, the casters Activate again, whichever the player chooses.
    if (all.isEmpty()) all = models.filter { it.side == side && it.alive && it.deferred }
    // Morphean Mind: the model the opponent chose cannot be the first one this side Activates.
    if (morpheanBar >= 0 && morpheanBarSide == side && models.none { it.side == side && it.activated }) {
        val rest = all.filter { it.id != morpheanBar }
        if (rest.isNotEmpty()) all = rest
    }
    val f = if (forcedNext >= 0) models[forcedNext] else null
    return if (f != null && f.side == side && f in all) listOf(f) else all     // Hold Your Fire!
}
/** Which side activates next, or null when everyone has gone. */
fun GameState.sideToAct(): Int? {
    if (voiceNext >= 0) models[voiceNext].let { v -> if (v.alive && !v.activated && !v.reserve) return v.side else voiceNext = -1 }
    val has = { s: Int -> candidates(s).isNotEmpty() }
    val next = when {
        lastSide == -1 -> if (has(firstSide)) firstSide else 1 - firstSide
        has(1 - lastSide) -> 1 - lastSide
        else -> lastSide
    }
    return if (has(next)) next else null
}

/** Taken or placed Down are the same thing (1.1): a Down result also puts a Blood Marker on the model (2 if it was already Down). It may Fall ([takeDown]). */
internal fun GameState.placeDown(v: ModelState, rng: Rng, killed: () -> Unit = {}) { addBlood(v, if (v.status == Status.DOWN) 2 else 1); takeDown(v, rng, killed) }

/** [v] is taken Down: standing beside a ledge it may Fall ([ledgeCheck], RULES-30). [killed]: what is counted when that Fall takes it Out of Action. */
internal fun GameState.takeDown(v: ModelState, rng: Rng, killed: () -> Unit = {}) {
    val stood = v.status == Status.ACTIVE
    v.status = Status.DOWN
    settleCrates()
    if (stood) ledgeCheck(v, rng, killed)
}

/** A Sin Eater lets go of its devoured model: it is deployed Down within 1", or taken Out of Action if there is no room. */
internal fun GameState.release(eater: ModelState, why: String, stayIfNoRoom: Boolean = false) {
    val d = eater.devoured ?: return
    val spot = releaseSpot(eater, d)
    if (spot == null && stayIfNoRoom && d.alive) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.cannot_be_placed_within_of", "d" to name(d), "eater" to name(eater), "why" to why)); return }
    eater.devoured = null; d.inside = false
    if (spot != null && d.alive) { d.pos = spot; d.status = Status.DOWN; addBlood(d, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.is_released_from_and_lands", "d" to name(d), "eater" to name(eater), "why" to why, "spotX" to spot.x, "spotY" to spot.y)) }
    else if (d.alive) { d.status = Status.OUT; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.is_released_from_with_no", "d" to name(d), "eater" to name(eater), "why" to why)); tally() }
}

/** Where a model released by a Sin Eater lands: a free cell within 1" of it (next to enemy models is fine), or null. */
internal fun GameState.releaseSpot(eater: ModelState, d: ModelState): Pos? =
    board.neighbors(eater.pos).filter { walkable(it, d) && !board.dangerous(it) }.minByOrNull { cheb(it, d.pos) }

/**
 * Necrotic Gaze is a Ranged Attack with a Range of 24" (Mercenaries Compendium p.13), so the Ranged Attack dice modifiers apply: -1 DICE beyond half range
 * (over 12"), -1 DICE for a target in cover, +2 for an Aim ACTION, +1 from a position 3" or more above the target, -1 DICE through a Smokescreen.
 */
fun GameState.gazeMod(m: ModelState, t: ModelState, note: Boolean = false): Int =
    gazeParts(m, t).onEach { (why, d) -> if (note) rollNote(why, Names.model(m.def), d) }.sumOf { it.second }

/** The modifiers of a Necrotic Gaze Ranged Attack (Mercenaries p.13), each with its reason. */
fun GameState.gazeParts(m: ModelState, t: ModelState): List<Pair<String, Int>> = buildList {
    if (apart(m, t) * 2 > 24) add(Tr.t("mod.long_range", "n" to 12) to -1)
    if (inCover(m, t) || coverKeyword(t)) add(Tr.t("resolver.target_in_cover") to -1)
    if (m.id == active?.id && act.aimed) add(Names.rule("Aim ACTION") to 2)
    if (standing(m.pos, m) - standing(t.pos, t) >= 3) add(Tr.t("mod.elevated_position") to 1)
    smokePenalty(m, m.pos, t, t.pos).let { if (it != 0) add(Names.rule("Smokescreen") to it) }
}

fun GameState.presenceBlocks(t: ModelState) = markerLock(t) != null

/**
 * Why the side of `t` cannot remove Blood Markers from it: Disturbing Presence (a Goetic Warlock within 1"), or the GOLEM keyword
 * (rulebook keyword glossary: the side of a GOLEM cannot remove its Blood Markers).
 */
fun GameState.markerLock(t: ModelState): String? = when {
    "GOLEM" in t.def.keywords -> "GOLEM"
    enemiesOf(t).any { "disturbing-presence" in it.def.abilities && near(it, t) } -> Names.rule("Disturbing Presence")
    else -> null
}

fun GameState.beginActivation(m: ModelState, rng: Rng? = null) {
    require(m.alive && (!m.activated || m.deferred)) { Tr.t("card.turns.model_cannot_activate") }
    m.deferred = false
    voiceNext = -1
    if (m.reserve) enterByPath(m)
    if (m.sacrament != null) m.sacramentLive = true
    // The Infection Spreads (Black Grail compendium p.6): a model Activating with Infection Markers gains 1 more before anything else
    if (m.infection > 0 && m.infection < 6) { m.infection++; note(Tr.t("log.turns.the_infection_spreads_gains_an", "m" to name(m), "infection" to m.infection)) }
    // Sample of Holy DNA (campaign, Rulebook p.63): always worth it, so nobody is asked
    if ("holy-dna" in m.def.abilities && m.markers > 0) {
        if (m.infection > 0) m.infection-- else m.blood--
        addBlessing(m); note(Tr.t("log.turns.holy_dna", "m" to name(m), "rule" to Names.rule("Holy DNA")))
    }
    // Disease Carrier (Grail Hound, Black Grail p.15): an enemy Activated within 1" of a Grail Hound gains 1 Infection Marker before its Actions
    if (models.any { it.side != m.side && it.alive && it.onTable && "disease-carrier" in it.def.abilities && near(it, m) }) { note(Tr.t("log.turns.activates_next_to_a", "m" to name(m), "rule" to Names.rule("Disease Carrier"), "model2" to Names.modelNamed("Grail Hound"))); addInfection(m, 1) }
    // Locus of Despair (Broken Crown, Dirge of the Lost Hegemon p.18): 1 Infection Marker on each enemy within 1" when the wearer is Activated
    if (hasKit(m, "broken-crown")) for (e in enemiesOf(m).filter { it.alive && it.onTable && near(it, m) }) { note(Tr.t("log.turns.locus_of_despair_the_of", "m" to name(m), "rule" to Names.rule("Broken Crown"))); addInfection(e, 1) }
    guidanceId = if ("shepherds-and-lambs" in m.def.abilities && models.none { it.side == m.side && it.alive && it.onTable && it.def.id == "lazarist-castigator" && within(it, m, 6) }) m.id else -1
    if (guidanceId == m.id) note(Tr.t("log.turns.guidance_is_far_from_its", "m" to name(m)))
    lastSide = m.side
    forcedNext = -1
    m.activated = true
    active = m
    totemicSin(m)
    if ("superior" in m.def.abilities && m.sin < 6 && models.any { it.onTable && it.alive && it.def.id.startsWith("wretched") && within(it, m, 18) && sees(m, it) }) { m.sin++; note(Tr.t("log.turns.gains_a_sin_marker", "m" to name(m), "sin" to m.sin, "rule" to Names.rule("Superior"))) }
    if (sideHas(m.side, "non-pavebo") && "ELITE" in m.def.keywords && m.sin < 6 && exposed(m)) {
        val gain = minOf(2, 6 - m.sin); m.sin += gain
        note(if (gain == 2) Tr.t("log.turns.stands_exposed_and_gains_sin", "m" to name(m), "sin" to m.sin, "rule" to Names.rule("Non Pavebo"))
        else Tr.t("log.turns.gains_sin_marker_s", "m" to name(m), "v" to gain, "sin" to m.sin, "rule" to Names.rule("Non Pavebo")))
    }
    if (m.blood + m.blessing + m.sin >= 3 && amassWealthBlesses(m)) { addBlessing(m); note(Tr.t("log.turns.activates_near_the_saint_with", "m" to name(m), "blessing" to m.blessing, "rule" to Names.rule("Amass Wealth"))) }
    if (m.sin < 6 && ("beacon-of-corruption" in m.def.abilities || "craven-vassalage-leviathan" in m.def.abilities)) { m.sin++; note(Tr.t("log.turns.gains_a_sin_marker", "m" to name(m), "sin" to m.sin, "rule" to Names.rule("Beacon of Corruption"))) }
    lureCaller?.let { c -> if (c.alive && c.side != m.side) { m.lured = c; lureCaller = null; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.is_lured_toward", "m" to name(m), "c" to name(c))) } }
    act = ActivationFlags()
    pitActivation(m)
    gasActivation(m)
    act.cherub = m.status == Status.ACTIVE && "FEAR" !in m.def.keywords && cherubNear(m)
    if (act.cherub) note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.cower_before_the_lord_starts", "m" to name(m), "rule" to Names.rule("Wrathful Cherub Face")))
    if (rng != null && data.gearOf(m.def).any { it.id == "lanx-ciborum-exquisitorum" }) lanxPull(m, rng)
    allAreBeneathMe(m)
    m.killsThisActivation = 0
    m.windActive = false
    // Sandstorm (Iron Wall, Banner of Desert Wind): models that start an Activation within 12" of an enemy that has the Banner (and is not Down) have 1 off their Movement.
    m.sandstorm = sandstormOver(m)
    if (m.sandstorm) note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.sandstorm_starts_within_of_the", "m" to name(m), "rule" to Names.rule("Banner of Desert Wind")))
    for (e in enemiesOf(m).filter { "barbed-embrace" in it.def.abilities && it.onTable && near(it, m) }) { addBlood(m, 1, e); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.places_a_blood_marker_on", "e" to name(e), "m" to name(m), "rule" to Names.rule("Barbed Embrace"))) }
    // Spoils of Lust, Distressing Presence (Lust, p.27): one Blood Marker when an enemy activates within 1" of any carrier.
    enemiesOf(m).firstOrNull { "spoils-of-lust" in it.def.gear && it.onTable && it.alive && near(it, m) }?.let { c ->
        addBlood(m, 1, c); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.distressing_presence_s_place_a", "c" to name(c), "m" to name(m), "rule" to Names.rule("Spoils of Lust")))
    }
    m.spellsCast.clear()
    m.riskySuccesses = 0
    m.startedActivationDown = m.status == Status.DOWN
    sanctumStart(m)
    if (m.inside) { m.status = Status.DOWN; note(Tr.t("log.turns.struggles_inside_its_captor", "m" to name(m))); emitMotion(Motion.Activate(m.id)); return }
    m.devoured?.let { d ->
        if (!d.alive) m.devoured = null
        else {
            d.blood = minOf(6, d.blood + 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.inside_gains_a_blood_marker", "d" to name(d), "m" to name(m), "blood" to d.blood))
            if (d.blood >= 6) { d.inside = false; d.status = Status.OUT; m.devoured = null; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.is_digested_out_of_action", "d" to name(d))); checkElimination() }
            else if (m.def.faction == "Court" && "hunger-for-sin" in m.def.abilities) { val had = m.sin; m.sin = minOf(6, m.sin + 2); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.gains_sin_marker_s", "m" to name(m), "v" to (m.sin - had), "sin" to m.sin, "rule" to Names.rule("Hunger for Sin"))) }
        }
    }
    // REGENERATE X (keyword) and a Sin Eater's regeneration while it has a devoured model.
    // Rulebook p.27, REGENERATE: "remove up to X BLOOD MARKERS": never Infection Markers (Black Grail p.6, SIM-19).
    run {
        val kw = m.def.keywords.firstOrNull { it.startsWith("REGENERATE") }?.substringAfter(' ')?.toIntOrNull() ?: (if (m.devoured != null && "hunger-for-sin" in m.def.abilities) 1 else 0)
        // Jawed Bascinet, Ravening Jaws (Gluttony, p.35): REGENERATE 3 while within 1" of an enemy.
        val x = maxOf(kw, if (data.gearOf(m.def).any { it.id == "jawed-bascinet" } && enemiesOf(m).any { near(it, m) }) 3 else 0)
        if (x > 0 && m.blood > 0 && !presenceBlocks(m)) {
            val n = minOf(x, m.blood); m.blood -= n; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.regenerate_removes_blood_marker_s", "m" to name(m), "n" to n))
            // Blessed Stigmata (Stigmatic Nun, Trench Pilgrims): each Blood Marker REGENERATE removes places a Blessing Marker
            if ("blessed-stigmata" in m.def.abilities) { val got = addBlessing(m, n); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.gains_blessing_marker_s", "m" to name(m), "got" to got, "blessing" to m.blessing, "rule" to Names.rule("Blessed Stigmata"))) }
        }
    }
    if (m.status == Status.DOWN && m.def.baseMm <= 40 && enemiesOf(m).any { "pin" in it.def.abilities && near(it, m) }) { endAct(EndReason.STAYS_DOWN, Tr.t("card.turns.pin", "model" to Names.modelNamed("Lion of Jabir"))); note(Tr.t("log.turns.is_pinned_by_a_and", "m" to name(m), "model" to Names.modelNamed("Lion of Jabir"))) }
    else if (m.status == Status.DOWN && kneelBefore(m)) { endAct(EndReason.STAYS_DOWN, Tr.t("card.turns.kneel_before_me", "rule" to Names.rule("Standard of Mammon"))); note(Tr.t("log.turns.cannot_stand_up_next_to", "m" to name(m), "rule" to Names.rule("Standard of Mammon"))) }
    // On your Knees! (campaign, Rulebook p.50)
    else if (m.status == Status.DOWN && onKnees(m)) { endAct(EndReason.STAYS_DOWN, Tr.t("card.turns.on_your_knees", "rule" to Names.rule("On your Knees!"))); note(Tr.t("log.turns.on_your_knees", "m" to name(m), "rule" to Names.rule("On your Knees!"))) }
    else if (rng != null && hornHolds(m) && !raptInPleasure(m, rng)) {
        endAct(EndReason.STAYS_DOWN, Tr.t("card.turns.rapt_in_pleasure", "rule" to Names.rule("Horn of Luxuria"))); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.cannot_tear_itself_away_from", "m" to name(m), "rule" to Names.rule("Horn of Luxuria")))
    }
    // Dignified Conduct (Witchburner): its Movement is not halved when it stands up
    else if (m.status == Status.DOWN) { m.status = Status.ACTIVE; act.standingUp = "dignified-conduct" !in m.def.abilities; note(Tr.t("log.turns.stands_up", "m" to name(m))) }
    // Activating a model that is standing in Dangerous terrain needs a Risky Success Roll.
    if (rng != null && dangerousTo(m.pos, m) && !riskySuccess(m, rng, 0, "RISKY TERRAIN")) {
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.fails_a_risky_roll_in", "m" to name(m)))
        terrainInjury(m, m.pos, rng)
        endAct(EndReason.RISKY_FAILED, "RISKY TERRAIN"); settleLedges(rng)
    }
    note(Tr.t("log.turns.activates_at_move", "m" to name(m), "v" to m.pos.x, "v2" to m.pos.y, "v3" to m.def.move, "v4" to (if (act.standingUp) Tr.t("log.turns.standing_up", "v" to (if ("relentless" in m.def.abilities) "" else Tr.t("log.turns.half_movement"))) else "")))
    emitMotion(Motion.Activate(m.id))
}

/** Sandstorm (Banner of Desert Wind, Sultanate p.20): [m] is within 12" of an enemy that has the Banner and is not Down. */
internal fun GameState.sandstormOver(m: ModelState) =
    enemiesOf(m).any { it.onTable && it.alive && it.status != Status.DOWN && "banner-of-desert-wind" in it.def.gear && within(it, m, AuraRadius.SANDSTORM) }
/** Rapt in Pleasure (Horn of Luxuria, Lust p.27): only a Down model that is not ARTIFICIAL needs the roll to stand up. */
internal fun hornAffects(m: ModelState) = m.status == Status.DOWN && "ARTIFICIAL" !in m.def.keywords
/** [hornAffects], and [m] is within 4" of an enemy with the Horn. */
internal fun GameState.hornHolds(m: ModelState) =
    hornAffects(m) && enemiesOf(m).any { "horn-of-luxuria" in it.def.gear && it.onTable && it.alive && within(it, m, AuraRadius.HORN) }
/** Rapt in Pleasure (Horn of Luxuria, Lust p.27): a Down non-ARTIFICIAL model within 4" of the Horn must pass a Success Roll to stand up. */
private fun GameState.raptInPleasure(m: ModelState, rng: Rng): Boolean {
    val dice = testDice(m, 0, false, "RAPT IN PLEASURE")
    val tdm = taediumSwap(m, "RAPT IN PLEASURE", dice)
    val rolled = successDice(m.side, dice, rng)
    val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
    taediumOutcome(m, tdm, ok)
    emit("RAPT IN PLEASURE - ${m.def.name}", m, null, listOf(successStep("STAND", dice, rolled)), if (ok) "STANDS UP" else "STAYS DOWN", if (ok) Tone.GOOD else Tone.BAD)
    return ok
}

/** Injury-capable Goetic Spells: cheapest Sin Marker cost and reach in inches (blood magic: a melee attack, so the move and a charge). */
private val injurySpells = mapOf("burning-inferno" to (1 to 36), "light-of-samael" to (2 to 24), "blood-magic" to (1 to -1))

/** Models of `side` that stand on a scenario objective (they are the ones capturing it). */
fun GameState.objectiveHolders(side: Int): List<ModelState> =
    models.filter { it.onTable && it.side == side && scenario.objectives.any { o -> it.pos in board.objectiveArea(o) } }

/**
 * Judgement used by the AI for Perversion of God's Laws: can the Court side (`courtSide`) still pay for an injury-capable spell that reaches
 * (potentially: range, not line of sight) a model of the other side that holds an objective?
 */
fun GameState.sinThreatensObjectiveHolders(courtSide: Int): Boolean {
    val victims = objectiveHolders(1 - courtSide)
    if (victims.isEmpty()) return false
    return models.any { c ->
        val pool = spellBlood(courtSide, c)
        c.onTable && c.side == courtSide && c.status != Status.OUT && injurySpells.any { (spell, info) ->
            spell in c.def.abilities && pool >= info.first && victims.any { v -> within(c, v, (if (info.second < 0) c.def.move + 12 else info.second)) }
        }
    }
}

/** NEGATE FIRE: from a keyword (the Witchburner), or from gear or an ability that carries it. */
fun GameState.negatesFire(m: ModelState): Boolean =
    "NEGATE FIRE" in m.def.keywords || data.gearOf(m.def).any { "NEGATE FIRE" in it.tags } || data.abilitiesOf(m.def).any { "NEGATE FIRE" in it.tags }

/** [rng]: for what the end of an Activation may roll (a model taken Down beside a ledge); null in a test that needs none. */
fun GameState.endActivation(rng: Rng? = null) {
    val m = active
    if (m != null && m.escaped) { active = null; val e = settleEnd(m); lastEnd = e; activationEnded?.invoke(e); return }   // SCENARIOS-25: it is no longer there to end it anywhere
    if (m != null && !over && rng != null) volatileEnd(m, rng)      // SCENARIOS-27: in contact with an Ichor Pit
    if (m != null && !over) sanctumEnd(m, rng)
    if (m != null && m.alive && data.gearOf(m.def).any { it.id == "crown-of-hellfire" }) {
        // Searing Flames (compendium p.8): 1 Blood Marker next to each enemy within 1", except models with NEGATE FIRE. The marker is a placement like any other:
        // Mortal Suffering may turn it into a Sin Marker for the bearer, Perversion of God's Laws may turn it into a Sin Marker lost.
        for (e in enemiesOf(m).filter { near(it, m) && !negatesFire(it) }) {
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.searing_flames_is_scorched", "e" to name(e)))
            addBlood(e, 1, m)
        }
    }
    if (m != null && m.alive && "oppressive-brilliance" in m.def.abilities)
        for (e in enemiesOf(m).filter { within(it, m, 8) }) { addBlood(e, 1, m); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.blood_marker_on", "e" to name(e), "rule" to Names.rule("Oppressive Brilliance"))) }
    if (m != null && m.sacrament != null && m.sacramentLive) { m.sacrament = null; m.sacramentLive = false; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.s_ammunition_sacrament_ends", "m" to name(m))) }
    val lost = if (m != null) lostShots(m) else emptyMap()   // APP-287: read while the Activation is still the active one
    active = null; checkTrenchRaid()
    if (m != null) sceneActivationEnd(m)
    if (m != null) { val e = settleEnd(m, lost.values.firstOrNull()); lastEnd = e; activationEnded?.invoke(e) }
}

/**
 * Trench Raider: a warband captures a trench section at least 6" long that lies wholly within 8" of the enemy
 * Deployment Zone (its [Board.zoneDepth] outer battlefield columns, inside the [Board.rim]; SCENARIOS-5, SCENARIOS-11) when it has a model in it and no enemy model is within 1" of it.
 */
fun GameState.raidSections(side: Int): List<List<Pos>> = board.raidSections(enemyLeft = leftSide != side)

/** The trench sections at least 6" long lying wholly within 8" of the zone on the left edge ([enemyLeft]) or the right one (Rulebook p.93, Trench Raider). */
fun Board.raidSections(enemyLeft: Boolean): List<List<Pos>> =
    trenchSections.filter { sec -> sec.size >= 6 && sec.all { if (enemyLeft) it.x - (fieldLeft + zoneDepth - 1) <= 8 else (fieldRight + 1 - zoneRight) - it.x <= 8 } }

fun GameState.checkTrenchRaid() {
    if ("Trench Raider" !in scenario.deedVp) return
    for (side in taskOrder) {
        if ("Trench Raider" in deeds[side]) continue
        for (sec in raidSections(side)) {
            val mine = models.any { it.side == side && it.onTable && it.pos in sec }
            val contested = models.any { it.side != side && it.onTable && sec.any { c -> cheb(it.pos, c) <= 1 } }
            if (mine && !contested) { deed(side, "Trench Raider"); break }
        }
    }
}

/** Standard of Mammon, Kneel Before Me (Knights of Avarice): an enemy bearer within 1" of [m]. */
/** On your Knees! (campaign, Rulebook p.50): a Down model within 1" of an enemy with it cannot stand up. */
fun GameState.onKnees(m: ModelState) = enemiesOf(m).any { "on-your-knees" in it.def.abilities && it.onTable && it.alive && near(it, m) }
fun GameState.kneelBefore(m: ModelState) = enemiesOf(m).any { hasKit(it, "standard-of-mammon") && it.onTable && it.alive && near(it, m) }

/**
 * After [a], with every model's cell before it in [stood]: a Hide / Fade ends when the model moved (by itself or by a forced move), charged, retreated or
 * made a Ranged Attack, and when an enemy moved to within 1.5" of it (looked at where the move ends, not at every step).
 */
internal fun GameState.hideCheck(a: Action, stood: List<Pos>) {
    val moved = models.filterIndexed { i, m -> m.onTable && m.pos != stood[i] }
    for (h in models.filter { it.hidden }) {
        if (!h.onTable) { h.hidden = false; continue }
        val own = h in moved || (h.id == active?.id && (a is Action.Move || a is Action.Dash || a is Action.Charge || a is Action.Retreat || a is Action.Shoot))
        val found = moved.firstOrNull { it.side != h.side && apart(it, h) <= 1.5 + Geometry.EPS }
        if (own) { h.hidden = false; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.is_no_longer_hidden", "h" to name(h))) }
        else if (found != null) { h.hidden = false; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.is_found_moved_within", "h" to name(h), "found" to name(found))) }
    }
}

/** Wrathful Cherub Face: an enemy Anchorite Shrine with it stands within 1" of [m] ([m] without FEAR). */
fun GameState.cherubNear(m: ModelState) = "FEAR" !in m.def.keywords && enemiesOf(m).any { it.onTable && it.alive && hasKit(it, "wrathful-cherub-face") && near(it, m) }

/** The pseudo-ACTION that switches between the two models of a paired Activation (Faithful Followers). */
const val FAITHFUL_SWITCH = "faithful-switch"

/**
 * Faithful Followers (Mendelist Ammo Monk, Mercenaries p.7): "When you Activate a model within 1" of a Mendelist Ammo Monk, you can also Activate the
 * Mendelist Monk if they have not yet been Activated during the Turn. If you do so, the two models can take their ACTIONS in any order you wish, and you
 * can switch between the two models freely. If the Activation of either model ends ... the other model can carry on with its Activation normally."
 * The Monk that could join [m]'s Activation, or null.
 */
fun GameState.followerFor(m: ModelState): ModelState? =
    if (pairWaiting != null || jointTeam != null || act.ended || "faithful-followers" in m.def.abilities) null
    else models.firstOrNull { it !== m && it.side == m.side && it.alive && it.onTable && !it.activated && "faithful-followers" in it.def.abilities && near(it, m) }
        // FIRETEAM (Rulebook p.26): "You can Activate friendly models that are part of the same Fireteam simultaneously"
        ?: fireteamOf(m)?.let { team -> models.firstOrNull { it !== m && it.side == m.side && it.alive && it.onTable && !it.activated && fireteamOf(it) == team } }

/**
 * Whether the AI Activates a Fireteam at once: both stand with an enemy within 18", and neither carries a RELOAD weapon (its shot would end both Activations).
 */
fun GameState.autoTeam(m: ModelState, w: ModelState): Boolean = listOf(m, w).all { x ->
    x.status == Status.ACTIVE && enemiesOf(x).any { it.onTable && within(x, it, 18) } && data.weaponsOf(x.def).none { "RELOAD" in it.tags } }
private fun GameState.pairRule() = if (jointTeam != null) "Fireteam" else "Faithful Followers"
/** Starts the paired Activation: the Monk acts first (so a Sacrament can serve the friend in this very Activation); [m] waits with its own flags. */
fun GameState.beginPair(m: ModelState, monk: ModelState, rng: Rng?) {
    val team = if ("faithful-followers" in monk.def.abilities) null else fireteamOf(m)
    jointTeam = team
    if (team != null) models.forEach { it.teamHits.clear() }
    note(Tr.t("log.turns.is_activated_together_with", "v" to pairRule(), "monk" to name(monk), "m" to name(m)))
    pairWaiting = m; pairFlags = act
    beginActivation(monk, rng)
    if (team != null && !act.ended) switchPair()      // the model the player Activated acts first
}
/** Switches to the waiting model of a paired Activation. */
fun GameState.switchPair() {
    val w = pairWaiting ?: return; val f = pairFlags ?: return
    pairWaiting = active; pairFlags = act; active = w; act = f
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.switch_to", "v" to pairRule(), "w" to name(w)))
}
/** After one half of a paired Activation ended ([endActivation] ran for it): the other carries on, unless it is gone or its Activation has ended too. */
fun GameState.resumePair(): Boolean {
    val w = pairWaiting ?: run { jointTeam = null; return false }
    val f = pairFlags ?: return false
    pairWaiting = null; pairFlags = null
    if (over || !w.alive || f.ended) { jointTeam = null; return false }
    active = w; act = f
    // FIRETEAM: "if the Activation of either member of the Fireteam ends during a simultaneous Activation, it immediately ends for the other model too". A
    // player who ends one half, or has no ACTIONS left with it, could as well have switched first, so then the other one carries on.
    if (jointTeam != null && lastEnd?.reason !in setOf(EndReason.CHOSEN, EndReason.NO_ACTIONS_LEFT, EndReason.ACTION_LIMIT)) {
        endAct(EndReason.RULE, "Fireteam"); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.fireteam_the_activation_of_ends", "w" to name(w)))
    } else note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.carries_on_with_its_activation", "v" to pairRule(), "w" to name(w)))
    return true
}

// ---------- legal actions ----------
/** RULES-40: the Activation has had a Fight that closes the Shoot (Rulebook p.17): a blow struck, or the Fight ACTION used and not given up for Torture or Rend the World. */
internal fun GameState.foughtForShoot() = act.fightWeapons.isNotEmpty() || (act.fought && !act.stoodIn)

/**
 * A Fight ACTION has begun, so no other ACTION takes its place. A model with one Fight ACTION per weapon (Annihilator, an Additional Arm) may still
 * give up the ones it has left.
 */
internal fun GameState.fightBegun(m: ModelState) = act.fightWeapons.isNotEmpty() && "annihilator" !in m.def.abilities && !armMelee(m)

/**
 * The ranged weapons [m] carries that its Activation still lets it Shoot with, whoever is in range; [engaged]: an enemy is within 1" of it.
 * [fightCloses] false: as if it had not Fought nor Charged ([lostShots]).
 */
internal fun GameState.openGuns(m: ModelState, engaged: Boolean, fightCloses: Boolean = true): List<WeaponDef> =
    // Vengeful Scripture (Spoken) may target an enemy within 1".
    if (engaged) rangedWeapons(m).filter { it.id == "vengeful-scripture" && !act.shot && !act.shotNonAssault }
    else rangedWeapons(m).filter { w ->
        when {
            act.shot && !("QUICK BURSTS" in w.tags && w.id == act.lastShot && act.shots < 2) && !secondGun(m, w) -> false
            w.id in m.usedUp -> false
            (act.movedOrCharged || act.dashed) && isHeavy(m, w) -> false
            fightCloses && (act.charged || foughtForShoot()) && !isAssault(w) -> false   // only an ASSAULT weapon can Shoot after a Charge or Fight ACTION
            else -> true
        }
    }

/** The range and sight tests of a Shoot ACTION at [t] with [w] by a model that is not engaged ([legalActions], [shotsLost]). */
internal fun GameState.inShot(m: ModelState, w: WeaponDef, t: ModelState): Boolean =
    w.range != null && apart(m, t).let { d -> d <= w.range + Geometry.EPS && d > minRange(w) + Geometry.EPS * (if (minRange(w) > 0) 1 else -1) } && !t.hidden && sees(m, t)

/** APP-287: each enemy the active model could Shoot now but for having Fought or Charged (Rulebook p.17), with the first such weapon. */
fun GameState.shotsLost(): Map<Int, WeaponDef> = active?.takeIf { !act.ended }?.let { lostShots(it) }.orEmpty()

/** [shotsLost] for [m], also once its Activation is over and before the next one begins. */
internal fun GameState.lostShots(m: ModelState): Map<Int, WeaponDef> {
    if (!(act.charged || foughtForShoot()) || act.shot || act.command != null || !m.alive || m.inside || carriedBy(m) != null || ("slothful" in m.def.abilities && act.taken >= 2)) return emptyMap()
    val enemies = enemiesOf(m)
    if (enemies.any { near(it, m) }) return emptyMap()
    val open = openGuns(m, false)
    val closed = openGuns(m, false, fightCloses = false) - open.toSet()
    return buildMap {
        for (t in enemies) if (t.id != m.avoidId && open.none { inShot(m, it, t) }) closed.firstOrNull { inShot(m, it, t) }?.let { put(t.id, it) }
    }
}

/**
 * APP-189: what the active model could Shoot with now and how far, with a target or without one, by the same tests as [legalActions]: its own weapons, then
 * the gun batteries it can fire. Engaged, Vengeful Scripture reaches only the enemies within 1".
 */
fun GameState.gunsReady(): List<Pair<WeaponDef, Int>> {
    val m = active ?: return emptyList()
    if (act.command.let { it != null && it != Command.SHOOT }) return emptyList()
    if (act.ended || !m.alive || m.inside || carriedBy(m) != null || ("slothful" in m.def.abilities && act.taken >= 2)) return emptyList()
    val engaged = enemiesOf(m).any { near(it, m) }
    val guns = openGuns(m, engaged) + if (engaged) emptyList() else batteryGuns(m)
    return guns.mapNotNull { w -> w.range?.let { w to if (engaged) 1 else it } }
}

/**
 * What the active model may do now. [points] (APP-216) also lists a Shoot with no target for each BLAST weapon that can be aimed at a point: whether the
 * ACTION is open, by the same rules as every other Shoot (one-shot weapons, HEAVY, a forced first ACTION, ...), with an enemy to shoot or without one.
 * [canShootPoint] reads them; they are never applied.
 */
fun GameState.legalActions(points: Boolean = false): List<Action> = openActions(points).let { all -> active?.let { whileCarrying(it, all) } ?: all }
private fun GameState.openActions(points: Boolean): List<Action> {
    val m = active ?: return listOf(Action.End)
    if (act.ended || !m.alive) return listOf(Action.End)
    if (m.inside) {
        val eater = models.firstOrNull { it.devoured === m } ?: return listOf(Action.End)
        return if (act.fought) listOf(Action.End) else meleeWeapons(m).map { Action.Fight(eater.id, it.id) as Action } + Action.End
    }
    // Slothful (Sloth, p.39): no more than 2 ACTIONS in an Activation (a Move or Dash already begun may be carried on).
    val capped = "slothful" in m.def.abilities && act.taken >= 2
    if (capped && !act.moveOpen && !act.dashOpen) return listOf(Action.End)
    val out = ArrayList<Action>()
    val enemies = enemiesOf(m)
    val isEngaged = enemies.any { near(it, m) }
    val allowance = moveAllowanceH(m, act.standingUp)

    val mb = moveBudgetH(); val db = dashBudgetH()
    val held = held(m)
    val command = act.command
    // RULES-32 (Rulebook p.17): a model within 1" of enemies may Move or Dash as long as it stays within 1" of all of them ([moveSearch])
    val reachable = if ((command == null || command == Command.MOVE) && !act.heavyShot && mb > 0) moveCellsH(m, mb) else emptySet()
    if (command == null && db > 0 && !act.heavyShot && !act.ended && !noDash(m)) dashCells(m, db, if (db == mb && held == isEngaged) reachable else moveCellsH(m, db, dash = true)).forEach { out += Action.Dash(it) }
    reachable.forEach { out += Action.Move(it) }
    // Slashing Attack (Assassin's Dagger, Sultanate p.8): once it has drawn blood, a Dash ACTION may retreat
    if (command == null && slashDash(m) && db > 0 && !act.heavyShot && isEngaged && !act.ended && !noDash(m)) retreatCellsH(m, db).forEach { out += Action.Retreat(it) }
    if ((command == null || command == Command.CHARGE) && !act.movedOrCharged && !act.heavyShot) {
        if (!held) {
            if (!act.shotNonAssault) for (e in enemies.filter { sees(m, it) && within(m, it, 12) && !it.hidden }) {
                if (envyBlocks(m, e)) continue
                val clear = chargePlan(m, e); var inTheWay = false
                fun offer(rough: Boolean, plan: GameState.Plan?) {
                    if (plan != null) out += Action.Charge(e.id, rough = rough)
                    else for (x in interposers(m, e, rough = rough)) {
                        inTheWay = true
                        // Interposing Enemy Models: the enemy in the way is charged instead, even without a Line of Sight to it.
                        if (within(m, x, 12) && !envyBlocks(m, x) && Action.Charge(x.id, rough = rough) !in out && chargePlan(m, x, rough = rough) != null) out += Action.Charge(x.id, rough = rough)
                    }
                }
                offer(false, clear)
                // MOVE-28 (p.18): climbing, jumping and crossing Dangerous ground are optional in a charge: the way over them is another choice, when it is shorter or the only one
                if (mayBeShorter(m, e, clear)) offer(true, roughPlan(m, e, clear))
                if (board.hasDrops && chargePlan(m, e, dive = true) != null) out += Action.Charge(e.id, dive = true)
                // RULES-39 (p.18): the target has to be visible and within 12", not the way to it: a Charge along a longer one may be declared, and falls short
                if (clear == null && !inTheWay && out.none { it is Action.Charge && it.targetId == e.id } && shortCharge(m, e) != null) out += Action.Charge(e.id)
                if ("temporal-assassin" in m.def.abilities && !act.fought && clear != null) {
                    // Temporal Assassin: a second visible enemy within 12" with a free cell next to it.
                    for (e2 in enemies) if (e2.id != e.id && sees(m, e2) && within(m, e2, 12) && !envyBlocks(m, e2) && landingCell(m, e2, e) != null) out += Action.Charge(e.id, second = e2.id)
                }
            }
        } else {
            // Prideful (Pride, p.17): a Yoke Fiend without a Restraining Muzzle cannot voluntarily make a retreat move
            // Gluttonous (Gluttony, p.32): no Retreat while an enemy within 1" has Blood Markers next to it.
            val gluttonousHeld = "gluttonous" in m.def.abilities && enemiesOf(m).any { near(it, m) && it.blood > 0 }
            // Sacred Code (Knights of Saint Lazarus, Procession p.44): no voluntary Retreat ACTION (the warband is known by its Leper-Knights' Knightly Code)
            val sacredCode = sideHas(m.side, "knightly-code")
            if ("prideful" !in m.def.abilities && !gluttonousHeld && !sacredCode) retreatCellsH(m, allowance).forEach { out += Action.Retreat(it) }
        }
    }
    if (isEngaged) {
        for (w in openGuns(m, true)) for (t in enemies.filter { near(m, it) }) out += Action.Shoot(t.id, w.id)
    } else {
        for (w in openGuns(m, false)) {
            if (points && pointBlast(w)) out += Action.Shoot(-1, w.id)
            for (t in enemies) {
                if (inShot(m, w, t)) {
                    out += Action.Shoot(t.id, w.id)
                    if (w.id == "autocannon") out += Action.Shoot(t.id, w.id, "fullauto")
                    // Excruciate (compendium p.8) is the player's choice, made before the attack, and needs STRONG or contact with a friendly model.
                    if (canExcruciate(m, w)) out += Action.Shoot(t.id, w.id, "excruciate")
                    if (canOvercharge(m, w)) out += Action.Shoot(t.id, w.id, "overcharge")
                }
            }
        }
        // SIM-25: a Shoot ACTION with a gun battery (Sultanate p.21)
        for (w in batteryGuns(m)) for (t in enemies) if (!t.hidden && shotGap(m, w, t) <= w.range!! + Geometry.EPS && shotSees(m, w, t)) out += Action.Shoot(t.id, w.id)
    }
    if ((!act.fought || act.harrowFoes.isNotEmpty()) && isEngaged && !act.shotNonAssault) {
        for (w in fightWeapons(m).distinctBy { it.id }) for (t in enemies) {
            if (act.harrowFoes.isNotEmpty() && t.id !in act.harrowFoes) continue
            if (copiesLeft(m, w) <= 0) continue
            if (!near(m, t)) continue
            if (w.id == "trample") continue
            out += Action.Fight(t.id, w.id)
        }
    }
    // Trample ACTION (Brazen Bull, Sultanate; Amalgam, Black Grail p.16): a Melee Attack against an enemy that is Down, beside any Fight ACTION
    if (!act.trampled && isEngaged && !act.shotNonAssault && meleeWeapons(m).any { it.id == "trample" })
        for (t in enemies) if (t.status == Status.DOWN && near(m, t)) out += Action.Fight(t.id, "trample")
    // Whip of God (Castigator, Trench Pilgrims): its Melee Attacks may target a friendly model within 1" instead of an enemy
    if (!act.fought && !act.shotNonAssault && "whip-of-god" in m.def.abilities && m.status == Status.ACTIVE)
        for (w in fightWeapons(m).distinctBy { it.id }) for (f in alliesOf(m).filter { it.onTable && near(m, it) }) if (copiesLeft(m, w) > 0) out += Action.Fight(f.id, w.id)
    if (m.avoidId >= 0) out.removeAll { (it is Action.Shoot && it.targetId == m.avoidId) || (it is Action.Fight && it.targetId == m.avoidId) || (it is Action.Charge && it.targetId == m.avoidId) }
    // Wrathful Cherub Face: no ACTION needing a Risky Success Roll while within 1" of the Shrine
    fun cower() { if (cherubNear(m)) out.removeAll { a -> a is Action.Dash || (a is Action.Cast && actionRoll(m, a)?.risky == true) ||
        (a is Action.Shoot && "RISKY" in (data.weaponsOf(m.def).firstOrNull { it.id == a.weaponId }?.tags ?: emptyList())) ||
        (a is Action.Shoot && a.mode == "fullauto") || (a is Action.Fight && "RISKY" in (data.weaponsOf(m.def).firstOrNull { it.id == a.weaponId }?.tags ?: emptyList())) } }
    // APP-269 (Court p.9): a model carrying out a Command takes that one ACTION. It is not Activated, so no rule about the first ACTION of an Activation binds it.
    if (command != null) {
        out.retainAll { when (command) { Command.MOVE -> it is Action.Move; Command.CHARGE -> it is Action.Charge; Command.FIGHT -> it is Action.Fight && it.weaponId != "trample"; Command.SHOOT -> it is Action.Shoot } }
        cower()
        out += Action.End
        return out.distinct()
    }
    if (capped) { out.retainAll { (it is Action.Move && act.moveOpen) || (it is Action.Dash && act.dashOpen) }; out += Action.End; return out.distinct() }
    // Possessed (campaign, Rulebook p.54): more than 1" from every enemy, the first ACTION is a Dash, "even if another rule states that it cannot"; the first 3" lead
    // straight away from where it started, "if it is possible"
    if (possessedNow(m, isEngaged)) {
        val runs = out.filterIsInstance<Action.Dash>().ifEmpty { if (db > 0) dashCells(m, db, moveCellsH(m, db, dash = true)).map { Action.Dash(it) } else emptyList() }
        val straight = runs.filter { straightAway(m, it.to) }
        if (runs.isNotEmpty()) return straight.ifEmpty { runs }
    }
    val lure = m.lured
    if (lure != null && lure.alive && !act.movedOrCharged) {
        // Call of the Flesh: the first ACTION must be a Move, Charge or Retreat toward the caster.
        val charges = out.filter { it is Action.Charge && it.targetId == lure.id }
        val forced = if (charges.isNotEmpty() && within(m, lure, 12)) (if (charges.any { !(it as Action.Charge).dive && !it.rough }) charges.filter { !(it as Action.Charge).dive } else charges)
        else {
            fun dest(a: Action) = when (a) { is Action.Move -> a.to; is Action.Retreat -> a.to; else -> null }
            val moves = out.filter { dest(it) != null }
            val best = moves.minOfOrNull { cheb(dest(it)!!, lure.pos) }
            moves.filter { cheb(dest(it)!!, lure.pos) == best }
        }
        if (forced.isNotEmpty()) return forced
    }
    out += castOptions(m)
    pairWaiting?.let { w -> if (w.alive && pairFlags?.ended == false) out += Action.Cast(FAITHFUL_SWITCH, w.id) }
    // Wrathful Cherub Face, Cower Before The Lord (Saint Methodius, p.17): a model without FEAR that starts its Activation within 1" of the Shrine
    // must Retreat (its first ACTION here), and takes no ACTION needing a Risky Success Roll while within 1" of it.
    if (act.cherub && !act.movedOrCharged) out.filter { it is Action.Retreat }.let { if (it.isNotEmpty()) return it + Action.End }
    cower()
    // Target of Wrath (Tarnished Armour, Heretic Legions p.15): within 12" of a wearer in Line of Sight that it can reach, the first ACTION must be a Charge at the wearer
    // without crossing Dangerous terrain, climbing, jumping, jumping down or a Diving Charge
    if (act.taken == 0 && !act.movedOrCharged) {
        val wrath = out.filterIsInstance<Action.Charge>().filter { c -> !c.dive && !c.rough && c.second < 0 && model(c.targetId).let { w -> hasKit(w, "tarnished-armour") && within(m, w, 12) && sees(m, w) && chargePlan(m, w)?.let { p -> planHazards(m, p).isEmpty() } == true } }
        if (wrath.isNotEmpty()) return wrath.distinct()
    }
    if ("wrathful" in m.def.abilities && !isEngaged && act.taken == 0 && !act.movedOrCharged) {
        // Wrathful (Wrath, p.36): more than 1" from every enemy with one within 12" in Line of Sight, the first ACTION is a Charge at the closest enemy.
        val seen = enemies.filter { within(m, it, 12) && sees(m, it) }
        if (seen.isNotEmpty()) {
            val d = enemies.minOf { apart(m, it) }
            val prey = enemies.filter { apart(m, it) == d }.map { it.id }.toSet()
            val forced = out.filter { it is Action.Charge && it.targetId in prey }
            if (forced.isNotEmpty()) return forced
        }
    }
    out += Action.End
    return out.distinct()
}

/** APP-286: why the active model cannot Charge an enemy it sees within 12", in the order they are told. */
enum class ChargeBlock { MOVED, SHOT, ENGAGED, IN_THE_WAY, NO_WAY, RULE }

/**
 * APP-286: each enemy the active model sees within 12" that [legal] (its [legalActions]) offers no Charge at, and why, by the tests [legalActions] makes (Rulebook p.17, p.18).
 * Empty after a Charge, in a Command and when the Activation is over.
 */
fun GameState.chargeBlocks(legal: List<Action> = legalActions()): Map<Int, ChargeBlock> {
    val m = active ?: return emptyMap()
    if (act.ended || !m.alive || m.inside || act.charged || act.command != null) return emptyMap()
    val can = legal.filterIsInstance<Action.Charge>().mapTo(HashSet()) { it.targetId }
    return enemiesOf(m).filter { it.id !in can && !it.hidden && within(m, it, 12) && sees(m, it) }.associate { e ->
        e.id to when {
            act.movedOrCharged -> ChargeBlock.MOVED
            act.shotNonAssault -> ChargeBlock.SHOT
            held(m) -> ChargeBlock.ENGAGED
            chargePlan(m, e) != null || chargePlan(m, e, rough = true) != null -> ChargeBlock.RULE
            interposers(m, e).any { it.id in can } || interposers(m, e, rough = true).any { it.id in can } -> ChargeBlock.IN_THE_WAY   // the reason names it as the one to charge, so it must be one that can be
            else -> ChargeBlock.NO_WAY
        }
    }
}

internal fun GameState.possessedNow(m: ModelState, engaged: Boolean = enemiesOf(m).any { near(it, m) }) =
    "injury-possessed" in m.def.abilities && !engaged && act.taken == 0 && !act.movedOrCharged && !act.dashed && !act.shot && !act.fought
/** Ends 3" or more from where [m] stands, so the way there can begin with 3" in a straight line. */
internal fun straightAway(m: ModelState, to: Pos): Boolean = Pt.centreOf(to).let { c ->
    val dx = Geometry.toInches(c.x - m.at.x); val dy = Geometry.toInches(c.y - m.at.y); dx * dx + dy * dy >= 9 - Geometry.EPS }

/** Rend the World at a point that is not an enemy's position (SIM-10): checked by [canRendAt], as point shots are by [canShootPoint]. */
internal fun GameState.isRendAtPoint(m: ModelState, a: Action): Boolean {
    if (a !is Action.Cast || a.spell != "rend-the-world") return false
    val at = Pos.read(a.cmd.substringBefore(':')) ?: return false
    val n = a.cmd.substringAfter(':', "").toIntOrNull() ?: return false
    return canRendAt(m, at, n) && a == rendAction(m, at, n)
}

/** RULES-15: Burning Inferno cast at a point (Court p.11, Rulebook p.24): checked by [canInfernoAt], as point shots are by [canShootPoint]. */
internal fun GameState.isInfernoAtPoint(m: ModelState, a: Action): Boolean {
    if (a !is Action.Cast) return false
    val at = infernoPoint(a) ?: return false
    return canInfernoAt(m, at, a.cost) && a == infernoAction(at, a.cost)
}

/** A Cast Spell or special ACTION aimed at a point, not listed in [legalActions]: Rend the World (SIM-10) or Burning Inferno (RULES-15). */
internal fun GameState.isCastAtPoint(m: ModelState, a: Action): Boolean = act.command == null && (isRendAtPoint(m, a) || isInfernoAtPoint(m, a))

/** Throws when [m] may not take [a] now. */
private fun GameState.requireLegal(m: ModelState, a: Action) {
    // A shot at a point is checked by canShootPoint (any visible free point can be picked, so they are not listed).
    if (a is Action.Shoot && a.at != null) { val w = data.weaponsOf(m.def).firstOrNull { it.id == a.weaponId } ?: data.weapon(a.weaponId); require(canShootPoint(m, w, a.at)) { "illegal action $a" } }
    // MOVE-2, MOVE-14: a Move, Dash or Retreat to an exact point (a Move or Dash also through ghosts), checked by pointMoveLegal
    else if ((a is Action.Move && a.at != null) || (a is Action.Dash && a.at != null) || (a is Action.Retreat && a.at != null)) require(pointMoveLegal(m, a)) { "illegal action $a" }
    else if ((a is Action.Move && a.via.isNotEmpty()) || (a is Action.Dash && a.via.isNotEmpty())) error("illegal action $a: ghosts need an end point")
    else require(a in legalActions() || (carriedBy(m) == null && isCastAtPoint(m, a))) { "illegal action $a" }
}

internal fun GameState.applyAction(a: Action, rng: Rng, checked: Boolean = true) {
    val m = active ?: error("no active model")
    riskyFailed = false
    val wasEnded = act.ended
    if (checked) requireLegal(m, a)
    // SCENARIOS-27: the pit it takes this ACTION beside; the rest of a Move, a Dash, a Shoot or a Fight already begun is no new ACTION
    val goesOn = when (a) {
        is Action.End -> true; is Action.Move -> act.moveOpen; is Action.Dash -> act.dashOpen; is Action.Shoot -> act.shootOpen; is Action.Fight -> act.fightWeapons.isNotEmpty() && !act.fought
        is Action.Cast -> a.spell == SUCKED_DRY; else -> false
    }
    val pit = if (goesOn) null else volatilePit(m)
    val atCache = cacheWeapon(m, a)      // SCENARIOS-23: an attack on a Supply Cache is part of a Shoot or Fight ACTION like any other
    if (a !is Action.Fight && atCache?.kind != tc.engine.data.WeaponKind.MELEE && act.fightWeapons.isNotEmpty()) act.fought = true      // anything else ends the Fight ACTION: no Off-Hand attack later
    if (a !is Action.Shoot && atCache?.kind != tc.engine.data.WeaponKind.RANGED) act.shootOpen = false
    if (a !is Action.Cast) { acediaActive = m.acedia; m.acedia = false }
    if (a is Action.Move || a is Action.Dash || a is Action.Charge || a is Action.Retreat) m.fortified = false
    // Taking any ACTION other than a Move or Dash closes an open Move / Dash: its unspent inches are lost.
    if (a !is Action.Move && a !is Action.Dash) { act.moveOpen = false; act.dashOpen = false }
    // Switching between Move and Dash also ends the one that was left: what it had not spent is lost.
    if (a is Action.Dash) act.moveOpen = false
    if (a is Action.Move) act.dashOpen = false
    act.halted = false
    act.doing = when (a) {
        is Action.Move -> Doing.MOVE; is Action.Dash -> Doing.DASH; is Action.Charge -> Doing.CHARGE; is Action.Retreat -> Doing.RETREAT
        is Action.Cast -> Doing.OWN; else -> Doing.OTHER
    }
    when (a) {
        is Action.End -> { if (legalActions().size > 1) act.endChosen = true; act.ended = true; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.ends_its_activation", "m" to name(m))) }
        is Action.Move -> {
            val budget = moveBudgetH()
            val plan = if (a.at != null) null else movePlanH(m, a.to, budget = budget) ?: GameState.Plan(emptyList(), emptyList())
            val len = if (a.at != null) pathLegs(m, a.via, a.at, budget)!!.last() else plan!!.len
            act.movedOrCharged = true
            note(Tr.t("log.turns.moves_of", "m" to name(m), "v" to m.pos.x, "v2" to m.pos.y, "v3" to a.to.x, "v4" to a.to.y, "v5" to (inch(len / 100.0)), "v6" to (inch(budget / 100.0))))
            if (a.via.isNotEmpty()) note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.via_ghosts", "n" to a.via.size))
            // MOVE-14: an exact point is walked leg by leg from the base's own point (one leg without ghosts)
            if (a.at != null) walkPath(m, a.via, a.at, budget, rng, "move") else if (plan!!.cells.isNotEmpty()) walk(m, plan.cells, rng)
            if (multiStep) { act.moveLeft = budget - len; act.moveOpen = act.moveLeft > 0 && !act.ended && !act.halted }
        }
        is Action.Dash -> {
            val budget = dashBudgetH()
            val plan = if (a.at != null) null else movePlanH(m, a.to, budget = budget, dash = true) ?: GameState.Plan(emptyList(), emptyList())
            val len = if (a.at != null) pathLegs(m, a.via, a.at, budget)!!.last() else plan!!.len
            val first = !act.dashed
            act.dashed = true
            var bonus = dashDice(m)
            // Black Serenade (Horn of Luxuria, Lust p.27): a Lust model dashing may spend 1 Sin Marker as if casting a Goetic Spell for +1 DICE.
            if (first && sideHas(m.side, "vetiti-voluptas") && spellBlood(m.side, m) >= 1 && models.any { it.side == m.side && it.onTable && it.alive && "horn-of-luxuria" in it.def.gear } &&
                (choosers[m.side]?.castBlackHeart(this, m, bonus + agile(m), true, BLACK_SERENADE_DASH) ?: true) && payBlood(1, m.side, m, "Black Serenade")) {
                bonus += 1; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.black_serenade_spends_a_sin", "m" to name(m)))
            }
            // Holy Diesel Engine, Advanced Design (Saint Methodius, p.17): +2 DICE on the Dash for 1 Blood Marker on the Shrine
            if (first && hasKit(m, "holy-diesel-engine") && (choosers[m.side]?.advancedDesign(this, m, bonus + agile(m) + lopingDash(m)) ?: false)) {
                bonus += 2; addBlood(m, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.advanced_design_takes_a_blood", "m" to name(m), "blood" to m.blood))
            }
            if (first) bonus += beastDash(m, bonus + agile(m) + lopingDash(m))
            if (!first || riskySuccess(m, rng, bonus + agile(m) + lopingDash(m), "RISKY DASH")) {
                if (multiStep) { act.dashLeft = budget - len; act.dashOpen = act.dashLeft > 0 }
                note(Tr.t("log.turns.dashes_of", "m" to name(m), "v" to m.pos.x, "v2" to m.pos.y, "v3" to a.to.x, "v4" to a.to.y, "v5" to (inch(len / 100.0)), "v6" to (inch(budget / 100.0))))
                if (a.via.isNotEmpty()) note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.via_ghosts", "n" to a.via.size))
                if (a.at != null) walkPath(m, a.via, a.at, budget, rng, "dash") else if (plan!!.cells.isNotEmpty()) walk(m, plan.cells, rng, "dash")
                if (act.ended || act.halted) act.dashOpen = false
            } else {
                note(Tr.t("log.turns.fails_the_risky_roll_to", "m" to name(m)))
                endAct(EndReason.RISKY_FAILED, "RISKY DASH")
            }
        }
        is Action.Charge -> doCharge(m, model(a.targetId), a.dive, rng, a.second, a.rough)
        is Action.Retreat -> if (slashDash(m)) {
            act.dashed = true
            val dice = dashDice(m) + agile(m) + lopingDash(m)
            if (riskySuccess(m, rng, dice + beastDash(m, dice), "RISKY DASH")) {
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.slashing_attack_dashes_out_of", "m" to name(m)))
                doRetreat(m, a.to, rng)
            } else { note(Tr.t("log.turns.fails_the_risky_roll_to", "m" to name(m))); endAct(EndReason.RISKY_FAILED, "RISKY DASH") }
        } else {
            doRetreat(m, a.to, rng)
            // MOVE-2: a Retreat put down on an exact ¼" point of its cell
            if (a.at != null && m.pos == a.to && m.status == Status.ACTIVE && retreatPointOk(m, a.at)) m.at = a.at
        }
        is Action.Shoot -> {
            val w = data.weaponsOf(m.def).firstOrNull { it.id == a.weaponId } ?: data.weapon(a.weaponId)
            if (a.at != null) doShootPoint(m, a.at, w, rng)
            else if (a.mode == "overcharge" && canOvercharge(m, w)) {
                // Overcharge: then 1 Blood Marker on the shooter, and its Activation ends
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.overcharges_the_blast_and_reload", "m" to name(m), "weapon" to Names.weaponNamed("Punt Gun")))
                doShoot(m, model(a.targetId), overcharged(w), rng)
                if (m.alive) { addBlood(m, 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.overcharge_a_blood_marker_on", "m" to name(m), "blood" to m.blood)) }
                endAct(EndReason.RULE, Tr.t("card.turns.overcharge", "weapon" to Names.weaponNamed("Punt Gun")))
            }
            else if (a.mode == "fullauto" && w.id == "autocannon") { note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.turns_the_to_full_auto", "m" to name(m), "weapon" to Names.weaponNamed("Autocannon"))); doShoot(m, model(a.targetId), fullAuto(w), rng) }
            else doShoot(m, model(a.targetId), w, rng, excruciate = a.mode == "excruciate" && canExcruciate(m, w))
        }
        is Action.Fight -> doFight(m, model(a.targetId), data.weaponOf(m.def, a.weaponId), rng)
        is Action.Cast -> { doCast(m, a, rng); playTested() }   // APP-73: one whose roll never came still shows
    }
    if (pit != null) volatileAction(m, pit)
    settleCrates()
    // Charm of Acedia lasts until the caster's next Success Roll this Activation (Court p.40): an ACTION without one (a Move) leaves it in place.
    if (acediaActive && !act.ended) m.acedia = true
    acediaActive = false
    if (act.slipTo >= 0) { val t = model(act.slipTo); act.slipTo = -1; if (!over && m.status == Status.ACTIVE && t.alive && t.onTable) slipstream(m, t) }
    if (act.harrow) { act.harrow = false; if (!over && !act.ended && m.status == Status.ACTIVE && m.onTable) harrowingAssault(m, rng) }
    if (m.lured != null && (a is Action.Move || a is Action.Retreat || a is Action.Charge)) { m.avoidId = m.lured!!.id; m.lured = null }
    // Inspiring Relic: the bearer does not end its activation after a failed Risky Success Roll
    if (riskyFailed && !wasEnded && act.ended && m.status == Status.ACTIVE && data.gearOf(m.def).any { "INSPIRING RELIC" in it.tags }) { act.ended = false; act.endReason = null; act.endDetail = null; note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.s_inspiring_relic_the_activation", "m" to name(m))) }
    // Blessed Icon and Unholy Trinket, Talisman (Rulebook p.39, p.41): once a game, after a failed Risky Success Roll, the model's Activation does not end
    val talisman = talisman(m)
    if (riskyFailed && !wasEnded && act.ended && act.endReason == EndReason.RISKY_FAILED && m.status == Status.ACTIVE && talisman != null &&
        choosers[m.side]?.blessedIcon(this, m, act.endDetail ?: Tr.t("card.turns.a_risky_success_roll")) != false) {
        m.usedUp += talisman; act.ended = false; act.endReason = null; act.endDetail = null
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.uses_its_talisman_the_activation", "m" to name(m), "rule" to Names.rule(data.rule(talisman).name)))
    }
    settleLedges(rng)
    if (m.status != Status.ACTIVE) endAct(if (m.status == Status.OUT) EndReason.OUT_OF_ACTION else EndReason.TAKEN_DOWN)       // a model that is Down (or gone) cannot act any more this turn
    allAreBeneathMe(m)
}

/** Laurels of the Supreme - All are Beneath Me: once per Activation, a model that sees an enemy at least 2" below it gains a Blessing Marker. */
private fun GameState.allAreBeneathMe(m: ModelState) {
    if (act.beneath || !m.alive || m.id != active?.id || m.status == Status.OUT || "laurels-of-the-supreme" !in m.def.gear) return
    if (enemiesOf(m).any { it.onTable && standHeight(m.pos, m) - standHeight(it.pos, it) >= 2 && sees(m, it) }) {
        act.beneath = true; addBlessing(m); note(Tr.t("log.turns.all_are_beneath_me_looks", "m" to name(m), "blessing" to m.blessing))
    }
}

/** A free cell within 1" of `target` (not on dangerous ground, not beside `avoid` if possible) for a Temporal Assassin to reappear on. */
private fun GameState.landingCell(m: ModelState, target: ModelState, avoid: ModelState?): Pos? {
    val cells = ring(target.pos, clearance(m, target)).filter { p -> walkable(p, m) && !board.dangerous(p) && touch(p, m, target) }
    return cells.filter { it != m.pos }.minByOrNull { p -> enemiesOf(m).count { it.id != target.id && touch(p, m, it) } * 10 + (if (avoid != null && touch(p, m, avoid)) 1 else 0) }
}

/**
 * Temporal Assassin: after the Charge move, a Fight ACTION on the first target; then the Assassin is removed and redeployed within 1" of the
 * second target for a second Fight ACTION. Both attacks use the same Melee Weapon and no further Fight ACTION is allowed this activation.
 */
internal fun GameState.temporalStrike(m: ModelState, first: ModelState, second: ModelState, rng: Rng) {
    val w = meleeWeapons(m).maxByOrNull { cache.get(attackContext(m, it, first, charged = true)).second.pDownOrWorse } ?: return
    act.fought = true
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.splits_itself_through_time", "m" to name(m), "rule" to Names.rule("Temporal Assassin")))
    fun strike(t: ModelState) { cleave(m, w) { if (!over && t.alive && m.status == Status.ACTIVE && near(m, t)) resolveAttack(m, w, t, rng) } }
    note(Tr.t("log.turns.fights_with", "m" to name(m), "first" to name(first), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
    strike(first)
    if (over || !m.alive || !second.alive) return
    val at = landingCell(m, second, null) ?: return
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.reappears_beside_at", "m" to name(m), "second" to name(second), "atX" to at.x, "atY" to at.y))
    m.pos = at
    emitMotion(Motion.Special(m.id, Names.rule("Temporal Assassin"), second.id, SpecialFx.PORTAL))
    note(Tr.t("log.turns.fights_with_2", "m" to name(m), "second" to name(second), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
    strike(second)
}

/**
 * Time Slip (Sultanate p.13): after a failed attack on a Sultanate Assassin it may redeploy within 6" and more than 1" from every enemy. When the attack
 * was a BLAST that scattered to [blast], it goes outside the [radius] (or out of sight of the point) if it can.
 */
internal fun GameState.timeSlip(t: ModelState, blast: Pos? = null, radius: Int = 0) {
    if (!t.alive) return
    val foes = enemiesOf(t)
    val cells = slipCells(t)
    // stay in the fight: the cell closest to an enemy, keeping out of reach of the one that just missed
    val to = cells.filterNot { blast != null && slipCaught(t, it, blast, radius) }.ifEmpty { cells }.minByOrNull { p -> (foes.minOfOrNull { cheb(p, it.pos) } ?: 99) * 1.0 + cheb(p, t.pos) * 0.01 } ?: return
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.slips_into_the_future_now", "t" to name(t), "toX" to to.x, "toY" to to.y, "rule" to Names.rule("Time Slip")))
    t.pos = to; t.slipped = true
    offTurn(OffTurn.TIME_SLIP) { emitMotion(Motion.Special(t.id, Names.rule("Time Slip"), -1, SpecialFx.PORTAL)) }
}

/** Where Time Slip (Sultanate p.13) can put [t]: within 6", on safe ground it can stand on, not within 1" of an enemy. */
internal fun GameState.slipCells(t: ModelState): List<Pos> {
    val foes = enemiesOf(t)
    val cells = ArrayList<Pos>()
    for (dx in -6..6) for (dy in -6..6) {
        val p = Pos(t.pos.x + dx, t.pos.y + dy)
        if (p == t.pos || !board.inBounds(p) || !walkable(p, t) || board.dangerous(p) || standHeight(p, t) != 0) continue
        if (foes.any { touch(p, t, it) }) continue
        cells += p
    }
    return cells
}

/** Whether a blast of [radius] at [blast] catches [t] standing on [p]. */
internal fun GameState.slipCaught(t: ModelState, p: Pos, blast: Pos, radius: Int): Boolean = toPoint(t, blast, p) <= radius + Geometry.EPS && seesPoint(t, blast, p)

internal fun GameState.checkElimination() {
    for (e in models.filter { !it.alive && it.devoured != null }) release(e, Tr.t("card.turns.the_was_taken_out_of", "model" to Names.modelNamed("Sin Eater")))
    tally()
    for (s in 0..1) if (livingCount(s) == 0) finish(1 - s, Tr.t("card.turns.side_eliminated", "v" to ('A' + s)))
}

internal fun GameState.finish(w: Int, reason: String) {
    if (over) return
    tally()
    over = true; winner = w; endReason = reason
    note(Tr.t("log.turns.game_over", "v" to tc.engine.play.LogText.GAME, "v2" to (if (w < 0) Tr.t("log.turns.draw") else Tr.t("log.turns.side_wins", "v" to ('A' + w))), "reason" to reason))
}

/** APP-107: [side] loses the game here, with the Victory Points as they stand. */
internal fun GameState.giveUp(side: Int, reason: String) = finish(1 - side, reason)

// ---------- end of turn ----------
/** Glorious Deeds that a warband's own rules add to the scenario's list (Petty Noble, Envy; Gather Knowledge, Combat Biologist), worth 1 VP: the compendium gives no value of its own. */
private val EXTRA_DEEDS = ScenarioBrief.warbandDeedVp
/** [by]: the model that did it; none for a deed of the whole warband. */
internal fun GameState.deed(side: Int, name: String, by: ModelState? = null) {
    if (side == NEUTRAL || (name !in scenario.deedVp && !(name in EXTRA_DEEDS && scenario.deedVp.isNotEmpty())) || name in deeds[side]) return
    deeds[side][name] = turn
    if (by != null) deedBy[side][name] = by.id
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.turns.glorious_deed_for_side", "v" to ('A' + side), "name" to Names.shown(name)))
}

/**
 * Majority of the models standing on the objective wins control; ties and empty objectives are uncontrolled. The objective is the whole terrain
 * piece the marker `o` lies on (v1.1), or the 3x3 cells round the marker on a table that only has a point.
 * In The High Ground the side with the higher model controls it first ([higherOn], Rulebook p.97).
 * Unresolved in the bundled v1.1 text: ties (kept uncontrolled) and how a base lying half over the edge counts (its centre decides).
 */
fun GameState.objectiveController(o: Pos): Int {
    val n = IntArray(2)
    val area = board.objectiveArea(o)
    higherOn(area)?.let { return it }
    for (m in models) if (m.onTable && m.side != NEUTRAL && m.pos in area) n[m.side]++
    return when { n[0] > n[1] -> 0; n[1] > n[0] -> 1; else -> -1 }
}

/**
 * APP-242: the VP each side would get from the objective whose marker is at `o` if the Turn ended now: for controlling it, and II's for a model within 1"
 * (Rulebook p.80). Not the points of the end of the game (XI's secret priority objectives), nor the models that may flee in the Morale step.
 */
fun GameState.objectivePoints(o: Pos): IntArray {
    val out = IntArray(2)
    val c = objectiveController(o)
    if (c >= 0) out[c] += scenario.vpPerObjectiveEachTurn
    if (scenario.rules.nearVp > 0) for (s in 0..1) if (nearObjective(o, s)) out[s] += scenario.rules.nearVp
    return out
}

/** The side that would score more from the objective at `o` if the Turn ended now ([objectivePoints]); -1: nobody, or both the same. */
fun GameState.objectiveLeader(o: Pos): Int = leaderOf(objectivePoints(o))
/** The side with more of `points` (by side), -1 when they are the same. */
internal fun leaderOf(points: IntArray): Int = if (points[0] > points[1]) 0 else if (points[1] > points[0]) 1 else -1

fun GameState.endTurn(rng: Rng) {
    if (over) return
    if (scenario.morale) { morale(rng); if (over) return }
    sceneTurnEnd()
    if (scenario.vpPerObjectiveEachTurn > 0) for (o in scenario.objectives) {
        val c = objectiveController(o)
        if (c >= 0) { vp[c] += scenario.vpPerObjectiveEachTurn; note(Tr.t("log.turns.side_holds_objective_vp", "v" to ('A' + c), "oX" to o.x, "oY" to o.y, "vpPerObjectiveEachTurn" to scenario.vpPerObjectiveEachTurn)) }
    }
    rollForLastTurn(rng)
    if (turn >= maxTurns) endOfGame()
}

private fun GameState.endOfGame() {
    for (e in models.filter { it.inside }) { e.inside = false; e.status = Status.OUT; note(Tr.t("log.turns.is_still_inside_a_taken", "e" to name(e), "model" to Names.modelNamed("Sin Eater"))) }
    checkTrenchRaid()
    sceneGameEnd()
    for (s in 0..1) for (d in deeds[s].keys) vp[s] += scenario.deedVp[d] ?: EXTRA_DEEDS.getValue(d)
    tally()
    finish(if (vp[0] > vp[1]) 0 else if (vp[1] > vp[0]) 1 else -1, Tr.t(if (scenario.valueWins) "card.turns.turn_limit_value_a_b" else "card.turns.turn_limit_vp_a_b", "v" to vp[0], "v2" to vp[1]))
}

/** The DICE on a side's Morale Check: a standing LEADER, Brave (Alba), and Philosophy, Poetry and Theology (House of Wisdom) while the Alchemist that has it is neither Down nor Out of Action. */
fun GameState.moraleDice(s: Int): Int {
    val leader = models.any { it.side == s && it.status == Status.ACTIVE && isLeader(it) }
    val philosophy = models.any { it.side == s && it.status == Status.ACTIVE && hasKit(it, "secret-philosophy") }
    // Terrifying (Black Grail p.6): -1 DICE to the opponent's Morale Checks unless its Faction Keyword is THE COURT or BLACK GRAIL
    val terrified = models.any { it.side != s && "terrifying" in it.def.abilities } && models.none { it.side == s && (it.def.faction == "Court" || it.def.faction == "Black Grail") && !it.def.keywords.contains("MERCENARY") }
    return (if (leader) 1 else 0) + (if (models.any { it.side == s && "brave" in it.def.abilities }) 1 else 0) + (if (philosophy) 1 else 0) + whipDice[s] - (if (terrified) 1 else 0) +
        // campaign discoveries (Rulebook pp.60-62)
        (if (sideHas(s, "moonshine")) 2 else 0) + (if (sideHas(s, "indulgence")) 1 else 0) + (if (models.any { it.side == s && it.status == Status.ACTIVE && it.onTable && "screaming-skull" in it.def.gear }) 2 else 0)
}

/**
 * The models of a side that are Down or Out of Action, as a Morale Check counts them. Awaited (Ecclesiastic Prisoner): taken Out of Action by its own
 * Martyrdom Device, it does not count. Regimental Kaşik (Rulebook p.73): no Janissary counts while a bearer is on the battlefield.
 */
internal fun GameState.lostForMorale(s: Int): Int {
    val kasik = models.any { it.side == s && it.onTable && it.alive && "regimental-kasik" in it.def.gear }
    return models.count { it.side == s && it.status != Status.ACTIVE && !it.freed && !isCompanion(it) && !(it.status == Status.OUT && "awaited-out" in it.usedUp) && !(kasik && it.def.id.startsWith("janissary")) }
}

/** Rally to the Flag (Great Banner of New Antioch, Rulebook p.71): with a bearer on the battlefield, even Down, the player chooses a Success or to flee. Null: no banner, roll. */
private fun GameState.rally(s: Int): Boolean? {
    val bearer = models.firstOrNull { it.side == s && it.onTable && it.alive && "great-banner-of-new-antioch" in it.def.gear } ?: return null
    val card = ChoiceCard(Names.heading("Rally to the Flag"), Tr.t("card.turns.rally", "m" to bearer.def.name), listOf(Tr.t("card.turns.rally_success"), Tr.t("card.turns.rally_flee")), 0)
    val stay = (choosers[s]?.choose(this, card) ?: 0) != 1
    note(Tr.t(if (stay) "log.turns.rally_success" else "log.turns.rally_flee", "rule" to Names.heading("Rally to the Flag"), "m" to name(bearer), "v" to ('A' + s)))
    return stay
}

private fun GameState.passMorale(s: Int) {
    shaken[s] = false
    if (!firstMoralePass) { firstMoralePass = true; deed(s, "Hold Your Ground") }
}

private fun GameState.morale(rng: Rng) {
    val needs = BooleanArray(2) { s ->
        // Not of this Earth (campaign, Rulebook p.46): it counts as 2 models for Morale
        val twice = models.filter { it.side == s && "not-of-this-earth" in it.def.abilities && !it.freed }
        val down = lostForMorale(s) + twice.count { it.status != Status.ACTIVE }
        !models.any { it.side == s && it.alive && "proud-defiance" in it.def.abilities } &&
            (shaken[s] || down * 2 >= rosterSize[s] + twice.size - models.count { it.side == s && it.freed } + minOf(9, 3 * shrines[s]))
    }
    for (s in taskOrder) {
        if (!needs[s]) continue
        val rallied = rally(s)
        if (rallied != null) {
            if (!rallied) { fledSide = s; finish(1 - s, Tr.t("card.turns.side_flees", "v" to ('A' + s))); return }
            passMorale(s)
            continue
        }
        val dice = moraleDice(s)
        whipDice[s] = 0      // Whip of God: the dice set aside are used on this check and discarded
        val mr = successDice(s, dice, rng) { (SuccessRoll.passWithSix(dice).toDouble() - SuccessRoll.passChance(dice).toDouble()) }
        val pass = SuccessRoll.classify(mr.sum) != RollResult.FAILURE
        emit("MORALE - side ${'A' + s}", null, null, listOf(successStep("MORALE", dice, mr)), if (pass) "PASSED" else "FAILED", if (pass) Tone.GOOD else Tone.BAD)
        note(Tr.t("log.turns.morale_check_for_side", "v" to ('A' + s), "v2" to (if (pass) Tr.t("log.turns.morale_pass") else Tr.t("log.turns.morale_fail"))))
        if (pass) passMorale(s)
        else if (shaken[s]) { fledSide = s; finish(1 - s, Tr.t("card.turns.side_flees", "v" to ('A' + s))); return }
        else if (choosers[s]?.soundRetreat(this, s) == true) { finish(1 - s, Tr.t("card.turns.side_sounds_the_retreat", "v" to ('A' + s))); return }
        else shaken[s] = true
    }
}
