package tc.engine.roster

import kotlinx.serialization.json.*
import tc.engine.data.GameData
import tc.engine.platform.HashMap
import tc.engine.platform.merge
import tc.engine.platform.putIfAbsent

/**
 * Imports a warband exported by Trench Companion (the "warband-id", "models": [...] JSON).
 * Only the names and ids in the export identify things (model, equipment, weapons, upgrades, abilities);
 * the export's stats and costs are ignored, the simulator's own data prices and statlines the models.
 */
object TrenchCompanion {
    data class Result(val roster: Roster?, val warnings: List<String>)

    fun looksLike(text: String) = "\"warband-id\"" in text || ("\"model-id\"" in text && "\"models\"" in text)

    private fun norm(s: String) = s.lowercase().substringBefore('(').filter { it.isLetterOrDigit() }
    /** "eq_reinforcedarmour" -> "reinforcedarmour"; the id's own words are another way to find the same item. */
    private fun idName(id: String) = id.substringAfter('_', id).filter { it.isLetterOrDigit() }.lowercase()
    private fun singular(n: String) = if (n.endsWith("s") && n.length > 3) n.dropLast(1) else n

    private fun parse(text: String): JsonObject? {
        val s = text.indexOf('{'); val e = text.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        val body = text.substring(s, e + 1)
        // Some exports leave the inch mark of a statline ("8"/Flying") unescaped: those lines are not needed, so they are blanked.
        val clean = body.replace(Regex("(\"stat-(?:move|melee|ranged|armour)\"\\s*:)[^\\n]*"), "$1 \"\",")
        for (t in listOf(body, clean)) try { return Json.parseToJsonElement(t) as? JsonObject } catch (_: Exception) {}
        return null
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.arr(k: String) = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

    fun import(data: GameData, text: String): Result {
        val root = parse(text) ?: return Result(null, listOf("That text is not a readable Trench Companion export."))
        val warn = ArrayList<String>()

        val modelByName = HashMap<String, String>()
        for (m in data.models.values) { modelByName.putIfAbsent(norm(m.name), m.id); modelByName.putIfAbsent(norm(m.id), m.id) }
        fun findModel(name: String?, id: String?): String? {
            for (c in listOfNotNull(name, id?.let { idName(it) })) { val n = norm(c); (modelByName[n] ?: modelByName[singular(n)])?.let { return it } }
            return null
        }

        fun candidates(index: Map<String, List<String>>, name: String?, id: String?): List<String> {
            for (c in listOfNotNull(name, id?.let { idName(it) })) { val n = norm(c); index[n]?.let { return it }; index[singular(n)]?.let { return it } }
            return emptyList()
        }
        fun <T> index(items: Collection<T>, idOf: (T) -> String, nameOf: (T) -> String): Map<String, List<String>> {
            val m = LinkedHashMap<String, MutableList<String>>()
            for (it in items) m.getOrPut(norm(nameOf(it))) { ArrayList() }.add(idOf(it))
            return m
        }
        val weaponIdx = index(data.weapons.values, { it.id }, { it.name })
        val ruleIdx = index(data.rules.values, { it.id }, { it.name })
        fun tagsOf(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
        fun fullName(id: String) = data.weapons[id]?.name ?: data.rules[id]?.name ?: id

        /** The weapon ids and rule ids an export item stands for; a name that has several profiles (ranged and melee) stands for all of them. */
        fun resolve(name: String?, id: String?, preferWeapon: Boolean): List<String> {
            val first = if (preferWeapon) weaponIdx else ruleIdx
            val second = if (preferWeapon) ruleIdx else weaponIdx
            var c = candidates(first, name, id).ifEmpty { candidates(second, name, id) }
            if (c.size > 1) {
                val exact = c.filter { fullName(it).equals(name, ignoreCase = true) }
                c = if (exact.isNotEmpty()) exact else c.filter { id -> tagsOf(id).none { it.startsWith("VARIANT-ITEM:") } }.ifEmpty { c.take(1) }
            }
            return c
        }

        val sinVotes = HashMap<String, Int>()
        val models = LinkedHashMap<String, Int>()
        for (m in root.arr("models")) {
            val mname = m.str("model-name") ?: m.str("name")
            val baseId = findModel(mname, m.str("model-id"))
            if (baseId == null) { warn += "Skipped ${mname ?: "a model"}: not in the simulator's data."; continue }
            val base = data.models.getValue(baseId)

            val want = LinkedHashSet<String>()   // weapons and rules the export says the model carries
            val extraTokens = LinkedHashSet<String>()
            for (e in m.arr("equipment")) {
                val en = e.str("equipment-name"); val eid = e.str("equipment-id")
                if ((en ?: "").equals("Unarmed", true) || eid?.startsWith("eq_unarmed") == true) continue
                val type = e.str("equipment-type") ?: ""
                // a beast's own hide is listed as Armour in the export, while the entry carries it as its Armour statistic
                if (type == "armour" && base.armour > 0 && base.gear.none { g -> "ARMOUR" in tagsOf(g) }) continue
                val ids = resolve(en, eid, preferWeapon = type.contains("weapon") || type == "grenade")
                if (ids.isEmpty()) { warn += "${base.name}: '${en ?: eid}' is not in the simulator's data, left out."; continue }
                want += ids
            }
            for (u in m.arr("upgrades")) {
                val un = u.str("upgrade-name"); val uid = u.str("upgrade-id")
                val ids = resolve(un, uid, preferWeapon = false)
                if (ids.isEmpty()) { warn += "${base.name}: upgrade '${un ?: uid}' is not in the simulator's data, left out."; continue }
                extraTokens += ids
            }
            for (a in m.arr("abilities")) {
                val an = a.str("ability-name"); val aid = a.str("ability-id")
                val ids = candidates(ruleIdx, an, aid)
                // an ability that is part of the entry is already there; a chosen Goetic Power is not
                for (id in ids) {
                    val tags = tagsOf(id)
                    tags.firstOrNull { it.startsWith("VARIANT-ITEM:") }?.let { sinVotes.merge(it.removePrefix("VARIANT-ITEM:"), 1, Int::plus) }
                    if (id !in base.abilities && "POWER" in tags && "ABILITY-OF-VARIANT" !in tags && "SPECIAL-RULE" !in tags && "INNATE" !in tags) extraTokens += id
                }
            }
            (want + extraTokens).forEach { id -> tagsOf(id).firstOrNull { it.startsWith("VARIANT-ITEM:") }?.let { sinVotes.merge(it.removePrefix("VARIANT-ITEM:"), 1, Int::plus) } }

            // the kit as the builder writes it: items the entry does not carry are added, standard items the export does not list are removed
            val baseKit = (base.weapons + base.gear).distinct()
            val tokens = ArrayList<String>()
            for (id in want + extraTokens) if (id !in baseKit && id !in base.abilities) tokens += id
            if (!Rosters.fullyFixed(base)) for (id in baseKit) if (id !in want && !Rosters.isInnate(data, base, id)) tokens += "~$id"
            val key = (listOf(baseId) + tokens.distinct().sorted()).joinToString("+")
            models.merge(key, 1, Int::plus)
        }
        if (models.isEmpty()) return Result(null, warn + "No model of the export could be matched.")

        val variant = sinVotes.filterKeys { Variants.byId(it) != null }.maxByOrNull { it.value }?.key
            ?: Variants.all.firstOrNull { v -> (root.str("warband-name") ?: "").contains(v.id, ignoreCase = true) }?.id
        val roster = Roster(
            name = root.str("warband-name")?.takeIf { it.isNotBlank() } ?: "Trench Companion warband",
            models = models,
            budget = (root["ducat-rating"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }?.coerceAtLeast(Rosters.MIN_BUDGET) ?: Rosters.MIN_BUDGET,
            variant = variant,
            glory = (root["glory-rating"] as? JsonPrimitive)?.intOrNull ?: 0,
        )
        return Result(roster, warn)
    }
}
