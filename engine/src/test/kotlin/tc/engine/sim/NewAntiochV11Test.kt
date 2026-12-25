package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variants
import tc.engine.rules.AttackContext
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Corrections from the audit of the V1.1 Principality of New Antioch Compendium (docs/new-antioch-audit-v1.1.md). */
class NewAntiochV11Test {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun errs(variant: String?, vararg m: Pair<String, Int>, budget: Int = 1500, glory: Int = 0) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, MutableList(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    // ---- Armoury Table (p.7)

    @Test fun `Automatic Shotgun and Submachine Gun have a Bayonet Lug`() {
        for (w in listOf("automatic-shotgun", "submachine-gun")) {
            assertTrue("BAYONET LUG" in data.weapons.getValue(w).tags, w)
            assertEquals(emptyList(), errs(null, "lieutenant+$w+bayonet+~pistol+~sword-axe" to 1), w)
        }
        // the Heavy Shotgun has none
        assertTrue(errs(null, "lieutenant+heavy-shotgun+bayonet+~pistol+~sword-axe" to 1).any { "Bayonet" in it })
    }

    @Test fun `the Heavy Ballistic Shield has no limit of its own`() {
        // Machine Armour is Limit 1 excluding Mechanized Heavy Infantry; the shield only needs Machine Armour
        val mech = "mech-infantry+~reinforced-armour+machine-armour+heavy-ballistic-shield+~pistol+~trench-club"
        assertEquals(emptyList(), errs(null, "lieutenant" to 1, mech to 3))
    }

    // ---- Kingdom of Alba: Highland Strength and Reiver Legacy (p.18)

    @Test fun `Alba Shock Troopers have Reiver Legacy in place of Assault Drill and are not STRONG`() {
        val st = data.model(Variants.granted(Variants.byId("alba"), "shock-trooper"))
        assertTrue("reiver-legacy" in st.abilities && "assault-drill" !in st.abilities)
        assertFalse("STRONG" in st.keywords)
        assertTrue("STRONG" in data.model(Variants.granted(Variants.byId("alba"), "lieutenant")).keywords)
    }

    @Test fun `Reiver Legacy lets a Shock Trooper use a Lochaber Axe one-handed with a Shield`() {
        val kit = "shock-trooper+lochaber-axe+~sword-axe+trench-shield"
        assertEquals(emptyList(), errs("alba", "lieutenant" to 1, kit to 1))
        // a STRONG Lieutenant cannot: the Lochaber Axe is CUMBERSOME, which only bars STRONG from the one-handed grip, and it is not a Shield Combo weapon
        assertTrue(errs("alba", "lieutenant+lochaber-axe+~sword-axe+trench-shield" to 1).isNotEmpty())
        // only one 2-Handed Melee Weapon counts as 1-Handed
        assertTrue(errs("alba", "lieutenant" to 1, "shock-trooper+lochaber-axe+great-sword-axe+~sword-axe" to 1).isNotEmpty())
    }

    @Test fun `Reiver Legacy ignores the HEAVY effect of one melee weapon`() {
        val g = game(Triple(0, Variants.granted(Variants.byId("alba"), "shock-trooper") + "+lochaber-axe", p(5, 2)), Triple(1, "yeoman", p(25, 2)))
        val m = g.model(0)
        assertTrue(g.heavyIgnored(m, data.weapons.getValue("lochaber-axe")))
        assertFalse(g.noChargeBonus(m))
    }

    // ---- Expeditionary Forces of Abyssinia (pp.14-15)

    @Test fun `a Shotel ignores the injury modifier of the target's Shield but not its armour`() {
        fun injMod(weapon: String, attacker: String) = Resolver.resolve(data, AttackContext(attacker, weapon, "yeoman+trench-shield", enforceLoadout = false)).spec.injMod
        val shotel = injMod("shotel", "lieutenant+shotel")
        val sword = injMod("sword-axe", "lieutenant")
        assertTrue(shotel > sword, "Shotel $shotel against a Shield, Sword/Axe $sword")
        assertEquals(0, shotel, "no -INJURY MODIFIER from the Shield")
        assertEquals(-1, sword, "the Shield's -1 applies to an ordinary sword")
        val armoured = Resolver.resolve(data, AttackContext("lieutenant+shotel", "shotel", "yeoman+standard-armour", enforceLoadout = false)).spec.injMod
        val bare = Resolver.resolve(data, AttackContext("lieutenant+shotel", "shotel", "yeoman", enforceLoadout = false)).spec.injMod
        assertTrue(armoured < bare, "armour still counts against a Shotel")
    }

    @Test fun `a Tabot earns a Blessing Marker when an ACTION removes Blood Markers from a friend`() {
        val g = game(Triple(0, "holy-warrior+tabot", p(5, 2)), Triple(0, "yeoman", p(7, 2)), Triple(1, "yeoman", p(25, 2)))
        val holy = g.model(0); val friend = g.model(1)
        friend.blood = 3
        val before = holy.blessing
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "arise-and-be-healed" && it.targetId == friend.id }, ScriptedRng(List(80) { 6 }))
        assertTrue(friend.blood < 3)
        assertEquals(before + 1, holy.blessing)
    }

    @Test fun `a Holy Warrior replaces God is With Us with Blessed Psalm and Arise and be Healed`() {
        val h = data.model("holy-warrior")
        assertFalse("god-is-with-us" in h.abilities)
        assertTrue("blessed-psalm" in h.abilities && "arise-and-be-healed" in h.abilities && "onward-christian-soldiers" in h.abilities)
        assertTrue("god-is-with-us" in data.model("trench-cleric").abilities)
    }

    @Test fun `a model without a Tabot gains nothing from healing`() {
        val g = game(Triple(0, "holy-warrior", p(5, 2)), Triple(0, "yeoman", p(7, 2)), Triple(1, "yeoman", p(25, 2)))
        val holy = g.model(0); val friend = g.model(1)
        friend.blood = 3
        val before = holy.blessing
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "arise-and-be-healed" && it.targetId == friend.id }, ScriptedRng(List(80) { 6 }))
        assertEquals(before, holy.blessing)
    }

    @Test fun `Flanking models deploy after the others and before Infiltrators, along an edge 8 inches from enemies`() {
        val g = Simulator.newGameUndeployed(data, cache,
            Warband("a", listOf("lieutenant", "yeoman", "yeoman+flanking", "yeoman+trench-mole")), Warband("b", listOf("lieutenant", "yeoman", "yeoman")), true, Scenario.SKIRMISH, ArrayList())
        val order = Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        val flank = g.models.first { "flanking" in it.def.abilities }
        val mole = g.models.first { "INFILTRATOR" in it.def.keywords }
        val iFlank = order.indexOfFirst { it.startsWith(g.name(flank) + " deployed") }
        val iMole = order.indexOfFirst { it.startsWith(g.name(mole) + " deployed") }
        val lastPlain = order.indexOfLast { l -> g.models.any { m -> m !== flank && m !== mole && l.startsWith(g.name(m) + " deployed") } }
        assertTrue(lastPlain < iFlank && iFlank < iMole, "order: $order")
        assertEquals(emptyList(), g.invariantViolations())
    }

    @Test fun `the cells a Flanking model may take are its zone and the battlefield edge at least 8 inches from enemies`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("yeoman+flanking")), Warband("b", listOf("yeoman")), true, Scenario.SKIRMISH, ArrayList())
        val flank = g.models.first { it.side == 0 }; val foe = g.models.first { it.side == 1 }
        foe.pos = p(g.board.width - 2, g.board.height / 2); g.deployedModels += foe
        val cells = Deployment.allowedCells(g, flank)
        val b = g.board
        // SCENARIOS-11: the zone and the edge lie inside the rim
        assertTrue(cells.any { it.x >= b.fieldLeft + b.zoneDepth && (it.y == 0 || it.y == b.height - 1) }, "an edge cell outside the zone")
        assertTrue(cells.all { c -> c.x < b.fieldLeft + b.zoneDepth || (b.atEdge(c) && maxOf(Math.abs(c.x - foe.pos.x), Math.abs(c.y - foe.pos.y)) >= 8) })
        assertTrue(cells.none { b.isRim(it) })
    }

    // ---- Papal States (p.16)

    @Test fun `the Crucifix taken at creation is free and a second one costs its 3 Glory`() {
        val one = mapOf("trench-cleric+supreme-pontiffs-crucifix" to 1, "yeoman" to 1)
        assertEquals(0, Rosters.gloryCost(data, Roster("t", one, 700, "papal")))
        assertEquals(3, data.rules.getValue("supreme-pontiffs-crucifix").glory)
    }

    // ---- Éire Rangers (p.17)

    @Test fun `no Blood Markers are ever placed on a Berserker`() {
        val g = game(Triple(0, "lieutenant", p(5, 2)), Triple(1, "lieutenant+berserker+~standard-armour", p(25, 2)), Triple(1, "lieutenant", p(26, 2)))
        val berserker = g.model(1); val other = g.model(2)
        g.addBlood(berserker, 2); g.addBlood(other, 2)
        assertEquals(0, berserker.blood)
        assertEquals(2, other.blood)
    }

    // ---- Abilities printed as equipment, and the reverse (cross-faction check of 2026-12-10, docs/new-antioch-audit-v1.1.md)
    @Test fun `only Yeomen can be upgraded to Trench Moles (p11)`() {
        assertTrue(errs(null, "lieutenant" to 1, "yeoman+trench-mole" to 2).isEmpty())
        assertTrue(errs(null, "lieutenant" to 1, "shock-trooper+trench-mole" to 1).any { "cannot take" in it }, "a Shock Trooper is not a Yeoman")
        assertTrue(errs(null, "lieutenant+trench-mole" to 1).any { "cannot take" in it }, "nor is the Lieutenant")
        assertEquals(46, data.totalCost(data.model("yeoman+trench-mole")), "30 + Bolt-Action Rifle 5 + Trench Knife 1 + Trench Mole 10")
        assertTrue("POWER" in data.rule("trench-mole").tags && "EQUIPMENT" !in data.rule("trench-mole").tags, "an ability, not Battlekit")
    }

    @Test fun `Standfast - Machine Armour treats a Down result as a Minor Hit (p8)`() {
        fun struck(kit: String): ModelState {
            val g = bench(at(0, "yeoman+sword-axe", 5), at(1, "mech-infantry$kit", 6))
            g.hit("sword-axe", 4, 4, 5, 6)
            return g.models[1]
        }
        assertEquals(Status.ACTIVE, struck("+machine-armour").status)
        assertTrue(struck("+machine-armour").blood > 0)
    }

    @Test fun `Ballistic Box Armour - one INJURY DICE less against SHRAPNEL, though NEGATE SHRAPNEL is already there (p12)`() {
        fun log(weapon: String, kit: String): String {
            val g = bench(at(0, "lieutenant+$weapon", 5), at(1, "combat-engineer$kit", 8))
            g.hit(weapon, 4, 4)
            return g.log!!.joinToString("\n")
        }
        assertTrue("Ballistic Box" in log("alaybozan", "+engineer-body-armour"))
        assertFalse("Ballistic Box" in log("bolt-action-rifle", "+engineer-body-armour"))
        assertFalse("Ballistic Box" in bench(at(0, "lieutenant+alaybozan", 5), at(1, "yeoman", 8)).let { it.hit("alaybozan", 4, 4); it.log!!.joinToString() })
    }

    @Test fun `Aim ACTION - the Sniper Priest takes it before a shot, and a Success adds +2 DICE (p10)`() {
        val g = bench(at(0, "sniper-priest+sniper-rifle", 2), at(1, "lieutenant", 25))
        val legal = g.casts("aim") + g.legalActions().filterIsInstance<Action.Shoot>() + Action.End
        val pick = HeuristicAi(Personality.BALANCED).pickAction(g, legal, SeededRng(1))
        assertTrue(pick is Action.Cast && pick.spell == "aim", "$pick")
        fun net() = g.attackContext(g.models[0], data.weapon("sniper-rifle"), g.models[1])
        val before = g.cache.get(net()).first.spec.hitNet
        g.apply(g.casts("aim").single(), ScriptedRng(listOf(6, 6, 6, 6)))
        assertEquals(before + 2, g.cache.get(net()).first.spec.hitNet)
        assertTrue(g.explainTest(g.models[0], "RISKY AIM").toString().contains("Aim"))
    }

    @Test fun `Expert Medic - +2 DICE on the Combat Medic's Treat Risky Success Roll (p13)`() {
        fun dice(key: String): String = bench(at(0, key, 5), at(1, "yeoman", 30)).let { it.explainTest(it.models[0], "RISKY TREAT").toString() }
        assertTrue("Expert Medic" in dice("combat-medic+medi-kit"))
        assertFalse("Expert Medic" in dice("lieutenant+medi-kit"))
    }

    @Test fun `Blessed Psalm - the Holy Warrior passes one Blessing Marker to a friend (p14)`() {
        val g = bench(at(0, "holy-warrior+blessed-psalm", 5), at(0, "yeoman", 8), at(1, "yeoman", 30), activate = false)
        g.models[0].blessing = 2; g.beginActivation(g.models[0])
        val before = g.models[1].blessing
        g.apply(g.casts("blessed-psalm").first { it.targetId == 1 }, ScriptedRng(List(8) { 6 }))
        assertEquals(1, g.models[0].blessing); assertEquals(before + 1, g.models[1].blessing)
        g.models[0].blessing = 0
        assertTrue(g.casts("blessed-psalm").isEmpty(), "no Marker to give")
    }

    @Test fun `Bypass Shield - a Shotel ignores what a Shield takes from the Injury Roll (p15)`() {
        val bare = odds("yeoman", "shotel", "praetor")
        val shielded = odds("yeoman", "shotel", "praetor+trench-shield")
        assertEquals(bare.injMod, shielded.injMod)
        assertEquals(odds("yeoman", "sword-axe", "praetor").injMod - 1, odds("yeoman", "sword-axe", "praetor+trench-shield").injMod)
    }

    @Test fun `Healing Waters - Holy Water of Lalibela adds +1 DICE to the bearer's Risky Success Rolls (p15)`() {
        fun dice(kit: String): String = bench(at(0, "combat-medic+medi-kit$kit", 5), at(1, "yeoman", 30)).let { it.explainTest(it.models[0], "RISKY TREAT").toString() }
        assertTrue("Holy Water" in dice("+holy-water-of-lalibela"))
        assertFalse("Holy Water" in dice(""))
    }

    @Test fun `Token of Honour - an Anfarro adds +1 DICE to Melee Attacks and not to Ranged (p15)`() {
        assertEquals(odds("lieutenant", "sword-axe", "yeoman").hitNet + 1, odds("lieutenant+anfarro", "sword-axe", "yeoman").hitNet)
        assertEquals(odds("lieutenant", "bolt-action-rifle", "yeoman").hitNet, odds("lieutenant+anfarro", "bolt-action-rifle", "yeoman").hitNet)
    }

    @Test fun `Inspiring Relic - a failed Risky Success Roll does not end the bearer's Activation (p16)`() {
        fun ended(kit: String): Boolean {
            val g = bench(at(0, "combat-medic+medi-kit$kit", 5), at(0, "yeoman", 6), at(1, "yeoman", 30), activate = false)
            g.models[1].blood = 2; g.beginActivation(g.models[0])
            g.apply(g.casts("treat").first(), ScriptedRng(List(8) { 1 }))
            return g.act.ended
        }
        assertTrue(ended(""))
        assertFalse(ended("+supreme-pontiffs-crucifix"))
    }
}
