package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.sync.CloudException
import com.arkhins.akashic.sync.S3Place
import com.arkhins.akashic.sync.StoreKind
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.ToolbarAction
import kotlinx.coroutines.launch

/** What a store is called where it is in use: "Google Drive · you@…", "R2 · my-bucket", "Akashic cloud". */
internal fun AppState.storeLine(kind: StoreKind): String {
    val s = zipStorage.state.value
    return when (kind) {
        StoreKind.DRIVE -> listOf("Google Drive", s.google).filter { it.isNotBlank() }.joinToString(" · ")
        StoreKind.S3 -> if (s.s3.ready) s.s3.label else "Your bucket"
        StoreKind.AKASHIC -> "Akashic cloud"
    }
}

/**
 * Where zips go: your Google Drive's hidden app folder, your own S3-compatible bucket, or the
 * Akashic cloud with an account, in that order. A tap on one not set up yet sets it up.
 */
@Composable
internal fun ZipStorageSheet(state: AppState, onDismiss: () -> Unit) {
    val z = state.zipStorage
    val s by z.state.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var bucket by remember { mutableStateOf(false) }
    val inUse = s.kind?.let { StoreKind.of(it) }
    KitSheet("Where zips go", Tint.PROJECT, Icons.Rounded.Cloud, onDismiss) { close ->
        Group {
            if (z.offered(StoreKind.DRIVE)) row {
                LinkRow(
                    Brands.Google, Tint.CLOUD, "Google Drive",
                    if (s.google.isNotBlank()) s.google else if (busy) "Asking Google…" else "A hidden folder only Akashic sees",
                    value = if (inUse == StoreKind.DRIVE) "In use" else null,
                ) {
                    if (busy) return@LinkRow
                    if (s.google.isNotBlank()) { z.pick(StoreKind.DRIVE); close {} }
                    else {
                        busy = true; error = null
                        scope.launch {
                            try { z.connectDrive(); close {} } catch (e: CloudException) { error = e.message } catch (e: Exception) { error = e.message ?: "Google didn't answer" }
                            busy = false
                        }
                    }
                }
            }
            if (z.offered(StoreKind.S3)) row {
                LinkRow(
                    Icons.Rounded.Inventory2, Tint.API, "Your own bucket",
                    if (s.s3.ready) s.s3.label else "AWS S3, Cloudflare R2, Backblaze B2, Wasabi",
                    value = if (inUse == StoreKind.S3) "In use" else null,
                ) { if (s.s3.ready) { z.pick(StoreKind.S3); close {} } else bucket = true }
            }
            if (z.offered(StoreKind.AKASHIC)) row {
                val ready = z.ready(StoreKind.AKASHIC)
                LinkRow(
                    Icons.Rounded.Storage, Tint.NEUTRAL, "Akashic cloud", if (ready) "With your Akashic account" else "Needs an Akashic account",
                    value = if (inUse == StoreKind.AKASHIC) "In use" else null,
                ) { if (ready) { z.pick(StoreKind.AKASHIC); close {} } else close { state.push(Screen.Account) } }
            }
        }
        error?.let { Spacer(Modifier.height(10.dp)); SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        if (s.google.isNotBlank() || s.s3.ready) {
            Spacer(Modifier.height(6.dp))
            Group {
                if (s.s3.ready) row { LinkRow(Icons.Rounded.Edit, Tint.NEUTRAL, "Change the bucket", s.s3.label) { bucket = true } }
                if (s.google.isNotBlank()) row { LinkRow(Icons.Rounded.LinkOff, Tint.NEUTRAL, "Use another Google account", s.google) { z.forgetDrive() } }
            }
        }
    }
    if (bucket) BucketSheet(state, s.s3) { bucket = false }
}

/** The bucket's address and key, checked with a small write and delete before it is used. */
@Composable
private fun BucketSheet(state: AppState, now: S3Place, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var endpoint by remember { mutableStateOf(now.endpoint) }
    var region by remember { mutableStateOf(now.region.takeIf { it != "auto" }.orEmpty()) }
    var name by remember { mutableStateOf(now.bucket) }
    var keyId by remember { mutableStateOf(now.keyId) }
    var secret by remember { mutableStateOf(now.secret) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    KitSheet(
        "Your bucket", Tint.API, Icons.Rounded.Inventory2, onDismiss, dismissible = !busy,
        actions = { if (now.ready) ToolbarAction(Icons.Rounded.LinkOff, "Forget the bucket", danger = true) { state.zipStorage.forgetS3(); onDismiss() } },
    ) { close ->
        Group {
            row { FormField(Icons.Rounded.Dns, Tint.API, "Endpoint", endpoint, { endpoint = it; error = null }, "<account>.r2.cloudflarestorage.com", keyboardType = KeyboardType.Uri, mono = true) }
            row { FormField(Icons.Rounded.Map, Tint.API, "Region", region, { region = it }, "auto", mono = true) }
            row { FormField(Icons.Rounded.Inventory2, Tint.API, "Bucket", name, { name = it; error = null }, "my-zips", mono = true) }
            row { FormField(Icons.Rounded.Key, Tint.API, "Access key ID", keyId, { keyId = it; error = null }, mono = true) }
            row { FormSecret(Icons.Rounded.Password, Tint.API, "Secret access key", secret, { secret = it; error = null }, imeAction = ImeAction.Done) }
        }
        error?.let { Spacer(Modifier.height(10.dp)); SoftNote(it, Tint.DANGER, Icons.Rounded.WarningAmber) }
        Spacer(Modifier.height(14.dp))
        MainButton(if (busy) "Checking…" else "Check and use", Modifier.fillMaxWidth().padding(horizontal = 4.dp), enabled = !busy && endpoint.isNotBlank() && name.isNotBlank() && keyId.isNotBlank() && secret.isNotBlank()) {
            busy = true; error = null
            scope.launch {
                try {
                    state.zipStorage.connectS3(S3Place(endpoint, region.ifBlank { "auto" }, name, keyId, secret))
                    busy = false
                    close { state.say(state.appScope, "Zips go to ${state.zipStorage.state.value.s3.label}") }
                } catch (e: CloudException) { error = e.message; busy = false } catch (e: Exception) { error = e.message ?: "The bucket didn't answer"; busy = false }
            }
        }
    }
}
