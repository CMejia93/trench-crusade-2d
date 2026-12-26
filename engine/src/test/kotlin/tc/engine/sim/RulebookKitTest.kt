package tc.engine.sim

import tc.engine.data.Cond
import tc.engine.data.Effect
import tc.engine.data.Scope
import tc.engine.data.Stat
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.i18n.Tr
import tc.engine.rules.AttackContext
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** TEST-22: Battlekit and Mercenary rules that no other test checked (Rulebook V1.1, Mercenaries). */
class RulebookKitTest {
    private val data = TestShared.data
    private val sixes = IntArray(30) { 6 }
    private val fours = IntArray(30) { 4 }

    /** Whether this attack's Critical Success line turned on IGNORE ARMOUR. */
    private fun ignores(att: String, weapon: String, vararg dice: Int): Boolean {
        val g = bench(at(0, att, 5), at(1, "lieutenant+reinforced-armour+~standard-armour", 10))
        g.hit(weapon, *dice)
        return g.log!!.any { Tr.t("log.attacks.critical_hit_ignore_armour") in it }
    }

    @Test fun `Bull's Eye - a Critical Success with a Sniper Rifle ignores armour (p35)`() {
        assertTrue(ignores("lieutenant+sniper-rifle", "sniper-rifle", *sixes))
        assertFalse(ignores("lieutenant+sniper-rifle", "sniper-rifle", 4, 4, 1, 1, 1, 1), "a plain Success")
        assertFalse(ignores("lieutenant+bolt-action-rifle", "bolt-action-rifle", *sixes), "another rifle")
    }

    @Test fun `Liquid Fire - a Critical Success with an Incendiary Grenade or a Molotov Cocktail ignores armour (p38)`() {
        for (w in listOf("incendiary-grenade", "molotov-cocktail")) {
            assertTrue(ignores("trench-pilgrim+$w", w, *sixes), w)
            assertFalse(ignores("trench-pilgrim+$w", w, 4, 4, 1, 1, 1, 1), "$w, a plain Success")
        }
        assertFalse(ignores("lieutenant+frag-grenade", "frag-grenade", *sixes))
    }

    @Test fun `Tungsten-orichalcum Alloy Shot - one more INJURY DICE from a Heavy Shotgun at Short Range than other Shotguns (p35)`() {
        fun gain(w: String) = odds("lieutenant", w, "yeoman", range = tc.engine.rules.RangeBand.SHORT).injDice - odds("lieutenant", w, "yeoman", range = tc.engine.rules.RangeBand.LONG).injDice
        assertEquals(gain("shotgun") + 1, gain("heavy-shotgun"))
    }

    @Test fun `Deadly Embrace - no Retreat within 1 inch of a Tormentor Chain (p36)`() {
        fun retreats(att: String) = bench(at(0, "yeoman", 5), at(1, att, 6)).legalActions().any { it is Action.Retreat }
        assertFalse(retreats("hell-knight+tormentor-chain"))
        assertTrue(retreats("hell-knight"))
    }

    /** SIM-64: BLOCK is -1 DICE for Melee Attacks at its bearer by a model that charged this Turn (p24); Spear of Apollyon (Court p.38), Wrecker's Torch (Naval Raiders p.18). */
    @Test fun `BLOCK - every weapon with the Keyword has its effect against a charge (p24)`() {
        fun blocks(w: WeaponDef) = w.effects.any { it == Effect(Stat.HIT_DICE, -1, Scope.DEFENDING, listOf(Cond.MELEE, Cond.CHARGED)) }
        assertEquals(emptyList(), data.weapons.values.filter { "BLOCK" in it.tags && !blocks(it) }.map { it.id })
        for ((w, bearer) in listOf("spear-of-apollyon" to "praetor+spear-of-apollyon", "wreckers-torch" to "yeoman+wreckers-torch")) {
            fun dice(charged: Boolean) = Resolver.resolve(data, AttackContext("lieutenant", "sword-axe", bearer, attackerCharged = charged, enforceLoadout = false)).spec.hitNet
            assertTrue(w in data.model(bearer).weapons, bearer)
            assertEquals(dice(false) - 1, dice(true), w)
        }
    }

    @Test fun `Despatch - the Misericordia ignores armour only against a Down target (p37)`() {
        fun mod(down: Boolean) = Resolver.resolve(data, AttackContext("combat-medic", "misericordia", "lieutenant+reinforced-armour+~standard-armour", targetDown = down, enforceLoadout = false)).spec.injMod
        fun sword(down: Boolean) = Resolver.resolve(data, AttackContext("combat-medic", "sword-axe", "lieutenant+reinforced-armour+~standard-armour", targetDown = down, enforceLoadout = false)).spec.injMod
        assertEquals(sword(false), mod(false))
        assertTrue(mod(true) > sword(true), "the armour no longer counts")
    }

    @Test fun `Survey the Land - enemies do not infiltrate within 16 inches of Binoculars outside their own zone (p39)`() {
        fun nearest(scout: String): Double {
            val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", listOf("yeoman+trench-mole")), Warband("b", listOf(scout)), true, Scenario.SKIRMISH, ArrayList())
            val mole = g.models[0]; val foe = g.models[1]
            val zone = Deployment.zoneCells(g, 0, mole).toSet()
            foe.pos = Pos(g.board.width / 2, g.board.height / 2); g.deployedModels += foe
            return Deployment.allowedCells(g, mole).filter { it !in zone }.minOf { g.gapIn(mole, it, foe, foe.pos) }
        }
        assertTrue(nearest("lieutenant+binoculars") >= 16 - Geometry.EPS)
        assertTrue(nearest("lieutenant") < 16 - Geometry.EPS)
    }

    @Test fun `Inured to Pain - Martyrdom Pills take 1 INJURY DICE off attacks that hit the model (p40)`() {
        fun dice(target: String) = odds("shock-trooper", "sword-axe", target).injDice
        assertEquals(dice("lieutenant") - 1, dice("lieutenant+martyrdom-pills"))
    }

    @Test fun `Continuous Litany of Prayers - the Book of Battle Prayers forbids the Dash (p69)`() {
        fun dashes(key: String) = bench(at(0, key, 5), at(1, "yeoman", 30)).legalActions().any { it is Action.Dash }
        assertFalse(dashes("lieutenant+book-of-battle-prayers"))
        assertTrue(dashes("lieutenant"))
    }

    @Test fun `Brought to Heel - the Glory Restraining Muzzle adds 1 DICE to the Yoke Fiend's Ranged Attacks only (p73)`() {
        fun hit(att: String, w: String) = odds(att, w, "yeoman").hitNet
        assertEquals(hit("yoke-fiend", "shotgun") + 1, hit("yoke-fiend+restraining-muzzle-glory", "shotgun"))
        assertEquals(hit("yoke-fiend", "trench-club"), hit("yoke-fiend+restraining-muzzle-glory", "trench-club"))
    }

    @Test fun `Sister of Saint Cosmas - Expert Medic adds 2 DICE to Treat (Mercenaries p5)`() {
        fun treat(key: String) = bench(at(0, key, 5), at(1, "yeoman", 30)).let { it.explainTest(it.models[0], "RISKY TREAT").toString() }
        assertTrue("Expert Medic" in treat("sister-of-saint-cosmas-procession"))
        assertFalse("Expert Medic" in treat("lieutenant+medi-kit"))
    }

    @Test fun `Sister of Saint Cosmas - Finish the Fallen adds 1 INJURY DICE against a Down target that is not DEMONIC (Mercenaries p5)`() {
        fun dice(att: String, down: Boolean, living: Boolean = true) =
            Resolver.resolve(data, AttackContext(att, "misericordia", "yeoman", targetDown = down, targetLiving = living, enforceLoadout = false)).spec.injDice
        val sister = "sister-of-saint-cosmas-procession"
        val usual = dice("lieutenant", true) - dice("lieutenant", false)
        assertEquals(usual + 1, dice(sister, true) - dice(sister, false))
        assertEquals(usual, dice(sister, true, living = false) - dice(sister, false, living = false))
    }
}
