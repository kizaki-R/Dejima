package com.kizakiworks.dejima.notices

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.kizakiworks.dejima.privilege.AppFlags
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Hides the permanent developer notices. Every other notification is ignored and nothing is stored. */
@AndroidEntryPoint
class NoticeListener : NotificationListenerService() {
    @Inject lateinit var flags: AppFlags

    override fun onListenerConnected() {
        runCatching { activeNotifications }.getOrNull()?.forEach(::handle)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    private fun handle(sbn: StatusBarNotification) {
        if (!flags.isOn(AppFlags.DEVELOPER_NOTICES) || !DeveloperNotices.matches(sbn.packageName, sbn.notification.channelId)) return
        // Permanent notices cannot be dismissed, only put to sleep.
        if (sbn.isClearable) cancelNotification(sbn.key) else snoozeNotification(sbn.key, SNOOZE_MS)
    }

    private companion object { const val SNOOZE_MS = 24 * 60 * 60 * 1000L }
}

internal object DeveloperNotices {
    private val PACKAGES = setOf("android", "com.android.settings", "com.android.systemui")
    private val CHANNEL = Regex("^DEVELOPER(_IMPORTANT)?$|adb|usb_debug|develop(er|ment)", RegexOption.IGNORE_CASE)

    fun matches(pkg: String, channel: String?) = pkg in PACKAGES && channel != null && CHANNEL.containsMatchIn(channel)
}
