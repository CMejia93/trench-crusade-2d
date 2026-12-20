package tc.engine.play

import kotlinx.serialization.Serializable
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.rules.ExplainLine
import tc.engine.rules.Kind
import tc.engine.rules.LineMark
import tc.engine.rules.SectionKind
import tc.engine.sim.RollEvent
import tc.engine.sim.RollText

/** APP-92: what a [HistoryEntry] records, so the structured log can word it. */
enum class LogKind { OTHER, TRAVEL, SHOOT, FIGHT, SPECIAL, END }

/** APP-157: the four kinds of marker a model carries. */
enum class MarkerKind { BLOOD, INFECTION, SIN, BLESSING }

/** APP-157: [model] gained ([change] > 0) or lost ([change] < 0) markers of [kind] between one history entry and the one before it. */
@Serializable data class MarkerDelta(val model: Int, val kind: MarkerKind, val change: Int)

/** APP-157: a [MarkerDelta] as the log words it, e.g. "+2 Blood Markers on Grail Thrall"; [kind] colours its pill. */
data class LogMarker(val kind: MarkerKind, val text: String)

/**
 * APP-92 (docs/plans/2026-12-17-app-92-structured-log.md): one thing done, as the structured log shows it: [text] (actor, what, target, weapon,
 * in the player's language), the [modifiers] named by the rolls behind it (cover, long range, +DICE or -DICE and why), the [result] word and the
 * [rollIds] of every roll behind it (each opens its full calculation).
 */
data class LogAction(
    val actor: Int, val kind: LogKind, val text: String, val target: Int?, val modifiers: List<String>, val result: String,
    val rollIds: List<Int>, val reaction: Boolean,
    /** APP-157: the markers placed or removed since the entry before it, one line each. */
    val markers: List<LogMarker> = emptyList(),
)

/** APP-92: one Activation: its number over the game (0: before the first), the model whose Activation it is, and what was done in it, oldest first. */
data class LogActivation(val turn: Int, val no: Int, val actor: Int, val actions: List<LogAction>) {
    /** Every model that did something in it or had something done to it. */
    val models: Set<Int> get() = actions.flatMap { listOfNotNull(it.actor, it.target) }.toSet()
}

/** APP-92: one Turn (round) of the log and its Activations, oldest first. */
data class LogTurn(val turn: Int, val activations: List<LogActivation>)

/** APP-92: builds the structured log from the session's history and roll events; no game state of its own. */
object GameLog {
    /**
     * The log of [history] (oldest first), grouped by Turn and Activation, oldest first. [rolls] are the session's roll events (any order; a roll
     * not among them is still linked, only its modifiers are not known); [name] gives a model's shown name.
     */
    fun build(history: List<HistoryEntry>, rolls: List<RollEvent>, name: (Int) -> String): List<LogTurn> {
        val byId = rolls.associateBy { it.id }
        return history.groupBy { it.turn }.entries.sortedBy { it.key }.map { (turn, es) ->
            LogTurn(turn, es.groupBy { it.activation }.map { (no, acts) ->
                val owner = acts.firstOrNull { !it.reaction }?.actor ?: acts.first().actor
                LogActivation(turn, no, owner, acts.map { action(it, byId, name) })
            })
        }
    }

    /** One entry as a log line, with the modifiers of its rolls. */
    fun action(e: HistoryEntry, rolls: Map<Int, RollEvent>, name: (Int) -> String): LogAction {
        val who = name(e.actor)
        val target = e.target?.let(name) ?: ""
        val weapon = if (e.weapon.isEmpty()) "" else Names.weaponNamed(e.weapon)
        val text = when (e.kind) {
            LogKind.TRAVEL -> Tr.t(when (e.result) { "charge" -> "log.charge"; "dash" -> "log.dash"; "retreat" -> "log.retreat"; "evade" -> "log.evade"; else -> "log.move" },
                "actor" to who, "n" to e.inches)
            LogKind.SHOOT -> if (e.target == null) Tr.t("log.shoot_point", "actor" to who, "weapon" to weapon) else Tr.t("log.shoot", "actor" to who, "target" to target, "weapon" to weapon)
            LogKind.FIGHT -> Tr.t("log.fight", "actor" to who, "target" to target, "weapon" to weapon)
            LogKind.SPECIAL -> if (e.target == null) Tr.t("log.special", "actor" to who, "label" to (Names.known(e.weapon) ?: e.weapon)) else Tr.t("log.special_at", "actor" to who, "label" to (Names.known(e.weapon) ?: e.weapon), "target" to target)
            LogKind.END -> e.text
            LogKind.OTHER -> "$who: ${e.text}"
        }
        val result = if (e.kind == LogKind.SHOOT || e.kind == LogKind.FIGHT) RollText.word(e.result) else ""
        return LogAction(e.actor, e.kind, text, e.target, modifiers(e.rollIds.mapNotNull { rolls[it] }), result, e.rollIds, e.reaction, e.markers.map { marker(it, name) })
    }

    /** APP-157: "+2 Blood Markers on Grail Thrall" or "-1 Blessing Marker on Hell Knight". */
    fun marker(d: MarkerDelta, name: (Int) -> String): LogMarker {
        val n = kotlin.math.abs(d.change)
        val kind = Tr.n("log.marker.${d.kind.name.lowercase()}", n)
        return LogMarker(d.kind, Tr.t(if (d.change > 0) "log.marker.gain" else "log.marker.lose", "n" to n, "kind" to kind, "model" to name(d.model)))
    }

    /**
     * The modifiers named in [rolls]' explanations: every line that adds or removes dice or changes a total (the charge distances left out), and a
     * cover that was ignored, each once, as "label (source): +1 DICE".
     */
    fun modifiers(rolls: List<RollEvent>): List<String> =
        rolls.flatMap { r -> r.explain?.sections.orEmpty().filter { it.kind != SectionKind.CHARGE }.flatMap { it.lines } }
            .filter { (it.kind != Kind.INFO && (it.amount ?: 0) != 0) || it.mark == LineMark.COVER_IGNORED }
            .map(::modifier).distinct()

    fun modifier(l: ExplainLine): String {
        val head = if (l.source.isBlank() || l.source == l.label) l.label else "${l.label} (${l.source})"
        val n = l.amount ?: return head
        val signed = if (n > 0) "+$n" else "$n"
        return if (l.kind == Kind.DICE) Tr.t("log.mod_dice", "head" to head, "v" to signed) else Tr.t("log.mod_flat", "head" to head, "v" to signed)
    }
}
