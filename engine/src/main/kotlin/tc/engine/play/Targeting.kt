package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.Pos

/*
 * APP-182 (docs/plans/2026-12-22-app-182-targeting-flow.md): choosing a target as steps, without a screen: first the target, then what to do to it,
 * then a confirmation. Nothing here knows the rules or sends anything: the entries are made of the legal choices the prompt already holds, and the
 * screen sends [Targeting.confirmed] when the player confirms.
 */

/** What a target is chosen for: the action bar's Attack, Charge and Act, or a question of the rules that asks for a target ([ANSWER]: it cannot be left). */
enum class TargetKind { ATTACKS, CHARGE, CASTS, ANSWER }

/** The step a [Targeting] is at. [AIM]: where on the table a point ACTION goes. */
enum class TargetStage { TARGET, AIM, ACTION, CONFIRM }

/** One way to take a target: an attack or a charge ([option]), a spell or ability at one cost ([cast]; a blocked one says why and cannot be chosen), a point ACTION ([point]), or a prompt's [answer] (a model's id). */
data class TargetWay(val option: Option? = null, val cast: CastView? = null, val point: PointWay? = null, val answer: Int? = null) {
    /** What confirming it sends; null for an ability the simulator does not play and for an [answer]. */
    val action: Action? get() = option?.action ?: cast?.takeIf { it.notSimulated == null && it.blocked == null }?.action ?: point?.preview?.action
    /** Whether it can be chosen. */
    val open: Boolean get() = action != null || answer != null
}

/**
 * One icon of the row: the model [id] and every way to take it, [options] before [casts]; the active model's own entry holds the casts with no target
 * and the abilities that are not simulated. [POINT] is a point on the table, for the point ACTIONs [points]. [gap]: inches from the active model, base to base, height included.
 */
data class TargetEntry(
    val id: Int, val options: List<Option> = emptyList(), val casts: List<CastView> = emptyList(), val points: List<PointAction> = emptyList(),
    val answer: Boolean = false, val gap: Double = 0.0,
) {
    val isPoint: Boolean get() = id == POINT
    /** The ways that need no point; a [POINT]'s come from [Targeting.aim]. */
    val ways: List<TargetWay> get() = options.map { TargetWay(option = it) } + casts.map { TargetWay(cast = it) } + (if (answer) listOf(TargetWay(answer = id)) else emptyList())

    companion object { const val POINT = -1 }
}

/**
 * The choice under way: [entries] of [kind], the [entry] picked, the [point] aimed at with its [aims], and the [choice] of what to do. Every move gives a
 * new state; [back] undoes one step and [cancel] leaves (null). A step with one answer is not asked, and [back] does not stop at it either.
 */
data class Targeting(
    val kind: TargetKind, val entries: List<TargetEntry>, val stage: TargetStage = TargetStage.TARGET,
    val entry: TargetEntry? = null, val choice: TargetWay? = null, val point: Pos? = null, val aims: List<TargetWay> = emptyList(),
) {
    /** The ways to take the picked target. */
    val ways: List<TargetWay> get() = entry?.let { if (it.isPoint) aims else it.ways } ?: emptyList()

    /** The confirmed choice: what the screen sends, only at the last step. */
    val confirmed: TargetWay? get() = choice?.takeIf { stage == TargetStage.CONFIRM && it.open }

    /** Whether the target is still to be picked, so the table shows who can be seen and hides what is on them. */
    val picking: Boolean get() = stage == TargetStage.TARGET

    /** Picks the target [id], at any step (another target can be tapped later on); an id that is no entry changes nothing. */
    fun pick(id: Int): Targeting {
        val e = entries.firstOrNull { it.id == id } ?: return this
        val at = Targeting(kind, entries, entry = e)
        return if (e.isPoint) at.copy(stage = TargetStage.AIM) else at.settle()
    }

    /** Aims the picked [TargetEntry.POINT] at [at], which the point ACTIONs can take in [ways]; none: no point is held. */
    fun aim(at: Pos, ways: List<PointWay>): Targeting {
        if (entry?.isPoint != true) return this
        if (ways.isEmpty()) return copy(stage = TargetStage.AIM, choice = null, point = null, aims = emptyList())
        return copy(choice = null, point = at, aims = ways.map { TargetWay(point = it) }).settle()
    }

    /** Chooses what to do to the target; one that is not offered or cannot be taken changes nothing. */
    fun choose(way: TargetWay): Targeting = if (way.open && way in ways) copy(stage = TargetStage.CONFIRM, choice = way) else this

    /** One step back; from the first step, out (null), but for a question the rules make you answer. */
    fun back(): Targeting? = when {
        stage == TargetStage.TARGET -> cancel()
        stage == TargetStage.CONFIRM && asks -> copy(stage = TargetStage.ACTION, choice = null)
        stage != TargetStage.AIM && entry?.isPoint == true -> copy(stage = TargetStage.AIM, choice = null, point = null, aims = emptyList())
        else -> Targeting(kind, entries)
    }

    /** Out of the choice (null); a question the rules make you answer starts again instead. */
    fun cancel(): Targeting? = if (kind == TargetKind.ANSWER) Targeting(kind, entries) else null

    /** There is something to choose at the [TargetStage.ACTION] step: more than one way, or one that cannot be taken and says so. */
    private val asks: Boolean get() = ways.size != 1 || !ways[0].open

    private fun settle(): Targeting = if (asks) copy(stage = TargetStage.ACTION, choice = null) else copy(stage = TargetStage.CONFIRM, choice = ways[0])

    companion object {
        /** The targets of [kind] in the prompt [p], nearest first, then the table itself when one of the [points] can be aimed at it. */
        fun entries(kind: TargetKind, p: Prompt.PickAction, points: List<PointAction>, view: ViewState, board: Board): List<TargetEntry> {
            val me = p.active.id
            val options = when (kind) { TargetKind.ATTACKS -> p.shoots + p.fights; TargetKind.CHARGE -> p.charges; else -> emptyList() }.groupBy { it.targetId }
            // what has no target is the active model's own
            // APP-215: the spells that cannot be cast now come last
            val casts = if (kind == TargetKind.CASTS) (p.casts.sortedBy { it.notSimulated != null } + p.blockedCasts).groupBy { c -> c.action.targetId.takeIf { it >= 0 } ?: me } else emptyMap()
            val models = (options.keys.filterNotNull() + casts.keys).distinct().map { id -> TargetEntry(id, options[id].orEmpty(), casts[id].orEmpty().bySpell(), gap = gap(view, board, me, id)) }.sortedBy { it.gap }
            val aimed = points.filter { if (kind == TargetKind.CASTS) it.cast else kind == TargetKind.ATTACKS && !it.cast }
            return if (aimed.isEmpty()) models else models + TargetEntry(TargetEntry.POINT, points = aimed)
        }

        /** APP-189: the choice of a target of [kind]; null when there is nothing to choose. An attack is opened with no target too when a weapon could be shot ([Prompt.PickAction.ranges]): the table then shows how far each reaches. */
        fun of(kind: TargetKind, p: Prompt.PickAction, points: List<PointAction>, view: ViewState, board: Board): Targeting? =
            entries(kind, p, points, view, board).let { e -> if (e.isEmpty() && (kind != TargetKind.ATTACKS || p.ranges.isEmpty())) null else Targeting(kind, e) }

        /** The models a question asks you to choose from, nearest to the model [from] first. */
        fun answers(ids: List<Int>, from: Int, view: ViewState, board: Board): Targeting =
            Targeting(TargetKind.ANSWER, ids.map { TargetEntry(it, answer = true, gap = gap(view, board, from, it)) }.sortedBy { it.gap })

        /** A cast's ways together: the costs of one spell on one target, cheapest first, in the order the spells came. */
        private fun List<CastView>.bySpell(): List<CastView> = groupBy { it.action.spell to it.action.cmd }.values.flatMap { l -> l.sortedBy { it.cost } }

        private fun gap(view: ViewState, board: Board, a: Int, b: Int): Double {
            val m = view.models.firstOrNull { it.id == a }; val t = view.models.firstOrNull { it.id == b }
            return if (m == null || t == null || a == b) 0.0 else gap(m, t, board)
        }

        /** Inches between the bases of [a] and [b] where they stand on [board], height included: what the rules measure ([tc.engine.sim.GameState.apart]) and the tape reads. */
        fun gap(a: ModelView, b: ModelView, board: Board): Double = measure(TapeEnd.of(a, board), TapeEnd.of(b, board)).inches
    }
}
