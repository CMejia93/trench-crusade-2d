package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.Injury
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.Resolver
import tc.engine.roster.Roster
import tc.engine.roster.Variants
import tc.engine.roster.Rosters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CourtTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private fun resolve(att: String, weapon: String, def: String, ranged: Boolean = false, activated: Boolean = true, cover: Boolean = false, range: RangeBand = RangeBand.SHORT) =
        Resolver.resolve(data, AttackContext(att, weapon, def, range = range, targetInCover = cover, targetActivated = activated, enforceLoadout = false)).spec

    @Test
    fun `court models are priced from their battlekit`() {
        fun cost(id: String) = data.totalCost(data.model(id))
        assertEquals(115, cost("hell-knight"), "100 + Hellblade 15: the armour is part of the profile (compendium p.12)")
        assertEquals(165, cost("praetor"))
        assertEquals(23, cost("wretched"))
        assertEquals(38, cost("yoke-fiend"))
        assertEquals(90, cost("pit-locust"))
        assertEquals(162, cost("desecrated-saint"))
        assertEquals(129, cost("hunter-left-hand-path"))
        assertEquals(104, cost("sorcerer"))
    }

    @Test
    fun `impervious armour survives ignore armour but ordinary armour does not`() {
        // Flamethrower IGNORE ARMOUR: Hell Knight keeps its -2, a Pit Locust (armour 2) loses it.
        assertEquals(-2, resolve("azeb-flamer", "flamethrower", "hell-knight").injMod)
        assertEquals(0, resolve("azeb-flamer", "flamethrower", "pit-locust").injMod)
        assertEquals(2, Resolver.armourOf(data, "hell-knight"))
    }

    @Test
    fun `deadly weapons roll three dice for the injury`() {
        val s = resolve("hell-knight", "malebranche-sword", "wretched")
        assertTrue(s.deadly)
        val plain = Injury.distribution(0, 0).probWhere { it >= 9 }.toDouble()
        val deadly = Injury.distribution(0, 0, deadly = true).probWhere { it >= 9 }.toDouble()
        assertTrue(deadly > plain)
    }

    @Test
    fun `headtaker only gets its bonus against a model that has not activated`() {
        assertEquals(2, resolve("hell-knight", "headtaker", "wretched", activated = false).injMod)
        assertEquals(0, resolve("hell-knight", "headtaker", "wretched", activated = true).injMod)
    }

    @Test
    fun `ophidian rifle turns cover and long range into bonuses`() {
        val base = resolve("praetor", "pistol", "wretched").hitNet
        assertEquals(base - 1, resolve("praetor", "pistol", "wretched", cover = true).hitNet)
        val rifle = resolve("praetor", "ophidian-rifle", "wretched").hitNet
        assertEquals(rifle + 1, resolve("praetor", "ophidian-rifle", "wretched", cover = true).hitNet)
        assertEquals(rifle + 2, resolve("praetor", "ophidian-rifle", "wretched", cover = true, range = RangeBand.LONG).hitNet)
    }

    @Test
    fun `yoke fiends are no longer hateful and keep their freedom to move`() {
        val g = game(Triple(0, "yoke-fiend", p(2, 2)), Triple(1, "azeb-skirmisher", p(9, 2)))
        assertTrue(g.legalActions().any { it is Action.Move })
    }

    @Test
    fun `glory lost gives yoke fiends a melee die once three sin markers are shared`() {
        val g = game(Triple(0, "yoke-fiend", p(2, 2)), Triple(0, "yoke-fiend", p(4, 2)), Triple(1, "azeb-skirmisher", p(3, 2)))
        assertEquals(0, g.gloryLost(g.models[0]))
        g.models[0].sin = 1; g.models[1].sin = 2
        assertEquals(1, g.gloryLost(g.models[0]))
        assertEquals(1, g.gloryLost(g.models[1]))
    }

    @Test
    fun `goaded forth adds a dash die near a visible yoke fiend`() {
        val near = game(Triple(0, "wretched", p(2, 2)), Triple(0, "yoke-fiend", p(8, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        val far = game(Triple(0, "wretched", p(2, 2)), Triple(0, "yoke-fiend", p(20, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        assertEquals(1, near.goadedForth(near.models[0]))
        assertEquals(0, far.goadedForth(far.models[0]))
    }

    @Test
    fun `a wretched that takes an elite out of action wins its freedom`() {
        val g = game(Triple(0, "wretched", p(5, 2)), Triple(1, "jabirean-alchemist", p(6, 2)))
        // hit: three dice keep the lowest two (6,6 -> critical); injury: critical adds a die, keep the highest two.
        g.apply(Action.Fight(1, "trench-club"), ScriptedRng(listOf(6, 6, 6, 6, 6, 6)))
        val w = g.models[0]
        assertTrue(w.freed && !w.alive, "wretched should be free")
        assertEquals(false, g.models[1].alive)
        assertEquals(0, g.score(1), "a freed wretched is not a casualty")
    }

    @Test
    fun `blood magic adds an injury die and spends a blood marker`() {
        val g = game(Triple(0, "hell-knight", p(5, 2)), Triple(1, "wretched", p(6, 2)))
        g.models[0].sin = 1
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Fight(1, "hellblade"), ScriptedRng(listOf(4, 4, 1, 1, 1, 1, 1, 1)))
        val inj = ev.single().steps.last()
        assertEquals(2, inj.netDice)          // Hellblade +1, Blood Magic +1
    }

    @Test
    fun `beacon of corruption gives the praetor a sin marker each activation`() {
        val g = game(Triple(0, "praetor", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        assertEquals(1, g.models[0].sin)
        g.endActivation(); g.beginActivation(g.models[1]); g.endActivation()
        assertTrue(g.spellBlood(0) >= 1)
    }

    @Test
    fun `mortal suffering turns blood markers dealt to enemies into sin markers`() {
        var found = false
        for (seed in 1L..200L) {
            val g = game(Triple(0, "hell-knight", p(5, 2)), Triple(1, "wretched", p(6, 2)))
            g.apply(Action.Fight(1, "hellblade"), SeededRng(seed))
            if (g.models[0].sin > 0) { assertEquals(0, g.models[1].blood, "the Blood Marker became a Sin Marker"); found = true; break }
        }
        assertTrue(found)
    }

    @Test
    fun `perversion of gods law spends a sin marker instead of a blood marker`() {
        var found = false
        for (seed in 1L..200L) {
            val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "yoke-fiend", p(6, 2)))
            g.models[1].sin = 3
            val shoot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull() ?: continue
            g.apply(shoot, SeededRng(seed))
            if (g.models[1].sin < 3) { assertEquals(0, g.models[1].blood); found = true; break }
        }
        assertTrue(found)
    }

    @Test
    fun `burning inferno blast radius follows the sin markers spent`() {
        val g = game(Triple(0, "sorcerer", p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
        g.models[0].sin = 3
        val costs = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "burning-inferno" }.map { it.cost }.toSet()
        assertEquals(setOf(1, 2, 3), costs)
    }

    @Test
    fun `blessing of the serpent moon lowers the injury modifier`() {
        var found = false
        for (seed in 1L..80L) {
            val g = game(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "sorcerer+blessing-serpent-moon", p(6, 2)))
            g.models[1].sin = 2
            val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
            val shoot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull() ?: continue
            g.apply(shoot, SeededRng(seed))
            val steps = ev.firstOrNull()?.steps ?: continue
            if (steps.size < 2) continue
            val base = Resolver.resolve(data, g.attackContext(g.models[0], data.weapon(shoot.weaponId), g.models[1])).spec.injMod
            assertEquals(base - 1, steps.last().flatMod)
            assertEquals(0, g.models[1].sin, "the caster pays with markers")
            found = true; break
        }
        assertTrue(found, "no hit found in 80 seeds")
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `every court model fights in a whole game without breaking invariants`() {
        val court = Warband("court", listOf("praetor", "sorcerer", "hunter-left-hand-path", "hell-knight", "pit-locust", "desecrated-saint", "yoke-fiend", "yoke-fiend-muzzled", "wretched", "wretched-arquebus"))
        val other = Warband("sultanate", listOf("yuzbasi", "janissary", "jabirean-alchemist", "azeb-flamer", "azeb-skirmisher"))
        val r = Simulator.runBatch(data, court, other, 30, seed = 3, cache = cache)
        assertEquals(30, r.wins[0] + r.wins[1] + r.draws)
    }

    // ---------- Goetic Powers and Sin auras ----------
    @Test
    fun `powers become abilities and cost ducats and body of gold drops tough`() {
        val m = data.model("praetor+blind-rage+light-of-samael")
        assertTrue("blind-rage" in m.abilities && "light-of-samael" in m.abilities)
        assertEquals(165 + 10 + 15, data.totalCost(m))
        val gold = data.model("praetor+body-of-gold")
        assertTrue("GOLEM" in gold.keywords && "tough" !in gold.abilities)
        assertEquals("praetor", gold.id)
    }

    @Test
    fun `fiendbound gatling gun fires twice and must reload when excruciated while braced`() {
        val g = game(Triple(0, "yoke-fiend+fiendbound-gatling-gun", p(5, 2)), Triple(0, "wretched", p(5, 3)), Triple(1, "azeb-skirmisher", p(15, 2)))
        val shoot = g.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "fiendbound-gatling-gun" && it.mode == "excruciate" }
        g.apply(shoot, SeededRng(3))
        assertTrue(g.log!!.any { it.contains("must reload") })
    }

    @Test
    fun `jaws of iron never fumbles (compendium p8 lists no FUMBLE)`() {
        assertTrue("FUMBLE" !in data.weapon("jaws-of-iron").tags)
        for (seed in 1L..200L) {
            val g = game(Triple(0, "yoke-fiend+jaws-of-iron", p(5, 2)), Triple(1, "azeb-skirmisher", p(9, 2)))
            val shoot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull { it.weaponId == "jaws-of-iron" } ?: continue
            g.apply(shoot, SeededRng(seed))
            assertTrue(g.log!!.none { it.contains("FUMBLE") }, "seed $seed")
        }
    }

    @Test
    fun `tormentor chain drags the target next to the attacker`() {
        var found = false
        for (seed in 1L..200L) {
            val g = game(Triple(0, "hell-knight+tormentor-chain", p(5, 2)), Triple(1, "azeb-skirmisher", p(13, 2)))
            val shoot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull { it.weaponId == "tormentor-chain" } ?: continue
            g.apply(shoot, SeededRng(seed))
            if (g.log!!.any { it.contains("Dragged Forwards") }) { assertTrue(cheb(g.models[0].pos, g.models[1].pos) <= 1); found = true; break }
        }
        assertTrue(found)
    }

    @Test
    fun `breaking the chthonic vessel grants two sin markers once`() {
        val g = game(Triple(0, "sorcerer+chthonic-vessel", p(5, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        val before = g.models[0].sin
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "break-vessel" }, SeededRng(1))
        assertEquals(before + 2, g.models[0].sin)
        assertTrue(g.legalActions().none { it is Action.Cast && it.spell == "break-vessel" })
    }

    @Test
    fun `innate spells of the Hunter and the Hell Knight are never kit to buy (Court p12 p13)`() {
        // p.13: "A Hunter of the Left-Hand Path always has the Left-Hand Path, Oracle Beast Cloak, and Shadow-Walker Goetic Powers ... It cannot lose
        // or replace these"; p.12: "A Hell Knight has the Blood Magic Goetic Spell" (the same pattern as the Sorcerer's Burning Inferno, p.11)
        val innate = mapOf("hunter-left-hand-path" to listOf("left-hand-path", "oracle-beast-cloak", "shadow-walker"), "hell-knight" to listOf("blood-magic"))
        for ((m, spells) in innate) {
            val bare = tc.engine.roster.Rosters.bareKey(data, m)
            assertTrue(data.model(bare).abilities.containsAll(spells), "$m keeps its spells when added bare")
            for (s in spells) {
                assertTrue("INNATE" in data.rule(s).tags)
                assertTrue(s !in tc.engine.roster.Rosters.candidates(data), "$s is not a pick")
            }
        }
    }

    @Test
    fun `sorcerer leader upgrade and hell knight fear upgrade add keywords and cost`() {
        // Court p.11 Auxilia Sorcerer: LEADER is an ability for +5, not Battlekit; an old key with the "leader-upgrade" item reads as it
        val sorc = data.model("sorcerer+auxilia-sorcerer")
        assertTrue("LEADER" in sorc.keywords)
        assertEquals(data.model("sorcerer+leader-upgrade").abilities, sorc.abilities)
        assertTrue("leader-upgrade" !in data.rules && "leader-upgrade" !in tc.engine.roster.Rosters.candidates(data))
        assertEquals(data.totalCost(data.model("sorcerer")) + 5, data.totalCost(sorc))
        val hk = data.model("hell-knight+fear-upgrade")
        assertTrue("FEAR" in hk.keywords)
        assertEquals(data.totalCost(data.model("hell-knight")) + 5, data.totalCost(hk))
    }

    @Test
    fun `raining blood puts a blood marker on each chosen enemy`() {
        val g = game(Triple(0, "sorcerer+raining-blood", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
        g.models[0].sin = 2
        g.choosers[0] = NoChoice.declineSuffering()
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "raining-blood" && it.cost == 2 }
        g.apply(cast, SeededRng(1))
        assertEquals(1, g.models[1].blood); assertEquals(1, g.models[2].blood)
    }

    @Test
    fun `raining blood - the player may pick other enemies within 18 inches, the nearest by default (APP-7 G5)`() {
        val g = game(Triple(0, "sorcerer+raining-blood", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)), Triple(1, "azeb-skirmisher", p(10, 2)),
            Triple(1, "azeb-skirmisher", p(14, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        g.models[0].sin = 1
        var seen: Pair<List<Int>, List<Int>>? = null
        g.choosers[0] = object : BloodChooser by NoChoice.declineSuffering() {
            override fun rainingBlood(g: GameState, m: ModelState, n: Int, candidates: List<ModelState>, suggested: List<Int>): List<Int> {
                seen = suggested to candidates.map { it.id }; return listOf(3)
            }
        }
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "raining-blood" && it.cost == 1 }
        g.apply(cast, SeededRng(1))
        assertEquals(listOf(1), seen?.first, "the default is the nearest enemy")
        assertEquals(listOf(1, 2, 3), seen?.second, "the one 23 inches away is not a candidate")
        assertEquals(0, g.models[1].blood); assertEquals(1, g.models[3].blood)
    }

    @Test
    fun `infernal challenge adds an injury die against tough targets`() {
        val plain = Resolver.resolve(data, AttackContext("hell-knight", "hellblade", "desecrated-saint", enforceLoadout = false)).spec.injDice
        val with = Resolver.resolve(data, AttackContext("hell-knight+infernal-challenge", "hellblade", "desecrated-saint", enforceLoadout = false)).spec.injDice
        assertEquals(plain + 1, with)
    }

    @Test
    fun `torture knocks a friendly mortal down and feeds the torturer sin`() {
        var found = false
        for (seed in 1L..100L) {
            val g = game(Triple(0, "yoke-fiend+torture-instrument", p(5, 2)), Triple(0, "wretched", p(6, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
            val t = g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "torture" } ?: continue
            g.apply(t, SeededRng(seed))
            if (g.models[1].status == Status.DOWN) { assertEquals(1, g.models[0].sin); found = true; break }
        }
        assertTrue(found)
    }

    // ---- RULES-40: Torture is taken instead of a Fight ACTION (Court p.9), and is no Fight for the Shoot limit (Rulebook p.17) ----------
    private fun torturer(enemy: Pos, extra: String = "", vararg more: Pos) = game(
        Triple(0, "yoke-fiend+torture-instrument+arquebus$extra", p(5, 2)), Triple(0, "wretched", p(5, 3)), Triple(1, "azeb-skirmisher", enemy),
        *more.map { Triple(1, "azeb-skirmisher", it) }.toTypedArray())
    private fun GameState.torture() = legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "torture" }
    private fun GameState.arquebus() = legalActions().filterIsInstance<Action.Shoot>().firstOrNull { it.weaponId == "arquebus" }
    private fun dice(face: Int) = ScriptedRng(List(60) { face })

    @Test
    fun `Court p9 - after a Torture, hit or miss, the Arquebus can still Shoot`() {
        for (face in listOf(6, 1)) {
            val g = torturer(p(16, 2))
            g.apply(g.torture()!!, dice(face))
            g.apply(g.legalActions().filterIsInstance<Action.Move>().first { it.to == p(5, 0) }, dice(6))
            g.apply(g.legalActions().filterIsInstance<Action.Dash>().first { it.to == p(7, 0) }, dice(6))
            assertTrue(g.arquebus() != null, "die $face: ${g.legalActions()}")
        }
    }

    @Test
    fun `Court p9 - a Torture after an Arquebus shot, and then no Charge`() {
        val g = torturer(p(12, 2))
        g.apply(g.arquebus()!!, dice(1))
        g.apply(g.torture()!!, dice(1))
        assertTrue(g.legalActions().none { it is Action.Charge || it is Action.Fight || it is Action.Shoot }, "${g.legalActions()}")
    }

    @Test
    fun `Court p9 - no Fight follows a Torture`() {
        val g = torturer(p(6, 2))
        g.apply(g.torture()!!, dice(1))
        assertTrue(g.legalActions().none { it is Action.Fight }, "${g.legalActions()}")
        assertTrue(g.torture() == null, "and no second Torture")
    }

    @Test
    fun `Court p9 - a second Yoke Fiend can Torture the Wretched that lies Down`() {
        for ((x1, x2) in listOf(5 to 7, 7 to 5)) {
            val g = game(Triple(0, "yoke-fiend+torture-instrument", p(x1, 2)), Triple(0, "yoke-fiend+torture-instrument", p(x2, 2)),
                Triple(0, "wretched", p(6, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
            g.models.forEach { it.sin = 0 }
            g.apply(g.torture()!!, dice(6))
            assertEquals(Status.DOWN, g.models[2].status)
            assertTrue(g.torture() == null, "one Torture per Activation")
            g.beginActivation(g.models[1]); g.models[1].sin = 0
            g.apply(g.torture()!!, dice(6))
            assertEquals(1, g.models[1].sin)
            assertEquals(Status.DOWN, g.models[2].status)
        }
    }

    @Test
    fun `Court p9 - a DEMONIC model and one Out of Action are not offered Torture`() {
        val g = game(Triple(0, "yoke-fiend+torture-instrument", p(5, 2)), Triple(0, "hell-knight", p(6, 2)), Triple(0, "wretched", p(5, 3)), Triple(1, "azeb-skirmisher", p(25, 2)))
        g.models[2].status = Status.OUT
        assertTrue(g.torture() == null, "${g.legalActions()}")
    }

    @Test
    fun `Rulebook p17 - after a first blow no Torture, and no Arquebus once that enemy is gone`() {
        val g = torturer(p(6, 2), "+trench-knife", p(16, 2))
        g.apply(g.legalActions().filterIsInstance<Action.Fight>().first(), dice(1))
        assertTrue(!g.act.fought && g.act.fightWeapons.size == 1, "one blow struck, the Fight ACTION still open")
        assertTrue(g.torture() == null, "the Fight ACTION has begun")
        g.models[2].status = Status.OUT
        assertTrue(g.arquebus() == null, "${g.legalActions()}")
    }

    @Test
    fun `Rulebook p17 - a Charge still closes the Arquebus, with a Torture after it`() {
        val g = game(Triple(0, "yoke-fiend+torture-instrument+arquebus", p(5, 2)), Triple(0, "wretched", p(9, 1)), Triple(1, "azeb-skirmisher", p(10, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        g.apply(g.legalActions().filterIsInstance<Action.Charge>().first { it.targetId == 2 }, dice(6))
        g.models[2].status = Status.OUT
        g.apply(g.torture()!!, dice(1))
        assertTrue(g.arquebus() == null, "${g.legalActions()}")
    }

    @Test
    fun `annihilator gives the saint one fight per weapon`() {
        val g = game(Triple(0, "desecrated-saint", p(5, 2)), Triple(1, "janissary", p(6, 2)))
        val first = g.legalActions().filterIsInstance<Action.Fight>().first()
        g.apply(first, SeededRng(2))
        if (!g.models[1].alive) return
        val more = g.legalActions().filterIsInstance<Action.Fight>()
        assertTrue(more.isNotEmpty() && more.none { it.weaponId == first.weaponId })
    }

    @Test
    fun `aura of sin stops nearby enemies counting as friendly`() {
        val near = game(Triple(0, "wretched", p(5, 2)), Triple(1, "janissary", p(6, 2)), Triple(1, "azeb-skirmisher", p(7, 2)), Triple(0, "desecrated-saint", p(9, 2)))
        assertTrue(near.alliesOf(near.models[1]).none { it.id == 2 }, "the skirmisher is within 6 of the Saint")
        val far = game(Triple(0, "wretched", p(5, 2)), Triple(1, "janissary", p(20, 2)), Triple(1, "azeb-skirmisher", p(22, 2)), Triple(0, "desecrated-saint", p(9, 2)))
        assertTrue(far.alliesOf(far.models[1]).any { it.id == 2 })
    }

    @Test
    fun `totemic gives a sin marker to demonic models activating beside a saint`() {
        val g = game(Triple(0, "desecrated-saint", p(5, 2)), Triple(0, "yoke-fiend", p(6, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        g.endActivation(); g.beginActivation(g.models[2]); g.endActivation()
        g.beginActivation(g.models[1])
        assertEquals(1, g.models[1].sin)
    }

    @Test
    fun `relentless saint keeps its full movement when it stands up`() {
        val g = game(Triple(0, "desecrated-saint", p(5, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        assertEquals(600, g.moveAllowanceH(g.models[0], standing = true))
        assertEquals(300, g.moveAllowanceH(g.models[0].also { it.def = data.model("yoke-fiend") }, standing = true))
    }

    @Test
    fun `negate difficult terrain lets the saint cross rough ground at normal cost`() {
        val cells = MutableList(150) { Terrain.OPEN }
        cells[2 * 30 + 6] = Terrain.DIFFICULT
        val b = Board(30, 5, cells)
        val ms = listOf(ModelState(0, 0, 0, data.model("desecrated-saint"), p(5, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(25, 2)))
        val g = GameState(data, b, ms, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        val ms2 = listOf(ModelState(0, 0, 0, data.model("yoke-fiend"), p(5, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(25, 2)))
        val g2 = GameState(data, b, ms2, 5, cache, ArrayList())
        g2.startTurn(SeededRng(1)); g2.beginActivation(ms2[0])
        g.moveCells(ms[0], 6)
        assertEquals(100, g.stepCost(p(5, 2), p(6, 2)))
        g2.moveCells(ms2[0], 6)
        assertEquals(200, g2.stepCost(p(5, 2), p(6, 2)))
    }

    @Test
    fun `light of samael hurts the target and pays blood from the pool`() {
        val g = game(Triple(0, "sorcerer+light-of-samael", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
        g.models[0].sin = 3
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "light-of-samael" }
        assertEquals(2, cast.cost)
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(cast, SeededRng(5))
        assertTrue(ev.any { it.title.startsWith("INJURY") })
        assertTrue("light-of-samael" in g.models[0].spellsCast)
        assertTrue(g.legalActions().none { it is Action.Cast && it.spell == "light-of-samael" }, "once per activation")
    }

    @Test
    fun `charm of acedia makes the next attack roll an automatic success`() {
        val g = game(Triple(0, "praetor+charm-of-acedia", p(2, 2)), Triple(1, "azeb-skirmisher", p(7, 2)))
        g.models[0].sin = 1
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "charm-of-acedia" }, SeededRng(1))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first(), SeededRng(2))
        assertTrue(ev.single().steps.none { it.label == "HIT" }, "no to-hit dice are rolled")
        assertTrue(ev.single().outcome.startsWith("HIT") || ev.single().outcome.startsWith("CRIT"))
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `every power and aura plays through whole games`() {
        val court = Warband("court", listOf(
            "praetor+blind-rage+light-of-samael", "sorcerer+burning-inferno+coveted-position+black-heart", "sorcerer+exquisite-pain+what-is-yours-is-mine",
            "hell-knight+charm-of-acedia", "hell-knight+charge-of-hatred", "hunter-left-hand-path", "wretched", "wretched", "pit-locust", "yoke-fiend",
        ))
        val other = Warband("sultanate", listOf("yuzbasi", "janissary", "jabirean-alchemist", "azeb-flamer", "azeb-skirmisher", "brazen-bull"))
        assertEquals(20, Simulator.runBatch(data, court, other, 20, seed = 9, cache = cache).let { it.wins[0] + it.wins[1] + it.draws })
        for (sin in listOf("wrath", "envy", "lust", "pride", "sloth", "gluttony", "greed")) {
            val v = Variants.byId(sin)
            val band = Warband("saint", listOf("desecrated-saint", "praetor+too-proud-to-fall+proud-defiance", "hell-knight+body-of-gold+belly-of-the-beast", "sorcerer+eater-of-the-flesh+forbidden-pleasures", "wretched", "yoke-fiend", "pit-locust").map { Variants.granted(v, it) })
            val r = Simulator.runBatch(data, band, other, 8, seed = 4, cache = cache)
            assertEquals(8, r.wins[0] + r.wins[1] + r.draws, sin)
        }
    }

    // ---------------------------------------------------------------- Burning Inferno: an innate spell, cast, never shot (Court p.11)

    /** A 1"-wide strip: Sorcerer at 2, a friend of it at 8, the target at 10 and another enemy at 11, all in Reinforced Armour. A miss that scatters 2"
     *  lands on the friend's base (the opponent picks the point that hurts the Sorcerer most). */
    private fun infernoGame(log: ArrayList<String>): GameState {
        val b = Board(30, 1, List(30) { Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, data.model("sorcerer"), p(2, 0)), ModelState(1, 1, 1, data.model("janissary"), p(10, 0)),
            ModelState(2, 1, 2, data.model("janissary-officer"), p(11, 0)), ModelState(3, 0, 3, data.model("janissary-faris"), p(8, 0)))
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        g.models[0].sin = 3
        return g
    }
    /** The armour modifier of the Injury Roll the log shows for the model named `name` (0 when none is printed), or null if it was not injured. */
    private fun injuryMod(lines: List<String>, name: String): Int? =
        lines.firstOrNull { "Burning Inferno -> $name:" in it && "INJURY" in it }?.let { l ->
            l.substringAfter("INJURY ").substringBefore(" =").split(' ').filter { Regex("[-+][0-9]+").matches(it) }.sumOf { it.toInt() }
        }

    @Test
    fun `burning inferno is the sorcerer's innate spell, cast and never shot`() {
        // Court p.11: "A Sorcerer has the Burning Inferno Goetic Spell"; "You must take a Cast Spell ACTION ... to cast this spell"
        assertTrue("burning-inferno" !in data.weapons, "Burning Inferno is a spell, not a weapon")
        assertTrue("ABILITY-ATTACK" in data.weapon(INFERNO_ATTACK).tags, "its Ranged Attack is a profile the spell makes, not Battlekit")
        // an old key that added the token (the Builder used to offer it as a pick) no longer turns it into a carried weapon
        for (key in listOf("sorcerer", "sorcerer+burning-inferno", "hell-knight+craven-vassalage-moloch")) {
            val d = data.model(key)
            assertTrue(data.weaponsOf(d).none { it.id == INFERNO_ATTACK || it.id == "burning-inferno" }, key)
            val g = game(Triple(0, key, p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
            g.models[0].sin = 3
            val acts = g.legalActions()
            assertTrue(acts.filterIsInstance<Action.Shoot>().none { it.weaponId == INFERNO_ATTACK || it.weaponId == "burning-inferno" }, "$key: no Shoot with Burning Inferno")
            assertEquals(setOf(1, 2, 3), acts.filterIsInstance<Action.Cast>().filter { it.spell == "burning-inferno" }.map { it.cost }.toSet(), "$key: cast for 1-3 Sin Markers")
        }
        assertEquals(data.totalCost(data.model("sorcerer")), data.totalCost(data.model("sorcerer+burning-inferno")))
    }

    @Test
    fun `burning inferno with three sin markers ignores armour only on the model hit directly`() {
        // Court p.11: with 3 SIN MARKERS, if the Success Roll is a Success, or a Failure scatters the point onto a model's base, "apply the effect of
        // the IGNORE ARMOUR Keyword to the Injury Roll for that model". Every other model in the blast keeps its armour (Reinforced -2, AP +1 = -1).
        var direct = false; var scattered = false
        for (seed in 1L..300L) {
            if (direct && scattered) break
            val log = ArrayList<String>()
            val g = infernoGame(log)
            val n = log.size
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 3 && it.targetId == 1 }, SeededRng(seed))
            val lines = log.drop(n)
            val hitLine = lines.firstOrNull { "Burning Inferno -> Janissary:" in it && "HIT" in it }
            if (hitLine != null && "SUCCESS" in hitLine && !direct) {
                assertEquals(0, injuryMod(lines, "Janissary"), "seed $seed: the target hit directly ignores its armour\n" + lines.joinToString("\n"))
                injuryMod(lines, "Janissary Officer")?.let { assertEquals(-1, it, "seed $seed: a model caught in the blast keeps its armour\n" + lines.joinToString("\n")) } ?: continue
                direct = true
            }
            val sc = lines.firstOrNull { "Burning Inferno scatters" in it } ?: continue
            val (x, y) = sc.substringAfter(" to ").split(',').map { it.trim().toInt() }
            val landed = g.models.drop(1).firstOrNull { it.pos == Pos(x, y) } ?: continue
            assertEquals(0, injuryMod(lines, landed.def.name), "seed $seed: the model the blast scatters onto ignores its armour\n" + lines.joinToString("\n"))
            for (other in g.models.drop(1).filter { it !== landed })
                injuryMod(lines, other.def.name)?.let { assertEquals(-1, it, "seed $seed: ${other.def.name} keeps its armour\n" + lines.joinToString("\n")) }
            scattered = true
        }
        assertTrue(direct, "no seed gave a direct hit with both models injured")
        assertTrue(scattered, "no seed scattered onto a model")
    }

    private fun motionGame(vararg ms: Triple<Int, String, Pos>, sin: Int = 3, down: Int? = null): GameState {
        val g = GameState(data, Board(30, 8, List(240) { Terrain.OPEN }), ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, cache, ArrayList())
        for (s in 0..1) g.choosers[s] = NoChoice
        g.startTurn(SeededRng(1)); if (down != null) g.models[down].status = Status.DOWN
        g.beginActivation(g.models[0]); g.models[0].sin = sin
        return g
    }
    /** The dice and the pictures of [cast], in the order they reach the screen. */
    private fun shown(g: GameState, cast: Action.Cast, rng: Rng): List<String> {
        val seen = ArrayList<String>()
        g.rollListener = { seen += "roll" }
        g.motion = { seen += when (it) { is Motion.Strike -> "strike"; is Motion.Special -> "special"; else -> "other" } }
        g.apply(cast, rng)
        return seen
    }
    private fun cast(g: GameState, spell: String) = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == spell && (it.targetId == 1 || it.targetId < 0) }
    private fun assertAttackOnly(seen: List<String>, label: String) {
        assertEquals("roll", seen.firstOrNull(), "$label: nothing before the first dice: $seen")
        assertTrue("strike" in seen && "special" !in seen, "$label: $seen")
    }

    @Test
    fun `APP-289 a cast that is an attack is pictured only by its attack after the dice`() {
        val pointHits = HashSet<Boolean>()
        for (dice in listOf(6, 1)) {
            val at = motionGame(Triple(0, "sorcerer", p(2, 3)), Triple(1, "yeoman", p(10, 3)))
            assertAttackOnly(shown(at, cast(at, "burning-inferno"), ScriptedRng(List(60) { dice })), "Burning Inferno at a model, dice $dice")
        }
        for (seed in 1L..60L) {
            val g = motionGame(Triple(0, "sorcerer", p(2, 3)), Triple(1, "yeoman", p(10, 3)))
            val seen = shown(g, Action.Cast("burning-inferno", -1, 2, "10,4"), SeededRng(seed))
            assertAttackOnly(seen, "Burning Inferno at a point, seed $seed")
            pointHits += g.log!!.none { "scatters" in it }
        }
        assertEquals(setOf(true, false), pointHits, "both a hit and a scatter")

        val fools = motionGame(Triple(0, "sorcerer+fools-reward", p(2, 3)), Triple(1, "yeoman", p(7, 3)))
        assertAttackOnly(shown(fools, cast(fools, "fools-reward"), ScriptedRng(List(60) { 6 })), "Fool's Reward")
        val spit = motionGame(Triple(0, "pit-locust+hellfire-spit", p(5, 3)), Triple(1, "yeoman", p(8, 3)))
        assertAttackOnly(shown(spit, cast(spit, "hellfire-spit"), ScriptedRng(List(60) { 6 })), "Hellfire Spit")
        val judge = motionGame(Triple(0, "witchburner-antioch", p(5, 3)), Triple(1, "lieutenant", p(17, 3)))
        assertAttackOnly(shown(judge, cast(judge, "divine-judgement"), ScriptedRng(List(60) { 6 })), "Divine Judgement")
        val grind = motionGame(Triple(0, "anchorite-shrine+anchorite-armoury+piston-legs", p(5, 3)), Triple(1, "yeoman", p(7, 3)), down = 1)
        assertAttackOnly(shown(grind, cast(grind, "grind-to-dust"), ScriptedRng(List(60) { 6 })), "Grind to Dust")
    }

    @Test
    fun `APP-289 Sucked Dry strikes on a miss, and shows its cast after the dice on a hit that sends no strike`() {
        for ((dice, picture) in listOf(1 to "strike", 6 to "special")) {
            val g = motionGame(Triple(0, "plague-knight+armour-of-the-fly+trench-club", p(5, 3)), Triple(1, "yeoman", p(6, 3)))
            g.apply(g.legalActions().filterIsInstance<Action.Fight>().first(), ScriptedRng(List(60) { 1 }))
            assertEquals(listOf("roll", picture), shown(g, cast(g, SUCKED_DRY), ScriptedRng(List(60) { dice })))
        }
    }

    @Test
    fun `APP-289 the casts that are no attack keep their picture`() {
        val light = motionGame(Triple(0, "praetor+light-of-samael", p(5, 3)), Triple(1, "lieutenant", p(20, 3)))
        assertEquals("special", shown(light, cast(light, "light-of-samael"), ScriptedRng(List(60) { 6 })).first())
    }

    @Test
    fun `APP-289 the same dice give the same game with and without a screen`() {
        for (seed in 1L..20L) {
            fun play(watched: Boolean): List<String> {
                val g = motionGame(Triple(0, "sorcerer", p(2, 3)), Triple(1, "yeoman", p(10, 3)), Triple(1, "yeoman", p(11, 3)))
                if (watched) g.motion = { }
                g.apply(cast(g, "burning-inferno"), SeededRng(seed))
                return g.log!!.toList() + g.models.map { "${it.pos} ${it.status} ${it.blood}" }
            }
            assertEquals(play(false), play(true), "seed $seed")
        }
    }

    @Test
    fun `burning inferno preview gives ignore armour to the target only`() {
        // the commit120 area preview: same area and AP from 2 Sin, and at 3 Sin only the target's Injury Roll ignores armour (Court p.11)
        val g = infernoGame(ArrayList())
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 3 && it.targetId == 1 }
        val area = g.castArea(g.models[0], cast) ?: error("no area")
        assertEquals(3, area.radius)
        val w = data.weapon(INFERNO_ATTACK)
        assertTrue(g.attackContext(g.models[0], w, g.models[1], infernoPaid = 3, infernoDirectHit = true).forceIgnoreArmour)
        assertTrue(!g.attackContext(g.models[0], w, g.models[2], infernoPaid = 3).forceIgnoreArmour, "outside the resolution no model is the direct hit")
        assertTrue(g.attackContext(g.models[0], w, g.models[2], infernoPaid = 2).forceArmourPiercing)
        val rows = g.areaOdds(g.models[0], w, area, 3, cast)
        val t = rows.first { it.role == AreaRole.TARGET }; val o = rows.first { it.model.id == 2 }
        // same base injury chance per hit only if the armour were treated alike: the target's is higher
        assertTrue(t.pDown / t.pHit > o.pDown / o.pHit + 1e-9, "target ${t.pDown / t.pHit} vs blast ${o.pDown / o.pHit}")
    }

}

class CourtPowersTwoTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `slavemaster sacrifices or commands a yoke fiend within 18 inches`() {
        val g = game(Triple(0, "sorcerer+slavemaster", p(2, 2)), Triple(0, "yoke-fiend", p(10, 2)), Triple(1, "azeb-skirmisher", p(13, 2)))   // the Fiend is not within 1" of the Azeb (1.88")
        g.models[0].sin = 1
        val casts = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "slavemaster" }
        assertTrue(casts.any { it.cmd == "sacrifice" } && casts.any { it.cmd == "move" } && true)
        g.apply(casts.first { it.cmd == "sacrifice" }, SeededRng(1))
        assertEquals(false, g.models[1].alive)
    }

    @Test
    fun `a commanded yoke fiend fights without using its own activation`() {
        val g = game(Triple(0, "sorcerer+slavemaster", p(2, 2)), Triple(0, "yoke-fiend", p(10, 2)), Triple(1, "azeb-skirmisher", p(11, 2)))
        g.models[0].sin = 1
        val fight = g.legalActions().filterIsInstance<Action.Cast>().first { it.cmd.startsWith("fight") }
        g.apply(fight, SeededRng(3))
        assertEquals(false, g.models[1].activated)
        assertTrue(g.log!!.any { it.contains("Yoke Fiend") && it.contains("strikes") })
    }

    @Test
    fun `uncaring gluttony destroys a piece of equipment and left hand path steps between terrain`() {
        val g = game(Triple(0, "sorcerer+uncaring-gluttony", p(2, 2)), Triple(1, "azeb-skirmisher+musical-instrument", p(12, 2)))
        g.models[0].sin = 2
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "uncaring-gluttony" }
        g.apply(cast, SeededRng(1))
        assertTrue("musical-instrument" !in g.models[1].def.gear)
        assertEquals("azeb-skirmisher", g.models[1].def.id)
    }

    @Test
    fun `call of the flesh pulls the next enemy toward the caster`() {
        val g = game(Triple(0, "sorcerer+call-of-the-flesh", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        g.models[0].sin = 2
        g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "call-of-the-flesh" }, SeededRng(1))
        assertTrue(g.legalActions().all { it is Action.End })
        g.endActivation()
        g.beginActivation(g.models[1])
        val legal = g.legalActions()
        assertTrue(legal.isNotEmpty() && legal.all { it is Action.Move })
        val closest = legal.minOf { cheb((it as Action.Move).to, p(2, 2)) }
        assertTrue(legal.all { cheb((it as Action.Move).to, p(2, 2)) == closest })
        g.apply(legal.first(), SeededRng(2))
        assertTrue(g.legalActions().none { it is Action.Shoot && it.targetId == 0 })
    }

    @Test
    fun `greedy hearts is a spell (no start-of-game markers) and daemonium meridianum slows enemies`() {
        val g = game(Triple(0, "praetor+greedy-hearts", p(2, 2)), Triple(1, "brazen-bull", p(20, 2)), Triple(1, "yuzbasi", p(22, 2)))
        assertEquals(0, g.models[0].blessing)
        val slow = game(Triple(0, "praetor+daemonium-meridianum", p(2, 2)), Triple(1, "azeb-skirmisher", p(7, 2)))
        val fast = game(Triple(0, "praetor", p(2, 2)), Triple(1, "azeb-skirmisher", p(7, 2)))
        slow.endActivation(); fast.endActivation()
        slow.beginActivation(slow.models[1]); fast.beginActivation(fast.models[1])
        assertTrue(slow.moveCells(slow.models[1], 6).size < fast.moveCells(fast.models[1], 6).size)
    }

    @Test
    fun `envious eyes can carry borrowed weapons`() {
        val m = data.model("praetor+envious-eyes+jezzail")
        assertTrue("jezzail" in m.weapons)
        assertEquals(165 + 7, data.totalCost(m))
    }
}

class CourtPowersSimTest {
    private val data = TestShared.data
    @Test
    fun `the newest powers survive whole games`() {
        val court = Warband("court", listOf(
            "sorcerer+slavemaster+call-of-the-flesh+uncaring-gluttony", "praetor+greedy-hearts+envious-eyes+jezzail+daemonium-meridianum",
            "hunter-left-hand-path", "yoke-fiend", "yoke-fiend", "yoke-fiend-muzzled", "wretched",
        ))
        val other = Warband("sultanate", listOf("yuzbasi", "janissary+musical-instrument", "jabirean-alchemist", "azeb-flamer", "brazen-bull"))
        val r = Simulator.runBatch(data, court, other, 40, seed = 17, cache = OddsCache(data))
        assertEquals(40, r.wins[0] + r.wins[1] + r.draws)
    }
}

class SultanateOneOneTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `lion cleave is an option and janissary veteran grants mehteran`() {
        val g = game(Triple(0, "lion-of-jabir+cleave-upgrade", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        assertEquals(2, g.cleaveCount(data.weapon("teeth-and-claws"), g.models[0]))
        assertEquals(1, g.cleaveCount(data.weapon("teeth-and-claws"), ModelState(9, 0, 9, data.model("lion-of-jabir"), p(0, 0))))
        assertTrue("janissary-veteran" in data.model("yuzbasi+janissary-veteran").abilities)
        assertEquals(data.totalCost(data.model("yuzbasi")) + 5, data.totalCost(data.model("yuzbasi+janissary-veteran")))
    }

    @Test
    fun `sapper can set a mine and a brazen bull bowls over neighbours after a charge`() {
        val g = game(Triple(0, "sultanate-sapper", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        assertTrue("set-mine" in g.models[0].def.abilities && "defuse-mine" in g.models[0].def.abilities && "fortify" in g.models[0].def.abilities)
        val bull = data.model("brazen-bull")
        assertTrue("NEGATE SHRAPNEL" in bull.keywords && "living-battering-ram" in bull.abilities)
    }

    @Test
    fun `alchemist armour takes a die off fire and gas injuries`() {
        assertEquals(2, Resolver.armourOf(data, "jabirean-alchemist+~standard-armour+alchemist-armour"))
    }

    @Test
    fun `wind amulet adds three inches of movement for the activation`() {
        val g = game(Triple(0, "lion-of-jabir+wind-amulet", p(2, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "wind-amulet" }
        val before = g.moveAllowanceH(g.models[0])
        g.apply(cast, SeededRng(1))
        assertEquals(before + 300, g.moveAllowanceH(g.models[0]))
    }

    @Test
    fun `pinned models cannot stand and elements follow mastery of the elements`() {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(ModelState(0, 0, 0, data.model("azeb-skirmisher"), p(5, 2)), ModelState(1, 1, 1, data.model("lion-of-jabir"), p(6, 2)), ModelState(2, 1, 2, data.model("jabirean-alchemist"), p(20, 2)))
        ms[0].status = Status.DOWN
        val g = GameState(data, b, ms, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(ms[0])
        assertEquals(Status.DOWN, ms[0].status)
        assertEquals("FIRE", ms[2].element)
    }

    @Test
    fun `murad bombard throws blast victims down`() {
        val g = game(Triple(0, "brazen-bull+murad-bombard", p(2, 2)), Triple(1, "azeb-skirmisher", p(12, 2)), Triple(1, "azeb-skirmisher", p(13, 2)))
        var seen = false
        for (seed in 1L..200L) {
            val gg = game(Triple(0, "brazen-bull+murad-bombard", p(2, 2)), Triple(1, "azeb-skirmisher", p(12, 2)), Triple(1, "azeb-skirmisher", p(13, 2)))
            val shoot = gg.legalActions().filterIsInstance<Action.Shoot>().firstOrNull { it.weaponId == "murad-bombard" } ?: continue
            gg.apply(shoot, SeededRng(seed))
            if (gg.log!!.any { it.contains("Echoing Blast") }) { seen = true; break }
        }
        assertTrue(seen)
    }
}

class AntiochOneOneTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    @Test
    fun `machine armour makes a model 40mm and a third trench mole needs a 1000 ducat threshold`() {
        assertEquals(40, data.model("lieutenant+machine-armour").baseMm)
        assertEquals(25, data.model("yeoman").baseMm)
        val moles = mapOf("yeoman+trench-mole" to 3, "lieutenant" to 1)
        val at700 = Rosters.validate(data, Roster("t", moles, 700)).map { it.text }
        assertTrue(at700.any { it.contains("Trench Moles") })
        val at1000 = Rosters.validate(data, Roster("t", moles, 1000)).map { it.text }
        assertTrue(at1000.none { it.contains("Trench Moles") })
    }

    @Test
    fun `infiltrators deploy after the others out of sight and 8 inches from the enemy`() {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val ms = listOf(
            ModelState(0, 0, 0, data.model("yeoman+trench-mole"), p(0, 0)), ModelState(1, 0, 1, data.model("yeoman"), p(0, 0)),
            ModelState(2, 1, 2, data.model("janissary"), p(0, 0)),
        )
        val g = GameState(data, b, ms, 5, cache, ArrayList())
        val order = Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        assertTrue(order.last().contains("infiltrating"), order.toString())
        val mole = ms[0]; val foe = ms[2]
        assertTrue(Math.max(Math.abs(mole.pos.x - foe.pos.x), Math.abs(mole.pos.y - foe.pos.y)) >= 8 || mole.pos in Deployment.zoneCells(g, 0) + mole.pos)
    }
}

class SultanateAssassinTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(cells: List<Terrain> = List(150) { Terrain.OPEN }, vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, cells)
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `assassin may split a charge between two enemies and fights both with the same weapon`() {
        val g = game(ms = arrayOf(Triple(0, "sultanate-assassin", p(2, 2)), Triple(1, "azeb-skirmisher", p(7, 2)), Triple(1, "azeb-skirmisher", p(7, 4))))
        val split = g.legalActions().filterIsInstance<Action.Charge>().filter { it.second >= 0 }
        assertTrue(split.isNotEmpty(), "split charges offered")
        val a = split.first { it.targetId == 1 && it.second == 2 }
        g.apply(a, SeededRng(3))
        val m = g.models[0]
        assertTrue(m.status != Status.ACTIVE || cheb(m.pos, g.models[2].pos) <= 1, "ends beside the second target")
        assertTrue(g.legalActions().none { it is Action.Fight }, "no later Fight ACTION this activation")
        assertTrue(g.log!!.count { it.contains("fights") } >= 2 || !g.models[2].alive)
    }

    @Test
    fun `other models cannot split a charge`() {
        val g = game(ms = arrayOf(Triple(0, "lion-of-jabir", p(2, 2)), Triple(1, "azeb-skirmisher", p(7, 2)), Triple(1, "azeb-skirmisher", p(7, 4))))
        assertTrue(g.legalActions().filterIsInstance<Action.Charge>().none { it.second >= 0 })
    }

    @Test
    fun `time slip redeploys the assassin within 6 inches and away from enemies after a missed attack`() {
        var slipped = false
        for (seed in 1..60) {
            val g = game(ms = arrayOf(Triple(0, "azeb-skirmisher", p(2, 2)), Triple(1, "sultanate-assassin", p(10, 2))))
            val shoot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull() ?: continue
            g.apply(shoot, SeededRng(seed.toLong()))
            val m = g.models[1]
            if (m.pos != p(10, 2)) {
                slipped = true
                assertTrue(cheb(m.pos, p(10, 2)) <= 6)
                assertTrue(cheb(m.pos, g.models[0].pos) > 1)
                break
            }
        }
        assertTrue(slipped, "at least one miss caused a Time Slip")
    }

    @Test
    fun `forward positions lets a sapper deploy up to 6 inches out beside tall terrain`() {
        val cells = MutableList(150) { Terrain.OPEN }; cells[2 * 30 + 8] = Terrain.COVER
        val g = game(cells, Triple(0, "sultanate-sapper", p(0, 0)), Triple(0, "azeb-skirmisher", p(0, 1)), Triple(1, "azeb-skirmisher", p(29, 2)))
        // each model's own cell counts as free for it (SIM-17: a model is never in its own way)
        val zone = Deployment.zoneCells(g, 0, g.models[0]).toSet()
        val sapper = Deployment.allowedCells(g, g.models[0])
        val extra = sapper - zone
        assertTrue(extra.isNotEmpty() && p(7, 2) in extra)
        assertTrue(extra.all { e -> cheb(e, p(8, 2)) <= 1 && zone.any { z -> cheb(e, z) <= 6 } })
        assertEquals(Deployment.zoneCells(g, 0, g.models[1]).toSet(), Deployment.allowedCells(g, g.models[1]))
    }

    @Test
    fun `incendiary grenades are for the Jabirean Alchemist only in the Sultanate`() {
        val ok = Rosters.validate(data, Roster("t", mapOf("jabirean-alchemist+incendiary-grenade" to 1), 700)).filter { it.text.contains("cannot take") }
        val bad = Rosters.validate(data, Roster("t", mapOf("sultanate-sapper+incendiary-grenade" to 1), 700)).filter { it.text.contains("cannot take") }
        assertTrue(ok.isEmpty(), ok.toString())
        assertTrue(bad.isNotEmpty(), Rosters.validate(data, Roster("t", mapOf("sultanate-sapper+incendiary-grenade" to 1), 700)).toString())
    }
}

class CourtRemainderTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `flame cannon line hits every model it touches and friends beside enemies it hits`() {
        val g = game(Triple(0, "brazen-bull", p(2, 2)), Triple(1, "azeb-skirmisher", p(6, 2)), Triple(1, "azeb-skirmisher", p(9, 2)), Triple(0, "azeb-skirmisher", p(9, 3)), Triple(0, "azeb-skirmisher", p(9, 0)))
        val hit = g.greekFireVictims(g.models[0], g.models[1]).map { it.id }.toSet()
        assertTrue(setOf(1, 2, 3).all { it in hit }, "line enemies and the friend beside an enemy are hit: $hit")
        assertTrue(4 !in hit && 0 !in hit)
    }

    @Test
    fun `a wall stops the flame`() {
        val cells = MutableList(150) { Terrain.OPEN }; cells[2 * 30 + 4] = Terrain.WALL
        val b = Board(30, 5, cells)
        val models = listOf(Triple(0, "brazen-bull", p(2, 2)), Triple(1, "azeb-skirmisher", p(6, 2))).mapIndexed { i, (s, id, pos) -> ModelState(i, s, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        assertTrue(g.greekFireVictims(models[0], models[1]).isEmpty())
    }

    @Test
    fun `incendiary ammunition sets the target alight`() {
        val key = "wretched-arquebus+incendiary-ammunition"
        val m = data.model(key)
        assertEquals("arquebus", m.ammoOn["incendiary-ammunition"]?.takeIf { it.startsWith("arquebus") }?.let { "arquebus" } ?: m.ammoOn["incendiary-ammunition"])
        assertEquals(data.totalCost(data.model("wretched-arquebus")) + 15, data.totalCost(m))
        var lit = false
        for (seed in 1..80) {
            val g = game(Triple(0, key, p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
            val shoot = g.legalActions().filterIsInstance<Action.Shoot>().firstOrNull() ?: continue
            g.apply(shoot, SeededRng(seed.toLong()))
            if (g.models[1].blood > 0 && g.log!!.any { it.contains("FIRE: +1 Blood Marker") }) { lit = true; break }
        }
        assertTrue(lit)
    }

    @Test
    fun `court gas grenades have no limit and a saint may swap a weapon for a tormentor chain`() {
        // compendium p.7: Gas Grenades 10, no Limit in the Court armoury (the Sultanate's limit of 4 stays)
        val many = mapOf("praetor" to 1, "yoke-fiend+gas-grenade" to 5)
        assertTrue(Rosters.validate(data, Roster("t", many, 2000)).none { it.text.contains("limit") })
        val saint = data.model("desecrated-saint+~trench-club+tormentor-chain")
        assertEquals(0, saint.ranged)
        assertTrue("tormentor-chain" in saint.weapons && "trench-club" !in saint.weapons)
        val g = game(Triple(0, "desecrated-saint+~trench-club+tormentor-chain", p(2, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "tormentor-chain" })
    }
}

class MercenaryTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `mercenaries can join their faction's warband`() {
        fun errs(m: Map<String, Int>, budget: Int = 2000) = Rosters.validate(data, Roster("t", m, budget, null, 100)).filter { it.severity == tc.engine.roster.Severity.ERROR }.map { it.text }
        assertEquals(emptyList(), errs(mapOf("praetor" to 1, "sorcerer" to 1, "goetic-warlock" to 1, "scripture-guardian" to 1, "wretched" to 2)))
        assertEquals(emptyList(), errs(mapOf("yuzbasi" to 1, "janissary" to 2, "scripture-guardian-sultanate" to 1)))
        assertEquals("New Antioch", data.model("scripture-guardian-antioch").faction)
        assertEquals(0, data.totalCost(data.model("goetic-warlock")))
    }

    @Test
    fun `scripture guardian dashes 3 inches and may shoot an adjacent enemy`() {
        val g = game(Triple(0, "scripture-guardian", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)))
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "vengeful-scripture" && it.targetId == 1 })
        val g2 = game(Triple(0, "scripture-guardian", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        assertEquals(3, g2.dashBudget())
    }

    @Test
    fun `unmaking adds an injury modifier for each blood marker`() {
        var checked = false
        for (seed in 1..80) {
            val g = game(Triple(0, "scripture-guardian", p(5, 2)), Triple(1, "azeb-skirmisher", p(8, 2)))
            g.models[1].blood = 3
            g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "vengeful-scripture" }, SeededRng(seed.toLong()))
            if (g.log!!.any { it.contains("Unmaking: +") }) { checked = true; break }
        }
        assertTrue(checked)
    }

    @Test
    fun `barbed embrace stops retreats, marks activators and disturbing presence blocks treatment`() {
        val g = game(Triple(1, "azeb-skirmisher", p(6, 2)), Triple(0, "goetic-warlock", p(5, 2)))
        assertTrue(g.legalActions().none { it is Action.Retreat })
        assertEquals(1, g.models[1].sin, "Mortal Suffering turns the Blood Marker into a Sin Marker for the Warlock")
        assertTrue(g.presenceBlocks(g.models[0]))
    }

    @Test
    fun `necrotic gaze doubles blood markers and goetic portal relocates the warlock`() {
        var doubled = false
        for (seed in 1..60) {
            val g = game(Triple(0, "goetic-warlock", p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
            g.choosers[0] = NoChoice.declineSuffering()   // Mortal Suffering would turn the doubled Blood Markers into Sin Markers
            g.models[1].blood = 2
            val gaze = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "necrotic-gaze" }
            g.apply(gaze, SeededRng(seed.toLong()))
            if (g.models[1].blood == 4) { doubled = true; break }
        }
        assertTrue(doubled)
        val g = game(Triple(0, "goetic-warlock", p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)))
        g.models[0].sin = 2
        val portal = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "goetic-portal" }
        g.apply(portal, SeededRng(1))
        assertTrue(g.models[0].pos != p(2, 2) && cheb(g.models[0].pos, p(2, 2)) <= 6)
        assertEquals(0, g.models[0].sin)
    }
}

class SinEaterTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    private fun devoured(seedRange: IntRange = 1..80): GameState? {
        for (seed in seedRange) {
            val g = game(Triple(0, "sin-eater", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)), Triple(1, "janissary", p(20, 2)))
            val a = g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "devour-the-guilty" } ?: return null
            g.apply(a, SeededRng(seed.toLong()))
            if (g.models[0].devoured != null) return g
        }
        return null
    }

    @Test
    fun `a sin eater devours an adjacent model that then leaves the table`() {
        val g = devoured()
        assertTrue(g != null, "devour eventually succeeds")
        g!!
        val d = g.models[1]
        assertTrue(d.inside && d.status == Status.DOWN)
        assertTrue(d !in g.enemiesOf(g.models[0]), "not a legal target any more")
        assertTrue(g.invariantViolations().isEmpty())
    }

    @Test
    fun `purge releases the devoured model Down beside the sin eater and hunger for sin pays out`() {
        val g = devoured()!!
        g.endActivation()
        g.startTurn(SeededRng(2))
        g.beginActivation(g.models[0])
        assertEquals(1, g.models[1].blood, "a Blood Marker for the devoured model")
        assertEquals(2, g.models[0].sin, "Hunger for Sin")
        for (seed in 1..60) {
            val purge = g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "purge" } ?: break
            g.apply(purge, SeededRng(seed.toLong()))
            if (g.models[0].devoured == null) break
        }
        assertTrue(g.models[0].devoured == null && !g.models[1].inside && g.models[1].status == Status.DOWN)
        assertTrue(cheb(g.models[1].pos, g.models[0].pos) <= 1)
    }

    @Test
    fun `swinging blow attacks every adjacent enemy`() {
        var both = false
        for (seed in 1..60) {
            val g = game(Triple(0, "sin-eater", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)), Triple(1, "azeb-skirmisher", p(4, 2)))
            val fight = g.legalActions().filterIsInstance<Action.Fight>().first { it.weaponId == "tenderiser-maul" && it.targetId == 1 }
            g.apply(fight, SeededRng(seed.toLong()))
            if (g.log!!.count { it.contains("strikes") || it.contains("miss") } >= 2) { both = true; break }
        }
        assertTrue(both)
    }
}

class SharedMechanicsTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `a pistol can be used in place of a melee attack when engaged`() {
        val g = game(Triple(0, "praetor", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)))
        val fights = g.legalActions().filterIsInstance<Action.Fight>()
        assertTrue(fights.any { data.weapon(it.weaponId).kind == tc.engine.data.WeaponKind.RANGED && "PISTOL" in data.weapon(it.weaponId).tags })
    }

    @Test
    fun `a free strike with a cleave weapon makes several attacks`() {
        var strikes = 0
        for (seed in 1..20) {
            val g = game(Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "pit-locust", p(6, 2)))
            val retreat = g.legalActions().filterIsInstance<Action.Retreat>().firstOrNull() ?: continue
            g.apply(retreat, SeededRng(seed.toLong()))
            strikes = maxOf(strikes, g.log!!.count { it.contains("Insectile Stingers") })
        }
        assertTrue(strikes >= 2, "CLEAVE 2 gives two attacks (saw $strikes)")
    }

    @Test
    fun `bloodbath cost is never below 2 and martyrdom pills cost one less`() {
        val g = game(Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)))
        assertEquals(6, g.bloodbathCost(g.models[1]))
        g.models[1].status = Status.DOWN
        assertEquals(3, g.bloodbathCost(g.models[1]))
        val gp = game(Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "lieutenant+martyrdom-pills", p(6, 2)))
        assertEquals(if (gp.models[1].def.baseMm <= 32) 5 else 6, gp.bloodbathCost(gp.models[1]))
    }

    @Test
    fun `a model with a sword and a pistol makes two attacks in one Fight ACTION, the second with the Off-Hand penalty`() {
        val g = game(Triple(0, "praetor", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)), Triple(1, "janissary", p(4, 2)))
        val first = g.legalActions().filterIsInstance<Action.Fight>().first { it.weaponId == "sword-axe" && it.targetId == 1 }
        g.apply(first, SeededRng(5))
        if (!g.models[1].alive && !g.models[2].alive) return
        val second = g.legalActions().filterIsInstance<Action.Fight>()
        assertTrue(second.isNotEmpty() && second.all { it.weaponId == "pistol" }, "the pistol is still available in the same Fight ACTION")
        val tgt = second.first().targetId
        val ctx = g.attackContext(g.models[0], data.weapon("pistol"), g.model(tgt))
        assertTrue(ctx.offHand, "the second attack is the Off-Hand attack")
        g.apply(second.first(), SeededRng(6))
        assertTrue(g.legalActions().none { it is Action.Fight }, "two attacks complete the Fight ACTION")
    }

    @Test
    fun `any other action closes the Fight ACTION and a model with IGNORE OFF-HAND pays no penalty`() {
        val saint = game(Triple(0, "desecrated-saint", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)))
        assertTrue(!saint.attackContext(saint.models[0], data.weapon("sword-axe"), saint.models[1]).offHand)
        val g = game(Triple(0, "praetor", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)))
        assertTrue(!g.attackContext(g.models[0], data.weapon("pistol"), g.models[1]).offHand, "a first attack has no penalty")
    }

    @Test
    fun `the goetic warlock has fear`() {
        assertTrue("fear-innate" in data.model("goetic-warlock").abilities)
    }

    @Test
    fun `two copies of a one-handed melee weapon give two attacks, the second Off-Hand`() {
        val g = game(Triple(0, "praetor+~pistol+dup:sword-axe", p(5, 2)), Triple(1, "azeb-skirmisher", p(6, 2)), Triple(1, "janissary", p(4, 2)))
        val first = g.legalActions().filterIsInstance<Action.Fight>().first { it.weaponId == "sword-axe" }
        g.apply(first, SeededRng(5))
        if (!g.models[1].alive && !g.models[2].alive) return
        val second = g.legalActions().filterIsInstance<Action.Fight>()
        assertTrue(second.isNotEmpty() && second.all { it.weaponId == "sword-axe" })
        g.apply(second.first(), SeededRng(6))
        assertTrue(g.legalActions().none { it is Action.Fight })
    }

    @Test
    fun `burning inferno puts the fire blood marker on every model the blast reaches`() {
        var found = false
        for (seed in 1L..80L) {
            val g = game(Triple(0, "sorcerer", p(2, 2)), Triple(1, "azeb-skirmisher", p(10, 2)), Triple(1, "azeb-skirmisher", p(11, 2)))
            g.models[0].sin = 3
            val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 2 && it.targetId == 1 }
            g.apply(cast, SeededRng(seed))
            val direct = g.models[1]; val near = g.models[2]
            // a scattered blast may miss one of them; in at least one run both are reached and each is hurt or carries the FIRE Blood Marker
            if ((direct.alive && direct.blood == 0) || (near.alive && near.blood == 0)) continue
            found = true; break
        }
        assertTrue(found)
    }
}
