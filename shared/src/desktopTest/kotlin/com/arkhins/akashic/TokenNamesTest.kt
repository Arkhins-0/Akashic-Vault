package com.arkhins.akashic

import com.arkhins.akashic.sync.TokenName
import com.arkhins.akashic.ui.screens.tokenHint
import com.arkhins.akashic.ui.screens.tokenLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TokenNamesTest {
    @Test
    fun aLineSaysTheDatesAndNeverAValue() {
        val line = tokenLine(TokenName("Cloudflare", "zz1", "zz-deploy", created = "2026-12-10T08:00:00Z", used = "", expires = "2027-01-01T00:00:00Z", note = "disabled"))
        assertEquals("disabled · made 2026-12-10 · never used · ends 2027-01-01", line)
        assertEquals("never used", tokenLine(TokenName("Neon", "zz2", "zz-key")))
    }

    @Test
    fun aRefusalSaysWhatWouldLetIt() {
        val vercel = com.arkhins.akashic.sync.httpFail("Vercel", 403, "Not authorized", "The token isn't allowed to do this")
        // The hint says what would let it, and still carries what Vercel actually answered.
        assertTrue("Full Account" in tokenHint("Vercel", vercel) && "403 (forbidden): Not authorized" in tokenHint("Vercel", vercel))
        assertTrue("API Tokens Read" in tokenHint("Cloudflare", com.arkhins.akashic.sync.httpFail("Cloudflare", 403, null, "The token isn't allowed to read this")))
        val dns = "Couldn't reach Neon. Looking up console.neon.tech failed (DNS): the device is offline, or its network can't resolve the name."
        assertEquals(dns, tokenHint("Neon", dns))
    }
}
