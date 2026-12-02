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
        val pageUrl: String
    )

    fun watchUrl(videoId: String) = "https://www.youtube.com/watch?v=$videoId"

    fun resolve(pageUrl: String, maxHeight: Int, maxFps: Int): Resolved? {
        ensureInit()
        return try {
            val info = StreamInfo.getInfo(pageUrl)
            val streamUrl = pickStream(info, maxHeight, maxFps) ?: return null
            Resolved(streamUrl, info.name ?: "", info.uploaderName, pageUrl)
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve $pageUrl", e)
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

    /** Picks a random video address from a playlist. */
    fun randomPlaylistVideo(playlistId: String): String? {
        ensureInit()
        return try {
            val info = PlaylistInfo.getInfo("https://www.youtube.com/playlist?list=$playlistId")
            info.relatedItems
                .filter { it.duration < 0 || it.duration >= 60 }
                .randomOrNull()?.url
        } catch (e: Exception) {
            Log.w(TAG, "Playlist failed: $playlistId", e)
            null
        }
    }

    /** Picks a random, reasonably long video from a YouTube search. */
    fun randomSearchVideo(query: String): String? {
        ensureInit()
        return try {
            val service = ServiceList.YouTube
            val handler = service.searchQHFactory.fromQuery(query, listOf("videos"), "")
            val info = SearchInfo.getInfo(service, handler)
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.streamType == StreamType.LIVE_STREAM || it.duration >= 120 }
                .take(15)
                .randomOrNull()?.url
        } catch (e: Exception) {
            Log.w(TAG, "Search failed: $query", e)
            null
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
