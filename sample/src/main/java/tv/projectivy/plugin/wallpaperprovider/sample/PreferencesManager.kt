package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.PreferenceManager
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import kotlin.collections.all
import kotlin.collections.component1
import kotlin.collections.component2
import kotlin.collections.forEach
import kotlin.collections.mapTo

object PreferencesManager {
    private const val KEY_DISABLED_CATEGORIES = "pn_disabled_categories"
    private const val KEY_HIDDEN_ITEMS = "pn_hidden_items"
    private const val KEY_USER_ITEMS = "pn_user_items"
    private const val KEY_MAX_HEIGHT = "pn_max_height"
    private const val KEY_MAX_FPS = "pn_max_fps"
    private const val KEY_SHUFFLE = "pn_shuffle"
    private const val KEY_SOLO = "pn_solo"
    private const val KEY_ITEMS_PER_GATHERING = "pn_items_per_gathering"
    private const val KEY_CATALOG_URL = "pn_catalog_url"
    private const val KEY_LAST_REPORT = "pn_last_report"
    private const val KEY_ATMOSPHERE = "pn_atmosphere"
    private const val KEY_INITIAL_SYNC = "pn_initial_sync"
    private const val KEY_WAKE_LOG = "pn_wake_log"
    private const val KEY_ORDER_CURSOR = "pn_order_cursor"
    private const val KEY_SKIP_INTRO = "pn_skip_intro"
    private const val KEY_INORDER_NEXT = "pn_inorder_next"
    private const val KEY_LAST_ASK = "pn_last_projectivy_ask"

    const val DEFAULT_CATALOG_URL =
        "https://raw.githubusercontent.com/THX1180/projectnativity/main/programme.txt"

    /** Set to true whenever a setting changes, so Projectivy can be told to fetch fresh films. */
    @Volatile
    var dirty = false

    lateinit var preferences: SharedPreferences

    fun init(context: Context) {
        preferences = PreferenceManager.getDefaultSharedPreferences(context)
        PnHls.init(context)
        StreamResolver.init(context)   // brings back a YouTube pause that was running before a restart
    }

    private val json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            allowTrailingComma = true
        }
    }

    private inline fun SharedPreferences.edit(operation: (SharedPreferences.Editor) -> Unit) {
        val editor = this.edit()
        operation(editor)
        editor.apply()
    }

    operator fun set(key: String, value: Any?) =
        when (value) {
            is String? -> preferences.edit { it.putString(key, value) }
            is Int -> preferences.edit { it.putInt(key, value) }
            is Boolean -> preferences.edit { it.putBoolean(key, value) }
            is Float -> preferences.edit { it.putFloat(key, value) }
            is Long -> preferences.edit { it.putLong(key, value) }
            else -> throw UnsupportedOperationException("Not yet implemented")
        }

    inline operator fun <reified T : Any> get(
        key: String,
        defaultValue: T? = null
    ): T =
        when (T::class) {
            String::class -> preferences.getString(key, defaultValue as String? ?: "") as T
            Int::class -> preferences.getInt(key, defaultValue as? Int ?: -1) as T
            Boolean::class -> preferences.getBoolean(key, defaultValue as? Boolean ?: false) as T
            Float::class -> preferences.getFloat(key, defaultValue as? Float ?: -1f) as T
            Long::class -> preferences.getLong(key, defaultValue as? Long ?: -1) as T
            else -> throw UnsupportedOperationException("Not yet implemented")
        }

    var disabledCategories: Set<String>
        get() = preferences.getStringSet(KEY_DISABLED_CATEGORIES, emptySet()) ?: emptySet()
        set(value) {
            preferences.edit().putStringSet(KEY_DISABLED_CATEGORIES, HashSet(value)).apply()
            dirty = true
        }

    var hiddenItems: Set<String>
        get() = preferences.getStringSet(KEY_HIDDEN_ITEMS, emptySet()) ?: emptySet()
        set(value) {
            preferences.edit().putStringSet(KEY_HIDDEN_ITEMS, HashSet(value)).apply()
            dirty = true
        }

    /** Highest picture height to use (480, 720 or 1080). */
    var maxHeight: Int
        get() = preferences.getInt(KEY_MAX_HEIGHT, 720)
        set(value) {
            preferences.edit().putInt(KEY_MAX_HEIGHT, value).apply()
            dirty = true
        }

    /** Highest frame rate to use (30 or 60). */
    var maxFps: Int
        get() = preferences.getInt(KEY_MAX_FPS, 30)
        set(value) {
            preferences.edit().putInt(KEY_MAX_FPS, value).apply()
            dirty = true
        }

    /** True (the default): films in a shuffled mix, unseen ones first. False: the programme in its written order. */
    var shuffle: Boolean
        get() = preferences.getBoolean(KEY_SHUFFLE, true)
        set(value) {
            preferences.edit().putBoolean(KEY_SHUFFLE, value).apply()
            dirty = true
        }

    /** Id of the one collection to play on its own, or empty to play all ticked collections. */
    var soloCategory: String
        get() = preferences.getString(KEY_SOLO, "") ?: ""
        set(value) {
            preferences.edit().putString(KEY_SOLO, value).apply()
            dirty = true
        }

    /** How many films are gathered each time Projectivy asks. */
    var itemsPerGathering: Int
        get() = preferences.getInt(KEY_ITEMS_PER_GATHERING, 20).let { if (it <= 0 || it > 30) 30 else it }   // the old "All" mode and the removed 50 both became 30
        set(value) {
            preferences.edit().putInt(KEY_ITEMS_PER_GATHERING, value).apply()
            dirty = true
        }

    /** 2 = snow, slideshow, golden glow and music; 1 = the same without music; 0 = plain and quiet. */
    var atmosphere: Int
        get() = preferences.getInt(KEY_ATMOSPHERE, 1)
        set(value) {
            preferences.edit().putInt(KEY_ATMOSPHERE, value).apply()
        }

    /** True once the very first gathering has finished and Projectivy has been told about it. */
    var initialSyncDone: Boolean
        get() = preferences.getBoolean(KEY_INITIAL_SYNC, false)
        set(value) {
            preferences.edit().putBoolean(KEY_INITIAL_SYNC, value).apply()
        }

    /** A short diary of wake-ups and reloads, shown on the settings page (Notes line). */
    var wakeLog: String
        get() = preferences.getString(KEY_WAKE_LOG, "") ?: ""
        set(value) {
            preferences.edit().putString(KEY_WAKE_LOG, value).apply()
        }

    /** EXPERIMENTAL: seconds to skip at the start of every video (0 = off). */
    var skipIntroSeconds: Int
        get() = preferences.getInt(KEY_SKIP_INTRO, 0).let { if (it < 0 || it > 600) 0 else it }
        set(value) {
            preferences.edit().putInt(KEY_SKIP_INTRO, value).apply()
            dirty = true
        }

    /** In order: the programme entry (its key) where the next batch starts; empty = from the top. */
    var inOrderNext: String
        get() = preferences.getString(KEY_INORDER_NEXT, "") ?: ""
        set(value) {
            preferences.edit().putString(KEY_INORDER_NEXT, value).apply()
        }

    /** Counts Projectivy's requests; in "In order" mode the list starts that many videos further along. */
    var orderCursor: Int
        get() = preferences.getInt(KEY_ORDER_CURSOR, 0)
        set(value) {
            preferences.edit().putInt(KEY_ORDER_CURSOR, if (value < 0 || value > 100000) 0 else value).apply()
        }

    /** When Projectivy itself last asked for videos (0 = never). */
    var lastProjectivyAsk: Long
        get() = preferences.getLong(KEY_LAST_ASK, 0L)
        set(value) {
            preferences.edit().putLong(KEY_LAST_ASK, value).apply()
        }

    /** A one-line note about the most recent gathering, shown on the settings page. */
    var lastReport: String
        get() = preferences.getString(KEY_LAST_REPORT, "") ?: ""
        set(value) {
            preferences.edit().putString(KEY_LAST_REPORT, value).apply()
        }

    /** True once the first-run guide has been shown. */
    var welcomed: Boolean
        get() = preferences.getBoolean("pn_welcomed", false)
        set(value) {
            preferences.edit().putBoolean("pn_welcomed", value).apply()
        }

    var catalogUrl: String
        get() = preferences.getString(KEY_CATALOG_URL, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_CATALOG_URL
        set(value) {
            preferences.edit().putString(KEY_CATALOG_URL, value.trim()).apply()
            dirty = true
        }

    var userItems: List<CatalogItem>
        get() {
            val text = preferences.getString(KEY_USER_ITEMS, null) ?: return emptyList()
            return try {
                json.decodeFromString(ListSerializer(CatalogItem.serializer()), text)
            } catch (e: Exception) {
                emptyList()
            }
        }
        set(value) {
            preferences.edit()
                .putString(KEY_USER_ITEMS, json.encodeToString(ListSerializer(CatalogItem.serializer()), value))
                .apply()
            dirty = true
        }

    /** Returns false if the entry was already in the collection. */
    fun addUserItem(item: CatalogItem): Boolean {
        val current = userItems
        if (current.any { it.key() == item.key() }) return false
        userItems = current + item
        // If it was hidden earlier, show it again
        hiddenItems = hiddenItems - item.key()
        return true
    }

    fun removeUserItem(key: String) {
        userItems = userItems.filter { it.key() != key }
    }

    fun setUserItemTitle(key: String, title: String) {
        userItems = userItems.map { if (it.key() == key) it.copy(title = title) else it }
    }

    fun export(): String {
        return convertSharedPreferencesToJson(preferences)
    }

    fun import(prefs: String): Boolean {
        try {
            importPreferencesFromJson(preferences, prefs)
        } catch (e: Exception) {
            Log.e("import", "Error importing preferences", e)
            return false
        }
        return true
    }

    private fun convertSharedPreferencesToJson(sharedPreferences: SharedPreferences): String {
        val prefsJsonObject = buildJsonObject {
            sharedPreferences.all.forEach { (key, value) ->
                when (value) {
                    is Int -> put(key, JsonPrimitive(value))
                    is Long -> put(key, JsonPrimitive(value))
                    is Float -> put(key, JsonPrimitive(value))
                    is Boolean -> put(key, JsonPrimitive(value))
                    is String -> put(key, JsonPrimitive(value))
                    is Set<*> -> if (value.all { it is String }) {
                        put(key, JsonArray(value.map { JsonPrimitive(it as String) }))
                    } else {
                        throw IllegalArgumentException("Unsupported set type")
                    }
                    else -> throw IllegalArgumentException("Unsupported preference type ${value?.javaClass} for key $key")
                }
            }
        }
        return prefsJsonObject.toString()
    }

    private fun importPreferencesFromJson(sharedPreferences: SharedPreferences, jsonString: String) {
        val jsonElement = json.parseToJsonElement(jsonString)

        if (jsonElement is JsonObject) {
            val editor = sharedPreferences.edit()
            jsonElement.forEach { (key, value) ->
                when (value) {
                    is JsonPrimitive -> {
                        when {
                            value.isString -> editor.putString(key, value.content)
                            value.booleanOrNull != null -> editor.putBoolean(key, value.boolean)
                            value.intOrNull != null -> editor.putInt(key, value.int)
                            value.floatOrNull != null -> editor.putFloat(key, value.float)
                            value.longOrNull != null -> editor.putLong(key, value.long)
                        }
                    }

                    is JsonArray if value.all { it is JsonPrimitive && it.isString } -> {
                        val set = value.mapTo(mutableSetOf()) { it.jsonPrimitive.content }
                        editor.putStringSet(key, set)
                    }

                    else -> throw IllegalArgumentException("Unsupported JSON element type for key $key")
                }
            }
            editor.apply()
        } else {
            throw IllegalArgumentException("Expected JSON object for preferences import")
        }
    }
}