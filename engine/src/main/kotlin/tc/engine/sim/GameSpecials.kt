package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import tc.engine.sim.GameState.Mine

// GameState, part: special ACTIONs and spells (what a model may cast or use, their labels and costs, Undo Creation pieces, Rend the World, Lotus Eater, doSpecial and doCast). See docs/agent-reference.md, "sim/ file layout".

/** The `what` of two choices the player's prompt words its own way: ids, never translated (APP-64). */
const val BLACK_SERENADE_DASH = "Black Serenade (Horn of Luxuria): RISKY DASH"
const val INFERNAL_MINE = "Infernal Mine"

// ---------- Cast Spell ACTION ----------
/** Spells that need a Cast Spell ACTION, with the Blood Marker costs the caster may choose from. */
private val castCosts = mapOf(
    "light-of-samael" to listOf(2), "exquisite-pain" to listOf(1, 2, 3), "what-is-yours-is-mine" to listOf(1, 2, 3),
    "burning-inferno" to listOf(1, 2, 3), "charm-of-acedia" to listOf(1), "coveted-position" to listOf(2),
    "slavemaster" to listOf(1), "uncaring-gluttony" to listOf(2), "call-of-the-flesh" to listOf(2), "left-hand-path" to listOf(2),
    "undo-creation" to listOf(3), "dispassionate-gaze" to listOf(1), "entropys-arrow" to listOf(2), "raining-blood" to listOf(1, 2, 3), "necrotic-gaze" to listOf(0), "goetic-portal" to listOf(2), "greedy-hearts" to listOf(1), "fools-reward" to listOf(1),
)

private fun GameState.touchesTerrain(p: Pos) = (board.neighbors(p) + p).any { board.at(it).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL || t == Terrain.DIFFICULT || t == Terrain.DANGEROUS } }

/** Hide / Fade: in contact with a terrain piece at least ½" high: an obstacle, a wall, or ground that rises beside the model. */
private fun GameState.hidingSpot(m: ModelState) = (board.neighbors(m.pos) + m.pos).any { p ->
    board.at(p).let { t -> t == Terrain.COVER || t == Terrain.BLOCKER || t == Terrain.WALL } || board.heightAt(p) > board.heightAt(m.pos) }

/** Short description of a Cast option for menus and logs. */
fun GameState.castLabel(c: Action.Cast): String {
    val spell = (data.rules[c.spell]?.name ?: c.spell.replace('-', ' ')).substringBefore(" (")   // "treat" has no rule of its own
    val t = if (c.targetId >= 0) model(c.targetId) else null
    return when (c.spell) {
        "slavemaster" -> {
            val parts = c.cmd.split(':')
            when (parts[0]) {
                "sacrifice" -> "$spell: sacrifice ${t!!.def.name}"
                "move" -> "$spell: ${t!!.def.name} moves"
                else -> "$spell: ${t!!.def.name} ${if (parts[0] == "fight") "fights" else "shoots"} ${model(parts[1].toInt()).def.name}"
            }
        }
        "uncaring-gluttony" -> "$spell: ${t!!.def.name} loses ${data.rule(c.cmd).name}"
        "left-hand-path" -> "$spell to ${c.cmd}"
        "raining-blood" -> "$spell: 1 Blood Marker on each of ${c.cost} enemies"
        "necrotic-gaze" -> "Necrotic Gaze - ${t!!.def.name}"
        "goetic-portal" -> "Goetic Portal to ${c.cmd.substringBefore(':')}${if (t != null) ", taking ${t.def.name}" else ""}"
        "torture" -> "Torture ACTION - ${t!!.def.name}"
        "tempt-fate" -> "Tempt Fate ACTION (Astrágaloi) - ${t!!.def.name}"
        "wrack" -> "Wrack with Pain ACTION (Altar of Torment)"
        "submit" -> "Submit ACTION - placed on the Altar of Torment"
        "hold-your-fire" -> "Hold Your Fire! - ${t!!.def.name} must activate next"
        "god-is-with-us" -> "God is With Us! - blessing for ${if (t!!.id == active?.id) "self" else t.def.name}"
        "treat" -> "Treat ACTION - ${if (c.cmd == "stand") "stand up" else "remove a Blood Marker from"} ${if (t!!.id == active?.id) "self" else t.def.name}"
        "arise-and-be-healed" -> "Arise and be Healed! - ${if (t!!.id == active?.id) "self" else t.def.name}"
        "away-serpents" -> "Away Serpents! - ${t!!.def.name} must crawl"
        "blessed-psalm" -> "Blessed Psalm - a Blessing Marker for ${t!!.def.name}"
        "speak-a-blessing" -> "Speak a Blessing - ${t!!.def.name}"
        "infanticide" -> "Infanticide ACTION (Brand of Moloch) - ${t!!.def.name} is taken Out of Action, the next Goetic Spell is free"
        "mocking-reflection" -> "Mocking Reflection ACTION - borrow ${t!!.def.name}'s ACTIONS"
        "greedy-hearts" -> "$spell: take the markers of models within 3\" above the Weregild Threshold"
        "fools-reward" -> "$spell: a flamethrower blast at ${t!!.def.name}"
        "lotus-eater" -> "Lotus Eater (Flower of Lytos): ${t!!.def.name} must charge toward this model"
        "unsummon" -> "Unsummon (Iscariot's Rope): take this model Out of Action"
        "ammunition-sacrament" -> "Ammunition Sacrament ACTION - ${t!!.def.name}: ${SACRAMENTS[c.cmd]}"
        "divine-judgement" -> "Divine Judgement ACTION: an 18\" FIRE attack at ${t!!.def.name} (no Line of Sight needed)"
        "hellfire-spit" -> "Hellfire Spit ACTION: a flamethrower blast at ${t!!.def.name}"
        "undo-creation" -> "$spell: set the terrain piece at ${c.cmd} ablaze"
        "dispassionate-gaze" -> "$spell: ${if (t!!.activated) 2 else 1} Blood Marker(s) next to ${t.def.name}"
        "entropys-arrow" -> "$spell: end this Activation, Activate again after the others"
        "set-mine" -> "Set Mine ACTION"
        "devour-the-guilty" -> "Devour the Guilty - ${t!!.def.name}${if (t.side == active?.side) " (friend)" else " (risky)"}"
        "purge" -> "Purge ACTION - release ${(active?.devoured)?.def?.name ?: "the devoured model"}"
        "elemental-change" -> "Elemental Change: ${c.cmd}"
        "ilm-al-mizan" -> "Ilm-al-Mizan: heal ${t!!.def.name}"
        "day-of-his-wrath" -> "Day of His Wrath ACTION - ${t!!.def.name}"
        "purifying-rite" -> "Purifying Rite ACTION - a Blessing Marker to ${t!!.def.name}"
        "loudspeakers" -> "Loudspeakers ACTION: friends within 8\" surge 3\" toward the enemy"
        "gift-of-the-sacrament" -> "Gift of the Sacrament ACTION - ${if (t!!.id == active?.id) "self" else t.def.name}"
        "laying-on-of-hands" -> "Laying on of Hands ACTION - ${if (t!!.id == active?.id) "self" else t.def.name}"
        "enforced-orthodoxy" -> "Enforced Orthodoxy ACTION: Down friends within 8\" stand up"
        "detonate" -> "Detonate ACTION (Martyrdom Device)"
        "hide", "fade" -> "${if (c.spell == "hide") "Hide" else "Fade"} ACTION: enemies cannot target this model"
        "price-of-greed" -> "Price of Greed ACTION - ${t!!.def.name}"
        "puppet-master" -> "Puppet Master ACTION - move ${t!!.def.name}"
        "burst" -> "Burst ACTION (Bolgias Gut)"
        "detonate-infernal" -> "Detonate ACTION (Infernal Mine)"
        "hegemons-will" -> c.cmd.split(':').let { p -> "Command Bereaved ACTION - ${t!!.def.name} " + when (p[0]) {
            "move" -> "moves"; "charge" -> "charges ${model(p[1].toInt()).def.name}"
            "fight" -> "fights ${model(p[1].toInt()).def.name}"; else -> "shoots ${model(p[1].toInt()).def.name} (${data.weapon(p[2]).name})" } }
        "trigger-mine" -> "Trigger ACTION (Sarcophagus Mine): detonate"
        "voice-of-god" -> "Voice of God ACTION - ${t!!.def.name} is Activated next"
        "othismos" -> "Othismos ACTION - push ${t!!.def.name}"
        "combat-deployment" -> "Combat Deployment ACTION (Anqa Guard)"
        "detonate-charges" -> "Detonate the hidden Explosive Charges" + (hiddenCharges.getOrNull(c.cmd.toInt())?.cells?.minWithOrNull(compareBy({ it.y }, { it.x }))?.let { " at ${it.x},${it.y}" } ?: "")
        FAITHFUL_SWITCH -> "${if (jointTeam != null) "Fireteam" else "Faithful Followers"}: switch to ${t!!.def.name}"
        "cloud-of-gas" -> "Shoot: Cloud of Gas (Gas Censer): every other model within 6\" is hit"
        "grind-to-dust" -> "Grind to Dust ACTION - ${t!!.def.name}"
        "school-of-medicine" -> "School of Medicine ACTION - ${if (c.cmd == "stand") "stand up" else if (t!!.infection > 0) "remove 1 Infection Marker from" else "remove 2 Blood Markers from"} ${if (t!!.id == active?.id) "self" else t.def.name}"
        else -> spell + (if (t != null) " on ${t.def.name}" else "")
    }
}

internal val SACRAMENTS = mapOf("guided" to "Bullet of the Guided Path (IGNORE COVER, IGNORE LONG RANGE)", "wrath" to "Cartridge of his Wrath (BLAST 2\", SHRAPNEL)", "echo" to "Echo of his Word (+1 INJURY DICE)")
private val SPECIALS = setOf("voice-of-god", "othismos", "combat-deployment", "detonate-charges", "hegemons-will", "burst", "detonate-infernal", "puppet-master", "hide", "fade", "price-of-greed", "trigger-mine", "cloud-of-gas", "grind-to-dust", "ammunition-sacrament", "divine-judgement", "gift-of-the-sacrament", "day-of-his-wrath", "purifying-rite", "loudspeakers", "laying-on-of-hands", "enforced-orthodoxy", "detonate", "devour-the-guilty", "purge", "battering-ram", "wind-amulet", "ilm-al-mizan", "school-of-medicine", "elemental-change", "torture", "break-vessel", "tempt-fate", "wrack", "submit", "aim", "god-is-with-us", "hold-your-fire", "treat", "set-mine", "fortify", "arise-and-be-healed", "away-serpents", "blessed-psalm", "speak-a-blessing", "infanticide", "mocking-reflection", "rend-the-world", "lotus-eater", "unsummon", "hellfire-spit")

/** The terrain piece (up to 8" x 8") the model is in contact with, if any. */
private fun GameState.terrainPiece(p: Pos): Set<Pos>? {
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
    !act.fought && !act.shotNonAssault && m.status == Status.ACTIVE && data.weaponsOf(m.def).any { it.id == "spear-of-apollyon" } && friendlySin(m) > 0

/**
 * Why the active model `m` cannot take Rend the World at the point `at` (null when it can). Court p.38: "a straight line 1mm wide and up to 12" long
 * from the model ... to a point on the battlefield, on a terrain piece or a model's base that is also in its Line of Sight". A point is a cell centre;
 * a model standing there is seen as a model. SIM-10.
 */
fun GameState.rendReason(m: ModelState, at: Pos): String? {
    if (m.id != active?.id || !canRend(m)) return "Rend the World cannot be taken now"
    if (!board.inBounds(at)) return "off the table"
    if (at == m.pos) return "the model's own position"
    val there = baseAt(Pt.centreOf(at)) { it.alive && it.id != m.id }
    if (there != null) {
        if (!within(m, there, 12)) return "out of range (more than 12\")"
        if (!sees(m, there)) return "no Line of Sight"
        return null
    }
    if (toPoint(m, at) > 12 + Geometry.EPS) return "out of range (more than 12\")"
    if (!seesPoint(m, at)) return "no Line of Sight"
    return null
}

/** Whether Rend the World with `n` Sin Markers at `at` is legal now ([rendReason]; 1 to the Sin on the warband, the models touched and 6). */
fun GameState.canRendAt(m: ModelState, at: Pos, n: Int): Boolean =
    rendReason(m, at) == null && n in 1..minOf(friendlySin(m), lineTouches(m, at).size, 6)

/** The Rend the World ACTION at `at` with `n` Sin Markers, as [legalActions] lists it when an enemy stands there. */
fun GameState.rendAction(m: ModelState, at: Pos, n: Int): Action.Cast {
    val e = baseAt(Pt.centreOf(at)) { it.alive && it.side != m.side }
    return Action.Cast("rend-the-world", e?.id ?: -1, 0, "${at.x},${at.y}:$n")
}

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
        for (e in enemiesOf(m).filter { within(m, it, 12) && sees(m, it) && !envyBlocks(m, it) }) out += Action.Cast("lotus-eater", e.id, 0)
    // Hellfire Spit ACTION (Wrath, p.36): an ability, not a weapon. A Pit Locust with 2 or more Sin Markers next to it makes a Ranged Attack at 4" (ASSAULT, FIRE, FLAMETHROWER).
    // Ammunition Sacrament (Mendelist Ammo Monk): a friend within 1" in sight, one of three Sacraments
    if ("ammunition-sacrament" in m.def.abilities) alliesOf(m).filter { it.onTable && near(it, m) && sees(m, it) }.forEach { f -> for (k in listOf("guided", "wrath", "echo")) out += Action.Cast("ammunition-sacrament", f.id, 0, k) }
    // Divine Judgement (Witchburner): no Line of Sight needed; not while engaged, as for any Ranged Attack without ASSAULT
    if ("divine-judgement" in m.def.abilities && m.status == Status.ACTIVE && !act.shot && enemiesOf(m).none { near(it, m) })
        for (e in enemiesOf(m).filter { it.onTable && it.id != m.avoidId && within(m, it, DIVINE_JUDGEMENT.range!!) }) out += Action.Cast("divine-judgement", e.id, 0)
    if ("hellfire-spit" in m.def.abilities && m.sin >= 2 && m.status == Status.ACTIVE && !act.shot && enemiesOf(m).none { near(it, m) })
        for (e in enemiesOf(m).filter { it.id != m.avoidId && within(m, it, HELLFIRE_SPIT.range!!) && sees(m, it) }) out += Action.Cast("hellfire-spit", e.id, 0)
    // Iscariot's Rope (Sloth, p.41): Unsummon, between ACTIONS.
    if (m.status != Status.OUT && "iscariots-rope" !in m.usedUp && data.gearOf(m.def).any { it.id == "iscariots-rope" }) out += Action.Cast("unsummon", -1, 0)
    // Spear of Apollyon (Wrath, p.38): Rend the World ACTION instead of a Fight ACTION, at an enemy in Line of Sight within 12" (listed for the AI and the
    // action list; any other point is checked by canRendAt, SIM-10).
    if (canRend(m)) {
        val sin = friendlySin(m)
        for (e in enemiesOf(m).filter { within(m, it, 12) && sees(m, it) })
            for (n in 1..minOf(sin, lineTouches(m, e.pos).size, 6)) out += Action.Cast("rend-the-world", e.id, 0, "${e.pos.x},${e.pos.y}:$n")
    }
    if ("aim" in ab && !act.aimed) add("aim")
    if ("god-is-with-us" in ab) (alliesOf(m) + m).filter { it.status != Status.OUT && within(it, m, 6) && it.blessing < 6 }.forEach { add("god-is-with-us", it.id) }
    if (data.gearOf(m.def).any { it.id == "book-of-battle-prayers" }) alliesOf(m).filter { it.onTable && within(it, m, 12) && it.blessing < 6 }.forEach { add("speak-a-blessing", it.id) }
    if ("arise-and-be-healed" in ab) (alliesOf(m) + m).filter { it.onTable && within(it, m, 3) && (canLoseMarkers(it, MarkerKinds.MIX) || (it.status == Status.DOWN && it.id != m.id)) }.forEach { add("arise-and-be-healed", it.id) }
    if ("away-serpents" in ab) enemiesOf(m).filter { it.onTable && it.status == Status.ACTIVE && within(it, m, 12) }.forEach { add("away-serpents", it.id) }
    if ("blessed-psalm" in ab && m.blessing > 0) alliesOf(m).filter { it.onTable && within(it, m, 6) && it.blessing < 6 }.forEach { add("blessed-psalm", it.id) }
    if ("hold-your-fire" in ab) enemiesOf(m).filter { !it.activated && sees(m, it) }.forEach { add("hold-your-fire", it.id) }
    if (data.gearOf(m.def).any { "MEDI-KIT" in it.tags }) for (f in (alliesOf(m) + m).filter { near(it, m) }) {
        if (f.blood > 0) add("treat", f.id, "blood")
        if (f.status == Status.DOWN && f.id != m.id) add("treat", f.id, "stand")
    }
    if ("set-mine" in ab) terrainPiece(m.pos)?.let { piece -> if (mines.none { it.cells == piece }) add("set-mine") }
    if ("fortify" in ab && !m.fortified) add("fortify")
    if ("living-battering-ram" in ab && act.charged && ramTargets(m).isNotEmpty()) add("battering-ram")
    if (data.gearOf(m.def).any { "WIND AMULET" in it.tags } && "wind-amulet" !in m.usedUp && !act.movedOrCharged && !act.dashed && !act.shot && !act.fought) add("wind-amulet")
    // 'Ilm al-Mizan (Al-inbiq Kit, Sultanate p.8): not within 1" of an enemy; a friendly ARTIFICIAL model within 6" in Line of Sight may stand up and lose up to D3 Blood and/or Infection Markers.
    if (data.gearOf(m.def).any { "AL-INBIQ" in it.tags } && enemiesOf(m).none { it.onTable && near(it, m) })
        for (f in alliesOf(m).filter { "ARTIFICIAL" in it.def.keywords && it.onTable && (canLoseMarkers(it, MarkerKinds.MIX) || it.status == Status.DOWN) && within(it, m, 6) && sees(m, it) }) add("ilm-al-mizan", f.id)
    // School of Medicine (Secrets of the House of Wisdom, Sultanate p.22): a Success Roll with +1 DICE; 2 Blood Markers or 1 Infection Marker off, or a Down friend stands up, within 1".
    if (hasKit(m, "secret-medicine")) for (f in (alliesOf(m) + m).filter { it.onTable && near(it, m) }) {
        if (canLoseMarkers(f, MarkerKinds.ONE_KIND)) add("school-of-medicine", f.id, "blood")
        if (f.status == Status.DOWN && f.id != m.id) add("school-of-medicine", f.id, "stand")
    }
    // SIM-2, Trench Pilgrims: Laying on of Hands (War Prophet), Enforced Orthodoxy (Castigator), Detonate (Martyrdom Device)
    // Gift of the Sacrament (Lazarist Prophet, Procession p.20): as Laying on of Hands, but 1 BLOOD or 1 INFECTION MARKER (3 of one kind on a Critical Success)
    if ("gift-of-the-sacrament" in ab) (alliesOf(m) + m).filter { it.onTable && canLoseMarkers(it, MarkerKinds.ONE_KIND) && within(it, m, 6) }.forEach { add("gift-of-the-sacrament", it.id) }
    if ("laying-on-of-hands" in ab && "day-of-his-wrath" !in ab) (alliesOf(m) + m).filter { it.onTable && it.blood > 0 && within(it, m, 6) }.forEach { add("laying-on-of-hands", it.id) }
    if ("enforced-orthodoxy" in ab && orthodoxyTargets(m).isNotEmpty()) add("enforced-orthodoxy")
    if ("loudspeakers" in ab && loudspeakerTargets(m).isNotEmpty()) add("loudspeakers")
    // SIM-4, Cavalcade of the Tenth Plague: Day of His Wrath (War Prophet), Purifying Rite (Hyssop Weave)
    if ("day-of-his-wrath" in ab) enemiesOf(m).filter { it.onTable && within(m, it, 3) }.forEach { add("day-of-his-wrath", it.id) }
    if (hasKit(m, "hyssop-weave") && m.blessing > 0) alliesOf(m).filter { it.onTable && "PILGRIM" in it.def.keywords && within(m, it, 6) && sees(m, it) }.forEach { add("purifying-rite", it.id) }
    if (data.gearOf(m.def).any { it.id == "martyrdom-device" } && "martyrdom-device" !in m.usedUp && m.onTable) add("detonate")
    // SIM-15, Heretic Legions and Naval Raiders: Hide (Death Commando), Fade (Abyssal Commando), Price of Greed (Knights of Avarice Heretic Priest), Trigger (Sarcophagus Mine)
    if ("hide" in ab && !m.hidden && hidingSpot(m)) add("hide")
    if ("fade" in ab && !m.hidden && (hidingSpot(m) || (board.neighbors(m.pos) + m.pos).any { water(it) })) add("fade")
    if ("bolgias-gut" in ab && m.status == Status.ACTIVE) add("burst")
    // SIM-12: Voice of God (Observer), Othismos (Iron Wall Kalkan), Combat Deployment (Anqa Guard), hidden Explosive Charges
    if ("voice-of-god" in ab) models.filter { it !== m && it.alive && it.onTable && !it.activated && it !== pairWaiting }.forEach { add("voice-of-god", it.id) }
    othismosTarget(m)?.let { add("othismos", it.id) }
    if (hasKit(m, "anqa-guard") && "anqa-guard" !in m.usedUp && guardSpots(m).isNotEmpty()) add("combat-deployment")
    if (act.taken == 0 && !act.movedOrCharged && !act.dashed) for ((i, c) in hiddenCharges.withIndex()) if (c.side == m.side) add("detonate-charges", -1, i.toString())
    if (!act.shot && infernalMarks.any { it.owner == m.id }) add("detonate-infernal")
    out += commands(m)
    if ("puppet-master" in ab) (alliesOf(m) + enemiesOf(m)).filter { it !== m && it.alive && it.onTable && within(m, it, 12) && sees(m, it) }.forEach { add("puppet-master", it.id) }
    if ("price-of-greed" in ab) enemiesOf(m).filter { it.onTable && within(m, it, 12) && sees(m, it) }.forEach { add("price-of-greed", it.id) }
    if (hasKit(m, "sarcophagus-mine") && "sarcophagus-mine" !in m.usedUp && m.onTable) add("trigger-mine")
    // Saint Methodius Anchorite kit (Trench Pilgrims pp.16-17): Gas Censer, Cloud of Gas (a Shoot ACTION); Piston Legs, Grind to Dust ACTION
    if (m.def.weapons.contains("gas-censer") && m.onTable && !act.shot && !act.charged && !act.fought && !act.heavyShot && enemiesOf(m).none { it.onTable && near(it, m) } && cloudVictims(m).isNotEmpty()) add("cloud-of-gas")
    if (hasKit(m, "piston-legs") && !act.fought && m.status == Status.ACTIVE) enemiesOf(m).filter { it.onTable && it.status == Status.DOWN && near(m, it) && it.def.baseMm <= 32 }.forEach { add("grind-to-dust", it.id) }
    if ("elemental-change" in ab && m.element != null) listOf("FIRE", "GAS", "SHRAPNEL").filter { it != m.element }.forEach { add("elemental-change", -1, it) }
    if (!act.fought && data.weaponsOf(m.def).any { it.id == "torture-instrument" } && ("DEMONIC" in m.def.keywords || "mutual-satisfaction" in m.def.abilities))
        alliesOf(m).filter { near(it, m) && "DEMONIC" !in it.def.keywords && it.status == Status.ACTIVE }.forEach { add("torture", it.id) }
    if (data.gearOf(m.def).any { it.id == "chthonic-vessel" } && "chthonic-vessel" !in m.usedUp) add("break-vessel")
    // Altar of Torment: a DEMONIC model (or a Wretched with Mutual Satisfaction) within 1" of an Altar holding a Tortured model may Wrack it with Pain; a Wretched may Submit to an empty one.
    for ((i, al) in altars.withIndex()) if (al.owner == m.side && nearAltar(m, al) && m.status == Status.ACTIVE) {
        if (al.tortured && ("DEMONIC" in m.def.keywords || "mutual-satisfaction" in m.def.abilities)) add("wrack", -1, i.toString())
        if (!al.tortured && m.def.id.startsWith("wretched")) add("submit", -1, i.toString())
    }
    if (data.gearOf(m.def).any { it.id == "astragaloi" } && "astragaloi" !in m.usedUp) enemiesOf(m).filter { it.onTable && within(m, it, 6) }.forEach { add("tempt-fate", it.id) }
    if ("devour-the-guilty" in ab && m.devoured == null && !m.inside) models.filter { it.onTable && it.id != m.id && it.id != act.purged && near(it, m) && it.def.baseMm <= 40 && it.devoured == null }.forEach { add("devour-the-guilty", it.id) }
    if ("purge" in ab && m.devoured != null && releaseSpot(m, m.devoured!!) != null) add("purge")
    return out
}

/**
 * Loudspeakers (War Prophet, Trench Pilgrims): each friendly model within 8" that is standing, not already within 1" of an enemy, and sees an enemy, with
 * the nearest enemy it sees (the one it must end as close as possible to).
 */
fun GameState.loudspeakerTargets(m: ModelState): List<Pair<ModelState, ModelState>> =
    alliesOf(m).filter { it.onTable && it.status == Status.ACTIVE && within(it, m, 8) && enemiesOf(it).none { e -> near(e, it) } }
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
            val next = board.neighbors(f.pos).filter { n -> board.passable(n) && !crowded(n, f) && fits(n, f) && !climbs(f.pos, n) && !falls(f.pos, n) && cheb(n, e.pos) < here }
                .minWithOrNull(compareBy({ cheb(it, e.pos) }, { Math.abs(it.x - e.pos.x) + Math.abs(it.y - e.pos.y) })) ?: break
            if (!forcedStep(f, next, rng)) break
            moved++
        }
        if (moved > 0) note("  Loudspeakers: ${name(f)} surges $moved\" toward ${name(e)}")
        if (f.alive && near(f, e)) { f.chargedThisTurn = true; note("  ${name(f)} is within 1\" of ${name(e)}: it counts as charging") }
    }
}

/** Enforced Orthodoxy (Castigator, Trench Pilgrims): the friendly models within 8" that are Down. */
internal fun GameState.orthodoxyTargets(m: ModelState) = alliesOf(m).filter { it.onTable && it.status == Status.DOWN && within(it, m, 8) }

/**
 * Sarcophagus Mine, Trigger ACTION (Trench Ghosts, Heretic Legions p.14): the mine detonates and cannot be used again; every other model within 3" of the
 * bearer and in its Line of Sight is hit by a SHRAPNEL Ranged Attack (+1 INJURY DICE within 1"); the bearer is then taken Out of Action.
 */
internal fun GameState.detonateMine(b: ModelState, rng: Rng) {
    b.usedUp += "sarcophagus-mine"
    note("${name(b)} triggers its Sarcophagus Mine")
    offTurn(OffTurn.MINE) { for ((v, extra) in detonateVictims(b)) if (!over && v.alive) resolveAttack(b, MARTYRDOM_BLAST[extra], v, rng, skipHit = true) }
    if (!over && b.alive) {
        b.status = Status.OUT
        if (scenario.vpPerTenDucatsTaken) vp[1 - b.side] += (cost(b) + 9) / 10
        note("  ${name(b)} is taken Out of Action by its own mine")
        if (b.id == active?.id) endAct(EndReason.OUT_OF_ACTION)
        checkElimination()
    }
}

/** Bolgias Gut (Grail Thrall, Black Grail p.13): every other model within 3" in Line of Sight is hit by [GUT_BURST]; the Thrall is then Out of Action. */
internal fun GameState.burstGut(b: ModelState, rng: Rng) {
    note("${name(b)} bursts (Bolgias Gut)")
    offTurn(OffTurn.MINE) { for ((v, _) in detonateVictims(b)) if (!over && v.alive) resolveAttack(b, GUT_BURST, v, rng, skipHit = true) }
    if (!over && b.alive) {
        b.status = Status.OUT
        if (scenario.vpPerTenDucatsTaken) vp[1 - b.side] += (cost(b) + 9) / 10
        note("  ${name(b)} is taken Out of Action by its own burst")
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
        val what = if (gut) "Bolgias Gut" else "Sarcophagus Mine"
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
    note("The Infernal Mine of ${name(hag)} explodes at ${mk.pos.x},${mk.pos.y}")
    // "resolve it as an Infernal Bomb": no target and no scatter now, so no Infernal Strike; Duck and Mighty Explosion are measured from the marker
    blastLanding = mk.pos; blastPoint = Pt.centreOf(mk.pos)
    try { offTurn(OffTurn.MINE) { for ((v, _) in blastHits(mk.pos, blastRadius(w), hag)) if (!over && v.alive) resolveAttack(hag, w, v, rng, skipHit = true) } } finally { blastLanding = null; blastPoint = null }
}

/** Infernal Mine: after scatter, [a]'s Infernal Bomb at [at] may be left as a marker (one per Sea Hag). True when it was left there. */
internal fun GameState.leftAsMine(a: ModelState, w: WeaponDef, at: Pos, victims: List<ModelState>): Boolean {
    if (w.id != "infernal-bomb" || "infernal-mine" !in a.def.abilities || infernalMarks.any { it.owner == a.id }) return false
    val foes = victims.count { it.side != a.side }; val friends = victims.size - foes
    if (!(choosers[a.side]?.leaveMine(this, a, at, foes, friends) ?: (foes <= friends))) return false
    infernalMarks += GameState.InfernalMark(a.id, at)
    note("  ${name(a)} leaves an Infernal Mine at ${at.x},${at.y}")
    return true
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
            if (removeMarkers(g, 1, MarkerKinds.BLOOD).total > 0) note("  Absorb: ${name(g)} removes a Blood Marker")
            if (d.def.baseMm >= 40 && g.toughUsed) { g.toughUsed = false; note("  Absorb: ${name(g)} devours ${name(d)} and may use TOUGH again") }
        }
    }
}

/** Runs [body] as if [f] were the Active model with an Activation of its own (a Command it carries out during somebody else's Activation). */
private fun <T> GameState.asActive(f: ModelState, body: () -> T): T {
    val who = active; val flags = act; val charged = f.chargedThisTurn; val dive = f.divingBonus; val pair = pairWaiting
    active = f; act = ActivationFlags(); pairWaiting = null
    try { return body() } finally { active = who; act = flags; pairWaiting = pair; f.chargedThisTurn = charged; f.divingBonus = dive }
}

/** Hegemon's Will (Dirge of the Lost Hegemon p.17): the Commands [m] can give, as "move", "charge:id", "fight:id:weapon" and "shoot:id:weapon" for each Bereaved. */
private fun GameState.commands(m: ModelState): List<Action.Cast> {
    if ("hegemons-will" !in m.def.abilities || ("hegemons-will" in m.spellsCast && !act.commanding) || enemiesOf(m).none { it.onTable && it.infection > 0 }) return emptyList()
    return alliesOf(m).filter { it.def.id == "bereaved" && it.onTable && it.status == Status.ACTIVE && it.commandedTurn != turn && within(m, it, 18) }.flatMap { f ->
        val legal = asActive(f) { legalActions() }
        val cmds = LinkedHashSet<String>()
        for (a in legal) when (a) {
            is Action.Move -> cmds += "move"
            is Action.Charge -> if (!a.dive && a.second < 0) cmds += "charge:${a.targetId}"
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

/** One Command: an Infection Marker comes off an enemy (the cheapest one, sparing the Command's own target), then the Bereaved carries it out. */
private fun GameState.command(m: ModelState, f: ModelState, cmd: String, rng: Rng) {
    val parts = cmd.split(':'); val aim = parts.getOrNull(1)?.toInt() ?: -1
    val from = enemiesOf(m).filter { it.onTable && it.infection > 0 }.minWithOrNull(compareBy({ it.id == aim }, { cost(it) }, { it.id })) ?: return
    from.infection--
    act.commanding = true; f.commandedTurn = turn
    note("${name(m)} commands ${name(f)} (Hegemon's Will): 1 Infection Marker leaves ${name(from)} (${from.infection})")
    asActive(f) {
        val a = when (parts[0]) {
            "move" -> {
                val cells = legalActions().filterIsInstance<Action.Move>().map { it.to }
                Action.Move(choosers[m.side]?.commandMove(this, m, f, cells)?.takeIf { it in cells } ?: autoCommandMove(f, cells))
            }
            "charge" -> Action.Charge(aim)
            "fight" -> Action.Fight(aim, parts[2])
            else -> Action.Shoot(aim, parts[2])
        }
        applyAction(a, rng)
    }
    if (m.status != Status.ACTIVE) endAct(if (m.status == Status.OUT) EndReason.OUT_OF_ACTION else EndReason.TAKEN_DOWN)
}

/** Who a Cloud of Gas hits: every other model within 6" of the Gas Censer, friend or foe, regardless of Line of Sight. */
fun GameState.cloudVictims(m: ModelState): List<ModelState> = models.filter { it !== m && it.onTable && it.alive && within(m, it, 6) }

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
private fun GameState.detonate(m: ModelState, rng: Rng) {
    m.usedUp += "martyrdom-device"
    note("${name(m)} detonates its Martyrdom Device")
    for ((v, extra) in detonateVictims(m)) if (!over && v.alive) resolveAttack(m, MARTYRDOM_BLAST[extra], v, rng, skipHit = true)
    if (!m.alive) { m.usedUp += "awaited-out"; return }
    if ("minenhelm" in m.def.gear) {
        m.status = Status.OUT; m.usedUp += "awaited-out"
        if (scenario.vpPerTenDucatsTaken) vp[1 - m.side] += (cost(m) + 9) / 10
        note("  Last Act: ${name(m)} is killed by its Minenhelm")
        if (m.id == active?.id) endAct(EndReason.OUT_OF_ACTION)
        checkElimination()
    } else {
        applyHazardInjury(m, 0, rng, "Seek Martyrdom", sumAll = 4)
        if (m.status == Status.OUT) m.usedUp += "awaited-out"
    }
}

/**
 * Rend the World ACTION (Spear of Apollyon, Wrath p.38): n Sin Markers come off friendly models (the most laden first), n D6 are rolled and each is
 * paired with a different model on the line, the attacker included; the pairing is chosen for the Wrath player: the lowest die goes to the attacker,
 * the highest to the dearest enemies, the rest to friends. Each result is that many Blood Markers next to its model.
 */
private fun GameState.rendTheWorld(m: ModelState, a: Action.Cast, rng: Rng) {
    act.fought = true
    val end = a.cmd.substringBefore(':').split(',').let { Pos(it[0].toInt(), it[1].toInt()) }
    val touched = lineTouches(m, end)
    val n = minOf(a.cmd.substringAfter(':').toInt(), friendlySin(m), touched.size)
    var left = n
    for (o in models.filter { it.side == m.side && it.onTable && it.alive }.sortedWith(compareByDescending<ModelState> { it.sin }.thenBy { it.id })) {
        val take = minOf(o.sin, left); o.sin -= take; left -= take
        if (left == 0) break
    }
    val dice = List(n) { rng.d6() }.sorted()
    note("${name(m)} rends the world: $n Sin Marker(s) removed, ${dice.joinToString(", ", "D6: ")}; the line touches ${touched.joinToString { name(it) }}")
    val order = listOf(m) + touched.filter { it.side != m.side }.sortedWith(compareByDescending<ModelState> { cost(it) }.thenBy { it.id }) + touched.filter { it.side == m.side && it.id != m.id }
    val enemiesFirst = dice.drop(1).sortedDescending()
    val auto = listOf(m to dice[0]) + order.drop(1).zip(enemiesFirst)
    // APP-7 G5: the caster's side pairs the dice (each die with a different model the line touches, one with the attacking model)
    val unpaired = auto.toMutableList()
    val suggested = dice.map { d -> unpaired.first { it.second == d }.also { unpaired.remove(it) }.first.id }
    val picked = choosers[m.side]?.rendTheWorld(this, m, dice, touched, suggested)
        ?.takeIf { p -> p.size == dice.size && p.distinct().size == p.size && m.id in p && p.all { id -> touched.any { it.id == id } } } ?: suggested
    val pairs = picked.mapIndexed { i, id -> model(id) to dice[i] }
    for ((o, d) in pairs) { note("  $d Blood Marker(s) next to ${name(o)}"); addBlood(o, d, m) }
    checkElimination()
}

/**
 * Lotus Eater (Flower of Lytos): a Charge ACTION in which the charger does not move: after the Charge Bonus is rolled the target makes a forced charge move
 * of up to its Movement plus the bonus as close as it can get to the eater (free strikes as for any forced move). Climbs of more than 1", drops and Dangerous ground
 * stop the move rather than being braved.
 */
private fun GameState.lotusEater(m: ModelState, a: Action.Cast, rng: Rng) {
    val t = model(a.targetId)
    act.movedOrCharged = true; act.charged = true; m.chargedThisTurn = true
    m.usedUp += "flower-of-lytos"
    val bonus = rollChargeBonus(m, rng)
    val allowance = t.def.move + bonus
    note("${name(m)} eats the Flower of Lytos: ${name(t)} must charge toward it (Movement ${t.def.move}+$bonus)")
    if (cannotBeMoved(t) || t.status == Status.OUT) { note("  ${name(t)} cannot be moved"); return }
    pathMover = t
    val sr = dijkstra(t.pos, hundredths(allowance), { f, to -> squeezes(f, to, t) && !crowded(to, t) && !board.dangerous(to) && !climbs(f, to) && !falls(f, to) })
    val goal = sr.cost.keys.filter { it == t.pos || fits(it, t) }.minWithOrNull(compareBy<Pos>({ if (reaches(it, t, m)) 0 else 1 }, { cheb(it, m.pos) }, { sr.cost.getValue(it) }, { it.y }, { it.x })) ?: return
    if (goal == t.pos) { note("  ${name(t)} cannot get any closer"); return }
    val start = t.pos
    var moved = 0
    val cells = planTo(t.pos, goal, sr).cells
    for (c in cells) { if (over || !forcedStep(t, c, rng)) break; moved++ }
    // APP-45: the animation follows the cells walked, not a straight line from start to end (which could cross a wall)
    if (moved > 0) offTurn(OffTurn.LOTUS_EATER) { emitMotion(Motion.Travel(t.id, (listOf(start) + cells.take(moved)).let { if (it.last() == t.pos) it else it + t.pos }, "charge")) }
    note("  ${name(t)} is drawn to ${t.pos.x},${t.pos.y}${if (near(t, m)) ", in contact with ${name(m)}" else ""}")
}

private fun GameState.doSpecial(m: ModelState, a: Action.Cast, rng: Rng) {
    m.spellsCast += a.spell
    val t = if (a.targetId >= 0) model(a.targetId) else null
    emitMotion(Motion.Special(m.id, castLabel(a), a.targetId, FxStyle.spell(a.spell, "SPELL" in (data.rules[a.spell]?.tags ?: emptyList()))))
    when (a.spell) {
        "aim" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "AIM")) { act.aimed = true; note("${name(m)} takes aim: +2 DICE on Ranged Attacks this activation") } else endAct(EndReason.RISKY_FAILED, "AIM")
        "god-is-with-us" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "GOD IS WITH US!")) {
            addBlessing(t!!); note("${name(m)} blesses ${name(t)}: a Blessing Marker (${t.blessing})")
        } else endAct(EndReason.RISKY_FAILED, "GOD IS WITH US!")
        "speak-a-blessing" -> {
            val dice = testDice(m, blessRoll(m, actionRoll(m, a)!!.net, false, "SPEAK A BLESSING"), false, "SPEAK A BLESSING")
            val tdm = taediumSwap(m, "SPEAK A BLESSING", dice)
            val rolled = SuccessRoll.rollDetailed(dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("SPEAK A BLESSING - ${t!!.def.name}", m, t, listOf(successStep("BLESSING", dice, rolled)), if (ok) "BLESSED" else "NOTHING HAPPENS", if (ok) Tone.GOOD else Tone.BAD)
            if (ok) { addBlessing(t); note("${name(m)} speaks a blessing over ${name(t)}: a Blessing Marker (${t.blessing})") } else { note("  the blessing fails"); lanxFail(m) }
        }
        "rend-the-world" -> rendTheWorld(m, a, rng)
        "lotus-eater" -> lotusEater(m, a, rng)
        "hellfire-spit" -> doShoot(m, t!!, HELLFIRE_SPIT, rng)
        "divine-judgement" -> doShoot(m, t!!, DIVINE_JUDGEMENT, rng)
        "ammunition-sacrament" -> {
            var dice = testDice(m, actionRoll(m, a)!!.net, true, "AMMUNITION SACRAMENT")
            dice = blessRoll(m, dice, true, "AMMUNITION SACRAMENT")
            val rolled = SuccessRoll.rollDetailed(dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            emit("AMMUNITION SACRAMENT - ${t!!.def.name}", m, t, listOf(successStep("RISKY", dice, rolled)), if (ok) "BLESSED AMMUNITION" else "FAILED - ACTIVATION ENDS", if (ok) Tone.GOOD else Tone.BAD)
            if (!ok) { riskyFailed = true; endAct(EndReason.RISKY_FAILED, "AMMUNITION SACRAMENT") }
            else { t.sacrament = a.cmd; t.sacramentLive = t.id == active?.id || t === pairWaiting; note("  ${name(t)} receives the ${SACRAMENTS[a.cmd]} Sacrament until the end of its next Activation") }
        }
        "unsummon" -> unsummon(m)
        "hold-your-fire" -> { forcedNext = a.targetId; endAct(EndReason.RULE, "Hold Your Fire!"); note("${name(m)}: Hold Your Fire! The opponent must activate ${name(t!!)} next") }
        "treat" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "TREAT")) {
            if (a.cmd == "stand") { t!!.status = Status.ACTIVE; note("${name(m)} stands ${name(t)} up") }
            else healed(m, t!!, removeMarkers(t, 1, MarkerKinds.BLOOD), "treats")
        } else endAct(EndReason.RISKY_FAILED, "TREAT")
        "arise-and-be-healed" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ARISE AND BE HEALED!")) {
            if (t!!.status == Status.DOWN) { t.status = Status.ACTIVE; note("${name(m)} raises ${name(t)}: it stands up") }
            // the D3 is rolled as before SIM-19 (always, unless a lock keeps every marker on), so seeded games keep their dice
            if (presenceBlocks(t) && t.infection == 0) { if (t.blood > 0) note("  ${markerLock(t)}: the Blood Markers cannot be removed from ${name(t)}") }
            else healed(m, t, removeMarkers(t, (rng.d6() + 1) / 2, MarkerKinds.MIX), "heals")
        } else endAct(EndReason.RISKY_FAILED, "ARISE AND BE HEALED!")
        "away-serpents" -> {
            t!!
            if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "AWAY SERPENTS!")) { placeDown(t); note("${name(m)} orders ${name(t)} to crawl like a snake: it is taken Down") } else endAct(EndReason.RISKY_FAILED, "AWAY SERPENTS!")
        }
        "infanticide" -> {
            t!!.status = Status.OUT
            note("${name(m)} brands ${name(t)} with the mark of Moloch: it is taken Out of Action, and the next Goetic Spell costs no Sin Markers")
            act.freeSpell = true
            checkElimination()
        }
        "mocking-reflection" -> {
            act.borrowed = mockable(t!!)
            note("${name(m)} mimics ${name(t)}: its ACTIONS (${act.borrowed.joinToString { data.rules[it]?.name ?: it }}) can be taken as its own")
        }
        "blessed-psalm" -> { m.blessing--; addBlessing(t!!); note("${name(m)} sings a Blessed Psalm: a Blessing Marker passes to ${name(t)} (${t.blessing})") }
        "devour-the-guilty" -> {
            t!!
            val ok = if (t.side != m.side) riskySuccess(m, rng, actionRoll(m, a)!!.net, "DEVOUR THE GUILTY")
            else {
                val dd = testDice(m, actionRoll(m, a)!!.net, false, "DEVOUR"); val tdm = taediumSwap(m, "DEVOUR", dd); val rr = SuccessRoll.rollDetailed(dd, rng)
                val okd = SuccessRoll.classify(rr.sum) != RollResult.FAILURE
                emit("DEVOUR -> ${t.def.name}", m, t, listOf(successStep("DEVOUR", dd, rr)), if (okd) "DEVOURED" else "NOTHING", Tone.WARN)
                taediumOutcome(m, tdm, okd); okd
            }
            if (ok) { m.devoured = t; t.inside = true; t.status = Status.DOWN; note("${name(m)} devours ${name(t)}!") }
            else if (t.side != m.side) endAct(EndReason.RISKY_FAILED, "DEVOUR THE GUILTY")
            else note("  ${name(m)} fails to devour ${name(t)}")
        }
        "purge" -> {
            // Mercenaries Compendium p.14: the Purge ACTION has no roll. The model lands Down within 1", or stays inside if there is no room;
            // either way the Sin Eater may not Devour that model again in this Activation.
            val d = m.devoured
            release(m, "Purge", stayIfNoRoom = true)
            if (d != null) act.purged = d.id
        }
        "set-mine" -> {
            val md = testDice(m, actionRoll(m, a)!!.net, false, "SET MINE")
            val tdm = taediumSwap(m, "SET MINE", md)
            val rolled = SuccessRoll.rollDetailed(md, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("SET MINE - ${m.def.name}", m, null, listOf(successStep("SET MINE", md, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD)
            if (!ok) lanxFail(m)
            if (ok) terrainPiece(m.pos)?.let { mines += Mine(it, m.id); note("${name(m)} mines the terrain piece") }
        }
        "battering-ram" -> for (v in ramTargets(m)) {
            val dice = testDice(m, actionRoll(m, a, v)!!.net, false, "BATTERING RAM")
            val tdm = taediumSwap(m, "BATTERING RAM", dice)
            val rolled = SuccessRoll.rollDetailed(dice, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("BATTERING RAM - ${v.def.name}", m, v, listOf(successStep("HIT", dice, rolled)), if (ok) "DOWN" else "RESISTED", if (ok) Tone.GOOD else Tone.BAD)
            if (ok) { v.status = Status.DOWN; note("  ${name(v)} is bowled over by the Living Battering Ram") }
        }
        "wind-amulet" -> { m.usedUp += "wind-amulet"; m.windActive = true; note("${name(m)} uses the Wind Amulet: +3\" Movement this activation") }
        "ilm-al-mizan" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ILM-AL-MIZAN")) {
            if (t!!.status == Status.DOWN) { t.status = Status.ACTIVE; note("${name(m)}'s 'Ilm al-Mizan: ${name(t)} stands back up at no cost to its movement") }
            val n = (rng.d6() + 1) / 2
            if (t.markers > 0) healed(m, t, removeMarkers(t, n, MarkerKinds.MIX), "restores")
        } else endAct(EndReason.RISKY_FAILED, "ILM-AL-MIZAN")
        "laying-on-of-hands", "gift-of-the-sacrament" -> {
            val md = testDice(m, actionRoll(m, a)!!.net, false, "LAYING ON OF HANDS")
            val rolled = SuccessRoll.rollDetailed(md, rng)
            val res = SuccessRoll.classify(rolled.sum)
            emit("LAYING ON OF HANDS - ${t!!.def.name}", m, t, listOf(successStep("LAYING ON OF HANDS", md, rolled)), if (res == RollResult.FAILURE) "FAILED" else "HEALED", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD)
            if (res != RollResult.FAILURE) {
                val n = if (res == RollResult.CRITICAL) 3 else 1
                // Laying on of Hands (Trench Pilgrims) says BLOOD MARKER only; Gift of the Sacrament (Procession p.20) "BLOOD or INFECTION"
                healed(m, t, removeMarkers(t, n, if (a.spell == "gift-of-the-sacrament") MarkerKinds.ONE_KIND else MarkerKinds.BLOOD), "lays hands on")
            }
        }
        "enforced-orthodoxy" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ENFORCED ORTHODOXY")) {
            for (f in orthodoxyTargets(m)) { f.status = Status.ACTIVE; note("  Enforced Orthodoxy: ${name(f)} stands back up") }
        } else endAct(EndReason.RISKY_FAILED, "ENFORCED ORTHODOXY")
        "detonate" -> detonate(m, rng)
        "trigger-mine" -> detonateMine(m, rng)
        "voice-of-god" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "VOICE OF GOD")) {
            voiceNext = a.targetId; note("${name(m)} speaks with the Voice of God: ${name(t!!)} is Activated next"); endAct(EndReason.RULE, "Voice of God")
        } else endAct(EndReason.RISKY_FAILED, "VOICE OF GOD")
        "othismos" -> othismos(m, t!!, rng)
        "combat-deployment" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "COMBAT DEPLOYMENT")) deployGuard(m, guardSpots(m)) else endAct(EndReason.RISKY_FAILED, "COMBAT DEPLOYMENT")
        "detonate-charges" -> blowCharges(a.cmd.toInt(), rng)
        "burst" -> burstGut(m, rng)
        "detonate-infernal" -> infernalMarks.firstOrNull { it.owner == m.id }?.let { detonateInfernal(it, rng) }
        "hegemons-will" -> command(m, t!!, a.cmd, rng)
        "puppet-master" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "PUPPET MASTER")) forcedLine(m, t!!, rng.d6(), "Puppet Master", rng) else endAct(EndReason.RISKY_FAILED, "PUPPET MASTER")
        "hide", "fade" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, a.spell.uppercase())) { m.hidden = true; note("${name(m)} is hidden: enemies cannot choose it as the target of a Ranged Attack or Charge") } else endAct(EndReason.RISKY_FAILED, a.spell.uppercase())
        "price-of-greed" -> {
            var dice = testDice(m, actionRoll(m, a)!!.net, true, "PRICE OF GREED")
            dice = blessRoll(m, dice, true, "PRICE OF GREED")
            val rolled = SuccessRoll.rollDetailed(dice, rng)
            val res = SuccessRoll.classify(rolled.sum)
            emit("PRICE OF GREED - ${t!!.def.name}", m, t, listOf(successStep("RISKY", dice, rolled)), if (res == RollResult.FAILURE) "FAILED - ACTIVATION ENDS" else "THE PRICE IS PAID", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD)
            if (res == RollResult.FAILURE) { riskyFailed = true; endAct(EndReason.RISKY_FAILED, "PRICE OF GREED") }
            else {
                // +1 INJURY DICE on a Critical Success and +1 for each -1 INJURY MODIFIER that applies to the target (the modifier still applies)
                val mods = minOf(3, Resolver.armourOf(data, t.def.key)).coerceAtLeast(0)
                note("  Price of Greed: ${name(t)} has $mods -1 INJURY MODIFIER(s): +$mods INJURY DICE")
                applyHazardInjury(t, (if (res == RollResult.CRITICAL) 1 else 0) + mods, rng, "pays the Price of Greed", armour = true)
            }
        }
        "cloud-of-gas" -> {
            val w = censerCloud(data.weaponsOf(m.def).first { it.id == "gas-censer" })
            act.shot = true; act.shotNonAssault = true; act.lastShot = w.id
            note("${name(m)} unleashes a Cloud of Gas from its Gas Censer")
            for (v in cloudVictims(m)) if (!over && v.alive) resolveAttack(m, w, v, rng, skipHit = true)
            if (!act.ended && m.alive) { endAct(EndReason.RELOAD, w.name); note("  ${name(m)} must reload: activation ends") }
        }
        "grind-to-dust" -> { act.fought = true; resolveAttack(m, GRIND_TO_DUST, t!!, rng) }
        "day-of-his-wrath" -> {
            // a Risky Success Roll; Success: an IGNORE ARMOUR Injury Roll for the enemy, Critical Success: with +1 INJURY DICE as well
            var dice = testDice(m, actionRoll(m, a)!!.net, true, "DAY OF HIS WRATH")
            dice = blessRoll(m, dice, true, "DAY OF HIS WRATH")
            val rolled = SuccessRoll.rollDetailed(dice, rng)
            val res = SuccessRoll.classify(rolled.sum)
            emit("DAY OF HIS WRATH - ${t!!.def.name}", m, t, listOf(successStep("RISKY", dice, rolled)), if (res == RollResult.FAILURE) "FAILED - ACTIVATION ENDS" else "SMITTEN", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD)
            if (res == RollResult.FAILURE) { riskyFailed = true; endAct(EndReason.RISKY_FAILED, "DAY OF HIS WRATH") }
            else applyHazardInjury(t, if (res == RollResult.CRITICAL) 1 else 0, rng, "is smitten by the Day of His Wrath", armour = false)
        }
        "purifying-rite" -> { m.blessing--; addBlessing(t!!); note("${name(m)}'s Purifying Rite: a Blessing Marker passes to ${name(t)} (${t.blessing})") }
        "loudspeakers" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "LOUDSPEAKERS")) loudspeakers(m, rng) else endAct(EndReason.RISKY_FAILED, "LOUDSPEAKERS")
        "school-of-medicine" -> {
            val md = testDice(m, actionRoll(m, a)!!.net, false, "SCHOOL OF MEDICINE")
            val rolled = SuccessRoll.rollDetailed(md, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            emit("SCHOOL OF MEDICINE - ${t!!.def.name}", m, t, listOf(successStep("MEDICINE", md, rolled)), if (ok) "HEALED" else "FAILED", if (ok) Tone.GOOD else Tone.BAD)
            if (ok) {
                if (a.cmd == "stand") { t.status = Status.ACTIVE; note("${name(m)}'s School of Medicine stands ${name(t)} up") }
                else healed(m, t, removeMarkers(t, 2, MarkerKinds.ONE_KIND, infectionN = 1), "treats (School of Medicine)")
            }
        }
        "elemental-change" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "ELEMENTAL CHANGE")) { m.element = a.cmd; note("${name(m)} changes its element to ${a.cmd}") } else endAct(EndReason.RISKY_FAILED, "ELEMENTAL CHANGE")
        "torture" -> {
            act.fought = true
            val td = testDice(m, actionRoll(m, a)!!.net, false, "TORTURE")
            val tdm = taediumSwap(m, "TORTURE", td)
            val rolled = SuccessRoll.rollDetailed(td, rng)
            val ok = SuccessRoll.classify(rolled.sum) != RollResult.FAILURE
            taediumOutcome(m, tdm, ok)
            emit("TORTURE - ${t!!.def.name}", m, t, listOf(successStep("HIT", td, rolled)), if (ok) "SUCCESS" else "FAILED", if (ok) Tone.GOOD else Tone.BAD)
            if (!ok) lanxFail(m)
            if (ok) { t.status = Status.DOWN; m.sin++; note("  ${name(t)} is put Down by torture; ${name(m)} gains a Sin Marker (${m.sin})") }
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
            emit("WRACK WITH PAIN - ${v.def.name}", m, null, listOf(step), when (outcome) { InjuryOutcome.OUT_OF_ACTION -> "OUT OF ACTION"; InjuryOutcome.MINOR_HIT -> "MINOR HIT"; else -> "NO EFFECT" }, if (outcome == InjuryOutcome.OUT_OF_ACTION) Tone.BAD else Tone.GOOD)
            note("  ${name(m)} wracks ${name(v)} with $added INJURY DICE${if (spent > 0) " and $spent spent Blood Marker(s)" else ""}: ${2 * added} Sin Markers next to the Altar (${al.sin})")
            when (outcome) {
                InjuryOutcome.MINOR_HIT -> { al.blood = minOf(6, al.blood + 1); note("  a Blood Marker is placed next to the Altar (${al.blood})") }
                InjuryOutcome.OUT_OF_ACTION -> { al.victim = null; al.blood = 0; note("  ${name(v)} dies on the Altar: the torture ends and its Blood Markers are removed") }
                else -> {}
            }
        }
        "submit" -> {
            // Submit (Altar of Torment): the Wretched leaves the battlefield and the warband, and the Altar holds a Tortured model.
            val al = altars[a.cmd.toInt()]
            m.status = Status.OUT; m.freed = true; al.victim = m
            endAct(EndReason.RULE, "Submit")
            note("${name(m)} submits to the Altar of Torment and leaves the warband")
            checkElimination()
        }
        "tempt-fate" -> {
            // Astragaloi, Tempt Fate ACTION (Lust, p.27): once per game the target's player bets less than 7, exactly 7 or more than 7 against a 2D6 roll.
            t!!
            m.usedUp += "astragaloi"
            val bet = (choosers[t.side]?.temptFate(this, t, m) ?: 1).coerceIn(-1, 1)
            val roll = rng.d6() + rng.d6()
            val right = Integer.signum(roll - 7) == bet
            val betText = when (bet) { -1 -> "less than 7"; 0 -> "exactly 7"; else -> "more than 7" }
            note("${name(m)} tempts fate: ${name(t)}'s player bets $betText and the dice show $roll: ${if (right) "right" else "wrong"}")
            if (bet != 0) {
                m.sin = minOf(6, m.sin + 1)
                if (!right) { t.status = Status.DOWN; note("  ${name(t)} is taken Down; ${name(m)} gains a Sin Marker (${m.sin})") } else note("  ${name(m)} gains a Sin Marker (${m.sin})")
            } else if (right) { addBlessing(t); note("  ${name(t)} gains a Blessing Marker (${t.blessing})") }
            else { m.sin = minOf(6, m.sin + 3); t.status = Status.DOWN; note("  ${name(t)} is taken Down; ${name(m)} gains 3 Sin Markers (${m.sin})") }
        }
        "break-vessel" -> { m.usedUp += "chthonic-vessel"; m.sin += 2; note("${name(m)} breaks the Chthonic Vessel: +2 Sin Markers (${m.sin})") }
        "fortify" -> if (riskySuccess(m, rng, actionRoll(m, a)!!.net, "FORTIFY")) { m.fortified = true; note("${name(m)} fortifies: COVER until it moves") } else endAct(EndReason.RISKY_FAILED, "FORTIFY")
    }
}

fun GameState.castOptions(m: ModelState): List<Action.Cast> {
    if (act.ended || !m.alive) return emptyList()
    val out = ArrayList<Action.Cast>()
    out += specialOptions(m)
    val pool = spellBlood(m.side)
    val enemies = enemiesOf(m)
    fun see(t: ModelState) = sees(m, t)
    for (spell in m.def.abilities + act.borrowed + (if ("craven-vassalage-moloch" in m.def.abilities) listOf("burning-inferno") else emptyList())) {
        val costs = castCosts[spell] ?: continue
        if (!spellAvailable(m, spell)) continue
        // After Infanticide the spell costs no Sin Markers: a variable cost is paid at its maximum, whatever the pool holds.
        for (c in (if (act.freeSpell) listOf(costs.max()) else costs.filter { it <= pool })) when (spell) {
            "light-of-samael" -> enemies.filter { within(m, it, 24) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "exquisite-pain" -> models.filter { it.onTable && it.alive && it.id != m.id && see(it) && it.blood < 6 }.forEach { out += Action.Cast(spell, it.id, c) }
            "what-is-yours-is-mine" -> models.filter { it.onTable && it.id != m.id && it.blood > 0 && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "burning-inferno" -> if (m.def.ranged != null) enemies.filter { within(m, it, 36) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "raining-blood" -> { val near = enemies.filter { within(m, it, 18) }.sortedBy { apart(m, it) }; if (near.size >= c) out += Action.Cast(spell, near.first().id, c, near.take(c).joinToString(",") { it.id.toString() }) }
            "charm-of-acedia" -> if (!m.acedia) out += Action.Cast(spell, -1, c)
            "slavemaster" -> for (f in alliesOf(m).filter { it.def.id.startsWith("yoke-fiend") && within(m, it, 18) }) {
                out += Action.Cast(spell, f.id, c, "sacrifice")
                if (f.status != Status.ACTIVE) continue
                val engaged = enemiesOf(f).filter { near(f, it) }
                if (engaged.isNotEmpty()) { for (e in engaged) for (w in meleeWeapons(f)) out += Action.Cast(spell, f.id, c, "fight:${e.id}:${w.id}") }
                else {
                    out += Action.Cast(spell, f.id, c, "move")
                    for (w in rangedWeapons(f)) for (e in enemiesOf(f)) if (w.range != null && within(f, e, w.range) && sees(f, e)) out += Action.Cast(spell, f.id, c, "shoot:${e.id}:${w.id}")
                }
            }
            "uncaring-gluttony" -> for (e in enemies.filter { !it.activated }) for (g in e.def.gear.filter { "EQUIPMENT" in data.rule(it).tags }) out += Action.Cast(spell, e.id, c, g)
            "call-of-the-flesh" -> out += Action.Cast(spell, -1, c)
            "left-hand-path" -> if ((act.movedOrCharged || act.dashed) && !act.charged) {
                val picks = ArrayList<Pos>()
                val cands = (0 until board.width).flatMap { x -> (0 until board.height).map { y -> Pos(x, y) } }.filter { p ->
                    walkable(p, m) && !board.dangerous(p) && touchesTerrain(p) && cheb(p, m.pos) in 3..24 && enemies.none { e -> touch(p, m, e) }
                }.sortedWith(compareBy({ p -> enemies.minOfOrNull { e -> cheb(p, e.pos) } ?: 0 }, { it.y }, { it.x }))
                for (p in cands) { if (picks.size >= 6) break; if (picks.all { q -> cheb(p, q) >= 3 }) picks += p }
                picks.forEach { out += Action.Cast(spell, -1, c, "${it.x},${it.y}") }
            }
            "necrotic-gaze" -> models.filter { it.onTable && it.id != m.id && within(m, it, 24) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "goetic-portal" -> {
                val cands = (-6..6).flatMap { dx -> (-6..6).map { dy -> Pos(m.pos.x + dx, m.pos.y + dy) } }.filter { p ->
                    p != m.pos && board.inBounds(p) && walkable(p, m) && !board.dangerous(p) && board.heightAt(p) == board.heightAt(m.pos)
                }.sortedWith(compareBy({ p -> enemies.minOfOrNull { e -> cheb(p, e.pos) } ?: 0 }, { it.y }, { it.x }))
                val picks = ArrayList<Pos>()
                for (p in cands) { if (picks.size >= 6) break; if (picks.all { q -> cheb(p, q) >= 2 }) picks += p }
                picks.forEach { out += Action.Cast(spell, -1, c, "${it.x},${it.y}") }
                // Taking an adjacent enemy on a base of 32mm or smaller along: it reappears within 1" of the Warlock.
                for (e in enemies.filter { near(m, it) && it.def.baseMm <= 32 }) for (p in picks) out += Action.Cast(spell, e.id, c, "${p.x},${p.y}")
            }
            "greedy-hearts" -> if (greedyTakes(m).isNotEmpty()) out += Action.Cast(spell, -1, c)
            "undo-creation" -> undoTargets(m).forEach { out += Action.Cast(spell, -1, c, "${it.x},${it.y}") }
            "dispassionate-gaze" -> enemies.filter { within(m, it, 12) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "entropys-arrow" -> if (act.taken == 0) out += Action.Cast(spell, -1, c)
            "fools-reward" -> if (m.def.ranged != null) enemies.filter { within(m, it, 8) && see(it) }.forEach { out += Action.Cast(spell, it.id, c) }
            "coveted-position" -> models.filter { it.onTable && it.id != m.id && within(m, it, 12) && see(it) &&
                models.none { o -> o.onTable && o.id != m.id && o.id != it.id && near(o, it) } }.forEach { out += Action.Cast(spell, it.id, c) }
        }
    }
    return out
}

/**
 * Greedy Hearts (Greed): what the caster can take from models within 3" that are at or above the Weregild Threshold, as (model, kind) pairs.
 * It takes Blessing Markers from anyone (denying the enemy) and Sin Markers from anyone while it is DEMONIC; Blood Markers are left where they are.
 */
fun GameState.greedyTakes(m: ModelState): List<Pair<ModelState, String>> {
    val out = ArrayList<Pair<ModelState, String>>()
    for (o in models.filter { it.onTable && it.id != m.id && within(it, m, 3) }.sortedBy { if (it.side != m.side) 0 else 1 }) {
        val v = ducatValue(o) ?: continue
        if (v < (if (o.side != m.side) thresholdFor(o) else weregildThreshold())) continue
        if (o.blessing > 0 && m.blessing < 6) out += o to "blessing"
        if (o.sin > 0 && "DEMONIC" in m.def.keywords && m.sin < 6) out += o to "sin"
    }
    return out
}

/** A Goetic Spell not yet cast this Activation; with a Shroud of Balak, also the one spell it has cast once (Weltschmerz Weave), and nothing once it has been doubled. */
private fun GameState.spellAvailable(m: ModelState, spell: String): Boolean {
    if (act.doubled) return false
    if (spell !in m.spellsCast) return true
    return data.gearOf(m.def).any { it.id == "shroud-of-balak" } && act.castSpells.size == 1 && act.castSpells[0] == spell
}

internal fun GameState.doCast(m: ModelState, a: Action.Cast, rng: Rng) {
    if (a.spell in SPECIALS) { doSpecial(m, a, rng); return }
    if (act.freeSpell) { act.freeSpell = false; note("  Brand of Moloch: the spell costs no Sin Markers") }
    else if (!payBlood(a.cost, m.side, m, a.spell.replace('-', ' ').replaceFirstChar { it.uppercase() })) return
    m.spellsCast += a.spell
    if (a.spell in castCosts) { if (a.spell in act.castSpells) act.doubled = true; act.castSpells += a.spell }
    emitMotion(Motion.Special(m.id, castLabel(a), a.targetId, FxStyle.spell(a.spell, "SPELL" in (data.rules[a.spell]?.tags ?: emptyList()))))
    val t = if (a.targetId >= 0) model(a.targetId) else null
    note("${name(m)} casts ${a.spell.replace('-', ' ')} (${a.cost} Sin Markers)${if (t != null) " on ${name(t)}" else ""}")
    when (a.spell) {
        "charm-of-acedia" -> m.acedia = true
        "dispassionate-gaze" -> {
            // Spell (Cost 1, Sloth p.40): 1 Blood Marker next to the target, 2 if it has already Activated this Turn.
            val n = if (t!!.activated) 2 else 1
            note("  Dispassionate Gaze: $n Blood Marker(s) next to ${name(t)}${if (t.activated) " (it has already Activated)" else ""}")
            addBlood(t, n, m)
        }
        "entropys-arrow" -> {
            // Spell (Cost 2, Sloth p.40): the Activation ends at once; once every other friendly model has Activated, this one Activates again.
            m.deferred = true; endAct(EndReason.RULE, ActivationEnd.ENTROPYS_ARROW)
            note("  Entropy's Arrow: ${name(m)}'s Activation ends; it will Activate again after the other friendly models")
        }
        "greedy-hearts" -> {
            var left = 6; var got = 0
            for ((o, kind) in greedyTakes(m)) {
                if (left <= 0) break
                val n = if (kind == "blessing") minOf(left, o.blessing, 6 - m.blessing) else minOf(left, o.sin, 6 - m.sin)
                if (n <= 0) continue
                if (kind == "blessing") { o.blessing -= n; m.blessing += n } else { o.sin -= n; m.sin += n }
                left -= n; got += n; note("  ${name(m)} takes $n ${kind.uppercase()} Marker(s) from ${name(o)}")
            }
            if (got == 0) note("  Greedy Hearts finds nothing to take")
        }
        "raining-blood" -> {
            // APP-7 G5: the caster's side may pick other enemies within 18" than the nearest (the cmd's pick is the default)
            val auto = a.cmd.split(',').map { it.toInt() }
            val candidates = enemiesOf(m).filter { it.onTable && it.alive && within(m, it, 18) }
            val ids = choosers[m.side]?.rainingBlood(this, m, auto.size, candidates, auto)
                ?.takeIf { p -> p.size == auto.size && p.distinct().size == p.size && p.all { id -> candidates.any { it.id == id } } } ?: auto
            for (id in ids) { val e = model(id); if (e.alive) { addBlood(e, 1, m); note("  Blood rains on ${name(e)}") } }
        }
        "call-of-the-flesh" -> { lureCaller = m; endAct(EndReason.RULE, "Call of the Flesh") }
        "uncaring-gluttony" -> { t!!.def = data.model(t.def.key + "+~" + a.cmd).copy(name = t.def.name); note("  ${name(t)} chews up its ${data.rule(a.cmd).name}") }
        "necrotic-gaze" -> {
            t!!
            gazeMod(m, t, note = true)
            val dice = testDice(m, actionRoll(m, a)!!.net, false, "NECROTIC GAZE")
            val tdm = taediumSwap(m, "NECROTIC GAZE", dice)
            val rr = SuccessRoll.rollDetailed(dice, rng)
            val res = SuccessRoll.classify(rr.sum)
            taediumOutcome(m, tdm, res != RollResult.FAILURE)
            emit("NECROTIC GAZE -> ${t.def.name}", m, t, listOf(successStep("GAZE", dice, rr)), if (res == RollResult.FAILURE) "NOTHING" else "BLOOD", if (res == RollResult.FAILURE) Tone.BAD else Tone.GOOD)
            if (res != RollResult.FAILURE) {
                val before = t.blood
                addBlood(t, if (before == 0) 1 else minOf(6, before * 2) - before, m)
                note("  Necrotic Gaze: Blood Markers on ${name(t)} $before -> ${t.blood}")
            } else note("  Necrotic Gaze fails")
        }
        "goetic-portal" -> {
            val (x, y) = a.cmd.split(':')[0].split(',').map { it.toInt() }
            val oldPos = m.pos
            m.pos = Pos(x, y)
            note("  ${name(m)} steps through a Goetic Portal to $x,$y")
            if (t != null && t.alive && !cannotBeMoved(t)) {
                val spot = board.neighbors(m.pos).filter { walkable(it, t) && !board.dangerous(it) }.minByOrNull { cheb(it, oldPos) }
                if (spot != null) { t.pos = spot; note("  ${name(t)} is dragged through the portal to ${spot.x},${spot.y}") }
            }
        }
        "left-hand-path" -> { val (x, y) = a.cmd.split(',').map { it.toInt() }; m.pos = Pos(x, y); note("  ${name(m)} steps through the Left-Hand Path to $x,$y") }
        "slavemaster" -> {
            t!!
            val parts = a.cmd.split(':')
            when (parts[0]) {
                "sacrifice" -> { t.status = Status.OUT; note("  ${name(t)} is sacrificed") ; checkElimination() }
                "move" -> {
                    val foes = enemiesOf(t)
                    val plans = allMovePlansFor(t)
                    val best = plans.filter { (_, pl) -> planHazards(t, pl).isEmpty() }.keys
                        .minWithOrNull(compareBy({ c -> foes.minOfOrNull { e -> cheb(c, e.pos) } ?: 0 }, { it.y }, { it.x }))
                    if (best != null) { t.pos = best; note("  ${name(t)} moves toward the enemy") }
                }
                "fight" -> { val v = model(parts[1].toInt()); val w = data.weapon(parts[2]); offTurn(OffTurn.COMMANDED) { repeat(cleaveCount(w)) { if (!over && v.alive && t.alive && near(t, v)) resolveAttack(t, w, v, rng) } } }
                "shoot" -> { val v = model(parts[1].toInt()); offTurn(OffTurn.COMMANDED) { if (!over) resolveAttack(t, data.weapon(parts[2]), v, rng) } }
            }
        }
        "exquisite-pain" -> addBlood(t!!, a.cost, m)
        "what-is-yours-is-mine" -> { val n = minOf(a.cost, t!!.blood); t.blood -= n; m.blood = minOf(6, m.blood + n) }
        "coveted-position" -> { val p = m.at; m.at = t!!.at; t.at = p }
        "light-of-samael" -> {
            t!!
            val from = t.pos
            applyHazardInjury(t, 0, rng, "is struck by the Light of Samael")
            if (t.alive && t.def.baseMm <= 40 && !cannotBeMoved(t)) {
                val dx = (from.x - m.pos.x).toDouble(); val dy = (from.y - m.pos.y).toDouble()
                val len = Math.hypot(dx, dy).coerceAtLeast(1.0)
                var pos = from
                for (i in 1..rng.d6()) {
                    val next = Pos(Math.round(from.x + dx / len * i).toInt(), Math.round(from.y + dy / len * i).toInt())
                    if (next == pos || !walkable(next, t) || climbs(pos, next)) break
                    pos = next
                }
                if (pos != from) { t.pos = pos; note("  ${name(t)} is driven back") }
            }
            checkElimination()
        }
        "undo-creation" -> {
            // Spell (Cost 3, Wrath p.37): the terrain piece gains DANGEROUS TERRAIN (FIRE) for the rest of the game.
            val spot = a.cmd.split(',').let { Pos(it[0].toInt(), it[1].toInt()) }
            val piece = undoPieces().firstOrNull { spot in it }
            if (piece != null) { board = board.withFire(piece); note("  Undo Creation: the terrain at ${spot.x},${spot.y} (${piece.size} cells) is DANGEROUS TERRAIN (FIRE) for the rest of the game") }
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
                note("  ${name(t)} fills its pockets: +$gain ducats for side ${if (t.side == 0) "A" else "B"} (${pocketed[t.side]} in all)")
            }
            checkElimination()
        }
        "burning-inferno" -> {
            t!!
            infernoCost = a.cost
            // A BLAST, FIRE, SCATTER Ranged Attack whose radius is the Sin Markers paid: the target and everything the blast reaches
            // (friends included) take a full Injury Roll with the weapon's keywords, so FIRE adds its extra Blood Marker to each of them.
            try { blast(m, data.weapon(INFERNO_ATTACK), t, a.cost, rng) } finally { infernoCost = 0 }
            checkElimination()
        }
    }
}

/** What an enemy's Warband Entry offers a Pyrite Mirror Pavise (Mocking Reflection): its ACTIONS from abilities, Goetic Powers included, never Battlekit. */
private val BORROWABLE = setOf("aim", "god-is-with-us", "arise-and-be-healed", "away-serpents", "blessed-psalm", "hold-your-fire", "set-mine", "fortify")
/** Brand of Moloch: the cost of the dearest Goetic Spell the model could cast for free that its Sin Markers cannot pay for now (0 if none). */
fun GameState.freeSpellGain(m: ModelState): Int =
    (m.def.abilities + act.borrowed).filter { it !in m.spellsCast }.mapNotNull { castCosts[it]?.max() }.filter { it > spellBlood(m.side) }.maxOrNull() ?: 0
private fun GameState.mockable(e: ModelState): Set<String> = e.def.abilities.filter { it in BORROWABLE || it in castCosts }.toSet()

/** SIM-19: the log line of a marker-removal ACTION, the marker lock when it kept Blood Markers on, and Virtuous Rewards (Tabot) when anything came off. */
private fun GameState.healed(m: ModelState, t: ModelState, r: MarkersRemoved, verb: String) {
    if (r.locked) note("  ${markerLock(t)}: the Blood Markers cannot be removed from ${name(t)}")
    if (r.total > 0) { note("${name(m)} $verb ${name(t)}: ${r.describe()}"); virtuousRewards(m) }
}
