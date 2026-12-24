package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.enabledAlpha
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.GITHUB_REPO_SCOPE
import com.arkhins.akashic.dev.vercelBranch
import com.arkhins.akashic.dev.vercelTarget
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile

/**
 * Text typed straight onto a card, with no box around it: the value in a [FormRow], or the name
 * and value of one secret. [placeholder] shows until something is typed.
 */
@Composable
fun BareField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = MaterialTheme.colorScheme.onSurface,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 8,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
    onDone: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    /**
     * Line numbers down the side of a value of more than one line, as a code editor shows them,
     * each at the top of its line. The field then grows with its value: put it in a scrolling box.
     */
    numbered: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val lineCount = if (numbered && !singleLine && visualTransformation == VisualTransformation.None) value.count { it == '\n' } + 1 else 1
    val numbers = lineCount > 1
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer()
    val numberStyle = style.copy(fontFamily = FontFamily.Monospace, color = c.onSurfaceVariant.copy(alpha = 0.55f))
    val gutter = if (numbers) (lineCount.toString().length * 0.62f * style.fontSize.value.coerceAtLeast(10f) + 2f).dp else 0.dp
    BasicTextField(
        value, onChange,
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp).then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onGo = { onDone?.invoke() }),
        textStyle = style.copy(color = color),
        singleLine = singleLine, maxLines = if (numbers) Int.MAX_VALUE else maxLines,
        visualTransformation = visualTransformation,
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(capitalization = capitalization, autoCorrectEnabled = false, keyboardType = keyboardType, imeAction = imeAction),
        onTextLayout = { layout = it },
        decorationBox = { inner ->
            Box(
                if (!numbers) Modifier else Modifier.drawBehind {
                    val l = layout ?: return@drawBehind
                    val text = l.layoutInput.text.text
                    var start = 0
                    var n = 1
                    while (start <= text.length) {
                        val top = l.getLineTop(l.getLineForOffset(start))
                        val drawn = measurer.measure(n.toString(), numberStyle)
                        drawText(drawn, topLeft = Offset(gutter.toPx() - drawn.size.width, top))
                        val next = text.indexOf('\n', start)
                        if (next < 0) break
                        start = next + 1; n++
                    }
                }.padding(start = gutter + 10.dp),
            ) {
                if (value.isEmpty()) Text(placeholder, style = style, color = c.outline, maxLines = 1)
                inner()
            }
        },
    )
}

/**
 * One line of a form on a card: a small tile that says what it is, a quiet label, and under it
 * whatever fills it in (a [BareField], chips, a picked value). With [onClick] the row opens a picker.
 */
@Composable
fun FormRow(
    icon: ImageVector,
    tint: Tint,
    label: String,
    onClick: (() -> Unit)? = null,
    /** What is wrong with the value; takes the label's place, in red. */
    error: String? = null,
    /** Small buttons at the end of the row: show, generate, add. */
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .then(if (onClick != null) Modifier.clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(icon, if (error != null) Tint.DANGER else tint, 36.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(error ?: label, style = MaterialTheme.typography.labelMedium, color = if (error != null) c.error else c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            content()
        }
        trailing?.invoke()
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(22.dp), tint = c.outline)
    }
}

/**
 * True inside a form whose document is written in capitals only (an RC, a PAN, a driving licence): its one-line
 * text fields then type and keep capitals.
 */
val LocalAllCaps = androidx.compose.runtime.compositionLocalOf { false }

/** One typed value of a form: the tile, the label, and the text typed under it. */
@Composable
fun FormField(
    icon: ImageVector,
    tint: Tint,
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalize: Boolean = false,
    singleLine: Boolean = true,
    mono: Boolean = false,
    imeAction: ImeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
    onDone: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val style = MaterialTheme.typography.bodyLarge
    val caps = LocalAllCaps.current && singleLine && (keyboardType == KeyboardType.Text || keyboardType == KeyboardType.Ascii)
    FormRow(icon, tint, label, error = error, trailing = trailing) {
        BareField(
            value, if (caps) { t -> onChange(t.uppercase()) } else onChange, placeholder, singleLine = singleLine,
            style = if (mono) style.copy(fontFamily = FontFamily.Monospace) else style,
            keyboardType = keyboardType,
            capitalization = when { caps -> KeyboardCapitalization.Characters; capitalize -> KeyboardCapitalization.Words; else -> KeyboardCapitalization.None },
            imeAction = imeAction, onDone = onDone, focusRequester = focusRequester, visualTransformation = visualTransformation,
        )
    }
}

/** A password or key in a form: dots until the eye is tapped. [trailing] sits before the eye. */
@Composable
fun FormSecret(
    icon: ImageVector,
    tint: Tint,
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    error: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    /** [KeyboardType.NumberPassword] for a PIN. */
    keyboardType: KeyboardType = KeyboardType.Password,
    trailing: (@Composable () -> Unit)? = null,
) {
    var shown by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    FormRow(icon, tint, label, error = error, trailing = {
        trailing?.invoke()
        IconButton({ shown = !shown }, Modifier.size(40.dp)) {
            Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (shown) "Hide" else "Show", Modifier.size(21.dp), tint = c.onSurfaceVariant)
        }
    }) {
        BareField(
            value, onChange, placeholder,
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardType = keyboardType, imeAction = imeAction, onDone = onDone, focusRequester = focusRequester,
        )
    }
}

/** A switch in a form or settings card: the tile, what it turns on, and the switch. */
@Composable
fun FormToggle(icon: ImageVector, tint: Tint, title: String, checked: Boolean, enabled: Boolean = true, detail: String? = null, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val flip: (Boolean) -> Unit = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(it) }
    Box(Modifier.enabledAlpha(enabled)) {
        LinkRow(icon, tint, title, detail, trailing = { Switch(checked, if (enabled) flip else null, enabled = enabled) }, onClick = if (enabled) { { flip(!checked) } } else null)
    }
}

/** One choice out of a few, as chips under the label: Dark mode, Auto-lock, Digits. */
@Composable
fun <T> FormChoice(icon: ImageVector, tint: Tint, label: String, options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit) {
    FormRow(icon, tint, label) {
        FormChips { options.forEach { (v, text) -> Chip(text, selected = v == value, onClick = { onChange(v) }) } }
    }
}

/** Choices under a [FormRow]'s label, as chips that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormChips(content: @Composable () -> Unit) {
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** A fixed list of choices with "Custom" for a name of one's own, as .env stages are picked. */
@Composable
fun FormStages(options: List<String>, value: String, onChange: (String) -> Unit) {
    val custom = value !in options
    // Keeps the typed name while switching to a chip and back.
    var lastCustom by remember { mutableStateOf(if (custom) value else "") }
    FormChips {
        options.forEach { o -> Chip(o, selected = value == o, onClick = { onChange(o) }) }
        Chip("Custom", selected = custom, onClick = { onChange(lastCustom) })
    }
    if (custom) BareField(value, { lastCustom = it.trim(); onChange(it.trim()) }, "Name, like local or ci", Modifier.padding(top = 6.dp))
}

/** Where on GitHub: the repository itself, or one of its environments by name. */
@Composable
fun FormGitHubScope(environment: String, onChange: (String) -> Unit) {
    val inRepo = environment == GITHUB_REPO_SCOPE
    var lastEnv by remember { mutableStateOf(if (inRepo) "" else environment) }
    FormChips {
        Chip("Repository", selected = inRepo, onClick = { onChange(GITHUB_REPO_SCOPE) })
        Chip("Environment", selected = !inRepo, onClick = { onChange(lastEnv) })
        if (!inRepo) listOf("production", "staging", "preview").filter { it != environment }.forEach { e -> Chip(e, onClick = { lastEnv = e; onChange(e) }) }
    }
    if (!inRepo) BareField(environment, { lastEnv = it.trim(); onChange(it.trim()) }, "Environment name", Modifier.padding(top = 6.dp))
}

/** Which Vercel environment: Production, Preview (every branch or one) or Development. */
@Composable
fun FormVercelScope(environment: String, onChange: (String) -> Unit) {
    val target = vercelTarget(environment)
    val branch = vercelBranch(environment)
    var oneBranch by remember { mutableStateOf(branch.isNotEmpty()) }
    var lastBranch by remember { mutableStateOf(branch) }
    FormChips {
        Chip("Production", selected = target == "production", onClick = { onChange("production") })
        Chip("Preview", selected = target == "preview", onClick = { onChange(if (oneBranch && lastBranch.isNotEmpty()) "preview:$lastBranch" else "preview") })
        Chip("Development", selected = target == "development", onClick = { onChange("development") })
    }
    if (target == "preview") {
        FormChips {
            Chip("Every branch", selected = !oneBranch, onClick = { oneBranch = false; onChange("preview") })
            Chip("One branch", selected = oneBranch, onClick = { oneBranch = true; onChange(if (lastBranch.isNotEmpty()) "preview:$lastBranch" else "preview") })
        }
        if (oneBranch) BareField(lastBranch, { v -> lastBranch = v.trim(); onChange(if (lastBranch.isEmpty()) "preview" else "preview:$lastBranch") }, "Git branch", Modifier.padding(top = 6.dp))
    }
}

// ---- dates ----

/** A day typed as 16-12-2026 (or 16122026): the field, the day it reads as at the end, or why it doesn't read. */
@Composable
internal fun FormDate(icon: ImageVector, tint: Tint, label: String, text: String, onChange: (String) -> Unit) {
    val parsed = com.arkhins.akashic.vault.Dates.parse(text)
    // The field holds only the digits; the dashes are drawn in (DD-MM-YYYY) and kept in the text handed back.
    val digits = if (Regex("^[0-9-]*$").matches(text)) text.filter { it.isDigit() }.take(8) else text
    FormField(
        icon, tint, label, digits, { t -> onChange(dashedDate(t.filter { it.isDigit() }.take(8))) }, "DD-MM-YYYY",
        visualTransformation = if (digits.all { it.isDigit() }) DateDashes else androidx.compose.ui.text.input.VisualTransformation.None,
        error = if (text.isNotBlank() && parsed == null) "$label: write it like 16-12-2026" else null,
        keyboardType = KeyboardType.Number,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                parsed?.let { p -> Text(com.arkhins.akashic.vault.Dates.show(p), style = MaterialTheme.typography.labelMedium, color = tint.ink, modifier = Modifier.padding(start = 6.dp)) }
                com.arkhins.akashic.ui.components.DatePickButton(parsed ?: 0L, tint, label.lowercase()) { onChange(com.arkhins.akashic.vault.Dates.field(it)) }
            }
        },
    )
}

/** "24022023" → "24-02-2023", as far as it is typed. */
internal fun dashedDate(d: String) = buildString { d.forEachIndexed { i, ch -> if (i == 2 || i == 4) append('-'); append(ch) } }

/** Shows a date's digits with the dashes in, the cursor stepping over them. */
internal object DateDashes : androidx.compose.ui.text.input.VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val map = object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)
            override fun transformedToOriginal(offset: Int) = (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, text.length)
        }
        return androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(dashedDate(text.text)), map)
    }
}

/**
 * A day typed as digits only, its dashes put in as it's typed: 11082004 reads 11-08-2004. The year can be left
 * out (a birthday), which [FormDate] doesn't allow.
 */
internal object DayDashes : androidx.compose.ui.text.input.VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.text.input.TransformedText {
        val d = text.text
        val map = object : androidx.compose.ui.text.input.OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)
            override fun transformedToOriginal(offset: Int) = (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, d.length)
        }
        return androidx.compose.ui.text.input.TransformedText(androidx.compose.ui.text.AnnotatedString(slashed(d).replace('/', '-')), map)
    }
}

/** "11082004" as "11/08/2004", "1108" as "11/08". */
internal fun slashed(digits: String): String = buildString { digits.forEachIndexed { i, c -> if (i == 2 || i == 4) append('/'); append(c) } }

/** A kept day ("1/8/2004", "11/08/2004", "11-08") as the digits the field holds: 01082004. */
internal fun dayDigits(text: String): String {
    // Being typed: the digits as they are. "21/1" is 2, 1, 1 on the way to 21-12, never 21-01, which would turn
    // the next digit into the year's.
    if (Regex("^\\d{0,2}$|^\\d{2}[/-]\\d{0,2}$|^\\d{2}[/-]\\d{2}[/-]\\d{0,4}$").matches(text)) return text.filter { it.isDigit() }
    val parts = text.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }
    return if (parts.size <= 1) text.filter { it.isDigit() }.take(8)
    else parts.mapIndexed { i, x -> if (i < 2) x.padStart(2, '0') else x }.joinToString("").take(8)
}
