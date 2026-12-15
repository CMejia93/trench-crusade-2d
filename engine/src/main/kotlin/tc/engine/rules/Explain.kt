package tc.engine.rules

import tc.engine.dice.AttackOdds
import tc.engine.dice.Frac
import tc.engine.dice.Injury
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll
import java.util.Locale

/** Which part of an attack a modifier belongs to. */
enum class Phase { HIT, INJURY, ARMOUR, CRIT }

/** DICE: an extra (+) or removed (-) die. MOD: a flat number added to a total. INFO: a fact with no number. */
enum class Kind { DICE, MOD, INFO }

/** A line the code looks for later, whatever its label says (APP-64: labels are translated). */
enum class LineMark { COVER_IGNORED, IGNORE_ARMOUR, ARMOUR_PIERCING, ARMOUR_CAP }

/** One line of a breakdown: what it is, where it comes from, how much it changes the roll. */
data class ExplainLine(val label: String, val source: String = "", val amount: Int? = null, val kind: Kind = Kind.INFO, val mark: LineMark? = null)

data class CalcLine(val phase: Phase, val line: ExplainLine)

/** What a roll looks like on the table: `base` dice, `net` extra (+) or removed (-) dice. Net > 0 keeps the highest `base`, net < 0 the lowest. */
data class DicePool(val base: Int, val net: Int) {
    val rolled get() = base + kotlin.math.abs(net)
    val keep get() = if (net > 0) "highest" else if (net < 0) "lowest" else "all"
}

/** How good a bar's outcome is for the one making the roll. */
enum class Tone { GOOD, STRONG, WARN, BAD, MISS }

/** One outcome with its chance, drawn as a bar. */
data class ExplainBar(val label: String, val p: Double, val tone: Tone)

/** What a step is about: the UI colours it by this, not by its title (APP-64: titles are translated). */
enum class SectionKind { HIT, INJURY, ARMOUR, RESULT, ROLL, CHARGE, OTHER }

/**
 * A step of the calculation (to hit, injury, ...): the lines that make it up and what comes out of it.
 * `pool` draws the dice rolled, `bars` the chances of each outcome, `injuryScale` the Injury Roll result table.
 */
data class ExplainSection(
    val title: String, val lines: List<ExplainLine>, val result: String? = null,
    val pool: DicePool? = null, val bars: List<ExplainBar> = emptyList(), val injuryScale: Boolean = false,
    val kind: SectionKind = SectionKind.OTHER,
)

/** How one chance was worked out. `headline` is the number the player sees on the map. */
data class Explanation(val title: String, val headline: String, val sections: List<ExplainSection>)

/** Turns the resolved dice of an attack, a test or a charge into a step-by-step explanation. */
object Explain {
    fun pct(d: Double): String {
        val v = d * 100
        return if (v == 0.0 || v == 100.0) "${v.toInt()}%" else if (v < 10 || v > 90) String.format(Locale.ROOT, "%.1f%%", v) else String.format(Locale.ROOT, "%.0f%%", v)
    }
    private fun pc(f: Frac) = pct(f.toDouble())
    private fun signed(n: Int) = if (n > 0) "+$n" else "$n"
    private fun dice(n: Int) = if (n == 1) "1 die" else "$n dice"

    /** How a net number of extra dice turns into a roll: "roll 3D6 and keep the 2 highest". */
    fun rollText(net: Int, base: Int = 2): String = when {
        net > 0 -> "Roll ${base + net}D6 and keep the $base highest"
        net < 0 -> "Roll ${base + -net}D6 and keep the $base lowest"
        else -> "Roll ${base}D6"
    }

    /** The "+N dice, -M dice cancel 1-for-1" line, or null when there is nothing to cancel. */
    private fun cancelLine(lines: List<ExplainLine>, net: Int): ExplainLine? {
        val pos = lines.filter { it.kind == Kind.DICE }.sumOf { maxOf(0, it.amount ?: 0) }
        val neg = lines.filter { it.kind == Kind.DICE }.sumOf { maxOf(0, -(it.amount ?: 0)) }
        if (pos == 0 || neg == 0) return null
        return ExplainLine("$pos extra and $neg removed dice cancel one-for-one: net ${signed(net)}", "", null, Kind.INFO)
    }

    /** The chain of an attack: Success Roll to hit, then the Injury Roll, with every modifier and where it comes from. */
    fun attack(title: String, situation: List<String>, r: ResolvedAttack, o: AttackOdds): Explanation {
        val s = r.spec
        val sections = ArrayList<ExplainSection>()
        if (situation.isNotEmpty()) sections += ExplainSection("Situation", situation.map { ExplainLine(it) })

        // ---- to hit
        val hitLines = r.lines.filter { it.phase == Phase.HIT }.map { it.line }
        val hit = ArrayList<ExplainLine>()
        if (s.autoHit) {
            hit += hitLines.filter { it.kind == Kind.INFO }
            sections += ExplainSection("1 · To hit", hit, "No Success Roll: the attack always hits (and cannot be a critical).", kind = SectionKind.HIT)
        } else {
            hit += ExplainLine("Success Roll: start from 2 dice (2D6)", "", null, Kind.INFO)
            hit += hitLines
            cancelLine(hitLines, s.hitNet)?.let { hit += it }
            val p = SuccessRoll.probabilities(s.hitNet, s.critAt)
            hit += ExplainLine("${rollText(s.hitNet)}; 7-${s.critAt - 1} is a hit, ${s.critAt}+ a critical hit, 2-6 a miss", "", null, Kind.INFO)
            val pCrit = p.getValue(RollResult.CRITICAL).toDouble(); val pHitOnly = p.getValue(RollResult.SUCCESS).toDouble()
            sections += ExplainSection("1 · To hit", hit,
                "Net ${signed(s.hitNet).let { if (s.hitNet == 0) "0" else it }} → hit ${pc(p.getValue(RollResult.SUCCESS) + p.getValue(RollResult.CRITICAL))} (critical ${pc(p.getValue(RollResult.CRITICAL))})",
                pool = DicePool(2, s.hitNet),
                bars = listOf(ExplainBar("Miss", 1.0 - pHitOnly - pCrit, Tone.MISS), ExplainBar("Hit", pHitOnly, Tone.GOOD), ExplainBar("Critical", pCrit, Tone.STRONG)), kind = SectionKind.HIT)
        }

        // ---- injury dice
        val base = Injury.base(s.bloodbath, s.deadly, s.agonising)
        val inj = ArrayList<ExplainLine>()
        inj += ExplainLine("Injury Roll: start from $base dice (${base}D6)" + if (s.agonising) (if (s.bloodbath) " - Agonising Injuries Bloodbath (the Blood Markers it causes are doubled)" else " - Agonising Injuries (the Blood Markers it causes are doubled)") else if (s.bloodbath && s.deadly) " - DEADLY Bloodbath" else if (s.bloodbath) " - Bloodbath" else if (s.deadly) " - DEADLY" else "", "", null, Kind.INFO)
        val injLines = r.lines.filter { it.phase == Phase.INJURY }.map { it.line }
        inj += injLines
        cancelLine(injLines, s.injDice)?.let { inj += it }
        inj += ExplainLine("${rollText(s.injDice, base)}", "", null, Kind.INFO)
        val critLines = r.lines.filter { it.phase == Phase.CRIT }.map { it.line }
        if (!s.autoHit) {
            inj += ExplainLine("On a critical hit: +${s.critBonus} injury ${if (s.critBonus == 1) "die" else "dice"}", "", null, Kind.INFO)
            inj += critLines
        }
        sections += ExplainSection("2 · Injury dice", inj, "Net ${if (s.injDice == 0) "0" else signed(s.injDice)} injury dice", pool = DicePool(base, s.injDice), kind = SectionKind.INJURY)

        // ---- armour and modifier
        val arm = ArrayList<ExplainLine>()
        arm += r.lines.filter { it.phase == Phase.ARMOUR }.map { it.line }
        val modLines = arm.filter { it.kind == Kind.MOD }
        val tough = r.targetHasTough
        arm += ExplainLine("Injury total = dice total ${signed(s.injMod).let { if (s.injMod == 0) "+0" else it }}", "", null, Kind.INFO)
        arm += ExplainLine("Total 2-6 Minor Hit (Blood Marker) · 7-8 Down · 9+ Out of Action · 1 or less no effect", "", null, Kind.INFO)
        if (modLines.isEmpty() && arm.none { it.mark == LineMark.ARMOUR_CAP }) arm.add(0, ExplainLine("No armour or modifiers apply", "", null, Kind.INFO))
        sections += ExplainSection("3 · Armour and modifier", arm, "Injury modifier ${if (s.injMod == 0) "0" else signed(s.injMod)}", injuryScale = true, kind = SectionKind.ARMOUR)

        // ---- result
        val res = ArrayList<ExplainLine>()
        res += ExplainLine("Hit: ${pc(o.pHit)}")
        res += ExplainLine("Wound (hit and at least a Minor Hit): ${pc(o.pWound)}")
        res += ExplainLine("Down or worse: ${pc(o.pDownOrWorse)}")
        res += ExplainLine("Out of Action: ${pc(o.pOutOfAction)}")
        if (o.pHit > Frac.ZERO) {
            val h = o.pHit.toDouble()
            res += ExplainLine("If it hits: wound ${pct(o.pWound.toDouble() / h)}, down or worse ${pct(o.pDownOrWorse.toDouble() / h)}, out ${pct(o.pOutOfAction.toDouble() / h)}")
        }
        if (tough) res += ExplainLine("The target is TOUGH: its first Out of Action becomes Down (not included above)", "", null, Kind.INFO)
        sections += ExplainSection("Result", res, bars = listOf(
            ExplainBar("Hit", o.pHit.toDouble(), Tone.GOOD), ExplainBar("Wound", o.pWound.toDouble(), Tone.WARN),
            ExplainBar("Down or worse", o.pDownOrWorse.toDouble(), Tone.BAD), ExplainBar("Out of Action", o.pOutOfAction.toDouble(), Tone.STRONG)), kind = SectionKind.RESULT)
        return Explanation(title, "${pct(o.pHit.toDouble())} hit · ${pct(o.pWound.toDouble())} wound", sections)
    }

    /** A Success Roll test (Risky roll, Aim, Morale...): where its dice come from and what it takes to pass. */
    fun test(title: String, what: String, dice: List<ExplainLine>, net: Int, passes: Double, auto: String? = null): Explanation {
        val sections = ArrayList<ExplainSection>()
        sections += ExplainSection("What it is", listOf(ExplainLine(what)))
        if (auto != null) sections += ExplainSection("Roll", listOf(ExplainLine(auto)), "Always succeeds", kind = SectionKind.ROLL)
        else {
            val lines = ArrayList<ExplainLine>()
            lines += ExplainLine("Success Roll: start from 2 dice (2D6)")
            lines += dice
            cancelLine(dice, net)?.let { lines += it }
            lines += ExplainLine("${rollText(net)}; 7 or more succeeds (a critical is not needed)")
            sections += ExplainSection("Roll", lines, "Net ${if (net == 0) "0" else signed(net)} → ${pct(passes)} to pass", pool = DicePool(2, net),
                bars = listOf(ExplainBar("Pass", passes, Tone.GOOD), ExplainBar("Fail", 1.0 - passes, Tone.MISS)), kind = SectionKind.ROLL)
        }
        return Explanation(title, pct(passes), sections)
    }

    /** The Charge Bonus: the distance needed against the Movement plus the bonus dice, and how many of its outcomes get there. */
    fun charge(title: String, needed: Int, move: Int, bonusRule: String, cap: Int, halved: Boolean, outcomes: Int, reaching: Int, extraNotes: List<String> = emptyList()): Explanation {
        val lines = ArrayList<ExplainLine>()
        lines += ExplainLine("Distance to travel (route incl. difficult ground and climbs)", "", needed, Kind.MOD)
        lines += ExplainLine("Movement Characteristic", "", move, Kind.MOD)
        lines += ExplainLine(bonusRule)
        lines += ExplainLine("Move + bonus is capped at $cap\"" + if (halved) ", then halved because the model is standing up" else "")
        extraNotes.forEach { lines += ExplainLine(it) }
        val extra = maxOf(0, needed - move)
        val ch = if (outcomes == 0) 0.0 else reaching.toDouble() / outcomes
        return Explanation(title, pct(ch), listOf(ExplainSection("Charge Bonus", lines,
            if (extra == 0 && !halved) "Movement alone is enough: no bonus needed" else "$reaching of $outcomes bonus outcomes reach the target → ${pct(ch)}",
            bars = listOf(ExplainBar("Reaches the target", ch, Tone.GOOD), ExplainBar("Falls short", 1.0 - ch, Tone.MISS)), kind = SectionKind.CHARGE)))
    }
}
