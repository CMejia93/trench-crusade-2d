package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Every faction and every variant warband shows its core rules. */
class WarbandRulesTest {
    private val data = GameData.loadBundled()
    private fun norm(s: String) = s.substringBefore('(').lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    @Test fun `every faction has core rules`() {
        for (f in data.models.values.map { it.faction }.distinct()) {
            val set = assertNotNull(WarbandRules.faction(f), "no core rules for $f")
            assertTrue(set.rules.isNotEmpty() && set.summary.isNotBlank(), f)
        }
    }

    @Test fun `every variant has core rules with a name and a text`() {
        for (v in Variants.all) {
            val set = assertNotNull(WarbandRules.variant(v.id), "no core rules for variant ${v.id}")
            assertTrue(set.rules.size >= 5, "${v.id}: only ${set.rules.size} rules")
            assertTrue(set.rules.all { it.name.isNotBlank() && it.text.length > 15 }, "${v.id}: a rule has no text")
            assertEquals(set.rules.map { it.name }.toSet().size, set.rules.size, "${v.id}: duplicate rule names")
            // what the variant lists as not simulated shows up flagged in its core rules
            if (v.notSimulated.isNotEmpty() && v.id != "papal") assertTrue(set.rules.any { !it.sim }, "${v.id}: nothing flagged as not simulated")
        }
    }

    @Test fun `a variant with nothing left unsimulated flags no rule`() {
        for (v in Variants.all) if (v.notSimulated.isEmpty()) {
            val stale = WarbandRules.variant(v.id)!!.rules.filter { !it.sim }.map { it.name }
            assertTrue(stale.isEmpty(), "${v.id}: flagged as not simulated although the variant lists nothing: $stale")
        }
    }

    @Test fun `rules a variant grants to its models are described among its core rules`() {
        val inRule = setOf("arise-and-be-healed", "away-serpents", "starving-elite", "sin-eater-glutton", "warlock-of-greed", "reiver-legacy", "insectile-stingers-fire")   // described inside Lector / Strong in Faith / Starving Masses / Recruitment / Highland Strength (Wrath's FIRE stingers: its Recruitment)
        for (v in Variants.all) {
            val names = WarbandRules.variant(v.id)!!.rules.map { norm(it.name) }
            for (id in v.grants.values.flatten().distinct().filter { it !in inRule }) {
                val rule = data.rules[id] ?: continue
                val n = norm(RuleInfoName.of(id, rule.name))
                assertTrue(names.any { it == n || it.startsWith(n) || n.startsWith(it) }, "${v.id}: granted rule '$n' is not among its core rules $names")
            }
        }
    }

    @Test fun `Court core rules carry the v1_1 spellcasting rules`() {
        val names = WarbandRules.faction("Court")!!.rules.map { it.name }
        assertTrue(listOf("Seven Deadly Sins", "Goetic Powers", "Casting Goetic Spells", "Mortal Suffering", "Perversion of God's Laws", "SIN MARKERS").all { it in names }, "$names")
        assertTrue(WarbandRules.faction("Court")!!.rules.first { it.name.startsWith("Casting") }.text.contains("SIN MARKERS"))
        assertTrue(WarbandRules.faction("New Antioch")!!.rules.any { it.name == "New Antioch Fireteams" })
    }

    @Test fun `roster rules are the faction's then the variant's`() {
        assertEquals(listOf("Court"), WarbandRules.forRoster("Court", null).map { it.title.substringBefore(" (") })
        val alba = WarbandRules.forRoster("New Antioch", "alba")
        assertEquals(2, alba.size)
        assertTrue(alba[1].title.contains("Alba"))
    }

    @Test fun `every Sin warband has its own Goetic Powers`() {
        val sins = listOf("pride", "greed", "lust", "envy", "gluttony", "wrath", "sloth")
        for (s in sins) assertTrue(WarbandRules.variantPowers(data, s).size >= 3, s)
        assertEquals(sins.toSet(), Variants.forFaction("Court").map { it.id }.toSet())
    }

    @Test fun `a Sin replaces Mortal Suffering and the Court rules say so`() {
        for (v in Variants.forFaction("Court")) {
            val markers = v.grants.values.flatten().mapNotNull { data.rules[it] }.filter { "NO-MORTAL-SUFFERING" in it.tags }
            assertEquals(1, markers.map { it.id }.distinct().size, "${v.id}: exactly one rule that replaces Mortal Suffering")
            assertTrue(WarbandRules.variant(v.id)!!.rules.any { it.text.contains("Replaces Mortal Suffering") }, v.id)
        }
    }

    @Test fun `variant numbers in the text agree with the variant data`() {
        val papal = Variants.byId("papal")!!
        assertEquals(-200, papal.budgetAdjust); assertEquals(11, papal.gloryBonus)
        assertEquals(7, Variants.byId("alba")!!.kitCost["great-sword-axe"])
        assertTrue(WarbandRules.variant("alba")!!.rules.any { it.name == "Claymore Smiths" && "7" in it.text })
    }
}

private object RuleInfoName { fun of(id: String, fallback: String) = tc.engine.data.RuleInfo.name(id) ?: fallback }
