package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.update.NoteBlock
import com.arkhins.akashic.update.NoteSpan
import com.arkhins.akashic.update.ReleaseNotes

/** [spans] as one text: bold, italic, and code on a shaded ground. */
private fun styled(spans: List<NoteSpan>, codeGround: Color): AnnotatedString = buildAnnotatedString {
    spans.forEach { s ->
        val style = SpanStyle(
            fontWeight = if (s.bold) FontWeight.Bold else null,
            fontStyle = if (s.italic) FontStyle.Italic else null,
            fontFamily = if (s.code) FontFamily.Monospace else null,
            fontSize = if (s.code) 0.92.em else androidx.compose.ui.unit.TextUnit.Unspecified,
            background = if (s.code) codeGround else Color.Unspecified,
        )
        withStyle(style) { append(s.text) }
    }
}

/**
 * Release notes drawn as they are meant to read: headings as titles (a section like "Fixes" in
 * the sheet's colour), list items behind dots with nested ones set in, bold and code as such.
 */
@Composable
fun ReleaseNotesView(notes: String, version: String, tint: Tint, modifier: Modifier = Modifier) {
    val blocks = remember(notes, version) { ReleaseNotes.blocks(notes, version) }
    val c = MaterialTheme.colorScheme
    val ground = c.surfaceContainerHighest
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEachIndexed { i, b ->
            when (b) {
                is NoteBlock.Heading -> {
                    // A little air above a heading that follows something.
                    if (i > 0) Spacer(Modifier.size(4.dp))
                    if (b.level <= 2) Text(styled(b.spans, ground), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.onSurface)
                    else Text(styled(b.spans, ground), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint.ink)
                }
                is NoteBlock.Item -> Row(Modifier.padding(start = (b.depth * 16).dp)) {
                    // The dot sits beside the first line.
                    Box(Modifier.padding(top = 7.dp).size(6.dp).background(if (b.depth == 0) tint.color else c.outline, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(styled(b.spans, ground), style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                }
                is NoteBlock.Paragraph -> Text(styled(b.spans, ground), style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                is NoteBlock.Code -> Text(
                    b.text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.onSurface,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceContainerHigh).padding(10.dp),
                )
            }
        }
    }
}
