package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File

/**
 * A keepsake of everything the user chose: collections, hidden videos, own links and searches,
 * picture quality, order, batch size, atmosphere. Saved as a small readable text file.
 */
object PnBackup {
    private const val TAG = "PnBackup"
    const val FILE_NAME = "projectnativity-backup.json"

    fun snapshot(): String {
        val o = buildJsonObject {
            put("app", "projectnativity")
            put("format", 1)
            put("version", BuildConfig.VERSION_NAME)
            put("collectionsOff", JsonArray(PreferencesManager.disabledCategories.sorted().map { JsonPrimitive(it) }))
            put("hiddenVideos", JsonArray(PreferencesManager.hiddenItems.sorted().map { JsonPrimitive(it) }))
            put(
                "myItems",
                JsonArray(PreferencesManager.userItems.map {
                    buildJsonObject {
                        put("type", it.type)
                        put("id", it.id)
                        put("title", it.title)
                    }
                })
            )
            put("maxHeight", PreferencesManager.maxHeight)
            put("maxFps", PreferencesManager.maxFps)
            put("shuffle", PreferencesManager.shuffle)
            put("videosPerGathering", PreferencesManager.itemsPerGathering)
            put("atmosphere", PreferencesManager.atmosphere)
            put("skipIntroSeconds", PreferencesManager.skipIntroSeconds)
            put("programmeAddress", PreferencesManager.catalogUrl)
        }
        return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), o)
    }

    /** Puts the saved choices back. Returns false if the text is not a Projectnativity backup. */
    fun restore(text: String): Boolean {
        val o = try {
            PnJson.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return false
        if ((o["app"] as? JsonPrimitive)?.contentOrNull != "projectnativity") return false

        fun strings(key: String): List<String>? =
            (o[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        fun int(key: String): Int? = (o[key] as? JsonPrimitive)?.intOrNull

        try {
            strings("collectionsOff")?.let { PreferencesManager.disabledCategories = it.toSet() }
            strings("hiddenVideos")?.let { PreferencesManager.hiddenItems = it.toSet() }
            (o["myItems"] as? JsonArray)?.let { array ->
                PreferencesManager.userItems = array.mapNotNull { e ->
                    val ob = e as? JsonObject ?: return@mapNotNull null
                    val id = (ob["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    CatalogItem(
                        type = (ob["type"] as? JsonPrimitive)?.contentOrNull ?: "video",
                        id = id,
                        title = (ob["title"] as? JsonPrimitive)?.contentOrNull ?: ""
                    )
                }
            }
            int("maxHeight")?.takeIf { it in listOf(480, 720, 1080) }?.let { PreferencesManager.maxHeight = it }
            int("maxFps")?.takeIf { it in listOf(30, 60) }?.let { PreferencesManager.maxFps = it }
            (o["shuffle"] as? JsonPrimitive)?.booleanOrNull?.let { PreferencesManager.shuffle = it }
            int("videosPerGathering")?.takeIf { it in listOf(6, 10, 20, 30) }?.let { PreferencesManager.itemsPerGathering = it }
            int("atmosphere")?.takeIf { it in 0..2 }?.let { PreferencesManager.atmosphere = it }
            int("skipIntroSeconds")?.takeIf { it in 0..600 }?.let { PreferencesManager.skipIntroSeconds = it }
            (o["programmeAddress"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?.let { PreferencesManager.catalogUrl = it }
            PreferencesManager.dirty = true
            return true
        } catch (e: Exception) {
            Log.w(TAG, "Restore failed half-way", e)
            return false
        }
    }

    /** Writes the keepsake to the app's own folder and to Downloads. Returns where it went, or null if nowhere. */
    fun save(context: Context): String? {
        val text = snapshot()
        val where = mutableListOf<String>()
        try {
            context.getExternalFilesDir(null)?.let {
                File(it, FILE_NAME).writeText(text)
                where.add("the app's own folder")
            }
        } catch (e: Exception) {
            Log.w(TAG, "App folder save failed", e)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                saveToDownloads(context, text)
                where.add("Downloads/$FILE_NAME")
            } catch (e: Exception) {
                Log.w(TAG, "Downloads save failed", e)
            }
        }
        return if (where.isEmpty()) null else where.joinToString(" and ")
    }

    /** The copy this app saved earlier (when no file picker exists on the box). */
    fun readSaved(context: Context): String? {
        try {
            context.getExternalFilesDir(null)?.let {
                val f = File(it, FILE_NAME)
                if (f.exists()) return f.readText()
            }
        } catch (e: Exception) {
            Log.w(TAG, "App folder read failed", e)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return readFromDownloads(context)
            } catch (e: Exception) {
                Log.w(TAG, "Downloads read failed", e)
            }
        }
        return null
    }

    @RequiresApi(29)
    private fun findInDownloads(context: Context): android.net.Uri? {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        context.contentResolver.query(
            collection, arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME}=?", arrayOf(FILE_NAME), null
        )?.use { c ->
            if (c.moveToFirst()) return ContentUris.withAppendedId(collection, c.getLong(0))
        }
        return null
    }

    @RequiresApi(29)
    private fun saveToDownloads(context: Context, text: String) {
        val resolver = context.contentResolver
        val uri = findInDownloads(context) ?: resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
        ) ?: throw IllegalStateException("No Downloads entry")
        resolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: throw IllegalStateException("Cannot write")
    }

    @RequiresApi(29)
    private fun readFromDownloads(context: Context): String? {
        val uri = findInDownloads(context) ?: return null
        return context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
