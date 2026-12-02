package tv.projectivy.plugin.wallpaperprovider.sample

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import tv.projectivy.plugin.wallpaperprovider.api.Event
import tv.projectivy.plugin.wallpaperprovider.api.IWallpaperProviderService
import tv.projectivy.plugin.wallpaperprovider.api.Wallpaper
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperDisplayMode
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperType
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WallpaperProviderService : Service() {

    override fun onCreate() {
        super.onCreate()
        PreferencesManager.init(this)
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    private val binder = object : IWallpaperProviderService.Stub() {
        override fun getWallpapers(event: Event?): List<Wallpaper> {
            return when (event) {
                // Projectivy asks for a fresh batch of films; it then cycles through them on its own timer
                is Event.TimeElapsed -> gatherFilms()
                else -> emptyList()   // an empty list leaves the current wallpaper untouched
            }
        }

        override fun getPreferences(): String {
            return PreferencesManager.export()
        }

        override fun setPreferences(params: String) {
            PreferencesManager.import(params)
        }
    }

    private fun gatherFilms(): List<Wallpaper> {
        val items = CatalogRepository.enabledItems(applicationContext, allowNetwork = true)
        if (items.isEmpty()) return emptyList()

        val target = PreferencesManager.itemsPerGathering
        val maxHeight = PreferencesManager.maxHeight
        val maxFps = PreferencesManager.maxFps

        // Try a few spare candidates, in case some films cannot be resolved
        val all = PreferencesManager.shuffle.not() || target <= 0     // in order, or "All": gather everything
        val ordered = if (PreferencesManager.shuffle) items.shuffled() else items
        val candidates = if (all) ordered else ordered.take(target + 4)
        val wanted = if (all) Int.MAX_VALUE else target
        val pool = Executors.newFixedThreadPool(if (all) 3 else 2) { r ->
            Thread {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                r.run()
            }
        }
        val found = mutableListOf<Wallpaper>()
        try {
            val futures = candidates.map { item ->
                pool.submit(Callable<Wallpaper?> { toWallpaper(item, maxHeight, maxFps) })
            }
            val deadline = System.currentTimeMillis() + 100_000L
            for (future in futures) {
                if (found.size >= wanted) break
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                try {
                    future.get(remaining, TimeUnit.MILLISECONDS)?.let { found.add(it) }
                } catch (e: Exception) {
                    Log.w(TAG, "A film could not be gathered", e)
                }
            }
        } finally {
            // "All" keeps resolving in the background, so the next gathering is quick and complete
            if (all) pool.shutdown() else pool.shutdownNow()
        }
        return found
    }

    private fun toWallpaper(item: CatalogItem, maxHeight: Int, maxFps: Int): Wallpaper? {
        // Fixed videos are remembered for a while, so gathering again after a settings visit is quick
        val cacheKey = "${item.key()}@$maxHeight/$maxFps"
        if (item.type == "video") {
            recent[cacheKey]?.let { (time, wallpaper) ->
                if (System.currentTimeMillis() - time < RECENT_MS) return wallpaper
            }
        }

        val pageUrl = when (item.type) {
            "video" -> StreamResolver.watchUrl(item.id)
            "playlist" -> StreamResolver.randomPlaylistVideo(item.id)
            "search" -> StreamResolver.randomSearchVideo(item.id)
            else -> null
        } ?: return null

        val resolved = StreamResolver.resolve(pageUrl, maxHeight, maxFps) ?: return null
        val made = Wallpaper(
            uri = resolved.streamUrl,
            type = WallpaperType.VIDEO,
            displayMode = WallpaperDisplayMode.CROP,
            title = resolved.title,
            source = "YouTube",
            author = resolved.author,
            actionUri = resolved.pageUrl
        )
        if (item.type == "video") recent[cacheKey] = System.currentTimeMillis() to made
        return made
    }

    companion object {
        private const val TAG = "PnService"
        private const val RECENT_MS = 2L * 60 * 60 * 1000   // stream links last ~6h; reuse for 2h
        private val recent = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Wallpaper>>()
    }
}
