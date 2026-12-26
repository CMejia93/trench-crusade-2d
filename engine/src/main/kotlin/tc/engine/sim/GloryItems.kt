package tc.engine.sim

import tc.engine.data.Effect
import tc.engine.data.Stat
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.play.LogText.DETAIL

// RULES-37: what the campaign-only Glory Items of the Rulebook (pp.65-75) do in a match. New state is in GameState.kt.

private fun GameState.pilgrim(m: ModelState) = "PILGRIM" in m.def.keywords

// ---------- Armoured Sanctum (Rulebook pp.67-68) ----------
/** The cells of a Sanctum whose top-left cell is [anchor]: an 80mm base, three cells by three here. */
internal fun sanctumCells(anchor: Pos): Set<Pos> = (0..2).flatMap { dx -> (0..2).map { dy -> Pos(anchor.x + dx, anchor.y + dy) } }.toSet()

/** The top-left cells where a Sanctum stands wholly inside [side]'s Deployment Zone, on open, empty ground (the same ground an Altar needs). */
fun GameState.sanctumAnchors(side: Int): List<Pos> {
    val two = altarAnchors(side)
    return two.filter { a -> Pos(a.x + 1, a.y) in two && Pos(a.x, a.y + 1) in two && Pos(a.x + 1, a.y + 1) in two }.sortedWith(compareBy({ it.y }, { it.x }))
}

/** Place of Worship: after [m] is deployed its player may set up the Sanctum it carries. The suggested place, the AI's: as near the enemy as the zone allows, beside its bearer. */
internal fun GameState.deploySanctum(m: ModelState, ask: ((CellCard) -> Pos)? = null) {
    if (!hasKit(m, SANCTUM) || SANCTUM in m.usedUp) return
    val anchors = sanctumAnchors(m.side)
    if (anchors.isEmpty()) return
    val front = if (Deployment.isLeft(this, m.side)) 1 else -1
    val best = anchors.minWith(compareBy({ cheb(Pos(it.x + 1, it.y + 1), m.pos) - it.x * front }, { it.y }, { it.x }))
    val rule = Names.rule("Armoured Sanctum")
    val card = CellCard(m, rule, Tr.t("card.glory.sanctum_where"), anchors, best, m.pos, Tr.t("card.sultanate.keep_carrying_it"))
    val at = (if (ask != null) ask(card) else choosers[m.side]?.chooseCell(this, card)) ?: best
    if (at !in anchors) return
    val cells = sanctumCells(at)
    board = board.withPieces(cells); m.usedUp += SANCTUM; sanctums += GameState.Sanctum(m.id, cells)
    note(Tr.t("log.glory.sanctum_set_up", "m" to name(m), "rule" to rule, "x" to at.x, "y" to at.y))
}
internal const val SANCTUM = "armoured-sanctum"

/** The AI's set-up in a game that is not deployed by hand. */
internal fun GameState.autoSanctums() {
    beelzebubsGifts { _, card -> card.suggested }
    for (m in models.filter { hasKit(it, SANCTUM) && it.onTable && !it.awaiting }) deploySanctum(m) { it.suggested }
}

private fun GameState.sanctumWithin(m: ModelState, inches: Int) = sanctums.any { s -> s.cells.any { toCell(m, it) <= inches + Geometry.EPS } }

/**
 * The end of a PILGRIM's Activation: Eat of His Flesh takes 1 Blood Marker off within 1" of a Sanctum (whichever side set it up: the page does not say friendly);
 * Supplication under Fire lets its player take it Down within 4" (no Blood Marker: no Injury Roll put it there). The AI stays on its feet.
 */
internal fun GameState.sanctumEnd(m: ModelState, rng: Rng?) {
    if (sanctums.isEmpty() || !m.alive || !m.onTable || !pilgrim(m)) return
    if (m.blood > 0 && !presenceBlocks(m) && sanctumWithin(m, 1)) {
        removeMarkers(m, 1, MarkerKinds.BLOOD)
        note(DETAIL + Tr.t("log.glory.eat_of_his_flesh", "rule" to Names.heading("Eat of His Flesh"), "m" to name(m), "blood" to m.blood))
    }
    if (m.status != Status.ACTIVE || !sanctumWithin(m, 4)) return
    val rule = Names.heading("Supplication under Fire")
    val card = ChoiceCard(rule, Tr.t("card.glory.supplication", "m" to m.def.name), listOf(Tr.t("card.glory.supplication_no"), Tr.t("card.glory.supplication_yes")), 0)
    if ((choosers[m.side]?.choose(this, card) ?: card.suggested) != 1) return
    note(DETAIL + Tr.t("log.glory.supplication_down", "rule" to rule, "m" to name(m)))
    if (rng != null) takeDown(m, rng) else m.status = Status.DOWN
}

/** Supplication under Fire: a Down PILGRIM Activated within 4" of a Sanctum gets a Blessing Marker (always worth having, so nobody is asked). */
internal fun GameState.sanctumStart(m: ModelState) {
    if (sanctums.isEmpty() || m.status != Status.DOWN || !m.onTable || m.inside || !pilgrim(m) || !sanctumWithin(m, 4)) return
    if (addBlessing(m) > 0) note(DETAIL + Tr.t("log.glory.supplication_blessing", "rule" to Names.heading("Supplication under Fire"), "m" to name(m), "blessing" to m.blessing))
}

// ---------- Horn of Joshua (Rulebook p.70) ----------
internal const val HORN_OF_JOSHUA = "horn-of-joshua"
/**
 * The terrain pieces the Horn can bring down from here: up to 8" by 8" and within 12"; not an objective nor a piece the scenario fixes in place, and not Battlekit
 * set up on the table. The page asks for no Line of Sight. Each by the cell nearest [m].
 */
internal fun GameState.hornPieces(m: ModelState): Map<Pos, Set<Pos>> = undoPieces()
    .filter { pc -> pc.none { c -> board.featureAt(c)?.let { it.isObjective || it.fixed } == true } && scenario.objectives.none { o -> board.objectiveArea(o).any { it in pc } } }
    .mapNotNull { pc -> pc.filter { toCell(m, it) <= 12 + Geometry.EPS }.minWithOrNull(compareBy({ toCell(m, it) }, { it.up }, { it.y }, { it.x }))?.let { it to pc } }
    .sortedWith(compareBy({ toCell(m, it.first) }, { it.first.y }, { it.first.x })).toMap()

/** Blow Thy Horn, once the Risky roll has succeeded: an Injury Roll for each model in contact with [piece], then it is gone and whoever stood on it Falls. */
internal fun GameState.blowHorn(m: ModelState, piece: Set<Pos>, rng: Rng) {
    m.usedUp += HORN_OF_JOSHUA
    val victims = chargeVictims(piece)
    val at = piece.minWith(compareBy({ it.up }, { it.y }, { it.x }))
    note(Tr.t("log.glory.horn", "m" to name(m), "rule" to Names.rule("Horn of Joshua"), "x" to at.x, "y" to at.y, "n" to victims.size))
    val high = (victims + models.filter { it.onTable && it.level != 0 }).distinct().associateWith { standHeight(it.pos, it) }
    for (v in victims) if (!over && v.alive) applyHazardInjury(v, 0, rng, Tr.t("card.glory.horn_injury", "rule" to Names.rule("Horn of Joshua")))
    destroyPieces(piece, rng, high)
    active?.let { a -> if (a.status == Status.OUT) endAct(EndReason.OUT_OF_ACTION) else if (a.status == Status.DOWN) endAct(EndReason.TAKEN_DOWN) }
    checkElimination()
}

// ---------- Trenchant Galero (Rulebook p.75) ----------
/** Trenchant Defense: a Blessing Marker beside the wearer before an Injury Roll with SHRAPNEL is made for it. */
internal fun GameState.galeroBlessing(t: ModelState) {
    if (!hasKit(t, "trenchant-galero") || !t.alive) return
    if (addBlessing(t) > 0) note(DETAIL + Tr.t("log.glory.galero", "rule" to Names.heading("Trenchant Defense"), "t" to name(t), "blessing" to t.blessing))
}

// ---------- Writ of Absolution (Rulebook p.75) ----------
internal const val WRIT = "writ-of-absolution"
/** The dead man's code went off after its bearer had fallen: the model leaves the Warband Roster ([tc.engine.campaign.MatchReport]). */
const val ABSOLVED = "absolved"
private fun GameState.deviceLeft(m: ModelState) = "martyrdom-device" in m.def.gear && "martyrdom-device" !in m.usedUp

/** Words of Absolution: the models with an unused Martyrdom Device within 8" of [m], and the fallen ones whose Marker is. The page does not say friendly. */
internal fun GameState.absolvable(m: ModelState): List<ModelState> =
    models.filter { it !== m && it.alive && it.onTable && deviceLeft(it) && within(m, it, WRIT_REACH) } +
        deviceMarkers.filter { toPoint(m, it.pos) <= WRIT_REACH + Geometry.EPS }.map { model(it.model) }
internal const val WRIT_REACH = 8

/** Rhadamanthine Presence: +1 DICE on the Dash of an Ecclesiastic Prisoner with a Martyrdom Device within 8" of a model with a Writ. */
internal fun GameState.rhadamanthine(m: ModelState) = m.def.id.endsWith("ecclesiastic-prisoner") && "martyrdom-device" in m.def.gear &&
    models.any { hasKit(it, WRIT) && it.alive && it.onTable && within(it, m, WRIT_REACH) }

/** [m] has just gone Out of Action with an unused Martyrdom Device: a Marker takes its place when its side has a Writ of Absolution left. */
internal fun GameState.leaveDevice(m: ModelState) {
    if (!deviceLeft(m) || m.pos.x < 0 || models.none { it.side == m.side && it.alive && it !== m && hasKit(it, WRIT) }) return
    deviceMarkers += GameState.DeviceMarker(m.id, m.pos, m.at)
    note(DETAIL + Tr.t("log.glory.device_marker", "m" to name(m), "rule" to Names.rule("Martyrdom Device")))
}

/** The Detonate ACTION a Writ makes [t] take, or its Marker's: the Marker is then removed and its model lost to the warband. */
internal fun GameState.absolve(t: ModelState, rng: Rng) {
    val mark = deviceMarkers.firstOrNull { it.model == t.id } ?: return offTurn(OffTurn.MINE) { detonate(t, rng) }
    deviceMarkers.remove(mark)
    t.pos = mark.pos; t.at = mark.at
    t.usedUp += "martyrdom-device"; t.usedUp += ABSOLVED
    note(Tr.t("log.glory.device_marker_detonates", "m" to name(t), "rule" to Names.rule("Martyrdom Device")))
    offTurn(OffTurn.MINE) { for ((v, extra) in detonateVictims(t)) if (!over && v.alive) resolveAttack(t, MARTYRDOM_BLAST[extra], v, rng, skipHit = true) }
}

// ---------- Armour of Cobar (Rulebook p.67) ----------
/** Lead to Death: a Blessing Marker for each friendly bearer on the battlefield when [m] goes Out of Action. */
internal fun GameState.leadToDeath(m: ModelState) {
    for (b in models) if (b.side == m.side && b !== m && b.alive && b.onTable && hasKit(b, "armour-of-cobar") && addBlessing(b) > 0)
        note(DETAIL + Tr.t("log.glory.lead_to_death", "rule" to Names.heading("Lead to Death"), "b" to name(b), "m" to name(m), "blessing" to b.blessing))
}

// ---------- Demonic Aura Grenade (Rulebook p.69) ----------
internal const val DEMONIC_AURA = "demonic-aura-grenade"

// ---------- The Mark of Cain (Rulebook p.73) ----------
internal const val MARK_OF_CAIN = "mark-of-cain"
/** A Blood Marker is being put next to [t]. */
internal fun GameState.markOfCain(t: ModelState) { if (cainOwed >= 0 && MARK_OF_CAIN in t.def.gear) cainOwed++ }
/**
 * Retribution, once the ACTION is over: as many Blood Markers next to [taker], the model that took it, as it put next to a bearer. The page says "a model": a friend's
 * ACTION and the bearer's own count too. The markers it hands out are no ACTION's, so two Marks do not answer each other.
 */
internal fun GameState.retribution(taker: ModelState?) {
    val n = cainOwed; cainOwed = -1
    if (n <= 0 || taker == null || !taker.alive) return
    note(DETAIL + Tr.t("log.glory.retribution", "rule" to Names.heading("Retribution"), "m" to name(taker), "n" to n))
    addBlood(taker, n)
}

// ---------- Armour of the Fly (Rulebook p.67) ----------
internal const val SUCKED_DRY = "sucked-dry"
/** Sucked Dry: the extra Melee Attack after a Fight ACTION. The page names no weapon for it, so none adds to it: +1 DICE and nothing else. */
internal val SUCKED_DRY_ATTACK = WeaponDef(id = SUCKED_DRY, name = "Sucked Dry", kind = WeaponKind.MELEE, hands = 0, tags = listOf("INNATE"), effects = listOf(Effect(Stat.HIT_DICE, 1)))

// ---------- Beelzebub's Embrace (Rulebook p.68) ----------
internal const val EMBRACE_ATTACK = "beelzebubs-embrace-attack"

// ---------- Blessings of Beelzebub (Rulebook p.68) and Cup of Filth (p.69) ----------
/** The Grail Strains a Lord of Tumours can favour, the one that helps most per model first. */
internal val STRAINS = listOf("hellfly-host" to "Hellfly Host", "tapeworm-throng" to "Tapeworm Throng", "leech-grip" to "Leech Grip", "bolgias-gut" to "Bolgias Gut")
/** Whether [m] has the Grail Strain [strain] and its side's Blessings of Beelzebub favour it. */
internal fun GameState.favoured(m: ModelState, strain: String) = favouredStrain[m.side] == strain && strain in m.def.abilities
/** The Burst of [b]: without its -1 INJURY DICE when Bolgias Gut is favoured. */
internal fun GameState.gutBurst(b: ModelState): WeaponDef = if (favoured(b, "bolgias-gut")) GUT_BURST.copy(effects = GUT_BURST.effects.filter { it.stat != Stat.INJ_DICE }) else GUT_BURST
/** Leech Grip Favoured: D3 Blood Markers on [m], which retreats from [e]. */
internal fun GameState.leechGrip(m: ModelState, e: ModelState, rng: Rng): Int {
    val n = (d6(e.side, rng) + 1) / 2
    note(DETAIL + Tr.t("log.glory.leech_grip", "rule" to Names.heading("Leech Grip Favoured"), "m" to name(m), "n" to n))
    return n
}

/** What is chosen before deployment: the favoured Strain, then who drinks from the Cup of Filth: 1 ELITE model, or up to 4 Thralls. */
internal fun GameState.beelzebubsGifts(choose: (ModelState, ChoiceCard) -> Int) {
    for (m in models.filter { it.alive && hasKit(it, "blessings-of-beelzebub") && favouredStrain[it.side] == null }) {
        val counts = STRAINS.map { (id, _) -> models.count { it.side == m.side && it.alive && id in it.def.abilities } }
        val card = ChoiceCard(Names.heading("Favoured Strain"), Tr.t("card.glory.strain_ask"), STRAINS.mapIndexed { i, s -> Tr.t("card.glory.strain_option", "strain" to Names.rule(s.second), "n" to counts[i]) }, counts.indices.maxByOrNull { counts[it] * 10 - it }!!)
        val pick = STRAINS.getOrNull(choose(m, card)) ?: STRAINS[card.suggested]
        favouredStrain[m.side] = pick.first
        note(Tr.t("log.glory.strain", "rule" to Names.heading("Favoured Strain"), "m" to name(m), "strain" to Names.rule(pick.second)))
    }
    for (m in models.filter { it.alive && hasKit(it, "cup-of-filth") }) {
        fun thrall(x: ModelState) = x.def.id.startsWith("grail-thrall")
        var left = 4
        while (left > 0) {
            val can = models.filter { it.side == m.side && it.alive && it.id !in drankFilth && (thrall(it) || (left == 4 && "ELITE" in it.def.keywords)) }
            if (can.isEmpty()) break
            // the AI gives it to the Thralls when there are three or more, else to its best ELITE model
            val thralls = can.indices.filter { thrall(can[it]) }
            val auto = if (left < 4 || thralls.size >= 3) thralls.first() else can.indices.maxByOrNull { aiWorth(can[it]) * 100 - it }!!
            val card = ChoiceCard(Names.heading("Drink from the Cup"), Tr.t(if (left == 4) "card.glory.cup_ask" else "card.glory.cup_more", "n" to left), can.map { name(it) } + Tr.t("deploy.nobody"), auto)
            val x = can.getOrNull(choose(m, card)) ?: break
            drankFilth += x.id
            note(Tr.t("log.glory.cup", "rule" to Names.heading("Drink from the Cup"), "m" to name(x)))
            left = if (thrall(x)) left - 1 else 0
        }
    }
}

// ---------- Locust Spitter (Rulebook p.71) ----------
internal const val LOCUST_SPITTER = "locust-spitter"
/** The next model of the swarm: the closest one not in [bitten], friend or foe, within [left]" of [from] and in its Line of Sight. The shooter is neither. */
private fun GameState.swarmNext(from: ModelState, bitten: Set<Int>, left: Double): ModelState? = if (left <= Geometry.EPS) null else
    models.filter { it.onTable && it.id !in bitten && apart(from, it) <= left + Geometry.EPS && sees(from, it) }.minWithOrNull(compareBy<ModelState>({ apart(from, it) }, { it.id }))

/** Whom the swarm would reach after [t] as they stand now, in its order: what the preview shows and the AI weighs. */
fun GameState.swarmPath(a: ModelState, w: WeaponDef, t: ModelState): List<ModelState> {
    val out = ArrayList<ModelState>(); var at = t; var left = (w.range ?: 0) - shotGap(a, w, t)
    while (true) { val v = swarmNext(at, out.mapTo(hashSetOf(a.id, t.id)) { it.id }, left) ?: return out; left -= apart(at, v); out += v; at = v }
}

/** Devouring Swarm: after [t]'s Injury Roll, one for each next model, until the 18" are spent. A Critical counts for the first Injury Roll only. */
internal fun GameState.devouringSwarm(a: ModelState, w: WeaponDef, t: ModelState, rng: Rng) {
    val bitten = hashSetOf(a.id, t.id); var at = t; var left = (w.range ?: 0) - shotGap(a, w, t)
    while (!over) {
        val v = swarmNext(at, bitten, left) ?: return
        left -= apart(at, v); bitten += v.id; at = v
        note(DETAIL + Tr.t("log.glory.swarm", "rule" to Names.heading("Devouring Swarm"), "v" to name(v)))
        resolveAttack(a, w, v, rng, skipHit = true)
    }
}
