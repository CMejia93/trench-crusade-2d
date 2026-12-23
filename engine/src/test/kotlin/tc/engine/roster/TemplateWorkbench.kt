package tc.engine.roster

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.jupiter.api.Assumptions.assumeTrue
import tc.engine.data.GameData
import tc.engine.sim.TestShared
import java.io.File
import kotlin.random.Random
import kotlin.test.Test

/**
 * BUILDER-16 T3/T4 (docs/plans/2026-12-12-warband-templates-and-faction-names.md, section D): the template generator. Never part of a suite: it runs only
 * when the environment variable TC_WORKBENCH is set (`TC_WORKBENCH=all` or a comma list of subfaction keys such as `Court,Court/wrath`).
 *
 * For each subfaction it reads its recipe from `tools/template-recipes.json` (kit and entries to favour or avoid, a label, a note), builds a pool of legal
 * loadouts per entry from [Rosters.options] and short random kit walks checked with [Rosters.validate], then searches warbands by simulated annealing for
 * each category (700 with no Glory, 800 with 6 Glory, 900 flexible: every swap from -5 to 5) and style (elite about 65% of the Field Strength, horde at
 * the Field Strength: 10 / 11 / 12, Rulebook p.52). A warband scores well when it has no ERROR, only "not simulated" warnings, spends 98-100% of its
 * ducats and all but at most 1 Glory, has the target size and carries the recipe's favoured kit. Output: `engine/build/workbench/generated.json` (the
 * template entries, ready to merge into templates.json) and `report.txt`, for a person to review against the synergy sheet.
 */
class TemplateWorkbench {
    private companion object { const val GUN_WORTH = 4.0 }

    private val data = TestShared.data

    class Recipe(val key: String, val faction: String, val variant: String?, val prefix: String, val label: String, val note: String,
                 val favour: Map<String, Double>, val avoid: List<String>, val require: Map<String, Int>, val slug: Map<String, String>, val names: Map<String, String>, val allowUnarmed: Boolean, val requireHorde: Map<String, Int>, val armoury: Map<String, Int>, val noArmoury: List<String>) {
        fun armouryFor(category: Int, style: String) = if ("$category-$style" in noArmoury) emptyMap() else armoury
    }

    private fun recipes(): List<Recipe> {
        var dir = File(".").absoluteFile
        while (!File(dir, "tools/template-recipes.json").exists()) dir = dir.parentFile
        val o = Json.parseToJsonElement(File(dir, "tools/template-recipes.json").readText()).jsonObject
        return o.getValue("subfactions").jsonObject.map { (k, v) ->
            val r = v.jsonObject
            fun s(n: String) = r[n]?.jsonPrimitive?.contentOrNull
            Recipe(k, k.substringBefore('/'), k.substringAfter('/', "").ifEmpty { null }, s("prefix")!!, s("label")!!, s("note") ?: "",
                r["favour"]?.jsonObject?.mapValues { it.value.jsonPrimitive.double }.orEmpty(),
                r["avoid"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                r["require"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty(),
                r["slug"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty(),
                r["names"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty(),
                r["allowUnarmed"]?.jsonPrimitive?.contentOrNull == "true",
                r["requireHorde"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty(),
                r["armoury"]?.jsonObject?.mapValues { it.value.jsonPrimitive.int }.orEmpty(),
                r["noArmoury"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty())
        }
    }

    /** What a model key "has", for the recipe's features: `id:entry`, `kw:KEYWORD`, `kit:item`, `tag:TAG` (a tag of an item it carries). */
    private fun features(key: String): Set<String> {
        val d = data.model(key)
        val out = HashSet<String>()
        out += "id:${d.id}"
        d.keywords.forEach { out += "kw:$it" }
        val bought = key.split('+').drop(1).filter { !it.startsWith("~") }.map { it.substringBefore('@').removePrefix("dup:") }
        for (i in (d.weapons + d.gear + d.abilities).distinct()) {
            out += "kit:$i"
            (data.weapons[i]?.tags ?: data.rules[i]?.tags).orEmpty().forEach { out += "tag:$it" }
        }
        bought.forEach { b -> out += "buy:$b"; (data.weapons[b]?.tags ?: data.rules[b]?.tags).orEmpty().forEach { out += "buytag:$it" } }
        return out
    }

    /** A part ending in '*' matches any feature that starts with it ("buy:restraining-muzzle*"). */
    private fun matches(f: Set<String>, pattern: String) = pattern.split('&').all { p -> if (p.endsWith("*")) f.any { it.startsWith(p.dropLast(1)) } else p in f }

    private fun pref(r: Recipe, key: String): Double {
        val f = features(Variants.granted(Variants.byId(r.variant), key))
        var s = 0.0
        for ((p, w) in r.favour) if (matches(f, p)) s += w
        for (p in r.avoid) if (matches(f, p)) s -= 50.0
        // kit must earn its place: stripping or doubling kit costs a little, gadgets nobody favours cost more than weapons, armour or powers
        val toks = key.split('+').drop(1)
        s -= toks.filter { it.startsWith("~") }.sumOf { t -> if ("ARMOUR" in data.rules[t.drop(1)]?.tags.orEmpty()) 1.5 else 0.7 } + 0.3 * toks.count { it.startsWith("dup:") }
        for (t in toks.filter { !it.startsWith("~") && !it.startsWith("dup:") }) {
            val id = t.substringBefore('@'); val tags = (data.weapons[id]?.tags ?: data.rules[id]?.tags).orEmpty()
            val favoured = r.favour.keys.any { p -> p.split('&').any { it == "buy:$id" || it == "kit:$id" || tags.any { tg -> it == "tag:$tg" } } }
            s += when { favoured -> 0.0; data.weapons[id] != null -> 0.2; "ARMOUR" in tags || "SHIELD" in tags -> 0.4; "POWER" in tags -> 0.3; else -> -0.6 }
        }
        // BUILDER-25: a gun that rolls to hit is worth what the model's own RANGED DICE make of it: its hit chance against a model with +0
        val shot = Variants.granted(Variants.byId(r.variant), key)
        val hit = tc.engine.dice.SuccessRoll.passChance(data.model(shot).ranged ?: 0).toDouble() / tc.engine.dice.SuccessRoll.passChance(0).toDouble()
        s += GUN_WORTH * (hit - 1) * hitRollGuns(data, shot).size
        return s
    }

    private fun errs(rr: Roster) = Rosters.validate(data, rr).filter { it.severity == Severity.ERROR && !it.text.startsWith("Over budget") && !it.text.startsWith("Over Glory budget") }
        .map { it.text.replace(Regex("[0-9]+"), "#") }.toSet()

    /** Legal loadouts of an entry in this subfaction: its standard kit and short random walks over the kit the Builder offers. */
    private fun loadouts(r: Recipe, id: String, rnd: Random): List<String> {
        val d = data.models.getValue(id)
        val start = id
        if (Rosters.fullyFixed(d)) return listOf(start)
        val probe = Roster("t", mapOf(start to 1), 5000, r.variant, 40)
        val base = errs(probe)
        val opts = runCatching { Rosters.options(data, probe, start) }.getOrElse { return listOf(start) }
        val cand = opts.filter { !it.has && (it.allowed || it.kind == Block.NOW) }.map { it.id }
        val out = LinkedHashSet<String>()
        fun ok(k: String) = runCatching { (errs(Roster("t", mapOf(k to 1), 5000, r.variant, 40)) - base).isEmpty() }.getOrDefault(false)
        if (ok(start)) out += start
        val bare = Rosters.bareKey(data, id)
        val removable = (d.weapons + d.gear).distinct().filter { it !in d.fixed && !Rosters.isInnate(data, d, it) }
        fun weight(item: String) = 1.0 + maxOf(0.0, r.favour.entries.filter { (p, _) -> p.split('&').any { it == "kit:$item" || it == "buy:$item" || ((data.weapons[item]?.tags ?: data.rules[item]?.tags).orEmpty().any { t -> it == "tag:$t" }) } }.sumOf { it.value })
        repeat(70) {
            var k = if (rnd.nextInt(4) == 0 && ok(bare)) bare else start
            val steps = 1 + rnd.nextInt(5)
            repeat(steps) {
                val next = if (removable.isNotEmpty() && rnd.nextInt(5) == 0) {
                    val item = removable.random(rnd)
                    val toks = k.split('+').drop(1).toMutableSet()
                    // a dual-purpose weapon goes with its Melee profile (Rulebook p.33): stripping one half alone makes a loadout the Builder cannot build
                    val pair = listOf(item) + data.weapons[item]?.tags.orEmpty().filter { it.startsWith("DUAL:") }.map { it.removePrefix("DUAL:") }.filter { it in d.weapons }
                    for (x in pair) if (x in toks) toks -= x else toks += "~$x"
                    (listOf(id) + toks.sorted()).joinToString("+")
                } else {
                    if (cand.isEmpty()) return@repeat
                    val tot = cand.sumOf { weight(it.substringBefore('@').removePrefix("dup:")) }
                    var x = rnd.nextDouble() * tot
                    var pick = cand.last()
                    for (c in cand) { x -= weight(c.substringBefore('@').removePrefix("dup:")); if (x <= 0) { pick = c; break } }
                    runCatching { Rosters.withKit(data, k, pick) }.getOrNull() ?: return@repeat
                }
                val toks = next.split('+')
                val odd = toks.any { it.startsWith("dup:") && "~" + it.removePrefix("dup:") in toks }
                if (next != k && !odd && runCatching { data.model(next) }.isSuccess && ok(next)) { k = next; out += k }
            }
        }
        return out.toList()
    }

    class Result(val models: Map<String, Int>, val score: Double, val cost: Int, val budget: Int, val glory: Int, val gloryAllowed: Int, val swap: Int, val warnings: List<String>, val misplaced: Int)

    private fun allowedWarning(t: String) = "not simulated" in t || "not fully simulated" in t || "no effect in the simulator" in t

    private fun search(r: Recipe, pool: Map<String, List<Pair<String, Double>>>, leaders: List<String>, ducats: Int, glory: Int, style: String, target: Int, rnd: Random, iters: Int, armoury: Map<String, Int>): Result {
        val v = Variants.byId(r.variant)
        val budget = ducats + (v?.budgetAdjust ?: 0)
        val gAllowed = glory + (v?.gloryBonus ?: 0)
        val allKeys = pool.flatMap { (_, l) -> l }
        val prefOf = allKeys.toMap()
        val featOf = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()
        // BUILDER-19: a model stripped of its only Melee Weapon cannot make a Melee Attack at all (Rulebook p.21), and one whose entry starts bare and bought no weapon only walks
        val unarmed = if (r.allowUnarmed) emptySet() else allKeys.map { it.first }.filter { strippedOfMelee(data, it) || weaponless(data, it, r.variant) }.toSet()
        val costOf = allKeys.associate { it.first to Rosters.cost(data, Roster("c", mapOf(it.first to 1), 0, r.variant)) }
        fun score(m: Map<String, Int>): Pair<Double, List<String>> {
            if (m.isEmpty()) return 1e9 to emptyList()
            val ro = Roster("w", m, ducats, r.variant, glory, armoury)
            val probs = runCatching { Rosters.validate(data, ro) }.getOrElse { return 1e9 to emptyList() }
            var s = 0.0
            val e = probs.count { it.severity == Severity.ERROR && !it.text.startsWith("Over budget") && !it.text.startsWith("Over Glory budget") }
            s += 1000.0 * e
            val warns = probs.filter { it.severity == Severity.WARNING }.map { it.text }
            s += warns.sumOf { if (allowedWarning(it) || (!Rosters.leaderEntryAvailable(data, r.faction, v) && it.startsWith("No LEADER"))) 40.0 else 300.0 }
            // entry limits broken by several copies count once in the error list: weigh every copy over the limit
            for ((id, n) in m.entries.groupBy({ it.key.substringBefore('+') }, { it.value }).mapValues { it.value.sum() }) {
                val max = v?.max?.get(id) ?: data.models[id]?.max ?: continue
                if (n > max) s += 400.0 * (n - max)
            }
            val c = Rosters.cost(data, ro)
            if (c > budget) s += 1000 + (c - budget) * 5.0 else {
                val gap = budget - c; val tol = budget * 0.02
                s += if (gap <= tol) gap * 0.5 else 10 + (gap - tol) * 3.0
            }
            val gs = Rosters.gloryCost(data, ro)
            if (gs > gAllowed) s += 1000 + (gs - gAllowed) * 50.0 else { val gap = gAllowed - gs; s += if (gap <= 1) gap * 2.0 else 20 + (gap - 1) * 30.0 }
            val n = m.values.sum()
            s += if (style == "horde") Math.abs(n - target) * 100.0 else (if (n > target) (n - target) * 70.0 else if (n < target - 2) (target - 2 - n) * 12.0 else 0.0)
            for ((k, cnt) in m) s -= cnt * (prefOf[k] ?: 0.0) * (if (style == "horde") 2.0 else 4.0)
            s += 300.0 * m.entries.sumOf { if (it.key in unarmed) it.value else 0 }
            // the recipe's musts: at least so many models with a feature (two models with a bought Goetic Spell to spend the Sin Markers)
            for ((p, need) in if (style == "horde") r.require + r.requireHorde else r.require) { val have = m.entries.filter { matches(featOf.getOrPut(it.key) { features(Variants.granted(v, it.key)) }, p) }.sumOf { it.value }; if (have < need) s += 250.0 * (need - have) }
            return s to warns
        }
        var best: Map<String, Int> = emptyMap(); var bestS = 1e18; var bestW = emptyList<String>()
        repeat(3) { restart ->
            var cur = HashMap<String, Int>()
            leaders.firstOrNull()?.let { l -> pool[l]?.maxByOrNull { it.second + rnd.nextDouble() }?.let { cur[it.first] = 1 } }
            // fill to about the target size with random favoured loadouts
            var guard = 0
            while (cur.values.sum() < target && guard++ < 200) {
                val e = pool.keys.random(rnd)
                val max = v?.max?.get(e) ?: data.models[e]?.max ?: 99
                if (cur.entries.filter { it.key.substringBefore('+') == e }.sumOf { it.value } >= max) continue
                val k = pool.getValue(e).maxByOrNull { it.second + rnd.nextDouble() * 4 - (if (style == "horde") (costOf[it.first] ?: 0) / 15.0 else 0.0) }!!.first
                cur[k] = (cur[k] ?: 0) + 1
                if (Rosters.cost(data, Roster("w", cur, ducats, r.variant, armoury = armoury)) > budget) { cur[k] = cur[k]!! - 1; if (cur[k] == 0) cur.remove(k); break }
            }
            var (cs, cw) = score(cur)
            for (i in 0 until iters) {
                val temp = 60.0 * Math.pow(0.002, i.toDouble() / iters)
                val nx = HashMap(cur)
                fun dec(k: String) { val n = nx[k] ?: return; if (n <= 1) nx.remove(k) else nx[k] = n - 1 }
                fun inc(k: String) { nx[k] = (nx[k] ?: 0) + 1 }
                // a horde looks for cheap bodies: any entry, its loadouts weighed by price; an elite list for the favoured loadouts
                fun pickKey(): String = if (style == "horde") pool.getValue(pool.keys.random(rnd)).maxByOrNull { it.second * 2 - (costOf[it.first] ?: 0) / 15.0 + rnd.nextDouble() * 4 }!!.first
                    else if (rnd.nextInt(3) == 0) allKeys.random(rnd).first else allKeys.maxByOrNull { it.second + rnd.nextDouble() * 8 }!!.first
                val have = nx.keys.toList()
                when (rnd.nextInt(if (style == "horde") 7 else 5)) {
                    5, 6 -> if (have.isNotEmpty()) { dec(have.maxByOrNull { (costOf[it] ?: 0) + rnd.nextDouble() * 30 }!!); inc(pickKey()); if (rnd.nextBoolean()) inc(pickKey()) }
                    0 -> inc(pickKey())
                    1 -> if (have.isNotEmpty()) dec(have.random(rnd))
                    2 -> if (have.isNotEmpty()) { val k = have.random(rnd); val e = k.substringBefore('+'); val alt = pool[e]?.random(rnd)?.first; if (alt != null) { dec(k); inc(alt) } }
                    else -> if (have.isNotEmpty()) { dec(have.random(rnd)); inc(pickKey()) }
                }
                if (nx.isEmpty()) continue
                val (ns, nw) = score(nx)
                if (ns <= cs || rnd.nextDouble() < Math.exp((cs - ns) / temp)) { cur = nx; cs = ns; cw = nw }
                if (cs < bestS) { best = HashMap(cur); bestS = cs; bestW = cw }
            }
        }
        val ro = Roster("w", best, ducats, r.variant, glory, armoury)
        return Result(best, bestS, Rosters.cost(data, ro), budget, Rosters.gloryCost(data, ro), gAllowed, 0, bestW, misplacedGuns(data, ro).size)
    }

    @Test fun generate() {
        val want = System.getProperty("tc.workbench") ?: System.getenv("TC_WORKBENCH")
        assumeTrue(want != null, "set TC_WORKBENCH to run the template workbench")
        val only = if (want == "all") null else want!!.split(',').map { it.trim() }.toSet()
        val iters = (System.getProperty("tc.workbenchIters") ?: System.getenv("TC_WORKBENCH_ITERS"))?.toIntOrNull() ?: 2500
        val ids = System.getProperty("tc.templateOnly")?.split(',')?.map { it.trim() }?.toSet()   // -PtemplateOnly=id,id: make only these lists
        val existing = Templates.all(data)
        val out = File("build/workbench").also { it.mkdirs() }
        val results = java.util.concurrent.ConcurrentHashMap<String, List<Pair<String, String>>>()
        recipes().filter { only == null || it.key in only }.parallelStream().forEach { r ->
            val rnd = Random(r.key.hashCode().toLong())
            val v = Variants.byId(r.variant)
            val entries = data.models.values.filter { it.faction == r.faction && it.key == it.id && Rosters.variantAllows(v, it.id) && it.id !in Rosters.KIT_ENTRIES }
                .filter { e -> r.avoid.none { matches(setOf("id:${e.id}"), it) } }
            val pool = entries.associate { e -> e.id to loadouts(r, e.id, rnd).map { it to pref(r, it) } }.filterValues { it.isNotEmpty() }
            val leaders = entries.filter { "LEADER" in it.keywords }.sortedByDescending { pref(r, it.id) }.map { it.id }
            val lines = ArrayList<Pair<String, String>>()
            for (cat in Templates.CATEGORIES) for (style in listOf("elite", "horde")) {
                val id = listOfNotNull(r.prefix, r.variant, "$cat", style, r.slug[style] ?: (r.names[style] ?: style).lowercase().split(' ').drop(1).filter { it != style }.joinToString("-").replace(Regex("[^a-z0-9-]"), "").ifEmpty { style }).joinToString("-")
                if (ids != null && id !in ids) continue
                // the hand-made and printed lists keep their slot; a generated one (same id) is made again
                if (existing.any { it.faction == r.faction && it.variant == r.variant && it.category == cat && it.style == style && it.id != id }) continue
                val fs = mapOf(700 to 10, 800 to 11, 900 to 12).getValue(cat)
                val target = if (style == "horde") fs else Math.round(fs * 0.65).toInt()
                val armoury = r.armouryFor(cat, style)
                val tries = if (cat == 900) (-5..5).toList() else listOf(0)
                var best: Result? = null
                fun fits(x: Result) = x.score < 900 && x.cost <= x.budget && x.cost * 100 >= x.budget * 98 && x.glory <= x.gloryAllowed && x.glory >= x.gloryAllowed - 1 && x.misplaced == 0
                var round = 0
                while (round++ < 3 && best?.let { fits(it) } != true) for (sw in tries) {
                    val ducats = if (cat == 900) 900 + 30 * sw else cat
                    val glory = when (cat) { 700 -> 0; 800 -> 6; else -> 8 - sw }
                    val res = search(r, pool, leaders, ducats, glory, style, target, rnd, (if (cat == 900) iters / 2 else iters) * (if (style == "horde") 2 else 1), armoury)
                    val cand = Result(res.models, res.score, res.cost, res.budget, res.glory, res.gloryAllowed, sw, res.warnings, res.misplaced)
                    if (best == null || (fits(cand) && !fits(best)) || (fits(cand) == fits(best) && res.score < best.score)) best = Result(res.models, res.score, res.cost, res.budget, res.glory, res.gloryAllowed, sw, res.warnings, res.misplaced)
                }
                val b = best!!
                val name = "${r.names[style] ?: (r.label + " " + style)} $cat"
                val ns = b.warnings.filter { allowedWarning(it) }.map { it.substringAfter(": ").substringBefore(" is not").substringBefore(" has no effect").removePrefix("not simulated - ") }.distinct()
                val note = (r.note + (if (style == "elite") " Elite: few, well-kitted models." else " Horde: as many bodies as the Field Strength allows.") +
                    (if (ns.isNotEmpty()) " Not simulated: ${ns.joinToString("; ")}." else "")).trim()
                val sb = StringBuilder()
                sb.append("{\"id\":${q(id)},\"name\":${q(name)},\"faction\":${q(r.faction)},\"variant\":${r.variant?.let { q(it) } ?: "null"},\"category\":$cat,\"swap\":${b.swap},\"style\":${q(style)},\"models\":[")
                sb.append(b.models.entries.sortedBy { data.models.keys.indexOf(it.key.substringBefore('+')) }.joinToString(",") { "{\"key\":${q(it.key)},\"n\":${it.value}}" })
                sb.append("]" + (if (armoury.isEmpty()) "" else ",\"armoury\":{" + armoury.entries.joinToString(",") { "${q(it.key)}:${it.value}" } + "}") + ",\"note\":${q(note)},\"source\":\"built\"}")
                val rep = (if (fits(b)) "" else "BAD ") + "$id | ${b.cost}/${b.budget} ducats | ${b.glory}/${b.gloryAllowed} glory | ${b.models.values.sum()} models (target $target) | score ${"%.1f".format(b.score)}\n" +
                    b.models.entries.joinToString("\n") { "    ${it.value} x ${it.key}" } + armoury.entries.joinToString("") { "\n    ${it.value} x ${it.key} (Armoury)" } + "\n" + b.warnings.joinToString("\n") { "    ! $it" }
                lines += sb.toString() to rep
            }
            results[r.key] = lines
            println("workbench: ${r.key} done")
        }
        val all = results.toSortedMap().values.flatten()
        File(out, "generated.json").writeText("[\n" + all.joinToString(",\n") { it.first } + "\n]\n")
        File(out, "report.txt").writeText(all.joinToString("\n") { it.second } + "\n")
    }

    /**
     * The template report (plan section E): one line per template with its ducats, Glory, size, the models that gave up their only Melee Weapon and its
     * wins, draws and losses in [games] seeded games against the New Antioch horde template of its category. BUILDER-19: the template plays as side A and as
     * side B in turn (and from each table edge with each), so no side or placement bias is counted as strength. Runs only with -PtemplateReport=N (N games;
     * or TC_TEMPLATE_REPORT); writes docs/template-report-v1.1.md, and one line per template to engine/build/template-report-progress.log as it goes.
     * -PtemplateOnly=id,id (or `all`) plays only those and writes engine/build/template-report-only.md instead; N = 0 plays nothing (the counts alone).
     */
    @Test fun report() {
        val want = System.getProperty("tc.templateReport") ?: System.getenv("TC_TEMPLATE_REPORT")
        assumeTrue(want != null, "run with -PtemplateReport=N (or TC_TEMPLATE_REPORT) to write the template report")
        val games = want!!.toIntOrNull() ?: 10
        val only = System.getProperty("tc.templateOnly")?.split(',')?.map { it.trim() }
        val every = Templates.all(data)
        val all = if (only == null || only == listOf("all")) every else every.filter { it.id in only }
        var dir = File(".").absoluteFile
        while (!File(dir, "tools/template-recipes.json").exists()) dir = dir.parentFile
        val out = File(dir, if (only == null) "docs/template-report-v1.1.md" else "engine/build/template-report-only.md")
        val sb = StringBuilder("# Template report (V1.1)\n\nBUILDER-16, BUILDER-19. Generated by `TemplateWorkbench.report` (-PtemplateReport=$games): each template's ducats and Glory spent, its size, how many of its models gave up " +
            "their only Melee Weapon, and its wins, draws and losses in $games seeded games against the New Antioch horde template of the same category (Skirmish, balanced AI on both sides, sides alternating). A sanity check, not a balance tool.\n\n" +
            "| Template | Category | Style | Ducats | Glory | Models | No melee | W-D-L vs reference |\n|---|---|---|---|---|---|---|---|\n")
        val progress = File(dir, "engine/build/template-report-progress.log")
        progress.parentFile.mkdirs()
        progress.writeText("start ${java.time.LocalTime.now().withNano(0)}: ${all.size} templates x $games games\n")
        for ((n, t) in all.withIndex()) {
            val r = t.roster()
            val ref = every.first { it.faction == "New Antioch" && it.variant == null && it.category == t.category && it.style == "horde" }
            val a = Rosters.warband(data, r, "A"); val b = Rosters.warband(data, ref.roster(), "B")
            // playOne swaps the table edges on odd games, so the seats swap every second game: all four combinations
            val res = (0 until games).toList().parallelStream().map { i ->
                val asB = i / 2 % 2 == 1
                val w = (if (asB) tc.engine.sim.Simulator.playOne(data, TestShared.cache, b, a, 11L, i) else tc.engine.sim.Simulator.playOne(data, TestShared.cache, a, b, 11L, i)).winner
                if (w < 0) 0 else if ((w == 1) == asB) 1 else -1
            }.toList()
            val wdl = "${res.count { it == 1 }}-${res.count { it == 0 }}-${res.count { it == -1 }}"
            val v = Variants.byId(t.variant)
            sb.append("| ${t.id} | ${t.category}${if (t.category == 900) " (${t.ducats}/${t.glory})" else ""} | ${t.style} | ${Rosters.cost(data, r)}/${r.budget + (v?.budgetAdjust ?: 0)} | " +
                "${Rosters.gloryCost(data, r)}/${r.glory + (v?.gloryBonus ?: 0)} | ${r.size} | ${t.models.entries.sumOf { (k, c) -> if (strippedOfMelee(data, k)) c else 0 }} | $wdl |\n")
            progress.appendText("${java.time.LocalTime.now().withNano(0)} ${n + 1}/${all.size} ${t.id} $wdl\n")
            out.writeText(sb.toString())  // after each template, so a cut-off run keeps what it did
        }
        progress.appendText("done ${java.time.LocalTime.now().withNano(0)}\n")
        out.writeText(sb.toString())
    }

    private fun q(s: String) = kotlinx.serialization.json.JsonPrimitive(s).toString()
}

/**
 * BUILDER-19: [key] gave up the only weapon its entry could make a Melee Attack with ("In order to make a Melee Attack, a model must have a Melee Weapon",
 * Rulebook p.21; a PISTOL also strikes, p.27). An entry that starts without one is not counted.
 */
internal fun strippedOfMelee(data: GameData, key: String): Boolean {
    fun fights(k: String): Boolean {
        val d = data.model(k)
        return d.melee != null && data.weaponsOf(d).any { it.kind == tc.engine.data.WeaponKind.MELEE || (d.ranged != null && "PISTOL" in it.tags) }
    }
    return !fights(key) && fights(key.substringBefore('+'))
}

/** BUILDER-19: [key] has no weapon of any kind though its entry may buy one (an entry with a fixed kit, like the Ammo Monk, is not counted). */
internal fun weaponless(data: GameData, key: String, variant: String?) =
    data.weaponsOf(data.model(Variants.granted(Variants.byId(variant), key))).isEmpty() && !Rosters.fullyFixed(data.models.getValue(key.substringBefore('+')))

/** BUILDER-25: the guns [key] bought or carries that roll to hit: Ranged Weapons that are neither Grenades nor always hit (FLAMETHROWER). */
internal fun hitRollGuns(data: GameData, key: String): List<String> =
    data.weaponsOf(data.model(key)).filter { w -> isGun(w) && w.effects.none { it.stat == tc.engine.data.Stat.AUTO_HIT } }.map { it.id }

private fun isGun(w: tc.engine.data.WeaponDef) = w.kind == tc.engine.data.WeaponKind.RANGED && "GRENADE" !in w.tags && "INNATE" !in w.tags

/**
 * BUILDER-25: the guns in [roster] that roll to hit, sit on a model with negative RANGED DICE, and could be handed to a model of the same warband with
 * better dice and no gun of its own. A hand-over counts when the warband has no error it did not have before ([Rosters.validate]). One line for each gun.
 */
internal fun misplacedGuns(data: GameData, roster: Roster): List<String> {
    fun dice(k: String) = data.model(k).ranged ?: -99
    fun errors(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }.toSet()
    val before = errors(roster)
    val out = ArrayList<String>()
    for (poor in roster.models.keys.filter { dice(it) in -9..-1 }) for (gun in hitRollGuns(data, poor)) {
        val token = poor.split('+').drop(1).firstOrNull { it.substringBefore('@') == gun } ?: continue   // a fixed gun cannot be handed over
        val left = poor.split('+').filter { it != token }.joinToString("+")
        val taker = roster.models.keys.filter { dice(it) > dice(poor) && data.weaponsOf(data.model(it)).none(::isGun) }.firstOrNull { k ->
            val armed = runCatching { Rosters.withKit(data, k, token) }.getOrNull() ?: return@firstOrNull false
            val m = LinkedHashMap(roster.models)
            for (x in listOf(poor, k)) if (m.getValue(x) == 1) m.remove(x) else m[x] = m.getValue(x) - 1
            for (x in listOf(left, armed)) m[x] = (m[x] ?: 0) + 1
            runCatching { (errors(roster.copy(models = m)) - before).isEmpty() }.getOrDefault(false)
        }
        if (taker != null) out += "$poor: $gun could go to $taker"
    }
    return out
}
