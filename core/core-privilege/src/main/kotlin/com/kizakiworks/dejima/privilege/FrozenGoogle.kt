// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.kizakiworks.dejima.prefs.HookContract
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * ColorOS freezes the Google app a few seconds after its last use, even while it is the assistant, and a request to show
 * the assistant does not wake it: the request succeeds and nothing appears. Asking for one of its content providers
 * does wake it. Seen on ColorOS 16. Both ways wait for the Google app to start if it is not running, so neither may be
 * called on the main thread.
 *
 * The Google app has several processes, and each one is frozen for itself. The provider belongs to the one that draws
 * the assistant; Circle to Search is drawn by another one, which has nothing open that a shell could ask for.
 */
object FrozenGoogle {
    private const val ACTIVITY_MANAGER = "android.app.IActivityManager"
    private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

    /** Made for home screens, open to every app, and in the process that draws Circle to Search. */
    private const val SEARCH_SERVICE = "com.google.android.apps.gsa.nowoverlayservice.DrawerOverlayService"
    private const val HOLD_MS = 3_000L
    private val makers = setOf("oppo", "oneplus", "realme")

    /** Fails without harm when that process is not running; it is started by the request itself then. */
    internal val UNFREEZE_SEARCH = listOf("cmd", "activity", "unfreeze", "$GOOGLE_APP:googleapp")

    fun isExpectedOn(manufacturer: String): Boolean = manufacturer.lowercase() in makers

    /** For the app itself. */
    fun wake(context: Context) = whereExpected {
        context.contentResolver.acquireUnstableContentProviderClient(HookContract.GOOGLE_PROVIDER)?.close()
        val link = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        val app = context.applicationContext
        app.bindService(Intent().setClassName(GOOGLE_APP, SEARCH_SERVICE), link, Context.BIND_AUTO_CREATE)
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { app.unbindService(link) } }, HOLD_MS)
    }

    /** For a process with the identity of the shell or root, which Android does not know as an app. */
    internal fun wakeAsShell() = whereExpected {
        HiddenApiBypass.addHiddenApiExemptions("Landroid/app/IActivityManager", "Landroid/os/ServiceManager;")
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "activity")
        val manager = Class.forName("$ACTIVITY_MANAGER\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        val type = Class.forName(ACTIVITY_MANAGER)
        val int = Int::class.javaPrimitiveType
        val token = Binder()
        type.getMethod("getContentProviderExternal", String::class.java, int, IBinder::class.java, String::class.java)
            .invoke(manager, HookContract.GOOGLE_PROVIDER, 0, token, "dejima")
        type.getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, int)
            .invoke(manager, HookContract.GOOGLE_PROVIDER, token, 0)
    }

    private fun whereExpected(wake: () -> Unit) {
        if (isExpectedOn(Build.MANUFACTURER)) runCatching(wake).onFailure { Log.w(LogFollower.LOG_TAG, "wake", it) }
    }
}
