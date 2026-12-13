package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test

/** PROBE (not committed): every item a faction's or variant's list sells that no model of it is offered (or offered only locked as INNATE) in a bare warband. */
class SoldProbeTest {
    private val data = GameData.loadBundled()
    private fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()

    @Test fun probe() {
        val out = StringBuilder()
        val factions = data.models.values.map { it.faction }.distinct()
        val cands = Rosters.candidates(data)
        for (f in factions) {
            val tag = Rosters.factionTag(f)
            for (v in listOf<Variant?>(null) + Variants.all.filter { it.faction == f }) {
                val sold = cands.filter { id -> val t = tags(id)
                    "ARMOURY:$tag" in t || "OPTION:$tag" in t || (v != null && "VARIANT-ITEM:${v.id}" in t) || (v != null && id in v.extraKit) ||
                        (f == "Court" && "POWER" in t && t.any { it.startsWith("WHO:") } && t.none { it.startsWith("VARIANT-ITEM:") }) }
                    .filter { id -> v == null || id !in v.forbiddenKit }.filter { id -> val vi = tags(id).filter { it.startsWith("VARIANT-ITEM:") }; vi.isEmpty() || "ARMOURY:$tag" in tags(id) || vi.any { it == "VARIANT-ITEM:${v?.id}" } }
                val ownOther = Variants.all.filter { it.id != v?.id }.flatMap { it.own }.toSet() - (v?.own ?: emptySet())
                val models = data.models.values.filter { it.faction == f && !Rosters.fullyFixed(it) && it.id !in Rosters.KIT_ENTRIES && it.id !in ownOther && it.id !in (v?.forbidden ?: emptySet()) }
                val reasons = HashMap<String, MutableSet<String>>()
                val ok = HashSet<String>()
                for (m in models) {
                    val key = Rosters.bareKey(data, m.id)
                    val r = Roster("p", mapOf(key to 1), 100000, v?.id, 1000)
                    for (o in Rosters.options(data, r, key)) {
                        if (o.id !in sold) continue
                        val locked = !o.has && Rosters.isInnate(data, m, o.id)
                        if ((o.allowed && !locked) || o.has) ok += o.id
                        else reasons.getOrPut(o.id) { sortedSetOf() } += "${m.id}: ${if (locked) "LOCKED as INNATE" else o.reason}"
                    }
                }
                for (id in sold.filter { it !in ok }) {
                    val t = tags(id)
                    val needs = t.filter { it.startsWith("NEEDS") || it.startsWith("REQ") }.joinToString(",")
                    out.appendLine("$f | ${v?.id ?: "-"} | $id | ${data.itemCost(f, id)}d ${data.itemGlory(f, id)}g | $needs | ${reasons[id]?.joinToString(" ; ") ?: "never listed"}")
                }
            }
        }
        java.io.File("build/sold-probe.txt").writeText(out.toString())
    }
}
