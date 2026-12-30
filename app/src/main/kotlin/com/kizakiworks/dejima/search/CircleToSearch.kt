// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.search

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.privilege.CircleToSearch
import com.kizakiworks.dejima.privilege.FrozenGoogle
import kotlin.concurrent.thread

/** @param waitMs the least time to wait, some of which is needed for waking the Google app anyway */
internal fun openCircleToSearch(context: Context, waitMs: Long = 0) {
    val app = context.applicationContext
    val earliest = SystemClock.uptimeMillis() + waitMs
    thread(name = "dejima-search") {
        FrozenGoogle.wake(app)
        Handler(Looper.getMainLooper()).postAtTime({
            if (CircleToSearch.start(app) != CircleToSearch.Result.STARTED) {
                Toast.makeText(app, R.string.search_failed, Toast.LENGTH_LONG).show()
            }
        }, earliest)
    }
}

/** Invisible. Exported so launchers and key mappers can start it; it takes no input. */
class CircleToSearchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val delay = if (intent.getBooleanExtra(EXTRA_FROM_TILE, false)) PANEL_CLOSE_MS else 0L
        val context = applicationContext
        finish()
        // This window and the quick settings panel must be gone, or they end up in the screenshot.
        openCircleToSearch(context, delay + WINDOW_CLOSE_MS)
    }

    companion object {
        const val EXTRA_FROM_TILE = "from_tile"
        private const val PANEL_CLOSE_MS = 450L
        private const val WINDOW_CLOSE_MS = 150L
    }
}

class CircleToSearchTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, CircleToSearchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(CircleToSearchActivity.EXTRA_FROM_TILE, true)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
