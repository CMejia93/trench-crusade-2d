package tc.engine.play

import tc.engine.dice.SeededRng
import tc.engine.sim.*
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * SIM-36: a model may Charge or Shoot at the start of its Activation, before any Move or Dash: ACTIONS are taken "in any order you choose" (Rulebook p.17),
 * a charge needs a target in Line of Sight within 12" (p.17-18) and is completed within 1" of it (p.18), a Ranged Attack a target in range (p.20).
 */
class ActionsBeforeMoveTest {
    private val data = TestShared.data

    private fun game(board: Board, vararg ms: Triple<Int, String, Pos>, at: Pt? = null): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        if (at != null) models[1].at = at
        return GameState(data, board, models, 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)); it.beginActivation(models[0]) }
    }

    private fun attacks(l: List<Action>) = l.filter { it is Action.Shoot || it is Action.Charge }.toSet()

    @Test
    fun `an enemy in range can be shot and charged before any move`() {
        val g = game(Board.open(24, 12), Triple(0, "azeb-skirmisher", Pos(4, 5)), Triple(1, "janissary", Pos(11, 5)))
        val first = g.legalActions()
        assertTrue(first.any { it is Action.Shoot && it.targetId == 1 }, "p.20: in range and Line of Sight")
        assertTrue(first.any { it is Action.Charge && it.targetId == 1 }, "p.17-18: in Line of Sight within 12\"")
    }

    @Test
    fun `an enemy standing on a low crate can be charged from the ground`() {
        // terrain up to 1" high is Open terrain (p.19); the bases are then 1" apart at best, which completes the charge (p.18)
        val w = 24; val h = 12
        val b = Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { if (it == 5 * w + 11) 1 else 0 })
        val g = game(b, Triple(0, "janissary", Pos(4, 5)), Triple(1, "azeb-skirmisher", Pos(11, 5)))
        assertTrue(g.legalActions().any { it is Action.Charge && it.targetId == 1 }, "offered before moving")
        val plan = assertNotNull(g.chargePlan(g.models[0], g.models[1]))
        assertTrue(g.reaches(plan.cells.last(), g.models[0], g.models[1]))
        g.applyAction(Action.Charge(1), SeededRng(3))
        assertTrue(g.near(g.models[0], g.models[1]), "the charge is completed, so the model can Fight")
    }

    @Test
    fun `friends around the target do not send the charge round to its far side`() {
        // p.18: "the shortest route available that takes it directly towards the target", completed within 1" of it: with the near side's contact spots
        // taken by friends, the charger stops behind them instead of walking round (or, past 12", not being offered the charge at all)
        var tried = 0
        for (id in listOf("wretched", "janissary", "goetic-warlock")) for (dx in 0 until Geometry.UNIT step Geometry.LATTICE) {
            val g = game(Board.open(24, 12), Triple(0, id, Pos(3, 6)), Triple(1, "goetic-warlock", Pos(13, 6)),
                Triple(0, "wretched", Pos(12, 4)), Triple(0, "wretched", Pos(11, 5)), Triple(0, "wretched", Pos(11, 7)), Triple(0, "wretched", Pos(12, 8)), at = Pt(1300 + dx, 650))
            val m = g.models[0]; val t = g.models[1]
            if (g.overlapsModel(t) || !g.sees(m, t) || !g.within(m, t, 12)) continue
            tried++
            val plan = assertNotNull(g.chargePlan(m, t), "$id at ${t.at}")
            assertTrue(plan.len <= plan.needH + 2 * Geometry.UNIT, "$id, target at ${t.at}: within 1\" after ${plan.needH}, but walks on to ${plan.len}")
            assertTrue(g.reaches(plan.cells.last(), m, t))
        }
        assertTrue(tried >= 6, "$tried")
    }

    // the games these seeds play change whenever movement or the AI does (MOVE-14): seeds are played from 25 until both a shot and a charge were offered
    @Test
    fun `the player's first choice lists the same attacks as after a Dash from the same spot`() {
        var shot = 0; var charged = 0
        for (seed in 25L..36L) { val (a, b) = offered(seed); shot += a; charged += b; if (shot > 0 && charged > 0) break }
        assertTrue(shot > 0 && charged > 0, "the game must have offered both: $shot, $charged")
    }

    private fun offered(seed: Long): Pair<Int, Int> {
        val s = InteractiveSession(data, Warband("me", listOf("yeoman", "yeoman", "sniper-priest", "lieutenant")), Warband("ai", listOf("yuzbasi", "janissary", "azeb-skirmisher", "azeb-skirmisher")), Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        val done = CountDownLatch(1); val errors = CopyOnWriteArrayList<Throwable>(); var shot = 0; var charged = 0
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                    is Prompt.PickAction -> {
                        val g = s.state; val m = p.active
                        if (s.view.active?.moved != true && s.view.active?.dashed != true) {
                            val seen = g.enemiesOf(m).filter { g.sees(m, it) }
                            if (g.enemiesOf(m).none { g.near(it, m) }) {
                                val inRange = seen.filter { e -> g.rangedWeapons(m).any { w -> w.range != null && g.apart(m, e) <= w.range!! } }.map { it.id }.toSet()
                                assertEquals(inRange, p.shoots.mapNotNull { it.targetId }.toSet(), "T${g.turn} ${m.def.name}")
                                shot += inRange.size; charged += p.charges.size
                            }
                            val before = attacks(g.legalActions())
                            g.act.dashed = true
                            val after = try { attacks(g.legalActions()) } finally { g.act.dashed = false }
                            assertTrue(before.containsAll(after), "only after a Dash: ${after - before}")
                        }
                        if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                    is Prompt.GameOver -> done.countDown()
                    else -> {}
                }
            } catch (e: Throwable) { errors += e; done.countDown() }
        }
        s.start()
        val ended = done.await(60, TimeUnit.SECONDS); s.stop()
        errors.firstOrNull()?.let { throw it }
        assertTrue(ended, "stuck at ${s.prompt::class.simpleName}")
        return shot to charged
    }
}
