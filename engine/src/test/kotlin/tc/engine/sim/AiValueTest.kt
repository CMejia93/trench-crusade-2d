package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** TEST-18: the numbers the AI weighs its options with, one by one: BUILD-30 broke each of them on purpose and no quick test noticed. */
class AiValueTest {
    private val data = TestShared.data
    private val ai = HeuristicAi(Personality.BALANCED)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun bare(key: String) = data.model(key).copy(weapons = emptyList(), gear = emptyList())

    /** A 40" by 20" table, open but for [solid]; the first model is Activated. */
    private fun game(vararg ms: Triple<Int, tc.engine.data.ModelDef, Pos>, solid: Map<Pos, Terrain> = emptyMap(), ob: Int = 0): GameState {
        val slots = IntArray(2)
        val board = Board(40, 20, List(40 * 20) { i -> solid[p(i % 40, i / 40)] ?: Terrain.OPEN },
            obstacles = if (ob == 0) null else List(40 * 20) { i -> if (p(i % 40, i / 40) in solid) ob else 0 })
        val g = GameState(data, board, ms.mapIndexed { i, (s, def, pos) -> ModelState(i, s, slots[s]++, def, pos) }, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    @Test fun `an enemy already in contact is always reached and one past 12 inches never (Rulebook p18)`() {
        val g = game(Triple(0, data.model("yeoman"), p(2, 5)), Triple(1, data.model("yeoman"), p(30, 5)))
        val m = g.models[0]
        assertEquals(6, m.def.move)
        assertEquals(1.0, ai.reachProb(g, m, 0)); assertEquals(1.0, ai.reachProb(g, m, 7))
        assertEquals(1 / 6.0, ai.reachProb(g, m, 12), 1e-9, "Movement 6 and a 6 on the Charge Bonus")
        m.windActive = true                                                 // 9 and up to 6 more: still 12 at most
        assertEquals(4 / 6.0, ai.reachProb(g, m, 12), 1e-9); assertEquals(0.0, ai.reachProb(g, m, 13))
    }

    @Test fun `an Injury Roll is worth its chances of Down on 7 and Out of Action on 9 (Rulebook p22, TOUGH p27)`() {
        val g = game(Triple(0, data.model("yeoman"), p(2, 5)), Triple(1, data.model("yeoman"), p(30, 5)), Triple(1, data.model("yeoman"), p(30, 9)))
        val t = g.models.first { !g.isLeader(it) }
        val rolls = (1..6).flatMap { a -> (1..6).map { b -> a + b } }
        val down = rolls.count { it >= 7 } / 36.0; val out = rolls.count { it >= 9 } / 36.0
        assertEquals(21 / 36.0, down); assertEquals(10 / 36.0, out)
        val worth = g.aiWorth(t).toDouble()
        assertEquals(worth * (out + (down - out) * 0.35 + (1 - down) * 0.08), ai.injuryValue(g, t, 0, 0, bloodbath = false, tough = false), 1e-9)
        // TOUGH: the first Out of Action is only Down
        assertEquals(worth * (down * 0.35 + (1 - down) * 0.08), ai.injuryValue(g, t, 0, 0, bloodbath = false, tough = true), 1e-9)
        t.toughUsed = true
        assertEquals(worth * (out + (down - out) * 0.35 + (1 - down) * 0.08), ai.injuryValue(g, t, 0, 0, bloodbath = false, tough = true), 1e-9)
    }

    @Test fun `Black Heart is cast when its die helps the roll and kept when it hardly does (Court p9)`() {
        fun rise(dice: Int) = SuccessRoll.passChance(dice + 1).toDouble() - SuccessRoll.passChance(dice).toDouble()
        val g = game(Triple(0, data.model("praetor+black-heart"), p(2, 5)), Triple(1, data.model("yeoman"), p(30, 5)))
        assertTrue(rise(0) > 0.1 && rise(0) < 0.3, "${rise(0)}"); assertTrue(rise(4) < 0.1, "${rise(4)}")
        assertTrue(ai.castBlackHeart(g, g.models[0], 0, true, "")); assertFalse(ai.castBlackHeart(g, g.models[0], 4, true, ""))
    }

    @Test fun `a mine is worth setting for an enemy up to two Moves from the piece (Rulebook p26)`() {
        val piece = listOf(p(10, 5), p(11, 5), p(10, 6), p(11, 6)).associateWith { Terrain.COVER }
        // The enemy stands [gap] inches short of contact with the piece and heads for the engineer on its other side
        fun worth(gap: Int): Double {
            val g = game(Triple(0, data.model("combat-engineer"), p(9, 5)), Triple(1, data.model("azeb-skirmisher"), p(12 + gap, 5)), solid = piece)
            assertEquals(6, g.moveStat(g.models[1]))
            return ai.mineWorth(g, g.models[0])
        }
        assertTrue(worth(6) > 0.0)
        for (gap in listOf(7, 12)) assertEquals(worth(6) / 2, worth(gap), 1e-9, "$gap inches")
        assertEquals(0.0, worth(13))
    }

    @Test fun `a charge goes round to a place beside a better target and not to one that only adds danger (Rulebook p18)`() {
        val g = game(Triple(0, data.model("janissary"), p(9, 10)), Triple(1, bare("azeb-skirmisher"), p(10, 10)), Triple(1, bare("yeoman"), p(10, 12)), Triple(1, data.model("hell-knight"), p(9, 0)))
        val (m, t, second) = g.models
        assertTrue(g.aiWorth(second) > g.aiWorth(t))
        val good = WrapOption(p(9, 11), listOf(p(9, 11)), 1, listOf(second.id))
        val bad = WrapOption(p(9, 9), listOf(p(9, 9)), 1, emptyList())      // an inch nearer to the Hell Knight, and nobody new to hit
        assertSame(good, ai.chargeWrap(g, m, t, m.pos, listOf(bad, good), 2))
        assertNull(ai.chargeWrap(g, m, t, m.pos, listOf(bad), 2))
    }

    @Test fun `of two equal places a cautious model takes the one in cover, over 20 seeds`() {
        val open = p(4, 4); val cover = p(4, 6)
        val careful = HeuristicAi(Personality.DEFENSIVE)
        for (seed in 1L..20L) {
            val g = game(Triple(0, bare("yeoman"), p(4, 5)), Triple(1, data.model("yeoman"), p(16, 5)), solid = mapOf(p(5, 6) to Terrain.COVER), ob = 1)   // SIM-71: beside the piece, not on it
            val moves = g.legalActions().filter { it is Action.Move && (it.to == open || it.to == cover) }
            assertEquals(2, moves.size)
            assertEquals(Action.Move(cover), careful.pickAction(g, moves, SeededRng(seed)), "seed $seed")
        }
    }
}
