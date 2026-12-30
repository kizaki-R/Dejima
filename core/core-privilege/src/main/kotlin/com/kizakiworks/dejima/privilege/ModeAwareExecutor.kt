// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.CommandResult
import com.kizakiworks.dejima.api.PrivilegeExecutor
import com.kizakiworks.dejima.api.WorkingMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModeAwareExecutor @Inject constructor(
    private val modeStore: ModeStore,
    private val shizuku: ShizukuConnection,
    private val root: RootConnection,
) : PrivilegeExecutor {
    private val io: CoroutineDispatcher = Dispatchers.IO
    private val _audit = MutableStateFlow<List<CommandResult>>(emptyList())
    override val auditLog: StateFlow<List<CommandResult>> = _audit.asStateFlow()

    override fun clearAuditLog() {
        _audit.value = emptyList()
    }

    private suspend fun service(): IPrivilegedService? = when (modeStore.mode.value) {
        WorkingMode.NONE -> null
        WorkingMode.BASIC -> shizuku.get()
        WorkingMode.FULL -> root.get() ?: shizuku.get()
    }

    override suspend fun exec(command: Command): CommandResult =
        call(command) { it.exec(command.argv.toTypedArray(), command.timeoutMs) }

    /** Streams a file into the program, so the privileged process never needs access to the user's storage. */
    suspend fun execWithInput(command: Command, input: ParcelFileDescriptor): CommandResult =
        call(command) { it.execWithInput(command.argv.toTypedArray(), input, command.timeoutMs) }

    private suspend fun call(command: Command, block: (IPrivilegedService) -> Bundle): CommandResult {
        val started = System.currentTimeMillis()
        val result = withContext(io) {
            val service = service()
                ?: return@withContext result(command, CommandResult.EXIT_UNAVAILABLE, "", "no privileged service", started)
            try {
                val b = block(service)
                result(
                    command, b.getInt(ResultKeys.EXIT, CommandResult.EXIT_UNAVAILABLE),
                    b.getString(ResultKeys.OUT).orEmpty(), b.getString(ResultKeys.ERR).orEmpty(), started,
                ).copy(truncated = b.getBoolean(ResultKeys.TRUNCATED))
            } catch (e: Exception) {
                result(command, CommandResult.EXIT_UNAVAILABLE, "", "${e.javaClass.simpleName}: ${e.message}", started)
            }
        }
        _audit.update { (it + result.trimmed()).takeLast(AUDIT_SIZE) }
        return result
    }

    private fun result(command: Command, exit: Int, out: String, err: String, started: Long) =
        CommandResult(command, exit, out, err, System.currentTimeMillis() - started, started)

    private fun CommandResult.trimmed() = copy(stdout = stdout.take(AUDIT_TEXT), stderr = stderr.take(AUDIT_TEXT))

    /** Lines of a long running program. Closes when the program or the privileged process ends. */
    fun follow(command: Command): Flow<String> = callbackFlow {
        val service = service() ?: run {
            close(IllegalStateException("no privileged service"))
            return@callbackFlow
        }
        val callback = object : ILineCallback.Stub() {
            override fun onLine(line: String) {
                trySend(line)
            }

            override fun onEnd(exitCode: Int) {
                close()
            }
        }
        val death = android.os.IBinder.DeathRecipient { close(IllegalStateException("privileged process died")) }
        runCatching {
            service.asBinder().linkToDeath(death, 0)
            service.follow(command.argv.toTypedArray(), callback)
        }.onFailure { close(it) }
        awaitClose {
            runCatching { service.stopFollowing(callback) }
            runCatching { service.asBinder().unlinkToDeath(death, 0) }
        }
    }

    private companion object {
        const val AUDIT_SIZE = 200
        const val AUDIT_TEXT = 2_000
    }
}
