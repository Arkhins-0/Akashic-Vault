package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Support
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.PillAction
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.brandFill
import com.arkhins.akashic.ui.components.contentOn
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.ui.components.softCard
import kotlinx.coroutines.delay

/**
 * One 2FA account, opened from the Codes tab. The platform's own card leads, in its colour: logo,
 * name, account, the code as big as it goes, the time left as a ring and a Copy. Under it, what
 * kind of code it is as three small tiles, then its recovery codes on a card of their own. The
 * pencil edits the name, picture and tags.
 */
@Composable
fun CodeViewScreen(state: AppState, id: String) {
    val entries by state.vault.entries.collectAsState()
    val settings by state.settings.state.collectAsState()
    val entry = entries.firstOrNull { it.id == id }
    if (entry == null) { LaunchedEffect(Unit) { state.popIf(Screen.CodeView(id)) }; return }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme

    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(200) } }
    // With "hide codes" on, the code shows for a few seconds after a tap.
    var revealedUntil by remember(id) { mutableLongStateOf(0L) }
    val hidden = settings.hideCodes && revealedUntil < now
    /** The recovery codes are dots until shown. */
    var codesShown by remember(id) { mutableStateOf(false) }
    /** The recovery sheet: null closed, false to add, true to replace the saved ones. */
    var recoverySheet by remember { mutableStateOf<Boolean?>(null) }

    // The platform's other accounts, when it has any: the card then switches between them.
    val stack = remember(entries, id) { stacksOf(entries, emptyList(), 0L).firstOrNull { s -> s.accounts.any { it.id == id } }?.takeIf { it.accounts.size > 1 } }
    var accountsOpen by remember(id) { mutableStateOf(false) }
    val accounts = stack?.accounts.orEmpty()
    val at = accounts.indexOfFirst { it.id == id }.coerceAtLeast(0)
    // +1 moves the page to the account below, -1 to the one above. Three or more go round.
    fun step(dir: Int) {
        val n = accounts.size
        if (n < 2) return
        val to = if (n > 2) ((at + dir) % n + n) % n else (at + dir).coerceIn(0, n - 1)
        if (to == at) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.replaceTop(Screen.CodeView(accounts[to].id))
    }

    val totp = entry.type == OtpType.TOTP
    // The account on this page is the one its platform's card opens on next time.
    LaunchedEffect(id) { state.settings.shownCode(id, accounts.map { it.id }) }

    fun copy(nextOne: Boolean = false) {
        val t = nowMillis()
        val value = (if (nextOne) nextCode(entry, t) else runCatching { Otp.code(entry, t) }.getOrNull()) ?: return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, if (nextOne) "Next code" else "Code", value)
        state.settings.used(entry.id)
        if (entry.isFresh(t)) state.settings.seenCode(entry.id)
        revealedUntil = t + 10_000
    }

    Page {
        TopBar({ state.pop() }) { ToolbarAction(Icons.Rounded.Edit, "Edit") { state.push(Screen.EditCode(id)) } }

        CodeHero(
            state, entry, stack, at, now, hidden,
            onStep = ::step, onAccounts = { accountsOpen = true },
            onCopy = { copy() }, onCopyNext = { copy(nextOne = true) },
            onNextCounter = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                state.vault.update(entry.copy(counter = entry.counter + 1))
            },
        )

        // After a new key: the old one, until it is forgotten.
        PreviousKeyCard(state, entry, now, Modifier.padding(top = 4.dp))

        // What kind of code it is, as three small tiles.
        StatTiles(
            listOf(
                if (totp) Stat(Icons.Rounded.Timer, Tint.CODE, "${entry.period} s", "New code") else Stat(Icons.Rounded.Tag, Tint.CODE, "${entry.counter}", "Counter"),
                Stat(Icons.Rounded.Pin, Tint.CODE, "${entry.digits}", "Digits"),
                Stat(Icons.Rounded.Shield, Tint.CODE, entry.algorithm.label, "Algorithm"),
            ),
            Modifier.padding(top = 6.dp), words = true,
        )
        if (entry.tags.isNotEmpty()) ChipRow(FormPadding.padding(top = 6.dp)) { entry.tags.forEach { Chip(it, Tint.CODE) } }

        // The recovery codes, on one card: how many are left, the codes, and what can be done with them.
        val saved = entry.backupCodes.isNotEmpty()
        val unused = entry.backupLeft
        if (saved && unused <= 2) {
            Spacer(Modifier.height(6.dp))
            SoftNote(if (unused == 0) "Every code is used. Make new ones in ${entry.title}." else "Only $unused left. Make new ones in ${entry.title} soon.", Tint.PROJECT)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn().softCard(Tint.RECOVERY, RoundedCornerShape(22.dp))) {
            Row(
                Modifier.fillMaxWidth().then(if (saved) Modifier else Modifier.clickable { recoverySheet = false }).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TintTile(Icons.Rounded.Support, Tint.RECOVERY, 48.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                    Text("Recovery codes", style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (saved) "$unused of ${entry.backupCodes.size} left" else "None saved",
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (saved) SectionAction(if (codesShown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (codesShown) "Hide the codes" else "Show the codes", Tint.RECOVERY) { codesShown = !codesShown }
                else SectionAction(Icons.Rounded.Add, "Add recovery codes", Tint.RECOVERY) { recoverySheet = false }
            }
            if (saved) {
                // How many are left, as a line that runs down as they are used.
                LinearProgressIndicator(
                    progress = { unused / entry.backupCodes.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(5.dp).clip(CircleShape),
                    color = Tint.RECOVERY.color, trackColor = Tint.RECOVERY.soft, gapSize = 0.dp, drawStopIndicator = {},
                )
                RecoveryCodeList(state, entry, codesShown, Modifier.padding(top = 4.dp), card = false)
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (unused > 0) PillAction(Icons.Rounded.ContentCopy, "Copy unused", Tint.RECOVERY, Modifier.weight(1f)) {
                        state.copy(scope, "Unused recovery codes", entry.backupCodes.filter { it.usedAt == 0L }.joinToString("\n") { it.code })
                    }
                    PillAction(Icons.Rounded.Autorenew, "Replace", Tint.RECOVERY, Modifier.weight(1f)) { recoverySheet = true }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    recoverySheet?.let { replace -> RecoveryCodesSheet(state, id, replace = replace) { recoverySheet = null } }
    // A key scanned for this account from its edit page lands here if that page was left.
    NewKeyFlow(state, id, open = false) {}
    // A tap on another account moves this page to it, without going back to the list.
    if (accountsOpen && stack != null) AccountsSheet(stack, id, now, settings.hideCodes, onPick = { state.replaceTop(Screen.CodeView(it.id)) }) { accountsOpen = false }
}

/**
 * The top of a code's page: the platform's card in its own colour, as on the Codes tab but with
 * room to breathe. Logo and name in the middle; the account, or the platform's accounts as a wheel
 * to swipe through; the code; then the time left as a ring, the code that comes next, and Copy.
 * A tap anywhere copies. With several accounts a drag up or down on the card moves to the next.
 */
@Composable
private fun CodeHero(
    state: AppState, entry: OtpEntry, stack: CodeStack?, at: Int, now: Long, hidden: Boolean,
    onStep: (Int) -> Unit, onAccounts: () -> Unit, onCopy: () -> Unit, onCopyNext: () -> Unit, onNextCounter: () -> Unit,
) {
    val name = stack?.name ?: entry.issuer.ifBlank { entry.title }
    val logo = rememberLogo(state, entry.iconId, name)
    val accounts = stack?.accounts.orEmpty()
    // The service's colour; for a picture you uploaded, the picture's own main colour.
    val fill = brandFill(logo.color ?: logo.brand?.color ?: MaterialTheme.colorScheme.primary)
    val on = fill.contentOn()
    val quiet = on.copy(alpha = 0.78f)
    val chip = on.copy(alpha = 0.12f)

    val totp = entry.type == OtpType.TOTP
    val step = if (totp) now / 1000 / entry.period else 0L
    val code = remember(entry, step) { currentCode(entry, now) }
    val next = remember(entry, step) { nextCode(entry, now) }
    val left = Otp.remainingSeconds(entry.period, now)
    // The last seconds show in the code itself: it fades a little as it runs out.
    val ending = totp && left <= 5
    // The code dips as the account changes, so the eye sees it is another one.
    val codeAlpha = remember { Animatable(1f) }
    LaunchedEffect(entry.id) { if (stack != null) { codeAlpha.snapTo(0.35f); codeAlpha.animateTo(1f, tween(240)) } }
    val swipe = with(LocalDensity.current) { 22.dp.toPx() }

    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(fill, lerp(fill, Color.Black, if (fill.luminance() > 0.55f) 0.05f else 0.10f))))
                // A drag that starts on the card moves the accounts, not the page.
                .then(
                    if (accounts.size > 1) Modifier.pointerInput(stack?.key, at, accounts.size) {
                        var moved = 0f
                        detectVerticalDragGestures(
                            onDragStart = { moved = 0f },
                            onDragEnd = { if (moved < -swipe) onStep(1) else if (moved > swipe) onStep(-1) },
                            onVerticalDrag = { change, dy -> change.consume(); moved += dy },
                        )
                    } else Modifier,
                )
                .clickable(onClick = onCopy),
        ) {
            val roomy = maxWidth >= 310.dp
            // The logo again, large and faint, off the top corner.
            val mark = Modifier.align(Alignment.TopEnd).offset(x = 46.dp, y = (-34).dp).size(190.dp).rotate(-14f)
            if (logo.bitmap != null) Image(logo.bitmap, null, mark.alpha(0.10f).clip(RoundedCornerShape(56.dp)), contentScale = ContentScale.Crop)
            else logo.brand?.let { Icon(it.icon, null, mark, tint = on.copy(alpha = 0.07f)) }

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(26.dp))
                com.arkhins.akashic.ui.components.OpenableLogo(logo, name, 72.dp, Tint.CODE, ring = fill)
                Text(
                    name, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
                    color = on, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
                if (stack != null && accounts.size > 1) {
                    // The accounts above and below this one; the chevron at the side says there are more.
                    Box(Modifier.fillMaxWidth().height(WHEEL_HEIGHT)) {
                        AccountWheel(stack.key, accounts, at, on, onStep, Modifier.padding(horizontal = 28.dp), onMiddle = onAccounts)
                        val down = accounts.size == 2 && at == 1
                        SwipeChevron(on, down, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) { onStep(if (down) -1 else 1) }
                    }
                } else {
                    val account = listOf(entry.title.takeIf { it != name }, entry.account.takeIf { it != entry.title && it != name }).filter { !it.isNullOrBlank() }.joinToString(" · ")
                    if (account.isNotEmpty()) AccountText(
                        account, MaterialTheme.typography.bodyLarge, quiet,
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp), TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                }
                // The code, as big as it fits: six digits large, longer ones a size down.
                val size = if (code.length <= 6) 54 else 40
                Text(
                    if (hidden) HIDDEN else Otp.grouped(code),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = size.sp, lineHeight = (size + 6).sp, letterSpacing = 6.sp, fontWeight = FontWeight.Bold),
                    color = if (ending) on.copy(alpha = 0.72f) else on, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp).alpha(codeAlpha.value),
                )
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (totp) {
                        // The time left: a ring that runs down, the seconds inside it.
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                progress = { Otp.remainingFraction(entry.period, now) },
                                modifier = Modifier.size(48.dp), color = on, trackColor = on.copy(alpha = 0.16f), strokeWidth = 5.dp,
                                gapSize = 0.dp, strokeCap = StrokeCap.Round,
                            )
                            Text("$left", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = on)
                        }
                    } else {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(chip).clickable(onClick = onNextCounter),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Refresh, "Next code", Modifier.size(24.dp), tint = on) }
                    }
                    Spacer(Modifier.width(10.dp))
                    if (next != null) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(chip).clickable(onClick = onCopyNext).padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.SkipNext, "Next code", Modifier.size(16.dp), tint = on)
                            Spacer(Modifier.width(5.dp))
                            Text(if (hidden) HIDDEN else Otp.grouped(next), style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp), color = on, maxLines = 1)
                        }
                    } else if (!totp) {
                        Text("#${entry.counter}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = quiet, maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    // The one main action, in the card's own ink.
                    Row(
                        Modifier.height(48.dp).clip(RoundedCornerShape(16.dp)).background(on).clickable(onClick = onCopy).padding(horizontal = if (roomy) 18.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, "Copy the code", Modifier.size(20.dp), tint = fill)
                        if (roomy) {
                            Spacer(Modifier.width(8.dp))
                            Text("Copy", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = fill, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
