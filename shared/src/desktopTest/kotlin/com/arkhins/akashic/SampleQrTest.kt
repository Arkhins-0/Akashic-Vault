package com.arkhins.akashic

import com.arkhins.akashic.vault.IdKinds
import com.arkhins.akashic.vault.IdScan
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A real Secure QR, kept outside the repo: set AKASHIC_SAMPLE_QR to a file holding its digits (a
 * published sample with a made-up person). Skipped when it isn't set, so nothing personal lives here.
 */
class SampleQrTest {
    @Test
    fun readsAPublishedSecureQrSample() {
        val path = System.getenv("AKASHIC_SAMPLE_QR") ?: return
        val digits = File(path).readText().trim()
        val f = assertNotNull(IdScan.read(IdKinds.AADHAAR, digits), "the sample didn't read")
        assertEquals(IdKinds.AADHAAR, f.kind)
        assertTrue(f.name.isNotBlank(), "a name")
        assertTrue(f.dob > 0, "a date of birth")
        assertTrue(f.address.isNotBlank(), "an address")
        val photo = assertNotNull(f.photo, "the photo's bytes")
        val face = assertNotNull(com.arkhins.akashic.platform.Jp2.decode(photo), "the photo opens")
        assertTrue(face.width in 40..400 && face.height in 40..400, "a small face photo, was ${face.width}x${face.height}")
        // Kept beside the sample, outside the repo, to be looked at.
        File("$path.photo.jpg").writeBytes(assertNotNull(com.arkhins.akashic.platform.Images.jpeg(face, 92)))
        // What was read goes beside the sample, outside the repo, to be checked by eye.
        File("$path.read.txt").writeText(
            (listOf("name=${f.name}", "dob=${com.arkhins.akashic.vault.Dates.field(f.dob)}", "gender=${f.gender}", "relation=${f.relation}",
                "address=${f.address}", "number=${f.number}", "said=${f.said}") + f.more.map { "${it.label}=${it.value}" }).joinToString("\n"),
        )
    }
}
