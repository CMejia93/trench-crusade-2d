package tc.app

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue

/** APP-122: shared by the fit tests of the menu screens (APP-123 to APP-125 reuse it): no node scrolls, and every displayed node lies inside the root. */
internal fun ComposeContentTestRule.assertNoScroll() = onAllNodes(hasScrollAction()).assertCountEquals(0)

/** APP-125: no node scrolls but the content panes named by their test tags (a book's text, the results, a group's rows: decision 1). */
internal fun ComposeContentTestRule.assertNoScrollExcept(vararg tags: String) =
    onAllNodes(tags.fold(hasScrollAction()) { m, t -> m and !hasTestTag(t) }).assertCountEquals(0)

internal fun ComposeContentTestRule.assertAllInside(slackPx: Float = 1f) {
    val root = onRoot().fetchSemanticsNode().boundsInRoot
    val bounds = Rect(root.left - slackPx, root.top - slackPx, root.right + slackPx, root.bottom + slackPx)
    val nodes: List<SemanticsNode> = onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes()
    for (n in nodes) {
        val b = n.boundsInRoot
        if (b.width <= 0f || b.height <= 0f) continue
        assertTrue("node ${n.id} $b outside root $root", b.left >= bounds.left && b.top >= bounds.top && b.right <= bounds.right && b.bottom <= bounds.bottom)
    }
}

/** The whole table on the screen, as a pinch out or 0 on a keyboard shows it. */
internal fun ScreenKeep.whole() = camera!!.send("fit")
