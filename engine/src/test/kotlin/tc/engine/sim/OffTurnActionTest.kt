package tc.engine.sim

import org.junit.jupiter.api.Tag
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** SIM-16 S1: only the active model acts, unless a rule lets another one, and then the rule is named ([OffTurn]). */
class OffTurnActionTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): Pair<GameState, MutableList<Pair<Motion, OffTurn?>>> {
        val b = Board(40, 12, List(480) { Terrain.OPEN })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        val seen = ArrayList<Pair<Motion, OffTurn?>>()
        g.strictActors = true; g.motion = { seen += it to g.motionCause }
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); seen.clear()
        return g to seen
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))
    private fun rng() = ScriptedRng(List(60) { 1 })

    @Test fun `a free strike happens on a Retreat and not on a Move out of reach (Rulebook p18)`() {
        val (g, seen) = game(t(0, "yeoman", 5), t(1, "janissary", 6))
        g.apply(g.legalActions().filterIsInstance<Action.Retreat>().first(), rng())
        assertEquals(OffTurn.FREE_STRIKE_RETREAT, seen.first { it.first.actor == 1 }.second)
        val (h, quiet) = game(t(0, "yeoman", 5), t(1, "janissary", 12))
        h.apply(h.legalActions().filterIsInstance<Action.Move>().first(), rng())
        assertTrue(quiet.none { it.first.actor == 1 })
    }

    @Test fun `only a SKIRMISHER evades, and only a Charge (Rulebook, Keywords Glossary p27)`() {
        for ((target, evades) in listOf("azeb-skirmisher+light-skirmishers" to true, "janissary" to false)) {
            val (g, seen) = game(t(0, "yeoman", 5), t(1, target, 10))
            g.choosers[1] = object : BloodChooser by NoChoice { override fun evade(g: GameState, target: ModelState, charger: ModelState) = true }
            val charge = g.legalActions().filterIsInstance<Action.Charge>().first()
            g.apply(charge, ScriptedRng(List(60) { 6 }))
            val off = seen.filter { it.first.actor == 1 }
            assertEquals(evades, off.any { it.second == OffTurn.EVADE }, "$target: $off")
        }
    }

    @Test fun `an action no rule explains is refused`() {
        val (g, _) = game(t(0, "yeoman", 5), t(1, "janissary", 6))
        assertFailsWith<IllegalStateException> { g.resolveAttack(g.models[1], data.weapon("halberd-gun-melee").let { data.weaponsOf(g.models[1].def).first() }, g.models[0], rng()) }
    }

    private fun play(games: Int) {
        val all = Templates.all(data)
        val bad = ArrayList<String>()
        for (n in 0 until games) {
            val a = all[(n * 7) % all.size].let { tc.engine.roster.Rosters.warband(data, it.roster(), it.name) }; val b = all[(n * 13 + 5) % all.size].let { tc.engine.roster.Rosters.warband(data, it.roster(), it.name) }
            val sc = Scenario.all[n % Scenario.all.size]
            val r = SeededRng(9000L + n)
            val g = Simulator.newGame(data, TestShared.cache, a, b, n % 2 == 0, r, log = ArrayList(), scenario = sc)
            g.strictActors = true
            try { Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(r) } catch (e: IllegalStateException) { bad += "game $n: ${e.message}" }
        }
        assertTrue(bad.isEmpty(), bad.distinctBy { it.substringAfter("no rule") }.take(12).joinToString("\n"))
    }

    @Test fun `no model acts out of turn without a rule - sample`() = play(8)
    @Tag("slow") @Test fun `no model acts out of turn without a rule - 60 games of every faction and scenario`() = play(60)      // 200 passed on 2026-12-15 (10 minutes)
}
