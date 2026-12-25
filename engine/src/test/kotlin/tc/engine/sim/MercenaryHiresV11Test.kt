package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.rules.Resolver
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Mercenaries Compendium v1.1: the last four entries (Sister of Saint Cosmas p.5, Witchburner p.6, Mendelist Ammo Monk p.7, Mamluk Faris p.12) and the hiring rules of p.5. */
class MercenaryHiresV11Test {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun errs(vararg m: Pair<String, Int>, variant: String? = null, glory: Int = 30) =
        Rosters.validate(data, Roster("t", mapOf(*m), 1500, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun warns(vararg m: Pair<String, Int>) =
        Rosters.validate(data, Roster("t", mapOf(*m), 1500, null, 30)).filter { it.severity == Severity.WARNING }.map { it.text }
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    /** Printed price in Glory, hiring faction and Armour of each new entry. */
    private val entries = listOf(
        Triple("sister-of-saint-cosmas-pilgrims", "Trench Pilgrims", 2 to 1),
        Triple("witchburner-antioch", "New Antioch", 6 to 2), Triple("witchburner-pilgrims", "Trench Pilgrims", 6 to 2),
        Triple("ammo-monk-antioch", "New Antioch", 2 to 0), Triple("ammo-monk-pilgrims", "Trench Pilgrims", 2 to 0),
        Triple("mamluk-faris-antioch", "New Antioch", 4 to 2), Triple("mamluk-faris-antioch-polearm", "New Antioch", 4 to 3), Triple("mamluk-faris-antioch-pistol", "New Antioch", 4 to 2),
        Triple("mamluk-faris-sultanate", "Sultanate", 4 to 2), Triple("mamluk-faris-sultanate-polearm", "Sultanate", 4 to 3), Triple("mamluk-faris-sultanate-pistol", "Sultanate", 4 to 2),
    )

    @Test fun `each new Mercenary costs its printed Glory only, is 0-1 and keeps its whole kit INNATE (pp5-7, p12)`() {
        for ((id, faction, v) in entries) {
            val (glory, armour) = v
            val d = data.models.getValue(id)
            assertEquals(faction, d.faction, id)
            assertEquals(glory, data.gloryCost(d), "$id: $glory Glory")
            assertEquals(0, data.totalCost(d), "$id: no ducats, its kit is in the Glory price (p.5)")
            assertEquals(1, d.max, id)
            assertTrue("MERCENARY" in d.keywords, id)
            assertTrue(Rosters.fullyFixed(d), "$id: every piece of its Battlekit is INNATE (p.5)")
            assertEquals(data.model(id), data.model(Rosters.bareKey(data, id)), "$id is added with its kit")
            assertEquals(armour, Resolver.armourOf(data, id), "$id Armour -$armour")
        }
    }

    @Test fun `the profiles, kit and Keywords are the printed ones`() {
        val sister = data.model("sister-of-saint-cosmas-pilgrims")   // p.5
        assertEquals(listOf(6, 0, 0, 25), listOf(sister.move, sister.ranged, sister.melee, sister.baseMm))
        assertEquals(setOf("standard-armour", "gas-mask", "medi-kit"), sister.gear.toSet()); assertEquals(listOf("misericordia"), sister.weapons)
        assertTrue(sister.abilities.containsAll(listOf("expert-medic", "finish-the-fallen", "negate-fear")) && "NEGATE FEAR" in sister.keywords)
        val wb = data.model("witchburner-antioch")   // p.6
        assertEquals(listOf(6, 0, 2, 32), listOf(wb.move, wb.ranged, wb.melee, wb.baseMm))
        assertEquals(setOf("reinforced-armour", "combat-helmet"), wb.gear.toSet()); assertEquals(listOf("gavel-of-justice"), wb.weapons)
        assertTrue(wb.keywords.containsAll(listOf("MERCENARY", "ELITE", "FEAR", "NEGATE DIFFICULT TERRAIN", "NEGATE FIRE", "TOUGH")))
        val gavel = data.weapon("gavel-of-justice")
        assertEquals(1, gavel.hands); assertTrue(gavel.tags.containsAll(listOf("CRITICAL", "FIRE", "INNATE")))
        val monk = data.model("ammo-monk-pilgrims")   // p.7
        assertEquals(listOf(6, -1, -1, 25), listOf(monk.move, monk.ranged, monk.melee, monk.baseMm))
        assertEquals(listOf("gas-mask"), monk.gear); assertEquals(emptyList(), monk.weapons)
        // p.12: the Mamluk Faris shares the Sipahi's loadouts and Martial Prowess weapons, with the Mercenary Keyword
        for (suf in listOf("antioch", "sultanate")) for ((lo, sip) in listOf("" to "sipahi-automaton", "-polearm" to "sipahi-automaton-polearm", "-pistol" to "sipahi-automaton-pistol")) {
            val m = data.model("mamluk-faris-$suf$lo"); val s = data.model(sip)
            assertEquals(s.weapons, m.weapons); assertEquals(s.gear, m.gear)
            assertEquals(listOf(6, 1, 1, 32), listOf(m.move, m.ranged, m.melee, m.baseMm))
            assertEquals(listOf("MERCENARY", "IGNORE OFF-HAND"), m.keywords)
        }
        assertTrue("HEAVY" !in data.weapon("mamluk-great-sword").tags && "ASSAULT" in data.weapon("mamluk-jezzail").tags)
    }

    @Test fun `each hiring faction can recruit them, with their Glory prices (pp5-7, p12)`() {
        assertEquals(emptyList(), errs("lieutenant" to 1, "witchburner-antioch" to 1, "ammo-monk-antioch" to 1, "mamluk-faris-antioch-polearm" to 1, glory = 12))
        assertEquals(12, Rosters.gloryCost(data, mapOf("witchburner-antioch" to 1, "ammo-monk-antioch" to 1, "mamluk-faris-antioch-polearm" to 1)))
        assertTrue(errs("lieutenant" to 1, "witchburner-antioch" to 1, "ammo-monk-antioch" to 1, "mamluk-faris-antioch-polearm" to 1, glory = 11).any { "Glory" in it })
        assertEquals(emptyList(), errs("yuzbasi" to 1, "mamluk-faris-sultanate-pistol" to 1, glory = 4))
        assertEquals(emptyList(), errs("war-prophet" to 1, "witchburner-pilgrims" to 1, "ammo-monk-pilgrims" to 1, "sister-of-saint-cosmas-pilgrims" to 1, glory = 10))
        assertEquals(10, Rosters.gloryCost(data, mapOf("witchburner-pilgrims" to 1, "ammo-monk-pilgrims" to 1, "sister-of-saint-cosmas-pilgrims" to 1)))
    }

    @Test fun `a faction the entry does not name cannot hire it`() {
        // the Sister is PILGRIM only (p.5); the Witchburner and Ammo Monk NEW ANTIOCH and PILGRIM; the Mamluk NEW ANTIOCH and SULTANATE
        assertTrue(errs("lieutenant" to 1, "sister-of-saint-cosmas-pilgrims" to 1).any { "mix factions" in it })
        assertTrue(errs("yuzbasi" to 1, "witchburner-antioch" to 1).any { "mix factions" in it })
        assertTrue(errs("praetor" to 1, "ammo-monk-pilgrims" to 1).any { "mix factions" in it })
        assertTrue(errs("war-prophet" to 1, "mamluk-faris-sultanate" to 1).any { "mix factions" in it })
        for (f in listOf("Court", "Sultanate")) assertTrue(data.models.values.none { it.faction == f && (it.id.startsWith("witchburner") || it.id.startsWith("ammo-monk") || it.id.startsWith("sister-of-saint-cosmas")) }, f)
        assertTrue(data.models.values.none { it.id.startsWith("mamluk-faris") && it.faction !in setOf("New Antioch", "Sultanate") })
    }

    @Test fun `the Mamluk Faris is 0-1 whatever its loadout (p12)`() {
        assertTrue(errs("lieutenant" to 1, "mamluk-faris-antioch" to 1, "mamluk-faris-antioch-pistol" to 1).any { "Mamluk Faris: at most 1" in it })
        assertTrue(errs("yuzbasi" to 1, "mamluk-faris-sultanate" to 2).any { "at most 1" in it })
        // the Sipahi is a Sultanate entry of its own (Sultanate p.19): Defenders of the Iron Wall may still hire a Mamluk Faris
        val iw = errs("silahdar" to 1, "sipahi-automaton" to 1, "mamluk-faris-sultanate-polearm" to 1, variant = "ironwall")
        assertTrue(iw.none { "Mamluk" in it || "Sipahi" in it }, iw.toString())
    }

    @Test fun `every variant of a hiring faction can hire them (p5)`() {
        val leader = mapOf("New Antioch" to "lieutenant", "Sultanate" to "yuzbasi", "Trench Pilgrims" to "war-prophet", "Procession" to "lazarist-prophet", "Heretic Legions" to "heretic-priest", "Heretic Naval Raiders" to "heretic-captain", "Black Grail" to "lord-of-tumours")
        val all = data.models.values.filter { "MERCENARY" in it.keywords && it.faction in leader }.map { it.id to it.faction }
        assertTrue(all.size >= entries.size + 9, "the six older Mercenaries are checked too")
        // a variant that bans a Mercenary by name (Communicant Heresy, Saint Methodius, Trench Pilgrims p.15) is checked in its own test
        for ((id, faction) in all) for (v in listOf(null) + Variants.all.filter { it.faction == faction && id !in it.forbidden }.map { it.id }) {
            val base = errs(leader.getValue(faction) to 1, variant = v).toSet()
            val with = errs(leader.getValue(faction) to 1, id to 1, variant = v)
            assertEquals(emptyList(), with.filter { it !in base }, "$id in ${v ?: faction}")
        }
    }

    @Test fun `the abilities the simulator does not play are flagged not simulated`() {
        val w = warns("lieutenant" to 1, "witchburner-antioch" to 1, "ammo-monk-antioch" to 1, "mamluk-faris-antioch" to 1)
        // SIM-3 batch 4 and Sworn Brethren (2026-12-13): both are simulated now
        for (n in listOf("Faithful Followers", "Sworn Brethren"))
            assertTrue(w.none { n in it && "not simulated" in it }, "$n: $w")
        // SIM-3 batch 2: the Automaton Destrier deployment is simulated
        assertTrue(w.none { "Automaton Destrier" in it && "not simulated" in it }, w.toString())
        // SIM-3 batch 1: the Witchburner is fully simulated
        assertTrue(w.none { "Witchburner" in it && "not simulated" in it }, w.toString())
        assertTrue(warns("war-prophet" to 1, "sister-of-saint-cosmas-pilgrims" to 1).none { "Sister" in it && "not simulated" in it }, "the Sister is fully simulated")
    }

    @Test fun `the Ammo Monk has no weapons and therefore cannot attack (p7)`() {
        val g = game(Triple(0, "ammo-monk-antioch", p(5, 2)), Triple(1, "yeoman", p(6, 2)))
        val acts = g.legalActions()
        assertTrue(acts.none { it is Action.Shoot || it is Action.Fight }, acts.toString())
    }

    @Test fun `the Witchburner fights with its Gavel of Justice and the Sister finishes the fallen (pp5-6)`() {
        val g = game(Triple(0, "witchburner-antioch", p(5, 2)), Triple(1, "yeoman", p(6, 2)))
        assertTrue(g.meleeWeapons(g.models[0]).map { it.id } == listOf("gavel-of-justice"))
        assertTrue(g.negatesFire(g.models[0]))
        assertEquals(0, data.model("witchburner-antioch").weapons.count { data.weapon(it).kind == tc.engine.data.WeaponKind.RANGED }, "Divine Judgement is not simulated, so no gun")
        val f = data.rule("finish-the-fallen")
        assertTrue(f.effects.any { it.stat.name == "INJ_DICE" && it.amount == 1 })
    }

    @Test fun `a Mercenary in a Fireteam does not use Concentrated Attack, its partner does (p5, p12)`() {
        val g = game(Triple(0, "mamluk-faris-antioch+fireteam-a", p(5, 2)), Triple(0, "yeoman+fireteam-a", p(5, 3)), Triple(1, "yeoman", p(9, 2)))
        val t = g.models[2]
        val team = g.fireteamOf(g.models[0])!!
        t.teamHits[team] = g.models[1].id
        assertFalse(g.concentrated(g.models[0], t), "the Mamluk does not benefit from \"models in a New Antioch Warband\" rules")
        t.teamHits[team] = g.models[0].id
        assertTrue(g.concentrated(g.models[1], t), "the New Antioch model can use the Mamluk's hit")
    }

    @Test fun `the Mamluk's Jezzail keeps the Shield Combo (Mercenaries p12)`() {
        assertTrue("SHIELD COMBO" in data.weapon("mamluk-jezzail").tags)
    }
}
