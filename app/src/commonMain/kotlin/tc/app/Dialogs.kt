package tc.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DropdownMenu as MaterialDropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog as ComposeDialog
import androidx.compose.ui.window.DialogProperties

// APP-277: the app's dialogs and menus, which a Back closes on the web too. They have Compose's names, so a call in this package means these
// (DialogsTest keeps Compose's own from being imported). A call with a parameter they lack would quietly mean Compose's: add it here first.

/** The web's Back closes the dialog that is open; Android's dialogs do that by themselves. */
@Composable
internal expect fun DialogBack(onDismiss: () -> Unit)

@Composable
internal fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
) {
    DialogBack(onDismissRequest)
    MaterialAlertDialog(onDismissRequest, confirmButton, modifier, dismissButton = dismissButton, title = title, text = text, containerColor = containerColor)
}

@Composable
internal fun Dialog(onDismissRequest: () -> Unit, properties: DialogProperties = DialogProperties(), content: @Composable () -> Unit) {
    DialogBack(onDismissRequest)
    ComposeDialog(onDismissRequest, properties, content)
}

@Composable
internal fun DropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) DialogBack(onDismissRequest)
    MaterialDropdownMenu(expanded, onDismissRequest, modifier, scrollState = scrollState, content = content)
}
