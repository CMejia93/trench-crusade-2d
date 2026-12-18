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
import androidx.compose.ui.text.style.TextAlign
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
 * APP-111: what the main menu shows, built from plain values so a unit test can check it: the tiles in order (Quick match first and
 * larger, the small row of Quickstart rules, Library and Options last), the warband count on the builder's tile, and the Rematch line
 * when a match setup is remembered (both warbands picked; until APP-113 that is the in-process [Holder] setup).
 */
internal data class MenuModel(val tiles: List<Tile>, val rematch: String?, val saved: Int) {
    enum class Kind { PRIMARY, NORMAL, SMALL }

    /** One tile: the screen it opens (the names `MainActivity` switches on), a text glyph, the title, an optional note. */
    data class Tile(val screen: String, val icon: String, val title: String, val note: String?, val kind: Kind = Kind.NORMAL)

    /** The remembered match setup, names already as shown; a null warband was never picked. */
    data class Pick(val scenario: String, val format: String, val mine: String?, val theirs: String?)

    fun tile(screen: String): Tile = tiles.first { it.screen == screen }

    companion object {
        fun of(saved: Int, pick: Pick?): MenuModel = MenuModel(
            listOf(
                Tile("quick", "🎲", Tr.t("ui.menu.quick"), Tr.t("ui.menu.quick.note"), Kind.PRIMARY),
                Tile("play", "⚔", Tr.t("ui.setup.title"), Tr.t("ui.menu.setup.note")),
                Tile("builder", "✎", Tr.t("ui.menu.builder"), Tr.n("ui.menu.builder.saved", saved)),
                Tile("sim", "⇄", Tr.t("ui.menu.versus"), Tr.t("ui.menu.versus.note")),
                Tile("calc", "%", Tr.t("ui.menu.calc"), Tr.t("ui.menu.calc.note")),
                Tile("guide", "📖", Tr.t("ui.menu.guide"), null, Kind.SMALL),
                Tile("library", "📚", Tr.t("ui.menu.library"), null, Kind.SMALL),
                Tile("options", "⚙", Tr.t("ui.menu.options"), null, Kind.SMALL),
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
 * APP-111: the main menu. On a wide screen (landscape phone) two columns fill the screen without scrolling: a header (title, rules
 * version, app version, update banner, a few of our own figures) and the tiles; narrow (portrait), the header on top and the tiles in
 * two columns, scrolling. [onStart] receives the match a Rematch starts at once.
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
        if (lobbyIsWide(maxWidth, maxHeight)) Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MenuHeader(Modifier.weight(0.38f).fillMaxHeight(), wide = true)
            Column(Modifier.weight(0.62f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                model.rematch?.let { RematchCard(it, rematch) }
                Row(Modifier.weight(2f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MenuTile(model.tile("quick"), go, Modifier.weight(1.15f).fillMaxHeight())
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MenuTile(model.tile("play"), go, Modifier.weight(1f).fillMaxWidth())
                        MenuTile(model.tile("builder"), go, Modifier.weight(1f).fillMaxWidth())
                    }
                }
                TileRow(model, listOf("sim", "calc"), go, Modifier.weight(1f))
                TileRow(model, listOf("guide", "library", "options"), go, Modifier.height(48.dp))
            }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MenuHeader(Modifier.fillMaxWidth(), wide = false)
            model.rematch?.let { RematchCard(it, rematch) }
            MenuTile(model.tile("quick"), go, Modifier.fillMaxWidth().height(96.dp))
            TileRow(model, listOf("play", "builder"), go, Modifier.height(72.dp))
            TileRow(model, listOf("sim", "calc"), go, Modifier.height(72.dp))
            TileRow(model, listOf("guide", "library", "options"), go, Modifier.height(48.dp))
        }
    }
}

@Composable
private fun TileRow(model: MenuModel, screens: List<String>, go: (String) -> Unit, modifier: Modifier) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (s in screens) MenuTile(model.tile(s), go, Modifier.weight(1f).fillMaxHeight())
    }

/** The title panel: the app's name, the rules version, the installed version, the update banner, and four of our own sprite figures. */
@Composable
private fun MenuHeader(modifier: Modifier, wide: Boolean) {
    val ctx = LocalContext.current
    val version = remember { appVersion(ctx) }
    Column(modifier.panel(false).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Trench Crusade 2D Alpha", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = P.bone)
        Text(Tr.t("ui.menu.rules"), color = P.brass, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
        Text(Tr.t("ui.menu.version", "v" to version), color = P.ash, fontSize = 12.sp)
        UpdateBanner()
        if (wide) Spacer(Modifier.weight(1f))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // four figures across the panel, at most 64 dp each (the first thing to shrink on a 640 dp screen)
            val size: Dp = minOf(64.dp, (maxWidth - 24.dp) / MENU_FIGURES.size)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                for (id in MENU_FIGURES) UnitFigure(id, size, moving = true)
            }
        }
    }
}

/** Our own pixel figures (APP-36 sheets), one each from four factions; never the publisher's art (plan decision 1). */
private val MENU_FIGURES = listOf("lieutenant", "praetor", "janissary", "plague-knight")

@Composable
private fun MenuTile(t: MenuModel.Tile, go: (String) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    val color = when (t.kind) { MenuModel.Kind.PRIMARY -> P.gold; MenuModel.Kind.NORMAL -> P.brass; MenuModel.Kind.SMALL -> P.ash }
    val m = modifier.heightIn(min = 48.dp).clip(shape)
        .background(if (t.kind == MenuModel.Kind.PRIMARY) P.gold.copy(alpha = 0.14f) else P.slate, shape)
        .border(if (t.kind == MenuModel.Kind.PRIMARY) 1.5.dp else 1.dp, if (t.kind == MenuModel.Kind.SMALL) P.hair else color, shape)
        .clickable(role = Role.Button) { go(t.screen) }
    when (t.kind) {
        MenuModel.Kind.PRIMARY -> Column(m.padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t.icon, fontSize = 30.sp)
            Text(t.title.uppercase(), color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, textAlign = TextAlign.Center, maxLines = 2)
            t.note?.let { Text(it, color = P.ash, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        }
        MenuModel.Kind.NORMAL -> Row(m.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t.icon, fontSize = 22.sp, color = color)
            Column(Modifier.weight(1f)) {
                Text(t.title.uppercase(), color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em, maxLines = 2, overflow = TextOverflow.Ellipsis)
                t.note?.let { Text(it, color = P.ash, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
        MenuModel.Kind.SMALL -> Row(m.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(t.icon, fontSize = 16.sp)
            Spacer(Modifier.width(6.dp))
            Text(t.title.uppercase(), color = P.bone, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "Rematch: Scenario I · 700 · Mine vs Theirs" with ▶ (the whole card plays it). */
@Composable
private fun RematchCard(summary: String, onPlay: () -> Unit) {
    val desc = Tr.t("ui.menu.rematch.desc")
    Row(
        Modifier.fillMaxWidth().height(52.dp).panel(true).clickable(role = Role.Button, onClick = onPlay).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Tr.t("ui.menu.rematch").uppercase(), color = P.brass, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
            Text(summary, color = P.bone, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
