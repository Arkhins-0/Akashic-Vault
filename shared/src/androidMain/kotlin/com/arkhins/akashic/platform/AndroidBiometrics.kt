package com.arkhins.akashic.platform

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume

/**
 * Keeps a copy of the vault key encrypted by an AES key that lives in the Android Keystore and can
 * only be used right after a strong biometric check. Adding a new fingerprint invalidates that key,
 * so the user types the master password once and turns fingerprint unlock on again.
 */
class AndroidBiometrics(
    private val context: Context,
    private val activity: () -> FragmentActivity?,
) : Biometrics {

    private val prefs = context.getSharedPreferences("biometric_unlock", Context.MODE_PRIVATE)
    private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override fun canUse(): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    override fun isOn(): Boolean = prefs.contains(BLOB) && keyStore.containsAlias(ALIAS)

    override suspend fun turnOn(vaultKey: ByteArray): Boolean {
        val cipher = runCatching {
            keyStore.deleteEntry(ALIAS)
            Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, newKey()) }
        }.getOrNull() ?: return false
        val authed = prompt(cipher, "Turn on fingerprint unlock") ?: return false
        val sealed = runCatching { authed.doFinal(vaultKey) }.getOrNull() ?: return false
        prefs.edit()
            .putString(BLOB, Base64.encodeToString(sealed, Base64.NO_WRAP))
            .putString(IV, Base64.encodeToString(authed.iv, Base64.NO_WRAP))
            .apply()
        return true
    }

    override suspend fun unlock(): ByteArray? {
        if (!isOn()) return null
        val sealed = Base64.decode(prefs.getString(BLOB, null) ?: return null, Base64.NO_WRAP)
        val iv = Base64.decode(prefs.getString(IV, null) ?: return null, Base64.NO_WRAP)
        val cipher = try {
            val key = keyStore.getKey(ALIAS, null) as SecretKey
            Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            turnOff(); return null
        } catch (e: Exception) {
            return null
        }
        val authed = prompt(cipher, "Unlock Akashic Vault") ?: return null
        return runCatching { authed.doFinal(sealed) }.getOrNull()
    }

    override fun turnOff() {
        prefs.edit().clear().apply()
        runCatching { keyStore.deleteEntry(ALIAS) }
    }

    private fun newKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .apply {
                if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec); generateKey()
        }
    }

    private suspend fun prompt(cipher: Cipher, title: String): Cipher? = withContext(Dispatchers.Main) {
        val act = activity() ?: return@withContext null
        if (!awaitFront(act)) return@withContext null
        suspendCancellableCoroutine { cont ->
            val prompt = BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (cont.isActive) cont.resume(result.cryptoObject?.cipher)
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (cont.isActive) cont.resume(null)
                }
                // onAuthenticationFailed: a finger that didn't match; the prompt stays open for another try.
            })
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setNegativeButtonText("Use password")
                .setAllowedAuthenticators(BIOMETRIC_STRONG)
                .build()
            prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
            cont.invokeOnCancellation { prompt.cancelAuthentication() }
        }
    }

    /**
     * Waits until the app is really in front: resumed and past the phone's lock screen. A prompt
     * asked for earlier (the app still opening, or the phone just woken) is cancelled by the system
     * without showing. False when the screen closes first.
     */
    private suspend fun awaitFront(act: FragmentActivity): Boolean {
        val keyguard = act.getSystemService(KeyguardManager::class.java)
        while (true) {
            val lc = act.lifecycle
            if (lc.currentState == Lifecycle.State.DESTROYED) return false
            if (!lc.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                val resumed = suspendCancellableCoroutine { cont ->
                    val watch = object : LifecycleEventObserver {
                        override fun onStateChanged(source: androidx.lifecycle.LifecycleOwner, event: Lifecycle.Event) {
                            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_DESTROY) {
                                lc.removeObserver(this)
                                if (cont.isActive) cont.resume(event == Lifecycle.Event.ON_RESUME)
                            }
                        }
                    }
                    lc.addObserver(watch)
                    cont.invokeOnCancellation { act.runOnUiThread { lc.removeObserver(watch) } }
                }
                if (!resumed) return false
            }
            // A moment for the window to settle after the lock screen goes.
            delay(250)
            if (lc.currentState.isAtLeast(Lifecycle.State.RESUMED) && keyguard?.isKeyguardLocked != true) return true
        }
    }

    private companion object {
        const val ALIAS = "akashic_vault_biometric"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val BLOB = "blob"
        const val IV = "iv"
    }
}
