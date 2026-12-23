package com.kizakiworks.dejima.ui

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.BuildConfig
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.features.AppUpdate

/** Everything Dejima has run since it was opened. */
@Composable
fun CommandsPage(model: MainViewModel, insets: PaddingValues) {
    val log by model.executor.auditLog.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(model::saveCommands) }
    val shown = remember(log, query) {
        val text = query.trim()
        log.asReversed().filter { r -> text.isEmpty() || listOf(r.command.display(), r.stdout, r.stderr).any { it.contains(text, true) } }
    }
    PanelGrid(pagePadding(insets)) {
        fullWidth("intro") { BodyText(stringResource(if (log.isEmpty()) R.string.commands_empty else R.string.commands_text)) }
        if (log.isNotEmpty()) fullWidth("search") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.commands_search)) }, singleLine = true)
                OutlinedButton({ save.launch("dejima-commands.txt") }) { Text(stringResource(R.string.action_save)) }
                if (shown.isEmpty()) BodyText(stringResource(R.string.commands_none))
            }
        }
        shown.forEach { result ->
            item {
                Panel {
                    SelectionContainer { CodeText(result.command.display()) }
                    StatusLine(if (result.isSuccess) HealthState.HEALTHY else HealthState.WARNING, text = stringResource(R.string.commands_exit, result.exitCode, result.durationMs))
                    val output = result.stderr.ifBlank { result.stdout }.trim().take(600)
                    if (output.isNotEmpty()) SelectionContainer { CodeText(output) }
                }
            }
        }
    }
}

@Composable
fun AboutPage(model: MainViewModel, insets: PaddingValues) {
    val context = LocalContext.current
    val dynamic by model.dynamicColor.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val saveReport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(model::saveReport) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::saveBackup) }
    val loadBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::loadBackup) }
    PanelGrid(pagePadding(insets)) {
        item("about") {
            Panel {
                PanelTitle(stringResource(R.string.app_name))
                BodyText(stringResource(R.string.app_description))
                FactRow(stringResource(R.string.about_version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                FactRow(stringResource(R.string.about_license), "GPL-3.0")
                BodyText(stringResource(R.string.about_privacy))
                BodyText(stringResource(R.string.about_updates))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(model::checkUpdate, enabled = !busy) { Text(stringResource(R.string.update_check)) }
                    OutlinedButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, AppUpdate.PROJECT.toUri())) } }) {
                        Text(stringResource(R.string.about_project))
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        item("report") {
            Panel {
                PanelTitle(stringResource(R.string.report_title))
                BodyText(stringResource(R.string.report_text))
                OutlinedButton({ saveReport.launch("dejima-report.txt") }) { Text(stringResource(R.string.action_save)) }
            }
        }
        item("backup") {
            Panel {
                PanelTitle(stringResource(R.string.backup_title))
                BodyText(stringResource(R.string.backup_text))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ saveBackup.launch("dejima-backup.json") }) { Text(stringResource(R.string.action_save)) }
                    OutlinedButton({ loadBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) {
                        Text(stringResource(R.string.action_load))
                    }
                }
            }
        }
        item("undo_all") {
            var confirm by rememberSaveable { mutableStateOf(false) }
            Panel {
                PanelTitle(stringResource(R.string.undo_all_title))
                BodyText(stringResource(R.string.undo_all_text))
                OutlinedButton({ confirm = true }) { Text(stringResource(R.string.undo_all_action)) }
            }
            if (confirm) AlertDialog(
                { confirm = false },
                confirmButton = { Button({ confirm = false; model.undoAll() }) { Text(stringResource(R.string.undo_all_action)) } },
                dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
                title = { Text(stringResource(R.string.undo_all_title)) },
                text = { Text(stringResource(R.string.undo_all_confirm)) },
            )
        }
        item("rescue") {
            Panel {
                PanelTitle(stringResource(R.string.rescue_title))
                BodyText(stringResource(R.string.rescue_text))
                SelectionContainer { CodeText("su -c 'setprop persist.dejima.off 1'") }
            }
        }
        if (Build.VERSION.SDK_INT >= 31) item("look") {
            Panel {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(dynamic, role = Role.Switch, onValueChange = model::setDynamicColor),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(stringResource(R.string.about_dynamic), Modifier.weight(1f))
                    Switch(dynamic, null)
                }
            }
        }
        item("credits") {
            Panel {
                PanelTitle(stringResource(R.string.credits_title))
                BodyText(stringResource(R.string.credits_text))
                CodeText(CREDITS)
            }
        }
    }
}

/** Names and licences are the same in every language. The full texts are in NOTICE. */
private const val CREDITS = """fcmfix (kooritea), MIT
fcmfix-coloros (kooritea, ByteJuno), MIT
mos-fcmfix-magicos (superboyyy), MIT
hyperos-cn-notification-fix (waleed46shah), MIT
MiCTS (parallelcc), GPL-3.0
Universal Android Debloater NG, GPL-3.0
Shizuku API (RikkaApps), MIT
libsu (topjohnwu), Apache-2.0
libxposed, Apache-2.0
AndroidHiddenApiBypass (LSPosed), Apache-2.0
AndroidX, Kotlin, Dagger Hilt, Apache-2.0"""
