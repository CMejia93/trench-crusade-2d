@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine.platform

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.js

/*
 * How the engine waits in a browser (APP-116, decision 4 (a)): it runs in a Web Worker with nobody else on its thread, so whatever ends a wait comes from the page.
 * Every wait below hands the thread to the [Inbox], which blocks until the page has written something, acts on it (an answer reaches a Mailbox, a tap opens a
 * Latch) and comes back. Never run a session on the page's own thread.
 */

/** Where the page's messages come in. */
fun interface Inbox {
    /** Blocks until a message has come and been acted on (true), or [ms] have passed (false); [ms] below 0 waits for as long as it takes. */
    fun await(ms: Long): Boolean
    companion object {
        /** Set by the Worker before a session starts ([tc.engine.play.net.runWorkerHost]). With none, nothing can end a wait: a pause is skipped and a question ends the game. */
        var current: Inbox? = null
    }
}

/**
 * Messages the page writes into a `SharedArrayBuffer` (the page must be cross-origin isolated), one at a time: three Int32, the number of messages written, the number
 * read and the length of the last in bytes, then that message in UTF-8. The page writes the bytes and the length, adds one to the first number and notifies it; it
 * writes the next once the second number has caught up. [deliver] gets each message on this thread.
 */
class SharedInbox(private val buffer: JsAny, private val deliver: (String) -> Unit) : Inbox {
    override fun await(ms: Long): Boolean {
        if (!waitForMessage(buffer, ms.toDouble())) return false
        deliver(takeMessage(buffer))
        return true
    }
}
private fun waitForMessage(box: JsAny, ms: Double): Boolean = js("""{
    const head = new Int32Array(box, 0, 3); const read = Atomics.load(head, 1);
    Atomics.wait(head, 0, read, ms < 0 ? Infinity : ms);
    return Atomics.load(head, 0) !== read; }""")
private fun takeMessage(box: JsAny): String = js("""{
    const head = new Int32Array(box, 0, 3); const text = new TextDecoder().decode(new Uint8Array(box, 12, head[2]).slice());
    Atomics.add(head, 1, 1); Atomics.notify(head, 1); return text; }""")

/** Lets messages in until [done] or until [ms] have passed; whether it is done. */
private inline fun awaitUntil(ms: Long, done: () -> Boolean): Boolean {
    val end = nanoTime() + ms * 1_000_000
    while (!done()) {
        val left = (end - nanoTime() + 999_999) / 1_000_000
        if (left <= 0 || Inbox.current?.await(left) != true) return done()
    }
    return true
}

actual class Monitor {
    private var woken = false
    actual fun await(ms: Long) { woken = false; awaitUntil(ms) { woken } }
    actual fun wakeAll() { woken = true }
}
actual class Latch {
    private var opened = false
    actual val isOpen: Boolean get() = opened
    actual fun open() { opened = true }
    /** Also ended by a message that stops the game (an Undo, APP-117), as an interrupt does on the JVM. */
    actual fun await(ms: Long): Boolean = awaitUntil(ms) { opened || GameThread.stopping }.also { if (GameThread.stopping) throw InterruptedException() }
}
actual class Mailbox<E : Any> {
    private val queue = ArrayDeque<E>()
    actual fun offer(element: E): Boolean { queue.addLast(element); return true }
    actual fun clear() = queue.clear()
    actual fun take(): E {
        while (queue.isEmpty()) { if (GameThread.stopping) throw InterruptedException(); if (Inbox.current?.await(-1) != true) throw InterruptedException() }
        return queue.removeFirst()
    }
}

actual class InterruptedException : Exception()
actual class PerThread<T : Any> {
    private var value: T? = null
    actual fun get(): T? = value
    actual fun set(value: T?) { this.value = value }
}
actual class GameThread actual constructor(name: String, private val body: () -> Unit) {
    private var running = false
    actual val isAlive: Boolean get() = running
    actual fun start() { stopping = false; running = true; try { body() } finally { running = false } }
    actual fun interrupt() { if (running) stopping = true }
    /** The caller is on the game's own thread, which cannot end before the call returns. */
    actual fun join(ms: Long) {}
    internal companion object { /** The running game was told to stop: its next question ends it. */ var stopping = false }
}
