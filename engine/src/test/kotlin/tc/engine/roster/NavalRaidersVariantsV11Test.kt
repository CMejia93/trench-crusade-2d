package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Heretic Naval Raiders V1.1 warband variants: The Drowned Choir (pp.35-36) and The Leviathan Shoal (pp.37-38). Audit: docs/naval-raiders-audit-v1.1.md. */
class NavalRaidersVariantsV11Test {
    private val data = GameData.loadBundled()
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun roster(v: String, vararg m: Pair<String, Int>) = Roster("t", mapOf(*m), 2000, v, 30)
    private fun errs(v: String, vararg m: Pair<String, Int>) = Rosters.validate(data, roster(v, *m)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun ok(v: String, vararg m: Pair<String, Int>) = assertEquals(emptyList(), errs(v, *m))
    private fun bad(v: String, text: String, vararg m: Pair<String, Int>) { val e = errs(v, *m); assertTrue(e.any { text in it }, "expected '$text' in $e") }
    private fun cost(v: String, vararg m: Pair<String, Int>) = Rosters.cost(data, roster(v, *m))
    private fun granted(v: String, k: String) = data.model(Variants.granted(Variants.byId(v)!!, k))

    // ---------------- The Drowned Choir
    private val chorus = key("drowned-chorister", "sword-axe", "leviathal-chorus")
    private val chorister = key("drowned-chorister", "sword-axe")

    @Test fun `Drowned Choir - a legal warband with the printed prices (p36)`() {
        ok("choir", chorus to 1, chorister to 2, key("naval-wretched", "trench-club") to 4, key("heretic-raider", "bolt-action-rifle") to 2)
        assertEquals(65 + 4 + 20, data.totalCost(data.model(chorus)))
        assertEquals(30 + 3, cost("choir", key("naval-wretched", "trench-club") to 1))
        val c = data.model(chorus)
        assertEquals(40, c.baseMm); assertTrue("LEADER" in c.keywords && "TOUGH" in c.keywords); assertFalse("unholy-hymns" in c.abilities)
        assertEquals(0, granted("choir", key("naval-wretched", "trench-club")).melee)
        assertTrue("mounting-madness" in granted("choir", chorister).abilities)
    }

    @Test fun `A Song Within the Deep - 1-3 Choristers, exactly 1 Leviathal Chorus (p36)`() {
        bad("choir", "needs exactly 1 Leviathal Chorus", chorister to 2)
        bad("choir", "Leviathal Chorus", chorus to 2)
        bad("choir", "Drowned Chorister", chorus to 1, chorister to 3)
        bad("choir", "Drowned Chorister", key("heretic-raider", "sword-axe") to 1)
    }

    @Test fun `To No Purpose Save Their Own - no Captain, Commando, Sea Hag or Anointed (p36)`() {
        for (id in listOf("heretic-captain", "abyssal-commando", "sea-hag", "anointed-heretic-raider")) bad("choir", "not allowed", chorus to 1, key(id) to 1)
        assertFalse(errs("choir", chorus to 1).any { "Heretic Captain" in it })
    }

    // ---------------- The Leviathan Shoal
    private val captain = key("heretic-captain", "sword-axe", "pistol")

    @Test fun `Leviathan Shoal - a legal warband with the printed prices (p38)`() {
        ok("shoal", captain to 1, key("anointed-heretic-raider", "great-sword-axe", "sacrificial-blade", "shoal-chosen") to 1,
            key("anointed-heretic-raider", "sacrificial-blade", "pistol") to 3, key("heretic-raider", "sword-axe", "shotgun") to 2)
        assertEquals(95 + 12 + 23, cost("shoal", key("anointed-heretic-raider", "great-sword-axe", "sacrificial-blade", "shoal-chosen") to 1))
        assertTrue("STRONG" in granted("shoal", captain).keywords)
        assertTrue("ELITE" in data.model(key("anointed-heretic-raider", "shoal-chosen")).keywords)
        assertTrue("feeding-frenzy" in granted("shoal", key("heretic-raider")).abilities)
    }

    @Test fun `Only the Strong Survive - 0-4 Anointed, 1 ELITE, no Choristers, Wretched or Sea Hags (p38)`() {
        bad("shoal", "at most 4", captain to 1, key("anointed-heretic-raider", "sword-axe") to 5)
        bad("shoal", "limit 1", captain to 1, key("anointed-heretic-raider", "sword-axe", "shoal-chosen") to 2)
        bad("shoal", "cannot take", captain to 1, key("heretic-raider", "sword-axe", "shoal-chosen") to 1)
        for (id in listOf("drowned-chorister", "naval-wretched", "sea-hag")) bad("shoal", "not allowed", captain to 1, key(id) to 1)
        bad("shoal", "1 Heretic Captain", key("anointed-heretic-raider", "sword-axe") to 1)
    }

    @Test fun `Charge and Rend - no more Ranged than Melee Weapons, no HEAVY Ranged, Sacrificial Blades (p38)`() {
        bad("shoal", "Charge and Rend", captain to 1, key("heretic-raider", "shotgun") to 2)
        ok("shoal", captain to 1, key("heretic-raider", "shotgun", "frag-grenade", "sword-axe") to 1)
        bad("shoal", "HEAVY", captain to 1, key("anointed-heretic-raider", "machine-gun", "sword-axe") to 1)
        bad("shoal", "limit 4", captain to 1, key("anointed-heretic-raider", "sacrificial-blade") to 4, key("abyssal-commando", "sacrificial-blade") to 1)
        bad("shoal", "only for", captain to 1, key("heretic-raider", "sacrificial-blade") to 1)
    }
}
