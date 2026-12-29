// Lists the apps the user could put a limit on.
// Input  is the app context.
// Output is the launchable apps, with their own names, sorted by name.
// Apps with no launcher entry are left out, because the user cannot open them anyway.
package com.animeshdali.appbudget.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

// One app the user could watch.
// Variables:
// packageName identifies the app to Android.
// label is the name the app gives itself.
data class InstalledApp(
    val packageName: String,
    val label: String,
)

object InstalledApps {

    // Function that lists the launchable apps on the phone.
    // Variables:
    // context is any context.
    // Returns the apps, sorted by name, with this app itself left out.
    fun list(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)

        val out = mutableMapOf<String, String>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            // Limiting this app would let the user lock themselves out of the settings.
            if (pkg == context.packageName) continue
            val label = info.loadLabel(pm)?.toString() ?: pkg
            out[pkg] = label
        }

        return out.map { InstalledApp(it.key, it.value) }.sortedBy { it.label.lowercase() }
    }
}
