package com.kizakiworks.dejima.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Page
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.WorkingMode

@Composable
fun ModeScreen(model: MainViewModel) {
    var mode by rememberSaveable { mutableStateOf(model.mode.value) }
    var remember by rememberSaveable { mutableStateOf(true) }
    val states by model.runtime.states.collectAsStateWithLifecycle()
    val returning = states.values.any { it.strategy != null }
    BackHandler(returning) { model.open(Page.MAIN) }
    Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.slogan), style = MaterialTheme.typography.titleMedium)
                BodyText(stringResource(R.string.mode_intro))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeCard(WorkingMode.BASIC, R.string.mode_basic, R.string.mode_basic_text, mode) { mode = it }
                    if (model.isMainUser) ModeCard(WorkingMode.SHIZUKU, R.string.mode_shizuku, R.string.mode_shizuku_text, mode) { mode = it }
                    if (model.isMainUser) ModeCard(WorkingMode.ROOT, R.string.mode_root, R.string.mode_root_text, mode) { mode = it }
                }
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).toggleable(remember, role = Role.Checkbox) { remember = it }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(remember, null)
                    Text(stringResource(R.string.mode_remember))
                }
                Button({ model.chooseMode(mode, remember) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_continue)) }
                BodyText(stringResource(if (model.isMainUser) R.string.mode_note else R.string.mode_second_user))
            }
        }
    }
}

@Composable
private fun ModeCard(value: WorkingMode, title: Int, text: Int, selected: WorkingMode, onSelect: (WorkingMode) -> Unit) {
    val active = value == selected
    val scheme = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).selectable(active, role = Role.RadioButton) { onSelect(value) },
        shape = MaterialTheme.shapes.large,
        color = if (active) scheme.primaryContainer else scheme.surfaceContainerLow,
        contentColor = if (active) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) scheme.primary else scheme.outlineVariant),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(active, null, Modifier.size(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
