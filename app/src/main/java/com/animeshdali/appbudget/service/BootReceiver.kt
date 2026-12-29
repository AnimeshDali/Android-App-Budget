// Starts the service again after the phone restarts.
// Input  is the boot broadcast.
// Output is a started service, when the user had the limits on before the restart.
// Without this, restarting the phone would be the easiest way around the lock.
package com.animeshdali.appbudget.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.animeshdali.appbudget.data.Prefs

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // GUARD: only act on the boot broadcasts, never on anything else sent here.
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }

        if (Prefs(context).isServiceWanted()) {
            BudgetService.start(context)
        }
    }
}
