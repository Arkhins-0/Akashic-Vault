package com.arkhins.akashic

import com.arkhins.akashic.dev.dotenv
import com.arkhins.akashic.dev.family
import com.arkhins.akashic.dev.guessIssuer
import com.arkhins.akashic.dev.knownApi
import com.arkhins.akashic.dev.siblings
import com.arkhins.akashic.dev.isoDate
import com.arkhins.akashic.dev.maskKey
import com.arkhins.akashic.dev.parseIsoDate
import com.arkhins.akashic.otp.OtpDraft
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Images
import com.arkhins.akashic.vault.ApiKeyItem
import com.arkhins.akashic.vault.LoginItem
import com.arkhins.akashic.vault.ProjectItem
import com.arkhins.akashic.vault.Vault
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiKeysIconsTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    companion object {
        /** A w×h picture, [color] on white, as PNG. */
        fun picture(w: Int, h: Int, color: Int): ByteArray {
            val s = Surface.makeRasterN32Premul(w, h)
            s.canvas.clear(Color.WHITE)
            s.canvas.drawRect(Rect.makeXYWH(w / 4f, h / 4f, w / 2f, h / 2f), Paint().apply { this.color = color })
            return s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
    }

    @Test fun picturesBecomeSmallSquareIcons() {
        val icon = Images.toIcon(picture(900, 400, Color.RED))!!
        val img = org.jetbrains.skia.Image.makeFromEncoded(icon)
        assertEquals(128, img.width); assertEquals(128, img.height)
        assertTrue(icon.size < 20_000)
        assertNotNull(Images.decode(icon))
        assertNull(Images.toIcon("not a picture".encodeToByteArray()))
    }

    @Test fun iconsAreSharedAndDeletingOneUnlinksIt() = runBlocking {
        val v = Vault(MemoryStore()); v.create("pw".toCharArray())
        val png = Images.toIcon(picture(64, 64, Color.BLUE))!!
        val icon = v.saveIcon(png, "github.png")
        assertEquals(icon.id, v.saveIcon(png, "again.png").id) // same picture, one icon
        v.add(listOf(OtpDraft("GitHub", "me", "JBSWY3DPEHPK3PXP")))
        v.update(v.entries.value.single().copy(iconId = icon.id))
        v.saveLogin(LoginItem(name = "GitHub", password = "x", iconId = icon.id))
        v.saveProject(ProjectItem(name = "repo", iconId = icon.id))
        assertEquals(3, v.iconUses(icon.id))

        // Survives lock and unlock.
        v.lock(); assertTrue(v.unlock("pw".toCharArray()))
        assertEquals(icon.png, v.icons.value.single().png)

        v.deleteIcon(icon.id)
        assertTrue(v.icons.value.isEmpty())
        assertEquals("", v.entries.value.single().iconId)
        assertEquals("", v.logins.value.single().iconId)
        assertEquals("", v.projects.value.single().iconId)
    }

    @Test fun mergeReusesIconsAndProjectsAlreadyHere() = runBlocking {
        val png = Images.toIcon(picture(64, 64, Color.GREEN))!!
        val a = Vault(MemoryStore()); a.create("a".toCharArray())
        val ia = a.saveIcon(png, "x.png")
        val pa = a.saveProject(ProjectItem(name = "Akashic", repo = "arkhins/akashic"))
        a.saveApiKey(ApiKeyItem(name = "OpenAI", key = "sk-1", projectId = pa.id, iconId = ia.id))

        val b = Vault(MemoryStore()); b.create("b".toCharArray())
        val ib = b.saveIcon(png, "y.png")
        val pb = b.saveProject(ProjectItem(name = "Akashic", repo = "arkhins/akashic"))
        val r = b.merge(b.parseBackup(a.backup()!!)!!, "a")!!
        assertEquals(1, r.added); assertEquals(2, r.skipped)
        val k = b.apiKeys.value.single()
        assertEquals(ib.id, k.iconId)
        assertEquals(pb.id, k.projectId)
        // Merging again adds nothing.
        assertEquals(0, b.merge(b.parseBackup(a.backup()!!)!!, "a")!!.added)
    }

    @Test fun apiKeyHelpers() {
        assertEquals("sk-…cdef", maskKey("sk-proj1234567890abcdef"))
        assertEquals("••••", maskKey("abc"))
        val stripe = ApiKeyItem(name = "Stripe live", service = "Stripe", key = "sk_live_1", keyId = "pk_live_2", secret = "whsec 3", envName = "STRIPE_SECRET_KEY")
        assertEquals("STRIPE_SECRET_KEY=sk_live_1\nSTRIPE_PUBLISHABLE_KEY=pk_live_2\nSTRIPE_WEBHOOK_SECRET=\"whsec 3\"", stripe.dotenv())
        assertEquals("MY_SERVICE_API_KEY=k", ApiKeyItem(name = "My service", key = "k").dotenv())
        val d = parseIsoDate("2027-03-31")!!
        assertEquals("2027-03-31", isoDate(d))
        assertNull(parseIsoDate("2027-02-31"))
        assertNull(parseIsoDate("31/03/2027"))
        assertEquals("2024-02-29", isoDate(parseIsoDate("2024-02-29")!!))
    }

    @Test fun claudeCountsAsAnthropicAndKeysFromOneProviderAreTold() {
        val anthropic = knownApi("Claude")
        assertEquals("Anthropic", anthropic?.service)
        assertEquals("ANTHROPIC_API_KEY", anthropic?.envName)
        assertEquals("https://platform.claude.com/settings/keys", anthropic?.url)
        assertEquals("Workspace", anthropic?.scopeLabel)
        assertEquals(false, anthropic?.hasExtras)
        assertEquals(true, knownApi("Stripe")?.hasExtras)
        assertEquals("OpenAI", knownApi("chatgpt")?.service)
        assertEquals("Anthropic Admin" to false, guessIssuer("sk-ant-admin01-zzzzzzzzzzzzzz"))
        assertEquals("Anthropic" to false, guessIssuer("sk-ant-api03-zzzzzzzzzzzzzz"))

        val personal = ApiKeyItem(id = "1", name = "ZZ personal", service = "Claude", key = "sk-ant-api03-zz1")
        val work = ApiKeyItem(id = "2", name = "ZZ work", service = "anthropic", key = "sk-ant-api03-zz2")
        val other = ApiKeyItem(id = "3", name = "ZZ openai", service = "OpenAI", key = "sk-proj-zz3")
        val loose = ApiKeyItem(id = "4", name = "ZZ loose", key = "zz4")
        val all = listOf(personal, work, other, loose)
        assertEquals("Anthropic", personal.family())
        assertEquals(listOf("2"), personal.siblings(all).map { it.id })
        assertEquals(listOf("1"), work.siblings(all).map { it.id })
        assertTrue(other.siblings(all).isEmpty())
        // A key with no service isn't grouped with other keys with no service.
        assertTrue(loose.siblings(all + ApiKeyItem(id = "5", name = "ZZ loose 2", key = "zz5")).isEmpty())
    }
}
