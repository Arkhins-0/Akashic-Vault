package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.arkhins.akashic.ui.components.cardColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

/** A scrolling page, kept to a readable width on desktop, clear of system bars and the keyboard. */
@Composable
fun Page(bottomBar: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val bar = com.arkhins.akashic.ui.components.LocalBar.current
    // A page with its own button at the foot (a form's Save) sends the floating tab bar away.
    if (bottomBar != null && bar != null) androidx.compose.runtime.DisposableEffect(bar) { bar.forms++; onDispose { bar.forms-- } }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), contentAlignment = Alignment.TopCenter) {
        // Beside the sidebar on a computer a page may be wider; on a phone it is the screen's width.
        Column(Modifier.widthIn(max = if (com.arkhins.akashic.ui.LocalSideBar.current) 780.dp else 640.dp).fillMaxWidth()) {
            // Pulling a page down runs its Reload, or syncs the vault. A form with a Save bar has
            // nothing to fetch, so there a pull does nothing unless the page has a reload of its own.
            com.arkhins.akashic.ui.components.PullRefresh(Modifier.weight(1f).fillMaxWidth(), syncs = bottomBar == null) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = if (bar != null && bottomBar == null) 112.dp else 32.dp), content = content)
            }
            if (bottomBar != null) {
                Box(Modifier.fillMaxWidth().background(if (com.arkhins.akashic.ui.LocalSkyOn.current) Color.Transparent else MaterialTheme.colorScheme.background).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) { bottomBar() }
            }
        }
    }
}

/** Side padding for form content, in line with the cards on every page. */
val FormPadding = Modifier.padding(horizontal = 16.dp)

/**
 * A field as a flat card: a quiet label over what is typed, with no outline until it has focus.
 * [inCard] is for a field that already sits on a card, where it takes the next tone down.
 * Anything under the field is an [error] or one short [supporting] line.
 */
@Composable
private fun CardField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    error: String?,
    supporting: String?,
    singleLine: Boolean,
    minLines: Int,
    visualTransformation: VisualTransformation,
    keyboardOptions: KeyboardOptions,
    onDone: (() -> Unit)?,
    focusRequester: FocusRequester?,
    inCard: Boolean,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val focus = focusRequester ?: remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(if (inCard) c.surfaceContainerHigh else cardColor())
                .border(1.5.dp, when { error != null -> c.error; focused -> c.primary.copy(alpha = 0.55f); else -> Color.Transparent }, shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }
                .padding(start = 16.dp, end = if (trailing != null) 4.dp else 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = when { error != null -> c.error; focused -> c.primary; else -> c.onSurfaceVariant }, maxLines = 1)
                BasicTextField(
                    value, onChange,
                    modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 1.dp).focusRequester(focus).onFocusChanged { focused = it.isFocused },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
                    singleLine = singleLine, minLines = minLines, maxLines = if (singleLine) 1 else 12,
                    visualTransformation = visualTransformation,
                    cursorBrush = SolidColor(c.primary),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onGo = { onDone?.invoke() }),
                )
            }
            trailing?.invoke()
        }
        (error ?: supporting)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (error != null) c.error else c.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp))
        }
    }
}

@Composable
fun VaultTextField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supporting: String? = null,
    singleLine: Boolean = true,
    capitalize: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    minLines: Int = 1,
    inCard: Boolean = false,
) {
    // A paste into a box of several lines is tidied: plain line endings, no doubled blank lines.
    val change: (String) -> Unit = if (singleLine) onChange else { t -> onChange(if (t.length - value.length > 20) com.arkhins.akashic.dev.tidyPasted(t) else t) }
    CardField(
        value, change, label, modifier, error, supporting, singleLine, minLines, VisualTransformation.None,
        KeyboardOptions(
            capitalization = if (capitalize) KeyboardCapitalization.Words else KeyboardCapitalization.None,
            keyboardType = keyboardType, imeAction = imeAction, autoCorrectEnabled = false,
        ),
        onDone, focusRequester, inCard,
    )
}

@Composable
fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supporting: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    inCard: Boolean = false,
) {
    var visible by remember { mutableStateOf(false) }
    CardField(
        value, onChange, label, modifier, error, supporting, singleLine = true, minLines = 1,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction, autoCorrectEnabled = false),
        onDone = onDone, focusRequester = focusRequester, inCard = inCard,
    ) {
        IconButton(onClick = { visible = !visible }) {
            Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (visible) "Hide" else "Show", Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Plain strength hint. Long beats clever, so length carries most of the weight. */
fun passwordHint(p: String): Pair<String?, Boolean> {
    if (p.isEmpty()) return null to false
    if (p.length < 10) return "Use at least 10 characters" to false
    val kinds = listOf(p.any(Char::isLowerCase), p.any(Char::isUpperCase), p.any(Char::isDigit), p.any { !it.isLetterOrDigit() }).count { it }
    return when {
        p.length >= 16 || (p.length >= 12 && kinds >= 3) -> "Strong" to true
        else -> "Good. A few more words would make it stronger" to true
    }
}
