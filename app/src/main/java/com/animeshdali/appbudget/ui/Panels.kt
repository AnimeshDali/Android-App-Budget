// The page's big buttons and what they open: the lock, the hours, and the blocked apps.
// Input  is the settings as they stand.
// Output is what was chosen. Nothing here saves anything or decides whether it is allowed.
//
// Usage: called from BudgetScreen.kt
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.ui.apps.AppWheel
import com.animeshdali.appbudget.ui.apps.rememberAppIcon
import java.util.concurrent.TimeUnit

// The most app icons shown on the button. More than this and they stop being readable.
private const val MOST_ICONS = 5

// One length a lock can run. label is what its button says and span how long it is, in
// milliseconds, or below zero for the rest of today.
internal enum class LockLength(val label: Int, val span: Long) {
    TODAY(R.string.lock_today, -1L),
    DAY(R.string.lock_24h, TimeUnit.HOURS.toMillis(24)),
    WEEK(R.string.lock_7d, TimeUnit.DAYS.toMillis(7)),
    MONTH(R.string.lock_30d, TimeUnit.DAYS.toMillis(30)),
}

// Function that draws the lock: a button to press, or, once locked, the same button held down
// with the date on it.
// Variables:
// until is when the lock ends, written out, or null when there is none.
// onClick asks how long to lock for.
@Composable
internal fun LockButton(until: String?, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        InkButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            paint = InkPaint.Orange,
            press = InkPress.FIRM,
            enabled = until == null,
        ) {
            Row(
                modifier = Modifier.heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(28.dp))
                if (until == null) {
                    Text(stringResource(R.string.lock_action), style = MaterialTheme.typography.displaySmall)
                } else {
                    Text(stringResource(R.string.lock_until, until), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (until != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.lock_explain),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// Function that asks how long to lock for.
// Variables:
// endOf says when a lock of a given length would end, written out.
// onLock starts a lock of the chosen length.
// onDismiss closes the question without locking.
// first is the length already chosen when it opens, which is none except in a picture of it.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockPanel(
    endOf: (Long) -> String,
    onLock: (Long) -> Unit,
    onDismiss: () -> Unit,
    first: LockLength? = null,
) {
    var chosen by remember { mutableStateOf(first) }
    Panel(title = stringResource(R.string.lock_how_long)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 2,
        ) {
            for (length in LockLength.entries) {
                InkButton(
                    onClick = { chosen = length },
                    modifier = Modifier.weight(1f).semantics { selected = chosen == length },
                    paint = if (chosen == length) InkPaint.Orange else InkPaint.Teal,
                    settle = false,
                ) {
                    Text(
                        stringResource(length.label),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        // What is about to happen, with the date it ends, before the button that does it.
        Text(
            chosen?.let { stringResource(R.string.lock_until, endOf(it.span)) } ?: stringResource(R.string.lock_choose),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.lock_warning),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        InkButton(
            onClick = { chosen?.let { onLock(it.span) } },
            modifier = Modifier.fillMaxWidth(),
            paint = InkPaint.Orange,
            press = InkPress.FIRM,
            enabled = chosen != null,
        ) { Text(stringResource(R.string.lock_action), style = MaterialTheme.typography.headlineMedium) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

// Function that draws the hours the limits cover: two times, side by side in the middle.
// Variables:
// start and end are the two times, written out.
// onPickStart and onPickEnd change them.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClockButtons(start: String, end: String, onPickStart: () -> Unit, onPickEnd: () -> Unit) {
    // With no heading on the page, a screen reader still has to say which is which.
    val startSaid = stringResource(R.string.window_start_said, start)
    val endSaid = stringResource(R.string.window_end_said, end)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        InkButton(onClick = onPickStart, modifier = Modifier.semantics { contentDescription = startSaid }) {
            Text(start, style = MaterialTheme.typography.displaySmall, maxLines = 1)
        }
        Text(
            stringResource(R.string.window_to),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        InkButton(onClick = onPickEnd, modifier = Modifier.semantics { contentDescription = endSaid }) {
            Text(end, style = MaterialTheme.typography.displaySmall, maxLines = 1)
        }
    }
}

// Function that draws the button that opens the blocked apps, with their icons on it.
// Variables:
// chosen is the apps that are blocked, by package name.
// onClick opens the list.
// icon finds an app's picture, so that a test can hand in its own.
@Composable
internal fun BlockedAppsButton(
    chosen: List<String>,
    onClick: () -> Unit,
    icon: @Composable (String) -> ImageBitmap? = { rememberAppIcon(it) },
) {
    InkButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.blocked_apps), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(10.dp))
            if (chosen.isEmpty()) {
                Text(stringResource(R.string.blocked_apps_none), style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (name in chosen.take(MOST_ICONS)) {
                        val picture = icon(name)
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))) {
                            if (picture != null) {
                                Image(picture, contentDescription = null, modifier = Modifier.size(36.dp))
                            }
                        }
                    }
                    if (chosen.size > MOST_ICONS) {
                        Text("+${chosen.size - MOST_ICONS}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

// Function that shows every app, to be searched, turned through and chosen from.
// Variables:
// apps is every app that could be blocked.
// chosen is the ones that are, and kept the ones among them that may not be let go.
// onToggle adds or removes one.
// onDone closes the list.
// icon finds an app's picture, so that a test can hand in its own.
@Composable
internal fun BlockedAppsPanel(
    apps: List<InstalledApp>,
    chosen: Set<String>,
    kept: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onDone: () -> Unit,
    icon: @Composable (String) -> ImageBitmap? = { rememberAppIcon(it) },
) {
    var query by remember { mutableStateOf("") }
    // The chosen ones first, as they were when this opened. Sorting again on every tap would
    // whisk an app away from under the finger that chose it.
    val ordered = remember(apps) {
        apps.sortedWith(
            compareByDescending<InstalledApp> { it.packageName in chosen }.thenBy { it.label.lowercase() },
        )
    }
    Panel(title = stringResource(R.string.blocked_apps)) {
        AppWheel(
            apps = ordered,
            selected = chosen,
            // While locked an app may be added but not taken off, so the test is per app.
            enabled = { app -> app.packageName !in kept },
            query = query,
            onQueryChange = { query = it },
            onToggle = onToggle,
            icon = icon,
        )
        Spacer(Modifier.height(20.dp))
        InkButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
        }
    }
}

// Function that draws the sheet a question is asked on.
// Variables:
// title is the question.
// content is what is under it, down the middle.
@Composable
private fun Panel(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
        Column(
            // On a short screen, or with large text, it scrolls rather than losing its button.
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}
