package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SIM-45: the AI uses the Wind Amulet (Sultanate V1.1 p.10), and the Fortify and Set Mine ACTIONS of the Sultanate Sapper (Sultanate p.14) and the Combat Engineer
 * (New Antioch p.12, Prussia p.29), and leaves them alone where they bring nothing.
 */
class AiSapperKitTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** A 40" by 12" table, open but for [solid]; the first model is Activated. Nobody starts Dug In (Rulebook, Shovel): the tests are about the ACTION. */
    private fun game(vararg ms: Triple<Int, String, Pos>, solid: Map<Pos, Terrain> = emptyMap(), objective: Pos? = null, setUp: (GameState) -> Unit = {}): GameState {
        val slots = IntArray(2)
        val board = Board(40, 12, List(40 * 12) { i -> solid[p(i % 40, i / 40)] ?: Terrain.OPEN })
        val models = ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }
        val scenario = if (objective == null) Scenario.SKIRMISH else Scenario("t", "t", 5, true, listOf(objective), 1)
        val g = GameState(data, board, models, 5, TestShared.cache, ArrayList(), scenario)
        for (s in 0..1) g.choosers[s] = HeuristicAi(Personality.BALANCED)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.fortified = false }
        setUp(g)
        return g
    }
    private fun pick(g: GameState) = HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(3))
    private fun casts(a: Action, spell: String) = a is Action.Cast && a.spell == spell
    private fun offered(g: GameState, spell: String) = g.legalActions().any { casts(it, spell) }
    /** A 2" by 2" piece with its near corner at [x],[y]. */
    private fun piece(x: Int, y: Int) = (0..1).flatMap { dx -> (0..1).map { dy -> p(x + dx, y + dy) } }.associateWith { Terrain.COVER }

    @Test fun `the Wind Amulet is used when its 3 inches bring an objective within the Move (Sultanate p10)`() {
        val g = game(Triple(0, "azeb-skirmisher+sword-axe+wind-amulet", p(2, 5)), Triple(1, "yeoman", p(38, 0)), objective = p(12, 5))
        assertTrue(offered(g, "wind-amulet"))
        val first = pick(g)
        assertTrue(casts(first, "wind-amulet"), "$first")
        g.apply(first, SeededRng(1))
        val move = pick(g)
        assertTrue(move is Action.Move && cheb(move.to, p(12, 5)) <= 1, "$move")
    }

    @Test fun `the Wind Amulet is kept when the Move reaches the objective without it (Sultanate p10, once per game)`() {
        val g = game(Triple(0, "azeb-skirmisher+sword-axe+wind-amulet", p(2, 5)), Triple(1, "yeoman", p(38, 0)), objective = p(8, 5))
        assertTrue(offered(g, "wind-amulet"))
        val first = pick(g)
        assertFalse(casts(first, "wind-amulet"), "$first")
    }

    @Test fun `the Wind Amulet makes a long Charge likelier (Sultanate p10, Rulebook p18)`() {
        val g = game(Triple(0, "janissary+great-sword-axe+wind-amulet", p(2, 5)), Triple(1, "lieutenant", p(14, 5)))
        assertTrue(offered(g, "wind-amulet") && g.legalActions().any { it is Action.Charge })
        val first = pick(g)
        assertTrue(casts(first, "wind-amulet"), "$first")
    }

    @Test fun `a Sapper that stays under fire takes Fortify, and then holds its ground (Sultanate p14)`() {
        val g = game(Triple(0, "sultanate-sapper", p(2, 5)), Triple(1, "yeoman", p(22, 5)), Triple(1, "yeoman", p(22, 7))) { it.act.movedOrCharged = true; it.act.dashed = true; it.act.shot = true }
        assertTrue(offered(g, "fortify"))
        val first = pick(g)
        assertTrue(casts(first, "fortify"), "$first")
        g.apply(first, ScriptedRng(listOf(6, 6)))
        assertTrue(g.models[0].fortified)
        assertEquals(Action.End, pick(g))
    }

    @Test fun `a Sapper with ground to take moves before it thinks of Fortify (Sultanate p14, the cover ends when it moves)`() {
        val g = game(Triple(0, "sultanate-sapper", p(2, 5)), Triple(1, "yeoman", p(22, 5)), Triple(1, "yeoman", p(22, 7)), objective = p(8, 5)) { it.act.dashed = true; it.act.shot = true }
        assertTrue(offered(g, "fortify"))
        assertTrue(pick(g) is Action.Move)
    }

    @Test fun `no Fortify where no enemy can see the model (Sultanate p14)`() {
        val wall = (0..11).associate { p(12, it) to Terrain.WALL }
        val g = game(Triple(0, "sultanate-sapper", p(2, 5)), Triple(1, "yeoman", p(32, 5)), solid = wall) { it.act.movedOrCharged = true; it.act.dashed = true; it.act.shot = true }
        assertTrue(offered(g, "fortify"))
        assertFalse(casts(pick(g), "fortify"))
    }

    @Test fun `an Engineer mines the piece the enemy comes past (New Antioch p12, Prussia p29)`() {
        val g = game(Triple(0, "combat-engineer", p(9, 5)), Triple(1, "azeb-skirmisher", p(16, 5)), solid = piece(10, 5)) { it.act.movedOrCharged = true; it.act.dashed = true; it.act.shot = true }
        assertTrue(offered(g, "set-mine"))
        val first = pick(g)
        assertTrue(casts(first, "set-mine"), "$first")
    }

    @Test fun `no mine on a piece its own side has to cross (New Antioch p12)`() {
        val g = game(Triple(0, "combat-engineer", p(9, 5)), Triple(1, "azeb-skirmisher", p(16, 5)), Triple(0, "yeoman", p(6, 5)), solid = piece(10, 5)) { it.act.movedOrCharged = true; it.act.dashed = true; it.act.shot = true }
        assertTrue(offered(g, "set-mine"))
        assertFalse(casts(pick(g), "set-mine"))
    }
}
