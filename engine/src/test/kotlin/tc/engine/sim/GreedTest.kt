package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Golden Seat of Greed (Court compendium, pp.20-23): Greedy, Queen's Bones, Stolen Sentimentality, the Herodic Hammer and Fool's Reward. */
class GreedTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun with(id: String, vararg extra: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + extra) }
    private val log = ArrayList<String>()

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        log.clear()
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun fiend() = with("yoke-fiend", "greedy")
    private fun melee(g: GameState, a: Int) = g.fightWeapons(g.models[a]).first()

    // ---- Greedy (p.20) --------------------------------------------------------------------------------------------------------------------
    @Test fun `Greedy costs 1 DICE only while a friendly model is within 3 inches`() {
        val g = game(Triple(0, fiend(), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, data.model("wretched"), p(4, 2)), Triple(0, data.model("wretched"), p(20, 2)))
        val a = g.models[0]; val t = g.models[1]
        assertTrue(g.attackContext(a, melee(g, 0), t).hitParts.any { it.first.startsWith("Greedy") && it.second == -1 })
        g.models[2].pos = p(10, 2)
        assertFalse(g.attackContext(a, melee(g, 0), t).hitParts.any { it.first.startsWith("Greedy") }, "the friend at 8 inches is too far")
        val plain = game(Triple(0, data.model("yoke-fiend"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, data.model("wretched"), p(4, 2)))
        assertFalse(plain.attackContext(plain.models[0], melee(plain, 0), plain.models[1]).hitParts.any { it.first.startsWith("Greedy") }, "a Yoke Fiend without the ability is unaffected")
    }

    @Test fun `Greedy melee attacks gain ARMOUR PIERCING against enemies at or above the Weregild Threshold`() {
        val g = game(Triple(0, fiend(), p(2, 2)), Triple(1, data.model("hell-knight"), p(3, 2)), Triple(1, data.model("wretched"), p(1, 2)))
        assertEquals(100, g.weregildThreshold())
        assertTrue(g.attackContext(g.models[0], melee(g, 0), g.models[1]).forceArmourPiercing, "a 100-ducat Hell Knight meets the Turn 1 threshold")
        assertFalse(g.attackContext(g.models[0], melee(g, 0), g.models[2]).forceArmourPiercing, "a Wretched is below it")
    }

    // ---- Queen's Bones (p.23) -------------------------------------------------------------------------------------------------------------
    @Test fun `Queen's Bones gives +1 DICE to a neighbour attacking a model at or above the Weregild Threshold`() {
        val rich = data.model("hell-knight")   // 100 ducats: the Turn 1 threshold
        val g = game(Triple(0, data.model("lieutenant"), p(2, 2)), Triple(1, rich, p(3, 2)), Triple(0, data.model("wretched+queens-bones"), p(2, 3)), Triple(1, data.model("wretched"), p(1, 2)))
        assertEquals(100, g.weregildThreshold())
        val w = melee(g, 0)
        assertTrue(g.attackContext(g.models[0], w, g.models[1]).hitParts.any { it.first.startsWith("Queen's Bones") && it.second == 1 })
        assertFalse(g.attackContext(g.models[0], w, g.models[3]).hitParts.any { it.first.startsWith("Queen's Bones") }, "a cheap target is below the threshold")
        g.models[2].pos = p(10, 3)
        assertFalse(g.attackContext(g.models[0], w, g.models[1]).hitParts.any { it.first.startsWith("Queen's Bones") }, "the carrier is more than 1 inch away")
        val carrier = game(Triple(0, data.model("wretched+queens-bones"), p(2, 2)), Triple(1, rich, p(3, 2)))
        assertFalse(carrier.attackContext(carrier.models[0], melee(carrier, 0), carrier.models[1]).hitParts.any { it.first.startsWith("Queen's Bones") }, "the bonus is for models near a carrier")
    }

    // ---- Stolen Sentimentality (p.23) -----------------------------------------------------------------------------------------------------
    private fun resolve(g: GameState, a: Int, w: WeaponDef, t: Int): ResolvedAttack = Resolver.resolve(data, g.attackContext(g.models[a], w, g.models[t]))

    @Test fun `Stolen Sentimentality is -1 INJURY MODIFIER and Kill Your Darlings lets IGNORE ARMOUR skip it`() {
        val bare = game(Triple(0, data.model("lieutenant+flamethrower"), p(2, 2)), Triple(1, data.model("hell-knight"), p(3, 2)))
        val worn = game(Triple(0, data.model("lieutenant+flamethrower"), p(2, 2)), Triple(1, data.model("hell-knight+stolen-sentimentality"), p(3, 2)))
        val sword = melee(bare, 0)
        assertEquals(resolve(bare, 0, sword, 1).spec.injMod - 1, resolve(worn, 0, sword, 1).spec.injMod)
        val flame = data.weapon("flamethrower")
        assertEquals(resolve(bare, 0, flame, 1).spec.injMod, resolve(worn, 0, flame, 1).spec.injMod, "IGNORE ARMOUR ignores the Sentimentality")
    }

    // ---- Herodic Hammer (p.23) ------------------------------------------------------------------------------------------------------------
    @Test fun `Beneath Me adds an INJURY DIE against a model worth fewer ducats`() {
        val g = game(Triple(0, data.model("hell-knight+herodic-hammer"), p(2, 2)), Triple(1, data.model("wretched"), p(3, 2)), Triple(1, data.model("hell-knight+herodic-hammer"), p(1, 2)))
        val w = data.weapon("herodic-hammer")
        assertTrue(g.attackContext(g.models[0], w, g.models[1]).injParts.any { it.first.startsWith("Herodic Hammer: Beneath Me") })
        assertEquals(resolve(g, 0, w, 2).spec.injDice + 1, resolve(g, 0, w, 1).spec.injDice, "the cheaper target takes one more injury die")
        assertTrue(g.attackContext(g.models[0], w, g.models[2]).injParts.isEmpty(), "an equally dear target (battlekit included) does not count")
    }

    private fun press(target: String): Int {
        val g = game(Triple(0, data.model("hell-knight+herodic-hammer"), p(2, 2)), Triple(1, data.model(target), p(3, 2)))
        g.apply(Action.Fight(1, "herodic-hammer"), ScriptedRng(List(5) { 5 } + List(80) { 1 }))
        return log.count { it.contains("Press Down") }
    }

    @Test fun `Press Down swings again at a small non-ELITE survivor, once only`() {
        assertEquals(1, press("wretched"))
    }

    @Test fun `Press Down does not work on an ELITE or a base over 32mm`() {
        assertEquals(0, press("hell-knight"))
        assertEquals(0, press("pit-locust"))
    }

    /** A Hell Knight's Herodic Hammer hits the Wretched; the cells with x up to 10 are 3" up, and the Wretched stands on the last of them. Every die shows [dice] in turn. */
    private fun pressAtLedge(dice: List<Int>): GameState {
        log.clear()
        val b = Board(30, 5, List(150) { Terrain.OPEN }, heights = List(150) { if (it % 30 <= 10) 3 else 0 })
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model("hell-knight+herodic-hammer"), p(9, 2)), ModelState(1, 1, 0, data.model("wretched"), p(10, 2))), 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.resolveAttack(g.models[0], data.weapon("herodic-hammer"), g.models[1], ScriptedRng(dice))
        return g
    }
    private fun at(text: String) = log.indexOfFirst { it.contains(text) }

    @Test fun `Press Down waits for the first blow's log line and its Fall, and a target out of reach is not struck again (Court p23, Rulebook p23) - RULES-36`() {
        val w = data.weapon("herodic-hammer")
        val probe = pressAtLedge(List(80) { 1 })   // a miss: only its dice counts are read
        probe.models[1].status = Status.ACTIVE; probe.models[1].pos = p(10, 2)
        val spec = resolve(probe, 0, w, 1).spec
        val hit = List(2 + kotlin.math.abs(spec.hitNet)) { 5 }
        // the dice of the Injury Roll that make its result a Down (7 or 8) with this attack's modifier
        val sum = 7 - spec.injMod
        val injury = listOf(sum / 2, sum - sum / 2) + List(kotlin.math.abs(spec.injDice)) { 1 }
        val holds = pressAtLedge(hit + injury + listOf(5, 5) + List(80) { 1 })
        assertEquals(p(10, 2), holds.models[1].pos, log.toString())
        assertTrue(at("Press Down") > at("ledge") && at("ledge") >= 0, log.toString())
        assertTrue(at("Press Down") > at("strikes") && at("strikes") >= 0, log.toString())
        val falls = pressAtLedge(hit + injury + List(80) { 1 })
        assertTrue(falls.models[1].alive && falls.models[1].pos.x > 10, log.toString())
        assertFalse(falls.near(falls.models[0], falls.models[1]))
        assertEquals(-1, at("Press Down"), log.toString())
    }

    @Test fun `Belly of the Beast marks the attacker once for each blow of a Press Down (Court p23) - RULES-36`() {
        val g = game(Triple(0, data.model("hell-knight+herodic-hammer"), p(2, 2)), Triple(1, with("wretched", "belly-of-the-beast"), p(3, 2)))
        g.choosers[0] = NoChoice.declineSuffering(); g.choosers[1] = NoChoice
        val rng = ScriptedRng(listOf(3, 4, 3, 4, 1, 1, 1, 3, 4, 3, 4) + List(80) { 1 })   // each blow hits and is a Minor Hit
        g.resolveAttack(g.models[0], data.weapon("herodic-hammer"), g.models[1], rng)
        assertEquals(1, log.count { it.contains("Press Down") }, log.toString())
        assertEquals(2, g.models[0].blood, log.toString())
    }

    // ---- Fool's Reward (p.21) -------------------------------------------------------------------------------------------------------------
    private class Pockets(val fills: Int) : BloodChooser {
        var asked = 0
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
        override fun fillPockets(g: GameState, target: ModelState, gain: Int): Boolean { asked++; return asked <= fills }
    }

    private fun blasts() = log.count { it.contains("with Fool's Reward: ") }

    private fun foolsGame(): GameState {
        val g = game(Triple(0, with("sorcerer", "fools-reward"), p(2, 2)), Triple(1, data.model("hell-knight"), p(6, 2)), Triple(0, data.model("hell-knight"), p(1, 2)))
        g.models[2].sin = 3
        return g
    }

    @Test fun `Fool's Reward is offered against an enemy within 8 inches that the caster sees`() {
        val g = foolsGame()
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "fools-reward" && it.targetId == 1 })
        g.models[1].pos = p(12, 2)
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "fools-reward" }, "12 inches is out of range")
    }

    @Test fun `a Goetic Warlock casts the Goetic Power it bought (Court p21)`() {
        val g = game(Triple(0, data.model("goetic-warlock+fools-reward"), p(2, 2)), Triple(1, data.model("hell-knight"), p(6, 2)), Triple(0, data.model("hell-knight"), p(1, 2)))
        g.models[2].sin = 3
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "fools-reward" && it.targetId == 1 })
    }

    @Test fun `a target that refuses to fill its pockets takes one blast`() {
        val g = foolsGame()
        val c = Pockets(0); g.choosers[1] = c
        g.apply(Action.Cast("fools-reward", 1, 1), ScriptedRng(List(80) { 1 }))
        assertEquals(1, blasts())
        assertEquals(1, c.asked)
        assertEquals(0, g.pocketed[1])
    }

    @Test fun `each time the target fills its pockets the sum grows by 5 and the caster blasts again`() {
        val g = foolsGame()
        val c = Pockets(2); g.choosers[1] = c
        g.apply(Action.Cast("fools-reward", 1, 1), ScriptedRng(List(120) { 1 }))
        assertEquals(10 + 15, g.pocketed[1], "10 ducats, then 15")
        assertEquals(3, c.asked, "asked after each of three blasts; the third time it refused")
        assertEquals(3, blasts(), log.joinToString(" | "))
    }

    // ---- Amass Wealth (p.20) ----------------------------------------------------------------------------------------------------------------
    @Test fun `Amass Wealth - 1 more Blessing Marker for a model that Activates with 3 Markers near its own Saint (Court p20)`() {
        fun blessingAfter(saintSide: Int, blood: Int, blessing: Int, sin: Int): Int {
            val models = listOf(ModelState(0, 0, 0, data.model("yoke-fiend"), p(2, 2)), ModelState(1, saintSide, 1, data.model("desecrated-saint+amass-wealth"), p(5, 2)),
                ModelState(2, 1, 2, data.model("wretched"), p(25, 2)))
            val g = GameState(data, Board(30, 5, List(150) { Terrain.OPEN }), models, 5, cache, ArrayList())
            g.startTurn(SeededRng(1))
            models[0].blood = blood; models[0].blessing = blessing; models[0].sin = sin
            g.beginActivation(models[0])
            return models[0].blessing
        }
        assertEquals(2, blessingAfter(0, blood = 1, blessing = 1, sin = 1), "3 Markers of any kind")
        assertEquals(0, blessingAfter(0, blood = 1, blessing = 0, sin = 1), "2 Markers are not enough")
        assertEquals(1, blessingAfter(1, blood = 1, blessing = 1, sin = 1), "an enemy Saint gives nothing")
    }
}
