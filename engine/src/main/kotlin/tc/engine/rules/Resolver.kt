package tc.engine.rules

import tc.engine.data.*
import tc.engine.dice.AttackOdds
import tc.engine.dice.AttackSpec
import tc.engine.dice.Attacks

enum class RangeBand { SHORT, LONG }

/** One attack to evaluate: who, with what, against whom, in what situation. */
data class AttackContext(
    val attackerId: String,
    val weaponId: String,
    val defenderId: String,
    val range: RangeBand = RangeBand.SHORT,
    val targetInCover: Boolean = false,
    val targetDown: Boolean = false,
    val attackerDown: Boolean = false,
    val attackerCharged: Boolean = false,
    val bloodbath: Boolean = false,
    /** The target has already been Activated this Turn. */
    val targetActivated: Boolean = false,
    /** Net DICE from Sin auras on the attacker (Aura of Wrath +1 for melee, Aura of Gluttony -1). */
    val hitAdjust: Int = 0,
    /** Aura of Lust: the target's non-IMPERVIOUS armour is negated. */
    val armourNegated: Boolean = false,
    /** Melee only: the attacker just made a successful Diving Charge (+1 DICE on this attack). */
    val divingCharge: Boolean = false,
    /** False when the target is DEMONIC or BLACK GRAIL (Finish the Fallen does not apply). */
    val targetLiving: Boolean = true,
    /** The attack ignores armour whatever the weapon says (Bull's Eye, Liquid Fire on a Critical Success). */
    val forceIgnoreArmour: Boolean = false,
    val forceArmourPiercing: Boolean = false,
    /** The attack is the second one of a Fight ACTION made with an Off-Hand Weapon (-1 DICE unless the model has IGNORE OFF-HAND). */
    val offHand: Boolean = false,
    /** Onward Christian Soldiers: the attacker has NEGATE FEAR from a Trench Cleric's aura. */
    val negateFearAura: Boolean = false,
    /** When true the weapon must be in the attacker's loadout. Turn off for what-if checks. */
    val enforceLoadout: Boolean = true,
    /** The attack profile when it is not in the weapon list: an ACTION ability that makes a Ranged Attack of its own (Hellfire Spit). Null for every weapon. */
    val profile: WeaponDef? = null,
    /** What `hitAdjust` is made of (label, net DICE), for the calculation breakdown. Empty = unknown. */
    val hitParts: List<Pair<String, Int>> = emptyList(),
    /** Extra INJURY DICE from rules of the attacker (label, net dice), e.g. the Herodic Hammer's Beneath Me. */
    val injParts: List<Pair<String, Int>> = emptyList(),
    /** Rolls by which the Critical Success roll is lowered (Proud Standard 1; the Vivisector's Pain Amplifier 1 per Blood Marker on the target), with their reasons. */
    val critParts: List<Pair<String, Int>> = emptyList(),
    /** Effects borrowed for this one attack (the Lying Knife's Mercurial Blade), counted as the attacker's own. */
    val extraEffects: List<Effect> = emptyList(),
    /** Where the `extraEffects` come from, for the breakdown. */
    val extraEffectsLabel: String = "Mercurial Blade",
    /** The attack targets a point on the battlefield, not a model (a BLAST weapon, Rulebook p.24): no defender rules apply to the Success Roll. */
    val pointTarget: Boolean = false,
)

/** The reduced attack plus a human-readable list of every modifier that was applied. */
data class ResolvedAttack(
    val spec: AttackSpec,
    val breakdown: List<String>,
    /** True if the target has TOUGH: its first Out of Action result becomes Down (not applied to the odds). */
    val targetHasTough: Boolean,
    /** The same modifiers as `breakdown`, structured: which phase of the attack, where it comes from, how much. */
    val lines: List<CalcLine> = emptyList(),
)

data class CalcResult(val resolved: ResolvedAttack, val odds: AttackOdds)

object Resolver {
    private const val ARMOUR_CAP = 3

    fun resolve(data: GameData, ctx: AttackContext): ResolvedAttack {
        val attacker = data.model(ctx.attackerId)
        val defender = data.model(ctx.defenderId)
        val weapon = ctx.profile ?: data.weapon(ctx.weaponId)
        require(!ctx.enforceLoadout || data.weaponsOf(attacker).any { it.id == ctx.weaponId }) {
            "${attacker.name} does not carry ${weapon.name}"
        }
        val ranged = weapon.kind == WeaponKind.RANGED
        val log = mutableListOf<String>()
        val lines = mutableListOf<CalcLine>()
        fun add(phase: Phase, label: String, source: String, amount: Int?, kind: Kind, text: String? = null, mark: LineMark? = null) {
            lines += CalcLine(phase, ExplainLine(label, source, amount, kind, mark))
            if (text != null) log += text
        }

        // Effects in play, each tagged with where it came from.
        class Src(val label: String, val e: Effect, val owner: String)
        // Bypass Shield (the Shotel): a Melee Attack with it ignores the -INJURY MODIFIER of the target's Shield; the Shield's other rules (Cover, ...) still apply.
        val bypassShield = !ranged && "BYPASS SHIELD" in weapon.tags
        fun sources(owner: ModelDef, scopes: Set<Scope>, weapons: List<WeaponDef>, usedWeapon: WeaponDef?, bypass: Boolean = false): List<Src> =
            (weapons.map { it.name to it.effects } +
                // Ammunition only works on the one weapon it was bound to at deployment.
                data.gearOf(owner)
                    .filter { "AMMUNITION" !in it.tags || (usedWeapon != null && owner.ammoOn[it.id] == usedWeapon.id) }
                    .map { g -> g.name to (if (bypass && "SHIELD" in g.tags) g.effects.filter { it.stat != Stat.ARMOUR } else g.effects) } +
                data.abilitiesOf(owner).map { it.name to it.effects })
                .flatMap { (n, es) -> es.filter { it.scope in scopes }.map { Src(n, it, owner.name) } }

        val atkSrc = sources(attacker, setOf(Scope.ATTACKING, Scope.ALWAYS), listOf(weapon), weapon) +
            ctx.extraEffects.filter { it.scope == Scope.ATTACKING || it.scope == Scope.ALWAYS }.map { Src(ctx.extraEffectsLabel, it, attacker.name) }
        val defSrc = if (ctx.pointTarget) emptyList() else sources(defender, setOf(Scope.DEFENDING, Scope.ALWAYS), data.weaponsOf(defender), null, bypassShield)

        val targetTough = defSrc.any { it.e.stat == Stat.TOUGH }

        fun holds(c: Cond) = when (c) {
            Cond.RANGED -> ranged
            Cond.MELEE -> !ranged
            Cond.LONG_RANGE -> ranged && ctx.range == RangeBand.LONG
            Cond.SHORT_RANGE -> ranged && ctx.range == RangeBand.SHORT
            Cond.TARGET_IN_COVER -> ctx.targetInCover
            Cond.TARGET_DOWN -> ctx.targetDown
            Cond.ATTACKER_DOWN -> ctx.attackerDown
            Cond.CHARGED -> ctx.attackerCharged
            Cond.TARGET_TOUGH -> targetTough
            Cond.TARGET_NOT_ACTIVATED -> !ctx.targetActivated
            Cond.TARGET_LIVING -> ctx.targetLiving
            Cond.LIGHT_WEAPON -> "HEAVY" !in weapon.tags && "GRENADE" !in weapon.tags
        }

        val active = (atkSrc + defSrc).filter { s -> s.e.conditions.all(::holds) }
        fun sum(stat: Stat) = active.filter { it.e.stat == stat }.sumOf { it.e.amount }
        fun has(stat: Stat) = active.any { it.e.stat == stat }
        fun src(stat: Stat) = active.firstOrNull { it.e.stat == stat }?.let { "${it.label} (${it.owner})" } ?: ""
        fun whenText(e: Effect) = if (e.conditions.isEmpty()) "" else " when " + e.conditions.joinToString(" and ") { c -> c.name.lowercase().replace('_', ' ') }
        fun note(stat: Stat) = active.filter { it.e.stat == stat }.forEach {
            val (phase, kind, what) = when (stat) {
                Stat.HIT_DICE -> Triple(Phase.HIT, Kind.DICE, "to-hit dice")
                Stat.INJ_DICE -> Triple(Phase.INJURY, Kind.DICE, "injury dice")
                Stat.INJ_MOD -> Triple(Phase.ARMOUR, Kind.MOD, "injury modifier")
                else -> Triple(Phase.CRIT, Kind.DICE, "extra injury dice on a critical")
            }
            add(phase, what + whenText(it.e), "${it.label} (${it.owner})", it.e.amount, kind, "${if (it.e.amount >= 0) "+" else ""}${it.e.amount} ${stat.name} (${it.label})")
        }

        // --- to hit ---
        // an attack that hits automatically (the Martyrdom Device, SIM-2) needs no Ranged / Melee stat
        var hit = (if (ranged) attacker.ranged else attacker.melee) ?: (if (weapon.effects.any { it.stat == Stat.AUTO_HIT }) 0 else null)
            ?: error("${attacker.name} has no ${if (ranged) "Ranged" else "Melee"} stat")
        add(Phase.HIT, "${if (ranged) "Ranged" else "Melee"} stat", attacker.name, hit, Kind.DICE, "${signed(hit)} ${if (ranged) "Ranged" else "Melee"} stat (${attacker.name})")
        note(Stat.HIT_DICE); hit += sum(Stat.HIT_DICE)

        val shotgun = has(Stat.SHOTGUN)
        val inverted = has(Stat.UNNATURAL_INVERSION)
        val rangeCover = if (inverted) +1 else -1
        val inv = if (inverted) " (Unnatural Inversion: bonus instead of penalty)" else ""
        if (ranged && ctx.range == RangeBand.LONG && !has(Stat.IGNORE_LONG_RANGE) && !shotgun) { hit += rangeCover; add(Phase.HIT, "Long range (beyond half the weapon's range)$inv", "", rangeCover, Kind.DICE, "${signed(rangeCover)} HIT_DICE (long range${if (inverted) ", Unnatural Inversion" else ""})") }
        else if (ranged && ctx.range == RangeBand.LONG) add(Phase.HIT, "Long-range penalty ignored", if (shotgun) "SHOTGUN" else src(Stat.IGNORE_LONG_RANGE), null, Kind.INFO)
        // Cover (ranged) and Defended Obstacle (melee) are the same -1 DICE for a target in cover from the attacker (rulebook p.21); IGNORE COVER lifts the ranged one.
        val coverName = if (ranged) "Target in cover" else "Defended Obstacle (target in cover)"
        if (ctx.targetInCover && !(ranged && has(Stat.IGNORE_COVER))) { hit += rangeCover; add(Phase.HIT, "$coverName$inv", "", rangeCover, Kind.DICE, "${signed(rangeCover)} HIT_DICE (${coverName.replaceFirstChar { it.lowercase() }}${if (inverted) ", Unnatural Inversion" else ""})") }
        else if (ranged && ctx.targetInCover) add(Phase.HIT, "Cover ignored", src(Stat.IGNORE_COVER), null, Kind.INFO, mark = LineMark.COVER_IGNORED)
        if (ctx.hitAdjust != 0) {
            hit += ctx.hitAdjust
            if (ctx.hitParts.isNotEmpty() && ctx.hitParts.sumOf { it.second } == ctx.hitAdjust)
                ctx.hitParts.forEach { (l, n) -> add(Phase.HIT, l, "", n, Kind.DICE, "${signed(n)} HIT_DICE ($l)") }
            else add(Phase.HIT, "Aura / Aim", "", ctx.hitAdjust, Kind.DICE, "${signed(ctx.hitAdjust)} HIT_DICE (aura / Aim)")
        }
        if (!ranged && ctx.divingCharge) { hit += 1; add(Phase.HIT, "Diving Charge", "", 1, Kind.DICE, "+1 HIT_DICE (Diving Charge)") }
        if (ctx.offHand) { hit -= 1; add(Phase.HIT, "Off-Hand Weapon (second attack of a Fight ACTION)", "", -1, Kind.DICE, "-1 HIT_DICE (Off-Hand Weapon)") }
        // SIM-2: Flail/Scourge, Unwieldy (Rulebook Battlekit): its +1 DICE does not apply when it is used as an Off-Hand Weapon
        if (ctx.offHand && weapon.id == "flail-scourge") { hit -= 1; add(Phase.HIT, "Unwieldy: no +1 DICE as an Off-Hand Weapon", "", -1, Kind.DICE, "-1 HIT_DICE (Unwieldy)") }
        if (ctx.attackerDown) { hit -= 1; add(Phase.HIT, "Attacker is Down", "", -1, Kind.DICE, "-1 HIT_DICE (attacker Down)") }
        val atkFear = atkSrc.any { it.e.stat == Stat.FEAR }
        val atkNegate = ctx.negateFearAura || atkSrc.any { it.e.stat == Stat.NEGATE_FEAR }
        val defFear = defSrc.any { it.e.stat == Stat.FEAR }
        if (!ranged && defFear && !atkFear && !atkNegate) { hit -= 1; add(Phase.HIT, "Target causes FEAR", src(Stat.FEAR), -1, Kind.DICE, "-1 HIT_DICE (target FEAR)") }
        else if (!ranged && defFear) add(Phase.HIT, "Target's FEAR cancelled (attacker has FEAR or NEGATE FEAR)", "", null, Kind.INFO, "target FEAR cancelled")

        // An auto-hit attack makes no to-hit roll, so no to-hit modifier can apply.
        if (has(Stat.AUTO_HIT)) { hit = 0; add(Phase.HIT, "Auto hit: no to-hit roll, so no to-hit dice count", src(Stat.AUTO_HIT), null, Kind.INFO, "to-hit dice ignored (auto hit)") }

        // --- injury ---
        var injDice = sum(Stat.INJ_DICE); note(Stat.INJ_DICE)
        if (ranged && ctx.range == RangeBand.LONG && shotgun) { injDice -= 1; add(Phase.INJURY, "SHOTGUN at long range", src(Stat.SHOTGUN), -1, Kind.DICE, "-1 INJ_DICE (SHOTGUN at long range)") }
        if (ctx.extraEffects.any { it.stat == Stat.DEADLY }) add(Phase.INJURY, "${ctx.extraEffectsLabel}: DEADLY", "", null, Kind.INFO, "DEADLY (${ctx.extraEffectsLabel})")
        for ((l, n) in ctx.injParts) { injDice += n; add(Phase.INJURY, l, "", n, Kind.DICE, "${signed(n)} INJ_DICE ($l)") }
        if (!ranged && ctx.targetDown) { injDice += 1; add(Phase.INJURY, "Melee attack against a Down target", "", 1, Kind.DICE, "+1 INJ_DICE (melee vs Down target)") }

        if (bypassShield && data.gearOf(defender).any { "SHIELD" in it.tags && it.effects.any { e -> e.stat == Stat.ARMOUR } })
            add(Phase.ARMOUR, "Bypass Shield: the Shield's injury modifier is ignored", weapon.name, null, Kind.INFO, "Bypass Shield: the Shield's modifier is ignored")
        var armour = defender.armour + sum(Stat.ARMOUR)
        if (defender.armour > 0) add(Phase.ARMOUR, "Armour Characteristic", defender.name, -defender.armour, Kind.MOD)
        active.filter { it.e.stat == Stat.ARMOUR }.forEach { add(Phase.ARMOUR, "armour" + whenText(it.e), "${it.label} (${it.owner})", -it.e.amount, Kind.MOD) }
        if (armour > 0) log += "armour $armour (${defender.name})"
        if (ctx.armourNegated && armour > 0) { armour = 0; add(Phase.ARMOUR, "Armour negated", "Penetrating Gaze", null, Kind.INFO, "Penetrating Gaze: armour negated") }
        val impervious = sum(Stat.IMPERVIOUS_ARMOUR)
        if (has(Stat.IGNORE_ARMOUR) || ctx.forceIgnoreArmour) { armour = 0; add(Phase.ARMOUR, "IGNORE ARMOUR: the target's armour counts as 0", src(Stat.IGNORE_ARMOUR), null, Kind.INFO, "IGNORE ARMOUR: armour 0", LineMark.IGNORE_ARMOUR) }
        else if (has(Stat.ARMOUR_PIERCING) || ctx.forceArmourPiercing) { armour = maxOf(0, armour - 1); add(Phase.ARMOUR, "ARMOUR PIERCING: armour reduced by 1 (now $armour)", src(Stat.ARMOUR_PIERCING), null, Kind.INFO, "ARMOUR PIERCING: armour $armour", LineMark.ARMOUR_PIERCING) }
        if (impervious > 0) { armour += impervious; add(Phase.ARMOUR, "IMPERVIOUS armour (not reduced by IGNORE ARMOUR or ARMOUR PIERCING)", src(Stat.IMPERVIOUS_ARMOUR), -impervious, Kind.MOD, "IMPERVIOUS armour $impervious (not reduced)") }

        note(Stat.INJ_MOD)
        val rawMod = sum(Stat.INJ_MOD) - armour
        val injMod = maxOf(rawMod, -ARMOUR_CAP)
        if (injMod != rawMod) add(Phase.ARMOUR, "Cap: the injury modifier can never be worse than -$ARMOUR_CAP (it was $rawMod)", "", null, Kind.INFO, "injury modifier capped at -$ARMOUR_CAP (was $rawMod)", LineMark.ARMOUR_CAP)

        note(Stat.CRIT_BONUS)
        val crit = 1 + sum(Stat.CRIT_BONUS)
        val auto = has(Stat.AUTO_HIT)
        if (auto) add(Phase.HIT, "AUTO HIT: no roll, cannot be a critical", "", null, Kind.INFO, "AUTO HIT (no roll, cannot crit)")

        val critAt = (12 - ctx.critParts.sumOf { it.second }).coerceIn(7, 12)
        if (critAt != 12 && !auto) add(Phase.HIT, "Critical Success on a roll of $critAt+ (${ctx.critParts.joinToString { it.first }})", "", null, Kind.INFO, "critical on $critAt+")
        // Melt Armour (Tank-Splitter Sword): against a target with an Armour Characteristic of -1 or worse, wearing Armour or carrying a Shield, one Injury die counts as a 6.
        val melt = !ranged && "MELT ARMOUR" in weapon.tags && (defender.armour > 0 || data.gearOf(defender).any { "ARMOUR" in it.tags || "SHIELD" in it.tags })
        if (melt) add(Phase.INJURY, "Melt Armour: one Injury die counts as a 6", weapon.name, null, Kind.INFO, "Melt Armour: one INJURY die counts as a 6")
        val spec = AttackSpec(hit, injDice, injMod, crit, auto, ctx.bloodbath, deadly = has(Stat.DEADLY), agonising = has(Stat.AGONISING), critAt = critAt, melt = melt)
        return ResolvedAttack(spec, log, targetTough, lines)
    }

    fun hasTough(data: GameData, modelId: String): Boolean {
        val m = data.model(modelId)
        return (data.gearOf(m).flatMap { it.effects } + data.abilitiesOf(m).flatMap { it.effects }).any { it.stat == Stat.TOUGH }
    }

    /** Armour a model has against any injury (falls, hazards): its Armour Characteristic plus unconditional ARMOUR effects. */
    fun armourOf(data: GameData, modelId: String): Int {
        val m = data.model(modelId)
        val effects = data.gearOf(m).filter { "AMMUNITION" !in it.tags }.flatMap { it.effects } + data.abilitiesOf(m).flatMap { it.effects }
        return m.armour + effects.filter { (it.stat == Stat.ARMOUR || it.stat == Stat.IMPERVIOUS_ARMOUR) && it.conditions.isEmpty() && it.scope != Scope.ATTACKING }.sumOf { it.amount }
    }

    private fun signed(n: Int) = if (n >= 0) "+$n" else "$n"
}

object Calculator {
    /** Resolves the context to dice, then computes exact odds. */
    fun duel(data: GameData, ctx: AttackContext): CalcResult {
        val r = Resolver.resolve(data, ctx)
        return CalcResult(r, Attacks.exact(r.spec))
    }
}
