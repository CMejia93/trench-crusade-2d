package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.data.WeaponDef
import tc.engine.dice.SeededRng
import tc.engine.rules.ResolvedAttack
import tc.engine.roster.Loadout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Silk Bed of Sloth (Court compendium pp.39-42): Taedium Operandi, Morphean Mind, Slothful, the Witch Knight's kit, HEAVY Battlekit being CUMBERSOME,
 * Dispassionate Gaze, Entropy's Arrow, the Desidian Matchlock, the Flower of Lytos, Iscariot's Rope and the Shroud of Balak.
 */
class SlothTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun def(id: String, abilities: List<String> = emptyList(), gear: List<String> = emptyList()): ModelDef =
        data.model(id).let { it.copy(abilities = it.abilities + abilities, gear = it.gear + gear) }
    /** A model of a Sloth warband: Taedium Operandi replaces Mortal Suffering. */
    private fun sloth(id: String, abilities: List<String> = emptyList(), gear: List<String> = emptyList()) = def(id, abilities + listOf("taedium-operandi", "morphean-mind"), gear)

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
    private open class Quiet : BloodChooser {
        override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 0
        override fun spendOnInjury(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack, critical: Boolean): InjurySpend = InjurySpend.NONE
    }

    // ---- Slothful ------------------------------------------------------------------------------------------------------------------------
    @Test fun `Slothful - no more than 2 ACTIONS in an Activation`() {
        val g = game(Triple(0, def("yoke-fiend+pistol", listOf("slothful")), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)))
        assertTrue(g.legalActions().size > 1)
        g.apply(g.legalActions().first { it is Action.Shoot }, SeededRng(2))
        assertTrue(g.legalActions().any { it is Action.Move }, "one ACTION taken")
        g.apply(g.legalActions().first { it is Action.Move }, SeededRng(2))
        assertEquals(listOf<Action>(Action.End), g.legalActions(), "two ACTIONS taken")
    }

    @Test fun `Slothful - a Yoke Fiend without the ability is not capped`() {
        val g = game(Triple(0, def("yoke-fiend+pistol"), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)))
        g.apply(g.legalActions().first { it is Action.Shoot }, SeededRng(2))
        g.apply(g.legalActions().first { it is Action.Move }, SeededRng(2))
        assertTrue(g.legalActions().any { it is Action.Dash }, "a third ACTION is still possible")
    }

    @Test fun `Slothful - +1 DICE on Melee and Ranged Attacks against a target that has Activated this Turn`() {
        fun adj(ability: Boolean, activated: Boolean, ranged: Boolean): Int {
            val g = game(Triple(0, def("yoke-fiend+pistol", if (ability) listOf("slothful") else emptyList()), p(5, 3)), Triple(1, data.model("hell-knight"), p(9, 3)))
            g.models[1].activated = activated
            val a = g.models[0]
            val w = if (ranged) g.rangedWeapons(a).first() else g.meleeWeapons(a).first()
            return g.attackContext(a, w, g.models[1]).hitAdjust
        }
        for (ranged in listOf(false, true)) {
            assertEquals(adj(false, true, ranged) + 1, adj(true, true, ranged), "ranged=$ranged: +1 when the target has Activated")
            assertEquals(adj(false, false, ranged), adj(true, false, ranged), "ranged=$ranged: nothing otherwise")
        }
    }

    @Test fun `Slothful - granted to Yoke Fiends of a Sloth warband and the variant has nothing left to warn about`() {
        val v = tc.engine.roster.Variants.byId("sloth")!!
        assertTrue("slothful" in v.grants["yoke-fiend"]!!)
        assertTrue(v.notSimulated.isEmpty(), "${v.notSimulated}")
        for (id in listOf("taedium-operandi", "morphean-mind", "slothful", "dispassionate-gaze", "entropys-arrow", "flower-of-lytos", "iscariots-rope")) assertFalse("UNMODELED" in data.rule(id).tags, id)
        assertFalse("UNMODELED" in data.weapon("desidian-matchlock").tags)
    }

    // ---- Taedium Operandi ----------------------------------------------------------------------------------------------------------------
    private class Always : Quiet() {
        var asked = 0
        override fun taediumOperandi(g: GameState, m: ModelState, what: String, sin: Int, chance: Double): Boolean { asked++; return true }
    }
    private class Never : Quiet() {
        var asked = 0
        override fun taediumOperandi(g: GameState, m: ModelState, what: String, sin: Int, chance: Double): Boolean { asked++; return false }
    }

    private fun fightOnce(seed: Long, attacker: ModelDef, chooser: BloodChooser): GameState {
        val g = game(Triple(0, attacker, p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        g.choosers[0] = chooser
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
        return g
    }

    @Test fun `Taedium Operandi - an ELITE model places 2 Sin Markers, a failed Risky roll ends the Activation`() {
        var miss = false; var hit = false
        for (seed in 1..60L) {
            val c = Always()
            val g = fightOnce(seed, sloth("sorcerer"), c)
            assertEquals(2, g.models[0].sin, "seed $seed: 2 Sin Markers for an ELITE model")
            assertTrue(g.said("Taedium Operandi"))
            val missed = g.said(": miss")
            if (missed) { miss = true; assertEquals(listOf<Action>(Action.End), g.legalActions(), "seed $seed: the failed Risky roll ends the Activation") }
            else { hit = true; assertTrue(g.legalActions().size >= 1) }
            if (miss && hit) break
        }
        assertTrue(miss && hit, "some seed misses and some hits")
    }

    @Test fun `Taedium Operandi - a non-ELITE model places 1`() {
        val g = fightOnce(3, sloth("yoke-fiend"), Always())
        assertEquals(1, g.models[0].sin)
    }

    @Test fun `Taedium Operandi - turned down, the roll is an ordinary Success Roll`() {
        for (seed in 1..30L) {
            val c = Never()
            val g = fightOnce(seed, sloth("hell-knight"), c)
            assertEquals(0, g.models[0].sin, "seed $seed")
            assertEquals(1, c.asked)
            if (g.said(": miss")) assertTrue(g.legalActions().size > 1 || !g.act.ended, "seed $seed: an ordinary miss does not end the Activation")
        }
    }

    @Test fun `Taedium Operandi - once per Activation, and only taking it uses it up`() {
        // turned down, the offer is made again for the next Success Roll of the Activation
        val never = Never()
        val g = game(Triple(0, sloth("hell-knight+dup:hellblade"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        g.choosers[0] = never
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(5))
        if (g.legalActions().any { it is Action.Fight }) g.apply(g.legalActions().first { it is Action.Fight }, SeededRng(6))
        assertEquals(2, never.asked, "turned down at the first roll, offered again at the second")
        // taken, it is gone for the rest of the Activation
        var checked = false
        for (seed in 1..40L) {
            val always = Always()
            val h = game(Triple(0, sloth("hell-knight+dup:hellblade"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
            h.choosers[0] = always
            h.apply(Action.Fight(1, h.meleeWeapons(h.models[0]).first().id), SeededRng(seed))
            if (h.legalActions().none { it is Action.Fight }) continue      // the first roll failed (Risky) or no second Fight is open
            h.apply(h.legalActions().first { it is Action.Fight }, SeededRng(seed + 100))
            assertEquals(1, always.asked, "seed $seed: once taken it is not offered again this Activation")
            checked = true; break
        }
        assertTrue(checked, "a seed with two Fight ACTIONS")
    }

    // ---- Taedium Operandi on a Success Roll that is not an attack (any Success Roll of a friendly DEMONIC model) -------------------------------------------
    private fun gaze(seed: Long, chooser: BloodChooser, who: ModelDef = sloth("yoke-fiend", listOf("necrotic-gaze"))): GameState {
        val g = game(Triple(0, who, p(5, 3)), Triple(1, data.model("hell-knight"), p(14, 3)))
        g.choosers[0] = chooser
        g.apply(g.legalActions().first { it is Action.Cast && it.spell == "necrotic-gaze" }, SeededRng(seed))
        return g
    }

    @Test fun `Taedium Operandi - covers any Success Roll, not only attacks`() {
        val c = Always()
        val g = gaze(3, c)
        assertEquals(1, c.asked, "the Success Roll of Necrotic Gaze is offered")
        assertEquals(1, g.models[0].sin, "1 Sin Marker for a model that is not ELITE")
        assertTrue(g.said("Taedium Operandi") && g.said("NECROTIC GAZE"))
        val n = Never()
        val h = gaze(3, n)
        assertEquals(1, n.asked)
        assertEquals(0, h.models[0].sin)
    }

    @Test fun `Taedium Operandi - a failed Success Roll turned Risky ends the Activation`() {
        var failed = false; var passed = false
        for (seed in 1..60L) {
            val g = gaze(seed, Always())
            if (g.said("Necrotic Gaze fails")) { failed = true; assertEquals(listOf<Action>(Action.End), g.legalActions(), "seed $seed: Risky failure") }
            else { passed = true; assertTrue(g.legalActions().size >= 1) }
            if (failed && passed) break
        }
        assertTrue(failed && passed)
    }

    @Test fun `Taedium Operandi - a roll that is already Risky is not offered`() {
        val c = Always()
        val g = game(Triple(0, sloth("hell-knight", listOf("aim")), p(5, 3)), Triple(1, data.model("hell-knight"), p(14, 3)))
        g.choosers[0] = c
        g.apply(g.legalActions().first { it is Action.Cast && it.spell == "aim" }, SeededRng(3))
        assertEquals(0, c.asked, "Aim is already a Risky Success Roll")
        assertEquals(0, g.models[0].sin)
    }

    @Test fun `Taedium Operandi - only DEMONIC models of a warband that has it`() {
        val c = Always()
        fightOnce(3, def("hell-knight"), c)
        assertEquals(0, c.asked, "no Taedium Operandi in the warband")
        val w = Always()
        val g = game(Triple(0, sloth("wretched"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        g.choosers[0] = w
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(3))
        assertEquals(0, w.asked, "a Wretched is not DEMONIC")
    }

    @Test fun `Taedium Operandi - the default answer weighs the odds`() {
        val g = game(Triple(0, sloth("hell-knight"), p(5, 3)), Triple(1, data.model("hell-knight"), p(20, 3)))
        assertTrue(g.autoTaedium(g.models[0], 2, 0.9))
        assertFalse(g.autoTaedium(g.models[0], 2, 0.5))
        assertFalse(g.autoTaedium(g.models[0], 1, 0.75))
    }

    @Test fun `Taedium Operandi - the Sin Markers are capped at 6`() {
        val c = Always()
        val g = game(Triple(0, sloth("hell-knight"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        g.choosers[0] = c; g.models[0].sin = 6
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(3))
        assertEquals(0, c.asked, "no room for more Sin Markers")
    }

    // ---- Morphean Mind -------------------------------------------------------------------------------------------------------------------
    private class Give(val barIndex: Int) : Quiet() {
        override fun morpheanMind(g: GameState, side: Int, enemies: List<ModelState>): Int = enemies[barIndex].id
    }
    private fun morphean(chooser: BloodChooser?, seed: Long): GameState {
        val g = game(Triple(0, sloth("hell-knight"), p(3, 3)), Triple(0, sloth("hell-knight"), p(3, 5)), Triple(1, data.model("hell-knight"), p(25, 3)), Triple(1, data.model("hell-knight"), p(25, 5)),
            start = false)
        if (chooser != null) g.choosers[0] = chooser
        g.startTurn(SeededRng(seed))
        return g
    }

    @Test fun `Morphean Mind - the Initiative goes to the opponent and the chosen model cannot Activate first`() {
        var seen = false
        for (seed in 1..40L) {
            val g = morphean(Give(1), seed)
            if (!g.said("Morphean Mind")) continue
            seen = true
            assertEquals(1, g.initiative, "the opponent holds the Initiative")
            assertEquals(listOf(2), g.candidates(1).map { it.id }, "model 3 is barred from going first")
            g.beginActivation(g.models[2])
            assertEquals(setOf(3), g.candidates(1).map { it.id }.toSet(), "the barred model is free once another has Activated")
            break
        }
        assertTrue(seen, "some seed gives side A the Initiative")
    }

    @Test fun `Morphean Mind - declining keeps the Initiative`() {
        for (seed in 1..20L) {
            val g = morphean(null, seed)
            assertFalse(g.said("Morphean Mind"), "seed $seed")
            assertEquals(2, g.candidates(1).size)
        }
    }

    @Test fun `Morphean Mind - the barred model may still go first when it is the only one left`() {
        for (seed in 1..40L) {
            val g = morphean(Give(1), seed)
            if (!g.said("Morphean Mind")) continue
            g.models[2].status = Status.OUT
            assertEquals(listOf(3), g.candidates(1).map { it.id })
            return
        }
    }

    @Test fun `Morphean Mind - no longer limits Blood Markers to one at a time`() {
        // v1.0 capped the Blood Markers the opponent could spend at 1; in V1.1 Morphean Mind is the Initiative rule
        val g = game(Triple(0, sloth("hell-knight"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        g.models[0].blood = 3
        g.choosers[1] = object : Quiet() { override fun spendOnAttackRoll(g: GameState, attacker: ModelState, weapon: WeaponDef, target: ModelState, resolved: ResolvedAttack): Int = 3 }
        g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(4))
        assertTrue(g.said("spends 3 of"), "all 3 Blood Markers can be spent")
    }

    // ---- HEAVY Battlekit is CUMBERSOME -----------------------------------------------------------------------------------------------------
    @Test fun `HEAVY Battlekit is also CUMBERSOME for a Sloth warband - a STRONG model needs both hands`() {
        // the Great Maul in place of its Hellblade: STRONG carries only ONE 2-Handed Melee Weapon as 1-Handed (Rulebook p.27), so not both
        val plain = data.model("hell-knight+great-hammer-maul+sword-axe+~hellblade")
        assertTrue(Loadout.problems(data, plain).isEmpty(), "a STRONG Hell Knight carries a Great Maul as a 1-Handed weapon next to a Sword: ${Loadout.problems(data, plain)}")
        val slothy = plain.copy(abilities = plain.abilities + "taedium-operandi")
        assertTrue(Loadout.problems(data, slothy).isNotEmpty(), "in Sloth the Great Maul takes both hands, leaving none for the Sword")
    }

    // ---- Dispassionate Gaze --------------------------------------------------------------------------------------------------------------
    private fun gazer(): GameState {
        val g = game(Triple(0, sloth("hell-knight", listOf("dispassionate-gaze")), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)), Triple(1, data.model("wretched"), p(20, 3)))
        g.models[0].sin = 1
        return g
    }
    private fun gazes(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "dispassionate-gaze" }

    @Test fun `Dispassionate Gaze - 1 Blood Marker next to an enemy within 12 inches in sight`() {
        val g = gazer()
        assertEquals(setOf(1), gazes(g).map { it.targetId }.toSet(), "only the Wretched at 7 inches")
        g.apply(gazes(g).single(), SeededRng(2))
        assertEquals(1, g.models[1].blood)
        assertEquals(0, g.models[0].sin, "1 Sin Marker paid")
    }

    @Test fun `Dispassionate Gaze - 2 Blood Markers when the target has already Activated this Turn`() {
        val g = gazer()
        g.models[1].activated = true
        g.apply(gazes(g).single(), SeededRng(2))
        assertEquals(2, g.models[1].blood)
    }

    @Test fun `Dispassionate Gaze - needs a Sin Marker and a Line of Sight`() {
        val g = gazer(); g.models[0].sin = 0
        assertTrue(gazes(g).isEmpty())
        val h = game(Triple(0, sloth("hell-knight", listOf("dispassionate-gaze")), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)), terrain = (0..7).associate { p(6, it) to Terrain.WALL })
        h.models[0].sin = 1
        assertTrue(gazes(h).isEmpty(), "a wall hides the target")
    }

    // ---- Entropy's Arrow -----------------------------------------------------------------------------------------------------------------
    private fun arrow(): GameState {
        val g = game(Triple(0, sloth("sorcerer", listOf("entropys-arrow")), p(3, 3)), Triple(0, sloth("hell-knight"), p(3, 5)), Triple(1, data.model("wretched"), p(25, 3)))
        g.models[0].sin = 2
        return g
    }
    private fun arrows(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "entropys-arrow" }

    @Test fun `Entropy's Arrow - cast as the first ACTION it ends the Activation and the caster Activates again after the others`() {
        val g = arrow()
        assertEquals(1, arrows(g).size)
        g.apply(arrows(g).single(), SeededRng(2))
        assertEquals(listOf<Action>(Action.End), g.legalActions(), "the Activation ends at once")
        assertEquals(0, g.models[0].sin, "2 Sin Markers paid")
        g.endActivation()
        assertEquals(listOf(1), g.candidates(0).map { it.id }, "the Hell Knight goes first")
        g.beginActivation(g.models[1]); g.endActivation()
        assertEquals(listOf(0), g.candidates(0).map { it.id }, "then the Sorcerer Activates again")
        g.beginActivation(g.models[0])
        assertTrue(g.legalActions().size > 1, "as if it had not Activated")
        g.endActivation()
        assertTrue(g.candidates(0).isEmpty(), "only once")
    }

    @Test fun `Entropy's Arrow - only as the first ACTION`() {
        val g = arrow()
        g.apply(g.legalActions().first { it is Action.Move }, SeededRng(2))
        assertTrue(arrows(g).isEmpty())
    }

    @Test fun `Entropy's Arrow - needs 2 Sin Markers`() {
        val g = arrow(); g.models[0].sin = 1
        assertTrue(arrows(g).isEmpty())
    }

    // ---- Desidian Matchlock --------------------------------------------------------------------------------------------------------------
    @Test fun `Half-Cocked - +1 INJURY MODIFIER against a target that has Activated this Turn, at range and in melee`() {
        val g = game(Triple(0, data.model("hell-knight+~hellblade+desidian-matchlock"), p(5, 3)), Triple(1, data.model("hell-knight"), p(9, 3)))
        val a = g.models[0]; val t = g.models[1]
        val ranged = g.rangedWeapons(a).single { it.id == "desidian-matchlock" }
        val melee = g.meleeWeapons(a).single { it.id == "desidian-matchlock-melee" }
        for (w in listOf(ranged, melee)) {
            t.activated = false
            val base = cache.get(g.attackContext(a, w, t)).first.spec.injMod
            t.activated = true
            assertEquals(base + 1, cache.get(g.attackContext(a, w, t)).first.spec.injMod, w.id)
        }
    }

    @Test fun `Half-Cocked - a plain Pistol gets nothing`() {
        val g = game(Triple(0, data.model("hell-knight+~hellblade+pistol"), p(5, 3)), Triple(1, data.model("hell-knight"), p(9, 3)))
        val w = g.rangedWeapons(g.models[0]).single()
        val t = g.models[1]
        t.activated = false; val base = cache.get(g.attackContext(g.models[0], w, t)).first.spec.injMod
        t.activated = true
        assertEquals(base, cache.get(g.attackContext(g.models[0], w, t)).first.spec.injMod)
    }

    // ---- Flower of Lytos -----------------------------------------------------------------------------------------------------------------
    private fun lotus(enemyAt: Pos = p(11, 3), terrain: Map<Pos, Terrain> = emptyMap()): GameState =
        game(Triple(0, def("hell-knight", gear = listOf("flower-of-lytos")), p(3, 3)), Triple(1, data.model("hell-knight"), enemyAt), terrain = terrain)
    private fun lotuses(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "lotus-eater" }

    @Test fun `Lotus Eater - the target makes the charge move toward the eater, which does not move`() {
        val g = lotus()
        g.apply(lotuses(g).single(), SeededRng(3))
        assertEquals(p(3, 3), g.models[0].pos, "the charger stays put")
        assertTrue(cheb(g.models[1].pos, p(3, 3)) < 8, "the target was drawn closer: ${g.models[1].pos}")
        assertTrue(g.said("Flower of Lytos"))
    }

    @Test fun `Lotus Eater - a target in reach ends in contact`() {
        val g = lotus(enemyAt = p(7, 3))
        g.apply(lotuses(g).single(), tc.engine.dice.ScriptedRng(List(12) { 6 }))
        assertTrue(g.near(g.models[1], g.models[0]), "within 1 inch of the eater")
    }

    @Test fun `Lotus Eater - the Flower is consumed and the charger has made its Charge ACTION`() {
        val g = lotus()
        g.apply(lotuses(g).single(), SeededRng(3))
        assertTrue(lotuses(g).isEmpty())
        assertTrue(g.legalActions().none { it is Action.Charge || it is Action.Move }, "a Charge ACTION is taken: no more movement")
    }

    @Test fun `Lotus Eater - not available without the Flower or when engaged`() {
        val g = game(Triple(0, data.model("hell-knight"), p(3, 3)), Triple(1, data.model("hell-knight"), p(11, 3)))
        assertTrue(lotuses(g).isEmpty())
        val e = lotus(enemyAt = p(4, 3))
        assertTrue(lotuses(e).isEmpty(), "engaged")
    }

    @Test fun `Lotus Eater - the pulled model takes a free strike from an enemy it moves away from`() {
        // a second friendly model stands next to the target; as the target is drawn away from it, it strikes
        val g = game(Triple(0, def("hell-knight", gear = listOf("flower-of-lytos")), p(3, 3)), Triple(1, data.model("hell-knight"), p(11, 3)), Triple(0, data.model("hell-knight"), p(12, 3)))
        g.apply(lotuses(g).single(), SeededRng(3))
        assertTrue(g.said("free strike"), "forced moves draw free strikes")
    }

    // ---- Iscariot's Rope -----------------------------------------------------------------------------------------------------------------
    @Test fun `Unsummon - the bearer takes itself Out of Action between ACTIONS`() {
        val g = game(Triple(0, def("hell-knight", gear = listOf("iscariots-rope")), p(3, 3)), Triple(1, data.model("hell-knight"), p(20, 3)))
        val u = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "unsummon" }
        g.apply(u, SeededRng(2))
        assertEquals(Status.OUT, g.models[0].status)
        assertTrue(g.said("unsummons itself"))
    }

    private class Unsummoner : Quiet() { override fun unsummon(g: GameState, m: ModelState): Boolean = true }

    @Test fun `Unsummon - also during another model's Activation once the bearer is in peril`() {
        val g = game(Triple(0, data.model("hell-knight"), p(3, 3)), Triple(1, def("hell-knight", gear = listOf("iscariots-rope")), p(20, 3)))
        g.choosers[1] = Unsummoner()
        g.models[1].blood = 4
        g.apply(g.legalActions().first { it is Action.Move }, SeededRng(2))
        assertEquals(Status.OUT, g.models[1].status, "unsummoned after the enemy's ACTION")
    }

    @Test fun `Unsummon - not offered to a model that is not in peril`() {
        val g = game(Triple(0, data.model("hell-knight"), p(3, 3)), Triple(1, def("hell-knight", gear = listOf("iscariots-rope")), p(20, 3)))
        g.choosers[1] = Unsummoner()
        g.apply(g.legalActions().first { it is Action.Move }, SeededRng(2))
        assertEquals(Status.ACTIVE, g.models[1].status)
    }

    @Test fun `Unsummon - only once`() {
        val g = game(Triple(0, def("hell-knight", gear = listOf("iscariots-rope")), p(3, 3)), Triple(1, data.model("hell-knight"), p(20, 3)))
        g.models[0].usedUp += "iscariots-rope"
        assertTrue(g.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "unsummon" })
    }

    @Test fun `Unsummon - the default answer is for a costly model on its last legs with an enemy near`() {
        val g = game(Triple(0, data.model("hell-knight"), p(3, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        val k = g.models[1]
        assertFalse(g.autoUnsummon(k))
        k.blood = 4
        assertTrue(g.autoUnsummon(k))
    }

    // ---- Shroud of Balak -----------------------------------------------------------------------------------------------------------------
    private fun weaver(shroud: Boolean): GameState {
        val g = game(Triple(0, sloth("sorcerer", listOf("dispassionate-gaze"), if (shroud) listOf("shroud-of-balak") else emptyList()), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)))
        g.models[0].sin = 4
        return g
    }
    private fun gazes2(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "dispassionate-gaze" }

    @Test fun `Weltschmerz Weave - no Dash ACTIONS`() {
        assertTrue(weaver(false).legalActions().any { it is Action.Dash })
        assertTrue(weaver(true).legalActions().none { it is Action.Dash })
    }

    @Test fun `Weltschmerz Weave - a second Cast Spell ACTION casts the same spell again, paying again, then no more`() {
        val g = weaver(true)
        g.apply(gazes2(g).single(), SeededRng(2))
        assertEquals(3, g.models[0].sin)
        assertEquals(1, gazes2(g).size, "the same spell may be cast a second time")
        g.apply(gazes2(g).single(), SeededRng(2))
        assertEquals(2, g.models[0].sin, "paid again")
        assertEquals(2, g.models[1].blood)
        assertTrue(g.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "dispassionate-gaze" }, "no more Cast Spell ACTIONS")
    }

    @Test fun `Weltschmerz Weave - without the Shroud a spell is cast once`() {
        val g = weaver(false)
        g.apply(gazes2(g).single(), SeededRng(2))
        assertTrue(gazes2(g).isEmpty())
    }

    @Test fun `Shroud of Balak is a Sorcerer item with TOUGH`() {
        assertTrue("TOUGH" in data.model("sorcerer+shroud-of-balak").keywords)
    }

    @Test fun `Slothful - no gun is ready after 2 ACTIONS (Court p39)`() {
        fun ready(ability: Boolean, taken: Int): Boolean {
            val g = game(Triple(0, def("yoke-fiend+pistol", if (ability) listOf("slothful") else emptyList()), p(3, 3)), Triple(1, data.model("wretched"), p(10, 3)))
            g.act.taken = taken     // no shot taken, so the cap is the only thing that can put the Pistol away
            return g.gunsReady().isNotEmpty()
        }
        assertTrue(ready(true, 1), "one ACTION taken")
        assertFalse(ready(true, 2), "two ACTIONS taken")
        assertTrue(ready(false, 2), "a Yoke Fiend without the ability is not capped")
    }
}
