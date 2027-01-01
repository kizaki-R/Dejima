// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WatchList
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.prefs.HookContract
import com.kizakiworks.dejima.prefs.ListSetting
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Whether HyperOS limited Play services when it was asked, or null when the system knows no such limit. */
internal fun wasLimited(answer: Sequence<String>): Boolean? =
    answer.mapNotNull { LIMIT.find(it)?.groupValues?.get(1)?.toBoolean() }.lastOrNull()

/**
 * HyperOS notes why it stopped an app, for example "stop some.app due to SwipeUpClean". A user who presses the button in
 * the settings leaves "from process" instead, and that is respected, as is everything nobody can tell.
 *
 * @param reasons why the processes of the app ended, the latest first. Only those that begin with "stop" ended the app.
 */
internal fun wasCleanedAway(reasons: List<String?>): Boolean =
    reasons.firstOrNull { it?.startsWith("stop ") == true }?.trimEnd()?.endsWith("Clean") == true

private val LIMIT = Regex("""mGmsLimitEnabled\s*:\s*(true|false)""")

/**
 * What the app itself can still do for notifications while Shizuku is not running. It is less than what the background
 * part does, and it needs a permission that Shizuku grants once.
 *
 * Mainland HyperOS freezes Play services about a minute after the screen goes off, although its own exceptions name
 * them: a limit made for them takes them off the list first. Seen on HyperOS 4: with that limit off and Play services
 * back on the list they were not frozen in this way again. Both last until the phone restarts. When it runs on battery
 * the system has a second way to freeze them, which nothing here reaches.
 */
@Singleton
class StandIn @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val flags: AppFlags,
    private val originals: Originals,
    private val modes: ModeStore,
    private val shizuku: ShizukuConnection,
    private val devices: DeviceRepository,
    private val executor: ModeAwareExecutor,
) {
    private val lock = Mutex()
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("stand_in", Context.MODE_PRIVATE)

    private val protectsGoogle get() = originals.entries.any { entry ->
        entry.target == "1" && (entry.cell as? SettingListItemCell)?.let { it.item == GMS && it.list.key == ListSetting.HYPEROS_NO_FREEZE } == true
    }
    private val wakes get() = flags.tasks.apps(WatchList.WAKE)
    // Made for the way HyperOS freezes apps. Not tried on any other system.
    private val isWanted get() = modes.mode.value == WorkingMode.BASIC && devices.info.romId == "hyperos" && (flags.tasks.connection || wakes.isNotEmpty() || protectsGoogle)
    private val isAllowed get() = context.checkSelfPermission(Manifest.permission.DUMP) == PackageManager.PERMISSION_GRANTED

    /** What it did, for the report. Kept, because the app does not run in between. */
    fun events(): List<String> = prefs.getString(EVENTS, null)?.lines().orEmpty()

    /** While Shizuku is there. Afterwards nobody could grant this. */
    suspend fun prepare() {
        if (isWanted && !isAllowed) executor.exec(Command("pm", "grant", "--user", "0", context.packageName, Manifest.permission.DUMP))
        plan()
    }

    /** Rings only once something else has woken the phone, even while Android lets it doze. */
    private fun plan(delayMs: Long = INTERVAL_MS) {
        val ring = PendingIntent.getBroadcast(context, 0, Intent(context, StandInReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (isWanted) alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + delayMs, ring) else alarms.cancel(ring)
    }

    /** Does nothing while Shizuku is there to do it better. */
    suspend fun work() = lock.withLock {
        // First of all, because HyperOS may freeze the app at any moment.
        plan()
        if (!isWanted) return@withLock
        // A process that was just started for this has not heard from Shizuku yet.
        if (withTimeoutOrNull(REPORT_MS) { shizuku.shizukuState.first { it == ShizukuState.READY } } != null) return@withLock plan(REST_MS)
        if (!isAllowed) return@withLock note("not allowed to ask the system")
        withContext(Dispatchers.IO) {
            val done = listOfNotNull(
                if (protectsGoogle) keepGoogleAwake() else null,
                if (flags.tasks.connection) checkConnection() else null,
                if (wakes.isNotEmpty() && Build.VERSION.SDK_INT >= 30) startCleanedAway() else null,
            )
            note(done.joinToString())
        }
    }

    /** Once Shizuku is back, HyperOS may go by its list of exceptions again, which Dejima can write then. */
    suspend fun handBack() = withContext(Dispatchers.IO) {
        if (prefs.getInt(LIFTED, -1) != devices.bootCount) return@withContext
        ask("IM", "GMS", "enable")
        prefs.edit(commit = true) { remove(LIFTED) }
        note("handed back to Shizuku")
    }

    private fun keepGoogleAwake(): String {
        val limited = ask("IM", "GMS", "disable") ?: return "this system has no limit for Play services"
        if (!limited && prefs.getInt(LIFTED, -1) == devices.bootCount) return "Play services still without limit"
        listOf(GMS, GSF, HookContract.APPLICATION_ID).forEach { ask("LM", "add", it) }
        prefs.edit(commit = true) { putInt(LIFTED, devices.bootCount) }
        return "took the limit off Play services"
    }

    /** @return see [wasLimited]. The system answers with the state before the change. */
    private fun ask(vararg what: String): Boolean? = runCatching {
        val process = ProcessBuilder(listOf("dumpsys", "greezer") + what).redirectErrorStream(true).start()
        process.outputStream.close()
        // The answer is long, and the program only ends once all of it was read.
        process.inputStream.bufferedReader().useLines(::wasLimited).also { if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroy() }
    }.onFailure { Log.w(LogFollower.LOG_TAG, "stand-in", it) }.getOrNull()

    private fun checkConnection(): String {
        // Frozen while the screen is off, Play services get no broadcast, but asking for a provider wakes them.
        runCatching { context.contentResolver.acquireUnstableContentProviderClient(FONTS)?.close() }.onFailure { Log.w(LogFollower.LOG_TAG, "stand-in", it) }
        context.sendBroadcast(Intent(ConnectionReminder.ACTION).setPackage(GMS))
        return "asked Play services to check"
    }

    /** Which apps these are is nobody's business. */
    @RequiresApi(30)
    private fun startCleanedAway(): String? {
        val activities = context.getSystemService(ActivityManager::class.java)
        val away = wakes.filter { pkg ->
            isStopped(pkg) && runCatching { wasCleanedAway(activities.getHistoricalProcessExitReasons(pkg, 0, REASONS).map { it.description }) }.getOrDefault(false)
        }
        if (away.isEmpty()) return null
        val entries = away.mapNotNull(::entry)
        entries.forEach { context.sendBroadcast(Intent(WAKE).setComponent(it).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)) }
        return "called ${entries.size} of ${away.size} apps that HyperOS had cleaned away"
    }

    private fun isStopped(pkg: String) =
        runCatching { context.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_STOPPED != 0 }.getOrDefault(false)

    /** Parts of Android's own libraries that are made to be called by tools. Nothing of the app itself is touched. */
    private fun entry(pkg: String): ComponentName? = ENTRIES.map { ComponentName(pkg, it) }.firstOrNull { name ->
        runCatching { context.packageManager.getReceiverInfo(name, 0) }.getOrNull()?.let { it.exported && it.permission == Manifest.permission.DUMP } == true
    }

    private fun note(text: String) {
        if (text.isEmpty()) return
        val line = "${SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(Date())} $text"
        prefs.edit(commit = true) { putString(EVENTS, (events() + line).takeLast(MAX_EVENTS).joinToString("\n")) }
    }

    companion object {
        const val INTERVAL_MS = ConnectionReminder.INTERVAL_MS

        /** Only to notice that Shizuku has stopped. */
        const val REST_MS = 30 * 60_000L
        private const val REPORT_MS = 3_000L
        private const val REASONS = 5
        private const val MAX_EVENTS = 100
        private const val EVENTS = "events"
        private const val LIFTED = "lifted"
        private const val WAKE = "com.kizakiworks.dejima.WAKE"
        private const val GMS = "com.google.android.gms"
        private const val GSF = "com.google.android.gsf"

        /** Documented by Google and open to every app. */
        private const val FONTS = "com.google.android.gms.fonts"
        private val ENTRIES = listOf("androidx.profileinstaller.ProfileInstallReceiver", "androidx.work.impl.diagnostics.DiagnosticsReceiver")
    }
}

@AndroidEntryPoint
class StandInReceiver : BroadcastReceiver() {
    @Inject lateinit var standIn: StandIn

    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                runCatching { standIn.work() }.onFailure { Log.w(LogFollower.LOG_TAG, "stand-in", it) }
            } finally {
                result.finish()
            }
        }
    }
}
