package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Links
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.update.AppInfo

// ---- questions ----

/** Questions about one thing, under its own symbol and colour. */
internal class Topic(val icon: ImageVector, val tint: Tint, val title: String, val items: List<Pair<String, String>>)

internal val questions: List<Topic> = listOf(
    Topic(Icons.Rounded.Shield, Tint.CODE, "Safety", listOf(
        "Can anyone else read my vault?" to
            "No. It is encrypted on this device with a key made from your master password, and the master password never leaves the device.",
        "What if I forget my master password?" to
            "Open the vault with the recovery code you saved when you set it up, then choose a new master password. Without the password or the code the vault can't be opened. That is what keeps it safe, so keep the code somewhere other than this device.",
        "Is fingerprint unlock safe?" to
            "The vault's key is kept by the device's secure hardware and given back only for your fingerprint. Your master password always works too.",
        "What happens to a secret I copy?" to
            "It is cleared from the clipboard a little later: after 30 seconds, unless you chose another time under You, in Security.",
    )),
    Topic(Icons.Rounded.Smartphone, Tint.LOGIN, "Codes and logins", listOf(
        "Can I bring my codes from another app?" to
            "Yes: Google Authenticator's transfer QR codes, Aegis and 2FAS exports (without encryption), and lists of otpauth:// links. Logins come in from a Chrome, Bitwarden or Firefox CSV file.",
        "Why does a site refuse my code?" to
            "A code is made from the time. Check that the device sets its date and time by itself, then try the next code.",
    )),
    Topic(Icons.Rounded.CloudSync, Tint.CLOUD, "Sync and services", listOf(
        "Do I need an account or the internet?" to
            "No. Everything works offline on one device, without an account. An account is only for sync between your devices.",
        "Is the account password my master password?" to
            "No. The account password only signs you in to sync. Your master password opens the vault and stays on your device. Use a different password for each.",
        "What does Akashic do with my GitHub or Vercel sign-in?" to
            "It reads and changes the secrets and variables of the places you choose, straight from this device to the service. The sign-in is kept inside the encrypted vault. With the hourly check on, a copy is also kept outside the vault under a key that the device's secure hardware holds, so Akashic can look while it is locked. Turning the check off deletes that copy.",
        "Why can't I see a GitHub secret's value?" to
            "GitHub never gives a secret's value back. Akashic shows the value it holds, and tells you by the secret's date when it was changed on GitHub.",
        "Why didn't I get an alert?" to
            "Alerts outside the app need Device notifications turned on under You, in Notifications. With Check every hour on, Akashic also looks while it is closed. Some phones stop that unless the app may start by itself and battery saving is off for it: the same page shows which of those the device still holds back, and opens each one.",
    )),
    Topic(Icons.Rounded.Save, Tint.ENV, "Backup", listOf(
        "How do I move to a new device?" to
            "Save a backup on the old device, move the file over, and choose Restore when you set Akashic up on the new one. The vault keeps its master password and recovery code. Or sign in to the same account on both and let sync bring it over.",
        "Is the backup file safe to keep in a cloud drive?" to
            "Yes. A backup file is encrypted like the vault itself. The JSON export is not encrypted: keep it only as long as you need it.",
    )),
    Topic(Icons.Rounded.Info, Tint.NEUTRAL, "The app", listOf(
        "Is it free?" to
            "Yes. There are no ads, no trackers and nothing to unlock. The code is open under the GNU GPL 3.0.",
        "How do I get a new version?" to
            "On Android, Update on the You tab checks for a newer version and installs it. On Windows, get the new version from the website.",
        "Which keystore files work?" to
            "JKS and PKCS12 (.jks, .keystore, .p12), including the AES ones that new versions of keytool make. JCEKS isn't supported: convert it to PKCS12 with keytool first.",
        "Is there an iPhone or Mac version?" to
            "Not yet. Akashic is on Android and Windows for now.",
    )),
)

@Composable
fun FaqScreen(state: AppState) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Page {
        PageTop({ state.pop() }, "Help", "Questions", "Short answers to what people ask", Tint.API, Icons.Rounded.QuestionAnswer)
        questions.forEach { t ->
            LayerHeader(t.icon, t.tint, t.title)
            Group { t.items.forEach { (q, a) -> row { Question(q, a, open == q) { open = if (open == q) null else q } } } }
        }
        Section("Something else?")
        Group { row { LinkRow(Icons.Rounded.RateReview, Tint.ENV, "Ask it", "A question, an idea or a problem") { state.push(Screen.Feedback) } } }
    }
}

@Composable
private fun Question(q: String, a: String, open: Boolean, onToggle: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val turn by animateFloatAsState(if (open) 180f else 0f)
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Hide the answer" else "Show the answer") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(q, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(22.dp).rotate(turn), tint = c.outline)
        }
        AnimatedVisibility(open) {
            Text(a, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, end = 22.dp))
        }
    }
}

// ---- feedback ----

enum class FeedbackKind(val label: String, val icon: ImageVector, val tint: Tint, val hint: String) {
    IDEA("Idea", Icons.Rounded.Lightbulb, Tint.API, "What would make Akashic better?"),
    PROBLEM("Problem", Icons.Rounded.BugReport, Tint.DANGER, "What happened, and what did you expect?"),
    QUESTION("Question", Icons.AutoMirrored.Rounded.HelpOutline, Tint.LOGIN, "What would you like to know?"),
}

/** Akashic's own inbox on the site: a message goes to the developer and to nobody else. */
object FeedbackInbox {
    const val URL = "https://akashic.arkhins.com/api/feedback/"
    val HEADERS = mapOf("X-Akashic" to "feedback")

    /** What is sent: the kind, the message and, when [about] isn't blank, the version line. Nothing else. */
    fun body(kind: String, text: String, about: String): String = buildJsonObject {
        put("kind", kind)
        put("text", text.trim())
        if (about.isNotBlank()) put("about", about)
    }.toString()
}

/** The other way to send feedback: a public issue on Akashic's GitHub page. */
object FeedbackLink {
    const val MAX = 1000

    /** GitHub's new-issue page with the message filled in. [about] is the version line, or empty to leave it out. */
    fun url(kind: String, text: String, about: String): String {
        val message = text.trim()
        val first = message.lineSequence().firstOrNull().orEmpty().trim()
        val title = "$kind: " + if (first.length > 60) first.take(59).trimEnd() + "…" else first
        val body = if (about.isBlank()) message else "$message\n\n$about"
        return Links.ISSUES + "/new?title=" + part(title) + "&body=" + part(body)
    }

    /** A long run of letters and digits, or a key's header: most likely a secret pasted by mistake. */
    fun looksSecret(text: String): Boolean =
        "-----BEGIN" in text || RUN.findAll(text).any { m -> m.value.any(Char::isDigit) && m.value.any(Char::isLetter) }

    private val RUN = Regex("[A-Za-z0-9_\\-]{28,}")
    private const val HEX = "0123456789ABCDEF"

    /** Percent-encodes [s] for one part of a link. */
    internal fun part(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val i = b.toInt() and 0xFF
            val ch = i.toChar()
            if (i < 128 && (ch.isLetterOrDigit() || ch in "-_.~")) append(ch) else { append('%'); append(HEX[i shr 4]); append(HEX[i and 15]) }
        }
    }
}

@Composable
fun FeedbackScreen(state: AppState) {
    var kind by rememberSaveable { mutableStateOf(FeedbackKind.IDEA) }
    var text by rememberSaveable { mutableStateOf("") }
    var about by rememberSaveable { mutableStateOf(true) }
    var opened by remember { mutableStateOf(false) }
    val sending = state.isRunning("feedback-send")
    var sent by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val aboutLine = "Akashic ${AppInfo.full()} · ${state.platform.name}"
    val tooLong = text.length > FeedbackLink.MAX
    val canSend = text.isNotBlank() && !tooLong && !sending

    fun onGitHub() {
        if (text.isBlank() || tooLong) return
        val ok = runCatching { uri.openUri(FeedbackLink.url(kind.label, text, if (about) aboutLine else "")) }.isSuccess
        if (ok) opened = true else state.say(scope, "Couldn't open GitHub")
    }

    fun send() {
        if (!canSend) return
        val http = state.platform.http
        if (http == null) { onGitHub(); return }
        val body = FeedbackInbox.body(kind.label, text, if (about) aboutLine else "")
        failed = null
        state.run("feedback-send") {
            val res = try { Result.success(http.post(FeedbackInbox.URL, body, headers = FeedbackInbox.HEADERS)) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
            val r = res.getOrNull()
            when {
                r == null -> failed = com.arkhins.akashic.sync.requestFailed("the feedback inbox", res.exceptionOrNull()!!)
                r.status in 200..299 -> { sent = true; text = ""; state.say(state.appScope, "Feedback sent. Thank you") }
                r.status == 429 -> failed = com.arkhins.akashic.sync.httpFail("The feedback inbox", 429, null, "Too many messages today. Try again tomorrow")
                else -> failed = com.arkhins.akashic.sync.httpFail("The feedback inbox", r.status, r.body.take(200).ifBlank { null })
            }
        }
    }

    Page(bottomBar = { MainButton(if (sending) "Sending…" else "Send", Modifier.fillMaxWidth(), enabled = canSend) { send() } }) {
        PageTop({ state.pop() }, "Help", "Feedback", "Read by the developer", Tint.ENV, Icons.Rounded.RateReview)
        if (sent && text.isEmpty()) SoftNote("Sent. Thank you: it's in the developer's inbox.", Tint.ENV, Icons.Rounded.CheckCircle)
        failed?.let { SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        if (opened) SoftNote("GitHub is open with your message. Press Submit new issue there to send it.", Tint.ENV, Icons.Rounded.CheckCircle)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FeedbackKind.entries.forEach { k -> KindTile(k, k == kind) { kind = k } }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().clip(RoundedCornerShape(20.dp)).background(cardColor()).padding(horizontal = 16.dp, vertical = 12.dp)) {
            BareField(
                text, { text = it; opened = false; sent = false; failed = null }, kind.hint, Modifier.heightIn(min = 150.dp),
                singleLine = false, maxLines = 14, capitalization = KeyboardCapitalization.Sentences,
            )
            Text(
                "${text.length}/${FeedbackLink.MAX}", style = MaterialTheme.typography.labelMedium, color = if (tooLong) c.error else c.onSurfaceVariant,
                textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        Group { row { FormToggle(Icons.Rounded.Info, Tint.NEUTRAL, "Add the version", about, detail = aboutLine) { about = it } } }
        if (FeedbackLink.looksSecret(text)) SoftNote("That looks like a key or a token. Take it out before you send.", Tint.DANGER, Icons.Rounded.WarningAmber)
        else SoftNote("Only the developer reads this. It sends your message, its kind and the version if that is on. Nothing from your vault.", Tint.API, Icons.Rounded.Info)
        Group { row { LinkRow(Icons.Rounded.Public, Tint.NEUTRAL, "Send on GitHub instead", "A public issue. It needs a GitHub account.", onClick = { onGitHub() }) } }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RowScope.KindTile(k: FeedbackKind, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.weight(1f).clip(shape).background(if (selected) k.tint.soft else cardColor())
            .then(if (selected) Modifier.border(1.5.dp, k.tint.color.copy(alpha = 0.55f), shape) else Modifier)
            .clickable(onClickLabel = k.label) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TintTile(k.icon, k.tint, 40.dp)
        Spacer(Modifier.height(6.dp))
        Text(k.label, style = MaterialTheme.typography.labelLarge, color = if (selected) k.tint.ink else c.onSurface)
    }
}
