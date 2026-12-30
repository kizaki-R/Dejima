// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import java.io.File

/** How much of Dejima may load during this start. */
enum class BootLevel { FULL, STATUS_ONLY, NOTHING }

/**
 * Stops a hook from causing an endless restart. The kernel's boot id tells a crash of system_server, which keeps the
 * id, from a restart by the user. Starts that never finished count as failures too. After [limit] failures only the
 * status channel loads, and if that does not help either, nothing does. The block stays until the configuration,
 * Dejima or the system changes. Such a change also clears the count: only the user can make one, so it means that the
 * phone was usable, and people who try out switches often restart just the Android part, which keeps the boot id.
 */
class BootGuard(private val file: File, private val bootId: String, private val limit: Int = 2) {
    private data class State(
        val bootId: String, val finished: Boolean, val failures: Int, val blocked: Int?,
        /** What the start ran with. */
        val config: Int?,
    )

    /** @param config identifies what is about to run, or null when the configuration could not be read */
    @Synchronized
    fun onStart(config: Int?): BootLevel {
        val last = read()
        val failed = last != null && (last.bootId == bootId || !last.finished)
        val failures = when {
            last == null -> 0
            last.blocked == null && config != null && last.config != null && last.config != config -> 0
            failed -> last.failures + 1
            last.blocked != null -> last.failures
            else -> 0
        }
        val stillBlocked = last?.blocked != null && (config == null || last.blocked == config)
        fun state(failures: Int, blocked: Int?) = State(bootId, false, failures, blocked, config ?: last?.config)
        val (next, level) = when {
            stillBlocked && failures >= limit -> state(failures, last.blocked) to BootLevel.NOTHING
            stillBlocked -> state(failures, last.blocked) to BootLevel.STATUS_ONLY
            // A changed configuration starts afresh.
            last?.blocked != null -> state(0, null) to BootLevel.FULL
            failures >= limit && config == null -> state(failures, null) to BootLevel.NOTHING
            failures >= limit -> state(0, config) to BootLevel.STATUS_ONLY
            config == null -> state(failures, null) to BootLevel.STATUS_ONLY
            else -> state(failures, null) to BootLevel.FULL
        }
        // If the state cannot be stored there is no safety net, so load nothing at all.
        return if (write(next)) level else BootLevel.NOTHING
    }

    /** The system is up. From here on a new boot id means the user restarted the phone. */
    @Synchronized
    fun onFinished() {
        read()?.let { write(it.copy(finished = true)) }
    }

    /**
     * Nothing crashed for a long time, so earlier failures no longer count. Neither does the next start with the same
     * boot id: people with a temporary root restart only the Android part, and that is not a crash.
     */
    @Synchronized
    fun onStable() {
        read()?.let { write(it.copy(bootId = ANY_BOOT, failures = 0)) }
    }

    /** For other processes: whether system_server has already given up on the hooks. */
    fun isBlocked(): Boolean = read()?.blocked != null

    private fun read(): State? {
        val parts = runCatching { file.readText().trim().split(' ') }.getOrNull() ?: return null
        if (parts.size < 3) return null
        return State(
            parts[0], parts[1] == "1", parts[2].toIntOrNull() ?: 0,
            blocked = parts.getOrNull(3)?.toIntOrNull(), config = parts.getOrNull(4)?.toIntOrNull(),
        )
    }

    private fun write(state: State): Boolean = runCatching {
        file.writeText(
            listOf(state.bootId, if (state.finished) 1 else 0, state.failures, state.blocked ?: "-", state.config ?: "-").joinToString(" "),
        )
    }.isSuccess

    companion object {
        const val PATH = "/data/system/dejima_boot"
        private const val ANY_BOOT = "-"
        fun currentBootId(): String = File("/proc/sys/kernel/random/boot_id").readText().trim()
    }
}
