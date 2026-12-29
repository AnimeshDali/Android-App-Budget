// Stores the committed settings and the per-day record of watched-app use.
// Input  is the app context.
// Output is a readable and writable store backed by SharedPreferences.
// Nothing here decides anything. The rules live in BudgetPolicy and SettingsGuard.
package com.animeshdali.appbudget.data

import android.content.Context
import android.content.SharedPreferences
import com.animeshdali.appbudget.usage.BudgetSettings
import com.animeshdali.appbudget.usage.DailyLedger
import com.animeshdali.appbudget.usage.SavedSoFar
import java.util.TimeZone

class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    // Function that reads the committed settings, falling back to the defaults.
    // Returns the settings.
    fun loadSettings(): BudgetSettings {
        val stored = BudgetSettings(
            watchedPackages = sp.getStringSet(KEY_WATCHED, DEFAULT_WATCHED)?.toSet() ?: DEFAULT_WATCHED,
            dailyBudgetMillis = sp.getLong(KEY_DAILY, 30 * 60 * 1000L),
            weeklyBudgetMillis = sp.getLong(KEY_WEEKLY, -1L),
            windowStartMinuteOfDay = sp.getInt(KEY_WINDOW_START, 17 * 60),
            windowEndMinuteOfDay = sp.getInt(KEY_WINDOW_END, 24 * 60),
            weekStartsOnMonday = sp.getBoolean(KEY_WEEK_MONDAY, true),
            lockedUntilMillis = sp.getLong(KEY_LOCKED_UNTIL, 0L),
        )
        return stored
    }

    // Function that writes the settings. The caller is responsible for having run them past
    // SettingsGuard first; this does no checking of its own.
    // Variables:
    // settings is what to save.
    fun saveSettings(settings: BudgetSettings) {
        sp.edit()
            .putStringSet(KEY_WATCHED, settings.watchedPackages)
            .putLong(KEY_DAILY, settings.dailyBudgetMillis)
            .putLong(KEY_WEEKLY, settings.weeklyBudgetMillis)
            .putInt(KEY_WINDOW_START, settings.windowStartMinuteOfDay)
            .putInt(KEY_WINDOW_END, settings.windowEndMinuteOfDay)
            .putBoolean(KEY_WEEK_MONDAY, settings.weekStartsOnMonday)
            .putLong(KEY_LOCKED_UNTIL, settings.lockedUntilMillis)
            .apply()
    }

    // Function that records one day's measured use, overwriting any earlier figure for it.
    // Called on every service tick, so it must stay cheap and idempotent.
    // Variables:
    // dateKey is the day, as DailyLedger.dateKey writes it.
    // millis is that day's watched-app use inside the window.
    fun putDailyTotal(dateKey: String, millis: Long) {
        sp.edit().putLong(KEY_LEDGER_PREFIX + dateKey, maxOf(0L, millis)).apply()
    }

    // Function that reads every stored day total.
    // Returns a map of date key to milliseconds.
    fun loadDailyTotals(): Map<String, Long> {
        val out = mutableMapOf<String, Long>()
        for ((key, value) in sp.all) {
            if (key.startsWith(KEY_LEDGER_PREFIX) && value is Long) {
                out[key.removePrefix(KEY_LEDGER_PREFIX)] = value
            }
        }
        return out
    }

    // Function that deletes day records older than the cutoff, so the store does not grow
    // without end. Kept generous, because a shorter history makes the weekly total wrong.
    // Variables:
    // nowMillis is the current time.
    // timeZone is the zone the keys were written in.
    // keepDays is how many days of history to keep.
    fun pruneDailyTotals(nowMillis: Long, timeZone: TimeZone, keepDays: Int = 60) {
        // GUARD: pruning to nothing would wipe the week in progress.
        require(keepDays >= 14) { "keep at least two weeks of history" }

        val cutoff = DailyLedger.dateKey(nowMillis - keepDays * 24L * 60L * 60L * 1000L, timeZone)
        val editor = sp.edit()
        var removed = 0
        for (key in sp.all.keys) {
            if (!key.startsWith(KEY_LEDGER_PREFIX)) continue
            // Date keys are yyyy-MM-dd, so comparing them as text compares them as dates.
            if (key.removePrefix(KEY_LEDGER_PREFIX) < cutoff) {
                editor.remove(key)
                removed += 1
            }
        }
        if (removed > 0) editor.apply()
    }

    // Function that reads whether the user has asked for the service to run.
    fun isServiceWanted(): Boolean = sp.getBoolean(KEY_SERVICE_WANTED, false)

    // Function that records whether the user has asked for the service to run.
    // Variables:
    // wanted is the new value.
    fun setServiceWanted(wanted: Boolean) {
        sp.edit().putBoolean(KEY_SERVICE_WANTED, wanted).apply()
    }

    // The first day the app was used, as a date key, or null before that is known.
    fun startedOn(): String? = sp.getString(KEY_STARTED, null)

    fun setStartedOn(dateKey: String) {
        sp.edit().putString(KEY_STARTED, dateKey).apply()
    }

    // How the phone was used before that, as SavedTime writes it, or null when not learned.
    fun usualUse(): String? = sp.getString(KEY_USUAL, null)

    fun setUsualUse(line: String) {
        sp.edit().putString(KEY_USUAL, line).apply()
    }

    // The time saved over the days that have finished.
    fun savedSoFar(): SavedSoFar = SavedSoFar(
        through = sp.getString(KEY_SAVED_THROUGH, null),
        savedMillis = sp.getLong(KEY_SAVED_MILLIS, 0L),
        usedMillis = sp.getLong(KEY_SAVED_USED, 0L),
        days = sp.getInt(KEY_SAVED_DAYS, 0),
    )

    // Written in one go, so that a day can never be marked as counted without being counted.
    fun setSavedSoFar(total: SavedSoFar) {
        sp.edit()
            .putString(KEY_SAVED_THROUGH, total.through)
            .putLong(KEY_SAVED_MILLIS, total.savedMillis)
            .putLong(KEY_SAVED_USED, total.usedMillis)
            .putInt(KEY_SAVED_DAYS, total.days)
            .apply()
    }

    // Whether the bird and the buttons make a noise. It has nothing to do with the limits,
    // so the lock does not cover it.
    fun soundsOn(): Boolean = sp.getBoolean(KEY_SOUNDS, true)

    fun setSoundsOn(wanted: Boolean) {
        sp.edit().putBoolean(KEY_SOUNDS, wanted).apply()
    }

    companion object {
        private const val FILE_NAME = "app_budget_prefs"
        private const val KEY_WATCHED = "watched_packages"
        private const val KEY_DAILY = "daily_budget_millis"
        private const val KEY_WEEKLY = "weekly_budget_millis"
        private const val KEY_WINDOW_START = "window_start_minute"
        private const val KEY_WINDOW_END = "window_end_minute"
        private const val KEY_WEEK_MONDAY = "week_starts_monday"
        private const val KEY_LOCKED_UNTIL = "locked_until_millis"
        private const val KEY_SERVICE_WANTED = "service_wanted"
        private const val KEY_SOUNDS = "sounds"
        private const val KEY_STARTED = "started_on"
        private const val KEY_USUAL = "usual_use"
        private const val KEY_SAVED_THROUGH = "saved_through"
        private const val KEY_SAVED_MILLIS = "saved_millis"
        private const val KEY_SAVED_USED = "saved_used_millis"
        private const val KEY_SAVED_DAYS = "saved_days"
        private const val KEY_LEDGER_PREFIX = "day_total_"

        // The two apps the user named, pre-filled so the app is useful before any setup.
        val DEFAULT_WATCHED = setOf("com.instagram.android", "com.reddit.frontpage")
    }
}
