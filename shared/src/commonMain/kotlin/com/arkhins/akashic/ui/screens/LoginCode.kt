package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.otp.Otp
import com.arkhins.akashic.otp.OtpEntry
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.rememberLogo

/**
 * A login's 2FA code at the top of its page, as in the design: dark glass, the site's logo and name,
 * the code big, then the seconds left on a small ring, the next code, and a copy button. A tap
 * copies the code; holding it (the card sinks a little) opens the code's own page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LoginCodeCard(state: AppState, title: String, account: String, iconId: String, entry: OtpEntry, now: Long, onCopy: (String) -> Unit, onOpen: () -> Unit) {
    val logo = rememberLogo(state, iconId, title)
    val on = Color.White
    val chip = on.copy(alpha = 0.14f)
    val step = now / 1000 / entry.period
    val code = remember(entry, step) { currentCode(entry, now) }
    val next = remember(entry, step) { nextCode(entry, now) }
    val left = Otp.remainingSeconds(entry.period, now)
    val haptics = LocalHapticFeedback.current
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sink by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.95f else 1f, androidx.compose.animation.core.tween(if (pressed) 450 else 200))
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).growIn(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { scaleX = sink; scaleY = sink }
                .clip(RoundedCornerShape(22.dp)).background(Color(0xFF0C0E1E).copy(alpha = 0.62f))
                .combinedClickable(
                    interactionSource = press, indication = null,
                    onClick = { onCopy(code) },
                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onOpen() },
                    onLongClickLabel = "Open the code's page",
                )
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Login · 2FA", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold), color = on, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(on.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.TouchApp, null, Modifier.size(15.dp), tint = on.copy(alpha = 0.75f))
                Spacer(Modifier.width(4.dp))
                Text("Hold for more", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold), color = on.copy(alpha = 0.75f), maxLines = 1)
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BrandLogo(logo, title, 30.dp, Tint.CODE)
                Spacer(Modifier.width(9.dp))
                Text(title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), color = on, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (account.isNotBlank()) Text(
                account, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = on.copy(alpha = 0.7f),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
            )
            val size = if (code.length <= 6) 38 else 30
            Text(
                Otp.grouped(code),
                style = MaterialTheme.typography.displaySmall.copy(fontSize = size.sp, lineHeight = (size + 6).sp, letterSpacing = (size * 0.06f).sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum"),
                color = if (left <= 5) Color(0xFFFCA5A5) else on, maxLines = 1, softWrap = false,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(
                    progress = { Otp.remainingFraction(entry.period, now) }, modifier = Modifier.size(22.dp),
                    color = Color(0xFFA5B4FC), trackColor = on.copy(alpha = 0.18f), strokeWidth = 3.dp, gapSize = 0.dp, strokeCap = StrokeCap.Round,
                )
                Text("${left}s", style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold), color = on)
                // The code that comes next, as the Codes tab shows it: a skip mark and the number; tapping copies it.
                if (next != null) Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(chip).clickable(onClickLabel = "Copy next code") { onCopy(next) }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.SkipNext, "Next code", Modifier.size(14.dp), tint = on)
                    Spacer(Modifier.width(3.dp))
                    Text(Otp.grouped(next), style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontFeatureSettings = "tnum"), color = on, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(chip).clickable(onClickLabel = "Copy code") { onCopy(code) },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.ContentCopy, "Copy code", Modifier.size(17.dp), tint = on) }
            }
        }
    }
}

/** What a login's code is made of, for a code that is only in the login (none on the Codes tab). */
@Composable
internal fun LoginCodeSheet(title: String, entry: OtpEntry, onDismiss: () -> Unit) {
    KitSheet("2FA code", Tint.CODE, Icons.Rounded.Pin, onDismiss, subtitle = title) { _ ->
        StatTiles(
            listOf(
                Stat(Icons.Rounded.Timer, Tint.CODE, "${entry.period} s", "New code"),
                Stat(Icons.Rounded.Pin, Tint.CODE, "${entry.digits}", "Digits"),
                Stat(Icons.Rounded.Shield, Tint.CODE, entry.algorithm.label, "Algorithm"),
            ),
            words = true,
        )
        Spacer(Modifier.height(12.dp))
        SoftNote("This code is kept with the login. Add the same key on the Codes tab to see it there too.", Tint.CODE, Icons.Rounded.Info)
    }
}
