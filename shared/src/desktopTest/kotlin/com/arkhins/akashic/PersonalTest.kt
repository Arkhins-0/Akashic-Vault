package com.arkhins.akashic

import com.arkhins.akashic.vault.Dates
import com.arkhins.akashic.vault.IdKinds
import com.arkhins.akashic.vault.IdScan
import com.arkhins.akashic.vault.Verhoeff
import com.arkhins.akashic.vault.VehicleKinds
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Personal IDs and vehicles: the QR readers, the number checks, dates and plates. Fake data only. */
class PersonalTest {

    /** An Aadhaar Secure QR made the way UIDAI makes one: fields split by byte 255, gzipped, read as one big number. */
    private fun secureQr(version2: Boolean): String {
        val fields = listOfNotNull(
            "V2".takeIf { version2 }, "3", "9012" + "20261217101530123", "ZZ Sam Rivera", "01-01-1990", "M", "C/O: ZZ Alex Rivera",
            "Example District", "Near ZZ Park", "12", "Example Nagar", "600001", "Example PO", "Tamil Nadu", "First Street", "Example Taluk", "Example Town",
        ) + listOfNotNull("3210".takeIf { version2 })
        val out = ByteArrayOutputStream()
        fields.forEach { out.write(it.toByteArray(Charsets.ISO_8859_1)); out.write(255) }
        out.write(byteArrayOf(0x00, 0x00, 0x00, 0x0C, 0x6A, 0x50)) // the start of a JPEG 2000 photo
        val zipped = ByteArrayOutputStream().also { GZIPOutputStream(it).use { g -> g.write(out.toByteArray()) } }.toByteArray()
        return BigInteger(1, zipped).toString()
    }

    @Test
    fun readsAnAadhaarSecureQr() {
        for (v2 in listOf(true, false)) {
            val f = assertNotNull(IdScan.read(IdKinds.PAN, secureQr(v2)), "version 2: $v2")
            assertEquals(IdKinds.AADHAAR, f.kind)
            assertEquals("ZZ Sam Rivera", f.name)
            assertEquals(Dates.of(1990, 1, 1), f.dob)
            assertEquals("Male", f.gender)
            assertEquals("ZZ Alex Rivera", f.relation)
            assertTrue(f.address.contains("First Street") && f.address.endsWith("600001"), f.address)
            assertEquals("9012", f.more.first { it.label == IdKinds.LAST4 }.value)
            assertEquals("", f.number, "the Secure QR never holds the whole number")
            if (v2) assertEquals("3210", f.more.first { it.label == "Mobile (last 4)" }.value)
        }
    }

    @Test
    fun readsAnOldAadhaarXmlQr() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><PrintLetterBarcodeData uid="234123412346" name="ZZ Sam Rivera" gender="F" yob="1990" co="D/O: ZZ Alex" house="12" street="First Street" vtc="Example Town" dist="Example District" state="Kerala" pc="682001" dob="15/08/1990"/>"""
        val f = assertNotNull(IdScan.aadhaar(xml))
        assertEquals("234123412346", f.number)
        assertEquals("Female", f.gender)
        assertEquals(Dates.of(1990, 8, 15), f.dob)
        assertTrue(f.address.endsWith("682001"))
    }

    @Test
    fun picksNumbersOutOfOtherQrs() {
        assertEquals("ABCDE1234F", IdScan.read(IdKinds.PAN, "Name: ZZ Sam Rivera\nPAN: ABCDE1234F\nDOB: 01/01/1990")?.number)
        assertEquals("ABC1234567", IdScan.read(IdKinds.VOTER, "EPIC ABC1234567")?.number)
        assertNull(IdScan.read(IdKinds.PAN, "nothing here"))
    }

    @Test
    fun checksAadhaarNumbers() {
        assertTrue(Verhoeff.valid("234123412346"))
        assertTrue(!Verhoeff.valid("234123412345"))
        assertNull(IdKinds.problem(IdKinds.AADHAAR, "234123412346"))
        assertNotNull(IdKinds.problem(IdKinds.PAN, "ABCD1234F"))
        assertEquals("XXXX XXXX 2346", com.arkhins.akashic.vault.IdDocItem(number = "234123412346").maskedNumber)
    }

    @Test
    fun readsDates() {
        val d = Dates.of(2026, 12, 16)!!
        listOf("16-12-2026", "16/12/2026", "16.12.2026", "16122026", "2026-12-16", "16 Dec 2026").forEach { assertEquals(d, Dates.parse(it), it) }
        assertNull(Dates.parse("31-02-2026"))
        assertEquals("16-12-2026", Dates.field(d))
        assertEquals("16 Dec 2026", Dates.show(d))
        assertEquals(35, Dates.age(Dates.of(1990, 12, 17)!!, d), "the day before the birthday")
        assertEquals(36, Dates.age(Dates.of(1990, 12, 16)!!, d), "on the birthday")
        assertEquals(Dates.Due.EXPIRED, Dates.status(d, Dates.of(2026, 12, 20)!!).second)
        assertEquals(Dates.Due.SOON, Dates.status(d, Dates.of(2026, 12, 1)!!).second)
    }

    @Test
    fun spacesPlates() {
        assertEquals("KA 01 AB 1234", VehicleKinds.plate("KA01AB1234"))
        assertEquals("22 BH 1234 AA", VehicleKinds.plate("22BH1234AA"))
        assertTrue(VehicleKinds.looksLikePlate(VehicleKinds.clean("tn 09 x 5")))
        assertEquals("KA01AB1234", IdScan.vehicle("Reg No: KA-01-AB-1234\nOwner Name: ZZ Sam")?.number)
    }

    @Test
    fun readsAPastedVehiclePage() {
        // Made-up text laid out as the Parivahan page copies: tabs, colons, and a label line over its value.
        val page = """
            Registration No:	ZZ01AB1234
            Owner Name	ZZ SAM RIVERA
            Maker / Model : MARUTI SUZUKI INDIA LTD / SWIFT VXI
            Vehicle Class: Motor Car (LMV)
            Fuel Type: PETROL
            Fuel Norms: BHARAT STAGE VI
            Chassis No: MA3XXXXXXXX12345
            Engine No: K12NXXXX6789
            Registration Date: 12-Mar-2021
            Fitness/REGN Upto: 11-Mar-2036
            MV Tax upto: LTT
            Insurance Company
            ZZ GENERAL INSURANCE CO LTD
            Insurance Upto: 10/03/2027
            PUCC Upto: 2026-09-30
            Financier: ZZ EXAMPLE BANK
        """.trimIndent()
        val f = IdScan.vehiclePage(page)!!
        assertEquals("Maruti Suzuki", f.values["maker"])
        assertEquals("Swift VXI", f.values["model"])
        assertEquals("ZZ Sam Rivera", f.values["owner"])
        assertEquals("PETROL", f.values["fuel"])
        assertEquals("BHARAT STAGE VI", f.values["norms"])
        assertEquals("12-03-2021", f.values["regDate"])
        assertEquals("11-03-2036", f.values["fitnessTill"])
        assertEquals("11-03-2036", f.values["regValidTill"])
        assertEquals("10-03-2027", f.values["insuredTill"])
        assertEquals("30-09-2026", f.values["pucTill"])
        assertEquals("ZZ General Insurance CO Ltd", f.values["insurer"])
        assertEquals("ZZ Example Bank", f.values["financier"])
        assertEquals(null, f.values["taxTill"]) // "LTT" (lifetime tax) is no date
        assertEquals("", f.chassis) // masked on the site, so not kept
        assertEquals("", f.engine)
    }
}
