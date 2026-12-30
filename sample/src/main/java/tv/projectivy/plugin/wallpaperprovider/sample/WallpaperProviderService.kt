package tv.projectivy.plugin.wallpaperprovider.sample

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.os.IBinder
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperProviderContract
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
        instance = this
        PnRefreshJob.ensureScheduled(this)
        registerWakeNudge()
        // First ever start: gather quietly right now, then tell Projectivy (the same thing that happens
        // after ticking and unticking a collection), so nobody has to do that by hand
        if (!PreferencesManager.initialSyncDone) refreshInBackground() else settleIfNeeded()
    }

    private var wakeReceiver: BroadcastReceiver? = null
    private var netCallback: android.net.ConnectivityManager.NetworkCallback? = null
    @Volatile private var lastWakeNudge = 0L
    @Volatile private var screenOffAt = 0L
    @Volatile private var networkLost = false
    @Volatile private var nudgeWaiting: String? = null
    private val nudgeHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun online(): Boolean = try {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) {
        true
    }

    /** Wants Projectivy to fetch a fresh video, as soon as the internet is really there (at most every 5 minutes). */
    private fun wantNudge(reason: String) {
        nudgeWaiting = reason
        nudgeHandler.removeCallbacks(tryNudge)
        nudgeHandler.postDelayed(tryNudge, 8000L)
    }

    private val tryNudge = Runnable {
        val reason = nudgeWaiting ?: return@Runnable
        if (!online()) {
            PnWake.log("waiting for the internet")
            return@Runnable   // the network callback tries again when it is back
        }
        nudgeWaiting = null
        val now = System.currentTimeMillis()
        if (now - lastWakeNudge < 5 * 60_000L) return@Runnable
        lastWakeNudge = now
        PnWake.tell(applicationContext, reason)
    }

    /**
     * After the box wakes up, or the internet comes back, the picture Projectivy holds may be stalled (black or
     * frozen). Ask it to fetch the videos again once the connection is really there: the same effect as leaving
     * the configuration screen by hand.
     */
    private fun registerWakeNudge() {
        try {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val now = System.currentTimeMillis()
                    when (intent?.action) {
                        Intent.ACTION_SCREEN_OFF -> screenOffAt = now
                        Intent.ACTION_SCREEN_ON -> {
                            PnWake.log("screen on")
                            val off = screenOffAt
                            if (off > 0L && now - off >= 15 * 60_000L) wantNudge("woke after ${(now - off) / 60_000L} min")
                        }
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            wakeReceiver = receiver
        } catch (e: Exception) {
            Log.w(TAG, "Could not watch for wake-up", e)
        }
        try {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            val callback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onLost(network: android.net.Network) {
                    networkLost = true
                    PnWake.log("internet lost")
                }

                override fun onAvailable(network: android.net.Network) {
                    if (networkLost) {
                        networkLost = false
                        PnWake.log("internet back")
                        wantNudge("internet back")
                    } else if (nudgeWaiting != null) {
                        wantNudge(nudgeWaiting ?: "internet back")
                    }
                }
            }
            cm?.registerNetworkCallback(
                android.net.NetworkRequest.Builder().addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                callback
            )
            netCallback = callback
        } catch (e: Exception) {
            Log.w(TAG, "Could not watch the internet connection", e)
        }
    }

    /** At every start: if the batch for the current settings is missing or unfinished, finish it quietly now. */
    private fun settleIfNeeded() {
        Thread {
            try {
                val items = CatalogRepository.enabledItems(applicationContext, allowNetwork = false)
                if (items.isEmpty()) return@Thread
                val saved = BatchMemory.load(applicationContext, signature(items))
                if (saved == null || !saved.complete) refreshInBackground()
            } catch (e: Exception) {
                Log.w(TAG, "Settle check failed", e)
            }
        }.apply { isDaemon = true; start() }
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    private val binder = object : IWallpaperProviderService.Stub() {
        override fun getWallpapers(event: Event?): List<Wallpaper> {
            // (our own refresh job calls this from inside this app; Projectivy calls it from outside)
            var longSilenceHours = 0L
            if (android.os.Binder.getCallingUid() != android.os.Process.myUid()) {
                val now = System.currentTimeMillis()
                val before = PreferencesManager.lastProjectivyAsk
                if (before > 0L && now - before > 3 * 60 * 60_000L) longSilenceHours = (now - before) / 3_600_000L
                PreferencesManager.lastProjectivyAsk = now
                PnWake.log("ask")
                PreferencesManager.orderCursor = PreferencesManager.orderCursor + 1   // next time the in-order list starts one video further
            }
            val answer = when (event) {
                // Projectivy asks for a fresh batch of videos; it then cycles through them on its own timer
                is Event.TimeElapsed -> provideVideos()
                else -> emptyList()   // an empty list leaves the current wallpaper untouched
            }
            // Projectivy has been silent for hours (the box slept): it has just refreshed its list, but it keeps
            // playing the old, stalled video until told to apply the new one. Tell it, as leaving the settings does.
            if (longSilenceHours > 0L && answer.isNotEmpty()) wantNudge("first ask after $longSilenceHours h")
            return answer
        }

        override fun getPreferences(): String {
            return PreferencesManager.export()
        }

        override fun setPreferences(params: String) {
            PreferencesManager.import(params)
        }
    }

    private val refreshLock = Any()
    @Volatile private var refreshingSince = 0L   // 0 = no background gathering running

    /** Only one background gathering at a time; a lock older than 8 minutes is treated as dead. */
    private fun tryStartRefresh(): Boolean = synchronized(refreshLock) {
        val now = System.currentTimeMillis()
        if (refreshingSince != 0L && now - refreshingSince < 8 * 60_000L) return false
        refreshingSince = now
        true
    }
    @Volatile private var servedSize = 0          // how many videos Projectivy was last given
    @Volatile private var lastShort = false       // the last gathering gave clearly fewer videos than asked for
    private var retryAttempts = 0
    private val retryHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val retryRun = Runnable { refreshInBackground() }

    /**
     * When a gathering falls short (typically because YouTube asked us to wait), try again by itself once the wait
     * is over, and tell Projectivy when more videos arrive (refreshInBackground does that). Up to 4 tries, so nobody
     * has to leave and re-enter Projectivy's configuration screen by hand.
     */
    private fun planRetryIfShort() {
        retryHandler.removeCallbacks(retryRun)
        if (!lastShort) { retryAttempts = 0; return }
        if (retryAttempts >= 4) return
        retryAttempts++
        val now = System.currentTimeMillis()
        val waitForYouTube = StreamResolver.pausedUntilMs() - now
        val delay = maxOf(waitForYouTube + 30_000L, 2 * 60_000L) + java.util.Random().nextInt(20_000)
        retryHandler.postDelayed(retryRun, delay)
    }
    @Volatile private var lastIncomplete = false  // the last gathering ran out of time before every entry was tried

    /** A short fingerprint of everything that decides which videos go into a batch. */
    private fun signature(items: List<CatalogItem>): String {
        val keys = items.map { it.key() }.sorted().joinToString(",")
        return "${keys.hashCode()}|${items.size}|${PreferencesManager.maxHeight}|${PreferencesManager.maxFps}|" +
            "${PreferencesManager.itemsPerGathering}|${PreferencesManager.shuffle}|${PnHls.SKIP_SECONDS}"
    }

    /**
     * Answers Projectivy as fast as possible:
     *  1. same settings as the remembered batch -> hand it over at once, refresh quietly if it is getting old;
     *  2. settings changed, but enough links are already remembered -> build a batch from those at once;
     *  3. otherwise gather properly (this is the slow one, usually only the very first time).
     */
    @Volatile private var lastServedAt = 0L

    /**
     * In order, the list is the same on every reload, so Projectivy may see "nothing changed" and leave a frozen
     * picture alone, and a restart always begins at the very first video. So the list keeps its order but starts one
     * video further each time Projectivy asks (a "round" through the same order).
     */
    private fun provideVideos(): List<Wallpaper> {
        val list = checkLinks(provideVideosRaw())
        if (PreferencesManager.shuffle || list.size < 2) return list
        val start = PreferencesManager.orderCursor % list.size
        return if (start == 0) list else list.drop(start) + list.take(start)
    }

    @Volatile private var lastInvalidate = 0L
    @Volatile private var pushNext = false   // tell Projectivy about the next finished batch even if it is not bigger

    /**
     * Before Projectivy gets the links, make sure YouTube still honours them. A refused link (expired, or tied to
     * another internet address after the box reconnected) is what shows up as a black or frozen picture.
     */
    private fun checkLinks(list: List<Wallpaper>): List<Wallpaper> {
        if (list.isEmpty() || !online()) return list
        return try {
            val dead = StreamProbe.dead(list.map { it.uri }) + list.map { it.uri }.filter { !PnHls.exists(it) }
            if (dead.isEmpty()) return list
            PnWake.log("dead links: ${dead.size} of ${list.size}")
            val all = dead.size >= list.size
            val now = System.currentTimeMillis()
            if (now - lastInvalidate > (if (all) 3 * 60 * 60_000L else 30 * 60_000L)) {
                lastInvalidate = now
                LinkCache.dropStreams(dead)
                BatchMemory.clear(applicationContext)
                pushNext = true
                refreshInBackground()
            }
            if (all) list else list.filter { it.uri !in dead }.also { servedSize = it.size }
        } catch (e: Exception) {
            Log.w(TAG, "Link check failed", e)
            list
        }
    }

    private fun provideVideosRaw(): List<Wallpaper> {
        lastServedAt = System.currentTimeMillis()
        try {
            val items = CatalogRepository.enabledItems(applicationContext, allowNetwork = false)
            if (items.isNotEmpty()) {
                val saved = BatchMemory.load(applicationContext, signature(items))
                if (saved != null) {
                    // an unfinished batch (e.g. "All" that ran out of time) is completed in the background right away
                    if (!saved.complete || System.currentTimeMillis() - saved.time > BatchMemory.REFRESH_MS ||
                        saved.wallpapers.size < minGood(items.size, PreferencesManager.itemsPerGathering)) refreshInBackground()
                    servedSize = saved.wallpapers.size
                    return if (PreferencesManager.shuffle) freshOrder(saved.wallpapers) else saved.wallpapers
                }
                // Answer at once from remembered links when they fill a fixed amount, or (for "All") when there are any;
                // the quiet refresh then completes the batch and tells Projectivy when it is bigger
                val target = PreferencesManager.itemsPerGathering
                val quick = fromRememberedLinks(items)
                // Half a batch is already worth showing: the rest follows quietly and Projectivy is told when it is bigger
                val enough = if (target > 0) quick.size >= minGood(items.size, target) else quick.isNotEmpty()
                if (enough) {
                    servedSize = quick.size
                    refreshInBackground()
                    return quick
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Quick answer failed, gathering instead", e)
        }
        val gatherStart = System.currentTimeMillis()
        val result = gatherVideos()
        servedSize = result.size
        // A long gathering (e.g. "All") may have outlasted Projectivy's patience: tell it to ask again,
        // it then gets the finished, remembered batch instantly
        if (result.isNotEmpty() && (System.currentTimeMillis() - gatherStart > 8000L || PreferencesManager.itemsPerGathering <= 0)) {
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tellProjectivy() }, 3000L)
        }
        finishInitialSync(result.size)
        planRetryIfShort()
        if (lastIncomplete) refreshInBackground()   // carry on with the entries that were not reached
        return result
    }

    /** A batch made only from links that are already remembered: no network needed. */
    /**
     * In order, the programme is walked through batch by batch: the list starts at the entry where the previous
     * batch stopped and wraps round at the end, so every entry gets its turn without asking YouTube for more.
     */
    private fun inOrderFrom(items: List<CatalogItem>): List<CatalogItem> {
        val key = PreferencesManager.inOrderNext
        if (key.isBlank()) return items
        val at = items.indexOfFirst { it.key() == key }
        return if (at <= 0) items else items.drop(at) + items.take(at)
    }

    private fun fromRememberedLinks(items: List<CatalogItem>): List<Wallpaper> {
        val target = PreferencesManager.itemsPerGathering
        val wanted = if (target <= 0) Int.MAX_VALUE else target
        val maxHeight = PreferencesManager.maxHeight
        val maxFps = PreferencesManager.maxFps
        val ordered = if (PreferencesManager.shuffle) ShuffleMemory.order(applicationContext, items) else inOrderFrom(items)
        val out = mutableListOf<Wallpaper>()
        val usedItems = mutableListOf<CatalogItem>()
        for (item in ordered) {
            if (out.size >= wanted) break
            if (item.type != "video") continue
            val r = StreamResolver.remembered(StreamResolver.watchUrl(item.id), maxHeight, maxFps) ?: continue
            usedItems.add(item)
            out.add(
                Wallpaper(
                    uri = r.streamUrl, type = WallpaperType.VIDEO, displayMode = WallpaperDisplayMode.CROP,
                    title = r.title, source = "YouTube", author = r.author, actionUri = r.pageUrl
                )
            )
        }
        // Only count these as shown if they fill the batch (otherwise a full gathering follows)
        if (PreferencesManager.shuffle && out.size >= wanted) ShuffleMemory.markShown(applicationContext, items, usedItems)
        return if (PreferencesManager.shuffle) out.shuffled() else out
    }

    /**
     * After the first successful gathering, tell Projectivy once (a few seconds later, so it has finished
     * with any answer it is still processing) to ask again and pick up the complete, correct batch.
     * Returns true when that notice was scheduled.
     */
    private fun finishInitialSync(count: Int): Boolean {
        if (count <= 0 || PreferencesManager.initialSyncDone) return false
        PreferencesManager.initialSyncDone = true
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tellProjectivy() }, 4000L)
        return true
    }

    private fun tellProjectivy() = PnWake.tell(applicationContext, null)

    @Volatile private var lastFirstUri: String? = null

    /**
     * Every time Projectivy asks, the same remembered batch comes back in a new random order, and never starting
     * with the video it started with last time. (A fixed order would replay the same first videos again and again.)
     */
    private fun freshOrder(list: List<Wallpaper>): List<Wallpaper> {
        if (list.size < 2) return list
        val out = list.shuffled().toMutableList()
        if (out[0].uri == lastFirstUri) {
            val swapWith = 1 + java.util.Random().nextInt(out.size - 1)
            val tmp = out[0]; out[0] = out[swapWith]; out[swapWith] = tmp
        }
        lastFirstUri = out[0].uri
        return out
    }

    fun refreshInBackground() {
        if (!tryStartRefresh()) return
        Thread {
            try {
                // "All" can need several rounds: what is done is remembered, so each round reaches further.
                // After every round that produced more than Projectivy has, tell it to ask again
                // (this is what ticking and unticking a collection used to do by hand).
                var round = 0
                var told = 0
                do {
                    val result = gatherVideos()
                    round++
                    val first = finishInitialSync(result.size)
                    if (result.size > servedSize || (pushNext && result.isNotEmpty())) {
                        pushNext = false
                        servedSize = result.size
                        if (!first) tellProjectivy()
                        told++
                    }
                } while (lastIncomplete && round < 3)
                planRetryIfShort()
                val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                PreferencesManager.lastReport = PreferencesManager.lastReport +
                    " | Background: $round round(s), Projectivy told $told time(s), last told size $servedSize ($clock)"
            } catch (e: Exception) {
                Log.w(TAG, "Background refresh failed", e)
            } finally {
                synchronized(refreshLock) { refreshingSince = 0L }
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
        // Shuffle: entries not shown yet come first, so videos do not repeat until all have had a turn
        val ordered = if (PreferencesManager.shuffle) ShuffleMemory.order(applicationContext, items) else inOrderFrom(items)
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

        val picked = results.sortedBy { it.first }.take(wanted)
        val found = if (PreferencesManager.shuffle) picked.map { it.second }.shuffled() else picked.map { it.second }
        if (PreferencesManager.shuffle) {
            ShuffleMemory.markShown(applicationContext, items, picked.map { candidates[it.first] }.distinctBy { it.key() })
        }
        val seconds = (System.currentTimeMillis() - started) / 1000
        val notFinished = candidates.size - done
        val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val error = StreamResolver.firstErrorText()
        PreferencesManager.lastReport =
            "Last gathering ($clock): ${found.size} videos from ${candidates.size - failed - notFinished} of ${candidates.size} entries in ${seconds}s, " +
                "$failed entries gave nothing, $notFinished not finished, $fromMemory videos from memory. " +
                "First error: ${error ?: "none"}"
        lastIncomplete = notFinished > 0 && results.size < wanted
        val status = StreamResolver.statusText()
        if (status.isNotEmpty()) PreferencesManager.lastReport = PreferencesManager.lastReport + " | " + status
        // A thin or low-quality result must never replace a good remembered batch
        lastShort = found.size < minOf(target, items.size) * 9 / 10
        val poor = found.size < minGood(items.size, target) || StreamResolver.degradedCount() * 2 > found.size
        if (poor) {
            lastIncomplete = false   // no quick repeat rounds: asking again soon would only annoy YouTube
            val keep = BatchMemory.load(applicationContext, batchSignature)
            if (keep != null) return keep.wallpapers
            return found
        }
        BatchMemory.save(applicationContext, batchSignature, found, complete = !lastIncomplete)
        PnHls.cleanup()
        PnHls.keepRecent(found.map { it.uri }, PreferencesManager.itemsPerGathering)
        val triedHls = PnHls.tried.getAndSet(0)
        val madeHls = PnHls.prepared.getAndSet(0)
        if (triedHls > 0) PnWake.log("skip intro: $madeHls of $triedHls prepared")
        // In order: the next batch continues after the last entry used here (only once this batch is complete,
        // so the repeat rounds that fill it up still start from the same place)
        if (!PreferencesManager.shuffle && !lastIncomplete && picked.isNotEmpty() && ordered.isNotEmpty()) {
            val last = picked.maxOf { it.first }
            PreferencesManager.inOrderNext = ordered[(last + 1) % ordered.size].key()
        }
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

    override fun onDestroy() {
        if (instance === this) instance = null
        retryHandler.removeCallbacks(retryRun)
        try { wakeReceiver?.let { unregisterReceiver(it) } } catch (e: Exception) { }
        wakeReceiver = null
        try { netCallback?.let { getSystemService(android.net.ConnectivityManager::class.java)?.unregisterNetworkCallback(it) } } catch (e: Exception) { }
        netCallback = null
        nudgeHandler.removeCallbacks(tryNudge)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PnService"
        @Volatile var instance: WallpaperProviderService? = null

        /** How many videos a batch needs to be worth keeping: half of what was asked for (at least one). */
        fun minGood(itemCount: Int, target: Int): Int = maxOf(1, minOf(itemCount, if (target > 0) target else itemCount) / 2)
    }
}
