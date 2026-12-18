package tc.engine.play

import org.junit.jupiter.api.Tag
import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.pointMoveLegal
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertTrue

class HumanMoveStressTest {
    private val data = GameData.loadBundled()
    private val sets = listOf(
        listOf("yuzbasi", "janissary", "lion-of-jabir", "sultanate-sapper", "azeb-flamer"),
        listOf("praetor", "hell-knight", "pit-locust", "yoke-fiend-muzzled"),
        listOf("lieutenant", "yeoman", "shock-trooper", "mech-infantry"),
    )

    /** Quick sample (TEST-4): one scenario, one side, the three warband sets (3 games). The full matrix is the slow test below. */
    @Test fun `every offered cell has a route and every move is accepted`() {
        val (problems, moves) = play(listOf(Scenario.SKIRMISH), listOf(0))
        assertTrue(problems.isEmpty(), problems.take(10).toString())
        // 3 games reach this comfortably (lower than the full matrix's 20, which has 24 games)
        assertTrue(moves > 5)
    }

    /** The full matrix: 4 scenarios x 2 sides x 3 sets = 24 games. */
    @Tag("slow")
    @Test fun `every offered cell has a route and every move is accepted in every scenario and side`() {
        val (problems, moves) = play(listOf(Scenario.SKIRMISH, Scenario.I, Scenario.IX, Scenario.XII), listOf(0, 1))
        assertTrue(problems.isEmpty(), problems.take(10).toString())
        assertTrue(moves > 20)
    }

    /**
     * TEST-5: a game fails when no prompt has arrived for [STALL_SECONDS] (a stuck game), or when it passes
     * [GAME_SECONDS] in total (a real hang). A slow machine slows the test down instead of failing it.
     */
    private fun play(scenarios: List<Scenario>, sides: List<Int>): Pair<List<String>, Int> {
        val problems = java.util.concurrent.CopyOnWriteArrayList<String>()
        val moves = AtomicInteger()
        for (sc in scenarios) for (side in sides) for ((i, a) in sets.withIndex()) {
            val b = sets[(i + 1) % sets.size]
            val s = InteractiveSession(data, Warband("me", a), Warband("ai", b), sc, 11L + i, side, manualDeploy = false).noPause()
            val done = CountDownLatch(1); val prompts = AtomicInteger()
            val lastPrompt = AtomicLong(System.nanoTime())
            val rnd = java.util.Random(5)
            s.listener = { p ->
                lastPrompt.set(System.nanoTime())
                if (prompts.incrementAndGet() > 60) done.countDown()
                when (p) {
                    is Prompt.PickModel -> s.chooseModel(p.candidates[rnd.nextInt(p.candidates.size)])
                    is Prompt.PickAction -> {
                        for (c in p.moveCells) if (s.routeFor(c) == null) problems += "${sc.id}/$side no move route $c"
                        for (c in p.dashCells) if (s.routeFor(c, dash = true) == null) problems += "${sc.id}/$side no dash route $c"
                        for (c in p.retreatCells) if (s.routeFor(c, retreat = true) == null) problems += "${sc.id}/$side no retreat route $c"
                        // MOVE-14 M2: now and then a path through two or three ghosts, each put where the session snaps it; its action must be legal
                        val ghosts = if (p.moveCells.isNotEmpty() && rnd.nextInt(3) == 0) {
                            val m = p.active
                            val req = (1..2 + rnd.nextInt(2)).runningFold(m.at) { q, _ -> tc.engine.sim.Pt(q.x + rnd.nextInt(401) - 200, q.y + rnd.nextInt(401) - 200) }.drop(1)
                            s.pathPreview(req)?.action?.also { a -> if (!s.state.pointMoveLegal(m, a)) { problems += "${sc.id}/$side ghost path refused: $a"; null } }
                                ?.takeIf { s.state.pointMoveLegal(m, it) }
                        } else null
                        if (ghosts != null) { moves.incrementAndGet(); s.act(ghosts) }
                        else if (p.moveCells.isNotEmpty() && rnd.nextInt(3) > 0) { moves.incrementAndGet(); s.act(Action.Move(p.moveCells.elementAt(rnd.nextInt(p.moveCells.size)))) }
                        else if (p.dashCells.isNotEmpty() && rnd.nextBoolean()) s.act(Action.Dash(p.dashCells.first()))
                        else s.endActivation()
                    }
                    is Prompt.GameOver -> done.countDown()
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.SpendOnInjury -> s.spendOnInjury(tc.engine.sim.InjurySpend(0, false))
                    else -> {}
                }
            }
            val startedAt = System.nanoTime()
            s.start()
            var fin = false; var idleS = 0L; var totalS = 0L
            while (!fin) {
                fin = done.await(1, TimeUnit.SECONDS)
                if (fin) break
                val now = System.nanoTime()
                idleS = TimeUnit.NANOSECONDS.toSeconds(now - lastPrompt.get()); totalS = TimeUnit.NANOSECONDS.toSeconds(now - startedAt)
                if (idleS >= STALL_SECONDS || totalS >= GAME_SECONDS) break
            }
            s.stop()
            if (!fin) problems += "stalled ${sc.id}/$side/$i at ${s.prompt::class.simpleName} after ${prompts.get()} prompts (${idleS} s without a prompt, ${totalS} s in total)"
        }
        println("moves tried: ${moves.get()}; problems: ${problems.take(10)}")
        return problems.toList() to moves.get()
    }

    private companion object {
        const val STALL_SECONDS = 15L
        const val GAME_SECONDS = 120L
    }
}
