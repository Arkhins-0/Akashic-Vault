package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ScreenSearchDesktop
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.otp.Base32
import com.arkhins.akashic.otp.NewKey
import com.arkhins.akashic.otp.NewKeys
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.otp.withKey
import com.arkhins.akashic.otp.withPreviousBack
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.GridTile
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PillAction
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.softCard
import com.arkhins.akashic.ui.components.tintCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A new key for a code that already has one: for when the site reset two-factor sign-in and showed
 * a new QR code. Three steps, each a sheet. First how the key comes in ([open]): the camera, a QR on
 * screen or in a picture, or the key typed. Then the new code, live, to type on the site, and the
 * say-so. Then the recovery codes, which a reset usually renews too.
 *
 * The account keeps its name, picture and tags, and the key it had stays with it until forgotten.
 * Lives on the code's page and on its edit page.
 */
@Composable
fun NewKeyFlow(state: AppState, id: String, open: Boolean, onClose: () -> Unit) {
    val entries by state.vault.entries.collectAsState()
    val entry = entries.firstOrNull { it.id == id } ?: return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var typed by remember(id, open) { mutableStateOf("") }
    /** The recovery sheet is open, after the key was replaced. */
    var recovery by remember(id) { mutableStateOf(false) }

    if (open) {
        val p = state.platform
        val scanScreen = p.scanScreen
        KitSheet("New key", Tint.CODE, Icons.Rounded.Key, onClose, subtitle = entry.title) { close ->
            Text(
                "For when ${entry.title} reset two-factor sign-in and showed a new QR code. The name, picture and tags stay.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            TileGrid(listOfNotNull(
                if (p.qrScanner != null) GridTile(Icons.Rounded.QrCodeScanner, Tint.CODE, "Scan", "With the camera") { close { state.push(Screen.ScanKey(id)) } } else null,
                if (scanScreen != null) GridTile(Icons.Rounded.ScreenSearchDesktop, Tint.CODE, "On screen", "A QR in another window") {
                    close {
                        scope.launch {
                            val text = scanScreen()
                            if (text == null) state.say(scope, "No QR code found on screen") else state.keyFromQr(id, text, scope)
                        }
                    }
                } else null,
                GridTile(Icons.Rounded.Image, Tint.CODE, "QR image", "A screenshot or photo") {
                    close {
                        p.pickQrImage { r ->
                            when (r) {
                                is QrResult.Found -> state.keyFromQr(id, r.text, scope)
                                QrResult.NotFound -> state.say(scope, "No QR code found in that image")
                                QrResult.Cancelled -> {}
                            }
                        }
                    }
                },
            ))
            Spacer(Modifier.height(14.dp))
            val read = remember(typed) { NewKeys.read(typed, entry) }
            VaultTextField(
                typed, { typed = it.trim() }, "Or paste the setup key", imeAction = ImeAction.Done,
                error = if (typed.isNotBlank() && read == null) "Keys use only the letters A–Z and the digits 2–7" else null,
            )
            Spacer(Modifier.height(14.dp))
            MainButton("Use this key", Modifier.fillMaxWidth(), enabled = read != null) {
                // Kept aside: the box empties as the sheet closes.
                val key = typed
                close { state.keyFromQr(id, key, scope) }
            }
        }
    }

    // The key that was read: its code, live, before it takes the old one's place.
    val pending = state.newKey?.takeIf { it.entryId == id }
    if (pending != null) NewKeyConfirm(state, entry, pending, onCancel = { state.newKey = null }) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        state.vault.update(entry.withKey(pending.draft, nowMillis()))
        state.newKey = null
        state.say(scope, "New key in use for ${entry.title}")
        recovery = true
    }

    if (recovery) RecoveryCodesSheet(state, id, replace = true, afterNewKey = true) { recovery = false }
}

/** The second step: the code the new key makes, to type on the site, and the button that puts the key in use. */
@Composable
private fun NewKeyConfirm(state: AppState, entry: OtpEntry, pending: NewKey, onCancel: () -> Unit, onReplace: () -> Unit) {
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val d = pending.draft
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(200) } }
    val preview = remember(d) { d.toEntry("", 0) }
    val totp = d.type == OtpType.TOTP
    val code = remember(preview, if (totp) now / 1000 / d.period else 0L) { currentCode(preview, now) }
    val same = Base32.normalize(d.secret) == Base32.normalize(entry.secret)
    // A QR that names another service: said, not refused, as sites name themselves in more than one way.
    val other = d.issuer.isNotBlank() && entry.issuer.isNotBlank() && stackKey(preview) != stackKey(entry)

    KitSheet("Use the new key?", Tint.CODE, Icons.Rounded.Key, onCancel, subtitle = entry.title) { close ->
        Row(
            Modifier.fillMaxWidth().tintCard(Tint.CODE, RoundedCornerShape(20.dp)).clickable { state.copy(scope, "New code", code) }.padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("New code", style = MaterialTheme.typography.labelLarge, color = Tint.CODE.ink)
                Text(
                    Otp.grouped(code),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold),
                    color = c.onSurface, maxLines = 1, softWrap = false,
                )
            }
            if (totp) Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { Otp.remainingFraction(d.period, now) },
                    modifier = Modifier.size(40.dp), color = Tint.CODE.color, trackColor = Tint.CODE.color.copy(alpha = 0.16f), strokeWidth = 4.dp,
                    gapSize = 0.dp, strokeCap = StrokeCap.Round,
                )
                Text("${Otp.remainingSeconds(d.period, now)}", style = MaterialTheme.typography.labelMedium, color = Tint.CODE.ink)
            }
            Box(Modifier.padding(start = 10.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerLowest.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ContentCopy, "Copy the new code", Modifier.size(20.dp), tint = Tint.CODE.ink)
            }
        }
        if (!same) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Type it on the site to finish the reset. The key in use now is kept, so this can be put back.",
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            )
        }
        if (same) {
            Spacer(Modifier.height(12.dp))
            SoftNote("This is the key already in use. Nothing would change.", Tint.KEYSTORE)
        } else if (other) {
            Spacer(Modifier.height(12.dp))
            SoftNote("This QR code is for ${listOf(d.issuer, d.account).filter { it.isNotBlank() }.joinToString(" · ")}, not ${entry.title}.", Tint.PROJECT)
        }
        Spacer(Modifier.height(18.dp))
        MainButton("Use the new key", Modifier.fillMaxWidth(), enabled = !same) { close(onReplace) }
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) { Text("Cancel", fontWeight = FontWeight.Bold) }
    }
}

/**
 * The account's key as a row of its edit form, a line of dots like a password: the eye shows it
 * (a tap on it then copies it), the pencil takes a new one from the site.
 */
@Composable
fun KeyFormRow(state: AppState, entry: OtpEntry, onChange: () -> Unit) {
    val scope = rememberCoroutineScope()
    var shown by remember(entry.id, entry.secret) { mutableStateOf(false) }
    FormRow(Icons.Rounded.Key, Tint.CODE, "Key", trailing = {
        SectionAction(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide the key" else "Show the key", Tint.CODE) { shown = !shown }
        SectionAction(Icons.Rounded.Edit, "Change the key", Tint.CODE) { onChange() }
    }) {
        Text(
            if (shown) entry.secret.chunked(4).joinToString(" ") else "•••• •••• •••• ••••",
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (shown) 4 else 1, overflow = TextOverflow.Ellipsis,
            modifier = if (shown) Modifier.clickable { state.copy(scope, "Key", entry.secret) } else Modifier,
        )
    }
}

/**
 * Shown on a code's page while it still holds the key it had before: the old key's code for the
 * site that didn't take the new one, a way back, and a way to forget the old key for good.
 */
@Composable
fun PreviousKeyCard(state: AppState, entry: OtpEntry, now: Long, modifier: Modifier = Modifier) {
    val old = entry.previous ?: return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    var forget by remember(entry.id) { mutableStateOf(false) }
    val was = remember(old) { entry.copy(secret = old.secret, type = old.type, algorithm = old.algorithm, digits = old.digits, period = old.period, counter = old.counter) }
    val oldCode = remember(was, if (old.type == OtpType.TOTP) now / 1000 / old.period else 0L) { currentCode(was, now) }

    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(Tint.KEYSTORE, RoundedCornerShape(22.dp))) {
        Row(Modifier.fillMaxWidth().clickable { state.copy(scope, "Old code", oldCode) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            TintTile(Icons.Rounded.History, Tint.KEYSTORE, 48.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                Text("Old key kept", style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("In case the site didn't take the new one", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(Otp.grouped(oldCode), style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.sp), color = Tint.KEYSTORE.ink, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillAction(Icons.AutoMirrored.Rounded.Undo, "Put back", Tint.KEYSTORE, Modifier.weight(1f)) {
                state.vault.update(entry.withPreviousBack(nowMillis()))
                state.say(scope, "The old key is in use again")
            }
            PillAction(Icons.Rounded.DeleteOutline, "Forget it", Tint.KEYSTORE, Modifier.weight(1f)) { forget = true }
        }
    }

    if (forget) ConfirmSheet(
        "Forget the old key?", "Do this once ${entry.title} takes the new codes. The old key can't be brought back after.",
        "Forget the old key", Icons.Rounded.DeleteOutline, onCancel = { forget = false },
    ) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        state.vault.update(entry.copy(previous = null))
        forget = false
        state.say(scope, "Old key forgotten")
    }
}
