package com.arkhins.akashic.vault

import kotlinx.serialization.Serializable

/** One UPI ID of a payment app: the address people pay, the bank account behind it, and that account's UPI PIN. */
@Serializable
data class UpiId(
    /** "name@okhdfcbank". */
    val address: String = "",
    /** The bank account it draws on, as you would say it: "HDFC Bank", "SBI salary". */
    val bank: String = "",
    /** The UPI PIN typed to pay from that account: four or six digits. */
    val pin: String = "",
)

/**
 * A payment app as it is set up on your phone (Google Pay, PhonePe, Paytm): the UPI IDs and UPI
 * numbers it gave you, the mobile number it is registered on, and the PINs it asks for.
 */
@Serializable
data class UpiAppItem(
    val id: String = "",
    /** The app: "Google Pay". */
    val app: String = "",
    /** Your own name for it ("Mum's PhonePe"); blank shows the app. */
    val name: String = "",
    /** The name payers see: the one the app shows them, often shortened. */
    val holder: String = "",
    /** The banking name: the name on the bank account behind it, which can differ from [holder]. */
    val bankName: String = "",
    /** The mobile number the app is registered on: its SIM has to be in the phone. */
    val phone: String = "",
    /** The account the app is signed in with, like the Google account of Google Pay. */
    val email: String = "",
    val upiIds: List<UpiId> = emptyList(),
    /** UPI numbers: the mobile number or the 8 to 10 digits people can pay in place of an ID. */
    val upiNumbers: List<String> = emptyList(),
    /** The app's own lock: the passcode it asks for when it opens. */
    val appPin: String = "",
    /** The helpline, for a payment that went wrong. */
    val contact: String = "",
    val notes: String = "",
    /** An uploaded picture or a picked logo shown in place of the app's own: "" for none. */
    val iconId: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val title: String get() = name.ifBlank { app }.ifBlank { "Payment app" }

    /** The ID to hand out first. */
    val mainId: String get() = upiIds.firstOrNull { it.address.isNotBlank() }?.address.orEmpty()

    /** "name@okhdfcbank · +1 more": the one quiet line under the title. */
    fun line(): String {
        val ids = upiIds.count { it.address.isNotBlank() }
        return listOfNotNull(
            mainId.takeIf { it.isNotEmpty() }?.let { if (ids > 1) "$it · +${ids - 1} more" else it },
            upiNumbers.firstOrNull()?.takeIf { mainId.isEmpty() },
            phone.takeIf { mainId.isEmpty() && upiNumbers.isEmpty() && it.isNotBlank() },
        ).joinToString(" · ")
    }

    /**
     * What someone needs to pay you, as text to paste into a chat: never a PIN, the mobile or the
     * email. The app's name heads it ("Google Pay"), on a line of its own.
     */
    fun details(): String {
        val lines = (
            listOf("Name" to holder) + upiIds.filter { it.address.isNotBlank() }.map { "UPI ID" to it.address } + upiNumbers.map { "UPI number" to it }
        ).filter { it.second.isNotBlank() }.joinToString("\n") { "${it.first}: ${it.second}" }
        return listOf(app.trim(), lines).filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    /** The same app set up on the same number, or holding the same ID. */
    fun sameAppAs(o: UpiAppItem): Boolean =
        app.equals(o.app, true) && name.equals(o.name, true) &&
            (phone == o.phone || upiIds.any { a -> a.address.isNotBlank() && o.upiIds.any { it.address.equals(a.address, true) } })
}

/** Reading and checking UPI IDs and UPI numbers. */
object Upi {
    private val shape = Regex("^[a-z0-9._-]{2,256}@[a-z][a-z0-9]{1,63}$")

    /** What was typed, as an ID is written: small letters, no spaces. */
    fun cleanId(text: String): String = text.trim().lowercase().filter { it.isLetterOrDigit() || it in "._-@" }

    fun validId(id: String): Boolean = shape.matches(id)

    /** What to say under an ID being typed: null until its bank part is begun, or once it is well formed. */
    fun problem(id: String): String? =
        if (id.isBlank() || validId(id) || (id.count { it == '@' } == 1 && id.substringAfter('@').length < 2 && id.substringBefore('@').length >= 2)) null
        else if ('@' !in id) null
        else "A UPI ID reads name@bank"

    /** A UPI number as typed: digits only, at most the ten of a mobile number. */
    fun cleanNumber(text: String): String = text.filter { it in '0'..'9' }.take(10)

    /** Eight to ten digits. */
    fun validNumber(n: String): Boolean = n.length in 8..10 && n.all { it in '0'..'9' }

    /** The app an ID was made in, from the part after the @; null when the app can't tell. */
    fun appOf(id: String): String? = handles[id.substringAfter('@', "").lowercase()]

    /**
     * What a payer's app reads from a QR code: the ID to pay and the name to show, in rupees.
     * Only plain letters go in as they are, so the code is the same whatever the name is written in.
     */
    fun payLink(id: String, name: String): String =
        "upi://pay?pa=" + escaped(id.trim()) + (if (name.isNotBlank()) "&pn=" + escaped(name.trim()) else "") + "&cu=INR"

    private fun escaped(s: String): String = buildString {
        s.encodeToByteArray().forEach { b ->
            val ch = (b.toInt() and 0xFF).toChar()
            if (ch.code < 128 && (ch.isLetterOrDigit() || ch in "-._~@")) append(ch)
            else append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
        }
    }

    /** The endings each app gives its IDs. Only the widely known ones. */
    private val handles: Map<String, String> = buildMap {
        listOf("okhdfcbank", "okicici", "okaxis", "oksbi").forEach { put(it, "Google Pay") }
        listOf("ybl", "ibl", "axl").forEach { put(it, "PhonePe") }
        listOf("paytm", "ptyes", "ptaxis", "pthdfc", "ptsbi").forEach { put(it, "Paytm") }
        listOf("apl", "yapl", "rapl").forEach { put(it, "Amazon Pay") }
        listOf("waicici", "wahdfcbank", "waaxis", "wasbi").forEach { put(it, "WhatsApp") }
        put("upi", "BHIM")
    }
}

/** A payment app the app knows by name. [aka] is what else people call it. */
class PayApp(val name: String, val aka: List<String> = emptyList())

/** The UPI apps people in India use most, the big three first. */
object PayApps {
    val all: List<PayApp> = listOf(
        PayApp("Google Pay", listOf("GPay", "G Pay", "Tez")),
        PayApp("PhonePe", listOf("Phone Pe")),
        PayApp("Paytm"),
        PayApp("BHIM", listOf("BHIM UPI")),
        PayApp("Amazon Pay"),
        PayApp("CRED"),
        PayApp("WhatsApp", listOf("WhatsApp Pay")),
        PayApp("Navi"),
        PayApp("super.money", listOf("Super Money")),
        PayApp("MobiKwik"),
        PayApp("Freecharge"),
        PayApp("Airtel Thanks", listOf("Airtel Payments Bank")),
        PayApp("Jupiter"),
        PayApp("Fi", listOf("Fi Money")),
        PayApp("slice"),
        PayApp("FamApp", listOf("FamPay")),
        PayApp("Samsung Wallet", listOf("Samsung Pay")),
    )

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** The app [name] means, by its name or what else it is called. */
    fun find(name: String): PayApp? {
        val n = norm(name)
        if (n.isEmpty()) return null
        return all.firstOrNull { a -> (listOf(a.name) + a.aka).any { norm(it) == n } }
    }

    /** Apps to offer while a name is typed: all of them at first, then the ones it could be. */
    fun search(text: String, limit: Int): List<PayApp> {
        val n = norm(text)
        if (n.isEmpty()) return all.take(limit)
        return all.filter { a -> (listOf(a.name) + a.aka).any { norm(it).contains(n) } }.take(limit)
    }
}

/** One passcode of an app or a site, with what it is for. */
@Serializable
data class Passcode(
    /** What the app calls it: "MPIN", "Security PIN". */
    val label: String = "",
    val code: String = "",
)

/**
 * The passcodes an app or a site asks for in place of, or after, a password: DigiLocker's security
 * PIN, a bank app's MPIN and transaction PIN, a site's secret word.
 */
@Serializable
data class PasscodeItem(
    val id: String = "",
    /** The app or site: "DigiLocker". */
    val app: String = "",
    /** Who it is for: the mobile number, user ID or email the app knows you by. */
    val account: String = "",
    val codes: List<Passcode> = emptyList(),
    /** The site's address, when it is a site. */
    val url: String = "",
    val notes: String = "",
    /** An uploaded picture or a picked logo: "" for none. */
    val iconId: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val title: String get() = app.ifBlank { "Passcode" }

    /** "MPIN · Transaction PIN · 98••••3210": the one quiet line under the title. Never a code. */
    fun line(): String = (codes.filter { it.code.isNotEmpty() }.map { it.label.ifBlank { "Passcode" } } + listOf(account)).filter { it.isNotBlank() }.joinToString(" · ")

    /** The same app for the same person. */
    fun samePasscodeAs(o: PasscodeItem): Boolean = app.equals(o.app, true) && account.equals(o.account, true)
}

/** What apps call their passcodes, to pick from. */
object PasscodeLabels {
    val all = listOf("Passcode", "MPIN", "Login PIN", "Transaction PIN", "Security PIN", "App lock", "Secret word")
}
