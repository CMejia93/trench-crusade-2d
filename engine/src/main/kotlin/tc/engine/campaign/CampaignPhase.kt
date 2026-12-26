package tc.engine.campaign

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.i18n.NameKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.roster.Loadout

/** The steps of a Campaign Phase (Rulebook p.52); the Roster Step is what the app does by itself. */
@Serializable enum class Step { TRAUMA, PROMOTIONS, REINFORCEMENTS, EXPLORATION, QUARTERMASTER }

/** The Campaign Phase after a game between two warbands, as it is saved. */
@Serializable
data class Phase(
    /** The two players of the game (indices of [Campaign.players]). */
    val pair: List<Int>,
    /** What the game did to each. */
    val reports: List<MatchReport>,
    /** The step being done, in [CampaignPhase.steps]. */
    val at: Int = 0,
    /** The answers given so far in this step: opened again, the step is played with them from its start and stops where it stood. */
    val answers: List<String> = emptyList(),
    /** What the finished steps did. */
    val notes: List<PhaseNote> = emptyList(),
    /** Players who called for Reinforcements: they do not explore (Rulebook p.58). */
    val reinforced: List<Int> = emptyList(),
)

/** One line of what happened. [args] with `@` before the value name a rule by its id, so that the line can be read in either language later. */
@Serializable
data class PhaseNote(val step: Step, val player: Int, val key: String, val args: Map<String, String> = emptyMap(), val dice: List<Int> = emptyList(), val model: Int? = null) {
    fun text(data: GameData): String = Tr.t(key, *args.map { (k, v) -> k to if (v.startsWith("@")) shownRule(data, v.drop(1)) else v }.toTypedArray())
}

/** The name of a rule, a weapon or a piece of kit in the player's language. */
fun shownRule(data: GameData, id: String): String = data.weapons[id]?.let { Names.show(NameKind.WEAPON, id, it.name) } ?: data.rules[id]?.let { Names.show(NameKind.RULE, id, it.name) } ?: id

enum class Ask { RANSOM_ASK, RANSOM_PAY, TRAUMA_REROLL, PROMOTION_DIE, TABLE, SKILL, EXPERTISE, DEED_XP, WAR_STORIES, REINFORCE }

/** A choice the campaign waits for. [player] answers it with the id of one of [options] ([CampaignPhase.answer]). */
data class CampaignPrompt(val ask: Ask, val player: Int, val text: String, val options: List<Option>, val model: Int? = null) {
    data class Option(val id: String, val text: String)
}

/** Where a Campaign Phase stands. [campaign]: what is saved. [now]: the same with the unfinished step as far as it has gone, to show. [prompt] null: the phase is over. */
class PhaseView(val campaign: Campaign, val now: Campaign, val prompt: CampaignPrompt?, val notes: List<PhaseNote>)

/**
 * The Campaign Phase (Rulebook pp.52-64) as a state machine that asks one [CampaignPrompt] at a time. Each step is written as plain code that asks when it must;
 * a step not finished is played again from its start with the answers given, on the same dice, so it can be saved at any prompt and nothing can be rolled twice.
 */
object CampaignPhase {
    const val YES = "yes"
    const val NO = "no"

    /** The dice of [Campaign] where they stand. Tests give their own. */
    fun interface Dice { fun at(c: Campaign): Rng }
    val SEEDED = Dice { Campaigns.rng(it) }

    /** The steps in order: both warbands' Trauma first (a ransom is settled between the two), then the rest of one player and the rest of the other. */
    fun steps(p: Phase): List<Pair<Step, Int>> = p.pair.map { Step.TRAUMA to it } + p.pair.flatMap { who -> (Step.entries - Step.TRAUMA).map { it to who } }

    fun begin(c: Campaign, pair: List<Int>, reports: List<MatchReport>): Campaign {
        check(c.phase == null) { "a Campaign Phase is under way" }
        return c.copy(phase = Phase(pair, reports))
    }

    /** Plays on as far as it goes without an answer. */
    fun view(data: GameData, c: Campaign, dice: Dice = SEEDED): PhaseView {
        var now = c
        while (true) {
            val p = now.phase ?: return PhaseView(now, now, null, emptyList())
            val (step, who) = steps(p).getOrNull(p.at) ?: return PhaseView(now, now, null, p.notes)
            val rng = Counting(dice.at(now))
            val run = PhaseRun(data, now, p, step, who, rng)
            val prompt = run.play()
            if (prompt != null) return PhaseView(now, now.copy(players = run.players.toList()), prompt, p.notes + run.notes)
            now = now.copy(rolls = now.rolls + rng.drawn, players = run.players.toList(),
                phase = p.copy(at = p.at + 1, answers = emptyList(), notes = p.notes + run.notes, reinforced = p.reinforced + run.reinforced))
        }
    }

    /** Answers the prompt [view] shows. */
    fun answer(data: GameData, c: Campaign, id: String, dice: Dice = SEEDED): PhaseView {
        val v = view(data, c, dice)
        val q = checkNotNull(v.prompt) { "nothing is asked" }
        require(q.options.any { it.id == id }) { "'$id' is no answer to ${q.ask}: ${q.options.map { it.id }}" }
        val p = v.campaign.phase!!
        return view(data, v.campaign.copy(phase = p.copy(answers = p.answers + id)), dice)
    }

    /** Closes a phase that is over. */
    fun end(c: Campaign): Campaign { val p = c.phase; check(p != null && p.at >= steps(p).size) { "the Campaign Phase is not over" }; return c.copy(phase = null) }

    private class Counting(val of: Rng) : Rng {
        private val seeded = of as? SeededRng
        private val from = seeded?.drawn ?: 0
        private var n = 0L
        val drawn: Long get() = seeded?.let { it.drawn - from } ?: n
        override fun nextInt(bound: Int): Int { n++; return of.nextInt(bound) }
    }
}

/** One step of one player, from its start to its end or to the first question with no answer yet. */
internal class PhaseRun(val data: GameData, c: Campaign, val phase: Phase, val step: Step, val who: Int, val rng: Rng) {
    private class Pause(val prompt: CampaignPrompt) : RuntimeException()

    val players = c.players.toMutableList()
    val notes = ArrayList<PhaseNote>()
    val reinforced = ArrayList<Int>()
    val round = c.round
    val report: MatchReport = phase.reports[phase.pair.indexOf(who)]
    private val foe = phase.pair.first { it != who }
    private var given = 0

    fun play(): CampaignPrompt? = try {
        when (step) {
            Step.TRAUMA -> trauma()
            Step.PROMOTIONS -> promotions()
            Step.REINFORCEMENTS -> reinforcements()
            Step.EXPLORATION, Step.QUARTERMASTER -> {}
        }
        null
    } catch (p: Pause) { p.prompt }

    // ---------- the pieces every step uses ----------
    var band: CampaignWarband
        get() = players[who].warband
        set(w) { players[who] = players[who].copy(warband = w) }

    fun model(id: Int): CampaignModel? = band.models.firstOrNull { it.id == id }
    fun put(m: CampaignModel) { band = band.copy(models = band.models.map { if (it.id == m.id) m else it }) }
    fun CampaignModel.elite() = isElite(data, band.variant)
    fun CampaignModel.shown() = shownName(data, band.variant)
    private fun def(m: CampaignModel) = m.def(data, band.variant)
    private fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
    /** Battlekit that cannot be lost or removed during a campaign (Rulebook p.54, Robbed). */
    private fun permanent(i: Item) = "INNATE" in tags(i.id) || "PERMANENT" in tags(i.id)

    fun note(key: String, vararg args: Pair<String, Any>, dice: List<Int> = emptyList(), m: CampaignModel? = null) {
        notes += PhaseNote(step, who, key, (listOfNotNull(m?.let { "m" to it.shown() }) + args).associate { it.first to it.second.toString() }, dice, m?.id)
    }

    fun ask(kind: Ask, text: String, options: List<CampaignPrompt.Option>, m: CampaignModel? = null, player: Int = who): String {
        val q = CampaignPrompt(kind, player, text, options, m?.id)
        val a = phase.answers.getOrNull(given++) ?: throw Pause(q)
        check(options.any { it.id == a }) { "saved answer '$a' does not fit $kind" }
        return a
    }
    private fun opt(id: Any, text: String) = CampaignPrompt.Option(id.toString(), text)
    private fun pick(kind: Ask, text: String, among: List<CampaignModel>, none: String? = null): CampaignModel? {
        if (among.isEmpty() || (among.size == 1 && none == null)) return among.firstOrNull()
        val a = ask(kind, text, among.map { opt(it.id, it.shown()) } + listOfNotNull(none?.let { opt(CampaignPhase.NO, it) }))
        return a.toIntOrNull()?.let { id -> among.first { it.id == id } }
    }

    /** [m] leaves the Warband Roster, with its Battlekit or, with [keepKit], leaving what can change hands in the Arsenal. */
    private fun remove(m: CampaignModel, keepKit: Boolean) {
        band = band.copy(models = band.models.filter { it.id != m.id }, arsenal = band.arsenal + if (keepKit) m.kit.filter { !it.bound } else emptyList())
    }

    // ---------- Trauma Step (Rulebook pp.53-54) ----------
    private fun trauma() {
        // the game's own result first: Campaign Victory Points (p.50), Glory for the Glorious Deeds (p.52), what was used up or paid
        players[who] = players[who].copy(cvp = players[who].cvp + report.outcome.cvp, played = players[who].played + 1)
        note("campaign.note.result_" + report.outcome.name.lowercase(), "foe" to report.opponent, "n" to report.outcome.cvp)
        val hounds = report.standing.count { id -> model(id)?.skills?.contains("glory-hound") == true }
        val glory = report.deeds.size + hounds
        if (glory > 0) note("campaign.note.glory", "n" to glory)
        if (report.ducats > 0) note("campaign.note.ducats", "n" to report.ducats)
        band = band.copy(glory = band.glory + glory, strongbox = band.strongbox + report.ducats, models = band.models.map { m ->
            val left = report.used[m.id].orEmpty().toMutableList()
            m.copy(sitsOut = false, kit = m.kit.filter { !left.remove(it.id) })
        })
        for (id in report.gone) model(id)?.let { note("campaign.note.gone", m = it); remove(it, keepKit = false) }
        for (id in report.tortured) model(id)?.let { note("campaign.note.tortured", m = it); remove(it, keepKit = true) }
        val out = band.models.filter { it.id in report.out }
        val (elites, troops) = out.partition { it.elite() }
        for (m in troops) {
            val d = rng.d6()
            if (d <= 2) { note("campaign.note.troop_dead", m = m, dice = listOf(d)); remove(m, keepKit = false) }
            else note("campaign.note.troop_lives", m = m, dice = listOf(d))
        }
        for (m in elites) injured(m.id)
    }

    private fun injured(id: Int) {
        var rerolls = model(id)!!.skills.count { it == "tis-but-a-scratch" || it == "healing-arts" }
        while (true) {
            val m = model(id)!!
            val dice = listOf(rng.d6(), rng.d6())
            val row = CampaignTables.all.trauma["${dice[0]}${dice[1]}"]
            // the same Injury twice: roll again (p.53), but a second Lost an Eye blinds the model (p.54)
            if (row != null && row != "injury-lost-an-eye" && row !in ABOUT_A_FOE_AGAIN && row != "injury-hardened" && m.injuries.any { it.startsWith(row) }) {
                note("campaign.note.again", "rule" to rowName(row), m = m, dice = dice); continue
            }
            if (rerolls > 0) {
                val name = PhaseNote(step, who, "campaign.name", mapOf("rule" to rowName(row))).text(data)
                if (ask(Ask.TRAUMA_REROLL, Tr.t("campaign.ask.trauma_reroll", "m" to m.shown(), "rule" to name),
                        listOf(opt(CampaignPhase.NO, Tr.t("campaign.keep")), opt(CampaignPhase.YES, Tr.t("campaign.reroll"))), m) == CampaignPhase.YES) {
                    rerolls--; note("campaign.note.trauma_reroll", "rule" to rowName(row), m = m, dice = dice); continue
                }
            }
            apply(m, row, dice)
            return
        }
    }

    /** `@` and a rule id, or the row's own name (a Full Recovery, Dead...), which [PhaseNote.text] cannot translate: those have a note of their own. */
    private fun rowName(row: String?): String = when (row) {
        null -> Tr.t("campaign.row.recovery"); "dead" -> Tr.t("campaign.row.dead"); "captured" -> Tr.t("campaign.row.captured"); "robbed" -> Tr.t("campaign.row.robbed")
        "bitter-lessons" -> Tr.t("campaign.row.lessons"); "injury-hand-wound" -> "@injury-hand-wound-main"; else -> "@$row"
    }

    private fun apply(m: CampaignModel, row: String?, dice: List<Int>) {
        when (row) {
            null -> note("campaign.note.recovery", m = m, dice = dice)
            "dead" -> { note("campaign.note.dead", m = m, dice = dice); remove(m, keepKit = false) }
            "captured" -> captured(m, dice)
            "robbed" -> { note("campaign.note.robbed", m = m, dice = dice); put(m.copy(kit = m.kit.filter(::permanent))) }
            "bitter-lessons" -> { val n = (rng.d6() + 1) / 2; note("campaign.note.lessons", "n" to n, m = m, dice = dice + n); gain(m.id, n) }
            "injury-hardened", "injury-prominent-scar" -> {
                note("campaign.note.trauma", "rule" to "@$row", m = m, dice = dice)
                put(mark(m, row))
            }
            else -> {
                if (row == "injury-lost-an-eye" && row in m.injuries) { note("campaign.note.blinded", m = m, dice = dice); remove(m, keepKit = false); return }
                val id = if (row == "injury-hand-wound") if (rng.nextInt(2) == 0) "$row-main" else "$row-off" else row
                note("campaign.note.trauma", "rule" to "@$id", m = m, dice = dice)
                var hurt = mark(m, id).copy(scars = m.scars + 1, sitsOut = id == "injury-minor-wound")
                if (id == "injury-muscle-damage") hurt = hurt.copy(kit = hurt.kit.filter { permanent(it) || "HEAVY" !in tags(it.id) })
                put(hurt)
                if (id == "injury-lost-arm") oneHand(hurt.id)
                if (hurt.scars >= scarLimit(hurt)) { note("campaign.note.unfit", m = hurt); remove(model(hurt.id)!!, keepKit = true) }
            }
        }
    }

    private fun mark(m: CampaignModel, id: String): CampaignModel =
        m.copy(injuries = (m.injuries + id).distinct(), foes = if (id !in ABOUT_A_FOE) m.foes else m.foes + (id to (m.foes[id].orEmpty() + report.opponent).distinct()))

    /** The Battle Scar that makes [m] Unfit for Duty: the third (p.53), one more for each rule that says so. */
    private fun scarLimit(m: CampaignModel) = 3 + m.skills.count { it == "war-luck" || it == "endure-the-suffering" }

    /** Lost Arm (p.54): what the model can no longer hold goes to the Arsenal, the most hands first. */
    private fun oneHand(id: Int) {
        while (true) {
            val m = model(id)!!
            if (Loadout.lostArmOk(data, def(m))) return
            val drop = m.kit.filter { !permanent(it) && Loadout.handsNeeded(data, it.id) > 0 }.maxWithOrNull(compareBy({ Loadout.handsNeeded(data, it.id) }, { -it.paidDucats })) ?: return
            put(m.copy(kit = m.kit - drop))
            if (!drop.bound) band = band.copy(arsenal = band.arsenal + drop)
            note("campaign.note.put_down", "rule" to "@${drop.id}", m = m)
        }
    }

    /** Captured (p.54): the captor names a price, half of what the model and its kit cost (our reading: the book leaves it to the players), and the owner pays it or not. */
    private fun captured(m: CampaignModel, dice: List<Int>) {
        note("campaign.note.captured", "foe" to report.opponent, m = m, dice = dice)
        val price = maxOf(10, (m.value + 30 * m.valueGlory) / 2)
        val rich = band.strongbox >= price
        val offered = rich && ask(Ask.RANSOM_ASK, Tr.t("campaign.ask.ransom_ask", "m" to m.shown(), "who" to band.name, "n" to price),
            listOf(opt(CampaignPhase.YES, Tr.t("campaign.ransom_take", "n" to price)), opt(CampaignPhase.NO, Tr.t("campaign.execute"))), m, foe) == CampaignPhase.YES
        val paid = offered && ask(Ask.RANSOM_PAY, Tr.t("campaign.ask.ransom_pay", "m" to m.shown(), "who" to report.opponent, "n" to price),
            listOf(opt(CampaignPhase.YES, Tr.t("campaign.ransom_pay", "n" to price)), opt(CampaignPhase.NO, Tr.t("campaign.abandon"))), m) == CampaignPhase.YES
        if (!paid) { note(if (rich) "campaign.note.executed" else "campaign.note.executed_poor", "n" to price, m = m); remove(m, keepKit = false); return }
        band = band.copy(strongbox = band.strongbox - price)
        players[foe] = players[foe].let { p -> p.copy(warband = p.warband.copy(strongbox = p.warband.strongbox + price)) }
        note("campaign.note.ransomed", "n" to price, m = m)
    }

    // ---------- Promotions & Experience Step (Rulebook p.55) ----------
    private val eliteLimit get() = if (band.models.any { "bad-company" in it.skills }) 7 else 6
    private fun eliteCount() = band.models.count { it.elite() }
    private fun headWound(m: CampaignModel) = "injury-head-wound" in m.injuries
    /** Promotion Dice go to Troops, and to ELITE models with a Head Wound (p.54). */
    private fun promotable(m: CampaignModel) = if (m.elite()) headWound(m) else "UNPROMOTABLE" !in def(m).keywords

    private fun promotions() {
        if (eliteCount() < eliteLimit) promote()
        experience()
    }

    private fun promote() {
        val pool = 1 + report.deeds.size + band.models.count { "show-off" in it.skills }
        val able = band.models.filter(::promotable)
        if (able.isEmpty()) return
        note("campaign.note.pool", "n" to pool)
        val dice = LinkedHashMap<Int, Int>()
        for (k in 1..pool) {
            // no third die for a model until all have two, no fourth until all have three
            val least = able.minOf { dice[it.id] ?: 0 }
            val open = able.filter { m -> (dice[m.id] ?: 0).let { it < 2 || it <= least } }
            val m = pick(Ask.PROMOTION_DIE, Tr.t("campaign.ask.promotion", "k" to k, "n" to pool), open, if (able.size > 1) Tr.t("campaign.no_more_dice") else null) ?: break
            dice[m.id] = (dice[m.id] ?: 0) + 1
        }
        for ((id, n) in dice) {
            var fails = model(id)!!.promotionFails
            val rolled = ArrayList<Int>()
            var six = false
            while (!six && rolled.size < n) {
                val d = rng.d6(); rolled += d
                six = d == 6 || fails >= 5
                if (!six) fails++
            }
            val m = model(id)!!
            if (!six) { note("campaign.note.not_promoted", "n" to fails, m = m, dice = rolled); put(m.copy(promotionFails = fails)); continue }
            if (m.elite()) { note("campaign.note.head_healed", m = m, dice = rolled); put(m.copy(promotionFails = 0, injuries = m.injuries - "injury-head-wound")); continue }
            note("campaign.note.promoted", m = m, dice = rolled)
            put(m.copy(promoted = true, xp = 0, promotionFails = 0))
            if (eliteCount() >= eliteLimit) break
        }
    }

    private fun experience() {
        val played = band.models.filter { it.id in report.force && it.elite() }
        val own = report.deeds.mapNotNull { it.model }.toSet()
        val points = LinkedHashMap<Int, Int>()
        for (m in played) points[m.id] = if (m.id in own) 2 else 1
        // deeds of the warband: Hold Your Ground gives a point to an ELITE LEADER, Victory or Death to any ELITE model (pp.79-97)
        for (d in report.deeds.filter { it.model == null }) {
            val among = when {
                d.name.equals("Hold Your Ground", ignoreCase = true) -> played.filter { "LEADER" in def(it).keywords }
                d.name == MatchReport.VICTORY -> played.filter { !headWound(it) }
                else -> continue
            }
            pick(Ask.DEED_XP, Tr.t("campaign.ask.deed_xp", "deed" to Names.shown(d.name)), among)?.let { points[it.id] = points.getValue(it.id) + 1 }
        }
        for (teller in band.models.filter { "war-stories" in it.skills }) {
            val told = ArrayList<Int>()
            while (told.size < 2) {
                val among = band.models.filter { it.elite() && "war-stories" !in it.skills && it.id !in told && !headWound(it) }
                val m = pick(Ask.WAR_STORIES, Tr.t("campaign.ask.war_stories", "m" to teller.shown(), "k" to told.size + 1), among, Tr.t("campaign.nobody")) ?: break
                told += m.id; points[m.id] = (points[m.id] ?: 0) + 1
            }
        }
        for ((id, n) in points) gain(id, n)
    }

    /** [n] Experience Points for a model, with an Advancement Roll at each circle of the roster sheet (p.55). */
    fun gain(id: Int, n: Int) {
        val m = model(id) ?: return
        if (headWound(m)) { note("campaign.note.no_xp", m = m); return }
        val most = if ("LIMITED POTENTIAL" in def(m).keywords) 7 else Int.MAX_VALUE   // Rulebook p.29
        val to = minOf(m.xp + n, most)
        if (to == m.xp) return
        note("campaign.note.xp", "n" to (to - m.xp), "total" to to, m = m)
        for (x in m.xp + 1..to) { put(model(id)!!.copy(xp = x)); if (x in ADVANCES) advance(id) }
    }

    private fun advance(id: Int) {
        val tables = CampaignTables.all.skills
        val picked = ArrayList<String>()
        val offers = LinkedHashSet<String>()
        for (k in 1..2) picked += ask(Ask.TABLE, Tr.t("campaign.ask.table", "m" to model(id)!!.shown(), "k" to k), (tables.keys - picked.toSet()).map { opt(it, Tr.t("campaign.table.$it")) }, model(id))
        for (t in picked) {
            val dice = listOf(rng.d6(), rng.d6())
            val got = offered(model(id)!!, tables.getValue(t), dice.sum())
            note("campaign.note.skill_roll", "table" to Tr.t("campaign.table.$t"), "n" to dice.sum(), m = model(id), dice = dice)
            offers += got
        }
        val m = model(id)!!
        if (offers.isEmpty()) { note("campaign.note.no_skill", m = m); return }
        val s = if (offers.size == 1) offers.first() else ask(Ask.SKILL, Tr.t("campaign.ask.skill", "m" to m.shown()), offers.map { opt(it, shownRule(data, it)) }, m)
        learn(id, s)
    }

    private fun canLearn(m: CampaignModel, s: String) = s in data.rules && s !in m.skills && !(s in ONE_PER_WARBAND && band.models.any { s in it.skills })

    /** The Skills a roll of [n] on [table] offers: the row, else the next one down that the model does not have, else the next one up (p.55). A Patron Skill offers the Patron's. */
    private fun offered(m: CampaignModel, table: List<String>, n: Int): List<String> {
        for (row in (n downTo 2) + (n + 1..12)) {
            val s = table[row - 2]
            val here = if (s == CampaignTables.PATRON) CampaignTables.all.patrons.firstOrNull { it.id == band.patron }?.skills.orEmpty() else listOf(s)
            here.filter { canLearn(m, it) }.let { if (it.isNotEmpty()) return it }
        }
        return emptyList()
    }

    /** [s] is the model's for the rest of the campaign, with what it does at once. */
    fun learn(id: Int, s: String) {
        val m = model(id)!!
        note("campaign.note.skill", "rule" to "@$s", m = m)
        put(m.copy(skills = m.skills + s))
        if (s == "skill-and-expertise") {
            val a = ask(Ask.EXPERTISE, Tr.t("campaign.ask.expertise", "m" to m.shown()), Expertise.entries.map { opt(it.name, Tr.t("campaign.expertise." + it.name.lowercase())) }, m)
            put(model(id)!!.copy(expertise = a))
        }
    }

    // ---------- Reinforcements Step (Rulebook p.58) ----------
    private fun reinforcements() {
        val budget = Threshold.value(round + 1) - band.models.sumOf { it.value }
        if (budget <= 0) return
        if (ask(Ask.REINFORCE, Tr.t("campaign.ask.reinforce", "n" to budget, "have" to band.strongbox, "kit" to band.arsenal.size),
                listOf(opt(CampaignPhase.NO, Tr.t("campaign.reinforce_no")), opt(CampaignPhase.YES, Tr.t("campaign.reinforce_yes")))) == CampaignPhase.NO) return
        note("campaign.note.reinforced", "n" to budget)
        band = band.copy(arsenal = emptyList(), strongbox = budget)
        reinforced += who
    }

    private companion object {
        /** The circles of the Experience boxes (p.55). */
        val ADVANCES = setOf(2, 4, 7, 10, 13, 17)
        /** A second one is about another warband, or adds nothing: it is not rolled again. */
        val ABOUT_A_FOE_AGAIN = setOf("injury-prominent-scar")
        /** "A Warband can only have one model with this Skill." */
        val ONE_PER_WARBAND = setOf("bad-company", "money-can-buy-anything", "not-of-this-earth", "trickery-and-illusion", "30-pieces-of-silver", "knowledge-of-sciences",
            "logistical-skills", "whats-mine-is-yours", "sultans-favour", "armour-and-equipment-procurement", "melee-weapon-procurement", "ranged-weapon-procurement")
    }
}
