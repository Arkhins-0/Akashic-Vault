package com.arkhins.akashic

import com.arkhins.akashic.dev.KNOWN_APIS
import com.arkhins.akashic.dev.KNOWN_TOKENS
import com.arkhins.akashic.dev.dotenv
import com.arkhins.akashic.dev.jwtRole
import com.arkhins.akashic.dev.known
import com.arkhins.akashic.dev.typeTag
import com.arkhins.akashic.vault.ApiKeyItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The several keys one provider hands out, the older ones too, told by how a value starts or what was picked. ZZ values only. */
class ProviderKindsTest {
    private val tail = "zz0".repeat(8)
    private fun key(service: String, value: String, sort: String = "", token: Boolean = false, keyId: String = "", env: String = "") =
        ApiKeyItem(name = "ZZ", service = service, key = value, keyId = keyId, kind = if (token) "token" else "key", sort = sort, envName = env)

    /** A JWT as Supabase's older keys are: nothing in it is real. */
    private fun jwt(role: String): String {
        fun part(text: String) = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())
        return part("""{"alg":"HS256","typ":"JWT"}""") + "." + part("""{"iss":"supabase","ref":"zzzzzzzzzzzzzzzzzzzz","role":"$role","iat":1700000000,"exp":2000000000}""") + ".zzsignature"
    }

    @Test fun supabaseKeysNewAndOlderAreToldApart() {
        assertEquals("Secret key", key("Supabase", "sb_secret_$tail").typeTag)
        assertEquals("Publishable key", key("Supabase", "sb_publishable_$tail").typeTag)
        assertEquals("Access token", key("Supabase", "sbp_$tail", token = true).typeTag)
        // The older keys are JWTs that start alike: the role inside says which.
        assertEquals("service_role", jwtRole(jwt("service_role")))
        assertEquals("Legacy service_role", key("Supabase", jwt("service_role")).typeTag)
        assertEquals("Legacy anon", key("Supabase", jwt("anon")).typeTag)
        assertNull(jwtRole("sb_secret_$tail"))
        assertNull(jwtRole("eyJ.not-base64!.zz"))
        assertEquals("Legacy JWT secret", key("Supabase", "zz-plain-secret", "jwt").typeTag)
        assertEquals("JWT secret", key("Supabase", "zz-plain-secret", "jwt").known()?.keyLabel)
        // Each is copied under the name its kind lives in.
        assertEquals(
            listOf("SUPABASE_SERVICE_ROLE_KEY=zz-service", "SUPABASE_ANON_KEY=zz-anon"),
            key("Supabase", "zz-service", "service_role", keyId = "zz-anon", env = "SUPABASE_SERVICE_ROLE_KEY").dotenv().lines(),
        )
        assertEquals("SUPABASE_ANON_KEY", key("Supabase", jwt("anon")).known()?.envName)
        assertEquals("SUPABASE_ACCESS_TOKEN", key("Supabase", "sbp_$tail").known()?.envName)
    }

    @Test fun stripeSaysTheKindAndLiveOrTest() {
        // The usual secret key only says live or test, as before.
        assertEquals("Live", key("Stripe", "sk_live_$tail").typeTag)
        assertEquals("Restricted key · Test", key("Stripe", "rk_test_$tail").typeTag)
        assertEquals("Publishable key · Live", key("Stripe", "pk_live_$tail").typeTag)
        assertEquals("Webhook signing secret", key("Stripe", "whsec_$tail").typeTag)
        assertEquals("STRIPE_WEBHOOK_SECRET", key("Stripe", "whsec_$tail").known()?.envName)
        // The secret key still has its two companions.
        assertEquals(listOf("Publishable key", "Webhook secret"), key("Stripe", "sk_test_$tail").known().let { listOf(it?.keyIdLabel, it?.secretLabel) })
    }

    @Test fun openAiAndAnthropicKeysAreToldByTheirStart() {
        assertNull(key("OpenAI", "sk-proj-$tail").typeTag)
        assertEquals("Service account key", key("OpenAI", "sk-svcacct-$tail").typeTag)
        assertEquals("Admin key", key("ChatGPT", "sk-admin-$tail").typeTag)
        assertEquals("OPENAI_ADMIN_KEY", key("OpenAI", "sk-admin-$tail").known()?.envName)
        // An older key starts like nothing in particular: it is one only when picked.
        assertNull(key("OpenAI", "sk-$tail").typeTag)
        assertEquals("Legacy user key", key("OpenAI", "sk-$tail", "user").typeTag)
        assertEquals("Project", key("OpenAI", "sk-$tail", "user").known()?.scopeLabel)

        assertNull(key("Claude", "sk-ant-api03-$tail").typeTag)
        assertEquals("Admin key", key("Anthropic", "sk-ant-admin01-$tail").typeTag)
        assertEquals("OAuth token", key("Claude", "sk-ant-oat01-$tail").typeTag)
        assertEquals("CLAUDE_CODE_OAUTH_TOKEN", key("Claude", "sk-ant-oat01-$tail").known()?.envName)
    }

    @Test fun tokensOfOtherServices() {
        assertEquals("Organization token", key("Sentry", "sntrys_$tail", token = true).typeTag)
        assertEquals("Personal token", key("Sentry", "sntryu_$tail", token = true).typeTag)
        assertEquals("Organization access token", key("Docker Hub", "dckr_oat_$tail", token = true).typeTag)
        assertNull(key("Docker Hub", "dckr_pat_$tail", token = true).typeTag)
        assertEquals("Deploy token", key("GitLab", "gldt-$tail", token = true).typeTag)
        assertEquals("Pipeline trigger token", key("GitLab", "glptt-$tail", token = true).typeTag)
        assertNull(key("GitLab", "glpat-$tail", token = true).typeTag)
        // Neon's and Hugging Face's look alike: only what was picked says.
        assertNull(key("Neon", "napi_$tail", token = true).typeTag)
        assertEquals("Organization key", key("Neon", "napi_$tail", "org", token = true).typeTag)
        assertEquals("Fine-grained", key("Hugging Face", "hf_$tail", "fine", token = true).typeTag)
        // GitHub's stay as they were.
        assertEquals("Classic", key("GitHub", "ghp_$tail", token = true).typeTag)
    }

    @Test fun everyKindHasAnIdANameAndALineOfItsOwn() {
        (KNOWN_APIS + KNOWN_TOKENS).filter { it.sorts.isNotEmpty() }.forEach { p ->
            assertEquals(p.sorts.size, p.sorts.map { it.id }.distinct().size, p.service)
            assertEquals(p.sorts.size, p.sorts.map { it.label }.distinct().size, p.service)
            assertTrue(p.sorts.all { it.label.isNotBlank() && it.what.isNotBlank() && it.envName.isNotBlank() && it.url.startsWith("https://") }, p.service)
            // No start is claimed by two kinds, so a pasted value is never read as the wrong one.
            val starts = p.sorts.flatMap { listOfNotNull(it.prefix) + it.also }
            assertEquals(starts.size, starts.distinct().size, p.service)
            assertTrue(p.sorts.count { it.plain } <= 1, p.service)
        }
    }
}
