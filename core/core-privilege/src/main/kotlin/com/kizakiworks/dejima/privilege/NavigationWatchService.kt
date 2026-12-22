package com.kizakiworks.dejima.privilege

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.Keep
import com.topjohnwu.superuser.ipc.RootService
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * What HONOR's navigation bar does when it is held. Seen on MagicOS 11: it always calls the YOYO assistant, and Circle
 * to Search, which is built in, is switched off for mainland systems in the code. With YOYO disabled only a line in the
 * log is left, and that line is what this waits for.
 */
object HonorNavigation {
    const val YOYO = "com.hihonor.magicvoice"
    const val SYSTEM_UI = "com.android.systemui"
    private const val TAG = "HwNavigationHandle"
    private const val HELD = "Long press detected end"

    fun isHeld(line: String) = line.trim() == HELD

    /** Any app may write a line under any tag, so only those of the system interface count. */
    fun logCommand(systemUiUid: Int, sinceMs: Long): List<String> = listOf(
        "logcat", "-b", "main", "-v", "raw",
        // Without a start time the log begins with old lines, which would count as a new press.
        "-T", String.format(Locale.ROOT, "%d.%03d", sinceMs / 1000, sinceMs % 1000),
        "--uid=$systemUiUid", "-s", "$TAG:I",
    )

    /** A reader that keeps ending right away is started less and less often. */
    fun nextPause(previousMs: Long, ranMs: Long): Long = if (ranMs > 60_000) 1_000 else (previousMs * 2).coerceIn(1_000, 60_000)
}

/** Lives in the Shizuku or root process, so it keeps working after the phone has closed the app. */
open class NavigationWatchImpl internal constructor(private val context: Context, private val ownerUid: Int) : INavigationWatch.Stub() {
    @Volatile private var running = true
    @Volatile private var reader: java.lang.Process? = null
    private val worker = thread(name = "dejima-navigation", isDaemon = true) { watch() }

    private fun checkCaller() {
        val caller = Binder.getCallingUid()
        if (caller != ownerUid && caller != Process.myUid()) throw SecurityException("caller $caller is not the owner")
    }

    override fun isWatching(): Boolean {
        checkCaller()
        return running && worker.isAlive
    }

    override fun destroy() {
        checkCaller()
        stop()
        exitProcess(0)
    }

    internal fun stop() {
        running = false
        reader?.destroy()
        worker.interrupt()
    }

    private fun watch() {
        var pause = 0L
        while (running) {
            val started = SystemClock.elapsedRealtime()
            runCatching(::follow).onFailure { if (running) Log.w(LOG_TAG, "log reader failed", it) }
            pause = HonorNavigation.nextPause(pause, SystemClock.elapsedRealtime() - started)
            if (running) try { Thread.sleep(pause) } catch (_: InterruptedException) { return }
        }
    }

    private fun follow() {
        val uid = context.packageManager.getPackageUid(HonorNavigation.SYSTEM_UI, 0)
        val process = ProcessBuilder(HonorNavigation.logCommand(uid, System.currentTimeMillis())).redirectErrorStream(true).start()
        reader = process
        try {
            // Stopping may have come before there was anything to stop.
            if (!running) return
            process.inputStream.bufferedReader().useLines { lines ->
                lines.filter(HonorNavigation::isHeld).forEach { runCatching(::onHeld).onFailure { Log.w(LOG_TAG, "not started", it) } }
            }
        } finally {
            process.destroy()
        }
    }

    private fun onHeld() {
        // While YOYO is on it answers the press itself.
        if (runCatching { context.packageManager.getApplicationInfo(HonorNavigation.YOYO, 0).enabled }.getOrDefault(false)) return
        if (runCatching { context.getSystemService(KeyguardManager::class.java).isKeyguardLocked }.getOrDefault(false)) return
        if (CircleToSearch.start() == CircleToSearch.Result.STARTED) return
        // The app tries once more and tells the user what is missing.
        ProcessBuilder("cmd", "activity", "start-activity", "-n", "${context.packageName}/$ACTIVITY").redirectErrorStream(true).start()
            .apply { inputStream.use { it.readBytes() } }.waitFor()
    }

    private companion object {
        const val LOG_TAG = "Dejima"
        const val ACTIVITY = "com.kizakiworks.dejima.search.CircleToSearchActivity"
    }
}

/** Entry point Shizuku creates in its own process. */
@Keep
class ShizukuNavigationWatch @Keep constructor(context: Context) : NavigationWatchImpl(context, context.applicationInfo.uid)

class NavigationWatchRootService : RootService() {
    private var watch: NavigationWatchImpl? = null

    override fun onBind(intent: Intent): IBinder =
        watch ?: NavigationWatchImpl(this, applicationInfo.uid).also { watch = it }

    /** Keeps the one watch when the app comes back. */
    override fun onUnbind(intent: Intent): Boolean = true

    override fun onDestroy() {
        watch?.stop()
    }
}
