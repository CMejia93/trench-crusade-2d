package tc.app

import android.content.Context

/**
 * APP-121: the last crash, kept on the phone so it can be read without a cable. An uncaught error on any thread is written to
 * `files/last-crash.txt` (time, app version, thread, stack trace) before the old handler closes the app as Android expects; a game stopped
 * by an engine error ([tc.engine.play.Prompt.Failed]) is written there too. Options > About shows it with Copy and Clear.
 */
object CrashLog {
    const val FILE = "last-crash.txt"

    private class Handler(val ctx: Context, val old: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching { save(ctx, t.name, stackOf(e)) }
            old?.uncaughtException(t, e)
        }
    }

    /** Puts the handler in front of the one already set (once per process: a new Activity keeps the first). */
    fun install(ctx: Context) {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        if (old is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(ctx.applicationContext, old))
    }

    fun stackOf(e: Throwable): String = java.io.StringWriter().also { e.printStackTrace(java.io.PrintWriter(it)) }.toString()

    /** The text kept for one crash: when, which version, which thread, then the stack trace. */
    fun report(time: java.util.Date, version: String, thread: String, stack: String): String =
        "Time: " + java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", java.util.Locale.US).format(time) + "\n" +
            "Version: $version\nThread: $thread\n\n" + stack.trimEnd() + "\n"

    fun save(ctx: Context, thread: String, stack: String) {
        java.io.File(ctx.filesDir, FILE).writeText(report(java.util.Date(), appVersion(ctx), thread, stack))
    }

    fun read(ctx: Context): String? = runCatching { java.io.File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(ctx: Context) { runCatching { java.io.File(ctx.filesDir, FILE).delete() } }

    fun copy(ctx: Context, text: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
            .setPrimaryClip(android.content.ClipData.newPlainText("Trench Crusade crash", text))
    }
}
