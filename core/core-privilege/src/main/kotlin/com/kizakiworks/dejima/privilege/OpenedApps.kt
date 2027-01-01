// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.ActivityManager
import android.content.ComponentName
import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Proxy

/**
 * Told by Android itself whenever an app comes to the front. HyperOS 4 keeps no log that could be read instead.
 * The listener is hidden and its numbers differ between versions, so they are looked up on the phone.
 *
 * @param isRunning whether the task with this number is more than an entry among the recent apps
 */
internal class OpenedApps(private val taskManager: IBinder, private val isRunning: (Int) -> Boolean, private val onOpened: (String) -> Unit) {
    private val created: Int
    private val toFront: Int
    private val listener: Any
    @Volatile var isAlive = false
        private set

    private val binder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in FIRST_CALL_TRANSACTION..LAST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            runCatching { packageOf(code, data)?.let(onOpened) }.onFailure { Log.w(LogFollower.LOG_TAG, "opened", it) }
            return true
        }
    }

    init {
        HiddenApiBypass.addHiddenApiExemptions("L$LISTENER".replace('.', '/'), "L$MANAGER".replace('.', '/'))
        val stub = Class.forName("$LISTENER\$Stub")
        fun number(name: String) = stub.getDeclaredField("TRANSACTION_$name").apply { isAccessible = true }.getInt(null)
        created = number("onTaskCreated")
        toFront = number("onTaskMovedToFront")
        val type = Class.forName(LISTENER)
        listener = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ -> if (method.name == "asBinder") binder else null }
        call("registerTaskStackListener")
        isAlive = true
    }

    fun stop() {
        isAlive = false
        runCatching { call("unregisterTaskStackListener") }.onFailure { Log.w(LogFollower.LOG_TAG, "opened", it) }
    }

    private fun call(name: String) {
        val manager = Class.forName("$MANAGER\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, taskManager) as IInterface
        Class.forName(MANAGER).getMethod(name, Class.forName(LISTENER)).invoke(manager, listener)
    }

    private fun packageOf(code: Int, data: Parcel): String? {
        if (code != created && code != toFront) return null
        data.enforceInterface(LISTENER)
        if (code == created) {
            val task = data.readInt()
            val app = if (data.readInt() != 0) ComponentName.CREATOR.createFromParcel(data).packageName else return null
            // Unlocking the phone for the first time after a restart reads the recent apps back in, and each counts as created.
            return app.takeIf { isRunning(task) }
        }
        val task = if (data.readInt() != 0) ActivityManager.RunningTaskInfo.CREATOR.createFromParcel(data) else return null
        return (task.topActivity ?: task.baseActivity)?.packageName
    }

    private companion object {
        const val LISTENER = "android.app.ITaskStackListener"
        const val MANAGER = "android.app.IActivityTaskManager"
    }
}
