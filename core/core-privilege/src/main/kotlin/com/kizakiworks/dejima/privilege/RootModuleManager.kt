// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.ParcelFileDescriptor
import androidx.core.content.edit
import com.kizakiworks.dejima.api.CellRead
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.api.CommandResult
import com.kizakiworks.dejima.api.RootProvider
import com.kizakiworks.dejima.api.SixGhz
import com.kizakiworks.dejima.rootmodule.FeatureOverlay
import com.kizakiworks.dejima.rootmodule.GoogleConfig
import com.kizakiworks.dejima.rootmodule.ModuleLayout
import com.kizakiworks.dejima.rootmodule.ModulePackage
import com.kizakiworks.dejima.rootmodule.OverlayFile
import com.kizakiworks.dejima.rootmodule.WifiBand
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class ModuleState { NOT_INSTALLED, WAITING_FOR_REBOOT, ACTIVE, DISABLED, RESCUED }

data class RootModuleStatus(
    val provider: RootProvider,
    val state: ModuleState,
    val versionCode: Int?,
    /** What the start script did with each system file: mounted, stale, missing or failed. */
    val overlay: List<String>,
    val bootId: String = "",
) {
    /** A freshly installed module takes orders before its first start, which saves the user a second restart. */
    val active get() = state == ModuleState.ACTIVE || state == ModuleState.WAITING_FOR_REBOOT
    val outdated get() = versionCode != null && versionCode < ModuleLayout.VERSION_CODE
    /** An update that waits for the restart is fine. */
    val runsOldScripts get() = outdated && state == ModuleState.ACTIVE
    val staleOverlay get() = overlay.any { it.startsWith("stale ") }
}

@Singleton
class RootModuleManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val executor: ModeAwareExecutor,
) {
    private val _status = MutableStateFlow<RootModuleStatus?>(null)
    val status: StateFlow<RootModuleStatus?> = _status.asStateFlow()

    /** Scripts below are constants. Values only ever arrive as positional parameters, never as script text. */
    private fun script(text: String, vararg args: String, timeoutMs: Long = Command.DEFAULT_TIMEOUT_MS) =
        Command(listOf("sh", "-c", text, "dejima") + args, timeoutMs)

    suspend fun inspect(): RootModuleStatus? {
        val result = executor.exec(script(INSPECT, ModuleLayout.MODULE_DIR, ModuleLayout.PENDING_DIR, ModuleLayout.DATA_DIR))
        if (!result.isSuccess) return null
        val lines = result.stdout.lines()
        fun value(key: String) = lines.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.trim().orEmpty()
        val state = value("state")
        val bootId = value("boot")
        return RootModuleStatus(
            provider = when (value("provider")) {
                "ksu" -> RootProvider.KERNELSU
                "ap" -> RootProvider.APATCH
                "magisk" -> RootProvider.MAGISK
                else -> RootProvider.UNKNOWN
            },
            state = when {
                value("pending") == "1" -> ModuleState.WAITING_FOR_REBOOT
                value("installed") != "1" -> ModuleState.NOT_INSTALLED
                state == "rescued" -> ModuleState.RESCUED
                value("disabled") == "1" -> ModuleState.DISABLED
                bootId.isNotEmpty() && state == "active $bootId" -> ModuleState.ACTIVE
                else -> ModuleState.WAITING_FOR_REBOOT
            },
            versionCode = value("version").toIntOrNull(),
            overlay = lines.filter { it.startsWith("overlay=") }.map { it.substringAfter('=') },
            bootId = bootId,
        ).also { _status.value = it }
    }

    /** @return null on success, otherwise the installer's last words */
    suspend fun install(): String? = withContext(Dispatchers.IO) {
        val provider = (_status.value ?: inspect())?.provider ?: return@withContext "root is not available"
        val zip = File(context.cacheDir, "dejima-module.zip")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        zip.outputStream().use { ModulePackage.write(it, version) }
        val kind = when (provider) {
            RootProvider.KERNELSU -> "ksu"
            RootProvider.APATCH -> "ap"
            RootProvider.MAGISK -> "magisk"
            RootProvider.UNKNOWN -> return@withContext "unsupported root manager"
        }
        val result = executor.exec(script(INSTALL, kind, zip.path, timeoutMs = 60_000))
        zip.delete()
        // Some root managers keep the new module in an image that cannot be seen before the restart.
        // KernelSU also carries "disabled" over to the new version, which would undo what the user just asked for.
        if (result.isSuccess) executor.exec(script(REMEMBER, ModuleLayout.DATA_DIR, ModuleLayout.MODULE_DIR))
        inspect()
        if (result.isSuccess) null else failure(result)
    }

    suspend fun readComponent(component: String): CellRead {
        val result = executor.exec(Command("ls", ModuleLayout.flagPath(component)))
        return when {
            result.isSuccess -> CellRead.Known("1")
            result.exitCode == 1 && "No such file" in result.stderr -> CellRead.Known(null)
            else -> CellRead.Unknown(failure(result))
        }
    }

    suspend fun writeComponent(component: String, on: Boolean): String? {
        val path = ModuleLayout.flagPath(component)
        // Older scripts do not know it and would do nothing.
        if (on && component == ModuleLayout.SIX_GHZ && inspect()?.runsOldScripts == true) {
            return "update the Dejima root module first"
        }
        if (on) when (component) {
            ModuleLayout.CN_MARKER, ModuleLayout.GOOGLE_CONFIG, ModuleLayout.SIX_GHZ -> prepareOverlay(component)
            ModuleLayout.START_SHIZUKU -> pinShizuku()
            else -> null
        }?.let { return it }
        val result = if (on) executor.exec(script(ENABLE, path)) else executor.exec(Command("rm", "-f", path))
        return if (result.isSuccess) null else failure(result)
    }

    /**
     * After a system update the prepared files no longer match. New ones take effect on the next start. The log keeps
     * saying "stale" until then, so once per start is enough. Never switches on what the user has switched off.
     */
    suspend fun renewStaleOverlay() {
        val now = _status.value ?: return
        if (!now.staleOverlay || pins.getString(RENEWED, null) == now.bootId) return
        val renewed = listOf(ModuleLayout.CN_MARKER, ModuleLayout.GOOGLE_CONFIG, ModuleLayout.SIX_GHZ)
            .filter { readComponent(it) == CellRead.Known("1") }.map { prepareOverlay(it) == null }
        if (renewed.isEmpty()) return
        if (true in renewed) executor.exec(Command("touch", "${ModuleLayout.DATA_DIR}/pending"))
        pins.edit { putString(RENEWED, now.bootId) }
    }

    /** Builds filtered copies from this phone's own files, so they always fit the installed system. */
    private suspend fun prepareOverlay(component: String): String? {
        val files = when (component) {
            ModuleLayout.GOOGLE_CONFIG -> googleFiles()
            ModuleLayout.SIX_GHZ -> wifiFiles()
            else -> markerFiles()
        }
        val dir = ModuleLayout.overlayDir(component)
        // Files that are already covered by a copy no longer show what is missing, so their lines are carried over.
        val status = inspect() ?: return "root is not available"
        val mounted = status.overlay.filter { it.startsWith("mounted ") || it.startsWith("covered ") }.map { it.substringAfter(' ') }
        val old = executor.exec(Command("cat", "$dir/manifest")).takeIf { it.isSuccess }?.stdout.orEmpty()
        val manifest = FeatureOverlay.manifest(files, old, mounted.toSet())
        if (manifest.isEmpty()) return if (component == ModuleLayout.CN_MARKER) "no system file declares the marker" else "no suitable system file"
        executor.exec(Command("mkdir", "-p", dir)).let { if (!it.isSuccess) return failure(it) }
        files.filter { it.content.isNotEmpty() }.forEach { file -> writeFile("$dir/${file.contentHash}.xml", file.content)?.let { return it } }
        // The manifest goes last: without it the script ignores the copies.
        return writeFile("$dir/manifest", manifest)
    }

    private suspend fun markerFiles(): List<OverlayFile> {
        val found = executor.exec(script(FIND, *FeatureOverlay.ROOTS.toTypedArray(), timeoutMs = 60_000))
        return found.stdout.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().mapNotNull { path -> copyOf(path, FeatureOverlay::create) }
    }

    /** One file is enough. The smallest is the least likely to matter to anything else. */
    private suspend fun googleFiles(): List<OverlayFile> {
        val missing = GoogleConfig.missing(SystemConfigFiles.read())
        if (missing.isEmpty()) return emptyList()
        val listed = executor.exec(Command("ls", "-Sr", GoogleConfig.FOLDER)).stdout.lines().map { it.trim() }.filter { it.endsWith(".xml") }
        return listOfNotNull(
            listed.firstNotNullOfOrNull { name -> copyOf("${GoogleConfig.FOLDER}/$name") { path, text -> GoogleConfig.extend(path, text, missing) } },
        )
    }

    private var sixGhz: SixGhz? = null

    /** What the shell can see only changes with the system, so it is asked once. Root also sees what is open right now. */
    suspend fun sixGhz(root: Boolean): SixGhz {
        if (!root) sixGhz?.let { return it }
        return lookAtWifi()?.state?.also { if (!root) sixGhz = it } ?: SixGhz.NONE
    }

    private suspend fun lookAtWifi() = executor.exec(script(WifiBand.LOOK)).takeIf { it.isSuccess }?.let { WifiBand.read(it.stdout) }

    /** Empty while the band is open, which also covers a copy that is still in place from before the user switched it off. */
    private suspend fun wifiFiles(): List<OverlayFile> {
        val found = lookAtWifi() ?: return emptyList()
        if (found.state == SixGhz.CONFIG) return listOfNotNull(copyOf(found.config, WifiBand::openConfig))
        val driver = found.driver.takeIf { found.state == SixGhz.DRIVER } ?: return emptyList()
        val copy = "${ModuleLayout.overlayDir(ModuleLayout.SIX_GHZ)}/${driver.patched}.xml"
        val made = executor.exec(script(PATCH, found.driverFile, copy, driver.offset.toString(), driver.bytes, driver.patched))
        return if (made.isSuccess) listOf(OverlayFile(found.driverFile, driver.original, "", driver.patched)) else emptyList()
    }

    private suspend fun copyOf(path: String, create: (String, String) -> OverlayFile?): OverlayFile? {
        val text = executor.exec(Command("cat", path))
        val file = (if (text.isSuccess) create(path, text.stdout) else null) ?: return null
        // A file that is not proper UTF-8 changes on its way through the app and must not be replaced.
        val hash = executor.exec(Command("sha256sum", path)).stdout.substringBefore(' ').trim()
        return file.takeIf { it.originalHash == hash }
    }

    /**
     * The start script runs a program from the Shizuku app as root, so it only accepts the exact file that was there
     * when the user switched this on.
     */
    private suspend fun pinShizuku(): String? {
        val app = shizuku() ?: return "Shizuku is not installed"
        val hash = withContext(Dispatchers.IO) { FeatureOverlay.sha256(File(app.applicationInfo!!.sourceDir).readBytes()) }
        writeFile("${ModuleLayout.DATA_DIR}/shizuku.sha256", hash + "\n")?.let { return it }
        pins.edit(commit = true) { putString(PIN_SIGNER, signer(app)).putLong(PIN_TIME, app.lastUpdateTime) }
        return null
    }

    /** An update that Android accepted carries the same signature. */
    suspend fun trustUpdatedShizuku() {
        val app = shizuku() ?: return
        val known = pins.getString(PIN_SIGNER, null) ?: return
        if (app.lastUpdateTime != pins.getLong(PIN_TIME, 0) && signer(app) == known) pinShizuku()
    }

    private val pins = context.createDeviceProtectedStorageContext().getSharedPreferences("pins", Context.MODE_PRIVATE)

    private fun shizuku(): PackageInfo? = runCatching {
        context.packageManager.getPackageInfo(ShizukuConnection.MANAGER_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
    }.getOrNull()

    private fun signer(app: PackageInfo) =
        app.signingInfo?.apkContentsSigners?.joinToString(",") { FeatureOverlay.sha256(it.toByteArray()) }.orEmpty()

    private val writing = Mutex()

    private suspend fun writeFile(path: String, text: String): String? = writing.withLock {
        val source = withContext(Dispatchers.IO) { File.createTempFile("overlay", null, context.cacheDir).apply { writeText(text) } }
        try {
            val input = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
            // Never into the file itself: it may be mounted over a system file at this moment.
            val result = input.use { executor.execWithInput(Command("dd", "of=$path.new"), it) }
            val move = if (result.isSuccess) executor.exec(Command("mv", "-f", "$path.new", path)) else result
            if (move.isSuccess) null else failure(move)
        } finally {
            source.delete()
        }
    }

    private fun failure(r: CommandResult) = r.stderr.ifBlank { r.stdout }.trim().takeLast(300).ifEmpty { "exit ${r.exitCode}" }

    private companion object {
        val INSPECT = """
            [ -d "${'$'}1" ] && echo installed=1
            [ -d "${'$'}2" ] && echo pending=1
            [ "${'$'}(cat "${'$'}3/installed" 2>/dev/null)" = "${'$'}(cat /proc/sys/kernel/random/boot_id)" ] && echo pending=1
            [ -f "${'$'}1/disable" ] && echo disabled=1
            echo "version=${'$'}(sed -n 's/^versionCode=//p' "${'$'}1/module.prop" 2>/dev/null)"
            echo "state=${'$'}(cat "${'$'}3/state" 2>/dev/null)"
            echo "boot=${'$'}(cat /proc/sys/kernel/random/boot_id)"
            # Folders may be left over from another root manager, so the program itself has to answer.
            # Magisk goes first, because it asks its running daemon; the others also answer when they are not in use.
            if magisk -V >/dev/null 2>&1; then echo provider=magisk
            elif /data/adb/ksud -V >/dev/null 2>&1; then echo provider=ksu
            elif /data/adb/apd -V >/dev/null 2>&1; then echo provider=ap
            elif [ -x /data/adb/magisk/magiskpolicy ]; then echo provider=magisk
            fi
            [ -f "${'$'}3/overlay.log" ] && sed 's/^/overlay=/' "${'$'}3/overlay.log"
            exit 0
        """.trimIndent()

        val INSTALL = """
            case "${'$'}1" in
              ksu)
                /data/adb/ksud module install "${'$'}2" || exit
                # KernelSU does this at the next start, but tools that only imitate one run just what is already in place.
                NEW=/data/adb/modules_update/dejima
                NOW=/data/adb/modules/dejima
                if [ -f "${'$'}NEW/module.prop" ] && [ "${'$'}(stat -c %d "${'$'}NEW")" = "${'$'}(stat -c %d /data/adb/modules)" ]; then
                  rm -rf "${'$'}NOW" && mv "${'$'}NEW" "${'$'}NOW"
                fi
                exit 0 ;;
              ap) exec /data/adb/apd module install "${'$'}2" ;;
              magisk)
                for M in "${'$'}(command -v magisk)" /debug_ramdisk/magisk /sbin/magisk /data/adb/magisk/magisk /data/adb/magisk/magisk64; do
                  [ -x "${'$'}M" ] && exec "${'$'}M" --install-module "${'$'}2"
                done ;;
            esac
            echo "installer not found" >&2
            exit 1
        """.trimIndent()

        // Links such as /system/product are not followed, so every file shows up under its real path only.
        val FIND = """
            for D in "${'$'}@"; do
              [ -L "${'$'}D" ] || [ ! -d "${'$'}D" ] || find "${'$'}D" -type f -name '*.xml' 2>/dev/null
            done | xargs grep -lF -e cn.google.services -e com.google.android.feature.services_updater 2>/dev/null
            exit 0
        """.trimIndent()

        // Counts only when the result is, byte for byte, the driver that was tried.
        val PATCH = """
            mkdir -p "${'$'}{2%/*}" && cp "${'$'}1" "${'$'}2.new" || exit
            printf "${'$'}4" | dd of="${'$'}2.new" bs=1 seek="${'$'}3" conv=notrunc 2>/dev/null
            if [ "${'$'}(sha256sum "${'$'}2.new" | cut -d ' ' -f 1)" = "${'$'}5" ]; then exec mv -f "${'$'}2.new" "${'$'}2"; fi
            rm -f "${'$'}2.new"
            exit 1
        """.trimIndent()

        const val REMEMBER = "rm -f \"\$2/disable\"; mkdir -p \"\$1\" && touch \"\$1/pending\" && cat /proc/sys/kernel/random/boot_id > \"\$1/installed\""
        const val RENEWED = "overlay_renewed"
        const val PIN_SIGNER = "shizuku_signer"
        const val PIN_TIME = "shizuku_time"
        const val ENABLE = "mkdir -p \"\${1%/*}\" && touch \"\$1\" \"\${1%/on/*}/pending\""
    }
}
