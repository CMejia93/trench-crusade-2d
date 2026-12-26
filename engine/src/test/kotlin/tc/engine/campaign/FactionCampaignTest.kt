package tc.engine.campaign

import tc.engine.campaign.Quartermaster.Act
import tc.engine.dice.ScriptedRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.TestShared
import kotlin.test.*

/** BUILD-1 C9: the campaign rules the faction books add (Quartermaster, Trauma, Promotions, Patrons). */
class FactionCampaignTest {
    private val data = TestShared.data
    private fun band(faction: String, variant: String? = null, has: String = "") = campaignWarband(data, Templates.all(data).first { t -> t.category == 700 && t.faction == faction && t.variant == variant && t.models.keys.any { has in it } }.roster()).copy(name = "Mine", strongbox = 300)
    /** Models by key as a campaign's, legal or not as a warband. */
    private fun models(vararg keys: String, variant: String? = null) = campaignWarband(data, Roster("Mine", keys.groupingBy { it }.eachCount(), variant = variant)).copy(strongbox = 300)
    private fun CampaignWarband.plus(vararg keys: String): CampaignWarband = keys.fold(this) { w, k ->
        val m = models(k, variant = w.variant).models.single(); var n = w.nextId
        w.copy(models = w.models + m.copy(kit = m.kit.map { it.copy(uid = n++) }, upgrades = m.upgrades.map { it.copy(uid = n++) }, id = n++), nextId = n)
    }
    private fun CampaignWarband.kit(id: String, at: Int = models.lastIndex) = copy(models = models.mapIndexed { i, m -> if (i == at) m.copy(kit = m.kit + Item(nextId, id, free = true)) else m }, nextId = nextId + 1)
    private fun CampaignWarband.edit(f: (CampaignModel) -> CampaignModel) = copy(models = models.dropLast(1) + f(models.last()))
    private fun desk(w: CampaignWarband, traded: Boolean = false) = Quartermaster.Desk(w, 2, traded = traded)
    private fun ok(w: CampaignWarband, a: Act) = Quartermaster.run(data, desk(w), a).let { assertNotNull(it.desk, "$a: ${it.why}") }.also { assertEquals(a, Act.read(a.write())) }
    private fun refused(w: CampaignWarband, a: Act, traded: Boolean = false) = assertNotNull(Quartermaster.run(data, desk(w, traded), a).why, "$a")
    private fun campaign(w: CampaignWarband, round: Int = 1) = Campaign("c", 7, round = round, players = listOf(CampaignPlayer("Me", true, w), CampaignPlayer("AI", false, band("Sultanate").copy(name = "Theirs"))))
    /** The Campaign Phase after a lost game in which [out] fell, on these dice, up to the first question after [given]. */
    private fun after(w: CampaignWarband, out: List<Int>, dice: List<Int>, vararg given: String, round: Int = 1, used: Map<Int, List<String>> = emptyMap()): PhaseView {
        val d = CampaignPhase.Dice { x -> ScriptedRng((dice + List(60) { 1 }).drop(x.rolls.toInt())) }
        var v = CampaignPhase.view(data, CampaignPhase.begin(campaign(w, round), listOf(0, 1), listOf(MatchReport(Outcome.LOSS, "Theirs", w.models.map { it.id }, out = out, used = used), MatchReport(Outcome.WIN, "Mine", emptyList()))), d)
        for (a in given) v = CampaignPhase.answer(data, v.campaign, a, d)
        return v
    }
    private val PhaseView.me get() = now.players[0].warband

    @Test fun `Patrons of the variants - New Antioch p18, Trench Pilgrims p15, Procession p41, Heretic Legions p16, Court p21`() {
        fun of(f: String, v: String?) = patronsFor(data, data.models.values.filter { it.faction == f }, v).map { it.id }.toSet()
        assertEquals(setOf("learned-saint"), of("New Antioch", "eire")); assertEquals(setOf("learned-saint"), of("Trench Pilgrims", "methodius")); assertEquals(setOf("bank-of-mammon"), of("Heretic Legions", "avarice"))
        assertEquals(of("Procession", null) + "temporal-lord", of("Procession", "lazarus")); assertEquals(of("Court", null) + "bank-of-mammon", of("Court", "greed")); assertFalse("bank-of-mammon" in of("Court", null))
    }

    @Test fun `a Papal States force plays 200 ducats smaller - New Antioch p16`() {
        val w = band("New Antioch", "papal"); assertEquals(500, w.threshold(1)); assertEquals(700, band("New Antioch").threshold(1))
        assertEquals(500 + w.models.sumOf { it.value } - w.models.sumOf { it.value }, campaignWarband(data, Templates.all(data).first { it.category == 700 && it.variant == "papal" }.roster()).let { it.strongbox + it.models.sumOf { m -> m.value } + it.arsenal.sumOf { i -> i.paidDucats } })
    }

    @Test fun `Chattel sells a Wretched for 25 and half its kit - Heretic Legions p11`() {
        val w = band("Heretic Legions").plus("legion-wretched+sword-axe"); val m = w.models.last()
        val d = ok(w, Act.Chattel(m.id)); assertEquals(300 + 25 + 2, d.band.strongbox); assertEquals(w.models.size - 1, d.band.models.size)
        refused(w, Act.Chattel(w.models.first().id))
    }

    @Test fun `the Mammonite Trade Network sells one piece at its full price in each step - Court p21`() {
        val w = band("Court", "greed").let { it.copy(arsenal = listOf(Item(900, "shotgun", paidDucats = data.itemCost("Court", "shotgun")), Item(901, "shotgun", paidDucats = data.itemCost("Court", "shotgun")))) }
        val d = ok(w, Act.Sell(900, full = true)); assertEquals(300 + data.itemCost("Court", "shotgun"), d.band.strongbox); assertTrue(d.traded)
        assertNotNull(Quartermaster.run(data, d, Act.Sell(901, full = true)).why); refused(band("Court").copy(arsenal = w.arsenal), Act.Sell(900, full = true))
    }

    @Test fun `a dead Pilgrim comes back as a Martyr Penitent - Trench Pilgrims p11`() {
        val w = band("Trench Pilgrims").plus("trench-pilgrim+sword-axe"); val m = w.models.last()
        val v = after(w, listOf(m.id), listOf(1)); assertEquals(listOf(m.id), v.me.fallen.map { it.id }); assertTrue(v.me.models.none { it.id == m.id })
        val b = ok(v.me, Act.Raise(m.id)).band; val back = b.models.last()
        assertEquals(255, b.strongbox); assertEquals(emptyList(), b.fallen); assertTrue("martyr-penitent" in back.def(data, null).abilities); assertTrue(back.kit.any { it.id == "sword-axe" }); assertEquals(45 + data.itemCost("Trench Pilgrims", "sword-axe"), back.value)
        refused(w, Act.Buy("martyr-penitent", m.id)); assertTrue(Quartermaster.options(data, w, m.id, 2).none { it.id == "martyr-penitent" })
        assertNull(Quartermaster.returns(data, b, back), "a Martyr Penitent stays dead"); assertNull(Quartermaster.returns(data, models("trench-pilgrim", variant = "methodius"), models("trench-pilgrim", variant = "methodius").models[0]), "Treasure in Heaven, p17")
    }

    @Test fun `a dead Homunculus is made again for half its cost - Sultanate p25`() {
        val w = band("Sultanate", "wisdom").plus("takwin-homunculus"); val m = w.models.last()
        val v = after(w, listOf(m.id), listOf(1)); val b = ok(v.me, Act.Raise(m.id)).band
        assertEquals(300 - (m.value + 1) / 2, b.strongbox); assertEquals(m.value, b.models.last().value)
        val elite = w.copy(models = w.models.dropLast(1), fallen = listOf(m.copy(promoted = true, scars = 1))); ok(elite, Act.Raise(m.id)).band.models.last().let { assertEquals(2 to 1, it.scars to it.owedXp) }
        refused(elite.copy(fallen = listOf(m.copy(promoted = true, scars = 2))), Act.Raise(m.id))
    }

    @Test fun `a Mamluk Faris changes its loadout - Mercenaries p12`() {
        val w = band("New Antioch").plus("mamluk-faris-antioch"); val m = w.models.last()
        assertEquals(setOf("mamluk-faris-antioch-polearm", "mamluk-faris-antioch-pistol"), Quartermaster.loadouts(data, w, m).toSet())
        val b = ok(w, Act.Loadout(m.id, "mamluk-faris-antioch-polearm")).band.models.last(); assertEquals(m.id, b.id); assertTrue("polearm" in b.def(data, null).weapons); assertEquals(m.value to m.valueGlory, b.value to b.valueGlory)
        assertEquals(emptyList(), Quartermaster.loadouts(data, w, w.models.first()))
    }

    @Test fun `Naval Raiders buy Tormentor Chains, two at most - Naval Raiders p13`() {
        val w = band("Heretic Naval Raiders").copy(glory = 20, perks = listOf(GLORY_CAP + "5"))
        val two = ok(ok(w, Act.Buy("tormentor-chain")).band, Act.Buy("tormentor-chain")).band; assertEquals(14, two.glory); refused(two, Act.Buy("tormentor-chain"))
    }

    @Test fun `a promotion breaks no rule of what the model already had - Naval Raiders p11, Mercenaries p5`() {
        val w = band("Heretic Naval Raiders").plus("heretic-raider+unseen-advance"); val m = w.models.last()
        val up = w.edit { it.copy(promoted = true, skills = listOf("dodge")) }
        assertEquals(emptySet(), up.problems(data, 2000).map { it.text }.toSet() - w.problems(data, 2000).map { it.text }.toSet())
        val plain = w.edit { it.copy(promoted = true, upgrades = emptyList()) }; refused(plain, Act.Buy("unseen-advance", m.id)); assertTrue(Quartermaster.options(data, plain, m.id, 2).none { it.id == "unseen-advance" })
        val c = band("Court"); val guard = Quartermaster.entries(data, c).first { it.startsWith("scripture-guardian") }; val g = c.plus(guard)
        assertEquals(emptySet(), g.edit { it.copy(promoted = true, skills = listOf("dodge", "hunter")) }.problems(data, 2000).map { it.text }.toSet() - g.problems(data, 2000).map { it.text }.toSet())
    }

    @Test fun `a model has a piece of Battlekit that is no Weapon once - Rulebook p64`() {
        val w = band("Court").copy(glory = 20, perks = listOf(GLORY_CAP + "5")).let { b -> b.copy(models = b.models.map { m -> m.copy(kit = m.kit.filter { it.id != "trench-companion" }) }) }
        val id = w.models.first { m -> Quartermaster.options(data, w, m.id, 2).any { it.id == "trench-companion" && it.allowed } }.id
        val one = ok(w, Act.Buy("trench-companion", id)).band; refused(one, Act.Buy("trench-companion", id))
        refused(one.copy(arsenal = listOf(Item(900, "trench-companion"))), Act.Move(900, id))
    }

    @Test fun `the weapon of a Knight of the Rotten Cross stays with it - Black Grail p11`() {
        val w = band("Black Grail").plus("plague-knight+knight-rotten-cross+pistol@NA"); val i = w.models.last().kit.first { it.id == "pistol" }
        refused(w, Act.Sell(i.uid)); refused(w, Act.Move(i.uid))
    }

    @Test fun `a Sniper Priest does not mind a Lost Eye - New Antioch p9`() {
        val row = CampaignTables.all.trauma.entries.first { it.value == "injury-lost-an-eye" }.key.map { it.digitToInt() }
        val w = band("New Antioch").plus("sniper-priest"); val id = w.models.last().id
        assertEquals(emptyList(), after(w, listOf(id), row).me.models.first { it.id == id }.injuries)
        val other = band("New Antioch"); val lt = other.models.first { it.isElite(data, null) && it.base != "sniper-priest" }.id; assertEquals(listOf("injury-lost-an-eye"), after(other, listOf(lt), row).me.models.first { it.id == lt }.injuries)
    }

    @Test fun `Esau's Bargain forgets a Skill for a Full Recovery and doubles the Experience - Court p23`() {
        val w = band("Court", "greed").let { b -> val i = b.models.indexOfFirst { it.isElite(data, "greed") }; b.kit("esaus-bargain", i).let { x -> x.copy(models = listOf(x.models[i].copy(skills = listOf("dodge"))) + x.models.filterIndexed { k, _ -> k != i }) } }
        val id = w.models[0].id; val dead = CampaignTables.all.trauma.entries.first { it.value == "dead" }.key.map { it.digitToInt() }
        val q = after(w, listOf(id), dead); assertEquals(Ask.BARGAIN, q.prompt!!.ask)
        val v = after(w, listOf(id), dead, "dodge"); assertEquals(emptyList(), v.me.models.first { it.id == id }.skills)
        var x = v; while (x.prompt?.ask == Ask.PROMOTION_DIE) x = CampaignPhase.answer(data, x.campaign, CampaignPhase.NO, CampaignPhase.Dice { c -> ScriptedRng((dead + List(80) { 1 }).drop(c.rolls.toInt())) })
        assertEquals(2, x.me.models.first { it.id == id }.xp)
    }

    @Test fun `Iscariot's Rope saves its bearer - Court p42`() {
        val w = band("Court", "sloth").let { b -> b.kit("iscariots-rope", b.models.indexOfFirst { it.isElite(data, "sloth") }) }; val m = w.models.first { it.kit.any { i -> i.id == "iscariots-rope" } }
        val v = after(w, listOf(m.id), listOf(1), used = mapOf(m.id to listOf("iscariots-rope"))); assertTrue(v.me.models.first { it.id == m.id }.let { it.scars == 0 && it.kit.none { i -> i.id == "iscariots-rope" } })
    }

    @Test fun `a Castigator of the Cavalcade bears one more scar - Trench Pilgrims p14`() {
        val row = CampaignTables.all.trauma.entries.first { it.value == "injury-chest-wound" }.key.map { it.digitToInt() }
        fun left(v: String?): Boolean { val w = models("war-prophet", "castigator", "trench-pilgrim", variant = v).let { b -> b.copy(models = b.models.map { if (it.base == "castigator") it.copy(scars = 2) else it }) }; val id = w.models.first { it.base == "castigator" }.id; return after(w, listOf(id), row).me.models.any { it.id == id } }
        assertTrue(left("cavalcade")); assertFalse(left(null))
    }

    @Test fun `a Hallowed Anchorite can be promoted - Trench Pilgrims p17`() {
        val w = band("Trench Pilgrims", "methodius").plus("anchorite-shrine+hallowed-anchorite"); val id = w.models.last().id
        assertTrue(after(w, emptyList(), emptyList()).prompt!!.options.any { it.id == "$id" }); assertTrue(after(band("Trench Pilgrims", "methodius").plus("anchorite-shrine"), emptyList(), emptyList()).prompt!!.options.none { it.id == "$id" })
    }

    @Test fun `Curse on Creation turns six Thralls into a second Amalgam - Black Grail p16`() {
        val w = band("Black Grail").let { b -> b.copy(models = b.models.filter { it.base != "amalgam" && it.base != "grail-thrall" }) }.plus("amalgam", *Array(7) { "grail-thrall" })
        fun ask(round: Int): PhaseView { var v = after(w, emptyList(), emptyList(), round = round); while (v.prompt?.ask != Ask.CURSE && v.prompt?.ask in setOf(Ask.PROMOTION_DIE, Ask.TABLE, Ask.SKILL, Ask.DEED_XP)) v = CampaignPhase.answer(data, v.campaign, v.prompt!!.options.last().id); return v }
        assertNotEquals(Ask.CURSE, ask(3).prompt?.ask)
        val b = CampaignPhase.answer(data, ask(4).also { assertEquals(Ask.CURSE, it.prompt?.ask) }.campaign, CampaignPhase.YES).me
        assertEquals(2 to 1, b.models.count { it.base == "amalgam" } to b.models.count { it.base == "grail-thrall" }); assertTrue(b.problems(data, 1000).none { "Amalgam" in it.text }, "${b.problems(data, 1000)}")
        assertTrue(Rosters.validate(data, b.toRoster(data, 1000)).any { "Amalgam" in it.text }, "in a single game the limit is 1")
    }

    @Test fun `the Desecrated Saint of Gluttony seeks - Court p32`() {
        assertEquals(1, Exploration.skills(data, models("desecrated-saint", variant = "gluttony"))[ExploreSkill.SEEK]); assertNull(Exploration.skills(data, models("desecrated-saint"))[ExploreSkill.SEEK])
    }

    @Test fun `a borrowed piece may be bought again when it is lost - Sultanate p23, Heretic Legions p16`() {
        for ((f, v) in listOf("Sultanate" to "wisdom", "Heretic Legions" to "avarice")) {
            val w = band(f, v).let { b -> b.copy(models = b.models.map { m -> m.copy(kit = m.kit.filter { it.source == null }) }) }
            val found = w.models.firstNotNullOfOrNull { m -> Quartermaster.options(data, w, m.id, 2).firstOrNull { it.allowed && "@NA" in it.id }?.let { m.id to it.id } }
            val (id, what) = assertNotNull(found, v); ok(w, Act.Buy(what, id))
        }
    }
}
