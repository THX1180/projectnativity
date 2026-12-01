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

        // Try a few spare candidates, in case some films cannot be resolved
        val candidates = items.shuffled().take(target * 3)
        val pool = Executors.newFixedThreadPool(2) { r ->
            Thread {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                r.run()
            }
        }
        val found = mutableListOf<Wallpaper>()
        try {
            val futures = candidates.map { item ->
                pool.submit(Callable<Wallpaper?> { toWallpaper(item, maxHeight) })
            }
            val deadline = System.currentTimeMillis() + 60_000L
            for (future in futures) {
                if (found.size >= target) break
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                try {
                    future.get(remaining, TimeUnit.MILLISECONDS)?.let { found.add(it) }
                } catch (e: Exception) {
                    Log.w(TAG, "A film could not be gathered", e)
                }
            }
        } finally {
            pool.shutdownNow()
        }
        return found
    }

    private fun toWallpaper(item: CatalogItem, maxHeight: Int): Wallpaper? {
        val pageUrl = when (item.type) {
            "video" -> StreamResolver.watchUrl(item.id)
            "playlist" -> StreamResolver.randomPlaylistVideo(item.id)
            "search" -> StreamResolver.randomSearchVideo(item.id)
            else -> null
        } ?: return null

        val resolved = StreamResolver.resolve(pageUrl, maxHeight) ?: return null
        return Wallpaper(
            uri = resolved.streamUrl,
            type = WallpaperType.VIDEO,
            displayMode = WallpaperDisplayMode.CROP,
            title = resolved.title,
            source = "YouTube",
            author = resolved.author,
            actionUri = resolved.pageUrl
        )
    }

    companion object {
        private const val TAG = "PnService"
    }
}
