package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Remembers when each programme entry was last put into a batch, so shuffle can bring back the
 * ones shown longest ago first and every video gets its turn before any video repeats.
 */
object ShuffleMemory {
    private const val TAG = "PnShuffleMemory"
    private const val FILE = "shuffle_seen.txt"
    private val lock = Any()

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    /** Entry key to a running number: higher means shown more recently. */
    private fun readSeen(context: Context): MutableMap<String, Long> = synchronized(lock) {
        val map = mutableMapOf<String, Long>()
        try {
            val f = file(context)
            if (f.exists()) {
                for (line in f.readLines()) {
                    if (line.isBlank()) continue
                    val parts = line.split('\t')
                    map[parts[0]] = parts.getOrNull(1)?.toLongOrNull() ?: 0L   // old files had no number
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read", e)
        }
        map
    }

    private fun writeSeen(context: Context, seen: Map<String, Long>) = synchronized(lock) {
        try {
            file(context).writeText(seen.entries.joinToString("\n") { it.key + "\t" + it.value })
        } catch (e: Exception) {
            Log.w(TAG, "Could not save", e)
        }
    }

    /**
     * Never-shown entries first (random order), then the others from the longest ago to the most recent
     * (entries shown in the same batch are mixed randomly). Every video gets its turn, and one that
     * was shown a moment ago is the last to come back.
     */
    fun order(context: Context, items: List<CatalogItem>): List<CatalogItem> {
        val seen = readSeen(context)
        val (old, fresh) = items.partition { it.key() in seen }
        return fresh.shuffled() + old.shuffled().sortedBy { seen[it.key()] ?: 0L }
    }

    /** Call with the entries that actually went into a batch. */
    fun markShown(context: Context, all: List<CatalogItem>, shown: List<CatalogItem>) {
        if (shown.isEmpty()) return
        val allKeys = all.map { it.key() }.toSet()
        val seen = readSeen(context).filterKeys { it in allKeys }.toMutableMap()
        val next = (seen.values.maxOrNull() ?: 0L) + 1L
        for (item in shown) seen[item.key()] = next
        writeSeen(context, seen)
    }
}
