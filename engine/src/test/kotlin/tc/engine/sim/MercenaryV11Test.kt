package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.Resolver
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Mercenaries Compendium v1.1 (p.5 and the entries): Scripture Guardian, Sin Eater, Goetic Warlock, Combat Biologist (Vivisector). */
class MercenaryV11Test {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun errs(vararg m: Pair<String, Int>, glory: Int = 20) =
        Rosters.validate(data, Roster("t", mapOf(*m), 1500, null, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private val log = ArrayList<String>()
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        log.clear()
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    // ---- M1 the Scripture Guardian is a GOLEM ----------------------------------------------------------------------------------------------
    @Test fun `the Guardian has GOLEM, NEGATE FEAR, NEGATE GAS and NEGATE SHRAPNEL`() {
        for (id in listOf("scripture-guardian", "scripture-guardian-sultanate", "scripture-guardian-antioch")) {
            val d = data.model(id)
            assertTrue(d.keywords.containsAll(listOf("GOLEM", "NEGATE FEAR", "NEGATE GAS", "NEGATE SHRAPNEL")), "$id ${d.keywords}")
            assertTrue("negate-fear" in d.abilities, id)
            assertFalse("TOUGH" in d.keywords || "tough" in d.abilities, "a GOLEM has no TOUGH")
        }
    }

    @Test fun `the side of a GOLEM cannot remove its Blood Markers, Disturbing Presence says its own name`() {
        val g = game(Triple(0, "scripture-guardian", p(5, 2)), Triple(1, "azeb-skirmisher", p(20, 2)), Triple(0, "goetic-warlock", p(6, 2)))
        assertEquals("GOLEM", g.markerLock(g.models[0]))
        assertTrue(g.presenceBlocks(g.models[0]))
        assertNull(g.markerLock(g.models[1]))
        val h = game(Triple(1, "azeb-skirmisher", p(6, 2)), Triple(0, "goetic-warlock", p(5, 2)))
        assertEquals("Disturbing Presence", h.markerLock(h.models[0]))
    }

    // ---- M2 the Guardian chooses its melee weapons -----------------------------------------------------------------------------------------
    @Test fun `a plain Guardian starts with Sword-Axe and Trench Club and can swap them`() {
        val plain = data.model(Rosters.bareKey(data, "scripture-guardian"))
        assertEquals(listOf("sword-axe", "trench-club", "vengeful-scripture"), plain.weapons)
        assertEquals(emptyList(), errs("praetor" to 1, "scripture-guardian" to 1))
        // one 2-Handed weapon instead (bought at its normal price)
        val two = "scripture-guardian+great-sword-axe+~sword-axe+~trench-club"
        assertEquals(emptyList(), errs("praetor" to 1, two to 1))
        assertEquals(data.totalCost(data.model(two)), 12)
        assertEquals(setOf("great-sword-axe", "vengeful-scripture"), data.model(two).weapons.toSet())
    }

    @Test fun `the Guardian takes melee weapons only, two 1-Handed or one 2-Handed, within limits and restrictions`() {
        assertTrue(errs("praetor" to 1, "scripture-guardian+pistol" to 1).isNotEmpty(), "no ranged weapon")
        assertTrue(errs("praetor" to 1, "scripture-guardian+great-sword-axe" to 1).isNotEmpty(), "three weapons: too many hands")
        assertTrue(errs("praetor" to 1, "scripture-guardian+~sword-axe+~trench-club" to 1).any { "Melee Weapon" in it }, "needs a weapon")
        assertTrue(errs("praetor" to 1, "scripture-guardian+torture-instrument+~sword-axe+~trench-club" to 1).any { "DEMONIC" in it || "restricted" in it }, "ELITE/DEMONIC restrictions hold")
        assertNotNull(Rosters.guardianBan(data, data.model("scripture-guardian"), "pistol"))
        assertNull(Rosters.guardianBan(data, data.model("scripture-guardian"), "great-hammer-maul"))
        assertNull(Rosters.guardianBan(data, data.model("scripture-guardian"), "vengeful-scripture"), "its Scripture is INNATE")
    }

    @Test fun `the other Mercenaries keep their whole kit INNATE`() {
        for (id in listOf("sin-eater", "goetic-warlock")) assertTrue(Rosters.fullyFixed(data.models.getValue(id)), id)
        assertFalse(Rosters.fullyFixed(data.models.getValue("scripture-guardian")))
        assertTrue(Rosters.isInnate(data, data.models.getValue("scripture-guardian"), "vengeful-scripture"))
        assertFalse(Rosters.isInnate(data, data.models.getValue("scripture-guardian"), "sword-axe"))
    }

    @Test fun `Mercenaries carry the Armour and Helmets their entries always have, at the printed Armour and price (pp8-14)`() {
        // "always has" (Goetic Warlock p.13, Sin Eater p.14, Scripture Guardian p.12, Combat Biologist p.9, Observer p.10); the Injury Modifier of a
        // Mercenary's Armour is in its profile (p.5), so the item carries it now and the printed Armour Characteristic is unchanged
        val kit = mapOf(
            "goetic-warlock" to (listOf("reinforced-armour") to 2), "sin-eater" to (listOf("reinforced-armour", "combat-helmet") to 2),
            "scripture-guardian" to (listOf("reinforced-armour", "combat-helmet") to 2), "scripture-guardian-antioch" to (listOf("reinforced-armour", "combat-helmet") to 2),
            "scripture-guardian-sultanate" to (listOf("reinforced-armour", "combat-helmet") to 2),
            "combat-biologist-antioch" to (listOf("standard-armour") to 1), "combat-biologist-sultanate" to (listOf("standard-armour") to 1),
            "observer" to (listOf("standard-armour") to 1),
        )
        for ((id, v) in kit) {
            val (items, armour) = v
            val bare = Rosters.bareKey(data, id)
            assertTrue(data.model(bare).gear.containsAll(items), "$id: ${data.model(bare).gear}")
            items.forEach { assertTrue(Rosters.isInnate(data, data.models.getValue(id), it), "$id $it stays on") }
            assertEquals(armour, Resolver.armourOf(data, bare), "$id Armour -$armour")
        }
        // the Guardian still pays only its Glory and the Melee Weapons it buys: nothing for its fixed Armour, Helmet and Scripture
        val g = data.model(Rosters.bareKey(data, "scripture-guardian"))
        assertEquals(g.weapons.filter { it != "vengeful-scripture" }.sumOf { data.weapon(it).cost }, data.totalCost(g))
        assertEquals(7, data.gloryCost(g))
        assertEquals(0, data.totalCost(data.model("sin-eater")))
        assertEquals(emptyList(), errs("praetor" to 1, "scripture-guardian" to 1, "sin-eater" to 1))
    }

    // ---- M4 Necrotic Gaze is a Ranged Attack -------------------------------------------------------------------------------------------------
    @Test fun `Necrotic Gaze takes the long-range penalty beyond 12 inches`() {
        val near = game(Triple(0, "goetic-warlock", p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
        assertEquals(0, near.gazeMod(near.models[0], near.models[1]))
        val far = game(Triple(0, "goetic-warlock", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        assertEquals(-1, far.gazeMod(far.models[0], far.models[1]))
    }

    // ---- M5-M7 Sin Eater -------------------------------------------------------------------------------------------------------------------
    private fun devoured(extra: List<Triple<Int, String, Pos>> = emptyList()): GameState {
        for (seed in 1..200) {
            val g = game(Triple(0, "sin-eater", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)), Triple(1, "janissary", p(20, 2)), *extra.toTypedArray())
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "devour-the-guilty" }, SeededRng(seed.toLong()))
            if (g.models[0].devoured != null) return g
        }
        error("never devoured")
    }

    @Test fun `Purge needs no roll and the purged model cannot be devoured again in that Activation`() {
        val g = devoured()
        g.endActivation(); g.startTurn(SeededRng(2)); g.beginActivation(g.models[0])
        val rolls = ArrayList<RollEvent>(); g.rollListener = { rolls += it }
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "purge" }, SeededRng(1))
        assertNull(g.models[0].devoured, "released at once, whatever the dice")
        assertTrue(rolls.none { "PURGE" in it.title }, "no Success Roll")
        assertEquals(Status.DOWN, g.models[1].status)
        assertTrue(g.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "devour-the-guilty" && it.targetId == 1 }, "not the model it just purged")
    }

    @Test fun `with no room Purge is not offered and the devoured model stays inside`() {
        val g = devoured(listOf(Triple(1, "azeb-skirmisher", p(4, 2)), Triple(1, "azeb-skirmisher", p(4, 1)), Triple(1, "azeb-skirmisher", p(5, 1)),
            Triple(1, "azeb-skirmisher", p(6, 1)), Triple(1, "azeb-skirmisher", p(4, 3)), Triple(1, "azeb-skirmisher", p(5, 3)), Triple(1, "azeb-skirmisher", p(6, 3)), Triple(1, "azeb-skirmisher", p(6, 2))))
        g.endActivation(); g.startTurn(SeededRng(2)); g.beginActivation(g.models[0])
        val purge = g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "purge" }
        if (purge != null) g.apply(purge, SeededRng(1))
        assertNotNull(g.models[0].devoured, "nowhere to land: it stays inside, it is not taken Out of Action")
        assertTrue(g.models[1].alive)
    }

    @Test fun `Hunger for Sin never takes the Sin Eater past 6 Sin Markers`() {
        val g = devoured()
        g.models[0].sin = 5
        g.endActivation(); g.startTurn(SeededRng(2)); g.beginActivation(g.models[0])
        assertEquals(6, g.models[0].sin)
    }

    @Test fun `Blood and Sin Markers on the devoured model pay for Goetic Spells`() {
        val g = devoured(listOf(Triple(0, "sorcerer", p(25, 2))))
        val eaten = g.models[1]
        eaten.blood = 2; eaten.sin = 1
        val before = g.spellBlood(0)
        assertEquals(eaten.blood + eaten.sin + g.models[0].sin + g.models[3].sin, before, "its Blood and Sin Markers count")
        g.endActivation(); g.beginActivation(g.models[3])
        val cast = g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "burning-inferno" && it.cost == 3 && it.targetId == 2 } ?: error("a 3-marker Burning Inferno should be affordable with the devoured model's markers")
        g.apply(cast, SeededRng(1))
        assertEquals(0, eaten.blood + eaten.sin, "its 3 markers were what paid (the Sorcerer may gain a Sin Marker from Mortal Suffering afterwards)")
    }

    // ---- M8 Barbed Embrace, M9 Flaying Iron Claws ------------------------------------------------------------------------------------------
    @Test fun `Barbed Embrace works even while the Goetic Warlock is Down`() {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 1, 0, data.model("azeb-skirmisher"), p(6, 2)), ModelState(1, 0, 1, data.model("goetic-warlock"), p(5, 2)))
        val g = GameState(data, b, ms, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); ms[1].status = Status.DOWN
        g.beginActivation(ms[0])
        assertEquals(1, ms[1].sin, "the Blood Marker was placed by the Warlock (Mortal Suffering turns it into its Sin Marker)")
    }

    @Test fun `Flaying Iron Claws is a 2-Handed weapon with the right name`() {
        val w = data.weapon("flaying-iron-claws")
        assertEquals(2, w.hands); assertEquals("Flaying Iron Claws", w.name)
        assertTrue("flaying-iron-claws" in data.model("goetic-warlock").weapons)
    }

    // ---- the new Mercenaries -----------------------------------------------------------------------------------------------------------------
    @Test fun `the Anti-Tank Hunter, Combat Biologist and Observer exist with their Glory prices and no ducat cost`() {
        val glory = mapOf("communicant-anti-tank-hunter" to 5, "combat-biologist-antioch" to 3, "combat-biologist-sultanate" to 3, "observer" to 5)
        for ((id, g) in glory) { val d = data.model(id); assertEquals(g, data.gloryCost(d), id); assertEquals(0, data.totalCost(d), "$id: the kit is part of the Glory price"); assertEquals(1, d.max, id) }
        assertEquals("New Antioch", data.model("combat-biologist-antioch").faction)
        assertEquals("Sultanate", data.model("combat-biologist-sultanate").faction)
        assertEquals(emptyList(), errs("lieutenant" to 1, "communicant-anti-tank-hunter" to 1, "observer" to 1))
        assertEquals(emptyList(), errs("lieutenant" to 1, "combat-biologist-antioch" to 1))
        assertEquals(emptyList(), errs("yuzbasi" to 1, "combat-biologist-sultanate" to 1, "janissary" to 1))
        assertTrue(errs("lieutenant" to 1, "communicant-anti-tank-hunter" to 2).any { "at most 1" in it })
    }

    @Test fun `the Anti-Tank Hunter is STRONG TOUGH with REGENERATE 1 and an Anti-Materiel Rifle`() {
        val d = data.model("communicant-anti-tank-hunter")
        assertTrue(d.keywords.containsAll(listOf("MERCENARY", "REGENERATE 1", "STRONG", "TOUGH")))
        val rifle = data.weapon("anti-materiel-rifle")
        assertEquals(36, rifle.range)
        assertTrue(rifle.effects.any { it.stat.name == "IGNORE_ARMOUR" } && rifle.effects.any { it.stat.name == "INJ_DICE" && it.amount == 1 })
        assertTrue("CLEAVE 2" in data.weapon("iron-fists").tags, "Iron Fists attack with CLEAVE 2")
        val g = game(Triple(0, "communicant-anti-tank-hunter", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        assertTrue(g.legalActions().filterIsInstance<Action.Shoot>().any { it.weaponId == "anti-materiel-rifle" })
    }

    @Test fun `Temporal Fugue takes 1 DICE off every attack against the Observer`() {
        val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "observer", p(6, 2)), Triple(1, "yeoman", p(7, 2)))
        val jez = data.weapon("jezzail")
        val onObserver = tc.engine.rules.Resolver.resolve(data, g.attackContext(g.models[0], jez, g.models[1])).spec.hitNet
        val onYeoman = tc.engine.rules.Resolver.resolve(data, g.attackContext(g.models[0], jez, g.models[2])).spec.hitNet
        assertEquals(onYeoman - 1, onObserver)
    }

    @Test fun `Prize Specimens gives the Combat Biologist a Blessing Marker for a DEMONIC model taken out in melee`() {
        var got = false
        for (seed in 1L..400L) {
            val g = game(Triple(0, "combat-biologist-antioch", p(5, 2)), Triple(1, "sorcerer", p(6, 2)))
            g.models[1].blood = 5; g.models[1].status = Status.DOWN
            val fight = g.legalActions().filterIsInstance<Action.Fight>().firstOrNull() ?: continue
            g.apply(fight, SeededRng(seed))
            if (g.models[1].status == Status.OUT) { assertEquals(1, g.models[0].blessing, "Blessing Marker"); got = true; break }
        }
        assertTrue(got, "a run took the Sorcerer out of action")
    }

    // ---- Combat Biologist: Vivisector, Pain Amplifier ------------------------------------------------------------------
    @Test fun `Pain Amplifier lowers the Critical threshold by one per Blood Marker on the target`() {
        val g = game(Triple(0, "combat-biologist-antioch", p(2, 2)), Triple(1, "lieutenant", p(3, 2)))
        val w = g.fightWeapons(g.models[0]).first { it.id == "vivisector" }
        assertEquals(12, Resolver.resolve(data, g.attackContext(g.models[0], w, g.models[1])).spec.critAt)
        g.models[1].blood = 3
        assertEquals(9, Resolver.resolve(data, g.attackContext(g.models[0], w, g.models[1])).spec.critAt)
        g.models[1].blood = 9
        assertEquals(7, Resolver.resolve(data, g.attackContext(g.models[0], w, g.models[1])).spec.critAt, "a Critical never needs less than a Success")
    }

    // ---- Combat Biologist: Vivisector, Inflict Pain ----------------------------------------------------------------------------------------------------------------
    @Test fun `a Vivisector Critical drives a small survivor back`() {
        val g = game(Triple(0, "combat-biologist-antioch", p(2, 2)), Triple(1, "lieutenant", p(3, 2)))
        // the three hit dice only: a target left Down cannot be moved (Rulebook p.11, SIM-29)
        g.apply(Action.Fight(1, "vivisector"), ScriptedRng(List(3) { 6 } + List(40) { 1 }))
        assertTrue(log.any { it.contains("Inflict Pain") }, log.joinToString(" | "))
        assertEquals(p(4, 2), g.models[1].pos, "D3 of 1 inch straight away from the attacker")
    }

    @Test fun `Inflict Pain needs a Critical Success`() {
        val g = game(Triple(0, "combat-biologist-antioch", p(2, 2)), Triple(1, "lieutenant", p(3, 2)))
        g.apply(Action.Fight(1, "vivisector"), ScriptedRng(List(5) { 4 } + List(40) { 1 }))
        assertFalse(log.any { it.contains("Inflict Pain") })
        assertEquals(p(3, 2), g.models[1].pos)
    }

    // ---- Abilities printed as equipment, and the reverse (cross-faction check of 2026-12-10, docs/mercenaries-audit-v1.1.md)
    @Test fun `Iron Fists is an attack without a Melee Weapon, so a Mercurial Blade cannot borrow from it (p8 and Court p31)`() {
        assertTrue("ABILITY-ATTACK" in data.weapon("iron-fists").tags)
        val g = game(Triple(0, "hell-knight+lying-knife", p(2, 2)), Triple(1, "communicant-anti-tank-hunter", p(3, 2)))
        assertTrue(g.borrowableWeapons(g.models[1]).isEmpty(), "\"even though it does not have a Melee Weapon\"")
        assertTrue(g.meleeWeapons(g.models[1]).any { it.id == "iron-fists" }, "the Communicant still attacks with its fists")
        assertEquals(2, g.cleaveCount(data.weapon("iron-fists"), g.models[1]), "with CLEAVE 2")
    }
}
