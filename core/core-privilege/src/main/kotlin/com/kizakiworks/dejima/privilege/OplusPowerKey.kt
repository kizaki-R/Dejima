// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

/**
 * What ColorOS and realme UI do when the power key is held. Seen on version 16: the system starts the brand's assistant
 * itself and looks at no setting, neither the one of Android nor speech_assist_power_wakeup. Only a line in the log
 * tells that it happened, and that line is what this waits for. The assistant may lack the microphone permission, so
 * waiting for it to listen is not enough.
 */
object OplusPowerKey {
    const val ASSISTANT = "com.heytap.speechassist"
    private const val TAG = "KEYLOG_SingleKeyGesture"
    private const val HELD = "Detect long press KEYCODE_POWER"

    fun isHeld(line: String) = line.trim() == HELD

    /** Any app may write a line under any tag, so only those of the system itself count. */
    fun logCommand(sinceMs: Long): List<String> =
        listOf("logcat", "-b", "main,system", "-v", "raw", "-T", LogFollower.since(sinceMs), "--uid=1000", "-s", "$TAG:I")
}
