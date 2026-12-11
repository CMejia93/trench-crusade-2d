package tc.engine.sim

import tc.engine.data.Stat
import tc.engine.data.WeaponKind
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variants
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Court abilities that the data stored as Battlekit, and Court Battlekit whose Keyword the data left out (finding of 2026-12-10, `docs/court-abilities-v1.1.md`).
 * The V1.1 Court compendium prints Corpse Candles, Auxilia Sorcerer and Insectile Stingers under a model's Abilities, never in an Armoury list;
 * the Unholy Relic (rulebook p.41) and the Shroud of Balak (p.42) are Equipment whose profile carries FEAR and TOUGH.
 */
class CourtAbilityKitTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun errs(vararg m: Pair<String, Int>, variant: String? = null) =
        Rosters.validate(data, Roster("t", m.toMap(), 3000, variant, 20)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun hasEffect(key: String, stat: Stat) = data.model(key).let { m -> (data.gearOf(m) + data.abilitiesOf(m)).flatMap { it.effects }.any { it.stat == stat } }
    private fun isKit(id: String) = data.rules.getValue(id).tags.let { "EQUIPMENT" in it || it.any { t -> t.startsWith("ARMOURY:") } }

    // ---- Corpse Candles (p.12) -------------------------------------------------------------------------------------------------------------
    @Test fun `Corpse Candles - a Hell Knight ability, FEAR for 5 ducats, not Equipment (p12)`() {
        assertFalse(isKit("fear-upgrade"), "the book prints it under the Hell Knight's Abilities, not in an Armoury list")
        val hk = data.model("hell-knight+fear-upgrade")
        assertTrue("fear-upgrade" in hk.abilities && "fear-upgrade" !in hk.gear)
        assertTrue("FEAR" in hk.keywords && hasEffect(hk.key, Stat.FEAR))
        assertEquals(data.totalCost(data.model("hell-knight")) + 5, data.totalCost(hk))
        assertTrue(data.rule("fear-upgrade").name.startsWith("Corpse Candles"))
        assertTrue(errs("praetor" to 1, "hell-knight+fear-upgrade" to 1).isEmpty())
        assertTrue(errs("praetor+fear-upgrade" to 1).any { "cannot take" in it }, "only a Hell Knight")
    }

    @Test fun `Corpse Candles does not count toward the Greed Battlekit minimum of a Hell Knight (pp12 and 20)`() {
        val e = errs("praetor+great-hammer-maul+reinforced-armour" to 1, "hell-knight+fear-upgrade+trench-shield+pistol+trench-knife+sword-axe" to 1, variant = "greed")
        assertTrue(e.any { "Hell Knight" in it && "at least 50" in it && "(it costs 36)" in it }, "36 of Battlekit, the ability's 5 left out: $e")
    }

    // ---- Auxilia Sorcerer (p.11) ----------------------------------------------------------------------------------------------------------
    @Test fun `Auxilia Sorcerer - a Sorcerer ability, LEADER for 5 ducats, not Equipment (p11)`() {
        assertFalse(isKit("auxilia-sorcerer"))
        val s = data.model("sorcerer+auxilia-sorcerer")
        assertTrue("auxilia-sorcerer" in s.abilities && "auxilia-sorcerer" !in s.gear && "LEADER" in s.keywords)
        val e = errs("sorcerer+auxilia-sorcerer+reinforced-armour+~standard-armour" to 1, variant = "greed")
        assertTrue(e.any { "Sorcerer" in it && "(it costs 44)" in it }, "the Greed minimum counts only Battlekit (p.20): $e")
    }

    // ---- Uncaring Gluttony (p.33) only chews Equipment ------------------------------------------------------------------------------------
    @Test fun `Uncaring Gluttony can chew an Unholy Relic but not Corpse Candles or Auxilia Sorcerer (p33)`() {
        val g = game(Triple(0, "sorcerer+uncaring-gluttony", p(2, 2)), Triple(1, "hell-knight+fear-upgrade+unholy-relic", p(8, 2)), Triple(1, "sorcerer+auxilia-sorcerer", p(9, 2)))
        g.models[0].sin = 2
        val picks = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "uncaring-gluttony" }.map { it.targetId to it.cmd }.toSet()
        assertEquals(setOf(1 to "unholy-relic"), picks)
    }

    // ---- Insectile Stingers (p.14) and its Wrath version (p.36) ---------------------------------------------------------------------------
    @Test fun `Insectile Stingers - a Pit Locust has no Melee Weapon but attacks with CLEAVE 2 and SHRAPNEL (p14)`() {
        val pl = data.model("pit-locust")
        assertTrue(pl.weapons.isEmpty(), "no Weapon: ${pl.weapons}")
        assertTrue("insectile-stingers" in pl.abilities)
        val atk = data.weaponsOf(pl).single()
        assertEquals("Insectile Stingers", atk.name)
        assertEquals(WeaponKind.MELEE, atk.kind)
        assertTrue("CLEAVE 2" in atk.tags && "SHRAPNEL" in atk.tags && "FIRE" !in atk.tags)
        assertEquals(90, data.totalCost(pl))
        val g = game(Triple(0, "pit-locust", p(2, 2)), Triple(1, "hell-knight", p(3, 2)))
        assertEquals(listOf(atk.id), g.fightWeapons(g.models[0]).map { it.id }, "the simulator still fights with it")
    }

    @Test fun `Insectile Stingers in Wrath - FIRE replaces SHRAPNEL (p36)`() {
        val key = Variants.granted(Variants.byId("wrath"), "pit-locust")
        val pl = data.model(key)
        assertTrue("insectile-stingers-fire" in pl.abilities && "insectile-stingers" !in pl.abilities && pl.weapons.isEmpty())
        val atk = data.weaponsOf(pl).single()
        assertTrue("CLEAVE 2" in atk.tags && "FIRE" in atk.tags && "SHRAPNEL" !in atk.tags)
    }

    @Test fun `rosters saved with the old stinger weapons still load`() {
        val old = data.model("pit-locust+fire-stingers+~poison-stingers")
        assertTrue(old.weapons.isEmpty() && "insectile-stingers-fire" in old.abilities && "insectile-stingers" !in old.abilities)
        assertTrue(Rosters.unknown(data, mapOf("pit-locust+fire-stingers+~poison-stingers" to 1, "pit-locust+~poison-stingers" to 1)).isEmpty())
        assertTrue("insectile-stingers" in data.model("pit-locust+~poison-stingers").abilities, "a lone ~poison-stingers no longer removes anything")
    }

    // ---- Mercurial Blade (p.31): only the target's Melee Weapons ---------------------------------------------------------------------------
    @Test fun `Mercurial Blade has nothing to borrow from a Pit Locust or from De-Coronate (pp14 and 31)`() {
        val g = game(Triple(0, "hell-knight+lying-knife", p(2, 2)), Triple(1, "pit-locust", p(3, 2)),
            Triple(1, Variants.granted(Variants.byId("wrath"), "pit-locust"), p(2, 3)), Triple(1, "hell-knight+usurpers-saw-wire", p(3, 3)))
        assertTrue(g.mercurialOptions(g.models[1]).isEmpty(), "Insectile Stingers are not a Melee Weapon")
        assertTrue(g.mercurialOptions(g.models[2]).isEmpty(), "nor are the Wrath stingers")
        assertTrue(g.borrowableWeapons(g.models[3]).none { it.id == "de-coronate" }, "De-Coronate is the Saw-Wire's Equipment attack, not a Melee Weapon")
        assertTrue(g.borrowableWeapons(g.models[3]).any { it.id == "hellblade" })
    }

    // ---- Unholy Relic (rulebook p.41) ------------------------------------------------------------------------------------------------------
    @Test fun `Unholy Relic gives its bearer FEAR (rulebook p41)`() {
        val rk = data.model("hell-knight+unholy-relic")
        assertTrue("FEAR" in rk.keywords && hasEffect(rk.key, Stat.FEAR))
        fun hit(def: String) = Resolver.resolve(data, AttackContext("yoke-fiend", "trench-club", def, range = RangeBand.SHORT, targetActivated = true, enforceLoadout = false)).spec.hitNet
        assertEquals(hit("hell-knight") - 1, hit("hell-knight+unholy-relic"), "FEAR: -1 DICE to Melee Attacks against it")
        val w = Rosters.validate(data, Roster("t", mapOf("praetor" to 1, "hell-knight+unholy-relic" to 1), 3000)).map { it.text }
        assertTrue(w.none { "Unholy Relic has no effect" in it })
    }

    // ---- Shroud of Balak (Sloth, p.42) -----------------------------------------------------------------------------------------------------
    @Test fun `Shroud of Balak gives TOUGH that the simulator applies (p42)`() {
        val s = data.model("sorcerer+shroud-of-balak")
        assertTrue("TOUGH" in s.keywords)
        assertTrue(Resolver.hasTough(data, s.key))
    }

    // ---- Golden Seat of Greed, Yoke Fiends (p.20) ------------------------------------------------------------------------------------------
    @Test fun `a Greed Yoke Fiend needs Battlekit worth at least 35 ducats (p20)`() {
        fun yf(e: List<String>) = e.filter { "Yoke Fiend" in it && "at least" in it }
        val k34 = "yoke-fiend+pistol+standard-armour+gas-mask+combat-helmet"   // Trench Club 3 + 6 + 15 + 5 + 5
        assertTrue(yf(errs("praetor+great-hammer-maul+reinforced-armour" to 1, "$k34+trench-knife" to 1, variant = "greed")).isEmpty(), "35 is enough")
        assertTrue(yf(errs("praetor+great-hammer-maul+reinforced-armour" to 1, k34 to 1, variant = "greed")).any { "at least 35" in it && "(it costs 34)" in it })
    }

    @Test fun `campaign Keywords printed on the Court profiles - Pit Locust and Desecrated Saint LIMITED POTENTIAL, Wretched and Yoke Fiends UNPROMOTABLE (pp14-15)`() {
        for (id in listOf("pit-locust", "desecrated-saint")) assertTrue("LIMITED POTENTIAL" in data.model(id).keywords, id)
        for (id in listOf("wretched", "wretched-arquebus", "yoke-fiend", "yoke-fiend-muzzled")) assertTrue("UNPROMOTABLE" in data.model(id).keywords, id)
    }
}
