package com.kizakiworks.dejima.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Page
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.EnvironmentStatus
import com.kizakiworks.dejima.api.FeatureCategory
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.RomRegion
import com.kizakiworks.dejima.api.ShizukuState
import com.kizakiworks.dejima.api.WorkingMode
import com.kizakiworks.dejima.features.SafeFix

private val FeatureCategory.tab
    get() = when (this) {
        FeatureCategory.PUSH -> Tab.PUSH
        FeatureCategory.GOOGLE -> Tab.GOOGLE
        FeatureCategory.SYSTEM -> Tab.SYSTEM
        FeatureCategory.TOOLBOX -> Tab.TOOLS
    }

@Composable
fun CheckupPage(model: MainViewModel, insets: PaddingValues, open: (Tab) -> Unit) {
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val env by model.environment.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val checks = model.runtime.features.filter { it.partOfCheckup }
    val results = checks.map { states[it.id]?.health?.state ?: HealthState.UNKNOWN }
    val issues = results.count { it == HealthState.WARNING || it == HealthState.CRITICAL }
    val overall = when {
        HealthState.CRITICAL in results -> HealthState.CRITICAL
        issues > 0 -> HealthState.WARNING
        HealthState.UNKNOWN in results -> HealthState.UNKNOWN
        else -> HealthState.HEALTHY
    }
    PanelGrid(pagePadding(insets)) {
        fullWidth("summary") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when {
                        issues > 0 -> pluralStringResource(R.plurals.checkup_issues, issues, issues)
                        overall == HealthState.UNKNOWN && busy -> stringResource(R.string.checkup_running)
                        overall == HealthState.UNKNOWN -> stringResource(R.string.checkup_unknown)
                        else -> stringResource(R.string.checkup_good)
                    },
                    style = MaterialTheme.typography.headlineSmall, color = healthColor(overall),
                )
                BodyText(stringResource(R.string.slogan))
                if (model.runtime.features.any { SafeFix.includes(it, states[it.id]) }) {
                    Button(model::previewFix, enabled = !busy) { Text(stringResource(R.string.fix_action)) }
                }
            }
        }
        item("checks") {
            Panel {
                PanelTitle(stringResource(R.string.checkup_title))
                checks.forEach { feature ->
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open(feature.category.tab) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(feature.titleRes), style = MaterialTheme.typography.bodyLarge)
                            StatusLine(states[feature.id]?.health?.state ?: HealthState.UNKNOWN)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp))
                    }
                }
            }
        }
        item("access") { AccessPanel(model, env) }
        item("device") { DevicePanel(model) }
    }
}

@Composable
private fun AccessPanel(model: MainViewModel, env: EnvironmentStatus) {
    Panel {
        PanelTitle(stringResource(R.string.access_title))
        FactRow(
            stringResource(R.string.access_mode),
            stringResource(
                when (env.mode) {
                    WorkingMode.BASIC -> R.string.mode_basic
                    WorkingMode.SHIZUKU -> R.string.mode_shizuku
                    WorkingMode.ROOT -> R.string.mode_root
                },
            ),
        )
        if (env.mode == WorkingMode.SHIZUKU) FactRow("Shizuku", shizukuText(env.shizuku))
        if (env.mode == WorkingMode.ROOT) {
            FactRow(
                stringResource(R.string.fact_root),
                if (env.rootGranted) env.rootProvider?.displayName ?: stringResource(R.string.access_ready) else stringResource(R.string.access_no_root),
            )
        }
        if (env.mode != WorkingMode.BASIC) {
            FactRow("LSPosed", stringResource(if (Capability.HOOK_SYSTEM in env.capabilities) R.string.access_ready else R.string.access_optional))
        }
        if (Capability.SHELL in env.capabilities && !env.hasSecureSettings) {
            BodyText(stringResource(R.string.permission_text))
            OutlinedButton(model::keepSettingsPermission) { Text(stringResource(R.string.permission_grant)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (env.mode == WorkingMode.SHIZUKU && env.shizuku == ShizukuState.NOT_GRANTED) {
                Button(model::requestShizuku) { Text(stringResource(R.string.access_grant)) }
            }
            TextButton({ model.open(Page.MODE) }) { Text(stringResource(R.string.access_change)) }
            TextButton({ model.open(Page.COMMANDS) }) { Text(stringResource(R.string.commands_title)) }
        }
    }
}

@Composable
private fun shizukuText(state: ShizukuState) = stringResource(
    when (state) {
        ShizukuState.NOT_INSTALLED -> R.string.shizuku_missing
        ShizukuState.NOT_RUNNING -> R.string.shizuku_stopped
        ShizukuState.NOT_GRANTED -> R.string.shizuku_not_granted
        ShizukuState.READY -> R.string.access_ready
    },
)

@Composable
private fun DevicePanel(model: MainViewModel) {
    val device = model.devices.info
    Panel {
        PanelTitle(stringResource(R.string.device_title))
        FactRow(stringResource(R.string.device_model), "${device.manufacturer} ${device.model}")
        FactRow(stringResource(R.string.device_system), device.systemLabel)
        FactRow("Android", android.os.Build.VERSION.RELEASE)
        FactRow(
            stringResource(R.string.device_region),
            stringResource(
                when (device.region) {
                    RomRegion.CHINA -> R.string.region_china
                    RomRegion.GLOBAL -> R.string.region_global
                    RomRegion.UNKNOWN -> R.string.region_unknown
                },
            ),
        )
    }
}
