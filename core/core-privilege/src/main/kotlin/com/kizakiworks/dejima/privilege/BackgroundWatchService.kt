// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.Keep
import com.kizakiworks.dejima.api.WatchList
import com.topjohnwu.superuser.ipc.RootService
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** Lives in the Shizuku or root process, so it keeps working after the phone has closed the app. */
open class BackgroundWatchImpl internal constructor(private val context: Context, private val ownerUid: Int) : IBackgroundWatch.Stub() {
    private val log = WatchLog()
    private var navigation: Watcher? = null
    private var homeButton: Watcher? = null
    private var powerKey: Watcher? = null
    private var heldKey: Watcher? = null
    private var connection: Watcher? = null
    private var lastPress = -POWER_COOLDOWN_MS
    @Volatile private var lastAnswer = -ANSWERED_MS
    @Volatile private var powerTarget = GOOGLE_APP
    private var opened: LogFollower? = null
    private var openedApps: OpenedApps? = null
    private var traces: DeveloperTraces? = null
    private var handover: AssistantHandover? = null
    private var stopped: StoppedApps? = null
    private var restorer: Thread? = null
    @Volatile private var developerApps = emptySet<String>()
    @Volatile private var accessibilityApps = emptySet<String>()
    @Volatile private var claim: WatchClaim? = null
    @Volatile private var systemGone = false
    private var isWakeRefused = false

    /** Kept, because nothing is reported for an object that was cleaned up. */
    private val system = runCatching { service("activity").apply { linkToDeath({ onSystemGone() }, 0) } }
        .onFailure { Log.w(LogFollower.LOG_TAG, "system", it) }.getOrNull()

    /**
     * When only the Android part of the phone restarts, this process lives on, but what it holds of the system is dead:
     * it would neither hear assistants nor notice that the screen is off. What is still hidden is put back from here,
     * because some brands do not tell every app that the phone has started.
     * Shizuku itself lives on as well and answers nobody until the user starts it anew, so the navigation bar, which
     * needs only the log and commands, is worth keeping until then. So is the connection check.
     */
    private fun onSystemGone() {
        systemGone = true
        log.add("watch", "Android restarted")
        opened?.stop()
        // The new system knows nothing of it.
        stopped?.stop()
        restorer?.interrupt()
        val traces = traces?.takeIf { it.isHiding }
        thread(name = "dejima-restart", isDaemon = true) {
            // Fails until the new system answers.
            while (traces?.isHiding == true) {
                leaveIfReplaced()
                traces.restore()
                Thread.sleep(IDLE_CHECK_MS)
            }
            if (listOf(navigation, homeButton, powerKey, connection).none { it?.isAlive == true }) leave()
        }
    }

    /** Ends without touching any setting. */
    private fun leave() {
        navigation?.stop()
        homeButton?.stop()
        powerKey?.stop()
        heldKey?.stop()
        connection?.stop()
        opened?.stop()
        pause.restore()
        panel.restore()
        exitProcess(0)
    }

    /** When Shizuku was started anew, nobody can reach or end this process any more, and both would answer. */
    private fun leaveIfReplaced() {
        if (claim?.isLost() == true) leave()
    }

    private fun checkCaller() {
        val caller = Binder.getCallingUid()
        if (caller != ownerUid && caller != Process.myUid()) throw SecurityException("caller $caller is not the owner")
    }

    @Synchronized
    override fun configure(
        navigation: Boolean, powerKey: Boolean, powerTarget: String, connection: Boolean, developerApps: List<String>, accessibilityApps: List<String>,
        assistants: List<String>, assistantTarget: String, wakeApps: List<String>, stateFile: String, finished: Long,
    ): String? {
        checkCaller()
        if (systemGone) leave()
        log.repeat(
            "watch",
            "uid ${Process.myUid()}, navigation $navigation, power key $powerKey $powerTarget, connection $connection, " +
                "hidden from ${developerApps.size} and ${accessibilityApps.size} apps, assistants $assistants, waking ${wakeApps.size} apps",
        )
        this.powerTarget = powerTarget.ifEmpty { GOOGLE_APP }
        claim = (claim ?: WatchClaim(File("$stateFile.owner"), "${Process.myPid()}-${SystemClock.elapsedRealtime()}")).also { it.take() }
        panel.prepare(File("$stateFile.assistant"))
        if (assistants.isEmpty()) {
            handover?.stop()
            handover = null
        } else {
            (handover ?: AssistantHandover(context, ::leaveIfReplaced, ::isPowerKeyAnswered, ::openGoogle, pages, { log.add("assistant", it) }, ::run).also { handover = it }).configure(assistants.toSet(), assistantTarget)
        }
        if (navigation && isPauseNeeded()) pause.prepare()
        if (navigation && this.navigation?.isAlive != true) {
            this.navigation = if (isHonor) {
                LogFollower("navigation", ::navigationCommand) { if (HonorNavigation.isHeld(it)) onHeld() }
            } else {
                InputFollower({ touchscreens() }) { log.repeat("navigation", it) }
            }
        } else if (!navigation) {
            this.navigation?.stop()
            this.navigation = null
        }
        // Both are needed: the line in the log is missing on some phones and with button navigation.
        if (navigation && isHonor && homeButton?.isAlive != true) {
            homeButton = InputFollower({ touchscreens() }) { log.repeat("navigation", it) }
        } else if (!navigation) {
            homeButton?.stop()
            homeButton = null
        }
        if (powerKey && isOplus && this.powerKey?.isAlive != true) {
            this.powerKey = LogFollower("power-key", { OplusPowerKey.logCommand(System.currentTimeMillis()) }) { if (OplusPowerKey.isHeld(it)) onPowerKey("the system log") }
        } else if (!powerKey) {
            this.powerKey?.stop()
            this.powerKey = null
        }
        if (powerKey && heldKey?.isAlive != true) {
            heldKey = InputFollower({ keys() }) { log.repeat("power-key", it) }
        } else if (!powerKey) {
            heldKey?.stop()
            heldKey = null
        }
        if (connection && this.connection?.isAlive != true) {
            this.connection = ConnectionReminder {
                leaveIfReplaced()
                log.add("connection", if (run(ConnectionReminder.COMMAND) != null) "asked Play services to check" else "Play services could not be asked")
            }
        } else if (!connection) {
            this.connection?.stop()
            this.connection = null
        }
        if (wakeApps.isEmpty()) {
            stopped?.forget()
            stopped = null
            isWakeRefused = false
        } else {
            stopped = stopped ?: runCatching {
                StoppedApps(context, service("activity"), { StoppedApps.clear(it, { service("package") }, ::run) }, File("$stateFile.stopped"), { isScreenOn() && !isLocked() }) { log.repeat("wake", it) }
            }.onFailure {
                Log.w(LogFollower.LOG_TAG, "stopped", it)
                log.add("wake", "Android refused to tell when apps end: ${it.cause ?: it}")
            }.getOrNull()
            stopped?.configure(wakeApps.toSet())
            isWakeRefused = stopped == null
        }
        val wanted = developerApps.isNotEmpty() || accessibilityApps.isNotEmpty()
        val hiding = wanted && canPutBackAfterRestart()
        this.developerApps = if (hiding) developerApps.toSet() else emptySet()
        this.accessibilityApps = if (hiding) accessibilityApps.toSet() else emptySet()
        // Also picks up what an earlier process could not finish.
        val traces = traces ?: DeveloperTraces(CommandSettings, File(stateFile), finished, stopAdb = Process.myUid() == 0).also { traces = it }
        if (hiding && opened?.isAlive != true) {
            opened = LogFollower("opened", { DeveloperTraces.logCommand(System.currentTimeMillis(), Build.VERSION.SDK_INT) }) { line ->
                DeveloperTraces.openedApp(line)?.let(::onOpened)
            }
        } else if (!hiding) {
            opened?.stop()
            opened = null
            openedApps?.stop()
            openedApps = null
            traces.restore()
        }
        // The log is the quicker one, but some systems keep none.
        if (hiding && openedApps == null) {
            openedApps = runCatching { OpenedApps(service("activity_task"), ::isRunning, ::onOpened) }.onFailure { Log.w(LogFollower.LOG_TAG, "opened", it) }.getOrNull()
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
        return (listOfNotNull(navigation, homeButton, powerKey, heldKey, connection, opened).map { it.isAlive } + listOfNotNull(handover?.isAlive, stopped?.isAlive, false.takeIf { isWakeRefused })).let { all -> all.isNotEmpty() && all.all { it } }
    }

    override fun events(): List<String> {
        checkCaller()
        return log.lines()
    }

    override fun destroy() {
        checkCaller()
        stop()
        exitProcess(0)
    }

    @Synchronized
    internal fun stop() {
        navigation?.stop()
        homeButton?.stop()
        powerKey?.stop()
        heldKey?.stop()
        connection?.stop()
        opened?.stop()
        openedApps?.stop()
        handover?.stop()
        stopped?.stop()
        restorer?.interrupt()
        pause.restore()
        panel.restore()
        traces?.restore()
    }

    private val link = AssistantLink { run(it) }

    private val panel = AssistantPanel(CommandSettings, ::run, { CircleToSearch.startPanel() == CircleToSearch.Result.STARTED })

    private val pages = AssistantPages(context, ::openPanel, ::run)

    private val isHonor = Build.MANUFACTURER.equals("HONOR", ignoreCase = true)

    /** Its power key calls the brand's assistant whatever the settings say. */
    private val isOplus = FrozenGoogle.isExpectedOn(Build.MANUFACTURER)

    private val systemUiUid by lazy { context.packageManager.getPackageUid(HonorNavigation.SYSTEM_UI, 0) }

    private val presses = HonorNavigation.Presses()

    private fun navigationCommand() = HonorNavigation.logCommand(systemUiUid, System.currentTimeMillis())

    private fun touchscreens() = TouchScreen.parse(run(listOf("getevent", "-lp")).orEmpty()).map { screen ->
        InputSource(screen.path, screen.toString(), RestingFinger(screen, ::onTouch) { x, y -> barAt(x, y)?.let { onHeld(it) } })
    }

    private val pause = AssistantPause(CommandSettings, { run(AssistantPause.TAKE)?.trim()?.ifEmpty { null } })

    private fun isPauseNeeded() = AssistantPause.isNeeded(Build.VERSION.SDK_INT, isHonor)

    /** The system is about as quick as Dejima, so this cannot wait until the press is certain. */
    private fun onTouch(x: Float, y: Float) {
        if (!isPauseNeeded() || !AssistantPause.isNearHomeButton(x, y)) return
        thread(name = "dejima-pause", isDaemon = true) {
            val started = SystemClock.elapsedRealtime()
            if (pause.hold()) log.repeat("navigation", "kept the system from opening its own assistant for ${(SystemClock.elapsedRealtime() - started) / 100 * 100} ms")
        }
    }

    private fun keys(): List<InputSource> {
        val key = HeldPowerKey(if (isOplus) HeldPowerKey.HOLD_MS else HeldPowerKey.QUIET_HOLD_MS) { onPowerKey("the key itself") }
        return HeldPowerKey.devices(run(listOf("getevent", "-lp")).orEmpty()).map { InputSource(it, it, key) }
    }

    /** @return null if the finger is not on the bar. Asked anew each time, because apps hide the bar and phones are turned. */
    private fun barAt(x: Float, y: Float): NavigationBar? {
        val home = if (isHonor) HonorNavigation.homeButton(run(listOf("settings", "--user", "0", "get", "secure", "navigation_mode"))) else null
        val bar = run(listOf("dumpsys", "window", "displays"))?.let(NavigationBar::parse)
        val on = bar?.isHeldAt(x, y, home) == true
        log.add("navigation", "held at the edge, ${percent(x)} ${percent(y)}, ${if (on) "on" else "not on"} the bar: ${bar ?: "hidden, locked or unknown"}")
        return bar?.takeIf { on }
    }

    private fun percent(part: Float) = String.format(Locale.ROOT, "%.1f%%", part * 100)

    private fun onHeld(bar: NavigationBar? = null) {
        leaveIfReplaced()
        if (isHonor && !presses.isNew(SystemClock.elapsedRealtime())) return
        // While YOYO is on it answers the press itself.
        if (isYoyoOn()) return log.add("navigation", "left to YOYO")
        if (isLocked()) return log.add("navigation", "the phone is locked")
        // MagicOS does it by itself.
        if (!isHonor) vibrate()
        bar?.let(::takeTouchFromApp)
        openCircleToSearch("navigation")
    }

    /**
     * The line for gestures lets touches through to the app below, which would open whatever is there once the finger
     * leaves, on top of Circle to Search. A second touch that ends at once makes the system call off the first.
     */
    private fun takeTouchFromApp(bar: NavigationBar) {
        // Not looked at on older versions, where a touch that cannot be called off would stay.
        if (Build.VERSION.SDK_INT < 31) return
        if (run(listOf("settings", "--user", "0", "get", "secure", "navigation_mode"))?.trim() != "2") return
        for (action in listOf("DOWN", "CANCEL")) run(listOf("input", "motionevent", action, "${(bar.left + bar.right) / 2}", "${(bar.top + bar.bottom) / 2}"))
    }

    private fun openCircleToSearch(topic: String) {
        panel.giveBack()
        FrozenGoogle.wakeAsShell()
        if (FrozenGoogle.isExpectedOn(Build.MANUFACTURER)) run(FrozenGoogle.UNFREEZE_SEARCH)
        val repaired = link.repair()
        val service = run(listOf("settings", "--user", "0", "get", "secure", "voice_interaction_service"))?.trim()
        val result = if (CircleToSearch.isAnotherAssistant(service)) CircleToSearch.Result.NO_ASSISTANT else CircleToSearch.start()
        log.add(topic, "asked for Circle to Search: ${result.name}${if (repaired) ", after connecting the assistant again" else ""}")
        noteWhatAppeared(topic)
        if (result == CircleToSearch.Result.STARTED) return
        // The app tries once more and tells the user what is missing.
        run(listOf("cmd", "activity", "start-activity", "-n", "${context.packageName}/$ACTIVITY"))
    }

    /** What the system does when it answers a long press itself. Left out where the user has turned that off. */
    private fun vibrate() {
        thread(name = "dejima-vibrate", isDaemon = true) {
            if (run(listOf("settings", "--user", "0", "get", "system", "haptic_feedback_enabled"))?.trim() != "0") run(if (Build.VERSION.SDK_INT >= 31) listOf("cmd", "vibrator_manager", "synced", "-d", "dejima", "prebaked", "-b", HEAVY_CLICK) else listOf("cmd", "vibrator", "vibrate", "30", "dejima"))
        }
    }

    /** Google can accept a request and still show nothing. */
    private fun noteWhatAppeared(topic: String) {
        thread(name = "dejima-look", isDaemon = true) {
            Thread.sleep(APPEAR_MS)
            val window = run(listOf("dumpsys", "window", "windows"))?.let(SystemFacts::assistantWindow) ?: "unknown"
            val state = run(listOf("dumpsys", "voiceinteraction"))?.let(SystemFacts::assistant) ?: "unknown"
            log.add(topic, "$APPEAR_MS ms later, window: $window, assistant: $state")
        }
    }

    /** One press can leave more than one line, and both ways to notice it may see it. */
    @Synchronized
    private fun isNewPress(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPress < POWER_COOLDOWN_MS) return false
        lastPress = now
        return true
    }

    private fun isPowerKeyAnswered() = SystemClock.elapsedRealtime() - lastAnswer < ANSWERED_MS

    /**
     * The system has already called the brand's assistant, unless the user turned that off. It is ended before it shows
     * more than its first frame.
     */
    private fun onPowerKey(source: String) {
        leaveIfReplaced()
        if (!isNewPress()) return
        if (isLocked()) return log.add("power-key", "held while the phone is locked")
        log.add("power-key", "held, seen in $source")
        // Rather the brand's assistant than none at all.
        val target = powerTarget
        val byGoogle = target == GOOGLE_APP || target == WatchList.CIRCLE_TO_SEARCH
        if (byGoogle && !isGoogleAssistant()) {
            return log.add("power-key", "Google is not the assistant")
        }
        val page = if (byGoogle) null else pages.find(target) ?: return log.add("power-key", "$target has nothing to open")
        lastAnswer = SystemClock.elapsedRealtime()
        vibrate()
        if (isOplus) run(listOf("cmd", "activity", "force-stop", "--user", "0", OplusPowerKey.ASSISTANT))
        when {
            page != null -> log.add("power-key", "opened $target: ${pages.open(page)}")
            target == WatchList.CIRCLE_TO_SEARCH -> openCircleToSearch("power-key")
            else -> openAssistantForPowerKey()
        }
        // A stopped app would not hear its wake word again until somebody opens it.
        if (isOplus && Build.VERSION.SDK_INT >= 35) run(listOf("cmd", "package", "unstop", "--user", "0", OplusPowerKey.ASSISTANT))
    }

    private fun openAssistantForPowerKey() {
        panel.giveBack()
        FrozenGoogle.wakeAsShell()
        val repaired = link.repair()
        val result = CircleToSearch.startAssistant()
        log.add("power-key", "asked for the assistant: ${result.name}${if (repaired) ", after connecting it again" else ""}")
        noteWhatAppeared("power-key")
        if (result != CircleToSearch.Result.STARTED) {
            run(listOf("cmd", "activity", "start-activity", "--user", "0", "-a", Intent.ACTION_VOICE_COMMAND, "-p", GOOGLE_APP))
        }
    }

    private fun isGoogleAssistant() =
        run(listOf("settings", "--user", "0", "get", "secure", "voice_interaction_service"))?.startsWith(GOOGLE_APP) == true

    /** The assistant over whatever is on the screen, as the power key opens it. Google asks for more on a locked phone. */
    private fun openGoogle(): Boolean {
        if (isLocked() || !isGoogleAssistant()) return false
        FrozenGoogle.wakeAsShell()
        link.repair()
        val result = CircleToSearch.startAssistant()
        log.add("assistant", "asked for the assistant: ${result.name}")
        if (result == CircleToSearch.Result.STARTED) noteWhatAppeared("assistant")
        return result == CircleToSearch.Result.STARTED
    }

    private fun openPanel(service: String): Boolean {
        val shown = !isLocked() && panel.open(service)
        log.add("assistant", "panel of ${service.substringBefore('/')}: $shown")
        return shown
    }

    private fun isYoyoOn(): Boolean = if (systemGone) {
        run(listOf("cmd", "package", "list", "packages", "--user", "0", "-e", HonorNavigation.YOYO))?.contains(HonorNavigation.YOYO) == true
    } else {
        runCatching { context.packageManager.getApplicationInfo(HonorNavigation.YOYO, 0).enabled }.getOrDefault(false)
    }

    /** What KeyguardManager asks as well, but with a fresh connection each time. */
    private fun isLocked(): Boolean = runCatching {
        HiddenApiBypass.addHiddenApiExemptions("Landroid/view/IWindowManager")
        val manager = Class.forName("android.view.IWindowManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, service("window"))
        Class.forName("android.view.IWindowManager").getMethod("isKeyguardLocked").invoke(manager) as Boolean
    }.onFailure { Log.w(LogFollower.LOG_TAG, "keyguard", it) }.getOrDefault(false)

    /** No answer means that the system is restarting. One check too many does no harm then. */
    private fun isScreenOn() = runCatching { context.getSystemService(PowerManager::class.java).isInteractive }.getOrDefault(false)

    /** Android answers once the start that is under way is done. Without an answer the app counts as opened. */
    private fun isRunning(task: Int): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.getSystemService(ActivityManager::class.java).getRunningTasks(Int.MAX_VALUE).any { it.taskId == task }
    }.onFailure { Log.w(LogFollower.LOG_TAG, "opened", it) }.getOrDefault(true)

    private fun onOpened(pkg: String) {
        val developer = pkg in developerApps
        val accessibility = pkg in accessibilityApps
        if (!developer && !accessibility) return
        val traces = traces ?: return
        leaveIfReplaced()
        // Which app it was is nobody's business.
        log.repeat("hidden", "a chosen app was opened, developer options $developer, accessibility $accessibility")
        traces.hide(developer, accessibility)
        if (traces.isHiding) restoreWhenIdle(traces)
    }

    @Synchronized
    private fun restoreWhenIdle(traces: DeveloperTraces) {
        if (restorer?.isAlive == true) return
        restorer = thread(name = "dejima-restore", isDaemon = true) {
            val power = context.getSystemService(PowerManager::class.java)
            try {
                while (traces.isHiding && !systemGone) {
                    leaveIfReplaced()
                    // Fails while the system goes down, which must not take the navigation bar with it.
                    if (runCatching { power.isInteractive }.getOrDefault(true)) traces.hideAgain() else traces.restore()
                    Thread.sleep(IDLE_CHECK_MS)
                }
            } catch (_: InterruptedException) {
                // Whoever stops this puts everything back itself.
            }
        }
    }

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
        const val APPEAR_MS = 1_500L
        const val POWER_COOLDOWN_MS = 1_500L

        /** The brand's assistant may have begun to listen before it was ended, which is reported a little later. */
        const val ANSWERED_MS = 3_000L
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

        /** VibrationEffect.EFFECT_HEAVY_CLICK, the one for a long press. */
        const val HEAVY_CLICK = "5"

        fun service(name: String) = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder

        /** Waiting with a time limit looks only every 100 ms, which is long while a finger rests on the screen. */
        private fun endsSoon(process: java.lang.Process): Boolean {
            repeat(50) {
                if (runCatching { process.exitValue() }.isSuccess) return true
                Thread.sleep(2)
            }
            return process.waitFor(5, TimeUnit.SECONDS)
        }

        /** @return what the program printed, or null when it failed */
        fun run(argv: List<String>): String? = runCatching {
            val process = ProcessBuilder(argv).redirectErrorStream(true).start()
            process.outputStream.close()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            if (!endsSoon(process)) process.destroy()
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
