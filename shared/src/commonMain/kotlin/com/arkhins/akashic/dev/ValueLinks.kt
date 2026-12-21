package com.arkhins.akashic.dev

import com.arkhins.akashic.keystore.decodeBase64Loose
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.appName
import com.arkhins.akashic.vault.KeystoreItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** What kind of thing holds a value. */
enum class PlaceKind { SET, API_KEY, KEYSTORE }

/**
 * One place a value lives: a key in a set, an API key, or a keystore (its file, store password
 * or a key password). [name] is what it's called there.
 */
data class ValuePlace(
    val kind: PlaceKind, val itemId: String, val name: String,
    /** The project, repo or item it belongs to: "CTR", "owner/repo", "Release key". */
    val owner: String,
    /** Which part of it, with its service: "Vercel · Production", ".env · prod", "GitHub · Repository", "Keystore". */
    val spot: String,
    val projectId: String = "", val service: Service? = null, val updatedAt: Long = 0,
    /** For a set: its environment or kind of app ("android", "production"), to pick its picture. */
    val part: String = "",
) {
    val where: String get() = listOf(owner, spot).filter { it.isNotBlank() }.joinToString(" · ")
    /** Where it is, said from inside the project [fromProject]: the project is left out when it's the same one. */
    fun from(fromProject: String): String = if (fromProject.isNotBlank() && projectId == fromProject) spot else where
}

/** The same value in more than one place. [what] says what it is: "Keystore file", "Service account key", "Address", "Secret". */
data class LinkGroup(val id: String, val what: String, val places: List<ValuePlace>) {
    val names: List<String> get() = places.map { it.name }.distinctBy { it.uppercase() }
    /** Called by more than one name. */
    val renamed: Boolean get() = names.size > 1
    fun others(itemId: String, name: String) = places.filterNot { it.itemId == itemId && it.name == name }
}

/**
 * Finds values the vault holds in more than one place, however they're named and however
 * they're written: a keystore file as base64 in a set and as a keystore item, a service
 * account key as JSON text in one set and as base64 in another.
 */
object ValueLinks {
    private val json = Json { ignoreUnknownKeys = true }

    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    /** What [value] is, written one way, so different spellings of the same thing match. Null for values too short to mean much. */
    fun canonical(value: String): Pair<String, String>? {
        val v = value.trim()
        if (v.length < 8) return null
        jsonKey(v)?.let { return it }
        // Base64 of a file or of JSON: compare what it decodes to.
        if (v.length >= 40 && v.none { it == ' ' }) {
            val bytes = decodeBase64Loose(v)
            if (bytes != null && bytes.size >= 24) {
                val text = runCatching { bytes.decodeToString() }.getOrNull()
                if (text != null && text.trimStart().startsWith("{")) jsonKey(text.trim())?.let { return it }
                val kind = Inspect.value(v)?.kind
                if (kind != null && kind.startsWith("Keystore file")) return "bytes:" + kotlin.io.encoding.Base64.Default.encode(bytes) to "Keystore file"
            }
        }
        // A plain web address is no secret; one that carries a sign-in (user:password@host) is.
        val address = (v.startsWith("https://") || v.startsWith("http://")) && '@' !in v.substringAfter("://").substringBefore('/')
        return "text:$v" to if (address) "Address" else "Secret"
    }

    private fun jsonKey(v: String): Pair<String, String>? {
        if (!v.startsWith("{")) return null
        val o = runCatching { json.parseToJsonElement(v) as? JsonObject }.getOrNull() ?: return null
        val type = (o["type"] as? JsonPrimitive)?.contentOrNull
        val what = when {
            type == "service_account" -> "Service account key"
            o["project_info"] != null -> "google-services.json"
            else -> "JSON"
        }
        return "json:" + o.toString() to what
    }

    fun setPlace(set: EnvFile, key: String): ValuePlace {
        val service = if (set.serviceKind == Service.GITHUB) "GitHub" else set.serviceShort
        // Two .env files of one project are told apart by their app and their environment; one with none says so.
        val scope = set.scopeName().ifBlank { if (set.serviceKind == Service.ENV) "no environment" else "" }
        return ValuePlace(PlaceKind.SET, set.id, key, set.project, listOf(set.appName(), service, scope).filter { it.isNotBlank() }.distinct().joinToString(" · "),
            set.projectId, set.serviceKind, set.updatedAt, set.environment)
    }

    /** Every value the vault holds, by what it is ([canonical]): what kind of thing, and each place it lives. */
    private fun places(sets: List<EnvFile>, apiKeys: List<ApiKeyItem>, keystores: List<KeystoreItem>): Map<String, Pair<String, List<ValuePlace>>> {
        val found = mutableMapOf<String, Pair<String, MutableList<ValuePlace>>>()
        fun add(value: String, place: ValuePlace) {
            val (key, what) = canonical(value) ?: return
            val slot = found.getOrPut(key) { what to mutableListOf() }
            if (slot.second.none { it.itemId == place.itemId && it.name == place.name }) slot.second += place
        }
        sets.forEach { s ->
            s.entries.filter { it.value.isNotBlank() && !it.gone && (it.secret || it.value.length >= 20) }.forEach { add(it.value, setPlace(s, it.key)) }
        }
        apiKeys.forEach { a ->
            val spot = listOf(a.service, a.kindLabel).filter { it.isNotBlank() }.joinToString(" · ")
            if (a.key.isNotBlank()) add(a.key, ValuePlace(PlaceKind.API_KEY, a.id, a.title, a.title, spot, a.projectId, updatedAt = a.updatedAt))
            if (a.secret.isNotBlank()) add(a.secret, ValuePlace(PlaceKind.API_KEY, a.id, a.title + " secret", a.title, spot, a.projectId, updatedAt = a.updatedAt))
        }
        keystores.forEach { k ->
            add(k.file, ValuePlace(PlaceKind.KEYSTORE, k.id, k.fileName.ifBlank { k.name }, k.name, "Keystore file", k.projectId, updatedAt = k.updatedAt))
            add(k.storePassword, ValuePlace(PlaceKind.KEYSTORE, k.id, "Store password", k.name, "Keystore", k.projectId, updatedAt = k.updatedAt))
            k.aliases.filter { it.keyPassword.isNotBlank() && it.keyPassword != k.storePassword }.forEach { a ->
                add(a.keyPassword, ValuePlace(PlaceKind.KEYSTORE, k.id, "${a.alias} key password", k.name, "Keystore", k.projectId, updatedAt = k.updatedAt))
            }
        }
        return found
    }

    /** Where each value lives, by what it is ([canonical]): to ask "is this value saved already, and as what?". */
    fun index(sets: List<EnvFile>, apiKeys: List<ApiKeyItem> = emptyList(), keystores: List<KeystoreItem> = emptyList()): Map<String, List<ValuePlace>> =
        places(sets, apiKeys, keystores).mapValues { it.value.second }

    /** Every value found in two or more places. A Vercel value shared between environments of one set counts once. */
    fun groups(sets: List<EnvFile>, apiKeys: List<ApiKeyItem>, keystores: List<KeystoreItem>): List<LinkGroup> =
        places(sets, apiKeys, keystores).filterValues { it.second.size > 1 }.map { (key, v) -> LinkGroup(key.hashCode().toString(16), v.first, v.second.toList()) }
            .sortedWith(compareByDescending<LinkGroup> { it.renamed }.thenByDescending { it.places.size })

    /** For one set: each key's group, when its value lives somewhere else too. */
    fun forSet(set: EnvFile, groups: List<LinkGroup>): Map<String, LinkGroup> =
        groups.flatMap { g -> g.places.filter { it.kind == PlaceKind.SET && it.itemId == set.id }.map { it.name to g } }.toMap()

    /**
     * The tag on a value: where else it is, said from inside its project ("Also in Vercel ·
     * Production as STRIPE_KEY"), and how many other names it has.
     */
    fun tag(key: String, group: LinkGroup, setId: String, projectId: String = ""): String {
        val others = group.others(setId, key)
        val spots = others.map { it.from(projectId) }.distinct()
        val renamed = others.map { it.name }.filterNot { it.equals(key, true) }.distinctBy { it.uppercase() }
        val list = spots.take(2).joinToString(", ") + if (spots.size > 2) " +${spots.size - 2}" else ""
        return "Also in $list" + when {
            renamed.size == 1 -> " as ${renamed[0]}"
            renamed.size > 1 -> " · ${renamed.size} other names"
            else -> ""
        }
    }

    /** Places that read the same ([ValuePlace.where]): two sets saved for one place. */
    fun repeated(places: List<ValuePlace>): Set<String> =
        places.groupBy { it.where }.filterValues { l -> l.map { it.itemId }.distinct().size > 1 }.keys
}
