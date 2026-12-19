package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.content.Intent
import android.util.Log
import tv.projectivy.plugin.wallpaperprovider.api.WallpaperProviderContract
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Asking Projectivy to fetch the videos again, and a short diary of wake-ups shown on the front page (Notes line). */
object PnWake {
    private const val TAG = "PnWake"
    private const val MAX_ENTRIES = 14

    @Synchronized
    fun log(what: String) {
        try {
            val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            val parts = PreferencesManager.wakeLog.split(" · ").filter { it.isNotBlank() }.toMutableList()
            val entry = "$clock $what"
            if (parts.lastOrNull() == entry) return   // the same thing twice in one minute: once is enough
            parts.add(entry)
            while (parts.size > MAX_ENTRIES) parts.removeAt(0)
            PreferencesManager.wakeLog = parts.joinToString(" · ")
        } catch (e: Exception) {
            Log.w(TAG, "Could not write the diary", e)
        }
    }

    /** Projectivy then asks for the videos again, like when you leave its configuration screen. */
    fun tell(context: Context, why: String?) {
        try {
            val intent = Intent(WallpaperProviderContract.ACTION_WALLPAPER_PROVIDER_UPDATED).apply {
                `package` = "com.spocky.projengmenu"
                putExtra(WallpaperProviderContract.EXTRA_PROVIDER_ID, context.getString(R.string.plugin_uuid))
                putExtra(WallpaperProviderContract.EXTRA_UPDATE_REASON, WallpaperProviderContract.UpdateReason.PREFS_CHANGED)
            }
            context.applicationContext.sendBroadcast(intent)
            if (why != null) log("told Projectivy ($why)")
        } catch (e: Exception) {
            Log.w(TAG, "Could not tell Projectivy", e)
        }
    }
}
