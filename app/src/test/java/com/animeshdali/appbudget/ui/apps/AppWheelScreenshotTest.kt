// Draws the app wheel, so it can be looked at rather than reasoned about.
// Input  is a fabricated list of apps. No phone is read, and no icon is loaded: the icon
//        reader is a parameter, and this passes one that returns nothing, so every tile
//        falls back to the app's initial. That is also what a real phone shows for the
//        first frame, so it is worth seeing.
// Output is build/outputs/roborazzi/wheel-*.png when recording is on.
//
// Usage: in the repository root
//   ./gradlew :app:test -Proborazzi.test.record=true --tests '*AppWheelScreenshotTest'
package com.animeshdali.appbudget.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.animeshdali.appbudget.ui.InstalledApp
import com.animeshdali.appbudget.ui.theme.DapheWatchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AppWheelScreenshotTest {

    // The apps on a real phone, taken from a screenshot of one, so the labels are the
    // lengths that actually turn up rather than a row of short tidy words.
    private val apps = listOf(
        "com.instagram.android" to "Instagram",
        "com.reddit.frontpage" to "Reddit",
        "com.airbnb.android" to "Airbnb",
        "com.alta.open" to "Alta Open",
        "com.amazon.dee.app" to "Amazon Alexa",
        "com.amazon.mShop.android.shopping" to "Amazon Shopping",
        "com.amazon.storecard" to "Amazon Store Card",
        "com.americanexpress.android.acctsvcs.us" to "Amex",
        "com.azure.authenticator" to "Authenticator",
        "com.backmarket" to "Back Market",
    ).map { InstalledApp(it.first, it.second) }

    private val watched = setOf("com.instagram.android", "com.reddit.frontpage")

    // Function that draws the wheel in one state.
    // Variables:
    // name is the file to write.
    // query is what is in the search box.
    // enabled is false to see the wheel while the lock forbids changes.
    // dark says which theme.
    private fun shot(
        name: String,
        query: String = "",
        enabled: Boolean = true,
        dark: Boolean = true,
    ) {
        captureRoboImage("build/outputs/roborazzi/wheel-$name.png") {
            DapheWatchTheme(darkTheme = dark) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(16.dp),
                ) {
                    AppWheel(
                        apps = apps,
                        selected = watched,
                        enabled = { enabled },
                        query = query,
                        onQueryChange = {},
                        onToggle = { _, _ -> },
                        icon = { null },
                    )
                }
            }
        }
    }

    @Test fun `the wheel, dark`() = shot("dark")

    @Test fun `the wheel, light`() = shot("light", dark = false)

    @Test fun `searching narrows it`() = shot("searched", query = "amaz")

    @Test fun `a search that finds nothing`() = shot("empty", query = "zzz")

    @Test fun `the wheel while the lock forbids changes`() = shot("locked", enabled = false)

    // ---- the filter, which is the part that actually finds an app ------------------------

    @Test
    fun `a blank search shows everything`() {
        assertEquals(apps, filter(apps, "   "))
    }

    @Test
    fun `the search ignores case and matches anywhere in the name`() {
        assertEquals(listOf("Back Market"), filter(apps, "MARK").map { it.label })
    }

    @Test
    fun `the search keeps the order it was given`() {
        assertEquals(
            listOf("Amazon Alexa", "Amazon Shopping", "Amazon Store Card"),
            filter(apps, "amazon").map { it.label },
        )
    }

    @Test
    fun `a search that matches nothing returns nothing rather than everything`() {
        assertEquals(emptyList<InstalledApp>(), filter(apps, "zzz"))
    }
}
