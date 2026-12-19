package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.nowMillis
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/** Where the sealed parts of a big file are kept. Each part is already encrypted: the store never sees inside. */
interface PartStore {
    /** What it is called on screen: "Google Drive", "Cloudflare R2", "Akashic cloud". */
    val title: String
    suspend fun put(file: String, n: Int, bytes: ByteArray)
    suspend fun get(file: String, n: Int): ByteArray
    /** Removes every part of each of [files]. */
    suspend fun drop(files: Collection<String>)
    /** What Akashic keeps there: bytes and files (parts counted as one file each). */
    suspend fun usage(): CloudUsage
}

/** The kinds of place a zip can go. [id] is what a [com.arkhins.akashic.vault.SourceZip] remembers. */
enum class StoreKind(val id: String, val title: String) {
    DRIVE("drive", "Google Drive"),
    S3("s3", "Your S3 bucket"),
    AKASHIC("", "Akashic cloud");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: AKASHIC
    }
}

/**
 * Your own S3-compatible bucket: AWS S3, Cloudflare R2, Backblaze B2, Wasabi, MinIO. [endpoint] is
 * the host ("s3.eu-west-1.amazonaws.com", "<account>.r2.cloudflarestorage.com"); requests go
 * path-style to /[bucket]/akashic/…
 */
@Serializable
data class S3Place(
    val endpoint: String = "",
    val region: String = "auto",
    val bucket: String = "",
    val keyId: String = "",
    val secret: String = "",
) {
    val ready: Boolean get() = endpoint.isNotBlank() && bucket.isNotBlank() && keyId.isNotBlank() && secret.isNotBlank()

    /** What the row shows: "R2 · my-bucket". */
    val label: String get() = when {
        "r2.cloudflarestorage.com" in endpoint -> "R2"
        "backblazeb2.com" in endpoint -> "B2"
        "wasabisys.com" in endpoint -> "Wasabi"
        "amazonaws.com" in endpoint -> "S3"
        else -> endpoint.substringBefore('.')
    } + " · " + bucket

    companion object {
        /** The host of an endpoint typed with or without https:// and a trailing slash. */
        fun host(typed: String) = typed.trim().removePrefix("https://").removePrefix("http://").trimEnd('/').substringBefore('/')
    }
}

/** The parts in the S3 bucket of [place], signed with its key. */
class S3Store(private val http: Http, private val place: S3Place) : PartStore {
    override val title = place.label

    private fun path(key: String) = "/" + place.bucket + "/" + key.split('/').joinToString("/") { AwsSign.enc(it) }

    private suspend fun call(method: String, key: String, query: List<Pair<String, String>> = emptyList(), body: ByteArray? = null): BytesReply {
        val host = place.endpoint
        val p = path(key)
        val q = AwsSign.query(query)
        val date = AwsSign.amzDate(nowMillis())
        val hash = AwsSign.hex(AwsSign.sha256(body ?: ByteArray(0)))
        val signed = AwsSign.headers(AwsKey(place.keyId, place.secret, ""), method, host, p, q, "", place.region.ifBlank { "auto" }, "s3", date, bodyHash = hash)
        val url = "https://$host$p" + if (q.isNotEmpty()) "?$q" else ""
        val res = try {
            http.fetch(method, url, body, signed + ("Content-Type" to "application/octet-stream"))
        } catch (e: Exception) {
            throw CloudException(requestFailed(place.label, e))
        }
        return res
    }

    private fun fail(res: BytesReply): CloudException {
        val code = Regex("<Code>([^<]+)</Code>").find(res.text)?.groupValues?.get(1)
        val said = Regex("<Message>([^<]+)</Message>").find(res.text)?.groupValues?.get(1)
        return CloudException(httpFail(place.label, res.status, listOfNotNull(code, said).joinToString(": ").ifBlank { null }, when (res.status) {
            403 -> "The key can't write to ${place.bucket}"
            404 -> "No bucket called ${place.bucket} there"
            else -> null
        }))
    }

    override suspend fun put(file: String, n: Int, bytes: ByteArray) {
        val res = call("PUT", "akashic/$file/$n", body = bytes)
        if (res.status !in 200..299) throw fail(res)
    }

    override suspend fun get(file: String, n: Int): ByteArray {
        val res = call("GET", "akashic/$file/$n")
        if (res.status == 404) throw CloudException("This zip isn't in ${place.label} any more.")
        if (res.status !in 200..299) throw fail(res)
        return res.bytes
    }

    /** The keys under [prefix] and their sizes, every page of them. */
    private suspend fun list(prefix: String): List<Pair<String, Long>> {
        val out = ArrayList<Pair<String, Long>>()
        var token: String? = null
        do {
            val q = listOf("list-type" to "2", "prefix" to prefix) + listOfNotNull(token?.let { "continuation-token" to it })
            val res = call("GET", "", q.sortedBy { it.first })
            if (res.status !in 200..299) throw fail(res)
            val xml = res.text
            Regex("<Contents>(.*?)</Contents>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
                val k = Regex("<Key>([^<]+)</Key>").find(m.value)?.groupValues?.get(1) ?: return@forEach
                val size = Regex("<Size>(\\d+)</Size>").find(m.value)?.groupValues?.get(1)?.toLongOrNull() ?: 0
                out += k to size
            }
            token = if ("<IsTruncated>true</IsTruncated>" in xml) Regex("<NextContinuationToken>([^<]+)</NextContinuationToken>").find(xml)?.groupValues?.get(1) else null
        } while (token != null)
        return out
    }

    override suspend fun drop(files: Collection<String>) {
        files.forEach { f ->
            list("akashic/$f/").forEach { (k, _) ->
                val res = call("DELETE", k)
                if (res.status !in 200..299 && res.status != 404) throw fail(res)
            }
        }
    }

    override suspend fun usage(): CloudUsage {
        val all = list("akashic/")
        return CloudUsage(all.sumOf { it.second }, all.map { it.first.substringAfter("akashic/").substringBefore('/') }.distinct().size)
    }

    /** Writes, reads and removes one small part, so a wrong key or bucket shows before a real zip goes up. */
    suspend fun check() {
        val probe = "akashic/check/" + nowMillis()
        val put = call("PUT", probe, body = "akashic".encodeToByteArray())
        if (put.status !in 200..299) throw fail(put)
        val got = call("GET", probe)
        if (got.status !in 200..299) throw fail(got)
        call("DELETE", probe)
    }
}

/**
 * The parts in the hidden app folder of your Google Drive: only Akashic sees them, and they count
 * against your Drive's space. Drive shows the folder's size under Settings › Manage apps.
 */
class DriveStore(private val http: Http, private val token: suspend () -> String) : PartStore {
    override val title = "Google Drive"
    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun auth() = mapOf("Authorization" to "Bearer ${token()}")

    private fun fail(status: Int, body: String): CloudException {
        val said = runCatching {
            (json.parseToJsonElement(body).jsonObject["error"] as? JsonObject)?.get("message")?.let { (it as? JsonPrimitive)?.contentOrNull }
        }.getOrNull()
        return CloudException(httpFail("Google Drive", status, said, when (status) {
            401 -> "Google's sign-in expired. Try again"
            403 -> if (said?.contains("quota", true) == true || said?.contains("storage", true) == true) "Your Google Drive is full" else "Drive refused it"
            else -> null
        }))
    }

    /** The Drive files whose names match [q], with their sizes, every page. */
    private suspend fun list(q: String): List<Triple<String, String, Long>> {
        val out = ArrayList<Triple<String, String, Long>>()
        var page: String? = null
        do {
            val url = "$API/files?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name,size)&q=" + AwsSign.enc(q) +
                (page?.let { "&pageToken=" + AwsSign.enc(it) } ?: "")
            val res = try { http.request("GET", url, headers = auth()) } catch (e: Exception) { throw CloudException(requestFailed("Google Drive", e)) }
            if (res.status !in 200..299) throw fail(res.status, res.body)
            val o = json.parseToJsonElement(res.body).jsonObject
            (o["files"] as? JsonArray).orEmpty().forEach { f ->
                val m = f.jsonObject
                out += Triple(
                    (m["id"] as? JsonPrimitive)?.contentOrNull ?: return@forEach,
                    (m["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    (m["size"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: (m["size"] as? JsonPrimitive)?.longOrNull ?: 0,
                )
            }
            page = (o["nextPageToken"] as? JsonPrimitive)?.contentOrNull
        } while (page != null)
        return out
    }

    override suspend fun put(file: String, n: Int, bytes: ByteArray) {
        val boundary = "akashic" + nowMillis()
        val meta = """{"name":"$file.$n","parents":["appDataFolder"]}"""
        val body = ("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n").encodeToByteArray() +
            bytes + "\r\n--$boundary--\r\n".encodeToByteArray()
        val res = try {
            http.fetch("POST", "$UPLOAD/files?uploadType=multipart&fields=id", body, auth() + ("Content-Type" to "multipart/related; boundary=$boundary"))
        } catch (e: Exception) { throw CloudException(requestFailed("Google Drive", e)) }
        if (res.status !in 200..299) throw fail(res.status, res.text)
    }

    override suspend fun get(file: String, n: Int): ByteArray {
        val id = list("name = '$file.$n'").firstOrNull()?.first ?: throw CloudException("This zip isn't in your Google Drive any more.")
        val res = try { http.fetch("GET", "$API/files/$id?alt=media", null, auth()) } catch (e: Exception) { throw CloudException(requestFailed("Google Drive", e)) }
        if (res.status !in 200..299) throw fail(res.status, res.text)
        return res.bytes
    }

    override suspend fun drop(files: Collection<String>) {
        files.forEach { f ->
            list("name contains '$f.'").filter { it.second.substringBeforeLast('.') == f }.forEach { (id, _, _) ->
                val res = try { http.request("DELETE", "$API/files/$id", headers = auth()) } catch (e: Exception) { throw CloudException(requestFailed("Google Drive", e)) }
                if (res.status !in 200..299 && res.status != 404) throw fail(res.status, res.body)
            }
        }
    }

    override suspend fun usage(): CloudUsage {
        val all = list("trashed = false")
        return CloudUsage(all.sumOf { it.third }, all.map { it.second.substringBeforeLast('.') }.distinct().size)
    }

    companion object {
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        /** Only Akashic's own hidden folder: nothing else in the Drive can be seen. */
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}
