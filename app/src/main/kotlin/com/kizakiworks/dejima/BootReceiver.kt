// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kizakiworks.dejima.privilege.MaintenanceJob
import com.kizakiworks.dejima.privilege.StartReminderJob

/** Puts back temporary changes and renews background work. Never opens the app. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val updated = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        MaintenanceJob.schedule(context, updated)
        // HyperOS freezes the app after the first announcement and drops the second one.
        if (!updated) StartReminderJob.schedule(context)
    }

    private companion object {
        /** An update ends everything that ran with the old version. */
        val ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}
