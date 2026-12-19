package com.arkhins.akashic.ui.screens

import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.sync.NeonProject
import com.arkhins.akashic.sync.SupabaseHealth
import com.arkhins.akashic.sync.SupabaseProject
import com.arkhins.akashic.ui.AlertKind
import com.arkhins.akashic.ui.AppState

/** What a free plan allows, and what's worth a word before it runs out. */
internal object FreeLimits {
    /** Neon's Free plan: storage and compute for each project, a month. */
    const val NEON_STORAGE = 1_000_000_000L
    const val NEON_COMPUTE_SECONDS = 100L * 3600
    /** Said once a project has used this much of either. */
    const val NEAR = 0.8

    /** What is close to Neon's free limits in [p], in words: "Storage 0.9 of 1 GB", or null when nothing is. */
    fun neon(p: NeonProject): String? {
        val parts = buildList {
            if (p.storageBytes >= NEON_STORAGE * NEAR) add("Storage ${gb(p.storageBytes)} of ${gb(NEON_STORAGE)}")
            if (p.computeSeconds >= NEON_COMPUTE_SECONDS * NEAR) add("Compute ${p.computeSeconds / 3600} of ${NEON_COMPUTE_SECONDS / 3600} hours")
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /** Over a free limit: writes or the compute stop until it resets or space is freed. */
    fun neonOver(p: NeonProject) = p.storageBytes >= NEON_STORAGE || p.computeSeconds >= NEON_COMPUTE_SECONDS

    fun supabase(p: SupabaseProject): Pair<String, String>? = when (p.health) {
        SupabaseHealth.PAUSED -> "${p.name.ifBlank { p.ref }} is paused on Supabase" to "Free projects pause after a quiet week. Restore it on Supabase"
        SupabaseHealth.UNHEALTHY -> "${p.name.ifBlank { p.ref }} isn't healthy on Supabase" to "Supabase says ${p.status.lowercase().replace('_', ' ')}"
        else -> null
    }

    private fun gb(bytes: Long): String {
        val tenths = (bytes * 10 + 500_000_000) / 1_000_000_000
        return if (tenths % 10 == 0L) "${tenths / 10} GB" else "${tenths / 10}.${tenths % 10} GB"
    }
}

/**
 * Looks at the projects of the Neon and Supabase accounts signed in to, and says when a free
 * project nears its limits or was paused. Run on the same round as the token lists.
 */
class LimitWatch(private val state: AppState, private val every: Long = 60 * 60_000L) {
    private var at = 0L
    private var running = false

    suspend fun check(force: Boolean = false) {
        if (running || (!force && nowMillis() - at < every)) return
        running = true
        try {
            at = nowMillis()
            runCatching { neon() }
            runCatching { supabase() }
        } finally { running = false }
    }

    private suspend fun neon() {
        state.neon.load()
        val c = state.neon.client ?: return
        val t = state.neon.token() ?: return
        val projects = c.projects(t, state.neon.orgId())
        state.usage.record(com.arkhins.akashic.sync.UsageLog.neon(projects))
        // Only a free plan has these limits; a paid one is billed for more instead.
        if (!neonFree(c.plan(t))) return
        for (p in projects) {
            val near = FreeLimits.neon(p) ?: continue
            state.alert(
                AlertKind.FREE_LIMIT,
                if (FreeLimits.neonOver(p)) "${p.name} is at Neon's free limit" else "${p.name} is near Neon's free limit",
                near, "neon:${p.id}:${p.name}",
            )
        }
    }

    private suspend fun supabase() {
        state.supabase.load()
        val c = state.supabase.client ?: return
        val t = state.supabase.token() ?: return
        for (p in c.projects(t)) {
            val (title, text) = FreeLimits.supabase(p) ?: continue
            state.alert(AlertKind.FREE_LIMIT, title, text, "supabase:${p.ref}:${p.name}")
        }
    }
}
