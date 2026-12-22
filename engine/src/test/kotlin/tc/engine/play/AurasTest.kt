package tc.engine.play

import tc.engine.data.ModelDef
import tc.engine.sim.AuraRadius
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.Geometry
import tc.engine.sim.ModelState
import tc.engine.sim.NoChoice
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.amassWealthBlesses
import tc.engine.sim.amassWealthHalves
import tc.engine.sim.attackContext
import tc.engine.sim.bagpipesAura
import tc.engine.sim.bansheeAura
import tc.engine.sim.buzzingRisky
import tc.engine.sim.dreadHarmony
import tc.engine.sim.hornHolds
import tc.engine.sim.hymnsRadius
import tc.engine.sim.lanxRisky
import tc.engine.sim.lustNegates
import tc.engine.sim.mawAura
import tc.engine.sim.meridianumAt
import tc.engine.sim.onwardAura
import tc.engine.sim.righteousPath
import tc.engine.sim.sandstormOver
import tc.engine.sim.slothAura
import tc.engine.sim.underAuraOfSin
import tc.engine.sim.urnWhispers
import tc.engine.sim.wrathAura
import tc.engine.sim.wretchedChorus
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * APP-169 (docs/plans/2026-12-20-app-169-aura-rings.md): the list of auras the screens draw as rings. Each kind's radius is the one its helper
 * applies, a model just inside it is reached by the helper and listed, one just outside it is neither, and a Down source still projects while one
 * taken Out does not.
 */
class AurasTest {
    private val data = TestShared.data
    private fun m(key: String) = data.model(key)
    private val yeoman get() = m("yeoman")
    private fun ModelDef.with(ability: String? = null, gear: String? = null) =
        copy(abilities = if (ability == null) abilities else abilities + ability, gear = if (gear == null) this.gear else this.gear + gear)

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val g = GameState(data, b, ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        return g
    }

    /** Model 0 projects, model 1 is the one measured ([tgtDown]: lying Down, as the rule needs); [applied] is the helper the rules use on model 1, [icon] whether it also gives an effect icon. */
    private class Case(val ruleId: String, val src: ModelDef, val srcSide: Int, val tgt: ModelDef, val tgtSide: Int, val radius: Double, val icon: Boolean, val tgtDown: Boolean = false, val applied: GameState.() -> Boolean)

    private fun cases(): List<Case> {
        val saint = m("desecrated-saint")
        val pilgrim = m("trench-pilgrim+pistol")
        return listOf(
            Case("aura-onward", m("trench-cleric"), 0, yeoman.copy(keywords = yeoman.keywords + "NEW ANTIOCH"), 0, AuraRadius.ONWARD.toDouble(), true) { onwardAura(models[1]) },
            Case("aura-bagpipes", yeoman.with(gear = "bagpipes"), 0, yeoman, 0, AuraRadius.BAGPIPES.toDouble(), true) { bagpipesAura(models[1]) },
            Case("aura-instrument", yeoman.with(gear = "musical-instrument"), 0, yeoman, 0, AuraRadius.INSTRUMENT.toDouble(), false) { nearInstrument(models[1]) },
            Case("aura-wrath", saint.with("seething-heat"), 0, yeoman, 0, AuraRadius.WRATH.toDouble(), true) { wrathAura(models[1]) != 0 },
            Case("aura-whispers", yeoman.with(gear = "urn-of-bitter-ashes"), 0, yeoman, 0, AuraRadius.WHISPERS.toDouble(), true) { urnWhispers(models[1]) },
            Case("aura-lust", saint.with("penetrating-gaze"), 1, yeoman, 0, AuraRadius.LUST.toDouble(), true) { lustNegates(models[1]) },
            Case("aura-sloth", saint.with("soporific-smog"), 1, yeoman, 0, AuraRadius.SLOTH.toDouble(), true) { slothAura(models[1]) },
            Case("aura-banshee", m("barbed-wire-banshee"), 1, yeoman, 0, AuraRadius.BANSHEE.toDouble(), true) { bansheeAura(models[1]) },
            Case("aura-maw", saint.with("maw-of-comparison"), 1, yeoman, 0, AuraRadius.MAW.toDouble(), true) { mawAura(models[1]) },
            Case("aura-sin", saint.with("aura-of-sin"), 1, yeoman, 0, AuraRadius.SIN.toDouble(), true) { underAuraOfSin(models[1]) },
            Case("aura-hymns", yeoman.with("unholy-hymns"), 1, pilgrim, 0, AuraRadius.HYMNS.toDouble(), false) { hymnsOn(this) },
            Case("aura-lanx", yeoman.with(gear = "lanx-ciborum-exquisitorum"), 1, yeoman, 0, AuraRadius.LANX.toDouble(), false) { lanxRisky(models[1]) },
            Case("aura-buzzing", yeoman.with("maddening-buzzing"), 1, yeoman, 0, AuraRadius.BUZZING.toDouble(), false) { buzzingRisky(models[1]) },
            Case("aura-harmony", yeoman.with("leviathal-chorus"), 1, yeoman, 0, AuraRadius.HARMONY.toDouble(), false) { dreadHarmony(models[1]) },
            // APP-176: Trench Pilgrims p.10, Court p.40, Sultanate p.20, Court p.20 (both halves), Court p.27, Naval Raiders p.36
            Case("aura-righteousness", yeoman.with("path-of-righteousness"), 0, pilgrim, 0, AuraRadius.RIGHTEOUSNESS.toDouble(), false) { righteousPath(models[1]) },
            Case("aura-meridianum", yeoman.with("daemonium-meridianum"), 1, yeoman, 0, AuraRadius.MERIDIANUM.toDouble(), false) { meridianumAt(models[1]) },
            Case("aura-sandstorm", yeoman.with(gear = "banner-of-desert-wind"), 1, yeoman, 0, AuraRadius.SANDSTORM.toDouble(), false) { sandstormOver(models[1]) },
            Case("aura-amass-enemies", saint.with("amass-wealth"), 1, yeoman, 0, AuraRadius.AMASS_WEALTH.toDouble(), false) { amassWealthHalves(models[1]) },
            Case("aura-amass-friends", saint.with("amass-wealth"), 0, yeoman, 0, AuraRadius.AMASS_WEALTH.toDouble(), false) { amassWealthBlesses(models[1]) },
            Case("aura-horn", yeoman.with(gear = "horn-of-luxuria"), 1, yeoman, 0, AuraRadius.HORN.toDouble(), false, tgtDown = true) { hornHolds(models[1]) },
            Case("aura-wretched", m("drowned-chorister"), 0, yeoman.with("wretched-chorus"), 0, AuraRadius.WRETCHED.toDouble(), false) { wretchedChorus(models[1]) },
        )
    }

    /** Unholy Hymns has no helper of its own: the resolver takes a DICE off the attacker's pistol shot (Heretic Legions p.9). */
    private fun hymnsOn(g: GameState): Boolean {
        val c = g.attackContext(g.models[1], data.weapon("pistol"), g.models[2])
        return (c.hitParts + c.injParts).any { "Unholy Hymns" in it.first }
    }

    private fun build(c: Case, gapInches: Double): GameState {
        val g = game(Triple(c.srcSide, c.src, Pos(5, 3)), Triple(c.tgtSide, c.tgt, Pos(25, 3)), Triple(1 - c.tgtSide, yeoman, Pos(28, 6)))
        val s = g.models[0]; val t = g.models[1]
        t.at = Pt(s.at.x + ((gapInches + Geometry.radius(s.def.baseMm) + Geometry.radius(t.def.baseMm)) * 100).roundToInt(), s.at.y)
        if (c.tgtDown) t.status = Status.DOWN
        return g
    }

    @Test fun `every aura has a ring kind, and the effect icons it gives carry the same id (StatusEffects)`() {
        val ids = Auras.KINDS.map { it.ruleId }
        assertEquals(ids.size, ids.toSet().size)
        for (id in listOf("aura-wrath", "aura-onward", "aura-whispers", "aura-bagpipes", "aura-lust", "aura-sloth", "aura-banshee", "aura-maw", "aura-sin"))
            assertTrue(id in ids, "$id has no AuraView kind")
        for (c in cases()) assertTrue(c.ruleId in ids, c.ruleId)
        assertEquals(ids.toSet(), cases().map { it.ruleId }.toSet(), "a kind without a test")
    }

    @Test fun `a model just inside the radius is reached by the helper and listed, one just outside is neither (every kind)`() {
        for (c in cases()) {
            val inside = build(c, c.radius - 0.1)
            val a = Auras.of(inside).single { it.ruleId == c.ruleId && it.sourceId == 0 }
            assertEquals(c.radius, a.radius, c.ruleId); assertEquals(0, a.sourceId, c.ruleId)
            assertTrue(c.applied(inside), "${c.ruleId}: the helper reaches a model 0.1 inside"); assertTrue(1 in a.reached, "${c.ruleId}: listed inside")
            if (c.icon) assertTrue(StatusEffects.of(inside, inside.models[1]).any { it.id == c.ruleId }, "${c.ruleId}: icon inside")
            val outside = build(c, c.radius + 0.1)
            val b = Auras.of(outside).single { it.ruleId == c.ruleId && it.sourceId == 0 }
            assertFalse(c.applied(outside), "${c.ruleId}: the helper does not reach a model 0.1 outside"); assertFalse(1 in b.reached, "${c.ruleId}: not listed outside")
            if (c.icon) assertFalse(StatusEffects.of(outside, outside.models[1]).any { it.id == c.ruleId }, "${c.ruleId}: no icon outside")
        }
    }

    @Test fun `a friends aura reaches its own side and an enemies aura the other, the source itself only where the rule includes it`() {
        val c = cases().first { it.ruleId == "aura-wrath" }
        val g = build(c, 1.0)
        val w = Auras.of(g).single { it.ruleId == "aura-wrath" }
        assertEquals(Reach.FRIENDS, w.reaches); assertTrue(w.buff); assertTrue(0 in w.reached, "the Saint is included (Envy and Wrath, Seething Heat)"); assertFalse(2 in w.reached, "an enemy")
        val l = cases().first { it.ruleId == "aura-lust" }
        val h = build(l, 1.0)
        val x = Auras.of(h).single { it.ruleId == "aura-lust" }
        assertEquals(Reach.ENEMIES, x.reaches); assertFalse(x.buff); assertFalse(0 in x.reached); assertTrue(1 in x.reached)
    }

    @Test fun `Mounting Madness widens the Unholy Hymns by 4 inches while another Chorister is within 8 (Naval Raiders p36)`() {
        val choir = m("drowned-chorister+mounting-madness")
        val g = game(Triple(1, choir, Pos(5, 3)), Triple(0, yeoman, Pos(25, 3)), Triple(1, m("drowned-chorister"), Pos(9, 3)))
        val r = Auras.of(g).single { it.ruleId == "aura-hymns" && it.sourceId == 0 }.radius
        assertEquals((AuraRadius.HYMNS + AuraRadius.HYMNS_MADNESS).toDouble(), r); assertEquals(g.hymnsRadius(g.models[0]).toDouble(), r)
        val alone = game(Triple(1, choir, Pos(5, 3)), Triple(0, yeoman, Pos(25, 3)))
        assertEquals(AuraRadius.HYMNS.toDouble(), Auras.of(alone).single { it.ruleId == "aura-hymns" }.radius)
    }

    @Test fun `a Down source still projects its aura (not the Banner of Desert Wind) and one taken Out never does`() {
        for (c in cases()) {
            val g = build(c, 1.0)
            g.models[0].status = Status.DOWN
            // the one exception: the Sandstorm "does not apply if the model with the Banner of Desert Wind is Down" (Sultanate p.20)
            assertEquals(c.ruleId != "aura-sandstorm", Auras.of(g).any { it.ruleId == c.ruleId && it.sourceId == 0 }, "${c.ruleId}: Down")
            assertEquals(c.ruleId != "aura-sandstorm", c.applied(g), "${c.ruleId}: the helper with a Down source")
            g.models[0].status = Status.OUT
            assertTrue(Auras.of(g).none { it.sourceId == 0 }, "${c.ruleId}: Out")
        }
    }

    @Test fun `Path of Righteousness does not reach its own Castigator, and Amass Wealth reaches its own Saint (Trench Pilgrims p10, Court p20)`() {
        val g = game(Triple(0, m("castigator"), Pos(5, 3)), Triple(0, m("trench-pilgrim+pistol"), Pos(8, 3)), Triple(1, yeoman, Pos(28, 6)))
        assertEquals(listOf(1), Auras.of(g).single { it.ruleId == "aura-righteousness" }.reached)
        assertFalse(g.righteousPath(g.models[0]))
        val h = game(Triple(0, m("desecrated-saint").with("amass-wealth"), Pos(5, 3)), Triple(0, yeoman, Pos(8, 3)), Triple(1, yeoman, Pos(9, 5)))
        val both = Auras.of(h).filter { it.name == "Amass Wealth" }
        assertEquals(listOf(Reach.ENEMIES to listOf(2), Reach.FRIENDS to listOf(0, 1)), both.map { it.reaches to it.reached })
        assertEquals(1, both.map { it.radius }.distinct().size)
    }

    @Test fun `the Horn reaches only Down enemies that are not ARTIFICIAL, and a Drowned Chorister shows its Wretched ring only beside Wretched that have the rule (Court p27, Naval Raiders p36)`() {
        val artificial = yeoman.copy(keywords = yeoman.keywords + "ARTIFICIAL")
        val g = game(Triple(1, yeoman.with(gear = "horn-of-luxuria"), Pos(5, 3)), Triple(0, yeoman, Pos(7, 3)), Triple(0, artificial, Pos(5, 5)))
        fun reached() = Auras.of(g).single { it.ruleId == "aura-horn" }.reached
        assertEquals(emptyList(), reached())
        g.models[1].status = Status.DOWN; g.models[2].status = Status.DOWN
        assertEquals(listOf(1), reached())
        val alone = game(Triple(0, m("drowned-chorister"), Pos(5, 3)), Triple(1, yeoman, Pos(9, 3)))
        assertTrue(Auras.of(alone).none { it.ruleId == "aura-wretched" })
    }
}
