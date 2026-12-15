package com.arkhins.akashic.logins

import com.arkhins.akashic.vault.LoginItem

/**
 * Reads password exports in CSV form:
 * - Chrome / Edge / Brave: name,url,username,password,note
 * - Bitwarden: folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
 * - Firefox: url,username,password,httpRealm,formActionOrigin,guid,...
 * - anything else with recognisable column names
 */
object LoginImport {

    sealed interface Result {
        data class Found(val logins: List<LoginItem>, val source: String) : Result
        data class Problem(val message: String) : Result
    }

    fun read(text: String): Result {
        val rows = Csv.parse(text.removePrefix("﻿"))
        if (rows.size < 2) return Result.Problem("This file has no logins in it.")
        val header = rows.first().map { it.trim().lowercase() }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }

        val name = col("name", "title")
        val url = col("login_uri", "url", "website", "web site", "uri", "origin")
        val user = col("login_username", "username", "user name", "login", "email")
        val pass = col("login_password", "password")
        val notes = col("notes", "note", "extra", "comments")
        val totp = col("login_totp", "totp", "otpauth", "2fa", "one-time password")
        val type = col("type")
        if (pass == null || (url == null && name == null && user == null)) {
            return Result.Problem("These columns weren't recognised. Export from Chrome, Bitwarden or Firefox as CSV.")
        }
        val source = when {
            header.contains("login_password") -> "Bitwarden"
            header.contains("httprealm") -> "Firefox"
            header == listOf("name", "url", "username", "password", "note") || header == listOf("name", "url", "username", "password") -> "Chrome"
            else -> "CSV"
        }

        val logins = rows.drop(1).mapNotNull { r ->
            fun get(i: Int?) = i?.let { r.getOrNull(it) }?.trim().orEmpty()
            if (type != null && get(type).isNotEmpty() && get(type) != "login") return@mapNotNull null // Bitwarden notes and cards
            val p = get(pass)
            val u = get(user)
            if (p.isEmpty() && u.isEmpty()) return@mapNotNull null
            LoginItem(
                name = get(name),
                url = get(url),
                username = u,
                password = p,
                notes = get(notes),
                totp = get(totp),
            )
        }
        if (logins.isEmpty()) return Result.Problem("No logins found in this $source export.")
        return Result.Found(logins, source)
    }
}

/** RFC 4180 CSV: commas, "quoted, fields", doubled "" quotes, and line breaks inside quotes. */
object Csv {
    fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endField() { row.add(field.toString()); field.clear() }
        fun endRow() { endField(); if (!(row.size == 1 && row[0].isEmpty())) rows.add(row); row = mutableListOf() }
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { field.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> field.append(c)
                }
            } else when (c) {
                '"' -> inQuotes = true
                ',' -> endField()
                '\r' -> {}
                '\n' -> endRow()
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
