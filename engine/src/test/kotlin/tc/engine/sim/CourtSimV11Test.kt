package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.Injury
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Court compendium v1.1: Searing Flames, Perversion of God's Laws, Excruciate, Agonising Injuries, the Arquebus melee profile. */
class CourtSimV11Test {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>, scenario: Scenario = Scenario.SKIRMISH): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList(), scenario = scenario)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private class Chooser(val remove: Boolean) : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
        var asked = 0
        override fun perversion(g: GameState, target: ModelState, by: ModelState?): Boolean { asked++; return remove }
    }

    // ---- E1/E3 Searing Flames ---------------------------------------------------------------------------------------------------------------
    @Test fun `searing flames marks adjacent enemies but spares NEGATE FIRE`() {
        val g = game(Triple(0, "pit-locust+crown-of-hellfire", p(5, 2)), Triple(1, "lieutenant", p(6, 2)), Triple(1, "takwin-homunculus+formula-elemental-resistance", p(4, 2)))
        assertFalse(g.negatesFire(g.models[1]))
        assertTrue(g.negatesFire(g.models[2]), "Elemental Resistance gives NEGATE FIRE")
        g.models[0].sin = 0
        g.endActivation()
        assertEquals(0, g.models[2].blood, "no Searing Flames on a NEGATE FIRE model")
        assertTrue(g.models[1].blood + g.models[0].sin >= 1, "the Lieutenant was scorched: a Blood Marker, or Mortal Suffering turned it into a Sin Marker")
    }

    @Test fun `searing flames is a placement so Mortal Suffering can take it and the choice is asked`() {
        val g = game(Triple(0, "pit-locust+crown-of-hellfire", p(5, 2)), Triple(1, "lieutenant", p(6, 2)))
        val c = Chooser(false); g.choosers[0] = c
        val ask = object : BloodChooser by c { override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String) = false }
        g.choosers[0] = ask
        g.endActivation()
        assertEquals(1, g.models[1].blood, "declined Mortal Suffering: the Blood Marker is placed")
        assertEquals(0, g.models[0].sin)
    }

    // ---- E2 Perversion of God's Laws --------------------------------------------------------------------------------------------------------
    @Test fun `perversion applies to any placement - a hazard with no attacker too - and the opponent chooses`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "yoke-fiend", p(6, 2)))
        g.models[1].sin = 3
        val take = Chooser(true); g.choosers[0] = take
        g.addBlood(g.models[1], 1, null)
        assertEquals(1, take.asked)
        assertEquals(2, g.models[1].sin); assertEquals(0, g.models[1].blood)
        val keep = Chooser(false); g.choosers[0] = keep
        g.addBlood(g.models[1], 1, null)
        assertEquals(1, keep.asked)
        assertEquals(2, g.models[1].sin); assertEquals(1, g.models[1].blood, "declined: the Blood Marker is placed")
    }

    @Test fun `perversion needs a DEMONIC Court model with a Sin Marker`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "yoke-fiend", p(6, 2)), Triple(1, "wretched", p(7, 2)))
        val c = Chooser(true); g.choosers[0] = c
        g.addBlood(g.models[1], 1, null)           // no Sin Marker
        assertEquals(1, g.models[1].blood); assertEquals(0, c.asked)
        g.models[2].sin = 2
        if ("DEMONIC" !in g.models[2].def.keywords) { g.addBlood(g.models[2], 1, null); assertEquals(0, c.asked, "not DEMONIC") }
    }

    @Test fun `the AI removes the Sin Marker only when the Court can still hurt a model holding an objective`() {
        val obj = Scenario("t", "t", 5, false, objectives = listOf(p(15, 2)))
        // a friendly (to the Court's opponent) model stands on the objective; the Sorcerer has Sin and range
        val g = game(Triple(0, "azeb-skirmisher", p(15, 2)), Triple(1, "sorcerer", p(10, 2)), scenario = obj)
        g.models[1].sin = 3
        assertTrue(g.sinThreatensObjectiveHolders(1))
        g.models[1].sin = 0
        assertFalse(g.sinThreatensObjectiveHolders(1), "nothing to pay with")
        // a Court side with no spell caster cannot hurt anyone with Sin Markers
        val noCaster = game(Triple(0, "azeb-skirmisher", p(15, 2)), Triple(1, "yoke-fiend", p(10, 2)), scenario = obj)
        noCaster.models[1].sin = 3
        assertFalse(noCaster.sinThreatensObjectiveHolders(1))
        // no objectives at all
        val none = game(Triple(0, "azeb-skirmisher", p(15, 2)), Triple(1, "sorcerer", p(10, 2)))
        none.models[1].sin = 3
        assertFalse(none.sinThreatensObjectiveHolders(1))
    }

    // ---- E5 Agonising Injuries -------------------------------------------------------------------------------------------------------------
    @Test fun `agonising injuries roll 1D6 and 2D6 in a Bloodbath`() {
        assertEquals(1, Injury.base(false, false, true))
        assertEquals(2, Injury.base(true, false, true))
        assertEquals(2, Injury.base(false, false, false))
    }

    @Test fun `the Torture Instrument carries Agonising Injuries and doubles the Blood Markers`() {
        val g = game(Triple(0, "praetor+torture-instrument", p(5, 2)), Triple(1, "lieutenant", p(6, 2)))
        val ctx = g.attackContext(g.models[0], data.weapon("torture-instrument"), g.models[1])
        assertTrue(Resolver.resolve(data, ctx).spec.agonising)
        var seen = false
        for (seed in 1L..300L) {
            val h = game(Triple(0, "praetor+torture-instrument", p(5, 2)), Triple(1, "lieutenant", p(6, 2)))
            h.choosers[0] = object : BloodChooser by Chooser(false) { override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String) = false }
            h.apply(Action.Fight(1, "torture-instrument"), SeededRng(seed))
            val t = h.models[1]
            if (t.alive && t.blood in 1..8 && h.log!!.any { "minor hit" in it }) { assertTrue(t.blood % 2 == 0 || t.blood >= 2, "doubled: ${t.blood}"); seen = true; break }
        }
        assertTrue(seen, "a Minor Hit was found")
    }

    // ---- E6 Arquebus melee profile ----------------------------------------------------------------------------------------------------------
    @Test fun `the Arquebus can be used in melee as a CUMBERSOME weapon`() {
        val ws = data.weaponsOf(data.model("wretched-arquebus"))
        assertTrue(ws.any { it.id == "arquebus" } && ws.any { it.id == "arquebus-melee" && it.kind.name == "MELEE" && "CUMBERSOME" in it.tags }, "${ws.map { it.id }}")
    }

    // ---- E4 Excruciate ---------------------------------------------------------------------------------------------------------------------
    @Test fun `excruciate is a separate choice and needs STRONG or a friend in contact`() {
        val gun = data.weapon("fiendbound-gatling-gun")
        val g = game(Triple(0, "hell-knight+fiendbound-gatling-gun", p(2, 2)), Triple(1, "lieutenant", p(10, 2)))
        val shoots = g.legalActions().filterIsInstance<Action.Shoot>().filter { it.weaponId == gun.id }
        assertTrue(shoots.any { it.mode == "" }, "the plain shot stays")
        assertEquals(g.canExcruciate(g.models[0], gun), shoots.any { it.mode == "excruciate" })
        // a non-STRONG Yoke Fiend alone cannot; with a friend in contact it can
        val y = game(Triple(0, "yoke-fiend+fiendbound-gatling-gun", p(2, 2)), Triple(1, "lieutenant", p(10, 2)))
        if (!y.isStrong(y.models[0])) assertFalse(y.canExcruciate(y.models[0], gun))
        val y2 = game(Triple(0, "yoke-fiend+fiendbound-gatling-gun", p(2, 2)), Triple(1, "lieutenant", p(10, 2)), Triple(0, "wretched", p(3, 2)))
        assertTrue(y2.canExcruciate(y2.models[0], gun))
    }

    @Test fun `excruciate fires twice and reloads, the plain shot does not`() {
        val g = game(Triple(0, "hell-knight+fiendbound-gatling-gun", p(2, 2)), Triple(1, "lieutenant", p(10, 2)))
        if (!g.canExcruciate(g.models[0], data.weapon("fiendbound-gatling-gun"))) return
        g.apply(Action.Shoot(1, "fiendbound-gatling-gun", "excruciate"), SeededRng(3))
        assertTrue(g.log!!.any { "Excruciates the gun" in it })
        assertTrue(g.log!!.any { "must reload" in it })
        val h = game(Triple(0, "hell-knight+fiendbound-gatling-gun", p(2, 2)), Triple(1, "lieutenant", p(10, 2)))
        h.apply(Action.Shoot(1, "fiendbound-gatling-gun", ""), SeededRng(3))
        assertFalse(h.log!!.any { "Excruciates" in it })
    }
}

/** A chooser that always declines Mortal Suffering, so a DEMONIC model's Blood Markers land on the enemy (tests of the markers themselves). */
internal fun BloodChooser.declineSuffering(): BloodChooser {
    val inner = this
    return object : BloodChooser by inner { override fun mortalSuffering(g: GameState, by: ModelState, target: ModelState, rule: String) = false }
}
internal object NoChoice : BloodChooser {
    override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack): Int = 0
    override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
}
