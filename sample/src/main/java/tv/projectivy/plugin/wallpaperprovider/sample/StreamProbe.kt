package tv.projectivy.plugin.wallpaperprovider.sample

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Asks a video link for its first two bytes, the way a player would, before the link is handed to Projectivy.
 * A link that YouTube refuses (expired, or tied to another internet address after the box reconnected) would give
 * a black or frozen picture. Only a clear refusal (HTTP 4xx) counts as dead; a slow or unreachable network is "unknown".
 */
object StreamProbe {
    private const val TAG = "PnStreamProbe"
    private const val TIMEOUT_MS = 5000
    private const val GOOD_FOR_MS = 10 * 60_000L

    private val goodSince = ConcurrentHashMap<String, Long>()

    private fun refused(url: String): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Range", "bytes=0-1")
            val code = conn.responseCode
            code in 400..499
        } catch (e: Exception) {
            Log.d(TAG, "Probe inconclusive: ${e.javaClass.simpleName}")
            false
        } finally {
            try { conn?.disconnect() } catch (e: Exception) { }
        }
    }

    /** The links among [urls] that YouTube clearly refuses right now. */
    fun dead(urls: List<String>): Set<String> {
        val result: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())
        val now = System.currentTimeMillis()
        val pool = Executors.newFixedThreadPool(6)
        try {
            val jobs = urls.distinct().map { u ->
                pool.submit(Runnable {
                    val ok = goodSince[u]?.let { now - it < GOOD_FOR_MS } == true
                    if (!ok) {
                        if (refused(u)) {
                            result.add(u)
                        } else {
                            goodSince[u] = now
                        }
                    }
                })
            }
            for (j in jobs) {
                try { j.get(20, TimeUnit.SECONDS) } catch (e: Exception) { }
            }
        } finally {
            pool.shutdownNow()
        }
        return result
    }
}
