package tc.engine.rules

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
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
    /** The attacker stands high enough for the Elevated Position modifier (Rulebook p.21), and its weapon ignores it (RULES-7). */
    val elevatedIgnored: Boolean = false,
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
    /** FEAR the attacker or the defender has for this Turn only (Divine Protection, Rulebook p.50). */
    val attackerFear: Boolean = false,
    val defenderFear: Boolean = false,
    /** The attacker stands on its target, the Dragon, and ignores its Inexorable (Living Battlefield, Rulebook p.87). */
    val fromItsBack: Boolean = false,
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
    private const val INEXORABLE = "inexorable"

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
        fun add(phase: Phase, label: String, source: String, amount: Int?, kind: Kind, text: String? = null, mark: LineMark? = null, ref: String? = null) {
            lines += CalcLine(phase, ExplainLine(label, source, amount, kind, mark, ref))
            if (text != null) log += text
        }

        // Effects in play, each tagged with where it came from.
        class Src(val label: String, val e: Effect, val owner: String, val ref: String?)
        // Bypass Shield (the Shotel): a Melee Attack with it ignores the -INJURY MODIFIER of the target's Shield; the Shield's other rules (Cover, ...) still apply.
        val bypassShield = !ranged && "BYPASS SHIELD" in weapon.tags
        fun sources(owner: ModelDef, scopes: Set<Scope>, weapons: List<WeaponDef>, usedWeapon: WeaponDef?, bypass: Boolean = false): List<Src> =
            (weapons.map { Triple(it.name, it.id, it.effects) } +
                // Ammunition only works on the one weapon it was bound to at deployment.
                data.gearOf(owner)
                    .filter { "AMMUNITION" !in it.tags || (usedWeapon != null && owner.ammoOn[it.id] == usedWeapon.id) }
                    .map { g -> Triple(g.name, g.id, if (bypass && "SHIELD" in g.tags) g.effects.filter { it.stat != Stat.ARMOUR } else g.effects) } +
                data.abilitiesOf(owner).map { Triple(it.name, it.id, it.effects) })
                .flatMap { (n, id, es) -> es.filter { it.scope in scopes }.map { Src(n, it, owner.name, id) } }

        val atkSrc = sources(attacker, setOf(Scope.ATTACKING, Scope.ALWAYS), listOf(weapon), weapon) +
            ctx.extraEffects.filter { it.scope == Scope.ATTACKING || it.scope == Scope.ALWAYS }.map { Src(ctx.extraEffectsLabel, it, attacker.name, null) }
        val defSrc = if (ctx.pointTarget) emptyList() else sources(defender, setOf(Scope.DEFENDING, Scope.ALWAYS), data.weaponsOf(defender), null, bypassShield).filterNot { ctx.fromItsBack && it.ref == INEXORABLE }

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
            Cond.TARGET_UNHOLY -> !ctx.targetLiving && !ctx.pointTarget
            Cond.LIGHT_WEAPON -> "HEAVY" !in weapon.tags && "GRENADE" !in weapon.tags
        }

        val met = (atkSrc + defSrc).filter { s -> s.e.conditions.all(::holds) }
        // Shadow Stalker (Rulebook p.57): only "if the attack would have the Long Range Ranged Attack modifier"
        val noLong = met.any { it.e.stat == Stat.IGNORE_LONG_RANGE || it.e.stat == Stat.SHOTGUN }
        val active = if (noLong) met.filterNot { it.ref == "shadow-stalker" } else met
        fun sum(stat: Stat) = active.filter { it.e.stat == stat }.sumOf { it.e.amount }
        fun has(stat: Stat) = active.any { it.e.stat == stat }
        fun src(stat: Stat) = active.firstOrNull { it.e.stat == stat }?.let { "${it.label} (${it.owner})" } ?: ""
        fun ref(stat: Stat) = active.firstOrNull { it.e.stat == stat }?.ref
        fun whenText(e: Effect) = if (e.conditions.isEmpty()) "" else " " + Tr.t("resolver.when", "conds" to e.conditions.joinToString(" " + Tr.t("resolver.and") + " ") { c -> Tr.t("resolver.cond." + c.name.lowercase()) })
        fun note(stat: Stat) = active.filter { it.e.stat == stat }.forEach {
            val (phase, kind, what) = when (stat) {
                Stat.HIT_DICE -> Triple(Phase.HIT, Kind.DICE, Tr.t("resolver.to_hit_dice"))
                Stat.INJ_DICE -> Triple(Phase.INJURY, Kind.DICE, Tr.t("resolver.injury_dice"))
                Stat.INJ_MOD -> Triple(Phase.ARMOUR, Kind.MOD, Tr.t("resolver.injury_modifier"))
                else -> Triple(Phase.CRIT, Kind.DICE, Tr.t("resolver.extra_injury_dice_on_a"))
            }
            add(phase, what + whenText(it.e), "${it.label} (${it.owner})", it.e.amount, kind, "${if (it.e.amount >= 0) "+" else ""}${it.e.amount} ${stat.name} (${it.label})", ref = it.ref)
        }

        // --- to hit ---
        // an attack that hits automatically (the Martyrdom Device, SIM-2) needs no Ranged / Melee stat
        var hit = (if (ranged) attacker.ranged else attacker.melee) ?: (if (weapon.effects.any { it.stat == Stat.AUTO_HIT }) 0 else null)
            ?: error("${attacker.name} has no ${if (ranged) "Ranged" else "Melee"} stat")
        add(Phase.HIT, Tr.t("resolver.stat", "v" to (if (ranged) Tr.t("resolver.ranged") else Tr.t("resolver.melee"))), attacker.name, hit, Kind.DICE, Tr.t("resolver.stat_2", "v" to signed(hit), "v2" to (if (ranged) Tr.t("resolver.ranged") else Tr.t("resolver.melee")), "attackerName" to attacker.name))
        note(Stat.HIT_DICE); hit += sum(Stat.HIT_DICE)

        val shotgun = has(Stat.SHOTGUN)
        val inverted = has(Stat.UNNATURAL_INVERSION)
        val rangeCover = if (inverted) +1 else -1
        val inv = if (inverted) " " + Tr.t("resolver.inversion_bonus", "rule" to Names.rule("Unnatural Inversion")) else ""
        if (ranged && ctx.range == RangeBand.LONG && !has(Stat.IGNORE_LONG_RANGE) && !shotgun) { hit += rangeCover; add(Phase.HIT, Tr.t("resolver.long_range_beyond_half_the", "inv" to inv), "", rangeCover, Kind.DICE, Tr.t("resolver.hit_dice_long_range", "v" to signed(rangeCover), "v2" to (if (inverted) Tr.t("resolver.unnatural_inversion") else ""))) }
        else if (ranged && ctx.range == RangeBand.LONG) add(Phase.HIT, Tr.t("resolver.long_range_penalty_ignored"), if (shotgun) "SHOTGUN" else src(Stat.IGNORE_LONG_RANGE), null, Kind.INFO, ref = ref(Stat.IGNORE_LONG_RANGE))
        // Cover (ranged) and Defended Obstacle (melee) are the same -1 DICE for a target in cover from the attacker (rulebook p.21); IGNORE COVER lifts the ranged one.
        val coverName = if (ranged) Tr.t("resolver.target_in_cover") else Tr.t("resolver.defended_obstacle")
        if (ctx.targetInCover && !(ranged && has(Stat.IGNORE_COVER))) { hit += rangeCover; add(Phase.HIT, "$coverName$inv", "", rangeCover, Kind.DICE, Tr.t("resolver.hit_dice", "v" to signed(rangeCover), "v2" to Tr.each { Tr.read(coverName).replaceFirstChar { it.lowercase() } }, "v3" to (if (inverted) Tr.t("resolver.unnatural_inversion") else ""))) }
        else if (ranged && ctx.targetInCover) add(Phase.HIT, Tr.t("resolver.cover_ignored"), src(Stat.IGNORE_COVER), null, Kind.INFO, mark = LineMark.COVER_IGNORED, ref = ref(Stat.IGNORE_COVER))
        if (ctx.elevatedIgnored) add(Phase.HIT, Tr.t("resolver.elevated_position_ignored"), src(Stat.IGNORE_ELEVATED), null, Kind.INFO, ref = ref(Stat.IGNORE_ELEVATED))
        if (ctx.hitAdjust != 0) {
            hit += ctx.hitAdjust
            if (ctx.hitParts.isNotEmpty() && ctx.hitParts.sumOf { it.second } == ctx.hitAdjust)
                ctx.hitParts.forEach { (l, n) -> add(Phase.HIT, l, "", n, Kind.DICE, Tr.t("resolver.hit_dice_2", "v" to signed(n), "l" to l)) }
            else add(Phase.HIT, Tr.t("resolver.aura_aim"), "", ctx.hitAdjust, Kind.DICE, Tr.t("resolver.hit_dice_aura_aim", "v" to signed(ctx.hitAdjust)))
        }
        if (!ranged && ctx.divingCharge) { hit += 1; add(Phase.HIT, Tr.t("resolver.diving_charge"), "", 1, Kind.DICE, Tr.t("resolver.hit_dice_diving_charge")) }
        if (ctx.offHand) { hit -= 1; add(Phase.HIT, Tr.t("resolver.off_hand_weapon_second_attack"), "", -1, Kind.DICE, Tr.t("resolver.hit_dice_off_hand_weapon")) }
        // SIM-2: Flail/Scourge, Unwieldy (Rulebook Battlekit): its +1 DICE does not apply when it is used as an Off-Hand Weapon
        if (ctx.offHand && weapon.id == "flail-scourge") { hit -= 1; add(Phase.HIT, Tr.t("resolver.unwieldy_no_dice_as_an"), "", -1, Kind.DICE, Tr.t("resolver.hit_dice_unwieldy")) }
        if (ctx.attackerDown) { hit -= 1; add(Phase.HIT, Tr.t("resolver.attacker_is_down"), "", -1, Kind.DICE, Tr.t("resolver.hit_dice_attacker_down")) }
        val atkFear = ctx.attackerFear || atkSrc.any { it.e.stat == Stat.FEAR }
        val atkNegate = ctx.negateFearAura || atkSrc.any { it.e.stat == Stat.NEGATE_FEAR }
        val defFear = (ctx.defenderFear && !ctx.pointTarget) || defSrc.any { it.e.stat == Stat.FEAR }
        if (!ranged && defFear && !atkFear && !atkNegate) { hit -= 1; add(Phase.HIT, Tr.t("resolver.target_causes_fear"), src(Stat.FEAR), -1, Kind.DICE, Tr.t("resolver.hit_dice_target_fear"), ref = ref(Stat.FEAR)) }
        else if (!ranged && defFear) add(Phase.HIT, Tr.t("resolver.target_s_fear_cancelled_attacker"), "", null, Kind.INFO, Tr.t("resolver.target_fear_cancelled"))

        // An auto-hit attack makes no to-hit roll, so no to-hit modifier can apply.
        if (has(Stat.AUTO_HIT)) { hit = 0; add(Phase.HIT, Tr.t("resolver.auto_hit_no_to_hit"), src(Stat.AUTO_HIT), null, Kind.INFO, Tr.t("resolver.to_hit_dice_ignored_auto"), ref = ref(Stat.AUTO_HIT)) }

        // --- injury ---
        var injDice = sum(Stat.INJ_DICE); note(Stat.INJ_DICE)
        if (ranged && ctx.range == RangeBand.LONG && shotgun) { injDice -= 1; add(Phase.INJURY, Tr.t("resolver.shotgun_at_long_range"), src(Stat.SHOTGUN), -1, Kind.DICE, Tr.t("resolver.inj_dice_shotgun_at_long"), ref = ref(Stat.SHOTGUN)) }
        if (ctx.extraEffects.any { it.stat == Stat.DEADLY }) add(Phase.INJURY, Tr.t("resolver.deadly", "extraEffectsLabel" to ctx.extraEffectsLabel), "", null, Kind.INFO, Tr.t("resolver.deadly_2", "extraEffectsLabel" to ctx.extraEffectsLabel))
        for ((l, n) in ctx.injParts) { injDice += n; add(Phase.INJURY, l, "", n, Kind.DICE, Tr.t("resolver.inj_dice", "v" to signed(n), "l" to l)) }
        if (!ranged && ctx.targetDown) { injDice += 1; add(Phase.INJURY, Tr.t("resolver.melee_attack_against_a_down"), "", 1, Kind.DICE, Tr.t("resolver.inj_dice_melee_vs_down")) }

        if (bypassShield && data.gearOf(defender).any { "SHIELD" in it.tags && it.effects.any { e -> e.stat == Stat.ARMOUR } })
            add(Phase.ARMOUR, Tr.t("resolver.bypass_shield_the_shield_s"), weapon.name, null, Kind.INFO, Tr.t("resolver.bypass_shield_the_shield_s_2"))
        var armour = defender.armour + sum(Stat.ARMOUR)
        if (defender.armour > 0) add(Phase.ARMOUR, Tr.t("resolver.armour_characteristic"), defender.name, -defender.armour, Kind.MOD)
        active.filter { it.e.stat == Stat.ARMOUR }.forEach { add(Phase.ARMOUR, Tr.t("resolver.armour") + whenText(it.e), "${it.label} (${it.owner})", -it.e.amount, Kind.MOD) }
        if (armour > 0) log += Tr.t("resolver.armour_total", "armour" to armour, "name" to defender.name)
        // Inexorable (the Dragon, Rulebook p.87): its Armour Characteristic is IMPERVIOUS, so nothing below reduces it, except for a model on its back
        val hard = if (INEXORABLE in defender.abilities && !ctx.fromItsBack && !ctx.pointTarget) defender.armour else 0
        if (hard > 0) { armour -= hard; add(Phase.ARMOUR, Tr.t("resolver.impervious_armour_not_reduced_by"), Names.rule("Inexorable"), null, Kind.INFO, ref = INEXORABLE) }
        if (ctx.armourNegated && armour > 0) { armour = 0; add(Phase.ARMOUR, Tr.t("resolver.armour_negated"), Names.rule("Penetrating Gaze"), null, Kind.INFO, Tr.t("resolver.armour_negated_2", "rule" to Names.rule("Penetrating Gaze"))) }
        val impervious = sum(Stat.IMPERVIOUS_ARMOUR)
        if (has(Stat.IGNORE_ARMOUR) || ctx.forceIgnoreArmour) { armour = 0; add(Phase.ARMOUR, Tr.t("resolver.ignore_armour_the_target_s"), src(Stat.IGNORE_ARMOUR), null, Kind.INFO, Tr.t("resolver.ignore_armour_armour"), LineMark.IGNORE_ARMOUR, ref = ref(Stat.IGNORE_ARMOUR)) }
        else if (has(Stat.ARMOUR_PIERCING) || ctx.forceArmourPiercing) { armour = maxOf(0, armour - 1); add(Phase.ARMOUR, Tr.t("resolver.armour_piercing_armour_reduced_by", "armour" to armour), src(Stat.ARMOUR_PIERCING), null, Kind.INFO, Tr.t("resolver.armour_piercing_armour", "armour" to armour), LineMark.ARMOUR_PIERCING, ref = ref(Stat.ARMOUR_PIERCING)) }
        if (impervious > 0) { armour += impervious; add(Phase.ARMOUR, Tr.t("resolver.impervious_armour_not_reduced_by"), src(Stat.IMPERVIOUS_ARMOUR), -impervious, Kind.MOD, Tr.t("resolver.impervious_armour_not_reduced", "impervious" to impervious), ref = ref(Stat.IMPERVIOUS_ARMOUR)) }

        armour += hard
        note(Stat.INJ_MOD)
        val rawMod = sum(Stat.INJ_MOD) - armour
        val injMod = maxOf(rawMod, -ARMOUR_CAP)
        if (injMod != rawMod) add(Phase.ARMOUR, Tr.t("resolver.cap_the_injury_modifier_can", "ARMOURCAP" to ARMOUR_CAP, "rawMod" to rawMod), "", null, Kind.INFO, Tr.t("resolver.injury_modifier_capped_at_was", "ARMOURCAP" to ARMOUR_CAP, "rawMod" to rawMod), LineMark.ARMOUR_CAP)

        note(Stat.CRIT_BONUS)
        val crit = 1 + sum(Stat.CRIT_BONUS)
        val auto = has(Stat.AUTO_HIT)
        if (auto) add(Phase.HIT, Tr.t("resolver.auto_hit_no_roll_cannot"), "", null, Kind.INFO, Tr.t("resolver.auto_hit_no_roll_cannot_2"))

        val critAt = (12 - ctx.critParts.sumOf { it.second }).coerceIn(7, 12)
        if (critAt != 12 && !auto) add(Phase.HIT, Tr.t("resolver.critical_success_on_a_roll", "critAt" to critAt, "v" to (ctx.critParts.joinToString { it.first })), "", null, Kind.INFO, Tr.t("resolver.critical_on", "critAt" to critAt))
        // Melt Armour (Tank-Splitter Sword): against a target with an Armour Characteristic of -1 or worse, wearing Armour or carrying a Shield, one Injury die counts as a 6.
        val melt = !ranged && "MELT ARMOUR" in weapon.tags && (defender.armour > 0 || data.gearOf(defender).any { "ARMOUR" in it.tags || "SHIELD" in it.tags })
        if (melt) add(Phase.INJURY, Tr.t("resolver.melt_armour_one_injury_die"), weapon.name, null, Kind.INFO, Tr.t("resolver.melt_armour_one_injury_die_2"))
        val slayer = !ranged && "dragonslayer" in attacker.abilities && weapon.id != "tank-splitter-sword"   // Prussia p.11: not affected by it
        if (slayer) add(Phase.INJURY, Tr.t("resolver.dragonslayer", "rule" to tc.engine.i18n.Names.rule("Dragonslayer")), "", null, Kind.INFO, Tr.t("resolver.dragonslayer", "rule" to tc.engine.i18n.Names.rule("Dragonslayer")))
        val spec = AttackSpec(hit, injDice, injMod, crit, auto, ctx.bloodbath, deadly = has(Stat.DEADLY), agonising = has(Stat.AGONISING), critAt = critAt, melt = melt, slayer = slayer)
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
