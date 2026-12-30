// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Overlay
import com.kizakiworks.dejima.Page
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.FeatureCategory

enum class Tab(val titleRes: Int, val icon: String, val category: FeatureCategory?) {
    CHECKUP(R.string.tab_checkup, "tab_checkup", null),
    PUSH(R.string.tab_push, "tab_push", FeatureCategory.PUSH),
    GOOGLE(R.string.tab_google, "tab_google", FeatureCategory.GOOGLE),
    SYSTEM(R.string.tab_system, "tab_system", FeatureCategory.SYSTEM),
    TOOLS(R.string.tab_tools, "tab_tools", FeatureCategory.TOOLBOX),
}

@Composable
fun DejimaRoot(model: MainViewModel) {
    val page by model.page.collectAsStateWithLifecycle()
    val overlay by model.overlay.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.CHECKUP) }
    val memory = rememberSaveableStateHolder()
    val sheet = overlay?.let { sheetOf(model, it) }

    val picker = overlay as? Overlay.Picker
    if (picker != null) {
        PickerPage(model, picker.feature)
        BackHandler(onBack = model::close)
        return
    }
    val home = { model.open(Page.MAIN) }
    val chosen by model.modeChosen.collectAsStateWithLifecycle()
    val first by model.guideOpen.collectAsStateWithLifecycle()
    // Before the guide is done, back only leads to its page before.
    val back: (() -> Unit)? = when (page) {
        Page.MAIN -> null
        Page.WELCOME -> ({ model.open(Page.SETTINGS) }).takeIf { !first }
        Page.MODE -> if (first) ({ model.open(Page.WELCOME) }) else home
        Page.SETUP -> if (first) ({ model.changeMode() }) else home
        Page.COMMANDS, Page.REPORT -> ({ model.open(Page.SETTINGS) })
        Page.SETTINGS -> home
    }
    BackHandler(sheet != null || back != null || page == Page.MAIN && tab != Tab.CHECKUP) {
        when {
            sheet != null -> sheet.close()
            back != null -> back()
            else -> tab = Tab.CHECKUP
        }
    }
    if (page != Page.MAIN) {
        val title = when (page) {
            Page.COMMANDS -> stringResource(R.string.commands_title)
            Page.REPORT -> stringResource(R.string.report_title)
            Page.SETTINGS -> stringResource(R.string.settings_title)
            Page.WELCOME -> if (first) "" else stringResource(R.string.guide_again)
            Page.SETUP -> stringResource(R.string.mode_steps)
            else -> stringResource(if (chosen) R.string.mode_title else R.string.guide_mode_title)
        }
        Stage(TopUi(title, busy, back = back), null, sheet) { padding ->
            memory.SaveableStateProvider(page.name) {
                when (page) {
                    Page.COMMANDS -> CommandsPage(model, padding)
                    Page.REPORT -> ReportPage(model, padding)
                    Page.SETTINGS -> SettingsPage(model, padding)
                    Page.WELCOME -> WelcomePage(stringResource(R.string.slogan), Act(stringResource(R.string.guide_start)) { model.changeMode() })
                    Page.SETUP -> SetupPage(model, padding)
                    else -> ModePage(model, padding)
                }
            }
        }
        return
    }
    val rows = rowsOf(model, model.runtime.features)
    val style = LocalStyle.current
    val onlyUsable by model.onlyUsable.collectAsStateWithLifecycle()
    // The blocks have their own filter and the list folds what is locked.
    val filters = style == UiStyle.GLASS || style.geek
    val bar = BarUi(
        Tab.entries.map { t -> BarItem(stringResource(t.titleRes), t.icon, rows.count { it.feature.category == t.category && it.place == Place.ATTENTION }) },
        tab.ordinal,
    ) { tab = Tab.entries[it] }
    val top = TopUi(
        title = stringResource(if (tab == Tab.CHECKUP && style != UiStyle.LIST) R.string.app_name else tab.titleRes), busy = busy, mode = modeUi(model), home = tab == Tab.CHECKUP,
        refresh = model::refresh.takeIf { tab == Tab.CHECKUP || !filters }, settings = { model.open(Page.SETTINGS) },
        filter = Flip(onlyUsable, true) { model.setOnlyUsable(!onlyUsable) }.takeIf { filters && tab != Tab.CHECKUP },
    )
    Stage(top, bar, sheet) { padding ->
        memory.SaveableStateProvider(tab.name) {
            when (val category = tab.category) {
                null -> CheckupPage(model, rows, padding)
                else -> FeaturePage(model, category, rows, filters && onlyUsable, padding)
            }
        }
    }
}
