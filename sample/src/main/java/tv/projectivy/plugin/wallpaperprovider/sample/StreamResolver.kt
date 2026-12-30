package tv.projectivy.plugin.wallpaperprovider.sample

import android.util.Log
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * Turns a YouTube page address into a direct video stream that Projectivy can play.
 * YouTube stream addresses expire after a few hours, so they are resolved fresh each time.
 */
object StreamResolver {
    private const val TAG = "PnResolver"

    private val initLock = Any()
    @Volatile
    private var ready = false

    private fun ensureInit() {
        if (ready) return
        synchronized(initLock) {
            if (!ready) {
                NewPipe.init(NewPipeDownloader.instance)
                ready = true
            }
        }
    }

    class Resolved(
        val streamUrl: String,
        val title: String,
        val author: String?,
        val pageUrl: String,
        val fromMemory: Boolean = false
    )

    private const val FAIL_MS = 10L * 60 * 1000   // a video that failed is left alone for ten minutes
    private const val LONG_FAIL_MS = 24L * 60 * 60 * 1000   // a video that keeps failing (5 times) rests for a day
    private class Fail(val time: Long, val reason: String, val count: Int)
    private val failures = java.util.concurrent.ConcurrentHashMap<String, Fail>()

    // When YouTube limits this connection, nearly everything fails at once. That is not the videos' fault,
    // so we stop asking for a while (longer each time) instead of hammering YouTube, and we do not blame the videos.
    private val skipped = java.util.concurrent.atomic.AtomicInteger(0)
    private val degraded = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var pausedUntil = 0L
    @Volatile private var pauseStep = 0
    @Volatile private var trouble = 0
    @Volatile private var lastGoodAt = 0L
    @Volatile private var botCheck = false
    @Volatile private var botStep = 0

    private var store: android.content.SharedPreferences? = null

    /** Remembers a running YouTube pause across restarts and reinstalls-over-the-top, so a restart does not ask again at once. */
    @Synchronized
    fun init(context: android.content.Context) {
        if (store != null) return
        try {
            val s = context.applicationContext.getSharedPreferences("pn_youtube_state", android.content.Context.MODE_PRIVATE)
            store = s
            val now = System.currentTimeMillis()
            val until = s.getLong("until", 0L)
            if (until > now) {
                pausedUntil = until
                botCheck = s.getBoolean("bot", false)
            }
            if (now - s.getLong("savedAt", 0L) < 12L * 60 * 60 * 1000) {
                botStep = s.getInt("botStep", 0)
                pauseStep = s.getInt("pauseStep", 0)
            }
        } catch (e: Exception) {
            android.util.Log.w("StreamResolver", "Could not read the saved pause", e)
        }
    }

    private fun persist() {
        try {
            store?.edit()
                ?.putLong("until", pausedUntil)?.putBoolean("bot", botCheck)
                ?.putInt("botStep", botStep)?.putInt("pauseStep", pauseStep)
                ?.putLong("savedAt", System.currentTimeMillis())?.apply()
        } catch (e: Exception) {
        }
    }

    fun isPaused() = System.currentTimeMillis() < pausedUntil
    fun pausedUntilMs() = pausedUntil
    fun skippedCount() = skipped.get()
    fun degradedCount() = degraded.get()

    /** A short sentence for the "Last gathering" note. */
    fun statusText(): String {
        val parts = mutableListOf<String>()
        if (skipped.get() > 0) parts.add("${skipped.get()} skipped")
        if (degraded.get() > 0) parts.add("${degraded.get()} only in low quality")
        if (isPaused()) {
            val clock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(pausedUntil))
            parts.add(
                if (botCheck) "YouTube is blocking this internet connection for now (it asks for a robot check); waiting until $clock"
                else "asking YouTube paused until $clock because it kept refusing"
            )
        }
        return parts.joinToString(", ")
    }

    /** Forget every failure and pause (used by the reset on the Notes line). */
    fun resetAll() {
        failures.clear()
        pausedUntil = 0L
        pauseStep = 0
        trouble = 0
        botCheck = false
        botStep = 0
        persist()
    }

    /** YouTube says "sign in to confirm you're not a bot": the whole connection is blocked for a while. Leave it alone. */
    @Synchronized
    private fun botBlocked() {
        if (isPaused() && botCheck) return   // several threads see the same refusal at once
        val minutes = longArrayOf(30, 60, 120, 240, 360)[minOf(botStep, 4)]
        pausedUntil = System.currentTimeMillis() + minutes * 60_000L
        botCheck = true
        botStep++
        persist()
    }

    private fun goodAnswer() {
        botCheck = false
        botStep = 0
        trouble = 0
        pauseStep = 0
        lastGoodAt = System.currentTimeMillis()
        persist()
    }

    private fun problem() {
        trouble++
        if (trouble >= 6) {
            val minutes = longArrayOf(10, 20, 40, 60)[minOf(pauseStep, 3)]
            pausedUntil = System.currentTimeMillis() + minutes * 60_000L
            pauseStep++
            trouble = 0
            persist()
        }
    }

    private fun markFailed(pageUrl: String, reason: String) {
        // Only blame a video when other videos worked a moment ago; otherwise it is YouTube or the network
        if (System.currentTimeMillis() - lastGoodAt > 10 * 60_000L) return
        val old = failures[pageUrl]
        failures[pageUrl] = Fail(System.currentTimeMillis(), reason.take(80), (old?.count ?: 0) + 1)
    }

    /** Videos that failed recently: video id to the reason. Used by the Problem Videos page. */
    fun failedVideos(): List<Pair<String, String>> {
        val now = System.currentTimeMillis()
        return failures.entries
            .filter { now - it.value.time < LONG_FAIL_MS && it.key.contains("v=") }
            .sortedByDescending { it.value.time }
            .map { it.key.substringAfter("v=") to it.value.reason }
    }
    private val firstError = java.util.concurrent.atomic.AtomicReference<String?>(null)

    fun resetErrors() {
        firstError.set(null)
        skipped.set(0)
        degraded.set(0)
    }
    fun firstErrorText(): String? = firstError.get()
    private fun noteError(text: String) {
        firstError.compareAndSet(null, text.take(90))
    }

    fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    /** Only what is already remembered; never touches the network. */
    fun remembered(pageUrl: String, maxHeight: Int, maxFps: Int): Resolved? {
        val it = LinkCache.get("$pageUrl@$maxHeight/$maxFps+${PnHls.SKIP_SECONDS}")
            ?.takeIf { PnHls.exists(it.streamUrl) } ?: return null
        return Resolved(it.streamUrl, it.title, it.author, it.pageUrl, fromMemory = true)
    }

    fun resolve(pageUrl: String, maxHeight: Int, maxFps: Int): Resolved? {
        ensureInit()
        val key = "$pageUrl@$maxHeight/$maxFps+${PnHls.SKIP_SECONDS}"
        LinkCache.get(key)?.takeIf { PnHls.exists(it.streamUrl) }?.let {
            return Resolved(it.streamUrl, it.title, it.author, it.pageUrl, fromMemory = true)
        }
        if (isPaused()) {
            skipped.incrementAndGet()
            return null
        }
        failures[pageUrl]?.let { f ->
            val rest = if (f.count >= 5) LONG_FAIL_MS else FAIL_MS
            if (System.currentTimeMillis() - f.time < rest) {
                skipped.incrementAndGet()
                return null
            }
        }
        // A short random pause before every real request, so we never hit YouTube in a burst
        try { Thread.sleep(250L + (Math.random() * 450).toLong()) } catch (_: InterruptedException) {}
        return try {
            val info = StreamInfo.getInfo(pageUrl)
            val picked = pickStream(info, maxHeight, maxFps)
            if (picked == null) {
                markFailed(pageUrl, "no playable stream")
                problem()
                noteError("no playable stream: $pageUrl")
                return null
            }
            val resolved = Resolved(picked.first, info.name ?: "", info.uploaderName, pageUrl)
            // YouTube sometimes only offers 360p. Use it this time, but do not remember it,
            // so the next gathering tries again for a proper picture.
            if (picked.second in 1..360 && maxHeight >= 720) {
                degraded.incrementAndGet()
                problem()
                noteError("only ${picked.second}p offered: $pageUrl")
                return resolved
            }
            // Skip the intro: swap in a prepared playlist that starts later (finished videos only)
            val hls = info.hlsUrl
            val result = if (picked.second > 0 && !hls.isNullOrEmpty()) {
                PnHls.prepare(pageUrl, hls, maxHeight, maxFps, PnHls.SKIP_SECONDS)
                    ?.let { Resolved(it, resolved.title, resolved.author, resolved.pageUrl) } ?: resolved
            } else {
                resolved
            }
            LinkCache.put(key, result)
            failures.remove(pageUrl)
            goodAnswer()
            result
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve $pageUrl", e)
            if (e.javaClass.simpleName.contains("SignInConfirmNotBot") || (e.message ?: "").contains("not a bot", ignoreCase = true)) {
                botBlocked()
                noteError("YouTube bot check: ${e.message ?: ""}")
                return null
            }
            markFailed(pageUrl, "${e.javaClass.simpleName}: ${e.message ?: ""}")
            problem()
            noteError("${e.javaClass.simpleName}: ${e.message ?: ""}")
            null
        }
    }

    private fun pickStream(info: StreamInfo, maxHeight: Int, maxFps: Int): Pair<String, Int>? {
        // Live streams (e.g. 24/7 fireplaces) come as an HLS playlist
        if (info.streamType == StreamType.LIVE_STREAM) {
            val hls = info.hlsUrl
            return if (!hls.isNullOrEmpty()) hls to 0 else null
        }

        // Sound is switched off in Projectivy, so picture-only streams are ideal: they go up to 1080p
        val all: List<VideoStream> = info.videoOnlyStreams + info.videoStreams
        val progressive = all.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.height > 0
        }
        val mp4 = progressive.filter { it.format == MediaFormat.MPEG_4 }
        val h264 = mp4.filter { it.codec?.startsWith("avc1") == true }
        val pool = when {
            h264.isNotEmpty() -> h264
            mp4.isNotEmpty() -> mp4
            else -> progressive
        }
        // Best picture that fits the chosen height and frame rate (unknown frame rate counts as fine)
        val fitting = pool.filter { it.height <= maxHeight }
        val smooth = fitting.filter { it.fps <= maxFps }
        val best = (if (smooth.isNotEmpty()) smooth else fitting)
            .maxWithOrNull(compareBy<VideoStream>({ it.height }, { it.fps }))
            ?: pool.minByOrNull { it.height }
        if (best != null) return best.content to best.height

        val hls = info.hlsUrl
        return if (!hls.isNullOrEmpty()) hls to 0 else null
    }

    /** Playlists give up to this many videos each gathering; searches give fewer. */
    const val PER_PLAYLIST = 10
    const val PER_SEARCH = 5

    /**
     * Page addresses for one programme entry. A video is itself; a playlist or a search
     * gives several videos (a few spares are included in case some cannot be played).
     */
    fun pageUrls(item: CatalogItem, shuffle: Boolean): List<String> {
        ensureInit()
        return when (item.type) {
            "video" -> listOf(watchUrl(item.id))
            "playlist" -> playlistVideos(item.id, shuffle)
            "search" -> searchVideos(item.id, shuffle)
            else -> emptyList()
        }
    }

    fun wanted(item: CatalogItem): Int = when (item.type) {
        "playlist" -> PER_PLAYLIST
        "search" -> PER_SEARCH
        else -> 1
    }

    private fun playlistVideos(playlistId: String, shuffle: Boolean): List<String> {
        return try {
            val info = PlaylistInfo.getInfo("https://www.youtube.com/playlist?list=$playlistId")
            val urls = info.relatedItems
                .filter { it.duration < 0 || it.duration >= 60 }
                .map { it.url }
            if (urls.isEmpty()) noteError("playlist $playlistId gave no videos")
            val chosen = if (shuffle) urls.shuffled() else urls
            chosen.take(PER_PLAYLIST + 4)
        } catch (e: Exception) {
            Log.w(TAG, "Playlist failed: $playlistId", e)
            noteError("playlist: ${e.javaClass.simpleName}: ${e.message ?: ""}")
            emptyList()
        }
    }

    private fun searchVideos(query: String, shuffle: Boolean): List<String> {
        return try {
            val service = ServiceList.YouTube
            val handler = service.searchQHFactory.fromQuery(query, listOf("videos"), "")
            val info = SearchInfo.getInfo(service, handler)
            val urls = info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.streamType == StreamType.LIVE_STREAM || it.duration < 0 || it.duration >= 120 }
                .take(20)
                .map { it.url }
            if (urls.isEmpty()) noteError("search \"$query\" gave no usable videos")
            val chosen = if (shuffle) urls.shuffled() else urls
            chosen.take(PER_SEARCH + 4)
        } catch (e: Exception) {
            Log.w(TAG, "Search failed: $query", e)
            noteError("search: ${e.javaClass.simpleName}: ${e.message ?: ""}")
            emptyList()
        }
    }

    /** Looks up a nice title for something the user added. */
    fun fetchTitle(item: CatalogItem): String? {
        ensureInit()
        return try {
            when (item.type) {
                "video" -> StreamInfo.getInfo(watchUrl(item.id)).name
                "playlist" -> PlaylistInfo.getInfo("https://www.youtube.com/playlist?list=${item.id}").name
                else -> item.id
            }
        } catch (e: Exception) {
            null
        }
    }
}
