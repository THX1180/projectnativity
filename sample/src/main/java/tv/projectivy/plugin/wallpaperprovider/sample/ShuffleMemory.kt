package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Remembers which programme entries were already shown in the current round.
 * Shuffle then puts entries that have NOT been shown yet first (in random order),
 * so every video gets its turn before any video repeats.
 */
object ShuffleMemory {
    private const val TAG = "PnShuffleMemory"
    private const val FILE = "shuffle_seen.txt"
    private val lock = Any()

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    private fun readSeen(context: Context): MutableSet<String> = synchronized(lock) {
        try {
            val f = file(context)
            if (f.exists()) f.readLines().filter { it.isNotBlank() }.toMutableSet() else mutableSetOf()
        } catch (e: Exception) {
            Log.w(TAG, "Could not read", e)
            mutableSetOf()
        }
    }

    private fun writeSeen(context: Context, seen: Set<String>) = synchronized(lock) {
        try {
            file(context).writeText(seen.joinToString("\n"))
        } catch (e: Exception) {
            Log.w(TAG, "Could not save", e)
        }
    }

    /** Not-yet-shown entries first (random order), then the already-shown ones (random order). */
    fun order(context: Context, items: List<CatalogItem>): List<CatalogItem> {
        val seen = readSeen(context)
        val (old, fresh) = items.partition { it.key() in seen }
        return fresh.shuffled() + old.shuffled()
    }

    /** Call with the entries that actually went into a batch. Starts a new round once all were shown. */
    fun markShown(context: Context, all: List<CatalogItem>, shown: List<CatalogItem>) {
        if (shown.isEmpty()) return
        val allKeys = all.map { it.key() }.toSet()
        val seen = readSeen(context).filter { it in allKeys }.toMutableSet()
        seen.addAll(shown.map { it.key() })
        // Everything has had its turn: new round, the ones just shown go last
        if (seen.containsAll(allKeys)) {
            seen.clear()
            seen.addAll(shown.map { it.key() })
        }
        writeSeen(context, seen)
    }
}
