package tc.engine.campaign

import tc.engine.data.ModelDef
import tc.engine.data.WeaponKind
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import tc.engine.roster.Loadout
import tc.engine.sim.*
import kotlin.test.*

/** BUILD-1 C4: the Injuries of the Trauma Table and the general Skills in the match (Rulebook pp.54-57). */
class CampaignRulesInPlayTest {
    private val data = TestShared.data
    private fun m(key: String) = data.model(key)

    /** [a] of side A at (5,4) with its Activation begun, against [b] at [at]. Column [wall] is a wall 3" high. */
    private fun game(a: ModelDef, b: ModelDef = m("yeoman"), at: Pos = Pos(6, 4), wall: Int = -1, w: Int = 40, more: List<ModelState> = emptyList()): GameState {
        val on = { i: Int -> i % w == wall }
        val board = Board(w, 12, List(w * 12) { if (on(it)) Terrain.BLOCKER else Terrain.OPEN }, List(w * 12) { 0 },
            obstacles = List(w * 12) { if (on(it)) 3 else 0 }, looks = List(w * 12) { if (on(it)) Look.STONE_WALL else Look.NONE })
        val g = GameState(data, board, listOf(ModelState(0, 0, 0, a, Pos(5, 4)), ModelState(1, 1, 0, b, at)) + more, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun GameState.spec(from: Int, weapon: String, to: Int, edit: GameState.() -> Unit = {}) = run { edit(); cache.get(attackContext(models[from], data.weaponOf(models[from].def, weapon), models[to])).first.spec }
    private val SWORD = "yeoman+sword-axe"; private val RIFLE = "yeoman+bolt-action-rifle"
    private fun plus(key: String, vararg id: String) = m((listOf(key) + id).joinToString("+"))
    /** What [id] adds to the hit dice and the injury dice of an attack of its bearer. */
    private fun attacking(key: String, weapon: String, id: String, b: ModelDef = m("yeoman"), at: Pos = Pos(6, 4), wall: Int = -1, edit: GameState.() -> Unit = {}): Pair<Int, Int> {
        val x = game(plus(key, id), b, at, wall).spec(0, weapon, 1, edit); val y = game(m(key), b, at, wall).spec(0, weapon, 1, edit)
        return (x.hitNet - y.hitNet) to (x.injDice - y.injDice)
    }
    /** The same for an attack at its bearer. */
    private fun defending(key: String, weapon: String, id: String, at: Pos = Pos(6, 4)): Pair<Int, Int> {
        val x = game(m(key), plus("yeoman", id), at).spec(0, weapon, 1); val y = game(m(key), m("yeoman"), at).spec(0, weapon, 1)
        return (x.hitNet - y.hitNet) to (x.injDice - y.injDice)
    }

    @Test fun `injuries on attacks - Rulebook p54`() {
        assertEquals(-1 to 0, attacking(RIFLE, "bolt-action-rifle", "injury-lost-an-eye", at = Pos(15, 4)))
        assertEquals(0 to 0, attacking(SWORD, "sword-axe", "injury-lost-an-eye"))
        assertEquals(-1 to 0, attacking(SWORD, "sword-axe", "injury-dark-memory"))
        assertEquals(1 to 0, attacking(SWORD, "sword-axe", "injury-prominent-scar"))
        assertEquals(0 to 1, defending(SWORD, "sword-axe", "injury-chest-wound"))
        assertEquals(0 to 1, defending(RIFLE, "bolt-action-rifle", "injury-chest-wound", Pos(15, 4)))
    }

    @Test fun `a chest wound counts on every Injury Roll - Rulebook p54`() {
        fun rolled(d: ModelDef): Int { val g = game(d); val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }; g.applyHazardInjury(g.models[0], 0, ScriptedRng(List(9) { 1 }), "test"); return ev.first().steps.first().netDice }
        assertEquals(1, rolled(plus("yeoman", "injury-chest-wound")) - rolled(m("yeoman")))
    }

    @Test fun `a hand wound counts for what that hand holds - Rulebook p54`() {
        val two = "yeoman+~bolt-action-rifle-yeoman+~trench-knife+sword-axe+trench-club"
        val d = m(two); val first = d.weapons.first { it == "sword-axe" || it == "trench-club" }; val second = listOf("sword-axe", "trench-club").first { it != first }
        assertEquals(listOf(-1, 0, 0, -1), listOf("main" to first, "main" to second, "off" to first, "off" to second).map { (h, w) -> attacking(two, w, "injury-hand-wound-$h").first })
        val big = "great-hammer-maul"
        for (h in listOf("main", "off")) assertEquals(-1, attacking("yeoman+$big", big, "injury-hand-wound-$h").first, h)
        assertFalse(Loadout.held(data, d, "nothing-it-has", false))
    }

    @Test fun `melee skills - Rulebook p56`() {
        assertEquals(-1 to 0, defending(SWORD, "sword-axe", "parry")); assertEquals(0 to 0, defending(RIFLE, "bolt-action-rifle", "parry", Pos(15, 4)))
        assertEquals(1 to 0, attacking(SWORD, "sword-axe", "melee-proficiency"))
        assertEquals(0 to 1, attacking(SWORD, "sword-axe", "strength-of-samson")); assertTrue("STRONG" in plus("yeoman", "strength-of-samson").keywords)
        assertEquals(0 to 0, attacking(SWORD, "sword-axe", "relentless-charge")); assertEquals(1 to 0, attacking(SWORD, "sword-axe", "relentless-charge") { models[0].chargedThisTurn = true })
        assertEquals(0 to 0, attacking(SWORD, "sword-axe", "close-quarters-combat")); assertEquals(1 to 1, attacking(SWORD, "sword-axe", "close-quarters-combat", wall = 4))
    }

    @Test fun `ranged and stealth skills on attacks - Rulebook pp56 and 57`() {
        val far = Pos(24, 4)   // Long Range of a 24" Rifle
        assertEquals(1 to 0, attacking(RIFLE, "bolt-action-rifle", "ranged-proficiency", at = Pos(15, 4)))
        assertEquals(0 to 0, attacking(RIFLE, "bolt-action-rifle", "sharp-eyes", at = Pos(11, 4))); assertEquals(1 to 0, attacking(RIFLE, "bolt-action-rifle", "sharp-eyes", at = far))
        assertEquals(-1 to 0, defending(RIFLE, "bolt-action-rifle", "dodge", Pos(11, 4))); assertEquals(0 to 0, defending(SWORD, "sword-axe", "dodge"))
        assertEquals(0 to 0, defending(RIFLE, "bolt-action-rifle", "shadow-stalker", Pos(11, 4))); assertEquals(-1 to 0, defending(RIFLE, "bolt-action-rifle", "shadow-stalker", far))
        assertEquals(0 to 0, defending("$RIFLE+sharp-eyes", "bolt-action-rifle", "shadow-stalker", far), "no Long Range modifier, nothing to add to")
        assertEquals(1 to 0, attacking(SWORD, "sword-axe", "assassinate")); assertEquals(0 to 0, attacking(SWORD, "sword-axe", "assassinate") { models[1].activated = true })
        val fortified: GameState.() -> Unit = { models[1].fortified = true }
        assertEquals(1 to 0, attacking(RIFLE, "bolt-action-rifle", "hunter", at = Pos(11, 4), edit = fortified))
    }

    @Test fun `skills that change the weapons - Rulebook p56`() {
        fun w(id: String, vararg s: String) = data.weaponOf(plus("yeoman", id, *s), id)
        assertTrue("CLEAVE 2" in w("sword-axe", "champion").tags); assertEquals(data.weapon("bolt-action-rifle"), w("bolt-action-rifle", "champion"))
        assertEquals(data.weapon("pistol").range!! + 6, w("pistol", "far-shot").range); assertEquals(data.weapon("bolt-action-rifle").range!! + 6, w("bolt-action-rifle", "far-shot").range)
        assertEquals(data.weapon("shotgun").range, w("shotgun", "far-shot").range)
        assertTrue("PISTOL" in w("shotgun", "point-blank").tags); assertTrue("ASSAULT" in w("bolt-action-rifle", "hip-shot").tags)
        assertTrue(w("pistol", "gunslinger").tags.containsAll(listOf("ASSAULT", "IGNORE OFF-HAND"))); assertFalse("ASSAULT" in w("bolt-action-rifle", "gunslinger").tags)
        for (g in data.weapons.values.filter { x -> x.kind == WeaponKind.RANGED && x.tags.any { it.startsWith("BLAST") } && "PISTOL" !in x.tags })
            assertFalse("PISTOL" in data.weaponsOf(m("yeoman").copy(weapons = listOf(g.id), abilities = listOf("point-blank"))).first().tags, g.id)
    }

    @Test fun `a champion strikes twice, the second time with -1 DICE - Rulebook p56`() {
        val g = game(plus("yeoman", "sword-axe", "champion")); val hits = ArrayList<Int>()
        g.rollListener = { e -> e.steps.firstOrNull { it.label == "HIT" }?.let { hits += it.netDice } }
        g.applyAction(Action.Fight(1, "sword-axe"), ScriptedRng(List(40) { 1 }))
        assertEquals(2, hits.size); assertEquals(-1, hits[1] - hits[0])
    }

    @Test fun `a gunslinger shoots with one pistol and then the other - Rulebook p56`() {
        val bare = "yeoman+~bolt-action-rifle-yeoman"; val key = "$bare+pistol+dup:pistol"
        fun shots(k: String): Int {
            val g = game(m(k), at = Pos(11, 4)); var n = 0
            while (n < 5 && g.legalActions().any { it is Action.Shoot }) { g.applyAction(g.legalActions().first { it is Action.Shoot }, ScriptedRng(List(40) { 1 })); n++ }
            return n
        }
        assertEquals(1, shots(key)); assertEquals(2, shots("$key+gunslinger")); assertEquals(1, shots("$bare+pistol+gunslinger"))
    }

    @Test fun `ignore armour by skill - Rulebook p56`() {
        /** The modifiers of the Injury Rolls of two attacks in one Activation. */
        fun mods(key: String, weapon: String, at: Pos, hit: Int): List<Int> {
            val g = game(m(key), m("yeoman+reinforced-armour"), at); val out = ArrayList<Int>()
            g.rollListener = { e -> e.steps.firstOrNull { it.injury }?.let { out += it.flatMod } }
            repeat(2) { g.resolveAttack(g.models[0], data.weaponOf(g.models[0].def, weapon), g.models[1], ScriptedRng(List(3) { hit } + List(40) { 1 })) }
            return out
        }
        assertEquals(listOf(-2, -2), mods("$SWORD+melee-proficiency", "sword-axe", Pos(6, 4), 5))
        assertEquals(listOf(0, -2), mods("$SWORD+melee-proficiency+surgical-strike", "sword-axe", Pos(6, 4), 5), "once per Activation")
        assertEquals(listOf(0, 0), mods("$RIFLE+headshot+ranged-proficiency", "bolt-action-rifle", Pos(11, 4), 6), "a Critical Success")
        assertEquals(listOf(-2, -2), mods("$RIFLE+headshot+ranged-proficiency", "bolt-action-rifle", Pos(11, 4), 5))
    }

    @Test fun `a Down result with Stand Firm, Hard as Nails and Sixth Sense - Rulebook pp56 and 57`() {
        fun twice(vararg s: String, blood: Int = 0): List<InjuryOutcome> { val g = game(plus("yeoman", *s)); g.models[0].blood = blood; return List(2) { g.standfast(g.models[0], InjuryOutcome.DOWN) } }
        assertEquals(listOf(InjuryOutcome.DOWN, InjuryOutcome.DOWN), twice())
        assertEquals(listOf(InjuryOutcome.MINOR_HIT, InjuryOutcome.DOWN), twice("stand-firm"))
        assertEquals(listOf(InjuryOutcome.NO_EFFECT, InjuryOutcome.DOWN), twice("hard-as-nails"))
        assertEquals(listOf(InjuryOutcome.MINOR_HIT, InjuryOutcome.MINOR_HIT), twice("sixth-sense"))
        assertEquals(listOf(InjuryOutcome.DOWN, InjuryOutcome.DOWN), twice("sixth-sense", blood = 1))
        val g = game(plus("yeoman", "sixth-sense")); assertEquals(InjuryOutcome.NO_EFFECT, g.toughSense(g.models[0], InjuryOutcome.DOWN))
        assertEquals(InjuryOutcome.OUT_OF_ACTION, g.standfast(g.models[0], InjuryOutcome.OUT_OF_ACTION))
    }

    @Test fun `movement skills and wounds - Rulebook pp54 and 57`() {
        val plain = game(m("yeoman")); val base = plain.models[0]
        fun of(id: String) = game(plus("yeoman", id))
        assertEquals(-2, of("injury-leg-wound").let { it.moveStat(it.models[0]) } - plain.moveStat(base))
        assertEquals(-1, of("injury-leg-wound").let { it.dashDice(it.models[0]) } - plain.dashDice(base)); assertEquals(1, of("sprinter").let { it.dashDice(it.models[0]) } - plain.dashDice(base))
        assertEquals(1, of("athletic").let { g -> g.climbDiceParts(g.models[0]).sumOf { it.second } } - plain.climbDiceParts(base).sumOf { it.second })
        assertEquals(plain.dashDice(base), of("athletic").let { it.dashDice(it.models[0]) + it.agile(it.models[0]) } - plain.agile(base))
        val n = of("nimble"); assertEquals(n.moveAllowanceH(n.models[0]), n.moveAllowanceH(n.models[0], standing = true)); assertTrue(plain.moveAllowanceH(base, true) < plain.moveAllowanceH(base))
        val i = of("incoming"); assertEquals(36, i.chargeBonuses(i.models[0]).size); assertEquals(6, plain.chargeBonuses(base).size)
        assertEquals(5, i.rollChargeBonus(i.models[0], ScriptedRng(listOf(2, 5)))); assertEquals(5, i.rollChargeBonus(i.models[0], ScriptedRng(listOf(5, 2))))
    }

    @Test fun `nobody strikes at a model with Disengage - Rulebook p57`() {
        fun strikes(d: ModelDef): Int { val g = game(d); var n = 0; g.rollListener = { e -> if (e.steps.any { it.label == "HIT" }) n++ }
            g.applyAction(g.legalActions().first { it is Action.Retreat }, ScriptedRng(List(40) { 1 })); return n }
        assertTrue(strikes(m("yeoman")) > 0); assertEquals(0, strikes(plus("yeoman", "disengage")))
    }

    @Test fun `severe nerve damage makes every Success Roll Risky - Rulebook p54`() {
        fun ends(d: ModelDef): Boolean { val g = game(d); g.applyAction(Action.Fight(1, "sword-axe"), ScriptedRng(List(40) { 1 })); return g.act.ended }
        assertFalse(ends(m(SWORD))); assertTrue(ends(plus(SWORD, "injury-severe-nerve-damage")))
    }

    @Test fun `the possessed run away first - Rulebook p54`() {
        val g = game(plus("yeoman", "injury-possessed"), at = Pos(30, 4)); val first = g.legalActions()
        assertTrue(first.isNotEmpty() && first.all { it is Action.Dash && straightAway(g.models[0], it.to) })
        g.applyAction(first.first(), ScriptedRng(List(40) { 6 })); assertTrue(g.legalActions().any { it is Action.End })
        assertTrue(game(plus("yeoman", "injury-possessed")).legalActions().any { it !is Action.Dash }, "not beside an enemy")
        val shroud = game(plus("yeoman", "injury-possessed", "dignified-conduct"), at = Pos(30, 4)).legalActions(); assertTrue(shroud.isNotEmpty() && shroud.all { it is Action.Dash }, "even if another rule forbids it")
    }

    @Test fun `skill and expertise helps the first roll of the chosen ACTION - Rulebook p57`() {
        fun dash(k: String): Pair<Int, Double> { val g = game(m(k), at = Pos(30, 4)); var net = 99; g.rollListener = { if (net == 99) net = it.steps.first().netDice }
            val plan = g.movePlan(g.models[0], Pos(5, 7), false, g.dashBudget())!!; val shown = g.routeTests(g.models[0], plan, dash = true).single().second
            g.applyAction(Action.Dash(Pos(5, 7)), ScriptedRng(List(40) { 6 })); assertEquals(k != "yeoman" && k.endsWith("dash"), g.act.expertDone); return net to shown }
        val (net, shown) = dash("yeoman+expertise-dash"); assertEquals(SuccessRoll.passChance(net).toDouble(), shown, 1e-9)
        assertEquals(1, net - dash("yeoman").first); assertEquals(0, dash("yeoman+expertise-charge").first - dash("yeoman").first)
        val m = CampaignModel(1, base = "yeoman", skills = listOf("skill-and-expertise"), expertise = "DASH"); assertTrue("expertise-dash" in m.key(data).split("+"))
    }

    @Test fun `deployment of the insomniac, the paranoid and the shell-shocked - Rulebook p54`() {
        fun deploy(keys: List<String>, seed: Long = 3): Pair<GameState, List<Int>> {
            val g = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", keys), Warband("b", listOf("yeoman")), true)
            Deployment.run(g, SeededRng(seed), null) { error("nobody to ask") }
            return g to g.deployedModels.filter { it.side == 0 }.map { it.slot }
        }
        assertEquals(2, deploy(listOf("yeoman", "yeoman", "yeoman+injury-insomniac")).second.first())
        for (seed in 1L..4) { val (g, order) = deploy(listOf("yeoman", "yeoman", "yeoman+injury-paranoid"), seed)
            val p = g.models.first { it.side == 0 && it.slot == 2 }
            for (s in order.takeWhile { it != 2 }) assertTrue(g.apart(p, g.models.first { it.side == 0 && it.slot == s }) > 8.0, "seed $seed") }
        val shocked = (1L..12).map { s -> deploy(listOf("yeoman+injury-shell-shocked"), s).first.models.first { it.side == 0 }.shocked }
        assertEquals(setOf(true, false), shocked.toSet())
        val g = game(plus(SWORD, "injury-shell-shocked")); val calm = g.spec(0, "sword-axe", 1).hitNet; val dash = g.fixedTestParts(g.models[0]).sumOf { it.second }
        g.models[0].shocked = true; assertEquals(-1, g.spec(0, "sword-axe", 1).hitNet - calm); assertEquals(-1, g.fixedTestParts(g.models[0]).sumOf { it.second } - dash)
    }

    @Test fun `muscle damage takes no HEAVY kit - Rulebook p54`() {
        val heavy = data.weapons.values.first { it.id == "machine-gun" }.also { assertTrue("HEAVY" in it.tags) }.id
        fun bad(k: String) = Loadout.problems(data, m(k)).any { "Muscle" in tc.engine.i18n.Tr.read(it) }
        assertTrue(bad("yeoman+$heavy+injury-muscle-damage")); assertFalse(bad("yeoman+$heavy")); assertFalse(bad("$SWORD+injury-muscle-damage"))
    }
}
