package com.arkhins.akashic.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The most lines drawn one by one; a longer value shows its start and says how many lines are left. */
private const val MOST_LINES = 1_500

/**
 * A value as text. One of more than one line gets line numbers down its side, as a code editor
 * shows them: each number at the top of its line, so a long line that wraps keeps one number.
 * [maxLines] limits how many lines are shown; the rest are counted under them.
 */
@Composable
fun LinedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val lines = remember(text) { text.replace("\r\n", "\n").split('\n') }
    if (lines.size < 2) {
        Text(text, style = style, color = color, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    val show = minOf(lines.size, maxLines, MOST_LINES)
    val digits = show.toString().length
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    // The numbers in the same size as the value, in a fixed-width face so they line up on the right.
    val numberStyle = style.copy(fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
    val gutter = (digits * 0.62f * style.fontSize.value.coerceAtLeast(10f) + 2f).dp
    Column(modifier) {
        for (i in 0 until show) {
            Row {
                Text("${i + 1}", style = numberStyle, color = quiet, maxLines = 1, modifier = Modifier.width(gutter))
                Spacer(Modifier.width(10.dp))
                Text(lines[i].ifEmpty { " " }, style = style, color = color, modifier = Modifier.weight(1f))
            }
        }
        if (lines.size > show) {
            val left = lines.size - show
            Row {
                Spacer(Modifier.width(gutter + 10.dp))
                Text(if (left == 1) "1 more line" else "$left more lines", style = style.copy(fontFamily = FontFamily.Default), color = quiet)
            }
        }
    }
}
