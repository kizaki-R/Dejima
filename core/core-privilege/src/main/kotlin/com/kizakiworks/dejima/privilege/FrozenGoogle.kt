package com.kizakiworks.dejima.privilege

import android.content.Context
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * ColorOS freezes the Google app a few seconds after its last use, even while it is the assistant, and a request to show
 * the assistant does not wake it: the request succeeds and nothing appears. Asking for one of its content providers
 * does wake it. Seen on ColorOS 16. Both ways wait for the Google app to start if it is not running, so neither may be
 * called on the main thread.
 */
object FrozenGoogle {
    /** Open to every app, and lives in the process that draws Circle to Search. */
    private const val PROVIDER = "com.google.android.googlequicksearchbox.GsaPublicContentProvider"
    private const val ACTIVITY_MANAGER = "android.app.IActivityManager"
    private val makers = setOf("oppo", "oneplus", "realme")

    fun isExpectedOn(manufacturer: String): Boolean = manufacturer.lowercase() in makers

    /** For the app itself. */
    fun wake(context: Context) = whereExpected {
        context.contentResolver.acquireUnstableContentProviderClient(PROVIDER)?.close()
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
            .invoke(manager, PROVIDER, 0, token, "dejima")
        type.getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, int)
            .invoke(manager, PROVIDER, token, 0)
    }

    private fun whereExpected(wake: () -> Unit) {
        if (isExpectedOn(Build.MANUFACTURER)) runCatching(wake).onFailure { Log.w(LogFollower.LOG_TAG, "wake", it) }
    }
}
