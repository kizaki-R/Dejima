// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Says that something was put back after a restart. Shows nothing unless the user allowed notifications. */
@Singleton
class RestoreNotice @Inject constructor(@param:ApplicationContext private val context: Context) {
    fun show() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.restore_notice_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_restore_notice).setContentIntent(open).setAutoCancel(true)
                .setContentTitle(context.getString(R.string.restore_notice_title)).setContentText(context.getString(R.string.restore_notice_text))
                .setStyle(Notification.BigTextStyle().bigText(context.getString(R.string.restore_notice_text))).build(),
        )
    }

    private companion object {
        const val CHANNEL = "restore"
        const val ID = 1
    }
}
