package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.data.BookRef

/**
 * APP-66 "View in book": where a rule is printed ("Court p.11"). A tap opens the player's own copy of the book at that page, over the screen, so that a
 * game or a roster in progress stays as it is. Where the platform has no Library (the web page) it is plain text.
 */
@Composable
internal fun SourceLink(ref: BookRef, modifier: Modifier = Modifier, size: TextUnit = 13.sp) {
    val page = LocalPlatform.current.bookPage
    if (page == null) { Text(ref.toString(), color = P.ash, fontSize = size, modifier = modifier); return }
    var open by remember(ref) { mutableStateOf(false) }
    Text(
        "📖 $ref", color = P.gold, fontSize = size, textDecoration = TextDecoration.Underline,
        modifier = modifier.clickable(role = Role.Button) { open = true }.testTag("source.link").padding(vertical = 6.dp),
    )
    if (open) page(ref) { open = false }
}
