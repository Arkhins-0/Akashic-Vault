package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.arkhins.akashic.keystore.DAY_MS
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.DeployStatus
import com.arkhins.akashic.sync.NeonProject
import com.arkhins.akashic.sync.UsageLog
import com.arkhins.akashic.sync.VercelDeployment
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.ChartPoint
import com.arkhins.akashic.ui.components.Tint
import com.arkhins.akashic.ui.components.UsageBar
import com.arkhins.akashic.ui.components.UsageBars
import com.arkhins.akashic.ui.components.UsageChart
import com.arkhins.akashic.ui.components.chartBytes
import com.arkhins.akashic.ui.components.chartCount
import com.arkhins.akashic.ui.components.chartDays
import kotlin.math.roundToInt

/** Whether a Neon plan name is the free one; unknown counts as free, the plan most keys are on. */
internal fun neonFree(plan: String?) = plan.isNullOrBlank() || plan.equals("free", true) || plan.startsWith("free_", true)

private fun hours(seconds: Double) = (seconds / 3600).let { if (it < 10) "${(it * 10).roundToInt() / 10.0} h" else "${it.roundToInt()} h" }

/**
 * The Neon page's usage: every project's storage and this month's compute side by side, against
 * the free plan's limits when on it, and the storage of them all day by day as Akashic saw it.
 */
@Composable
internal fun NeonUsage(state: AppState, projects: List<NeonProject>, free: Boolean) {
    val marks by state.usage.marks.collectAsState()
    if (projects.none { it.storageBytes > 0 || it.computeSeconds > 0 }) return
    LayerHeader(Icons.Rounded.DataUsage, DBT, "Usage", if (free) "Free plan" else null)
    // All projects' storage a day: only days with a figure for each project, so no day reads low for a gap.
    val total = remember(marks, projects) {
        val each = projects.map { p -> state.usage.series(UsageLog.neonStorage(p.id)).associate { it.day to it.value } }
        val days = each.flatMap { it.keys }.distinct().sorted().filter { d -> each.all { d in it } }
        days.map { d -> ChartPoint(d, each.sumOf { it.getValue(d) }) }
    }
    if (total.size > 1) UsageChart("Storage, all projects", DBT, total, ::chartBytes)
    UsageBars(
        "Storage", DBT,
        projects.sortedByDescending { it.storageBytes }.map { p -> UsageBar(p.name, p.storageBytes.toDouble(), chartBytes(p.storageBytes.toDouble()) + if (free) " of 1 GB" else "") },
        limit = if (free) FreeLimits.NEON_STORAGE.toDouble() else null,
    )
    UsageBars(
        "Compute this month", DBT,
        projects.sortedByDescending { it.computeSeconds }.map { p -> UsageBar(p.name, p.computeSeconds.toDouble(), hours(p.computeSeconds.toDouble()) + if (free) " of 100 h" else "") },
        limit = if (free) FreeLimits.NEON_COMPUTE_SECONDS.toDouble() else null,
    )
}

/** One Neon project's usage: where it stands against the free plan, and its storage and compute day by day. */
@Composable
internal fun NeonProjectUsage(state: AppState, p: NeonProject, free: Boolean) {
    val marks by state.usage.marks.collectAsState()
    if (p.storageBytes <= 0 && p.computeSeconds <= 0) return
    LayerHeader(Icons.Rounded.DataUsage, DBT, "Usage", if (free) "Free plan" else null)
    val storage = remember(marks, p.id) { state.usage.series(UsageLog.neonStorage(p.id)).map { ChartPoint(it.day, it.value) } }
    val compute = remember(marks, p.id) { state.usage.series(UsageLog.neonCompute(p.id)).map { ChartPoint(it.day, it.value) } }
    if (free) UsageBars(
        "This month", DBT,
        listOf(
            UsageBar("Storage", p.storageBytes.toDouble(), chartBytes(p.storageBytes.toDouble()) + " of 1 GB", FreeLimits.NEON_STORAGE.toDouble()),
            UsageBar("Compute", p.computeSeconds.toDouble(), hours(p.computeSeconds.toDouble()) + " of 100 h", FreeLimits.NEON_COMPUTE_SECONDS.toDouble()),
        ),
    )
    if (storage.size > 1) UsageChart("Storage", DBT, storage, ::chartBytes, limit = if (free) FreeLimits.NEON_STORAGE.toDouble() else null)
    if (compute.size > 1) UsageChart("Compute this month", DBT, compute, ::hours, limit = if (free) FreeLimits.NEON_COMPUTE_SECONDS.toDouble() else null)
}

/**
 * Deploys a day on a Vercel project, from the deployments listed. When the list was cut short
 * the chart starts at its oldest, so no day shows fewer deploys than it had.
 */
@Composable
internal fun DeployChart(deployments: List<VercelDeployment>, listed: Int, tint: Tint) {
    if (deployments.isEmpty()) return
    val points = remember(deployments) {
        val today = nowMillis()
        val oldest = deployments.minOf { it.createdAt }
        val from = if (deployments.size >= listed) maxOf(oldest, today - 13 * DAY_MS) else today - 13 * DAY_MS
        val byDay = deployments.groupBy { it.createdAt.floorDiv(DAY_MS) * DAY_MS }
        chartDays(from, today).map { d ->
            val those = byDay[d].orEmpty()
            val failed = those.count { it.status == DeployStatus.ERROR }
            ChartPoint(d, those.size.toDouble(), if (failed > 0) "$failed failed" else null)
        }
    }
    if (points.size < 2) return
    val sum = points.sumOf { it.value }.roundToInt()
    UsageChart(
        "Deploys a day", tint, points, { v -> v.roundToInt().let { if (it == 1) "1 deploy" else "$it deploys" } },
        bars = true, total = "$sum in ${points.size} days",
    )
}

/** A Supabase project's API requests a day over the last week. Nothing when Supabase won't say. */
@Composable
internal fun SupabaseRequests(counts: List<Pair<Long, Long>>?) {
    val points = remember(counts) {
        counts.orEmpty().groupBy { it.first.floorDiv(DAY_MS) * DAY_MS }.entries.sortedBy { it.key }.map { (d, l) -> ChartPoint(d, l.sumOf { it.second }.toDouble()) }
    }
    if (points.size < 2 || points.all { it.value <= 0.0 }) return
    LayerHeader(Icons.Rounded.BarChart, DBT, "Requests", "last 7 days")
    UsageChart(
        "API requests a day", DBT, points, { v -> chartCount(v) + if (v.roundToInt() == 1) " request" else " requests" },
        bars = true, total = chartCount(points.sumOf { it.value }) + " in ${points.size} days",
    )
}
