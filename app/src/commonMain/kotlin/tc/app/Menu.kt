package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.net.SavedMatch

/**
 * APP-111: what the main menu shows, built from plain values so a unit test can check it. APP-148: the three large play buttons ([main]:
 * Skirmish, Load match, Quick match), the six small ones ([more]) in their order, the warband count on the builder's tile, and the three
 * rows of the newest saved match, when there is one (APP-211). APP-108: [online], the wide Play online button between them, where there is a relay.
 */
internal data class MenuModel(val main: List<Tile>, val more: List<Tile>, val load: Load?, val saved: Int, val online: Tile? = null) {
    /** One tile: the screen it opens (the names [AppRoot] switches on), a text glyph, the title and a short note. */
    data class Tile(val screen: String, val icon: String, val title: String, val note: String)

    /** The Load match button's three rows: "700 · Scenario I · Turn 2", "You: My list", "AI: Their list". */
    data class Load(val match: String, val mine: String, val theirs: String)

    fun tile(screen: String): Tile = (main + listOfNotNull(online) + more).first { it.screen == screen }

    companion object {
        /** [hidden]: the screens this platform does not have ([Device.hidden]). [online]: a match over the network can be played; [waiting]: the opponent in the one to resume. */
        fun of(saved: Int, newest: SavedMatch?, hidden: Set<String> = emptySet(), online: Boolean = false, waiting: String? = null): MenuModel = MenuModel(
            main = listOf(
                Tile("play", "⚔", Tr.t("ui.setup.title"), Tr.t("ui.menu.setup.note")),
                Tile("saves", "📂", Tr.t("ui.menu.load"), Tr.t("ui.menu.load.none")),
                Tile("quick", "🎲", Tr.t("ui.menu.quick"), Tr.t("ui.menu.quick.note")),
            ),
            more = listOf(
                Tile("builder", "✎", Tr.t("ui.menu.builder"), Tr.n("ui.menu.builder.saved", saved)),
                Tile("sim", "⇄", Tr.t("ui.menu.versus"), Tr.t("ui.menu.versus.note")),
                Tile("library", "📚", Tr.t("ui.menu.library"), Tr.t("ui.menu.library.note")),
                Tile("guide", "📖", Tr.t("ui.menu.guide"), Tr.t("ui.menu.guide.note")),
                Tile("calc", "%", Tr.t("ui.menu.calc"), Tr.t("ui.menu.calc.note")),
                Tile("options", "⚙", Tr.t("ui.menu.options"), Tr.t("ui.menu.options.note")),
            ).filter { it.screen !in hidden },
            load = newest?.let(::loadOf), saved = saved,
            online = if (online) Tile("online", "🌐", Tr.t("ui.online.title"), if (waiting == null) Tr.t("ui.online.note") else Tr.t("ui.online.note.waiting", "name" to waiting)) else null,
        )

        /** The three rows, as the list of saved matches has them too. */
        fun loadOf(m: SavedMatch): Load = Load(
            listOf(m.title.format, shownName(m.title.scenario), if (m.turn < 1) Tr.t("ui.saves.deploying") else Tr.t("ui.saves.turn", "n" to m.turn)).filter { it.isNotEmpty() }.joinToString(" · "),
            Tr.t("ui.saves.you", "name" to m.title.mine),
            Tr.t(if (m.title.two) "ui.saves.player2" else "ui.saves.ai", "name" to m.title.theirs),
        )
    }
}

/**
 * APP-148: the main menu, filling the screen with no scrolling (a page scroll only below [fitsWithoutScroll]). Wide (landscape phone): a slim
 * title strip, a row of the three large buttons (Skirmish, Load match, Quick match) and a row of the six small ones. Narrow (portrait): a compact
 * header, the three large buttons stacked, then the small ones in three rows of two.
 */
@Composable
fun MenuScreen(go: (String) -> Unit) {
    val device = rememberDevice()
    val saved = remember { RosterStore.all(device).size }
    val newest = remember { MatchStore.all(device).firstOrNull() }
    val waiting = remember { if (device.relay != null) OnlineStore.read(device)?.opponent else null }
    val model = MenuModel.of(saved, newest, device.hidden, online = device.relay != null, waiting = waiting)
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
        val fits = fitsWithoutScroll(maxWidth, maxHeight)
        val short = maxHeight < 720.dp
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val body = Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(8.dp)
        Column(body, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // a share of the height when it all fits, a fixed height inside the page scroll
            fun tall(share: Float, fixed: Dp) = Modifier.fillMaxWidth().then(if (fits) Modifier.weight(share) else Modifier.height(fixed))
            if (wide) {
                MenuStrip()
                Row(tall(1.4f, 160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in model.main) MainButton(t, model.load, go, Modifier.weight(1f).fillMaxHeight())
                }
                model.online?.let { OnlineButton(it, go, Modifier.fillMaxWidth().height(48.dp)) }
                Row(tall(1f, 112.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in model.more) MenuTile(t, go, stacked = true, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                val full = short && model.online != null   // the figures' room goes to the Play online button
                MenuHeader(if (!short) 64.dp else if (device.update == null && !full) 48.dp else null)
                for (t in model.main) MainButton(t, model.load, go, tall(if (full) 1.35f else 1.2f, 104.dp))
                model.online?.let { OnlineButton(it, go, Modifier.fillMaxWidth().height(if (short) 44.dp else 56.dp)) }
                for (row in model.more.chunked(2)) Row(tall(1f, 104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in row) MenuTile(t, go, stacked = false, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** "Rules v1.1 · Version 0.2.534". */
@Composable
private fun versionLine(): String {
    val device = rememberDevice()
    val version = remember { device.version }
    return Tr.t("ui.menu.rules") + " · " + Tr.t("ui.menu.version", "v" to version)
}

/** Portrait: the app's name, the rules and app version, the update banner, and four of our own sprite figures at most [figure] tall (none when null: a short screen gives their room to the banner). */
@Composable
private fun MenuHeader(figure: Dp?) =
    Column(Modifier.fillMaxWidth().panel(false).padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText(APP_TITLE, maxSp = 20.sp, minSp = 14.sp, color = P.bone, fontWeight = FontWeight.Bold)
        FitText(versionLine(), maxSp = 12.sp, color = P.brass, fontWeight = FontWeight.Bold)
        UpdateBanner(Modifier.fillMaxWidth())
        if (figure != null) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val size: Dp = minOf(figure, (maxWidth - 8.dp) / MENU_FIGURES.size)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                for (id in MENU_FIGURES) Box(Modifier.size(size)) { UnitFigure(id, size, moving = true) }   // the room is kept while the sheet loads, so nothing jumps
            }
        }
    }

/** Landscape: the same on one slim line, the figures at the right end (left out on a narrow screen while the update banner needs the room). */
@Composable
private fun MenuStrip() = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val banner = rememberDevice().update != null
    val figures = !banner || maxWidth >= 800.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).panel(false).padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FitText(APP_TITLE, Modifier.weight(1f), maxSp = 20.sp, minSp = 12.sp, color = P.bone, fontWeight = FontWeight.Bold)
        FitText(versionLine(), Modifier.weight(1f), maxSp = 12.sp, minSp = 9.sp, color = P.brass, fontWeight = FontWeight.Bold)
        if (banner) UpdateBanner(Modifier.weight(1.2f))
        if (figures) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            for (id in MENU_FIGURES) Box(Modifier.size(32.dp)) { UnitFigure(id, 32.dp, moving = true) }
        }
    }
}

private const val APP_TITLE = "Trench Crusade 2D Alpha"

/** Our own pixel figures (APP-36 sheets), one each from four factions; never the publisher's art (plan decision 1). */
private val MENU_FIGURES = listOf("lieutenant", "praetor", "janissary", "plague-knight")

/**
 * APP-148: one of the three large play buttons: icon and title, then the note. Load match shows the newest one's three rows instead (each on one
 * line that shrinks, wrapping only at the smallest size); with no match saved it is greyed and off, and keeps its note.
 */
@Composable
private fun MainButton(t: MenuModel.Tile, load: MenuModel.Load?, go: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    val rows = load.takeIf { t.screen == "saves" }
    val grey = t.screen == "saves" && rows == null
    Column(
        modifier.testTag("menu.${t.screen}").alpha(if (grey) 0.5f else 1f).clip(shape).background(P.slate, shape).border(1.dp, P.gold, shape)
            // the label, not a content description, so a screen reader still reads the three rows
            .clickable(enabled = !grey, role = Role.Button, onClickLabel = if (rows != null) Tr.t("ui.menu.load.desc") else null) { go(t.screen) }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t.icon, fontSize = 20.sp, color = P.gold, style = TIGHT)
            FitText(t.title.uppercase(), Modifier.weight(1f), maxSp = 18.sp, minSp = 12.sp, color = P.gold, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, style = TIGHT)
        }
        Spacer(Modifier.height(3.dp))
        if (rows == null) FitText(t.note, maxSp = 13.sp, minSp = 10.sp, maxLines = 2, color = P.ash, style = TIGHT)
        else for (line in listOf(rows.match, rows.mine, rows.theirs))
            FitText(line, maxSp = 13.sp, minSp = 10.sp, maxLines = 2, shrinkFirst = true, color = P.bone, style = TIGHT)
    }
}

/** APP-108: the wide Play online button, icon, title and note on one line. */
@Composable
private fun OnlineButton(t: MenuModel.Tile, go: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier.testTag("menu.${t.screen}").clip(shape).background(P.slate, shape).border(1.dp, P.gold, shape).clickable(role = Role.Button) { go(t.screen) }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(t.icon, fontSize = 18.sp, color = P.gold, style = TIGHT)
        FitText(t.title.uppercase(), Modifier.weight(1f), maxSp = 16.sp, minSp = 11.sp, color = P.gold, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, style = TIGHT)
        FitText(t.note, Modifier.weight(1.4f), maxSp = 13.sp, minSp = 10.sp, maxLines = 2, color = P.ash, style = TIGHT)
    }
}

/**
 * One of the six small buttons: icon beside the title, the note under them; [stacked] (landscape): the icon above the title, centred, the note
 * only when the button is at least 120 dp wide.
 */
@Composable
private fun MenuTile(t: MenuModel.Tile, go: (String) -> Unit, stacked: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    BoxWithConstraints(
        modifier.testTag("menu.${t.screen}").clip(shape).background(P.slate, shape).border(1.dp, P.brass, shape).clickable(role = Role.Button) { go(t.screen) },
        contentAlignment = if (stacked) Alignment.Center else Alignment.CenterStart,
    ) {
        if (stacked) Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.icon, fontSize = 22.sp, color = P.brass, style = TIGHT)
            Spacer(Modifier.height(4.dp))
            FitText(t.title.uppercase(), maxSp = 14.sp, minSp = 10.sp, maxLines = 3, color = P.brass, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, letterSpacing = 0.04.em, style = TIGHT)
            if (this@BoxWithConstraints.maxWidth >= 120.dp) {
                Spacer(Modifier.height(4.dp))
                FitText(t.note, maxSp = 11.sp, minSp = 9.sp, maxLines = 3, color = P.ash, textAlign = TextAlign.Center, style = TIGHT)
            }
        } else {
            val low = maxHeight < 84.dp
            Column(Modifier.padding(horizontal = 10.dp, vertical = if (low) 4.dp else 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t.icon, fontSize = if (low) 18.sp else 22.sp, color = P.brass, style = TIGHT)
                    FitText(t.title.uppercase(), Modifier.weight(1f), maxSp = if (low) 12.sp else 14.sp, minSp = 11.sp, maxLines = 2, color = P.brass, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, style = TIGHT)
                }
                Spacer(Modifier.height(if (low) 2.dp else 4.dp))
                FitText(t.note, maxSp = 11.sp, minSp = 9.sp, maxLines = 2, color = P.ash, style = TIGHT)
            }
        }
    }
}

/** BUILD-3c: "Version 0.2.150 is out: Download" when the update check found a newer release; the button opens its page in the browser (nothing is installed by the app). */
@Composable
private fun UpdateBanner(modifier: Modifier) {
    val rel = rememberDevice().update ?: return
    val links = LocalUriHandler.current
    Row(modifier.background(P.gold.copy(alpha = 0.12f), RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Tr.t("ui.update.banner", "v" to rel.version), color = P.gold, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = {
            runCatching { links.openUri(rel.url) }
        }) { Text(Tr.t("ui.update.download")) }
    }
}
