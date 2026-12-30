// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.Cell
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Change
import com.kizakiworks.dejima.api.CommandCell
import com.kizakiworks.dejima.api.Feature
import com.kizakiworks.dejima.api.FeatureContext
import com.kizakiworks.dejima.api.Health
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.HookFlagCell
import com.kizakiworks.dejima.api.ModuleComponentCell
import com.kizakiworks.dejima.api.PackageStateCell
import com.kizakiworks.dejima.api.PasskeyHelperCell
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SettingCell
import com.kizakiworks.dejima.api.SettingListItemCell
import com.kizakiworks.dejima.api.Strategy
import com.kizakiworks.dejima.api.StrategySelector
import com.kizakiworks.dejima.api.SupportLevel
import com.kizakiworks.dejima.prefs.HookStatus
import com.kizakiworks.dejima.rootmodule.GoogleConfig
import com.kizakiworks.dejima.safety.ApplyReport
import com.kizakiworks.dejima.safety.ChangeEngine
import com.kizakiworks.dejima.safety.RestoreReport
import com.kizakiworks.dejima.safety.SnapshotEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class DejimaContext @Inject constructor(
    @param:ApplicationContext private val app: Context,
    private val devices: DeviceRepository,
    private val environment: EnvironmentRepository,
    private val choices: UserChoices,
    private val io: SystemCellIo,
    private val packages: PackageGuard,
    private val undone: UndoneNotes,
) : FeatureContext {
    override val device get() = devices.info
    override val env get() = environment.status.value
    override fun selection(key: String) = choices.selection(key).filterTo(mutableSetOf(), ::isInstalled)
    override fun option(featureId: String, key: String) = choices.option(featureId, key)
    override fun isInstalled(pkg: String) = runCatching { app.packageManager.getPackageInfo(pkg, 0) }.isSuccess
    override fun hasSystemFeature(name: String) = app.packageManager.hasSystemFeature(name)
    override fun hasService(component: String) = packages.hasService(component)
    override fun holdsPermission(pkg: String, permission: String) =
        app.packageManager.checkPermission(permission, pkg) == PackageManager.PERMISSION_GRANTED

    // These files only change with a restart.
    override val missingGoogleConfig by lazy { SystemConfigFiles.read().takeIf { it.isNotEmpty() }?.let(GoogleConfig::missing) }
    override val fixedConnectivityCheck by lazy {
        // Google's build has another package name, but keeps this one for its resources.
        listOf("com.android.networkstack", "com.google.android.networkstack").any { pkg ->
            runCatching {
                val res = app.createPackageContext(pkg, 0).resources
                fun id(name: String, type: String) = res.getIdentifier(name, type, "com.android.networkstack")
                // Either one comes before the setting: a single address as on HyperOS, or a list as on MagicOS.
                val one = id("config_captive_portal_https_url", "string").takeIf { it != 0 }?.let(res::getString)
                val list = id("config_captive_portal_https_urls", "array").takeIf { it != 0 }?.let(res::getStringArray)
                !one.isNullOrBlank() || !list.isNullOrEmpty()
            }.getOrDefault(false)
        }
    }
    override val passkeyWindow by lazy {
        val res = app.resources
        // Android 14 has another name for it.
        listOf("config_oemCredentialManagerDialogComponent", "config_credentialManagerDialogComponent")
            .map { res.getIdentifier(it, "string", "android") }.firstOrNull { it != 0 }
            ?.let { id -> runCatching { res.getString(id) }.getOrNull() }
    }
    override fun keyboards(pkg: String) = packages.keyboards(pkg)
    override val brandAssistants get() = devices.assistantPackages.filter { pkg ->
        runCatching { app.packageManager.getApplicationInfo(pkg, 0).enabled }.getOrDefault(false)
    }
    override val installedAssistants get() = devices.assistantPackages.filter(::isInstalled)
    override fun mayDisable(pkg: String) = packages.mayDisable(pkg)
    override fun undoneSinceStart(featureId: String) = undone.sinceStart(featureId)
    override suspend fun read(cell: Cell): CellRead = io.read(cell)
}

/**
 * The features that switched off an app which undoing [id] would give its old job back, such as the brand's assistant.
 * The system refuses that as long as the app is off.
 */
internal fun List<SnapshotEntry>.switchedOffFor(id: String): List<String> {
    val needed = filter { it.owner == id }.mapNotNull { it.before?.substringBefore('/') }.toSet()
    return filter { it.owner != id && it.target == "disabled" && (it.cell as? PackageStateCell)?.pkg in needed }.map { it.owner }.distinct()
}

/** Remembers until the next start what was undone, because some of it takes a restart to come back. */
@Singleton
class UndoneNotes @Inject constructor(@ApplicationContext context: Context, private val devices: DeviceRepository) {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences("undone", Context.MODE_PRIVATE)

    fun add(featureId: String) = prefs.edit { putInt(featureId, devices.bootCount) }
    fun remove(featureId: String) = prefs.edit { remove(featureId) }
    fun sinceStart(featureId: String) = prefs.getInt(featureId, -1) == devices.bootCount
}

data class StrategyInfo(
    val id: String,
    val titleRes: Int,
    val support: SupportLevel,
    val risk: Risk,
    val needsReboot: Boolean,
    val missing: Set<Capability>,
    val warningRes: Int? = null,
)

data class FeatureState(
    val health: Health = Health(HealthState.UNKNOWN),
    /** What would be used now, or what could be unlocked when [StrategyInfo.missing] is not empty. */
    val strategy: StrategyInfo? = null,
    /** More than one means the user may choose. */
    val alternatives: List<StrategyInfo> = emptyList(),
    val applied: Boolean = false,
    val busy: Boolean = false,
    val needsSelection: Boolean = false,
    val rebootPending: Boolean = false,
    /** Something applied earlier is no longer asked for, such as an app taken off the list. */
    val leftOver: Boolean = false,
)

data class PlannedStep(val change: Change, val command: String?, val alreadyOk: Boolean)

/** @param restores what was applied earlier and will be undone because it is no longer asked for */
data class Plan(val featureId: String, val strategy: StrategyInfo, val steps: List<PlannedStep>, val restores: List<Cell> = emptyList())

/** Zero means that the number of starts is not known. */
internal fun appliedSinceStart(entries: List<SnapshotEntry>, boot: Int) = boot > 0 && entries.any { it.boot == boot }

internal fun awaitsNewModule(entries: List<SnapshotEntry>, loaded: HookStatus?) =
    loaded != null && entries.any { (it.cell as? HookFlagCell)?.let { cell -> loaded.isTooOldFor(cell.flag) } == true }

@Singleton
class FeatureRuntime @Inject constructor(
    val features: List<@JvmSuppressWildcards Feature>,
    val context: DejimaContext,
    private val environment: EnvironmentRepository,
    val snapshots: Originals,
    private val devices: DeviceRepository,
    io: SystemCellIo,
    private val direct: DirectSettings,
    private val undone: UndoneNotes,
) {
    val engine = ChangeEngine(io, snapshots, boot = devices::bootCount)

    private val lock = Mutex()
    private val _states = MutableStateFlow(features.associate { it.id to FeatureState() })
    val states: StateFlow<Map<String, FeatureState>> = _states.asStateFlow()

    fun feature(id: String): Feature = features.first { it.id == id }

    suspend fun refreshAll() {
        environment.refresh()
        refreshFeatures()
    }

    /** With the access found by the last refresh. All at once, or every row and number would move several times. */
    suspend fun refreshFeatures() = refresh(features)

    suspend fun refresh(id: String) = refresh(listOf(feature(id)))

    private suspend fun refresh(which: List<Feature>) = lock.withLock {
        val found = which.associate { it.id to stateOf(it) }
        // Something may have been applied while this was being worked out.
        _states.update {
            it + found.mapValues { (id, state) ->
                val old = it.getValue(id)
                state.copy(busy = old.busy, rebootPending = state.rebootPending || old.rebootPending && (state.applied || old.busy))
            }
        }
    }

    private suspend fun stateOf(feature: Feature): FeatureState = try {
        evaluate(feature)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        FeatureState(Health(HealthState.UNKNOWN, e.message))
    }

    private suspend fun evaluate(feature: Feature): FeatureState {
        val usable = StrategySelector.select(feature, context)
        val shown = usable ?: StrategySelector.locked(feature, context)
        val entries = snapshots.entriesOf(feature.id)
        val applied = entries.isNotEmpty()
        val supports = feature.strategies.map { it.support(context) }
        val needsSelection = feature.picksApps && context.selection(feature.selectionKey).isEmpty()
        val health = feature.diagnose(context) ?: when {
            supports.isNotEmpty() && supports.all { it == SupportLevel.NOT_NEEDED } -> Health(HealthState.NOT_NEEDED)
            supports.none { it.canApply } -> Health(HealthState.UNSUPPORTED)
            needsSelection || shown == null -> Health(HealthState.UNKNOWN)
            // Many values can be read without the access needed to change them.
            else -> healthOf(shown.changes(context))
        }
        return FeatureState(
            health = health, strategy = shown?.let(::describe),
            alternatives = StrategySelector.usable(feature, context).map(::describe), applied = applied, needsSelection = needsSelection,
            // Read from what was saved, because Android may end the app long before the user restarts the phone.
            rebootPending = feature.strategies.any { it.needsReboot } && appliedSinceStart(entries, devices.bootCount) ||
                awaitsNewModule(entries, environment.hookStatus.value),
            leftOver = applied && usable != null && leftOver(feature.id, usable.changes(context)).isNotEmpty(),
        )
    }

    private fun leftOver(id: String, changes: List<Change>): List<Cell> {
        val wanted = changes.mapTo(mutableSetOf()) { it.cell }
        return snapshots.entriesOf(id).map { it.cell }.filter { it !in wanted }
    }

    private suspend fun healthOf(changes: List<Change>): Health {
        if (changes.isEmpty()) return Health(HealthState.NOT_NEEDED)
        val reads = changes.map { it to context.read(it.cell) }
        val open = reads.count { (c, r) -> r is CellRead.Known && !c.cell.satisfies(r, c.target) }
        val unread = reads.any { it.second is CellRead.Unknown }
        return when {
            // What could not be read must not be counted as done.
            open > 0 -> Health(HealthState.WARNING, progress = (reads.size - open to reads.size).takeUnless { unread })
            unread -> Health(HealthState.UNKNOWN)
            else -> Health(HealthState.HEALTHY)
        }
    }

    private fun describe(s: Strategy) =
        StrategyInfo(s.id, s.titleRes, s.support(context), s.risk, s.needsReboot, s.requires - context.env.capabilities, s.warningRes)

    suspend fun plan(id: String): Plan? {
        val strategy = StrategySelector.select(feature(id), context) ?: return null
        val changes = strategy.changes(context)
        val steps = changes.map { change ->
            val read = context.read(change.cell)
            PlannedStep(
                change,
                (change.cell as? CommandCell)?.run { listOfNotNull(writeCommand(change.target), followUp(change.target)).joinToString("\n") { it.display() } },
                read is CellRead.Known && change.cell.satisfies(read, change.target),
            )
        }
        return Plan(id, describe(strategy), steps, leftOver(id, changes))
    }

    /** Runs exactly the steps the user saw, not a freshly computed list. */
    suspend fun apply(plan: Plan): ApplyReport = busy(plan.featureId) {
        engine.prune(plan.featureId, plan.steps.mapTo(mutableSetOf()) { it.change.cell })
        val report = engine.apply(plan.featureId, plan.steps.map { it.change }, feature(plan.featureId).temporary)
        if (report.isSuccess) undone.remove(plan.featureId)
        if (plan.strategy.needsReboot && report.isSuccess) {
            _states.update { it + (plan.featureId to it.getValue(plan.featureId).copy(rebootPending = true)) }
        }
        report
    }

    /** Features whose changes cannot be undone with the current access. */
    fun stuckFeatures(): List<Feature> {
        val access = context.env.capabilities
        return snapshots.entries.filter { entry ->
            when (val cell = entry.cell) {
                is ModuleComponentCell -> Capability.ROOT !in access
                is SettingCell -> Capability.SHELL !in access && !direct.handles(cell)
                is CommandCell -> Capability.SHELL !in access && !cell.leftToSystem
                is SettingListItemCell -> Capability.SHELL !in access
                is PasskeyHelperCell -> Capability.SHELL !in access && !direct.handles(cell.list)
                else -> false
            }
        }.map { it.owner }.distinct().mapNotNull { id -> features.firstOrNull { it.id == id } }
    }

    suspend fun rollbackAll(): RestoreReport {
        // The newest feature first, so that nested changes unwind in order. Apps come back before anything else, because
        // the system refuses to make one the assistant again while it is switched off.
        val entries = snapshots.entries.asReversed()
        val apps = entries.filter { it.cell is PackageStateCell }.map { it.owner }.toSet()
        val owners = entries.map { it.owner }.distinct().sortedByDescending { it in apps }
        val steps = owners.flatMap { id -> if (features.any { it.id == id }) rollbackOne(id, force = false).steps else engine.rollback(id).steps }
        return RestoreReport(steps)
    }

    /** Also undoes what is in the way, see [switchedOffFor]. */
    suspend fun rollback(id: String, force: Boolean = false): RestoreReport {
        val first = snapshots.entries.switchedOffFor(id).filter { other -> features.any { it.id == other } }
        return RestoreReport((first + id).flatMap { rollbackOne(it, force).steps })
    }

    private suspend fun rollbackOne(id: String, force: Boolean): RestoreReport = busy(id) {
        engine.rollback(id, force).also { if (feature(id).strategies.any { way -> way.needsReboot }) undone.add(id) }
    }

    private suspend fun <T> busy(id: String, block: suspend () -> T): T {
        fun mark(value: Boolean) = _states.update { it + (id to it.getValue(id).copy(busy = value)) }
        mark(true)
        try {
            return block()
        } finally {
            mark(false)
            refresh(id)
        }
    }
}
