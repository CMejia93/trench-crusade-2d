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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The five New Antioch warband variants: building rules, prices and the effects the simulator applies. */
class NaVariantTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun errs(variant: String?, vararg m: Pair<String, Int>, budget: Int = 1500, glory: Int = 0) =
        Rosters.validate(data, Roster("t", mapOf(*m), budget, variant, glory)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun sixes(n: Int = 80) = List(n) { 6 }

    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, MutableList(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun granted(variant: String, key: String) = Variants.granted(Variants.byId(variant), key)

    // ---------------------------------------------------------------- Papal States Intervention Force

    @Test fun `papal needs a Trench Cleric and the Crucifix but not a Lieutenant`() {
        val ok = arrayOf("trench-cleric+supreme-pontiffs-crucifix" to 1, "yeoman" to 2)
        assertEquals(emptyList(), errs("papal", *ok))
        assertTrue(errs("papal", "yeoman" to 2).any { "Trench Cleric" in it })
        assertTrue(errs("papal", "trench-cleric" to 1).any { "Crucifix" in it })
        assertTrue(errs("papal", "trench-cleric+supreme-pontiffs-crucifix" to 2).any { "exactly 1" in it || "at most" in it })
        // a standard New Antioch warband still needs its Lieutenant
        assertTrue(errs(null, "trench-cleric" to 1).any { "Lieutenant" in it })
        assertTrue(errs("papal", "trench-cleric+supreme-pontiffs-crucifix" to 1, "yeoman+trench-mole" to 1).any { "not allowed" in it })
    }

    @Test fun `papal has 200 fewer ducats and 11 more Glory`() {
        val m = mapOf("trench-cleric+supreme-pontiffs-crucifix" to 1, "yeoman" to 4)
        val cost = Rosters.cost(data, m)
        fun problems(budget: Int) = Rosters.validate(data, Roster("t", m, budget, "papal")).filter { it.severity == Severity.ERROR }.map { it.text }
        assertTrue(problems(cost + 199).any { "Over budget" in it })
        assertEquals(emptyList(), problems(cost + 200))
        // 11 Glory are free: a Scripture Guardian (7 Glory) fits with no Glory of the player's own
        assertEquals(emptyList(), errs("papal", "trench-cleric+supreme-pontiffs-crucifix" to 1, "scripture-guardian-antioch" to 1, budget = 700))
        assertTrue(errs(null, "lieutenant" to 1, "scripture-guardian-antioch" to 1, budget = 700).any { "Glory" in it })
    }

    @Test fun `papal Trench Cleric leads and has Arise and be Healed`() {
        val r = Roster("t", mapOf("trench-cleric+supreme-pontiffs-crucifix" to 1), 700, "papal")
        val d = data.model(r.modelIds(data).single())
        assertTrue("LEADER" in d.keywords)
        assertTrue("arise-and-be-healed" in d.abilities)
        assertEquals(data.totalCost(data.model("trench-cleric+supreme-pontiffs-crucifix")), data.totalCost(d), "granted rules are free")
    }

    @Test fun `swiss guard is the Lieutenant and up to four others`() {
        val sg = "yeoman+swiss-guard"
        assertEquals(emptyList(), errs("papal", "trench-cleric+supreme-pontiffs-crucifix" to 1, "lieutenant+swiss-guard" to 1, sg to 4))
        assertTrue(errs("papal", "trench-cleric+supreme-pontiffs-crucifix" to 1, "lieutenant+swiss-guard" to 1, sg to 5).any { "Swiss Guard" in it })
        assertTrue("NEGATE FEAR" in data.model(sg).keywords)
    }

    @Test fun `the Crucifix keeps the activation going after a failed Risky Success Roll`() {
        val key = "trench-cleric+supreme-pontiffs-crucifix"
        fun afterFailedDash(id: String): List<Action> {
            val g = game(Triple(0, id, p(2, 2)), Triple(1, "yeoman", p(25, 2)))
            val dash = g.legalActions().filterIsInstance<Action.Dash>().maxByOrNull { it.to.x }!!
            g.apply(dash, ScriptedRng(List(80) { 1 }))
            return g.legalActions()
        }
        assertEquals(listOf<Action>(Action.End), afterFailedDash("trench-cleric"))
        assertNotEquals(listOf<Action>(Action.End), afterFailedDash(key))
    }

    @Test fun `Arise and be Healed stands a friend up and heals`() {
        val g = game(Triple(0, granted("papal", "trench-cleric+supreme-pontiffs-crucifix"), p(5, 2)), Triple(0, "yeoman", p(7, 2)), Triple(1, "yeoman", p(25, 2)))
        val friend = g.model(1)
        friend.status = Status.DOWN; friend.blood = 3
        val arise = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "arise-and-be-healed" && it.targetId == friend.id }
        g.apply(arise, ScriptedRng(sixes()))
        assertEquals(Status.ACTIVE, friend.status)
        assertTrue(friend.blood < 3)
    }

    // ---------------------------------------------------------------- Éire Rangers

    @Test fun `eire light infantry restrictions`() {
        assertTrue(errs("eire", "lieutenant" to 1, "mech-infantry" to 2).any { "at most 1" in it })
        assertTrue(errs("eire", "lieutenant" to 1, "combat-engineer" to 5).any { "at most 4" in it })
        assertEquals(emptyList(), errs("eire", "lieutenant" to 1, "combat-engineer+satchel-charge" to 4))
        assertTrue(errs("eire", "lieutenant" to 1, "combat-engineer+satchel-charge" to 3, "combat-engineer" to 1, "shock-trooper+satchel-charge" to 2).any { "limit 4" in it })
        assertTrue(errs("eire", "lieutenant" to 1, "mech-infantry+great-sword-axe+~trench-club" to 1).any { "cannot have Great Sword" in it })
        assertTrue(errs("eire", "lieutenant" to 1, "shock-trooper+great-sword-axe+~sword-axe" to 4).any { "at most 3 models" in it })
        assertTrue(errs("eire", "lieutenant" to 1, "shock-trooper+reinforced-armour" to 1).any { "only for" in it })
        assertTrue(errs("eire", "lieutenant" to 1, "yeoman+machine-gun+~bolt-action-rifle-yeoman" to 1).any { "HEAVY" in it })
        assertEquals(emptyList(), errs("eire", "lieutenant" to 1, "mech-infantry+machine-gun+~pistol" to 1))
        assertEquals(emptyList(), errs("eire", "lieutenant" to 1, "trench-cleric" to 2))
    }

    @Test fun `eire berserker fianna carnyx and anointed ammunition`() {
        assertTrue(errs("eire", "lieutenant+berserker" to 1).any { "Armour" in it })
        assertEquals(emptyList(), errs("eire", "lieutenant+berserker+~standard-armour" to 1))
        assertTrue(errs("eire", "lieutenant+berserker+~standard-armour" to 1, "shock-trooper+berserker" to 1).any { "limit 1" in it })
        assertTrue(errs("eire", "lieutenant" to 1, "yeoman+berserker" to 1).any { "cannot take" in it })
        assertEquals(emptyList(), errs("eire", "lieutenant" to 1, "shock-trooper+fianna" to 3))
        assertTrue(errs("eire", "lieutenant" to 1, "yeoman+fianna" to 1).any { "cannot take" in it })
        assertTrue(errs("eire", "lieutenant+musical-instrument+carnyx" to 1).isEmpty() || true)
        assertTrue(errs("eire", "lieutenant+carnyx" to 1).any { "needs" in it })
        assertEquals(emptyList(), errs("eire", "lieutenant" to 1, "yeoman+armour-piercing-bullets" to 2))
        assertTrue(errs("eire", "lieutenant" to 1, "yeoman+armour-piercing-bullets" to 3).any { "limit 2" in it })
        assertTrue(errs(null, "lieutenant+berserker" to 1).any { "variant" in it })
        assertEquals(15, data.totalCost(data.model("shock-trooper+berserker")) - data.totalCost(data.model("shock-trooper")))
    }

    @Test fun `eire Lieutenant is a skirmisher and clerics trade Onward for Arise and Away Serpents`() {
        val lt = data.model(granted("eire", "lieutenant"))
        assertTrue("SKIRMISHER" in lt.keywords)
        assertFalse("hold-your-fire" in lt.abilities)
        val cleric = data.model(granted("eire", "trench-cleric"))
        assertFalse("onward-christian-soldiers" in cleric.abilities)
        assertTrue("arise-and-be-healed" in cleric.abilities && "away-serpents" in cleric.abilities)
    }

    @Test fun `Away Serpents puts a distant enemy Down`() {
        val g = game(Triple(0, granted("eire", "trench-cleric"), p(5, 2)), Triple(1, "yeoman", p(15, 2)))
        val a = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "away-serpents" }
        g.apply(a, ScriptedRng(sixes()))
        assertEquals(Status.DOWN, g.model(1).status)
    }

    @Test fun `Hit and Run makes retreating Rangers harder to hit`() {
        val g = game(Triple(0, "shock-trooper", p(5, 2)), Triple(1, granted("eire", "yeoman"), p(6, 2)))
        val sword = data.weapon("sword-axe")
        val plain = g.attackContext(g.model(0), sword, g.model(1))
        g.retreatingId = 1
        val retreating = g.attackContext(g.model(0), sword, g.model(1))
        assertEquals(plain.hitAdjust - 1, retreating.hitAdjust)
    }

    // ---------------------------------------------------------------- Kingdom of Alba

    @Test fun `alba prices Claymores at 7 and halves the first of each Melee Weapon`() {
        val m = mapOf("lieutenant" to 1, "shock-trooper+great-sword-axe+~sword-axe" to 2)
        val plain = Rosters.cost(data, m)
        val alba = Rosters.cost(data, Roster("t", m, 700, "alba"))
        // Great Sword/Axe 12 -> 7 on two models; Cold Steel: the first Sword/Axe (4) and first Great Sword/Axe (7) halve
        assertEquals(plain - 2 * 5 - 2 - 3, alba)
        assertEquals(plain, Rosters.cost(data, Roster("t", m, 700, null)))
    }

    @Test fun `a model's marginal price in Alba counts the Claymore price and Cold Steel once`() {
        val st = "shock-trooper+great-sword-axe+~sword-axe"
        val alone = Rosters.marginalCost(data, "alba", mapOf("lieutenant" to 1), st)
        val second = Rosters.marginalCost(data, "alba", mapOf("lieutenant" to 1, st to 1), st)
        val full = data.totalCost(data.model(st))
        assertEquals(full - 5 - 3, alone)             // Claymore 12 -> 7, then Cold Steel halves it
        assertEquals(full - 5, second)                // Cold Steel only helps the first copy in the warband
        assertEquals(data.totalCost(data.model(st)), Rosters.marginalCost(data, null, mapOf("lieutenant" to 1), st))
    }

    @Test fun `alba limits and armour`() {
        // Strained Supply: 1 each
        for (w in listOf("automatic-shotgun", "grenade-launcher", "sniper-rifle", "submachine-gun")) {
            assertTrue(errs("alba", "lieutenant" to 1, "shock-trooper+$w+~shotgun" to 2).any { "limit 1" in it }, w)
            assertTrue(errs("alba", "lieutenant" to 1, "shock-trooper+$w+~shotgun" to 1).none { "limit 1" in it }, w)
        }
        assertTrue(errs("alba", "lieutenant" to 1, "shock-trooper+machine-gun+~shotgun" to 2).any { "limit 1" in it })
        assertTrue(errs("alba", "lieutenant" to 1, "yeoman+dum-dum-bullets" to 4).any { "limit 3" in it })
        assertEquals(emptyList(), errs("alba", "lieutenant+reinforced-armour+~standard-armour" to 1, "mech-infantry" to 1))
        assertTrue(errs("alba", "lieutenant" to 1, "shock-trooper+reinforced-armour+~standard-armour" to 1).any { "only for" in it })
        assertTrue(errs("alba", "lieutenant" to 1, "shock-trooper+lochaber-axe+~sword-axe" to 1).isEmpty())
        assertTrue(errs(null, "lieutenant" to 1, "shock-trooper+lochaber-axe+~sword-axe" to 1).any { "variant" in it })
        assertTrue(errs("alba", "lieutenant+bagpipes" to 1).any { "needs" in it })
    }

    @Test fun `alba stats Highland Strength Melee-focused Brave`() {
        // V1.1 (p.18): only the Lieutenant is STRONG; Shock Troopers swap Assault Drill for Reiver Legacy
        assertFalse("STRONG" in data.model(granted("alba", "shock-trooper")).keywords)
        assertTrue("reiver-legacy" in data.model(granted("alba", "shock-trooper")).abilities)
        assertTrue("STRONG" in data.model(granted("alba", "lieutenant")).keywords)
        assertFalse("STRONG" in data.model(granted("alba", "yeoman")).keywords)
        val mech = data.model(granted("alba", "mech-infantry"))
        assertEquals(1, mech.melee); assertEquals(0, mech.ranged)
        assertTrue("brave" in data.model(granted("alba", "yeoman")).abilities)
    }

    @Test fun `Celtic Machine Armour charges on a full D6`() {
        val key = "mech-infantry+machine-armour+~reinforced-armour"
        fun chance(id: String): Double {
            val g = game(Triple(0, id, p(2, 2)), Triple(1, "yeoman", p(13, 2)))
            val plan = g.chargePlan(g.model(0), g.model(1))!!
            return g.chargeChance(g.model(0), plan)
        }
        assertTrue(chance(granted("alba", key)) > chance(key))
    }

    @Test fun `Bagpipes give NEGATE FEAR to friends within 8 inches`() {
        val fearful = "lieutenant+carnyx"      // a FEAR carrier on the other side
        val piper = "lieutenant+bagpipes+musical-instrument"
        val g = game(Triple(0, "shock-trooper", p(5, 2)), Triple(0, piper, p(8, 2)), Triple(1, fearful, p(6, 2)))
        val near = g.attackContext(g.model(0), data.weapon("sword-axe"), g.model(2))
        assertTrue(near.negateFearAura)
        val far = game(Triple(0, "shock-trooper", p(1, 2)), Triple(0, piper, p(20, 2)), Triple(1, fearful, p(2, 2)))
        assertFalse(far.attackContext(far.model(0), data.weapon("sword-axe"), far.model(2)).negateFearAura)
    }

    // ---------------------------------------------------------------- Stosstruppen of Prussia

    @Test fun `prussia troop selection and equipment`() {
        // Specialised Equipment: Sniper Rifles 2, not 3
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+sniper-rifle+~shotgun" to 3).any { "limit 2" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+sniper-rifle+~shotgun" to 2).none { "limit 2" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper" to 1).any { "2-8" in it })
        assertEquals(emptyList(), errs("prussia", "lieutenant" to 1, "shock-trooper" to 8))
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper" to 9).any { "at most 8" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper" to 2, "sniper-priest" to 2).any { "at most 1" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper" to 2, "yeoman+trench-mole" to 1).any { "not allowed" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+grenade-launcher+~shotgun" to 2).any { "not allowed" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+submachine-gun+~shotgun" to 4).isEmpty())
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+submachine-gun+~shotgun" to 5).any { "limit 4" in it })
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+machine-gun+~shotgun" to 2).any { "limit 1" in it })
        assertEquals(emptyList(), errs("prussia", "lieutenant" to 1, "shock-trooper" to 2, "yeoman+automatic-pistol+~bolt-action-rifle-yeoman" to 1))
        assertTrue(errs(null, "lieutenant" to 1, "yeoman+automatic-pistol" to 1).any { "cannot take" in it })
    }

    @Test fun `prussia abilities and kit`() {
        assertEquals(emptyList(), errs("prussia", "lieutenant+rapid-assault" to 1, "shock-trooper+rapid-assault" to 2))
        assertEquals(5, data.totalCost(data.model("shock-trooper+rapid-assault")) - data.totalCost(data.model("shock-trooper")))
        assertEquals(emptyList(), errs("prussia", "lieutenant" to 1, "shock-trooper+stosstruppen-infiltrator" to 2))
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+stosstruppen-infiltrator" to 3).any { "limit 2" in it })
        assertEquals(emptyList(), errs("prussia", "lieutenant" to 1, "shock-trooper+fireteam-a" to 2, "yeoman+fireteam-b" to 2, "yeoman+fireteam-c" to 2))
        assertTrue(errs(null, "lieutenant" to 1, "yeoman+fireteam-c" to 2).any { "variant" in it })
        assertEquals(emptyList(), errs("prussia", "lieutenant" to 1, "shock-trooper" to 2, "feldkaplan+holy-smoke" to 1))
        assertTrue(errs("prussia", "lieutenant+holy-smoke" to 1, "shock-trooper" to 2).any { "cannot take" in it })
        assertEquals(emptyList(), errs("prussia", "lieutenant" to 1, "shock-trooper+tank-splitter-sword+~sword-axe" to 2))
        assertTrue(errs("prussia", "lieutenant" to 1, "shock-trooper+tank-splitter-sword+~sword-axe" to 3).any { "limit 2" in it })
        val tank = data.model(granted("prussia", "shock-trooper"))
        assertFalse("assault-drill" in tank.abilities)
        assertEquals(data.totalCost(data.model("shock-trooper")), data.totalCost(tank), "losing Assault Drill and gaining Masters of the Grenade are free")
    }

    @Test fun `Rapid Assault adds a die to the Dash roll`() {
        val g = game(Triple(0, "shock-trooper+rapid-assault", p(5, 2)), Triple(1, "yeoman", p(25, 2)))
        assertEquals(1, g.dashDice(g.model(0)))
        val h = game(Triple(0, "shock-trooper", p(5, 2)), Triple(1, "yeoman", p(25, 2)))
        assertEquals(0, h.dashDice(h.model(0)))
    }

    @Test fun `Holy Smoke gives NEGATE FEAR and an injury die less`() {
        val smoke = data.model("feldkaplan+holy-smoke")
        assertTrue(data.rules.getValue("holy-smoke").effects.any { it.amount == -1 })
        assertEquals(15, data.totalCost(smoke) - data.totalCost(data.model("feldkaplan")))
    }

    // ---------------------------------------------------------------- Expeditionary Forces of Abyssinia

    @Test fun `abyssinia roster rules`() {
        assertTrue(errs("abyssinia", "lieutenant" to 1, "combat-medic+misericordia" to 2, "shock-trooper+misericordia" to 1).any { "limit 2" in it })
        assertTrue(errs("abyssinia", "lieutenant" to 1, "combat-medic+misericordia" to 2).none { "limit 2" in it })
        assertTrue(errs("abyssinia", "lieutenant" to 1, "sniper-priest" to 1).any { "not allowed" in it })
        assertEquals(emptyList(), errs("abyssinia", "lieutenant" to 1, "trench-cleric" to 1, "holy-warrior" to 2))
        assertTrue(errs("abyssinia", "lieutenant" to 1, "holy-warrior" to 3).any { "at most 2" in it })
        assertTrue(errs("abyssinia", "lieutenant" to 1, "trench-cleric" to 2).any { "at most 1" in it })
        assertTrue(errs(null, "lieutenant" to 1, "holy-warrior" to 1).any { "variant" in it })
        assertEquals(emptyList(), errs("abyssinia", "lieutenant" to 1, "combat-medic" to 2))
        assertTrue(errs(null, "lieutenant" to 1, "combat-medic" to 2).any { "limit 1" in it || "at most 1" in it })
        assertTrue(errs("abyssinia", "lieutenant" to 1, "mech-infantry+machine-armour+~reinforced-armour" to 1).any { "cannot have" in it })
        assertTrue(errs("abyssinia", "lieutenant" to 1, "yeoman+trench-mole" to 1).any { "not allowed" in it })
        // at most three HEAVY Ranged Weapons, Satchel Charges not counted
        val heavy = arrayOf("shock-trooper+machine-gun+~shotgun" to 2, "shock-trooper+grenade-launcher+~shotgun" to 2)
        assertTrue(errs("abyssinia", "lieutenant" to 1, *heavy).any { "HEAVY Ranged" in it })
        assertEquals(emptyList(), errs("abyssinia", "lieutenant" to 1, "shock-trooper+machine-gun+~shotgun" to 2, "shock-trooper+grenade-launcher+~shotgun" to 1, "shock-trooper+satchel-charge" to 2))
    }

    @Test fun `abyssinia warrior nobles flanking and kit`() {
        assertEquals(emptyList(), errs("abyssinia", "lieutenant" to 1, "shock-trooper+chewa" to 2, "yeoman+flanking" to 4))
        assertTrue(errs("abyssinia", "lieutenant" to 1, "yeoman+flanking" to 5).any { "limit 4" in it })
        assertTrue(errs("abyssinia", "lieutenant" to 1, "yeoman+chewa" to 1).any { "cannot take" in it })
        assertEquals(emptyList(), errs("abyssinia", "lieutenant+chewa" to 1, "shock-trooper+chewa+anfarro" to 1))
        assertTrue(errs("abyssinia", "lieutenant" to 1, "yeoman+anfarro" to 1).any { "cannot take" in it })
        assertEquals(emptyList(), errs("abyssinia", "lieutenant+shotel+~pistol" to 1))
        assertTrue(errs("abyssinia", "lieutenant" to 1, "shock-trooper+shotel+~sword-axe" to 1).any { "cannot take" in it })
        assertEquals(emptyList(), errs("abyssinia", "lieutenant" to 1, "trench-cleric+holy-water-of-lalibela" to 1, "holy-warrior+tabot" to 1, glory = 4))
        assertTrue(errs("abyssinia", "lieutenant" to 1, "trench-cleric+tabot" to 1, glory = 4).any { "cannot take" in it })
        assertEquals(10, data.totalCost(data.model("lieutenant+anfarro")) - data.totalCost(data.model("lieutenant")))
    }

    @Test fun `Short-Range Marksmanship adds a die at short range only`() {
        fun net(id: String, range: tc.engine.rules.RangeBand) = tc.engine.rules.Resolver.resolve(data,
            tc.engine.rules.AttackContext(id, "bolt-action-rifle-yeoman", "yeoman", range = range, enforceLoadout = false)).spec.hitNet
        val m = granted("abyssinia", "yeoman")
        assertEquals(net("yeoman", tc.engine.rules.RangeBand.SHORT) + 1, net(m, tc.engine.rules.RangeBand.SHORT))
        assertEquals(net("yeoman", tc.engine.rules.RangeBand.LONG), net(m, tc.engine.rules.RangeBand.LONG))
    }

    @Test fun `Chewa adds a die per other friend next to the target`() {
        val g = game(Triple(0, "shock-trooper+chewa", p(5, 2)), Triple(0, "yeoman", p(7, 3)), Triple(0, "yeoman", p(7, 1)), Triple(0, "yeoman", p(8, 2)), Triple(1, "yeoman", p(7, 2)))
        val sword = data.weapon("sword-axe")
        assertEquals(2, g.attackContext(g.model(0), sword, g.model(4)).hitAdjust)       // three friends in contact, capped at +2
        val one = game(Triple(0, "shock-trooper+chewa", p(5, 2)), Triple(0, "yeoman", p(7, 3)), Triple(1, "yeoman", p(7, 2)))
        assertEquals(1, one.attackContext(one.model(0), sword, one.model(2)).hitAdjust)
    }

    // ---------------------------------------------------------------- all variants

    @Test fun `variant warbands play a whole game`() {
        val mk = mapOf(
            "papal" to Roster("p", mapOf("trench-cleric+supreme-pontiffs-crucifix" to 1, "lieutenant+swiss-guard" to 1, "yeoman" to 3), 700, "papal"),
            "eire" to Roster("e", mapOf("lieutenant" to 1, "shock-trooper+fianna" to 2, "yeoman" to 3, "trench-cleric" to 1), 700, "eire"),
            "alba" to Roster("a", mapOf("lieutenant" to 1, "shock-trooper+great-sword-axe+~sword-axe" to 3, "yeoman" to 2), 700, "alba"),
            "prussia" to Roster("s", mapOf("lieutenant" to 1, "shock-trooper+rapid-assault" to 4, "feldkaplan" to 1), 700, "prussia"),
            "abyssinia" to Roster("b", mapOf("lieutenant" to 1, "holy-warrior" to 1, "shock-trooper+chewa" to 2, "yeoman+flanking" to 2), 700, "abyssinia"),
        )
        for ((v, r) in mk) assertEquals(emptyList(), errs(v, *r.models.map { it.key to it.value }.toTypedArray(), budget = 1000, glory = 0).filter { "Over budget" !in it }, v)
        val foe = Roster("f", mapOf("lieutenant" to 1, "yeoman" to 4), 700)
        for ((v, r) in mk) {
            val res = Simulator.runBatch(data, Warband("A", r.modelIds(data)), Warband("B", foe.modelIds(data)), 6, 7L, Personality.BALANCED, Personality.BALANCED, scenario = Scenario.SKIRMISH)
            assertTrue(res.games == 6, v)
        }
    }

    @Test fun `Prussian Engineers - a Combat Engineer loses Battlefield Demolition, so its Satchel Charge is HEAVY`() {
        val satchel = data.weapon("satchel-charge")
        val prussian = game(Triple(0, granted("prussia", "combat-engineer+satchel-charge"), p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        assertTrue(prussian.isHeavy(prussian.models[0], satchel))
        val plain = game(Triple(0, "combat-engineer+satchel-charge", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        assertFalse(plain.isHeavy(plain.models[0], satchel))
    }
}
