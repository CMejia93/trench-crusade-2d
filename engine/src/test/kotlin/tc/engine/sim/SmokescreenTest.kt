package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.SmokeHaze
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** RULES-22: the Smokescreen, Swathed in Smoke (Rulebook V1.1 p.73): after deployment a quarter of the battlefield may be swathed in smoke; Ranged Attacks whose Line of Sight crosses it get -1 DICE. */
class SmokescreenTest {
    private val data = TestShared.data
    private val rifle = data.weapon("bolt-action-rifle")
    private val shooter = "yeoman+bolt-action-rifle"
    /** A Yeoman comes with a rifle: without it, it shoots at nobody. */
    private val unarmed = "yeoman+~bolt-action-rifle-yeoman"
    private val bearer = "yeoman+smokescreen+~bolt-action-rifle-yeoman"

    /** A bare 40 x 20 table: the quarters meet at (20, 10). */
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(40, 20, List(800) { Terrain.OPEN })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        return g
    }
    /** A shot from [a] at [t] with the quarter [q] in smoke: the DICE it loses, both ways, and that the odds list names it. */
    private fun loss(a: Pos, t: Pos, q: Int = 0): Int {
        val g = game(Triple(0, shooter, a), Triple(1, shooter, t))
        fun net(from: Int) = g.cache.get(g.attackContext(g.models[from], rifle, g.models[1 - from])).first
        val clear = (0..1).map { net(it).spec.hitNet }
        g.smokeQuarters += smokeQuartersOf(g.board)[q]
        val smoked = (0..1).map { net(it) }
        val by = (0..1).map { smoked[it].spec.hitNet - clear[it] }
        assertEquals(by[0], by[1], "it counts for both sides' shots")
        for (r in smoked) assertEquals(by[0] != 0, r.lines.any { "Smokescreen" in it.line.label }, "the odds list")
        return by[0]
    }

    @Test fun theBattlefieldIsSplitInFourEqualQuarters() {
        assertEquals(listOf(SmokeQuarter(0, 0, 2000, 1000), SmokeQuarter(2000, 0, 4000, 1000), SmokeQuarter(0, 1000, 2000, 2000), SmokeQuarter(2000, 1000, 4000, 2000)),
            smokeQuartersOf(Board(40, 20, List(800) { Terrain.OPEN })))
        for (s in listOf(Scenario.SKIRMISH, Scenario.I)) {
            val b = s.board(); val q = smokeQuartersOf(b)
            assertEquals(1, q.map { (it.right - it.left) to (it.bottom - it.top) }.distinct().size, "equal")
            assertEquals(b.fieldLeft * 100, q[0].left, "inside the rim"); assertEquals((b.fieldRight + 1) * 100, q[3].right); assertEquals(b.height * 100, q[3].bottom)
        }
    }

    @Test fun aShotThatCrossesAnyPartOfTheQuarterLosesOneDice() {
        assertEquals(-1, loss(Pos(18, 2), Pos(30, 2)), "from inside it, out")
        assertEquals(-1, loss(Pos(4, 2), Pos(10, 5)), "all inside it")
        assertEquals(-1, loss(Pos(22, 6), Pos(14, 14)), "across its corner, both models outside")
        assertEquals(-1, loss(Pos(25, 12), Pos(10, 8)), "into it")
    }

    @Test fun aShotThatPassesTheQuarterByLosesNone() {
        assertEquals(0, loss(Pos(5, 10), Pos(19, 10)), "along its edge, just outside")
        assertEquals(0, loss(Pos(20, 2), Pos(20, 9)), "along its other edge")
        assertEquals(0, loss(Pos(24, 9), Pos(17, 16)), "past its corner")
        assertEquals(-1, loss(Pos(24, 9), Pos(17, 16), q = 3), "through the quarter opposite")
    }

    @Test fun meleeAndChargesAreUnchangedAndItDoesNotBlockSight() {
        val g = game(Triple(0, "$shooter+trench-knife", Pos(4, 4)), Triple(1, shooter, Pos(5, 4)), Triple(1, shooter, Pos(15, 4)))
        val knife = data.weapon("trench-knife")
        val before = listOf(false, true).map { g.attackContext(g.models[0], knife, g.models[1], charged = it) }
        g.smokeQuarters += smokeQuartersOf(g.board)[0]
        assertEquals(before, listOf(false, true).map { g.attackContext(g.models[0], knife, g.models[1], charged = it) })
        assertTrue(g.sees(g.models[0], g.models[2]) && !g.inCover(g.models[0], g.models[2]))
    }

    @Test fun aShotAtAPointAndANecroticGazeCrossItToo() {
        val g = game(Triple(0, "yoke-fiend", Pos(4, 4)), Triple(1, shooter, Pos(12, 4)))
        val m = g.models[0]; val t = g.models[1]; val grenade = data.weapon("frag-grenade")
        val gaze = g.gazeMod(m, t); val point = g.pointContext(m, grenade, Pos(8, 4)).hitAdjust
        g.smokeQuarters += smokeQuartersOf(g.board)[0]
        assertEquals(gaze - 1, g.gazeMod(m, t)); assertTrue(g.gazeParts(m, t).any { it.first == "Smokescreen" })   // Mercenaries p.13: a Ranged Attack
        assertEquals(point - 1, g.pointContext(m, grenade, Pos(8, 4)).hitAdjust)
        assertEquals(gaze, g.also { it.smokeQuarters.clear(); it.smokeQuarters += smokeQuartersOf(it.board)[3] }.gazeMod(m, t))
    }

    @Test fun twoSmokescreensCountOneEach() {
        val g = game(Triple(0, shooter, Pos(4, 4)), Triple(1, shooter, Pos(30, 4)))
        val q = smokeQuartersOf(g.board)
        g.smokeQuarters += q[0]; g.smokeQuarters += q[1]
        assertEquals(-2, g.smokePenalty(g.models[0].at, g.models[1].at))
        g.smokeQuarters[1] = q[0]
        assertEquals(-2, g.smokePenalty(g.models[0].at, g.models[1].at), "the same quarter")
    }

    private class Hooks(val pick: Int?) : AltarHooks {
        val cards = ArrayList<ChoiceCard>()
        override fun torture(carrier: ModelState) = false
        override fun place(carrier: ModelState, anchors: Set<Pos>): Pos? = null
        override fun choose(card: ChoiceCard): Int { cards += card; return pick ?: card.suggested }
    }
    private fun deploy(mine: List<String>, theirs: List<String>, h: Hooks?): GameState {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", mine), Warband("b", theirs), true, Scenario.SKIRMISH, ArrayList())
        Deployment.run(g, SeededRng(5), null, h, if (h == null) null else 0) { error("the AI deploys everything") }
        return g
    }

    @Test fun itsPlayerIsAskedOnceAfterDeploymentAndMayKeepIt() {
        val foes = listOf(shooter, shooter)
        val h = Hooks(2); val g = deploy(listOf(bearer, "yeoman"), foes, h)
        val card = h.cards.single()
        assertEquals("Smokescreen", card.title); assertEquals(5, card.options.size)
        assertEquals("Do not use it", card.options[0]); assertEquals("Top left (your side)", card.options[1]); assertEquals("Top right (the enemy's side)", card.options[2])
        assertEquals(smokeQuartersOf(g.board)[1], g.smokeQuarters.single())
        assertTrue(g.log!!.any { "uses the Smokescreen: Top right" in it })
        val kept = deploy(listOf(bearer, "yeoman"), foes, Hooks(0))
        assertTrue(kept.smokeQuarters.isEmpty() && kept.log!!.none { "Smokescreen" in it })
        val none = Hooks(1)
        deploy(listOf("yeoman"), foes + bearer, none)
        assertTrue(none.cards.isEmpty(), "a side without one is never asked")
    }

    @Test fun theAiFillsTheQuarterMostEnemyShotsWouldCross() {
        val g = game(Triple(0, bearer, Pos(2, 3)), Triple(0, unarmed, Pos(3, 5)), Triple(1, shooter, Pos(36, 3)), Triple(1, shooter, Pos(36, 5)), Triple(1, unarmed, Pos(36, 17)))
        assertTrue(g.aiSmokeQuarter(0) in 0..1, "the top of the table, where they shoot")
        assertNull(g.aiSmokeQuarter(1), "nobody shoots at side B")
        assertEquals(1, deploy(listOf(bearer), listOf(shooter), null).smokeQuarters.size)
        assertTrue(deploy(listOf(bearer, shooter, shooter), listOf(unarmed), null).smokeQuarters.isEmpty(), "it would only hinder its own")
        // a batch's games use it as well
        assertEquals(1, Simulator.newGame(data, TestShared.cache, Warband("a", listOf(bearer)), Warband("b", listOf(shooter)), true, SeededRng(1)).smokeQuarters.size)
    }

    @Test fun theMatchAsksWithACardAndBothSidesSeeTheQuarter() {
        val s = InteractiveSession(data, Warband("a", listOf(bearer)), Warband("b", listOf(shooter)), seed = 3L)
        s.pace = 0.0; s.start()
        fun wait(ok: () -> Boolean) { val end = System.currentTimeMillis() + 8000; while (!ok() && System.currentTimeMillis() < end) Thread.sleep(5) }
        try {
            wait { s.prompt is Prompt.Deploy || s.prompt is Prompt.Choose }
            if (s.prompt is Prompt.Deploy) { s.answer(DeployChoice.Auto); wait { s.prompt is Prompt.Choose } }
            assertEquals("Smokescreen", (s.prompt as Prompt.Choose).card.title)
            assertTrue(s.view.smoke.isEmpty())
            s.answer(4); wait { s.view.smoke.isNotEmpty() }
            assertEquals(listOf(smokeQuartersOf(s.state.board)[3]), s.view.smoke)
        } finally { s.stopAndWait() }
    }

    @Test fun itIsNoLongerFlaggedAsNotSimulated() { assertFalse("UNMODELED" in data.rule("smokescreen").tags) }

    @Test fun theHazeCoversTheQuarterKneeHighOnEachCellsGround() {
        val b = Board(5, 4, List(20) { Terrain.OPEN }, List(20) { if (it == 0) 3 else 0 })
        val q = smokeQuartersOf(b)[0]
        assertEquals(SmokeQuarter(0, 0, 250, 200), q, "it may end in the middle of a cell")
        val h = SmokeHaze.of(b, listOf(q, q))
        assertEquals((6 + 10) * 4, h.vertexCount, "six cells and the way round them, once")
        assertEquals(h.vertexCount * 3, h.positions.size); assertEquals(h.vertexCount - 1, h.indices().max())
        val p = (0 until h.vertexCount).map { i -> Triple(h.positions[i * 3], h.positions[i * 3 + 1], h.positions[i * 3 + 2]) }
        assertEquals(2.5f, p.maxOf { it.first }); assertEquals(2f, p.maxOf { it.third })
        for ((x, y, z) in p) assertTrue(y <= (if (x <= 1f && z <= 1f) 3.4f else 0.4f) + 1e-4f, "$x $y $z")
        assertEquals(0, SmokeHaze.of(b, emptyList()).vertexCount)
    }
}
