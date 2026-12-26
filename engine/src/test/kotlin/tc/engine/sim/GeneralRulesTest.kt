package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** TEST-23: the general rules of the V1.1 Rulebook that had no test of their own; each test name carries the page. */
class GeneralRulesTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>, sc: Scenario = Scenario.I): GameState {
        val w = 30; val h = 11
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, Board(w, h, List(w * h) { Terrain.OPEN }), models, sc.turns, cache, scenario = sc)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        return g
    }

    /** Every die a 6. */
    private val sixes get() = ScriptedRng(List(60) { 6 })

    // ---- p16 ------------------------------------------------------------------------------------------------------------------------------
    @Test fun `p16 Determining the Initiative - the side with fewer ACTIVE models holds it and a Down model does not count`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(20, 2)), Triple(1, "azeb-skirmisher", p(20, 5)), Triple(1, "azeb-skirmisher", p(20, 8)))
        g.startTurn(sixes)
        assertEquals(0, g.initiative, "2 models against 3")
        g.models[2].status = Status.DOWN; g.models[3].status = Status.DOWN
        g.startTurn(sixes)
        assertEquals(1, g.initiative, "1 ACTIVE model against 2")
    }

    @Test fun `p16 Determining the Initiative - with equal numbers the higher D6 holds it and a tied roll is rolled again`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(20, 5)))
        g.startTurn(ScriptedRng(listOf(3, 3, 2, 5)))
        assertEquals(1, g.initiative)
        g.startTurn(ScriptedRng(listOf(5, 2)))
        assertEquals(0, g.initiative)
    }

    // ---- p25 to p27: Keywords ------------------------------------------------------------------------------------------------------------
    private fun hitNet(attacker: String, weapon: String, target: String, range: RangeBand = RangeBand.SHORT) =
        Resolver.resolve(data, AttackContext(attacker, weapon, target, range = range, enforceLoadout = false)).spec.hitNet

    @Test fun `p25 FEAR gives -1 DICE on a Melee Attack against it unless the attacker has FEAR or NEGATE FEAR`() {
        val plain = "azeb-skirmisher"
        val fearless = "$plain+fear-upgrade"
        assertEquals(hitNet(plain, "trench-club", plain) - 1, hitNet(plain, "trench-club", fearless))
        for (a in listOf("trench-cleric", fearless))
            assertEquals(hitNet(a, "sword-axe", plain), hitNet(a, "sword-axe", fearless), "$a ignores FEAR")
        assertEquals(hitNet(plain, "jezzail", plain), hitNet(plain, "jezzail", fearless), "a Ranged Attack is not affected")
    }

    @Test fun `p25 FUMBLE - two 1s with such a weapon hit the thrower and the same dice with another weapon only miss`() {
        fun thrown(weapon: String): GameState {
            val g = game(Triple(0, "azeb-skirmisher+$weapon", p(5, 5)), Triple(1, "azeb-skirmisher", p(9, 5)), Triple(1, "azeb-skirmisher", p(25, 5)))
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            val a = g.models[0]
            g.resolveAttack(a, g.rangedWeapons(a).first { it.id == weapon }, g.models[1], ScriptedRng(List(60) { 1 }))
            return g
        }
        // parasite-grenades is a single shot, frag-grenade a BLAST: the two places the engine reads FUMBLE
        for (grenade in listOf("parasite-grenades", "frag-grenade")) {
            val g = thrown(grenade)
            assertTrue(g.models[0].blood + g.models[0].infection > 0 || g.models[0].status != Status.ACTIVE, "$grenade catches its own thrower")
            assertEquals(0, g.models[1].blood)
        }
        val g = thrown("jezzail")
        assertEquals(0, g.models[0].blood); assertEquals(Status.ACTIVE, g.models[0].status)
    }

    @Test fun `p25 GAS places 1 Blood Marker when the Injury Roll has no effect unless the target has NEGATE GAS`() {
        fun shot(target: String): ModelState {
            val g = game(Triple(0, "azeb-skirmisher+serpent-assault-gun", p(5, 5)), Triple(1, target, p(11, 5)), Triple(1, "azeb-skirmisher", p(25, 5)))
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            val a = g.models[0]
            g.resolveAttack(a, g.rangedWeapons(a).first { it.id == "serpent-assault-gun" }, g.models[1], ScriptedRng(List(2) { 6 } + List(40) { 1 }))
            return g.models[1]
        }
        // the armour of both takes the 1+1 below the table, so the Injury Roll has no effect
        assertEquals(1, shot("yuzbasi").blood)
        assertEquals(0, shot("scripture-guardian").blood)
    }

    @Test fun `p27 SHOTGUN - no -1 DICE at Long Range but -1 INJURY DICE there`() {
        fun spec(weapon: String, range: RangeBand) = Resolver.resolve(data, AttackContext("azeb-skirmisher", weapon, "azeb-skirmisher", range = range, enforceLoadout = false)).spec
        val s = spec("shotgun", RangeBand.SHORT); val l = spec("shotgun", RangeBand.LONG)
        assertEquals(s.hitNet, l.hitNet)
        assertEquals(s.injDice - 1, l.injDice)
        val rs = spec("jezzail", RangeBand.SHORT); val rl = spec("jezzail", RangeBand.LONG)
        assertEquals(rs.hitNet - 1, rl.hitNet, "a rifle has the Long Range penalty")
        assertEquals(rs.injDice, rl.injDice)
    }

    // ---- p78 and p79: victory and the deeds of Scenario I ---------------------------------------------------------------------------------
    @Test fun `p78 Equal Victory Points Are a Draw`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "azeb-skirmisher", p(27, 8)))
        g.startTurn(SeededRng(1))
        g.turn = g.maxTurns
        g.vp[0] = 3; g.vp[1] = 3
        g.endTurn(sixes)
        assertTrue(g.over)
        assertEquals(-1, g.winner, g.endReason)
    }

    /** A game with `foes` enemies beside side A's first model; model 0 is active and `before` runs before its Activation starts. */
    private fun melee(foes: List<String> = listOf("azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher"), sc: Scenario = Scenario.I, before: GameState.() -> Unit = {}): GameState {
        val spots = listOf(p(6, 5), p(5, 6), p(5, 4), p(6, 6))
        val ms = listOf(Triple(0, "azeb-skirmisher", p(5, 5))) + foes.mapIndexed { i, id -> Triple(1, id, spots[i]) } + Triple(1, "azeb-skirmisher", p(27, 2))
        val g = game(*ms.toTypedArray(), sc = sc)
        g.startTurn(SeededRng(1)); g.before(); g.beginActivation(g.models[0])
        for (m in g.models) m.toughUsed = true
        return g
    }
    private fun GameState.strike(t: Int, rng: tc.engine.dice.Rng = sixes) { val a = models[0]; resolveAttack(a, meleeWeapons(a).first(), models[t], rng) }

    /** A hit (4+4) whose Injury Roll (2+2) places 1 Blood Marker and no more. */
    private val minorHit get() = ScriptedRng(listOf(4, 4, 4) + List(40) { 2 })

    @Test fun `p79 Bloodletting scores when an attack brings an enemy to 6 Blood Markers`() {
        fun after(markers: Int): GameState { val g = melee(); g.models[1].blood = markers; g.strike(1, minorHit); return g }
        val six = after(5)
        assertEquals(6, six.models[1].blood)
        assertEquals(0, six.deedBy[0]["Bloodletting"]); assertTrue("Bloodletting" in six.deeds[0], "${six.deeds[0]}")
        val five = after(4)
        assertEquals(5, five.models[1].blood)
        assertFalse("Bloodletting" in five.deeds[0])
        assertFalse("Bloodletting" in after(6).deeds[0], "it was at 6 already")
    }

    @Test fun `p79 Hold Your Ground goes to the first side to pass a Morale Check only`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(0, "azeb-skirmisher", p(2, 5)), Triple(1, "azeb-skirmisher", p(27, 2)), Triple(1, "azeb-skirmisher", p(27, 5)), sc = Scenario.I)
        g.startTurn(ScriptedRng(listOf(5, 2)))
        g.models[1].status = Status.OUT; g.models[3].status = Status.OUT
        g.endTurn(sixes)
        assertNull(g.deedBy[g.initiative]["Hold Your Ground"]); assertTrue("Hold Your Ground" in g.deeds[g.initiative], "${g.deeds[0]} ${g.deeds[1]}")
        assertFalse("Hold Your Ground" in g.deeds[1 - g.initiative])
    }

    @Test fun `p79 Lord of War is 2 enemies taken Out of Action in melee in one Turn`() {
        val g = melee()
        g.strike(1); assertFalse("Lord of War" in g.deeds[0])
        g.strike(2); assertEquals(0, g.deedBy[0]["Lord of War"]); assertTrue("Lord of War" in g.deeds[0])
        val h = melee()
        h.strike(1)
        h.startTurn(SeededRng(2)); h.beginActivation(h.models[0])
        h.strike(2)
        assertEquals(2, h.models[0].enemyKills)
        assertFalse("Lord of War" in h.deeds[0], "one in each of two Turns")
    }

    @Test fun `p79 Resist and Bite is a model that began its Activation Down taking an enemy Out of Action`() {
        val g = melee { models[0].status = Status.DOWN }
        g.strike(1)
        assertFalse(g.models[1].alive)
        assertEquals(0, g.deedBy[0]["Resist and Bite"]); assertTrue("Resist and Bite" in g.deeds[0])
        val h = melee()
        h.strike(1)
        assertFalse("Resist and Bite" in h.deeds[0])
    }

    // ---- p93: the deeds of Scenario IX ----------------------------------------------------------------------------------------------------
    @Test fun `p93 Elite Hunter is the second ELITE enemy one model takes Out of Action`() {
        val g = melee(listOf("lieutenant", "jabirean-alchemist"), Scenario.IX)
        g.strike(1); assertFalse(g.models[1].alive); assertFalse("Elite Hunter" in g.deeds[0])
        g.strike(2); assertFalse(g.models[2].alive); assertEquals(0, g.deedBy[0]["Elite Hunter"]); assertTrue("Elite Hunter" in g.deeds[0])
    }

    @Test fun `p93 Reaper is the third enemy one model takes Out of Action`() {
        val g = melee(sc = Scenario.IX)
        g.strike(1); g.strike(2)
        assertFalse("Reaper" in g.deeds[0])
        g.strike(3)
        assertEquals(3, g.models[0].enemyKills)
        assertEquals(0, g.deedBy[0]["Reaper"]); assertTrue("Reaper" in g.deeds[0])
    }

    @Test fun `p93 No Escape is a charge that arrives at an enemy the charger had no Line of Sight to`() {
        fun charged(wall: Boolean): GameState {
            val w = 24; val h = 11
            // a wall 3 cells high between the two, open at both ends
            val cells = List(w * h) { i -> if (wall && i % w == 5 && i / w in 4..6) Terrain.WALL else Terrain.OPEN }
            val ms = listOf(ModelState(0, 0, 0, data.model("janissary"), p(2, 5)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(8, 5)))
            val g = GameState(data, Board(w, h, cells), ms, Scenario.IX.turns, cache, scenario = Scenario.IX)
            g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            assertEquals(!wall, g.sees(g.models[0], g.models[1]))
            g.doCharge(g.models[0], g.models[1], false, sixes)
            assertTrue(g.near(g.models[0], g.models[1]), "the charge arrives: ${g.models[0].pos}")
            return g
        }
        assertTrue("No Escape" in charged(true).deeds[0])
        assertFalse("No Escape" in charged(false).deeds[0])
    }
}
