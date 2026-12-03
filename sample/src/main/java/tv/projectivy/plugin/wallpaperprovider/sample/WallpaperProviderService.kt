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
import java.util.concurrent.atomic.AtomicBoolean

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
                is Event.TimeElapsed -> provideVideos()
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

    private val refreshing = AtomicBoolean(false)

    /** A short fingerprint of everything that decides which videos go into a batch. */
    private fun signature(items: List<CatalogItem>): String {
        val keys = items.map { it.key() }.sorted().joinToString(",")
        return "${keys.hashCode()}|${items.size}|${PreferencesManager.maxHeight}|${PreferencesManager.maxFps}|" +
            "${PreferencesManager.itemsPerGathering}|${PreferencesManager.shuffle}"
    }

    /**
     * Answers Projectivy as fast as possible:
     *  1. same settings as the remembered batch -> hand it over at once, refresh quietly if it is getting old;
     *  2. settings changed, but enough links are already remembered -> build a batch from those at once;
     *  3. otherwise gather properly (this is the slow one, usually only the very first time).
     */
    private fun provideVideos(): List<Wallpaper> {
        try {
            val items = CatalogRepository.enabledItems(applicationContext, allowNetwork = false)
            if (items.isNotEmpty()) {
                val saved = BatchMemory.load(applicationContext, signature(items))
                if (saved != null) {
                    if (System.currentTimeMillis() - saved.time > BatchMemory.REFRESH_MS) refreshInBackground()
                    return saved.wallpapers
                }
                val quick = fromRememberedLinks(items)
                if (quick.size >= minOf(PreferencesManager.itemsPerGathering.takeIf { it > 0 } ?: 8, 8)) {
                    refreshInBackground()
                    return quick
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Quick answer failed, gathering instead", e)
        }
        return gatherVideos()
    }

    /** A batch made only from links that are already remembered: no network needed. */
    private fun fromRememberedLinks(items: List<CatalogItem>): List<Wallpaper> {
        val target = PreferencesManager.itemsPerGathering
        val wanted = if (target <= 0) Int.MAX_VALUE else target
        val maxHeight = PreferencesManager.maxHeight
        val maxFps = PreferencesManager.maxFps
        val ordered = if (PreferencesManager.shuffle) items.shuffled() else items
        val out = mutableListOf<Wallpaper>()
        for (item in ordered) {
            if (out.size >= wanted) break
            if (item.type != "video") continue
            val r = StreamResolver.remembered(StreamResolver.watchUrl(item.id), maxHeight, maxFps) ?: continue
            out.add(
                Wallpaper(
                    uri = r.streamUrl, type = WallpaperType.VIDEO, displayMode = WallpaperDisplayMode.CROP,
                    title = r.title, source = "YouTube", author = r.author, actionUri = r.pageUrl
                )
            )
        }
        return out
    }

    private fun refreshInBackground() {
        if (!refreshing.compareAndSet(false, true)) return
        Thread {
            try {
                gatherVideos()
            } catch (e: Exception) {
                Log.w(TAG, "Background refresh failed", e)
            } finally {
                refreshing.set(false)
            }
        }.apply { isDaemon = true; start() }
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
        val batchSignature = signature(items)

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
        BatchMemory.save(applicationContext, batchSignature, found)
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
