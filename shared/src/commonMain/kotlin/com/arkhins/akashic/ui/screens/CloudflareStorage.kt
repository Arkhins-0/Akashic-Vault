package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.RefreshAction
import com.arkhins.akashic.ui.components.sinkAway
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.dev.DbColumn
import com.arkhins.akashic.dev.SqlResult
import com.arkhins.akashic.sync.CfKvKey
import com.arkhins.akashic.sync.CfObjects
import com.arkhins.akashic.sync.CloudflareException
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.DetailHeader
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Stat
import com.arkhins.akashic.ui.components.StatTiles
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.ToolbarAction
import com.arkhins.akashic.ui.components.TopBar
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** What a live section says beside its title. */
private const val LIVE = "live · not saved"

/** D1 runs a read only for a token Cloudflare lets write; Akashic still only reads. */
private const val D1_EDIT = "Cloudflare reads a D1 database's tables only for a token with D1 › Edit. Add it to the token on Cloudflare to see them here; Akashic only reads."

/** A Cloudflare read that gives up after a while, with the reason in plain words when it fails. */
private suspend fun <T> cfLive(read: suspend () -> T): Pair<T?, String?> = try {
    withTimeoutOrNull(45_000) { read() }?.let { it to null } ?: (null to "Cloudflare is taking too long to answer. Tap Reload to try again.")
} catch (e: CloudflareException) { null to (e.message ?: "Cloudflare couldn't be read.") }

/** A SQLite name in double quotes, safe to put in a query. */
private fun ident(name: String) = "\"" + name.replace("\"", "\"\"") + "\""

/** A SQLite column type in the words the grid knows: INTEGER is a number, BLOB is bytes. */
private fun sqliteType(t: String): String {
    val u = t.uppercase()
    return when {
        "INT" in u -> "integer"
        "REAL" in u || "FLOA" in u || "DOUB" in u || "NUMERIC" in u || "DECIMAL" in u -> "real"
        "BOOL" in u -> "boolean"
        "BLOB" in u -> "blob"
        u.isBlank() -> "any"
        else -> t.lowercase()
    }
}

/** One folder of an R2 bucket: the folders in it to open, the files to copy the path of. */
@Composable
fun CloudflareBucketScreen(state: AppState, accountId: String, bucket: String, prefix: String) {
    var found by remember(bucket, prefix) { mutableStateOf<CfObjects?>(null) }
    var note by remember(bucket, prefix) { mutableStateOf<String?>(null) }
    var round by remember(bucket, prefix) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    LaunchedEffect(bucket, prefix, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { note = "Connect Cloudflare first."; return@LaunchedEffect }
        note = null
        val (o, why) = cfLive { c.objects(t, accountId, bucket, prefix) }
        found = o; note = why
    }
    Page {
        TopBar({ state.pop() }) {
            if (prefix.isEmpty()) CfStoreKeep(state, CfStore("r2", accountId, bucket), bucket)
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Cloudflare") { runCatching { uri.openUri("https://dash.cloudflare.com/$accountId/r2/default/buckets/$bucket") } }
            RefreshAction { found = null; round++ }
        }
        val folder = prefix.trimEnd('/').substringAfterLast('/')
        DetailHeader(if (prefix.isEmpty()) "R2 bucket" else bucket, if (prefix.isEmpty()) bucket else folder,
            if (prefix.isEmpty()) null else prefix.trimEnd('/'), Tint.ENV) { TintTile(if (prefix.isEmpty()) Icons.Rounded.CloudQueue else Icons.Rounded.Folder, Tint.ENV, 84.dp) }
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        val o = found
        if (o == null) { if (note == null) Busy(); return@Page }

        StatTiles(listOf(
            Stat(Icons.AutoMirrored.Rounded.InsertDriveFile, Tint.ENV, DbBrowse.compact(o.files.size.toLong()) + if (o.more) "+" else "", if (o.files.size == 1) "File" else "Files"),
            Stat(Icons.Rounded.Folder, DBT, "${o.folders.size}", if (o.folders.size == 1) "Folder" else "Folders"),
            Stat(Icons.Rounded.DataUsage, Tint.API, DbBrowse.size(o.files.sumOf { it.bytes }), "Size"),
        ))
        if (o.files.isEmpty() && o.folders.isEmpty()) { SoftNote(if (prefix.isEmpty()) "This bucket is empty." else "This folder is empty.", Tint.NEUTRAL, Icons.Rounded.Info); return@Page }
        if (o.folders.isNotEmpty()) {
            LayerHeader(Icons.Rounded.Folder, DBT, "Folders", "${o.folders.size}")
            Group {
                o.folders.forEach { f ->
                    row { LinkRow(Icons.Rounded.Folder, DBT, f.removePrefix(prefix).trimEnd('/')) { state.push(Screen.CloudflareBucket(accountId, bucket, f)) } }
                }
            }
        }
        if (o.files.isNotEmpty()) {
            LayerHeader(Icons.AutoMirrored.Rounded.InsertDriveFile, Tint.ENV, "Files", if (o.more) "first ${o.files.size} · not saved" else LIVE)
            Group {
                o.files.forEach { f ->
                    row {
                        LinkRow(fileIcon(f.type, f.key), Tint.ENV, f.key.removePrefix(prefix),
                            listOfNotNull(DbBrowse.size(f.bytes), f.modified.takeIf { it.isNotBlank() }?.let(DbBrowse::day)).joinToString(" · "),
                            trailing = { Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(20.dp), tint = Tint.ENV.ink) }) {
                            state.copy(scope, "File path", f.key)
                        }
                    }
                }
            }
            SoftNote("A tap copies the file's path in the bucket.", Tint.NEUTRAL)
        }
    }
}

/** A D1 database: its tables, each opening as a grid. */
@Composable
fun CloudflareD1Screen(state: AppState, accountId: String, id: String, name: String) {
    var tables by remember(id) { mutableStateOf<List<Pair<String, Boolean>>?>(null) }
    var counts by remember(id) { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var note by remember(id) { mutableStateOf<String?>(null) }
    var round by remember(id) { mutableStateOf(0) }
    val uri = LocalUriHandler.current
    LaunchedEffect(id, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { note = "Connect Cloudflare first."; return@LaunchedEffect }
        note = null
        val (r, why) = cfLive {
            c.d1Query(t, accountId, id, "select name, type from sqlite_master where type in ('table', 'view') and name not like 'sqlite_%' and name not like '_cf_%' order by name")
        }
        note = if (why != null && "isn't allowed" in why) D1_EDIT else why
        val list = r?.rows?.mapNotNull { v -> (v.getOrNull(0) ?: return@mapNotNull null) to (v.getOrNull(1) == "view") }
        tables = list
        // Each table's rows counted in one read; a count that fails leaves the list as it is.
        val plain = list.orEmpty().filter { !it.second }.map { it.first }
        if (plain.isNotEmpty()) cfLive {
            c.d1Query(t, accountId, id, plain.joinToString(" union all ") { "select '${it.replace("'", "''")}', count(*) from ${ident(it)}" })
        }.first?.let { res -> counts = res.rows.mapNotNull { v -> (v.getOrNull(0) ?: return@mapNotNull null) to (v.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null) }.toMap() }
    }
    Page {
        TopBar({ state.pop() }) {
            CfStoreKeep(state, CfStore("d1", accountId, id), name)
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Cloudflare") { runCatching { uri.openUri("https://dash.cloudflare.com/$accountId/workers/d1/databases/$id") } }
            RefreshAction { tables = null; counts = emptyMap(); round++ }
        }
        DetailHeader("D1 database", name, null, Tint.ENV) { TintTile(Icons.Rounded.Storage, Tint.ENV, 84.dp) }
        Group { row { CopyRow(state, Icons.Rounded.Key, "Database ID", id.take(8) + "…", "Database ID", id, Tint.ENV) } }
        Spacer(Modifier.height(4.dp))
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        val list = tables
        if (list == null) { if (note == null) Busy(); return@Page }
        LayerHeader(Icons.Rounded.TableChart, Tint.ENV, "Tables", LIVE)
        if (list.isEmpty()) { SoftNote("No tables yet.", Tint.NEUTRAL, Icons.Rounded.Info); return@Page }
        Group {
            list.forEach { (table, view) ->
                row {
                    LinkRow(if (view) Icons.Rounded.Visibility else Icons.Rounded.TableRows, Tint.ENV, table,
                        if (view) "View" else counts[table]?.let { DbBrowse.count(it) + if (it == 1L) " row" else " rows" }) {
                        state.push(Screen.CloudflareD1Table(accountId, id, name, table))
                    }
                }
            }
        }
    }
}

/** One D1 table as the grid Neon's tables use: its columns on top, the first rows under them. */
@Composable
fun CloudflareD1TableScreen(state: AppState, accountId: String, dbId: String, dbName: String, table: String) {
    var columns by remember(dbId, table) { mutableStateOf<List<DbColumn>?>(null) }
    var rows by remember(dbId, table) { mutableStateOf<SqlResult?>(null) }
    var count by remember(dbId, table) { mutableStateOf<Long?>(null) }
    var note by remember(dbId, table) { mutableStateOf<String?>(null) }
    var round by remember(dbId, table) { mutableStateOf(0) }
    var open by remember(dbId, table) { mutableStateOf<Int?>(null) }
    LaunchedEffect(dbId, table, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { note = "Connect Cloudflare first."; return@LaunchedEffect }
        note = null
        val (info, why) = cfLive { c.d1Query(t, accountId, dbId, "select name, type, \"notnull\", pk from pragma_table_info(${"'" + table.replace("'", "''") + "'"})") }
        if (info == null) { note = if (why != null && "isn't allowed" in why) D1_EDIT else why; return@LaunchedEffect }
        val cols = info.rows.mapNotNull { v ->
            DbColumn(v.getOrNull(0) ?: return@mapNotNull null, sqliteType(v.getOrNull(1).orEmpty()), v.getOrNull(2) != "1", (v.getOrNull(3)?.toIntOrNull() ?: 0) > 0)
        }
        columns = cols
        coroutineScope {
            val n = async { cfLive { c.d1Query(t, accountId, dbId, "select count(*) from ${ident(table)}") }.first?.rows?.firstOrNull()?.getOrNull(0)?.toLongOrNull() }
            // A column of bytes comes down as its size only.
            val what = if (cols.none { DbBrowse.binary(it.type) }) "*" else cols.joinToString(", ") { if (DbBrowse.binary(it.type)) "length(${ident(it.name)}) as ${ident(it.name)}" else ident(it.name) }
            val (r, late) = cfLive { c.d1Query(t, accountId, dbId, "select $what from ${ident(table)} limit ${DbBrowse.PREVIEW + 1}") }
            if (r != null) rows = r else note = late
            count = n.await()
        }
    }
    val cols = columns
    val data = rows
    Page {
        TopBar({ state.pop() }) {
            RefreshAction { columns = null; rows = null; count = null; round++ }
        }
        DetailHeader(dbName, table, "D1", Tint.ENV) { TintTile(Icons.Rounded.TableChart, Tint.ENV, 84.dp) }
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        if (cols == null) { if (note == null) Busy(); return@Page }
        StatTiles(listOf(
            Stat(Icons.Rounded.TableRows, Tint.ENV, count?.let { DbBrowse.compact(it) } ?: "–", if (count == 1L) "Row" else "Rows"),
            Stat(Icons.Rounded.ViewColumn, DBT, "${cols.size}", if (cols.size == 1) "Column" else "Columns"),
        ))
        val more = data != null && data.rows.size > DbBrowse.PREVIEW
        LayerHeader(Icons.Rounded.TableRows, Tint.ENV, if (more) "First ${DbBrowse.PREVIEW} rows" else "Rows", LIVE)
        val names = data?.columns?.takeIf { it.isNotEmpty() } ?: cols.map { it.name }
        DataGrid(cols, names, data?.rows.orEmpty().take(DbBrowse.PREVIEW)) { open = it }
        when {
            data == null -> if (note == null) Busy()
            data.rows.isEmpty() -> SoftNote("No rows", Tint.NEUTRAL, Icons.Rounded.Info)
        }
    }
    val shown = open?.let { data?.rows?.getOrNull(it) }
    if (shown != null && data != null && cols != null) {
        KitSheet(DbBrowse.title(cols, data.columns, shown), Tint.ENV, Icons.Rounded.TableRows, { open = null }) {
            val scope = rememberCoroutineScope()
            RecordFields(cols, data.columns, shown) { n, v -> state.copy(scope, n, v) }
        }
    }
}

/** A KV namespace: its keys, each opening its value. */
@Composable
fun CloudflareKvScreen(state: AppState, accountId: String, id: String, title: String) {
    var keys by remember(id) { mutableStateOf<Pair<List<CfKvKey>, Boolean>?>(null) }
    var note by remember(id) { mutableStateOf<String?>(null) }
    var round by remember(id) { mutableStateOf(0) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
    var open by remember(id) { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    LaunchedEffect(id, round) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: run { note = "Connect Cloudflare first."; return@LaunchedEffect }
        note = null
        val (k, why) = cfLive { c.kvKeys(t, accountId, id) }
        keys = k; note = why
    }
    Page {
        TopBar({ state.pop() }) {
            CfStoreKeep(state, CfStore("kv", accountId, id), title)
            ToolbarAction(Icons.AutoMirrored.Rounded.OpenInNew, "Open on Cloudflare") { runCatching { uri.openUri("https://dash.cloudflare.com/$accountId/workers/kv/namespaces/$id") } }
            RefreshAction { keys = null; round++ }
        }
        DetailHeader("KV namespace", title, null, DBT) { TintTile(Icons.Rounded.Key, DBT, 84.dp) }
        Group { row { CopyRow(state, Icons.Rounded.Key, "Namespace ID", id.take(8) + "…", "Namespace ID", id, DBT) } }
        Spacer(Modifier.height(4.dp))
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        val (list, more) = keys ?: run { if (note == null) Busy(); return@Page }
        LayerHeader(Icons.Rounded.Key, DBT, "Keys", if (more) "first ${list.size} · not saved" else LIVE)
        if (list.isEmpty()) { SoftNote("No keys yet.", Tint.NEUTRAL, Icons.Rounded.Info); return@Page }
        if (list.size > 12) VaultTextField(filter, { filter = it }, "Search keys", FormPadding.padding(bottom = 8.dp).sinkAway())
        val shown = list.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
        Group {
            shown.forEach { k ->
                row {
                    LinkRow(Icons.Rounded.Key, DBT, k.name, k.expires?.let { "Runs out on its own" }) { open = k.name }
                }
            }
        }
        if (shown.isEmpty()) SoftNote("No key matches.", Tint.NEUTRAL)
    }
    open?.let { key -> KvValueSheet(state, accountId, id, key) { open = null } }
}

/** One KV value, read when it opens, with a copy at the top. */
@Composable
private fun KvValueSheet(state: AppState, accountId: String, namespace: String, key: String, onDismiss: () -> Unit) {
    var value by remember(key) { mutableStateOf<String?>(null) }
    var note by remember(key) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(key) {
        val c = state.cloudflare.client ?: return@LaunchedEffect
        val t = state.cloudflare.token(accountId) ?: return@LaunchedEffect
        val (v, why) = cfLive { c.kvValue(t, accountId, namespace, key) }
        value = v; note = why
    }
    KitSheet(key, DBT, Icons.Rounded.Key, onDismiss, subtitle = "KV value · live", actions = {
        value?.let { v -> ToolbarAction(Icons.Rounded.ContentCopy, "Copy") { state.copy(scope, key, v) } }
    }) {
        val v = value
        when {
            note != null -> SoftNote(note!!, Tint.DANGER, Icons.Rounded.WarningAmber)
            v == null -> Busy()
            v.isEmpty() -> SoftNote("Empty", Tint.NEUTRAL, Icons.Rounded.Info)
            v.any { it.code < 9 || it == '�' } -> SoftNote("Binary · ${DbBrowse.size(v.length.toLong())}. Open it on Cloudflare to download it.", Tint.NEUTRAL, Icons.Rounded.Info)
            else -> {
                Text(DbBrowse.short(v, 4000), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
