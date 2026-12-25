package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * RULES-35 (Rulebook V1.1 pp.16, 23): the Initiative is determined first, then the tasks of the start of the Turn are carried out in the order its holder
 * chooses (its own first), and so are other things that happen at once.
 */
class TaskOrderTest {
    private val data = TestShared.data
    private val log = ArrayList<String>()
    private val seen = ArrayList<Pair<Int, Int>>()

    /** Notes (side asked, holder of the Initiative at that moment). */
    private inner class Asked : BloodChooser by NoChoice {
        override fun favourOfTheLord(g: GameState, side: Int, options: List<ModelState>): ModelState? { seen += side to g.initiative; return options.first() }
        override fun goFirst(g: GameState, side: Int): Boolean { seen += -1 to g.initiative; return true }
    }

    /** Each side has a Hell Knight (Petty Noble) that also stands for a Cavalcade; [extra] more models on side A, so side B holds the Initiative. */
    private fun game(extra: Int = 1, abilities: List<String> = listOf("petty-noble", "day-of-his-wrath"), gear: List<String> = emptyList()): GameState {
        log.clear(); seen.clear()
        val d = data.model("hell-knight").let { it.copy(abilities = it.abilities + abilities, gear = it.gear + gear) }
        val ms = listOf(ModelState(0, 0, 0, d, Pos(3, 3)), ModelState(1, 1, 0, d, Pos(40, 3))) + (0 until extra).map { ModelState(2 + it, 0, 1 + it, data.model("yeoman"), Pos(3, 6 + 2 * it)) }
        val g = GameState(data, Board(44, 20, List(880) { Terrain.OPEN }), ms, 5, TestShared.cache, log)
        g.choosers[0] = Asked(); g.choosers[1] = Asked()
        return g
    }
    private fun at(s: String, nth: Int = 0) = log.withIndex().filter { s in it.value }[nth].index

    @Test fun `the start-of-Turn tasks come after the Initiative, those of its holder first (Rulebook p16)`() {
        val g = game()
        g.startTurn(SeededRng(1))
        assertEquals(1, g.initiative, "side B has fewer models standing")
        val turn = at("nitiative")
        val sin = log.withIndex().filter { "Petty Noble" in it.value }; val favour = log.withIndex().filter { "Favour of the Lord" in it.value }
        assertEquals(2, sin.size, log.toString()); assertEquals(2, favour.size, log.toString())
        assertTrue((sin + favour).all { it.index > turn }, log.toString())
        assertTrue(g.name(g.models[1]) in sin[0].value && g.name(g.models[0]) in sin[1].value, log.toString())
        assertTrue(g.name(g.models[1]) in favour[0].value && g.name(g.models[0]) in favour[1].value, log.toString())
    }

    @Test fun `a prompt inside a task knows who holds the Initiative, and who goes first is asked after the tasks (Rulebook p16)`() {
        val g = game()
        g.initiative = 0
        g.startTurn(SeededRng(1))
        assertEquals(listOf(1 to 1, 0 to 1, -1 to 1), seen)
    }

    @Test fun `the first Turn's own tasks follow the same order (Rulebook p16)`() {
        val g = game(abilities = listOf("conspicuous-consumption"), gear = listOf("secret-chemistry"))
        g.startTurn(SeededRng(1))
        val sin = log.withIndex().filter { "Conspicuous Consumption" in it.value }; val built = log.withIndex().filter { "Chemistry & Alchemy" in it.value }
        assertEquals(2, sin.size, log.toString()); assertEquals(2, built.size, log.toString())
        assertTrue(sin[0].index > at("nitiative") && built[0].index > sin[1].index, log.toString())
        assertTrue(g.name(g.models[1]) in sin[0].value && g.name(g.models[1]) in built[0].value, log.toString())
        g.startTurn(SeededRng(2))
        assertEquals(2, log.count { "Conspicuous Consumption" in it }, "only in the first Turn")
    }

    @Test fun `the holder of the Initiative may let the opponent set up its Elemental Obstacle first (Rulebook p16)`() {
        for (first in 0..1) {
            val g = game(abilities = emptyList(), gear = listOf("secret-chemistry")); val asked = ArrayList<Int>()
            for (s in 0..1) g.choosers[s] = object : BloodChooser by NoChoice {
                override fun choose(g: GameState, card: ChoiceCard): Int { if (card.options.size == 2) { asked += s; return first }; return card.suggested }
            }
            g.startTurn(SeededRng(1))
            assertEquals(listOf(1), asked, "only the holder is asked, once")
            assertTrue(g.name(g.models[if (first == 0) 1 else 0]) in log.first { "Chemistry & Alchemy" in it }, log.toString())
        }
    }
}
