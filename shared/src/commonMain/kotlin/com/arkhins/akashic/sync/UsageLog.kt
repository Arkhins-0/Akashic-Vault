package com.arkhins.akashic.sync

import com.arkhins.akashic.keystore.DAY_MS
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** One day's figure: the day as midnight millis (UTC) and the amount seen that day. */
@Serializable
data class UsageMark(val day: Long, val value: Double)

/**
 * What a service's usage was day by day, as Akashic saw it: Neon's free plan has no history to
 * ask for, so each look at a project's storage and compute is kept here, one figure a day, for
 * [KEEP_DAYS]. On this device only, sealed with the vault like its other local secrets.
 */
class UsageLog(private val vault: Vault) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), ListSerializer(UsageMark.serializer()))
    private val _marks = MutableStateFlow<Map<String, List<UsageMark>>?>(null)
    val marks: StateFlow<Map<String, List<UsageMark>>?> = _marks.asStateFlow()

    private fun all(): Map<String, List<UsageMark>> = _marks.value ?: (
        vault.readLocalSecret(FILE)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: emptyMap()
        ).also { _marks.value = it }

    /** The figures kept under [key], oldest first. */
    fun series(key: String): List<UsageMark> = runCatching { all()[key].orEmpty() }.getOrDefault(emptyList())

    /** Keeps [values] as today's figures, each under its key, replacing what today had. */
    fun record(values: Map<String, Double>, now: Long = nowMillis()) {
        if (values.isEmpty()) return
        runCatching {
            val today = now.floorDiv(DAY_MS) * DAY_MS
            val oldest = today - KEEP_DAYS * DAY_MS
            val next = all().toMutableMap()
            values.forEach { (key, v) ->
                next[key] = (next[key].orEmpty().filter { it.day != today && it.day > oldest } + UsageMark(today, v)).sortedBy { it.day }
            }
            _marks.value = next
            vault.writeLocalSecret(FILE, json.encodeToString(serializer, next))
        }
    }

    /** Lets go of what was read, when the vault locks. */
    fun forget() { _marks.value = null }

    companion object {
        const val FILE = "usage-log.json"
        const val KEEP_DAYS = 90L
        fun neonStorage(id: String) = "neon:$id:storage"
        fun neonCompute(id: String) = "neon:$id:compute"

        /** Today's figures of Neon's [projects], ready for [record]. */
        fun neon(projects: List<NeonProject>): Map<String, Double> = projects.flatMap { p ->
            listOf(neonStorage(p.id) to p.storageBytes.toDouble(), neonCompute(p.id) to p.computeSeconds.toDouble())
        }.toMap()
    }
}
