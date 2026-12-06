package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import tv.projectivy.plugin.wallpaperprovider.api.Wallpaper
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperDisplayMode
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperType
import java.io.File

/**
 * Remembers the last finished batch of videos on disk, together with the settings it was made for.
 * When Projectivy asks again with the same settings the batch is handed over at once,
 * while a fresh one is gathered quietly in the background.
 */
object BatchMemory {
    private const val TAG = "PnBatchMemory"
    private const val FILE = "last_batch.txt"
    const val TTL_MS = 270L * 60 * 1000       // stream links last about 6 hours; stay well inside that
    const val REFRESH_MS = 90L * 60 * 1000    // after this, a new batch is gathered in the background (gentle on YouTube)

    class Batch(val signature: String, val time: Long, val wallpapers: List<Wallpaper>, val complete: Boolean)

    private val lock = Any()

    /** Forgets the remembered batch. */
    fun clear(context: Context) {
        synchronized(lock) {
            try { File(context.applicationContext.filesDir, FILE).delete() } catch (e: Exception) { Log.w(TAG, "Could not delete batch", e) }
        }
    }

    fun save(context: Context, signature: String, wallpapers: List<Wallpaper>, complete: Boolean) {
        if (wallpapers.isEmpty()) return
        synchronized(lock) {
            try {
                val text = StringBuilder()
                text.append(clean(signature)).append('\t').append(System.currentTimeMillis()).append('\t').append(if (complete) '1' else '0').append('\n')
                for (w in wallpapers) {
                    text.append(clean(w.uri)).append('\t').append(clean(w.title ?: "")).append('\t')
                        .append(clean(w.author ?: "")).append('\t').append(clean(w.actionUri ?: "")).append('\n')
                }
                File(context.applicationContext.filesDir, FILE).writeText(text.toString())
            } catch (e: Exception) {
                Log.w(TAG, "Could not save batch", e)
            }
        }
    }

    /** The remembered batch, only if it is still fresh enough and made for these settings. */
    fun load(context: Context, signature: String): Batch? {
        synchronized(lock) {
            try {
                val f = File(context.applicationContext.filesDir, FILE)
                if (!f.exists()) return null
                val lines = f.readLines()
                val head = lines.firstOrNull()?.split('\t') ?: return null
                if (head.size != 3 || head[0] != signature) return null
                val time = head[1].toLongOrNull() ?: return null
                if (System.currentTimeMillis() - time >= TTL_MS) return null
                val list = lines.drop(1).mapNotNull { line ->
                    val p = line.split('\t')
                    if (p.size != 4 || p[0].isEmpty()) null
                    else Wallpaper(
                        uri = p[0],
                        type = WallpaperType.VIDEO,
                        displayMode = WallpaperDisplayMode.CROP,
                        title = p[1],
                        source = "YouTube",
                        author = p[2].ifEmpty { null },
                        actionUri = p[3].ifEmpty { null }
                    )
                }
                return if (list.isEmpty()) null else Batch(signature, time, list, head[2] == "1")
            } catch (e: Exception) {
                Log.w(TAG, "Could not read batch", e)
                return null
            }
        }
    }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
}
