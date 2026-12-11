package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.util.Log
import java.io.File

/** If the app ever crashes, the cause is written down and shown on the front page (Notes line) next time. */
object PnCrashNote {
    private const val FILE = "last_crash.txt"
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val dir = context.applicationContext.filesDir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(dir, FILE).writeText(Log.getStackTraceString(error).take(6000))
            } catch (e: Exception) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** A few telling lines of the last crash, or null. */
    fun read(context: Context): String? {
        return try {
            val f = File(context.applicationContext.filesDir, FILE)
            if (!f.exists()) return null
            val lines = f.readLines()
            val picked = ArrayList<String>()
            lines.firstOrNull()?.let { picked.add(it.trim()) }
            for (l in lines.drop(1)) {
                val s = l.trim()
                if (s.startsWith("Caused by") || s.contains("tv.projectivy") || s.contains("leanback")) picked.add(s)
                if (picked.size >= 9) break
            }
            "CRASH: " + picked.joinToString("  //  ")
        } catch (e: Exception) {
            null
        }
    }

    fun clear(context: Context) {
        try { File(context.applicationContext.filesDir, FILE).delete() } catch (e: Exception) { }
    }
}
