package com.arkhins.akashic.vault

import com.arkhins.akashic.platform.nowMillis
import kotlinx.serialization.Serializable

/**
 * A file kept with an ID or a vehicle: a photo of the card, the certificate's PDF, the insurance
 * policy. It lives inside the item, so it is encrypted, backed up and synced with it.
 */
@Serializable
data class Attachment(
    val name: String,
    /** "image/jpeg", "image/png", "application/pdf"… */
    val type: String = "",
    /** The file, base64. */
    val data: String,
    val addedAt: Long = 0,
) {
    val isPicture: Boolean get() = type.startsWith("image/")
    val isPdf: Boolean get() = type == "application/pdf"

    companion object {
        /** The biggest file kept: the vault is one file that syncs, so a scan or a PDF has to stay small. */
        const val MAX_BYTES = 2 * 1024 * 1024

        /** The type of a file from its name, and failing that from its first bytes. */
        fun typeOf(name: String, bytes: ByteArray): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                ext == "pdf" || bytes.startsWith("%PDF") -> "application/pdf"
                ext == "png" || bytes.startsWith("\u0089PNG") -> "image/png"
                ext in setOf("jpg", "jpeg") || (bytes.size > 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) -> "image/jpeg"
                ext == "webp" -> "image/webp"
                ext == "gif" -> "image/gif"
                ext == "bmp" -> "image/bmp"
                else -> "application/octet-stream"
            }
        }

        private fun ByteArray.startsWith(s: String) = size >= s.length && s.indices.all { this[it] == s[it].code.toByte() }
    }
}

/** One more labelled value on a document: a licence's vehicle classes, a certificate's community. */
@Serializable
data class IdField(val label: String, val value: String)

/** A personal document: Aadhaar, PAN, a driving licence, a certificate. */
@Serializable
data class IdDocItem(
    val id: String = "",
    /** One of [IdKinds]. */
    val kind: String = IdKinds.AADHAAR,
    /** Your own name for it, for an "other" document or to tell two apart ("Amma's PAN"). */
    val label: String = "",
    /** The document's number, as printed: letters and digits, spaces left out. */
    val number: String = "",
    /** The name on it. */
    val name: String = "",
    /** Date of birth, UTC midnight in milliseconds; 0 when not set. */
    val dob: Long = 0,
    /** "Male", "Female", "Transgender", or "" */
    val gender: String = "",
    /** Father's, mother's or spouse's name, or "C/O" on an Aadhaar. */
    val relation: String = "",
    val address: String = "",
    /** Who issued it: UIDAI, the RTO, the tahsildar, the passport office. */
    val issuer: String = "",
    val issuedOn: Long = 0,
    /** When it runs out; 0 when it doesn't. */
    val validTill: Long = 0,
    val more: List<IdField> = emptyList(),
    /** A photo of the card's front, or for a one-page document the whole page. */
    val front: Attachment? = null,
    /** A photo of the card's back (a passport's address page); none for a one-page document. */
    val back: Attachment? = null,
    /** A card's full A4 sheet too, when there is one: the e-Aadhaar printout, the e-PAN letter. */
    val page: Attachment? = null,
    /** The holder's photo: from an Aadhaar's Secure QR, kept as a small JPEG. */
    val face: Attachment? = null,
    /** A ration card's family members, by name, as the back of the card lists them. */
    val members: List<String> = emptyList(),
    val files: List<Attachment> = emptyList(),
    val notes: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val kindInfo: IdKind get() = IdKinds.of(kind)
    val title: String get() = label.ifBlank { kindInfo.label }

    /** The number grouped as it is printed: "1234 5678 9012" for an Aadhaar. */
    val shownNumber: String get() = IdKinds.group(kind, number)

    /**
     * The number as lists show it. An Aadhaar shows only its last four digits, as UIDAI's masked
     * Aadhaar does; the rest show whole, as they are printed for anyone who sees the card.
     */
    val maskedNumber: String
        get() = when {
            kind == IdKinds.AADHAAR && number.length >= 4 -> "XXXX XXXX " + number.takeLast(4)
            kind == IdKinds.AADHAAR -> more.firstOrNull { it.label == IdKinds.LAST4 }?.value?.let { "XXXX XXXX $it" }.orEmpty()
            else -> shownNumber
        }

    /** "Sam Rivera · XXXX XXXX 1234": the one quiet line under the title. */
    fun line(): String = listOf(name, maskedNumber).filter { it.isNotBlank() }.joinToString(" · ")

    fun sameDocAs(o: IdDocItem): Boolean =
        kind == o.kind && if (number.isNotEmpty() || o.number.isNotEmpty()) number.equals(o.number, true) else name.equals(o.name, true) && label.equals(o.label, true)
}

/** What a kind of document is called and which of its fields matter. */
class IdKind(
    val id: String,
    val label: String,
    /** What its number is called. */
    val numberLabel: String,
    val numberHint: String,
    /** Typed on the number pad. */
    val digits: Boolean = false,
    /** Typed in capitals. */
    val caps: Boolean = true,
    val hasDob: Boolean = true,
    val hasGender: Boolean = false,
    /** What the relation field is called on this document, null when it has none. */
    val relation: String? = null,
    val hasAddress: Boolean = false,
    val hasIssued: Boolean = true,
    val hasValid: Boolean = false,
    val issuerHint: String = "",
    /** More values this document usually carries, offered as chips. */
    val extras: List<String> = emptyList(),
    /** What its QR holds, when the app can read it; null when there is nothing to read. */
    val scan: String? = null,
    /** The size it is printed at: a card, a passport's page, or a whole A4 sheet (a certificate). */
    val paper: Paper = Paper.CARD,
    /** What each photo of it is called: "Front" and "Back", "Photo page" and "Address page", or one "Page". */
    val sides: List<String> = listOf("Front", "Back"),
) {
    /** A card or a passport, with sides; false for a document that is one A4 page. */
    val card: Boolean get() = paper != Paper.A4
}

/** The real size a document is printed at, in millimetres. */
enum class Paper(val widthMm: Float, val heightMm: Float) {
    /** ID-1, the size of a bank card: Aadhaar, PAN, a licence, a voter ID, an RC. */
    CARD(85.6f, 54f),
    /** An Indian passport's open page. */
    PASSPORT(125f, 88f),
    A4(210f, 297f),
    /** A passport-size photo, 35 by 45 mm: the face printed on a card. */
    PHOTO(35f, 45f);

    val aspect: Float get() = widthMm / heightMm
    /** Its pixels at 300 dpi: as sharp as a printer prints it. */
    val widthPx: Int get() = (widthMm / 25.4f * DPI).toInt()
    val heightPx: Int get() = (heightMm / 25.4f * DPI).toInt()

    companion object { const val DPI = 300 }
}

object IdKinds {
    const val AADHAAR = "aadhaar"
    const val PAN = "pan"
    const val DL = "dl"
    const val VOTER = "voter"
    const val PASSPORT = "passport"
    const val RATION = "ration"
    const val ABHA = "abha"
    const val COMMUNITY = "community"
    const val BIRTH = "birth"
    const val OTHER = "other"
    /** The label of the extra value an Aadhaar QR gives in place of the whole number. */
    const val LAST4 = "Last 4 digits"
    private val PAGE = listOf("Page")

    val all = listOf(
        IdKind(AADHAAR, "Aadhaar", "Aadhaar number", "1234 5678 9012", digits = true, hasGender = true, relation = "C/O", hasAddress = true,
            issuerHint = "UIDAI", extras = listOf("VID", "Mobile (last 4)", "Enrolment number"), scan = "Scan the QR on the Aadhaar, the e-Aadhaar PDF or mAadhaar"),
        IdKind(PAN, "PAN", "PAN", "ABCDE1234F", relation = "Father's name", issuerHint = "Income Tax Department", extras = listOf("Aadhaar linked")),
        IdKind(DL, "Driving licence", "Licence number", "TN01 20190001234", hasGender = false, relation = "S/D/W of", hasAddress = true, hasValid = true,
            issuerHint = "RTO", extras = listOf("Vehicle classes", "Blood group", "Valid (transport)", "First issued", "Organ donor", "Badge number", "Emergency contact")),
        IdKind(VOTER, "Voter ID", "EPIC number", "ABC1234567", hasGender = true, relation = "Father's / husband's name", hasAddress = true,
            issuerHint = "Election Commission of India", extras = listOf("Assembly constituency", "Part number", "Serial number")),
        IdKind(PASSPORT, "Passport", "Passport number", "A1234567", hasGender = true, relation = "Father's name", hasAddress = true, hasValid = true,
            issuerHint = "Place of issue", extras = listOf("File number", "Place of birth", "Spouse", "Old passport"), scan = "Reads the passport number",
            paper = Paper.PASSPORT, sides = listOf("Photo page", "Address page")),
        IdKind(RATION, "Ration card", "Card number", "330012345678", digits = false, relation = "Father / husband", hasAddress = true,
            issuerHint = "Civil Supplies", extras = listOf("Card type", "Fair price shop", "Taluk")),
        IdKind(ABHA, "ABHA", "ABHA number", "12-3456-7890-1234", digits = true, hasGender = true, issuerHint = "National Health Authority",
            extras = listOf("ABHA address"), scan = "Scan the QR on the ABHA card", sides = listOf("Card")),
        IdKind(COMMUNITY, "Community certificate", "Certificate number", "TN-1234567890", hasDob = false, relation = "Father's name", hasAddress = true,
            issuerHint = "Tahsildar", extras = listOf("Community", "Caste", "Category"), scan = "Reads the certificate number from its QR", paper = Paper.A4, sides = PAGE),
        IdKind(BIRTH, "Birth certificate", "Registration number", "B-2001-12345", hasGender = true, relation = "Mother's / father's name",
            issuerHint = "Registrar of births", extras = listOf("Place of birth", "Mother's name", "Father's name"), scan = "Reads the registration number from its QR", paper = Paper.A4, sides = PAGE),
        IdKind(OTHER, "Other document", "Number", "", caps = false, hasValid = true, extras = listOf(), paper = Paper.A4, sides = PAGE),
    )

    fun of(id: String): IdKind = all.firstOrNull { it.id == id } ?: all.last()

    /** The number as it is printed: Aadhaar in fours, ABHA as 2-4-4-4. */
    fun group(kind: String, number: String): String = when (kind) {
        AADHAAR -> number.chunked(4).joinToString(" ")
        ABHA -> if (number.length == 14) "${number.take(2)}-${number.substring(2, 6)}-${number.substring(6, 10)}-${number.substring(10)}" else number
        else -> number
    }

    /** What is typed, kept as it is printed with the spaces and dashes left out (an ABHA keeps its digits only). */
    fun clean(kind: String, typed: String): String {
        val t = typed.trim()
        return when (kind) {
            AADHAAR, ABHA -> t.filter { it.isDigit() }
            OTHER -> t
            else -> t.filter { it.isLetterOrDigit() || it == '/' || it == '-' }.uppercase().let { if (kind == DL) it.replace("-", "") else it }
        }
    }

    /** Why the number doesn't look right for its kind, or null when it does (or can't be checked). */
    fun problem(kind: String, number: String): String? = when {
        number.isEmpty() -> null
        kind == AADHAAR && (number.length != 12 || !Verhoeff.valid(number)) -> "An Aadhaar number is 12 digits, and this one doesn't check out"
        kind == PAN && !Regex("[A-Z]{5}[0-9]{4}[A-Z]").matches(number) -> "A PAN is 5 letters, 4 digits and a letter"
        kind == ABHA && number.length != 14 -> "An ABHA number is 14 digits"
        kind == VOTER && !Regex("[A-Z]{3}[0-9]{7}").matches(number) -> "An EPIC number is usually 3 letters and 7 digits"
        kind == PASSPORT && !Regex("[A-Z][0-9]{7}").matches(number) -> "An Indian passport number is a letter and 7 digits"
        else -> null
    }
}

/** The check digit Aadhaar numbers end in (Verhoeff), so a typo is caught. */
object Verhoeff {
    private val d = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5), intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
        intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7), intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8), intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
        intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2), intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3), intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
        intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0),
    )
    private val p = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4), intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
        intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7), intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0), intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
        intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5), intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8),
    )

    fun valid(number: String): Boolean {
        if (number.isEmpty() || !number.all { it.isDigit() }) return false
        var c = 0
        number.reversed().forEachIndexed { i, ch -> c = d[c][p[i % 8][ch - '0']] }
        return c == 0
    }
}

// ---- vehicles ----

/** One visit to the workshop. */
@Serializable
data class ServiceVisit(
    val date: Long = 0,
    /** The odometer, in km; 0 when not noted. */
    val km: Int = 0,
    val workshop: String = "",
    /** What it cost, as typed ("4,250"). */
    val cost: String = "",
    val notes: String = "",
)

/** A vehicle: what its RC says, its insurance, PUC, tax and FASTag, and its service history. */
@Serializable
data class VehicleItem(
    val id: String = "",
    /** The registration number, as printed, spaces left out: "KA01AB1234". */
    val number: String = "",
    /** One of [VehicleKinds]. */
    val kind: String = "car",
    /** The maker: "Maruti Suzuki", "Honda". Its logo is the vehicle's picture. */
    val maker: String = "",
    val model: String = "",
    val variant: String = "",
    val colour: String = "",
    /** One of [VehicleKinds.fuels]' ids. */
    val fuel: String = "",
    /** The year it was made; 0 when not set. */
    val year: Int = 0,
    // What the RC says.
    val owner: String = "",
    /** "Son/Wife/Daughter of" on the RC, for an individual owner. */
    val ownerRelation: String = "",
    /** The owner's address as the RC prints it. */
    val ownerAddress: String = "",
    /** The RC's body type: "SOLO WITH PILLION", "SALOON". */
    val bodyType: String = "",
    /** The RC's back, as typed: cylinders, horse power (BHP/kW), wheel base (mm), unladen and laden weight (kg). */
    val cylinders: String = "",
    val power: String = "",
    val wheelBase: String = "",
    val unladen: String = "",
    val laden: String = "",
    /** When the smart card itself was printed; 0 when not set. */
    val cardIssued: Long = 0,
    /** 1 for the first owner; 0 when not set. */
    val ownerSerial: Int = 0,
    val regDate: Long = 0,
    /** Registered till (15 years for a private car, then renewed); 0 when not set. */
    val regValidTill: Long = 0,
    val rto: String = "",
    /** The RC's vehicle class: "Motor Car (LMV)", "M-Cycle/Scooter (2WN)". */
    val vehicleClass: String = "",
    val chassis: String = "",
    val engine: String = "",
    /** Engine size in cc, or the motor's power for an EV, as typed. */
    val cc: String = "",
    val seats: Int = 0,
    /** "BS VI". */
    val norms: String = "",
    /** The bank or lender it is hypothecated to; "" when it is paid off. */
    val financier: String = "",
    // Insurance.
    val insurer: String = "",
    val policyNumber: String = "",
    /** "Comprehensive", "Third party", "Own damage". */
    val policyType: String = "",
    val insuredFrom: Long = 0,
    val insuredTill: Long = 0,
    /** The insured value, as typed. */
    val idv: String = "",
    /** No-claim bonus, as typed ("25%"). */
    val ncb: String = "",
    // PUC, tax, fitness.
    val pucNumber: String = "",
    val pucTill: Long = 0,
    val taxTill: Long = 0,
    val fitnessTill: Long = 0,
    // FASTag.
    val fastagBank: String = "",
    val fastagId: String = "",
    val services: List<ServiceVisit> = emptyList(),
    /** Photos of the RC card's two sides. */
    val front: Attachment? = null,
    val back: Attachment? = null,
    /** The insurance policy's first page and the PUC certificate, each a whole A4 sheet. */
    val insurancePage: Attachment? = null,
    val pucPage: Attachment? = null,
    val files: List<Attachment> = emptyList(),
    val notes: String = "",
    /** An uploaded picture or a picked logo shown in place of the maker's: "" for none. */
    val iconId: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
) {
    val title: String get() = listOf(maker, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { VehicleKinds.label(kind) }

    /** "KA 01 AB 1234": the number spaced as a plate shows it. */
    val plate: String get() = VehicleKinds.plate(number)

    /** "KA 01 AB 1234 · Petrol · 2021": the one quiet line under the title. */
    fun line(): String = listOf(plate, VehicleKinds.fuelLabel(fuel), if (year > 0) "$year" else "").filter { it.isNotBlank() }.joinToString(" · ")

    /** Every date that runs out, with what it is: insurance, PUC, tax, fitness, the registration. */
    fun deadlines(): List<Pair<String, Long>> = listOf(
        "Insurance" to insuredTill, "PUC" to pucTill, "Road tax" to taxTill, "Fitness" to fitnessTill, "Registration" to regValidTill,
    ).filter { it.second > 0 }

    fun sameVehicleAs(o: VehicleItem): Boolean =
        if (number.isNotEmpty() || o.number.isNotEmpty()) number.equals(o.number, true) else title.equals(o.title, true)
}

object VehicleKinds {
    val all = listOf("car" to "Car", "motorcycle" to "Motorcycle", "scooter" to "Scooter", "auto" to "Auto", "truck" to "Goods vehicle", "other" to "Other")
    val fuels = listOf("petrol" to "Petrol", "diesel" to "Diesel", "cng" to "CNG", "electric" to "Electric", "hybrid" to "Hybrid", "lpg" to "LPG")
    val policyTypes = listOf("Comprehensive", "Third party", "Own damage")

    /** Makers sold in India, for the maker chips: their logo comes from the brand catalog where it has one. */
    val makers = listOf(
        "Maruti Suzuki", "Hyundai", "Tata", "Mahindra", "Kia", "Toyota", "Honda", "MG", "Skoda", "Volkswagen", "Renault", "Nissan",
        "Citroën", "Jeep", "BMW", "Mercedes-Benz", "Audi", "Volvo", "BYD", "Ford",
        "Hero", "Bajaj", "TVS", "Royal Enfield", "Yamaha", "Suzuki", "KTM", "Ather", "Ola Electric", "Jawa", "Kawasaki", "Harley-Davidson", "Ducati", "Vespa",
    )

    /** Makers for each kind, best known first: the chips offer these first for that kind. */
    private val byKind = mapOf(
        "car" to listOf("Maruti Suzuki", "Hyundai", "Tata", "Mahindra", "Kia", "Toyota", "Honda", "MG", "Skoda", "Volkswagen", "Renault", "Nissan",
            "Citroën", "Jeep", "BMW", "Mercedes-Benz", "Audi", "Volvo", "BYD", "Ford"),
        "scooter" to listOf("Honda", "TVS", "Suzuki", "Hero", "Ather", "Ola Electric", "Bajaj", "Yamaha", "Vespa"),
        "motorcycle" to listOf("Hero", "Honda", "Bajaj", "TVS", "Royal Enfield", "Yamaha", "Suzuki", "KTM", "Jawa", "Kawasaki", "Harley-Davidson", "Ducati", "BMW"),
        "auto" to listOf("Bajaj", "TVS", "Piaggio", "Mahindra"),
        "truck" to listOf("Tata", "Ashok Leyland", "Mahindra", "Eicher", "BharatBenz", "Maruti Suzuki"),
    )

    /**
     * The maker chips to offer: those for [kind] first, then the rest; once something is typed, only the makers
     * whose name holds it (Honda for "hon"), those starting with it first.
     */
    fun makersFor(kind: String, typed: String): List<String> {
        val all = ((byKind[kind] ?: emptyList()) + makers + byKind.values.flatten()).distinct()
        val t = typed.trim()
        if (t.isEmpty()) return all
        if (all.any { it.equals(t, true) }) return all.sortedByDescending { it.equals(t, true) }
        return all.filter { it.contains(t, true) }.sortedByDescending { it.startsWith(t, true) }
    }

    fun label(id: String) = all.firstOrNull { it.first == id }?.second ?: "Vehicle"
    fun fuelLabel(id: String) = fuels.firstOrNull { it.first == id }?.second ?: ""

    /** An electric vehicle gets a green plate. */
    fun electric(fuel: String) = fuel == "electric"

    /** Commercial vehicles (an auto, a goods vehicle) carry a yellow plate. */
    fun commercial(kind: String) = kind == "auto" || kind == "truck"

    /** The letters and digits of what is typed, in capitals. */
    fun clean(typed: String) = typed.filter { it.isLetterOrDigit() }.uppercase()

    /** "KA01AB1234" as "KA 01 AB 1234"; a Bharat series "22BH1234AA" as "22 BH 1234 AA"; anything else as typed. */
    fun plate(number: String): String {
        Regex("^([A-Z]{2})(\\d{1,2})([A-Z]{0,3})(\\d{1,4})$").matchEntire(number)?.let { m ->
            return m.groupValues.drop(1).filter { it.isNotEmpty() }.joinToString(" ")
        }
        Regex("^(\\d{2})(BH)(\\d{4})([A-Z]{1,2})$").matchEntire(number)?.let { m -> return m.groupValues.drop(1).joinToString(" ") }
        return number
    }

    /** True when [number] looks like an Indian registration number. */
    fun looksLikePlate(number: String) =
        Regex("^[A-Z]{2}\\d{1,2}[A-Z]{0,3}\\d{1,4}$").matches(number) || Regex("^\\d{2}BH\\d{4}[A-Z]{1,2}$").matches(number)
}

// ---- dates ----

/** Days written the Indian way (16-12-2026), kept as UTC midnight in milliseconds. */
object Dates {
    private const val DAY = 86_400_000L
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /**
     * The day in [text]: 16-12-2026, 16/12/2026, 16.12.2026, 16122026, 2026-12-16, or 16 Dec 2026.
     * Null when it isn't a real day.
     */
    fun parse(text: String): Long? {
        val t = text.trim().lowercase()
        if (t.isEmpty()) return null
        Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})$").matchEntire(t)?.let { m ->
            return of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        Regex("^(\\d{1,2})[-/. ](\\d{1,2})[-/. ](\\d{4})$").matchEntire(t)?.let { m ->
            return of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        }
        Regex("^(\\d{1,2})[-/. ]?([a-z]{3})[a-z]*[-/. ,]*(\\d{4})$").matchEntire(t)?.let { m ->
            val month = MONTHS.indexOf(m.groupValues[2]) + 1
            return if (month == 0) null else of(m.groupValues[3].toInt(), month, m.groupValues[1].toInt())
        }
        if (t.length == 8 && t.all { it.isDigit() }) return of(t.substring(4).toInt(), t.substring(2, 4).toInt(), t.take(2).toInt())
        return null
    }

    /** UTC midnight of the day, or null when the day doesn't exist (31-02). */
    fun of(year: Int, month: Int, day: Int): Long? {
        if (year !in 1900..2200 || month !in 1..12 || day < 1) return null
        val days = daysIn(year, month)
        if (day > days) return null
        // Days-from-civil (Howard Hinnant).
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = (month + 9) % 12
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return (era * 146097L + doe - 719468) * DAY
    }

    private fun daysIn(year: Int, month: Int) = when (month) {
        2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

    /** (year, month, day) of a day kept by [of]. */
    fun parts(millis: Long): Triple<Int, Int, Int> {
        val z = millis.floorDiv(DAY) + 719468
        val era = z.floorDiv(146097L)
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + if (m <= 2) 1 else 0
        return Triple(y.toInt(), m.toInt(), d.toInt())
    }

    /** "16-12-2026", for a field being edited; "" for none. */
    fun field(millis: Long): String = if (millis == 0L) "" else parts(millis).let { (y, m, d) -> "${d.toString().padStart(2, '0')}-${m.toString().padStart(2, '0')}-$y" }

    /** "16 Dec 2026"; "" for none. */
    fun show(millis: Long): String = if (millis == 0L) "" else parts(millis).let { (y, m, d) -> "$d ${MONTHS[m - 1].replaceFirstChar { it.uppercase() }} $y" }

    /** Whole days from today to [millis]: 0 on the day itself, negative once past. */
    fun daysLeft(millis: Long, now: Long = nowMillis()): Long = millis.floorDiv(DAY) - now.floorDiv(DAY)

    /** Age in whole years on [now]. */
    fun age(dob: Long, now: Long = nowMillis()): Int {
        val (y, m, d) = parts(dob)
        val (ny, nm, nd) = parts(now)
        return ny - y - if (nm < m || (nm == m && nd < d)) 1 else 0
    }

    /** "Expired 3 days ago", "Runs out today", "12 days left", "Valid till 16 Dec 2027". [soonDays] marks how near counts as soon. */
    fun status(millis: Long, now: Long = nowMillis(), soonDays: Int = 30): Pair<String, Due> {
        val left = daysLeft(millis, now)
        return when {
            left < 0 -> (if (left == -1L) "Expired yesterday" else "Expired ${-left} days ago") to Due.EXPIRED
            left == 0L -> "Runs out today" to Due.SOON
            left <= soonDays -> (if (left == 1L) "1 day left" else "$left days left") to Due.SOON
            else -> "Valid till ${show(millis)}" to Due.OK
        }
    }

    enum class Due { OK, SOON, EXPIRED }
}
