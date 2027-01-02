package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** APP-274: the web page's Back: the last enabled handler added takes it. */
class BackStackTest {
    private val ran = ArrayList<String>()
    private val stack = BackStack()
    private fun add(name: String, enabled: Boolean = true) = BackStack.Handler(enabled) { ran += name }.let { it to stack.add(it) }

    @Test fun theLastEnabledOneAddedTakesIt() {
        add("screen")
        val (_, removeSheet) = add("sheet")
        val (off, _) = add("off", enabled = false)
        assertTrue(stack.back())
        removeSheet()
        assertTrue(stack.back())
        off.enabled = true
        assertTrue(stack.back())
        assertEquals(listOf("sheet", "screen", "off"), ran)
    }

    /** APP-277: a dialog's handler, added over a screen's, takes Back first; once it is gone the screen's has it again. */
    @Test fun aDialogTakesItOverItsScreen() {
        add("screen")
        val (_, close) = add("dialog")
        assertTrue(stack.back())
        close()
        assertTrue(stack.back())
        assertEquals(listOf("dialog", "screen"), ran)
    }

    @Test fun falseWhenThereIsNone() {
        assertFalse(stack.back())
        val (_, remove) = add("a", enabled = false)
        assertFalse(stack.back())
        remove()
        assertFalse(stack.back())
        assertEquals(emptyList<String>(), ran)
    }
}
