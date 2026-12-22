package tc.engine.play

import kotlinx.serialization.Serializable
import tc.engine.i18n.Names
import tc.engine.sim.AuraRadius
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.Status
import tc.engine.sim.hornAffects
import tc.engine.sim.hymnsRadius
import tc.engine.sim.lanxAffects
import tc.engine.sim.saintsWith

/** Whom an aura reaches, seen from its source: its own side (the source included where the rule says so) or the enemy. */
@Serializable enum class Reach { FRIENDS, ENEMIES }

/**
 * APP-169: one aura on the table, for the screens to draw as a ring round its source's base. [radius] is inches from the edge of the source's base
 * (as [GameState.within] measures it), taken from [AuraRadius], the same number the rule's helper uses. [ruleId] is the id of the effect icon it
 * gives ("aura-onward" ...; the auras that give no icon have an id of their own). [reached] holds the models inside it that the rule applies to.
 */
@Serializable data class AuraView(
    val sourceId: Int, val radius: Double, val ruleId: String, val name: String, val glyph: String, val buff: Boolean, val reaches: Reach,
    val reached: List<Int> = emptyList(),
)

/** APP-169: every aura the rules apply, read from the engine's own state with the predicates of the helpers that apply them. */
object Auras {
    /** One kind of aura: who projects it, how far, whom it reaches, what the target must be, and whether a source counts for itself ([self], friends only). */
    internal class Kind(
        val ruleId: String, val name: String, val glyph: String, val buff: Boolean, val reaches: Reach,
        val radius: (GameState, ModelState) -> Int, val source: (GameState, ModelState) -> Boolean,
        val self: Boolean = true, val affects: (GameState, ModelState) -> Boolean = { _, _ -> true },
    )

    private fun fixed(n: Int): (GameState, ModelState) -> Int = { _, _ -> n }
    private fun ability(id: String): (GameState, ModelState) -> Boolean = { _, m -> id in m.def.abilities }
    private fun gear(id: String): (GameState, ModelState) -> Boolean = { _, m -> id in m.def.gear }
    private fun saint(id: String): (GameState, ModelState) -> Boolean = { g, m -> m in g.saintsWith(id) }

    internal val KINDS: List<Kind> = listOf(
        Kind("aura-onward", "Onward Christian Soldiers!", "✠", true, Reach.FRIENDS, fixed(AuraRadius.ONWARD), ability("onward-christian-soldiers")) { _, t -> "NEW ANTIOCH" in t.def.keywords },
        Kind("aura-bagpipes", "Bagpipes", "♪", true, Reach.FRIENDS, fixed(AuraRadius.BAGPIPES), { g, m -> g.data.gearOf(m.def).any { "BAGPIPES" in it.tags } }),
        Kind("aura-instrument", "Musical Instrument", "♫", true, Reach.FRIENDS, fixed(AuraRadius.INSTRUMENT), { _, m -> "musical-instrument" in m.def.gear || "bells-of-warding" in m.def.gear }),
        Kind("aura-wrath", "Seething Heat", "▲", true, Reach.FRIENDS, fixed(AuraRadius.WRATH), saint("seething-heat")),
        Kind("aura-whispers", "Sinister Whispers", "☽", true, Reach.FRIENDS, fixed(AuraRadius.WHISPERS), { _, m -> "urn-of-bitter-ashes" in m.def.gear }),
        Kind("aura-lust", "Penetrating Gaze", "◉", false, Reach.ENEMIES, fixed(AuraRadius.LUST), saint("penetrating-gaze")),
        Kind("aura-sloth", "Soporific Smog", "☁", false, Reach.ENEMIES, fixed(AuraRadius.SLOTH), saint("soporific-smog")),
        Kind("aura-banshee", "Barbed Wire Banshee", "⚡", false, Reach.ENEMIES, fixed(AuraRadius.BANSHEE), ability("barbed-wire-banshee-aura")),
        Kind("aura-maw", "Maw of Comparison", "◔", false, Reach.ENEMIES, fixed(AuraRadius.MAW), saint("maw-of-comparison")),
        Kind("aura-sin", "Aura of Sin", "⛧", false, Reach.ENEMIES, fixed(AuraRadius.SIN), saint("aura-of-sin")),
        Kind("aura-hymns", "Unholy Hymns", "♬", false, Reach.ENEMIES, { g, m -> g.hymnsRadius(m) }, ability("unholy-hymns")),
        Kind("aura-lanx", "Lanx Ciborum Exquisitorum", "⚖", false, Reach.ENEMIES, fixed(AuraRadius.LANX), { g, m -> g.data.gearOf(m.def).any { it.id == "lanx-ciborum-exquisitorum" } }) { g, t -> g.lanxAffects(t) },
        Kind("aura-buzzing", "Maddening Buzzing", "✺", false, Reach.ENEMIES, fixed(AuraRadius.BUZZING), ability("maddening-buzzing")),
        Kind("aura-harmony", "Dread Harmony", "♩", false, Reach.ENEMIES, fixed(AuraRadius.HARMONY), ability("leviathal-chorus")),
        // APP-176
        Kind("aura-righteousness", "Path of Righteousness", "☩", true, Reach.FRIENDS, fixed(AuraRadius.RIGHTEOUSNESS), ability("path-of-righteousness"), self = false) { _, t -> "PILGRIM" in t.def.keywords },
        Kind("aura-meridianum", "Daemonium Meridianum", "☀", false, Reach.ENEMIES, fixed(AuraRadius.MERIDIANUM), saint("daemonium-meridianum")),
        Kind("aura-sandstorm", "Banner of Desert Wind", "≈", false, Reach.ENEMIES, fixed(AuraRadius.SANDSTORM), { _, m -> "banner-of-desert-wind" in m.def.gear && m.status != Status.DOWN }),
        Kind("aura-amass-enemies", "Amass Wealth", "❖", false, Reach.ENEMIES, fixed(AuraRadius.AMASS_WEALTH), saint("amass-wealth")),
        Kind("aura-amass-friends", "Amass Wealth", "❖", true, Reach.FRIENDS, fixed(AuraRadius.AMASS_WEALTH), saint("amass-wealth")),
        Kind("aura-horn", "Horn of Luxuria", "♡", false, Reach.ENEMIES, fixed(AuraRadius.HORN), gear("horn-of-luxuria")) { _, t -> hornAffects(t) },
        // only the Drowned Choir's Wretched have it: without one on its side a Drowned Chorister shows no ring
        Kind("aura-wretched", "A Wretched Chorus", "♭", true, Reach.FRIENDS, fixed(AuraRadius.WRETCHED), { g, m -> m.def.id == "drowned-chorister" && g.models.any { it.side == m.side && "wretched-chorus" in it.def.abilities } }) { _, t -> "wretched-chorus" in t.def.abilities },
    )

    /** The auras of every model on the table that projects one; a Down model still projects, one taken Out never does (no helper asks for more, but the Banner of Desert Wind: not while its bearer is Down). */
    fun of(g: GameState): List<AuraView> {
        val out = ArrayList<AuraView>()
        val onTable = g.models.filter { it.onTable }
        for (k in KINDS) for (s in onTable) {
            if (!k.source(g, s)) continue
            val r = k.radius(g, s)
            val reached = onTable.filter { t -> (if (k.reaches == Reach.FRIENDS) t.side == s.side else t.side != s.side) && (k.self || t !== s) && k.affects(g, t) && g.within(s, t, r) }.map { it.id }
            out += AuraView(s.id, r.toDouble(), k.ruleId, Names.rule(k.name), k.glyph, k.buff, k.reaches, reached)
        }
        return out
    }
}
