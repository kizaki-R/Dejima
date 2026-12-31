// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.Identifiers
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingsNamespace
import com.kizakiworks.dejima.api.StrategySelector
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.features.ApkInstaller
import com.kizakiworks.dejima.features.AppUpdate
import com.kizakiworks.dejima.features.Nearby
import com.kizakiworks.dejima.features.NearbyInfo
import com.kizakiworks.dejima.features.PhoneFact
import com.kizakiworks.dejima.features.PhoneNetworkInfo
import com.kizakiworks.dejima.features.PushConnection
import com.kizakiworks.dejima.features.PushStatus
import com.kizakiworks.dejima.features.Release
import com.kizakiworks.dejima.features.SafeFix
import com.kizakiworks.dejima.features.UpdateProblem
import com.kizakiworks.dejima.features.UpdateResult
import com.kizakiworks.dejima.features.UpdateRules
import com.kizakiworks.dejima.features.UpdateWatch
import com.kizakiworks.dejima.prefs.Choices
import com.kizakiworks.dejima.privilege.DeviceRepository
import com.kizakiworks.dejima.privilege.AppFlags
import com.kizakiworks.dejima.api.ShizukuState
import kotlinx.coroutines.flow.first
import com.kizakiworks.dejima.privilege.DisableLevel
import com.kizakiworks.dejima.privilege.EnvironmentRepository
import com.kizakiworks.dejima.privilege.FeatureRuntime
import com.kizakiworks.dejima.privilege.HookBridge
import com.kizakiworks.dejima.privilege.Maintenance
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import com.kizakiworks.dejima.privilege.ModeStore
import com.kizakiworks.dejima.privilege.PackageGuard
import com.kizakiworks.dejima.privilege.Plan
import com.kizakiworks.dejima.privilege.RootModuleManager
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.privilege.UserChoices
import com.kizakiworks.dejima.report.DiagnosticReport
import com.kizakiworks.dejima.report.Feedback
import com.kizakiworks.dejima.report.REPORT_ADDRESS
import com.kizakiworks.dejima.report.ReportNames
import com.kizakiworks.dejima.safety.ApplyReport
import com.kizakiworks.dejima.safety.RestoreReport
import com.kizakiworks.dejima.safety.StepOutcome
import com.kizakiworks.dejima.ui.R as LookR
import com.kizakiworks.dejima.ui.ThemeChoice
import com.kizakiworks.dejima.ui.UiStyle
import com.kizakiworks.dejima.ui.canApply
import com.kizakiworks.dejima.ui.label
import com.kizakiworks.dejima.ui.needsFull
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MailApp(val pkg: String, val label: String)

data class AppEntry(val pkg: String, val label: String, val level: DisableLevel?, val usesPush: Boolean = false)

/** What is shown on top of the current page. Only one at a time. */
sealed interface Overlay {
    /** Everything about one feature, with the steps it would take. */
    data class Detail(val feature: Feature) : Overlay

    /** A line that is not a feature, such as the state of the connection. */
    data class More(val topic: Topic) : Overlay
    data object UndoAll : Overlay
    data class Applied(val plan: Plan, val report: ApplyReport) : Overlay
    data class FixPreview(val plans: List<Plan>) : Overlay
    data class Fixed(val results: List<Pair<Plan, ApplyReport>>) : Overlay
    data class Restored(val report: RestoreReport) : Overlay
    data class Picker(val feature: Feature) : Overlay
    data class Message(val titleRes: Int, val text: String?) : Overlay
    data class InstallApk(val uri: Uri) : Overlay
    data class Update(val release: Release) : Overlay

    /** Which features the report is about. */
    data object Troubled : Overlay
    data object Language : Overlay
    data class MailApps(val apps: List<MailApp>) : Overlay
}

/** The first three are the guide, in this order. */
enum class Page { WELCOME, MODE, SETUP, MAIN, COMMANDS, REPORT, SETTINGS }

enum class Topic { CONNECTION, LIMITS, SEARCH, MODULE, HOOKS, INSTALL, PHONE }

@HiltViewModel
class MainViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    val runtime: FeatureRuntime,
    val environment: EnvironmentRepository,
    val devices: DeviceRepository,
    val rootModule: RootModuleManager,
    val hooks: HookBridge,
    val executor: ModeAwareExecutor,
    val choices: UserChoices,
    private val modes: ModeStore,
    private val shizuku: ShizukuConnection,
    private val packages: PackageGuard,
    private val installer: ApkInstaller,
    private val updater: AppUpdate,
    val updates: UpdateWatch,
    private val phone: PhoneNetworkInfo,
    private val nearbyInfo: NearbyInfo,
    private val pushLine: PushConnection,
    private val report: DiagnosticReport,
    private val maintenance: Maintenance,
    private val flags: AppFlags,
) : ViewModel() {
    private val ui = context.getSharedPreferences("ui", Context.MODE_PRIVATE)

    private val _page = MutableStateFlow(
        when {
            !ModeStore.isMainUser -> Page.MAIN
            !modes.chosen.value -> Page.WELCOME
            // Left in the middle of the steps, for example to restart the phone.
            ui.getBoolean(GUIDE_OPEN, false) -> Page.SETUP
            else -> Page.MAIN
        },
    )
    val page: StateFlow<Page> = _page.asStateFlow()
    private val _overlay = MutableStateFlow<Overlay?>(null)
    val overlay: StateFlow<Overlay?> = _overlay.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _changing = MutableStateFlow(false)
    val changing: StateFlow<Boolean> = _changing.asStateFlow()
    private var changes = 0
    private val _phoneFacts = MutableStateFlow<List<PhoneFact>>(emptyList())
    val phoneFacts: StateFlow<List<PhoneFact>> = _phoneFacts.asStateFlow()
    private val _nearby = MutableStateFlow<Nearby?>(null)
    /** Null until the first check has ended. */
    val nearby: StateFlow<Nearby?> = _nearby.asStateFlow()
    private val _style = MutableStateFlow(UiStyle.of(ui.getString("style", null)))
    val style: StateFlow<UiStyle> = _style.asStateFlow()
    private val _theme = MutableStateFlow(themeOf(_style.value))
    val theme: StateFlow<ThemeChoice> = _theme.asStateFlow()

    /** What the feature on screen would do. Null while it is being worked out or when there is nothing to do. */
    private val _plan = MutableStateFlow<Plan?>(null)
    val plan: StateFlow<Plan?> = _plan.asStateFlow()
    val mode: StateFlow<WorkingMode> = modes.mode
    private val _onlyUsable = MutableStateFlow(ui.getBoolean("only_usable", false))
    val onlyUsable: StateFlow<Boolean> = _onlyUsable.asStateFlow()
    private val _remind = MutableStateFlow(!flags.isOn(AppFlags.NO_REMINDER))
    val remind: StateFlow<Boolean> = _remind.asStateFlow()

    /** Null until somebody asked. A failed answer is an entry without a status. */
    private val _pushStatus = MutableStateFlow<Result<PushStatus>?>(null)
    val pushStatus: StateFlow<Result<PushStatus>?> = _pushStatus.asStateFlow()

    private var refreshing: Job? = null
    private var refreshAgain = false
    private var running = 0

    init {
        // Shizuku answers its permission dialog, starts and stops on its own schedule.
        viewModelScope.launch { shizuku.shizukuState.drop(1).collect { refresh() } }
        viewModelScope.launch {
            shizuku.shizukuState.first { it == ShizukuState.READY }
            ui.edit { putBoolean(SHIZUKU_SEEN, true) }
        }
        // LSPosed reports in shortly after the start, often later than the first check.
        viewModelScope.launch { hooks.framework.map { it != null }.distinctUntilChanged().drop(1).collect { refresh() } }
    }

    fun open(page: Page) { _page.value = page }
    fun close() { _overlay.value = null }

    /** Closes the panel of something that is still being changed. That goes on and tells how it went. */
    fun leave() {
        val feature = (_overlay.value as? Overlay.Detail)?.feature
        if (_changing.value) say(R.string.change_goes_on) else if (feature != null && unused.isNotEmpty()) forgetPicks(feature)
        close()
    }

    /** What was picked before for something in use, as long as the new pick is not applied. */
    private val unused = mutableMapOf<String, String?>()

    /** Otherwise it would ask for attention because of something the user has turned down. */
    private fun forgetPicks(feature: Feature) {
        val picks = unused.toMap()
        unused.clear()
        work {
            picks.forEach { (key, value) -> choices.setOption(feature.id, key, value) }
            runtime.refresh(feature.id)
        }
    }

    /** Whatever was opened in the meantime stays. */
    private fun close(asked: Overlay?) {
        if (_overlay.value === asked) close()
    }

    fun show(overlay: Overlay) { _overlay.value = overlay }

    fun setStyle(style: UiStyle) {
        ui.edit { putString("style", style.name) }
        _style.value = style
        _theme.value = themeOf(style)
    }

    /** Every style keeps its own, so that Geek can stay dark while the others are light. */
    private fun themeOf(style: UiStyle) = ThemeChoice.of(ui.getString("theme_${style.name}", null), style)

    fun setTheme(theme: ThemeChoice) {
        ui.edit { putString("theme_${_style.value.name}", theme.name) }
        _theme.value = theme
    }

    fun setRemind(on: Boolean) {
        flags.set(AppFlags.NO_REMINDER, !on)
        _remind.value = on
    }

    fun setOnlyUsable(on: Boolean) {
        ui.edit { putBoolean("only_usable", on) }
        _onlyUsable.value = on
    }

    /** The mode whose steps the user asked for. Counts visits, so that the same wish opens them again. */
    var wantedMode: Pair<Int, WorkingMode?> = 0 to null
        private set
    /** Opens the steps that lead to what is missing. */
    fun showSteps(missing: Set<Capability> = emptySet()) {
        close()
        when {
            needsFull(missing, mode.value) -> changeMode(WorkingMode.FULL)
            // The mode page says why a second user cannot go on.
            !isMainUser -> changeMode()
            else -> open(Page.SETUP)
        }
    }

    fun changeMode(wanted: WorkingMode? = null) {
        wantedMode = wantedMode.first + 1 to wanted
        open(Page.MODE)
    }

    /** False until the user has picked a mode for the first time. */
    val modeChosen: StateFlow<Boolean> = modes.chosen

    /** The first time there is no way around the guide. Whoever used Dejima before it existed never has it open. */
    private val _guideOpen = MutableStateFlow(!modes.chosen.value || ui.getBoolean(GUIDE_OPEN, false))
    val guideOpen: StateFlow<Boolean> = _guideOpen.asStateFlow()

    fun finishGuide() {
        ui.edit { putBoolean(GUIDE_OPEN, false) }
        _guideOpen.value = false
        open(Page.MAIN)
    }

    /** Whether Shizuku has worked on this phone before, so it only needs to be started again. */
    val wasReady: Boolean get() = ui.getBoolean(SHIZUKU_SEEN, false)

    fun shizukuLimited() = shizuku.limited

    private val _shizukuEnds = MutableStateFlow(false)

    /** Whether Shizuku stops as soon as wireless debugging does. */
    val shizukuEnds: StateFlow<Boolean> = _shizukuEnds.asStateFlow()

    /** Asked through Shizuku, because Android may hide the switch from apps. */
    private suspend fun lookAtDebugging() {
        val switch = runtime.context.read(SettingCell(SettingsNamespace.GLOBAL, Settings.Global.ADB_ENABLED)) as? CellRead.Known
        _shizukuEnds.value = environment.status.value.copy(usbDebugging = switch?.let { (it.value?.toIntOrNull() ?: 0) > 0 }).shizukuEndsWithWireless
    }

    /** Goes on to the steps that get the mode going. */
    fun chooseMode(mode: WorkingMode) {
        open(Page.SETUP)
        if (modes.chosen.value && mode == this.mode.value) return
        ui.edit { putBoolean(GUIDE_OPEN, _guideOpen.value) }
        modes.set(mode)
        refresh()
        viewModelScope.launch {
            refreshing?.join()
            val stuck = runtime.stuckFeatures()
            if (stuck.isNotEmpty() && _overlay.value == null) {
                _overlay.value = Overlay.Message(R.string.mode_stuck, stuck.joinToString("\n") { context.getString(it.titleRes) })
            }
        }
    }

    fun requestShizuku() = shizuku.requestPermission()

    /** Shizuku says when it starts, but not when it is installed. */
    fun lookForShizuku() = shizuku.refresh()

    fun refresh() {
        if (refreshing?.isActive == true) {
            // What is running may already have looked at what has just changed.
            refreshAgain = true
            return
        }
        refreshing = viewModelScope.launch {
            working(1)
            try {
                do {
                    refreshAgain = false
                    withContext(Dispatchers.Default) {
                        environment.refresh()
                        // Many brands do not tell apps about a restart, so opening Dejima has to catch up.
                        runCatching { maintenance.tidy() }
                        runtime.refreshFeatures()
                        lookAtDebugging()
                        _nearby.value = nearbyInfo.collect()
                    }
                } while (refreshAgain)
            } finally {
                working(-1)
            }
        }
    }

    fun detail(feature: Feature) {
        _plan.value = null
        unused.clear()
        _overlay.value = Overlay.Detail(feature)
        work { loadPlan(feature) }
    }

    private suspend fun loadPlan(feature: Feature) {
        val plan = if (canApply(runtime.states.value.getValue(feature.id))) runtime.plan(feature.id) else null
        if ((_overlay.value as? Overlay.Detail)?.feature == feature) _plan.value = plan
    }

    fun apply(plan: Plan) = change { asked ->
        unused.clear()
        val report = runtime.apply(plan)
        // A plain success shows on the page itself.
        if (report.isSuccess && !plan.strategy.needsReboot && report.steps.none { it.outcome == StepOutcome.UNVERIFIED }) {
            close(asked)
            say(R.string.applied_done)
        } else {
            _overlay.value = Overlay.Applied(plan, report)
        }
        refreshAround(setOf(plan.featureId))
    }

    /** What one feature changes can decide about its neighbours: there is nothing to replace once the brand's assistant is off. */
    private suspend fun refreshAround(ids: Set<String>) = withContext(Dispatchers.Default) {
        val categories = runtime.features.filter { it.id in ids }.map { it.category }.toSet()
        runtime.features.filter { it.category in categories && it.id !in ids }.forEach { runtime.refresh(it.id) }
    }

    private fun say(text: Int) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    private fun show(report: RestoreReport, asked: Overlay?) {
        val waits = report.steps.map { it.entry.owner }.any { id -> runtime.features.any { f -> f.id == id && f.strategies.any { it.needsReboot } } }
        if (report.isSuccess && !waits) {
            close(asked)
            say(R.string.restore_done)
        } else {
            _overlay.value = Overlay.Restored(report)
        }
    }

    /** Everything that is open, harmless and possible right now. */
    fun previewFix() = work {
        val plans = runtime.features.filter { SafeFix.includes(it, runtime.states.value[it.id]) }.mapNotNull { runtime.plan(it.id) }
            .filter { plan -> plan.steps.any { !it.alreadyOk } }
        _overlay.value = if (plans.isEmpty()) Overlay.Message(R.string.nothing_to_do, null) else Overlay.FixPreview(plans)
    }

    fun applyAll(plans: List<Plan>) = change {
        _overlay.value = Overlay.Fixed(plans.map { it to runtime.apply(it) })
        refreshAround(plans.map { it.featureId }.toSet())
    }

    fun undo(id: String) = change { asked ->
        show(runtime.rollback(id), asked)
        refreshAround(setOf(id))
    }

    fun undoAll() = change { asked -> show(runtime.rollbackAll(), asked) }

    /** Overwrite what the user changed after Dejima did. */
    fun undoAnyway(ids: Set<String>) = change { asked ->
        show(RestoreReport(ids.flatMap { runtime.rollback(it, force = true).steps }), asked)
        refreshAround(ids)
    }

    /** Keep the values the user set by hand and stop tracking them. */
    fun keepMine(ids: Set<String>) = change { asked ->
        ids.forEach {
            runtime.engine.forget(it)
            runtime.refresh(it)
        }
        close(asked)
    }

    fun setOption(feature: Feature, key: String, value: String) = work {
        val seen = (_overlay.value as? Overlay.Detail)?.feature == feature && runtime.states.value.getValue(feature.id).applied
        if (seen && key !in unused) unused[key] = choices.option(feature.id, key)
        choices.setOption(feature.id, key, value)
        _plan.value = null
        runtime.refresh(feature.id)
        loadPlan(feature)
    }

    fun chooseWay(feature: Feature, way: String) = setOption(feature, StrategySelector.OPTION, way)

    fun setSelection(feature: Feature, apps: Set<String>) = work {
        choices.setSelection(feature.selectionKey, apps)
        runtime.features.filter { it.selectionKey == feature.selectionKey }.forEach { runtime.refresh(it.id) }
        // The next step is to look at what this would change.
        if (canApply(runtime.states.value.getValue(feature.id))) detail(feature) else close()
    }

    /** Without apps that were removed since. The list to choose from does not show those either. */
    fun picked(feature: Feature): Int = runtime.context.selection(feature.selectionKey).size

    val isMainUser get() = ModeStore.isMainUser

    /** The apps picked for notifications, by name. */
    suspend fun pushApps(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        runtime.context.selection(runtime.feature("push_wake").selectionKey)
            .mapNotNull { pkg -> runCatching { pkg to pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrNull() }.sortedBy { it.second.lowercase() }
    }

    suspend fun appsFor(feature: Feature): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val filter = feature.appFilter
        if (filter == AppFilter.KEYBOARD) {
            return@withContext packages.keyboards().map { it.substringBefore('/') }.distinct()
                .map { AppEntry(it, pm.getApplicationInfo(it, 0).loadLabel(pm).toString(), null) }.sortedBy { it.label.lowercase() }
        }
        // Apps that asked for this permission get their notifications through Google.
        val push = if (feature.category != FeatureCategory.PUSH) emptySet() else {
            pm.getPackagesHoldingPermissions(arrayOf(PUSH_PERMISSION), 0).mapTo(mutableSetOf()) { it.packageName }
        }
        val levels = if (filter == AppFilter.SYSTEM) packages.candidates() else emptyMap()
        pm.getInstalledApplications(0).mapNotNull { info ->
            val pkg = info.packageName
            // Parts of the system itself need no protection and must never be lied to.
            if (pkg == context.packageName || info.uid % 100_000 < Process.FIRST_APPLICATION_UID) return@mapNotNull null
            val level = if (filter == AppFilter.SYSTEM) levels[pkg] ?: return@mapNotNull null else null
            val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            if (filter == AppFilter.USER && system && pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
            AppEntry(pkg, info.loadLabel(pm).toString(), level, pkg in push)
        }.sortedWith(compareBy({ it.level }, { !it.usesPush }, { it.label.lowercase() }))
    }

    /** Mainland systems have a permission of their own for the list of apps. Null when there is nothing to ask for. */
    fun appListPermission(): String? = APP_LIST_PERMISSION.takeIf {
        runCatching { context.packageManager.getPermissionInfo(it, 0) }.isSuccess && context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
    }

    fun installModule() = change {
        val error = rootModule.install()
        _overlay.value = Overlay.Message(if (error == null) R.string.module_installed else R.string.module_failed, error)
        refresh()
    }

    /** The hooks stay paused until their configuration changes, and saving it again counts as a change. */
    fun retryHooks() = change {
        val error = withContext(Dispatchers.IO) { hooks.update { it } }
        _overlay.value = Overlay.Message(if (error == null) R.string.applied_reboot else R.string.hook_retry_failed, error)
        refresh()
    }

    /** Lets originals be restored after a restart even while Shizuku is still down. */
    fun keepSettingsPermission() = change {
        val result = executor.exec(Command("pm", "grant", context.packageName, Manifest.permission.WRITE_SECURE_SETTINGS))
        environment.refresh()
        if (Capability.SECURE_SETTINGS !in environment.status.value.capabilities) {
            _overlay.value = Overlay.Message(R.string.permission_failed, result.stderr.ifBlank { result.stdout }.trim().take(300))
        }
        refresh()
    }

    fun installApk(uri: Uri, allowDowngrade: Boolean, asPlayStore: Boolean) = change {
        close()
        val error = installer.install(uri, allowDowngrade, asPlayStore)
        _overlay.value = when {
            error == null -> Overlay.Message(R.string.install_done, null)
            ApkInstaller.mustAsk(error) && installer.openInstaller(uri) -> Overlay.Message(R.string.install_asking, null)
            else -> Overlay.Message(R.string.install_failed, error)
        }
    }

    /** Does not hold anything up, and says nothing when it does not work out. */
    fun lookForUpdate() {
        viewModelScope.launch { updates.look(visible = true) }
    }

    fun showUpdate() {
        updates.offer.value?.let { _overlay.value = Overlay.Update(it) }
    }

    fun checkUpdate() = work {
        val answer = runCatching { updater.latest() }.onSuccess(updates::found)
        val release = answer.getOrNull()
        _overlay.value = when {
            answer.isFailure -> Overlay.Message(R.string.update_offline, answer.exceptionOrNull()?.message)
            release == null -> Overlay.Message(R.string.update_no_release, null)
            UpdateRules.isNewer(release.version, BuildConfig.VERSION_NAME) -> Overlay.Update(release)
            else -> Overlay.Message(R.string.update_current, null)
        }
    }

    fun installUpdate(release: Release) = change { asked ->
        when (val result = updater.install(release)) {
            UpdateResult.Installed, UpdateResult.Asking -> close(asked)
            is UpdateResult.Failed -> _overlay.value = Overlay.Message(R.string.update_failed, result.reason)
            is UpdateResult.Refused -> _overlay.value = Overlay.Message(
                when (result.problem) {
                    UpdateProblem.OTHER_SIGNER -> R.string.update_other_signer
                    UpdateProblem.NOT_NEWER -> R.string.update_current
                    UpdateProblem.CHECKSUM, UpdateProblem.OTHER_APP -> R.string.update_broken
                },
                null,
            )
        }
    }

    fun loadPhoneFacts() = work { _phoneFacts.value = phone.collect() }

    fun checkPush(reconnect: Boolean) = work {
        if (reconnect) {
            pushLine.reconnect()
            // Signing in takes a moment.
            delay(3_000)
        }
        _pushStatus.value = pushLine.read()?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
    }

    /** Exactly what the user reads on screen is what is saved or shared. */
    private val _reportText = MutableStateFlow<String?>(null)
    val reportText: StateFlow<String?> = _reportText.asStateFlow()
    private var reportMade = LocalDateTime.now()
    var feedback by mutableStateOf(Feedback())

    /** The copy in the download folder, so that trying two mail apps does not leave two files. */
    private var exported: Pair<String, Uri>? = null
    fun reportName() = ReportNames.file(BuildConfig.VERSION_NAME, devices.info, reportMade)

    fun makeReport() = work {
        _reportText.value = null
        val text = withContext(Dispatchers.Default) { report.create() }
        reportMade = LocalDateTime.now()
        _reportText.value = text
    }

    private fun fullReport() = _reportText.value?.let(feedback::addTo)

    fun saveReport(uri: Uri) = work { write(uri, fullReport() ?: return@work) }

    fun shareReport(title: String) = work {
        val send = attachment(fullReport() ?: return@work)
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private suspend fun attachment(text: String): Intent {
        val uri = withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, "report").apply { deleteRecursively(); mkdirs() }
            val file = File(folder, reportName()).apply { writeText(text) }
            FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        }
        return Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri(null, uri) }
    }

    /**
     * Gmail takes both the address and the file. Only without it the user is asked for another app.
     * @param from the screen itself. Started from the app as a new task, a mail app that is still open
     * from the last time only comes to the front, without a new letter.
     */
    fun mailReport(from: Context) = work {
        val text = fullReport()?.takeIf { feedback.outcome != null } ?: return@work
        if (start(from, letter(attachment(text), attached = true).setPackage(GMAIL))) return@work
        val apps = withContext(Dispatchers.IO) { mailApps() }
        // Also for a single app: once it is open, Android allows nothing more than a plain toast.
        _overlay.value = if (apps.isEmpty()) Overlay.Message(R.string.mail_none, null) else Overlay.MailApps(apps)
    }

    fun mailWith(from: Context, app: MailApp) = work {
        close()
        mail(from, app, fullReport() ?: return@work)
    }

    private suspend fun mail(from: Context, app: MailApp, text: String) {
        val name = reportName()
        // Xiaomi's app takes over either the address or the file, never both. A file can be added by hand,
        // while a wrong address goes nowhere, so all of them get the address.
        val saved = withContext(Dispatchers.IO) {
            exported?.takeIf { it.first == name + text && stillThere(it.second) } ?: download(name, text)?.let { name + text to it }
        }
        exported = saved
        val intent = letter(Intent(Intent.ACTION_SENDTO, "mailto:$REPORT_ADDRESS?subject=${Uri.encode(subject())}&body=${Uri.encode(body())}".toUri()))
        if (start(from, intent.setPackage(app.pkg))) {
            Toast.makeText(context, if (saved != null) R.string.mail_attach else R.string.mail_attach_unsaved, Toast.LENGTH_LONG).show()
        } else {
            _overlay.value = Overlay.Message(R.string.mail_failed, null)
        }
    }

    private fun start(from: Context, intent: Intent) = runCatching { from.startActivity(intent) }.isSuccess

    private fun letter(intent: Intent, attached: Boolean = false) = intent.putExtra(Intent.EXTRA_EMAIL, arrayOf(REPORT_ADDRESS)).putExtra(Intent.EXTRA_SUBJECT, subject()).putExtra(Intent.EXTRA_TEXT, body(attached))

    private fun subject() = ReportNames.subject(BuildConfig.VERSION_NAME, context.getString(checkNotNull(feedback.outcome).label), devices.info)

    /** @param attached the file is named only when it is really there */
    private fun body(attached: Boolean = false): String {
        // The titles carry marks for the line breaks on screen.
        val names = runtime.features.filter { it.id in feedback.troubled }.map { context.getString(it.titleRes).replace("\u2060", "") }
        val device = devices.info
        val access = when (mode.value) {
            WorkingMode.FULL -> context.getString(LookR.string.mode_full)
            WorkingMode.BASIC -> context.getString(LookR.string.mode_basic)
            WorkingMode.NONE -> "-"
        }
        return listOfNotNull(
            context.getString(R.string.mail_result, context.getString(checkNotNull(feedback.outcome).label)),
            names.takeIf { it.isNotEmpty() }?.let { list -> context.getString(R.string.mail_features) + list.joinToString("") { "\n・$it" } },
            feedback.note.trim().takeIf { it.isNotEmpty() }?.let { context.getString(R.string.mail_note) + "\n" + it },
            context.getString(R.string.mail_phone, device.marketName?.let { "$it (${device.model})" } ?: device.model, "${device.systemLabel} / Android ${Build.VERSION.RELEASE}", access),
            if (attached) context.getString(R.string.mail_file, reportName()) else null,
        ).joinToString("\n\n", postfix = "\n")
    }

    private fun mailApps(): List<MailApp> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_SENDTO, "mailto:".toUri()), 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .map { MailApp(it.packageName, it.loadLabel(pm).toString()) }
            .sortedBy { it.label }
    }

    private fun download(name: String, text: String) = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
        context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
        uri
    }.getOrNull()

    private fun stillThere(uri: Uri) = runCatching { context.contentResolver.openInputStream(uri)!!.close() }.isSuccess

    fun saveCommands(uri: Uri) = work { write(uri, report.commands()) }
    fun saveBackup(uri: Uri) = work { write(uri, Choices.encode(choices.state.value)) }

    fun loadBackup(uri: Uri) = work {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(MAX_BACKUP) }?.decodeToString()
            }.getOrNull()
        }.let(Choices::decode)
        if (loaded == null) {
            _overlay.value = Overlay.Message(R.string.backup_invalid, null)
            return@work
        }
        // The file only restores choices. Nothing is applied until the user confirms each feature.
        choices.replace(loaded.copy(selections = loaded.selections.mapValues { (_, apps) -> apps.filterTo(mutableSetOf(), Identifiers::isPackage) }))
        withContext(Dispatchers.Default) { runtime.refreshAll() }
        _overlay.value = Overlay.Message(R.string.backup_loaded, null)
    }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (out.size() <= limit) {
            val n = read(chunk)
            if (n < 0) return out.toByteArray()
            out.write(chunk, 0, n)
        }
        error("file too large")
    }

    private suspend fun write(uri: Uri, text: String) {
        val ok = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
        }
        _overlay.value = Overlay.Message(if (ok) R.string.file_saved else R.string.file_failed, null)
    }

    /** Several things can run at once; the page is busy until the last one is done. Main thread only. */
    private fun working(change: Int) {
        running += change
        _busy.value = running > 0
    }

    /**
     * Goes on after its panel was closed or the app was left, because half a change is worse than none.
     *
     * @param block gets the panel that it was started from
     */
    private fun change(block: suspend (Overlay?) -> Unit) = work {
        val asked = _overlay.value
        _changing.value = ++changes > 0
        try {
            withContext(NonCancellable) { block(asked) }
        } finally {
            _changing.value = --changes > 0
        }
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            working(1)
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _overlay.value = Overlay.Message(R.string.unexpected_error, e.message ?: e.javaClass.simpleName)
            } finally {
                working(-1)
            }
        }
    }

    private companion object {
        const val GUIDE_OPEN = "guide_open"
        const val SHIZUKU_SEEN = "shizuku_seen"
        const val MAX_BACKUP = 1_000_000
        const val GMAIL = "com.google.android.gm"
        const val APP_LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"
        const val PUSH_PERMISSION = "com.google.android.c2dm.permission.RECEIVE"
    }
}
