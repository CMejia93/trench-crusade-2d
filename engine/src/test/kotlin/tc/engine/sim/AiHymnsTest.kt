package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SIM-46: the AI stands a Chorister where its Unholy Hymns (-1 DICE to enemies within 8", Heretic Legions V1.1 p.9, Naval Raiders p.25) reach the enemies that threaten its friends. */
class AiHymnsTest {
    private val data = TestShared.data
    private val ai = HeuristicAi(Personality.BALANCED)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private val rifle = "yeoman+bolt-action-rifle"

    /** An open table, or one with [walls] that shut in the west and cut the rest in two; the first model is Activated. */
    private fun game(vararg ms: Triple<Int, String, Pos>, turn: Int = 1, walls: Boolean = false, setUp: (GameState) -> Unit = {}): GameState {
        val slots = IntArray(2)
        val models = ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }
        val g = GameState(data, Board(48, 24, List(48 * 24) { if (walls && (it % 48 == 14 || (it / 48 == 12 && it % 48 > 14))) Terrain.WALL else Terrain.OPEN }), models, 5, TestShared.cache, ArrayList())
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.turn = turn; g.beginActivation(g.models[0]); setUp(g)
        return g
    }
    private fun GameState.pulls() = ai.hymnsPull(this, models[0]).associate { (e, v) -> e.id to v }

    @Test fun `an enemy that threatens a friend is worth reaching, one that threatens nobody is not (p9)`() {
        val g = game(Triple(0, "chorister", p(4, 12)), Triple(0, "heretic-trooper", p(4, 4)), Triple(1, rifle, p(20, 4)), Triple(1, "yeoman", p(46, 22)))
        val v = g.pulls()
        assertTrue((v[2] ?: 0.0) > 0.0 && (v[2] ?: 0.0) > (v[3] ?: 0.0), "$v")
    }
    @Test fun `what the Hymns would save the Chorister itself does not count, nor do they for a model without them`() {
        assertEquals(emptyMap(), game(Triple(0, "chorister", p(4, 12)), Triple(1, rifle, p(20, 12))).pulls())
        assertEquals(emptyMap(), game(Triple(0, "heretic-trooper", p(4, 12)), Triple(0, "heretic-trooper", p(4, 4)), Triple(1, rifle, p(20, 4))).pulls())
    }
    @Test fun `an enemy another Chorister reaches counts for nothing, since the Hymns do not add up (p9)`() {
        val ms = arrayOf(Triple(0, "chorister", p(4, 12)), Triple(0, "heretic-trooper", p(4, 4)), Triple(1, rifle, p(20, 4)))
        assertEquals(setOf(2), game(*ms).pulls().keys)
        assertEquals(emptySet(), game(*ms, Triple(0, "chorister", p(20, 9))).pulls().keys)
    }
    @Test fun `an enemy that has been Activated counts half, and nothing in the last Turn`() {
        val ms = arrayOf(Triple(0, "chorister", p(4, 12)), Triple(0, "heretic-trooper", p(4, 4)), Triple(1, rifle, p(20, 4)))
        val open = game(*ms).pulls().getValue(2)
        assertEquals(open / 2, game(*ms) { it.models[2].activated = true }.pulls().getValue(2), 1e-9)
        assertEquals(emptyMap(), game(*ms, turn = 5) { it.models[2].activated = true }.pulls())
        assertEquals(open, game(*ms, turn = 5).pulls().getValue(2), 1e-9)
    }
    @Test fun `standing in reach already does not make an enemy worth much less`() {
        val far = game(Triple(0, "chorister", p(20, 20)), Triple(0, "heretic-trooper", p(4, 4)), Triple(1, rifle, p(20, 4))).pulls().getValue(2)
        val near = game(Triple(0, "chorister", p(20, 10)), Triple(0, "heretic-trooper", p(4, 4)), Triple(1, rifle, p(20, 4))).pulls().getValue(2)
        assertEquals(far, near, far * 0.3)
    }
    /** Two squares the same but for the friend, who stands north or south of the wall across the table: the enemy on that side can hurt it, the other one cannot. */
    private fun picks(who: String, friend: Int): Set<Pos> {
        val g = game(Triple(0, who, p(10, 12)), Triple(0, "heretic-trooper", p(28, friend)), Triple(1, rifle, p(20, 4)), Triple(1, rifle, p(20, 20)), walls = true)
        val legal = g.legalActions().filter { it is Action.Move && it.to in setOf(p(13, 8), p(13, 16)) }
        assertEquals(2, legal.size)
        return (1L..6L).mapTo(HashSet()) { (ai.pickAction(g, legal, SeededRng(it)) as Action.Move).to }
    }
    @Test fun `of two equal squares the Chorister takes the one whose Hymns reach the enemy that matters (p9)`() {
        assertEquals(setOf(p(13, 8)), picks("chorister", friend = 4))
        assertEquals(setOf(p(13, 16)), picks("chorister", friend = 20))
        assertEquals(setOf(p(13, 8), p(13, 16)), picks("heretic-trooper", friend = 4), "without the Hymns only the small random part tells them apart")
    }
    @Test fun `the Hymns do not pull the Chorister within reach of a strong fighter`() {
        val friends = arrayOf(Triple(0, "heretic-trooper", p(22, 6)), Triple(0, "heretic-trooper", p(22, 18)))
        for (seed in 1L..6L) {
            val picks = listOf(friends, emptyArray()).map { fr ->
                val g = game(Triple(0, "chorister", p(12, 12)), Triple(1, "janissary+great-sword-axe", p(26, 12)), *fr)
                if (fr.isNotEmpty()) assertTrue(g.pulls().getValue(1) > 1.0)
                ai.pickAction(g, g.legalActions(), SeededRng(seed))
            }
            assertEquals(picks[1], picks[0], "seed $seed")
        }
    }
}
