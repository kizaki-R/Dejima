// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.concurrent.thread

/**
 * Has Shizuku itself start the programs, for phones where the process that Dejima asks it for never comes up. Seen on a
 * REDMI K80 Ultra with HyperOS 3. Lives in the app, so nothing has to be started first.
 *
 * Only the second choice, because Shizuku means to drop this way with version 14 of its interface.
 */
internal class ShizukuDirect(ownerUid: Int) : PrivilegedServiceImpl(ownerUid) {
    override fun uid(): Int = Shizuku.getUid()

    override fun start(argv: Array<String>, merge: Boolean): Process = try {
        val binder: IBinder = Shizuku.getBinder() ?: throw IOException("Shizuku is gone")
        RemoteProcess(IShizukuService.Stub.asInterface(binder).newProcess(argv, null, null), merge)
    } catch (e: RemoteException) {
        throw IOException(e)
    } catch (e: RuntimeException) {
        // What goes wrong over there, such as a program that does not exist, arrives as one of these.
        throw IOException(e.message, e)
    }

    /** There is nothing to end but the app itself. */
    override fun destroy() = Unit
}

/** None of these may throw because Shizuku has died: they are called on threads whose end would be the end of the app. */
private class RemoteProcess(private val remote: IRemoteProcess, merge: Boolean) : Process() {
    private val input = ParcelFileDescriptor.AutoCloseOutputStream(remote.outputStream)
    private val output = ParcelFileDescriptor.AutoCloseInputStream(remote.inputStream)
    private val error = ParcelFileDescriptor.AutoCloseInputStream(remote.errorStream)

    init {
        // Read by nobody otherwise, and a full pipe would stop the program.
        if (merge) thread(name = "dejima-drain", isDaemon = true) { runCatching { error.use { it.copyTo(NOWHERE) } } }
    }

    override fun getOutputStream(): OutputStream = input
    override fun getInputStream(): InputStream = output
    override fun getErrorStream(): InputStream = error
    override fun waitFor(): Int = runCatching { remote.waitFor() }.getOrDefault(-1)
    override fun exitValue(): Int = runCatching { remote.exitValue() }.getOrDefault(-1)
    override fun destroy() {
        runCatching { remote.destroy() }
    }

    private companion object {
        val NOWHERE = object : OutputStream() {
            override fun write(b: Int) = Unit
            override fun write(b: ByteArray, off: Int, len: Int) = Unit
        }
    }
}
