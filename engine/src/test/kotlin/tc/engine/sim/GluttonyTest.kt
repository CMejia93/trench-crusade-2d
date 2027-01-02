package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Hungering Throne of Gluttony (Court compendium pp.32-35): Conspicuous Consumption, Overindulgence, Gluttonous, Leeching Presence, the Indolent Elites' D3" Charge Bonus,
 * Jawed Bascinet, Ostentatious Ornamentation, Tawdry Finery and the Lanx Ciborum Exquisitorum.
 */
class GluttonyTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun def(id: String, abilities: List<String> = emptyList(), gear: List<String> = emptyList()): ModelDef =
        data.model(id).let { it.copy(abilities = it.abilities + abilities, gear = it.gear + gear) }
    private val gl = listOf("conspicuous-consumption", "overindulgence", "starving-masses")

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, terrain: Map<Pos, Terrain> = emptyMap(), start: Boolean = true, log: MutableList<String>? = ArrayList()): GameState {
        val cells = MutableList(240) { Terrain.OPEN }
        for ((c, t) in terrain) cells[c.y * 30 + c.x] = t
        val b = Board(30, 8, cells)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }
    private fun GameState.said(s: String) = log!!.any { s in it }
    private fun column(x: Int, from: Int = 0, to: Int = 7, t: Terrain = Terrain.COVER) = (from..to).associate { p(x, it) to t }

    // ---- Conspicuous Consumption ---------------------------------------------------------------------------------------------------------
    @Test fun `Conspicuous Consumption - 2 Sin Markers go to the model with the highest total cost at the start of the first Turn`() {
        val g = game(Triple(0, def("wretched", gl), p(3, 3)), Triple(0, def("hell-knight", gl), p(3, 5)), Triple(1, data.model("wretched"), p(25, 3)))
        assertEquals(2, g.models[1].sin, "the Hell Knight is worth most"); assertEquals(0, g.models[0].sin)
        g.startTurn(SeededRng(2))
        assertEquals(2, g.models[1].sin, "only once, at the start of the first Turn")
    }

    @Test fun `Conspicuous Consumption - Tawdry Finery counts as the highest cost`() {
        val g = game(Triple(0, def("hell-knight", gl), p(3, 3)), Triple(0, def("yoke-fiend", gl, gear = listOf("tawdry-finery")), p(3, 5)), Triple(1, data.model("wretched"), p(25, 3)))
        assertEquals(2, g.models[1].sin); assertEquals(0, g.models[0].sin)
    }

    @Test fun `Conspicuous Consumption - a warband without the rule places nothing`() {
        val g = game(Triple(0, data.model("hell-knight"), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)))
        assertEquals(0, g.models[0].sin)
    }

    // ---- Overindulgence ------------------------------------------------------------------------------------------------------------------
    /** Answers every question about Blood Markers with [n], or [injury] on an Injury Roll. */
    private class Wants(val n: Int, val injury: InjurySpend = InjurySpend(n)) : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = n
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = injury
        override fun spendOnTest(g: GameState, m: ModelState, dice: Int, what: String): Int = n
    }

    @Test fun `Overindulgence - against an enemy attacker's to-hit roll, none or all of its Blood Markers (Court p33)`() {
        fun left(wants: Int, abilities: List<String> = gl): Int {
            val g = game(Triple(0, data.model("hell-knight"), p(5, 3)), Triple(1, def("hell-knight", abilities), p(6, 3)))
            g.choosers[1] = Wants(wants)
            g.models[0].blood = 3
            g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), ScriptedRng(List(60) { 1 }))
            return g.models[0].blood
        }
        assertEquals(3, left(0), "it may spend none"); assertEquals(0, left(1), "one is all of them"); assertEquals(0, left(3))
        assertEquals(2, left(1, emptyList()), "another warband spends what it likes")
    }

    @Test fun `Overindulgence - against a Success Roll that is no attack, none or all (Court p33)`() {
        fun left(wants: Int): Int {
            val g = game(Triple(0, data.model("yeoman"), p(5, 3)), Triple(1, def("hell-knight", gl), p(25, 3)))
            g.choosers[1] = Wants(wants)
            g.models[0].blood = 3
            g.testDice(g.models[0], 0, false, "DASH")
            return g.models[0].blood
        }
        assertEquals(3, left(0)); assertEquals(0, left(1))
    }

    /** The Hell Knight hits a model with [blood] Blood Markers and wants to spend [want]; the line of the log that says what was spent, and the log of the attack. */
    private fun injury(blood: Int, want: InjurySpend, down: Boolean = false, target: List<String> = emptyList(), chooser: BloodChooser = Wants(0, want)): String? {
        val g = game(Triple(0, def("hell-knight", gl), p(5, 3)), Triple(1, def("hell-knight", target), p(6, 3)))
        g.choosers[0] = chooser
        g.models[1].blood = blood; if (down) g.models[1].status = Status.DOWN
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), ScriptedRng(listOf(4, 4) + List(60) { 2 }))
        return g.log!!.firstOrNull { "spends target's Blood Markers" in it }
    }

    @Test fun `Overindulgence - on the Injury Roll, none or all as INJURY DICE (Court p33)`() {
        assertEquals(null, injury(2, InjurySpend.NONE), "it may spend none")
        for (k in 1..2) assertTrue("+2 injury dice" in injury(2, InjurySpend(k))!!)
    }

    @Test fun `Overindulgence - a Bloodbath Roll, with the rest as INJURY DICE (Court p33, Rulebook p22)`() {
        injury(6, InjurySpend(0, true))!!.let { assertTrue("Bloodbath" in it && "injury dice" !in it, it) }
        injury(7, InjurySpend(0, true))!!.let { assertTrue("Bloodbath" in it && "+1 injury dice" in it, it) }
        injury(5, InjurySpend(0, true), down = true)!!.let { assertTrue("Bloodbath" in it && "+2 injury dice" in it, "3 if it is Down: $it") }
        assertEquals(null, injury(5, InjurySpend(0, true)), "not enough for one")
        injury(7, InjurySpend(7, false))!!.let { assertTrue("Bloodbath" !in it && "+7 injury dice" in it, "a Bloodbath Roll is a choice: $it") }
        // markers that pay for a Bloodbath Roll only (Rulebook p.49)
        injury(7, InjurySpend(0, true), target = listOf("mendelist-chemicals"))!!.let { assertTrue("Bloodbath" in it && "injury dice" !in it, it) }
        assertEquals(null, injury(5, InjurySpend(5), target = listOf("mendelist-chemicals")))
    }

    @Test fun `Overindulgence - the AI answers none or all (Court p33)`() {
        val ai = HeuristicAi(Personality.BALANCED)
        for (blood in 1..8) {
            val g = game(Triple(0, def("hell-knight", gl), p(5, 3)), Triple(1, data.model("yeoman"), p(6, 3)))
            val (a, t) = g.models; t.blood = blood
            val w = g.meleeWeapons(a).first()
            val ways = g.injurySpends(a, t, w)
            assertEquals(listOfNotNull(InjurySpend.NONE, InjurySpend(blood), if (blood >= 6) InjurySpend(blood - 6, true) else null), ways)
            assertTrue(ai.spendOnInjury(g, a, w, t, cache.get(g.attackContext(a, w, t)).first, false) in ways)
            val tw = g.meleeWeapons(t).first()
            assertTrue(ai.spendOnAttackRoll(g, t, tw, a, cache.get(g.attackContext(t, tw, a)).first) in listOf(0, minOf(6, blood)))
            assertTrue(ai.spendOnTest(g, t, 2, "DASH") in listOf(0, minOf(6, blood)))
        }
    }

    @Test fun `Overindulgence - the attacker's preview says none or all (Court p33)`() {
        val g = game(Triple(0, data.model("yeoman"), p(5, 3)), Triple(1, def("hell-knight", gl), p(6, 3)))
        val (a, t) = g.models; a.blood = 3
        val w = g.meleeWeapons(a).first(); val (r, odds) = cache.get(g.attackContext(a, w, t))
        val text = tc.engine.rules.Explain.attack("t", emptyList(), r, odds).withBlood(g, a, w, t, r).sections.last().lines.joinToString("\n") { it.label }
        assertTrue("none or all 3" in text, text); assertTrue("2 spent" !in text, text)
    }

    // ---- Gluttonous ----------------------------------------------------------------------------------------------------------------------
    @Test fun `Gluttonous - no Retreat while an enemy within 1 inch has Blood Markers`() {
        fun retreats(blood: Int, ability: Boolean): Boolean {
            val g = game(Triple(0, def("yoke-fiend", if (ability) listOf("gluttonous") else emptyList()), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
            g.models[1].blood = blood
            return g.legalActions().any { it is Action.Retreat }
        }
        assertFalse(retreats(1, true), "the enemy next to it has a Blood Marker")
        assertTrue(retreats(0, true), "no Blood Markers next to the enemy")
        assertTrue(retreats(1, false), "an ordinary Yoke Fiend may retreat")
    }

    @Test fun `Gluttonous - +1 INJURY DICE on Melee Attacks against a Down target or one on a smaller base`() {
        val g = game(Triple(0, def("yoke-fiend", listOf("gluttonous")), p(5, 3)), Triple(1, data.model("wretched"), p(6, 3)), Triple(1, data.model("hell-knight"), p(5, 4)), start = false)
        val f = g.models[0]; val w = g.meleeWeapons(f).first()
        fun inj(t: ModelState) = g.attackContext(f, w, t).injParts.filter { it.first.contains("Gluttonous") }.sumOf { it.second }
        assertTrue(f.def.baseMm > g.models[1].def.baseMm)
        assertEquals(1, inj(g.models[1]), "smaller base")
        if (g.models[2].def.baseMm >= f.def.baseMm) assertEquals(0, inj(g.models[2]), "an equal or larger base gets nothing extra")
        g.models[2].status = Status.DOWN
        assertEquals(1, inj(g.models[2]), "a Down target")
    }

    // ---- Leeching Presence -----------------------------------------------------------------------------------------------------------------
    private fun leeched(piece: Map<Pos, Terrain>, enemyAt: Pos): Int {
        val g = game(Triple(0, def("desecrated-saint", listOf("leeching-presence")), p(9, 3)), Triple(1, data.model("hell-knight"), enemyAt), terrain = piece, start = false)
        return g.leechPenalty(g.models[1])
    }

    @Test fun `Leeching Presence - an enemy touching the same terrain piece as the Saint gets -1 DICE on Success Rolls`() {
        val piece = mapOf(p(10, 3) to Terrain.COVER, p(11, 3) to Terrain.COVER)
        assertEquals(-1, leeched(piece, p(12, 3)), "both touch the piece")
        assertEquals(0, leeched(piece, p(20, 3)), "an enemy elsewhere is unaffected")
    }

    @Test fun `Leeching Presence - applies to attack rolls too, and only for a piece up to 8 by 8`() {
        val piece = mapOf(p(10, 3) to Terrain.COVER, p(11, 3) to Terrain.COVER)
        val g = game(Triple(0, def("desecrated-saint", listOf("leeching-presence")), p(9, 3)), Triple(1, data.model("hell-knight"), p(12, 3)), Triple(0, data.model("wretched"), p(13, 3)), terrain = piece, start = false)
        val e = g.models[1]; val w = g.meleeWeapons(e).first()
        assertTrue(g.attackContext(e, w, g.models[2]).hitParts.any { it.first.contains("Leeching Presence") && it.second == -1 })
        val big = (3..11).associate { p(it, 3) to Terrain.COVER }   // 9 cells long: not a piece of 8 by 8 or less
        assertEquals(0, leeched(big, p(12, 3)))
    }

    // ---- Indolent Elites -----------------------------------------------------------------------------------------------------------------
    @Test fun `Indolent Elites - an ELITE model of a Hungering Throne rolls D3 for the Charge Bonus instead of D6`() {
        fun chance(abilities: List<String>): Double {
            val g = game(Triple(0, def("hell-knight", abilities), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)), start = false)
            // Hell Knights move 6": a charge costing 9 needs a bonus of 3 or more: 4 faces of the D6, 2 of the D3.
            return g.chargeChance(g.models[0], GameState.Plan(listOf(p(12, 3)), listOf(900)))   // costs in hundredths of an inch
        }
        assertEquals(4.0 / 6, chance(emptyList()), 1e-9)
        assertEquals(2.0 / 6, chance(listOf("starving-masses")), 1e-9)
    }

    @Test fun `Indolent Elites - models without ELITE keep the D6`() {
        val g = game(Triple(0, def("wretched", listOf("starving-masses")), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)), start = false)
        assertFalse(g.indolent(g.models[0]))
    }

    // ---- BLOCK of the Indolent Elites (Court p.33, Rulebook p.24) ---------------------------------------------------------------------------
    @Test fun `Indolent Elites - an ELITE has BLOCK against an attacker that charged, once only`() {
        fun block(target: ModelDef, charged: Boolean): Int {
            val g = game(Triple(0, data.model("yoke-fiend"), p(5, 3)), Triple(1, target, p(6, 3)), start = false)
            val a = g.models[0]; a.chargedThisTurn = charged
            return g.attackContext(a, g.meleeWeapons(a).first(), g.models[1]).hitParts.filter { "BLOCK" in it.first }.sumOf { it.second }
        }
        assertEquals(-1, block(def("hell-knight", gl), true))
        assertEquals(0, block(def("hell-knight", gl), false))
        assertEquals(0, block(def("yoke-fiend", gl), true), "no ELITE")
        assertEquals(0, block(def("hell-knight"), true), "another warband")
        assertEquals(block(data.model("hell-knight+polearm"), true), block(def("hell-knight+polearm", gl), true), "a BLOCK weapon is not doubled")
    }

    // ---- Eater of the Flesh (Court p.33) -------------------------------------------------------------------------------------------------
    @Test fun `Eater of the Flesh - taking the target Out of Action removes up to 3 Blood Markers from the attacker`() {
        fun blood(target: ModelDef): Int {
            for (seed in 1..400L) {
                val g = game(Triple(0, def("hell-knight", listOf("eater-of-the-flesh")), p(5, 3)), Triple(1, target, p(6, 3)))
                g.models[0].blood = 4
                g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
                if (g.models[1].status == Status.OUT) return g.models[0].blood
            }
            error("no seed takes it Out of Action")
        }
        assertEquals(1, blood(data.model("yeoman")))
        assertEquals(4, blood(data.model("hell-knight")), "DEMONIC: nothing")
    }

    // ---- Omnia Devoranda and Torture (Court pp.9, 33) --------------------------------------------------------------------------------------
    @Test fun `Omnia Devoranda - a Torture is a Melee Attack that takes the model Down`() {
        fun sin(down: Boolean, face: Int, omnia: Boolean = true): Int {
            val g = game(Triple(0, def("yoke-fiend+torture-instrument", if (omnia) gl + "omnia-devoranda" else emptyList()), p(5, 3)),
                Triple(0, data.model("wretched"), p(6, 3)), Triple(1, data.model("wretched"), p(25, 3)))
            if (down) g.models[1].status = Status.DOWN
            g.models[0].sin = 0
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "torture" }, ScriptedRng(List(60) { face }))
            return g.models[0].sin
        }
        assertEquals(2, sin(down = false, face = 6))
        assertEquals(2, sin(down = true, face = 6))
        assertEquals(0, sin(down = false, face = 1))
        assertEquals(1, sin(down = false, face = 6, omnia = false))
    }

    @Test fun `Omnia Devoranda - the Torture preview counts the Sin Markers that playing it gives`() {
        fun check(down: Boolean, devoured: Boolean, omnia: Boolean, onSuccess: Int, onMiss: Int) {
            for ((face, expected) in listOf(6 to onSuccess, 1 to onMiss)) {
                val g = game(Triple(0, def("yoke-fiend+torture-instrument", if (omnia) gl + "omnia-devoranda" else emptyList()), p(5, 3)),
                    Triple(0, data.model("wretched"), p(6, 3)), Triple(1, data.model("wretched"), p(25, 3)))
                if (down) g.models[1].status = Status.DOWN
                g.models[0].sin = 0; g.act.devoured = devoured
                val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "torture" }
                val preview = g.actionRoll(g.models[0], cast)!!
                val text = if (face == 6) preview.onPass else preview.onFail
                assertEquals(expected, Regex("""gains (\d+) Sin""").find(text)?.groupValues?.get(1)?.toInt() ?: 0, text)
                g.apply(cast, ScriptedRng(List(60) { face }))
                assertEquals(expected, g.models[0].sin)
            }
        }
        check(down = false, devoured = false, omnia = true, onSuccess = 2, onMiss = 0)
        check(down = true, devoured = false, omnia = true, onSuccess = 2, onMiss = 1)
        check(down = true, devoured = true, omnia = true, onSuccess = 1, onMiss = 0)
        check(down = false, devoured = false, omnia = false, onSuccess = 1, onMiss = 0)
        check(down = true, devoured = false, omnia = false, onSuccess = 1, onMiss = 0)
    }

    // ---- Starving Masses and Mercenaries (Mercenaries p.5) --------------------------------------------------------------------------------
    @Test fun `Starving Masses - a Mercenary gets neither the Dash die nor the Indolent Elites`() {
        val g = game(Triple(0, def("goetic-warlock", gl), p(3, 3)), Triple(0, def("wretched", gl), p(3, 5)), Triple(0, def("sin-eater+sin-eater-glutton", gl), p(5, 3)), Triple(1, data.model("wretched"), p(25, 3)), start = false)
        fun dash(i: Int) = g.dashDiceParts(g.models[i]).filter { "Starving" in it.first }.sumOf { it.second }
        assertTrue("MERCENARY" in g.models[0].def.keywords)
        assertEquals(0, dash(0)); assertFalse(g.indolent(g.models[0]))
        assertEquals(1, dash(1))
        assertTrue(g.indolent(g.models[2]), "the Sin Eater has lost MERCENARY (Court p.33)")
        val hired = game(Triple(0, def("goetic-warlock", gl).let { it.copy(keywords = it.keywords + "ELITE") }, p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)), start = false)
        assertFalse(hired.indolent(hired.models[0]), "an ELITE Mercenary gets no BLOCK or D3")
    }

    // ---- Jawed Bascinet --------------------------------------------------------------------------------------------------------------------
    @Test fun `Jawed Bascinet - REGENERATE 3 while within 1 inch of an enemy`() {
        fun blood(enemyNear: Boolean): Int {
            val g = game(Triple(0, data.model("wretched"), p(3, 3)), Triple(0, def("hell-knight", gear = listOf("jawed-bascinet")), p(10, 3)), Triple(1, data.model("wretched"), if (enemyNear) p(11, 3) else p(25, 3)), start = false)
            g.startTurn(SeededRng(1)); g.models[1].blood = 5
            g.beginActivation(g.models[1])
            return g.models[1].blood
        }
        assertEquals(2, blood(true), "3 Blood Markers removed beside an enemy")
        assertEquals(5, blood(false), "nothing when no enemy is within 1\"")
    }

    // ---- Ostentatious Ornamentation --------------------------------------------------------------------------------------------------------
    private fun reaches(bearerAt: Pos, withKit: Boolean): Boolean {
        val g = game(Triple(0, def("praetor", gear = if (withKit) listOf("ostentatious-ornamentation") else emptyList()), bearerAt), Triple(1, data.model("wretched"), p(8, 3)),
            terrain = column(10), start = false)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[1])
        // the piece is a column of cover 8" long; 4" of movement crosses it only when its cell costs 1
        return p(12, 3) in g.moveCells(g.models[1], 4)
    }

    @Test fun `Ostentatious Ornamentation - enemies treat the terrain piece the bearer touches as Difficult`() {
        assertTrue(reaches(p(9, 0), false), "an ordinary piece costs 1 to cross")
        assertFalse(reaches(p(9, 0), true), "Difficult terrain doubles the cell, so 4\" no longer reaches")
    }

    @Test fun `Ostentatious Ornamentation - a piece the bearer does not touch is unchanged`() {
        val g = game(Triple(0, def("praetor", gear = listOf("ostentatious-ornamentation")), p(20, 3)), Triple(1, data.model("wretched"), p(8, 3)), terrain = column(10), start = false)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[1])
        assertTrue(p(12, 3) in g.moveCells(g.models[1], 4))
    }

    @Test fun `Ostentatious Ornamentation - friends cross it as Open terrain`() {
        val g = game(Triple(0, def("praetor", gear = listOf("ostentatious-ornamentation")), p(9, 0)), Triple(0, data.model("wretched"), p(8, 3)), terrain = column(10), start = false)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[1])
        assertTrue(p(12, 3) in g.moveCells(g.models[1], 4))
    }

    // ---- Tawdry Finery ---------------------------------------------------------------------------------------------------------------------
    @Test fun `Tawdry Finery - Ranged Attacks against friends within 3 inches of the wearer take -1 DICE`() {
        val g = game(Triple(0, def("hell-knight", gear = listOf("tawdry-finery")), p(5, 3)), Triple(0, data.model("wretched"), p(7, 3)), Triple(0, data.model("wretched"), p(15, 3)),
            Triple(1, data.model("wretched-arquebus"), p(20, 3)), start = false)
        val shooter = g.models[3]; val gun = g.data.weaponsOf(shooter.def).first { it.kind == tc.engine.data.WeaponKind.RANGED }
        fun part(t: ModelState) = g.attackContext(shooter, gun, t).hitParts.filter { it.first.contains("Tawdry Finery") }.sumOf { it.second }
        assertEquals(-1, part(g.models[1]), "within 3\" of the wearer")
        assertEquals(0, part(g.models[2]), "farther away")
        assertEquals(0, part(g.models[0]), "the wearer itself is not counted")
    }

    @Test fun `Tawdry Finery - Melee Attacks are not affected`() {
        val g = game(Triple(0, def("hell-knight", gear = listOf("tawdry-finery")), p(5, 3)), Triple(0, data.model("wretched"), p(7, 3)), Triple(1, data.model("hell-knight"), p(8, 3)), start = false)
        val e = g.models[2]
        assertEquals(0, g.attackContext(e, g.meleeWeapons(e).first(), g.models[1]).hitParts.filter { it.first.contains("Tawdry") }.sumOf { it.second })
    }

    // ---- Lanx Ciborum Exquisitorum ---------------------------------------------------------------------------------------------------------
    private val lanx = listOf("lanx-ciborum-exquisitorum")

    @Test fun `Lanx - Success Rolls of enemies without BLACK GRAIL or DEMONIC within 8 inches are Risky`() {
        val g = game(Triple(0, def("hell-knight", gear = lanx), p(5, 3)), Triple(1, data.model("wretched"), p(10, 3)), Triple(1, data.model("wretched"), p(20, 3)),
            Triple(1, def("hell-knight"), p(9, 3)), start = false)
        assertTrue(g.lanxRisky(g.models[1]), "within 8\"")
        assertFalse(g.lanxRisky(g.models[2]), "beyond 8\"")
        assertFalse(g.lanxRisky(g.models[3]), "DEMONIC models are immune")
    }

    @Test fun `Lanx - a failed attack roll by such an enemy ends its activation`() {
        var seen = false
        for (seed in 1..80L) {
            val g = game(Triple(1, data.model("wretched"), p(5, 3)), Triple(0, def("hell-knight", gear = lanx), p(8, 3)), Triple(0, data.model("wretched"), p(6, 3)), start = false)
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            g.apply(Action.Fight(2, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
            if (g.said("miss")) { assertTrue(g.said("Irresistible Delights: the failed Success Roll was Risky")); assertTrue(g.act.ended); seen = true; break }
        }
        assertTrue(seen, "some seed misses")
    }

    @Test fun `Lanx - when the bearer activates models within 8 inches are drawn 3 inches toward it, DEMONIC models excepted`() {
        val g = game(Triple(0, def("hell-knight", gear = lanx), p(5, 3)), Triple(1, data.model("wretched"), p(11, 3)), Triple(1, def("hell-knight"), p(5, 6)), Triple(1, data.model("wretched"), p(20, 3)), start = false)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0], SeededRng(2))
        assertEquals(p(8, 3), g.models[1].pos, "3\" straight toward the bearer")
        assertEquals(p(5, 6), g.models[2].pos, "a DEMONIC model stays")
        assertEquals(p(20, 3), g.models[3].pos, "out of reach")
    }

    @Test fun `Lanx - a model drawn up to the bearer stops at contact`() {
        val g = game(Triple(0, def("hell-knight", gear = lanx), p(5, 3)), Triple(1, data.model("wretched"), p(8, 3)), start = false)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0], SeededRng(2))
        assertTrue(g.near(g.models[0], g.models[1]))
    }
}
