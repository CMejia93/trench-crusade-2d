@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
package tc.app

/**
 * APP-244: the sounds on the web page, with Web Audio. A browser lets a page make sound only after a press, so the player is made at the first one and fetches
 * the files then; it rests while the page is hidden. A browser that cannot play them (Ogg in an old Safari) stays silent, and says so once in its console.
 */
internal class WebSounds(files: List<String>) : SoundOut {
    private val audio: JsAny? = webAudio(files.joinToString(","), "sounds/", Sounds.AT_ONCE)
    override fun play(name: String, volume: Float, rate: Float) { audio?.let { playOn(it, name, volume.toDouble(), rate.toDouble(), Sounds.first(name)) } }
    override fun quiet() { audio?.let { quietOn(it) } }
}

private fun playOn(a: JsAny, name: String, volume: Double, rate: Double, first: Boolean): Unit = js("a.play(name, volume, rate, first)")
private fun quietOn(a: JsAny): Unit = js("a.quiet()")

/** The player: `play` and `quiet`, or null where the browser has no Web Audio. */
private fun webAudio(files: String, root: String, most: Int): JsAny? = js(
    """(() => {
    const Context = window.AudioContext || window.webkitAudioContext;
    if (!Context) return null;
    const ready = new Map(); let live = []; let ctx = null; let told = false;
    const failed = (name, why) => { if (!told) { told = true; console.warn('No sound: ' + name + ' (' + why + ')'); } };
    const load = name => fetch(root + name + '.ogg')
        .then(r => { if (!r.ok) throw new Error(r.status); return r.arrayBuffer(); })
        .then(b => ctx.decodeAudioData(b)).then(b => { ready.set(name, b); }).catch(e => failed(name, e));
    const wake = () => {
        if (!ctx) { try { ctx = new Context(); } catch (e) { failed('audio', e); return; } files.split(',').forEach(load); }
        if (ctx.state !== 'running' && !document.hidden) ctx.resume().catch(() => {});
    };
    for (const e of ['pointerdown', 'pointerup', 'touchend', 'keydown']) window.addEventListener(e, wake, { capture: true, passive: true });
    document.addEventListener('visibilitychange', () => { if (ctx) (document.hidden ? ctx.suspend() : ctx.resume()).catch(() => {}); });
    const drop = s => { live = live.filter(x => x !== s); try { s.source.stop(); } catch (e) {} };
    return {
        play(name, volume, rate, first) {
            const buffer = ready.get(name);
            if (!buffer || ctx.state !== 'running') return;
            if (live.length >= most) { const old = live.find(s => !s.first) || (first ? live[0] : null); if (!old) return; drop(old); }
            const source = ctx.createBufferSource(); const gain = ctx.createGain();
            source.buffer = buffer; source.playbackRate.value = rate; gain.gain.value = volume;
            source.connect(gain).connect(ctx.destination);
            const s = { source, first }; live.push(s);
            source.onended = () => { live = live.filter(x => x !== s); };
            source.start();
        },
        quiet() { live.slice().forEach(drop); },
    };
})()""")
