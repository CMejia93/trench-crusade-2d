package tc.engine

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.platform.HashMap
import tc.engine.platform.HashSet
import tc.engine.platform.PriorityQueue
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
    val r = SeededRng(9)
    val map = HashMap<Pos, Int>(); val set = HashSet<String>()
    repeat(400) { val p = Pos(r.nextInt(48), r.nextInt(48)); map[p] = it; set.add("k${r.nextInt(900)}"); if (it % 5 == 0) { map.remove(map.keys.first()); set.remove(set.first()) } }
    out += "map " + map.entries.joinToString { "${it.key.x}/${it.key.y}=${it.value}" }
    out += "set " + set.joinToString()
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
