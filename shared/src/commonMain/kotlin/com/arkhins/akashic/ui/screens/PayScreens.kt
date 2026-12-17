package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.BrandLogo
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.EmptyState
import com.arkhins.akashic.ui.components.FieldRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.IconSheet
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.PillAction
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SectionAction
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import com.arkhins.akashic.ui.components.rememberLogo
import com.arkhins.akashic.ui.components.softCard
import com.arkhins.akashic.vault.Passcode
import com.arkhins.akashic.vault.PasscodeItem
import com.arkhins.akashic.vault.PasscodeLabels
import com.arkhins.akashic.vault.PayApps
import com.arkhins.akashic.vault.Upi
import com.arkhins.akashic.vault.UpiAppItem
import com.arkhins.akashic.vault.UpiId

// ---- a payment app's picture ----

/** A payment app's picture: the uploaded one, the app's own logo, else its first letter in the kind's colour. */
@Composable
fun PayLogo(state: AppState, iconId: String, app: String, size: Dp, shape: Shape = CircleShape) {
    val logo = rememberLogo(state, iconId, app)
    if (logo.bitmap != null || logo.brand != null || app.isNotBlank()) BrandLogo(logo, app, size, Tint.UPI, shape)
    else Box(Modifier.size(size).clip(shape).background(Tint.UPI.soft), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.CurrencyRupee, null, Modifier.size(size * 0.52f), tint = Tint.UPI.ink)
    }
}

/** The small round button that takes one line out of a form: an ID, a number, a passcode. */
@Composable
private fun RemoveButton(what: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    IconButton({ haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }, Modifier.size(40.dp)) {
        Icon(Icons.Rounded.Close, "Remove $what", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- the lists ----

internal fun LazyListScope.upiList(state: AppState, query: String, rows: Boolean) {
    item {
        val apps by state.vault.upiApps.collectAsState()
        val q = query.trim()
        // Found by what you hand out: the app, your name for it, an ID, its bank, a UPI number. Never a PIN.
        val shown = remember(apps, q) {
            apps.filter { a ->
                q.isEmpty() || a.title.contains(q, true) || a.app.contains(q, true) || a.holder.contains(q, true) || a.bankName.contains(q, true) ||
                    a.upiIds.any { it.address.contains(q, true) || it.bank.contains(q, true) } || (q.all(Char::isDigit) && a.upiNumbers.any { q in it })
            }
        }
        when {
            apps.isEmpty() -> EmptyState(Category.UPI.icon, "No UPI apps yet", "Keep each app's UPI IDs, UPI numbers and PINs, ready to copy when someone has to pay you.")
            shown.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No app matches \"$q\".")
            else -> VaultEntries(shown.map { a ->
                val bank = a.upiIds.firstOrNull { it.address.isNotBlank() }?.bank.orEmpty()
                VaultEntry(
                    title = a.title,
                    line = listOf(a.app.takeIf { !it.equals(a.title, true) }.orEmpty(), a.line()).filter { it.isNotBlank() }.joinToString(" · "),
                    tags = listOfNotNull(EntryTag(bank, Tint.BANK).takeIf { bank.isNotBlank() }),
                    logo = { PayLogo(state, a.iconId, a.app, it) },
                    onClick = { state.push(Screen.UpiView(a.id)) },
                )
            }, rows)
        }
    }
}

internal fun LazyListScope.passcodeList(state: AppState, query: String, rows: Boolean) {
    item {
        val all by state.vault.passcodes.collectAsState()
        val q = query.trim()
        // Found by the app, who it is for and what each passcode is called. Never a passcode.
        val shown = remember(all, q) {
            all.filter { p -> q.isEmpty() || p.title.contains(q, true) || p.account.contains(q, true) || p.url.contains(q, true) || p.codes.any { it.label.contains(q, true) } }
        }
        when {
            all.isEmpty() -> EmptyState(Category.PASSCODES.icon, "No passcodes yet", "Keep the PIN or passcode an app or a site asks for: DigiLocker's security PIN, a bank app's MPIN.")
            shown.isEmpty() -> EmptyState(Icons.Rounded.Search, "Nothing found", "No passcode matches \"$q\".")
            else -> VaultEntries(shown.map { p ->
                VaultEntry(
                    title = p.title, line = p.line(),
                    logo = { BankLogo(state, p.iconId, p.app, it, Tint.PASSCODE, Icons.Rounded.Dialpad) },
                    onClick = { state.push(Screen.PasscodeView(p.id)) },
                )
            }, rows)
        }
    }
}

// ---- a payment app's page ----

@Composable
fun UpiViewScreen(state: AppState, id: String) {
    val apps by state.vault.upiApps.collectAsState()
    val a = apps.firstOrNull { it.id == id }
    if (a == null) { LaunchedEffect(Unit) { state.popIf(Screen.UpiView(id)) }; return }
    var confirmDelete by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    // Which PINs are on show: "app", or the place of a UPI ID.
    var shown by remember { mutableStateOf(setOf<String>()) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val ids = a.upiIds.filter { it.address.isNotBlank() || it.pin.isNotEmpty() }
    val canPay = remember(a.upiIds) { a.upiIds.any { Upi.validId(it.address) } } && remember { state.platform.qrGrid("upi://pay") != null }

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }
    fun toggle(key: String) { shown = if (key in shown) shown - key else shown + key }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Edit, "Edit app") { state.push(Screen.UpiEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete app", danger = true) { confirmDelete = true }
        }
        DetailHeader("UPI app", a.title, listOf(a.app.takeIf { !it.equals(a.title, true) }.orEmpty(), a.holder).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }, Tint.UPI) {
            PayLogo(state, a.iconId, a.app, 84.dp, RoundedCornerShape(24.dp))
        }
        // What a payer asks for, first: the ID to tap and copy, its QR, and everything in one copy.
        if (a.mainId.isNotEmpty()) Column(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp).fillMaxWidth().growIn().softCard(Tint.UPI, RoundedCornerShape(22.dp))
                .clickable { copy("UPI ID", a.mainId) }.padding(16.dp),
        ) {
            Text("Pay me at", style = MaterialTheme.typography.labelLarge, color = Tint.UPI.ink)
            Text(
                a.mainId, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = if (a.mainId.length > 24) 17.sp else 21.sp),
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillAction(Icons.Rounded.ContentCopy, "Copy", Tint.UPI, Modifier.weight(1f)) { copy("UPI ID", a.mainId) }
                if (canPay) PillAction(Icons.Rounded.QrCode2, "QR", Tint.UPI, Modifier.weight(1f)) { showQr = true }
                PillAction(Icons.Rounded.Person, "Details", Tint.UPI, Modifier.weight(1f)) { copy("Details", a.details()) }
            }
        }
        if (ids.isNotEmpty()) {
            Section(if (ids.size == 1) "UPI ID" else "UPI IDs")
            ids.forEachIndexed { i, u ->
                Group {
                    if (u.address.isNotBlank()) row { FieldRow(u.bank.ifBlank { "UPI ID" }, u.address, icon = Icons.Rounded.AlternateEmail, tint = Tint.UPI) { copy("UPI ID", u.address) } }
                    // A UPI PIN is typed on the app's own pad, which takes no paste: it is shown, never copied.
                    if (u.pin.isNotEmpty()) row { FieldRow("UPI PIN", u.pin, secret = true, shown = "$i" in shown, mono = true, onToggle = { toggle("$i") }, icon = Icons.Rounded.Pin, tint = Tint.PASSCODE) }
                }
            }
        }
        if (a.upiNumbers.isNotEmpty()) {
            Section(if (a.upiNumbers.size == 1) "UPI number" else "UPI numbers")
            Group { a.upiNumbers.forEach { n -> row { FieldRow("UPI number", n, mono = true, icon = Icons.Rounded.Tag, tint = Tint.UPI) { copy("UPI number", n) } } } }
        }
        if (a.holder.isNotEmpty() || a.bankName.isNotEmpty() || a.phone.isNotEmpty() || a.email.isNotEmpty() || a.appPin.isNotEmpty() || a.contact.isNotEmpty()) {
            Section("This app")
            Group {
                if (a.holder.isNotEmpty()) row { FieldRow("Name payers see", a.holder, icon = Icons.Rounded.Person, tint = Tint.UPI) { copy("Name", a.holder) } }
                if (a.bankName.isNotEmpty()) row { FieldRow("Banking name", a.bankName, icon = Icons.Rounded.AccountBalance, tint = Tint.BANK) { copy("Banking name", a.bankName) } }
                if (a.phone.isNotEmpty()) row { FieldRow("Registered mobile", a.phone, icon = Icons.Rounded.Smartphone, tint = Tint.LOGIN) { copy("Mobile", a.phone) } }
                if (a.email.isNotEmpty()) row { FieldRow("Signed in with", a.email, icon = Icons.Rounded.Mail, tint = Tint.LOGIN) { copy("Email", a.email) } }
                if (a.appPin.isNotEmpty()) row { FieldRow("App passcode", a.appPin, secret = true, shown = "app" in shown, mono = true, onToggle = { toggle("app") }, icon = Icons.Rounded.Lock, tint = Tint.PASSCODE) }
                if (a.contact.isNotEmpty()) row { FieldRow("Helpline", a.contact, icon = Icons.Rounded.Call, tint = Tint.DANGER) { copy("Helpline", a.contact) } }
            }
        }
        if (a.notes.isNotEmpty()) { Section("Notes"); NotesCard(a.notes) }
    }

    if (showQr) PayQrSheet(state, a) { showQr = false }
    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${a.title}?",
            body = "Its UPI IDs, numbers and PINs are removed from the vault. The app itself isn't changed.",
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

/** A QR code any UPI app can scan to pay one of the app's IDs. */
@Composable
private fun PayQrSheet(state: AppState, a: UpiAppItem, onDismiss: () -> Unit) {
    val ids = remember(a.upiIds) { a.upiIds.filter { Upi.validId(it.address) } }
    var at by remember { mutableStateOf(0) }
    val id = ids.getOrNull(at) ?: return
    KitSheet("Scan to pay", Tint.UPI, Icons.Rounded.QrCode2, onDismiss, subtitle = a.title) { _ -> PayQrBody(state, a, id, at) { at = it } }
}

/** What the QR sheet shows: the code, who it pays, and the app's other IDs to switch to. */
@Composable
internal fun PayQrBody(state: AppState, a: UpiAppItem, id: UpiId, at: Int, onPick: (Int) -> Unit) {
    val ids = remember(a.upiIds) { a.upiIds.filter { Upi.validId(it.address) } }
    val grid = remember(id.address, a.holder) { state.platform.qrGrid(Upi.payLink(id.address, a.holder)) }
    val scope = rememberCoroutineScope()
    run {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Always black on white with a wide white edge, whatever the theme: that is what a camera reads.
            Box(Modifier.widthIn(max = 280.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(26.dp)) {
                if (grid != null) QrSquares(grid)
            }
            if (a.holder.isNotBlank()) Text(a.holder, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
            Text(
                id.address, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.padding(top = if (a.holder.isBlank()) 16.dp else 2.dp).clip(RoundedCornerShape(8.dp)).clickable { state.copy(scope, "UPI ID", id.address) }.padding(horizontal = 8.dp, vertical = 4.dp),
            )
            if (ids.size > 1) Row(Modifier.padding(top = 12.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                ids.forEachIndexed { i, u -> Chip(u.bank.ifBlank { u.address.substringAfter('@') }, selected = i == at, onClick = { onPick(i) }) }
            }
            Text(
                "The payer's app shows the name its bank has for this ID. Ask them to read it out before they pay.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp),
            )
        }
    }
}

/** The squares of a QR code, each a whole number of pixels so no hairline shows between them. */
@Composable
internal fun QrSquares(grid: List<BooleanArray>) {
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val n = grid.size
        val cell = kotlin.math.floor(size.minDimension / n)
        val start = (size.minDimension - cell * n) / 2f
        grid.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark -> if (dark) drawRect(Color.Black, Offset(start + x * cell, start + y * cell), Size(cell, cell)) }
        }
    }
}

// ---- adding or changing a payment app ----

/** The app's name as it is typed, with the apps people use to pick under it until one is chosen. */
@Composable
private fun PayAppField(state: AppState, app: String, onChange: (String) -> Unit) {
    val matches = remember(app) { if (PayApps.find(app)?.name.equals(app.trim(), true)) emptyList() else PayApps.search(app, 10) }
    val haptics = LocalHapticFeedback.current
    FormRow(Icons.Rounded.CurrencyRupee, Tint.UPI, "App") {
        BareField(app, onChange, "Google Pay", capitalization = KeyboardCapitalization.Words)
        if (matches.isNotEmpty()) Row(
            Modifier.padding(top = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            matches.forEach { p ->
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(p.name) }
                        .padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PayLogo(state, "", p.name, 26.dp)
                    Text(p.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

@Composable
fun UpiEditScreen(state: AppState, id: String?) {
    val existing = id?.let { i -> state.vault.upiApps.value.firstOrNull { it.id == i } }
    var app by remember { mutableStateOf(existing?.app ?: "") }
    // The app was filled in from an ID's ending, so another ID may change it again.
    var appFromId by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var holder by remember { mutableStateOf(existing?.holder ?: "") }
    var bankName by remember { mutableStateOf(existing?.bankName ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    // One empty line of each is always there to type into; empty ones aren't saved.
    val ids = remember { mutableStateListOf<UpiId>().apply { addAll(existing?.upiIds.orEmpty()); if (isEmpty()) add(UpiId()) } }
    val numbers = remember { mutableStateListOf<String>().apply { addAll(existing?.upiNumbers.orEmpty()); if (isEmpty()) add("") } }
    var appPin by remember { mutableStateOf(existing?.appPin ?: "") }
    var contact by remember { mutableStateOf(existing?.contact ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    var pickIcon by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val canSave = (app.isNotBlank() || name.isNotBlank() || ids.any { it.address.isNotBlank() }) && ids.none { Upi.problem(it.address) != null }

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.saveUpiApp(
            (existing ?: UpiAppItem()).copy(
                app = app.trim(), name = name.trim(), holder = holder.trim(), bankName = bankName.trim(), phone = phone.trim(), email = email.trim(),
                upiIds = ids.map { it.copy(bank = it.bank.trim()) }.filter { it.address.isNotBlank() || it.bank.isNotBlank() || it.pin.isNotEmpty() },
                upiNumbers = numbers.filter { it.isNotBlank() }.distinct(),
                appPin = appPin, contact = contact.trim(), notes = notes.trim(), iconId = iconId,
            ),
        )
        state.pop()
        if (existing == null) state.push(Screen.UpiView(saved.id))
        state.say(scope, "Saved")
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() })
        DetailHeader(if (existing == null) "New UPI app" else "Edit UPI app", name.trim().ifBlank { app.trim() }.ifBlank { "UPI app" }, ids.firstOrNull { it.address.isNotBlank() }?.address, Tint.UPI) {
            PayLogo(state, iconId, app, 84.dp, RoundedCornerShape(24.dp))
        }
        Group {
            row { PayAppField(state, app) { app = it; appFromId = false } }
            row { FormField(Icons.AutoMirrored.Rounded.Label, Tint.UPI, "Your name for it", name, { name = it }, "Optional, like Mum's PhonePe", capitalize = true) }
        }
        Section(if (ids.size == 1) "UPI ID" else "UPI IDs") { SectionAction(Icons.Rounded.Add, "Add a UPI ID", Tint.UPI) { ids.add(UpiId()) } }
        ids.forEachIndexed { i, u ->
            Group {
                row {
                    FormField(
                        Icons.Rounded.AlternateEmail, Tint.UPI, "UPI ID", u.address,
                        { v ->
                            val typed = Upi.cleanId(v)
                            ids[i] = u.copy(address = typed)
                            // The part after the @ names the app that made the ID: fill it in when it is empty or was filled this way.
                            if (app.isBlank() || appFromId) Upi.appOf(typed)?.let { app = it; appFromId = true }
                        },
                        "name@bank", error = Upi.problem(u.address), keyboardType = KeyboardType.Email,
                        trailing = if (ids.size > 1) { { RemoveButton("this UPI ID") { ids.removeAt(i) } } } else null,
                    )
                }
                row { BankField(state, Tint.BANK, u.bank, "Bank account it pays from", offerAtOnce = false) { ids[i] = u.copy(bank = it) } }
                row {
                    FormSecret(
                        Icons.Rounded.Pin, Tint.PASSCODE, "UPI PIN", u.pin, { v -> ids[i] = u.copy(pin = v.filter(Char::isDigit).take(6)) },
                        "4 or 6 digits", keyboardType = KeyboardType.NumberPassword,
                    )
                }
            }
        }
        Section(if (numbers.size == 1) "UPI number" else "UPI numbers") { SectionAction(Icons.Rounded.Add, "Add a UPI number", Tint.UPI) { numbers.add("") } }
        Group {
            numbers.forEachIndexed { i, n ->
                row {
                    FormField(
                        Icons.Rounded.Tag, Tint.UPI, "UPI number", n, { numbers[i] = Upi.cleanNumber(it) }, "Your mobile number, or 8 to 10 digits",
                        keyboardType = KeyboardType.Number, mono = true,
                        trailing = if (numbers.size > 1) { { RemoveButton("this UPI number") { numbers.removeAt(i) } } } else null,
                    )
                }
            }
        }
        Section("This app")
        Group {
            row { FormField(Icons.Rounded.Person, Tint.UPI, "Name payers see", holder, { holder = it }, "What the app shows them, like Sam R", capitalize = true) }
            row { FormField(Icons.Rounded.AccountBalance, Tint.BANK, "Banking name", bankName, { bankName = it }, "The name on the bank account", capitalize = true) }
            row { FormField(Icons.Rounded.Smartphone, Tint.LOGIN, "Registered mobile", phone, { phone = it }, "The SIM the app is tied to", keyboardType = KeyboardType.Phone) }
            row { FormField(Icons.Rounded.Mail, Tint.LOGIN, "Signed in with", email, { email = it.trim() }, "Like the Google account of Google Pay", keyboardType = KeyboardType.Email) }
            row { FormSecret(Icons.Rounded.Lock, Tint.PASSCODE, "App passcode", appPin, { appPin = it }, "What the app asks for when it opens") }
            row { FormField(Icons.Rounded.Call, Tint.DANGER, "Helpline", contact, { contact = it }, "For a payment that went wrong") }
        }
        Section("More")
        Group {
            row {
                LinkRow(
                    Icons.Rounded.Image, Tint.NEUTRAL, "Picture", if (iconId.isEmpty()) "The app's own. Tap to use another" else "Your own. Tap to change it",
                    trailing = { PayLogo(state, iconId, app, 34.dp) },
                ) { pickIcon = true }
            }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
    if (pickIcon) IconSheet(state, iconId, app.ifBlank { "?" }, Icons.Rounded.CurrencyRupee, { iconId = it }) { pickIcon = false }
}

// ---- an app's passcodes ----

/** A passcode that is all digits is typed on the number pad; a secret word needs letters. */
private fun digitsOnly(label: String): Boolean = label.contains("pin", true)

@Composable
fun PasscodeViewScreen(state: AppState, id: String) {
    val all by state.vault.passcodes.collectAsState()
    val p = all.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { state.popIf(Screen.PasscodeView(id)) }; return }
    var confirmDelete by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(setOf<Int>()) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val codes = p.codes.filter { it.code.isNotEmpty() }

    fun copy(label: String, value: String) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        state.copy(scope, label, value)
    }

    Page {
        TopBar({ state.pop() }) {
            ToolbarAction(Icons.Rounded.Edit, "Edit passcode") { state.push(Screen.PasscodeEdit(id)) }
            ToolbarAction(Icons.Rounded.DeleteOutline, "Delete passcode", danger = true) { confirmDelete = true }
        }
        DetailHeader("Passcode", p.title, p.account.ifBlank { null }, Tint.PASSCODE) {
            BankLogo(state, p.iconId, p.app, 84.dp, Tint.PASSCODE, Icons.Rounded.Dialpad, RoundedCornerShape(24.dp))
        }
        if (codes.isNotEmpty()) {
            Section(if (codes.size == 1) "Passcode" else "Passcodes")
            Group {
                codes.forEachIndexed { i, c ->
                    val label = c.label.ifBlank { "Passcode" }
                    row {
                        FieldRow(
                            label, c.code, secret = true, shown = i in shown, mono = true, onToggle = { shown = if (i in shown) shown - i else shown + i },
                            icon = if (digitsOnly(label)) Icons.Rounded.Pin else Icons.Rounded.Dialpad, tint = Tint.PASSCODE,
                        ) { copy(label, c.code) }
                    }
                }
            }
        }
        if (p.account.isNotEmpty() || p.url.isNotEmpty()) {
            Section("Where")
            Group {
                if (p.account.isNotEmpty()) row { FieldRow("Who it is for", p.account, icon = Icons.Rounded.Person, tint = Tint.LOGIN) { copy("Account", p.account) } }
                if (p.url.isNotEmpty()) row { FieldRow("Website", p.url, icon = Icons.Rounded.Language, tint = Tint.LOGIN) { copy("Website", p.url) } }
            }
        }
        if (p.notes.isNotEmpty()) { Section("Notes"); NotesCard(p.notes) }
    }

    if (confirmDelete) {
        ConfirmDelete(
            title = "Delete ${p.title}?",
            body = "Its passcodes are removed from the vault. The app itself isn't changed.",
            onCancel = { confirmDelete = false },
        ) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            state.vault.delete(id)
            confirmDelete = false
            state.pop()
            state.say(scope, "Deleted ${p.title}")
        }
    }
}

@Composable
fun PasscodeEditScreen(state: AppState, id: String?) {
    val existing = id?.let { i -> state.vault.passcodes.value.firstOrNull { it.id == i } }
    var app by remember { mutableStateOf(existing?.app ?: "") }
    var account by remember { mutableStateOf(existing?.account ?: "") }
    val codes = remember { mutableStateListOf<Passcode>().apply { addAll(existing?.codes.orEmpty()); if (isEmpty()) add(Passcode(PasscodeLabels.all.first())) } }
    var url by remember { mutableStateOf(existing?.url ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var iconId by remember { mutableStateOf(existing?.iconId ?: "") }
    var pickIcon by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val canSave = app.isNotBlank() && codes.any { it.code.isNotEmpty() }

    fun save() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val saved = state.vault.savePasscode(
            (existing ?: PasscodeItem()).copy(
                app = app.trim(), account = account.trim(), codes = codes.map { it.copy(label = it.label.trim()) }.filter { it.code.isNotEmpty() },
                url = url.trim(), notes = notes.trim(), iconId = iconId,
            ),
        )
        state.pop()
        if (existing == null) state.push(Screen.PasscodeView(saved.id))
        state.say(scope, "Saved")
    }

    Page(bottomBar = { MainButton("Save", Modifier.fillMaxWidth(), enabled = canSave) { save() } }) {
        TopBar({ state.pop() })
        DetailHeader(if (existing == null) "New passcode" else "Edit passcode", app.trim().ifBlank { "Passcode" }, account.trim().ifBlank { null }, Tint.PASSCODE) {
            BankLogo(state, iconId, app, 84.dp, Tint.PASSCODE, Icons.Rounded.Dialpad, RoundedCornerShape(24.dp))
        }
        Group {
            row { FormField(Icons.Rounded.Apps, Tint.PASSCODE, "App or site", app, { app = it }, "DigiLocker", capitalize = true) }
            row { FormField(Icons.Rounded.Person, Tint.LOGIN, "Who it is for", account, { account = it }, "Optional: the mobile number, user ID or email") }
        }
        Section(if (codes.size == 1) "Passcode" else "Passcodes") { SectionAction(Icons.Rounded.Add, "Add another passcode", Tint.PASSCODE) { codes.add(Passcode()) } }
        codes.forEachIndexed { i, c ->
            Group {
                row {
                    FormRow(
                        Icons.AutoMirrored.Rounded.Label, Tint.PASSCODE, "What the app calls it",
                        trailing = if (codes.size > 1) { { RemoveButton("this passcode") { codes.removeAt(i) } } } else null,
                    ) {
                        BareField(c.label, { codes[i] = c.copy(label = it) }, "Passcode", capitalization = KeyboardCapitalization.Sentences)
                        Row(Modifier.padding(top = 8.dp).fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PasscodeLabels.all.forEach { l -> Chip(l, selected = l.equals(c.label.trim(), true), onClick = { codes[i] = c.copy(label = l) }) }
                        }
                    }
                }
                row {
                    FormSecret(
                        if (digitsOnly(c.label)) Icons.Rounded.Pin else Icons.Rounded.Dialpad, Tint.PASSCODE, c.label.trim().ifBlank { "Passcode" }, c.code, { codes[i] = c.copy(code = it) },
                        keyboardType = if (digitsOnly(c.label)) KeyboardType.NumberPassword else KeyboardType.Password,
                    )
                }
            }
        }
        Section("More")
        Group {
            row { FormField(Icons.Rounded.Language, Tint.LOGIN, "Website", url, { url = it.trim() }, "Optional, when it is a site", keyboardType = KeyboardType.Uri) }
            row {
                LinkRow(
                    Icons.Rounded.Image, Tint.NEUTRAL, "Picture", if (iconId.isEmpty()) "The app's own, when the vault has it. Tap to use another" else "Your own. Tap to change it",
                    trailing = { BankLogo(state, iconId, app, 34.dp, Tint.PASSCODE, Icons.Rounded.Dialpad) },
                ) { pickIcon = true }
            }
            row { FormField(Icons.AutoMirrored.Rounded.Notes, Tint.NEUTRAL, "Notes", notes, { notes = it }, singleLine = false) }
        }
    }
    if (pickIcon) IconSheet(state, iconId, app.ifBlank { "?" }, Icons.Rounded.Dialpad, { iconId = it }) { pickIcon = false }
}
