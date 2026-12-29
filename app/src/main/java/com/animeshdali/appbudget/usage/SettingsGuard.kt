// Decides whether a proposed change to the settings is allowed while the lock is on.
// Input  is the committed settings, the proposed settings and the clock.
// Output is a verdict, with a plain-words reason for every refusal.
// The rule is one sentence: while locked, settings may be made stricter but never looser.
// This file holds no Android classes, so every rule is unit tested on the JVM.
package com.animeshdali.appbudget.usage

// The answer to a proposed change.
// Variables:
// allowed says whether the change may be saved.
// refusals lists, in the user's words, each part of the change that was refused.
data class GuardVerdict(
    val allowed: Boolean,
    val refusals: List<String> = emptyList(),
)

object SettingsGuard {

    // Function that checks a proposed change against the lock.
    // Every refusal is collected rather than returning on the first, so the user is told
    // everything that is wrong with the change at once.
    // Variables:
    // committed is what is saved now.
    // proposed is what the user wants to save.
    // nowMillis is the current time.
    // Returns the verdict.
    fun check(committed: BudgetSettings, proposed: BudgetSettings, nowMillis: Long): GuardVerdict {
        // Step 1: With the lock expired or never set, anything goes.
        if (!committed.isLockedAt(nowMillis)) {
            return GuardVerdict(allowed = true)
        }

        val refusals = mutableListOf<String>()

        // Step 2: Apps may be added to the watched set but not taken out of it.
        val removed = committed.watchedPackages - proposed.watchedPackages
        if (removed.isNotEmpty()) {
            refusals.add("Apps cannot be taken off the list while the lock is on: ${removed.sorted().joinToString(", ")}")
        }

        // Step 3: Budgets may shrink but not grow. Taking a limit away is growth.
        refusals.addAll(budgetRefusals("daily", committed.dailyBudgetMillis, proposed.dailyBudgetMillis))
        refusals.addAll(budgetRefusals("weekly", committed.weeklyBudgetMillis, proposed.weeklyBudgetMillis))

        // Step 4: The window may widen but not narrow, because narrowing it leaves hours
        // of the evening unlimited.
        if (proposed.windowStartMinuteOfDay > committed.windowStartMinuteOfDay) {
            refusals.add("The window cannot start later while the lock is on")
        }
        if (proposed.windowEndMinuteOfDay < committed.windowEndMinuteOfDay) {
            refusals.add("The window cannot end earlier while the lock is on")
        }

        // Step 5: The week cannot be moved. Shifting which day a week starts on would roll
        // the weekly total back to zero, which is the lock's whole point defeated.
        if (proposed.weekStartsOnMonday != committed.weekStartsOnMonday) {
            refusals.add("The day the week starts on cannot change while the lock is on")
        }

        // Step 6: The lock may be extended but never cut short.
        if (proposed.lockedUntilMillis < committed.lockedUntilMillis) {
            refusals.add("The lock cannot be ended early. It runs out on its own.")
        }

        return GuardVerdict(allowed = refusals.isEmpty(), refusals = refusals)
    }

    // Function that checks one budget for loosening.
    // A negative budget means no limit at all, which is looser than any real number, so the
    // two cases are compared separately rather than by their numbers.
    // Variables:
    // label names the budget in the refusal text.
    // committedMillis is the saved allowance.
    // proposedMillis is the wanted allowance.
    // Returns the refusals, empty when the change is fine.
    private fun budgetRefusals(label: String, committedMillis: Long, proposedMillis: Long): List<String> {
        val committedHasLimit = committedMillis >= 0
        val proposedHasLimit = proposedMillis >= 0

        if (committedHasLimit && !proposedHasLimit) {
            return listOf("The $label limit cannot be removed while the lock is on")
        }
        if (committedHasLimit && proposedHasLimit && proposedMillis > committedMillis) {
            return listOf("The $label limit cannot be raised while the lock is on")
        }
        // Adding a limit where there was none, or lowering one, is stricter. Allowed.
        return emptyList()
    }

    // Function that reports whether the service itself may be switched off.
    // Switching it off would stop all blocking, so it counts as the loosest change there is.
    // Variables:
    // committed is what is saved now.
    // nowMillis is the current time.
    // Returns true when the user may stop the service from inside the app.
    fun mayStopService(committed: BudgetSettings, nowMillis: Long): Boolean =
        !committed.isLockedAt(nowMillis)
}
