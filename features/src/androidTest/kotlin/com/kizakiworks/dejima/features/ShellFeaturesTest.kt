// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.CommandCell
import com.kizakiworks.dejima.api.CommandResult
import com.kizakiworks.dejima.api.DeviceInfo
import com.kizakiworks.dejima.api.EnvironmentStatus
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.StrategySelector
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.api.readWith
import com.kizakiworks.dejima.prefs.ListSetting
import com.kizakiworks.dejima.safety.CellIo
import com.kizakiworks.dejima.safety.ChangeEngine
import com.kizakiworks.dejima.safety.SnapshotStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Applies and undoes every feature that only needs the shell identity, which is what Shizuku offers, and checks
 * that the phone ends up exactly as before. Changes real settings, so it refuses to run outside an emulator.
 */
@RunWith(AndroidJUnit4::class)
class ShellFeaturesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    private fun run(command: Command): CommandResult {
        val (output, input) = instrumentation.uiAutomation.executeShellCommandRw("sh")
        val errors = "/data/local/tmp/dejima-test-err"
        ParcelFileDescriptor.AutoCloseOutputStream(input).use {
            val line = command.argv.joinToString(" ") { arg -> "'" + arg.replace("'", "'\\''") + "'" }
            it.write("$line 2>$errors </dev/null; printf '\\n#%d#\\n' $?; cat $errors\n".toByteArray())
        }
        val text = ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().readText()
        val end = Regex("\n#(\\d+)#\n").findAll(text).last()
        return CommandResult(command, end.groupValues[1].toInt(), text.substring(0, end.range.first), text.substring(end.range.last + 1), 0, 0)
    }

    private val io = object : CellIo {
        override suspend fun read(cell: Cell): CellRead = when (cell) {
            is CommandCell -> cell.readWith(::run)
            is SettingListItemCell -> (read(cell.list) as CellRead.Known).let { CellRead.Known("1".takeIf { _ -> cell.item in ListSetting.parse(it.value) }) }
            else -> CellRead.Unknown("not a shell cell")
        }

        override suspend fun write(cell: Cell, value: String?): String? = run((cell as CommandCell).writeCommand(value)).let {
            if (it.isSuccess) null else it.stderr
        }
    }

    private val phone = object : FeatureContext {
        override val env = EnvironmentStatus(mode = WorkingMode.BASIC, shizuku = ShizukuState.READY)
        override val device = DeviceInfo(
            Build.MANUFACTURER, Build.BRAND, Build.MODEL, Build.VERSION.SDK_INT, "", "generic", "Android", null, RomRegion.UNKNOWN, 1080,
        )
        override fun selection(key: String) =
            if (key == "system_debloat") setOf("com.google.android.apps.maps", "com.google.android.youtube").filterTo(mutableSetOf(), ::isInstalled)
            else setOf("com.google.android.apps.maps", "com.android.chrome").filterTo(mutableSetOf(), ::isInstalled)
        override fun option(featureId: String, key: String): String? = null
        override fun isInstalled(pkg: String) = "package:$pkg" in run(Command("pm", "list", "packages", pkg)).stdout.lines()
        override fun hasSystemFeature(name: String) = app.packageManager.hasSystemFeature(name)
        override fun hasService(component: String) = isInstalled(component.substringBefore('/'))
        override fun mayDisable(pkg: String) = true
        override fun holdsPermission(pkg: String, permission: String) = app.packageManager.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED
        override val missingGoogleConfig: List<String> = emptyList()
        override val fixedConnectivityCheck = false
        override val passkeyWindow: String? = null
        override val brandAssistants: List<String> = emptyList()
        override val installedAssistants: List<String> = emptyList()
        // Every keyboard, no matter which app was picked. The one in use has to survive this.
        override fun keyboards(pkg: String) = run(Command("ime", "list", "-a", "-s")).stdout.lines().filter { it.isNotBlank() }
        override fun undoneSinceStart(featureId: String) = false
        override suspend fun read(cell: Cell) = io.read(cell)
    }

    @Test fun everyShellFeatureAppliesAndRestores() = runBlocking {
        assumeTrue("emulator only", Build.HARDWARE in setOf("ranchu", "goldfish"))
        assertTrue("not the shell identity: " + run(Command("id")).stdout, "uid=2000" in run(Command("id")).stdout)
        val problems = mutableListOf<String>()
        val log = mutableListOf<String>()
        val file = File(app.cacheDir, "snapshots-test.json").apply { delete() }
        for (feature in allFeatures()) {
            val way = StrategySelector.select(feature, phone)
            if (way == null || !setOf(Capability.SHELL).containsAll(way.requires)) {
                log += "${feature.id}: not available"
                continue
            }
            val changes = way.changes(phone).filter { it.cell is CommandCell || it.cell is SettingListItemCell }
            val before = changes.associate { it.cell to io.read(it.cell) }
            val engine = ChangeEngine(io, SnapshotStore(file))
            val report = engine.apply(feature.id, changes, feature.temporary)
            report.failed.forEach { problems += "${feature.id} apply ${it.change.cell.id}: ${it.detail}" }
            val restore = engine.rollback(feature.id)
            (restore.failed + restore.conflicts).forEach { problems += "${feature.id} undo ${it.entry.cell.id}: ${it.outcome} ${it.detail}" }
            changes.filterNot { it.cell.volatile }.forEach {
                val after = io.read(it.cell)
                if (after != before[it.cell]) problems += "${feature.id} left ${it.cell.id}: ${before[it.cell]} -> $after"
            }
            log += "${feature.id}: " + report.steps.joinToString { s -> "${s.change.cell.id.substringAfterLast('/')}=${s.outcome}" }
            assertTrue(SnapshotStore(file).entries.none { it.owner == feature.id } || restore.failed.isNotEmpty() || restore.conflicts.isNotEmpty())
        }
        log.forEach { android.util.Log.i("DejimaTest", it) }
        assertEquals("", problems.joinToString("\n"))
    }
}
