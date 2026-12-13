package tc.engine.play

import tc.engine.data.GameData
import tc.engine.roster.Roster
import tc.engine.sim.Deployment
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Deploying a model that is not first in the list (bug report 2026-12-11). The deploy prompt used to offer, and accept, only the cells of the
 * first model in the list, whatever model the player chose: a Court of the Seven-Headed Serpent warband (Pride) lists its Praetor (50mm) first,
 * so a 25mm Wretched could not be placed next to a 32mm Yoke Fiend (their bases touch at 1 cell; a 50mm base needs 2). The prompt now carries
 * each model's own cells ([Prompt.Deploy.zoneOf]) and checks a placement against the model being placed.
 */
class DeployFootprintTest {
    private val data = GameData.loadBundled()

    private fun cheb(a: Pos, b: Pos) = maxOf(Math.abs(a.x - b.x), Math.abs(a.y - b.y))

    /** Every model left to place is offered exactly its own legal cells (its base against the models already down, its own deployment rules). */
    private fun checkZones(s: InteractiveSession, p: Prompt.Deploy) {
        for (m in p.remaining) assertEquals(Deployment.allowedCells(s.state, m), p.zoneOf(m), "cells offered for ${m.def.id}")
    }

    /** The same cell or one sharing a side with it: too close for a 50mm base beside a 25mm or 32mm one wherever both stand in their cells. */
    private fun beside(a: Pos, b: Pos) = cheb(a, b) == 0 || (cheb(a, b) == 1 && (a.x == b.x || a.y == b.y))

    @Test fun `each placement is offered and checked with the base of the model being placed, and Undo replays it`() {
        val pride = Roster("Pride", mapOf("praetor" to 1, "wretched" to 2, "yoke-fiend" to 2), variant = "pride")
        val ids = pride.modelIds(data)
        assertEquals(listOf("praetor", "wretched", "yoke-fiend"), ids.distinct().map { it.substringBefore('+') }, "the Praetor is first in the deployment list")
        val s = InteractiveSession(data, Warband("You", ids), Warband("AI", listOf("lieutenant", "yeoman", "yeoman", "yeoman", "yeoman")),
            Scenario.SKIRMISH, 7L, 0, manualDeploy = true).noPause()
        val errors = CopyOnWriteArrayList<String>()
        val placed3 = CountDownLatch(1)
        var step = 0
        var fiend: ModelState? = null; var wretch: ModelState? = null; var praetor: ModelState? = null
        var fiendAt: Pos? = null; var wretchAt: Pos? = null; var praetorAt: Pos? = null
        s.listener = { p ->
            try {
                if (p is Prompt.Deploy) {
                    checkZones(s, p)
                    when (step++) {
                        0 -> {
                            // The Praetor stays first in the list; the player chooses a Yoke Fiend.
                            assertEquals("praetor", p.remaining.first().def.id)
                            val f = p.remaining.first { it.def.id == "yoke-fiend" }
                            val own = Deployment.zoneCells(s.state, 0).toSet()
                            val free = p.zoneOf(f)
                            // A cell with a free in-zone neighbour (for the Wretched) and a free in-zone cell 2 away (for the Praetor).
                            val at = free.sortedWith(compareBy({ Math.abs(it.y - s.state.board.height / 2) }, { it.x })).first { c ->
                                free.any { cheb(it, c) == 1 && it in own } && free.any { cheb(it, c) == 2 && it in own }
                            }
                            fiend = f; fiendAt = at
                            s.deploy(f, at)
                        }
                        1 -> {
                            assertEquals(fiendAt, fiend!!.pos, "the Yoke Fiend stands where it was placed")
                            val w = p.remaining.first { it.def.id == "wretched" }
                            val pr = p.remaining.first { it.def.id == "praetor" }
                            val f2 = p.remaining.first { it.def.id == "yoke-fiend" }
                            // Around the placed 32mm Fiend: a 25mm Wretched or another 32mm Fiend may touch it, the 50mm Praetor keeps 2 cells away.
                            val next = p.zoneOf(w).filter { cheb(it, fiendAt!!) == 1 }
                            assertTrue(next.isNotEmpty(), "a Wretched is offered the cells next to the Yoke Fiend")
                            assertTrue(p.zoneOf(f2).any { cheb(it, fiendAt!!) == 1 }, "another Yoke Fiend is offered the cells next to it")
                            // a diagonal neighbour leaves room: the Praetor's base takes the far corner of that cell (bases stand anywhere in their cell, P3)
                            assertTrue(p.zoneOf(pr).none { beside(it, fiendAt!!) }, "the Praetor is not offered the cells beside it")
                            val q = next.minWith(compareBy({ it.y }, { it.x }))
                            wretch = w; wretchAt = q
                            s.deploy(w, q)
                        }
                        2 -> {
                            assertEquals(wretchAt, wretch!!.pos, "a Wretched may be placed next to the Yoke Fiend")
                            val pr = p.remaining.first { it.def.id == "praetor" }
                            assertTrue(p.zoneOf(pr).none { beside(it, fiendAt!!) || beside(it, wretchAt!!) }, "the Praetor's 50mm base keeps clear of both")
                            val r = p.zoneOf(pr).filter { cheb(it, fiendAt!!) == 2 }.minWith(compareBy({ it.y }, { it.x }))
                            praetor = pr; praetorAt = r
                            s.deploy(pr, r)
                        }
                        3 -> { assertEquals(praetorAt, praetor!!.pos, "the Praetor is placed 2 cells from the Yoke Fiend"); placed3.countDown() }
                        else -> {}
                    }
                }
            } catch (e: Throwable) { errors += e.toString(); placed3.countDown() }
        }
        s.start()
        val ok = placed3.await(20, TimeUnit.SECONDS)
        assertTrue(errors.isEmpty(), errors.toString())
        assertTrue(ok, "deployment stalled at step $step (${s.prompt::class.simpleName}): a placement legal for the model being placed was refused")

        // Undo the Praetor's placement: the replay must accept the earlier placements again (the Wretched next to the Fiend included).
        val r = assertNotNull(s.undone())
        val back = CountDownLatch(1); val done = CountDownLatch(1); var checkedUndo = false
        r.listener = { p ->
            try {
                when (p) {
                    is Prompt.Deploy -> if (!checkedUndo) {
                        checkedUndo = true
                        checkZones(r, p)
                        assertEquals(fiendAt, r.state.model(fiend!!.id).pos, "the Yoke Fiend is replayed where it was")
                        assertEquals(wretchAt, r.state.model(wretch!!.id).pos, "the Wretched is replayed next to it")
                        assertTrue(p.remaining.any { it.id == praetor!!.id }, "the Praetor is back in the list")
                        back.countDown()
                        r.deployRest()
                    } else r.deployRest()
                    is Prompt.PickModel, is Prompt.PickAction, is Prompt.GameOver -> done.countDown()
                    else -> {}
                }
            } catch (e: Throwable) { errors += e.toString(); back.countDown(); done.countDown() }
        }
        r.start()
        assertTrue(back.await(20, TimeUnit.SECONDS), "Undo did not come back to the Praetor's placement")
        assertTrue(done.await(20, TimeUnit.SECONDS), "the game did not start after deploying the rest")
        r.stop()
        assertTrue(errors.isEmpty(), errors.toString())
        assertEquals(emptyList(), r.state.invariantViolations())
    }

    @Test fun `Forward Positions and Infiltrators are offered their own cells when another model is first`() {
        // Yüzbaşı (32mm) first, then a Brazen Bull (60mm), a Sapper (25mm, Forward Positions) and an Assassin (INFILTRATOR, deployed last).
        val ids = Roster("Sultanate", mapOf("yuzbasi" to 1, "brazen-bull" to 1, "sultanate-sapper" to 1, "sultanate-assassin" to 1)).modelIds(data)
        assertEquals(listOf("yuzbasi", "brazen-bull", "sultanate-sapper", "sultanate-assassin"), ids.map { it.substringBefore('+') })
        var tried = 0
        for (seed in 1L..40L) {
            val s = InteractiveSession(data, Warband("You", ids), Warband("AI", listOf("lieutenant", "yeoman", "yeoman", "yeoman")),
                Scenario.SKIRMISH, seed, 0, manualDeploy = true).noPause()
            val errors = CopyOnWriteArrayList<String>()
            val done = CountDownLatch(1)
            var sapperOut: Pos? = null; var sapper: ModelState? = null; var noForward = false; var infiltrated = false
            s.listener = { p ->
                try {
                    when (p) {
                        is Prompt.Deploy -> {
                            checkZones(s, p)
                            val own = Deployment.zoneCells(s.state, 0).toSet()
                            val sp = p.remaining.firstOrNull { it.def.id == "sultanate-sapper" }
                            when {
                                noForward -> s.deployRest()
                                sp != null -> {
                                    // The Yüzbaşı is first and stays in its zone; the Sapper chosen instead is offered its Forward Positions cells.
                                    assertEquals("yuzbasi", p.remaining.first().def.id)
                                    assertTrue(p.zoneOf(p.remaining.first()).all { it in own }, "the Yüzbaşı stays in its zone")
                                    val out = p.zoneOf(sp).filter { it !in own }.minWithOrNull(compareBy({ it.x }, { it.y }))
                                    if (out == null) { noForward = true; s.deployRest() }   // no terrain to stand by on this map: try another seed
                                    else { sapper = sp; sapperOut = out; s.deploy(sp, out) }
                                }
                                else -> {
                                    // Place the last in the list each time, so the Assassin gets its own INFILTRATOR prompt.
                                    val m = p.remaining.last()
                                    if (Deployment.isInfiltrator(m)) infiltrated = true
                                    s.deploy(m, p.zoneOf(m).minWith(compareBy({ it.x }, { it.y })))
                                }
                            }
                        }
                        is Prompt.PickModel, is Prompt.PickAction, is Prompt.GameOver -> done.countDown()
                        else -> {}
                    }
                } catch (e: Throwable) { errors += e.toString(); done.countDown() }
            }
            s.start()
            val ok = done.await(20, TimeUnit.SECONDS)
            s.stop()
            assertTrue(errors.isEmpty(), "seed $seed: $errors")
            assertTrue(ok, "seed $seed: deployment stalled (${s.prompt::class.simpleName})")
            if (noForward) continue
            tried++
            assertTrue(infiltrated, "seed $seed: the Assassin was placed through its own prompt")
            assertEquals(sapperOut, s.state.model(sapper!!.id).pos, "seed $seed: the Sapper is placed outside the zone by Forward Positions")
            assertEquals(emptyList(), s.state.invariantViolations())
            if (tried >= 3) break
        }
        assertTrue(tried > 0, "no seed gave the Sapper a Forward Positions cell")
    }
}
