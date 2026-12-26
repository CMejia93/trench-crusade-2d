package tc.engine.campaign

import tc.engine.data.GameData
import tc.engine.data.WeaponKind
import tc.engine.i18n.Tr
import tc.engine.roster.Block
import tc.engine.roster.KitOption
import tc.engine.roster.PowerClass
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Variants

/** Perks of a warband that are no rule of the match ([CampaignWarband.perks]). */
const val FIRE_SHIELDS = "fire-shields"
const val FORMULAS_CHEAPER = "formula-discount"
const val MANNA = "manna"
/** A Glory Item for free, once (Treasure of the Holies, Rulebook p.62). */
const val GIFT = "glory-gift"
/** `glory-5`, `glory-8`, `glory-12`: Glory Items of up to that Cost may be bought (Rulebook pp.60-62). */
const val GLORY_CAP = "glory-"

data class Price(val ducats: Int, val glory: Int) {
    fun shown(): String = listOfNotNull(if (ducats != 0 || glory == 0) "$ducats 👑" else null, if (glory != 0) "$glory ☼" else null).joinToString(" + ")
}

/**
 * The Quartermaster Step (Rulebook pp.63-64) and the recruiting of Reinforcements (p.58): one [Act] at a time, on a warband. No dice. An act the rules refuse gives
 * the reason; what is legal is what `Rosters.validate` says, an act may only not bring a new error (a warband short of a leader after its losses may still trade).
 */
object Quartermaster {
    /** What the player does. Written and read as text ([write], [read]), so a log or a server can hold it. */
    sealed class Act {
        /** Recruit the entry [entry] with its standard Battlekit. */
        data class Hire(val entry: String) : Act()
        /** Retire a model with 2 Battle Scars; its Battlekit goes to the Arsenal. */
        data class Retire(val model: Int) : Act()
        /** Buy [id] (`id@SRC` from another armoury) for [model], or for the Arsenal. [gift]: the free Glory Item of the Treasure of the Holies. */
        data class Buy(val id: String, val model: Int? = null, val gift: Boolean = false) : Act()
        /** [full]: at its full price, once in each step (Mammonite Trade Network, Court p.21). */
        data class Sell(val uid: Int, val full: Boolean = false) : Act()
        /** Sell a Wretched itself (Chattel, Heretic Legions p.11). */
        data class Chattel(val model: Int) : Act()
        /** Bring back a model of [CampaignWarband.fallen]: Re-creation (Sultanate p.25), Resurrection (Trench Pilgrims p.11). */
        data class Raise(val model: Int) : Act()
        /** Another of the loadouts of a Mamluk Faris or a Sipahi: the entry it is then (Mercenaries p.12). */
        data class Loadout(val model: Int, val entry: String) : Act()
        /** Hand the piece [uid] to [model], or put it in the Arsenal. */
        data class Move(val uid: Int, val model: Int? = null) : Act()
        /** Put [model] in the Fireteam of rule [team], or in none. */
        data class Team(val model: Int, val team: String? = null) : Act()
        /** Use the Curative Fluids or the Salvaged Resurrection Machine [uid] on [model]; the machine also takes away [injury]. */
        data class Heal(val uid: Int, val model: Int, val injury: String? = null) : Act()
        /** Privileged Access of the Battlefield Title [uid]: the limit of [id] is 1 higher (Rulebook p.68). */
        data class Title(val uid: Int, val id: String) : Act()

        fun write(): String = when (this) {
            is Hire -> "hire $entry"; is Retire -> "retire $model"; is Buy -> (if (gift) "gift" else "buy") + " $id ${model ?: "-"}"; is Sell -> (if (full) "sellfull" else "sell") + " $uid"; is Chattel -> "chattel $model"; is Raise -> "raise $model"; is Loadout -> "loadout $model $entry"
            is Move -> "move $uid ${model ?: "-"}"; is Team -> "team $model ${team ?: "-"}"; is Heal -> "heal $uid $model ${injury ?: "-"}"; is Title -> "title $uid $id"
        }
        companion object {
            /** Null for a text that is no act. */
            fun read(t: String): Act? = try {
                val p = t.split(' '); fun or(i: Int) = p[i].takeIf { it != "-" }
                when (p[0]) {
                    "hire" -> Hire(p[1]); "retire" -> Retire(p[1].toInt()); "buy", "gift" -> Buy(p[1], or(2)?.toInt(), p[0] == "gift"); "sell", "sellfull" -> Sell(p[1].toInt(), p[0] == "sellfull")
                    "chattel" -> Chattel(p[1].toInt()); "raise" -> Raise(p[1].toInt()); "loadout" -> Loadout(p[1].toInt(), p[2])
                    "move" -> Move(p[1].toInt(), or(2)?.toInt()); "team" -> Team(p[1].toInt(), or(2)); "heal" -> Heal(p[1].toInt(), p[2].toInt(), or(3)); "title" -> Title(p[1].toInt(), p[2]); else -> null
                }
            } catch (e: Exception) { null }
        }
    }

    /** Where the warband stands: the [game] it prepares, and in this step the models hired and those that paid ☼ to learn a Goetic Power. */
    data class Desk(val band: CampaignWarband, val game: Int, val hired: List<Int> = emptyList(), val taught: List<Int> = emptyList(), val reinforcing: Boolean = false, val traded: Boolean = false)

    /** [desk] null: refused, for [why]. */
    class Result(val desk: Desk?, val why: String? = null, val note: String = "", val args: Map<String, String> = emptyMap(), val model: Int? = null)

    private fun no(why: String) = Result(null, why)
    private fun tags(data: GameData, id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
    private fun nm(id: String) = "@$id"

    // ---------- prices ----------
    /** What the armoury asks this warband for [id] (`id@SRC`): the variant's price, Cold Steel's half price for the first of a Melee Weapon, a discovery's discount. */
    fun price(data: GameData, w: CampaignWarband, id: String): Price {
        val bare = id.substringBefore('@'); val src = id.substringAfter('@', "").ifEmpty { null }
        val v = Variants.byId(w.variant)
        v?.kitCost?.get(bare)?.takeIf { src == null }?.let { return Price(it - cold(data, w, bare, it), 0) }
        var d = data.itemCost(w.faction, bare, src)
        d -= cold(data, w, bare, d)
        if (FORMULAS_CHEAPER in w.perks && PowerClass.has(tags(data, bare), PowerClass.FORMULA)) d = maxOf(minOf(d, 5), d - 5)
        return Price(d - procured(data, w, bare, d), data.itemGlory(w.faction, bare, src))
    }
    /** The Procurement Skills of a Temporal Lord (Rulebook p.49): 5 less for what costs enough. */
    private fun procured(data: GameData, w: CampaignWarband, id: String, cost: Int): Int {
        fun has(s: String) = w.models.any { s in it.skills }
        val weapon = data.weapons[id]; val t = tags(data, id)
        val off = if (weapon == null) cost >= 15 && listOf("ARMOUR", "SHIELD", "EQUIPMENT").any { it in t } && has("armour-and-equipment-procurement")
            else if (weapon.kind == WeaponKind.MELEE) cost >= 10 && has("melee-weapon-procurement") else cost >= 20 && has("ranged-weapon-procurement")
        return if (off) 5 else 0
    }
    /** The pieces an Imported Wares may name: the Weapons and Armour of New Antioch's own Armoury (Rulebook p.49); one is bought as `id@NA`. */
    fun imports(data: GameData): List<String> = Rosters.candidates(data).filter { id ->
        val t = tags(data, id)
        "ARMOURY:NA" in t && "GLORY" !in t && "GRENADE" !in t && t.none { it.startsWith("VARIANT-ITEM:") } && (id in data.weapons || "ARMOUR" in t) && data.itemCost("New Antioch", id) > 0
    }
    /** The pieces whose limit a Skill may raise (Knowledge of Sciences, Money Can Buy Anything): any with a limit but Glory Items. */
    fun limited(data: GameData, w: CampaignWarband): List<String> = stock(data, w).filter { "GLORY" !in tags(data, it) && limited(data, w, it) }
    private fun cold(data: GameData, w: CampaignWarband, id: String, cost: Int): Int =
        if (Variants.byId(w.variant)?.coldSteel == true && data.weapons[id].let { it != null && it.kind == WeaponKind.MELEE && "INNATE" !in it.tags } && (w.arsenal + w.models.flatMap { it.kit }).none { it.id == id }) cost / 2 else 0

    /** What a piece sells for: half its Cost, rounded up (Rulebook p.63); one bought for less than that sells for no more than it cost, so that nothing is gained by trading. */
    fun sale(data: GameData, w: CampaignWarband, i: Item, full: Boolean = false): Price {
        val v = if (i.source == null) Variants.byId(w.variant)?.kitCost?.get(i.id) else null
        fun half(list: Int, paid: Int) = (if (full) list else (list + 1) / 2).let { if (i.free) it else minOf(it, paid) }
        return Price(half(v ?: data.itemCost(w.faction, i.id, i.source), i.paidDucats), half(if (v != null) 0 else data.itemGlory(w.faction, i.id, i.source), i.paidGlory))
    }

    /** The dearest Glory Item the discoveries let the warband buy; 0: none. */
    fun gloryCap(w: CampaignWarband): Int = w.perks.mapNotNull { if (it.startsWith(GLORY_CAP)) it.removePrefix(GLORY_CAP).toIntOrNull() else null }.maxOrNull() ?: 0

    // ---------- what there is ----------
    /** Every piece of Battlekit and Glory Item of the warband's own Armoury Tables, whether or not it may be had now. */
    fun stock(data: GameData, w: CampaignWarband): List<String> {
        val v = Variants.byId(w.variant); val fac = Rosters.factionTag(w.faction)
        return Rosters.candidates(data).filter { id ->
            val t = tags(data, id)
            isBattlekit(data, id) && ((Rosters.inArmoury(t, fac, true) && Rosters.variantKitOk(data, v, id)) || t.any { v != null && it == "VARIANT-ITEM:${v.id}" } || (id == "fire-shield" && FIRE_SHIELDS in w.perks)) &&
                price(data, w, id).let { it.ducats > 0 || it.glory > 0 }
        }
    }
    /** The entries a warband may recruit, the ones it has no room for included. */
    fun entries(data: GameData, w: CampaignWarband): List<String> {
        val v = Variants.byId(w.variant)
        return data.models.values.filter { it.faction == w.faction && Rosters.variantAllows(v, it.id) }.map { it.id }
    }
    /** What the entry [id] costs this warband now, its standard Battlekit included. */
    fun hirePrice(data: GameData, w: CampaignWarband, id: String): Price {
        val r = w.toRoster(data).copy(armoury = emptyMap()); val with = r.copy(models = r.models + (id to (r.models[id] ?: 0) + 1))
        fun cost(x: Roster) = if (x.models.isEmpty()) 0 else Rosters.cost(data, x)
        fun glory(x: Roster) = if (x.models.isEmpty()) 0 else Rosters.gloryCost(data, x)
        return Price(cost(with) - cost(r), glory(with) - glory(r))
    }

    // ---------- legal or not ----------
    private val DIGITS = Regex("[0-9]+")
    /** Pieces a model has a second time, other than Weapons: it plays with one, and `validate`, which counts models, does not see the other. */
    private fun CampaignWarband.twice(data: GameData): Int = models.sumOf { m -> (m.kit + m.upgrades).filter { it.id !in data.weapons }.let { l -> l.size - l.distinctBy { it.id }.size } }
    /** The first error [after] has that [before] had not. [helps]: an old error whose count changed may stay. */
    private fun fresh(data: GameData, before: CampaignWarband, after: CampaignWarband, game: Int, helps: (String) -> Boolean = { false }): String? {
        if (after.twice(data) > before.twice(data)) return Tr.t("campaign.no.target")
        val budget = Threshold.value(game)
        val old = before.problems(data, budget).map { it.text }.toMutableList(); val had = old.map { it.replace(DIGITS, "#") }.toSet()
        return after.problems(data, budget).map { it.text }.firstOrNull { t -> !old.remove(t) && !(t.replace(DIGITS, "#") in had && helps(t)) }
    }

    /** Has the warband room for one more [id] in its Arsenal? Only the limits count there (Rulebook pp.59, 63), so this is quicker than `validate`, which counts the same. */
    fun room(data: GameData, w: CampaignWarband, id: String): Boolean {
        val most = tc.engine.roster.Loadout.limitOf(data, w.faction, id, Variants.byId(w.variant), true) ?: return true
        return w.arsenal.count { it.id == id } + w.models.count { m -> m.kit.any { it.id == id } } < most + w.raises().count { it == id }
    }

    /** Has the warband room for [m] (its limits, counted with its standard Battlekit)? */
    internal fun joins(data: GameData, w: CampaignWarband, m: CampaignModel, next: Int, game: Int) = fresh(data, w, w.copy(models = w.models + m, nextId = next), game) == null

    private fun CampaignWarband.with(i: Item, model: Int?): CampaignWarband =
        if (model == null) copy(arsenal = arsenal + i) else copy(models = models.map { if (it.id == model) it.copy(kit = it.kit + i) else it })
    private fun CampaignWarband.set(m: CampaignModel) = copy(models = models.map { if (it.id == m.id) m else it })
    private fun CampaignWarband.pay(p: Price) = copy(strongbox = strongbox - p.ducats, glory = glory - p.glory)
    private fun CampaignWarband.short(p: Price): String? =
        if (p.ducats > strongbox) Tr.t("campaign.no.ducats") else if (p.glory > maxOf(0, glory)) Tr.t("campaign.no.glory") else null

    /** What the Builder's list offers model [id]: `Rosters.options` under the campaign's rules. */
    fun options(data: GameData, w: CampaignWarband, id: Int, game: Int) = w.models.first { it.id == id }.let { m -> Rosters.options(data, w.toRoster(data, Threshold.value(game)), m.key(data), w.rules()).filter { it.has || (it.id != MARTYR && (it.id != UNSEEN || !m.promoted)) } } + imported(data, w, id, game)
    /** The piece an Imported Wares names, which is in no list of the warband (Rulebook p.49). */
    private fun imported(data: GameData, w: CampaignWarband, id: Int, game: Int): List<KitOption> {
        val m = w.models.first { it.id == id }; val item = m.choices["imported-wares"]?.takeIf { c -> m.kit.none { it.id == c } } ?: return emptyList()
        val why = buy(data, Desk(w, game), Act.Buy("$item@NA", id)).let { if (it.desk == null) it.why else null }
        return listOf(KitOption("$item@NA", has = false, allowed = why == null, reason = why, kind = if (why == null) null else Block.NOW))
    }

    // ---------- the acts ----------
    fun run(data: GameData, d: Desk, act: Act): Result {
        if (d.reinforcing && act !is Act.Hire && act !is Act.Buy && act !is Act.Team && act !is Act.Move) return no(Tr.t("campaign.no.now"))
        return when (act) {
            is Act.Hire -> hire(data, d, act.entry)
            is Act.Retire -> retire(d, act.model)
            is Act.Buy -> buy(data, d, act)
            is Act.Sell -> sell(data, d, act)
            is Act.Chattel -> chattel(data, d, act.model)
            is Act.Raise -> raise(data, d, act.model)
            is Act.Loadout -> loadout(data, d, act)
            is Act.Move -> move(data, d, act)
            is Act.Team -> team(data, d, act)
            is Act.Heal -> heal(d, act)
            is Act.Title -> title(data, d, act)
        }
    }

    private fun hire(data: GameData, d: Desk, id: String): Result {
        val w = d.band
        if (id !in entries(data, w)) return no(Tr.t("campaign.no.listed"))
        val p = hirePrice(data, w, id)
        w.short(p)?.let { return no(it) }
        val (m, next) = recruit(data, w, id)
        val new = m.copy(paidDucats = m.paidDucats + p.ducats - m.value, paidGlory = m.paidGlory + p.glory - m.valueGlory)
        val after = w.pay(p).copy(models = w.models + new, nextId = next)
        // a new model may leave an old error standing when it is the cure: more of it would end it (demons for a Court with too many Wretched)
        fresh(data, w, after, d.game) { t ->
            val many = after.copy(models = after.models + List(12) { new })
            many.problems(data, Threshold.value(d.game)).none { it.text.replace(DIGITS, "#") == t.replace(DIGITS, "#") }
        }?.let { return no(it) }
        return Result(d.copy(band = after, hired = d.hired + new.id), note = "hired", args = mapOf("cost" to p.shown()), model = new.id)
    }

    /** Entry [id] with its standard Battlekit as a model of [w], at list price, and the warband's next number. */
    internal fun recruit(data: GameData, w: CampaignWarband, id: String): Pair<CampaignModel, Int> {
        val m = campaignWarband(data, Roster("", mapOf(id to 1), variant = w.variant)).models.single()
        var n = w.nextId
        return m.copy(kit = m.kit.map { it.copy(uid = n++) }, upgrades = m.upgrades.map { it.copy(uid = n++) }, id = n++) to n
    }

    private fun retire(d: Desk, id: Int): Result {
        val m = d.band.models.firstOrNull { it.id == id } ?: return no(Tr.t("campaign.no.target"))
        if (m.scars < 2) return no(Tr.t("campaign.no.scars"))
        return Result(d.copy(band = d.band.copy(models = d.band.models - m, arsenal = d.band.arsenal + m.kit.filter { !it.bound })), note = "retired", args = emptyMap(), model = id)
    }

    private fun buy(data: GameData, d: Desk, a: Act.Buy): Result {
        val w = d.band; val bare = a.id.substringBefore('@'); val t = tags(data, bare)
        if (bare !in data.weapons && bare !in data.rules) return no(Tr.t("campaign.no.listed"))
        if (bare == MARTYR || (bare == UNSEEN && a.model != null && w.models.any { it.id == a.model && it.promoted })) return no(Tr.t("campaign.no.listed"))   // only the dead become one (Trench Pilgrims p.11)
        val m = a.model?.let { id -> w.models.firstOrNull { it.id == id } ?: return no(Tr.t("campaign.no.target")) }
        if (m == null && d.reinforcing) return no(Tr.t("campaign.no.arsenal"))
        val inStock = a.id in stock(data, w)
        if (m == null && !inStock) return no(Tr.t("campaign.no.listed"))
        if (m != null && !inStock) {
            val imported = a.id == "$bare@NA" && m.choices["imported-wares"] == bare
            // an upgrade, an option of the entry or another armoury's piece: what the Builder would sell this model
            if (bare !in Rosters.candidates(data) || "DISCOVERY" in t) return no(Tr.t("campaign.no.listed"))
            val def = m.def(data, w.variant); val v = Variants.byId(w.variant)
            if (def.id == "takwin-homunculus" && "GOLEM" in def.keywords && PowerClass.has(t, PowerClass.FORMULA)) return no(Tr.t("campaign.no.listed"))
            val src = a.id.substringAfter('@', "")
            if (!imported) if (if (src.isEmpty()) !Rosters.listed(data, v, def, bare, true) || Rosters.borrowSources(data, v, def, bare, true).isNotEmpty() else src !in Rosters.borrowSources(data, v, def, bare, true)) return no(Tr.t("campaign.no.listed"))
            if (bare in def.abilities || bare in def.gear && !isBattlekit(data, bare)) return no(Tr.t("campaign.no.target"))
        }
        val list = price(data, w, a.id)
        val glory = "GLORY" in t
        if (a.gift && (!glory || GIFT !in w.perks)) return no(Tr.t("campaign.no.discovery"))
        if (glory && !a.gift && list.glory > gloryCap(w)) return no(Tr.t("campaign.no.discovery"))
        // the Court's Goetic Powers: 1 more ☼ for each model that learns in this step, unless it was hired in it (Court p.6) or has a Gifted Familiar (Rulebook p.47)
        val lesson = m != null && PowerClass.boughtGoetic(data, bare) && m.id !in d.hired && m.id !in d.taught && "gifted-familiar" !in m.skills
        val p = if (a.gift) Price(0, 0) else list.copy(glory = list.glory + if (lesson) PowerClass.GOETIC.quartermasterGlory else 0)
        w.short(p)?.let { return no(it) }
        val upgrade = isUpgrade(data, bare)
        val item = Item(w.nextId, bare, a.id.substringAfter('@', "").ifEmpty { null }, p.ducats, p.glory, free = a.gift, bound = upgrade || "INNATE" in t || m?.choices?.get("imported-wares") == bare && a.id == "$bare@NA" || ('@' !in a.id && !sold(data, w.faction, bare)))
        val paid = w.pay(p).copy(nextId = w.nextId + 1, perks = if (a.gift) w.perks - GIFT else w.perks)
        val after = if (upgrade) paid.set(m!!.copy(upgrades = m.upgrades + item)) else paid.with(item, m?.id)
        if (m != null && !upgrade && "ARSENAL" in t) return no(Tr.t("campaign.no.stays"))
        fresh(data, w, after, d.game)?.let { return no(it) }
        return Result(d.copy(band = after, taught = if (lesson) d.taught + m!!.id else d.taught), note = if (m == null) "bought" else "bought_for", args = mapOf("rule" to nm(bare), "cost" to p.shown()), model = m?.id)
    }

    private fun CampaignWarband.find(uid: Int): Pair<Item, CampaignModel?>? =
        arsenal.firstOrNull { it.uid == uid }?.let { it to null } ?: models.firstNotNullOfOrNull { m -> m.kit.firstOrNull { it.uid == uid }?.let { it to m } }
    private fun CampaignWarband.without(uid: Int) = copy(arsenal = arsenal.filter { it.uid != uid }, models = models.map { m -> if (m.kit.any { it.uid == uid }) m.copy(kit = m.kit.filter { it.uid != uid }) else m })

    /** A piece its model can neither sell nor hand on: INNATE or PERMANENT, or the Weapon of a Knight of the Rotten Cross (Black Grail p.11). */
    fun stuck(data: GameData, w: CampaignWarband, i: Item): Boolean = tags(data, i.id).any { it == "INNATE" || it == "PERMANENT" } ||
        (w.faction == "Black Grail" && i.source != null && i.id in data.weapons)

    /** May this warband sell a piece for its full price in this step (Mammonite Trade Network)? */
    fun trades(d: Desk): Boolean = d.band.variant == "greed" && !d.traded && !d.reinforcing

    /** What a Wretched sells for: 25 ducats and half of its Battlekit's (Chattel, Heretic Legions p.11); null for any other model. */
    fun chattelPrice(data: GameData, w: CampaignWarband, m: CampaignModel): Price? =
        if ("chattel" !in m.def(data, w.variant).abilities) null else Price(25 + m.kit.filter { !stuck(data, w, it) }.sumOf { sale(data, w, it).ducats }, 0)
    private fun chattel(data: GameData, d: Desk, id: Int): Result {
        val m = d.band.models.firstOrNull { it.id == id } ?: return no(Tr.t("campaign.no.target"))
        val p = chattelPrice(data, d.band, m) ?: return no(Tr.t("campaign.no.target"))
        return Result(d.copy(band = d.band.copy(models = d.band.models - m).pay(Price(-p.ducats, 0))), note = "chattel", args = mapOf("cost" to p.shown()), model = id)
    }

    private const val MARTYR = "martyr-penitent"
    /** Bought before its promotion a model keeps it; an ELITE model cannot buy it (Naval Raiders p.11). */
    private const val UNSEEN = "unseen-advance"
    private const val MARTYR_COST = 45
    /** What it costs to bring the dead [m] back, or null for a model that stays dead. */
    fun returns(data: GameData, w: CampaignWarband, m: CampaignModel): Price? {
        val a = m.def(data, w.variant).abilities
        return when {
            m.base == "takwin-homunculus" -> Price((m.value + 1) / 2, 0)
            "resurrection" in a && MARTYR !in a && MARTYR !in Variants.byId(w.variant)?.forbiddenKit.orEmpty() -> Price(MARTYR_COST, 0)
            else -> null
        }
    }
    private fun raise(data: GameData, d: Desk, id: Int): Result {
        val w = d.band; val f = w.fallen.firstOrNull { it.id == id } ?: return no(Tr.t("campaign.no.target"))
        val p = returns(data, w, f) ?: return no(Tr.t("campaign.no.target"))
        w.short(p)?.let { return no(it) }
        val left = w.pay(p).copy(fallen = w.fallen - f)
        val after = if (f.base == "takwin-homunculus") {
            if (f.promoted && f.scars >= 2) return no(Tr.t("campaign.no.unfit"))
            left.copy(models = w.models + if (f.promoted) f.copy(scars = f.scars + 1, owedXp = f.owedXp + 1) else f)
        } else {
            // the Battlekit and Zealot Strength stay; scars, Experience and Advancements do not; Martyrdom Pills would do nothing for it
            val (pills, kit) = f.kit.partition { it.id == "martyrdom-pills" }
            val extra = data.itemCost(w.faction, MARTYR)
            left.copy(models = w.models + CampaignModel(f.id, f.name, f.base, MARTYR_COST - extra, 0, f.upgrades + Item(w.nextId, MARTYR, paidDucats = extra, bound = true), kit, f.strips),
                arsenal = left.arsenal + pills, nextId = w.nextId + 1)
        }
        fresh(data, w, after, d.game)?.let { return no(it) }
        return Result(d.copy(band = after), note = "raised", args = mapOf("cost" to p.shown()), model = id)
    }

    /** The other loadouts of a Mamluk Faris or a Sipahi, by entry. */
    fun loadouts(data: GameData, w: CampaignWarband, m: CampaignModel): List<String> {
        val stem = LOADED.firstOrNull { m.base.startsWith(it) } ?: return emptyList()
        val same = m.base.removeSuffix("-polearm").removeSuffix("-pistol")
        return entries(data, w).filter { it.startsWith(stem) && it != m.base && it.removeSuffix("-polearm").removeSuffix("-pistol") == same }
    }
    private val LOADED = listOf("mamluk-faris", "sipahi-automaton")
    private fun loadout(data: GameData, d: Desk, a: Act.Loadout): Result {
        val w = d.band; val m = w.models.firstOrNull { it.id == a.model } ?: return no(Tr.t("campaign.no.target"))
        if (a.entry !in loadouts(data, w, m)) return no(Tr.t("campaign.no.target"))
        // a loadout is swapped whole: what was sold or lost of it does not come back this way
        val rest = m.kit.toMutableList()
        for (i in recruit(data, w, m.base).first.kit) { val k = rest.indexOfFirst { it.id == i.id }; if (k < 0) return no(Tr.t("campaign.no.loadout")); rest.removeAt(k) }
        val (new, next) = recruit(data, w, a.entry)
        val kit = new.kit + rest
        val now = m.copy(base = new.base, kit = kit, paidDucats = m.value - m.upgrades.sumOf { it.paidDucats } - kit.sumOf { it.paidDucats }, paidGlory = m.valueGlory - m.upgrades.sumOf { it.paidGlory } - kit.sumOf { it.paidGlory })
        val after = w.set(now).copy(nextId = next)
        fresh(data, w, after, d.game)?.let { return no(it) }
        return Result(d.copy(band = after), note = "loadout", model = m.id)
    }

    private fun sell(data: GameData, d: Desk, a: Act.Sell): Result {
        val uid = a.uid
        val (i, m) = d.band.find(uid) ?: return no(Tr.t("campaign.no.target"))
        // what a model may not take off it may not sell; an entry's own discounted piece only stays off the others (Rulebook pp.63-64)
        if (m != null && stuck(data, d.band, i)) return no(Tr.t("campaign.no.bound"))
        val p = sale(data, d.band, i, a.full)
        if (a.full && (!trades(d) || p.ducats == 0)) return no(Tr.t("campaign.no.once"))
        val after = d.band.without(uid).pay(Price(-p.ducats, -p.glory))
        fresh(data, d.band, after, d.game)?.let { return no(it) }
        return Result(d.copy(band = after, traded = d.traded || a.full), note = "sold", args = mapOf("rule" to nm(i.id), "cost" to p.shown()))
    }

    private fun move(data: GameData, d: Desk, a: Act.Move): Result {
        val (i, m) = d.band.find(a.uid) ?: return no(Tr.t("campaign.no.target"))
        if (m?.id == a.model) return no(Tr.t("campaign.no.target"))
        if (m != null && (i.bound || stuck(data, d.band, i))) return no(Tr.t("campaign.no.bound"))
        if (a.model == null && d.reinforcing) return no(Tr.t("campaign.no.arsenal"))
        if (a.model != null && d.band.models.none { it.id == a.model }) return no(Tr.t("campaign.no.target"))
        if (a.model != null && "ARSENAL" in tags(data, i.id)) return no(Tr.t("campaign.no.stays"))
        val after = d.band.without(a.uid).with(i, a.model)
        fresh(data, d.band, after, d.game)?.let { return no(it) }
        return Result(d.copy(band = after))
    }

    private val TEAMS = setOf("enslaved-partner", "sworn-brethren")
    private fun isTeam(data: GameData, id: String) = id in TEAMS || tags(data, id).any { it.startsWith("FIRETEAM:") }
    private fun team(data: GameData, d: Desk, a: Act.Team): Result {
        val m = d.band.models.firstOrNull { it.id == a.model } ?: return no(Tr.t("campaign.no.target"))
        if (a.team != null && !isTeam(data, a.team)) return no(Tr.t("campaign.no.target"))
        val out = m.copy(upgrades = m.upgrades.filter { !isTeam(data, it.id) })
        val after = if (a.team == null) d.band.set(out) else d.band.set(out.copy(upgrades = out.upgrades + Item(d.band.nextId, a.team, bound = true))).copy(nextId = d.band.nextId + 1)
        fresh(data, d.band, after, d.game)?.let { return no(it) }
        return Result(d.copy(band = after))
    }

    private fun heal(d: Desk, a: Act.Heal): Result {
        val i = d.band.arsenal.firstOrNull { it.uid == a.uid }; val m = d.band.models.firstOrNull { it.id == a.model }
        if (i == null || m == null || m.scars == 0 || (i.id != "curative-fluids" && i.id != "salvaged-resurrection-machine")) return no(Tr.t("campaign.no.target"))
        val machine = i.id == "salvaged-resurrection-machine"
        // the scar and its own Injury; Hardened and Prominent Scar are no Injuries
        val scarred = m.injuries.filter { it != "injury-hardened" && it != "injury-prominent-scar" }
        if (machine && scarred.isNotEmpty() && a.injury !in scarred) return no(Tr.t("campaign.no.target"))
        val well = m.copy(scars = m.scars - 1, injuries = if (machine) m.injuries - setOfNotNull(a.injury) else m.injuries, sitsOut = m.sitsOut && !(machine && a.injury == "injury-minor-wound"))
        return Result(d.copy(band = d.band.set(well).without(i.uid)), note = "healed", args = mapOf("rule" to nm(i.id)), model = m.id)
    }

    /** What a Battlefield Title may raise: a Weapon or a suit of Armour of the Armoury Tables with a Limit (Rulebook p.68). */
    fun titles(data: GameData, w: CampaignWarband): List<String> = stock(data, w).filter { id -> "GLORY" !in tags(data, id) && (id in data.weapons || "ARMOUR" in tags(data, id)) && limited(data, w, id) }
    private fun limited(data: GameData, w: CampaignWarband, id: String) = tc.engine.roster.Loadout.limitOf(data, w.faction, id, Variants.byId(w.variant), true) != null
    private fun title(data: GameData, d: Desk, a: Act.Title): Result {
        val (i, _) = d.band.find(a.uid) ?: return no(Tr.t("campaign.no.target"))
        if (i.id != "battlefield-title" || i.mark != null || a.id !in titles(data, d.band)) return no(Tr.t("campaign.no.target"))
        val done = i.copy(mark = a.id)
        val w = d.band.copy(limitRaises = d.band.limitRaises + a.id, arsenal = d.band.arsenal.map { if (it.uid == i.uid) done else it }, models = d.band.models.map { m -> m.copy(kit = m.kit.map { if (it.uid == i.uid) done else it }) })
        return Result(d.copy(band = w), note = "title", args = mapOf("rule" to nm(a.id)))
    }
}
