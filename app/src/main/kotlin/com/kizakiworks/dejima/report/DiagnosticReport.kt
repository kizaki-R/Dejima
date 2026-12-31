// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.report

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.pm.PackageInfoCompat
import com.kizakiworks.dejima.BuildConfig
import com.kizakiworks.dejima.api.AppLocaleCell
import com.kizakiworks.dejima.api.AppOpCell
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.DozeWhitelistCell
import com.kizakiworks.dejima.api.HookAppCell
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.PackageSuspendCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.StandbyBucketCell
import com.kizakiworks.dejima.api.WatchAppCell
import com.kizakiworks.dejima.features.NearbyInfo
import com.kizakiworks.dejima.features.PushConnection
import com.kizakiworks.dejima.privilege.BackgroundWatch
import com.kizakiworks.dejima.privilege.DeviceRepository
import com.kizakiworks.dejima.privilege.EnvironmentRepository
import com.kizakiworks.dejima.privilege.FeatureRuntime
import com.kizakiworks.dejima.privilege.HookBridge
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import com.kizakiworks.dejima.privilege.OplusPowerKey
import com.kizakiworks.dejima.privilege.RootModuleManager
import com.kizakiworks.dejima.privilege.ShizukuConnection
import com.kizakiworks.dejima.privilege.StandIn
import com.kizakiworks.dejima.privilege.SystemFacts
import com.kizakiworks.dejima.privilege.UserChoices
import com.kizakiworks.dejima.safety.Redactor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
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
    private val shizuku: ShizukuConnection,
    private val watch: BackgroundWatch,
    private val standIn: StandIn,
    private val push: PushConnection,
    private val nearby: NearbyInfo,
    @param:ApplicationContext private val context: Context,
) {
    suspend fun create(): String {
        val device = devices.info
        // What this report asks for itself would push older commands out of the list.
        val commands = commandLines()
        // Nobody has tried this system yet, so its report has to tell more about it.
        val untested = device.romId == "originos"
        val apps = versions(if (untested) PUBLIC + VIVO else PUBLIC)
        val text = buildString {
            appendLine("Dejima ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
            appendLine("made ${OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS)}, phone started ${SystemClock.elapsedRealtime() / 60_000} minutes ago")
            appendLine()
            appendLine("[device]")
            appendLine("${device.manufacturer} / ${device.brand} / ${device.model} / ${device.marketName ?: "no market name"}, Android API ${device.sdk}")
            appendLine("${device.romId} ${device.romVersion}, region ${device.region}, mainland marker ${devices.hasCnMarker}")
            appendLine(device.fingerprint)
            context.resources.configuration.let {
                appendLine("window ${it.screenWidthDp} x ${it.screenHeightDp} dp, smallest ${it.smallestScreenWidthDp} dp, ${it.densityDpi} dpi, font ${it.fontScale}, language ${it.locales[0]}")
            }
            appendLine()
            appendLine("[environment]")
            appendLine(environment.status.value)
            appendLine("shizuku uid: ${shizuku.serverUid}, limited: ${shizuku.limited}")
            appendLine("exempt from battery saving: ${context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)}")
            appendLine("framework: ${hooks.framework.value}")
            appendLine("hook: ${environment.hookStatus.value}")
            appendLine("module: ${rootModule.status.value}")
            appendLine()
            appendLine("[apps]")
            apps.forEach { (pkg, version) -> appendLine("$pkg: $version") }
            appendLine()
            appendLine("[screen and touch]")
            facts("dumpsys", "window", "displays", pick = SystemFacts::screen)
            facts("dumpsys", "input", pick = SystemFacts::viewports)
            facts("getevent", "-lp", pick = SystemFacts::touchscreens)
            appendLine()
            appendLine("[assistant and navigation]")
            facts("dumpsys", "voiceinteraction") { listOf(SystemFacts.assistant(it)) }
            SETTINGS.forEach { (space, key) -> setting(space, key) }
            appendLine()
            if (untested) {
                appendLine("[settings for long presses and gestures]")
                SPACES.forEach { facts("settings", "--user", "0", "list", it, pick = SystemFacts::pressSettings) }
                appendLine()
            }
            if (shizuku.withoutService) {
                appendLine("[process that Shizuku starts for Dejima]")
                appendLine("comes up now: ${shizuku.serviceStarts()}")
                facts("logcat", "-d", "-t", "3000", "-v", "brief", label = "") { SystemFacts.serviceStart(it, context.packageName) }
                appendLine()
            }
            appendLine("[connections]")
            appendLine(nearby.collect())
            appendLine()
            appendLine("[notification connection]")
            appendLine(push.read() ?: "no answer")
            appendLine()
            appendLine("[background part]")
            watch.events().forEach(::appendLine)
            appendLine()
            appendLine("[without Shizuku]")
            standIn.events().ifEmpty { listOf("nothing done yet") }.forEach(::appendLine)
            appendLine()
            appendLine("[own log]")
            facts("logcat", "-d", "-t", "150", "-v", "time", "-s", "Dejima", label = "") { it.trim().lines() }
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
            append(commands)
        }
        return redact(text, apps.values)
    }

    /** Without Shizuku or root the app looks itself, though Android keeps some of these from it. */
    private suspend fun StringBuilder.setting(space: String, key: String) {
        val answer = executor.exec(Command("settings", "--user", "0", "get", space, key))
        val value = if (answer.exitCode == 0) answer.stdout.trim() else runCatching {
            val own = if (space == "global") Settings.Global.getString(context.contentResolver, key) else Settings.Secure.getString(context.contentResolver, key)
            "$own (seen by the app)"
        }.getOrDefault("no answer (${answer.exitCode})")
        appendLine("$key: $value")
    }

    /** Adds only what was picked, never the whole answer. */
    private suspend fun StringBuilder.facts(vararg argv: String, label: String = argv.last(), pick: (String) -> List<String>) {
        val answer = executor.exec(Command(*argv))
        val picked = if (answer.exitCode == 0) pick(answer.stdout) else listOf("no answer (${answer.exitCode})")
        picked.ifEmpty { listOf("nothing recognized") }.forEach { appendLine(if (label.isEmpty()) it else "$label: $it") }
    }

    /** The Google apps, Shizuku and the assistant of the brand. Which of them are there decides what can work at all. */
    private fun versions(packages: Set<String>): Map<String, String> = packages.associateWith { pkg ->
        runCatching {
            val info = context.packageManager.getPackageInfo(pkg, 0)
            val flags = info.applicationInfo?.flags ?: 0
            listOfNotNull(
                info.versionName, "(${PackageInfoCompat.getLongVersionCode(info)})",
                "disabled".takeIf { info.applicationInfo?.enabled == false },
                "stopped".takeIf { flags and ApplicationInfo.FLAG_STOPPED != 0 },
                "suspended".takeIf { flags and ApplicationInfo.FLAG_SUSPENDED != 0 },
            ).joinToString(" ")
        }.getOrDefault("not installed")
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

    /** @param versions may look like addresses, as in "26.8.33.12" */
    private fun redact(text: String, versions: Collection<String> = emptyList()) = Redactor(
        sensitivePackages = privateApps(), keep = setOfNotNull(devices.info.romVersion, devices.info.fingerprint) + versions.map { it.substringBefore(' ') },
        values = privateValues(),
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
        return installed.toSet() + changed + choices.state.value.selections.values.flatten() - PUBLIC - VIVO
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
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        val PUBLIC = setOf(
            BuildConfig.APPLICATION_ID, ShizukuConnection.MANAGER_PACKAGE, "com.google.android.gms", "com.google.android.gsf", "com.android.vending",
            GOOGLE_APP, "com.google.android.apps.bard", "com.google.android.tts", OplusPowerKey.ASSISTANT,
        )
        /** The assistants, and the part that handles gestures. */
        val VIVO = setOf("com.vivo.ai.copilot", "com.vivo.base.agent", "com.vivo.agent", "com.vivo.assistant", "com.vivo.upslide")
        val SPACES = listOf("system", "secure", "global")
        val SETTINGS = listOf(
            "secure" to "voice_interaction_service", "secure" to "assistant", "secure" to "assist_structure_enabled", "secure" to "assist_screenshot_enabled",
            "secure" to "navigation_mode", "secure" to "assist_long_press_home_enabled", "global" to "hide_gesture_line", "global" to "power_button_long_press",
            // ColorOS: what the bar and the home button call when they are held.
            "secure" to "oplus_home_handle_wake_up_ocr_enable", "secure" to "oplus_gesture_handle_cui_enable",
            "secure" to "oplus_home_button_wake_up_ocr_enable", "secure" to "oplus_home_button_cui_enable",
            "system" to "long_press_power_key", "system" to "haptic_feedback_enabled",
            // Shizuku ends with the last of these two.
            "global" to "adb_enabled", "global" to "adb_wifi_enabled",
        )
        val PLAIN = Regex("[a-z0-9_]{0,16}")
    }
}
