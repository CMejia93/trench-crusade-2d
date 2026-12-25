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

/** Corrections from the audit of the V1.1 Free State of Prussia Compendium (docs/prussia-audit-v1.1.md). */
class PrussiaV11Test {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun errs(vararg m: Pair<String, Int>, budget: Int = 1500, glory: Int = 0) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, "prussia", glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, MutableList(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    // ---- Sample Lists (6th Gardekorps of Königsberg): every model and the 698 total, as printed

    private val strip = "~pistol+~sword-axe+~standard-armour"
    private val oblique = listOf(
        "lieutenant+tank-splitter-sword+frag-grenade+reinforced-armour+combat-helmet+gas-mask+rapid-assault+$strip" to 147,
        "feldkaplan+tank-splitter-sword+frag-grenade+standard-armour+combat-helmet+gas-mask+holy-smoke+~pistol+~sword-axe" to 122,
        "shock-trooper+sword-axe+trench-club+frag-grenade+standard-armour+combat-helmet+rapid-assault+~shotgun" to 84,
        "shock-trooper+sword-axe+trench-club+frag-grenade+standard-armour+gas-mask+stosstruppen-infiltrator+rapid-assault+~shotgun" to 94,
        "shock-trooper+trench-club+frag-grenade+standard-armour+combat-helmet+rapid-assault+~shotgun+~sword-axe" to 80,
        "yeoman+pistol+combat-helmet+musical-instrument+~bolt-action-rifle-yeoman+~trench-knife" to 56,
        "yeoman+bayonet+trench-club+combat-helmet+~trench-knife" to 45,
        "yeoman+flamethrower+combat-helmet+medi-kit+~bolt-action-rifle-yeoman+~trench-knife" to 70,
    )
    private val blitz = listOf(
        "lieutenant+automatic-rifle+tank-splitter-sword+frag-grenade+rapid-assault+~pistol+~sword-axe" to 152,
        "feldkaplan+submachine-gun+sword-axe+standard-armour+combat-helmet+~pistol" to 114,
        "shock-trooper+submachine-gun+frag-grenade+rapid-assault+~shotgun+~sword-axe" to 87,
        "shock-trooper+flamethrower+combat-helmet+stosstruppen-infiltrator+rapid-assault+~shotgun+~sword-axe" to 95,
        "shock-trooper+submachine-gun+frag-grenade+combat-helmet+rapid-assault+~shotgun+~sword-axe" to 92,
        "yeoman+pistol+musical-instrument+~bolt-action-rifle-yeoman+~trench-knife" to 51,
        "yeoman+bayonet+frag-grenade+combat-helmet+~trench-knife" to 49,
        "yeoman+shotgun+bayonet+combat-helmet+medi-kit+~bolt-action-rifle-yeoman+~trench-knife" to 52,
    )

    @Test fun `Oblique Order sample list is legal and costs 698`() {
        for ((k, c) in oblique) assertEquals(c, data.totalCost(data.model(k)), k)
        assertEquals(emptyList(), errs(*oblique.map { it.first to 1 }.toTypedArray(), budget = 700))
        assertEquals(698, Rosters.cost(data, Roster("s", oblique.associate { it.first to 1 }, 700, "prussia")))
    }

    @Test fun `Blitzkrieg sample list is legal and costs 698`() {
        for ((k, c) in blitz) assertEquals(c, data.totalCost(data.model(k)), k)
        assertEquals(emptyList(), errs(*blitz.map { it.first to 1 }.toTypedArray(), budget = 700))
        // the printed Feldkaplan also carries a Pistol (6): 698 in the book, 692 here
        assertEquals(692, Rosters.cost(data, Roster("s", blitz.associate { it.first to 1 }, 700, "prussia")))
    }

    @Test fun `the printed Blitzkrieg Feldkaplan breaks the Battlekit Limits of the Rulebook`() {
        // Pistol (1-Handed) + Submachine Gun (2-Handed) is three hands of Ranged Weapons: "one 2-Handed Ranged Weapon or two 1-Handed" (Rulebook p.33)
        val printed = "feldkaplan+submachine-gun+sword-axe+standard-armour+combat-helmet"
        assertEquals(120, data.totalCost(data.model(printed)))
        assertTrue(errs(printed to 1).any { "3 hands" in it })
    }

    // ---- Warband Entries

    private fun bare(id: String) = data.totalCost(data.model(Rosters.bareKey(data, id)))

    @Test fun `entry prices and warband limits`() {
        assertEquals(70, bare("lieutenant")); assertEquals(50, bare("sniper-priest")); assertEquals(60, bare("feldkaplan"))
        assertEquals(30, data.totalCost(data.model("yeoman+~bolt-action-rifle-yeoman+~trench-knife")))
        // Prussia p.25 / New Antioch p.11: a Yeoman "may be recruited with a Bolt-Action Rifle for a reduced cost of 5": optional, so a bare Yeoman is 30
        assertEquals(30, bare("yeoman"))
        assertEquals(35, data.totalCost(data.model(Rosters.bareKey(data, "yeoman", listOf("bolt-action-rifle-yeoman")))))
        assertEquals(45, bare("shock-trooper")); assertEquals(80, bare("combat-engineer")); assertEquals(65, bare("combat-medic"))
        assertEquals(85, bare("mech-infantry"))
        assertEquals(95, data.totalCost(data.model("mech-infantry+machine-armour+~reinforced-armour+~pistol+~trench-club")))
        val base = arrayOf("lieutenant" to 1, "shock-trooper" to 2)
        assertEquals(emptyList(), errs(*base, "feldkaplan" to 1, "sniper-priest" to 1, "combat-engineer" to 2, "mech-infantry" to 1, "combat-medic" to 1))
        assertTrue(errs(*base, "feldkaplan" to 2).any { "at most 1" in it })
        assertTrue(errs(*base, "combat-engineer" to 3).any { "at most 2" in it })
        assertTrue(errs(*base, "mech-infantry" to 2).any { "at most 1" in it })
        assertTrue(errs(*base, "combat-medic" to 2).any { "at most 1" in it })
        assertTrue(errs(*base, "trench-cleric" to 1).any { "not allowed" in it })
    }

    @Test fun `a Mechanized Heavy Infantry always has Reinforced or Machine Armour`() {
        val d = data.model(Rosters.bareKey(data, "mech-infantry"))
        assertTrue("reinforced-armour" in d.gear)
        assertEquals(85, bare("mech-infantry"))
        assertTrue(errs("lieutenant" to 1, "shock-trooper" to 2, "mech-infantry+~reinforced-armour" to 1).any { "always has" in it })
        assertEquals(emptyList(), errs("lieutenant" to 1, "shock-trooper" to 2, "mech-infantry" to 1))
    }

    @Test fun `Gas Mask is not Headgear and goes with a Combat Helmet`() {
        assertEquals(emptyList(), errs("lieutenant+combat-helmet+gas-mask" to 1, "shock-trooper" to 2))
        assertTrue(errs("lieutenant+combat-helmet" to 1, "shock-trooper+combat-helmet+gas-mask" to 2).isEmpty())
    }

    @Test fun `a Bayonet can be bought in a warband variant`() {
        assertEquals(emptyList(), errs("lieutenant" to 1, "shock-trooper+shotgun+bayonet+~sword-axe" to 2, "yeoman+bayonet" to 1))
        assertTrue(errs("lieutenant" to 1, "shock-trooper" to 2, "yeoman+heavy-shotgun+bayonet+~bolt-action-rifle-yeoman" to 1).any { "Bayonet" in it })
    }

    // ---- Armoury Tables

    @Test fun `Reinforced and Machine Armour are for the Hauptmann and the Mechanized Heavy Infantry`() {
        val base = arrayOf("shock-trooper" to 2)
        for (armour in listOf("reinforced-armour", "machine-armour")) {
            assertEquals(emptyList(), errs("lieutenant+$armour+~standard-armour" to 1, *base), armour)
            assertEquals(emptyList(), errs("lieutenant" to 1, *base, "mech-infantry" + (if (armour == "machine-armour") "+machine-armour+~reinforced-armour" else "") to 1), armour)
            assertTrue(errs("lieutenant" to 1, "shock-trooper+$armour" to 2).any { "only for" in it }, armour)
            assertTrue(errs("lieutenant" to 1, *base, "yeoman+$armour" to 1).any { "only for" in it }, armour)
            assertTrue(errs("lieutenant" to 1, *base, "sniper-priest+$armour" to 1).any { "only for" in it }, armour)
        }
    }

    @Test fun `a Hauptmann and a Mechanized Heavy Infantry can both wear Machine Armour with Heavy Ballistic Shields`() {
        val mech = "mech-infantry+machine-armour+heavy-ballistic-shield+~reinforced-armour"
        val boss = "lieutenant+machine-armour+heavy-ballistic-shield+~standard-armour"
        assertEquals(emptyList(), errs(boss to 1, "shock-trooper" to 2, mech to 1))
        assertTrue(errs("lieutenant+heavy-ballistic-shield" to 1, "shock-trooper" to 2).any { "cannot take" in it })
    }

    @Test fun `only the Feldkaplan keeps the Grenade Launcher and Martyrdom Pills`() {
        assertTrue(errs("lieutenant+grenade-launcher+~pistol" to 1, "shock-trooper" to 2).any { "not allowed" in it })
        assertTrue(errs("lieutenant+martyrdom-pills" to 1, "shock-trooper" to 2).any { "not allowed" in it })
        assertEquals(emptyList(), errs("lieutenant" to 1, "shock-trooper" to 2, "feldkaplan+grenade-launcher+martyrdom-pills+~pistol" to 1, glory = 1))
    }

    @Test fun `Incendiary Grenades cost 15 and Automatic Pistols are not ELITE only`() {
        val r = Roster("t", mapOf("lieutenant" to 1, "shock-trooper+incendiary-grenade+~shotgun" to 2), 700, "prussia")
        val plain = Roster("t", r.models, 700, null)
        assertEquals(2 * 5, Rosters.cost(data, r) - Rosters.cost(data, plain))
        assertEquals(emptyList(), errs("lieutenant" to 1, "shock-trooper+automatic-pistol+~shotgun" to 2, "yeoman+automatic-pistol+~bolt-action-rifle-yeoman" to 1))
    }

    @Test fun `a third Fireteam is allowed and a Fireteam is two models`() {
        val ok = arrayOf("lieutenant+fireteam-a" to 1, "shock-trooper+fireteam-a" to 1, "shock-trooper+fireteam-b" to 2, "yeoman+fireteam-c" to 2)
        assertEquals(emptyList(), errs(*ok))
        assertTrue(errs("lieutenant+fireteam-a" to 1, "shock-trooper+fireteam-a" to 3).any { "exactly two" in it })
    }

    // ---- Simulation

    @Test fun `Concentrated Attack works for the third Prussian Fireteam`() {
        val g = game(Triple(0, "shock-trooper+fireteam-c", p(5, 2)), Triple(0, "yeoman+fireteam-c", p(5, 3)), Triple(1, "yeoman", p(9, 2)))
        val t = g.models[2]
        assertEquals(6, g.bloodbathCost(t, g.models[1]))
        g.jointTeam = "C"
        g.apply(Action.Shoot(2, "shotgun"), ScriptedRng(listOf(4, 4) + List(80) { 1 }))
        assertTrue(g.concentrated(g.models[1], t))
        assertEquals(3, g.bloodbathCost(t, g.models[1]))
        assertEquals(6, g.bloodbathCost(t, g.models[0]))
    }

    @Test fun `Holy Smoke takes an Injury die off attacks that hit the Feldkaplan`() {
        fun dice(target: String) = Resolver.resolve(data, AttackContext("shock-trooper", "sword-axe", target, enforceLoadout = false)).spec.injDice
        assertEquals(dice("feldkaplan") - 1, dice("feldkaplan+holy-smoke"))
        assertEquals(dice("trench-cleric"), dice("feldkaplan"))
    }

    @Test fun `Melt Armour needs a target with Armour or a Shield and only works in melee`() {
        fun melt(weapon: String, target: String) = Resolver.resolve(data, AttackContext("lieutenant+tank-splitter-sword", weapon, target, enforceLoadout = false)).spec.melt
        assertTrue(melt("tank-splitter-sword", "yeoman+standard-armour"))
        assertTrue(melt("tank-splitter-sword", "yeoman+trench-shield"))
        assertTrue(melt("tank-splitter-sword", "combat-engineer"))
        assertFalse(melt("tank-splitter-sword", "yeoman"))
        assertFalse(melt("pistol", "yeoman+standard-armour"))
    }

    @Test fun `a Prussian Shock Trooper gets no Assault Drill and carries a HEAVY weapon as a HEAVY weapon`() {
        val hammer = data.weapon("great-hammer-maul")
        val prussian = game(Triple(0, Variants.granted(Variants.byId("prussia"), "shock-trooper+great-hammer-maul+~shotgun+~sword-axe"), p(5, 2)), Triple(1, "yeoman", p(25, 2)))
        assertTrue(prussian.isHeavy(prussian.model(0), hammer))
        val plain = game(Triple(0, "shock-trooper+great-hammer-maul+~shotgun+~sword-axe", p(5, 2)), Triple(1, "yeoman", p(25, 2)))
        assertFalse(plain.isHeavy(plain.model(0), hammer))
    }

    @Test fun `God is With Us - a Success puts a Blessing Marker on the chosen friend, a Failure ends the Activation (p23)`() {
        fun cast(die: Int): GameState {
            val g = bench(at(0, "feldkaplan", 5), at(0, "yeoman", 8), at(1, "yeoman", 30))
            g.apply(g.casts("god-is-with-us").first { it.targetId == 1 }, ScriptedRng(List(8) { die }))
            return g
        }
        assertEquals(1, cast(6).models[1].blessing)
        assertEquals(0, cast(1).models[1].blessing); assertTrue(cast(1).act.ended)
    }

    @Test fun `Onward Christian Soldiers - NEGATE FEAR for NEW ANTIOCH within 8 inches of the Feldkaplan (p23)`() {
        fun net(chaplainAt: Int): Int {
            val g = bench(at(0, "yeoman+sword-axe", 10), at(1, "hell-knight+fear-upgrade", 11), at(0, "feldkaplan", chaplainAt))
            return g.cache.get(g.attackContext(g.models[0], data.weapon("sword-axe"), g.models[1])).first.spec.hitNet
        }
        assertEquals(net(30) + 1, net(14))
    }
}
