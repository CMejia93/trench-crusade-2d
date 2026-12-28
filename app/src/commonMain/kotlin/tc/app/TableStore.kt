package tc.app

import kotlinx.coroutines.CancellationException
import tc.engine.i18n.Tr
import tc.engine.sim.Board
import tc.engine.sim.MapEdit
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Pos
import kotlin.random.Random

/** APP-199: whether a player's own map can be played on, as its last check said. */
internal enum class MapState { READY, WARNINGS, BLOCKED }

/** One saved map: [layout] is null when it cannot be read; [state] is null until it is checked by this version of the app. */
internal class OwnMap(val id: String, val name: String, val layout: MapLayout?, val state: MapState?)

/** APP-200: what an import of a shared map came to; [why] is the key of the text that says why not. */
internal sealed class MapImport {
    /** [wallsChanged]: it had to take a new id, and its walls are not as thick as they were (`Maps.wallThickness` reads the id). */
    class Done(val map: MapLayout, val wallsChanged: Boolean) : MapImport()
    class Already(val name: String) : MapImport()
    class Refused(val why: String) : MapImport()
}

/** APP-200: the largest text taken for a map. */
internal const val MAX_MAP_TEXT = 1_000_000

/** APP-200: a map's name as the screens show it: the player's own as typed (never translated), a built-in table's in the language in use. */
internal fun mapName(l: MapLayout): String = if (l.id.startsWith(TableStore.OWN)) l.name else shownName(l.name)

/**
 * APP-199: the player's own maps, in the device's saved values "tables": one entry per map under its id (`MapIo`'s file), and what its last check said under
 * "<id>.check" with the version of the app that made it. An id is "own-" and a random part, made once and kept through renames: `Maps.wallThickness` reads it.
 */
internal object TableStore {
    private const val CHECK = ".check"
    const val OWN = "own-"
    private val OWN_ID = Regex("own-[0-9a-z]{1,32}")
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

    /** APP-200: whether a map can be played on, checked now and kept; null when the check itself fails, which is not kept. */
    suspend fun check(d: Device, m: OwnMap): MapState? {
        val state = try { Checked(m.layout!!, d.checkMap(m.layout)).state } catch (e: CancellationException) { throw e } catch (e: Throwable) { return null }
        setState(d, m.id, state)
        return state
    }

    /**
     * APP-200: takes a shared map (`MapIo`'s file) into the player's maps. It keeps its id unless a different map has it, or it is not one a map of the
     * player's can have. Text that is not a map, is too long, or has pieces off the table or on each other is refused.
     */
    fun import(d: Device, text: String): MapImport {
        if (text.length > MAX_MAP_TEXT || text.encodeToByteArray().size > MAX_MAP_TEXT) return MapImport.Refused("ui.maps.import.tooBig")
        val read = runCatching { MapIo.fromJson(text.trim()) }.getOrNull() ?: return MapImport.Refused("ui.maps.import.notMap")
        val board = runCatching { require(MapEdit.problem(read) == null); Maps.board(read) }.getOrNull() ?: return MapImport.Refused("ui.maps.import.broken")
        val name = read.name.filter { it >= ' ' }.trim().take(40).ifEmpty { Tr.t("ui.maps.newName") }
        val kept = prefs(d).all()
        val own = OWN_ID.matches(read.id)
        if (own) (kept[read.id] as? String)?.let { there ->
            // the same map under another name (renamed here, or numbered when it came in) is not a second one
            val old = runCatching { MapIo.fromJson(there) }.getOrNull()
            if (old != null && MapIo.toJson(old.with(name = name)) == MapIo.toJson(read.with(name = name))) return MapImport.Already(old.name)
        }
        val id = if (own && read.id !in kept) read.id else newId(d)
        val map = read.with(id = id, name = freeName(d, name))
        if (!save(d, map)) return MapImport.Refused("ui.maps.full")
        return MapImport.Done(map, id != read.id && !sameCells(board, Maps.board(map)))
    }

    private fun sameCells(a: Board, b: Board): Boolean = a.width == b.width && a.height == b.height &&
        (0 until a.width).all { x -> (0 until a.height).all { y -> Pos(x, y).let { a.at(it) == b.at(it) && a.heightAt(it) == b.heightAt(it) } } }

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
        MapLayout(newId(d), name, l.w, l.h, l.placements, levels = l.levels, objectives = l.objectives, zone = l.zone, mirror = l.mirror, paving = l.paving, digs = l.digs, setting = l.setting, zoneRight = l.zoneRight)

    /** [name], or with the first free number after it when a saved map has that name. */
    fun freeName(d: Device, name: String): String {
        val names = all(d).map { it.name.lowercase() }.toSet()
        return if (name.lowercase() !in names) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it.lowercase() !in names }
    }
}
