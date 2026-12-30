// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Result of reading a [Cell]. */
sealed interface CellRead {
    /**
     * @param value raw state to restore later; null means "not set"
     * @param effective what the system acts on, when that differs from [value]
     */
    data class Known(val value: String?, val effective: String? = value) : CellRead
    data class Unknown(val reason: String) : CellRead
}

/**
 * One restorable piece of system state. A cell knows how to read, parse and write itself, so snapshots can be
 * rolled back after a reboot without the feature that created them.
 */
@Serializable
sealed interface Cell {
    val id: String

    /** The system moves this value by itself, so a drift is not a user edit. */
    val volatile: Boolean get() = false

    /** The system manages this value itself once nobody touches it, and writing the old one back would pin it. */
    val leftToSystem: Boolean get() = false

    /** The system drops this value from time to time, so even one that is already right has to be looked after. */
    val droppedBySystem: Boolean get() = false

    /** Writing it makes the system change other values a moment later. */
    val hasSideEffects: Boolean get() = false

    fun satisfies(read: CellRead.Known, target: String?): Boolean = read.effective == target || read.value == target
}

/** A cell backed by shell commands. */
@Serializable
sealed interface CommandCell : Cell {
    fun readCommand(): Command
    fun parse(result: CommandResult): CellRead
    fun writeCommand(value: String?): Command

    /** What has to run right after [writeCommand] for the change to be complete. Its failure does not undo the change. */
    fun followUp(value: String?): Command? = null

    /** Another way to ask, for Android versions that do not know [readCommand]. */
    fun fallbackReadCommand(): Command? = null
}

suspend fun CommandCell.readWith(run: suspend (Command) -> CommandResult): CellRead {
    val first = parse(run(readCommand()))
    val fallback = fallbackReadCommand()
    return if (first is CellRead.Unknown && fallback != null) parse(run(fallback)) else first
}

private fun requirePackage(pkg: String) = require(Identifiers.isPackage(pkg)) { "invalid package name" }

private fun failed(result: CommandResult) =
    CellRead.Unknown("exit ${result.exitCode}: ${(result.stderr.ifBlank { result.stdout }).trim().take(200)}")

@Serializable
enum class SettingsNamespace(val cli: String) { GLOBAL("global"), SECURE("secure"), SYSTEM("system") }

@Serializable
@SerialName("setting")
data class SettingCell(
    val namespace: SettingsNamespace,
    val key: String,
    val user: Int = 0,
) : CommandCell {
    init { require(KEY.matches(key)) { "invalid settings key" } }

    override val id get() = "setting/$user/${namespace.cli}/$key"
    private fun base(verb: String) = listOf("settings", "--user", user.toString(), verb, namespace.cli, key)
    override fun readCommand() = Command(base("get"))
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        val value = result.stdout.trimEnd('\n', '\r')
        return CellRead.Known(value.takeUnless { it == "null" })
    }
    override fun writeCommand(value: String?) =
        if (value == null) Command(base("delete")) else Command(base("put") + value)

    private companion object { val KEY = Regex("[A-Za-z0-9_.:-]+") }
}

/** Battery optimisation exemption. Values: "1" for a user entry, null for none. */
@Serializable
@SerialName("doze")
data class DozeWhitelistCell(val pkg: String) : CommandCell {
    init { requirePackage(pkg) }

    override val id get() = "doze/$pkg"
    override fun readCommand() = Command("cmd", "deviceidle", "whitelist")
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        val kinds = result.stdout.lineSequence().map { it.trim().split(',') }
            .filter { it.size >= 2 && it[1] == pkg }.map { it[0] }.toSet()
        val user = if ("user" in kinds) "1" else null
        // "system-excidle" only covers app standby, so it does not count as a full exemption.
        return CellRead.Known(user, if (user != null || "system" in kinds) "1" else null)
    }
    override fun writeCommand(value: String?) =
        Command("cmd", "deviceidle", "whitelist", (if (value == "1") "+" else "-") + pkg)
}

@Serializable
@SerialName("appop")
data class AppOpCell(
    val pkg: String,
    val op: String,
    val user: Int = 0,
    /** Android's own switches store some modes for the whole uid, and those win over what is stored for the package. */
    val wholeUid: Boolean = false,
) : CommandCell {
    init {
        requirePackage(pkg)
        require(OP.matches(op)) { "invalid op" }
    }

    override val id get() = "appop/$user/$pkg/$op" + if (wholeUid) "/uid" else ""
    override fun readCommand() = Command("cmd", "appops", "get", "--user", user.toString(), pkg, op)
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess || result.stdout.startsWith("Error")) return failed(result)
        val lines = result.stdout.lines().map { it.trim() }
        val fallback = lines.firstNotNullOfOrNull { DEFAULT_MODE.find(it)?.groupValues?.get(1) }
        val uid = lines.firstNotNullOfOrNull { l -> UID_MODE.find(l)?.takeIf { sameOp(it.groupValues[1]) }?.groupValues?.get(2) }
        val own = lines.firstNotNullOfOrNull { l -> PKG_MODE.find(l)?.takeIf { sameOp(it.groupValues[1]) }?.groupValues?.get(2) }
        return when {
            wholeUid && (uid ?: fallback) != null -> CellRead.Known(uid ?: fallback, uid ?: own ?: fallback)
            own != null -> CellRead.Known(own, uid ?: own)
            // Writing "default" would not undo anything: it is a mode of its own, which counts as "not allowed" for
            // background limits. The mode Android falls back to is what has to be put back.
            uid != null -> CellRead.Known(fallback ?: "default", uid)
            fallback != null -> CellRead.Known(fallback)
            lines.any { it == "No operations." } -> CellRead.Known("default")
            else -> CellRead.Unknown("unrecognised appops output")
        }
    }
    override fun writeCommand(value: String?): Command {
        val target = if (wholeUid) arrayOf("--uid", pkg) else arrayOf(pkg)
        return Command("cmd", "appops", "set", "--user", user.toString(), *target, op, value ?: "default")
    }

    /** Brand specific ops only have a number and are printed like `MIUIOP(10008)`. */
    private fun sameOp(printed: String) = printed == op || op.toIntOrNull() != null && printed.endsWith("($op)")

    /** "default" as a stored value never means the target is met; only the effective mode does. */
    override fun satisfies(read: CellRead.Known, target: String?) = when (target) {
        null, "default" -> read.value == "default"
        else -> read.effective == target
    }

    private companion object {
        val OP = Regex("[A-Za-z0-9_:.]+")
        // Modes only a brand knows are printed as `mode=5`; the number is what has to be written back.
        val DEFAULT_MODE = Regex("^Default mode: (?:mode=)?(\\w+)")
        val UID_MODE = Regex("^Uid mode: ([A-Z0-9_]+(?:\\(\\d+\\))?): (?:mode=)?(\\w+)")
        val PKG_MODE = Regex("^([A-Z0-9_]+(?:\\(\\d+\\))?): (?:mode=)?(\\w+)")
    }
}

@Serializable
@SerialName("bucket")
data class StandbyBucketCell(val pkg: String, val user: Int = 0) : CommandCell {
    init { requirePackage(pkg) }

    override val id get() = "bucket/$user/$pkg"
    override val volatile get() = true

    /** A bucket set from outside counts as the user's wish and stays until the app is opened. */
    override val leftToSystem get() = true

    /** Opening the app hands the bucket back to the system, which then moves between these three. */
    override fun satisfies(read: CellRead.Known, target: String?) =
        read.effective == target || target == "active" && read.effective in setOf("working_set", "frequent")

    override fun readCommand() = Command("am", "get-standby-bucket", "--user", user.toString(), pkg)
    override fun parse(result: CommandResult): CellRead {
        val code = result.stdout.trim().toIntOrNull() ?: return failed(result)
        val name = when {
            code <= 5 -> "exempted"
            code <= 10 -> "active"
            code <= 20 -> "working_set"
            code <= 30 -> "frequent"
            code <= 40 -> "rare"
            else -> "restricted"
        }
        return CellRead.Known(name, if (name == "exempted") "active" else name)
    }
    override fun writeCommand(value: String?) = Command(
        "am", "set-standby-bucket", "--user", user.toString(), pkg,
        value.takeUnless { it == null || it == "exempted" } ?: "active",
    )
}

/** Values: "enabled" or "disabled". Data is always kept; nothing is uninstalled. */
@Serializable
@SerialName("package")
data class PackageStateCell(val pkg: String, val user: Int = 0) : CommandCell {
    init { requirePackage(pkg) }

    override val id get() = "package/$user/$pkg"
    override fun readCommand() = Command("pm", "list", "packages", "-d", "--user", user.toString(), pkg)
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        val disabled = result.stdout.lineSequence().any { it.trim() == "package:$pkg" }
        return CellRead.Known(if (disabled) "disabled" else "enabled")
    }
    override fun writeCommand(value: String?) = Command(
        "pm", if (value == "disabled") "disable-user" else "enable", "--user", user.toString(), pkg,
    )
}

/**
 * Greys an app out and keeps it from being opened, for systems that refuse to disable their own apps.
 * Values: "1" or null. Data is kept.
 */
@Serializable
@SerialName("suspended")
data class PackageSuspendCell(val pkg: String, val user: Int = 0) : CommandCell {
    init { requirePackage(pkg) }

    override val id get() = "suspended/$user/$pkg"
    override fun readCommand() = Command("dumpsys", "package", pkg)
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        val state = Regex("^\\s*User $user: .*\\bsuspended=(true|false)", RegexOption.MULTILINE).find(result.stdout)?.groupValues?.get(1)
            ?: return CellRead.Unknown("not installed")
        return CellRead.Known("1".takeIf { state == "true" })
    }
    override fun writeCommand(value: String?) =
        Command("pm", if (value == "1") "suspend" else "unsuspend", "--user", user.toString(), pkg)

    /** What already runs goes on otherwise. An app without an icon would stay stopped for good, so undoing ends that too. */
    override fun followUp(value: String?) =
        if (value == "1") Command("am", "force-stop", "--user", user.toString(), pkg)
        else Command("cmd", "package", "unstop", "--user", user.toString(), pkg)
}

@Serializable
@SerialName("density")
data object DensityCell : CommandCell {
    override val id get() = "density"
    override fun readCommand() = Command("wm", "density")
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        val physical = Regex("Physical density: (\\d+)").find(result.stdout)?.groupValues?.get(1)
        val override = Regex("Override density: (\\d+)").find(result.stdout)?.groupValues?.get(1)
        if (physical == null && override == null) return CellRead.Unknown("unrecognised wm output")
        return CellRead.Known(override, override ?: physical)
    }
    override fun writeCommand(value: String?): Command {
        if (value == null) return Command("wm", "density", "reset")
        require(value.toIntOrNull() in 72..1200) { "density out of range" }
        return Command("wm", "density", value)
    }
}

@Serializable
@SerialName("role")
data class RoleCell(val role: String, val user: Int = 0) : CommandCell {
    init { requirePackage(role) }

    override val id get() = "role/$user/$role"
    override val hasSideEffects get() = true
    override fun readCommand() = Command("cmd", "role", "get-role-holders", "--user", user.toString(), role)

    /** The command above is missing up to Android 13. */
    override fun fallbackReadCommand() = Command("dumpsys", "role")

    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        // Titled "ROLE MANAGER STATE" up to Android 11 and "ROLE STATE" after that.
        if ("(dumpsys role)" in result.stdout) return parseDump(result.stdout)
        val holder = result.stdout.trim().split('\n', ';').map { it.trim() }.firstOrNull { it.isNotEmpty() }
        if (holder != null && !Identifiers.isPackage(holder)) return CellRead.Unknown("unrecognised role output")
        return CellRead.Known(holder)
    }

    private fun parseDump(text: String): CellRead {
        var currentUser = ""
        var currentRole = ""
        var found = false
        text.lineSequence().map { it.trim() }.forEach { line ->
            when (line.substringBefore('=')) {
                "user_id" -> currentUser = line.substringAfter('=')
                "name" -> {
                    currentRole = line.substringAfter('=')
                    if (currentUser == user.toString() && currentRole == role) found = true
                }
                "holders" -> if (currentUser == user.toString() && currentRole == role) {
                    val holder = line.substringAfter('=').trim('[', ']').substringBefore(',').trim()
                    return if (Identifiers.isPackage(holder)) CellRead.Known(holder) else CellRead.Unknown("unrecognised role output")
                }
            }
        }
        return if (found) CellRead.Known(null) else CellRead.Unknown("role is not listed")
    }
    override fun writeCommand(value: String?): Command {
        val u = user.toString()
        if (value == null) return Command("cmd", "role", "clear-role-holders", "--user", u, role)
        requirePackage(value)
        return Command("cmd", "role", "add-role-holder", "--user", u, role, value)
    }
}

/** Values: "1" enabled, null hidden. */
@Serializable
@SerialName("ime_enabled")
data class ImeEnabledCell(val imeId: String) : CommandCell {
    init { require(Identifiers.isComponent(imeId)) { "invalid ime id" } }

    override val id get() = "ime/$imeId"
    override fun readCommand() = Command("ime", "list", "-s")
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        return CellRead.Known(if (result.stdout.lineSequence().any { it.trim() == imeId }) "1" else null)
    }
    override fun writeCommand(value: String?) = Command("ime", if (value == "1") "enable" else "disable", imeId)
}

@Serializable
@SerialName("default_ime")
data object DefaultImeCell : CommandCell {
    override val id get() = "default_ime"
    override fun readCommand() = Command("settings", "--user", "0", "get", "secure", "default_input_method")
    override fun parse(result: CommandResult): CellRead =
        if (!result.isSuccess) failed(result) else CellRead.Known(result.stdout.trim().takeUnless { it == "null" || it.isEmpty() })
    override fun writeCommand(value: String?): Command {
        requireNotNull(value) { "there must always be a default keyboard" }
        require(Identifiers.isComponent(value)) { "invalid ime id" }
        return Command("ime", "set", value)
    }
}

/** Android 13+. Value is a comma separated BCP-47 list, null follows the system. */
@Serializable
@SerialName("app_locale")
data class AppLocaleCell(val pkg: String, val user: Int = 0) : CommandCell {
    init { requirePackage(pkg) }

    override val id get() = "locale/$user/$pkg"
    override fun readCommand() = Command("cmd", "locale", "get-app-locales", pkg, "--user", user.toString())
    override fun parse(result: CommandResult): CellRead {
        val list = Regex("are \\[(.*)]").find(result.stdout)?.groupValues?.get(1) ?: return failed(result)
        return CellRead.Known(list.replace(" ", "").ifEmpty { null })
    }
    override fun writeCommand(value: String?): Command {
        val base = listOf("cmd", "locale", "set-app-locales", pkg, "--user", user.toString())
        if (value == null) return Command(base)
        require(LOCALES.matches(value)) { "invalid locale list" }
        return Command(base + listOf("--locales", value))
    }

    private companion object { val LOCALES = Regex("[A-Za-z0-9]+(-[A-Za-z0-9]+)*(,[A-Za-z0-9]+(-[A-Za-z0-9]+)*)*") }
}

/**
 * One entry of a comma separated list that the system also writes. Handled entry by entry so that nobody else's
 * entries are ever touched. Values: "1" or null.
 */
@Serializable
@SerialName("list_item")
data class SettingListItemCell(val list: SettingCell, val item: String) : Cell {
    init { requirePackage(item) }

    override val id get() = "${list.id}[$item]"

    /** The system rebuilds these lists on its own. */
    override val volatile get() = true
    override val droppedBySystem get() = true
}

/** An app on one of the lists the LSPosed side reads. Values: "1" or null. */
@Serializable
@SerialName("hook_app")
data class HookAppCell(val list: HookList, val pkg: String) : Cell {
    init { requirePackage(pkg) }

    override val id get() = "hook/$list/$pkg"
}

@Serializable
enum class HookList { PUSH, STEALTH, STEALTH_ACCESSIBILITY }

/** A switch the LSPosed side reads. Values: "1" or null. */
@Serializable
@SerialName("hook")
data class HookFlagCell(val flag: String) : Cell {
    override val id get() = "hook/$flag"

    /** The system process loads the hook a moment later, and what follows may rely on it. */
    override val hasSideEffects get() = true
}

/** A component inside the Dejima root module. Values: "1" or null. */
@Serializable
@SerialName("module")
data class ModuleComponentCell(val component: String) : Cell {
    override val id get() = "module/$component"
}

/** Something Dejima itself keeps running, such as the foreground monitor. Values: "1" or null. */
@Serializable
@SerialName("app_flag")
data class AppFlagCell(val flag: String) : Cell {
    override val id get() = "app/$flag"
}

/** What the background part does for an app while it is in use. */
@Serializable
enum class WatchList {
    DEVELOPER,
    ACCESSIBILITY,

    /** The brand's assistants that are replaced as soon as they start to listen. */
    ASSISTANT,

    /** What opens instead of them. Holds one app at most. */
    ASSISTANT_TARGET,

    /** What the power key opens. Holds one app at most, or [CIRCLE_TO_SEARCH]. */
    POWER_TARGET,

    /** May be started by a notification even after the system has stopped them. */
    WAKE;

    /** Says how something is done, which asks for nothing by itself. */
    val isTarget get() = this == ASSISTANT_TARGET || this == POWER_TARGET

    companion object {
        /** Stands where the name of an app does. */
        const val CIRCLE_TO_SEARCH = "circle.to.search"

        /** These can be shown as a panel over other apps without being the default assistant. */
        val PANEL_ASSISTANTS = setOf("com.openai.chatgpt", "com.anthropic.claude", "ai.x.grok")
    }
}

/** Dejima's own part among the services that the system asks for passkeys. Values: "1" or null. */
@Serializable
@SerialName("passkey_helper")
data object PasskeyHelperCell : Cell {
    /** Shared with the password managers of the user, whose entries are never touched. */
    val list = SettingCell(SettingsNamespace.SECURE, "credential_service")

    override val id get() = "${list.id}[dejima]"
}

/** An app the background part looks out for. Values: "1" or null. */
@Serializable
@SerialName("watch_app")
data class WatchAppCell(val list: WatchList, val pkg: String) : Cell {
    init { requirePackage(pkg) }
    override val id get() = "watch/$list/$pkg"
}

/** Notification access for one listener service. Values: "1" or null. */
@Serializable
@SerialName("notification_listener")
data class NotificationListenerCell(val component: String) : CommandCell {
    init { require(Identifiers.isComponent(component)) { "invalid component" } }

    override val id get() = "listener/$component"
    override fun readCommand() = Command("settings", "--user", "0", "get", "secure", "enabled_notification_listeners")
    override fun parse(result: CommandResult): CellRead {
        if (!result.isSuccess) return failed(result)
        return CellRead.Known(if (result.stdout.trim().split(':').any { expand(it) == expand(component) }) "1" else null)
    }
    override fun writeCommand(value: String?) =
        Command("cmd", "notification", if (value == "1") "allow_listener" else "disallow_listener", component)

    /** `a.b/.C` and `a.b/a.b.C` name the same service. */
    private fun expand(name: String): String {
        val (pkg, cls) = name.split('/').takeIf { it.size == 2 } ?: return name
        return if (cls.startsWith(".")) "$pkg/$pkg$cls" else name
    }
}

data class Change(val cell: Cell, val target: String?)
