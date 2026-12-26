package tc.engine.campaign

import tc.engine.campaign.Quartermaster.Act
import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.Pos
import tc.engine.sim.Simulator
import tc.engine.sim.TestShared
import tc.engine.sim.moraleDice
import kotlin.test.*

/** BUILD-1 C5: Exploration, the Quartermaster and the Glory Items that act between games (Rulebook pp.58-75). */
class QuartermasterTest {
    private val data = TestShared.data
    private fun band(faction: String, variant: String? = null) = campaignWarband(data, Templates.all(data).first { it.category == 700 && it.faction == faction && it.variant == variant }.roster()).copy(name = "Mine")
    private val mine = band("New Antioch").copy(strongbox = 200)
    private val theirs = band("Sultanate").copy(name = "Theirs")
    private fun desk(w: CampaignWarband) = Quartermaster.Desk(w, 2)
    private fun CampaignWarband.item(id: String, bound: Boolean = false) = copy(arsenal = arsenal + Item(nextId, id, free = true, bound = bound), nextId = nextId + 1)
    private fun run(w: CampaignWarband, a: Act) = Quartermaster.run(data, desk(w), a)
    private fun ok(w: CampaignWarband, a: Act) = run(w, a).let { r -> assertNotNull(r.desk, "$a: ${r.why}").band }
    private fun refused(w: CampaignWarband, a: Act) = assertNotNull(run(w, a).why, "$a")

    /** A campaign at the first step after Trauma, Promotions and Reinforcements of [w]: its Exploration, with [played] games behind it. */
    private fun exploring(w: CampaignWarband, played: Int = 1, won: Boolean = false, reinforced: Boolean = false): Campaign {
        val steps = CampaignPhase.steps(Phase(listOf(0, 1), emptyList()))
        return Campaign("c", 7, round = played, players = listOf(CampaignPlayer("Me", true, w, played = played), CampaignPlayer("AI", false, theirs)),
            phase = Phase(listOf(0, 1), listOf(MatchReport(if (won) Outcome.WIN else Outcome.LOSS, "Theirs", emptyList()), MatchReport(Outcome.LOSS, "Mine", emptyList())),
                at = steps.indexOf(Step.EXPLORATION to 0), reinforced = if (reinforced) listOf(0) else emptyList()))
    }
    private fun play(c: Campaign, dice: List<Int>, vararg given: String): PhaseView {
        val d = CampaignPhase.Dice { x -> ScriptedRng(dice.drop(x.rolls.toInt())) }
        var v = CampaignPhase.view(data, c, d)
        for (a in given) v = CampaignPhase.answer(data, v.campaign, a, d)
        return v
    }
    private fun PhaseView.me() = now.players[0].warband

    @Test fun `loot is ten times the roll and one die may be rolled again - Rulebook pp58-59`() {
        val v = play(exploring(mine), listOf(1, 1, 1, 5), "reroll-0")
        assertEquals(Ask.QUARTERMASTER, v.prompt!!.ask); assertEquals(270, v.me().strongbox)   // 5 + 1 + 1 = 7: nothing there
        assertEquals(emptyList(), v.me().journal)
        // a second die only for the winner, and never the same one
        assertTrue(play(exploring(mine), listOf(1, 1, 1, 5), "reroll-0").prompt!!.ask != Ask.EXPLORE)
        val won = play(exploring(mine, won = true), listOf(1, 1, 1, 5), "reroll-0").prompt!!.options.map { it.id }
        assertEquals(listOf("go", "reroll-1", "reroll-2"), won)
    }

    @Test fun `dice and tables by games played - Rulebook p58`() {
        assertEquals(listOf(3, 3, 4, 4, 4, 5, 5, 5, 5, 6, 6, 6), (1..12).map { Exploration.dice(it) })
        assertEquals(listOf("common", "rare"), play(exploring(mine, 3), emptyList()).prompt!!.options.map { it.id })
        assertEquals(listOf("rare", "legendary"), play(exploring(mine, 12), emptyList()).prompt!!.options.map { it.id })
    }

    @Test fun `exploration skills change the roll - Rulebook p59`() {
        val w = mine.copy(perks = listOf("explore-extra-dice", "explore-set-dice", "explore-duplicate", "explore-seek", "explore-circle-back", "explore-lucky", "explore-re-roll"))
        val v = play(exploring(w), listOf(1, 1, 1, 1, 6, 5), "set-0-6", "dup-0", "seek", "lucky-1", "yes", "again-2", "back")
        assertEquals(200 + 10 * (6 + 6 + 5 + 1 + 6), v.me().strongbox)   // set 6, 1 -> 6 by luck, 1 -> 5 re-rolled, 1, the copied 6
        assertEquals(1, Exploration.skills(data, mine.copy(models = mine.models.mapIndexed { i, m -> if (i == 0) m.copy(skills = listOf("scavenger")) else m }))[ExploreSkill.EXTRA])
    }

    @Test fun `a location is found once - Rulebook p59`() {
        val w = mine.copy(journal = listOf("trench-merchant"))
        val v = play(exploring(w), listOf(5, 5, 1), "go")
        assertEquals(310, v.me().strongbox); assertEquals(w.glory, v.me().glory); assertEquals(emptyList(), v.me().perks)
        assertEquals(1, play(exploring(mine), listOf(5, 5, 1), "go", "trade").me().perks.size)
    }

    @Test fun `reinforcements forgo the exploration - Rulebook p58`() {
        val v = play(exploring(mine, reinforced = true), emptyList())
        assertEquals(Ask.QUARTERMASTER, v.prompt!!.ask); assertEquals(200, v.me().strongbox)
    }

    @Test fun `every location can be found by every faction - Rulebook pp60-63`() {
        val all = Templates.all(data).filter { it.category == 700 }.distinctBy { it.faction to it.variant }.map { it to campaignWarband(data, it.roster()) }
        for ((t, w0) in all) for ((table, rows) in CampaignTables.all.locations) for ((n, loc) in rows) for (last in listOf(false, true)) {
            val played = when (table) { "common" -> 1; "rare" -> 7; else -> 12 }
            // the dice are turned to the roll with circle-back skills; every choice is the first or the last one offered
            val c = exploring(w0.copy(name = "Mine", strongbox = 0, glory = 12, perks = List(6) { "explore-circle-back" } + List(6) { "explore-seek" } + List(6) { "explore-set-dice" }), played)
            var v = CampaignPhase.view(data, c)
            var k = 0
            while (v.prompt!!.ask != Ask.QUARTERMASTER) {
                val q = v.prompt!!; assertTrue(k++ < 60, "$loc")
                val a = when (q.ask) {
                    Ask.EXPLORE_TABLE -> table
                    Ask.EXPLORE -> aim(q, n.toInt())
                    else -> if (last) q.options.last().id else q.options.first().id
                }
                v = CampaignPhase.answer(data, v.campaign, a)
            }
            val w = v.me(); val at = "${t.faction} ${t.variant} $loc $last"
            assertEquals(listOf(loc), w.journal, at)
            assertTrue(v.notes.none { "{" in it.text(data) }, at)
            val before = w0.problems(data, 1300).map { it.text }
            // a survivor comes without Battlekit, which some entries must have
            if (loc != "survivor") assertEquals(emptyList(), w.problems(data, 1300).map { it.text } - before.toSet(), at)
            assertEquals(w0.models.sumOf { it.value }, w.models.sumOf { it.value }, "found things count nothing: $at")
            w.toWarband(data).modelIds.forEach { data.model(it) }
        }
    }
    /** The answer that brings the roll nearer [n]. */
    private fun aim(q: CampaignPrompt, n: Int): String {
        val dice = Regex("\\(([0-9, ]+)\\)").find(q.text)!!.groupValues[1].split(", ").map { it.toInt() }
        val total = Regex("[0-9]+").find(q.text)!!.value.toInt()
        if (total == n) return "go"
        val best = q.options.map { it.id }.filter { it.startsWith("set-") }.minByOrNull { val (_, i, to) = it.split('-'); kotlin.math.abs(total - dice[i.toInt()] + to.toInt() - n) }
        if (best != null && kotlin.math.abs(total - n) > 6) return best
        return if (total > n) "back" else "seek"
    }

    @Test fun `hire buy sell and move - Rulebook pp63-64`() {
        val price = Quartermaster.hirePrice(data, mine, "yeoman")
        val w = ok(mine, Act.Hire("yeoman")); val new = w.models.last()
        assertEquals(price.ducats, new.value); assertEquals(200 - price.ducats, w.strongbox); assertEquals(mine.models.size + 1, w.models.size)
        assertNotNull(refused(mine.copy(strongbox = 10), Act.Hire("yeoman"))); refused(mine, Act.Hire("azeb")); refused(mine, Act.Hire("lieutenant"))
        // its own cheaper rifle never leaves it
        val rifle = new.kit.first { it.id == "bolt-action-rifle-yeoman" }; assertTrue(rifle.bound); refused(w, Act.Move(rifle.uid)); assertEquals(3, Quartermaster.sale(data, w, rifle).ducats)
        val helmet = ok(w, Act.Buy("combat-helmet")); val i = helmet.arsenal.last()
        assertEquals(5, i.paidDucats)
        val on = ok(helmet, Act.Move(i.uid, new.id)); assertTrue(on.models.last().kit.any { it.uid == i.uid }); assertEquals(new.value + 5, on.models.last().value)
        assertEquals(on.strongbox + 3, ok(on, Act.Sell(i.uid)).strongbox)   // half of 5, rounded up
        assertEquals(on.strongbox + 3, ok(mine.copy(strongbox = on.strongbox).item("combat-helmet"), Act.Sell(mine.nextId)).strongbox)   // found: half its Cost too
        refused(mine, Act.Buy("jezzail")); refused(mine, Act.Buy("combat-helmet@NA"))
    }

    @Test fun `limits count the Arsenal - Rulebook p63`() {
        val full = mine.copy(strongbox = 999, models = mine.models.map { m -> m.copy(kit = m.kit.filter { it.id != "sniper-rifle" }) }).let { w -> (1..3).fold(w) { a, _ -> ok(a, Act.Buy("sniper-rifle")) } }
        refused(full, Act.Buy("sniper-rifle"))
        // Privileged Access (Battlefield Title, p68)
        val titled = full.item("battlefield-title"); val uid = titled.arsenal.last().uid
        refused(titled, Act.Title(uid, "combat-helmet"))
        val raised = ok(titled, Act.Title(uid, "sniper-rifle")); ok(raised, Act.Buy("sniper-rifle")); refused(raised, Act.Title(uid, "sniper-rifle"))
        ok(ok(raised, Act.Sell(uid)), Act.Buy("sniper-rifle"))   // the increase remains without it
    }

    @Test fun `glory items need a discovery - Rulebook p64`() {
        val rich = mine.copy(glory = 20)
        refused(rich, Act.Buy("smokescreen"))
        val w = ok(rich.copy(perks = listOf("glory-5")), Act.Buy("smokescreen")); assertEquals(16, w.glory); refused(w, Act.Buy("smokescreen"))
        refused(rich.copy(perks = listOf("glory-5")), Act.Buy("ducal-winged-armour"))
        val gift = ok(mine.copy(glory = 0, perks = listOf(GIFT)), Act.Buy("ducal-winged-armour", gift = true)); assertEquals(emptyList(), gift.perks); assertTrue(gift.arsenal.last().free)
        val golem = mine.item("salvage-golem"); refused(golem, Act.Move(golem.arsenal.last().uid, golem.models[0].id))
    }

    @Test fun `retiring needs two scars and healing takes one away - Rulebook pp61-63`() {
        val m = mine.models.first { it.isElite(data, null) }
        fun scarred(n: Int) = mine.copy(models = mine.models.map { if (it.id == m.id) it.copy(scars = n, injuries = listOf("injury-leg-wound", "injury-hardened")) else it })
        refused(scarred(1), Act.Retire(m.id))
        val gone = ok(scarred(2), Act.Retire(m.id)); assertNull(gone.models.firstOrNull { it.id == m.id }); assertEquals(m.kit.filter { !it.bound }, gone.arsenal)
        val fluids = scarred(2).item("curative-fluids"); val healed = ok(fluids, Act.Heal(fluids.arsenal.last().uid, m.id)).models.first { it.id == m.id }
        assertEquals(1, healed.scars); assertEquals(2, healed.injuries.size)
        val machine = scarred(2).item("salvaged-resurrection-machine"); val uid = machine.arsenal.last().uid
        refused(machine, Act.Heal(uid, m.id, "injury-hardened")); assertEquals(listOf("injury-hardened"), ok(machine, Act.Heal(uid, m.id, "injury-leg-wound")).models.first { it.id == m.id }.injuries)
    }

    @Test fun `a Goetic Power costs one more glory for each model that learns - Court p6`() {
        val w = band("Court").copy(strongbox = 500, glory = 5)
        fun offers(b: CampaignWarband, m: CampaignModel) = Quartermaster.options(data, b, m.id, 2).filter { it.allowed && !it.has && tc.engine.roster.PowerClass.boughtGoetic(data, it.id) }.map { it.id }
        val m = w.models.first { offers(w, it).isNotEmpty() }
        val id = offers(w, m).first { Quartermaster.price(data, w, it).glory == 0 }
        val r = run(w, Act.Buy(id, m.id)); assertEquals(4, r.desk!!.band.glory, r.why); assertEquals(listOf(m.id), r.desk!!.taught)
        assertEquals(5, Quartermaster.run(data, desk(w).copy(hired = listOf(m.id)), Act.Buy(id, m.id)).desk!!.band.glory)
        assertTrue(r.desk!!.band.models.first { it.id == m.id }.upgrades.any { it.id == id && it.bound })
    }

    @Test fun `the fireteams change - Rulebook p64`() {
        val (a, b) = mine.models.filter { !it.isElite(data, null) }
        val clear = mine.models.fold(mine) { w, m -> Quartermaster.run(data, desk(w), Act.Team(m.id)).desk!!.band }
        val w = ok(ok(clear, Act.Team(a.id, "fireteam-a")), Act.Team(b.id, "fireteam-a"))
        assertEquals(2, w.models.count { "FIRETEAM" in it.def(data, null).keywords }); refused(w, Act.Team(w.models.first { it.id != a.id && it.id != b.id }.id, "fireteam-a"))
    }

    /** Buys, sells, hires and hands on at random: the warband stays legal and every ducat and ☼ is accounted for. */
    @Test fun `trading at random makes no ducat and breaks no rule`() {
        for ((n, t) in Templates.all(data).filter { it.category == 700 }.distinctBy { it.faction to it.variant }.withIndex()) {
            val rng = SeededRng(100L + n)
            var d = Quartermaster.Desk(campaignWarband(data, t.roster()).copy(strongbox = 400, glory = 12, perks = listOf("glory-8", FIRE_SHIELDS)), 3)
            val errors = d.band.problems(data, 900).map { it.text }
            var done = 0
            for (k in 1..60) {
                val w = d.band; val pieces = w.arsenal + w.models.flatMap { it.kit }
                fun <T> any(l: List<T>): T? = if (l.isEmpty()) null else l[rng.nextInt(l.size)]
                val a = when (rng.nextInt(6)) {
                    0 -> any(Quartermaster.entries(data, w))?.let { Act.Hire(it) }
                    1 -> any(Quartermaster.stock(data, w))?.let { Act.Buy(it) }
                    2 -> any(Quartermaster.stock(data, w))?.let { Act.Buy(it, any(w.models)!!.id) }
                    3 -> any(pieces)?.let { Act.Sell(it.uid) }
                    4 -> any(pieces)?.let { Act.Move(it.uid, any(w.models)!!.id) }
                    else -> any(pieces)?.let { Act.Move(it.uid) }
                } ?: continue
                assertEquals(a, Act.read(a.write()))
                val r = Quartermaster.run(data, d, a); val x = r.desk ?: continue
                done++
                fun worth(b: CampaignWarband) = Triple(b.strongbox + b.models.sumOf { it.value } + b.arsenal.sumOf { it.paidDucats }, b.glory + b.models.sumOf { it.valueGlory } + b.arsenal.sumOf { it.paidGlory }, 0)
                val (g0, y0) = worth(w); val (g1, y1) = worth(x.band); val at = "${t.name}: ${a.write()}"
                if (a is Act.Sell) { assertTrue(g1 <= g0 && y1 <= y0, at) } else { assertEquals(g0, g1, at); assertEquals(y0, y1, at) }
                assertTrue(x.band.strongbox >= 0 && x.band.glory >= 0, at)
                assertEquals(emptyList(), x.band.problems(data, 900).map { it.text } - errors.toSet(), at)
                val ids = x.band.arsenal.map { it.uid } + x.band.models.flatMap { m -> (m.kit + m.upgrades).map { it.uid } + m.id }
                assertEquals(ids.size, ids.distinct().size, at)
                d = x
            }
            assertTrue(done > 8, "${t.name}: only $done acts were legal")
        }
    }

    @Test fun `acts are saved as they are done and the step ends with done`() {
        val c = play(exploring(mine), listOf(1, 1, 5), "go").campaign
        val d = CampaignPhase.Dice { x -> ScriptedRng(emptyList<Int>().drop(x.rolls.toInt().coerceAtMost(0))) }
        val (v, why) = CampaignPhase.act(data, c, Act.Hire("yeoman"), d); assertNull(why)
        val again = Campaigns.fromJson(Campaigns.toJson(v!!.campaign))!!
        assertEquals(v.campaign, again); assertEquals(1, again.phase!!.hired.size); assertTrue(v.notes.last().text(data).isNotEmpty())
        assertNotNull(CampaignPhase.act(data, again, Act.Hire("lieutenant"), d).second)
        val end = CampaignPhase.answer(data, again, CampaignPhase.DONE, d)
        assertTrue(end.campaign.phase!!.hired.isEmpty()); assertTrue(end.prompt == null || end.prompt!!.player == 1)
    }

    @Test fun `reinforcements buy for models only and lose the rest - Rulebook p58`() {
        val steps = CampaignPhase.steps(Phase(listOf(0, 1), emptyList()))
        val few = mine.copy(models = mine.models.take(3)); val c0 = exploring(few.item("shovel-kit")); val c = c0.copy(phase = c0.phase!!.copy(at = steps.indexOf(Step.REINFORCEMENTS to 0)))
        val v = CampaignPhase.answer(data, CampaignPhase.view(data, c).campaign, CampaignPhase.YES)
        assertEquals(Ask.RECRUIT, v.prompt!!.ask); assertEquals(Threshold.value(2) - few.models.sumOf { it.value }, v.me().strongbox); assertEquals(emptyList(), v.me().arsenal)
        assertNotNull(CampaignPhase.act(data, v.campaign, Act.Buy("combat-helmet")).second)
        val hired = CampaignPhase.act(data, v.campaign, Act.Hire("yeoman")).first!!
        val done = CampaignPhase.answer(data, hired.campaign, CampaignPhase.DONE)
        assertEquals(Ask.QUARTERMASTER, done.prompt!!.ask); assertEquals(0, done.me().strongbox); assertEquals(4, done.me().models.size)
    }

    // ---------- Glory Items between games ----------
    private fun after(w: CampaignWarband, r: MatchReport, dice: List<Int>, vararg given: String) =
        play(CampaignPhase.begin(Campaign("c", 7, players = listOf(CampaignPlayer("Me", true, w), CampaignPlayer("AI", false, theirs))), listOf(0, 1), listOf(r, MatchReport(Outcome.LOSS, "Mine", emptyList()))), dice, *given)
    private fun report(out: List<Int> = emptyList()) = MatchReport(Outcome.LOSS, "Theirs", mine.models.map { it.id }, out = out, standing = mine.models.map { it.id } - out.toSet())

    @Test fun `Knighthood Salvage Golem and Screaming Skull pay at the end of the game - Rulebook pp62 71 and 73`() {
        val m = mine.models.first { it.isElite(data, null) }
        val w = mine.copy(models = mine.models.map { if (it.id == m.id) it.copy(kit = it.kit + Item(900, "knighthood")) else it }).item("salvage-golem")
        val v = after(w, report().copy(glory = 1), List(20) { 4 })
        assertEquals(w.glory + 2, v.me().glory); assertEquals(w.strongbox + 20, v.me().strongbox)
        assertEquals(w.glory, after(w, report().copy(standing = emptyList()), List(20) { 4 }).me().glory)
    }

    @Test fun `the Resurrection Engine and the Field Hospital - Rulebook pp70 and 73`() {
        val m = mine.models.first { it.isElite(data, null) }
        val v = after(mine.item("resurrection-engine"), report(listOf(m.id)), listOf(1, 1) + List(20) { 1 }, "yes")
        assertTrue(v.me().models.any { it.id == m.id }); assertEquals(emptyList(), v.me().arsenal)
        val medic = mine.models.firstOrNull { it.base == "combat-medic" }?.let { mine } ?: ok(mine, Act.Hire("combat-medic"))
        val hurt = medic.copy(models = medic.models.map { if (it.id == m.id) it.copy(scars = 2) else it }).item("field-hospital")
        assertEquals(1, after(hurt, report(), listOf(3, 4) + List(20) { 1 }, "${m.id}").me().models.first { it.id == m.id }.scars)
        assertEquals(2, after(hurt, report(), listOf(3, 3) + List(20) { 1 }, "${m.id}").me().models.first { it.id == m.id }.scars)
        assertNull(after(hurt, report(), listOf(1, 1) + List(20) { 1 }, "${m.id}").me().models.firstOrNull { it.id == m.id })
    }

    // ---------- what is found, in the match ----------
    @Test fun `discoveries play - Rulebook pp60-63`() {
        val m = mine.models.first { it.isElite(data, null) }
        fun with(vararg id: String) = mine.copy(models = mine.models.map { if (it.id == m.id) it.copy(kit = it.kit + id.map { k -> Item(900 + k.length, k) }) else it })
        assertEquals(emptyList(), with("saintly-relic").problems(data) - mine.problems(data).toSet())
        val t = mine.models.first { !it.isElite(data, null) }
        assertTrue(mine.copy(models = mine.models.map { if (it.id == t.id) it.copy(kit = it.kit + Item(900, "saintly-relic")) else it }).problems(data).isNotEmpty())
        assertTrue(Rosters.validate(data, with("saintly-relic").toRoster(data)).any { "Saintly Relic" in it.text })
        fun def(w: CampaignWarband) = w.models.first { it.id == m.id }.def(data, null)
        assertTrue("STRONG" in def(with("lock-of-samsons-hair")).keywords); assertTrue("INFILTRATOR" in def(with("skull-relic")).keywords)
        val w = mine.copy(perks = listOf("moonshine", "indulgence", "explore-seek", "glory-5"))
        val keys = w.toWarband(data).modelIds; assertTrue(keys.all { "+moonshine" in it && "+indulgence" in it && "explore" !in it && "glory-5" !in it })
        fun dice(b: CampaignWarband) = Simulator.newGameUndeployed(data, TestShared.cache, b.toWarband(data), theirs.toWarband(data), true).let { g -> g.models.forEach { it.pos = Pos(it.id, it.side) }; g.moraleDice(0) }
        assertEquals(3, dice(w) - dice(mine)); assertEquals(2, dice(with("screaming-skull")) - dice(mine))
    }

    @Test fun `the Golem has the faction of its warband - Rulebook p61`() {
        for ((tag, word) in listOf("NA" to "NEW ANTIOCH", "HL" to "HERETIC", "COURT" to "THE COURT")) {
            val g = data.model("takwin-homunculus+${GameData.GOLEM}$tag+formula-human-hands")
            assertTrue(word in g.keywords && "GOLEM" in g.keywords && "UNPROMOTABLE" in g.keywords && "SULTANATE" !in g.keywords); assertEquals(GameData.ARMOURY_FACTION[tag], g.faction)
        }
        val golem = CampaignModel(mine.nextId, base = "takwin-homunculus", upgrades = listOf(Item(mine.nextId + 1, "formula-human-hands", free = true, bound = true)), gifts = listOf(GameData.GOLEM + "NA"))
        val w = mine.copy(models = mine.models + golem, nextId = mine.nextId + 2)
        assertEquals(emptyList(), w.problems(data) - mine.problems(data).toSet())
        ok(w, Act.Buy("sword-axe", golem.id)); refused(w, Act.Buy("combat-helmet", golem.id)); refused(w, Act.Buy("formula-two-heads", golem.id))
    }
}
