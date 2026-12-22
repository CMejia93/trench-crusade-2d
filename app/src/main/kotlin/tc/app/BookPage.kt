package tc.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tc.engine.data.BookRef
import tc.engine.i18n.Tr

/**
 * APP-66: a page of a Library book over the current screen; Back returns to where the tap was. The last page read in the Library is not touched.
 * When the book is not on this phone, it asks for the PDF first and then opens the page.
 */
@Composable
internal fun BookPageDialog(ref: BookRef, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var book by remember(ref) { mutableStateOf(LibraryStore.books(ctx).firstOrNull { it.id == ref.book }) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val b = book
    if (b?.file != null) {
        Dialog(onDismissRequest = onClose, properties = EdgeToEdgeDialog) {
            Box(Modifier.fillMaxSize().background(P.bg)) { PdfReaderScreen(b, startPage = ref.page, onBack = onClose) }
        }
        return
    }
    val title = shownName(b?.title ?: ref.book)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true; note = Tr.t("ui.library.importing")
            val r = withContext(Dispatchers.IO) { LibraryStore.import(ctx, uris) }
            busy = false
            note = if (r.bad.isNotEmpty()) Tr.t("ui.library.unreadable", "list" to r.bad.joinToString()) else Tr.t("ui.source.notIt", "book" to title, "titles" to r.titles.joinToString())
            book = LibraryStore.books(ctx).firstOrNull { it.id == ref.book }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(Tr.t("ui.source.missing.title", "book" to title)) },
        text = { Text(note.ifEmpty { Tr.t("ui.source.missing.text", "n" to ref.page) }) },
        confirmButton = { TextButton({ pick.launch(arrayOf("application/pdf")) }, enabled = !busy) { Text(Tr.t("ui.library.import")) } },
        dismissButton = { TextButton(onClose) { Text(Tr.t("ui.close")) } },
        containerColor = P.slate,
    )
}
