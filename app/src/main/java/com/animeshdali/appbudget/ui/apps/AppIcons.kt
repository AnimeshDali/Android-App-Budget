// Fetches an app's own launcher icon and keeps it.
// Input  is a package name.
// Output is the icon as something Compose can draw, or null while it is still being read.
//
// Icons are read one at a time, as each tile comes into view, and never on the main thread.
// Reading two hundred of them at once is what makes an app list stutter the first time it
// is opened.
//
// Usage: from Compose
//   val icon = rememberAppIcon("com.instagram.android")
package com.animeshdali.appbudget.ui.apps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

// The side of the bitmap an icon is drawn into, in pixels. Tiles show it at 48dp, so this
// is large enough for the densest phone and small enough that two hundred of them fit in
// memory without thinking about it.
private const val ICON_PIXELS = 144

// One copy per package, shared by every tile that asks for it. An app's icon does not
// change while the screen is open, so reading it twice is wasted work.
private val cache = ConcurrentHashMap<String, ImageBitmap>()

// Function that reads one app's icon, off the main thread, and remembers it.
// Variables:
// packageName names the app.
// Returns the icon, or null until it has been read. A caller draws a placeholder meanwhile.
@Composable
internal fun rememberAppIcon(packageName: String): ImageBitmap? {
    val context = LocalContext.current
    var icon by remember(packageName) { mutableStateOf(cache[packageName]) }

    LaunchedEffect(packageName) {
        if (icon != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { load(context, packageName) }
        if (loaded != null) {
            cache[packageName] = loaded
            icon = loaded
        }
    }
    return icon
}

// Function that asks Android for an app's icon and turns it into a bitmap.
// Variables:
// context is any context.
// packageName names the app.
// Returns the icon, or null when the app has gone since the list was taken.
private fun load(context: Context, packageName: String): ImageBitmap? {
    val drawable: Drawable = try {
        context.packageManager.getApplicationIcon(packageName)
    } catch (e: Exception) {
        // The app was uninstalled between listing it and drawing it. A missing icon is not
        // worth a crash, and the tile already shows the app's name.
        return null
    }

    // A plain bitmap icon can be used as it is. Everything else, adaptive icons included,
    // has to be drawn into one.
    if (drawable is BitmapDrawable) {
        drawable.bitmap?.let { return it.asImageBitmap() }
    }

    val side = ICON_PIXELS
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, side, side)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}
