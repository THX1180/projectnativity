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

    private fun markFailed(pageUrl: String, reason: String) {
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

    fun resetErrors() = firstError.set(null)
    fun firstErrorText(): String? = firstError.get()
    private fun noteError(text: String) {
        firstError.compareAndSet(null, text.take(90))
    }

    fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    /** Only what is already remembered; never touches the network. */
    fun remembered(pageUrl: String, maxHeight: Int, maxFps: Int): Resolved? {
        val it = LinkCache.get("$pageUrl@$maxHeight/$maxFps") ?: return null
        return Resolved(it.streamUrl, it.title, it.author, it.pageUrl, fromMemory = true)
    }

    fun resolve(pageUrl: String, maxHeight: Int, maxFps: Int): Resolved? {
        ensureInit()
        val key = "$pageUrl@$maxHeight/$maxFps"
        LinkCache.get(key)?.let {
            return Resolved(it.streamUrl, it.title, it.author, it.pageUrl, fromMemory = true)
        }
        failures[pageUrl]?.let { f ->
            val rest = if (f.count >= 5) LONG_FAIL_MS else FAIL_MS
            if (System.currentTimeMillis() - f.time < rest) {
                noteError("skipped, failed recently: $pageUrl")
                return null
            }
        }
        return try {
            val info = StreamInfo.getInfo(pageUrl)
            val streamUrl = pickStream(info, maxHeight, maxFps)
            if (streamUrl == null) {
                markFailed(pageUrl, "no playable stream")
                noteError("no playable stream: $pageUrl")
                return null
            }
            val resolved = Resolved(streamUrl, info.name ?: "", info.uploaderName, pageUrl)
            LinkCache.put(key, resolved)
            failures.remove(pageUrl)
            resolved
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve $pageUrl", e)
            markFailed(pageUrl, "${e.javaClass.simpleName}: ${e.message ?: ""}")
            noteError("${e.javaClass.simpleName}: ${e.message ?: ""}")
            null
        }
    }

    private fun pickStream(info: StreamInfo, maxHeight: Int, maxFps: Int): String? {
        // Live streams (e.g. 24/7 fireplaces) come as an HLS playlist
        if (info.streamType == StreamType.LIVE_STREAM) {
            val hls = info.hlsUrl
            return if (!hls.isNullOrEmpty()) hls else null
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
        if (best != null) return best.content

        val hls = info.hlsUrl
        return if (!hls.isNullOrEmpty()) hls else null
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
