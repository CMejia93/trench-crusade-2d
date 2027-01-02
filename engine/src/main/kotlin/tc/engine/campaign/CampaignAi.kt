package tc.engine.campaign

import tc.engine.campaign.Quartermaster.Act
import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import tc.engine.roster.Rosters
import tc.engine.roster.Templates

/** The rivals' choices between games: it answers the prompts a person gets ([CampaignPrompt]) and trades with the acts a person has ([Quartermaster]). No dice of its own. */
object CampaignAi {
    /** Nothing is left for a rival to do at [v]: a person must answer, or the phase is over. */
    fun idle(v: PhaseView): Boolean = v.prompt?.let { v.now.players[it.player].human } ?: true

    /** Plays the Campaign Phase on until a person must answer or it is over. */
    fun play(data: GameData, c: Campaign, dice: CampaignPhase.Dice = CampaignPhase.SEEDED): PhaseView {
        var v = CampaignPhase.view(data, c, dice)
        while (true) {
            if (idle(v)) return v
            v = CampaignPhase.desk(v)?.let { d -> trade(data, d).fold(v) { x, a -> CampaignPhase.act(data, x.campaign, a, dice).first ?: x } } ?: v
            v = CampaignPhase.answer(data, v.campaign, answer(data, v), dice)
        }
    }

    // ---------- the prompts ----------
    fun answer(data: GameData, v: PhaseView): String {
        val q = v.prompt!!; val w = v.now.players[q.player].warband; val ids = q.options.map { it.id }
        fun best(among: List<String> = ids.filter { it.toIntOrNull() != null }, by: (CampaignModel) -> Double) = among.maxByOrNull { id -> w.models.firstOrNull { it.id == id.toInt() }?.let(by) ?: 0.0 } ?: ids.last()
        val m = w.models.firstOrNull { it.id == q.model }
        return when (q.ask) {
            Ask.RANSOM_ASK, Ask.RANSOM_PAY -> CampaignPhase.YES
            Ask.TRAUMA_REROLL -> if (q.about == null || q.about in MILD) CampaignPhase.NO else CampaignPhase.YES
            Ask.ENGINE -> if (q.about in GRAVE || m!!.scars >= 1) CampaignPhase.YES else CampaignPhase.NO
            Ask.PROMOTION_DIE -> best { it.worth(data, w) + 20.0 * it.promotionFails }
            Ask.TABLE -> m!!.def(data, w.variant).let { d ->
                val melee = (d.melee ?: -9) + (if (d.weapons.any { data.weapons[it]?.let { x -> x.kind == WeaponKind.MELEE && x.cost > 5 } == true }) 1 else 0)
                val ranged = if (d.ranged == null || d.weapons.none { data.weapons[it]?.kind == WeaponKind.RANGED }) -9 else d.ranged
                (if (ranged > melee) listOf("ranged", "stealth", "wildcard", "melee") else listOf("melee", "stealth", "wildcard", "ranged")).first { it in ids }
            }
            Ask.SKILL -> FAVOURITES.firstOrNull { it in ids } ?: ids.firstOrNull { !it.startsWith("explore-") } ?: ids.first()
            Ask.EXPERTISE -> if ((m!!.def(data, w.variant).melee ?: -9) >= (m.def(data, w.variant).ranged ?: -9)) Expertise.CHARGE.name else Expertise.MOVE.name
            Ask.DEED_XP, Ask.WAR_STORIES -> best { it.worth(data, w) - 15.0 * it.xp }
            Ask.REINFORCE -> reinforce(data, v, w, q.player)
            Ask.HOSPITAL -> best { it.scars * 1000.0 + it.worth(data, w) }
            Ask.EXPLORE_TABLE -> ids.last()
            Ask.EXPLORE -> explore(v, q)
            Ask.LUCKY -> if (q.options[0].text.toInt() > q.options[1].text.toInt()) CampaignPhase.YES else CampaignPhase.NO
            Ask.DISCOVERY -> DISCOVERIES.firstOrNull { it in ids } ?: ids.first()
            Ask.DISCOVERY_MODEL -> best { it.worth(data, w) }
            Ask.BARGAIN -> if (q.about in GRAVE || m!!.scars >= 2) ids.last() else CampaignPhase.NO
            Ask.CURSE -> CampaignPhase.YES
            Ask.PARTNER -> best { it.worth(data, w) }
            Ask.WORM -> ids.firstOrNull { it in GRAVE } ?: ids.first()
            Ask.SWAP -> "enough"
            Ask.SWAP_FOR -> ids.first()
            Ask.FREE_SKILL -> FAVOURITES.firstOrNull { it in ids } ?: ids.first()
            Ask.SKILL_ITEM -> ids.maxBy { data.itemCost(if (q.about == "imported-wares") "New Antioch" else w.faction, it) }
            Ask.PICK -> ids.filter { it != "enough" }.maxByOrNull { id -> if (id in data.weapons || id in data.rules) Quartermaster.price(data, w, id).let { it.ducats + 15 * it.glory } else 1 } ?: ids.last()
            Ask.EXCHANGE -> ids.last()
            Ask.RECRUIT, Ask.QUARTERMASTER -> CampaignPhase.DONE
        }
    }

    private val MILD = setOf("bitter-lessons", "injury-hardened", "injury-prominent-scar")
    private val GRAVE = setOf("dead", "captured", "injury-lost-arm", "injury-lost-an-eye", "injury-head-wound")
    /** Skills the match AI makes good use of, the best first. */
    private val FAVOURITES = listOf("melee-proficiency", "ranged-proficiency", "champion", "strength-of-samson", "relentless-charge", "dodge", "hard-as-nails", "headshot", "sharp-eyes", "hunter", "sprinter", "parry", "stand-firm", "sixth-sense", "far-shot", "point-blank",
        "gunslinger", "hip-shot", "surgical-strike", "athletic", "nimble", "scavenger", "friends-in-high-places", "glory-hound", "show-off", "war-luck", "tis-but-a-scratch")
    private val DISCOVERIES = listOf("battlekit", "indulge", "fire_shields", "sell_dice", "glory_dice", "ransom", "surplus", "glory", "reroll", "sword-axe", "equipment", "destroy", "sell", "tektites")

    private fun CampaignModel.worth(data: GameData, w: CampaignWarband): Double = def(data, w.variant).let { data.totalCost(it) + 15.0 * data.gloryCost(it) } + 8 * skills.size - 12 * scars

    /** Reinforcements when they give more than the Strongbox, the Arsenal and an average exploration would. */
    private fun reinforce(data: GameData, v: PhaseView, w: CampaignWarband, who: Int): String {
        val gain = w.threshold(v.now.round + 1) - w.models.sumOf { it.value }
        val lose = w.strongbox + w.arsenal.sumOf { Quartermaster.sale(data, w, it).ducats } + 35 * Exploration.dice(v.now.players[who].played) + 40
        return if (gain > lose) CampaignPhase.YES else CampaignPhase.NO
    }

    /** The change with the best roll to expect: 10 ducats a point, and a discovery is worth 90. */
    private fun explore(v: PhaseView, q: CampaignPrompt): String {
        val p = v.now.players[q.player]; val e = q.roll!!
        val rows = CampaignTables.all.locations.getValue(e.table)
        fun worth(n: Int) = 10.0 * n + (if (rows["$n"].let { it != null && it !in p.warband.journal }) 90 else 0)
        val n = e.dice.sum() + e.plus
        fun mean(d: Int) = (1..6).sumOf { worth(n - d + it) } / 6
        return q.options.maxBy { o ->
            val a = o.id.split('-'); val d = a.getOrNull(1)?.let { e.dice[it.toInt()] } ?: 0
            when (a[0]) { "go" -> worth(n); "reroll", "again" -> mean(d) - 0.5; "lucky" -> (1..6).sumOf { maxOf(worth(n), worth(n - d + it)) } / 6; "set" -> worth(n - d + a[2].toInt()); "dup" -> worth(n + d); "seek" -> worth(n + 1); else -> worth(n - 1) }
        }.id
    }

    // ---------- the Quartermaster ----------
    /** What the AI does at the desk [d0], in order: it uses what heals, hands out the Arsenal, sells the rest, makes good its losses and buys. */
    fun trade(data: GameData, d0: Quartermaster.Desk): List<Act> {
        var d = d0; val done = ArrayList<Act>()
        fun act(a: Act): Boolean { val r = Quartermaster.run(data, d, a); r.desk?.let { d = it; done += a }; return r.desk != null }
        fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
        fun dearest() = d.band.models.sortedByDescending { it.worth(data, d.band) }.map { it.id }

        if (!d.reinforcing) {
            for (i in d.band.arsenal.filter { it.id == "curative-fluids" || it.id == "salvaged-resurrection-machine" })
                d.band.models.filter { it.scars > 0 }.maxByOrNull { it.scars * 1000 + it.worth(data, d.band) }?.let { m -> if (!act(Act.Heal(i.uid, m.id, m.injuries.firstOrNull { it !in MILD }))) act(Act.Heal(i.uid, m.id)) }
            for (f in d.band.fallen.sortedByDescending { it.value }) act(Act.Raise(f.id))
            if (GIFT in d.band.perks) gloryItems(data, d).firstOrNull { act(Act.Buy(it, gift = true)) }
            outfit(data, { d }, ::act)
            for (i in d.band.arsenal.filter { "ARSENAL" !in tags(it.id) && it.id != Rosters.GUN_BATTERY }) act(Act.Sell(i.uid))
        }
        // losses made good, then growth: up to the models and ducats the next game lets it field
        var tries = 0
        while (d.band.models.size < Threshold.fieldStrength(d.game) && tries++ < 12) {
            val room = d.band.threshold(d.game) - d.band.models.sumOf { it.value }
            val key = recruits(data, d, minOf(d.band.strongbox, room)).firstOrNull { k -> act(Act.Hire(k.substringBefore('+'))) } ?: break
            equip(data, key, d.band.models.last().id, { d }, ::act)
        }
        if (d.reinforcing) { armour(data, dearest(), { d }, ::act); return done }
        armour(data, dearest(), { d }, ::act)
        if (Quartermaster.gloryCap(d.band) > 0) for (id in gloryItems(data, d)) dearest().take(3).firstOrNull { act(Act.Buy(id, it)) }
        for (m in d.band.models.flatMap { it.kit }.filter { it.id == "battlefield-title" && it.mark == null }) Quartermaster.titles(data, d.band).maxByOrNull { Quartermaster.price(data, d.band, it).ducats }?.let { act(Act.Title(m.uid, it)) }
        return done
    }

    /** The Glory Items worth having on a model, the dearest first. */
    private fun gloryItems(data: GameData, d: Quartermaster.Desk): List<String> =
        Quartermaster.stock(data, d.band).filter { id -> (data.weapons[id]?.tags ?: data.rules[id]!!.tags).let { "GLORY" in it && "ARSENAL" !in it && "UNMODELED" !in it } }.sortedByDescending { Quartermaster.price(data, d.band, it).glory }

    /** Hands out what lies in the Arsenal: a Weapon to a model that fights that way and has none better, anything else to the dearest model that may have it. */
    private fun outfit(data: GameData, d: () -> Quartermaster.Desk, act: (Act) -> Boolean) {
        for (i in d().band.arsenal.sortedByDescending { data.itemCost(d().band.faction, it.id) + 15 * data.itemGlory(d().band.faction, it.id) }) {
            val w = data.weapons[i.id]
            for (m in d().band.models.sortedByDescending { it.worth(data, d().band) }) {
                val def = m.def(data, d().band.variant)
                if (w != null && "GRENADE" !in w.tags) {
                    if ((if (w.kind == WeaponKind.RANGED) def.ranged else def.melee) == null) continue
                    val same = m.kit.filter { data.weapons[it.id]?.let { x -> x.kind == w.kind && "GRENADE" !in x.tags } == true }
                    if (same.isEmpty()) { if (act(Act.Move(i.uid, m.id))) break; continue }
                    val old = same.singleOrNull() ?: continue
                    if (old.bound || data.itemCost(d().band.faction, old.id) + 15 * data.itemGlory(d().band.faction, old.id) >= w.cost + 15 * w.glory) continue
                    if (!act(Act.Move(old.uid))) continue
                    if (act(Act.Move(i.uid, m.id))) break
                    act(Act.Move(old.uid, m.id))
                } else if (act(Act.Move(i.uid, m.id))) break
            }
        }
    }

    /** Model keys of the ready-made lists of this warband's kind that [money] pays for, the dearest first; else the bare entries. An ELITE entry comes first while there is room for it. */
    private fun recruits(data: GameData, d: Quartermaster.Desk, money: Int): List<String> {
        val w = d.band
        val all = Quartermaster.entries(data, w)
        val lists = Templates.all(data).filter { it.faction == w.faction && it.variant == w.variant }.flatMap { it.models.keys }.distinct().filter { it.substringBefore('+') in all }
        // what the entry costs this warband (a variant's own price: Gluttony's Sin Eater is 140 ducats, Court p.33), plus the ready-made kit over it
        val prices = HashMap<String, Price>()
        fun price(k: String) = prices.getOrPut(k) {
            val bare = k.substringBefore('+')
            val p = Quartermaster.hirePrice(data, w, bare)
            val m = data.model(k); val e = data.model(bare)
            Price(p.ducats + data.totalCost(m) - data.totalCost(e), p.glory + data.gloryCost(m) - data.gloryCost(e))
        }
        fun fits(k: String) = price(k).let { it.ducats <= money && it.glory <= w.glory }
        val have = w.models.groupingBy { it.base }.eachCount()
        // the entries it has fewest of come first among equals, so that a warband stays mixed
        return (lists + all).distinct().filter(::fits).sortedWith(compareBy({ if (data.isLeader(data.model(it)) && w.models.none { m -> data.isLeader(m.def(data, w.variant)) }) 0 else 1 }, { -price(it).ducats + 25 * (have[it.substringBefore('+')] ?: 0) }))
    }

    /** Buys what [key] has over the bare entry for model [id]. */
    private fun equip(data: GameData, key: String, id: Int, d: () -> Quartermaster.Desk, act: (Act) -> Boolean) {
        val toks = key.split('+').drop(1)
        for (t in toks.filter { it.startsWith("~") }) d().band.models.first { it.id == id }.kit.firstOrNull { it.id == t.drop(1) }?.let { act(Act.Sell(it.uid)) }
        for (t in toks.filter { !it.startsWith("~") }) act(Act.Buy(t.removePrefix("dup:"), id))
    }

    /** What is left goes into Armour, a Shield and a Helmet, the dearest models first. */
    private fun armour(data: GameData, who: List<Int>, d: () -> Quartermaster.Desk, act: (Act) -> Boolean) {
        val stock = Quartermaster.stock(data, d().band).filter { id -> data.rules[id]?.tags?.let { "GLORY" !in it && ("ARMOUR" in it || "SHIELD" in it || "HEADGEAR" in it) } == true }
            .sortedByDescending { Quartermaster.price(data, d().band, it).ducats }
        for (id in who) for (s in stock) {
            if (d().band.models.sumOf { it.value } + Quartermaster.price(data, d().band, s).ducats > d().band.threshold(d().game)) continue
            act(Act.Buy(s, id))
        }
    }
}
