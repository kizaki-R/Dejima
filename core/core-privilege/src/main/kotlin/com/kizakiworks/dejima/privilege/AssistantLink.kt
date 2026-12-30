// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.os.Build
import android.os.SystemClock

/**
 * ColorOS ends the Google app now and then, and Android does not always connect to it again as the assistant. Requests
 * to show it still succeed then, but nothing appears. Writing the setting again makes Android connect once more.
 */
internal class AssistantLink(private val run: (List<String>) -> String?) {
    /** @return whether there was anything to repair */
    fun repair(): Boolean {
        if (!FrozenGoogle.isExpectedOn(Build.MANUFACTURER) || !isLost()) return false
        val service = run(READ)?.trim()?.takeIf { '/' in it } ?: return false
        try {
            write("")
        } finally {
            write(service)
        }
        val end = SystemClock.elapsedRealtime() + CONNECT_MS
        while (isLost() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(100)
        return true
    }

    private fun isLost() = run(listOf("dumpsys", "voiceinteraction"))?.let(::isLost) == true

    private fun write(value: String) = run(listOf("settings", "--user", "0", "put", "secure", KEY, value))

    companion object {
        private const val KEY = "voice_interaction_service"
        private const val CONNECT_MS = 2_000L
        private val READ = listOf("settings", "--user", "0", "get", "secure", KEY)
        private val STATE = Regex("""mBound=\w+ mService=(\S+)""")

        /** What cannot be read counts as connected. */
        fun isLost(dump: String): Boolean = STATE.find(dump)?.let { it.groupValues[1] == "null" } == true
    }
}
