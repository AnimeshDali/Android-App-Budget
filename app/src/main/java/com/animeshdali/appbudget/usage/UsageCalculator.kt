// Works out how long the watched apps have been on screen inside the budget window.
// Input  is a list of screen events taken from Android's usage-event log.
// Output is a total in milliseconds, plus which app is on screen right now.
// This file holds no Android classes on purpose, so every rule in it is unit tested
// on the JVM. The Android-specific reading of events lives in UsageEventReader.kt.
package com.animeshdali.appbudget.usage

// One screen event, flattened out of android.app.usage.UsageEvents.Event.
// Variables:
// timestampMillis is when the event happened, in wall-clock milliseconds.
// type is the event kind, using the EventType constants below.
// packageName is the app the event belongs to.
data class ScreenEvent(
    val timestampMillis: Long,
    val type: Int,
    val packageName: String,
)

// The event kinds this app cares about, copied from UsageEvents.Event so that the
// calculator does not need the Android SDK to compile. The numbers are the platform's.
object EventType {
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val ACTIVITY_STOPPED = 23
    const val SCREEN_NON_INTERACTIVE = 16
    const val DEVICE_SHUTDOWN = 26
}

// One stretch of time during which a single app was on screen.
// Variables:
// packageName is the app that was on screen.
// startMillis and endMillis bound the stretch.
data class ForegroundInterval(
    val packageName: String,
    val startMillis: Long,
    val endMillis: Long,
)

// What the calculator concluded about the current moment.
// Variables:
// usedMillis is how long the watched apps were on screen inside the window.
// currentPackage is the app on screen now, or null if none could be determined.
data class UsageSnapshot(
    val usedMillis: Long,
    val currentPackage: String?,
)

object UsageCalculator {

    // Function that turns a stream of screen events into the stretches of time each app
    // held the screen. An app's stretch opens on ACTIVITY_RESUMED and closes on the next
    // event that takes the screen away from it.
    // Variables:
    // events is the event list, which must already be sorted oldest first.
    // nowMillis is the current time, used to close a stretch that is still running.
    // screenIsOn says whether the screen is on right now.
    // Returns the stretches, oldest first.
    fun intervalsFrom(
        events: List<ScreenEvent>,
        nowMillis: Long,
        screenIsOn: Boolean,
    ): List<ForegroundInterval> {
        // GUARD: a mis-sorted list would silently produce negative stretches, so refuse it.
        for (i in 1 until events.size) {
            require(events[i].timestampMillis >= events[i - 1].timestampMillis) {
                "events must be sorted oldest first; index $i goes backwards"
            }
        }

        val intervals = mutableListOf<ForegroundInterval>()
        var openPackage: String? = null          // the app currently holding the screen
        var openStart = 0L                       // when it took the screen
        var lastEventAt = if (events.isEmpty()) nowMillis else events.first().timestampMillis

        // Step 1: Walk the events in order, opening and closing one stretch at a time.
        for (event in events) {
            lastEventAt = event.timestampMillis
            when (event.type) {
                EventType.ACTIVITY_RESUMED -> {
                    // A new app took the screen, so whatever was there has ended.
                    if (openPackage != null && openPackage != event.packageName) {
                        intervals.add(ForegroundInterval(openPackage, openStart, event.timestampMillis))
                        openPackage = null
                    }
                    // Re-resuming the same app leaves its existing stretch running, which is
                    // what happens when one app moves between its own screens.
                    if (openPackage == null) {
                        openPackage = event.packageName
                        openStart = event.timestampMillis
                    }
                }

                EventType.ACTIVITY_PAUSED, EventType.ACTIVITY_STOPPED -> {
                    // Only the app that holds the screen can give it up.
                    if (openPackage == event.packageName) {
                        intervals.add(ForegroundInterval(openPackage, openStart, event.timestampMillis))
                        openPackage = null
                    }
                }

                EventType.SCREEN_NON_INTERACTIVE, EventType.DEVICE_SHUTDOWN -> {
                    // The screen went off or the phone shut down, so nothing is on screen.
                    // Android does not always log a pause in this case, which is why this
                    // branch exists at all.
                    if (openPackage != null) {
                        intervals.add(ForegroundInterval(openPackage, openStart, event.timestampMillis))
                        openPackage = null
                    }
                }
            }
        }

        // Step 2: Close a stretch that never ended. If the screen is off, it ended at the
        // last event rather than now, otherwise a phone left face-down all evening would
        // read as hours of use.
        if (openPackage != null) {
            val end = if (screenIsOn) nowMillis else lastEventAt
            if (end > openStart) {
                intervals.add(ForegroundInterval(openPackage, openStart, end))
            }
        }

        return intervals
    }

    // Function that adds up how long the watched apps were on screen inside the window.
    // A stretch that straddles the start of the window counts only from the window's start,
    // which is why the events are read from before it.
    // Variables:
    // events is the event list, sorted oldest first.
    // watchedPackages is the set of apps being limited.
    // windowStartMillis is when the budget window opened, for example today at 5pm.
    // nowMillis is the current time.
    // screenIsOn says whether the screen is on right now.
    // windowEndMillis is when the window closes. Use after that is not counted.
    // Returns the total used and the app on screen now.
    fun snapshot(
        events: List<ScreenEvent>,
        watchedPackages: Set<String>,
        windowStartMillis: Long,
        nowMillis: Long,
        screenIsOn: Boolean,
        windowEndMillis: Long = nowMillis,
    ): UsageSnapshot {
        val intervals = intervalsFrom(events, nowMillis, screenIsOn)

        // Step 1: Trim every stretch to the window and add up the watched ones.
        val until = minOf(nowMillis, windowEndMillis)
        var total = 0L
        for (interval in intervals) {
            if (interval.packageName !in watchedPackages) continue
            val start = maxOf(interval.startMillis, windowStartMillis)
            val end = minOf(interval.endMillis, until)
            if (end > start) {
                total += end - start
            }
        }

        // Step 2: Work out what is on screen now, which is the last stretch still open.
        // A stretch counts as open only if nothing closed it, so compare against the events.
        val current = currentPackage(events, screenIsOn)

        // GUARD: time cannot be negative, and cannot exceed the window itself.
        val windowLength = maxOf(0L, until - windowStartMillis)
        val clamped = total.coerceIn(0L, windowLength)

        return UsageSnapshot(usedMillis = clamped, currentPackage = current)
    }

    // Function that reports which app is on screen right now.
    // Variables:
    // events is the event list, sorted oldest first.
    // screenIsOn says whether the screen is on; with it off, nothing is on screen.
    // Returns the package name, or null if nothing is on screen or it cannot be told.
    fun currentPackage(events: List<ScreenEvent>, screenIsOn: Boolean): String? {
        if (!screenIsOn) return null

        var openPackage: String? = null
        for (event in events) {
            when (event.type) {
                EventType.ACTIVITY_RESUMED -> openPackage = event.packageName
                EventType.ACTIVITY_PAUSED, EventType.ACTIVITY_STOPPED ->
                    if (openPackage == event.packageName) openPackage = null
                EventType.SCREEN_NON_INTERACTIVE, EventType.DEVICE_SHUTDOWN ->
                    openPackage = null
            }
        }
        return openPackage
    }
}
