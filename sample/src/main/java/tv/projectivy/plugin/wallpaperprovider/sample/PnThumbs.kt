package tv.projectivy.plugin.wallpaperprovider.sample

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Small video pictures for Browse & Tidy: kept in memory and in the cache folder. */
object PnThumbs {
    private val memory = LruCache<String, Bitmap>(60)
    private val pool = Executors.newFixedThreadPool(2)

    fun load(videoId: String, view: ImageView) {
        view.tag = videoId
        val known = memory.get(videoId)
        view.setImageBitmap(known)
        if (known != null) return
        val dir = File(view.context.applicationContext.cacheDir, "pnthumbs")
        pool.execute {
            // the row may have been reused for another video while waiting
            if (view.tag != videoId) return@execute
            val bitmap = fetch(dir, videoId) ?: return@execute
            memory.put(videoId, bitmap)
            view.post { if (view.tag == videoId) view.setImageBitmap(bitmap) }
        }
    }

    private fun fetch(dir: File, videoId: String): Bitmap? = try {
        val file = File(dir, "$videoId.jpg")
        if (!file.exists()) {
            dir.mkdirs()
            val connection = URL("https://i.ytimg.com/vi/$videoId/mqdefault.jpg").openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            try {
                val bytes = connection.inputStream.use { it.readBytes() }
                file.writeBytes(bytes)
            } finally {
                connection.disconnect()
            }
        }
        BitmapFactory.decodeFile(file.path)
    } catch (e: Exception) {
        Log.w("PnThumbs", "no picture for $videoId", e)
        null
    }
}
