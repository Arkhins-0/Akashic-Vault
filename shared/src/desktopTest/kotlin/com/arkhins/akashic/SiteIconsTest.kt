package com.arkhins.akashic

import com.arkhins.akashic.dev.SiteIcons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SiteIconsTest {
    @Test
    fun onlyPublicWebsitesAreAsked() {
        assertEquals("zz-example.com", SiteIcons.host("https://www.zz-example.com/login?next=1"))
        assertEquals("shop.zz-example.co.in", SiteIcons.host("shop.zz-example.co.in"))
        // An app, a bare name, a number and a local network are never asked.
        assertNull(SiteIcons.host("android://zz@com.zz.app/"))
        assertNull(SiteIcons.host("zzrouter"))
        assertNull(SiteIcons.host("http://192.168.1.1/admin"))
        assertNull(SiteIcons.host("https://nas.local"))
        assertNull(SiteIcons.host("https://localhost:8080"))
        assertNull(SiteIcons.host(""))
    }

    @Test
    fun onlyTheSiteItselfIsAsked() {
        val asked = SiteIcons.addresses("zz-example.com")
        assertEquals(true, asked.all { it.startsWith("https://zz-example.com/") || it.startsWith("https://www.zz-example.com/") })
    }
}
