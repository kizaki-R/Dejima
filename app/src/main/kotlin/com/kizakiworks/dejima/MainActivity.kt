package com.kizakiworks.dejima

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizakiworks.dejima.ui.DejimaRoot
import com.kizakiworks.dejima.ui.DejimaTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val dynamic by model.dynamicColor.collectAsStateWithLifecycle()
            DejimaTheme(dynamicColor = dynamic) { DejimaRoot(model) }
        }
    }

    /** The user often comes back from Settings, Shizuku or the root manager with something changed. */
    override fun onStart() {
        super.onStart()
        if (model.page.value != Page.MODE) model.refresh()
    }
}
