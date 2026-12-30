// Draws the page's big buttons, and the questions they open, to PNG files.
// Input  is fabricated: two blocked apps, ten to choose from, and coloured squares for icons.
// Output is build/outputs/roborazzi/panel-*.png when the build is run with
//        -Proborazzi.test.record=true.
//
// Usage: gradle :app:test -Proborazzi.test.record=true
package com.animeshdali.appbudget.ui

import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.theme.DanfeWatchTheme
import com.animeshdali.appbudget.usage.Activities
import com.animeshdali.appbudget.usage.DaySaved
import com.animeshdali.appbudget.usage.Progress
import com.animeshdali.appbudget.usage.SavedHistory
import com.animeshdali.appbudget.usage.SavedReport
import com.animeshdali.appbudget.usage.SavedSoFar
import com.animeshdali.appbudget.usage.Span
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val APPS = listOf(
    "Instagram", "Reddit", "Airbnb", "Alta Open", "Amazon Alexa", "Amazon Shopping", "Amex",
    "Authenticator", "Back Market", "Calendar",
).map { InstalledApp(packageName = "app." + it.lowercase().replace(" ", ""), label = it) }

// Tall enough to see a whole pop-up that would scroll on a phone.
private const val TALL = "w411dp-h2400dp-xhdpi"

private val CHOSEN = setOf("app.instagram", "app.reddit")

// Stands in for an app's icon: a plain square in a colour that depends on its name.
private val ICON: @Composable (String) -> ImageBitmap? = { name ->
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.HSVToColor(floatArrayOf((name.hashCode() and 1023) % 360f, 0.6f, 0.9f)))
    }.asImageBitmap()
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class PanelsScreenshotTest {

    // With animations on, a graph would be caught before it had drawn itself in.
    @Before
    fun `animations off`() {
        Settings.Global.putFloat(
            RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f,
        )
    }

    private fun shoot(name: String, dark: Boolean = true, fontScale: Float = 1f, content: @Composable () -> Unit) {
        captureRoboImage("build/outputs/roborazzi/panel-$name.png") {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                DanfeWatchTheme(darkTheme = dark) {
                    Surface(color = MaterialTheme.colorScheme.surface) { content() }
                }
            }
        }
    }

    @Composable
    private fun Buttons() {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            LockButton(until = null) {}
            LockButton(until = "2027-01-05 11:20") {}
            ClockButtons("17:00", "Midnight", {}, {})
            BlockedAppsButton(CHOSEN.toList(), {}, ICON)
            BlockedAppsButton(emptyList(), {}, ICON)
        }
    }

    @Test
    fun `the buttons, dark`() = shoot("buttons-dark") { Buttons() }

    @Test
    fun `the buttons, light`() = shoot("buttons-light", dark = false) { Buttons() }

    @Test
    fun `the buttons at the largest font setting`() = shoot("buttons-large-font", fontScale = 2f) { Buttons() }

    private val half = TimeUnit.MINUTES.toMillis(30)

    @Composable
    private fun Question(until: String?, first: LockLength?) =
        LockPanel(half, half * 8, until, { "2027-01-05 11:20" }, { _, _, _ -> }, { _, _ -> }, {}, first)

    @Test
    fun `tightening while locked`() = shoot("lock-tighten") { Question("2027-01-05 11:20", null) }

    // Figures made up for the picture: ten days, an hour and a half a day before and 40 minutes now.
    private val report = SavedReport(half * 17, 1_766_300_000_000L, 10, half * 3, half * 4 / 3)

    @Test
    fun `time saved, in each of its states`() = shoot("saved") {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SavedButton(report) {}
            SavedButton(report.copy(savedMillis = -half)) {}
            SavedButton(report.copy(savedMillis = null)) {}
            SavedButton(null) {}
        }
    }

    @Test
    @Config(qualifiers = TALL)
    fun `the graphs, a week, dark`() = shoot("graphs-week-dark") { Graphs(Span.WEEK, full) }

    @Test
    @Config(qualifiers = TALL)
    fun `the graphs, everything, light`() = shoot("graphs-all-light", dark = false) { Graphs(Span.ALL, full) }

    @Test
    @Config(qualifiers = TALL)
    fun `the graphs, a week, at the largest font setting`() =
        shoot("graphs-large-font", fontScale = 2f) { Graphs(Span.WEEK, full) }

    @Test
    @Config(qualifiers = TALL)
    fun `the graphs on the first evening`() = shoot("graphs-first-day") {
        Graphs(Span.WEEK, SavedReport(24 * min, midnight(day), 0, 37 * min, null, emptyList(), DaySaved("$day", 6 * min, 24 * min, mapOf("app.instagram" to 14 * min, "app.reddit" to 10 * min))))
    }

    @Test
    fun `the graphs as they open`() = shoot("graphs-opened") { Graphs(Span.WEEK, full) }

    // Sixty made-up days ending on the 28th of February: mostly under the usual hour and a half,
    // over it now and then, with the odd day off.
    private val min = TimeUnit.MINUTES.toMillis(1)
    private val day = LocalDate.of(2027, 2, 28)
    private fun midnight(of: LocalDate) = of.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val sixty = (60 downTo 1).filter { it % 17 != 4 }.map { back ->
        val saved = (((back * 37) % 71) - 14) * min
        DaySaved("${day.minusDays(back.toLong())}", 90 * min - saved, saved, mapOf("app.instagram" to saved * 2 / 3, "app.reddit" to saved / 3, "app.amex" to -3 * min))
    }
    private val full = SavedReport(
        savedMillis = sixty.sumOf { it.savedMillis } + 12 * min,
        sinceMillis = midnight(day.minusDays(60)),
        days = sixty.size,
        usualMillis = 90 * min,
        averageMillis = sixty.sumOf { it.usedMillis } / sixty.size,
        finished = sixty,
        today = DaySaved("$day", 20 * min, 12 * min, mapOf("app.instagram" to 12 * min)),
    )
    private val some = Activities.add(Activities.startWith(listOf("Working out", "Gaming", "Studying")), "Reading")!!.let {
        Activities.give(it, "$day", mapOf(0 to 150 * min, 1 to 45 * min, 2 to 240 * min, 3 to 80 * min))
    }

    @Composable
    private fun Graphs(span: Span, report: SavedReport) = SavedPanel(
        report = report, log = if (report.days == 0) Activities.startWith(listOf("Working out", "Gaming", "Studying")) else some,
        nameOf = { name -> APPS.first { it.packageName == name }.label },
        graphs = SavedHistory.readChoice(null), span = span, onSpan = {}, onShare = {}, onDone = {}, today = day,
    )

    @Composable
    private fun Asking(first: Map<Int, Long>, minutes: Long = 24) =
        SharePanel(minutes * min, Activities.startWith(listOf("Working out", "Gaming", "Studying")), { true }, {}, {}, first)

    @Test
    fun `asking where the time went`() = shoot("share") { Asking(emptyMap()) }

    @Test
    fun `asking where the time went, partly answered`() = shoot("share-given") { Asking(mapOf(0 to 10L, 2 to 5L)) }

    @Test
    fun `asking where the time went, light`() = shoot("share-light", dark = false) { Asking(mapOf(0 to 95L, 1 to 30L, 2 to 60L), 200) }

    @Test
    fun `asking where the time went, at the largest font setting`() =
        shoot("share-large-font", fontScale = 2f) { Asking(mapOf(0 to 10L)) }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-xhdpi")
    fun `choosing the graphs and activities`() = shoot("customise") {
        CustomisePanel(SavedHistory.readChoice("DAYS,TOTAL,-APPS"), {}, some, { true }, {}, {})
    }

    @Test
    fun `putting progress back`() = shoot("restore") {
        RestorePanel(Progress("2026-12-29", null, SavedSoFar("$day", 640 * min, 900 * min, 41), emptyList(), some), 24 * min, 0, {}, {})
    }

    @Test
    fun `the wrong file`() = shoot("restore-wrong") { WrongFilePanel {} }

    @Test
    fun `asking how long`() = shoot("lock") { Question(null, null) }

    @Test
    fun `asking how long, with one chosen`() =
        shoot("lock-chosen") { Question(null, LockLength.WEEK) }

    @Test
    fun `asking how long, at the largest font setting`() =
        shoot("lock-large-font", fontScale = 2f) { Question(null, LockLength.WEEK) }

    @Test
    fun `choosing the apps`() =
        shoot("apps") { BlockedAppsPanel(APPS, CHOSEN, emptySet(), { _, _ -> }, {}, ICON) }

    @Test
    fun `the save bar, turned down`() = shoot("save") {
        Column { SaveBar(listOf("The window cannot end earlier while the lock is on"), {}, {}); Text("") }
    }

    @Composable
    private fun Menu(on: Boolean, until: String?) =
        SideMenu(
            limitsOn = on, mayChange = until == null, lockedUntil = until, onLimits = {}, onBattery = {},
            soundsOn = true, onSounds = {}, asks = true, onAsks = {}, onCustomise = {},
            kept = "Kept up to date in Downloads, in a folder called Danfe Watch", onPlace = null, onRestore = {},
            version = "0.9.0",
        )

    @Test
    fun `the menu`() = shoot("menu") { Menu(on = false, until = null) }

    @Test
    fun `the menu while locked, light`() = shoot("menu-locked-light", dark = false) { Menu(on = true, until = "2027-01-05 11:20") }

    @Test
    fun `the menu at the largest font setting`() = shoot("menu-large-font", fontScale = 2f) { Menu(on = true, until = null) }
}
