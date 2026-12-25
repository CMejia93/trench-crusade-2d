package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tc.engine.i18n.Tr
import tc.engine.play.Prompt

/**
 * APP-239: the timings of a match played elsewhere (the web page's Worker), clocked on this side: for each of the last answers, the time from the tap to the
 * first news from the game and to the next choice, and the longest gap between two frames from the tap until [TAIL_MS] after that choice, when the screen has
 * drawn it. All times in ms of [uptimeMillis]. A tap counts as an answer when news comes while a choice is open.
 */
internal class AnswerClock(private val onLine: () -> Unit = {}) {
    private class Answer(val tap: Long, val to: String) { var shows = ""; var first = 0L; var choice: Long? = null; var gap = 0L }

    /** One line for each of the last [TIMINGS_SHOWN] answers, oldest first. */
    var lines by mutableStateOf(emptyList<String>()); private set
    /** Frames of the page in the last second; 0 where nobody tells ([eachRefresh]). */
    var fps = 0; private set
    /** The choice in front of the player; null: none. */
    private var open: String? = null
    /** The last tap since that choice came, which may be its answer. */
    private var tapped: Answer? = null
    private var waiting: Answer? = null
    private var last: Long? = null
    private var frames = 0
    private var since = 0L

    fun tap(now: Long) { open?.let { tapped = Answer(now, it) } }

    /** Something came from the game: [what] it shows. */
    fun news(now: Long, what: String) {
        val a = tapped
        if (open != null && a != null) { waiting?.let(::close); waiting = a; a.first = now; a.shows = what }
        open = null; tapped = null
    }

    /** The game shows [p]. */
    fun asked(now: Long, p: Prompt) {
        val name = p::class.simpleName.orEmpty()
        news(now, name)
        if (p === Prompt.Starting || p === Prompt.Watching) return
        waiting?.let { if (it.choice == null) it.choice = now }
        open = name
    }

    /** The page draws a frame. */
    fun frame(now: Long) {
        val gap = now - (last ?: now)
        last = now
        for (a in listOfNotNull(tapped, waiting)) a.gap = maxOf(a.gap, gap)
        waiting?.let { a -> if (a.choice?.let { now - it >= TAIL_MS } == true) close(a) }
        frames++
        if (since == 0L) { since = now; frames = 0 }
        if (now - since >= 1000) { fps = (frames * 1000f / (now - since)).let { JMath.round(it) }; frames = 0; since = now }
    }

    private fun close(a: Answer) {
        waiting = null
        lines = (lines + Tr.t("ui.timings.answer", "to" to a.to, "shows" to a.shows, "first" to a.first - a.tap, "choice" to (a.choice?.let { it - a.tap } ?: "-"), "gap" to a.gap)).takeLast(TIMINGS_SHOWN)
        onLine()
    }

    companion object { const val TAIL_MS = 500L }
}
