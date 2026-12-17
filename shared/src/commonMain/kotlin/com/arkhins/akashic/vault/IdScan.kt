package com.arkhins.akashic.vault

import com.arkhins.akashic.platform.Unpack

/**
 * Reading the QR codes on Indian documents, all on the device: nothing is sent anywhere.
 *
 * - Aadhaar's Secure QR (on the card, e-Aadhaar and mAadhaar): a long decimal number that is a
 *   gzip of the details, split by byte 255. It holds the name, date of birth, gender, address and
 *   the last 4 digits of the number, not the whole number, and the holder's photo (JPEG 2000).
 * - Aadhaar's older QR: XML with every detail, the whole number included.
 * - Other cards: the number is picked out of whatever text the QR holds.
 */
object IdScan {

    /** What the scan found, ready to fill a form. Null when nothing useful was in it. */
    class Found(
        val kind: String,
        val number: String = "",
        val name: String = "",
        val dob: Long = 0,
        val gender: String = "",
        val relation: String = "",
        val address: String = "",
        val more: List<IdField> = emptyList(),
        /** The holder's photo as it is in the QR (JPEG 2000), when there is one. */
        val photo: ByteArray? = null,
        /** A short line for the snackbar: what was read. */
        val said: String,
    )

    /** Reads [text] scanned for a document of [kind]. An Aadhaar QR is known by itself whatever was asked for. */
    fun read(kind: String, text: String): Found? {
        val t = text.trim()
        if (t.isEmpty()) return null
        aadhaar(t)?.let { return it }
        val upper = t.uppercase()
        val number = when (kind) {
            IdKinds.PAN -> Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b").find(upper)?.value
            IdKinds.VOTER -> Regex("\\b[A-Z]{3}[0-9]{7}\\b").find(upper)?.value
            IdKinds.PASSPORT -> Regex("\\b[A-Z][0-9]{7}\\b").find(upper)?.value
            IdKinds.DL -> Regex("\\b[A-Z]{2}[- ]?[0-9]{2}[- ]?(?:[0-9]{4})?[- ]?[0-9]{7,11}\\b").find(upper)?.value?.filter { it.isLetterOrDigit() }
            IdKinds.ABHA -> Regex("\\b\\d{2}-?\\d{4}-?\\d{4}-?\\d{4}\\b").find(t)?.value?.filter { it.isDigit() }
            IdKinds.AADHAAR -> Regex("\\b\\d{4} ?\\d{4} ?\\d{4}\\b").find(t)?.value?.filter { it.isDigit() }?.takeIf { Verhoeff.valid(it) }
            else -> null
        }
        val pairs = keyValues(t)
        val name = pairs.firstNotNullOfOrNull { (k, v) -> v.takeIf { k == "name" || k.endsWith(" name") && !k.startsWith("father") && !k.startsWith("mother") } }.orEmpty()
        val dob = pairs.firstNotNullOfOrNull { (k, v) -> if (k == "dob" || k.contains("birth")) Dates.parse(v) else null } ?: 0L
        if (number == null && name.isEmpty()) return null
        return Found(kind, number = number.orEmpty(), name = name, dob = dob, said = if (number != null) "Read the number" else "Read the name")
    }

    /** "Key: value" or "key=value" lines, keys in lower case. */
    private fun keyValues(t: String): List<Pair<String, String>> =
        t.lines().mapNotNull { line ->
            val i = line.indexOfFirst { it == ':' || it == '=' }
            if (i <= 0) null else line.take(i).trim().lowercase() to line.drop(i + 1).trim().trim('"')
        }.filter { it.second.isNotEmpty() }

    // ---- Aadhaar ----

    /** An Aadhaar QR of either kind, or null when [t] isn't one. */
    fun aadhaar(t: String): Found? = when {
        t.length > 300 && t.all { it.isDigit() } -> secureQr(t)
        t.contains("PrintLetterBarcodeData", ignoreCase = true) || (t.startsWith("<") && Regex("\\buid=\"\\d{12}\"").containsMatchIn(t)) -> xmlQr(t)
        else -> null
    }

    private fun secureQr(digits: String): Found? {
        val packed = Unpack.decimalToBytes(digits) ?: return null
        val data = Unpack.gunzip(packed) ?: return null
        // The text fields are the parts before the photo, split by byte 255, in ISO-8859-1.
        val fields = mutableListOf<String>()
        var start = 0
        for (i in data.indices) {
            if (data[i] == 0xFF.toByte()) {
                fields += latin1(data, start, i)
                start = i + 1
                if (fields.size >= 19) break
            }
        }
        if (fields.size < 16) return null
        // Version 2 and later start with "V2"; version 1 starts with the email and mobile indicator.
        val f = if (Regex("^V\\d+$").matches(fields[0])) fields.drop(1) else fields
        val ref = f.getOrElse(1) { "" }
        val name = f.getOrElse(2) { "" }
        if (name.isBlank() || ref.length < 4 || !ref.take(4).all { it.isDigit() }) return null
        val careOf = f.getOrElse(5) { "" }
        // district 6, landmark 7, house 8, location 9, pincode 10, post office 11, state 12, street 13, sub-district 14, VTC 15.
        val address = listOf(f.getOrElse(8) { "" }, f.getOrElse(13) { "" }, f.getOrElse(7) { "" }, f.getOrElse(9) { "" }, f.getOrElse(15) { "" },
            f.getOrElse(11) { "" }, f.getOrElse(14) { "" }, f.getOrElse(6) { "" }, f.getOrElse(12) { "" })
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ") +
            f.getOrElse(10) { "" }.trim().let { if (it.isNotEmpty()) " $it" else "" }
        val mobile = f.getOrElse(16) { "" }.takeIf { it.length == 4 && it.all(Char::isDigit) }
        // The photo follows the text; after it may come the email and mobile hashes and then UIDAI's
        // 256-byte signature. Only the signature is cut off here: the picture ends at its own end
        // marker, and the decoder tries again without the hashes if what follows gets in the way.
        val photoAt = com.arkhins.akashic.platform.jp2Start(data)
        val photoEnd = data.size - 256
        val photo = if (photoAt >= 0 && photoEnd > photoAt + 64) data.copyOfRange(photoAt, photoEnd) else null
        return Found(
            IdKinds.AADHAAR, number = "", name = name, dob = Dates.parse(f.getOrElse(3) { "" }) ?: 0L, gender = gender(f.getOrElse(4) { "" }),
            relation = careOf.replace(Regex("^\\s*[CSDWcsdw]\\s*/\\s*[Oo]\\s*:?\\s*"), "").trim(), address = address.trim(),
            more = listOfNotNull(IdField(IdKinds.LAST4, ref.take(4)), mobile?.let { IdField("Mobile (last 4)", it) }),
            photo = photo,
            said = if (photo != null) "Read the Aadhaar's Secure QR, photo too" else "Read the Aadhaar's Secure QR: no photo found in it",
        )
    }

    private fun xmlQr(t: String): Found? {
        fun attr(n: String) = Regex("\\b$n=\"([^\"]*)\"").find(t)?.groupValues?.get(1)?.trim().orEmpty()
        val uid = attr("uid").filter { it.isDigit() }
        val name = attr("name")
        if (uid.length != 12 && name.isEmpty()) return null
        val dob = Dates.parse(attr("dob")) ?: attr("yob").toIntOrNull()?.let { Dates.of(it, 1, 1) } ?: 0L
        val address = listOf("house", "street", "lm", "loc", "vtc", "po", "subdist", "dist", "state").map { attr(it) }
            .filter { it.isNotEmpty() }.distinct().joinToString(", ") + attr("pc").let { if (it.isNotEmpty()) " $it" else "" }
        return Found(
            IdKinds.AADHAAR, number = uid, name = name, dob = dob, gender = gender(attr("gender")),
            relation = attr("co").removePrefix("C/O").removePrefix(":").trim(), address = address.trim(),
            more = if (attr("dob").isEmpty() && attr("yob").isNotEmpty()) listOf(IdField("Year of birth", attr("yob"))) else emptyList(),
            said = "Read the Aadhaar's QR",
        )
    }

    private fun gender(g: String) = when (g.trim().uppercase()) {
        "M", "MALE" -> "Male"
        "F", "FEMALE" -> "Female"
        "T", "TRANSGENDER" -> "Transgender"
        else -> ""
    }

    private fun latin1(b: ByteArray, from: Int, to: Int): String = buildString(to - from) { for (i in from until to) append((b[i].toInt() and 0xFF).toChar()) }

    // ---- vehicles ----

    /** What a vehicle QR or text gives: its registration number, and the RC's details when it spells them out. */
    class FoundVehicle(val number: String, val chassis: String, val engine: String, val values: Map<String, String>)

    fun vehicle(text: String): FoundVehicle? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val upper = t.uppercase()
        val number = Regex("\\b[A-Z]{2}[- ]?\\d{1,2}[- ]?[A-Z]{0,3}[- ]?\\d{1,4}\\b").findAll(upper).map { VehicleKinds.clean(it.value) }.firstOrNull { VehicleKinds.looksLikePlate(it) }
            ?: Regex("\\b\\d{2}[- ]?BH[- ]?\\d{4}[- ]?[A-Z]{1,2}\\b").find(upper)?.value?.let(VehicleKinds::clean)
        val pairs = keyValues(t).toMap()
        fun pick(vararg keys: String) = pairs.entries.firstOrNull { (k, _) -> keys.any { k.contains(it) } }?.value.orEmpty()
        val chassis = pick("chassis", "vin").ifEmpty { Regex("\\b[A-HJ-NPR-Z0-9]{17}\\b").find(upper)?.value.orEmpty() }
        val engine = pick("engine", "motor no")
        val values = mapOf(
            "owner" to pick("owner name", "owner"), "maker" to pick("maker", "manufacturer", "make"), "model" to pick("model"),
            "fuel" to pick("fuel"), "colour" to pick("colour", "color"), "rto" to pick("registering authority", "rto"),
            "class" to pick("vehicle class", "class"), "regDate" to pick("reg date", "registration date", "date of registration"),
            "financier" to pick("financier", "hypothecat"), "insurer" to pick("insurance company", "insurer"),
            "policy" to pick("policy no", "policy number"), "insuredTill" to pick("insurance upto", "insurance valid", "insurance expiry"),
            "pucTill" to pick("puc upto", "puc valid", "pucc upto"), "fitnessTill" to pick("fitness upto", "fitness valid"),
            "taxTill" to pick("tax upto", "tax valid"), "norms" to pick("emission", "norms"),
        ).filterValues { it.isNotEmpty() }
        if (number == null && chassis.isEmpty() && values.isEmpty()) return null
        return FoundVehicle(number.orEmpty(), chassis, engine, values)
    }

    /**
     * Text copied from the Parivahan, mParivahan, DigiLocker, insurance or PUC page. Each line is "label: value",
     * "label<tab>value", "label  value", or a label line with its value on the next line. Dates come back as typed
     * in the form (DD-MM-YYYY); masked numbers (with X or *) are skipped.
     */
    fun vehiclePage(text: String): FoundVehicle? {
        val lines = text.lines().map { it.replace('\u00A0', ' ').trim() }.filter { it.isNotEmpty() }
        val split = Regex("^(.{2,60}?)\\s*(?::|\\t|\\s{2,})\\s*(.+)$")
        val pairs = mutableListOf<Pair<String, String>>()
        lines.forEachIndexed { i, l ->
            val m = split.find(l)
            if (m != null) pairs += m.groupValues[1].trim() to m.groupValues[2].trim()
            else if (i + 1 < lines.size && l.length <= 40 && ':' !in lines[i + 1]) pairs += l to lines[i + 1]
        }
        fun find(patterns: List<String>, accept: (String) -> String?): String {
            for (p in patterns) {
                val re = Regex(p, RegexOption.IGNORE_CASE)
                for ((k, v) in pairs) if (re.containsMatchIn(k) && !re.containsMatchIn(v)) accept(v)?.let { return it }
            }
            return ""
        }
        fun text(vararg p: String) = find(p.toList()) { v -> v.trim().takeIf { it.isNotEmpty() && it != "-" && !it.equals("NA", true) } }
        fun date(vararg p: String) = find(p.toList()) { v -> dateIn(v)?.let { Dates.field(it) } }
        fun unmasked(v: String) = v.takeUnless { it.contains("XXX", true) || '*' in it }.orEmpty()

        var maker = text("maker\\s*name", "manufacturer", "\\bmaker\\b(?!\\s*/)")
        var model = text("maker\\s*/?\\s*model", "model\\s*name", "\\bmodel\\b")
        if ('/' in model) {
            val (a, b) = model.split('/', limit = 2).map { it.trim() }
            if (maker.isEmpty()) maker = a
            model = b
        }
        maker = VehicleKinds.makers.firstOrNull { m -> Regex("\\b" + Regex.escape(m.substringBefore('-').substringBefore(' ')) + "\\b", RegexOption.IGNORE_CASE).containsMatchIn(maker) } ?: tidy(maker)
        val values = mapOf(
            "owner" to tidy(text("owner\\s*name", "\\bowner\\b")),
            "maker" to maker, "model" to tidy(model, keep = 3),
            "class" to text("vehicle\\s*class", "vehicle\\s*category"),
            "fuel" to text("fuel\\s*(?:type)?(?!\\s*norm)"),
            "norms" to text("emission\\s*norms?", "fuel\\s*norms?"),
            "colour" to tidy(text("colou?r")),
            "regDate" to date("registration\\s*date", "date\\s*of\\s*registration", "\\bregn?\\.?\\s*date"),
            "regValidTill" to date("\\bregn?\\.?\\s*valid\\s*(?:upto|till)", "registration\\s*valid", "fitness\\s*/?\\s*regn?\\.?\\s*upto"),
            "fitnessTill" to date("fitness\\s*/?\\s*regn?\\.?\\s*upto", "fitness\\s*(?:valid\\s*)?upto", "fitness\\s*valid"),
            "taxTill" to date("m\\.?\\s*v\\.?\\s*tax\\s*(?:valid\\s*)?upto", "tax\\s*(?:valid\\s*)?upto", "tax\\s*paid\\s*upto"),
            "insurer" to tidy(text("insurance\\s*company", "insurer")),
            "policy" to text("(?:insurance\\s*)?policy\\s*(?:no|number)"),
            "insuredFrom" to date("insurance\\s*(?:valid\\s*)?from", "policy\\s*start", "risk\\s*start"),
            "insuredTill" to date("insurance\\s*(?:valid\\s*)?upto", "insurance\\s*validity", "insurance\\s*expiry", "policy\\s*(?:end|expiry)"),
            "pucTill" to date("pucc?\\s*(?:valid\\s*)?upto", "puc\\s*validity", "pucc?\\s*expiry"),
            "pucNumber" to unmasked(text("pucc?\\s*(?:certificate\\s*)?(?:no|number)")),
            "financier" to tidy(text("financ(?:i|e)er", "hypothecat")),
            "rto" to tidy(text("registering\\s*authority", "\\brto\\b")),
        ).filterValues { it.isNotEmpty() }
        val chassis = unmasked(text("chassis\\s*(?:no|number)", "\\bvin\\b")).uppercase()
        val engine = unmasked(text("engine\\s*(?:no|number)", "motor\\s*no")).uppercase()
        val upper = text.uppercase()
        val number = (text("registration\\s*(?:no|number)", "\\bregn\\.?\\s*no", "vehicle\\s*(?:no|number)").let(VehicleKinds::clean).takeIf { VehicleKinds.looksLikePlate(it) }
            ?: Regex("\\b[A-Z]{2}[- ]?\\d{1,2}[- ]?[A-Z]{0,3}[- ]?\\d{1,4}\\b").findAll(upper).map { VehicleKinds.clean(it.value) }.firstOrNull { VehicleKinds.looksLikePlate(it) })
        if (number == null && chassis.isEmpty() && values.isEmpty()) return null
        return FoundVehicle(number.orEmpty(), chassis, engine, values)
    }

    /** The first date in [v]: "12-Mar-2027", "12/03/2027" or "2027-03-12". */
    private fun dateIn(v: String): Long? {
        val patterns = listOf("\\d{1,2}[-/. ][A-Za-z]{3,9}[-/. ,]*\\d{4}", "\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{4}", "\\d{4}-\\d{1,2}-\\d{1,2}")
        for (p in patterns) Regex(p).find(v)?.let { m -> Dates.parse(m.value.replace(Regex("[ ,]+"), "-"))?.let { return it } }
        return null
    }

    /** "SAM RIVERA" → "Sam Rivera"; words of [keep] letters or fewer (VXI in a model, CO) stay in capitals. */
    private fun tidy(v: String, keep: Int = 2): String {
        if (v.any { it.isLowerCase() }) return v.trim()
        return v.trim().split(Regex("\\s+")).joinToString(" ") { w ->
            if (w.length > keep && w.all { it.isLetter() } || w.equals("LTD", true)) w.lowercase().replaceFirstChar { it.uppercase() } else w
        }
    }
}
