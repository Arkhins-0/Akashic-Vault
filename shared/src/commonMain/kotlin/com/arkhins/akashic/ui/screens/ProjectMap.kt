package com.arkhins.akashic.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkhins.akashic.dev.EnvFormat
import com.arkhins.akashic.dev.EnvFormats
import com.arkhins.akashic.dev.LinkGroup
import com.arkhins.akashic.dev.envFormat
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.dev.childLabel
import com.arkhins.akashic.dev.fullPlace
import com.arkhins.akashic.dev.scopeName
import com.arkhins.akashic.dev.serviceShort
import kotlinx.coroutines.launch
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.Screen
import com.arkhins.akashic.ui.components.Brands
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.KitSheet
import com.arkhins.akashic.ui.components.LinkRow
import com.arkhins.akashic.ui.components.LocalBar
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.TileIcon
import com.arkhins.akashic.ui.components.TintTile
import com.arkhins.akashic.ui.components.cardColor
import com.arkhins.akashic.vault.EnvFile
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * The project map: the project on top, its apps and shared services in columns under it, and
 * under each one icon per kind of thing it keeps (Actions, a hosting environment, .env files,
 * signing keys, API keys) with a count. A project can hold hundreds of values, so the values
 * themselves never sit on the map: tapping an icon lists them. Drag to move, pinch or the
 * buttons to zoom. A numbered link tag marks groups that hold the same value somewhere else.
 */

/** One value or item a group holds, as a row of its list. */
private class MapRow(val label: String, val sub: String, val itemId: String, val name: String, val open: () -> Unit)

/** One icon on the map: a kind of thing a place keeps, with everything of that kind. */
private class MapGroup(val id: String, val title: String, val icon: ImageVector, val tint: Tint, val rows: List<MapRow>)

/** A box on the map: the project, an app, a hosting or cloud service. */
private class MapNode(
    val id: String, val title: String, val sub: String, val icon: ImageVector, val tint: Tint,
    val groups: List<MapGroup>, val children: List<MapNode>,
)

/** Where a box or icon sits, in dp on the map. */
private data class Spot(val x: Float, val y: Float, val w: Float, val h: Float)

/** A rail of icons under a box: its height and the icons on it. */
private class Rail(val y: Float, val groups: List<MapGroup>)

private class MapLayout(
    val spots: Map<String, Spot>, val rails: Map<String, List<Rail>>, val columnOf: Map<String, Int>,
    val width: Float, val height: Float,
)

private const val COLW = 250f
private const val CGAP = 34f
private const val IND = 36f
private const val VG = 14f
private const val BGAP = 24f
private const val MAP_GW = 66f
private const val MAP_GH = 84f
private const val NODE_H = 60f
private const val ROOT_W = 240f
private const val ROOT_H = 76f

/** The six colours the link tags take in turn. */
private val LINK_COLOURS = listOf(Color(0xFF8B5CF6), Color(0xFF0EA5E9), Color(0xFFF43F5E), Color(0xFF14B8A6), Color(0xFFF59E0B), Color(0xFF22C55E))

private fun norm(s: String) = s.lowercase().filter { it != ' ' && it != '_' && it != '-' }

/**
 * The groups of a set of values: each set its own icon, titled by its environment. A set holding
 * both secrets and plain values (variables) shows them as two icons, never mixed.
 */
private fun setGroups(state: AppState, sets: List<EnvFile>, prefix: String, icon: (EnvFile) -> ImageVector, tint: (EnvFile) -> Tint): List<MapGroup> =
    sets.flatMap { s ->
        val live = s.entries.filter { !it.gone && it.key.isNotBlank() }
        val title = s.childLabel().ifBlank { s.serviceShort }
        fun rows(of: List<com.arkhins.akashic.vault.EnvEntry>) = of.map { e -> MapRow(e.key, s.fullPlace(), s.id, e.key) { state.push(Screen.EnvView(s.id)) } }
        val (plain, secret) = live.partition { it.plain }
        if (plain.isEmpty() || secret.isEmpty()) listOf(MapGroup("$prefix:${s.id}", title, icon(s), tint(s), rows(live)))
        else listOf(
            MapGroup("$prefix:${s.id}", "$title secrets", Icons.Rounded.Lock, tint(s), rows(secret)),
            MapGroup("$prefix:${s.id}:v", "$title variables", Icons.Rounded.Tune, tint(s), rows(plain)),
        )
    }

/** Each .env file its own icon, told apart by its stage: production, beta, staging, test, local. */
private fun envFileIcon(s: EnvFile): ImageVector {
    val st = s.environment.lowercase()
    return when {
        s.envFormat == EnvFormat.PROPERTIES -> Icons.Rounded.Settings
        listOf("example", "sample", "template").any { it in st } -> Icons.Rounded.ContentCopy
        "prod" in st || st == "live" || st == "main" -> Icons.Rounded.RocketLaunch
        "beta" in st || "alpha" in st -> Icons.Rounded.Science
        "stag" in st || "preview" in st || "uat" in st -> Icons.Rounded.Layers
        "test" in st || "ci" == st -> Icons.Rounded.BugReport
        st in setOf("", "dev", "development", "local") -> Icons.Rounded.Code
        else -> Icons.Rounded.Description
    }
}

/** Each .env file as an icon of its own, named as the file is: ".env", ".env.beta". */
private fun envGroups(state: AppState, files: List<EnvFile>, owner: String): List<MapGroup> = files.map { s ->
    MapGroup(
        "e:$owner:${s.id}", EnvFormats.fileName(s), envFileIcon(s), Tint.ENV,
        s.entries.filter { !it.gone && it.key.isNotBlank() }.map { e -> MapRow(e.key, EnvFormats.fileName(s), s.id, e.key) { state.push(Screen.EnvView(s.id)) } },
    )
}

private fun buildMap(state: AppState, tree: com.arkhins.akashic.dev.ProjectTree): MapNode {
    fun hosting(h: com.arkhins.akashic.dev.HostingNode, owner: String) = MapNode(
        "h:$owner:${h.key}", h.name, h.label.ifBlank { h.service.name.lowercase().replaceFirstChar { it.uppercase() } },
        h.service.icon(), h.service.tint,
        setGroups(state, h.sets, "s", { Icons.Rounded.DataObject }, { h.service.tint }), emptyList(),
    )
    val apps = tree.apps.filter { it.listed || !it.isEmpty }.map { a ->
        val groups = buildList {
            // GitHub keeps secrets and variables apart, and so does the map.
            fun actionRows(plain: Boolean) = a.actions.flatMap { s ->
                s.entries.filter { !it.gone && it.key.isNotBlank() && it.plain == plain }
                    .map { e -> MapRow(e.key, s.scopeName().ifBlank { "Repository" }, s.id, e.key) { state.push(Screen.EnvView(s.id)) } }
            }
            actionRows(false).takeIf { it.isNotEmpty() }?.let { add(MapGroup("a:${a.id}", "Secrets", Icons.Rounded.Lock, Tint.CLOUD, it)) }
            actionRows(true).takeIf { it.isNotEmpty() }?.let { add(MapGroup("av:${a.id}", "Variables", Icons.Rounded.Tune, Tint.CLOUD, it)) }
            addAll(envGroups(state, a.envFiles, a.id))
            if (a.keystores.isNotEmpty()) add(MapGroup(
                "k:${a.id}", "Signing keys", Icons.Rounded.VerifiedUser, Tint.KEYSTORE,
                a.keystores.map { k -> MapRow(k.name, k.fileName, k.id, k.fileName.ifBlank { k.name }) { state.push(Screen.KeystoreView(k.id)) } },
            ))
            if (a.apiKeys.isNotEmpty()) add(MapGroup(
                "p:${a.id}", "API keys", Icons.Rounded.Key, Tint.API,
                a.apiKeys.map { k -> MapRow(k.title, k.service, k.id, k.title) { state.push(Screen.ApiKeyView(k.id)) } },
            ))
        }
        MapNode(
            "app:${a.id}", a.name, a.repo.ifBlank { "App" }, if (a.repo.isNotBlank()) Brands.GitHub else Icons.Rounded.Apps, Tint.NEUTRAL,
            groups, a.hosting.map { hosting(it, a.id) },
        )
    }
    val sh = tree.shared
    val cloud = sh.cloud.map { hosting(it, "shared") }
    val loose = buildList {
        addAll(envGroups(state, sh.envFiles, "shared"))
        if (sh.keystores.isNotEmpty()) add(MapGroup(
            "k:shared", "Signing keys", Icons.Rounded.VerifiedUser, Tint.KEYSTORE,
            sh.keystores.map { k -> MapRow(k.name, k.fileName, k.id, k.fileName.ifBlank { k.name }) { state.push(Screen.KeystoreView(k.id)) } },
        ))
        if (sh.apiKeys.isNotEmpty()) add(MapGroup(
            "p:shared", "API keys", Icons.Rounded.Key, Tint.API,
            sh.apiKeys.map { k -> MapRow(k.title, k.service, k.id, k.title) { state.push(Screen.ApiKeyView(k.id)) } },
        ))
    }
    val shared = if (loose.isEmpty()) emptyList() else listOf(MapNode("shared", "Shared", "Kept for the whole project", Icons.Rounded.Hub, Tint.PROJECT, loose, emptyList()))
    val p = tree.project
    return MapNode("root", p.name, "Project", Icons.Rounded.Folder, Tint.PROJECT, emptyList(), apps + cloud + shared)
}

/** Places every box and icon: the project on top, then its branches in [cols] columns, shortest column first. */
private fun layOut(root: MapNode, cols: Int): MapLayout {
    val spots = mutableMapOf<String, Spot>()
    val rails = mutableMapOf<String, List<Rail>>()
    val columnOf = mutableMapOf<String, Int>()
    fun branch(n: MapNode, x: Float, y: Float, avail: Float): Float {
        spots[n.id] = Spot(x, y, avail, NODE_H)
        var yy = y + NODE_H
        val rows = mutableListOf<Rail>()
        if (n.groups.isNotEmpty()) {
            val per = max(1, floor((avail - IND) / MAP_GW).toInt())
            n.groups.chunked(per).forEach { row ->
                val rail = yy + 14f
                row.forEachIndexed { j, g -> spots[g.id] = Spot(x + IND + j * MAP_GW, rail + 12f, MAP_GW, MAP_GH) }
                rows += Rail(rail, row)
                yy = rail + 12f + MAP_GH
            }
        }
        rails[n.id] = rows
        n.children.forEach { c -> yy = branch(c, x + IND, yy + VG, avail - IND) }
        return yy
    }
    val total = cols * COLW + (cols - 1) * CGAP
    spots[root.id] = Spot(total / 2 - ROOT_W / 2, 0f, ROOT_W, ROOT_H)
    val colY = FloatArray(cols) { ROOT_H + 50f }
    root.children.forEach { b ->
        val c = colY.indices.minBy { colY[it] }
        columnOf[b.id] = c
        colY[c] = branch(b, c * (COLW + CGAP), colY[c], COLW) + BGAP
    }
    return MapLayout(spots, rails, columnOf, total, colY.max())
}

private data class Cam(val x: Float, val y: Float, val k: Float)

@Composable
fun ProjectMapScreen(state: AppState, projectId: String) {
    val tree = rememberTree(state, projectId) ?: return
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val root = remember(tree) { buildMap(state, tree) }
    val allGroups = remember(root) { buildList { fun w(n: MapNode) { addAll(n.groups); n.children.forEach(::w) }; w(root) } }
    val allNodes = remember(root) { buildList { fun w(n: MapNode) { add(n); n.children.forEach(::w) }; w(root) } }
    val parentOf = remember(root) { buildMap { fun w(n: MapNode) { n.groups.forEach { put(it.id, n.id) }; n.children.forEach { put(it.id, n.id); w(it) } }; w(root) } }

    // Groups that hold the same value as another group: joined into numbered sets.
    val links = remember(tree) { ValueLinks.groups(tree.sets, tree.apiKeys, tree.keystores) }
    val linkInfo = remember(links, allGroups) { linkSets(links, allGroups) }
    val linkOf = linkInfo.first
    val linkedRows = linkInfo.second

    var showLinks by remember { mutableStateOf(true) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<MapGroup?>(null) }
    var before by remember { mutableStateOf<Cam?>(null) }
    var cam by remember { mutableStateOf(Cam(0f, 0f, 1f)) }
    suspend fun glide(to: Cam) {
        val from = cam
        animate(0f, 1f, animationSpec = tween(320, easing = FastOutSlowInEasing)) { v, _ ->
            cam = Cam(from.x + (to.x - from.x) * v, from.y + (to.y - from.y) * v, from.k + (to.k - from.k) * v)
        }
    }
    val tintColor = Tint.entries.associateWith { it.color }

    val q = norm(query.trim())
    val hits = remember(q, allGroups, allNodes) {
        if (q.isEmpty()) emptySet() else
            (allGroups.filter { g -> norm(g.title).contains(q) || g.rows.any { norm(it.label).contains(q) } }.map { it.id } +
                allNodes.filter { norm(it.title + it.sub).contains(q) }.map { it.id }).toSet()
    }
    val paths = remember(hits, parentOf) { buildSet { hits.forEach { var p = parentOf[it]; while (p != null) { add(p); p = parentOf[p] } } } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewW = with(density) { maxWidth.toPx() }
        val viewH = with(density) { maxHeight.toPx() }
        val cols = if (maxWidth < 600.dp) 2 else min(4, max(2, floor((maxWidth.value - 40f) / (COLW + CGAP)).toInt()))
        val layout = remember(root, cols) { layOut(root, cols) }
        val d = density.density
        val top = with(density) { (WindowInsets.statusBars.getTop(this) + 150.dp.roundToPx()).toFloat() }
        val barH = LocalBar.current?.shownHeight ?: 0f

        fun clampK(k: Float) = k.coerceIn(0.25f, 2.6f)
        fun fitAll(): Cam {
            val k = clampK(min((viewW - 24 * d) / ((layout.width + 32f) * d), 1f))
            return Cam((viewW - layout.width * k * d) / 2, top + 12 * d, k)
        }
        fun fitTo(ids: Collection<String>): Cam? {
            val s = ids.mapNotNull { layout.spots[it] }.ifEmpty { return null }
            val x0 = s.minOf { it.x }; val y0 = s.minOf { it.y }; val x1 = s.maxOf { it.x + it.w }; val y1 = s.maxOf { it.y + it.h }
            val pad = 40 * d
            val usableH = viewH - top - barH - 90 * d
            val k = clampK(min(min((viewW - pad * 2) / ((x1 - x0) * d), (usableH - pad) / ((y1 - y0) * d)), 1.5f))
            return Cam(viewW / 2 - (x0 + x1) / 2 * k * d, top + usableH / 2 - (y0 + y1) / 2 * k * d, k)
        }
        fun focus(id: String, k: Float = max(cam.k, 1.1f)): Cam? {
            val s = layout.spots[id] ?: return null
            return Cam(viewW / 2 - (s.x + s.w / 2) * k * d, top + (viewH - top) * 0.25f - (s.y + s.h / 2) * k * d, k)
        }
        fun zoomBy(f: Float) {
            val nk = clampK(cam.k * f)
            val cx = viewW / 2; val cy = viewH / 2
            scope.launch { glide(Cam(cx - (cx - cam.x) * (nk / cam.k), cy - (cy - cam.y) * (nk / cam.k), nk)) }
        }

        LaunchedEffect(layout, viewW) { cam = fitAll() }
        LaunchedEffect(q) {
            if (q.isEmpty()) return@LaunchedEffect
            kotlinx.coroutines.delay(220)
            fitTo(hits)?.let { glide(it) }
        }

        // ---- the map ----
        Box(
            Modifier.fillMaxSize().clipToBounds()
                .pointerInput(Unit) {
                    // Watched before the boxes and tiles get the touch, so a pinch or a drag that starts
                    // on one still moves the map. Once it moves, the touch is taken and the tap is off.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var moving = false
                        var travel = Offset.Zero
                        var stretch = 1f
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (!moving) {
                                travel += pan
                                stretch *= zoom
                                val fingers = event.changes.count { it.pressed }
                                if (fingers > 1 || travel.getDistance() > viewConfiguration.touchSlop || abs(1f - stretch) > 0.02f) moving = true
                            }
                            if (moving) {
                                if (zoom != 1f || pan != Offset.Zero) {
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    val now = cam
                                    val nk = clampK(now.k * zoom)
                                    val f = nk / now.k
                                    if (centroid != Offset.Unspecified) {
                                        cam = Cam(centroid.x - (centroid.x - now.x) * f + pan.x, centroid.y - (centroid.y - now.y) * f + pan.y, nk)
                                    }
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { p ->
                        val now = cam
                        val nk = clampK(now.k * 1.6f)
                        scope.launch { glide(Cam(p.x - (p.x - now.x) * (nk / now.k), p.y - (p.y - now.y) * (nk / now.k), nk)) }
                    })
                },
        ) {
            Box(
                Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                    .graphicsLayer { translationX = cam.x; translationY = cam.y; scaleX = cam.k; scaleY = cam.k; transformOrigin = TransformOrigin(0f, 0f) }
                    .requiredSize((layout.width + 40f).dp, (layout.height + 40f).dp),
            ) {
                val searching = q.isNotEmpty()
                // The lines first, under everything.
                Canvas(Modifier.requiredSize((layout.width + 40f).dp, (layout.height + 40f).dp).alpha(if (searching) 0.3f else 1f)) {
                    drawTree(root, layout, d) { tintColor.getValue(it) }
                }
                allNodes.forEach { n ->
                    val s = layout.spots[n.id] ?: return@forEach
                    val dim = when { searching -> if (n.id in hits) 1f else if (n.id in paths) 0.55f else 0.16f; selected != null -> if (parentOf[selected!!.id] == n.id) 1f else 0.4f; else -> 1f }
                    MapBox(n, s, n.id == "root", n.id in hits, Modifier.alpha(dim))
                }
                allGroups.forEach { g ->
                    val s = layout.spots[g.id] ?: return@forEach
                    val set = linkOf[g.id]
                    val partner = selected != null && selected!!.id != g.id && set != null && set == linkOf[selected!!.id]
                    val dim = when {
                        searching -> if (g.id in hits) 1f else 0.16f
                        selected != null -> if (selected!!.id == g.id || partner) 1f else 0.32f
                        else -> 1f
                    }
                    MapIcon(
                        g, s, if (showLinks) set else null,
                        ring = when { selected?.id == g.id -> c.primary; partner -> LINK_COLOURS[set!! % LINK_COLOURS.size]; searching && g.id in hits -> c.onSurface; else -> null },
                        modifier = Modifier.alpha(dim),
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (selected == null) before = cam
                        selected = g
                        focus(g.id)?.let { scope.launch { glide(it) } }
                    }
                }
            }
        }

        // ---- on top: the header, the search, the zoom ----
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MapButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { state.pop() }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(tree.project.name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val apps = root.children.count { it.id.startsWith("app:") }
                    val places = root.children.size - apps
                    Text("Map · $apps ${if (apps == 1) "app" else "apps"} · $places shared", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
                }
                if (linkOf.isNotEmpty()) MapButton(if (showLinks) Icons.Rounded.Link else Icons.Rounded.LinkOff, if (showLinks) "Hide link tags" else "Show link tags") { showLinks = !showLinks }
                Spacer(Modifier.width(8.dp))
                MapButton(Icons.Rounded.CenterFocusStrong, "Fit") { query = ""; scope.launch { glide(fitAll()) } }
            }
            Spacer(Modifier.height(10.dp))
            SearchField(query, "Find a key or variable", { query = it; if (it.isBlank()) scope.launch { glide(fitAll()) } }, Modifier)
        }
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = with(density) { barH.toDp() } + 16.dp)
                .clip(RoundedCornerShape(18.dp)).background(cardColor()).padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MapZoom(Icons.Rounded.Add, "Zoom in") { zoomBy(1.35f) }
            Text("${(cam.k * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
            MapZoom(Icons.Rounded.Remove, "Zoom out") { zoomBy(1 / 1.35f) }
        }
        // What the search found, or what the link tags mean.
        val pill = when {
            q.isNotEmpty() -> {
                val values = allGroups.filter { it.id in hits }.sumOf { g -> g.rows.count { norm(it.label).contains(q) } }
                if (hits.isEmpty()) "Nothing found" else "${hits.size} ${if (hits.size == 1) "place" else "places"}" + if (values > 0) " · $values ${if (values == 1) "value" else "values"}" else ""
            }
            showLinks && linkOf.isNotEmpty() -> "Same number, same value"
            else -> null
        }
        if (pill != null) Text(
            pill, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.onSurface,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = with(density) { barH.toDp() } + 20.dp)
                .clip(RoundedCornerShape(12.dp)).background(cardColor()).padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }

    // ---- a group's list ----
    selected?.let { g ->
        var find by remember(g.id) { mutableStateOf(if (q.isNotEmpty()) query.trim() else "") }
        val parent = allNodes.firstOrNull { it.id == parentOf[g.id] }
        KitSheet(
            g.title, g.tint, g.icon,
            onDismiss = { selected = null; before?.let { b -> scope.launch { glide(b) } }; before = null },
            subtitle = "${g.rows.size} in ${parent?.title ?: tree.project.name}",
        ) { close ->
            if (g.rows.size > 6) SearchField(find, "Find in ${g.rows.size}", { find = it }, Modifier.padding(bottom = 8.dp))
            val f = norm(find.trim())
            val shown = g.rows.filter { f.isEmpty() || norm(it.label).contains(f) }
            Group {
                shown.forEach { r ->
                    row {
                        val same = (r.itemId to r.name) in linkedRows
                        LinkRow(g.icon, g.tint, r.label, r.sub + if (same) " · same value elsewhere" else "") { close { r.open() } }
                    }
                }
            }
            if (shown.isEmpty()) Text("Nothing here matches", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        }
    }
}

/** Each group's link set number, and the (item, name) pairs whose value is somewhere else on the map too. */
private fun linkSets(links: List<LinkGroup>, groups: List<MapGroup>): Pair<Map<String, Int>, Set<Pair<String, String>>> {
    val owner = mutableMapOf<Pair<String, String>, String>()
    groups.forEach { g -> g.rows.forEach { r -> owner[r.itemId to r.name] = g.id } }
    val up = mutableMapOf<String, String>()
    fun find(x: String): String { var r = x; while (up[r] != null && up[r] != r) r = up[r]!!; return r }
    val rows = mutableSetOf<Pair<String, String>>()
    links.forEach { l ->
        val gs = l.places.mapNotNull { owner[it.itemId to it.name] }.distinct()
        if (gs.size < 2) return@forEach
        l.places.forEach { rows += it.itemId to it.name }
        gs.forEach { up.putIfAbsent(it, it) }
        gs.drop(1).forEach { up[find(it)] = find(gs[0]) }
    }
    val roots = mutableListOf<String>()
    val sets = up.keys.associateWith { k -> val r = find(k); if (r !in roots) roots += r; roots.indexOf(r) }
    return sets to rows
}

/** The tree's lines: the project down to its columns, each branch down its left, a rail over each row of icons. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTree(root: MapNode, l: MapLayout, d: Float, tc: (Tint) -> Color) {
    val w = 2f * d
    fun line(path: Path, color: Color, a: Float) = drawPath(path, color.copy(alpha = a), style = Stroke(w, cap = StrokeCap.Round))
    val r = l.spots[root.id] ?: return
    val rx = (r.x + r.w / 2) * d; val ry = (r.y + r.h) * d; val busY = ry + 26f * d
    val cols = root.children.mapNotNull { l.columnOf[it.id] }.distinct()
    if (cols.isNotEmpty()) {
        val xs = cols.map { (it * (COLW + CGAP) - 16f) * d } + rx
        line(Path().apply { moveTo(rx, ry); lineTo(rx, busY); moveTo(xs.min(), busY); lineTo(xs.max(), busY) }, tc(Tint.PROJECT), 0.6f)
        cols.forEach { col ->
            val inCol = root.children.filter { l.columnOf[it.id] == col }
            val x = (col * (COLW + CGAP) - 16f) * d
            val last = l.spots[inCol.last().id]!!
            line(Path().apply { moveTo(x, busY); lineTo(x, (last.y + last.h / 2) * d) }, tc(Tint.PROJECT), 0.35f)
            inCol.forEach { b -> val s = l.spots[b.id]!!; val y = (s.y + s.h / 2) * d; line(Path().apply { moveTo(x, y); lineTo(s.x * d, y) }, tc(b.tint), 0.6f) }
        }
    }
    fun walk(n: MapNode) {
        if (n.id != root.id) {
            val s = l.spots[n.id] ?: return
            val x = (s.x + 18f) * d; val y0 = (s.y + s.h) * d
            val ends = mutableListOf<Float>()
            l.rails[n.id].orEmpty().forEach { rail ->
                val ry = rail.y * d
                val lastX = (l.spots[rail.groups.last().id]!!.x + MAP_GW / 2) * d
                ends += ry
                line(Path().apply { moveTo(x, ry); lineTo(lastX, ry) }, tc(rail.groups.first().tint), 0.6f)
                rail.groups.forEach { g -> val gs = l.spots[g.id]!!; val gx = (gs.x + MAP_GW / 2) * d; line(Path().apply { moveTo(gx, ry); lineTo(gx, (gs.y + 2f) * d) }, tc(g.tint), 0.6f) }
            }
            n.children.forEach { c -> val cs = l.spots[c.id]!!; val y = (cs.y + cs.h / 2) * d; ends += y; line(Path().apply { moveTo(x, y); lineTo(cs.x * d, y) }, tc(c.tint), 0.6f) }
            if (ends.isNotEmpty()) line(Path().apply { moveTo(x, y0); lineTo(x, ends.max()) }, tc(n.tint), 0.45f)
        }
        n.children.forEach(::walk)
    }
    walk(root)
}

/** A box: the project, an app or a service. */
@Composable
private fun MapBox(n: MapNode, s: Spot, root: Boolean, hit: Boolean, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (root) 18.dp else 16.dp)
    Row(
        modifier.offset(s.x.dp, s.y.dp).size(s.w.dp, s.h.dp).clip(shape).background(cardColor())
            .then(if (hit) Modifier.border(3.dp, c.onSurface, shape) else Modifier)
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TintTile(n.icon, n.tint, if (root) 48.dp else 38.dp)
        Column(Modifier.padding(start = 10.dp)) {
            Text(n.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontSize = if (root) 16.sp else 13.sp), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(n.sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** An icon: one kind of thing, its count in a bubble, and its link tag when its value is elsewhere too. */
@Composable
private fun MapIcon(g: MapGroup, s: Spot, linkSet: Int?, ring: Color?, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.offset(s.x.dp, s.y.dp).width(MAP_GW.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(top = 8.dp).size(48.dp)) {
            val tile = RoundedCornerShape(16.dp)
            Box(
                Modifier.size(48.dp).clip(tile).background(g.tint.solid).then(if (ring != null) Modifier.border(3.dp, ring, tile) else Modifier),
                contentAlignment = Alignment.Center,
            ) { TileIcon(g.icon, Modifier.size(24.dp), Color.White) }
            // The count.
            Text(
                "${g.rows.size}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp),
                color = c.surface, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).offset(8.dp, (-8).dp).clip(CircleShape).background(c.onSurface)
                    .border(2.dp, c.surface, CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
            )
            if (linkSet != null) Row(
                Modifier.align(Alignment.BottomStart).offset((-8).dp, 8.dp).clip(CircleShape).background(LINK_COLOURS[linkSet % LINK_COLOURS.size])
                    .border(2.dp, c.surface, CircleShape).padding(start = 3.dp, end = 5.dp, top = 1.dp, bottom = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Link, null, Modifier.size(11.dp), tint = Color.White)
                Text("${linkSet + 1}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp), color = Color.White)
            }
        }
        Text(
            g.title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp, lineHeight = 12.sp),
            color = c.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun MapButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(cardColor()).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun MapZoom(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}
