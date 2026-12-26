package tc.engine.campaign

import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.roster.PowerClass
import tc.engine.roster.Rosters

/** The Exploration Skills (Rulebook p.59); a rule that gives one has the tag `EXPLORE:<name>`. */
enum class ExploreSkill { EXTRA, DUPLICATE, REROLL, SET, SEEK, BACK, LUCKY }

/** The Exploration Dice and Tables by games played (Rulebook p.58). */
object Exploration {
    fun dice(played: Int) = when { played <= 2 -> 3; played <= 5 -> 4; played <= 9 -> 5; else -> 6 }
    fun tables(played: Int) = when { played <= 2 -> listOf("common"); played <= 5 -> listOf("common", "rare"); played <= 9 -> listOf("rare"); else -> listOf("rare", "legendary") }

    /** How many times the warband has each Exploration Skill: from what it discovered, and from the Skills, abilities and Battlekit of its models. */
    fun skills(data: GameData, w: CampaignWarband): Map<ExploreSkill, Int> {
        val from = w.perks + w.models.flatMap { m -> m.def(data, w.variant).let { it.abilities + it.gear } } + w.arsenal.map { it.id }
        return from.flatMap { id -> data.rules[id]?.tags.orEmpty().filter { it.startsWith("EXPLORE:") } }.map { ExploreSkill.valueOf(it.removePrefix("EXPLORE:")) }.groupingBy { it }.eachCount()
    }
}

/** The Exploration Step (Rulebook pp.58-63). */
internal fun PhaseRun.explore() {
    if (who in phase.reinforced) { note("campaign.note.no_exploration"); return }
    val played = players[who].played
    val has = Exploration.skills(data, band)
    fun has(s: ExploreSkill) = has[s] ?: 0
    val tables = Exploration.tables(played)
    // "You must choose which of the two Exploration Tables to use before you roll"
    val table = if (tables.size == 1) tables[0] else ask(Ask.EXPLORE_TABLE, Tr.t("campaign.ask.explore_table"), tables.map { opt(it, Tr.t("campaign.loctable.$it")) })
    val rows = CampaignTables.all.locations.getValue(table)

    val dice = MutableList(Exploration.dice(played) + has(ExploreSkill.EXTRA)) { rng.d6() }
    val rerolled = HashSet<Int>()
    var free = if (report.outcome == Outcome.WIN) 2 else 1
    val left = HashMap(has)
    var plus = 0
    fun use(s: ExploreSkill) { left[s] = left.getValue(s) - 1; free = 0 }   // the Exploration Roll is made before anything modifies it
    fun can(s: ExploreSkill) = (left[s] ?: 0) > 0
    while (true) {
        val n = dice.sum() + plus
        val loc = rows["$n"]
        val found = when { loc == null -> Tr.t("campaign.explore.nothing"); loc in band.journal -> Tr.t("campaign.explore.pillaged"); else -> Tr.t("campaign.loc.$loc") }
        val o = ArrayList<CampaignPrompt.Option>().apply { add(opt("go", Tr.t("campaign.opt.go"))) }
        for ((i, d) in dice.withIndex()) {
            fun o(id: String, vararg a: Pair<String, Any>) { o += opt("$id-$i" + (a.firstOrNull()?.let { "-${it.second}" } ?: ""), Tr.t("campaign.opt.$id", "d" to d, *a)) }
            if (free > 0 && i !in rerolled) o("reroll")
            if (can(ExploreSkill.REROLL)) o("again")
            if (can(ExploreSkill.SET)) for (to in 1..6) if (to != d) o("set", "to" to to)
            if (can(ExploreSkill.DUPLICATE)) o("dup")
            if (can(ExploreSkill.LUCKY)) o("lucky")
        }
        if (can(ExploreSkill.SEEK)) o += opt("seek", Tr.t("campaign.opt.seek"))
        if (can(ExploreSkill.BACK)) o += opt("back", Tr.t("campaign.opt.back"))
        if (o.size == 1) break
        val a = ask(Ask.EXPLORE, Tr.t("campaign.ask.explore", "n" to n, "dice" to dice.joinToString(", "), "found" to found), o, roll = CampaignPrompt.Explored(table, dice.toList(), plus)).split('-')
        val i = a.getOrNull(1)?.toInt() ?: 0
        when (a[0]) {
            "go" -> break
            "reroll" -> { free--; rerolled += i; dice[i] = rng.d6() }
            "again" -> { use(ExploreSkill.REROLL); dice[i] = rng.d6() }
            "set" -> { use(ExploreSkill.SET); dice[i] = a[2].toInt() }
            "dup" -> { use(ExploreSkill.DUPLICATE); dice += dice[i] }
            "seek" -> { use(ExploreSkill.SEEK); plus++ }
            "back" -> { use(ExploreSkill.BACK); plus-- }
            "lucky" -> {
                use(ExploreSkill.LUCKY)
                val to = rng.d6()
                if (ask(Ask.LUCKY, Tr.t("campaign.ask.lucky", "to" to to, "d" to dice[i]), listOf(opt(CampaignPhase.YES, "$to"), opt(CampaignPhase.NO, "${dice[i]}"))) == CampaignPhase.YES) dice[i] = to
            }
        }
    }
    val roll = dice.sum() + plus
    note("campaign.note.explored", "n" to roll, dice = dice.toList())
    val loc = rows["$roll"]
    if (loc == null) note("campaign.note.nothing")
    else if (loc in band.journal) note("campaign.note.pillaged", "loc" to "@loc:$loc")
    else {
        note("campaign.note.found", "loc" to "@loc:$loc")
        band = band.copy(journal = band.journal + loc)
        Discovery(this, loc).make()
    }
    val loot = 10 * roll + 10 * band.perks.count { it == MANNA }
    note("campaign.note.loot", "n" to loot)
    band = band.copy(strongbox = band.strongbox + loot)
}

/** What each Location gives (Rulebook pp.60-63). Things found are free and count nothing toward the Threshold; the limits and stipulations of the armouries hold for them (p.59). */
private class Discovery(val run: PhaseRun, val loc: String) {
    private val data = run.data
    private val title = Tr.t("campaign.loc.$loc")
    private val fallen = run.band.faction in setOf("Heretic Legions", "Heretic Naval Raiders", "Black Grail", "Court")
    private fun o(key: String, vararg a: Pair<String, Any>) = CampaignPrompt.Option(key, Tr.t("campaign.opt.$key", *a))
    private fun choose(vararg o: CampaignPrompt.Option?): String = o.filterNotNull().let { l -> if (l.size == 1) l[0].id else run.ask(Ask.DISCOVERY, Tr.t("campaign.ask.discovery", "loc" to title), l) }

    private fun ducats(n: Int, dice: List<Int> = emptyList()) { run.band = run.band.copy(strongbox = run.band.strongbox + n); run.note("campaign.note.gain_ducats", "n" to n, dice = dice) }
    private fun glory(n: Int, dice: List<Int> = emptyList()) { run.band = run.band.copy(glory = run.band.glory + n); run.note("campaign.note.gain_glory", "n" to n, dice = dice) }
    private fun perk(id: String, note: String = "gain_perk", vararg a: Pair<String, Any>) {
        run.band = run.band.copy(perks = run.band.perks + id)
        run.note("campaign.note.$note", *(if (note == "gain_perk") arrayOf<Pair<String, Any>>("rule" to "@$id") else a))
    }
    private fun trade(n: Int) = perk("$GLORY_CAP$n", "gain_trade", "n" to n)

    private fun item(id: String) = Item(run.band.nextId, id, free = true)
    private fun fits(id: String) = Quartermaster.room(data, run.band, id)
    private val stock by lazy { Quartermaster.stock(data, run.band) }
    private fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
    private fun add(id: String) { run.band = run.band.copy(arsenal = run.band.arsenal + item(id), nextId = run.band.nextId + 1); run.note("campaign.note.gain_item", "rule" to "@$id") }
    /** A named thing of the armouries: only if the warband may have it. */
    private fun given(id: String): Boolean = (id in stock && fits(id)).also { if (it) add(id) }

    /** One or more ([most]) pieces of the armouries, worth up to [worth] in all, each [ok]; [cheaper]: what a Weapon costs less. */
    private fun pick(worth: Int, most: Int, inGlory: Boolean, cheaper: Int = 0, ok: (String) -> Boolean = { true }) {
        var left = worth
        for (k in 1..most) {
            val may = stock.filter(ok).mapNotNull { id ->
                val p = Quartermaster.price(data, run.band, id)
                // "you cannot take anything that has a cost in ☼, or vice-versa" (p.59)
                val c = if (inGlory) p.glory.takeIf { p.ducats == 0 && "GLORY" in tags(id) } else p.ducats.takeIf { p.glory == 0 }
                c?.let { if (id in data.weapons && cheaper > 0) maxOf(1, it - cheaper) else it }?.takeIf { it in 1..left }?.let { id to it }
            }.filter { fits(it.first) }
            if (may.isEmpty()) break
            val mark = if (inGlory) "☼" else "👑"
            val a = run.ask(Ask.PICK, Tr.t("campaign.ask.pick", "loc" to title, "left" to "$left $mark"),
                may.map { (id, c) -> CampaignPrompt.Option(id, Tr.t("campaign.opt.item", "item" to shownRule(data, id), "cost" to "$c $mark")) } + o("enough"))
            if (a == "enough") break
            left -= may.first { it.first == a }.second
            add(a)
        }
    }
    private fun gloryItem(worth: Int) = pick(worth, 1, inGlory = true)
    private fun model(among: List<CampaignModel>, optional: Boolean = false) = run.pick(Ask.DISCOVERY_MODEL, Tr.t("campaign.ask.discovery_model", "loc" to title), among, if (optional) Tr.t("campaign.nobody") else null)

    fun make() {
        val faction = run.band.faction
        when (loc) {
            "moonshine-stash" -> when (choose(o("distribute").takeIf { faction in setOf("New Antioch", "Trench Pilgrims", "Procession") }, o("destroy").takeIf { !fallen }, o("sell", "n" to 30))) {
                "distribute" -> perk("moonshine")
                "destroy" -> { val done = ArrayList<Int>(); while (done.size < 2) { val m = model(run.band.models.filter { with(run) { it.elite() } && it.id !in done }, optional = true) ?: break; done += m.id }; done.forEach { run.gain(it, 1) } }
                else -> ducats(30)
            }
            "heavy-weapons-cache" -> when (choose(o("surplus"), o("glory_item", "n" to 5))) {
                "surplus" -> heavy()
                else -> gloryItem(5)
            }
            "trench-shrine" -> when (choose(CampaignPrompt.Option("troop-flag", shownRule(data, "troop-flag")).takeIf { "troop-flag" in stock && fits("troop-flag") }, CampaignPrompt.Option("field-shrine", shownRule(data, "field-shrine")).takeIf { "field-shrine" in stock && fits("field-shrine") }, o("glory", "n" to 2))) {
                "troop-flag" -> add("troop-flag"); "field-shrine" -> add("field-shrine"); else -> glory(2)
            }
            "ruined-house" -> when (choose(o("equipment", "n" to 30), o("glory_item", "n" to 7))) { "equipment" -> pick(30, 99, inGlory = false) { "EQUIPMENT" in tags(it) }; else -> gloryItem(7) }
            "survivor" -> survivor()
            "fallen-soldier" -> {
                pick(15, 1, inGlory = false) { id -> data.weapons[id].let { it != null && it.kind == WeaponKind.RANGED && "GRENADE" !in it.tags } }
                given("combat-helmet"); given("standard-armour")
                val d = run.rng.d6()
                if (d >= 4) thing(listOf("medi-kit", "mountaineer-kit", "shovel-kit"), listOf(d))
            }
            "trench-merchant" -> when (choose(o("glory", "n" to 2), o("trade", "n" to 5))) { "glory" -> glory(2); else -> trade(5) }
            "map-bag" -> perk("explore-re-roll")
            "snipers-lair" -> when (faction) {
                "New Antioch", "Trench Pilgrims", "Procession" -> if (!thing(listOf("sniper-rifle", "sniper-scope"))) data.itemCost(faction, "sniper-rifle").let { if (it > 0) ducats(it) }
                "Sultanate" -> listOf("siege-jezzail", "alchemical-ammunition", "cloak-of-alamut").forEach(::orItsCost)
                "Black Grail" -> listOf("corruption-belcher", "field-shrine").forEach(::orItsCost)
                "Court" -> orItsCost("ophidian-rifle")
                else -> orItsCost("automatic-rifle")
            }
            "fallen-knight" -> when (val a = choose(*listOf("sword-axe", "polearm").map { CampaignPrompt.Option(it, Tr.t("campaign.opt.knight_loot", "a" to shownRule(data, "reinforced-armour"), "b" to shownRule(data, "trench-shield"), "c" to shownRule(data, "combat-helmet"), "item" to shownRule(data, it))) }.toTypedArray(), o("glory", "n" to 2))) {
                "glory" -> glory(2)
                else -> listOf("reinforced-armour", "trench-shield", "combat-helmet", a).forEach { given(it) }
            }
            "forgotten-strongbox" -> when (choose(o("battlekit", "n" to 120), o("glory_items", "n" to 9))) { "battlekit" -> pick(120, 99, inGlory = false); else -> pick(9, 99, inGlory = true, cheaper = 1) }

            "angelic-instrument" -> add("angelic-instrument")
            "radio-post" -> perk("explore-extra-dice")
            "pot-of-manna" -> perk(MANNA, "gain_manna")
            "alchemist-workshop" -> add("curative-fluids")
            "black-market" -> trade(8)
            "book-of-golems" -> golem()
            "ruined-church" -> when (choose(o("glory", "n" to 4), o("glory_item", "n" to 10))) { "glory" -> glory(4); else -> gloryItem(10) }
            "stash-of-drugs" -> { val pilgrim = faction == "Trench Pilgrims" || faction == "Procession"
                when (choose(o("indulge").takeIf { !pilgrim }, o("sell", "n" to 120).takeIf { !pilgrim }, o("glory", "n" to 4))) { "indulge" -> perk("indulgence"); "sell" -> ducats(120); else -> glory(4) } }
            "saints-reliquary" -> add("saintly-relic")
            "captive" -> when (choose(o("ransom", "n" to 100), o("glory", "n" to 4), o("glory_item", "n" to 8), o("indenture"))) { "ransom" -> ducats(100); "glory" -> glory(4); "glory_item" -> gloryItem(8); else -> perk("explore-set-dice") }
            "resurrection-machines" -> add("salvaged-resurrection-machine")

            "battlefield-of-corpses" -> pick(100, 2, inGlory = false)
            "esoteric-library" -> when (choose(o("glory_dice").takeIf { !fallen }, o("plague").takeIf { faction == "Black Grail" }, o("sell_dice"), o("study").takeIf { fallen && faction != "Black Grail" })) {
                "glory_dice" -> run.rng.d6().let { d -> glory(3 + (d + 1) / 2, listOf(d)) }
                "plague" -> perk("unleashed-plague")
                "study" -> perk("goetic-study")
                else -> List(6) { run.rng.d6() }.let { ducats(10 * it.sum(), it) }
            }
            "hidden-passages" -> perk("explore-duplicate")
            "alchemical-book" -> when (choose(o("fire_shields").takeIf { run.band.variant != "wisdom" }, o("sell", "n" to 150), o("sell_glory", "n" to 5), o("formulas").takeIf { run.band.variant == "wisdom" })) {
                "fire_shields" -> perk(FIRE_SHIELDS, "gain_shields"); "sell" -> ducats(150); "sell_glory" -> glory(5); else -> perk(FORMULAS_CHEAPER, "gain_formulas")
            }
            "black-network" -> trade(12)
            "treasure-of-the-holies" -> { val d = run.rng.d6(); cvp((d + 1) / 2, listOf(d)); perk(GIFT, "gain_gift") }
            "skull-of-a-saint" -> add(if (fallen) "screaming-skull" else "skull-relic")
            "samsons-hair" -> add("lock-of-samsons-hair")
            "patrons-visit" -> {
                val most = minOf(10, run.band.glory)
                if (most > 0) run.ask(Ask.EXCHANGE, Tr.t("campaign.ask.exchange", "loc" to title), (0..most).map { CampaignPrompt.Option("$it", "$it") }).toInt().let { n -> if (n > 0) { run.band = run.band.copy(glory = run.band.glory - n); cvp(n) } }
            }
            "holy-dna" -> treat("holy-dna")
            "golgotha-tektites" -> if (faction == "New Antioch" && choose(o("tektites"), o("glory", "n" to 15)) == "glory") glory(15) else tektites()
            "forbidden-fruit" -> fruit()
            else -> error("no such location: $loc")
        }
    }

    private fun cvp(n: Int, dice: List<Int> = emptyList()) { run.players[run.who] = run.players[run.who].let { it.copy(cvp = it.cvp + n) }; run.note("campaign.note.gain_cvp", "n" to n, dice = dice) }

    /** A HEAVY piece of the armouries, whatever it costs in ducats or ☼; not a Glory Item of the campaign. */
    private fun heavy() {
        val may = stock.filter { "HEAVY" in tags(it) && "GLORY" !in tags(it) && fits(it) }
        if (may.isNotEmpty()) add(run.ask(Ask.PICK, Tr.t("campaign.ask.discovery", "loc" to title), may.map { CampaignPrompt.Option(it, Tr.t("campaign.opt.item", "item" to shownRule(data, it), "cost" to Quartermaster.price(data, run.band, it).shown())) }))
    }
    /** One of [ids], those the warband may have; false: none. */
    private fun thing(ids: List<String>, dice: List<Int> = emptyList()): Boolean {
        val may = ids.filter { it in stock && fits(it) }
        if (may.isEmpty()) return false
        add(if (may.size == 1) may[0] else run.ask(Ask.PICK, Tr.t("campaign.ask.discovery", "loc" to title), may.map { CampaignPrompt.Option(it, shownRule(data, it)) }))
        return true
    }
    /** "If there are any items you are not allowed to add ... add their Cost in 👑 to your Strongbox instead" (Sniper's Lair, p.60). */
    private fun orItsCost(id: String) { if (!given(id)) data.itemCost(run.band.faction, id).let { if (it > 0) ducats(it) } }

    private fun survivor() {
        val w = run.band
        val may = Quartermaster.entries(data, w).filter { id -> data.models.getValue(id).let { it.baseCost in 1..30 && it.glory == 0 && "ELITE" !in it.keywords && "MERCENARY" !in it.keywords } }
            .filter { id -> val (m, n) = Quartermaster.recruit(data, w, id); Quartermaster.joins(data, w, m, n, run.round + 1) }
        if (may.isEmpty()) return
        val id = if (may.size == 1) may[0] else run.ask(Ask.PICK, Tr.t("campaign.ask.discovery", "loc" to title), may.map { CampaignPrompt.Option(it, Names.modelNamed(data.models.getValue(it).name)) })
        val (m, n) = Quartermaster.recruit(data, w, id)
        join(m.copy(kit = m.kit.filter { "INNATE" in tags(it.id) }, paidDucats = 0, paidGlory = 0), n)
    }
    private fun join(m: CampaignModel, next: Int) { run.band = run.band.copy(models = run.band.models + m, nextId = next); run.note("campaign.note.joins", m = m) }

    /** The Book of Golems (p.61): a Takwin Homunculus with Human Hands and Formulas worth up to 50 ducats. Not the Enslaved Mind, whose Fireteam only the House of Wisdom has. */
    private fun golem() {
        var n = run.band.nextId
        val made = ArrayList<Item>().apply { add(Item(n++, "formula-human-hands", free = true, bound = true)) }
        val tag = Rosters.factionTag(run.band.faction)
        fun golem() = CampaignModel(n, base = "takwin-homunculus", upgrades = made.toList(), gifts = listOf(GameData.GOLEM + tag))
        var left = 50
        while (true) {
            val may = data.rules.values.filter { r -> PowerClass.has(r.tags, PowerClass.FORMULA) && r.id != "formula-enslaved-mind" && r.cost <= left && made.none { it.id == r.id || "NOT:${r.id}" in tags(it.id) } && r.tags.none { t -> t.startsWith("NOT:") && made.any { it.id == t.removePrefix("NOT:") } } &&
                r.tags.filter { it.startsWith("NEEDS:") }.all { t -> t.removePrefix("NEEDS:").split('+').all { need -> made.any { it.id == need } } } }
            if (may.isEmpty()) break
            val a = run.ask(Ask.PICK, Tr.t("campaign.ask.formula", "loc" to title, "left" to left), may.map { CampaignPrompt.Option(it.id, Tr.t("campaign.opt.item", "item" to shownRule(data, it.id), "cost" to "${it.cost} 👑")) } + o("enough"))
            if (a == "enough") break
            left -= data.rule(a).cost; made += Item(n++, a, free = true, bound = true)
        }
        join(golem(), n + 1)
    }

    private fun treat(id: String): CampaignModel? {
        val m = model(run.band.models.filter { id !in it.gifts }) ?: return null
        run.put(m.copy(gifts = m.gifts + id)); run.note("campaign.note.treated", "rule" to "@$id", m = m)
        return run.model(m.id)
    }

    private fun tektites() {
        for (k in 1..2) {
            val suits = (run.band.arsenal.map { null to it } + run.band.models.flatMap { m -> m.kit.map { m to it } }).filter { (_, i) -> i.mark == null && "ARMOUR" in tags(i.id) }
            if (suits.isEmpty()) return
            val a = run.ask(Ask.PICK, Tr.t("campaign.ask.discovery", "loc" to title), suits.map { (m, i) -> CampaignPrompt.Option("${i.uid}", shownRule(data, i.id) + if (m == null) "" else " (${with(run) { m.shown() }})") } + o("enough"))
            if (a == "enough") return
            val (_, i) = suits.first { "${it.second.uid}" == a }; val done = i.copy(mark = TEKTITES)
            run.band = run.band.let { w -> w.copy(arsenal = w.arsenal.map { if (it.uid == i.uid) done else it }, models = w.models.map { m -> m.copy(kit = m.kit.map { if (it.uid == i.uid) done else it }) }) }
            run.note("campaign.note.tektites", "rule" to "@${i.id}")
        }
    }

    private fun fruit() {
        val m = treat("fruit-of-knowledge") ?: return
        val t = CampaignTables.all
        val all = t.skills.values.flatten() - CampaignTables.PATRON + t.patrons.flatMap { it.skills } + data.rules.keys.filter { it.startsWith("explore-") }
        val may = all.distinct().filter { run.canLearn(m, it) }
        run.learn(m.id, run.ask(Ask.SKILL, Tr.t("campaign.ask.skill", "m" to with(run) { m.shown() }), may.map { CampaignPrompt.Option(it, shownRule(data, it)) }, m))
    }
}
