// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

/** Line icons on a 24 grid, drawn for this app. Features use their own id as the name. */
object LineIcons {
    private val cache = mutableMapOf<Pair<String, Float>, ImageVector>()

    fun path(name: String): String = PATHS[name] ?: PATHS.getValue("circle")

    fun has(name: String) = name in PATHS

    /** Main thread only, as everything that draws. */
    operator fun get(name: String, weight: Float = 1.8f): ImageVector = cache.getOrPut(name to weight) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            addPathNodes(path(name)), stroke = SolidColor(Color.Black), strokeLineWidth = weight,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    private val PATHS = mapOf(
        "push_google" to "M5.5 8h11A1.5 1.5 0 0 1 18 9.5v5a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 4 14.5v-5A1.5 1.5 0 0 1 5.5 8z M20.8 11v2 M8 12.2l2 1.9 3.8-3.9",
        "push_apps_background" to "M12 4l8 4-8 4-8-4z M4 12l8 4 8-4 M4 16l8 4 8-4",
        "push_connection" to "M12 3.5l7 2.5v5.5c0 4.2-2.9 7.3-7 9-4.1-1.7-7-4.8-7-9V6z M9 12l2.2 2.2L15 10.4",
        "push_wake" to "M7.5 16.5V11.5a4.5 4.5 0 0 1 9 0v5l1.5 1.5H6z M10.5 20.5h3 M3.5 9A8 8 0 0 1 6 5 M20.5 9A8 8 0 0 0 18 5",
        "push_night" to "M10 4.5a8 8 0 1 0 9.5 9.5A6.5 6.5 0 0 1 10 4.5z M14.5 5.5a6 6 0 0 1 5 5 M14.5 9a2.5 2.5 0 0 1 1.7 1.7",
        "push_check" to "M20 12a8 8 0 1 1-2.5-5.8 M20 3.5V8h-4.5 M8.8 12.2l2.3 2.2 4-4.2",
        "google_core" to "M12 3.5l7.5 4.2v8.6L12 20.5l-7.5-4.2V7.7z M4.7 7.8L12 12l7.3-4.2 M12 12v8.3",
        "google_assistant" to "M12 3.5A2.5 2.5 0 0 0 9.5 6v5a2.5 2.5 0 0 0 5 0V6A2.5 2.5 0 0 0 12 3.5z M6.5 11a5.5 5.5 0 0 0 11 0 M12 16.5v4",
        "google_navigation" to "M4 9V5.5A1.5 1.5 0 0 1 5.5 4H9 M15 4h3.5A1.5 1.5 0 0 1 20 5.5V9 M4 15v3.5A1.5 1.5 0 0 0 5.5 20H9 M8.5 11.5a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0 M14.6 14.1L20 19.5",
        "google_power_key" to "M12 3.5v8 M7.2 6.8a7 7 0 1 0 9.6 0",
        "google_region" to "M6 20.5V4 M6 4.8h11.5l-2.8 3.9 2.8 3.9H6",
        "google_config" to "M7 3.5h7l4 4v13H7z M14 3.5v4h4 M10 12h5 M10 15.5h5",
        "google_handover" to "M5 9h13.5l-3.5-3.5 M19 15H5.5l3.5 3.5",
        "google_brand_off" to "M9.5 8V6a2.5 2.5 0 0 1 5 0v5.5 M9.5 11a2.5 2.5 0 0 0 3.5 2.3 M6.5 11a5.5 5.5 0 0 0 9 4.2 M12 16.5v4 M4 4l16 16",
        "google_tts" to "M4.5 10v4h3l4.5 4V6l-4.5 4z M15.5 9.5a3.5 3.5 0 0 1 0 5 M18 7a7 7 0 0 1 0 10",
        "google_passkey" to "M8 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7 M11.5 12H20v3 M16.5 12v2.5",
        "system_hide_developer" to "M8.5 7.5L4 12l4.5 4.5 M15.5 7.5L20 12l-4.5 4.5 M13.3 5.5l-2.6 13",
        "system_hide_accessibility" to "M12 3.5a1.7 1.7 0 1 0 0 3.4a1.7 1.7 0 1 0 0-3.4 M5 9.2c4.5 1 9.5 1 14 0 M12 10v4.5l-3 6 M12 14.5l3 6",
        "system_debloat" to "M5 5h5.5v5.5H5z M13.5 5H19v5.5h-5.5z M5 13.5h5.5V19H5z M13.5 16.3H19",
        "system_shizuku" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17 M10.3 8.8v6.4l5-3.2z",
        "system_six_ghz" to "M4 10.5a11.5 11.5 0 0 1 16 0 M7 14a7.2 7.2 0 0 1 10 0 M12 18v.01 M15.5 3.5h4v4 M19.5 3.5L15 8",
        "tool_dns" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17 M3.7 12h16.6 M12 3.5c4.8 5 4.8 12 0 17c-4.8-5-4.8-12 0-17",
        "tool_connectivity" to "M3.5 9.5a12 12 0 0 1 17 0 M6.5 12.8a7.7 7.7 0 0 1 11 0 M9.5 16a3.5 3.5 0 0 1 5 0 M12 19v.01",
        "tool_time" to "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17 M12 7.5V12l3 2",
        "tool_keyboard" to "M5 6h14a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 19 18H5a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 5 6z M7.5 10v.01 M12 10v.01 M16.5 10v.01 M8.5 14.3h7",
        "tool_keyboard_hide" to "M5 4h14a1.5 1.5 0 0 1 1.5 1.5v7A1.5 1.5 0 0 1 19 14H5a1.5 1.5 0 0 1-1.5-1.5v-7A1.5 1.5 0 0 1 5 4z M7.5 7.5v.01 M12 7.5v.01 M16.5 7.5v.01 M9 10.8h6 M9.5 18l2.5 2.5 2.5-2.5",
        "tool_language" to "M4 6.5h9 M8.5 4.5v2 M6 6.5c.7 3 3 5.3 6 6.5 M11 6.5c-.7 3-3 5.3-6.5 6.5 M12 20l4-9 4 9 M13.4 17h5.2",
        "tool_tablet_view" to "M5 5.5h14A1.5 1.5 0 0 1 20.5 7v10a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 17V7A1.5 1.5 0 0 1 5 5.5z M10.5 15.8h3",
        "tool_developer_notices" to "M8 7.3A5.5 5.5 0 0 1 17.5 11v3.5 M6.5 11v5.5L5 18h12.5 M10 20.5h4 M4 4l16 16",
        "tab_checkup" to "M3 12h4l2.5-6 4 12L16 12h5",
        "tab_push" to "M6.5 16.5V11a5.5 5.5 0 0 1 11 0v5.5l1.5 1.5H5z M10 20.5h4",
        "tab_google" to "M15.5 15.5L20 20 M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0",
        "tab_system" to "M8.5 3.5h7a1.5 1.5 0 0 1 1.5 1.5v14a1.5 1.5 0 0 1-1.5 1.5h-7A1.5 1.5 0 0 1 7 19V5a1.5 1.5 0 0 1 1.5-1.5z M10.5 17.5h3",
        "tab_tools" to "M4 7.5h7 M17 7.5h3 M4 16.5h3 M13 16.5h7 M11 7.5a3 3 0 1 0 6 0a3 3 0 1 0-6 0 M7 16.5a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
        "check" to "M5 12.5l4.5 4.5L19 7",
        "alert" to "M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16 M12 8.3v4.2 M12 15.8v.1",
        "circle" to "M12 5a7 7 0 1 0 0 14a7 7 0 1 0 0-14",
        "lock" to "M6 11h12v9H6z M8.5 11V8a3.5 3.5 0 0 1 7 0v3",
        "refresh" to "M20 12a8 8 0 1 1-2.5-5.8 M20 3.5V8h-4.5",
        "x_conn" to "M3 12h4l2.5-5 4 10L16 12h5",
        "x_limits" to "M8.5 3.5h7A1.5 1.5 0 0 1 17 5v14a1.5 1.5 0 0 1-1.5 1.5h-7A1.5 1.5 0 0 1 7 19V5a1.5 1.5 0 0 1 1.5-1.5z M10 12h4",
        "x_circle" to "M15.5 15.5L20 20 M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0",
        "x_module" to "M7.5 7.5h9v9h-9z M10 4v3.5 M14 4v3.5 M10 16.5V20 M14 16.5V20 M4 10h3.5 M4 14h3.5 M16.5 10H20 M16.5 14H20",
        "x_hook" to "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1 M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1",
        "x_apk" to "M12 4v11 M7.5 10.8L12 15.3l4.5-4.5 M5 19.5h14",
        "x_phone" to "M5 19v-3 M9.7 19v-6 M14.3 19V9.5 M19 19V5",
        "x_log" to "M5 6.5l4 4-4 4 M11.5 16.5H19",
        "x_backup" to "M5 4.5h11l3 3v12H5z M8.5 4.5v4.5h6V4.5 M8.5 19.5v-6h7v6",
        "x_report" to "M7 3.5h7l4 4v13H7z M14 3.5v4h4 M10 12h5 M10 15.5h5",
        "x_rescue" to "M12 4l9 16H3z M12 10v4.5 M12 17.2v.1",
        "x_undo" to "M9 5L4.5 9.5 9 14 M5 9.5h9a5 5 0 0 1 0 10h-3",
        "x_update" to "M20 12a8 8 0 1 1-2.5-5.8 M20 3.5V8h-4.5",
        "back" to "M14.5 5l-7 7 7 7",
        "right" to "M9.5 5l7 7-7 7",
        "down" to "M5 9.5l7 7 7-7",
        "close" to "M6 6l12 12 M18 6L6 18",
        "filter" to "M4 7h16 M7 12h10 M10 17h4",
        "settings" to "M10.4 5.5L10.7 3.1L13.3 3.1L13.6 5.5L15.5 6.3L17.4 4.8L19.2 6.6L17.7 8.5L18.5 10.4L20.9 10.7L20.9 13.3L18.5 13.6L17.7 15.5L19.2 17.4L17.4 19.2L15.5 17.7L13.6 18.5L13.3 20.9L10.7 20.9L10.4 18.5L8.5 17.7L6.6 19.2L4.8 17.4L6.3 15.5L5.5 13.6L3.1 13.3L3.1 10.7L5.5 10.4L6.3 8.5L4.8 6.6L6.6 4.8L8.5 6.3z M12 9.2a2.8 2.8 0 1 0 0 5.6a2.8 2.8 0 1 0 0-5.6",
        "sun" to "M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0 M12 3v2 M12 19v2 M3 12h2 M19 12h2 M5.6 5.6L7 7 M17 17l1.4 1.4 M18.4 5.6L17 7 M7 17l-1.4 1.4",
        "moon" to "M19.5 14.2A8 8 0 0 1 9.8 4.5a8 8 0 1 0 9.7 9.7z",
        "triangle" to "M12 4.5l8.5 15h-17z M12 10v4.5 M12 17v.1",
        "alert_mark" to "M12 6v7.5 M12 17.8v.1",
    )
}

@Composable
fun LineIcon(
    name: String, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current, weight: Float = 1.8f, label: String? = null,
) = Icon(LineIcons[name, weight], label, modifier.size(size), tint)
