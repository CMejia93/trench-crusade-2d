package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import tc.engine.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sin Markers are a shared resource: a Goetic Spell is paid from any friendly DEMONIC models, and the player picks which. Black Heart (cost 1) can be cast before a Success Roll. */
class SinPaymentTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** Side 0: a Praetor with Black Heart and Raining Blood, two Yoke Fiends and a Hell Knight; side 1: three Janissaries within reach. */
    private fun game(log: MutableList<String> = ArrayList()): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN })
        val ms = listOf(
            Triple(0, "praetor+black-heart+raining-blood", p(2, 3)), Triple(0, "yoke-fiend", p(2, 5)), Triple(0, "yoke-fiend", p(4, 5)), Triple(0, "hell-knight", p(4, 1)),
            Triple(1, "janissary", p(12, 3)), Triple(1, "janissary", p(12, 4)), Triple(1, "janissary", p(13, 3)),
        )
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, pos) -> ModelState(i, s, i, data.model(id), pos) }, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }      // the Praetor's Beacon of Corruption already gave it one
        return g
    }

    private class Payer(val take: Map<Int, Int>?, val heart: Boolean = true) : BloodChooser {
        var asked: Triple<Int, Int, List<Int>>? = null
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
        override fun castBlackHeart(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String) = heart
        override fun paySin(g: GameState, caster: ModelState, what: String, cost: Int, holders: List<ModelState>): Map<Int, Int>? {
            asked = Triple(caster.id, cost, holders.map { it.id }); return take
        }
    }

    @Test fun aSpellIsPaidFromTheModelsThePlayerNames() {
        val g = game(); val praetor = g.models[0]
        g.models[1].sin = 2; g.models[2].sin = 3
        val payer = Payer(mapOf(1 to 1, 2 to 1)); g.choosers[0] = payer
        val cast = g.castOptions(praetor).first { it.spell == "raining-blood" && it.cost == 2 }
        g.apply(cast, SeededRng(5))
        assertEquals(1, g.models[1].sin); assertEquals(2, g.models[2].sin)
        assertEquals(listOf(1, 2), payer.asked!!.third)
        assertEquals(2, payer.asked!!.second)
    }

    @Test fun aSpellCanBePaidFromSeveralModelsAndTheMarkersCanComeFromTheCasterItself() {
        val g = game(); val praetor = g.models[0]
        praetor.sin = 1; g.models[3].sin = 1; g.models[1].sin = 1
        g.choosers[0] = Payer(mapOf(0 to 1, 3 to 1)).declineSuffering()   // the Blood Markers land on the enemy; nothing flows back as Sin Markers
        g.apply(g.castOptions(praetor).first { it.spell == "raining-blood" && it.cost == 2 }, SeededRng(5))
        assertEquals(0, praetor.sin); assertEquals(0, g.models[3].sin); assertEquals(1, g.models[1].sin)
    }

    @Test fun anInvalidPaymentFallsBackToTheModelsHoldingMost() {
        val g = game(); val praetor = g.models[0]
        g.models[1].sin = 1; g.models[2].sin = 4
        g.choosers[0] = Payer(mapOf(1 to 5))      // more than the model holds, and not the cost
        g.apply(g.castOptions(praetor).first { it.spell == "raining-blood" && it.cost == 2 }, SeededRng(5))
        assertEquals(1, g.models[1].sin); assertEquals(2, g.models[2].sin)
    }

    @Test fun noChoiceIsAskedWhenTheMarkersAreForced() {
        val g = game(); val praetor = g.models[0]
        g.models[1].sin = 1; g.models[2].sin = 1
        val payer = Payer(mapOf(1 to 1)); g.choosers[0] = payer
        g.apply(g.castOptions(praetor).first { it.spell == "raining-blood" && it.cost == 2 }, SeededRng(5))
        assertEquals(null, payer.asked, "all the markers must go")
        assertEquals(0, g.models[1].sin + g.models[2].sin)
    }

    @Test fun blackHeartCostsOneSinMarkerFromAnyFriendlyDemonicModelAndAddsADie() {
        val log = ArrayList<String>()
        val g = game(log); val praetor = g.models[0]
        g.models[2].sin = 2; g.models[1].sin = 1                 // the Praetor itself holds none
        val payer = Payer(mapOf(2 to 1)); g.choosers[0] = payer
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        assertTrue(log.any { "casts Black Heart: +1 DICE" in it }, "cast before the dash's Risky roll: $log")
        assertEquals(1, g.models[2].sin); assertEquals(1, g.models[1].sin)
        assertTrue("black-heart" in praetor.spellsCast)
        assertTrue(log.any { "1 Sin Marker from" in it })
    }

    @Test fun blackHeartIsNotOfferedWithoutASinMarker() {
        val log = ArrayList<String>()
        val g = game(log)
        var asked = false
        g.choosers[0] = object : BloodChooser {
            override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack) = 0
            override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: tc.engine.data.WeaponDef, target: ModelState, resolved: tc.engine.rules.ResolvedAttack, critical: Boolean) = InjurySpend.NONE
            override fun castBlackHeart(g: GameState, m: ModelState, dice: Int, risky: Boolean, what: String): Boolean { asked = true; return true }
        }
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        assertEquals(false, asked)
        assertTrue(log.none { "Black Heart" in it })
    }

    @Test fun everyRollResultCarriesItsCalculationIncludingWhatChangedTheDice() {
        val g = game(); val events = ArrayList<RollEvent>()
        g.rollListener = { events += it }
        g.models[2].sin = 2
        g.choosers[0] = Payer(mapOf(2 to 1))
        g.apply(Action.Dash(p(5, 3)), SeededRng(3))
        val dash = events.first { "RISKY DASH" in it.title }
        val ex = dash.explain!!
        assertTrue(ex.sections.any { sec -> sec.lines.any { "Black Heart" in it.label && it.amount == 1 } }, "the Black Heart die is listed: ${ex.sections}")
        // APP-163: the calculation comes first, the dice as rolled right under it
        val at = ex.sections.indexOfFirst { it.rolled.isNotEmpty() }
        assertTrue(at > 0 && ex.sections[at].lines.first().label.startsWith("Rolled"), "the dice as rolled follow their calculation: ${ex.sections.map { it.title }}")
        assertTrue(ex.sections[at - 1].kind == tc.engine.rules.SectionKind.ROLL, "the calculation sits right above them: ${ex.sections.map { it.title }}")
        // an attack: the hit/injury calculation of the odds card is attached
        val g2 = game(); val ev2 = ArrayList<RollEvent>(); g2.rollListener = { ev2 += it }
        val shooter = g2.models[0]
        val foe = g2.models[4]; foe.pos = p(4, 3)
        g2.apply(Action.Fight(foe.id, g2.meleeWeapons(shooter).first().id), SeededRng(9))
        val hit = ev2.first { "->" in it.title }
        assertTrue(hit.explain != null && hit.explain!!.sections.size >= 2 && hit.explain!!.sections.any { "to hit" in it.title.lowercase() || "hit" in it.title.lowercase() })
        assertTrue(ev2.all { it.explain != null }, "every roll has an explanation")
    }

    /** A Court warband without Non Pavebo: a Hunter that has moved, two plain Hell Knights and a foe, with a piece of cover to land by. */
    private fun hunt(): GameState {
        val cover = p(15, 5)
        val b = Board(30, 8, List(240) { i -> if (Pos(i % 30, i / 30) == cover) Terrain.COVER else Terrain.OPEN })
        val ms = listOf(Triple(0, "hunter-left-hand-path", p(2, 3)), Triple(0, "hell-knight", p(2, 5)), Triple(0, "hell-knight", p(4, 5)), Triple(1, "janissary", p(26, 3)))
        val g = GameState(data, b, ms.mapIndexed { i, (s, id, pos) -> ModelState(i, s, i, data.model(id), pos) }, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }
        g.act.movedOrCharged = true
        return g
    }

    @Test fun `Left-Hand Path is paid with the markers of one friend or of two (Court p 6)`() {
        // Court p.6: Sin Markers are removed "from any friendly models that have the DEMONIC Keyword"
        for (held in listOf(listOf(2, 0), listOf(1, 1))) {
            val g = hunt()
            g.models[1].sin = held[0]; g.models[2].sin = held[1]
            val cast = g.castOptions(g.models[0]).first { it.spell == "left-hand-path" }
            g.apply(cast, SeededRng(1))
            assertEquals(0, g.models[1].sin, "$held"); assertEquals(0, g.models[2].sin, "$held")
        }
    }

    // ---------- APP-215: why a spell cannot be cast ----------

    private fun reason(g: GameState, spell: String) = g.castBlocked(g.models[0]).single { it.spell == spell }.reason

    @Test fun `a spell with too few Sin Markers says what it needs and what can pay`() {
        val g = hunt()
        g.models[1].sin = 1
        assertEquals(Tr.n("prompt.cast_needs_sin", 2, "have" to 1), reason(g, "left-hand-path"))
    }

    @Test fun `Left-Hand Path says it follows a Move or Dash and not a Charge (Court p 13)`() {
        val g = hunt()
        g.models[1].sin = 2
        g.act.movedOrCharged = false
        assertEquals(Tr.t("prompt.cast_after_move"), reason(g, "left-hand-path"))
        g.act.movedOrCharged = true; g.act.charged = true
        assertEquals(Tr.t("prompt.cast_after_charge"), reason(g, "left-hand-path"))
    }

    @Test fun `every spell of a Court model is either offered or blocked`() {
        val court = data.models.values.filter { it.faction == "Court" }
        assertTrue(court.isNotEmpty())
        for (def in court) for (sin in listOf(0, 6)) {
            val b = Board(30, 8, List(240) { Terrain.OPEN })
            val g = GameState(data, b, listOf(ModelState(0, 0, 0, def, p(2, 3)), ModelState(1, 1, 1, data.model("janissary"), p(12, 3))), 5, cache, ArrayList())
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            g.models[0].sin = sin
            val m = g.models[0]
            val offered = g.castOptions(m).map { it.spell }.toSet() + if (g.infernoPointCosts(m).isNotEmpty()) setOf("burning-inferno") else emptySet()
            val blocked = g.castBlocked(m).map { it.spell }.toSet()
            val spells = m.def.abilities.filter { it in castCosts }.toSet()
            assertEquals(emptySet(), offered intersect blocked, "${def.id} with $sin")
            assertEquals(spells, (offered intersect spells) + blocked, "${def.id} with $sin")
        }
    }
}
