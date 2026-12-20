@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package tc.app

import androidx.compose.material3.Text
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document

/** APP-118: the web page's entry point. */
fun main() = ComposeViewport(document.body!!) { Text("Trench Crusade 2D") }
