package tc.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import tc.engine.campaign.Campaign
import tc.engine.campaign.Campaigns
import tc.engine.campaign.LiveGames
import tc.engine.play.GameDriver

/** BUILD-1 C7: the campaigns, each as text under its id in the device's saved values "campaigns", at most [MAX]. */
internal object CampaignStore {
    const val MAX = 3
    /** Goes up with every change, for the screens that show a campaign. */
    var version by mutableIntStateOf(0)
        private set
    private fun prefs(d: Device) = d.prefs("campaigns")

    /** In the order of their ids, which is the order they were begun in. */
    fun all(d: Device): List<Campaign> = prefs(d).all().toList().sortedBy { it.first }.mapNotNull { (_, v) -> (v as? String)?.let(Campaigns::fromJson) }
    fun get(d: Device, id: String): Campaign? = prefs(d).string(id)?.let(Campaigns::fromJson)
    /** False when the device has no room: what was kept before stays. */
    fun save(d: Device, c: Campaign): Boolean = runCatching { prefs(d).put(c.id, Campaigns.toJson(c)) }.isSuccess.also { version++ }
    fun delete(d: Device, id: String) { prefs(d).put(mapOf(id to null)); version++ }

    /** The match [s] of the campaign game [tag] is over ([over]), or goes on after an Undo: the campaign notes its result at once, so that it is not lost with the app. */
    fun match(d: Device, s: GameDriver, tag: String, over: Boolean) {
        val c = get(d, LiveGames.campaignOf(tag))?.takeIf { LiveGames.isLive(it, tag) } ?: return
        if (!over) { if (c.live?.reports != null) save(d, LiveGames.ended(c, null)); return }
        if (c.live?.reports == null) s.ask(LiveGames.question(c)) { r -> postToUi { get(d, c.id)?.takeIf { LiveGames.isLive(it, tag) }?.let { save(d, LiveGames.ended(it, r)) } } }
    }
}
