package tc.engine.play.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tc.engine.campaign.CampaignAi
import tc.engine.campaign.Campaigns
import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Rosters
import tc.engine.sim.MapIo
import tc.engine.sim.TableCheck
import tc.engine.sim.randomTable

/** APP-241: a piece of work too long for the web page's only thread, as text, so that the engine's Worker can do it. [lang]: of the texts in its answer. */
@Serializable
data class PageJob(val kind: Kind, val arg: String, val lang: Lang = Tr.lang) {
    enum class Kind {
        /** A map ([MapIo]) in, its [TableCheck] out. */
        MAP_CHECK,
        /** A seed in, a table the generator accepts out ([randomTable]). */
        MAP_RANDOM,
        /** A model's id in, the ids of the weapons it can buy out ([Rosters.arms]), one to a line. */
        BOUGHT,
        /** A campaign in its Campaign Phase in, the same played on by the rivals ([CampaignAi.play]) out. */
        PHASE,
    }

    fun encode(): String = Json { encodeDefaults = true }.encodeToString(serializer(), this)

    /** The answer. It is in [Tr.lang]: the Worker sets that to [lang] first. */
    fun run(data: GameData): String = when (kind) {
        Kind.MAP_CHECK -> TableCheck.of(MapIo.fromJson(arg)).encode()
        Kind.MAP_RANDOM -> MapIo.toJson(randomTable(arg.toLong(), checked = true))
        Kind.BOUGHT -> Rosters.arms(data, arg).joinToString("\n")
        Kind.PHASE -> Campaigns.toJson(CampaignAi.play(data, Campaigns.fromJson(arg)!!).campaign)
    }

    companion object { fun decode(text: String): PageJob = Json.decodeFromString(serializer(), text) }
}
