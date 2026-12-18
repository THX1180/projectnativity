package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Remembers resolved stream links on disk for a few hours, so gathering again is quick. */
object LinkCache {
    private const val TAG = "PnLinkCache"
    private const val FILE = "links_cache.txt"
    private const val TTL_MS = 270L * 60 * 1000   // 4.5 hours; YouTube links last about 6

    private class Entry(val time: Long, val resolved: StreamResolver.Resolved)

    private val map = ConcurrentHashMap<String, Entry>()
    private val lock = Any()
    private var file: File? = null
    private var loaded = false

    fun init(context: Context) {
        synchronized(lock) {
            if (loaded) return
            loaded = true
            file = File(context.applicationContext.filesDir, FILE)
            try {
                val f = file ?: return
                if (!f.exists()) return
                val now = System.currentTimeMillis()
                f.forEachLine { line ->
                    val p = line.split('\t')
                    if (p.size == 6) {
                        val time = p[1].toLongOrNull() ?: return@forEachLine
                        if (now - time < TTL_MS) {
                            map[p[0]] = Entry(time, StreamResolver.Resolved(p[2], p[3], p[4].ifEmpty { null }, p[5]))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not read link cache", e)
            }
        }
    }

    fun get(key: String): StreamResolver.Resolved? {
        val e = map[key] ?: return null
        return if (System.currentTimeMillis() - e.time < TTL_MS) e.resolved else null
    }

    fun put(key: String, resolved: StreamResolver.Resolved) {
        map[key] = Entry(System.currentTimeMillis(), resolved)
    }

    /** Forgets the remembered links whose stream address is in [dead] (YouTube refused them). */
    fun dropStreams(dead: Set<String>) {
        for ((key, e) in map) {
            if (e.resolved.streamUrl in dead) map.remove(key)
        }
        save()
    }

    /** Forgets every remembered link (memory and disk). */
    fun clear() {
        map.clear()
        synchronized(lock) {
            try { file?.delete() } catch (e: Exception) { Log.w(TAG, "Could not delete link cache", e) }
        }
    }

    fun save() {
        synchronized(lock) {
            try {
                val f = file ?: return
                val now = System.currentTimeMillis()
                val text = StringBuilder()
                for ((key, e) in map) {
                    if (now - e.time >= TTL_MS) { map.remove(key); continue }
                    val r = e.resolved
                    text.append(clean(key)).append('\t').append(e.time).append('\t')
                        .append(clean(r.streamUrl)).append('\t').append(clean(r.title)).append('\t')
                        .append(clean(r.author ?: "")).append('\t').append(clean(r.pageUrl)).append('\n')
                }
                f.writeText(text.toString())
            } catch (e: Exception) {
                Log.w(TAG, "Could not save link cache", e)
            }
        }
    }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
}
