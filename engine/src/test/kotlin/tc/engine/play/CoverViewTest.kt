package tc.engine.play

import tc.engine.sim.InjurySpend
import tc.engine.sim.Pos
import tc.engine.sim.Sight
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.attackContext
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SIM-11: the session's cover markers are the attacks' own cover test (Rulebook p.19 Cover, p.21 Cover and Defended Obstacle modifiers,
 * p.25 COVER Keyword, p.41 Dug In), for where a model stands, for a destination being planned, and for the targets of an attack. The cover
 * geometry itself is tested in `SightTest`; here only that the screen asks the same question.
 */
class CoverViewTest {
    private val data = TestShared.data
    private val mine = Warband("me", listOf("yeoman", "yeoman", "sniper-priest", "lieutenant"))
    private val theirs = Warband("ai", listOf("yuzbasi", "janissary", "azeb-skirmisher", "azeb-skirmisher"))

    /** Plays until [check] has run on [n] of the human's PickAction prompts (on the game thread, while the prompt is open); returns the failures. */
    private fun play(seed: Long, n: Int, check: (InteractiveSession, Prompt.PickAction) -> Unit): List<Throwable> {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        val errors = CopyOnWriteArrayList<Throwable>(); var seen = 0; val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    if (seen < n) { try { check(s, p) } catch (e: Throwable) { errors += e }; seen++ }
                    if (seen >= n) { done.countDown(); s.stop() }
                    else if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(tc.engine.sim.Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        return errors
    }

    @Test
    fun whereTheModelStandsTheMarksAreTheAttacksCoverTest() {
        val errs = play(3L, 12) { s, p ->
            val g = s.state; val m = g.model(p.active.id)
            val marks = s.coverFrom(m.id)
            assertEquals(g.enemiesOf(m).filter { it.alive && it.pos.x >= 0 }.map { it.id }.toSet(), marks.map { it.otherId }.toSet())
            for (k in marks) {
                val e = g.model(k.otherId)
                assertEquals(g.sees(e, m), k.sees, "sees")
                assertEquals(k.sees && (g.inCover(e, m) || g.coverKeyword(m)), k.inCover, "p.19/p.25: in cover from ${e.def.name}")
            }
        }
        assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
    }

    @Test
    fun aPlannedDestinationIsJudgedFromThere() {
        var differed = 0
        val errs = play(5L, 12) { s, p ->
            val g = s.state; val m = g.model(p.active.id)
            for (to in p.moveCells.take(40)) {
                for (k in s.coverFrom(m.id, to)) {
                    val e = g.model(k.otherId)
                    assertEquals(g.seesAt(e, e.pos, m, to), k.sees)
                    assertEquals(k.sees && g.inCover(e, m, e.pos, to), k.inCover, "cover at the destination ${to.x},${to.y} from ${e.def.name}")
                    if (k != s.coverFrom(m.id).first { it.otherId == k.otherId }) differed++
                }
            }
        }
        assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
        assertTrue(differed > 0, "some destinations see or are seen differently from where the model stands")
    }

    @Test
    fun aModelOnAStackInPlainViewHasNoShield() {
        // p.19, SIM-71: standing on a piece is contact, not Cover: with nothing taller beside the cell there is no shield there
        var stacks = 0
        val errs = play(5L, 1) { s, p ->
            val g = s.state; val m = g.model(p.active.id); val b = g.board
            for (x in 0 until b.width) for (y in 0 until b.height) {
                val at = Pos(x, y); val h = g.standHeight(at, m).toDouble()
                if (b.obstacleAt(at) == 0 || (-1..1).any { dx -> (-1..1).any { dy -> val q = Pos(x + dx, y + dy); b.inBounds(q) && (b.deckOver(q) != null || Sight.rises(b, q, h) || b.solidParts?.pieces(q.y * b.width + q.x)?.isNotEmpty() == true) } }) continue
                stacks++
                assertTrue(s.coverFrom(m.id, at).none { it.inCover }, "a shield on $at")
            }
        }
        assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
        assertTrue(stacks > 0, "no stack in the open on this table")
    }

    @Test
    fun theCoverKeywordCountsOnlyWhereTheModelStands() {
        // p.25 COVER, p.41 Dug In: Fortify / Dug In end when the model moves away, so a planned destination never has the Keyword
        val errs = play(7L, 1) { s, p ->
            val g = s.state; val m = g.model(p.active.id)
            val was = m.fortified
            m.fortified = true
            try {
                val here = s.coverFrom(m.id)
                assertTrue(here.all { it.keyword })
                assertTrue(here.filter { it.sees }.all { it.inCover })
                val to = p.moveCells.first { it != m.pos }
                assertTrue(s.coverFrom(m.id, to).none { it.keyword })
            } finally { m.fortified = was }
        }
        assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
    }

    @Test
    fun anAttackOptionShowsTheResolversCoverAndTheActiveModelsMarksAgree() {
        var shots = 0
        val errs = play(40L, 30) { s, p ->   // seed 40: 11 shots are offered (re-chosen for SIM-48; seed 11 before)
            val g = s.state; val m = g.model(p.active.id)
            val against = s.coverAgainst(m.id)
            assertEquals(against, s.view.coverMarks.takeIf { s.view.activeId == m.id } ?: against, "the view's marks are the active model's")
            for (o in p.shoots) {
                val t = g.model(o.targetId!!)
                val w = g.data.weapons[(o.action as tc.engine.sim.Action.Shoot).weaponId] ?: continue
                assertEquals(g.attackContext(m, w, t).targetInCover, o.cover, "p.21: the option's cover is the Resolver's")
                assertEquals(against[t.id]?.inCover ?: false, o.cover, "and the marker's")
                if (!o.cover) assertFalse(o.coverIgnored)
                shots++
            }
        }
        assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
        assertTrue(shots > 0, "some shots were offered")
    }
}
