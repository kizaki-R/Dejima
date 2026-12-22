package com.kizakiworks.dejima

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kizakiworks.dejima.privilege.MaintenanceJob

/** Puts back temporary changes and renews background work. Never opens the app or shows anything. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        MaintenanceJob.schedule(context)
    }
}
