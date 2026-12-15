package tc.engine.play

import tc.engine.data.ModelDef
import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Motion
import tc.engine.sim.NoChoice
import tc.engine.sim.Pos
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.beginActivation
import tc.engine.sim.startTurn
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * APP-43 E0 and E2 (docs/plans/2026-12-13-3d-projectiles-and-status-effects.md): the effects listed on a model come from the engine's state,
 * every one has its printed rule text, and a change pops once.
 */
class StatusEffectsTest {
    private val data = TestShared.data
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, activate: Int = 0): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); if (activate >= 0) g.beginActivation(models[activate])
        return g
    }
    private fun ids(g: GameState, i: Int, heart: Boolean = false) = StatusEffects.of(g, g.models[i], heart).map { it.id }

    @Test fun `markers are listed with their count, Blessing first, and go when spent (Rulebook p14, Black Grail p6)`() {
        val g = game(Triple(0, m("yeoman"), Pos(5, 3)), Triple(1, m("yeoman"), Pos(25, 3)))
        val t = g.models[1]
        assertEquals(emptyList(), ids(g, 1))
        t.blood = 1   // what Raining Blood leaves on each target
        assertEquals(1, StatusEffects.of(g, t).single { it.id == "blood" }.count)
        t.infection = 2; t.blessing = 3
        val e = StatusEffects.of(g, t)
        assertEquals(listOf("blessing", "blood", "infection"), e.map { it.id })
        assertEquals(StatusEffect.Kind.BUFF, e[0].kind); assertEquals(StatusEffect.Kind.DEBUFF, e[2].kind)
        assertEquals("☣ Infection 2", e[2].line)
        t.blessing = 0
        assertFalse("blessing" in ids(g, 1), "a spent Blessing Marker is no longer listed")
    }

    @Test fun `Aim lasts for the rest of the active model's Activation only (New Antioch p21, Sniper Priest)`() {
        val g = game(Triple(0, m("yeoman"), Pos(5, 3)), Triple(0, m("yeoman"), Pos(7, 3)), Triple(1, m("yeoman"), Pos(25, 3)))
        g.act.aimed = true
        assertTrue("aim" in ids(g, 0)); assertFalse("aim" in ids(g, 1), "only the active model aims")
        assertEquals(StatusEffect.Until.ACTIVATION, StatusEffects.of(g, g.models[0]).single { it.id == "aim" }.until)
        g.models[0].activated = true
        g.beginActivation(g.models[1])
        assertFalse("aim" in ids(g, 0), "gone once its Activation is over")
    }

    @Test fun `your armed Black Heart shows on your active model only, and an AI cast gives its model a pop`() {
        val g = game(Triple(0, m("yeoman"), Pos(5, 3)), Triple(1, m("yeoman"), Pos(25, 3)))
        assertTrue("black-heart" in ids(g, 0, heart = true)); assertFalse("black-heart" in ids(g, 0))
        assertFalse("black-heart" in ids(g, 1, heart = true), "not on a model that is not active")
        val pops = EffectPops()
        val v = view(listOf(mv(1)))
        pops.see(v, nowMs = 0)
        val cast = Fx(7, Motion.Special(1, "Black Heart", spell = "black-heart"), 800, byAi = true, text = "")
        pops.see(v, cast, fxStartMs = 100, nowMs = 100)
        pops.see(v, cast, fxStartMs = 100, nowMs = 120)
        val live = pops.live(150)
        assertEquals(1, live.size, "one pop for one cast, however often the view is seen")
        assertEquals(1, live[0].first.modelId); assertTrue(live[0].first.text.contains("Black Heart"))
    }

    @Test fun `other lasting effects - fortified, Diving Charge, TOUGH spent, lured`() {
        val g = game(Triple(0, m("yeoman"), Pos(5, 3)), Triple(1, m("yeoman"), Pos(25, 3)))
        val a = g.models[0]
        a.fortified = true; a.divingBonus = true; a.toughUsed = true; a.lured = g.models[1]
        val e = StatusEffects.of(g, a).associateBy { it.id }
        assertEquals(StatusEffect.Until.MOVE, e.getValue("fortified").until)
        assertEquals(StatusEffect.Until.NEXT_MELEE, e.getValue("diving").until)
        assertEquals(StatusEffect.Kind.MARKER, e.getValue("tough-spent").kind)
        assertEquals(StatusEffect.Kind.DEBUFF, e.getValue("lured").kind)
        assertEquals(emptyList(), StatusEffects.of(g, a.also { it.status = Status.OUT }), "a model taken Out shows nothing")
    }

    @Test fun `Onward Christian Soldiers is listed on NEW ANTIOCH models within 8 inches of a Trench Cleric`() {
        val g = game(Triple(0, m("trench-cleric"), Pos(5, 3)), Triple(0, m("yeoman"), Pos(8, 3)), Triple(0, m("yeoman"), Pos(20, 3)), Triple(1, m("yeoman"), Pos(28, 3)))
        assertTrue("aura-onward" in ids(g, 1)); assertFalse("aura-onward" in ids(g, 2))
        assertTrue(StatusEffects.of(g, g.models[1]).single { it.id == "aura-onward" }.text.isNotEmpty())
    }

    @Test fun `every effect has its printed rule text`() {
        for (id in StatusEffects.SOURCES.keys) {
            val t = assertNotNull(StatusEffects.ruleText(id), "no rule text for status effect '$id'")
            assertTrue(t.second.length > 20, "'$id': text too short: ${t.second}")
        }
    }

    @Test fun `the icon row shows at most four, buffs first, and counts the rest`() {
        val g = game(Triple(0, m("yeoman"), Pos(5, 3)), Triple(1, m("yeoman"), Pos(25, 3)))
        val a = g.models[0]
        a.blood = 2; a.blessing = 1; a.fortified = true; a.toughUsed = true; a.divingBonus = true
        val (row, more) = StatusEffects.shown(StatusEffects.of(g, a))
        assertEquals(3, row.size); assertEquals(2, more)
        assertEquals(StatusEffect.Kind.BUFF, row.first().kind)
    }

    @Test fun `withBlackHeart - arming on the screen adds the icon to your active model and disarming takes it off`() {
        val v = view(listOf(mv(0), mv(1))).copy(activeId = 0)
        val armed = StatusEffects.withBlackHeart(v, true)
        assertEquals(listOf("black-heart"), armed.models[0].effects.map { it.id })
        assertTrue(StatusEffects.withBlackHeart(armed, true) === armed, "unchanged views are not copied")
        assertEquals(emptyList(), StatusEffects.withBlackHeart(armed, false).models[0].effects)
        assertTrue(StatusEffects.withBlackHeart(v.copy(activeId = 1), true).models[1].effects.isEmpty(), "never on the opponent's model")
    }

    // ---- E1: icons hide with a model hidden behind a wall in 3D ---------------------------------------------------------------------------

    @Test fun `TableCamera sees - a ridge between the camera and a point hides it, the open table does not`() {
        val w = 24; val h = 14
        val heights = List(w * h) { i -> if (i % w == 12) 10 else 0 }
        val ridge = Board(w, h, List(w * h) { Terrain.OPEN }, heights)
        val cam = TableCamera(w, h)
        assertTrue(cam.eye.x > 12, "the default camera looks from the high-x side")
        val far = V3(4.5, 1.5, 7.5); val near = V3(18.5, 1.5, 7.5)
        assertFalse(cam.sees(far, ridge)); assertTrue(cam.sees(near, ridge))
        assertTrue(cam.sees(far, Board.open(w, h)))
    }

    // ---- E2: pops played once ---------------------------------------------------------------------------------------------------------------

    private fun eff(id: String, count: Int = 0) = StatusEffect(id, id, if (id == "blood") StatusEffect.Kind.DEBUFF else StatusEffect.Kind.BUFF, count, icon = if (id == "blood") "🩸" else "⌖")
    private fun mv(id: Int, vararg e: StatusEffect) = ModelView(id, 'A', "m$id", id == 0, Pos(id, 0), Status.ACTIVE, 0, 6, false, 10, effects = e.toList())
    private fun view(models: List<ModelView>) = ViewState.EMPTY.copy(models = models)

    @Test fun `changes - a new effect or a higher count is a gain, a missing one or a lower count a loss`() {
        val c = StatusEffects.changes(listOf(eff("blood", 1), eff("aim")), listOf(eff("blood", 3)))
        assertEquals(2, c.size)
        assertTrue(c[0].gained); assertEquals(2, c[0].delta); assertEquals("+2 🩸", c[0].text)
        assertFalse(c[1].gained); assertEquals("aim", c[1].effect.id)
        assertEquals("-1 🩸", StatusEffects.changes(listOf(eff("blood", 2)), listOf(eff("blood", 1))).single().text)
    }

    @Test fun `pops - none for the first view, one per change, never repeated for a view seen again`() {
        val p = EffectPops()
        p.see(view(listOf(mv(0, eff("blood", 1)), mv(1))), nowMs = 0)
        assertEquals(emptyList(), p.live(10), "the first view is only the baseline")
        val v2 = view(listOf(mv(0, eff("blood", 2)), mv(1, eff("aim"))))
        p.see(v2, nowMs = 100)
        assertEquals(setOf(0 to "+1 🩸", 1 to "⌖ aim"), p.live(150).map { it.first.modelId to it.first.text }.toSet())
        p.see(v2, nowMs = 200); p.see(v2, nowMs = 300)
        assertEquals(2, p.live(310).size, "the same view again starts nothing")
        assertTrue(p.busy(650)); assertFalse(p.busy(800), "a pop lasts ${EffectPops.POP_MS} ms")
        assertEquals(emptyList(), p.live(800))
    }

    @Test fun `pops - a model hit by the attack playing pops when the blow lands (APP-51 dice timeline)`() {
        val p = EffectPops()
        p.see(view(listOf(mv(0), mv(1))), nowMs = 0)
        val sfx = StrikeFx(AttackFx.RIFLE, hitAt = 0.5f)
        val shot = Fx(3, Motion.Strike(0, 1, "rifle", true, "hit", Status.ACTIVE, sfx), 2000, byAi = true, text = "")
        p.see(view(listOf(mv(0), mv(1, eff("blood", 1)))), shot, fxStartMs = 1000, nowMs = 1000)
        assertEquals(emptyList(), p.live(1500), "not before the blow lands")
        val l = p.live(2100)
        assertEquals(1, l.size); assertEquals(2000L, l[0].first.startMs)
    }
}
