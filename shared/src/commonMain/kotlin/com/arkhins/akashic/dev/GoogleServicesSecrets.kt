package com.arkhins.akashic.dev

import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * A google-services.json kept as a CI secret (GOOGLE_SERVICES_JSON, GOOGLE_SERVICES_JSON_BASE64…):
 * the names made for it that hold nothing yet, and the saved Firebase sets that can fill them.
 */
object GoogleServicesSecrets {
    private val name = Regex("GOOGLE_?SERVICES?(_?JSON)?(_?(FILE|BASE_?64|B64|ENCODED|CONTENT))*$")
    private val encoded = Regex("(BASE_?64|B64|ENCODED)(_|$)")

    /** The names made for the file that are still empty. */
    fun slots(entries: List<EnvEntry>): List<String> =
        entries.filter { it.value.isBlank() && name.containsMatchIn(it.key.uppercase()) }.map { it.key }

    /** Whether [key] asks for the file as base64, by its name. */
    fun wantsBase64(key: String): Boolean = encoded.containsMatchIn(key.uppercase())

    /** The sets that keep a whole google-services.json, or have the values to make one; those of [projectId] first. */
    fun sources(sets: List<EnvFile>, projectId: String): List<EnvFile> =
        sets.filter { FirebaseConfig.androidFile(it) != null }
            .sortedBy { if (projectId.isNotEmpty() && it.projectId == projectId) 0 else 1 }

    /** [entries] with [key] holding [from]'s file: as it is, or as base64 when the name asks for that. */
    @OptIn(ExperimentalEncodingApi::class)
    fun fill(entries: List<EnvEntry>, key: String, from: EnvFile): List<EnvEntry> {
        val text = FirebaseConfig.androidFile(from).orEmpty().trim()
        val value = if (wantsBase64(key)) Base64.Default.encode(text.encodeToByteArray()) else text
        return entries.map { if (it.key == key) it.copy(value = value) else it }
    }
}
