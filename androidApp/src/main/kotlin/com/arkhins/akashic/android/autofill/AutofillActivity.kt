package com.arkhins.akashic.android.autofill

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.arkhins.akashic.BuildConfig
import com.arkhins.akashic.android.AkashicApplication
import com.arkhins.akashic.autofill.Autofill
import com.arkhins.akashic.autofill.SaveDraft
import com.arkhins.akashic.platform.ActivityHost
import com.arkhins.akashic.ui.screens.FillScreen
import com.arkhins.akashic.vault.LoginItem

/**
 * Akashic over another app, for the two moments autofill needs it on screen: to unlock the vault
 * and choose a login to fill, or to unlock it so a sign-in the user agreed to save can be written.
 * It shows nothing else of the vault, and closes itself once that is done.
 */
class AutofillActivity : FragmentActivity(), ActivityHost {

    private val app get() = application as AkashicApplication
    private var before: ActivityHost? = null

    override val activity: FragmentActivity get() = this

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (BuildConfig.BLOCK_SCREENSHOTS) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        // The fingerprint prompt needs a screen of Akashic's to show on: this one, while it is up.
        before = app.platform.host
        app.platform.host = this

        val save = intent.getBooleanExtra(EXTRA_SAVE, false)
        val web = intent.getStringExtra(EXTRA_WEB).orEmpty()
        val pkg = intent.getStringExtra(EXTRA_PKG).orEmpty()
        val wasLocked = intent.getBooleanExtra(EXTRA_WAS_LOCKED, false)
        val waiting = Fill.waiting
        if (save && waiting == null) { finish(); return }

        val draft = if (save) waiting?.let { w -> SaveDraft(w.webDomain, w.pkg, w.appName, w.username, w.password) } else null
        setContent {
            FillScreen(
                state = app.state,
                draft = draft,
                where = when {
                    draft != null -> if (draft.webDomain.isNotBlank()) Autofill.site(Autofill.hostOf(draft.webDomain)) else draft.appName
                    web.isNotBlank() -> Autofill.hostOf(web)
                    else -> Fill.appName(this, pkg)
                },
                webDomain = web, pkg = pkg,
                // Unlocked just now with one login for this place: that is the one that was asked for.
                fillOnlyMatch = wasLocked,
                onSaved = { said -> saved(said) },
                onPick = { done(it, web, pkg) },
                onClose = { setResult(RESULT_CANCELED); finish() },
            )
        }
    }

    private fun saved(said: String) {
        Fill.waiting = null
        Fill.say(this, said, long = true)
        finish()
    }

    @Suppress("DEPRECATION")
    private fun done(login: LoginItem, web: String, pkg: String) {
        val user: AutofillId? = intent.getParcelableExtra(EXTRA_USER_BOX)
        val pass: AutofillId? = intent.getParcelableExtra(EXTRA_PASS_BOX)
        // Chosen by hand for an app: remembered, so next time it is offered at once.
        Autofill.linked(login, web, pkg)?.let { app.state.vault.saveLogin(it) }
        setResult(RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, Fill.chosen(this, user, pass, login)))
        finish()
    }

    override fun onResume() {
        super.onResume()
        app.state.onForeground()
    }

    // Gone from the screen: from here the auto-lock time runs, as it does when the app itself is left.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.state.onBackground()
    }

    override fun onDestroy() {
        if (app.platform.host === this) app.platform.host = before?.takeIf { !it.activity.isDestroyed }
        // A sign-in that was never unlocked for is dropped, not kept in memory.
        if (isFinishing && intent.getBooleanExtra(EXTRA_SAVE, false)) Fill.waiting = null
        super.onDestroy()
    }

    // This screen opens nothing else: no pickers, no other app's pages.
    override fun pickImage(onResult: (Uri?) -> Unit) = onResult(null)
    override fun openDocument(anyType: Boolean, onResult: (Uri?) -> Unit) = onResult(null)
    override fun createDocument(name: String, binary: Boolean, onResult: (Uri?) -> Unit) = onResult(null)
    override fun startIntentSender(sender: android.content.IntentSender, onResult: (Intent?) -> Unit) = onResult(null)
    override fun requestPermission(name: String, onResult: (Boolean) -> Unit) = onResult(false)

    companion object {
        const val EXTRA_SAVE = "akashic.fill.save"
        const val EXTRA_WEB = "akashic.fill.web"
        const val EXTRA_PKG = "akashic.fill.pkg"
        const val EXTRA_USER_BOX = "akashic.fill.user"
        const val EXTRA_PASS_BOX = "akashic.fill.pass"
        const val EXTRA_WAS_LOCKED = "akashic.fill.locked"
    }
}
