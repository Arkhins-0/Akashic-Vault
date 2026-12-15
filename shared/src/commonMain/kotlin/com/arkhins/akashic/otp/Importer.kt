package com.arkhins.akashic.otp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * Reads 2FA accounts from what other apps export:
 * - a list of `otpauth://` links, one per line (most apps, Bitwarden, KeePassXC, ...)
 * - Google Authenticator transfer links (`otpauth-migration://`)
 * - Aegis JSON export (unencrypted)
 * - 2FAS JSON backup (unencrypted)
 * - any other JSON holding `otpauth://` strings
 */
object Importer {

    sealed interface Result {
        data class Found(val drafts: List<OtpDraft>, val source: String) : Result
        data class Problem(val message: String) : Result
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun read(text: String): Result {
        val t = text.trim().removePrefix("﻿")
        if (t.isEmpty()) return Result.Problem("There's nothing to import.")
        if (t.startsWith("{") || t.startsWith("[")) {
            val element = runCatching { json.parseToJsonElement(t) }.getOrNull()
                ?: return Result.Problem("This file isn't valid JSON.")
            return readJson(element)
        }
        return readLines(t)
    }

    private fun readLines(t: String): Result {
        val drafts = mutableListOf<OtpDraft>()
        var sawGoogle = false
        for (line in t.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            when {
                GoogleMigration.isMigrationUri(line) -> {
                    sawGoogle = true
                    GoogleMigration.parse(line)?.let { drafts += it.drafts }
                }
                else -> OtpUri.parse(line)?.let(drafts::add)
            }
        }
        if (drafts.isEmpty()) return Result.Problem("No 2FA codes found. Paste otpauth:// links, one per line.")
        return Result.Found(drafts, if (sawGoogle) "Google Authenticator" else "otpauth links")
    }

    private fun readJson(root: JsonElement): Result {
        val obj = root as? JsonObject

        // Aegis
        val db = obj?.get("db")
        if (obj != null && db != null && obj["header"] != null) {
            if (db is JsonPrimitive) return Result.Problem("This Aegis export is encrypted. Export it again without encryption.")
            return found(readAegis(db.jsonObject), "Aegis")
        }

        // 2FAS
        if (obj != null && (obj["services"] != null || obj["servicesEncrypted"] != null)) {
            val services = obj["services"]?.jsonArray.orEmpty()
            if (services.isEmpty() && obj["servicesEncrypted"] != null) {
                return Result.Problem("This 2FAS backup is encrypted. Export it again without a password.")
            }
            return found(read2fas(services), "2FAS")
        }

        // Anything else: collect otpauth strings wherever they are.
        val uris = mutableListOf<String>()
        collectStrings(root, uris)
        val drafts = uris.mapNotNull { s ->
            when {
                GoogleMigration.isMigrationUri(s) -> GoogleMigration.parse(s)?.drafts
                else -> OtpUri.parse(s)?.let(::listOf)
            }
        }.flatten()
        return found(drafts, "file")
    }

    private fun found(drafts: List<OtpDraft>, source: String): Result =
        if (drafts.isEmpty()) Result.Problem("No 2FA codes found in this $source export.")
        else Result.Found(drafts, source)

    private fun readAegis(db: JsonObject): List<OtpDraft> =
        db["entries"]?.jsonArray.orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val type = when (o.str("type")?.lowercase()) {
                "totp" -> OtpType.TOTP
                "hotp" -> OtpType.HOTP
                else -> return@mapNotNull null // steam, motp, yandex: not supported yet
            }
            val info = o["info"] as? JsonObject ?: return@mapNotNull null
            val secret = info.str("secret")?.let(Base32::normalize)?.takeIf(Base32::isValid) ?: return@mapNotNull null
            OtpDraft(
                issuer = o.str("issuer").orEmpty(),
                account = o.str("name").orEmpty(),
                secret = secret,
                type = type,
                algorithm = algorithm(info.str("algo")),
                digits = info.int("digits") ?: 6,
                period = info.int("period") ?: 30,
                counter = info.long("counter") ?: 0,
            )
        }

    private fun read2fas(services: List<JsonElement>): List<OtpDraft> = services.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val secret = o.str("secret")?.let(Base32::normalize)?.takeIf(Base32::isValid) ?: return@mapNotNull null
        val otp = o["otp"] as? JsonObject
        val type = when (otp?.str("tokenType")?.uppercase()) {
            null, "TOTP" -> OtpType.TOTP
            "HOTP" -> OtpType.HOTP
            else -> return@mapNotNull null
        }
        OtpDraft(
            issuer = otp?.str("issuer")?.takeIf { it.isNotBlank() } ?: o.str("name").orEmpty(),
            account = otp?.str("account").orEmpty(),
            secret = secret,
            type = type,
            algorithm = algorithm(otp?.str("algorithm")),
            digits = otp?.int("digits") ?: 6,
            period = otp?.int("period") ?: 30,
            counter = otp?.long("counter") ?: 0,
        )
    }

    private fun algorithm(s: String?) = when (s?.uppercase()?.replace("-", "")) {
        "SHA256" -> OtpAlgorithm.SHA256
        "SHA512" -> OtpAlgorithm.SHA512
        else -> OtpAlgorithm.SHA1
    }

    private fun collectStrings(e: JsonElement, out: MutableList<String>) {
        when (e) {
            is JsonObject -> e.values.forEach { collectStrings(it, out) }
            is JsonArray -> e.forEach { collectStrings(it, out) }
            is JsonPrimitive -> e.contentOrNull?.takeIf { it.startsWith("otpauth", ignoreCase = true) }?.let(out::add)
        }
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(k: String) = (this[k] as? JsonPrimitive)?.longOrNull
}
