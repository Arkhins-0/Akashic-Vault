package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.ConfirmSheet
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.PasswordHealth
import com.arkhins.akashic.vault.Reuse
import com.arkhins.akashic.vault.Sites
import kotlinx.coroutines.delay

/** The one line that says where else a password is: "Also on Netflix, Spotify". */
internal fun reuseTitle(r: Reuse): String =
    if (r.strong) "Also on " + r.others.take(2).joinToString(", ") + (if (r.others.size > 2) " +${r.others.size - 2}" else "")
    else "Same as another account here"

/**
 * One site's folder: every account saved for it, the ones with a passkey, and its 2FA codes.
 * Copies of the same account can be merged into one login here.
 */
@Composable
fun SiteScreen(state: AppState, key: String) {
    val logins by state.vault.logins.collectAsState()
    val codes by state.vault.entries.collectAsState()
    val site = remember(logins, key) { Sites.groups(logins).firstOrNull { it.key == key } }
    if (site == null) { LaunchedEffect(Unit) { state.popIf(Screen.Site(key)) }; return }
    val reuse = remember(logins) { Sites.reuse(logins) }
    val copies = remember(site) { Sites.duplicates(site) }
    val twoFa = remember(codes, site) { codes.filter { Sites.matches(site, it.issuer) }.sortedBy { it.account.lowercase() } }
    var merging by remember { mutableStateOf(false) }
    var recoveryFor by remember { mutableStateOf<String?>(null) }
    var reuseOf by remember { mutableStateOf<LoginItem?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var now by remember { mutableLongStateOf(nowMillis()) }
    if (twoFa.isNotEmpty()) LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(500) } }

    val web = site.places.firstOrNull { it != "Android app" }
    val pictured = site.logins.firstOrNull { it.iconId.isNotBlank() }
    val passkeys = site.logins.filter { it.passkey }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Add, "Add an account") {
                state.push(Screen.LoginEdit(null, url = site.logins.firstOrNull { it.url.isNotBlank() }?.url.orEmpty(), name = site.title))
            }
        }
        // A site with 2FA opens on its live codes, as the Codes tab shows them; hold one for its page.
        if (twoFa.isEmpty()) DetailHeader("Passwords", site.title, site.places.joinToString(" · ").ifBlank { null }, Tint.LOGIN) {
            HeaderTile(state, pictured?.iconId.orEmpty(), web ?: site.title, Tint.LOGIN, null)
        } else {
            // One card; with more than one code on the site, swipe it sideways for the next.
            val pager = rememberPagerState { twoFa.size }
            LaunchedEffect(pager) {
                snapshotFlow { pager.currentPage }.drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            }
            HorizontalPager(pager, Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, userScrollEnabled = twoFa.size > 1) { i ->
                val e = twoFa[i]
                LoginCodeCard(
                    state, site.title, listOf(e.account, web.orEmpty()).filter { it.isNotBlank() }.distinct().joinToString(" · "),
                    e.iconId.ifBlank { pictured?.iconId.orEmpty() }, e, now,
                    onCopy = { code -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.copy(scope, "Code", code) },
                    onOpen = { state.push(Screen.CodeView(e.id)) },
                )
            }
            if (twoFa.size > 1) {
                // Which code is showing: a dot each, the current one long.
                Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    repeat(twoFa.size) { i ->
                        val on = pager.currentPage == i
                        val w by androidx.compose.animation.core.animateDpAsState(if (on) 18.dp else 7.dp)
                        Box(
                            Modifier.padding(horizontal = 3.dp).size(width = w, height = 7.dp).clip(CircleShape)
                                .background(if (on) Tint.CODE.color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                                .clickable { scope.launch { pager.animateScrollToPage(i) } },
                        )
                    }
                }
            }
        }
        if (copies.isNotEmpty()) {
            val n = copies.sumOf { it.size }
            Group {
                row {
                    LinkRow(
                        Icons.Rounded.CallMerge, Tint.API, "Saved $n times",
                        copies.joinToString(", ") { it.first().username.ifBlank { "No username" } },
                        value = "Merge", onClick = { merging = true },
                    )
                }
            }
        }

        Section(if (site.logins.size == 1) "Password" else "Passwords")
        Group {
            site.logins.forEach { l ->
                val r = reuse[l.id]
                row {
                    AccountRow(
                        icon = Icons.Rounded.Person,
                        title = l.username.ifBlank { "No username" },
                        line = Sites.places(l).joinToString(" · "),
                        twoFa = l.totp.isNotBlank(),
                        warn = when { PasswordHealth.isWeak(l.password) -> "Weak"; r == null -> null; r.strong -> "Reused"; else -> "Same password" },
                        onWarn = if (r != null) ({ reuseOf = l }) else null,
                    ) { state.push(Screen.LoginDetail(l.id)) }
                }
            }
        }

        if (passkeys.isNotEmpty()) {
            Section(if (passkeys.size == 1) "Passkey" else "Passkeys")
            Group {
                passkeys.forEach { l ->
                    row {
                        AccountRow(Icons.Rounded.Fingerprint, l.username.ifBlank { "No username" }, "Kept by the device that made it", twoFa = false, warn = null, onWarn = null) {
                            state.push(Screen.LoginDetail(l.id))
                        }
                    }
                }
            }
        }

        val withBackups = twoFa.filter { it.backupCodes.isNotEmpty() }
        if (withBackups.isNotEmpty()) {
            Section("Recovery codes")
            Group {
                withBackups.forEach { e ->
                    row {
                        LinkRow(Icons.Rounded.VpnKey, Tint.RECOVERY, e.account.ifBlank { e.title }, "${e.backupLeft} of ${e.backupCodes.size} left") { recoveryFor = e.id }
                    }
                }
            }
        }
    }

    reuseOf?.let { l -> ReuseSheet(state, l, logins) { reuseOf = null } }
    recoveryFor?.let { id -> RecoveryCodesSheet(state, id) { recoveryFor = null } }
    if (merging) {
        val n = copies.sumOf { it.size }
        ConfirmSheet(
            title = "Merge $n copies?",
            body = "One login stays for each account, with every address, the 2FA key and the notes. The other copies are removed.",
            confirm = "Merge", icon = Icons.Rounded.CallMerge, danger = false,
            onCancel = { merging = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            copies.forEach { same ->
                val kept = state.vault.saveLogin(Sites.merged(same))
                same.filter { it.id != kept.id }.forEach { state.vault.delete(it.id) }
            }
            merging = false
            state.say(scope, "Merged")
        }
    }
}

/** An account in a site's folder: who, where, and a tag when the password needs a look. */
@Composable
private fun AccountRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    line: String,
    twoFa: Boolean,
    warn: String?,
    onWarn: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(icon, Tint.LOGIN, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (twoFa) { Spacer(Modifier.width(6.dp)); MiniTag("2FA", Tint.CODE) }
            }
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (warn != null) {
            Box(Modifier.clip(RoundedCornerShape(50)).then(if (onWarn != null) Modifier.clickable(onClick = onWarn) else Modifier)) { WarnTag(warn) }
        } else Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = c.outline)
    }
}

/** A site's 2FA code, live. A tap copies it; the key button opens its recovery codes. */
@Composable
private fun CodeRow(e: OtpEntry, now: Long, onRecovery: (() -> Unit)?, onCopy: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val live = e.type == OtpType.TOTP
    val code = if (live) runCatching { Otp.code(e, now) }.getOrDefault("") else ""
    val left = Otp.remainingSeconds(e.period, now)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .then(if (code.isNotEmpty()) Modifier.clickable { onCopy(code) } else Modifier)
            .padding(start = 14.dp, end = if (onRecovery != null) 4.dp else 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(Icons.Rounded.Shield, Tint.CODE, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Text(e.account.ifBlank { e.title }, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            e.backupSummary()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (code.isNotEmpty()) {
            Text(
                Otp.grouped(code), style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                color = if (left <= 5) c.error else Tint.CODE.color,
            )
        }
        if (onRecovery != null) IconButton(onRecovery) { Icon(Icons.Rounded.VpnKey, "Recovery codes", Modifier.size(20.dp), tint = Tint.RECOVERY.ink) }
    }
}

/** Where else a login's password is used: the other logins, each a tap away. */
@Composable
fun ReuseSheet(state: AppState, login: LoginItem, logins: List<LoginItem>, onDismiss: () -> Unit) {
    val others = remember(login, logins) { Sites.sharing(login, logins).sortedBy { it.title.lowercase() } }
    val c = MaterialTheme.colorScheme
    KitSheet("Same password", Tint.API, Icons.Rounded.WarningAmber, onDismiss) { close ->
        Text(
            if (others.size == 1) "1 other login uses it. A leak of one opens both." else "${others.size} other logins use it. A leak of one opens them all.",
            style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
            others.forEach { o ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { close { state.push(Screen.LoginDetail(o.id)) } }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ItemLogo(state, o.iconId, Sites.places(o).firstOrNull { it != "Android app" } ?: o.title, Category.PASSWORDS, 36)
                    Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        Text(o.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (o.username.isNotBlank()) Text(o.username, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = c.outline)
                }
            }
        }
    }
}
