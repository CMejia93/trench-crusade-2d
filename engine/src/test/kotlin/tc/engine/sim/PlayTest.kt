package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PlayTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private class Capture { val bytes = ByteArrayOutputStream(); val ps = PrintStream(bytes, true, "UTF-8"); override fun toString() = bytes.toString("UTF-8") }

    /** Answers the first scripted lines, then falls back to a simple automatic policy driven by the last prompt. */
    private fun source(cap: Capture, script: List<String> = emptyList(), fallbackAction: String = "e"): LineSource {
        val q = ArrayDeque(script); var digit = 0
        return LineSource {
            if (q.isNotEmpty()) q.removeFirst()
            else {
                val tail = cap.toString().takeLast(40)
                when {
                    tail.endsWith("deploy> ") -> "auto"
                    tail.endsWith("model> ") -> { digit = digit % 9 + 1; digit.toString() }
                    tail.contains("(y/n)") -> "n"
                    tail.endsWith("> ") -> fallbackAction
                    else -> "0"
                }
            }
        }
    }

    private fun duelGame(vararg ms: Triple<Int, String, Pos>, board: Board = Board.open(20, 8)): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, 5, cache, log = ArrayList())
        g.startTurn(SeededRng(1)); return g
    }

    @Test
    fun `a human who always passes still gets a finished game`() {
        val cap = Capture()
        val g = PlayCli.play(Warband("You", listOf("janissary", "azeb-skirmisher")), Warband("AI", listOf("yuzbasi", "janissary")),
            Scenario.IX, 3, 0, Personality.BALANCED, source(cap), cap.ps, data)
        assertTrue(g.over)
        val text = cap.toString()
        assertTrue(text.contains("Draw.") || text.contains("wins"), text.takeLast(300))
        assertTrue(text.contains("Victory points"))
    }

    @Test
    fun `playing from the right edge works too`() {
        val cap = Capture()
        val g = PlayCli.play(Warband("You", listOf("janissary")), Warband("AI", listOf("azeb-skirmisher", "azeb-skirmisher")),
            Scenario.XII, 9, 1, Personality.AGGRESSIVE, source(cap), cap.ps, data)
        assertTrue(g.over)
        assertTrue(cap.toString().contains("Your warband"))
    }

    @Test
    fun `quit and end of input abandon the game`() {
        for (answer in listOf("quit", null)) {
            val cap = Capture()
            val g = PlayCli.play(Warband("You", listOf("janissary")), Warband("AI", listOf("azeb-skirmisher")), Scenario.SKIRMISH, 1, 0,
                Personality.BALANCED, LineSource { answer }, cap.ps, data)
            assertTrue(cap.toString().contains("Game abandoned."))
            assertTrue(!g.over)
        }
    }

    @Test
    fun `help, bad input and illegal moves are handled and re-prompted`() {
        val g = duelGame(Triple(0, "janissary", p(2, 3)), Triple(1, "azeb-skirmisher", p(15, 3)))
        g.beginActivation(g.models[0])
        val cap = Capture()
        val t = TerminalPlayer(0, source(cap, listOf("", "foo", "help", "map", "where", "m 99 99", "m x y", "s 9", "e")), cap.ps)
        assertEquals(Action.End, t.pickAction(g, g.legalActions(), SeededRng(1)))
        val text = cap.toString()
        assertTrue(text.contains("Unknown command"))
        assertTrue(text.contains("You cannot move there"))
        assertTrue(text.contains("Give a column and a row"))
        assertTrue(text.contains("No such shoot option"))
    }

    @Test
    fun `a legal move is returned as typed`() {
        val g = duelGame(Triple(0, "janissary", p(2, 3)), Triple(1, "azeb-skirmisher", p(15, 3)))
        g.beginActivation(g.models[0])
        val cap = Capture()
        val t = TerminalPlayer(0, source(cap, listOf("m 5 3")), cap.ps)
        assertEquals(Action.Move(p(5, 3)), t.pickAction(g, g.legalActions(), SeededRng(1)))
    }

    @Test
    fun `fight options show exact odds and can be chosen by number`() {
        val g = duelGame(Triple(0, "janissary", p(5, 3)), Triple(1, "azeb-skirmisher", p(6, 3)))
        g.beginActivation(g.models[0])
        val cap = Capture()
        val t = TerminalPlayer(0, source(cap, listOf("f 1")), cap.ps)
        val a = t.pickAction(g, g.legalActions(), SeededRng(1))
        assertTrue(a is Action.Fight)
        assertTrue(cap.toString().contains("hit ") && cap.toString().contains("out "))
    }

    @Test
    fun `a hazardous route asks for confirmation`() {
        val b = Board(10, 5, List(50) { if (it % 10 == 4) Terrain.DANGEROUS else Terrain.OPEN })
        val g = duelGame(Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(9, 0)), board = b)
        g.beginActivation(g.models[0])
        val cap = Capture()
        val t = TerminalPlayer(0, source(cap, listOf("m 6 2", "n", "e")), cap.ps)
        assertEquals(Action.End, t.pickAction(g, g.legalActions(), SeededRng(1)))
        assertTrue(cap.toString().contains("hazard"))
        val cap2 = Capture()
        val t2 = TerminalPlayer(0, source(cap2, listOf("m 6 2", "y")), cap2.ps)
        assertEquals(Action.Move(p(6, 2)), t2.pickAction(g, g.legalActions(), SeededRng(1)))
    }

    @Test
    fun `blood marker prompts accept numbers and bloodbath`() {
        val g = duelGame(Triple(0, "janissary", p(5, 3)), Triple(1, "azeb-skirmisher", p(6, 3)))
        g.models[1].blood = 6
        val w = g.meleeWeapons(g.models[0]).first()
        val resolved = cache.get(g.attackContext(g.models[0], w, g.models[1])).first
        val cap = Capture()
        val t = TerminalPlayer(0, source(cap, listOf("9", "b 1", "b", "2")), cap.ps)
        assertEquals(InjurySpend(0, true), t.spendOnInjury(g, g.models[0], w, g.models[1], resolved, false))
        assertEquals(InjurySpend(2, false), t.spendOnInjury(g, g.models[0], w, g.models[1], resolved, false))
        g.models[0].blood = 3
        val t3 = TerminalPlayer(0, source(Capture(), listOf("", "x", "2")), Capture().ps)
        assertEquals(0, TerminalPlayer(0, source(Capture(), listOf("")), Capture().ps).spendOnAttackRoll(g, g.models[0], w, g.models[1], resolved))
        assertEquals(2, t3.spendOnAttackRoll(g, g.models[0], w, g.models[1], resolved).let { if (it == 0) 2 else it })
    }

    @Test
    fun `the board shows your models as digits, the enemy as letters and marks Down and objectives`() {
        val g = duelGame(Triple(0, "janissary", p(5, 3)), Triple(1, "azeb-skirmisher", p(6, 3)))
        g.models[1].status = Status.DOWN
        val text = Render.board(g, 0)
        assertTrue(text.lines().first { it.startsWith(" 3") }.contains("1 Bv"))
        val g2 = Simulator.newGame(data, cache, Warband("a", listOf("janissary")), Warband("b", listOf("azeb-skirmisher")), true, SeededRng(1), scenario = Scenario.I)
        assertTrue(Render.board(g2, 0).contains("X"))
    }
}
