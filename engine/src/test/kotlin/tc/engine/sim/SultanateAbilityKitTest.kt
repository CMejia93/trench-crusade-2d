package tc.engine.sim

import tc.engine.data.Stat
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Sultanate abilities that the data stored as Battlekit, ability attacks stored as Melee Weapons, and kit the book includes in a price
 * (cross-faction check of 2026-12-10, `docs/sultanate-audit-v1.1.md`). Page numbers are those of the V1.1 Sultanate of the Iron Wall compendium.
 */
class SultanateAbilityKitTest {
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
    /** Bought as an ability the model's entry offers: not Battlekit, not in the Armoury. */
    private fun isOption(id: String) = data.rule(id).tags.let { "POWER" in it && "ABILITY" in it && "OPTION:SULTANATE" in it && "EQUIPMENT" !in it && it.none { t -> t.startsWith("ARMOURY:") } }

    // ---- Royal Lion (Lion of Jabir, p.15) ---------------------------------------------------------------------------------------------------
    @Test fun `Royal Lion FEAR - a Lion of Jabir ability for 5 ducats, not Armoury Equipment (p15)`() {
        assertTrue(isOption("royal-lion-fear"))
        val lion = data.model("lion-of-jabir+royal-lion-fear+~standard-armour")
        assertTrue("royal-lion-fear" in lion.abilities && "royal-lion-fear" !in lion.gear)
        assertTrue("FEAR" in lion.keywords)
        assertTrue(data.abilitiesOf(lion).flatMap { it.effects }.any { it.stat == Stat.FEAR }, "FEAR is applied in play")
        assertEquals(65, data.totalCost(lion), "60 + 5")
        assertTrue(errs("yuzbasi" to 1, "lion-of-jabir+royal-lion-fear+cleave-upgrade" to 1).isEmpty())
        assertTrue(errs("yuzbasi" to 1, "janissary+royal-lion-fear" to 1).any { "cannot take" in it }, "only a Lion of Jabir")
    }

    @Test fun `Royal Lion CLEAVE 2 - a Lion of Jabir ability that makes Teeth and Claws CLEAVE 2 (p15)`() {
        assertTrue(isOption("cleave-upgrade"))
        val g = game(Triple(0, "lion-of-jabir+cleave-upgrade", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)), Triple(0, "lion-of-jabir", p(4, 2)))
        assertTrue("cleave-upgrade" in g.models[0].def.abilities)
        assertEquals(2, g.cleaveCount(data.weapon("teeth-and-claws"), g.models[0]))
        assertEquals(1, g.cleaveCount(data.weapon("teeth-and-claws"), g.models[2]))
        assertEquals(65, data.totalCost(data.model("lion-of-jabir+cleave-upgrade+~standard-armour")))
    }

    // ---- Janissary Veteran (Yüzbaşı p.11; Silahdar p.19) ------------------------------------------------------------------------------------
    @Test fun `Janissary Veteran - Yuzbasi and Silahdar ability for 5 ducats (pp11 and 19)`() {
        assertTrue(isOption("janissary-veteran"))
        assertEquals(data.totalCost(data.model("yuzbasi")) + 5, data.totalCost(data.model("yuzbasi+janissary-veteran")))
        assertTrue(errs("yuzbasi+janissary-veteran" to 1).isEmpty())
        // "The Silahdar uses the Yüzbaşı Warband Entry": it can be a Janissary Veteran too
        assertTrue(errs("silahdar+janissary-veteran" to 1, "sultanate-sapper" to 1, variant = "ironwall").isEmpty())
        assertTrue(errs("yuzbasi" to 1, "janissary+janissary-veteran" to 1).any { "cannot take" in it }, "a Janissary already has Mehterân")
    }

    // ---- Light Skirmishers (Azebs, p.14) ---------------------------------------------------------------------------------------------------
    @Test fun `Light Skirmishers - an Azeb ability for 5 ducats giving SKIRMISHER (p14)`() {
        assertTrue(isOption("light-skirmishers"))
        val azeb = data.model("azeb-skirmisher+light-skirmishers")
        assertTrue("light-skirmishers" in azeb.abilities && azeb.gear.isEmpty())
        assertTrue("SKIRMISHER" in azeb.keywords)
        assertEquals(data.totalCost(data.model("azeb-skirmisher")) + 5, data.totalCost(azeb))
        assertTrue(errs("yuzbasi" to 1, "azeb-skirmisher+light-skirmishers" to 6).isEmpty())
        assertTrue(errs("jabirean-alchemist" to 1, "azeb-kavass-skirmisher+light-skirmishers" to 1, variant = "wisdom").any { "cannot take" in it },
            "Kavasses lose the Light Skirmisher ability (p22)")
    }

    // ---- Fida'i of Alamut (p.17) and the House of Wisdom (p.22) ------------------------------------------------------------------------------
    @Test fun `Assassin Acolytes and the Arts of Assassination are abilities (p17)`() {
        for (id in listOf("assassin-acolyte", "hallucinogen-disguise", "mirage-of-time", "secret-paths", "thunderbolt-of-alamut")) assertTrue(isOption(id), id)
        val acolyte = data.model("azeb-skirmisher+assassin-acolyte")
        assertTrue("assassin-acolyte" in acolyte.abilities && "INFILTRATOR" in acolyte.keywords)
        assertEquals(data.totalCost(data.model("azeb-skirmisher")) + 10, data.totalCost(acolyte))
        assertTrue(errs("master-assassin+mirage-of-time" to 1, "sultanate-assassin+thunderbolt-of-alamut" to 1, "azeb-skirmisher+assassin-acolyte" to 3, variant = "fidai").isEmpty())
        assertTrue(errs("master-assassin+mirage-of-time" to 1, "azeb-skirmisher+assassin-acolyte" to 4, variant = "fidai").any { "limit 3" in it })
        assertTrue(errs("master-assassin+mirage-of-time" to 1, "sultanate-assassin+mirage-of-time" to 1, variant = "fidai").any { "limit 1" in it },
            "every Assassin that has an ability must have a different one")
        assertTrue(errs("master-assassin+mirage-of-time+thunderbolt-of-alamut" to 1, variant = "fidai").any { "only one Art" in it })
        assertTrue(errs("yuzbasi" to 1, "azeb-skirmisher+assassin-acolyte" to 1).any { "variant" in it }, "Fida'i of Alamut only")
        val mirage = data.model("master-assassin+mirage-of-time")
        assertTrue(data.abilitiesOf(mirage).flatMap { it.effects }.any { it.stat == Stat.HIT_DICE }, "Mirage of Time still applies its -1 DICE")
    }

    @Test fun `Secrets of the House of Wisdom are abilities (p22)`() {
        for (id in listOf("secret-medicine", "secret-cartography", "secret-takwin", "secret-chemistry", "secret-philosophy")) assertTrue(isOption(id), id)
        val a = data.model("jabirean-alchemist+secret-philosophy")
        assertTrue("secret-philosophy" in a.abilities && "NEGATE FEAR" in a.keywords)
        assertTrue(errs("jabirean-alchemist+secret-medicine" to 1, variant = "wisdom").isEmpty())
        assertTrue(errs("jabirean-alchemist+secret-medicine+medi-kit" to 1, variant = "wisdom").any { "Medi-kit" in it })
        assertTrue(errs("jabirean-alchemist+secret-medicine+secret-philosophy" to 1, variant = "wisdom").any { "only one Secret" in it })
    }

    // ---- Attacks made without a Melee Weapon (Teeth and Claws p.15, Trample p.16, Pummelling Blows p.24) ----------------------------------
    @Test fun `Mercurial Blade cannot borrow from Trample, Teeth and Claws or Pummelling Blows (Court p31)`() {
        for (id in listOf("teeth-and-claws", "trample", "pummelling-blows")) assertTrue("ABILITY-ATTACK" in data.weapon(id).tags, id)
        val g = game(Triple(0, "hell-knight+lying-knife", p(2, 2)), Triple(1, "brazen-bull", p(3, 2)), Triple(1, "lion-of-jabir+cleave-upgrade", p(2, 3)),
            Triple(1, "takwin-homunculus+formula-additional-arm", p(3, 3)))
        val bull = g.mercurialOptions(g.models[1]).map { it.label }
        assertTrue(bull.none { it.startsWith("Trample") }, "Trample does not use a Melee Weapon: $bull")
        assertTrue(bull.any { it.startsWith("Titan Zulfiqar") }, "the Titan Zulfiqar is a Melee Weapon: $bull")
        assertTrue(g.borrowableWeapons(g.models[2]).isEmpty(), "a Lion of Jabir has no Melee Weapon")
        assertTrue(g.borrowableWeapons(g.models[3]).isEmpty(), "nor has a Takwin Homunculus")
        // the attacks themselves are unchanged
        assertTrue(g.meleeWeapons(g.models[1]).any { it.id == "trample" } && g.meleeWeapons(g.models[2]).any { it.id == "teeth-and-claws" })
    }

    // ---- Sipahi Automaton Cavalry (Defenders of the Iron Wall, p.19) ------------------------------------------------------------------------
    @Test fun `Sipahi Automaton Cavalry costs 110 ducats with its Battlekit included (p19)`() {
        assertEquals(110, data.totalCost(data.model("sipahi-automaton")))
        val r = Roster("t", mapOf("silahdar" to 1, "sipahi-automaton" to 1), 700, "ironwall", 0)
        assertEquals(data.totalCost(data.model("silahdar")) + 110, Rosters.cost(data, r))
        assertTrue(errs("silahdar" to 1, "sipahi-automaton" to 1, variant = "ironwall").isEmpty())
        val s = data.model("sipahi-automaton")
        assertTrue(listOf("jezzail", "great-sword-axe", "reinforced-armour", "alchemical-ammunition", "combat-helmet").all { it in s.fixed }, "the Mamluk Faris always has it")
    }
}
