package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

internal val PnJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

object Http {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}

/** One entry of the programme: a YouTube video, a playlist, or a search phrase. */
@Serializable
data class CatalogItem(
    val type: String = "video",      // "video", "playlist" or "search"
    val id: String = "",             // video id, playlist id, or the search words
    val title: String = ""
) {
    fun key(): String = "$type:$id"
}

@Serializable
data class CatalogCategory(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val items: List<CatalogItem> = emptyList()
)

@Serializable
data class Catalog(
    val version: Int = 1,
    val categories: List<CatalogCategory> = emptyList()
)

object CatalogRepository {
    private const val TAG = "PnCatalog"
    const val MINE_ID = "mine"
    private const val CACHE_FILE = "programme_cache.txt"
    private const val MAX_AGE_MS = 6L * 60 * 60 * 1000   // look for a newer list every 6 hours

    private fun cacheFile(context: Context) = File(context.filesDir, CACHE_FILE)

    private fun bundled(context: Context): Catalog {
        return try {
            val text = context.resources.openRawResource(R.raw.default_programme)
                .bufferedReader().use { it.readText() }
            CatalogParser.parse(text)
        } catch (e: Exception) {
            Log.e(TAG, "Could not read bundled programme", e)
            Catalog()
        }
    }

    private fun cached(context: Context): Catalog? {
        val f = cacheFile(context)
        if (!f.exists()) return null
        return try {
            val c = CatalogParser.parse(f.readText())
            if (c.categories.isEmpty()) null else c
        } catch (e: Exception) {
            null
        }
    }

    /** Downloads the newest programme from the author's address. Call off the main thread. */
    fun refresh(context: Context): Boolean {
        val url = PreferencesManager.catalogUrl
        if (url.isBlank()) return false
        return try {
            val request = Request.Builder().url(url).build()
            val text = Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return false
                response.body?.string()
            } ?: return false
            val parsed = CatalogParser.parse(text)   // validates it
            if (parsed.categories.isEmpty()) return false
            cacheFile(context).writeText(text)
            Titles.fillMissing(context, parsed)       // friendly names for plain links
            true
        } catch (e: Exception) {
            Log.w(TAG, "Programme refresh failed", e)
            false
        }
    }

    private fun refreshIfStale(context: Context) {
        val f = cacheFile(context)
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS) return
        refresh(context)
    }

    fun load(context: Context, allowNetwork: Boolean): Catalog {
        if (allowNetwork) refreshIfStale(context)
        val base = cached(context) ?: bundled(context)
        return Titles.apply(context, base)
    }

    /** The author's categories plus the user's own collection (if any). */
    fun categories(context: Context, allowNetwork: Boolean): List<CatalogCategory> {
        val base = load(context, allowNetwork).categories
        val mine = PreferencesManager.userItems
        return if (mine.isEmpty()) base
        else base + CatalogCategory(MINE_ID, context.getString(R.string.my_collection), context.getString(R.string.my_collection_desc), mine)
    }

    fun enabledItems(context: Context, allowNetwork: Boolean): List<CatalogItem> {
        val disabled = PreferencesManager.disabledCategories
        val hidden = PreferencesManager.hiddenItems
        val all = categories(context, allowNetwork)
        val solo = PreferencesManager.soloCategory
        val chosen = if (solo.isNotEmpty() && all.any { it.id == solo }) all.filter { it.id == solo }
        else all.filter { it.id !in disabled }
        return chosen
            .flatMap { it.items }
            .filter { it.key() !in hidden }
            .distinctBy { it.key() }
    }
}

/**
 * Reads the programme. The easy format is plain text:
 *   == Collection name | short description
 *   https://youtu.be/XXXXXXXXXXX | optional title
 *   search: words to search for | optional title
 * The older JSON format still works too.
 */
object CatalogParser {
    fun parse(text: String): Catalog {
        val t = text.trim().removePrefix("\uFEFF").trim()
        if (t.startsWith("{")) return PnJson.decodeFromString(Catalog.serializer(), t)

        val cats = mutableListOf<CatalogCategory>()
        val usedIds = mutableSetOf<String>()
        var curName = ""
        var curDesc = ""
        var curItems = ArrayList<CatalogItem>()

        fun flush() {
            if (curItems.isNotEmpty()) {
                val name = curName.ifBlank { "More" }
                var id = slug(name, cats.size)
                while (!usedIds.add(id)) id += "-x"
                cats.add(CatalogCategory(id, name, curDesc, curItems.toList()))
            }
            curItems = ArrayList()
        }

        for (raw in t.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue
            if (line.startsWith("==")) {
                flush()
                val parts = line.removePrefix("==").trim().split("|", limit = 2)
                curName = parts[0].trim()
                curDesc = parts.getOrNull(1)?.trim().orEmpty()
                continue
            }
            val parts = line.split("|", limit = 2)
            val spec = parts[0].trim()
            val title = parts.getOrNull(1)?.trim().orEmpty()
            val item = if (spec.startsWith("search:", ignoreCase = true)) {
                val q = spec.substring(7).trim()
                if (q.length >= 3) CatalogItem("search", q, q) else null
            } else {
                LinkParser.parse(spec)
            }
            if (item != null) curItems.add(if (title.isNotBlank()) item.copy(title = title) else item)
        }
        flush()
        return Catalog(1, cats)
    }

    private fun slug(name: String, index: Int): String {
        val s = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        return s.ifEmpty { "collection-$index" }
    }
}

/** Turns whatever the user typed or pasted into a programme entry. */
object LinkParser {
    private val videoIdOnly = Regex("^[A-Za-z0-9_-]{11}$")
    private val playlistIdOnly = Regex("^(PL|UU|OL|FL|LL|RD)[A-Za-z0-9_-]{10,}$")
    private val vParam = Regex("[?&]v=([A-Za-z0-9_-]{11})")
    private val listParam = Regex("[?&]list=([A-Za-z0-9_-]{10,})")
    private val shortForm = Regex("(?:youtu\\.be/|/shorts/|/live/|/embed/)([A-Za-z0-9_-]{11})")

    fun parse(raw: String): CatalogItem? {
        val s = raw.trim()
        if (s.isEmpty()) return null

        val looksLikeLink = s.startsWith("http", ignoreCase = true) ||
                s.contains("youtu.be/") || s.contains("youtube.com/")
        if (looksLikeLink) {
            val v = vParam.find(s)?.groupValues?.get(1)
            val list = listParam.find(s)?.groupValues?.get(1)
            val short = shortForm.find(s)?.groupValues?.get(1)
            return when {
                list != null && (s.contains("/playlist") || (v == null && short == null)) ->
                    CatalogItem("playlist", list)
                v != null -> CatalogItem("video", v)
                short != null -> CatalogItem("video", short)
                else -> null
            }
        }
        if (videoIdOnly.matches(s)) return CatalogItem("video", s)
        if (playlistIdOnly.matches(s)) return CatalogItem("playlist", s)
        if (s.length >= 3) return CatalogItem("search", s, s)
        return null
    }
}
