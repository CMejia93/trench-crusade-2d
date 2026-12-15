package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-15: Heretic Legions (Heretic Legions compendium V1.1 pp.9, 14, 15) and Heretic Naval Raiders (pp.23, 37) rules. */
class Sim15Test {
    private val data = TestShared.data
    private fun game(cover: Set<Pos> = emptySet(), vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { i -> if (Pos(i % 30, i / 30) in cover) Terrain.COVER else Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 3) = Triple(side, key, Pos(x, y))

    @Test fun `Hide - in contact with a terrain piece a Death Commando hides and enemies cannot shoot or charge it until it moves`() {
        val g = game(setOf(Pos(4, 3)), t(0, "death-commando", 3), t(1, "heretic-trooper", 8))
        val hide = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "hide" }
        g.apply(hide, ScriptedRng(List(6) { 6 }))
        assertTrue(g.models[0].hidden)
        g.endActivation(); g.beginActivation(g.models[1])
        val legal = g.legalActions()
        assertTrue(legal.none { (it is Action.Shoot && it.targetId == 0) || (it is Action.Charge && it.targetId == 0) }, "hidden: no Charge or Ranged Attack at it")
        val open = game(emptySet(), t(0, "death-commando", 3), t(1, "heretic-trooper", 8))
        assertTrue(open.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "hide" }, "needs terrain in contact")
    }

    @Test fun `Hide ends when the model moves or an enemy moves within 1 and a half inches`() {
        val g = game(setOf(Pos(4, 3)), t(0, "death-commando", 3), t(1, "heretic-trooper", 12))
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "hide" }, ScriptedRng(List(6) { 6 }))
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first(), SeededRng(2))
        assertFalse(g.models[0].hidden)
        val h = game(setOf(Pos(4, 3)), t(0, "death-commando", 3), t(1, "heretic-trooper", 9))
        h.models[0].hidden = true
        h.endActivation(); h.beginActivation(h.models[1])
        h.apply(h.legalActions().filterIsInstance<Action.Move>().minByOrNull { Math.abs(it.to.x - 4) + Math.abs(it.to.y - 3) }!!, SeededRng(2))
        assertFalse(h.models[0].hidden, "an enemy moved close")
    }

    @Test fun `Sarcophagus Mine - the Trigger ACTION hits everyone within 3 inches, with +1 INJURY DICE within 1, and the bearer is Out`() {
        val g = game(emptySet(), t(0, "heretic-trooper+sarcophagus-mine", 5), t(1, "azeb-skirmisher", 6), t(1, "azeb-skirmisher", 8), t(1, "azeb-skirmisher", 20))
        assertEquals(setOf(1, 2), g.detonateVictims(g.models[0]).map { it.first.id }.toSet())
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "trigger-mine" }, SeededRng(3))
        assertEquals(Status.OUT, g.models[0].status)
        assertTrue("sarcophagus-mine" in g.models[0].usedUp)
    }

    @Test fun `Sarcophagus Mine - it triggers by itself when an enemy finishes a move within 3 inches`() {
        val g = game(emptySet(), t(0, "azeb-skirmisher", 12), t(1, "heretic-trooper+sarcophagus-mine", 5))
        val step = g.legalActions().filterIsInstance<Action.Move>().first { Math.abs(it.to.x - 5) <= 3 }
        g.apply(step, SeededRng(4))
        assertEquals(Status.OUT, g.models[1].status, "the mine went off")
    }

    @Test fun `Price of Greed - an Injury Roll with +1 INJURY DICE per -1 INJURY MODIFIER of the target`() {
        val g = game(emptySet(), t(0, "heretic-priest+price-of-greed", 3), t(1, "azeb-skirmisher+standard-armour", 9))
        val a = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "price-of-greed" && it.targetId == 1 }
        g.apply(a, SeededRng(5))
        assertTrue(g.log!!.any { "Price of Greed" in it && "INJURY DICE" in it })
    }

    @Test fun `Target of Wrath - an enemy that Activates within 12 inches must charge the Tarnished Armour wearer first`() {
        val g = game(emptySet(), t(0, "azeb-skirmisher", 3), t(1, "heretic-trooper+tarnished-armour", 8), t(1, "heretic-trooper", 9, 5))
        val legal = g.legalActions()
        assertTrue(legal.isNotEmpty() && legal.all { it is Action.Charge && it.targetId == 1 }, "$legal")
        val far = game(emptySet(), t(0, "azeb-skirmisher", 3), t(1, "heretic-trooper+tarnished-armour", 25))
        assertTrue(far.legalActions().any { it is Action.Move })
    }

    @Test fun `Kneel Before Me - a Down enemy next to the Standard of Mammon cannot stand up`() {
        val g = game(emptySet(), t(0, "azeb-skirmisher", 3), t(1, "heretic-captain+standard-of-mammon", 4))
        g.endActivation(); g.models[0].status = Status.DOWN
        g.models[0].activated = false
        g.beginActivation(g.models[0], SeededRng(1))
        assertEquals(Status.DOWN, g.models[0].status)
    }

    @Test fun `Dread Harmony - enemy Success Rolls within 8 inches of a Leviathal Chorus become Risky`() {
        val g = game(emptySet(), t(0, "azeb-skirmisher", 3), t(1, "drowned-chorister+leviathal-chorus", 8), t(0, "azeb-skirmisher", 25))
        assertTrue(g.lanxRisky(g.models[0]) && g.dreadHarmony(g.models[0]))
        assertFalse(g.dreadHarmony(g.models[2]))
        assertFalse(g.dreadHarmony(g.models[1]), "its own side is not affected")
    }

    @Test fun `Death From On High - the Tank Palanquin adds 3 inches to the height for Elevated Position`() {
        val g = game(emptySet(), t(0, "heretic-priest+tank-palanquin", 3), t(1, "azeb-skirmisher", 9))
        assertEquals(3, g.elevBonus(g.models[0]))
        assertEquals(0, g.elevBonus(g.models[1]))
    }

    /** A 30 x 8 table with one feature of [kind] on [cells]. */
    private fun terrain(kind: FeatureKind, t: Terrain, cells: Set<Pos>, ms: List<ModelState>, height: (Pos) -> Int = { 0 }): GameState {
        val b = Board(30, 8, List(240) { i -> if (Pos(i % 30, i / 30) in cells) t else Terrain.OPEN }, List(240) { i -> height(Pos(i % 30, i / 30)) },
            features = if (cells.isEmpty()) emptyList() else listOf(TerrainFeature("f", kind, "f", cells)))
        val g = GameState(data, b, ms, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1))
        return g
    }
    private fun m(id: Int, side: Int, key: String, x: Int, y: Int = 3) = ModelState(id, side, id, data.model(key), Pos(x, y))

    @Test fun `Hide also ends when a forced move shifts the model`() {
        val g = game(setOf(Pos(4, 3)), t(0, "heretic-priest", 8), t(0, "death-commando", 3), t(1, "heretic-trooper", 20))
        g.models[1].hidden = true
        val stood = g.models.map { it.pos }
        g.models[1].pos = Pos(3, 4)
        g.hideCheck(Action.Cast("puppet-master", 1), stood)
        assertFalse(g.models[1].hidden)
    }

    @Test fun `Target of Wrath - a wearer that can only be reached across Dangerous terrain does not force the charge`() {
        val wire = (0 until 8).map { Pos(6, it) }.toSet()
        val g = terrain(FeatureKind.BARBED_WIRE, Terrain.DANGEROUS, wire, listOf(m(0, 0, "azeb-skirmisher", 3), m(1, 1, "heretic-trooper+tarnished-armour", 9)))
        g.beginActivation(g.models[0])
        assertTrue(g.legalActions().any { it is Action.End }, "free to do something else")
    }

    @Test fun `Slow and Creeping - a Trench Ghost Dashes 3 inches`() {
        val g = game(emptySet(), t(0, "heretic-trooper+slow-and-creeping", 3), t(1, "azeb-skirmisher", 28))
        assertEquals(3, g.dashBudget())
        assertTrue(g.moveBudget() > 3, "the Move ACTION is not slowed")
    }

    @Test fun `Puppet Master - moves an enemy off a ledge and it takes the Falling Injury Roll`() {
        // x 10 and beyond is 4" lower: the victim stands on the edge
        val g = terrain(FeatureKind.RAISED_GROUND, Terrain.OPEN, emptySet(), listOf(m(0, 0, "heretic-priest", 5), m(1, 1, "azeb-skirmisher", 9))) { if (it.x < 10) 4 else 0 }
        g.beginActivation(g.models[0])
        val a = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "puppet-master" && it.targetId == 1 }
        g.apply(a, ScriptedRng(listOf(6, 6, 3) + List(20) { 4 }))
        assertEquals(10, g.models[1].pos.x, "it goes over the edge and stops there: ${g.models[1].pos}")
        assertTrue(g.log!!.any { "falls 4" in it }, g.log.toString())
        assertTrue("puppet-master" in g.models[0].def.abilities && !g.act.ended)
    }

    @Test fun `Puppet Master - a straight line only, stopped by walls and other models, and a failed roll ends the Activation`() {
        val g = game(setOf(), t(0, "heretic-priest", 3), t(1, "azeb-skirmisher", 9), t(1, "azeb-skirmisher", 11))
        val lines = g.puppetLines(g.models[1], 3)
        assertTrue(Pos(12, 3) !in lines, "another model is in the way")
        assertTrue(Pos(6, 3) in lines && lines.keys.all { Math.hypot(it.x - 9.0, it.y - 3.0) <= 3.0 })
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "puppet-master" }, ScriptedRng(List(6) { 1 }))
        assertTrue(g.act.ended)
    }

    @Test fun `Abyssal Armour - water is Open terrain, gives Cover and lets the Commando Fade`() {
        val pond = (5..8).flatMap { x -> (2..5).map { Pos(x, it) } }.toSet()
        val g = terrain(FeatureKind.SWAMP, Terrain.DANGEROUS, pond, listOf(m(0, 0, "abyssal-commando+reinforced-armour+abyssal-armour", 4), m(1, 0, "abyssal-commando", 4, 5), m(2, 1, "azeb-skirmisher", 20)))
        val (armoured, plain) = g.models
        assertFalse(g.dangerousTo(Pos(5, 3), armoured)); assertTrue(g.dangerousTo(Pos(5, 3), plain))
        assertTrue(g.inWaterCover(armoured)); assertFalse(g.inWaterCover(plain))
        g.pathMover = armoured; assertEquals(Geometry.UNIT, g.stepCost(Pos(4, 3), Pos(5, 3)))
        g.pathMover = plain; assertEquals(2 * Geometry.UNIT, g.stepCost(Pos(4, 3), Pos(5, 3)))
        g.beginActivation(armoured)
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "fade" })
    }

    @Test fun `Golden Calf Altar - the ground within 3 inches of its bearer is Difficult for enemies only`() {
        val g = game(emptySet(), t(0, "azeb-skirmisher", 3), t(1, "heretic-trooper+golden-calf-altar", 10), t(1, "heretic-trooper", 12))
        g.pathMover = g.models[0]
        assertEquals(2 * Geometry.UNIT, g.stepCost(Pos(7, 3), Pos(8, 3)))
        assertEquals(Geometry.UNIT, g.stepCost(Pos(3, 3), Pos(4, 3)))
        g.pathMover = g.models[2]
        assertEquals(Geometry.UNIT, g.stepCost(Pos(7, 3), Pos(8, 3)))
    }

    @Test fun `Kneel Before Me - a failed roll after a charge leaves the charger Down`() {
        val g = game(emptySet(), t(0, "azeb-skirmisher", 3), t(1, "heretic-captain+standard-of-mammon", 8))
        g.apply(Action.Charge(1), ScriptedRng(listOf(6) + List(12) { 1 }))
        assertEquals(Status.DOWN, g.models[0].status)
        assertTrue(g.act.ended)
    }
}
