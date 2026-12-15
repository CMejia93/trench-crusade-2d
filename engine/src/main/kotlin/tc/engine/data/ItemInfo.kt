package tc.engine.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One parser for the info files (creating a Json per use is slow). */
internal val InfoJson = Json { ignoreUnknownKeys = true }

/** A rule as printed; [group] is the class heading of a power bought from its own list (Goetic Powers, Grail Strains, ...), null for the rest. */
@Serializable data class InfoRule(val name: String, val text: String, val group: String? = null)
@Serializable data class ItemText(val keywords: List<String> = emptyList(), val lore: String = "", val rules: List<InfoRule> = emptyList())
@Serializable private data class InfoFile(val rulesVersion: String, val items: Map<String, ItemText>)

/** A row of the info panel; [lore] marks the flavour text, printed in italics. */
data class InfoLine(val label: String, val value: String, val lore: Boolean = false)

/** The info panel for a weapon, armour, shield or equipment item: stats from the data, rules text and lore from the books. */
object ItemInfo {
    private val texts: Map<String, ItemText> by lazy {
        val raw = ItemInfo::class.java.getResourceAsStream("/data/v1.1/item-info.json")?.readBytes()?.toString(Charsets.UTF_8)
        if (raw == null) emptyMap() else InfoJson.decodeFromString(InfoFile.serializer(), raw).items
    }
    fun text(id: String): ItemText? = texts[id]

    private val STIPULATIONS = mapOf("BAYONET LUG" to "Bayonet Lug", "SHIELD COMBO" to "Shield Combo", "HEADGEAR" to "Headgear", "CONSUMABLE" to "Consumable", "HELD" to "Held", "INNATE" to "Innate", "CUMBERSOME" to "Cumbersome", "HEAVY" to "Heavy")
    private fun pretty(t: String) = t.lowercase().split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

    /** Label/value rows of the panel, in display order. Rows with nothing to say are left out. */
    fun rows(data: GameData, id: String): List<InfoLine> {
        val w = data.weapons[id]; val r = data.rules[id]
        val tags = w?.tags ?: r?.tags ?: return emptyList()
        val info = texts[id]
        val out = ArrayList<Pair<String, String>>()
        val gl = w?.glory ?: r!!.glory
        out += "Cost" to (if (gl > 0) "$gl \u263c" else "${w?.cost ?: r!!.cost}") + (w?.costBy?.keys.orEmpty() + w?.gloryBy?.keys.orEmpty() + r?.costBy?.keys.orEmpty() + r?.gloryBy?.keys.orEmpty())
            .distinct().joinToString("") { f -> val g = data.itemGlory(f, id); ", $f: " + if (g > 0) "$g \u263c" else "${data.itemCost(f, id)}" }
        if (w != null) {
            val grenade = "GRENADE" in w.tags
            out += "Range" to (w.range?.let { "$it\"" } ?: "Melee")
            out += "Hands" to when {
                w.hands == 0 -> if (grenade) "Thrown (no hand)" else "Natural or attached"
                else -> "${w.hands} ${if (w.hands == 1) "Hand" else "Hands"} (${if (w.kind == WeaponKind.RANGED) "Ranged" else "Melee"})"
            }
            out += "Category" to if (grenade) "Grenade" else if (w.kind == WeaponKind.RANGED) "Ranged" else "Melee"
        } else out += "Category" to when {
            tc.engine.roster.PowerClass.of(tags) != null -> tc.engine.roster.PowerClass.of(tags)!!.heading
            "ARMOUR" in tags -> "Armour"; "SHIELD" in tags -> "Shield"; "AMMUNITION" in tags -> "Ammunition"; else -> "Equipment"
        }
        val kw = LinkedHashSet<String>(info?.keywords.orEmpty())
        STIPULATIONS.forEach { (t, label) -> if (t in tags && kw.none { it.equals(label, true) }) kw += label }
        if (info == null) tags.filter { it == it.uppercase() && ':' !in it && it !in STIPULATIONS && it !in setOf("EQUIPMENT", "ARMOUR", "SHIELD", "AMMUNITION", "POWER", "UNMODELED") }.forEach { kw += pretty(it) }
        if (kw.isNotEmpty()) out += "Keywords" to kw.joinToString(", ")
        val faction = null as String?
        val limit = w?.limit?.let { "$it (Court)" }
        val lim = listOfNotNull(limit, w?.limitBy?.entries?.joinToString(", ") { "${it.value} (${it.key})" }?.takeIf { it.isNotEmpty() },
            tags.firstOrNull { it.startsWith("LIMIT:") }?.removePrefix("LIMIT:"),
            tags.firstOrNull { it.startsWith("LIMIT-COURT:") }?.removePrefix("LIMIT-COURT:")?.let { "$it (Court)" },
            tags.firstOrNull { it.startsWith("LIMIT-SULTANATE:") }?.removePrefix("LIMIT-SULTANATE:")?.let { "$it (Sultanate)" },
            tags.firstOrNull { it.startsWith("LIMIT-TP:") }?.removePrefix("LIMIT-TP:")?.let { "$it (Trench Pilgrims)" }).joinToString(", ")
        if (lim.isNotEmpty()) out += "Limit" to lim
        val req = tags.filter { it.startsWith("REQ:") || it.startsWith("REQ-SULTANATE:") || it.startsWith("REQ-COURT:") || it.startsWith("REQ-TP:") }.joinToString("; ") { t ->
            t.substringAfter(':').split('+').joinToString(" or ") { x -> data.models[x]?.name ?: pretty(x.replace('-', ' ')) }
        }
        if (req.isNotEmpty()) out += "Only for" to req
        if (info != null && info.rules.isNotEmpty()) out += "Rules" to info.rules.joinToString("\n") { "${it.name}: ${it.text}" }
        if ("UNMODELED" in tags) out += "Simulator" to "This item's effect is not simulated"
        val lines = out.map { (label, value) -> InfoLine(label, value) }
        return if (info != null && info.lore.isNotBlank()) lines + InfoLine("Lore", info.lore, lore = true) else lines
    }
}

@Serializable private data class ModelInfoFile(val rulesVersion: String, val items: Map<String, List<InfoRule>>)

/** The special rules ("Abilities") printed on a model's profile, extracted from the Warbands book (tools/modelinfo-extract.py). */
object ModelInfo {
    private val texts: Map<String, List<InfoRule>> by lazy {
        val raw = ModelInfo::class.java.getResourceAsStream("/data/v1.1/model-info.json")?.readBytes()?.toString(Charsets.UTF_8)
        if (raw == null) emptyMap() else InfoJson.decodeFromString(ModelInfoFile.serializer(), raw).items
    }
    fun abilities(id: String): List<InfoRule> = texts[id.substringBefore('+')].orEmpty()
    /** APP-43: the first printed ability of any model with this name (case and punctuation ignored), for rules a status effect names. */
    fun find(name: String): InfoRule? = norm(name).let { n -> texts.values.firstNotNullOfOrNull { l -> l.firstOrNull { norm(it.name) == n } } }

    private fun norm(s: String) = s.substringBefore('(').lowercase().replace('\u2019', '\'').replace(Regex("[^a-z0-9]+"), " ").trim()

    /**
     * Everything a model's profile lists under rules and abilities: the Abilities printed in the book for its model,
     * then every ability, spell and power it actually has (Goetic Powers, the Beacon of Corruption, variant rules, ...)
     * with its rules text where we have one. Rules that only restate a keyword (FEAR, TOUGH) are left to the keyword line.
     */
    fun profile(data: GameData, def: ModelDef): List<InfoRule> {
        // a variant rule that swaps one printed ability for another (Éire Clerics, Loose Formation, Light Melee)
        val dropped = def.abilities.flatMap { REPLACES[it].orEmpty() }
        val out = ArrayList<InfoRule>(abilities(def.id).filter { a -> dropped.none { norm(a.name).startsWith(it) } })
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
            out += InfoRule(RuleInfo.name(id) ?: r.name, text.orEmpty(), tc.engine.roster.PowerClass.of(r.tags)?.heading)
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

/** Rules text of abilities, spells and powers, extracted from the books (tools/ruleinfo-extract.py). */
object RuleInfo {
    private val texts: Map<String, InfoRule> by lazy {
        val raw = RuleInfo::class.java.getResourceAsStream("/data/v1.1/rule-info.json")?.readBytes()?.toString(Charsets.UTF_8)
        if (raw == null) emptyMap() else InfoJson.decodeFromString(RuleInfoFile.serializer(), raw).items
    }
    fun text(id: String): String? = texts[id]?.text?.takeIf { it.isNotBlank() }
    /** The English text whatever the language in use: the only one code may search (APP-64). */
    fun bookText(id: String): String? = texts[id]?.text
    /** The name the book gives the rule when it differs from the data's (e.g. "Strong in Faith"). */
    fun name(id: String): String? = texts[id]?.name
}
@Serializable private data class RuleInfoFile(val rulesVersion: String, val items: Map<String, InfoRule>)
