package com.kizakiworks.dejima.report

import android.content.Context
import android.content.pm.ApplicationInfo
import com.kizakiworks.dejima.BuildConfig
import com.kizakiworks.dejima.api.AppLocaleCell
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.PackageSuspendCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.StandbyBucketCell
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.privilege.DeviceRepository
import com.kizakiworks.dejima.privilege.EnvironmentRepository
import com.kizakiworks.dejima.privilege.FeatureRuntime
import com.kizakiworks.dejima.privilege.HookBridge
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import com.kizakiworks.dejima.privilege.RootModuleManager
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.privilege.UserChoices
import com.kizakiworks.dejima.safety.Redactor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Plain text the user can read in full before sharing it. Apps they picked and identifiers are replaced. */
class DiagnosticReport @Inject constructor(
    private val devices: DeviceRepository,
    private val environment: EnvironmentRepository,
    private val runtime: FeatureRuntime,
    private val hooks: HookBridge,
    private val rootModule: RootModuleManager,
    private val executor: ModeAwareExecutor,
    private val choices: UserChoices,
    private val crashes: CrashLog,
    @param:ApplicationContext private val context: Context,
) {
    fun create(): String {
        val device = devices.info
        val text = buildString {
            appendLine("Dejima ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine()
            appendLine("[device]")
            appendLine("${device.manufacturer} / ${device.brand} / ${device.model}, Android API ${device.sdk}")
            appendLine("${device.romId} ${device.romVersion}, region ${device.region}, mainland marker ${devices.hasCnMarker}")
            appendLine(device.fingerprint)
            appendLine()
            appendLine("[environment]")
            appendLine(environment.status.value)
            appendLine("framework: ${hooks.framework.value}")
            appendLine("hook: ${environment.hookStatus.value}")
            appendLine("module: ${rootModule.status.value}")
            appendLine()
            appendLine("[features]")
            runtime.states.value.toSortedMap().forEach { (id, s) ->
                appendLine("$id: ${s.health.state} ${s.health.progress ?: s.health.detail.orEmpty().replace('\n', ' ')} way=${s.strategy?.id} missing=${s.strategy?.missing} applied=${s.applied}")
            }
            appendLine()
            appendLine("[originals]")
            runCatching { runtime.snapshots.entries }.onSuccess { list ->
                list.forEach { appendLine("${it.owner}: ${it.cell.id} ${it.before} -> ${it.target}") }
                appendLine("written by another version: ${runtime.snapshots.unreadable}")
            }.onFailure { appendLine("unreadable: ${it.message}") }
            appendLine()
            appendLine("[last crash]")
            appendLine(crashes.last() ?: "none")
            appendLine()
            appendLine("[commands]")
            append(commandLines())
        }
        return redact(text)
    }

    /** Only the command log, with the same things removed. */
    fun commands(): String = redact(commandLines())

    private fun commandLines() = buildString {
        executor.auditLog.value.forEach { r ->
            appendLine("${r.timestamp} exit=${r.exitCode} ${r.durationMs}ms ${r.command.display().replace('\n', ' ').take(200)}")
            val output = r.stderr.ifBlank { r.stdout }.trim()
            if (!r.isSuccess && output.isNotEmpty()) appendLine("    ${output.take(300)}")
        }
    }

    private fun redact(text: String) = Redactor(
        sensitivePackages = privateApps(), keep = setOfNotNull(devices.info.romVersion, devices.info.fingerprint), values = privateValues(),
    ).redact(text)

    /** Which apps someone uses is private, no matter how a name got into the text. */
    private fun privateApps(): Set<String> {
        val installed = context.packageManager.getInstalledApplications(0)
            .filter { it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 }.map { it.packageName }
        val changed = runtime.snapshots.entries.mapNotNull {
            when (val cell = it.cell) {
                is DozeWhitelistCell -> cell.pkg
                is AppOpCell -> cell.pkg
                is StandbyBucketCell -> cell.pkg
                is PackageStateCell -> cell.pkg
                is PackageSuspendCell -> cell.pkg
                is AppLocaleCell -> cell.pkg
                is HookAppCell -> cell.pkg
                is WatchAppCell -> cell.pkg
                is SettingListItemCell -> cell.item
                else -> null
            }
        }
        return installed.toSet() + changed + choices.state.value.selections.values.flatten() - PUBLIC
    }

    /** Values the user had set, such as a private DNS name. Short words like "off" say nothing about anyone. */
    private fun privateValues(): Set<String> {
        val pm = context.packageManager
        // The brand's own assistant or keyboard is what a report is about, and says nothing about the user.
        fun partOfSystem(value: String) = runCatching {
            pm.getApplicationInfo(value.substringBefore('/'), 0).flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.getOrDefault(false)
        val originals = runtime.snapshots.entries.mapNotNull { it.before }
        val written = executor.auditLog.value.map { it.command.argv }.filter { "put" in it }.map { it.last() }
        val offered = runtime.features.flatMap { f -> f.options.flatMap { o -> o.choices.map { it.value } } }
        return (originals + written).filterNotTo(mutableSetOf()) { PLAIN.matches(it) || it in offered || partOfSystem(it) }
    }

    private companion object {
        val PUBLIC = setOf(BuildConfig.APPLICATION_ID, ShizukuConnection.MANAGER_PACKAGE, "com.google.android.gms")
        val PLAIN = Regex("[a-z0-9_]{0,16}")
    }
}
