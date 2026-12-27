package tc.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** APP-108: the relay over OkHttp, at the address the app was built with (`relayUrl` in gradle.properties). */
internal object OkRelay : Relay {
    /** The WebSocket pings notice a phone that has lost its network; the game's own notice a silent player. */
    private val http by lazy { OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build() }

    override fun newRoom(done: (String?) -> Unit) = http.newCall(Request.Builder().url(RELAY_URL + "/room").post(ByteArray(0).toRequestBody()).build()).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = done(null)
        override fun onResponse(call: Call, response: Response) = done(response.use { r ->
            runCatching { Json.parseToJsonElement(r.body!!.string()).jsonObject["code"]!!.jsonPrimitive.content }.getOrNull().takeIf { r.isSuccessful }
        })
    })

    override fun openRooms(done: (List<OpenRoom>?) -> Unit) = http.newCall(Request.Builder().url(RELAY_URL + "/open").build()).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = done(null)
        override fun onResponse(call: Call, response: Response) = done(response.use { r -> runCatching { r.body!!.string() }.getOrNull().takeIf { r.isSuccessful } }.let(OpenRoom::read))
    })

    override fun open(path: String, events: SocketEvents): Socket = OkSocket(http.newWebSocket(Request.Builder().url(RELAY_URL + path).build(), object : WebSocketListener() {
        private val ended = AtomicBoolean()
        private fun end() { if (ended.compareAndSet(false, true)) events.closed() }
        override fun onOpen(webSocket: WebSocket, response: Response) = events.opened(OkSocket(webSocket))
        override fun onMessage(webSocket: WebSocket, text: String) = events.text(text)
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) = events.bytes(bytes.toByteArray())
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); end() }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = end()
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = end()
    }))

    private class OkSocket(private val ws: WebSocket) : Socket {
        override fun send(frame: ByteArray) { ws.send(frame.toByteString()) }
        override fun say(words: String) { ws.send(words) }
        override fun close() { ws.close(1000, null) }
    }

    override fun qr(text: String): List<BooleanArray>? = runCatching {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
        List(m.height) { y -> BooleanArray(m.width) { x -> m[x, y] } }
    }.getOrNull()

    @Composable
    override fun rememberScanner(onText: (String) -> Unit): (() -> Unit)? {
        val scan = rememberLauncherForActivityResult(ScanContract()) { r -> r.contents?.let(onText) }
        return { scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setPrompt("")) }
    }
}
