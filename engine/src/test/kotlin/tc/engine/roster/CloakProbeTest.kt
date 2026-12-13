package tc.engine.roster
import tc.engine.data.GameData
import kotlin.test.Test
class CloakProbeTest {
    private val data = GameData.loadBundled()
    @Test fun probe() {
        val sb = StringBuilder()
        val keys = listOf("praetor", "hell-knight", "desecrated-saint").map { Rosters.bareKey(data, it) }
        val r = Roster("p", keys.associateWith { 1 } + mapOf(Rosters.bareKey(data, "yoke-fiend") to 2), 700, "pride", 0)
        for (k in keys) {
            val o = Rosters.options(data, r, k).filter { it.id.contains("cloak") || it.id.contains("glorious") || it.id.contains("troop") }
            sb.appendLine("$k -> $o")
            sb.appendLine("  withKit=" + Rosters.withKit(data, k, "cloak-of-the-morningstar"))
        }
        val r2 = r.copy(glory = 10)
        for (k in keys) sb.appendLine("glory10 $k -> " + Rosters.options(data, r2, k).filter { it.id.contains("cloak") })
        sb.appendLine(Rosters.validate(data, r).joinToString("\n"))
        java.io.File("build/cloak-probe.txt").writeText(sb.toString())
    }
}
