package tv.projectivy.plugin.wallpaperprovider.sample

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast

/** Opens a programme entry in a YouTube app that is installed on this device. */
object PnOpen {
    // Also listed under <queries> in the manifest
    private val known = listOf(
        "org.smarttube.stable", "org.smarttube.beta",
        "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta",
        "com.google.android.youtube.tv", "com.google.android.youtube",
        "io.gh.reisxd.tizentube.cobalt"
    )
    private val looksRight = Regex("youtube|tube|liskovsoft|teamsmart|reisxd", RegexOption.IGNORE_CASE)

    private fun url(item: CatalogItem): String = when (item.type) {
        "playlist" -> "https://www.youtube.com/playlist?list=${item.id}"
        "search" -> "https://www.youtube.com/results?search_query=${Uri.encode(item.id)}"
        else -> "https://www.youtube.com/watch?v=${item.id}"
    }

    /** Package name to app name, installed apps only. */
    private fun apps(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        val handlers = try {
            pm.queryIntentActivities(probe, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }
        } catch (e: Exception) {
            emptyList<String>()
        }
        return (known + handlers).distinct().mapNotNull { pkg ->
            try {
                val label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                if (pkg in known || looksRight.containsMatchIn("$pkg $label")) pkg to label else null
            } catch (e: Exception) {
                null
            }
        }
    }

    fun choose(context: Context, item: CatalogItem) {
        val found = apps(context)
        when (found.size) {
            0 -> Toast.makeText(context, R.string.open_none, Toast.LENGTH_LONG).show()
            1 -> start(context, item, found[0].first)
            else -> AlertDialog.Builder(context)
                .setTitle(R.string.open_with)
                .setItems(found.map { it.second as CharSequence }.toTypedArray()) { _, at ->
                    start(context, item, found[at].first)
                }
                .show()
        }
    }

    private fun start(context: Context, item: CatalogItem, pkg: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url(item)))
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(context, R.string.open_failed, Toast.LENGTH_LONG).show()
        }
    }
}
