package tc.engine.play.net

import tc.engine.data.GameData
import tc.engine.play.GameDriver
import tc.engine.play.Prompt
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Templates
import tc.engine.sim.Scenario

/**
 * APP-117: one match of a [Bot] against the AI that must come out the same wherever it is played: at one table on the JVM (ParityLines.kt writes its [lines]
 * to a file), behind a [SoloHost] on a line in memory, and in a browser with the engine in a Web Worker (src/workertest, tools/test_web_host.mjs).
 */
class SoloMatch(val data: GameData) {
    private val rosters = Templates.rosters(data).asSequence().filter { r -> Rosters.validate(data, r).none { it.severity == Severity.ERROR } }.take(2).toList()
    val mine: Roster = rosters[0]
    val setup = SoloSetup.of(Rosters.warband(data, rosters[1], "AI"), Scenario.I, secret = SECRET)
    fun bot() = Bot(5)

    companion object {
        const val NAME = "Player"
        private const val SECRET = "the host's half"
        const val NONCE = "the player's half"
        val seed: Long get() = FairDice.seed(SECRET, mapOf(0 to NONCE))

        fun isOver(p: Prompt) = p is Prompt.GameOver || p is Prompt.Failed
        /** What the player sees at the end. */
        fun lines(d: GameDriver): List<String> {
            val v = d.view
            return listOf("end " + d.prompt.toString().replace('\n', ' '), "turn ${v.turn} points ${v.vpMine} ${v.vpTheirs} history ${v.history.size}", "log ${v.log.joinToString("\n").hashCode()}",
                "rolls ${d.rollHistory().size} ${d.rollHistory().joinToString { r -> "${r.id}:${r.actorId}:${r.steps.map { it.dice }}" }.hashCode()}") +
                v.models.map { "model ${it.id} ${it.pos.x}/${it.pos.y} ${it.status} ${it.blood} ${it.sin}" }
        }
    }
}
