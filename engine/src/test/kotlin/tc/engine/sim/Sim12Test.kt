package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** SIM-12: Fireteam Activations (Rulebook p.26), the Observer (Mercenaries p.10) and the Sultanate's variants (Sultanate compendium V1.1 pp.8-23). */
class Sim12Test {
    private val data = TestShared.data

    /** Takes the option or cell a test fixes, else what the AI would. */
    private class Pick(val option: Int? = null, val cell: ((CellCard) -> Pos)? = null) : BloodChooser by NoChoice {
        val asked = ArrayList<String>()
        override fun choose(g: GameState, card: ChoiceCard): Int { asked += card.title; return option ?: card.suggested }
        override fun chooseCell(g: GameState, card: CellCard): Pos { asked += card.title; return cell?.invoke(card) ?: card.suggested }
    }
    private fun game(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice, terrain: Map<Pos, Terrain> = emptyMap(), heights: Map<Pos, Int> = emptyMap(), start: Boolean = true): GameState {
        val w = 40; val h = 16
        val b = Board(w, h, List(w * h) { terrain[Pos(it % w, it / w)] ?: Terrain.OPEN }, List(w * h) { heights[Pos(it % w, it / w)] ?: 0 })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.startTurn(SeededRng(1))
        if (start) g.beginActivation(g.models[0])
        return g
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))
    private fun casts(g: GameState, id: String) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == id }
    private fun ones(n: Int = 60) = List(n) { 1 }

    // ---------- FIRETEAM (Rulebook p.26) ----------
    @Test fun `a Fireteam is Activated at once and a failed roll of one ends both (Rulebook p26)`() {
        fun start(): GameState = game(t(0, "yeoman+fireteam-a", 3), t(0, "yeoman+fireteam-a", 9), t(1, "azeb-skirmisher", 30), start = false).also {
            it.beginActivation(it.models[0]); assertSame(it.models[1], it.followerFor(it.models[0])); it.beginPair(it.models[0], it.models[1], SeededRng(1)) }
        val g = start()
        assertSame(g.models[0], g.active, "the model the player picked acts first")
        assertTrue(g.models.take(2).all { it.activated })
        g.apply(casts(g, FAITHFUL_SWITCH).single(), SeededRng(1)); assertSame(g.models[1], g.active)
        g.endAct(EndReason.RISKY_FAILED, "test"); g.endActivation()
        assertTrue(g.resumePair()); assertTrue(g.act.ended, "the other Activation ends too")
        g.endActivation(); assertFalse(g.resumePair()); assertNull(g.jointTeam)

        val h = start()
        h.act.endChosen = true; h.endActivation()
        assertTrue(h.resumePair()); assertFalse(h.act.ended, "a chosen end is a switch to the partner")
    }

    @Test fun `Concentrated Attack needs a hit in the same joint Activation (New Antioch p6)`() {
        val g = game(t(0, "yeoman+bolt-action-rifle+fireteam-a", 5), t(0, "yeoman+fireteam-a", 5, 7), t(1, "yeoman", 9))
        g.resolveAttack(g.models[0], data.weapon("bolt-action-rifle"), g.models[2], ScriptedRng(listOf(6, 6) + ones()))
        assertFalse(g.concentrated(g.models[1], g.models[2]))
        g.jointTeam = "A"
        g.resolveAttack(g.models[0], data.weapon("bolt-action-rifle"), g.models[2], ScriptedRng(listOf(6, 6) + ones()))
        assertTrue(g.concentrated(g.models[1], g.models[2]))
    }

    @Test fun `Killing Squad and Enslaved Mind - the rosters allow one pair each (Sultanate p17, p23)`() {
        fun errors(variant: String?, vararg e: String) = Rosters.validate(data, Roster("t", e.groupingBy { it }.eachCount(), 700, variant = variant)).map { it.text }.filter { "Squad" in it || "Enslaved" in it || "Fireteam" in it }
        assertTrue(errors("fidai", "janissary+fireteam-a", "azeb-skirmisher+fireteam-a").isEmpty())
        assertTrue(errors("fidai", "janissary+fireteam-a", "janissary+fireteam-a", "azeb-skirmisher+fireteam-a").any { "exactly two" in it })
        assertTrue(errors(null, "janissary+fireteam-a", "azeb-skirmisher+fireteam-a").any { "only the Fida'i" in it })
        assertTrue(errors("wisdom", "takwin-homunculus+formula-enslaved-mind", "janissary+enslaved-partner").isEmpty())
        assertTrue(errors("wisdom", "takwin-homunculus", "janissary+enslaved-partner").any { "no Takwin Homunculus" in it })
        val g = game(t(0, "takwin-homunculus+formula-enslaved-mind", 3), t(0, "janissary+enslaved-partner", 5))
        assertSame(g.models[1], g.followerFor(g.models[0]))
    }

    // ---------- Observer (Mercenaries p.10) ----------
    @Test fun `Eye of God - a failed roll is re-rolled, and a 1 takes the Observer Down (p10)`() {
        val g = game(t(0, "observer", 5), t(1, "azeb-skirmisher", 25))
        assertTrue(g.riskySuccess(g.models[0], ScriptedRng(listOf(2, 2, 4, 4)), 0, "TEST"))
        assertEquals(Status.ACTIVE, g.models[0].status)
        assertFalse(g.riskySuccess(g.models[0], ScriptedRng(listOf(2, 2, 1, 6)), 0, "TEST"), "7 with a 1 is still a Failure")
        assertEquals(Status.DOWN, g.models[0].status); assertTrue(g.act.ended)
        val keep = game(t(0, "observer", 5), t(1, "azeb-skirmisher", 25), chooser = Pick(option = 1))
        assertFalse(keep.riskySuccess(keep.models[0], ScriptedRng(listOf(2, 2)), 0, "TEST")); assertEquals(Status.ACTIVE, keep.models[0].status)
    }

    @Test fun `Voice of God - the chosen model is Activated next, whichever side it is on (p10)`() {
        for (target in listOf(1, 2)) {
            val g = game(t(0, "observer", 5), t(0, "yeoman", 8), t(1, "azeb-skirmisher", 25), t(1, "azeb-skirmisher", 28))
            g.apply(casts(g, "voice-of-god").single { it.targetId == target }, ScriptedRng(listOf(6, 6) + ones()))
            assertTrue(g.act.ended); g.endActivation()
            assertEquals(g.models[target].side, g.sideToAct()); assertEquals(listOf(g.models[target]), g.candidates(g.models[target].side))
            g.beginActivation(g.models[target]); assertEquals(-1, g.voiceNext)
        }
    }

    // ---------- Fida'i of Alamut (p.8, p.17, p.18) ----------
    @Test fun `Secret Paths - off the table in Turn 1, then enters from an edge more than 8 inches from enemies (p17)`() {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", listOf("sultanate-assassin+secret-paths", "janissary")), Warband("b", listOf("yuzbasi", "azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        val a = g.models.first { "secret-paths" in it.def.abilities }
        assertTrue(a.reserve && !a.onTable); assertEquals(emptyList(), g.invariantViolations())
        g.startTurn(SeededRng(1)); assertFalse(a in g.candidates(a.side))
        g.endTurn(SeededRng(1)); g.startTurn(SeededRng(1)); assertTrue(a in g.candidates(a.side))
        g.beginActivation(a)
        assertTrue(a.onTable); assertTrue(a.pos.x == 0 || a.pos.y == 0 || a.pos.x == g.board.width - 1 || a.pos.y == g.board.height - 1)
        assertTrue(g.enemiesOf(a).none { g.within(a, it, 8) }); assertTrue(g.legalActions().any { it is Action.Move })
        assertEquals(emptyList(), g.invariantViolations())
    }

    @Test fun `Temporal Slipstream - the archer may appear beside the target it drew blood from (p18)`() {
        val g = game(t(0, "sultanate-assassin+bow-of-alamut", 3), t(1, "janissary", 25), chooser = Pick(cell = { it.options.first() }))
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "bow-of-alamut" }, ScriptedRng(listOf(5, 5, 5, 3, 3, 3) + List(40) { 3 }))
        assertTrue(g.models[1].blood > 0, g.log.toString()); assertTrue(g.near(g.models[0], g.models[1]), g.log.toString())
        val miss = game(t(0, "sultanate-assassin+bow-of-alamut", 3), t(1, "janissary", 25), chooser = Pick(cell = { it.options.first() }))
        miss.apply(miss.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "bow-of-alamut" }, ScriptedRng(ones()))
        assertEquals(Pos(3, 5), miss.models[0].pos)
    }

    // ---------- House of Wisdom (pp.22-23) ----------
    @Test fun `Secrets of Takwin - a hit on the Alchemist goes to the Homunculus beside it (p22)`() {
        val g = game(t(1, "heretic-trooper+bolt-action-rifle", 5), t(0, "jabirean-alchemist+secret-takwin", 14), t(0, "takwin-homunculus", 14, 6))
        g.resolveAttack(g.models[0], data.weapon("bolt-action-rifle"), g.models[1], ScriptedRng(List(12) { 5 }))
        assertTrue(g.log!!.any { "Secrets of Takwin:" in it }, g.log.toString()); assertEquals(0, g.models[1].markers)
    }

    @Test fun `Cartography and Geometry - two models on small bases become Infiltrators (p22)`() {
        val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", listOf("jabirean-alchemist+secret-cartography", "janissary", "janissary", "brazen-bull")), Warband("b", listOf("yuzbasi", "azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        val inf = g.models.filter { "INFILTRATOR" in it.def.keywords && it.side == 0 }
        assertEquals(2, inf.size); assertTrue(inf.all { it.def.baseMm <= 32 }); assertEquals(emptyList(), g.invariantViolations())
    }

    @Test fun `Chemistry and Alchemy - an Elemental Obstacle, Difficult and Dangerous, is set before the first Activation (p22)`() {
        val g = game(t(0, "jabirean-alchemist+secret-chemistry", 3), t(1, "azeb-skirmisher", 36), start = false)
        val cells = g.board.elements.keys
        assertEquals(12, cells.size, g.log.toString())
        assertTrue(cells.all { g.board.dangerous(it) && g.board.isDifficult(it) }); assertTrue(g.models.all { m -> cells.none { g.toCell(m, it) <= 6 } })
        val gas = game(t(0, "jabirean-alchemist+secret-chemistry", 3), t(1, "azeb-skirmisher", 36), chooser = Pick(option = 1), start = false)
        val m = gas.models[1]
        gas.terrainInjury(m, gas.board.elements.keys.first(), ScriptedRng(ones()))
        assertEquals(2, m.blood, "the Minor Hit and 1 more for GAS")
    }

    // ---------- Defenders of the Iron Wall (pp.20-21) ----------
    @Test fun `Othismos - the Bull pushes a small enemy ahead of it, off a ledge or into terrain (p20)`() {
        val g = game(t(0, "brazen-bull+iron-wall-kalkan", 5), t(1, "janissary", 7))
        val close = g.ring(g.models[1].pos, 3).first { g.contact(it, g.models[0], g.models[1]) && it.y == 5 && it.x < 7 }
        g.models[0].pos = close
        val gap = g.models[1].pos.x - close.x
        g.apply(casts(g, "othismos").single(), ScriptedRng(ones()))
        assertEquals(7 + g.moveStat(g.models[0]), g.models[1].pos.x, g.log.toString()); assertEquals(gap, g.models[1].pos.x - g.models[0].pos.x)
        assertTrue(casts(g, "othismos").isEmpty(), "it was the Move ACTION")

        val wall = game(t(0, "brazen-bull+iron-wall-kalkan", close.x), t(1, "janissary", 7), terrain = (3..8).associate { Pos(9, it) to Terrain.WALL })
        wall.apply(casts(wall, "othismos").single(), ScriptedRng(listOf(6, 6) + ones()))
        assertTrue(wall.log!!.any { "crushed" in it }, wall.log.toString())
        val big = game(t(0, "brazen-bull+iron-wall-kalkan", close.x), t(1, "brazen-bull", 8))
        assertTrue(casts(big, "othismos").isEmpty(), "a base larger than 40mm is not pushed")
    }

    // SIM-39: Rulebook p.11 (a Down model cannot be moved unless it falls) and Sultanate p.20 (Othismos can push a model off terrain so that it Falls)
    private fun downPush(heights: Map<Pos, Int> = emptyMap(), terrain: Map<Pos, Terrain> = emptyMap(), down: Boolean = true): GameState {
        val g = game(t(0, "brazen-bull+iron-wall-kalkan", 5), t(1, "janissary", 7), terrain = terrain, heights = heights)
        g.models[0].pos = g.ring(g.models[1].pos, 3).first { g.contact(it, g.models[0], g.models[1]) && it.y == 5 && it.x < 7 }
        if (down) g.models[1].status = Status.DOWN
        return g
    }
    private val ledge = (0..8).flatMap { x -> (0..15).map { y -> Pos(x, y) to 4 } }.toMap()

    @Test fun `Othismos - a Down enemy on flat ground is not offered a push (Rulebook p11, Sultanate p20)`() {
        val g = downPush()
        assertTrue(casts(g, "othismos").isEmpty(), "a Down model cannot be pushed along the ground")
        g.models[1].status = Status.ACTIVE
        assertEquals(1, casts(g, "othismos").size, "a Standing enemy is pushed as before")
    }

    @Test fun `Othismos - a Down enemy straight ahead of a drop is pushed over it and Falls (Rulebook p11, Sultanate p20)`() {
        val g = downPush(heights = ledge)
        val bull = g.models[0]; val enemy = g.models[1]
        g.apply(casts(g, "othismos").single(), ScriptedRng(ones()))
        assertTrue(enemy.pos.x >= 9, "pushed over the edge: ${enemy.pos} ${g.log}")
        assertTrue(g.log!!.any { "edge" in it }, g.log.toString())
        assertTrue(bull.pos.x < enemy.pos.x)
    }

    @Test fun `Othismos - a Down enemy with a wall behind it would be crushed not Fall, so no push (Rulebook p11, Sultanate p20)`() {
        val g = downPush(terrain = (3..8).associate { Pos(9, it) to Terrain.WALL })
        assertTrue(casts(g, "othismos").isEmpty())
        g.models[1].status = Status.ACTIVE
        assertEquals(1, casts(g, "othismos").size, "a Standing enemy is still crushed against it")
    }

    @Test fun `Unstoppable Object - a Grand Cannon hit throws the target back D6 inches (p21)`() {
        val g = game(t(0, "brazen-bull+grand-cannon", 3), t(1, "brazen-bull", 20))
        g.resolveAttack(g.models[0], data.weapon("grand-cannon"), g.models[1], ScriptedRng(listOf(5, 5) + List(30) { 2 }))
        assertTrue(g.log!!.any { "Unstoppable Object" in it }, g.log.toString()); assertTrue(g.models[1].pos.x > 20)
    }

    @Test fun `Anqa Guard - set up before the battle or with the Combat Deployment ACTION (p20)`() {
        val g = game(t(0, "sultanate-sapper+anqa-guard", 10), t(1, "janissary", 30))
        g.apply(casts(g, "combat-deployment").single(), ScriptedRng(listOf(6, 6, 6, 6)))
        assertEquals(4, g.board.pieces.size, g.log.toString()); assertTrue(g.board.pieces.none { g.board.passable(it) })
        assertTrue(casts(g, "combat-deployment").isEmpty())
        val d = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", listOf("sultanate-sapper+anqa-guard", "janissary")), Warband("b", listOf("yuzbasi", "azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
        Deployment.run(d, SeededRng(3), humanSide = null) { error("no human") }
        assertEquals(4, d.board.pieces.size); assertTrue(d.board.pieces.all { Deployment.inZone(d, 0, it) }); assertEquals(emptyList(), d.invariantViolations())
    }

    @Test fun `Explosive Charges - the mined piece blows up under whoever stands on or against it (p20)`() {
        val house = (18..20).flatMap { x -> (4..6).map { Pos(x, it) } }
        val g = game(t(0, "sultanate-sapper+explosive-charges", 3), t(1, "janissary", 36), t(1, "azeb-skirmisher", 30), terrain = house.associateWith { Terrain.COVER }, heights = house.associateWith { 3 })
        g.plantCharges(g.models[0])
        assertEquals(house.toSet(), g.hiddenCharges.single().cells)
        g.models[1].pos = Pos(19, 5)
        g.apply(casts(g, "detonate-charges").single(), ScriptedRng(ones(80)))
        assertTrue(g.log!!.any { "detonates" in it }); assertTrue(g.models[1].blood > 0, "SHRAPNEL"); assertEquals(0, g.models[2].blood)
        assertTrue(house.all { g.board.at(it) == Terrain.OPEN && g.board.heightAt(it) == 0 }); assertTrue(g.hiddenCharges.isEmpty())
    }

    @Test fun `Slashing Attack - after drawing blood the Assassin may Dash out of the fight (p8)`() {
        val g = game(t(0, "sultanate-assassin+assassins-dagger", 5), t(1, "janissary", 6))
        g.act.movedOrCharged = true; g.act.slashed = true
        val r = g.legalActions().filterIsInstance<Action.Retreat>()
        assertTrue(r.isNotEmpty()); g.apply(r.first(), ScriptedRng(listOf(6, 6, 6, 6) + ones()))
        assertTrue(g.act.dashed); assertFalse(g.near(g.models[0], g.models[1]))
    }

    @Test fun `whole games with every new rule keep the invariants`() {
        val a = Warband("a", listOf("jabirean-alchemist+secret-chemistry", "takwin-homunculus+formula-enslaved-mind", "janissary+enslaved-partner", "sultanate-assassin+secret-paths+bow-of-alamut", "observer"))
        val b = Warband("b", listOf("brazen-bull+iron-wall-kalkan+grand-cannon", "sultanate-sapper+anqa-guard", "silahdar+explosive-charges", "jabirean-alchemist+secret-cartography", "janissary", "janissary"))
        for (seed in 1L..4L) {
            val g = Simulator.newGameUndeployed(data, TestShared.cache, a, b, true, Scenario.SKIRMISH, ArrayList())
            val rng = SeededRng(seed); Deployment.run(g, rng, humanSide = null) { error("no human") }
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng)
            assertEquals(emptyList(), g.invariantViolations(), "seed $seed")
        }
    }
}
