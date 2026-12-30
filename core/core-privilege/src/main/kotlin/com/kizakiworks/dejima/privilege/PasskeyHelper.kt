// Copyright (C) 2026 KizakiWorks (kizaki-R)
// SPDX-License-Identifier: GPL-3.0-only

package com.kizakiworks.dejima.privilege

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.provider.AuthenticationAction
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.PendingIntentHandler
import androidx.credentials.provider.ProviderClearCredentialStateRequest

/**
 * Mainland HyperOS picks passkeys in a window of its own. With a single passkey it goes for a fingerprint screen that it
 * does not have, and closes. It only does so while no service has anything to unlock, so this one always claims to.
 *
 * It holds no passkeys, and neither reads nor keeps what it is asked. Off in the manifest, so that nobody finds it among
 * the password managers of a phone that does not need it.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class PasskeyHelper : CredentialProviderService() {
    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>,
    ) {
        // The system adds the request to the intent, so it has to be mutable.
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, PasskeyHelperActivity::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        callback.onResult(BeginGetCredentialResponse(authenticationActions = listOf(AuthenticationAction(getString(R.string.passkey_helper), open))))
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>,
    ) = callback.onResult(BeginCreateCredentialResponse())

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>,
    ) = callback.onResult(null)
}

/** Opens when somebody picks the entry above, and says that there is nothing in it. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class PasskeyHelperActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_OK, Intent().also { PendingIntentHandler.setBeginGetCredentialResponse(it, BeginGetCredentialResponse()) })
        finish()
    }
}

/** Switches the service on and off. Kept apart, because older versions of Android cannot load the service itself. */
internal object PasskeyHelperSwitch {
    private const val CLASS = "com.kizakiworks.dejima.privilege.PasskeyHelper"

    private fun component(context: Context) = ComponentName(context.packageName, CLASS)

    fun name(context: Context): String = component(context).flattenToString()

    fun isOn(context: Context) =
        context.packageManager.getComponentEnabledSetting(component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun set(context: Context, on: Boolean) = context.packageManager.setComponentEnabledSetting(
        component(context),
        if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
        PackageManager.DONT_KILL_APP,
    )
}
