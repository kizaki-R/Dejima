// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.kizakiworks.dejima.privilege.R as PrivilegeR

/** Looks for a new version once a day, tells the user about each one once, and keeps it at hand for the first page. */
@Singleton
class UpdateWatch @Inject constructor(@param:ApplicationContext private val context: Context, private val updater: AppUpdate) {
    // The app may run before the first unlock after a start.
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val lock = Mutex()
    private val own: String get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    private val _on = MutableStateFlow(!prefs.getBoolean(OFF, false))
    val on: StateFlow<Boolean> = _on.asStateFlow()
    private val _offer = MutableStateFlow(offer())

    /** The version to offer, or null when there is none or the user does not want it. */
    val offer: StateFlow<Release?> = _offer.asStateFlow()

    fun set(on: Boolean) {
        prefs.edit { putBoolean(OFF, !on) }
        _on.value = on
        plan()
        if (!on) manager.cancel(ID)
        _offer.value = offer()
    }

    /** Keeps the daily look going. Does nothing when it is planned already. */
    fun plan() {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (!_on.value) return scheduler.cancel(JOB_ID)
        if (scheduler.getPendingJob(JOB_ID) != null) return
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java)).setPeriodic(DAY_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build(),
        )
    }

    /**
     * Without a connection nothing is said, and the next chance is taken.
     *
     * @param visible the user is looking at the app and does not need a notification
     */
    suspend fun look(visible: Boolean) = lock.withLock {
        if (_on.value && UpdateRules.isDue(prefs.getLong(LOOKED, 0), System.currentTimeMillis())) {
            try {
                found(updater.latest())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withLock
            }
        }
        val release = _offer.value ?: return@withLock
        if (prefs.getString(TOLD, null) == release.version) return@withLock
        if (visible || tell(release)) prefs.edit { putString(TOLD, release.version) }
    }

    /** Also takes what the user found by hand. */
    fun found(release: Release?) {
        prefs.edit {
            putLong(LOOKED, System.currentTimeMillis())
            putString(FOUND, release?.version)
        }
        _offer.value = offer()
    }

    fun skip(release: Release) {
        prefs.edit { putString(SKIPPED, release.version) }
        manager.cancel(ID)
        _offer.value = offer()
    }

    private fun offer(): Release? = UpdateRules.offer(prefs.getString(FOUND, null), prefs.getString(SKIPPED, null), own)
        ?.takeIf { _on.value }?.let { UpdateRules.named(it, AppUpdate.PROJECT) }

    /** @return false when the user does not allow notifications, so that it can be said later */
    private fun tell(release: Release): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = Intent(ACTION_SHOW).setClassName(context, "com.kizakiworks.dejima.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        manager.notify(
            ID,
            Notification.Builder(context, CHANNEL).setSmallIcon(PrivilegeR.drawable.ic_restore_notice).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setContentTitle(context.getString(R.string.update_notice_title, release.version))
                .setContentText(context.getString(R.string.update_notice_text)).build(),
        )
        return true
    }

    companion object {
        /** Opens Dejima with the new version on screen. */
        const val ACTION_SHOW = "com.kizakiworks.dejima.action.SHOW_UPDATE"
        private const val JOB_ID = 4204
        private const val ID = 3
        private const val DAY_MS = 24 * 60 * 60_000L
        private const val CHANNEL = "update"
        private const val OFF = "off"
        private const val LOOKED = "looked"
        private const val FOUND = "found"
        private const val SKIPPED = "skipped"
        private const val TOLD = "told"
    }
}

@AndroidEntryPoint
class UpdateJob : JobService() {
    @Inject lateinit var watch: UpdateWatch
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onStartJob(params: JobParameters): Boolean {
        scope.launch {
            watch.look(visible = false)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        scope.coroutineContext.cancelChildren()
        return false
    }
}
