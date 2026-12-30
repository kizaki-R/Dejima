// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import androidx.annotation.Keep
import com.kizakiworks.dejima.api.CommandResult
import com.topjohnwu.superuser.ipc.RootService
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.system.exitProcess

internal object ResultKeys {
    const val EXIT = "exit"
    const val OUT = "out"
    const val ERR = "err"
    const val TRUNCATED = "truncated"
}

/**
 * Runs inside the Shizuku or root process. It only starts programs from an argument array, never through `sh -c`.
 *
 * @param ownerUid the app this service belongs to; nobody else may call it
 */
open class PrivilegedServiceImpl internal constructor(private val ownerUid: Int) : IPrivilegedService.Stub() {
    private val followers = ConcurrentHashMap<IBinder, java.lang.Process>()

    /** @param merge the error output goes where the regular output goes */
    internal open fun start(argv: Array<String>, merge: Boolean): java.lang.Process = ProcessBuilder(*argv).redirectErrorStream(merge).start()

    private fun checkCaller() {
        val caller = Binder.getCallingUid()
        if (caller != ownerUid && caller != Process.myUid()) throw SecurityException("caller $caller is not the owner")
    }

    override fun uid(): Int {
        checkCaller()
        return Process.myUid()
    }

    override fun exec(argv: Array<String>, timeoutMs: Long): Bundle {
        checkCaller()
        return run(argv, null, timeoutMs)
    }

    override fun execWithInput(argv: Array<String>, input: ParcelFileDescriptor, timeoutMs: Long): Bundle {
        checkCaller()
        return ParcelFileDescriptor.AutoCloseInputStream(input).use { run(argv, it, timeoutMs) }
    }

    private fun run(argv: Array<String>, input: InputStream?, timeoutMs: Long): Bundle {
        val process = try {
            start(argv, merge = false)
        } catch (e: java.io.IOException) {
            return bundle(127, "", e.message.orEmpty())
        }
        val out = Collector(process.inputStream)
        val err = Collector(process.errorStream)
        val feeder = thread(name = "dejima-stdin") {
            runCatching { process.outputStream.use { sink -> input?.copyTo(sink) } }
        }
        // With a time limit, Android's own waitFor only looks every 100 ms. A check-up runs dozens of commands.
        val waiter = thread(name = "dejima-wait") { process.waitFor() }
        waiter.join(timeoutMs.coerceAtLeast(1))
        val finished = !waiter.isAlive
        if (!finished) process.destroyForcibly()
        feeder.join(JOIN_MS)
        val exit = if (finished) process.exitValue() else CommandResult.EXIT_TIMEOUT
        return bundle(exit, out.await(), if (finished) err.await() else "timed out after ${timeoutMs}ms")
            .apply { putBoolean(ResultKeys.TRUNCATED, out.truncated) }
    }

    private fun bundle(exit: Int, out: String, err: String) = Bundle().apply {
        putInt(ResultKeys.EXIT, exit)
        putString(ResultKeys.OUT, out)
        putString(ResultKeys.ERR, err)
    }

    override fun follow(argv: Array<String>, callback: ILineCallback) {
        checkCaller()
        val key = callback.asBinder()
        val process = start(argv, merge = true)
        followers.put(key, process)?.destroy()
        // Without this the log reader would outlive a crashed app.
        runCatching { key.linkToDeath({ followers.remove(key)?.destroy() }, 0) }
            .onFailure { followers.remove(key)?.destroy() }
        thread(name = "dejima-follow", isDaemon = true) {
            val exit = try {
                process.inputStream.bufferedReader().useLines { lines -> lines.forEach(callback::onLine) }
                process.waitFor()
            } catch (_: RemoteException) {
                process.destroy()
                -1
            } catch (_: java.io.IOException) {
                -1
            }
            followers.remove(key, process)
            runCatching { callback.onEnd(exit) }
        }
    }

    override fun stopFollowing(callback: ILineCallback) {
        checkCaller()
        followers.remove(callback.asBinder())?.destroy()
    }

    override fun destroy() {
        checkCaller()
        followers.values.forEach { it.destroy() }
        exitProcess(0)
    }

    private class Collector(stream: InputStream) {
        private val buffer = ByteArrayOutputStream()
        @Volatile var truncated = false
            private set
        private val worker = thread(name = "dejima-out") {
            val chunk = ByteArray(8192)
            runCatching {
                stream.use {
                    while (true) {
                        val n = it.read(chunk)
                        if (n < 0) break
                        // Keep draining after the cap so the program is not blocked on a full pipe.
                        synchronized(buffer) { if (buffer.size() < MAX_OUTPUT) buffer.write(chunk, 0, n) else truncated = true }
                    }
                }
            }
        }

        fun await(): String {
            worker.join(JOIN_MS)
            return synchronized(buffer) { buffer.toString(Charsets.UTF_8.name()) }
        }
    }

    private companion object {
        /** Binder transactions are limited to about 1 MB in total. */
        const val MAX_OUTPUT = 200 * 1024
        const val JOIN_MS = 2_000L
    }
}

/** Entry point Shizuku creates in its own process. */
@Keep
class ShizukuUserService @Keep constructor(context: Context) :
    PrivilegedServiceImpl(context.applicationInfo.uid)

class DejimaRootService : RootService() {
    override fun onBind(intent: Intent): IBinder = PrivilegedServiceImpl(applicationInfo.uid)
}
