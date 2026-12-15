package tc.engine.play

/**
 * The shape of the game log's lines, which the log view styles (APP-64). The markers and the model tag `Name#id(A)` are the same in every language:
 * a log text from the catalog never holds them, the engine adds them round it.
 */
object LogText {
    /** Starts the line of a new Turn. */
    const val TURN = "---"
    /** Starts the line of the game's end. */
    const val GAME = "==="
    /** Starts a detail of the line above it. */
    const val DETAIL = "  "

    enum class Kind { HEADING, DETAIL, LINE }
    fun kind(line: String): Kind = when {
        line.startsWith(TURN) || line.startsWith(GAME) -> Kind.HEADING
        line.startsWith(DETAIL) -> Kind.DETAIL
        else -> Kind.LINE
    }
    /** A heading without its marker. */
    fun heading(line: String): String = line.trim('-', '=', ' ')

    /** A piece of a line: plain text ([model] null) or the name of the model with that id. */
    data class Span(val text: String, val model: Int? = null)

    private val TAG = Regex("([^#\\n]+?)#(\\d+)\\(([AB])\\)")

    /** Splits a line at its model tags. [nameOf] gives a model's name: the tag's text runs back to the start of the sentence, and the name is how much of it to keep. */
    fun spans(line: String, nameOf: (Int) -> String?): List<Span> {
        val out = ArrayList<Span>()
        fun plain(s: String) { if (s.isNotEmpty()) out += Span(s) }
        var last = 0
        for (m in TAG.findAll(line)) {
            plain(line.substring(last, m.range.first))
            val id = m.groupValues[2].toInt()
            val raw = m.groupValues[1]
            val name = nameOf(id) ?: raw
            val at = raw.lastIndexOf(name)
            if (at > 0) plain(raw.substring(0, at))
            out += Span(name, id)
            last = m.range.last + 1
        }
        plain(line.substring(last))
        return out
    }
}
