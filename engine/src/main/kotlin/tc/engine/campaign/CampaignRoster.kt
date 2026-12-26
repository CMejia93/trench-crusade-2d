package tc.engine.campaign

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponKind
import tc.engine.roster.CampaignRules
import tc.engine.roster.PowerClass
import tc.engine.roster.Problem
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variants
import tc.engine.sim.Warband

/** The rule that makes a promoted Troop an ELITE model in the match (Rulebook p.55). */
const val PROMOTED = "promoted"

private fun tagsOf(data: GameData, id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()

/** The Melee profiles that a dual-purpose weapon brings with it (Rulebook p.33): profile -> the weapon. They are no piece of their own. */
private fun profiles(data: GameData): Map<String, String> =
    data.weapons.values.flatMap { w -> w.tags.filter { it.startsWith("DUAL:") }.map { it.removePrefix("DUAL:") to w.id } }.toMap()

/** Is [id] bought for good (an ability, a power, an Alchemical Formula), not a piece of Battlekit that changes hands? */
fun isUpgrade(data: GameData, id: String): Boolean = tagsOf(data, id).let { "POWER" in it || PowerClass.has(it, PowerClass.FORMULA) }

/** Is [id] in an Armoury the [faction] buys from? An entry's own version (the Yeoman's Bolt-Action Rifle at 5 ducats) is not, and never changes hands (Rulebook p.64). */
internal fun sold(data: GameData, faction: String, id: String): Boolean = tagsOf(data, id).any { it == "ARMOURY:" + Rosters.factionTag(faction) || it.startsWith("VARIANT-ITEM:") || it == "DISCOVERY" }

/** Is [id] a piece that can lie in the Arsenal, not an ability or another upgrade of its model? */
internal fun isBattlekit(data: GameData, id: String): Boolean = !isUpgrade(data, id) && "ABILITY" !in tagsOf(data, id)

/** The entry's own Battlekit that is a piece like any other: not what is INNATE, nor a second profile of another piece. */
private fun standardKit(data: GameData, base: ModelDef): List<String> {
    if (Rosters.fullyFixed(base)) return emptyList()
    val twin = profiles(data)
    return (base.weapons + base.gear).filter { !Rosters.isInnate(data, base, it) && twin[it].let { p -> p == null || p !in base.weapons } }
}

/** The injuries that count only against the warbands written down for them (Rulebook p.54). */
val ABOUT_A_FOE = setOf("injury-dark-memory", "injury-prominent-scar")

/** The key the match plays the model by, against the warband named [foe]: its entry, its kit, its upgrades and what the campaign gave it. The variant's grants are added when it plays. */
fun CampaignModel.key(data: GameData, foe: String? = null, more: List<String> = emptyList()): String {
    val entry = data.models.getValue(base)
    val own = standardKit(data, entry)
    val toks = LinkedHashSet<String>()
    toks += strips
    val have = kit.map { it.id }
    for (id in own) if (id !in have) toks += "~$id"
    // a dual-purpose weapon of the entry takes its Melee profile with it
    for ((p, w) in profiles(data)) if (p in entry.weapons && w in own && w !in have) toks += "~$p"
    for ((id, items) in kit.groupBy { it.id }) {
        val inBase = own.count { it == id }
        if (inBase == 0) toks += items.first().let { i -> if (i.source != null) "$id@${i.source}" else id }
        if (items.size > maxOf(1, inBase)) toks += "dup:$id"
    }
    upgrades.forEach { toks += it.id }
    if (promoted) toks += PROMOTED
    toks += gifts
    toks += more
    if (kit.any { it.mark == TEKTITES }) toks += TEKTITES
    // Skill & Expertise plays by the ACTION chosen for it (Rulebook p.57)
    toks += skills.map { if (it == "skill-and-expertise" && expertise != null) "expertise-" + expertise.lowercase() else it }
    toks += injuries.filter { it !in ABOUT_A_FOE || foe in foes[it].orEmpty() }
    return if (toks.isEmpty()) base else (listOf(base) + toks.sorted()).joinToString("+")
}

fun CampaignModel.def(data: GameData, variant: String?): ModelDef = data.model(Variants.granted(Variants.byId(variant), key(data)))
fun CampaignModel.isElite(data: GameData, variant: String?): Boolean = "ELITE" in def(data, variant).keywords
/** The name to show: the player's own, else the one the warband's book prints. */
fun CampaignModel.shownName(data: GameData, variant: String?): String = name ?: Rosters.displayName(data, variant, base)

/** The warband as the Builder and `validate` read it, for a game with [budget] as its Threshold Value. */
fun CampaignWarband.toRoster(data: GameData, budget: Int = Campaigns.START): Roster {
    val counts = LinkedHashMap<String, Int>()
    for (m in models) m.key(data).let { counts[it] = (counts[it] ?: 0) + 1 }
    return Roster(name, counts, budget, variant, glory, arsenal.filter { it.id == Rosters.GUN_BATTERY && variant == "ironwall" }.groupingBy { it.id }.eachCount())
}

/** What `validate` must know that only a campaign has. */
fun CampaignWarband.rules(): CampaignRules = CampaignRules(maxElites = if (models.any { "bad-company" in it.skills }) 7 else 6, limitRaises = raises().groupingBy { it }.eachCount(),
    moreTroops = models.any { m -> m.skills.any { it == "logistical-skills" || it == "sultans-favour" } },
    spare = arsenal.filter { it.id != Rosters.GUN_BATTERY || variant != "ironwall" }.groupingBy { it.id }.eachCount(),
    allowed = (if (FIRE_SHIELDS in perks) setOf("fire-shield") else emptySet()) + models.mapNotNull { it.choices["imported-wares"] },
    moreOf = if (CURSE in perks) mapOf("amalgam" to 1) else emptyMap(),
    eliteKit = if (models.any { "whats-mine-is-yours" in it.skills }) 3 else 0)

/** The pieces of Battlekit whose limit is 1 higher, once for each time: Battlefield Titles, and the Skills of the models still in the warband (Rulebook pp.46, 47, 68). */
fun CampaignWarband.raises(): List<String> = limitRaises + models.flatMap { m -> listOf("knowledge-of-sciences", "money-can-buy-anything").mapNotNull { m.choices[it] } }

/** The warband made its second Amalgam (Curse on Creation, Black Grail p.16): a perk. */
const val CURSE = "curse-on-creation"

/** Armour treated with Golgotha tektites (Rulebook p.63): the mark on the [Item] and the rule the model plays with. */
const val TEKTITES = "golgotha-tektites"

/** What is wrong with the warband under the campaign's rules (Rulebook pp.42-44, 63-64); ducats and Glory are the Strongbox's business, not this. */
fun CampaignWarband.problems(data: GameData, budget: Int = Campaigns.START): List<Problem> =
    if (models.isEmpty()) emptyList() else Rosters.validate(data, toRoster(data, budget), rules()).filter { it.severity == Severity.ERROR }

/** The warband of a match with the models [force] (their ids, in that order): model n of the match is model n of [force]. */
fun CampaignWarband.toWarband(data: GameData, force: List<Int> = models.map { it.id }, foe: String? = null): Warband {
    val byId = models.associateBy { it.id }
    // 30 Pieces of Silver (Rulebook p.47) is played only by a warband that can pay them
    val who = force.map { byId.getValue(it) }.map { if (strongbox >= 30) it else it.copy(skills = it.skills - "30-pieces-of-silver") }
    val v = Variants.byId(variant)
    // what the warband itself gained and the match plays, on each of its models: Moonshine, Indulgence, the Esoteric Library
    val spirit = perks.distinct().filter { it in data.rules && !it.startsWith("explore-") }
    return Warband(name, who.map { Variants.granted(v, it.key(data, foe, spirit)) }, who.map { it.value }, who.map { it.shownName(data, variant) }, who.map { it.valueGlory },
        arsenal.count { it.id == Rosters.GUN_BATTERY && variant == "ironwall" })
}

/**
 * The warband of [r] as a campaign's: one [CampaignModel] for each model, each piece of kit with the price it has in this warband (the variant's own prices and
 * Cold Steel's half price included), so that the values sum to [Rosters.cost] and [Rosters.gloryCost]. Unspent ducats go to the Strongbox (Rulebook p.42).
 */
fun campaignWarband(data: GameData, r: Roster, patron: String? = null): CampaignWarband {
    val v = Variants.byId(r.variant)
    val live = r.copy(models = r.models.filterValues { it > 0 })
    // the order and the copies of [Rosters.modelCosts]
    val keys = live.models.entries.sortedBy { e -> data.models.keys.indexOf(e.key.substringBefore('+')) }.flatMap { (k, n) -> List(n) { k } }
    val costs = Rosters.modelCosts(data, live); val glories = Rosters.modelGlory(data, live)
    val faction = data.model(keys.first()).faction
    var next = 1
    val halved = HashSet<String>(); val stored = ArrayList<Item>()
    val models = keys.mapIndexed { i, key ->
        val baseId = key.substringBefore('+'); val entry = data.models.getValue(baseId)
        val toks = key.split('+').drop(1)
        val own = standardKit(data, entry)
        val given = (v?.grants?.get("*").orEmpty() + v?.grants?.get(baseId).orEmpty()).toSet()
        // a token for what the entry has already adds nothing ([GameData.model])
        val printed = (entry.weapons + entry.gear + entry.abilities).toSet()
        val src = toks.filter { '@' in it && !it.startsWith("~") }.associate { it.substringBefore('@') to it.substringAfter('@') }
        val ids = own.filter { "~$it" !in toks } + toks.filter { !it.startsWith("~") && it !in given && it !in printed }.map { it.removePrefix("dup:").substringBefore('@') }
        val melee = data.model(key).weapons.toSet()
        fun item(id: String): Item {
            val source = src[id]
            val price = (if (source == null) v?.kitCost?.get(id) else null)
            var ducats = price ?: data.itemCost(faction, id, source)
            var glory = if (price != null) 0 else data.itemGlory(faction, id, source)
            val w = data.weapons[id]
            if (v?.coldSteel == true && w != null && w.kind == WeaponKind.MELEE && "INNATE" !in w.tags && id in melee && halved.add(id)) ducats -= (v.kitCost[id] ?: w.cost) / 2
            // Supreme Blessing (Papal States): the first Crucifix is free, only a replacement costs its Glory
            if (id == "supreme-pontiffs-crucifix" && v?.id == "papal") glory = 0
            return Item(next++, id, source, ducats, glory, bound = "INNATE" in tagsOf(data, id) || (source == null && !sold(data, faction, id) && !(faction == "Court" && Rosters.isBorrowed(data, id))))
        }
        val (up, kit) = ids.map(::item).partition { isUpgrade(data, it.id) }
        val stdProfiles = profiles(data).filterKeys { it in entry.weapons }.keys
        // what stays in the Arsenal in a campaign (Field Hospital, Rulebook p.70)
        val (stays, worn) = kit.partition { "ARSENAL" in tagsOf(data, it.id) }; stored += stays
        CampaignModel(next++, base = baseId, upgrades = up.map { it.copy(bound = true) }, kit = worn,
            strips = toks.filter { it.startsWith("~") && it.removePrefix("~") !in own && it.removePrefix("~") !in stdProfiles },
            // never below 0: Cold Steel's half price must not reach a Mercenary's INNATE kit, which cost no ducats (see 06)
            paidDucats = maxOf(0, costs[i] - (up + kit).sumOf { it.paidDucats }), paidGlory = glories[i] - (up + kit).sumOf { it.paidGlory })
    }
    val guns = r.armoury.flatMap { (id, n) -> List(maxOf(0, n)) { Item(next++, id, paidDucats = data.itemCost(faction, id), paidGlory = data.itemGlory(faction, id)) } }
    return CampaignWarband(r.name, faction, r.variant, patron, strongbox = r.budget + (v?.budgetAdjust ?: 0) - Rosters.cost(data, r),
        glory = r.glory + (v?.gloryBonus ?: 0) - Rosters.gloryCost(data, r), models = models, arsenal = stored + guns, nextId = next)
}

/** May [r] start a campaign: 700 ducats, no Glory but the variant's own, and nothing against the rules (Rulebook pp.42, 45)? The reasons it may not. */
fun startProblems(data: GameData, r: Roster): List<Problem> =
    Rosters.validate(data, r.copy(budget = Campaigns.START, glory = 0)).filter { it.severity == Severity.ERROR }
