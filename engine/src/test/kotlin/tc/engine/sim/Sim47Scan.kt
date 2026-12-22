package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import java.io.File
import kotlin.test.Test

class Sim47Scan {
    @Test fun scan() {
        val data = TestShared.data; val sb = StringBuilder()
        for (key in listOf("lion-of-jabir", "janissary", "azeb-skirmisher", "praetor")) for (p in listOf(Personality.BALANCED, Personality.AGGRESSIVE)) for (x in 14..30) {
            fun play(trial: Int): String {
                val ms = listOf(ModelState(0, 0, 0, data.model(key), Pos(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(x, 2)))
                val g = GameState(data, Board(40, 5, List(200) { Terrain.OPEN }), ms, 5, TestShared.cache); g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
                val ai = HeuristicAi(p).also { it.trial = trial }; for (s in 0..1) g.choosers[s] = ai
                val out = ArrayList<String>()
                for (n in 0 until 3) {
                    val a = ai.pickAction(g, g.legalActions(), SeededRng(4))
                    out += when (a) { is Action.Move -> "Move ${a.to.x}"; is Action.Dash -> "Dash ${a.to.x}"; else -> a::class.simpleName!! } + (ai.why?.let { "[$it]" } ?: "")
                    if (a !is Action.Move && a !is Action.Dash) break
                    g.apply(a, ScriptedRng(List(12) { 6 }))
                }
                return out.joinToString(", ")
            }
            val a = play(0); val b = play(3)
            if (a != b || "Dash" in a.substringBefore(',')) sb.append("$key ${p.name} x=$x | $a | $b\n")
        }
        File("build/sim47-scan.txt").writeText(sb.toString())
    }
}
