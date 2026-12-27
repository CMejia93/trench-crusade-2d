package tc.engine.campaign

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.i18n.NameKind
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.roster.Loadout

/** The steps of a Campaign Phase (Rulebook p.52); the Roster Step is what the app does by itself. RECRUITING is the second half of the Reinforcements (p.58). */
@Serializable enum class Step { TRAUMA, PROMOTIONS, REINFORCEMENTS, RECRUITING, EXPLORATION, QUARTERMASTER }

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
    /** In the Quartermaster Step being done: the models hired, and those that paid ☼ to learn a Goetic Power. */
    val hired: List<Int> = emptyList(),
    val taught: List<Int> = emptyList(),
    /** The Mammonite Trade Network has sold its piece in this step (Court p.21). */
    val traded: Boolean = false,
)

/** One line of what happened. [args] with `@` before the value name a rule by its id, so that the line can be read in either language later. */
@Serializable
data class PhaseNote(val step: Step, val player: Int, val key: String, val args: Map<String, String> = emptyMap(), val dice: List<Int> = emptyList(), val model: Int? = null) {
    fun text(data: GameData): String = Tr.t(key, *args.map { (k, v) -> k to if (v.startsWith("@loc:")) Tr.t("campaign.loc." + v.drop(5)) else if (v.startsWith("@")) shownRule(data, v.drop(1)) else v }.toTypedArray())
}

/** The name of a rule, a weapon or a piece of kit in the player's language. */
fun shownRule(data: GameData, id: String): String = data.weapons[id]?.let { Names.show(NameKind.WEAPON, id, it.name) } ?: data.rules[id]?.let { Names.show(NameKind.RULE, id, it.name) } ?: id

enum class Ask { RANSOM_ASK, RANSOM_PAY, TRAUMA_REROLL, PROMOTION_DIE, TABLE, SKILL, EXPERTISE, DEED_XP, WAR_STORIES, REINFORCE, ENGINE, HOSPITAL, EXPLORE_TABLE, EXPLORE, LUCKY, DISCOVERY, DISCOVERY_MODEL, PICK, EXCHANGE,
    /** The player spends and trades with [CampaignPhase.act] until it answers [CampaignPhase.DONE]. */
    RECRUIT, QUARTERMASTER,
    /** A piece of Battlekit for a Skill (Knowledge of Sciences, Imported Wares), and a Skill picked freely (Walk with God, Sword of Allah). */
    SKILL_ITEM, FREE_SKILL,
    /** A Skill forgotten for a Full Recovery (Esau's Bargain, Court p.23); six Grail Thralls for an Amalgam (Curse on Creation, Black Grail p.16). */
    BARGAIN, CURSE,
    /** The partner of a Plutocracy, the Injury the Undying Worm takes, the Goetic Powers a Tabula Rasa exchanges and for what. */
    PARTNER, WORM, SWAP, SWAP_FOR }

/** A choice the campaign waits for. [player] answers it with the id of one of [options] ([CampaignPhase.answer]). */
data class CampaignPrompt(val ask: Ask, val player: Int, val text: String, val options: List<Option>, val model: Int? = null,
    /** The row of the Trauma Table it is about (TRAUMA_REROLL, ENGINE); null: a Full Recovery. */
    val about: String? = null,
    /** The Exploration Roll as it stands (EXPLORE). */
    val roll: Explored? = null) {
    data class Explored(val table: String, val dice: List<Int>, val plus: Int)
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
    const val DONE = "done"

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
                phase = p.copy(at = p.at + 1, answers = emptyList(), notes = p.notes + run.notes, reinforced = p.reinforced + run.reinforced, hired = emptyList(), taught = emptyList(), traded = false))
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

    /** Is the phase at the player's trading: the Quartermaster Step, or the recruiting of Reinforcements? What [Quartermaster] works on, or null. */
    fun desk(v: PhaseView): Quartermaster.Desk? {
        val q = v.prompt ?: return null; val p = v.campaign.phase ?: return null
        if (q.ask != Ask.QUARTERMASTER && q.ask != Ask.RECRUIT) return null
        return Quartermaster.Desk(v.campaign.players[q.player].warband, v.campaign.round + 1, p.hired, p.taught, q.ask == Ask.RECRUIT, p.traded)
    }

    /** One act of the trading ([desk]): done for good and saved, with no dice. The view after it, or null and why it is refused. */
    fun act(data: GameData, c: Campaign, act: Quartermaster.Act, dice: Dice = SEEDED): Pair<PhaseView?, String?> {
        val v = view(data, c, dice)
        val desk = checkNotNull(desk(v)) { "no trading now" }; val who = v.prompt!!.player; val p = v.campaign.phase!!
        val r = Quartermaster.run(data, desk, act)
        val d = r.desk ?: return null to r.why
        val m = r.model?.let { id -> d.band.models.firstOrNull { it.id == id } ?: (desk.band.models + desk.band.fallen).first { it.id == id } }
        val note = if (r.note.isEmpty()) emptyList() else listOf(PhaseNote(steps(p)[p.at].first, who, "campaign.note." + r.note, r.args + listOfNotNull(m?.let { "m" to it.shownName(data, d.band.variant) }), model = m?.id))
        val now = v.campaign.copy(players = v.campaign.players.mapIndexed { i, x -> if (i == who) x.copy(warband = d.band) else x }, phase = p.copy(notes = p.notes + note, hired = d.hired, taught = d.taught, traded = d.traded))
        return view(data, now, dice) to null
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
            Step.RECRUITING -> recruiting()
            Step.EXPLORATION -> explore()
            Step.QUARTERMASTER -> ask(Ask.QUARTERMASTER, Tr.t("campaign.ask.quartermaster", "n" to band.strongbox, "g" to band.glory), listOf(opt(CampaignPhase.DONE, Tr.t("campaign.opt.done")))).also { band = band.copy(fallen = emptyList()) }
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

    fun ask(kind: Ask, text: String, options: List<CampaignPrompt.Option>, m: CampaignModel? = null, player: Int = who, about: String? = null, roll: CampaignPrompt.Explored? = null): String {
        val q = CampaignPrompt(kind, player, text, options, m?.id, about, roll)
        val a = phase.answers.getOrNull(given++) ?: throw Pause(q)
        check(options.any { it.id == a }) { "saved answer '$a' does not fit $kind" }
        return a
    }
    fun opt(id: Any, text: String) = CampaignPrompt.Option(id.toString(), text)
    fun pick(kind: Ask, text: String, among: List<CampaignModel>, none: String? = null): CampaignModel? {
        if (among.isEmpty() || (among.size == 1 && none == null)) return among.firstOrNull()
        val a = ask(kind, text, among.map { opt(it.id, it.shown()) } + listOfNotNull(none?.let { opt(CampaignPhase.NO, it) }))
        return a.toIntOrNull()?.let { id -> among.first { it.id == id } }
    }

    /** [m] leaves the Warband Roster, with its Battlekit or, with [keepKit], leaving what can change hands in the Arsenal. */
    private fun remove(m: CampaignModel, keepKit: Boolean) {
        band = band.copy(models = band.models.filter { it.id != m.id }, arsenal = band.arsenal + if (keepKit) m.kit.filter { !it.bound } else emptyList())
    }

    /** [m] is killed: off the roster with its Battlekit, unless its rules can bring it back in the Quartermaster Step. */
    private fun killed(m: CampaignModel) {
        remove(m, keepKit = false)
        if (Quartermaster.returns(data, band, m) != null) { band = band.copy(fallen = band.fallen + m); note("campaign.note.may_return", m = m) }
    }

    // ---------- Trauma Step (Rulebook pp.53-54) ----------
    private fun trauma() {
        // the game's own result first: Campaign Victory Points (p.50), Glory for the Glorious Deeds (p.52), what was used up or paid
        players[who] = players[who].copy(cvp = players[who].cvp + report.outcome.cvp, played = players[who].played + 1)
        note("campaign.note.result_" + report.outcome.name.lowercase(), "foe" to report.opponent, "n" to report.outcome.cvp)
        val hounds = report.standing.count { id -> model(id)?.skills?.contains("glory-hound") == true }
        val glory = report.deeds.sumOf { it.glory } + hounds
        if (glory > 0) note("campaign.note.glory", "n" to glory)
        if (report.ducats > 0) note("campaign.note.ducats", "n" to report.ducats)
        if (report.ducats < 0) note("campaign.note.paid", "n" to -report.ducats)
        band = band.copy(fallen = emptyList(), glory = band.glory + glory, strongbox = maxOf(0, band.strongbox + report.ducats), models = band.models.map { m ->
            val left = report.used[m.id].orEmpty().toMutableList()
            m.copy(sitsOut = false, kit = m.kit.filter { !left.remove(it.id) })
        }, perks = band.perks.filter { it != "moonshine" })
        // Famous Deeds (Knighthood, p.71), the Screaming Skull (p.62) and the Salvage Golem (p.73)
        val famous = band.models.count { m -> m.id in report.standing && m.kit.any { it.id == "knighthood" } } + report.glory
        if (famous > 0) { note("campaign.note.knighthood", "n" to famous); band = band.copy(glory = band.glory + famous) }
        // Favoured by God, Pennies from Heaven (Learned Saint, p.47)
        for (m in band.models.filter { it.id in report.standing }) {
            if ("favoured-by-god" in m.skills) { note("campaign.note.favoured", "rule" to "@favoured-by-god", m = m); band = band.copy(glory = band.glory + 1) }
            if ("pennies-from-heaven" in m.skills) { val d = rng.d6(); note("campaign.note.pennies", "rule" to "@pennies-from-heaven", "n" to 5 * d, dice = listOf(d), m = m); band = band.copy(strongbox = band.strongbox + 5 * d) }
        }
        for (g in band.arsenal.filter { it.id == "salvage-golem" }) { val d = rng.d6(); note("campaign.note.salvage", "rule" to "@salvage-golem", "n" to 5 * d, dice = listOf(d)); band = band.copy(strongbox = band.strongbox + 5 * d) }
        for (id in report.gone) model(id)?.let { note("campaign.note.gone", m = it); remove(it, keepKit = false) }
        for (id in report.tortured) model(id)?.let { note("campaign.note.tortured", m = it); remove(it, keepKit = true) }
        val out = band.models.filter { it.id in report.out }
        val (elites, troops) = out.partition { it.elite() }
        val debt = band.models.any { "eternal-debt" in it.skills }   // Bank of Mammon, p.46
        for (m in troops) {
            if (debt && "wretched" in m.base) { note("campaign.note.debt", "rule" to "@eternal-debt", m = m); continue }
            if (unsummoned(m)) continue
            val d = rng.d6()
            if (d <= 2) { note("campaign.note.troop_dead", m = m, dice = listOf(d)); killed(m) }
            else note("campaign.note.troop_lives", m = m, dice = listOf(d))
        }
        for (m in elites) if (debt && "wretched" in m.base) note("campaign.note.debt", "rule" to "@eternal-debt", m = m) else if (!unsummoned(m)) injured(m.id)
        hospital()
    }
    /** Unsummon (Iscariot's Rope, Court p.42): the model that took itself Out of Action has a Full Recovery. */
    private fun unsummoned(m: CampaignModel): Boolean =
        ("iscariots-rope" in report.used[m.id].orEmpty()).also { if (it) note("campaign.note.saved_by", "rule" to "@iscariots-rope", m = m) }

    /** Battlefield Surgery (Field Hospital, Rulebook p.70). */
    private fun hospital() {
        if (band.arsenal.none { it.id == "field-hospital" } || band.models.none { m -> MEDICS.any { m.base.startsWith(it) } }) return
        val m = pick(Ask.HOSPITAL, Tr.t("campaign.ask.hospital", "rule" to shownRule(data, "field-hospital")), band.models.filter { it.scars > 0 }, Tr.t("campaign.nobody")) ?: return
        val dice = listOf(rng.d6(), rng.d6())
        when (dice.sum()) {
            2 -> { note("campaign.note.hospital_bad", m = m, dice = dice); val worse = m.copy(scars = m.scars + 1); put(worse); fit(worse) }
            in 3..6 -> note("campaign.note.hospital_none", "rule" to "@field-hospital", m = m, dice = dice)
            else -> { note("campaign.note.hospital_ok", "rule" to "@field-hospital", m = m, dice = dice); put(m.copy(scars = m.scars - 1)) }
        }
    }
    private fun fit(m: CampaignModel) { if (m.scars >= scarLimit(m)) { note("campaign.note.unfit", m = m); remove(model(m.id)!!, keepKit = true) } }

    private fun injured(id: Int) {
        var rerolls = model(id)!!.skills.count { it == "tis-but-a-scratch" || it == "healing-arts" }
        while (true) {
            val m = model(id)!!
            val dice = listOf(rng.d6(), rng.d6())
            // Absolute Faith (Sniper Priest, New Antioch p.9): a Lost an Eye is a Full Recovery
            val row = CampaignTables.all.trauma["${dice[0]}${dice[1]}"].takeUnless { it == "injury-lost-an-eye" && "absolute-faith" in def(m).abilities }
            // the same Injury twice: roll again (p.53), but a second Lost an Eye blinds the model (p.54)
            if (row != null && row != "injury-lost-an-eye" && row !in ABOUT_A_FOE_AGAIN && row != "injury-hardened" && m.injuries.any { it.startsWith(row) }) {
                note("campaign.note.again", "rule" to rowName(row), m = m, dice = dice); continue
            }
            if (rerolls > 0) {
                val name = PhaseNote(step, who, "campaign.name", mapOf("rule" to rowName(row))).text(data)
                if (ask(Ask.TRAUMA_REROLL, Tr.t("campaign.ask.trauma_reroll", "m" to m.shown(), "rule" to name),
                        listOf(opt(CampaignPhase.NO, Tr.t("campaign.keep")), opt(CampaignPhase.YES, Tr.t("campaign.reroll"))), m, about = row) == CampaignPhase.YES) {
                    rerolls--; note("campaign.note.trauma_reroll", "rule" to rowName(row), m = m, dice = dice); continue
                }
            }
            // Holy Machine (Resurrection Engine, p.73): once, any result becomes a Full Recovery
            val engine = band.arsenal.firstOrNull { it.id == "resurrection-engine" }
            if (row != null && engine != null && ask(Ask.ENGINE, Tr.t("campaign.ask.engine", "item" to shownRule(data, "resurrection-engine"), "m" to m.shown(), "rule" to PhaseNote(step, who, "campaign.name", mapOf("rule" to rowName(row))).text(data)),
                    listOf(opt(CampaignPhase.NO, Tr.t("campaign.keep")), opt(CampaignPhase.YES, Tr.t("campaign.row.recovery"))), m, about = row) == CampaignPhase.YES) {
                band = band.copy(arsenal = band.arsenal - engine); note("campaign.note.engine", "rule" to "@resurrection-engine", m = m, dice = dice); return
            }
            // Mnemoharvest (Esau's Bargain, Court p.23)
            if (row != null && m.skills.isNotEmpty() && m.kit.any { it.id == "esaus-bargain" }) {
                val a = ask(Ask.BARGAIN, Tr.t("campaign.ask.bargain", "item" to shownRule(data, "esaus-bargain"), "m" to m.shown(), "rule" to PhaseNote(step, who, "campaign.name", mapOf("rule" to rowName(row))).text(data)),
                    listOf(opt(CampaignPhase.NO, Tr.t("campaign.keep"))) + m.skills.distinct().map { opt(it, Tr.t("campaign.opt.forget", "rule" to shownRule(data, it))) }, m, about = row)
                if (a != CampaignPhase.NO) {
                    put(m.copy(skills = m.skills - a, choices = m.choices - a, expertise = m.expertise.takeIf { a != "skill-and-expertise" }))
                    note("campaign.note.bargain", "rule" to "@esaus-bargain", "item" to "@$a", m = m, dice = dice); return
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
            "dead" -> { note("campaign.note.dead", m = m, dice = dice); killed(m) }
            "captured" -> captured(m, dice)
            "robbed" -> { note("campaign.note.robbed", m = m, dice = dice); put(m.copy(kit = m.kit.filter(::permanent))) }
            "bitter-lessons" -> { val n = (rng.d6() + 1) / 2; note("campaign.note.lessons", "n" to n, m = m, dice = dice + n); gain(m.id, n) }
            "injury-hardened", "injury-prominent-scar" -> {
                note("campaign.note.trauma", "rule" to "@$row", m = m, dice = dice)
                put(mark(m, row))
            }
            else -> {
                if (row == "injury-lost-an-eye" && row in m.injuries) { note("campaign.note.blinded", m = m, dice = dice); killed(m); return }
                val id = if (row == "injury-hand-wound") if (rng.nextInt(2) == 0) "$row-main" else "$row-off" else row
                note("campaign.note.trauma", "rule" to "@$id", m = m, dice = dice)
                var hurt = mark(m, id).copy(scars = m.scars + 1, sitsOut = id == "injury-minor-wound")
                if (id == "injury-muscle-damage") hurt = hurt.copy(kit = hurt.kit.filter { permanent(it) || "HEAVY" !in tags(it.id) })
                put(hurt)
                if (id == "injury-lost-arm") oneHand(hurt.id)
                fit(hurt)
            }
        }
    }

    private fun mark(m: CampaignModel, id: String): CampaignModel =
        m.copy(injuries = (m.injuries + id).distinct(), foes = if (id !in ABOUT_A_FOE) m.foes else m.foes + (id to (m.foes[id].orEmpty() + report.opponent).distinct()))

    /** The Battle Scar that makes [m] Unfit for Duty: the third (p.53), one more for each rule that says so. */
    private fun scarLimit(m: CampaignModel) = 3 + m.skills.count { it == "war-luck" || it == "endure-the-suffering" } + (if (m.kit.any { it.id == "damascus-armour" }) 1 else 0) + (if (m.base == "castigator" && band.variant == "cavalcade") 1 else 0)   // Blood of the Lamb, Trench Pilgrims p.14
          // Inspiring Gift, p.69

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
        if (!paid) { note(if (rich) "campaign.note.executed" else "campaign.note.executed_poor", "n" to price, m = m); killed(m); return }
        band = band.copy(strongbox = band.strongbox - price)
        players[foe] = players[foe].let { p -> p.copy(warband = p.warband.copy(strongbox = p.warband.strongbox + price)) }
        note("campaign.note.ransomed", "n" to price, m = m)
    }

    // ---------- Promotions & Experience Step (Rulebook p.55) ----------
    private val eliteLimit get() = if (band.models.any { "bad-company" in it.skills }) 7 else 6
    private fun eliteCount() = band.models.count { it.elite() }
    private fun headWound(m: CampaignModel) = "injury-head-wound" in m.injuries
    /** Promotion Dice go to Troops, and to ELITE models with a Head Wound (p.54). */
    private fun promotable(m: CampaignModel) = if (m.elite()) headWound(m) else "UNPROMOTABLE" !in def(m).keywords || m.kit.any { it.id == "hallowed-anchorite" }   // Manifold Blessings, Trench Pilgrims p.17

    private fun promotions() {
        if (eliteCount() < eliteLimit) promote()
        experience()
        curse()
    }

    /** Curse on Creation (Black Grail p.16): from a game of 1,000 ducats on, six Grail Thralls for one Amalgam more. The six of least value go. */
    private fun curse() {
        val thralls = band.models.filter { it.base == "grail-thrall" }.sortedBy { it.value }
        if (Threshold.value(round) < 1000 || thralls.size < 6 || "amalgam" !in Quartermaster.entries(data, band) || band.models.count { it.base == "amalgam" } >= 2) return
        val names = arrayOf("thralls" to Names.modelNamed("Grail Thrall"), "amalgam" to Names.modelNamed("Amalgam"))
        if (ask(Ask.CURSE, Tr.t("campaign.ask.curse", *names), listOf(opt(CampaignPhase.NO, Tr.t("campaign.keep")), opt(CampaignPhase.YES, Tr.t("campaign.curse_yes", *names)))) != CampaignPhase.YES) return
        band = band.copy(models = band.models - thralls.take(6).toSet(), perks = (band.perks + CURSE).distinct())
        val (m, next) = Quartermaster.recruit(data, band, "amalgam")
        band = band.copy(models = band.models + m.copy(paidDucats = 0, kit = m.kit.map { it.copy(paidDucats = 0, free = true) }), nextId = next)
        note("campaign.note.curse", *names)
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
        for (m in band.models.filter { it.owedXp > 0 && it.elite() }) { points[m.id] = (points[m.id] ?: 0) + m.owedXp; put(m.copy(owedXp = 0)) }
        // Of the Field (Esau's Bargain, Court p.23): twice the points of this step
        for ((id, n) in points) gain(id, if (model(id)!!.kit.any { it.id == "esaus-bargain" }) 2 * n else n)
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

    fun canLearn(m: CampaignModel, s: String) = s in data.rules && (s !in m.skills || s == "tabula-rasa") && !(s in ONE_PER_WARBAND && band.models.any { s in it.skills })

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
        when (s) {
            "unsecured-loan" -> { band = band.copy(strongbox = band.strongbox + 100); note("campaign.note.ducats", "n" to 100) }
            "plutocracy" -> pick(Ask.PARTNER, Tr.t("campaign.ask.partner", "m" to m.shown(), "rule" to shownRule(data, s)), band.models.filter { it.id != id && !it.elite() && PARTNER !in it.gifts })
                ?.let { put(it.copy(gifts = it.gifts + PARTNER)); note("campaign.note.partner", "rule" to "@$s", "who" to it.shown(), m = m) }
            "mark-of-the-undying-worm" -> {
                val gone = if (m.injuries.size > 1) ask(Ask.WORM, Tr.t("campaign.ask.worm", "m" to m.shown(), "rule" to shownRule(data, s)), m.injuries.map { opt(it, shownRule(data, it)) }, m) else m.injuries.firstOrNull()
                put(model(id)!!.let { it.copy(injuries = it.injuries - setOfNotNull(gone), scars = maxOf(0, it.scars - 1)) })
            }
            "tabula-rasa" -> {
                val old = m.upgrades.filter { tc.engine.roster.PowerClass.boughtGoetic(data, it.id) }.toMutableList()
                while (old.isNotEmpty()) {
                    val a = ask(Ask.SWAP, Tr.t("campaign.ask.swap", "m" to m.shown(), "rule" to shownRule(data, s)), old.map { opt(it.id, shownRule(data, it.id)) } + opt("enough", Tr.t("campaign.opt.done")), m)
                    val out = old.firstOrNull { it.id == a } ?: break; old -= out
                    val now = model(id)!!; val rest = now.copy(upgrades = now.upgrades - out)
                    fun ok(p: String) = band.copy(models = band.models.map { if (it.id == id) rest.copy(upgrades = rest.upgrades + out.copy(id = p)) else it }).problems(data, Int.MAX_VALUE / 2).size <= band.problems(data, Int.MAX_VALUE / 2).size
                    val new = data.rules.keys.filter { p -> p != out.id && tc.engine.roster.PowerClass.boughtGoetic(data, p) && now.upgrades.none { it.id == p } && ok(p) }
                    if (new.isEmpty()) continue
                    val b = ask(Ask.SWAP_FOR, Tr.t("campaign.ask.swap_for", "m" to m.shown(), "item" to shownRule(data, out.id)), new.map { opt(it, shownRule(data, it)) }, m, about = out.id)
                    put(rest.copy(upgrades = rest.upgrades + out.copy(id = b)))
                }
            }
        }
        val items = when (s) {
            "knowledge-of-sciences", "money-can-buy-anything" -> Quartermaster.limited(data, band)
            "imported-wares" -> Quartermaster.imports(data)
            else -> emptyList()
        }
        if (items.isNotEmpty()) {
            val a = ask(Ask.SKILL_ITEM, Tr.t("campaign.ask.limit", "m" to m.shown(), "rule" to shownRule(data, s)), items.map { opt(it, shownRule(data, it)) }, m, about = s)
            put(model(id)!!.let { it.copy(choices = it.choices + (s to a)) }); note("campaign.note.choice", "rule" to "@$s", "item" to "@$a", m = m)
        }
        val tables = CampaignTables.all.skills
        val free = when (s) {
            "walk-with-god" -> tables.values.flatten() - CampaignTables.PATRON + data.rules.keys.filter { it.startsWith("explore-") }
            "sword-of-allah" -> tables.getValue("melee") - CampaignTables.PATRON
            else -> emptyList()
        }.distinct().filter { canLearn(model(id)!!, it) }
        if (free.isNotEmpty()) learn(id, ask(Ask.FREE_SKILL, Tr.t("campaign.ask.free_skill", "m" to m.shown(), "rule" to shownRule(data, s)), free.map { opt(it, shownRule(data, it)) }, m, about = s))
    }

    // ---------- Reinforcements Step (Rulebook p.58) ----------
    private fun reinforcements() {
        val budget = band.threshold(round + 1) - band.models.sumOf { it.value }
        if (budget <= 0) return
        if (ask(Ask.REINFORCE, Tr.t("campaign.ask.reinforce", "n" to budget, "have" to band.strongbox, "kit" to band.arsenal.size),
                listOf(opt(CampaignPhase.NO, Tr.t("campaign.reinforce_no")), opt(CampaignPhase.YES, Tr.t("campaign.reinforce_yes")))) == CampaignPhase.NO) return
        note("campaign.note.reinforced", "n" to budget)
        band = band.copy(arsenal = emptyList(), strongbox = budget)
        if (band.variant == "papal") { band = band.copy(glory = band.glory + 4); note("campaign.note.specialist", "n" to 4) }   // Specialist Force, New Antioch p.16
        reinforced += who
    }

    private fun recruiting() {
        if (who !in phase.reinforced) return
        ask(Ask.RECRUIT, Tr.t("campaign.ask.recruit", "n" to band.strongbox), listOf(opt(CampaignPhase.DONE, Tr.t("campaign.opt.done"))))
        // "Any ducats you do not spend on reinforcements are lost"
        if (band.strongbox > 0) note("campaign.note.lost_ducats", "n" to band.strongbox)
        band = band.copy(strongbox = 0)
    }

    private companion object {
        /** The mark on the other half of a Plutocracy (Rulebook p.46): the same Fireteam. */
        const val PARTNER = "plutocracy"
        /** Who can run a Field Hospital (Rulebook p.70): by entry id. */
        val MEDICS = listOf("combat-medic", "jabirean-alchemist", "sister-of-saint-cosmas")
        /** The circles of the Experience boxes (p.55). */
        val ADVANCES = setOf(2, 4, 7, 10, 13, 17)
        /** A second one is about another warband, or adds nothing: it is not rolled again. */
        val ABOUT_A_FOE_AGAIN = setOf("injury-prominent-scar")
        /** "A Warband can only have one model with this Skill." */
        val ONE_PER_WARBAND = setOf("bad-company", "money-can-buy-anything", "not-of-this-earth", "trickery-and-illusion", "30-pieces-of-silver", "knowledge-of-sciences",
            "logistical-skills", "whats-mine-is-yours", "sultans-favour", "armour-and-equipment-procurement", "melee-weapon-procurement", "ranged-weapon-procurement")
    }
}
