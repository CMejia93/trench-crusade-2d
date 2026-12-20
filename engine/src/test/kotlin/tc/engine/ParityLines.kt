package tc.engine

import tc.engine.data.GameData
import tc.engine.play.InteractiveSession
import tc.engine.play.net.SoloMatch
import tc.engine.play.noPause
import tc.engine.roster.Rosters
import tc.engine.sim.Scenario
import java.io.File
import java.util.concurrent.CountDownLatch

/** Writes the JVM's [parityLines] to the file named by the first argument, for WasmSmokeTest, and the end of [soloAtOneTable] to the second, for tools/test_web_host.mjs. */
fun main(args: Array<String>) {
    fun write(path: String, lines: List<String>) { File(path).apply { parentFile.mkdirs() }.writeText(lines.joinToString("\n")) }
    write(args[0], parityLines())
    write(args[1], SoloMatch.lines(soloAtOneTable(SoloMatch(GameData.loadBundled()))))
}

/** APP-117: the [SoloMatch] with the player and the game on this device, played to its end. */
fun soloAtOneTable(m: SoloMatch): InteractiveSession {
    val s = InteractiveSession(m.data, Rosters.warband(m.data, m.mine, SoloMatch.NAME), m.setup.opponent, Scenario.I, SoloMatch.seed, 0, blessingPrompts = true).noPause().also { it.pace = 0.0 }
    val over = CountDownLatch(1); val bot = m.bot()
    s.listener = { p -> if (SoloMatch.isOver(p)) over.countDown() else if (s.promptSeat == 0) bot.play(s, p, 0) }
    s.start(); over.await()
    return s
}
