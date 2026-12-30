// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.features.UpdateWatch
import com.kizakiworks.dejima.ui.DejimaRoot
import com.kizakiworks.dejima.ui.DejimaTheme
import com.kizakiworks.dejima.ui.isDark
import com.kizakiworks.dejima.ui.startTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppLanguage.override(newBase)?.let(::applyOverrideConfiguration)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) showUpdate(intent)
        setContent {
            val style by model.style.collectAsStateWithLifecycle()
            val theme by model.theme.collectAsStateWithLifecycle()
            val dark = theme.isDark()
            LaunchedEffect(style, theme, dark) {
                window.setBackgroundDrawable(style.palette(dark).back.toArgb().toDrawable())
                // Android draws the next start on its own, before the app can say anything.
                if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(startTheme(style, theme))
                // The clock and the icons next to it follow the app, not the phone.
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            DejimaTheme(style, dark) { DejimaRoot(model) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showUpdate(intent)
    }

    private fun showUpdate(intent: Intent?) {
        if (intent?.action == UpdateWatch.ACTION_SHOW) model.showUpdate()
    }

    /** The user often comes back from Settings, Shizuku or the root manager with something changed. */
    override fun onStart() {
        super.onStart()
        // Before a mode is picked this only looks, and never asks for root.
        model.refresh()
        model.lookForUpdate()
    }
}
