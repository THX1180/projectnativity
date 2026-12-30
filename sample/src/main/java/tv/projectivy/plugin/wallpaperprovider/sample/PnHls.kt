package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPOutputStream

/**
 * EXPERIMENTAL "skip the intro". Projectivy's wallpaper data has no start position, so for ordinary (finished)
 * videos we try this instead: take YouTube's HLS playlist for the video, pick the variant that fits the picture
 * quality setting, add the standard tag #EXT-X-START:TIME-OFFSET=<seconds>,PRECISE=YES, make all addresses
 * absolute, save it as a small file and hand Projectivy a content:// address for it (served by [PnHlsProvider]).
 * A player that honours the tag starts there; one that does not simply plays from the beginning.
 * If anything is not available the normal stream is used, so nothing gets worse when it fails to prepare.
 */
object PnHls {
    private const val TAG = "PnHls"
    private const val UA = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    private const val MAX_BYTES = 12 * 1024 * 1024

    /** Every ordinary video starts this many seconds in. */
    const val SKIP_SECONDS = 35

    private var dir: File? = null
    private var authority = ""
    private var appContext: Context? = null

    /** How many videos were tried / prepared since the counters were last read (shown in the diary). */
    val tried = AtomicInteger(0)
    val prepared = AtomicInteger(0)

    @Synchronized
    fun init(context: Context) {
        if (dir != null) return
        try {
            appContext = context.applicationContext
            authority = context.packageName + ".hls"
            val d = File(context.cacheDir, "pnhls")
            d.mkdirs()
            dir = d
            cleanup()
        } catch (e: Exception) {
            Log.w(TAG, "init failed", e)
        }
    }

    /** Deletes prepared playlists older than 6 hours: their video links have expired by then anyway. */
    fun cleanup() {
        try {
            val cutoff = System.currentTimeMillis() - 6L * 60 * 60 * 1000
            dir?.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        } catch (e: Exception) {
            Log.w(TAG, "cleanup failed", e)
        }
    }

    /** Keeps the playlists of this batch, plus as many of the newest others (Projectivy may still be playing them). */
    fun keepRecent(batch: List<String>, batchSize: Int) {
        try {
            val current = batch.filter { it.startsWith("content://") }.map { it.substringAfterLast('/') + ".gz" }.toSet()
            if (current.isEmpty()) return
            dir?.listFiles()?.filter { it.name !in current }?.sortedByDescending { it.lastModified() }
                ?.drop(batchSize)?.forEach { it.delete() }
        } catch (e: Exception) {
            Log.w(TAG, "keepRecent failed", e)
        }
    }

    /** False only for one of our own content:// addresses whose file is gone (cache cleaned). */
    fun exists(uri: String): Boolean {
        if (!uri.startsWith("content://")) return true
        val d = dir ?: return true
        val name = uri.substringAfterLast('/')
        return File(d, "$name.gz").exists()
    }

    /** Returns a content:// address for the prepared playlist, or null (then the normal stream is used). */
    fun prepare(pageUrl: String, hlsUrl: String, maxHeight: Int, maxFps: Int, skipSeconds: Int): String? {
        val d = dir ?: return null
        tried.incrementAndGet()
        return try {
            val master = download(hlsUrl) ?: return null
            val variantUrl = pickVariant(master, hlsUrl, maxHeight, maxFps) ?: return null
            val media = download(variantUrl) ?: return null
            if (!media.contains("#EXT-X-ENDLIST")) return null   // not a finished video
            val name = "v${Integer.toHexString(pageUrl.hashCode())}_$skipSeconds.m3u8"
            GZIPOutputStream(File(d, "$name.gz").outputStream()).use { it.write(rewrite(media, variantUrl, skipSeconds).toByteArray()) }
            val uri = "content://$authority/$name"
            try {   // the grant also makes the file visible to Projectivy on newer Android versions
                appContext?.grantUriPermission("com.spocky.projengmenu", Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
            }
            prepared.incrementAndGet()
            uri
        } catch (e: Exception) {
            Log.w(TAG, "Could not prepare $pageUrl", e)
            null
        }
    }

    private fun download(address: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(address).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", UA)
            if (conn.responseCode != 200) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size > MAX_BYTES) null else bytes.toString(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (e: Exception) { }
        }
    }

    private fun absolute(base: String, ref: String): String = try {
        URL(URL(base), ref).toString()
    } catch (e: Exception) {
        ref
    }

    private fun attr(line: String, name: String): String? =
        Regex("(?:^|[:,])$name=(\"[^\"]*\"|[^,]*)").find(line)?.groupValues?.get(1)?.trim('"')

    /** The variant playlist that fits the settings best: highest picture up to the limit, h264 preferred. */
    private fun pickVariant(master: String, base: String, maxHeight: Int, maxFps: Int): String? {
        class Variant(val url: String, val height: Int, val fps: Double, val h264: Boolean, val bandwidth: Long)
        val lines = master.lines()
        val found = ArrayList<Variant>()
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.startsWith("#EXT-X-STREAM-INF:")) continue
            val uri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() ?: continue
            val height = attr(line, "RESOLUTION")?.substringAfter('x')?.toIntOrNull() ?: continue
            val fps = attr(line, "FRAME-RATE")?.toDoubleOrNull() ?: 30.0
            val h264 = (attr(line, "CODECS") ?: "").contains("avc1")
            found.add(Variant(absolute(base, uri), height, fps, h264, attr(line, "BANDWIDTH")?.toLongOrNull() ?: 0L))
        }
        val fitting = found.filter { it.height <= maxHeight && it.fps <= maxFps + 1 }
        val pool = fitting.filter { it.h264 }.ifEmpty { fitting }
        return pool.maxWithOrNull(compareBy<Variant> { it.height }.thenBy { it.bandwidth })?.url
    }

    private fun rewrite(media: String, base: String, skipSeconds: Int): String {
        val out = StringBuilder(media.length + 256)
        var added = false
        for (raw in media.lines()) {
            val line = raw.trimEnd('\r')
            when {
                line.startsWith("#EXT-X-START") -> continue   // ours replaces any existing one
                line.startsWith("#EXTM3U") -> {
                    out.append(line).append('\n')
                    out.append("#EXT-X-START:TIME-OFFSET=").append(skipSeconds).append(",PRECISE=YES\n")
                    added = true
                }
                line.startsWith("#") -> out.append(
                    Regex("URI=\"([^\"]+)\"").replace(line) { m -> "URI=\"" + absolute(base, m.groupValues[1]) + "\"" }
                ).append('\n')
                line.isBlank() -> {}
                else -> out.append(absolute(base, line.trim())).append('\n')
            }
        }
        if (!added) out.insert(0, "#EXTM3U\n#EXT-X-START:TIME-OFFSET=$skipSeconds,PRECISE=YES\n")
        return out.toString()
    }
}
