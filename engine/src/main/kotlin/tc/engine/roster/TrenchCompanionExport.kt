package tc.engine.roster

import kotlinx.serialization.json.*
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.rules.Resolver

/**
 * Writes a roster in the shape of a Trench Companion warband export ("warband-id", "models": [...]), the same shape
 * [TrenchCompanion.import] reads. Names are exact; the ids follow Trench Companion's naming pattern
 * (md_ models, eq_ equipment, ab_ abilities, up_ upgrades, kw_ keywords), with the ids seen in real exports fixed in [known].
 */
object TrenchCompanionExport {
    private fun slug(s: String) = s.lowercase().substringBefore('(').filter { it.isLetterOrDigit() }

    /** Ids that Trench Companion does not derive from the plain name (seen in its own exports). */
    private val known = mapOf(
        "Unarmed" to "eq_unarmed_nopenalty", "Trench Knife" to "eq_knifedagger", "Pistol" to "eq_pistolrevolver",
    )

    private fun eqId(name: String) = known[name] ?: "eq_" + slug(name)
    private fun kwId(k: String): String {
        val low = k.lowercase()
        return if (low.startsWith("negate ")) "kw_negate_kw_" + slug(low.removePrefix("negate ")) else "kw_" + slug(k)
    }

    private fun signed(n: Int) = if (n > 0) "+$n" else n.toString()
    private fun item(vararg kv: Pair<String, JsonElement>) = JsonObject(mapOf(*kv))
    private fun str(s: String) = JsonPrimitive(s)

    /**
     * BUILDER-24: what [export] does not write although the warband has paid for it, as "2 x Grand Cannon" lines in the player's language: the
     * gun batteries of the Armoury, and the second copy of a weapon a model carries twice.
     */
    fun leftOut(data: GameData, r: Roster): List<String> {
        val v = Variants.byId(r.variant)
        val batteries = r.armoury.filterValues { it > 0 }.map { (id, n) ->
            "$n x " + Names.shown(data.weapons[id]?.name ?: data.rules[id]?.name ?: id)
        }
        val seconds = LinkedHashMap<String, Int>()
        for ((key, n) in r.models) if (n > 0) {
            val carried = data.model(Variants.granted(v, key)).weapons.mapNotNull { data.weapons[it] }.filter { "INNATE" !in it.tags }
            for ((name, copies) in carried.groupingBy { it.name }.eachCount()) if (copies > 1) name.substringBefore(" (").let { seconds[it] = (seconds[it] ?: 0) + (copies - 1) * n }
        }
        return batteries + seconds.map { (name, n) -> "$n x " + Tr.t("roster.second_copy", "name" to Names.weaponNamed(name)) }
    }

    // prettyPrintIndent is experimental; kept so exports stay byte-identical to earlier ones (BUILD-6)
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    fun export(data: GameData, r: Roster): String {
        val v = Variants.byId(r.variant)
        val models = JsonArray(r.models.filterValues { it > 0 }.flatMap { (key, n) ->
            val d = data.model(Variants.granted(v, key))
            List(n) { model(data, d, v?.id) }
        })
        val total = Rosters.cost(data, r)
        val obj = JsonObject(mapOf(
            "warband-id" to JsonPrimitive(0),
            "warband-url" to str(""),
            "warband-name" to str(r.name),
            "ducat-bank" to JsonPrimitive(0),
            "glory-bank" to JsonPrimitive(0),
            "ducat-rating" to JsonPrimitive(total),
            "glory-rating" to JsonPrimitive(Rosters.gloryCost(data, r)),
            "models" to models,
        ))
        return Json { prettyPrint = true; prettyPrintIndent = "  " }.encodeToString(JsonObject.serializer(), obj)
    }

    private fun model(data: GameData, d: ModelDef, variant: String?): JsonObject {
        val flying = "FLYING" in d.keywords
        val armour = Resolver.armourOf(data, d.key)
        val equipment = ArrayList<JsonElement>()
        fun eq(name: String, type: String) = equipment.add(item(
            "equipment-name" to str(name), "equipment-id" to str(eqId(name)), "equipment-type" to str(type), "equipment-abilities" to JsonArray(emptyList())))

        // a beast's own hide is Armour in Trench Companion
        if (d.gear.none { "ARMOUR" in (data.rules[it]?.tags ?: emptyList()) } && d.armour > 0) eq(if (d.armour >= 2) "Reinforced Armour" else "Standard Armour", "armour")
        val weapons = d.weapons.mapNotNull { data.weapons[it] }
        val innate = weapons.filter { "INNATE" in it.tags }
        for (w in weapons.filter { "INNATE" !in it.tags }.distinctBy { it.name }) {
            val type = when { "GRENADE" in w.tags -> "grenade"; w.kind == WeaponKind.RANGED -> "ranged weapon"; else -> "melee weapon" }
            eq(w.name.substringBefore(" ("), type)
        }
        if (weapons.none { it.kind == WeaponKind.MELEE && "INNATE" !in it.tags }) eq("Unarmed", "melee weapon")
        for (g in d.gear.distinct().mapNotNull { data.rules[it] }) {
            if (g.id in d.abilities) continue
            val type = when { "ARMOUR" in g.tags -> "armour"; "SHIELD" in g.tags -> "shield"; else -> "equipment" }
            eq(g.name, type)
        }

        val powers = d.abilities.mapNotNull { data.rules[it] }.filter { "POWER" in it.tags && "ABILITY-OF-VARIANT" !in it.tags && "SPECIAL-RULE" !in it.tags && "INNATE" !in it.tags }
        val upgrades = powers.map { p ->
            val sin = p.tags.firstOrNull { it.startsWith("VARIANT-ITEM:") }?.removePrefix("VARIANT-ITEM:")
            // an ability bought on the model's entry (Corpse Candles, Auxilia Sorcerer) is an upgrade but not a Goetic Power
            val goetic = if (p.tags.any { it.startsWith("OPTION:") }) "" else "goetic_"
            item("upgrade-name" to str(p.name.substringBefore(" (")), "upgrade-id" to str("up_" + goetic + (sin?.let { "${it}_" } ?: "") + slug(p.name)))
        }
        val kw = d.keywords.map { it.uppercase() }.toSet()
        val abilityRules = d.abilities.mapNotNull { data.rules[it] }.filter { it !in powers && it.name.uppercase().substringBefore(" (") !in kw }
        val abilities = ArrayList<JsonElement>()
        for (w in innate) abilities += item("ability-name" to str(w.name.substringBefore(" (")), "ability-id" to str("ab_" + slug(w.name)))
        for (a in abilityRules) abilities += item("ability-name" to str(a.name.substringBefore(" (")), "ability-id" to str("ab_" + slug(a.name)))

        return item(
            "model-name" to str(d.name), "model-id" to str("md_" + slug(d.name)), "name" to str(d.name),
            "stat-move" to str("${d.move}\"/${if (flying) "Flying" else "Infantry"}"),
            "stat-melee" to str(d.melee?.let { signed(it) } ?: "-"),
            "stat-ranged" to str(d.ranged?.let { signed(it) } ?: "-"),
            "stat-armour" to str(signed(-armour)),
            "cost" to item("ducats" to JsonPrimitive(data.totalCost(d)), "glory" to JsonPrimitive(data.gloryCost(d))),
            "equipment" to JsonArray(equipment),
            "abilities" to JsonArray(abilities),
            "upgrades" to JsonArray(upgrades),
            "advancements" to JsonArray(emptyList()),
            "injuries" to JsonArray(emptyList()),
            "keywords" to JsonArray(d.keywords.distinct().map { item("keyword-name" to str(it), "keyword-id" to str(kwId(it))) }),
        )
    }
}
