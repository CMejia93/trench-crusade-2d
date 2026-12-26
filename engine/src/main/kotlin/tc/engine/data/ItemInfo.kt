package tc.engine.data

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tc.engine.platform.resourceText

/** One parser for the info files (creating a Json per use is slow). */
internal val InfoJson = Json { ignoreUnknownKeys = true }

/** A rule as printed; [group] is the class heading of a power bought from its own list (Goetic Powers, Grail Strains, ...), null for the rest; [src] its page in the books (APP-66). */
@Serializable data class InfoRule(val name: String, val text: String, val group: String? = null, val src: BookRef? = null)
@Serializable data class ItemText(val keywords: List<String> = emptyList(), val lore: String = "", val rules: List<InfoRule> = emptyList())
@Serializable private data class InfoFile(val rulesVersion: String, val items: Map<String, ItemText>)

/** A row of the info panel; [lore] marks the flavour text, printed in italics; [src] (the Source row, APP-66) the page its button opens; [keywords] (the Keywords row, APP-198) its words one by one. */
data class InfoLine(val label: String, val value: String, val lore: Boolean = false, val src: BookRef? = null, val keywords: List<String> = emptyList())

/** The info panel for a weapon, armour, shield or equipment item: stats from the data, rules text and lore from the books. */
object ItemInfo {
    private val englishFile: Map<String, ItemText> by lazy {
        val raw = resourceText("/data/v1.1/item-info.json")
        if (raw == null) emptyMap() else InfoJson.decodeFromString(InfoFile.serializer(), raw).items
    }
    private val english: Map<String, ItemText> by lazy { DataReads.recording("item-info.json", englishFile) }
    /** APP-64 L3: the same entries with their Spanish rules and lore (`item-info.es.json`, as [ModelInfo] does); what it lacks keeps the English. */
    private val spanish: Map<String, ItemText> by lazy {
        val raw = resourceText("/data/v1.1/item-info.es.json") ?: return@lazy english
        val es = InfoJson.decodeFromString(ItemInfoEsFile.serializer(), raw).items
        DataReads.readAll("item-info.es.json")
        DataReads.recording("item-info.json", englishFile.mapValues { (id, t) ->
            t.copy(lore = es[id]?.lore?.text ?: t.lore, rules = t.rules.map { r -> es[id]?.rules?.firstOrNull { it.name == r.name }?.let { r.copy(text = it.text) } ?: r })
        })
    }
    private val texts: Map<String, ItemText> get() = if (Tr.lang == tc.engine.i18n.Lang.ES) spanish else english
    fun text(id: String): ItemText? = texts[id]

    private val STIPULATIONS = mapOf("BAYONET LUG" to "Bayonet Lug", "SHIELD COMBO" to "Shield Combo", "HEADGEAR" to "Headgear", "CONSUMABLE" to "Consumable", "HELD" to "Held", "INNATE" to "Innate", "CUMBERSOME" to "Cumbersome", "HEAVY" to "Heavy")
    private fun pretty(t: String) = t.lowercase().split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

    private val KIT = setOf("EQUIPMENT", "ARMOUR", "SHIELD", "AMMUNITION", "GRENADE")
    /** The text of a rule that is not an item: its own, its Keyword's, or the ability printed on a model's entry. */
    private fun ruleOf(id: String, name: String): InfoRule? =
        (RuleInfo.text(id) ?: RuleInfo.text("$id-keyword"))?.let { InfoRule(RuleInfo.name(id) ?: name, it) } ?: ModelInfo.find(name)

    /** Label/value rows of the panel, in display order. Rows with nothing to say are left out. */
    fun rows(data: GameData, id: String): List<InfoLine> {
        val w = data.weapons[id]; val r = data.rules[id]
        val tags = w?.tags ?: r?.tags ?: return emptyList()
        val info = texts[id]
        val out = ArrayList<Pair<String, String>>()
        val gl = w?.glory ?: r!!.glory
        // APP-66: a roll's explanation opens the card of an ability too: one that is not bought from a list has no price, and its text is the rule's own
        val ability = w == null && tags.none { it in KIT } && tc.engine.roster.PowerClass.of(tags) == null
        val rules = info?.rules.orEmpty().ifEmpty { if (w != null) emptyList() else listOfNotNull(ruleOf(id, r!!.name)) }
        if (!ability || r!!.cost > 0 || gl > 0) out += Tr.t("info.cost") to (if (gl > 0) "$gl \u263c" else Tr.t("info.ducats", "n" to (w?.cost ?: r!!.cost))) + (w?.costBy?.keys.orEmpty() + w?.gloryBy?.keys.orEmpty() + r?.costBy?.keys.orEmpty() + r?.gloryBy?.keys.orEmpty())
            .distinct().joinToString("") { f -> val g = data.itemGlory(f, id); ", $f: " + if (g > 0) "$g \u263c" else Tr.t("info.ducats", "n" to data.itemCost(f, id)) }
        if (w != null) {
            val grenade = "GRENADE" in w.tags
            out += Tr.t("info.range") to (w.range?.let { "$it\"" } ?: Tr.t("info.melee"))
            out += Tr.t("info.hands") to when {
                w.hands == 0 -> if (grenade) Tr.t("info.thrown_no_hand") else Tr.t("info.natural_or_attached")
                else -> Tr.n("info.hands_of", w.hands, "kind" to (if (w.kind == WeaponKind.RANGED) Tr.t("info.ranged") else Tr.t("info.melee")))
            }
            out += Tr.t("info.category") to if (grenade) Tr.t("info.grenade") else if (w.kind == WeaponKind.RANGED) Tr.t("info.ranged") else Tr.t("info.melee")
        } else out += Tr.t("info.category") to when {
            tc.engine.roster.PowerClass.of(tags) != null -> tc.engine.roster.PowerClass.of(tags)!!.heading
            "ARMOUR" in tags -> Tr.t("info.armour"); "SHIELD" in tags -> Tr.t("info.shield"); "AMMUNITION" in tags -> Tr.t("info.ammunition"); ability -> Tr.t("info.ability"); else -> Tr.t("info.equipment")
        }
        val kw = LinkedHashSet<String>(info?.keywords.orEmpty())
        STIPULATIONS.forEach { (t, label) -> if (t in tags && kw.none { it.equals(label, true) }) kw += label }
        if (info == null && !ability) tags.filter { it == it.uppercase() && ':' !in it && it !in STIPULATIONS && it !in setOf("EQUIPMENT", "ARMOUR", "SHIELD", "AMMUNITION", "POWER", "UNMODELED", "CAMPAIGN-ONLY") }.forEach { kw += pretty(it) }
        if (kw.isNotEmpty()) out += Tr.t("info.keywords") to kw.joinToString(", ")
        val faction = null as String?
        val limit = w?.limit?.let { Tr.t("info.court", "it" to it) }
        val lim = listOfNotNull(limit, w?.limitBy?.entries?.joinToString(", ") { "${it.value} (${it.key})" }?.takeIf { it.isNotEmpty() },
            tags.firstOrNull { it.startsWith("LIMIT:") }?.removePrefix("LIMIT:"),
            tags.firstOrNull { it.startsWith("LIMIT-COURT:") }?.removePrefix("LIMIT-COURT:")?.let { Tr.t("info.court", "it" to it) },
            tags.firstOrNull { it.startsWith("LIMIT-SULTANATE:") }?.removePrefix("LIMIT-SULTANATE:")?.let { Tr.t("info.sultanate", "it" to it) },
            tags.firstOrNull { it.startsWith("LIMIT-TP:") }?.removePrefix("LIMIT-TP:")?.let { Tr.t("info.trench_pilgrims", "it" to it) }).joinToString(", ")
        if (lim.isNotEmpty()) out += Tr.t("info.limit") to lim
        val req = tags.filter { it.startsWith("REQ:") || it.startsWith("REQ-SULTANATE:") || it.startsWith("REQ-COURT:") || it.startsWith("REQ-TP:") || (it.startsWith("REQ-") && tc.engine.roster.Rosters.campaignOnly(tags)) }.map { it.substringAfter(':') }.distinct().joinToString("; ") { t ->
            t.split('+').joinToString(" " + Tr.t("info.or") + " ") { x -> data.models[x]?.name ?: pretty(x.replace('-', ' ')) }
        }
        if (req.isNotEmpty()) out += Tr.t("info.only_for") to req
        if (rules.isNotEmpty()) out += Tr.t("info.rules") to rules.joinToString("\n") { "${Names.heading(it.name)}: ${it.text}" }
        if ("CAMPAIGN-ONLY" in tags) out += Tr.t("info.simulator") to Tr.t("info.campaign_only")
        if ("UNMODELED" in tags) out += Tr.t("info.simulator") to Tr.t("info.this_item_s_effect_is")
        val lines = out.map { (label, value) -> InfoLine(label, value, keywords = if (label == Tr.t("info.keywords")) kw.toList() else emptyList()) }
        val source = listOfNotNull(BookRefs.item(id)?.let { InfoLine(Tr.t("info.source"), it.toString(), src = it) })
        return if (info != null && info.lore.isNotBlank()) lines + source + InfoLine(Tr.t("info.lore"), info.lore, lore = true) else lines + source
    }
}

@Serializable private data class ModelInfoFile(val rulesVersion: String, val items: Map<String, List<InfoRule>>)

/** One translated entry of an overlay file: [enHash] is the hash of the English it was made from (a test fails when the English changes). */
@Serializable private data class EsRule(val name: String, val text: String, val enHash: String)

@Serializable private data class EsText(val text: String, val enHash: String)
@Serializable private data class EsItem(val lore: EsText? = null, val rules: List<EsRule> = emptyList())
@Serializable private data class ItemInfoEsFile(val rulesVersion: String, val items: Map<String, EsItem>)
@Serializable private data class RuleInfoEsFile(val rulesVersion: String, val items: Map<String, EsRule>)

@Serializable private data class ModelInfoEsFile(val rulesVersion: String, val items: Map<String, List<EsRule>>)

/** The special rules ("Abilities") printed on a model's profile, extracted from the Warbands book. */
object ModelInfo {
    private val englishFile: Map<String, List<InfoRule>> by lazy {
        val raw = resourceText("/data/v1.1/model-info.json")
        if (raw == null) emptyMap() else InfoJson.decodeFromString(ModelInfoFile.serializer(), raw).items
    }
    private val english: Map<String, List<InfoRule>> by lazy { DataReads.recording("model-info.json", englishFile) }
    /** APP-64 L3: the same entries with their Spanish text (`model-info.es.json`, same ids and names); an entry it lacks keeps the English. */
    private val spanish: Map<String, List<InfoRule>> by lazy {
        val raw = resourceText("/data/v1.1/model-info.es.json") ?: return@lazy english
        val es = InfoJson.decodeFromString(ModelInfoEsFile.serializer(), raw).items
        DataReads.readAll("model-info.es.json")
        // BUILD-19: built from the unrecorded map, so a lookup records its own model-info.json entry, not the whole file
        DataReads.recording("model-info.json", englishFile.mapValues { (id, rules) -> rules.map { r -> es[id]?.firstOrNull { it.name == r.name }?.let { r.copy(text = it.text) } ?: r } })
    }
    private val texts: Map<String, List<InfoRule>> get() = if (tc.engine.i18n.Tr.lang == tc.engine.i18n.Lang.ES) spanish else english
    fun abilities(id: String): List<InfoRule> = texts[id.substringBefore('+')].orEmpty()
    /** APP-43: the first printed ability of any model with this name (case and punctuation ignored), for rules a status effect names. */
    fun find(name: String): InfoRule? = norm(name).let { n -> texts.entries.firstNotNullOfOrNull { (id, l) -> l.firstOrNull { norm(it.name) == n }?.let { it.copy(src = BookRefs.ability(id, it.name)) } } }

    private fun norm(s: String) = s.substringBefore('(').lowercase().replace('\u2019', '\'').replace(Regex("[^a-z0-9]+"), " ").trim()

    /**
     * Everything a model's profile lists under rules and abilities: the Abilities printed in the book for its model,
     * then every ability, spell and power it actually has (Goetic Powers, the Beacon of Corruption, variant rules, ...)
     * with its rules text where we have one. Rules that only restate a keyword (FEAR, TOUGH) are left to the keyword line.
     */
    fun profile(data: GameData, def: ModelDef): List<InfoRule> {
        // a variant rule that swaps one printed ability for another (Éire Clerics, Loose Formation, Light Melee)
        val dropped = def.abilities.flatMap { REPLACES[it].orEmpty() }
        val out = ArrayList<InfoRule>(abilities(def.id).filter { a -> dropped.none { norm(a.name).startsWith(it) } }.map { it.copy(src = BookRefs.ability(def.id, it.name)) })
        val have = out.map { norm(it.name) }.toMutableList()
        fun covered(n: String) = have.any { it == n || it.startsWith("$n ") || n.startsWith("$it ") }
        for (id in def.abilities) {
            val r = data.rules[id] ?: continue
            // keyword rules (FEAR, TOUGH, NEGATE FEAR) are left to the keyword line; everything that has a text, or is an ability, is listed
            val text = RuleInfo.text(id)
            if (text == null && (r.tags.none { it == "ABILITY" || it == "POWER" || it == "SPELL" } || "AURA" in r.tags)) continue   // "AURA" without a text: the Sin marker of a Saint
            val n = norm(RuleInfo.name(id) ?: r.name)
            if (covered(n)) continue
            have += n
            out += InfoRule(RuleInfo.name(id) ?: r.name, text.orEmpty(), tc.engine.roster.PowerClass.of(r.tags)?.heading, BookRefs.item(id))
        }
        return out
    }

    /** Variant rules that take the place of a printed ability: rule id -> normalized name prefixes of what they replace. */
    private val REPLACES = mapOf(
        "eire-cleric-drop" to listOf("onward christian soldiers"),
        "loose-formation" to listOf("hold your fire"),
        "light-melee" to listOf("assault drill"),
        "reiver-legacy" to listOf("assault drill"),
        "prussian-engineer" to listOf("battlefield demolition"),
    )
}

/** Rules text of abilities, spells and powers, extracted from the books. */
object RuleInfo {
    private val englishFile: Map<String, InfoRule> by lazy {
        val raw = resourceText("/data/v1.1/rule-info.json")
        if (raw == null) emptyMap() else InfoJson.decodeFromString(RuleInfoFile.serializer(), raw).items
    }
    private val english: Map<String, InfoRule> by lazy { DataReads.recording("rule-info.json", englishFile) }
    /** APP-64 L3: the same entries with their Spanish text (`rule-info.es.json`, as [ModelInfo] does); an entry it lacks keeps the English. */
    private val spanish: Map<String, InfoRule> by lazy {
        val raw = resourceText("/data/v1.1/rule-info.es.json") ?: return@lazy english
        val es = InfoJson.decodeFromString(RuleInfoEsFile.serializer(), raw).items
        DataReads.readAll("rule-info.es.json")
        DataReads.recording("rule-info.json", englishFile.mapValues { (id, r) -> es[id]?.let { r.copy(text = it.text) } ?: r })
    }
    private val texts: Map<String, InfoRule> get() = if (Tr.lang == tc.engine.i18n.Lang.ES) spanish else english
    fun text(id: String): String? = texts[id]?.text?.takeIf { it.isNotBlank() }
    /** The English text whatever the language in use: the only one code may search (APP-64). */
    fun bookText(id: String): String? = english[id]?.text
    /** The name the book gives the rule when it differs from the data's (e.g. "Strong in Faith"). */
    fun name(id: String): String? = texts[id]?.name
}
@Serializable private data class RuleInfoFile(val rulesVersion: String, val items: Map<String, InfoRule>)
