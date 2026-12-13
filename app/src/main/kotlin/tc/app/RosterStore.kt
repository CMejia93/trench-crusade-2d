package tc.app

import android.content.Context
import tc.engine.roster.Roster
import tc.engine.roster.Rosters

/** Saved warbands, kept as one JSON list in private preferences. */
object RosterStore {
    private const val KEY = "list"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("rosters", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Roster> = Rosters.fromJson(prefs(ctx).getString(KEY, "[]") ?: "[]").sortedBy { it.name.lowercase() }
    /** What every lobby picks from (match setup, simulator, quick match): the saved warbands plus the samples no saved one shadows by name. */
    fun pool(ctx: Context): List<Roster> { val saved = all(ctx); return saved + SAMPLE_WARBANDS.filter { s -> saved.none { it.name == s.name } } }

    private fun write(ctx: Context, list: List<Roster>) { prefs(ctx).edit().putString(KEY, Rosters.toJson(list)).apply() }

    /** Saves under the roster's name, replacing a roster of the same name. */
    fun save(ctx: Context, r: Roster) = write(ctx, all(ctx).filter { !it.name.equals(r.name, ignoreCase = true) } + r)

    fun delete(ctx: Context, name: String) = write(ctx, all(ctx).filter { it.name != name })

    /** Adds rosters pasted from text; returns how many were new or replaced. */
    fun import(ctx: Context, text: String): Int {
        val incoming = Rosters.fromJson(text).filter { it.name.isNotBlank() && it.models.isNotEmpty() }
        incoming.forEach { save(ctx, it) }
        return incoming.size
    }
}

/** A named model configuration ("Praetor + Blind Rage") that can be added to any warband of that faction. One name per variant id. */
data class Preset(val name: String, val key: String)

object PresetStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("presets", Context.MODE_PRIVATE)

    fun all(ctx: Context): List<Preset> = try {
        val a = org.json.JSONArray(prefs(ctx).getString("list", "[]") ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Preset(o.getString("name"), o.getString("key")) } }.sortedBy { it.name.lowercase() }
    } catch (e: Exception) { emptyList() }

    private fun write(ctx: Context, list: List<Preset>) {
        val a = org.json.JSONArray(); list.forEach { a.put(org.json.JSONObject().put("name", it.name).put("key", it.key)) }
        prefs(ctx).edit().putString("list", a.toString()).apply()
    }

    /** Saves a preset; it replaces any preset with the same name or the same variant, so renaming is just saving again. */
    fun save(ctx: Context, p: Preset) = write(ctx, all(ctx).filter { !it.name.equals(p.name, ignoreCase = true) && it.key != p.key } + p)

    fun delete(ctx: Context, key: String) = write(ctx, all(ctx).filter { it.key != key })
}
