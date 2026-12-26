package tc.engine.campaign

import tc.engine.campaign.Quartermaster.Act
import tc.engine.data.ModelDef
import tc.engine.dice.Injury
import tc.engine.dice.Keep
import tc.engine.dice.Pool
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Templates
import tc.engine.sim.*
import kotlin.test.*

/** BUILD-1 C8: the Skills of the Patrons, in the match and between games (Rulebook pp.45-50). */
class PatronSkillsTest {
    private val data = TestShared.data
    private val SWORD = "yeoman+sword-axe"; private val RIFLE = "yeoman+bolt-action-rifle"
    private fun m(key: String) = data.model(key)
    private fun game(a: ModelDef, b: ModelDef = m("yeoman"), at: Pos = Pos(6, 4), more: List<ModelState> = emptyList()): GameState {
        val g = GameState(data, Board(40, 12, List(480) { Terrain.OPEN }), listOf(ModelState(0, 0, 0, a, Pos(5, 4)), ModelState(1, 1, 0, b, at)) + more, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun GameState.ctx(weapon: String) = attackContext(models[0], data.weaponOf(models[0].def, weapon), models[1])
    private fun gain(key: String, weapon: String, id: String, b: ModelDef = m("yeoman"), at: Pos = Pos(6, 4), edit: GameState.() -> Unit = {}): List<Int> {
        fun spec(k: String) = game(m(k), b, at).run { edit(); cache.get(ctx(weapon)).first.spec }
        val x = spec("$key+$id"); val y = spec(key)
        return listOf(x.hitNet - y.hitNet, x.injDice - y.injDice, x.injMod - y.injMod)
    }

    @Test fun `melee skills of the faithful patrons - Rulebook pp48 to 50`() {
        val down: GameState.() -> Unit = { models[1].status = Status.DOWN }
        assertEquals(listOf(1, 1, 0), gain(SWORD, "sword-axe", "gures", edit = down)); assertEquals(listOf(0, 0, 0), gain(SWORD, "sword-axe", "gures"))
        val elite = data.models.values.first { "ELITE" in it.keywords && "LEADER" !in it.keywords && it.baseMm < 40 }; val leader = data.models.values.first { "LEADER" in it.keywords && "ELITE" in it.keywords }
        assertEquals(listOf(0, 1, 0), gain(SWORD, "sword-axe", "regicidal", elite)); assertEquals(listOf(0, 1, 1), gain(SWORD, "sword-axe", "regicidal", leader)); assertEquals(listOf(0, 0, 0), gain(SWORD, "sword-axe", "regicidal"))
        assertEquals(listOf(1, 0, 0), gain(SWORD, "sword-axe", "david-and-goliath", data.models.values.first { it.baseMm >= 40 })); assertEquals(listOf(0, 0, 0), gain(SWORD, "sword-axe", "david-and-goliath"))
        assertEquals(listOf(0, 0, 0), gain(SWORD, "sword-axe", "janissary-training")); assertEquals(listOf(1, 0, 0), gain(SWORD, "sword-axe", "janissary-training") { act.chargedFirst = true })
        assertTrue("IGNORE OFF-HAND" in m("$SWORD+janissary-training").keywords)
        assertTrue(m("$SWORD+of-the-earth").keywords.containsAll(listOf("NEGATE DIFFICULT TERRAIN", "NEGATE DANGEROUS TERRAIN")))
    }

    @Test fun `Dragonslayer changes the lowest die to a 6 - Rulebook p50`() {
        assertTrue(game(m("$SWORD+dragonslayer")).run { cache.get(ctx("sword-axe")).first.spec.slayer }); assertFalse(game(m("$RIFLE+dragonslayer"), at = Pos(15, 4)).run { cache.get(ctx("bolt-action-rifle")).first.spec.slayer })
        assertEquals(listOf(6, 3), Injury.rollDetailed(0, false, ScriptedRng(listOf(2, 3)), slayer = true).dice)
        for ((n, mode) in listOf(2 to Keep.ALL, 3 to Keep.HIGHEST, 3 to Keep.LOWEST, 4 to Keep.LOWEST)) {
            val all = HashMap<Int, Int>(); var total = 1; repeat(n) { total *= 6 }
            for (i in 0 until total) { var x = i; val dice = List(n) { (x % 6 + 1).also { x /= 6 } }; all.merge(Pool.roll(n, 2, mode, ScriptedRng(dice), slayer = true), 1, Int::plus) }
            assertEquals(all.mapValues { it.value.toDouble() / total }.toSortedMap(), Pool.distribution(n, 2, mode, slayer = true).probs.mapValues { it.value.toDouble() }.toSortedMap(), "$n $mode")
        }
    }

    @Test fun `Bloodbath Rolls cost less and markers buy nothing else - Rulebook p49`() {
        val g = game(m("$SWORD+special-assault-training+bolt-action-rifle"), m("yeoman+mendelist-chemicals"))
        val (a, t) = g.models; val sword = data.weaponOf(a.def, "sword-axe"); val rifle = data.weaponOf(a.def, "bolt-action-rifle")
        assertEquals(listOf(5, 6), listOf(g.bloodbathCost(t, a, sword), g.bloodbathCost(t, a, rifle)))
        val s = game(m("$RIFLE+sniper-school")); assertEquals(5, s.bloodbathCost(s.models[1], s.models[0], data.weaponOf(s.models[0].def, "bolt-action-rifle")))
        t.blood = 4
        val r = g.cache.get(g.ctx("sword-axe")).first
        assertEquals(0, HeuristicAi(Personality.BALANCED).spendOnInjury(g, a, sword, t, r, false).extraDice)
        t.blood = 5; assertEquals(true, g.bathOnly(t))
    }

    @Test fun `Light of the World takes cover away within 6 - Rulebook p48`() {
        val lamp = ModelState(2, 0, 1, m("yeoman+light-of-the-world"), Pos(12, 4)); val far = ModelState(2, 0, 1, m("yeoman+light-of-the-world"), Pos(30, 4))
        fun covered(x: ModelState) = game(m(RIFLE), at = Pos(16, 4), more = listOf(x)).run { models[1].fortified = true; ctx("bolt-action-rifle").targetInCover }
        assertFalse(covered(lamp)); assertTrue(covered(far))
    }

    @Test fun `On your Knees keeps an enemy down - Rulebook p50`() {
        for ((id, up) in listOf("on-your-knees" to false, "parry" to true)) {
            val g = GameState(data, Board(40, 12, List(480) { Terrain.OPEN }), listOf(ModelState(0, 0, 0, m("yeoman"), Pos(5, 4)), ModelState(1, 1, 0, m("yeoman+$id"), Pos(6, 4))), 5, TestShared.cache, ArrayList())
            g.startTurn(SeededRng(1)); g.models[0].status = Status.DOWN; g.beginActivation(g.models[0])
            assertEquals(up, g.models[0].status == Status.ACTIVE, id); assertEquals(!up, g.act.ended)
        }
    }

    @Test fun `Divine Protection gives FEAR for the Turn and takes a Blood Marker - Rulebook p50`() {
        val g = game(m("$SWORD+warriors-prayer")); val a = g.models[0]; a.blood = 2
        val cast = g.castOptions(a).single { it.spell == "divine-protection" }
        g.apply(cast, ScriptedRng(List(12) { 6 }))
        assertEquals(1, a.blood); assertTrue(g.attackContext(a, data.weaponOf(a.def, "sword-axe"), g.models[1]).attackerFear)
        g.turn++; assertFalse(g.attackContext(a, data.weaponOf(a.def, "sword-axe"), g.models[1]).attackerFear)
    }

    @Test fun `Blessings of the Warrior Saint and Rightly Guided at the start - Rulebook pp49 and 50`() {
        val g = GameState(data, Board(40, 12, List(480) { Terrain.OPEN }), listOf(ModelState(0, 0, 0, m("yeoman+blessings-of-the-warrior-saint+rightly-guided"), Pos(5, 4)), ModelState(1, 1, 0, m("yeoman+puppet-master"), Pos(9, 4))), 5, TestShared.cache, ArrayList())
        g.startTurn(ScriptedRng(List(9) { 5 } + 1 + List(20) { 3 }))
        assertEquals(3, g.models[0].blessing); assertEquals("puppet-master", g.models[0].guidedFrom)
        g.beginActivation(g.models[1]); assertTrue(g.castOptions(g.models[1]).none { it.spell == "puppet-master" && it.targetId == 0 })
    }

    @Test fun `Tend to the Flock helps to heal a friend - Rulebook p48`() {
        val g = game(m("yeoman+medi-kit+tend-to-the-flock"), more = listOf(ModelState(2, 0, 1, m("yeoman"), Pos(5, 5)))); g.models[2].blood = 1
        assertEquals(2, g.actionRoll(g.models[0], Action.Cast("treat", 2, 0, "blood"))!!.net); assertEquals(0, g.actionRoll(g.models[0], Action.Cast("treat", 2, 0, "stand"))!!.net)
    }

    // ---------- between the games ----------
    private fun band(faction: String) = campaignWarband(data, Templates.all(data).first { it.category == 700 && it.faction == faction && it.variant == null }.roster()).copy(name = "Mine", strongbox = 500)
    private val na = band("New Antioch")
    private fun CampaignWarband.taught(vararg s: String) = copy(models = models.mapIndexed { i, x -> if (i == 0) x.copy(skills = x.skills + s) else x })

    @Test fun `Procurement takes 5 ducats off what costs enough - Rulebook p49`() {
        for ((skill, dear, cheap) in listOf(Triple("melee-weapon-procurement", "great-hammer-maul", "trench-knife"), Triple("ranged-weapon-procurement", "shotgun", "pistol"), Triple("armour-and-equipment-procurement", "reinforced-armour", "gas-mask"))) {
            val w = na.taught(skill); val full = Quartermaster.price(data, na, dear).ducats
            val floor = when (skill) { "melee-weapon-procurement" -> 10; "ranged-weapon-procurement" -> 20; else -> 15 }
            assertEquals(if (full >= floor) full - 5 else full, Quartermaster.price(data, w, dear).ducats, dear)
            assertEquals(Quartermaster.price(data, na, cheap), Quartermaster.price(data, w, cheap), cheap)
        }
    }

    @Test fun `a raised limit lasts as long as its model - Rulebook p47`() {
        val pick = Quartermaster.limited(data, na).first()
        val w = na.copy(models = na.models.mapIndexed { i, x -> if (i == 0) x.copy(skills = listOf("knowledge-of-sciences"), choices = mapOf("knowledge-of-sciences" to pick)) else x })
        assertEquals(listOf(pick), w.raises()); assertEquals(mapOf(pick to 1), w.rules().limitRaises); assertEquals(emptyList(), w.copy(models = w.models.drop(1)).raises())
        assertTrue(Quartermaster.limited(data, na).none { "GLORY" in (data.weapons[it]?.tags ?: data.rules[it]!!.tags) })
    }

    @Test fun `Imported Wares buys one piece of New Antioch for its model - Rulebook p49`() {
        val s = band("Sultanate"); val own = Quartermaster.stock(data, s).toSet()
        val pick = Quartermaster.imports(data).first { it !in own && data.weapons[it]?.tags?.none { t -> t.startsWith("REQ") || t.startsWith("LIMIT") } == true }
        val who = s.models[0].id
        val w = s.copy(models = s.models.map { if (it.id == who) it.copy(skills = listOf("imported-wares"), choices = mapOf("imported-wares" to pick), kit = emptyList()) else it })
        assertEquals(listOf("$pick@NA"), Quartermaster.options(data, w, who, 2).filter { it.allowed && it.id.endsWith("@NA") }.map { it.id })
        val r = Quartermaster.run(data, Quartermaster.Desk(w, 2), Act.Buy("$pick@NA", who))
        val after = assertNotNull(r.desk, "$pick: ${r.why}").band
        assertTrue(after.models[0].kit.any { it.id.substringBefore('@') == pick }); assertEquals(emptyList(), after.problems(data, 5000).filter { pick in it.text })
        assertNotNull(Quartermaster.run(data, Quartermaster.Desk(w, 2), Act.Buy("$pick@NA", s.models[1].id)).why)
    }

    @Test fun `What is Mine Is Yours lets three models carry ELITE kit - Rulebook p48`() {
        val tp = band("Trench Pilgrims")
        val id = data.weapons.values.firstOrNull { "ARMOURY:TP" in it.tags && "REQ-TP:ELITE" in it.tags }?.id ?: data.rules.values.first { "ARMOURY:TP" in it.tags && "REQ-TP:ELITE" in it.tags && "GLORY" !in it.tags }.id
        val troop = tp.models.first { !it.isElite(data, null) }
        fun problems(w: CampaignWarband) = w.copy(models = w.models.map { if (it.id == troop.id) it.copy(kit = it.kit + Item(900, id)) else it }).problems(data, 5000).size
        assertTrue(problems(tp) > problems(tp.taught("whats-mine-is-yours")))
    }
}
