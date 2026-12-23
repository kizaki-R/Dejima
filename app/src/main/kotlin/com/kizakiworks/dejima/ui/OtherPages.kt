package com.kizakiworks.dejima.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.AppEntry
import com.kizakiworks.dejima.BuildConfig
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.Page
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.features.AppUpdate
import com.kizakiworks.dejima.privilege.DisableLevel
import com.kizakiworks.dejima.privilege.ModuleState
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.ui.R as LookR

/** Switching off many system apps at once makes it impossible to tell which one caused a problem. */
private const val MAX_SYSTEM_APPS_PER_ROUND = 10
private const val SHIZUKU_SITE = "https://shizuku.rikka.app/"

private fun Context.show(address: String) = runCatching { startActivity(Intent(Intent.ACTION_VIEW, address.toUri())) }

/** The two modes and what is left to do for the one that is looked at. */
@Composable
internal fun ModePage(model: MainViewModel, padding: PaddingValues) {
    val current by model.mode.collectAsStateWithLifecycle()
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val env by model.environment.status.collectAsStateWithLifecycle()
    val chosen by model.modeChosen.collectAsStateWithLifecycle()
    val inUse = current.takeIf { chosen }
    val (visit, wanted) = model.wantedMode
    var viewed by rememberSaveable(visit) { mutableStateOf(wanted ?: current) }
    if (!model.isMainUser) {
        PageList(padding) { item { Notice(stringResource(R.string.mode_second_user), serious = false) } }
        return
    }
    fun count(mode: WorkingMode) = model.runtime.features.count { usableIn(mode, it, states.getValue(it.id)) }
    PageList(padding) {
        item("intro") { BodyText(stringResource(R.string.mode_intro), Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) }
        item("cards") {
            ModeCards(
                listOf(
                    ModeCard(
                        stringResource(LookR.string.mode_basic), stringResource(R.string.mode_basic_needs), stringResource(R.string.mode_basic_text), count(WorkingMode.BASIC),
                        inUse == WorkingMode.BASIC, viewed == WorkingMode.BASIC,
                    ) { viewed = WorkingMode.BASIC },
                    ModeCard(
                        stringResource(LookR.string.mode_full), stringResource(R.string.mode_full_needs), stringResource(R.string.mode_full_text), count(WorkingMode.FULL),
                        inUse == WorkingMode.FULL, viewed == WorkingMode.FULL,
                    ) { viewed = WorkingMode.FULL },
                ),
            )
        }
        item("steps") {
            Group(Section("steps", Zone.READY, stringResource(R.string.mode_steps), if (viewed == WorkingMode.FULL) fullSteps(model, inUse == viewed) else basicSteps(model)))
        }
        item("go") {
            val name = stringResource(if (viewed == WorkingMode.FULL) LookR.string.mode_full else LookR.string.mode_basic)
            Column(Modifier.padding(top = 18.dp), Arrangement.spacedBy(12.dp)) {
                if (inUse != viewed) {
                    LookButton(stringResource(R.string.mode_use, name), { model.chooseMode(viewed) }, Modifier.fillMaxWidth(), ButtonKind.MAIN, !busy || !chosen, 52.dp)
                } else {
                    LookButton(stringResource(R.string.action_done), { model.open(Page.MAIN) }, Modifier.fillMaxWidth(), ButtonKind.MAIN, height = 52.dp)
                }
                if (inUse == viewed && Capability.SHELL in env.capabilities && !env.hasSecureSettings) {
                    BodyText(stringResource(R.string.permission_text))
                    LookButton(stringResource(R.string.permission_grant), model::keepSettingsPermission, enabled = !busy)
                }
            }
        }
    }
}

@Composable
private fun step(key: String, title: Int, status: String, done: Boolean, icon: String, act: Act? = null): Entry =
    Entry(key, stringResource(title), status, if (done) Tone.GOOD else Tone.OFF, icon, act = act.takeIf { !done }, open = act?.run.takeIf { !done })

@Composable
private fun basicSteps(model: MainViewModel): List<Entry> {
    val context = LocalContext.current
    val env by model.environment.status.collectAsStateWithLifecycle()
    val running = env.shizuku == ShizukuState.NOT_GRANTED || env.shizuku == ShizukuState.READY
    val start = if (env.shizuku == ShizukuState.NOT_INSTALLED) {
        Act(stringResource(R.string.shizuku_get)) { context.show(SHIZUKU_SITE) }
    } else {
        Act(stringResource(R.string.shizuku_open)) {
            runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(ShizukuConnection.MANAGER_PACKAGE)) }
        }
    }
    return listOf(
        step("shizuku", R.string.step_start_shizuku, if (running) stringResource(R.string.access_ready) else shizukuText(env.shizuku), running, "system_shizuku", start),
        step(
            "grant", R.string.step_allow_dejima, stringResource(if (env.shizuku == ShizukuState.READY) R.string.access_ready else R.string.step_allow_dejima_text),
            env.shizuku == ShizukuState.READY, "push_connection", Act(stringResource(R.string.access_grant), run = model::requestShizuku).takeIf { running },
        ),
    )
}

/** Root and the module can only be looked at once this mode is in use, because looking means asking for root. */
@Composable
private fun fullSteps(model: MainViewModel, inUse: Boolean): List<Entry> {
    val env by model.environment.status.collectAsStateWithLifecycle()
    val module by model.rootModule.status.collectAsStateWithLifecycle()
    val framework by model.hooks.framework.collectAsStateWithLifecycle()
    val root = Capability.ROOT in env.capabilities
    val state = module?.state?.takeIf { root }
    val installed = state != null && state != ModuleState.NOT_INSTALLED && state != ModuleState.RESCUED
    val live = installed && env.bootModuleActive && env.systemHookLoaded
    return listOf(
        step(
            "root", R.string.step_root, if (root) env.rootProvider?.displayName.orEmpty() else stringResource(if (inUse) R.string.access_no_root else R.string.step_root_text), root,
            "push_connection", if (inUse) Act(stringResource(R.string.hook_retry), run = model::refresh) else null,
        ),
        step(
            "module", R.string.step_module, stringResource(if (installed) R.string.access_ready else R.string.step_module_text), installed,
            "x_module", if (root) Act(stringResource(R.string.module_install), run = model::installModule) else null,
        ),
        step("lsposed", R.string.step_lsposed, framework?.let { "${it.name} ${it.version}" } ?: stringResource(R.string.step_lsposed_text), framework != null, "x_hook"),
        step("restart", R.string.step_restart, stringResource(if (live) R.string.access_ready else R.string.step_restart_text), live, "refresh"),
    )
}

@Composable
internal fun SettingsPage(model: MainViewModel, padding: PaddingValues) {
    val context = LocalContext.current
    val style by model.style.collectAsStateWithLifecycle()
    val theme by model.theme.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val saveReport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { it?.let(model::saveReport) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::saveBackup) }
    val loadBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::loadBackup) }
    PageList(padding) {
        item("style") {
            Group(Section("style", Zone.OTHER, stringResource(R.string.settings_style)) {
                StyleChooser(style, model::setStyle)
                Options(stringResource(R.string.settings_theme), ThemeChoice.entries.map { t -> Option(stringResource(t.titleRes), t == theme) { model.setTheme(t) } }, true)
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
            Group(Section("report", Zone.OTHER, stringResource(R.string.report_title)) {
                BodyText(stringResource(R.string.report_text))
                LookButton(stringResource(R.string.action_save), { saveReport.launch("dejima-report.txt") })
            })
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
                    BodyText(stringResource(R.string.slogan))
                    Facts(
                        listOf(
                            Fact(stringResource(R.string.about_version), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"),
                            Fact(stringResource(R.string.about_license), "GPL-3.0"),
                        ),
                    )
                    BodyText(stringResource(R.string.about_privacy) + "\n" + stringResource(R.string.about_updates))
                    Actions {
                        LookButton(stringResource(R.string.update_check), model::checkUpdate, enabled = !busy)
                        LookButton(stringResource(R.string.about_project), { context.show(AppUpdate.PROJECT) })
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    SmallTitle(stringResource(R.string.credits_title))
                    BodyText(stringResource(R.string.credits_text))
                    CodeText(CREDITS)
                },
            )
        }
    }
}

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

@Composable
private fun SearchField(value: String, label: Int, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true)

@Composable
internal fun PickerPage(model: MainViewModel, feature: Feature) {
    val before = remember(feature) { model.choices.selection(feature.selectionKey) }
    var picked by rememberSaveable(feature.id) { mutableStateOf(before) }
    var query by rememberSaveable { mutableStateOf("") }
    val apps by produceState<List<AppEntry>?>(null, feature) { value = model.appsFor(feature) }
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
                    if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else if (shown.isEmpty()) BodyText(stringResource(R.string.picker_empty))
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
                    ) { picked = if (it) picked + app.pkg else picked - app.pkg }
                }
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
LiquidGlassTabBar-Android (kizaki-R), Apache-2.0
AndroidLiquidGlass (Kyant), Apache-2.0
AndroidX, Kotlin, Dagger Hilt, Apache-2.0"""
