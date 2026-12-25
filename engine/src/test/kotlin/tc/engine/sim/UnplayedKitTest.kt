package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-34, part A: the common kit that the lists sell and the game used to label "(not simulated)". */
class UnplayedKitTest {
    private val data = TestShared.data

    private class Pick(val cell: (CellCard) -> Pos) : BloodChooser by NoChoice {
        val asked = ArrayList<String>()
        override fun chooseCell(g: GameState, card: CellCard): Pos { asked += card.title; return cell(card) }
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))
    private fun game(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice, terrain: Map<Pos, Terrain> = emptyMap(), heights: Map<Pos, Int> = emptyMap(), scenario: Scenario? = null): GameState {
        val w = 40; val h = 16
        val b = Board(w, h, List(w * h) { terrain[Pos(it % w, it / w)] ?: Terrain.OPEN }, List(w * h) { heights[Pos(it % w, it / w)] ?: 0 })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = if (scenario == null) GameState(data, b, models, 5, TestShared.cache, ArrayList()) else GameState(data, b, models, 5, TestShared.cache, ArrayList(), scenario = scenario)
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    /** A 1" barricade in column `x`, rows 4-6. */
    private fun barricade(x: Int) = (4..6).associate { Pos(x, it) to Terrain.COVER }
    private fun hitDice(g: GameState, w: String) = g.attackContext(g.models[0], data.weapon(w), g.models[1]).hitParts

    @Test fun `Silent - a Silenced Pistol rolls +1 DICE from behind the terrain it touches (Rulebook p35)`() {
        val open = game(t(0, "heretic-priest+silenced-pistol", 5), t(1, "yeoman", 11))
        val behind = game(t(0, "heretic-priest+silenced-pistol", 5), t(1, "yeoman", 11), terrain = barricade(6), heights = barricade(6).mapValues { 1 })
        val away = game(t(0, "heretic-priest+silenced-pistol", 5), t(1, "yeoman", 11), terrain = barricade(4), heights = barricade(4).mapValues { 1 })
        fun silent(g: GameState) = hitDice(g, "silenced-pistol").filter { "Silent" in it.first }.sumOf { it.second }
        assertEquals(listOf(0, 1, 0), listOf(silent(open), silent(behind), silent(away)))
        assertTrue(hitDice(behind, "pistol").none { "Silent" in it.first }, "another pistol gains nothing")
    }

    @Test fun `Evil Power - a Blasphemous Staff adds +1 DICE to rolls but not to a Dash or an attack (Heretic Legions p7)`() {
        val g = game(t(0, "heretic-priest+blasphemous-staff", 5), t(1, "yeoman", 11))
        val m = g.models[0]
        fun evil(what: String) = g.fixedTestParts(m, what).filter { "Evil Power" in it.first }.sumOf { it.second }
        assertEquals(1, evil("CLIMB"))
        for (w in listOf("RISKY DASH", "TORTURE", "NECROTIC GAZE")) assertEquals(0, evil(w), w)
        assertTrue(hitDice(g, "blasphemous-staff").none { "Evil Power" in it.first })
    }

    @Test fun `Fiery Exodus - a Hellbound Soul Contract bleeds the enemies beside its bearer (Rulebook p40)`() {
        val g = game(t(0, "heretic-trooper", 9), t(1, "heretic-trooper+hellbound-soul-contract", 5), t(0, "heretic-trooper", 4), t(0, "heretic-trooper", 8, 9))
        val (far, bearer, beside) = g.models
        bearer.status = Status.OUT
        g.onOut(bearer)
        assertEquals(listOf(0, 1, 0), listOf(far.blood, beside.blood, g.models[3].blood))
        assertTrue(g.log!!.any { "Fiery Exodus" in it })
    }

    @Test fun `Gather Knowledge - the third enemy Out of Action beside a Combat Biologist scores the deed (Mercenaries p9)`() {
        val g = game(t(0, "combat-biologist-antioch", 5), t(1, "yeoman", 4), t(1, "yeoman", 6), t(1, "yeoman", 5, 4), t(1, "yeoman", 20), scenario = Scenario.I)
        assertTrue("Gather Knowledge" in ScenarioBrief.warbandDeeds(g, 0)); assertFalse("Gather Knowledge" in ScenarioBrief.warbandDeeds(g, 1))
        fun out(i: Int) { g.models[i].status = Status.OUT; g.onOut(g.models[i]) }
        out(4); out(1); out(2)
        assertFalse("Gather Knowledge" in g.deeds[0], "one of the three fell far away")
        out(3)
        assertTrue("Gather Knowledge" in g.deeds[0])
        val row = ScenarioBrief.deeds(Scenario.I, listOf("Gather Knowledge")).last()
        assertEquals(1, row.vp); assertTrue("Mercenaries" in row.source)
    }

    @Test fun `Goetic Magick in Heretic Legions - the Warlock pays with Blood Markers of enemies and friendly Wretched (Mercenaries p13)`() {
        val g = game(t(0, "goetic-warlock-legions", 5), t(0, "legion-wretched", 6), t(1, "yeoman", 9), t(1, "yeoman", 20))
        val (w, own, e) = g.models
        w.sin = 5; w.blood = 3
        assertEquals(0, g.spellBlood(0, w), "its own markers and Sin Markers pay nothing")
        own.blood = 1; e.blood = 2
        assertEquals(3, g.spellBlood(0, w))
        g.payBlood(2, 0, w)
        assertEquals(listOf(0, 1, 5), listOf(own.blood, e.blood, w.sin), "the friend's first")
        val court = game(t(0, "goetic-warlock", 5), t(1, "yeoman", 9))
        court.models[1].blood = 2
        assertEquals(0, court.spellBlood(0, court.models[0]), "a Court Warlock still pays with Sin Markers")
    }

    // ---------- Harrowing Assault (Tartarus Claws, Heretic Legions p.7) ----------
    private fun clawed(pick: (CellCard) -> Pos): Pair<GameState, Pick> {
        val p = Pick(pick)
        val g = game(t(0, "death-commando+tartarus-claws", 5), t(1, "yeoman", 6), t(1, "yeoman", 9), t(1, "yeoman", 30), chooser = p)
        val fight = g.legalActions().filterIsInstance<Action.Fight>().first { it.weaponId == "tartarus-claws" }
        g.apply(fight, ScriptedRng(List(80) { 6 }))
        return g to p
    }

    @Test fun `Harrowing Assault - a kill lets the claws move 3 inches and Fight a new enemy (Heretic Legions p7)`() {
        val (g, p) = clawed { it.suggested }
        assertEquals(listOf("Harrowing Assault"), p.asked)
        assertTrue(g.near(g.models[0], g.models[2]), "the suggestion is beside the next enemy: ${g.models[0].pos}")
        val fights = g.legalActions().filterIsInstance<Action.Fight>()
        assertTrue(fights.isNotEmpty() && fights.all { it.targetId == 2 }, "$fights")
        g.apply(fights.first { it.weaponId == "tartarus-claws" }, ScriptedRng(List(80) { 6 }))
        assertEquals(1, p.asked.size, "once per Turn")
        assertTrue(g.legalActions().none { it is Action.Fight })
    }

    @Test fun `Harrowing Assault - the player may stay, and then there is no second Fight (Heretic Legions p7)`() {
        val (g, _) = clawed { it.stay!! }
        assertEquals(Pos(5, 5), g.models[0].pos)
        assertTrue(g.legalActions().none { it is Action.Fight })
    }

    // ---------- Glorious Advance (Petals of Blood Roses, Court p.19) ----------
    private val gunner = "yeoman+grenade-launcher"
    private val grenade = data.weapon("grenade-launcher")

    @Test fun `Glorious Advance - the Petals move the target point of a BLAST off a DEMONIC model (Court p19)`() {
        val p = Pick { c -> c.options.filter { it.y == 5 }.maxBy { it.x } }
        val g = game(t(0, gunner, 5), t(1, "praetor", 12), t(1, "wretched+petals-of-blood-roses", 12, 7), t(0, "yeoman", 18), chooser = p)
        g.blast(g.models[0], grenade, g.models[1], 2, ScriptedRng(listOf(6, 6, 6, 6, 6) + List(80) { 6 }))
        assertEquals(listOf("Glorious Advance"), p.asked)
        assertEquals(Status.ACTIVE, g.models[1].status); assertEquals(0, g.models[1].blood)
        assertTrue(g.models[3].status != Status.ACTIVE || g.models[3].blood > 0, "the BLAST lands 6 inches on, on the attacker's own friend")
    }

    @Test fun `Glorious Advance - no DEMONIC model near the Petals leaves the BLAST alone (Court p19)`() {
        val p = Pick { it.suggested }
        val far = game(t(0, gunner, 5), t(1, "praetor", 12), t(1, "wretched+petals-of-blood-roses", 12, 12), chooser = p)
        far.blast(far.models[0], grenade, far.models[1], 2, ScriptedRng(List(80) { 6 }))
        val plain = game(t(0, gunner, 5), t(1, "wretched+petals-of-blood-roses", 12), chooser = p)
        plain.blast(plain.models[0], grenade, plain.models[1], 2, ScriptedRng(List(80) { 6 }))
        assertTrue(p.asked.isEmpty(), "${p.asked}")
    }

    @Test fun `Glorious Advance - a BLAST aimed at a point is moved too (Court p19)`() {
        val p = Pick { c -> c.options.filter { it.y == 5 }.maxBy { it.x } }
        val g = game(t(0, gunner, 5), t(1, "praetor", 12), t(1, "wretched+petals-of-blood-roses", 12, 7), chooser = p)
        g.blastAtPoint(g.models[0], Pos(13, 5), grenade, 2, ScriptedRng(List(80) { 6 }))
        assertEquals(listOf("Glorious Advance"), p.asked)
        assertEquals(Status.ACTIVE, g.models[1].status); assertEquals(0, g.models[1].blood)
    }
}
