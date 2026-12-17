package com.arkhins.akashic.android.autofill

import android.app.PendingIntent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.InlinePresentation
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import android.widget.Toast
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi
import androidx.autofill.inline.UiVersions
import androidx.autofill.inline.v1.InlineSuggestionUi
import com.arkhins.akashic.R
import com.arkhins.akashic.android.AkashicApplication
import com.arkhins.akashic.autofill.Autofill
import com.arkhins.akashic.autofill.FieldRole
import com.arkhins.akashic.autofill.SeenField
import com.arkhins.akashic.vault.LoginItem

/** A box on someone else's screen: how Android names it, and what is typed in it now. */
class Box(val id: AutofillId, val text: String)

/**
 * What a screen holds for a sign-in: the boxes to fill, and whose screen it is. [guessed]: the
 * username box is only the one plain box on a page, taken for one because nothing else is there.
 */
class Seen(val username: Box?, val password: Box?, val webDomain: String, val pkg: String, val guessed: Boolean = false)

/** A sign-in the user agreed to save while the vault was locked: kept only until it is unlocked or the app goes. */
class PendingSave(val webDomain: String, val pkg: String, val appName: String, val username: String, val password: String)

/**
 * Akashic as the phone's autofill service.
 *
 * Where an app or a page asks for a sign-in it offers the logins saved for that place: straight
 * away while the vault is open, behind "Unlock Akashic" while it is locked. After a sign-in Android
 * asks whether to save or update the password, and the answer comes back here.
 *
 * A login is offered at a tap only for the site it was saved for, or for an app it has been linked
 * to. Anything else has to be chosen by hand in Akashic's own list.
 */
class AkashicAutofillService : AutofillService() {

    private val app get() = application as AkashicApplication

    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        // Anything unexpected in another app's screen means no offer, never a crash in the middle of their sign-in.
        callback.onSuccess(runCatching { respond(request) }.getOrNull())
    }

    private fun respond(request: FillRequest): FillResponse? {
        val structure = request.fillContexts.lastOrNull()?.structure ?: return null
        val seen = Screens.read(structure, visibleOnly = true)
        if (seen.pkg == packageName) return null
        val where = seen.webDomain.ifBlank { seen.pkg }
        if (com.arkhins.akashic.BuildConfig.DEBUG) runCatching { app.platform.files.write("autofill_debug.txt", Screens.describe(structure)) }
        if (seen.username == null && seen.password == null) { FillLog.note(app, where, FillLog.NO_BOXES, seen, 0); return null }
        // A browser's own boxes (its address bar, its sync sign-in) belong to no site.
        if (seen.webDomain.isBlank() && Autofill.isBrowser(seen.pkg)) { FillLog.note(app, where, FillLog.NO_SITE, seen, 0); return null }
        val vault = app.state.vault
        if (!vault.exists) return null
        // Left open and not looked at since: locked now, as coming back to the app would have.
        app.state.lockIfAway()

        val unlocked = vault.unlocked.value
        val settings = app.state.settings.state.value
        // Locked, with "Fill while locked" on: the logins come from the sealed copy, each behind a fingerprint unless that is off.
        val fromCopy = !unlocked && settings.fillWhileLocked && LockedFill.usable(this)
        val pool = when {
            unlocked -> vault.logins.value
            fromCopy -> LockedFill.read(this).orEmpty()
            else -> emptyList()
        }
        val found = Autofill.matches(pool, seen.webDomain, seen.pkg)
        val gate = fromCopy && settings.fillFingerprint
        FillLog.note(app, where, if (!unlocked && !fromCopy) FillLog.LOCKED else if (found.isEmpty()) FillLog.NOTHING_SAVED else FillLog.OFFERED, seen, found.size)
        val specs = if (Build.VERSION.SDK_INT >= 30) Fill.specs(request) else emptyList()
        val out = FillResponse.Builder()
        var filled = false

        if (seen.password != null) {
            // The keyboard's strip has only so many places: the last one is always the way into Akashic.
            val room = if (specs.isEmpty()) 4 else (specs.size - 1).coerceIn(0, 4)
            found.take(room).forEachIndexed { i, l -> out.addDataset(Fill.login(this, seen, l, specs.getOrNull(i), gate)); filled = true }
            out.addDataset(Fill.opener(this, seen, locked = !unlocked, spec = specs.getOrNull(found.take(room).size)))
            filled = true
        } else {
            // A lone name or email box: only what is known for this place is offered, so a search or a
            // newsletter box never gets an Akashic line under it.
            found.filter { it.username.isNotBlank() }.take(if (specs.isEmpty()) 4 else specs.size.coerceAtMost(4)).forEachIndexed { i, l ->
                out.addDataset(Fill.login(this, seen, l, specs.getOrNull(i), gate)); filled = true
            }
        }
        val save = Fill.saveInfo(this, seen)
        if (save != null) out.setSaveInfo(save)
        return if (filled || save != null) out.build() else null
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val pending = runCatching {
            var user = ""; var pass = ""; var web = ""; var pkg = ""
            // A sign-in spread over two screens (the name, then the password) arrives as both screens.
            request.fillContexts.forEach { c ->
                val seen = Screens.read(c.structure, visibleOnly = false)
                pkg = seen.pkg
                if (seen.webDomain.isNotBlank()) web = seen.webDomain
                seen.username?.text?.takeIf { it.isNotBlank() }?.let { user = it }
                seen.password?.text?.takeIf { it.isNotEmpty() }?.let { pass = it }
            }
            if (pass.isEmpty() || pkg == packageName) null else PendingSave(web, pkg, Fill.appName(this, pkg), user, pass)
        }.getOrNull()
        if (pending == null || !app.state.vault.exists) { callback.onSuccess(); return }

        app.state.lockIfAway()
        // Already saved just like this (typed by hand rather than filled): nothing to ask.
        val known = if (app.state.vault.unlocked.value) app.state.vault.logins.value
        else if (app.state.settings.state.value.fillWhileLocked) LockedFill.read(this) else null
        if (known != null && Autofill.toSave(known, pending.webDomain, pending.pkg, pending.appName, pending.username, pending.password) == null) {
            callback.onSuccess(); return
        }
        // Open: saved at once, with a line saying what went in where. No sheet to check.
        if (app.state.vault.unlocked.value) {
            val step = Autofill.toSave(app.state.vault.logins.value, pending.webDomain, pending.pkg, pending.appName, pending.username, pending.password)
            if (step != null) {
                app.state.vault.saveLogin(step.login)
                val where = if (pending.webDomain.isNotBlank()) Autofill.site(Autofill.hostOf(pending.webDomain)) else pending.appName
                Fill.say(this, Autofill.savedNote(step, where), long = true)
            }
            callback.onSuccess(); return
        }
        // Locked: Akashic opens to unlock, then saves at once the same way.
        Fill.waiting = pending
        val intent = Intent(this, AutofillActivity::class.java).putExtra(AutofillActivity.EXTRA_SAVE, true)
        callback.onSuccess(Fill.pending(this, intent).intentSender)
    }
}

/** Reads another app's screen for the boxes of a sign-in. */
object Screens {
    private class Found(val node: AssistStructure.ViewNode, val field: SeenField)

    fun read(structure: AssistStructure, visibleOnly: Boolean): Seen {
        val pkg = structure.activityComponent?.packageName.orEmpty()
        val fields = mutableListOf<Found>()
        var domain = ""

        fun walk(n: AssistStructure.ViewNode) {
            n.webDomain?.takeIf { it.isNotBlank() }?.let { if (domain.isEmpty()) domain = it }
            val typed = n.autofillType == View.AUTOFILL_TYPE_TEXT && n.autofillId != null
            if (typed && (!visibleOnly || n.visibility == View.VISIBLE)) {
                val html = n.htmlInfo?.attributes.orEmpty().associate { (it.first ?: "").lowercase() to (it.second ?: "") }
                fields += Found(
                    n,
                    SeenField(
                        hints = n.autofillHints?.toList().orEmpty(),
                        htmlType = html["type"].orEmpty(),
                        htmlAutocomplete = html["autocomplete"].orEmpty(),
                        htmlName = listOf(html["name"].orEmpty(), html["id"].orEmpty()).joinToString(" ").trim(),
                        idName = n.idEntry.orEmpty(),
                        hint = n.hint.orEmpty(),
                        inputType = n.inputType,
                        browserGuess = html["computed-autofill-hints"].orEmpty()
                            .ifBlank { html["crowdsourcing-autofill-hints"].orEmpty() },
                    ),
                )
            }
            for (i in 0 until n.childCount) walk(n.getChildAt(i))
        }
        for (i in 0 until structure.windowNodeCount) walk(structure.getWindowNodeAt(i).rootViewNode)

        val at = fields.indexOfFirst { Autofill.role(it.field) == FieldRole.PASSWORD }
        val password = fields.getOrNull(at)
        val username = if (at >= 0) {
            // The name box nearest above the password; failing that, a plain box right above it.
            fields.take(at).lastOrNull { Autofill.role(it.field) == FieldRole.USERNAME }
                ?: fields.getOrNull(at - 1)?.takeIf { Autofill.mayBeUsername(it.field) }
        } else {
            fields.firstOrNull { Autofill.role(it.field) == FieldRole.USERNAME }
        }
        // The first screen of a page's sign-in often has one box and calls it nothing useful
        // ("input-7"): on a page with no other box, that one is taken for the username.
        val guess = if (username == null && password == null && domain.isNotEmpty()) fields.singleOrNull()?.takeIf { Autofill.mayBeUsername(it.field) } else null
        return Seen((username ?: guess)?.let(::box), password?.let(::box), domain, pkg, guessed = guess != null)
    }

    /**
     * Test builds only: how the screen describes each of its nodes, to see why a box isn't
     * recognised. Never what is typed or shown in a box: only its kind, names and hints.
     */
    fun describe(structure: AssistStructure): String {
        val out = StringBuilder("pkg=${structure.activityComponent?.packageName} windows=${structure.windowNodeCount}\n")
        fun walk(n: AssistStructure.ViewNode, depth: Int) {
            val html = n.htmlInfo
            val interesting = n.autofillId != null && (n.autofillType != View.AUTOFILL_TYPE_NONE || html?.tag?.equals("input", true) == true || n.inputType != 0)
            if (interesting || n.webDomain != null) {
                val attrs = html?.attributes.orEmpty().filter { (it.first ?: "") != "value" }.joinToString(",") { "${it.first}=${(it.second ?: "").take(40)}" }
                out.append("  ".repeat(depth.coerceAtMost(6)))
                    .append("type=${n.autofillType} vis=${n.visibility} input=0x${Integer.toHexString(n.inputType)} class=${n.className?.substringAfterLast('.')}")
                    .append(" id=${n.idEntry} hints=${n.autofillHints?.joinToString("/")} hint=${n.hint?.take(40)} web=${n.webDomain}")
                    .append(" tag=${html?.tag} attrs=[$attrs] opts=${n.autofillOptions?.size}\n")
            }
            for (i in 0 until n.childCount) walk(n.getChildAt(i), depth + 1)
        }
        for (i in 0 until structure.windowNodeCount) walk(structure.getWindowNodeAt(i).rootViewNode, 0)
        return out.toString()
    }

    private fun box(f: Found): Box {
        val value = f.node.autofillValue?.takeIf { it.isText }?.textValue?.toString() ?: f.node.text?.toString().orEmpty()
        return Box(f.node.autofillId!!, value)
    }
}

/** Builds what goes back to Android: the lines of the list, the way into Akashic, and what to offer to save. */
object Fill {
    /** A sign-in waiting for the vault to be unlocked. In memory only. */
    @Volatile var waiting: PendingSave? = null

    private var code = 0

    fun pending(context: Context, intent: Intent): PendingIntent {
        val flags = PendingIntent.FLAG_CANCEL_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getActivity(context, ++code, intent, flags)
    }

    /** One line of the list under a box. */
    fun row(context: Context, title: String, line: String): RemoteViews =
        RemoteViews(context.packageName, R.layout.autofill_row).apply {
            setImageViewResource(R.id.autofill_icon, context.applicationInfo.icon)
            setTextViewText(R.id.autofill_title, title)
            setTextViewText(R.id.autofill_line, line)
        }

    @RequiresApi(30)
    fun specs(request: FillRequest): List<InlinePresentationSpec> {
        val inline = request.inlineSuggestionsRequest ?: return emptyList()
        val specs = inline.inlinePresentationSpecs
        if (specs.isEmpty()) return emptyList()
        // One spec may stand for every place on the strip.
        return List(inline.maxSuggestionCount.coerceIn(1, 6)) { i -> specs.getOrElse(i) { specs.last() } }
    }

    /** The same line as a chip on the keyboard's strip (Android 11 and later), or null where the keyboard can't show ours. */
    @RequiresApi(30)
    private fun chip(context: Context, spec: InlinePresentationSpec, title: String, line: String): InlinePresentation? {
        if (!UiVersions.getVersions(spec.style).contains(UiVersions.INLINE_UI_VERSION_1)) return null
        // Shown when a chip is long-pressed: it only opens Akashic.
        val about = PendingIntent.getActivity(
            context, 0, Intent(context, com.arkhins.akashic.android.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val content = InlineSuggestionUi.newContentBuilder(about).setTitle(title).apply { if (line.isNotBlank()) setSubtitle(line) }
            .setStartIcon(android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_notification))
            .build()
        return InlinePresentation(content.slice, spec, false)
    }

    @Suppress("DEPRECATION")
    private fun builder(context: Context, title: String, line: String, spec: InlinePresentationSpec?): Dataset.Builder {
        val b = Dataset.Builder(row(context, title, line))
        if (spec != null && Build.VERSION.SDK_INT >= 30) chip(context, spec, title, line)?.let { b.setInlinePresentation(it) }
        return b
    }

    /**
     * A saved login, filled at a tap. With [gate] (the vault locked, the fingerprint switch on) the
     * values aren't in it: the tap opens the fingerprint check, and the login comes back from there.
     */
    fun login(context: Context, seen: Seen, l: LoginItem, spec: InlinePresentationSpec?, gate: Boolean = false): Dataset {
        val b = builder(context, l.title, l.username.ifBlank { "No username" }, spec)
        if (gate) {
            val intent = Intent(context, FingerprintFillActivity::class.java)
                .putExtra(FingerprintFillActivity.EXTRA_LOGIN, l.id)
                .putExtra(FingerprintFillActivity.EXTRA_TITLE, l.title).putExtra(FingerprintFillActivity.EXTRA_LINE, l.username)
                .putExtra(AutofillActivity.EXTRA_USER_BOX, seen.username?.id).putExtra(AutofillActivity.EXTRA_PASS_BOX, seen.password?.id)
            seen.username?.let { b.setValue(it.id, null) }
            seen.password?.let { b.setValue(it.id, null) }
            b.setAuthentication(pending(context, intent).intentSender)
            return b.build()
        }
        seen.username?.let { b.setValue(it.id, AutofillValue.forText(l.username)) }
        seen.password?.let { b.setValue(it.id, AutofillValue.forText(l.password)) }
        return b.build()
    }

    /** The line that opens Akashic: to unlock it, or to choose a login that wasn't offered. */
    fun opener(context: Context, seen: Seen, locked: Boolean, spec: InlinePresentationSpec?): Dataset {
        val intent = Intent(context, AutofillActivity::class.java)
            .putExtra(AutofillActivity.EXTRA_WEB, seen.webDomain).putExtra(AutofillActivity.EXTRA_PKG, seen.pkg)
            .putExtra(AutofillActivity.EXTRA_USER_BOX, seen.username?.id).putExtra(AutofillActivity.EXTRA_PASS_BOX, seen.password?.id)
            .putExtra(AutofillActivity.EXTRA_WAS_LOCKED, locked)
        val b = builder(context, if (locked) "Unlock Akashic" else "Choose a login", if (locked) "To choose any login" else "From Akashic", spec)
        // No values yet: they come back from Akashic once a login is chosen there.
        seen.username?.let { b.setValue(it.id, null) }
        seen.password?.let { b.setValue(it.id, null) }
        b.setAuthentication(pending(context, intent).intentSender)
        return b.build()
    }

    /** The login chosen in Akashic, as the answer to the opener's tap. */
    fun chosen(context: Context, user: AutofillId?, pass: AutofillId?, l: LoginItem): Dataset {
        val b = builder(context, l.title, l.username, null)
        user?.let { b.setValue(it, AutofillValue.forText(l.username)) }
        pass?.let { b.setValue(it, AutofillValue.forText(l.password)) }
        return b.build()
    }

    /**
     * What Android should offer to save from this screen. With a password box: the password, and
     * the name when there is one. With only a name box (the first screen of a two-screen sign-in):
     * the name, held until the screen with the password comes.
     */
    fun saveInfo(context: Context, seen: Seen): SaveInfo? {
        val pass = seen.password
        val user = seen.username
        return when {
            pass != null -> SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_PASSWORD or (if (user != null) SaveInfo.SAVE_DATA_TYPE_USERNAME else 0), arrayOf(pass.id))
                .apply { if (user != null) setOptionalIds(arrayOf(user.id)) }
                // Many apps and all pages keep one screen and only hide the boxes after a sign-in.
                .setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE)
                .setCustomDescription(saveLine(context, seen))
                // "Continue": Akashic's own sheet comes next, to check the username and password.
                .apply { if (Build.VERSION.SDK_INT >= 30) setPositiveAction(SaveInfo.POSITIVE_BUTTON_STYLE_CONTINUE) }
                .build()
            // A box only taken for the username is never offered for saving on its own.
            user != null && !seen.guessed -> SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_USERNAME, arrayOf(user.id)).setFlags(SaveInfo.FLAG_DELAY_SAVE).build()
            else -> null
        }
    }

    /** What Android's save bar shows: the site or app, and the username as typed. */
    private fun saveLine(context: Context, seen: Seen): android.service.autofill.CustomDescription {
        val views = RemoteViews(context.packageName, R.layout.autofill_save)
        val where = if (seen.webDomain.isNotBlank()) Autofill.site(Autofill.hostOf(seen.webDomain)) else appName(context, seen.pkg)
        views.setTextViewText(R.id.autofill_save_where, where)
        val b = android.service.autofill.CustomDescription.Builder(views)
        seen.username?.let { u ->
            b.addChild(R.id.autofill_save_user, android.service.autofill.CharSequenceTransformation.Builder(u.id, java.util.regex.Pattern.compile("^(.+)$"), "$1").build())
        }
        return b.build()
    }

    /** An app's name as its icon is labelled, or a readable one from its package when Android won't say. */
    fun appName(context: Context, pkg: String): String =
        runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
            ?: (Autofill.siteOfPackage(pkg)?.substringBefore('.') ?: pkg.substringAfterLast('.')).replaceFirstChar { it.uppercase() }

    fun say(context: Context, text: String, long: Boolean = false) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        }
    }
}
