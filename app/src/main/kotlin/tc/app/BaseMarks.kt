package tc.app

import tc.engine.play.ModelView
import tc.engine.play.ViewState

/**
 * APP-127: whether the base disc of [m] is filled in its side's colour (it can still activate this round) rather than drawn as the ring alone.
 * Both sides are filled (Christian, 2026-12-18): a model on the table that has not activated, is not the active model and is not the waiting
 * half of a paired Activation. While you pick a model, [candidates] (the ids you may pick) decides for your side, so a model a rule keeps from
 * activating stays a ring; null when no pick is open. A Down model that has not activated is filled: it can still activate.
 */
internal fun baseFilled(m: ModelView, view: ViewState, candidates: Set<Int>?): Boolean {
    if (!m.alive || m.pos.x < 0 || m.activated) return false
    if (m.id == view.activeId || m.id == view.pairId) return false
    if (candidates != null && m.mine) return m.id in candidates
    return true
}

/** APP-127: the ids of every model whose base is filled (see [baseFilled]). */
internal fun filledBases(view: ViewState, candidates: Set<Int>?): Set<Int> =
    view.models.filter { baseFilled(it, view, candidates) }.mapTo(HashSet()) { it.id }

/** APP-127: how strongly the base disc is filled, so the ground and terrain show through. */
internal const val BASE_FILL_ALPHA = 0.45f
