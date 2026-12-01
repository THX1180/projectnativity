package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.io.File

/**
 * Friendly names for plain YouTube links in the programme.
 * Asks YouTube's public "oEmbed" page for each title once, then remembers it.
 */
object Titles {
    private const val TAG = "PnTitles"
    private const val FILE = "titles_cache.json"
    private const val MAX_LOOKUPS = 80
    private val lock = Any()

    private fun file(context: Context) = File(context.filesDir, FILE)

    private fun load(context: Context): MutableMap<String, String> {
        val map = mutableMapOf<String, String>()
        try {
            val f = file(context)
            if (f.exists()) {
                val obj = JSONObject(f.readText())
                obj.keys().forEach { k -> map[k] = obj.optString(k) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read titles", e)
        }
        return map
    }

    private fun save(context: Context, map: Map<String, String>) {
        try {
            file(context).writeText(JSONObject(map as Map<*, *>).toString())
        } catch (e: Exception) {
            Log.w(TAG, "Could not save titles", e)
        }
    }

    /** Fills blank titles from what has been remembered. Quick, no network. */
    fun apply(context: Context, catalog: Catalog): Catalog {
        val map = synchronized(lock) { load(context) }
        if (map.isEmpty()) return catalog
        return catalog.copy(categories = catalog.categories.map { cat ->
            cat.copy(items = cat.items.map { item ->
                if (item.title.isBlank()) item.copy(title = map[item.key()].orEmpty()) else item
            })
        })
    }

    /** Looks up titles that are still missing. Call off the main thread. */
    fun fillMissing(context: Context, catalog: Catalog) {
        synchronized(lock) {
            val map = load(context)
            var lookups = 0
            var changed = false
            for (item in catalog.categories.flatMap { it.items }) {
                if (item.title.isNotBlank() || map.containsKey(item.key())) continue
                if (item.type != "video" && item.type != "playlist") continue
                if (lookups >= MAX_LOOKUPS) break
                lookups++
                val title = lookup(item)
                if (!title.isNullOrBlank()) {
                    map[item.key()] = title
                    changed = true
                }
            }
            if (changed) save(context, map)
        }
    }

    private fun lookup(item: CatalogItem): String? {
        return try {
            val page = if (item.type == "playlist") "https://www.youtube.com/playlist?list=${item.id}"
            else StreamResolver.watchUrl(item.id)
            val url = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
                .addQueryParameter("format", "json")
                .addQueryParameter("url", page)
                .build()
            Http.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) return null
                JSONObject(r.body?.string().orEmpty()).optString("title").takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "No title for ${item.key()}", e)
            null
        }
    }
}
