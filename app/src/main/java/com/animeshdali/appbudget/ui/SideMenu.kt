// The menu that slides in from the side: the switches that are set once, and what the app is.
// Input  is how the switches stand and the app's version.
// Output is a switch being changed. Nothing here saves anything or decides what is allowed.
//
// Usage: called from BudgetScreen.kt, as the drawer beside the page
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R

// Function that draws the menu.
// Variables:
// limitsOn says whether anything is being blocked, and mayChange whether that can be changed
//   just now. A lock keeps it on.
// lockedUntil is when the lock ends, written out, or null when there is none.
// onLimits turns the limits on or off, and onBattery opens the phone's battery settings.
// soundsOn says whether the app makes a noise, and onSounds changes it.
// asks says whether the app asks where the saved time went as it opens, and onAsks changes it.
// onCustomise opens the choice of graphs and activities.
// kept says where the progress file is, written out, onPlace asks where to keep it, or is null
//   when the app finds a place by itself, and onRestore puts one back.
// version is the app's version number, or null when the phone will not say.
@Composable
internal fun SideMenu(
    limitsOn: Boolean,
    mayChange: Boolean,
    lockedUntil: String?,
    onLimits: (Boolean) -> Unit,
    onBattery: () -> Unit,
    soundsOn: Boolean,
    onSounds: (Boolean) -> Unit,
    asks: Boolean,
    onAsks: (Boolean) -> Unit,
    onCustomise: () -> Unit,
    kept: String,
    onPlace: (() -> Unit)?,
    onRestore: () -> Unit,
    version: String?,
) {
    ModalDrawerSheet(
        modifier = Modifier.widthIn(max = 320.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            // It scrolls, so nothing is lost on a short screen or with large text.
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // ---- The switches ------------------------------------------------------------
            SwitchRow(
                label = stringResource(R.string.section_limits),
                note = when {
                    limitsOn && lockedUntil != null -> stringResource(R.string.lock_until, lockedUntil)
                    limitsOn -> stringResource(R.string.limits_running)
                    else -> stringResource(R.string.limits_off)
                },
                on = limitsOn,
                enabled = mayChange,
                onChange = onLimits,
            )
            // Advice, not a permission. The limits work without it, but on several makes of
            // phone Android stops the app in the background unless it is exempt.
            if (limitsOn) {
                Column {
                    Text(
                        stringResource(R.string.perm_battery_why),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onBattery, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.perm_battery_open))
                    }
                }
            }
            SwitchRow(
                label = stringResource(R.string.sounds),
                note = stringResource(R.string.sounds_note),
                on = soundsOn,
                enabled = true,
                onChange = onSounds,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ---- Time saved ----------------------------------------------------------------
            SwitchRow(
                label = stringResource(R.string.asks),
                note = stringResource(R.string.asks_note),
                on = asks,
                enabled = true,
                onChange = onAsks,
            )
            LinkRow(stringResource(R.string.customise_title), stringResource(R.string.customise_note), onCustomise)
            if (onPlace != null) {
                LinkRow(stringResource(R.string.progress_place), stringResource(R.string.progress_place_note), onPlace)
            }
            LinkRow(stringResource(R.string.restore_menu), kept, onRestore)

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ---- About -------------------------------------------------------------------
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.about),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.about_what), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.about_private),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.about_by), style = MaterialTheme.typography.titleMedium)
                if (version != null) {
                    Text(
                        stringResource(R.string.about_version, version),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// Function that draws a line that opens something, with its name and a line under it.
@Composable
private fun LinkRow(label: String, note: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            note,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// Function that draws one switch with its name and a line under it. The whole row is the
// switch, so there is plenty to aim at.
// Variables:
// label is its name, and note the line under it.
// on is how it stands, enabled whether it can be changed, and onChange changes it.
@Composable
private fun SwitchRow(label: String, note: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}
