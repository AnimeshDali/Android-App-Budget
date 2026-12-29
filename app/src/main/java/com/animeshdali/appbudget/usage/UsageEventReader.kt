// Reads Android's usage-event log and flattens it into the events UsageCalculator wants.
// Input  is the app context and a time range.
// Output is a list of ScreenEvent, sorted oldest first.
// This is the only file that touches UsageStatsManager, which is why none of the rules in
// UsageCalculator need the Android SDK to be tested.
package com.animeshdali.appbudget.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

object UsageEventReader {

    // Function that reads the event log over a time range.
    // Variables:
    // context is any context; the application one is used.
    // fromMillis and toMillis bound the range.
    // Returns the events, oldest first. Empty when the permission is missing or the system
    //   returned nothing, which it does while the phone is locked.
    fun read(context: Context, fromMillis: Long, toMillis: Long): List<ScreenEvent> {
        // GUARD: a backwards range returns nothing and hides the mistake.
        require(toMillis >= fromMillis) { "the range must not run backwards" }

        val manager = context.applicationContext
            .getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()

        val out = mutableListOf<ScreenEvent>()

        // Step 1: Walk the log. queryEvents(long, long) is deprecated in favour of the
        // UsageEventsQuery overload, which needs API 35, so the older call is used here to
        // keep the app working on older phones.
        @Suppress("DEPRECATION")
        val events: UsageEvents = manager.queryEvents(fromMillis, toMillis)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            out.add(ScreenEvent(event.timeStamp, event.eventType, pkg))
        }

        // Step 2: The system returns events in order, but nothing documents that it must, and
        // UsageCalculator refuses a mis-sorted list. Sorting here is cheap insurance.
        out.sortBy { it.timestampMillis }
        return out
    }

    // Function that reports whether the user has granted usage access.
    // There is no runtime-permission dialog for this one. The user turns it on in Settings,
    // under Special app access, so the app has to check rather than ask.
    // Variables:
    // context is any context.
    // Returns true when the app may read the usage-event log.
    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
