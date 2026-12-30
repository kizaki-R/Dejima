// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.notices

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.kizakiworks.dejima.privilege.AppFlags
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Hides the permanent developer notices. Every other notification is ignored and nothing is stored. */
@AndroidEntryPoint
class NoticeListener : NotificationListenerService() {
    @Inject lateinit var flags: AppFlags

    override fun onListenerConnected() {
        flags.onNoticesChanged = ::update
        update()
    }

    override fun onListenerDisconnected() {
        flags.onNoticesChanged = null
    }

    private fun update() {
        runCatching {
            if (flags.isOn(AppFlags.DEVELOPER_NOTICES)) activeNotifications.forEach(::handle)
            // They would stay away until their time is up, even after this service is gone.
            else snoozedNotifications.filter(::matches).forEach { snoozeNotification(it.key, WAKE_MS) }
        }.onFailure { Log.w("Dejima", "notices", it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    private fun handle(sbn: StatusBarNotification) {
        if (!flags.isOn(AppFlags.DEVELOPER_NOTICES) || !matches(sbn)) return
        // Permanent notices cannot be dismissed, only put to sleep.
        if (sbn.isClearable) cancelNotification(sbn.key) else snoozeNotification(sbn.key, SNOOZE_MS)
    }

    private fun matches(sbn: StatusBarNotification) = DeveloperNotices.matches(sbn.packageName, sbn.notification.channelId, sbn.id)

    private companion object {
        const val SNOOZE_MS = 24 * 60 * 60 * 1000L
        const val WAKE_MS = 1_000L
    }
}

internal object DeveloperNotices {
    private val PACKAGES = setOf("android", "com.android.settings", "com.android.systemui")
    private val CHANNEL = Regex("^DEVELOPER(_IMPORTANT)?$|adb|usb_debug|develop(er|ment)", RegexOption.IGNORE_CASE)

    /**
     * ColorOS 16 posts its own ones, for the developer options and USB debugging, in a channel that also carries other
     * notices such as the choice of what USB is used for.
     */
    private const val OPLUS_PACKAGE = "com.android.systemui"
    private const val OPLUS_CHANNEL = "INS"
    private val OPLUS_IDS = setOf(10002, 10004)

    fun matches(pkg: String, channel: String?, id: Int) = when {
        pkg !in PACKAGES || channel == null -> false
        pkg == OPLUS_PACKAGE && channel == OPLUS_CHANNEL -> id in OPLUS_IDS
        else -> CHANNEL.containsMatchIn(channel)
    }
}
