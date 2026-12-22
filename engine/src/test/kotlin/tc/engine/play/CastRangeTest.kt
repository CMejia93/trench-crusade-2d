package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.INFERNO_ATTACK
import tc.engine.sim.InjurySpend
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** APP-174: a cast carries the range of the ranged attack its caster makes, for the Eye view's ring (Burning Inferno, Court p.11). */
class CastRangeTest {
    private val data = TestShared.data
    private val mine = Warband("me", listOf("sorcerer+slavemaster", "yoke-fiend+frag-grenade"))
    private val theirs = Warband("ai", listOf("janissary", "azeb-skirmisher", "azeb-skirmisher"))

    @Test fun `APP-174 Burning Inferno carries its range and a Slavemaster command none`() {
        val seen = HashMap<String, MutableSet<Int?>>()
        var seed = 1L
        while (seen.size < 2 && seed <= 20L) play(seed++, seen)
        assertEquals<Set<Int?>?>(setOf(data.weapon(INFERNO_ATTACK).range), seen["burning-inferno"])
        assertEquals<Set<Int?>?>(setOf(null), seen["slavemaster"])
    }

    /** Plays until both casts have been offered at a model, adding the range of each to [seen]. */
    private fun play(seed: Long, seen: HashMap<String, MutableSet<Int?>>) {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        val errors = CopyOnWriteArrayList<Throwable>(); val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> {
                    val sorcerer = p.candidates.firstOrNull { it.def.name.startsWith("Sorcerer") }
                    sorcerer?.sin = 3                                   // Burning Inferno is paid in Sin Markers
                    // an enemy beside the Yoke Fiend, so the Slavemaster can command it to fight
                    val fiend = p.candidates.firstOrNull { it.def.id.startsWith("yoke-fiend") }
                    if (fiend != null) s.state.models.first { it.side != fiend.side }.pos = Pos(fiend.pos.x + 1, fiend.pos.y)
                    s.chooseModel(sorcerer ?: p.candidates.first())
                }
                is Prompt.PickAction -> {
                    try {
                        for (c in p.casts) {
                            val a = c.action
                            val attack = a.spell == "burning-inferno" || a.spell == "slavemaster" && (a.cmd.startsWith("shoot:") || a.cmd.startsWith("fight:"))
                            if (attack && a.targetId >= 0) seen.getOrPut(a.spell) { HashSet() }.add(c.range)
                        }
                    } catch (e: Throwable) { errors += e }
                    if (seen.size == 2) { done.countDown(); s.stop() }
                    else if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x })) else s.endActivation()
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
        assertEquals(emptyList<Throwable>(), errors.toList())
    }
}
