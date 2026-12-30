// The app's screen: what is left, what the limits are, and the lock over them.
// Input  is the settings store and callbacks into Android for permissions and the service.
// Output is saved settings and a started or stopped service.
// Every save runs through SettingsGuard. Nothing here decides what the lock allows.
//
// Laid out so the figure the user opened the app to see sits at the top, on its own
// surface, and everything that is set once sits below it on the plain background.
package com.animeshdali.appbudget.ui

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.data.Prefs
import com.animeshdali.appbudget.data.ProgressFile
import com.animeshdali.appbudget.ui.motion.DanpheBackdrop
import com.animeshdali.appbudget.ui.motion.DanpheMood
import com.animeshdali.appbudget.ui.motion.DanpheStage
import com.animeshdali.appbudget.ui.motion.rememberDanpheScene
import com.animeshdali.appbudget.ui.motion.danpheTouch
import com.animeshdali.appbudget.ui.sound.LocalSpeaker
import com.animeshdali.appbudget.ui.sound.Noise
import com.animeshdali.appbudget.ui.sound.rememberSpeaker
import com.animeshdali.appbudget.usage.Activities
import com.animeshdali.appbudget.usage.BudgetSettings
import com.animeshdali.appbudget.usage.BudgetStatus
import com.animeshdali.appbudget.usage.BudgetStatusReader
import com.animeshdali.appbudget.usage.DailyLedger
import com.animeshdali.appbudget.usage.Progress
import com.animeshdali.appbudget.usage.ProgressText
import com.animeshdali.appbudget.usage.SavedReport
import com.animeshdali.appbudget.usage.SavedTimeReader
import com.animeshdali.appbudget.usage.SettingsGuard
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// How often the screen refreshes its figures while it is open.
private const val REFRESH_MILLIS = 3_000L

// The furthest a slider goes, in minutes. Beyond these a limit is not really a limit.
internal const val DAILY_MAX_MINUTES = 240f
internal const val WEEKLY_MAX_MINUTES = 1_200f

// Minutes in a day. The window's end is stored as this when it runs to midnight, because
// a clock cannot say 24:00 and 00:00 would mean the start of the day instead of its end.
private const val MINUTES_IN_DAY = 24 * 60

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

// For a question that sets its own width.
private val WIDE = DialogProperties(usePlatformDefaultWidth = false)

// For one with an answer half given, which a stray tap beside it should not throw away.
private val WIDE_AND_KEPT = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)

// The least saved time worth asking about.
private const val LEAST_TO_SHARE = 60_000L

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

    // Which question is open.
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var askingLock by remember { mutableStateOf(false) }
    var choosingApps by remember { mutableStateOf(false) }
    var showingSaved by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<SavedReport?>(null) }
    var sharing by remember { mutableStateOf(false) }
    var customising by remember { mutableStateOf(false) }
    // A progress file that has been picked and not yet put back, and whether one was no good.
    var found by remember { mutableStateOf<Pair<Uri, Progress>?>(null) }
    var wrongFile by remember { mutableStateOf(false) }

    var log by remember { mutableStateOf(prefs.activityLog()) }
    var graphs by remember { mutableStateOf(prefs.graphs()) }
    var span by remember { mutableStateOf(prefs.span()) }
    var asks by remember { mutableStateOf(prefs.asksOnOpening()) }
    // What the progress file holds, once it has been written since the app was opened.
    var kept by remember { mutableStateOf<String?>(null) }

    var sounds by remember { mutableStateOf(prefs.soundsOn()) }
    val speaker = rememberSpeaker(on = sounds)
    val bird = rememberDanpheScene(speaker)
    val view = LocalView.current

    val apps = remember { InstalledApps.list(context) }

    // Function that starts a lock on the settings as they stand on the screen. Anything changed
    // and not yet saved is saved with it, because what was on the screen is what the person
    // who pressed Lock was looking at.
    // Variables:
    // span is how long the lock runs, in milliseconds. Below zero means the rest of today.
    // daily and weekly are the limits to lock with, in milliseconds.
    val applyLock: (Long, Long, Long) -> Unit = { span, daily, weekly ->
        val proposed = draft.copy(
            dailyBudgetMillis = daily,
            weeklyBudgetMillis = weekly,
            lockedUntilMillis = lockEnd(now, span),
        )
        val verdict = SettingsGuard.check(committed, proposed, now)
        if (verdict.allowed) {
            prefs.saveSettings(proposed)
            committed = proposed
            draft = proposed
            refusals = emptyList()
            // Heard, felt, and noticed by the bird.
            speaker.play(Noise.BOLT)
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (!bird.still) bird.motion.startle()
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

    // Function that saves the two limits on their own. Hours or apps that have been changed and
    // not yet saved are left as they are, still waiting to be.
    val saveLimits: (Long, Long) -> Unit = { daily, weekly ->
        val proposed = committed.copy(dailyBudgetMillis = daily, weeklyBudgetMillis = weekly)
        val verdict = SettingsGuard.check(committed, proposed, now)
        if (verdict.allowed) {
            prefs.saveSettings(proposed)
            committed = proposed
            draft = draft.copy(dailyBudgetMillis = daily, weeklyBudgetMillis = weekly)
            refusals = emptyList()
        } else {
            refusals = verdict.refusals
        }
    }

    // Function that turns the limits on or off. On is always allowed, off is not while locked.
    val setLimits: (Boolean) -> Unit = { wanted ->
        if (wanted || SettingsGuard.mayStopService(committed, now)) {
            serviceOn = wanted
            prefs.setServiceWanted(wanted)
            if (wanted) onStartService() else onStopService()
        }
    }

    val menu = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // Function that brings the progress file up to date, if there is anything new to put in it.
    val keepProgress: suspend () -> Unit = {
        val before = kept
        kept = withContext(Dispatchers.IO) {
            synchronized(Prefs.PROGRESS) {
                val text = prefs.progress()?.takeIf { it.worthKeeping }?.let { ProgressText.write(it) }
                if (text != null && text != before && ProgressFile.save(context, prefs, text)) text else before
            }
        }
    }

    // Function that gives saved time to activities, and puts it in the file straight away.
    val share: (Map<Int, Long>) -> Unit = { amounts ->
        log = Activities.give(log, DailyLedger.dateKey(System.currentTimeMillis(), TimeZone.getDefault()), amounts)
        prefs.setActivityLog(log)
        if (!bird.still) bird.motion.startle()
        scope.launch { keepProgress() }
    }
    val addActivity: (String) -> Boolean = { name ->
        Activities.add(log, name)?.let {
            log = it
            prefs.setActivityLog(it)
        } != null
    }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) {
            scope.launch {
                val progress = withContext(Dispatchers.IO) { ProgressFile.read(context, file)?.let { ProgressText.read(it) } }
                if (progress == null) wrongFile = true else found = file to progress
            }
        }
    }
    val pickPlace = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ProgressFile.TYPE)) { file ->
        if (file != null) {
            ProgressFile.keepUsing(context, prefs, file)
            scope.launch { keepProgress() }
        }
    }
    BackHandler(enabled = menu.isOpen) { scope.launch { menu.close() } }

    val listState = rememberLazyListState()

    // The part of the screen that belongs to the bird, less of it on a short screen, and
    // where that leaves the page's first text while nothing has been scrolled.
    val stageHeight = minOf(STAGE, (LocalConfiguration.current.screenHeightDp * STAGE_SHARE).dp)
        .coerceAtLeast(S2 + S5)
    val restingEdge = with(LocalDensity.current) { stageHeight.toPx() }
    val margin = with(LocalDensity.current) { S3.toPx() }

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
    //
    // It stops while the app is out of sight and starts again each time it is opened, which is
    // also when to ask where the saved time went.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var justOpened = true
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
                // Away from the main thread, because the first time it reads a week of the log.
                val standing = status
                saved = if (standing == null) {
                    null
                } else {
                    withContext(Dispatchers.IO) { SavedTimeReader.read(context, prefs, standing, serviceOn, now) }
                }
                if (justOpened) {
                    justOpened = false
                    val busy = askingLock || choosingApps || showingSaved || customising || pickingStart || pickingEnd ||
                        wrongFile || found != null || menu.isOpen
                    val left = Activities.left(log, saved?.savedMillis ?: 0L)
                    if (asks && !busy && left >= LEAST_TO_SHARE) sharing = true
                }
                keepProgress()
                delay(REFRESH_MILLIS)
            }
        }
    }

    val locked = committed.isLockedAt(now)
    val mayStop = SettingsGuard.mayStopService(committed, now)
    val dirty = draft != committed
    val permissionsMissing = !usageAccess || !overlayAccess

    CompositionLocalProvider(LocalSpeaker provides speaker) {
        ModalNavigationDrawer(
            drawerState = menu,
            // It opens from its button. A sideways drag on the page is for the bird's pole and
            // for the sliders. Once open, a drag shuts it.
            gesturesEnabled = menu.isOpen,
            drawerContent = {
                SideMenu(
                    limitsOn = serviceOn,
                    mayChange = mayStop || !serviceOn,
                    lockedUntil = if (locked) stamp(committed.lockedUntilMillis) else null,
                    onLimits = setLimits,
                    onBattery = onOpenBatterySettings,
                    soundsOn = sounds,
                    onSounds = {
                        sounds = it
                        prefs.setSoundsOn(it)
                    },
                    asks = asks,
                    onAsks = {
                        asks = it
                        prefs.setAsksOnOpening(it)
                    },
                    onCustomise = {
                        customising = true
                        scope.launch { menu.close() }
                    },
                    kept = stringResource(
                        when {
                            !ProgressFile.findsItsOwnPlace && kept == null -> R.string.progress_from_file
                            !ProgressFile.findsItsOwnPlace -> R.string.progress_kept_there
                            kept == null -> R.string.progress_not_yet
                            else -> R.string.progress_kept
                        },
                    ),
                    onPlace = if (ProgressFile.findsItsOwnPlace) null else ({ pickPlace.launch(ProgressFile.NAME) }),
                    onRestore = {
                        scope.launch { menu.close() }
                        // Some file apps lose track of what kind of file it is.
                        pickFile.launch(arrayOf("text/*", "application/octet-stream"))
                    },
                    version = remember(context) { versionOf(context) },
                )
            },
        ) {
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
                        navigationIcon = {
                            IconButton(
                                onClick = {
                                    speaker.play(Noise.SOFT_TICK)
                                    scope.launch { menu.open() }
                                },
                            ) {
                                Icon(Icons.Outlined.Menu, contentDescription = stringResource(R.string.menu_open))
                            }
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
                    DanpheBackdrop(
                        scene = bird,
                        stage = { width, height ->
                            val edge = pageEdge(listState.layoutInfo, restingEdge)
                            DanpheStage(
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
                            start = S3, end = S3, top = S2,
                            // Room to scroll the last of the page out from under the save bar.
                            bottom = if (dirty || refusals.isNotEmpty()) S6 * 3 else S6,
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
                                    .danpheTouch(bird) {
                                        val info = listState.layoutInfo
                                        val top = info.visibleItemsInfo.firstOrNull { it.index == 0 }?.offset ?: 0
                                        Offset(margin, (top - info.viewportStartOffset).toFloat())
                                    }
                                    .clearAndSetSemantics { },
                            )
                        }

                        // ---- The moment ----------------------------------------------------------
                        item { Moment(status = status, usageAccess = usageAccess) }

                        // ---- The lock --------------------------------------------------------------
                        item {
                            LockButton(
                                until = if (locked) stamp(committed.lockedUntilMillis) else null,
                                onClick = { askingLock = true },
                            )
                        }

                        // ---- A notice while nothing is being blocked ------------------------------
                        // The switch is in the menu, where its being off would go unseen.
                        if (!serviceOn) {
                            item { LimitsOffNotice(onTurnOn = { setLimits(true) }) }
                        }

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
                        }                    // ---- The hours ------------------------------------------------------------
                        item {
                            ClockButtons(
                                start = clockText(draft.windowStartMinuteOfDay),
                                end = clockText(draft.windowEndMinuteOfDay),
                                onPickStart = { pickingStart = true },
                                onPickEnd = { pickingEnd = true },
                            )
                        }

                        // ---- The blocked apps -------------------------------------------------------
                        item {
                            BlockedAppsButton(
                                // In the order of their names, so the icons do not shuffle about.
                                chosen = remember(apps, draft.watchedPackages) {
                                    apps.filter { it.packageName in draft.watchedPackages }
                                        .sortedBy { it.label.lowercase() }
                                        .map { it.packageName }
                                },
                                onClick = { choosingApps = true },
                            )
                        }

                        // ---- Time saved -----------------------------------------------------------
                        item { SavedButton(report = saved, onClick = { showingSaved = true }) }
                    }

                    // ---- Saving, shown only when there is something to save -------------------------
                    if (dirty || refusals.isNotEmpty()) {
                        SaveBar(
                            refusals = refusals,
                            onSave = {
                                val verdict = SettingsGuard.check(committed, draft, System.currentTimeMillis())
                                if (verdict.allowed) {
                                    prefs.saveSettings(draft)
                                    committed = draft
                                    refusals = emptyList()
                                } else {
                                    refusals = verdict.refusals
                                }
                            },
                            onDiscard = {
                                draft = committed
                                refusals = emptyList()
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }

                    // The questions sit beside the list rather than inside it, so one is never a row
                    // that can scroll away under its own keyboard.
                    if (askingLock) {
                        Dialog(onDismissRequest = { askingLock = false }, properties = WIDE) {
                            LockPanel(
                                daily = committed.dailyBudgetMillis,
                                weekly = committed.weeklyBudgetMillis,
                                lockedUntil = if (locked) stamp(committed.lockedUntilMillis) else null,
                                endOf = { span -> stamp(lockEnd(now, span)) },
                                onLock = { span, daily, weekly ->
                                    askingLock = false
                                    applyLock(span, daily, weekly)
                                },
                                onSave = { daily, weekly ->
                                    askingLock = false
                                    saveLimits(daily, weekly)
                                },
                                onDismiss = { askingLock = false },
                            )
                        }
                    }
                    saved?.let { report ->
                        if (showingSaved) {
                            Dialog(onDismissRequest = { showingSaved = false }, properties = WIDE) {
                                SavedPanel(
                                    report = report,
                                    log = log,
                                    nameOf = { name -> apps.firstOrNull { it.packageName == name }?.label ?: name },
                                    graphs = graphs,
                                    span = span,
                                    onSpan = {
                                        span = it
                                        prefs.setSpan(it)
                                    },
                                    onShare = if (Activities.left(log, report.savedMillis ?: 0L) < LEAST_TO_SHARE) {
                                        null
                                    } else {
                                        {
                                            showingSaved = false
                                            sharing = true
                                        }
                                    },
                                    onDone = { showingSaved = false },
                                )
                            }
                        }
                        if (sharing) {
                            Dialog(onDismissRequest = { sharing = false }, properties = WIDE_AND_KEPT) {
                                SharePanel(
                                    leftMillis = Activities.left(log, report.savedMillis ?: 0L),
                                    log = log,
                                    onAdd = addActivity,
                                    onSubmit = {
                                        sharing = false
                                        share(it)
                                    },
                                    onClose = { sharing = false },
                                )
                            }
                        }
                    }
                    if (customising) {
                        Dialog(onDismissRequest = { customising = false }, properties = WIDE) {
                            CustomisePanel(
                                graphs = graphs,
                                onGraphs = {
                                    graphs = it
                                    prefs.setGraphs(it)
                                },
                                log = log,
                                onAdd = addActivity,
                                onRemove = {
                                    log = Activities.remove(log, it)
                                    prefs.setActivityLog(log)
                                },
                                onDone = { customising = false },
                            )
                        }
                    }
                    found?.let { (file, progress) ->
                        Dialog(onDismissRequest = { found = null }, properties = WIDE) {
                            RestorePanel(
                                inFile = progress,
                                hereMillis = saved?.savedMillis,
                                hereDays = saved?.days ?: 0,
                                onRestore = {
                                    found = null
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            synchronized(Prefs.PROGRESS) { prefs.restore(progress) }
                                            ProgressFile.keepUsing(context, prefs, file)
                                        }
                                        log = prefs.activityLog()
                                        kept = null
                                    }
                                },
                                onDismiss = { found = null },
                            )
                        }
                    }
                    if (wrongFile) {
                        Dialog(onDismissRequest = { wrongFile = false }, properties = WIDE) {
                            WrongFilePanel(onDone = { wrongFile = false })
                        }
                    }
                    if (choosingApps) {
                        Dialog(onDismissRequest = { choosingApps = false }, properties = WIDE) {
                            BlockedAppsPanel(
                                apps = apps,
                                chosen = draft.watchedPackages,
                                // One added since the lock began, and not yet saved, can still go.
                                kept = if (locked) committed.watchedPackages else emptySet(),
                                onToggle = { name, want ->
                                    val now = draft.watchedPackages
                                    draft = draft.copy(watchedPackages = if (want) now + name else now - name)
                                },
                                onDone = { choosingApps = false },
                            )
                        }
                    }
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
                }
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
                        // The signature: a quarter-circle arc that fills as the day's allowance
                        // is used. It appears here and nowhere else in the app.
                        BudgetArc(
                            fractionUsed = usedShare(dailyLeft, dailyTotal),
                            track = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                            used = MaterialTheme.colorScheme.primary,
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

// Function that works out how much of a day's allowance has gone.
// Variables:
// left is what remains, in milliseconds, or null when there is no limit.
// total is the whole allowance.
// Returns the share used, from 0 to 1. With no limit there is nothing to use up, so 0. An
//   allowance of nothing is used up from the start, so 1.
internal fun usedShare(left: Long?, total: Long): Float = when {
    left == null || total < 0L -> 0f
    total == 0L -> 1f
    else -> (1f - left.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

// Function that draws the budget arc, a quarter circle that is empty while the whole allowance
// is left and full when it has gone.
//
// The filled part is the accent and clears 4.5:1 against the surface. The track behind it is a
// groove showing how far there is to go, and is deliberately faint: the figure beside it says
// the same thing in words, so nobody has to make it out.
// Variables:
// fractionUsed is how much of the allowance has gone, from 0 to 1.
// track is the colour of the groove behind the arc, and used the colour of the filled part.
@Composable
internal fun BudgetArc(fractionUsed: Float, track: Color, used: Color) {
    // It moves to where it is going rather than jumping there.
    val filled by animateFloatAsState(fractionUsed, tween(600), label = "arc")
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
        if (filled > 0f) {
            drawArc(
                color = used,
                startAngle = 180f,
                sweepAngle = 90f * filled,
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
internal fun Figure(label: String, value: String) {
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

// Function that says nothing is being blocked, and offers to change that.
// Variables:
// onTurnOn starts the limits.
@Composable
internal fun LimitsOffNotice(onTurnOn: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(S2),
    ) {
        Text(
            stringResource(R.string.limits_off_notice),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onTurnOn, modifier = Modifier.heightIn(min = S6)) {
            Text(stringResource(R.string.limits_turn_on))
        }
    }
}

// Function that draws the bar that saves what has been changed, over the foot of the page.
// Variables:
// refusals is why the last attempt was turned down, a line for each reason.
// onSave and onDiscard are the two ways to be rid of it.
@Composable
internal fun SaveBar(
    refusals: List<String>,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().padding(S2),
    ) {
        Column(Modifier.padding(horizontal = S3, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(S2)) {
            for (line in refusals) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.size(S2))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(S3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDiscard, modifier = Modifier.weight(1f).heightIn(min = S6)) {
                    Text(stringResource(R.string.discard))
                }
                InkButton(onClick = onSave, modifier = Modifier.weight(2f), settle = false) {
                    Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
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
// Used in the question the lock asks.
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
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(S3)) {
                TimeInput(state = state)
                // Said here, where the hours are being changed, rather than on the page.
                Text(
                    stringResource(R.string.window_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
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
// filled is the colour of that part.
@Composable
internal fun BudgetTrack(fraction: Float, filled: Color = MaterialTheme.colorScheme.primary) {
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
internal fun BudgetThumb(paint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier = Modifier.size(width = THUMB_SIZE, height = S6),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(THUMB_SIZE)
                .clip(CircleShape)
                .background(paint),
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
private fun moodFor(status: BudgetStatus?, running: Boolean): DanpheMood {
    if (status == null || !running || !status.insideWindow) return DanpheMood.DOZING
    val daily = status.decision.dailyRemainingMillis
    val weekly = status.decision.weeklyRemainingMillis
    val spent = (daily != null && daily <= 0L) || (weekly != null && weekly <= 0L)
    return if (spent) DanpheMood.STARING else DanpheMood.AWAKE
}

// Function that reads the app's own version number from the phone.
// Returns it, or null when the phone will not say.
private fun versionOf(context: Context): String? = try {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
} catch (e: PackageManager.NameNotFoundException) {
    null
}

// Function that works out when a lock would end.
// Variables:
// nowMillis is the moment it starts.
// span is how long it runs, in milliseconds. Below zero means the rest of today.
// Returns that moment, in milliseconds.
private fun lockEnd(nowMillis: Long, span: Long): Long =
    if (span < 0) endOfToday(nowMillis) else nowMillis + span

// Function that turns milliseconds into a short readable duration.
internal fun duration(millis: Long): String {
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
