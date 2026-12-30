// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/** Something that runs in the background until it is stopped. */
internal interface Watcher {
    val isAlive: Boolean
    fun stop()
}

/** Makes sense of what an input device reports. Called from one thread only. */
internal interface InputListener {
    fun onEvent(type: Int, code: Int, value: Int, nowMs: Long)

    /** How long to wait before calling [onTime], or null when there is nothing to wait for. */
    fun remaining(nowMs: Long): Long?

    fun onTime(nowMs: Long)
}

/** Several devices may share a listener. @param name what a problem report calls it */
internal data class InputSource(val path: String, val name: String, val listener: InputListener)

/** Reads input devices, which the shell may do, and hands on what they report. Nothing is kept. */
internal class InputFollower(
    private val findSources: () -> List<InputSource>,
    private val note: (String) -> Unit = {},
) : Watcher {
    @Volatile private var running = true
    private val pipe = Os.pipe()
    private val worker = thread(name = "dejima-input", isDaemon = true) { run() }

    override val isAlive get() = running && worker.isAlive

    override fun stop() {
        running = false
        runCatching { Os.write(pipe[1], byteArrayOf(0), 0, 1) }
    }

    private fun run() {
        var pause = 0L
        while (running) {
            val started = SystemClock.elapsedRealtime()
            runCatching(::follow).onFailure {
                if (!running) return@onFailure
                Log.w(LogFollower.LOG_TAG, "input", it)
                note("cannot read the input: ${it.message}")
            }
            pause = LogFollower.nextPause(pause, SystemClock.elapsedRealtime() - started)
            if (running) waitFor(emptyList(), pause.toInt())
        }
        pipe.forEach { runCatching { Os.close(it) } }
    }

    private fun waitFor(files: List<FileDescriptor>, timeoutMs: Int): List<StructPollfd> {
        // The pipe comes last. It only ever says that this has to end.
        val polled = (files + pipe[0]).map { file ->
            StructPollfd().apply {
                fd = file
                events = OsConstants.POLLIN.toShort()
            }
        }
        Os.poll(polled.toTypedArray(), timeoutMs)
        return polled.dropLast(1)
    }

    private fun follow() {
        val sources = findSources()
        check(sources.isNotEmpty()) { "no such device" }
        note("reading ${sources.joinToString { it.name }}")
        val listeners = sources.map { it.listener }.distinct()
        var answered = false
        val files = mutableListOf<FileDescriptor>()
        try {
            sources.forEach { files += Os.open(it.path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0) }
            val size = if (Process.is64Bit()) 24 else 16
            val buffer = ByteBuffer.allocate(size * 64).order(ByteOrder.nativeOrder())
            while (running) {
                val now = SystemClock.elapsedRealtime()
                val timeout = listeners.mapNotNull { it.remaining(now) }.minOrNull()?.toInt() ?: -1
                waitFor(files, timeout).forEachIndexed { i, polled ->
                    if (polled.revents.toInt() == 0) return@forEachIndexed
                    val read = Os.read(files[i], buffer.array(), 0, buffer.capacity())
                    check(read > 0) { "the device is gone" }
                    if (!answered) note("${sources[i].path} answers")
                    answered = true
                    for (at in 0..read - size step size) {
                        val fields = at + size - 8
                        sources[i].listener.onEvent(
                            buffer.getShort(fields).toInt(), buffer.getShort(fields + 2).toInt(), buffer.getInt(fields + 4), SystemClock.elapsedRealtime(),
                        )
                    }
                }
                listeners.forEach { listener ->
                    runCatching { listener.onTime(SystemClock.elapsedRealtime()) }.onFailure { Log.w(LogFollower.LOG_TAG, "input", it) }
                }
            }
        } finally {
            files.forEach { runCatching { Os.close(it) } }
        }
    }
}
