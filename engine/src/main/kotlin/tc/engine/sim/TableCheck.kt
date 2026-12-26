package tc.engine.sim

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * APP-241: what the map builder says about a table: the [lines] that block it or warn about it, and by id the scenarios it suits and does not suit. As text, so
 * that the web page's Worker can make it ([encode]); [Misfit.why] is in the language in use.
 */
@Serializable
data class TableCheck(val lines: List<Line>, val fits: List<String>, val misfits: List<Misfit>) {
    /** [key] names its text (`ui.maps.check.<key>`); [cells] of the board to mark. */
    @Serializable data class Line(val key: String, val blocks: Boolean, val cells: List<PosDto>)
    /** [need] and [have]: Objective Markers. */
    @Serializable data class Misfit(val scenario: String, val why: String, val need: Int, val have: Int)

    fun encode(): String = Json.encodeToString(serializer(), this)

    companion object {
        /** About how a table is set up in turns, which a finished map is not. */
        private val NOT_SHOWN = setOf("objectives-placed-first")
        /** Checks whose id ends in a piece's own id, or in a part of the table. */
        private val PER_PIECE = listOf("trench-width", "legacy-trench", "route")

        fun decode(text: String): TableCheck = Json.decodeFromString(serializer(), text)

        fun keyOf(id: String): String = if (id.startsWith("route-") && id.endsWith("mm")) "route-large" else PER_PIECE.firstOrNull { id.startsWith("$it-") } ?: id

        /** Takes 0.1 to 0.7 s: never on the thread that draws. */
        fun of(l: MapLayout): TableCheck {
            val lines = MapValidator.playable(l).findings.filter { it.check.id !in NOT_SHOWN }.groupBy { keyOf(it.check.id) to it.blocks }
                .map { (k, all) -> Line(k.first, k.second, all.flatMapTo(LinkedHashSet()) { it.check.cells }.map { PosDto(it.x, it.y, it.up) }) }.sortedByDescending { it.blocks }
            val fits = ArrayList<String>(); val not = ArrayList<Misfit>()
            val have = Maps.board(l).objectiveFeatures.size
            for (s in Scenario.all) s.misfit(l)?.let { not += Misfit(s.id, it, s.objectives.size, have) } ?: run { fits += s.id }
            return TableCheck(lines, fits, not)
        }
    }
}

/**
 * A table made at random, to be changed by hand. [checked]: one the generator accepts, looked for in up to 12 tries (about 0.2 s each on a PC); else, and when none is
 * found, the first it can build.
 */
fun randomTable(seed: Long, checked: Boolean): MapLayout {
    val profile = MapProfile.SQUARE_36.copy(maxAttempts = 12)
    if (checked) (MapGenerator.generate(profile, seed) as? MapGenSuccess)?.let { return it.layout }
    for (attempt in 0..200) try { MapGenerator.build(profile, seed, attempt)?.let { return it } } catch (e: PlacementFailure) { continue }
    return MapEdit.empty("random", "random")
}
