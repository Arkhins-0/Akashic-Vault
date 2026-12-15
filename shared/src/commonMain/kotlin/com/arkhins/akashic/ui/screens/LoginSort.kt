package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.LoginItem

/** How the Passwords page orders its logins. [id] is what the settings keep; [short] is the word on the button. */
enum class LoginSort(val id: String, val short: String, val title: String, val detail: String, val icon: ImageVector) {
    AZ("", "A–Z", "A to Z", "By name, one line for each site", Icons.Rounded.ArrowDownward),
    ZA("za", "Z–A", "Z to A", "By name, backwards", Icons.Rounded.ArrowUpward),
    NEWEST("new", "Newest", "Newest first", "The login added last comes first", Icons.Rounded.FiberNew),
    CHANGED("changed", "Changed", "Changed last", "The login edited last comes first", Icons.Rounded.History);

    /** Ordered by a time: every login on a line of its own, under how long ago it was. */
    val byTime: Boolean get() = this == NEWEST || this == CHANGED

    /** The time this order goes by. */
    fun at(l: LoginItem): Long = if (this == NEWEST) l.createdAt else l.updatedAt

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: AZ

        private const val DAY = 24 * 60 * 60 * 1000L

        /** The heading a time falls under: the last day, week or month, or before that. */
        fun bucket(at: Long, now: Long): String = when {
            at <= 0L -> "Earlier"
            now - at < DAY -> "Last 24 hours"
            now - at < 7 * DAY -> "Last 7 days"
            now - at < 30 * DAY -> "Last 30 days"
            else -> "Earlier"
        }
    }
}

/** The sort sheet of the Passwords page: the four orders, the one in use ticked. */
@Composable
internal fun LoginSortSheet(state: AppState, onDismiss: () -> Unit) {
    val settings by state.settings.state.collectAsState()
    val haptics = LocalHapticFeedback.current
    val c = MaterialTheme.colorScheme
    val sort = LoginSort.of(settings.loginsSort)
    KitSheet("Sort", Tint.LOGIN, Icons.AutoMirrored.Rounded.Sort, onDismiss) { close ->
        LoginSort.entries.forEach { s ->
            val on = s == sort
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp)).background(if (on) Tint.LOGIN.soft else cardColor())
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (s.id != settings.loginsSort) state.settings.update { it.copy(loginsSort = s.id) }
                        close {}
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TintTile(s.icon, Tint.LOGIN, 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface, maxLines = 1)
                    Text(s.detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (on) Icon(Icons.Rounded.Check, "In use", Modifier.size(22.dp), tint = Tint.LOGIN.ink)
            }
        }
    }
}
