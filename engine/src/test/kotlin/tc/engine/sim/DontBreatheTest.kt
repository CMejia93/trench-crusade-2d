package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import tc.engine.data.WeaponDef
import tc.engine.dice.Rng
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.net.ScenarioDto
import tc.engine.rules.ResolvedAttack

/** SCENARIOS-28: X Don't Breathe (Rulebook p.94-95): the zones of two depths, the gas mines and their clouds, the Bunkers, the Demo Charges, the Victory Points and the deeds. */
class DontBreatheTest {
    private val data = TestShared.data
    private val x = Scenario.X
    private val b = x.board()
    private fun at(x: Int, y: Int) = Maps.toBoard(Maps.gasLine, Pos(x, y))
    private val y = "yeoman"; private val elite = "lieutenant"; private val flamer = "shock-trooper+flamethrower"
    private val far = at(2, 2)
    /** Open ground in the attacker's zone, for the clouds of a test. */
    private val mid = at(4, 24)
    private val none get() = ScriptedRng(emptyList())
    private val sixes get() = ScriptedRng(List(400) { 6 })
    private val ones get() = ScriptedRng(List(400) { 1 })
    private val log = ArrayList<String>()
    /** Side 0 attacks. */
    private fun game(vararg ms: Triple<Int, String, Pos>, turns: Int = 5): GameState {
        log.clear()
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, p) -> ModelState(i, s, i, data.model(id), p) }, turns, TestShared.cache, log, scenario = x)
        g.scene.attacker = 0; g.leftSide = 0; g.setUpBunkers(); g.startTurn(SeededRng(1)); for (m in g.models) m.toughUsed = true
        g.beginActivation(g.models[0]); return g
    }
    private fun GameState.casts(id: String) = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == id }
    private fun GameState.next(m: Int) { endActivation(); models[m].activated = false; beginActivation(models[m]) }
    private fun GameState.cloud(p: Pos) = sceneMarker(SceneMarkerKind.CLOUD, 1 + scene.markers.size, Pt.centreOf(p)).also { scene.markers += it }
    private fun GameState.mine(p: Pos, live: Boolean) { val k = MineMarker(mines.size + 1, Pt.centreOf(p), 1, 3, 0.0); k.live = live; mines += GameState.Mine(setOf(p), -1, k) }
    private val GameState.bunkers get() = scene.markers.filter { it.kind == SceneMarkerKind.BUNKER }
    private val GameState.charges get() = scene.markers.filter { it.kind == SceneMarkerKind.CHARGE }
    /** The ground on the left of Bunker [n], [d]" off its wall. */
    private fun by(n: Int, d: Int = 0): Pos { val c = b.bunkerPieces[n - 1]; val left = c.minOf { it.x }; val ys = c.filter { it.x == left }.map { it.y }.sorted(); return Pos(left - 1 - d, ys[ys.size / 2]) }
    private fun Pos.right(n: Int) = Pos(x + n, y)

    @Test fun `zones of 10 and 18 inches with 20 between, six Trench sections and four Bunkers in the defender's and nothing else in either (p94)`() {
        assertEquals(48 to 48, b.layoutWidth to b.height); assertEquals(10 to 18, b.zoneDepth to b.zoneRight); assertEquals(20, b.stripRight + 1 - b.stripLeft)
        assertEquals(6, b.sectionAreas().size)
        for (a in b.sectionAreas()) { assertTrue(a.maxOf { it.y } - a.minOf { it.y } + 1 >= 8); assertEquals(4, a.maxOf { it.x } - a.minOf { it.x } + 1) }
        assertEquals(4, b.bunkerPieces.size); assertTrue(b.bunkerPieces.flatten().all { it.x > b.fieldRight - 18 })
        for (dx in 0 until 10) for (dy in 0 until b.height) assertNull(b.featureAt(Pos(b.fieldLeft + dx, dy)))
        assertTrue(b.features.filter { f -> f.cells.any { it.x > b.fieldRight - 18 } }.all { Maps.isZoneTrench(it) || it.dress == Dress.PILLBOX })
        assertNull(x.misfit(Maps.gasLine)); assertEquals(listOf("gas-line"), Maps.all.filter { x.misfit(it) == null }.map { it.id })
        assertEquals(emptyList(), MapValidator.playable(Maps.gasLine).blocking.map { it.message })
    }

    @Test fun `the depths go through a saved table, a match and the generator's view of an old one`() {
        val l = MapIo.fromJson(MapIo.toJson(Maps.gasLine)); assertEquals(10 to 18, l.zone to l.zoneRight); assertNull(x.misfit(l))
        assertEquals(18, tc.engine.play.net.BoardDto.of(b).board().zoneRight); assertEquals(x.rules, ScenarioDto(x).scenario(b).rules); assertEquals(18, ScenarioDto(x).scenario(b).zoneRight)
        assertEquals(6 to 6, Maps.trenchLine.zone to Maps.trenchLine.zoneRight)
    }

    private fun warbands(a: Int, c: Int) = Warband("A", List(a) { if (it < 2) elite else y }) to Warband("B", List(c) { y })
    private fun fresh(a: Int, c: Int): GameState { val (p, q) = warbands(a, c); log.clear(); return Simulator.newGameUndeployed(data, TestShared.cache, p, q, aOnLeft = true, log = log, scenario = x) }

    @Test fun `twelve gas mines, eight live, at least eight in the 20 inches and up to four in the defender's zone (p94)`() {
        val g = fresh(5, 4); g.scene.attacker = 0; g.leftSide = 0; g.setUpMines(SeededRng(3)) { null }
        assertEquals(12, g.mineMarkers().size); assertEquals(8, g.mineMarkers().count { it.live })
        assertTrue(g.mineMarkers().all { it.at.cell.x in b.fieldRight - 37..b.fieldRight - 18 }, "the AI lays all of them in front")
        val h = fresh(5, 4); h.scene.attacker = 0; h.leftSide = 0; var asked = 0
        h.setUpMines(SeededRng(3)) { { c -> asked++; if (asked <= 12) c.options.last() else c.stay!! } }
        assertEquals(12, h.mineMarkers().size); assertEquals(4, h.mineMarkers().count { it.at.cell.x > b.fieldRight - 18 })
    }

    @Test fun `a live mine leaves a Gas Cloud, with GAS in place of SHRAPNEL and a Blood Marker for each model within 6 inches (p94, p26)`() {
        fun walk(who: String, live: Boolean, rng: Rng = ones): GameState {
            val g = game(Triple(0, who, mid), Triple(0, y, mid.right(9)), Triple(1, y, at(2, 40))); g.mine(mid.right(5), live)
            g.walk(g.models[0], g.movePlan(g.models[0], mid.right(4))!!.cells, rng); return g
        }
        val g = walk(y, true); val k = g.scene.markers.single { it.kind == SceneMarkerKind.CLOUD }
        assertEquals(mid.right(5), k.at.cell); assertTrue(g.mines.isEmpty()); assertEquals(1, g.models[1].blood, "a friend 4 inches from it"); assertEquals(0, g.models[2].blood)
        assertTrue(g.models[0].blood >= 2, log.toString()); assertEquals(mid.right(4), g.models[0].pos, "the move goes on")
        val dud = walk(y, false); assertTrue(dud.scene.markers.none { it.kind == SceneMarkerKind.CLOUD }); assertEquals(0, dud.models[0].blood)
        val grail = walk("corpse-guard", true); assertEquals(1, grail.scene.markers.count { it.kind == SceneMarkerKind.CLOUD }); assertEquals(walk(y, true).models[0].blood - 2, grail.models[0].blood, "NEGATE GAS: neither marker")
        val out = walk(y, true, sixes); assertFalse(out.models[0].alive); assertEquals(1, out.scene.markers.count { it.kind == SceneMarkerKind.CLOUD }, "the cloud is there all the same")
    }

    @Test fun `mines set off by the same step go off in the defender's order, each resolved in full (p94)`() {
        val g = game(Triple(0, y, mid), Triple(1, y, at(2, 40))); g.mine(mid.right(6).copy(y = mid.y - 1), true); g.mine(mid.right(6).copy(y = mid.y + 1), true)
        val cards = ArrayList<ChoiceCard>(); g.choosers[1] = object : BloodChooser {
            override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
            override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
            override fun choose(g: GameState, card: ChoiceCard): Int { cards += card; return 1 }
        }
        g.walk(g.models[0], g.movePlan(g.models[0], mid.right(4))!!.cells, ones)
        assertEquals(2, cards.single().options.size); assertEquals(listOf(2, 1), g.scene.markers.filter { it.kind == SceneMarkerKind.CLOUD }.map { it.number })
    }

    @Test fun `a model Activated within 6 inches of a cloud's centre gains one Blood Marker, and none with NEGATE GAS (p94, p26)`() {
        val g = game(Triple(0, y, far), Triple(0, y, mid), Triple(0, y, mid.right(8)), Triple(0, "corpse-guard", mid.copy(y = mid.y + 2)), Triple(1, y, at(2, 40)))
        g.cloud(mid.right(1)); g.cloud(mid.right(-1))
        g.next(1); assertEquals(1, g.models[1].blood, "one, with two clouds"); g.next(2); assertEquals(0, g.models[2].blood); g.next(3); assertEquals(0, g.models[3].blood)
    }

    @Test fun `a cloud is a target for BLAST and FIRE only, and a hit makes it explode (p94)`() {
        val g = game(Triple(0, flamer, mid), Triple(1, y, mid.right(6)), Triple(1, y, mid.right(10)), Triple(1, y, at(2, 40))); val k = g.cloud(mid.right(5))
        val shot = g.casts(EXPLODE_CLOUD).single(); assertTrue(shot.cmd!!.endsWith("flamethrower")); assertNull(g.actionRoll(g.models[0], shot), "it never misses")
        g.apply(shot, sixes); assertTrue(k.gone); assertFalse(g.models[1].alive, log.toString()); assertTrue(g.models[2].alive, "5 inches away"); assertTrue(g.models[0].alive)
        val miss = game(Triple(0, "$y+hellblade", mid), Triple(1, y, at(2, 40))); val m = miss.cloud(mid.right(1)); val cut = miss.casts(EXPLODE_CLOUD).single(); assertNotNull(miss.actionRoll(miss.models[0], cut)); miss.apply(cut, ones); assertFalse(m.gone)
        val rifle = game(Triple(0, y, mid), Triple(1, y, at(2, 40))); rifle.cloud(mid.right(5)); assertTrue(rifle.casts(EXPLODE_CLOUD).isEmpty())
    }

    @Test fun `an explosion blows a model that is left D3 inches straight away from the centre (p94)`() {
        val g = game(Triple(0, y, far), Triple(1, y, mid.right(2)), Triple(1, y, at(2, 40))); val k = g.cloud(mid)
        // 4 INJURY DICE that come to nothing much, then 5 on the D3: 3"
        g.explodeCloud(k, g.models[0], ScriptedRng(listOf(1, 1, 1, 1, 5) + List(40) { 1 }))
        assertTrue(g.models[1].alive, log.toString()); assertEquals(mid.right(5), g.models[1].pos, log.toString())
        val h = game(Triple(0, y, far), Triple(1, y, mid.right(2)), Triple(1, y, mid.right(4)), Triple(1, y, at(2, 40)))
        h.explodeCloud(h.cloud(mid), h.models[0], ScriptedRng(List(60) { 1 }.toMutableList().also { it[4] = 5 })); assertEquals(mid.right(3), h.models[1].pos, "stopped by the model behind it: $log")
    }

    @Test fun `a cloud caught in a BLAST explodes, and its own explosion sets off no other (p94)`() {
        val g = game(Triple(0, "shock-trooper+grenade-launcher", mid), Triple(1, y, mid.copy(y = mid.y - 8)), Triple(1, y, at(2, 40)))
        val near = g.cloud(mid.copy(y = mid.y - 10)); val off = g.cloud(mid.copy(y = mid.y - 14))
        g.blast(g.models[0], data.weapon("grenade-launcher"), g.models[1], 3, sixes); assertTrue(near.gone, log.toString()); assertFalse(off.gone)
    }

    @Test fun `every ELITE attacker places one Demo Charge in contact and detonates it later, with no roll (p95)`() {
        val g = game(Triple(0, elite, by(1)), Triple(0, y, by(4)), Triple(1, elite, by(3)), Triple(1, y, by(1, 2).copy(y = by(1).y + 1)))
        val place = g.casts(PLACE_CHARGE).single(); assertNull(g.actionRoll(g.models[0], place))
        g.apply(place, none); assertEquals(1, g.charges.single().number); assertFalse(g.act.ended)
        assertTrue(g.casts(PLACE_CHARGE).isEmpty(), "it had one")
        g.models[0].pos = by(1, 6)
        val go = g.casts(DETONATE_CHARGE).single(); assertNull(g.actionRoll(g.models[0], go)); g.apply(go, sixes)
        assertTrue(g.bunkers[0].gone); assertTrue(g.charges.single().gone); assertFalse(g.models[3].alive, "within 3 inches"); assertTrue(g.models[0].alive); assertTrue(g.casts(DETONATE_CHARGE).isEmpty())
        g.next(1); assertTrue(g.casts(PLACE_CHARGE).isEmpty(), "not ELITE"); g.next(2); assertTrue(g.casts(PLACE_CHARGE).isEmpty(), "the defender has none")
        val was = g.vp.toList(); g.scoreBunkers(); assertEquals(was[0] + 2, g.vp[0]); assertEquals(was[1], g.vp[1]); g.scoreBunkers(); assertEquals(was[0] + 2, g.vp[0], "for the Turn it was destroyed in")
    }

    @Test fun `the Injury Roll of a Demo Charge ignores armour (p95)`() {
        fun blood(who: String): Int { val g = game(Triple(0, elite, by(1)), Triple(1, who, by(1).copy(y = by(1).y + 1)), Triple(1, y, far)); g.apply(g.casts(PLACE_CHARGE).single(), none); g.models[0].pos = by(1, 6); g.next(0)
            g.apply(g.casts(DETONATE_CHARGE).single(), ScriptedRng(listOf(4, 3) + List(20) { 1 })); return if (g.models[1].status == Status.DOWN) 9 else g.models[1].blood }
        assertEquals(blood(y), blood("shock-trooper+reinforced-armour"))
    }

    @Test fun `a charge is lost with the model that placed it (p95)`() {
        val g = game(Triple(0, elite, by(1)), Triple(0, elite, by(2)), Triple(1, y, far)); g.apply(g.casts(PLACE_CHARGE).single(), none)
        g.applyHazardInjury(g.models[0], 9, sixes, "test"); assertFalse(g.models[0].alive); assertTrue(g.charges.single().gone); assertFalse(g.bunkers[0].gone)
    }

    @Test fun `Bunkers are worth 4 Victory Points at the end to the side with more models within an inch (p95)`() {
        val g = game(Triple(0, y, by(1)), Triple(1, y, by(1, 1).copy(y = by(1).y + 1)), Triple(1, y, by(2)), Triple(1, y, by(3)), Triple(0, y, by(4, 1)))
        assertEquals(listOf(-1, 1, 1, 0), g.bunkers.map { g.bunkerHolder(it) }.let { l -> listOf(-1, l[1], l[2], l[3]) })
        g.models[1].pos = far; assertEquals(0, g.bunkerHolder(g.bunkers[0]))
        g.bunkers[3].gone = true; val was = g.vp[0] to g.vp[1]; g.scoreHeldBunkers(); assertEquals((was.first + 4) to (was.second + 8), g.vp[0] to g.vp[1])
    }

    @Test fun `Burning Sight and Combustive (p95)`() {
        fun deeds(from: Pos, foes: Int): Set<String> { val g = game(Triple(0, y, from), Triple(1, y, at(2, 40)), *Array(foes) { Triple(1, y, mid.copy(y = mid.y + 1 + it)) }); g.explodeCloud(g.cloud(mid), g.models[0], sixes); return g.deeds[0].keys.toSet() }
        assertEquals(setOf("Burning Sight"), deeds(mid.copy(y = mid.y - 17), 1)); assertEquals(emptySet(), deeds(mid.copy(y = mid.y - 10), 1)); assertEquals(setOf("Combustive"), deeds(mid.copy(y = mid.y - 10), 2))
    }

    @Test fun `Deep Breaths is for an enemy forced into the gas that goes Out of Action there (p95)`() {
        fun forced(by: Int, inside: Boolean): GameState { val g = game(Triple(0, y, far), Triple(1, y, mid.right(if (inside) 5 else 8)), Triple(1, y, at(2, 40))); g.cloud(mid); g.forcedPath(g.models[1], (1..3).map { g.models[1].pos.right(-it) }, by, none); g.applyHazardInjury(g.models[1], 9, sixes, "test"); assertFalse(g.models[1].alive); return g }
        assertTrue("Deep Breaths" in forced(0, false).deeds[0], log.toString()); assertFalse("Deep Breaths" in forced(0, true).deeds[0], "it was in it already"); forced(1, false).let { g -> assertTrue(g.deeds[0].isEmpty() && g.deeds[1].isEmpty()) }
    }

    @Test fun `Iron Lungs and Poisonous Rage (p95)`() {
        val g = game(Triple(0, y, by(1)), Triple(1, y, far)); g.cloud(by(1, 3)); g.scoreBunkers(); assertFalse("Iron Lungs" in g.deeds[0]); g.scoreBunkers(); assertTrue("Iron Lungs" in g.deeds[0])
        val h = game(Triple(0, y, by(1)), Triple(1, y, far)); h.cloud(by(1, 3)); h.scoreBunkers(); h.models[0].pos = by(1, 8); h.scoreBunkers(); h.models[0].pos = by(1); h.scoreBunkers(); assertFalse("Iron Lungs" in h.deeds[0])
        fun rage(d: Int): Boolean { val r = game(Triple(0, y, mid), Triple(1, y, mid.right(1)), Triple(1, y, at(2, 40))); r.cloud(mid.copy(y = mid.y - d)); r.sceneKill(r.models[0], r.meleeWeapons(r.models[0]).first(), r.models[1], dive = false, fell = false); return "Poisonous Rage" in r.deeds[0] }
        assertTrue(rage(6)); assertFalse(rage(-9))
    }

    @Test fun `the attacker's infiltrators keep more than 8 inches from every Bunker (p95)`() {
        val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model(y), Pos(-1, -1)), ModelState(1, 1, 0, data.model(y), Pos(-1, -1))), 5, TestShared.cache, ArrayList(), scenario = x); g.setUpBunkers()
        assertTrue(g.bunkersGap(g.models[0], Pt.centreOf(by(1, 7))) < 8); assertTrue(g.bunkersGap(g.models[0], Pt.centreOf(by(1, 9))) > 8)
    }

    @Test fun `the defender deploys six and the attacker six and a D3, and the rest come as reinforcements (p94, p91)`() {
        val g = fresh(12, 10); assertEquals(6, x.rules.deployCap); assertTrue(x.rules.attackerCapD3); assertEquals(3, x.rules.endRoll); assertEquals(5, x.turns)
        assertTrue(g.models.size == 22)
    }

    @Test fun `a whole game between two AIs lays the mines, breathes the gas and is the same for the same seed (p94)`() {
        val (a, c) = warbands(9, 8)
        fun play(seed: Long): List<String> { val l = ArrayList<String>(); val r = Simulator.playOne(data, TestShared.cache, a, c, seed, log = l, scenario = x); assertTrue(r.turns in 1..6); return l }
        val l = play(7); assertEquals(l, play(7)); assertTrue((7L..9L).map(::play).flatten().any { "Gas Cloud" in it }, l.takeLast(40).toString())
    }
}
