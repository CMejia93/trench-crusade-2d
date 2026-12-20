package tc.engine.sim

import tc.engine.data.GameData

/**
 * Command line runner.
 *   gradlew :engine:run --args="yuzbasi,janissary azeb-skirmisher,azeb-skirmisher 5000"
 * Options: --seed=N  --a=aggressive|balanced|defensive  --b=...  --turns=N  --log (play and print one game)
 */
fun main(args: Array<String>) {
    val pos = args.filter { !it.startsWith("--") }
    if (pos.firstOrNull() == "play") { PlayCli.run(args.filter { it != "play" }.toTypedArray()); return }
    if (pos.size < 2) {
        println("play mode: play <your ids> <opponent ids> [--scenario=I|IX|XII|skirmish] [--seed=N] [--side=A|B] [--ai=balanced|aggressive|defensive] [--deploy=auto] [--log]")
        println("usage: <warbandA ids> <warbandB ids> [games] [--seed=N] [--a=personality] [--b=personality] [--turns=N] [--scenario=skirmish|I|IX|XII] [--log]")
        println("models: " + GameData.loadBundled().models.keys.joinToString(", "))
        return
    }
    fun opt(k: String) = args.firstOrNull { it.startsWith("--$k=") }?.substringAfter('=')
    val data = GameData.loadBundled()
    val a = Warband("A", pos[0].split(","))
    val b = Warband("B", pos[1].split(","))
    val games = pos.getOrNull(2)?.toInt() ?: 2000
    val seed = opt("seed")?.toLong() ?: 1L
    val pa = Personality.byName(opt("a") ?: "balanced")
    val pb = Personality.byName(opt("b") ?: "balanced")
    val turns = opt("turns")?.toInt()
    val scenario = Scenario.byId(opt("scenario") ?: "skirmish")
    if ("--log" in args) {
        val log = ArrayList<String>()
        Simulator.playOne(data, OddsCache(data), a, b, seed, 0, pa, pb, turns, log, scenario = scenario)
        log.forEach(::println)
        return
    }
    val t0 = System.nanoTime()
    val r = Simulator.runBatch(data, a, b, games, seed, pa, pb, turns, scenario = scenario)
    print(r.format())
    println("(%.1f s, %d games/s)".format((System.nanoTime() - t0) / 1e9, (games / ((System.nanoTime() - t0) / 1e9)).toInt()))
}
