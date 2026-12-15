package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.update.AppInfo
import com.arkhins.akashic.update.ChangeGroup
import com.arkhins.akashic.update.Changelog
import com.arkhins.akashic.update.Release

/** The colours a version's parts take in turn, the newest version only; older ones are quiet. */
private val GroupTints = listOf(Tint.CODE, Tint.LOGIN, Tint.ENV, Tint.API, Tint.CLOUD, Tint.PROJECT, Tint.RECOVERY, Tint.KEYSTORE)

/**
 * What changed in each version, newest first, as Nihonjo shows it: the version as a tag with its
 * day, then each part in its own colour with its changes as dotted lines. On the alpha, what the
 * next update brings comes first.
 */
@Composable
fun WhatsNewSheet(onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    KitSheet("What's new", Tint.CODE, Icons.Rounded.NewReleases, onDismiss, subtitle = "You have ${AppInfo.label()}") { close ->
        val shown = Changelog.shown()
        // The newest version wears colour: the coming changes on the alpha, else the latest release.
        shown.forEachIndexed { i, release ->
            VersionBlock(release, latest = i == 0, first = i == 0)
        }
        Spacer(Modifier.height(20.dp))
        TextButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = CircleShape) {
            Text("Close", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.primary)
        }
    }
}

@Composable
private fun VersionBlock(release: Release, latest: Boolean, first: Boolean) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 22.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (release.released) release.version else "Next update",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = if (latest) c.onPrimary else c.onSurface,
                modifier = Modifier.background(if (latest) c.primary else c.surfaceContainerHigh, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Box(Modifier.weight(1f))
            Text(
                if (release.released) release.date else "In this test build",
                style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant,
            )
        }
        release.groups.forEachIndexed { i, group ->
            GroupBlock(group, if (latest) GroupTints[i % GroupTints.size].color else c.onSurfaceVariant)
        }
    }
}

@Composable
private fun GroupBlock(group: ChangeGroup, color: Color) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        group.title?.let {
            Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.padding(top = 4.dp))
        }
        group.lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(top = 8.dp).size(6.dp).background(color, CircleShape))
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
