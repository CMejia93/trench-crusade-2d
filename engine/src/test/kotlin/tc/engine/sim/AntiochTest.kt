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
import kotlin.test.assertTrue

class AntiochTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun ones(n: Int = 60) = List(n) { 1 }

    private fun game(vararg ms: Triple<Int, String, Pos>, cover: List<Pos> = emptyList()): GameState {
        val cells = MutableList(150) { Terrain.OPEN }
        for (c in cover) cells[c.y * 30 + c.x] = Terrain.COVER
        val b = Board(30, 5, cells)
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test
    fun `new antioch entries are priced from their battlekit`() {
        fun cost(id: String) = data.totalCost(data.model(id))
        assertEquals(95, cost("lieutenant"))
        assertEquals(86, cost("sniper-priest"))
        assertEquals(70, cost("trench-cleric"))
        assertEquals(36, cost("yeoman"))
        assertEquals(59, cost("shock-trooper"))
        assertEquals(90, cost("combat-engineer"))      // 80 with Engineer Body Armour and a Shovel, plus a Shotgun
        assertEquals(65, cost("combat-medic"))         // everything it always has is in the 65
        assertEquals(94, cost("mech-infantry"))        // 85 with Reinforced Armour, plus a Pistol and Trench Club
        assertEquals(104, cost("mech-infantry+machine-armour+~reinforced-armour"))   // Machine Armour instead: 95 + 9
        assertEquals(46, cost("yeoman+trench-mole"))
    }

    @Test
    fun `armour profiles match the entries`() {
        assertEquals(2, Resolver.armourOf(data, "combat-engineer"))
        assertEquals(1, Resolver.armourOf(data, "combat-medic"))
        assertEquals(2, Resolver.armourOf(data, "mech-infantry"))
        assertEquals(3, Resolver.armourOf(data, "mech-infantry+machine-armour+~reinforced-armour"))
        val mech = data.model("mech-infantry+machine-armour+~reinforced-armour")
        assertEquals(1, mech.gear.count { it.endsWith("armour") })
    }

    @Test
    fun `automatic weapons make several attacks and machine guns reload`() {
        val g = game(Triple(0, "lieutenant+automatic-pistol", p(5, 2)), Triple(1, "yeoman", p(9, 2)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Shoot(1, "automatic-pistol"), ScriptedRng(ones()))
        assertEquals(2, ev.size)
        val h = game(Triple(0, "mech-infantry+machine-gun", p(5, 2)), Triple(1, "yeoman", p(15, 2)))
        val ev2 = ArrayList<RollEvent>(); h.rollListener = { ev2 += it }
        h.apply(Action.Shoot(1, "machine-gun"), ScriptedRng(ones()))
        assertEquals(3, ev2.size)
        assertTrue(h.act.ended, "RELOAD ends the activation")
    }

    @Test
    fun `quick bursts allow a second shoot action with the same weapon`() {
        val g = game(Triple(0, "shock-trooper+submachine-gun", p(5, 2)), Triple(1, "yeoman", p(9, 2)))
        g.apply(Action.Shoot(1, "submachine-gun"), ScriptedRng(ones()))
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "submachine-gun" })
        assertFalse(g.legalActions().any { it is Action.Shoot && it.weaponId == "shotgun" })
        g.apply(Action.Shoot(1, "submachine-gun"), ScriptedRng(ones()))
        assertFalse(g.legalActions().any { it is Action.Shoot })
    }

    @Test
    fun `a frag grenade blasts everyone near the target and friends next to the enemies hit`() {
        val g = game(Triple(0, "yeoman+frag-grenade", p(5, 2)), Triple(1, "yeoman", p(10, 2)), Triple(1, "yeoman", p(12, 2)), Triple(0, "yeoman", p(13, 2)), Triple(1, "yeoman", p(20, 4)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Shoot(1, "frag-grenade"), ScriptedRng(listOf(4, 4) + ones()))
        // the target, the enemy 2" away, and the friendly model that stands next to that enemy; the far enemy is not hit
        assertEquals(3, ev.size)
    }

    @Test
    fun `a satchel charge can be used once`() {
        val g = game(Triple(0, "yeoman+satchel-charge", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        assertTrue(g.legalActions().any { it is Action.Shoot && it.weaponId == "satchel-charge" })
        g.apply(Action.Shoot(1, "satchel-charge"), ScriptedRng(listOf(1, 1) + ones()))
        g.endActivation(); g.startTurn(SeededRng(2)); g.beginActivation(g.models[0])
        assertFalse(g.legalActions().any { it is Action.Shoot && it.weaponId == "satchel-charge" })
    }

    @Test
    fun `the sniper rifle is risky and aim adds two dice`() {
        val miss = game(Triple(0, "sniper-priest", p(5, 2)), Triple(1, "yeoman", p(20, 2)))
        miss.apply(Action.Shoot(1, "sniper-rifle"), ScriptedRng(ones()))
        assertTrue(miss.act.ended, "a failed Success Roll with a RISKY weapon ends the activation")

        val g = game(Triple(0, "sniper-priest", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        g.apply(Action.Cast("aim"), ScriptedRng(listOf(6, 6, 6, 6)))
        assertTrue(g.act.aimed)
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Shoot(1, "sniper-rifle"), ScriptedRng(ones()))
        assertEquals(5, ev.single().steps.first().netDice)      // Ranged +2, Sniper Rifle +1, Aim +2
    }

    @Test
    fun `APP-73 an ACTION with a Success Roll is sent to the screen after its dice and before what they cause`() {
        for (dice in listOf(listOf(6, 6, 6, 6), ones())) {
            val g = game(Triple(0, "sniper-priest", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
            val seen = ArrayList<String>()
            g.rollListener = { assertTrue(it.success); seen += "roll" }
            g.motion = { seen += "${(it as Motion.Special).label} aimed=${g.act.aimed}" }
            g.apply(Action.Cast("aim"), ScriptedRng(dice))
            assertEquals(2, seen.size, "$seen"); assertEquals("roll", seen[0]); assertTrue(seen[1].endsWith("aimed=false"), "$seen")
        }
        val g = game(Triple(0, "sniper-priest", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        val rolls = ArrayList<RollEvent>(); g.rollListener = { rolls += it }
        g.apply(Action.Shoot(1, "sniper-rifle"), ScriptedRng(ones()))
        assertTrue(rolls.none { it.success }, "an attack's dice are not a Success Roll of an ACTION")
    }

    @Test
    fun `absolute faith stops the enemy spending blood markers against a sniper priest`() {
        var asked = 0
        val chooser = object : BloodChooser {
            override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack): Int { asked++; return 0 }
            override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        }
        val priest = game(Triple(0, "sniper-priest", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        priest.models[0].blood = 2; priest.choosers[1] = chooser
        priest.apply(Action.Shoot(1, "sniper-rifle"), ScriptedRng(ones()))
        assertEquals(0, asked)
        val plain = game(Triple(0, "yeoman", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        plain.models[0].blood = 2; plain.choosers[1] = chooser
        plain.apply(Action.Shoot(1, "bolt-action-rifle-yeoman"), ScriptedRng(ones()))
        assertEquals(1, asked)
    }

    @Test
    fun `machine armour treats down as a minor hit`() {
        val g = game(Triple(0, "shock-trooper", p(5, 2)), Triple(1, "mech-infantry+machine-armour+~reinforced-armour", p(6, 2)))
        // hit: three dice keep the highest two (8, success); injury: 10 - 3 armour = 7, which is Down
        g.apply(Action.Fight(1, "sword-axe"), ScriptedRng(listOf(4, 4, 1, 5, 5)))
        val t = g.models[1]
        assertEquals(Status.ACTIVE, t.status)
        assertEquals(1, t.blood)
        // the same blow on Reinforced Armour (-2) makes 8, which is a Down
        val h = game(Triple(0, "shock-trooper", p(5, 2)), Triple(1, "mech-infantry", p(6, 2)))
        h.apply(Action.Fight(1, "sword-axe"), ScriptedRng(listOf(4, 4, 1, 5, 5)))
        assertEquals(Status.DOWN, h.models[1].status)
    }

    @Test
    fun `engineer body armour takes a die off shrapnel`() {
        val g = game(Triple(0, "yeoman+frag-grenade", p(5, 2)), Triple(1, "combat-engineer", p(8, 2)))
        val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
        g.apply(Action.Shoot(1, "frag-grenade"), ScriptedRng(listOf(4, 4) + ones()))
        val inj = ev.single().steps.last()
        assertEquals(-1, inj.netDice)
    }

    @Test
    fun `bulky machine armour rolls a d3 for the charge bonus and shock troopers keep the best of two`() {
        // 11" away: Movement 6 + a bonus of 6 reaches it; a d3 (6 -> 3) falls short at 9"
        val bulky = game(Triple(0, "mech-infantry+machine-armour+~reinforced-armour", p(5, 2)), Triple(1, "yeoman", p(16, 2)))
        bulky.apply(Action.Charge(1), ScriptedRng(listOf(6)))
        assertEquals(14, bulky.models[0].pos.x)
        val plain = game(Triple(0, "mech-infantry", p(5, 2)), Triple(1, "yeoman", p(16, 2)))
        plain.apply(Action.Charge(1), ScriptedRng(listOf(6)))
        assertEquals(15, plain.models[0].pos.x)
        val shock = game(Triple(0, "shock-trooper", p(5, 2)), Triple(1, "yeoman", p(16, 2)))
        shock.apply(Action.Charge(1), ScriptedRng(listOf(1, 6)))
        assertEquals(15, shock.models[0].pos.x)
    }

    @Test
    fun `assault drill and battlefield demolition ignore heavy`() {
        val st = game(Triple(0, "shock-trooper+great-hammer-maul", p(5, 2)), Triple(1, "yeoman", p(20, 2)))
        val hammer = data.weapon("great-hammer-maul")
        assertFalse(st.isHeavy(st.models[0], hammer))
        val eng = game(Triple(0, "combat-engineer+satchel-charge", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        assertFalse(eng.isHeavy(eng.models[0], data.weapon("satchel-charge")))
        val plain = game(Triple(0, "yeoman+great-hammer-maul", p(5, 2)), Triple(1, "yeoman", p(8, 2)))
        assertTrue(plain.isHeavy(plain.models[0], hammer))
    }

    @Test
    fun `hold your fire makes the opponent activate the chosen model next`() {
        val g = game(Triple(0, "lieutenant", p(5, 2)), Triple(1, "yeoman", p(9, 2)), Triple(1, "yeoman", p(10, 2)))
        g.apply(Action.Cast("hold-your-fire", 2), ScriptedRng(ones()))
        assertTrue(g.act.ended)
        g.endActivation()
        assertEquals(listOf(2), g.candidates(1).map { it.id })
        g.beginActivation(g.models[2])
        g.endActivation()
        assertEquals(listOf(1), g.candidates(1).map { it.id })    // the restriction is over: the other model can go
    }

    @Test
    fun `a medic stands a friend up or treats blood markers and a cleric blesses`() {
        val g = game(Triple(0, "combat-medic", p(5, 2)), Triple(0, "yeoman", p(6, 2)), Triple(1, "yeoman", p(20, 2)))
        g.models[1].status = Status.DOWN
        g.apply(Action.Cast("treat", 1, 0, "stand"), ScriptedRng(listOf(6, 6, 6, 6)))
        assertEquals(Status.ACTIVE, g.models[1].status)
        val h = game(Triple(0, "trench-cleric", p(5, 2)), Triple(0, "yeoman", p(8, 2)), Triple(1, "yeoman", p(20, 2)))
        h.apply(Action.Cast("god-is-with-us", 1), ScriptedRng(listOf(6, 6)))
        assertEquals(1, h.models[1].blessing)
    }

    @Test
    fun `finish the fallen only works on living downed targets`() {
        fun ctx(down: Boolean, living: Boolean = true) =
            Resolver.resolve(data, tc.engine.rules.AttackContext("combat-medic", "misericordia", "pit-locust", targetDown = down, targetLiving = living, enforceLoadout = false)).spec
        val live = ctx(true); val demon = ctx(true, living = false); val standing = ctx(false)
        // Down target: +1 (melee vs Down) +1 (Finish the Fallen); a demonic target only gets the first; a standing target neither
        assertEquals(live.injDice, demon.injDice + 1)
        assertEquals(demon.injDice, standing.injDice + 1)
        // Despatch: the misericordia ignores armour on a Down target
        assertEquals(0, live.injMod)
        assertEquals(-2, standing.injMod)
    }

    @Test
    fun `onward christian soldiers gives negate fear within 8 inches of a cleric`() {
        val g = game(Triple(0, "yeoman", p(5, 2)), Triple(0, "trench-cleric", p(9, 2)), Triple(1, "praetor", p(6, 2)))
        val w = data.weapon("trench-knife")
        assertTrue(g.attackContext(g.models[0], w, g.models[2]).negateFearAura)
        val far = game(Triple(0, "yeoman", p(0, 2)), Triple(0, "trench-cleric", p(20, 2)), Triple(1, "praetor", p(1, 2)))
        assertFalse(far.attackContext(far.models[0], w, far.models[2]).negateFearAura)
    }

    @Test
    fun `fireteam concentrated attack makes the second hit a cheap bloodbath`() {
        val g = game(Triple(0, "yeoman+fireteam-a", p(5, 2)), Triple(0, "yeoman+fireteam-a", p(5, 3)), Triple(1, "yeoman", p(9, 2)))
        val t = g.models[2]
        assertEquals(6, g.bloodbathCost(t, g.models[1]))
        g.jointTeam = "A"      // a simultaneous Activation of the Fireteam (p.6: "earlier in the same joint Activation")
        g.apply(Action.Shoot(2, "bolt-action-rifle-yeoman"), ScriptedRng(listOf(4, 4) + ones()))
        assertTrue(g.concentrated(g.models[1], t))
        assertFalse(g.concentrated(g.models[0], t))
        assertEquals(3, g.bloodbathCost(t, g.models[1]))
        assertEquals(6, g.bloodbathCost(t, g.models[0]))
    }

    @Test
    fun `engineers set mines and enemies that touch the terrain set them off`() {
        val g = game(Triple(0, "combat-engineer", p(9, 2)), Triple(1, "yeoman", p(12, 4)), cover = listOf(p(10, 2), p(11, 2)))
        g.apply(Action.Cast("set-mine"), ScriptedRng(listOf(6, 6, 6, 6)))
        assertEquals(1, g.mines.size)
        g.endActivation(); g.beginActivation(g.models[1])
        g.apply(Action.Move(p(12, 3)), ScriptedRng(ones()))
        assertEquals(0, g.mines.size)
        assertEquals(2, g.models[1].blood, "a Minor Hit marker plus the SHRAPNEL marker")
    }

    @Test
    fun `a shovel gives cover on open ground until the model moves`() {
        val g = game(Triple(0, "combat-engineer", p(9, 2)), Triple(1, "yeoman", p(15, 2)))
        assertTrue(g.models[0].fortified)
        val ctx = g.attackContext(g.models[1], data.weapon("bolt-action-rifle-yeoman"), g.models[0])
        assertTrue(ctx.targetInCover)
    }

    // ---------- warband building ----------
    private fun roster(vararg m: Pair<String, Int>, budget: Int = 2000) = Roster("t", mapOf(*m), budget)
    private fun errors(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }

    @Test
    fun `a new antioch warband needs a lieutenant and respects limits`() {
        assertTrue(errors(roster("yeoman" to 3)).any { "Lieutenant" in it })
        assertTrue(errors(roster("lieutenant" to 1, "yeoman" to 3)).isEmpty(), errors(roster("lieutenant" to 1, "yeoman" to 3)).toString())
        assertTrue(errors(roster("lieutenant" to 1, "yeoman+flamethrower" to 4)).any { "Flamethrower" in it })
        assertTrue(errors(roster("lieutenant" to 1, "yeoman+machine-armour" to 1)).any { "cannot take Machine Armour" in it })
        assertTrue(errors(roster("lieutenant" to 1, "yeoman+bayonet" to 1)).isEmpty())
        assertTrue(errors(roster("lieutenant" to 1, "combat-medic+bayonet" to 1)).any { "Bayonet" in it })
        assertTrue(errors(roster("lieutenant" to 1, "yeoman+fireteam-a" to 3)).any { "Fireteam A" in it })
        assertTrue(errors(roster("lieutenant" to 1, "yeoman+trench-mole" to 3, budget = 700)).any { "Trench Moles" in it })
        assertTrue(errors(roster("lieutenant" to 1, "yeoman+trench-mole" to 3, budget = 1000)).none { "Trench Moles" in it })
        assertTrue(errors(roster("lieutenant" to 2)).any { "at most" in it })
        assertTrue(errors(roster("lieutenant" to 1, "mech-infantry+machine-armour+~reinforced-armour" to 3)).isEmpty())
        assertTrue(errors(roster("lieutenant" to 1, "mech-infantry+machine-armour+~reinforced-armour+trench-shield" to 1)).any { "Bulky" in it })
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `every new antioch model fights in whole games without breaking invariants`() {
        val na = Warband("na", listOf("lieutenant", "sniper-priest", "trench-cleric", "yeoman+fireteam-a", "yeoman+fireteam-a", "shock-trooper+submachine-gun", "shock-trooper+great-hammer-maul",
            "combat-engineer+satchel-charge", "mech-infantry+machine-armour+~reinforced-armour+machine-gun", "combat-medic", "yeoman+frag-grenade+incendiary-grenade"))
        val other = Warband("sultanate", listOf("yuzbasi", "janissary", "jabirean-alchemist", "azeb-flamer", "azeb-skirmisher"))
        val r = Simulator.runBatch(data, na, other, 30, seed = 5, cache = cache)
        assertEquals(30, r.wins[0] + r.wins[1] + r.draws)
        val mirror = Simulator.runBatch(data, na, na, 15, seed = 6, cache = cache)
        assertEquals(15, mirror.wins[0] + mirror.wins[1] + mirror.draws)
        val court = Warband("court", listOf("praetor", "hell-knight", "wretched", "wretched", "yoke-fiend"))
        assertEquals(15, Simulator.runBatch(data, na, court, 15, seed = 7, cache = cache).let { it.wins[0] + it.wins[1] + it.draws })
    }
}
