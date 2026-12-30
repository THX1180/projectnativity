package tv.projectivy.plugin.wallpaperprovider.sample

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.GZIPInputStream

/** Hands the small prepared playlist files (see [PnHls]) to Projectivy's player. Read-only, nothing else. */
class PnHlsProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "application/vnd.apple.mpegurl"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val name = uri.lastPathSegment ?: throw FileNotFoundException("no name")
        if (!Regex("[A-Za-z0-9_]+\\.m3u8").matches(name)) throw FileNotFoundException(name)
        val file = File(File(context!!.cacheDir, "pnhls"), "$name.gz")
        if (!file.exists()) throw FileNotFoundException(name)
        // Stored compressed. Unpack to a temporary file and delete it once open: the player can still read it,
        // and the space is freed as soon as the player closes it.
        val temp = File.createTempFile("pnopen", ".m3u8", context!!.cacheDir)
        try {
            GZIPInputStream(file.inputStream()).use { input -> temp.outputStream().use { input.copyTo(it) } }
            return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            temp.delete()
        }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0
}
