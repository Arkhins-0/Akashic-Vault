package com.arkhins.akashic.android.autofill

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.arkhins.akashic.BuildConfig

/**
 * The fingerprint check before a login is filled while the vault is locked. Nothing of its own
 * shows: only Android's fingerprint sheet, which also takes the phone's PIN. Once it passes, the
 * login comes from [LockedFill] and goes back to the box that asked; otherwise nothing is filled.
 */
class FingerprintFillActivity : FragmentActivity() {
    private var asked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.BLOCK_SCREENSHOTS) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        asked = savedInstanceState?.getBoolean(ASKED) == true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(ASKED, asked)
    }

    override fun onResume() {
        super.onResume()
        if (asked) return
        asked = true
        // Asked once the window is up: earlier, Android drops the prompt without showing it.
        window.decorView.post { ask() }
    }

    private fun ask() {
        // Android 10 can't pair a strong fingerprint with the PIN; a weak one with the PIN it can.
        val allowed = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_STRONG or DEVICE_CREDENTIAL else BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) { give(null); return }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = fill()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = give(null)
            // onAuthenticationFailed: a finger that didn't match; the sheet stays for another try.
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (title.isBlank()) "Fill in with Akashic" else "Fill in $title")
            .apply { intent.getStringExtra(EXTRA_LINE)?.takeIf { it.isNotBlank() }?.let { setSubtitle(it) } }
            .setAllowedAuthenticators(allowed)
            .build()
        prompt.authenticate(info)
    }

    @Suppress("DEPRECATION")
    private fun fill() {
        val id = intent.getStringExtra(EXTRA_LOGIN).orEmpty()
        val login = LockedFill.read(this)?.firstOrNull { it.id == id }
        if (login == null) { give(null); return }
        val user: AutofillId? = intent.getParcelableExtra(AutofillActivity.EXTRA_USER_BOX)
        val pass: AutofillId? = intent.getParcelableExtra(AutofillActivity.EXTRA_PASS_BOX)
        give(Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, Fill.chosen(this, user, pass, login)))
    }

    private fun give(result: Intent?) {
        if (isFinishing) return
        if (result == null) setResult(RESULT_CANCELED) else setResult(RESULT_OK, result)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_LOGIN = "akashic.fill.login"
        const val EXTRA_TITLE = "akashic.fill.title"
        const val EXTRA_LINE = "akashic.fill.line"
        private const val ASKED = "asked"
    }
}
