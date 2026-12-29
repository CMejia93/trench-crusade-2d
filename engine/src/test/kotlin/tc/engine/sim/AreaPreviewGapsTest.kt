package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.RollResult
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** APP-7: attack preview gaps (docs/plans/2026-12-13-app-7-preview-gaps.md). G3: Lance of Asmoday, New Sensations (Court, Lust p.27). */
class AreaPreviewGapsTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `G3 - the Lance shows the enemies within 2 inches of the target, Down on a Critical, with the chance of a Critical`() {
        val g = game(Triple(0, data.model("hell-knight+lance-of-asmoday"), p(2, 2)), Triple(1, data.model("hell-knight"), p(12, 2)),
            Triple(1, data.model("wretched"), p(13, 3)), Triple(1, data.model("wretched"), p(25, 2)))
        val w = data.weapon("lance-of-asmoday")
        val area = assertNotNull(g.weaponArea(g.models[0], w, g.models[1]))
        assertEquals(listOf(2), area.affected.filter { it.role == AreaRole.ON_CRITICAL }.map { it.model.id })
        val spec = g.cache.get(g.attackContext(g.models[0], w, g.models[1])).first.spec
        val crit = SuccessRoll.probabilities(spec.hitNet, spec.critAt).getValue(RollResult.CRITICAL).toDouble()
        val row = g.areaOdds(g.models[0], w, area).first { it.model.id == 2 }
        assertEquals(crit, row.pDown, 1e-12)
        assertTrue(crit > 0)
    }

    @Test fun `G4 - a Slavemaster command to shoot a BLAST weapon shows the blast around the target of the Fiend`() {
        val g = game(Triple(0, data.model("sorcerer+slavemaster"), p(2, 2)), Triple(0, data.model("yoke-fiend+frag-grenade"), p(10, 2)),
            Triple(1, data.model("azeb-skirmisher"), p(15, 2)), Triple(1, data.model("azeb-skirmisher"), p(16, 3)))
        g.models[0].sin = 1
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "slavemaster" && it.cmd == "shoot:2:frag-grenade" }
        val area = assertNotNull(g.castArea(g.models[0], cast))
        assertEquals(2, area.radius)
        assertTrue(area.affected.any { it.model.id == 3 && it.role == AreaRole.BLAST })
        assertEquals(area, g.weaponArea(g.models[1], data.weapon("frag-grenade"), g.models[2]))
        // APP-269: the human seat orders the ACTION and picks the target afterwards, so there is no attack to show yet
        g.multiStepSide = 0
        val bare = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "slavemaster" && it.cmd.startsWith("shoot") }
        assertEquals("shoot", bare.cmd); assertEquals(null, g.castArea(g.models[0], bare)); assertEquals(null, g.castAttack(g.models[0], bare))
    }

    @Test fun `G6 - Blessing Markers and the opponent's Blood Markers show their chances under the headline`() {
        val g = game(Triple(0, data.model("janissary"), p(2, 2)), Triple(1, data.model("janissary"), p(10, 2)))
        val a = g.models[0]; val t = g.models[1]
        val w = data.weaponsOf(a.def).first { it.kind == tc.engine.data.WeaponKind.RANGED }
        val ctx = g.attackContext(a, w, t)
        val r = g.cache.get(ctx).first
        assertTrue(g.tableChoices(a, w, t, ctx, r).isEmpty(), "no markers: no lines")
        a.blessing = 2
        val bless = g.tableChoices(a, w, t, ctx, r)
        assertEquals(listOf("With 1 Blessing Marker", "With 2 Blessing Markers"), bless.map { it.label })
        // the same chance the Blessing prompt shows for 1 spent (passChance(dice + 1))
        assertEquals(SuccessRoll.passChance(r.spec.hitNet + 1).toDouble(), bless[0].pHit, 1e-12)
        a.blessing = 0; a.blood = 5
        val blood = g.tableChoices(a, w, t, ctx, r)
        assertEquals(minOf(3, g.bloodSpendCap(a, w, t, r.spec)), blood.size)
        assertEquals(SuccessRoll.passChance(r.spec.hitNet - 1).toDouble(), blood[0].pHit, 1e-12)
    }

    @Test fun `G6 - Black Heart and Taedium Operandi show their chances for the active model (Court p39)`() {
        val g = game(Triple(0, data.model("hell-knight+black-heart+bolt-action-rifle"), p(2, 2)), Triple(1, data.model("janissary"), p(10, 2)))
        val a = g.models[0]; val t = g.models[1]
        val w = data.weapon("bolt-action-rifle"); val ctx = g.attackContext(a, w, t); val r = g.cache.get(ctx).first
        assertTrue(g.tableChoices(a, w, t, ctx, r).isEmpty(), "no Sin Marker to pay with")
        a.sin = 1
        val heart = g.tableChoices(a, w, t, ctx, r).single()
        assertEquals("With Black Heart (1 Sin Marker)", heart.label)
        assertEquals(SuccessRoll.passChance(r.spec.hitNet + 1).toDouble(), heart.pHit, 1e-12)
        val h = game(Triple(0, data.model("hell-knight+taedium-operandi+bolt-action-rifle"), p(2, 2)), Triple(1, data.model("janissary"), p(10, 2)))
        val hc = h.attackContext(h.models[0], w, h.models[1])
        val taedium = h.tableChoices(h.models[0], w, h.models[1], hc, h.cache.get(hc).first).single()
        assertEquals(h.cache.get(hc).second.pHit.toDouble(), taedium.pHit, 1e-12)
        assertEquals("a miss ends the Activation", taedium.note)
    }

    @Test fun `G2 - an AUTOMATIC weapon's later shots stay on the target while it stands, else go to the game's next pick`() {
        val g = game(Triple(0, data.model("janissary+machine-gun"), p(2, 2)), Triple(1, data.model("wretched"), p(12, 2)),
            Triple(1, data.model("wretched"), p(15, 2)), Triple(1, data.model("wretched"), p(14, 4)), Triple(1, data.model("wretched"), p(25, 2)))
        val a = g.models[0]; val t = g.models[1]
        val w = data.weapon("machine-gun")
        val ctx = g.attackContext(a, w, t)
        val plan = g.automaticPlan(a, w, t, ctx)
        assertEquals(listOf(2, 3), plan.map { it.shot }, "AUTOMATIC 3: two later shots")
        val o = g.cache.get(ctx).second
        val stand = 1 - o.pOutOfAction.toDouble()
        assertEquals(stand, plan[0].pOnTarget, 1e-12); assertEquals(stand * stand, plan[1].pOnTarget, 1e-12)
        // the switch: the nearest enemy to the attacker within 6 inches of the target (the far one at 25 is not)
        val next = assertNotNull(plan[0].then)
        assertEquals(g.automaticNext(a, w, t)?.id, next.id)
        assertTrue(next.id in setOf(2, 3))
        assertEquals(g.cache.get(g.attackContext(a, w, next)).second.pHit.toDouble(), plan[0].thenHit, 1e-12)
        assertEquals(null, g.automaticNext(a, data.weapon("automatic-rifle"), t), "FOCUSED FIRE never switches")
    }

    @Test fun `G1 - a missed SCATTER blast lands where the game drops it, and a friend 3 inches behind the target can be caught`() {
        // Rulebook p.24 (BLAST), p.27 (SCATTER: a miss moves 7 minus the roll in inches, the opponent picks the direction)
        val g = game(Triple(0, data.model("brazen-bull+murad-bombard"), p(2, 2)), Triple(1, data.model("janissary"), p(14, 2)),
            Triple(0, data.model("janissary"), p(17, 2)))
        val a = g.models[0]; val t = g.models[1]; val friend = g.models[2]
        val w = data.weapon("murad-bombard")
        val area = assertNotNull(g.weaponArea(a, w, t))
        assertTrue(area.scatter)
        val landings = g.scatterLandings(a, w, area)
        val net = g.cache.get(g.attackContext(a, w, t)).first.spec.hitNet
        assertEquals(1 - SuccessRoll.passChance(net).toDouble(), landings.sumOf { it.p }, 1e-12, "the landings cover every missing roll")
        assertEquals((1..5).toList(), landings.map { it.dist }.sorted())
        for (l in landings) {
            assertEquals(g.scatterLanding(a, t.pos, area.radius, l.dist), l.at)
            assertEquals(l.at?.let { g.blastHits(it, area.radius, a).map { h -> h.first.id } }.orEmpty(), l.hit.map { it.id })
        }
        val pFriend = landings.filter { l -> l.hit.any { it.id == friend.id } }.sumOf { it.p }
        assertTrue(pFriend > 0, "the opponent can drop the miss on the friend 3 inches behind")
    }
}
