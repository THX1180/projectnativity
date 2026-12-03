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
                // Projectivy asks for a fresh batch of videos; it then cycles through them on its own timer
                is Event.TimeElapsed -> gatherVideos()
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
    private fun gatherVideos(): List<Wallpaper> {
        val started = System.currentTimeMillis()
        StreamResolver.resetErrors()
        val items = CatalogRepository.enabledItems(applicationContext, allowNetwork = true)
        if (items.isEmpty()) return emptyList()

        val target = PreferencesManager.itemsPerGathering
        val maxHeight = PreferencesManager.maxHeight
        val maxFps = PreferencesManager.maxFps

        val all = target <= 0                                    // "All": gather everything
        val ordered = if (PreferencesManager.shuffle) items.shuffled() else items
        // Spare candidates in case some videos cannot be resolved; we stop as soon as we have enough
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
            val completion = ExecutorCompletionService<Pair<Int, List<Pair<Wallpaper, Boolean>>>>(pool)
            candidates.forEachIndexed { index, item ->
                completion.submit(Callable {
                    index to toWallpapers(item, maxHeight, maxFps, PreferencesManager.shuffle)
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
                    val (index, made) = future.get()
                    if (made.isEmpty()) failed++
                    for ((wallpaper, memory) in made) {
                        results.add(index to wallpaper)
                        if (memory) fromMemory++
                    }
                } catch (e: Exception) {
                    failed++
                    Log.w(TAG, "A video could not be gathered", e)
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
            "Last gathering ($clock): ${found.size} videos from ${candidates.size - failed - notFinished} of ${candidates.size} entries in ${seconds}s, " +
                "$failed entries gave nothing, $notFinished not finished, $fromMemory videos from memory. " +
                "First error: ${error ?: "none"}"
        return found
    }

    /** The videos for one programme entry (a playlist or search gives several), each with "came from memory". */
    private fun toWallpapers(item: CatalogItem, maxHeight: Int, maxFps: Int, shuffle: Boolean): List<Pair<Wallpaper, Boolean>> {
        val urls = StreamResolver.pageUrls(item, shuffle)
        val goal = StreamResolver.wanted(item)
        val out = mutableListOf<Pair<Wallpaper, Boolean>>()
        for (pageUrl in urls) {
            if (out.size >= goal) break
            if (Thread.currentThread().isInterrupted) break
            val resolved = StreamResolver.resolve(pageUrl, maxHeight, maxFps) ?: continue
            out.add(
                Wallpaper(
                    uri = resolved.streamUrl,
                    type = WallpaperType.VIDEO,
                    displayMode = WallpaperDisplayMode.CROP,
                    title = resolved.title,
                    source = "YouTube",
                    author = resolved.author,
                    actionUri = resolved.pageUrl
                ) to resolved.fromMemory
            )
        }
        return out
    }

    companion object {
        private const val TAG = "PnService"
    }
}
