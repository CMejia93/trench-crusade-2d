package tc.engine.sim

/** Why a model is caught by an attack or ACTION that can affect several models (see [GameState.weaponArea], [GameState.castArea]). */
enum class AreaRole(private val key: String) {
    /** The model the attack was aimed at: the Success Roll, any Critical dice, then its Injury Roll. */
    TARGET("area.role.target"),
    /** Inside the blast radius with Line of Sight to the target (Rulebook p.24): an Injury Roll if the attack hits. */
    BLAST("area.role.blast"),
    /** A friend of the attacker within 1" of an enemy hit by the blast or the flames (Rulebook p.24, Sultanate p.9). */
    NEAR_FRIEND("area.role.near_friend"),
    /** Touched by a line (Greek Fire, Rend the World). */
    LINE("area.role.line"),
    /** One roll of its own (Swinging Blow, Living Battering Ram). */
    EACH("area.role.each"),
    /** Taken Down without an Injury Roll if the attack hits (M.U.R.A.D. Bombard, Echoing Blast). */
    DOWN_ONLY("area.role.down_only"),
    /** Reached by a Masterwork Jezzail's Enhanced Bullets after the target (Sultanate p.7), or by a Locust Spitter's Devouring Swarm (Rulebook p.71): an Injury Roll if the roll is high enough. */
    PASS_THROUGH("area.role.pass_through"),
    /** Gets or loses markers, no roll (Raining Blood, Greedy Hearts). */
    MARKERS("area.role.markers"),
    /** Taken Down if the attack is a Critical Success (Lance of Asmoday, New Sensations: enemies within 2" of the target). */
    ON_CRITICAL("area.role.on_critical");

    val text: String get() = tc.engine.i18n.Tr.t(key)
}

data class Affected(val model: ModelState, val role: AreaRole)

/**
 * Everything an attack or ACTION would affect, worked out by the same functions the resolver uses when it resolves it.
 * `cells` is the ground to highlight; `center`/`radius` describe a blast; `scatter` says a miss moves the blast instead of missing.
 */
data class Area(
    val label: String,
    val cells: Set<Pos>,
    val affected: List<Affected>,
    val center: Pos? = null,
    val radius: Int = 0,
    val scatter: Boolean = false,
)

/** The chances for one model caught by an [Area]: hit (or caught), Down or worse, Out of Action, wounded (at least a Minor Hit); `note` says what else happens. */
data class AffectedOdds(val model: ModelState, val role: AreaRole, val pHit: Double, val pDown: Double, val pOut: Double, val note: String = "", val tough: Boolean = false, val pWound: Double = pDown)

/**
 * The base dice of a Success Roll that a special ACTION or a spell asks for (the parts printed in the book), whether it is Risky, and what success and
 * failure do. [GameState.actionRoll] is read both by the resolver (to roll) and by the odds shown to the player, so the two cannot drift apart.
 */
data class ActionRoll(val title: String, val parts: List<Pair<String, Int>>, val risky: Boolean, val onPass: String, val onFail: String, val source: String, /** The roll's label for [fixedTestParts]: set for an ACTION that is itself an attack. */ val what: String = "") {
    val net get() = parts.sumOf { it.second }
}

/** An attack that a spell or ACTION makes: who attacks with what at whom, and the Sin Markers paid (Burning Inferno's strength). */
data class CastAttack(val attacker: ModelState, val weapon: tc.engine.data.WeaponDef, val target: ModelState, val cost: Int)
