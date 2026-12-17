package com.arkhins.akashic.android.passkey

import android.content.Intent
import android.content.pm.SigningInfo
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.provider.CallingAppInfo
import androidx.credentials.provider.PendingIntentHandler
import androidx.fragment.app.FragmentActivity
import com.arkhins.akashic.BuildConfig
import com.arkhins.akashic.R
import com.arkhins.akashic.android.AkashicApplication
import com.arkhins.akashic.android.autofill.Fill
import com.arkhins.akashic.autofill.Autofill
import com.arkhins.akashic.passkey.WebAuthn
import com.arkhins.akashic.platform.ActivityHost
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.screens.PasskeyGate
import com.arkhins.akashic.vault.LoginItem

/**
 * Akashic over a site or an app for a passkey: unlocks the vault when it is locked, then makes the
 * passkey, signs in with one, or lists them, and closes. It shows nothing else of the vault.
 */
@RequiresApi(34)
class PasskeyActivity : FragmentActivity(), ActivityHost {

    private val app get() = application as AkashicApplication
    private var before: ActivityHost? = null
    override val activity: FragmentActivity get() = this

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (BuildConfig.BLOCK_SCREENSHOTS) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        before = app.platform.host
        app.platform.host = this
        setContent {
            PasskeyGate(app.state, onOpen = { runCatching { open() }.onFailure { failed(it.message ?: "Something in the request couldn't be read") } }, onClose = { cancel() })
        }
    }

    /** The vault is open: do what this screen was opened for. */
    private fun open() {
        when (intent.getStringExtra(EXTRA_MODE)) {
            MODE_CREATE -> create()
            MODE_GET -> get()
            MODE_UNLOCK -> list()
            else -> cancel()
        }
    }

    private fun create() {
        val request = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent) ?: return cancel()
        val ask = request.callingRequest as? CreatePublicKeyCredentialRequest ?: return cancel()
        val site = WebAuthn.readCreate(ask.requestJson)
        val (hash, data) = clientData(request.callingAppInfo, ask.clientDataHash, "webauthn.create", site.challenge)
        val vault = app.state.vault
        val all = vault.logins.value.flatMap { it.passkeys }
        if (WebAuthn.excluded(all, site.rpId, site.exclude)) {
            val result = Intent()
            PendingIntentHandler.setCreateCredentialException(result, CreatePublicKeyCredentialDomException(InvalidStateError(), "This account's passkey is already in Akashic"))
            setResult(RESULT_OK, result); finish(); return
        }
        val made = WebAuthn.create(site, hash, data, nowMillis())
        // Kept with the login of the same account on the site, or as a new login of its own.
        val same = vault.logins.value.firstOrNull { l ->
            Autofill.hostOf(l.url).let { h -> h.equals(site.rpId, true) || h.endsWith(".${site.rpId}", true) } &&
                l.username.trim().equals(site.userName.trim(), true) && site.userName.isNotBlank()
        }
        val login = same?.copy(passkeys = same.passkeys + made.passkey, passkey = true)
            ?: LoginItem(name = site.rpName.takeIf { !it.equals(site.rpId, true) }.orEmpty(), url = "https://${site.rpId}", username = site.userName, passkeys = listOf(made.passkey), passkey = true)
        vault.saveLogin(login)
        val result = Intent()
        PendingIntentHandler.setCreateCredentialResponse(result, CreatePublicKeyCredentialResponse(made.responseJson))
        setResult(RESULT_OK, result)
        Fill.say(this, "Passkey saved to Akashic\n" + listOf(site.rpId, site.userName).filter { it.isNotBlank() }.joinToString(" · "), long = true)
        finish()
    }

    private fun get() {
        val request = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent) ?: return cancel()
        val option = request.credentialOptions.filterIsInstance<GetPublicKeyCredentialOption>().firstOrNull() ?: return cancel()
        val login = app.state.vault.logins.value.firstOrNull { it.id == intent.getStringExtra(EXTRA_LOGIN) }
        val pk = login?.passkeys?.firstOrNull { it.credentialId == intent.getStringExtra(EXTRA_CREDENTIAL) }
        if (pk == null) { failed("That passkey is no longer in Akashic"); return }
        val site = WebAuthn.readGet(option.requestJson)
        if (!site.rpId.equals(pk.rpId, true)) { failed("That passkey is for another site"); return }
        val (hash, data) = clientData(request.callingAppInfo, option.clientDataHash, "webauthn.get", site.challenge)
        val result = Intent()
        PendingIntentHandler.setGetCredentialResponse(result, GetCredentialResponse(PublicKeyCredential(WebAuthn.assert(pk, hash, data))))
        setResult(RESULT_OK, result)
        finish()
    }

    /** Opened from the "unlock" line: now the vault is open, the passkeys this request may use. */
    private fun list() {
        val request = PendingIntentHandler.retrieveBeginGetCredentialRequest(intent) ?: return cancel()
        val result = Intent()
        PendingIntentHandler.setBeginGetCredentialResponse(result, PasskeyService.entries(this, app.state.vault.logins.value, request))
        setResult(RESULT_OK, result)
        finish()
    }

    /**
     * The client data, two ways. A browser (on Google's list of browsers trusted to speak for a
     * site) built its own and sends only its hash. An app leaves it to Akashic, with the app's
     * own signature as the origin, so the site can check the app is really its own.
     */
    private fun clientData(caller: CallingAppInfo, browserHash: ByteArray?, type: String, challenge: String): Pair<ByteArray?, ByteArray?> {
        val webOrigin = runCatching { caller.getOrigin(privileged()) }.getOrNull()
        if (browserHash != null) {
            require(webOrigin != null) { "${caller.packageName} isn't a browser Akashic trusts to speak for a site" }
            return browserHash to null
        }
        val origin = webOrigin ?: WebAuthn.appOrigin(cert(caller.signingInfo))
        return null to WebAuthn.clientData(type, challenge, origin, caller.packageName.takeIf { webOrigin == null })
    }

    private fun cert(info: SigningInfo): ByteArray {
        val signers = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
        return signers.first().toByteArray()
    }

    /** Google's list of browsers that may ask for a site's passkeys, kept in the app. */
    private fun privileged(): String = resources.openRawResource(R.raw.privileged_browsers).bufferedReader().use { it.readText() }

    private fun failed(why: String) {
        val result = Intent()
        when (intent.getStringExtra(EXTRA_MODE)) {
            MODE_CREATE -> PendingIntentHandler.setCreateCredentialException(result, CreateCredentialUnknownException(why))
            else -> PendingIntentHandler.setGetCredentialException(result, GetCredentialUnknownException(why))
        }
        Fill.say(this, "Passkey: $why", long = true)
        setResult(RESULT_OK, result)
        finish()
    }

    private fun cancel() { setResult(RESULT_CANCELED); finish() }

    override fun onResume() {
        super.onResume()
        app.state.onForeground()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.state.onBackground()
    }

    override fun onDestroy() {
        if (app.platform.host === this) app.platform.host = before?.takeIf { !it.activity.isDestroyed }
        super.onDestroy()
    }

    override fun pickImage(onResult: (Uri?) -> Unit) = onResult(null)
    override fun openDocument(anyType: Boolean, onResult: (Uri?) -> Unit) = onResult(null)
    override fun createDocument(name: String, binary: Boolean, onResult: (Uri?) -> Unit) = onResult(null)
    override fun startIntentSender(sender: android.content.IntentSender, onResult: (Intent?) -> Unit) = onResult(null)
    override fun requestPermission(name: String, onResult: (Boolean) -> Unit) = onResult(false)

    companion object {
        const val EXTRA_MODE = "akashic.passkey.mode"
        const val EXTRA_LOGIN = "akashic.passkey.login"
        const val EXTRA_CREDENTIAL = "akashic.passkey.credential"
        const val MODE_CREATE = "create"
        const val MODE_GET = "get"
        const val MODE_UNLOCK = "unlock"
    }
}
