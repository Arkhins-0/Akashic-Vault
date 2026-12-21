package com.arkhins.akashic.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Flip
import com.arkhins.akashic.ui.components.growIn
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.CardSort
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Category as KindIcon
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BrandCatalog
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.IconSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PillAction
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.brandFill
import com.arkhins.akashic.ui.components.contentOn
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.vault.AccountKinds
import com.arkhins.akashic.vault.Bank
import com.arkhins.akashic.vault.BankAccountItem
import com.arkhins.akashic.vault.Banks
import com.arkhins.akashic.vault.CardItem
import com.arkhins.akashic.vault.CardKinds
import com.arkhins.akashic.vault.CardNetwork
import com.arkhins.akashic.vault.Cards
import com.arkhins.akashic.vault.Ifsc

// ---- a bank's picture and colour ----

/**
 * The name the logo catalog knows a bank by: the bank's own logo when the app carries it, nothing
 * for a bank it knows without one (so a look-alike service name can't lend its logo), and the
 * typed name for anything else, which may be a card company the catalog has (a wallet, a fintech).
 */
private fun logoName(bank: String, known: Bank?): String = when {
    known == null -> bank
    known.brand.isNotEmpty() -> known.brand
    else -> ""
}

/** A bank's colour as a fill: your picture's own colour, the bank's, a known company's, else the kind's. */
@Composable
fun bankFill(state: AppState, iconId: String, bank: String, tint: Tint): Color {
    val known = remember(bank) { Banks.find(bank) }
    val logo = rememberLogo(state, iconId, logoName(bank, known))
    val color = when {
        logo.bitmap != null && logo.color != null -> logo.color
        known != null && known.hex != 0L -> Color(known.hex)
        logo.color != null -> logo.color
        else -> tint.solid
    }
    return brandFill(color)
}

/**
 * A bank's picture: the uploaded one, its logo on a white disc, or for a bank the app has no logo
 * for, its short name in the bank's colour. With [on] (the colour it sits on, as on a card's face)
 * the disc is white and the letters take that colour, so it never melts into the card.
 */
@Composable
fun BankLogo(state: AppState, iconId: String, bank: String, size: Dp, tint: Tint, fallback: ImageVector, shape: Shape = CircleShape, on: Color? = null) {
    val known = remember(bank) { Banks.find(bank) }
    val logo = rememberLogo(state, iconId, logoName(bank, known))
    val fill = if (known != null && known.hex != 0L) Color(known.hex) else tint.solid
    val coloured = com.arkhins.akashic.ui.components.rememberColorLogo(logo.brand)
    when {
        // In a list a bank's logo goes white on the bank's colour, like the banks with letters, so
        // a row of banks reads as one set and none is a white disc lost on a white card. A bank whose
        // logo the app has in its own colours shows that instead.
        logo.bitmap == null && logo.brand != null && coloured == null && on == null && known != null && known.hex != 0L -> {
            Box(Modifier.size(size).clip(shape).background(fill), contentAlignment = Alignment.Center) {
                Icon(logo.brand.icon, null, Modifier.size(size * 0.54f), tint = fill.contentOn())
            }
        }
        logo.bitmap != null || logo.brand != null -> BrandLogo(logo, bank, size, tint, shape)
        known != null || bank.isNotBlank() -> {
            val letters = known?.mark ?: bank.trim().take(1).uppercase()
            val back = if (on != null) Color.White else fill
            val ink = if (on != null) on.takeIf { it.contentOn() == Color.White } ?: Color(0xFF1A1418) else fill.contentOn()
            Box(Modifier.size(size).clip(shape).background(back), contentAlignment = Alignment.Center) {
                val scale = when (letters.length) { 1 -> 0.46f; 2 -> 0.38f; 3 -> 0.31f; else -> 0.25f }
                Text(
                    letters, color = ink, maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * scale).sp, lineHeight = (size.value * 0.5f).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.sp),
                )
            }
        }
        else -> {
            val back = if (on != null) on.contentOn().copy(alpha = 0.18f) else tint.soft
            Box(Modifier.size(size).clip(shape).background(back), contentAlignment = Alignment.Center) {
                Icon(fallback, null, Modifier.size(size * 0.52f), tint = if (on != null) on.contentOn() else tint.ink)
            }
        }
    }
}

/** The card scheme's mark in [color]: its logo when the app carries it, else its name as lettering. */
@Composable
fun NetworkMark(network: CardNetwork?, color: Color, size: Dp = 40.dp) {
    if (network == null) return
    val brand = remember(network) { network.brand.takeIf { it.isNotEmpty() }?.let(BrandCatalog::bySlug) }
    if (brand != null) Icon(brand.icon, network.label, Modifier.size(size), tint = color)
    else Text(network.label, color = color, maxLines = 1, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic))
}

// ---- the card itself ----

/** "Expired" or "Expires soon" for a card whose date has passed or is within three months; null otherwise. */
internal fun CardItem.expiryWarning(now: Long): String? = when (expiryTag(now)) { "Expired" -> "Expired"; "Soon" -> "Expires soon"; else -> null }

/** A small "Soon" (amber) or "Expired" (red) pill beside an expiry. */
@Composable
internal fun ExpiryPill(tag: String, onCard: Boolean = false) {
    val red = tag == "Expired"
    Text(
        tag, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1,
        color = if (onCard) (if (red) Color(0xFFBE123C) else Color(0xFFB45309)) else (if (red) Tint.DANGER.ink else Tint.API.ink),
        modifier = Modifier.padding(start = 5.dp).clip(CircleShape).background(if (onCard) Color.White else if (red) Tint.DANGER.soft else Tint.API.soft)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * A card drawn as the card: its bank's colour as a gradient, the bank's logo and name, a tag for
 * each kind it is, the gold chip and the contactless mark, the number (all but the last four
 * digits as dots until [shown]), the name on it, valid from and thru, and its scheme.
 */
@Composable
fun CardFace(state: AppState, card: CardItem, modifier: Modifier = Modifier, shown: Boolean = false, now: Long = remember { nowMillis() }, onClick: (() -> Unit)? = null) {
    val fill = bankFill(state, card.iconId, card.bank, Tint.CARD)
    val on = fill.contentOn()
    val quiet = on.copy(alpha = 0.75f)
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1.586f)
            .shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(fill, Color.Black, 0.3f), fill, lerp(fill, Color.White, 0.18f))))
            .then(if (onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } else Modifier),
    ) {
        // Two soft white discs, as a printed card has.
        Box(Modifier.align(Alignment.TopEnd).offset(x = 80.dp, y = (-100).dp).size(230.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)))
        Box(Modifier.align(Alignment.BottomStart).offset(x = (-70).dp, y = 120.dp).size(190.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)))
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BankLogo(state, card.iconId, card.bank, 30.dp, Tint.CARD, Icons.Rounded.CreditCard, on = fill)
                Text(
                    card.bank.ifBlank { card.title }, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = on, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp, end = 6.dp),
                )
                card.allKinds.forEach { k ->
                    Text(
                        CardKinds.label(k), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold),
                        color = on, maxLines = 1,
                        modifier = Modifier.padding(start = 5.dp).clip(CircleShape).background(on.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
            // The chip, in gold, as on the plastic, and the contactless mark.
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 36.dp, height = 27.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(Color(0xFFFDE68A), Color(0xFFD4A017)))))
                Icon(Icons.Rounded.Contactless, null, Modifier.padding(start = 10.dp).size(22.dp), tint = quiet)
            }
            Spacer(Modifier.weight(1f))
            Text(
                when { card.number.isEmpty() -> "•••• •••• •••• ••••"; shown -> Cards.grouped(card.number); else -> Cards.masked(card.number) },
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = on, maxLines = 1, softWrap = false,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Name", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = quiet, maxLines = 1)
                    Text(card.holder.ifBlank { "—" }.uppercase(), style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold), color = on, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (card.validFrom.isNotEmpty()) Column(Modifier.padding(end = 10.dp)) {
                    Text("Valid from", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = quiet, maxLines = 1)
                    Text(card.validFrom, style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = on, maxLines = 1)
                }
                Column(Modifier.padding(end = 12.dp)) {
                    Text("Valid thru", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = quiet, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(card.expiry.ifBlank { "—" }, style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = on, maxLines = 1)
                        card.expiryTag(now)?.let { ExpiryPill(it, onCard = true) }
                    }
                }
                NetworkMark(card.scheme, on, 32.dp)
            }
        }
    }
}

/** The back of a card: the magnetic strip, then the A to P grid, each box as dots until [shown]. */
@Composable
private fun CardBack(state: AppState, card: CardItem, shown: Boolean) {
    val fill = bankFill(state, card.iconId, card.bank, Tint.CARD)
    val on = fill.contentOn()
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(lerp(fill, Color.Black, 0.3f), fill, lerp(fill, Color.White, 0.18f)))),
    ) {
        Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(32.dp).background(Color(0xFF111318)))
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (0 until 4).forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0 until 4).forEach { k ->
                        val i = r * 4 + k
                        Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Text(GRID_LETTERS[i].toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = on.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.TopStart).padding(start = 5.dp, top = 2.dp))
                            Text(
                                if (shown) card.grid.getOrNull(i).orEmpty().ifBlank { "—" } else "••",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = on, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val GRID_LETTERS = "ABCDEFGHIJKLMNOP"

/** A card as a small picture of itself for a list row: its colours, the chip and its last four. */
@Composable
private fun MiniCard(state: AppState, c: CardItem) {
    val fill = bankFill(state, c.iconId, c.bank, Tint.CARD)
    val on = fill.contentOn()
    Box(Modifier.size(width = 50.dp, height = 32.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(lerp(fill, Color.Black, 0.3f), fill)))) {
        Box(Modifier.padding(start = 5.dp, top = 6.dp).size(width = 10.dp, height = 7.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE8C766)))
        Text(
            c.last4, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = on, maxLines = 1, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 2.dp),
        )
    }
}

/** What Share sends: the bank, the name, the number and the dates. Never the CVV, the PIN or the grid. */
private fun shareLines(c: CardItem): String = listOfNotNull(
    c.bank.ifBlank { c.title },
    c.holder.takeIf { it.isNotBlank() }?.let { "Name on card: $it" },
    c.number.takeIf { it.isNotEmpty() }?.let { "Card number: ${Cards.grouped(it)}" },
    c.validFrom.takeIf { it.isNotEmpty() }?.let { "Valid from: $it" },
    c.expiry.takeIf { it.isNotEmpty() }?.let { "Valid thru: $it" },
).joinToString("\n")

// ---- lists ----

internal fun LazyListScope.cardList(state: AppState, query: String, rows: Boolean) {
    item {
        val cards by state.vault.cards.collectAsState()
        val settings by state.settings.state.collectAsState()
        val sort = CardSort.of(settings.cardSort)
        val now = remember { nowMillis() }
        val q = query.trim()
        // Found by what a list shows: the bank, your name for it, the name on it, its kind, or its last digits. Never the whole number.
        val shown = remember(cards, q) {
            cards.filter { c ->
                q.isEmpty() || c.title.contains(q, true) || c.bank.contains(q, true) || c.holder.contains(q, true) || c.kindLabel.contains(q, true) ||
                    c.scheme?.label?.contains(q, true) == true || (q.all(Char::isDigit) && c.last4.contains(q))
            }
        }
        if (cards.isNotEmpty() && q.isEmpty()) {
            val credit = cards.count { "credit" in it.allKinds }
            val soon = cards.count { it.expiryTag(now) != null }
            StatTiles(listOf(
                Stat(Icons.Rounded.CreditCard, Tint.CARD, "${cards.size}", if (cards.size == 1) "Card" else "Cards"),
                Stat(Icons.Rounded.Payments, Tint.CARD, "$credit", "Credit"),
                Stat(Icons.Rounded.WarningAmber, if (soon > 0) Tint.API else Tint.NEUTRAL, "$soon", "Expire soon"),
            ))
        }
        when {
            cards.isEmpty() -> EmptyState(Category.CARDS.icon, "No cards yet", "Keep a card's number, expiry and who to call if it is lost.")
            shown.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No card matches \"$q\".")
            else -> {
                SortChip(sort) { picked -> state.settings.update { it.copy(cardSort = picked.id) } }
                if (rows) CardRows(state, shown, sort, now) else CardWallet(state, CardSort.sorted(shown, sort), now)
            }
        }
    }
}

private fun sortIcon(s: CardSort): ImageVector = when (s) {
    CardSort.ADDED -> Icons.Rounded.Schedule
    CardSort.CHANGED -> Icons.Rounded.EditCalendar
    CardSort.KIND -> Icons.Rounded.KindIcon
    CardSort.BANK -> Icons.Rounded.AccountBalance
    CardSort.AZ -> Icons.Rounded.ArrowDownward
    CardSort.ZA -> Icons.Rounded.ArrowUpward
}

/** The order of the cards: a chip on the right that drops down the six orders, a tick on the one in use. */
@Composable
private fun SortChip(sort: CardSort, onPick: (CardSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.End) {
        Box {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(cardColor())
                    .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); open = true }
                    .padding(start = 9.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(sortIcon(sort), null, Modifier.size(17.dp), tint = Tint.CARD.ink)
                Text(sort.label, style = MaterialTheme.typography.labelLarge, color = c.onSurface, maxLines = 1, modifier = Modifier.padding(start = 6.dp, end = 2.dp))
                Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, Modifier.size(18.dp), tint = c.onSurfaceVariant)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(18.dp), containerColor = c.surfaceContainerHigh) {
                CardSort.entries.forEach { s ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(s.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1)
                                Text(s.detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
                            }
                        },
                        leadingIcon = { TintTile(sortIcon(s), if (s == sort) Tint.CARD else Tint.NEUTRAL, 32.dp) },
                        trailingIcon = { if (s == sort) Icon(Icons.Rounded.Done, null, Modifier.size(20.dp), tint = Tint.CARD.ink) },
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); open = false; onPick(s) },
                    )
                }
            }
        }
    }
}

/** The cards stacked as in a wallet, with the open card's quick moves under them. */
@Composable
private fun CardWallet(state: AppState, cards: List<CardItem>, now: Long) {
    val scope = rememberCoroutineScope()
    val front = WalletStack(cards, { it.id }, onOpen = { state.push(Screen.CardView(it.id)) }) { c, m, tap ->
        CardFace(state, c, m, now = now) { tap() }
    }
    Spacer(Modifier.height(8.dp))
    QuickActions(Tint.CARD, listOfNotNull(
        QuickAction(Icons.Rounded.ContentCopy, "Number", "Copies the whole card number") { state.copy(scope, "Card number", front.number) }.takeIf { front.number.isNotEmpty() },
        QuickAction(Icons.Rounded.Visibility, "Details", "Opens the card's page") { state.push(Screen.CardView(front.id)) },
        QuickAction(Icons.Rounded.Edit, "Edit", "Change the card's details") { state.push(Screen.CardEdit(front.id)) },
        state.platform.shareText?.let { share -> QuickAction(Icons.Rounded.IosShare, "Share", "The bank, name, number and dates; never the CVV or PIN") { share(front.title, shareLines(front)) } },
    ))
}

/**
 * Things drawn as cards, stacked as in a wallet. Scrolling inside the stack opens one card at a time; the
 * others stay as strips above and below it, and the page above stays where it is. A tap on a strip opens
 * that card, a tap on the open card calls [onOpen]. Gives back the card that is open.
 */
@Composable
internal fun <T> WalletStack(
    items: List<T>, keyOf: (T) -> String, maxWidth: Dp = 420.dp, ratio: Float = 1.586f, onOpen: (T) -> Unit,
    face: @Composable (item: T, modifier: Modifier, onTap: () -> Unit) -> Unit,
): T {
    val n = items.size
    val density = androidx.compose.ui.platform.LocalDensity.current
    val window = androidx.compose.ui.platform.LocalWindowInfo.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Which card is open, as a number: 1.5 is half way from the second card to the third.
    var pos by remember(items.map(keyOf)) { mutableStateOf(0f) }
    val last = (n - 1).toFloat()
    val stepPx = with(density) { 150.dp.toPx() }
    val scroll = androidx.compose.foundation.gestures.rememberScrollableState { d ->
        val old = pos
        pos = (pos - d / stepPx).coerceIn(0f, last)
        (old - pos) * stepPx
    }
    var settledAt by remember { mutableStateOf(0) }
    // When the finger lets go, the nearest card opens fully.
    LaunchedEffect(scroll.isScrollInProgress) {
        if (!scroll.isScrollInProgress) {
            val target = kotlin.math.round(pos)
            androidx.compose.animation.core.animate(pos, target) { v, _ -> pos = v }
            if (target.toInt() != settledAt) { settledAt = target.toInt(); haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
    }
    val front = items[kotlin.math.round(pos).toInt().coerceIn(0, n - 1)]
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), contentAlignment = Alignment.TopCenter) {
        val w = if (this.maxWidth < maxWidth) this.maxWidth else maxWidth
        val band = 56.dp
        val h = w / ratio
        val total = band * (n - 1) + h
        // The stack takes what's left of the screen under the page's top, so only the cards move.
        val screen = with(density) { window.containerSize.height.toDp() }
        val view = minOf(total, maxOf(screen - 470.dp, h + band * 2))
        val bandPx = with(density) { band.toPx() }
        val hPx = with(density) { h.toPx() }
        val shift = with(density) { (total - view).toPx() } * (if (n > 1) pos / last else 0f)
        Box(
            Modifier.width(w).height(view).clipToBounds()
                .scrollable(scroll, androidx.compose.foundation.gestures.Orientation.Vertical),
        ) {
            var y = 0f
            items.forEachIndexed { i, c ->
                val open = (1f - kotlin.math.abs(pos - i)).coerceIn(0f, 1f)
                val top = y - shift
                face(c, Modifier.offset { androidx.compose.ui.unit.IntOffset(0, top.toInt()) }) {
                    if (kotlin.math.abs(pos - i) < 0.5f) onOpen(c)
                    else scope.launch { androidx.compose.animation.core.animate(pos, i.toFloat()) { v, _ -> pos = v } }
                }
                y += bandPx + (hPx - bandPx) * open
            }
        }
    }
    return front
}

/** The cards as rows: the name on the card first, the bank after it in the card colour; under headings when sorted by kind or bank. */
@Composable
private fun CardRows(state: AppState, cards: List<CardItem>, sort: CardSort, now: Long) {
    CardSort.groups(cards, sort).forEach { (title, list) ->
        if (title != null) Section("$title · ${list.size}")
        Group { list.forEach { c -> row { CardRow(state, c, now) { state.push(Screen.CardView(c.id)) } } } }
    }
}

@Composable
private fun CardRow(state: AppState, c: CardItem, now: Long, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }.padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniCard(state, c)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.who, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (c.bank.isNotBlank() && !c.bank.equals(c.who, true)) Text(
                    c.bank, style = MaterialTheme.typography.labelLarge, color = Tint.CARD.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.line(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                c.expiryTag(now)?.let { ExpiryPill(it) }
            }
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = cs.outline)
    }
}

internal fun LazyListScope.bankList(state: AppState, query: String, rows: Boolean) {
    item {
        val accounts by state.vault.bankAccounts.collectAsState()
        val q = query.trim()
        val shown = remember(accounts, q) {
            accounts.filter { a ->
                q.isEmpty() || a.title.contains(q, true) || a.bank.contains(q, true) || a.holder.contains(q, true) || a.kindLabel.contains(q, true) ||
                    a.ifsc.contains(q, true) || a.branch.contains(q, true) || (q.all(Char::isDigit) && a.number.takeLast(4).contains(q))
            }
        }
        when {
            accounts.isEmpty() -> EmptyState(Category.BANKS.icon, "No bank accounts yet", "Keep an account's number, IFSC and contacts, ready to copy when someone has to pay you.")
            shown.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No account matches \"$q\".")
            else -> VaultEntries(shown.map { a ->
                VaultEntry(
                    title = a.title,
                    line = listOf(a.bank.takeIf { !it.equals(a.title, true) }.orEmpty(), a.line()).filter { it.isNotBlank() }.joinToString(" · "),
                    tags = listOfNotNull(EntryTag(a.ifsc, Tint.BANK).takeIf { a.ifsc.isNotBlank() }, EntryTag("UPI", Tint.CODE).takeIf { a.upi.isNotBlank() }),
                    logo = { BankLogo(state, a.iconId, a.bank, it, Tint.BANK, Icons.Rounded.AccountBalance) },
                    onClick = { state.push(Screen.BankView(a.id)) },
                )
            }, rows)
        }
    }
}

// ---- a card's page ----

/** A small round button laid over a card: turn it over, show its grid. */
@Composable
private fun CardRound(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))
            .clickable(onClickLabel = label) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(20.dp), tint = Color.White) }
}

/** One fact of a card as a square: its symbol, an eye when it is secret (dots until shown), the value and its name. A tap copies it. */
@Composable
private fun CardTile(icon: ImageVector, title: String, value: String, mask: String?, shown: Boolean, onToggle: (() -> Unit)?, modifier: Modifier, onCopy: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier.growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())
            .clickable(onClickLabel = "Copy $title") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onCopy() }
            .padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TintTile(icon, Tint.CARD, 38.dp)
            Spacer(Modifier.weight(1f))
            if (onToggle != null) Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = if (shown) "Hide $title" else "Show $title") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggle() },
                contentAlignment = Alignment.Center,
            ) { Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (mask != null && !shown) mask else value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold), color = Tint.CARD.ink, maxLines = 1,
        )
        Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}


@Composable
fun CardViewScreen(state: AppState, id: String) {
    val cards by state.vault.cards.collectAsState()
    val card = cards.firstOrNull { it.id == id }
    if (card == null) { LaunchedEffect(Unit) { state.popIf(Screen.CardView(id)) }; return }
    var showNumber by remember { mutableStateOf(false) }
    var showCvv by remember { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(false) }
    var flipped by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val now = remember { nowMillis() }

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    Page {
        TopBar({ state.pop() }) {
            state.platform.shareText?.let { share -> ToolbarAction(Icons.Rounded.IosShare, "Share card") { share(card.title, shareLines(card)) } }
            ToolbarAction(Icons.Rounded.Edit, "Edit card") { state.push(Screen.CardEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete card", danger = true) { confirmDelete = true }
        }
        // The card itself is the header. A tap shows or hides its number. A card with a grid can be turned over to its back.
        if (card.hasGrid) LaunchedEffect(showGrid) { if (showGrid) { kotlinx.coroutines.delay(30_000); showGrid = false } }
        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
                if (flipped && card.hasGrid) {
                    CardBack(state, card, showGrid)
                    Row(Modifier.align(Alignment.TopEnd).padding(top = 22.dp, end = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardRound(if (showGrid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showGrid) "Hide the grid" else "Show the grid") { showGrid = !showGrid }
                        CardRound(Icons.Rounded.Flip, "Turn the card over") { flipped = false; showGrid = false }
                    }
                } else {
                    CardFace(state, card, shown = showNumber, now = now, onClick = if (card.number.isNotEmpty()) ({ showNumber = !showNumber }) else null)
                    if (card.hasGrid) CardRound(Icons.Rounded.Flip, "Turn the card over", Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)) { flipped = true }
                }
            }
        }
        // Each kind it is, and its scheme, as tags.
        ChipRow(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
            card.allKinds.forEach { Chip(CardKinds.label(it), Tint.CARD) }
            card.scheme?.let { Chip(it.label) }
        }
        card.monthsLeft(now)?.let { left ->
            when {
                left < 0 -> SoftNote("This card expired in ${card.expiry}.", Tint.DANGER, Icons.Rounded.ErrorOutline)
                left == 0 -> SoftNote("This card expires this month.", Tint.API, Icons.Rounded.WarningAmber)
                left == 1 -> SoftNote("This card expires next month.", Tint.API, Icons.Rounded.WarningAmber)
            }
        }
        Spacer(Modifier.height(4.dp))
        Group {
            if (card.number.isNotEmpty()) row {
                FieldRow(
                    "Card number", Cards.grouped(card.number), secret = true, shown = showNumber, masked = Cards.masked(card.number),
                    onToggle = { showNumber = !showNumber }, icon = Icons.Rounded.CreditCard, tint = Tint.CARD,
                ) { copy("Card number", card.number) }
            }
            if (card.holder.isNotEmpty()) row { FieldRow("Name on card", card.holder, icon = Icons.Rounded.Person, tint = Tint.CARD) { copy("Name", card.holder) } }
        }
        // CVV and PIN stay dots until the eye; the dates are plain.
        val tiles = listOfNotNull<@Composable (Modifier) -> Unit>(
            if (card.cvv.isNotEmpty()) ({ m -> CardTile(Icons.Rounded.Lock, "CVV", card.cvv, "•••", showCvv, { showCvv = !showCvv }, m) { copy("CVV", card.cvv) } }) else null,
            if (card.pin.isNotEmpty()) ({ m -> CardTile(Icons.Rounded.Pin, "PIN", card.pin, "••••", showPin, { showPin = !showPin }, m) { copy("PIN", card.pin) } }) else null,
            if (card.validFrom.isNotEmpty()) ({ m -> CardTile(Icons.Rounded.EventAvailable, "Valid from", card.validFrom, null, true, null, m) { copy("Valid from", card.validFrom) } }) else null,
            if (card.expiry.isNotEmpty()) ({ m -> CardTile(Icons.Rounded.Event, "Valid thru", card.expiry, null, true, null, m) { copy("Expiry", card.expiry) } }) else null,
        )
        if (tiles.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t -> t(Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (card.contact.isNotEmpty()) Group { row { FieldRow("If lost, call", card.contact, icon = Icons.Rounded.Call, tint = Tint.DANGER) { copy("Number", card.contact) } } }
        if (card.notes.isNotEmpty()) { Section("Notes"); NotesCard(card.notes) }
    }

    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${card.title}?",
            body = "The card's details are removed from the vault. The card itself isn't changed.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${card.title}")
        }
    }
}

/** The A to P grid to type: four rows of four boxes, each with its letter. */
@Composable
private fun GridEditor(grid: List<String>, onChange: (Int, String) -> Unit) {
    val style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until 4).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0 until 4).forEach { k ->
                    val i = r * 4 + k
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(GRID_LETTERS[i].toString(), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Tint.CARD.ink)
                        BareField(grid[i], { v -> onChange(i, v.filter(Char::isLetterOrDigit).take(3).uppercase()) }, "··", style = style, keyboardType = KeyboardType.Number)
                    }
                }
            }
        }
    }
}

/** Shows what is typed with a [gap] before each of the positions in [cuts], while the value stays the plain digits. */
private class Gaps(private val cuts: List<Int>, private val gap: Char = ' ') : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val at = cuts.filter { it < raw.length }.sorted()
        val out = buildString { raw.forEachIndexed { i, ch -> if (i in at) append(gap); append(ch) } }
        val map = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset + at.count { it < offset }
            override fun transformedToOriginal(offset: Int): Int = (offset - at.withIndex().count { (k, cut) -> cut + k < offset }).coerceIn(0, raw.length)
        }
        return TransformedText(AnnotatedString(out), map)
    }
}

/** A row of digits shown with gaps: a card number in fours, an expiry as month/year. */
@Composable
private fun DigitsField(icon: ImageVector, tint: Tint, label: String, value: String, onChange: (String) -> Unit, placeholder: String, cuts: List<Int>, gap: Char = ' ', error: String? = null, trailing: (@Composable () -> Unit)? = null) {
    val style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
    FormRow(icon, tint, label, error = error, trailing = trailing) {
        BareField(value, onChange, placeholder, style = style, visualTransformation = remember(cuts, gap) { Gaps(cuts, gap) }, keyboardType = KeyboardType.Number)
    }
}

/**
 * The bank's name as it is typed, with banks to pick under it until one is chosen: one line of
 * them, each with its picture, that slides sideways.
 */
@Composable
internal fun BankField(
    state: AppState, tint: Tint, bank: String, label: String = "Bank or issuer",
    /** False where the bank is a small part of the form: banks are offered only once a name is begun. */
    offerAtOnce: Boolean = true,
    onChange: (String) -> Unit,
) {
    val matches = remember(bank) { if ((bank.isBlank() && !offerAtOnce) || Banks.find(bank)?.name.equals(bank.trim(), true)) emptyList() else Banks.search(bank, 10) }
    val haptics = LocalHapticFeedback.current
    FormRow(Icons.Rounded.AccountBalance, tint, label) {
        BareField(bank, onChange, "HDFC Bank", capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words)
        if (matches.isNotEmpty()) Row(
            Modifier.padding(top = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            matches.forEach { b ->
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(b.name) }
                        .padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BankLogo(state, "", b.name, 26.dp, tint, Icons.Rounded.AccountBalance)
                    Text(b.short.ifBlank { b.name }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

/** The picture row of a card's or an account's form: the bank's own logo unless another is chosen. */
@Composable
private fun PictureRow(state: AppState, iconId: String, bank: String, tint: Tint, fallback: ImageVector, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    LinkRow(
        Icons.Rounded.Image, Tint.NEUTRAL, "Picture", if (iconId.isEmpty()) "The bank's own. Tap to use another" else "Your own. Tap to change it",
        trailing = { BankLogo(state, iconId, bank, 34.dp, tint, fallback) },
    ) { open = true }
    if (open) IconSheet(state, iconId, bank.ifBlank { "?" }, fallback, onChange) { open = false }
}

@Composable
fun CardEditScreen(state: AppState, id: String?) {
    val existing = id?.let { i -> state.vault.cards.value.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var bank by remember { mutableStateOf(existing?.bank ?: "") }
    var kinds by remember { mutableStateOf(existing?.allKinds ?: listOf("credit")) }
    var number by remember { mutableStateOf(existing?.number ?: "") }
    var holder by remember { mutableStateOf(existing?.holder ?: "") }
    // Month and two-digit year as four digits; the slash is only drawn.
    var expiry by remember { mutableStateOf(existing?.expiry?.filter(Char::isDigit) ?: "") }
    var from by remember { mutableStateOf(existing?.validFrom?.filter(Char::isDigit) ?: "") }
    var hasGrid by remember { mutableStateOf(existing?.hasGrid == true) }
    var grid by remember { mutableStateOf(List(16) { i -> existing?.grid?.getOrNull(i).orEmpty() }) }
    var cvv by remember { mutableStateOf(existing?.cvv ?: "") }
    var pin by remember { mutableStateOf(existing?.pin ?: "") }
    var network by remember { mutableStateOf(existing?.network ?: "") }
    var contact by remember { mutableStateOf(existing?.contact ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val parsed = Cards.parseExpiry(expiry)
    val expiryError = if (expiry.length == 4 && parsed == null) "The month is 01 to 12" else null
    val fromParsed = Cards.parseExpiry(from)
    val fromError = if (from.length == 4 && fromParsed == null) "The month is 01 to 12" else null
    val draft = (existing ?: CardItem()).copy(
        name = name.trim(), bank = bank.trim(), kind = kinds.first(), kinds = if (kinds.size > 1) kinds else emptyList(),
        number = number, holder = holder.trim(), expMonth = parsed?.first ?: 0, expYear = parsed?.second ?: 0,
        fromMonth = fromParsed?.first ?: 0, fromYear = fromParsed?.second ?: 0,
        cvv = cvv, pin = pin, network = network, contact = contact.trim(), notes = notes.trim(), iconId = iconId,
        grid = if (hasGrid && grid.any { it.isNotBlank() }) grid.map { it.trim() } else emptyList(),
    )
    val canSave = (bank.isNotBlank() || name.isNotBlank() || number.isNotEmpty()) && (expiry.isEmpty() || parsed != null) && (from.isEmpty() || fromParsed != null)

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveCard(draft)
        state.pop()
        if (existing == null) state.push(Screen.CardView(saved.id))
        state.say(scope, "Saved")
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() })
        Text(
            if (existing == null) "New card" else "Edit card", style = MaterialTheme.typography.labelLarge, color = Tint.CARD.ink,
            modifier = Modifier.padding(start = 22.dp, bottom = 8.dp),
        )
        // The card as it will look, filling in as you type.
        Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { CardFace(state, draft, shown = true) }
        Group {
            row { BankField(state, Tint.CARD, bank) { bank = it } }
            row {
                // More than one can be picked: a debit card that is also prepaid. The first stays its main kind.
                FormRow(Icons.Rounded.KindIcon, Tint.CARD, "Type") {
                    ChipRow(Modifier.padding(top = 6.dp)) {
                        CardKinds.all.forEach { (k, label) ->
                            Chip(label, selected = k in kinds) {
                                kinds = if (k in kinds) (kinds - k).ifEmpty { kinds } else kinds + k
                            }
                        }
                    }
                }
            }
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.CARD, "Your name for it", name, { name = it }, "Optional, like Travel card", capitalize = true) }
        }
        Section("On the card")
        Group {
            row {
                DigitsField(
                    Icons.Rounded.CreditCard, Tint.CARD, "Card number", number, { number = Cards.digits(it) }, "0000 0000 0000 0000",
                    cuts = Cards.cuts(number), error = Cards.problem(number),
                )
            }
            row { FormField(Icons.Rounded.Person, Tint.CARD, "Name on card", holder, { holder = it }, capitalize = true) }
            row {
                DigitsField(
                    Icons.Rounded.Event, Tint.CARD, "Valid thru", expiry, { v -> expiry = v.filter(Char::isDigit).take(4) }, "MM/YY", cuts = listOf(2), gap = '/', error = expiryError,
                    // A card runs to the end of a month: any day in it gives the month and year.
                    trailing = {
                        val at = if (expiry.length == 4) com.arkhins.akashic.vault.Dates.of(2000 + expiry.takeLast(2).toInt(), expiry.take(2).toInt().coerceIn(1, 12), 1) ?: 0L else 0L
                        com.arkhins.akashic.ui.components.DatePickButton(at, Tint.CARD, "valid thru month") { picked ->
                            val iso = com.arkhins.akashic.dev.isoDate(picked)
                            expiry = iso.substring(5, 7) + iso.substring(2, 4)
                        }
                    },
                )
            }
            row {
                DigitsField(
                    Icons.Rounded.EventAvailable, Tint.CARD, "Valid from", from, { v -> from = v.filter(Char::isDigit).take(4) }, "MM/YY", cuts = listOf(2), gap = '/', error = fromError,
                    trailing = {
                        val at = if (from.length == 4) com.arkhins.akashic.vault.Dates.of(2000 + from.takeLast(2).toInt(), from.take(2).toInt().coerceIn(1, 12), 1) ?: 0L else 0L
                        com.arkhins.akashic.ui.components.DatePickButton(at, Tint.CARD, "valid from month") { picked ->
                            val iso = com.arkhins.akashic.dev.isoDate(picked)
                            from = iso.substring(5, 7) + iso.substring(2, 4)
                        }
                    },
                )
            }
            row { FormSecret(Icons.Rounded.Lock, Tint.CARD, "CVV", cvv, { v -> cvv = v.filter(Char::isDigit).take(4) }) }
            row { FormSecret(Icons.Rounded.Pin, Tint.CARD, "PIN", pin, { v -> pin = v.filter(Char::isDigit).take(6) }) }
            row {
                val auto = Cards.network(number)?.let { "Auto · ${it.label}" } ?: "Auto"
                FormChoice(Icons.Rounded.Language, Tint.CARD, "Network", listOf("" to auto) + CardNetwork.entries.map { it.id to it.label }, network) { network = it }
            }
        }
        Section("Grid on the back")
        Group {
            row { FormToggle(Icons.Rounded.GridOn, Tint.CARD, "A to P grid", hasGrid, detail = "The boxes some banks print on the back of a debit card") { hasGrid = it } }
            if (hasGrid) row { GridEditor(grid) { i, v -> grid = grid.toMutableList().also { it[i] = v } } }
        }
        Section("More")
        Group {
            row { FormField(Icons.Rounded.Call, Tint.DANGER, "If lost, call", contact, { contact = it }, "The number on the back of the card", keyboardType = KeyboardType.Phone) }
            row { PictureRow(state, iconId, bank, Tint.CARD, Icons.Rounded.CreditCard) { iconId = it } }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
}

// ---- a bank account's page ----

@Composable
fun BankViewScreen(state: AppState, id: String) {
    val accounts by state.vault.bankAccounts.collectAsState()
    val a = accounts.firstOrNull { it.id == id }
    if (a == null) { LaunchedEffect(Unit) { state.popIf(Screen.BankView(id)) }; return }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Edit, "Edit account") { state.push(Screen.BankEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete account", danger = true) { confirmDelete = true }
        }
        DetailHeader("Bank account", a.title, listOf(a.bank.takeIf { !it.equals(a.title, true) }.orEmpty(), a.kindLabel).filter { it.isNotBlank() }.joinToString(" · "), Tint.BANK) {
            BankLogo(state, a.iconId, a.bank, 84.dp, Tint.BANK, Icons.Rounded.AccountBalance, RoundedCornerShape(24.dp))
        }
        // Everything a payer asks for, in one copy.
        if (a.number.isNotEmpty()) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
            PillAction(Icons.Rounded.ContentCopy, "Copy details to share", Tint.BANK, Modifier.fillMaxWidth()) { copy("Details", a.details()) }
        }
        Section("Account")
        Group {
            if (a.holder.isNotEmpty()) row { FieldRow("Account holder", a.holder, icon = Icons.Rounded.Person, tint = Tint.BANK) { copy("Name", a.holder) } }
            if (a.number.isNotEmpty()) row { FieldRow("Account number", a.number, mono = true, icon = Icons.Rounded.Numbers, tint = Tint.BANK) { copy("Account number", a.number) } }
            if (a.ifsc.isNotEmpty()) row { FieldRow("IFSC", a.ifsc, mono = true, icon = Icons.Rounded.AccountBalance, tint = Tint.BANK) { copy("IFSC", a.ifsc) } }
            if (a.branch.isNotEmpty()) row { FieldRow("Branch", a.branch, icon = Icons.Rounded.Place, tint = Tint.BANK) { copy("Branch", a.branch) } }
            if (a.upi.isNotEmpty()) row { FieldRow("UPI ID", a.upi, icon = Icons.Rounded.AlternateEmail, tint = Tint.CODE) { copy("UPI ID", a.upi) } }
            row { FieldRow("Type", a.kindLabel, icon = Icons.Rounded.KindIcon, tint = Tint.NEUTRAL) }
        }
        if (a.customerId.isNotEmpty() || a.micr.isNotEmpty() || a.swift.isNotEmpty()) {
            Section("Codes")
            Group {
                if (a.customerId.isNotEmpty()) row { FieldRow("Customer ID", a.customerId, mono = true, icon = Icons.Rounded.Badge, tint = Tint.BANK) { copy("Customer ID", a.customerId) } }
                if (a.micr.isNotEmpty()) row { FieldRow("MICR", a.micr, mono = true, icon = Icons.Rounded.Tag, tint = Tint.BANK) { copy("MICR", a.micr) } }
                if (a.swift.isNotEmpty()) row { FieldRow("SWIFT code", a.swift, mono = true, icon = Icons.Rounded.Language, tint = Tint.BANK) { copy("SWIFT code", a.swift) } }
            }
        }
        if (a.phone.isNotEmpty() || a.email.isNotEmpty() || a.contact.isNotEmpty()) {
            Section("Contact")
            Group {
                if (a.phone.isNotEmpty()) row { FieldRow("Registered mobile", a.phone, icon = Icons.Rounded.Smartphone, tint = Tint.LOGIN) { copy("Mobile", a.phone) } }
                if (a.email.isNotEmpty()) row { FieldRow("Registered email", a.email, icon = Icons.Rounded.Mail, tint = Tint.LOGIN) { copy("Email", a.email) } }
                if (a.contact.isNotEmpty()) row { FieldRow("Who to call", a.contact, icon = Icons.Rounded.Call, tint = Tint.DANGER) { copy("Contact", a.contact) } }
            }
        }
        if (a.notes.isNotEmpty()) { Section("Notes"); NotesCard(a.notes) }
    }

    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${a.title}?",
            body = "The account's details are removed from the vault. The account itself isn't changed.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${a.title}")
        }
    }
}

@Composable
fun BankEditScreen(state: AppState, id: String?) {
    val existing = id?.let { i -> state.vault.bankAccounts.value.firstOrNull { it.id == i } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var bank by remember { mutableStateOf(existing?.bank ?: "") }
    // The bank was filled in from the IFSC, so a corrected IFSC may change it again.
    var bankFromIfsc by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(existing?.kind ?: "savings") }
    var holder by remember { mutableStateOf(existing?.holder ?: "") }
    var number by remember { mutableStateOf(existing?.number ?: "") }
    var ifsc by remember { mutableStateOf(existing?.ifsc ?: "") }
    var branch by remember { mutableStateOf(existing?.branch ?: "") }
    var upi by remember { mutableStateOf(existing?.upi ?: "") }
    var customerId by remember { mutableStateOf(existing?.customerId ?: "") }
    var micr by remember { mutableStateOf(existing?.micr ?: "") }
    var swift by remember { mutableStateOf(existing?.swift ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var contact by remember { mutableStateOf(existing?.contact ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val ifscBank = Ifsc.bank(ifsc)
    val canSave = (bank.isNotBlank() || name.isNotBlank() || number.isNotBlank()) && Ifsc.problem(ifsc) == null

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveBankAccount(
            (existing ?: BankAccountItem()).copy(
                name = name.trim(), bank = bank.trim(), kind = kind, holder = holder.trim(), number = number.trim(), ifsc = ifsc, branch = branch.trim(),
                upi = upi.trim(), customerId = customerId.trim(), micr = micr.trim(), swift = swift.trim(), phone = phone.trim(), email = email.trim(),
                contact = contact.trim(), notes = notes.trim(), iconId = iconId,
            ),
        )
        state.pop()
        if (existing == null) state.push(Screen.BankView(saved.id))
        state.say(scope, "Saved")
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() })
        DetailHeader(if (existing == null) "New bank account" else "Edit bank account", name.trim().ifBlank { bank.trim() }.ifBlank { "Bank account" }, AccountKinds.label(kind), Tint.BANK) {
            BankLogo(state, iconId, bank, 84.dp, Tint.BANK, Icons.Rounded.AccountBalance, RoundedCornerShape(24.dp))
        }
        Group {
            row { BankField(state, Tint.BANK, bank) { bank = it; bankFromIfsc = false } }
            row { FormChoice(Icons.Rounded.KindIcon, Tint.BANK, "Type", AccountKinds.all, kind) { kind = it } }
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.BANK, "Your name for it", name, { name = it }, "Optional, like Salary account", capitalize = true) }
        }
        Section("Account")
        Group {
            row { FormField(Icons.Rounded.Person, Tint.BANK, "Account holder", holder, { holder = it }, capitalize = true) }
            row { FormField(Icons.Rounded.Numbers, Tint.BANK, "Account number", number, { v -> number = v.filter { it.isLetterOrDigit() }.take(34) }, keyboardType = KeyboardType.Number, mono = true) }
            row {
                FormField(
                    Icons.Rounded.AccountBalance, Tint.BANK, if (ifscBank != null) "IFSC · ${ifscBank.name}" else "IFSC", ifsc,
                    { v ->
                        ifsc = Ifsc.clean(v)
                        // The first four letters name the bank: fill it in when it is empty or was filled this way.
                        if (bank.isBlank() || bankFromIfsc) Ifsc.bank(ifsc)?.let { bank = it.name; bankFromIfsc = true }
                    },
                    "HDFC0001234", error = Ifsc.problem(ifsc), mono = true,
                )
            }
            row { FormField(Icons.Rounded.Place, Tint.BANK, "Branch", branch, { branch = it }, capitalize = true) }
            row { FormField(Icons.Rounded.AlternateEmail, Tint.CODE, "UPI ID", upi, { upi = it.trim() }, "name@bank", keyboardType = KeyboardType.Email) }
        }
        Section("Codes")
        Group {
            row { FormField(Icons.Rounded.Badge, Tint.BANK, "Customer ID", customerId, { customerId = it }, mono = true) }
            row { FormField(Icons.Rounded.Tag, Tint.BANK, "MICR", micr, { v -> micr = v.filter(Char::isDigit).take(9) }, "9 digits, from a cheque", keyboardType = KeyboardType.Number, mono = true) }
            row { FormField(Icons.Rounded.Language, Tint.BANK, "SWIFT code", swift, { v -> swift = v.uppercase().filter { it.isLetterOrDigit() }.take(11) }, "For money from abroad", mono = true) }
        }
        Section("Contact")
        Group {
            row { FormField(Icons.Rounded.Smartphone, Tint.LOGIN, "Registered mobile", phone, { phone = it }, keyboardType = KeyboardType.Phone) }
            row { FormField(Icons.Rounded.Mail, Tint.LOGIN, "Registered email", email, { email = it.trim() }, keyboardType = KeyboardType.Email) }
            row { FormField(Icons.Rounded.Call, Tint.DANGER, "Who to call", contact, { contact = it }, "The branch, your manager or the helpline") }
        }
        Section("More")
        Group {
            row { PictureRow(state, iconId, bank, Tint.BANK, Icons.Rounded.AccountBalance) { iconId = it } }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
}
