package com.kizakiworks.dejima.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.kizakiworks.dejima.api.Capability
import com.kizakiworks.dejima.api.HealthState
import com.kizakiworks.dejima.api.Risk
import com.kizakiworks.dejima.api.SupportLevel

@Composable
fun healthColor(state: HealthState): Color = with(LocalStatusColors.current) {
    when (state) {
        HealthState.HEALTHY -> good
        HealthState.WARNING -> warn
        HealthState.CRITICAL -> bad
        else -> idle
    }
}

@Composable
fun healthLabel(state: HealthState): String = stringResource(
    when (state) {
        HealthState.HEALTHY -> R.string.health_healthy
        HealthState.WARNING -> R.string.health_warning
        HealthState.CRITICAL -> R.string.health_critical
        HealthState.UNKNOWN -> R.string.health_unknown
        HealthState.UNSUPPORTED -> R.string.health_unsupported
        HealthState.NOT_NEEDED -> R.string.health_not_needed
    },
)

@Composable
fun supportLabel(level: SupportLevel): String = stringResource(
    when (level) {
        SupportLevel.VERIFIED -> R.string.support_verified
        SupportLevel.STANDARD -> R.string.support_standard
        SupportLevel.POSSIBLE -> R.string.support_possible
        SupportLevel.UNSUPPORTED -> R.string.support_unsupported
        SupportLevel.NOT_NEEDED -> R.string.support_not_needed
    },
)

@Composable
fun riskLabel(risk: Risk): String = stringResource(
    when (risk) {
        Risk.LOW -> R.string.risk_low
        Risk.MEDIUM -> R.string.risk_medium
        Risk.HIGH -> R.string.risk_high
    },
)

@Composable
fun capabilityLabel(capability: Capability): String = stringResource(
    when (capability) {
        Capability.APP -> R.string.cap_app
        Capability.SECURE_SETTINGS, Capability.SHELL -> R.string.cap_shell
        Capability.ROOT -> R.string.cap_root
        Capability.BOOT_MODULE -> R.string.cap_boot_module
        Capability.HOOK_SYSTEM -> R.string.cap_hook
    },
)

/** Status is always colour plus words, never colour alone. */
@Composable
fun StatusLine(state: HealthState, modifier: Modifier = Modifier, text: String = healthLabel(state)) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(healthColor(state), CircleShape))
        Text(text, style = MaterialTheme.typography.labelLarge, color = healthColor(state))
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (emphasized) scheme.tertiaryContainer else scheme.secondaryContainer,
        contentColor = if (emphasized) scheme.onTertiaryContainer else scheme.onSecondaryContainer,
    ) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun Tags(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun PanelTitle(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun CodeText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier, fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun FactRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(0.4f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.6f), style = MaterialTheme.typography.bodyMedium)
    }
}

/** One column on phones, two or more on unfolded and landscape screens. */
@Composable
fun PanelGrid(contentPadding: PaddingValues, modifier: Modifier = Modifier, content: LazyStaggeredGridScope.() -> Unit) {
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(340.dp),
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
        content = content,
    )
}

fun LazyStaggeredGridScope.fullWidth(key: Any? = null, content: @Composable () -> Unit) {
    item(key = key, span = StaggeredGridItemSpan.FullLine) { content() }
}
