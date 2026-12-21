package com.arkhins.akashic.engine

import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.logins.strengthLabel
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.vault.EnvFile
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One row of a list as the C# app shows it. [words] is what search reads, never a secret. */
internal class Row(
    val kind: String, val id: String, val title: String, val sub: String, val updated: Long,
    /** The brand the item belongs to (issuer, service, bank, app): its colour and logo. */
    val brand: String = "", val words: String = "", val extra: Map<String, JsonElement> = emptyMap(),
) {
    val color: String = if (brand.isBlank()) "" else brandHex(brand)

    fun json(): JsonObject = buildJsonObject {
        put("kind", kind); put("id", id); put("title", title); put("sub", sub); put("updated", updated); put("color", color)
        if (color.isNotEmpty()) brandLogo(brand).takeIf { it.isNotEmpty() }?.let { put("logo", it) }
        extra.forEach { (k, v) -> put(k, v) }
    }
}

internal object Lists {
    val KINDS = listOf("codes", "logins", "recovery", "cards", "banks", "upi", "passcodes", "contacts", "ids", "vehicles", "projects", "sets", "keys", "keystores")

    fun brandColor(name: String) = brandHex(name)

    fun all(state: AppState, kind: String): List<Row> {
        val v = state.vault
        return when (kind) {
            "codes" -> v.entries.value.map { Row(kind, it.id, it.title, it.account.takeIf { a -> a != it.title }.orEmpty(), it.createdAt, (it.issuer), "${it.issuer} ${it.account} ${it.tags.joinToString(" ")}") }
            "recovery" -> v.entries.value.filter { it.backupCodes.isNotEmpty() }.map {
                Row(kind, it.id, it.title, "${it.backupLeft} of ${it.backupCodes.size} left", it.createdAt, (it.issuer), "${it.issuer} ${it.account}")
            }
            "logins" -> v.logins.value.map { l ->
                val (word, level) = strengthLabel(l.password)
                Row(kind, l.id, l.title, listOf(l.username, l.host()).filter { it.isNotBlank() }.joinToString(" · "), l.updatedAt, (l.name), "${l.name} ${l.url} ${l.username}",
                    mapOf("username" to JsonPrimitive(l.username), "host" to JsonPrimitive(l.host()), "strength" to JsonPrimitive(level), "strengthWord" to JsonPrimitive(word), "hasPassword" to JsonPrimitive(l.password.isNotEmpty())))
            }
            "cards" -> v.cards.value.map { c -> Row(kind, c.id, c.title, listOf(c.network, if (c.number.length >= 4) "•••• " + c.number.takeLast(4) else "", expiry(c.expMonth, c.expYear)).filter { it.isNotBlank() }.joinToString(" · "), c.updatedAt, (c.bank), "${c.name} ${c.bank} ${c.holder} ${c.network}") }
            "banks" -> v.bankAccounts.value.map { b -> Row(kind, b.id, b.title, listOf(b.holder, if (b.number.length >= 4) "•••• " + b.number.takeLast(4) else "").filter { it.isNotBlank() }.joinToString(" · "), b.updatedAt, (b.bank), "${b.name} ${b.bank} ${b.holder} ${b.ifsc}") }
            "upi" -> v.upiApps.value.map { u -> Row(kind, u.id, u.title, u.upiIds.joinToString(" · ") { it.address }, u.updatedAt, (u.app), "${u.app} ${u.name} ${u.holder} ${u.upiIds.joinToString(" ") { it.address }}") }
            "passcodes" -> v.passcodes.value.map { p -> Row(kind, p.id, p.title, listOf(p.account, if (p.codes.size == 1) "1 code" else "${p.codes.size} codes").filter { it.isNotBlank() }.joinToString(" · "), p.updatedAt, (p.app), "${p.app} ${p.account} ${p.url}") }
            "contacts" -> v.contacts.value.map { c -> Row(kind, c.id, c.name.ifBlank { c.nickname.ifBlank { c.company.ifBlank { "Contact" } } }, listOfNotNull(c.phones.firstOrNull()?.value, c.emails.firstOrNull()?.value, c.company.takeIf { it.isNotBlank() }).joinToString(" · "), c.updatedAt, "", "${c.name} ${c.nickname} ${c.company} ${c.phones.joinToString(" ") { it.value }} ${c.emails.joinToString(" ") { it.value }}") }
            "ids" -> v.idDocs.value.map { d -> Row(kind, d.id, d.title, listOf(d.name, if (d.validTill > 0) "valid till ${formatDate(d.validTill)}" else "").filter { it.isNotBlank() }.joinToString(" · "), d.updatedAt, "", "${d.label} ${d.kind} ${d.name} ${d.issuer}") }
            "vehicles" -> v.vehicles.value.map { x -> Row(kind, x.id, x.title, listOf(x.number, x.fuel).filter { it.isNotBlank() }.joinToString(" · "), x.updatedAt, "", "${x.number} ${x.maker} ${x.model} ${x.owner}") }
            "projects" -> v.projects.value.map { p ->
                val n = v.envFiles.value.count { it.projectId == p.id } + v.keystores.value.count { it.projectId == p.id } + v.apiKeys.value.count { it.projectId == p.id }
                Row(kind, p.id, p.name, listOf(p.repo, if (n == 1) "1 item" else "$n items").filter { it.isNotBlank() }.joinToString(" · "), p.updatedAt, "", "${p.name} ${p.repo} ${p.repos.joinToString(" ")}",
                    mapOf("apps" to JsonPrimitive(p.apps.size)))
            }
            "sets" -> v.envFiles.value.map { s -> Row(kind, s.id, s.project.ifBlank { "Unnamed" }, s.placeLabel() + " · " + (if (s.entries.size == 1) "1 value" else "${s.entries.size} values"), s.updatedAt, (s.service.ifBlank { s.kind }), "${s.project} ${s.environment} ${s.service} ${s.kind} ${s.entries.joinToString(" ") { it.key }}") }
            "keys" -> v.apiKeys.value.map { k -> Row(kind, k.id, k.title, listOf(k.service.takeIf { it != k.title }, k.scope, k.kindLabel).filter { !it.isNullOrBlank() }.joinToString(" · "), k.updatedAt, (k.service), "${k.name} ${k.service} ${k.envName} ${k.scope}") }
            "keystores" -> v.keystores.value.map { k -> Row(kind, k.id, k.name, listOf(k.fileName, k.aliases.joinToString(", ") { it.alias }).filter { it.isNotBlank() }.joinToString(" · "), k.updatedAt, "", "${k.name} ${k.fileName} ${k.aliases.joinToString(" ") { it.alias }}") }
            else -> emptyList()
        }
    }

    fun rows(state: AppState, kind: String): List<JsonObject> = all(state, kind).sortedBy { it.title.lowercase() }.map { it.json() }

    fun search(state: AppState, q: String): List<JsonObject> {
        val t = q.trim().lowercase()
        if (t.isEmpty()) return emptyList()
        return KINDS.filter { it != "recovery" }.flatMap { k -> all(state, k).filter { t in it.title.lowercase() || t in it.words.lowercase() }.sortedBy { it.title.lowercase() }.take(30) }.map { it.json() }
    }

    fun recent(state: AppState, n: Int): List<JsonObject> =
        KINDS.filter { it != "recovery" && it != "codes" }.flatMap { all(state, it) }.filter { it.updated > 0 }.sortedByDescending { it.updated }.take(n).map { it.json() }

    fun expiry(m: Int, y: Int) = if (m in 1..12 && y > 0) m.toString().padStart(2, '0') + "/" + (y % 100).toString().padStart(2, '0') else ""
}

/** One line of an item's detail: what it is, and its value unless it is a secret. */
internal class Field(val k: String, val label: String, val value: String, val secret: Boolean = false, val mono: Boolean = false, val link: Boolean = false)

internal object Details {
    fun of(state: AppState, kind: String, id: String): JsonObject? {
        val (head, fields) = build(state, kind, id) ?: return null
        return buildJsonObject {
            put("kind", kind); put("id", id)
            put("title", head.title); put("sub", head.sub); put("updated", head.updated); put("color", head.color)
            put("fields", JsonArray(fields.filter { it.value.isNotBlank() }.map { f ->
                buildJsonObject {
                    put("k", f.k); put("label", f.label); put("secret", f.secret); put("mono", f.mono); put("link", f.link)
                    // A secret's value stays here; the C# app asks for it by name when the eye or Copy is pressed.
                    if (!f.secret) put("value", f.value) else put("length", f.value.length)
                }
            }))
        }
    }

    fun secret(state: AppState, kind: String, id: String, k: String): String? =
        build(state, kind, id)?.second?.firstOrNull { it.k == k }?.value

    private fun build(state: AppState, kind: String, id: String): Pair<Row, List<Field>>? {
        val v = state.vault
        val head = Lists.all(state, if (kind == "recovery") "codes" else kind).firstOrNull { it.id == id } ?: return null
        val d = { t: Long -> if (t > 0) formatDate(t) else "" }
        val fields: List<Field> = when (kind) {
            "codes", "recovery" -> v.entries.value.firstOrNull { it.id == id }?.let { e ->
                listOf(
                    Field("issuer", "Issuer", e.issuer), Field("account", "Account", e.account),
                    Field("secret", "Key", e.secret, secret = true, mono = true),
                    Field("kind", "Kind", "${e.type.name} · ${e.digits} digits" + if (e.type.name == "TOTP") " · ${e.period} s" else ""),
                ) + e.backupCodes.mapIndexed { i, b -> Field("backup$i", "Recovery code ${i + 1}" + if (b.usedAt > 0) " (used)" else "", b.code, secret = true, mono = true) }
            }
            "logins" -> v.logins.value.firstOrNull { it.id == id }?.let { l ->
                listOf(
                    Field("username", "Username", l.username), Field("password", "Password", l.password, secret = true, mono = true),
                    Field("strength", "Strength", strengthLabel(l.password).first),
                    Field("url", "Website", l.url, link = true),
                ) + l.moreUrls.mapIndexed { i, u -> Field("url$i", "Also on", u, link = true) } +
                    listOf(Field("totp", "2FA key", l.totp, secret = true, mono = true), Field("history", "Earlier passwords", if (l.history.isEmpty()) "" else "${l.history.size} kept"), Field("notes", "Notes", l.notes))
            }
            "cards" -> v.cards.value.firstOrNull { it.id == id }?.let { c ->
                listOf(
                    Field("bank", "Bank", c.bank), Field("holder", "Name on card", c.holder), Field("number", "Number", c.number, secret = true, mono = true),
                    Field("expiry", "Expires", Lists.expiry(c.expMonth, c.expYear)), Field("cvv", "CVV", c.cvv, secret = true, mono = true), Field("pin", "PIN", c.pin, secret = true, mono = true),
                    Field("network", "Network", c.network), Field("contact", "If lost, call", c.contact), Field("notes", "Notes", c.notes),
                )
            }
            "banks" -> v.bankAccounts.value.firstOrNull { it.id == id }?.let { b ->
                listOf(
                    Field("bank", "Bank", b.bank), Field("holder", "Holder", b.holder), Field("number", "Account number", b.number, secret = true, mono = true),
                    Field("ifsc", "IFSC", b.ifsc, mono = true), Field("branch", "Branch", b.branch), Field("kind", "Kind", b.kind), Field("upi", "UPI ID", b.upi),
                    Field("customerId", "Customer ID", b.customerId, secret = true, mono = true), Field("micr", "MICR", b.micr, mono = true), Field("swift", "SWIFT", b.swift, mono = true),
                    Field("phone", "Phone", b.phone), Field("email", "Email", b.email), Field("contact", "Contact", b.contact), Field("notes", "Notes", b.notes),
                )
            }
            "upi" -> v.upiApps.value.firstOrNull { it.id == id }?.let { u ->
                listOf(Field("app", "App", u.app), Field("holder", "Holder", u.holder), Field("bankName", "Bank", u.bankName), Field("phone", "Phone", u.phone), Field("email", "Email", u.email)) +
                    u.upiIds.flatMapIndexed { i, x -> listOf(Field("upi$i", "UPI ID" + if (x.bank.isNotBlank()) " · ${x.bank}" else "", x.address, mono = true), Field("upiPin$i", "UPI PIN · ${x.address}", x.pin, secret = true, mono = true)) } +
                    u.upiNumbers.mapIndexed { i, n -> Field("number$i", "UPI number", n, mono = true) } +
                    listOf(Field("appPin", "App passcode", u.appPin, secret = true, mono = true), Field("notes", "Notes", u.notes))
            }
            "passcodes" -> v.passcodes.value.firstOrNull { it.id == id }?.let { p ->
                listOf(Field("app", "App", p.app), Field("account", "Account", p.account), Field("url", "Website", p.url, link = true)) +
                    p.codes.mapIndexed { i, c -> Field("code$i", c.label.ifBlank { "Passcode" }, c.code, secret = true, mono = true) } + listOf(Field("notes", "Notes", p.notes))
            }
            "contacts" -> v.contacts.value.firstOrNull { it.id == id }?.let { c ->
                c.phones.mapIndexed { i, x -> Field("phone$i", "Phone" + if (x.type.isNotBlank()) " · ${x.type}" else "", x.value) } +
                    c.emails.mapIndexed { i, x -> Field("email$i", "Email" + if (x.type.isNotBlank()) " · ${x.type}" else "", x.value) } +
                    c.addresses.mapIndexed { i, x -> Field("address$i", "Address" + if (x.type.isNotBlank()) " · ${x.type}" else "", x.value) } +
                    listOf(Field("company", "Company", listOf(c.jobTitle, c.company).filter { it.isNotBlank() }.joinToString(", ")), Field("birthday", "Birthday", c.birthday?.show().orEmpty())) +
                    c.websites.mapIndexed { i, x -> Field("web$i", "Website", x.value, link = true) } + listOf(Field("notes", "Notes", c.notes))
            }
            "ids" -> v.idDocs.value.firstOrNull { it.id == id }?.let { x ->
                listOf(
                    Field("number", "Number", x.number, secret = true, mono = true), Field("name", "Name", x.name), Field("dob", "Born", d(x.dob)), Field("gender", "Gender", x.gender),
                    Field("issuer", "Issued by", x.issuer), Field("issuedOn", "Issued on", d(x.issuedOn)), Field("validTill", "Valid till", d(x.validTill)), Field("address", "Address", x.address),
                ) + x.more.mapIndexed { i, f -> Field("more$i", f.label, f.value) } + listOf(Field("notes", "Notes", x.notes))
            }
            "vehicles" -> v.vehicles.value.firstOrNull { it.id == id }?.let { x ->
                listOf(
                    Field("number", "Number", x.number, mono = true), Field("model", "Model", listOf(x.maker, x.model, x.variant).filter { it.isNotBlank() }.joinToString(" ")),
                    Field("fuel", "Fuel", x.fuel), Field("year", "Year", if (x.year > 0) "${x.year}" else ""), Field("owner", "Owner", x.owner), Field("rto", "RTO", x.rto),
                    Field("regValidTill", "Registration till", d(x.regValidTill)), Field("insurer", "Insurer", x.insurer), Field("policyNumber", "Policy", x.policyNumber, mono = true),
                    Field("insuredTill", "Insured till", d(x.insuredTill)), Field("pucTill", "PUC till", d(x.pucTill)), Field("taxTill", "Tax till", d(x.taxTill)),
                    Field("chassis", "Chassis", x.chassis, secret = true, mono = true), Field("engine", "Engine", x.engine, secret = true, mono = true), Field("notes", "Notes", x.notes),
                )
            }
            "sets" -> v.envFiles.value.firstOrNull { it.id == id }?.let { s ->
                listOf(Field("place", "Where", s.placeLabel())) + s.entries.filter { !it.gone && it.key.isNotBlank() }.mapIndexed { i, e -> Field("e$i", e.key, e.value, secret = !e.plain, mono = true) }
            }
            "keys" -> v.apiKeys.value.firstOrNull { it.id == id }?.let { k ->
                listOf(
                    Field("service", "Service", k.service), Field("key", k.kindLabel.ifBlank { "Key" }, k.key, secret = true, mono = true), Field("keyId", "Key ID", k.keyId, mono = true),
                    Field("secret", "Secret", k.secret, secret = true, mono = true), Field("envName", "Name in .env", k.envName, mono = true), Field("scope", "Scope", k.scope),
                    Field("url", "Website", k.url, link = true), Field("expires", "Expires", d(k.expiresAt)), Field("notes", "Notes", k.notes),
                )
            }
            "keystores" -> v.keystores.value.firstOrNull { it.id == id }?.let { k ->
                listOf(Field("fileName", "File", k.fileName, mono = true), Field("format", "Format", k.format), Field("storePassword", "Store password", k.storePassword, secret = true, mono = true)) +
                    k.aliases.flatMapIndexed { i, a -> listOf(Field("alias$i", "Alias", a.alias, mono = true), Field("keyPassword$i", "Key password · ${a.alias}", a.keyPassword, secret = true, mono = true)) } +
                    listOf(Field("notes", "Notes", k.notes))
            }
            "projects" -> v.projects.value.firstOrNull { it.id == id }?.let { p -> listOf(Field("repo", "Repository", p.repo), Field("notes", "Notes", p.notes)) }
            else -> null
        } ?: return null
        return head to fields
    }
}

internal object Projects {
    /**
     * A project for the C# app: its apps, and for each app one grid of its values, names down and
     * places across, each cell the same as the others, different, or missing.
     */
    fun of(state: AppState, id: String): JsonObject? {
        val v = state.vault
        val p = v.projects.value.firstOrNull { it.id == id } ?: return null
        val sets = v.envFiles.value.filter { it.projectId == id }
        val apps = p.apps.map { it.id to it.name } + if (sets.any { s -> s.app.isBlank() || p.apps.none { it.id == s.app } }) listOf("" to if (p.apps.isEmpty()) p.name else "Whole project") else emptyList()
        return buildJsonObject {
            put("id", p.id); put("name", p.name); put("repo", p.repo); put("updated", p.updatedAt)
            put("apps", JsonArray(apps.map { (appId, name) ->
                val mine = sets.filter { s -> if (appId.isEmpty()) s.app.isBlank() || p.apps.none { it.id == s.app } else s.app == appId }.sortedBy { it.placeLabel() }
                buildJsonObject {
                    put("id", appId); put("name", name)
                    put("places", JsonArray(mine.map { JsonPrimitive(it.placeLabel()) }))
                    put("sets", JsonArray(mine.map { JsonPrimitive(it.id) }))
                    put("rows", JsonArray(grid(mine)))
                }
            }))
            put("services", JsonArray(sets.map { it.service.ifBlank { it.kind } }.filter { it.isNotBlank() }.distinct().map(::JsonPrimitive)))
            put("keys", v.apiKeys.value.count { it.projectId == id })
            put("keystores", v.keystores.value.count { it.projectId == id })
            put("zips", JsonArray(p.sources.flatMap { (app, zips) -> zips.map { z ->
                buildJsonObject { put("app", app); put("name", z.name); put("size", z.size); put("at", z.at); put("store", z.store) }
            } }.sortedByDescending { (it["at"] as JsonPrimitive).content.toLongOrNull() ?: 0 }))
        }
    }

    /** "same" when it matches the value most places hold, "differs" when not, "one" when only one place has it, "none" when missing. */
    private fun grid(sets: List<EnvFile>): List<JsonObject> {
        val keys = sets.flatMap { s -> s.entries.filter { !it.gone && it.key.isNotBlank() }.map { it.key } }.distinct().sorted()
        return keys.map { k ->
            val values = sets.map { s -> s.entries.firstOrNull { it.key == k && !it.gone }?.value }
            val held = values.filterNotNull().filter { it.isNotEmpty() }
            val common = held.groupBy { com.arkhins.akashic.dev.sameValueKey(it) }.maxByOrNull { it.value.size }?.key
            buildJsonObject {
                put("key", k)
                put("cells", JsonArray(values.map { value ->
                    JsonPrimitive(when {
                        value == null -> "none"
                        value.isEmpty() -> "empty"
                        held.size == 1 -> "one"
                        com.arkhins.akashic.dev.sameValueKey(value) == common -> "same"
                        else -> "differs"
                    })
                }))
            }
        }
    }
}
