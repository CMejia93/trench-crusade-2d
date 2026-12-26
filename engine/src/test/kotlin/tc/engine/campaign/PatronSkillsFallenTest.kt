package tc.engine.campaign

import tc.engine.data.ModelDef
import tc.engine.roster.PowerClass
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.*
import kotlin.test.*

/** BUILD-1 C8: the Skills of the Fallen's Patrons, in the match and between games (Rulebook pp.45-48). */
class PatronSkillsFallenTest {
    private val data = TestShared.data
    private val SWORD = "yeoman+sword-axe"; private val RIFLE = "yeoman+bolt-action-rifle"
    private fun m(key: String) = data.model(key)
    private fun plain(vararg ms: ModelState) = GameState(data, Board(40, 12, List(480) { Terrain.OPEN }), ms.toList(), 5, TestShared.cache, ArrayList())
    private fun game(a: ModelDef, b: ModelDef = m("yeoman"), at: Pos = Pos(6, 4), vararg more: ModelState): GameState =
        plain(ModelState(0, 0, 0, a, Pos(5, 4)), ModelState(1, 1, 0, b, at), *more).also { it.startTurn(SeededRng(1)); it.beginActivation(it.models[0]) }
    private fun GameState.ctx(weapon: String) = attackContext(models[0], data.weaponOf(models[0].def, weapon), models[1])
    private fun net(a: String, b: String, w: String, at: Pos = Pos(6, 4), edit: GameState.() -> Unit = {}) = game(m(a), m(b), at).run { edit(); cache.get(ctx(w)).first.spec.let { it.hitNet to it.injDice } }
    private fun GameState.cast(id: String, dice: Int = 6) { apply(castOptions(models[0]).first { it.spell == id }, ScriptedRng(List(30) { dice })) }

    @Test fun `attack skills of the fallen patrons - Rulebook pp46 to 48`() {
        val down: GameState.() -> Unit = { models[1].status = Status.DOWN }
        val base = net(SWORD, "yeoman", "sword-axe", edit = down); assertEquals(base.first + 1 to base.second + 1, net("$SWORD+sadistic", "yeoman", "sword-axe", edit = down))
        val shot = net(RIFLE, "yeoman", "bolt-action-rifle", Pos(24, 4))
        assertEquals(shot.first - 1, net(RIFLE, "yeoman+knight-of-the-flies", "bolt-action-rifle", Pos(24, 4)).first); assertEquals(shot.first + 1, net("$RIFLE+eyes-of-the-fly", "yeoman", "bolt-action-rifle", Pos(24, 4)).first)
        val fight = net(SWORD, "yeoman", "sword-axe") { models[0].chargedThisTurn = true }
        assertEquals(fight.first - 1, net(SWORD, "yeoman+necromantic-ward", "sword-axe") { models[0].chargedThisTurn = true }.first); assertEquals(net(SWORD, "yeoman", "sword-axe"), net(SWORD, "yeoman+necromantic-ward", "sword-axe"))
        assertTrue("SKIRMISHER" in m("yeoman+necromantic-ward").keywords); assertTrue("FLYING" in m("yeoman+wings-of-the-fly").keywords)
    }

    @Test fun `movement and charges - Rulebook p45`() {
        val g = game(m("$SWORD+swine-hybrid"), m("yeoman+beelzebubs-wisdom")); val plainOne = game(m(SWORD))
        assertEquals(plainOne.moveStat(plainOne.models[0]) + 2, g.moveStat(g.models[0]))
        assertEquals(listOf(0), g.chargeBonuses(g.models[0], g.models[1]).distinct()); assertEquals(6, g.chargeBonuses(g.models[0]).size)
        assertEquals(0, g.rollChargeBonus(g.models[0], ScriptedRng(listOf(5)), g.models[1])); assertEquals(5, g.rollChargeBonus(g.models[0], ScriptedRng(listOf(5))))
    }

    @Test fun `markers of the target - Rulebook pp45 and 48`() {
        val g = game(m("$SWORD+feast-on-disease"), m("yeoman+cockroach-vitality")); val (a, t) = g.models; val w = data.weaponOf(a.def, "sword-axe")
        assertEquals(6, g.bloodbathCost(t, a, w)); t.infection = 1; assertEquals(5, g.bloodbathCost(t, a, w)); assertTrue(g.bathOnly(t))
    }

    @Test fun `Blessed Murder and Aureate Skin pay out - Rulebook pp46 and 47`() {
        val g = game(m("$SWORD+blessed-murder"), m("yeoman+aureate-skin"))
        g.addBlood(g.models[1], 2); assertEquals(10, g.pocketed[1])
        g.resolveAttack(g.models[0], data.weaponOf(g.models[0].def, "sword-axe"), g.models[1], ScriptedRng(List(30) { 6 }))
        assertFalse(g.models[1].alive); assertEquals(1, g.models[0].blessing)
    }

    @Test fun `Crooked Dice re-rolls once per game - Rulebook p46`() {
        val g = game(m("$SWORD+crooked-dice")); val a = g.models[0]
        assertTrue(g.riskySuccess(a, ScriptedRng(listOf(1, 1, 6, 6)))); assertTrue("crooked-dice" in a.usedUp); assertFalse(g.riskySuccess(a, ScriptedRng(listOf(1, 1, 6, 6))))
    }

    @Test fun `Not of this Earth is missed by the Initiative and counts twice for Morale - Rulebook p46`() {
        fun first(id: String) = plain(ModelState(0, 0, 0, m("yeoman+$id"), Pos(5, 4)), ModelState(1, 0, 1, m("yeoman"), Pos(5, 7)), ModelState(2, 1, 0, m("yeoman"), Pos(20, 4)), ModelState(3, 1, 1, m("yeoman"), Pos(20, 7)))
            .also { it.startTurn(ScriptedRng(List(20) { i -> if (i % 2 == 0) 1 else 6 })) }.initiative
        assertEquals(0, first("not-of-this-earth")); assertEquals(1, first("parry"))
    }

    @Test fun `the ACTIONS of the infernal noble - Rulebook p47`() {
        val g = game(m("yeoman+blood-sacrifice+lash-of-acheron")); g.models[0].blood = 2
        g.cast("sympathetic-exchange"); assertEquals(listOf(1, 1), g.models.map { it.blood })
        g.cast("river-of-woe"); assertFalse(g.models[1].alive)
        val f = game(m("yeoman+hellfire"), m("yeoman"), Pos(8, 4), ModelState(2, 0, 1, m("yeoman"), Pos(12, 4)))
        assertEquals(listOf(f.models[1]), f.burned(f.models[0], f.models[2])); f.cast("fire-and-brimstone"); assertFalse(f.models[1].alive); assertTrue(f.models[2].alive)
        val miss = game(m("yeoman+lash-of-acheron")); miss.cast("river-of-woe", 1); assertTrue(miss.models[1].alive); assertFalse(miss.act.ended)
    }

    @Test fun `the ACTIONS of Beelzebub - Rulebook pp45 and 48`() {
        val s = game(m("yeoman+deceit-of-beelzebub"), at = Pos(10, 4)); s.cast("corrupt-the-earth"); assertEquals(listOf(Pos(10, 4), Pos(5, 4)), s.models.map { it.pos })
        val g = game(m("yeoman+silvered-tongue"), m("$SWORD")); g.cast("ruinous-gospel"); assertFalse(g.models[1].alive); assertTrue(g.models[0].alive)
        val e = game(m("yeoman+eye-of-beelzebub"), at = Pos(16, 4)); assertTrue(e.castOptions(e.models[0]).none { it.spell == "overwhelming-gaze" }, "not in Cover")
        e.models[1].fortified = true; e.cast("overwhelming-gaze"); assertFalse(e.models[1].fortified); assertNotEquals(Pos(16, 4), e.models[1].pos)
    }

    @Test fun `the start of the game - Rulebook pp47 and 48`() {
        val g = plain(ModelState(0, 0, 0, m("yeoman+grail-plague"), Pos(5, 4)), ModelState(1, 1, 0, m("yeoman"), Pos(20, 4))); g.startTurn(SeededRng(1))
        assertEquals(1, g.models[1].infection)
        val elite = data.models.values.first { "ELITE" in it.keywords && it.baseMm <= 32 }
        val s = plain(ModelState(0, 0, 0, m("yeoman+30-pieces-of-silver"), Pos(5, 4)), ModelState(1, 1, 0, elite, Pos(20, 4)))
        s.choosers[0] = object : BloodChooser by NoChoice { override fun choose(g: GameState, card: ChoiceCard) = 0 }
        s.startTurn(ScriptedRng(List(40) { i -> 3 + i % 2 })); assertEquals(2, s.models[1].blood); assertEquals(listOf(-30, 30), s.pocketed.toList())
    }

    // ---------- between the games ----------
    private fun band(faction: String, patron: String, has: String = "") = campaignWarband(data, Templates.all(data).first { it.category == 700 && it.faction == faction && it.variant == null && it.models.keys.any { k -> has in k } }.roster(), patron).copy(name = "Mine", strongbox = 100)

    /** [s] is learnt by the first ELITE model of [w], with the answers [given]. */
    private fun learnt(w: CampaignWarband, s: String, vararg given: String): Pair<CampaignWarband, CampaignPrompt?> {
        val r = MatchReport(Outcome.WIN, "x", emptyList()); val c = Campaign("c", 7, round = 1, players = listOf(CampaignPlayer("Me", true, w), CampaignPlayer("AI", false, w)))
        val phase = Phase(listOf(0, 1), listOf(r, r)).copy(answers = given.toList())
        val run = PhaseRun(data, c, phase, Step.PROMOTIONS, 0, SeededRng(1))
        val who = w.models.first { it.isElite(data, w.variant) }.id
        val stop = runCatching { run.learn(who, s) }.exceptionOrNull()
        return run.band to (if (stop == null) null else CampaignPrompt(Ask.SKILL, 0, stop.toString(), emptyList()))
    }

    @Test fun `what a Skill does as it is learnt - Rulebook p46`() {
        val hl = band("Heretic Legions", "bank-of-mammon")
        assertEquals(200, learnt(hl, "unsecured-loan").first.strongbox)
        val mate = hl.models.first { !it.isElite(data, null) }.id
        val team = learnt(hl, "plutocracy", "$mate").first; assertEquals(2, team.models.count { "FIRETEAM:PLUTOCRACY" in data.abilitiesOf(it.def(data, null)).flatMap { r -> r.tags } }); assertEquals(emptyList(), team.problems(data, 5000))
        val court = band("Court", "diabolic-circle"); val who = court.models.first { it.isElite(data, null) }
        val hurt = court.copy(models = court.models.map { if (it.id == who.id) it.copy(injuries = listOf("injury-chest-wound"), scars = 2) else it })
        learnt(hurt, "mark-of-the-undying-worm").first.models.first { it.id == who.id }.let { assertEquals(emptyList<String>() to 1, it.injuries to it.scars) }
        assertEquals(Rosters.powerSlots(data, null, who.def(data, null)) + 1, Rosters.powerSlots(data, null, who.copy(skills = listOf("gifted-familiar")).def(data, null)))
    }

    @Test fun `Tabula Rasa exchanges Goetic Powers for free - Rulebook p46`() {
        val court = band("Court", "diabolic-circle").let { c -> c.copy(models = c.models.map { if (it.base == "sorcerer") it.copy(upgrades = listOf(Item(900, "slavemaster", paidDucats = 10, bound = true))) else it }) }; val who = court.models.first { it.base == "sorcerer" }
        val old = who.upgrades.first { PowerClass.boughtGoetic(data, it.id) }.id
        val only = court.copy(models = listOf(who) + court.models.filter { it.id != who.id })
        val (new, after) = data.rules.keys.filter { p -> p != old && PowerClass.boughtGoetic(data, p) }.firstNotNullOf { p ->
            learnt(only, "tabula-rasa", old, p, "enough").takeIf { it.second == null }?.let { r -> p to r.first.models.first { it.id == who.id } }
        }
        assertTrue(after.upgrades.any { it.id == new }); assertTrue(after.upgrades.none { it.id == old }); assertEquals(who.value, after.value)
    }

    @Test fun `Eternal Debt brings the Wretched back - Rulebook p46`() {
        val court = band("Court", "bank-of-mammon", "wretched"); val w = court.copy(models = court.models.mapIndexed { i, x -> if (i == 0) x.copy(skills = listOf("eternal-debt")) else x })
        val wretched = w.models.filter { it.base.startsWith("wretched") }.map { it.id }; assertTrue(wretched.isNotEmpty())
        val c = Campaign("c", 7, round = 1, players = listOf(CampaignPlayer("Me", true, w), CampaignPlayer("AI", false, court)))
        val v = CampaignPhase.view(data, CampaignPhase.begin(c, listOf(0, 1), listOf(MatchReport(Outcome.LOSS, "x", w.models.map { it.id }, out = wretched), MatchReport(Outcome.WIN, "Mine", emptyList()))), CampaignPhase.Dice { ScriptedRng(List(200) { 1 }) })
        assertTrue(v.now.players[0].warband.models.map { it.id }.containsAll(wretched))
    }

    @Test fun `30 Pieces of Silver are played only by who can pay - Rulebook p47`() {
        val w = band("Heretic Legions", "infernal-noble").let { x -> x.copy(models = x.models.mapIndexed { i, y -> if (i == 0) y.copy(skills = listOf("30-pieces-of-silver")) else y }) }
        assertTrue(w.toWarband(data).modelIds.any { "30-pieces" in it }); assertTrue(w.copy(strongbox = 29).toWarband(data).modelIds.none { "30-pieces" in it })
    }
}
