package tc.engine.rules

import kotlinx.serialization.Serializable
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.dice.AttackOdds
import tc.engine.dice.Frac
import tc.engine.dice.Injury
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll

/** Which part of an attack a modifier belongs to. */
enum class Phase { HIT, INJURY, ARMOUR, CRIT }

/** DICE: an extra (+) or removed (-) die. MOD: a flat number added to a total. INFO: a fact with no number. */
enum class Kind { DICE, MOD, INFO }

/** A line the code looks for later, whatever its label says (APP-64: labels are translated). */
enum class LineMark { COVER_IGNORED, IGNORE_ARMOUR, ARMOUR_PIERCING, ARMOUR_CAP }

/** One line of a breakdown: what it is, where it comes from, how much it changes the roll. [ref] (APP-66): the weapon, item or rule id it comes from, whose card a tap opens ([ExplainRefs]). */
@Serializable data class ExplainLine(val label: String, val source: String = "", val amount: Int? = null, val kind: Kind = Kind.INFO, val mark: LineMark? = null, val ref: String? = null)

data class CalcLine(val phase: Phase, val line: ExplainLine)

/** What a roll looks like on the table: `base` dice, `net` extra (+) or removed (-) dice. Net > 0 keeps the highest `base`, net < 0 the lowest. */
@Serializable data class DicePool(val base: Int, val net: Int) {
    val rolled get() = base + kotlin.math.abs(net)
    val keep get() = if (net > 0) "highest" else if (net < 0) "lowest" else "all"
}

/** How good a bar's outcome is for the one making the roll. */
enum class Tone { GOOD, STRONG, WARN, BAD, MISS }

/** One outcome with its chance, drawn as a bar. */
@Serializable data class ExplainBar(val label: String, val p: Double, val tone: Tone)

/** What a step is about: the UI colours it by this, not by its title (APP-64: titles are translated). */
enum class SectionKind { HIT, INJURY, ARMOUR, RESULT, ROLL, CHARGE, OTHER }

/**
 * A step of the calculation (to hit, injury, ...): the lines that make it up and what comes out of it.
 * `pool` draws the dice rolled, `bars` the chances of each outcome, `injuryScale` the Injury Roll result table.
 * APP-163: a section of a roll that was made at the table carries its own `rolled` faces (`kept`: which ones counted); `injury` draws them in the Injury colour.
 */
@Serializable data class ExplainSection(
    val title: String, val lines: List<ExplainLine>, val result: String? = null,
    val pool: DicePool? = null, val bars: List<ExplainBar> = emptyList(), val injuryScale: Boolean = false,
    val kind: SectionKind = SectionKind.OTHER,
    val rolled: List<Int> = emptyList(), val kept: List<Boolean> = emptyList(), val injury: Boolean = false,
)

/** How one chance was worked out. `headline` is the number the player sees on the map. */
@Serializable data class Explanation(val title: String, val headline: String, val sections: List<ExplainSection>)

/** Turns the resolved dice of an attack, a test or a charge into a step-by-step explanation. */
object Explain {
    fun pct(d: Double): String {
        val v = d * 100
        return if (v == 0.0 || v == 100.0) Tr.pct(d, 0) else if (v < 10 || v > 90) Tr.pct(d, 1) else Tr.pct(d, 0)
    }
    private fun pc(f: Frac) = pct(f.toDouble())
    private fun signed(n: Int) = if (n > 0) "+$n" else "$n"
    private fun dice(n: Int) = if (n == 1) Tr.t("explain.die") else Tr.t("explain.dice", "n" to n)

    /** How a net number of extra dice turns into a roll: "roll 3D6 and keep the 2 highest". */
    fun rollText(net: Int, base: Int = 2): String = when {
        net > 0 -> Tr.t("explain.roll_d_and_keep_the", "v" to (base + net), "base" to base)
        net < 0 -> Tr.t("explain.roll_d_and_keep_the_2", "v" to (base + -net), "base" to base)
        else -> Tr.t("explain.roll_d", "base" to base)
    }

    /** The "+N dice, -M dice cancel 1-for-1" line, or null when there is nothing to cancel. */
    private fun cancelLine(lines: List<ExplainLine>, net: Int): ExplainLine? {
        val pos = lines.filter { it.kind == Kind.DICE }.sumOf { maxOf(0, it.amount ?: 0) }
        val neg = lines.filter { it.kind == Kind.DICE }.sumOf { maxOf(0, -(it.amount ?: 0)) }
        if (pos == 0 || neg == 0) return null
        return ExplainLine(Tr.t("explain.extra_and_removed_dice_cancel", "pos" to pos, "neg" to neg, "v" to signed(net)), "", null, Kind.INFO)
    }

    /** The chain of an attack: Success Roll to hit, then the Injury Roll, with every modifier and where it comes from. */
    fun attack(title: String, situation: List<String>, r: ResolvedAttack, o: AttackOdds): Explanation {
        val s = r.spec
        val sections = ArrayList<ExplainSection>()
        if (situation.isNotEmpty()) sections += ExplainSection(Tr.t("explain.situation"), situation.map { ExplainLine(it) })

        // ---- to hit
        val hitLines = r.lines.filter { it.phase == Phase.HIT }.map { it.line }
        val hit = ArrayList<ExplainLine>()
        if (s.autoHit) {
            hit += hitLines.filter { it.kind == Kind.INFO }
            sections += ExplainSection(Tr.t("explain.to_hit"), hit, Tr.t("explain.no_success_roll_the_attack"), kind = SectionKind.HIT)
        } else {
            hit += ExplainLine(Tr.t("explain.success_roll_start_from_dice"), "", null, Kind.INFO)
            hit += hitLines
            cancelLine(hitLines, s.hitNet)?.let { hit += it }
            val p = SuccessRoll.probabilities(s.hitNet, s.critAt)
            hit += ExplainLine(Tr.t("explain.is_a_hit_a_critical", "v" to rollText(s.hitNet), "v2" to (s.critAt - 1), "critAt" to s.critAt), "", null, Kind.INFO)
            val pCrit = p.getValue(RollResult.CRITICAL).toDouble(); val pHitOnly = p.getValue(RollResult.SUCCESS).toDouble()
            sections += ExplainSection(Tr.t("explain.to_hit"), hit,
                Tr.t("explain.net_hit_critical", "v" to (signed(s.hitNet).let { if (s.hitNet == 0) "0" else it }), "v2" to (pc(p.getValue(RollResult.SUCCESS) + p.getValue(RollResult.CRITICAL))), "v3" to pc(p.getValue(RollResult.CRITICAL))),
                pool = DicePool(2, s.hitNet),
                bars = listOf(ExplainBar(Tr.t("explain.miss"), 1.0 - pHitOnly - pCrit, Tone.MISS), ExplainBar(Tr.t("explain.hit_label"), pHitOnly, Tone.GOOD), ExplainBar(Tr.t("explain.critical"), pCrit, Tone.STRONG)), kind = SectionKind.HIT)
        }

        // ---- injury dice
        val base = Injury.base(s.bloodbath, s.deadly, s.agonising)
        val inj = ArrayList<ExplainLine>()
        inj += ExplainLine(Tr.t("explain.injury_roll_start_from_dice", "base" to base, "base" to base) + if (s.agonising) (if (s.bloodbath) " " + Tr.t("explain.agonising_injuries_bloodbath_the_blood") else " " + Tr.t("explain.agonising_injuries_the_blood_markers")) else if (s.bloodbath && s.deadly) " " + Tr.t("explain.deadly_bloodbath") else if (s.bloodbath) " " + Tr.t("explain.bloodbath") else if (s.deadly) " - DEADLY" else "", "", null, Kind.INFO)
        val injLines = r.lines.filter { it.phase == Phase.INJURY }.map { it.line }
        inj += injLines
        cancelLine(injLines, s.injDice)?.let { inj += it }
        inj += ExplainLine("${rollText(s.injDice, base)}", "", null, Kind.INFO)
        val critLines = r.lines.filter { it.phase == Phase.CRIT }.map { it.line }
        if (!s.autoHit) {
            inj += ExplainLine(Tr.n("explain.on_a_critical_hit_injury", s.critBonus), "", null, Kind.INFO)
            inj += critLines
        }
        sections += ExplainSection(Tr.t("explain.injury_dice"), inj, Tr.t("explain.net_injury_dice", "v" to (if (s.injDice == 0) "0" else signed(s.injDice))), pool = DicePool(base, s.injDice), kind = SectionKind.INJURY)

        // ---- armour and modifier
        val arm = ArrayList<ExplainLine>()
        arm += r.lines.filter { it.phase == Phase.ARMOUR }.map { it.line }
        val modLines = arm.filter { it.kind == Kind.MOD }
        val tough = r.targetHasTough
        arm += ExplainLine(Tr.t("explain.injury_total_dice_total", "v" to (signed(s.injMod).let { if (s.injMod == 0) "+0" else it })), "", null, Kind.INFO)
        arm += ExplainLine(Tr.t("explain.total_minor_hit_blood_marker"), "", null, Kind.INFO)
        if (modLines.isEmpty() && arm.none { it.mark == LineMark.ARMOUR_CAP }) arm.add(0, ExplainLine(Tr.t("explain.no_armour_or_modifiers_apply"), "", null, Kind.INFO))
        sections += ExplainSection(Tr.t("explain.armour_and_modifier"), arm, Tr.t("explain.injury_modifier", "v" to (if (s.injMod == 0) "0" else signed(s.injMod))), injuryScale = true, kind = SectionKind.ARMOUR)

        // ---- result
        val res = ArrayList<ExplainLine>()
        res += ExplainLine(Tr.t("explain.hit", "v" to pc(o.pHit)))
        res += ExplainLine(Tr.t("explain.wound_hit_and_at_least", "v" to pc(o.pWound)))
        res += ExplainLine(Tr.t("explain.down_or_worse", "v" to pc(o.pDownOrWorse)))
        res += ExplainLine(Tr.t("explain.out_of_action", "v" to pc(o.pOutOfAction)))
        if (o.pHit > Frac.ZERO) {
            val h = o.pHit.toDouble()
            res += ExplainLine(Tr.t("explain.if_it_hits_wound_down", "v" to (pct(o.pWound.toDouble() / h)), "v2" to (pct(o.pDownOrWorse.toDouble() / h)), "v3" to (pct(o.pOutOfAction.toDouble() / h))))
        }
        if (tough) res += ExplainLine(Tr.t("explain.the_target_is_tough_its"), "", null, Kind.INFO)
        sections += ExplainSection(Tr.t("explain.result"), res, bars = listOf(
            ExplainBar(Tr.t("explain.hit_label"), o.pHit.toDouble(), Tone.GOOD), ExplainBar(Tr.t("explain.wound"), o.pWound.toDouble(), Tone.WARN),
            ExplainBar(Tr.t("explain.down_or_worse_2"), o.pDownOrWorse.toDouble(), Tone.BAD), ExplainBar(Tr.t("explain.out_of_action_2"), o.pOutOfAction.toDouble(), Tone.STRONG)), kind = SectionKind.RESULT)
        return Explanation(title, Tr.t("explain.hit_wound", "v" to pct(o.pHit.toDouble()), "v2" to pct(o.pWound.toDouble())), sections)
    }

    /** A Success Roll test (Risky roll, Aim, Morale...): where its dice come from and what it takes to pass. */
    fun test(title: String, what: String, dice: List<ExplainLine>, net: Int, passes: Double, auto: String? = null): Explanation {
        val sections = ArrayList<ExplainSection>()
        sections += ExplainSection(Tr.t("explain.what_it_is"), listOf(ExplainLine(what)))
        if (auto != null) sections += ExplainSection(Tr.t("explain.roll"), listOf(ExplainLine(auto)), Tr.t("explain.always_succeeds"), kind = SectionKind.ROLL)
        else {
            val lines = ArrayList<ExplainLine>()
            lines += ExplainLine(Tr.t("explain.success_roll_start_from_dice"))
            lines += dice
            cancelLine(dice, net)?.let { lines += it }
            lines += ExplainLine(Tr.t("explain.or_more_succeeds_a_critical", "v" to rollText(net)))
            sections += ExplainSection(Tr.t("explain.roll"), lines, Tr.t("explain.net_to_pass", "v" to (if (net == 0) "0" else signed(net)), "v2" to pct(passes)), pool = DicePool(2, net),
                bars = listOf(ExplainBar(Tr.t("explain.pass"), passes, Tone.GOOD), ExplainBar(Tr.t("explain.fail"), 1.0 - passes, Tone.MISS)), kind = SectionKind.ROLL)
        }
        return Explanation(title, pct(passes), sections)
    }

    /** The Charge Bonus: the distance needed against the Movement plus the bonus dice, and how many of its outcomes get there. */
    fun charge(title: String, needed: Int, move: Int, bonusRule: String, cap: Int, halved: Boolean, outcomes: Int, reaching: Int, extraNotes: List<String> = emptyList()): Explanation {
        val lines = ArrayList<ExplainLine>()
        lines += ExplainLine(Tr.t("explain.distance_to_travel_route_incl"), "", needed, Kind.MOD)
        lines += ExplainLine(Tr.t("explain.movement_characteristic"), "", move, Kind.MOD)
        lines += ExplainLine(bonusRule)
        lines += ExplainLine(Tr.t("explain.move_bonus_is_capped_at", "cap" to cap) + if (halved) Tr.t("explain.then_halved_because_the_model") else "")
        extraNotes.forEach { lines += ExplainLine(it) }
        val extra = maxOf(0, needed - move)
        val ch = if (outcomes == 0) 0.0 else reaching.toDouble() / outcomes
        return Explanation(title, pct(ch), listOf(ExplainSection(Tr.t("explain.charge_bonus"), lines,
            if (extra == 0 && !halved) Tr.t("explain.movement_alone_is_enough_no") else Tr.t("explain.of_bonus_outcomes_reach_the", "reaching" to reaching, "outcomes" to outcomes, "v" to pct(ch)),
            bars = listOf(ExplainBar(Tr.t("explain.reaches_the_target"), ch, Tone.GOOD), ExplainBar(Tr.t("explain.falls_short"), 1.0 - ch, Tone.MISS)), kind = SectionKind.CHARGE)))
    }
}
