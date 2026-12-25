package tc.engine.sim

import tc.engine.data.Stat
import tc.engine.dice.ScriptedRng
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
        assertTrue(listOf("mamluk-jezzail", "mamluk-great-sword", "reinforced-armour", "alchemical-ammunition", "combat-helmet").all { it in s.fixed }, "the Mamluk Faris always has it")
    }

    @Test fun `Sipahi has the Mamluk Faris Keywords - SULTANATE replaces MERCENARY, no ARTIFICIAL (p19, Mercenaries p12)`() {
        for (id in tc.engine.roster.SIPAHI) {
            val k = data.model(id).keywords
            assertEquals(listOf("SULTANATE", "IGNORE OFF-HAND"), k, id)
        }
    }

    @Test fun `Sipahi has any of the three Mamluk Faris loadouts at 110 ducats, 0-1 in all (Mercenaries p12, p19)`() {
        val kit = mapOf(
            "sipahi-automaton" to listOf("mamluk-great-sword"),
            "sipahi-automaton-polearm" to listOf("polearm", "trench-shield"),
            "sipahi-automaton-pistol" to listOf("pistol", "sword-axe"),
        )
        for ((id, own) in kit) {
            val m = data.model(id)
            assertEquals(110, data.totalCost(m), id)
            assertTrue((own + listOf("mamluk-jezzail", "reinforced-armour", "alchemical-ammunition", "combat-helmet")).all { it in m.fixed && (it in m.weapons || it in m.gear) }, id)
            assertTrue(errs("silahdar" to 1, id to 1, variant = "ironwall").isEmpty(), "$id: ${errs("silahdar" to 1, id to 1, variant = "ironwall")}")
        }
        // "up to 1 Sipahi Automaton Cavalry", whatever its loadout
        assertTrue(errs("silahdar" to 1, "sipahi-automaton" to 1, "sipahi-automaton-pistol" to 1, variant = "ironwall").isNotEmpty())
        assertTrue(errs("silahdar" to 1, "sipahi-automaton-polearm" to 2, variant = "ironwall").isNotEmpty())
    }

    @Test fun `Sipahi cannot have any other Battlekit (Mercenaries p5 and p12)`() {
        for (extra in listOf("gas-mask", "frag-grenade", "rocket-propelled-grenade", "troop-flag", "medi-kit", "sniper-scope"))
            assertTrue(errs("silahdar" to 1, "sipahi-automaton+$extra" to 1, variant = "ironwall").any { "other Battlekit" in it }, extra)
        val r = Roster("t", mapOf("silahdar" to 1, "sipahi-automaton" to 1), 1000, "ironwall", 20)
        assertTrue(Rosters.options(data, r, "sipahi-automaton").none { it.allowed && !it.has }, "the Builder offers it nothing to buy")
    }

    @Test fun `Martial Prowess - the Great Sword is not HEAVY, the Jezzail is ASSAULT with Shield Combo (Mercenaries p12)`() {
        val gs = data.weapons.getValue("mamluk-great-sword"); val jz = data.weapons.getValue("mamluk-jezzail")
        assertFalse("HEAVY" in gs.tags)
        assertTrue("ASSAULT" in jz.tags && "SHIELD COMBO" in jz.tags)
        // the rest of each profile is the Armoury one
        assertEquals(data.weapons.getValue("great-sword-axe").effects, gs.effects)
        assertEquals(data.weapons.getValue("jezzail").range, jz.range)
        assertTrue("mamluk-jezzail" in data.rule("alchemical-ammunition").onlyWeapons)
        val g = game(Triple(0, "sipahi-automaton", p(1, 1)), Triple(1, "janissary", p(3, 1)))
        assertFalse(g.noChargeBonus(g.models[0]), "no HEAVY weapon: it keeps its Charge Bonus")
        assertTrue(g.isAssault(jz))
        // Polearm, Trench Shield and the Jezzail together: the shield is allowed by Shield Combo on both 2-Handed weapons
        assertTrue(tc.engine.roster.Loadout.violations(data, data.model("sipahi-automaton-polearm")).isEmpty())
    }

    @Test fun `Blend In - a Cloak of Alamut in Cover costs -2 DICE instead of -1 (p9)`() {
        fun net(kit: String, cover: Boolean) = odds("yeoman", "bolt-action-rifle", "janissary$kit", cover = cover).hitNet
        assertEquals(net("", true) - 1, net("+cloak-of-alamut", true))
        assertEquals(net("", false), net("+cloak-of-alamut", false))
    }

    @Test fun `Industrial Tool - a Brazen Bull with a Marid Shovel has COVER on Open ground until it moves (p9)`() {
        val g = bench(at(0, "brazen-bull+marid-shovel", 5), at(1, "yeoman", 30))
        assertTrue(g.models[0].fortified)
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first(), SeededRng(1))
        assertFalse(g.models[0].fortified)
    }

    @Test fun `Cause Confusion - a failed Melee Attack on a Takwin Anqa Bird ends the attacker's Activation (p10)`() {
        fun ended(kit: String): Boolean {
            val g = bench(at(0, "yeoman+sword-axe", 5), at(1, "janissary$kit", 6))
            g.hit("sword-axe", 1, 1, 1, 1)
            return g.act.ended
        }
        assertTrue(ended("+takwin-anqa-bird"))
        assertFalse(ended(""))
    }

    @Test fun `Gusts of Wind - the Wind Amulet adds 3 inches of Movement once a game (p10)`() {
        val g = bench(at(0, "azeb-skirmisher+wind-amulet", 5), at(1, "yeoman", 38, 0))
        fun reach() = g.legalActions().filterIsInstance<Action.Move>().maxOf { it.to.x }
        val before = reach()
        g.apply(g.casts("wind-amulet").single(), SeededRng(1))
        assertEquals(before + 3, reach())
        assertTrue(g.casts("wind-amulet").isEmpty())
    }

    @Test fun `Elemental Change - a Success swaps the Alchemist's element, a Failure ends the Activation (p12)`() {
        fun cast(die: Int): Pair<String?, Boolean> {
            val g = bench(at(0, "jabirean-alchemist+mastery-of-elements+elemental-change", 5), at(1, "yeoman", 30))
            assertEquals("FIRE", g.models[0].element)
            g.apply(g.casts("elemental-change").single { it.cmd == "GAS" }, ScriptedRng(List(8) { die }))
            return g.models[0].element to g.act.ended
        }
        assertEquals("GAS" to false, cast(6))
        assertEquals("FIRE" to true, cast(1))
    }

    @Test fun `Temporal Assassin - a charge may also pick a second enemy to strike through time (p13)`() {
        fun seconds(key: String) = bench(at(0, key, 5), at(1, "yeoman", 9), at(1, "yeoman", 12, 7))
            .legalActions().filterIsInstance<Action.Charge>().filter { it.second >= 0 }.map { it.targetId to it.second }.toSet()
        assertTrue((1 to 2) in seconds("sultanate-assassin"))
        assertTrue(seconds("janissary").isEmpty())
    }

    @Test fun `Agile and Artificial Life - the Lion of Jabir adds a die to Dashes and Climbs and takes one off Injury Rolls (p15)`() {
        val g = bench(at(0, "lion-of-jabir", 5), at(1, "janissary", 30))
        assertEquals(1 to 0, g.agile(g.models[0]) to g.agile(g.models[1]))
        assertEquals(-1, odds("yeoman", "sword-axe", "lion-of-jabir").injDice)
        assertEquals(0, odds("yeoman", "sword-axe", "janissary").injDice)
    }

    @Test fun `Artificial Life - -1 INJURY DICE against the Brazen Bull (p16) and the Takwin Homunculus (p24)`() {
        for (id in listOf("brazen-bull", "takwin-homunculus")) assertEquals(-1, odds("yeoman", "sword-axe", id).injDice, id)
    }

    @Test fun `Kavass and Light Skirmishers - an Azeb may buy SKIRMISHER, a Kavass fights better and may not (p14, p22)`() {
        for (id in listOf("azeb-skirmisher", "azeb-flamer")) {
            assertTrue("SKIRMISHER" in data.model("$id+light-skirmishers").keywords, id)
            assertEquals(data.totalCost(data.model(id)) + 5, data.totalCost(data.model("$id+light-skirmishers")), id)
        }
        for (id in listOf("azeb-kavass-flamer", "azeb-kavass-skirmisher")) assertEquals(0, data.model(id).melee, id)
        assertEquals(-1, data.model("azeb-flamer").melee)
    }

    @Test fun `Fountain of Life - an Elixir of Al-Khidr gives the model TOUGH (p26)`() {
        assertTrue("TOUGH" in data.model("azeb-skirmisher+elixir-of-al-khidr").keywords)
        assertFalse("TOUGH" in data.model("azeb-skirmisher").keywords)
    }
}
