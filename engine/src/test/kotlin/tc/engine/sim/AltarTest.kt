package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Altar of Torment (Glory Item Cartulary of the V1.1 rulebook): Pain Engine, deployment as a 60mm impassable piece, the Wrack with Pain and Submit ACTIONS,
 * and the Sin Markers next to the Altar that pay for Goetic Spells.
 */
class AltarTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun with(id: String, vararg extra: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + extra) }
    private fun carrier(): ModelDef = data.model("yoke-fiend").let { it.copy(gear = it.gear + "altar-of-torment") }

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    /** A game where side 0 owns a placed Altar at (1,3) (cells 1..2 x 3..4, inside its zone) holding a Tortured model when `tortured`. */
    private fun altarGame(tortured: Boolean, vararg more: Triple<Int, ModelDef, Pos>): Pair<GameState, GameState.Altar> {
        val g = game(Triple(0, data.model("yoke-fiend"), p(3, 3)), *more, Triple(0, data.model("wretched"), p(20, 6)))
        val al = g.setUpPainEngine(g.models[0], false)
        g.setAltar(al, p(1, 3))
        if (tortured) { val w = g.models.last(); w.status = Status.OUT; w.freed = true; al.victim = w }
        return g to al
    }

    /** Sets [al] up at [anchor]; a model whose base would lie over its right-hand cells first moves right, inside its own cell, until it stands just clear of it. */
    private fun GameState.setAltar(al: GameState.Altar, anchor: Pos) {
        for (m in models) if (altarCells(anchor).any { Geometry.baseToCell(m.at, rad(m), it) <= 0.0 })
            m.at = Pt(((anchor.x + 2 + rad(m)) * Geometry.UNIT).toInt() + 1, m.at.y)
        placeAltar(al, anchor)
    }

    private fun activate(g: GameState, i: Int) { if (g.active !== g.models[i]) g.beginActivation(g.models[i]) }

    private class Wrack(val dice: Int, val spend: Int = 0) : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
        override fun wrackWithPain(g: GameState, actor: ModelState, altar: GameState.Altar) = dice to spend
    }

    // ---- the piece itself ----------------------------------------------------------------------------------------------------------------------
    @Test fun `an Altar is impassable terrain and the table it stands on is left untouched`() {
        val g = game(Triple(0, data.model("yoke-fiend"), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)))
        val before = g.board
        val al = g.setUpPainEngine(g.models[0], false)
        g.setAltar(al, p(1, 3))
        for (c in listOf(p(1, 3), p(2, 3), p(1, 4), p(2, 4))) assertFalse(g.board.passable(c), "$c is part of the Altar")
        assertTrue(g.board.passable(p(3, 3)))
        assertTrue(before.passable(p(1, 3)), "the shared board object is never changed (games run side by side on one table)")
        assertFalse(g.legalActions().any { it is Action.Move && it.to in al.cells }, "nothing can move onto an Altar")
    }

    @Test fun `an Altar is a terrain piece at least half an inch high, so it gives Cover to a model in contact with it`() {
        val g = game(Triple(0, data.model("yoke-fiend"), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)))
        g.setAltar(g.setUpPainEngine(g.models[0], false), p(1, 3))
        assertTrue(g.board.targetInCover(p(8, 3), p(0, 3)), "a target hugging the far side of the Altar is in Cover")
        assertFalse(g.board.targetInCover(p(14, 3), p(8, 3)), "a target in front of it, with the Altar behind, is not")
    }

    // ---- Pain Engine ---------------------------------------------------------------------------------------------------------------------
    @Test fun `Pain Engine tortures one friendly Wretched, which leaves the warband without being a casualty`() {
        val g = game(Triple(0, carrier(), p(2, 3)), Triple(0, data.model("wretched"), p(2, 4)), Triple(0, data.model("wretched-arquebus"), p(2, 5)), Triple(1, data.model("wretched"), p(25, 3)))
        val al = g.setUpPainEngine(g.models[0], true)
        assertTrue(al.tortured)
        val v = al.victim!!
        assertEquals(0, v.side)
        assertEquals(Status.OUT, v.status); assertTrue(v.freed)
        assertEquals(0, g.score(1), "a Wretched that left the warband is not a casualty (no ducats for the enemy)")
        assertEquals(1, g.models.count { it.side == 0 && it.def.id.startsWith("wretched") && it.alive }, "the other Wretched stays")
        assertTrue(v.def.id == "wretched" || data.totalCost(v.def) <= data.totalCost(data.model("wretched-arquebus")), "the cheapest Wretched is taken")
    }

    @Test fun `declining the Pain Engine leaves the Altar empty and no Wretched is lost`() {
        val g = game(Triple(0, carrier(), p(2, 3)), Triple(0, data.model("wretched"), p(2, 4)), Triple(1, data.model("wretched"), p(25, 3)))
        val al = g.setUpPainEngine(g.models[0], false)
        assertFalse(al.tortured)
        assertTrue(g.models[1].alive)
    }

    @Test fun `a warband without a Wretched has nothing to torture`() {
        val g = game(Triple(0, carrier(), p(2, 3)), Triple(1, data.model("wretched"), p(25, 3)))
        assertFalse(g.setUpPainEngine(g.models[0], true).tortured)
    }

    // ---- deployment -----------------------------------------------------------------------------------------------------------------------
    @Test fun `deployment sets the Altar up wholly inside the Deployment Zone after its carrier and later models stay off it`() {
        val b = Board(24, 10, List(240) { Terrain.OPEN })
        val models = listOf(
            ModelState(0, 0, 0, carrier(), p(-1, -1)), ModelState(1, 0, 1, data.model("wretched"), p(-1, -1)), ModelState(2, 0, 2, data.model("yoke-fiend"), p(-1, -1)),
            ModelState(3, 1, 3, data.model("yoke-fiend"), p(-1, -1)), ModelState(4, 1, 4, data.model("wretched"), p(-1, -1)),
        )
        val g = GameState(data, b, models, 5, cache, ArrayList())
        val order = Deployment.run(g, SeededRng(3), null) { error("the AI deploys everything") }
        val al = g.altars.single()
        assertTrue(al.placed)
        assertEquals(4, al.cells.size)
        assertTrue(al.cells.all { Deployment.isLeft(g, 0).let { left -> if (left) it.x < Deployment.ZONE_DEPTH else it.x >= 24 - Deployment.ZONE_DEPTH } }, "wholly within side 0's Deployment Zone")
        assertTrue(al.tortured, "the AI uses the Pain Engine")
        assertEquals(Status.OUT, models[1].status, "the only Wretched of side 0 was tortured")
        assertTrue(models.filter { it.alive }.none { it.pos in al.cells }, "no model stands on the Altar")
        assertTrue(order.any { it.contains("Altar of Torment set up") })
        assertFalse(g.board.passable(al.cells.first()))
    }

    @Test fun `a player chooses the Pain Engine and where the Altar goes`() {
        val b = Board(24, 10, List(240) { Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, carrier(), p(-1, -1)), ModelState(1, 0, 1, data.model("wretched"), p(-1, -1)), ModelState(2, 1, 2, data.model("yoke-fiend"), p(-1, -1)))
        val g = GameState(data, b, models, 5, cache, ArrayList())
        var asked: Set<Pos> = emptySet()
        val hooks = object : AltarHooks {
            override fun torture(carrier: ModelState) = false
            override fun place(carrier: ModelState, anchors: Set<Pos>): Pos { asked = anchors; return anchors.first { it.y == 7 } }
        }
        Deployment.run(g, SeededRng(3), 0, hooks) { rem -> DeployChoice.Place(rem.first(), Deployment.allowedCells(g, rem.first()).first()) }
        val al = g.altars.single()
        assertFalse(al.tortured)
        assertTrue(models[1].alive)
        assertEquals(7, al.cells.minOf { it.y })
        assertTrue(asked.isNotEmpty())
        assertTrue(asked.all { a -> listOf(a, p(a.x + 1, a.y), p(a.x, a.y + 1), p(a.x + 1, a.y + 1)).all { it.x < Deployment.ZONE_DEPTH || it.x >= 24 - Deployment.ZONE_DEPTH } })
    }

    @Test fun `a game that is not deployed by hand sets every Altar up for the AI`() {
        val g = game(Triple(0, carrier(), p(2, 3)), Triple(0, data.model("wretched"), p(2, 5)), Triple(1, data.model("wretched"), p(27, 3)))
        g.autoAltars()
        val al = g.altars.single()
        assertTrue(al.placed && al.tortured)
        assertTrue(al.cells.none { g.occupied(it) })
        g.autoAltars()
        assertEquals(1, g.altars.size, "an Altar is not set up twice")
    }

    @Test fun `an Altar is never set up on a model already deployed`() {
        // SIM-49; Altar of Torment (Rulebook, Glory Item Cartulary): it is Impassable terrain, so no model's base can be under it
        val g = game(Triple(0, carrier(), p(2, 6)), Triple(0, data.model("sorcerer"), p(1, 4)), Triple(1, data.model("wretched"), p(27, 3)))
        val anchors = g.altarAnchors(0)
        assertEquals(setOf(p(0, 0), p(1, 0), p(0, 1), p(1, 1)), anchors, "the Sorcerer's 50mm base takes rows 3 to 5 of the zone, the carrier's rows 5 to 7")
        assertEquals(anchors, g.batteryAnchors(0), "a gun battery is set up by the same rule")
        g.autoAltars()
        val al = g.altars.single()
        assertTrue(al.placed)
        for (m in g.models.filter { it.onTable }) assertTrue(al.cells.none { Geometry.baseToCell(m.at, g.rad(m), it) <= 0.0 }, "the AI's Altar is clear of ${m.def.name}")
    }

    // ---- Wrack with Pain --------------------------------------------------------------------------------------------------------------------
    @Test fun `a DEMONIC model beside an Altar holding a Tortured model can Wrack with Pain`() {
        val (g, al) = altarGame(true)
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "wrack" })
        al.victim = null
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "wrack" }, "an empty Altar cannot be wracked")
    }

    @Test fun `only a DEMONIC model, or a Wretched with Mutual Satisfaction, near the Altar can Wrack`() {
        val (g, _) = altarGame(true, Triple(0, data.model("lieutenant"), p(3, 4)), Triple(0, with("wretched", "mutual-satisfaction"), p(1, 5)), Triple(0, data.model("wretched"), p(2, 5)))
        fun can(i: Int): Boolean { activate(g, i); return g.legalActions().any { it is Action.Cast && it.spell == "wrack" } }
        assertTrue(can(0))
        assertFalse(can(1), "the Lieutenant is not DEMONIC")
        assertTrue(can(2), "Mutual Satisfaction lets a Wretched wrack")
        assertFalse(can(3), "an ordinary Wretched cannot")
    }

    @Test fun `Wrack with Pain needs the model within one inch of the Altar and the Altar to be its own`() {
        val far = game(Triple(0, data.model("yoke-fiend"), p(15, 3)), Triple(0, data.model("wretched"), p(20, 6)))
        val al = far.setUpPainEngine(far.models[0], false); far.setAltar(al, p(1, 3)); al.victim = far.models[1]
        assertFalse(far.legalActions().any { it is Action.Cast && it.spell == "wrack" }, "5 inches away")
        val foe = game(Triple(1, data.model("yoke-fiend"), p(3, 3)), Triple(0, carrier(), p(0, 0)), Triple(0, data.model("wretched"), p(20, 6)))
        val mine = foe.setUpPainEngine(foe.models[1], false); foe.setAltar(mine, p(1, 3)); mine.victim = foe.models[2]
        foe.models[0].activated = false; foe.beginActivation(foe.models[0])   // side 1's model, the first activation of the turn was side 0's
        assertFalse(foe.legalActions().any { it is Action.Cast && it.spell == "wrack" }, "a model cannot work the enemy's Altar")
    }

    @Test fun `Wrack with Pain puts 2 Sin Markers next to the Altar for each INJURY DICE added`() {
        val (g, al) = altarGame(true)
        g.choosers[0] = Wrack(2)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(2, 2, 2, 2)))   // 4 dice, best two kept: 4 -> a Minor Hit
        assertEquals(4, al.sin)
        assertEquals(1, al.blood, "a Minor Hit places a Blood Marker next to the Altar, not on a model")
        assertNotNull(al.victim)
        assertEquals(0, g.models[0].sin, "the Sin Markers are next to the Altar, not on the model")
    }

    @Test fun `no INJURY DICE added means no Sin Markers`() {
        val (g, al) = altarGame(true)
        g.choosers[0] = Wrack(0)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(1, 2)))
        assertEquals(0, al.sin)
        assertNotNull(al.victim)
    }

    @Test fun `at most 3 INJURY DICE can be added`() {
        val (g, al) = altarGame(true)
        g.choosers[0] = Wrack(5)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(1, 1, 1, 1, 1)))
        assertEquals(6, al.sin, "capped at +3 INJURY DICE: 6 Sin Markers")
    }

    @Test fun `a Down result on the Injury Table counts as a Minor Hit for the Tortured model`() {
        val (g, al) = altarGame(true)
        g.choosers[0] = Wrack(0)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(4, 4)))   // 8 would be Down
        assertEquals(1, al.blood, "Down became a Minor Hit: one Blood Marker")
        assertNotNull(al.victim, "the Tortured model is still there")
        assertEquals(Status.OUT, al.victim!!.status, "it never comes back to the table")
    }

    @Test fun `an Out of Action result ends the torture and removes the Blood Markers next to the Altar, but the Sin Markers stay`() {
        val (g, al) = altarGame(true)
        al.blood = 3
        g.choosers[0] = Wrack(1)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(6, 6, 6)))   // 3 dice, best two: 12
        assertNull(al.victim, "the Altar no longer holds a Tortured model")
        assertEquals(0, al.blood)
        assertEquals(2, al.sin)
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "wrack" })
    }

    @Test fun `Blood Markers next to the Altar can be spent for INJURY DICE, which earn no Sin Markers`() {
        val (g, al) = altarGame(true)
        al.blood = 2
        g.choosers[0] = Wrack(0, 2)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(1, 1, 1, 1)))   // 4 dice rolled: 2 + 2 spent
        assertEquals(0, al.sin)
        assertEquals(1, al.blood, "2 spent, then the Minor Hit adds 1")
    }

    @Test fun `the Tortured model's armour counts against the roll`() {
        val (g, al) = altarGame(true)
        al.victim = ModelState(99, 0, 9, data.model("hell-knight"), p(-1, -1)).also { it.status = Status.OUT; it.freed = true }
        val armour = tc.engine.rules.Resolver.armourOf(data, "hell-knight")
        assertTrue(armour >= 2, "a Hell Knight is armoured")
        g.choosers[0] = Wrack(0)
        g.apply(Action.Cast("wrack", -1, 0, "0"), ScriptedRng(listOf(5, 4)))   // 9 without armour is Out of Action
        assertNotNull(al.victim, "armour ${minOf(3, armour)} brings a 9 below Out of Action")
    }

    // ---- Submit ---------------------------------------------------------------------------------------------------------------------------
    @Test fun `a Wretched within 1 inch of an empty Altar can Submit, which removes it and fills the Altar`() {
        val (g, al) = altarGame(false, Triple(0, data.model("wretched"), p(3, 4)))
        g.beginActivation(g.models[1])
        val sub = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "submit" }
        g.apply(sub, SeededRng(1))
        val w = g.models[1]
        assertEquals(Status.OUT, w.status); assertTrue(w.freed)
        assertTrue(al.tortured && al.victim === w)
        assertTrue(g.act.ended, "a model that leaves the battlefield cannot act further")
        assertEquals(0, g.score(1), "not a casualty")
    }

    @Test fun `Submit is only for a Wretched and only at an empty Altar`() {
        val (g, al) = altarGame(false, Triple(0, data.model("lieutenant"), p(3, 4)), Triple(0, data.model("wretched"), p(1, 5)))
        g.beginActivation(g.models[1])
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "submit" }, "a Lieutenant cannot Submit")
        g.beginActivation(g.models[2])
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "submit" })
        al.victim = g.models.last()
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "submit" }, "the Altar already holds a Tortured model")
    }

    @Test fun `after a Submit the Altar can be wracked`() {
        val (g, al) = altarGame(false, Triple(0, data.model("wretched"), p(3, 4)))
        g.models[0].activated = false   // let the second model go first, then the Fiend
        g.beginActivation(g.models[1])
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "submit" }, SeededRng(1))
        g.beginActivation(g.models[0])
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "wrack" })
        assertTrue(al.tortured)
    }

    // ---- the Sin Markers next to the Altar pay for Goetic Spells -----------------------------------------------------------------------------
    @Test fun `Sin Markers next to the Altar count as if next to a friendly DEMONIC model`() {
        val g = game(Triple(0, with("yoke-fiend", "charm-of-acedia"), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)))
        val al = g.setUpPainEngine(g.models[0], false); g.setAltar(al, p(1, 3))
        assertFalse(g.castOptions(g.models[0]).any { it.spell == "charm-of-acedia" }, "no Sin Markers anywhere")
        al.sin = 2
        assertEquals(2, g.spellBlood(0))
        assertEquals(0, g.spellBlood(1))
        assertTrue(g.castOptions(g.models[0]).any { it.spell == "charm-of-acedia" })
    }

    @Test fun `a spell spends the Altar's Sin Markers first and then the model's own`() {
        val g = game(Triple(0, with("yoke-fiend", "charm-of-acedia"), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)))
        val al = g.setUpPainEngine(g.models[0], false); g.setAltar(al, p(1, 3))
        al.sin = 1; g.models[0].sin = 2
        g.apply(Action.Cast("charm-of-acedia", -1, 1), SeededRng(1))
        assertEquals(0, al.sin, "the Altar paid")
        assertEquals(2, g.models[0].sin, "the model kept its own")
        assertTrue(g.models[0].acedia)
        g.models[0].spellsCast.clear(); g.models[0].acedia = false
        g.apply(Action.Cast("charm-of-acedia", -1, 1), SeededRng(1))
        assertEquals(1, g.models[0].sin, "with the Altar empty the model's own Sin Marker pays")
    }

    @Test fun `the enemy cannot spend the Sin Markers next to an Altar`() {
        val g = game(Triple(1, with("yoke-fiend", "charm-of-acedia"), p(3, 3)), Triple(0, carrier(), p(0, 0)))
        val al = g.setUpPainEngine(g.models[1], false); g.setAltar(al, p(1, 3)); al.sin = 4
        assertEquals(0, g.spellBlood(1))
        assertEquals(4, g.spellBlood(0))
    }

    // ---- the AI --------------------------------------------------------------------------------------------------------------------------------
    @Test fun `the AI always adds the full +3 INJURY DICE`() {
        val (g, al) = altarGame(true)
        assertEquals(3, g.autoWrack(al), "the Sin Markers are what the Altar is for, and another Wretched can Submit")
        al.victim = null
        assertEquals(0, g.autoWrack(al), "nothing to wrack")
    }
}
