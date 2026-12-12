package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Heretic Legions Compendium V1.1 warband variants: Trench Ghosts (p.14) and Knights of Avarice (pp.15-16). Audit: docs/heretic-legions-audit-v1.1.md. */
class HereticLegionsVariantsV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private val priest = key("heretic-priest", "sword-axe", "pistol")
    private fun roster(v: String, vararg m: Pair<String, Int>, lead: String = priest) = Roster("t", mapOf(lead to 1, *m), 2000, v, 30)
    private fun errs(v: String, vararg m: Pair<String, Int>, lead: String = priest) =
        Rosters.validate(data, roster(v, *m, lead = lead)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(v: String, vararg m: Pair<String, Int>, lead: String = priest) = assertEquals(emptyList(), errs(v, *m, lead = lead))
    private fun bad(v: String, text: String, vararg m: Pair<String, Int>, lead: String = priest) { val e = errs(v, *m, lead = lead); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun cost(v: String, vararg m: Pair<String, Int>, lead: String = priest) = Rosters.cost(data, roster(v, *m, lead = lead))
    private fun allowed(v: String, k: String) = Rosters.options(data, roster(v, k to 1), k).filter { it.allowed }.map { it.id }

    // ---------------- Trench Ghosts
    @Test fun `Trench Ghosts - a legal warband, Banshee instead of a Chorister, Anointed still 95 (p14)`() {
        val anointed = key("anointed-heavy-infantry", "great-hammer-maul")
        val banshee = key("barbed-wire-banshee", "sacrificial-blade")
        ok("ghosts", anointed to 1, banshee to 1, key("heretic-trooper", "sarcophagus-mine") to 2, key("heretic-trooper", "bolt-action-rifle") to 2)
        assertEquals(cost("ghosts") + 95 + 10, cost("ghosts", anointed to 1))
        assertEquals(cost("ghosts") + 65 + 23, cost("ghosts", banshee to 1))
        assertFalse("infernal-brand" in data.model(Variants.granted(Variants.byId("ghosts")!!, anointed)).gear)
        bad("ghosts", "at most 1", banshee to 1, key("chorister") to 1)
        bad("avarice", "different warband variant", banshee to 1)
    }

    @Test fun `Enemies of All and Lost Souls - no Mercenaries, no ARTIFICIAL models, no Contracts or Brands (p14)`() {
        for (id in listOf("goetic-warlock-legions", "sin-eater-legions", "war-wolf", "artillery-witch")) bad("ghosts", "not allowed", key(id) to 1)
        bad("ghosts", "Hellbound Soul Contract", key("heretic-trooper", "hellbound-soul-contract") to 1)
    }

    @Test fun `Sarcophagus Mine and Tank Palanquin (p14)`() {
        assertEquals(cost("ghosts") + 2 * (30 + 30), cost("ghosts", key("heretic-trooper", "sarcophagus-mine") to 2))
        bad("ghosts", "limit 2", key("heretic-trooper", "sarcophagus-mine") to 3)
        bad("ghosts", "cannot have any other Battlekit", key("heretic-trooper", "sarcophagus-mine", "bayonet") to 1)
        bad("ghosts", "cannot take", key("chorister", "sarcophagus-mine") to 1)
        val pal = key("heretic-priest", "sword-axe", "tank-palanquin")
        ok("ghosts", lead = pal)
        assertEquals(50, data.model(pal).baseMm)
        assertTrue("STRONG" in data.model(pal).keywords)
        bad("ghosts", "cannot take", key("death-commando", "tank-palanquin") to 1)
        assertTrue("tank-palanquin" in allowed("ghosts", priest))
        assertTrue("sarcophagus-mine" in allowed("ghosts", key("heretic-trooper")))
        assertFalse("sarcophagus-mine" in allowed("avarice", key("heretic-trooper")))
    }

    @Test fun `Undead Horror, Semi-corporeal, Slow and Creeping are granted to every model (p14)`() {
        val v = Variants.byId("ghosts")!!
        val t = data.model(Variants.granted(v, key("heretic-trooper", "bolt-action-rifle")))
        for (a in listOf("semi-corporeal", "slow-and-creeping", "undead-horror")) assertTrue(a in t.abilities, a)
        assertTrue("FEAR" in t.keywords && "NEGATE GAS" in t.keywords)
    }

    // ---------------- Knights of Avarice
    private val rich = key("anointed-heavy-infantry", "machine-gun")

    @Test fun `Knights of Avarice - a legal warband (pp15-16)`() {
        ok("avarice",
            key("anointed-heavy-infantry", "coin-hammer") to 1,
            key("artillery-witch", "trench-knife") to 1,
            key("legion-wretched", "trench-club") to 2,
            rich to 1,
            key("heretic-trooper", "grenade-launcher-avarice", "standard-armour", "hellbound-soul-contract", "sword-axe") to 1,
            key("chorister", "tarnished-armour") to 1,
            key("heretic-trooper", "heavy-shotgun", "wind-amulet", "standard-armour", "sword-axe", "hellbound-soul-contract") to 1,
        )
        val witch = data.model(Variants.granted(Variants.byId("avarice")!!, key("artillery-witch")))
        assertTrue("gas-bombs" in witch.weapons); assertFalse("infernal-bomb" in witch.weapons)
        val p = data.model(Variants.granted(Variants.byId("avarice")!!, priest))
        assertTrue("price-of-greed" in p.abilities); assertFalse("puppet-master" in p.abilities)
    }

    @Test fun `Mammon's Chosen - every model at least 80 ducats apart from Wretched (p15)`() {
        bad("avarice", "Mammon's Chosen", key("heretic-trooper", "bolt-action-rifle") to 1)
        ok("avarice", key("legion-wretched", "trench-club") to 1)
        bad("avarice", "not allowed", key("death-commando") to 1)
    }

    @Test fun `Goetic Warlocks - up to 2, the first for 110 ducats (p15)`() {
        val w = key("goetic-warlock-legions")
        ok("avarice", w to 2)
        bad("avarice", "Goetic Warlock", w to 3)
        assertEquals(cost("avarice") + 110, cost("avarice", w to 2))
    }

    @Test fun `Preserve the Loot - no FIRE or SHRAPNEL Battlekit, gas Grenade Launcher (p15)`() {
        for (i in listOf("flamethrower", "frag-grenade", "grenade-launcher", "incendiary-ammunition", "blasphemous-staff")) {
            val holder = if (i == "blasphemous-staff") "heretic-priest" else "heretic-trooper"
            assertTrue(errs("avarice", key(holder, i) to 1).isNotEmpty(), i)
        }
        assertEquals(30, data.itemCost("Heretic Legions", "grenade-launcher-avarice"))
        bad("avarice", "limit 2", key("anointed-heavy-infantry", "grenade-launcher-avarice") to 3)
    }

    @Test fun `Corrupt Merchants - 1 piece from New Antioch and 1 from the Iron Sultanate (p15)`() {
        val a = key("heretic-trooper", "heavy-shotgun", "wind-amulet", "standard-armour", "sword-axe", "hellbound-soul-contract")
        ok("avarice", a to 1)
        bad("avarice", "Corrupt Merchants", a to 2)
        bad("ghosts", "not in the Heretic Legions", key("heretic-trooper", "heavy-shotgun") to 1)
        bad("avarice", "cannot take", key("heretic-trooper", "halberd-gun-ranged", "standard-armour", "sword-axe") to 1)
    }

    @Test fun `Avarice Battlekit limits (p16)`() {
        bad("avarice", "limit 1", key("anointed-heavy-infantry", "standard-of-mammon") to 2)
        bad("avarice", "limit 2", key("anointed-heavy-infantry", "coin-hammer") to 3)
        bad("avarice", "limit 1", key("chorister", "tarnished-armour") to 2)
        assertFalse("coin-hammer" in allowed("ghosts", key("anointed-heavy-infantry")))
    }
}
