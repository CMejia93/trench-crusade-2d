package tc.engine.campaign

import tc.engine.dice.ScriptedRng
import tc.engine.roster.Templates
import tc.engine.sim.TestShared
import kotlin.test.*

/** BUILD-1 C3: the Trauma, Promotions & Experience and Reinforcements Steps (Rulebook pp.52-58), on scripted dice. */
class CampaignPhaseTest {
    private val data = TestShared.data
    private fun band(id: String, patron: String? = null) = campaignWarband(data, Templates.all(data).first { it.id == id }.roster(), patron)
    private val mine = band(Templates.all(data).first { it.category == 700 && it.faction == "New Antioch" && it.variant == null }.id).copy(name = "Mine", strongbox = 100)
    private val theirs = band(Templates.all(data).first { it.category == 700 && it.faction == "Sultanate" && it.variant == null }.id).copy(name = "Theirs", strongbox = 50)
    private val elite = mine.models.first { it.isElite(data, null) }
    private val troop = mine.models.first { !it.isElite(data, null) && "UNPROMOTABLE" !in it.def(data, null).keywords }

    private fun campaign(w: CampaignWarband = mine, round: Int = 1) = Campaign("c", 7, round = round, players = listOf(CampaignPlayer("Me", true, w), CampaignPlayer("AI", false, theirs)))
    private fun report(w: CampaignWarband = mine, out: List<Int> = emptyList(), deeds: List<DeedDone> = emptyList(), outcome: Outcome = Outcome.WIN) =
        MatchReport(outcome, "Theirs", w.models.map { it.id }, out = out, standing = w.models.map { it.id } - out.toSet(), deeds = deeds)
    private val quiet = MatchReport(Outcome.LOSS, "Mine", emptyList())
    private fun begun(w: CampaignWarband = mine, r: MatchReport = report(w), other: MatchReport = quiet) = CampaignPhase.begin(campaign(w), listOf(0, 1), listOf(r, other))
    /** The dice of the test, read on from where the campaign stands. */
    private fun dice(vararg d: Int) = CampaignPhase.Dice { c -> ScriptedRng(d.toList().drop(c.rolls.toInt())) }

    /** The dice, then the first question after the Trauma Step of [mine]; the answers of [given] come first. */
    private fun play(c: Campaign, d: CampaignPhase.Dice, vararg given: String): PhaseView {
        var v = CampaignPhase.view(data, c, d)
        for (a in given) v = CampaignPhase.answer(data, v.campaign, a, d)
        return v
    }
    private fun PhaseView.me() = now.players[0].warband
    private fun PhaseView.keys() = notes.map { it.key.removePrefix("campaign.note.") }
    private fun hurt(vararg d: Int, m: CampaignModel = elite, w: CampaignWarband = mine) = play(begun(w, report(w, out = listOf(m.id))), dice(*d, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1))

    @Test fun `the game counts first - Rulebook pp50 and 52`() {
        val v = play(begun(r = report(deeds = listOf(DeedDone("Giant Slayer", elite.id), DeedDone(MatchReport.VICTORY))).copy(ducats = 15)), dice())
        assertEquals(15, v.now.players[0].cvp); assertEquals(7, v.now.players[1].cvp); assertEquals(1, v.now.players[0].played)
        assertEquals(mine.glory + 2, v.me().glory); assertEquals(115, v.me().strongbox)
    }

    @Test fun `Dragon Slayer brings 2 Glory Points - Rulebook p88`() {
        val v = play(begun(r = report(deeds = listOf(DeedDone("Dragon Slayer", elite.id), DeedDone("The Other Dragon", elite.id)))), dice())
        assertEquals(mine.glory + 3, v.me().glory)
    }

    @Test fun `kit used up is gone and a tortured model leaves its kit - Rulebook pp24 and 67`() {
        val m = mine.models.first { it.kit.size > 1 }
        val v = play(begun(r = report().copy(used = mapOf(m.id to listOf(m.kit[0].id)))), dice())
        assertEquals(m.kit.drop(1), v.me().models.first { it.id == m.id }.kit)
        val t = play(begun(r = report().copy(tortured = listOf(m.id))), dice())
        assertEquals(m.kit.filter { !it.bound }, t.me().arsenal); assertNull(t.me().models.firstOrNull { it.id == m.id })
        val g = play(begun(r = report().copy(gone = listOf(m.id))), dice())
        assertEquals(emptyList(), g.me().arsenal); assertNull(g.me().models.firstOrNull { it.id == m.id })
    }

    @Test fun `a Troop dies on 1 and 2 - Rulebook p53`() {
        for (d in 1..6) assertEquals(d > 2, hurt(d, m = troop).me().models.any { it.id == troop.id }, "$d")
    }

    @Test fun `every row of the Trauma Table - Rulebook p54`() {
        val seen = HashSet<String>()
        for (a in 1..6) for (b in 1..6) {
            val roll = "$a$b"
            if (roll == "12" || roll == "65") continue   // the ransom and Bitter Lessons ask or roll more: below
            val v = hurt(a, b)
            val m = v.me().models.firstOrNull { it.id == elite.id }
            val row = CampaignTables.all.trauma[roll]
            if (row != null) seen += row
            when (row) {
                null -> { assertEquals(elite, m!!.copy(xp = 0), roll); assertTrue(a in 4..6) }
                "dead" -> { assertNull(m); assertEquals(emptyList(), v.me().arsenal) }
                "robbed" -> { assertTrue(m!!.kit.all { "INNATE" in (data.weapons[it.id]?.tags ?: data.rules[it.id]!!.tags) }); assertEquals(0, m.scars) }
                "injury-hardened", "injury-prominent-scar" -> { assertEquals(listOf(row), m!!.injuries); assertEquals(0, m.scars) }
                else -> { assertEquals(1, m!!.injuries.size, roll); assertTrue(m.injuries[0].startsWith(row), roll); assertEquals(1, m.scars, roll); assertEquals(roll == "35", m.sitsOut, roll) }
            }
        }
        assertEquals(CampaignTables.all.trauma.values.toSet() - "captured" - "bitter-lessons", seen)
    }

    @Test fun `a foe is written down and counts only against that warband - Rulebook p54`() {
        for (d in listOf(intArrayOf(2, 4) to "injury-dark-memory", intArrayOf(6, 6) to "injury-prominent-scar")) {
            val m = hurt(*d.first).me().models.first { it.id == elite.id }
            assertEquals(listOf("Theirs"), m.foes[d.second])
            assertTrue(d.second in m.key(data, "Theirs")); assertFalse(d.second in m.key(data, "Others")); assertFalse(d.second in m.key(data))
        }
    }

    @Test fun `the same Injury twice is rolled again but a second lost eye blinds - Rulebook pp53 and 54`() {
        fun with(i: String) = elite.copy(injuries = listOf(i), scars = 1).let { e -> e to mine.copy(models = mine.models.map { if (it.id == e.id) e else it }) }
        val (a, wa) = with("injury-chest-wound")
        hurt(1, 6, 2, 1, m = a, w = wa).let { v -> assertEquals(listOf("injury-chest-wound", "injury-insomniac"), v.me().models.first { it.id == a.id }.injuries); assertTrue("again" in v.keys()) }
        val (b, wb) = with("injury-lost-an-eye")
        hurt(1, 5, m = b, w = wb).let { v -> assertNull(v.me().models.firstOrNull { it.id == b.id }); assertEquals(emptyList(), v.me().arsenal) }
    }

    @Test fun `the third Battle Scar sends the model home and its kit to the Arsenal - Rulebook p53`() {
        val e = elite.copy(scars = 2); val w = mine.copy(models = mine.models.map { if (it.id == e.id) e else it })
        val v = hurt(1, 6, m = e, w = w)
        assertNull(v.me().models.firstOrNull { it.id == e.id }); assertEquals(e.kit.filter { !it.bound }, v.me().arsenal)
        val lucky = e.copy(skills = listOf("war-luck")); val wl = mine.copy(models = mine.models.map { if (it.id == e.id) lucky else it })
        assertEquals(3, hurt(1, 6, m = lucky, w = wl).me().models.first { it.id == e.id }.scars)
    }

    @Test fun `Tis But a Scratch rolls again once - Rulebook p57`() {
        val e = elite.copy(skills = listOf("tis-but-a-scratch")); val w = mine.copy(models = mine.models.map { if (it.id == e.id) e else it })
        val d = dice(1, 1, 4, 4, 1, 1, 1, 1)
        val v = play(begun(w, report(w, out = listOf(e.id))), d)
        assertEquals(Ask.TRAUMA_REROLL, v.prompt!!.ask)
        assertNotNull(play(v.campaign, d, "yes").me().models.firstOrNull { it.id == e.id })
        assertNull(play(v.campaign, d, "no").me().models.firstOrNull { it.id == e.id })
    }

    @Test fun `a captured model is ransomed or executed - Rulebook p54`() {
        val rich = mine.copy(strongbox = 500)
        val price = (elite.value + 30 * elite.valueGlory) / 2
        val d = dice(1, 2, *IntArray(12) { 1 })
        val c = begun(rich, report(rich, out = listOf(elite.id)))
        val v = play(c, d)
        assertEquals(Ask.RANSOM_ASK, v.prompt!!.ask); assertEquals(1, v.prompt!!.player)
        val asked = play(c, d, "yes")
        assertEquals(Ask.RANSOM_PAY, asked.prompt!!.ask); assertEquals(0, asked.prompt!!.player)
        val paid = play(c, d, "yes", "yes")
        assertEquals(500 - price, paid.me().strongbox); assertEquals(50 + price, paid.now.players[1].warband.strongbox); assertEquals(0, paid.me().models.first { it.id == elite.id }.scars)
        for (no in listOf(listOf("no"), listOf("yes", "no"))) play(c, d, *no.toTypedArray()).let { assertNull(it.me().models.firstOrNull { m -> m.id == elite.id }); assertEquals(500, it.me().strongbox) }
        val poor = mine.copy(strongbox = 5)
        assertTrue("executed_poor" in play(begun(poor, report(poor, out = listOf(elite.id))), d).keys())
    }

    @Test fun `Muscle Damage loses HEAVY kit and a Lost Arm puts down what two hands held - Rulebook p54`() {
        val heavy = Item(900, "machine-gun", paidDucats = 50); val two = Item(901, "great-sword-axe", paidDucats = 20)
        fun with(i: Item) = elite.copy(kit = elite.kit.filter { tc.engine.roster.Loadout.handsNeeded(data, it.id) == 0 } + i).let { e -> e to mine.copy(models = mine.models.map { if (it.id == e.id) e else it }) }
        assertTrue("HEAVY" in data.weapons.getValue(heavy.id).tags)
        val (a, wa) = with(heavy)
        hurt(3, 4, m = a, w = wa).let { v -> assertFalse(v.me().models.first { it.id == a.id }.kit.any { it.id == heavy.id }); assertEquals(emptyList(), v.me().arsenal) }
        val (b, wb) = with(two)
        hurt(2, 6, m = b, w = wb).let { v -> assertFalse(v.me().models.first { it.id == b.id }.kit.any { it.id == two.id }); assertEquals(listOf(two), v.me().arsenal) }
    }

    // ---------- Promotions & Experience ----------
    @Test fun `Promotion Dice are spread evenly and a 6 promotes - Rulebook p55`() {
        val few = mine.copy(models = listOf(elite, troop, troop.copy(id = 998)))
        val deeds = List(4) { DeedDone("Deed $it", troop.id) }
        val d = dice(2, 6, 3, 3, *IntArray(20) { 1 })
        val v = play(begun(few, report(few, deeds = deeds)), d)
        assertEquals(Ask.PROMOTION_DIE, v.prompt!!.ask)
        val two = play(v.campaign, d, "${troop.id}", "${troop.id}")
        assertEquals(listOf("998", "no"), two.prompt!!.options.map { it.id }, "no third die before the other has two")
        val all = play(v.campaign, d, "${troop.id}", "${troop.id}", "998", "998", "${troop.id}")
        val up = all.me().models.first { it.id == troop.id }
        assertTrue(up.promoted); assertTrue(up.isElite(data, null)); assertEquals(2, all.me().models.first { it.id == 998 }.promotionFails)
        // the promoted one did the deeds: 2 Experience Points, and its first Advancement Roll
        assertEquals(Ask.TABLE, all.prompt!!.ask); assertEquals(troop.id, all.prompt!!.model)
    }

    @Test fun `the sixth die always promotes and six ELITE models stop the step - Rulebook p55`() {
        val t = troop.copy(promotionFails = 5); val w = mine.copy(models = listOf(elite, t))
        assertTrue(play(begun(w, report(w)), dice(1)).me().models.first { it.id == t.id }.promoted)
        val full = mine.copy(models = (1..6).map { elite.copy(id = 900 + it) } + troop)
        assertFalse("pool" in play(begun(full, report(full)), dice()).keys())
        val seven = full.copy(models = full.models.map { if (it.id == 901) it.copy(skills = listOf("bad-company")) else it })
        assertTrue("pool" in play(begun(seven, report(seven)), dice(1)).keys())
    }

    @Test fun `Experience for playing and for deeds - Rulebook p55`() {
        val other = elite.copy(id = 950); val home = elite.copy(id = 951)
        val w = mine.copy(models = listOf(elite, other, home))
        val r = report(w, deeds = listOf(DeedDone("A", elite.id), DeedDone("B", elite.id))).copy(force = listOf(elite.id, other.id))
        val v = play(begun(w, r), dice(1, 1, 1, 1, 1))
        // the first ones to advance ask at once
        assertEquals(Ask.TABLE, v.prompt!!.ask); assertEquals(elite.id, v.prompt!!.model)
        assertEquals(2, v.me().models.first { it.id == elite.id }.xp)
        val done = play(v.campaign, dice(3, 3, 3, 4, 1, 1), "melee", "ranged", "relentless-charge")
        assertEquals(listOf(2, 1, 0), done.me().models.map { it.xp })
        assertEquals(listOf("relentless-charge"), done.me().models.first().skills)
    }

    @Test fun `a Skill the model has gives the next one down and then up - Rulebook p55`() {
        val e = elite.copy(xp = 1, skills = listOf("melee-proficiency", "relentless-charge")); val w = mine.copy(models = listOf(e))
        val v = play(begun(w, report(w)), dice(3, 4, 1, 1), "melee", "ranged")
        assertEquals(listOf("close-quarters-combat", "hunter"), v.prompt!!.options.map { it.id }, "7 falls to 5; a Patron Skill with no Patron rises to 3")
    }

    @Test fun `a Head Wound stops Experience until a Promotion Dice rolls a 6 - Rulebook p54`() {
        val e = elite.copy(xp = 1, injuries = listOf("injury-head-wound"), scars = 1); val w = mine.copy(models = listOf(e))
        play(begun(w, report(w)), dice(3)).me().models.single().let { assertEquals(1, it.xp); assertEquals(1, it.promotionFails); assertFalse(it.promoted) }
        val v = play(begun(w, report(w)), dice(6, 1, 1, 1, 1))
        assertEquals(2, v.me().models.single().xp); assertEquals(1, v.me().models.single().scars)
    }

    @Test fun `every Skill of the four tables can be learned - Rulebook pp56 and 57`() {
        for ((t, rows) in CampaignTables.all.skills) for (n in 3..11) {
            val e = elite.copy(xp = 1); val w = mine.copy(models = listOf(e))
            val a = maxOf(1, n - 6)
            val second = CampaignTables.all.skills.keys.first { it != t }
            var v = play(begun(w, report(w)), dice(a, n - a, 1, 2, 1, 1, 1, 1), t, second)
            v = CampaignPhase.answer(data, v.campaign, rows[n - 2], dice(a, n - a, 1, 2, 1, 1, 1, 1))
            if (v.prompt?.ask == Ask.EXPERTISE) v = CampaignPhase.answer(data, v.campaign, "DASH", dice(a, n - a, 1, 2, 1, 1, 1, 1))
            assertEquals(listOf(rows[n - 2]), v.me().models.single().skills)
        }
    }

    // ---------- Reinforcements ----------
    @Test fun `Reinforcements empty the Strongbox and the Arsenal and fill up to the next Threshold - Rulebook p58`() {
        val w = mine.copy(models = mine.models.take(3), arsenal = listOf(Item(990, "shovel", paidDucats = 5)))
        val c = begun(w, report(w))
        var v = play(c, CampaignPhase.SEEDED)
        while (v.prompt!!.ask != Ask.REINFORCE) v = CampaignPhase.answer(data, v.campaign, v.prompt!!.options.first().id)
        val before = v.me()
        val yes = CampaignPhase.answer(data, v.campaign, "yes")
        assertEquals(emptyList(), yes.me().arsenal); assertEquals(800 - before.models.sumOf { it.value }, yes.me().strongbox)
        assertTrue(0 in yes.campaign.phase!!.reinforced)
        assertEquals(before, CampaignPhase.answer(data, v.campaign, "no").me())
    }

    // ---------- the save ----------
    @Test fun `saved and opened again at every question the phase is the same - Rulebook p52`() {
        for (seed in 1L..12L) {
            val r = report(out = mine.models.filterIndexed { i, _ -> i % 2 == 0 }.map { it.id }, deeds = listOf(DeedDone("A", elite.id), DeedDone(MatchReport.VICTORY)))
            val c = CampaignPhase.begin(campaign().copy(seed = seed), listOf(0, 1), listOf(r, MatchReport(Outcome.LOSS, "Mine", theirs.models.map { it.id }, out = theirs.models.map { it.id })))
            var a = CampaignPhase.view(data, c); var b = CampaignPhase.view(data, c); var asked = 0
            while (a.prompt != null) {
                val pick = a.prompt!!.options[(seed + asked).toInt() % a.prompt!!.options.size].id
                a = CampaignPhase.answer(data, a.campaign, pick)
                b = CampaignPhase.answer(data, Campaigns.fromJson(Campaigns.toJson(b.campaign))!!, pick)
                assertEquals(a.now, b.now); assertEquals(a.prompt, b.prompt); assertEquals(a.notes, b.notes)
                assertTrue(++asked < 200)
            }
            a.notes.forEach { n -> n.text(data).let { t -> assertFalse('{' in t || t.startsWith("campaign."), t) } }
            assertNull(CampaignPhase.end(a.campaign).phase)
        }
    }
}
