// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.safety

import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.RoleCell
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.StandbyBucketCell
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChangeEngineTest {
    @get:Rule val tmp = TemporaryFolder()
    private val a = SettingCell(SettingsNamespace.GLOBAL, "a")
    private val b = SettingCell(SettingsNamespace.GLOBAL, "b")

    @Test fun slowWritesAreWaitedForAndRestored() = runTest {
        val io = object : CellIo {
            var value: String? = "1"
            var pending: Pair<Int, String?>? = null
            override suspend fun read(cell: Cell): CellRead {
                pending = pending?.let { (reads, next) -> if (reads == 0) { value = next; null } else reads - 1 to next }
                return CellRead.Known(value)
            }
            override suspend fun write(cell: Cell, value: String?): String? { pending = 1 to value; return null }
        }
        val engine = ChangeEngine(io, store())
        assertTrue(engine.apply("f", listOf(Change(a, "2"))).isSuccess)
        assertTrue(engine.rollback("f").isSuccess)
        assertEquals("1", io.value)
    }

    private class FakeIo(val state: MutableMap<Cell, String?> = mutableMapOf()) : CellIo {
        var ignoreWrites = false
        var unreadable = false
        var beforeWrite: () -> Unit = {}
        override suspend fun read(cell: Cell) = if (unreadable) CellRead.Unknown("denied") else CellRead.Known(state[cell])
        override suspend fun write(cell: Cell, value: String?): String? {
            beforeWrite()
            if (!ignoreWrites) state[cell] = value
            return null
        }
    }

    private fun store() = SnapshotStore(File(tmp.root, "s/snap.json"))

    @Test fun applyThenRollbackRestoresIncludingUnset() = runTest {
        val io = FakeIo(mutableMapOf(a to "1", b to null))
        val store = store()
        val engine = ChangeEngine(io, store)
        assertTrue(engine.apply("f", listOf(Change(a, "2"), Change(b, "x"))).isSuccess)
        assertTrue(engine.rollback("f").isSuccess)
        assertEquals("1", io.state[a])
        assertEquals(null, io.state[b])
        assertTrue(store.entries.isEmpty())
    }

    @Test fun snapshotIsOnDiskBeforeTheWrite() = runTest {
        val io = FakeIo(mutableMapOf(a to "1"))
        val store = store()
        var seen: List<SnapshotEntry> = emptyList()
        io.beforeWrite = { seen = store().entries }
        ChangeEngine(io, store).apply("f", listOf(Change(a, "2")))
        assertEquals("1", seen.single().before)
    }

    @Test fun applyingTwiceKeepsTheFirstOriginal() = runTest {
        val io = FakeIo(mutableMapOf(a to "1"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(a, "2")))
        engine.apply("f", listOf(Change(a, "3")))
        engine.rollback("f")
        assertEquals("1", io.state[a])
    }

    @Test fun acceptedButIneffectiveWriteIsAFailure() = runTest {
        val io = FakeIo(mutableMapOf(a to "1")).apply { ignoreWrites = true }
        val store = store()
        val report = ChangeEngine(io, store).apply("f", listOf(Change(a, "2")))
        assertEquals(StepOutcome.FAILED, report.steps.single().outcome)
        assertTrue(store.entries.isEmpty())
    }

    @Test fun refusesToChangeWhatItCannotRead() = runTest {
        val io = FakeIo(mutableMapOf(a to "1")).apply { unreadable = true }
        val report = ChangeEngine(io, store()).apply("f", listOf(Change(a, "2")))
        assertEquals(StepOutcome.FAILED, report.steps.single().outcome)
        assertEquals("1", io.state[a])
    }

    @Test fun userEditIsNotOverwrittenUnlessForced() = runTest {
        val io = FakeIo(mutableMapOf(a to "1"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(a, "2")))
        io.state[a] = "9"
        assertEquals(RestoreOutcome.CHANGED_BY_USER, engine.rollback("f").steps.single().outcome)
        assertEquals("9", io.state[a])
        assertTrue(engine.rollback("f", force = true).isSuccess)
        assertEquals("1", io.state[a])
    }

    @Test fun sharedCellSurvivesUntilTheLastOwnerLeaves() = runTest {
        // Null means that it was not there at all, which is what an undo has to bring back as well.
        for (order in listOf(listOf("f", "g"), listOf("g", "f"))) for (original in listOf("1", null)) {
            val io = FakeIo(mutableMapOf(a to original))
            val store = SnapshotStore(File(tmp.root, "$order$original.json"))
            val engine = ChangeEngine(io, store)
            engine.apply("f", listOf(Change(a, "2")))
            engine.apply("g", listOf(Change(a, "2")))
            assertEquals(RestoreOutcome.KEPT_FOR_OTHER, engine.rollback(order[0]).steps.single().outcome)
            assertEquals("2", io.state[a])
            engine.rollback(order[1])
            assertEquals(original, io.state[a])
        }
    }

    @Test fun volatileCellIsRestoredEvenAfterDrift() = runTest {
        val item = SettingListItemCell(a, "a.b")
        val io = FakeIo(mutableMapOf(item to "x"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(item, "1")))
        io.state[item] = null
        assertTrue(engine.rollback("f").isSuccess)
        assertEquals("x", io.state[item])
    }

    /** Writing the old bucket back would pin the app there. */
    @Test fun bucketIsHandedBackToTheSystem() = runTest {
        val bucket = StandbyBucketCell("a.b")
        val io = FakeIo(mutableMapOf(bucket to "rare"))
        val store = store()
        val engine = ChangeEngine(io, store)
        engine.apply("f", listOf(Change(bucket, "active")))
        assertTrue(engine.rollback("f").isSuccess)
        assertEquals("active", io.state[bucket])
        assertTrue(store.entries.isEmpty())
    }

    @Test fun leftOverIsRecognisedByTheStartNotTheClock() = runTest {
        val io = FakeIo(mutableMapOf(a to "1"))
        val first = ChangeEngine(io, store(), now = { 999_999 }, boot = { 7 })
        first.apply("wizard", listOf(Change(a, "2")), transient = true)
        assertFalse(first.hasTransientLeftOver())
        assertTrue(ChangeEngine(io, store(), now = { 1 }, boot = { 8 }).hasTransientLeftOver())
    }

    @Test fun onlyTransientEntriesAreUndoneAtBoot() = runTest {
        val io = FakeIo(mutableMapOf(a to "1", b to "1"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(a, "2")))
        engine.apply("wizard", listOf(Change(b, "2")), transient = true)
        ChangeEngine(io, store()).rollbackTransient()
        assertEquals("2", io.state[a])
        assertEquals("1", io.state[b])
    }

    @Test fun roleCallbackDoesNotSpoilOriginals() = runTest {
        // Changing the role makes the system rewrite the assistant setting, in both directions.
        val role = RoleCell("android.app.role.ASSISTANT")
        val io = object : CellIo {
            val state = mutableMapOf<Cell, String?>(role to "vendor", a to null)
            override suspend fun read(cell: Cell) = CellRead.Known(state[cell])
            override suspend fun write(cell: Cell, value: String?): String? {
                state[cell] = value
                if (cell == role) state[a] = "$value/svc"
                return null
            }
        }
        val engine = ChangeEngine(io, store())
        assertTrue(engine.apply("assistant", listOf(Change(role, "google"), Change(a, "google/voice"))).isSuccess)
        assertEquals("google/voice", io.state[a])
        assertTrue(engine.rollback("assistant").isSuccess)
        assertEquals("vendor", io.state[role])
        assertEquals(null, io.state[a])
    }

    @Test fun pruneOnlyUndoesWhatIsNoLongerWanted() = runTest {
        val io = FakeIo(mutableMapOf(a to "1", b to "1"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(a, "2"), Change(b, "2")))
        engine.prune("f", setOf(a))
        assertEquals("2", io.state[a])
        assertEquals("1", io.state[b])
    }

    @Test fun damagedFileIsReportedAndKept() {
        val file = File(tmp.root, "bad.json").apply { writeText("{oops") }
        assertThrows(SnapshotCorruptedException::class.java) { SnapshotStore(file).entries }
        assertTrue(File(tmp.root, "bad.json.corrupt").exists())
    }

    @Test fun damagedFileIsReplacedByItsCopy() = runTest {
        val file = File(tmp.root, "twice.json")
        val io = FakeIo(mutableMapOf(a to "1", b to "1"))
        ChangeEngine(io, SnapshotStore(file)).apply("f", listOf(Change(a, "2")))
        ChangeEngine(io, SnapshotStore(file)).apply("g", listOf(Change(b, "2")))
        file.writeText("{oops")
        assertEquals(listOf("f", "g"), SnapshotStore(file).entries.map { it.owner })
        ChangeEngine(io, SnapshotStore(file)).rollback("f")
        ChangeEngine(io, SnapshotStore(file)).rollback("g")
        assertEquals("1", io.state[a])
        assertEquals("1", io.state[b])
        // What was undone must not come back with the copy either.
        file.writeText("{oops")
        assertTrue(SnapshotStore(file).entries.isEmpty())
    }

    /** Writing [a] makes the system reset [b] afterwards, [times] times in a row. */
    private inner class Resetting(var times: Int) : CellIo {
        val state = mutableMapOf<Cell, String?>(a to "old", b to "ours")
        override suspend fun read(cell: Cell): CellRead {
            if (state[a] == "new" && times > 0 && state[b] == "ours") { times--; state[b] = "system" }
            return CellRead.Known(state[cell])
        }
        override suspend fun write(cell: Cell, value: String?): String? { state[cell] = value; return null }
    }

    @Test fun valuesResetByAnotherStepAreRepaired() = runTest {
        val io = Resetting(1)
        val report = ChangeEngine(io, store()).apply("f", listOf(Change(a, "new"), Change(b, "ours")))
        assertTrue(report.isSuccess)
        assertEquals("ours", io.state[b])
    }

    @Test fun aSystemThatKeepsResettingIsReported() = runTest {
        val report = ChangeEngine(Resetting(100), store()).apply("f", listOf(Change(a, "new"), Change(b, "ours")))
        assertEquals(listOf(b), report.failed.map { it.change.cell })
    }

    @Test fun listEntriesAreWatchedEvenWhenAlreadyThere() = runTest {
        val item = SettingListItemCell(a, "a.b")
        val io = FakeIo(mutableMapOf(item to "1"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(item, "1")))
        io.state[item] = null
        engine.reassert { true }
        assertEquals("1", io.state[item])
        // It was there before Dejima, so undoing leaves it alone.
        assertTrue(engine.rollback("f").isSuccess)
        assertEquals("1", io.state[item])
    }

    @Test fun droppedValuesComeBackButNotAfterUndo() = runTest {
        val io = FakeIo(mutableMapOf(a to "1", b to "1"))
        val engine = ChangeEngine(io, store())
        engine.apply("f", listOf(Change(a, "2"), Change(b, "2")))
        io.state[a] = "1"
        engine.reassert { it.cell == a }
        assertEquals("2", io.state[a])
        engine.rollback("f")
        engine.reassert { true }
        assertEquals("1", io.state[a])
        assertEquals("1", io.state[b])
    }

    @Test fun entriesOfAnotherVersionAreKeptAndDoNotBlockTheRest() = runTest {
        val file = File(tmp.root, "new.json").apply {
            writeText("""{"version":1,"entries":[{"owner":"z","cell":{"type":"from_the_future","x":1},"before":"5","target":"6","takenAt":1}]}""")
        }
        val io = FakeIo(mutableMapOf(a to "1"))
        val engine = ChangeEngine(io, SnapshotStore(file))
        assertTrue(engine.apply("f", listOf(Change(a, "2"))).isSuccess)
        assertEquals(1, SnapshotStore(file).entries.size)
        assertEquals(1, SnapshotStore(file).unreadable)
        assertTrue(engine.rollback("f").isSuccess)
        assertTrue("from_the_future" in file.readText())
    }
}
