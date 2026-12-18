package com.arkhins.akashic.sync

import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.platform.nowMillis
import com.arkhins.akashic.vault.Attachment
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.Contacts
import com.arkhins.akashic.vault.Labeled
import com.arkhins.akashic.vault.Phones
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class GoogleContactsException(val status: Int, message: String) : Exception(message)

/** One person as Google has them: as a vault contact, gone or not, and their photo's address when it's their own. */
internal class GPerson(val contact: ContactItem, val deleted: Boolean = false, val photoUrl: String? = null)

/**
 * Google's People API shape of a contact, both ways. Only what the vault keeps is written, so
 * anything else Google holds for them (chat handles, custom fields) stays as it is.
 */
internal object GooglePeople {
    const val FIELDS = "names,nicknames,phoneNumbers,emailAddresses,addresses,organizations,birthdays,events,relations,urls,biographies,memberships,photos,metadata"
    const val UPDATE_FIELDS = "names,nicknames,phoneNumbers,emailAddresses,addresses,organizations,birthdays,events,relations,urls,biographies,memberships"
    const val MY_CONTACTS = "contactGroups/myContacts"
    const val STARRED = "contactGroups/starred"

    /** Google's own words for kinds; anything else goes as typed and shows as typed. */
    private val KINDS = listOf(
        "home", "work", "mobile", "main", "other", "homeFax", "workFax", "otherFax", "pager", "workMobile", "workPager", "googleVoice",
        "homePage", "blog", "profile", "anniversary", "spouse", "child", "mother", "father", "parent", "brother", "sister", "friend",
        "relative", "domesticPartner", "manager", "assistant", "referredBy", "partner",
    ).associateBy { it.lowercase() }

    fun kind(type: String): String = type.trim().let { t -> KINDS[t.lowercase().filter { it.isLetter() }] ?: t }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.obj(k: String) = this[k] as? JsonObject
    private fun JsonObject.list(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.flag(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull == true

    /** The primary entry of a list, else the first. */
    private fun JsonObject.main(k: String) = list(k).let { l -> l.firstOrNull { it.obj("metadata")?.flag("primary") == true } ?: l.firstOrNull() }

    private fun typeOf(o: JsonObject) = o.str("formattedType") ?: o.str("type")?.replaceFirstChar { it.uppercase() }.orEmpty()

    private fun dateOf(o: JsonObject?, type: String = ""): ContactDate? {
        val d = o ?: return null
        return ContactDate(d.int("month"), d.int("day"), d.int("year"), type).takeIf { it.valid }
    }

    /** A person from Google, with [groups] naming the labels by their resource names. */
    fun read(o: JsonObject, groups: Map<String, String>, country: String): GPerson {
        val meta = o.obj("metadata")
        val n = o.main("names")
        val org = o.main("organizations")
        val members = o.list("memberships").mapNotNull { it.obj("contactGroupMembership")?.str("contactGroupResourceName") }
        val c = ContactItem(
            prefix = n?.str("honorificPrefix").orEmpty(),
            first = n?.str("givenName") ?: n?.takeIf { it.str("familyName") == null }?.let { it.str("unstructuredName") ?: it.str("displayName") }.orEmpty(),
            middle = n?.str("middleName").orEmpty(),
            last = n?.str("familyName").orEmpty(),
            suffix = n?.str("honorificSuffix").orEmpty(),
            nickname = o.list("nicknames").firstNotNullOfOrNull { it.str("value") }.orEmpty(),
            phoneticFirst = n?.str("phoneticGivenName").orEmpty(),
            phoneticLast = n?.str("phoneticFamilyName").orEmpty(),
            phones = o.list("phoneNumbers").mapNotNull { p ->
                val v = p.str("canonicalForm") ?: p.str("value")?.let { Phones.normalize(it, country) } ?: return@mapNotNull null
                Labeled(v, typeOf(p))
            }.distinctBy { Phones.key(it.value) },
            emails = o.list("emailAddresses").mapNotNull { e -> e.str("value")?.let { Labeled(it.trim(), typeOf(e)) } },
            addresses = o.list("addresses").mapNotNull { a -> (a.str("formattedValue") ?: a.str("streetAddress"))?.let { Labeled(it.trim(), typeOf(a)) } },
            company = org?.str("name").orEmpty(),
            department = org?.str("department").orEmpty(),
            jobTitle = org?.str("title").orEmpty(),
            birthday = o.list("birthdays").firstNotNullOfOrNull { dateOf(it.obj("date")) },
            events = o.list("events").mapNotNull { e -> dateOf(e.obj("date"), typeOf(e).ifBlank { "Other" }) },
            relations = o.list("relations").mapNotNull { r -> r.str("person")?.let { Labeled(it, typeOf(r)) } },
            websites = o.list("urls").mapNotNull { u -> u.str("value")?.let { Labeled(it, typeOf(u)) } },
            labels = members.mapNotNull { groups[it] },
            notes = o.list("biographies").firstNotNullOfOrNull { it.str("value") }.orEmpty(),
            starred = STARRED in members,
            googleId = o.str("resourceName").orEmpty(),
            googleEtag = o.str("etag").orEmpty(),
        )
        val photo = o.list("photos").firstOrNull { !it.flag("default") }?.str("url")
        return GPerson(c, meta?.flag("deleted") == true, photo)
    }

    /** The fields Google gets for [c]: labels by [groups] (their names in lower case to resource names). */
    fun write(c: ContactItem, groups: Map<String, String>, etag: Boolean = true): JsonObject = buildJsonObject {
        if (etag && c.googleEtag.isNotBlank()) put("etag", c.googleEtag)
        fun arr(k: String, items: List<JsonObject>) = put(k, JsonArray(items))
        fun obj(vararg pairs: Pair<String, Any?>) = buildJsonObject {
            pairs.forEach { (k, v) -> when (v) { is String -> if (v.isNotBlank()) put(k, v); is JsonElement -> put(k, v); is Int -> put(k, v) } }
        }
        fun date(d: ContactDate) = obj("year" to d.year.takeIf { it > 0 }, "month" to d.month, "day" to d.day)
        val hasName = listOf(c.prefix, c.first, c.middle, c.last, c.suffix, c.phoneticFirst, c.phoneticLast).any { it.isNotBlank() }
        arr("names", if (hasName) listOf(obj(
            "honorificPrefix" to c.prefix, "givenName" to c.first, "middleName" to c.middle, "familyName" to c.last,
            "honorificSuffix" to c.suffix, "phoneticGivenName" to c.phoneticFirst, "phoneticFamilyName" to c.phoneticLast,
        )) else emptyList())
        arr("nicknames", listOfNotNull(c.nickname.takeIf { it.isNotBlank() }?.let { obj("value" to it) }))
        arr("phoneNumbers", c.phones.map { obj("value" to it.value, "type" to kind(it.type)) })
        arr("emailAddresses", c.emails.map { obj("value" to it.value, "type" to kind(it.type)) })
        arr("addresses", c.addresses.map { obj("formattedValue" to it.value, "streetAddress" to it.value, "type" to kind(it.type)) })
        arr("organizations", if (listOf(c.company, c.department, c.jobTitle).any { it.isNotBlank() }) listOf(obj("name" to c.company, "department" to c.department, "title" to c.jobTitle)) else emptyList())
        arr("birthdays", listOfNotNull(c.birthday?.takeIf { it.valid }?.let { obj("date" to date(it)) }))
        arr("events", c.events.filter { it.valid }.map { obj("date" to date(it), "type" to kind(it.type)) })
        arr("relations", c.relations.map { obj("person" to it.value, "type" to kind(it.type)) })
        arr("urls", c.websites.map { obj("value" to it.value, "type" to kind(it.type)) })
        arr("biographies", listOfNotNull(c.notes.takeIf { it.isNotBlank() }?.let { obj("value" to it, "contentType" to "TEXT_PLAIN") }))
        val member = { g: String -> obj("contactGroupMembership" to obj("contactGroupResourceName" to g)) }
        arr("memberships", (listOf(MY_CONTACTS) + (if (c.starred) listOf(STARRED) else emptyList()) + c.labels.mapNotNull { groups[it.lowercase()] }).distinct().map(member))
    }

    /** What's said about a person, without the vault's and Google's bookkeeping: equal means nothing to send. */
    fun same(a: ContactItem, b: ContactItem): Boolean {
        fun bare(c: ContactItem) = c.copy(id = "", createdAt = 0, updatedAt = 0, photo = null, googleId = "", googleEtag = "", googleSynced = 0,
            phones = c.phones.map { it.copy(value = Phones.key(it.value), type = kind(it.type).lowercase()) },
            emails = c.emails.map { it.copy(value = it.value.lowercase(), type = kind(it.type).lowercase()) },
            addresses = c.addresses.map { it.copy(type = kind(it.type).lowercase()) },
            events = c.events.map { it.copy(type = kind(it.type).lowercase()) },
            relations = c.relations.map { it.copy(type = kind(it.type).lowercase()) },
            websites = c.websites.map { it.copy(type = kind(it.type).lowercase()) },
            labels = c.labels.map { it.lowercase() }.sorted())
        return bare(a) == bare(b)
    }
}

/**
 * What one sync does, worked out from the vault's contacts and what Google sent: what to keep
 * here, take away here, and send to Google. Nothing is lost: a person changed on both sides keeps
 * this side's words, filled in from Google's.
 */
internal class ContactsPlan(
    /** Contacts to write into the vault (new ones have a blank id). */
    val keep: List<ContactItem>,
    /** Vault ids of people deleted in Google and not changed here since. */
    val remove: List<String>,
    /** In the vault and not yet in Google. */
    val create: List<ContactItem>,
    /** In both, changed here. */
    val update: List<ContactItem>,
    /** Vault ids whose photo comes from Google, and its address. */
    val photosIn: List<Pair<String, String>>,
    /** Vault ids whose photo goes to Google. */
    val photosOut: List<String>,
    val matched: Int,
)

internal fun planContacts(local: List<ContactItem>, remote: List<GPerson>, full: Boolean, now: Long): ContactsPlan {
    val byGoogle = local.filter { it.googleId.isNotBlank() }.associateBy { it.googleId }
    val out = local.associateBy { it.id }.toMutableMap()
    val fresh = mutableListOf<ContactItem>()
    val remove = mutableListOf<String>()
    val dirty = mutableSetOf<String>()
    val photosIn = mutableListOf<Pair<String, String>>()
    val photosOut = mutableSetOf<String>()
    val seen = mutableSetOf<String>()
    var matched = 0

    fun goneThere(mine: ContactItem) {
        // Changed here since: it goes back to Google as new. Else it goes here too.
        if (mine.updatedAt > mine.googleSynced) out[mine.id] = mine.copy(googleId = "", googleEtag = "") else { remove += mine.id; out.remove(mine.id) }
    }

    for (r in remote) {
        val g = r.contact.googleId
        if (g.isBlank()) continue
        val mine = byGoogle[g]
        if (r.deleted) { mine?.let(::goneThere); continue }
        seen += g
        if (mine != null) {
            val changedHere = mine.updatedAt > mine.googleSynced
            if (mine.googleEtag != r.contact.googleEtag) {
                out[mine.id] = if (changedHere) {
                    dirty += mine.id
                    mine.fillFrom(r.contact).copy(googleEtag = r.contact.googleEtag)
                } else r.contact.copy(id = mine.id, createdAt = mine.createdAt, updatedAt = now, googleSynced = now, photo = mine.photo)
            } else if (changedHere) dirty += mine.id
            val now2 = out[mine.id]!!
            if (r.photoUrl != null && now2.photo == null) photosIn += mine.id to r.photoUrl
            if (r.photoUrl == null && now2.photo != null) photosOut += mine.id
            continue
        }
        // Not linked yet: the same person already here (a number or an email in common) is linked, not doubled.
        val match = out.values.firstOrNull { it.googleId.isBlank() && it.sameAs(r.contact) }
        if (match != null) {
            matched++
            val merged = match.fillFrom(r.contact).copy(googleId = g, googleEtag = r.contact.googleEtag)
            if (GooglePeople.same(merged, r.contact)) out[match.id] = merged.copy(updatedAt = now, googleSynced = now)
            else { out[match.id] = merged; dirty += match.id }
            if (r.photoUrl != null && merged.photo == null) photosIn += match.id to r.photoUrl
            if (r.photoUrl == null && merged.photo != null) photosOut += match.id
        } else {
            fresh += r.contact.copy(id = "", createdAt = now, updatedAt = now, googleSynced = now)
            if (r.photoUrl != null) photosIn += "" to r.photoUrl // placed once the new contact has an id
        }
    }
    if (full) byGoogle.values.filter { it.googleId !in seen && out.containsKey(it.id) }.forEach(::goneThere)

    val all = out.values.toList()
    val create = all.filter { it.googleId.isBlank() }
    val update = all.filter { it.googleId.isNotBlank() && (it.id in dirty || it.updatedAt > it.googleSynced) }
    val before = local.associateBy { it.id }
    val changed = all.filter { it != before[it.id] }
    photosOut += create.filter { it.photo != null }.map { it.id }
    return ContactsPlan(changed + fresh, remove, create, update, photosIn, photosOut.toList(), matched)
}

/** Google's People API, with a Google access token for the contacts scope. */
class GoogleContactsClient(private val http: Http) {
    companion object {
        const val API = "https://people.googleapis.com/v1"
        const val SCOPE = "https://www.googleapis.com/auth/contacts"
        const val EMAIL_SCOPE = "https://www.googleapis.com/auth/userinfo.email"
        const val CONSOLE = "https://console.cloud.google.com/apis/library/people.googleapis.com"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.list(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    internal suspend fun call(token: String, method: String, path: String, body: JsonObject? = null): JsonObject {
        val url = if (path.startsWith("https://")) path else API + path
        val r = http.request(method, url, body?.toString(), mapOf("Authorization" to "Bearer $token", "Accept" to "application/json"), "application/json")
        val o = runCatching { json.parseToJsonElement(r.body).jsonObject }.getOrNull()
        if (r.status !in 200..299) {
            val err = o?.get("error") as? JsonObject
            val said = err?.str("message")
            throw GoogleContactsException(r.status, when (r.status) {
                401 -> "Google needs you to sign in again (401)."
                410 -> "EXPIRED"
                429 -> "Google asked to slow down (429). The rest goes on the next sync."
                else -> "Google Contacts answered ${r.status}" + (said?.let { ": $it" } ?: ".")
            })
        }
        return o ?: JsonObject(emptyMap())
    }

    /** The signed-in account's email, when Google says. */
    suspend fun email(token: String): String = runCatching { call(token, "GET", "https://oauth2.googleapis.com/tokeninfo?access_token=$token").str("email") }.getOrNull().orEmpty()

    /** Label names by resource name ("contactGroups/abc" to "Family"), the user's own only. */
    suspend fun groups(token: String): Map<String, String> =
        call(token, "GET", "/contactGroups?pageSize=1000&groupFields=name,groupType").list("contactGroups")
            .filter { it.str("groupType") == "USER_CONTACT_GROUP" }
            .mapNotNull { g -> g.str("resourceName")?.let { r -> (g.str("name") ?: g.str("formattedName"))?.let { r to it } } }.toMap()

    suspend fun newGroup(token: String, name: String): String? =
        call(token, "POST", "/contactGroups", buildJsonObject { put("contactGroup", buildJsonObject { put("name", name) }) }).str("resourceName")

    /** Everyone, or only what changed since [syncToken]; and the token for next time. Throws "EXPIRED" (410) when it's too old. */
    internal suspend fun people(token: String, syncToken: String?, groups: Map<String, String>, country: String): Pair<List<GPerson>, String> {
        val out = mutableListOf<GPerson>()
        var page: String? = null
        var next = ""
        do {
            val q = "/people/me/connections?personFields=${GooglePeople.FIELDS}&pageSize=1000&requestSyncToken=true" +
                (syncToken?.let { "&syncToken=" + enc(it) } ?: "") + (page?.let { "&pageToken=" + enc(it) } ?: "")
            val o = call(token, "GET", q)
            o.list("connections").forEach { out += GooglePeople.read(it, groups, country) }
            page = o.str("nextPageToken")
            o.str("nextSyncToken")?.let { next = it }
        } while (page != null)
        return out to next
    }

    /** New contacts, 200 at a time; their Google names and versions, in order. */
    internal suspend fun create(token: String, people: List<JsonObject>): List<Pair<String, String>> =
        people.chunked(200).flatMapIndexed { i, chunk ->
            if (i > 0) delay(1100)
            val o = call(token, "POST", "/people:batchCreateContacts", buildJsonObject {
                put("contacts", buildJsonArray { chunk.forEach { add(buildJsonObject { put("contactPerson", it) }) } })
                put("readMask", "metadata")
            })
            o.list("createdPeople").map { (it["person"] as? JsonObject)?.let { p -> (p.str("resourceName") ?: "") to (p.str("etag") ?: "") } ?: ("" to "") }
        }

    /** Changes to people already there, 200 at a time; their new versions by Google name. */
    internal suspend fun update(token: String, people: Map<String, JsonObject>): Map<String, String> {
        val out = mutableMapOf<String, String>()
        people.entries.chunked(200).forEachIndexed { i, chunk ->
            if (i > 0) delay(1100)
            val o = call(token, "POST", "/people:batchUpdateContacts", buildJsonObject {
                put("contacts", buildJsonObject { chunk.forEach { (k, v) -> put(k, v) } })
                put("updateMask", GooglePeople.UPDATE_FIELDS)
                put("readMask", "metadata")
            })
            (o["updateResult"] as? JsonObject)?.forEach { (k, v) -> ((v as? JsonObject)?.get("person") as? JsonObject)?.str("etag")?.let { out[k] = it } }
        }
        return out
    }

    /** One person's change, for when a batch was refused (one stale version spoils a batch). */
    internal suspend fun updateOne(token: String, name: String, person: JsonObject): String? =
        call(token, "PATCH", "/$name:updateContact?updatePersonFields=${GooglePeople.UPDATE_FIELDS}&personFields=metadata", person).str("etag")

    internal suspend fun delete(token: String, names: List<String>) {
        names.chunked(500).forEach { chunk ->
            call(token, "POST", "/people:batchDeleteContacts", buildJsonObject { put("resourceNames", JsonArray(chunk.map { JsonPrimitive(it) })) })
        }
    }

    /** A photo to Google; the person's new version. */
    internal suspend fun photo(token: String, name: String, jpeg: String): String? =
        call(token, "PATCH", "/$name:updateContactPhoto", buildJsonObject { put("photoBytes", jpeg); put("personFields", "metadata") })
            .let { (it["person"] as? JsonObject)?.str("etag") }

    suspend fun picture(url: String): ByteArray? = http.bytes(url.replace(Regex("=s\\d+(-c)?$"), "=s400"), 2_000_000)

    private fun enc(s: String) = buildString {
        s.encodeToByteArray().forEach { b ->
            val c = b.toInt().toChar()
            if (c.isLetterOrDigit() || c in "-_.~") append(c) else append('%').append(((b.toInt() and 0xFF) + 0x100).toString(16).substring(1).uppercase())
        }
    }
}

/** The link's state on this device: whose Google account, the sync token, deletes still to send. */
@Serializable
internal data class GoogleContactsLink(
    val email: String = "",
    val syncToken: String = "",
    val at: Long = 0,
    /** Google names of people deleted here, still to delete there. */
    val deletes: List<String> = emptyList(),
)

/** What the page shows. */
data class ContactsLinkState(
    val available: Boolean,
    val linked: Boolean = false,
    val email: String = "",
    val at: Long = 0,
    val busy: Boolean = false,
    val error: String? = null,
    /** "3 from Google · 2 to Google" after the last sync. */
    val last: String = "",
    /** Google needs a yes again before syncing quietly. */
    val needsYes: Boolean = false,
)

/** Before the first sync: what linking would do. */
class LinkPreview(val email: String, val inGoogle: Int, val matched: Int, val fromGoogle: Int, val toGoogle: Int)

/**
 * The vault's contacts kept the same as Google Contacts, both ways, through the same Google
 * authorization as Firebase: Google gives a short-lived token each time, nothing secret is kept.
 * Syncs when the vault opens and a few seconds after a contact changes, while the vault is open.
 */
class GoogleContactsAccount(
    private val vault: Vault,
    http: Http?,
    private val access: (suspend (scopes: List<String>, ask: Boolean, account: String?) -> String?)?,
    private val country: () -> String,
) {
    private val client = if (http != null && access != null) GoogleContactsClient(http) else null
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private var link: GoogleContactsLink? = null
    private val _state = MutableStateFlow(ContactsLinkState(client != null))
    val state: StateFlow<ContactsLinkState> = _state.asStateFlow()
    val linked: Boolean get() = link != null

    private val scopes = listOf(GoogleContactsClient.SCOPE, GoogleContactsClient.EMAIL_SCOPE)

    fun load() {
        if (client == null) return
        link = vault.readLocalSecret(Vault.GOOGLE_CONTACTS_FILE)?.let { runCatching { json.decodeFromString(GoogleContactsLink.serializer(), it) }.getOrNull() }
        publish()
    }

    fun forget() { link = null; _state.value = ContactsLinkState(client != null) }

    private fun keep(l: GoogleContactsLink?) {
        link = l
        vault.writeLocalSecret(Vault.GOOGLE_CONTACTS_FILE, l?.let { json.encodeToString(GoogleContactsLink.serializer(), it) })
        publish()
    }

    private fun publish(busy: Boolean = _state.value.busy, error: String? = _state.value.error, last: String = _state.value.last, needsYes: Boolean = _state.value.needsYes) {
        val l = link
        _state.value = ContactsLinkState(client != null, l != null, l?.email.orEmpty(), l?.at ?: 0, busy, error, last, needsYes)
    }

    private suspend fun token(ask: Boolean): String? {
        val a = access ?: return null
        val who = link?.email?.takeIf { it.isNotBlank() }
        return a(scopes, false, who) ?: if (ask) a(scopes, true, who) else null
    }

    /** Someone linked was deleted here: they go from Google on the next sync. */
    fun deleted(c: ContactItem) {
        val l = link ?: return
        if (c.googleId.isBlank()) return
        keep(l.copy(deletes = (l.deletes + c.googleId).distinct()))
    }

    /** Signs in and counts what linking would do, without changing anything. */
    suspend fun preview(): LinkPreview {
        val c = client ?: throw IllegalStateException("Google Contacts links on Android.")
        val t = token(ask = true) ?: throw IllegalStateException("Google sign-in was closed.")
        val groups = c.groups(t)
        val (people, _) = c.people(t, null, groups, country())
        val mine = vault.contacts.value
        val plan = planContacts(mine.map { it.copy(googleId = "", googleEtag = "") }, people, true, nowMillis())
        return LinkPreview(c.email(t), people.count { !it.deleted }, plan.matched, plan.keep.count { it.id.isBlank() }, plan.create.size)
    }

    /** Links and runs the first sync. */
    suspend fun link(email: String) {
        // A fresh start: links from an earlier account don't count.
        vault.contacts.value.filter { it.googleId.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { old ->
            vault.putContacts(old.map { it.copy(googleId = "", googleEtag = "", googleSynced = 0) })
        }
        keep(GoogleContactsLink(email = email))
        sync(ask = true)
    }

    /** Unlinks: the contacts stay in both places, they just stop following each other. */
    fun unlink() {
        val linkedOnes = vault.contacts.value.filter { it.googleId.isNotBlank() }
        if (linkedOnes.isNotEmpty()) vault.putContacts(linkedOnes.map { it.copy(googleId = "", googleEtag = "", googleSynced = 0) })
        keep(null)
        publish(busy = false, error = null, last = "", needsYes = false)
    }

    /** One sync, both ways. Quiet unless [ask]: then Google's screen may show. Returns the error, if any. */
    suspend fun sync(ask: Boolean = false): String? {
        val c = client ?: return null
        if (link == null) return null
        return lock.withLock {
            publish(busy = true, error = null)
            val error = try {
                val t = token(ask)
                if (t == null) { publish(busy = false, needsYes = true); return@withLock null }
                publish(needsYes = false)
                run(c, t)
                null
            } catch (e: GoogleContactsException) { e.message } catch (e: Exception) { e.message ?: "The sync stopped." }
            publish(busy = false, error = error)
            error
        }
    }

    private suspend fun run(c: GoogleContactsClient, t: String) {
        var l = link ?: return
        if (l.email.isBlank()) { l = l.copy(email = c.email(t)); keep(l) }
        val groups = c.groups(t).toMutableMap()
        val (people, next, full) = try {
            val (p, n) = c.people(t, l.syncToken.ifBlank { null }, groups, country())
            Triple(p, n, l.syncToken.isBlank())
        } catch (e: GoogleContactsException) {
            if (e.status != 410) throw e
            val (p, n) = c.people(t, null, groups, country())
            Triple(p, n, true)
        }
        val now = nowMillis()
        val plan = planContacts(vault.contacts.value, people, full, now)
        plan.remove.forEach { vault.delete(it) }
        val kept = vault.putContacts(plan.keep)
        // New ones from Google got their ids just now: match their photos up.
        val newIds = kept.filter { k -> plan.keep.none { it.id == k.id } }.associate { it.googleId to it.id }
        val photosIn = plan.photosIn.map { (id, url) -> (id.ifBlank { people.firstOrNull { it.photoUrl == url }?.contact?.googleId?.let { newIds[it] }.orEmpty() }) to url }.filter { it.first.isNotBlank() }

        // Labels Google doesn't have yet become its labels.
        val byName = groups.entries.associate { (k, v) -> v.lowercase() to k }.toMutableMap()
        (plan.create + plan.update).flatMap { it.labels }.distinctBy { it.lowercase() }.filter { it.lowercase() !in byName }.forEach { name ->
            c.newGroup(t, name)?.let { byName[name.lowercase()] = it; groups[it] = name }
        }

        var sent = 0
        val done = mutableListOf<ContactItem>()
        if (plan.create.isNotEmpty()) {
            val made = c.create(t, plan.create.map { GooglePeople.write(it, byName, etag = false) })
            plan.create.zip(made).forEach { (p, m) -> if (m.first.isNotBlank()) { done += p.copy(googleId = m.first, googleEtag = m.second, googleSynced = p.updatedAt); sent++ } }
        }
        if (plan.update.isNotEmpty()) {
            val bodies = plan.update.associate { it.googleId to GooglePeople.write(it, byName) }
            val etags = try { c.update(t, bodies) } catch (e: GoogleContactsException) {
                if (e.status == 429 || e.status == 401) throw e
                // One stale person spoils the batch: one at a time, and skip the stale ones till the next pull.
                bodies.mapNotNull { (k, v) -> runCatching { c.updateOne(t, k, v) }.getOrNull()?.let { k to it } }.toMap()
            }
            plan.update.forEach { p -> etags[p.googleId]?.let { done += p.copy(googleEtag = it, googleSynced = p.updatedAt); sent++ } }
        }
        if (l.deletes.isNotEmpty()) {
            runCatching { c.delete(t, l.deletes) }.onFailure { if (it is GoogleContactsException && it.status != 404 && it.status != 400) throw it }
        }
        vault.putContacts(done)

        // Photos: Google's to people here without one, and ours to Google where it has none.
        var got = 0
        val byId = { id: String -> vault.contacts.value.firstOrNull { it.id == id } }
        for ((id, url) in photosIn.take(200)) {
            val bytes = runCatching { c.picture(url) }.getOrNull() ?: continue
            val p = Images.pixels(bytes, Contacts.PHOTO_PX) ?: continue
            val jpg = Images.jpeg(p, 86) ?: continue
            val who = byId(id) ?: continue
            if (who.photo != null) continue
            vault.putContacts(listOf(who.copy(photo = Attachment("photo.jpg", "image/jpeg", Vault.b64(jpg), now))))
            got++
        }
        for (id in plan.photosOut.take(40)) {
            val who = byId(id)?.takeIf { it.googleId.isNotBlank() } ?: continue
            val photo = who.photo ?: continue
            delay(1100)
            val etag = runCatching { c.photo(t, who.googleId, photo.data) }.getOrNull() ?: continue
            vault.putContacts(listOf(who.copy(googleEtag = etag)))
        }

        val from = plan.keep.count { it.id.isBlank() } + plan.keep.count { it.id.isNotBlank() && it.googleSynced == now } + plan.remove.size
        keep((link ?: l).copy(syncToken = next, at = nowMillis(), deletes = emptyList()))
        publish(last = listOfNotNull(
            from.takeIf { it > 0 }?.let { "$it from Google" },
            sent.takeIf { it > 0 }?.let { "$it to Google" },
            got.takeIf { it > 0 }?.let { "$it photos" },
        ).joinToString(" · ").ifBlank { "Same on both sides" })
    }
}
