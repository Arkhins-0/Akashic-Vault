package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.ui.components.growIn
import com.arkhins.akashic.ui.components.sinkAway
import com.arkhins.akashic.ui.components.RefreshAction
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkhins.akashic.dev.CellKind
import com.arkhins.akashic.dev.DbBrowse
import com.arkhins.akashic.dev.DbBucket
import com.arkhins.akashic.dev.DbColumn
import com.arkhins.akashic.dev.DbFile
import com.arkhins.akashic.dev.DbTable
import com.arkhins.akashic.dev.SqlResult
import com.arkhins.akashic.sync.DbException
import com.arkhins.akashic.sync.DbSource
import com.arkhins.akashic.sync.NeonClient
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Chip
import com.arkhins.akashic.ui.components.ChipRow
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
import com.arkhins.akashic.ui.components.cardColor
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** What a live section says beside its title: read now, kept nowhere. */
private const val LIVE = "live · not saved"
private const val SLOW = "The database is taking too long to answer. Tap Reload to try again."

/** A read that gives up after a while, with the reason in plain words when it fails. */
private suspend fun <T> live(read: suspend () -> T): Pair<T?, String?> = try {
    withTimeoutOrNull(45_000) { read() }?.let { it to null } ?: (null to SLOW)
} catch (e: DbException) { null to (e.message ?: "The database couldn't be read.") }

/**
 * The tables of a database, read as the page opens. With several schemas each is a chip, the
 * ones the service keeps for itself ([own]) after the user's.
 */
@Composable
internal fun LiveTables(state: AppState, source: DbSource?, where: String, round: Int, own: Set<String> = emptySet(), onRead: (Int?) -> Unit = {}) {
    var tables by remember(source) { mutableStateOf<List<DbTable>?>(null) }
    var note by remember(source) { mutableStateOf<String?>(null) }
    var schema by remember(source) { mutableStateOf<String?>(null) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable(source) { mutableStateOf("") }

    LaunchedEffect(source, round) {
        tables = null; note = null; onRead(null)
        if (source == null) return@LaunchedEffect
        val (found, why) = live { DbBrowse.tables(state.db.sql(source, DbBrowse.TABLES)) }
        tables = found; note = why
        onRead(found?.size)
    }
    if (source == null) return

    LayerHeader(Icons.Rounded.TableChart, Tint.ENV, "Tables", LIVE)
    val list = tables
    when {
        note != null -> SoftNote(note!!, Tint.API, Icons.Rounded.Info)
        list == null -> Busy()
        list.isEmpty() -> SoftNote("No tables yet.", Tint.NEUTRAL, Icons.Rounded.Info)
        else -> {
            val schemas = list.map { it.schema }.distinct().sortedWith(compareBy({ it in own }, { it != "public" }, { it }))
            val picked = schema?.takeIf { it in schemas } ?: schemas.first()
            if (schemas.size > 1) ChipRow(FormPadding.padding(bottom = 8.dp)) {
                schemas.forEach { s -> Chip("$s · ${list.count { it.schema == s }}", if (s in own) Tint.NEUTRAL else Tint.ENV, selected = s == picked, onClick = { schema = s; filter = "" }) }
            }
            val inSchema = list.filter { it.schema == picked }
            if (inSchema.size > 12) VaultTextField(filter, { filter = it }, "Search tables", FormPadding.padding(bottom = 8.dp).sinkAway())
            val shown = inSchema.filter { filter.isBlank() || it.name.contains(filter.trim(), ignoreCase = true) }
            Group {
                shown.forEach { t ->
                    row {
                        LinkRow(if (t.view) Icons.Rounded.Visibility else Icons.Rounded.TableRows, Tint.ENV, t.name,
                            listOfNotNull(if (t.view) "View" else null, if (!t.view && t.rows > 0) DbBrowse.count(t.rows, exact = false) + (if (t.rows == 1L) " row" else " rows") else null,
                                if (t.bytes > 0) DbBrowse.size(t.bytes) else null).joinToString(" · ").ifBlank { null }) {
                            state.push(Screen.DbTableView(source, where, t.schema, t.name))
                        }
                    }
                }
            }
            if (shown.isEmpty()) SoftNote("No table matches.", Tint.NEUTRAL)
        }
    }
}

/** A Supabase project's storage buckets, read as the page opens. Nothing shows when it has none. */
@Composable
internal fun LiveBuckets(state: AppState, ref: String, round: Int) {
    var buckets by remember(ref) { mutableStateOf<List<DbBucket>?>(null) }
    LaunchedEffect(ref, round) {
        buckets = null
        buckets = live { state.db.buckets(ref) }.first.orEmpty()
    }
    val list = buckets
    if (list != null && list.isEmpty()) return
    LayerHeader(Icons.Rounded.Folder, DBT, "Storage", LIVE)
    if (list == null) { Busy(); return }
    Group {
        list.forEach { b ->
            row {
                LinkRow(Icons.Rounded.Folder, DBT, b.name,
                    if (b.files < 0) null else if (b.files == 0L) "Empty" else DbBrowse.count(b.files) + (if (b.files == 1L) " file" else " files") + " · " + DbBrowse.size(b.bytes),
                    value = if (b.public) "Public" else null) { state.push(Screen.DbBucketView(ref, b.id, b.name, b.public)) }
            }
        }
    }
}

/**
 * One table, read live, as the grid it is: a column each with its type on top, the first rows under
 * them, and the row numbers staying put while the columns slide sideways. A tap on a row shows the
 * whole record.
 */
@Composable
fun DbTableScreen(state: AppState, source: DbSource, where: String, schema: String, table: String) {
    var columns by remember(source, schema, table) { mutableStateOf<List<DbColumn>?>(null) }
    var rows by remember(source, schema, table) { mutableStateOf<SqlResult?>(null) }
    var count by remember(source, schema, table) { mutableStateOf<Long?>(null) }
    var bytes by remember(source, schema, table) { mutableStateOf(0L) }
    var note by remember(source, schema, table) { mutableStateOf<String?>(null) }
    var round by remember(source, schema, table) { mutableStateOf(0) }
    var open by remember(source, schema, table) { mutableStateOf<Int?>(null) }

    LaunchedEffect(source, schema, table, round) {
        note = null
        // The columns first: on Neon that read also fetches the connection the next two share.
        val (cols, why) = live { DbBrowse.columns(state.db.sql(source, DbBrowse.columnsSql(schema, table))) }
        if (cols == null) { note = why; return@LaunchedEffect }
        columns = cols
        coroutineScope {
            // The count is a nicety with its own limit: a table too slow to count still shows its rows.
            val c = async { withTimeoutOrNull(20_000) { runCatching { state.db.sql(source, DbBrowse.countSql(schema, table)).rows.firstOrNull() }.getOrNull() } }
            val (found, late) = live { state.db.sql(source, DbBrowse.rowsSql(schema, table, cols)) }
            if (found != null) rows = found else note = late
            c.await()?.let { v -> count = v.getOrNull(0)?.toLongOrNull(); bytes = v.getOrNull(1)?.toLongOrNull() ?: 0 }
        }
    }

    val cols = columns
    val data = rows
    Page {
        TopBar({ state.pop() }) {
            RefreshAction { columns = null; rows = null; count = null; round++ }
        }
        DetailHeader(where, table, if (schema == "public") null else "In $schema", Tint.ENV) { TintTile(Icons.Rounded.TableChart, Tint.ENV, 84.dp) }
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        if (cols == null) { if (note == null) Busy(); return@Page }

        StatTiles(listOfNotNull(
            Stat(Icons.Rounded.TableRows, Tint.ENV, count?.let { DbBrowse.compact(it, DbBrowse.COUNT_CAP.toLong()) } ?: "–", if (count == 1L) "Row" else "Rows"),
            Stat(Icons.Rounded.ViewColumn, DBT, "${cols.size}", if (cols.size == 1) "Column" else "Columns"),
            if (bytes > 0) Stat(Icons.Rounded.DataUsage, Tint.API, DbBrowse.size(bytes), "Size") else null,
        ))

        val more = data != null && data.rows.size > DbBrowse.PREVIEW
        LayerHeader(Icons.Rounded.TableRows, Tint.ENV, if (more) "First ${DbBrowse.PREVIEW} rows" else "Rows", LIVE)
        // The columns show at once; the rows fill in under them.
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

private val GRID_NUMBER = 40.dp
private val GRID_HEAD = 54.dp
private val GRID_ROW = 44.dp
private val GRID_PAD = 12.dp

/**
 * A table drawn as a table. Each column is as wide as what it holds (up to a limit), numbers sit to
 * the right, a yes or no is a mark, and nothing there is quiet. The key column's name is amber.
 */
@Composable
internal fun DataGrid(cols: List<DbColumn>, names: List<String>, rows: List<List<String?>>, onOpen: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val head = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val kind = MaterialTheme.typography.labelSmall
    val body = MaterialTheme.typography.bodyMedium
    val types = remember(cols, names) { names.map { n -> cols.firstOrNull { it.name == n } } }
    val cells = remember(types, rows) { rows.map { r -> names.indices.map { i -> DbBrowse.cell(types[i]?.type.orEmpty(), r.getOrNull(i)) } } }
    val natural = remember(types, cells, density) {
        names.indices.map { i ->
            val widest = maxOf(
                measurer.measure(names[i], head).size.width + if (types[i]?.key == true) with(density) { 18.dp.roundToPx() } else 0,
                measurer.measure(DbBrowse.type(types[i]?.type.orEmpty()), kind).size.width,
                cells.maxOfOrNull { measurer.measure(it[i].text, body).size.width } ?: 0,
            )
            with(density) { widest.toDp() }.coerceIn(40.dp, 168.dp) + GRID_PAD * 2
        }
    }
    val line = c.outlineVariant.copy(alpha = 0.6f)
    val scroll = rememberScrollState()

    BoxWithConstraints(FormPadding.padding(vertical = 4.dp).fillMaxWidth().growIn().clip(RoundedCornerShape(20.dp)).background(cardColor())) {
        // A narrow table keeps its columns their own size; the last one takes what's left, so no gap opens between them.
        val room = maxWidth - GRID_NUMBER
        val spare = room - natural.fold(0.dp) { sum, w -> sum + w }
        val widths = if (spare > 0.dp && natural.isNotEmpty()) natural.mapIndexed { i, w -> if (i == natural.lastIndex) w + spare else w } else natural
        // The stretched column reads from the left, or its numbers would sit far from their row.
        val stretched = if (spare > 0.dp) natural.lastIndex else -1
        Row {
            Column(Modifier.width(GRID_NUMBER)) {
                Box(Modifier.fillMaxWidth().height(GRID_HEAD).background(Tint.ENV.soft), contentAlignment = Alignment.Center) {
                    Text("#", style = head, color = Tint.ENV.ink)
                }
                rows.indices.forEach { i ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                    Box(Modifier.fillMaxWidth().height(GRID_ROW).clickable { onOpen(i) }, contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Tint.ENV.ink)
                    }
                }
            }
            Column(Modifier.weight(1f).horizontalScroll(scroll)) {
                Row(Modifier.height(GRID_HEAD).background(Tint.ENV.soft)) {
                    names.forEachIndexed { i, n ->
                        val col = types[i]
                        // A column of numbers has its name to the right too, over them.
                        val right = i != stretched && DbBrowse.cell(col?.type.orEmpty(), "0").kind.let { it == CellKind.NUMBER || it == CellKind.BYTES }
                        Column(Modifier.width(widths[i]).padding(horizontal = GRID_PAD).align(Alignment.CenterVertically), horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (col?.key == true) { Icon(Icons.Rounded.Key, "Key", Modifier.size(14.dp), tint = Tint.API.ink); Spacer(Modifier.width(4.dp)) }
                                Text(n, style = head, color = if (col?.key == true) Tint.API.ink else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(DbBrowse.type(col?.type.orEmpty()), style = kind, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                cells.forEachIndexed { i, r ->
                    Box(Modifier.width(widths.fold(0.dp) { sum, w -> sum + w }).height(1.dp).background(line))
                    Row(Modifier.height(GRID_ROW).clickable { onOpen(i) }, verticalAlignment = Alignment.CenterVertically) {
                        r.forEachIndexed { k, cell ->
                            val right = k != stretched && (cell.kind == CellKind.NUMBER || cell.kind == CellKind.BYTES)
                            Box(Modifier.width(widths[k]).padding(horizontal = GRID_PAD), contentAlignment = if (right) Alignment.CenterEnd else Alignment.CenterStart) {
                                when (cell.kind) {
                                    CellKind.YES -> Icon(Icons.Rounded.CheckCircle, "Yes", Modifier.size(18.dp), tint = Tint.ENV.color)
                                    CellKind.NO -> Icon(Icons.Rounded.Remove, "No", Modifier.size(18.dp), tint = c.outline)
                                    else -> Text(cell.text, style = body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        color = when (cell.kind) { CellKind.NULL, CellKind.EMPTY -> c.outline; CellKind.BYTES -> c.onSurfaceVariant; else -> c.onSurface })
                                }
                            }
                        }
                    }
                }
            }
        }
        // More columns to the right: the rows fade out at the edge until the last one is reached.
        if (scroll.canScrollForward && rows.isNotEmpty()) Box(Modifier.matchParentSize().padding(top = GRID_HEAD)) {
            Box(Modifier.align(Alignment.CenterEnd).width(28.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(cardColor().copy(alpha = 0f), cardColor()))))
        }
    }
}

/** A whole record, a field to a line: its name and type, and the value under them. A tap copies the value. */
@Composable
internal fun RecordFields(cols: List<DbColumn>, names: List<String>, row: List<String?>, onCopy: (String, String) -> Unit) {
    val c = MaterialTheme.colorScheme
    names.forEachIndexed { i, n ->
        val col = cols.firstOrNull { it.name == n }
        val v = row.getOrNull(i)
        val binary = col != null && DbBrowse.binary(col.type)
        val cell = DbBrowse.cell(col?.type.orEmpty(), v)
        val quiet = cell.kind == CellKind.NULL || cell.kind == CellKind.EMPTY
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (quiet || binary || v == null) Modifier else Modifier.clickable { onCopy(n, v) }).padding(vertical = 8.dp, horizontal = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (col?.key == true) { Icon(Icons.Rounded.Key, "Key", Modifier.size(14.dp), tint = Tint.API.ink); Spacer(Modifier.width(4.dp)) }
                Text(n, style = MaterialTheme.typography.labelLarge, color = if (col?.key == true) Tint.API.ink else Tint.ENV.ink, modifier = Modifier.weight(1f))
                Text(DbBrowse.type(col?.type.orEmpty()), style = MaterialTheme.typography.labelSmall, color = c.outline)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                when { binary -> "Binary · " + cell.text; cell.kind == CellKind.YES || cell.kind == CellKind.NO -> cell.text; else -> DbBrowse.short(v, 1200) },
                style = MaterialTheme.typography.bodyMedium, color = if (quiet) c.outline else c.onSurface,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Tap a value to copy it.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
}

internal fun fileIcon(type: String, name: String): ImageVector = when {
    type.startsWith("image/") -> Icons.Rounded.Image
    type.startsWith("video/") -> Icons.Rounded.Movie
    type.startsWith("audio/") -> Icons.Rounded.AudioFile
    type.startsWith("text/") || type == "application/pdf" || name.endsWith(".md") -> Icons.Rounded.Description
    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

/** One storage bucket, read live: its files by name. A tap copies a public file's address, or a private one's path. */
@Composable
fun DbBucketScreen(state: AppState, ref: String, bucket: String, name: String, public: Boolean) {
    var files by remember(ref, bucket) { mutableStateOf<List<DbFile>?>(null) }
    var total by remember(ref, bucket) { mutableStateOf<Pair<Long, Long>?>(null) }
    var note by remember(ref, bucket) { mutableStateOf<String?>(null) }
    var round by remember(ref, bucket) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val source = remember(ref) { DbSource.Supabase(ref) }

    LaunchedEffect(ref, bucket, round) {
        note = null
        val (found, why) = live {
            coroutineScope {
                val f = async { DbBrowse.files(state.db.sql(source, DbBrowse.filesSql(bucket))) }
                val t = async { runCatching { state.db.sql(source, DbBrowse.totalSql(bucket)).rows.firstOrNull() }.getOrNull() }
                t.await()?.let { v -> total = (v.getOrNull(0)?.toLongOrNull() ?: 0) to (v.getOrNull(1)?.toDoubleOrNull()?.toLong() ?: 0) }
                f.await()
            }
        }
        files = found; note = why
    }

    val list = files
    Page {
        TopBar({ state.pop() }) {
            RefreshAction { files = null; total = null; round++ }
        }
        DetailHeader("Supabase storage", name, if (public) "Public · anyone with a file's address can open it" else "Private", DBT) { TintTile(Icons.Rounded.Folder, DBT, 84.dp) }
        note?.let { SoftNote(it, Tint.API, Icons.Rounded.Info) }
        if (list == null) { if (note == null) Busy(); return@Page }

        val count = total?.first ?: list.size.toLong()
        StatTiles(listOfNotNull(
            Stat(Icons.AutoMirrored.Rounded.InsertDriveFile, DBT, DbBrowse.compact(count), if (count == 1L) "File" else "Files"),
            Stat(Icons.Rounded.DataUsage, Tint.API, DbBrowse.size(total?.second ?: list.sumOf { it.bytes }), "Size"),
            Stat(if (public) Icons.Rounded.Public else Icons.Rounded.Lock, if (public) Tint.ENV else Tint.NEUTRAL, if (public) "Public" else "Private", "Access"),
        ), words = true)

        LayerHeader(Icons.AutoMirrored.Rounded.InsertDriveFile, DBT, "Files", if (list.size > DbBrowse.FILES) "first ${DbBrowse.FILES} · not saved" else LIVE)
        if (list.isEmpty()) { SoftNote("This bucket is empty.", Tint.NEUTRAL, Icons.Rounded.Info); return@Page }
        Group {
            list.take(DbBrowse.FILES).forEach { f ->
                val folder = f.name.substringBeforeLast('/', "")
                row {
                    LinkRow(fileIcon(f.type, f.name), DBT, f.name.substringAfterLast('/'),
                        listOfNotNull(folder.takeIf { it.isNotBlank() }, DbBrowse.size(f.bytes), f.updated.takeIf { it.isNotBlank() }?.let(DbBrowse::day)).joinToString(" · "),
                        trailing = { Icon(Icons.Rounded.ContentCopy, "Copy", Modifier.size(20.dp), tint = DBT.ink) }) {
                        if (public) state.copy(scope, "File address", "https://$ref.supabase.co/storage/v1/object/public/" + (listOf(bucket) + f.name.split('/')).joinToString("/") { NeonClient.enc(it) })
                        else state.copy(scope, "File path", f.name)
                    }
                }
            }
        }
    }
}
