// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.AttributionSource
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.FileObserver
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.File
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Starts the background part as a program of its own, for phones where Shizuku cannot start it. Shizuku also creates
 * the Application of Dejima over there, which HyperOS 3 answers with a crash and which the background part never needs.
 */
internal object WatchStarter {
    const val ENTRY = "com.kizakiworks.dejima.privilege.WatchMain"
    const val SUFFIX = ":watch"

    /** Asks the one that runs to answer. It removes the file when it does. */
    fun requestFile(stateFile: String) = "$stateFile.call"

    /**
     * Has the one that runs answer, and starts one when there is none or it is that of another installation, which ends
     * instead of answering.
     */
    fun startCommand(apk: String, pkg: String, stateFile: String, version: Int, token: String): String {
        val request = requestFile(stateFile)
        return """
            |${findRunning(pkg, stateFile)}
            |if [ -n "${'$'}pid" ]; then
            |  echo '$version $token' > '$request'
            |  for i in 1 2 3 4 5 6 7 8 9 10; do
            |    sleep 0.2
            |    [ -e '$request' ] || exit 0
            |  done
            |  kill "${'$'}pid" 2>/dev/null
            |fi
            |rm -f '$request'
            |(CLASSPATH='$apk' /system/bin/app_process /system/bin --nice-name='$pkg$SUFFIX' $ENTRY '$pkg' '$stateFile' $version $token </dev/null >/dev/null 2>&1)&
        """.trimMargin()
    }

    /** Lets it put everything back before it ends. */
    fun stopCommand(pkg: String, stateFile: String): String = """
        |${findRunning(pkg, stateFile)}
        |[ -z "${'$'}pid" ] || echo stop > '${requestFile(stateFile)}'
    """.trimMargin()

    /** The number may belong to another program by now. */
    private fun findRunning(pkg: String, stateFile: String) = """
        |pid=${'$'}(cat '$stateFile.owner' 2>/dev/null); pid=${'$'}{pid%%-*}
        |[ -n "${'$'}pid" ] && grep -q '^$pkg$SUFFIX' "/proc/${'$'}pid/cmdline" 2>/dev/null || pid=
    """.trimMargin()
}

/** Entry point of that program. */
@Keep
object WatchMain {
    @JvmStatic fun main(args: Array<String>) {
        val (pkg, stateFile, version, token) = args
        try {
            Looper.prepareMainLooper()
            val type = Class.forName("android.app.ActivityThread")
            val system = type.getMethod("getSystemContext").invoke(type.getMethod("systemMain").invoke(null)) as Context
            val context = system.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
            val watch = BackgroundWatchImpl(context, context.applicationInfo.uid)
            val requests = Requests(File(WatchStarter.requestFile(stateFile)), version, { WatchProvider.send(context, it, watch) }) {
                watch.stop()
                exitProcess(0)
            }
            requests.startWatching()
            WatchProvider.send(context, token, watch)
            Looper.loop()
        } catch (e: Throwable) {
            Log.e(LogFollower.LOG_TAG, "background part", e)
        }
        exitProcess(1)
    }

    /** The app cannot reach this process by itself, not even after it was only closed and opened again. */
    private class Requests(private val file: File, private val version: String, private val answer: (String) -> Unit, private val end: () -> Unit) :
        FileObserver(file.parentFile!!, CLOSE_WRITE) {
        override fun onEvent(event: Int, path: String?) {
            if (path != file.name) return
            val text = runCatching { file.readText().trim() }.getOrNull() ?: return
            thread(name = "dejima-request") {
                if (text.substringBefore(' ') == version) {
                    file.delete()
                    runCatching { answer(text.substringAfter(' ')) }.onFailure { Log.w(LogFollower.LOG_TAG, "answer", it) }
                } else {
                    end()
                }
            }
        }
    }
}

/** Where that program hands itself over to the app. The manifest lets nobody else in but the system. */
class WatchProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val caller = Binder.getCallingUid()
        if (caller != Process.SHELL_UID && caller != Process.ROOT_UID) throw SecurityException("caller $caller")
        val binder = extras?.getBinder(BINDER)
        if (method == METHOD && arg != null && binder != null) onArrived?.invoke(arg, binder)
        return Bundle.EMPTY
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        private const val METHOD = "watch"
        private const val BINDER = "binder"
        private const val SHELL = "com.android.shell"

        /** Told the token the program was started with, and the program itself. */
        @Volatile internal var onArrived: ((String, IBinder) -> Unit)? = null

        /** A process that Android did not start itself has to ask the way the "content" command does. */
        internal fun send(context: Context, token: String, watch: IBinder) {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/app/", "Landroid/content/")
            val authority = "${context.packageName}.watch"
            val manager = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
            val type = Class.forName("android.app.IActivityManager")
            val mine = Binder()
            val holder = type.getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType, IBinder::class.java, String::class.java)
                .invoke(manager, authority, 0, mine, null) ?: error("the app does not answer")
            try {
                val provider = holder.javaClass.getField("provider").get(holder) ?: error("the app does not answer")
                call(provider, authority, token, Bundle().apply { putBinder(BINDER, watch) })
            } finally {
                // As long as it is held, the app counts as being in use.
                type.getMethod("removeContentProviderExternal", String::class.java, IBinder::class.java).invoke(manager, authority, mine)
            }
        }

        private fun call(provider: Any, authority: String, token: String, extras: Bundle) {
            val text = String::class.java
            val bundle = Bundle::class.java
            val type = Class.forName("android.content.IContentProvider")
            when {
                Build.VERSION.SDK_INT >= 31 -> type.getMethod("call", AttributionSource::class.java, text, text, text, bundle)
                    .invoke(provider, caller(), authority, METHOD, token, extras)
                Build.VERSION.SDK_INT == 30 -> type.getMethod("call", text, text, text, text, text, bundle)
                    .invoke(provider, SHELL, null, authority, METHOD, token, extras)
                else -> type.getMethod("call", text, text, text, text, bundle).invoke(provider, SHELL, authority, METHOD, token, extras)
            }
        }

        @RequiresApi(31)
        private fun caller() = AttributionSource.Builder(Process.myUid()).setPackageName(if (Process.myUid() == 0) "root" else SHELL).build()
    }
}
