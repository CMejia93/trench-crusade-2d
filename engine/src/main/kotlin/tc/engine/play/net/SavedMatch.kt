package tc.engine.play.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** APP-211: the table when a player was asked for a choice, after [answers] answers: [table] is a digest of the Turn, who acts, every model and the Victory Points. */
@Serializable data class MatchMark(val answers: Int, val table: String)

/** APP-211: how the lists name a match: its format, its scenario (untranslated), the warbands of the player and the opponent, and whether [two] people play it here. */
@Serializable data class MatchTitle(val format: String, val scenario: String, val mine: String, val theirs: String, val two: Boolean = false,
    /** BUILD-1: the game of a campaign it is ([tc.engine.campaign.LiveGames.tag]). */
    val campaign: String? = null) {
    fun encode(): String = json.encodeToString(serializer(), this)
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(text: String): MatchTitle? = try { json.decodeFromString(serializer(), text) } catch (_: IllegalArgumentException) { null }
    }
}

/**
 * APP-211: a saved match as the list shows it. The match itself is a [MatchRecord], kept beside this one, so that the list needs to read none of them and
 * one of an older app can still be shown. [id] comes from the dice, so the same match has it again after an Undo or a load, and a new start another one.
 * [score]: the Victory Points, the player's first. [ticket]: takes the seat again in a match a Worker plays. [turn]: below 0 when nobody knows it, [score] is empty then. [refused]: it did not come back the same.
 */
@Serializable data class SavedMatch(
    val id: String, val app: String, val at: Long, val title: MatchTitle, val turn: Int, val turns: Int, val score: List<Int>, val ticket: SeatTicket? = null, val refused: Boolean = false,
) {
    fun encode(): String = json.encodeToString(serializer(), this)
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun idOf(r: MatchRecord): String = idOf(r.papers.seed)
        fun idOf(seed: Long): String = seed.toULong().toString(16)
        fun decode(text: String): SavedMatch? = try { json.decodeFromString(serializer(), text) } catch (_: IllegalArgumentException) { null }
    }
}
