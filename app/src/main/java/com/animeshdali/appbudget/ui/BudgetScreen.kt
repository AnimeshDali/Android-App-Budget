// The app's screen: what is left, what the limits are, and the lock over them.
// Input  is the settings store and callbacks into Android for permissions and the service.
// Output is saved settings and a started or stopped service.
// Every save runs through SettingsGuard. Nothing here decides what the lock allows.
//
// Laid out so the figure the user opened the app to see sits at the top, on its own
// surface, and everything that is set once sits below it on the plain background.
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.ui.apps.AppWheel
import com.animeshdali.appbudget.ui.motion.RoosterBackdrop
import com.animeshdali.appbudget.ui.motion.RoosterMood
import com.animeshdali.appbudget.ui.motion.RoosterStage
import com.animeshdali.appbudget.ui.motion.rememberRoosterScene
import com.animeshdali.appbudget.ui.motion.roosterTouch
import com.animeshdali.appbudget.usage.BudgetSettings
import com.animeshdali.appbudget.usage.BudgetStatus
import com.animeshdali.appbudget.usage.BudgetStatusReader
import com.animeshdali.appbudget.usage.SettingsGuard
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

// How often the screen refreshes its figures while it is open.
private const val REFRESH_MILLIS = 3_000L

// The furthest a slider goes, in minutes. Beyond these a limit is not really a limit.
private const val DAILY_MAX_MINUTES = 240f
private const val WEEKLY_MAX_MINUTES = 1_200f

// Minutes in a day. The window's end is stored as this when it runs to midnight, because
// a clock cannot say 24:00 and 00:00 would mean the start of the day instead of its end.
private const val MINUTES_IN_DAY = 24 * 60

// A lock at least this long asks before it starts. The short ones do not, because a lock
// that ends today is not worth a dialog.
private val CONFIRM_LOCK_ABOVE = TimeUnit.DAYS.toMillis(2)

// How much of the track past the largest budget means no limit, as a share of the range.
// Eight per cent is about a quarter of an inch on a phone: wide enough to reach on purpose,
// narrow enough not to be crossed by accident.
private const val NO_LIMIT_SHARE = 0.08f

// The slider's own measurements. The bar is thin enough to stay quiet under the figure,
// and the dot is the size Material used before it changed to a narrow bar.
private val TRACK_HEIGHT = 8.dp
private val THUMB_SIZE = 20.dp

// What a budget holds when there is no limit. Any negative value means the same thing to
// the policy; this is the one the screen writes.
private const val NO_LIMIT = -1L

// The spacing scale for this screen. Six values, every one a multiple of 4.
private val S1 = 4.dp
private val S2 = 8.dp
private val S3 = 16.dp
private val S4 = 24.dp
private val S5 = 32.dp
private val S6 = 48.dp

// The bird's stage: how tall it is, and the most of the screen it may take up.
private val STAGE = 232.dp
private const val STAGE_SHARE = 0.27f

// The gauge, the one fixed-size graphic on the page. Both values are on the same
// four-step grid as the spacing above.
private val ARC = 72.dp
private val ARC_STROKE = 12.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    var committed by remember { mutableStateOf(prefs.loadSettings()) }
    var draft by remember { mutableStateOf(committed) }
    var status by remember { mutableStateOf<BudgetStatus?>(null) }
    var refusals by remember { mutableStateOf<List<String>>(emptyList()) }
    var serviceOn by remember { mutableStateOf(prefs.isServiceWanted()) }
    var usageAccess by remember { mutableStateOf(false) }
    var overlayAccess by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var appsExpanded by remember { mutableStateOf(false) }
    var appQuery by remember { mutableStateOf("") }

    // Which picker is open, and which lock length is waiting to be confirmed. A null means
    // nothing is open.
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var confirmingLock by remember { mutableStateOf<Pair<Int, Long>?>(null) }

    val apps = remember { InstalledApps.list(context) }

    // Function that starts a lock. Written once here because two paths reach it: a short
    // length straight from its chip, and a long one from the dialog that asks first. Two
    // copies of this would be two chances for them to drift apart.
    // Variables:
    // span is how long the lock runs, in milliseconds. Below zero means the rest of today.
    val applyLock: (Long) -> Unit = { span ->
        val until = if (span < 0) endOfToday(now) else now + span
        val proposed = committed.copy(lockedUntilMillis = until)
        val verdict = SettingsGuard.check(committed, proposed, now)
        if (verdict.allowed) {
            prefs.saveSettings(proposed)
            committed = proposed
            draft = proposed
            refusals = emptyList()
            // A lock with the limits off would do nothing.
            if (!serviceOn) {
                serviceOn = true
                prefs.setServiceWanted(true)
                onStartService()
            }
        } else {
            refusals = verdict.refusals
        }
    }

    val listState = rememberLazyListState()

    // The part of the screen that belongs to the bird, less of it on a short screen, and
    // where that leaves the page's first text while nothing has been scrolled.
    val stageHeight = minOf(STAGE, (LocalConfiguration.current.screenHeightDp * STAGE_SHARE).dp)
        .coerceAtLeast(S2 + S5)
    val restingEdge = with(LocalDensity.current) { stageHeight.toPx() }
    val margin = with(LocalDensity.current) { S3.toPx() }
    var squeaks by remember { mutableStateOf(prefs.birdSqueaks()) }
    val bird = rememberRoosterScene(squeaks = squeaks)

    // How far the screen has been scrolled, in pixels, counted as it happens. The backdrop
    // is the only thing that reads it, and it reads it outside composition, so scrolling
    // moves the bird without rebuilding the page in front of it.
    val scrolledPixels = remember { mutableFloatStateOf(0f) }
    val scrollLink = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                scrolledPixels.floatValue =
                    (scrolledPixels.floatValue - consumed.y).coerceAtLeast(0f)
                return Offset.Zero
            }
        }
    }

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
    val mayStop = SettingsGuard.mayStopService(committed, now)
    val dirty = draft != committed
    val permissionsMissing = !usageAccess || !overlayAccess

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.screen_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            // The one moving thing on the screen. It stands above the page, watches the page
            // come up over it, and ends up behind it.
            RoosterBackdrop(
                scene = bird,
                stage = { width, height ->
                    val edge = pageEdge(listState.layoutInfo, restingEdge)
                    RoosterStage(
                        width = width,
                        height = height,
                        stageHeight = restingEdge,
                        edge = edge,
                        scrolled = maxOf(scrolledPixels.floatValue, restingEdge - edge),
                    )
                },
                mood = moodFor(status, serviceOn),
                modifier = Modifier.matchParentSize(),
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollLink),
                contentPadding = PaddingValues(
                    start = S3, end = S3, top = S2, bottom = S6,
                ),
                verticalArrangement = Arrangement.spacedBy(S5),
            ) {
                // ---- The bird's stage, which holds nothing but the bird behind it ----------
                item {
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(stageHeight - S2 - S5)
                            // Touching it is a joke and not a control, so it is not announced
                            // to a screen reader. This element sits inside the page's margins
                            // and moves with it, so say where that puts it on the canvas.
                            .roosterTouch(bird) {
                                val info = listState.layoutInfo
                                val top = info.visibleItemsInfo.firstOrNull { it.index == 0 }?.offset ?: 0
                                Offset(margin, (top - info.viewportStartOffset).toFloat())
                            }
                            .clearAndSetSemantics { },
                    )
                }

                // ---- The moment ----------------------------------------------------------
                item { Moment(status = status, usageAccess = usageAccess) }

                // ---- Permissions, shown only when one is missing --------------------------
                if (permissionsMissing) {
                    item {
                        Section(stringResource(R.string.section_permissions)) {
                            if (!usageAccess) {
                                PermissionRow(
                                    icon = Icons.Outlined.Warning,
                                    label = stringResource(R.string.perm_usage),
                                    note = stringResource(R.string.perm_usage_why),
                                    onFix = onOpenUsageAccessSettings,
                                )
                            }
                            if (!overlayAccess) {
                                PermissionRow(
                                    icon = Icons.Outlined.Warning,
                                    label = stringResource(R.string.perm_overlay),
                                    note = stringResource(R.string.perm_overlay_why),
                                    onFix = onOpenOverlaySettings,
                                )
                            }
                        }
                    }
                }

                // ---- Limits ---------------------------------------------------------------
                item {
                    Section(stringResource(R.string.section_limits)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = S6),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(
                                        if (serviceOn) R.string.limits_running else R.string.limits_off,
                                    ),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (locked && serviceOn) {
                                    Text(
                                        stringResource(R.string.lock_until, stamp(committed.lockedUntilMillis)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = serviceOn,
                                // Switching on is always allowed; switching off may not be.
                                enabled = mayStop || !serviceOn,
                                onCheckedChange = { wanted ->
                                    if (wanted || mayStop) {
                                        serviceOn = wanted
                                        prefs.setServiceWanted(wanted)
                                        if (wanted) onStartService() else onStopService()
                                    }
                                },
                            )
                        }

                        // Advice, not a permission. The limits work without it, but on several
                        // makes of phone Android kills the service unless the app is exempt.
                        if (serviceOn) {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = S6),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.perm_battery_why),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onOpenBatterySettings) {
                                    Text(stringResource(R.string.perm_battery_open))
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(S3)) {
                            MinutesSlider(
                                label = stringResource(R.string.daily_limit),
                                valueMillis = draft.dailyBudgetMillis,
                                maxMinutes = DAILY_MAX_MINUTES,
                                onChange = { draft = draft.copy(dailyBudgetMillis = it) },
                            )
                            MinutesSlider(
                                label = stringResource(R.string.weekly_limit),
                                valueMillis = draft.weeklyBudgetMillis,
                                maxMinutes = WEEKLY_MAX_MINUTES,
                                onChange = { draft = draft.copy(weeklyBudgetMillis = it) },
                            )
                            // Said once for the pair. Under each slider it was the same
                            // sentence twice on one screen, which is the duplicate caption
                            // this control was rebuilt to be rid of.
                            Text(
                                stringResource(R.string.budget_no_limit_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }

                // ---- The window -----------------------------------------------------------
                item {
                    Section(stringResource(R.string.window)) {
                        WindowFields(
                            startMinuteOfDay = draft.windowStartMinuteOfDay,
                            endMinuteOfDay = draft.windowEndMinuteOfDay,
                            onPickStart = { pickingStart = true },
                            onPickEnd = { pickingEnd = true },
                        )
                        Text(
                            stringResource(R.string.window_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // ---- Apps ------------------------------------------------------------------
                item {
                    Section(stringResource(R.string.section_apps)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = S6)
                                .clip(MaterialTheme.shapes.medium)
                                .toggleable(value = appsExpanded, onValueChange = { appsExpanded = it })
                                .padding(horizontal = S1),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                pluralStringResource(
                                    R.plurals.apps_selected,
                                    draft.watchedPackages.size,
                                    draft.watchedPackages.size,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(if (appsExpanded) R.string.apps_hide else R.string.apps_show),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                if (appsExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }

                        if (appsExpanded) {
                            Spacer(Modifier.height(S2))
                            // The watched ones first, so a wheel two hundred tiles long does not
                            // hide what is already set.
                            val ordered = remember(apps, draft.watchedPackages) {
                                apps.sortedWith(
                                    compareByDescending<InstalledApp> {
                                        it.packageName in draft.watchedPackages
                                    }.thenBy { it.label.lowercase() },
                                )
                            }
                            AppWheel(
                                apps = ordered,
                                selected = draft.watchedPackages,
                                // While locked an app may be added but not taken off, so the
                                // test is per app rather than one flag for the whole wheel.
                                enabled = { app ->
                                    !(locked && app.packageName in draft.watchedPackages)
                                },
                                query = appQuery,
                                onQueryChange = { appQuery = it },
                                onToggle = { packageName, want ->
                                    draft = if (want) {
                                        draft.copy(
                                            watchedPackages = draft.watchedPackages + packageName,
                                        )
                                    } else {
                                        draft.copy(
                                            watchedPackages = draft.watchedPackages - packageName,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                // ---- Saving, shown only when there is something to save ---------------------
                if (dirty || refusals.isNotEmpty()) {
                    item {
                        Section(stringResource(R.string.unsaved)) {
                            for (line in refusals) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(24.dp),
                                    )
                                    Spacer(Modifier.size(S3))
                                    Text(
                                        line,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(S2))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(S2)) {
                                Button(
                                    onClick = {
                                        val verdict = SettingsGuard.check(committed, draft, System.currentTimeMillis())
                                        if (verdict.allowed) {
                                            prefs.saveSettings(draft)
                                            committed = draft
                                            refusals = emptyList()
                                        } else {
                                            refusals = verdict.refusals
                                        }
                                    },
                                ) { Text(stringResource(R.string.save)) }
                                TextButton(
                                    onClick = {
                                        draft = committed
                                        refusals = emptyList()
                                    },
                                ) { Text(stringResource(R.string.discard)) }
                            }
                        }
                    }
                }

                // ---- The lock ----------------------------------------------------------------
                item {
                    Section(stringResource(R.string.section_lock)) {
                        if (locked) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(Modifier.size(S3))
                                Text(
                                    stringResource(R.string.lock_until, stamp(committed.lockedUntilMillis)),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            Text(
                                stringResource(R.string.lock_explain),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                stringResource(R.string.lock_honest),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                stringResource(R.string.lock_prompt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(S2))
                            LockChips { labelRes, span ->
                                // A lock that ends today starts at once. A longer one
                                // asks first, because nothing shortens it afterwards.
                                if (span >= CONFIRM_LOCK_ABOVE) {
                                    confirmingLock = labelRes to span
                                } else {
                                    applyLock(span)
                                }
                            }
                        }
                    }
                }

                // ---- The bird --------------------------------------------------------------
                item {
                    Section(stringResource(R.string.section_bird)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = S6)
                                .toggleable(value = squeaks, role = Role.Switch) {
                                    squeaks = it
                                    prefs.setBirdSqueaks(it)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.bird_squeaks),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    stringResource(R.string.bird_squeaks_note),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            // The whole row is the switch, so this one only shows its state.
                            Switch(checked = squeaks, onCheckedChange = null)
                        }
                    }
                }
            }

            // The pickers and the confirmation sit beside the list rather than inside it,
            // so a dialog is never a row that can scroll away under its own keyboard.
            if (pickingStart) {
                TimeDialog(
                    title = stringResource(R.string.window_start_title),
                    minuteOfDay = draft.windowStartMinuteOfDay,
                    onDismiss = { pickingStart = false },
                    onPick = {
                        draft = draft.withWindowStart(it)
                        pickingStart = false
                    },
                )
            }
            if (pickingEnd) {
                TimeDialog(
                    title = stringResource(R.string.window_end_title),
                    // Midnight at the end of a window is stored as the whole day, which no
                    // clock can show, so the picker opens at 00:00 and reads 00:00 back as
                    // the end of the day rather than its start.
                    minuteOfDay = draft.windowEndMinuteOfDay % MINUTES_IN_DAY,
                    onDismiss = { pickingEnd = false },
                    onPick = { picked ->
                        draft = draft.withWindowEnd(
                            if (picked == 0) MINUTES_IN_DAY else picked,
                        )
                        pickingEnd = false
                    },
                )
            }
            confirmingLock?.let { (labelRes, span) ->
                AlertDialog(
                    onDismissRequest = { confirmingLock = null },
                    title = {
                        Text(
                            stringResource(
                                R.string.lock_confirm_title,
                                stringResource(labelRes),
                            ),
                        )
                    },
                    text = {
                        Text(
                            stringResource(R.string.lock_confirm_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmingLock = null
                                applyLock(span)
                            },
                        ) { Text(stringResource(R.string.lock_confirm_action)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmingLock = null }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------
// The moment
// ---------------------------------------------------------------------------------------

// Function that draws the one thing the user opened the app to see: how much time is left.
// It is the only surface on the screen and the only place the serif face appears.
// Variables:
// status is the current measurement, or null while it is being taken.
// usageAccess says whether the app may measure at all.
@Composable
internal fun Moment(status: BudgetStatus?, usageAccess: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(S4)) {
            when {
                !usageAccess -> {
                    Text(
                        stringResource(R.string.perm_usage),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        stringResource(R.string.perm_usage_why),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                status == null -> {
                    Text(
                        stringResource(R.string.measuring),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    val dailyLeft = status.decision.dailyRemainingMillis
                    val dailyTotal = status.settings.dailyBudgetMillis
                    val figure = heroFigure(dailyLeft)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The signature: a quarter-circle arc showing what is left of the
                        // day's allowance. It appears here and nowhere else in the app.
                        BudgetArc(
                            fractionLeft = when {
                                dailyLeft == null || dailyTotal <= 0L -> 1f
                                else -> (dailyLeft.toFloat() / dailyTotal.toFloat()).coerceIn(0f, 1f)
                            },
                            track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                            left = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.size(S4))
                        Column {
                            // The figure and its unit are two runs, not one string. At the
                            // largest font setting a single 72sp line of "1 h 56 min" wraps,
                            // and a wrapped hero is the one thing this layout cannot absorb.
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    figure.first,
                                    style = MaterialTheme.typography.displayLarge,
                                    maxLines = 1,
                                    color = if (dailyLeft != null && dailyLeft <= 0L) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                if (figure.second != 0) {
                                    Spacer(Modifier.size(S2))
                                    Text(
                                        stringResource(figure.second),
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = S3),
                                    )
                                }
                            }
                            Text(
                                when {
                                    dailyLeft == null -> stringResource(R.string.no_daily_limit)
                                    dailyLeft <= 0L -> stringResource(R.string.none_left_today)
                                    !status.insideWindow -> stringResource(
                                        R.string.limits_start_at,
                                        clock(status.settings.windowStartMinuteOfDay),
                                    )
                                    else -> stringResource(R.string.left_today)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(S4))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(S3))

                    Figure(stringResource(R.string.used_today), duration(status.todayUsedMillis))
                    Spacer(Modifier.height(S2))
                    Figure(stringResource(R.string.used_this_week), duration(status.weekUsedMillis))
                    status.decision.weeklyRemainingMillis?.let {
                        Spacer(Modifier.height(S2))
                        Figure(stringResource(R.string.left_this_week), duration(it))
                    }

                    // A day with no record makes the weekly figure a floor rather than an
                    // exact number, so say so rather than quietly reporting it as exact.
                    if (status.daysWithNoRecord.isNotEmpty()) {
                        Spacer(Modifier.height(S3))
                        Text(
                            pluralStringResource(
                                R.plurals.days_not_recorded,
                                status.daysWithNoRecord.size,
                                status.daysWithNoRecord.size,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

// Function that draws the budget arc, a quarter circle whose filled part is the time left.
//
// The filled arc is the accent and clears 4.5:1 against the surface. The track behind it is
// a hairline groove showing where a full allowance would reach, and is deliberately faint:
// it is decoration, not a graphical object the user has to make out, because the figure
// beside it states the same value in words. That is why the 3:1 floor is not applied to it.
// Variables:
// fractionLeft is how much of the allowance remains, from 0 to 1.
// track is the colour of the groove behind the arc.
// left is the colour of the remaining part.
@Composable
private fun BudgetArc(fractionLeft: Float, track: Color, left: Color) {
    Canvas(
        modifier = Modifier
            .size(ARC)
            // The figure beside it already states the time left, so a screen reader that
            // read this too would say everything twice.
            .clearAndSetSemantics { },
    ) {
        val stroke = ARC_STROKE.toPx()
        // The circle's centre sits at the bottom-right corner of the box, so the quarter
        // drawn here runs corner to corner and fills the square. Centring the circle in the
        // box instead would leave three quarters of it empty, which is what it looked like.
        val oval = Size(size.width * 2 - stroke, size.height * 2 - stroke)
        val topLeft = Offset(stroke / 2f, stroke / 2f)
        drawArc(
            color = track,
            startAngle = 180f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = topLeft,
            size = oval,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        if (fractionLeft > 0f) {
            drawArc(
                color = left,
                startAngle = 180f,
                sweepAngle = 90f * fractionLeft,
                useCenter = false,
                topLeft = topLeft,
                size = oval,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

// Function that splits a remaining time into the number to set large and the unit to set
// small beside it, so the hero is always one short line.
// Variables:
// millis is the time left, or null when no limit is set.
// Returns the number as text, and the string resource for its unit, or 0 for no unit.
private fun heroFigure(millis: Long?): Pair<String, Int> {
    if (millis == null) return "\u2014" to 0
    val minutes = TimeUnit.MILLISECONDS.toMinutes(maxOf(0L, millis))
    return if (minutes < 60) {
        minutes.toString() to R.string.unit_minutes
    } else {
        String.format("%d:%02d", minutes / 60, minutes % 60) to R.string.unit_hours
    }
}

// Function that draws one label-and-figure line inside the moment.
// Variables:
// label is the name of the figure.
// value is the figure itself.
@Composable
private fun Figure(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ---------------------------------------------------------------------------------------
// The quiet parts
// ---------------------------------------------------------------------------------------

// Function that draws a section: a tracked label on the plain background, then its rows.
// There is no card here on purpose. Ten identical cards in one scroll is a list wearing a
// costume, so only the moment gets a surface.
// Variables:
// title is the section's name.
// content is its rows.
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(S2)) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(S1))
        content()
    }
}

// Function that draws a missing permission and the way to grant it.
// Variables:
// icon marks the row.
// label names the permission.
// note says what it is for.
// onFix opens the Settings page that grants it.
@Composable
private fun PermissionRow(icon: ImageVector, label: String, note: String, onFix: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = S6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.size(S3))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onFix) { Text(stringResource(R.string.perm_grant)) }
    }
}

// Function that draws a budget as a slider, because a budget is a number in a range.
// The far end of the slider, one step past the largest budget, means no limit. Giving it a
// position rather than a separate button means one control holds every value the setting
// can take, and nothing has to be read twice.
// Variables:
// label names the budget.
// valueMillis is the current allowance; below zero means no limit.
// maxMinutes is the far end of the slider.
// onChange is called with the new allowance.
// The slider's thumb and track slots are still marked experimental in this version of
// Material. They are the only way to replace a track that renders as a broken control,
// so the opt-in is deliberate and scoped to this one composable.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MinutesSlider(
    label: String,
    valueMillis: Long,
    maxMinutes: Float,
    onChange: (Long) -> Unit,
) {
    val noLimit = valueMillis < 0

    // The track runs past the largest budget, and that last stretch is no limit. The extra
    // length is what keeps maxMinutes itself reachable as a real budget. It is a fraction
    // of the range rather than a fixed number of minutes, so the end zone is the same
    // width under the finger on both budgets. One step of five minutes would be a fifth of
    // a millimetre on the weekly track, which nobody could land on or avoid.
    val span = maxMinutes * (1f + NO_LIMIT_SHARE)
    val position = if (noLimit) {
        span
    } else {
        TimeUnit.MILLISECONDS.toMinutes(valueMillis).toFloat().coerceIn(0f, maxMinutes)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(S2)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (noLimit) stringResource(R.string.no_limit) else duration(valueMillis),
                style = MaterialTheme.typography.headlineMedium,
                color = if (noLimit) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        Slider(
            value = position,
            // The thumb reports a different value for every pixel it crosses, so the raw
            // figure is snapped to a round number before it becomes a budget. Landing on
            // the last step hands back the no-limit sentinel instead of a duration.
            onValueChange = { raw ->
                val snapped = MinuteSteps.snap(raw, span)
                onChange(
                    if (snapped > maxMinutes.toLong()) {
                        NO_LIMIT
                    } else {
                        TimeUnit.MINUTES.toMillis(snapped)
                    },
                )
            },
            valueRange = 0f..span,
            // Material's own track in this version draws the filled part as a separate
            // pill with a gap before the rest, and the thumb as a tall narrow bar. Side by
            // side they read as a broken control rather than one bar being filled, so the
            // two parts are drawn here instead. The fraction comes from the outer scope
            // rather than from the slider's state, so nothing depends on which fields that
            // state exposes.
            thumb = { BudgetThumb() },
            track = { BudgetTrack(fraction = (position / span).coerceIn(0f, 1f)) },
        )
    }
}

// Function that draws both ends of the window side by side. Internal rather than private
// so a screenshot test can render the pair on its own, which is how the labels were
// checked at the largest font setting.
// Variables:
// startMinuteOfDay and endMinuteOfDay are the two ends, in minutes from midnight.
// onPickStart and onPickEnd open the picker for that end.
@Composable
internal fun WindowFields(
    startMinuteOfDay: Int,
    endMinuteOfDay: Int,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(S2),
    ) {
        WindowField(
            label = stringResource(R.string.window_start),
            time = clockText(startMinuteOfDay),
            onClick = onPickStart,
            modifier = Modifier.weight(1f),
        )
        WindowField(
            label = stringResource(R.string.window_end),
            time = clockText(endMinuteOfDay),
            onClick = onPickEnd,
            modifier = Modifier.weight(1f),
        )
    }
}

// Function that draws the lock lengths as chips in a row. Four stacked full-width links
// carried the weight of a primary action, which is the wrong weight for something that
// cannot be undone. A chip is a choice.
// Variables:
// onPick is called with the phrase the question should use and the length in
// milliseconds, and decides for itself whether to ask first.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockChips(onPick: (labelRes: Int, span: Long) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(S2),
        verticalArrangement = Arrangement.spacedBy(S2),
    ) {
        for ((chipRes, labelRes, span) in lockChoices()) {
            AssistChip(
                onClick = { onPick(labelRes, span) },
                label = { Text(stringResource(chipRes)) },
                modifier = Modifier.heightIn(min = S6),
            )
        }
    }
}

// Function that draws one end of the window: a label with the time under it, the whole
// thing a target that opens a picker. It echoes the budget control's shape, a quiet label
// over a figure, so the two settings read as one family.
// Variables:
// label names the end, such as Starts.
// time is that end written for a person to read.
// onClick opens the picker for this end.
@Composable
private fun WindowField(
    label: String,
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .heightIn(min = S6)
            .padding(vertical = S2),
        verticalArrangement = Arrangement.spacedBy(S1),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(time, style = MaterialTheme.typography.headlineMedium)
    }
}

// Function that asks for a time of day.
// It uses the typed form rather than the dial, because a window is set once to a round
// hour and typing it is exact, while a dial inside a dialog is clipped at some widths.
// Variables:
// title says which end is being set.
// minuteOfDay is where the picker opens.
// onDismiss closes it without changing anything.
// onPick is called with the chosen minute of the day.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    title: String,
    minuteOfDay: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    val state = rememberTimePickerState(
        // GUARD: a stored value outside a clock's range would make the picker throw, so
        // it is brought inside one before it is handed over.
        initialHour = (minuteOfDay / 60).coerceIn(0, 23),
        initialMinute = (minuteOfDay % 60).coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimeInput(state = state) },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) {
                Text(stringResource(R.string.action_set))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

// Function that draws the slider's bar: one rounded groove with the filled part over it,
// no gap between them and no tick at the end.
// Variables:
// fraction is how much of the bar is filled, from 0 to 1.
@Composable
private fun BudgetTrack(fraction: Float) {
    val filled = MaterialTheme.colorScheme.primary
    // outlineVariant, the role this palette keeps for hairlines and dividers, rather than
    // the highest surface step. A groove is a divider, and it is the lighter of the two.
    // Measured from the rendered pixels, the empty part of the track sits at 1.37:1
    // against the page in dark, which no neutral in this ramp can better. What a person
    // has to see is the filled part and the thumb, and those are 4.00:1 and 4.80:1.
    val groove = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(TRACK_HEIGHT),
    ) {
        // GUARD: a strip with no width has nothing to draw, and dividing by it below would
        // give an undefined corner.
        if (size.width <= 0f || size.height <= 0f) return@Canvas

        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = groove, cornerRadius = corner)
        if (fraction > 0f) {
            // A filled part narrower than its own corner radius draws as a lens rather
            // than a bar, so it is never allowed below one bar's height.
            val width = maxOf(size.height, size.width * fraction)
            drawRoundRect(
                color = filled,
                size = Size(width, size.height),
                cornerRadius = corner,
            )
        }
    }
}

// Function that draws the slider's thumb: a round dot, centred in a box tall enough to be
// a touch target on its own.
@Composable
private fun BudgetThumb() {
    Box(
        modifier = Modifier.size(width = THUMB_SIZE, height = S6),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(THUMB_SIZE)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

// ---------------------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------------------

// Function that changes the window's start while keeping it inside the day and before the end.
// Variables:
// minute is the wanted start, in minutes from midnight.
// Returns the settings with the start changed, or unchanged when the value is out of range.
private fun BudgetSettings.withWindowStart(minute: Int): BudgetSettings {
    if (minute < 0 || minute >= windowEndMinuteOfDay) return this
    return copy(windowStartMinuteOfDay = minute)
}

// Function that changes the window's end while keeping it after the start and inside the
// day. The end may be the day's last minute, which is the midnight that closes it.
// Variables:
// minute is the wanted end, in minutes from midnight.
// Returns the settings with the end changed, or unchanged when the value is out of range.
private fun BudgetSettings.withWindowEnd(minute: Int): BudgetSettings {
    if (minute <= windowStartMinuteOfDay || minute > MINUTES_IN_DAY) return this
    return copy(windowEndMinuteOfDay = minute)
}

// Function that finds where the page's first text begins, measured down from the top of the
// list. Everything above that line belongs to the bird.
// Variables:
// info is what the list is showing.
// resting is where that line is before the list has been measured.
private fun pageEdge(info: LazyListLayoutInfo, resting: Float): Float {
    val shown = info.visibleItemsInfo
    if (shown.isEmpty()) return resting
    // Item 0 is the empty stage, so item 1 is the first with anything on it.
    val first = shown.firstOrNull { it.index >= 1 } ?: return info.viewportSize.height.toFloat()
    return if (first.index > 1) 0f else maxOf(0f, (first.offset - info.viewportStartOffset).toFloat())
}

// Function that decides what the bird makes of the budget. It never says anything the page
// does not also say in words.
private fun moodFor(status: BudgetStatus?, running: Boolean): RoosterMood {
    if (status == null || !running || !status.insideWindow) return RoosterMood.DOZING
    val daily = status.decision.dailyRemainingMillis
    val weekly = status.decision.weeklyRemainingMillis
    val spent = (daily != null && daily <= 0L) || (weekly != null && weekly <= 0L)
    return if (spent) RoosterMood.STARING else RoosterMood.AWAKE
}

// Function that lists the lock lengths offered: the short label a chip carries, the longer
// phrase the question uses, and the span in milliseconds. A negative span means "until the
// end of today". Two labels because only one entry needs them to differ: a chip reads
// "Today" while the question has to read "Lock for the rest of today?".
private fun lockChoices(): List<Triple<Int, Int, Long>> = listOf(
    Triple(R.string.lock_chip_today, R.string.lock_rest_of_today, -1L),
    Triple(R.string.lock_chip_24h, R.string.lock_24h, TimeUnit.HOURS.toMillis(24)),
    Triple(R.string.lock_chip_7d, R.string.lock_7d, TimeUnit.DAYS.toMillis(7)),
    Triple(R.string.lock_chip_30d, R.string.lock_30d, TimeUnit.DAYS.toMillis(30)),
)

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
    String.format("%02d:%02d", (minuteOfDay % MINUTES_IN_DAY) / 60, minuteOfDay % 60)

// Function that writes a minute-of-day for a person to read, saying midnight in words
// rather than printing 24:00, which is not a time any clock shows.
// Variables:
// minuteOfDay is the moment, in minutes from the start of the day; the whole day means
// the midnight that ends it.
@Composable
private fun clockText(minuteOfDay: Int): String =
    if (minuteOfDay % MINUTES_IN_DAY == 0) {
        stringResource(R.string.midnight)
    } else {
        clock(minuteOfDay)
    }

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
