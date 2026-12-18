package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BigTintIcon
import com.arkhins.akashic.ui.components.PageHeader
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.vault.Dates
import com.arkhins.akashic.vault.PasswordHealth

// ---- the Vault tab as a bento: each section's most-opened kind is the big tile ----

/** A short name for a small tile. */
private val Category.short: String get() = when (this) {
    Category.CODES -> "2FA codes"; Category.RECOVERY -> "Recovery"; Category.BANKS -> "Banks"; Category.UPI -> "UPI"
    Category.IDS -> "IDs"; Category.API -> "API keys"; Category.ENV -> "Env files"
    else -> title
}

/** The developer kinds, behind one bar on the Vault tab. */
internal val DEV_CATEGORIES = listOf(Category.ENV, Category.KEYSTORES, Category.API)
internal val SERVICE_CATEGORIES = listOf(
    Category.GITHUB, Category.VERCEL, Category.FIREBASE, Category.SUPABASE, Category.NEON, Category.CLOUDFLARE, Category.NETLIFY, Category.AWS, Category.WINDOWS, Category.CLOUD,
)

/** One useful line per kind for the big tiles: what needs a look, or whose day is coming. Empty when there's nothing to say. */
@Composable
internal fun rememberPeeks(state: AppState): Map<Category, String> {
    val logins by state.vault.logins.collectAsState()
    val cards by state.vault.cards.collectAsState()
    val ids by state.vault.idDocs.collectAsState()
    val vehicles by state.vault.vehicles.collectAsState()
    val soon = rememberSoonBirthdays(state)
    return remember(logins, cards, ids, vehicles, soon) {
        val now = nowMillis()
        buildMap {
            PasswordHealth.reused(logins).size.takeIf { it > 0 }?.let { put(Category.PASSWORDS, "$it reused") }
            cards.count { it.expiryTag(now) != null }.takeIf { it > 0 }?.let { put(Category.CARDS, if (it == 1) "1 runs out soon" else "$it run out soon") }
            ids.count { it.validTill > 0 && Dates.status(it.validTill, now, 60).second != Dates.Due.OK }.takeIf { it > 0 }?.let { put(Category.IDS, "$it to renew") }
            vehicles.sumOf { v -> v.deadlines().count { (_, till) -> Dates.status(till, now).second != Dates.Due.OK } }.takeIf { it > 0 }?.let { put(Category.VEHICLES, "$it due") }
            soon.firstOrNull()?.let { u ->
                val first = u.contact.first.ifBlank { u.contact.name }
                val what = if (u.anniversary) "anniversary" else "birthday"
                put(Category.CONTACTS, "$first's $what " + when (u.inDays) { 0 -> "today"; 1 -> "tomorrow"; else -> "in ${u.inDays} days" })
            }
        }
    }
}

/**
 * One section of the Vault tab. The kind opened most is the big tile (with its peek line), the next a wide one
 * when there are four or more; the rest are small squares with their count.
 */
@Composable
fun KindBento(state: AppState, kinds: List<Category>, counts: Map<Category, Int>, opens: Map<String, Int>, peeks: Map<Category, String>) {
    if (kinds.isEmpty()) return
    val order = kinds.sortedByDescending { opens[it.id] ?: 0 }
    val gap = 8.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        when (order.size) {
            1 -> WideKind(state, order[0], counts, peeks, Modifier.fillMaxWidth())
            2 -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                order.forEach { WideKind(state, it, counts, peeks, Modifier.weight(1f).fillMaxHeight()) }
            }
            3 -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                WideKind(state, order[0], counts, peeks, Modifier.weight(2f).fillMaxHeight())
                SmallKind(state, order[1], counts, Modifier.weight(1f).fillMaxHeight())
                SmallKind(state, order[2], counts, Modifier.weight(1f).fillMaxHeight())
            }
            else -> {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    BigKind(state, order[0], counts, peeks, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                        WideKind(state, order[1], counts, peeks, Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            SmallKind(state, order[2], counts, Modifier.weight(1f).fillMaxHeight())
                            SmallKind(state, order[3], counts, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
                order.drop(4).chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { SmallKind(state, it, counts, Modifier.weight(1f).fillMaxHeight()) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun KindBox(state: AppState, cat: Category, modifier: Modifier, mark: Dp, content: @Composable () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        modifier.growIn().clip(RoundedCornerShape(22.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.open(cat) },
    ) {
        // The kind's symbol, large and faint, tucked into the corner.
        if (mark > 0.dp) Icon(cat.icon, null, Modifier.align(Alignment.BottomEnd).offset(mark / 5, mark / 5).size(mark), tint = cat.tint.color.copy(alpha = 0.12f))
        content()
    }
}

@Composable
private fun BigKind(state: AppState, cat: Category, counts: Map<Category, Int>, peeks: Map<Category, String>, modifier: Modifier) =
    KindBox(state, cat, modifier.heightIn(min = 196.dp), 96.dp) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().padding(14.dp)) {
            TintTile(cat.icon, cat.tint, 46.dp)
            Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
            Text("${counts[cat] ?: 0}", style = MaterialTheme.typography.displaySmall, color = cat.tint.ink, maxLines = 1)
            Text(cat.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            peeks[cat]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }

@Composable
private fun WideKind(state: AppState, cat: Category, counts: Map<Category, Int>, peeks: Map<Category, String>, modifier: Modifier) =
    KindBox(state, cat, modifier.heightIn(min = 94.dp), 64.dp) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintTile(cat.icon, cat.tint, 38.dp)
                Spacer(Modifier.weight(1f))
                Text("${counts[cat] ?: 0}", style = MaterialTheme.typography.headlineSmall, color = cat.tint.ink, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Text(cat.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            peeks[cat]?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }

@Composable
private fun SmallKind(state: AppState, cat: Category, counts: Map<Category, Int>, modifier: Modifier) =
    KindBox(state, cat, modifier.heightIn(min = 94.dp), 0.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            TintTile(cat.icon, cat.tint, 34.dp)
            Text("${counts[cat] ?: 0}", style = MaterialTheme.typography.titleMedium, color = cat.tint.ink, modifier = Modifier.padding(top = 6.dp), maxLines = 1)
            Text(cat.short, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }

/** Kinds as small squares, four to a row: each service under Developer. */
@Composable
fun KindSquares(state: AppState, kinds: List<Category>, counts: Map<Category, Int>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        kinds.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { SmallKind(state, it, counts, Modifier.weight(1f).fillMaxHeight()) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The developer kinds as one bar: projects, with what they keep counted under. Opens the Developer page. */
@Composable
fun DeveloperBar(state: AppState, counts: Map<Category, Int>) {
    val haptics = LocalHapticFeedback.current
    val services = SERVICE_CATEGORIES.count { (counts[it] ?: 0) > 0 }
    val line = listOfNotNull(
        "Env ${counts[Category.ENV] ?: 0}", "Keys ${counts[Category.API] ?: 0}", "Keystores ${counts[Category.KEYSTORES] ?: 0}",
        if (services == 1) "1 service" else "$services services",
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).growIn().clip(RoundedCornerShape(22.dp)).background(cardColor())
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); state.push(Screen.Developer) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(Category.PROJECTS.icon, Category.PROJECTS.tint, 42.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
            val n = counts[Category.PROJECTS] ?: 0
            Text(if (n == 1) "1 project" else "$n projects", style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

/** Everything a developer keeps, as the Vault tab showed it before: projects, then each kind, then each service. */
@Composable
fun DeveloperScreen(state: AppState) {
    val counts = rememberCounts(state)
    Page {
        TopBar({ state.pop() })
        PageHeader("Developer", subtitle = "Projects and their secrets") { BigTintIcon(Icons.Rounded.Code, com.arkhins.akashic.ui.components.Tint.API) }
        ProjectsTile(state, counts[Category.PROJECTS] ?: 0)
        KindTiles(state, DEV_CATEGORIES, counts, 3)
        LayerHeader(Icons.Rounded.Cloud, com.arkhins.akashic.ui.components.Tint.CLOUD, "Services", "each one's secrets and settings")
        KindTiles(state, SERVICE_CATEGORIES, counts, 3)
        Spacer(Modifier.width(1.dp).height(24.dp))
    }
}
