package com.arkhins.akashic.android.passkey

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.provider.AuthenticationAction
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import com.arkhins.akashic.android.AkashicApplication
import com.arkhins.akashic.passkey.WebAuthn
import com.arkhins.akashic.vault.LoginItem

/**
 * Akashic as the device's passkey manager (Android 14 and later): Android asks it for the passkeys
 * a site or an app can sign in with, and hands it new passkeys to keep. The keys live in the vault,
 * so nothing is offered while it is locked: only a line to unlock it.
 */
@RequiresApi(34)
class PasskeyService : CredentialProviderService() {

    private val app get() = application as AkashicApplication

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>,
    ) {
        if (request !is BeginCreatePublicKeyCredentialRequest || !app.state.vault.exists) {
            callback.onResult(BeginCreateCredentialResponse.Builder().build()); return
        }
        val intent = Intent(this, PasskeyActivity::class.java).putExtra(PasskeyActivity.EXTRA_MODE, PasskeyActivity.MODE_CREATE)
        val entry = CreateEntry.Builder("Akashic Vault", pending(this, intent, 1))
            .setDescription("Keep this passkey in Akashic, synced like your passwords")
            .build()
        callback.onResult(BeginCreateCredentialResponse.Builder().addCreateEntry(entry).build())
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>,
    ) {
        val asks = request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>()
        if (asks.isEmpty() || !app.state.vault.exists) { callback.onResult(BeginGetCredentialResponse.Builder().build()); return }
        app.state.lockIfAway()
        if (!app.state.vault.unlocked.value) {
            // Locked: one line to open Akashic; its passkeys are listed once it is open.
            val intent = Intent(this, PasskeyActivity::class.java).putExtra(PasskeyActivity.EXTRA_MODE, PasskeyActivity.MODE_UNLOCK)
            callback.onResult(
                BeginGetCredentialResponse.Builder()
                    .addAuthenticationAction(AuthenticationAction.Builder("Akashic Vault", pending(this, intent, 2)).build())
                    .build()
            )
            return
        }
        runCatching { callback.onResult(entries(this, app.state.vault.logins.value, request)) }
            .onFailure { callback.onError(GetCredentialUnknownException(it.message)) }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>,
    ) {
        callback.onResult(null)
    }

    companion object {
        private var code = 100

        fun pending(context: Context, intent: Intent, requestCode: Int): PendingIntent {
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            return PendingIntent.getActivity(context, requestCode, intent, flags)
        }

        /** One line per passkey the request may use, each opening Akashic to sign with it. */
        fun entries(context: Context, logins: List<LoginItem>, request: BeginGetCredentialRequest): BeginGetCredentialResponse {
            val b = BeginGetCredentialResponse.Builder()
            request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>().forEach { option ->
                val ask = WebAuthn.readGet(option.requestJson)
                logins.forEach { l ->
                    WebAuthn.usable(l.passkeys, ask.rpId, ask.allow).forEach { pk ->
                        val intent = Intent(context, PasskeyActivity::class.java)
                            .putExtra(PasskeyActivity.EXTRA_MODE, PasskeyActivity.MODE_GET)
                            .putExtra(PasskeyActivity.EXTRA_LOGIN, l.id)
                            .putExtra(PasskeyActivity.EXTRA_CREDENTIAL, pk.credentialId)
                        b.addCredentialEntry(
                            PublicKeyCredentialEntry.Builder(context, pk.userName.ifBlank { l.username.ifBlank { pk.rpId } }, pending(context, intent, ++code), option)
                                .setDisplayName(pk.displayName.ifBlank { pk.rpId })
                                .build()
                        )
                    }
                }
            }
            return b.build()
        }
    }
}
