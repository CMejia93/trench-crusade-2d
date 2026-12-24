package tc.engine.i18n

import tc.engine.sim.TestShared

/** Finds English left in a Spanish text of the engine (APP-64, APP-68, APP-172). */
object SpanishText {
    /** Words that only an English sentence has: a Spanish text never holds one (names from the data are taken out first). */
    private val english = Regex("\\b(the|with|its|is|are|gains|takes|from|this|that|into|until|stays|fails|" +
        "activates|moves|charges|dashes|retreats|evades|shoots|strikes|target|within|friendly|enemy)\\b")
    private val data get() = TestShared.data
    private val dataNames: List<String> by lazy {
        (data.models.values.map { it.name } + data.weapons.values.map { it.name } + data.rules.values.map { it.name }).map { it.substringBefore(" (") }
            .filter { it.length > 3 }.sortedByDescending { it.length }
    }
    private val tag = Regex("[^#\\n]+?#\\d+\\([AB]\\)")

    fun englishWords(line: String): List<String> {
        var s = tag.replace(line, " ")
        for (n in dataNames) if (n in s) s = s.replace(n, " ")
        return english.findAll(s.lowercase()).map { it.value }.toList()
    }

    /** Words of a roll's title, steps, verdicts and outcome that have a Spanish one (APP-68); TOUGH, FUMBLE and the weapon Keywords stay. */
    private val rolls = Regex("\\b(HIT|MISS|SUCCESS|FAIL|FAILED|CRITICAL|CRIT|MINOR|EFFECT|DOWN|ACTION|INJURY(?! (?:DICE|MODIFIER))|DASH|CLIMB|WIRE|TERRAIN|MORALE|PASSED|SCATTER|side|BLESSING|SHIELD|ACTIVATION)\\b")
    fun rollWords(line: String): List<String> = rolls.findAll(tag.replace(line, " ")).map { it.value }.toList()
}
