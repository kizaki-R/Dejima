package com.kizakiworks.dejima.features

import android.content.Context
import android.net.Uri
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Installs an APK without the brand's own installer, which often insists on scans, accounts or its own store. */
class ApkInstaller @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val executor: ModeAwareExecutor,
) {
    /** @return null on success, otherwise the reason Android gave */
    suspend fun install(uri: Uri, allowDowngrade: Boolean, asPlayStore: Boolean): String? {
        val file = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            ?: return "cannot open the file"
        return file.use {
            if (it.statSize <= 0) return "unknown file size"
            val argv = buildList {
                addAll(listOf("pm", "install", "-r"))
                if (allowDowngrade) add("-d")
                if (asPlayStore) addAll(listOf("-i", Google.PLAY))
                addAll(listOf("-S", it.statSize.toString()))
            }
            val result = executor.execWithInput(Command(argv, timeoutMs = 5 * 60_000), it)
            val text = (result.stdout + result.stderr).trim()
            if (result.isSuccess && "Success" in text) null else text.takeLast(300).ifEmpty { "exit ${result.exitCode}" }
        }
    }
}
