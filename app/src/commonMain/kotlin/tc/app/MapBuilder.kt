package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import tc.engine.i18n.Tr
import tc.engine.play.LevelLabels
import tc.engine.play.ViewState
import tc.engine.sim.Board
import tc.engine.sim.MapEdit
import tc.engine.sim.MapIo
import tc.engine.sim.MapLayout
import tc.engine.sim.Maps
import tc.engine.sim.Piece
import tc.engine.sim.PieceCatalog
import tc.engine.sim.PieceGroup
import tc.engine.sim.Setting
import tc.engine.sim.PieceRef
import tc.engine.sim.Placement
import tc.engine.sim.Pos
import kotlin.math.abs

// APP-199 (docs/plans/2026-12-22-scenarios-16-app-199-200-map-builder.md): the map builder, for Android and the web: "Your maps" and the editor. What an edit does is in
// MapBuilderState and the engine's MapEdit; the maps are kept by TableStore.

/** "Your maps", or the map being edited. */
@Composable
internal fun MapBuilderScreen(onBack: (edited: String?) -> Unit) {
    val device = rememberDevice()
    var editing by remember { mutableStateOf<MapLayout?>(null) }
    var last by remember { mutableStateOf<String?>(null) }      // APP-200: Skirmish comes back with the map last edited picked
    HoldWorker(device)
    val l = editing
    if (l == null) MapHome(device, { onBack(last?.takeIf { id -> TableStore.all(device).any { it.id == id } }) }) { editing = it; last = it.id }
    else key(l.id) { MapEditor(device, l) { editing = null } }
}

// ---------------------------------------------------------------- your maps

@Composable
private fun MapHome(device: Device, onBack: () -> Unit, onEdit: (MapLayout) -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    val saved = remember(refresh) { TableStore.all(device) }
    var renaming by remember { mutableStateOf<OwnMap?>(null) }
    var deleting by remember { mutableStateOf<OwnMap?>(null) }
    var working by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun create(l: MapLayout, name: String) {
        val own = TableStore.copyOf(device, l, TableStore.freeName(device, name))
        if (TableStore.save(device, own)) onEdit(own) else device.toast(Tr.t("ui.maps.full"), long = true)
    }
    // maps not checked yet, or by another version of the app
    LaunchedEffect(saved) { for (m in saved) if (m.layout != null && m.state == null && TableStore.check(device, m) != null) refresh++ }
    ScreenFrame(Tr.t("ui.maps.title"), onBack) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NewMap(!working, Modifier.weight(1f), onEmpty = { create(MapEdit.empty("new", "new"), Tr.t("ui.maps.newName")) }, onCopy = { create(it, shownName(it.name)) }, onRandom = {
                    working = true
                    scope.launch {
                        try { create(device.randomMap(), Tr.t("ui.maps.randomName")) } finally { working = false }
                    }
                })
                TacticalButton(Tr.t("ui.maps.import"), { importing = true }, Modifier.testTag("maps.import"), enabled = !working, filled = false)
            }
            if (working) Text(Tr.t("ui.maps.making"), color = P.amber, fontSize = 13.sp)
            else if (saved.isEmpty()) Text(Tr.t("ui.maps.none"), color = P.ash, fontSize = 13.sp)
            LazyVerticalGrid(
                GridCells.Adaptive(300.dp), Modifier.weight(1f).fillMaxWidth().testTag("maps.list"), contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(saved, key = { it.id }) { m ->
                    MapCard(
                        m, onEdit = { m.layout?.let(onEdit) }, onRename = { renaming = m }, onDelete = { deleting = m },
                        onShare = { m.layout?.let { shareMap(device, it) } }, onCopyText = { m.layout?.let { device.copy(MapIo.toJson(it)); device.toast(Tr.t("ui.maps.copied")) } },
                        onCopy = {
                            m.layout?.let { l ->
                                val ok = TableStore.save(device, TableStore.copyOf(device, l, TableStore.freeName(device, Tr.t("ui.builder.copyName", "name" to m.name))), m.state)
                                if (ok) refresh++ else device.toast(Tr.t("ui.maps.full"), long = true)
                            }
                        },
                    )
                }
            }
        }
    }
    if (importing) ImportMap(device, onClose = { importing = false }) { importing = false; refresh++ }
    renaming?.let { m ->
        var name by remember(m.id) { mutableStateOf(m.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(Tr.t("ui.maps.rename")) },
            text = { OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("maps.name")
                .field(auto = true) { if (name.isNotBlank()) { m.layout?.let { TableStore.save(device, it.with(name = name.trim()), m.state) }; renaming = null; refresh++ } }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { m.layout?.let { TableStore.save(device, it.with(name = name.trim()), m.state) }; renaming = null; refresh++ }) { Text(Tr.t("ui.save")) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(Tr.t("ui.cancel")) } },
            containerColor = P.slate,
        )
    }
    deleting?.let { m ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(Tr.t("ui.maps.delete.title")) },
            text = { Text(m.name) },
            confirmButton = { TextButton(onClick = { TableStore.delete(device, m.id); deleting = null; refresh++ }) { Text(Tr.t("ui.delete"), color = P.crimson) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(Tr.t("ui.keep")) } },
            containerColor = P.slate,
        )
    }
}

/** APP-200: the map's file as a text to another app (Android), or saved as a file (web). */
private fun shareMap(device: Device, l: MapLayout) {
    val json = MapIo.toJson(l)
    device.share(Shared(Tr.t("ui.maps.share.title"), json, "application/json", l.name, l.name, json))
}

/** APP-200: a shared map, pasted as text, or picked as a file where there are files. */
@Composable
private fun ImportMap(device: Device, onClose: () -> Unit, onDone: () -> Unit) {
    var paste by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    fun take(text: String) {
        when (val r = TableStore.import(device, text)) {
            is MapImport.Refused -> note = Tr.t(r.why)
            is MapImport.Already -> { device.toast(Tr.t("ui.maps.import.same", "name" to r.name), long = true); onDone() }
            is MapImport.Done -> {
                device.toast(Tr.t("ui.maps.imported", "name" to r.map.name) + (if (r.wallsChanged) " " + Tr.t("ui.maps.import.walls") else ""), long = true)
                onDone()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(Tr.t("ui.maps.import.title")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = paste, onValueChange = { paste = it; note = null }, label = { Text(Tr.t("ui.maps.import.paste")) }, modifier = Modifier.fillMaxWidth().testTag("maps.paste"), maxLines = 5)
                device.openTextFile?.let { open -> TacticalButton(Tr.t("ui.builder.import.file"), { open { take(it) } }, Modifier.fillMaxWidth(), filled = false) }
                note?.let { Text(it, color = P.crimson, fontSize = 12.sp) }
            }
        },
        confirmButton = { TextButton(enabled = paste.isNotBlank(), onClick = { take(paste) }) { Text(Tr.t("ui.maps.import")) } },
        dismissButton = { TextButton(onClick = onClose) { Text(Tr.t("ui.cancel")) } },
        containerColor = P.slate,
    )
}

/** New map: an empty table, a random one, or a copy of a built-in one. */
@Composable
private fun NewMap(enabled: Boolean, modifier: Modifier, onEmpty: () -> Unit, onCopy: (MapLayout) -> Unit, onRandom: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TacticalButton(Tr.t("ui.maps.new"), { open = true }, Modifier.fillMaxWidth().testTag("maps.new"), enabled = enabled)
        DropdownMenu(open, { open = false }, Modifier.widthIn(min = 240.dp).heightIn(max = menuMaxHeight())) {
            @Composable fun item(text: String, run: () -> Unit) = DropdownMenuItem(text = { Text(text, color = P.bone, fontSize = 14.sp) }, onClick = { open = false; run() })
            item(Tr.t("ui.maps.new.empty"), onEmpty)
            item(Tr.t("ui.maps.new.random"), onRandom)
            Text(Tr.t("ui.maps.new.copy").uppercase(), color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 2.dp))
            for (l in Maps.all) item(shownName(l.name)) { onCopy(l) }
        }
    }
}

private fun stateColor(s: MapState?): Color = when (s) { MapState.READY -> P.moss; MapState.WARNINGS -> P.amber; MapState.BLOCKED -> P.crimson; null -> P.ash }
internal fun stateText(s: MapState?): String = Tr.t("ui.maps.state." + (s?.name?.lowercase() ?: "unchecked"))

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MapCard(m: OwnMap, onEdit: () -> Unit, onRename: () -> Unit, onShare: () -> Unit, onCopyText: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val ok = m.layout != null
    Row(
        Modifier.fillMaxWidth().panel().combinedClickable(onLongClick = { menu = true }) { if (ok) onEdit() else menu = true }.padding(8.dp).testTag("maps.card"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (m.layout != null) MapPreview(m.layout, null, false, Modifier.width(110.dp).aspectRatio(44f / 36f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(m.name, color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (ok) Pill(stateText(m.state), stateColor(m.state)) else Text(Tr.t("ui.maps.unreadable"), color = P.crimson, fontSize = 12.sp)
        }
        val more = Tr.t("ui.maps.more.desc")
        Box(Modifier.semantics { contentDescription = more }) {
            IconBtn("⋮", { menu = true }, size = 40)
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                @Composable fun item(text: String, enabled: Boolean = true, color: Color = P.bone, run: () -> Unit) =
                    DropdownMenuItem(text = { Text(text, color = if (enabled) color else P.muted) }, enabled = enabled, onClick = { menu = false; run() })
                item(Tr.t("ui.maps.act.edit"), ok, run = onEdit)
                item(Tr.t("ui.maps.act.copy"), ok, run = onCopy)
                item(Tr.t("ui.maps.act.rename"), ok, run = onRename)
                item(Tr.t("ui.maps.act.share"), ok, run = onShare)
                item(Tr.t("ui.maps.act.copyText"), ok, run = onCopyText)
                item(Tr.t("ui.delete"), color = P.crimson, run = onDelete)
            }
        }
    }
}

// ---------------------------------------------------------------- the editor

/** What stands under the map (portrait) or beside it (landscape). */
private enum class Side { PIECES, CHECK }

/** Where the table is on the screen: gives the layout point under a point of the window, null when it is off the table. */
private class PaneCtl { var at: (Offset) -> Pair<Float, Float>? = { null }; var fit: () -> Unit = {} }

@Composable
private fun MapEditor(device: Device, start: MapLayout, onClose: () -> Unit) {
    var full by remember { mutableStateOf(false) }          // the last change could not be kept
    val st = remember { MapBuilderState(start) { full = !TableStore.save(device, it) } }
    val pane = remember { PaneCtl() }
    val scope = rememberCoroutineScope()
    var side by remember { mutableStateOf(Side.PIECES) }
    var group by remember { mutableStateOf<PieceGroup?>(PieceGroup.RUINS) }     // SCENARIOS-35: null is the Ground tab
    var solid by remember { mutableStateOf(false) }         // the 3D look
    var askMirror by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    // APP-243: on the web's one thread the map and the buttons come first, then the palette's groups (1), then its pieces (2), each in a frame of its own; their place is kept
    var opened by remember { mutableIntStateOf(if (ONE_THREAD) 0 else 2) }
    if (ONE_THREAD) LaunchedEffect(Unit) { while (opened < 2) { repeat(2) { withFrameNanos { } }; opened++ } }

    suspend fun check() {
        checking = true
        try {
            val l = st.layout
            val c = Checked(l, device.checkMap(l))
            if (st.layout === l) { st.checked = c; TableStore.setState(device, l.id, c.state) }
        } finally { checking = false }
    }
    LaunchedEffect(st.layout) { if (!st.fresh) { delay(1000); check() } }
    fun leave() {
        if (solid) solid = false else onClose()   // Your maps makes a check that is still missing
    }
    // a refusal is read, then goes
    LaunchedEffect(st.refusal, st.dropped) { if (st.refusal != null || st.dropped > 0) { delay(4000); st.clearNotes() } }
    LaunchedEffect(st.selected, st.held) { if (st.selected != null || st.held != null) side = Side.PIECES }

    val keys = remember { FocusRequester() }
    LaunchedEffect(st.selected, askMirror, solid) { runCatching { keys.requestFocus() } }
    Box(
        Modifier.fillMaxSize().testTag("maps.editor").secondaryCancel { st.hold(null) }.onPreviewKeyEvent { e ->
            val ctrl = e.isCtrlPressed || e.isMetaPressed
            val run: (() -> Unit)? = when {
                solid -> null
                ctrl && e.key == Key.Z -> if (e.isShiftPressed) st::redo else st::undo
                ctrl && e.key == Key.Y -> st::redo
                ctrl -> null
                e.key == Key.R && st.stand != null -> st::turn
                (e.key == Key.Delete || e.key == Key.Backspace) && st.stand != null -> st::remove
                e.key == Key.Escape && (st.held != null || st.stand != null) -> ({ st.hold(null) })
                else -> null
            }
            if (run != null && e.type == KeyEventType.KeyDown) run()
            run != null
        }.focusRequester(keys).focusable(),
    ) {
        ScreenFrame(st.layout.name, ::leave, actions = {
            if (!solid) {
                MapAction("↶", "ui.maps.undo", st.canUndo, st::undo)
                MapAction("↷", "ui.maps.redo", st.canRedo, st::redo)
                Chip(Tr.t("ui.maps.mirror"), st.layout.mirror, { if (st.layout.mirror) st.setMirror(false) else askMirror = true }, modifier0 = Modifier.testTag("maps.mirror"))
            }
            if (TABLE_3D) MapAction(if (solid) "2D" else "3D", "ui.maps.look3d", true) { solid = !solid }
        }) {
            if (solid) SolidLook(st, Modifier.weight(1f).fillMaxWidth())
            else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val table: @Composable (Modifier) -> Unit = { m ->
                    Box(m) {
                        TablePane(st, pane, Modifier.fillMaxSize())
                        CheckPill(st, checking, Modifier.align(Alignment.TopStart).padding(8.dp)) {
                            if (side == Side.CHECK && st.fresh) { side = Side.PIECES; st.marked = null }
                            else { st.select(null); side = Side.CHECK; if (!st.fresh && !checking) scope.launch { check() } }
                        }
                        Note(st, full, Modifier.align(Alignment.BottomCenter).padding(8.dp))
                    }
                }
                val panel: @Composable (Modifier, Boolean) -> Unit = { m, tall ->
                    Box(m.background(P.iron)) {
                        when {
                            side == Side.CHECK -> CheckPanel(st, checking, onMark = { st.marked = it; pane.fit() }) { side = Side.PIECES; st.marked = null }
                            st.stand != null -> PiecePanel(st)
                            opened > 0 -> Palette(st, pane, group, { group = it }, tall, opened > 1)
                        }
                    }
                }
                val across = maxWidth; val down = maxHeight
                if (across > down) Row(Modifier.fillMaxSize()) {
                    val wide = if (across >= 1200.dp) 340.dp else if (across >= 800.dp) 250.dp else 208.dp
                    table(Modifier.weight(1f).fillMaxHeight())
                    panel(Modifier.width(wide).fillMaxHeight(), true)
                } else Column(Modifier.fillMaxSize()) {
                    table(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.fillMaxWidth().height(if (down >= 700.dp) 264.dp else 158.dp), false)
                }
            }
        }
    }
    if (askMirror) AlertDialog(
        onDismissRequest = { askMirror = false },
        title = { Text(Tr.t("ui.maps.mirror.title")) },
        text = { Text(Tr.t("ui.maps.mirror.text")) },
        confirmButton = { TextButton(onClick = { askMirror = false; st.setMirror(true) }) { Text(Tr.t("ui.maps.mirror.do")) } },
        dismissButton = { TextButton(onClick = { askMirror = false }) { Text(Tr.t("ui.cancel")) } },
        containerColor = P.slate,
    )
}

@Composable
private fun MapAction(icon: String, descKey: String, enabled: Boolean, onClick: () -> Unit) {
    val desc = Tr.t(descKey)
    Box(Modifier.semantics { contentDescription = desc }.testTag(descKey)) { IconBtn(icon, onClick, enabled) }
}

/** What the last check says; a tap opens it, or makes it where it is not made by itself. */
@Composable
private fun CheckPill(st: MapBuilderState, checking: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = st.checked?.takeIf { st.fresh }
    val text = when {
        checking -> Tr.t("ui.maps.checking")
        c == null -> Tr.t("ui.maps.check.do")
        c.state == MapState.READY -> "✔ " + stateText(c.state)
        else -> (if (c.state == MapState.BLOCKED) "✖ " else "⚠ ") + stateText(c.state) + " · " + c.lines.size
    }
    Box(modifier.background(P.bg.copy(alpha = 0.8f))) { Chip(text, false, onClick, modifier0 = Modifier.testTag("maps.check")) }
}

/** Under the map: why a place is refused, what to do with the piece in hand, or that the map could not be kept. */
@Composable
private fun Note(st: MapBuilderState, full: Boolean, modifier: Modifier) {
    val why = st.ghost?.reason ?: st.refusal
    val text = when {
        why != null -> Tr.t("ui.maps.no.${why.name.lowercase()}")
        full -> Tr.t("ui.maps.full")
        st.dropped > 0 -> Tr.n("ui.maps.dropped", st.dropped)
        st.held != null -> Tr.t("ui.maps.tapTable")
        else -> return
    }
    Text(
        text, color = if (why != null || full) Color(0xFFFF9A8A) else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.background(P.bg.copy(alpha = 0.88f)).padding(horizontal = 10.dp, vertical = 6.dp).testTag("maps.note"),
    )
}

// ---------------------------------------------------------------- the table

private val GOOD = Color(0xFF7BD66F)
private val BAD = Color(0xFFFF5A4A)

@Composable
private fun TablePane(st: MapBuilderState, pane: PaneCtl, modifier: Modifier) {
    val source = rememberFigureSource()
    LaunchedEffect(Unit) { TerrainTiles.load(source) }
    val board = st.board
    var zoom by remember { mutableFloatStateOf(1f) }
    var centre by remember { mutableStateOf(Offset(board.width / 2f, board.height / 2f)) }
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.background(P.bg).clipToBounds()) {
        val vw = with(density) { maxWidth.toPx() }; val vh = with(density) { maxHeight.toPx() }
        val base = minOf(vw / board.width, vh / board.height)
        fun clamp(c: Offset, z: Float): Offset {
            val hx = vw / (2 * base * z); val hy = vh / (2 * base * z)
            return Offset(
                if (hx * 2 >= board.width) board.width / 2f else c.x.coerceIn(hx, board.width - hx),
                if (hy * 2 >= board.height) board.height / 2f else c.y.coerceIn(hy, board.height - hy),
            )
        }
        /** The board point under [o], in cells. */
        fun under(o: Offset) = Offset(centre.x + (o.x - vw / 2) / (base * zoom), centre.y + (o.y - vh / 2) / (base * zoom))
        /** Zooms round [o], which stays over the same point, and pans. */
        fun camera(o: Offset, by: Float, pan: Offset) {
            val at = under(o); val z = (zoom * by).coerceIn(1f, 4f)
            zoom = z
            centre = clamp(Offset(at.x - (o.x + pan.x - vw / 2) / (base * z), at.y - (o.y + pan.y - vh / 2) / (base * z)), z)
        }
        fun layoutAt(o: Offset): Pair<Float, Float> = under(o).let { layoutX(st.layout, it.x) to it.y }
        /** A finger's width, in cells, round what is small. */
        fun reach() = with(density) { 14.dp.toPx() } / (base * zoom)
        SideEffect {
            pane.fit = { zoom = 1f; centre = Offset(board.width / 2f, board.height / 2f) }
            pane.at = { w ->
                place[0]?.takeIf { it.isAttached }?.windowToLocal(w)?.let { o ->
                    val b = under(o)
                    if (o.x in 0f..vw && o.y in 0f..vh && b.x in -1f..board.width + 1f && b.y in -1f..board.height + 1f) layoutAt(o) else null
                }
            }
        }
        val tags = remember(board) { LevelTags(LevelLabels.levels(board)) }   // APP-205
        TerrainLayer(board, remember(board) { board.objectiveFeatures.map { it.objectiveMarker!! } }, base, vw, vh, { zoom }, { centre })
        Canvas(
            Modifier.fillMaxSize().testTag("maps.table").onGloballyPositioned { place[0] = it }
                .mouseCamera(base, onZoom = { f, o -> camera(o, f, Offset.Zero) }, onPan = { camera(Offset(vw / 2, vh / 2), 1f, it) }, onHover = { o -> st.hover(o?.let { p -> layoutAt(p) }) })
                .pointerInput(base, vw, vh) {
                    detectTapGestures { o -> val (x, y) = layoutAt(o); if (st.held != null) st.placeAt(x, y) else st.pickAt(x, y, reach()) }
                }
                .pointerInput(base, vw, vh) { detectTransformGestures { at, pan, by, _ -> camera(at - pan, by, pan) } }
                // last, so first to see a finger: a drag that starts on the selected piece takes it along
                .pointerInput(base, vw, vh) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val (x, y) = layoutAt(down.position)
                        if (!st.onSelected(x, y, reach())) return@awaitEachGesture
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == down.id }
                            if (c == null || e.changes.count { it.pressed } > 1) {      // a second finger: the piece goes back
                                if (st.moving) st.cancelMove()
                                return@awaitEachGesture
                            }
                            if (!c.pressed) { if (st.moving) { c.consume(); st.drop() }; return@awaitEachGesture }
                            if (!st.moving && (c.position - down.position).getDistance() > viewConfiguration.touchSlop) st.startMove(x, y)
                            if (st.moving) { c.consume(); layoutAt(c.position).let { st.moveTo(it.first, it.second) } }
                        }
                    }
                },
        ) {
            val cp = base * zoom
            val o = Offset(vw / 2 - centre.x * cp, vh / 2 - centre.y * cp)
            tags.draw(this, o, cp, emptyList())
            drawEditor(st, board, o, cp)
        }
    }
}

/** The layout's x under the board's [x]: the rims and the parapets, which are no part of the layout, count as the edge beside them. */
internal fun layoutX(l: MapLayout, x: Float): Float {
    val rim = Maps.rimOf(l); val par = Maps.parapetOf(l); val far = l.w - l.zoneRight
    val a = x - rim
    return when {
        a < l.zone -> maxOf(a, if (rim > 0) 0f else a)
        a < l.zone + par -> l.zone.toFloat()
        a < far + par -> a - par
        a < far + 2 * par -> far.toFloat()
        else -> (a - 2 * par).let { if (rim > 0) minOf(it, l.w - 0.01f) else it }
    }
}

/** What the editor lays over the terrain: the zones, the grid while a piece is on its way, the marked cells, the selection and the ghost. [o]: the board's corner, [c]: a cell. */
private fun DrawScope.drawEditor(st: MapBuilderState, board: Board, o: Offset, c: Float) {
    val l = st.layout
    fun box(p: Pos) = Maps.toBoard(l, p).let { Offset(o.x + it.x * c, o.y + it.y * c) }
    fun fill(cells: Set<Pos>, color: Color) { for (p in cells) drawRect(color, box(p), Size(c, c)) }
    fun outline(cells: Set<Pos>, color: Color, w: Float) {
        for (p in cells) {
            val a = box(p)
            if (Pos(p.x - 1, p.y) !in cells) drawLine(color, a, a + Offset(0f, c), w)
            if (Pos(p.x + 1, p.y) !in cells) drawLine(color, a + Offset(c, 0f), a + Offset(c, c), w)
            if (Pos(p.x, p.y - 1) !in cells) drawLine(color, a, a + Offset(c, 0f), w)
            if (Pos(p.x, p.y + 1) !in cells) drawLine(color, a + Offset(0f, c), a + Offset(c, c), w)
        }
    }
    val line = maxOf(2.dp.toPx(), c * 0.08f)
    val tall = board.height * c
    for ((x, d) in listOf(board.fieldLeft to board.zoneDepth, board.fieldRight + 1 - board.zoneRight to board.zoneRight)) drawRect(Color(0x2266CC66), Offset(o.x + x * c, o.y), Size(d * c, tall))
    if (st.held != null || st.moving) {
        val grid = Color(0x30FFFFFF)
        for (x in 0..board.width) drawLine(grid, Offset(o.x + x * c, o.y), Offset(o.x + x * c, o.y + tall))
        for (y in 0..board.height) drawLine(grid, Offset(o.x, o.y + y * c), Offset(o.x + board.width * c, o.y + y * c))
        // the point the table is turned about
        if (l.mirror) { val m = Offset(o.x + board.width * c / 2, o.y + tall / 2); val r = c * 0.7f
            drawLine(P.gold, m - Offset(r, 0f), m + Offset(r, 0f), line); drawLine(P.gold, m - Offset(0f, r), m + Offset(0f, r), line) }
    }
    st.marked?.let { m ->
        val color = if (m.blocks) BAD else Color(0xFFFFB347)
        for (p in m.cells) { val a = Offset(o.x + p.x * c, o.y + p.y * c); drawRect(color.copy(alpha = 0.45f), a, Size(c, c)); drawRect(color, a, Size(c, c), style = androidx.compose.ui.graphics.drawscope.Stroke(line * 0.6f)) }
    }
    st.stand?.let { s ->
        val twin = st.stands.firstOrNull { it.id == s.id && it.twin != s.twin }
        if (st.moving) { fill(s.cells, Color(0x88000000)); twin?.let { fill(it.cells, Color(0x88000000)) } }
        else {
            twin?.let { outline(it.cells, P.gold.copy(alpha = 0.55f), line * 0.7f) }
            fill(s.cells, P.gold.copy(alpha = 0.14f)); outline(s.cells, Color(0xFFFFD766), line)
        }
    }
    st.ghost?.let { g ->
        val color = if (g.fits) GOOD else BAD
        fill(g.twin, color.copy(alpha = 0.22f)); outline(g.twin, color.copy(alpha = 0.7f), line * 0.7f)
        fill(g.cells, color.copy(alpha = 0.42f)); outline(g.cells, color, line)
        fill(g.bad, Color(0x99B00000))
    }
}

/** The map in 3D, to look at only: the camera turns, zooms and pans as in a match. */
@Composable
private fun SolidLook(st: MapBuilderState, modifier: Modifier) {
    val cam = remember { CameraCtl() }
    val view = remember(st.board) { ViewState.EMPTY.copy(objectives = st.board.objectiveFeatures.map { it.objectiveMarker!! }) }
    Box(modifier) {
        HdBoardPane(st.board, view, emptyMap(), emptySet(), null, cam, Modifier.fillMaxSize(), { _, _, _ -> })
        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MapButton("⟲") { cam.send("left") }
            MapButton("⟳") { cam.send("right") }
        }
    }
}

// ---------------------------------------------------------------- the palette

@Composable
private fun Palette(st: MapBuilderState, pane: PaneCtl, group: PieceGroup?, onGroup: (PieceGroup?) -> Unit, tall: Boolean, pieces: Boolean) {
    Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().scrollAcross().testTag("maps.groups"), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(Tr.t("ui.maps.ground"), group == null, { st.hold(null); onGroup(null) }, modifier0 = Modifier.testTag("maps.group.ground"))
            for (g in PieceCatalog.palette.keys) Chip(Tr.t("ui.maps.group.${g.name.lowercase()}"), g == group, { onGroup(g) })
        }
        if (group == null) FitText(Tr.t("ui.maps.ground.note"), maxSp = 11.sp, minSp = 9.sp, color = P.ash)
        val entries = PieceCatalog.palette[group].orEmpty()
        val tile: @Composable (tc.engine.sim.PieceEntry) -> Unit = { e -> val p = remember(e.id) { e.piece()!! }; PieceTile(st, pane, p, tall) }
        val fill: LazyGridScope.() -> Unit = {
            if (group == null) items(Setting.entries, key = { it.name }) { GroundTile(st, it, tall) }
            else items(entries, key = { it.id }) { tile(it) }
        }
        // each group's list starts at its beginning
        if (pieces) key(group) {
            if (tall) LazyVerticalGrid(
                GridCells.Adaptive(92.dp), Modifier.weight(1f).fillMaxWidth().testTag("maps.pieces"),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = fill,
            )
            else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                LazyHorizontalGrid(
                    GridCells.Fixed(if (maxHeight >= 200.dp) 2 else 1), Modifier.fillMaxSize().testTag("maps.pieces"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = fill,
                )
            }
        }
    }
}

/** SCENARIOS-35: a ground to choose, drawn with a small ruin on it. */
@Composable
private fun GroundTile(st: MapBuilderState, s: Setting, tall: Boolean) {
    val on = st.layout.setting == s
    Column(
        (if (tall) Modifier.fillMaxWidth().height(104.dp) else Modifier.width(96.dp).fillMaxHeight()).panel(on)
            .hand().clickable { st.setGround(s) }.semantics { selected = on }
            .padding(4.dp).testTag("maps.ground.${s.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GroundPicture(s, Modifier.weight(1f).fillMaxWidth())
        FitText(Tr.t("ui.maps.ground.${s.name.lowercase()}"), maxSp = 11.sp, minSp = 9.sp, maxLines = 2, color = P.bone, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = TIGHT)
    }
}

private val groundPictures = HashMap<Pair<Setting, Boolean>, ImageBitmap>()

@Composable
private fun GroundPicture(s: Setting, modifier: Modifier) {
    val density = LocalDensity.current
    val tiles = TerrainTiles.now
    val key = s to (tiles != null)
    val ready = groundReady
    val picture by produceState(groundPictures[key], key, ready) {
        if (ready) value = groundPictures[key] ?: paintGround(TerrainKey(groundBoard(s), false, false, tiles, loose = false), with(density) { 72.dp.toPx() } / 8, density).also { groundPictures[key] = it }
    }
    Box(modifier, contentAlignment = Alignment.Center) { picture?.let { Image(it, null, Modifier.fillMaxSize(), filterQuality = FilterQuality.Medium) } }
}

/** The board a ground's picture is drawn from. */
private fun groundBoard(s: Setting): Board {
    val ruin = PieceCatalog.entry("corner-ruin-stubs")!!.piece()!!
    val w = maxOf(8, ruin.w); val h = maxOf(6, ruin.h)
    return Maps.board(MapLayout("ground", "ground", w, h, listOf(Placement(ruin, (w - ruin.w) / 2, (h - ruin.h) / 2, single = true)), zone = 0, setting = s))
}

@Composable
private fun PieceTile(st: MapBuilderState, pane: PaneCtl, p: Piece, tall: Boolean) {
    val lift = with(LocalDensity.current) { 48.dp.toPx() }
    Column(
        (if (tall) Modifier.fillMaxWidth().height(104.dp) else Modifier.width(96.dp).fillMaxHeight()).panel(st.held?.ref == p.ref)
            .hand().clickable { st.hold(if (st.held?.ref == p.ref) null else p) }
            .carried(
                along = tall, key = p.ref, onStart = { st.hold(p) },
                // under a finger the piece could not be seen: it goes a little above it
                onMove = { at, touch -> st.hover(pane.at(if (touch) at - Offset(0f, lift) else at)) },
                onEnd = { at, touch -> pane.at(if (touch) at - Offset(0f, lift) else at)?.let { st.placeAt(it.first, it.second) }; if (st.held != null) st.putAway() },
                onCancel = { st.hold(null) },
            )
            .padding(4.dp).testTag("maps.piece.${p.ref?.id}"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PiecePicture(p, Modifier.weight(1f).fillMaxWidth())
        FitText(pieceName(p), maxSp = 11.sp, minSp = 9.sp, maxLines = 2, color = P.bone, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = TIGHT)
        FitText("${p.w}\" x ${p.h}\"", maxSp = 10.sp, minSp = 8.sp, color = P.ash, style = TIGHT)
    }
}

/**
 * A drag out of a list that scrolls [along] the screen's height (or its width): one across the list, or one after a long press, carries the piece; one along the list
 * scrolls it. A mouse carries at once: it scrolls with its wheel. Places are the window's; the flag says it is a finger.
 */
private fun Modifier.carried(along: Boolean, key: Any?, onStart: () -> Unit, onMove: (Offset, Boolean) -> Unit, onEnd: (Offset, Boolean) -> Unit, onCancel: () -> Unit): Modifier = composed {
    val start by rememberUpdatedState(onStart); val move by rememberUpdatedState(onMove); val end by rememberUpdatedState(onEnd); val cancel by rememberUpdatedState(onCancel)
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Modifier.onGloballyPositioned { here[0] = it }.pointerInput(key, along) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val touch = down.type != PointerType.Mouse
            fun window(p: Offset) = here[0]?.takeIf { it.isAttached }?.localToWindow(p) ?: p
            // true: carry; false: a scroll, a tap or another finger; null: a long press
            val carry = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || c.isConsumed) return@withTimeoutOrNull false
                    val d = c.position - down.position
                    if (d.getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull !touch || (if (along) abs(d.x) > abs(d.y) else abs(d.y) > abs(d.x))
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (carry == false) return@awaitEachGesture
            start()
            var at = down.position
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || e.changes.count { it.pressed } > 1) { cancel(); return@awaitEachGesture }
                at = c.position
                c.consume()
                if (!c.pressed) { end(window(at), touch); return@awaitEachGesture }
                move(window(at), touch)
            }
        }
    }
}

/** The board a piece's picture is drawn from: the piece alone; duckboards over the trench they need. */
internal fun pieceBoard(p: Piece): Board {
    val boards = p.cells.all { (q, c) -> q.up == 1 && c.h <= 0 }
    val under = if (boards) tc.engine.sim.Piece("trench", p.w, p.h, p.cells.keys.associate { Pos(it.x, it.y) to tc.engine.sim.Cell(tc.engine.sim.Terrain.TRENCH, -3) }) else null
    return Maps.board(MapLayout("piece", "piece", p.w, p.h, listOfNotNull(under, p).map { Placement(it, 0, 0, single = true) }, zone = 0))
}

private val pictures = HashMap<Pair<PieceRef?, Boolean>, ImageBitmap>()
/** APP-243: one piece is painted at a time. */
private val painting = Mutex()

@Composable
private fun PiecePicture(p: Piece, modifier: Modifier) {
    val density = LocalDensity.current
    val key = p.ref to (TerrainTiles.now != null)
    val ready = groundReady
    val picture by produceState(pictures[key], key, ready) {
        if (ready) value = pictures[key] ?: painting.withLock { pictures[key] ?: paintPiece(pieceBoard(p), with(density) { 72.dp.toPx() } / maxOf(p.w, p.h, 4), density).also { pictures[key] = it } }
    }
    Box(modifier, contentAlignment = Alignment.Center) { picture?.let { Image(it, null, Modifier.fillMaxSize(), filterQuality = FilterQuality.Medium) } }
}

// ---------------------------------------------------------------- the selected piece

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PiecePanel(st: MapBuilderState) {
    val s = st.stand ?: return
    var sizes by remember(s.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp).testTag("maps.selected"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelHead(pieceName(s.piece), sizeText(s.piece)) { st.select(null) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PanelButton("⟳ " + Tr.t("ui.maps.turn"), "maps.turn", onClick = st::turn)
            if (st.sizes.size > 1) Box {
                PanelButton(Tr.t("ui.maps.size") + " ▾", "maps.size") { sizes = true }
                DropdownMenu(sizes, { sizes = false }, Modifier.heightIn(max = menuMaxHeight())) {
                    for (p in st.sizes) DropdownMenuItem(text = { Text(sizeText(p), color = if (p.ref?.size == st.size) P.gold else P.bone, fontSize = 14.sp) }, onClick = { sizes = false; st.resize(p.ref!!.size) })
                }
            }
            PanelButton(Tr.t("ui.maps.act.copy"), "maps.copy", onClick = st::copy)
            if (st.canMark || st.isMarked) PanelButton((if (st.isMarked) "✔ " else "") + Tr.t("ui.maps.objective"), "maps.objective", on = st.isMarked) { st.mark(!st.isMarked) }
            PanelButton(Tr.t("ui.delete"), "maps.delete", P.crimson, onClick = st::remove)
        }
    }
}

@Composable
private fun PanelHead(title: String, note: String, onClose: () -> Unit) {
    val close = Tr.t("ui.close")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotEmpty()) Text(note, color = P.ash, fontSize = 12.sp, maxLines = 2)
        }
        Box(Modifier.semantics { contentDescription = close }.testTag("maps.close")) { IconBtn("✕", onClose) }
    }
}

@Composable
private fun PanelButton(text: String, tag: String, color: Color = P.brass, on: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).panel(on).clickable(onClick = onClick).padding(horizontal = 12.dp).testTag(tag), contentAlignment = Alignment.Center,
    ) { Text(text, color = if (color == P.crimson) Color(0xFFE57368) else if (on) color else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

// ---------------------------------------------------------------- the check

@Composable
private fun CheckPanel(st: MapBuilderState, checking: Boolean, onMark: (CheckLine?) -> Unit, onClose: () -> Unit) {
    val c = st.checked?.takeIf { st.fresh }
    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PanelHead(if (c != null) stateText(c.state) else Tr.t(if (checking) "ui.maps.checking" else "ui.maps.changed"), if (c != null && c.lines.any { it.cells.isNotEmpty() }) Tr.t("ui.maps.check.tap") else "", onClose)
        if (c != null) Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("maps.checks"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (line in c.lines) {
                val on = st.marked === line
                Row(
                    Modifier.fillMaxWidth().panel(on).clickable(enabled = line.cells.isNotEmpty()) { onMark(if (on) null else line) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (line.blocks) "✖" else "⚠", color = if (line.blocks) Color(0xFFE57368) else P.amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(Tr.t("ui.maps.check.${line.key}"), color = P.bone, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
            if (c.fits.isNotEmpty()) Text("✔ " + Tr.t("ui.maps.fits", "list" to c.fits.joinToString { shownName(it.name) }), color = P.bone, fontSize = 13.sp)
            for (m in c.misfits) Text(
                "✕ " + if (m.have in 1 until m.need) Tr.t("ui.maps.needs", "scenario" to shownName(m.scenario.name), "need" to m.need, "have" to m.have)
                else Tr.t("ui.maps.misfit", "scenario" to shownName(m.scenario.name), "why" to m.why),
                color = P.ash, fontSize = 13.sp,
            )
        }
    }
}
