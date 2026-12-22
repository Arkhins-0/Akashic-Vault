package com.arkhins.akashic.engine

import com.arkhins.akashic.dev.EnvParser
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.keystore.formatDate
import com.arkhins.akashic.keystore.keystoreFormatOf
import com.arkhins.akashic.otp.BackupCode
import com.arkhins.akashic.otp.BackupCodes
import com.arkhins.akashic.otp.Base32
import com.arkhins.akashic.otp.OtpAlgorithm
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.otp.OtpType
import com.arkhins.akashic.otp.OtpUri
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.vault.AccountKinds
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.BankAccountItem
import com.arkhins.akashic.vault.CardItem
import com.arkhins.akashic.vault.CardKinds
import com.arkhins.akashic.vault.CardNetwork
import com.arkhins.akashic.vault.ContactDate
import com.arkhins.akashic.vault.ContactItem
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.IdDocItem
import com.arkhins.akashic.vault.IdField
import com.arkhins.akashic.vault.IdKinds
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Labeled
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.Passcode
import com.arkhins.akashic.vault.PasscodeItem
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.UpiAppItem
import com.arkhins.akashic.vault.UpiId
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.VehicleItem
import com.arkhins.akashic.vault.VehicleKinds
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.File

/** One thing a form asks for: a line of text, a secret, a choice, a date, a switch, or rows of them. */
internal class Ask(
    val k: String, val label: String, val type: String = TEXT, val value: String = "", val on: Boolean = false,
    val options: List<Pair<String, String>> = emptyList(), val mono: Boolean = false, val group: String = "", val hint: String = "",
    val cols: List<Ask> = emptyList(), val rows: List<Map<String, String>> = emptyList(),
    /** Rows that can't be added to or taken away: a keystore's own keys. */
    val fixed: Boolean = false,
) {
    fun json(): JsonObject = buildJsonObject {
        put("k", k); put("label", label); put("type", type); put("mono", mono); put("group", group); put("hint", hint)
        when (type) {
            CHECK -> put("value", on)
            ROWS -> {
                put("cols", JsonArray(cols.map { it.json() }))
                put("value", JsonArray(rows.map { r -> JsonObject(r.mapValues { JsonPrimitive(it.value) }) }))
                put("fixed", fixed)
            }
            else -> put("value", value)
        }
        if (options.isNotEmpty()) put("options", JsonArray(options.map { (v, l) -> buildJsonObject { put("v", v); put("l", l) } }))
    }

    companion object {
        const val TEXT = "text"
        const val SECRET = "secret"
        const val MULTI = "multi"
        const val CHOICE = "choice"
        const val DATE = "date"
        const val NUMBER = "number"
        const val CHECK = "check"
        const val ROWS = "rows"
        const val FILE = "file"
        /** A value shown but not typed: the alias of a key. */
        const val FIXED = "fixed"
    }
}

/** What a form sent back, by each [Ask.k]. */
internal class Given(private val o: JsonObject) {
    /** As typed, for passwords and anything where a space may count. */
    fun raw(k: String): String = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    fun s(k: String): String = raw(k).trim()
    fun i(k: String): Int = s(k).toIntOrNull() ?: 0
    fun b(k: String): Boolean = (o[k] as? JsonPrimitive)?.let { it.booleanOrNull ?: (it.contentOrNull == "true") } ?: false
    fun lines(k: String): List<String> = raw(k).lines().map { it.trim() }.filter { it.isNotEmpty() }
    fun rows(k: String): List<Map<String, String>> {
        val list = o[k] as? JsonArray ?: return emptyList()
        return list.mapNotNull { it as? JsonObject }.map { r -> r.mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() } }
    }
    fun day(k: String, label: String): Long = Days.millis(s(k), label)
    /** A number as written, without the spaces and dashes people group it with. */
    fun digits(k: String): String = s(k).filter { !it.isWhitespace() && it != '-' }
}

/** Dates as people write them. */
internal object Days {
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val ISO = Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""")
    private val NO_YEAR = Regex("""--(\d{1,2})-(\d{1,2})""")
    private val SLASHED = Regex("""(\d{1,2})[/.\-](\d{1,2})(?:[/.\-](\d{4}))?""")
    private val WORDED = Regex("""(\d{1,2})\s*([a-z]{3,9})\.?,?\s*(\d{4})?""")
    private val MONTH_YEAR = Regex("""([a-z]{3,9})\.?,?\s*(\d{4})""")
    private val MONTH_AND_YEAR = Regex("""(\d{1,2})\s*[/\-]\s*(\d{2}|\d{4})""")

    /**
     * Year, month and day from "20 Dec 1995", "20 Dec", "1995-12-20", "20/12/1995", "20/12", "Dec 1995" or
     * "1995". A part that isn't written is 0. null when it isn't a date.
     */
    fun read(text: String): Triple<Int, Int, Int>? {
        val t = text.trim().lowercase()
        if (t.isEmpty()) return null
        t.toIntOrNull()?.let { return if (it in 1000..9999) Triple(it, 0, 0) else null }
        ISO.matchEntire(t)?.let { m -> return real(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
        NO_YEAR.matchEntire(t)?.let { m -> return real(0, m.groupValues[1].toInt(), m.groupValues[2].toInt()) }
        SLASHED.matchEntire(t)?.let { m -> return real(m.groupValues[3].toIntOrNull() ?: 0, m.groupValues[2].toInt(), m.groupValues[1].toInt()) }
        WORDED.matchEntire(t)?.let { m ->
            val month = MONTHS.indexOfFirst { m.groupValues[2].startsWith(it) } + 1
            return real(m.groupValues[3].toIntOrNull() ?: 0, month, m.groupValues[1].toInt())
        }
        MONTH_YEAR.matchEntire(t)?.let { m ->
            val month = MONTHS.indexOfFirst { m.groupValues[1].startsWith(it) } + 1
            return if (month in 1..12) Triple(m.groupValues[2].toInt(), month, 0) else null
        }
        return null
    }

    private fun real(y: Int, m: Int, d: Int): Triple<Int, Int, Int>? {
        if (m !in 1..12 || d !in 1..31 || (y != 0 && y !in 1000..9999)) return null
        // Without a year, 29 Feb is a day someone can be born on.
        return runCatching { java.time.LocalDate.of(if (y == 0) 2000 else y, m, d) }.getOrNull()?.let { Triple(y, m, d) }
    }

    /** A whole date as the vault keeps it, 0 for none. Says what's wrong with one that can't be read. */
    fun millis(text: String, label: String): Long {
        if (text.isBlank()) return 0
        val (y, m, d) = read(text) ?: throw IllegalArgumentException("$label isn't a date. Write it like 20 Dec 2026.")
        if (y == 0 || m == 0 || d == 0) throw IllegalArgumentException("$label needs its day, month and year, like 20 Dec 2026.")
        return java.time.LocalDate.of(y, m, d).toEpochDay() * 86_400_000L
    }

    fun show(millis: Long): String = if (millis > 0) formatDate(millis) else ""

    /** Month and four-digit year from "08/29" or "08/2029"; 0 and 0 when blank. */
    fun monthYear(text: String, label: String): Pair<Int, Int> {
        if (text.isBlank()) return 0 to 0
        val m = MONTH_AND_YEAR.matchEntire(text.trim()) ?: throw IllegalArgumentException("$label isn't a month and year. Write it like 08/29.")
        val month = m.groupValues[1].toInt()
        if (month !in 1..12) throw IllegalArgumentException("$label has no month ${m.groupValues[1]}. Write it like 08/29.")
        val year = m.groupValues[2].toInt().let { if (it < 100) 2000 + it else it }
        return month to year
    }
}

/** The forms the C# app shows to add or change an item, and what saving one does. */
internal object Forms {
    private val WORDS = mapOf(
        "codes" to "2FA code", "recovery" to "2FA code", "logins" to "password", "cards" to "card", "banks" to "bank account", "upi" to "UPI app",
        "passcodes" to "passcode", "contacts" to "contact", "ids" to "ID", "vehicles" to "vehicle", "projects" to "project", "sets" to "env set",
        "keys" to "API key", "keystores" to "keystore",
    )

    private class Gone : IllegalStateException("It isn't in the vault any more.")

    private fun <T : Any> old(list: List<T>, id: String, idOf: (T) -> String): T? =
        if (id.isEmpty()) null else list.firstOrNull { idOf(it) == id } ?: throw Gone()

    fun of(state: AppState, kind: String, id: String): JsonObject {
        val word = WORDS[kind] ?: throw IllegalArgumentException("Nothing to fill in for $kind")
        val fields = asks(state, kind, id)
        val name = if (id.isEmpty()) "" else Lists.all(state, if (kind == "recovery") "codes" else kind).firstOrNull { it.id == id }?.title.orEmpty()
        return buildJsonObject {
            put("kind", kind); put("id", id); put("new", id.isEmpty())
            put("title", if (id.isEmpty()) "New $word" else name.ifBlank { word.replaceFirstChar { it.uppercase() } })
            put("fields", JsonArray(fields.map { it.json() }))
        }
    }

    private fun secret(k: String, label: String, value: String, group: String = "", hint: String = "") = Ask(k, label, Ask.SECRET, value, mono = true, group = group, hint = hint)
    private fun date(k: String, label: String, millis: Long, group: String = "") = Ask(k, label, Ask.DATE, Days.show(millis), group = group, hint = "20 Dec 2026")
    private fun notes(value: String) = Ask("notes", "Notes", Ask.MULTI, value)

    private fun asks(state: AppState, kind: String, id: String): List<Ask> {
        val v = state.vault
        return when (kind) {
            "codes", "recovery" -> {
                val e = old(v.entries.value, id) { it.id }
                listOfNotNull(
                    if (e == null) Ask("uri", "Setup link", value = "", mono = true, hint = "otpauth://…") else null,
                    Ask("issuer", "Service", value = e?.issuer.orEmpty()),
                    Ask("account", "Account", value = e?.account.orEmpty()),
                    secret("secret", "Key", e?.secret.orEmpty()),
                    Ask("type", "Kind", Ask.CHOICE, (e?.type ?: OtpType.TOTP).name, options = listOf("TOTP" to "Changes with time", "HOTP" to "Counts up"), group = "More"),
                    Ask("algorithm", "Algorithm", Ask.CHOICE, (e?.algorithm ?: OtpAlgorithm.SHA1).name, options = OtpAlgorithm.entries.map { it.name to it.label }, group = "More"),
                    Ask("digits", "Digits", Ask.NUMBER, "${e?.digits ?: 6}", group = "More"),
                    Ask("period", "Seconds", Ask.NUMBER, "${e?.period ?: 30}", group = "More"),
                    Ask("backup", "Recovery codes", Ask.MULTI, e?.backupCodes.orEmpty().joinToString("\n") { it.code }, mono = true, group = "Recovery"),
                    Ask("tags", "Tags", value = e?.tags.orEmpty().joinToString(", "), group = "More"),
                )
            }
            "logins" -> {
                val l = old(v.logins.value, id) { it.id }
                listOf(
                    Ask("name", "Name", value = l?.name.orEmpty()),
                    Ask("url", "Website", value = l?.url.orEmpty(), hint = "example.com"),
                    Ask("username", "Username", value = l?.username.orEmpty()),
                    secret("password", "Password", l?.password.orEmpty()),
                    secret("totp", "2FA key", l?.totp.orEmpty(), group = "More"),
                    Ask("moreUrls", "Also on", Ask.MULTI, l?.moreUrls.orEmpty().joinToString("\n"), group = "More"),
                    notes(l?.notes.orEmpty()),
                )
            }
            "cards" -> {
                val c = old(v.cards.value, id) { it.id }
                listOf(
                    Ask("name", "Name", value = c?.name.orEmpty(), hint = "Travel card"),
                    Ask("bank", "Bank", value = c?.bank.orEmpty()),
                    Ask("kind", "Kind", Ask.CHOICE, c?.kind ?: "credit", options = CardKinds.all),
                    secret("number", "Number", c?.number.orEmpty()),
                    Ask("holder", "Name on card", value = c?.holder.orEmpty()),
                    Ask("expiry", "Expires", value = Lists.expiry(c?.expMonth ?: 0, c?.expYear ?: 0), hint = "08/29"),
                    Ask("from", "Valid from", value = Lists.expiry(c?.fromMonth ?: 0, c?.fromYear ?: 0), hint = "08/24", group = "More"),
                    secret("cvv", "CVV", c?.cvv.orEmpty()),
                    secret("pin", "PIN", c?.pin.orEmpty()),
                    Ask("network", "Network", Ask.CHOICE, c?.network.orEmpty(), options = listOf("" to "Read from the number") + CardNetwork.entries.map { it.id to it.label }, group = "More"),
                    Ask("contact", "If lost, call", value = c?.contact.orEmpty(), group = "More"),
                    notes(c?.notes.orEmpty()),
                )
            }
            "banks" -> {
                val b = old(v.bankAccounts.value, id) { it.id }
                listOf(
                    Ask("name", "Name", value = b?.name.orEmpty(), hint = "Salary account"),
                    Ask("bank", "Bank", value = b?.bank.orEmpty()),
                    Ask("holder", "Holder", value = b?.holder.orEmpty()),
                    secret("number", "Account number", b?.number.orEmpty()),
                    Ask("ifsc", "IFSC", value = b?.ifsc.orEmpty(), mono = true),
                    Ask("branch", "Branch", value = b?.branch.orEmpty()),
                    Ask("kind", "Kind", Ask.CHOICE, b?.kind ?: "savings", options = AccountKinds.all),
                    Ask("upi", "UPI ID", value = b?.upi.orEmpty(), group = "More"),
                    secret("customerId", "Customer ID", b?.customerId.orEmpty(), group = "More"),
                    Ask("micr", "MICR", value = b?.micr.orEmpty(), mono = true, group = "More"),
                    Ask("swift", "SWIFT", value = b?.swift.orEmpty(), mono = true, group = "More"),
                    Ask("phone", "Phone", value = b?.phone.orEmpty(), group = "More"),
                    Ask("email", "Email", value = b?.email.orEmpty(), group = "More"),
                    Ask("contact", "Contact", value = b?.contact.orEmpty(), group = "More"),
                    notes(b?.notes.orEmpty()),
                )
            }
            "upi" -> {
                val u = old(v.upiApps.value, id) { it.id }
                listOf(
                    Ask("app", "App", value = u?.app.orEmpty(), hint = "Google Pay"),
                    Ask("name", "Name", value = u?.name.orEmpty()),
                    Ask("holder", "Holder", value = u?.holder.orEmpty()),
                    Ask("bankName", "Bank", value = u?.bankName.orEmpty()),
                    Ask("phone", "Phone", value = u?.phone.orEmpty()),
                    Ask("email", "Email", value = u?.email.orEmpty()),
                    Ask("upiIds", "UPI IDs", Ask.ROWS, cols = listOf(Ask("address", "UPI ID", mono = true), Ask("bank", "Bank"), Ask("pin", "UPI PIN", Ask.SECRET, mono = true)),
                        rows = u?.upiIds.orEmpty().map { mapOf("address" to it.address, "bank" to it.bank, "pin" to it.pin) }),
                    Ask("upiNumbers", "UPI numbers", Ask.MULTI, u?.upiNumbers.orEmpty().joinToString("\n"), mono = true, group = "More"),
                    secret("appPin", "App passcode", u?.appPin.orEmpty()),
                    Ask("contact", "Contact", value = u?.contact.orEmpty(), group = "More"),
                    notes(u?.notes.orEmpty()),
                )
            }
            "passcodes" -> {
                val p = old(v.passcodes.value, id) { it.id }
                listOf(
                    Ask("app", "App", value = p?.app.orEmpty()),
                    Ask("account", "Account", value = p?.account.orEmpty()),
                    Ask("url", "Website", value = p?.url.orEmpty()),
                    Ask("codes", "Passcodes", Ask.ROWS, cols = listOf(Ask("label", "What it's called", hint = "MPIN"), Ask("code", "Passcode", Ask.SECRET, mono = true)),
                        rows = p?.codes.orEmpty().map { mapOf("label" to it.label, "code" to it.code) }),
                    notes(p?.notes.orEmpty()),
                )
            }
            "contacts" -> {
                val c = old(v.contacts.value, id) { it.id }
                fun many(k: String, label: String, list: List<Labeled>, what: String, kindHint: String) = Ask(k, label, Ask.ROWS,
                    cols = listOf(Ask("value", what), Ask("type", "Kind", hint = kindHint)), rows = list.map { mapOf("value" to it.value, "type" to it.type) })
                listOf(
                    Ask("first", "First name", value = c?.first.orEmpty()),
                    Ask("last", "Last name", value = c?.last.orEmpty()),
                    Ask("nickname", "Nickname", value = c?.nickname.orEmpty(), group = "More"),
                    Ask("prefix", "Prefix", value = c?.prefix.orEmpty(), group = "More"),
                    Ask("middle", "Middle name", value = c?.middle.orEmpty(), group = "More"),
                    Ask("suffix", "Suffix", value = c?.suffix.orEmpty(), group = "More"),
                    many("phones", "Phones", c?.phones.orEmpty(), "Phone", "Mobile"),
                    many("emails", "Emails", c?.emails.orEmpty(), "Email", "Home"),
                    many("addresses", "Addresses", c?.addresses.orEmpty(), "Address", "Home"),
                    Ask("company", "Company", value = c?.company.orEmpty()),
                    Ask("jobTitle", "Job title", value = c?.jobTitle.orEmpty()),
                    Ask("department", "Department", value = c?.department.orEmpty(), group = "More"),
                    Ask("birthday", "Birthday", Ask.DATE, c?.birthday?.show().orEmpty(), hint = "20 Dec 1995, or 20 Dec"),
                    many("websites", "Websites", c?.websites.orEmpty(), "Website", "Work"),
                    Ask("starred", "Starred", Ask.CHECK, on = c?.starred == true),
                    notes(c?.notes.orEmpty()),
                )
            }
            "ids" -> {
                val d = old(v.idDocs.value, id) { it.id }
                listOf(
                    Ask("kind", "Kind", Ask.CHOICE, d?.kind ?: IdKinds.AADHAAR, options = IdKinds.all.map { it.id to it.label }),
                    Ask("label", "Name", value = d?.label.orEmpty(), hint = "Dad's passport"),
                    secret("number", "Number", d?.number.orEmpty()),
                    Ask("name", "Name on it", value = d?.name.orEmpty()),
                    date("dob", "Born", d?.dob ?: 0),
                    Ask("gender", "Gender", Ask.CHOICE, d?.gender.orEmpty(), options = listOf("" to "Not said", "Male" to "Male", "Female" to "Female", "Transgender" to "Transgender")),
                    Ask("relation", "Relation on it", value = d?.relation.orEmpty(), group = "More"),
                    Ask("address", "Address", Ask.MULTI, d?.address.orEmpty()),
                    Ask("issuer", "Issued by", value = d?.issuer.orEmpty()),
                    date("issuedOn", "Issued on", d?.issuedOn ?: 0),
                    date("validTill", "Valid till", d?.validTill ?: 0),
                    Ask("more", "More on it", Ask.ROWS, cols = listOf(Ask("label", "What"), Ask("value", "Value")), rows = d?.more.orEmpty().map { mapOf("label" to it.label, "value" to it.value) }, group = "More"),
                    notes(d?.notes.orEmpty()),
                )
            }
            "vehicles" -> {
                val x = old(v.vehicles.value, id) { it.id }
                listOf(
                    Ask("number", "Number", value = x?.number.orEmpty(), mono = true, hint = "TN 01 AB 1234"),
                    Ask("kind", "Kind", Ask.CHOICE, x?.kind ?: "car", options = VehicleKinds.all),
                    Ask("maker", "Maker", value = x?.maker.orEmpty()),
                    Ask("model", "Model", value = x?.model.orEmpty()),
                    Ask("variant", "Variant", value = x?.variant.orEmpty()),
                    Ask("colour", "Colour", value = x?.colour.orEmpty()),
                    Ask("fuel", "Fuel", Ask.CHOICE, x?.fuel.orEmpty(), options = listOf("" to "Not said") + VehicleKinds.fuels),
                    Ask("year", "Year", Ask.NUMBER, x?.year?.takeIf { it > 0 }?.toString().orEmpty()),
                    Ask("owner", "Owner", value = x?.owner.orEmpty(), group = "Registration"),
                    Ask("rto", "RTO", value = x?.rto.orEmpty(), group = "Registration"),
                    date("regDate", "Registered on", x?.regDate ?: 0, "Registration"),
                    date("regValidTill", "Registration till", x?.regValidTill ?: 0, "Registration"),
                    secret("chassis", "Chassis", x?.chassis.orEmpty(), "Registration"),
                    secret("engine", "Engine", x?.engine.orEmpty(), "Registration"),
                    Ask("insurer", "Insurer", value = x?.insurer.orEmpty(), group = "Insurance"),
                    Ask("policyNumber", "Policy", value = x?.policyNumber.orEmpty(), mono = true, group = "Insurance"),
                    Ask("policyType", "Cover", Ask.CHOICE, x?.policyType.orEmpty(), options = listOf("" to "Not said") + VehicleKinds.policyTypes.map { it to it }, group = "Insurance"),
                    date("insuredFrom", "Insured from", x?.insuredFrom ?: 0, "Insurance"),
                    date("insuredTill", "Insured till", x?.insuredTill ?: 0, "Insurance"),
                    Ask("pucNumber", "PUC number", value = x?.pucNumber.orEmpty(), mono = true, group = "Papers"),
                    date("pucTill", "PUC till", x?.pucTill ?: 0, "Papers"),
                    date("taxTill", "Tax till", x?.taxTill ?: 0, "Papers"),
                    date("fitnessTill", "Fitness till", x?.fitnessTill ?: 0, "Papers"),
                    Ask("fastagBank", "FASTag bank", value = x?.fastagBank.orEmpty(), group = "Papers"),
                    Ask("fastagId", "FASTag ID", value = x?.fastagId.orEmpty(), mono = true, group = "Papers"),
                    notes(x?.notes.orEmpty()),
                )
            }
            "projects" -> {
                val p = old(v.projects.value, id) { it.id }
                listOf(Ask("name", "Name", value = p?.name.orEmpty()), Ask("repo", "Repository", value = p?.repo.orEmpty(), mono = true, hint = "owner/name"), notes(p?.notes.orEmpty()))
            }
            "sets" -> {
                val s = old(v.envFiles.value, id) { it.id }
                listOf(
                    Ask("project", "Name", value = s?.project.orEmpty()),
                    Ask("environment", "Environment", value = s?.environment.orEmpty(), hint = "production"),
                    Ask("projectId", "Project", Ask.CHOICE, s?.projectId.orEmpty(), options = listOf("" to "None") + v.projects.value.sortedBy { it.name.lowercase() }.map { it.id to it.name }),
                    Ask("values", "Values", Ask.MULTI, EnvParser.format(s?.entries.orEmpty().filter { !it.gone && it.key.isNotBlank() }), mono = true, hint = "NAME=value"),
                )
            }
            "keys" -> {
                val k = old(v.apiKeys.value, id) { it.id }
                listOf(
                    Ask("name", "Name", value = k?.name.orEmpty()),
                    Ask("service", "Service", value = k?.service.orEmpty(), hint = "OpenAI"),
                    Ask("kind", "Kind", Ask.CHOICE, k?.kind ?: "key", options = listOf("key" to "API key", "token" to "Access token")),
                    secret("key", "Key", k?.key.orEmpty()),
                    Ask("keyId", "Key ID", value = k?.keyId.orEmpty(), mono = true, group = "More"),
                    secret("secret", "Secret", k?.secret.orEmpty(), group = "More"),
                    Ask("envName", "Name in .env", value = k?.envName.orEmpty(), mono = true, hint = "OPENAI_API_KEY"),
                    Ask("scope", "Scope", value = k?.scope.orEmpty(), hint = "live"),
                    Ask("url", "Website", value = k?.url.orEmpty(), group = "More"),
                    date("expiresAt", "Expires", k?.expiresAt ?: 0),
                    notes(k?.notes.orEmpty()),
                )
            }
            "keystores" -> {
                val k = old(v.keystores.value, id) { it.id }
                if (k == null) listOf(
                    Ask("file", "File", Ask.FILE, hint = ".jks, .keystore, .p12 or .pfx"),
                    Ask("name", "Name", hint = "Play upload key"),
                    secret("storePassword", "Store password", ""),
                    secret("keyPassword", "Key password", "", hint = "When the key has its own"),
                    notes(""),
                ) else listOf(
                    Ask("name", "Name", value = k.name),
                    secret("storePassword", "Store password", k.storePassword),
                    Ask("aliases", "Keys", Ask.ROWS, fixed = true, cols = listOf(Ask("alias", "Alias", Ask.FIXED, mono = true), Ask("keyPassword", "Key password", Ask.SECRET, mono = true)),
                        rows = k.aliases.filter { it.isKey }.map { mapOf("alias" to it.alias, "keyPassword" to it.keyPassword) }),
                    notes(k.notes),
                )
            }
            else -> throw IllegalArgumentException("Nothing to fill in for $kind")
        }
    }

    /** Saves what a form sent; the item's id. Throws with the reason when something in it is wrong. */
    fun save(state: AppState, kind: String, id: String, g: Given): String {
        val v = state.vault
        fun need(value: String, why: String): String = value.ifBlank { throw IllegalArgumentException(why) }
        return when (kind) {
            "codes", "recovery" -> {
                val old = old(v.entries.value, id) { it.id }
                val type = runCatching { OtpType.valueOf(g.s("type")) }.getOrDefault(OtpType.TOTP)
                val algorithm = runCatching { OtpAlgorithm.valueOf(g.s("algorithm")) }.getOrDefault(OtpAlgorithm.SHA1)
                val digits = g.i("digits").takeIf { it in 4..10 } ?: 6
                val period = g.i("period").takeIf { it in 1..600 } ?: 30
                val codes = BackupCodes.parse(g.raw("backup")).distinct()
                val tags = g.s("tags").split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                fun key(): String {
                    val k = g.s("secret")
                    if (k.isEmpty() || !Base32.isValid(k)) throw IllegalArgumentException("The key isn't one a 2FA app can use: it's the letters A to Z and the digits 2 to 7.")
                    return k
                }
                if (old == null) {
                    val link = g.s("uri")
                    val draft = if (link.isNotEmpty()) OtpUri.parse(link) ?: throw IllegalArgumentException("That isn't a setup link. One starts with otpauth://")
                    else OtpDraft(g.s("issuer"), g.s("account"), key(), type, algorithm, digits, period)
                    if (draft.issuer.isBlank() && draft.account.isBlank()) throw IllegalArgumentException("Say which service or account the code is for.")
                    val made = v.add(listOf(draft)).added.firstOrNull() ?: throw IllegalStateException("That account's code is already in the vault.")
                    if (codes.isNotEmpty() || tags.isNotEmpty()) v.update(made.copy(backupCodes = codes.map { BackupCode(it) }, tags = tags))
                    made.id
                } else {
                    if (g.s("issuer").isBlank() && g.s("account").isBlank()) throw IllegalArgumentException("Say which service or account the code is for.")
                    val was = old.backupCodes.associateBy { it.code }
                    v.update(old.copy(issuer = g.s("issuer"), account = g.s("account"), secret = Base32.normalize(key()), type = type, algorithm = algorithm, digits = digits, period = period,
                        backupCodes = codes.map { was[it] ?: BackupCode(it) }, tags = tags))
                    old.id
                }
            }
            "logins" -> {
                val old = old(v.logins.value, id) { it.id }
                val url = g.s("url")
                val name = g.s("name").ifBlank { LoginItem(name = "", url = url).host() }
                need(name, "Give it a name or a website.")
                v.saveLogin((old ?: LoginItem(name = name)).copy(name = name, url = url, username = g.s("username"), password = g.raw("password"), totp = g.s("totp").replace(" ", ""),
                    moreUrls = g.lines("moreUrls"), notes = g.s("notes"))).id
            }
            "cards" -> {
                val old = old(v.cards.value, id) { it.id }
                val (month, year) = Days.monthYear(g.s("expiry"), "Expires")
                val (fromMonth, fromYear) = Days.monthYear(g.s("from"), "Valid from")
                val kind = g.s("kind").ifBlank { "credit" }
                if (g.s("name").isBlank() && g.s("bank").isBlank() && g.digits("number").isBlank()) throw IllegalArgumentException("Give the card a name, a bank or its number.")
                val c = (old ?: CardItem()).copy(name = g.s("name"), bank = g.s("bank"), kind = kind, number = g.digits("number"), holder = g.s("holder"), expMonth = month, expYear = year,
                    fromMonth = fromMonth, fromYear = fromYear, cvv = g.s("cvv"), pin = g.s("pin"), network = g.s("network"), contact = g.s("contact"), notes = g.s("notes"),
                    kinds = old?.kinds.orEmpty().takeIf { it.size > 1 && kind in it }.orEmpty())
                v.saveCard(c).id
            }
            "banks" -> {
                val old = old(v.bankAccounts.value, id) { it.id }
                if (g.s("name").isBlank() && g.s("bank").isBlank()) throw IllegalArgumentException("Give the account a name or its bank.")
                v.saveBankAccount((old ?: BankAccountItem()).copy(name = g.s("name"), bank = g.s("bank"), holder = g.s("holder"), number = g.digits("number"), ifsc = g.s("ifsc").uppercase(),
                    branch = g.s("branch"), kind = g.s("kind").ifBlank { "savings" }, upi = g.s("upi"), customerId = g.s("customerId"), micr = g.s("micr"), swift = g.s("swift").uppercase(),
                    phone = g.s("phone"), email = g.s("email"), contact = g.s("contact"), notes = g.s("notes"))).id
            }
            "upi" -> {
                val old = old(v.upiApps.value, id) { it.id }
                if (g.s("app").isBlank() && g.s("name").isBlank()) throw IllegalArgumentException("Say which app it is.")
                val ids = g.rows("upiIds").map { UpiId(address = it["address"].orEmpty().trim(), bank = it["bank"].orEmpty().trim(), pin = it["pin"].orEmpty().trim()) }
                    .filter { it.address.isNotEmpty() || it.pin.isNotEmpty() }
                v.saveUpiApp((old ?: UpiAppItem()).copy(app = g.s("app"), name = g.s("name"), holder = g.s("holder"), bankName = g.s("bankName"), phone = g.s("phone"), email = g.s("email"),
                    upiIds = ids, upiNumbers = g.lines("upiNumbers"), appPin = g.s("appPin"), contact = g.s("contact"), notes = g.s("notes"))).id
            }
            "passcodes" -> {
                val old = old(v.passcodes.value, id) { it.id }
                need(g.s("app"), "Say which app the passcode is for.")
                val codes = g.rows("codes").map { Passcode(label = it["label"].orEmpty().trim(), code = it["code"].orEmpty().trim()) }.filter { it.code.isNotEmpty() }
                v.savePasscode((old ?: PasscodeItem()).copy(app = g.s("app"), account = g.s("account"), url = g.s("url"), codes = codes, notes = g.s("notes"))).id
            }
            "contacts" -> {
                val old = old(v.contacts.value, id) { it.id }
                fun many(k: String) = g.rows(k).map { Labeled(value = it["value"].orEmpty().trim(), type = it["type"].orEmpty().trim()) }.filter { it.value.isNotEmpty() }
                val born = g.s("birthday").takeIf { it.isNotEmpty() }?.let { text ->
                    val (y, m, d) = Days.read(text) ?: throw IllegalArgumentException("Birthday isn't a date. Write it like 20 Dec 1995, or 20 Dec.")
                    if (m == 0 || d == 0) throw IllegalArgumentException("Birthday needs its day and month, like 20 Dec.")
                    ContactDate(month = m, day = d, year = y, type = old?.birthday?.type.orEmpty())
                }
                val c = (old ?: ContactItem()).copy(prefix = g.s("prefix"), first = g.s("first"), middle = g.s("middle"), last = g.s("last"), suffix = g.s("suffix"), nickname = g.s("nickname"),
                    phones = many("phones"), emails = many("emails"), addresses = many("addresses"), company = g.s("company"), department = g.s("department"), jobTitle = g.s("jobTitle"),
                    birthday = born, websites = many("websites"), starred = g.b("starred"), notes = g.s("notes"))
                if (c.name.isBlank() && c.nickname.isBlank() && c.company.isBlank() && c.phones.isEmpty() && c.emails.isEmpty()) throw IllegalArgumentException("Give the contact a name, a phone or an email.")
                v.saveContact(c).id
            }
            "ids" -> {
                val old = old(v.idDocs.value, id) { it.id }
                val more = g.rows("more").map { IdField(it["label"].orEmpty().trim(), it["value"].orEmpty().trim()) }.filter { it.label.isNotEmpty() && it.value.isNotEmpty() }
                if (g.s("number").isBlank() && g.s("name").isBlank() && g.s("label").isBlank()) throw IllegalArgumentException("Give the ID its number or the name on it.")
                v.saveIdDoc((old ?: IdDocItem()).copy(kind = g.s("kind").ifBlank { IdKinds.OTHER }, label = g.s("label"), number = g.s("number"), name = g.s("name"), dob = g.day("dob", "Born"),
                    gender = g.s("gender"), relation = g.s("relation"), address = g.s("address"), issuer = g.s("issuer"), issuedOn = g.day("issuedOn", "Issued on"),
                    validTill = g.day("validTill", "Valid till"), more = more, notes = g.s("notes"))).id
            }
            "vehicles" -> {
                val old = old(v.vehicles.value, id) { it.id }
                if (g.s("number").isBlank() && g.s("maker").isBlank() && g.s("model").isBlank()) throw IllegalArgumentException("Give the vehicle its number, or its maker and model.")
                v.saveVehicle((old ?: VehicleItem()).copy(number = g.s("number").uppercase(), kind = g.s("kind").ifBlank { "car" }, maker = g.s("maker"), model = g.s("model"), variant = g.s("variant"),
                    colour = g.s("colour"), fuel = g.s("fuel"), year = g.i("year"), owner = g.s("owner"), rto = g.s("rto"), regDate = g.day("regDate", "Registered on"),
                    regValidTill = g.day("regValidTill", "Registration till"), chassis = g.s("chassis"), engine = g.s("engine"), insurer = g.s("insurer"), policyNumber = g.s("policyNumber"),
                    policyType = g.s("policyType"), insuredFrom = g.day("insuredFrom", "Insured from"), insuredTill = g.day("insuredTill", "Insured till"), pucNumber = g.s("pucNumber"),
                    pucTill = g.day("pucTill", "PUC till"), taxTill = g.day("taxTill", "Tax till"), fitnessTill = g.day("fitnessTill", "Fitness till"), fastagBank = g.s("fastagBank"),
                    fastagId = g.s("fastagId"), notes = g.s("notes"))).id
            }
            "projects" -> {
                val old = old(v.projects.value, id) { it.id }
                val name = need(g.s("name"), "Give the project a name.")
                v.saveProject((old ?: ProjectItem(name = name)).copy(name = name, repo = g.s("repo"), notes = g.s("notes"))).id
            }
            "sets" -> {
                val old = old(v.envFiles.value, id) { it.id }
                val name = need(g.s("project"), "Give the set a name.")
                val read = EnvParser.parse(g.raw("values"))
                if (read.skipped.isNotEmpty()) throw IllegalArgumentException(
                    (if (read.skipped.size == 1) "Line ${read.skipped.first()} isn't" else "Lines ${read.skipped.joinToString(", ")} aren't") + " NAME=value.")
                // A value keeps what was known about it (shown plain, where it goes); what the text can't say isn't lost.
                val was = old?.entries.orEmpty().associateBy { it.key }
                val entries = read.entries.map { e -> was[e.key]?.copy(value = e.value, comment = e.comment, gone = false) ?: e }
                v.saveEnv((old ?: EnvFile(project = name, environment = "", entries = emptyList())).copy(project = name, environment = g.s("environment"), projectId = g.s("projectId"), entries = entries)).id
            }
            "keys" -> {
                val old = old(v.apiKeys.value, id) { it.id }
                val key = need(g.s("key"), "Paste the key.")
                val name = g.s("name").ifBlank { g.s("service") }
                need(name, "Give the key a name or its service.")
                v.saveApiKey((old ?: ApiKeyItem(name = name, key = key)).copy(name = name, service = g.s("service"), kind = g.s("kind").ifBlank { "key" }, key = key, keyId = g.s("keyId"),
                    secret = g.s("secret"), envName = g.s("envName"), scope = g.s("scope"), url = g.s("url"), expiresAt = g.day("expiresAt", "Expires"), notes = g.s("notes"))).id
            }
            "keystores" -> {
                val old = old(v.keystores.value, id) { it.id }
                if (old == null) newKeystore(state, g) else {
                    val name = need(g.s("name"), "Give the keystore a name.")
                    val store = g.raw("storePassword")
                    val typed = g.rows("aliases").associate { it["alias"].orEmpty() to it["keyPassword"].orEmpty() }
                    var aliases = old.aliases.map { a -> if (a.isKey && a.alias in typed) a.copy(keyPassword = typed.getValue(a.alias)) else a }
                    // A changed password has to open the file, or the vault would keep one that doesn't.
                    if (old.format in listOf("JKS", "PKCS12") && (store != old.storePassword || aliases != old.aliases)) {
                        when (val r = KeystoreReader.read(Vault.unb64(old.file), store, aliases.filter { it.keyPassword.isNotEmpty() }.associate { it.alias to it.keyPassword })) {
                            is KeystoreRead.Opened -> {
                                if (r.needKeyPassword.isNotEmpty()) throw IllegalArgumentException("The key password doesn't open ${r.needKeyPassword.joinToString(", ")}.")
                                aliases = r.aliases
                            }
                            KeystoreRead.WrongPassword -> throw IllegalArgumentException("That store password doesn't open ${old.fileName}.")
                            is KeystoreRead.Unreadable -> throw IllegalArgumentException("${old.fileName} couldn't be read: ${r.message}")
                        }
                    }
                    v.saveKeystore(old.copy(name = name, storePassword = store, aliases = aliases, notes = g.s("notes"))).id
                }
            }
            else -> throw IllegalArgumentException("Nothing to save for $kind")
        }
    }

    /** A keystore file from this computer, opened with its passwords and kept whole. */
    private fun newKeystore(state: AppState, g: Given): String {
        val path = g.s("file").ifBlank { throw IllegalArgumentException("Pick the keystore file.") }
        val file = File(path)
        if (!file.isFile) throw IllegalArgumentException("${file.name} isn't there any more.")
        if (file.length() > 4L * 1024 * 1024) throw IllegalArgumentException("${file.name} is ${file.length() / (1024 * 1024)} MB: too big to be a keystore.")
        val bytes = try { file.readBytes() } catch (e: java.io.IOException) { throw IllegalArgumentException("${file.name} couldn't be read: ${e.message ?: "no reason given"}") }
        val store = g.raw("storePassword")
        val own = g.raw("keyPassword")
        fun read(keys: Map<String, String>): KeystoreRead.Opened = when (val r = KeystoreReader.read(bytes, store, keys)) {
            is KeystoreRead.Opened -> r
            KeystoreRead.WrongPassword -> throw IllegalArgumentException("That store password doesn't open ${file.name}.")
            is KeystoreRead.Unreadable -> throw IllegalArgumentException("${file.name} couldn't be read: ${r.message}")
        }
        var opened = read(emptyMap())
        if (opened.needKeyPassword.isNotEmpty()) {
            if (own.isEmpty()) throw IllegalArgumentException("${opened.needKeyPassword.joinToString(", ")} has its own key password. Type it under Key password.")
            opened = read(opened.needKeyPassword.associateWith { own })
            if (opened.needKeyPassword.isNotEmpty()) throw IllegalArgumentException("The key password doesn't open ${opened.needKeyPassword.joinToString(", ")}.")
        }
        val name = g.s("name").ifBlank { file.nameWithoutExtension }
        return state.vault.saveKeystore(KeystoreItem(name = name, fileName = file.name, format = opened.format.ifBlank { keystoreFormatOf(bytes) }, file = Vault.b64(bytes),
            storePassword = store, aliases = opened.aliases, notes = g.s("notes"))).id
    }

    /** Moves items to the bin; how many went. A project's sets and keys stay, unlinked. */
    fun delete(state: AppState, kind: String, ids: List<String>): Int {
        val v = state.vault
        if (ids.isEmpty()) return 0
        if (kind == "projects") ids.forEach { v.deleteProject(it) } else v.deleteAll(ids)
        return ids.size
    }

    fun bin(state: AppState): JsonArray = JsonArray(state.vault.binEntries().map { b ->
        buildJsonObject { put("id", b.id); put("type", b.type); put("title", b.title); put("detail", b.detail); put("at", b.at) }
    })
}
