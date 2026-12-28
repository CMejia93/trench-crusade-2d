package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-23: the deployment limit and the reinforcements of III Relic Hunt (Rulebook V1.1 p.81) and VII Supply Raid (p.89-90). */
class ReinforcementsTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val soldier = "azeb-skirmisher"
    private val big = "lion-of-jabir"

    private fun band(n: Int, id: String = soldier) = Warband("w", List(n) { id })
    private fun auto(sc: Scenario, a: Warband, b: Warband, seed: Long = 1) = Simulator.newGame(data, cache, a, b, true, SeededRng(seed), scenario = sc)

    /** A deployed game of [sc] in which every reinforcement is still to come. */
    private fun deploy(sc: Scenario, a: Warband, b: Warband, manual: Set<Int> = emptySet(), hooks: AltarHooks? = null, ask: (Int, List<ModelState>, GameState) -> DeployChoice = { _, _, _ -> DeployChoice.Auto }): GameState {
        val g = Simulator.newGameUndeployed(data, cache, a, b, true, sc)
        Deployment.run(g, SeededRng(3), manual, { hooks }, if (hooks != null) manual else emptySet()) { s, r -> ask(s, r, g) }
        return g
    }

    @Test fun `III - each side deploys at most 6 models and the rest wait (p81)`() {
        for (g in listOf(auto(Scenario.III, band(10), band(4)), deploy(Scenario.III, band(10), band(4)))) {
            assertEquals(6, g.models.count { it.side == 0 && it.onTable }); assertEquals(4, g.awaitingOf(0).size)
            assertEquals(4, g.models.count { it.side == 1 && it.onTable }); assertTrue(g.awaitingOf(1).isEmpty())
            assertTrue(g.awaitingOf(0).all { it.pos == Pos(-1, -1) && it.alive })
        }
    }

    @Test fun `III - a model on a base of 40mm or larger counts as 2 (p81), in VII it does not (p90)`() {
        assertTrue(data.model(big).baseMm >= 40)
        assertEquals(3, auto(Scenario.III, band(5, big), band(3)).models.count { it.side == 0 && it.onTable })
        assertEquals(6, auto(Scenario.VII, band(7), band(6, big)).models.count { it.side == 1 && it.onTable })
    }

    @Test fun `VII - the bigger warband attacks and may deploy D3 more (p89, p90)`() {
        val seen = HashSet<Int>()
        for (seed in 1L..12L) {
            val g = auto(Scenario.VII, band(7), band(11), seed)
            assertEquals(1, g.scene.attacker); assertEquals(6, g.scene.cap[0])
            assertEquals(6, g.models.count { it.side == 0 && it.onTable })
            val n = g.models.count { it.side == 1 && it.onTable }; assertEquals(g.scene.cap[1], n); seen += n
        }
        assertEquals(setOf(7, 8, 9), seen)
    }

    @Test fun `VII - on a tie the winner of the roll-off picks who attacks (p89)`() {
        for (pick in 0..1) {
            var asked = 0
            val hooks = object : AltarHooks {
                override fun torture(carrier: ModelState) = false
                override fun place(carrier: ModelState, anchors: Set<Pos>): Pos? = null
                override fun choose(card: ChoiceCard): Int { asked++; return pick }
                override fun chooseCell(card: CellCard): Pos = card.suggested
            }
            val g = Simulator.newGameUndeployed(data, cache, band(3), band(3), true, Scenario.VII)
            g.setUpScene(ScriptedRng(listOf(5, 2) + List(20000) { 3 }), { s -> if (s == 0) hooks::choose else null }, { null })
            assertEquals(1, asked); assertEquals(pick, g.scene.attacker)
        }
    }

    @Test fun `a player picks who waits by deploying the others`() {
        val order = ArrayList<Int>()
        val g = deploy(Scenario.III, band(8), band(3), manual = setOf(0)) { _, remaining, g ->
            assertEquals(6 - order.size, g.placesLeft(0))
            val m = remaining.last(); order += m.id
            DeployChoice.Place(m, Deployment.allowedCells(g, m).first())
        }
        assertEquals(6, order.size); assertEquals(listOf(0, 1), g.awaitingOf(0).map { it.id })
    }

    @Test fun `a player over the limit is asked how many places to keep for the Infiltrators`() {
        var card: ChoiceCard? = null
        val hooks = object : AltarHooks {
            override fun torture(carrier: ModelState) = false
            override fun place(carrier: ModelState, anchors: Set<Pos>): Pos? = null
            override fun choose(card0: ChoiceCard): Int { card = card0; return 1 }
        }
        val a = Warband("a", List(7) { soldier } + List(2) { "master-assassin" })
        val g = deploy(Scenario.III, a, band(3), manual = setOf(0), hooks = hooks) { _, r, g -> DeployChoice.Place(r[0], Deployment.allowedCells(g, r[0]).first()) }
        assertEquals(3, assertNotNull(card).options.size)
        assertEquals(5, g.models.count { it.onTable && it.def.id == soldier && it.side == 0 }); assertEquals(1, g.models.count { it.onTable && it.def.id == "master-assassin" })
    }

    @Test fun `reinforcements touch the edge, wholly in their own zone and more than 8 inches from every enemy (p81, p90)`() {
        val g = deploy(Scenario.III, band(8), band(3))
        val foe = g.models.first { it.side == 1 }; foe.pos = Pos(g.board.fieldLeft + 7, 1)
        val m = g.awaitingOf(0).first(); val spots = g.reinforcementSpots(m)
        assertTrue(spots.isNotEmpty())
        val b = g.board; val r = g.rad(m)
        for ((c, ps) in spots) for (p in ps) {
            assertEquals(c, p.cell); assertTrue(Geometry.overlapped(p, r).all { Deployment.inZone(g, 0, it) })
            val gap = minOf(p.x / 100.0 - b.fieldLeft, minOf(p.y / 100.0, b.height - p.y / 100.0)) - r
            assertTrue(gap <= Geometry.CONTACT + Geometry.EPS && gap >= -Geometry.EPS, "$p is $gap inches from the edge")
            assertTrue(Geometry.edgeDistance(p, r, g.standing(c, m), foe.at, g.rad(foe), g.standing(foe.pos, foe)) > 8)
        }
        assertTrue(spots.keys.any { it.y > 12 } && spots.keys.none { it.y < 5 })
    }

    @Test fun `the winner's D3 is how many each side brings, one at a time in turn, and they must come (p81)`() {
        val g = deploy(Scenario.III, band(12), band(12))
        val came = ArrayList<Int>()
        val chooser = object : BloodChooser {
            override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
            override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend()
            override fun reinforce(g: GameState, side: Int, spots: Map<ModelState, Map<Pos, List<Pt>>>, left: Int): DeployChoice.Place? { came += side; return null }
        }
        for (s in 0..1) g.choosers[s] = chooser
        g.turn = 1; g.initiative = 0
        g.reinforcements(ScriptedRng(listOf(2, 5, 4) + List(50) { 3 }))     // side B wins; 4 on the die is a 2
        assertEquals(listOf(1, 0, 1, 0), came)
        assertEquals(listOf(4, 4), (0..1).map { g.awaitingOf(it).size }); assertEquals(8, g.models.count { it.side == 0 && it.onTable })
        assertFalse(g.over)
    }

    @Test fun `a side out of reinforcements leaves the rest to the other (p81)`() {
        val g = deploy(Scenario.III, band(12), band(7))
        g.reinforcements(ScriptedRng(listOf(5, 2, 6) + List(50) { 3 }))
        assertEquals(3, g.awaitingOf(0).size); assertEquals(0, g.awaitingOf(1).size)
    }

    @Test fun `a side with nobody on the table loses only after the reinforcements (p81, p90)`() {
        for (blocked in listOf(false, true)) {
            val g = deploy(Scenario.III, band(8), band(3))
            for (m in g.models.filter { it.side == 0 && it.onTable }) m.status = Status.OUT
            g.checkElimination(); assertFalse(g.over, "its reinforcements are still to come")
            if (blocked) { val foes = g.models.filter { it.side == 1 }; val x = g.board.fieldLeft + 5; foes[0].pos = Pos(x, 4); foes[1].pos = Pos(x, 17); foes[2].pos = Pos(x, 30) }
            g.reinforcements(ScriptedRng(listOf(5, 2) + List(50) { 1 }))
            if (g.models.any { it.side == 0 && it.onTable }) assertFalse(g.over) else { assertTrue(g.over); assertEquals(1, g.winner) }
        }
    }

    @Test fun `a side with nobody left at all loses at once, and both gone is a draw`() {
        val g = deploy(Scenario.III, band(3), band(3))
        for (m in g.models.filter { it.side == 0 }) m.status = Status.OUT
        g.checkElimination(); assertEquals(1, g.winner)
        val h = deploy(Scenario.III, band(3), band(3)); for (m in h.models) m.status = Status.OUT
        h.reinforcements(ScriptedRng(List(20) { 1 })); assertTrue(h.over); assertEquals(-1, h.winner)
    }

    @Test fun `a reinforcement still to come is no target, is not Activated and does not count for the Initiative, but stands for Morale`() {
        val g = deploy(Scenario.III, band(9), band(7))
        g.startTurn(SeededRng(2))
        val w = g.awaitingOf(0).ifEmpty { g.awaitingOf(1) }.firstOrNull()
        for (s in 0..1) assertTrue(g.candidates(s).none { it.awaiting })
        if (w != null) assertTrue(g.enemiesOf(g.models.first { it.side != w.side }).none { it === w })
        assertEquals(0, g.lostForMorale(0))
    }

    @Test fun `scenarios without a limit deploy everybody and roll nothing more`() {
        for (sc in Scenario.all.filter { it.rules.deployCap == 0 }) {
            val g = auto(sc, band(9), band(9)); assertTrue(g.models.all { it.onTable || it.benched || it === g.dragon }, sc.id); assertNull(g.placesLeft(0))
            val train = if (sc === Scenario.V) setOf(SceneMarkerKind.DOOR) else if (sc === Scenario.VIII) setOf(SceneMarkerKind.PIT) else emptySet()   // SCENARIOS-25: its wagon doors are there from the start (p.84)
            assertEquals(train, g.scene.markers.map { it.kind }.toSet(), sc.id)
        }
    }
}
