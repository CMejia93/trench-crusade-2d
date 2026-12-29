package tc.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tc.engine.i18n.Names
import tc.engine.i18n.Tr

private val GROUPS = listOf("All", "Core", "Factions", "Mercenaries", LibraryStore.EXTRA)

/** APP-55: the game's books as a gallery of covers. A book that is not on this phone opens the file picker; a long press on one that is shows what else it can do. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(onBack: () -> Unit, onOpen: (Book) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var books by remember { mutableStateOf(LibraryStore.books(ctx)) }
    var group by remember { mutableStateOf("All") }
    var find by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Book?>(null) }
    var saving by remember { mutableStateOf<Book?>(null) }
    var fetching by remember { mutableStateOf<Book?>(null) }

    val snack = remember { SnackbarHostState() }
    fun report(r: LibraryStore.ImportResult) {
        books = LibraryStore.books(ctx); busy = false; note = ""
        val line = Tr.t("ui.library.result", "books" to r.books.toString(), "extra" to r.extra.toString(), "bad" to r.bad.size.toString())
        scope.launch { snack.showSnackbar(if (r.bad.isEmpty()) line else line + " " + Tr.t("ui.library.unreadable", "list" to r.bad.joinToString()), duration = SnackbarDuration.Long) }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true; note = Tr.t("ui.library.importing")
            report(withContext(Dispatchers.IO) { LibraryStore.import(ctx, uris) })
        }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch {
            busy = true; note = Tr.t("ui.library.importing")
            report(withContext(Dispatchers.IO) { LibraryStore.importTree(ctx, tree) })
        }
    }
    // APP-55b: a download that ended, here or while the player was elsewhere
    LaunchedEffect(LibraryDownload.ended) {
        val (b, r) = LibraryDownload.ended ?: return@LaunchedEffect
        LibraryDownload.ended = null
        books = LibraryStore.books(ctx)
        val line = when (r) {
            is LibraryDownload.Result.Done -> Tr.t(if (r.otherPrinting) "ui.library.downloadedOther" else "ui.library.downloaded", "title" to b.title)
            is LibraryDownload.Result.Refused -> Tr.t("ui.library.refused", "title" to b.title, "code" to r.code.toString())
            LibraryDownload.Result.NotPdf -> Tr.t("ui.library.downloadNotPdf", "title" to b.title)
            LibraryDownload.Result.Failed -> Tr.t("ui.library.downloadFailed", "title" to b.title)
        }
        scope.launch { snack.showSnackbar(line, duration = SnackbarDuration.Long) }
    }
    LaunchedEffect(Unit) {
        busy = true; note = Tr.t("ui.library.importing")
        val r = withContext(Dispatchers.IO) { LibraryStore.seedBundled(ctx) + LibraryStore.drainInbox(ctx) }
        busy = false; note = ""
        if (r.total + r.bad.size > 0) report(r)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val b = saving; saving = null
        if (uri != null && b?.file != null) scope.launch {
            val done = withContext(Dispatchers.IO) { runCatching { LibraryStore.copyTo(b, ctx.contentResolver.openOutputStream(uri)!!) }.isSuccess }
            note = if (done) Tr.t("ui.library.savedCopy", "title" to b.title) else Tr.t("ui.library.saveFailed", "title" to b.title)
        }
    }
    fun import() { if (!busy) pick.launch(arrayOf("application/pdf")) }

    ScreenFrame(Tr.t("ui.menu.library"), onBack, actions = {
        TacticalButton(Tr.t("ui.library.importFolder"), { if (!busy) pickFolder.launch(null) }, enabled = !busy)
        Spacer(Modifier.width(6.dp))
        TacticalButton(Tr.t("ui.library.import"), { import() }, enabled = !busy)
    }) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // APP-125: the group as a drop-down beside the find field, one line that fits (no sideways-scrolling chip row)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ChoiceBox(
                Tr.t("ui.library.group"), Tr.t("ui.library.group.$group"), GROUPS.map { g -> Choice(g, Tr.t("ui.library.group.$g"), selected = g == group) }, { group = it },
                Modifier.weight(1f).widthIn(max = 260.dp).testTag("library.group"),
            )
            OutlinedTextField(find, { find = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text(Tr.t("ui.library.find"), maxLines = 1) })
        }
        if (note.isNotEmpty()) Text(note, color = P.ash, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
        val shown = books.filter { (group == "All" || it.group == group) && Names.matches(find.trim(), it.title, shownName(it.title)) }
        if (shown.isEmpty()) Text(if (group == LibraryStore.EXTRA && find.isBlank()) Tr.t("ui.library.extraEmpty") else Tr.t("ui.library.noMatch"), color = P.ash)
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.weight(1f).testTag("library.books"), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(shown, key = { it.id }) { b ->
                Box {
                    BookCard(b, Modifier.combinedClickable(
                        onClick = { if (b.file != null) onOpen(b) else if (b.url == null) import() else if (b.id !in LibraryDownload.running) fetching = b },
                        onLongClick = { if (b.file != null) menu = b.id }))
                    DropdownMenu(menu == b.id, { menu = null }) {
                        DropdownMenuItem({ Text(Tr.t("ui.library.saveCopy")) }, { menu = null; saving = b; save.launch(LibraryStore.fileName(b)) })
                        DropdownMenuItem({ Text(Tr.t("ui.library.share")) }, { menu = null; if (!sendBook(ctx, b, Intent.ACTION_SEND)) note = Tr.t("ui.library.noTake") })
                        DropdownMenuItem({ Text(Tr.t("ui.library.openOther")) }, { menu = null; if (!sendBook(ctx, b, Intent.ACTION_VIEW)) note = Tr.t("ui.library.noOpen") })
                        DropdownMenuItem({ Text(Tr.t("ui.library.remove"), color = P.crimson) }, { menu = null; removing = b })
                    }
                }
            }
        }
        // APP-55b: whose the books are
        Text(Tr.t("ui.library.disclaimer"), Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("library.disclaimer"), color = P.ash, fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center)
    }
    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }
    }
    fetching?.let { b ->
        AlertDialog(
            onDismissRequest = { fetching = null },
            title = { Text(Tr.t("ui.library.download.title", "title" to shownName(b.title))) },
            text = { Text(Tr.t("ui.library.download.text", "site" to (Uri.parse(b.url).host ?: ""))) },
            confirmButton = { TextButton({ LibraryDownload.start(ctx, b); fetching = null }) { Text(Tr.t("ui.library.download.do")) } },
            dismissButton = {
                Row {
                    TextButton({ fetching = null }) { Text(Tr.t("ui.cancel")) }
                    TextButton({ fetching = null; import() }) { Text(Tr.t("ui.library.import")) }
                }
            },
        )
    }
    removing?.let { b ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(Tr.t("ui.library.remove.title", "title" to b.title)) },
            text = { Text(Tr.t("ui.library.remove.text")) },
            confirmButton = { TextButton({ LibraryStore.delete(ctx, b); books = LibraryStore.books(ctx); removing = null; note = "" }) { Text(Tr.t("ui.library.remove.do")) } },
            dismissButton = { TextButton({ removing = null }) { Text(Tr.t("ui.keep")) } },
        )
    }
}

@Composable
private fun BookCard(b: Book, modifier: Modifier) {
    val ctx = LocalContext.current
    val cover by produceState<Bitmap?>(null, b.id, b.file?.lastModified()) { value = if (b.file == null) null else withContext(Dispatchers.IO) { LibraryStore.coverOf(ctx, b) } }
    Column(Modifier.panel().then(modifier).padding(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).background(Color(b.color).copy(alpha = if (b.file == null) 0.35f else 0.8f)), contentAlignment = Alignment.Center) {
            val c = cover
            if (c != null) Image(c.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(if (b.file != null) shownName(b.title) else Tr.t(if (b.url == null) "ui.library.missing" else "ui.library.missingDownload"), color = P.bone, textAlign = TextAlign.Center, fontFamily = FontFamily.Serif, modifier = Modifier.padding(8.dp))
            LibraryDownload.running[b.id]?.let { p ->
                val bar = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(6.dp).testTag("library.progress")
                if (p < 0f) LinearProgressIndicator(bar) else LinearProgressIndicator({ p }, bar)
            }
        }
        Text(shownName(b.title), Modifier.padding(top = 6.dp).height(36.dp), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Pill(if (b.version.isEmpty()) Tr.t("ui.library.yourFile") else if (b.otherPrinting) Tr.t("ui.library.otherPrinting") else "v${b.version}", if (b.file == null) P.muted else P.gold)
    }
}

/** Hands a book to another app (`ACTION_SEND` shares it, `ACTION_VIEW` opens it); false when no app takes it. */
internal fun sendBook(ctx: Context, b: Book, action: String): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".library", b.file!!, LibraryStore.fileName(b))
    val i = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (action == Intent.ACTION_SEND) { i.type = "application/pdf"; i.putExtra(Intent.EXTRA_STREAM, uri); i.clipData = android.content.ClipData.newRawUri(null, uri) }
    else i.setDataAndType(uri, "application/pdf")
    ctx.startActivity(Intent.createChooser(i, b.title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}.isSuccess
