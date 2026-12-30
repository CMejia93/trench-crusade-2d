package tc.engine.play

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tc.engine.sim.INFERNO_ATTACK
import tc.engine.sim.Motion
import tc.engine.sim.SpecialFx
import tc.engine.sim.Status
import kotlin.math.floor
import tc.engine.platform.Math

/** One animation row of a baked sprite sheet (APP-36): [events] name zero-based frames, such as `hit` or `fire` (the blow lands, the shot leaves). */
@Serializable
data class SpriteAnim(val row: Int, val frames: Int, val fps: Int, val loop: Boolean = false, val events: Map<String, Int> = emptyMap())

@Serializable
data class SpriteAnchor(val x: Int, val y: Int)

/**
 * The JSON atlas beside each sheet in `app/src/main/assets/sprites/<faction>/` (APP-36 S0): square frames of 96 or 128 px (APP-146), one animation per row, facing right;
 * [anchor] is the centre of the base on the ground, [attacks] maps a weapon id to its attack rows, [variantOf] names the model of a variation sheet
 * (the Hell Knight's three looks, the Yoke Fiend's five builds), [figurePx] the body's own height in pixels when a crown or candles stand above it (0: measure the art).
 */
@Serializable
data class SpriteAtlas(
    val model: String, val image: String, val frameWidth: Int = 96, val frameHeight: Int = 96, val anchor: SpriteAnchor,
    val animations: Map<String, SpriteAnim>, val attacks: Map<String, List<String>> = emptyMap(), val baseMm: Int = 25,
    val variantOf: String? = null, val name: String = "", val figurePx: Int = 0,
) {
    /** The `models.json` id this sheet draws. */
    val modelId get() = variantOf ?: model
    val rows get() = (animations.values.maxOfOrNull { it.row } ?: -1) + 1

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): SpriteAtlas = json.decodeFromString(serializer(), text)
    }
}

/**
 * A row playing: [name] in the atlas, started at [startMs] into the motion (negative: it was already that far in), at [speed] × its fps;
 * [hold] keeps the last frame once a non-looping row ends (a Down model stays lying).
 */
data class SpritePlay(val name: String, val anim: SpriteAnim, val startMs: Float = 0f, val speed: Float = 1f, val hold: Boolean = true) {
    /** The frame shown `ms` into the motion (or since the clock started, for a row at rest). */
    fun frameAt(ms: Float): Int {
        val f = floor(((ms - startMs).coerceAtLeast(0f)) * anim.fps * speed / 1000f).toInt()
        return if (anim.loop) f.mod(anim.frames) else f.coerceAtMost(anim.frames - 1)
    }

    /** Whether the row has reached its [event] frame by `ms` (the `gone` of a death row: the standee hides). */
    fun reached(event: String, ms: Float): Boolean {
        val e = anim.events[event] ?: return false
        return floor(((ms - startMs).coerceAtLeast(0f)) * anim.fps * speed / 1000f) >= e
    }
}

/**
 * APP-36 S1: which sheet row a model plays, for each thing it does on the table. Pure, so a renderer and its tests share it.
 * The 3D table asks [during] for every model a motion touches and [atRest] for the others.
 */
object SpriteRows {
    private const val DASH_SPEED = 1.5f
    private val CAST_WEAPONS = setOf(INFERNO_ATTACK, "fools-reward-attack")

    /** Builder entries drawn with another model's sheet: the same figure with another kit (the idle row shows the sheet's default kit). */
    private val SAME_FIGURE = mapOf("wretched-arquebus" to "wretched", "yoke-fiend-muzzled" to "yoke-fiend", tc.engine.data.GameData.COMPANION to "grail-hound") +
        // the same Mercenary hired by another faction (APP-37)
        listOf("sultanate", "antioch", "pilgrims", "procession").associate { "scripture-guardian-$it" to "scripture-guardian" } +
        // the six Mercenaries New Antioch hires, and the same figures hired by the Sultanate, Trench Pilgrims and Procession (APP-63 P1)
        listOf("pilgrims", "procession").associate { "communicant-anti-tank-hunter-$it" to "communicant-anti-tank-hunter" } +
        listOf("pilgrims", "procession").associate { "observer-$it" to "observer" } + listOf("pilgrims", "procession").associate { "witchburner-$it" to "witchburner-antioch" } +
        listOf("pilgrims", "procession").associate { "ammo-monk-$it" to "ammo-monk-antioch" } + mapOf("combat-biologist-sultanate" to "combat-biologist-antioch") +
        listOf("antioch-polearm", "antioch-pistol", "sultanate", "sultanate-polearm", "sultanate-pistol").associate { "mamluk-faris-$it" to "mamluk-faris-antioch" } +
        // the three Sipahi Automaton loadouts draw one sheet that carries all their weapons (APP-63 P2)
        mapOf("sipahi-automaton-polearm" to "sipahi-automaton", "sipahi-automaton-pistol" to "sipahi-automaton") +
        // the Yuzbasi carries the Silahdar's kit and draws its sheet (APP-63 P2)
        mapOf("yuzbasi" to "silahdar") +
        // the Procession hires the same Sister of Saint Cosmas the Pilgrims do (APP-63 P5)
        mapOf("sister-of-saint-cosmas-procession" to "sister-of-saint-cosmas-pilgrims") +
        // the Procession's Nun, Prisoner and Anchorite Shrine are the Pilgrims' figures with the same kit (APP-63 P6)
        mapOf("procession-stigmatic-nun" to "stigmatic-nun", "procession-ecclesiastic-prisoner" to "ecclesiastic-prisoner", "procession-anchorite-shrine" to "anchorite-shrine") +
        listOf("legions", "naval").associate { "goetic-warlock-$it" to "goetic-warlock" } + listOf("legions", "naval", "grail").associate { "sin-eater-$it" to "sin-eater" }

    /** The model whose sheet draws entry [modelId] (`ModelView.modelId`). */
    fun baseModel(modelId: String): String = SAME_FIGURE[modelId] ?: modelId

    /**
     * The sheet (file name without extension) for [modelId] among [sheets]: its own, else its variations (`hell-knight-a`.., `yoke-fiend-1`..),
     * the [look]-th of them in name order, wrapping. Null: no sheet, the renderer keeps the placeholder figure.
     */
    fun sheetFor(modelId: String, look: Int, sheets: Collection<String>): String? {
        val base = baseModel(modelId)
        if (base in sheets) return base
        val vs = sheets.filter { it.startsWith("$base-") && it.substring(base.length + 1).length == 1 }.sorted()
        return if (vs.isEmpty()) null else vs[look.mod(vs.size)]
    }

    /** The row for model [id] while [motion] plays for [fxMs] ms; null when the model takes no part (it rests) or the sheet has nothing for it. */
    fun during(atlas: SpriteAtlas, motion: Motion, id: Int, fxMs: Int, flying: Boolean = false, weaponId: String = ""): SpritePlay? {
        val a = atlas.animations
        fun play(n: String, start: Float = 0f, speed: Float = 1f) = a[n]?.let { SpritePlay(n, it, start, speed) }
        return when (motion) {
            is Motion.Travel -> if (motion.actor != id) null else {
                val walk = if (flying && "fly" in a) "fly" else "move"
                when (motion.kind) {
                    // APP-78: moved by force, a model is thrown: it recoils (a flyer too); one that was Down stays as it lies, held on its idle frame
                    "forced" -> play("hit") ?: play("idle")
                    "forced-down" -> a["idle"]?.let { SpritePlay("idle", it, speed = 0f) } ?: play("hit")
                    "charge" -> play("charge") ?: play(walk)
                    "dash" -> play(walk, speed = DASH_SPEED)
                    else -> play(walk)
                }
            }
            is Motion.Strike -> {
                val impact = FxPose.impactAt(motion.fx) * fxMs
                // APP-51: a Down or Out of Action plays when the injury dice settle, not with the blow
                val fall = FxPose.resultAt(motion.fx).let { if (motion.fx.fallAt != null) it * fxMs else impact }
                when (id) {
                    motion.actor -> if (motion.fx.stillShooter || motion.origin != null) null else {
                        val used = motion.weaponId.ifEmpty { weaponId }
                        // APP-289: a figure with no row to shoot or throw casts its attack spell, the cast's frame where the shot leaves
                        val n = attackRow(atlas, used, motion.ranged) ?: if (motion.ranged && used in CAST_WEAPONS) {
                            val cast = a["cast"] ?: return play("idle")
                            val at = motion.fx.launchAt?.let { it * fxMs } ?: impact
                            return SpritePlay("cast", cast, cast.events["cast"]?.let { at - it * 1000f / cast.fps } ?: 0f)
                        } else return play("idle")
                        val anim = a.getValue(n)
                        val ev = anim.events["hit"] ?: anim.events["fire"] ?: anim.events["throw"]
                        // the row's hit/fire frame lands on the impact, so the blow and the target's recoil happen together
                        SpritePlay(n, anim, if (ev == null) 0f else impact - ev * 1000f / anim.fps)
                    }
                    motion.target -> when (motion.result) {
                        "MISS", "MINE" -> null
                        "NO EFFECT", "MINOR HIT" -> play("hit", impact)
                        "DOWN" -> play("hit", fall) ?: play("idle", fall, 0f)   // APP-144: recoil, then atRest stands the figure still
                        else -> play("death", fall) ?: play("hit", fall)
                    }
                    else -> null
                }
            }
            is Motion.Special -> if (motion.actor != id) null else when (motion.fx) {
                SpecialFx.PORTAL -> play("teleport") ?: play("cast")
                SpecialFx.DEVOUR -> play("devour") ?: play("cast")
                else -> play("cast")
            } ?: play("idle")
            else -> null
        }
    }

    /** The attack row for [weaponId]: its own row, else the family row (melee: `fight…`, ranged: `shoot_long`, then any `shoot…`/`throw…`). */
    fun attackRow(atlas: SpriteAtlas, weaponId: String, ranged: Boolean): String? {
        atlas.attacks[weaponId]?.firstOrNull { it in atlas.animations }?.let { return it }
        val names = atlas.animations.keys
        return if (ranged) names.firstOrNull { it.startsWith("shoot_long") } ?: names.firstOrNull { it.startsWith("shoot") || it.startsWith("throw") }
        else names.firstOrNull { it.startsWith("fight") } ?: names.firstOrNull { it == "sting" }
    }

    /**
     * A model at rest: idle looping, offset by [id] so a warband does not breathe in step (whole frames, APP-206: every idle changes on the same tick,
     * so the table at rest is drawn once per tick), on [idleClock]; a Down model stands still on its idle's first frame
     * (APP-144: it no longer lies or tilts; the board shows Down with a badge); Out: hidden.
     */
    fun atRest(atlas: SpriteAtlas, id: Int, status: Status): SpritePlay? = when (status) {
        Status.OUT -> null
        Status.DOWN -> atlas.animations["idle"]?.let { SpritePlay("idle", it, speed = 0f) }
        else -> atlas.animations["idle"]?.let { SpritePlay("idle", it, -((id * 137).mod(it.frames) * 1000f / it.fps)) }
    }

    /** The clock idles run on, from the device's uptime: it starts again every 10 minutes, so it stays exact as a Float after days without a restart. */
    fun idleClock(uptimeMs: Long): Float = (uptimeMs % 600_000L).toFloat()

    /** How many idle frames of [atlas] have passed on [idleClock] at [clock]: an idle's picture changes only when this does. */
    fun idleTick(atlas: SpriteAtlas, clock: Float): Int = atlas.animations["idle"]?.let { floor(clock * it.fps / 1000f).toInt() } ?: 0

    /**
     * Which way a model faces on screen: the sheets face right, and a model is mirrored when its heading ([hx], [hy], table inches) points to the
     * camera's left ([rx], [ry] is the camera's right along the table). APP-143: a model turns round only once its heading is more than
     * [TURN_DEAD_ZONE_DEG] past the line square to the camera's right, so orbiting the camera past a model's side does not flip it back and
     * forth; inside that zone, and for a zero heading, it keeps [current].
     */
    fun facesRight(hx: Float, hy: Float, rx: Float, ry: Float, current: Boolean = true): Boolean {
        val hl = kotlin.math.sqrt(hx * hx + hy * hy); val rl = kotlin.math.sqrt(rx * rx + ry * ry)
        if (hl < 1e-4f || rl < 1e-4f) return current
        val d = (hx * rx + hy * ry) / (hl * rl)
        return when {
            d > TURN_DEAD_ZONE -> true
            d < -TURN_DEAD_ZONE -> false
            else -> current
        }
    }

    /** APP-143: how far (degrees) a heading must pass the side line before a model turns round on screen. */
    const val TURN_DEAD_ZONE_DEG = 15.0
    private val TURN_DEAD_ZONE = kotlin.math.sin(Math.toRadians(TURN_DEAD_ZONE_DEG)).toFloat()

    /**
     * The heading a motion gives model [id] (table inches): along its move, towards its target, or towards its attacker when it is struck;
     * null when the motion does not turn it. [at] gives a model's centre.
     */
    fun heading(motion: Motion, id: Int, at: (Int) -> Pair<Float, Float>?): Pair<Float, Float>? = when (motion) {
        is Motion.Travel -> if (motion.actor != id || motion.path.size < 2) null else {
            if (motion.pts.size > 1) { val a = motion.pts.first(); val b = motion.pts.last(); (b.x - a.x) / 100f to (b.y - a.y) / 100f }
            else { val a = motion.path.first(); val b = motion.path.last(); (b.x - a.x).toFloat() to (b.y - a.y).toFloat() }
        }
        is Motion.Strike -> {
            val other = when (id) { motion.actor -> motion.target.takeIf { !motion.fx.stillShooter }; motion.target -> motion.actor; else -> null }
            val me = at(id); val them = if (id == motion.actor && motion.atPoint && !motion.fx.burstOnly) motion.landedAt?.let { (it.x + 0.5f) to (it.y + 0.5f) } else other?.let(at)
            if (me == null || them == null) null else (them.first - me.first) to (them.second - me.second)
        }
        is Motion.Special -> if (motion.actor != id || motion.target < 0) null else {
            val me = at(id); val them = at(motion.target)
            if (me == null || them == null) null else (them.first - me.first) to (them.second - me.second)
        }
        else -> null
    }
}
