package tc.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr

/** BUILD-3c: the update check reads GitHub's "latest release" reply, compares its tag with the installed version code, and shows the menu banner. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UpdateCheckTest {
    @get:Rule val rule = createComposeRule()

    private fun reply(tag: String, extra: String = "") =
        """{"tag_name":"$tag","html_url":"https://github.com/CMejia93/trench-crusade-2d/releases/tag/$tag"$extra,"assets":[]}"""

    @Test fun theTagsLastNumberIsTheVersionCode() {
        assertEquals(150, UpdateCheck.codeOf("v0.2.150"))
        assertEquals(7, UpdateCheck.codeOf("0.3.7"))
        assertNull(UpdateCheck.codeOf("beta"))
    }

    @Test fun aReleaseReplyIsRead() {
        val r = UpdateCheck.parse(reply("v0.2.150"))!!
        assertEquals(150, r.code); assertEquals("0.2.150", r.name)
        assertTrue(r.url.startsWith("https://github.com/"))
    }

    @Test fun draftsPreReleasesAndOddRepliesAreIgnored() {
        assertNull(UpdateCheck.parse(reply("v0.2.150", ""","draft":true""")))
        assertNull(UpdateCheck.parse(reply("v0.2.150", ""","prerelease":true""")))
        assertNull(UpdateCheck.parse(reply("nightly")))                       // no number to compare
        assertNull(UpdateCheck.parse("""{"message":"Not Found"}"""))           // no release yet
        assertNull(UpdateCheck.parse("not json"))
        assertNull(UpdateCheck.parse("""{"tag_name":"v0.2.9","html_url":"http://example.com"}"""))   // only https links are opened
    }

    @Test fun onlyANewerReleaseIsOffered() {
        val r = UpdateCheck.parse(reply("v0.2.150"))
        assertEquals(r, UpdateCheck.newer(r, 149))
        assertNull(UpdateCheck.newer(r, 150))
        assertNull(UpdateCheck.newer(r, 151))
        assertNull(UpdateCheck.newer(null, 1))
    }

    /** BUILD-41: the installer is read from Android itself, so the test sets it there. */
    @Test fun anAppFromGooglePlayIsUpdatedThere() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val r = UpdateCheck.parse(reply("v0.2.150"))!!
        val gitHub = listOf(r.url)
        val pm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        assertEquals(gitHub, UpdateCheck.pages(r, UpdateCheck.installer(ctx)))   // unknown
        pm.setInstallSourceInfo(ctx.packageName, "com.android.chrome", "com.android.chrome")
        assertEquals("com.android.chrome", UpdateCheck.installer(ctx))
        assertEquals(gitHub, UpdateCheck.pages(r, UpdateCheck.installer(ctx)))
        pm.setInstallSourceInfo(ctx.packageName, UpdateCheck.PLAY, UpdateCheck.PLAY)
        assertEquals(listOf("market://details?id=tc.sim", "https://play.google.com/store/apps/details?id=tc.sim"), UpdateCheck.pages(r, UpdateCheck.installer(ctx)))
    }

    @Test fun theCheckRunsOnEveryReturnExceptWithinAFewSeconds() {
        assertEquals(10_000L, UpdateCheck.INTERVAL_MS)
        assertTrue(UpdateCheck.due(0, 5_000))
        assertTrue(!UpdateCheck.due(1_000, 1_000 + 9_999))           // a rotation right after a check
        assertTrue(UpdateCheck.due(1_000, 1_000 + 10_000))
        assertTrue(UpdateCheck.due(1_000, 1_000 + 60_000))           // back to the app a minute later: asks again
        assertTrue(UpdateCheck.due(10_000, 5_000))   // the clock was set back
    }

    @Test fun anOfflineCheckLeavesNoBanner() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        var asked = false
        UpdateCheck.start(ctx, fetch = { asked = true; throw java.net.UnknownHostException("offline") })
        Thread.sleep(300)
        assertTrue(asked); assertNull(UpdateCheck.available)
        assertEquals(0L, ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE).getLong("last", 0))   // tried again at the next start
    }

    @Test fun theMenuShowsTheBannerOnlyWhenANewerReleaseIsFound() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Settings.load(ctx)
        val prefs = ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE)
        // the answer kept from the last check is shown at the next start (a tag far above any real version code is newer than this build)
        prefs.edit().clear().putLong("last", System.currentTimeMillis()).putString("reply", reply("v0.2.99999")).commit()
        UpdateCheck.start(ctx, fetch = { error("not due, must not ask") })
        rule.setContent { TcTheme { MenuScreen {} } }
        val banner = Tr.t("ui.update.banner", "v" to "0.2.99999")
        assertTrue(rule.onAllNodesWithText(banner, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText(Tr.t("ui.update.download"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        prefs.edit().clear().putLong("last", System.currentTimeMillis()).commit()
        UpdateCheck.start(ctx, fetch = { error("not due, must not ask") })
        assertNull(UpdateCheck.available)
    }

    /**
     * The 2026-12-18 report: 0.2.471 was installed and checked at night, 0.2.492 came out five hours later and no banner showed, because the
     * check asked at most once a day. Now every open or return asks again and finds the newer release.
     */
    @Test fun aReleasePublishedHoursAfterTheLastCheckIsFound() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val prefs = ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE)
        val now = 1_800_000_000_000L
        // the last answer, five hours ago, was a release no newer than this build
        prefs.edit().clear().putLong("last", now - 5 * 60 * 60 * 1000).putString("reply", reply("v0.2.1")).commit()
        var asks = 0
        UpdateCheck.start(ctx, fetch = { asks++; reply("v0.2.99999") }, now = { now })
        Thread.sleep(300)
        assertEquals(1, asks)
        assertEquals("v0.2.99999", UpdateCheck.available?.tag)
        // a rotation a moment later shows the kept answer and does not ask again
        UpdateCheck.start(ctx, fetch = { error("not due, must not ask") }, now = { now + 2_000 })
        assertEquals("v0.2.99999", UpdateCheck.available?.tag)
        // coming back to the app a minute later asks again
        UpdateCheck.start(ctx, fetch = { asks++; reply("v0.2.99999") }, now = { now + 60_000 })
        Thread.sleep(300)
        assertEquals(2, asks)
    }

    @Test fun twoQuickStartsAskOnlyOnce() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val asks = java.util.concurrent.atomic.AtomicInteger()
        val gate = java.util.concurrent.CountDownLatch(1)
        UpdateCheck.start(ctx, fetch = { asks.incrementAndGet(); gate.await(); null })
        UpdateCheck.start(ctx, fetch = { asks.incrementAndGet(); null })   // the first is still on its way
        gate.countDown()
        Thread.sleep(300)
        assertEquals(1, asks.get())
    }
}
