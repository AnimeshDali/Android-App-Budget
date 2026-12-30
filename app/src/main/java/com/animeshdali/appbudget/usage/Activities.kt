// Keeps what the saved time was put towards: the activities, and how much each was given.
// Input  is the time saved, and what is given to each activity.
// Output is the same record with that added, and what is still left to give.
//
// This file holds no Android classes, so every rule is unit tested on the JVM.
package com.animeshdali.appbudget.usage

// One thing saved time can go to.
// Variables:
// id tells it apart and gives it its colour, which it keeps for good.
// name is what the person calls it.
// shown says whether it is still offered. One that has been given time is hidden rather than
//   thrown away, so the graphs still know what that time was.
data class Activity(val id: Int, val name: String, val shown: Boolean = true)

// Time given to one activity on one day.
data class Share(val day: String, val activity: Int, val millis: Long)

data class ActivityLog(val activities: List<Activity>, val shares: List<Share> = emptyList()) {
    val shown: List<Activity> get() = activities.filter { it.shown }
}

object Activities {

    // The most there can be, hidden ones included. There are this many colours that can be told
    // apart, by people who are colour blind as well.
    const val MOST = 8

    const val LONGEST_NAME = 24

    // Function that makes the record a new phone starts with.
    fun startWith(names: List<String>): ActivityLog =
        ActivityLog(names.take(MOST).mapIndexed { n, name -> Activity(n, name) })

    // Function that tidies a name that was typed. A line break would break the stored record.
    fun tidy(name: String): String = name.replace(Regex("\\s+"), " ").trim().take(LONGEST_NAME).trim()

    // Function that adds an activity, or brings back a hidden one of the same name.
    // Returns the new record, or null when the name is empty, is already there, or there is no
    //   room for another.
    fun add(log: ActivityLog, typed: String): ActivityLog? {
        val name = tidy(typed)
        if (name.isEmpty()) return null
        val same = log.activities.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (same != null) {
            if (same.shown) return null
            return log.copy(activities = log.activities.map { if (it.id == same.id) it.copy(shown = true) else it })
        }
        val id = (0 until MOST).firstOrNull { free -> log.activities.none { it.id == free } } ?: return null
        return log.copy(activities = log.activities + Activity(id, name))
    }

    // Function that stops offering an activity. The time it was given is kept.
    fun remove(log: ActivityLog, id: Int): ActivityLog = log.copy(
        activities = if (log.shares.any { it.activity == id }) {
            log.activities.map { if (it.id == id) it.copy(shown = false) else it }
        } else {
            log.activities.filter { it.id != id }
        },
    )

    // Function that gives time to activities.
    // Variables:
    // day is today, as a date key.
    // amounts is how much each is given, in milliseconds.
    // Returns the new record. Time given twice in a day to one activity is one entry.
    fun give(log: ActivityLog, day: String, amounts: Map<Int, Long>): ActivityLog {
        val shares = log.shares.toMutableList()
        for ((id, millis) in amounts) {
            // GUARD: nothing can be taken back, or given to something that is not there.
            if (millis <= 0L || log.activities.none { it.id == id }) continue
            val at = shares.indexOfFirst { it.day == day && it.activity == id }
            if (at < 0) shares.add(Share(day, id, millis)) else shares[at] = shares[at].copy(millis = shares[at].millis + millis)
        }
        return log.copy(shares = shares)
    }

    // Function that says how much saved time has not been given to anything yet. It is never
    // below nothing, though a bad evening can leave less saved than has been given.
    fun left(log: ActivityLog, savedMillis: Long): Long = maxOf(0L, savedMillis - log.shares.sumOf { it.millis })

    // Function that adds up what each activity has been given.
    // Variables:
    // fromDay is the first day to count, as a date key, or null for all of them.
    // Returns each activity that was given any, in the order of their colours.
    fun totals(log: ActivityLog, fromDay: String?): List<Pair<Activity, Long>> =
        log.activities.sortedBy { it.id }.map { activity ->
            activity to log.shares.filter { it.activity == activity.id && (fromDay == null || it.day >= fromDay) }
                .sumOf { it.millis }
        }.filter { it.second > 0L }

    // Function that turns where a slider was let go into minutes to give.
    // Variables:
    // raw is the slider's value, in minutes.
    // room is the most that can be given: what is left once the other activities have theirs.
    // Returns a round number of minutes, or all of the room at the far end, however odd that is.
    fun minutes(raw: Float, room: Long): Long {
        val step = when {
            room <= 240L -> 5L
            room <= 1_200L -> 15L
            else -> 30L
        }
        if (raw >= room - step / 2f) return maxOf(0L, room)
        return (Math.round(raw / step) * step).coerceIn(0L, maxOf(0L, room))
    }
}
