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

/** A list of saved warbands, kept as one JSON list in the device's saved values [prefs] (Android's private preferences, a browser's local storage). */
internal open class RosterShelf(private val prefs: String) {
    fun all(d: Device): List<Roster> = Rosters.fromJson(d.prefs(prefs).string("list") ?: "[]").sortedBy { it.name.lowercase() }

    private fun write(d: Device, list: List<Roster>) = d.prefs(prefs).put("list", Rosters.toJson(list))

    /** [name], or "name 2", "name 3" and so on while a saved warband has it (case apart). */
    fun freeName(d: Device, name: String): String {
        val taken = all(d).mapTo(HashSet()) { it.name.lowercase() }
        return if (name.lowercase() !in taken) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it.lowercase() !in taken }
    }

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

/** The Builder's warbands. */
internal object RosterStore : RosterShelf("rosters") {
    /** What every lobby picks from (match setup, simulator, quick match): the saved warbands plus the samples no saved one shadows by name. */
    fun pool(d: Device): List<Roster> { val saved = all(d); return saved + SAMPLE_WARBANDS.filter { s -> saved.none { it.name == s.name } } }
}

/** BUILDER-34: the warbands approved for the campaign, apart from the Builder's: what is done in one list leaves the other as it was. */
internal object CampaignRosters : RosterShelf("campaign-rosters") {
    /** A copy of the Builder's [r] under a free name. */
    fun bring(d: Device, r: Roster): Roster = r.copy(name = freeName(d, r.name)).also { save(d, it) }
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
