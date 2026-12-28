package tc.engine.sim

import org.junit.jupiter.api.Tag
import tc.engine.data.GameData
import tc.engine.data.WeaponDef
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-26: the rules of VI Dragon Hunt (Rulebook V1.1 p.86-88), one test for each. */
class DragonTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val vi = Scenario.VI
    private val log = ArrayList<String>()
    private val yeoman = "yeoman"
    private val sixes get() = ScriptedRng(List(400) { 6 })
    private val ones get() = ScriptedRng(List(400) { 1 })
    private fun flat(change: (MutableList<Terrain>) -> Unit = {}) = Board(40, 40, MutableList(1600) { Terrain.OPEN }.also(change))

    /** Turn [turn] with the Dragon, the last model, at [at] (null: still to come). */
    private fun game(at: Pos?, vararg ms: Triple<Int, String, Pos>, turn: Int = 2, board: Board = flat()): GameState {
        log.clear()
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) } + ModelState(ms.size, NEUTRAL, 0, data.model(GameData.DRAGON), at ?: Pos(-1, -1)).also { it.awaiting = at == null }
        val g = GameState(data, board, models, vi.turns, cache, log, vi)
        g.turn = turn
        return g
    }
    private val GameState.d get() = dragon!!
    private val mid = Pos(20, 20)
    private fun GameState.strike(a: ModelState, w: String, t: ModelState, rng: Rng) = resolveAttack(a, data.weapon(w), t, rng)

    // ---------- the scenario ----------

    @Test fun `the table is 40 inches square with 28 between the zones, 4 Turns and no objectives (p86)`() {
        val b = vi.board()
        assertEquals(listOf(40, 40, 6), listOf(b.layoutWidth, b.height, b.zoneDepth)); assertEquals(4, vi.turns); assertTrue(vi.objectives.isEmpty()); assertTrue(vi.morale)
        assertEquals(listOf("scorched-fields"), Maps.all.filter { vi.misfit(it) == null }.map { it.id })
        val a = Warband("A", List(3) { yeoman }); val g = Simulator.newGameUndeployed(data, cache, a, a, true, vi, log = log)
        assertEquals(NEUTRAL, g.models.last().side); assertTrue(g.d.awaiting && !g.d.onTable); assertEquals(7, g.models.size)
        assertNull(Simulator.newGameUndeployed(data, cache, a, a, true, Scenario.I, log = log).dragon)
    }

    @Test fun `the profile (p87, p88)`() {
        val m = data.model(GameData.DRAGON)
        assertEquals(listOf<Any?>(10, 3, 3, 3, 120), listOf(m.move, m.ranged, m.melee, m.armour, m.baseMm)); assertTrue("FEAR" in m.keywords && "REGENERATE 1" in m.keywords)
        val g = game(mid, Triple(0, yeoman, Pos(24, 20)))
        assertEquals(listOf("dragon-teeth-and-claws"), g.meleeWeapons(g.d).map { it.id }); assertEquals(listOf("dragon-fire-breath"), g.rangedWeapons(g.d).map { it.id })
        val r = cache.get(g.attackContext(g.d, data.weapon("dragon-teeth-and-claws"), g.models[0])).first
        assertEquals(1, r.spec.injDice - cache.get(g.attackContext(g.d, data.weapon("dragon-tail-swipe"), g.models[0])).first.spec.injDice)
    }

    @Test fun `it is an enemy of both sides and nobody scores it as a warband's model (p86)`() {
        val g = game(mid, Triple(0, yeoman, Pos(3, 3)), Triple(1, yeoman, Pos(36, 3)))
        assertTrue(g.d in g.enemiesOf(g.models[0]) && g.d in g.enemiesOf(g.models[1])); assertEquals(listOf(0, 1), g.enemiesOf(g.d).map { it.id })
        assertEquals(1, g.livingCount(0)); assertEquals(1, g.livingCount(1))
        assertTrue(g.candidates(0).none { it === g.d } && g.candidates(1).none { it === g.d })
    }

    // ---------- its arrival and its Activations ----------

    @Test fun `it arrives at the start of Turn 2 with its base on the middle of an edge the winner picks (p86)`() {
        for (edge in 0..1) {
            val g = game(null, Triple(0, yeoman, Pos(3, 3)), Triple(1, yeoman, Pos(36, 3)), turn = 1)
            var asked = -1
            g.choosers[1] = object : BloodChooser by Silent { override fun choose(g: GameState, card: ChoiceCard): Int { asked = card.options.size; return edge } }
            g.dragonArrives(ScriptedRng(listOf(2, 5))); assertFalse(g.d.onTable, "not in Turn 1")
            g.turn = 2; g.dragonArrives(ScriptedRng(listOf(2, 5)))
            assertEquals(2, asked); assertTrue(g.d.onTable)
            val gap = if (edge == 0) g.d.at.y / 100.0 else 40 - g.d.at.y / 100.0
            assertEquals(20.0, g.d.at.x / 100.0, 0.01); assertEquals(120 / 50.8, gap, 0.02)
        }
    }

    @Test fun `from Turn 2 a 6 after an Activation has that side Activate it, more than once a Turn (p86)`() {
        val g = game(Pos(20, 30), Triple(0, yeoman, Pos(3, 3)), Triple(1, yeoman, Pos(36, 3)))
        g.dragonRoll(0, ScriptedRng(listOf(5))); assertEquals(Pos(20, 30), g.d.pos)
        g.dragonRoll(0, sixes); val first = g.d.pos; assertTrue(first != Pos(20, 30))
        g.dragonRoll(1, sixes); assertTrue(g.d.pos != first)
        val early = game(Pos(20, 30), Triple(0, yeoman, Pos(3, 3)), turn = 1); early.dragonRoll(0, ScriptedRng(emptyList())); assertEquals(Pos(20, 30), early.d.pos)
    }

    @Test fun `a side with nobody left to Activate still rolls, and a roll-off Activates a Dragon nobody did (p86)`() {
        val g = game(Pos(20, 30), Triple(0, yeoman, Pos(3, 3)), Triple(0, yeoman, Pos(3, 6)), Triple(1, yeoman, Pos(36, 3)))
        g.models[2].activated = true
        g.dragonRollOfTheOther(0, sixes); assertEquals(2, g.scene.hunt.activatedIn)
        val h = game(Pos(20, 30), Triple(0, yeoman, Pos(3, 3)), Triple(1, yeoman, Pos(36, 3)))
        h.dragonLeftOver(ScriptedRng(listOf(1, 4) + List(200) { 3 })); assertEquals(2, h.scene.hunt.activatedIn)
        val at = h.d.pos; h.dragonLeftOver(ScriptedRng(emptyList())); assertEquals(at, h.d.pos, "once is enough")
    }

    @Test fun `its prey is the nearest model that attacked it this Turn or the last, else the nearest (p86)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 12)), Triple(1, yeoman, Pos(20, 34)), turn = 4)
        assertEquals(0, g.preyOf(g.d, 0)!!.id)
        g.scene.hunt.attackers[1] = 2; assertEquals(0, g.preyOf(g.d, 0)!!.id, "two Turns ago")
        g.scene.hunt.attackers[1] = 3; assertEquals(1, g.preyOf(g.d, 0)!!.id)
        g.strike(g.models[0], "trench-knife", g.d, ones); assertEquals(4, g.scene.hunt.attackers[0]); assertEquals(0, g.preyOf(g.d, 0)!!.id)
    }

    @Test fun `it moves up to 10 inches into contact and then attacks, or attacks prey within 1 inch first (p86)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 8)))
        g.activateDragon(1, ones)
        assertTrue(g.contact(g.d.pos, g.d, g.models[0]), "at ${g.d.at}"); assertTrue(log.any { "Deadly Teeth and Claws" in it }, log.toString())
        val h = game(mid, Triple(0, yeoman, Pos(20, 2)))
        h.activateDragon(1, ones)
        assertEquals(10.0, h.d.at.distTo(Pt.centreOf(mid)), 0.8); assertTrue(log.any { "Fire Breath" in it }, "5 inches away: $log")
        val k = game(mid, Triple(0, yeoman, Pos(20, 17)), Triple(0, yeoman, Pos(20, 5)), Triple(1, yeoman, Pos(3, 38)))
        k.activateDragon(1, sixes)
        assertFalse(k.models[0].alive); assertTrue(k.d.pos.y < 14, "the prey is gone: it goes for the next one, from ${k.d.pos}")
    }

    // ---------- its rules ----------

    @Test fun `Crushed - an Injury Roll with +1 and IGNORE ARMOUR for a model it runs over, once (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 13)), Triple(1, yeoman, Pos(20, 5)))
        g.scene.hunt.attackers[1] = 2
        g.activateDragon(0, ScriptedRng(List(400) { 3 }))
        assertEquals(1, log.count { "runs over" in it }, log.toString()); assertTrue(g.d.pos.y < 13); assertTrue(g.models[0].blood > 0)
    }

    @Test fun `Crushed - a model it ends on is moved out by the shortest way, or is Out of Action where there is no room (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 10)), Triple(1, yeoman, Pos(20, 5)))
        g.scene.hunt.attackers[1] = 2
        g.activateDragon(0, ones)
        val m = g.models[0]
        assertTrue(m.onTable); assertTrue(Geometry.gap(m.at, g.rad(m), g.d.at, g.rad(g.d)) >= -Geometry.EPS, "${m.at} and ${g.d.at}")
        assertTrue(g.invariantViolations().isEmpty(), g.invariantViolations().toString())
    }

    @Test fun `Inexorable - minus 1 INJURY DICE, IMPERVIOUS armour and no markers spent on its rolls (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 17)))
        val m = g.models[0]; val anti = data.weapons.values.first { w -> w.effects.any { it.stat.name == "IGNORE_ARMOUR" } && w.range != null }
        fun spec(def: String) = Resolver.resolve(data, g.attackContext(m, anti, g.d).copy(defenderId = def, enforceLoadout = false)).spec
        assertEquals(-3, spec("dragon").injMod - spec(yeoman).injMod); assertEquals(-1, spec("dragon").injDice - spec(yeoman).injDice)
        g.d.blood = 5
        g.strike(g.d, "dragon-teeth-and-claws", m, ones); assertEquals(5, g.d.blood)
    }

    @Test fun `Living Battlefield - on its back +1 DICE, no Inexorable, Risky rolls, and it cannot attack there (p87)`() {
        val g = game(mid, Triple(0, yeoman, mid), Triple(0, yeoman, Pos(20, 17)))
        val up = g.models[0]; val down = g.models[1]; val w = data.weapon("trench-knife")
        assertTrue(g.rides(up) && !g.rides(down)); assertEquals(3, g.standHeight(up.pos, up) - g.standHeight(down.pos, down))
        val a = cache.get(g.attackContext(up, w, g.d)).first.spec; val b = cache.get(g.attackContext(down, w, g.d)).first.spec
        assertTrue(a.hitNet >= b.hitNet + 1); assertEquals(1, a.injDice - b.injDice); assertTrue(g.lanxRisky(up) && !g.lanxRisky(down))
        down.status = Status.OUT
        g.activateDragon(1, sixes); assertTrue(up.alive && up.blood == 0, log.toString()); assertTrue(log.none { "Claws" in it || "Breath" in it })
    }

    @Test fun `Living Battlefield - models climb it as Difficult terrain and end on top (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 15)))
        g.beginActivation(g.models[0])
        val back = g.legalActions().filterIsInstance<Action.Move>().filter { g.onBack(it.to, g.models[0]) }
        assertTrue(back.isNotEmpty(), "no way up"); g.applyAction(back.first(), sixes)
        assertTrue(g.rides(g.models[0]), g.models[0].at.toString()); assertTrue(g.invariantViolations().isEmpty(), g.invariantViolations().toString())
    }

    @Test fun `Living Battlefield - a rider moves with it, then rolls or Falls 3 inches (p87)`() {
        for ((dice, stays) in listOf(sixes to true, ones to false)) {
            val g = game(mid, Triple(0, yeoman, mid), Triple(1, yeoman, Pos(20, 5)))
            val up = g.models[0]; g.scene.hunt.attackers[1] = 2   // the model on its back is nearer
            g.activateDragon(0, dice)
            assertTrue(g.d.pos.y < 15); assertEquals(stays, g.rides(up), log.toString())
            if (stays) assertEquals(g.d.at, up.at) else assertEquals(Status.DOWN, up.status)
        }
    }

    @Test fun `Living Battlefield - no D6 to shoot into the melee when the target is the Dragon (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 17)), Triple(0, yeoman, Pos(20, 5)))
        assertEquals(g.d, g.intoMelee(g.models[1], data.weapon("bolt-action-rifle-yeoman"), g.d, ScriptedRng(emptyList())))
    }

    @Test fun `Siege Weapon - it removes small pieces and models on them Fall straight down (p87)`() {
        val l = MapLayout("siege", "Siege", 40, 40, listOf(Placement(TerrainPieces.scaffoldTower(4, 5, ladders = false), 18, 10, id = "small", single = true), Placement(TerrainPieces.scaffoldTower(6, 5), 2, 2, id = "big", single = true)), digs = false)
        val b = Maps.board(l); val x = b.fieldLeft
        val g = game(Pos(x + 20, 20), Triple(0, yeoman, Pos(x + 20, 12)), Triple(1, yeoman, Pos(x + 20, 3)), board = b)
        assertEquals(5, g.standHeight(g.models[0].pos, g.models[0])); g.scene.hunt.attackers[1] = 2
        g.activateDragon(0, ones)
        assertTrue(g.d.pos.y < 14, "at ${g.d.pos}: $log"); assertEquals(listOf("big"), g.board.features.map { it.id }.filter { it == "big" || it == "small" }.distinct())
        assertTrue(log.any { "falls 5" in it }, log.toString()); assertEquals(0, g.standHeight(g.models[0].pos, g.models[0]))
    }

    @Test fun `Tail Swipe - after the claws, each model still within 1 inch and not on its back, once (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 17)), Triple(1, yeoman, Pos(23, 20)), Triple(1, yeoman, mid), Triple(1, yeoman, Pos(20, 5)))
        g.activateDragon(0, ones)
        assertEquals(1, log.count { "strikes" in it && "with Deadly Teeth and Claws" in it }, log.toString())
        assertEquals(2, log.count { "strikes" in it && "with Tail Swipe" in it }, log.toString())
    }

    @Test fun `Clear the Field - the two breaths go at different targets, or both at the only one (p88)`() {
        for (two in listOf(true, false)) {
            val g = game(mid, *(listOf(Triple(0, yeoman, Pos(20, 3))) + (if (two) listOf(Triple(1, yeoman, Pos(24, 3))) else emptyList())).toTypedArray())
            g.activateDragon(1, ones)
            val hits = log.filter { "shoots" in it && "with Fire Breath" in it }
            assertEquals(2, hits.size, log.toString()); assertEquals(if (two) 2 else 1, hits.distinct().size)
        }
    }

    @Test fun `Undying and Defiant - Down, three markers by Bloodbath, then Out of Action after the sixth marker (p87, p88)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 17)))
        val a = g.models[0]; val out = InjuryOutcome.OUT_OF_ACTION; val h = g.scene.hunt
        assertEquals(InjuryOutcome.DOWN, g.dragonOut(g.d, out, false, a)); assertEquals(0, h.undying)
        for (n in 1..3) { g.d.blood = 3; assertEquals(InjuryOutcome.NO_EFFECT, g.dragonOut(g.d, out, true, a)); assertEquals(n, h.undying); assertEquals(0, g.d.blood); assertEquals(4 * n, g.vp[0]) }
        assertTrue(h.defiant); assertEquals(InjuryOutcome.DOWN, g.dragonOut(g.d, out, true, a))
        g.addBlood(g.d, 5); assertTrue(h.defiant); g.addBlood(g.d, 1); assertFalse(h.defiant)
        assertEquals(out, g.dragonOut(g.d, out, false, a))
        assertEquals(out, g.dragonOut(a, out, false, g.d), "only for the Dragon")
    }

    @Test fun `REGENERATE and standing up at the start of its Activation (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 3)))
        g.d.blood = 3; g.d.status = Status.DOWN
        g.activateDragon(0, ones)
        assertEquals(2, g.d.blood); assertEquals(Status.ACTIVE, g.d.status); assertEquals(5.0, g.d.at.distTo(Pt.centreOf(mid)), 0.8)
    }

    // ---------- the score ----------

    @Test fun `6 VP for the Dragon, 1 for an enemy and no more than 4 a Turn, none for the Dragon's own kills (p88)`() {
        val g = game(mid, *(listOf(Triple(0, yeoman, Pos(3, 3))) + (0..5).map { Triple(1, yeoman, Pos(36, 3 + 3 * it)) }).toTypedArray())
        val a = g.models[0]; val w = data.weapon("trench-knife")
        for (k in 1..5) g.dragonKill(a, w, g.models[k], false)
        assertEquals(4, g.vp[0]); g.turn = 3; g.dragonKill(a, w, g.models[6], false); assertEquals(5, g.vp[0])
        g.dragonKill(a, w, g.d, false); assertEquals(11, g.vp[0])
        val h = game(mid, Triple(0, yeoman, Pos(20, 17)), Triple(1, yeoman, Pos(3, 3)))
        h.strike(h.d, "dragon-teeth-and-claws", h.models[0], sixes); assertFalse(h.models[0].alive); assertEquals(listOf(0, 0), h.vp.toList())
    }

    @Test fun `Dragon Slayer and Skewed Priorities (p88)`() {
        val g = game(mid, Triple(0, yeoman, mid), Triple(0, yeoman, Pos(3, 3)), Triple(1, yeoman, Pos(36, 3)))
        g.scene.hunt.undying = 3
        g.strike(g.models[0], "trench-knife", g.d, sixes)
        assertFalse(g.d.alive, log.toString()); assertTrue("Dragon Slayer" in g.deeds[0]); assertEquals(6, g.vp[0]); assertTrue(g.models[0].onTable && !g.rides(g.models[0]))
        val h = game(mid, Triple(0, yeoman, Pos(20, 17)), Triple(1, yeoman, Pos(21, 17)))
        h.strike(h.models[0], "trench-knife", h.models[1], sixes)
        assertFalse(h.models[1].alive); assertTrue("Skewed Priorities" in h.deeds[0], h.deeds[0].toString())
    }

    @Test fun `Fire with Fire and Off My Back (p88)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 10)))
        g.fireWithFire(g.models[0], data.weapon("trench-knife"), 2); g.fireWithFire(g.models[0], data.weapon("dragon-fire-breath"), 1); assertTrue(g.deeds[0].isEmpty())
        g.fireWithFire(g.models[0], data.weapon("dragon-fire-breath"), 2); assertTrue("Fire with Fire" in g.deeds[0])
        val h = game(mid, Triple(0, yeoman, Pos(20, 10)), Triple(1, yeoman, mid))
        // hit, a Down result, then the rider's roll to stay on fails
        h.strike(h.models[0], "bolt-action-rifle-yeoman", h.models[1], ScriptedRng(listOf(6, 5, 4, 4) + List(100) { 1 }))
        assertFalse(h.rides(h.models[1]), log.toString()); assertTrue("Off My Back" in h.deeds[0], log.toString())
    }

    @Test fun `the last Turn - the side with the Initiative rolls, and on a 3 or more a fifth is played (p86)`() {
        for ((roll, last) in listOf(2 to 4, 3 to 5)) {
            val g = game(mid, Triple(0, yeoman, Pos(3, 3)), Triple(1, yeoman, Pos(36, 3)), turn = 4)
            g.endTurn(ScriptedRng(listOf(roll) + List(100) { 4 }))
            assertEquals(last, g.maxTurns, log.toString())
        }
    }

    // ---------- what the AI does (SIM-65) ----------

    /** What the AI pays on the Injury Roll of [a]'s [w] for the Dragon. */
    private fun GameState.pays(a: ModelState, w: String): InjurySpend =
        data.weapon(w).let { HeuristicAi(Personality.BALANCED).spendOnInjury(this, a, it, d, cache.get(attackContext(a, it, d)).first, false) }
    private fun GameState.worth(a: ModelState, w: String): Double =
        data.weapon(w).let { val (r, odds) = cache.get(attackContext(a, it, d)); dragonAttackWorth(a, it, r.spec, odds) }

    @Test fun `the AI keeps the markers on an Undying Dragon until they pay for a Bloodbath, which alone brings an Undying Marker (p87)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 17))); val a = g.models[0]
        for (n in 1..5) { g.d.blood = n; assertEquals(InjurySpend.NONE, g.pays(a, "trench-knife"), "$n markers") }
        g.d.blood = 6; assertEquals(InjurySpend(0, true), g.pays(a, "trench-knife"))
        g.d.status = Status.DOWN
        g.d.blood = 2; assertEquals(InjurySpend.NONE, g.pays(a, "trench-knife"))
        g.d.blood = 3; assertEquals(InjurySpend(0, true), g.pays(a, "trench-knife"))
        g.d.blood = 5; assertEquals(InjurySpend(2, true), g.pays(a, "trench-knife"), "what is left buys INJURY DICE")
    }

    @Test fun `the AI spends nothing on a Defiant Dragon, whose sixth marker ends it, and everything after (p88)`() {
        val g = game(mid, Triple(0, yeoman, Pos(20, 17))); val a = g.models[0]
        repeat(3) { g.d.blood = 3; g.dragonOut(g.d, InjuryOutcome.OUT_OF_ACTION, true, a) }
        g.d.blood = 5; g.d.status = Status.DOWN; assertTrue(g.scene.hunt.defiant); assertEquals(InjurySpend.NONE, g.pays(a, "trench-knife"))
        g.addBlood(g.d, 1); assertFalse(g.scene.hunt.defiant); assertTrue(g.pays(a, "trench-knife").let { it.bloodbath || it.extraDice > 0 })
    }

    @Test fun `an attack on the Dragon is worth more to the AI from its back, and once it pays for a Bloodbath (p87)`() {
        val g = game(mid, Triple(0, yeoman, mid), Triple(0, yeoman, Pos(20, 17))); val up = g.models[0]; val down = g.models[1]
        assertTrue(g.worth(up, "trench-knife") > g.worth(down, "trench-knife"))
        g.d.status = Status.DOWN; g.d.blood = 2; val short = g.worth(up, "trench-knife")
        g.d.blood = 3; assertTrue(g.worth(up, "trench-knife") > short); assertTrue(g.worth(up, "trench-knife") > g.worth(down, "trench-knife"))
    }

    // ---------- whole games ----------

    @Tag("slow")
    @Test fun `whole games with the Dragon stay legal and end`() {
        val bad = LinkedHashSet<String>(); var moved = 0; var over = 0; var climbed = 0; var markers = 0; var slain = 0
        val lists = Templates.rosters(data).map { Rosters.warband(data, it, it.name) }
        for (seed in 1L..24L) {
            val a = lists[(seed * 7 % lists.size).toInt()]; val b = lists[((seed * 5 + 1) % lists.size).toInt()]
            val rng = SeededRng(seed * 1_000_003L); val lines = ArrayList<String>()
            val g = Simulator.newGame(data, cache, a, b, aOnLeft = seed % 2 == 0L, rng = rng, log = lines, scenario = vi)
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) {
                bad += it.invariantViolations().map { v -> "seed $seed: $v" }
                if (it.models.any { m -> it.rides(m) }) climbed++
            }
            assertTrue(g.over && g.turn in 1..5)
            markers += g.scene.hunt.undying; if (!g.d.alive) slain++; if (g.scene.hunt.activatedIn > 0) moved++; if (lines.any { "runs over" in it }) over++
        }
        println("Activated in $moved of 24 games, ran over models in $over, ridden $climbed times, $markers Undying Markers, slain $slain")
        assertEquals(emptyList(), bad.take(5).toList()); assertTrue(moved > 12, "$moved")
    }

    /** Spends nothing and takes every suggestion. */
    private object Silent : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean) = InjurySpend()
    }
}
