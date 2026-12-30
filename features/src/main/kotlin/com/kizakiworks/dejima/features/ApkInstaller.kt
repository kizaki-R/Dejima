// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.features

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import androidx.core.content.IntentCompat
import com.kizakiworks.dejima.api.Command
import com.kizakiworks.dejima.privilege.ModeAwareExecutor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/** Passes on what Android wants to ask before it installs something. */
class InstallAnswerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, 0) != PackageInstaller.STATUS_PENDING_USER_ACTION) return
        val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
        runCatching { context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** Installs an APK without the brand's own installer, which often insists on scans, accounts or its own store. */
class ApkInstaller @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val executor: ModeAwareExecutor,
) {
    /** Without special access Android's own installer asks the user. */
    fun askAndroid(file: File) {
        val installer = context.packageManager.packageInstaller
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // The answer carries the question for the user, which only an app in the foreground may show.
            val answer = Intent(context, InstallAnswerReceiver::class.java)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, id, answer, flags).intentSender)
        }
    }

    /** Opens the file in the phone's own installer, the way a file manager does. */
    fun openInstaller(uri: Uri): Boolean = runCatching {
        @Suppress("DEPRECATION") // Unlike the general way to open a file, only installers answer to it.
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, "application/vnd.android.package-archive")
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.isSuccess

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

    companion object {
        /**
         * HyperOS has apps that come in through adb or Shizuku checked first, and turns them down when its switch for
         * that is off or its checker is missing. Its own installer still takes them, after asking the user.
         */
        fun mustAsk(error: String) = "INSTALL_FAILED_USER_RESTRICTED" in error
    }
}
