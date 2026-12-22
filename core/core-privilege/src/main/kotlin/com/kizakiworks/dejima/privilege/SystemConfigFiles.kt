package com.kizakiworks.dejima.privilege

import com.kizakiworks.dejima.rootmodule.FeatureOverlay
import java.io.File

/** The files in which a system grants apps exceptions. Every app may read them. */
internal object SystemConfigFiles {
    fun read(): List<String> = FeatureOverlay.ROOTS.flatMap { root ->
        File(root, "etc/sysconfig").listFiles { f -> f.name.endsWith(".xml") }.orEmpty().mapNotNull { runCatching { it.readText() }.getOrNull() }
    }
}
