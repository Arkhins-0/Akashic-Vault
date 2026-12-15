package com.arkhins.akashic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.DbSets
import com.arkhins.akashic.dev.DbUses
import com.arkhins.akashic.dev.PgUrl
import com.arkhins.akashic.dev.Service
import com.arkhins.akashic.dev.fullPlace
import com.arkhins.akashic.sync.SupabaseKey
import com.arkhins.akashic.sync.SupabasePooler
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.MainButton
import com.arkhins.akashic.ui.components.QuickAction
import com.arkhins.akashic.ui.components.QuickActions
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile

/** The name the Supabase database password is kept under, in the project's saved copy. */
const val SUPABASE_DB_PASSWORD = "SUPABASE_DB_PASSWORD"

/** A database password found in the vault: as typed, as it goes into a connection string, and where it was found. */
data class DbPassword(val value: String, val raw: String, val from: String)

/** [s] made safe inside a connection string: anything but letters, digits and -._~ percent-encoded. */
fun pgEscape(s: String): String = buildString {
    s.encodeToByteArray().forEach { b ->
        val c = b.toInt() and 0xFF
        val ch = c.toChar()
        if (c < 128 && (ch.isLetterOrDigit() || ch in "-._~")) append(ch)
        else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
    }
}

/**
 * The database password of Supabase project [ref] as the vault holds it: the one kept with its
 * saved copy first, else the one inside a connection string to its database. Null when none is.
 */
fun supabasePassword(sets: List<EnvFile>, ref: String): DbPassword? {
    sets.filter { DbSets.isSupabase(it) && it.remoteId == ref }.forEach { s ->
        s.entries.firstOrNull { it.key == SUPABASE_DB_PASSWORD && !it.gone && it.value.isNotEmpty() }?.let { return DbPassword(it.value, pgEscape(it.value), "Kept with this project") }
    }
    sets.forEach { s ->
        s.entries.filter { !it.gone && it.value.isNotBlank() }.forEach { e ->
            val pg = PgUrl.parse(e.value.trim()) ?: return@forEach
            if ((pg.host == "db.$ref.supabase.co" || pg.user == "postgres.$ref") && pg.password.isNotEmpty() && !pg.password.startsWith("[")) {
                return DbPassword(pg.password, pg.rawPassword, "From ${s.fullPlace()} · ${e.key}")
            }
        }
    }
    return null
}

/** The ways into a Supabase database, the password filled in when known: direct, session pooler, transaction pooler. */
fun supabaseConnections(ref: String, host: String, pooler: List<SupabasePooler>, raw: String?): List<Pair<String, String>> {
    val pw = raw ?: "[YOUR-PASSWORD]"
    val out = mutableListOf("Direct" to "postgresql://postgres:$pw@$host:5432/postgres")
    pooler.firstOrNull()?.let { po ->
        val user = po.user.ifBlank { "postgres.$ref" }
        out += "Session pooler" to "postgresql://$user:$pw@${po.host}:5432/${po.database}"
        out += "Transaction pooler" to "postgresql://$user:$pw@${po.host}:6543/${po.database}"
    }
    return out
}

/** A ready block from Supabase's Connect panel: .env lines for a framework, or commands and an address. */
data class ConnectBlock(val label: String, val entries: List<EnvEntry>, val text: String = "") {
    val env: Boolean get() = entries.isNotEmpty()
    fun lines(show: Boolean): String = if (!env) text else entries.joinToString("\n") { e ->
        e.key + "=" + when { e.value.isEmpty() -> ""; show || !e.secret -> e.value; else -> "••••" + e.value.takeLast(4) }
    }
    fun whole(): String = if (!env) text else entries.joinToString("\n") { it.key + "=" + it.value }
}

/** The blocks Supabase's Connect panel offers, made from what the token can read. */
fun supabaseBlocks(ref: String, keys: List<SupabaseKey>, connections: List<Pair<String, String>>): List<ConnectBlock> {
    val url = "https://$ref.supabase.co"
    val publishable = keys.firstOrNull { it.type == "publishable" && !it.value.isNullOrEmpty() } ?: keys.firstOrNull { it.name == "anon" && !it.value.isNullOrEmpty() }
    val secretKey = keys.firstOrNull { it.type == "secret" && !it.value.isNullOrEmpty() } ?: keys.firstOrNull { it.name == "service_role" && !it.value.isNullOrEmpty() }
    val kind = if (publishable?.type == "legacy") "ANON_KEY" else "PUBLISHABLE_KEY"
    fun pub(prefix: String) = listOf(
        EnvEntry("${prefix}SUPABASE_URL", url, secret = false),
        EnvEntry("${prefix}SUPABASE_$kind", publishable?.value.orEmpty(), secret = false),
    )
    val byName = connections.toMap()
    val pooled = byName["Transaction pooler"]?.let { "$it?pgbouncer=true" } ?: byName["Direct"].orEmpty()
    val direct = byName["Session pooler"] ?: byName["Direct"].orEmpty()
    return listOf(
        ConnectBlock("Next.js", pub("NEXT_PUBLIC_")),
        ConnectBlock("Vite", pub("VITE_")),
        ConnectBlock("Expo", pub("EXPO_PUBLIC_")),
        ConnectBlock("Server", listOf(
            EnvEntry("SUPABASE_URL", url, secret = false),
            EnvEntry(if (secretKey?.type == "legacy") "SUPABASE_SERVICE_ROLE_KEY" else "SUPABASE_SECRET_KEY", secretKey?.value.orEmpty(), secret = true),
        )),
        ConnectBlock("ORM", listOf(EnvEntry("DATABASE_URL", pooled, secret = true), EnvEntry("DIRECT_URL", direct, secret = true))),
        ConnectBlock("CLI", emptyList(), "supabase login\nsupabase link --project-ref $ref"),
        ConnectBlock("MCP", emptyList(), "https://mcp.supabase.com/mcp?project_ref=$ref"),
    )
}

/**
 * Supabase's Connect panel in the app: the database password (found in the vault, added once,
 * or reset on Supabase), the connection strings with it filled in, and ready blocks for each
 * kind of app, each copied whole or saved as a set.
 */
@Composable
internal fun SupabaseConnect(state: AppState, name: String, ref: String, host: String, keys: List<SupabaseKey>, pooler: List<SupabasePooler>, sets: List<EnvFile>) {
    val c = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val password = remember(sets, ref) { supabasePassword(sets, ref) }
    val connections = remember(ref, host, pooler, password) { supabaseConnections(ref, host, pooler, password?.raw) }
    val blocks = remember(ref, keys, connections) { supabaseBlocks(ref, keys, connections) }
    var picked by remember(ref) { mutableStateOf(0) }
    var show by remember(ref) { mutableStateOf(false) }
    var adding by remember(ref) { mutableStateOf(false) }
    LaunchedEffect(show) { if (show) { kotlinx.coroutines.delay(REVEAL_MS); show = false } }

    // Where a new set goes: beside the sets that already use this project, when they share one.
    val home = remember(sets, keys, ref) { DbUses.home(DbUses.supabase(sets, ref, keys)) }

    LayerHeader(Icons.Rounded.Storage, DBT, "Database", if (password != null) "password in the vault" else "password not kept")
    Group {
        row {
            if (password != null) CopyRow(state, Icons.Rounded.Password, "Database password", password.from, "Database password", password.value, Tint.ENV)
            else LinkRow(Icons.Rounded.Password, Tint.API, "Database password", "Supabase shows it only once, when the project is made")
        }
        connections.forEach { (label, text) ->
            row {
                CopyRow(state, if (label == "Direct") Icons.Rounded.Bolt else Icons.Rounded.Hub, label,
                    PgUrl.parse(text)?.let { "${it.host}:${it.port}" } ?: text, "$label connection string", text)
            }
        }
    }
    if (password == null) {
        QuickActions(Tint.API, listOf(
            QuickAction(Icons.Rounded.Save, "Add it", "Keep the password with this project") { adding = true },
            QuickAction(Icons.AutoMirrored.Rounded.OpenInNew, "Reset", "Set a new one on Supabase: Database settings") {
                runCatching { uri.openUri("https://supabase.com/dashboard/project/$ref/database/settings") }
            },
        ), Modifier.padding(top = 4.dp))
    }

    LayerHeader(Icons.Rounded.Cable, DBT, "Connect", "ready to paste")
    ChipRow(FormPadding.padding(bottom = 6.dp)) {
        blocks.forEachIndexed { i, b -> Chip(b.label, selected = i == picked, onClick = { picked = i; show = false }) }
    }
    val b = blocks.getOrNull(picked) ?: return
    Column(FormPadding.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surfaceContainerHigh).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(b.lines(show), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = c.onSurface, modifier = Modifier.weight(1f).padding(top = 12.dp))
            if (b.entries.any { it.secret && it.value.isNotEmpty() }) EyeButton(show, b.label) { show = !show }
        }
        val missing = b.entries.filter { it.value.isEmpty() }.map { it.key }
        if (missing.isNotEmpty()) Text("No value for ${missing.joinToString()}: this token can't read it", style = MaterialTheme.typography.bodySmall, color = Tint.API.ink, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        else if (b.entries.any { "[YOUR-PASSWORD]" in it.value }) Text("Add the database password above to fill it in", style = MaterialTheme.typography.bodySmall, color = Tint.API.ink, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
    }
    QuickActions(DBT, listOfNotNull(
        QuickAction(Icons.Rounded.ContentCopy, "Copy", "Copy the whole block") { state.copy(scope, b.label, b.whole()) },
        if (b.env) QuickAction(Icons.Rounded.Save, "Save as a config", "Keep these as a .env config in the vault") {
            val made = state.vault.saveEnv(EnvFile(project = name, environment = b.label.lowercase(), entries = b.entries, kind = Service.ENV.id, projectId = home?.projectId.orEmpty()))
            state.say(scope, "Saved as ${made.fullPlace()}")
        } else null,
    ), Modifier.padding(top = 8.dp))

    if (adding) {
        var typed by remember { mutableStateOf("") }
        KitSheet("Database password", Tint.API, Icons.Rounded.Key, onDismiss = { adding = false }) { close ->
            Text("Kept with this project in the vault, encrypted. The connection strings fill it in.", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(14.dp))
            PasswordField(typed, { typed = it }, "Password", inCard = true)
            Spacer(Modifier.height(16.dp))
            MainButton("Save", Modifier.fillMaxWidth(), enabled = typed.isNotEmpty()) {
                val entry = EnvEntry(SUPABASE_DB_PASSWORD, typed, secret = true)
                val saved = sets.firstOrNull { DbSets.isSupabase(it) && it.remoteId == ref }
                if (saved != null) state.vault.saveEnv(saved.copy(entries = saved.entries.filter { it.key != SUPABASE_DB_PASSWORD } + entry))
                else state.vault.saveEnv(EnvFile(project = name, environment = "", entries = DbSets.supabaseEntries(ref, keys) + entry,
                    kind = Service.OTHER.id, service = DbSets.SUPABASE, remoteId = ref, projectId = home?.projectId.orEmpty()))
                close { adding = false; state.say(scope, "Password kept") }
            }
        }
    }
}
