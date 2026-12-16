package com.arkhins.akashic

import com.arkhins.akashic.ui.components.Brands
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BrandNamesTest {
    @Test fun hostingServicesGetTheirLogoWhateverTheCase() {
        for ((typed, slug) in listOf(
            "Render" to "render", "render" to "render", "Render prod" to "render", "render.com" to "render",
            "Railway" to "railway", "RAILWAY" to "railway", "railway.app" to "railway",
            "Fly.io" to "flydotio", "fly" to "flydotio", "Linode" to "akamai", "Upstash Redis" to "upstash",
            "Clerk" to "clerk", "PlanetScale" to "planetscale", "Turso" to "turso", "Bun" to "bun", "Koyeb" to "koyeb",
            "Mailgun" to "mailgun", "Appwrite" to "appwrite", "PocketBase" to "pocketbase", "Replicate" to "replicate",
            "Cloudinary" to "cloudinary", "Algolia" to "algolia", "Pusher" to "pusher", "Coolify" to "coolify",
            "DigitalOcean" to "digitalocean", "Hetzner" to "hetzner", "Docker" to "docker", "GCP" to "googlecloud",
        )) {
            assertEquals(slug, Brands.find(typed)?.slug, typed)
            assertNotNull(Brands.of(typed), typed)
        }
        assertNull(Brands.find("Some Unknown Thing"))
    }
}
