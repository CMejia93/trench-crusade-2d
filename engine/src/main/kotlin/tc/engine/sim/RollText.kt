package tc.engine.sim

import tc.engine.i18n.Lang
import tc.engine.i18n.Names
import tc.engine.i18n.Tr

/**
 * The words of a roll as the player reads them (APP-68). A roll's title, step labels, verdicts and outcome are English ids that code and tests
 * compare ("RISKY DASH - Yeoman", "HIT", "OUT OF ACTION"): they never change with the language. In English the id is the text; another language looks
 * its words up in the catalog under `roll.<id>` and shows the names of models and weapons as [Names] does. A word the catalog lacks shows as it is.
 */
object RollText {
    private val NOT_KEY = Regex("[^a-z0-9]+")
    fun keyOf(id: String): String = "roll." + id.lowercase().replace("'", "").replace(NOT_KEY, "_").trim('_')

    /** A step label, a verdict, an outcome or the first part of a title. An outcome made of two ("HIT - DOWN") is read part by part. */
    fun word(id: String): String = Tr.each { wordOf(Tr.read(id)) }
    private fun wordOf(id: String): String {
        if (Tr.lang == Lang.EN) return id
        part(id)?.let { return it }
        val cut = id.indexOf(" - ")
        if (cut > 0) return wordOf(id.substring(0, cut)) + " - " + wordOf(id.substring(cut + 3))
        if (id.startsWith("RISKY ")) Names.known(id.removePrefix("RISKY "))?.let { return "RISKY $it" }   // a failed RISKY weapon
        return id
    }
    private fun part(id: String): String? = keyOf(id).takeIf { it in Tr.catalog(Lang.EN) }?.let { Tr.t(it) } ?: Names.known(id)

    /** A title: what was rolled, then whom it is about ("RISKY DASH - Yeoman", "Bolt-Action Rifle -> Yeoman", "INJURY - Yeoman (falls 6")"). */
    fun title(id: String): String = Tr.each { titleOf(Tr.read(id)) }
    private fun titleOf(id: String): String {
        if (Tr.lang == Lang.EN) return id
        val m = SPLIT.find(id) ?: return wordOf(id)
        return wordOf(id.substring(0, m.range.first)) + m.value + subject(id.substring(m.range.last + 1))
    }
    private val SPLIT = Regex(" (?:->|-) ")
    private val SIDE = Regex("side ([AB])")

    private fun subject(s: String): String {
        Names.known(s)?.let { return it }
        SIDE.matchEntire(s)?.let { return Tr.t("roll.of_side", "side" to it.groupValues[1]) }
        var cut = s.indexOf(" (")
        while (cut > 0) { Names.known(s.substring(0, cut))?.let { return it + s.substring(cut) }; cut = s.indexOf(" (", cut + 1) }
        return s
    }
}
