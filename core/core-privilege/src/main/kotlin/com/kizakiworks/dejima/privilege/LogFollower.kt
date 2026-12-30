// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.util.Log
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread

/** Reads new lines of the system log until it is stopped. The program that delivers them may end at any time. */
internal class LogFollower(private val name: String, private val command: () -> List<String>, private val onLine: (String) -> Unit) : Watcher {
    @Volatile private var running = true
    @Volatile private var reader: Process? = null
    private val worker = thread(name = "dejima-$name", isDaemon = true) { run() }

    override val isAlive get() = running && worker.isAlive

    override fun stop() {
        running = false
        reader?.destroy()
        worker.interrupt()
    }

    private fun run() {
        var pause = 0L
        while (running) {
            val started = SystemClock.elapsedRealtime()
            runCatching(::follow).onFailure { if (running) Log.w(LOG_TAG, "$name: log reader failed", it) }
            pause = nextPause(pause, SystemClock.elapsedRealtime() - started)
            if (running) try { Thread.sleep(pause) } catch (_: InterruptedException) { return }
        }
    }

    private fun follow() {
        val command = command()
        endLeftOver(command)
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        reader = process
        try {
            // Stopping may have come before there was anything to stop.
            if (!running) return
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line -> runCatching { onLine(line) }.onFailure { Log.w(LOG_TAG, name, it) } }
            }
        } finally {
            process.destroy()
        }
    }

    /** When Android ends this process, the program it started goes on for nobody: it does not notice that the pipe is closed. */
    private fun endLeftOver(command: List<String>) {
        File("/proc").listFiles { f -> f.name.all(Char::isDigit) }.orEmpty().forEach { dir ->
            runCatching {
                val orphan = File(dir, "status").useLines { lines -> lines.any { it == "PPid:\t1" } }
                if (orphan && isSame(File(dir, "cmdline").readText(), command)) Os.kill(dir.name.toInt(), OsConstants.SIGTERM)
            }
        }
    }

    companion object {
        const val LOG_TAG = "Dejima"

        /** @param cmdline arguments that each end with a zero byte. Only the start time may differ. */
        fun isSame(cmdline: String, command: List<String>): Boolean {
            val other = cmdline.removeSuffix("\u0000").split('\u0000')
            val time = command.indexOf("-T") + 1
            return time > 0 && other.size == command.size && other.indices.all { it == time || other[it] == command[it] }
        }

        /** Without a start time the log begins with old lines, which would count as new. */
        fun since(ms: Long): String = String.format(Locale.ROOT, "%d.%03d", ms / 1000, ms % 1000)

        /** A reader that keeps ending right away is started less and less often. */
        fun nextPause(previousMs: Long, ranMs: Long): Long = if (ranMs > 60_000) 1_000 else (previousMs * 2).coerceIn(1_000, 60_000)
    }
}
