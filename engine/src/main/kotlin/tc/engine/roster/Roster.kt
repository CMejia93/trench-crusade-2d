package tc.engine.roster

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import tc.engine.data.GameData
import tc.engine.platform.weakMap
import tc.engine.platform.HashMap
import tc.engine.platform.synchronized
import tc.engine.platform.merge

/**
 * A saved warband: model ids (variants like "praetor+blind-rage" included) with counts, and the ducat budget it was built for. [armoury]: Battlekit kept in the
 * Armoury instead of given to a model, by id (SIM-25: the Grand Cannon gun batteries of the Defenders of the Iron Wall, Sultanate p.21); files saved before it have none.
 */
@Serializable
data class Roster(val name: String, val models: Map<String, Int>, val budget: Int = 700, val variant: String? = null, val glory: Int = 0, val armoury: Map<String, Int> = emptyMap()) {
    val size get() = models.values.sum()
    /** The model ids, one per model, in the data's entry order (what the simulator and the game take). */
    fun modelIds(data: GameData): List<String> {
        val v = Variants.byId(variant)
        return models.entries.sortedBy { e -> data.models.keys.indexOf(e.key.substringBefore('+')) }.flatMap { (id, n) -> List(n) { Variants.granted(v, id) } }
    }
}

enum class Severity { ERROR, WARNING }

/**
 * One piece of kit the Builder may list for a model ([Rosters.options]): [has] the model carries it now; [allowed] the engine accepts it on this model in
 * this warband right now (adding it, or for an armour swapping it in); otherwise [reason] is the first error `validate` gives.
 */
data class KitOption(val id: String, val has: Boolean, val allowed: Boolean, val reason: String? = null, val kind: Block? = null)

/** BUILDER-7: why a piece of kit is refused: [NEVER] this model can never take it here (not in its lists, another variant's item, forbidden by the
 *  variant); [NOW] it could, but the model's kit or the rest of the warband stops it (a Bayonet without a lugged gun, a Limit reached). */
enum class Block { NEVER, NOW }
/** Something [Rosters.validate] found. [budget]: it is about the warband's ducats or Glory, not about a model or its kit. */
data class Problem(val severity: Severity, val text: String, val budget: Boolean = false)

/**
 * BUILD-1: what [Rosters.validate] must know about a warband in the middle of a campaign (Rulebook pp.42-44, 52, 63-64). There is no cap in ducats or Glory (the
 * Threshold holds the Force, not the warband), and a model or piece that "must be included" need not be replaced once it is lost (p.44).
 */
data class CampaignRules(
    /** Most ELITE models: 6, or 7 with Bad Company (Rulebook p.57). */
    val maxElites: Int = 6,
    /** Pieces of Battlekit whose warband limit is raised, and by how many. */
    val limitRaises: Map<String, Int> = emptyMap(),
    /** Every limit on a Troop entry is 1 higher (Logistical Skills, Sultan's Favour, Rulebook pp.47, 49). */
    val moreTroops: Boolean = false,
    /** What the Arsenal holds: it counts against the warband's limits like what the models carry (Rulebook p.63). */
    val spare: Map<String, Int> = emptyMap(),
    /** Pieces of another warband's armoury that a discovery lets this one have (Fire Shields, Rulebook p.62). */
    val allowed: Set<String> = emptySet(),
    /** Entries the warband may have more of, and by how many (a second Amalgam: Curse on Creation, Black Grail p.16). */
    val moreOf: Map<String, Int> = emptyMap(),
    /** How many models without ELITE may carry Battlekit only ELITE models may (What's Mine Is Yours, Rulebook p.48). */
    val eliteKit: Int = 0,
)

object Rosters {
    private const val MAX_ELITES = 6
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }

    /**
     * The smallest warband value the app offers, sets or stores: a new warband has 700 ducats to spend (Rulebook p.42, "Starting a Warband"),
     * and 700 is the first Threshold Value of the Warband Threshold Table (Rulebook p.52) and the one-off size the Rulebook recommends (p.76).
     */
    const val MIN_BUDGET = 700

    /** The Threshold Values of the Warband Threshold Table (Rulebook p.52), smallest first. A match picks a [Format] instead (APP-72). */
    val BUDGETS = listOf(700, 800, 900, 1000)

    fun toJson(r: List<Roster>): String = json.encodeToString(ListSerializer(Roster.serializer()), r)
    fun toJson(r: Roster): String = json.encodeToString(Roster.serializer(), r)

    /** Accepts a list of rosters or a single roster; bad input gives an empty list. */
    fun fromJson(text: String): List<Roster> {
        val t = text.trim()
        return try {
            (if (t.startsWith("[")) json.decodeFromString(ListSerializer(Roster.serializer()), t) else listOf(json.decodeFromString(Roster.serializer(), t))).map { migrate(it) }
        } catch (e: Exception) { emptyList() }
    }

    private val SINS = setOf("pride", "greed", "lust", "envy", "gluttony", "wrath", "sloth")
    /** Court warbands saved before the Sins became variants carry an "aura-<sin>" token on the Saint: the Sin is now the variant and the token goes. */
    fun migrate(r0: Roster): Roster {
        // a warband saved below the 700-ducat minimum (older app versions offered 500 and 600) keeps its models and is raised to 700
        val r = if (r0.budget < MIN_BUDGET) r0.copy(budget = MIN_BUDGET) else r0
        val old = r.models.keys.flatMap { k -> k.split('+').drop(1) }
        val sin = old.firstOrNull { it.startsWith("aura-") && it.removePrefix("aura-") in SINS }?.removePrefix("aura-")
        if (old.none { it.startsWith("aura-") || it == "envious-eyes" || it == "morphean-mind" }) return r
        val models = LinkedHashMap<String, Int>()
        r.models.forEach { (k, n) ->
            val parts = k.split('+'); val nk = (listOf(parts[0]) + parts.drop(1).filter { !it.startsWith("aura-") && it != "envious-eyes" && it != "morphean-mind" }).joinToString("+")
            models[nk] = (models[nk] ?: 0) + n
        }
        return r.copy(models = models, variant = r.variant ?: sin)
    }

    /**
     * A Mercenary whose whole kit is INNATE (everything but the Scripture Guardian, whose melee weapons are bought from its faction's Armoury,
     * compendium p.6 - its `fixed` list holds what always stays).
     */
    fun fullyFixed(d: tc.engine.data.ModelDef) = d.innateKit && d.fixed.isEmpty()

    /** May the Builder change model [d] in variant [v]? Not a Mercenary, unless the variant sells it a Goetic Power (the Warlock of Greed, Court p.21; the Sin Eater of Gluttony, p.33). */
    fun hasChoices(v: Variant?, d: tc.engine.data.ModelDef) = !fullyFixed(d) || (v?.extraSlots?.get(d.id) ?: 0) > 0

    /** The Mamluk Faris, with any of its weapons: its Sworn Brethren (Mercenaries p.12) make a Fireteam with an ELITE model. */
    fun isFaris(d: tc.engine.data.ModelDef) = d.id.startsWith("mamluk-faris")

    /** Does the Builder open its editor on [d]? For its [hasChoices], or for the Fireteam of a Faris, which has no kit to choose (BUILDER-30). */
    fun opensEditor(v: Variant?, d: tc.engine.data.ModelDef) = hasChoices(v, d) || isFaris(d)

    /** The Scripture Guardian chooses its melee weapons: only Melee Weapons of its faction's Armoury (two 1-Handed or one 2-Handed), and no other Battlekit. */
    fun isGuardian(d: tc.engine.data.ModelDef) = d.id.startsWith("scripture-guardian")

    /** What a campaign gives a model (a promotion, Skills, Injuries): it was not bought. */
    private fun earned(data: GameData, id: String) = data.rules[id]?.tags.orEmpty().let { "CAMPAIGN-RULE" in it && "DISCOVERY" !in it }

    /** Why the Guardian `d` may not carry `id` (null if it may): the chosen kit is melee weapons only. */
    fun guardianBan(data: GameData, d: tc.engine.data.ModelDef, id: String): String? {
        // its own standard and fixed kit stays; INNATE kit of other entries or variants is not a Melee Weapon it may buy
        if (!isGuardian(d) || data.models.getValue(d.id).let { id in it.fixed || id in it.weapons || id in it.gear }) return null
        if (earned(data, id)) return null
        val w = data.weapons[id] ?: return "a Scripture Guardian carries only Melee Weapons bought from its Armoury"
        if (w.kind != tc.engine.data.WeaponKind.MELEE) return "a Scripture Guardian carries only Melee Weapons"
        val fac = factionTag(d.faction)
        // its starting weapons stay available; otherwise the faction's Armoury (items tagged for it, or carried by at least two of its entries)
        val shared = data.models.values.filter { it.faction == d.faction && !isGuardian(it) }.count { id in it.weapons } >= 2
        if (id !in data.models.getValue(d.id).weapons && "ARMOURY:$fac" !in w.tags && !shared) return "not in the ${d.faction} Armoury"
        val req = reqOf(w.tags, fac)
        if (req != null && !reqOk(d, req)) return "restricted to ${req.joinToString(" / ")}"
        return null
    }

    /**
     * Equipment that stays on a model: the entry's fixed kit, everything a Mercenary carries, and INNATE items of its own entry. An INNATE item a list
     * sells (a variant's, an option, an Armoury piece) is bought like any other: the Cloak of the Morningstar (Pride, 3 Glory, Court p.18) is ticked
     * and unticked in the Builder, and only stays on once bought.
     */
    fun isInnate(data: GameData, d: tc.engine.data.ModelDef, id: String): Boolean {
        if (fullyFixed(d) || id in d.fixed) return true
        val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return false
        if ("INNATE" !in tags) return false
        val own = data.models[d.id]?.let { id in it.weapons || id in it.gear } ?: true
        return own || tags.none { sellingTag(it) }
    }

    /** The Mechanized Heavy Infantry always wears Reinforced or Machine Armour (New Antioch and Prussia Compendia, Battlekit). */
    fun alwaysArmoured(d: tc.engine.data.ModelDef) = d.id == "mech-infantry"

    /** The model as the builder adds it: no equipment except what is INNATE (a Mercenary keeps all of its kit). */
    fun bareKey(data: GameData, id: String, extra: Collection<String> = emptyList()): String {
        val d = data.models.getValue(id)
        // a Mechanized Heavy Infantry always has Reinforced Armour (85) or Machine Armour (95): it is added with its armour, and the Builder swaps it
        val strip = if (fullyFixed(d) || isGuardian(d)) emptyList() else (d.weapons + d.gear).distinct().filter { !isInnate(data, d, it) && !(alwaysArmoured(d) && it in d.gear && "ARMOUR" in (data.rules[it]?.tags ?: emptyList())) }.map { "~$it" }
        val base = d.weapons + d.gear
        // an item the entry already carries is simply kept; anything else asked for is added
        return (listOf(id) + (strip.filter { it.removePrefix("~") !in extra } + extra.filter { it !in base }).distinct().sorted()).joinToString("+")
    }

    /** Entries that are only a ready-made kit of another unit (a Yoke Fiend with a muzzle and shotgun); the builder offers the base unit and its Battlekit options instead. */
    val KIT_ENTRIES = setOf("yoke-fiend-muzzled", "wretched-arquebus", "azeb-flamer", "azeb-kavass-flamer")

    /** Glory Points (☼) the models cost. */
    fun gloryCost(data: GameData, models: Map<String, Int>) = models.entries.sumOf { (id, n) -> n * data.gloryCost(data.model(id)) }

    /** Glory Points the warband costs with the variant's own prices (a Sloth Hunter costs 5 ☼, a Golden Seat Warlock no ☼). */
    fun gloryCost(data: GameData, r: Roster): Int {
        val live = r.models.filterValues { it > 0 }
        var total = gloryCost(data, live)
        val v = Variants.byId(r.variant) ?: return total
        // Supreme Blessing (Papal States): the Supreme Pontiff's Crucifix taken when the warband is created is free; only a replacement costs its 3 Glory.
        if (v.id == "papal" && live.keys.any { data.model(Variants.granted(v, it)).let { d -> "supreme-pontiffs-crucifix" in d.gear } }) total -= data.rules["supreme-pontiffs-crucifix"]?.glory ?: 0
        for ((id, price) in v.modelPrice) {
            val n = live.entries.filter { it.key.substringBefore('+') == id }.sumOf { it.value }
            val priced = if (price.firstOnly) minOf(1, n) else n
            total += priced * (price.glory - (data.models[id]?.glory ?: 0))
        }
        // a variant's own price (kitCost) replaces the Glory price too: Saint Methodius's Machine Gun is 50 ducats, not 2 Glory (Trench Pilgrims p.16)
        for (id in v.kitCost.keys) {
            val glory = data.itemGlory(v.faction, id).takeIf { it > 0 } ?: continue
            total -= glory * live.entries.sumOf { (key, k) -> k * data.model(key).let { d -> (d.weapons + d.gear).count { it == id } } }
        }
        return total
    }

    fun cost(data: GameData, models: Map<String, Int>) = models.entries.sumOf { (id, n) -> n * data.totalCost(data.model(id)) }

    /** What the warband costs in ducats, with the variant's price changes (Claymore Smiths, Cold Steel) and its Armoury pieces. */
    fun cost(data: GameData, r: Roster): Int = cost(data, r.models) + variantDelta(data, r) + armouryCost(data, r)

    /** The Battlekit a warband may keep in its Armoury for the game: the Grand Cannon, fielded as a gun battery (Sultanate p.21). */
    const val GUN_BATTERY = "grand-cannon"
    val ARMOURY_PIECES = listOf(GUN_BATTERY)

    /** Ducats of the pieces in the Armoury. */
    fun armouryCost(data: GameData, r: Roster): Int = r.armoury.entries.sumOf { (id, n) -> maxOf(0, n) * (data.weapons[id]?.cost ?: data.rules[id]?.cost ?: 0) }

    /**
     * SIM-25: what the Builder's Armoury section lists for the warband [r]: each piece its variant may keep there, and whether one more is accepted. Like
     * [options], the answer is [validate] itself; a warband that can keep nothing there gets an empty list.
     */
    fun armouryOptions(data: GameData, r: Roster): List<KitOption> = ARMOURY_PIECES.filter { armouryAllows(data, r.variant, it) }.map { id ->
        val before = kitErrors(data, r.copy(armoury = r.armoury - id))
        val after = kitErrors(data, r.copy(armoury = r.armoury + (id to (r.armoury[id] ?: 0) + 1)))
        val fresh = (after.keys - before.keys).firstOrNull()
        KitOption(id, has = (r.armoury[id] ?: 0) > 0, allowed = fresh == null, reason = fresh?.let { after.getValue(it) }, kind = if (fresh == null) null else Block.NOW)
    }

    /** May a warband of [variant] keep [id] in its Armoury? Only a piece of [ARMOURY_PIECES] that belongs to the variant. */
    private fun armouryAllows(data: GameData, variant: String?, id: String): Boolean =
        id in ARMOURY_PIECES && variant != null && "VARIANT-ITEM:$variant" in (data.weapons[id]?.tags ?: data.rules[id]?.tags).orEmpty()

    /**
     * What one more model `key` costs in a warband that already fields `others`, with the variant's prices:
     * Cold Steel halves the first copy of each Melee Weapon only once for the whole warband, so a model's price depends on the rest.
     */
    fun marginalCost(data: GameData, variant: String?, others: Map<String, Int>, key: String): Int {
        val base = others.filterValues { it > 0 }
        val with = base + (key to (base[key] ?: 0) + 1)
        return cost(data, Roster("", with, 0, variant)) - cost(data, Roster("", base, 0, variant))
    }


    /** [marginalCost] in Glory: what one more model `key` costs at the variant's own prices. */
    fun marginalGlory(data: GameData, variant: String?, others: Map<String, Int>, key: String): Int {
        val base = others.filterValues { it > 0 }
        val with = base + (key to (base[key] ?: 0) + 1)
        return gloryCost(data, Roster("", with, 0, variant)) - gloryCost(data, Roster("", base, 0, variant))
    }

    /** The model of [keys] a `firstOnly` price goes to: the one with a bought Goetic Power, which only the first may have (Greed's Warlock, Court p.21), else the first listed. */
    private fun firstOf(data: GameData, keys: List<String>, id: String): Int {
        val mine = keys.indices.filter { keys[it].substringBefore('+') == id }
        return mine.firstOrNull { i -> data.model(keys[i]).abilities.any { PowerClass.boughtGoetic(data, it) } } ?: mine.firstOrNull() ?: -1
    }

    /**
     * BUILDER-9: what each model costs in the warband, with the variant's own prices (`modelPrice`, `kitCost`, Cold Steel), one entry per model in
     * [Roster.modelIds] order; the entries sum exactly to [cost] less [armouryCost]. A `firstOnly` model price and Cold Steel's half price for the first copy of each Melee
     * Weapon go to the first model in that order that qualifies, as the warband list shows them.
     */
    fun modelCosts(data: GameData, r: Roster): List<Int> {
        val keys = r.models.filterValues { it > 0 }.entries.sortedBy { e -> data.models.keys.indexOf(e.key.substringBefore('+')) }.flatMap { (k, n) -> List(n) { k } }
        val out = keys.map { data.totalCost(data.model(it)) }.toMutableList()
        val v = Variants.byId(r.variant) ?: return out
        for ((id, price) in v.modelPrice) {
            val first = firstOf(data, keys, id)
            for ((i, k) in keys.withIndex()) if (k.substringBefore('+') == id && (!price.firstOnly || i == first)) out[i] += price.ducats - (data.models[id]?.baseCost ?: 0)
        }
        for ((id, n) in v.kitCost) {
            if (data.weapons[id] == null && data.rules[id] == null) continue
            val normal = data.itemCost(v.faction, id)
            for ((i, k) in keys.withIndex()) data.model(k).let { d -> out[i] += (d.weapons + d.gear).count { it == id } * (n - normal) }
        }
        if (v.coldSteel) {
            val melee = keys.distinct().flatMap { coldSteelWeapons(data, data.model(it)) }.distinct()
            for (w in melee) {
                val i = keys.indexOfFirst { w in coldSteelWeapons(data, data.model(it)) }
                if (i >= 0) out[i] -= (v.kitCost[w.id] ?: w.cost) / 2
            }
        }
        return out
    }

    /** SIM-30: the Glory Points of each model at the variant's own prices, in the order of [modelCosts]; they sum to [gloryCost]. */
    fun modelGlory(data: GameData, r: Roster): List<Int> {
        val keys = r.modelIds(data)
        val out = keys.map { data.gloryCost(data.model(it)) }.toMutableList()
        val v = Variants.byId(r.variant) ?: return out
        if (v.id == "papal") keys.indexOfFirst { data.model(Variants.granted(v, it)).let { d -> "supreme-pontiffs-crucifix" in d.gear } }.let { if (it >= 0) out[it] -= data.rules["supreme-pontiffs-crucifix"]?.glory ?: 0 }
        for ((id, price) in v.modelPrice) {
            val first = firstOf(data, keys, id)
            for ((i, k) in keys.withIndex()) if (k.substringBefore('+') == id && (!price.firstOnly || i == first)) out[i] += price.glory - (data.models[id]?.glory ?: 0)
        }
        for (id in v.kitCost.keys) {
            val glory = data.itemGlory(v.faction, id).takeIf { it > 0 } ?: continue
            for ((i, k) in keys.withIndex()) data.model(k).let { d -> out[i] -= (d.weapons + d.gear).count { it == id } * glory }
        }
        return out
    }

    /** BUILDER-9: each line of the warband list (a model key and all its copies) in ducats, with the variant's prices; the lines sum to [cost] less [armouryCost]. */
    fun lineCosts(data: GameData, r: Roster): Map<String, Int> {
        val keys = r.models.filterValues { it > 0 }.entries.sortedBy { e -> data.models.keys.indexOf(e.key.substringBefore('+')) }.flatMap { (k, n) -> List(n) { k } }
        return keys.zip(modelCosts(data, r)).groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
    }

    /** [lineCosts] in Glory; the lines sum to [gloryCost]. */
    fun lineGlory(data: GameData, r: Roster): Map<String, Int> =
        r.modelIds(data).zip(modelGlory(data, r)).groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }

    /** BUILDER-9: the warband as a game takes it: its models ([Roster.modelIds]) and what each one cost in it ([modelCosts]). */
    fun warband(data: GameData, r: Roster, name: String) = r.modelIds(data).let { ids -> tc.engine.sim.Warband(name, ids, modelCosts(data, r), ids.map { displayName(data, r.variant, it) }, modelGlory(data, r), maxOf(0, r.armoury[GUN_BATTERY] ?: 0),
        faction = Variants.byId(r.variant)?.faction ?: ids.firstOrNull()?.let { data.model(it).faction }, variant = r.variant) }

    /**
     * BUILDER-8: the name the warband's book prints for entry [key] in [variant] (Prussia's Lieutenant is the Hauptmann), else the entry's own name.
     * Where the variant charges its own price, a Glory price printed in the name ("Sin Eater (6 Glory)") is left out.
     */
    fun displayName(data: GameData, variant: String?, key: String): String {
        val id = key.substringBefore('+')
        val v = Variants.byId(variant)
        val name = v?.renames?.get(id) ?: data.models[id]?.name ?: data.model(key).name
        return if (v?.modelPrice?.containsKey(id) == true) name.replace(GLORY_IN_NAME, "") else name
    }

    private val GLORY_IN_NAME = Regex(""" \(\d+ Glory\)$""")

    /** Ducats the variant's own prices add or take off the plain total. */
    fun variantDelta(data: GameData, r: Roster): Int {
        val v = Variants.byId(r.variant) ?: return 0
        var delta = 0
        val live = r.models.filterValues { it > 0 }
        for ((id, price) in v.modelPrice) {
            val n = live.entries.filter { it.key.substringBefore('+') == id }.sumOf { it.value }
            delta += (if (price.firstOnly) minOf(1, n) else n) * (price.ducats - (data.models[id]?.baseCost ?: 0))
        }
        for ((id, n) in v.kitCost) {
            if (data.weapons[id] == null && data.rules[id] == null) continue
            val normal = data.itemCost(v.faction, id)
            val carried = live.entries.sumOf { (key, k) -> k * data.model(key).let { d -> (d.weapons + d.gear).count { it == id } } }
            delta += carried * (n - normal)
        }
        if (v.coldSteel) {
            // the first copy of each Melee Weapon the warband carries costs half (rounded down) of what it costs here
            val melee = live.keys.flatMap { coldSteelWeapons(data, data.model(it)) }.distinct()
            for (w in melee) delta -= (v.kitCost[w.id] ?: w.cost) / 2
        }
        return delta
    }

    /** The Melee Weapons [d] paid for, which Cold Steel halves (New Antioch p.18): a Mercenary's INNATE kit is not purchased (Rulebook p.26). */
    private fun coldSteelWeapons(data: GameData, d: tc.engine.data.ModelDef): List<tc.engine.data.WeaponDef> =
        if (fullyFixed(d)) emptyList()
        else d.weapons.filter { it !in d.fixed }.mapNotNull { data.weapons[it] }.filter { it.kind == tc.engine.data.WeaponKind.MELEE && "INNATE" !in it.tags }

    /** How many Goetic Powers the model may carry: its entry's, the variant's extra ones, and the Koraktor's. */
    fun powerSlots(data: GameData, v: Variant?, d: tc.engine.data.ModelDef): Int =
        (data.models[d.id]?.powerSlots ?: 0) + (v?.extraSlots?.get(d.id) ?: 0) + (if ("koraktor" in d.gear) 1 else 0) + (if ("gifted-familiar" in d.abilities) 1 else 0)   // Rulebook p.46

    /** The armouries Envious Eyes borrows from (Court p.29): New Antioch, Trench Pilgrims, Iron Sultanate and Heretic Legions. */
    val ENVY_SOURCES = listOf("NA", "TP", "SULTANATE", "HL")

    /**
     * RULES-1: the armouries an Envy warband can borrow [id] from: those of [ENVY_SOURCES] that sell it with a cost in ducats there (Court p.29, "Battlekit
     * that have a cost in 👑"): Martyrdom Pills from the Trench Pilgrims (20 ducats), not from New Antioch (1 Glory). An item of a Court variant
     * (`VARIANT-ITEM:`) counts only through an ordinary armoury that also sells it (the Flail/Scourge of the Trench Pilgrims).
     */
    fun envySources(data: GameData, id: String): List<String> {
        val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return emptyList()
        if ("ARMOURY:COURT" in tags || "INNATE" in tags || "POWER" in tags) return emptyList()
        if (data.models.values.any { m -> m.faction == "Court" && (id in m.weapons || id in m.gear) }) return emptyList()
        return ENVY_SOURCES.filter { s -> "ARMOURY:$s" in tags && data.itemGlory(GameData.ARMOURY_FACTION.getValue(s), id) == 0 && data.itemCost(GameData.ARMOURY_FACTION.getValue(s), id) > 0 }
    }

    /**
     * A piece of another faction's kit with a cost in ducats: the Envious Eyes borrowed kit (Court p.29). Sold by an armoury Envy borrows from
     * ([envySources]), or carried by another faction's entry and priced in ducats.
     */
    fun isBorrowed(data: GameData, id: String): Boolean {
        if (envySources(data, id).isNotEmpty()) return true
        val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return false
        if ((data.weapons[id]?.glory ?: data.rules[id]?.glory ?: 0) > 0 || (data.weapons[id]?.cost ?: data.rules[id]?.cost ?: 0) == 0) return false
        return "ARMOURY:COURT" !in tags && tags.none { it.startsWith("VARIANT-ITEM:") || it.startsWith("ARMOURY:") } && "INNATE" !in tags && "POWER" !in tags &&
            data.models.values.any { m -> m.faction != "Court" && (id in m.weapons || id in m.gear) } &&
            data.models.values.none { m -> m.faction == "Court" && (id in m.weapons || id in m.gear) }
    }

    /**
     * RULES-1: the armouries model [d] of variant [v] may take [id] from when it is not in its own lists: Envious Eyes (Court), Weapon Collections
     * (House of Wisdom), Corrupt Merchants (Knights of Avarice), Knight of the Rotten Cross (Black Grail p.11). Empty when the model's own armoury
     * sells it, or no rule lets it borrow it. Each piece is bought, and priced, as the armoury it comes from sells it.
     */
    fun borrowSources(data: GameData, v: Variant?, d: tc.engine.data.ModelDef, id: String, campaign: Boolean = false): List<String> {
        val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return emptyList()
        val fac = factionTag(d.faction)
        if (inArmoury(tags, fac, campaign) || "OPTION:$fac" in tags) return emptyList()
        val out = LinkedHashSet<String>()
        if (d.faction == "Court" && (v?.borrowedKit ?: 0) > 0) out += envySources(data, id)
        if (v != null) out += v.collections.filter { "ARMOURY:$it" in tags }
        if (fac == "GRAIL" && "knight-rotten-cross" in d.abilities && id in data.weapons && "GRENADE" !in tags) out += listOf("NA", "HL").filter { "ARMOURY:$it" in tags }
        return out.toList()
    }

    /**
     * RULES-37: does the armoury of the faction [tag] sell a piece with these [tags]? `ARMOURY:` pieces always; `CAMPAIGN:` ones (its Campaign Glory Items,
     * Rulebook pp.65-66, that no one-off game sells) only in a [campaign].
     */
    fun inArmoury(tags: List<String>, tag: String, campaign: Boolean): Boolean = "ARMOURY:$tag" in tags || (campaign && "CAMPAIGN:$tag" in tags)
    /** RULES-37: is the piece sold in campaigns alone, by every faction that has it? */
    fun campaignOnly(tags: List<String>): Boolean = tags.any { it.startsWith("CAMPAIGN:") } && tags.none { it.startsWith("ARMOURY:") }
    /** A tag that names a list the piece is bought from. */
    private fun sellingTag(t: String) = t.startsWith("VARIANT-ITEM:") || t.startsWith("OPTION:") || t.startsWith("ARMOURY:") || t.startsWith("CAMPAIGN:") || t.startsWith("WHO:")

    /** Does the model meet a "REQ:" list (ELITE, an entry id, Machine Armour, ...)? */
    fun reqOk(d: tc.engine.data.ModelDef, req: List<String>): Boolean = req.any { r ->
        when (r) { "ELITE" -> "ELITE" in d.keywords; "LEADER" -> "LEADER" in d.keywords; "MACHINE" -> "machine-armour" in d.gear; "DEMONIC-ONLY" -> "DEMONIC" in d.keywords; "CHEWA" -> "chewa" in d.abilities; else -> d.id == r }
    }

    /**
     * Why `id` can never be added to this Court entry (null if it can): the Battlekit sentences of the compendium entries (pp.11-15). They hold for kit
     * from every source, a Sin warband's own armoury included (a Pride Sorcerer has no Lightbringer Rifle, p.11). Goetic Powers are not Battlekit and
     * keep their own rules; INNATE kit of another entry is not bought (a variant's INNATE purchase, such as the Cloak of the Morningstar, still is).
     * The Desecrated Saint's "no other Battlekit" is in [Loadout] with its arms.
     */
    /**
     * RULES-4: whether [w] counts as a Ranged Weapon for a "cannot have Ranged Weapons" rule. The Rocket-Propelled Grenade (the only `SPECIAL`
     * ranged item) is "a piece of Equipment that can be used once ... as a Ranged Weapon" (Rulebook p.73): Equipment for every kit rule,
     * as the Takwin's Seal of Solomon already reads it (decided 2026-12-13). Fired in play like any Ranged Weapon.
     */
    fun isRangedWeaponForKit(w: tc.engine.data.WeaponDef) = w.kind == tc.engine.data.WeaponKind.RANGED && "SPECIAL" !in w.tags

    fun kitBan(data: GameData, d: tc.engine.data.ModelDef, id: String): String? {
        if (d.faction != "Court" || fullyFixed(d)) return null
        val w = data.weapons[id]
        val r = data.rules[id]
        val tags = w?.tags ?: r?.tags ?: return null
        if ("POWER" in tags || ("INNATE" in tags && tags.none { it.startsWith("VARIANT-ITEM:") })) return null
        val cost = data.itemCost(d.faction, id)
        val glory = data.itemGlory(d.faction, id)
        val ranged = w != null && isRangedWeaponForKit(w) && "GRENADE" !in tags
        return when (d.id) {
            "sorcerer" -> if (w != null && isRangedWeaponForKit(w)) "a Sorcerer cannot have Ranged Weapons or Grenades" else null
            "hunter-left-hand-path" -> when {
                w != null && w.hands == 2 -> "a Hunter of the Left-Hand Path cannot have 2-Handed Weapons"
                "SHIELD" in tags -> "a Hunter of the Left-Hand Path cannot have Shields"
                else -> null
            }
            // "Battlekit ... that costs up to 10 👑" (p.14): a Glory price is not one (as for the Wretched of the Legions, Heretic Legions p.11),
            // unless the item is made for them: the Cruel Helmet, "Wretched only", 2 Glory (Rulebook p.69)
            "wretched", "wretched-arquebus" -> if ((cost > 10 || glory > 0) && reqOf(tags, "COURT")?.contains(d.id) != true) "a Wretched can only have Battlekit costing 10 or less (no Glory items)" else null
            "yoke-fiend", "yoke-fiend-muzzled" -> if (ranged && cost > 30) "a Yoke Fiend's Ranged Weapon must cost 30 or less" else null
            "pit-locust" -> if (id != "crown-of-hellfire") "a Pit Locust can only have a Crown of Hellfire" else null
            "hell-knight" -> if ("ARMOUR" in tags && id != "infernal-iron-armour") "a Hell Knight always has Infernal Iron Armour and no other armour" else null
            else -> null
        }
    }

    /** Entries in the roster that the data does not know (a roster saved by a different version, say). */
    fun unknown(data: GameData, models: Map<String, Int>): List<String> = models.keys.filter {
        try { data.model(it); false } catch (e: Exception) { true }
    }

    /** The faction's name in data tags (`ARMOURY:NA`, `OPTION:TP`, `LIMIT-SULTANATE:`, `REQ-COURT:`). */
    fun factionTag(faction: String) = when (faction) { "New Antioch" -> "NA"; "Trench Pilgrims" -> "TP"; "Heretic Legions" -> "HL"; "Heretic Naval Raiders" -> "NAVAL"; "Black Grail" -> "GRAIL"; else -> faction.uppercase() }

    /**
     * The "X only" restriction of an item in the armoury of faction `tag`: its `REQ-<tag>:` list, else its `REQ:` list. The Trench Pilgrims' restrictions
     * are all printed as `REQ-TP:` (their Automatic Pistol, Misericordia and Martyrdom Pills are open to any model, unlike New Antioch's); so are the
     * Procession of the Sacred Affliction's (`REQ-PROCESSION:`).
     */
    fun reqOf(tags: List<String>, tag: String): List<String>? =
        (tags.firstOrNull { it.startsWith("REQ-$tag:") } ?: if (tag == "TP" || tag == "PROCESSION" || tag == "HL" || tag == "NAVAL" || tag == "GRAIL") null else tags.firstOrNull { it.startsWith("REQ:") })?.substringAfter(':')?.split('+')
    /** The Battlekit a model without ELITE has that only ELITE models may carry (What's Mine Is Yours, Rulebook p.48). */
    private fun borrowed(data: GameData, d: tc.engine.data.ModelDef, tag: String): List<String> = if ("ELITE" in d.keywords) emptyList() else {
        val base = data.models.getValue(d.id)
        (d.weapons + d.gear).filter { it !in base.weapons && it !in base.gear }.filter { id -> reqOf(data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList(), tag)?.let { "ELITE" in it && !reqOk(d, it) } == true }
    }

    /**
     * Is `id` in a list this model may buy from (Rulebook p.43: a warband buys from its Faction's Armoury Tables, "X only" stipulations aside)? The faction's
     * Armoury (`ARMOURY:`), an option its entries print (`OPTION:`), a warband variant's kit (`VARIANT-ITEM:`, checked against the variant in `variant`),
     * a Court Goetic Power (`WHO:`, checked with the power slots), the Envious Eyes borrowed kit (Court p.29), the entry's own standard kit, and what the
     * variant grants. Rules that are not purchases (special rules, Fireteam letters) are left to their own checks.
     */
    fun listed(data: GameData, v: Variant?, d: tc.engine.data.ModelDef, id: String, campaign: Boolean = false): Boolean {
        val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return true
        // INNATE kit is listed only where its own entry has it or a list sells it (a Sorcerer's Burning Inferno is no one else's)
        if ("SPECIAL-RULE" in tags || "ABILITY-OF-VARIANT" in tags || tags.any { it.startsWith("FIRETEAM:") }) return true
        val base = data.models[d.id] ?: return true
        if (id in base.weapons || id in base.gear || id in base.abilities || id in base.fixed) return true
        if (v != null && (v.grants["*"].orEmpty() + v.grants[d.id].orEmpty()).contains(id)) return true
        val fac = factionTag(d.faction)
        if (inArmoury(tags, fac, campaign) || "OPTION:$fac" in tags || tags.any { it.startsWith("VARIANT-ITEM:") }) return true
        if (d.faction == "Court" && PowerClass.boughtGoetic(data, id)) return true
        if (d.faction == "Court" && (v?.borrowedKit ?: 0) > 0 && isBorrowed(data, id)) return true
        if (v != null && v.collections.any { "ARMOURY:$it" in tags }) return true
        if (v != null && id in v.extraKit) return true
        return false
    }

    private val candidateCache = weakMap<GameData, List<String>>()
    /**
     * Every piece of kit some model may be given: weapons, Battlekit, abilities and powers that are bought. Not INNATE kit (unless a list sells it), a profile
     * an ability or a dual-purpose weapon brings with it (`ABILITY-ATTACK`, the target of a `DUAL:` tag), special rules or Fireteam letters.
     */
    fun candidates(data: GameData): List<String> = synchronized(candidateCache) {
        candidateCache.getOrPut(data) {
            val skip = setOf("SPECIAL-RULE", "ABILITY-OF-VARIANT", "ABILITY-ATTACK")
            // INNATE kit stays on its model, but a variant's INNATE purchase (Cloak of the Morningstar, Craven Vassalage) is still bought
            fun bought(tags: List<String>) = "INNATE" !in tags || tags.any { sellingTag(it) }
            val profiles = data.weapons.values.flatMap { w -> w.tags.filter { it.startsWith("DUAL:") }.map { it.removePrefix("DUAL:") } }.toSet()
            data.weapons.values.filter { w -> w.tags.none { it in skip } && bought(w.tags) && w.id !in profiles }.map { it.id } +
                data.rules.values.filter { r -> r.tags.none { it in skip || it.startsWith("FIRETEAM:") } && bought(r.tags) }.map { it.id }
        }
    }

    /**
     * The model key with `id` added, the way the Builder adds it: a piece of the entry's standard kit is put back (its "~" token goes), anything else is added;
     * "dup:x" is a second copy of a 1-Handed weapon. A new suit of Armour replaces the one the model wears unless that one is fixed. A dual-purpose weapon's
     * Melee profile that the entry lists on its own (the Yüzbaşı's Halberd-Gun) comes back with it.
     */
    fun withKit(data: GameData, key: String, id: String): String {
        val baseId = key.substringBefore('+')
        val base = data.models.getValue(baseId)
        val toks = key.split('+').drop(1).toMutableSet()
        val baseKit = base.weapons + base.gear + base.abilities
        if (id.startsWith("dup:")) toks += id
        else if ('@' in id) {
            // RULES-1: a borrowed piece with its source armoury replaces the same piece from any other source
            val bare = id.substringBefore('@')
            toks.removeAll { it == bare || it == "~$bare" || it.substringBefore('@') == bare }
            toks += id
        } else {
            if ("ARMOUR" in (data.rules[id]?.tags ?: emptyList())) {
                for (a in data.model(key).gear.filter { it != id && "ARMOUR" in (data.rules[it]?.tags ?: emptyList()) && it !in base.fixed }) {
                    if (a in baseKit) toks += "~$a" else toks -= a
                }
            }
            toks -= "~$id"
            if (id !in baseKit) toks += id
            // a dual-purpose weapon brings its Melee profile back with it (Rulebook p.33)
            data.weapons[id]?.tags?.filter { it.startsWith("DUAL:") }?.forEach { toks -= "~" + it.removePrefix("DUAL:") }
        }
        return (listOf(baseId) + toks.sorted()).joinToString("+")
    }

    private fun norm(t: String) = t.replace(Regex("[0-9]+"), "#")
    /** Budget and Glory are the warband's business, not a reason to hide a piece of kit. */
    private fun kitErrors(data: GameData, r: Roster, camp: CampaignRules? = null): Map<String, String> =
        validate(data, r, camp).filter { it.severity == Severity.ERROR && !it.budget }.associate { norm(it.text) to it.text }

    /**
     * APP-181: the weapons a model can buy, by the ids of [withKit]: what the Builder offers it ([options]) in a warband of that one model, of the first variant
     * that may field it. Takes up to 0.5 s in a browser.
     */
    fun arms(data: GameData, id: String): List<String> {
        val variant = if (variantAllows(null, id)) null else Variants.all.firstOrNull { variantAllows(it, id) }?.id
        return options(data, Roster("calculator", mapOf(id to 1), 100000, variant, 1000), id)
            .filter { it.allowed && !it.has && !it.id.startsWith("dup:") && it.id.substringBefore('@') in data.weapons }.map { it.id }
    }

    /**
     * What the Builder may list for the model `key` of roster `r` (`r.models` holds it at least once; one copy is the one being edited): every candidate the
     * model has, and whether each other one would be accepted. The answer is `validate` itself: a piece of kit is allowed when adding it (a suit of Armour
     * swapped in, see [withKit]) brings no new error to the warband, counts in the error texts ignored. Kit outside the model's lists ([listed]) is refused
     * without running `validate`, for the same reason `validate` gives. What the variant grants the model is left out (it is not bought). A Mercenary
     * whose kit is all INNATE has no options, except the Goetic Powers of one its variant gives a slot ([hasChoices]).
     */
    fun options(data: GameData, r: Roster, key: String, camp: CampaignRules? = null): List<KitOption> {
        val v = Variants.byId(r.variant)
        val d = data.model(key)
        if (!hasChoices(v, d)) return emptyList()
        val powersOnly = fullyFixed(d)
        val rest = LinkedHashMap(r.models).also { m -> val n = m[key] ?: 0; if (n <= 1) m.remove(key) else m[key] = n - 1 }
        fun errsWith(k: String) = kitErrors(data, r.copy(models = LinkedHashMap(rest).also { it[k] = (it[k] ?: 0) + 1 }), camp)
        val before = errsWith(key)
        val granted = data.model(Variants.granted(v, key))
        val tokens = key.split('+').drop(1).toSet()
        // what the variant gives this model for free is not a purchase (Hit & Run, Highland Strength, Masters of the Grenade)
        val free = (v?.grants?.get("*").orEmpty() + v?.grants?.get(d.id).orEmpty()).toSet()
        val dups = if (powersOnly) emptyList() else d.weapons.distinct().filter { id -> data.weapons[id]?.let { it.hands == 1 && "GRENADE" !in it.tags && "INNATE" !in it.tags } == true && id !in d.fixed }.map { "dup:$it" }
        val out = ArrayList<KitOption>()
        // BUILDER-7: a refusal is NOW when the model would take the piece in a warband of its own (the rest of the warband stops it) or as its bare
        // entry (its current kit stops it: a Bayonet without a lugged gun); otherwise, and for another variant's items, it is NEVER
        fun okAlone(k: String, with: String): Boolean = runCatching {
            val b = kitErrors(data, Roster("t", mapOf(k to 1), r.budget, r.variant, r.glory), camp)
            (kitErrors(data, Roster("t", mapOf(withKit(data, k, with) to 1), r.budget, r.variant, r.glory), camp).keys - b.keys).isEmpty()
        }.getOrDefault(false)
        // a piece that NEEDS another (the Bayonet and its Bayonet Lug) is NOW whenever it is in the model's lists: buying the other piece unlocks it
        fun needs(id: String) = (data.weapons[id.substringBefore('@')]?.tags ?: data.rules[id.substringBefore('@')]?.tags).orEmpty().any { it.startsWith("NEEDS:") }
        fun blockOf(id: String): Block =
            if (!id.startsWith("dup:") && !variantKitOk(data, v, id)) Block.NEVER else if (needs(id) || okAlone(key, id) || okAlone(bareKey(data, d.id), id)) Block.NOW else Block.NEVER
        // the entry's own printed abilities (FEAR, TOUGH, its ACTIONs) are not purchases: the Builder shows them with the profile, never as kit
        val printed = data.models[d.id]?.abilities.orEmpty().toSet() - tokens
        fun offGame(id: String) = camp == null && campaignOnly(data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList())
        for (id in candidates(data).filter { it !in free && it !in printed && (!powersOnly || PowerClass.boughtGoetic(data, it)) && !offGame(it) } + dups) {
            if (if (id.startsWith("dup:")) id in tokens else (id in d.weapons || id in d.gear || id in d.abilities)) { out += KitOption(id, has = true, allowed = true); continue }
            if (!id.startsWith("dup:") && !isGuardian(d) && !listed(data, v, granted, id, camp != null)) {
                out += KitOption(id, has = false, allowed = false, reason = "not in the ${d.faction} lists", kind = Block.NEVER); continue
            }
            // RULES-1: a borrowed piece is offered as "id@SRC", once per price among the armouries it may come from (Martyrdom Pills: Trench Pilgrims 20 ducats)
            val srcs = if (id.startsWith("dup:")) emptyList() else borrowSources(data, v, granted, id, camp != null)
            if (srcs.isNotEmpty()) {
                for (src in srcs.distinctBy { s -> data.itemCost(d.faction, id, s) to data.itemGlory(d.faction, id, s) }) {
                    val sid = "$id@$src"
                    val after = runCatching { errsWith(withKit(data, key, sid)) }.getOrElse { mapOf("x" to "unknown kit") }
                    val fresh = after.keys - before.keys
                    out += KitOption(sid, has = false, allowed = fresh.isEmpty(), reason = fresh.firstOrNull()?.let { after.getValue(it) }, kind = if (fresh.isEmpty()) null else blockOf(sid))
                }
                continue
            }
            val after = runCatching { errsWith(withKit(data, key, id)) }.getOrElse { mapOf("x" to "unknown kit") }
            val fresh = after.keys - before.keys
            out += KitOption(id, has = false, allowed = fresh.isEmpty(), reason = fresh.firstOrNull()?.let { after.getValue(it) }, kind = if (fresh.isEmpty()) null else blockOf(id))
        }
        return out
    }

    /** May a warband of variant [v] (null = the standard list) field entry [id]? Entries of other variants are out, and those the variant forbids. */
    fun variantAllows(v: Variant?, id: String): Boolean =
        if (v == null) Variants.all.none { id in it.own } else id !in v.forbidden && (id in v.own || Variants.all.none { id in it.own })

    /** May a warband of [faction] and variant [v] take any entry that is a LEADER? Not in the House of Wisdom (Sultanate p.22) or Envy (Court p.28). */
    fun leaderEntryAvailable(data: GameData, faction: String, v: Variant?): Boolean =
        data.models.values.any { it.faction == faction && "LEADER" in it.keywords && variantAllows(v, it.id) }

    /** Is the Troop Flag (Rulebook p.41: LEADER) in the armoury of [faction], and not barred by the variant? */
    private fun troopFlagSold(data: GameData, faction: String, v: Variant?): Boolean =
        "ARMOURY:${factionTag(faction)}" in data.rules.getValue("troop-flag").tags && "troop-flag" !in (v?.forbiddenKit ?: emptySet())

    /**
     * May a model [d] of a [v] warband carry kit token [token]? Another variant's items and the variant's forbidden kit are out; "~x" removals always stay.
     * A borrowed piece ("id@SRC") stays only while the warband still borrows it from that armoury (checked when [d] is given).
     */
    internal fun variantKitOk(data: GameData, v: Variant?, token: String, d: tc.engine.data.ModelDef? = null): Boolean {
        if (token.startsWith("~")) return true
        val id = token.removePrefix("dup:").substringBefore('@')
        if ('@' in token) return id !in (v?.forbiddenKit ?: emptySet()) && (d == null || token.substringAfter('@') in borrowSources(data, v, d, id))
        val tags = data.rules[id]?.tags ?: data.weapons[id]?.tags ?: return true
        val vi = tags.firstOrNull { it.startsWith("VARIANT-ITEM:") }?.removePrefix("VARIANT-ITEM:")
        return (vi == null || vi == v?.id) && id !in (v?.forbiddenKit ?: emptySet())
    }

    /** BUILDER-7: does a saved model key (a preset) use only kit a [variant] warband may carry, and no legacy Sin token? */
    fun presetFits(data: GameData, variant: String?, key: String): Boolean {
        val v = Variants.byId(variant)
        val toks = key.split('+').drop(1)
        return variantAllows(v, key.substringBefore('+')) && toks.none { it.startsWith("aura-") } && toks.all { variantKitOk(data, v, it) }
    }

    /** What [repairForVariant] did: the repaired roster, each piece of kit taken off (model key before the change, item id), each model dropped (its key) and the Armoury pieces dropped. */
    data class Repair(val roster: Roster, val removed: List<Pair<String, String>>, val dropped: List<String>, val added: List<String>, val armouryDropped: Map<String, Int> = emptyMap())

    /**
     * BUILDER-7: the warband [r] moved to [newVariant] (null = the standard list): models the new rules forbid are dropped, and those over its `max`;
     * another variant's items, the new variant's forbidden kit and legacy Sin tokens come off; "~x" removals stay unless they removed what the old variant
     * forbade; the new variant's mandatory entries are added bare. The Builder shows [Repair.removed] and [Repair.dropped] before it applies the change.
     */
    fun repairForVariant(data: GameData, r: Roster, newVariant: String?): Repair {
        val old = Variants.byId(r.variant); val nv = Variants.byId(newVariant)
        val removed = ArrayList<Pair<String, String>>(); val dropped = ArrayList<String>(); val added = ArrayList<String>()
        val out = LinkedHashMap<String, Int>()
        for ((k, n) in r.models) {
            if (n <= 0) continue
            val b = k.substringBefore('+')
            if (!variantAllows(nv, b)) { repeat(n) { dropped += k }; continue }
            var toks = k.split('+').drop(1).filter { t ->
                val keep = !t.startsWith("aura-") && variantKitOk(data, nv, t, data.model(k)) && !(t.startsWith("~") && t.removePrefix("~") in (old?.forbiddenKit ?: emptySet()))
                if (!keep && !t.startsWith("~") && !t.startsWith("aura-")) removed += k to t.removePrefix("dup:").substringBefore('@')
                keep
            }
            var eff = data.model((listOf(b) + toks).joinToString("+"))
            // a Goetic Power the new variant leaves no slot for goes (Gluttony's extra one for a Sin Eater or Pit Locust, Court p.33)
            if (eff.faction == "Court") {
                val bought = toks.filter { PowerClass.boughtGoetic(data, it) }
                for (p in bought.drop(powerSlots(data, nv, eff))) { toks = toks - p; removed += k to p }
                eff = data.model((listOf(b) + toks).joinToString("+"))
            }
            // a Mercenary keeps its INNATE Battlekit whatever the variant forbids (Mercenaries p.5)
            nv?.forbiddenKit?.filter { (it in eff.weapons || it in eff.gear) && !(eff.innateKit && isInnate(data, eff, it)) }?.forEach { toks = toks + "~$it"; removed += k to it }
            val nk = (listOf(b) + toks.distinct().sorted()).joinToString("+")
            out[nk] = (out[nk] ?: 0) + n
        }
        // a new max for an entry (the variant's, else the entry's own): the copies listed last go
        for (id in out.keys.map { it.substringBefore('+') }.distinct()) {
            val max = nv?.max?.get(id) ?: data.models[id]?.max ?: continue
            var over = out.entries.filter { it.key.substringBefore('+') == id }.sumOf { it.value } - max
            for (k in out.keys.filter { it.substringBefore('+') == id }.reversed()) {
                if (over <= 0) break
                val take = minOf(over, out.getValue(k)); over -= take
                repeat(take) { dropped += k }
                if (out.getValue(k) == take) out.remove(k) else out[k] = out.getValue(k) - take
            }
        }
        // the mandatory entries (Master Assassin, Silahdar, an Alchemist) are added bare
        nv?.required?.forEach { (rid, range) ->
            if (range.first > 0 && out.keys.none { it.substringBefore('+') == rid } && data.models[rid] != null) { val k = bareKey(data, rid); out[k] = 1; added += k }
        }
        val (kept, lost) = r.armoury.filterValues { it > 0 }.entries.partition { armouryAllows(data, newVariant, it.key) }
        return Repair(r.copy(models = out, variant = newVariant, armoury = kept.associate { it.toPair() }), removed.distinct(), dropped, added, lost.associate { it.toPair() })
    }

    /** Warband-building checks that the data can express. Errors make the warband illegal; warnings are worth a look. */
    fun validate(data: GameData, r: Roster, camp: CampaignRules? = null): List<Problem> {
        val out = ArrayList<Problem>()
        fun err(t: String, budget: Boolean = false) { out += Problem(Severity.ERROR, t, budget) }
        fun warn(t: String) { out += Problem(Severity.WARNING, t) }
        val bad = unknown(data, r.models)
        if (bad.isNotEmpty()) { err(Tr.t("roster.unknown_models", "v" to bad.joinToString())); return out }
        val v0 = Variants.byId(r.variant)
        val entries = r.models.filterValues { it > 0 }.flatMap { (id, n) -> List(n) { data.model(Variants.granted(v0, id)) } }
        if (entries.isEmpty()) { err(Tr.t("roster.the_warband_is_empty")); return out }

        if (entries.map { it.faction }.distinct().size > 1) err(Tr.t("roster.a_warband_cannot_mix_factions", "v" to (entries.map { it.faction }.distinct().joinToString())))
        val total = cost(data, r)
        val budget = r.budget + (v0?.budgetAdjust ?: 0)
        if (camp == null && total > budget) err(Tr.t("roster.over_budget_of_ducats", "total" to total, "budget" to budget) + if (v0 != null && v0.budgetAdjust != 0) " " + Tr.t("roster.has_fewer_than_the_game", "v0Name" to v0.name, "v" to -v0.budgetAdjust) else "", budget = true)

        val gloryUsed = gloryCost(data, r)
        val gloryAllowed = r.glory + (v0?.gloryBonus ?: 0)
        if (camp == null && gloryUsed > gloryAllowed) err(Tr.t("roster.over_glory_budget_of", "gloryUsed" to gloryUsed, "gloryAllowed" to gloryAllowed), budget = true)
        // 0-1 / 0-3 limits per entry
        val variant = Variants.byId(r.variant)
        // "must include 1 X" holds when the warband is created: once killed, X need not be replaced (Rulebook p.44)
        fun wrongLeader(n: Int) = if (camp == null) n != 1 else n > 1
        if (r.variant != null && variant == null) err(Tr.t("roster.unknown_warband_variant", "variant" to r.variant))
        val faction0 = entries.first().faction
        if (faction0 == "Sultanate" && variant == null) { val n = entries.count { it.id == "yuzbasi" }; if (wrongLeader(n)) err(Tr.t("roster.an_iron_sultanate_warband_must", "n" to n, "model" to Names.modelNamed("Yüzbaşı"))) }
        if (faction0 == "Trench Pilgrims" && variant == null) { val n = entries.count { it.id == "war-prophet" }; if (wrongLeader(n)) err(Tr.t("roster.a_trench_pilgrims_warband_must", "n" to n, "model" to Names.modelNamed("War Prophet"))) }
        // "A Sacred Affliction Warband must include 1 Lazarist Prophet" (Procession p.21)
        if (faction0 == "Procession") { val n = entries.count { it.id == "lazarist-prophet" }; if (wrongLeader(n)) err(Tr.t("roster.a_procession_of_the_sacred", "n" to n, "model" to Names.modelNamed("Lazarist Prophet"))) }
        // "A Heretic Legions Warband must include 1 Heretic Priest" (p.8); Artillery Witch Battery: a 2nd Artillery Witch at a Threshold of 1,000 or more (p.12)
        if (faction0 == "Heretic Legions") {
            val n = entries.count { it.id == "heretic-priest" }; if (wrongLeader(n)) err(Tr.t("roster.a_heretic_legions_warband_must", "n" to n, "model" to Names.modelNamed("Heretic Priest")))
            val witches = entries.count { it.id == "artillery-witch" }; if (witches > 1 && r.budget < 1000) err(Tr.t("roster.a_nd_one_needs_a", "witches" to witches, "model" to Names.modelNamed("Artillery Witch")))
            // Heretic Legionnaires (p.10): never more Legionnaires than Heretic Troopers
            val leg = entries.count { it.id == "heretic-trooper" && ("legionnaire-ranged" in it.abilities || "legionnaire-melee" in it.abilities) }
            val troopers = entries.count { it.id == "heretic-trooper" } - leg
            if (leg > troopers) err(Tr.t("roster.heretic_legionnaires_no_more_legionnaires", "leg" to leg, "troopers" to troopers))
        }
        // "A Heretic Naval Raiders Warband must include 1 Heretic Captain" (p.20); Legionnaires (p.27); Unseen Advance (p.11); Abyssal Armour (p.22)
        if (faction0 == "Heretic Naval Raiders") {
            val n = entries.count { it.id == "heretic-captain" }; if (wrongLeader(n) && variant?.id != "choir") err(Tr.t("roster.a_heretic_naval_raiders_warband", "n" to n, "model" to Names.modelNamed("Heretic Captain")))
            val leg = entries.count { it.id == "heretic-raider" && ("naval-legionnaire-ranged" in it.abilities || "naval-legionnaire-melee" in it.abilities) }
            val raiders = entries.count { it.id == "heretic-raider" } - leg
            if (leg > raiders) err(Tr.t("roster.legionnaires_no_more_legionnaires_than", "leg" to leg, "raiders" to raiders, "model" to Names.modelNamed("Heretic Raider")))
            for (d in entries.distinctBy { it.key }) {
                if ("unseen-advance" in d.abilities && "ELITE" in d.keywords && tc.engine.campaign.PROMOTED !in d.gear + d.abilities) err(Tr.t("roster.is_only_for_models_without", "dName" to d.name, "rule" to Names.rule("Unseen Advance")))
                if ("abyssal-armour" in d.abilities && "reinforced-armour" !in d.gear) err(Tr.t("roster.is_an_upgrade_of", "dName" to d.name, "rule" to Names.rule("Reinforced Armour"), "rule2" to Names.rule("Abyssal Armour")))
            }
        }
        // The Order of the Fly (Black Grail pp.10-11): a Lord of Tumours with up to 2 Plague Knights, or 1-3 Plague Knights; Grail Strains (p.13);
        // Jealous Obsession (p.8): at most 2 models with Grail Devotees, one bought in ducats and one in Glory each
        if (faction0 == "Black Grail") {
            val lords = entries.count { it.id == "lord-of-tumours" }; val knights = entries.count { it.id == "plague-knight" }
            // (Dirge of the Lost Hegemon, p.17: 1 Executor and 0-2 Plague Knights instead, checked by the variant)
            if (variant?.id != "dirge" && lords == 0 && knights !in (if (camp == null) 1 else 0)..3) err(Tr.t("roster.a_cult_of_the_black", "knights" to knights, "model" to Names.modelNamed("Lord of Tumours")))
            if (lords > 0 && knights > 2) err(Tr.t("roster.a_can_be_accompanied_by", "knights" to knights, "model" to Names.modelNamed("Lord of Tumours")))
            val strains = if (r.budget >= 1000) 2 else 1
            for (d in entries.distinctBy { it.key }) if (d.abilities.count { PowerClass.has(data.rules[it]?.tags, PowerClass.GRAIL_STRAIN) } > strains) err(Tr.n("roster.at_most_grail_strain", strains, "dName" to d.name))
            val devoted = entries.count { d -> d.gear.any { it == "grail-devotee" || it == "grail-devotee-glory" } }
            if (devoted > 2) err(Tr.t("roster.grail_devotees_at_most_models", "devoted" to devoted))
        }
        // Shepherds and Lambs (Blessed Flock, Procession p.44): 1 Lazarist Castigator for each 2 Lazarist Communicants or part thereof
        if (variant?.id == "flock") { val c = entries.count { it.id == "lazarist-communicant" }; val k = entries.count { it.id == "lazarist-castigator" }
            if (k < (c + 1) / 2) err(Tr.t("roster.lazarist_communicants_need_lazarist_castigators", "c" to c, "v" to (c + 1) / 2, "k" to k, "rule" to Names.rule("Shepherds and Lambs"))) }
        if (variant != null) variant(data, variant, entries, faction0, camp, ::err, ::warn)
        else {
            val vOnly = Variants.all.flatMap { it.own }.toSet()
            for (d in entries.filter { !foundGolem(it) }.distinctBy { it.id }) if (d.id in vOnly) err(Tr.t("roster.belongs_to_a_warband_variant", "dName" to d.name))
            for (d in entries.distinctBy { it.key }) for (t in d.key.split('+').drop(1)) {
                val tt = data.rules[t]?.tags ?: data.weapons[t]?.tags
                if (tt != null && "ARMOURY:${factionTag(d.faction)}" in tt || foundOk(data, d, t, camp)) continue
                val vi = tt?.firstOrNull { it.startsWith("VARIANT-ITEM:") }
                if (vi != null) err(Tr.t("roster.belongs_to_the_variant", "v" to (data.rules[t]?.name ?: data.weapons[t]!!.name), "v2" to (Variants.byId(vi.removePrefix("VARIANT-ITEM:"))?.name)))
            }
        }
        for (d in entries.distinctBy { it.key }) {
            if (variant == null && foundGolem(d)) homunculus(data, d, ::err)
            for (g in d.gear.distinct()) { val t = data.rules[g]?.tags ?: continue
                if ("DISCOVERY" in t && camp == null) err(Tr.t("roster.campaign_only", "item" to data.rule(g).name))
                if ("DISCOVERY" in t && reqOf(t, "")?.let { reqOk(d, it) } == false) err(Tr.t("roster.cannot_take", "dName" to d.name, "v" to data.rule(g).name))
                if ("ARSENAL" in t && camp != null) err(Tr.t("roster.arsenal_only", "item" to data.rule(g).name)) }
        }
        for ((id, defs) in entries.filter { !foundGolem(it) }.groupBy { it.id }) {
            val entry = data.models.getValue(id)
            // Logistical Skills, Sultan's Favour (Rulebook pp.47, 49): not for ELITE models, Mercenaries or bases of 50mm and more
            val more = if (camp?.moreTroops == true && "ELITE" !in entry.keywords && "MERCENARY" !in entry.keywords && entry.baseMm < 50) 1 else 0
            val max = (variant?.max?.get(id) ?: entry.max)?.plus(more + (camp?.moreOf?.get(id) ?: 0))
            if (max != null && defs.size > max) err(Tr.t("roster.at_most_you_have", "v" to data.models.getValue(id).name, "max" to max, "size" to defs.size))
        }
        // Maximum Elites (Rulebook p.42): the Keyword counts after the variant's own rules, Mercenaries included
        val elites = entries.count { "ELITE" in it.keywords }
        val maxElites = camp?.maxElites ?: MAX_ELITES
        if (elites > maxElites) err(Tr.t("roster.at_most_elites", "max" to maxElites, "size" to elites))
        // a Mercenary entry with several loadouts is still 0-1 (Mamluk Faris, Mercenaries p.12)
        for (ids in MAMLUK) { val n = entries.count { it.id in ids }; if (n > 1) err(Tr.t("roster.mamluk_at_most_whatever_its", "n" to n, "model" to Names.modelNamed("Faris"))) }
        for (d in entries.distinctBy { it.key }.filter { isGuardian(it) }) {
            val base = data.models.getValue(d.id)
            for (id in (d.weapons + d.gear).distinct().filter { it !in base.fixed }) guardianBan(data, d, id)?.let { err("${d.name}: ${data.weapons[id]?.name ?: data.rules[id]?.name ?: id} - $it") }
            if (d.weapons.none { data.weapons[it]?.kind == tc.engine.data.WeaponKind.MELEE && it !in base.fixed }) err(Tr.t("roster.needs_a_melee_weapon", "dName" to d.name))
            // it buys only Melee Weapons (Mercenaries p.11): no ability options of other entries
            val given = (variant?.grants?.get("*").orEmpty() + variant?.grants?.get(d.id).orEmpty()).toSet()
            for (a in d.abilities.distinct().filter { it !in base.abilities && it !in given && !earned(data, it) }) err(Tr.t("roster.a_buys_only_melee_weapons", "dName" to d.name, "v" to (data.rules[a]?.name ?: a), "model" to Names.modelNamed("Scripture Guardian")))
        }
        // every other Mercenary: its Battlekit is INNATE and it cannot have any other (Mercenaries p.5; the Warlock of Greed too, Court p.21). Abilities are not Battlekit: variants grant them
        for (d in entries.distinctBy { it.key }.filter { fullyFixed(it) }) {
            val base = data.models.getValue(d.id); val own = base.weapons + base.gear; val has = d.weapons + d.gear
            val given = (variant?.grants?.get("*").orEmpty() + variant?.grants?.get(d.id).orEmpty()).toSet()
            fun name(id: String) = data.weapons[id]?.name ?: data.rules[id]?.name ?: id
            for (id in has.toMutableList().also { l -> own.forEach { l.remove(it) } }.distinct().filter { it !in given }) err(Tr.t("roster.cannot_have_any_other_battlekit_3", "dName" to d.name, "v" to name(id)))
            for (id in own.filter { it !in has }) err(Tr.t("roster.always_has", "dName" to d.name, "rule" to name(id)))
        }
        val court = entries.any { it.faction == "Court" }
        if (court) {
            if (camp == null && variant?.needsPraetor != false && entries.none { it.id == "praetor" || it.id == "sorcerer" }) err(Tr.t("roster.a_court_warband_must_include", "model" to Names.modelNamed("Sorcerer"), "model2" to Names.modelNamed("Praetor")))
            val wretched = entries.count { it.id.startsWith("wretched") }
            val demonic = entries.count { "DEMONIC" in it.keywords }
            if (variant?.wretchedLimit != false && wretched > 0 && wretched >= demonic) err(Tr.t("roster.must_be_outnumbered_by_demonic", "wretched" to wretched, "demonic" to demonic, "model" to Names.modelNamed("Wretched")))
            // power slots and eligibility
            for (d in entries) {
                val powers = d.abilities.filter { PowerClass.boughtGoetic(data, it) }
                val slots = powerSlots(data, variant, d)
                if (powers.size > slots) err(Tr.t("roster.goetic_powers_but_only_allowed", "dName" to d.name, "size" to powers.size, "slots" to slots))
                for (a in powers) {
                    val who = data.rule(a).tags.first { it.startsWith("WHO:") }.removePrefix("WHO:").split('+')
                    if (!("ELITE" in who && "ELITE" in d.keywords) && d.id.uppercase() !in who) err(Tr.t("roster.cannot_take", "dName" to d.name, "v" to data.rule(a).name))
                }
            }
            // only the first Goetic Warlock of Greed has the extra Goetic Power (Court p.21), as only it costs ducats
            for ((id, price) in variant?.modelPrice.orEmpty()) if (price.firstOnly && (variant?.extraSlots?.get(id) ?: 0) > 0) {
                val n = entries.count { d -> d.id == id && d.abilities.any { PowerClass.boughtGoetic(data, it) } }
                if (n > 1) err(Tr.t("roster.only_the_first_can_have", "model" to Names.modelNamed(data.models.getValue(id).name.substringBefore(" (")), "n" to n))
            }
            // Battlekit the entry may carry: "REQ:" restrictions (ELITE only, Hell Knights only, ...), which a variant can lift
            for (d in entries.distinctBy { it.key }) {
                if (fullyFixed(d) || isGuardian(d)) continue
                val base = data.models.getValue(d.id)
                for (id in (d.weapons + d.gear + d.abilities).distinct().filter { it !in base.weapons && it !in base.gear && it !in base.abilities }) {
                    val tags = data.rules[id]?.tags ?: data.weapons[id]?.tags ?: continue
                    val req = tags.firstOrNull { it.startsWith("REQ:") }?.removePrefix("REQ:")?.split('+') ?: continue
                    if (id in (variant?.reqLifted ?: emptySet())) continue
                    if (!reqOk(d, req)) err(Tr.t("roster.cannot_take", "dName" to d.name, "v" to (data.rules[id]?.name ?: data.weapons[id]!!.name)))
                }
            }
            // Battlekit each Court entry may never carry (Sorcerer, Hunter, Wretched, Yoke Fiend, Pit Locust, Hell Knight)
            for (d in entries.distinctBy { it.key }) {
                if (fullyFixed(d) || isGuardian(d)) continue
                val base = data.models.getValue(d.id)
                for (id in (d.weapons + d.gear).distinct().filter { it !in base.weapons && it !in base.gear }) {
                    val why = kitBan(data, d, id) ?: continue
                    err("${d.name}: ${data.rules[id]?.name ?: data.weapons[id]!!.name} - $why")
                }
                if (d.id == "hell-knight" && "infernal-iron-armour" !in d.gear) err(Tr.t("roster.always_has", "dName" to d.name, "rule" to Names.rule("Infernal Iron Armour")))
                if (d.id.startsWith("wretched") && d.weapons.none { data.weapons[it]?.tags?.contains("GRENADE") == false }) err(Tr.t("roster.must_have_at_least_weapon", "dName" to d.name))
                if (d.id.startsWith("yoke-fiend") && d.weapons.count { id -> data.weapons[id]?.let { w -> w.kind == tc.engine.data.WeaponKind.RANGED && "GRENADE" !in w.tags && "INNATE" !in w.tags } == true } > 1) err(Tr.t("roster.can_only_have_ranged_weapon", "dName" to d.name))
                // REQ-COURT:ids restricts an item only in a Court warband (the Shovel is open to New Antioch).
                for (id in (d.weapons + d.gear).distinct().filter { it !in base.weapons && it !in base.gear }) {
                    val only = (data.rules[id]?.tags ?: data.weapons[id]?.tags)?.firstOrNull { it.startsWith("REQ-COURT:") }?.removePrefix("REQ-COURT:")?.split('+') ?: continue
                    if (d.id !in only) err(Tr.t("roster.cannot_take", "dName" to d.name, "v" to (data.rules[id]?.name ?: data.weapons[id]!!.name)))
                }
            }
            // Envious Eyes: a few pieces of other armouries, for Hell Knights only
            val borrowed = entries.flatMap { d -> (d.weapons + d.gear).distinct().filter { isBorrowed(data, it) }.map { it to d } }
            for ((id, d) in borrowed) {
                val name = data.rules[id]?.name ?: data.weapons[id]!!.name
                if (variant == null || variant.borrowedKit == 0) err(Tr.t("roster.belongs_to_another_armoury", "dName" to d.name, "name" to name))
                else if (d.id != "hell-knight") err(Tr.t("roster.is_for_hell_knights_only", "dName" to d.name, "name" to name, "rule" to Names.rule("Envious Eyes")))
            }
            if (variant != null && variant.borrowedKit > 0 && borrowed.map { it.first }.distinct().size > variant.borrowedKit) err(Tr.t("roster.at_most_different_pieces_of", "variantName" to variant.name, "borrowedKit" to variant.borrowedKit, "rule" to Names.rule("Envious Eyes")))
        }
        // Battlekit and power limits
        val ruleCount = HashMap<String, Int>(); val weaponCount = HashMap<String, Int>()
        for (d in entries) {
            d.gear.distinct().forEach { ruleCount.merge(it, 1, Int::plus) }
            d.abilities.forEach { ruleCount.merge(it, 1, Int::plus) }
            d.weapons.forEach { weaponCount.merge(it, 1, Int::plus) }
        }
        // a Grand Cannon kept as a gun battery counts against the same Limit as the one a Brazen Bull carries (Sultanate p.21)
        for ((id, n) in r.armoury) if (n > 0) {
            if (armouryAllows(data, r.variant, id)) weaponCount.merge(id, n, Int::plus)
            else err(Tr.t("roster.armoury_not_allowed", "item" to (data.weapons[id]?.name ?: data.rules[id]?.name ?: id)))
        }
        for ((id, n) in camp?.spare.orEmpty()) (if (id in data.weapons) weaponCount else ruleCount).merge(id, n, Int::plus)
        for ((id, n) in ruleCount.toMap()) {
            // Machine Armour's limit does not count Mechanized Heavy Infantry.
            if (id == "machine-armour") ruleCount[id] = entries.count { id in it.gear && it.id != "mech-infantry" } + (camp?.spare?.get(id) ?: 0)
        }
        for ((id, n) in ruleCount) {
            val rule = data.rules[id] ?: continue
            val lim = Loadout.limitOf(data, entries.first().faction, id, campaign = camp != null)
            val eff = (v0?.kitLimit?.get(id) ?: if (id == "alchemist-armour" && r.variant == "wisdom") 2 else lim)?.plus(camp?.limitRaises?.get(id) ?: 0)
            if (eff != null && n > eff) err(Tr.t("roster.limit_per_warband_you_have", "ruleName" to rule.name, "eff" to eff, "n" to n))
        }
        val faction = entries.first().faction
        for ((id, n) in weaponCount) {
            val w = data.weapons[id] ?: continue
            val lim = Loadout.limitOf(data, faction, id, v0, camp != null)?.plus(camp?.limitRaises?.get(id) ?: 0)
            if (lim != null && n > lim) err(Tr.t("roster.limit_per_warband_you_have_2", "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "lim" to lim, "n" to n))
        }
        // Sworn Brethren (Mamluk Faris, Mercenaries p.12): a FIRETEAM of the Faris and 1 other ELITE model, on top of the warband's own Fireteams
        val sworn = entries.filter { "sworn-brethren" in it.abilities }
        if (sworn.isNotEmpty()) {
            val faris = sworn.filter { isFaris(it) }
            if (faris.size != 1) err(Tr.t("roster.the_fireteam_must_hold_exactly", "rule" to Names.rule("Sworn Brethren"), "model2" to Names.modelNamed("Faris")))
            for (d in (sworn - faris.toSet()).distinctBy { it.key }) if ("ELITE" !in d.keywords) err(Tr.t("roster.is_not_elite", "dName" to d.name, "rule" to Names.rule("Sworn Brethren")))
            if (sworn.size > 2) err(Tr.t("roster.the_fireteam_is_the_mamluk", "size" to sworn.size, "rule" to Names.rule("Sworn Brethren"), "model2" to Names.modelNamed("Faris")))
            else if (sworn.size == 1) warn(Tr.t("roster.pick_the_elite_model_that", "rule" to Names.rule("Sworn Brethren"), "model2" to Names.modelNamed("Faris")))
        }
        if (faction == "Sultanate") {
            // Killing Squad (Fida'i of Alamut p.17): 1 Fireteam of any 2 models. Enslaved Mind (House of Wisdom p.23): the Homunculus and 1 other model.
            val squad = entries.count { "fireteam-a" in it.abilities }
            if (squad > 0 && r.variant != "fidai") err(Tr.t("roster.fireteams_only_the_fida_i"))
            else if (squad > 2) err(Tr.t("roster.killing_squad_the_fireteam_has", "squad" to squad))
            else if (squad == 1) warn(Tr.t("roster.killing_squad_the_fireteam_has_2"))
            if (entries.any { "fireteam-b" in it.abilities || "fireteam-c" in it.abilities }) err(Tr.t("roster.killing_squad_the_warband_can"))
            val minds = entries.count { "formula-enslaved-mind" in it.gear || "formula-enslaved-mind" in it.abilities }
            val bound = entries.count { "enslaved-partner" in it.abilities }
            if (minds > 1) err(Tr.t("roster.only_can_have_it_you", "minds" to minds, "model" to Names.modelNamed("Takwin Homunculus"), "rule2" to Names.rule("Enslaved Mind")))
            if (bound > 0 && minds == 0) err(Tr.t("roster.no_has_the_formula", "model" to Names.modelNamed("Takwin Homunculus"), "rule2" to Names.rule("Enslaved Mind")))
            else if (bound > 1) err(Tr.t("roster.the_homunculus_forms_a_fireteam", "bound" to bound, "rule" to Names.rule("Enslaved Mind")))
            else if (minds == 1 && bound == 0) warn(Tr.t("roster.pick_the_model_that_forms", "rule" to Names.rule("Enslaved Mind")))
            if (entries.any { "enslaved-partner" in it.abilities && ("formula-enslaved-mind" in it.gear || "fireteam-a" in it.abilities) }) err(Tr.t("roster.a_model_cannot_be_in", "rule" to Names.rule("Enslaved Mind")))
        }
        if (faction == "New Antioch") antioch(data, entries, r.budget, v0, camp, ::err, ::warn)
        if (faction != "New Antioch") for (d in entries.distinctBy { it.key }) {
            val given = v0?.grants?.values?.flatten()?.toSet() ?: emptySet()
            val kitTokens = d.key.split('+').drop(1).filter { it !in given && (it.removePrefix("~") in data.weapons || it.startsWith("~")) }
            if (faction == "Sultanate") sultanate(data, d, variant, camp, ::err)
            else if (faction == "Trench Pilgrims" || faction == "Procession" || faction == "Heretic Legions" || faction == "Heretic Naval Raiders" || faction == "Black Grail") pilgrims(data, d, variant, camp, ::err)
            // Court's armoury is checked just below ([listed]) and in [kitBan]; this stays as a safety net for a faction added without an armoury check (BUILDER-17)
            else if (faction != "Court" && kitTokens.any { !it.startsWith("~") }) warn(Tr.t("roster.kit_changed_from_the_standard", "dName" to d.name, "faction" to faction))
        }
        if (camp != null && camp.eliteKit > 0) entries.count { borrowed(data, it, factionTag(it.faction)).isNotEmpty() }.let { n -> if (n > camp.eliteKit) err(Tr.t("roster.elite_kit", "n" to n, "max" to camp.eliteKit, "rule" to Names.rule("What's Mine Is Yours"))) }
        if (faction == "New Antioch" || faction == "Court") for (d in entries.distinctBy { it.key }) {
            if (fullyFixed(d) || isGuardian(d)) continue
            for (id in (d.weapons + d.gear + d.abilities).distinct()) if (!listed(data, v0, d, id))
                err(Tr.t("roster.is_not_in_the_armoury", "dName" to d.name, "v" to (data.rules[id]?.name ?: data.weapons[id]?.name ?: id), "v2" to (if (faction == "Court") Tr.t("roster.court_s") else Tr.t("roster.new_antioch"))))
        }
        for (d in entries.distinctBy { it.key }) Loadout.problems(data, d).forEach { err(it) }
        // RULES-1: a piece borrowed from another armoury ("id@SRC") must be one this model may take from that armoury; a borrowed piece saved before
        // sources existed is priced as before, with a note when the armouries it may come from sell it at another price
        for (d in entries.distinctBy { it.key }) {
            for ((id, src) in d.kitSource) {
                val nm = data.weapons[id]?.name ?: data.rules[id]?.name ?: id
                if (src !in borrowSources(data, v0, d, id) && !(src == "NA" && id in camp?.allowed.orEmpty())) err(Tr.t("roster.cannot_be_taken_from_the", "dName" to d.name, "nm" to nm, "v" to (GameData.ARMOURY_NAME[src] ?: src)))
            }
            val base = data.models.getValue(d.id)
            for (id in (d.weapons + d.gear).distinct().filter { it !in d.kitSource && it !in base.weapons && it !in base.gear }) {
                val srcs = borrowSources(data, v0, d, id, camp != null)
                if (srcs.isNotEmpty() && srcs.any { s -> data.itemCost(d.faction, id, s) != data.itemCost(d.faction, id) || data.itemGlory(d.faction, id, s) != data.itemGlory(d.faction, id) })
                    warn(Tr.t("roster.has_no_source_armoury_take", "dName" to d.name, "v" to (data.weapons[id]?.name ?: data.rules[id]?.name ?: id), "v2" to (srcs.joinToString(" " + Tr.t("roster.or") + " ") { GameData.ARMOURY_NAME[it] ?: it })))
            }
        }
        // RULES-5: a Bayonet needs a Ranged Weapon with a Bayonet Lug (Rulebook pp.36, 43), for every faction and borrowed kit alike;
        // the Procession's Flamethrowers have one there only (`BAYONET LUG-PROCESSION`, Procession p.12). A Mercenary's printed kit is not bought.
        for (d in entries.distinctBy { it.key }) if (!fullyFixed(d) && "bayonet" in d.weapons) {
            val tag = factionTag(d.faction)
            if (d.weapons.none { w -> data.weapons[w]?.tags?.let { "BAYONET LUG" in it || "BAYONET LUG-$tag" in it } == true }) err(Tr.t("roster.a_needs_a_weapon_with", "dName" to d.name, "weapon" to Names.weaponNamed("Bayonet")))
        }
        // NEEDS-ANY:a+b: the model must already have one of these (Ducal Winged Armour needs a Battlefield Title or Knighthood).
        for (d in entries.distinctBy { it.key }) for (k in (d.gear + d.weapons).distinct()) {
            val need = (data.rules[k]?.tags ?: data.weapons[k]?.tags)?.firstOrNull { it.startsWith("NEEDS-ANY:") }?.removePrefix("NEEDS-ANY:")?.split('+') ?: continue
            if (need.none { it in d.gear }) err(Tr.t("roster.needs", "dName" to d.name, "v" to (data.rules[k]?.name ?: data.weapons[k]!!.name), "v2" to (need.joinToString(" " + Tr.t("roster.or") + " ") { data.rules[it]?.name ?: it })))
        }
        // Trench Companion (Rulebook p.74): one special ability; a Hellbeast has GAS in a Black Grail or Knights of Avarice Warband and FIRE in the other Fallen ones
        for (d in entries.distinctBy { it.key }) {
            val special = d.gear.filter { it.startsWith("companion-") && it != "companion-fireteam" }
            if (special.size > 1) err(Tr.t("roster.companion_one_ability", "dName" to d.name, "rule" to Names.rule("Trench Companion")))
            val gas = d.faction == "Black Grail" || v0?.id == "avarice"
            if ("companion-hellbeast-gas" in special && !gas) err(Tr.t("roster.companion_hellbeast_fire", "dName" to d.name, "rule" to Names.rule("Hellbeast (GAS)"), "f1" to Names.faction("Black Grail"), "f2" to Names.variantNamed("Knights of Avarice")))
            if ("companion-hellbeast" in special && gas) err(Tr.t("roster.companion_hellbeast_gas", "dName" to d.name, "rule" to Names.rule("Hellbeast (GAS)")))
            if ("companion-fireteam" in d.gear && ("formula-enslaved-mind" in d.gear || d.abilities.any { a -> data.rules[a]?.tags?.any { it.startsWith("FIRETEAM:") } == true }))
                err(Tr.t("roster.a_model_cannot_be_in", "rule" to Names.rule("Companion Fireteam")))
        }
        if (entries.none { data.isLeader(it) }) warn(Tr.t("roster.no_leader_the_warband_gets") +
            (if (!leaderEntryAvailable(data, faction, v0) && troopFlagSold(data, faction, v0)) " " + Tr.t("roster.a_glory_gives_one", "rule" to Names.rule("Troop Flag")) else ""))
        val distinct = entries.distinctBy { it.key }
        // Everything in the warband that the simulator does not apply, one line per source.
        for (d in distinct) if (d.unmodeled.isNotEmpty()) warn(Tr.t("roster.not_simulated", "dName" to d.name, "v" to (d.unmodeled.joinToString("; "))))
        for (d in distinct) for (a in d.abilities) {
            val rule = data.rules[a] ?: continue
            // a warband variant's own rules are listed once, in its "not simulated" notes
            if ("UNMODELED" in rule.tags && "SPECIAL-RULE" !in rule.tags && "ABILITY-OF-VARIANT" !in rule.tags) warn(Tr.t("roster.is_not_simulated", "dName" to d.name, "ruleName" to rule.name))
        }
        for (d in distinct) for (wid in d.weapons) { val w = data.weapons[wid] ?: continue; if ("UNMODELED" in w.tags) warn(Tr.t("roster.is_not_fully_simulated", "dName" to d.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name))) }
        for (d in distinct) for (g in d.gear) {
            val rule = data.rules[g] ?: continue
            if ("CAMPAIGN-ONLY" in rule.tags && camp == null) warn(Tr.t("roster.campaign_no_effect", "dName" to d.name, "ruleName" to rule.name))
            if ("UNMODELED" in rule.tags) warn(Tr.t("roster.is_not_simulated", "dName" to d.name, "ruleName" to rule.name))
        }
        return out
    }

    /** Does this Sultanate entry meet a "REQ-SULTANATE:" list (entry ids, or the ELITE Keyword)? */
    fun sultanateReqOk(d: tc.engine.data.ModelDef, only: List<String>) = only.any { r -> if (r == "ELITE") "ELITE" in d.keywords else d.id == r }

    /**
     * The Iron Sultanate Armoury Tables and the entries' Battlekit lines (compendium pp.7-17): a piece of kit that is not part of the entry's standard
     * kit must be in the Sultanate Armoury (or be a piece of the warband variant), meet its "ELITE only / Brazen Bull only" restriction, and the entries
     * that may carry only some kit (Lion of Jabir: Armour and Wind Amulet; Brazen Bull: HEAVY Weapons, a Marid Shovel; Takwin Homunculus) are held to it.
     */
    private fun sultanate(data: GameData, d: tc.engine.data.ModelDef, variant: Variant?, camp: CampaignRules?, err: (String) -> Unit) {
        if (fullyFixed(d) || isGuardian(d)) return
        val base = data.models.getValue(d.id)
        fun name(id: String) = data.weapons[id]?.name ?: data.rules[id]?.name ?: id
        // what the variant grants this entry (Sappers Corps is the Sultanate Sappers' own, not every model's)
        val given = (variant?.grants?.get("*").orEmpty() + variant?.grants?.get(d.id).orEmpty()).toSet()
        for (id in (d.weapons + d.gear + d.abilities).distinct().filter { it !in base.weapons && it !in base.gear && it !in base.abilities && it !in given }) {
            if (id in camp?.allowed.orEmpty()) continue   // Imported Wares (Rulebook p.49)
            val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: continue
            // (the entry's own INNATE kit is not checked: it is in `base`; another entry's INNATE kit, such as a Sorcerer's power, is checked like any other)
            if ("SPECIAL-RULE" in tags || "ABILITY-OF-VARIANT" in tags) continue
            if (PowerClass.of(tags) in setOf(PowerClass.FORMULA, PowerClass.SECRET, PowerClass.ART) || tags.any { it.startsWith("FIRETEAM:") }) continue
            // A piece of the warband variant (Grand Cannon) is outside the Armoury but keeps its own restriction. An ability a model's entry lets it buy
            // (OPTION:SULTANATE: Royal Lion, Janissary Veteran, Light Skirmishers) is not in the Armoury either, and keeps its REQ restriction.
            if ("ARMOURY:SULTANATE" !in tags && "OPTION:SULTANATE" !in tags && tags.none { it.startsWith("VARIANT-ITEM:") }) {
                // Weapon Collections (House of Wisdom, Sultanate p.23): a piece of the New Antioch or Trench Pilgrims Armoury, with that armoury's stipulations
                val from = variant?.collections?.filter { "ARMOURY:$it" in tags && (d.kitSource[id] ?: it) == it }.orEmpty()
                if (from.isEmpty()) { err(Tr.t("roster.is_not_in_the_sultanate", "dName" to d.name, "id" to name(id))); continue }
                if (from.none { f -> reqOf(tags, f)?.let { reqOk(d, it) } != false }) err(Tr.t("roster.cannot_take_2", "dName" to d.name, "id" to name(id)))
                continue
            }
            val only = tags.firstOrNull { it.startsWith("REQ-SULTANATE:") }?.removePrefix("REQ-SULTANATE:")?.split('+')
            val req = tags.firstOrNull { it.startsWith("REQ:") }?.removePrefix("REQ:")?.split('+')
            val gargantuan = d.id == "takwin-homunculus" && "formula-gargantuan-size" in d.gear && req != null && "brazen-bull" in req
            if (only != null) { if (!sultanateReqOk(d, only)) err(Tr.t("roster.cannot_take_2", "dName" to d.name, "id" to name(id))) }
            else if (req != null && !gargantuan && id !in (variant?.reqLifted ?: emptySet()) && !reqOk(d, req)) err(Tr.t("roster.cannot_take_2", "dName" to d.name, "id" to name(id)))
        }
        when (d.id) {
            "lion-of-jabir" -> for (id in (d.weapons + d.gear).distinct().filter { it !in base.weapons && it !in base.gear }) {
                val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: continue
                if ("INNATE" in tags || "REQ:lion-of-jabir" in tags || "ARMOUR" in tags || "WIND AMULET" in tags) continue
                err(Tr.t("roster.can_only_have_armour_and", "dName" to d.name, "id" to name(id), "rule" to Names.rule("Wind Amulet")))
            }
            "brazen-bull" -> {
                for (id in d.weapons.distinct()) {
                    val w = data.weapons[id] ?: continue
                    if ("INNATE" !in w.tags && "HEAVY" !in w.tags && (w.hands > 0 || "GRENADE" in w.tags || w.id == "bayonet")) err(Tr.t("roster.is_not_a_heavy_weapon", "dName" to d.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
                }
                for (id in d.weapons.distinct()) if (id == "shovel-kit") err(Tr.t("roster.can_only_have_a_not", "dName" to d.name, "weapon" to Names.weaponNamed("Marid Shovel"), "weapon2" to Names.weaponNamed("Shovel")))
            }
        }
    }

    /**
     * The Trench Pilgrims Armoury Tables and the entries' Battlekit sentences (compendium pp.6-13): a piece of kit that is not part of the entry's standard
     * kit must be in the Trench Pilgrims Armoury (`ARMOURY:TP`), be an option its entry prints (`OPTION:TP`: Zealot Strength, the Martyr Penitent profile,
     * the Martyrdom Device and Minenhelm) or a piece of the warband variant, and meet its `REQ-TP:` restriction. The Stigmatic Nun's Ranged Weapons and
     * Grenades, the Ecclesiastic Prisoner's and the Anchorite Shrine's Battlekit are held to their entries. The Procession of the Sacred Affliction (its own
     * compendium pp.11-38) is checked the same way with its own tags (`ARMOURY:PROCESSION`, `OPTION:PROCESSION`, `REQ-PROCESSION:`) and entries.
     */
    private fun pilgrims(data: GameData, d: tc.engine.data.ModelDef, variant: Variant?, camp: CampaignRules?, err: (String) -> Unit) {
        if (fullyFixed(d) || isGuardian(d)) return
        val base = data.models.getValue(d.id)
        fun name(id: String) = data.weapons[id]?.name ?: data.rules[id]?.name ?: id
        val tag = factionTag(d.faction)
        val fname = when (tag) { "TP" -> "Trench Pilgrims"; "HL" -> "Heretic Legions"; "NAVAL" -> "Heretic Naval Raiders"; "GRAIL" -> "Cult of the Black Grail"; else -> "Procession of the Sacred Affliction" }
        // the Procession's entries that print the Trench Pilgrims' Battlekit sentences
        val role = d.id.removePrefix("procession-").let { if (it == "lazarist-communicant") "communicant" else it }
        val given = (variant?.grants?.get("*").orEmpty() + variant?.grants?.get(d.id).orEmpty()).toSet()
        val bought = (d.weapons + d.gear + d.abilities).distinct().filter { it !in base.weapons && it !in base.gear && it !in base.abilities && it !in given }
        for (id in bought) {
            val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: continue
            if ("SPECIAL-RULE" in tags || "ABILITY-OF-VARIANT" in tags) continue
            // Tormentor Chains are a Campaign Glory Item of the Naval Raiders (p.13)
            if (tag == "NAVAL" && id == "tormentor-chain" && camp == null) { err(Tr.t("roster.is_not_in_the_armoury_2", "dName" to d.name, "id" to name(id), "fname" to fname)); continue }
            if (!inArmoury(tags, tag, camp != null && id !in d.kitSource) && "OPTION:$tag" !in tags && tags.none { it.startsWith("VARIANT-ITEM:") } && id !in (variant?.extraKit ?: emptySet())) {
                // Corrupt Merchants (Knights of Avarice, Heretic Legions p.15): a piece of the New Antioch or Iron Sultanate Armoury, with its stipulations;
                // Knight of the Rotten Cross (Black Grail p.11): a Ranged or Melee Weapon from the New Antioch or Heretic Legions Armoury
                val cross = if (tag == "GRAIL" && "knight-rotten-cross" in d.abilities && id in data.weapons && "GRENADE" !in tags) listOf("NA", "HL") else emptyList()
                val from = (variant?.collections.orEmpty() + cross).filter { "ARMOURY:$it" in tags && (d.kitSource[id] ?: it) == it }
                if (from.isEmpty()) { err(Tr.t("roster.is_not_in_the_armoury_2", "dName" to d.name, "id" to name(id), "fname" to fname)); continue }
                if (from.none { f -> reqOf(tags, f)?.let { reqOk(d, it) } != false }) err(Tr.t("roster.cannot_take_2", "dName" to d.name, "id" to name(id)))
                continue
            }
            val req = reqOf(tags, tag)
            if (camp != null && camp.eliteKit > 0 && borrowed(data, d, tag).let { it.size == 1 && id in it }) continue
            if (req != null && id !in (variant?.reqLifted ?: emptySet()) && !reqOk(d, req)) err(Tr.t("roster.cannot_take_2", "dName" to d.name, "id" to name(id)))
        }
        when (role) {
            // "It cannot have any other Battlekit" (p.13)
            // ... except a Sacrificial Lamb in a Cavalcade of the Tenth Plague warband (Only the Righteous, p.14)
            // ... and the Anchorite Ranged Weapons (one, in place of the Catherine Wheel) and up to 2 pieces of Anchorite Battlekit in a War Pilgrimage of Saint Methodius (pp.15-16)
            "anchorite-shrine" -> {
                fun anchorite(id: String, tag: String) = variant?.id == "methodius" && tag in (data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList())
                bought.filter { data.rules[it]?.tags?.contains("POWER") != true && !(it == "sacrificial-lamb" && variant?.id == "cavalcade") && !anchorite(it, "ANCHORITE-RANGED") && !anchorite(it, "ANCHORITE-KIT") }
                    .forEach { err(Tr.t("roster.cannot_have_any_other_battlekit", "dName" to d.name, "it" to name(it))) }
                if (d.weapons.count { anchorite(it, "ANCHORITE-RANGED") } > 1) err(Tr.t("roster.only_one_anchorite_ranged_weapon", "dName" to d.name, "weapon" to Names.weaponNamed("Catherine Wheel")))
                if (d.gear.distinct().count { anchorite(it, "ANCHORITE-KIT") } > 2) err(Tr.t("roster.up_to_pieces_of_anchorite", "dName" to d.name))
            }
            // "They cannot have any other Battlekit" (p.12)
            // ... and in a Procession of the Blessed Flock also Muskets, Blunderbusses, Warcrosses, Flails/Scourges, Ragged Vestments and Trench Shields (Flagellant Flock, p.44)
            "ecclesiastic-prisoner" -> bought.filter { it != "martyrdom-device" && it != "minenhelm" && data.rules[it]?.tags?.contains("POWER") != true &&
                    !(variant?.id == "flock" && it in setOf("musket", "blunderbuss", "warcross", "flail-scourge", "ragged-vestments", "trench-shield")) }
                .forEach { err(Tr.t("roster.can_only_have_a_and", "dName" to d.name, "it" to name(it), "rule" to Names.rule("Martyrdom Device"), "rule2" to Names.rule("Minenhelm"))) }
            // "The only Ranged Weapons they can have are Automatic Pistols and Pistols, and the only Grenades they can have are Warcrosses" (p.11)
            "stigmatic-nun" -> for (id in d.weapons.distinct()) {
                val w = data.weapons[id] ?: continue
                if (w.kind != tc.engine.data.WeaponKind.RANGED || "INNATE" in w.tags) continue
                if ("GRENADE" in w.tags) { if (id != "warcross") err(Tr.t("roster.the_only_grenades_a_can", "dName" to d.name, "model" to Names.modelNamed("Stigmatic Nun"))) }
                else if (id != "pistol" && id != "automatic-pistol") err(Tr.t("roster.the_only_ranged_weapons_a", "dName" to d.name, "model" to Names.modelNamed("Stigmatic Nun")))
            }
            "communicant" -> if (tag == "TP" && "communicant-cross" !in d.gear) err(Tr.t("roster.always_has_a", "dName" to d.name, "rule" to Names.rule("Communicant Cross")))
        }
        // Chaste Order (Saint Methodius, p.15): every Stigmatic Nun must have Standard Armour
        if (d.id == "stigmatic-nun" && variant?.id == "methodius") {
            if ("standard-armour" !in d.gear) err(Tr.t("roster.must_have_chaste_order", "dName" to d.name, "rule" to Names.rule("Standard Armour")))
            d.gear.distinct().filter { it != "standard-armour" && "ARMOUR" in (data.rules[it]?.tags ?: emptyList()) }.forEach { err(Tr.t("roster.the_only_armour_a_can", "dName" to d.name, "rule" to Names.rule("Standard Armour"), "model2" to Names.modelNamed("Stigmatic Nun"))) }
        }
        if (tag == "PROCESSION") {
            // the Lazarist Communicant's Cross or Helm counts as an Iron Capirote and a Gas Mask; it cannot have Martyrdom Pills (p.24)
            if (d.id == "lazarist-communicant") {
                if ("iron-capirote" !in d.gear || "gas-mask" !in d.gear) err(Tr.t("roster.always_has_its_or_helm", "dName" to d.name, "rule" to Names.rule("Communicant Cross"), "rule2" to Names.rule("Iron Capirote"), "rule3" to Names.rule("Gas Mask")))
                if ("martyrdom-pills" in d.gear) err(Tr.t("roster.cannot_have", "dName" to d.name, "rule" to Names.rule("Martyrdom Pills")))
            }
            // Knightly Order (Knights of Saint Lazarus, p.41): a Leper-Knight must wear a suit of Armour
            if (d.id == "leper-knight" && d.gear.none { "ARMOUR" in (data.rules[it]?.tags ?: emptyList()) }) err(Tr.t("roster.must_wear_a_suit_of", "dName" to d.name))
            // Wrath of God (p.11): no Ranged Weapons or Armour (a Shield is allowed). Grenades are their own Armoury table, not Ranged Weapons: the sample
            // list Purge it with Fire (p.51) gives a Wrath of God Leper-Pilgrim a Molotov Cocktail
            if ("wrath-of-god" in d.abilities) {
                if (d.weapons.any { data.weapons[it]?.let { w -> isRangedWeaponForKit(w) && "GRENADE" !in w.tags } == true }) err(Tr.t("roster.a_model_with_cannot_have", "dName" to d.name, "rule" to Names.rule("Wrath of God")))
                if (d.gear.any { "ARMOUR" in (data.rules[it]?.tags ?: emptyList()) }) err(Tr.t("roster.a_model_with_cannot_have_2", "dName" to d.name, "rule" to Names.rule("Wrath of God")))
            }
        }
        if (tag == "GRAIL") grail(data, d, bought, camp != null, ::name, err)
        if (tag == "HL" || tag == "NAVAL") legions(data, d, bought, ::name, err)
        // Martyrdom Pills: not on a base larger than 32mm (Rulebook p.40), and no effect on a Martyr Penitent (p.11)
        if ("martyrdom-pills" in d.gear && d.baseMm > 32) err(Tr.t("roster.can_only_be_used_by", "dName" to d.name, "rule" to Names.rule("Martyrdom Pills")))
        if ("martyrdom-pills" in d.gear && "martyr-penitent" in d.abilities) err(Tr.t("roster.have_no_effect_on_a", "dName" to d.name, "rule" to Names.rule("Martyrdom Pills"), "rule2" to Names.rule("Martyr Penitent")))
    }

    /** The Cult of the Black Grail entries' Battlekit sentences (compendium pp.10-16). `bought`: kit beyond the entry's own. */
    private fun grail(data: GameData, d: tc.engine.data.ModelDef, bought: List<String>, campaign: Boolean, name: (String) -> String, err: (String) -> Unit) {
        fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
        val kit = bought.filter { it in d.weapons || it in d.gear }
        when (d.id) {
            "plague-knight", "executor" -> {
                // "When recruited, it must have a suit of Armour"; one Plague Knight Rank; Rotten Cross: 1 Weapon from the other armouries (p.11)
                if (d.gear.none { "ARMOUR" in tags(it) }) err(Tr.t("roster.must_have_a_suit_of", "dName" to d.name))
                if (d.abilities.count { PowerClass.has(tags(it), PowerClass.PLAGUE_RANK) } > 1) err(Tr.t("roster.can_have_only_one_rank", "dName" to d.name, "model" to Names.modelNamed("Plague Knight")))
                if (kit.count { !inArmoury(tags(it), "GRAIL", campaign && it !in d.kitSource) } > 1) err(Tr.t("roster.allows_only_weapon_from_another", "dName" to d.name, "rule" to Names.rule("Knight of the Rotten Cross")))
            }
            // The Bereaved (Dirge of the Lost Hegemon, p.17): Ranged Weapons, Grenades, a Trench Shield, Standard Armour, a Musical Instrument or a Troop Flag
            "bereaved" -> {
                for (id in kit) if (data.weapons[id]?.let { isRangedWeaponForKit(it) } != true && id !in setOf("trench-shield", "standard-armour", "musical-instrument", "troop-flag"))
                    err(Tr.t("roster.only_ranged_weapons_grenades_a", "dName" to d.name, "id" to name(id), "rule" to Names.rule("Musical Instrument"), "rule2" to Names.rule("Standard Armour"), "rule3" to Names.rule("Trench Shield"), "rule4" to Names.rule("Troop Flag")))
                for (s in d.abilities) if (PowerClass.has(tags(s), PowerClass.GRAIL_STRAIN) && s != "hellfly-host") err(Tr.t("roster.the_only_grail_strain_a", "dName" to d.name, "model" to Names.modelNamed("Bereaved")))
            }
            "grail-thrall", "grail-hound", "amalgam" -> for (id in kit) err(Tr.t("roster.cannot_have_any_battlekit", "dName" to d.name, "id" to name(id)))
            "herald-of-beelzebub" -> for (id in kit) if (id != "compound-eyes-helmet" && data.weapons[id]?.let { isRangedWeaponForKit(it) && "GRENADE" !in it.tags } != true)
                err(Tr.t("roster.only_ranged_weapons_and_a", "dName" to d.name, "id" to name(id), "rule" to Names.rule("Compound Eyes Helmet")))
        }
        if (d.id != "grail-thrall" && d.id != "bereaved" && d.abilities.any { PowerClass.has(tags(it), PowerClass.GRAIL_STRAIN) }) err(Tr.t("roster.only_grail_thralls_can_have", "dName" to d.name))
    }

    /** The Heretic Legions entries' Battlekit sentences (compendium pp.8-13). `bought`: kit beyond the entry's own. */
    private fun legions(data: GameData, d: tc.engine.data.ModelDef, bought: List<String>, name: (String) -> String, err: (String) -> Unit) {
        fun ranged(id: String) = data.weapons[id]?.let { isRangedWeaponForKit(it) && "GRENADE" !in it.tags } == true
        fun grenade(id: String) = data.weapons[id]?.let { "GRENADE" in it.tags } == true
        when (d.id) {
            // "The only Ranged Weapons they can have are Silenced Pistols and Tormentor Chains, and the only Grenades they can have are Gas Grenades" (p.9)
            // (the Abyssal Commando prints the same sentence, Naval Raiders p.22)
            "death-commando", "abyssal-commando" -> for (id in d.weapons.distinct()) {
                if (ranged(id) && id != "silenced-pistol" && id != "tormentor-chain") err(Tr.t("roster.the_only_ranged_weapons_a_2", "dName" to d.name, "dName" to d.name))
                if (grenade(id) && id != "gas-grenade") err(Tr.t("roster.the_only_grenades_a_can_2", "dName" to d.name, "dName" to d.name))
            }
            // "any Battlekit ... that costs up to 10 ducats. A Wretched must have at least 1 Weapon" (p.11)
            "legion-wretched", "naval-wretched" -> {
                for (id in bought) if (data.itemCost(d.faction, id) > 10 || data.itemGlory(d.faction, id) > 0) err(Tr.t("roster.only_battlekit_that_costs_up", "dName" to d.name, "id" to name(id)))
                if (d.weapons.none { data.weapons[it]?.tags?.contains("ABILITY-ATTACK") != true }) err(Tr.t("roster.must_have_at_least_weapon", "dName" to d.name))
            }
            // "... apart from Armour" (p.11)
            "anointed-heavy-infantry", "anointed-heretic-raider" -> for (id in bought) if ("ARMOUR" in (data.rules[id]?.tags ?: emptyList())) err(Tr.t("roster.cannot_have_other_armour", "dName" to d.name, "id" to name(id)))
            // "... except for Ranged Weapons or Grenades" (p.12)
            "artillery-witch", "sea-hag" -> for (id in bought) if (ranged(id) || grenade(id)) err(Tr.t("roster.cannot_have_ranged_weapons_or", "dName" to d.name, "id" to name(id)))
            // "It cannot have any other Battlekit" (p.13)
            "war-wolf" -> for (id in bought) err(Tr.t("roster.cannot_have_any_other_battlekit_2", "dName" to d.name, "id" to name(id)))
            "heretic-raider" -> if ("naval-legionnaire-ranged" in d.abilities && "naval-legionnaire-melee" in d.abilities) err(Tr.t("roster.a_legionnaire_raises_either_its", "dName" to d.name))
            "heretic-trooper" -> if ("legionnaire-ranged" in d.abilities && "legionnaire-melee" in d.abilities) err(Tr.t("roster.a_legionnaire_raises_either_its", "dName" to d.name))
        }
    }

    /** The Golem a campaign finds (Rulebook p.61, [GameData.GOLEM]); the Scripture Guardian, a Mercenary, is a GOLEM of its own. */
    private fun foundGolem(d: tc.engine.data.ModelDef) = d.id == "takwin-homunculus" && "GOLEM" in d.keywords

    /** A discovery's leave to have a piece of another warband: a Golem's Alchemical Formulas, a Fire Shield (campaign, Rulebook pp.61-62). */
    private fun foundOk(data: GameData, d: tc.engine.data.ModelDef, id: String, camp: CampaignRules?): Boolean =
        id in camp?.allowed.orEmpty() || (foundGolem(d) && PowerClass.has(data.rules[id]?.tags, PowerClass.FORMULA))

    /** What a Takwin Homunculus may carry (House of Wisdom, Sultanate pp.23-24). */
    private fun homunculus(data: GameData, d: tc.engine.data.ModelDef, err: (String) -> Unit) {
        val kit = d.gear + d.weapons + d.abilities
        // A Takwin Homunculus has no Battlekit, only Alchemical Formulas: Human Hands give it Weapons (and a Trench Shield or Fire Shield) from the Iron Sultanate
        // Armoury, the Seal of Solomon its Equipment, Gargantuan Size one Weapon of a Brazen Bull.
        val hands = "formula-human-hands" in kit; val seal = "formula-seal-of-solomon" in kit
        for (g in d.gear.distinct()) {
            val gt = data.rules[g]?.tags ?: emptyList()
            if (PowerClass.has(gt, PowerClass.FORMULA)) continue
            if ("SHIELD" in gt && hands && g in setOf("trench-shield", "fire-shield")) continue
            if ("EQUIPMENT" in gt && "ARMOUR" !in gt && "SHIELD" !in gt && seal) continue
            err(Tr.t("roster.only_alchemical_formulas_and_what", "dName" to d.name, "v" to (data.rules[g]?.name ?: g), "rule" to Names.rule("Seal of Solomon"), "rule2" to Names.rule("Trench Shield"), "rule3" to Names.rule("Human Hands"), "rule4" to Names.rule("Fire Shield")))
        }
        // a Rocket-Propelled Grenade is Special Battlekit, "a piece of Equipment" (Rulebook p.73): the Seal of Solomon, not Human Hands
        val special = d.weapons.distinct().mapNotNull { data.weapons[it] }.filter { "SPECIAL" in it.tags && "INNATE" !in it.tags }
        if (special.isNotEmpty() && !seal) err(Tr.t("roster.equipment_needs_the_alchemical_formula", "dName" to d.name, "v" to special.first().name, "rule" to Names.rule("Seal of Solomon")))
        val weapons = d.weapons.distinct().mapNotNull { data.weapons[it] }.filter { "INNATE" !in it.tags && "ABILITY-ATTACK" !in it.tags && "SPECIAL" !in it.tags && (it.hands > 0 || "GRENADE" in it.tags || it.id == "bayonet") }
        if (weapons.isNotEmpty() && !hands) err(Tr.t("roster.weapons_need_the_alchemical_formula", "dName" to d.name, "rule" to Names.rule("Human Hands")))
        val bullOnly = weapons.filter { w -> w.tags.firstOrNull { it.startsWith("REQ:") }?.removePrefix("REQ:")?.split('+')?.let { "brazen-bull" in it } == true }
        if (bullOnly.isNotEmpty() && "formula-gargantuan-size" !in kit) err(Tr.t("roster.is_a_weapon", "dName" to d.name, "v" to bullOnly.first().name, "rule" to Names.rule("Gargantuan Size"), "model2" to Names.modelNamed("Brazen Bull")))
        if (bullOnly.size > 1) err(Tr.t("roster.allows_weapon_that_only_a", "dName" to d.name, "rule" to Names.rule("Gargantuan Size"), "model2" to Names.modelNamed("Brazen Bull")))
    }

    /** Variant checks: forbidden / required / own entries, per-model picks (assassin arts, alchemist secrets, Homunculus formulas). */
    private fun variant(data: GameData, v: Variant, entries: List<tc.engine.data.ModelDef>, faction: String, camp: CampaignRules?, err: (String) -> Unit, warn: (String) -> Unit) {
        if (faction != v.faction) err(Tr.t("roster.is_a_variant", "vName" to v.name, "faction" to v.faction))
        for (d in entries.filter { !foundGolem(it) }.distinctBy { it.id }) {
            if (d.id in v.forbidden) err(Tr.t("roster.is_not_allowed_in", "dName" to d.name, "vName" to v.name))
            val ownOf = Variants.all.filter { d.id in it.own }
            if (ownOf.isNotEmpty() && ownOf.none { it.id == v.id }) err(Tr.t("roster.belongs_to_a_different_warband", "dName" to d.name))
        }
        for ((id, range) in v.required) {
            val n = entries.count { it.id == id }
            val name = data.models[id]?.name ?: id
            if (n !in range && !(camp != null && n < range.first)) err(Tr.t("roster.needs_you_have", "vName" to v.name, "v" to (if (range.first == range.last) Tr.t("roster.exactly", "first" to range.first) else "${range.first}-${range.last}"), "name" to name, "n" to n))
        }
        val homunculi = entries.count { it.id == "takwin-homunculus" && !foundGolem(it) }
        val alchemists = entries.count { it.id == "jabirean-alchemist" }
        if (homunculi > alchemists) err(Tr.t("roster.takwin_homunculi_at_most_one", "homunculi" to homunculi, "alchemists" to alchemists, "model" to Names.modelNamed("Jabirean Alchemist")))
        if (v.id == "wisdom" && entries.count { it.id.startsWith("azeb-kavass") } > 3) err(Tr.t("roster.kavasses_at_most_azebs"))
        for (d in entries.distinctBy { it.key }) {
            val kit = d.gear + d.weapons + d.abilities
            for (k in kit.distinct()) {
                val tags = data.rules[k]?.tags ?: data.weapons[k]?.tags ?: continue
                val name = data.rules[k]?.name ?: data.weapons[k]!!.name
                val vi = tags.firstOrNull { it.startsWith("VARIANT-ITEM:") }?.removePrefix("VARIANT-ITEM:")
                if (vi != null && vi != v.id && "ARMOURY:${factionTag(faction)}" !in tags && !foundOk(data, d, k, camp)) err(Tr.t("roster.belongs_to_another_variant", "dName" to d.name, "name" to name))
                // a Mercenary's fixed kit is part of its hire price, not the warband's Battlekit (Mercenaries p.5): the Scripture Guardian keeps its Reinforced Armour
                if (k in v.forbiddenKit && d.id !in v.naKit && !(d.innateKit && isInnate(data, d, k))) err(Tr.t("roster.is_not_allowed_in_2", "dName" to d.name, "name" to name, "vName" to v.name))
                for (t in tags.filter { it.startsWith("NOT:") }) {
                    val other = t.removePrefix("NOT:")
                    val unless = tags.firstOrNull { it.startsWith("NOT-UNLESS:") }?.removePrefix("NOT-UNLESS:")
                    if (other in kit && (unless == null || unless !in kit)) err(Tr.t("roster.cannot_be_combined_with", "dName" to d.name, "name" to name, "v" to (data.rules[other]?.name ?: other)))
                }
                // a NEEDS entry is an ability or item the model carries, or a Keyword of one of its Weapons (a Bayonet needs a Bayonet Lug)
                val carried = d.weapons.mapNotNull { data.weapons[it]?.tags }.flatten().toSet()
                for (t in tags.filter { it.startsWith("NEEDS:") }) for (need in t.removePrefix("NEEDS:").split('+')) if (need !in kit && need !in carried) err(Tr.t("roster.needs_2", "dName" to d.name, "name" to name, "v" to (data.rules[need]?.name ?: need)))
                if ("NOT-ARTIFICIAL" in tags && "ARTIFICIAL" in d.keywords) err(Tr.t("roster.cannot_be_used_by_artificial", "dName" to d.name, "name" to name))
            }
            val arts = kit.distinct().count { PowerClass.has(data.rules[it]?.tags, PowerClass.ART) }
            if (arts > 1) err(Tr.t("roster.only_one_art_of_assassination", "dName" to d.name))
            val secrets = kit.distinct().count { PowerClass.has(data.rules[it]?.tags, PowerClass.SECRET) }
            if (secrets > 1) err(Tr.t("roster.only_one_secret_of_the", "dName" to d.name))
            if ("secret-medicine" in kit && "medi-kit" in kit) err(Tr.t("roster.an_alchemist_with_the_school", "dName" to d.name, "rule" to Names.rule("Medi-kit"), "rule2" to Names.rule("Medicine")))
            if (d.id == "takwin-homunculus") homunculus(data, d, err)
        }
        // generic restrictions of the variant's special rules
        fun nameOf(id: String) = data.rules[id]?.name ?: data.weapons[id]?.name ?: id
        fun entryName(id: String) = data.models[id]?.name ?: id
        // a Mercenary's kit is INNATE and comes with it (Mercenaries p.5): the variant's Battlekit restrictions do not apply to it
        // (nor to the fixed kit of a Scripture Guardian, only to the Melee Weapons it buys)
        val buyers = entries.distinctBy { it.key }.filter { !fullyFixed(it) }
        fun innate(d: tc.engine.data.ModelDef, i: String) = d.innateKit && i in data.models.getValue(d.id).fixed
        for (d in buyers) {
            val items = (d.weapons + d.gear + d.abilities).distinct().filter { !innate(d, it) }
            for (i in items) {
                v.kitOnly[i]?.let { only -> if (d.id !in only && d.id !in v.naKit) err(Tr.t("roster.is_only_for_in", "dName" to d.name, "v" to nameOf(i), "v2" to (only.joinToString(" " + Tr.t("roster.and") + " ") { entryName(it) }), "vName" to v.name)) }
                v.kitBan[i]?.let { banned -> if (d.id in banned) err(Tr.t("roster.cannot_have_in", "dName" to d.name, "v" to nameOf(i), "vName" to v.name)) }
                if ("NO-ARMOUR" in (data.rules[i]?.tags ?: emptyList()) && d.gear.any { g -> "ARMOUR" in (data.rules[g]?.tags ?: emptyList()) }) err(Tr.t("roster.a_cannot_have_armour", "dName" to d.name, "v" to nameOf(i)))
                // Lustful (Lust, Court p.25): "This Yoke Fiend cannot have Armour or Shields"
                if ("NO-SHIELD" in (data.rules[i]?.tags ?: emptyList()) && d.gear.any { g -> "SHIELD" in (data.rules[g]?.tags ?: emptyList()) }) err(Tr.t("roster.a_cannot_have_a_shield", "dName" to d.name, "v" to nameOf(i)))
            }
            v.heavyOnly?.let { only ->
                if (d.id !in only) for (w in d.weapons.distinct().mapNotNull { data.weapons[it] }) if ("HEAVY" in w.tags && w.id !in v.heavyExempt)
                    err(Tr.t("roster.heavy_is_only_for_in", "dName" to d.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name), "v" to (only.joinToString(" " + Tr.t("roster.and") + " ") { entryName(it) }), "vName" to v.name))
            }
        }
        for (d in buyers) for (i in (d.weapons + d.gear).distinct().filter { !innate(d, it) }) {
            val bad = v.noTags.firstOrNull { it in (data.rules[i]?.tags ?: data.weapons[i]?.tags ?: emptyList()) }
            if (bad != null) err(Tr.t("roster.is_a_item_which_cannot", "dName" to d.name, "v" to nameOf(i), "bad" to bad, "vName" to v.name))
        }
        for (d in entries.distinctBy { it.key }) v.minKit[d.id]?.let { least ->
            val kit = (d.weapons.mapNotNull { data.weapons[it]?.cost } + d.gear.distinct().mapNotNull { data.rules[it]?.cost }).sum()
            if (kit < least) err(Tr.t("roster.its_battlekit_must_cost_at", "dName" to d.name, "least" to least, "vName" to v.name, "kit" to kit))
        }
        // the Sipahi's Battlekit is the Mamluk Faris's, and a Mercenary "cannot have any other Battlekit" (Mercenaries p.5, p.12)
        for (d in entries.distinctBy { it.key }) if (d.id in v.fixedKitOnly) {
            val fixedKit = data.models.getValue(d.id).fixed
            for (i in (d.weapons + d.gear).distinct().filter { it !in fixedKit }) err(Tr.t("roster.cannot_have_any_other_battlekit_3", "dName" to d.name, "v" to nameOf(i)))
        }
        for ((ids, most) in v.groupMax) {
            val n = entries.count { it.id in ids }
            if (n > most) err(Tr.t("roster.at_most_of_together_you", "vName" to v.name, "most" to most, "v" to (ids.joinToString(" " + Tr.t("roster.and") + " ") { entryName(it) }), "n" to n))
        }
        for ((item, most) in v.modelsWith) {
            val n = entries.count { item in it.weapons || item in it.gear }
            if (n > most) err(Tr.t("roster.at_most_models_can_have", "vName" to v.name, "most" to most, "v" to nameOf(item), "n" to n))
        }
        if (v.heavyRangedMax > 0) {
            val n = entries.sumOf { d -> d.weapons.count { w -> data.weapons[w]?.let { it.kind == tc.engine.data.WeaponKind.RANGED && "HEAVY" in it.tags && w !in v.heavyExempt } == true } }
            if (n > v.heavyRangedMax) err(Tr.t("roster.at_most_heavy_ranged_weapons", "vName" to v.name, "heavyRangedMax" to v.heavyRangedMax, "n" to n))
        }
        for ((item, range) in v.requiredKit) {
            val n = entries.count { item in it.weapons || item in it.gear || item in it.abilities }   // (an upgrade bought as an ability: the Leviathal Chorus)
            if (n !in range && !(camp != null && n < range.first)) err(Tr.t("roster.needs_you_have_2", "vName" to v.name, "v" to (if (range.first == range.last) Tr.t("roster.exactly", "first" to range.first) else "${range.first}-${range.last}"), "v2" to nameOf(item), "n" to n))
        }
        if (v.collections.isNotEmpty()) {
            // Weapon Collections (House of Wisdom, Sultanate p.23): 1 piece of Battlekit from each other armoury; a piece both sell counts for either one
            val pieces = entries.flatMap { d ->
                val base = data.models.getValue(d.id)
                (d.weapons + d.gear).distinct().filter { it !in base.weapons && it !in base.gear }.mapNotNull { id ->
                    val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return@mapNotNull null
                    if (inArmoury(tags, factionTag(faction), camp != null && id !in d.kitSource) || tags.any { it.startsWith("VARIANT-ITEM:") || it.startsWith("OPTION:") }) null
                    else v.collections.filter { "ARMOURY:$it" in tags && (d.kitSource[id] ?: it) == it }.takeIf { it.isNotEmpty() }
                }
            }
            fun fits(i: Int, used: Set<String>): Boolean = i == pieces.size || pieces[i].any { it !in used && fits(i + 1, used + it) }
            if (!fits(0, emptySet())) err(Tr.t("roster.allows_piece_of_battlekit_from", "vName" to v.name, "v" to (if (v.id == "avarice") Tr.t("roster.corrupt_merchants") else Tr.t("roster.weapon_collections")), "v2" to (v.collections.joinToString(" " + Tr.t("roster.and_from_the") + " ") { when (it) { "NA" -> Tr.t("roster.new_antioch"); "TP" -> Tr.t("roster.trench_pilgrims"); "SULTANATE" -> Tr.t("roster.iron_sultanate"); else -> it } }), "size" to pieces.size))
        }
        if (v.id == "ghosts") for (d in entries.distinctBy { it.key }) {
            val base = data.models.getValue(d.id)
            val bought = (d.weapons + d.gear).distinct().filter { it !in base.weapons && it !in base.gear }
            // Sarcophagus Mine: "cannot have any other Battlekit"; Tank Palanquin: "cannot have a Shield" (Heretic Legions p.14)
            if ("sarcophagus-mine" in bought && bought.size > 1) err(Tr.t("roster.a_model_with_a_cannot", "dName" to d.name, "rule" to Names.rule("Sarcophagus Mine")))
            if ("tank-palanquin" in bought && bought.any { "SHIELD" in (data.rules[it]?.tags ?: emptyList()) }) err(Tr.t("roster.a_model_with_a_cannot_2", "dName" to d.name, "rule" to Names.rule("Tank Palanquin")))
        }
        if (v.id == "shoal") {
            // Charge and Rend (Naval Raiders p.38): no more Ranged Weapons than Melee Weapons in the warband, and no HEAVY Ranged Weapons
            fun bought(d: tc.engine.data.ModelDef) = d.weapons.filter { it !in data.models.getValue(d.id).weapons }.mapNotNull { data.weapons[it] }.filter { "INNATE" !in it.tags && "ABILITY-ATTACK" !in it.tags }
            val ranged = entries.sumOf { d -> bought(d).count { it.kind == tc.engine.data.WeaponKind.RANGED && "GRENADE" !in it.tags } }
            val melee = entries.sumOf { d -> bought(d).count { it.kind == tc.engine.data.WeaponKind.MELEE } }
            if (ranged > melee) err(Tr.t("roster.charge_and_rend_no_more", "ranged" to ranged, "melee" to melee))
            for (d in entries.distinctBy { it.key }) for (w in bought(d)) if (w.kind == tc.engine.data.WeaponKind.RANGED && "HEAVY" in w.tags) err(Tr.t("roster.charge_and_rend_no_heavy", "dName" to d.name, "weapon" to Names.show(NameKind.WEAPON, w.id, w.name)))
        }
        if (v.id == "avarice") {
            // Mammon's Chosen (Heretic Legions p.15): no model under 80 ducats with its Battlekit, apart from Wretched (and Mercenaries priced in Glory, and a Golem found in a campaign)
            for (d in entries.distinctBy { it.key }) {
                if (d.id == "legion-wretched" || foundGolem(d) || (data.models[d.id]?.glory ?: 0) > 0) continue
                val price = data.totalCost(d)
                if (price < 80) err(Tr.t("roster.mammon_s_chosen_every_model", "dName" to d.name, "price" to price))
            }
        }
        if (v.id == "papal") {
            val guards = entries.count { "swiss-guard" in it.abilities && it.id != "lieutenant" }
            if (guards > 4) err(Tr.t("roster.the_and_up_to_other", "guards" to guards, "rule" to Names.rule("Swiss Guard"), "model2" to Names.modelNamed("Lieutenant")))
        }
        v.notSimulated.forEach { warn(Tr.t("roster.not_simulated_2", "vName" to v.name, "it" to it)) }
    }

    /** New Antioch warband-building rules: the Lieutenant, Fireteams, Trench Moles, Battlekit restrictions. */
    private fun antioch(data: GameData, entries: List<tc.engine.data.ModelDef>, budget: Int, variant: Variant?, camp: CampaignRules?, err: (String) -> Unit, warn: (String) -> Unit) {
        if (camp == null && entries.none { it.id == "lieutenant" } && variant?.needsLieutenant != false) err(Tr.t("roster.a_new_antioch_warband_must", "model" to Names.modelNamed("Lieutenant")))
        // Fireteams: up to 2, each of 2 models.
        val teams = entries.flatMap { d -> d.abilities.mapNotNull { a -> data.rules[a]?.tags?.firstOrNull { it.startsWith("FIRETEAM:") } } }
        for ((team, members) in teams.groupBy { it }) {
            val label = team.removePrefix("FIRETEAM:")
            if (members.size > 2) err(Tr.t("roster.fireteam_has_models_a_fireteam", "label" to label, "size" to members.size))
            else if (members.size == 1) warn(Tr.t("roster.fireteam_has_only_one_model", "label" to label, "rule" to Names.rule("Concentrated Attack")))
        }
        for (d in entries.distinctBy { it.key }) if (d.baseMm > 32 && "martyrdom-pills" in d.gear) err(Tr.t("roster.can_only_be_used_by", "dName" to d.name, "rule" to Names.rule("Martyrdom Pills")))
        // Trench Moles: 2, or 3 if the rest of the warband costs 1,000 or more.
        val moles = entries.count { "trench-mole" in it.abilities }
        // 1.1: a 3rd Trench Mole needs a Warband Threshold of 1000 ducats or more (no longer the cost of the other models).
        val moleMax = if (budget >= 1000) 3 else 2
        if (moles > moleMax) err(Tr.t("roster.trench_moles_at_most_you", "moleMax" to moleMax, "moles" to moles))
        for (d in entries.distinctBy { it.key }) {
            val kitIds = d.gear + d.weapons + d.abilities
            // the entry's fixed kit is printed on it (a Scripture Guardian's Reinforced Armour, Mercenaries p.12), not bought under a restriction;
            // a Mercenary's whole kit is INNATE (p.5): a Mamluk Faris has Reinforced Armour without being ELITE
            val fixedKit = if (fullyFixed(d)) kitIds else data.models.getValue(d.id).fixed
            for (id in kitIds.distinct().filter { it !in fixedKit }) {
                val tags = data.rules[id]?.tags ?: data.weapons[id]?.tags ?: continue
                val name = data.rules[id]?.name ?: data.weapons[id]!!.name
                val req = tags.firstOrNull { it.startsWith("REQ:") }?.removePrefix("REQ:")?.split('+') ?: continue
                if (id in (variant?.reqLifted ?: emptySet())) continue
                if (!reqOk(d, req)) err(Tr.t("roster.cannot_take_3", "dName" to d.name, "name" to name))
            }
            val armour = d.gear.distinct().count { "ARMOUR" in (data.rules[it]?.tags ?: emptyList()) }
            if (armour > 1) err(Tr.t("roster.has_more_than_one_set", "dName" to d.name))
            val shields = d.gear.distinct().count { "SHIELD" in (data.rules[it]?.tags ?: emptyList()) }
            if (shields > 1) err(Tr.t("roster.has_more_than_one_shield", "dName" to d.name))
            if (alwaysArmoured(d) && d.gear.none { it == "reinforced-armour" || it == "machine-armour" }) err(Tr.t("roster.always_has_or", "dName" to d.name, "rule" to Names.rule("Reinforced Armour"), "rule2" to Names.rule("Machine Armour")))
            if ("machine-armour" in d.gear && "trench-shield" in d.gear) err(Tr.t("roster.is_bulky_and_cannot_use", "dName" to d.name, "rule" to Names.rule("Machine Armour"), "rule2" to Names.rule("Trench Shield")))
            if (d.weapons.count { it == "satchel-charge" } > 1) err(Tr.t("roster.only_one_per_model", "dName" to d.name, "weapon" to Names.weaponNamed("Satchel Charge")))
            val heavy = d.weapons.mapNotNull { data.weapons[it] }.filter { "HEAVY" in it.tags }
            if (!("STRONG" in d.keywords) && heavy.size > 1) err(Tr.t("roster.has_more_than_one_heavy", "dName" to d.name))
        }
    }

    /** A readable list, for sharing. */
    fun describe(data: GameData, r: Roster): String = buildString {
        appendLine("${r.name} - ${cost(data, r.models) + armouryCost(data, r)} / ${r.budget} ducats, ${r.size} models")
        for ((id, n) in r.models.filterValues { it > 0 }.entries.sortedBy { data.models.keys.indexOf(it.key.substringBefore('+')) }) {
            val d = data.model(id)
            val extras = id.split('+').drop(1).map { t -> val b = t.removePrefix("~").removePrefix("dup:"); (if (t.startsWith("~")) "no " else if (t.startsWith("dup:")) "2nd " else "") + (data.rules[b]?.name ?: data.weapons[b]?.name ?: b) }.filter { !it.startsWith("Aura of") }
            appendLine("$n x ${d.name}${if (extras.isNotEmpty()) " (${extras.joinToString(", ")})" else ""}  ${data.totalCost(d) * n}")
        }
        for ((id, n) in r.armoury) if (n > 0) appendLine("$n x ${data.weapons[id]?.name ?: id} (Armoury, gun battery)  ${armouryCost(data, r.copy(armoury = mapOf(id to n)))}")
    }
}
