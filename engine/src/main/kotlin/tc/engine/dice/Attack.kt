package tc.engine.dice

import tc.engine.platform.Math
import tc.engine.platform.concurrentMap

enum class InjuryOutcome { NO_EFFECT, MINOR_HIT, DOWN, OUT_OF_ACTION }

/**
 * Everything the dice pipeline needs for one attack, already reduced to net numbers by the effect system
 * (Phase 1.4 will build this from attacker, defender, weapon, range and cover).
 *
 * @param hitNet net +/- DICE on the to-hit Success Roll.
 * @param injDice net +/- INJURY DICE before any critical bonus.
 * @param injMod net INJURY MODIFIER after armour (already capped at -3 by the caller).
 * @param critBonus extra INJURY DICE on a critical success (1, or 2 with CRITICAL).
 * @param autoHit true for FLAMETHROWER / Flame Cannon: no roll, cannot crit.
 * @param bloodbath true when 3d6 is used instead of 2d6 for the injury roll.
 */
data class AttackSpec(
    val hitNet: Int,
    val injDice: Int = 0,
    val injMod: Int = 0,
    val critBonus: Int = 1,
    val autoHit: Boolean = false,
    val bloodbath: Boolean = false,
    /** DEADLY: the injury roll uses 3D6 (keeping the best/worst 3) even without a Bloodbath; 4D6 with one. */
    val deadly: Boolean = false,
    /** Agonising Injuries (Torture Instrument): 1D6 instead of 2D6 (2D6 instead of 3D6 for a Bloodbath), single best or worst die; the Blood Markers the roll causes are doubled. */
    val agonising: Boolean = false,
    /** The Success Roll that is a Critical Success (12; lowered by Proud Standard and Pain Amplifier, never below 7). */
    val critAt: Int = 12,
    /** Melt Armour (Tank-Splitter Sword): one Injury die is put aside showing a 6, the rest are rolled, and it counts as a 6. */
    val melt: Boolean = false,
    /** Dragonslayer (campaign, Rulebook p.50): the lowest die of the Injury Roll is changed to a 6. */
    val slayer: Boolean = false,
    /** Luck of the Devil (Piece of Silver): one die of the Success Roll is not rolled and counts as a 6. */
    val hitSix: Boolean = false,
)

/** Exact per-attack odds. `pOutOfAction` is raw, before TOUGH / GOLEM downgrades. */
data class AttackOdds(
    val pHit: Frac,
    val pWound: Frac,        // hit and at least a Minor Hit
    val pDownOrWorse: Frac,
    val pOutOfAction: Frac,
)

data class AttackResult(val hit: Boolean, val critical: Boolean, val injuryTotal: Int?, val outcome: InjuryOutcome)

object Injury {
    fun classify(total: Int): InjuryOutcome = when {
        total >= 9 -> InjuryOutcome.OUT_OF_ACTION
        total >= 7 -> InjuryOutcome.DOWN
        total >= 2 -> InjuryOutcome.MINOR_HIT
        else -> InjuryOutcome.NO_EFFECT
    }

    /** Injury dice kept: 2D6; 3D6 for a Bloodbath or a DEADLY weapon; 4D6 when a DEADLY Injury Roll is converted to a Bloodbath (rulebook p.22). */
    fun base(bloodbath: Boolean, deadly: Boolean = false, agonising: Boolean = false) =
        if (agonising) (if (bloodbath) 2 else 1) else if (bloodbath && deadly) 4 else if (bloodbath || deadly) 3 else 2

    private fun mode(net: Int) = when {
        net > 0 -> Keep.HIGHEST
        net < 0 -> Keep.LOWEST
        else -> Keep.ALL
    }

    /** Distribution of the modified injury total. */
    fun distribution(injDice: Int, mod: Int, bloodbath: Boolean = false, deadly: Boolean = false, agonising: Boolean = false, melt: Boolean = false, slayer: Boolean = false): Dist {
        // APP-177: the AI asks for the same few again and again
        if (injDice !in -64..63 || mod !in -64..63) return worked(injDice, mod, bloodbath, deadly, agonising, melt, slayer)
        val key = ((injDice + 64) shl 12) or ((mod + 64) shl 5) or (if (slayer) 16 else 0) or (if (bloodbath) 8 else 0) or (if (deadly) 4 else 0) or (if (agonising) 2 else 0) or (if (melt) 1 else 0)
        return known.getOrPut(key) { worked(injDice, mod, bloodbath, deadly, agonising, melt, slayer) }
    }
    private val known = concurrentMap<Int, Dist>()
    private fun worked(injDice: Int, mod: Int, bloodbath: Boolean, deadly: Boolean, agonising: Boolean, melt: Boolean, slayer: Boolean): Dist {
        val b = base(bloodbath, deadly, agonising)
        val raw = Pool.distribution(b + Math.abs(injDice), b, mode(injDice), if (melt) 1 else 0, slayer)
        return Dist(raw.probs.mapKeys { it.key + mod })
    }

    fun rollDetailed(injDice: Int, bloodbath: Boolean, rng: Rng, deadly: Boolean = false, agonising: Boolean = false, melt: Boolean = false, slayer: Boolean = false): Pool.Rolled {
        val b = base(bloodbath, deadly, agonising)
        return Pool.rollDetailed(b + Math.abs(injDice), b, mode(injDice), rng, if (melt) 1 else 0, slayer, RollKind.INJURY)
    }

    fun roll(injDice: Int, mod: Int, bloodbath: Boolean, rng: Rng, deadly: Boolean = false, agonising: Boolean = false, melt: Boolean = false, slayer: Boolean = false): Int {
        val b = base(bloodbath, deadly, agonising)
        return Pool.roll(b + Math.abs(injDice), b, mode(injDice), rng, if (melt) 1 else 0, slayer, RollKind.INJURY) + mod
    }
}

object Attacks {
    /** Exact odds for one attack by dice enumeration (the calculator). */
    fun exact(s: AttackSpec): AttackOdds = try { exactRaw(s) } catch (e: ArithmeticException) {
        // So many dice that the exact fractions no longer fit in a Long: the odds are saturated there, so use the nearest pool that does fit.
        var net = s.hitNet; var inj = s.injDice
        var out: AttackOdds? = null
        while (out == null && (net != 0 || inj != 0)) {
            if (net != 0) net += if (net > 0) -1 else 1 else inj += if (inj > 0) -1 else 1
            out = try { exactRaw(s.copy(hitNet = net, injDice = inj)) } catch (e2: ArithmeticException) { null }
        }
        out ?: throw e
    }

    private fun exactRaw(s: AttackSpec): AttackOdds {
        val pPlain: Frac
        val pCrit: Frac
        if (s.autoHit) {
            pPlain = Frac.ONE
            pCrit = Frac.ZERO
        } else {
            val p = SuccessRoll.probabilities(s.hitNet, s.critAt, if (s.hitSix) 1 else 0)
            pPlain = p.getValue(RollResult.SUCCESS)
            pCrit = p.getValue(RollResult.CRITICAL)
        }
        var wound = Frac.ZERO
        var down = Frac.ZERO
        var oa = Frac.ZERO
        for ((p, extra) in listOf(pPlain to 0, pCrit to s.critBonus)) {
            if (p == Frac.ZERO) continue
            val d = Injury.distribution(s.injDice + extra, s.injMod, s.bloodbath, s.deadly, s.agonising, s.melt, s.slayer)
            wound += p * (Frac.ONE - d.probWhere { it <= 1 })
            down += p * d.probWhere { it >= 7 }
            oa += p * d.probWhere { it >= 9 }
        }
        return AttackOdds(pPlain + pCrit, wound, down, oa)
    }

    /** One sampled attack (the simulator), built from the same pools as [exact]. */
    fun sample(s: AttackSpec, rng: Rng): AttackResult {
        val roll = if (s.autoHit) RollResult.SUCCESS else SuccessRoll.roll(s.hitNet, rng, s.critAt)
        if (roll == RollResult.FAILURE) return AttackResult(false, false, null, InjuryOutcome.NO_EFFECT)
        val crit = roll == RollResult.CRITICAL
        val dice = s.injDice + if (crit) s.critBonus else 0
        val total = Injury.roll(dice, s.injMod, s.bloodbath, rng, s.deadly, s.agonising, s.melt, s.slayer)
        return AttackResult(true, crit, total, Injury.classify(total))
    }
}
