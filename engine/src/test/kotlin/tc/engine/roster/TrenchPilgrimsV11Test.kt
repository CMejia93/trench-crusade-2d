package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.sim.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Trench Pilgrims Compendium V1.1, base faction (pp.5-13): entries, Armoury Tables at the Trench Pilgrims' prices, the entries' Battlekit sentences,
 * the PILGRIM Mercenaries, and the two rules that wait for this armoury (House of Wisdom Weapon Collections, Sultanate p.23; Envious Eyes, Court p.29).
 * The book has no sample warbands: a full legal warband and one illegal warband per Limit. Audit: docs/trench-pilgrims-audit-v1.1.md.
 */
class TrenchPilgrimsV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun errs(vararg m: Pair<String, Int>, variant: String? = null, budget: Int = 2000, glory: Int = 20) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private val prophet = key("war-prophet", "sword-axe", "pistol")
    /** Errors of a legal minimal warband plus `m`. */
    private fun with(vararg m: Pair<String, Int>) = errs(prophet to 1, *m)
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), with(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>) { val e = with(*m); assertTrue(e.any { text in it }, "expected '$text' in $e") }

    // ---------------------------------------------------------------- entries (pp.8-13)

    @Test fun `entries have their printed prices, profiles and Keywords (pp8-13)`() {
        fun d(id: String) = data.models.getValue(id)
        assertEquals(listOf(90, 100, 50, 30, 60, 20, 140), listOf("war-prophet", "communicant", "castigator", "trench-pilgrim", "stigmatic-nun", "ecclesiastic-prisoner", "anchorite-shrine").map { data.totalCost(d(it)) })
        assertEquals(listOf(1, 1, 1, null, 4, null, 1), listOf("war-prophet", "communicant", "castigator", "trench-pilgrim", "stigmatic-nun", "ecclesiastic-prisoner", "anchorite-shrine").map { d(it).max })
        assertTrue(data.models.values.filter { it.faction == "Trench Pilgrims" && "MERCENARY" !in it.keywords }.all { "PILGRIM" in it.keywords })
        assertEquals(listOf("PILGRIM", "ELITE", "LEADER"), d("war-prophet").keywords)
        with(d("communicant")) { assertEquals(-3, ranged); assertEquals(40, baseMm); assertTrue(keywords.containsAll(listOf("REGENERATE 1", "STRONG", "TOUGH", "LIMITED POTENTIAL"))) }
        with(d("stigmatic-nun")) { assertEquals(8, move); assertTrue("REGENERATE 1" in keywords); assertTrue("agile" in abilities) }
        with(d("ecclesiastic-prisoner")) { assertEquals(null, ranged); assertEquals(-1, melee); assertTrue("UNPROMOTABLE" in keywords) }
        with(d("anchorite-shrine")) {
            assertEquals(null, ranged); assertEquals(3, armour); assertEquals(60, baseMm)
            assertTrue(keywords.containsAll(listOf("FEAR", "NEGATE SHRAPNEL", "STRONG", "TOUGH", "UNPROMOTABLE")))
        }
    }

    @Test fun `kit a model always has is never charged and stays on it (Communicant Cross p9, Anchorite weapons p13)`() {
        val c = data.model(Rosters.bareKey(data, "communicant"))
        assertTrue("communicant-cross" in c.gear); assertEquals(100, data.totalCost(c))
        assertTrue(listOf("FEAR", "GAS", "SHRAPNEL").all { "NEGATE $it" in data.rules.getValue("communicant-cross").tags })
        val a = data.model(Rosters.bareKey(data, "anchorite-shrine"))
        assertEquals(listOf("bonebreaker-mace", "catherine-wheel"), a.weapons); assertEquals(140, data.totalCost(a))
        assertTrue(Rosters.options(data, Roster("t", mapOf(prophet to 1, a.key to 1), 2000), a.key).none { !it.has && it.allowed }, "an Anchorite Shrine cannot have any other Battlekit")
    }

    @Test fun `Zealot Strength and the Martyr Penitent are abilities bought from the entry (pp10-11)`() {
        val cast = data.model(key("castigator", "zealot-strength-castigator"))
        assertEquals(55, data.totalCost(cast)); assertTrue("STRONG" in cast.keywords)
        val zp = data.model(key("trench-pilgrim", "zealot-strength"))
        assertEquals(35, data.totalCost(zp)); assertTrue("STRONG" in zp.keywords); assertEquals(32, zp.baseMm)
        val mp = data.model(key("trench-pilgrim", "martyr-penitent"))
        assertEquals(45, data.totalCost(mp)); assertEquals(1, mp.melee)
        assertTrue(data.rules.getValue("martyr-penitent").effects.any { it.stat == tc.engine.data.Stat.INJ_DICE && it.amount == -1 })
        // up to 1 Trench Pilgrim or Martyr Penitent
        ok(key("trench-pilgrim", "zealot-strength", "martyr-penitent") to 1, key("trench-pilgrim") to 3)
        bad("limit 1", key("trench-pilgrim", "zealot-strength") to 1, key("trench-pilgrim", "martyr-penitent", "zealot-strength") to 1)
        bad("cannot take", key("stigmatic-nun", "zealot-strength") to 1)
        bad("cannot take", key("war-prophet", "zealot-strength-castigator") to 1)
        // printed abilities are not offered as kit
        val o = Rosters.options(data, Roster("t", mapOf(prophet to 1), 2000), prophet).map { it.id }
        assertTrue(listOf("laying-on-of-hands", "loudspeakers", "memento-mori").none { it in o })
    }

    @Test fun `Ecclesiastic Prisoners - up to 4 Martyrdom Devices, a Minenhelm needs one, no other Battlekit (p12)`() {
        val dev = key("ecclesiastic-prisoner", "martyrdom-device")
        assertEquals(45, data.totalCost(data.model(dev)))
        assertEquals(55, data.totalCost(data.model(key("ecclesiastic-prisoner", "martyrdom-device", "minenhelm"))))
        ok(dev to 4, key("ecclesiastic-prisoner") to 2)
        bad("limit 4", dev to 5)
        bad("needs Martyrdom Device", key("ecclesiastic-prisoner", "minenhelm") to 1)
        bad("can only have a Martyrdom Device", key("ecclesiastic-prisoner", "trench-club") to 1)
        bad("cannot take", key("trench-pilgrim", "martyrdom-device") to 1)
        // Feeble Flailing is its Melee Attack at -1 DICE; the Minenhelm takes the -1 away (Minenhelm Slam)
        val p = data.model(key("ecclesiastic-prisoner"))
        assertTrue(data.weaponsOf(p).any { it.id == "feeble-flailing-attack" })
        assertTrue(data.rules.getValue("minenhelm").effects.single().amount == 1)
    }

    @Test fun `Stigmatic Nuns - only Pistols, Automatic Pistols and Warcrosses (p11)`() {
        ok(key("stigmatic-nun", "automatic-pistol", "sword-axe", "warcross") to 1, key("stigmatic-nun", "pistol", "great-sword-axe") to 1)
        bad("Ranged Weapons a Stigmatic Nun", key("stigmatic-nun", "shotgun") to 1)
        bad("Grenades a Stigmatic Nun", key("stigmatic-nun", "molotov-cocktail") to 1)
        bad("at most 4", key("stigmatic-nun") to 5)
    }

    // ---------------------------------------------------------------- Armoury Tables (pp.6-7)

    @Test fun `Trench Pilgrims prices differ from New Antioch's for four items (p6)`() {
        for (w in listOf("machine-gun", "sniper-rifle", "submachine-gun")) {
            assertEquals(0, data.itemCost("Trench Pilgrims", w)); assertEquals(2, data.itemGlory("Trench Pilgrims", w))
            assertTrue(data.itemCost("New Antioch", w) > 0); assertEquals(0, data.itemGlory("New Antioch", w))
        }
        assertEquals(20, data.itemCost("Trench Pilgrims", "martyrdom-pills")); assertEquals(0, data.itemGlory("Trench Pilgrims", "martyrdom-pills"))
        assertEquals(1, data.itemGlory("New Antioch", "martyrdom-pills"))
        val mg = data.model(key("war-prophet", "machine-gun"))
        assertEquals(90, data.totalCost(mg)); assertEquals(2, data.gloryCost(mg))
        assertEquals(50, data.totalCost(data.model(key("trench-pilgrim", "martyrdom-pills"))))
        // New Antioch is unchanged
        assertEquals(110, data.totalCost(data.model(key("lieutenant", "machine-gun"))))
    }

    @Test fun `Battlekit unique to Trench Pilgrims (p7)`() {
        assertEquals(15, data.weapons.getValue("great-flail-scourge").cost); assertEquals(20, data.weapons.getValue("punt-gun").cost)
        assertEquals(5, data.weapons.getValue("warcross").cost); assertEquals(7, data.rules.getValue("iron-capirote").cost)
        assertTrue("HEADGEAR" in data.rules.getValue("iron-capirote").tags)
        ok(key("trench-pilgrim", "great-flail-scourge", "iron-capirote") to 1, key("trench-pilgrim", "punt-gun", "warcross") to 2)
        bad("limit 1", key("trench-pilgrim", "great-flail-scourge") to 2)
        bad("limit 2", key("trench-pilgrim", "punt-gun") to 3)
        // the Communicant Cross is Headgear: no Iron Capirote on top
        bad("Headgear", key("communicant", "iron-capirote") to 1)
    }

    @Test fun `Armoury Limits (p6) - one illegal warband per Limit`() {
        bad("limit 2", key("trench-pilgrim", "automatic-pistol") to 3)
        bad("limit 2", key("trench-pilgrim", "flamethrower") to 3)
        bad("limit 3", key("castigator", "anti-tank-hammer") to 1, key("communicant", "anti-tank-hammer") to 1, key("war-prophet", "anti-tank-hammer") to 2)
        bad("limit 1", key("trench-pilgrim", "misericordia") to 2)
        bad("limit 1", key("trench-pilgrim", "incendiary-ammunition", "musket") to 2)
        bad("limit 3", key("trench-pilgrim", "martyrdom-pills") to 4)
        bad("limit 1", key("trench-pilgrim", "mountaineer-kit") to 2)
        bad("limit 1", key("trench-pilgrim", "musical-instrument") to 2)
        bad("limit 1", key("trench-pilgrim", "troop-flag") to 2)
        // no Limit for the Trench Pilgrims on these (New Antioch limits them)
        ok(key("trench-pilgrim", "machine-gun") to 3, key("trench-pilgrim", "submachine-gun") to 3, key("trench-pilgrim", "incendiary-grenade") to 3)
    }

    @Test fun `ELITE only and open items follow the Trench Pilgrims table, not New Antioch's (p6)`() {
        bad("cannot take", key("trench-pilgrim", "anti-tank-hammer") to 1)
        bad("cannot take", key("trench-pilgrim", "holy-icon-shield") to 1)
        bad("cannot take", key("trench-pilgrim", "reinforced-armour") to 1)
        bad("cannot take", key("trench-pilgrim", "holy-relic") to 1)
        ok(key("castigator", "anti-tank-hammer", "reinforced-armour", "holy-relic") to 1, key("communicant", "sword-axe", "holy-icon-shield") to 1)
        // New Antioch's ELITE only Automatic Pistol and Martyrdom Pills, and its Combat Medic's Misericordia, are open to any Trench Pilgrim
        ok(key("trench-pilgrim", "automatic-pistol") to 1, key("stigmatic-nun", "misericordia", "martyrdom-pills") to 1)
        bad("32mm", key("communicant", "martyrdom-pills") to 1)
        bad("no effect on a Martyr Penitent", key("trench-pilgrim", "martyr-penitent", "martyrdom-pills") to 1)
    }

    @Test fun `kit from other armouries is refused`() {
        for (id in listOf("frag-grenade", "grenade-launcher", "jezzail", "hellblade", "combat-helmet", "automatic-rifle"))
            bad("not in the Trench Pilgrims Armoury", key("trench-pilgrim", id) to 1)
        // the Flail/Scourge is Trench Pilgrims Battlekit as well as a Sloth item
        ok(key("trench-pilgrim", "flail-scourge") to 1)
        assertTrue(errs(key("praetor", "flail-scourge") to 1).any { "Sloth" in it || "variant" in it })
    }

    @Test fun `a full legal warband, and the War Prophet is required (p8)`() {
        val full = arrayOf(
            key("war-prophet", "great-flail-scourge", "pistol", "iron-capirote", "standard-armour") to 1,
            key("communicant", "great-hammer-maul", "trench-shield") to 1,
            key("castigator", "zealot-strength-castigator", "flail-scourge", "sword-axe", "blessed-icon") to 1,
            key("stigmatic-nun", "sword-axe", "automatic-pistol", "warcross") to 2,
            key("trench-pilgrim", "punt-gun", "zealot-strength") to 1,
            key("trench-pilgrim", "bolt-action-rifle", "bayonet", "iron-capirote") to 3,
            key("ecclesiastic-prisoner", "martyrdom-device", "minenhelm") to 2,
            key("anchorite-shrine") to 1,
        )
        val r = Roster("t", mapOf(*full), 1000, null, 0)
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
        assertTrue(errs(key("trench-pilgrim") to 1).any { "1 War Prophet" in it })
        assertTrue(errs(prophet to 2).any { "War Prophet: at most 1" in it || "1 War Prophet" in it })
        bad("at most 1", key("communicant") to 2)
        bad("at most 1", key("castigator") to 2)
        bad("at most 1", key("anchorite-shrine") to 2)
        // and it plays: a game against itself runs to the end without breaking the game state
        val ids = r.models.flatMap { (k, n) -> List(n) { k } }
        val w = Warband("pilgrims", ids)
        val rng = SeededRng(11)
        val g = Simulator.newGame(data, OddsCache(data), w, w, true, rng, scenario = Scenario.IX, log = ArrayList())
        Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
    }

    @Test fun `the Builder lists only what validate accepts, at the Trench Pilgrims price`() {
        val r = Roster("t", mapOf(prophet to 1, key("ecclesiastic-prisoner") to 1), 2000)
        val pr = Rosters.options(data, r, key("ecclesiastic-prisoner")).filter { it.allowed && !it.has }.map { it.id }
        assertEquals(listOf("martyrdom-device"), pr)
        val nun = Rosters.options(data, Roster("t", mapOf(prophet to 1, key("stigmatic-nun") to 1), 2000), key("stigmatic-nun")).filter { it.allowed }.map { it.id }
        assertTrue("pistol" in nun && "warcross" in nun && "shotgun" !in nun && "molotov-cocktail" !in nun)
        val bare = key("war-prophet")
        val wp = Rosters.options(data, Roster("t", mapOf(bare to 1), 2000), bare).filter { it.allowed }.map { it.id }
        assertTrue(listOf("machine-gun", "punt-gun", "anti-tank-hammer", "holy-icon-shield", "iron-capirote", "martyrdom-pills").all { it in wp }, "$wp")
        assertTrue(listOf("martyrdom-device", "zealot-strength", "martyr-penitent", "frag-grenade").none { it in wp })
    }

    // ---------------------------------------------------------------- Mercenaries (Mercenaries pp.8, 10, 11) and the Faction Keyword

    @Test fun `PILGRIM warbands hire the Communicant Anti-Tank Hunter, Observer and Scripture Guardian`() {
        assertEquals("PILGRIM", WarbandRules.faction("Trench Pilgrims")!!.keyword)
        assertEquals("Faithful", WarbandRules.faction("Trench Pilgrims")!!.alignment)
        assertEquals(listOf(5, 5, 7), listOf("communicant-anti-tank-hunter-pilgrims", "observer-pilgrims", "scripture-guardian-pilgrims").map { data.models.getValue(it).glory })
        ok("communicant-anti-tank-hunter-pilgrims" to 1, "observer-pilgrims" to 1)
        ok(key("scripture-guardian-pilgrims", "~sword-axe", "~trench-club", "great-flail-scourge") to 1)
        ok("scripture-guardian-pilgrims" to 1, "observer-pilgrims" to 1, "communicant-anti-tank-hunter-pilgrims" to 1)
        assertTrue(errs(prophet to 1, "scripture-guardian-pilgrims" to 1, "observer-pilgrims" to 1, "communicant-anti-tank-hunter-pilgrims" to 1, glory = 10).any { "Glory" in it })
        bad("mix factions", "observer" to 1)
    }

    // ---------------------------------------------------------------- the rules that waited for this armoury

    @Test fun `House of Wisdom Weapon Collections - 1 New Antioch and 1 Trench Pilgrims piece (Sultanate p23)`() {
        val base = arrayOf(key("jabirean-alchemist") to 1, key("jabirean-alchemist", "automatic-rifle") to 1)
        fun w(vararg m: Pair<String, Int>) = errs(*base, *m, variant = "wisdom")
        assertEquals(emptyList(), w())
        assertEquals(emptyList(), w(key("janissary-faris", "punt-gun") to 1))
        assertTrue(w(key("janissary-faris", "grenade-launcher") to 1).any { "Weapon Collections" in it })        // a second New Antioch piece
        assertTrue(w(key("janissary-faris", "punt-gun") to 1, key("lion-of-jabir") to 1, key("janissary-faris", "warcross") to 1).any { "Weapon Collections" in it })
        // the stipulations of the armoury it comes from: the Anti-Tank Hammer is ELITE only
        assertTrue(errs(key("jabirean-alchemist") to 1, key("azeb-kavass-skirmisher", "anti-tank-hammer", "~jezzail", "~trench-club") to 1, variant = "wisdom").any { "cannot take" in it })
        // only the House of Wisdom has it
        assertTrue(errs(key("yuzbasi") to 1, key("janissary", "punt-gun", "~siege-jezzail") to 1).any { "not in the Sultanate Armoury" in it })
        assertFalse(Variants.byId("wisdom")!!.notSimulated.any { "Weapon Collections" in it })
    }

    @Test fun `Envious Eyes can borrow Trench Pilgrims Battlekit that costs ducats (Court p29)`() {
        fun e(vararg kit: String) = errs(key("hell-knight", *kit) to 2, "pit-locust" to 1, variant = "envy")
        assertEquals(emptyList(), e("punt-gun"))
        assertEquals(emptyList(), e("iron-capirote"))
        assertTrue(e("holy-icon-shield").isNotEmpty(), "a Glory item has no ducat cost")
        assertTrue(e("field-shrine").isNotEmpty())
    }
}
