package tc.app

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.Prompt
import tc.engine.play.net.MatchRecord
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.sim.Scenario

/** APP-108: two players meet in a room, one starts the match, and it goes on after the host's app was closed; and the screen that sets it up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land")
class OnlineRoomTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val relay = FakeRelay()
    /** Each player's own saved values. */
    private fun phone(who: String): Device = object : Device by AndroidDevice(ctx) { override fun prefs(name: String): Prefs = SharedPrefs(ctx, "$who.$name") }
    private val hosts = phone("host"); private val guests = phone("guest")
    private val here = ArrayList<OnlinePlay>()
    private val setup = Triple(Holder.setupMine, Holder.setupScenario, Holder.setupDucats)

    @Before fun settings() { Settings.load(ctx) }
    @After fun leave() {
        here.forEach { it.leave() }; Online.leave()
        Holder.setupMine = setup.first; Holder.setupScenario = setup.second; Holder.setupDucats = setup.third
    }
    private fun <T : OnlinePlay> T.enter(): T { here += this; begin(); return this }
    private fun until(what: String, ok: () -> Boolean) {
        val t = System.nanoTime()
        while (true) { shadowOf(Looper.getMainLooper()).idle(); if (ok()) return; assertTrue(what, System.nanoTime() - t < 30_000_000_000L); Thread.sleep(5) }
    }
    private fun lists(f: Format): List<Roster> = SAMPLE_WARBANDS.filter { f.legal(Holder.data, it) }

    @Test fun aRoomFromTheFirstPlayerToAResumedMatch() = Tr.with(Lang.EN) {
        val mine = lists(Format.F700)
        val host = OnlineHost(hosts, relay, HostPlan("Ana", mine[0], Scenario.I, "Table", Format.F700, 0)).enter()
        until("a room") { host.code == relay.code }
        val guest = OnlineGuest(guests, relay, relay.code, "Beto", lists(Format.F800)[0]).enter()
        until("a list of another format is refused") { guest.refusal != null }
        assertNull(host.guest)
        guest.change(mine[1])
        until("the lobby") { guest.lobby != null && host.guest != null }
        assertEquals("Ana", guest.lobby!!.name); assertEquals("Beto", host.guest!!.join.name)

        host.start()
        until("the match") { host.driver != null && guest.driver != null }
        val h = host.driver!!; val g = guest.driver!!
        h.start()
        // the dice say who deploys first; whoever is not asked watches, the host too, whose phone runs the game
        until("one deploys") { h.prompt is Prompt.Deploy && g.prompt === Prompt.Watching || g.prompt is Prompt.Deploy && h.prompt === Prompt.Watching }
        val (first, second) = if (h.prompt is Prompt.Deploy) h to g else g to h
        first.deployRest(); until("then the other one") { second.prompt is Prompt.Deploy && first.prompt === Prompt.Watching }
        until("it is saved on both phones") { OnlineStore.read(hosts) != null && OnlineStore.read(guests) != null }

        host.suspend(); until("the guest sees that the host is away") { guest.away }
        val saved = OnlineStore.read(hosts)!!
        assertEquals("Beto", saved.opponent)
        val again = OnlineHost(hosts, relay, saved, MatchRecord.decode(saved.match, Holder.data)!!).enter()
        until("the match goes on") { again.driver != null && !again.away && !guest.away }

        guest.leave(); until("the host wins") { again.over }
        assertNull("a finished match is not kept", OnlineStore.read(hosts)); assertNull(OnlineStore.read(guests))
    }

    /** APP-226: a rematch opens on the whole table, not where the camera was left; 2D or 3D stays as chosen, and the phone does not turn between the two. */
    @Test fun aRematchOpensWithItsOwnCamera() = Tr.with(Lang.EN) {
        val mine = lists(Format.F700)
        val host = OnlineHost(hosts, relay, HostPlan("Ana", mine[0], Scenario.I, "Table", Format.F700, 0)).enter()
        until("a room") { host.code == relay.code }
        val guest = OnlineGuest(guests, relay, relay.code, "Beto", mine[1]).enter()
        until("the lobby") { host.guest != null }
        host.start()
        until("the match") { host.driver != null && guest.driver != null }
        val first = host.driver!!
        val keep = ScreenKeep().apply { hd = false }
        val holds = ArrayList<String>()
        val platform = object : AppPlatform { override fun holdForMatch(landscape: Boolean, immersive: Boolean, keepAwake: Boolean): () -> Unit { holds += "held"; return { holds += "let go" } } }
        rule.mainClock.autoAdvance = false   // the 2D map's ring round the active model pulses without end
        rule.setContent { CompositionLocalProvider(LocalPlatform provides platform) { TcTheme { OnlineGameScreen(host, host.driver!!, keep) {} } } }
        fun shown(what: String, ok: () -> Boolean) = until(what) { rule.mainClock.advanceTimeBy(200); rule.waitForIdle(); ok() }
        shown("the map") { keep.focus?.centre != null }
        val camera = keep.focus!!; val start = camera.centre!!()
        // two fingers move apart and to the left: closer, and to one side
        rule.onNodeWithTag("game.root").performTouchInput {
            down(0, center - Offset(20f, 0f)); down(1, center + Offset(20f, 0f))
            for (i in 1..10) { updatePointerTo(0, center - Offset(20f + 16 * i, 0f)); updatePointerTo(1, center + Offset(20f + 4 * i, 0f)); move() }
            up(0); up(1)
        }
        shown("the camera is off the centre") { (camera.centre!!() - start).getDistance() > 1f }

        guest.driver!!.concede()
        shown("the end for both") { host.over && guest.over }
        host.rematch(); guest.rematch()
        shown("the rematch") { host.driver !== first && keep.focus !== camera && keep.focus?.centre != null }
        assertEquals("centred on the table", start, keep.focus!!.centre!!())
        assertTrue("still in 2D", !keep.hd)
        assertEquals("held once, for both matches", listOf("held"), holds)
    }

    private fun screen() {
        assumeTrue("the app was built without a relay", AndroidDevice(ctx).relay != null)
        Holder.setupMine = lists(Format.F700)[0].name; Holder.setupDucats = Format.F700.key; Holder.setupScenario = Scenario.I
        Tr.with(Lang.ES) {
            rule.setContent { TcTheme { OnlineScreen({}, {}) } }
            rule.waitForIdle()
            rule.assertAllInside()
            rule.onNodeWithTag("online.name").performTextReplacement("")
            rule.onNodeWithTag("online.go").assertIsDisplayed().assertIsNotEnabled()
            rule.onNodeWithTag("online.name").performTextReplacement("Ana")
            rule.onNodeWithTag("online.go").assertIsEnabled()
            rule.onNodeWithTag("online.join").performClick()
            rule.onNodeWithText(Tr.t("ui.online.needCode")).assertIsDisplayed()
            rule.onNodeWithTag("online.go").assertIsNotEnabled()
            rule.onNodeWithTag("online.code").performTextReplacement("abc234")
            rule.onNodeWithTag("online.go").assertIsEnabled()
            rule.onNodeWithTag("online.scan").assertIsDisplayed()
        }
    }
    @Test fun theSetupScreenSideways() = screen()
    @Test @Config(qualifiers = "w411dp-h891dp") fun theSetupScreenUpright() = screen()

    /** The QR code a room is shared by. */
    @Test fun theCodeAsAPicture() { val q = OkRelay.qr("ABC234"); assertNotNull(q); assertEquals(q!!.size, q[0].size); assertTrue(q[0][0] && !q[1][1]) }
}
