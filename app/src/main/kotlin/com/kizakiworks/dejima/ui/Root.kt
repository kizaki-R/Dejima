package com.kizakiworks.dejima.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.MainViewModel
import com.kizakiworks.dejima.Page
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.api.FeatureCategory

enum class Tab(val titleRes: Int, val icon: ImageVector) {
    CHECKUP(R.string.tab_checkup, Icons.Outlined.MonitorHeart),
    PUSH(R.string.tab_push, Icons.Outlined.Notifications),
    GOOGLE(R.string.tab_google, Icons.Outlined.TravelExplore),
    SYSTEM(R.string.tab_system, Icons.Outlined.Settings),
    TOOLS(R.string.tab_tools, Icons.Outlined.Build),
}

@Composable
fun DejimaRoot(model: MainViewModel) {
    val page by model.page.collectAsStateWithLifecycle()
    when (page) {
        Page.MODE -> ModeScreen(model)
        Page.MAIN -> MainScreen(model)
        Page.COMMANDS -> SubPage(model, R.string.commands_title) { CommandsPage(model, it) }
        Page.ABOUT -> SubPage(model, R.string.about_title) { AboutPage(model, it) }
    }
    Overlays(model)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubPage(model: MainViewModel, titleRes: Int, content: @Composable (PaddingValues) -> Unit) {
    BackHandler { model.open(Page.MAIN) }
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(titleRes)) },
                navigationIcon = {
                    IconButton({ model.open(Page.MAIN) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { content(it) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(model: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.CHECKUP) }
    val busy by model.busy.collectAsStateWithLifecycle()
    BackHandler(tab != Tab.CHECKUP) { tab = Tab.CHECKUP }
    BoxWithConstraints {
        val wide = maxWidth >= 600.dp
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text(stringResource(if (tab == Tab.CHECKUP) R.string.app_name else tab.titleRes)) },
                        actions = {
                            IconButton(model::refresh, enabled = !busy) { Icon(Icons.Outlined.Refresh, stringResource(R.string.action_refresh)) }
                            IconButton({ model.open(Page.ABOUT) }) { Icon(Icons.Outlined.Info, stringResource(R.string.about_title)) }
                        },
                    )
                    // Reserves its height so the page does not jump.
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp)) else Column(Modifier.height(2.dp)) {}
                }
            },
            bottomBar = {
                if (!wide) NavigationBar {
                    Tab.entries.forEach {
                        NavigationBarItem(
                            tab == it, { tab = it }, { Icon(it.icon, null) },
                            label = { Text(stringResource(it.titleRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize()) {
                if (wide) NavigationRail(Modifier.padding(top = padding.calculateTopPadding())) {
                    Tab.entries.forEach {
                        NavigationRailItem(tab == it, { tab = it }, { Icon(it.icon, null) }, label = { Text(stringResource(it.titleRes)) })
                    }
                }
                when (tab) {
                    Tab.CHECKUP -> CheckupPage(model, padding) { tab = it }
                    Tab.PUSH -> FeaturePage(model, FeatureCategory.PUSH, padding)
                    Tab.GOOGLE -> FeaturePage(model, FeatureCategory.GOOGLE, padding)
                    Tab.SYSTEM -> FeaturePage(model, FeatureCategory.SYSTEM, padding)
                    Tab.TOOLS -> FeaturePage(model, FeatureCategory.TOOLBOX, padding)
                }
            }
        }
    }
}

@Composable
internal fun pagePadding(insets: PaddingValues) = PaddingValues(
    start = 16.dp, end = 16.dp, top = insets.calculateTopPadding() + 8.dp, bottom = insets.calculateBottomPadding() + 24.dp,
)
