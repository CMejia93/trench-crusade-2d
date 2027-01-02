package tc.engine.roster

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The Builder offers a model only what the engine accepts on it in its warband (`Rosters.options`), and the two Builder bugs of 2026-12-10:
 * a STRONG model could carry two 2-Handed Melee Weapons, and the Builder listed kit the model can never have (docs/builder-options-v1.1.md).
 */
class BuilderOptionsTest {
    private val data = GameData.loadBundled()

    private fun errs(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }.toSet()
    /** Errors that adding the kit in `key` brings, compared with the bare model alone in the same warband (counts in the texts ignored). */
    private fun added(variant: String?, key: String): Set<String> {
        val bare = Rosters.bareKey(data, key.substringBefore('+'))
        fun norm(s: Set<String>) = s.map { it.replace(Regex("[0-9]+"), "#") }.toSet()
        return norm(errs(Roster("t", mapOf(key to 1), 100000, variant, 1000))) - norm(errs(Roster("t", mapOf(bare to 1), 100000, variant, 1000)))
    }
    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun accepted(variant: String?, id: String, vararg kit: String) = added(variant, key(id, *kit)).isEmpty()

    // ---------------------------------------------------------------- problem 1: hands

    @Test fun `a STRONG model uses only one 2-Handed Melee Weapon as 1-Handed (Rulebook p27 STRONG, p33 Battlekit Limits)`() {
        // the Brazen Bull is STRONG (Sultanate p.16); Great Hammer/Maul + Great Sword/Axe is 1 + 2 = 3 hands of Melee Weapons
        assertFalse(accepted(null, "brazen-bull", "great-hammer-maul", "great-sword-axe"))
        assertFalse(accepted(null, "praetor", "hellblade", "malebranche-sword"))
        assertFalse(accepted(null, "hell-knight", "great-sword-axe", "torture-instrument"))
        assertFalse(accepted(null, "mech-infantry", "great-sword-axe", "shovel-kit"))
        assertFalse(accepted("ironwall", "silahdar", "great-sword-axe", "great-hammer-maul"))
        assertFalse(accepted("wrath", "praetor", "ruinous-pernach", "great-sword-axe"))
        // Highland Strength makes the Alba Lieutenant STRONG (New Antioch p.18): the same limit
        assertFalse(accepted("alba", "lieutenant", "great-sword-axe", "great-hammer-maul"))
        // what STRONG does allow still passes: one 2-Handed Melee Weapon carried as 1-Handed next to a 1-Handed one
        assertTrue(accepted(null, "brazen-bull", "great-hammer-maul"))
        assertTrue(accepted(null, "praetor", "great-sword-axe", "sword-axe"))
        assertTrue(accepted(null, "janissary", "great-sword-axe", "trench-knife"))
        assertTrue(accepted("alba", "lieutenant", "great-sword-axe", "sword-axe"))
        // a Lieutenant elsewhere is not STRONG: 2 + 1 hands
        assertFalse(accepted(null, "lieutenant", "great-sword-axe", "sword-axe"))
        // CUMBERSOME needs two hands even for STRONG (p.25), and in a Silk Bed of Sloth HEAVY counts as CUMBERSOME (Court p.41)
        assertFalse(accepted(null, "praetor", "polearm", "sword-axe"))
        assertFalse(accepted("sloth", "praetor", "great-sword-axe", "sword-axe"))
    }

    @Test fun `ranged weapons and shields keep the p33 limits`() {
        assertFalse(accepted(null, "lieutenant", "submachine-gun", "pistol"))                 // 2 + 1 Ranged
        assertTrue(accepted(null, "lieutenant", "pistol", "automatic-pistol"))               // two 1-Handed
        assertFalse(accepted(null, "lieutenant", "great-sword-axe", "trench-shield"))        // 2-Handed and a Shield without Shield Combo on both...
        assertTrue(accepted(null, "praetor", "great-sword-axe", "trench-shield"))            // ...unless STRONG carries it as 1-Handed (p.27)...
        assertTrue(accepted(null, "shock-trooper", "polearm", "trench-shield"))              // ...or both have it
        assertFalse(accepted(null, "shock-trooper", "sword-axe", "trench-club", "trench-shield"))   // a Shield leaves one 1-Handed Melee Weapon
    }

    @Test fun `fixed and variant-granted kit counts toward the hands`() {
        // the Sipahi Automaton always has its Jezzail and Great Sword/Axe (Sultanate p.19, `fixed`): a third weapon of either kind is over the limit
        assertFalse(accepted("ironwall", "sipahi-automaton", "sword-axe"))
        assertFalse(accepted("ironwall", "sipahi-automaton", "pistol"))
        // the Combat Medic's Misericordia (1-Handed, fixed, New Antioch p.13) leaves room for one more 1-Handed Melee Weapon only
        assertTrue(accepted(null, "combat-medic", "trench-club"))
        assertFalse(accepted(null, "combat-medic", "great-hammer-maul"))
        // Highland Strength is granted by the Alba variant, not bought: the engine counts it (see the STRONG test), and so do the Builder's options
        val o = Rosters.options(data, Roster("t", mapOf(key("lieutenant", "great-sword-axe") to 1), 1000, "alba"), key("lieutenant", "great-sword-axe"))
        assertTrue(o.single { it.id == "sword-axe" }.allowed)
        assertFalse(o.single { it.id == "great-hammer-maul" }.allowed)
    }

    // ---------------------------------------------------------------- Takwin Homunculus: Human Hands and Additional Arm (Sultanate p.25)

    private val hh = arrayOf("formula-human-hands", "formula-additional-arm")
    @Test fun `Human Hands with an Additional Arm add one 1-Handed Melee and one 1-Handed Ranged Weapon (Sultanate p25)`() {
        assertTrue(accepted("wisdom", "takwin-homunculus", *hh, "sword-axe", "trench-club", "trench-knife"))
        assertFalse(accepted("wisdom", "takwin-homunculus", "formula-human-hands", "sword-axe", "trench-club", "trench-knife"))
        assertTrue(accepted("wisdom", "takwin-homunculus", *hh, "great-sword-axe", "sword-axe"))
        assertFalse(accepted("wisdom", "takwin-homunculus", "formula-human-hands", "great-sword-axe", "sword-axe"))
        assertFalse(accepted("wisdom", "takwin-homunculus", *hh, "great-sword-axe", "great-hammer-maul"))   // the extra arm holds a 1-Handed Weapon only
        assertFalse(accepted("wisdom", "takwin-homunculus", *hh, "sword-axe", "trench-club", "trench-knife", "kilij"))
        assertTrue(accepted("wisdom", "takwin-homunculus", *hh, "jezzail", "pistol"))
        assertFalse(accepted("wisdom", "takwin-homunculus", "formula-human-hands", "jezzail", "pistol"))
        // "the Shield still always takes one hand": a Trench Shield, one 1-Handed Melee Weapon and the extra arm's one
        assertTrue(accepted("wisdom", "takwin-homunculus", *hh, "trench-shield", "sword-axe", "trench-knife"))
        assertFalse(accepted("wisdom", "takwin-homunculus", "formula-human-hands", "trench-shield", "sword-axe", "trench-knife"))
    }

    // ---------------------------------------------------------------- problem 2: the faction's lists (Rulebook p.43 "X only"; each compendium's Armoury Tables)

    @Test fun `validate refuses kit from outside the warband's lists`() {
        assertFalse(accepted(null, "yeoman", "hellblade"))                 // Court Armoury
        assertFalse(accepted(null, "yeoman", "jezzail"))                   // Sultanate Armoury
        assertFalse(accepted(null, "lieutenant", "annihilator"))           // the Desecrated Saint's own ability (Court p.15)
        assertFalse(accepted(null, "praetor", "jezzail"))
        assertFalse(accepted(null, "praetor", "assault-drill"))            // a Shock Trooper ability
        assertFalse(accepted(null, "scripture-guardian", "auxilia-sorcerer"))   // a Sorcerer's option (Court p.12); a Guardian buys only Melee Weapons (Mercenaries p.11)
        assertFalse(accepted(null, "scripture-guardian-sultanate", "royal-lion-fear"))
        assertTrue(accepted(null, "yeoman", "trench-club"))
        assertTrue(accepted(null, "yeoman", "trench-mole"))
        // Envious Eyes (Court p.29): an Envy Hell Knight may borrow from the New Antioch and Sultanate Armouries
        assertTrue(accepted("envy", "hell-knight", "jezzail"))
        // the Feldkaplan may take any Battlekit from the New Antioch Armoury, which Prussia otherwise limits (Prussia p.23)
        assertTrue(accepted("prussia", "feldkaplan", "grenade-launcher"))
    }

    /** The errors about the Battlekit of `key`'s model in a warband of its own. */
    private fun kitErrs(v: String?, key: String) = errs(Roster("t", mapOf(key to 1), 100000, v, 1000)).filter { "any other Battlekit" in it || "always has" in it }

    @Test fun `a Mercenary carries only its own Battlekit (Mercenaries p5, Court p21)`() {
        for ((v, k) in listOf("envy" to "goetic-warlock+blunderbuss", "greed" to "goetic-warlock+shotgun", null to "goetic-warlock-legions+shotgun", null to "goetic-warlock-naval+gas-mask", null to "mamluk-faris-antioch-pistol+dup:pistol"))
            assertEquals(1, kitErrs(v, k).count { "any other Battlekit" in it }, "$v $k: ${kitErrs(v, k)}")
        for (k in listOf("goetic-warlock+~flaying-iron-claws", "sin-eater+~combat-helmet")) assertEquals(1, kitErrs(null, k).count { "always has" in it }, "$k: ${kitErrs(null, k)}")
        // bare, every one of them is legal: the Greed Warlock too, which the variant grants abilities
        for (m in data.models.values.filter { Rosters.fullyFixed(it) }) for (v in listOf<String?>(null) + Variants.forFaction(m.faction).map { it.id }) assertEquals(emptyList(), kitErrs(v, m.id), "$v ${m.id}")
    }

    @Test fun `Greed's first Goetic Warlock may buy one Goetic Power and nothing else (Court p21)`() {
        fun offers(v: String?, k: String, others: Map<String, Int> = emptyMap()) = Rosters.options(data, Roster("t", others + (k to 1 + (others[k] ?: 0)), 100000, v, 1000), k).filter { it.allowed && !it.has }.map { it.id }.toSet()
        val greed = offers("greed", "goetic-warlock")
        assertTrue(greed.containsAll(listOf("greedy-hearts", "raining-blood", "fools-reward")), "$greed")
        assertTrue(greed.all { PowerClass.boughtGoetic(data, it) }, "only Goetic Powers: $greed")
        // what an ELITE model of the Court may buy, and Fool's Reward, which names the Warlock (p.21)
        assertEquals(data.rules.values.filter { r -> PowerClass.boughtGoetic(data, r.id) && r.tags.none { it.startsWith("VARIANT-ITEM:") && it != "VARIANT-ITEM:greed" } &&
            r.tags.first { it.startsWith("WHO:") }.removePrefix("WHO:").split('+').any { it == "ELITE" || it == "GOETIC-WARLOCK" } }.map { it.id }.toSet(), greed)
        assertEquals(emptySet(), offers("greed", "goetic-warlock+greedy-hearts"), "one slot")
        // the first only: a second Warlock beside one with a power gets none, and two with one are refused
        assertEquals(emptySet(), offers("greed", "goetic-warlock", mapOf("goetic-warlock+greedy-hearts" to 1)))
        fun first(vararg m: Pair<String, Int>) = errs(Roster("t", mapOf(*m), 100000, "greed", 1000)).filter { "Only the first" in it }
        assertEquals(1, first("goetic-warlock+greedy-hearts" to 1, "goetic-warlock+raining-blood" to 1).size)
        assertEquals(1, first("goetic-warlock+greedy-hearts" to 2).size)
        assertEquals(0, first("goetic-warlock+greedy-hearts" to 1, "goetic-warlock" to 1).size)
        for (v in listOf<String?>(null) + Variants.forFaction("Court").map { it.id }.filter { it != "greed" }) assertEquals(emptyList(), Rosters.options(data, Roster("t", mapOf("goetic-warlock" to 1), 1000, v, 10), "goetic-warlock"), "$v")
        for ((f, k) in listOf("Heretic Legions" to "goetic-warlock-legions", "Heretic Naval Raiders" to "goetic-warlock-naval")) for (v in listOf<String?>(null) + Variants.forFaction(f).map { it.id })
            assertEquals(emptyList(), Rosters.options(data, Roster("t", mapOf(k to 1), 1000, v, 10), k), "$v $k")
    }

    @Test fun `the Warlock with the Goetic Power is the one that costs 100 ducats (Court p21)`() {
        val r = Roster("t", mapOf("goetic-warlock" to 1, "goetic-warlock+greedy-hearts" to 1), 1000, "greed", 10)
        val ids = r.modelIds(data); val costs = Rosters.modelCosts(data, r); val glory = Rosters.modelGlory(data, r)
        assertEquals(listOf(0 to 4, 115 to 0), ids.indices.sortedBy { "greedy-hearts" in ids[it] }.map { costs[it] to glory[it] })
        assertEquals(Rosters.cost(data, r), costs.sum())
    }

    @Test fun `Gluttony's Sin Eater may buy one Goetic Power and nothing else (Court p33)`() {
        val o = Rosters.options(data, Roster("t", mapOf("sin-eater" to 1), 100000, "gluttony", 1000), "sin-eater").filter { it.allowed }.map { it.id }
        assertTrue(o.isNotEmpty() && o.all { PowerClass.boughtGoetic(data, it) }, "$o")
        assertTrue(Rosters.options(data, Roster("t", mapOf("sin-eater" to 1), 100000, null, 1000), "sin-eater").isEmpty())
    }

    @Test fun `Gluttony's second and third Sin Eater are offered powers too (Court p33)`() {
        for (n in 2..3) {
            val o = Rosters.options(data, Roster("t", mapOf("sin-eater+raining-blood" to n - 1, "sin-eater" to 1), 100000, "gluttony", 1000), "sin-eater")
            assertTrue(o.any { it.allowed && PowerClass.boughtGoetic(data, it.id) }, "Sin Eater $n: $o")
        }
    }

    @Test fun `a change of variant leaves a Mercenary its own Battlekit (Mercenaries p5)`() {
        // the Blessed Flock forbids Reinforced Armour (Procession p.44), but the Witchburner's is INNATE
        val r = Rosters.repairForVariant(data, Roster("t", mapOf("witchburner-procession" to 1), 1000, null, 10), "flock").roster
        assertTrue("witchburner-procession" in r.models, "${r.models}")
    }

    // ---------------------------------------------------------------- Rosters.options

    private fun contexts(): List<Triple<String?, ModelDef, String>> = buildList {
        for (f in listOf("New Antioch", "Court", "Sultanate", "Trench Pilgrims", "Procession", "Heretic Legions", "Heretic Naval Raiders", "Black Grail")) for (v in listOf<Variant?>(null) + Variants.forFaction(f)) {
            for (m in data.models.values.filter { it.faction == f && it.id !in Rosters.KIT_ENTRIES }) {
                val ok = if (v == null) Variants.all.none { m.id in it.own } else m.id !in v.forbidden && (m.id in v.own || Variants.all.none { m.id in it.own })
                if (ok && !Rosters.fullyFixed(m)) add(Triple(v?.id, m, Rosters.bareKey(data, m.id)))
            }
        }
    }

    /** Every weapon and rule a model could be given, defined here independently of `Rosters.candidates`: not INNATE (unless a list sells it), not a special rule or Fireteam letter, and not a profile another weapon or ability brings. */
    private fun sold(t: List<String>) = "INNATE" !in t || t.any { it.startsWith("VARIANT-ITEM:") || it.startsWith("OPTION:") || it.startsWith("ARMOURY:") || it.startsWith("WHO:") }
    private val universe = data.weapons.values.filter { w -> "ABILITY-ATTACK" !in w.tags && sold(w.tags) && data.weapons.values.none { "DUAL:${w.id}" in it.tags } }.map { it.id } +
        data.rules.values.filter { r -> r.tags.none { it in setOf("SPECIAL-RULE", "ABILITY-OF-VARIANT") || it.startsWith("FIRETEAM:") } && sold(r.tags) }.map { it.id }

    @Test fun `every faction variant and model - options offers exactly what validate accepts`() {
        var offered = 0
        for ((v, m, bare) in contexts()) {
            val r = Roster("t", mapOf(bare to 1), 100000, v, 1000)
            val opts = Rosters.options(data, r, bare)
            val byId = opts.associateBy { it.id }
            for (id in universe) {
                val o = byId[id]
                val eff = data.model(bare)
                if (id in eff.weapons || id in eff.gear || id in eff.abilities) continue
                // granted free by the variant: not a purchase, and never listed
                if (data.model(Variants.granted(Variants.byId(v), bare)).let { g -> id in g.abilities || id in g.gear }) { assertTrue(o == null, "${v} ${m.id}: granted $id listed"); continue }
                // RULES-1: a borrowed piece is offered once per source armoury ("id@SRC"); each of those must match validate
                val sourced = opts.filter { '@' in it.id && it.id.substringBefore('@') == id }
                if (sourced.isNotEmpty()) {
                    for (so in sourced) {
                        val okS = added(v, Rosters.withKit(data, bare, so.id)).isEmpty()
                        assertEquals(okS, so.allowed, "${v ?: "-"} ${m.id} + ${so.id}: validate ${if (okS) "accepts" else "refuses"}, options ${so.allowed}")
                        if (okS) offered++
                    }
                    continue
                }
                val with = Rosters.withKit(data, bare, id)
                val ok = added(v, with).isEmpty()
                assertEquals(ok, o?.allowed == true, "${v ?: "-"} ${m.id} + $id: validate ${if (ok) "accepts" else "refuses: " + added(v, with)}, options ${o?.allowed}")
                if (ok) offered++
            }
        }
        println("options offered $offered items over ${contexts().size} model/variant pairs")
    }

    private fun allowed(v: String?, key: String, others: Map<String, Int> = emptyMap()) =
        Rosters.options(data, Roster("t", others + (key to 1), 100000, v, 1000), key).filter { it.allowed && !it.has }.map { it.id.substringBefore('@') }.toSet()

    @Test fun `the kit the Builder used to offer wrongly is not offered`() {
        val lion = allowed(null, key("lion-of-jabir"))                       // Armour and/or a Wind Amulet only (Sultanate p.15)
        assertFalse("sword-axe" in lion); assertFalse("medi-kit" in lion); assertTrue("wind-amulet" in lion)
        val bull = allowed(null, key("brazen-bull"))                         // HEAVY Weapons only, a Marid Shovel not a Shovel (p.16)
        assertFalse("pistol" in bull); assertFalse("shovel-kit" in bull); assertTrue("great-hammer-maul" in bull)
        assertFalse("sword-axe" in allowed("wisdom", key("takwin-homunculus")))     // Weapons need Human Hands (p.25)
        assertTrue("sword-axe" in allowed("wisdom", key("takwin-homunculus", "formula-human-hands")))
        for (k in listOf(key("yuzbasi"), key("azeb-skirmisher"))) assertFalse("halberd-gun-melee" in allowed(null, k))   // a profile of the Halberd-Gun, not a weapon
        assertFalse("crown-of-hellfire" in allowed(null, key("yuzbasi")))     // Court Armoury
        assertFalse("standard-armour" in allowed("ironwall", key("sipahi-automaton")))
        assertFalse("standard-armour" in allowed(null, key("combat-engineer")))     // "apart from Armour" (New Antioch p.12)
        assertFalse("standard-armour" in allowed(null, key("mech-infantry")))       // p.13
        assertTrue("machine-armour" in allowed(null, key("mech-infantry")))         // swaps the Reinforced Armour
        assertFalse("machine-gun" in allowed("eire", key("lieutenant")))            // HEAVY only for MHI (p.17)
        assertFalse("machine-armour" in allowed("abyssinia", key("mech-infantry"))) // p.14
        assertFalse("rocket-propelled-grenade" in allowed("gluttony", key("praetor")))
        assertFalse("standard-armour" in allowed("lust", key("yoke-fiend")))       // Lustful (Court p.25)
        assertFalse("slavemaster" in allowed("gluttony", key("pit-locust")))
        assertFalse("machine-armour" in allowed(null, key("yeoman")))
        assertFalse("knighthood" in allowed(null, key("yeoman")))
        // a Rocket-Propelled Grenade is Equipment (Rulebook p.73): a Brazen Bull may have it, a Homunculus only with the Seal of Solomon (Sultanate p.25)
        assertTrue("rocket-propelled-grenade" in bull)
        assertFalse("rocket-propelled-grenade" in allowed("wisdom", key("takwin-homunculus")))
        assertTrue("rocket-propelled-grenade" in allowed("wisdom", key("takwin-homunculus", "formula-seal-of-solomon")))
        // free rules of the variant are not offered for sale
        assertFalse("hit-and-run" in allowed("eire", key("lieutenant")))
        assertFalse("highland-strength" in allowed("alba", key("lieutenant")))
        // variant purchases that are INNATE once bought (Pride p.18 Cloak of the Morningstar, Envy Craven Vassalage)
        assertTrue("cloak-of-the-morningstar" in allowed("pride", key("desecrated-saint")))
        assertTrue("craven-vassalage-leviathan" in allowed("envy", key("hell-knight")))
        // a Lion's Teeth and Claws and a Bull's Trample are attacks without a Weapon: they stay on the bare model and cannot be borrowed (Envious Eyes)
        assertTrue("teeth-and-claws" in data.model(key("lion-of-jabir")).weapons)
        assertTrue("trample" in data.model(key("brazen-bull")).weapons)
        assertFalse("teeth-and-claws" in allowed("envy", key("hell-knight")))
        // the Sorcerer's own INNATE Burning Inferno (Court p.11) is no one else's, and a Guardian buys no INNATE variant kit
        for ((v, m) in listOf(null to "yeoman", null to "praetor", null to "janissary", "pride" to "desecrated-saint")) assertFalse("burning-inferno" in allowed(v, key(m)), "$m")
        assertFalse("cloak-of-the-morningstar" in allowed("pride", key("scripture-guardian")))
        // now offered: the engine's own options
        assertTrue("trench-mole" in allowed(null, key("yeoman")))
        assertFalse("trench-mole" in allowed(null, key("shock-trooper")))
        assertFalse("trench-mole" in allowed("prussia", key("yeoman")))
        assertTrue("grenade-launcher" in allowed("prussia", key("feldkaplan")))
        // not right now: a Bayonet needs a weapon with a Bayonet Lug, a second Trench Mole past the limit of 2
        assertFalse("bayonet" in allowed(null, key("lieutenant")))
        assertTrue("bayonet" in allowed(null, key("lieutenant", "shotgun")))
        assertTrue("bayonet" in allowed(null, key("yeoman", "bolt-action-rifle-yeoman")))      // its Bolt-Action Rifle has a Bayonet Lug
        // (3 Trench Moles at a Warband Threshold of 1,000 ducats or more; these tests use a large budget)
        assertFalse("trench-mole" in allowed(null, key("yeoman"), mapOf(key("yeoman", "trench-mole") to 3)))
    }

    /** Each printed or bundled sample list can be built item by item from what the Builder offers. */
    @Test fun `the sample warbands can be built from the offered kit`() {
        val lists = listOf(
            "prussia" to listOf(
                "lieutenant+tank-splitter-sword+frag-grenade+reinforced-armour+combat-helmet+gas-mask+rapid-assault+~pistol+~sword-axe+~standard-armour",
                "feldkaplan+tank-splitter-sword+frag-grenade+standard-armour+combat-helmet+gas-mask+holy-smoke+~pistol+~sword-axe",
                "shock-trooper+sword-axe+trench-club+frag-grenade+standard-armour+gas-mask+stosstruppen-infiltrator+rapid-assault+~shotgun",
                "yeoman+pistol+combat-helmet+musical-instrument+~bolt-action-rifle-yeoman+~trench-knife",
                "yeoman+bayonet+trench-club+combat-helmet+~trench-knife",
                "lieutenant+automatic-rifle+tank-splitter-sword+frag-grenade+rapid-assault+~pistol+~sword-axe",
                "shock-trooper+flamethrower+combat-helmet+stosstruppen-infiltrator+rapid-assault+~shotgun+~sword-axe",
            ),
            null to listOf("yuzbasi+janissary-veteran", "janissary+combat-helmet", "azeb-skirmisher+light-skirmishers",
                "azeb-skirmisher+~jezzail+~trench-club+shotgun+trench-knife+standard-armour+gas-mask", "hell-knight+fear-upgrade+heavy-flamethrower",
                "yoke-fiend+~trench-club+restraining-muzzle+shotgun", "wretched+~trench-club+arquebus", "lieutenant+combat-helmet", "trench-cleric+dup:pistol",
                "yeoman+mountaineer-kit"),
        ).flatMap { (v, keys) -> keys.map { Triple(v, it, emptyMap<String, Int>()) } } +
            // BUILDER-16: the hand-made and printed templates too (every template: the slow test below)
            templateModels(Templates.all(data).filter { it.source != "built" || it.id in HAND_MADE })
        buildsFromOptions(lists)
    }

    /** BUILDER-16: every template (195 lists, about 600 distinct loadouts, several minutes), each model built inside the rest of its list. */
    @org.junit.jupiter.api.Tag("slow")
    @Test fun `every template can be built from the offered kit`() = buildsFromOptions(templateModels(Templates.all(data)))

    private val HAND_MADE = setOf("court-700-elite-infernal", "court-700-horde-rabble", "na-700-elite-squad", "na-700-horde-rifles", "sultanate-700-elite-guard", "sultanate-700-horde-azebs")

    /** Each model of the templates with the rest of its list beside it (a Legionnaire needs other Raiders), each loadout once per variant. */
    private fun templateModels(ts: List<Template>) = ts.flatMap { t -> t.models.keys.map { k -> Triple(t.variant, k, t.models - k) } }.distinctBy { it.first to it.second }

    private fun buildsFromOptions(lists: List<Triple<String?, String, Map<String, Int>>>) {
        for ((v, k, others) in lists) {
            val base = k.substringBefore('+')
            val target = data.model(k)
            // start from the bare model with the printed removals of standard kit (taking kit off is always allowed)
            var cur = (listOf(base) + (Rosters.bareKey(data, base).split('+').drop(1) + k.split('+').filter { it.startsWith("~") }).distinct().sorted()).joinToString("+")
            // add the printed kit one piece at a time, each time from the options of the current model
            val profiles = data.weapons.values.flatMap { w -> w.tags.filter { it.startsWith("DUAL:") }.map { it.removePrefix("DUAL:") } }.toSet()
            var want = (target.weapons + target.gear + target.abilities).filter { it !in profiles && it !in data.model(cur).let { d -> d.weapons + d.gear + d.abilities } }.distinct() +
                k.split('+').filter { it.startsWith("dup:") }
            // a piece bought from another armoury (Envious Eyes, Weapon Collections) is offered as "id@SRC"
            val borrowed = k.split('+').filter { '@' in it }.associateBy { it.substringBefore('@') }
            want = want.map { borrowed[it] ?: it }
            // in any order the Builder allows (a Bayonet once the rifle with its lug is there): each step takes the first piece offered now
            var pending = want.sortedBy { data.rules[it]?.tags?.any { t -> t.startsWith("NEEDS") } == true }
            while (pending.isNotEmpty()) {
                fun opt(id: String) = Rosters.options(data, Roster("t", others + (cur to 1), 100000, v, 1000), cur).firstOrNull { it.id == id }
                val id = pending.firstOrNull { opt(it)?.allowed == true } ?: pending.first()
                val o = opt(id)
                assertNotNull(o, "$k: $id is not a candidate")
                assertTrue(o.allowed, "$k: $id not offered after ${cur}: ${o.reason}")
                cur = Rosters.withKit(data, cur, id)
                pending = pending - id
            }
            assertEquals(target.weapons.sorted() + target.gear.sorted() + target.abilities.sorted(),
                data.model(cur).let { it.weapons.sorted() + it.gear.sorted() + it.abilities.sorted() }, k)
        }
    }

    @Test fun `burning inferno is on the sorcerer and never a pick`() {
        // Court p.11: "A Sorcerer has the Burning Inferno Goetic Spell and can have up to 3 additional Goetic Powers."
        val k = key("sorcerer")
        assertTrue("burning-inferno" in data.model(k).abilities, "every Sorcerer has it")
        val opts = Rosters.options(data, Roster("t", mapOf(k to 1), 100000, null, 1000), k)
        assertTrue(opts.none { it.id == "burning-inferno" || it.id == tc.engine.sim.INFERNO_ATTACK }, "not offered to buy, tick or untick: $opts")
        assertFalse("burning-inferno" in Rosters.candidates(data))
        assertTrue(tc.engine.data.ModelInfo.profile(data, data.model(k)).any { it.name.startsWith("Burning Inferno") }, "shown with the Sorcerer's abilities")
        // it is not one of the 3 Goetic Power slots: three more powers are legal, a fourth is not
        val three = key("sorcerer", "blessing-serpent-moon", "black-heart", "raining-blood")
        assertTrue(errs(Roster("t", mapOf(three to 1), 100000, null, 1000)).none { "Goetic Powers" in it }, errs(Roster("t", mapOf(three to 1), 100000, null, 1000)).toString())
        assertTrue("slavemaster" !in allowed(null, three), "a fourth power has no slot")
        assertTrue("slavemaster" in allowed(null, key("sorcerer", "blessing-serpent-moon", "black-heart")), "the third extra power is offered")
    }

    @Test fun `a model's printed abilities are never offered as kit (Court p10, NA p9, Sultanate p11)`() {
        // FEAR and TOUGH on the Praetor's profile (Court p.10), TOUGH on the Lieutenant's (New Antioch p.9), NEGATE FEAR, TOUGH and Mubarizun on the
        // Yüzbaşı's (Sultanate p.11): they are the model's own Keywords and abilities, shown with its profile, not Battlekit to tick
        fun listed(v: String?, id: String) = Rosters.options(data, Roster("t", mapOf(key(id) to 1), 100000, v, 1000), key(id)).map { it.id }.toSet()
        assertTrue(listed(null, "praetor").none { it in setOf("fear-innate", "tough", "beacon-of-corruption") })
        assertTrue(listed(null, "lieutenant").none { it in setOf("tough", "hold-your-fire") })
        assertTrue(listed(null, "yuzbasi").none { it in setOf("negate-fear", "tough", "mubarizun") })
        for ((v, m, bare) in contexts()) {
            val own = data.models.getValue(m.id).abilities.toSet()
            val shown = Rosters.options(data, Roster("t", mapOf(bare to 1), 100000, v, 1000), bare).map { it.id }.filter { it in own }
            assertTrue(shown.isEmpty(), "${v ?: "-"} ${m.id}: printed abilities listed as kit: $shown")
        }
    }

    @Test fun `the Yeoman's 5-ducat Bolt-Action Rifle is optional and 2-Handed (NA p11, Prussia p25)`() {
        // "A Yeoman can be recruited with a Bolt-Action Rifle ... for a reduced cost of 5": a pick, not INNATE kit
        assertFalse("bolt-action-rifle-yeoman" in data.model(key("yeoman")).weapons, "added bare, without it")
        for (v in listOf(null, "prussia")) assertTrue("bolt-action-rifle-yeoman" in allowed(v, key("yeoman")), "$v: offered to the Yeoman")
        assertFalse("bolt-action-rifle-yeoman" in allowed(null, key("shock-trooper")), "Yeomen only")
        // a Bolt-Action Rifle is a 2-Handed Ranged Weapon (Rulebook Battlekit): not with a Machine Gun or a Pistol too
        assertFalse(accepted(null, "yeoman", "bolt-action-rifle-yeoman", "machine-gun"))
        assertFalse(accepted(null, "yeoman", "bolt-action-rifle-yeoman", "pistol"))
        assertTrue(accepted(null, "yeoman", "bolt-action-rifle-yeoman", "trench-knife"))
    }
}
