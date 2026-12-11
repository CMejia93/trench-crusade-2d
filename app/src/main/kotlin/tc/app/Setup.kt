package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.play.InteractiveSession
import tc.engine.roster.Roster
import tc.engine.sim.Look
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import tc.engine.sim.Terrain
import tc.engine.sim.Warband

/** Ready-made warbands so there is always something to pick, including as the AI's opponent. They are listed like any other warband and checked the same way. */
internal val SAMPLE_WARBANDS = listOf(
    Roster("Sample: Sultanate elite guard", mapOf("yuzbasi+janissary-veteran" to 1, "brazen-bull" to 1, "janissary+combat-helmet" to 1, "jabirean-alchemist" to 1, "sultanate-sapper" to 1), 700),
    Roster("Sample: Sultanate azeb horde", mapOf("yuzbasi" to 1, "lion-of-jabir" to 1, "azeb-skirmisher+light-skirmishers" to 6, "azeb-skirmisher+~jezzail+~trench-club+shotgun+trench-knife+standard-armour+gas-mask" to 1, "azeb-skirmisher+~jezzail+~trench-club+flamethrower+trench-knife" to 3), 700),
    Roster("Sample: Court infernal elite", mapOf("praetor" to 1, "desecrated-saint" to 1, "hell-knight+fear-upgrade+heavy-flamethrower" to 1, "sorcerer" to 1, "pit-locust" to 1), 700),
    Roster("Sample: Court rabble and fiends", mapOf("praetor" to 1, "yoke-fiend" to 5, "yoke-fiend+~trench-club+restraining-muzzle+shotgun" to 3, "wretched" to 4, "wretched+~trench-club+arquebus" to 3), 700),
    Roster("Sample: New Antioch elite squad", mapOf("lieutenant+combat-helmet" to 1, "sniper-priest" to 2, "trench-cleric+dup:pistol" to 1, "mech-infantry" to 3, "combat-medic" to 1), 700),
    Roster("Sample: New Antioch rifle line", mapOf("lieutenant+combat-helmet" to 1, "yeoman" to 4, "yeoman+mountaineer-kit" to 3, "shock-trooper" to 3, "combat-engineer" to 1, "combat-medic" to 1), 700),
)

/** Game sizes offered in the setup, the simulator and the options: the engine's list, 700 ducats and up (Rulebook p.42, p.52). */
internal val DUCATS = tc.engine.roster.Rosters.BUDGETS

/**
 * Match setup. Warbands are only listed here, never edited: each card shows the name, faction, subfaction, lineup, its cost
 * and whether it is legal at the ducats chosen for the match. "Warband builder" takes the player to the builder and brings them
 * back here once a warband is saved.
 */
@Composable
fun SetupScreen(onOpenBuilder: () -> Unit, onStart: (InteractiveSession) -> Unit) {
    val data = Holder.data
    val ctx = LocalContext.current
    var scenario by remember { mutableStateOf(Holder.setupScenario) }
    var mapId by remember { mutableStateOf(Holder.setupMapId) }
    var ducats by remember { mutableStateOf(Holder.setupDucats) }
    var style by remember { mutableStateOf(Holder.setupStyle) }
    var manual by remember { mutableStateOf(Holder.setupManual) }
    var second by remember { mutableStateOf(Holder.setupSecond) }
    var sizes by remember { mutableStateOf(Holder.setupSizes) }
    var mineName by remember { mutableStateOf(Holder.setupMine) }
    var theirName by remember { mutableStateOf(Holder.setupTheirs) }
    val saved = remember { RosterStore.all(ctx) }
    val all = remember { saved + SAMPLE_WARBANDS.filter { s -> saved.none { it.name == s.name } } }
    val sampleNames = SAMPLE_WARBANDS.map { it.name }.toSet()
    fun legal(r: Roster) = Rosters_ok(data, r, ducats)
    val mine = all.firstOrNull { it.name == mineName }
    val theirs = all.firstOrNull { it.name == theirName }
    val ready = mine != null && theirs != null && legal(mine) && legal(theirs)
    // the map: the scenario's own unless another that suits the scenario is picked
    val picked: MapLayout? = mapId?.let { Maps.byId(it) }?.takeIf { scenario.misfit(it) == null && it.id != scenario.mapId }
    val shownMap: MapLayout = picked ?: Maps.byId(scenario.mapId ?: "") ?: Maps.village
    val play: Scenario = if (picked == null) scenario else scenario.withMap(picked)

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Play against the AI", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)

        Label("Scenario")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SCENARIOS.forEach { sc -> Chip(sc.name, scenario === sc, { scenario = sc }) }
        }
        // tables built for the chosen game mode come first; the others can still be played where the scenario's objectives fit
        val ownMap = Maps.byId(scenario.mapId ?: "") ?: Maps.village
        val suited = Maps.madeFor(scenario.id).filter { it.id != ownMap.id && scenario.misfit(it) == null }
        val rest = Maps.all.filter { it.id != ownMap.id && it !in suited }
        Label("Tables built for ${scenario.name}")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("★ ${ownMap.name}", picked == null, { mapId = null })
            suited.forEach { l -> Chip("★ ${l.name}", picked?.id == l.id, { mapId = l.id }) }
        }
        Label("Other tables")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            rest.forEach { l -> Chip(l.name, picked?.id == l.id, { mapId = l.id }, enabled = scenario.misfit(l) == null) }
        }
        MapPreview(shownMap, scenario)
        Text((if (scenario.id in shownMap.madeFor) "★ " else "") + shownMap.name, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (shownMap.scene.isNotEmpty()) Text(shownMap.scene, color = P.bone, fontSize = 12.sp)
        if (shownMap.logic.isNotEmpty()) Text("Layout: " + shownMap.logic, color = P.ash, fontSize = 11.sp)
        else Text(shownMap.blurb, color = P.ash, fontSize = 11.sp)
        Text("${Maps.PLAY}\" × ${Maps.H}\" between two 3\" deployment zones · raised levels at ${shownMap.levels.joinToString(", ") { "$it\"" }}", color = P.muted, fontSize = 10.sp)
        scenario.advice(shownMap)?.let { Text("⚠ $it", color = P.amber, fontSize = 11.sp) }
        rest.filter { scenario.misfit(it) != null }.takeIf { it.isNotEmpty() }?.let { off ->
            Text("Greyed out: terrain lies on an objective of ${scenario.name} (${off.joinToString { it.name }}).", color = P.muted, fontSize = 10.sp)
        }
        Label("Ducats for this match")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DUCATS.forEach { d -> Chip("$d ◈", ducats == d, { ducats = d }) }
        }
        Label("AI style")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { STYLES.forEach { st -> Chip(st.name, style === st, { style = st }) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = manual, onCheckedChange = { manual = it }); Spacer(Modifier.width(8.dp)); Text("Deploy my models myself", fontSize = 14.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = second, onCheckedChange = { second = it }); Spacer(Modifier.width(8.dp)); Text("Play from the right edge", fontSize = 14.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = sizes, onCheckedChange = { sizes = it; Holder.setupSizes = it }); Spacer(Modifier.width(8.dp))
            Column {
                Text("Base sizes", fontSize = 14.sp)
                Text("Bases of 40-60 mm take room: models keep their distance and large ones are reached from further away.", fontSize = 11.sp, color = P.ash)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Your warband", Modifier.weight(1f))
            TacticalButton("✎ Warband builder", { saveChoices(scenario, mapId, ducats, style, manual, second, mineName, theirName); onOpenBuilder() }, filled = false)
        }
        WarbandPicker(data, all, ducats, mineName, sampleNames) { mineName = it }

        Label("AI warband")
        WarbandPicker(data, all, ducats, theirName, sampleNames) { theirName = it }

        TacticalButton(
            if (ready) "▶  Start game" else "Pick a legal warband for each side", {
                saveChoices(scenario, mapId, ducats, style, manual, second, mineName, theirName)
                onStart(Settings.applyTo(InteractiveSession(data, Warband("You", mine!!.modelIds(data)), Warband("AI", theirs!!.modelIds(data)), play, System.nanoTime(), if (second) 1 else 0, style, manual, blessingPrompts = true, baseSizes = sizes)))
            },
            Modifier.fillMaxWidth(), enabled = ready,
        )
        Spacer(Modifier.height(12.dp))
    }
}

/** Pick a faction first, then one of its warbands (illegal ones for [ducats] are listed but cannot be chosen). */
@Composable
internal fun WarbandPicker(data: tc.engine.data.GameData, all: List<Roster>, ducats: Int, selected: String?, sampleNames: Set<String>, onPick: (String?) -> Unit) {
    val factions = remember(all) { all.map { (factionOf(data, it) ?: "?") }.distinct().sorted() }
    var faction by remember { mutableStateOf(all.firstOrNull { it.name == selected }?.let { (factionOf(data, it) ?: "?") }) }
    FactionFilter(factions, faction) { f ->
        faction = f
        if (all.firstOrNull { it.name == selected }?.let { (factionOf(data, it) ?: "?") } != f) onPick(null)
    }
    if (faction == null) Text("Choose a faction to see its warbands", color = P.muted, fontSize = 12.sp)
    all.filter { (factionOf(data, it) ?: "?") == faction }.forEach { r ->
        val ok = Rosters_ok(data, r, ducats)
        WarbandCard(data, r, ducats, selected = r.name == selected, onClick = if (ok) ({ onPick(r.name) }) else null, badge = if (r.name in sampleNames) "sample" else null)
    }
}

@Composable
private fun FactionFilter(factions: List<String>, current: String?, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        factions.forEach { f -> Chip(f, current == f, { onPick(f) }) }
    }
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) = Text(text.uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = modifier)

internal fun Rosters_ok(data: tc.engine.data.GameData, r: Roster, ducats: Int) = legality(data, r, ducats).first.isEmpty()

private fun saveChoices(sc: tc.engine.sim.Scenario, mapId: String?, ducats: Int, style: tc.engine.sim.Personality, manual: Boolean, second: Boolean, mine: String?, theirs: String?) {
    Holder.setupScenario = sc; Holder.setupMapId = mapId; Holder.setupDucats = ducats; Holder.setupStyle = style
    Holder.setupManual = manual; Holder.setupSecond = second; Holder.setupMine = mine; Holder.setupTheirs = theirs
}

/**
 * A small picture of the table: terrain, raised ground, obstacles, smoke, the deployment zones and the objective pieces. "Show analysis" adds the
 * validator's diagnostics (cover cells, the three route families, the longest firing lanes, ground a 60mm base cannot cross) and its score.
 */
@Composable
private fun MapPreview(layout: MapLayout, scenario: Scenario) {
    val board = remember(layout) { Maps.board(layout) }
    var analysis by remember { mutableStateOf(false) }
    val report = remember(layout, analysis) {
        if (!analysis) null else (Maps.generatedPresets.firstOrNull { it.id == layout.id }?.let { Maps.generate(it).report } ?: tc.engine.sim.MapValidator.validate(layout))
    }
    val objectives = remember(layout, scenario) { if (scenario.objectives.isEmpty()) emptyList() else Maps.objectivesOf(layout).ifEmpty { scenario.pointObjectives } }
    Canvas(Modifier.fillMaxWidth().aspectRatio(board.width.toFloat() / board.height)) {
        val c = size.width / board.width
        for (y in 0 until board.height) for (x in 0 until board.width) {
            val p = tc.engine.sim.Pos(x, y)
            val g = board.groundAt(p)
            var col = when (board.at(p)) {
                Terrain.OPEN -> Color(0xFF3A342B)
                Terrain.COVER -> Color(0xFF6E8A5C)
                Terrain.BLOCKER -> Color(0xFFB08A55)
                Terrain.WALL -> Color(0xFFC9CDD3)
                Terrain.DIFFICULT -> Color(0xFF8A6D3B)
                Terrain.DANGEROUS -> Color(0xFFB04848)
                Terrain.TRENCH -> Color(0xFF5A4630)
            }
            if (g > 0 && board.at(p) == Terrain.OPEN) col = Color(0xFF3A342B).let { b -> Color(minOf(1f, b.red + 0.05f * g + 0.1f), minOf(1f, b.green + 0.05f * g + 0.1f), minOf(1f, b.blue + 0.04f * g)) }
            drawRect(col, Offset(x * c, y * c), Size(c + 0.5f, c + 0.5f))
            if (board.isSmoke(p)) drawSmoke(x * c, y * c, c)
        }
        val zone = Color(0x3366CC66)
        drawRect(zone, Offset(0f, 0f), Size(3 * c, size.height))
        drawRect(zone, Offset((board.width - 3) * c, 0f), Size(3 * c, size.height))
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(maxOf(1.5f, c * 0.3f))
        for (o in objectives) {
            if (board.objectiveFeatures.any { it.objectiveMarker == o }) {
                val area = board.objectiveArea(o)
                for (p in area) drawRect(Color(0x33E8C65A), Offset(p.x * c, p.y * c), Size(c + 0.5f, c + 0.5f))
                drawCircle(Color(0xFFE8C65A), c * 0.9f, Offset((o.x + 0.5f) * c, (o.y + 0.5f) * c), style = stroke)
            } else drawRect(Color(0xFFE8C65A), Offset((o.x - 1) * c, (o.y - 1) * c), Size(3 * c, 3 * c), style = stroke)
        }
        report?.let { r ->
            val d = r.diagnostics
            for (p in d.coverCells) drawRect(Color(0x5566FF99), Offset(p.x * c, p.y * c), Size(c, c))
            for (p in d.narrow) drawRect(Color(0x66FF5555), Offset(p.x * c, p.y * c), Size(c, c))
            for (p in d.unreachable) drawRect(Color(0xAAFF0000), Offset(p.x * c, p.y * c), Size(c, c))
            val routeColors = mapOf("north" to Color(0xFF55AAFF), "centre" to Color(0xFFFFCC44), "south" to Color(0xFFFF77CC))
            for ((name, cells) in d.routes) cells.zipWithNext { a, b -> drawLine(routeColors[name] ?: Color.White, Offset((a.x + 0.5f) * c, (a.y + 0.5f) * c), Offset((b.x + 0.5f) * c, (b.y + 0.5f) * c), maxOf(2f, c * 0.35f)) }
            for ((a, b) in d.longLanes) drawLine(Color(0xFFFF8844), Offset((a.x + 0.5f) * c, (a.y + 0.5f) * c), Offset((b.x + 0.5f) * c, (b.y + 0.5f) * c), maxOf(1.5f, c * 0.25f), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(c, c)))
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(checked = analysis, onCheckedChange = { analysis = it }); Spacer(Modifier.width(8.dp))
        Text("Show analysis", fontSize = 13.sp)
    }
    report?.let { r ->
        Text(if (r.hardPass) "Quality %.0f / 100".format(r.score) else "Fails: " + r.hardFailures.joinToString { it.id }, color = if (r.hardPass) P.moss else P.crimson, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        for (cat in r.categories) Text("${cat.name} ${(cat.score * 100).toInt()}% — ${cat.notes.joinToString("; ")}", color = P.ash, fontSize = 10.sp)
        Text("Green: cover for a 32mm model · red: ground a 60mm base cannot cross · lines: the north, middle and south routes · dashed orange: the longest firing lanes", color = P.muted, fontSize = 10.sp)
    }
}
