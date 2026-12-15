package com.arkhins.akashic

import com.arkhins.akashic.dev.CheckArea
import com.arkhins.akashic.dev.Checkup
import com.arkhins.akashic.dev.Level
import com.arkhins.akashic.dev.PlaceKind
import com.arkhins.akashic.dev.ValueLinks
import com.arkhins.akashic.keystore.KeystoreRead
import com.arkhins.akashic.keystore.KeystoreReader
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.EnvEntry
import com.arkhins.akashic.vault.EnvFile
import com.arkhins.akashic.vault.KeystoreItem
import com.arkhins.akashic.vault.Vault
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** One value in many places under many names, and the checkup over the whole vault. */
class ValueLinksTest {
    private fun keystore(): KeystoreItem {
        val bytes = javaClass.getResourceAsStream("/keystores/test.jks")!!.readBytes()
        val r = KeystoreReader.read(bytes, "storepass1", mapOf("upload" to "keypass22")) as KeystoreRead.Opened
        return KeystoreItem(id = "ks1", name = "ZZ upload key", fileName = "zz.jks", format = r.format, file = Vault.b64(bytes), storePassword = "storepass1", aliases = r.aliases, projectId = "p1")
    }

    private val sa = """{"type":"service_account","project_id":"zz-fire","private_key_id":"abc","client_email":"zz@zz-fire.iam.gserviceaccount.com","private_key":"-----BEGIN PRIVATE KEY-----\nzz\n-----END PRIVATE KEY-----\n"}"""

    private fun vault(): Triple<List<EnvFile>, List<ApiKeyItem>, List<KeystoreItem>> {
        val ks = keystore()
        // The keystore as base64 (wrapped like `base64` prints it) in GitHub, with its password under another name.
        val wrapped = Base64.getMimeEncoder().encodeToString(Base64.getDecoder().decode(ks.file))
        val gh = EnvFile(id = "gh", project = "zz/app", environment = "repository", kind = "github", projectId = "p1", entries = listOf(
            EnvEntry("ANDROID_KEYSTORE_BASE64", wrapped), EnvEntry("ANDROID_KEYSTORE_PASSWORD", "storepass1"),
            EnvEntry("STRIPE_SECRET", "sk_live_zz_1111"), EnvEntry("FIREBASE_SA", Base64.getEncoder().encodeToString(sa.toByteArray())),
            EnvEntry("bad name", "zzzzzzzzzz"),
        ))
        val vc = EnvFile(id = "vc", project = "zz-app", environment = "production", kind = "vercel", projectId = "p1", entries = listOf(
            EnvEntry("STRIPE_KEY", "sk_live_zz_1111"), EnvEntry("GOOGLE_CREDENTIALS", sa), EnvEntry("API_TOKEN", "tok_zz_new"),
        ))
        val local = EnvFile(id = "env", project = "zz-app", environment = "prod", kind = "env", projectId = "p1", entries = listOf(
            EnvEntry("STRIPE_KEY", "sk_live_zz_1111"), EnvEntry("API_TOKEN", "tok_zz_old"), EnvEntry("LOCAL_ONLY", "only-here-123"),
            EnvEntry("LOCAL_ONLY", "twice-zzzz"), EnvEntry("PADDED", "zz-value-1 "),
        ))
        return Triple(listOf(gh, vc, local), listOf(ApiKeyItem(id = "a1", name = "ZZ Stripe", key = "sk_live_zz_1111")), listOf(ks))
    }

    @Test fun linksOneValueUnderEveryName() {
        val (sets, keys, stores) = vault()
        val groups = ValueLinks.groups(sets, keys, stores)
        val stripe = groups.first { g -> g.places.any { it.name == "STRIPE_SECRET" } }
        assertEquals(setOf("STRIPE_SECRET", "STRIPE_KEY", "ZZ Stripe"), stripe.names.toSet())
        assertEquals(4, stripe.places.size)
        assertTrue(stripe.renamed)
        // The keystore file: base64 in a set, and the keystore item itself.
        val file = groups.first { it.what == "Keystore file" }
        assertTrue(file.places.any { it.kind == PlaceKind.KEYSTORE } && file.places.any { it.name == "ANDROID_KEYSTORE_BASE64" })
        // Its password, under the set's name and as the keystore's.
        assertTrue(groups.any { g -> g.places.any { it.name == "Store password" } && g.places.any { it.name == "ANDROID_KEYSTORE_PASSWORD" } })
        // A service account as base64 on GitHub and as JSON on Vercel.
        val google = groups.first { it.what == "Service account key" }
        assertEquals(setOf("FIREBASE_SA", "GOOGLE_CREDENTIALS"), google.names.toSet())
        // Said from inside the project: the service and place, and the other name.
        assertEquals("Also in GitHub · Repository as FIREBASE_SA", ValueLinks.tag("GOOGLE_CREDENTIALS", google, "vc", "p1"))
        assertEquals("Also in GitHub · Repository, .env · prod +1 · 2 other names", ValueLinks.tag("STRIPE_KEY", stripe, "vc", "p1"))
    }

    @Test fun checksTheWholeVault() {
        val (sets, keys, stores) = vault()
        val f = Checkup.run(sets, keys, stores)
        val errors = f.filter { it.level == Level.ERROR }.map { it.title }
        assertTrue(errors.any { it.startsWith("LOCAL_ONLY is in") }, errors.toString())
        assertTrue(errors.any { it.startsWith("PADDED starts or ends") }, errors.toString())
        assertTrue(errors.any { it.contains("bad name") }, errors.toString())
        // The same name meant for production holds two values.
        assertTrue(f.any { it.area == CheckArea.DIFFERENT && it.title.startsWith("API_TOKEN") }, f.toString())
        assertTrue(f.none { it.area == CheckArea.DIFFERENT && it.title.startsWith("STRIPE_KEY") })
        // The keystore is linked; the service account has no Firebase set yet.
        assertTrue(f.any { it.area == CheckArea.KEYSTORES && it.title.startsWith("ZZ upload key is in 1 config") }, f.toString())
        assertTrue(f.any { it.area == CheckArea.GOOGLE && it.title.contains("zz-fire has no Firebase config") }, f.toString())
        // A wrong password beside the keystore is an error.
        val wrong = sets.map { s -> if (s.id == "gh") s.copy(entries = s.entries.map { if (it.key == "ANDROID_KEYSTORE_PASSWORD") it.copy(value = "nope-nope") else it }) else s }
        assertTrue(Checkup.run(wrong, keys, stores).any { it.title.startsWith("ANDROID_KEYSTORE_PASSWORD doesn't open") })
        // The same place saved as two sets.
        val twice = sets + sets.first { it.id == "vc" }.copy(id = "vc2")
        assertTrue(Checkup.run(twice, keys, stores).any { it.title.endsWith("Production is saved twice") })
        // Values only in the local file are named, once for the file.
        assertTrue(f.any { it.id == "only:env" && it.detail.contains("LOCAL_ONLY") }, f.toString())
    }
}
