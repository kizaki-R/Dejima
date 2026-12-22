package com.kizakiworks.dejima

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Process
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kizakiworks.dejima.api.AppFilter
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.Identifiers
import com.kizakiworks.dejima.api.StrategySelector
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.features.ApkInstaller
import com.kizakiworks.dejima.features.PhoneFact
import com.kizakiworks.dejima.features.PhoneNetworkInfo
import com.kizakiworks.dejima.prefs.Choices
import com.kizakiworks.dejima.privilege.DeviceRepository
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
import com.kizakiworks.dejima.safety.ApplyReport
import com.kizakiworks.dejima.safety.RestoreReport
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AppEntry(val pkg: String, val label: String, val level: DisableLevel?)

/** What is shown on top of the current page. Only one at a time. */
sealed interface Overlay {
    data class Preview(val plan: Plan) : Overlay
    data class Applied(val plan: Plan, val report: ApplyReport) : Overlay
    data class Restored(val report: RestoreReport) : Overlay
    data class Picker(val feature: Feature) : Overlay
    data class Message(val titleRes: Int, val text: String?) : Overlay
    data class InstallApk(val uri: Uri) : Overlay
}

enum class Page { MODE, MAIN, COMMANDS, ABOUT }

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
    private val phone: PhoneNetworkInfo,
    private val report: DiagnosticReport,
    private val maintenance: Maintenance,
) : ViewModel() {
    private val ui = context.getSharedPreferences("ui", Context.MODE_PRIVATE)

    private val _page = MutableStateFlow(if (modes.remembered) Page.MAIN else Page.MODE)
    val page: StateFlow<Page> = _page.asStateFlow()
    private val _overlay = MutableStateFlow<Overlay?>(null)
    val overlay: StateFlow<Overlay?> = _overlay.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _phoneFacts = MutableStateFlow<List<PhoneFact>>(emptyList())
    val phoneFacts: StateFlow<List<PhoneFact>> = _phoneFacts.asStateFlow()
    private val _dynamicColor = MutableStateFlow(ui.getBoolean("dynamic_color", false))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()
    val mode: StateFlow<WorkingMode> = modes.mode

    private var refreshing: Job? = null
    private var refreshAgain = false
    private var running = 0

    init {
        // Shizuku answers its permission dialog, starts and stops on its own schedule.
        viewModelScope.launch { shizuku.shizukuState.drop(1).collect { if (page.value != Page.MODE) refresh() } }
    }

    fun open(page: Page) { _page.value = page }
    fun close() { _overlay.value = null }
    fun show(overlay: Overlay) { _overlay.value = overlay }

    fun setDynamicColor(on: Boolean) {
        ui.edit { putBoolean("dynamic_color", on) }
        _dynamicColor.value = on
    }

    fun chooseMode(mode: WorkingMode, remember: Boolean) {
        modes.set(mode, remember)
        _page.value = Page.MAIN
        if (mode == WorkingMode.SHIZUKU) shizuku.requestPermission()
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
                    }
                } while (refreshAgain)
            } finally {
                working(-1)
            }
        }
    }

    fun preview(id: String) = work {
        val plan = runtime.plan(id)
        _overlay.value = if (plan == null || plan.steps.isEmpty() && plan.restores.isEmpty()) Overlay.Message(R.string.nothing_to_do, null) else Overlay.Preview(plan)
    }

    fun apply(plan: Plan) = work { _overlay.value = Overlay.Applied(plan, runtime.apply(plan)) }

    fun undo(id: String) = work { _overlay.value = Overlay.Restored(runtime.rollback(id)) }

    fun undoAll() = work { _overlay.value = Overlay.Restored(runtime.rollbackAll()) }

    /** Overwrite what the user changed after Dejima did. */
    fun undoAnyway(ids: Set<String>) = work {
        _overlay.value = Overlay.Restored(RestoreReport(ids.flatMap { runtime.rollback(it, force = true).steps }))
    }

    /** Keep the values the user set by hand and stop tracking them. */
    fun keepMine(ids: Set<String>) = work {
        ids.forEach {
            runtime.engine.forget(it)
            runtime.refresh(it)
        }
        close()
    }

    fun setOption(feature: Feature, key: String, value: String) = work {
        choices.setOption(feature.id, key, value)
        runtime.refresh(feature.id)
    }

    fun chooseWay(feature: Feature, way: String) = setOption(feature, StrategySelector.OPTION, way)

    fun setSelection(feature: Feature, apps: Set<String>) = work {
        choices.setSelection(feature.selectionKey, apps)
        close()
        runtime.features.filter { it.selectionKey == feature.selectionKey }.forEach { runtime.refresh(it.id) }
    }

    val isMainUser get() = ModeStore.isMainUser

    suspend fun appsFor(filter: AppFilter): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val levels = if (filter == AppFilter.SYSTEM) packages.candidates() else emptyMap()
        pm.getInstalledApplications(0).mapNotNull { info ->
            val pkg = info.packageName
            // Parts of the system itself need no protection and must never be lied to.
            if (pkg == context.packageName || info.uid % 100_000 < Process.FIRST_APPLICATION_UID) return@mapNotNull null
            val level = if (filter == AppFilter.SYSTEM) levels[pkg] ?: return@mapNotNull null else null
            val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            if (filter == AppFilter.USER && system && pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
            AppEntry(pkg, info.loadLabel(pm).toString(), level)
        }.sortedWith(compareBy({ it.level }, { it.label.lowercase() }))
    }

    fun installModule() = work {
        val error = rootModule.install()
        _overlay.value = Overlay.Message(if (error == null) R.string.module_installed else R.string.module_failed, error)
        refresh()
    }

    /** Lets originals be restored after a restart even while Shizuku is still down. */
    fun keepSettingsPermission() = work {
        val result = executor.exec(Command("pm", "grant", context.packageName, Manifest.permission.WRITE_SECURE_SETTINGS))
        environment.refresh()
        if (Capability.SECURE_SETTINGS !in environment.status.value.capabilities) {
            _overlay.value = Overlay.Message(R.string.permission_failed, result.stderr.ifBlank { result.stdout }.trim().take(300))
        }
        refresh()
    }

    fun installApk(uri: Uri, allowDowngrade: Boolean, asPlayStore: Boolean) = work {
        close()
        val error = installer.install(uri, allowDowngrade, asPlayStore)
        _overlay.value = Overlay.Message(if (error == null) R.string.install_done else R.string.install_failed, error)
    }

    fun loadPhoneFacts() = work { _phoneFacts.value = phone.collect() }

    fun saveReport(uri: Uri) = work { write(uri, report.create()) }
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

    private companion object { const val MAX_BACKUP = 1_000_000 }
}
