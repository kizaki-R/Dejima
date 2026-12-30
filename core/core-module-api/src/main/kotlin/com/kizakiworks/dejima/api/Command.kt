// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.api

import kotlinx.coroutines.flow.StateFlow

/** An argv-style command. Never joined into a shell string, so values cannot inject shell syntax. */
data class Command(
    val argv: List<String>,
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    init {
        require(argv.isNotEmpty()) { "empty command" }
        require(argv.none { '\u0000' in it }) { "NUL in argument" }
    }

    constructor(vararg argv: String) : this(argv.toList())

    /** Human readable form for previews and the audit log only. It is never executed. */
    fun display(): String = argv.joinToString(" ") { if (SAFE.matches(it)) it else "'" + it.replace("'", "'\\''") + "'" }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 10_000L
        private val SAFE = Regex("[A-Za-z0-9_@%+=:,./-]+")
    }
}

data class CommandResult(
    val command: Command,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val timestamp: Long,
    /** Only the beginning of the output arrived, so nothing may be concluded from it. */
    val truncated: Boolean = false,
) {
    val isSuccess: Boolean get() = exitCode == 0 && !truncated

    companion object {
        const val EXIT_TIMEOUT = -1
        const val EXIT_UNAVAILABLE = -2
    }
}

/** Runs commands with whatever identity the current mode provides. Feature code sees nothing below this. */
interface PrivilegeExecutor {
    val auditLog: StateFlow<List<CommandResult>>
    suspend fun exec(command: Command): CommandResult
    fun clearAuditLog()
}

object Identifiers {
    private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*")
    private val COMPONENT = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)*/\\.?[A-Za-z0-9_$]+(\\.[A-Za-z0-9_$]+)*")

    fun isPackage(value: String): Boolean = value.length <= 255 && PACKAGE.matches(value)
    fun isComponent(value: String): Boolean = value.length <= 512 && COMPONENT.matches(value)
}
