// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.os.SystemClock
import android.util.Log
import kotlin.concurrent.thread

/**
 * Asks Google Play services to check the connection that notifications arrive on. Left alone, it may take half
 * an hour and more to find out that this connection has died, and everything sent in the meantime is late.
 *
 * The screen being on is no reason to skip this: a phone that was on and in use showed a connection that had carried
 * nothing for 14 minutes, and one check brought everything that was waiting.
 *
 * Never wakes the phone: while it sleeps this sleeps too, and looks at the clock when something else woke it. Phones are
 * awake for only 1 to 8 percent of the time then, so the steps have to be short. Worked out from the wake records of four
 * phones: with steps of 30 seconds up to 90 minutes pass between two looks, with one second never more than 15.
 */
internal class ConnectionReminder(private val remind: () -> Unit) : Watcher {
    @Volatile private var running = true
    private val worker = thread(name = "dejima-connection", isDaemon = true) { run() }

    override val isAlive get() = running && worker.isAlive

    override fun stop() {
        running = false
        worker.interrupt()
    }

    private fun run() {
        // This clock goes on while the phone sleeps, unlike the one that sleep() uses.
        var last = SystemClock.elapsedRealtime()
        try {
            while (running) {
                Thread.sleep(STEP_MS)
                if (!isDue(last, SystemClock.elapsedRealtime())) continue
                last = SystemClock.elapsedRealtime()
                runCatching(remind).onFailure { Log.w(LogFollower.LOG_TAG, "connection", it) }
            }
        } catch (_: InterruptedException) {
            // Stopped.
        }
    }

    companion object {
        private const val STEP_MS = 1_000L
        const val INTERVAL_MS = 10 * 60_000L

        fun isDue(last: Long, now: Long) = now - last >= INTERVAL_MS

        const val ACTION = "com.google.android.intent.action.MCS_HEARTBEAT"

        /** Makes Play services check at once. Works in deep doze and needs no more than the shell. */
        val COMMAND = listOf("cmd", "activity", "broadcast", "-a", ACTION)
    }
}
