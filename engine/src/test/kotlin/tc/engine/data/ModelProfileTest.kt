package tc.engine.data

import kotlin.test.Test
import kotlin.test.assertTrue
import tc.engine.roster.Variants

/** The rules a model lists on its profile include its Goetic Powers, v1.1 abilities and variant rules, with text. */
class ModelProfileTest {
    private val data = GameData.loadBundled()
    private fun names(id: String) = ModelInfo.profile(data, data.model(id)).map { it.name }
    private fun text(id: String, name: String) = ModelInfo.profile(data, data.model(id)).first { it.name.startsWith(name) }.text

    @Test fun `Praetor lists Beacon of Corruption`() {
        assertTrue("Beacon of Corruption" in names("praetor"))
        assertTrue("SIN MARKER" in text("praetor", "Beacon of Corruption"))
    }

    @Test fun `Hunter lists its three Goetic Powers with their text`() {
        val n = names("hunter-left-hand-path")
        assertTrue(n.any { it.startsWith("Left-Hand Path") } && n.any { it.startsWith("Oracle Beast Cloak") } && n.any { it.startsWith("Shadow-walker") })
        assertTrue("Injury Roll" in text("hunter-left-hand-path", "Oracle Beast Cloak"))
    }

    @Test fun `Sorcerer and Hell Knight list their free spells`() {
        assertTrue(names("sorcerer").any { it.startsWith("Burning Inferno") })
        assertTrue(names("hell-knight").any { it.startsWith("Blood Magic") })
        assertTrue(text("hell-knight", "Blood Magic").isNotBlank())
    }

    @Test fun `variant rules show their text`() {
        assertTrue(text("holy-warrior", "Arise").isNotBlank())
    }

    @Test fun `no ability is listed twice`() {
        for (m in data.models.keys) { val n = names(m).map { it.substringBefore(" (").lowercase() }; assertTrue(n.size == n.toSet().size, "$m lists a rule twice: $n") }
    }

    private fun withRules(id: String, vararg extra: String) = data.model(listOf(id, *extra).joinToString("+")).let { ModelInfo.profile(data, it) }

    @Test fun `Desecrated Saint lists the v1_1 abilities and none of the old Sin auras`() {
        val n = names("desecrated-saint")
        listOf("Annihilator", "Relentless", "Totemic", "Aura of Sin").forEach { want -> assertTrue(n.any { it.startsWith(want) }, "missing $want in $n") }
        assertTrue(n.none { it.startsWith("Aura of ") && !it.startsWith("Aura of Sin") }, "old Sin aura listed: $n")
        assertTrue(n.none { it.startsWith("Demonic Aura") }, "Demonic Aura listed: $n")
        // a Saint of a Sin warband swaps Aura of Sin for the aura of its Sin, and every entry keeps a text
        val aura = mapOf("pride" to "Oppressive Brilliance", "greed" to "Amass Wealth", "lust" to "Penetrating Gaze", "envy" to "Maw of Comparison",
            "gluttony" to "Leeching Presence", "wrath" to "Seething Heat", "sloth" to "Soporific Smog")
        for ((sin, name) in aura) {
            val def = data.model(Variants.granted(Variants.byId(sin), "desecrated-saint"))
            val p = ModelInfo.profile(data, def)
            assertTrue(p.any { it.name == name }, "Saint of $sin lacks $name: ${p.map { it.name }}")
            assertTrue(p.none { it.name.startsWith("Aura of Sin") }, "Saint of $sin keeps Aura of Sin")
            assertTrue(p.all { it.text.isNotBlank() }, "Saint of $sin has an ability without text")
        }
        assertTrue("SIN MARKER" in text("desecrated-saint", "Totemic"))
        assertTrue("stands up" in text("desecrated-saint", "Relentless"))
    }

    @Test fun `abilities v1_1 replaced are gone from the profiles`() {
        assertTrue(names("yoke-fiend").none { it == "Hateful" || it == "Torturer" } && names("yoke-fiend").any { it.startsWith("Glory Lost") })
        // Counter-Charge is the Dervishes' own ability in V1.1 (Alamut, "Dervishes"); the Janissaries do not have it
        assertTrue(names("dervish").any { it.startsWith("Counter-Charge") })
        for (id in listOf("janissary", "janissary-officer", "janissary-faris", "dervish")) {
            if (id != "dervish") assertTrue(names(id).none { it.startsWith("Counter-Charge") }, "$id still lists Counter-Charge")
            assertTrue(names(id).any { it.startsWith("Mehter") }, "$id lacks Mehterân")
        }
        assertTrue(names("dervish").any { it.startsWith("Whirling Dervish") })
        assertTrue(names("pit-locust").any { it.startsWith("Insectile Stingers" ) } && names("pit-locust").none { it.startsWith("Poison") })
        assertTrue(names("brazen-bull").any { it.startsWith("Living Battering Ram") })
        assertTrue(names("wretched").any { it.startsWith("Goaded Forth") })
        assertTrue(names("azeb-kavass-skirmisher").none { it.startsWith("Light Skirmishers") })
        assertTrue(names("silahdar").none { it.startsWith("Mubarizun") } && names("yuzbasi").any { it.startsWith("Mubarizun") })
        assertTrue(names("goetic-warlock").containsAll(listOf("Disturbing Presence")) && names("goetic-warlock").none { it.startsWith("Goetic Gaze") })
        assertTrue(names("sin-eater").any { it.startsWith("Hunger for Sin") } && names("sin-eater").any { it.startsWith("Purge") })
        for (id in listOf("scripture-guardian", "scripture-guardian-sultanate", "scripture-guardian-antioch"))
            assertTrue(text(id, "Vengeful Scripture").contains("IGNORE COVER"), "$id Vengeful Scripture is not the v1.1 ranged weapon")
        assertTrue("does not detonate" in text("combat-engineer", "Defuse Mine") && "does not detonate" in text("sultanate-sapper", "Defuse Mine"))
        assertTrue(names("hunter-left-hand-path").any { it.startsWith("Fell Arrows") })
    }

    /** RULES-19: the Court's Wretched (Court p.14) prints neither Chattel nor Dark Blessing; Arise! replaces the cleric's God is With Us! ACTION (New Antioch p.14). */
    @Test fun `cards show only the abilities the book prints for the model`() {
        for (id in listOf("wretched", "wretched-arquebus")) {
            assertTrue(names(id).none { it.startsWith("Chattel") || it.startsWith("Dark Blessing") }, "$id: ${names(id)}")
            assertTrue("Law of Hell" in names(id), "$id: ${names(id)}")
        }
        assertTrue(names("holy-warrior").none { it.startsWith("God is With Us!") }, "${names("holy-warrior")}")
        assertTrue(names("legion-wretched").containsAll(listOf("Chattel", "Dark Blessing")), "${names("legion-wretched")}")
        assertTrue(names("trench-cleric").any { it.startsWith("God is With Us!") }, "${names("trench-cleric")}")
    }

    @Test fun `variant rules swap printed abilities`() {
        val cleric = withRules("trench-cleric", "eire-cleric-drop", "arise-and-be-healed", "away-serpents").map { it.name }
        assertTrue(cleric.any { it.startsWith("Away Serpents") } && cleric.none { it.startsWith("Onward") }, "$cleric")
        assertTrue(names("trench-cleric").any { it.startsWith("Onward") })
        val shock = withRules("shock-trooper", "light-melee").map { it.name }
        assertTrue(shock.none { it.startsWith("Assault Drill") } && shock.any { it.startsWith("Shock Charge") }, "$shock")
        val lt = withRules("lieutenant", "loose-formation").map { it.name }
        assertTrue(lt.none { it.startsWith("Hold Your Fire") } && lt.any { it.startsWith("Loose Formation") }, "$lt")
    }

    @Test fun `every ability a model lists has a description`() {
        val blank = ArrayList<String>()
        for (m in data.models.values) for (v in listOf(null) + Variants.forFaction(m.faction)) {
            val key = Variants.granted(v, m.id)
            val def = runCatching { data.model(key) }.getOrNull() ?: continue
            ModelInfo.profile(data, def).filter { it.text.isBlank() }.forEach { blank += "${m.id}${v?.let { x -> " [${x.id}]" } ?: ""}: ${it.name}" }
        }
        assertTrue(blank.isEmpty(), "abilities with no text: $blank")
    }

    @Test fun `every purchasable ability, power and spell has a description`() {
        val missing = data.rules.values.filter { r -> r.tags.any { it == "ABILITY" || it == "POWER" || it == "SPELL" } && "AURA" !in r.tags || r.id == "aura-of-sin" }
            .filter { RuleInfo.text(it.id).isNullOrBlank() }.map { it.id }
        assertTrue(missing.isEmpty(), "rules with no text: $missing")
    }
}
