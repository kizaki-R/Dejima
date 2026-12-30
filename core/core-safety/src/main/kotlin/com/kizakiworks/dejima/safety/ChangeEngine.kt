// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.safety

import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Reads and writes cells with whatever access the current mode offers. */
interface CellIo {
    suspend fun read(cell: Cell): CellRead

    /** Returns null on success or a short reason. Success only means "accepted"; the engine re-reads to be sure. */
    suspend fun write(cell: Cell, value: String?): String?
}

enum class StepOutcome { ALREADY_OK, APPLIED, UNVERIFIED, FAILED }

data class StepResult(val change: Change, val outcome: StepOutcome, val detail: String? = null)

data class ApplyReport(val steps: List<StepResult>) {
    val failed get() = steps.filter { it.outcome == StepOutcome.FAILED }
    val isSuccess get() = failed.isEmpty()
}

enum class RestoreOutcome { RESTORED, KEPT_FOR_OTHER, CHANGED_BY_USER, FAILED }

data class RestoreResult(val entry: SnapshotEntry, val outcome: RestoreOutcome, val detail: String? = null)

data class RestoreReport(val steps: List<RestoreResult>) {
    val conflicts get() = steps.filter { it.outcome == RestoreOutcome.CHANGED_BY_USER }
    val failed get() = steps.filter { it.outcome == RestoreOutcome.FAILED }
    val isSuccess get() = failed.isEmpty() && conflicts.isEmpty()
}

/**
 * The only place that modifies system state: snapshot, write, read back. Rollback puts the original value back
 * unless the user changed it in the meantime or another feature still needs it.
 */
class ChangeEngine(
    private val io: CellIo,
    private val store: SnapshotStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val settleMs: Long = 1_000,
    /** Changes with every start of the phone. */
    private val boot: () -> Int = { 0 },
) {
    private val lock = Mutex()

    suspend fun apply(owner: String, changes: List<Change>, transient: Boolean = false): ApplyReport = lock.withLock {
        // All originals are stored before the first write, because one write may already alter the next cell.
        val before = changes.associateWith { io.read(it.cell) }
        val existing = store.entries.filter { it.owner == owner }.associateBy { it.cell }
        val others = store.entries.filter { it.owner != owner }.associateBy { it.cell }
        val added = before.mapNotNull { (change, read) ->
            if (read !is CellRead.Known || change.cell in existing) return@mapNotNull null
            val foreign = others[change.cell]
            val done = change.cell.satisfies(read, change.target)
            // Record a claim when another feature set this value, so that feature's rollback keeps it for us.
            if (done && foreign == null && !change.cell.droppedBySystem) return@mapNotNull null
            // Null is an original value too: it was not there.
            val original = if (foreign != null) foreign.before else read.value
            SnapshotEntry(owner, change.cell, original, change.target, now(), transient, boot())
        }
        val targets = changes.associate { it.cell to it.target }
        store.update { list ->
            list.map { if (it.owner == owner && it.cell in targets) it.copy(target = targets[it.cell]) else it } + added
        }
        val steps = changes.map { applyOne(owner, it, before.getValue(it), isNew = it.cell !in existing) }
        ApplyReport(if (steps.size > 1 && steps.any { it.outcome == StepOutcome.APPLIED }) recheck(steps) else steps)
    }

    /** One change can make the system reset another one a moment later, even one that was already right. */
    private suspend fun recheck(steps: List<StepResult>): List<StepResult> {
        delay(settleMs)
        return steps.map { step ->
            val (cell, target) = step.change
            val settled = step.outcome == StepOutcome.APPLIED || step.outcome == StepOutcome.ALREADY_OK
            fun lost(read: CellRead) = read is CellRead.Known && !cell.satisfies(read, target)
            if (!settled || cell.volatile || cell.leftToSystem || !lost(io.read(cell))) return@map step
            val error = io.write(cell, target)
            if (cell.hasSideEffects) delay(settleMs)
            val after = readUntil(cell, retry = error == null) { cell.satisfies(it, target) }
            if (lost(after)) StepResult(step.change, StepOutcome.FAILED, error ?: "changed back by the system")
            else StepResult(step.change, StepOutcome.APPLIED)
        }
    }

    private suspend fun applyOne(owner: String, change: Change, before: CellRead, isNew: Boolean): StepResult {
        // Without the original value there is nothing to go back to, so the change is refused.
        if (before !is CellRead.Known) return StepResult(change, StepOutcome.FAILED, (before as CellRead.Unknown).reason)
        if (change.cell.satisfies(before, change.target)) return StepResult(change, StepOutcome.ALREADY_OK)
        val error = io.write(change.cell, change.target)
        if (change.cell.hasSideEffects) delay(settleMs)
        val after = readUntil(change.cell, retry = error == null) { change.cell.satisfies(it, change.target) }
        val met = after is CellRead.Known && change.cell.satisfies(after, change.target)
        return when {
            met -> StepResult(change, StepOutcome.APPLIED)
            error == null && after is CellRead.Unknown -> StepResult(change, StepOutcome.UNVERIFIED, after.reason)
            else -> {
                if (isNew && after is CellRead.Known && after.value == before.value) {
                    // An accepted write may still land later, when nobody remembers the original any more.
                    if (error == null && !change.cell.leftToSystem) io.write(change.cell, before.value)
                    store.update { list -> list.filterNot { it.owner == owner && it.cell == change.cell } }
                }
                StepResult(change, StepOutcome.FAILED, error ?: "value did not change")
            }
        }
    }

    /** Some services answer first and store later. */
    private suspend fun readUntil(cell: Cell, retry: Boolean, done: (CellRead.Known) -> Boolean): CellRead {
        var read = io.read(cell)
        var left = if (retry) READ_RETRIES else 0
        while (left-- > 0 && read is CellRead.Known && !done(read)) {
            delay(settleMs / 2)
            read = io.read(cell)
        }
        return read
    }

    /** @param force also overwrite values the user has edited since */
    suspend fun rollback(owner: String, force: Boolean = false): RestoreReport =
        rollbackWhere(force) { it.owner == owner }

    /** Undo what [owner] changed earlier but no longer asks for, e.g. an app the user removed from the list. */
    suspend fun prune(owner: String, keep: Set<Cell>): RestoreReport =
        rollbackWhere(force = false) { it.owner == owner && it.cell !in keep }

    suspend fun rollbackTransient(): RestoreReport = rollbackWhere(force = false) { it.transient }

    /** A temporary change from before the last start is still in place, for example because Shizuku was down. */
    fun hasTransientLeftOver(): Boolean = store.entries.any { it.transient && it.boot != boot() }

    private suspend fun rollbackWhere(force: Boolean, pick: (SnapshotEntry) -> Boolean): RestoreReport = lock.withLock {
        // Newest first, so nested changes unwind in order.
        val steps = store.entries.filter(pick).asReversed().map { restoreOne(it, force) }
        if (steps.any { it.entry.cell.hasSideEffects && it.outcome == RestoreOutcome.RESTORED }) {
            delay(settleMs)
            steps.filter { it.outcome == RestoreOutcome.RESTORED && !it.entry.cell.volatile && !it.entry.cell.hasSideEffects }
                .forEach { (entry) ->
                    val now = io.read(entry.cell)
                    if (!entry.cell.leftToSystem && now is CellRead.Known && now.value != entry.before) io.write(entry.cell, entry.before)
                }
        }
        RestoreReport(steps)
    }

    private suspend fun restoreOne(entry: SnapshotEntry, force: Boolean): RestoreResult {
        fun forget() = store.update { it - entry }
        if (store.entries.any { it.cell == entry.cell && it.owner != entry.owner }) {
            forget()
            return RestoreResult(entry, RestoreOutcome.KEPT_FOR_OTHER)
        }
        if (entry.cell.leftToSystem) {
            forget()
            return RestoreResult(entry, RestoreOutcome.RESTORED)
        }
        val read = io.read(entry.cell)
        if (read is CellRead.Known) {
            if (read.value == entry.before) {
                forget()
                return RestoreResult(entry, RestoreOutcome.RESTORED)
            }
            val ours = entry.cell.satisfies(read, entry.target)
            if (!ours && !force && !entry.cell.volatile) return RestoreResult(entry, RestoreOutcome.CHANGED_BY_USER)
        }
        val error = io.write(entry.cell, entry.before)
        val after = readUntil(entry.cell, retry = error == null && !entry.cell.volatile) { it.value == entry.before }
        val restored = entry.cell.volatile && error == null ||
            after is CellRead.Known && after.value == entry.before ||
            after is CellRead.Unknown && error == null
        if (!restored) return RestoreResult(entry, RestoreOutcome.FAILED, error ?: "value did not change")
        forget()
        return RestoreResult(entry, RestoreOutcome.RESTORED)
    }

    /** Writes values again that the system has dropped on its own. Runs in turn with undo, so nothing comes back after it. */
    suspend fun reassert(pick: (SnapshotEntry) -> Boolean) = lock.withLock {
        store.entries.filter(pick).distinctBy { it.cell }.forEach { entry ->
            val read = io.read(entry.cell)
            if (read is CellRead.Known && !entry.cell.satisfies(read, entry.target)) io.write(entry.cell, entry.target)
        }
    }

    /** Accept the current values as the new normal after the user edited them on purpose. */
    suspend fun forget(owner: String) = lock.withLock { store.update { list -> list.filterNot { it.owner == owner } } }

    private companion object { const val READ_RETRIES = 3 }
}
