// Writes everything that is known about the time saved as plain text, and reads it back.
// Input  is the progress, or the text of a file.
// Output is the text, or the progress.
//
// The limits and the lock are left out on purpose. The file can be edited by anyone, and
// neither may be got round by editing one.
//
// The text looks like this, one fact to a line:
//   danfe-watch-progress 1
//   started 2026-12-29
//   usual 3;com.instagram.android=0,0,...
//   total 2026-12-31 5400000 1200000 3
//   day 2026-12-31 600000 1800000 com.instagram.android=1800000
//   activity 0 shown Working out
//   share 2026-12-31 0 1200000
//
// This file holds no Android classes, so every rule is unit tested on the JVM.
package com.animeshdali.appbudget.usage

import java.time.LocalDate
import java.time.format.DateTimeParseException

// Variables:
// started is the first day with the app, as a date key.
// usual is how the phone was used before it, as SavedTime writes it, or null when not known.
// soFar is the running total, days is each day in it, and log is where the time went.
data class Progress(
    val started: String,
    val usual: String?,
    val soFar: SavedSoFar,
    val days: List<DaySaved>,
    val log: ActivityLog,
) {
    // Nothing is worth keeping until a day has finished or some time has been given away.
    val worthKeeping: Boolean get() = soFar.days > 0 || log.shares.isNotEmpty()
}

object ProgressText {

    private const val NAME = "danfe-watch-progress"
    private const val VERSION = 1

    fun write(progress: Progress): String = buildString {
        append("# Danfe Watch keeps your saved time here. To put it back, open the app's menu and restore it.\n")
        append("$NAME $VERSION\n")
        append("started ${progress.started}\n")
        progress.usual?.let { append("usual $it\n") }
        val sum = progress.soFar
        append("total ${sum.through ?: "-"} ${sum.savedMillis} ${sum.usedMillis} ${sum.days}\n")
        append(writeDays(progress.days))
        append(writeLog(progress.log))
    }

    // Function that reads a file back.
    // Returns the progress, or null when any of it is not as write would have made it. Half a
    //   file is refused rather than quietly restoring half of someone's progress.
    fun read(text: String): Progress? = trying {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val head = lines.first().split(" ")
        require(head[0] == NAME && head[1].toInt() in 1..VERSION)
        fun only(tag: String) = lines.filter { it.startsWith("$tag ") }.also { require(it.size <= 1) }
            .firstOrNull()?.removePrefix("$tag ")

        val started = date(only("started")!!)
        val usual = only("usual")?.also { requireNotNull(SavedTime.read(it)) }
        val (through, saved, used, count) = only("total")!!.split(" ").also { require(it.size == 4) }
        val soFar = SavedSoFar(if (through == "-") null else date(through), saved.toLong(), used.toLong(), count.toInt())
        require(soFar.days >= 0 && soFar.usedMillis >= 0L)
        val days = readDays(lines.filter { it.startsWith("day ") }.joinToString("\n"))!!
        val log = readLog(lines.filter { it.startsWith("activity ") || it.startsWith("share ") }.joinToString("\n"))!!
        Progress(started, usual, soFar, days, log)
    }

    fun writeDays(days: List<DaySaved>): String = days.joinToString("") { d ->
        val apps = d.byApp.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
        "day ${d.day} ${d.usedMillis} ${d.savedMillis} $apps".trimEnd() + "\n"
    }

    // Returns the days, oldest first, or null when a line is not one that writeDays made.
    fun readDays(text: String): List<DaySaved>? = trying {
        lines(text).map { line ->
            val parts = line.split(" ")
            require(parts[0] == "day" && parts.size in 4..5)
            val apps = parts.getOrNull(4)?.split(",")?.associate {
                val (name, saved) = it.split("=")
                name to saved.toLong()
            }.orEmpty()
            DaySaved(date(parts[1]), parts[2].toLong(), parts[3].toLong(), apps)
        }.sortedBy { it.day }.also { days -> require(days.distinctBy { it.day }.size == days.size) }
    }

    fun writeLog(log: ActivityLog): String =
        log.activities.joinToString("") { "activity ${it.id} ${if (it.shown) "shown" else "hidden"} ${it.name}\n" } +
            log.shares.joinToString("") { "share ${it.day} ${it.activity} ${it.millis}\n" }

    // Returns the record, or null when a line is not one that writeLog made.
    fun readLog(text: String): ActivityLog? = trying {
        val (names, given) = lines(text).partition { it.startsWith("activity ") }
        val activities = names.map { line ->
            val (_, id, shown, name) = line.split(" ", limit = 4)
            require(shown == "shown" || shown == "hidden")
            require(id.toInt() in 0 until Activities.MOST && Activities.tidy(name) == name && name.isNotEmpty())
            Activity(id.toInt(), name, shown == "shown")
        }
        require(activities.distinctBy { it.id }.size == activities.size)
        val shares = given.map { line ->
            val parts = line.split(" ")
            require(parts[0] == "share" && parts.size == 4)
            Share(date(parts[1]), parts[2].toInt(), parts[3].toLong()).also { share ->
                require(share.millis > 0L && activities.any { it.id == share.activity })
            }
        }
        ActivityLog(activities, shares)
    }

    private fun lines(text: String) = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    private fun date(text: String): String = LocalDate.parse(text).toString()

    // Function that gives null for anything malformed, whichever way it was malformed.
    private fun <T> trying(read: () -> T): T? = try {
        read()
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    } catch (e: NoSuchElementException) {
        null
    } catch (e: NullPointerException) {
        null
    } catch (e: DateTimeParseException) {
        null
    }
}
