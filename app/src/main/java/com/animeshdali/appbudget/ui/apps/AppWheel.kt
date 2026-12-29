// Picks the apps to limit, as a wheel turned left and right rather than a list scrolled down.
// Input  is the apps on the phone, which of them are already watched, and a search box.
// Output is a call back each time one is turned on or off.
//
// A list of two hundred apps read alphabetically is ten rows at a time and a long way to
// Reddit. The wheel shows the same apps by their own icons, which is how anyone recognises
// an app, and the search box above it is what actually finds one. The wheel is for
// browsing; the box is for arriving.
//
// Each tile is turned about its vertical axis by how far it sits from the middle, so the
// strip reads as a wheel being turned rather than as a row laid on its side. The turn is a
// real perspective transform: the far edge of a tile is genuinely shorter than its near
// edge. The arithmetic is in WheelGeometry, and is tested there.
//
// Usage: from Compose
//   AppWheel(apps = apps, selected = watched, enabled = !locked, query = query,
//            onQueryChange = { query = it }, onToggle = { pkg, on -> ... })
package com.animeshdali.appbudget.ui.apps

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.ui.InstalledApp
import androidx.compose.ui.res.stringResource

// One tile's footprint. The icon is 48dp, the Material size for an app icon, and the rest
// is the name under it and the room a tile needs to turn in without clipping its neighbour.
private val TILE_WIDTH = 88.dp
private val TILE_HEIGHT = 112.dp
private val ICON_BOX = 60.dp
private val ICON_SIZE = 48.dp

// How strong the perspective on a turned tile is. Compose's own default is 8 times the
// density, which at fifty degrees bows the tiles enough to look like a fisheye.
private const val CAMERA_DISTANCE = 14f

// Function that draws the search box, the wheel, and the name of whatever is in the middle.
// Variables:
// apps are every app that could be watched, already in the order they should appear.
// selected is the set of package names currently watched.
// enabled reports, for one app, whether it may be turned on or off at the moment. The
//   lock allows an app to be added but not taken away, so this is asked app by app rather
//   than being one flag for the whole wheel.
// query is what has been typed in the search box.
// onQueryChange is called as it is typed.
// onToggle is called with a package name and whether it should now be watched.
// icon reads an app's own icon. It is a parameter so a test can draw the wheel without a
//   phone to read icons from.
// modifier is the usual.
@Composable
internal fun AppWheel(
    apps: List<InstalledApp>,
    selected: Set<String>,
    enabled: (InstalledApp) -> Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (String) -> ImageBitmap? = { rememberAppIcon(it) },
) {
    val shown = remember(apps, query) { filter(apps, query) }
    val listState = rememberLazyListState()

    Column(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(stringResource(R.string.apps_search)) },
            leadingIcon = {
                Icon(Icons.Outlined.Search, contentDescription = null)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Outlined.Clear,
                            contentDescription = stringResource(R.string.apps_search_clear),
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            shape = MaterialTheme.shapes.small,
        )

        Spacer(Modifier.height(16.dp))

        if (shown.isEmpty()) {
            Text(
                stringResource(R.string.apps_none_found, query),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            return@Column
        }

        // The padding either side is half the strip less half a tile, worked out from the
        // measured width rather than guessed, so the first and the last app can be turned
        // to the middle like any other instead of stopping short of it. A fixed value
        // leaves the first app off to one side by an amount that depends on the phone.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val edge = ((maxWidth - TILE_WIDTH) / 2).coerceAtLeast(0.dp)
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth().height(TILE_HEIGHT),
                contentPadding = PaddingValues(horizontal = edge),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                flingBehavior = rememberSnapFlingBehavior(listState),
            ) {
                itemsIndexed(shown, key = { _, app -> app.packageName }) { index, app ->
                    AppTile(
                        app = app,
                        checked = app.packageName in selected,
                        enabled = enabled(app),
                        onToggle = { on -> onToggle(app.packageName, on) },
                        icon = icon,
                        placeInWheel = {
                            val info = listState.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.index == index }
                            if (item == null) {
                                WheelGeometry.tile(0f, 0f, 0f)
                            } else {
                                WheelGeometry.tile(
                                    tileCentrePx = item.offset + item.size / 2f,
                                    viewportCentrePx =
                                        (info.viewportStartOffset + info.viewportEndOffset) / 2f,
                                    viewportWidthPx =
                                        (info.viewportEndOffset - info.viewportStartOffset).toFloat(),
                                )
                            }
                        },
                        )
                    }
                }
        }
    }
}

// Function that draws one app on the wheel.
// Variables:
// app is the app.
// checked says whether it is watched.
// enabled is false when the lock forbids changing it.
// onToggle is called with the wanted state.
// icon reads the app's own icon.
// placeInWheel reports where this tile sits, read at draw time so that turning the wheel
//   redraws the tiles without rebuilding them.
@Composable
private fun AppTile(
    app: InstalledApp,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    icon: @Composable (String) -> ImageBitmap?,
    placeInWheel: () -> WheelTile,
) {
    val bitmap = icon(app.packageName)

    Column(
        modifier = Modifier
            .width(TILE_WIDTH)
            .height(TILE_HEIGHT)
            .graphicsLayer {
                val place = placeInWheel()
                rotationY = place.rotationY
                scaleX = place.scale
                scaleY = place.scale
                alpha = place.alpha
                cameraDistance = CAMERA_DISTANCE * density
            }
            .clip(MaterialTheme.shapes.medium)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onToggle,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(ICON_BOX)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    width = if (checked) 2.dp else 1.dp,
                    color = if (checked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = MaterialTheme.shapes.medium,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    // The name is printed under the icon, so a screen reader that also read
                    // the icon would say every app twice.
                    contentDescription = null,
                    modifier = Modifier.size(ICON_SIZE),
                )
            } else {
                // While the icon is still being read, and for an app that has none, the
                // app's initial stands in. It is never blank.
                Text(
                    app.label.take(1).uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (checked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            app.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (checked) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Function that narrows the apps to those whose name contains what was typed.
// Variables:
// apps are all of them.
// query is what was typed; blank means all of them.
// Returns the apps to show, in the order they were given.
internal fun filter(apps: List<InstalledApp>, query: String): List<InstalledApp> {
    val needle = query.trim()
    if (needle.isEmpty()) return apps
    return apps.filter { it.label.contains(needle, ignoreCase = true) }
}
