// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.api

/** How far Dejima may go. The user picks one of the last two; what the phone really allows is worked out from there. */
enum class WorkingMode {
    /** A copy in a work profile or second space, which can only look. */
    NONE,

    /** Shizuku, without root. */
    BASIC,

    /** Root and LSPosed. */
    FULL,
}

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

/** Whether the Wi-Fi of this phone may use the 6 GHz band, and where it is kept from doing so. */
enum class SixGhz {
    /** Not known to be closed in a way that can be changed. */
    NONE,
    OPEN,

    /** Closed by the settings file of the driver. */
    CONFIG,

    /** Closed inside the driver, in a build that is known. */
    DRIVER,

    /** The driver may be a known one, but only root can look. */
    NEEDS_ROOT,
}

data class EnvironmentStatus(
    val mode: WorkingMode = WorkingMode.NONE,
    val shizuku: ShizukuState = ShizukuState.NOT_INSTALLED,
    /** UID the Shizuku server runs as; 0 when it was started with root. */
    val shizukuUid: Int? = null,
    /** Null when nobody could say. */
    val usbDebugging: Boolean? = null,
    val rootGranted: Boolean = false,
    val rootProvider: RootProvider? = null,
    val hasSecureSettings: Boolean = false,
    val bootModuleActive: Boolean = false,
    /** It runs, but came with an earlier version of the app. */
    val bootModuleOld: Boolean = false,
    /** The LSPosed manager side of the module is connected. */
    val lsposedConnected: Boolean = false,
    /** The hook reported from inside system_server during this boot. */
    val systemHookLoaded: Boolean = false,
    val sixGhz: SixGhz = SixGhz.NONE,
) {
    /**
     * Without USB debugging, the part of Android that started Shizuku ends together with wireless debugging, which also
     * switches itself off when the phone leaves the Wi-Fi. It takes Shizuku with it. One that runs as root stays.
     */
    val shizukuEndsWithWireless: Boolean
        get() = mode == WorkingMode.BASIC && shizuku == ShizukuState.READY && shizukuUid != 0 && usbDebugging == false

    val capabilities: Set<Capability> = buildSet {
        add(Capability.APP)
        if (hasSecureSettings) add(Capability.SECURE_SETTINGS)
        val shizukuReady = shizuku == ShizukuState.READY
        val root = mode == WorkingMode.FULL && rootGranted
        // Until root is there, Shizuku covers what it can. One that was started with root still counts as shell.
        if (mode != WorkingMode.NONE && (root || shizukuReady)) add(Capability.SHELL)
        if (root) {
            add(Capability.ROOT)
            if (bootModuleActive) add(Capability.BOOT_MODULE)
        }
        if (mode == WorkingMode.FULL && lsposedConnected && systemHookLoaded) add(Capability.HOOK_SYSTEM)
    }
}
