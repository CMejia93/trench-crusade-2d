package tc.engine

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.Math
import tc.engine.platform.PriorityQueue
import tc.engine.platform.copyOfMap
import tc.engine.platform.copyOfSet
import tc.engine.platform.formatted
import tc.engine.platform.nfd
import tc.engine.platform.sha256
import tc.engine.sim.OddsCache
import tc.engine.sim.Pos
import tc.engine.sim.Simulator
import tc.engine.sim.Warband

/**
 * BUILD-22: what must come out the same on the JVM and in the browser, one line each. The JVM writes them to a file (ParityLines.kt, the Gradle task
 * `parityLines`) and WasmSmokeTest compares, so nothing here has to be updated when a rule or the AI changes.
 */
fun parityLines(): List<String> {
    val out = ArrayList<String>()
    for (seed in listOf(0L, 1L, 42L, -7L, Long.MAX_VALUE)) { val r = SeededRng(seed); out += "rng $seed " + (1..200).joinToString(",") { r.nextInt(if (it % 3 == 0) 6 else it * 7919).toString() } }
    for (x in listOf(0.0, 0.05, 0.25, 1.005, 2.5, 33.35, 99.95, -0.04, 1234567.891, 1e-7, 3e9)) out += "format " + "%.1f %.2f %.0f %+.1f %6.1f".formatted(x, x, x, x, x)
    out += "format " + "%d %+d %3d %-5s| %s %%".formatted(7, 7, 7, "ab", "c")
    out += "sha256 " + sha256("trench \u00e9".encodeToByteArray()).joinToString(",")
    out += "nfd " + nfd("\u00e1\u00f1\u00fc").map { it.code }
    out += "pow " + (0..36).joinToString(",") { n -> (0..8).joinToString("/") { Math.pow(n / 36.0, it.toDouble()).toRawBits().toString() } }   // SIM-56
    val r = SeededRng(9)
    val map = HashMap<Pos, Int>(); val set = HashSet<String>()
    repeat(400) { val p = Pos(r.nextInt(48), r.nextInt(48)); map[p] = it; set.add("k${r.nextInt(900)}"); if (it % 5 == 0) { map.remove(map.keys.first()); set.remove(set.first()) } }
    out += "map " + map.entries.joinToString { "${it.key.x}/${it.key.y}=${it.value}" }
    out += "set " + set.joinToString()
    out += mapWalks()
    val q = PriorityQueue<Pos>(compareBy { it.x }); repeat(200) { q.add(Pos(r.nextInt(5), it)); if (it % 4 == 0) q.poll() }
    out += "queue " + generateSequence { q.poll() }.joinToString { "${it.x}/${it.y}" }
    val data = GameData.loadBundled(); val cache = OddsCache(data)
    val a = Warband("a", listOf("yuzbasi", "janissary", "sultanate-sapper+explosive-charges", "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher"))
    val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "silahdar+explosive-charges", "janissary", "azeb-skirmisher", "azeb-skirmisher"))
    for (seed in 1L..3L) {
        val log = ArrayList<String>(); val g = Simulator.playOne(data, cache, a, b, seed, log = log)
        out += "game $seed winner=${g.winner} turns=${g.turns} lines=${log.size} hash=${log.joinToString("\n").hashCode()}"
    }
    return out
}

/**
 * SIM-55: the order of maps with many entries in one bucket, such as the cells of a diagonal: `Pos` hashes as 31x + y. Left out, because Java's own order
 * is not settled there: two cells with the same hash, as (x, y) and (x + 1, y - 31), in one bucket (so routes stay within 30 rows), and `putAll`
 * of exactly 3, 6, 12, 24... entries on a map that never held any (Java 19 changed it; [copyOfMap] is the same on every Java).
 */
private fun mapWalks(): List<String> {
    val out = ArrayList<String>(); val r = SeededRng(55)
    fun walked(cells: Collection<Pos>) = cells.joinToString(" ") { "${it.x}/${it.y}" }
    fun route(): List<Pos> {
        var x = r.nextInt(48); var y = r.nextInt(30); val dx = r.nextInt(3) - 1; val dy = r.nextInt(3) - 1
        return List(2 + r.nextInt(47)) {
            val turn = r.nextInt(5) == 0
            x = (x + if (turn) r.nextInt(3) - 1 else dx).coerceIn(0, 47); y = (y + if (turn) r.nextInt(3) - 1 else dy).coerceIn(0, 29); Pos(x, y)
        }
    }
    for (n in 8..48) for ((name, cells) in listOf("down" to List(n) { Pos(it, it) }, "up" to List(n) { Pos(it, 47 - it) })) {
        val map = HashMap<Pos, Int>(); cells.forEachIndexed { i, p -> map[p] = i }
        out += "diagonal $name $n map " + walked(map.keys)
        out += "diagonal $name $n set " + walked(HashSet<Pos>().also { it.addAll(cells.reversed()) })
    }
    out += "routes " + (1..500).joinToString(",") { walked(HashSet<Pos>().also { it.addAll(route()) }).hashCode().toString() }
    // many cells in few buckets, put in and taken out in turn, some through the iterator
    for (step in listOf(16, 32, 64, 128)) for (round in 1..25) {
        val map = HashMap<Pos, Int>(64); val pool = List(60) { Pos(0, it * step + r.nextInt(2)) }; val seen = ArrayList<Int>()
        repeat(300) {
            val p = pool[r.nextInt(pool.size)]
            when (r.nextInt(if (it / 50 % 2 == 0) 5 else 12)) {
                in 0..3 -> map[p] = it
                4 -> { val i = map.entries.iterator(); repeat(r.nextInt(map.size + 1)) { i.next(); if (r.nextInt(4) == 0) i.remove() } }
                else -> map.remove(p)
            }
            seen += walked(map.keys).hashCode()
        }
        out += "removals $step $round $seen"
    }
    for (n in listOf(1, 2, 3, 11, 12, 13, 24, 25, 96, 100)) {
        val cells = HashMap<Pos, Int>(); while (cells.size < n) cells[Pos(r.nextInt(48), r.nextInt(30))] = cells.size
        val line = HashMap<Pos, Int>(); for (i in 0 until n) line[Pos(i, i % 30)] = i
        for ((name, m) in listOf("cells" to cells, "line" to line)) {
            out += "copy $name $n " + walked(copyOfMap(m).keys)
            if (n % 3 != 0) out += "copy $name $n put in a new map " + walked(HashMap<Pos, Int>().also { it.putAll(m) }.keys)
            if (n % 3 != 0) out += "copy $name $n put in a map for 40 " + walked(HashMap<Pos, Int>(40).also { it.putAll(m) }.keys)
            out += "copy $name $n put in a used map " + walked(HashMap<Pos, Int>().also { it[Pos(47, 47)] = 0; it.putAll(m) }.keys)
            out += "copy $name $n set " + walked(copyOfSet(m.keys))
            for (keep in listOf(true, false)) for (few in listOf(true, false)) {
                val some = cells.keys.filterIndexed { i, _ -> i % 3 == 0 } + if (few) emptyList() else List(200) { Pos(60, it) }
                out += "copy $name $n $keep $few " + walked(copyOfSet(m.keys).also { if (keep) it.retainAll(some) else it.removeAll(some) })
            }
        }
    }
    out += "empty copy " + walked(copyOfMap(HashMap<Pos, Int>()).also { for (i in 0..9) it[Pos(i, i)] = i }.keys)
    return out
}
