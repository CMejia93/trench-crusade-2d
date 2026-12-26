package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
        assertNotNull(g.deedBy[0]["Gather Knowledge"])
        val row = ScenarioBrief.deeds(Scenario.I, listOf("Gather Knowledge")).last()
        assertEquals(1, row.vp); assertTrue("Mercenaries" in row.source)
    }

    @Test fun `Goetic Magick in a Heretic Legions warband - the Warlock pays with Blood Markers of enemies and friendly Wretched (Mercenaries p13)`() {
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

    // ---------- part B: Glory items (Rulebook pp.68-74) ----------
    private fun ones(n: Int = 60) = List(n) { 1 }
    private class Answer(val option: Int? = null) : BloodChooser by NoChoice {
        val cards = ArrayList<ChoiceCard>()
        override fun choose(g: GameState, card: ChoiceCard): Int { cards += card; return option ?: card.suggested }
    }

    /** Side 0 has four models of which three are Down, so it needs a Morale Check at the end of the Turn. */
    private fun shaky(first: String, second: String, chooser: BloodChooser): GameState {
        val g = game(t(0, first, 3), t(0, second, 5), t(0, second, 7), t(0, second, 9), t(1, "yeoman", 30), chooser = chooser, scenario = Scenario.I)
        for (i in 1..3) g.models[i].status = Status.DOWN
        return g
    }
    private fun GameState.failMorale() = endTurn(ScriptedRng(ones()))

    @Test fun `Rally to the Flag - a Great Banner makes the Morale Check a Success, also with its bearer Down (Rulebook p71)`() {
        val a = Answer()
        val g = shaky("lieutenant+great-banner-of-new-antioch", "yeoman", a)
        g.models[0].status = Status.DOWN; g.shaken[0] = true
        g.failMorale()
        assertEquals(1, a.cards.size); assertFalse(g.over); assertFalse(g.shaken[0])
        assertTrue("Hold Your Ground" in g.deeds[0])
        val h = shaky("lieutenant+great-banner-of-new-antioch", "yeoman", Answer(1)).also { it.failMorale() }
        assertTrue(h.over); assertEquals(0, h.fledSide)
        val gone = shaky("lieutenant+great-banner-of-new-antioch", "yeoman", a).also { it.models[0].status = Status.OUT; it.failMorale() }
        assertTrue(gone.shaken[0], "no banner on the battlefield: the roll fails")
    }

    @Test fun `Standfast - Ducal Winged Armour and Machine Armour turn Down into a Minor Hit, also in a Fall (Rulebook p70)`() {
        for (key in listOf("lieutenant+battlefield-title+ducal-winged-armour", "lieutenant+machine-armour")) {
            val g = game(t(0, key, 5), t(1, "yeoman", 20))
            g.applyHazardInjury(g.models[0], 0, ScriptedRng(listOf(4, 4) + ones()), "test", armour = false)
            assertEquals(Status.ACTIVE, g.models[0].status, key); assertEquals(1, g.models[0].blood, key)
        }
        val bare = game(t(0, "lieutenant", 5), t(1, "yeoman", 20))
        bare.applyHazardInjury(bare.models[0], 0, ScriptedRng(listOf(4, 4) + ones()), "test", armour = false)
        assertEquals(Status.DOWN, bare.models[0].status)
    }

    @Test fun `Myrmidon Wings - Ducal Winged Armour gives a 10 inch flying move (Rulebook p70)`() {
        val m = data.model("lieutenant+battlefield-title+ducal-winged-armour")
        assertEquals(10, m.move); assertTrue("FLYING" in m.keywords, "${m.keywords}")
    }

    @Test fun `Regimental Kasik - Janissaries that fall do not count for Morale and it leads their Mehteran (Rulebook p73)`() {
        val g = shaky("janissary-officer+regimental-kasik", "janissary", Answer())
        assertEquals(0, g.lostForMorale(0))
        g.models[0].status = Status.OUT
        assertEquals(4, g.lostForMorale(0), "the bearer is gone")
        val h = game(t(0, "janissary+mehteran", 5), t(0, "janissary-officer+regimental-kasik", 7), t(0, "azeb-skirmisher", 6), t(1, "yeoman", 30))
        assertEquals(1, h.dashDice(h.models[0]), "${h.dashDiceParts(h.models[0])}")
        assertEquals(0, h.dashDice(h.models[2]), "no Fanfare for the others")
    }

    @Test fun `Enhanced Accuracy - a Sniper Scope takes Long Range off one Rifle, the dearer of two (Rulebook p74)`() {
        fun range(key: String, w: String): Int { val g = game(t(0, key, 2), t(1, "yeoman", 22)); return TestShared.cache.get(g.attackContext(g.models[0], data.weapon(w), g.models[1])).first.spec.hitNet }
        assertEquals(range("lieutenant+bolt-action-rifle", "bolt-action-rifle") + 1, range("lieutenant+bolt-action-rifle+sniper-scope", "bolt-action-rifle"))
        assertEquals("semi-automatic-rifle", data.scopedRifle(data.model("lieutenant+bolt-action-rifle+semi-automatic-rifle+sniper-scope"))!!.id)
        assertEquals(null, data.scopedRifle(data.model("lieutenant+pistol+sniper-scope")))
        assertEquals(setOf("Ophidian Rifle", "Automatic Rifle", "Bolt-Action Rifle", "Bolt-Action Rifle (Yeoman)", "Semi-Automatic Rifle", "Sniper Rifle", "Lightbringer Rifle", "Anti-Materiel Rifle", "Infested Rifle"),
            data.weapons.values.filter { it.kind == tc.engine.data.WeaponKind.RANGED && "Rifle" in it.name }.map { it.name }.toSet())
    }

    @Test fun `Spirit of the Beast - a Bestial Skin Cloak adds a die to one attack or Dash each Turn (Rulebook p70)`() {
        val a = Answer(0)
        val g = game(t(0, "praetor+bestial-skin-cloak", 5), t(1, "yeoman", 6), chooser = a)
        val w = g.meleeWeapons(g.models[0]).first()
        g.resolveAttack(g.models[0], w, g.models[1], ScriptedRng(ones()))
        g.resolveAttack(g.models[0], w, g.models[1], ScriptedRng(ones()))
        assertEquals(1, a.cards.size, "once per Turn"); assertEquals(3, a.cards[0].options.size)
        assertEquals(0, g.beastDash(g.models[0], 0), "and spent for the Dash too")
        val keep = Answer(1)
        val h = game(t(0, "praetor+bestial-skin-cloak", 5), t(1, "yeoman", 30), chooser = keep)
        assertEquals(0, h.beastDash(h.models[0], 0)); assertTrue(h.beastReady(h.models[0]), "kept for later")
        val ai = game(t(0, "praetor+bestial-skin-cloak", 5), t(1, "yeoman", 30), chooser = Answer())
        assertEquals(1, ai.beastDash(ai.models[0], 0)); assertFalse(ai.beastReady(ai.models[0]))
    }

    @Test fun `Gruesome Weight - a Cruel Helmet starts Down, and torturing it on Turn 1 pays a Sin Marker more (Rulebook p70)`() {
        fun start() = game(t(0, "praetor+torture-instrument", 5), t(0, "wretched+cruel-helmet", 6), t(0, "wretched", 4), t(1, "yeoman", 30))
        val g = start()
        assertEquals(Status.DOWN, g.models[1].status); assertEquals(0, g.models[1].blood); assertEquals(Status.ACTIVE, g.models[2].status)
        val a = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "torture" && it.targetId == 1 }
        fun gain(x: GameState, die: Int): Int { val before = x.models[0].sin; x.apply(a, ScriptedRng(List(60) { die })); return x.models[0].sin - before }
        assertEquals(1, gain(g, 1), "a miss still pays 1"); assertEquals(2, gain(start(), 6))
        val late = start(); late.models[1].activated = true
        assertTrue(late.legalActions().none { it is Action.Cast && it.spell == "torture" && it.targetId == 1 }, "once it has Activated a Down model cannot be tortured")
    }

    // ---------- part C ----------
    private class Silver(var use: Boolean) : BloodChooser by NoChoice {
        val gains = ArrayList<Double>()
        override fun silver(g: GameState, side: Int, gain: Double): Boolean { gains += gain; return use }
    }

    @Test fun `Luck of the Devil - three dice of a Piece of Silver count as a 6, one per roll and never on an Injury Roll (Rulebook p74)`() {
        val yes = Silver(false)
        val g = game(t(0, "praetor+piece-of-silver", 5), t(1, "yeoman", 6), chooser = yes)
        assertEquals(listOf(3, 0), g.silver.toList()); yes.use = true
        val rolled = g.successDice(0, 0, ScriptedRng(listOf(1)))
        assertEquals(listOf(6, 1), rolled.dice, "one die is not rolled"); assertEquals(2, g.silver[0])
        assertEquals(6, g.d6(0, ScriptedRng(emptyList()))); assertEquals(1, g.silver[0])
        val before = g.silver[0]
        g.applyHazardInjury(g.models[0], 0, ScriptedRng(ones()), "test", armour = false)
        assertEquals(before, g.silver[0], "an Injury Roll takes none")
        assertEquals(4, g.d6(1, ScriptedRng(listOf(4))), "the other side has none")
        g.d6(0, ScriptedRng(emptyList())); assertEquals(2, g.d6(0, ScriptedRng(listOf(2))), "all three are used")
        val no = game(t(0, "praetor+piece-of-silver", 5), t(1, "yeoman", 6), chooser = Silver(false))
        assertEquals(listOf(2, 3), no.successDice(0, 0, ScriptedRng(listOf(2, 3))).dice); assertEquals(3, no.silver[0])
    }

    @Test fun `Luck of the Devil - the dice are lost when the bearer goes Out of Action (Rulebook p74)`() {
        val g = game(t(0, "praetor+piece-of-silver", 5), t(0, "yoke-fiend", 7), t(1, "yeoman", 20))
        g.models[1].status = Status.OUT; g.onOut(g.models[1]); assertEquals(3, g.silver[0], "another model")
        g.models[0].status = Status.OUT; g.onOut(g.models[0]); assertEquals(0, g.silver[0])
    }

    @Test fun `Luck of the Devil - the odds with a die that counts as a 6, and what the AI uses it for (Rulebook p74)`() {
        assertEquals(1.0, tc.engine.dice.SuccessRoll.passWithSix(0).toDouble(), "6 and at least 1 is a Success")
        assertEquals(21.0 / 36, tc.engine.dice.SuccessRoll.passWithSix(-1).toDouble(), 1e-9)
        val chooser = Silver(false)
        val g = game(t(0, "praetor+piece-of-silver", 5), t(1, "yeoman", 6), chooser = chooser)
        val w = g.meleeWeapons(g.models[0]).first()
        val plain = TestShared.cache.get(g.attackContext(g.models[0], w, g.models[1])).first.spec
        val gain = TestShared.cache.odds(plain.copy(hitSix = true)).pDownOrWorse.toDouble() - TestShared.cache.odds(plain).pDownOrWorse.toDouble()
        assertTrue(gain > 0)
        g.resolveAttack(g.models[0], w, g.models[1], ScriptedRng(ones()))
        assertEquals(gain, chooser.gains.max(), 1e-9)
        val row = g.tableChoices(g.models[0], w, g.models[1], g.attackContext(g.models[0], w, g.models[1]), TestShared.cache.get(g.attackContext(g.models[0], w, g.models[1])).first).single { "Luck of the Devil" in it.label }
        assertEquals(TestShared.cache.odds(plain.copy(hitSix = true)).pHit.toDouble(), row.pHit, 1e-9)
        assertTrue(g.autoSilver(0.2)); assertFalse(g.autoSilver(0.1)); assertFalse(g.autoSilver(0.0))
        g.turn = g.maxTurns; assertTrue(g.autoSilver(0.1)); assertFalse(g.autoSilver(0.0))
    }
}
