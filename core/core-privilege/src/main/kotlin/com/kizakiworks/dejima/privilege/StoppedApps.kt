// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Android delivers nothing to an app that was stopped, not even the message that Google sends for a notification. This
 * takes the mark of having been stopped off the chosen apps, which starts none of them: they stay closed until a
 * notification or something else calls them. An app that the user stops in Settings is left alone until it is opened.
 *
 * Android itself tells when a process ends, so nothing has to run in between. It sets the mark before it ends anything.
 */
internal class StoppedApps(
    private val context: Context,
    private val activityManager: IBinder,
    private val clear: (String) -> Boolean,
    private val memory: File,
    private val isInUse: () -> Boolean,
    private val note: (String) -> Unit,
) : Watcher {
    @Volatile private var apps = emptySet<String>()
    @Volatile private var uids = emptySet<Int>()
    @Volatile private var lastLook = 0L
    private val rule = StoppedRule(runCatching { memory.readLines() }.getOrDefault(emptyList()).filter { it.isNotEmpty() }.toSet())
    private val worker = Executors.newSingleThreadScheduledExecutor { Thread(it, "dejima-stopped").apply { isDaemon = true } }
    private val died: Int
    private val observer: Any
    @Volatile override var isAlive = false
        private set

    private val binder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            // Several other events arrive here as well, and often.
            if (code == died) {
                data.enforceInterface(OBSERVER)
                data.readInt()
                // An app without any process can be stopped too, and nothing tells about that.
                val uid = data.readInt()
                if (uid in uids) look(SETTLE_MS, uid) else if (SystemClock.elapsedRealtime() - lastLook > LOOK_AGAIN_MS) look(SETTLE_MS)
            }
            return true
        }
    }

    init {
        HiddenApiBypass.addHiddenApiExemptions("L$OBSERVER".replace('.', '/'), "L$MANAGER".replace('.', '/'))
        // The numbers differ between versions, so they are looked up on the phone.
        val stub = Class.forName("$OBSERVER\$Stub")
        fun number(name: String) = stub.getDeclaredField("TRANSACTION_$name").apply { isAccessible = true }.getInt(null)
        died = number("onProcessDied")
        val type = Class.forName(OBSERVER)
        observer = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ -> if (method.name == "asBinder") binder else null }
        call("registerProcessObserver")
        isAlive = true
    }

    fun configure(apps: Set<String>) {
        this.apps = apps
        look(0)
    }

    override fun stop() {
        isAlive = false
        worker.shutdownNow()
        runCatching { call("unregisterProcessObserver") }.onFailure { Log.w(LogFollower.LOG_TAG, "stopped", it) }
    }

    /** For when nobody wants this any more. */
    fun forget() {
        stop()
        memory.delete()
    }

    /**
     * An app has more than one process, and the system is not done with it when the first one ends.
     * @param ended whose process it was. Only that app can have been stopped by the user just now.
     */
    private fun look(delayMs: Long, ended: Int? = null) {
        lastLook = SystemClock.elapsedRealtime()
        // Phones also clean up once they are locked, which may happen while the settings are still open.
        val inSettings = ended != null && isInSettings() && isInUse()
        runCatching { worker.schedule({ runCatching { lookNow(ended, inSettings) }.onFailure { Log.w(LogFollower.LOG_TAG, "stopped", it) } }, delayMs, TimeUnit.MILLISECONDS) }
    }

    private fun lookNow(ended: Int?, inSettings: Boolean) {
        val found = apps.mapNotNull(::info)
        // An app that was installed anew has another number.
        uids = found.map { it.uid }.toSet()
        val before = rule.byUser
        rule.keepOnly(apps)
        // Which app it is is nobody's business.
        for (app in found) when (rule.decide(app.packageName, app.flags and ApplicationInfo.FLAG_STOPPED != 0, app.uid == ended, app.uid == ended && inSettings, SystemClock.elapsedRealtime())) {
            StoppedRule.Answer.NOTHING -> Unit
            StoppedRule.Answer.CLEAR -> note(if (clear(app.packageName)) "a chosen app had been stopped, notifications can reach it again" else "a chosen app had been stopped, but Android refused to change that")
            StoppedRule.Answer.LEFT_TO_USER -> note("the user stopped a chosen app, so it is left alone until it is opened")
            StoppedRule.Answer.TOO_OFTEN -> note("a chosen app is stopped again and again, left alone for now")
        }
        if (rule.byUser != before) runCatching { memory.writeText(rule.byUser.joinToString("\n")) }.onFailure { Log.w(LogFollower.LOG_TAG, "stopped", it) }
    }

    /** The page with the button that stops an app belongs to the settings. HyperOS has its own in the security app. */
    @Suppress("DEPRECATION")
    private fun isInSettings(): Boolean = runCatching {
        val front = context.getSystemService(ActivityManager::class.java).getRunningTasks(1).firstOrNull()?.topActivity
        front != null && (front.packageName == SETTINGS || "appmanager" in front.className)
    }.getOrDefault(false)

    private fun info(pkg: String): ApplicationInfo? =
        try { context.packageManager.getApplicationInfo(pkg, 0) } catch (_: PackageManager.NameNotFoundException) { null }

    private fun call(name: String) {
        val manager = Class.forName("$MANAGER\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, activityManager) as IInterface
        Class.forName(MANAGER).getMethod(name, Class.forName(OBSERVER)).invoke(manager, observer)
    }

    companion object {
        private const val OBSERVER = "android.app.IProcessObserver"
        private const val MANAGER = "android.app.IActivityManager"
        private const val PACKAGES = "android.content.pm.IPackageManager"
        private const val SETTINGS = "com.android.settings"
        private const val SETTLE_MS = 1_500L
        private const val LOOK_AGAIN_MS = 10 * 60_000L

        /** The call has been the same since Android 10. The command came later and is only kept as another way. */
        fun clear(pkg: String, packages: () -> IBinder, run: (List<String>) -> String?): Boolean = runCatching {
            HiddenApiBypass.addHiddenApiExemptions("L$PACKAGES".replace('.', '/'))
            val manager = Class.forName("$PACKAGES\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, packages())
            Class.forName(PACKAGES).getMethod("setPackageStoppedState", String::class.java, Boolean::class.java, Int::class.java).invoke(manager, pkg, false, 0)
        }.onFailure { Log.w(LogFollower.LOG_TAG, "stopped", it) }.isSuccess ||
            Build.VERSION.SDK_INT >= 35 && run(listOf("cmd", "package", "unstop", "--user", "0", pkg)) != null
    }
}

/** Decides whether an app that is stopped should stay so. */
internal class StoppedRule(byUser: Set<String> = emptySet()) {
    enum class Answer { NOTHING, CLEAR, LEFT_TO_USER, TOO_OFTEN }

    var byUser = byUser
        private set
    private val cleared = HashMap<String, ArrayDeque<Long>>()

    /** An app that is chosen again later starts anew. */
    fun keepOnly(apps: Set<String>) {
        byUser = byUser intersect apps
    }

    /** @param hasRun a process of the app has just ended, so it was opened since the user stopped it, if ever */
    fun decide(pkg: String, isStopped: Boolean, hasRun: Boolean, inSettings: Boolean, now: Long): Answer {
        if (hasRun) byUser -= pkg
        if (!isStopped) {
            byUser -= pkg
            return Answer.NOTHING
        }
        if (pkg in byUser) return Answer.NOTHING
        if (inSettings) {
            byUser += pkg
            return Answer.LEFT_TO_USER
        }
        // HONOR stops what is woken often, and takes its notifications away each time.
        val times = cleared.getOrPut(pkg, ::ArrayDeque)
        while (times.isNotEmpty() && now - times.first() >= HOUR_MS) times.removeFirst()
        if (times.size >= MAX_PER_HOUR) return Answer.TOO_OFTEN
        times.addLast(now)
        return Answer.CLEAR
    }

    companion object {
        const val HOUR_MS = 60 * 60_000L
        const val MAX_PER_HOUR = 6
    }
}
