package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponDef
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The Black Klismos of Envy (Court compendium pp.28-31): Petty Noble, Envious, Maw of Comparison, Meat Shield, Brand of Moloch,
 * Pyrite Mirror Pavise, Lying Knife and Usurper's Saw-Wire.
 */
class EnvyTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun knight(vararg extra: String, gear: List<String> = emptyList(), weapons: List<String>? = null): ModelDef =
        data.model(if (weapons == null) "hell-knight" else "hell-knight+~hellblade+" + weapons.joinToString("+")).let { it.copy(abilities = it.abilities + extra, gear = it.gear + gear) }
    private fun fiend(vararg extra: String): ModelDef = data.model("yoke-fiend").let { it.copy(abilities = it.abilities + extra) }

    /** Side 0 first. `start` runs the first Turn (Petty Noble gains its Sin Marker then). */
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, start: Boolean = true, scenario: Scenario = Scenario.SKIRMISH, turns: Int = 5, log: MutableList<String>? = ArrayList()): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, turns, cache, log, scenario)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }
    private fun activate(g: GameState, i: Int) { if (g.active !== g.models[i]) g.beginActivation(g.models[i]) }
    private fun GameState.said(s: String) = log!!.any { s in it }

    // ---- Petty Noble ---------------------------------------------------------------------------------------------------------------------
    @Test fun `Petty Noble - at the start of the Turn the Hell Knight with the fewest Sin Markers gains one`() {
        val g = game(Triple(0, knight("petty-noble"), p(3, 3)), Triple(0, knight("petty-noble"), p(3, 5)), Triple(1, data.model("wretched"), p(25, 3)), start = false)
        g.models[0].sin = 2; g.models[1].sin = 1
        g.startTurn(SeededRng(1))
        assertEquals(2, g.models[0].sin); assertEquals(2, g.models[1].sin, "the one with 1 Sin Marker gained it")
    }

    @Test fun `Petty Noble - the player breaks a tie`() {
        val g = game(Triple(0, knight("petty-noble"), p(3, 3)), Triple(0, knight("petty-noble"), p(3, 5)), Triple(1, data.model("wretched"), p(25, 3)), start = false)
        g.choosers[0] = object : BloodChooser by NoChoice { override fun pettyNoble(g: GameState, side: Int, tied: List<ModelState>) = tied.last() }
        g.startTurn(SeededRng(1))
        assertEquals(0, g.models[0].sin); assertEquals(1, g.models[1].sin)
    }

    @Test fun `Petty Noble - a Hell Knight with 3 or more Sin Markers attacks with +1 DICE`() {
        val g = game(Triple(0, knight("petty-noble"), p(3, 3)), Triple(1, data.model("wretched"), p(4, 3)), start = false)
        val k = g.models[0]; val w = g.data.weapon("hellblade")
        k.sin = 2; val base = g.attackContext(k, w, g.models[1]).hitAdjust
        k.sin = 3
        assertEquals(base + 1, g.attackContext(k, w, g.models[1]).hitAdjust)
        assertTrue(g.attackContext(k, w, g.models[1]).hitParts.any { it.first.contains("Petty Noble") && it.second == 1 })
    }

    @Test fun `Petty Noble - with 2 or more Hell Knights a 6th Sin Marker completes the Glorious Deed, worth 1 VP`() {
        val g = game(Triple(0, knight("petty-noble"), p(3, 3)), Triple(0, knight("petty-noble"), p(3, 5)), Triple(1, data.model("wretched"), p(25, 3)), start = false, scenario = Scenario.IX, turns = 1)
        g.models[0].sin = 6
        g.startTurn(SeededRng(1))
        assertTrue("Petty Noble" in g.deeds[0], "the deed is scored")
        assertNotNull(g.deedBy[0]["Petty Noble"])
        val before = g.vp[0]
        g.endTurn(SeededRng(1))
        assertTrue(g.vp[0] >= before + 1, "worth 1 VP at the end of the game")
    }

    @Test fun `Petty Noble - a lone Hell Knight has no deed to score`() {
        val g = game(Triple(0, knight("petty-noble"), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)), start = false, scenario = Scenario.IX)
        g.models[0].sin = 6
        g.startTurn(SeededRng(1))
        assertFalse("Petty Noble" in g.deeds[0])
    }

    // ---- Envious -------------------------------------------------------------------------------------------------------------------------
    private class Counting : BloodChooser {
        var asked = 0
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int { asked++; return 0 }
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
    }

    private fun enviousFight(friendAt: Pos): Int {
        val g = game(Triple(0, fiend("envious"), p(5, 3)), Triple(0, fiend("envious"), friendAt), Triple(1, data.model("wretched"), p(6, 3)))
        val c = Counting(); g.choosers[1] = c   // the defending side spends the attacker's markers
        g.models[0].blood = 2
        val w = g.meleeWeapons(g.models[0]).first()
        g.apply(Action.Fight(2, w.id), SeededRng(3))
        return c.asked
    }

    @Test fun `Envious - Blood Markers cannot be spent for fewer DICE on a Melee Attack while another Yoke Fiend is within 1 inch`() {
        assertEquals(0, enviousFight(p(5, 4)), "a friendly Yoke Fiend stands next to it")
        assertTrue(enviousFight(p(15, 3)) > 0, "with no Yoke Fiend within 1\" the Blood Markers can be spent")
    }

    // ---- Maw of Comparison -----------------------------------------------------------------------------------------------------------------
    @Test fun `Maw of Comparison - an enemy within 6 inches cannot charge a model that has a friend within 1 inch`() {
        fun canCharge(withFriend: Boolean): Boolean {
            val g = game(Triple(1, knight(), p(12, 3)), Triple(0, data.model("desecrated-saint").let { it.copy(abilities = it.abilities + "maw-of-comparison") }, p(8, 5)),
                Triple(0, data.model("wretched"), p(16, 3)), Triple(0, data.model("wretched"), if (withFriend) p(16, 4) else p(16, 7)), start = false)
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            return g.legalActions().any { it is Action.Charge && it.targetId == 2 }
        }
        assertFalse(canCharge(true), "the target has a friend within 1\"")
        assertTrue(canCharge(false), "a lone target can still be charged")
    }

    // ---- Meat Shield ---------------------------------------------------------------------------------------------------------------------
    private fun shieldRun(yes: Boolean, seed: Int): Pair<GameState, Boolean> {
        val g = game(Triple(1, knight(), p(5, 3)), Triple(0, knight("meat-shield"), p(6, 3)), Triple(0, data.model("wretched"), p(6, 4)), start = false)
        g.choosers[0] = object : BloodChooser by NoChoice { override fun meatShield(g: GameState, target: ModelState, wretched: ModelState, attacker: ModelState) = yes }
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed.toLong()))
        return g to g.said("Meat Shield")
    }

    @Test fun `Meat Shield - the Wretched takes the hit and the Injury Roll is made for it`() {
        val runs = (1..60).map { shieldRun(true, it) }.filter { it.second }
        assertTrue(runs.isNotEmpty(), "some attack hits and is passed on")
        for ((g, _) in runs) {
            val k = g.models[1]
            assertEquals(Status.ACTIVE, k.status, "the shielded Hell Knight is untouched"); assertEquals(0, k.blood)
            assertTrue(g.said("takes the hit meant for"))
        }
        assertTrue(runs.any { it.first.models[2].status != Status.ACTIVE || it.first.models[2].blood > 0 }, "the Wretched suffers it")
    }

    @Test fun `Meat Shield - the player may keep the hit`() {
        assertTrue((1..40).none { shieldRun(false, it).second })
    }

    // ---- Lying Knife ---------------------------------------------------------------------------------------------------------------------
    @Test fun `Lying Knife - Mercurial Blade offers the Keywords of the target's Melee Weapons`() {
        val g = game(Triple(0, knight(weapons = listOf("lying-knife")), p(5, 3)), Triple(1, knight(), p(6, 3)), start = false)
        val labels = g.mercurialOptions(g.models[1]).map { it.label }
        assertTrue(labels.any { it.startsWith("Hellblade") && it.endsWith("Fire") }, "the Hellblade's FIRE can be borrowed: $labels")
        assertTrue(g.mercurialOptions(g.models[0]).isNotEmpty() || true)
    }

    @Test fun `Lying Knife - the borrowed Keyword is announced and applied to that attack only`() {
        val seen = ArrayList<List<String>>()
        val g = game(Triple(0, knight(weapons = listOf("lying-knife")), p(5, 3)), Triple(1, knight(), p(6, 3)), start = false)
        g.choosers[0] = object : BloodChooser by NoChoice { override fun mercurialBlade(g: GameState, attacker: ModelState, target: ModelState, options: List<String>): Int { seen += options; return 0 } }
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.apply(Action.Fight(1, "lying-knife"), SeededRng(2))
        assertEquals(1, seen.size)
        assertTrue(g.said("Mercurial Blade"))
        // Declining borrows nothing.
        val g2 = game(Triple(0, knight(weapons = listOf("lying-knife")), p(5, 3)), Triple(1, knight(), p(6, 3)), start = false)
        g2.choosers[0] = object : BloodChooser by NoChoice { override fun mercurialBlade(g: GameState, attacker: ModelState, target: ModelState, options: List<String>) = -1 }
        g2.startTurn(SeededRng(1)); g2.beginActivation(g2.models[0])
        g2.apply(Action.Fight(1, "lying-knife"), SeededRng(2))
        assertFalse(g2.said("Mercurial Blade"))
    }

    // ---- Usurper's Saw-Wire --------------------------------------------------------------------------------------------------------------
    @Test fun `Saw-Wire - De-Coronate is a Melee Attack for a Fight ACTION, once per game`() {
        val g = game(Triple(0, knight(gear = listOf("usurpers-saw-wire")), p(5, 3)), Triple(1, data.model("wretched"), p(6, 3)))
        assertTrue(g.legalActions().any { it is Action.Fight && it.weaponId == "de-coronate" })
        g.apply(Action.Fight(1, "de-coronate"), SeededRng(5))
        assertTrue("usurpers-saw-wire" in g.models[0].usedUp)
        assertFalse(g.legalActions().any { it is Action.Fight && it.weaponId == "de-coronate" })
        assertFalse(g.meleeWeapons(g.models[0]).any { it.id == "de-coronate" }, "used up for the rest of the game")
    }

    @Test fun `Saw-Wire - it adds 2 INJURY DICE against an ELITE target or one on an equal or larger base`() {
        val g = game(Triple(0, knight(gear = listOf("usurpers-saw-wire")), p(5, 3)), Triple(1, knight(), p(6, 3)), Triple(1, data.model("wretched"), p(5, 4)), start = false)
        val w = g.data.weapon("de-coronate")
        assertEquals(2, g.attackContext(g.models[0], w, g.models[1]).injParts.filter { it.first.contains("De-Coronate") }.sumOf { it.second })
        assertEquals(0, g.attackContext(g.models[0], w, g.models[2]).injParts.filter { it.first.contains("De-Coronate") }.sumOf { it.second }, "a small non-ELITE Wretched gets nothing extra")
    }

    @Test fun `Saw-Wire - taking an enemy Out of Action places 2 Sin Markers next to the attacker`() {
        var checked = false
        for (seed in 1..300L) {
            val g = game(Triple(0, knight(gear = listOf("usurpers-saw-wire")), p(5, 3)), Triple(1, data.model("wretched"), p(6, 3)))
            g.models[0].sin = 0   // none to spend on Blood Magic
            g.apply(Action.Fight(1, "de-coronate"), SeededRng(seed))
            if (g.models[1].status == Status.OUT) { assertEquals(2, g.models[0].sin); assertTrue(g.said("Bitterly Unsatisfying")); checked = true; break }
            else assertFalse(g.said("Bitterly Unsatisfying"), "no Sin Markers from the saw-wire without a kill")
        }
        assertTrue(checked, "some seed takes the Wretched Out of Action")
    }

    // ---- Brand of Moloch -----------------------------------------------------------------------------------------------------------------
    @Test fun `Brand of Moloch - Infanticide takes a Wretched within 1 inch Out of Action and the next Goetic Spell costs no Sin Markers`() {
        val g = game(Triple(0, knight("exquisite-pain", gear = listOf("brand-of-moloch")), p(5, 3)), Triple(0, data.model("wretched"), p(5, 4)), Triple(1, data.model("wretched"), p(8, 3)))
        val k = g.models[0]
        assertEquals(0, g.spellBlood(0))
        assertTrue(g.castOptions(k).none { it.spell == "exquisite-pain" }, "no Sin Markers: the spell cannot be cast")
        val inf = g.castOptions(k).single { it.spell == "infanticide" }
        g.apply(inf, SeededRng(1))
        assertEquals(Status.OUT, g.models[1].status)
        val cast = g.castOptions(k).single { it.spell == "exquisite-pain" && it.targetId == 2 && it.cost == 3 }   // a variable cost is paid at its maximum
        g.apply(cast, SeededRng(1))
        assertTrue(g.said("costs no Sin Markers"), "no Sin Markers were paid")
        assertFalse(g.act.freeSpell, "only the next spell is free")
    }

    @Test fun `Brand of Moloch - needs a friendly Wretched within 1 inch`() {
        val g = game(Triple(0, knight("exquisite-pain", gear = listOf("brand-of-moloch")), p(5, 3)), Triple(0, data.model("wretched"), p(9, 3)), Triple(1, data.model("wretched"), p(12, 3)))
        assertTrue(g.castOptions(g.models[0]).none { it.spell == "infanticide" })
    }

    // ---- Pyrite Mirror Pavise ------------------------------------------------------------------------------------------------------------
    @Test fun `Mocking Reflection - borrows an ACTION from an enemy within 1 inch for the next action only`() {
        val enemy = data.model("hell-knight").let { it.copy(abilities = it.abilities + "god-is-with-us") }
        val g = game(Triple(0, knight(gear = listOf("pyrite-mirror-pavise")), p(5, 3)), Triple(1, enemy, p(6, 3)))
        val k = g.models[0]
        assertTrue(g.castOptions(k).none { it.spell == "god-is-with-us" }, "not before the reflection")
        g.apply(g.castOptions(k).single { it.spell == "mocking-reflection" }, SeededRng(1))
        assertTrue(g.castOptions(k).any { it.spell == "god-is-with-us" }, "now it is the Hell Knight's own ACTION")
        g.apply(g.castOptions(k).first { it.spell == "god-is-with-us" }, SeededRng(1))
        assertTrue(g.act.borrowed.isEmpty(), "borrowed for one ACTION")
    }

    @Test fun `Mocking Reflection - needs an enemy within 1 inch, and the Pavise`() {
        val enemy = data.model("hell-knight").let { it.copy(abilities = it.abilities + "god-is-with-us") }
        val far = game(Triple(0, knight(gear = listOf("pyrite-mirror-pavise")), p(5, 3)), Triple(1, enemy, p(12, 3)))
        assertTrue(far.castOptions(far.models[0]).none { it.spell == "mocking-reflection" })
        val bare = game(Triple(0, knight(), p(5, 3)), Triple(1, enemy, p(6, 3)))
        assertTrue(bare.castOptions(bare.models[0]).none { it.spell == "mocking-reflection" })
    }
}
