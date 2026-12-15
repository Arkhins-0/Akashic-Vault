package com.arkhins.akashic.dev

import com.arkhins.akashic.sync.AccountKey
import com.arkhins.akashic.sync.LeakAlert
import com.arkhins.akashic.sync.WorkflowFile
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvFile

/** The secrets and variables a repo's workflows name, and how they stand against what the repo has. */
data class WorkflowUsage(
    /** Secret name (as written) to the workflow files that use it. */
    val secrets: Map<String, List<String>>,
    val variables: Map<String, List<String>>,
    /** Used by a workflow but set nowhere: the repo, its environments or its organisation. */
    val missingSecrets: List<String>,
    val missingVariables: List<String>,
    /** Repo-wide secrets no workflow names. */
    val unusedSecrets: List<String>,
    val files: Int,
)

/** A leak alert and the vault values it matches: "set name · KEY" or an API key's name. */
data class LeakMatch(val alert: LeakAlert, val matches: List<String>)

object GitHubChecks {
    private val SECRET = Regex("""secrets\s*\.\s*([A-Za-z_][A-Za-z0-9_]*)|secrets\s*\[\s*['"]([^'"]+)['"]\s*]""")
    private val VARIABLE = Regex("""vars\s*\.\s*([A-Za-z_][A-Za-z0-9_]*)|vars\s*\[\s*['"]([^'"]+)['"]\s*]""")
    /** Given to every run by GitHub itself. */
    private val BUILT_IN = setOf("GITHUB_TOKEN")

    private fun names(re: Regex, text: String): Set<String> =
        re.findAll(text.lines().filterNot { it.trimStart().startsWith("#") }.joinToString("\n"))
            .map { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }.filter { it.isNotBlank() }.toSet()

    /**
     * What the workflows use against what is set. Names compare without case, as GitHub stores
     * them in capitals. [defined] holds every secret set anywhere the workflows can reach.
     */
    fun usage(
        files: List<WorkflowFile>,
        repoSecrets: List<String>, definedSecrets: Collection<String>, definedVariables: Collection<String>,
    ): WorkflowUsage {
        val secrets = mutableMapOf<String, MutableList<String>>()
        val vars = mutableMapOf<String, MutableList<String>>()
        files.forEach { f ->
            val file = f.path.substringAfterLast('/')
            names(SECRET, f.text).filter { it.uppercase() !in BUILT_IN }.forEach { secrets.getOrPut(it.uppercase()) { mutableListOf() } += file }
            names(VARIABLE, f.text).forEach { vars.getOrPut(it.uppercase()) { mutableListOf() } += file }
        }
        val haveS = definedSecrets.map { it.uppercase() }.toSet()
        val haveV = definedVariables.map { it.uppercase() }.toSet()
        return WorkflowUsage(
            secrets = secrets.toSortedMap(), variables = vars.toSortedMap(),
            missingSecrets = secrets.keys.filter { it !in haveS }.sorted(),
            missingVariables = vars.keys.filter { it !in haveV }.sorted(),
            unusedSecrets = repoSecrets.filter { it.uppercase() !in secrets }.sortedBy { it.uppercase() },
            files = files.size,
        )
    }

    /** Which vault values each leaked secret is. The leaked text itself is not kept. */
    fun leaks(alerts: List<LeakAlert>, sets: List<EnvFile>, apiKeys: List<ApiKeyItem>): List<LeakMatch> = alerts.map { a ->
        val s = a.secret.trim()
        val found = if (s.length < 8) emptyList() else
            sets.flatMap { set -> set.entries.filter { it.value.trim() == s }.map { "${set.project} · ${it.key}" } } +
                apiKeys.filter { it.key.trim() == s || it.secret.trim() == s }.map { it.title }
        LeakMatch(a.copy(secret = ""), found.distinct())
    }

    /** The body of an SSH public key ("ssh-ed25519 AAAA… comment" → "AAAA…"), to match keys whatever their comment. */
    fun keyBody(key: String): String {
        val parts = key.trim().split(Regex("\\s+"))
        return if (parts.size >= 2 && (parts[0].startsWith("ssh-") || parts[0].startsWith("ecdsa-") || parts[0].startsWith("sk-"))) parts[1] else key.trim()
    }

    /** True when the text looks like an SSH public key. */
    fun isSshPublicKey(text: String): Boolean {
        val parts = text.trim().split(Regex("\\s+"))
        return parts.size >= 2 && Regex("^(ssh-(ed25519|rsa|dss)|ecdsa-sha2-nistp(256|384|521)|sk-(ssh-ed25519|ecdsa-sha2-nistp256)@openssh\\.com)$").matches(parts[0]) &&
            parts[1].length > 40 && parts[1].all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }
    }

    /** "SHA256-style" short label for a key: its type and the last characters of its body. */
    fun keyLabel(key: AccountKey): String = when {
        key.keyId.isNotBlank() -> key.keyId
        else -> key.key.trim().split(Regex("\\s+")).let { p -> (p.firstOrNull()?.removePrefix("ssh-") ?: "") + " …" + keyBody(key.key).takeLast(8) }
    }

    /** The vault items that hold this public key: API keys and set values with the same body. */
    fun keyInVault(key: AccountKey, sets: List<EnvFile>, apiKeys: List<ApiKeyItem>): List<String> {
        if (key.kind == com.arkhins.akashic.sync.AccountKeyKind.GPG) return emptyList()
        val body = keyBody(key.key)
        if (body.length < 20) return emptyList()
        return (apiKeys.filter { it.key.contains(body) || it.keyId.contains(body) || it.notes.contains(body) }.map { it.title } +
            sets.flatMap { s -> s.entries.filter { it.value.contains(body) }.map { "${s.project} · ${it.key}" } }).distinct()
    }
}
