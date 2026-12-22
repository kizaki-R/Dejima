package com.kizakiworks.dejima.api

/** What the user picked on the mode screen. Only drives UI and the capability ceiling. */
enum class WorkingMode { BASIC, SHIZUKU, ROOT }

/**
 * What the app can actually do right now.
 *
 * Deliberately not a linear level: Shizuku may itself run as root, LSPosed is independent of having a
 * root shell, and the boot module is a separate installation state.
 */
enum class Capability {
    APP,
    SECURE_SETTINGS,
    SHELL,
    ROOT,
    BOOT_MODULE,
    HOOK_SYSTEM,
}

enum class RootProvider(val displayName: String) {
    MAGISK("Magisk"),
    KERNELSU("KernelSU"),
    APATCH("APatch"),
    UNKNOWN("Root"),
}

enum class ShizukuState { NOT_INSTALLED, NOT_RUNNING, NOT_GRANTED, READY }

data class EnvironmentStatus(
    val mode: WorkingMode = WorkingMode.BASIC,
    val shizuku: ShizukuState = ShizukuState.NOT_INSTALLED,
    /** UID the Shizuku server runs as; 0 when it was started with root. */
    val shizukuUid: Int? = null,
    val rootGranted: Boolean = false,
    val rootProvider: RootProvider? = null,
    val hasSecureSettings: Boolean = false,
    val bootModuleActive: Boolean = false,
    /** The LSPosed manager side of the module is connected. */
    val lsposedConnected: Boolean = false,
    /** The hook reported from inside system_server during this boot. */
    val systemHookLoaded: Boolean = false,
) {
    val capabilities: Set<Capability> = buildSet {
        add(Capability.APP)
        if (hasSecureSettings) add(Capability.SECURE_SETTINGS)
        val shizukuReady = shizuku == ShizukuState.READY
        when (mode) {
            WorkingMode.BASIC -> Unit
            // A root-started Shizuku is still treated as shell here: the user did not choose root mode.
            WorkingMode.SHIZUKU -> if (shizukuReady) add(Capability.SHELL)
            WorkingMode.ROOT -> if (rootGranted) {
                add(Capability.SHELL)
                add(Capability.ROOT)
                if (bootModuleActive) add(Capability.BOOT_MODULE)
            }
        }
        if (mode != WorkingMode.BASIC && lsposedConnected && systemHookLoaded) add(Capability.HOOK_SYSTEM)
    }
}
