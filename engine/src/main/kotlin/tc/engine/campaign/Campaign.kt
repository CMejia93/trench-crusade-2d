package tc.engine.campaign

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tc.engine.data.GameData
import tc.engine.dice.SeededRng

/**
 * BUILD-1 (`docs/plans/2026-12-25-build-1-campaign-mode.md`): a campaign of linked games (Rulebook pp.45-75), plain data that is saved as it is. Every die of the
 * campaign comes from [seed] and [rolls], the numbers drawn so far, so a campaign opened again rolls what it would have rolled ([Campaigns.rng]).
 */
@Serializable
data class Campaign(
    val id: String,
    val seed: Long,
    val rolls: Long = 0,
    /** How many games it has: 12 as the book, or fewer (Rulebook p.51 lets the players choose). The last one is The Great War. */
    val length: Int = 12,
    /** The game being prepared or played, from 1. */
    val round: Int = 1,
    val players: List<CampaignPlayer>,
    /** The Campaign Phase being worked through after a game ([CampaignPhase]); null between games. */
    val phase: Phase? = null,
    /** The games of this round still to play ([Rounds]). */
    val fixtures: List<Fixture> = emptyList(),
    val results: List<PlayedGame> = emptyList(),
    /** The game a person is playing now ([LiveGames]). */
    val live: LiveGame? = null,
    val version: Int = Campaigns.VERSION,
)

@Serializable
data class CampaignPlayer(
    val name: String,
    val human: Boolean,
    val warband: CampaignWarband,
    /** Campaign Victory Points (Rulebook p.50). */
    val cvp: Int = 0,
    val played: Int = 0,
)

/** The Warband Roster of a campaign: its people, the Strongbox (ducats), the Glory Points and the Arsenal (kit no model carries). */
@Serializable
data class CampaignWarband(
    val name: String,
    val faction: String,
    val variant: String? = null,
    /** The Patron (Rulebook pp.45-50), by id. */
    val patron: String? = null,
    val strongbox: Int = 0,
    val glory: Int = 0,
    val models: List<CampaignModel> = emptyList(),
    val arsenal: List<Item> = emptyList(),
    /** The Locations discovered (War Journal, Rulebook p.59): each only once. */
    val journal: List<String> = emptyList(),
    /** What the warband has gained for the rest of the campaign, by id: Exploration Skills, the right to buy Glory Items. One entry for each time. */
    val perks: List<String> = emptyList(),
    /** Warband limits of pieces of Battlekit raised by 1 (Knowledge of Sciences, Money Can Buy Anything): the item, once for each time. */
    val limitRaises: List<String> = emptyList(),
    /** Killed in this Campaign Phase, and may still be brought back in its Quartermaster Step: Re-creation (Sultanate p.25), Resurrection (Trench Pilgrims p.11). */
    val fallen: List<CampaignModel> = emptyList(),
    /** The next number for a model or an item; never used twice. */
    val nextId: Int = 1,
)

/** One person of the warband. The key the match plays ([key]) is worked out from [base], [kit], [upgrades] and what the campaign did to the model. */
@Serializable
data class CampaignModel(
    val id: Int,
    /** The name the player gave; null: the entry's own name. */
    val name: String? = null,
    /** The warband entry. */
    val base: String,
    /** What the entry itself cost, its INNATE kit included. */
    val paidDucats: Int = 0,
    val paidGlory: Int = 0,
    /** Abilities, powers and other upgrades bought for the model: they never leave it (Rulebook p.44). */
    val upgrades: List<Item> = emptyList(),
    val kit: List<Item> = emptyList(),
    /** Parts of the entry taken off that are not Battlekit ("~x" tokens of the model key). */
    val strips: List<String> = emptyList(),
    /** Promoted to ELITE in the campaign (Rulebook p.55). */
    val promoted: Boolean = false,
    val xp: Int = 0,
    val skills: List<String> = emptyList(),
    /** What the Trauma Table left on it, by rule id, Hardened and Prominent Scar included. */
    val injuries: List<String> = emptyList(),
    /** Dark Memory and Prominent Scar: the names of the warbands they are about (Rulebook p.54), by injury id. */
    val foes: Map<String, List<String>> = emptyMap(),
    /** The ACTION chosen for Skill & Expertise (Rulebook p.57), an [Expertise] name. */
    val expertise: String? = null,
    /** What was chosen for a Skill that needs a piece of Battlekit, by Skill id (Knowledge of Sciences, Imported Wares, Rulebook pp.46-49). */
    val choices: Map<String, String> = emptyMap(),
    val scars: Int = 0,
    /** Promotion Dice rolled without a 6: after five the next one counts as a 6 (Rulebook p.55). */
    val promotionFails: Int = 0,
    /** Tokens of the model key that a discovery gave the model (Holy DNA, the Golem's own...), by rule id (Rulebook pp.61-63). */
    val gifts: List<String> = emptyList(),
    /** Experience Points of a Re-creation, for the next Promotions Step (our reading: the Quartermaster Step makes no Advancement Rolls). */
    val owedXp: Int = 0,
    /** It cannot play the next game (Minor Wound, Rulebook p.54). */
    val sitsOut: Boolean = false,
) {
    /** Ducats the model counts for against the Threshold Value (Rulebook p.52): what was paid for it, discounts included; found kit counts nothing (p.59). */
    val value: Int get() = paidDucats + upgrades.sumOf { it.paidDucats } + kit.sumOf { it.paidDucats }
    val valueGlory: Int get() = paidGlory + upgrades.sumOf { it.paidGlory } + kit.sumOf { it.paidGlory }
}

/** One physical piece of Battlekit (or one upgrade of a model), with what was paid for it. */
@Serializable
data class Item(
    val uid: Int,
    val id: String,
    /** The armoury it was borrowed from (`id@SRC` in a model key). */
    val source: String? = null,
    val paidDucats: Int = 0,
    val paidGlory: Int = 0,
    /** Found, not bought: it counts nothing toward the Threshold (Rulebook p.59). */
    val free: Boolean = false,
    /** It cannot leave its model: bought at that model's own price (Rulebook p.64), or its rules say so. */
    val bound: Boolean = false,
    /** What the campaign did to the piece: a suit of Armour treated with Golgotha tektites, the item a Battlefield Title raised the limit of. */
    val mark: String? = null,
)

/** The Warband Threshold Table (Rulebook p.52). */
object Threshold {
    private val VALUES = listOf(700, 800, 900, 1000, 1100, 1200, 1300, 1400, 1500, 1600, 1700, 1800)
    private val FIELD = listOf(10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 22)
    /** The Threshold Value of game [n] (from 1); past the table, its last row. */
    fun value(n: Int) = VALUES[(n - 1).coerceIn(VALUES.indices)]
    fun fieldStrength(n: Int) = FIELD[(n - 1).coerceIn(FIELD.indices)]
}

/** The Threshold Value of the warband's game [game]: 200 less for a Papal States Intervention Force (Specialist Force, New Antioch p.16). */
fun CampaignWarband.threshold(game: Int): Int = Threshold.value(game) + (tc.engine.roster.Variants.byId(variant)?.budgetAdjust ?: 0)

object Campaigns {
    /** The version of the save format; [fromJson] brings older ones up to it and refuses newer ones. */
    const val VERSION = 1
    /** Ducats a campaign warband starts with (Rulebook p.42). */
    const val START = 700

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /** The campaign's dice, where they stand. Save [SeededRng.drawn] back into [Campaign.rolls]. */
    fun rng(c: Campaign): SeededRng = SeededRng(c.seed).also { it.skip(c.rolls) }

    fun toJson(c: Campaign): String = JsonObject(json.encodeToJsonElement(Campaign.serializer(), c).jsonObject + ("version" to JsonPrimitive(VERSION))).toString()

    /** Null for a text that is no campaign, or one saved by a newer app. */
    fun fromJson(text: String): Campaign? = try {
        val o = Json.parseToJsonElement(text).jsonObject
        val v = o["version"]?.jsonPrimitive?.int ?: 0
        if (v !in 1..VERSION) null else json.decodeFromJsonElement(Campaign.serializer(), migrate(o, v)).copy(version = VERSION)
    } catch (e: Exception) { null }

    /** A save of version [from], as today's. Each change of the format adds its step here. */
    private fun migrate(o: JsonObject, from: Int): JsonObject = o.also { check(from <= VERSION) }
}
