package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The seven Deadly Sin warbands of the October Rules Review: building rules, prices and the effects the simulator applies. */
class CourtSinTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun errs(variant: String?, vararg m: Pair<String, Int>, budget: Int = 1500, glory: Int = 20) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun `the Court has the seven Sin variants and nothing else`() {
        assertEquals(setOf("pride", "greed", "lust", "envy", "gluttony", "wrath", "sloth"), Variants.forFaction("Court").map { it.id }.toSet())
        assertEquals("The Iron Curule of Wrath", Variants.byId("wrath")!!.name)
    }

    @Test fun `a legal warband of every Sin has no errors`() {
        assertEquals(emptyList(), errs("pride", "praetor+light-of-samael+troop-flag-pride+~pistol" to 1, "hell-knight" to 2, "yoke-fiend" to 2, "wretched" to 2, "desecrated-saint" to 1))
        assertEquals(emptyList(), errs("greed", "praetor" to 1, "hell-knight+serpent-assault-gun" to 1, "yoke-fiend+reinforced-armour+shotgun" to 1, "wretched" to 1))
        assertEquals(emptyList(), errs("lust", "sorcerer+exquisite-pain" to 1, "wretched" to 4, "yoke-fiend" to 1, "desecrated-saint" to 1))
        assertEquals(emptyList(), errs("envy", "hell-knight+coveted-position" to 1, "hell-knight+jezzail" to 1, "yoke-fiend" to 2, "desecrated-saint" to 1, "wretched" to 1))
        assertEquals(emptyList(), errs("gluttony", "praetor" to 1, "hell-knight" to 2, "sin-eater" to 1, "pit-locust+eater-of-the-flesh" to 3, "pit-locust" to 1, "yoke-fiend" to 1))
        assertEquals(emptyList(), errs("wrath", "praetor+blind-rage" to 1, "pit-locust" to 5, "yoke-fiend" to 2, "hell-knight" to 3))
        assertEquals(emptyList(), errs("sloth", "sorcerer+charm-of-acedia" to 1, "praetor" to 1, "hell-knight+dispassionate-gaze+entropys-arrow" to 2, "hunter-left-hand-path" to 1))
    }

    @Test fun `Sin powers and Battlekit belong to their own warband`() {
        assertTrue(errs(null, "praetor+blind-rage" to 1).any { "Wrath" in it })
        assertTrue(errs("pride", "praetor+blind-rage+troop-flag-pride" to 1).any { "another variant" in it })
        assertTrue(errs(null, "sorcerer+black-heart" to 1).isEmpty(), "Black Heart is a general power")
        assertTrue(errs("sloth", "sorcerer+black-heart" to 1).isEmpty())
        assertTrue(errs("wrath", "praetor+lesser-mark-of-cain+locust-gait" to 1).any { "Locust Gait" in it }, "Locust Gait is for Hell Knights")
        assertTrue(errs(null, "praetor+glorious-light" to 1).any { "belongs to the" in it })
    }

    @Test fun `power slots, eligibility and limits follow the review`() {
        assertTrue(errs("wrath", "praetor+blind-rage+charge-of-hatred+undo-creation" to 1).any { "allowed" in it }, "a Praetor has 2 powers")
        assertTrue(errs("wrath", "praetor+blind-rage+charge-of-hatred" to 1).isEmpty())
        assertTrue(errs("sloth", "sorcerer+charm-of-acedia" to 1, "hell-knight+dispassionate-gaze+entropys-arrow+charm-of-acedia" to 1).any { "allowed" in it }, "a Witch Knight has 2, not 3")
        assertTrue(errs("sloth", "sorcerer" to 1, "praetor+dispassionate-gaze" to 1).any { "cannot take" in it }, "Dispassionate Gaze is for Hell Knights")
        assertTrue(errs("gluttony", "praetor" to 1, "pit-locust+eater-of-the-flesh+belly-of-the-beast" to 1).any { "allowed" in it }, "a Pit Locust has 1 power")
        assertTrue(errs(null, "praetor" to 1, "pit-locust+eater-of-the-flesh" to 1).isNotEmpty(), "Eater of the Flesh is for Gluttony")
        assertTrue(errs("lust", "sorcerer" to 1, "hell-knight+exquisite-pain" to 4).any { "limit 3" in it || "at most" in it })
        assertTrue(errs("pride", "praetor+troop-flag-pride+~pistol" to 1, "hell-knight+wounded-pride" to 1).isEmpty())
    }

    @Test fun `model limits and required models differ per Sin`() {
        assertTrue(errs("envy", "praetor" to 1, "hell-knight" to 2).any { "not allowed" in it }, "Envy has no Praetor")
        assertTrue(errs("envy", "hell-knight" to 1).any { "2-5" in it })
        assertTrue(errs("envy", "hell-knight" to 6).any { "at most 5" in it })
        assertTrue(errs("envy", "hell-knight" to 2, "desecrated-saint" to 3).any { "at most 2" in it })
        assertTrue(errs("sloth", "praetor" to 1).any { "exactly 1 Sorcerer" in it })
        assertTrue(errs("sloth", "sorcerer" to 1, "praetor" to 2).any { "at most 1" in it })
        assertTrue(errs("wrath", "praetor" to 1, "pit-locust" to 6).any { "at most 5" in it })
        assertTrue(errs("wrath", "praetor" to 1, "pit-locust" to 5).isEmpty())
        assertTrue(errs("gluttony", "praetor" to 1, "pit-locust" to 5).any { "at most 4" in it })
        assertTrue(errs("gluttony", "praetor" to 1, "hell-knight" to 3, "sin-eater" to 1).any { "together" in it })
        assertTrue(errs("greed", "praetor" to 1, "goetic-warlock" to 3).any { "at most 2" in it })
        assertTrue(errs(null, "praetor" to 1, "pit-locust" to 4).any { "at most 3" in it })
    }

    @Test fun `Gluttony fields up to 3 Sin Eaters, sharing the limit with Hell Knights (Court p32-33)`() {
        assertEquals(emptyList(), errs("gluttony", "praetor" to 1, "sin-eater" to 3))
        assertEquals(emptyList(), errs("gluttony", "praetor" to 1, "hell-knight" to 1, "sin-eater" to 2))
        assertTrue(errs("gluttony", "praetor" to 1, "sin-eater" to 4).isNotEmpty())
        assertTrue(errs("gluttony", "praetor" to 1, "hell-knight" to 2, "sin-eater" to 2).any { "together" in it })
        assertTrue(errs(null, "praetor" to 1, "sin-eater" to 2).any { "at most 1" in it })
        assertEquals(emptyList(), errs("gluttony", "praetor" to 1, "sin-eater+raining-blood" to 3))
        assertTrue(errs("gluttony", "praetor" to 1, "sin-eater+raining-blood+greedy-hearts" to 1).isNotEmpty())
    }

    @Test fun `Gluttony's Sin Eater casts the Goetic Spell it bought (Court p33)`() {
        val id = Variants.granted(Variants.byId("gluttony"), "sin-eater+raining-blood")
        val g = game(Triple(0, id, p(2, 2)), Triple(1, "yeoman", p(4, 2)))
        assertTrue(g.castOptions(g.models[0]).any { it.spell == "raining-blood" }, "${g.castOptions(g.models[0])}")
    }

    @Test fun `Glory is priced as the variant charges it, line by line (Court p33, p21)`() {
        fun glory(v: String?, key: String, others: Map<String, Int> = emptyMap()) = Rosters.marginalGlory(data, v, others, key)
        assertEquals(0, glory("gluttony", "sin-eater"))
        assertEquals(140, Rosters.marginalCost(data, "gluttony", emptyMap(), "sin-eater"))
        assertEquals(6, glory(null, "sin-eater"))
        assertEquals(5, glory("sloth", "hunter-left-hand-path"))
        assertEquals(0, glory("greed", "goetic-warlock"))
        assertEquals(4, glory("greed", "goetic-warlock", mapOf("goetic-warlock" to 1)))
        val r = Roster("t", mapOf("praetor" to 1, "goetic-warlock" to 2), 1500, "greed", 20)
        assertEquals(Rosters.gloryCost(data, r), Rosters.lineGlory(data, r).values.sum())
        assertEquals("Sin Eater", Rosters.displayName(data, "gluttony", "sin-eater"))
        assertEquals("Sin Eater (6 Glory)", Rosters.displayName(data, null, "sin-eater"))
    }

    @Test fun `leaving Gluttony takes the extra Sin Eaters and the power the new list has no slot for`() {
        val rep = Rosters.repairForVariant(data, Roster("t", mapOf("praetor" to 1, "sin-eater+raining-blood" to 3), 1500, "gluttony", 20), null)
        assertEquals(mapOf("praetor" to 1, "sin-eater" to 1), rep.roster.models)
        assertTrue(rep.removed.any { it.second == "raining-blood" })
        assertEquals(2, rep.dropped.size)
    }

    @Test fun `Lust does not need its Wretched outnumbered`() {
        assertTrue(errs(null, "praetor" to 1, "wretched" to 4).any { "outnumbered" in it })
        assertTrue(errs("lust", "praetor" to 1, "wretched" to 4).isEmpty())
        assertTrue(errs("wrath", "praetor" to 1, "wretched" to 4).any { "outnumbered" in it })
    }

    @Test fun `Pride must buy a Troop Flag and cannot use the plain one`() {
        assertTrue(errs("pride", "praetor" to 1).any { "Troop Flag" in it })
        assertTrue(errs("pride", "praetor+troop-flag" to 1).isNotEmpty())
        assertTrue(errs("pride", "praetor+troop-flag-pride" to 1, "hell-knight+troop-flag-pride" to 1).any { "limit 1" in it || "exactly 1" in it })
        assertEquals(10, data.rules.getValue("troop-flag-pride").cost)
    }

    @Test fun `Greed wants 50 ducats of Battlekit, 35 for a Yoke Fiend, and lifts the Reinforced Armour restriction`() {
        assertTrue(errs("greed", "praetor" to 1, "sorcerer" to 1).any { "at least 50" in it }, "a Sorcerer's standard kit costs 19")
        assertTrue(errs("greed", "praetor" to 1, "yoke-fiend" to 1).any { "at least 35" in it }, "p.20: a Yoke Fiend's Battlekit must cost at least 35")
        assertTrue(errs("greed", "sorcerer+reinforced-armour+~standard-armour+~sword-axe+great-sword-axe" to 1, "praetor" to 1).isEmpty())
        assertTrue(errs(null, "sorcerer+reinforced-armour+~standard-armour" to 1).isEmpty(), "a Sorcerer is ELITE")
        assertTrue(errs(null, "praetor" to 1, "yoke-fiend+reinforced-armour" to 1).any { "cannot take Reinforced Armour" in it }, "ELITE only in the standard warband")
        assertTrue(errs("greed", "praetor" to 1, "yoke-fiend+reinforced-armour+shotgun" to 1).isEmpty())
    }

    @Test fun `Sin Eater and Hunter prices change`() {
        val base = Rosters.cost(data, Roster("t", mapOf("praetor" to 1)))
        val withEater = Rosters.cost(data, Roster("t", mapOf("praetor" to 1, "sin-eater" to 1), 700, "gluttony"))
        assertEquals(base + 140, withEater, "a Sin Eater costs 140 ducats in Gluttony")
        assertEquals(6, Rosters.gloryCost(data, Roster("t", mapOf("sin-eater" to 1))), "6 Glory elsewhere")
        assertEquals(0, Rosters.gloryCost(data, Roster("t", mapOf("sin-eater" to 1), 700, "gluttony")))
        val hunter = Roster("t", mapOf("sorcerer" to 1, "hunter-left-hand-path" to 1), 700, "sloth")
        val kit = data.totalCost(data.model("hunter-left-hand-path")) - data.model("hunter-left-hand-path").baseCost
        assertEquals(Rosters.cost(data, Roster("t", mapOf("sorcerer" to 1))) + kit, Rosters.cost(data, hunter), "the Sloth Hunter itself costs no ducats, only its Battlekit")
        assertEquals(5, Rosters.gloryCost(data, hunter))
        val greed = Roster("t", mapOf("praetor" to 1, "goetic-warlock" to 2), 700, "greed")
        assertEquals(4, Rosters.gloryCost(data, greed), "only the first Warlock is paid in ducats")
        assertEquals(base + 100, Rosters.cost(data, greed))
    }

    @Test fun `Gluttony has no consumable Battlekit and no Chthonic Vessel`() {
        assertTrue(errs("gluttony", "praetor+chthonic-vessel" to 1).isNotEmpty())
        assertTrue(errs("gluttony", "praetor+incendiary-ammunition+pistol" to 1).isNotEmpty())
        assertTrue(errs("gluttony", "sorcerer+flower-of-lytos" to 1).isNotEmpty())
    }

    @Test fun `armouries differ per Sin`() {
        assertTrue(errs("lust", "sorcerer+flamethrower" to 1).isNotEmpty(), "Lust has no Flamethrower")
        assertTrue(errs("wrath", "praetor+fiendbound-gatling-gun" to 1).isNotEmpty(), "Wrath has no Gatling Gun")
        assertTrue(errs("wrath", "praetor" to 1, "hell-knight+heavy-flamethrower" to 3).isEmpty(), "Wrath allows 3 Heavy Flamethrowers")
        assertTrue(errs(null, "praetor" to 1, "hell-knight+heavy-flamethrower" to 3).any { "limit 1" in it })
        assertTrue(errs("sloth", "sorcerer" to 1, "praetor+~pistol+ophidian-rifle" to 1, "yoke-fiend+ophidian-rifle" to 1).isEmpty(), "Sloth's Ophidian Rifle is open to all")
        assertTrue(errs(null, "praetor" to 1, "yoke-fiend+ophidian-rifle" to 1).any { "cannot take" in it })
        assertTrue(errs("lust", "sorcerer" to 1, "yoke-fiend+torture-instrument+~trench-club" to 1).isEmpty(), "Torture Instrument is not DEMONIC only in Lust")
        assertTrue(errs("sloth", "sorcerer+shroud-of-balak" to 1).isEmpty())
        assertTrue(errs("sloth", "praetor+shroud-of-balak" to 1, "sorcerer" to 1).isNotEmpty(), "Shroud of Balak is for Sorcerers")
    }

    @Test fun `Envy borrows two pieces of other armouries for Hell Knights only`() {
        assertTrue(errs("envy", "hell-knight+jezzail" to 2, "hell-knight+gas-mask" to 1).isEmpty())
        assertTrue(errs("envy", "hell-knight+jezzail+medi-kit" to 2, "hell-knight+mountaineer-kit" to 1).any { "borrowed" in it })
        assertTrue(errs("envy", "hell-knight+jezzail+medi-kit" to 3).isEmpty())
        assertTrue(errs("envy", "hell-knight" to 2, "yoke-fiend+jezzail" to 1).any { "Hell Knights only" in it })
        assertTrue(errs("pride", "praetor+jezzail+troop-flag-pride" to 1).any { "another armoury" in it })
    }

    @Test fun `variant abilities are granted to the right models`() {
        val pride = Variants.byId("pride")
        assertTrue("superior" in data.model(Variants.granted(pride, "praetor")).abilities)
        assertTrue("prideful" in data.model(Variants.granted(pride, "yoke-fiend")).abilities)
        assertFalse("prideful" in data.model(Variants.granted(pride, "yoke-fiend+restraining-muzzle")).abilities, "a muzzled Yoke Fiend has no Sin ability")
        assertFalse("prideful" in data.model(Variants.granted(pride, "yoke-fiend-muzzled")).abilities)
        assertTrue("NEGATE FEAR" in data.model(Variants.granted(pride, "yoke-fiend")).keywords)
        val saint = data.model(Variants.granted(Variants.byId("lust"), "desecrated-saint"))
        assertTrue("penetrating-gaze" in saint.abilities && "aura-of-sin" !in saint.abilities)
        assertEquals(8, saint.move); assertEquals(2, saint.armour); assertTrue("FLYING" in saint.keywords)
        val locust = data.model(Variants.granted(Variants.byId("wrath"), "pit-locust"))
        assertTrue("insectile-stingers-fire" in locust.abilities && "insectile-stingers" !in locust.abilities && locust.weapons.isEmpty(), "p.36: FIRE replaces SHRAPNEL in the Insectile Stingers ability")
        val witch = data.model(Variants.granted(Variants.byId("sloth"), "hell-knight"))
        assertEquals(1, witch.ranged)
        val vassal = data.model("hell-knight+craven-vassalage-leviathan")
        assertEquals(50, vassal.baseMm); assertEquals(6, vassal.move); assertTrue("FLYING" in vassal.keywords)
    }

    @Test fun `a Sin warband does not have Mortal Suffering`() {
        val g = game(Triple(0, Variants.granted(Variants.byId("wrath"), "hell-knight"), p(2, 2)), Triple(1, "yuzbasi", p(20, 2)))
        assertTrue(g.sideHas(0, "exterminans-omnium"))
        assertFalse(g.sideHas(1, "exterminans-omnium"))
        val plain = game(Triple(0, "hell-knight", p(2, 2)), Triple(1, "yuzbasi", p(20, 2)))
        assertFalse(plain.sideHas(0, "exterminans-omnium"))
    }

    @Test fun `Superior and Non Pavebo give Sin Markers on Activation`() {
        val pride = Variants.byId("pride")
        val g = game(Triple(0, Variants.granted(pride, "sorcerer"), p(2, 2)), Triple(0, Variants.granted(pride, "wretched"), p(10, 2)), Triple(1, "yuzbasi", p(25, 2)))
        // Superior (+1) and Non Pavebo (+2: an ELITE model standing in the open)
        assertEquals(3, g.models[0].sin)
        val covered = Board(30, 5, List(150) { i -> if (i % 30 == 2 && i / 30 == 2) Terrain.COVER else Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, data.model(Variants.granted(pride, "hell-knight")), p(2, 2)), ModelState(1, 1, 1, data.model("yuzbasi"), p(25, 2)))
        val h = GameState(data, covered, models, 5, cache, ArrayList()); h.startTurn(SeededRng(1)); h.beginActivation(models[0])
        assertEquals(0, models[0].sin, "a model standing on cover is not exposed")
    }

    @Test fun `Saint auras reach the right models`() {
        fun saint(sin: String) = Variants.granted(Variants.byId(sin), "desecrated-saint")
        val wrath = game(Triple(0, saint("wrath"), p(2, 2)), Triple(0, "hell-knight", p(8, 2)), Triple(0, "hell-knight", p(12, 2)), Triple(1, "yuzbasi", p(25, 2)))
        assertEquals(1, wrath.wrathAura(wrath.models[1]), "within 8\"")
        assertEquals(1, wrath.wrathAura(wrath.models[0]), "the Saint itself")
        assertEquals(0, wrath.wrathAura(wrath.models[2]), "10\" away")
        val lust = game(Triple(0, saint("lust"), p(2, 2)), Triple(1, "yuzbasi", p(5, 2)), Triple(1, "janissary", p(12, 2)))
        assertTrue(lust.lustNegates(lust.models[1])); assertFalse(lust.lustNegates(lust.models[2]))
        val sloth = game(Triple(0, saint("sloth"), p(2, 2)), Triple(1, "yuzbasi", p(9, 2)), Triple(1, "janissary", p(12, 2)))
        assertTrue(sloth.slothAura(sloth.models[1])); assertFalse(sloth.slothAura(sloth.models[2]))
    }

    @Test fun `the Weregild Threshold falls each Turn`() {
        val g = game(Triple(0, "praetor", p(2, 2)), Triple(1, "yuzbasi", p(25, 2)))
        for ((turn, ducats) in listOf(1 to 100, 2 to 80, 3 to 60, 4 to 40, 5 to 40)) {
            g.turn = turn
            assertEquals(ducats, g.weregildThreshold(), "Turn $turn")
        }
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test fun `every Sin warband plays through whole games`() {
        val other = Warband("sultanate", listOf("yuzbasi", "janissary", "jabirean-alchemist", "azeb-flamer", "azeb-skirmisher", "brazen-bull"))
        val rosters = mapOf(
            "pride" to listOf("praetor+troop-flag-pride", "hell-knight", "yoke-fiend", "wretched", "desecrated-saint"),
            "greed" to listOf("praetor", "hell-knight+serpent-assault-gun", "yoke-fiend+reinforced-armour+shotgun", "wretched", "desecrated-saint", "goetic-warlock"),
            "lust" to listOf("sorcerer+exquisite-pain", "wretched", "wretched", "wretched", "yoke-fiend", "desecrated-saint"),
            "envy" to listOf("hell-knight", "hell-knight", "hell-knight+craven-vassalage-moloch", "yoke-fiend", "desecrated-saint"),
            "gluttony" to listOf("praetor", "hell-knight", "sin-eater", "pit-locust", "pit-locust", "yoke-fiend", "desecrated-saint"),
            "wrath" to listOf("praetor+blind-rage", "pit-locust", "pit-locust", "hell-knight", "yoke-fiend", "desecrated-saint"),
            "sloth" to listOf("sorcerer+charm-of-acedia", "hell-knight", "yoke-fiend", "hunter-left-hand-path", "desecrated-saint"),
        )
        for ((sin, keys) in rosters) {
            val v = Variants.byId(sin)
            val band = Warband(sin, keys.map { Variants.granted(v, it) })
            val r = Simulator.runBatch(data, band, other, 10, seed = 3, cache = cache)
            assertEquals(10, r.wins[0] + r.wins[1] + r.draws, sin)
        }
    }

    @Test fun `a Court roster saved with an aura token becomes a Sin variant`() {
        val old = Roster("old", mapOf("praetor" to 1, "desecrated-saint+aura-pride" to 1, "hell-knight+envious-eyes" to 1), 700, null)
        val back = Rosters.fromJson(Rosters.toJson(old)).single()
        assertEquals("pride", back.variant)
        assertEquals(setOf("praetor", "desecrated-saint", "hell-knight"), back.models.keys)
        val sultan = Roster("x", mapOf("yuzbasi" to 1), 700, null)
        assertEquals(sultan, Rosters.fromJson(Rosters.toJson(sultan)).single())
    }

    private fun sin(v: String, id: String) = Variants.granted(Variants.byId(v), id)

    @Test fun `Avaritian Audit - a Blood Marker beside a model worth the Weregild Threshold becomes a Sin Marker`() {
        fun table(att: String) = game(Triple(0, att, p(2, 2)), Triple(1, "brazen-bull", p(3, 2)), Triple(1, "yeoman", p(1, 2)))
        val g = table(sin("greed", "hell-knight")); val (by, rich, cheap) = g.models
        val before = by.sin
        g.addBlood(rich, 1, by)
        assertEquals(before + 1, by.sin); assertEquals(0, rich.blood)
        g.addBlood(cheap, 1, by)
        assertEquals(before + 1, by.sin, "a Yeoman is under the threshold"); assertEquals(1, cheap.blood)
        val h = table(sin("wrath", "hell-knight"))
        h.addBlood(h.models[1], 1, h.models[0])
        assertEquals(1, h.models[1].blood, "another Sin has no Avaritian Audit")
    }

    @Test fun `Potestas Negata - a kill places a Sin Marker on every other friendly DEMONIC model within 6 inches`() {
        fun strike(variant: String?, vararg dice: Int): List<Int> {
            val id = if (variant == null) "hell-knight" else sin(variant, "hell-knight")
            val g = game(Triple(0, id, p(2, 2)), Triple(1, "yeoman", p(3, 2)), Triple(0, id, p(2, 4)), Triple(0, id, p(14, 2)))
            g.models.forEach { it.sin = 0 }   // none to spend on the attack
            val before = g.models.map { it.sin }
            g.resolveAttack(g.models[0], g.fightWeapons(g.models[0]).first(), g.models[1], ScriptedRng(dice.toList() + List(40) { 1 }))
            return g.models.indices.map { g.models[it].sin - before[it] }
        }
        assertEquals(listOf(0, 0, 1, 0), strike("envy", *IntArray(12) { 6 }), "not the killer, not the friend 12 inches away")
        assertEquals(listOf(0, 0, 0, 0), strike("envy", 1, 1), "a miss takes nobody Down")
        assertEquals(listOf(0, 0, 0, 0), strike(null, *IntArray(12) { 6 }))
    }

    @Test fun `Omnia Devoranda - a Sin Marker for taking a model Down and one for the first Melee Attack at a Down model`() {
        val g = game(Triple(0, sin("gluttony", "hell-knight"), p(2, 2)), Triple(1, "yeoman", p(3, 2)))
        val (a, t) = g.models
        val sword = g.fightWeapons(a).first()
        a.sin = 0
        var before = a.sin
        g.resolveAttack(a, sword, t, ScriptedRng(listOf(6, 6, 6, 6, 4, 4) + List(40) { 1 }))
        assertEquals(Status.DOWN, t.status)
        assertEquals(before + 1, a.sin, "took it Down")
        a.sin = 0; before = 0
        g.resolveAttack(a, sword, t, ScriptedRng(List(40) { 1 }))
        assertEquals(before + 1, a.sin, "first Melee Attack at a Down model")
        g.resolveAttack(a, sword, t, ScriptedRng(List(40) { 1 }))
        assertEquals(before + 1, a.sin, "only the first each Activation")
    }

    @Test fun `Burning Shame - a retreat places a Blessing Marker on an enemy`() {
        fun retreat(att: String): Int {
            val g = game(Triple(0, att, p(5, 2)), Triple(1, "yuzbasi", p(6, 2)))
            g.apply(g.legalActions().filterIsInstance<Action.Retreat>().first(), ScriptedRng(List(60) { 1 }))
            return g.models[1].blessing
        }
        assertEquals(1, retreat(sin("pride", "hell-knight")))
        assertEquals(0, retreat("hell-knight"))
    }

    @Test fun `Sin Eaters and Goetic Warlocks join the Court as ELITE members of Gluttony and Greed`() {
        for ((v, id, rule) in listOf(Triple("gluttony", "sin-eater", "sin-eater-glutton"), Triple("greed", "goetic-warlock", "warlock-of-greed"))) {
            val m = data.model(Variants.granted(Variants.byId(v), id))
            assertTrue(rule in m.abilities, "$id: ${m.abilities}")
            // MERCENARY is replaced by THE COURT, ELITE and LIMITED POTENTIAL (Court p.33, p.21); the Battlekit stays INNATE
            assertTrue("ELITE" in m.keywords && "THE COURT" in m.keywords, "$id: ${m.keywords}")
            assertFalse("MERCENARY" in m.keywords, "$id: ${m.keywords}")
            assertFalse("THE COURT" in data.model(id).keywords, id)
            assertTrue(Rosters.fullyFixed(m), id)
            assertEquals(data.totalCost(data.model(id)), data.totalCost(m), id)
        }
        val power = data.model("goetic-warlock+warlock-of-greed+greedy-hearts")
        assertEquals(data.totalCost(data.model("goetic-warlock+greedy-hearts")), data.totalCost(power))
        assertEquals(emptyList(), errs("greed", "praetor" to 1, "goetic-warlock" to 1))
        assertEquals(emptyList(), errs("greed", "praetor" to 1, "goetic-warlock+greedy-hearts" to 1))
        assertEquals(emptyList(), errs("gluttony", "praetor" to 1, "sin-eater" to 1))
    }

    @Test fun `a Sin Eater of Gluttony and a Warlock of Greed count as Court against Terrifying - a hired Sin Eater does not (Black Grail p6)`() {
        fun terror(id: String): Int {
            fun dice(enemy: String) = game(Triple(0, id, p(3, 2)), Triple(1, enemy, p(20, 2))).moraleDice(0)
            return dice("plague-knight") - dice("heretic-trooper")
        }
        assertEquals(0, terror("sin-eater+sin-eater-glutton"))
        assertEquals(0, terror("goetic-warlock+warlock-of-greed"))
        assertEquals(-1, terror("sin-eater"))
    }
}
