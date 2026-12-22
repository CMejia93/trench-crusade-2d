package tc.engine.rules

import tc.engine.data.GameData
import tc.engine.i18n.Names

/**
 * APP-66: gives the lines of an explanation the weapon, item or rule they come from ([ExplainLine.ref]), so that a tap opens its card. The resolver
 * sets it for the effects it reads from the data; the rest (auras, spells, dice spent) only name the rule in their text, and are matched here by that
 * name. Done when an explanation is shown, never while the game or the AI works out odds.
 */
class ExplainRefs(private val data: GameData) {
    /** (a name as it can appear, the id it stands for), the longest names first. An ability and the attack profile it makes share a name: the ability wins. */
    private val names: List<Pair<String, String>> = run {
        val all = data.rules.values.map { it.name to it.id } + data.weapons.values.map { it.name to it.id }
        all.flatMap { (n, id) -> plain(n).let { p -> listOf(p, plain(Names.shown(n)), plain(Names.shown(p))) }.filter { it.length > 2 }.map { it to id } }
            .distinctBy { it.first }.sortedByDescending { it.first.length }
    }

    private fun plain(n: String) = n.substringBefore(" (").removeSuffix(" ACTION").trim()

    /** The id whose name starts [text], or, for a name of several words, stands anywhere in it as whole words; null when there is none. */
    fun find(text: String): String? {
        if (text.isEmpty()) return null
        return names.firstOrNull { (n, _) -> text.startsWith(n) && ends(text, n.length) }?.second
            ?: names.firstOrNull { (n, _) -> ' ' in n && text.indexOf(n).let { i -> i > 0 && !text[i - 1].isLetterOrDigit() && ends(text, i + n.length) } }?.second
    }
    private fun ends(text: String, at: Int) = at >= text.length || !text[at].isLetterOrDigit() && text[at] != '-'

    fun fill(e: Explanation): Explanation = e.copy(sections = e.sections.map { s ->
        s.copy(lines = s.lines.map { l -> l.copy(ref = l.ref?.takeIf { it in data.weapons || it in data.rules } ?: find(l.label) ?: find(l.source)) })
    })
}
