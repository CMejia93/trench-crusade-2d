package tc.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.SeatTicket
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.sim.Scenario

/** APP-108: Play online: host a match or join one, then the room until the match starts ([AppRoot] opens it). A match cut short is offered first. */
@Composable
internal fun OnlineScreen(onBack: () -> Unit, device: Device = rememberDevice(), onOpenBuilder: () -> Unit) {
    val relay = device.relay
    val room = Online.now
    // kept here, so that who comes back from a room finds the list again
    val hosting = rememberSaveable { mutableStateOf(true) }
    var saved by remember(room) { mutableStateOf(if (room == null) OnlineStore.read(device) else null) }
    // a match being loaded stays to be resumed; a room with no match yet is left for good
    val back = { if (room == null) onBack() else if (room.loading) Online.suspend() else Online.leave() }
    ScreenFrame(Tr.t("ui.online.title"), onBack = back, centerTitle = true) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp).testTag("online.page"), horizontalAlignment = Alignment.CenterHorizontally) {
            val old = saved
            when {
                relay == null -> {}
                room != null -> Room(room, device, relay, back)
                old != null -> Unfinished(old, device, relay) { saved = null }
                else -> RoomSetup(device, relay, hosting, onOpenBuilder)
            }
        }
    }
}

/** The match that was cut short: go on, or give it up. */
@Composable
private fun Unfinished(saved: SavedOnline, device: Device, relay: Relay, onForgotten: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val forget = { OnlineStore.clear(device); onForgotten() }
    val resume = {
        busy = true
        scope.launch {
            val p = withContext(Dispatchers.Default) {
                if (saved.hosting) MatchRecord.decode(saved.match, Holder.data)?.let { OnlineHost(device, relay, saved, it) }
                else runCatching { Json.decodeFromString(SeatTicket.serializer(), saved.match) }.getOrNull()?.let { OnlineGuest(device, relay, saved, it) }
            }
            if (p == null) { busy = false; failed = true } else Online.enter(p)
        }
        Unit
    }
    Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().panel().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(Tr.t("ui.online.unfinished", "name" to saved.opponent), color = P.bone, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(Tr.t(if (failed) "ui.online.unreadable" else "ui.online.unfinished.text"), color = if (failed) P.amber else P.ash, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TacticalButton(Tr.t("ui.online.giveUp"), forget, Modifier.weight(1f).testTag("online.forget"), color = P.crimson, filled = false)
            TacticalButton(Tr.t("ui.online.resume"), resume, Modifier.weight(1f).testTag("online.resume"), enabled = !busy && !failed)
        }
    }
}

/** Two columns where the screen is wide, else one under the other. */
@Composable
private fun Halves(first: @Composable ColumnScope.() -> Unit, second: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.widthIn(max = 960.dp).fillMaxWidth()) {
    val gap = Arrangement.spacedBy(6.dp)
    if (maxWidth >= 600.dp) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f), gap, content = first); Column(Modifier.weight(1f), gap, content = second) }
    else Column(verticalArrangement = gap) { first(); second() }
}

/** Your name and warband, and what to play (to host) or the room: one of the open ones, or its code (to join). The choices are the Skirmish screen's, and kept with them. */
@Composable
private fun RoomSetup(device: Device, relay: Relay, host: MutableState<Boolean>, onOpenBuilder: () -> Unit) {
    val st = remember { SetupState(Holder.data, RosterStore.pool(device), TableStore.all(device)) }
    CheckOwnMaps(st, device)
    val open = remember { SetupOpen() }
    var name by rememberSaveable { mutableStateOf(OnlineStore.name(device)) }
    var hosting by host
    var anyone by rememberSaveable { mutableStateOf(OnlineStore.anyone(device)) }
    var code by rememberSaveable { mutableStateOf("") }
    /** The code is that of a room picked in the list, and goes when the room does. */
    var picked by rememberSaveable { mutableStateOf(false) }
    var lost by remember { mutableStateOf(false) }
    val type = { c: String -> if (c != code) { code = c; picked = false }; lost = false }
    val scan = relay.rememberScanner { type(RoomCode.of(it)) }
    val mine = st.mine
    // the side of an opponent who is not here yet does not count
    val miss = when {
        name.isBlank() -> Tr.t("ui.online.needName")
        mine == null || !st.legal(mine) -> st.missing?.first ?: Tr.t("ui.setup.pickMine")
        hosting && st.unchecked.any { it.id == st.mapId } -> Tr.t("ui.maps.checking")
        !hosting && code.length < RoomCode.LENGTH -> Tr.t("ui.online.needCode")
        else -> null
    }
    val go = {
        st.save(); OnlineStore.saveName(device, name.trim())
        val side = when (st.edge) { Edge.LEFT -> 0; Edge.RIGHT -> 1; Edge.RANDOM -> kotlin.random.Random.nextInt(2) }
        Online.enter(if (hosting) OnlineHost(device, relay, HostPlan(name.trim(), mine!!, st.play, mapName(st.shownMap), st.format, side, anyone)) else OnlineGuest(device, relay, code, name.trim(), mine!!))
    }
    Halves({
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TacticalButton(Tr.t("ui.online.host"), { hosting = true }, Modifier.weight(1f).testTag("online.host"), filled = hosting)
            TacticalButton(Tr.t("ui.online.join"), { hosting = false }, Modifier.weight(1f).testTag("online.join"), filled = !hosting)
        }
        OutlinedTextField(name, { name = it.take(NAME_LENGTH) }, Modifier.fillMaxWidth().testTag("online.name").field { if (miss == null) go() }, singleLine = true, label = { Text(Tr.t("ui.online.name")) })
        PickWarband(st, open)
        TacticalButton("✎ " + Tr.t("ui.menu.builder"), { st.save(); OnlineStore.saveName(device, name.trim()); onOpenBuilder() }, Modifier.fillMaxWidth(), filled = false)
    }, {
        if (hosting) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { ScenarioBox(st, Modifier.weight(1f)); ScenarioInfo(st) }
            TableBox(st, Modifier.fillMaxWidth())
            EdgeBox(st, Modifier.fillMaxWidth(), two = false)
            WhoCanJoin(anyone) { anyone = it; OnlineStore.saveAnyone(device, it) }
        } else {
            OpenRooms(relay, code.takeIf { picked }, lost, { r -> code = r.code; picked = true; lost = false; st.ducats = r.format.key }) { code = ""; picked = false; lost = true }
            CodeField(code, type) { if (miss == null) go() }
            if (scan != null) TacticalButton(Tr.t("ui.online.scan"), scan, Modifier.fillMaxWidth().testTag("online.scan"), filled = false)
        }
        if (miss != null) Text(miss, color = P.amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        TacticalButton(Tr.t(if (hosting) "ui.online.open" else "ui.online.enter"), go, Modifier.fillMaxWidth().testTag("online.go"), enabled = miss == null)
    })
}

/** Format, faction and warband of this player. */
@Composable
private fun ColumnScope.PickWarband(st: SetupState, open: SetupOpen) {
    FormatBox(st, Modifier.fillMaxWidth().testTag("online.format"))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FactionBox(st, open, 0, Tr.t("ui.setup.faction"), Modifier.weight(1f))
        WarbandBox(st, open, 0, Tr.t("ui.setup.warband"), Modifier.weight(1f).testTag("online.warband"))
    }
    WarbandSummary(st, 0)
}

/** APP-247: a room only for who has its code, or in the list for anyone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhoCanJoin(anyone: Boolean, set: (Boolean) -> Unit) {
    Label(Tr.t("ui.online.who"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TacticalButton(Tr.t("ui.online.who.code"), { set(false) }, Modifier.testTag("online.private"), filled = !anyone)
        TacticalButton(Tr.t("ui.online.who.anyone"), { set(true) }, Modifier.testTag("online.public"), filled = anyone)
    }
    if (anyone) Text(Tr.t("ui.online.who.note"), color = P.ash, fontSize = 13.sp)
}

/**
 * APP-247: the rooms anyone may join, asked for again every [LIST_MS] while they are on the screen. [picked]: the code of the one chosen; [onGone] when it has left the
 * list, which [lost] then says.
 */
@Composable
private fun OpenRooms(relay: Relay, picked: String?, lost: Boolean, onPick: (OpenRoom) -> Unit, onGone: () -> Unit) {
    var rooms by remember { mutableStateOf<List<OpenRoom>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(0) }
    val choice by rememberUpdatedState(picked)
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(asked) {
        while (true) {
            // no frame is drawn while the app or the page is out of sight, and nothing is asked then
            withFrameNanos {}
            relay.openRooms { r -> postToUi {
                failed = r == null
                if (r != null) { rooms = r; if (choice != null && r.none { it.code == choice }) gone() }
            } }
            delay(LIST_MS)
        }
    }
    val again = Tr.t("ui.online.rooms.refresh")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(Tr.t("ui.online.rooms"), Modifier.weight(1f))
        TacticalButton(again, { asked++ }, Modifier.testTag("online.refresh"), filled = false)
    }
    if (lost) Text(Tr.t("ui.online.rooms.gone"), color = P.amber, fontSize = 13.sp)
    val all = rooms
    if (failed) Text(Tr.t("ui.online.rooms.failed"), color = P.amber, fontSize = 13.sp)
    else if (all == null) Waiting(Tr.t("ui.online.connecting"))
    else {
        // a room of another version cannot be played in, and nothing is said of it
        val mine = all.filter { it.playable(Holder.data.rulesVersion) }
        if (mine.isEmpty()) Text(Tr.t("ui.online.rooms.none"), color = P.ash, fontSize = 13.sp)
        // a pane of its own, so that a long list does not push the button to join out of reach
        else Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()).testTag("online.rooms"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in mine) key(r.code) { RoomRow(r, r.code == picked) { onPick(r) } }
        }
    }
}

@Composable
private fun RoomRow(r: OpenRoom, picked: Boolean, onPick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(if (picked) P.brass.copy(alpha = 0.18f) else P.iron, shape).border(1.dp, if (picked) P.brass else P.muted, shape)
            .selectable(picked, role = Role.RadioButton, onClick = onPick).padding(horizontal = 10.dp, vertical = 6.dp).testTag("online.room." + r.code),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(r.name, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Played(r.scenario, r.table, r.format.label)
    }
}

private const val LIST_MS = 10_000L

@Composable
private fun CodeField(code: String, set: (String) -> Unit, onEnter: () -> Unit) = OutlinedTextField(
    code, { set(RoomCode.of(it)) }, Modifier.fillMaxWidth().testTag("online.code").field(onEnter = onEnter), singleLine = true, label = { Text(Tr.t("ui.online.code")) },
    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, letterSpacing = 0.2.em, fontWeight = FontWeight.Bold, fontFamily = monoFont),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
)

/** The room, until the match starts. */
@Composable
private fun Room(room: OnlinePlay, device: Device, relay: Relay, onLeave: () -> Unit) {
    val why = room.problem
    when {
        why != null -> Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(why, color = P.amber, fontSize = 15.sp)
            TacticalButton(Tr.t("ui.close"), onLeave, Modifier.fillMaxWidth().testTag("online.close"))
        }
        room.loading -> Waiting(when {
            room is OnlineHost -> Tr.t("ui.online.loading")
            !room.up -> Tr.t("ui.online.connecting")
            else -> Tr.t("ui.online.hostBack", "name" to room.opponent)
        })
        room is OnlineHost -> HostRoom(room, device, relay)
        room is OnlineGuest -> GuestRoom(room, device)
    }
}

@Composable
private fun Waiting(text: String) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("online.waiting"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    Text(text, color = P.bone, fontSize = 14.sp)
}

@Composable
private fun HostRoom(room: OnlineHost, device: Device, relay: Relay) {
    val code = room.code
    val guest = room.guest
    Halves({
        if (code == null) Waiting(Tr.t("ui.online.connecting"))
        else {
            Label(Tr.t("ui.online.code"))
            Text(code, color = P.gold, fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFamily = monoFont, letterSpacing = 0.15.em, modifier = Modifier.testTag("online.room"))
            val title = Tr.t("ui.online.share"); val text = Tr.t("ui.online.share.text", "code" to code)
            TacticalButton(title, { device.shareText(title, text) }, Modifier.fillMaxWidth(), filled = false)
            if (guest == null) relay.let { r -> remember(code) { r.qr(code) } }?.let { QrCode(it, Tr.t("ui.online.qr")) }
        }
    }, {
        Played(room.plan!!.scenario, room.plan.table, room.plan.format.label)
        if (guest == null) { if (code != null) Waiting(Tr.t(if (!room.up) "ui.online.connecting" else if (room.peer) "ui.online.guestPicks" else "ui.online.waitGuest")) }
        else Text(Tr.t("ui.online.joined", "name" to guest.join.name), color = P.moss, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (room.peer) TacticalButton(Tr.t("ui.online.remove"), { room.remove() }, Modifier.fillMaxWidth().testTag("online.remove"), color = P.crimson, filled = false, enabled = room.up)
        if (code != null) WhoCanJoin(room.open) { room.admit(it); OnlineStore.saveAnyone(device, it) }
        TacticalButton(Tr.t("ui.setup.start"), { room.start() }, Modifier.fillMaxWidth().testTag("online.start"), enabled = guest != null)
        if (guest != null) WarbandOf(guest.join.roster, room.plan.format)
    })
}

@Composable
private fun GuestRoom(room: OnlineGuest, device: Device) {
    val lobby = room.lobby
    val refusal = room.refusal
    if (refusal != null) {
        val st = remember { SetupState(Holder.data, RosterStore.pool(device)) }
        val open = remember { SetupOpen() }
        val mine = st.mine
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(refusal, color = P.amber, fontSize = 14.sp, modifier = Modifier.testTag("online.refusal"))
            PickWarband(st, open)
            TacticalButton(Tr.t("ui.online.enter"), { st.save(); room.change(mine!!) }, Modifier.fillMaxWidth().testTag("online.again"), enabled = mine != null && st.legal(mine))
        }
    } else if (lobby == null) Waiting(if (!room.up) Tr.t("ui.online.connecting") else Tr.t(if (room.peer) "ui.online.asking" else "ui.online.noHost"))
    else Halves({
        Played(Scenario.byId(lobby.scenario), lobby.table, lobby.format)
        Waiting(Tr.t("ui.online.waitStart", "name" to lobby.name))
    }, {
        Label(lobby.name)
        WarbandOf(lobby.roster, null)
    })
}

/** What is played: the scenario, the table and the format. */
@Composable
private fun Played(scenario: Scenario, table: String, format: String) = Text(listOf(shownName(scenario.name), table, format).joinToString(" · "), color = P.ash, fontSize = 13.sp)

@Composable
private fun WarbandOf(r: Roster, format: Format?) = WarbandCard(Holder.data, r, format)

@Composable
private fun QrCode(rows: List<BooleanArray>, what: String) = Canvas(Modifier.size(176.dp).clip(RoundedCornerShape(4.dp)).background(Color.White).padding(10.dp).semantics { contentDescription = what }) {
    val c = size.minDimension / rows.size
    rows.forEachIndexed { y, row -> row.forEachIndexed { x, dark -> if (dark) drawRect(Color.Black, Offset(x * c, y * c), Size(c + 0.5f, c + 0.5f)) } }
}

private const val NAME_LENGTH = 24

// ---------------------------------------------------------------- the match

/**
 * APP-108: the match screen with what only a match over the network has: how the other player's line stands, and the rematch. [d]: the match now.
 * APP-226: a rematch gets a screen of its own, with the camera at its start and nothing left open; only what [keep] holds goes over to it.
 */
@Composable
internal fun OnlineGameScreen(play: OnlinePlay, d: GameDriver, keep: ScreenKeep = remember { ScreenKeep() }, onExit: () -> Unit) =
    CompositionLocalProvider(LocalTwoPlayers provides true, LocalOnline provides play, LocalPlatform provides holdForMatches()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // upright: between the buttons in the top corners, over the score; sideways: under the newest roll
            val wide = maxWidth > maxHeight
            key(d) { GameScreen(d, onExit, keep = keep) }
            OnlineNote(play, Modifier.align(Alignment.TopCenter).systemBarsPadding().displayCutoutPadding().padding(top = if (wide) 84.dp else 4.dp, start = 88.dp, end = 88.dp))
        }
    }

/** One note at a time over the table, the most pressing first; none while all is well. */
@Composable
internal fun OnlineNote(play: OnlinePlay, modifier: Modifier) {
    val dice = play.dice
    val name = play.opponent
    val (text, color) = when {
        play.over && play.offered && !play.wanted -> Tr.t("ui.online.rematch.asked", "name" to name) to P.gold
        play.over && play.wanted -> Tr.t("ui.online.rematch.waiting", "name" to name) to P.bone
        play.over -> (dice?.text ?: return) to (if (dice.ok) P.moss else P.crimson)
        play.problem != null -> play.problem!! to P.crimson
        !play.up -> Tr.t("ui.online.reconnecting") to P.amber
        play.claimable -> Tr.t("ui.online.awayLong", "name" to name) to P.amber
        play.away -> Tr.t("ui.online.away", "name" to name) to P.amber
        else -> return
    }
    Column(
        modifier.widthIn(max = 460.dp).background(P.iron.copy(alpha = 0.92f), RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 5.dp).testTag("online.banner"),
        verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = color, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (!play.over && play.claimable) TacticalButton(Tr.t("ui.online.claim"), { play.claim() }, Modifier.testTag("online.claim"))
    }
}

/** At the end of the match: offers a rematch, or takes the one offered. */
@Composable
internal fun RematchButton(play: OnlinePlay, modifier: Modifier) = TacticalButton(
    Tr.t("ui.online.rematch.offer"), { play.rematch() }, modifier.testTag("online.rematch"),
    filled = play.offered && !play.wanted, enabled = !play.wanted && play.peer && !play.away,
)
