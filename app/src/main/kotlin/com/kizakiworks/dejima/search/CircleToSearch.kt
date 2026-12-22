package com.kizakiworks.dejima.search

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.kizakiworks.dejima.R
import com.kizakiworks.dejima.privilege.CircleToSearch

/** Invisible. Exported so launchers and key mappers can start it; it takes no input. */
class CircleToSearchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val delay = if (intent.getBooleanExtra(EXTRA_FROM_TILE, false)) PANEL_CLOSE_MS else 0L
        val context = applicationContext
        finish()
        // This window and the quick settings panel must be gone, or they end up in the screenshot.
        Handler(Looper.getMainLooper()).postDelayed({
            if (CircleToSearch.start() != CircleToSearch.Result.STARTED) {
                Toast.makeText(context, R.string.search_failed, Toast.LENGTH_LONG).show()
            }
        }, delay + WINDOW_CLOSE_MS)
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
