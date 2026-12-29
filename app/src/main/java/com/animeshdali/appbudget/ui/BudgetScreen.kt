// The app's screen: what is left, what the limits are, and the lock over them.
// Input  is the settings store and callbacks into Android for permissions and the service.
// Output is saved settings and a started or stopped service.
// Every save runs through SettingsGuard. Nothing here decides what the lock allows.
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.usage.BudgetSettings
import com.animeshdali.appbudget.usage.BudgetStatus
import com.animeshdali.appbudget.usage.BudgetStatusReader
import com.animeshdali.appbudget.usage.SettingsGuard
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

// How often the screen refreshes its figures while it is open.
private const val REFRESH_MILLIS = 3_000L

// The lock lengths the user may choose from, as labels and millisecond spans.
private val LOCK_CHOICES = listOf(
    "Rest of today" to -1L,          // handled as "until midnight" below
    "24 hours" to TimeUnit.HOURS.toMillis(24),
    "7 days" to TimeUnit.DAYS.toMillis(7),
    "30 days" to TimeUnit.DAYS.toMillis(30),
)

@Composable
fun BudgetScreen(
    prefs: Prefs,
    hasUsageAccess: () -> Boolean,
    hasOverlayPermission: () -> Boolean,
    onOpenUsageAccessSettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
) {
    val context = LocalContext.current

    // The saved settings, and the edited copy the user is working on.
    var committed by remember { mutableStateOf(prefs.loadSettings()) }
    var draft by remember { mutableStateOf(committed) }
    var status by remember { mutableStateOf<BudgetStatus?>(null) }
    var refusals by remember { mutableStateOf<List<String>>(emptyList()) }
    var serviceOn by remember { mutableStateOf(prefs.isServiceWanted()) }
    var usageAccess by remember { mutableStateOf(false) }
    var overlayAccess by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    val apps = remember { InstalledApps.list(context) }

    // Refresh the figures and the permission state while the screen is open. writeLedger is
    // left false, so opening the app never changes the record.
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            usageAccess = hasUsageAccess()
            overlayAccess = hasOverlayPermission()
            committed = prefs.loadSettings()
            status = if (usageAccess) {
                BudgetStatusReader.read(context, prefs, nowMillis = now, writeLedger = false)
            } else {
                null
            }
            delay(REFRESH_MILLIS)
        }
    }

    val locked = committed.isLockedAt(now)

    Scaffold { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("App Budget", style = MaterialTheme.typography.headlineMedium)

            // ---- What is left -------------------------------------------------------
            SectionCard("Where you stand") {
                val s = status
                if (!usageAccess) {
                    Text("Grant usage access to see your figures.")
                } else if (s == null) {
                    Text("Measuring…")
                } else {
                    Text(
                        if (s.insideWindow) "Limits are on now"
                        else "Limits start at ${clock(s.settings.windowStartMinuteOfDay)}",
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Used today: ${duration(s.todayUsedMillis)}")
                    Text("Used this week: ${duration(s.weekUsedMillis)}")
                    s.decision.dailyRemainingMillis?.let {
                        Text("Left today: ${duration(it)}")
                    }
                    s.decision.weeklyRemainingMillis?.let {
                        Text("Left this week: ${duration(it)}")
                    }
                    if (s.daysWithNoRecord.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${s.daysWithNoRecord.size} day(s) this week have no record, so the " +
                                "weekly figure is at least this much rather than exactly this much.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            // ---- Permissions --------------------------------------------------------
            SectionCard("Permissions") {
                PermissionRow(
                    label = "Usage access",
                    granted = usageAccess,
                    note = "Lets the app see which app is on screen. Nothing works without it.",
                    onFix = onOpenUsageAccessSettings,
                )
                Spacer(Modifier.height(12.dp))
                PermissionRow(
                    label = "Draw over other apps",
                    granted = overlayAccess,
                    note = "Lets the app put the blocking panel over Instagram or Reddit.",
                    onFix = onOpenOverlaySettings,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Some phones kill background services. If blocking stops working, exempt " +
                        "this app from battery optimisation.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = onOpenBatterySettings) { Text("Battery settings") }
            }

            // ---- On or off ----------------------------------------------------------
            SectionCard("Limits") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Whether the limits may be switched off is SettingsGuard's rule, asked
                    // rather than repeated, so the screen and the guard cannot drift apart.
                    val mayStop = SettingsGuard.mayStopService(committed, now)
                    Switch(
                        checked = serviceOn,
                        // Switching them on is always allowed; switching them off may not be.
                        enabled = mayStop || !serviceOn,
                        onCheckedChange = { wanted ->
                            if (wanted || mayStop) {
                                serviceOn = wanted
                                prefs.setServiceWanted(wanted)
                                if (wanted) onStartService() else onStopService()
                            }
                        },
                    )
                    Text(
                        if (serviceOn) "  Running" else "  Off",
                        fontWeight = FontWeight.Medium,
                    )
                }
                if (locked && serviceOn) {
                    Text(
                        "Locked on until ${stamp(committed.lockedUntilMillis)}.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // ---- The budgets --------------------------------------------------------
            SectionCard("Daily limit, inside the window") {
                MinutesStepper(
                    valueMillis = draft.dailyBudgetMillis,
                    onChange = { draft = draft.copy(dailyBudgetMillis = it) },
                )
            }

            SectionCard("Weekly limit, inside the window") {
                MinutesStepper(
                    valueMillis = draft.weeklyBudgetMillis,
                    onChange = { draft = draft.copy(weeklyBudgetMillis = it) },
                    stepMinutes = 30,
                )
            }

            SectionCard("When the limits apply") {
                Text("From ${clock(draft.windowStartMinuteOfDay)} to ${clock(draft.windowEndMinuteOfDay)}")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        draft = draft.copyWindowStart(draft.windowStartMinuteOfDay - 60)
                    }) { Text("Start earlier") }
                    OutlinedButton(onClick = {
                        draft = draft.copyWindowStart(draft.windowStartMinuteOfDay + 60)
                    }) { Text("Start later") }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Use outside this window is neither counted nor blocked.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            // ---- Which apps ---------------------------------------------------------
            SectionCard("Apps to limit") {
                Text(
                    "${draft.watchedPackages.size} selected",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                // The watched ones first, so a long list does not hide what is already set.
                val ordered = apps.sortedWith(
                    compareByDescending<InstalledApp> { it.packageName in draft.watchedPackages }
                        .thenBy { it.label.lowercase() },
                )
                for (app in ordered.take(APP_LIST_LIMIT)) {
                    val checked = app.packageName in draft.watchedPackages
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            // While locked an app may be added but not taken off.
                            enabled = !(locked && checked),
                            onCheckedChange = { want ->
                                draft = if (want) {
                                    draft.copy(watchedPackages = draft.watchedPackages + app.packageName)
                                } else {
                                    draft.copy(watchedPackages = draft.watchedPackages - app.packageName)
                                }
                            },
                        )
                        Text(app.label)
                    }
                }
                if (ordered.size > APP_LIST_LIMIT) {
                    Text(
                        "Showing the first $APP_LIST_LIMIT of ${ordered.size} apps.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // ---- Saving -------------------------------------------------------------
            SectionCard("Save") {
                if (refusals.isNotEmpty()) {
                    for (line in refusals) {
                        Text("· $line", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val verdict = SettingsGuard.check(committed, draft, System.currentTimeMillis())
                        if (verdict.allowed) {
                            prefs.saveSettings(draft)
                            committed = draft
                            refusals = emptyList()
                        } else {
                            refusals = verdict.refusals
                        }
                    }) { Text("Save") }
                    OutlinedButton(onClick = {
                        draft = committed
                        refusals = emptyList()
                    }) { Text("Undo changes") }
                }
            }

            // ---- The lock -----------------------------------------------------------
            SectionCard("Lock these settings") {
                if (locked) {
                    Text(
                        "Locked until ${stamp(committed.lockedUntilMillis)}.",
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Until then you can make the limits stricter but not looser. There is no " +
                            "way to end the lock early from inside the app.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Being honest with you: uninstalling the app or clearing its data would " +
                            "still clear it. Android gives no app the power to stop that.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text("Save your settings first, then lock them for a stretch of time.")
                    Spacer(Modifier.height(8.dp))
                    for ((label, span) in LOCK_CHOICES) {
                        OutlinedButton(
                            onClick = {
                                val until = if (span < 0) endOfToday(now) else now + span
                                val proposed = committed.copy(lockedUntilMillis = until)
                                val verdict = SettingsGuard.check(committed, proposed, now)
                                if (verdict.allowed) {
                                    prefs.saveSettings(proposed)
                                    committed = proposed
                                    draft = proposed
                                    refusals = emptyList()
                                    // A lock with the limits off would do nothing, so turn them on.
                                    if (!serviceOn) {
                                        serviceOn = true
                                        prefs.setServiceWanted(true)
                                        onStartService()
                                    }
                                } else {
                                    refusals = verdict.refusals
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Lock for: $label") }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private const val APP_LIST_LIMIT = 60

// Function that changes the window's start while keeping it inside the day and before the end.
// Variables:
// minute is the wanted start, in minutes from midnight.
// Returns the settings with the start changed, or unchanged when the value is out of range.
private fun BudgetSettings.copyWindowStart(minute: Int): BudgetSettings {
    if (minute < 0 || minute >= windowEndMinuteOfDay) return this
    return copy(windowStartMinuteOfDay = minute)
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Divider()
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, note: String, onFix: () -> Unit) {
    Column {
        Text(
            if (granted) "$label — granted" else "$label — not granted",
            fontWeight = FontWeight.Medium,
        )
        Text(note, style = MaterialTheme.typography.bodySmall)
        if (!granted) {
            OutlinedButton(onClick = onFix) { Text("Grant") }
        }
    }
}

// A stepper for a budget in minutes, with "no limit" as the value below zero.
@Composable
private fun MinutesStepper(valueMillis: Long, onChange: (Long) -> Unit, stepMinutes: Int = 5) {
    val minutes = if (valueMillis < 0) -1L else TimeUnit.MILLISECONDS.toMinutes(valueMillis)
    Column {
        Text(if (minutes < 0) "No limit" else "$minutes min", fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val next = maxOf(0L, minutes) - stepMinutes
                onChange(if (next < 0) 0L else TimeUnit.MINUTES.toMillis(next))
            }) { Text("−$stepMinutes") }
            OutlinedButton(onClick = {
                val next = maxOf(0L, minutes) + stepMinutes
                onChange(TimeUnit.MINUTES.toMillis(next))
            }) { Text("+$stepMinutes") }
            OutlinedButton(onClick = { onChange(-1L) }) { Text("No limit") }
        }
    }
}

// Function that turns milliseconds into a short readable duration.
private fun duration(millis: Long): String {
    val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(maxOf(0L, millis))
    return if (totalMinutes < 60) {
        "$totalMinutes min"
    } else {
        String.format("%d h %02d min", totalMinutes / 60, totalMinutes % 60)
    }
}

// Function that writes a minute-of-day as a clock time.
private fun clock(minuteOfDay: Int): String =
    String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

// Function that writes a moment as a readable date and time.
private fun stamp(millis: Long): String {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = millis }
    return String.format(
        "%04d-%02d-%02d %02d:%02d",
        cal.get(java.util.Calendar.YEAR),
        cal.get(java.util.Calendar.MONTH) + 1,
        cal.get(java.util.Calendar.DAY_OF_MONTH),
        cal.get(java.util.Calendar.HOUR_OF_DAY),
        cal.get(java.util.Calendar.MINUTE),
    )
}

// Function that gives the last millisecond of today, for the "rest of today" lock.
private fun endOfToday(nowMillis: Long): Long {
    val cal = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(java.util.Calendar.HOUR_OF_DAY, 23)
        set(java.util.Calendar.MINUTE, 59)
        set(java.util.Calendar.SECOND, 59)
        set(java.util.Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}
