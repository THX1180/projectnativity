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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WallpaperProviderService : Service() {

    override fun onCreate() {
        super.onCreate()
        PreferencesManager.init(this)
        LinkCache.init(this)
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

    // One gathering at a time: a second request waits, then finds everything already remembered
    @Synchronized
    private fun gatherFilms(): List<Wallpaper> {
        val started = System.currentTimeMillis()
        StreamResolver.resetErrors()
        val items = CatalogRepository.enabledItems(applicationContext, allowNetwork = true)
        if (items.isEmpty()) return emptyList()

        val target = PreferencesManager.itemsPerGathering
        val maxHeight = PreferencesManager.maxHeight
        val maxFps = PreferencesManager.maxFps

        val all = target <= 0                                    // "All": gather everything
        val ordered = if (PreferencesManager.shuffle) items.shuffled() else items
        // Spare candidates in case some films cannot be resolved; we stop as soon as we have enough
        val candidates = if (all) ordered else ordered.take(target * 2 + 6)
        val wanted = if (all) Int.MAX_VALUE else target

        val pool = Executors.newFixedThreadPool(2) { r ->
            Thread {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                r.run()
            }
        }
        val results = mutableListOf<Pair<Int, Wallpaper>>()
        var failed = 0
        var done = 0
        var fromMemory = 0
        try {
            val completion = ExecutorCompletionService<Triple<Int, Wallpaper?, Boolean>>(pool)
            candidates.forEachIndexed { index, item ->
                completion.submit(Callable {
                    val made = toWallpaper(item, maxHeight, maxFps)
                    Triple(index, made?.first, made?.second ?: false)
                })
            }
            // "All" may not finish in one go; what is done is remembered, so the next gathering has more
            val deadline = started + 90_000L
            while (done < candidates.size && results.size < wanted) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                val future = completion.poll(remaining, TimeUnit.MILLISECONDS) ?: break
                done++
                try {
                    val (index, wallpaper, memory) = future.get()
                    if (wallpaper != null) {
                        results.add(index to wallpaper)
                        if (memory) fromMemory++
                    } else {
                        failed++
                    }
                } catch (e: Exception) {
                    failed++
                    Log.w(TAG, "A film could not be gathered", e)
                }
            }
        } finally {
            pool.shutdownNow()
            LinkCache.save()
        }

        val found = results.sortedBy { it.first }.take(wanted).map { it.second }
        val seconds = (System.currentTimeMillis() - started) / 1000
        val notFinished = candidates.size - done
        val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val error = StreamResolver.firstErrorText()
        PreferencesManager.lastReport =
            "Last gathering ($clock): ${found.size} of ${candidates.size} films in ${seconds}s, " +
                "$failed failed, $notFinished not finished, $fromMemory from memory. " +
                "First error: ${error ?: "none"}"
        return found
    }

    /** Returns the wallpaper and whether it came from memory, or null if it failed. */
    private fun toWallpaper(item: CatalogItem, maxHeight: Int, maxFps: Int): Pair<Wallpaper, Boolean>? {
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
        return made to resolved.fromMemory
    }

    companion object {
        private const val TAG = "PnService"
    }
}
