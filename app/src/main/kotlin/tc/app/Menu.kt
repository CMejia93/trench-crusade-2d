package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.InteractiveSession
import tc.engine.roster.Format
import tc.engine.roster.Templates

/**
 * APP-111: what the main menu shows, built from plain values so a unit test can check it: the eight tiles in order (APP-122: all equal, Skirmish then
 * Quick match first), the warband count on the builder's tile, and the Rematch line
 * when a match setup is remembered (both warbands picked; until APP-113 that is the in-process [Holder] setup).
 */
internal data class MenuModel(val tiles: List<Tile>, val rematch: String?, val saved: Int) {
    /** One tile: the screen it opens (the names `MainActivity` switches on), a text glyph, the title and a short note. */
    data class Tile(val screen: String, val icon: String, val title: String, val note: String)

    /** The remembered match setup, names already as shown; a null warband was never picked. */
    data class Pick(val scenario: String, val format: String, val mine: String?, val theirs: String?)

    fun tile(screen: String): Tile = tiles.first { it.screen == screen }

    companion object {
        /** Tile columns of the one even grid: four across on a wide screen (two rows), two in portrait (four rows). */
        fun columns(wide: Boolean): Int = if (wide) 4 else 2

        fun of(saved: Int, pick: Pick?): MenuModel = MenuModel(
            listOf(
                Tile("play", "⚔", Tr.t("ui.setup.title"), Tr.t("ui.menu.setup.note")),
                Tile("quick", "🎲", Tr.t("ui.menu.quick"), Tr.t("ui.menu.quick.note")),
                Tile("builder", "✎", Tr.t("ui.menu.builder"), Tr.n("ui.menu.builder.saved", saved)),
                Tile("sim", "⇄", Tr.t("ui.menu.versus"), Tr.t("ui.menu.versus.note")),
                Tile("calc", "%", Tr.t("ui.menu.calc"), Tr.t("ui.menu.calc.note")),
                Tile("guide", "📖", Tr.t("ui.menu.guide"), Tr.t("ui.menu.guide.note")),
                Tile("library", "📚", Tr.t("ui.menu.library"), Tr.t("ui.menu.library.note")),
                Tile("options", "⚙", Tr.t("ui.menu.options"), Tr.t("ui.menu.options.note")),
            ),
            pick?.let(::summary), saved,
        )

        /** "Scenario I · 700 · My list vs Their list"; null unless both warbands were picked. */
        fun summary(p: Pick): String? {
            val mine = p.mine ?: return null
            val theirs = p.theirs ?: return null
            return Tr.t("ui.menu.rematch.summary", "scenario" to p.scenario, "format" to p.format, "mine" to mine.removePrefix(Templates.PREFIX), "theirs" to theirs.removePrefix(Templates.PREFIX))
        }

        /** The match setup kept in [Holder] for this process. */
        fun holderPick(): Pick = Pick(
            shownName(Holder.setupScenario.name), (Format.byKey(Holder.setupDucats) ?: Format.F700).label, Holder.setupMine,
            // APP-113: a random opponent reads as such, not as its stored marker
            Holder.setupTheirs?.let { t -> if (t != RANDOM) t else Holder.setupTheirFaction?.let { Tr.t("ui.setup.randomOf", "faction" to factionName(it)) } ?: Tr.t("ui.setup.randomAny") },
        )
    }
}

/**
 * APP-122: the main menu, one even grid of eight equal tiles that fills the screen with no scrolling (a page scroll only below
 * [fitsWithoutScroll]). Wide (landscape phone): a header panel on the left, then the Rematch card and a 4 x 2 grid. Narrow (portrait):
 * a compact header, the Rematch card, then a 2 x 4 grid. [onStart] receives the match a Rematch starts at once.
 */
@Composable
fun MenuScreen(onStart: (InteractiveSession) -> Unit = {}, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val saved = remember { RosterStore.all(ctx).size }
    val model = MenuModel.of(saved, MenuModel.holderPick())
    // ▶ plays the remembered setup again when both warbands still exist and fit its format; otherwise the match setup opens to fix it
    val rematch = {
        val st = SetupState(Holder.data, RosterStore.pool(ctx))
        if (st.ready) { st.save(); onStart(st.session()) } else go("play")
    }
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().displayCutoutPadding()) {
        val fits = fitsWithoutScroll(maxWidth, maxHeight)
        if (lobbyIsWide(maxWidth, maxHeight)) {
            val body = Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(8.dp)
            Row(body, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuHeader(Modifier.weight(0.26f).then(if (fits) Modifier.fillMaxHeight() else Modifier.heightIn(min = 280.dp)), wide = true)
                Column(Modifier.weight(0.74f).then(if (fits) Modifier.fillMaxHeight() else Modifier.heightIn(min = 280.dp)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    model.rematch?.let { RematchCard(it, rematch, Modifier.height(52.dp)) }
                    TileGrid(model, MenuModel.columns(true), go, Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            val body = Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(8.dp)
            Column(body, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MenuHeader(Modifier.fillMaxWidth(), wide = false)
                model.rematch?.let { RematchCard(it, rematch, Modifier.height(64.dp)) }
                TileGrid(model, MenuModel.columns(false), go, if (fits) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().height(4 * 104.dp))
            }
        }
    }
}

/** The tiles in rows of [columns], every row and every tile the same size, 8 dp gutters; the rows share the height, so the grid reaches the bottom edge. */
@Composable
private fun TileGrid(model: MenuModel, columns: Int, go: (String) -> Unit, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in model.tiles.chunked(columns)) Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in row) MenuTile(t, go, Modifier.weight(1f).fillMaxHeight())
        }
    }

/** The title panel: the app's name, the rules version and the installed version on one line, the update banner, and four of our own sprite figures. */
@Composable
private fun MenuHeader(modifier: Modifier, wide: Boolean) {
    val ctx = LocalContext.current
    val version = remember { appVersion(ctx) }
    Column(modifier.panel(false).padding(if (wide) 12.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FitText("Trench Crusade 2D Alpha", maxSp = if (wide) 22.sp else 20.sp, minSp = 14.sp, maxLines = if (wide) 2 else 1, color = P.bone, fontWeight = FontWeight.Bold)
        FitText(Tr.t("ui.menu.rules") + " · " + Tr.t("ui.menu.version", "v" to version), maxSp = 12.sp, color = P.brass, fontWeight = FontWeight.Bold)
        UpdateBanner()
        if (wide) Spacer(Modifier.weight(1f))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // four figures across the panel, at most 64 dp each
            val size: Dp = minOf(64.dp, (maxWidth - 8.dp) / MENU_FIGURES.size)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                for (id in MENU_FIGURES) UnitFigure(id, size, moving = true)
            }
        }
    }
}

/** Our own pixel figures (APP-36 sheets), one each from four factions; never the publisher's art (plan decision 1). */
private val MENU_FIGURES = listOf("lieutenant", "praetor", "janissary", "plague-knight")

/** One menu tile: icon and title (shrinks, two lines, never "…") on top, the note (two lines) under it. All eight look the same. */
@Composable
private fun MenuTile(t: MenuModel.Tile, go: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier.clip(shape).background(P.slate, shape).border(1.dp, P.brass, shape).clickable(role = Role.Button) { go(t.screen) }.padding(10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t.icon, fontSize = 22.sp, color = P.brass)
            FitText(t.title.uppercase(), Modifier.weight(1f), maxSp = 14.sp, minSp = 11.sp, maxLines = 2, color = P.brass, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em)
        }
        Spacer(Modifier.height(4.dp))
        Text(t.note, color = P.ash, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Clip)
    }
}

/** "Rematch: Scenario I · 700 · Mine vs Theirs" with ▶ (the whole card plays it); the summary wraps to a second line rather than ending in "…". */
@Composable
private fun RematchCard(summary: String, onPlay: () -> Unit, modifier: Modifier) {
    val desc = Tr.t("ui.menu.rematch.desc")
    Row(
        modifier.fillMaxWidth().panel(true).clickable(role = Role.Button, onClick = onPlay).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Tr.t("ui.menu.rematch").uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
            FitText(summary, maxSp = 13.sp, maxLines = 2, color = P.bone)
        }
        Box(Modifier.size(48.dp).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) { Text("▶", color = P.gold, fontSize = 22.sp) }
    }
}

/** BUILD-3c: "Version 0.2.150 is out: Download" when the update check found a newer release; the button opens its page in the browser (nothing is installed by the app). */
@Composable
private fun UpdateBanner() {
    val rel = UpdateCheck.available ?: return
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().background(P.gold.copy(alpha = 0.12f), RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Tr.t("ui.update.banner", "v" to rel.name), color = P.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = {
            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(rel.url))) }
        }) { Text(Tr.t("ui.update.download")) }
    }
}
