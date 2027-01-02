package tc.engine.sim

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.WeaponDef
import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import tc.engine.sim.GameState.Mine
import tc.engine.platform.HashSet
import tc.engine.platform.Math

// GameState, part: special ACTIONs and spells (what a model may cast or use, their labels and costs, Undo Creation pieces, Rend the World, Lotus Eater, doSpecial and doCast). See docs/agent-reference.md, "sim/ file layout".

/** The `what` of two choices the player's prompt words its own way: ids, never translated (APP-64). */
const val BLACK_SERENADE_DASH = "Black Serenade (Horn of Luxuria): RISKY DASH"
const val INFERNAL_MINE = "Infernal Mine"

// ---------- Cast Spell ACTION ----------
/** Inches a spell or ability reaches, for the ones that have a range: what [castOptions] tests and the ring the table draws (APP-189). Those that need 1" or contact, or only a Line of Sight, are not here. */
private val CAST_REACH: Map<String, Int> = mapOf(
    "lotus-eater" to 12, "rend-the-world" to 12, "god-is-with-us" to 6, "speak-a-blessing" to 12, "arise-and-be-healed" to 3, "away-serpents" to 12,
    "blessed-psalm" to 6, "ilm-al-mizan" to 6, "gift-of-the-sacrament" to 6, "laying-on-of-hands" to 6, "day-of-his-wrath" to 3, "purifying-rite" to 6,
    "overwhelming-gaze" to 24, "sympathetic-exchange" to 6, "fire-and-brimstone" to 18, "river-of-woe" to 6, "corrupt-the-earth" to 8,
    "puppet-master" to 12, "price-of-greed" to 12, "tempt-fate" to 6, "light-of-samael" to 24, "raining-blood" to 18, "slavemaster" to 18,
    "necrotic-gaze" to 24, "dispassionate-gaze" to 12, "fools-reward" to 8, "coveted-position" to 12, "loudspeakers" to 8, "enforced-orthodoxy" to 8,
    "hegemons-will" to 18, "cloud-of-gas" to 6,
    "divine-judgement" to DIVINE_JUDGEMENT.range!!, "hellfire-spit" to HELLFIRE_SPIT.range!!, "burning-inferno" to 36)
/** The inches the spell or ability [id] reaches; null when it has no range of its own ([CAST_REACH]). */
fun castReach(id: String): Int? = CAST_REACH[id]
private fun reach(id: String): Int = CAST_REACH.getValue(id)

/** Spells that need a Cast Spell ACTION, with the Blood Marker costs the caster may choose from. */
internal val castCosts = mapOf(
    "light-of-samael" to listOf(2), "exquisite-pain" to listOf(1, 2, 3), "what-is-yours-is-mine" to listOf(1, 2, 3),
    "burning-inferno" to listOf(1, 2, 3), "charm-of-acedia" to listOf(1), "coveted-position" to listOf(2),
    "slavemaster" to listOf(1), "uncaring-gluttony" to listOf(2), "call-of-the-flesh" to listOf(2), "left-hand-path" to listOf(2),
    "undo-creation" to listOf(3), "dispassionate-gaze" to listOf(1), "entropys-arrow" to listOf(2), "raining-blood" to listOf(1, 2, 3), "necrotic-gaze" to listOf(0), "goetic-portal" to listOf(2), "greedy-hearts" to listOf(1), "fools-reward" to listOf(1),
)

/** Is a model at [p] in contact with a terrain piece? */
internal fun GameState.touchesTerrain(p: Pos) = (board.neighbors(p) + p).any { board.at(it).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL || t == Terrain.DIFFICULT || t == Terrain.DANGEROUS } }

/** Hide / Fade: in contact with a terrain piece at least ½" high: an obstacle, a wall, or ground that rises beside the model. */
private fun GameState.hidingSpot(m: ModelState) = (board.neighbors(m.pos) + m.pos).any { p ->
    board.at(p).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL } || board.heightAt(p) > standHeight(m.pos, m) }

/** Short description of a Cast option for menus and logs. */
fun GameState.castLabel(c: Action.Cast): String {
    val spell = Names.shown((data.rules[c.spell]?.name ?: c.spell.replace('-', ' ')).substringBefore(" ("))   // "treat" has no rule of its own
    val t = if (c.targetId >= 0) model(c.targetId) else null
    return when (c.spell) {
        "slavemaster" -> {
            val parts = c.cmd.split(':')
            when (parts[0]) {
                "sacrifice" -> Tr.t("card.specials.sacrifice", "spell" to spell, "v" to t!!.def.name)
                "move" -> Tr.t("card.specials.moves", "spell" to spell, "v" to t!!.def.name)
                "fight", "shoot" -> if (parts.size < 3) Tr.t(if (parts[0] == "fight") "card.specials.command_fight" else "card.specials.command_shoot", "spell" to spell, "model" to t!!.def.name)
                else Tr.t(if (parts[0] == "fight") "card.specials.command_fights" else "card.specials.command_shoots", "spell" to spell, "model" to t!!.def.name, "target" to model(parts[1].toInt()).def.name)
                else -> spell
            }
        }
        CLAIM_RELIC -> Tr.t("scene.claim", "n" to (markerOf(c)?.number ?: 0))
        in TRAIN_ACTIONS -> trainLabel(c)
        in SAMPLE_ACTIONS -> sampleLabel(c)
        in CHARGE_ACTIONS -> chargeLabel(c)
        EXPLODE_CLOUD -> cloudAttackLabel(markerOf(c), data.weapon(c.cmd.substringAfter(':')))
        DESTROY_CACHE -> Tr.t("scene.destroy", "n" to (markerOf(c)?.number ?: 0), "weapon" to data.weapon(c.cmd.substringAfter(':')).let { Names.show(NameKind.WEAPON, it.id, it.name) })
        "uncaring-gluttony" -> Tr.t("card.specials.loses", "spell" to spell, "v" to t!!.def.name, "v2" to data.rule(c.cmd).name)
        "burning-inferno" -> spell + (infernoPoint(c)?.let { " " + Tr.t("card.specials.at", "itX" to it.x, "itY" to it.y) } ?: if (t != null) " " + Tr.t("card.specials.on", "v" to t.def.name) else "")
        "left-hand-path" -> if (c.cmd.isEmpty()) Tr.t("card.specials.spell_move", "spell" to spell, "v" to "") else Tr.t("card.specials.to", "spell" to spell, "cmd" to c.cmd)
        "raining-blood" -> Tr.t("card.specials.blood_marker_on_each_of", "spell" to spell, "cost" to c.cost)
        "necrotic-gaze" -> Tr.t("card.specials.text", "v" to t!!.def.name, "rule" to Names.rule("Necrotic Gaze"))
        "goetic-portal" -> if (c.cmd.isEmpty()) Tr.t("card.specials.spell_move", "spell" to Names.rule("Goetic Portal"), "v" to (if (t != null) Tr.t("card.specials.taking", "v" to t.def.name) else "")) else Tr.t("card.specials.to_2", "v" to (c.cmd.substringBefore(':')), "v2" to (if (t != null) Tr.t("card.specials.taking", "v" to t.def.name) else ""), "rule" to Names.rule("Goetic Portal"))
        "torture" -> Tr.t("card.specials.torture_action", "v" to t!!.def.name)
        "tempt-fate" -> Tr.t("card.specials.tempt_fate_action_astr_galoi", "v" to t!!.def.name)
        "wrack" -> Tr.t("card.specials.wrack_with_pain_action", "rule" to Names.rule("Altar of Torment"))
        "submit" -> Tr.t("card.specials.submit_action_placed_on_the", "rule" to Names.rule("Altar of Torment"))
        "hold-your-fire" -> Tr.t("card.specials.must_activate_next", "v" to t!!.def.name, "rule" to Names.rule("Hold Your Fire!"))
        "god-is-with-us" -> Tr.t("card.specials.god_is_with_us_blessing", "v" to (if (t!!.id == active?.id) Tr.t("card.specials.self") else t.def.name))
        "treat" -> Tr.t("card.specials.treat_action", "v" to (if (c.cmd == "stand") Tr.t("card.specials.stand_up") else Tr.t("card.specials.remove_a_blood_marker_from")), "v2" to (if (t!!.id == active?.id) Tr.t("card.specials.self") else t.def.name))
        "arise-and-be-healed" -> Tr.t("card.specials.arise_and_be_healed", "v" to (if (t!!.id == active?.id) Tr.t("card.specials.self") else t.def.name))
        "away-serpents" -> Tr.t("card.specials.away_serpents_must_crawl", "v" to t!!.def.name)
        "blessed-psalm" -> Tr.t("card.specials.blessed_psalm_a_blessing_marker", "v" to t!!.def.name)
        "speak-a-blessing" -> Tr.t("card.specials.speak_a_blessing", "v" to t!!.def.name)
        "infanticide" -> Tr.t("card.specials.infanticide_action_is_taken_out", "v" to t!!.def.name, "rule" to Names.rule("Brand of Moloch"))
        "mocking-reflection" -> Tr.t("card.specials.mocking_reflection_action_borrow_s", "v" to t!!.def.name)
        "greedy-hearts" -> Tr.t("card.specials.take_the_markers_of_models", "spell" to spell)
        "fools-reward" -> Tr.t("card.specials.a_flamethrower_blast_at", "spell" to spell, "v" to t!!.def.name)
        "lotus-eater" -> Tr.t("card.specials.lotus_eater_must_charge_toward", "v" to t!!.def.name, "rule" to Names.rule("Flower of Lytos"))
        "unsummon" -> Tr.t("card.specials.unsummon_take_this_model_out", "rule" to Names.rule("Iscariot's Rope"))
        "ammunition-sacrament" -> Tr.t("card.specials.text_2", "v" to t!!.def.name, "v2" to SACRAMENTS[c.cmd], "rule" to Names.rule("Ammunition Sacrament ACTION"))
        "divine-judgement" -> Tr.t("card.specials.an_fire_attack_at_no", "v" to t!!.def.name, "rule" to Names.rule("Divine Judgement ACTION"))
        "hellfire-spit" -> Tr.t("card.specials.action_a_flamethrower_blast_at", "v" to t!!.def.name, "rule" to Names.rule("Hellfire Spit"))
        "undo-creation" -> Tr.t("card.specials.set_the_terrain_piece_at", "spell" to spell, "cmd" to c.cmd)
        "dispassionate-gaze" -> Tr.t("card.specials.blood_marker_s_next_to", "spell" to spell, "v" to (if (t!!.activated) 2 else 1), "v2" to t.def.name)
        "entropys-arrow" -> Tr.t("card.specials.end_this_activation_activate_again", "spell" to spell)
        "set-mine" -> "Set Mine ACTION"
        "devour-the-guilty" -> Tr.t("card.specials.devour_the_guilty", "v" to t!!.def.name, "v2" to (if (t.side == active?.side) " " + Tr.t("card.specials.friend") else " " + Tr.t("card.specials.risky")))
        "purge" -> Tr.t("card.specials.release", "v" to ((active?.devoured)?.def?.name ?: Tr.t("card.specials.the_devoured_model")), "rule" to Names.rule("Purge ACTION"))
        "elemental-change" -> Tr.t("card.specials.elemental_change", "cmd" to c.cmd)
        "ilm-al-mizan" -> Tr.t("card.specials.ilm_al_mizan_heal", "v" to t!!.def.name)
        "day-of-his-wrath" -> Tr.t("card.specials.text", "v" to t!!.def.name, "rule" to Names.rule("Day of His Wrath ACTION"))
        "purifying-rite" -> Tr.t("card.specials.purifying_rite_action_a_blessing", "v" to t!!.def.name)
        "loudspeakers" -> Tr.t("card.specials.friends_within_surge_toward_the", "rule" to Names.rule("Loudspeakers ACTION"))
        "gift-of-the-sacrament" -> Tr.t("card.specials.text", "v" to (if (t!!.id == active?.id) Tr.t("card.specials.self") else t.def.name), "rule" to Names.rule("Gift of the Sacrament ACTION"))
        "laying-on-of-hands" -> Tr.t("card.specials.text", "v" to (if (t!!.id == active?.id) Tr.t("card.specials.self") else t.def.name), "rule" to Names.rule("Laying on of Hands ACTION"))
        "enforced-orthodoxy" -> Tr.t("card.specials.down_friends_within_stand_up", "rule" to Names.rule("Enforced Orthodoxy ACTION"))
        "detonate" -> Tr.t("card.specials.detonate_action", "rule" to Names.rule("Martyrdom Device"))
        "overwhelming-gaze", "ruinous-gospel", "sympathetic-exchange", "fire-and-brimstone", "river-of-woe", "corrupt-the-earth" -> Tr.t("card.specials.text", "v" to t!!.def.name, "rule" to Names.rule(data.rule(PATRON_ACTIONS.getValue(c.spell)).name)) + (if (c.cmd.isEmpty()) "" else " (" + data.weapon(c.cmd).name + ")")
        "divine-protection" -> Names.rule("Warrior's Prayer")
        "hide", "fade" -> Tr.t("card.specials.action_enemies_cannot_target_this", "v" to (if (c.spell == "hide") Tr.t("card.specials.hide") else Tr.t("card.specials.fade")))
        "price-of-greed" -> Tr.t("card.specials.text", "v" to t!!.def.name, "rule" to Names.rule("Price of Greed ACTION"))
        "puppet-master" -> Tr.t("card.specials.move", "v" to t!!.def.name, "rule" to Names.rule("Puppet Master ACTION"))
        "burst" -> Tr.t("card.specials.burst_action_bolgias_gut")
        "detonate-infernal" -> Tr.t("card.specials.detonate_action", "rule" to Names.rule("Infernal Mine"))
        // APP-270: the bare word is the human seat's order, its target picked afterwards; one with a target is the AI's
        "hegemons-will" -> if (':' !in c.cmd) Tr.t("card.specials.order_${c.cmd}", "spell" to spell)   // short: the row's head names the Bereaved
        else c.cmd.split(':').let { p -> Tr.t("card.specials.command_action", "v" to t!!.def.name, "model" to Names.modelNamed("Bereaved")) + " " + when (p[0]) {
            "charge" -> Tr.t("card.specials.charges", "v" to model(p[1].toInt()).def.name)
            "fight" -> Tr.t("card.specials.fights", "v" to model(p[1].toInt()).def.name); else -> Tr.t("card.specials.shoots", "v" to model(p[1].toInt()).def.name, "v2" to data.weapon(p[2]).name) } }
        "trigger-mine" -> Tr.t("card.specials.trigger_action_detonate", "rule" to Names.rule("Sarcophagus Mine"))
        "voice-of-god" -> Tr.t("card.specials.action_is_activated_next", "v" to t!!.def.name, "rule" to Names.rule("Voice of God"))
        HORN_OF_JOSHUA -> Tr.t("card.glory.horn_cast", "rule" to Names.heading("Blow Thy Horn ACTION"), "cmd" to c.cmd)
        WRIT -> Tr.t(if (t!!.alive) "card.glory.writ_cast" else "card.glory.writ_cast_marker", "rule" to Names.heading("Words of Absolution ACTION"), "t" to t.def.name)
        "drag" -> Tr.t("card.specials.drag", "rule" to Names.rule("Mercy Companion"), "v" to t!!.def.name)
        "othismos" -> Tr.t("card.specials.othismos_action_push", "v" to t!!.def.name)
        "reposition" -> Tr.t("card.specials.reposition")
        "combat-deployment" -> Tr.t("card.specials.combat_deployment_action", "rule" to Names.rule("Anqa Guard"))
        "detonate-charges" -> Tr.t("card.specials.detonate_the_hidden", "rule" to Names.rule("Explosive Charges")) + (hiddenCharges.getOrNull(c.cmd.toInt())?.cells?.minWithOrNull(compareBy({ it.y }, { it.x }))?.let { " " + Tr.t("card.specials.at", "itX" to it.x, "itY" to it.y) } ?: "")
        FAITHFUL_SWITCH -> Tr.t("card.specials.switch_to", "v" to (if (jointTeam != null) Tr.t("card.specials.fireteam") else Names.rule("Faithful Followers")), "v2" to t!!.def.name)
        "cloud-of-gas" -> Tr.t("card.specials.shoot_cloud_of_gas_every", "weapon" to Names.weaponNamed("Gas Censer"))
        SUCKED_DRY -> Tr.t("card.glory.sucked_dry", "rule" to Names.heading("Sucked Dry"), "t" to t!!.def.name)
        "grind-to-dust" -> Tr.t("card.specials.grind_to_dust_action", "v" to t!!.def.name)
        "school-of-medicine" -> Tr.t("card.specials.school_of_action", "v" to (if (c.cmd == "stand") Tr.t("card.specials.stand_up") else if (t!!.infection > 0) Tr.t("card.specials.remove_infection_marker_from") else Tr.t("card.specials.remove_blood_markers_from")), "v2" to (if (t!!.id == active?.id) Tr.t("card.specials.self") else t.def.name), "rule" to Names.rule("Medicine"))
        else -> spell + (if (t != null) " " + Tr.t("card.specials.on", "v" to t.def.name) else "")
    }
}

internal val SACRAMENTS = mapOf("guided" to Tr.t("card.specials.bullet_of_the_guided_path"), "wrath" to Tr.t("card.specials.cartridge_of_his_wrath_blast"), "echo" to Tr.t("card.specials.echo_of_his_word_injury"))
/** The ACTIONS of Patron Skills aimed at a model, and the Skill that has each (campaign, Rulebook pp.45-48). */
internal val PATRON_ACTIONS = mapOf("overwhelming-gaze" to "eye-of-beelzebub", "ruinous-gospel" to "silvered-tongue", "sympathetic-exchange" to "blood-sacrifice", "fire-and-brimstone" to "hellfire", "river-of-woe" to "lash-of-acheron", "corrupt-the-earth" to "deceit-of-beelzebub")
private val SPECIALS = PATRON_ACTIONS.keys + TRAIN_ACTIONS + SAMPLE_ACTIONS + CHARGE_ACTIONS + setOf(CLAIM_RELIC, HORN_OF_JOSHUA, WRIT, SUCKED_DRY, "divine-protection", "voice-of-god", "drag", "othismos", "reposition", "combat-deployment", "detonate-charges", "hegemons-will", "burst", "detonate-infernal", "puppet-master", "hide", "fade", "price-of-greed", "trigger-mine", "cloud-of-gas", "grind-to-dust", "ammunition-sacrament", "divine-judgement", "gift-of-the-sacrament", "day-of-his-wrath", "purifying-rite", "loudspeakers", "laying-on-of-hands", "enforced-orthodoxy", "detonate", "devour-the-guilty", "purge", "battering-ram", "wind-amulet", "ilm-al-mizan", "school-of-medicine", "elemental-change", "torture", "break-vessel", "tempt-fate", "wrack", "submit", "aim", "god-is-with-us", "hold-your-fire", "treat", "set-mine", "fortify", "arise-and-be-healed", "away-serpents", "blessed-psalm", "speak-a-blessing", "infanticide", "mocking-reflection", "rend-the-world", "lotus-eater", "unsummon", "hellfire-spit")

/** The terrain piece (up to 8" x 8") the model is in contact with, if any. */
internal fun GameState.terrainPiece(p: Pos): Set<Pos>? {
    fun solid(q: Pos) = board.at(q).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL }
    val start = (board.neighbors(p) + p).firstOrNull { solid(it) } ?: return null
    val kind = board.at(start)
    val seen = HashSet<Pos>(); val todo = ArrayDeque<Pos>(); todo += start; seen += start
    while (todo.isNotEmpty()) { val c = todo.removeFirst(); for (n in board.neighbors(c)) if (n !in seen && board.at(n) == kind) { seen += n; todo += n } }
    val w = seen.maxOf { it.x } - seen.minOf { it.x } + 1; val h = seen.maxOf { it.y } - seen.minOf { it.y } + 1
    return if (w <= 8 && h <= 8) seen else null
}

/**
 * The terrain pieces Undo Creation can set ablaze: every feature of the table (smoke excepted) and every loose cluster of solid cells that
 * measures up to 8" by 8".
 */
internal fun GameState.undoPieces(): List<Set<Pos>> {
    fun fits(c: Set<Pos>) = c.isNotEmpty() && c.maxOf { it.x } - c.minOf { it.x } + 1 <= 8 && c.maxOf { it.y } - c.minOf { it.y } + 1 <= 8
    val out = ArrayList<Set<Pos>>()
    val inFeature = HashSet<Pos>()
    for (f in board.features) if (f.kind != FeatureKind.SMOKE) { inFeature += f.cells; if (fits(f.cells)) out += f.cells }
    val seen = HashSet<Pos>()
    for (y in 0 until board.height) for (x in 0 until board.width) {
        val p = Pos(x, y)
        if (p in seen || p in inFeature) continue
        val kind = board.at(p)
        if (kind != Terrain.COVER && kind != Terrain.BLOCKER && kind != Terrain.WALL) continue
        val cluster = HashSet<Pos>(); val todo = ArrayDeque<Pos>(); todo += p; cluster += p
        while (todo.isNotEmpty()) { val q = todo.removeFirst(); for (n in board.neighbors(q)) if (n !in cluster && n !in inFeature && board.at(n) == kind) { cluster += n; todo += n } }
        seen += cluster
        if (fits(cluster)) out += cluster
    }
    return out
}

/** One cell for each piece Undo Creation can target from here: within 12" of the caster and in its Line of Sight, not yet ablaze (the nearest such cell). */
private fun GameState.undoTargets(m: ModelState): List<Pos> =
    undoPieces().filter { pc -> !pc.all { board.ablaze(it) } }.mapNotNull { pc ->
        pc.filter { toCell(m, it) <= 12 + Geometry.EPS && seesPoint(m, it) }.minWithOrNull(compareBy({ toCell(m, it) }, { it.y }, { it.x }))
    }.sortedWith(compareBy({ toCell(m, it) }, { it.y }, { it.x })).take(8)

/** The Rend the World ACTION is open to `m` now (Spear of Apollyon, Wrath p.38): instead of a Fight ACTION, with Sin Markers on the warband to remove. */
fun GameState.canRend(m: ModelState): Boolean =
    !act.fought && !fightBegun(m) && m.status == Status.ACTIVE && data.weaponsOf(m.def).any { it.id == "spear-of-apollyon" } && friendlySin(m) > 0

/**
 * Why the active model `m` cannot take Rend the World at the point `at` (null when it can). Court p.38: "a straight line 1mm wide and up to 12" long
 * from the model ... to a point on the battlefield, on a terrain piece or a model's base that is also in its Line of Sight". A point is a cell centre;
 * a model standing there is seen as a model. SIM-10.
 */
fun GameState.rendReason(m: ModelState, at: Pos): String? {
    if (m.id != active?.id || !canRend(m)) return Tr.t("card.specials.rend_the_world_cannot_be")
    if (!board.inBounds(at)) return Tr.t("card.specials.off_the_table")
    if (at == m.pos) return Tr.t("card.specials.the_model_s_own_position")
    val there = baseAt(Pt.centreOf(at)) { it.alive && it.id != m.id }
    if (there != null) {
        if (!within(m, there, reach("rend-the-world"))) return Tr.t("card.specials.out_of_range_more_than")
        if (!sees(m, there)) return Tr.t("card.specials.no_line_of_sight")
        return null
    }
    if (toPoint(m, at) > reach("rend-the-world") + Geometry.EPS) return Tr.t("card.specials.out_of_range_more_than")
    if (!seesPoint(m, at)) return Tr.t("card.specials.no_line_of_sight")
    return null
}

/** Whether Rend the World with `n` Sin Markers at `at` is legal now ([rendReason]; 1 to the Sin on the warband, the models touched and 6). */
fun GameState.canRendAt(m: ModelState, at: Pos, n: Int): Boolean =
    rendReason(m, at) == null && n in 1..minOf(friendlySin(m), lineTouches(m, at).size, 6)

/** The Rend the World ACTION at `at` with `n` Sin Markers, as [legalActions] lists it when an enemy stands there. */
fun GameState.rendAction(m: ModelState, at: Pos, n: Int): Action.Cast {
    val e = baseAt(Pt.centreOf(at)) { it.alive && it.side != m.side }
    return Action.Cast("rend-the-world", e?.id ?: -1, 0, "${at.text}:$n")
}

/** The cmd of the probe casts [infernoPointCosts] reads from [legalActions]; never applied. */
internal const val INFERNO_PROBE = "probe"

/**
 * RULES-15: the Sin Markers `m` may pay for Burning Inferno now (Court p.11: 1 to 3; p.31 for a Hell Knight Pledged to Moloch): the spell known and not
 * cast yet this Activation, a Ranged Attack it can make, and the cost payable (after Infanticide it is free, paid at its maximum). Empty when it cannot.
 */
fun GameState.infernoCosts(m: ModelState): List<Int> {
    val knows = "burning-inferno" in m.def.abilities || "burning-inferno" in act.borrowed || "craven-vassalage-moloch" in m.def.abilities
    if (!knows || m.def.ranged == null || !spellAvailable(m, "burning-inferno")) return emptyList()
    val costs = castCosts.getValue("burning-inferno")
    return if (act.freeSpell) listOf(costs.max()) else costs.filter { it <= spellBlood(m.side, m) }
}

/**
 * RULES-15: the costs the active model `m` may pay to cast Burning Inferno at a point now: [infernoCosts], when [legalActions] would let it take a Cast
 * Spell ACTION at all (an ended Activation, a forced move or Charge, Slothful's cap and every other rule that limits the ACTIONS apply). No enemy needs
 * to be in sight. Asked through a probe cast that castOptions adds while [GameState.infernoProbe] is set.
 */
fun GameState.infernoPointCosts(m: ModelState): List<Int> {
    if (m.id != active?.id || infernoCosts(m).isEmpty()) return emptyList()
    infernoProbe = true
    try {
        return legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "burning-inferno" && it.cmd == INFERNO_PROBE }.map { it.cost }.distinct().sorted()
    } finally { infernoProbe = false }
}

/**
 * RULES-15: why Burning Inferno cannot be aimed at the point `at` (null when it can). Court p.11: "a Ranged Attack with a Range of 36""; BLAST X"
 * (Rulebook p.24): "The target can either be an enemy model or a visible point on the battlefield or on a terrain piece", within Line of Sight and
 * range. A point is a cell centre; a model standing there is targeted as that model, as for a point shot.
 */
fun GameState.infernoReason(m: ModelState, at: Pos): String? {
    val range = data.weapon(INFERNO_ATTACK).range ?: 36
    return when {
        !board.inBounds(at) -> Tr.t("prompt.off_the_table")
        board.at(at) == Terrain.WALL -> Tr.t("prompt.a_wall")
        baseAt(Pt.centreOf(at)) != null -> Tr.t("prompt.a_model_stands_there_target")
        toPoint(m, at) > range + Geometry.EPS -> Tr.t("prompt.out_of_range", "range" to range)
        !seesPoint(m, at) -> Tr.t("prompt.no_line_of_sight")
        else -> null
    }
}

/** RULES-15: whether the active model `m` may cast Burning Inferno at the point `at` for `cost` Sin Markers now ([infernoReason], [infernoPointCosts]). */
fun GameState.canInfernoAt(m: ModelState, at: Pos, cost: Int): Boolean =
    infernoReason(m, at) == null && cost in infernoPointCosts(m)

/** RULES-15: Burning Inferno cast at the point `at` for `cost` Sin Markers (no model target; the cmd holds the point). */
fun infernoAction(at: Pos, cost: Int) = Action.Cast("burning-inferno", -1, cost, "${at.text}")

/** The cell a Cast's `cmd` starts with ([Pos.text], up to a ":"). */
internal fun Action.Cast.cmdCell(): Pos = Pos.read(cmd.substringBefore(':')) ?: error("no cell in $cmd")

/** The point a Burning Inferno cast at a point aims at, or null for a cast at a model. */
fun infernoPoint(a: Action.Cast): Pos? = if (a.spell != "burning-inferno" || a.targetId >= 0) null
    else Pos.read(a.cmd)

/** Sin Markers on the friendly models (Rend the World takes them from any of them). */
fun GameState.friendlySin(m: ModelState) = models.filter { it.side == m.side && it.onTable && it.alive }.sumOf { it.sin }

/** Rend the World: the models touched by a straight line 1mm wide from `m` to `end` (the attacker always is), measured from base edge to line. */
internal fun GameState.lineTouches(m: ModelState, end: Pos): List<ModelState> {
    val ax = m.pos.x.toDouble(); val ay = m.pos.y.toDouble(); val dx = end.x - ax; val dy = end.y - ay
    val len2 = dx * dx + dy * dy
    val out = arrayListOf(m)
    for (o in models) {
        if (o.id == m.id || !o.onTable || !o.alive) continue
        val u = if (len2 == 0.0) 0.0 else (((o.pos.x - ax) * dx + (o.pos.y - ay) * dy) / len2).coerceIn(0.0, 1.0)
        val d = Math.hypot(o.pos.x - (ax + u * dx), o.pos.y - (ay + u * dy))
        if (d <= o.def.baseMm / 2.0 / 25.4 + 0.02) out += o
    }
    return out
}

private fun GameState.specialOptions(m: ModelState): List<Action.Cast> {
    val out = ArrayList<Action.Cast>()
    val ab = m.def.abilities + act.borrowed      // Mocking Reflection lends an enemy's ABILITIES for the ACTION that follows
    fun add(id: String, t: Int = -1, cmd: String = "") { if (id !in m.spellsCast) out += Action.Cast(id, t, 0, cmd) }
    // Brand of Moloch (Envy): Infanticide takes a friendly Wretched within 1" Out of Action to make the next Goetic Spell free.
    if (!act.freeSpell && data.gearOf(m.def).any { it.id == "brand-of-moloch" } && m.status == Status.ACTIVE)
        for (w in alliesOf(m).filter { it.onTable && it.alive && it.def.id.startsWith("wretched") && near(it, m) }) out += Action.Cast("infanticide", w.id, 0)
    // Pyrite Mirror Pavise (Envy): Mocking Reflection borrows the ACTIONS of an enemy Warband Entry within 1".
    if (act.borrowed.isEmpty() && data.gearOf(m.def).any { it.id == "pyrite-mirror-pavise" } && m.status == Status.ACTIVE)
        for (e in enemiesOf(m).filter { it.onTable && near(it, m) && mockable(it).isNotEmpty() }) add("mocking-reflection", e.id)
    // Flower of Lytos (Sloth, p.41): Lotus Eater, a Charge ACTION in which the target makes the charge move toward the eater.
    if (!act.movedOrCharged && !act.heavyShot && !act.shotNonAssault && enemiesOf(m).none { near(it, m) } && "flower-of-lytos" !in m.usedUp && m.status == Status.ACTIVE &&
        data.gearOf(m.def).any { it.id == "flower-of-lytos" })
        for (e in enemiesOf(m).filter { within(m, it, reach("lotus-eater")) && sees(m, it) && !envyBlocks(m, it) }) out += Action.Cast("lotus-eater", e.id, 0)
    // Hellfire Spit ACTION (Wrath, p.36): an ability, not a weapon. A Pit Locust with 2 or more Sin Markers next to it makes a Ranged Attack at 4" (ASSAULT, FIRE, FLAMETHROWER).
    // Ammunition Sacrament (Mendelist Ammo Monk): a friend within 1" in sight, one of three Sacraments
    if ("ammunition-sacrament" in m.def.abilities) alliesOf(m).filter { it.onTable && near(it, m) && sees(m, it) }.forEach { f -> for (k in listOf("guided", "wrath", "echo")) out += Action.Cast("ammunition-sacrament", f.id, 0, k) }
    // Divine Judgement (Witchburner): no Line of Sight needed; not while engaged, as for any Ranged Attack without ASSAULT
    if ("divine-judgement" in m.def.abilities && m.status == Status.ACTIVE && !act.shot && enemiesOf(m).none { near(it, m) })
        for (e in enemiesOf(m).filter { it.onTable && it.id != m.avoidId && within(m, it, reach("divine-judgement")) }) out += Action.Cast("divine-judgement", e.id, 0)
    if ("hellfire-spit" in m.def.abilities && m.sin >= 2 && m.status == Status.ACTIVE && !act.shot && enemiesOf(m).none { near(it, m) })
        for (e in enemiesOf(m).filter { it.id != m.avoidId && within(m, it, reach("hellfire-spit")) && sees(m, it) }) out += Action.Cast("hellfire-spit", e.id, 0)
    // Iscariot's Rope (Sloth, p.41): Unsummon, between ACTIONS.
    if (m.status != Status.OUT && "iscariots-rope" !in m.usedUp && data.gearOf(m.def).any { it.id == "iscariots-rope" }) out += Action.Cast("unsummon", -1, 0)
    // Spear of Apollyon (Wrath, p.38): Rend the World ACTION instead of a Fight ACTION, at an enemy in Line of Sight within 12" (listed for the AI and the
    // action list; any other point is checked by canRendAt, SIM-10).
    if (canRend(m)) {
        val sin = friendlySin(m)
        for (e in enemiesOf(m).filter { within(m, it, reach("rend-the-world")) && sees(m, it) })
            for (n in 1..minOf(sin, lineTouches(m, e.pos).size, 6)) out += Action.Cast("rend-the-world", e.id, 0, "${e.pos.text}:$n")
    }
    for (i in claimable(m)) add(CLAIM_RELIC, cmd = i.toString())
    out += cacheAttacks(m)
    out += trainActions(m)
    out += sampleActions(m)
    out += chargeActions(m)
    if ("aim" in ab && !act.aimed) add("aim")
    if ("god-is-with-us" in ab) (alliesOf(m) + m).filter { it.status != Status.OUT && within(it, m, reach("god-is-with-us")) && it.blessing < 6 }.forEach { add("god-is-with-us", it.id) }
    if (data.gearOf(m.def).any { it.id == "book-of-battle-prayers" }) alliesOf(m).filter { it.onTable && within(it, m, reach("speak-a-blessing")) && it.blessing < 6 }.forEach { add("speak-a-blessing", it.id) }
    if ("arise-and-be-healed" in ab) (alliesOf(m) + m).filter { it.onTable && within(it, m, reach("arise-and-be-healed")) && (canLoseMarkers(it, MarkerKinds.MIX) || (it.status == Status.DOWN && it.id != m.id)) }.forEach { add("arise-and-be-healed", it.id) }
    if ("away-serpents" in ab) enemiesOf(m).filter { it.onTable && it.status == Status.ACTIVE && within(it, m, reach("away-serpents")) }.forEach { add("away-serpents", it.id) }
    if ("blessed-psalm" in ab && m.blessing > 0) alliesOf(m).filter { it.onTable && within(it, m, reach("blessed-psalm")) && it.blessing < 6 }.forEach { add("blessed-psalm", it.id) }
    if ("hold-your-fire" in ab) enemiesOf(m).filter { !it.activated && sees(m, it) }.forEach { add("hold-your-fire", it.id) }
    if (data.gearOf(m.def).any { "MEDI-KIT" in it.tags }) for (f in (alliesOf(m) + m).filter { near(it, m) }) {
        if (f.blood > 0) add("treat", f.id, "blood")
        if (f.status == Status.DOWN && f.id != m.id && !onKnees(f)) add("treat", f.id, "stand")
    }
    for (f in draggable(m)) add("drag", f.id)   // Mercy Companion
    if ("set-mine" in ab) terrainPiece(m.pos)?.let { piece -> if (mines.none { it.cells == piece }) add("set-mine") }
    if ("fortify" in ab && !m.fortified) add("fortify")
    if ("living-battering-ram" in ab && act.charged && ramTargets(m).isNotEmpty()) add("battering-ram")
    if (data.gearOf(m.def).any { "WIND AMULET" in it.tags } && "wind-amulet" !in m.usedUp && !act.movedOrCharged && !act.dashed && !act.shot && !act.fought) add("wind-amulet")
    // 'Ilm al-Mizan (Al-inbiq Kit, Sultanate p.8): not within 1" of an enemy; a friendly ARTIFICIAL model within 6" in Line of Sight may stand up and lose up to D3 Blood and/or Infection Markers.
    if (data.gearOf(m.def).any { "AL-INBIQ" in it.tags } && enemiesOf(m).none { it.onTable && near(it, m) })
        for (f in alliesOf(m).filter { "ARTIFICIAL" in it.def.keywords && it.onTable && (canLoseMarkers(it, MarkerKinds.MIX) || it.status == Status.DOWN) && within(it, m, reach("ilm-al-mizan")) && sees(m, it) }) add("ilm-al-mizan", f.id)
    // School of Medicine (Secrets of the House of Wisdom, Sultanate p.22): a Success Roll with +1 DICE; 2 Blood Markers or 1 Infection Marker off, or a Down friend stands up, within 1".
    if (hasKit(m, "secret-medicine")) for (f in (alliesOf(m) + m).filter { it.onTable && near(it, m) }) {
        if (canLoseMarkers(f, MarkerKinds.ONE_KIND)) add("school-of-medicine", f.id, "blood")
        if (f.status == Status.DOWN && f.id != m.id && !onKnees(f)) add("school-of-medicine", f.id, "stand")
    }
    // SIM-2, Trench Pilgrims: Laying on of Hands (War Prophet), Enforced Orthodoxy (Castigator), Detonate (Martyrdom Device)
    // Gift of the Sacrament (Lazarist Prophet, Procession p.20): as Laying on of Hands, but 1 BLOOD or 1 INFECTION MARKER (3 of one kind on a Critical Success)
    if ("gift-of-the-sacrament" in ab) (alliesOf(m) + m).filter { it.onTable && canLoseMarkers(it, MarkerKinds.ONE_KIND) && within(it, m, reach("gift-of-the-sacrament")) }.forEach { add("gift-of-the-sacrament", it.id) }
    if ("laying-on-of-hands" in ab && "day-of-his-wrath" !in ab) (alliesOf(m) + m).filter { it.onTable && it.blood > 0 && within(it, m, reach("laying-on-of-hands")) }.forEach { add("laying-on-of-hands", it.id) }
    if ("enforced-orthodoxy" in ab && orthodoxyTargets(m).isNotEmpty()) add("enforced-orthodoxy")
    if ("loudspeakers" in ab && loudspeakerTargets(m).isNotEmpty()) add("loudspeakers")
    // SIM-4, Cavalcade of the Tenth Plague: Day of His Wrath (War Prophet), Purifying Rite (Hyssop Weave)
    if ("day-of-his-wrath" in ab) enemiesOf(m).filter { it.onTable && within(m, it, reach("day-of-his-wrath")) }.forEach { add("day-of-his-wrath", it.id) }
    if (hasKit(m, "hyssop-weave") && m.blessing > 0) alliesOf(m).filter { it.onTable && "PILGRIM" in it.def.keywords && within(m, it, reach("purifying-rite")) && sees(m, it) }.forEach { add("purifying-rite", it.id) }
    if (data.gearOf(m.def).any { it.id == "martyrdom-device" } && "martyrdom-device" !in m.usedUp && m.onTable) add("detonate")
    // SIM-15, Heretic Legions and Naval Raiders: Hide (Death Commando), Fade (Abyssal Commando), Price of Greed (Knights of Avarice Heretic Priest), Trigger (Sarcophagus Mine)
    // the ACTIONS of the Fallen's Patrons (campaign, Rulebook pp.45-48)
    if ("eye-of-beelzebub" in ab) enemiesOf(m).filter { it.onTable && within(m, it, reach("overwhelming-gaze")) && (inCover(m, it) || it.fortified) && gazeCells(m, it).isNotEmpty() }.forEach { add("overwhelming-gaze", it.id) }
    if ("silvered-tongue" in ab) enemiesOf(m).filter { it.onTable && near(it, m) }.forEach { e -> meleeWeapons(e).distinctBy { it.id }.forEach { w -> add("ruinous-gospel", e.id, w.id) } }
    if ("blood-sacrifice" in ab && m.blood > 0) models.filter { it !== m && it.onTable && it.alive && it.blood < 6 && within(m, it, reach("sympathetic-exchange")) && sees(m, it) && it.def.keywords.none { k -> k == "ARTIFICIAL" || k == "BLACK GRAIL" || k == "DEMONIC" } }.forEach { add("sympathetic-exchange", it.id) }
    if ("hellfire" in ab) alliesOf(m).filter { it.onTable && within(m, it, reach("fire-and-brimstone")) && sees(m, it) && burned(m, it).isNotEmpty() }.forEach { add("fire-and-brimstone", it.id) }
    if ("lash-of-acheron" in ab) enemiesOf(m).filter { it.onTable && within(m, it, reach("river-of-woe")) && sees(m, it) }.forEach { add("river-of-woe", it.id) }
    if ("deceit-of-beelzebub" in ab) enemiesOf(m).filter { it.onTable && within(m, it, reach("corrupt-the-earth")) && swapFits(m, it) }.forEach { add("corrupt-the-earth", it.id) }
    // Warrior's Prayer (campaign, Rulebook p.50)
    if ("warriors-prayer" in ab && (m.fearTurn != turn || m.blood > 0)) add("divine-protection")
    if ("hide" in ab && !m.hidden && hidingSpot(m)) add("hide")
    if ("fade" in ab && !m.hidden && (hidingSpot(m) || (board.neighbors(m.pos) + m.pos).any { water(it) })) add("fade")
    if ("bolgias-gut" in ab && m.status == Status.ACTIVE) add("burst")
    // SIM-12: Voice of God (Observer), Othismos (Iron Wall Kalkan), Combat Deployment (Anqa Guard), hidden Explosive Charges
    if ("voice-of-god" in ab) models.filter { it !== m && it.alive && it.onTable && !it.activated && it !== pairWaiting }.forEach { add("voice-of-god", it.id) }
    othismosTarget(m)?.let { add("othismos", it.id) }
    // RULES-37: the Horn of Joshua (Rulebook p.70), once it has not yet blown; the Writ of Absolution (p.75)
    if (hasKit(m, HORN_OF_JOSHUA) && HORN_OF_JOSHUA !in m.usedUp && m.status == Status.ACTIVE) hornPieces(m).keys.forEach { add(HORN_OF_JOSHUA, cmd = it.text) }
    if (hasKit(m, WRIT) && m.status == Status.ACTIVE) absolvable(m).forEach { add(WRIT, it.id) }
    for ((i, b) in batteries.withIndex()) if (canReposition(m, b)) add("reposition", -1, i.toString())   // SIM-25
    if (hasKit(m, "anqa-guard") && "anqa-guard" !in m.usedUp && guardSpots(m).isNotEmpty()) add("combat-deployment")
    if (act.taken == 0 && !act.movedOrCharged && !act.dashed) for ((i, c) in hiddenCharges.withIndex()) if (c.side == m.side) add("detonate-charges", -1, i.toString())
    if (!act.shot && infernalMarks.any { it.owner == m.id }) add("detonate-infernal")
    out += commands(m)
    if ("puppet-master" in ab) (alliesOf(m) + enemiesOf(m)).filter { it !== m && it.alive && it.onTable && it.status != Status.DOWN && within(m, it, reach("puppet-master")) && sees(m, it) }.forEach { add("puppet-master", it.id) }
    if ("price-of-greed" in ab) enemiesOf(m).filter { it.onTable && within(m, it, reach("price-of-greed")) && sees(m, it) }.forEach { add("price-of-greed", it.id) }
    if (hasKit(m, "sarcophagus-mine") && "sarcophagus-mine" !in m.usedUp && m.onTable) add("trigger-mine")
    // Saint Methodius Anchorite kit (Trench Pilgrims pp.16-17): Gas Censer, Cloud of Gas (a Shoot ACTION); Piston Legs, Grind to Dust ACTION
    if (m.def.weapons.contains("gas-censer") && m.onTable && !act.shot && !act.charged && !act.fought && !act.heavyShot && enemiesOf(m).none { it.onTable && near(it, m) } && cloudVictims(m).isNotEmpty()) add("cloud-of-gas")
    if (act.suckOpen && m.status == Status.ACTIVE) enemiesOf(m).filter { near(m, it) }.forEach { add(SUCKED_DRY, it.id) }
    if (hasKit(m, "piston-legs") && !act.fought && m.status == Status.ACTIVE) enemiesOf(m).filter { it.onTable && it.status == Status.DOWN && near(m, it) && it.def.baseMm <= 32 }.forEach { add("grind-to-dust", it.id) }
    if ("elemental-change" in ab && m.element != null) listOf("FIRE", "GAS", "SHRAPNEL").filter { it != m.element }.forEach { add("elemental-change", -1, it) }
    if (!act.fought && !fightBegun(m) && data.weaponsOf(m.def).any { it.id == "torture-instrument" } && ("DEMONIC" in m.def.keywords || "mutual-satisfaction" in m.def.abilities))
        alliesOf(m).filter { near(it, m) && "DEMONIC" !in it.def.keywords }.forEach { add("torture", it.id) }
    if (data.gearOf(m.def).any { it.id == "chthonic-vessel" } && "chthonic-vessel" !in m.usedUp) add("break-vessel")
    // Altar of Torment: a DEMONIC model (or a Wretched with Mutual Satisfaction) within 1" of an Altar holding a Tortured model may Wrack it with Pain; a Wretched may Submit to an empty one.
    for ((i, al) in altars.withIndex()) if (al.owner == m.side && nearAltar(m, al) && m.status == Status.ACTIVE) {
        if (al.tortured && ("DEMONIC" in m.def.keywords || "mutual-satisfaction" in m.def.abilities)) add("wrack", -1, i.toString())
        if (!al.tortured && m.def.id.startsWith("wretched")) add("submit", -1, i.toString())
    }
    if (data.gearOf(m.def).any { it.id == "astragaloi" } && "astragaloi" !in m.usedUp) enemiesOf(m).filter { it.onTable && within(m, it, reach("tempt-fate")) }.forEach { add("tempt-fate", it.id) }
    if ("devour-the-guilty" in ab && m.devoured == null && !m.inside) models.filter { it.onTable && it.id != m.id && it.id != act.purged && near(it, m) && it.def.baseMm <= 40 && it.devoured == null }.forEach { add("devour-the-guilty", it.id) }
    if ("purge" in ab && m.devoured != null && releaseSpot(m, m.devoured!!) != null) add("purge")
    return out
}

/**
 * Loudspeakers (War Prophet, Trench Pilgrims): each friendly model within 8" that is standing, not already within 1" of an enemy, and sees an enemy, with
 * the nearest enemy it sees (the one it must end as close as possible to).
 */
fun GameState.loudspeakerTargets(m: ModelState): List<Pair<ModelState, ModelState>> =
    alliesOf(m).filter { it.onTable && it.status == Status.ACTIVE && within(it, m, reach("loudspeakers")) && enemiesOf(it).none { e -> near(e, it) } }
        .mapNotNull { f -> enemiesOf(f).filter { it.onTable && sees(f, it) }.minByOrNull { apart(f, it) }?.let { f to it } }

/**
 * Loudspeakers, on a Success: every model [loudspeakerTargets] lists makes a forced move of up to 3" toward the nearest enemy it saw (nearest friend first),
 * through Dangerous ground; one that ends within 1" of the enemy counts as charging. The "may" is taken for every model (no choice is offered); models that
 * see no enemy do not move (the book lets them move normally); Climbs of more than 1" and drops stop the move, as for other forced moves.
 */
private fun GameState.loudspeakers(m: ModelState, rng: Rng) {
    for ((f, e) in loudspeakerTargets(m).sortedBy { apart(it.first, m) }) {
        var moved = 0
        while (moved < 3 && !over && f.alive && f.status == Status.ACTIVE && !near(f, e)) {
            val here = cheb(f.pos, e.pos)
            val next = board.neighbors(f.pos).filter { n -> board.passable(n) && !crowded(n, f) && fits(n, f) && !climbs(f.pos, n, f) && !falls(f.pos, n, f) && cheb(n, e.pos) < here }
                .minWithOrNull(compareBy({ cheb(it, e.pos) }, { Math.abs(it.x - e.pos.x) + Math.abs(it.y - e.pos.y) })) ?: break
            val pit = insidePit(f)
            if (!forcedStep(f, next, rng)) break
            moved++
            if (forcedIntoPit(f, pit, m.side, rng)) break
        }
        if (moved > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.loudspeakers_surges_toward", "f" to name(f), "moved" to moved, "e" to name(e)))
        if (f.alive && near(f, e)) { f.chargedThisTurn = true; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_within_of_it_counts", "f" to name(f), "e" to name(e))) }
    }
}

/** Gruesome Weight (Cruel Helmet, Rulebook p.70): on the first Turn, before [m] has Activated, whoever tortures it gains 1 Sin Marker more, hit or miss. It lies Down then, so it can be tortured Down. */
fun GameState.gruesome(m: ModelState) = turn == 1 && !m.activated && "cruel-helmet" in m.def.gear

/** Enforced Orthodoxy (Castigator, Trench Pilgrims): the friendly models within 8" that are Down. */
internal fun GameState.orthodoxyTargets(m: ModelState) = alliesOf(m).filter { it.onTable && it.status == Status.DOWN && !onKnees(it) && within(it, m, reach("enforced-orthodoxy")) }

/**
 * Sarcophagus Mine, Trigger ACTION (Trench Ghosts, Heretic Legions p.14): the mine detonates and cannot be used again; every other model within 3" of the
 * bearer and in its Line of Sight is hit by a SHRAPNEL Ranged Attack (+1 INJURY DICE within 1"); the bearer is then taken Out of Action.
 */
internal fun GameState.detonateMine(b: ModelState, rng: Rng) {
    b.usedUp += "sarcophagus-mine"
    note(Tr.t("log.specials.triggers_its", "b" to name(b), "rule" to Names.rule("Sarcophagus Mine")))
    offTurn(OffTurn.MINE) { for ((v, extra) in detonateVictims(b)) if (!over && v.alive) resolveAttack(b, MARTYRDOM_BLAST[extra], v, rng, skipHit = true) }
    if (!over && b.alive) {
        b.status = Status.OUT
        onOut(b)
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_taken_out_of_action", "b" to name(b)))
        if (b.id == active?.id) endAct(EndReason.OUT_OF_ACTION)
        checkElimination()
    }
}

/** Bolgias Gut (Grail Thrall, Black Grail p.13): every other model within 3" in Line of Sight is hit by [GUT_BURST]; the Thrall is then Out of Action. */
internal fun GameState.burstGut(b: ModelState, rng: Rng) {
    note(Tr.t("log.specials.bursts_bolgias_gut", "b" to name(b)))
    offTurn(OffTurn.MINE) { for ((v, _) in detonateVictims(b)) if (!over && v.alive) resolveAttack(b, gutBurst(b), v, rng, skipHit = true) }
    if (!over && b.alive) {
        b.status = Status.OUT
        onOut(b)
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_taken_out_of_action_2", "b" to name(b)))
        if (b.id == active?.id) endAct(EndReason.OUT_OF_ACTION)
        checkElimination()
    }
}

/**
 * What an enemy that finished a move within 3" sets off ([stood]: every model's cell before the ACTION): a Sarcophagus Mine (Trench Ghosts), a Bolgias Gut
 * (Grail Thrall) or an Infernal Mine marker (Sea Hag). Its owner chooses each time.
 */
internal fun GameState.blastWatch(stood: List<Pos>, rng: Rng) {
    if (infernalMarks.isNotEmpty()) infernalMarks.removeAll { !model(it.owner).alive }
    fun moved(m: ModelState) = m.onTable && m.alive && stood[models.indexOf(m)].let { it.x >= 0 && it != m.pos }
    for (b in models.filter { it.onTable && it.alive && ((hasKit(it, "sarcophagus-mine") && "sarcophagus-mine" !in it.usedUp) || "bolgias-gut" in it.def.abilities) }) {
        if (over || !b.alive || !b.onTable || enemiesOf(b).none { moved(it) && apart(b, it) <= 3.0 + Geometry.EPS }) continue
        val gut = "bolgias-gut" in b.def.abilities
        val victims = detonateVictims(b)
        val foes = victims.count { it.first.side != b.side }; val friends = victims.size - foes
        val what = Names.rule(if (gut) "Bolgias Gut" else "Sarcophagus Mine")
        if (choosers[b.side]?.sarcophagusTrigger(this, b, foes, friends, what) ?: (foes > friends)) { if (gut) burstGut(b, rng) else detonateMine(b, rng) }
    }
    for (mk in infernalMarks.toList()) {
        val hag = model(mk.owner)
        if (over || enemiesOf(hag).none { moved(it) && toPoint(it, mk.pos) <= 3.0 + Geometry.EPS }) continue
        val victims = blastHits(mk.pos, 3, hag).map { it.first }
        val foes = victims.count { it.side != hag.side }; val friends = victims.size - foes
        if (choosers[hag.side]?.sarcophagusTrigger(this, hag, foes, friends, INFERNAL_MINE) ?: (foes > friends)) detonateInfernal(mk, rng)
    }
}

/** An Infernal Mine marker goes off: resolved as an Infernal Bomb that landed there (Naval Raiders p.34). */
internal fun GameState.detonateInfernal(mk: GameState.InfernalMark, rng: Rng) {
    infernalMarks.remove(mk)
    val hag = model(mk.owner); val w = data.weapon("infernal-bomb")
    note(Tr.t("log.specials.the_of_explodes_at", "hag" to name(hag), "v" to mk.pos.x, "v2" to mk.pos.y, "rule" to Names.rule("Infernal Mine")))
    // "resolve it as an Infernal Bomb": no target and no scatter now, so no Infernal Strike; Duck and Mighty Explosion are measured from the marker
    blastLanding = mk.pos; blastPoint = Pt.centreOf(mk.pos)
    try { offTurn(OffTurn.MINE) {
        // APP-70: one explosion at the marker, also when it catches no one; the models in it only react
        emitMotion(Motion.Strike(hag.id, Motion.Strike.POINT, w.name, true, "HIT", Status.ACTIVE, FxStyle.of(w).copy(burstOnly = true), w.id, landedAt = mk.pos))
        for ((v, _) in blastHits(mk.pos, blastRadius(w), hag)) if (!over && v.alive) resolveAttack(hag, w, v, rng, skipHit = true, reactOnly = true)
    } } finally { blastLanding = null; blastPoint = null }
    blastClouds(hag, Pt.centreOf(mk.pos), blastRadius(w), rng)
}

/** Infernal Mine: after scatter, [a]'s Infernal Bomb at [at] may be left as a marker (one per Sea Hag). True when it was left there. */
internal fun GameState.leftAsMine(a: ModelState, w: WeaponDef, at: Pos, victims: List<ModelState>): Boolean {
    if (!(mineAnswer ?: wouldLeaveMine(a, w, at, victims))) return false
    infernalMarks += GameState.InfernalMark(a.id, at)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.leaves_an_at", "a" to name(a), "atX" to at.x, "atY" to at.y, "rule" to Names.rule("Infernal Mine")))
    return true
}
/** The question [leftAsMine] asks, without leaving anything yet. */
internal fun GameState.wouldLeaveMine(a: ModelState, w: WeaponDef, at: Pos, victims: List<ModelState>): Boolean {
    if (w.id != "infernal-bomb" || "infernal-mine" !in a.def.abilities || infernalMarks.any { it.owner == a.id }) return false
    val foes = victims.count { it.side != a.side }; val friends = victims.size - foes
    return choosers[a.side]?.leaveMine(this, a, at, foes, friends) ?: (foes <= friends)
}

/**
 * Absorb (Amalgam, Black Grail p.16): a model within 1" that was taken Out of Action removes 1 Blood Marker from the Amalgam, and one on a 40mm base or
 * larger gives a used TOUGH back. [stood] and [wasUp]: every model's cell and whether it was in the fight before the ACTION.
 */
internal fun GameState.absorb(stood: List<Pos>, wasUp: List<Boolean>) {
    for ((i, d) in models.withIndex()) {
        if (!wasUp[i] || d.alive) continue
        val at = if (d.pos.x >= 0) d.pos else stood[i]
        for (g in absorbers) if (g !== d && g.alive && g.onTable && at.x >= 0 && withinAt(d, at, g, g.pos, 1)) {
            if (removeMarkers(g, 1, MarkerKinds.BLOOD).total > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.absorb_removes_a_blood_marker", "g" to name(g)))
            if (d.def.baseMm >= 40 && g.toughUsed) { g.toughUsed = false; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.absorb_devours_and_may_use", "g" to name(g), "d" to name(d))) }
        }
    }
}

/**
 * Runs [body] as if [f] were the Active model with an Activation of its own (a Command it carries out during somebody else's Activation). With a [command] (APP-269)
 * only that ACTION is open to it, and Call of the Flesh, which binds the first ACTION of its own Activation, waits.
 */
private fun <T> GameState.asActive(f: ModelState, command: Command? = null, rule: String = "", body: () -> T): T {
    val who = active; val flags = act; val charged = f.chargedThisTurn; val dive = f.divingBonus; val pair = pairWaiting; val lure = f.lured
    active = f; act = ActivationFlags().also { it.command = command; it.commandRule = rule }; pairWaiting = null; if (command != null) f.lured = null
    try { return body() } finally { active = who; act = flags; pairWaiting = pair; f.chargedThisTurn = charged; f.divingBonus = dive; if (command != null) f.lured = lure }
}

/** Hegemon's Will (Dirge of the Lost Hegemon p.17): the Commands [m] can give each Bereaved. The human seat (APP-270) gets "move", "charge", "fight" and "shoot",
 * and takes the ACTION with the Bereaved; the AI "move", "charge:id", "fight:id:weapon" and "shoot:id:weapon". */
private fun GameState.commands(m: ModelState): List<Action.Cast> {
    if ("hegemons-will" !in m.def.abilities || ("hegemons-will" in m.spellsCast && !act.commanding) || enemiesOf(m).none { it.onTable && it.infection > 0 }) return emptyList()
    return alliesOf(m).filter { it.def.id == "bereaved" && it.onTable && it.status == Status.ACTIVE && it.commandedTurn != turn && within(m, it, reach("hegemons-will")) }.flatMap { f ->
        if (multiStep) return@flatMap Command.entries.filter { c -> asActive(f, c) { legalActions(points = c == Command.SHOOT) }.any { it !is Action.End } }.map { Action.Cast("hegemons-will", f.id, 0, it.name.lowercase()) }
        val legal = asActive(f) { legalActions() }
        val cmds = LinkedHashSet<String>()
        for (a in legal) when (a) {
            is Action.Move -> cmds += "move"
            is Action.Charge -> if (!a.dive && !a.rough && a.second < 0 && chargePlan(f, model(a.targetId)) != null) cmds += "charge:${a.targetId}"
            is Action.Fight -> cmds += "fight:${a.targetId}:${a.weaponId}"
            is Action.Shoot -> if (a.at == null && a.mode.isEmpty()) cmds += "shoot:${a.targetId}:${a.weaponId}"
            else -> {}
        }
        cmds.map { Action.Cast("hegemons-will", f.id, 0, it) }
    }
}

/** A Command's Move by default: the cell nearest to an enemy that needs no Risky roll and no fall. */
fun GameState.autoCommandMove(f: ModelState, options: List<Pos>): Pos {
    val foes = enemiesOf(f).filter { it.onTable && it.alive }
    return (options.filter { c -> movePlan(f, c)?.let { planHazards(f, it).isEmpty() } == true }.ifEmpty { options })
        .minWith(compareBy({ c -> foes.minOfOrNull { e -> cheb(c, e.pos) } ?: 0 }, { it.y }, { it.x }))
}

/**
 * One Command: an Infection Marker comes off an enemy, then the Bereaved carries it out. The player picks the enemy (APP-270); for the AI, and suggested to the player,
 * it is the cheapest one, sparing the Command's own target.
 */
private fun GameState.command(m: ModelState, f: ModelState, cmd: String, rng: Rng) {
    val parts = cmd.split(':'); val aim = parts.getOrNull(1)?.toInt() ?: -1
    val marked = enemiesOf(m).filter { it.onTable && it.infection > 0 }
    val auto = marked.minWithOrNull(compareBy({ it.id == aim }, { aiWorth(it) }, { it.id })) ?: return
    val from = if (!multiStep || parts.size > 1 || marked.size == 1) auto else {
        val card = ChoiceCard(Names.rule("Hegemon's Will"), Tr.t("card.specials.command_marker"), marked.map { "${name(it)}: ${it.infection} ${Tr.n("log.marker.infection", it.infection)}" }, marked.indexOf(auto))
        choosers[m.side]?.choose(this, card)?.let { marked.getOrNull(it) } ?: auto
    }
    from.infection--
    act.commanding = true; f.commandedTurn = turn
    note(Tr.t("log.specials.commands_infection_marker_leaves", "m" to name(m), "f" to name(f), "from" to name(from), "infection" to from.infection, "rule" to Names.rule("Hegemon's Will")))
    if (parts.size == 1) commanded(m, f, Command.valueOf(cmd.uppercase()), "Hegemon's Will", rng)
    else asActive(f) {
        val a = when (parts[0]) {
            "charge" -> Action.Charge(aim)
            "fight" -> Action.Fight(aim, parts[2])
            else -> Action.Shoot(aim, parts[2])
        }
        applyAction(a, rng)
    }
    endIfFallen(m)
}

/**
 * APP-269: [f] carries out the whole ACTION [command] that [by] ordered by [rule] (Slavemaster, Hegemon's Will), step by step as in an Activation of its own: a Move in
 * parts, a Fight with its Off-Hand attack, a Charge with no Fight after it. The player of [by] chooses each step ([BloodChooser.commandAction]). [aim]: the attack was chosen with the order (the AI's);
 * the Off-Hand attack then goes to the same target.
 */
private fun GameState.commanded(by: ModelState, f: ModelState, command: Command, rule: String, rng: Rng, aim: Action? = null) = asActive(f, command, rule) {
    for (step in 0 until ActivationEnd.ACTION_LIMIT) {
        if (over || act.ended || f.status != Status.ACTIVE) break
        val legal = legalActions()
        if (legal.all { it is Action.End } && (command != Command.SHOOT || legalActions(points = true).all { it is Action.End })) break
        val a = when {
            aim == null -> choosers[by.side]?.commandAction(this, by, f, command, legal)
                ?: if (command == Command.MOVE && step == 0) Action.Move(autoCommandMove(f, legal.filterIsInstance<Action.Move>().map { it.to })) else Action.End
            step == 0 -> aim.takeIf { it in legal }
            aim is Action.Fight -> legal.firstOrNull { it is Action.Fight && it.targetId == aim.targetId }
            else -> null
        }
        if (a == null || a is Action.End) break
        applyAction(a, rng)
    }
}

/** After a Command: the Activation of [m] ends if what the Command set off (a mine) took it Down or Out of Action. */
private fun GameState.endIfFallen(m: ModelState) {
    if (m.status != Status.ACTIVE) endAct(if (m.status == Status.OUT) EndReason.OUT_OF_ACTION else EndReason.TAKEN_DOWN)
}

/** Who a Cloud of Gas hits: every other model within 6" of the Gas Censer, friend or foe, regardless of Line of Sight. */
fun GameState.cloudVictims(m: ModelState): List<ModelState> = models.filter { it !== m && it.onTable && it.alive && within(m, it, reach("cloud-of-gas")) }

/** Who a Detonate ACTION hits: every other model within 3" of the Prisoner and in its Line of Sight, with the extra INJURY DICE each one gets. */
fun GameState.detonateVictims(m: ModelState): List<Pair<ModelState, Int>> {
    val close = if ("minenhelm" in m.def.gear) 2 else 1
    return models.filter { it !== m && it.onTable && within(m, it, 3) && sees(m, it) }.map { it to (if (within(m, it, 1)) close else 0) }
}

/**
 * Martyrdom Device, Detonate ACTION (Trench Pilgrims): the device is used up; each model [detonateVictims] lists is hit by a SHRAPNEL Ranged Attack. Seek
 * Martyrdom: the Prisoner then makes an Injury Roll of 4D6 added together; with a Minenhelm (Last Act) it is killed outright. Awaited: taken Out of Action
 * this way, it does not count for Morale Checks.
 */
internal fun GameState.detonate(m: ModelState, rng: Rng) {
    m.usedUp += "martyrdom-device"
    note(Tr.t("log.specials.detonates_its", "m" to name(m), "rule" to Names.rule("Martyrdom Device")))
    for ((v, extra) in detonateVictims(m)) if (!over && v.alive) resolveAttack(m, MARTYRDOM_BLAST[extra], v, rng, skipHit = true)
    if (!m.alive) { m.usedUp += "awaited-out"; return }
    if ("minenhelm" in m.def.gear) {
        m.status = Status.OUT; m.usedUp += "awaited-out"
        onOut(m)
        note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.last_act_is_killed_by", "m" to name(m), "rule" to Names.rule("Minenhelm")))
        if (m.id == active?.id) endAct(EndReason.OUT_OF_ACTION)
        checkElimination()
    } else {
        applyHazardInjury(m, 0, rng, Tr.t("card.specials.seek_martyrdom"), sumAll = 4)
        if (m.status == Status.OUT) m.usedUp += "awaited-out"
    }
}

/**
 * Rend the World ACTION (Spear of Apollyon, Wrath p.38): n Sin Markers come off friendly models (the most laden first), n D6 are rolled and each is
 * paired with a different model on the line, the attacker included; the pairing is chosen for the Wrath player: the lowest die goes to the attacker,
 * the highest to the dearest enemies, the rest to friends. Each result is that many Blood Markers next to its model.
 */
private fun GameState.rendTheWorld(m: ModelState, a: Action.Cast, rng: Rng) {
    act.fought = true; act.stoodIn = true
    val end = a.cmdCell()
    val touched = lineTouches(m, end)
    val n = minOf(a.cmd.substringAfter(':').toInt(), friendlySin(m), touched.size)
    var left = n
    for (o in models.filter { it.side == m.side && it.onTable && it.alive }.sortedWith(compareByDescending<ModelState> { it.sin }.thenBy { it.id })) {
        val take = minOf(o.sin, left); o.sin -= take; left -= take
        if (left == 0) break
    }
    val dice = List(n) { if (it == 0) d6(m.side, rng) else rng.d6() }.sorted()
    note(Tr.t("log.specials.rends_the_world_sin_marker", "m" to name(m), "n" to n, "v" to (dice.joinToString(", ", "D6: ")), "v2" to (touched.joinToString { name(it) })))
    val order = listOf(m) + touched.filter { it.side != m.side }.sortedWith(compareByDescending<ModelState> { aiWorth(it) }.thenBy { it.id }) + touched.filter { it.side == m.side && it.id != m.id }
    val enemiesFirst = dice.drop(1).sortedDescending()
    val auto = listOf(m to dice[0]) + order.drop(1).zip(enemiesFirst)
    // APP-7 G5: the caster's side pairs the dice (each die with a different model the line touches, one with the attacking model)
    val unpaired = auto.toMutableList()
    val suggested = dice.map { d -> unpaired.first { it.second == d }.also { unpaired.remove(it) }.first.id }
    val picked = choosers[m.side]?.rendTheWorld(this, m, dice, touched, suggested)
        ?.takeIf { p -> p.size == dice.size && p.distinct().size == p.size && m.id in p && p.all { id -> touched.any { it.id == id } } } ?: suggested
    val pairs = picked.mapIndexed { i, id -> model(id) to dice[i] }
    for ((o, d) in pairs) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.blood_marker_s_next_to", "d" to d, "o" to name(o))); addBlood(o, d, m) }
    checkElimination()
}

/**
 * Lotus Eater (Flower of Lytos): a Charge ACTION in which the charger does not move: after the Charge Bonus is rolled the target makes a forced charge move
 * of up to its Movement plus the bonus as close as it can get to the eater (free strikes as for any forced move). Climbs of more than 1", drops and Dangerous ground
 * stop the move rather than being braved.
 */
private fun GameState.lotusEater(m: ModelState, a: Action.Cast, rng: Rng) {
    val t = model(a.targetId)
    act.movedOrCharged = true; if (act.taken == 0) act.chargedFirst = true; act.charged = true; m.chargedThisTurn = true
    m.usedUp += "flower-of-lytos"
    val bonus = rollChargeBonus(m, rng)
    val move = moveStat(t)   // "up to its Movement Characteristic" (Court p.42): as it stands now
    val allowance = move + bonus
    note(Tr.t("log.specials.eats_the_must_charge_toward", "m" to name(m), "t" to name(t), "v" to move, "bonus" to bonus, "rule" to Names.rule("Flower of Lytos")))
    if (cannotBeMoved(t) || t.status == Status.OUT) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.cannot_be_moved", "t" to name(t))); return }
    pathMover = t
    val sr = dijkstra(t.pos, hundredths(allowance), { f, to -> squeezes(f, to, t) && !crowded(to, t) && !board.dangerous(to) && !climbs(f, to, t) && !falls(f, to, t) })
    val goal = sr.cost.keys.filter { it == t.pos || fits(it, t) }.minWithOrNull(compareBy<Pos>({ if (reaches(it, t, m)) 0 else 1 }, { cheb(it, m.pos) }, { sr.cost.getValue(it) }, { it.y }, { it.x })) ?: return
    if (goal == t.pos) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.cannot_get_any_closer", "t" to name(t))); return }
    val start = t.pos
    var moved = 0
    val cells = planTo(t.pos, goal, sr).cells
    for (c in cells) { val pit = insidePit(t); if (over || !forcedStep(t, c, rng)) break; moved++; if (forcedIntoPit(t, pit, m.side, rng)) break }
    // APP-45: the animation follows the cells walked, not a straight line from start to end (which could cross a wall)
    if (moved > 0) offTurn(OffTurn.LOTUS_EATER) { emitMotion(Motion.Travel(t.id, (listOf(start) + cells.take(moved)).let { if (it.last() == t.pos) it else it + t.pos }, "charge")) }
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_drawn_to", "t" to name(t), "v" to t.pos.x, "v2" to t.pos.y, "v3" to (if (near(t, m)) Tr.t("log.specials.in_contact_with", "m" to name(m)) else "")))
}

/** APP-289: the casts whose attack has a picture of its own. */
private val CAST_ATTACKS = setOf("burning-inferno", "fools-reward", "hellfire-spit", "divine-judgement", SUCKED_DRY, "grind-to-dust")

/**
 * Sends the picture of an ACTION or spell: at once, or (APP-73) when it takes a Success Roll, once those dice are rolled ([GameState.playTested]).
 * APP-289: one that is an attack is held too, and its attack's Strike takes its place ([GameState.emitMotion]).
 */
private fun GameState.showCast(m: ModelState, a: Action.Cast) {
    val motion = Motion.Special(m.id, castLabel(a), a.targetId, FxStyle.spell(a.spell, "SPELL" in (data.rules[a.spell]?.tags ?: emptyList())))
    if (actionRoll(m, a) != null || a.spell == "battering-ram" || a.spell in CAST_ATTACKS) testedMotion = motion else emitMotion(motion)
}

/** The normal Success Roll of a Patron Skill's ACTION. */
private fun GameState.patronRoll(m: ModelState, a: Action.Cast, t: ModelState, rng: Rng): Boolean {
    val label = a.spell.replace('-', ' ').uppercase()
    val dice = blessRoll(m, testDice(m, actionRoll(m, a)!!.net, false, label), false, label)
    val rolled = eyeOfGod(m, label, dice, successDice(m.side, dice, rng), false, rng)
    val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
    emit("$label - ${t.def.name}", m, t, listOf(successStep("ACTION", dice, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
    return ok
}
/** Fire and Brimstone (Rulebook p.47): the models on the line between [m] and its friend [f], neither of them included. */
internal fun GameState.burned(m: ModelState, f: ModelState): List<ModelState> = lineTouches(m, f.pos).filter { it !== m && it !== f }
/** Overwhelming Gaze (Rulebook p.45): where the 1" forced move of [t] can end, each with its way: seen by [m], out of Cover, more than 1" from [m]'s warband. Empty when [t] is next to one of it. */
internal fun GameState.gazeCells(m: ModelState, t: ModelState): Map<Pos, List<Pos>> {
    if (enemiesOf(t).any { it.onTable && near(it, t) }) return emptyMap()
    val at = t.at; val dug = t.fortified
    try {
        return puppetLines(t, 1).filterKeys { p -> t.pos = p; t.fortified = false; sees(m, t) && !inCover(m, t) && enemiesOf(t).none { it.onTable && near(it, t) } }.also { t.at = at }
    } finally { t.at = at; t.fortified = dug }
}
private fun GameState.doSpecial(m: ModelState, a: Action.Cast, rng: Rng) {
    m.spellsCast += a.spell
    val t = if (a.targetId >= 0) model(a.targetId) else null
    showCast(m, a)
    when (a.spell) {
        "aim" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "AIM")) { act.aimed = true; note(Tr.t("log.specials.takes_aim_dice_on_ranged", "m" to name(m))) } else endAct(EndReason.RISKY_FAILED, "AIM")
        "god-is-with-us" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "GOD IS WITH US!")) {
            addBlessing(t!!); note(Tr.t("log.specials.blesses_a_blessing_marker", "m" to name(m), "t" to name(t), "blessing" to t.blessing))
        } else endAct(EndReason.RISKY_FAILED, "GOD IS WITH US!")
        CLAIM_RELIC -> claimRelic(m, a, rng)
        in TRAIN_ACTIONS -> trainAction(m, a, rng)
        in SAMPLE_ACTIONS -> sampleAction(m, a)
        in CHARGE_ACTIONS -> chargeAction(m, a, rng)
        "speak-a-blessing" -> {
            val dice = testDice(m, blessRoll(m, actionRoll(m, a)!!.net, false, "SPEAK A BLESSING"), false, "SPEAK A BLESSING")
            val tdm = taediumSwap(m, "SPEAK A BLESSING", dice)
            val rolled = successDice(m.side, dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("SPEAK A BLESSING - ${t!!.def.name}", m, t, listOf(successStep("BLESSING", dice, rolled)), if (ok) "BLESSED" else "NOTHING HAPPENS", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (ok) { addBlessing(t); note(Tr.t("log.specials.speaks_a_blessing_over_a", "m" to name(m), "t" to name(t), "blessing" to t.blessing)) } else { note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.the_blessing_fails")); lanxFail(m) }
        }
        "rend-the-world" -> rendTheWorld(m, a, rng)
        "lotus-eater" -> lotusEater(m, a, rng)
        "hellfire-spit" -> doShoot(m, t!!, HELLFIRE_SPIT, rng)
        "divine-judgement" -> doShoot(m, t!!, DIVINE_JUDGEMENT, rng)
        "ammunition-sacrament" -> {
            var dice = testDice(m, actionRoll(m, a)!!.net, true, "AMMUNITION SACRAMENT")
            dice = blessRoll(m, dice, true, "AMMUNITION SACRAMENT")
            val rolled = successDice(m.side, dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            emit("AMMUNITION SACRAMENT - ${t!!.def.name}", m, t, listOf(successStep("RISKY", dice, rolled)), if (ok) "BLESSED AMMUNITION" else "FAILED - ACTIVATION ENDS", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (!ok) { riskyFailed = true; endAct(EndReason.RISKY_FAILED, "AMMUNITION SACRAMENT") }
            else { t.sacrament = a.cmd; t.sacramentLive = t.id == active?.id || t === pairWaiting; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.receives_the_sacrament_until_the", "t" to name(t), "v" to SACRAMENTS[a.cmd])) }
        }
        "unsummon" -> unsummon(m)
        "hold-your-fire" -> { forcedNext = a.targetId; endAct(EndReason.RULE, Names.rule("Hold Your Fire!")); note(Tr.t("log.specials.the_opponent_must_activate_next", "m" to name(m), "v" to name(t!!), "rule" to Names.rule("Hold Your Fire!"))) }
        "treat" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "TREAT")) {
            if (a.cmd == "stand") { t!!.status = Status.ACTIVE; note(Tr.t("log.specials.stands_up", "m" to name(m), "t" to name(t))) }
            else healed(m, t!!, removeMarkers(t, 1, MarkerKinds.BLOOD), "treats")
        } else endAct(EndReason.RISKY_FAILED, "TREAT")
        "arise-and-be-healed" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ARISE AND BE HEALED!")) {
            if (t!!.status == Status.DOWN && !onKnees(t)) { t.status = Status.ACTIVE; note(Tr.t("log.specials.raises_it_stands_up", "m" to name(m), "t" to name(t))) }
            // the D3 is rolled as before SIM-19 (always, unless a lock keeps every marker on), so seeded games keep their dice
            if (presenceBlocks(t) && t.infection == 0) { if (t.blood > 0) note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.the_blood_markers_cannot_be", "v" to markerLock(t), "t" to name(t))) }
            else healed(m, t, removeMarkers(t, (d6(m.side, rng) + 1) / 2, MarkerKinds.MIX), "heals")
        } else endAct(EndReason.RISKY_FAILED, "ARISE AND BE HEALED!")
        "away-serpents" -> {
            t!!
            if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "AWAY SERPENTS!")) { note(Tr.t("log.specials.orders_to_crawl_like_a", "m" to name(m), "t" to name(t))); placeDown(t, rng) } else endAct(EndReason.RISKY_FAILED, "AWAY SERPENTS!")
        }
        "infanticide" -> {
            t!!.status = Status.OUT
            note(Tr.t("log.specials.brands_with_the_mark_of", "m" to name(m), "t" to name(t)))
            act.freeSpell = true
            checkElimination()
        }
        "mocking-reflection" -> {
            act.borrowed = mockable(t!!)
            note(Tr.t("log.specials.mimics_its_actions_can_be", "m" to name(m), "t" to name(t), "v" to (act.borrowed.joinToString { data.rules[it]?.name ?: it })))
        }
        "blessed-psalm" -> { m.blessing--; addBlessing(t!!); note(Tr.t("log.specials.sings_a_blessed_psalm_a", "m" to name(m), "t" to name(t), "blessing" to t.blessing)) }
        "devour-the-guilty" -> {
            t!!
            val ok = if (t.side != m.side) riskySuccess(m, rng, actionRoll(m, a)!!.net, "DEVOUR THE GUILTY")
            else {
                val dd = testDice(m, actionRoll(m, a)!!.net, false, "DEVOUR"); val tdm = taediumSwap(m, "DEVOUR", dd); val rr = successDice(m.side, dd, rng)
                val okd = SuccessRoll.classify(rr.sum) != RollResult.FAILURE
                emit("DEVOUR -> ${t.def.name}", m, t, listOf(successStep("DEVOUR", dd, rr)), if (okd) "DEVOURED" else "NOTHING", Tone.WARN, success = true, failed = !okd)
                taediumOutcome(m, tdm, okd); okd
            }
            if (ok) { m.devoured = t; t.inside = true; t.status = Status.DOWN; note(Tr.t("log.specials.devours", "m" to name(m), "t" to name(t))) }
            else if (t.side != m.side) endAct(EndReason.RISKY_FAILED, "DEVOUR THE GUILTY")
            else note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.fails_to_devour", "m" to name(m), "t" to name(t)))
        }
        "purge" -> {
            // Mercenaries Compendium p.14: the Purge ACTION has no roll. The model lands Down within 1", or stays inside if there is no room;
            // either way the Sin Eater may not Devour that model again in this Activation.
            val d = m.devoured
            release(m, Tr.t("card.specials.purge"), stayIfNoRoom = true)
            if (d != null) act.purged = d.id
        }
        "set-mine" -> {
            val md = testDice(m, actionRoll(m, a)!!.net, false, "SET MINE")
            val tdm = taediumSwap(m, "SET MINE", md)
            val rolled = successDice(m.side, md, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("SET MINE - ${m.def.name}", m, null, listOf(successStep("SET MINE", md, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (!ok) lanxFail(m)
            if (ok) terrainPiece(m.pos)?.let { mines += Mine(it, m.id); note(Tr.t("log.specials.mines_the_terrain_piece", "m" to name(m))) }
        }
        "battering-ram" -> for (v in ramTargets(m)) if (v.alive && !over) {
            val dice = testDice(m, actionRoll(m, a, v)!!.net, false, "BATTERING RAM")
            val tdm = taediumSwap(m, "BATTERING RAM", dice)
            val rolled = successDice(m.side, dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("BATTERING RAM - ${v.def.name}", m, v, listOf(successStep("HIT", dice, rolled)), if (ok) "DOWN" else "RESISTED", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (ok) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_bowled_over_by_the", "v" to name(v), "rule" to Names.rule("Living Battering Ram"))); takeDown(v, rng) }
        }
        "wind-amulet" -> { m.usedUp += "wind-amulet"; m.windActive = true; note(Tr.t("log.specials.uses_the_movement_this_activation", "m" to name(m), "rule" to Names.rule("Wind Amulet"))) }
        "ilm-al-mizan" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ILM-AL-MIZAN")) {
            if (t!!.status == Status.DOWN && !onKnees(t)) { t.status = Status.ACTIVE; note(Tr.t("log.specials.s_ilm_al_mizan_stands", "m" to name(m), "t" to name(t))) }
            val n = (d6(m.side, rng) + 1) / 2
            if (t.markers > 0) healed(m, t, removeMarkers(t, n, MarkerKinds.MIX), "restores")
        } else endAct(EndReason.RISKY_FAILED, "ILM-AL-MIZAN")
        "laying-on-of-hands", "gift-of-the-sacrament" -> {
            val md = testDice(m, actionRoll(m, a)!!.net, false, "LAYING ON OF HANDS")
            val rolled = successDice(m.side, md, rng)
            val res = SuccessRoll.classify(rolled.sum)
            emit("LAYING ON OF HANDS - ${t!!.def.name}", m, t, listOf(successStep("LAYING ON OF HANDS", md, rolled)), if (res == RollResult.FAILURE) "FAILED" else "HEALED", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD, success = true, failed = res == RollResult.FAILURE)
            if (res != RollResult.FAILURE) {
                val n = if (res == RollResult.CRITICAL) 3 else 1
                // Laying on of Hands (Trench Pilgrims) says BLOOD MARKER only; Gift of the Sacrament (Procession p.20) "BLOOD or INFECTION"
                healed(m, t, removeMarkers(t, n, if (a.spell == "gift-of-the-sacrament") MarkerKinds.ONE_KIND else MarkerKinds.BLOOD), Tr.t("card.specials.lays_hands_on"))
            }
        }
        "enforced-orthodoxy" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ENFORCED ORTHODOXY")) {
            for (f in orthodoxyTargets(m)) { f.status = Status.ACTIVE; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.enforced_orthodoxy_stands_back_up", "f" to name(f))) }
        } else endAct(EndReason.RISKY_FAILED, "ENFORCED ORTHODOXY")
        "detonate" -> detonate(m, rng)
        "trigger-mine" -> detonateMine(m, rng)
        "voice-of-god" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "VOICE OF GOD")) {
            voiceNext = a.targetId; note(Tr.t("log.specials.speaks_with_the_is_activated", "m" to name(m), "v" to name(t!!), "rule" to Names.rule("Voice of God"))); endAct(EndReason.RULE, Names.rule("Voice of God"))
        } else endAct(EndReason.RISKY_FAILED, "VOICE OF GOD")
        HORN_OF_JOSHUA -> {
            val piece = hornPieces(m)[a.cmdCell()]
            if (!riskySuccess(m, rng, actionRoll(m, a)!!.net, "BLOW THY HORN")) endAct(EndReason.RISKY_FAILED, "BLOW THY HORN") else if (piece != null) blowHorn(m, piece, rng)
        }
        WRIT -> {
            val dice = blessRoll(m, testDice(m, actionRoll(m, a)!!.net, false, "WORDS OF ABSOLUTION"), false, "WORDS OF ABSOLUTION")
            val tdm = taediumSwap(m, "WORDS OF ABSOLUTION", dice)
            val rolled = successDice(m.side, dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("WORDS OF ABSOLUTION - ${t!!.def.name}", m, t, listOf(successStep("WORDS OF ABSOLUTION", dice, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (ok) absolve(t, rng) else lanxFail(m)
        }
        "drag" -> drag(m, t!!, rng)
        "othismos" -> othismos(m, t!!, rng)
        "reposition" -> reposition(m, batteries[a.cmd.toInt()])
        "combat-deployment" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "COMBAT DEPLOYMENT")) deployGuard(m, guardSpots(m)) else endAct(EndReason.RISKY_FAILED, "COMBAT DEPLOYMENT")
        "detonate-charges" -> blowCharges(a.cmd.toInt(), rng)
        "burst" -> burstGut(m, rng)
        "detonate-infernal" -> infernalMarks.firstOrNull { it.owner == m.id }?.let { detonateInfernal(it, rng) }
        "hegemons-will" -> command(m, t!!, a.cmd, rng)
        "puppet-master" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "PUPPET MASTER")) forcedLine(m, t!!, d6(m.side, rng), Names.rule("Puppet Master"), rng) else endAct(EndReason.RISKY_FAILED, "PUPPET MASTER")
        "corrupt-the-earth" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "CORRUPT THE EARTH")) {
            if (swapFits(m, t!!)) { val p = m.at; m.at = t.at; t.at = p; m.fortified = false; t.fortified = false; note(Tr.t("log.specials.swapped", "m" to name(m), "t" to name(t))) }
        } else endAct(EndReason.RISKY_FAILED, "CORRUPT THE EARTH")
        "overwhelming-gaze" -> if (patronRoll(m, a, t!!, rng)) {
            val lines = gazeCells(m, t)
            if (lines.isEmpty() || cannotBeMoved(t) || staysDown(t)) note(Tr.t("log.specials.gaze_none", "t" to name(t)))
            else {
                // the opponent makes the move: by itself, to where its model is safest
                val to = lines.keys.minWith(compareBy({ p -> enemiesOf(t).count { it.onTable && cheb(it.pos, p) <= 12 } }, { -cheb(m.pos, it) }, { it.y }, { it.x }))
                forcedPath(t, lines.getValue(to), m.side, rng)
            }
        }
        "ruinous-gospel" -> if (patronRoll(m, a, t!!, rng)) resolveAttack(t, data.weaponOf(t.def, a.cmd), t, rng)
        "sympathetic-exchange" -> if (patronRoll(m, a, t!!, rng)) { m.blood--; addBlood(t, 1, m); note(Tr.t("log.specials.exchange", "m" to name(m), "t" to name(t))) }
        "fire-and-brimstone" -> if (patronRoll(m, a, t!!, rng)) for (v in burned(m, t)) if (!over && v.alive) applyHazardInjury(v, 0, rng, Names.rule("Hellfire"), fire = true)
        "river-of-woe" -> if (patronRoll(m, a, t!!, rng)) applyHazardInjury(t, 0, rng, Names.rule("Lash of Acheron"), armour = false)
        "divine-protection" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "DIVINE PROTECTION")) {
            m.fearTurn = turn; if (m.blood > 0) m.blood--
            note(Tr.t("log.specials.prayer", "m" to name(m), "rule" to Names.rule("Warrior's Prayer")))
        } else endAct(EndReason.RISKY_FAILED, "DIVINE PROTECTION")
        "hide", "fade" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, a.spell.uppercase())) { m.hidden = true; note(Tr.t("log.specials.is_hidden_enemies_cannot_choose", "m" to name(m))) } else endAct(EndReason.RISKY_FAILED, a.spell.uppercase())
        "price-of-greed" -> {
            var dice = testDice(m, actionRoll(m, a)!!.net, true, "PRICE OF GREED")
            dice = blessRoll(m, dice, true, "PRICE OF GREED")
            val rolled = successDice(m.side, dice, rng)
            val res = SuccessRoll.classify(rolled.sum)
            emit("PRICE OF GREED - ${t!!.def.name}", m, t, listOf(successStep("RISKY", dice, rolled)), if (res == RollResult.FAILURE) "FAILED - ACTIVATION ENDS" else "THE PRICE IS PAID", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD, success = true, failed = res == RollResult.FAILURE)
            if (res == RollResult.FAILURE) { riskyFailed = true; endAct(EndReason.RISKY_FAILED, "PRICE OF GREED") }
            else {
                // +1 INJURY DICE on a Critical Success and +1 for each -1 INJURY MODIFIER that applies to the target (the modifier still applies)
                val mods = minOf(3, Resolver.armourOf(data, t.def.key)).coerceAtLeast(0)
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.price_of_greed_has_injury", "t" to name(t), "mods" to mods, "mods" to mods))
                applyHazardInjury(t, (if (res == RollResult.CRITICAL) 1 else 0) + mods, rng, Tr.t("card.specials.pays_the_price_of_greed"), armour = true)
            }
        }
        "cloud-of-gas" -> {
            val w = censerCloud(data.weaponsOf(m.def).first { it.id == "gas-censer" })
            act.shot = true; act.shotNonAssault = true; act.lastShot = w.id
            note(Tr.t("log.specials.unleashes_a_cloud_of_gas", "m" to name(m), "weapon" to Names.weaponNamed("Gas Censer")))
            for (v in cloudVictims(m)) if (!over && v.alive) resolveAttack(m, w, v, rng, skipHit = true)
            if (!act.ended && m.alive) { endAct(EndReason.RELOAD, w.name); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.must_reload_activation_ends", "m" to name(m))) }
        }
        SUCKED_DRY -> { act.fought = true; resolveAttack(m, SUCKED_DRY_ATTACK, t!!, rng) }
        "grind-to-dust" -> { act.fought = true; resolveAttack(m, GRIND_TO_DUST, t!!, rng) }
        "day-of-his-wrath" -> {
            // a Risky Success Roll; Success: an IGNORE ARMOUR Injury Roll for the enemy, Critical Success: with +1 INJURY DICE as well
            var dice = testDice(m, actionRoll(m, a)!!.net, true, "DAY OF HIS WRATH")
            dice = blessRoll(m, dice, true, "DAY OF HIS WRATH")
            val rolled = successDice(m.side, dice, rng)
            val res = SuccessRoll.classify(rolled.sum)
            emit("DAY OF HIS WRATH - ${t!!.def.name}", m, t, listOf(successStep("RISKY", dice, rolled)), if (res == RollResult.FAILURE) "FAILED - ACTIVATION ENDS" else "SMITTEN", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD, success = true, failed = res == RollResult.FAILURE)
            if (res == RollResult.FAILURE) { riskyFailed = true; endAct(EndReason.RISKY_FAILED, "DAY OF HIS WRATH") }
            else applyHazardInjury(t, if (res == RollResult.CRITICAL) 1 else 0, rng, Tr.t("card.specials.is_smitten_by_the_day"), armour = false)
        }
        "purifying-rite" -> { m.blessing--; addBlessing(t!!); note(Tr.t("log.specials.s_purifying_rite_a_blessing", "m" to name(m), "t" to name(t), "blessing" to t.blessing)) }
        "loudspeakers" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "LOUDSPEAKERS")) loudspeakers(m, rng) else endAct(EndReason.RISKY_FAILED, "LOUDSPEAKERS")
        "school-of-medicine" -> {
            val md = testDice(m, actionRoll(m, a)!!.net, false, "SCHOOL OF MEDICINE")
            val rolled = successDice(m.side, md, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            emit("SCHOOL OF MEDICINE - ${t!!.def.name}", m, t, listOf(successStep("MEDICINE", md, rolled)), if (ok) "HEALED" else "FAILED", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (ok) {
                if (a.cmd == "stand") { t.status = Status.ACTIVE; note(Tr.t("log.specials.s_school_of_stands_up", "m" to name(m), "t" to name(t), "rule" to Names.rule("Medicine"))) }
                else healed(m, t, removeMarkers(t, 2, MarkerKinds.ONE_KIND, infectionN = 1), Tr.t("card.specials.treats_school_of", "rule" to Names.rule("Medicine")))
            }
        }
        "elemental-change" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ELEMENTAL CHANGE")) { m.element = a.cmd; note(Tr.t("log.specials.changes_its_element_to", "m" to name(m), "cmd" to a.cmd)) } else endAct(EndReason.RISKY_FAILED, "ELEMENTAL CHANGE")
        "torture" -> {
            act.fought = true; act.stoodIn = true
            val td = testDice(m, actionRoll(m, a)!!.net, false, "TORTURE")
            val tdm = taediumSwap(m, "TORTURE", td)
            val rolled = successDice(m.side, td, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("TORTURE - ${t!!.def.name}", m, t, listOf(successStep("HIT", td, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD, success = true, failed = !ok)
            if (!ok) lanxFail(m)
            // a Torture is a Melee Attack that takes the model Down (Court p.9), so Omnia Devoranda applies to it (p.33)
            val wasDown = t.status == Status.DOWN
            devourDown(m, t, wasDown)
            if (ok && !wasDown) devourTakenDown(m, t)
            if (gruesome(t)) { m.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.gruesome_weight", "rule" to Names.heading("Gruesome Weight"), "m" to name(m), "t" to name(t), "sin" to m.sin)) }
            if (ok) { m.sin++; note(tc.engine.play.LogText.DETAIL + Tr.t(if (t.status == Status.DOWN) "log.specials.is_tortured_down" else "log.specials.is_put_down_by_torture", "t" to name(t), "m" to name(m), "sin" to m.sin)); takeDown(t, rng) }
        }
        "wrack" -> {
            // Wrack with Pain (Altar of Torment): an Injury Roll for the Tortured model with up to +3 INJURY DICE, 2 Sin Markers next to the Altar for each of those dice.
            // Blood Markers next to the Altar can be spent for more INJURY DICE as usual; a Down result counts as a Minor Hit; Out of Action ends the torture.
            val al = altars[a.cmd.toInt()]
            val v = al.victim!!
            val (asked, spendAsked) = choosers[m.side]?.wrackWithPain(this, m, al) ?: (autoWrack(al) to 0)
            val added = asked.coerceIn(0, 3); val spent = spendAsked.coerceIn(0, al.blood)
            al.blood -= spent
            val dice = added + spent
            val mod = -minOf(3, Resolver.armourOf(data, v.def.key))
            val rolled = Injury.rollDetailed(dice, false, rng)
            var outcome = Injury.classify(rolled.sum + mod)
            if (outcome == InjuryOutcome.DOWN) outcome = InjuryOutcome.MINOR_HIT
            al.sin += 2 * added
            val step = injuryStep(dice, mod, false, rolled)
            emit("WRACK WITH PAIN - ${v.def.name}", m, v, listOf(step), when (outcome) { InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION"; InjuryOutcome.MINOR_HIT -> "MINOR HIT"; else -> "NO EFFECT" }, if (outcome == InjuryOutcome.OUT_OF_ACTION) Tone.BAD else Tone.GOOD)
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.wracks_with_injury_dice_sin", "m" to name(m), "v" to name(v), "added" to added, "v2" to (if (spent > 0) " " + Tr.t("log.specials.and_spent_blood_marker_s", "spent" to spent) else ""), "v3" to (2 * added), "sin" to al.sin))
            when (outcome) {
                InjuryOutcome.MINOR_HIT -> { al.blood = minOf(6, al.blood + 1); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.a_blood_marker_is_placed", "blood" to al.blood)) }
                InjuryOutcome.OUT_OF_ACTION -> { al.victim = null; al.blood = 0; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.dies_on_the_altar_the", "v" to name(v))) }
                else -> {}
            }
        }
        "submit" -> {
            // Submit (Altar of Torment): the Wretched leaves the battlefield and the warband, and the Altar holds a Tortured model.
            val al = altars[a.cmd.toInt()]
            m.status = Status.OUT; m.freed = true; al.victim = m
            endAct(EndReason.RULE, Tr.t("card.specials.submit"))
            note(Tr.t("log.specials.submits_to_the_and_leaves", "m" to name(m), "rule" to Names.rule("Altar of Torment")))
            checkElimination()
        }
        "tempt-fate" -> {
            // Astragaloi, Tempt Fate ACTION (Lust, p.27): once per game the target's player bets less than 7, exactly 7 or more than 7 against a 2D6 roll.
            t!!
            m.usedUp += "astragaloi"
            val bet = (choosers[t.side]?.temptFate(this, t, m) ?: 1).coerceIn(-1, 1)
            val roll = d6(m.side, rng) + rng.d6()
            val right = roll.compareTo(7) == bet
            val betText = when (bet) { -1 -> Tr.t("card.specials.less_than"); 0 -> Tr.t("card.specials.exactly"); else -> Tr.t("card.specials.more_than") }
            note(Tr.t("log.specials.tempts_fate_s_player_bets", "m" to name(m), "t" to name(t), "betText" to betText, "roll" to roll, "v" to (if (right) Tr.t("log.specials.bet_right") else Tr.t("log.specials.bet_wrong"))))
            if (bet != 0) {
                m.sin = minOf(6, m.sin + 1)
                if (!right) { note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_taken_down_gains_a", "t" to name(t), "m" to name(m), "sin" to m.sin)); takeDown(t, rng) } else note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.gains_a_sin_marker", "m" to name(m), "sin" to m.sin))
            } else if (right) { addBlessing(t); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.gains_a_blessing_marker", "t" to name(t), "blessing" to t.blessing)) }
            else { m.sin = minOf(6, m.sin + 3); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_taken_down_gains_sin", "t" to name(t), "m" to name(m), "sin" to m.sin)); takeDown(t, rng) }
        }
        "break-vessel" -> { m.usedUp += "chthonic-vessel"; m.sin += 2; note(Tr.t("log.specials.breaks_the_sin_markers", "m" to name(m), "sin" to m.sin, "rule" to Names.rule("Chthonic Vessel"))) }
        "fortify" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "FORTIFY")) { m.fortified = true; act.dugCover = true; note(Tr.t("log.specials.fortifies_cover_until_it_moves", "m" to name(m))) } else endAct(EndReason.RISKY_FAILED, "FORTIFY")
    }
}

fun GameState.castOptions(m: ModelState): List<Action.Cast> {
    if (act.ended || !m.alive) return emptyList()
    val out = ArrayList<Action.Cast>()
    out += specialOptions(m)
    val pool = spellBlood(m.side, m)
    val enemies = enemiesOf(m)
    fun see(t: ModelState) = sees(m, t)
    for (spell in m.def.abilities + act.borrowed + (if ("craven-vassalage-moloch" in m.def.abilities) listOf("burning-inferno") else emptyList())) {
        val costs = castCosts[spell] ?: continue
        if (!spellAvailable(m, spell)) continue
        // After Infanticide the spell costs no Sin Markers: a variable cost is paid at its maximum, whatever the pool holds.
        for (c in (if (spell == "burning-inferno") infernoCosts(m) else if (act.freeSpell) listOf(costs.max()) else costs.filter { it <= pool })) when (spell) {
            "light-of-samael" -> enemies.filter { within(m, it, reach(spell)) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "exquisite-pain" -> models.filter { it.onTable && it.alive && it.id != m.id && see(it) && it.blood < 6 }.forEach { out += Action.Cast(spell, it.id, c) }
            // RULES-8 (Court p.29): any model in Line of Sight, friend or foe, with a Blood, Blessing or Sin Marker to take
            "what-is-yours-is-mine" -> models.filter { it.onTable && it.id != m.id && see(it) && theftKinds(spell).any { k -> takeable(m, it, k) > 0 } }.forEach { out += Action.Cast(spell, it.id, c) }
            "burning-inferno" -> {
                enemies.filter { within(m, it, reach(spell)) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
                if (infernoProbe) out += Action.Cast(spell, -1, c, INFERNO_PROBE)
            }
            "raining-blood" -> { val near = enemies.filter { within(m, it, reach(spell)) }.sortedBy { apart(m, it) }; if (near.size >= c) out += Action.Cast(spell, near.first().id, c, near.take(c).joinToString(",") { it.id.toString() }) }
            "charm-of-acedia" -> if (!m.acedia) out += Action.Cast(spell, -1, c)
            "slavemaster" -> for (f in alliesOf(m).filter { it.def.id.startsWith("yoke-fiend") && within(m, it, reach(spell)) }) {
                out += Action.Cast(spell, f.id, c, "sacrifice")
                if (f.status != Status.ACTIVE) continue
                // APP-269: the human seat orders the ACTION and then takes it with the Fiend; the AI picks the target and the weapon with the spell
                fun open(command: Command) = asActive(f, command) { legalActions(points = multiStep) }.filter { it !is Action.End }
                if (open(Command.MOVE).isNotEmpty()) out += Action.Cast(spell, f.id, c, "move")
                val fights = open(Command.FIGHT); val shots = open(Command.SHOOT)
                if (multiStep) {
                    if (fights.isNotEmpty()) out += Action.Cast(spell, f.id, c, "fight")
                    if (shots.isNotEmpty()) out += Action.Cast(spell, f.id, c, "shoot")
                } else {
                    for (a in fights) if (a is Action.Fight) out += Action.Cast(spell, f.id, c, "fight:${a.targetId}:${a.weaponId}")
                    for (a in shots) if (a is Action.Shoot && a.at == null && a.mode.isEmpty()) out += Action.Cast(spell, f.id, c, "shoot:${a.targetId}:${a.weaponId}")
                }
            }
            "uncaring-gluttony" -> for (e in enemies.filter { !it.activated }) for (g in e.def.gear.filter { "EQUIPMENT" in data.rule(it).tags && gluttonyCanPick(e, it) }) out += Action.Cast(spell, e.id, c, g)
            "call-of-the-flesh" -> out += Action.Cast(spell, -1, c)
            // MOVE-12: the human seat gets one Cast and picks the cell on the map (every legal cell); the AI weighs a sample of them
            "left-hand-path" -> if ((act.movedOrCharged || act.dashed) && !act.charged) {
                val cells = leftHandPathCells(m)
                if (multiStep) { if (cells.isNotEmpty()) out += Action.Cast(spell, -1, c) }
                else spread(cells, 3).forEach { out += Action.Cast(spell, -1, c, "${it.text}") }
            }
            "necrotic-gaze" -> models.filter { it.onTable && it.id != m.id && within(m, it, reach(spell)) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "goetic-portal" -> {
                val cells = goeticPortalCells(m)
                // Taking an adjacent enemy on a base of 32mm or smaller along: it reappears within 1" of the Warlock.
                val carried = enemies.filter { near(m, it) && it.def.baseMm <= 32 }
                if (multiStep) { if (cells.isNotEmpty()) { out += Action.Cast(spell, -1, c); for (e in carried) out += Action.Cast(spell, e.id, c) } }
                else {
                    val picks = spread(cells, 2)
                    picks.forEach { out += Action.Cast(spell, -1, c, "${it.text}") }
                    for (e in carried) for (p in picks) out += Action.Cast(spell, e.id, c, "${p.text}")
                }
            }
            "greedy-hearts" -> if (theftCandidates(m, spell, -1).isNotEmpty()) out += Action.Cast(spell, -1, c)
            "undo-creation" -> undoTargets(m).forEach { out += Action.Cast(spell, -1, c, "${it.text}") }
            "dispassionate-gaze" -> enemies.filter { within(m, it, reach(spell)) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "entropys-arrow" -> if (act.taken == 0) out += Action.Cast(spell, -1, c)
            "fools-reward" -> if (m.def.ranged != null) enemies.filter { within(m, it, reach(spell)) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "coveted-position" -> models.filter { it.onTable && it.id != m.id && within(m, it, reach(spell)) && see(it) &&
                models.none { o -> o.onTable && o.id != m.id && o.id != it.id && near(o, it) } && swapFits(m, it) }.forEach { out += Action.Cast(spell, it.id, c) }
        }
    }
    if (models.any { it.guidedFrom != null }) out.removeAll { c -> c.targetId >= 0 && model(c.targetId).let { it.side != m.side && it.guidedFrom == c.spell } }
    return out
}

/**
 * APP-215: a Goetic Spell of the active model that it cannot cast now, and why: [cost] is its cheapest price and [reason] the sentence shown.
 * A spell is either here or among the casts [offered] (the point ACTION of Burning Inferno counts as offered).
 */
data class BlockedCast(val spell: String, val cost: Int, val reason: String)

/** APP-215: the [BlockedCast]s of [m]. It reads the conditions [castOptions] reads, in its order; [offered] are the casts it can take now. */
fun GameState.castBlocked(m: ModelState, offered: List<Action.Cast> = castOptions(m)): List<BlockedCast> {
    if (act.ended || !m.alive || act.command != null) return emptyList()
    val options by lazy { castOptions(m).mapTo(HashSet()) { it.spell } }
    val can = offered.mapTo(HashSet()) { it.spell }
    val spells = (m.def.abilities + act.borrowed + (if ("craven-vassalage-moloch" in m.def.abilities) listOf("burning-inferno") else emptyList())).distinct()
    return spells.mapNotNull { spell ->
        val costs = castCosts[spell] ?: return@mapNotNull null
        if (spell in can || (spell == "burning-inferno" && infernoPointCosts(m).isNotEmpty())) return@mapNotNull null
        val cost = costs.min()
        val have = spellBlood(m.side, m)
        val reason = when {
            !spellAvailable(m, spell) -> Tr.t("prompt.cast_already")
            !act.freeSpell && cost > have -> {
                val needs = Tr.n(if (paysInBlood(m)) "prompt.cast_needs_blood" else "prompt.cast_needs_sin", cost, "have" to have)
                // Non Pavebo (Court p.17): the friends whose markers this caster cannot spend
                val locked = models.filter { !paysInBlood(m) && it !== m && it.side == m.side && spellUnits(it, m.side) > 0 && spellUnits(it, m.side, m) == 0 }
                if (locked.isEmpty()) needs else needs + " " + Tr.t("prompt.cast_locked", "rule" to Names.rule("Non Pavebo"), "names" to locked.joinToString { name(it) })
            }
            spell in options -> Tr.t("prompt.cast_not_now")
            spell == "left-hand-path" && act.charged -> Tr.t("prompt.cast_after_charge")
            spell == "left-hand-path" && !act.movedOrCharged && !act.dashed -> Tr.t("prompt.cast_after_move")
            spell == "entropys-arrow" && act.taken > 0 -> Tr.t("prompt.cast_first_action")
            spell == "charm-of-acedia" && m.acedia -> Tr.t("prompt.cast_in_effect")
            else -> Tr.t("prompt.cast_no_target")
        }
        BlockedCast(spell, cost, reason)
    }
}

/** The ACTIONS other than Charge, Shoot, Fight and spells that are aimed at an enemy, by the ability or Battlekit that has them: what Rightly Guided can name (campaign, Rulebook p.49). */
internal val AIMED_ACTIONS = mapOf("away-serpents" to "away-serpents", "hold-your-fire" to "hold-your-fire", "voice-of-god" to "voice-of-god", "price-of-greed" to "price-of-greed", "puppet-master" to "puppet-master",
    "devour-the-guilty" to "devour-the-guilty", "day-of-his-wrath" to "day-of-his-wrath", "eye-of-beelzebub" to "overwhelming-gaze", "silvered-tongue" to "ruinous-gospel", "blood-sacrifice" to "sympathetic-exchange", "lash-of-acheron" to "river-of-woe", "deceit-of-beelzebub" to "corrupt-the-earth", "piston-legs" to "grind-to-dust", "astragaloi" to "tempt-fate")

/** MOVE-12: the spells that redeploy a model to a cell; the human seat casts them without one and picks it on the map ([spellMoveCells]). */
val SPELL_MOVES = setOf("left-hand-path", "goetic-portal")

/** MOVE-12: up to 6 of [cells] (best first), at least [gap] cells apart: the destinations the AI weighs. */
private fun spread(cells: List<Pos>, gap: Int): List<Pos> {
    val picks = ArrayList<Pos>()
    for (p in cells) { if (picks.size >= 6) break; if (picks.all { q -> cheb(p, q) >= gap }) picks += p }
    return picks
}

/** Left-Hand Path (Court p.13): every cell the Hunter can be redeployed to, in contact with terrain, within 24" and not touching an enemy; nearest the enemy first. */
internal fun GameState.leftHandPathCells(m: ModelState): List<Pos> {
    val enemies = enemiesOf(m)
    return (0 until board.width).flatMap { x -> (0 until board.height).flatMap { y -> board.levels(x, y) } }.filter { p ->
        walkable(p, m) && !board.dangerous(p) && touchesTerrain(p) && cheb(p, m.pos) in 3..24 && enemies.none { e -> touch(p, m, e) }
    }.sortedWith(compareBy({ p -> enemies.minOfOrNull { e -> cheb(p, e.pos) } ?: 0 }, { it.y }, { it.x }))
}

/** Goetic Portal (Mercenaries p.9): every cell within 6" the Warlock can be redeployed to, on its own level; nearest the enemy first. */
internal fun GameState.goeticPortalCells(m: ModelState): List<Pos> {
    val enemies = enemiesOf(m)
    return (-6..6).flatMap { dx -> (-6..6).flatMap { dy -> board.levels(m.pos.x + dx, m.pos.y + dy) } }.filter { p ->
        p != m.pos && walkable(p, m) && !board.dangerous(p) && standHeight(p, m) == standHeight(m.pos, m)
    }.sortedWith(compareBy({ p -> enemies.minOfOrNull { e -> cheb(p, e.pos) } ?: 0 }, { it.y }, { it.x }))
}

/** MOVE-12: the cells a spell move [c] cast without a cell can land on; empty for any other cast. */
fun GameState.spellMoveCells(m: ModelState, c: Action.Cast): List<Pos> = if (c.cmd.isNotEmpty()) emptyList() else when (c.spell) {
    "left-hand-path" -> leftHandPathCells(m)
    "goetic-portal" -> goeticPortalCells(m)
    else -> emptyList()
}

/** MOVE-12: asks the caster's side for the cell of a spell move cast without one (always on the map for the human seat); the AI's choice is the first cell. */
private fun GameState.pickSpellMove(m: ModelState, a: Action.Cast): Action.Cast? {
    val cells = spellMoveCells(m, a).takeIf { it.isNotEmpty() } ?: return null
    val card = CellCard(m, Names.shown(spellName(a.spell)), Tr.t("card.specials.spell_move_text", "v" to m.def.name), cells, cells.first(), spellMove = true)
    val at = choosers[m.side]?.chooseCell(this, card)?.takeIf { it in cells } ?: cells.first()
    return a.copy(cmd = "${at.text}")
}

/** A Goetic Spell not yet cast this Activation; with a Shroud of Balak, also the one spell it has cast once (Weltschmerz Weave), and nothing once it has been doubled. */
private fun GameState.spellAvailable(m: ModelState, spell: String): Boolean {
    if (act.doubled) return false
    if (spell !in m.spellsCast) return true
    return shroudDoubling(m) && act.castSpells[0] == spell
}
/** Weltschmerz Weave (Shroud of Balak): [m] has cast one spell this Activation and may still cast it a second time. */
fun GameState.shroudDoubling(m: ModelState) = !act.doubled && act.castSpells.size == 1 && data.gearOf(m.def).any { it.id == "shroud-of-balak" }

/** Goetic Portal: where a model taken along lands, next to the Warlock that now stands at its new place and as near its old one as it goes; null when there is no room. */
internal fun GameState.portalSpot(m: ModelState, t: ModelState, oldPos: Pos): Pos? =
    board.neighbors(m.pos).filter { walkable(it, t) && !board.dangerous(it) }.minByOrNull { cheb(it, oldPos) }

/** A spell's name in the data without its bracket: "Necrotic Gaze" of "Necrotic Gaze (Spell, cost 0)". */
private fun GameState.spellName(id: String): String = (data.rules[id]?.name ?: id).substringBefore(" (")

internal fun GameState.doCast(m: ModelState, a0: Action.Cast, rng: Rng) {
    // MOVE-12: the cell is picked before the cost is paid
    val a = if (a0.spell in SPELL_MOVES && a0.cmd.isEmpty()) pickSpellMove(m, a0) ?: return else a0
    if (a.spell in MARKER_ATTACKS) { attackCache(m, a, rng); return }
    if (a.spell in SPECIALS) { doSpecial(m, a, rng); return }
    if (act.freeSpell) { act.freeSpell = false; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.the_spell_costs_no_sin", "rule" to Names.rule("Brand of Moloch"))) }
    else if (!payBlood(a.cost, m.side, m, spellName(a.spell))) return
    m.spellsCast += a.spell
    if (a.spell in castCosts) { if (a.spell in act.castSpells) act.doubled = true; act.castSpells += a.spell }
    showCast(m, a)
    val t = if (a.targetId >= 0) model(a.targetId) else null
    note(Tr.t(if (paysInBlood(m)) "log.specials.casts_blood_markers" else "log.specials.casts_sin_markers", "m" to name(m), "v" to Names.shown(spellName(a.spell)), "cost" to a.cost, "v2" to (if (t != null) " " + Tr.t("log.specials.on", "t" to name(t)) else "")))
    when (a.spell) {
        "charm-of-acedia" -> m.acedia = true
        "dispassionate-gaze" -> {
            // Spell (Cost 1, Sloth p.40): 1 Blood Marker next to the target, 2 if it has already Activated this Turn.
            val n = if (t!!.activated) 2 else 1
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.blood_marker_s_next_to_2", "n" to n, "t" to name(t), "v" to (if (t.activated) " " + Tr.t("log.specials.it_has_already_activated") else ""), "rule" to Names.rule("Dispassionate Gaze")))
            addBlood(t, n, m)
        }
        "entropys-arrow" -> {
            // Spell (Cost 2, Sloth p.40): the Activation ends at once; once every other friendly model has Activated, this one Activates again.
            m.deferred = true; endAct(EndReason.RULE, ActivationEnd.ENTROPYS_ARROW)
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.s_activation_ends_it_will", "m" to name(m), "rule" to Names.rule("Entropy's Arrow")))
        }
        "greedy-hearts" -> stealMarkers(m, a.spell, a.cost, -1)   // RULES-8 (Court p.21)
        "raining-blood" -> {
            // APP-7 G5: the caster's side may pick other enemies within 18" than the nearest (the cmd's pick is the default)
            val auto = a.cmd.split(',').map { it.toInt() }
            val candidates = enemiesOf(m).filter { it.onTable && it.alive && within(m, it, reach("raining-blood")) }
            val ids = choosers[m.side]?.rainingBlood(this, m, auto.size, candidates, auto)
                ?.takeIf { p -> p.size == auto.size && p.distinct().size == p.size && p.all { id -> candidates.any { it.id == id } } } ?: auto
            bloodSpell = a.spell
            for (id in ids) { val e = model(id); if (e.alive) { addBlood(e, 1, m); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.blood_rains_on", "e" to name(e))) } }
            bloodSpell = null
        }
        "call-of-the-flesh" -> { lureCaller = m; endAct(EndReason.RULE, Names.rule("Call of the Flesh")) }
        "uncaring-gluttony" -> { t!!.def = data.model(t.def.key + "+~" + a.cmd).copy(name = t.def.name); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.chews_up_its", "t" to name(t), "v" to data.rule(a.cmd).name)); takeOffTable(t, a.cmd) }
        "necrotic-gaze" -> {
            t!!
            gazeMod(m, t, note = true)
            val dice = testDice(m, actionRoll(m, a)!!.net, false, "NECROTIC GAZE")
            val tdm = taediumSwap(m, "NECROTIC GAZE", dice)
            val rr = successDice(m.side, dice, rng)
            val res = SuccessRoll.classify(rr.sum)
            taediumOutcome(m, tdm, res != RollResult.FAILURE)
            emit("NECROTIC GAZE -> ${t.def.name}", m, t, listOf(successStep("GAZE", dice, rr)), if (res == RollResult.FAILURE) "NOTHING" else "BLOOD", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD, success = true, failed = res == RollResult.FAILURE)
            if (res != RollResult.FAILURE) {
                val before = t.blood
                addBlood(t, if (before == 0) 1 else minOf(6, before * 2) - before, m)
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.blood_markers_on", "t" to name(t), "before" to before, "blood" to t.blood, "rule" to Names.rule("Necrotic Gaze")))
            } else note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.fails", "rule" to Names.rule("Necrotic Gaze")))
        }
        "goetic-portal" -> {
            val to = a.cmdCell(); val (x, y) = to
            val oldPos = m.pos
            m.pos = to
            note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.steps_through_a_to", "m" to name(m), "x" to x, "y" to y, "rule" to Names.rule("Goetic Portal")))
            if (t != null && t.alive && !cannotBeMoved(t)) {
                val spot = portalSpot(m, t, oldPos)
                if (spot != null) { t.pos = spot; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_dragged_through_the_portal", "t" to name(t), "spotX" to spot.x, "spotY" to spot.y)) }
            }
        }
        "left-hand-path" -> { val to = a.cmdCell(); val (x, y) = to; m.pos = to; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.steps_through_the_to", "m" to name(m), "x" to x, "y" to y, "rule" to Names.rule("Left-Hand Path"))) }
        "slavemaster" -> {
            t!!
            val parts = a.cmd.split(':')
            when (parts[0]) {
                "sacrifice" -> { t.status = Status.OUT; note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.is_sacrificed", "t" to name(t))) ; checkElimination() }
                // RULES-36, APP-269 (Court p.9): the Yoke Fiend carries out the whole ACTION; one with a target is the AI's
                "move" -> commanded(m, t, Command.MOVE, "Slavemaster", rng)
                "fight" -> commanded(m, t, Command.FIGHT, "Slavemaster", rng, if (parts.size < 3) null else Action.Fight(parts[1].toInt(), parts[2]))
                "shoot" -> commanded(m, t, Command.SHOOT, "Slavemaster", rng, if (parts.size < 3) null else Action.Shoot(parts[1].toInt(), parts[2]))
            }
            endIfFallen(m)
        }
        "exquisite-pain" -> addBlood(t!!, a.cost, m)
        "what-is-yours-is-mine" -> stealMarkers(m, a.spell, a.cost, t!!.id)   // RULES-8 (Court p.29)
        "coveted-position" -> {
            if (swapFits(m, t!!)) { val p = m.at; m.at = t.at; t.at = p }
            else note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.cannot_change_places", "m" to name(m), "t" to name(t), "rule" to Names.rule("Coveted Position")))
        }
        "light-of-samael" -> {
            t!!
            applyHazardInjury(t, 0, rng, Tr.t("card.specials.is_struck_by_the", "rule" to Names.rule("Light of Samael")))
            // SIM-33: a forced move straight away from the caster, even if it is Down (Court p.17), through forcedPath
            if (t.alive && t.onTable && !over && t.def.baseMm <= 40 && !cannotBeMoved(t)) driveBack(t, m, d6(m.side, rng), rng)
            checkElimination()
        }
        "undo-creation" -> {
            // Spell (Cost 3, Wrath p.37): the terrain piece gains DANGEROUS TERRAIN (FIRE) for the rest of the game.
            val spot = a.cmdCell()
            val piece = undoPieces().firstOrNull { spot in it }
            if (piece != null) { board = board.withFire(piece); note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.the_terrain_at_cells_is", "spotX" to spot.x, "spotY" to spot.y, "size" to piece.size, "rule" to Names.rule("Undo Creation"))) }
        }
        "fools-reward" -> {
            t!!
            // Spell (Cost 1): a FLAMETHROWER, SHRAPNEL Ranged Attack at 8". A target left standing may fill its pockets (+10 ducats for its side, 15, 20...): the caster then attacks again.
            var n = 0
            while (!over) {
                resolveAttack(m, data.weapon("fools-reward-attack"), t, rng)
                if (!t.alive || over) break
                val gain = 10 + 5 * n
                if (choosers[t.side]?.fillPockets(this, t, gain) != true) break
                pocketed[t.side] += gain; n++
                note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.fills_its_pockets_ducats_for", "t" to name(t), "gain" to gain, "v" to (if (t.side == 0) "A" else "B"), "v2" to pocketed[t.side]))
            }
            checkElimination()
        }
        "burning-inferno" -> {
            val w = data.weapon(INFERNO_ATTACK)
            val at = infernoPoint(a)
            infernoCost = a.cost
            // A BLAST, FIRE, SCATTER Ranged Attack whose radius is the Sin Markers paid: the target and everything the blast reaches
            // (friends included) take a full Injury Roll with the weapon's keywords, so FIRE adds its extra Blood Marker to each of them.
            // RULES-15: like any BLAST that is not a Grenade it may target a visible point instead (Rulebook p.24); then no model is the target.
            try {
                if (at != null) {
                    note(Tr.t("log.attacks.aims_at_a_point_on", "m" to name(m), "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "atX" to at.x, "atY" to at.y, "v" to inch(toPoint(m, at)), "v2" to (if (w.range != null) " " + Tr.t("log.attacks.of", "range" to w.range) else "")))
                    blastAtPoint(m, at, w, a.cost, rng)
                } else blast(m, w, t!!, a.cost, rng)
            } finally { infernoCost = 0 }
            checkElimination()
        }
    }
}

/** What an enemy's Warband Entry offers a Pyrite Mirror Pavise (Mocking Reflection): its ACTIONS from abilities, Goetic Powers included, never Battlekit. */
private val BORROWABLE = setOf("aim", "god-is-with-us", "arise-and-be-healed", "away-serpents", "blessed-psalm", "hold-your-fire", "set-mine", "fortify")
/** Brand of Moloch: the cost of the dearest Goetic Spell the model could cast for free that its Sin Markers cannot pay for now (0 if none). */
fun GameState.freeSpellGain(m: ModelState): Int =
    (m.def.abilities + act.borrowed).filter { it !in m.spellsCast }.mapNotNull { castCosts[it]?.max() }.filter { it > spellBlood(m.side, m) }.maxOrNull() ?: 0
private fun GameState.mockable(e: ModelState): Set<String> = e.def.abilities.filter { it in BORROWABLE || it in castCosts }.toSet()

/** SIM-19: the log line of a marker-removal ACTION, the marker lock when it kept Blood Markers on, and Virtuous Rewards (Tabot) when anything came off. */
private fun GameState.healed(m: ModelState, t: ModelState, r: MarkersRemoved, verb: String) {
    if (r.locked) note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.the_blood_markers_cannot_be", "v" to markerLock(t), "t" to name(t)))
    if (r.total > 0) { note("${name(m)} $verb ${name(t)}: ${r.describe()}"); virtuousRewards(m) }
}

/**
 * Coveted Position (Court p.29): whether [m] and [t] can each stand with the centre of its base where the other's is. A wall, Impassable terrain or another model
 * in the way leaves both where they are. It redeploys them, which is not a move (Rulebook p.15), so a Down model and one that cannot be forced to move are swapped too.
 */
internal fun GameState.swapFits(m: ModelState, t: ModelState): Boolean {
    val mine = m.at
    val other = t.at
    try {
        m.at = other; t.at = mine
        return listOf(m, t).all { standsClear(it) && !overlapsModel(it) }
    } finally { m.at = mine; t.at = other }
}

/**
 * CONSUMABLE Equipment whose own text has it used as the model is deployed or, with no moment named, works all game (Stolen Sentimentality, Court p.23:
 * our reading, RULES-11); the simulator applies it from then on. AMMUNITION is the same (Rulebook p.24).
 */
internal val USED_AT_DEPLOYMENT = setOf("hashashin-leaf", "elixir-of-al-khidr", "holy-smoke", "holy-water-of-lalibela", "sacrificial-lamb", "stolen-sentimentality")

/**
 * Uncaring Gluttony (Court p.33): a CONSUMABLE already used in this game cannot be picked, nor a DEPLOYABLE more than 1" away from the model
 * (one not set up yet is still with it).
 */
internal fun GameState.gluttonyCanPick(t: ModelState, id: String): Boolean {
    val tags = data.rule(id).tags
    if (id == SANCTUM && SANCTUM in t.usedUp) return false   // once deployed the model no longer carries it (Rulebook p.67)
    if (id == "trench-companion" || id.startsWith("companion-")) return false   // on the battlefield it is a model, not Battlekit (Rulebook p.74)
    if ("CONSUMABLE" in tags) {
        if ("AMMUNITION" in tags || id in USED_AT_DEPLOYMENT) return false
        // the Shark Tooth Talisman's use is recorded under the name of what it does
        if (id in t.usedUp || (id == "shark-tooth-talisman" && "blood-frenzy" in t.usedUp)) return false
    }
    if ("DEPLOYABLE" in tags) {
        val cells = setUpCells(t, id)
        if (cells != null && cells.none { toCell(t, it) <= 1 + Geometry.EPS }) return false
    }
    return true
}

/** The Altar [t] carried, if it is on the table. */
internal fun GameState.altarOf(t: ModelState): GameState.Altar? = altars.firstOrNull { it.carrier === t && it.placed }

/** Where the DEPLOYABLE [id] of [t] stands on the table; null while it is still carried. */
internal fun GameState.setUpCells(t: ModelState, id: String): Set<Pos>? = when {
    id.startsWith("altar-of-torment") -> altarOf(t)?.cells
    id == "anqa-guard" -> anqaGuards[t.id]
    else -> null
}

/**
 * RULES-12: a chewed DEPLOYABLE is "unusable for the rest of the game" (Court p.33). Read as: a piece already set up leaves the table, with any Markers
 * next to an Altar; one still carried is only gone from the model's kit.
 */
private fun GameState.takeOffTable(t: ModelState, id: String) {
    val cells = setUpCells(t, id) ?: return
    if (id == "anqa-guard") anqaGuards.remove(t.id)
    else altarOf(t)?.let { al ->
        altars.remove(al)
        t.sinLost += al.spent   // the game result counts the Sin Markers spent from the Altars still standing (Simulator)
    }
    board = board.withoutPieces(cells)
    note(tc.engine.play.LogText.DETAIL + Tr.t("log.specials.chewed_piece_gone", "t" to name(t), "v" to Names.rule(data.rule(id).name)))
}
