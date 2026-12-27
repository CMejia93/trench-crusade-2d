package tc.app

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.concurrent.thread

/**
 * APP-244: the sounds on Android, read from the assets once, beside the screen. They follow the media volume and ask for no audio focus, so the player's own
 * music goes on.
 */
internal object AndroidSounds : SoundOut {
    private var pool: SoundPool? = null
    private val ready = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val streams = ArrayDeque<Int>()
    /** The app is on the screen: a match that plays on behind another app is silent. */
    @Volatile private var shown = true

    fun start(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(Sounds.AT_ONCE).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()
        pool = p; Sounds.out = this
        // a file can be ready before `load` has given its id its name
        val names = HashMap<Int, String>(); val early = HashSet<Int>()
        p.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(names) { names[id]?.let { ready[it] = id } ?: early.add(id) } }
        val assets = ctx.applicationContext.assets
        thread(name = "sounds", isDaemon = true) {
            for (n in Sounds.FILES) runCatching { assets.openFd("sounds/$n.ogg").use { p.load(it, 1) } }.onSuccess { id -> synchronized(names) { names[id] = n; if (early.remove(id)) ready[n] = id } }
        }
    }

    override fun play(name: String, volume: Float, rate: Float) {
        if (!shown) return
        val id = ready[name] ?: return
        val stream = pool?.play(id, volume, volume, if (Sounds.first(name)) 1 else 0, 0, rate) ?: return
        if (stream == 0) return
        streams += stream
        while (streams.size > Sounds.AT_ONCE) streams.removeFirst()
    }

    override fun quiet() { streams.forEach { pool?.stop(it) }; streams.clear() }

    fun shown(on: Boolean) {
        shown = on
        if (on) pool?.autoResume() else { quiet(); pool?.autoPause() }
    }
}
