package tc.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A published version (BUILD-3c): its tag (`v0.2.150`), the page to open and the number the app compares with its own version code. */
data class Release(val tag: String, val url: String, val code: Int) {
    /** "0.2.150": the tag without its `v`, as the banner shows it. */
    val name: String get() = tag.removePrefix("v")
}

/**
 * BUILD-3c: the in-app update check. Every time the app is opened or comes back to the screen, it asks GitHub for the latest
 * release of the repo; when that release is newer than the installed build, the menu shows a banner that opens its download. Nothing is
 * installed by the app, and any failure (offline, no release yet, rate limit, a changed reply) leaves no banner and no message.
 *
 * It used to ask at most once a day and only when the activity was created, so a release published a few hours after the last check (the
 * nightly release, or one run by hand) stayed hidden for up to a day, and longer while Android kept the app alive in the background
 * (fixed 2026-12-18, `docs/fixed-bugs.md`). Christian (2026-12-18): check on every open and every return. Only a check answered in the last
 * [INTERVAL_MS] (a few seconds: a screen rotation restarts the activity) is not repeated; GitHub allows 60 unauthenticated asks an hour per
 * address, far more than a person opens the app.
 *
 * A release is tagged `v0.<minor>.<commit count>` and the commit count is the build's version code (BUILD-3a), so the last number of the tag is
 * compared with the installed version code. A tag that does not end in a number is ignored.
 *
 * BUILD-41: an app that Google Play installed is updated there, so its banner opens Play instead of GitHub ([pages]).
 */
object UpdateCheck {
    const val API = "https://api.github.com/repos/CMejia93/trench-crusade-2d/releases/latest"
    const val INTERVAL_MS = 10L * 1000
    const val PLAY = "com.android.vending"

    /** The release to offer, or null; read by the menu. */
    var available by mutableStateOf<Release?>(null)
        private set

    /** The version code of the tag `v0.2.150`: its last number, or null when the tag does not end in one. */
    fun codeOf(tag: String): Int? = Regex("(\\d+)$").find(tag.trim())?.groupValues?.get(1)?.toIntOrNull()

    /** The release described by GitHub's "latest release" reply (a draft or a pre-release is never offered); null when it is not one. */
    fun parse(json: String): Release? = runCatching {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val tag = o.getString("tag_name")
        val url = o.getString("html_url")
        if (!url.startsWith("https://")) return null
        Release(tag, url, codeOf(tag) ?: return null)
    }.getOrNull()

    /** The release when it is newer than the installed [versionCode]. */
    fun newer(release: Release?, versionCode: Int): Release? = release?.takeIf { it.code > versionCode }

    /** Where the banner's Download goes, first choice first: the Play app and then its web page when [installer] is Google Play, otherwise the release's GitHub page. */
    fun pages(release: Release, installer: String?): List<String> =
        if (installer == PLAY) listOf("market://details?id=tc.sim", "https://play.google.com/store/apps/details?id=tc.sim") else listOf(release.url)

    /** The app that installed this one (a browser, Google Play), or null when Android does not know. */
    fun installer(ctx: Context): String? = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 30) ctx.packageManager.getInstallSourceInfo(ctx.packageName).installingPackageName
        else @Suppress("DEPRECATION") ctx.packageManager.getInstallerPackageName(ctx.packageName)
    }.getOrNull()

    /** True when more than a few seconds ([INTERVAL_MS]) have passed since the last answer (a clock set back counts as due). */
    fun due(lastMs: Long, nowMs: Long): Boolean = lastMs <= 0 || nowMs < lastMs || nowMs - lastMs >= INTERVAL_MS

    /** True while a check is on its way, so coming back to the app twice quickly never starts two. */
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)

    private fun installedCode(ctx: Context): Int = runCatching {
        val p = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        (if (android.os.Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode.toLong()).toInt()
    }.getOrDefault(Int.MAX_VALUE)

    /**
     * Called each time the app is opened or comes back to the screen (`MainActivity.onStart`): shows what the last answer found (so the banner
     * is there without waiting), and asks GitHub on a background thread. The time of the last answer is kept only after a good answer,
     * so a failed try is repeated the next time the app comes to the screen, never more than once at a time.
     */
    fun start(ctx: Context, fetch: () -> String? = ::download, now: () -> Long = System::currentTimeMillis) {
        val app = ctx.applicationContext
        val sp = prefs(app)
        val code = installedCode(app)
        available = newer(sp.getString("reply", null)?.let { parse(it) }, code)
        if (!due(sp.getLong("last", 0), now()) || !running.compareAndSet(false, true)) return
        Thread {
            try {
                val body = runCatching { fetch() }.getOrNull() ?: return@Thread
                val rel = parse(body)
                sp.edit().putLong("last", now()).putString("reply", if (rel != null) body else null).apply()
                available = newer(rel, code)
            } finally { running.set(false) }
        }.apply { isDaemon = true; name = "update-check" }.start()
    }

    /** GitHub's reply as text; null on any status but 200. A short timeout, so a bad connection never holds anything up. */
    private fun download(): String? {
        val c = URL(API).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally { c.disconnect() }
    }
}
