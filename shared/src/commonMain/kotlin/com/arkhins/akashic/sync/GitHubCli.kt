package com.arkhins.akashic.sync

/** What asking the GitHub CLI for its sign-in (`gh auth token`) gave. */
sealed interface CliToken {
    data class Found(val token: String) : CliToken
    /** gh isn't installed, or isn't on the PATH. */
    data object NoCli : CliToken
    /** gh is there but not signed in: run `gh auth login` first. */
    data object SignedOut : CliToken
}

/**
 * The GitHub CLI as a way to sign in: on a computer the app asks gh for its token; anywhere else
 * the token is pasted. No client ID is needed, and the app then does what gh does with it
 * (list repos, read and write Actions secrets and variables).
 */
object GitHubCli {
    /** Prints the token of the account gh is signed in to. */
    const val TOKEN_COMMAND = "gh auth token"

    /** GitHub's page for a new classic token, with the repo scope ticked and a name filled in. */
    const val NEW_TOKEN_URL = "https://github.com/settings/tokens/new?scopes=repo,admin:public_key,admin:ssh_signing_key,admin:gpg_key&description=Akashic%20Vault"

    /** Reads how `gh auth token` ended: [exit] is null when gh couldn't be started at all. */
    fun read(exit: Int?, out: String): CliToken {
        if (exit == null) return CliToken.NoCli
        val token = clean(out)
        return if (exit == 0 && token != null) CliToken.Found(token) else CliToken.SignedOut
    }

    /**
     * A pasted token, tidied: one line of the paste, without quotes or a `GH_TOKEN=` in front.
     * Null when what's left can't be a GitHub token.
     */
    fun clean(raw: String): String? {
        val line = raw.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val word = line.substringAfter('=', line).trim().trim('"', '\'').split(Regex("\\s+")).lastOrNull() ?: return null
        return word.takeIf { it.length in 20..512 && it.all { c -> c.isLetterOrDigit() && c.code < 128 || c == '_' || c == '-' } }
    }
}
