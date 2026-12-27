package tc.engine.play

import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.InjurySpend
import tc.engine.sim.ModelState
import tc.engine.sim.NoChoice
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.INFERNO_ATTACK
import tc.engine.sim.beginActivation
import tc.engine.sim.canInfernoAt
import tc.engine.sim.canShootPoint
import tc.engine.sim.infernoAction
import tc.engine.sim.legalActions
import tc.engine.sim.pointArea
import tc.engine.sim.pointContext
import tc.engine.sim.startTurn
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * SIM-10: the session API for ACTIONs aimed at a point (Rulebook p.24 BLAST: "a visible point on the battlefield"; Grenades excepted, p.38). The
 * preview gives the reason a point is refused, and a legal point shot goes through the session (and Undo) like any other action.
 */
class PointTargetSessionTest {
    private val data = TestShared.data
    private val mine = Warband("me", listOf("feldkaplan+grenade-launcher", "yeoman", "yeoman"))
    private val theirs = Warband("ai", listOf("janissary", "azeb-skirmisher", "azeb-skirmisher"))

    /** Plays until a PickAction of the launcher model offers a point action, runs [check] there (on the game thread) and stops. */
    private fun atLauncher(seed: Long, check: (InteractiveSession, Prompt.PickAction) -> Boolean): List<Throwable> {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        val errors = CopyOnWriteArrayList<Throwable>(); val done = CountDownLatch(1)
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { it.def.name.startsWith("Feldkaplan") } ?: p.candidates.first())
                is Prompt.PickAction -> {
                    val stop = try { s.pointWeapons().isNotEmpty() && check(s, p) } catch (e: Throwable) { errors += e; true }
                    if (stop) { done.countDown(); s.stop() }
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
        // TEST-16: p24's check takes 23 s, and much longer under the coverage agent of testMap
        assertTrue(done.await(180, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        return errors
    }

    @Test fun `p24 the preview agrees with the engine and gives the reason a point is refused`() {
        var checked = 0
        // the first seed whose launcher has a legal point when it first activates (MOVE-4's edge spots moved where seed 3 deploys; from 5 on the 44" table of
        // SCENARIOS-14: in seed 3 three enemies are in charge reach, and each preview works out the ACTIONs open now again)
        for (seed in 5L..14L) {
        val errs = atLauncher(seed) { s, p ->
            val g = s.state; val m = g.model(p.active.id)
            val pw = s.pointWeapons()
            assertEquals(listOf("grenade-launcher"), pw.map { it.id })
            val w = g.data.weapon("grenade-launcher")
            val legal = g.legalActions(points = true)
            for (x in 0 until g.board.width) for (y in 0 until g.board.height) {
                val at = Pos(x, y)
                val pv = s.previewPoint("grenade-launcher", at)
                assertEquals(g.canShootPoint(m, w, at) { legal }, pv.legal, "${x},${y}: ${pv.reason}")
                if (pv.legal) {
                    assertEquals(Action.Shoot(-1, "grenade-launcher", at = at), pv.action)
                    assertEquals(g.cache.get(g.pointContext(m, w, at)).second.pHit.toDouble(), pv.hit)
                    assertEquals(g.pointArea(m, w, at).affected.map { it.model.id }, assertNotNull(pv.area).rows.map { it.id })
                    // APP-182: the same as the ways to aim at the point
                    if (checked == 0) assertEquals(listOf(pv.action), s.pointWays(listOf("grenade-launcher"), at).also { assertEquals(null, it.reason) }.ways.map { it.preview.action })
                    checked++
                } else assertNotNull(pv.reason)
            }
            for (o in g.models.filter { it.onTable }) assertFalse(s.previewPoint("grenade-launcher", o.pos).legal, "a model stands there")
            assertFalse(s.previewPoint("frag-grenade", Pos(0, 0)).legal)
            val taken = s.pointWays(listOf("grenade-launcher"), m.pos)
            assertTrue(taken.ways.isEmpty() && taken.reason != null, "APP-182: no way, and why: $taken")
            true
        }
        assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
        if (checked > 0) break
        }
        assertTrue(checked > 0, "no legal point found")
    }

    // ---- APP-216: whether a model may take the Shoot ACTION does not depend on an enemy to shoot (Rulebook p.24, BLAST: "a visible point on the battlefield")
    private val launcher = data.weapon("grenade-launcher")

    /** The active model [key] at (2,5) on an open 60" table, and an enemy at each of [foes]. */
    private fun open(key: String, vararg foes: Pos): Pair<GameState, ModelState> {
        val b = Board(60, 12, List(60 * 12) { Terrain.OPEN }, null)
        val models = listOf(ModelState(0, 0, 0, data.model(key), Pos(2, 5))) + foes.mapIndexed { i, at -> ModelState(i + 1, 1, i, data.model("azeb-skirmisher"), at) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g to models[0]
    }
    private val spot = Pos(20, 5)
    private val gunner = "feldkaplan+grenade-launcher"

    @Test fun `p24 a launcher with no enemy in range can shoot a point`() {
        val (g, m) = open(gunner, Pos(57, 5))
        assertTrue(g.legalActions().none { it is Action.Shoot }, "no enemy to shoot, and no Shoot without a target is listed")
        assertTrue(g.canShootPoint(m, launcher, spot))
        assertFalse(g.canShootPoint(m, launcher, Pos(45, 5)), "beyond 36\"")
        g.apply(Action.Shoot(-1, launcher.id, at = spot), SeededRng(3))
        assertTrue(g.act.shot)
        assertFalse(g.canShootPoint(m, launcher, spot), "it has shot")
    }

    @Test fun `p24 what closes the Shoot ACTION closes it for a point too`() {
        val (moved, a) = open(gunner, Pos(57, 5))
        moved.apply(Action.Move(Pos(4, 5)), SeededRng(1))
        assertFalse(moved.canShootPoint(a, launcher, spot), "HEAVY: not after a Move")
        val (engaged, b) = open(gunner, Pos(3, 5))
        assertFalse(engaged.canShootPoint(b, launcher, spot), "an enemy within 1\"")
        val (spent, c) = open(gunner, Pos(57, 5))
        c.usedUp += launcher.id
        assertFalse(spent.canShootPoint(c, launcher, spot), "a one-shot weapon already used")
        val (other, d) = open("yeoman", Pos(57, 5))
        assertFalse(other.canShootPoint(d, launcher, spot), "not its weapon")
        val (lured, e) = open(gunner, Pos(57, 5), Pos(10, 5))
        assertTrue(lured.canShootPoint(e, launcher, spot))
        e.lured = lured.models[2]
        assertFalse(lured.canShootPoint(e, launcher, spot), "Call of the Flesh: the first ACTION is a move toward the caster")
    }

    @Test fun `p24 the session offers a point with no enemy to shoot, and takes it`() {
        assertTrue((1L..12L).any { seed ->
            var taken = false
            val errs = atLauncher(seed) { s, p ->
                if (p.shoots.isNotEmpty()) return@atLauncher true
                val g = s.state
                val at = (0 until g.board.width).flatMap { x -> (0 until g.board.height).map { y -> Pos(x, y) } }.firstOrNull { s.previewPoint(launcher.id, it).legal } ?: return@atLauncher true
                assertEquals(listOf(launcher.id), s.pointWeapons().map { it.id })
                assertEquals(1, s.pointWays(listOf(launcher.id), at).ways.size)
                assertTrue(s.shootPoint(launcher.id, at)); taken = true
                true
            }
            assertTrue(errs.isEmpty(), errs.joinToString { it.message ?: it.toString() })
            taken
        }, "no seed in 1..12 has the launcher with nobody to shoot")
    }

    // the games these seeds play change whenever movement or the AI does (MOVE-14): the first seed whose game takes a point shot is used
    @Test fun `p24 a point shot goes through the session and Undo replays it`() {
        assertTrue((5L..16L).any { pointShotUndone(it) }, "no point shot was taken in seeds 5..16")
    }

    private fun pointShotUndone(seed: Long): Boolean {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        var phase = 0; var shooter = -1; var undone: InteractiveSession? = null
        val errors = CopyOnWriteArrayList<Throwable>(); val done = CountDownLatch(1)
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.PickModel -> if (phase == 2) { undone = s.undone(); done.countDown() }
                        else s.chooseModel(p.candidates.firstOrNull { it.def.name.startsWith("Feldkaplan") } ?: p.candidates.first())
                    is Prompt.PickAction -> when {
                        phase == 0 && s.pointWeapons().isNotEmpty() -> {
                            val g = s.state
                            val at = (0 until g.board.width).flatMap { x -> (0 until g.board.height).map { y -> Pos(x, y) } }.firstOrNull { s.previewPoint("grenade-launcher", it).legal }
                            if (at == null) s.endActivation() else { shooter = p.active.id; phase = 1; assertTrue(s.shootPoint("grenade-launcher", at)) }
                        }
                        phase == 1 -> { assertEquals(shooter, p.active.id); assertEquals(true, s.view.active?.shot, "the shot was taken"); assertTrue(s.view.history.count { it.actor == shooter && Regex("shoots .* at a point: (HIT|SCATTER|MISS)").matches(it.text) } == 1, "APP-62: one history line for the shot"); phase = 2; s.endActivation() }
                        phase == 2 -> { undone = s.undone(); done.countDown() }
                        p.moveCells.isNotEmpty() && s.view.active?.moved != true -> s.act(Action.Move(p.moveCells.maxBy { it.x }))
                        else -> s.endActivation()
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                    is Prompt.StrayShot -> s.strayShot(p.options.first())
                    is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                    is Prompt.GameOver -> done.countDown()
                    else -> {}
                }
            } catch (e: Throwable) { errors += e; done.countDown() }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        assertTrue(errors.isEmpty(), errors.joinToString { it.message ?: it.toString() })
        val u = undone ?: return false
        // the undone game replays everything before ending the activation, the point shot included, and waits at the shooter's next ACTION
        val back = CountDownLatch(1); var at: Prompt? = null
        u.listener = { p -> if (p is Prompt.PickAction || p is Prompt.PickModel || p is Prompt.GameOver) { at = p; back.countDown() } }
        u.start()
        assertTrue(back.await(60, TimeUnit.SECONDS))
        val pa = at as? Prompt.PickAction ?: error("undo stopped at $at")
        assertEquals(shooter, pa.active.id)
        assertEquals(true, u.view.active?.shot, "the replayed point shot counts as the Shoot")
        u.stop()
        return true
    }

    @Test fun `APP-193 previews read a kept list that still matches a fresh check after an ACTION and an Undo`() {
        // each has such a shot on the Crossroads (chosen again for MOVE-23, since a trench wall now costs its height and the games changed: 2 of the seeds 1-260 have one)
        val seeds = listOf(66L, 76L)
        assertTrue(seeds.any { keptListChecked(it) }, "none of the seeds $seeds has a point shot with two enemies in charge reach")
    }

    /** Every 7th cell and the first legal one: the preview, from the kept list, against [canShootPoint] worked out afresh. Returns the number legal. */
    private fun sampled(s: InteractiveSession, id: Int): Int {
        val g = s.state; val m = g.model(id); val w = g.data.weapon("grenade-launcher")
        val cells = (0 until g.board.width).flatMap { x -> (0 until g.board.height).map { y -> Pos(x, y) } }
        val sample = cells.filterIndexed { i, _ -> i % 7 == 0 } + listOfNotNull(cells.firstOrNull { s.previewPoint(w.id, it).legal })
        return sample.count { at -> s.previewPoint(w.id, at).legal.also { assertEquals(g.canShootPoint(m, w, at), it, "${at.x},${at.y}") } }
    }

    private fun keptListChecked(seed: Long): Boolean {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        var shooter = -1; var shot = false; var undone: InteractiveSession? = null
        val errors = CopyOnWriteArrayList<Throwable>(); val done = CountDownLatch(1)
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.PickModel -> if (shot) { undone = s.undone(); done.countDown() }
                        else s.chooseModel(p.candidates.firstOrNull { it.def.name.startsWith("Feldkaplan") } ?: p.candidates.first())
                    is Prompt.PickAction -> {
                        val inReach = p.charges.mapNotNull { (it.action as? Action.Charge)?.targetId }.distinct().size
                        when {
                            shot -> s.endActivation()
                            shooter >= 0 -> { assertEquals(0, sampled(s, shooter), "the Shoot is used up"); shot = true; s.endActivation() }
                            inReach >= 2 && s.pointWeapons().isNotEmpty() -> {
                                assertTrue(sampled(s, p.active.id) > 0, "a legal point")
                                val at = (0 until s.state.board.width).flatMap { x -> (0 until s.state.board.height).map { y -> Pos(x, y) } }.first { s.previewPoint("grenade-launcher", it).legal }
                                shooter = p.active.id; assertTrue(s.shootPoint("grenade-launcher", at))
                            }
                            p.moveCells.isNotEmpty() && s.view.active?.moved != true -> s.act(Action.Move(p.moveCells.maxBy { it.x }))
                            else -> s.endActivation()
                        }
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                    is Prompt.StrayShot -> s.strayShot(p.options.first())
                    is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                    is Prompt.GameOver -> done.countDown()
                    else -> {}
                }
            } catch (e: Throwable) { errors += e; done.countDown() }
        }
        s.start()
        val finished = done.await(60, TimeUnit.SECONDS)
        s.stop()
        assertTrue(finished, "stuck at ${s.prompt::class.simpleName}")
        assertTrue(errors.isEmpty(), errors.joinToString { it.message ?: it.toString() })
        val u = undone ?: return false
        val back = CountDownLatch(1); var checkedBack = false
        u.listener = { p ->
            if (p is Prompt.PickAction) try { assertEquals(shooter, p.active.id); sampled(u, shooter); checkedBack = true } catch (e: Throwable) { errors += e }
            if (p is Prompt.PickAction || p is Prompt.PickModel || p is Prompt.GameOver) back.countDown()
        }
        u.start()
        assertTrue(back.await(60, TimeUnit.SECONDS))
        u.stop()
        assertTrue(errors.isEmpty(), errors.joinToString { it.message ?: it.toString() })
        assertTrue(checkedBack, "Undo returns to the shooter's ACTION")
        return true
    }

    @Test fun `RULES-15 Burning Inferno is offered at a point with a 1 to 3 Sin picker and its preview is the blast of the Sin paid - Court p11 Rulebook p24`() {
        val court = Warband("me", listOf("sorcerer", "hell-knight"))
        val s = InteractiveSession(data, court, theirs, Scenario.I, 5L, 0, manualDeploy = false).noPause()
        s.endPauseMs = 0
        var checked = 0; var cast = false
        val errors = CopyOnWriteArrayList<Throwable>(); val done = CountDownLatch(1)
        s.listener = { p ->
            try {
                when (p) {
                    is Prompt.PickModel -> s.chooseModel(p.candidates.firstOrNull { it.def.name.startsWith("Sorcerer") } ?: p.candidates.first())
                    is Prompt.PickAction -> {
                        val g = s.state; val m = g.model(p.active.id)
                        if (cast) { done.countDown(); s.stop() }
                        else if (m.def.id == "sorcerer") {
                            m.sin = 3
                            val pa = s.pointWeapons().single { it.id == "burning-inferno" }
                            assertEquals(3, pa.maxSin); assertFalse(pa.rend); assertEquals(36, pa.range)
                            val w = g.data.weapon(INFERNO_ATTACK)
                            var first: Pos? = null
                            for (x in 0 until g.board.width) for (y in 0 until g.board.height) {
                                val at = Pos(x, y)
                                for (sin in 1..3) {
                                    val pv = s.previewPoint("burning-inferno", at, sin)
                                    assertEquals(g.canInfernoAt(m, at, sin), pv.legal, "$x,$y: ${pv.reason}")
                                    if (!pv.legal) { assertNotNull(pv.reason); continue }
                                    assertEquals(infernoAction(at, sin), pv.action)
                                    assertEquals(g.cache.get(g.pointContext(m, w, at)).second.pHit.toDouble(), pv.hit)
                                    val area = assertNotNull(pv.area)
                                    assertEquals(sin, area.radius)
                                    assertEquals(g.pointArea(m, w, at, sin).affected.map { it.model.id }, area.rows.map { it.id })
                                    if (first == null) first = at
                                    checked++
                                }
                            }
                            for (o in g.models.filter { it.onTable }) assertFalse(s.previewPoint("burning-inferno", o.pos, 1).legal, "a model stands there")
                            cast = true
                            assertTrue(s.shootPoint("burning-inferno", assertNotNull(first), 2))
                        } else s.endActivation()
                    }
                    is Prompt.SpendOnTest -> s.spendOnTest(0)
                    is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                    is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                    is Prompt.StrayShot -> s.strayShot(p.options.first())
                    is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                    is Prompt.GameOver -> done.countDown()
                    else -> {}
                }
            } catch (e: Throwable) { errors += e; done.countDown(); s.stop() }
        }
        s.start()
        assertTrue(done.await(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        assertTrue(errors.isEmpty(), errors.joinToString { it.message ?: it.toString() })
        assertTrue(checked > 0, "no legal point found")
        assertTrue(cast, "the Sorcerer never activated")
    }
}
