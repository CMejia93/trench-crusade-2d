package tc.app

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import tc.engine.roster.Roster
import tc.engine.roster.Rosters

/** Saved warbands, kept as one JSON list in the device's saved values "rosters" (Android's private preferences, a browser's local storage). */
internal object RosterStore {
    private const val KEY = "list"

    fun all(d: Device): List<Roster> = Rosters.fromJson(d.prefs("rosters").string(KEY) ?: "[]").sortedBy { it.name.lowercase() }
    /** What every lobby picks from (match setup, simulator, quick match): the saved warbands plus the samples no saved one shadows by name. */
    fun pool(d: Device): List<Roster> { val saved = all(d); return saved + SAMPLE_WARBANDS.filter { s -> saved.none { it.name == s.name } } }

    private fun write(d: Device, list: List<Roster>) = d.prefs("rosters").put(KEY, Rosters.toJson(list))

    /** Saves under the roster's name, replacing a roster of the same name. */
    fun save(d: Device, r: Roster) = write(d, all(d).filter { !it.name.equals(r.name, ignoreCase = true) } + r)

    fun delete(d: Device, name: String) = write(d, all(d).filter { it.name != name })

    /** Adds rosters pasted from text; returns how many were new or replaced. */
    fun import(d: Device, text: String): Int {
        val incoming = Rosters.fromJson(text).filter { it.name.isNotBlank() && it.models.isNotEmpty() }
        incoming.forEach { save(d, it) }
        return incoming.size
    }
}

/** A named model configuration ("Praetor + Blind Rage") that can be added to any warband of that faction. One name per variant id. */
data class Preset(val name: String, val key: String)

internal object PresetStore {
    fun all(d: Device): List<Preset> = parse(d.prefs("presets").string("list") ?: "[]").sortedBy { it.name.lowercase() }

    /** The presets in [text], `[{"name": .., "key": ..}, ..]`; none when it cannot be read. */
    fun parse(text: String): List<Preset> = try {
        Json.parseToJsonElement(text).jsonArray.map { e -> e.jsonObject.let { o -> Preset(o.getValue("name").jsonPrimitive.content, o.getValue("key").jsonPrimitive.content) } }
    } catch (e: Exception) { emptyList() }

    fun text(list: List<Preset>): String = buildJsonArray { list.forEach { p -> add(buildJsonObject { put("name", p.name); put("key", p.key) }) } }.toString()

    private fun write(d: Device, list: List<Preset>) = d.prefs("presets").put("list", text(list))

    /** Saves a preset; it replaces any preset with the same name or the same variant, so renaming is just saving again. */
    fun save(d: Device, p: Preset) = write(d, all(d).filter { !it.name.equals(p.name, ignoreCase = true) && it.key != p.key } + p)

    fun delete(d: Device, key: String) = write(d, all(d).filter { it.key != key })
}
