package tc.app

import tc.engine.sim.MapEdit
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import kotlin.random.Random

/** APP-199: whether a player's own map can be played on, as its last check said. */
internal enum class MapState { READY, WARNINGS, BLOCKED }

/** One saved map: [layout] is null when it cannot be read; [state] is null until it is checked by this version of the app. */
internal class OwnMap(val id: String, val name: String, val layout: MapLayout?, val state: MapState?)

/**
 * APP-199: the player's own maps, in the device's saved values "tables": one entry per map under its id (`MapIo`'s file), and what its last check said under
 * "<id>.check" with the version of the app that made it. An id is "own-" and a random part, made once and kept through renames: `Maps.wallThickness` reads it.
 */
internal object TableStore {
    private const val CHECK = ".check"
    private fun prefs(d: Device) = d.prefs("tables")

    fun all(d: Device): List<OwnMap> {
        val kept = prefs(d).all()
        return kept.filterKeys { !it.endsWith(CHECK) }.map { (id, v) -> read(d, id, v as? String, kept[id + CHECK] as? String) }.sortedWith(compareBy(nameOrder()) { it.name })
    }

    private fun read(d: Device, id: String, text: String?, check: String?): OwnMap {
        // a map the game could not build is as good as one that cannot be read
        val l = runCatching { MapIo.fromJson(text!!).let { if (it.id == id) it else it.with(id = id) }.also { require(MapEdit.problem(it) == null); Maps.board(it) } }.getOrNull()
        val state = check?.split('|', limit = 2)?.takeIf { it.size == 2 && it[1] == d.version }?.let { c -> MapState.entries.firstOrNull { it.name == c[0] } }
        return OwnMap(id, l?.name ?: id, l, state.takeIf { l != null })
    }

    /** Keeps [l] under its id; false when the device has no room for it (a browser's storage is small). */
    fun save(d: Device, l: MapLayout, state: MapState? = null): Boolean =
        runCatching { prefs(d).put(mapOf(l.id to MapIo.toJson(l), l.id + CHECK to state?.let { "${it.name}|${d.version}" })) }.isSuccess

    fun setState(d: Device, id: String, state: MapState) { runCatching { prefs(d).put(id + CHECK, "${state.name}|${d.version}") } }

    fun delete(d: Device, id: String) = prefs(d).put(mapOf(id to null, id + CHECK to null))

    /** An id no saved map has. */
    fun newId(d: Device, rng: Random = Random.Default): String {
        val taken = prefs(d).all().keys
        while (true) {
            val id = "own-" + (1..10).map { "0123456789abcdefghijklmnopqrstuvwxyz"[rng.nextInt(36)] }.joinToString("")
            if (id !in taken) return id
        }
    }

    /** A new map of the player's with the pieces of [l]: its own id and [name], and none of a built-in table's texts. */
    fun copyOf(d: Device, l: MapLayout, name: String): MapLayout =
        MapLayout(newId(d), name, l.w, l.h, l.placements, levels = l.levels, objectives = l.objectives, zone = l.zone, mirror = l.mirror)

    /** [name], or with the first free number after it when a saved map has that name. */
    fun freeName(d: Device, name: String): String {
        val names = all(d).map { it.name.lowercase() }.toSet()
        return if (name.lowercase() !in names) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it.lowercase() !in names }
    }
}
