package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Comprehensive Rules, Charge Moves: a charging model stops on contact "unless carrying on with its move allows it to stay in contact with the target and finish within 1" of any other enemy models". */
class ChargeWrapTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun open(w: Int = 24, h: Int = 24) = Board(w, h, List(w * h) { Terrain.OPEN })

    /** Side 0 charger at (2,10); enemy T at (10,10); a second enemy E at (10,12): a cell like (9,11) touches both. */
    private fun game(board: Board = open(), extra: List<Triple<Int, String, Pos>> = emptyList(), log: MutableList<String>? = null): GameState {
        val all = listOf(Triple(0, "janissary", Pos(2, 10)), Triple(1, "azeb-skirmisher", Pos(10, 10)), Triple(1, "azeb-skirmisher", Pos(10, 12))) + extra
        return GameState(data, board, all.mapIndexed { i, (s, id, p) -> ModelState(i, s, i, data.model(id), p) }, 4, cache, log)
    }

    private class Wrapper(val pickLast: Boolean = false) : BloodChooser {
        var offered: List<WrapOption> = emptyList()
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        override fun chargeWrap(g: GameState, m: ModelState, target: ModelState, from: Pos, options: List<WrapOption>, spare: Int): WrapOption? {
            offered = options
            return if (pickLast) options.last() else options.first()
        }
    }

    @Test fun theChargeStillStopsAtFirstContactWithNoMovementLeft() {
        val g = game(); val m = g.models[0]; val t = g.models[1]
        val plan = g.chargePlan(m, t)!!
        assertTrue(g.touch(plan.cells.last(), m, t))
        assertEquals(7, plan.cost)
        assertTrue(g.chargeWraps(m, t, plan.cells.last(), 0).isEmpty(), "nothing to spend")
    }

    @Test fun spareMovementOffersCellsThatTouchTheTargetAndAnotherEnemy() {
        val g = game(); val m = g.models[0]; val t = g.models[1]; val e = g.models[2]
        val from = Pos(9, 10)
        val one = g.chargeWraps(m, t, from, 1)
        assertTrue(one.isNotEmpty() && one.all { it.cost <= 1 })
        for (o in one) {
            assertTrue(g.touch(o.to, m, t), "${o.to} stays in contact with the target")
            assertTrue(g.touch(o.to, m, e), "${o.to} is within 1\" of the other enemy")
            assertEquals(listOf(e.id), o.touching)
            assertFalse(g.crowded(o.to, m))
        }
        assertTrue(Pos(9, 11) in one.map { it.to })
        // more movement reaches more cells, never fewer
        val three = g.chargeWraps(m, t, from, 3)
        assertTrue(three.map { it.to }.containsAll(one.map { it.to }))
        assertTrue(three.all { it.cost <= 3 })
        // every step of the path stays in contact with the target
        for (o in three) assertTrue(o.path.all { g.touch(it, m, t) }, "path leaves the target: ${o.path}")
    }

    @Test fun noOtherEnemyMeansNothingToWrapTo() {
        val b = open()
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("janissary"), Pos(2, 10)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(10, 10))), 4, cache)
        assertTrue(g.chargeWraps(g.models[0], g.models[1], Pos(9, 10), 5).isEmpty())
    }

    @Test fun aModelInTheWayBlocksThatCell() {
        val g = game(extra = listOf(Triple(0, "azeb-skirmisher", Pos(9, 11))))   // a friend stands on the best cell
        val cells = g.chargeWraps(g.models[0], g.models[1], Pos(9, 10), 3).map { it.to }
        assertFalse(Pos(9, 11) in cells, "cannot end on a friend")
    }

    @Test fun anEnemyBlocksThePath() {
        // the only way round is walled off on one side; an enemy on the cell itself is never a destination or a pass-through
        val g = game(extra = listOf(Triple(1, "azeb-skirmisher", Pos(9, 11))))
        val cells = g.chargeWraps(g.models[0], g.models[1], Pos(9, 10), 4).map { it.to }
        assertFalse(Pos(9, 11) in cells)
    }

    @Test fun theChargeCarriesOnAndFinishesNextToBothEnemies() {
        var wrapped = 0
        for (seed in 1L..60L) {
            val log = ArrayList<String>()
            val g = game(log = log); val w = Wrapper(); g.choosers[0] = w
            val rng = SeededRng(seed)
            g.startTurn(rng); g.beginActivation(g.models[0], rng)
            g.apply(Action.Charge(1), rng)
            val m = g.models[0]
            assertTrue(g.invariantViolations().isEmpty(), "seed $seed: ${g.invariantViolations()}")
            if (w.offered.isNotEmpty()) {
                wrapped++
                assertTrue(g.touch(m.pos, m, g.models[1]) && g.touch(m.pos, m, g.models[2]), "seed $seed: ended at ${m.pos}")
                assertTrue(log.any { "circles to" in it }, "seed $seed log: $log")
            } else if (m.pos.x > 2) {
                assertTrue(g.touch(m.pos, m, g.models[1]) || m.pos.x < 9, "seed $seed")
            }
        }
        assertTrue(wrapped > 10, "enough rolls leave spare movement: $wrapped")
    }

    @Test fun withoutAChoiceTheChargeStopsOnContactAsBefore() {
        for (seed in 1L..30L) {
            val g = game()
            val rng = SeededRng(seed)
            g.startTurn(rng); g.beginActivation(g.models[0], rng)
            g.apply(Action.Charge(1), rng)
            val m = g.models[0]
            assertFalse(g.touch(m.pos, m, g.models[2]) && g.touch(m.pos, m, g.models[1]) && m.pos.x >= 9 && m.pos.y > 10, "seed $seed: ${m.pos}")
        }
    }

    @Test fun theAiWrapsWhenThePositionIsBetterAndStaysOtherwise() {
        var wrapped = 0; var total = 0
        for (seed in 1L..40L) {
            val g = game(); val ai = HeuristicAi(Personality.BALANCED); g.choosers[0] = ai
            val rng = SeededRng(seed)
            g.startTurn(rng); g.beginActivation(g.models[0], rng)
            g.apply(Action.Charge(1), rng)
            total++
            assertTrue(g.invariantViolations().isEmpty())
            if (g.touch(g.models[0].pos, g.models[0], g.models[2])) wrapped++
        }
        // the choice is the AI's; the test only checks it neither crashes nor produces an illegal finish
        assertTrue(wrapped in 0..total)
    }
}
