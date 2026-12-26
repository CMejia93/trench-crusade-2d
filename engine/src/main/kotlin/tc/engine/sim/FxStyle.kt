package tc.engine.sim

import kotlinx.serialization.Serializable
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind

/** How an attack looks on the table, from a quiet pistol shot to a heavy overhead smash. Chosen from the weapon's kind, tags and name. */
enum class AttackFx(val ranged: Boolean) {
    PISTOL(true), RIFLE(true), SNIPER(true), BURST(true), SHOTGUN(true), FLAME(true), GRENADE(true), SHELL(true), ARROW(true), SPELL(true), LASH(true),
    STAB(false), SLASH(false), CLEAVE(false), THRUST(false), BLUDGEON(false), SMASH(false), CLAWS(false), WHIP(false),
}

/**
 * The picture of one attack: its [kind], whether the weapon is [heavy], burns ([fire]) or gasses ([gas]), how many [shots] a burst or spread fires
 * and the radius of its [blast] in inches (0 = none).
 * APP-51: [hitAt] and [fallAt] can move the moments of an attack (none is set since APP-93: an attack plays after its dice, on its own timing): the part of the animation at which
 * the hit dice settle (the blow or shot lands) and at which the last dice settle (the target falls or shows its injury). Null: the weapon's own
 * timing ([tc.engine.play.FxPose.impactAt]).
 * APP-42: [launchAt] is the part of the animation at which a ranged attack's first shot leaves the muzzle ([tc.engine.play.Projectiles]), also set
 * by the session, so the shooter's kick, the muzzle flash and the shot go together in 2D and 3D.
 * APP-62: [reactOnly]: a model caught by a shot that has already been drawn: nothing flies and the shooter stays still, only the target reacts.
 * APP-70: [burstOnly]: something already lying there goes off (an Infernal Mine): nothing flies, the shooter stays still, and the explosion plays at the strike's landing point.
 * APP-61: [area] is the weapon's true BLAST radius in inches, drawn as a ring (0: no BLAST; [blast] is only how big the explosion looks, also for a cannon without one).
 */
@Serializable data class StrikeFx(val kind: AttackFx, val heavy: Boolean = false, val fire: Boolean = false, val gas: Boolean = false, val shots: Int = 1, val blast: Int = 0,
                    val hitAt: Float? = null, val fallAt: Float? = null, val launchAt: Float? = null, val reactOnly: Boolean = false, val burstOnly: Boolean = false, val area: Int = 0) {
    /** The attacker does nothing in this picture: no kick, no muzzle flash, no turn. */
    val stillShooter: Boolean get() = reactOnly || burstOnly
    companion object { val DEFAULT = StrikeFx(AttackFx.RIFLE) }
}

/** The look of a spell or special ACTION. */
enum class SpecialFx { GENERIC, CURSE, BLESS, HEAL, AIM, COMMAND, BLOOD, GAZE, PORTAL, LIGHT, DEVOUR, DIG, TORTURE, RAM, ELEMENT }

/** Chooses the look of attacks and spells, so a UI can give every weapon type and spell its own animation. */
object FxStyle {
    private fun has(w: WeaponDef, tag: String) = w.tags.any { it == tag || it.startsWith("$tag ") }
    private fun num(w: WeaponDef, tag: String): Int = w.tags.firstOrNull { it.startsWith("$tag ") }?.substringAfter(' ')?.trim()?.toIntOrNull() ?: 0
    private fun named(id: String, vararg parts: String) = parts.any { id.contains(it) }

    fun of(w: WeaponDef): StrikeFx = look(w).let { if (w.kind == WeaponKind.RANGED) it.copy(area = num(w, "BLAST")) else it }

    private fun look(w: WeaponDef): StrikeFx {
        val heavy = "HEAVY" in w.tags
        val fire = "FIRE" in w.tags || "LIQUID FIRE" in w.tags
        val gas = "GAS" in w.tags
        val id = w.id
        if (w.kind == WeaponKind.RANGED) {
            val blast = maxOf(num(w, "BLAST"), if ("BLAST" in w.tags) 1 else 0)
            val auto = num(w, "AUTOMATIC")
            return when {
                "GRENADE" in w.tags -> StrikeFx(AttackFx.GRENADE, heavy, fire, gas, 1, blast)
                id == INFERNO_ATTACK -> StrikeFx(AttackFx.SPELL, true, true, false, 1, 3)
                id == "vengeful-scripture" -> StrikeFx(AttackFx.SPELL, false, false, false, 1, 0)
                "FLAMETHROWER" in w.tags || (fire && heavy) -> StrikeFx(AttackFx.FLAME, heavy, true, gas, 1, 0)
                blast > 0 || named(id, "cannon", "bombard", "gun-battery") -> StrikeFx(AttackFx.SHELL, true, fire, gas, 1, maxOf(blast, 2))
                named(id, "bow") -> StrikeFx(AttackFx.ARROW, heavy, fire, gas)
                id == "tormentor-chain" -> StrikeFx(AttackFx.LASH, false)
                id == "lance-of-asmoday" -> StrikeFx(AttackFx.ARROW, true)
                "SHOTGUN" in w.tags || id == "blunderbuss" -> StrikeFx(AttackFx.SHOTGUN, heavy, fire, gas, if (auto > 0) 2 else 1)
                auto > 0 -> StrikeFx(AttackFx.BURST, heavy, fire, gas, auto * 2 + (if (heavy) 2 else 0))
                "QUICK BURSTS" in w.tags -> StrikeFx(AttackFx.BURST, heavy, fire, gas, 4)
                named(id, "gatling") -> StrikeFx(AttackFx.BURST, true, fire, gas, 7)
                "PISTOL" in w.tags -> StrikeFx(AttackFx.PISTOL, false, fire, gas)
                "BULLS EYE" in w.tags || (w.range ?: 0) >= 40 -> StrikeFx(AttackFx.SNIPER, heavy, fire, gas)
                else -> StrikeFx(AttackFx.RIFLE, heavy, fire, gas)
            }
        }
        val kind = when {
            named(id, "claw", "teeth", "sting") -> AttackFx.CLAWS
            named(id, "trample", "pummel") -> AttackFx.SMASH
            named(id, "scourge", "whip", "chain") -> AttackFx.WHIP
            named(id, "hammer", "maul", "club", "flail", "mace", "pernach", "shovel") -> if (heavy || w.hands >= 2) AttackFx.SMASH else AttackFx.BLUDGEON
            named(id, "polearm", "halberd", "spear", "bayonet") -> AttackFx.THRUST
            named(id, "knife", "dagger", "khanjar", "misericordia") -> AttackFx.STAB
            heavy || "TWO-HANDED" in w.tags || w.hands >= 2 -> AttackFx.CLEAVE
            else -> AttackFx.SLASH
        }
        return StrikeFx(kind, heavy || kind == AttackFx.SMASH || kind == AttackFx.CLEAVE, fire, gas)
    }

    fun spell(id: String, isSpell: Boolean = false): SpecialFx = when (id) {
        "divine-protection", "god-is-with-us", "blessed-psalm", "speak-a-blessing", "arise-and-be-healed", "blessing-serpent-moon", "purifying-rite", "ammunition-sacrament" -> SpecialFx.BLESS
        "treat", "ilm-al-mizan", "school-of-medicine", "laying-on-of-hands", "gift-of-the-sacrament" -> SpecialFx.HEAL
        "aim" -> SpecialFx.AIM
        "hold-your-fire", "slavemaster", "charm-of-acedia", "away-serpents", "lotus-eater", "enforced-orthodoxy", "loudspeakers" -> SpecialFx.COMMAND
        "raining-blood", "black-heart", "exquisite-pain", "call-of-the-flesh" -> SpecialFx.BLOOD
        "overwhelming-gaze", "necrotic-gaze", "dispassionate-gaze" -> SpecialFx.GAZE
        "corrupt-the-earth", "goetic-portal", "left-hand-path", "entropys-arrow", "unsummon", "shadow-walker", "time-slip", "temporal-assassin" -> SpecialFx.PORTAL
        "fire-and-brimstone", "river-of-woe", "light-of-samael", "too-proud-to-fall", "day-of-his-wrath" -> SpecialFx.LIGHT
        "devour-the-guilty", "purge" -> SpecialFx.DEVOUR
        "set-mine", "fortify" -> SpecialFx.DIG
        "ruinous-gospel", "sympathetic-exchange", "torture", "break-vessel", "wrack", "submit", "infanticide" -> SpecialFx.TORTURE
        "tempt-fate", "rend-the-world", WRIT -> SpecialFx.CURSE
        "undo-creation", HORN_OF_JOSHUA -> SpecialFx.ELEMENT
        "battering-ram" -> SpecialFx.RAM
        "elemental-change", "wind-amulet" -> SpecialFx.ELEMENT
        else -> if (isSpell) SpecialFx.CURSE else SpecialFx.GENERIC
    }
}
