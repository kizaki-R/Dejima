// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import javax.inject.Inject

/** What Google Play services reports about the line that notifications arrive on. */
data class PushStatus(val connected: Boolean, val server: String?, val since: String?, val failedLogins: Int?) {
    companion object {
        /** @return null when this is not the report, for example because the service is not running */
        fun parse(text: String): PushStatus? {
            fun find(pattern: String) = Regex(pattern).find(text)?.groupValues?.get(1)
            val server = find("(?m)^\\s*connected=([^/,\\s]+)")
            val state = find("Is client connected: (true|false)")
            if (server == null && state == null) return null
            val connected = state?.toBoolean() ?: true
            return PushStatus(
                connected, server, find("connectTime=([0-9:]+)").takeIf { connected }, find("failedLogins=(\\d+)")?.toIntOrNull(),
            )
        }
    }
}

class PushConnection @Inject constructor(private val executor: ModeAwareExecutor) {
    suspend fun read(): PushStatus? {
        val report = executor.exec(Command("dumpsys", "activity", "service", "${Google.GMS}/.gcm.GcmService"))
        // The interesting part comes first, so a shortened answer is good enough.
        return if (report.exitCode == 0) PushStatus.parse(report.stdout) else null
    }

    /** Connects again when the line is down, and checks it when it is up. */
    suspend fun reconnect(): Boolean =
        executor.exec(Command("am", "broadcast", "-a", "com.google.android.intent.action.GCM_RECONNECT", "-p", Google.GMS)).isSuccess
}
