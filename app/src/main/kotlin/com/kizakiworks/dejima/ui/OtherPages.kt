// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.AppEntry
import com.kizakiworks.dejima.AppLanguage
import com.kizakiworks.dejima.BuildConfig
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.Page
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.features.AppUpdate
import com.kizakiworks.dejima.privilege.DisableLevel
import com.kizakiworks.dejima.report.Outcome
import com.kizakiworks.dejima.ui.R as LookR

/** Switching off many system apps at once makes it impossible to tell which one caused a problem. */
private const val MAX_SYSTEM_APPS_PER_ROUND = 10
private const val MAX_NOTE = 2_000

/** What Dejima does and the two modes. Nothing is picked for the user. */
@Composable
internal fun ModePage(model: MainViewModel, padding: PaddingValues) {
    val current by model.mode.collectAsStateWithLifecycle()
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val chosen by model.modeChosen.collectAsStateWithLifecycle()
    val inUse = current.takeIf { chosen }
    val (visit, wanted) = model.wantedMode
    var picked by rememberSaveable(visit) { mutableStateOf(wanted ?: inUse) }
    if (!model.isMainUser) {
        PageList(padding) { item { Notice(stringResource(R.string.mode_second_user), serious = false) } }
        return
    }
    fun count(mode: WorkingMode) = model.runtime.features.count { usableIn(mode, it, states.getValue(it.id)) }
    PageList(padding) {
        item("intro") { BodyText(stringResource(R.string.mode_intro), Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 16.dp)) }
        item("cards") {
            ModeCards(
                listOf(
                    ModeCard(
                        stringResource(LookR.string.mode_basic), stringResource(R.string.mode_basic_needs), stringResource(R.string.mode_basic_text), count(WorkingMode.BASIC),
                        inUse == WorkingMode.BASIC, picked == WorkingMode.BASIC,
                    ) { picked = WorkingMode.BASIC },
                    ModeCard(
                        stringResource(LookR.string.mode_full), stringResource(R.string.mode_full_needs), stringResource(R.string.mode_full_text), count(WorkingMode.FULL),
                        inUse == WorkingMode.FULL, picked == WorkingMode.FULL,
                    ) { picked = WorkingMode.FULL },
                ),
            )
        }
        item("go") {
            LookButton(
                stringResource(R.string.guide_next), { picked?.let(model::chooseMode) }, Modifier.fillMaxWidth().padding(top = 20.dp), ButtonKind.MAIN,
                picked != null && (!busy || !chosen), 52.dp,
            )
        }
    }
}

@Composable
internal fun SettingsPage(model: MainViewModel, padding: PaddingValues) {
    val context = LocalContext.current
    val style by model.style.collectAsStateWithLifecycle()
    val theme by model.theme.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::saveBackup) }
    val loadBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::loadBackup) }
    PageList(padding) {
        item("style") {
            Group(Section("style", Zone.OTHER, stringResource(R.string.settings_style)) {
                ThemeChooser(style, model::setStyle, theme, model::setTheme)
            })
        }
        item("language") {
            Group(
                Section(
                    "language", Zone.OTHER, stringResource(R.string.settings_language),
                    listOf(Entry("language", AppLanguage.current(context).title(), stringResource(R.string.language_short), Tone.OFF, "tool_language", open = { model.show(Overlay.Language) })),
                ),
            )
        }
        item("guide") {
            Group(
                Section(
                    "guide", Zone.OTHER, stringResource(R.string.settings_guide),
                    listOf(Entry("guide", stringResource(R.string.guide_again), stringResource(R.string.guide_again_short), Tone.OFF, "refresh", open = { model.open(Page.WELCOME) })),
                ),
            )
        }
        item("remind") {
            val remind by model.remind.collectAsStateWithLifecycle()
            Group(Section("remind", Zone.OTHER, stringResource(R.string.settings_remind)) {
                SwitchLine(stringResource(R.string.remind_title), stringResource(R.string.remind_text), Flip(remind, true) { model.setRemind(!remind) })
                val updates by model.updates.on.collectAsStateWithLifecycle()
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
                SwitchLine(
                    stringResource(R.string.update_auto_title), stringResource(R.string.update_auto_text),
                    Flip(updates, true) {
                        model.updates.set(!updates)
                        if (!updates && Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            })
        }
        item("commands") {
            Group(
                Section(
                    "commands", Zone.OTHER, stringResource(R.string.settings_records),
                    listOf(Entry("log", stringResource(R.string.commands_title), stringResource(R.string.commands_short), Tone.OFF, "x_log", open = { model.open(Page.COMMANDS) })),
                ),
            )
        }
        item("report") {
            Group(
                Section(
                    "report", Zone.OTHER, stringResource(R.string.report_title),
                    listOf(Entry("report", stringResource(R.string.report_make), stringResource(R.string.report_short), Tone.OFF, "x_report", open = {
                        model.makeReport()
                        model.open(Page.REPORT)
                    })),
                ),
            )
        }
        item("backup") {
            Group(Section("backup", Zone.OTHER, stringResource(R.string.backup_title)) {
                BodyText(stringResource(R.string.backup_text))
                Actions {
                    LookButton(stringResource(R.string.action_save), { saveBackup.launch("dejima-backup.json") })
                    LookButton(stringResource(R.string.action_load), { loadBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) })
                }
            })
        }
        item("undo_all") {
            Group(Section("undo_all", Zone.OTHER, stringResource(R.string.undo_all_title)) {
                BodyText(stringResource(R.string.undo_all_text))
                LookButton(stringResource(R.string.undo_all_action), { model.show(Overlay.UndoAll) }, enabled = !busy)
            })
        }
        item("rescue") {
            Group(Section("rescue", Zone.OTHER, stringResource(R.string.rescue_title)) {
                BodyText(stringResource(R.string.rescue_text))
                SelectionContainer { CodeText("su -c 'setprop persist.dejima.off 1'") }
            })
        }
        item("about") {
            Group(
                Section("about", Zone.OTHER, stringResource(R.string.about_title)) {
                    Lockup()
                    BodyText(stringResource(R.string.slogan))
                    Facts(
                        listOf(
                            Fact(stringResource(R.string.about_version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
                            Fact(stringResource(R.string.about_license), "GPL-3.0"),
                        ),
                    )
                    BodyText(stringResource(R.string.about_privacy))
                    Actions {
                        LookButton(stringResource(R.string.update_check), model::checkUpdate, enabled = !busy)
                        LookButton(stringResource(R.string.about_project), { context.show(AppUpdate.PROJECT) })
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                },
            )
        }
    }
}

@Composable
internal fun AppLanguage.title(): String = label ?: stringResource(LookR.string.theme_system)

/** Everything Dejima has run since it was opened. */
@Composable
internal fun CommandsPage(model: MainViewModel, padding: PaddingValues) {
    val log by model.executor.auditLog.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(model::saveCommands) }
    val shown = remember(log, query) {
        val text = query.trim()
        log.asReversed().filter { r -> text.isEmpty() || listOf(r.command.display(), r.stdout, r.stderr).any { it.contains(text, true) } }
    }
    PageList(padding) {
        item("intro") {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                BodyText(stringResource(if (log.isEmpty()) R.string.commands_empty else R.string.commands_text))
                if (log.isNotEmpty()) {
                    SearchField(query, R.string.commands_search) { query = it }
                    LookButton(stringResource(R.string.action_save), { save.launch("dejima-commands.txt") })
                    if (shown.isEmpty()) BodyText(stringResource(R.string.commands_none))
                }
            }
        }
        items(shown) { result ->
            Column(Modifier.padding(horizontal = 4.dp, vertical = 9.dp), Arrangement.spacedBy(6.dp)) {
                BodyText(stringResource(R.string.commands_exit, result.exitCode, result.durationMs))
                val output = result.stderr.ifBlank { result.stdout }.trim().take(600)
                SelectionContainer { Steps(listOfNotNull(result.command.display() to true, output.takeIf { it.isNotEmpty() }?.let { it to true })) }
            }
        }
    }
}

/** Shown in full before it can leave the phone. */
@Composable
internal fun ReportPage(model: MainViewModel, padding: PaddingValues) {
    val text by model.reportText.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(model::saveReport) }
    val title = stringResource(R.string.report_title)
    val feedback = model.feedback
    val context = LocalContext.current
    val parts = remember(text, feedback) { text?.let(feedback::addTo).orEmpty().trim().split("\n\n").filter { it.isNotBlank() } }
    // The keyboard would cover the note.
    Box(Modifier.imePadding()) { PageList(padding) {
        item("intro") {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
                BodyText(stringResource(R.string.report_before))
                BodyText(stringResource(R.string.report_text))
            }
        }
        item("feedback") {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp)) {
                Options(
                    stringResource(R.string.feedback_result),
                    Outcome.entries.map { Option(stringResource(it.label), feedback.outcome == it) { model.feedback = feedback.copy(outcome = it) } }, true,
                )
                if (feedback.outcome != null && feedback.outcome != Outcome.ALL_PASSED) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallTitle(stringResource(R.string.feedback_features))
                        val names = model.runtime.features.filter { it.id in feedback.troubled }.map { stringResource(it.titleRes) }
                        if (names.isNotEmpty()) BodyText(names.joinToString("\n") { "・$it" })
                        LookButton(stringResource(R.string.feedback_pick), { model.show(Overlay.Troubled) })
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        feedback.note, { model.feedback = feedback.copy(note = it.take(MAX_NOTE)) }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.feedback_note)) }, minLines = 3, maxLines = 8,
                    )
                    BodyText(stringResource(R.string.feedback_privacy))
                }
                if (feedback.outcome == null) BodyText(stringResource(R.string.feedback_missing))
                Actions {
                    LookButton(stringResource(R.string.action_mail), { model.mailReport(context) }, kind = ButtonKind.MAIN, enabled = text != null && feedback.outcome != null)
                    LookButton(stringResource(R.string.action_share), { model.shareReport(title) }, enabled = text != null)
                    LookButton(stringResource(R.string.action_save), { save.launch(model.reportName()) }, enabled = text != null)
                    LookButton(stringResource(R.string.report_again), model::makeReport, enabled = text != null)
                }
                if (text == null) BodyText(stringResource(R.string.report_wait))
            }
        }
        items(parts) { part -> SelectionContainer { CodeText(part, Modifier.padding(horizontal = 4.dp, vertical = 9.dp)) } }
    } }
}

internal val Outcome.label: Int
    get() = when (this) {
        Outcome.ALL_PASSED -> R.string.feedback_passed
        Outcome.PARTLY_PASSED -> R.string.feedback_partly
        Outcome.NOT_WORKING -> R.string.feedback_failed
    }

/** Every feature, in the order of the tabs. */
@Composable
internal fun TroubledBody(model: MainViewModel) = Tab.entries.forEach { tab ->
    val features = model.runtime.features.filter { it.category == tab.category }
    if (features.isEmpty()) return@forEach
    SmallTitle(stringResource(tab.titleRes))
    features.forEach { feature ->
        val picked = model.feedback.picked
        CheckLine(stringResource(feature.titleRes), null, feature.id in picked) { on ->
            model.feedback = model.feedback.copy(picked = if (on) picked + feature.id else picked - feature.id)
        }
    }
}

@Composable
private fun SearchField(value: String, label: Int, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true)

@Composable
internal fun PickerPage(model: MainViewModel, feature: Feature) {
    val before = remember(feature) { model.choices.selection(feature.selectionKey) }
    var picked by rememberSaveable(feature.id) { mutableStateOf(before) }
    var query by rememberSaveable { mutableStateOf("") }
    var answers by remember { mutableIntStateOf(0) }
    val apps by produceState<List<AppEntry>?>(null, feature, answers) { value = model.appsFor(feature) }
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refused twice, the system does not ask any more and only the settings are left.
        if (!granted && answers > 0) runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())) }
        answers++
    }
    // Asked for only where the list really stays empty without it.
    val refused = remember(apps) { if (apps?.isEmpty() == true) model.appListPermission() else null }
    LaunchedEffect(refused) { if (refused != null && answers == 0) ask.launch(refused) }
    LifecycleResumeEffect(refused) {
        if (refused != null && model.appListPermission() == null) answers++
        onPauseOrDispose {}
    }
    val full = feature.appFilter == AppFilter.SYSTEM && (picked - before).size >= MAX_SYSTEM_APPS_PER_ROUND
    val busy by model.busy.collectAsStateWithLifecycle()
    val done = Act(stringResource(R.string.action_done), !busy) { model.setSelection(feature, picked) }
    Stage(TopUi(stringResource(feature.titleRes), busy, back = model::close, action = done), null, null) { padding ->
        val list = apps
        val shown = remember(list, query, before) {
            list.orEmpty().filter { query.isBlank() || it.label.contains(query.trim(), true) || it.pkg.contains(query.trim(), true) }.sortedByDescending { it.pkg in before }
        }
        PageList(padding) {
            item("search") {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                    SearchField(query, R.string.picker_search) { query = it }
                    if (full) BodyText(stringResource(R.string.picker_limit, MAX_SYSTEM_APPS_PER_ROUND))
                    if (list == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else if (refused != null) {
                        Notice(stringResource(R.string.picker_refused), serious = false)
                        LookButton(stringResource(R.string.permission_grant), { ask.launch(refused) })
                    } else if (shown.isEmpty()) {
                        BodyText(stringResource(R.string.picker_empty))
                    }
                }
            }
            items(shown, key = { it.pkg }) { app ->
                val on = app.pkg in picked
                Column(Modifier.padding(horizontal = 6.dp)) {
                    CheckLine(
                        app.label, app.pkg.takeIf { it != app.label }, on, enabled = on || !full,
                        trailing = when {
                            app.level == DisableLevel.CAREFUL -> stringResource(R.string.picker_careful)
                            app.usesPush -> stringResource(R.string.picker_push)
                            else -> null
                        },
                        careful = app.level == DisableLevel.CAREFUL,
                    ) { picked = if (it) picked + app.pkg else picked - app.pkg }
                }
            }
        }
    }
}
