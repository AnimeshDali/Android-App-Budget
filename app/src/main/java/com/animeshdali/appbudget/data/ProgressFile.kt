// Keeps a copy of the saved time in a file that outlives the app, and reads one back.
// Input  is the text to keep, or the file the person picked.
// Output is a file in Downloads, or its text.
//
// Installing a new version over the old keeps everything anyway. This is for when the app has
// been uninstalled, which takes its own storage with it. Files in Downloads stay, but Android
// no longer counts them as the app's, so a fresh install has to be shown the file by hand.
//
// Usage: called from BudgetScreen.kt, away from the main thread
package com.animeshdali.appbudget.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException

object ProgressFile {

    const val NAME = "danfe-watch-progress.txt"
    const val TYPE = "text/plain"
    private const val FOLDER = "Danfe Watch"

    // Years of days come to a few hundred kilobytes. Anything past this is some other file.
    private const val MOST_BYTES = 4_000_000

    // Whether the phone lets the app put a file in Downloads without being shown where.
    val findsItsOwnPlace: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    // Function that writes the file, making it if it is not there.
    // Variables:
    // text is all that goes in it.
    // Returns whether it was written.
    fun save(context: Context, prefs: Prefs, text: String): Boolean {
        val resolver = context.contentResolver
        prefs.progressFile()?.let { if (put(resolver, Uri.parse(it), text)) return true }
        if (!findsItsOwnPlace) return false

        // There is none yet, or the one there was has been deleted.
        val about = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
        }
        val made = try {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, about)
        } catch (e: RuntimeException) {
            // GUARD: phones report storage they cannot use in several ways, and none of them is a
            // reason for the app to stop.
            null
        } ?: return false
        if (!put(resolver, made, text)) return false
        prefs.setProgressFile(made.toString())
        return true
    }

    // Function that goes on using a file the person picked, so there is one and not two.
    fun keepUsing(context: Context, prefs: Prefs, file: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                file,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            prefs.setProgressFile(file.toString())
        } catch (e: SecurityException) {
            // It may be read but not written to. The next save makes another.
        }
    }

    // Function that reads a file the person picked.
    // Returns its text, or null when it cannot be read or is far too big to be one of these.
    fun read(context: Context, file: Uri): String? = try {
        context.contentResolver.openInputStream(file)?.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val part = ByteArray(16_384)
            while (out.size() <= MOST_BYTES) {
                val n = stream.read(part)
                if (n < 0) break
                out.write(part, 0, n)
            }
            if (out.size() > MOST_BYTES) null else out.toString("UTF-8")
        }
    } catch (e: IOException) {
        null
    } catch (e: SecurityException) {
        null
    }

    private fun put(resolver: ContentResolver, file: Uri, text: String): Boolean = try {
        // "wt" empties it first. Without that, a shorter text would leave the old one's tail.
        resolver.openOutputStream(file, "wt")?.use { it.write(text.toByteArray()) } != null
    } catch (e: IOException) {
        false
    } catch (e: RuntimeException) {
        // The file has gone, or the app is no longer allowed to touch it.
        false
    }
}
