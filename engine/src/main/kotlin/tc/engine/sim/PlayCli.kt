package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PrintStream

/** Play a game against the AI in the terminal. */
object PlayCli {
    fun run(args: Array<String>, stdin: InputStream = System.`in`, out: PrintStream = PrintStream(java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8")) {
        val pos = args.filter { !it.startsWith("--") }
        if (pos.size < 2) {
            out.println("usage: play <your model ids> <opponent model ids> [--scenario=I|IX|XII|skirmish] [--seed=N] [--side=A|B] [--ai=personality] [--deploy=auto]")
            out.println("models: " + GameData.loadBundled().models.keys.joinToString(", "))
            return
        }
        fun opt(k: String) = args.firstOrNull { it.startsWith("--$k=") }?.substringAfter('=')
        val reader = BufferedReader(InputStreamReader(stdin, Charsets.UTF_8))
        play(
            mine = Warband("You", pos[0].split(",")), theirs = Warband("AI", pos[1].split(",")),
            scenario = Scenario.byId(opt("scenario") ?: "skirmish"), seed = opt("seed")?.toLong() ?: System.nanoTime(),
            humanSide = if (opt("side")?.uppercase() == "B") 1 else 0, aiStyle = Personality.byName(opt("ai") ?: "balanced"),
            input = LineSource { reader.readLine() }, out = out, manualDeploy = opt("deploy") != "auto",
        )
    }

    /** Runs one game to the end (or until the player quits). Returns the finished state. */
    fun play(
        mine: Warband, theirs: Warband, scenario: Scenario, seed: Long, humanSide: Int, aiStyle: Personality,
        input: LineSource, out: PrintStream, data: GameData = GameData.loadBundled(), manualDeploy: Boolean = true,
    ): GameState {
        val rng = SeededRng(seed)
        val a = if (humanSide == 0) mine else theirs
        val b = if (humanSide == 0) theirs else mine
        val log = ArrayList<String>()
        val state = Simulator.newGameUndeployed(data, OddsCache(data), a, b, aOnLeft = humanSide == 0, scenario = scenario, log = log)
        val human = TerminalPlayer(humanSide, input, out)
        val players = Array<Player>(2) { if (it == humanSide) human else HeuristicAi(aiStyle) }
        out.println("${scenario.name}. Seed $seed. You are on the ${if (humanSide == 0) "left" else "right"} edge (digits); the AI plays letters.")
        // SCENARIOS-4: the Glorious Deeds of the scenario, how to complete each and its VP
        val deedRows = ScenarioBrief.deeds(scenario, ScenarioBrief.warbandDeeds(state, humanSide))
        ScenarioBrief.noDeedsLine(scenario)?.let { out.println(it) }
        if (deedRows.isNotEmpty()) out.println("Glorious Deeds:")
        for (r in deedRows) out.println("  ${r.name} (${if (r.scored) "${r.vp} VP" else "not in this app"}, ${r.source}): ${r.how}")
        out.println("Type help at any prompt.")
        try {
            val placed = Deployment.run(state, rng, if (manualDeploy) humanSide else null) { human.pickDeployment(state, it) }
            placed.forEach { out.println("  $it") }
            Game(state, players).play(rng)
            human.flushLog(state)
        } catch (e: QuitGame) {
            out.println("Game abandoned.")
            return state
        }
        out.println()
        out.print(Render.roster(state, humanSide))
        val me = humanSide; val them = 1 - humanSide
        out.println(when (state.winner) { me -> "You win!"; them -> "The AI wins."; else -> "Draw." } + " (${state.endReason})")
        out.println("Victory points: you ${state.vp[me]}, AI ${state.vp[them]}")
        fun vpOf(d: String) = scenario.deedVp[d] ?: ScenarioBrief.warbandDeedVp[d] ?: 0
        for (s in listOf(me, them)) if (state.deeds[s].isNotEmpty()) out.println("${if (s == me) "Your" else "AI"} deeds: ${state.deeds[s].keys.joinToString { "$it +${vpOf(it)} VP" }}")
        return state
    }
}
