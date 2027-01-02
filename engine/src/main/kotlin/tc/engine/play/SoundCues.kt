package tc.engine.play

import tc.engine.sim.AttackFx
import tc.engine.sim.Board
import tc.engine.sim.Motion
import tc.engine.sim.SpecialFx
import tc.engine.sim.Status
import kotlin.math.max

/** A sound to play [atMs] into an animation: [name], a file of `app/src/main/assets/sounds` without its variant number, at [volume] (0 to 1) of its group's. */
data class Cue(val name: String, val atMs: Int, val volume: Float = 1f)

/**
 * APP-244 (docs/plans/2026-12-26-app-244-sound-effects.md): the sounds of an action's animation, from the same moments the 2D map and the 3D table draw
 * ([RollBeat], [Projectiles], [FxPose]), so all three agree. Pure: it knows neither the player's options nor how a sound is played.
 */
object SoundCues {
    /** Every name [of] can give. */
    val NAMES: Set<String> = setOf(
        "dice-roll", "dice-land", "step", "step-heavy", "wings", "charge", "shoved",
        "pistol", "rifle", "sniper", "burst", "shotgun", "flame", "throw", "cannon", "bow", "whip",
        "stab", "slash", "cleave", "blunt", "claws",
        "explosion", "gas", "miss", "armour", "wound", "fall", "death",
        "bless", "curse", "blood", "portal", "command", "dig", "ram", "ready",
    )

    /** A walker's foot comes down every [STEP_INCHES], but never sooner than [STEP_GAP_MS] after the last one. */
    const val STEP_INCHES = 1.5f
    const val STEP_GAP_MS = 160
    /** A burst's rounds are heard at most this often. */
    const val ROUND_GAP_MS = 60
    /** A blow is heard starting this long before it lands. */
    const val SWING_MS = 60
    /** Bases of this size or more tread heavily. */
    const val HEAVY_MM = 40

    /** The sounds of [fx], in order, `atMs` from the start of the animation (its dice included), in real time (APP-285). [view] and [board]: the ones the animation plays on. */
    fun of(fx: Fx, view: ViewState, board: Board): List<Cue> {
        val out = ArrayList<Cue>()
        for (b in fx.beats) for (s in b.steps) if (s.land > s.start) { out += Cue("dice-roll", s.start); out += Cue("dice-land", s.land) }
        val action = when (val m = fx.motion) {
            is Motion.Activate -> emptyList()
            is Motion.Travel -> travel(m, view, board, fx.actMs)
            is Motion.Strike -> strike(m, view, board, fx.actMs, fx.id)
            is Motion.Special -> listOf(Cue(if (m.failed) "miss" else name(m.fx), 0))   // APP-290: a failed cast sounds like a miss
        }
        action.mapTo(out) { it.copy(atMs = fx.realAt(it.atMs + fx.waitMs)) }
        return out.map { it.copy(atMs = it.atMs.coerceIn(0, max(0, fx.ms))) }.sortedBy { it.atMs }
    }

    /** The sound of a weapon as it fires or strikes. */
    fun name(k: AttackFx, fire: Boolean = false): String = when (k) {
        AttackFx.PISTOL -> "pistol"; AttackFx.RIFLE -> "rifle"; AttackFx.SNIPER -> "sniper"; AttackFx.BURST -> "burst"; AttackFx.SHOTGUN -> "shotgun"
        AttackFx.FLAME -> "flame"; AttackFx.GRENADE -> "throw"; AttackFx.SHELL -> "cannon"; AttackFx.ARROW -> "bow"
        AttackFx.SPELL -> if (fire) "flame" else "curse"
        AttackFx.LASH, AttackFx.WHIP -> "whip"
        AttackFx.STAB, AttackFx.THRUST -> "stab"; AttackFx.SLASH -> "slash"; AttackFx.CLEAVE -> "cleave"
        AttackFx.BLUDGEON, AttackFx.SMASH -> "blunt"; AttackFx.CLAWS -> "claws"
    }

    /** The sound of a spell or special ACTION. */
    fun name(k: SpecialFx): String = when (k) {
        SpecialFx.BLESS, SpecialFx.HEAL, SpecialFx.LIGHT -> "bless"
        SpecialFx.CURSE, SpecialFx.GAZE, SpecialFx.TORTURE -> "curse"
        SpecialFx.BLOOD, SpecialFx.DEVOUR -> "blood"
        SpecialFx.PORTAL, SpecialFx.ELEMENT -> "portal"
        SpecialFx.COMMAND -> "command"; SpecialFx.DIG -> "dig"; SpecialFx.RAM -> "ram"
        SpecialFx.AIM, SpecialFx.GENERIC -> "ready"
    }

    private fun strike(s: Motion.Strike, view: ViewState, board: Board, ms: Int, id: Int): List<Cue> {
        val out = ArrayList<Cue>()
        val hit = (FxPose.impactAt(s.fx) * ms).toInt()
        val weapon = name(s.fx.kind, s.fx.fire)
        var lands = hit
        if (!s.fx.stillShooter) {
            if (s.fx.kind.ranged) {
                val shots = Projectiles.plan(s, view, board, ms, id)
                // a shotgun's pellets and a flamethrower's flames are one sound; the rounds of a burst are each heard
                val launches = shots.map { it.launchMs }.sorted().let { l -> if (s.fx.kind == AttackFx.BURST) l else l.take(1) }.ifEmpty { listOf(0) }
                var last = -ROUND_GAP_MS
                for (at in launches) if (at - last >= ROUND_GAP_MS) { out += Cue(weapon, at); last = at }
                shots.firstOrNull { it.hit }?.let { lands = it.landMs }
            } else out += Cue(weapon, (hit - SWING_MS).coerceAtLeast(0))
        }
        // the shot of a model it also catches has gone off already
        if (!s.fx.reactOnly && s.goesOff) {
            if (s.fx.blast > 0) out += Cue("explosion", lands)
            if (s.fx.gas) out += Cue("gas", lands)
        }
        val fell = (FxPose.resultAt(s.fx) * ms).toInt()
        when (s.result) {
            "MISS" -> if (!s.goesOff) out += Cue("miss", hit)
            "NO EFFECT" -> out += Cue("armour", hit)
            "MINOR HIT" -> out += Cue("wound", hit)
            "DOWN" -> out += Cue("fall", fell)
            "OUT OF ACTION" -> out += Cue("death", fell)
        }
        return out
    }

    private fun travel(m: Motion.Travel, view: ViewState, board: Board, ms: Int): List<Cue> {
        val who = view.models.firstOrNull { it.id == m.actor }
        val way = FxPose.way(board, m, who?.baseMm ?: 25, who?.heightMm ?: 0, who?.flying == true)
        if (way.total <= 0f || ms <= 0) return emptyList()
        if (m.kind.startsWith("forced")) return listOf(Cue("shoved", 0))
        val out = ArrayList<Cue>()
        if (m.kind == "charge") out += Cue("charge", 0)
        if (who?.flying == true) return out + Cue("wings", 0)
        if (who?.status == Status.DOWN) return out
        val foot = if ((who?.baseMm ?: 0) >= HEAVY_MM) "step-heavy" else "step"
        // the feet follow the figure, which does not walk at one pace ([FxPose.travelEase]): read its place every few ms
        // (APP-261: up or down a wall it goes nowhere over the ground, so no foot comes down)
        var next = STEP_INCHES / 2; var last = -STEP_GAP_MS
        for (at in 0 until ms step TICK_MS) {
            val gone = way.at(FxPose.travelEase(m.kind, at.toFloat() / ms)).walked
            if (gone < next || at - last < STEP_GAP_MS) continue
            out += Cue(foot, at, 0.7f); last = at
            while (next <= gone) next += STEP_INCHES
        }
        // a step too short for its foot to come down on the way
        if (last < 0) out += Cue(foot, ms / 2, 0.7f)
        return out
    }
    private const val TICK_MS = 10
}
