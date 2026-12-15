package com.arkhins.akashic

import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.qrGridOf
import com.arkhins.akashic.vault.Passcode
import com.arkhins.akashic.vault.PasscodeItem
import com.arkhins.akashic.vault.PayApps
import com.arkhins.akashic.vault.Upi
import com.arkhins.akashic.vault.UpiAppItem
import com.arkhins.akashic.vault.UpiId
import com.arkhins.akashic.vault.Vault
import com.arkhins.akashic.vault.exportCount
import com.arkhins.akashic.vault.exportPlain
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Payment apps and passcodes. Every ID, number and PIN here is made up; every name starts with ZZ. */
class PayTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private val gpay = UpiAppItem(
        app = "Google Pay", holder = "ZZ Test Holder", phone = "+91 00000 00000", email = "zz@example.com",
        upiIds = listOf(UpiId("zz.test@okhdfcbank", "HDFC Bank", "975310"), UpiId("zz.test@oksbi", "State Bank of India", "1111")),
        upiNumbers = listOf("0000000000"), appPin = "2468",
    )

    @Test fun readsUpiIdsAndNumbers() {
        assertEquals("zz.test@okhdfcbank", Upi.cleanId("  ZZ.Test @OkHdfcBank "))
        assertTrue(Upi.validId("zz.test@okhdfcbank")); assertTrue(Upi.validId("0000000000@ybl")); assertTrue(Upi.validId("zz-1_a@paytm"))
        assertFalse(Upi.validId("zz.test")); assertFalse(Upi.validId("@ybl")); assertFalse(Upi.validId("zz@@ybl")); assertFalse(Upi.validId("zz@y"))
        // Nothing is said while an ID is still being typed; something is, once it can't become one.
        listOf("", "z", "zz.test", "zz.test@", "zz.test@o", "zz.test@oksbi").forEach { assertNull(Upi.problem(it), it) }
        assertNotNull(Upi.problem("zz@ok@sbi")); assertNotNull(Upi.problem("@oksbi"))
        assertEquals("0000000000", Upi.cleanNumber("+91 00000 00000".removePrefix("+91")))
        assertEquals("12345678", Upi.cleanNumber("1234 5678"))
        assertTrue(Upi.validNumber("12345678")); assertTrue(Upi.validNumber("0000000000")); assertFalse(Upi.validNumber("1234567"))
        assertEquals("Google Pay", Upi.appOf("zz@okhdfcbank")); assertEquals("PhonePe", Upi.appOf("zz@ybl")); assertEquals("Paytm", Upi.appOf("zz@paytm"))
        assertEquals("BHIM", Upi.appOf("zz@upi")); assertNull(Upi.appOf("zz@hdfcbank")); assertNull(Upi.appOf("zz"))
        assertEquals("Google Pay", PayApps.find("gpay")?.name); assertEquals("PhonePe", PayApps.find("phone pe")?.name); assertNull(PayApps.find("zz"))
        assertEquals("Google Pay", PayApps.search("", 3).first().name); assertEquals(listOf("Paytm"), PayApps.search("payt", 5).map { it.name })
    }

    @Test fun whatAPayerNeedsNeverHoldsAPin() {
        assertEquals("zz.test@okhdfcbank · +1 more", gpay.line())
        assertEquals("0000000000", gpay.copy(upiIds = emptyList()).line())
        val details = gpay.details()
        assertEquals("Google Pay\n\nName: ZZ Test Holder\nUPI ID: zz.test@okhdfcbank\nUPI ID: zz.test@oksbi\nUPI number: 0000000000", details)
        listOf("975310", "1111", "2468", "zz@example.com", "+91").forEach { assertFalse(it in details, it) }
        // The link in the QR: the ID as it is, the name with its space escaped, in rupees.
        assertEquals("upi://pay?pa=zz.test@okhdfcbank&pn=ZZ%20Test%20Holder&cu=INR", Upi.payLink("zz.test@okhdfcbank", "ZZ Test Holder"))
        assertEquals("upi://pay?pa=zz@ybl&cu=INR", Upi.payLink(" zz@ybl ", " "))
        assertEquals("upi://pay?pa=zz@ybl&pn=%E0%AE%9C%20%26%20Z&cu=INR", Upi.payLink("zz@ybl", "ஜ & Z"))
        val grid = assertNotNull(qrGridOf(Upi.payLink("zz.test@okhdfcbank", "ZZ Test Holder")))
        assertTrue(grid.size >= 21 && grid.all { it.size == grid.size })
        // The three corner marks of every QR code: a dark square at each but the bottom right.
        assertTrue(grid[0][0] && grid[0][grid.size - 1] && grid[grid.size - 1][0])
        // Drawn as the app draws it (black on white, a white edge) and read back by a QR reader: the same link.
        val link = Upi.payLink("zz.test@okhdfcbank", "ZZ Test Holder")
        val scale = 6; val edge = 4; val side = (grid.size + edge * 2) * scale
        val pixels = IntArray(side * side) { i ->
            val x = (i % side) / scale - edge; val y = (i / side) / scale - edge
            if (y in grid.indices && x in grid.indices && grid[y][x]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val read = com.google.zxing.MultiFormatReader().decode(
            com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(side, side, pixels))),
        ).text
        assertEquals(link, read)

        val codes = PasscodeItem(app = "ZZ Locker", account = "0000000000", codes = listOf(Passcode("Security PIN", "135790"), Passcode("", "zz word"), Passcode("MPIN", "")))
        assertEquals("Security PIN · Passcode · 0000000000", codes.line())
        assertFalse("135790" in codes.line())
        assertTrue(codes.samePasscodeAs(PasscodeItem(app = "zz locker", account = "0000000000")))
        assertFalse(codes.samePasscodeAs(PasscodeItem(app = "ZZ Locker", account = "1111111111")))
        assertTrue(gpay.sameAppAs(UpiAppItem(app = "google pay", phone = "9", upiIds = listOf(UpiId("ZZ.TEST@oksbi")))))
        assertFalse(gpay.sameAppAs(UpiAppItem(app = "PhonePe", phone = gpay.phone)))
    }

    @Test fun savedSealedExportedAndMerged() = runBlocking {
        val store = MemoryStore()
        val v = Vault(store); v.create("pw".toCharArray())
        val app = v.saveUpiApp(gpay)
        val code = v.savePasscode(PasscodeItem(app = "ZZ Locker", account = "0000000000", codes = listOf(Passcode("Security PIN", "135790"))))
        assertTrue(app.id.isNotEmpty() && code.id.isNotEmpty() && app.createdAt > 0)
        assertEquals(2, v.savedCount()); assertEquals(2, v.itemCount); assertEquals(2, v.exportCount())
        // Nothing of either is readable in the file.
        val file = store.map.getValue(Vault.FILE)
        listOf("zz.test@okhdfcbank", "ZZ Test Holder", "135790", "ZZ Locker", "2468").forEach { assertFalse(it in file, it) }

        // An edit keeps the item; lock and unlock bring both back.
        v.saveUpiApp(app.copy(name = "ZZ Main"))
        assertEquals(1, v.upiApps.value.size)
        v.lock(); assertEquals(0, v.savedCount()); assertTrue(v.upiApps.value.isEmpty() && v.passcodes.value.isEmpty())
        assertTrue(v.unlock("pw".toCharArray()))
        assertEquals("ZZ Main", v.upiApps.value.single().title)
        assertEquals("1111", v.upiApps.value.single().upiIds[1].pin)
        assertEquals("135790", v.passcodes.value.single().codes.single().code)
        val export = v.exportPlain(0)
        assertTrue("\"paymentApps\"" in export && "zz.test@oksbi" in export && "\"passcodes\"" in export && "135790" in export)

        // Another vault takes them once: the same app on the same ID, or the same app's passcodes, is not added twice.
        val other = Vault(MemoryStore()); other.create("other".toCharArray())
        other.savePasscode(PasscodeItem(app = "zz locker", account = "0000000000"))
        val r = other.merge(other.parseBackup(v.backup()!!)!!, "pw")!!
        assertEquals(1, r.added); assertEquals(1, r.skipped)
        assertEquals("zz.test@okhdfcbank", other.upiApps.value.single().mainId)
        assertEquals(0, other.merge(other.parseBackup(v.backup()!!)!!, "pw")!!.added)

        v.delete(app.id); v.delete(code.id)
        assertTrue(v.upiApps.value.isEmpty() && v.passcodes.value.isEmpty()); assertEquals(0, v.savedCount()); assertEquals(0, v.itemCount)
    }
}
