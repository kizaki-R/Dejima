// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.hook

import android.content.Intent

/** Decides whether a broadcast is a push that the user asked to let through. */
object PushTrust {
    const val ACTION = "com.google.android.c2dm.intent.RECEIVE"
    const val GMS = "com.google.android.gms"
    const val GSF = "com.google.android.gsf"

    fun targetOf(intent: Intent?): String? =
        if (intent?.action == ACTION) explicitTarget(intent.`package`, intent.component?.packageName) else null

    /** A push always names one app. Contradicting names mean somebody built the intent by hand. */
    fun explicitTarget(pkg: String?, componentPkg: String?): String? = when {
        pkg != null && componentPkg != null && pkg != componentPkg -> null
        else -> (componentPkg ?: pkg)?.takeUnless { it == GMS }
    }
}
