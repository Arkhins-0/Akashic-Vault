package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.res.Res
import com.arkhins.akashic.res.aegis
import com.arkhins.akashic.res.bitwarden
import com.arkhins.akashic.res.brave
import com.arkhins.akashic.res.chrome
import com.arkhins.akashic.res.edge
import com.arkhins.akashic.res.ente_auth
import com.arkhins.akashic.res.firefox
import com.arkhins.akashic.res.google_authenticator
import com.arkhins.akashic.res.microsoft_authenticator
import com.arkhins.akashic.res.opera
import com.arkhins.akashic.res.twofas
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.Exports
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private fun Exports.Browser.icon(): DrawableResource = when (this) {
    Exports.Browser.CHROME -> Res.drawable.chrome
    Exports.Browser.EDGE -> Res.drawable.edge
    Exports.Browser.BRAVE -> Res.drawable.brave
    Exports.Browser.OPERA -> Res.drawable.opera
    Exports.Browser.FIREFOX -> Res.drawable.firefox
}

private fun Exports.CodeTarget.icon(): DrawableResource? = when (this) {
    Exports.CodeTarget.GOOGLE -> Res.drawable.google_authenticator
    Exports.CodeTarget.MICROSOFT -> Res.drawable.microsoft_authenticator
    Exports.CodeTarget.AEGIS -> Res.drawable.aegis
    Exports.CodeTarget.TWOFAS -> Res.drawable.twofas
    Exports.CodeTarget.ENTE -> Res.drawable.ente_auth
    Exports.CodeTarget.BITWARDEN -> Res.drawable.bitwarden
    Exports.CodeTarget.OTHER -> null
}

/** Today as 2026-12-17, for file names. */
private fun day(): String {
    val parts = com.arkhins.akashic.keystore.formatDate(nowMillis()).split(' ') // 17 Dec 2026
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val m = (months.indexOf(parts.getOrElse(1) { "" }) + 1).toString().padStart(2, '0')
    return "${parts.getOrElse(2) { "" }}-$m-${parts.getOrElse(0) { "" }.padStart(2, '0')}"
}

/** Backup → Export passwords: a CSV file for a browser to import, after a fingerprint or the master password. */
@Composable
fun ExportPasswordsScreen(state: AppState) {
    val logins by state.vault.logins.collectAsState()
    val fit = remember(logins) { Exports.browserLogins(logins) }
    val left = logins.size - fit.size
    var picked by remember { mutableStateOf<Exports.Browser?>(null) }
    var done by remember { mutableStateOf<Exports.Browser?>(null) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    Page {
        PageTop({ state.pop() }, "Backup", "Export passwords", "${fit.size} ${if (fit.size == 1) "login" else "logins"}, as a file a browser imports", Tint.LOGIN, Icons.Rounded.Password)
        SoftNote("The file isn't encrypted: anyone who opens it can read every password. Delete it once it's imported.", Tint.DANGER, Icons.Rounded.WarningAmber)
        Section("Choose the browser")
        Group {
            Exports.Browser.entries.forEach { b ->
                row { ExportRow(b.icon(), null, b.label, if (b == Exports.Browser.FIREFOX) "Firefox's CSV file" else "Chrome's CSV file") { picked = b } }
            }
        }
        if (left > 0) SoftNote("$left ${if (left == 1) "login is" else "logins are"} left out: saved only for an app, or with no password.", Tint.NEUTRAL, Icons.Rounded.Info)
        done?.let { b -> SoftNote("Saved. Now: ${b.steps}.", Tint.ENV, Icons.Rounded.Info) }
        Spacer(Modifier.height(24.dp))
    }

    picked?.let { b ->
        ProveItsYou(state, "To export ${fit.size} passwords for ${b.label}", onDismiss = { picked = null }) {
            picked = null
            val name = "akashic-passwords-${b.file}-${day()}.csv"
            state.platform.saveFile(name, Exports.passwordsCsv(b, logins).encodeToByteArray()) { ok ->
                if (ok) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); done = b; state.say(scope, "Saved $name") }
            }
        }
    }
}

/** Backup → Export codes: QR codes to scan, or a file for an authenticator app to import. */
@Composable
fun ExportCodesScreen(state: AppState) {
    val entries by state.vault.entries.collectAsState()
    var picked by remember { mutableStateOf<Exports.CodeTarget?>(null) }
    var showing by remember { mutableStateOf<Exports.CodeTarget?>(null) }
    var done by remember { mutableStateOf<Exports.CodeTarget?>(null) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    Page {
        PageTop({ state.pop() }, "Backup", "Export codes", "${entries.size} 2FA ${if (entries.size == 1) "code" else "codes"}, to another authenticator", Tint.CODE, Icons.Rounded.Shield)
        SoftNote("These carry each account's secret key: anyone who sees the QR codes or opens the file can make your codes. Delete the file once it's imported.", Tint.DANGER, Icons.Rounded.WarningAmber)
        Section("Choose the app")
        Group {
            Exports.CodeTarget.entries.forEach { t ->
                val n = entries.count { Exports.fits(t, it) }
                val how = when (t.how) {
                    Exports.How.GOOGLE_QR -> "Transfer QR codes to scan"
                    Exports.How.EACH_QR -> "A QR code for each account"
                    Exports.How.AEGIS_FILE -> "Aegis JSON file"
                    Exports.How.TEXT_FILE -> "Plain text file of otpauth links"
                }
                row { ExportRow(t.icon(), Icons.Rounded.QrCode2, t.label, if (n < entries.size) "$how · ${entries.size - n} won't fit" else how) { picked = t } }
            }
        }
        done?.let { t -> SoftNote("Saved. Now: ${t.steps}.", Tint.ENV, Icons.Rounded.Info) }
        Spacer(Modifier.height(24.dp))
    }

    picked?.let { t ->
        val n = entries.count { Exports.fits(t, it) }
        ProveItsYou(state, "To export $n codes for ${t.label}", onDismiss = { picked = null }) {
            picked = null
            when (t.how) {
                Exports.How.GOOGLE_QR, Exports.How.EACH_QR -> showing = t
                Exports.How.AEGIS_FILE, Exports.How.TEXT_FILE -> {
                    val aegis = t.how == Exports.How.AEGIS_FILE
                    val name = "akashic-codes-${t.name.lowercase()}-${day()}.${if (aegis) "json" else "txt"}"
                    val text = if (aegis) Exports.aegisJson(entries) else Exports.otpauthList(entries)
                    state.platform.saveFile(name, text.encodeToByteArray()) { ok ->
                        if (ok) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); done = t; state.say(scope, "Saved $name") }
                    }
                }
            }
        }
    }
    showing?.let { t -> CodeQrSheet(state, t, entries) { showing = null } }
}

/** The QR codes to scan, one at a time: Google's transfer codes, or one per account for Microsoft's. */
@Composable
private fun CodeQrSheet(state: AppState, t: Exports.CodeTarget, entries: List<com.arkhins.akashic.otp.OtpEntry>, onDismiss: () -> Unit) {
    val fit = remember(entries) { entries.filter { Exports.fits(t, it) } }
    val codes = remember(fit) {
        if (t.how == Exports.How.GOOGLE_QR) Exports.googleTransfer(fit).map { it to "" }
        else fit.map { com.arkhins.akashic.otp.OtpUri.build(it) to it.title + (if (it.account.isNotBlank() && it.account != it.title) " · ${it.account}" else "") }
    }
    var at by remember { mutableStateOf(0) }
    KitSheet("Scan in ${t.label}", Tint.CODE, Icons.Rounded.QrCode2, onDismiss) { close ->
        Text(t.steps.replaceFirstChar { it.uppercase() } + ".", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
        if (codes.isEmpty()) {
            Text("None of these codes fits ${t.label}.", style = MaterialTheme.typography.bodyLarge)
            return@KitSheet
        }
        val (link, label) = codes[at]
        val grid = remember(link) { state.platform.qrGrid(link) }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Black on white with a wide white edge, whatever the theme: that is what a camera reads.
            Box(Modifier.widthIn(max = 300.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(22.dp)) {
                if (grid != null) QrSquares(grid)
            }
            Text(
                if (t.how == Exports.How.GOOGLE_QR) "Code ${at + 1} of ${codes.size}" else "${at + 1} of ${codes.size} · $label",
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 14.dp),
            )
            Spacer(Modifier.height(16.dp))
            if (at < codes.size - 1) MainButton("Next code", Modifier.fillMaxWidth()) { at++ }
            else MainButton("Done", Modifier.fillMaxWidth()) { close {} }
            if (at > 0) TextButton({ at-- }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
                Text("Back", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** One app to export to: its own icon, its name and what it gets. */
@Composable
private fun ExportRow(icon: DrawableResource?, fallback: androidx.compose.ui.graphics.vector.ImageVector?, title: String, detail: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            if (icon != null) Image(painterResource(icon), title, Modifier.size(40.dp))
            else if (fallback != null) Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Tint.CODE.soft), contentAlignment = Alignment.Center) {
                Icon(fallback, null, Modifier.size(22.dp), tint = Tint.CODE.ink)
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = c.outline)
    }
}

/**
 * Before secrets leave the vault: a fingerprint, or the master password. The fingerprint is asked
 * for straight away when fingerprint unlock is on; the password is always there instead.
 */
@Composable
fun ProveItsYou(state: AppState, why: String, onDismiss: () -> Unit, /** The button's word: Export, Delete. */ action: String = "Export", onProven: () -> Unit) {
    val bio = remember { state.platform.biometrics?.takeIf { it.isOn() } }
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    KitSheet("Confirm it's you", Tint.DANGER, Icons.Rounded.Fingerprint, onDismiss, subtitle = why) { close ->
        fun fingerprint() {
            val b = bio ?: return
            scope.launch {
                val key = b.unlock()
                if (key != null && state.vault.checkKey(key)) close(onProven) else if (key != null) error = "That fingerprint doesn't open this vault."
            }
        }
        fun typed() {
            if (password.isEmpty() || busy) return
            busy = true
            scope.launch {
                val ok = state.vault.checkPassword(password.toCharArray())
                busy = false
                if (ok) { password = ""; close(onProven) } else error = "That isn't the master password."
            }
        }
        LaunchedEffect(Unit) { fingerprint() }
        PasswordField(password, { password = it; error = null }, "Master password", error = error, onDone = { typed() }, inCard = true)
        Spacer(Modifier.height(16.dp))
        MainButton(if (busy) "Checking…" else action, Modifier.fillMaxWidth(), enabled = password.isNotEmpty() && !busy, destructive = action == "Delete") { typed() }
        if (bio != null) TextButton({ fingerprint() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Fingerprint, null, Modifier.size(20.dp))
                Text("Use fingerprint", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
