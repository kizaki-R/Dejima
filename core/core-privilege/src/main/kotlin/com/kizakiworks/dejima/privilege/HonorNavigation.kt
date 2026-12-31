// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

/**
 * What HONOR's navigation bar does when it is held. Seen on MagicOS 11: it always calls the YOYO assistant, and Circle
 * to Search, which is built in, is switched off for mainland systems in the code. With YOYO disabled only a line in the
 * log is left. Not every phone lets that line be read, and the home button of button navigation leaves none, so the
 * touchscreen is read as well.
 */
object HonorNavigation {
    const val YOYO = "com.hihonor.magicvoice"
    const val SYSTEM_UI = "com.android.systemui"
    private const val TAG = "HwNavigationHandle"
    private const val HELD = "Long press detected end"
    private const val SAME_PRESS_MS = 3_000L

    /**
     * @param mode the setting navigation_mode
     * @return where along the bar the home button is, or null with gesture navigation
     */
    fun homeButton(mode: String?): Float? = when (mode?.trim()) {
        "100", "101" -> .5f
        // A fourth button pulls down the notifications.
        "102", "103" -> .414f
        else -> null
    }

    fun isHeld(line: String) = line.trim() == HELD

    /** Tells the touch and the line in the log, which both stand for the same press, apart from the next press. */
    class Presses {
        private var last: Long? = null

        @Synchronized
        fun isNew(nowMs: Long): Boolean = last.let { it == null || nowMs - it >= SAME_PRESS_MS }.also { if (it) last = nowMs }
    }

    /** Any app may write a line under any tag, so only those of the system interface count. */
    fun logCommand(systemUiUid: Int, sinceMs: Long): List<String> =
        listOf("logcat", "-b", "main", "-v", "raw", "-T", LogFollower.since(sinceMs), "--uid=$systemUiUid", "-s", "$TAG:I")
}
