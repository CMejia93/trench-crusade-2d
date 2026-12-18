package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.roster.Variants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Blessing Markers (caps, spending, sources) and ASSAULT weapons and grenades. */
class BlessingAssaultTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(begin: Boolean = true, vararg ms: Triple<Int, String, Pos>, log: ArrayList<String> = ArrayList()): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); if (begin) g.beginActivation(models[0])
        return g
    }

    @Test fun `a model never holds more than six Blessing Markers`() {
        val g = game(true, Triple(0, "yuzbasi", p(2, 2)), Triple(1, "janissary", p(20, 2)))
        val m = g.models[0]
        assertEquals(6, g.addBlessing(m, 9)); assertEquals(6, m.blessing)
        assertEquals(0, g.addBlessing(m)); m.blessing = 4; assertEquals(2, g.addBlessing(m, 5))
    }

    @Test fun `the default policy spends Blessing Markers on rolls that gain from them and on injuries`() {
        val g = game(true, Triple(0, "yuzbasi", p(2, 2)), Triple(1, "janissary", p(20, 2)))
        val m = g.models[0]; m.blessing = 4
        assertTrue(g.autoBlessingRoll(m, 0, true) in 1..4, "a Risky roll at no dice is worth a marker")
        assertEquals(0, g.autoBlessingRoll(m.also { it.blessing = 0 }, 0, true))
        m.blessing = 5
        assertEquals(3, g.autoBlessingInjury(m, 2)); assertEquals(1, g.autoBlessingInjury(m, -2)); assertEquals(0, g.autoBlessingInjury(m, -3))
    }

    @Test fun `Blessing Markers spent on an Injury Roll leave the model and the chooser can decide`() {
        class Spender(val n: Int) : BloodChooser {
            override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
            override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
            override fun spendBlessingOnInjury(g: GameState, target: ModelState, attacker: ModelState, injuryDice: Int) = n
        }
        var spent = false
        for (seed in 1..40) {
            val log = ArrayList<String>()
            val g = game(true, Triple(0, "praetor", p(2, 2)), Triple(1, "janissary", p(3, 2)), log = log)
            g.models[1].blessing = 3; g.choosers[1] = Spender(2)
            g.apply(Action.Fight(1, "sword-axe"), SeededRng(seed.toLong()))
            if (log.any { "spends 2 Blessing Marker(s): -2 INJURY DICE" in it }) { assertEquals(1, g.models[1].blessing); spent = true; break }
        }
        assertTrue(spent, "some seed lands the hit")
    }

    @Test fun `Blessing Markers add dice to a Risky roll`() {
        class Giver : BloodChooser {
            override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
            override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
            override fun spendBlessingOnRoll(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String) = 2
        }
        val log = ArrayList<String>()
        val g = game(true, Triple(0, "yuzbasi", p(2, 2)), Triple(1, "janissary", p(25, 2)), log = log)
        g.models[0].blessing = 3; g.choosers[0] = Giver()
        g.apply(Action.Dash(p(6, 2)), SeededRng(3))
        assertEquals(1, g.models[0].blessing); assertTrue(log.any { "spends 2 Blessing Marker(s): +2 DICE" in it })
    }

    @Test fun `BLESSED (X) places that many markers at the start of the game`() {
        val g = game(false, Triple(0, "yuzbasi+holy-relic", p(2, 2)), Triple(1, "janissary", p(20, 2)))
        assertEquals(1, g.models[0].blessing)
    }

    @Test fun `Book of Battle Prayers speaks a blessing within 12 inches and forbids dashing`() {
        val g = game(true, Triple(0, "yuzbasi+book-of-battle-prayers", p(2, 2)), Triple(0, "janissary", p(10, 2)), Triple(0, "janissary", p(20, 2)), Triple(1, "janissary", p(28, 2)))
        assertEquals(0, g.dashBudget())
        val targets = g.castOptions(g.models[0]).filter { it.spell == "speak-a-blessing" }.map { it.targetId }
        assertEquals(listOf(1), targets)
        var blessed = false
        for (seed in 1..40) {
            val h = game(true, Triple(0, "yuzbasi+book-of-battle-prayers", p(2, 2)), Triple(0, "janissary", p(10, 2)), Triple(1, "janissary", p(28, 2)))
            h.apply(Action.Cast("speak-a-blessing", 1, 0, ""), SeededRng(seed.toLong()))
            if (h.models[1].blessing == 1) { blessed = true; assertFalse(h.act.ended, "a plain Success Roll does not end the activation"); break }
        }
        assertTrue(blessed)
    }

    @Test fun `Greedy Hearts takes Blessing Markers from models above the Weregild Threshold`() {
        val g = game(true, Triple(0, "praetor+greedy-hearts", p(2, 2)), Triple(1, "brazen-bull", p(4, 2)), Triple(1, "wretched", p(3, 2)))
        val m = g.models[0]; m.sin = 1
        g.models[1].blessing = 2; g.models[2].blessing = 1
        assertEquals(listOf(g.models[1]), g.theftCandidates(m, "greedy-hearts", -1), "only the pricey model is above the Threshold of 100")
        assertTrue(g.castOptions(m).any { it.spell == "greedy-hearts" })
        g.apply(Action.Cast("greedy-hearts", -1, 1, ""), SeededRng(1))
        assertEquals(2, m.blessing); assertEquals(0, g.models[1].blessing); assertEquals(1, g.models[2].blessing); assertEquals(0, m.sin)
    }

    @Test fun `Amass Wealth gives a Blessing Marker to a model with three markers and halves the Threshold`() {
        val g = game(false, Triple(0, "praetor", p(4, 2)), Triple(0, "desecrated-saint+amass-wealth", p(2, 2)), Triple(1, "janissary", p(8, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        g.models[0].blood = 3
        g.beginActivation(g.models[0])
        assertEquals(1, g.models[0].blessing)
        assertEquals(50, g.thresholdFor(g.models[2])); assertEquals(100, g.thresholdFor(g.models[3]))
    }

    @Test fun `Coin Song gives a Blessing Marker only when both Ring Gun attacks hit`() {
        val seen = HashSet<Int>()
        for (seed in 1..60) {
            val log = ArrayList<String>()
            val g = game(true, Triple(0, "praetor+ring-gun-40", p(2, 2)), Triple(1, "janissary", p(5, 2)), log = log)
            g.apply(Action.Shoot(1, "ring-gun-40"), SeededRng(seed.toLong()))
            seen += g.models[0].blessing
            assertEquals(g.models[0].blessing == 1, log.any { "Coin Song" in it })
        }
        assertTrue(1 in seen && 0 in seen && seen.max() == 1, "seen $seen")
    }

    @Test fun `Masters of the Grenade adds 4 inches to every Grenade for a Prussian warband`() {
        val plain = data.model("shock-trooper+frag-grenade")
        val masters = data.model("shock-trooper+frag-grenade+masters-of-the-grenade")
        assertEquals(8, data.weaponsOf(plain).first { it.id == "frag-grenade" }.range)
        assertEquals(12, data.weaponsOf(masters).first { it.id == "frag-grenade" }.range)
        assertEquals(24, data.weaponsOf(masters).first { it.id == "shotgun" }.range?.let { it * 2 } ?: 0, "other weapons keep their range")
        assertTrue("masters-of-the-grenade" in Variants.granted(Variants.byId("prussia"), "shock-trooper"))
        val g = game(true, Triple(0, "shock-trooper+frag-grenade+masters-of-the-grenade", p(2, 2)), Triple(1, "janissary", p(13, 2)))
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "frag-grenade" })
        val h = game(true, Triple(0, "shock-trooper+frag-grenade", p(2, 2)), Triple(1, "janissary", p(13, 2)))
        assertFalse(h.legalActions().any { it is Action.Shoot && it.weaponId == "frag-grenade" })
    }

    @Test fun `only an ASSAULT weapon can shoot after a Fight or Charge`() {
        val g = game(true, Triple(0, "praetor+semi-automatic-rifle", p(2, 2)), Triple(1, "janissary", p(9, 2)))
        fun shoots() = g.legalActions().filterIsInstance<Action.Shoot>().map { it.weaponId }.toSet()
        assertTrue("pistol" in shoots() && "semi-automatic-rifle" in shoots())
        g.act.fought = true
        assertEquals(setOf("semi-automatic-rifle"), shoots())
        g.act.fought = false; g.act.charged = true
        assertEquals(setOf("semi-automatic-rifle"), shoots())
    }

    @Test fun `a Rocket-Propelled Grenade blows a survivor back and then must reload`() {
        var moved = false
        for (seed in 1..60) {
            val log = ArrayList<String>()
            val g = game(true, Triple(0, "praetor+rocket-propelled-grenade", p(2, 2)), Triple(1, "brazen-bull", p(12, 2)), log = log)
            g.apply(Action.Shoot(1, "rocket-propelled-grenade"), SeededRng(seed.toLong()))
            assertTrue(g.act.ended, "RELOAD ends the activation")
            if (log.any { "blown" in it }) { assertTrue(g.models[1].pos.x > 12 && g.models[1].alive); moved = true; break }
        }
        assertTrue(moved)
        val g = game(true, Triple(0, "praetor+rocket-propelled-grenade", p(2, 2)), Triple(1, "brazen-bull", p(12, 2)))
        g.apply(Action.Shoot(1, "rocket-propelled-grenade"), SeededRng(1))
        assertTrue("rocket-propelled-grenade" in g.models[0].usedUp)
    }

    @Test fun `All are Beneath Me gives one Blessing Marker per Activation when a lower enemy is in sight`() {
        val flat = game(true, Triple(0, "praetor+laurels-of-the-supreme", p(2, 2)), Triple(1, "janissary", p(8, 2)))
        assertEquals(0, flat.models[0].blessing, "level ground gives nothing")
        val raised = List(150) { if (it % 30 in 1..4 && it / 30 in 1..3) 3 else 0 }     // the praetor stands on a 3" platform (big enough for its 50mm base, Rulebook p.15)
        val ms = listOf(ModelState(0, 0, 0, data.model("praetor+laurels-of-the-supreme"), p(2, 2)), ModelState(1, 1, 0, data.model("janissary"), p(8, 2)))
        val g = GameState(data, Board(30, 5, List(150) { Terrain.OPEN }, raised), ms, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        assertEquals(1, ms[0].blessing)
        g.apply(Action.Move(p(3, 2)), SeededRng(2))
        assertEquals(1, ms[0].blessing, "once per Activation")
    }
}
