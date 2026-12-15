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
        assertTrue("Full Account" in tokenHint("Vercel", "Vercel refused: Not authorized."))
        assertTrue("API Tokens Read" in tokenHint("Cloudflare", "This token isn't allowed to read this."))
        assertEquals("No connection to Neon.", tokenHint("Neon", "No connection to Neon."))
    }
}
