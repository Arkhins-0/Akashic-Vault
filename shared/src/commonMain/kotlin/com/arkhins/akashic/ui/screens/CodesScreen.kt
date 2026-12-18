package com.arkhins.akashic.ui.screens

import androidx.compose.ui.layout.ContentScale
import com.arkhins.akashic.ui.components.sinkAway

import androidx.compose.ui.graphics.luminance

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn

import androidx.compose.ui.draw.alpha

import androidx.compose.ui.draw.rotate

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.material.icons.rounded.Support
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.ChevronRight
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.TileGrid
import com.arkhins.akashic.ui.components.GridTile
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenSearchDesktop
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.SettingsRow
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.VaultMark
import com.arkhins.akashic.ui.components.brandFill
import com.arkhins.akashic.ui.components.contentOn
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.ui.components.softCard
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ContentCopy
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.cardColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// The Codes tab, laid out like an authenticator: a big quiet card for the chosen account, with its
// code, a ring for the time left, the code that comes next and its recovery codes, over a grid of
// logos. Tags (Work, Personal…) filter both views. Recovery codes are inside each code's page.

/** The code a TOTP entry shows once this one runs out; null for counter-based codes. */
internal fun nextCode(e: OtpEntry, now: Long): String? =
    if (e.type != OtpType.TOTP) null else runCatching { Otp.code(e, now + e.period * 1000L) }.getOrNull()

internal fun currentCode(e: OtpEntry, now: Long): String = runCatching { Otp.code(e, now) }.getOrDefault("------")

internal const val HIDDEN = "••• •••"


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodesTab(state: AppState) {
    val entries by state.vault.entries.collectAsState()
    val settings by state.settings.state.collectAsState()
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var recoveryFor by remember { mutableStateOf<String?>(null) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val grid = settings.codesGrid
    val listState = rememberLazyGridState()

    // One clock for every card; codes and bars move together.
    var now by remember { mutableLongStateOf(nowMillis()) }
    LaunchedEffect(Unit) { while (true) { now = nowMillis(); delay(200) } }

    // Codes shown after a tap while "hide codes" is on, with when they hide again.
    val revealed = remember { mutableStateMapOf<String, Long>() }

    val tags = remember(entries) { entries.flatMap { it.tags }.distinct().sortedBy { it.lowercase() } }
    val shown = remember(entries, query, filter) {
        val q = query.trim()
        entries.filter { e ->
            (q.isEmpty() || e.issuer.contains(q, true) || e.account.contains(q, true)) &&
                (filter.isEmpty() || filter in e.tags)
        }
    }
    // A code added a moment ago is the one shown, not the first in the list.
    val newest = remember(shown, now / 60_000) { shown.filter { now - it.createdAt in 0 until JUST_ADDED_MS }.maxByOrNull { it.createdAt } }
    // Accounts of one platform are one stack. Their order holds still while the page is open, so
    // copying a code doesn't shuffle the stack under the finger; it is read again the next time.
    val recentAtOpen = remember { settings.recent }
    val sort = CodeSort.of(settings.codesSort)
    val stacks = remember(shown, now / 60_000, sort, settings.codesOrder) { sortStacks(stacksOf(shown, recentAtOpen, now), sort, settings.codesOrder) }
    var showSort by remember { mutableStateOf(false) }
    val platforms = remember(entries) { entries.map(::stackKey).distinct().size }
    // The account last looked at on each platform is the one its card shows, also after the app was closed.
    fun current(s: CodeStack): OtpEntry = settings.shownCodes.firstNotNullOfOrNull { id -> s.accounts.firstOrNull { it.id == id } } ?: s.accounts.first()
    /** Notes [e] as the account on show for its platform. */
    fun show(e: OtpEntry) = state.settings.shownCode(e.id, stacks.firstOrNull { s -> s.accounts.any { it.id == e.id } }?.accounts.orEmpty().map { it.id })
    // The card on top: the one tapped, a code just added, else the one looked at last.
    val selected = shown.firstOrNull { it.id == selectedId } ?: newest
        ?: settings.shownCodes.firstNotNullOfOrNull { id -> shown.firstOrNull { it.id == id } } ?: stacks.firstOrNull()?.let(::current)
    val selectedStack = selected?.let { sel -> stacks.firstOrNull { s -> s.accounts.any { it.id == sel.id } } }
    fun isNew(e: OtpEntry) = e.isFresh(now) && e.id !in settings.seenCodes
    // In the list, the page scrolls to a code just added (once for each one).
    LaunchedEffect(newest?.id, grid) {
        val n = newest ?: return@LaunchedEffect
        if (!grid) stacks.indexOfFirst { s -> s.accounts.any { it.id == n.id } }.takeIf { it >= 0 }?.let { listState.animateScrollToItem(it + 2) }
        else listState.animateScrollToItem(0)
    }

    fun copy(e: OtpEntry, next: Boolean = false) {
        val t = nowMillis()
        val code = (if (next) nextCode(e, t) else runCatching { Otp.code(e, t) }.getOrNull()) ?: return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, if (next) "Next code" else "Code", code)
        state.settings.used(e.id)
        // Copied once, it is no longer new, and stays that way.
        if (e.isFresh(t)) state.settings.seenCode(e.id)
        if (settings.hideCodes) revealed[e.id] = t + 10_000
    }
    fun nextCounter(e: OtpEntry) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.vault.update(e.copy(counter = e.counter + 1))
    }
    fun isHidden(e: OtpEntry) = settings.hideCodes && (revealed[e.id] ?: 0) < now

    com.arkhins.akashic.ui.components.PullRefresh(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (grid) GridCells.Adaptive(84.dp) else GridCells.Adaptive(340.dp),
            state = listState,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(if (grid) 4.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (grid) 6.dp else 8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    PageHeader(
                        "Codes",
                        subtitle = when (entries.size) {
                            0 -> "No codes yet"; 1 -> "1 account"
                            else -> if (platforms < entries.size) "${entries.size} accounts · $platforms platforms" else "${entries.size} accounts"
                        },
                        // The grid already insets 16dp.
                        inset = 16.dp,
                    ) {
                        // With codes, Add sits in the search row; with none, there's no search, so it stays here.
                        if (entries.isEmpty()) Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.primary)
                                .clickable { haptics.performHapticFeedback(HapticFeedbackType.LongPress); showAdd = true },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, "Add a code", Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                    }
                    if (entries.isNotEmpty()) {
                        Row(Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).padding(end = 8.dp)) { SearchField(query, "Search codes", { query = it }, Modifier) }
                            ViewToggle(grid) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                state.settings.update { it.copy(codesGrid = !grid) }
                            }
                            Spacer(Modifier.width(8.dp))
                            SearchSquare(Icons.Rounded.Add, "Add a code", main = true) { showAdd = true }
                        }
                        val options = listOf("" to "All") + tags.map { it to it }
                        if (options.size > 1) {
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) { options.forEach { (id, label) -> Chip(label, selected = filter == id, onClick = { filter = id }) } }
                        }
                    }
                }
            }
            if (entries.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(Icons.Rounded.Shield, "Add your first code", "Scan a site's QR code, or import from another app.")
                }
            } else if (shown.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(Icons.Rounded.Search, "Nothing found", "No code matches \"$query\".")
                }
            }
            if (grid) {
                if (selected != null) {
                    item(key = "hero", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.TopCenter) {
                            HeroCard(
                                state, selected, now, isHidden(selected), isNew(selected),
                                stack = selectedStack?.takeIf { it.accounts.size > 1 },
                                onGo = { to ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    show(to)
                                    selectedId = to.id
                                },
                                onCopy = { copy(selected) },
                                onCopyNext = { copy(selected, next = true) },
                                onOpen = { state.push(Screen.CodeView(selected.id)) },
                                onNextCounter = { nextCounter(selected) },
                                onRecovery = { recoveryFor = selected.id },
                            )
                        }
                    }
                    item(key = "all-label", span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 6.dp).sinkAway(), verticalAlignment = Alignment.CenterVertically) {
                            Text("All codes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            SortButton(sort) { showSort = true }
                        }
                    }
                }
                // One tile for a platform, with how many accounts it has when there are several.
                items(stacks, key = { it.key }) { s ->
                    val mine = s.key == selectedStack?.key
                    val e = if (mine && selected != null) selected else current(s)
                    LogoTile(
                        state, e, now, title = if (s.accounts.size > 1) s.name else e.title, count = s.accounts.size,
                        // A platform's tile wears its logo; one account's picture is for that account's card.
                        icon = if (s.accounts.size > 1) s.accounts.map { it.iconId }.distinct().singleOrNull().orEmpty() else e.iconId,
                        selected = mine, new = s.accounts.any(::isNew),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (mine) copy(e)
                            else {
                                selectedId = e.id
                                show(e)
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                        },
                        onLongClick = { state.push(Screen.CodeView(e.id)) },
                    )
                }
            } else {
                if (stacks.isNotEmpty()) item(key = "all-label", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp).sinkAway(), verticalAlignment = Alignment.CenterVertically) {
                        Text("All codes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        SortButton(sort) { showSort = true }
                    }
                }
                items(stacks, key = { it.key }) { s ->
                    val e = s.accounts.first()
                    if (s.accounts.size > 1) StackCard(
                        state, s, now, hidden = ::isHidden, new = ::isNew,
                        onCopy = { copy(it) }, onCopyNext = { copy(it, next = true) },
                        onOpen = { state.push(Screen.CodeView(it.id)) }, onNextCounter = ::nextCounter,
                    ) else CodeCard(
                        state = state,
                        entry = e,
                        now = now,
                        hidden = isHidden(e),
                        new = isNew(e),
                        onCopy = { copy(e) },
                        onCopyNext = { copy(e, next = true) },
                        onOpen = { state.push(Screen.CodeView(e.id)) },
                        onNextCounter = { nextCounter(e) },
                    )
                }
            }
        }

    }

    recoveryFor?.let { id -> RecoveryCodesSheet(state, id) { recoveryFor = null } }
    if (showSort) SortSheet(state) { showSort = false }

    if (showAdd) {
        val p = state.platform
        val scanScreen = p.scanScreen
        KitSheet("Add a code", Tint.CODE, Icons.Rounded.Add, { showAdd = false }) { close ->
            TileGrid(listOfNotNull(
                if (p.qrScanner != null) GridTile(Icons.Rounded.QrCodeScanner, Tint.CODE, "Scan", "With the camera") { close { state.push(Screen.Scanner) } } else null,
                if (scanScreen != null) GridTile(Icons.Rounded.ScreenSearchDesktop, Tint.CODE, "On screen", "A QR in another window") {
                    close {
                        scope.launch {
                            val text = scanScreen()
                            if (text == null) state.say(scope, "No QR code found on screen") else state.addFromQr(text, scope)
                        }
                    }
                } else null,
                GridTile(Icons.Rounded.Image, Tint.CODE, "QR image", "A screenshot or photo") {
                    close {
                        p.pickQrImage { r ->
                            when (r) {
                                is QrResult.Found -> state.addFromQr(r.text, scope)
                                QrResult.NotFound -> state.say(scope, "No QR code found in that image")
                                QrResult.Cancelled -> {}
                            }
                        }
                    }
                },
                GridTile(Icons.Rounded.Keyboard, Tint.CODE, "Type the key", "The site's setup key") { close { state.push(Screen.AddManual) } },
                GridTile(Icons.Rounded.Download, Tint.CODE, "Import", "From another app") { close { state.push(Screen.Import) } },
            ))
        }
    }
}

/** Switches between the big card with logos and the list of cards. Shows the view it will switch to. */
@Composable
private fun ViewToggle(grid: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(cardColor()).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (grid) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
            if (grid) "Show as a list" else "Show as a grid",
            Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The chosen account as a banner in its platform's colour, like an authenticator's grid view: the
 * logo and name in the middle, the account under them, the code big and split in two, then the
 * seconds left with a copy, and a line along the bottom edge that runs down with the time. A light
 * colour (Google's white, Snapchat's yellow) takes dark text. A tap copies; the arrow opens the page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroCard(
    state: AppState,
    entry: OtpEntry,
    now: Long,
    hidden: Boolean,
    new: Boolean,
    /** The platform's accounts when it has several: the card then shows them as a wheel to swipe through. */
    stack: CodeStack? = null,
    onGo: (OtpEntry) -> Unit = {},
    onCopy: () -> Unit,
    onCopyNext: () -> Unit,
    onOpen: () -> Unit,
    onNextCounter: () -> Unit,
    onRecovery: () -> Unit,
) {
    val name = stack?.name ?: entry.issuer.ifBlank { entry.title }
    val logo = rememberLogo(state, entry.iconId, name)
    val accounts = stack?.accounts.orEmpty()
    val index = accounts.indexOfFirst { it.id == entry.id }.coerceAtLeast(0)
    // +1 brings the account below to the middle, -1 the one above. Three or more go round.
    fun step(dir: Int) {
        val n = accounts.size
        if (n < 2) return
        val to = if (n > 2) ((index + dir) % n + n) % n else (index + dir).coerceIn(0, n - 1)
        if (to != index) onGo(accounts[to])
    }
    // The code dips as the account changes, so the eye sees it is another one.
    val codeAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(entry.id) { if (stack != null) { codeAlpha.snapTo(0.35f); codeAlpha.animateTo(1f, androidx.compose.animation.core.tween(240)) } }
    val swipe = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toPx() }
    val totp = entry.type == OtpType.TOTP
    val step = if (totp) now / 1000 / entry.period else 0L
    val code = remember(entry, step) { currentCode(entry, now) }
    val next = remember(entry, step) { nextCode(entry, now) }
    val left = Otp.remainingSeconds(entry.period, now)
    // The service's colour; for a picture you uploaded, the picture's own main colour.
    val fill = brandFill(logo.color ?: logo.brand?.color ?: MaterialTheme.colorScheme.primary)
    val on = fill.contentOn()
    val quiet = on.copy(alpha = 0.78f)
    val chip = on.copy(alpha = 0.12f)
    // The last seconds show in the code itself: it fades a little as it runs out.
    val ending = totp && left <= 5

    Column(
        Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(fill, lerp(fill, Color.Black, if (fill.luminance() > 0.55f) 0.05f else 0.10f))))
            // On a card with several accounts a drag that starts on it moves the accounts, not the page.
            .then(
                if (accounts.size > 1) Modifier.pointerInput(stack?.key, index, accounts.size) {
                    var moved = 0f
                    detectVerticalDragGestures(
                        onDragStart = { moved = 0f },
                        onDragEnd = { if (moved < -swipe) step(1) else if (moved > swipe) step(-1) },
                        onVerticalDrag = { change, dy -> change.consume(); moved += dy },
                    )
                } else Modifier,
            )
            .combinedClickable(onClick = onCopy, onLongClick = onOpen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, top = 10.dp).height(38.dp)) {
            if (new) NewTag(Modifier.align(Alignment.CenterStart), onColour = true, ink = on)
            Box(
                Modifier.align(Alignment.CenterEnd).size(38.dp).clip(RoundedCornerShape(12.dp)).background(chip).clickable(onClick = onOpen),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ChevronRight, "Open ${entry.title}", Modifier.size(22.dp), tint = on) }
        }
        // The platform: its logo in its own colours on a white circle, and its name, big, in the middle.
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            // A tap on a picture opens it.
            com.arkhins.akashic.ui.components.OpenableLogo(logo, name, 48.dp, Tint.CODE, ring = fill)
            Spacer(Modifier.width(12.dp))
            Text(
                name, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
                color = on, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val account = listOf(entry.title.takeIf { it != name }, entry.account.takeIf { it != entry.title && it != name }).filter { !it.isNullOrBlank() }.joinToString(" · ")
        // The same room whether the platform has one account or several, so every card is one size.
        Box(Modifier.fillMaxWidth().padding(top = 2.dp).height(WHEEL_HEIGHT), contentAlignment = Alignment.Center) {
        if (stack != null && accounts.size > 1) AccountWheel(stack.key, accounts, index, on, ::step)
        else if (account.isNotEmpty()) Text(
            account, style = MaterialTheme.typography.bodyMedium, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        }
        // The code, big and split in two.
        Text(
            if (hidden) HIDDEN else Otp.grouped(code),
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 50.sp, lineHeight = 56.sp, letterSpacing = 6.sp, fontWeight = FontWeight.Bold),
            color = if (ending) on.copy(alpha = 0.72f) else on, maxLines = 1, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp).alpha(codeAlpha.value),
        )
        Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // The time left, as a number only; the line along the bottom edge runs down with it.
            Text(
                if (totp) "${left}s" else "#${entry.counter}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = quiet, maxLines = 1,
            )
            if (next != null) {
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(chip).clickable(onClick = onCopyNext).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.SkipNext, "Next code", Modifier.size(14.dp), tint = on)
                    Spacer(Modifier.width(4.dp))
                    Text(if (hidden) HIDDEN else Otp.grouped(next), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp), color = on)
                }
            }
            Spacer(Modifier.weight(1f))
            // Shown only while the account has no recovery codes: once saved they live on its page.
            if (entry.backupCodes.isEmpty()) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(chip).clickable(onClick = onRecovery),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Support, "Add recovery codes", Modifier.size(20.dp), tint = on) }
                Spacer(Modifier.width(8.dp))
            }
            if (!totp) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(chip).clickable(onClick = onNextCounter),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Refresh, "Next code", Modifier.size(20.dp), tint = on) }
                Spacer(Modifier.width(8.dp))
            }
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(chip).clickable(onClick = onCopy),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.ContentCopy, "Copy the code", Modifier.size(20.dp), tint = on) }
        }
        // More accounts to swipe to: a chevron in the middle of this row, so the card is no taller for
        // it. With two the other one sits below, then above, and the chevron points to where it is.
        if (accounts.size > 1) {
            val down = accounts.size == 2 && index == 1
            SwipeChevron(on, down, Modifier.align(Alignment.TopCenter)) { step(if (down) -1 else 1) }
        }
        }
        // The time left, as a line along the bottom edge.
        if (totp) LinearProgressIndicator(
            progress = { Otp.remainingFraction(entry.period, now) },
            modifier = Modifier.fillMaxWidth().height(4.dp), color = on.copy(alpha = 0.9f), trackColor = on.copy(alpha = 0.2f),
            gapSize = 0.dp, drawStopIndicator = {},
        )
    }
}


/** A code keeps its "New" tag this long, or until it is first copied. */
private const val NEW_FOR_MS = 24 * 3_600_000L

/** Added within the last day: the only time a code can wear "New". */
internal fun OtpEntry.isFresh(now: Long) = createdAt > 0 && now - createdAt in 0 until NEW_FOR_MS

/** "New" on a code added in the last day and not yet copied. */
@Composable
internal fun NewTag(modifier: Modifier = Modifier, onColour: Boolean = false, ink: Color = Color.White) {
    val c = MaterialTheme.colorScheme
    Text(
        "New", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = if (onColour) ink else c.onPrimary, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(50)).background(if (onColour) ink.copy(alpha = 0.2f) else c.primary).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** One account in the grid: its logo, ringed with the time left when it's the chosen one, and its name. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogoTile(state: AppState, entry: OtpEntry, now: Long, title: String, count: Int, icon: String, selected: Boolean, new: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val name = entry.issuer.ifBlank { entry.title }
    val logo = rememberLogo(state, icon, if (count > 1) title else name)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(66.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                if (entry.type == OtpType.TOTP) {
                    CircularProgressIndicator(
                        progress = { Otp.remainingFraction(entry.period, now) },
                        modifier = Modifier.size(66.dp), color = c.primary, trackColor = c.primary.copy(alpha = 0.18f), strokeWidth = 3.dp,
                        gapSize = 0.dp,
                    )
                } else {
                    Box(Modifier.size(66.dp).border(3.dp, c.primary, CircleShape))
                }
            }
            BrandLogo(logo, name, if (selected) 52.dp else 58.dp, Tint.CODE, ring = c.background)
            // Beside the count on a stack, where it would otherwise sit under it.
            if (new) NewTag(if (count > 1) Modifier.align(Alignment.TopStart).offset(x = (-10).dp, y = (-2).dp) else Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-2).dp))
            // How many accounts this platform has, when it is more than one.
            if (count > 1) Text(
                "$count", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.onPrimary, maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).border(2.dp, c.background, CircleShape).padding(2.dp)
                    .clip(CircleShape).background(c.primary).widthIn(min = 18.dp).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title, style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = if (selected) c.primary else c.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * One account in the list, on a banner in its platform's colour with the logo printed large and
 * faint behind it: the logo and name, the code in the middle, then the time left and the next code.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CodeCard(
    state: AppState,
    entry: OtpEntry,
    now: Long,
    hidden: Boolean,
    new: Boolean,
    onCopy: () -> Unit,
    onCopyNext: () -> Unit,
    onOpen: () -> Unit,
    onNextCounter: () -> Unit,
) {
    val name = entry.issuer.ifBlank { entry.title }
    val logo = rememberLogo(state, entry.iconId, name)
    val totp = entry.type == OtpType.TOTP
    val step = if (totp) now / 1000 / entry.period else 0L
    val code = remember(entry, step) { currentCode(entry, now) }
    val next = remember(entry, step) { nextCode(entry, now) }
    val left = Otp.remainingSeconds(entry.period, now)
    val fill = brandFill(logo.color ?: logo.brand?.color ?: MaterialTheme.colorScheme.primary)
    val on = fill.contentOn()
    val quiet = on.copy(alpha = 0.78f)
    val chip = on.copy(alpha = 0.16f)

    // Compact: one line with the logo, the name and account, the code at the right; the time runs
    // out along the bottom edge.
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(fill, lerp(fill, Color.Black, 0.16f))))
            .combinedClickable(onClick = onCopy, onLongClick = onOpen),
    ) {
        CardWatermark(logo, name, on, Modifier.matchParentSize())
        Column {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(logo, name, 40.dp, Tint.CODE, ring = fill)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = on, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (new) { Spacer(Modifier.width(6.dp)); NewTag(onColour = true, ink = on) }
                    }
                    if (entry.account.isNotBlank() && entry.account != entry.title) {
                        Text(entry.account, style = MaterialTheme.typography.bodySmall, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        if (hidden) HIDDEN else Otp.grouped(code),
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 26.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold),
                        color = if (totp && left <= 5) on.copy(alpha = 0.72f) else on, maxLines = 1,
                    )
                    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!totp) Box(
                            Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(chip).clickable(onClick = onNextCounter),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Refresh, "Next code", Modifier.size(16.dp), tint = on) }
                        if (next != null) {
                            Spacer(Modifier.width(6.dp))
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).background(chip).clickable(onClick = onCopyNext).padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next code", Modifier.size(12.dp), tint = on)
                                Spacer(Modifier.width(3.dp))
                                Text(if (hidden) HIDDEN else Otp.grouped(next), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp), color = on)
                            }
                        }
                    }
                }
            }
            // The time left on the left, as a number only, and its line along the bottom edge.
            if (totp) {
                Text(
                    "${left}s", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = quiet, maxLines = 1,
                    modifier = Modifier.padding(start = 12.dp, bottom = 4.dp).width(40.dp), textAlign = TextAlign.Center,
                )
                LinearProgressIndicator(
                    progress = { Otp.remainingFraction(entry.period, now) },
                    modifier = Modifier.fillMaxWidth().height(3.dp), color = on.copy(alpha = 0.9f), trackColor = on.copy(alpha = 0.2f),
                    gapSize = 0.dp, drawStopIndicator = {},
                )
            }
        }
    }
}

/**
 * The platform's logo printed large, tilted and faint behind a card. It ends at three quarters of
 * the card's width, where the code begins, so the digits are never printed over it.
 */
@Composable
internal fun CardWatermark(logo: com.arkhins.akashic.ui.components.Logo, name: String, on: Color, modifier: Modifier, size: androidx.compose.ui.unit.Dp = 100.dp) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.clipToBounds()) {
        val box = Modifier.align(Alignment.CenterStart).offset(x = maxWidth * 0.75f - size, y = (-10).dp).size(size)
        val mark = box.rotate(-14f)
        when {
            logo.bitmap != null -> androidx.compose.foundation.Image(logo.bitmap, null, mark.alpha(0.18f).clip(RoundedCornerShape(36.dp)), contentScale = ContentScale.Crop)
            logo.brand != null -> Icon(logo.brand.icon, null, mark, tint = on.copy(alpha = 0.14f))
            else -> Box(box, contentAlignment = Alignment.Center) {
                Text(
                    name.trim().firstOrNull()?.uppercase() ?: "", color = on.copy(alpha = 0.14f), maxLines = 1,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = (size.value * 1.2f).sp, fontWeight = FontWeight.Black),
                    modifier = Modifier.wrapContentSize(unbounded = true).offset(y = 14.dp).rotate(-14f),
                )
            }
        }
    }
}

@Composable
fun ComingSoonTab(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, heading: String, body: String) {
    Page {
        PageHeader(title) { com.arkhins.akashic.ui.components.BigIcon(icon) }
        EmptyState(icon, heading, body)
    }
}
