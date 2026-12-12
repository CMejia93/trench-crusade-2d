package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.sim.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Trench Pilgrims Compendium V1.1, Warband Variant Cavalcade of the Tenth Plague (p.14): Blood of the Lamb, Day of His Wrath, Heaven Awaits,
 * Only the Righteous, Stolen Communicants, The Unclean, and its Battlekit (Hyssop Weave, Sacrificial Lamb). A legal warband at the printed prices and
 * one illegal warband per restriction. Audit: docs/trench-pilgrims-audit-v1.1.md, section "Cavalcade of the Tenth Plague".
 */
class CavalcadeV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun errs(vararg m: Pair<String, Int>, variant: String? = "cavalcade", budget: Int = 2000, glory: Int = 20) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private val prophet = key("war-prophet", "sword-axe", "pistol")
    private fun with(vararg m: Pair<String, Int>, variant: String? = "cavalcade") = errs(prophet to 1, *m, variant = variant)
    private fun ok(vararg m: Pair<String, Int>) = assertEquals(emptyList(), with(*m))
    private fun bad(text: String, vararg m: Pair<String, Int>, variant: String? = "cavalcade") {
        val e = with(*m, variant = variant); assertTrue(e.any { text in it }, "expected '$text' in $e")
    }
    private fun allowed(key: String, vararg others: Pair<String, Int>) =
        Rosters.options(data, Roster("t", mapOf(prophet to 1, *others, key to 1), 2000, "cavalcade", 20), key).filter { it.allowed }.map { it.id }

    @Test fun `the variant is a Trench Pilgrims variant with its core rules (p14)`() {
        val v = Variants.byId("cavalcade")!!
        assertEquals("Trench Pilgrims", v.faction)
        assertEquals(listOf("cavalcade"), Variants.forFaction("Trench Pilgrims").map { it.id })
        val names = WarbandRules.variant("cavalcade")!!.rules.map { it.name }
        assertTrue(listOf("Blood of the Lamb", "Day of His Wrath", "Favour of the Lord", "Heaven Awaits", "Only the Righteous", "Stolen Communicants", "The Unclean").all { it in names }, "$names")
        assertTrue(Rosters.validate(data, Roster("t", mapOf(key("lieutenant") to 1), 2000, "cavalcade")).any { "Trench Pilgrims variant" in it.text })
    }

    @Test fun `Stolen Communicants - a Communicant costs 5 Glory and no ducats (p14)`() {
        val c = key("communicant")
        val r = Roster("t", mapOf(prophet to 1, c to 1), 2000, "cavalcade", 20)
        val plain = Roster("t", mapOf(prophet to 1, c to 1), 2000, null, 20)
        assertEquals(Rosters.cost(data, plain) - 100, Rosters.cost(data, r))
        assertEquals(Rosters.gloryCost(data, plain) + 5, Rosters.gloryCost(data, r))
        // Battlekit it buys is still paid in ducats
        val armed = key("communicant", "great-hammer-maul")
        assertEquals(data.itemCost("Trench Pilgrims", "great-hammer-maul"), Rosters.cost(data, Roster("t", mapOf(prophet to 1, armed to 1), 2000, "cavalcade", 20)) - Rosters.cost(data, Roster("t", mapOf(prophet to 1), 2000, "cavalcade", 20)))
        assertTrue(errs(prophet to 1, c to 1, glory = 4).any { "Glory" in it })
    }

    @Test fun `The Unclean - 0-2 Ecclesiastic Prisoners (p14)`() {
        ok(key("ecclesiastic-prisoner") to 2)
        bad("at most 2", key("ecclesiastic-prisoner") to 3)
        assertEquals(emptyList(), with(key("ecclesiastic-prisoner") to 3, variant = null))
    }

    @Test fun `Heaven Awaits - no Martyr Penitents, and Resurrection is replaced (p14)`() {
        bad("not allowed", key("trench-pilgrim", "martyr-penitent") to 1)
        assertFalse("martyr-penitent" in allowed(key("trench-pilgrim")))
        assertTrue("zealot-strength" in allowed(key("trench-pilgrim")))
        val tp = data.model(Variants.granted(Variants.byId("cavalcade"), key("trench-pilgrim")))
        assertTrue("heaven-awaits" in tp.abilities); assertFalse("resurrection" in tp.abilities)
    }

    @Test fun `Day of His Wrath replaces Laying on of Hands (p14)`() {
        val wp = data.model(Variants.granted(Variants.byId("cavalcade"), prophet))
        assertTrue("day-of-his-wrath" in wp.abilities); assertFalse("laying-on-of-hands" in wp.abilities)
        assertTrue("laying-on-of-hands" in data.model(prophet).abilities)
        assertFalse("day-of-his-wrath" in allowed(key("war-prophet")))
    }

    @Test fun `Blood of the Lamb - up to 1 Stigmatic Nun can be STRONG for 5 (p14)`() {
        val nun = data.model(key("stigmatic-nun", "blood-of-the-lamb-nun"))
        assertEquals(65, data.totalCost(nun)); assertTrue("STRONG" in nun.keywords); assertEquals(25, nun.baseMm)
        ok(key("stigmatic-nun", "blood-of-the-lamb-nun") to 1, key("stigmatic-nun") to 3)
        bad("limit 1", key("stigmatic-nun", "blood-of-the-lamb-nun") to 2)
        bad("cannot take", key("trench-pilgrim", "blood-of-the-lamb-nun") to 1)
        bad("belongs to the Cavalcade", key("stigmatic-nun", "blood-of-the-lamb-nun") to 1, variant = null)
        assertTrue("blood-of-the-lamb-nun" in allowed(key("stigmatic-nun")))
    }

    @Test fun `Hyssop Weave - 10 ducats, ELITE and Stigmatic Nuns only, Limit 3 (p14)`() {
        assertEquals(10, data.rules.getValue("hyssop-weave").cost)
        ok(key("castigator", "hyssop-weave") to 1, key("stigmatic-nun", "hyssop-weave") to 2)
        ok(key("communicant", "hyssop-weave") to 1)
        bad("limit 3", key("stigmatic-nun", "hyssop-weave") to 4)
        bad("cannot take", key("trench-pilgrim", "hyssop-weave") to 1)
        bad("cannot", key("anchorite-shrine", "hyssop-weave") to 1)
        bad("belongs to the Cavalcade", key("stigmatic-nun", "hyssop-weave") to 1, variant = null)
        assertTrue("hyssop-weave" in allowed(key("stigmatic-nun")) && "hyssop-weave" !in allowed(key("trench-pilgrim")))
    }

    @Test fun `Only the Righteous - any PILGRIM model can have a Sacrificial Lamb for 5, the Anchorite Shrine included, Prisoners excepted (p14)`() {
        val shrine = key("anchorite-shrine", "sacrificial-lamb")
        assertEquals(145, data.totalCost(data.model(shrine)))
        ok(shrine to 1, key("trench-pilgrim", "sacrificial-lamb") to 5, key("communicant", "sacrificial-lamb") to 1)
        assertTrue("sacrificial-lamb" in allowed(key("anchorite-shrine")))
        assertEquals(listOf("sacrificial-lamb"), allowed(key("anchorite-shrine")).filter { id -> id !in data.model(key("anchorite-shrine")).let { it.weapons + it.gear + it.abilities } })
        bad("Ecclesiastic Prisoner", key("ecclesiastic-prisoner", "sacrificial-lamb") to 1)
        assertFalse("sacrificial-lamb" in allowed(key("ecclesiastic-prisoner")))
        // outside the variant the Shrine still has no other Battlekit (p.13)
        bad("cannot have any other Battlekit", shrine to 1, variant = null)
        // Mercenaries do not have the PILGRIM Keyword and cannot have any other Battlekit (Mercenaries p.5)
        assertFalse("sacrificial-lamb" in allowed("witchburner-pilgrims"))
    }

    @Test fun `a full legal Cavalcade warband at the printed prices`() {
        val full = arrayOf(
            key("war-prophet", "great-flail-scourge", "pistol", "hyssop-weave", "sacrificial-lamb") to 1,
            key("communicant", "great-hammer-maul", "sacrificial-lamb") to 1,
            key("castigator", "flail-scourge", "sword-axe", "hyssop-weave") to 1,
            key("stigmatic-nun", "sword-axe", "automatic-pistol", "blood-of-the-lamb-nun", "hyssop-weave") to 1,
            key("stigmatic-nun", "sword-axe", "warcross") to 2,
            key("trench-pilgrim", "punt-gun", "zealot-strength", "sacrificial-lamb") to 1,
            key("trench-pilgrim", "bolt-action-rifle", "bayonet") to 2,
            key("ecclesiastic-prisoner", "martyrdom-device") to 2,
            key("anchorite-shrine", "sacrificial-lamb") to 1,
        )
        val r = Roster("t", mapOf(*full), 1000, "cavalcade", 10)
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
        assertTrue(Rosters.validate(data, r).any { it.severity != Severity.ERROR && "not simulated" in it.text })
        // printed prices: War Prophet 90, Communicant 5 Glory and no ducats, Hyssop Weave 10, Sacrificial Lamb 5, STRONG Nun +5
        val plain = Rosters.cost(data, Roster("t", mapOf(*full), 1000, null, 10))
        assertEquals(plain - 100, Rosters.cost(data, r))
        // and it plays: a game against itself runs to the end without breaking the game state
        val v = Variants.byId("cavalcade")
        val ids = r.models.flatMap { (k, n) -> List(n) { Variants.granted(v, k) } }
        val w = Warband("cavalcade", ids)
        val rng = SeededRng(14)
        val g = Simulator.newGame(data, OddsCache(data), w, w, true, rng, scenario = Scenario.IX, log = ArrayList())
        Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
    }
}
