package com.kizakiworks.dejima.privilege

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.util.Log
import androidx.annotation.Keep
import com.topjohnwu.superuser.ipc.RootService
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** Lives in the Shizuku or root process, so it keeps working after the phone has closed the app. */
open class BackgroundWatchImpl internal constructor(private val context: Context, private val ownerUid: Int) : IBackgroundWatch.Stub() {
    private var navigation: LogFollower? = null
    private var opened: LogFollower? = null
    private var traces: DeveloperTraces? = null
    private var handover: AssistantHandover? = null
    private var restorer: Thread? = null
    @Volatile private var developerApps = emptySet<String>()
    @Volatile private var accessibilityApps = emptySet<String>()

    private fun checkCaller() {
        val caller = Binder.getCallingUid()
        if (caller != ownerUid && caller != Process.myUid()) throw SecurityException("caller $caller is not the owner")
    }

    @Synchronized
    override fun configure(
        navigation: Boolean, developerApps: List<String>, accessibilityApps: List<String>, assistants: List<String>, assistantTarget: String,
        stateFile: String, finished: Long,
    ): String? {
        checkCaller()
        if (assistants.isEmpty()) {
            handover?.stop()
            handover = null
        } else {
            (handover ?: AssistantHandover(context, ::run).also { handover = it }).configure(assistants.toSet(), assistantTarget)
        }
        if (navigation && this.navigation?.isAlive != true) {
            this.navigation = LogFollower("navigation", ::navigationCommand) { if (HonorNavigation.isHeld(it)) onHeld() }
        } else if (!navigation) {
            this.navigation?.stop()
            this.navigation = null
        }
        val wanted = developerApps.isNotEmpty() || accessibilityApps.isNotEmpty()
        val hiding = wanted && canPutBackAfterRestart()
        this.developerApps = if (hiding) developerApps.toSet() else emptySet()
        this.accessibilityApps = if (hiding) accessibilityApps.toSet() else emptySet()
        // Also picks up what an earlier process could not finish.
        val traces = traces ?: DeveloperTraces(CommandSettings, File(stateFile), finished, ::mayStopAdb).also { traces = it }
        if (hiding && opened?.isAlive != true) {
            opened = LogFollower("opened", { DeveloperTraces.logCommand(System.currentTimeMillis(), Build.VERSION.SDK_INT) }, ::onOpened)
        } else if (!hiding) {
            opened?.stop()
            opened = null
            traces.restore()
        }
        if (traces.isHiding) restoreWhenIdle(traces)
        return if (wanted && !hiding) "the app may not change system settings, so nothing could be put back after a restart" else null
    }

    /**
     * If the phone restarts while USB debugging is hidden, Shizuku cannot start and only the app itself is left to put
     * it back. It keeps this permission over a restart.
     */
    private fun canPutBackAfterRestart(): Boolean {
        fun granted() = context.packageManager.checkPermission(Manifest.permission.WRITE_SECURE_SETTINGS, context.packageName) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted()) run(listOf("pm", "grant", "--user", "0", context.packageName, Manifest.permission.WRITE_SECURE_SETTINGS))
        return granted()
    }

    @Synchronized
    override fun isWatching(): Boolean {
        checkCaller()
        return (listOfNotNull(navigation, opened).map { it.isAlive } + listOfNotNull(handover?.isAlive)).let { all -> all.isNotEmpty() && all.all { it } }
    }

    override fun destroy() {
        checkCaller()
        stop()
        exitProcess(0)
    }

    @Synchronized
    internal fun stop() {
        navigation?.stop()
        opened?.stop()
        handover?.stop()
        restorer?.interrupt()
        traces?.restore()
    }

    private fun navigationCommand(): List<String> {
        val uid = context.packageManager.getPackageUid(HonorNavigation.SYSTEM_UI, 0)
        return HonorNavigation.logCommand(uid, System.currentTimeMillis())
    }

    private fun onHeld() {
        // While YOYO is on it answers the press itself.
        if (runCatching { context.packageManager.getApplicationInfo(HonorNavigation.YOYO, 0).enabled }.getOrDefault(false)) return
        if (runCatching { context.getSystemService(KeyguardManager::class.java).isKeyguardLocked }.getOrDefault(false)) return
        if (CircleToSearch.start() == CircleToSearch.Result.STARTED) return
        // The app tries once more and tells the user what is missing.
        run(listOf("cmd", "activity", "start-activity", "-n", "${context.packageName}/$ACTIVITY"))
    }

    private fun onOpened(line: String) {
        val pkg = DeveloperTraces.openedApp(line) ?: return
        val developer = pkg in developerApps
        val accessibility = pkg in accessibilityApps
        if (!developer && !accessibility) return
        val traces = traces ?: return
        traces.hide(developer, accessibility)
        if (traces.isHiding) restoreWhenIdle(traces)
    }

    @Synchronized
    private fun restoreWhenIdle(traces: DeveloperTraces) {
        if (restorer?.isAlive == true) return
        restorer = thread(name = "dejima-restore", isDaemon = true) {
            val power = context.getSystemService(PowerManager::class.java)
            try {
                while (traces.isHiding) {
                    if (power.isInteractive) traces.hideAgain() else traces.restore()
                    Thread.sleep(IDLE_CHECK_MS)
                }
            } catch (_: InterruptedException) {
                // Whoever stops this puts everything back itself.
            }
        }
    }

    /** As root nothing depends on it. Otherwise the wireless kind has to keep the service alive. */
    private fun mayStopAdb() = Process.myUid() == 0 || CommandSettings.read("global/adb_wifi_enabled") == "1"

    /** The settings program works with the identity of this process, which the app's own access does not. */
    private object CommandSettings : TraceSettings {
        override fun read(key: String): String? =
            run(listOf("settings", "--user", "0", "get", key.substringBefore('/'), key.substringAfter('/')))?.trim()

        override fun write(key: String, value: String): Boolean =
            run(listOf("settings", "--user", "0", "put", key.substringBefore('/'), key.substringAfter('/'), value)) != null
    }

    private companion object {
        const val ACTIVITY = "com.kizakiworks.dejima.search.CircleToSearchActivity"
        const val IDLE_CHECK_MS = 2_000L

        /** @return what the program printed, or null when it failed */
        fun run(argv: List<String>): String? = runCatching {
            val process = ProcessBuilder(argv).redirectErrorStream(true).start()
            process.outputStream.close()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroy()
            text.takeIf { process.exitValue() == 0 }
        }.onFailure { Log.w(LogFollower.LOG_TAG, argv.first(), it) }.getOrNull()
    }
}

/** Entry point Shizuku creates in its own process. */
@Keep
class ShizukuBackgroundWatch @Keep constructor(context: Context) : BackgroundWatchImpl(context, context.applicationInfo.uid)

class BackgroundWatchRootService : RootService() {
    private var watch: BackgroundWatchImpl? = null

    override fun onBind(intent: Intent): IBinder =
        watch ?: BackgroundWatchImpl(this, applicationInfo.uid).also { watch = it }

    /** Keeps the one watch when the app comes back. */
    override fun onUnbind(intent: Intent): Boolean = true

    override fun onDestroy() {
        watch?.stop()
    }
}
