package tc.engine.roster

import tc.engine.i18n.Tr

/**
 * BUILD-1 C2: the models of a warband that make up its Force, the ones that play a game (Rulebook pp.51-52): at most [ducats] of Cost and [models] models, both
 * after any halving ([halvedDucats], [halvedModels]). A scenario can ask for as many ELITE models as fit ([eliteFirst], Hunt for Heroes, p.80).
 */
class ForcePick(val all: List<Candidate>, val ducats: Int, val models: Int, val eliteFirst: Boolean = false) {
    /** One model of the warband. [cost]: what it counts for against the Threshold Value; [worth]: how good it is, for [auto]. [out]: why it cannot play this game. */
    class Candidate(val id: Int, val cost: Int, val worth: Int, val elite: Boolean = false, val leader: Boolean = false, val out: String? = null)

    private val able = all.filter { it.out == null }

    /** The most ELITE models a legal Force can have: the cheapest first. */
    val mostElites: Int by lazy {
        var left = ducats; var n = 0
        for (c in able.filter { it.elite }.sortedBy { it.cost }) { if (n >= models || c.cost > left) break; left -= c.cost; n++ }
        n
    }

    fun cost(pick: Collection<Int>) = all.filter { it.id in pick }.sumOf { it.cost }

    /** Why [pick] cannot be the Force; empty when it can. */
    fun problems(pick: Collection<Int>): List<String> {
        val who = all.filter { it.id in pick }
        val out = ArrayList<String>()
        if (who.isEmpty()) out += Tr.t("force.empty")
        who.mapNotNullTo(out) { it.out }
        if (who.sumOf { it.cost } > ducats) out += Tr.t("force.over_ducats", "cost" to who.sumOf { it.cost }, "max" to ducats)
        if (who.size > models) out += Tr.t("force.over_models", "n" to who.size, "max" to models)
        if (eliteFirst && who.count { it.elite } < mostElites) out += Tr.t("force.elites_first", "n" to mostElites)
        return out
    }

    /** A legal Force: the LEADER if it fits, as many ELITE models as the scenario asks for, then the best worth the limits allow. Empty only when nobody can play. */
    fun auto(): List<Int> {
        if (able.isEmpty() || models <= 0) return emptyList()
        if (able.size <= models && able.sumOf { it.cost } <= ducats) return able.map { it.id }
        // the best worth for every number of models and ducats
        val leader = able.filter { it.leader }.maxByOrNull { it.worth }
        fun gain(c: Candidate) = c.worth + 1 + (if (c === leader) 100_000 else 0) + (if (eliteFirst && c.elite) 1_000_000 else 0)
        val most = minOf(models, able.size); val cap = maxOf(0, ducats)
        val best = Array(most + 1) { n -> IntArray(cap + 1) { if (n == 0) 0 else -1 } }
        val took = Array(able.size) { Array(most + 1) { BooleanArray(cap + 1) } }
        for ((i, c) in able.withIndex()) for (n in most downTo 1) for (d in cap downTo c.cost) {
            val before = best[n - 1][d - c.cost]
            if (before >= 0 && before + gain(c) > best[n][d]) { best[n][d] = before + gain(c); took[i][n][d] = true }
        }
        var n = (0..most).maxBy { best[it][cap] }; var d = cap
        val out = ArrayList<Int>()
        for (i in able.indices.reversed()) if (n > 0 && took[i][n][d]) { out += able[i].id; n--; d -= able[i].cost }
        return all.map { it.id }.filter { it in out }
    }

    companion object {
        /** Trench Warfare, From Below (Rulebook pp.82, 90): a side halves its ducats or its models, rounded up (p.15). */
        fun halvedDucats(all: List<Candidate>, ducats: Int, models: Int, eliteFirst: Boolean = false) = ForcePick(all, (ducats + 1) / 2, models, eliteFirst)
        fun halvedModels(all: List<Candidate>, ducats: Int, models: Int, eliteFirst: Boolean = false) = ForcePick(all, ducats, (models + 1) / 2, eliteFirst)
    }
}
