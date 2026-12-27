package tc.app

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import tc.engine.play.net.PROTOCOL
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.sim.Scenario

/** APP-108: two players meet in a room, one starts the match, and it goes on after the host's app was closed; and the screen that sets it up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h360dp-land")
class OnlineRoomTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val relay = FakeRelay()
    /** Each player's own saved values. */
    private fun phone(who: String): Device = object : Device by AndroidDevice(ctx) {
        override fun prefs(name: String): Prefs = SharedPrefs(ctx, "$who.$name")
        override val relay: Relay get() = this@OnlineRoomTest.relay
    }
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

    // ---------------------------------------------------------------- APP-247: open rooms

    private fun host(open: Boolean): OnlineHost =
        OnlineHost(hosts, relay, HostPlan("Ana", lists(Format.F700)[0], Scenario.I, "Table", Format.F700, 0, open)).enter().also { h -> until("a room") { h.up } }
    private fun guest(code: String, name: String, on: Device = guests) = OnlineGuest(on, relay, code, name, lists(Format.F700)[1]).enter()
    private fun rooms(): List<OpenRoom> { var r: List<OpenRoom>? = null; relay.openRooms { r = it }; return r!! }

    @Test fun anOpenRoomIsFoundJoinedAndPlayed() = Tr.with(Lang.EN) {
        val host = host(open = true)
        val room = rooms().single()
        assertEquals(listOf("Ana", Scenario.I, "Table", Format.F700), listOf(room.name, room.scenario, room.table, room.format))
        assertTrue(room.playable(Holder.data.rulesVersion))

        val guest = guest(room.code, "Beto")
        until("the lobby") { host.guest != null && guest.lobby != null }
        assertTrue("taken", rooms().isEmpty())
        host.start()
        until("the match") { host.driver != null && guest.driver != null }
        assertTrue(relay.said.last(), "close" in relay.said.last())

        // a line that breaks in the match does not cost the seat, nor does the host's
        val opened = relay.opened
        relay.cut(1); until("the guest is back") { relay.opened == opened + 1 && guest.up && !guest.away && host.peer }
        relay.cut(0); until("the host is back") { relay.opened == opened + 2 && host.up && host.peer && !guest.away }
        assertTrue("a new line does not open it again", rooms().isEmpty() && "close" in relay.said.last())
        assertNull(guest.problem)
    }

    @Test fun aGuestWhoLeavesMakesRoomForAnother() = Tr.with(Lang.EN) {
        val host = host(open = true)
        val first = guest(relay.code, "Beto")
        until("the lobby") { host.guest != null }
        first.leave()
        until("the seat is free") { !host.peer && rooms().size == 1 }
        assertNull(host.guest)
        val second = guest(relay.code, "Carla", phone("third"))
        until("the next one") { host.guest?.join?.name == "Carla" }
        host.start()
        until("the match") { host.driver != null && second.driver != null }
        assertEquals("Carla", host.opponent)
    }

    @Test fun theHostRemovesAPlayer() = Tr.with(Lang.EN) {
        for (open in listOf(true, false)) {
            val host = host(open)
            val first = guest(relay.code, "Beto")
            until("the lobby") { host.guest != null }
            assertNotNull(OnlineStore.seat(guests, relay.code))
            host.remove()
            until("they read why") { first.problem != null }
            assertEquals(Tr.t("ui.online.removed"), first.problem)
            assertNull("the seat is not asked for again", OnlineStore.seat(guests, relay.code))
            until("the host sees it") { !host.peer && host.guest == null }
            assertEquals(if (open) 1 else 0, rooms().size)
            val second = guest(relay.code, "Carla", phone("third"))
            until("another one joins") { host.guest?.join?.name == "Carla" && second.lobby != null }
            second.leave(); host.leave()
            relay.empty(); OnlineStore.saveSeat(phone("third"), relay.code, null)   // the next room has the same code here
        }
    }

    @Test fun onlyAnOpenRoomIsListedAndTheHostCanChangeIt() = Tr.with(Lang.EN) {
        val host = host(open = false)
        assertTrue(rooms().isEmpty())
        host.admit(true); assertTrue(host.open); assertEquals(1, rooms().size)
        host.admit(false); assertTrue(rooms().isEmpty())
        // changed while the line was down: the new line says how it stands
        host.admit(true); relay.down = true; relay.cut(0); until("no line") { !host.up }
        host.admit(false); relay.down = false
        until("a line") { host.up }
        assertTrue(rooms().isEmpty())
    }

    @Test fun anOpenRoomIsRenewed() = Tr.with(Lang.EN) {
        relay.speed = 100
        host(open = true)
        until("renewed twice") { relay.said.count { "open" in it } >= 3 }
    }

    private fun room(n: Int, name: String, format: Format, protocol: Int = PROTOCOL, scenario: Scenario = Scenario.II, table: String = "Trincheras") =
        OpenRoom("ABCDEFGHJK"[n / 10] + "BCDF" + "ABCDEFGHJK"[n % 10], name, scenario, table, format, protocol, Holder.data.rulesVersion)
    private fun shownOnce(what: String, ok: () -> Boolean) = until(what) { rule.waitForIdle(); ok() }
    private fun has(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** No text on the screen is cut short. */
    private fun nothingCut() {
        val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        for (n in texts.fetchSemanticsNodes()) {
            val out = ArrayList<TextLayoutResult>()
            rule.runOnUiThread { n.config[SemanticsActions.GetTextLayoutResult].action!!(out) }
            for (t in out) assertTrue("cut: ${t.layoutInput.text}", !t.multiParagraph.didExceedMaxLines && (0 until t.lineCount).all { l -> t.getLineRight(l) - t.getLineLeft(l) <= t.size.width + 1 })
        }
    }
    /** `ONLINE_PNG=<folder>` keeps pictures. */
    private fun picture(name: String) {
        val dir = System.getenv("ONLINE_PNG") ?: return
        rule.waitForIdle()
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp))
            java.io.FileOutputStream("$dir/$name-${ctx.resources.configuration.screenWidthDp}x${ctx.resources.configuration.screenHeightDp}.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun openRooms() = Tr.with(Lang.ES) {
        Holder.setupMine = lists(Format.F700)[0].name; Holder.setupDucats = Format.F700.key; Holder.setupScenario = Scenario.I
        OnlineStore.saveName(guests, "Beto")
        relay.listing = emptyList()
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { OnlineScreen({}, guests) {} } } }
        // hosting: only with the code until the player chooses otherwise, and that is remembered
        rule.onNodeWithTag("online.public").performScrollTo().performClick()
        rule.onNodeWithText(Tr.t("ui.online.who.note")).performScrollTo().assertIsDisplayed()
        assertTrue(OnlineStore.anyone(guests))
        nothingCut(); rule.assertAllInside(); picture("host")
        rule.onNodeWithTag("online.join").performScrollTo().performClick()

        shownOnce("no rooms") { rule.onAllNodes(hasText(Tr.t("ui.online.rooms.none"))).fetchSemanticsNodes().isNotEmpty() }
        nothingCut(); rule.assertAllInside()
        val refresh = { rule.onNodeWithTag("online.refresh").performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

        // a room of another version of the game is not shown, nor counted
        val old = room(4, "Eva", Format.F700, protocol = PROTOCOL - 1)
        relay.listing = listOf(old)
        val asked = relay.asked
        refresh(); shownOnce("asked again") { relay.asked > asked }
        rule.onNodeWithText(Tr.t("ui.online.rooms.none")).performScrollTo().assertIsDisplayed()
        assertTrue(!has("online.room.${old.code}"))

        val big = room(2, "Carla", Format.F800)
        relay.listing = listOf(room(1, "Ana", Format.F700), big, room(3, "Diego", Format.F900), old)
        refresh(); shownOnce("three rooms") { has("online.room.${big.code}") }
        assertEquals("another version is not shown", 3, listOf(1, 2, 3, 4).count { n -> has("online.room." + room(n, "", Format.F700).code) })
        nothingCut(); rule.assertAllInside()
        rule.onNodeWithTag("online.room.${big.code}").performScrollTo().performClick()
        rule.onNodeWithTag("online.room.${big.code}").assertIsSelected()
        rule.onNodeWithTag("online.format").assert(hasAnyDescendant(hasText(Format.F800.label)) or hasText(Format.F800.label))
        rule.onNodeWithTag("online.code").performScrollTo().assertTextContains(big.code)
        picture("join")

        relay.listing = relay.listing!! - big
        refresh(); shownOnce("the pick is let go") { rule.onAllNodes(hasText(Tr.t("ui.online.rooms.gone"))).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("online.go").performScrollTo().assertIsDisplayed().assertIsNotEnabled()

        // fifty rooms with the longest names: a tap on the first sets the format back, and the button is in reach
        relay.listing = List(50) { room(it, "W".repeat(24), Format.F700, scenario = Scenario.all.maxBy { s -> shownName(s.name).length }, table = "W".repeat(40)) }
        refresh(); shownOnce("fifty rooms") { has("online.room." + room(49, "", Format.F700).code) }
        nothingCut(); rule.assertAllInside()
        rule.onNodeWithTag("online.room." + room(0, "", Format.F700).code).performScrollTo().performClick()
        rule.onNodeWithTag("online.go").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("online.warband").assertExists()
        picture("fifty")

        // a typed code does not depend on the list
        rule.onNodeWithTag("online.code").performScrollTo().performTextReplacement("xyz789")
        relay.down = true
        refresh(); shownOnce("no list") { rule.onAllNodes(hasText(Tr.t("ui.online.rooms.failed"))).fetchSemanticsNodes().isNotEmpty() }
        nothingCut(); rule.assertAllInside()
        rule.onNodeWithTag("online.code").assertTextContains("XYZ789")
        rule.onNodeWithTag("online.go").performScrollTo().assertIsDisplayed()
        assertTrue(relay.asked >= 5)
    }
    @Test fun openRoomsSideways() = openRooms()
    @Test @Config(qualifiers = "w360dp-h640dp") fun openRoomsUpright() = openRooms()
    @Test @Config(qualifiers = "w1280dp-h800dp-land") fun openRoomsOnAWideScreen() = openRooms()

    /** The host's room in Spanish, with a player who has sent no list yet: the choice and the way to remove them. */
    @Test @Config(qualifiers = "w360dp-h640dp") fun theHostsRoom() = Tr.with(Lang.ES) {
        val host = OnlineHost(hosts, relay, HostPlan("Ana", lists(Format.F700)[0], Scenario.I, "Table", Format.F700, 0))
        Online.enter(host); until("a room") { host.up }
        rule.setContent { TcTheme { Box(Modifier.background(P.bg)) { OnlineScreen({}, hosts) {} } } }
        assertTrue(!has("online.remove"))
        rule.onNodeWithTag("online.public").performScrollTo().performClick()
        assertTrue(host.open && OnlineStore.anyone(hosts))
        val link = guest(relay.code, "Beto")
        shownOnce("the player") { host.peer && has("online.remove") }
        nothingCut(); rule.assertAllInside(); picture("room")
        rule.onNodeWithTag("online.remove").performScrollTo().performClick()
        shownOnce("gone") { link.problem != null && !has("online.remove") }
    }

    private fun screen() {
        Holder.setupMine = lists(Format.F700)[0].name; Holder.setupDucats = Format.F700.key; Holder.setupScenario = Scenario.I
        Tr.with(Lang.ES) {
            rule.setContent { TcTheme { OnlineScreen({}, guests) {} } }
            rule.waitForIdle()
            rule.assertAllInside()
            rule.onNodeWithTag("online.name").performTextReplacement("")
            rule.onNodeWithTag("online.go").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
            rule.onNodeWithTag("online.name").performTextReplacement("Ana")
            rule.onNodeWithTag("online.go").assertIsEnabled()
            rule.onNodeWithTag("online.join").performScrollTo().performClick()
            rule.onNodeWithText(Tr.t("ui.online.needCode")).performScrollTo().assertIsDisplayed()
            rule.onNodeWithTag("online.go").assertIsNotEnabled()
            rule.onNodeWithTag("online.code").performTextReplacement("abc234")
            rule.onNodeWithTag("online.go").assertIsEnabled()
            rule.onNodeWithTag("online.scan").performScrollTo().assertIsDisplayed()
        }
    }
    @Test fun theSetupScreenSideways() = screen()
    @Test @Config(qualifiers = "w411dp-h891dp") fun theSetupScreenUpright() = screen()

    /** The QR code a room is shared by. */
    @Test fun theCodeAsAPicture() { val q = OkRelay.qr("ABC234"); assertNotNull(q); assertEquals(q!!.size, q[0].size); assertTrue(q[0][0] && !q[1][1]) }
}
