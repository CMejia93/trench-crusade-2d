package tc.app

/**
 * APP-274: who takes a Back where there is no system to ask (the web page; Android has its own dispatcher). The last enabled handler added takes it, as
 * Android does.
 */
internal class BackStack {
    class Handler(var enabled: Boolean, val onBack: () -> Unit)
    private val handlers = ArrayList<Handler>()

    /** Adds [h]; the function returned takes it away again. */
    fun add(h: Handler): () -> Unit { handlers += h; return { handlers.remove(h) } }

    /** Runs the last enabled handler; false when there is none. */
    fun back(): Boolean { val h = handlers.lastOrNull { it.enabled } ?: return false; h.onBack(); return true }
}
