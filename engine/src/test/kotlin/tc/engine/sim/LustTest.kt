package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import tc.engine.rules.Resolver
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Flesh Divan of Lust (Court compendium, pp.24-27): Lustful, Vetiti Voluptas, Mutual Satisfaction, the Horn, Spoils, the Lance, the Scourge and the Astrágaloi. */
class LustTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun with(id: String, vararg extra: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + extra) }
    private val log = ArrayList<String>()

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>): GameState {
        log.clear()
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun lustFiend() = with("yoke-fiend", "lustful")
    private fun hitDice(g: GameState, a: Int, w: WeaponDef, t: Int) = 2 + abs(Resolver.resolve(data, g.attackContext(g.models[a], w, g.models[t])).spec.hitNet)

    private class Pick(val ignore: Boolean = false, val bet: Int = 1, val fills: Int = 0) : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
        override fun scourgeIgnoreArmour(g: GameState, target: ModelState, attacker: ModelState, armour: Int) = ignore
        override fun temptFate(g: GameState, target: ModelState, caster: ModelState) = bet
    }

    // ---- Lustful (p.25) -------------------------------------------------------------------------------------------------------------------
    @Test fun `an enemy beside a Lustful Fiend that outnumbers its foes takes -1 DICE`() {
        val g = game(Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, lustFiend(), p(2, 2)))
        assertEquals(-1, g.lustfulPenalty(g.models[0]))
        val w = g.fightWeapons(g.models[0]).first()
        assertTrue(g.attackContext(g.models[0], w, g.models[1]).hitParts.any { it.first.startsWith("Lustful") && it.second == -1 })
    }

    @Test fun `no penalty when the Fiend is outnumbered or the enemy is not beside it`() {
        val crowded = game(Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, lustFiend(), p(2, 2)), Triple(1, data.model("wretched"), p(2, 3)))
        assertEquals(0, crowded.lustfulPenalty(crowded.models[0]), "one Fiend against the enemy's other model beside it")
        val withFriend = game(Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, lustFiend(), p(2, 2)), Triple(1, data.model("wretched"), p(2, 3)), Triple(0, data.model("yoke-fiend"), p(4, 2)))
        assertEquals(-1, withFriend.lustfulPenalty(withFriend.models[0]), "a second Yoke Fiend beside the enemy tips the count")
        val far = game(Triple(1, data.model("lieutenant"), p(9, 2)), Triple(0, lustFiend(), p(2, 2)))
        assertEquals(0, far.lustfulPenalty(far.models[0]))
        val plain = game(Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, data.model("yoke-fiend"), p(2, 2)))
        assertEquals(0, plain.lustfulPenalty(plain.models[0]), "a Fiend without the ability does nothing")
    }

    // ---- Vetiti Voluptas (p.25) -----------------------------------------------------------------------------------------------------------
    private fun painOnFriend(vetiti: Boolean): Pair<GameState, ModelState> {
        val caster = with("sorcerer", "exquisite-pain", *(if (vetiti) arrayOf("vetiti-voluptas") else emptyArray()))
        val g = game(Triple(0, caster, p(2, 2)), Triple(0, data.model("wretched"), p(4, 2)), Triple(1, data.model("lieutenant"), p(12, 2)))
        g.models[0].sin = 3
        g.apply(Action.Cast("exquisite-pain", 1, 2), SeededRng(1))
        return g to g.models[1]
    }

    @Test fun `Vetiti Voluptas turns the second Blood Marker on a friend into a Sin Marker for the caster`() {
        val (g, friend) = painOnFriend(true)
        assertEquals(1, friend.blood, "only 1 Blood Marker is placed")
        assertEquals(2, g.models[0].sin, "the caster paid 2 of its 3 Sin Markers and gains one back")
        assertTrue(log.any { it.contains("Vetiti Voluptas") })
    }

    @Test fun `without Vetiti Voluptas both Blood Markers land on the friend`() {
        val (g, friend) = painOnFriend(false)
        assertEquals(2, friend.blood)
        assertEquals(1, g.models[0].sin, "3 Sin Markers less the 2 paid")
    }

    @Test fun `Exquisite Pain can pick a friend or a foe`() {
        val g = game(Triple(0, with("sorcerer", "exquisite-pain"), p(2, 2)), Triple(0, data.model("hell-knight"), p(4, 2)), Triple(1, data.model("lieutenant"), p(12, 2)))
        g.models[0].sin = 3
        val targets = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "exquisite-pain" }.map { it.targetId }.toSet()
        assertEquals(setOf(1, 2), targets)
    }

    // ---- Mutual Satisfaction (p.24) -------------------------------------------------------------------------------------------------------
    @Test fun `a Wretched with Mutual Satisfaction and a Torture Instrument can torture a friend`() {
        val ms = with("wretched+torture-instrument", "mutual-satisfaction")
        val g = game(Triple(0, ms, p(2, 2)), Triple(0, data.model("wretched"), p(3, 2)), Triple(1, data.model("lieutenant"), p(12, 2)))
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "torture" && it.targetId == 1 })
        val plain = game(Triple(0, data.model("wretched+torture-instrument"), p(2, 2)), Triple(0, data.model("wretched"), p(3, 2)), Triple(1, data.model("lieutenant"), p(12, 2)))
        assertFalse(plain.legalActions().any { it is Action.Cast && it.spell == "torture" }, "an ordinary Wretched is not DEMONIC")
        g.apply(Action.Cast("torture", 1, 0), ScriptedRng(List(40) { 6 }))
        assertEquals(Status.DOWN, g.models[1].status)
        assertEquals(1, g.models[0].sin, "torture earns a Sin Marker")
    }

    // ---- Spoils of Lust (p.27) ------------------------------------------------------------------------------------------------------------
    @Test fun `Distressing Presence places one Blood Marker on an enemy activating beside any carrier`() {
        val g = game(Triple(0, data.model("wretched+spoils-of-lust"), p(2, 2)), Triple(0, data.model("wretched+spoils-of-lust"), p(3, 3)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(1, data.model("lieutenant"), p(12, 2)))
        g.beginActivation(g.models[2])
        assertEquals(1, g.models[2].blood, "one marker however many carriers are beside it")
        g.beginActivation(g.models[3])
        assertEquals(0, g.models[3].blood, "no carrier within 1 inch")
    }

    // ---- Horn of Luxuria (p.27) -----------------------------------------------------------------------------------------------------------
    private fun hornGame(): GameState {
        val g = game(Triple(0, data.model("hell-knight+horn-of-luxuria"), p(2, 2)), Triple(1, data.model("lieutenant"), p(5, 2)), Triple(1, data.model("lieutenant"), p(20, 2)))
        g.models[1].status = Status.DOWN; g.models[2].status = Status.DOWN
        return g
    }

    @Test fun `Rapt in Pleasure keeps a Down enemy near the Horn on the ground when it fails the roll`() {
        val g = hornGame()
        g.beginActivation(g.models[1], ScriptedRng(List(20) { 1 }))
        assertEquals(Status.DOWN, g.models[1].status)
        assertTrue(g.act.ended)
        assertTrue(log.any { it.contains("Horn of Luxuria") })
    }

    @Test fun `Rapt in Pleasure lets it stand when the roll succeeds and ignores models out of range`() {
        val g = hornGame()
        g.beginActivation(g.models[1], ScriptedRng(List(20) { 6 }))
        assertEquals(Status.ACTIVE, g.models[1].status)
        val far = hornGame()
        far.beginActivation(far.models[2], ScriptedRng(List(20) { 1 }))
        assertEquals(Status.ACTIVE, far.models[2].status, "20 inches from the Horn")
    }

    @Test fun `Black Serenade spends a Sin Marker for a Dash`() {
        val g = game(Triple(0, with("sorcerer", "vetiti-voluptas"), p(2, 2)), Triple(0, data.model("hell-knight+horn-of-luxuria"), p(3, 3)), Triple(1, data.model("lieutenant"), p(25, 2)))
        g.models[1].sin = 2
        val before = g.spellBlood(0)
        g.apply(Action.Dash(p(6, 2)), ScriptedRng(List(40) { 6 }))
        assertEquals(before - 1, g.spellBlood(0))
        assertTrue(log.any { it.contains("Black Serenade") }, log.joinToString(" | "))
    }

    // ---- Lance of Asmoday (p.27) ----------------------------------------------------------------------------------------------------------
    @Test fun `the Lance has a Melee profile as well`() {
        val ws = data.weaponsOf(data.model("hell-knight+lance-of-asmoday")).map { it.id }
        assertTrue("lance-of-asmoday" in ws && "lance-of-asmoday-melee" in ws, ws.toString())
    }

    @Test fun `a Lance hit pulls the target toward the shooter and a Critical puts its neighbours Down`() {
        val g = game(Triple(0, data.model("hell-knight+lance-of-asmoday"), p(2, 2)), Triple(1, data.model("hell-knight"), p(12, 2)), Triple(1, data.model("wretched"), p(9, 4)), Triple(1, data.model("wretched"), p(25, 2)))
        val w = data.weapon("lance-of-asmoday")
        val n = hitDice(g, 0, w, 1)
        g.apply(Action.Shoot(1, "lance-of-asmoday"), ScriptedRng(List(n) { 6 } + listOf(3) + List(80) { 1 }))
        assertTrue(log.any { it.contains("Yours to Take") }, log.joinToString(" | "))
        assertEquals(9, g.models[1].pos.x, "pulled 3 inches toward the shooter")
        assertEquals(Status.DOWN, g.models[2].status, "New Sensations: within 2 inches of the target once it has been pulled")
        assertEquals(Status.ACTIVE, g.models[3].status, "a model 13 inches away is untouched")
    }

    // ---- Naamahrite Scourge (p.27) --------------------------------------------------------------------------------------------------------
    private fun scourge(ignore: Boolean): GameState {
        val g = game(Triple(0, data.model("hell-knight+naamahrite-scourge"), p(2, 2)), Triple(1, data.model("wretched"), p(3, 2)))
        g.choosers[1] = Pick(ignore = ignore); g.choosers[0] = NoChoice.declineSuffering()   // Mortal Suffering would turn the SHRAPNEL marker into a Sin Marker
        val w = data.weapon("naamahrite-scourge")
        val n = hitDice(g, 0, w, 1)
        g.apply(Action.Fight(1, "naamahrite-scourge"), ScriptedRng(List(n) { 6 } + List(80) { 1 }))
        return g
    }

    @Test fun `the target's player can add IGNORE ARMOUR so that a Minor Hit counts as No Effect`() {
        val g = scourge(true)
        assertTrue(log.any { it.contains("adds IGNORE ARMOUR") }, log.joinToString(" | "))
        assertTrue(log.any { it.contains("Minor Hit counts as No Effect") }, log.joinToString(" | "))
        assertEquals(0, g.models[0].sin, "no Sin Marker for the attacker")
    }

    @Test fun `refusing gives the attacker a Sin Marker`() {
        val g = scourge(false)
        assertEquals(1, g.models[0].sin)
        assertFalse(log.any { it.contains("adds IGNORE ARMOUR") })
    }

    // ---- Astrágaloi (p.27) ----------------------------------------------------------------------------------------------------------------
    private fun tempt(bet: Int, d1: Int, d2: Int): GameState {
        val g = game(Triple(0, data.model("hell-knight+astragaloi"), p(2, 2)), Triple(1, data.model("lieutenant"), p(5, 2)))
        g.choosers[1] = Pick(bet = bet)
        g.apply(Action.Cast("tempt-fate", 1, 0), ScriptedRng(listOf(d1, d2) + List(20) { 1 }))
        return g
    }

    @Test fun `a right bet on more or less than 7 still gives the roller a Sin Marker`() {
        val g = tempt(1, 4, 4)
        assertEquals(1, g.models[0].sin); assertEquals(Status.ACTIVE, g.models[1].status)
    }

    @Test fun `a wrong bet on more or less than 7 puts the target Down`() {
        val g = tempt(1, 2, 3)
        assertEquals(1, g.models[0].sin); assertEquals(Status.DOWN, g.models[1].status)
    }

    @Test fun `betting exactly 7 pays a Blessing Marker when right and costs 3 Sin Markers and a Down when wrong`() {
        val right = tempt(0, 3, 4)
        assertEquals(1, right.models[1].blessing); assertEquals(0, right.models[0].sin)
        val wrong = tempt(0, 6, 6)
        assertEquals(3, wrong.models[0].sin); assertEquals(Status.DOWN, wrong.models[1].status)
    }

    @Test fun `Tempt Fate can be used once a game and only within 6 inches`() {
        val g = tempt(1, 4, 4)
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "tempt-fate" })
        val far = game(Triple(0, data.model("hell-knight+astragaloi"), p(2, 2)), Triple(1, data.model("lieutenant"), p(12, 2)))
        assertFalse(far.legalActions().any { it is Action.Cast && it.spell == "tempt-fate" })
    }
}
